package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.ChunkDataEvent;
import radon.event.events.Render3DEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.BlockUtil;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.block.entity.TrappedChestBlockEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.item.Items;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class StashFinder extends Module {
    private static final int MIN_STASH_STORAGE = 50;

    private final NumberSetting storageThreshold = new NumberSetting(EncryptedString.of("Threshold"), 50.0D, 200.0D, 50.0D, 1.0D);
    private final BooleanSetting tracers = new BooleanSetting(EncryptedString.of("Tracers"), true);
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 0.0D, 255.0D, 54.0D, 1.0D);

    private final Map<ChunkPos, StashFinding> findings = new ConcurrentHashMap<>();

    public StashFinder() {
        super(EncryptedString.of("Stash Finder"),
                EncryptedString.of("Detects suspicious storage-heavy chunks and marks them in-world"),
                -1,
                Category.DONUT);
        this.addSettings(storageThreshold, tracers, alpha);
    }

    @Override
    public void onEnable() {
        findings.clear();
        if (mc.world == null || mc.player == null) {
            return;
        }

        BlockUtil.getLoadedChunks().forEach(this::scanChunk);
    }

    @Override
    public void onDisable() {
        findings.clear();
    }

    @EventListener
    public void onChunkData(ChunkDataEvent event) {
        if (mc.world == null) {
            return;
        }

        WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(event.packet.getChunkX(), event.packet.getChunkZ());
        if (chunk != null) {
            scanChunk(chunk);
        }
    }

    @EventListener
    public void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null || findings.isEmpty()) {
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
        List<StashFinding> orderedFindings = new ArrayList<>(findings.values());
        orderedFindings.sort(Comparator.comparingDouble(finding -> mc.player.squaredDistanceTo(
                finding.chunkPos().getCenterX(),
                mc.player.getY(),
                finding.chunkPos().getCenterZ())));

        Color fillColor = new Color(59, 130, 246, alpha.getIntValue());
        Color outlineColor = new Color(125, 211, 252, 220);
        int rendered = 0;
        int bottomY = mc.world.getBottomY();
        int topY = mc.world.getBottomY() + mc.world.getHeight();

        event.matrixStack.push();
        event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0F));

        for (StashFinding finding : orderedFindings) {
            if (rendered++ >= 12) {
                break;
            }

            double x = finding.chunkPos().getStartX() - cameraPos.x;
            double y = bottomY - cameraPos.y;
            double z = finding.chunkPos().getStartZ() - cameraPos.z;
            double maxY = topY - cameraPos.y;

            RenderUtils.renderFilledBox(event.matrixStack,
                    (float) x, (float) y, (float) z,
                    (float) (x + 16.0D), (float) maxY, (float) (z + 16.0D),
                    fillColor);
            RenderUtils.renderOutlinedBox(event.matrixStack,
                    (float) x, (float) y, (float) z,
                    (float) (x + 16.0D), (float) maxY, (float) (z + 16.0D),
                    outlineColor);

            if (tracers.getValue()) {
                RenderUtils.renderLine(event.matrixStack, outlineColor, tracerOrigin,
                        new Vec3d(x + 8.0D, mc.player.getY() - cameraPos.y, z + 8.0D));
            }
        }

        event.matrixStack.pop();
    }

    private void scanChunk(WorldChunk chunk) {
        int storageCount = 0;
        int spawnerCount = 0;

        for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
            if (blockEntity instanceof MobSpawnerBlockEntity) {
                spawnerCount++;
                continue;
            }

            if (blockEntity instanceof ChestBlockEntity
                    || blockEntity instanceof TrappedChestBlockEntity
                    || blockEntity instanceof BarrelBlockEntity
                    || blockEntity instanceof ShulkerBoxBlockEntity
                    || blockEntity instanceof EnderChestBlockEntity
                    || blockEntity instanceof HopperBlockEntity
                    || blockEntity instanceof AbstractFurnaceBlockEntity
                    || blockEntity instanceof DispenserBlockEntity) {
                storageCount++;
            }
        }

        int minimumStorage = Math.max(MIN_STASH_STORAGE, storageThreshold.getIntValue());
        ChunkPos chunkPos = chunk.getPos();
        if (storageCount < minimumStorage) {
            findings.remove(chunkPos);
            return;
        }

        if (!findings.containsKey(chunkPos)) {
            String subtitle = storageCount + " storage blocks" + (spawnerCount > 0 ? " + " + spawnerCount + " spawners" : "");
            CustomToast.show(Items.CHEST, "Stash Finder", subtitle);
        }

        findings.put(chunkPos, new StashFinding(chunkPos, storageCount, spawnerCount, storageCount + spawnerCount));
    }

    private record StashFinding(ChunkPos chunkPos, int storageCount, int spawnerCount, int total) {
    }
}
