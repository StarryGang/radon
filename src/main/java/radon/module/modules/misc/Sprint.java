package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;

public final class Sprint extends Module {
    public Sprint() {
        super(EncryptedString.of("Sprint"),
                EncryptedString.of("Keeps you sprinting while moving forward"),
                -1,
                Category.MISC);
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (this.mc.player == null || this.mc.currentScreen != null) {
            return;
        }

        if (this.mc.player.isSneaking() || this.mc.player.isTouchingWater() || this.mc.player.hasVehicle()) {
            return;
        }

        if (this.mc.player.input != null && this.mc.player.input.movementForward > 0.0F) {
            this.mc.player.setSprinting(true);
        }
    }
}
