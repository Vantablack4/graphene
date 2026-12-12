package tytoo.grapheneui.internal.surface;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

/**
 * Many rectangles of one colour as a single GUI element. Submitted one by one, the game tests each against all before
 * it to find its layer, which costs milliseconds a frame for a shape of a few hundred.
 *
 * @param corners x0, y0, x1, y1 of each rectangle, under {@code pose}
 */
public record RectsRenderState(Matrix3x2fc pose, int[] corners, int color, ScreenRectangle scissorArea,
        ScreenRectangle bounds) implements GuiElementRenderState {
    @Override
    public void buildVertices(VertexConsumer vertices) {
        for (int i = 0; i + 3 < corners.length; i += 4) {
            vertices.addVertexWith2DPose(pose, corners[i], corners[i + 1]).setColor(color);
            vertices.addVertexWith2DPose(pose, corners[i], corners[i + 3]).setColor(color);
            vertices.addVertexWith2DPose(pose, corners[i + 2], corners[i + 3]).setColor(color);
            vertices.addVertexWith2DPose(pose, corners[i + 2], corners[i + 1]).setColor(color);
        }
    }

    @Override
    public RenderPipeline pipeline() {
        return RenderPipelines.GUI;
    }

    @Override
    public TextureSetup textureSetup() {
        return TextureSetup.noTexture();
    }
}
