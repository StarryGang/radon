package radon.mixin;

import radon.event.events.TargetMarginEvent;
import radon.event.events.TargetPoseEvent;
import radon.manager.EventManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {

    @Inject(method = "getTargetingMargin", at = @At("HEAD"), cancellable = true)
    private void radon$onGetTargetingMargin(CallbackInfoReturnable<Float> cir) {
        EventManager.b(new TargetMarginEvent((Entity) (Object) this, cir));
    }

    @Inject(method = "getPose", at = @At("HEAD"), cancellable = true)
    private void radon$onGetPose(CallbackInfoReturnable<EntityPose> cir) {
        EventManager.b(new TargetPoseEvent((Entity) (Object) this, cir));
    }
}
