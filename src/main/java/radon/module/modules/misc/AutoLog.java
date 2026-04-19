package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;

public class AutoLog extends Module {
    private long lastHitTime = 0;
    private long lastAttackTime = 0;

    public AutoLog() {
        super(EncryptedString.of("AutoLog"), EncryptedString.of("Automatically disconnects when a player is detected"),
                -1, Category.MISC);
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (this.mc.player == null || this.mc.world == null) {
            return;
        }

        if (this.mc.player.hurtTime > 0) {
            lastHitTime = System.currentTimeMillis();
        }

        if (this.mc.options.attackKey.isPressed()
                && this.mc.crosshairTarget != null
                && this.mc.crosshairTarget.getType() == HitResult.Type.ENTITY) {
            lastAttackTime = System.currentTimeMillis();
        }

        long timeSinceHit = (System.currentTimeMillis() - lastHitTime) / 50;
        long timeSinceAttack = (System.currentTimeMillis() - lastAttackTime) / 50;
        long timeSinceCombat = Math.min(timeSinceHit, timeSinceAttack);

        boolean inCombatCooldown = timeSinceCombat < 400;

        if (inCombatCooldown && (lastHitTime > 0 || lastAttackTime > 0)) {
            return;
        }

        int playerCount = 0;
        for (PlayerEntity player : this.mc.world.getPlayers()) {
            playerCount++;

            if (player == this.mc.player)
                continue;

            if (player.isSpectator())
                continue;

            if (this.mc.getNetworkHandler() != null && this.mc.getNetworkHandler().getConnection() != null) {
                this.mc.getNetworkHandler().getConnection()
                        .disconnect(Text.of("[AutoLog] Player detected: " + player.getName().getString()));
                this.toggle();
                return;
            }
        }
    }
}
