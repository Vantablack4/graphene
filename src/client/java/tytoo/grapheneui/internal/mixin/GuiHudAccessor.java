package tytoo.grapheneui.internal.mixin;

import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.SubtitleOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What vanilla's own HUD shows right now. */
@Mixin(Hud.class)
public interface GuiHudAccessor {
    @Accessor("overlayMessageString")
    Component graphene$overlayMessage();

    @Accessor("overlayMessageTime")
    int graphene$overlayMessageTime();

    @Accessor("bossOverlay")
    BossHealthOverlay graphene$bossOverlay();

    @Accessor("subtitleOverlay")
    SubtitleOverlay graphene$subtitleOverlay();
}
