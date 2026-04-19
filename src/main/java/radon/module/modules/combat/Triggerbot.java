package radon.module.modules.combat;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.MinMaxSetting;
import radon.module.setting.ModeSetting;
import radon.util.EncryptedString;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.SwordItem;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

public final class Triggerbot extends Module {

    private final MinMaxSetting delay = new MinMaxSetting(
            EncryptedString.of("Delay (ticks)"), 0.0, 20.0, 1.0, 9.0, 11.0);
    private final BooleanSetting onlyItem = new BooleanSetting(
            EncryptedString.of("Only Item"), false);
    private final ModeSetting<ItemFilter> itemFilter = new ModeSetting<>(
            EncryptedString.of("Item"), ItemFilter.SWORD, ItemFilter.class);
    private final BooleanSetting onlyCrit = new BooleanSetting(
            EncryptedString.of("Only Crit"), false);
    private final BooleanSetting checkShield = new BooleanSetting(
            EncryptedString.of("Check Shield"), false);

    private int delayCounter = 0;

    public Triggerbot() {
        super(
                EncryptedString.of("Triggerbot"),
                EncryptedString.of("Automatically attacks entities when crosshair is on them."),
                -1,
                Category.COMBAT);

        this.onlyItem.setLinkedSetting(this.itemFilter);

        this.addSettings(
                this.delay,
                this.onlyItem,
                this.itemFilter,
                this.onlyCrit,
                this.checkShield);
    }

    @Override
    public void onEnable() {
        this.delayCounter = 0;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        this.delayCounter = 0;
        super.onDisable();
    }

    @EventListener
    public void onTick(final TickEvent event) {
        if (this.mc.player == null || this.mc.world == null)
            return;
        if (this.mc.currentScreen != null)
            return;

        if (this.delayCounter > 0) {
            --this.delayCounter;
            return;
        }

        if (this.mc.crosshairTarget == null
                || this.mc.crosshairTarget.getType() != HitResult.Type.ENTITY) {
            return;
        }

        final EntityHitResult entityHitResult = (EntityHitResult) this.mc.crosshairTarget;
        final Entity entity = entityHitResult.getEntity();

        if (!(entity instanceof LivingEntity))
            return;
        if (entity == this.mc.player)
            return;

        if (this.mc.options.attackKey.isPressed())
            return;

        if (!this.passesFilters(entity))
            return;

        this.performAttack(entity);
        this.delayCounter = this.delay.getRandomIntInRange();
    }

    private boolean passesFilters(final Entity entity) {

        if (this.onlyItem.getValue() && !this.isCorrectItemHeld()) {
            return false;
        }

        if (this.onlyCrit.getValue() && !this.isValidCrit()) {
            return false;
        }

        if (this.checkShield.getValue() && entity instanceof LivingEntity target) {
            return !this.isHoldingShield(target);
        }

        return true;
    }

    private boolean isValidCrit() {
        final var p = this.mc.player;

        if (p.fallDistance <= 0.05f) {
            return false;
        }

        if (p.isOnGround()) {
            return false;
        }

        if (p.isTouchingWater() || p.isInLava() || p.isClimbing() || p.hasVehicle()) {
            return false;
        }

        return !p.isSprinting();
    }

    private boolean isCorrectItemHeld() {
        final ItemStack held = this.mc.player.getMainHandStack();
        return switch ((ItemFilter) this.itemFilter.getValue()) {
            case SWORD -> held.getItem() instanceof SwordItem;
            case AXE -> held.getItem() instanceof AxeItem;
            case HAND -> held.isEmpty() || held.getItem() == Items.AIR;
        };
    }

    private boolean isHoldingShield(final LivingEntity entity) {
        final ItemStack main = entity.getMainHandStack();
        final ItemStack off = entity.getOffHandStack();
        return main.getItem() == net.minecraft.item.Items.SHIELD
                || off.getItem() == net.minecraft.item.Items.SHIELD;
    }

    private void performAttack(final Entity target) {
        this.mc.interactionManager.attackEntity(this.mc.player, target);
        this.mc.player.swingHand(Hand.MAIN_HAND);
    }

    public enum ItemFilter {
        SWORD, AXE, HAND
    }
}
