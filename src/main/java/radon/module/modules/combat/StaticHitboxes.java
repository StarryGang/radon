package radon.module.modules.combat;

import radon.event.EventListener;
import radon.event.events.TargetPoseEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;

public final class StaticHitboxes extends Module {
    public StaticHitboxes() {
        super(EncryptedString.of("Static HitBoxes"), EncryptedString.of("Forces other players into a standing pose for stable hitboxes."), -1, Category.COMBAT);
    }

    @EventListener
    public void onTargetPose(TargetPoseEvent event) {
        if (event.entity instanceof PlayerEntity player && !player.isMainPlayer()) {
            event.cir.setReturnValue(EntityPose.STANDING);
        }
    }
}
