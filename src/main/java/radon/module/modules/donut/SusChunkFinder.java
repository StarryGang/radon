package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.Render3DEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.Camera;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

import java.awt.*;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class SusChunkFinder extends Module {

    private static final Color RED = new Color(255, 0, 0, 100);
    private final Set<ChunkPos> flaggedChunks = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Map<ChunkPos, Long> scannedChunks = new ConcurrentHashMap<>();
    private final Map<ChunkPos, Long> lastFlagCheckTime = new ConcurrentHashMap<>();

    public SusChunkFinder() {
        super(
                EncryptedString.of("Sus Chunk Finder"),
                EncryptedString.of("Detects suspicious blocks below Y 15"),
                -1,
                Category.DONUT);
    }

    @Override
    public void onDisable() {
        this.flaggedChunks.clear();
        this.scannedChunks.clear();
        this.lastFlagCheckTime.clear();
    }

    @Override
    public void onEnable() {
        this.flaggedChunks.clear();
        this.scannedChunks.clear();
        this.lastFlagCheckTime.clear();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.world == null || mc.player == null)
            return;

        double y = mc.player.getY();
        if (y < 16.0 || y >= 17.0) {
            this.flaggedChunks.clear();
            this.scannedChunks.clear();
            this.lastFlagCheckTime.clear();
            return;
        }

        long now = System.currentTimeMillis();
        int renderDistance = mc.options.getViewDistance().getValue();
        ChunkPos playerChunkPos = mc.player.getChunkPos();

        for (int x = -renderDistance; x <= renderDistance; x++) {
            for (int z = -renderDistance; z <= renderDistance; z++) {
                WorldChunk chunk = mc.world.getChunk(playerChunkPos.x + x, playerChunkPos.z + z);
                if (chunk != null && !chunk.isEmpty()) {
                    ChunkPos pos = chunk.getPos();

                    if (!this.scannedChunks.containsKey(pos)) {
                        if (this.shouldFlag(chunk)) {
                            this.flaggedChunks.add(pos);
                        }
                        this.scannedChunks.put(pos, now);
                        this.lastFlagCheckTime.put(pos, now);
                    } else {
                        Long lastCheck = this.lastFlagCheckTime.get(pos);
                        if (lastCheck == null || now - lastCheck >= 1000) {
                            if (this.shouldFlag(chunk)) {
                                this.flaggedChunks.add(pos);
                            } else {
                                this.flaggedChunks.remove(pos);
                            }
                            this.lastFlagCheckTime.put(pos, now);
                        }
                    }
                }
            }
        }

        this.scannedChunks.keySet().removeIf(pos -> Math.abs(pos.x - playerChunkPos.x) > renderDistance + 1
                || Math.abs(pos.z - playerChunkPos.z) > renderDistance + 1);
        this.lastFlagCheckTime.keySet().removeIf(pos -> !this.scannedChunks.containsKey(pos));
        this.flaggedChunks.removeIf(pos -> !this.scannedChunks.containsKey(pos));
    }

    private boolean shouldFlag(WorldChunk chunk) {
        int bottomY = mc.world.getBottomY();
        int startY = 15;

        BlockPos.Mutable mutable = new BlockPos.Mutable();
        int startX = chunk.getPos().getStartX();
        int startZ = chunk.getPos().getStartZ();

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = startY; y >= bottomY; y--) {
                    mutable.set(startX + x, y, startZ + z);
                    Block block = chunk.getBlockState(mutable).getBlock();

                    if (block != Blocks.DEEPSLATE && block != Blocks.BEDROCK &&
                            block != Blocks.AIR && block != Blocks.CAVE_AIR && block != Blocks.VOID_AIR) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @EventListener
    public void onRender(Render3DEvent event) {
        if (mc.player == null || mc.world == null) {
            return;
        }

        if (this.flaggedChunks.isEmpty()) {
            return;
        }

        Camera cam = RenderUtils.getCamera();
        Vec3d camPos = RenderUtils.getCameraPos();

        int renderDistance = mc.options.getViewDistance().getValue();
        ChunkPos playerChunkPos = mc.player.getChunkPos();

        event.matrixStack.push();
        event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(cam.getPitch()));
        event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(cam.getYaw() + 180.0f));

        for (int cx = -renderDistance; cx <= renderDistance; cx++) {
            for (int cz = -renderDistance; cz <= renderDistance; cz++) {
                ChunkPos pos = new ChunkPos(playerChunkPos.x + cx, playerChunkPos.z + cz);

                boolean isScanned = this.scannedChunks.containsKey(pos);
                boolean isFlagged = this.flaggedChunks.contains(pos);

                if (!isScanned || isFlagged) {
                    double x1 = pos.getStartX() - camPos.x;
                    double z1 = pos.getStartZ() - camPos.z;
                    double x2 = x1 + 16;
                    double z2 = z1 + 16;
                    double y = 40.0 - camPos.y;

                    RenderUtils.renderFilledBox(
                            event.matrixStack,
                            (float) x1, (float) y, (float) z1,
                            (float) x2, (float) (y + 0.2), (float) z2,
                            RED);
                }
            }
        }

        event.matrixStack.pop();
    }
}
