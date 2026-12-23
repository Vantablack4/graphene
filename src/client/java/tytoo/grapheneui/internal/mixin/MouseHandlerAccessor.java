package tytoo.grapheneui.internal.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MouseHandler.class)
public interface MouseHandlerAccessor {
    /** The button held down last, or null. */
    @Accessor("activeButton")
    MouseButtonInfo graphene$activeButton();
}
