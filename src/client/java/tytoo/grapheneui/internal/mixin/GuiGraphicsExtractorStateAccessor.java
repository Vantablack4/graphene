package tytoo.grapheneui.internal.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a frame's GUI elements go, for elements vanilla has no method for. */
@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorStateAccessor {
    @Accessor("guiRenderState")
    GuiRenderState graphene$guiRenderState();

    @Accessor("scissorStack")
    GuiGraphicsExtractor.ScissorStack graphene$scissorStack();
}
