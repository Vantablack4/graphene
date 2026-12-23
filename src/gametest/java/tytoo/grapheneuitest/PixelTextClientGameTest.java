package tytoo.grapheneuitest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.chat.Component;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.bridge.GrapheneBridge;
import tytoo.grapheneui.api.screen.GraphenePageBackground;
import tytoo.grapheneui.api.screen.GraphenePageScreen;
import tytoo.grapheneui.api.surface.BrowserSurfaceConfig;

/** On a page that asks for pixel text, every run of text starts on a whole device pixel, whatever the GUI Scale. */
@SuppressWarnings("UnstableApiUsage")
public final class PixelTextClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        int originalScale = context.computeOnClient(client -> client.options.guiScale().get());
        context.waitFor(client -> GrapheneCore.isInitialized(), 1200);
        try {
            for (int scale : new int[]{2, 3}) {
                context.runOnClient(client -> {
                    client.options.guiScale().set(scale);
                    client.getWindow().setWindowed(1920, 1080);
                    client.resizeGui();
                });
                PixelTextScreen[] screen = new PixelTextScreen[1];
                context.runOnClient(client -> client.gui.setScreen(screen[0] = new PixelTextScreen()));
                try {
                    context.waitFor(client -> screen[0].report != null && whole(screen[0].report), 400);
                } catch (AssertionError timeout) {
                    throw new AssertionError("At GUI Scale " + scale + " the text stands at " + screen[0].report, timeout);
                }
                System.out.println("GRAPHENE_PIXEL_TEXT gui" + scale + " " + screen[0].report);
                context.setScreen(() -> null);
            }
        } finally {
            context.runOnClient(client -> {
                client.options.guiScale().set(originalScale);
                client.resizeGui();
            });
        }
    }

    private static boolean whole(JsonObject report) {
        if (!report.get("script").getAsBoolean()) {
            return false;
        }
        return report.getAsJsonObject("rects").entrySet().stream().allMatch(entry -> {
            double left = entry.getValue().getAsDouble();
            return Math.abs(left - Math.rint(left)) < 0.05D;
        });
    }

    private static final class PixelTextScreen extends GraphenePageScreen {
        private volatile JsonObject report;

        PixelTextScreen() {
            super(GraphenePageScreen.builder(GrapheneCore.handle(GrapheneGameTestClient.class).appAssets().asset("web/pixel-text/index.html"))
                    .title(Component.literal("Pixel text"))
                    .config(BrowserSurfaceConfig.builder().cssPixelsPerSurfacePixel(2.0D).build())
                    .background(GraphenePageBackground.NONE));
        }

        @Override
        protected void configureBridge(GrapheneBridge bridge) {
            track(bridge.onEvent("test:text", (channel, payload) -> report = JsonParser.parseString(payload).getAsJsonObject()));
        }
    }
}
