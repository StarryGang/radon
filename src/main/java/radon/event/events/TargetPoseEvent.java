package radon.event.events;

import radon.event.CancellableEvent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public final class TargetPoseEvent extends CancellableEvent {
    public final Entity entity;
    public final CallbackInfoReturnable<EntityPose> cir;

    public TargetPoseEvent(Entity entity, CallbackInfoReturnable<EntityPose> cir) {
        this.entity = entity;
        this.cir = cir;
    }
}
