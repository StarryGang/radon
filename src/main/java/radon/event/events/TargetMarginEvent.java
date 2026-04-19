package radon.event.events;

import radon.event.CancellableEvent;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

public final class TargetMarginEvent extends CancellableEvent {
    public final Entity entity;
    public final CallbackInfoReturnable<Float> cir;

    public TargetMarginEvent(Entity entity, CallbackInfoReturnable<Float> cir) {
        this.entity = entity;
        this.cir = cir;
    }
}
