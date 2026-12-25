package tytoo.grapheneuitest;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import tytoo.grapheneui.api.hud.HudArea;
import tytoo.grapheneui.api.hud.HudFrame;
import tytoo.grapheneui.api.hud.HudKey;
import tytoo.grapheneui.api.hud.HudPanel;
import tytoo.grapheneui.api.hud.HudPrompt;
import tytoo.grapheneui.api.hud.HudRows;
import tytoo.grapheneui.api.hud.HudShown;
import tytoo.grapheneui.api.hud.HudSpot;
import tytoo.grapheneui.internal.mixin.ToastInstanceAccessor;
import tytoo.grapheneui.internal.mixin.ToastManagerAccessor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * In a real world, with chat, the scoreboard, boss bars, effects, a pop-up notice, the action bar and subtitles on
 * screen: the HUDs stand where the design has them while that is free, and step aside for each of the game's displays.
 * One HUD has the place beside the crosshair, the most important one.
 */
@SuppressWarnings("UnstableApiUsage")
public final class HudPlacementClientGameTest implements FabricClientGameTest {
    private record Size(int width, int height, int guiScale) {
    }

    private static final int ROOM_FOR_ALL = 450;
    private static final Size[] SIZES = {new Size(1280, 720, 2), new Size(1920, 1080, 4), new Size(2560, 1440, 4),
        new Size(854, 480, 2), new Size(1024, 768, 3)};

