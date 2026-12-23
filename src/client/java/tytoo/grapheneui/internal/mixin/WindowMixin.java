package tytoo.grapheneui.internal.mixin;

import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tytoo.grapheneui.internal.input.GrapheneAltF4CloseGuard;

@Mixin(Window.class)
public abstract class WindowMixin {
    /** The system asks the game to quit: Alt+F4, the window's close button, or the session ending. */
    @Inject(method = "onQuitRequested", at = @At("HEAD"), cancellable = true)
    private void grapheneui$guardAltF4Close(CallbackInfo callbackInfo) {
        if (GrapheneAltF4CloseGuard.shouldBlock()) {
            callbackInfo.cancel();
        }
    }
}
