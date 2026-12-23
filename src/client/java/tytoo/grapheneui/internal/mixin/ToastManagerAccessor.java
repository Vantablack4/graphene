package tytoo.grapheneui.internal.mixin;

import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** The pop-up notices on screen; each is a {@link ToastInstanceAccessor}. */
@Mixin(ToastManager.class)
public interface ToastManagerAccessor {
    @Accessor("visibleToasts")
    List<?> graphene$visibleToasts();
}
