package radon.module.modules.combat;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.ModeSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import radon.util.InventoryUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

public final class ShieldBreaker extends Module {

    private final BooleanSetting switchBack = new BooleanSetting(EncryptedString.of("Switch Back"), true);
    private final ModeSetting<AxePriority> axePriority = new ModeSetting<>(EncryptedString.of("Axe Priority"),
            AxePriority.BEST, AxePriority.class);
    private final NumberSetting switchDelay = new NumberSetting(EncryptedString.of("Switch Delay (ms)"), 0.0, 500.0,
            150.0, 10.0);

    private boolean isBlockingState = false;
    private long firstDetectedTime = -1;

    private boolean hasAttacked = false;
    private boolean needsSwitchBack = false;
    private int previousSlot = -1;
    public ShieldBreaker() {
        super(EncryptedString.of("Shield Breaker"),
                EncryptedString.of("Automatically switches to an axe to break shields."), -1, Category.COMBAT);
        this.addSettings(this.switchBack, this.axePriority, this.switchDelay);
    }

    @Override
    public void onEnable() {
        this.resetState();
        super.onEnable();
    }

    @Override
    public void onDisable() {
        if (this.hasAttacked && this.switchBack.getValue() && this.needsSwitchBack && this.mc.player != null) {
            InventoryUtil.swap(this.previousSlot);
        }
        this.resetState();
        super.onDisable();
    }

    private void resetState() {
        this.isBlockingState = false;
        this.firstDetectedTime = -1;
        this.hasAttacked = false;
        this.needsSwitchBack = false;
        this.previousSlot = -1;
    }

    @EventListener
    public void onTick(final TickEvent event) {
        if (this.mc.player == null || this.mc.world == null)
            return;

        final PlayerEntity target = this.getTargetPlayer();

        if (target != null && target.isBlocking()) {
            if (!this.isBlockingState) {

                this.isBlockingState = true;
                this.firstDetectedTime = System.currentTimeMillis();
            }

            if (!this.hasAttacked
                    && System.currentTimeMillis() - this.firstDetectedTime >= this.switchDelay.getIntValue()) {
                final int bestAxe = this.findAxeSlot();
                if (bestAxe != -1) {
                    this.previousSlot = this.mc.player.getInventory().selectedSlot;
                    if (this.previousSlot != bestAxe) {
                        InventoryUtil.swap(bestAxe);
                        this.needsSwitchBack = true;
                    }

                    this.mc.interactionManager.attackEntity(this.mc.player, target);
                    this.mc.player.swingHand(net.minecraft.util.Hand.MAIN_HAND);
                    this.hasAttacked = true;
                }
            }
        } else {

            if (this.isBlockingState) {
                this.isBlockingState = false;
                this.firstDetectedTime = -1;
            }

            if (this.hasAttacked) {
                if (this.switchBack.getValue() && this.needsSwitchBack && this.previousSlot != -1) {
                    InventoryUtil.swap(this.previousSlot);
                }
                this.hasAttacked = false;
                this.needsSwitchBack = false;
                this.previousSlot = -1;
            }
        }
    }

    private PlayerEntity getTargetPlayer() {
        if (this.mc.crosshairTarget != null && this.mc.crosshairTarget.getType() == HitResult.Type.ENTITY) {
            final Entity entity = ((EntityHitResult) this.mc.crosshairTarget).getEntity();
            if (entity instanceof PlayerEntity player && player != this.mc.player) {
                return player;
            }
        }
        return null;
    }

    private int findAxeSlot() {
        if (this.axePriority.getValue() == AxePriority.BEST) {
            double bestDmg = -1.0;
            int bestSlot = -1;
            for (int i = 0; i < 9; ++i) {
                final ItemStack stack = this.mc.player.getInventory().getStack(i);
                if (stack.getItem() instanceof AxeItem axe) {
                    double dmg = getAxePriority(axe);
                    if (dmg > bestDmg) {
                        bestDmg = dmg;
                        bestSlot = i;
                    }
                }
            }
            return bestSlot;
        } else {

            final int current = this.mc.player.getInventory().selectedSlot;
            int nearestDist = 999;
            int bestSlot = -1;
            for (int i = 0; i < 9; ++i) {
                final ItemStack stack = this.mc.player.getInventory().getStack(i);
                if (stack.getItem() instanceof AxeItem) {
                    int dist = Math.abs(current - i);
                    if (dist < nearestDist) {
                        nearestDist = dist;
                        bestSlot = i;
                    }
                }
            }
            return bestSlot;
        }
    }

    private static double getAxePriority(final AxeItem axe) {
        if (axe == Items.NETHERITE_AXE) {
            return 6.0;
        }
        if (axe == Items.DIAMOND_AXE) {
            return 5.0;
        }
        if (axe == Items.IRON_AXE) {
            return 4.0;
        }
        if (axe == Items.STONE_AXE) {
            return 3.0;
        }
        if (axe == Items.GOLDEN_AXE) {
            return 2.0;
        }
        if (axe == Items.WOODEN_AXE) {
            return 1.0;
        }
        return 0.0;
    }

    public enum AxePriority {
        NEAREST, BEST
    }
}
