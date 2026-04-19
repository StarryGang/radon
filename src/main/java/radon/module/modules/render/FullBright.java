package radon.module.modules.render;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;

public final class FullBright extends Module {

    public FullBright() {
        super(EncryptedString.of("FullBright"), EncryptedString.of("Makes everything bright"), -1, Category.RENDER);
    }

    @Override
    public void onEnable() {
        super.onEnable();
    }

    @Override
    public void onDisable() {
        super.onDisable();
        if (this.mc.player != null) {
            this.mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
        }
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (this.mc.player == null) {
            return;
        }
        if (!this.mc.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
            this.mc.player.addStatusEffect(
                    new StatusEffectInstance(StatusEffects.NIGHT_VISION, 999999, 0, false, false, false));
        } else {
            StatusEffectInstance currentEffect = this.mc.player.getStatusEffect(StatusEffects.NIGHT_VISION);
            if (currentEffect != null && currentEffect.getDuration() < 200) {
                this.mc.player.addStatusEffect(
                        new StatusEffectInstance(StatusEffects.NIGHT_VISION, 999999, 0, false, false, false));
            }
        }
    }
}
