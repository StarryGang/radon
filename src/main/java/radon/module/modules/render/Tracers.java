package radon.module.modules.render;

import radon.event.EventListener;
import radon.event.events.Render3DEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.awt.Color;

public final class Tracers extends Module {
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 0.0, 255.0, 210.0, 1.0);
    private final NumberSetting range = new NumberSetting(EncryptedString.of("Range"), 16.0, 512.0, 256.0, 16.0);

    public Tracers() {
        super(EncryptedString.of("Tracers"), EncryptedString.of("Draws lines to nearby players."), -1,
                Category.RENDER);
        this.addSettings(this.alpha, this.range);
    }

    @EventListener
    public void onRender3D(final Render3DEvent event) {
        if (this.mc.world == null || this.mc.player == null) {
            return;
        }

        final Camera camera = RenderUtils.getCamera();
        if (camera == null) {
            return;
        }

        final Vec3d cameraPos = camera.getPos();
        final double maxRangeSq = this.range.getValue() * this.range.getValue();
        final Color tracerColor = new Color(59, 130, 246, this.alpha.getIntValue());

        event.matrixStack.push();
        event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0f));

        final Vec3d origin = new Vec3d(0, 0, 150)
                .rotateX(-(float) Math.toRadians(camera.getPitch()))
                .rotateY(-(float) Math.toRadians(camera.getYaw()));

        for (final PlayerEntity player : this.mc.world.getPlayers()) {
            if (player == this.mc.player) {
                continue;
            }

            if (player.squaredDistanceTo(this.mc.player) > maxRangeSq) {
                continue;
            }

            final double x = MathHelper.lerp(event.tickDelta, player.prevX, player.getX()) - cameraPos.x;
            final double y = MathHelper.lerp(event.tickDelta, player.prevY, player.getY()) - cameraPos.y + 1.0D;
            final double z = MathHelper.lerp(event.tickDelta, player.prevZ, player.getZ()) - cameraPos.z;
            RenderUtils.renderLine(event.matrixStack, tracerColor, origin, new Vec3d(x, y, z));
        }

        event.matrixStack.pop();
    }
}
