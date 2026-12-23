package tytoo.grapheneui.internal.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tytoo.grapheneui.internal.screen.GrapheneScreenBridge;

@Mixin(Gui.class)
@SuppressWarnings({"java:S100", "java:S116"}) // Yes sonar this is a mixin.
public abstract class MinecraftScreenOpenMixin {
    @Shadow
    private Screen screen;

    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "setScreen", at = @At("HEAD"))
    private void grapheneui$rememberOpenedOverWorld(Screen nextScreen, CallbackInfo callbackInfo) {
        if (screen == null && minecraft.level != null && nextScreen instanceof GrapheneScreenBridge screenBridge) {
            screenBridge.graphene$markOpenedOverWorld();
        }
    }
}
