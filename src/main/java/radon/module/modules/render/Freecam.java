package radon.module.modules.render;

import radon.event.EventListener;
import radon.event.events.*;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import radon.util.KeyUtils;
import net.minecraft.client.option.Perspective;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3d;
import org.joml.Vector3dc;

public final class Freecam extends Module {
    public static Freecam instance;

    public final Vector3d currentPosition = new Vector3d();
    public final Vector3d previousPosition = new Vector3d();
    private final Vector3d velocity = new Vector3d();

    private final NumberSetting speed = new NumberSetting(EncryptedString.of("Speed"), 0.1, 50.0, 1.0, 0.1);
    private final BooleanSetting disableCulling = new BooleanSetting(EncryptedString.of("Disable Culling"), true);
    private final NumberSetting viewDistance = new NumberSetting(EncryptedString.of("View Distance"), 2.0, 32.0, 12.0,
            1.0);
    private final BooleanSetting smoothing = new BooleanSetting(EncryptedString.of("Smoothing"), true);
    private final NumberSetting lookSensitivity = new NumberSetting(EncryptedString.of("Look Sensitivity"), 0.1, 2.0,
            0.5, 0.05);

    public float yaw;
    public float pitch;
    public float previousYaw;
    public float previousPitch;

    private double savedSpeed;
    private double savedFovEffectScale;
    private boolean savedBobView;
    private int savedViewDistance;

    private Perspective currentPerspective;
    private boolean isMovingForward;
    private boolean isMovingBackward;
    private boolean isMovingRight;
    private boolean isMovingLeft;
    private boolean isMovingUp;
    private boolean isMovingDown;
    private long lastFrameTime;

    public Freecam() {
        super(EncryptedString.of("Freecam"), EncryptedString.of("Move freely without moving your player"), -1,
                Category.RENDER);
        this.addSettings(this.speed, this.disableCulling, this.viewDistance, this.smoothing, this.lookSensitivity);
        instance = this;
    }

    public static Freecam getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        if (this.mc.player == null || this.mc.world == null || this.mc.options == null) {
            this.toggle();
            return;
        }

        this.currentPerspective = this.mc.options.getPerspective();
        this.savedSpeed = this.speed.getValue();
        this.savedFovEffectScale = this.mc.options.getFovEffectScale().getValue();
        this.savedBobView = this.mc.options.getBobView().getValue();
        this.savedViewDistance = this.mc.options.getViewDistance().getValue();

        this.mc.options.getFovEffectScale().setValue(0.0);
        this.mc.options.getBobView().setValue(false);

        this.yaw = this.mc.player.getYaw();
        this.pitch = this.mc.player.getPitch();

        Vec3d eyePos = this.mc.player.getEyePos();
        this.currentPosition.set(eyePos.x, eyePos.y, eyePos.z);
        this.previousPosition.set(eyePos.x, eyePos.y, eyePos.z);

