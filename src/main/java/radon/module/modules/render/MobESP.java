package radon.module.modules.render;

import radon.event.EventListener;
import radon.event.events.Render3DEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.DrownedEntity;
import net.minecraft.entity.mob.EvokerEntity;
import net.minecraft.entity.mob.PillagerEntity;
import net.minecraft.entity.mob.SkeletonEntity;
import net.minecraft.entity.mob.StrayEntity;
import net.minecraft.entity.mob.VindicatorEntity;
import net.minecraft.entity.mob.WitherSkeletonEntity;
import net.minecraft.entity.mob.ZombieVillagerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.awt.Color;

public final class MobESP extends Module {
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 0.0D, 255.0D, 110.0D, 1.0D);
    private final NumberSetting range = new NumberSetting(EncryptedString.of("Range"), 16.0D, 512.0D, 192.0D, 16.0D);
    private final BooleanSetting tracers = new BooleanSetting(EncryptedString.of("Tracers"), true);
    private final BooleanSetting villagers = new BooleanSetting(EncryptedString.of("Villagers"), true);
    private final BooleanSetting zombieVillagers = new BooleanSetting(EncryptedString.of("Zombie Villagers"), true);
    private final BooleanSetting skeletons = new BooleanSetting(EncryptedString.of("Skeletons"), true);
    private final BooleanSetting raidMobs = new BooleanSetting(EncryptedString.of("Raid Mobs"), true);
    private final BooleanSetting drownedTridents = new BooleanSetting(EncryptedString.of("Drowned Tridents"), true);

    public MobESP() {
        super(EncryptedString.of("Mob ESP"), EncryptedString.of("Highlights useful Donut-relevant mobs in one module."), -1, Category.RENDER);
        this.addSettings(alpha, range, tracers, villagers, zombieVillagers, skeletons, raidMobs, drownedTridents);
    }

    @EventListener
    public void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null) {
            return;
        }

        Camera camera = RenderUtils.getCamera();
        if (camera == null) {
            return;
        }

        Vec3d cameraPos = camera.getPos();
        Vec3d tracerOrigin = new Vec3d(0.0D, 0.0D, 150.0D)
                .rotateX(-(float) Math.toRadians(camera.getPitch()))
                .rotateY(-(float) Math.toRadians(camera.getYaw()));
        double maxRangeSq = range.getValue() * range.getValue();

        event.matrixStack.push();
        event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0F));

        for (Entity entity : mc.world.getEntities()) {
            if (entity == mc.player || mc.player.squaredDistanceTo(entity) > maxRangeSq) {
                continue;
            }

            Color accent = getEntityColor(entity);
            if (accent == null) {
                continue;
            }

            double x = MathHelper.lerp(event.tickDelta, entity.prevX, entity.getX()) - cameraPos.x;
            double y = MathHelper.lerp(event.tickDelta, entity.prevY, entity.getY()) - cameraPos.y;
            double z = MathHelper.lerp(event.tickDelta, entity.prevZ, entity.getZ()) - cameraPos.z;
            double halfWidth = Math.max(0.28D, entity.getWidth() * 0.5D);
            double height = Math.max(1.0D, entity.getHeight());
            Color fill = new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), alpha.getIntValue());
            Color outline = new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), Math.min(255, alpha.getIntValue() + 90));

            RenderUtils.renderFilledBox(event.matrixStack,
                    (float) (x - halfWidth), (float) y, (float) (z - halfWidth),
                    (float) (x + halfWidth), (float) (y + height), (float) (z + halfWidth),
                    fill);
            RenderUtils.renderOutlinedBox(event.matrixStack,
                    (float) (x - halfWidth), (float) y, (float) (z - halfWidth),
                    (float) (x + halfWidth), (float) (y + height), (float) (z + halfWidth),
                    outline);

            if (tracers.getValue()) {
                RenderUtils.renderLine(event.matrixStack, outline, tracerOrigin, new Vec3d(x, y + (height * 0.5D), z));
            }
        }

        event.matrixStack.pop();
    }

    private Color getEntityColor(Entity entity) {
        if (villagers.getValue() && entity instanceof VillagerEntity) {
            return new Color(82, 196, 102);
        }
        if (zombieVillagers.getValue() && entity instanceof ZombieVillagerEntity) {
            return new Color(241, 144, 52);
        }
        if (skeletons.getValue()) {
            if (entity instanceof StrayEntity) {
                return new Color(125, 211, 252);
            }
            if (entity instanceof WitherSkeletonEntity) {
                return new Color(107, 114, 128);
            }
            if (entity instanceof SkeletonEntity) {
                return new Color(229, 231, 235);
            }
        }
        if (raidMobs.getValue()) {
            if (entity instanceof EvokerEntity) {
                return new Color(168, 85, 247);
            }
            if (entity instanceof VindicatorEntity) {
                return new Color(239, 68, 68);
            }
            if (entity instanceof PillagerEntity) {
                return new Color(59, 130, 246);
            }
        }
        if (drownedTridents.getValue() && entity instanceof DrownedEntity drowned
                && (drowned.getMainHandStack().isOf(Items.TRIDENT) || drowned.getOffHandStack().isOf(Items.TRIDENT))) {
            return new Color(45, 212, 191);
        }
        return null;
    }
}
