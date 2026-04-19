package radon.mixin;

import radon.event.events.MouseButtonEvent;
import radon.event.events.MouseMoveEvent;
import radon.event.events.MouseScrolledEvent;
import radon.manager.EventManager;
import net.minecraft.client.Mouse;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Mouse.class})
public abstract class MouseMixin {
    @Shadow
    private double cursorDeltaX;

    @Shadow
    private double cursorDeltaY;

    @Inject(method = {"onMouseButton"}, at = {@At("HEAD")}, cancellable = true)
    private void onMouseButton(final long window, final int button, final int action, final int mods,
                               final CallbackInfo ci) {
        if (button == GLFW.GLFW_KEY_UNKNOWN)
            return;
        final MouseButtonEvent event = new MouseButtonEvent(button, window, action);
        EventManager.b(event);
        if (event.isCancelled())
            ci.cancel();
    }

    @Inject(method = {"onMouseScroll"}, at = {@At("HEAD")}, cancellable = true)
    private void onMouseScroll(final long window, final double horizontal, final double vertical,
                               final CallbackInfo ci) {
        final MouseScrolledEvent event = new MouseScrolledEvent(vertical);
        EventManager.b(event);
        if (event.isCancelled())
            ci.cancel();
    }

    @Inject(method = {"updateMouse"}, at = {@At("HEAD")}, cancellable = true)
    private void onUpdateMouse(CallbackInfo ci) {
        if (this.cursorDeltaX != 0.0 || this.cursorDeltaY != 0.0) {
            final MouseMoveEvent event = new MouseMoveEvent(this.cursorDeltaX, this.cursorDeltaY);
            EventManager.b(event);
            if (event.isCancelled()) {

                this.cursorDeltaX = 0.0;
                this.cursorDeltaY = 0.0;
            }
        }
    }
}