        this.mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);

        this.previousYaw = this.yaw;
        this.previousPitch = this.pitch;

        this.isMovingForward = this.mc.options.forwardKey.isPressed();
        this.isMovingBackward = this.mc.options.backKey.isPressed();
        this.isMovingRight = this.mc.options.rightKey.isPressed();
        this.isMovingLeft = this.mc.options.leftKey.isPressed();
        this.isMovingUp = this.mc.options.jumpKey.isPressed();
        this.isMovingDown = this.mc.options.sneakKey.isPressed();

        this.mc.options.forwardKey.setPressed(false);
        this.mc.options.backKey.setPressed(false);
        this.mc.options.rightKey.setPressed(false);
        this.mc.options.leftKey.setPressed(false);
        this.mc.options.jumpKey.setPressed(false);
        this.mc.options.sneakKey.setPressed(false);

        this.lastFrameTime = System.currentTimeMillis();

        this.velocity.set(0, 0, 0);

        if (this.mc.options != null && this.mc.worldRenderer != null) {
            this.mc.options.getViewDistance().setValue(this.viewDistance.getIntValue());
            this.mc.worldRenderer.reload();
        }

        super.onEnable();
    }

    @Override
    public void onDisable() {

        if (this.mc.options != null) {
            this.mc.options.forwardKey.setPressed(this.isMovingForward);
            this.mc.options.backKey.setPressed(this.isMovingBackward);
            this.mc.options.rightKey.setPressed(this.isMovingRight);
            this.mc.options.leftKey.setPressed(this.isMovingLeft);
            this.mc.options.jumpKey.setPressed(this.isMovingUp);
            this.mc.options.sneakKey.setPressed(this.isMovingDown);
        }

        this.previousPosition.set(this.currentPosition);
        this.previousYaw = this.yaw;
        this.previousPitch = this.pitch;

        this.speed.getValue(this.savedSpeed);

        if (this.mc.player != null) {
            this.mc.player.noClip = false;
        }

        if (this.currentPerspective != null && this.mc.options != null) {
            this.mc.options.setPerspective(this.currentPerspective);
        } else if (this.mc.options != null) {
            this.mc.options.setPerspective(Perspective.FIRST_PERSON);
        }

        if (this.mc.options != null && this.mc.worldRenderer != null) {
            this.mc.options.getFovEffectScale().setValue(this.savedFovEffectScale);
            this.mc.options.getBobView().setValue(this.savedBobView);
            this.mc.options.getViewDistance().setValue(this.savedViewDistance);
            this.mc.worldRenderer.reload();
        }

        super.onDisable();
    }

    @EventListener
    private void handleTickEvent(TickEvent tickEvent) {
        if (this.mc.player == null) {
            return;
        }

        if (this.mc.getCameraEntity() != null) {
            this.mc.getCameraEntity().noClip = true;
        }

        if (this.mc.options != null && this.mc.worldRenderer != null
                && this.mc.options.getViewDistance().getValue() != this.viewDistance.getIntValue()) {
            this.mc.options.getViewDistance().setValue(this.viewDistance.getIntValue());
            this.mc.worldRenderer.reload();
        }
    }

    @EventListener
    private void onChunkMarkClosed(ChunkMarkClosedEvent event) {
        if (this.disableCulling.getValue()) {
            event.cancel();
        }
    }

    @EventListener
    private void handleRenderTick(Render3DEvent event) {

        this.previousPosition.set(this.currentPosition);
        this.previousYaw = this.yaw;
        this.previousPitch = this.pitch;

        long currentTime = System.currentTimeMillis();
        float deltaTime = (float) (currentTime - this.lastFrameTime) / 1000.0f;
        this.lastFrameTime = currentTime;

        deltaTime = Math.min(deltaTime, 0.1f);
        if (deltaTime < 0.001f) {
            deltaTime = 0.016f;
        }

        Vec3d forward = Vec3d.fromPolar(0.0f, this.yaw);
        Vec3d right = Vec3d.fromPolar(0.0f, this.yaw + 90.0f);

        double moveX = 0.0;
        double moveY = 0.0;
        double moveZ = 0.0;

        double moveSpeed = this.speed.getValue() * 2.0;
        if (this.mc.options.sprintKey.isPressed()) {
            moveSpeed *= 2.0;
        }

        if (this.isMovingForward) {
            moveX += forward.x * moveSpeed;
            moveZ += forward.z * moveSpeed;
        }
        if (this.isMovingBackward) {
            moveX -= forward.x * moveSpeed;
            moveZ -= forward.z * moveSpeed;
        }
        if (this.isMovingRight) {
            moveX += right.x * moveSpeed;
            moveZ += right.z * moveSpeed;
        }
        if (this.isMovingLeft) {
            moveX -= right.x * moveSpeed;
            moveZ -= right.z * moveSpeed;
        }
        if (this.isMovingUp) {
            moveY += moveSpeed;
        }
        if (this.isMovingDown) {
            moveY -= moveSpeed;
        }

        double multiplier = 5.0;

        if (this.smoothing.getValue()) {
            double lerpFactor = 1.0 - Math.pow(0.001, deltaTime);
            this.velocity.x = MathHelper.lerp(lerpFactor, this.velocity.x, moveX * multiplier);
            this.velocity.y = MathHelper.lerp(lerpFactor, this.velocity.y, moveY * multiplier);
            this.velocity.z = MathHelper.lerp(lerpFactor, this.velocity.z, moveZ * multiplier);
        } else {
            this.velocity.set(moveX * multiplier, moveY * multiplier, moveZ * multiplier);
        }

        this.currentPosition.x += this.velocity.x * (double) deltaTime;
        this.currentPosition.y += this.velocity.y * (double) deltaTime;
        this.currentPosition.z += this.velocity.z * (double) deltaTime;
    }

    @EventListener
    public void onKey(KeyEvent keyEvent) {

        if (KeyUtils.isKeyPressed(292)) {
            return;
        }

        if (this.mc.options == null) {
            return;
        }

        if (this.mc.options.forwardKey.matchesKey(keyEvent.key, 0)) {
            this.isMovingForward = keyEvent.mode != 0;
            keyEvent.cancel();
        } else if (this.mc.options.backKey.matchesKey(keyEvent.key, 0)) {
            this.isMovingBackward = keyEvent.mode != 0;
            keyEvent.cancel();
        } else if (this.mc.options.rightKey.matchesKey(keyEvent.key, 0)) {
            this.isMovingRight = keyEvent.mode != 0;
            keyEvent.cancel();
        } else if (this.mc.options.leftKey.matchesKey(keyEvent.key, 0)) {
            this.isMovingLeft = keyEvent.mode != 0;
            keyEvent.cancel();
        } else if (this.mc.options.jumpKey.matchesKey(keyEvent.key, 0)) {
            this.isMovingUp = keyEvent.mode != 0;
            keyEvent.cancel();
        } else if (this.mc.options.sneakKey.matchesKey(keyEvent.key, 0)) {
            this.isMovingDown = keyEvent.mode != 0;
            keyEvent.cancel();
        }

    }

    @EventListener
    public void onMouseMove(MouseMoveEvent event) {
        if (this.mc.options == null) {
            return;
        }

        double sensitivity = this.mc.options.getMouseSensitivity().getValue() * 0.6 + 0.2;
        double baseSensitivity = (sensitivity * sensitivity * sensitivity * 8.0);

        double finalSensitivity = (baseSensitivity * this.lookSensitivity.getValue()) / 2.0;

        this.updateRotation(event.deltaX * finalSensitivity, event.deltaY * finalSensitivity);

        event.cancel();
    }

    @EventListener
    public void onMouseScroll(MouseScrolledEvent event) {

        double currentSpeed = this.speed.getValue();
        double scrollMultiplier = 0.5;

        if (currentSpeed > 10.0) {
            scrollMultiplier = 2.0;
        } else if (currentSpeed > 5.0) {
            scrollMultiplier = 1.0;
        }

        double newSpeed = currentSpeed + (event.amount * scrollMultiplier);

        newSpeed = MathHelper.clamp(newSpeed, 0.1, 100.0);

        this.speed.getValue(newSpeed);

        event.cancel();
    }

    public void updateRotation(double deltaYaw, double deltaPitch) {
        this.yaw += (float) deltaYaw;
        this.pitch += (float) deltaPitch;

        this.yaw = MathHelper.wrapDegrees(this.yaw);

        this.pitch = MathHelper.clamp(this.pitch, -90.0f, 90.0f);
    }

    public double getInterpolatedX(float partialTicks) {
        return MathHelper.lerp(partialTicks, this.previousPosition.x, this.currentPosition.x);
    }

    public double getInterpolatedY(float partialTicks) {
        return MathHelper.lerp(partialTicks, this.previousPosition.y, this.currentPosition.y);
    }

    public double getInterpolatedZ(float partialTicks) {
        return MathHelper.lerp(partialTicks, this.previousPosition.z, this.currentPosition.z);
    }

    public double getInterpolatedYaw(float partialTicks) {
        return MathHelper.lerp(partialTicks, this.previousYaw, this.yaw);
    }

    public double getInterpolatedPitch(float partialTicks) {
        return MathHelper.lerp(partialTicks, this.previousPitch, this.pitch);
    }
}
