package tytoo.grapheneui.internal.mixin;

import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.BitSet;

/** Which of the pop-up notices' places are taken. */
@Mixin(ToastManager.class)
public interface ToastManagerAccessor {
    @Accessor("occupiedSlots")
    BitSet graphene$occupiedSlots();
}
