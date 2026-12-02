package tytoo.grapheneui.internal.browser;

import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import tytoo.grapheneui.internal.mixin.GuiGraphicsExtractorInvoker;

/**
 * Draws a browser frame into the GUI. Chromium paints premultiplied alpha (a pixel's colour is already multiplied by
 * its alpha) and Graphene uploads it as is, so it is blended with {@code ONE, ONE_MINUS_SRC_ALPHA}. Drawn with the
 * GUI's straight-alpha blend instead, every translucent pixel would be multiplied by its alpha twice: an
 * {@code rgba(255, 255, 255, 0.5)} layer would add a quarter of white, not a half. Opaque pixels are the same
 * either way.
 */
public final class GraphenePremultipliedBlit {
    /** The vertex colour: white, fully opaque, so the frame is drawn as painted. */
    private static final int OPAQUE_WHITE = -1;

    private GraphenePremultipliedBlit() {
    }

    public static void blit(
            GuiGraphicsExtractor graphics,
            GpuTextureView texture,
            GpuSampler sampler,
            int x0,
            int y0,
            int x1,
            int y1,
            float u0,
            float u1,
            float v0,
            float v1
    ) {
        ((GuiGraphicsExtractorInvoker) graphics).grapheneui$innerBlit(
                RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA, texture, sampler, x0, y0, x1, y1, u0, u1, v0, v1, OPAQUE_WHITE
        );
    }

    public static void blit(
            GuiGraphicsExtractor graphics,
            Identifier texture,
            int x0,
            int y0,
            int x1,
            int y1,
            float u0,
            float u1,
            float v0,
            float v1
    ) {
        ((GuiGraphicsExtractorInvoker) graphics).grapheneui$innerBlit(
                RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA, texture, x0, y0, x1, y1, u0, u1, v0, v1, OPAQUE_WHITE
        );
    }
}
