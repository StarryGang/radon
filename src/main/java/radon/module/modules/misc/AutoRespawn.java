package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import net.minecraft.client.gui.screen.DeathScreen;

public final class AutoRespawn extends Module {
    public AutoRespawn() {
        super(EncryptedString.of("Auto Respawn"),
                EncryptedString.of("Respawns instantly when the death screen appears"),
                -1,
                Category.MISC);
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (this.mc.currentScreen instanceof DeathScreen && this.mc.player != null) {
            this.mc.player.requestRespawn();
            this.mc.setScreen(null);
        }
    }
}
