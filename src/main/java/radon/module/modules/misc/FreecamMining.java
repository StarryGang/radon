package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.modules.render.Freecam;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class FreecamMining extends Module {
    private final NumberSetting reach = new NumberSetting(EncryptedString.of("Reach"), 1.0D, 6.0D, 5.0D, 0.1D);
    private boolean toggledFreecam;

    public FreecamMining() {
        super(EncryptedString.of("Freecam Mining"),
                EncryptedString.of("Uses the current freecam look direction for real-position mining"),
                -1,
                Category.MISC);
        this.addSettings(reach);
    }

    @Override
    public void onEnable() {
        Freecam freecam = Freecam.getInstance();
        toggledFreecam = false;
        if (freecam != null && !freecam.isEnabled()) {
            freecam.setEnabled(true);
            toggledFreecam = true;
        }
    }

    @Override
    public void onDisable() {
        releaseAttack();
        Freecam freecam = Freecam.getInstance();
        if (toggledFreecam && freecam != null && freecam.isEnabled()) {
            freecam.setEnabled(false);
        }
        toggledFreecam = false;
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.options == null) {
            releaseAttack();
            return;
        }

        Freecam freecam = Freecam.getInstance();
        if (freecam == null || !freecam.isEnabled() || mc.currentScreen != null) {
            releaseAttack();
            return;
        }

        Vec3d eyePos = mc.player.getEyePos();
        Vec3d lookVector = Vec3d.fromPolar(freecam.pitch, freecam.yaw);
        Vec3d targetVec = eyePos.add(lookVector.multiply(reach.getValue()));
        HitResult raycast = mc.world.raycast(new RaycastContext(
                eyePos,
                targetVec,
                RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE,
                mc.player
        ));

        if (raycast.getType() != HitResult.Type.BLOCK) {
            releaseAttack();
            return;
        }

        BlockHitResult blockHit = (BlockHitResult) raycast;
        KeyBinding.setKeyPressed(mc.options.attackKey.getDefaultKey(), true);
        mc.interactionManager.updateBlockBreakingProgress(blockHit.getBlockPos(), blockHit.getSide());
    }

    private void releaseAttack() {
        if (mc.options != null) {
            KeyBinding.setKeyPressed(mc.options.attackKey.getDefaultKey(), false);
        }
    }
}
