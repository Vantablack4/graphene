package tytoo.grapheneui.internal.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * The GUI's own blits with a chosen pipeline. The public texture-view and float-UV blits always draw with
 * {@code GUI_TEXTURED} (straight alpha); a browser frame is premultiplied and needs
 * {@code GUI_TEXTURED_PREMULTIPLIED_ALPHA}.
 */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorInvoker {
    @Invoker("innerBlit")
    void grapheneui$innerBlit(
            RenderPipeline pipeline,
            GpuTextureView texture,
            GpuSampler sampler,
            int x0,
            int y0,
            int x1,
            int y1,
            float u0,
            float u1,
            float v0,
            float v1,
            int color
    );

    @Invoker("innerBlit")
    void grapheneui$innerBlit(
            RenderPipeline pipeline,
            Identifier texture,
            int x0,
            int y0,
            int x1,
            int y1,
            float u0,
            float u1,
            float v0,
            float v1,
            int color
    );
}
