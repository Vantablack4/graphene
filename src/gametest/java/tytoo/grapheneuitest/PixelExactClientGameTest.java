package tytoo.grapheneuitest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.api.screen.GraphenePageBackground;
import tytoo.grapheneui.api.screen.GraphenePageScreen;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A full-screen page is drawn at one browser pixel per window pixel even when the window is not a whole number of GUI
 * pixels wide (1280 px at GUI Scale 3 is a 427 GUI px screen, 1281 window px): its right- and bottom-docked lines
 * land on the window pixel the page put them on. The pointer reaches the page within the GUI pixel it is on (hover is
 * re-sent each frame from Minecraft's whole-GUI-pixel mouse position).
 */
@SuppressWarnings("UnstableApiUsage")
public final class PixelExactClientGameTest implements FabricClientGameTest {
    private static final String PAGE = "web/pixel-exact/index.html";

    private record Case(int width, int height, int guiScale) {
    }

    private static final Case[] CASES = {
            new Case(1280, 720, 3),
            new Case(1253, 646, 3),
            new Case(1280, 720, 2)
    };

    @Override
    public void runTest(ClientGameTestContext context) {
        Path output = FabricLoader.getInstance().getGameDir().resolve("../../test-evidence/screenshots").normalize().toAbsolutePath();
        try {
            Files.createDirectories(output);
        } catch (IOException failure) {
            throw new AssertionError("Could not prepare the screenshot directory", failure);
        }
        int originalScale = context.computeOnClient(client -> client.options.guiScale().get());
        context.waitFor(client -> GrapheneCore.isInitialized(), 1200);
        try {
            for (Case testCase : CASES) {
                context.runOnClient(client -> {
                    client.options.guiScale().set(testCase.guiScale());
                    client.getWindow().setWindowed(testCase.width(), testCase.height());
                    client.resizeGui();
                });
                context.waitFor(client -> client.getWindow().getWidth() == testCase.width()
                        && client.getWindow().getHeight() == testCase.height(), 200);
                PixelExactScreen[] screen = new PixelExactScreen[1];
                context.runOnClient(client -> client.gui.setScreen(screen[0] = new PixelExactScreen()));
                context.waitFor(client -> screen[0].pointer != null
                        && screen[0].pointer.get("width").getAsInt() == testCase.width(), 400);
                context.waitTicks(20);
                checkLines(context, output, testCase);
                checkPointer(context, screen[0], testCase);
                context.setScreen(() -> null);
            }
        } finally {
            context.runOnClient(client -> {
                client.options.guiScale().set(originalScale);
                client.resizeGui();
            });
        }
    }

    private static void checkLines(ClientGameTestContext context, Path output, Case testCase) {
        String name = "graphene-pixel-exact-" + testCase.width() + "x" + testCase.height() + "-gui" + testCase.guiScale();
        Path screenshot = context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(output));
        try (InputStream input = Files.newInputStream(screenshot); NativeImage image = NativeImage.read(input)) {
            int y = image.getHeight() / 2;
            expect(image, 100, y, 0xff0000, name);
            expect(image, 700, y, 0x00ff00, name);
            expect(image, testCase.width() - 24 - 1, y, 0x0000ff, name);
            // The columns beside the docked line stay black: nothing is doubled.
            expect(image, testCase.width() - 24 - 2, y, 0x000000, name);
            expect(image, testCase.width() - 24, y, 0x000000, name);
            expect(image, 350, testCase.height() - 24 - 1, 0xffff00, name);
            expect(image, 350, testCase.height() - 24, 0x000000, name);
        } catch (IOException failure) {
            throw new AssertionError("Could not read " + screenshot, failure);
        }
    }

    private static void expect(NativeImage image, int x, int y, int rgb, String name) {
        int pixel = image.getPixel(x, y);
        int actual = (ARGB.red(pixel) << 16) | (ARGB.green(pixel) << 8) | ARGB.blue(pixel);
        if (actual != rgb) {
            throw new AssertionError("Pixel " + x + "," + y + " of " + name + " is #" + Integer.toHexString(actual)
                    + ", not #" + Integer.toHexString(rgb));
        }
    }

    private static void checkPointer(ClientGameTestContext context, PixelExactScreen screen, Case testCase) {
        for (int x : new int[]{10, 640, testCase.width() - 25, testCase.width() - 1}) {
            context.getInput().setCursorPos(x + 0.5D, testCase.height() / 2 + 0.5D);
            try {
                context.waitFor(client -> screen.pointer != null && Math.abs(screen.pointer.get("x").getAsInt() - x) < testCase.guiScale(), 100);
            } catch (AssertionError timeout) {
                throw new AssertionError("The pointer at window " + x + " reached the page at " + screen.pointer, timeout);
            }
            System.out.println("GRAPHENE_PIXEL_EXACT pointer at window " + x + " reached the page at " + screen.pointer);
        }
    }

    private static final class PixelExactScreen extends GraphenePageScreen {
        private volatile JsonObject pointer;

        PixelExactScreen() {
            super(GraphenePageScreen.builder(GrapheneCore.handle(GrapheneGameTestClient.class).appAssets().asset(PAGE))
                    .title(Component.literal("Pixel exact"))
                    .background(GraphenePageBackground.NONE));
        }

        @Override
        protected void configureBridge(GrapheneBridge bridge) {
            track(bridge.onEvent("test:pointer", (channel, payload) -> pointer = JsonParser.parseString(payload).getAsJsonObject()));
        }
    }
}
