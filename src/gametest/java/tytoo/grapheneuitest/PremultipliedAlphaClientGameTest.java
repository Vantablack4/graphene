package tytoo.grapheneuitest;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import org.jspecify.annotations.NonNull;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.screen.GraphenePageBackground;
import tytoo.grapheneui.api.screen.GraphenePageScreen;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A page's translucent pixels composite over what the screen drew behind it as CSS says they should: colour times
 * alpha plus the backdrop times one minus alpha. Chromium paints premultiplied alpha, so a straight-alpha blit would
 * multiply each translucent colour by its alpha twice (a half-white layer adding a quarter of white).
 */
@SuppressWarnings("UnstableApiUsage")
public final class PremultipliedAlphaClientGameTest implements FabricClientGameTest {
    private static final String PAGE = "web/alpha/index.html";
    /** The solid backdrop the screen fills before the page: #406080. */
    private static final int BACKDROP = 0xFF406080;
    /** One step of an 8-bit channel, for the GPU's rounding. */
    private static final int TOLERANCE = 1;

    private record Layer(String name, int red, int green, int blue, double alpha) {
    }

    private static final Layer[] LAYERS = {
            new Layer("white-half", 255, 255, 255, 0.5D),
            new Layer("dim", 10, 7, 9, 0.35D),
            new Layer("red-quarter", 255, 0, 0, 0.25D),
            new Layer("gold-most", 225, 190, 123, 0.8D),
            new Layer("opaque", 0x39, 0x2a, 0x32, 1.0D)
    };

    @Override
    public void runTest(ClientGameTestContext context) {
        Path output = FabricLoader.getInstance().getGameDir().resolve("../../test-evidence/screenshots").normalize().toAbsolutePath();
        try {
            Files.createDirectories(output);
        } catch (IOException failure) {
            throw new AssertionError("Could not prepare the screenshot directory", failure);
        }
        context.waitFor(client -> GrapheneCore.isInitialized(), 1200);
        context.runOnClient(client -> client.setScreen(new AlphaScreen()));
        context.waitForScreen(AlphaScreen.class);

        Path screenshot = null;
        AssertionError last = null;
        for (int attempt = 0; attempt < 40; attempt++) {
            context.waitTicks(10);
            screenshot = context.takeScreenshot(TestScreenshotOptions.of("graphene-premultiplied-alpha")
                    .disableCounterPrefix()
                    .withDestinationDir(output));
            try {
                check(screenshot);
                last = null;
                break;
            } catch (AssertionError failure) {
                last = failure;
            }
        }
        context.setScreen(() -> null);
        if (last != null) {
            throw last;
        }
    }

    private static void check(Path screenshot) {
        try (InputStream input = Files.newInputStream(screenshot); NativeImage image = NativeImage.read(input)) {
            int y = image.getHeight() / 2;
            for (int index = 0; index < LAYERS.length; index++) {
                Layer layer = LAYERS[index];
                int x = (int) Math.round(image.getWidth() * (index * 0.2D + 0.1D));
                int pixel = image.getPixel(x, y);
                // Chromium stores the alpha in 8 bits, as CSS rounds it.
                double alpha = Math.round(layer.alpha() * 255.0D) / 255.0D;
                int[] wanted = {
                        composite(layer.red(), ARGB.red(BACKDROP), alpha),
                        composite(layer.green(), ARGB.green(BACKDROP), alpha),
                        composite(layer.blue(), ARGB.blue(BACKDROP), alpha)
                };
                int[] seen = {ARGB.red(pixel), ARGB.green(pixel), ARGB.blue(pixel)};
                System.out.println("GRAPHENE_ALPHA " + layer.name() + " seen=" + java.util.Arrays.toString(seen)
                        + " wanted=" + java.util.Arrays.toString(wanted));
                for (int channel = 0; channel < 3; channel++) {
                    if (Math.abs(seen[channel] - wanted[channel]) > TOLERANCE) {
                        throw new AssertionError(layer.name() + " composites to " + java.util.Arrays.toString(seen)
                                + ", not " + java.util.Arrays.toString(wanted));
                    }
                }
            }
        } catch (IOException failure) {
            throw new AssertionError("Could not read " + screenshot, failure);
        }
    }

    private static int composite(int colour, int backdrop, double alpha) {
        return (int) Math.round(colour * alpha + backdrop * (1.0D - alpha));
    }

    /** The page over a solid backdrop the screen fills itself. */
    private static final class AlphaScreen extends GraphenePageScreen {
        AlphaScreen() {
            super(GraphenePageScreen.builder(GrapheneCore.handle(GrapheneGameTestClient.class).appAssets().asset(PAGE))
                    .title(Component.literal("Alpha"))
                    .background(GraphenePageBackground.NONE));
        }

        @Override
        public void extractBackground(@NonNull GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, width, height, BACKDROP);
        }
    }
}
