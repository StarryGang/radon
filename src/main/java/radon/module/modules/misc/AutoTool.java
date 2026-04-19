package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.AttackBlockEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import radon.util.InventoryUtil;
import net.minecraft.block.BambooBlock;
import net.minecraft.block.BambooShootBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.LeavesBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.*;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.BlockTags;

import java.util.function.Predicate;

public final class AutoTool extends Module {
    private boolean isToolSwapping;
    private int keybindCounter;
    private int selectedToolSlot;

    public AutoTool() {
        super(EncryptedString.of("Auto Tool"), EncryptedString.of("Automatically switches to best tool or weapon"),
                -1, Category.MISC);
    }

    public static double calculateToolEfficiency(final ItemStack itemStack, final BlockState blockState,
                                                 final Predicate<ItemStack> predicate) {
        if (!predicate.test(itemStack) || !isToolItemStack(itemStack)) {
            return -1.0;
        }
        if (!itemStack.isSuitableFor(blockState)
                && (!(itemStack.getItem() instanceof SwordItem) || (!(blockState.getBlock() instanceof BambooBlock)
                && !(blockState.getBlock() instanceof BambooShootBlock)))
                && (!(itemStack.getItem() instanceof ShearsItem) || !(blockState.getBlock() instanceof LeavesBlock))
                && !blockState.isIn(BlockTags.WOOL)) {
            return -1.0;
        }
        return 0.0 + itemStack.getMiningSpeedMultiplier(blockState) * 1000.0f;
    }

    public static boolean isToolItemStack(final ItemStack itemStack) {
        return isToolItem(itemStack.getItem());
    }

    public static boolean isToolItem(final Item item) {
        return item instanceof MiningToolItem || item instanceof ShearsItem;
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
    public void onTick(final TickEvent event) {
        if (this.mc.player == null || this.mc.world == null || this.mc.interactionManager == null) {
            return;
        }

        if (this.mc.options.attackKey.isPressed() && this.mc.targetedEntity != null) {
            this.switchToBestWeapon();
        }

        if (this.keybindCounter <= 0 && this.isToolSwapping && this.selectedToolSlot != -1) {
            InventoryUtil.swap(this.selectedToolSlot);
            this.isToolSwapping = false;
        } else {
            --this.keybindCounter;
        }
    }

    @EventListener
    public void handleAttackBlockEvent(final AttackBlockEvent attackBlockEvent) {
        final BlockState getBlockState = this.mc.world.getBlockState(attackBlockEvent.pos);
        final ItemStack getBlockEntity = this.mc.player.getMainHandStack();
        double n = -1.0;
        this.selectedToolSlot = -1;
        for (int i = 0; i < 9; ++i) {

            final double a = calculateToolEfficiency(this.mc.player.getInventory().getStack(i), getBlockState,
                    itemStack -> true);
            if (a >= 0.0) {
                if (a > n) {
                    this.selectedToolSlot = i;
                    n = a;
                }
            }
        }

        if (this.selectedToolSlot != -1) {

            if ((n > calculateToolEfficiency(getBlockEntity, getBlockState, itemStack2 -> true))
                    || !isToolItemStack(getBlockEntity)) {
                InventoryUtil.swap(this.selectedToolSlot);
            }
        }

    }

    private void switchToBestWeapon() {
        if (this.mc.player == null) {
            return;
        }

        int bestSlot = -1;
        double bestDamage = 0.0;

        for (int i = 0; i < 9; ++i) {
            ItemStack stack = this.mc.player.getInventory().getStack(i);
            if (stack.isEmpty()) {
                continue;
            }

            AttributeModifiersComponent modifiers = stack.get(DataComponentTypes.ATTRIBUTE_MODIFIERS);
            double damage = 0.0;

            if (modifiers != null) {
                for (AttributeModifiersComponent.Entry entry : modifiers.modifiers()) {
                    RegistryEntry<?> attribute = entry.attribute();
                    if (attribute == EntityAttributes.ATTACK_DAMAGE) {
                        damage += entry.modifier().value();
                    }
                }
            }

            if (damage > bestDamage) {
                bestDamage = damage;
                bestSlot = i;
            }
        }

        if (bestSlot != -1) {
            InventoryUtil.swap(bestSlot);
        }
    }

}
