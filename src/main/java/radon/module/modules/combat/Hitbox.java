package radon.module.modules.combat;

import radon.event.EventListener;
import radon.event.events.TargetMarginEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.module.setting.Setting;
import radon.util.EncryptedString;
import net.minecraft.entity.player.PlayerEntity;

public final class Hitbox extends Module {
    private final NumberSetting expand = new NumberSetting(EncryptedString.of("Expand"), 0.0D, 2.0D, 0.5D, 0.05D);
    private final BooleanSetting enableRender = new BooleanSetting(EncryptedString.of("Enable Render"), true);

    public Hitbox() {
        super(EncryptedString.of("HitBox"), EncryptedString.of("Expands player targeting margin."), -1, Category.COMBAT);
        this.addSettings(new Setting[]{enableRender, expand});
    }

    @EventListener
    public void onTargetMargin(TargetMarginEvent event) {
        if (event.entity instanceof PlayerEntity) {
            event.cir.setReturnValue((float) expand.getValue());
        }
    }

    public double getHitboxExpansion() {
        return enableRender.getValue() ? expand.getValue() : 0.0D;
    }
}
