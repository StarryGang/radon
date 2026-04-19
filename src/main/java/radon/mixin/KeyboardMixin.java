package radon.mixin;

import radon.Radon;
import radon.event.events.KeyEvent;
import radon.manager.EventManager;
import net.minecraft.client.Keyboard;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Keyboard.class)
public final class KeyboardMixin {

    @Inject(method = "onKey", at = @At("HEAD"), cancellable = true)
    private void radon$onKey(long window, int key, int scancode, int action, int modifiers, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (Radon.INSTANCE == null || client == null || window != client.getWindow().getHandle()
                || key == GLFW.GLFW_KEY_UNKNOWN) {
            return;
        }

        KeyEvent event = new KeyEvent(key, window, action);
        EventManager.b(event);
        if (event.isCancelled()) {
            ci.cancel();
        }
    }
}
