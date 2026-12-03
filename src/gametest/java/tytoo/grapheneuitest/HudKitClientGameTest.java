package tytoo.grapheneuitest;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import tytoo.grapheneui.api.hud.HudArea;
import tytoo.grapheneui.api.hud.HudFrame;
import tytoo.grapheneui.api.hud.HudMotion;
import tytoo.grapheneui.api.hud.HudShown;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Draws the HUD design's artboards with the kit at their own size (1280x720, GUI scale 2) and compares every pixel with
 * the artboard as a browser draws it. Only the test draws the design's landscape, as the ground to compare on. At other
 * sizes the HUDs keep clear of each other, the crosshair, the hotbar and the window's edges.
 */
@SuppressWarnings("UnstableApiUsage")
public final class HudKitClientGameTest implements FabricClientGameTest {
    private record Size(String name, int width, int height, int guiScale) {
    }

    private static final Size DESIGN = new Size("design", 1280, 720, 2);
    private static final Size[] OTHERS = {
        new Size("720-gui1", 1280, 720, 1), new Size("720-gui3", 1280, 720, 3), new Size("1080-gui1", 1920, 1080, 1), new Size("1080-gui2", 1920, 1080, 2), new Size("1080-gui3", 1920, 1080, 3),
        new Size("1080-gui4", 1920, 1080, 4), new Size("1440-gui4", 2560, 1440, 4), new Size("1440-gui5", 2560, 1440, 5),
        new Size("480-gui1", 854, 480, 1), new Size("480-gui2", 854, 480, 2), new Size("768-gui2", 1024, 768, 2),
        new Size("768-gui3", 1024, 768, 3)
    };
    private static final Set<String> OTHER_SIZE_BOARDS = Set.of("AmeliyatKritik", "MakineAsiri", "AgTekne", "Main", "YolCiziliyor", "AjanSohbet", "GuncellemeHazir");
    /** When the browser's picture was taken, where that shows: half a second of the pulse, or a moment of the typing. */
    private static final Map<String, Long> CLOCKS = Map.of("AgCekiliyor", 500L, "Makine", 500L, "TekneDuruyor", 500L,
            "AjanCalisiyor", 500L, "AjanSohbet", 500L, "AjanKomut", 250L, "Yaziyor", 100L, "YaziyorIki", 350L, "YaziyorCok", 350L,
            "YaziyorAcik", 100L);
    private static final Identifier BACKDROP = Identifier.fromNamespaceAndPath("graphene_gametest", "textures/hud/backdrop.png");
    /** Blending rounds a step apart in the two renderers. */
    private static final int ROUNDING = 2;

    @Override
    public void runTest(ClientGameTestContext context) {
        Path output = FabricLoader.getInstance().getGameDir().resolve("../../test-evidence/screenshots").normalize().toAbsolutePath();
        int originalScale = context.computeOnClient(client -> client.options.guiScale().get());
        StringBuilder differences = new StringBuilder();
        long[] clock = {0L};
        try {
            Files.createDirectories(output);
            context.runOnClient(client -> HudMotion.clockForTests(() -> clock[0]));
            resize(context, DESIGN);
            for (Map.Entry<String, Consumer<HudFrame>> board : HudBoards.all().entrySet()) {
                clock[0] = CLOCKS.getOrDefault(board.getKey(), 0L) * 1_000_000L;
                Path shot = capture(context, output, "hud-" + board.getKey(), board.getValue());
                differences.append(compare(shot, board.getKey()));
            }
            clock[0] = 0L;
            for (Size size : OTHERS) {
                resize(context, size);
                for (Map.Entry<String, Consumer<HudFrame>> board : HudBoards.all().entrySet()) {
                    if (!OTHER_SIZE_BOARDS.contains(board.getKey())) continue;
                    capture(context, output, "hud-" + board.getKey() + "-" + size.name(), board.getValue());
                    differences.append(apart(context, board.getKey() + " at " + size.name(), size, board.getKey().startsWith("Yol")));
                }
            }
            context.setScreen(() -> null);
        } catch (IOException failure) {
            throw new AssertionError("Could not save the screenshots", failure);
        } finally {
            context.runOnClient(client -> {
                HudMotion.clockForTests(null);
                client.options.guiScale().set(originalScale);
                client.resizeGui();
            });
        }
        if (!differences.isEmpty()) throw new AssertionError("The kit differs from the design:" + differences);
        System.out.println("GRAPHENE_HUD_KIT_PASS");
    }

    private static void resize(ClientGameTestContext context, Size size) {
        context.runOnClient(client -> {
            client.options.guiScale().set(size.guiScale());
            client.getWindow().setWindowed(size.width(), size.height());
            client.resizeGui();
        });
        context.waitFor(client -> client.getWindow().getScreenWidth() == size.width()
                && client.getWindow().getScreenHeight() == size.height(), 200);
    }

