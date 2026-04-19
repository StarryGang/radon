package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;

public final class AntiAfk extends Module {
    private final NumberSetting intervalSeconds = new NumberSetting(EncryptedString.of("Interval"), 2.0, 60.0, 10.0, 1.0);
    private long lastActionAt;
    private boolean directionFlip;

    public AntiAfk() {
        super(EncryptedString.of("Anti AFK"),
                EncryptedString.of("Performs small movements so the server does not flag you as AFK"),
                -1,
                Category.MISC);
        this.addSettings(intervalSeconds);
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (this.mc.player == null || this.mc.currentScreen != null) {
            return;
        }

        long now = System.currentTimeMillis();
        long delay = intervalSeconds.getIntValue() * 1000L;
        if (now - lastActionAt < delay) {
            return;
        }

        directionFlip = !directionFlip;
        this.mc.player.setYaw(this.mc.player.getYaw() + (directionFlip ? 3.5F : -3.5F));
        if (this.mc.player.isOnGround()) {
            this.mc.player.jump();
        }
        lastActionAt = now;
    }
}
