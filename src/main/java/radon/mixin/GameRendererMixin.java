package radon.mixin;

import radon.event.events.Render3DEvent;
import radon.manager.EventManager;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({GameRenderer.class})
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Camera camera;

    @Shadow
    protected abstract float getFov(Camera camera, float tickDelta, boolean changingFov);

    @Shadow
    public abstract Matrix4f getBasicProjectionMatrix(float fov);

    @Inject(method = {"renderWorld"}, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", ordinal = 1)})
    private void onWorldRender(final RenderTickCounter rtc, final CallbackInfo ci) {
        EventManager.b(new Render3DEvent(new MatrixStack(),
                this.getBasicProjectionMatrix(this.getFov(this.camera, rtc.getTickDelta(true), true)),
                rtc.getTickDelta(true)));
    }

}
