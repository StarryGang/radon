package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.event.events.PostItemUseEvent;
import radon.mixin.MinecraftClientAccessor;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.*;

public class FastPlace extends Module {
    private final BooleanSetting onlyXP = new BooleanSetting("Only XP", false);
    private final BooleanSetting allowBlocks = new BooleanSetting("Blocks", true);
    private final BooleanSetting allowItems = new BooleanSetting("Items", true);
    private final NumberSetting useDelay = new NumberSetting("Delay", 0.0, 10.0, 0.0, 1.0);

    public FastPlace() {
        super(EncryptedString.of("Fast Place"), EncryptedString.of("Spams use action."), -1, Category.MISC);
        this.addSettings(this.onlyXP, this.allowBlocks, this.allowItems, this.useDelay);
    }

    @Override
    public void onEnable() {
        super.onEnable();
    }

    @Override
    public void onDisable() {
        super.onDisable();
    }

    @EventListener
    public void onPostItemUse(final PostItemUseEvent postItemUseEvent) {
        if (this.shouldApplyFastPlace()) {
            postItemUseEvent.cooldown = this.useDelay.getIntValue();
        }
    }

    @EventListener
    public void onTick(final TickEvent event) {
        if (!this.shouldApplyFastPlace()) {
            return;
        }

        MinecraftClientAccessor accessor = (MinecraftClientAccessor) this.mc;
        if (accessor.radon$getItemUseCooldown() > this.useDelay.getIntValue()) {
            accessor.radon$setItemUseCooldown(this.useDelay.getIntValue());
        }
    }

    private boolean shouldApplyFastPlace() {
        if (this.mc.player == null) {
            return false;
        }

        final ItemStack getMainHandStack = this.mc.player.getMainHandStack();
        final ItemStack getItemUseTime = this.mc.player.getOffHandStack();
        final Item item = getMainHandStack.getItem();
        final Item item2 = this.mc.player.getOffHandStack().getItem();
        if (!getMainHandStack.isOf(Items.EXPERIENCE_BOTTLE) && !getItemUseTime.isOf(Items.EXPERIENCE_BOTTLE)
                && this.onlyXP.getValue()) {
            return false;
        }
        if (!this.onlyXP.getValue()) {
            if (item instanceof BlockItem || item2 instanceof BlockItem) {
                if (!this.allowBlocks.getValue()) {
                    return false;
                }
            } else if (!this.allowItems.getValue()) {
                return false;
            }
        }
        if (item.getComponents().get(DataComponentTypes.FOOD) != null) {
            return false;
        }
        if (item2.getComponents().get(DataComponentTypes.FOOD) != null) {
            return false;
        }
        if (getMainHandStack.isOf(Items.RESPAWN_ANCHOR) || getMainHandStack.isOf(Items.GLOWSTONE)
                || getItemUseTime.isOf(Items.RESPAWN_ANCHOR) || getItemUseTime.isOf(Items.GLOWSTONE)) {
            return false;
        }
        if (item instanceof RangedWeaponItem || item2 instanceof RangedWeaponItem) {
            return false;
        }

        return true;
    }
}
