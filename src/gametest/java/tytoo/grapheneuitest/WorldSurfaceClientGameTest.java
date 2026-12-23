package tytoo.grapheneuitest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Direction;
import net.minecraft.util.ARGB;
import tytoo.grapheneui.api.GrapheneCore;
import tytoo.grapheneui.api.world.GrapheneWorldSurface;
import tytoo.grapheneui.api.world.GrapheneWorldSurfaceConfig;
import tytoo.grapheneui.api.world.GrapheneWorldSurfaces;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A page standing in the world is drawn before the player, also with improved transparency on, which draws translucent
 * things through other pipelines, and the use button clicks it.
 */
@SuppressWarnings("UnstableApiUsage")
public final class WorldSurfaceClientGameTest implements FabricClientGameTest {
    private static final String PAGE = "web/world/index.html";

    @Override
    public void runTest(ClientGameTestContext context) {
        Path output = FabricLoader.getInstance().getGameDir().resolve("../../test-evidence/screenshots").normalize().toAbsolutePath();
        context.waitFor(client -> GrapheneCore.isInitialized(), 1200);
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(true).create()) {
            Files.createDirectories(output);
            world.getConnection().waitForChunksRender();
            context.getInput().lookAt(0.0F, 0.0F);
            GrapheneWorldSurface surface = context.computeOnClient(client -> GrapheneWorldSurfaces.create(
                    GrapheneCore.handle(GrapheneGameTestClient.class),
                    GrapheneWorldSurfaceConfig.builder(GrapheneCore.handle(GrapheneGameTestClient.class).appAssets().asset(PAGE))
                    .owner(this)
                    .surfaceSize(200, 200)
                    .resolution(200, 200)
                    .dimension(client.level.dimension())
                    .position(client.player.getEyePosition().add(0.0D, 0.0D, 3.0D))
                    .worldSize(2.0F, 2.0F)
                    .vertical(Direction.NORTH)
                    .build()));
            try {
                for (boolean improved : new boolean[]{false, true}) {
                    context.runOnClient(client -> client.options.improvedTransparency().set(improved));
                    awaitColour(context, output, "world-surface" + (improved ? "-improved" : ""), 8);
                }
                // A surface takes the button while it is down, so a press shorter than a tick is none.
                context.getInput().holdMouseFor(InputConstants.MOUSE_BUTTON_RIGHT, 2);
                awaitColour(context, output, "world-surface-clicked", 0);
            } finally {
                context.runOnClient(client -> {
                    surface.close();
                    client.options.improvedTransparency().set(false);
                });
            }
        } catch (IOException failure) {
            throw new AssertionError("Could not save the screenshots", failure);
        }
        System.out.println("GRAPHENE_WORLD_SURFACE_PASS");
    }

    /** Waits until the page's colour, green (bit 8) or blue (bit 0), fills the middle of the picture. */
    private static void awaitColour(ClientGameTestContext context, Path output, String name, int shift) {
        int pixel = 0;
        for (int tries = 0; tries < 20; tries++) {
            context.waitTicks(10);
            Path shot = context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(output));
            try (InputStream input = Files.newInputStream(shot); NativeImage image = NativeImage.read(input)) {
                // Beside the crosshair, which stands on the middle itself.
                pixel = image.getPixel(image.getWidth() / 2 + 40, image.getHeight() / 2 + 40);
            } catch (IOException failure) {
                throw new AssertionError("Could not read " + shot, failure);
            }
            int wanted = pixel >> shift & 0xFF;
            int others = ARGB.red(pixel) + ARGB.green(pixel) + ARGB.blue(pixel) - wanted;
            if (wanted > 120 && others < 12) {
                System.out.println("GRAPHENE_WORLD_SURFACE " + name + " #" + Integer.toHexString(pixel));
                return;
            }
        }
        throw new AssertionError(name + ": the middle of the picture is #" + Integer.toHexString(pixel));
    }
}
