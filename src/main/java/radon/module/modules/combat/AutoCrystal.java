package radon.module.modules.combat;

import radon.event.EventListener;
import radon.event.events.PreItemUseEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BindSetting;
import radon.module.setting.NumberSetting;
import radon.module.setting.Setting;
import radon.util.BlockUtil;
import radon.util.EncryptedString;
import radon.util.KeyUtils;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.mob.SlimeEntity;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;

public final class AutoCrystal extends Module {
    private final BindSetting activateKey = new BindSetting(EncryptedString.of("Activate Key"), 1, false)
            .setDescription(EncryptedString.of("Hold this bind to crystal quickly."));
    private final NumberSetting placeDelay = new NumberSetting(EncryptedString.of("Place Delay"), 0.0D, 20.0D, 0.0D, 1.0D);
    private final NumberSetting breakDelay = new NumberSetting(EncryptedString.of("Break Delay"), 0.0D, 20.0D, 0.0D, 1.0D);

    private int placeDelayCounter;
    private int breakDelayCounter;
    public boolean isActive;

    public AutoCrystal() {
        super(EncryptedString.of("Auto Crystal"), EncryptedString.of("Places and breaks end crystals while you hold the bind."), -1, Category.COMBAT);
        this.addSettings(new Setting[]{activateKey, placeDelay, breakDelay});
    }

    @Override
    public void onEnable() {
        resetCounters();
        isActive = false;
        super.onEnable();
    }

    @EventListener
    public void onTick(TickEvent tickEvent) {
        if (mc.player == null || mc.world == null || mc.currentScreen != null || mc.player.isUsingItem()) {
            return;
        }

        updateCounters();
        if (!isKeyActive()) {
            return;
        }

        if (mc.player.getMainHandStack().getItem() != Items.END_CRYSTAL) {
            return;
        }

        handleInteraction();
    }

    @EventListener
    public void onPreItemUse(PreItemUseEvent event) {
        if (mc.player == null || mc.world == null || mc.player.getMainHandStack().getItem() != Items.END_CRYSTAL) {
            return;
        }

        if (!(mc.crosshairTarget instanceof BlockHitResult blockHitResult)) {
            return;
        }

        BlockPos blockPos = blockHitResult.getBlockPos();
        if (BlockUtil.isBlockAtPosition(blockPos, Blocks.OBSIDIAN) || BlockUtil.isBlockAtPosition(blockPos, Blocks.BEDROCK)) {
            event.cancel();
        }
    }

    private void resetCounters() {
        placeDelayCounter = 0;
        breakDelayCounter = 0;
    }

    private void updateCounters() {
        if (placeDelayCounter > 0) {
            placeDelayCounter--;
        }
        if (breakDelayCounter > 0) {
            breakDelayCounter--;
        }
    }

    private boolean isKeyActive() {
        int key = activateKey.getValue();
        if (key != -1 && !KeyUtils.isKeyPressed(key)) {
            resetCounters();
            isActive = false;
            return false;
        }

        isActive = true;
        return true;
    }

    private void handleInteraction() {
        if (mc.crosshairTarget instanceof BlockHitResult blockHitResult) {
            handleBlockInteraction(blockHitResult);
            return;
        }

        if (mc.crosshairTarget instanceof EntityHitResult entityHitResult) {
            handleEntityInteraction(entityHitResult);
        }
    }

    private void handleBlockInteraction(BlockHitResult blockHitResult) {
        if (placeDelayCounter > 0) {
            return;
        }

        BlockPos blockPos = blockHitResult.getBlockPos();
        if (!(BlockUtil.isBlockAtPosition(blockPos, Blocks.OBSIDIAN) || BlockUtil.isBlockAtPosition(blockPos, Blocks.BEDROCK))) {
            return;
        }

        if (!isValidCrystalPlacement(blockPos)) {
            return;
        }

        BlockUtil.interactWithBlock(blockHitResult, true);
        placeDelayCounter = placeDelay.getIntValue();
    }

    private void handleEntityInteraction(EntityHitResult entityHitResult) {
        if (breakDelayCounter > 0) {
            return;
        }

        Entity entity = entityHitResult.getEntity();
        if (!(entity instanceof EndCrystalEntity) && !(entity instanceof SlimeEntity)) {
            return;
        }

        mc.interactionManager.attackEntity(mc.player, entity);
        mc.player.swingHand(Hand.MAIN_HAND);
        breakDelayCounter = breakDelay.getIntValue();
    }

    private boolean isValidCrystalPlacement(BlockPos blockPos) {
        BlockPos up = blockPos.up();
        if (!mc.world.isAir(up)) {
            return false;
        }

        int x = up.getX();
        int y = up.getY();
        int z = up.getZ();
        return mc.world.getOtherEntities(null, new Box(x, y, z, x + 1.0D, y + 2.0D, z + 1.0D)).isEmpty();
    }
}
