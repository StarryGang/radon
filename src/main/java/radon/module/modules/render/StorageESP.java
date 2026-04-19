package radon.module.modules.render;

import radon.event.EventListener;
import radon.event.events.Render3DEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.BlockUtil;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.EnchantingTableBlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.entity.PistonBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.block.entity.SmokerBlockEntity;
import net.minecraft.block.entity.TrappedChestBlockEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;

import java.awt.Color;

public final class StorageESP extends Module {
    private static final Color CHEST_COLOR = new Color(156, 91, 0);
    private static final Color TRAPPED_COLOR = new Color(200, 91, 0);
    private static final Color ENDER_COLOR = new Color(60, 132, 255);
    private static final Color SPAWNER_COLOR = new Color(92, 140, 255);
    private static final Color SHULKER_COLOR = new Color(37, 99, 235);
    private static final Color FURNACE_COLOR = new Color(125, 125, 125);
    private static final Color BARREL_COLOR = new Color(255, 140, 140);
    private static final Color ENCHANT_COLOR = new Color(80, 140, 255);
    private static final Color PISTON_COLOR = new Color(35, 226, 120);
    private static final Color HOPPER_COLOR = new Color(100, 200, 255);

    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 1.0, 255.0, 125.0, 1.0);
    private final BooleanSetting tracers = new BooleanSetting(EncryptedString.of("Tracers"), true)
            .setDescription(EncryptedString.of("Draws a line from your player to the storage block"));
    private final BooleanSetting chests = new BooleanSetting(EncryptedString.of("Chests"), true);
    private final BooleanSetting enderChests = new BooleanSetting(EncryptedString.of("Ender Chests"), true);
    private final BooleanSetting spawners = new BooleanSetting(EncryptedString.of("Spawners"), true);
    private final BooleanSetting shulkerBoxes = new BooleanSetting(EncryptedString.of("Shulker Boxes"), true);
    private final BooleanSetting furnaces = new BooleanSetting(EncryptedString.of("Furnaces"), true);
    private final BooleanSetting barrels = new BooleanSetting(EncryptedString.of("Barrels"), true);
    private final BooleanSetting enchant = new BooleanSetting(EncryptedString.of("Enchanting Tables"), true);
    private final BooleanSetting pistons = new BooleanSetting(EncryptedString.of("Pistons"), true);
    private final BooleanSetting hoppers = new BooleanSetting(EncryptedString.of("Hoppers"), false);

    public StorageESP() {
        super(EncryptedString.of("Storage ESP"),
                EncryptedString.of("Renders storage blocks through walls with configurable tracers"), -1,
                Category.RENDER);
        this.addSettings(this.alpha, this.tracers, this.chests, this.enderChests, this.spawners,
                this.shulkerBoxes, this.furnaces, this.barrels, this.enchant, this.pistons, this.hoppers);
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
        event.matrixStack.push();
        event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0f));

        for (final var chunk : BlockUtil.getLoadedChunks().toList()) {
            for (final BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                final Color color = getBlockEntityColor(blockEntity);
                if (color == null) {
                    continue;
                }

                final BlockPos blockPos = blockEntity.getPos();
                final double dx = blockPos.getX() - cameraPos.x;
                final double dy = blockPos.getY() - cameraPos.y;
                final double dz = blockPos.getZ() - cameraPos.z;

                RenderUtils.renderFilledBox(event.matrixStack,
                        (float) (dx + 0.0625D), (float) dy, (float) (dz + 0.0625D),
                        (float) (dx + 0.9375D), (float) (dy + 0.875D), (float) (dz + 0.9375D),
                        applyAlpha(color));

                if (this.tracers.getValue()) {
                    final Vec3d origin = new Vec3d(0, 0, 150)
                            .rotateX(-(float) Math.toRadians(camera.getPitch()))
                            .rotateY(-(float) Math.toRadians(camera.getYaw()));
                    RenderUtils.renderLine(event.matrixStack, color, origin, new Vec3d(dx + 0.5D, dy + 0.5D, dz + 0.5D));
                }
            }
        }

        event.matrixStack.pop();
    }

    private Color getBlockEntityColor(final BlockEntity blockEntity) {
        if (blockEntity instanceof TrappedChestBlockEntity && this.chests.getValue()) {
            return TRAPPED_COLOR;
        }
        if (blockEntity instanceof ChestBlockEntity && this.chests.getValue()) {
            return CHEST_COLOR;
        }
        if (blockEntity instanceof EnderChestBlockEntity && this.enderChests.getValue()) {
            return ENDER_COLOR;
        }
        if (blockEntity instanceof MobSpawnerBlockEntity && this.spawners.getValue()) {
            return SPAWNER_COLOR;
        }
        if (blockEntity instanceof ShulkerBoxBlockEntity && this.shulkerBoxes.getValue()) {
            return SHULKER_COLOR;
        }
        if ((blockEntity instanceof FurnaceBlockEntity
                || blockEntity instanceof BlastFurnaceBlockEntity
                || blockEntity instanceof SmokerBlockEntity) && this.furnaces.getValue()) {
            return FURNACE_COLOR;
        }
        if (blockEntity instanceof BarrelBlockEntity && this.barrels.getValue()) {
            return BARREL_COLOR;
        }
        if (blockEntity instanceof EnchantingTableBlockEntity && this.enchant.getValue()) {
            return ENCHANT_COLOR;
        }
        if (blockEntity instanceof PistonBlockEntity && this.pistons.getValue()) {
            return PISTON_COLOR;
        }
        if (blockEntity instanceof HopperBlockEntity && this.hoppers.getValue()) {
            return HOPPER_COLOR;
        }
        return null;
    }

    private Color applyAlpha(final Color color) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), this.alpha.getIntValue());
    }
}