    @Override
    public void runTest(ClientGameTestContext context) {
        Path output = FabricLoader.getInstance().getGameDir().resolve("../../test-evidence/screenshots").normalize().toAbsolutePath();
        int originalScale = context.computeOnClient(client -> client.options.guiScale().get());
        double originalNotices = context.computeOnClient(client -> client.options.notificationDisplayTime().get());
        Map<String, Consumer<HudFrame>> boards = HudBoards.all();
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            Files.createDirectories(output);
            world.getConnection().waitForChunksRender();
            resize(context, SIZES[0]);
            GrapheneGameTestClient.liveHud = boards.get("AgTekne");
            context.waitTicks(10);
            context.runOnClient(client -> client.gui.toastManager().clear());
            context.waitTicks(40);
            expect(context, "test:net", HudSpot.LOOK, new HudArea(914, 338, 334, 144));
            expect(context, "test:boat", HudSpot.TOP_LEFT, new HudArea(32, 32, 320, -1));
            shot(context, output, "live-quiet");

            GrapheneGameTestClient.liveHud = HudPlacementClientGameTest::two;
            context.waitTicks(5);
            owners(context, HudSpot.LOOK, "test:important");
            GrapheneGameTestClient.liveHud = frame -> first(frame);
            context.waitTicks(5);
            owners(context, HudSpot.LOOK, "test:first");

            world.getServer().runCommand("scoreboard objectives add puan dummy \"Haftanın ustaları\"");
            for (int i = 1; i <= 9; i++) world.getServer().runCommand("scoreboard players set Usta" + i + " puan " + i * 11);
            world.getServer().runCommand("scoreboard objectives setdisplay sidebar puan");
            for (String effect : new String[] {"speed", "strength", "poison"}) {
                world.getServer().runCommand("effect give @a minecraft:" + effect + " 600 0");
            }
            world.getServer().runCommand("bossbar add vb:bir \"Kervan saldırısı\"");
            world.getServer().runCommand("bossbar set vb:bir players @a");
            // Notices leave by the clock, and a slow machine needs longer for one board than they stay.
            context.runOnClient(client -> client.options.notificationDisplayTime().set(10.0));
            for (Size size : SIZES) {
                resize(context, size);
                context.runOnClient(client -> client.gui.toastManager().clear());
                world.getServer().runCommand("say Pazar yerinde buluşalım, herkes gelsin.");
                world.getServer().runCommand("say Fırın bugün erken kapanıyor.");
                world.getServer().runCommand("title @a actionbar \"Balta geri gelmeden vuruş sayılmaz.\"");
                for (String board : new String[] {"AgTekne", "GuncellemeYari", "AjanSohbet", "AmeliyatKritik"}) {
                    GrapheneGameTestClient.liveHud = boards.get(board);
                    context.runOnClient(client -> SystemToast.add(client.gui.toastManager(),
                            SystemToast.SystemToastId.PERIODIC_NOTIFICATION, Component.literal("Yeni tarif"), Component.literal("Meşe masa")));
                    context.waitTicks(30);
                    shot(context, output, "live-" + board + "-" + size.width() + "x" + size.height() + "-gui" + size.guiScale());
                    apart(context, board + " " + size, size);
                }
            }
        } catch (IOException failure) {
            throw new AssertionError("Could not save the screenshots", failure);
        } finally {
            GrapheneGameTestClient.liveHud = null;
            context.runOnClient(client -> {
                client.options.guiScale().set(originalScale);
                client.options.notificationDisplayTime().set(originalNotices);
                client.resizeGui();
            });
        }
        System.out.println("GRAPHENE_HUD_PLACEMENT_PASS");
    }

    private static void first(HudFrame frame) {
        HudPanel panel = HudPanel.look().row(HudRows.title(Component.literal("Önce çizilen"))).build();
        if (frame.panel("test:first", HudSpot.LOOK, panel) == null) return;
        frame.prompts("test:first", List.of(HudPrompt.of(Component.literal("Önce"), HudKey.USE)));
    }

    private static void two(HudFrame frame) {
        first(frame);
        HudPanel panel = HudPanel.look().row(HudRows.title(Component.literal("Daha önemli"))).build();
        frame.panel("test:important", HudSpot.LOOK, 10, panel);
    }

    private static void owners(ClientGameTestContext context, HudSpot spot, String owner) {
        // What stood there before counts as on screen for a quarter second.
        long start = System.nanoTime();
        context.waitFor(client -> System.nanoTime() - start > 400_000_000L, 200);
        List<String> owners = context.computeOnClient(client -> HudFrame.onScreen().stream()
                .filter(shown -> shown.spot() == spot).map(HudShown::owner).toList());
        if (!owners.equals(List.of(owner))) throw new AssertionError(spot + " holds " + owners + ", not " + owner);
    }

    private static void expect(ClientGameTestContext context, String owner, HudSpot spot, HudArea area) {
        List<HudShown> shown = context.computeOnClient(client -> HudFrame.onScreen());
        for (HudShown one : shown) {
            if (!one.owner().equals(owner) || one.spot() != spot) continue;
            HudArea is = one.area();
            boolean height = area.height() == -1 || is.height() == area.height();
            if (is.x() != area.x() || is.y() != area.y() || is.width() != area.width() || !height) {
                throw new AssertionError(owner + " stands at " + is + ", not " + area);
            }
            return;
        }
        throw new AssertionError(owner + " is not on screen: " + shown);
    }

    /** The displays' rectangles as the game draws them, in GUI pixels; nothing of the set touches them or each other. */
    private static void apart(ClientGameTestContext context, String name, Size size) {
        int scale = context.computeOnClient(client -> client.getWindow().getGuiScale());
        int wide = size.width() / scale;
        int tall = size.height() / scale;
        List<HudArea> game = new ArrayList<>(List.of(
                new HudArea(wide / 2 - 91, tall - 49, 182, 49),
                new HudArea(wide / 2 - 8, tall / 2 - 8, 16, 16)));
        // So small a window has no room beside all of these at once, and text never gets smaller.
        if (wide >= ROOM_FOR_ALL) game.addAll(List.of(
                new HudArea(wide - 25, 1, 25, 24), new HudArea(wide - 25, 27, 25, 24),
                new HudArea(wide / 2 - 91, 12, 182, 5),
                new HudArea(wide - 60, tall / 2 - 64, 60, 90)));
        if (wide >= ROOM_FOR_ALL) game.addAll(context.computeOnClient(client -> notices(client, wide)));
        List<HudShown> shown = context.computeOnClient(client -> HudFrame.onScreen());
        for (int i = 0; i < shown.size(); i++) {
            HudArea area = shown.get(i).area();
            if (shown.get(i).spot() == null) continue;
            for (HudArea other : game) {
                HudArea window = new HudArea(other.x() * scale, other.y() * scale, other.width() * scale, other.height() * scale);
                if (area.touches(window, 0)) throw new AssertionError(name + ": " + shown.get(i) + " covers " + window);
            }
            for (int j = 0; j < shown.size(); j++) {
                if (i != j && area.touches(shown.get(j).area(), 0)) {
                    throw new AssertionError(name + ": " + shown.get(i) + " covers " + shown.get(j));
                }
            }
        }
    }

    /** The pop-up notices with the width the game draws them at. */
    private static List<HudArea> notices(Minecraft client, int wide) {
        List<HudArea> notices = new ArrayList<>();
        for (Object shown : ((ToastManagerAccessor) client.gui.toastManager()).graphene$visibleToasts()) {
            ToastInstanceAccessor notice = (ToastInstanceAccessor) shown;
            int width = notice.graphene$toast().width();
            notices.add(new HudArea(wide - width, notice.graphene$firstSlot() * 32, width, notice.graphene$toast().height()));
        }
        if (notices.isEmpty()) throw new AssertionError("no pop-up notice is on screen");
        return notices;
    }

    private static void shot(ClientGameTestContext context, Path output, String name) {
        context.takeScreenshot(TestScreenshotOptions.of("hud-" + name).disableCounterPrefix().withDestinationDir(output));
        context.waitTicks(2);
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
}
