package tytoo.grapheneui.internal.mixin;

import net.minecraft.client.gui.components.SubtitleOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** The subtitles on screen. */
@Mixin(SubtitleOverlay.class)
public interface SubtitleOverlayAccessor {
    @Accessor("audibleSubtitles")
    List<?> graphene$audibleSubtitles();
}
