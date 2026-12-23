package tytoo.grapheneui.internal.browser;

import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.TextureHandle;

import java.util.Objects;
import java.util.function.Supplier;

/** The browser's current texture under its id. {@link GrapheneBrowserGpuTexture} owns the GPU texture and closes it. */
record GrapheneBrowserRegisteredTexture(GrapheneBrowserGpuTexture source, Supplier<GpuSampler> samplerSupplier) implements TextureHandle {
    GrapheneBrowserRegisteredTexture {
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(samplerSupplier, "samplerSupplier");
    }

    @Override
    public GpuTextureView textureView() {
        return source.view();
    }

    @Override
    public GpuSampler sampler() {
        return samplerSupplier.get();
    }
}
