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
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.awt.*;

public final class PlayerESP extends Module {
    private static final Color RADON_PURPLE = new Color(124, 58, 237);
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 0.0, 255.0, 100.0, 1.0);
    private final NumberSetting range = new NumberSetting(EncryptedString.of("Range"), 32.0, 512.0, 256.0, 16.0)
            .getValue(EncryptedString.of("Maximum render distance for players"));
    private final BooleanSetting tracers = new BooleanSetting(EncryptedString.of("Tracers"), false)
            .setDescription(EncryptedString.of("Draws a line from your player to the other"));

    public PlayerESP() {
        super(EncryptedString.of("Player ESP"), EncryptedString.of("Renders players through walls"), -1,
                Category.RENDER);
        this.addSettings(this.alpha, this.range, this.tracers);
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
    public void onRender3D(final Render3DEvent render3DEvent) {
        if (this.mc.world == null || this.mc.player == null)
            return;

        Camera cam = RenderUtils.getCamera();
        Vec3d camPos = cam.getPos();
        Vec3d playerPos = this.mc.player.getPos();
        double maxRangeSq = range.getValue() * range.getValue();

        MatrixStack matrices = render3DEvent.matrixStack;
        matrices.push();

        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cam.getPitch()));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(cam.getYaw() + 180.0f));

        for (PlayerEntity player : this.mc.world.getPlayers()) {
            if (player == this.mc.player)
                continue;

            double distSq = player.squaredDistanceTo(playerPos);
            if (distSq > maxRangeSq)
                continue;

            double x = MathHelper.lerp(render3DEvent.tickDelta, player.prevX, player.getX()) - camPos.x;
            double y = MathHelper.lerp(render3DEvent.tickDelta, player.prevY, player.getY()) - camPos.y;
            double z = MathHelper.lerp(render3DEvent.tickDelta, player.prevZ, player.getZ()) - camPos.z;

            Color color = new Color(RADON_PURPLE.getRed(), RADON_PURPLE.getGreen(), RADON_PURPLE.getBlue(),
                    this.alpha.getIntValue());

            RenderUtils.renderFilledBox(matrices, (float) x - 0.3f, (float) y, (float) z - 0.3f,
                    (float) x + 0.3f,
                    (float) y + 2.0f, (float) z + 0.3f,
                    color);

            if (tracers.getValue()) {
                Vec3d centerRel = new Vec3d(x, y, z);

                Vec3d offset = new Vec3d(0, 0, 150)
                        .rotateX(-(float) Math.toRadians(cam.getPitch()))
                        .rotateY(-(float) Math.toRadians(cam.getYaw()));

                RenderUtils.renderLine(matrices,
                        new Color(RADON_PURPLE.getRed(), RADON_PURPLE.getGreen(), RADON_PURPLE.getBlue(), 255), offset,
                        centerRel);
            }
        }
        matrices.pop();
    }
}