    private static Path capture(ClientGameTestContext context, Path output, String name, Consumer<HudFrame> board) {
        context.runOnClient(client -> client.getToastManager().clear());
        context.setScreen(() -> new Preview(board));
        context.waitForScreen(Preview.class);
        context.waitTicks(3);
        context.runOnClient(client -> client.getToastManager().clear());
        context.waitTick();
        Path shot = context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(output));
        context.waitTicks(2);
        return shot;
    }

    private static String compare(Path shot, String name) throws IOException {
        try (InputStream drawn = Files.newInputStream(shot); NativeImage game = NativeImage.read(drawn);
                InputStream board = HudKitClientGameTest.class.getResourceAsStream("/hud/" + name + ".png")) {
            if (board == null) throw new AssertionError("No picture of " + name);
            try (NativeImage design = NativeImage.read(board)) {
                if (game.getWidth() != design.getWidth() || game.getHeight() != design.getHeight()) {
                    return "\n " + name + " is " + game.getWidth() + "x" + game.getHeight();
                }
                int different = 0;
                int left = Integer.MAX_VALUE;
                int top = Integer.MAX_VALUE;
                int right = -1;
                int bottom = -1;
                for (int y = 0; y < game.getHeight(); y++) {
                    for (int x = 0; x < game.getWidth(); x++) {
                        if (notOurs(name, x, y) || near(game.getPixel(x, y), design.getPixel(x, y))) continue;
                        different++;
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                        top = Math.min(top, y);
                        bottom = Math.max(bottom, y);
                    }
                }
                System.out.println("GRAPHENE_HUD " + name + " " + different);
                return different == 0 ? "" : "\n " + name + ": " + different + " pixels within (" + left + "," + top + ")-("
                        + right + "," + bottom + ")";
            }
        }
    }

    /**
     * Chat's own lines are the game's, and the drawn road stands in the world. Where the design ends a line with three
     * dots, the kit wraps it, so the panel's foot is lower.
     */
    private static boolean notOurs(String name, int x, int y) {
        if (name.startsWith("Yaziyor")) return x < 480 && y < (name.equals("YaziyorAcik") ? 620 : 660);
        if (name.equals("Ajan") || name.equals("AjanCalisiyor")) return y >= 84 || y >= 70 && x >= 260 && x < 366;
        return name.equals("YolCiziliyor") && x >= 290 && x < 650 && y >= 390 && y < 480;
    }

    private static boolean near(int first, int second) {
        for (int shift = 0; shift < 24; shift += 8) {
            if (Math.abs((first >> shift & 0xFF) - (second >> shift & 0xFF)) > ROUNDING) return false;
        }
        return true;
    }

    private static String apart(ClientGameTestContext context, String name, Size size, boolean noHotbar) {
        List<HudShown> shown = context.computeOnClient(client -> HudFrame.onScreen());
        int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
        if (shown.isEmpty()) return "\n " + name + ": nothing on screen";
        HudArea hotbar = new HudArea(size.width() / 2 - 91 * scale, size.height() - 60 * scale, 182 * scale, 60 * scale);
        HudArea crosshair = new HudArea(size.width() / 2 - 8 * scale, size.height() / 2 - 8 * scale, 16 * scale, 16 * scale);
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < shown.size(); i++) {
            HudArea area = shown.get(i).area();
            boolean inside = area.x() >= 0 && area.y() >= 0 && area.right() <= size.width() && area.bottom() <= size.height();
            if (!inside) wrong.append("\n ").append(name).append(": ").append(shown.get(i)).append(" leaves the window");
            if (!noHotbar && area.touches(hotbar, 0)) wrong.append("\n ").append(name).append(": ").append(shown.get(i)).append(" covers the hotbar");
            if (shown.get(i).spot() != null && area.touches(crosshair, 0)) wrong.append("\n ").append(name).append(": ").append(shown.get(i)).append(" covers the crosshair");
            for (int j = 0; j < i; j++) {
                if (area.touches(shown.get(j).area(), 0)) {
                    wrong.append("\n ").append(name).append(": ").append(shown.get(i)).append(" covers ").append(shown.get(j));
                }
            }
        }
        return wrong.toString();
    }

    private static final class Preview extends Screen {
        private final Consumer<HudFrame> board;

        private Preview(Consumer<HudFrame> board) {
            super(Component.empty());
            this.board = board;
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            HudFrame frame = HudFrame.of(graphics);
            frame.canvas().image(BACKDROP, 0, 0, frame.canvas().width(), frame.canvas().height());
            board.accept(frame);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
