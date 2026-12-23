package tytoo.grapheneui.internal.mixin;

import net.minecraft.client.gui.components.toasts.Toast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A pop-up notice on screen and the places it takes, counted from the top. */
@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance")
public interface ToastInstanceAccessor {
    @Accessor("toast")
    Toast graphene$toast();

    @Accessor("firstSlotIndex")
    int graphene$firstSlot();

    @Accessor("occupiedSlotCount")
    int graphene$slotCount();
}
