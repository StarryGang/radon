package radon.module.modules.render;

import radon.event.EventListener;
import radon.event.events.ChunkDataEvent;
import radon.event.events.Render3DEvent;
import radon.event.events.SetBlockStateEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.module.setting.Setting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.render.Camera;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.Chunk;

import java.awt.Color;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AmethystClusterESP extends Module {
    private final BooleanSetting tracers = new BooleanSetting(EncryptedString.of("Tracers"), true);
    private final BooleanSetting highlightChunks = new BooleanSetting(EncryptedString.of("Highlight Chunks"), true);
    private final NumberSetting clusterThreshold = new NumberSetting(EncryptedString.of("Threshold"), 1.0D, 40.0D, 15.0D, 1.0D);
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 0.0D, 255.0D, 140.0D, 1.0D);
    private final BooleanSetting chatFeedback = new BooleanSetting(EncryptedString.of("Chat Feedback"), false);

    private final Map<ChunkPos, ChunkData> chunkData = new ConcurrentHashMap<>();
    private final Set<BlockPos> clusterPositions = ConcurrentHashMap.newKeySet();
    private final Set<ChunkPos> flaggedChunks = ConcurrentHashMap.newKeySet();
    private final Map<ChunkPos, Long> notificationCooldowns = new ConcurrentHashMap<>();

    private ExecutorService threadPool;
    private long lastCleanup;
    private long lastReflag;
    private long lastRescan;

    public AmethystClusterESP() {
        super(EncryptedString.of("Amethyst ESP"), EncryptedString.of("Highlights rich amethyst cluster chunks."), -1, Category.RENDER);
        this.addSettings(new Setting[]{tracers, highlightChunks, clusterThreshold, alpha, chatFeedback});
    }

    @Override
    public void onEnable() {
        if (mc.world == null || mc.player == null) {
            return;
        }

        chunkData.clear();
        clusterPositions.clear();
        flaggedChunks.clear();
        notificationCooldowns.clear();
        lastCleanup = System.currentTimeMillis();
        threadPool = Executors.newFixedThreadPool(2);

        threadPool.submit(() -> {
            ChunkPos playerChunk = mc.player.getChunkPos();
            for (int x = -8; x <= 8; x++) {
                for (int z = -8; z <= 8; z++) {
                    if (!isEnabled() || mc.world == null) {
                        return;
                    }

                    int chunkX = playerChunk.x + x;
                    int chunkZ = playerChunk.z + z;
                    if (mc.world.isChunkLoaded(chunkX, chunkZ)) {
                        scanChunk(mc.world.getChunk(chunkX, chunkZ));
                    }
                }
            }
        });
    }

    @Override
    public void onDisable() {
        if (threadPool != null) {
            threadPool.shutdownNow();
            threadPool = null;
        }

        chunkData.clear();
        clusterPositions.clear();
        flaggedChunks.clear();
        notificationCooldowns.clear();
    }

    @EventListener
    public void onChunkLoad(ChunkDataEvent event) {
        if (threadPool == null || mc.world == null) {
            return;
        }

        threadPool.submit(() -> {
            if (mc.world.isChunkLoaded(event.packet.getChunkX(), event.packet.getChunkZ())) {
                scanChunk(mc.world.getChunk(event.packet.getChunkX(), event.packet.getChunkZ()));
            }
        });
    }

    @EventListener
    public void onBlockUpdate(SetBlockStateEvent event) {
        if (mc.world == null) {
            return;
        }

        BlockPos pos = event.pos;
        boolean isCluster = isAmethystGrowth(event.newState);
        ChunkPos chunkPos = new ChunkPos(pos);
        ChunkData data = chunkData.computeIfAbsent(chunkPos, ignored -> new ChunkData());

        if (isCluster) {
            if (clusterPositions.add(pos)) {
                data.clusters.add(pos);
                data.clusterCount++;
                evaluateChunk(chunkPos, data);
            }
            return;
        }

        if (clusterPositions.remove(pos) && data.clusters.remove(pos)) {
            data.clusterCount = Math.max(0, data.clusterCount - 1);
            evaluateChunk(chunkPos, data);
        }
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.player == null || threadPool == null) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastCleanup > 30_000L) {
            cleanup();
            lastCleanup = now;
        }

        if (now - lastReflag > 1_000L) {
            chunkData.forEach(this::evaluateChunk);
            lastReflag = now;
        }

        if (now - lastRescan > 2_000L) {
            lastRescan = now;
            threadPool.submit(() -> {
                ChunkPos playerChunk = mc.player.getChunkPos();
                for (int x = -8; x <= 8; x++) {
                    for (int z = -8; z <= 8; z++) {
                        if (!isEnabled() || mc.world == null) {
                            return;
                        }

                        int chunkX = playerChunk.x + x;
                        int chunkZ = playerChunk.z + z;
                        if (mc.world.isChunkLoaded(chunkX, chunkZ)) {
                            scanChunk(mc.world.getChunk(chunkX, chunkZ));
                        }
                    }
                }
            });
        }
    }

    @EventListener
    public void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null) {
            return;
        }

        Camera camera = RenderUtils.getCamera();
        Vec3d camPos = camera.getPos();
        Color clusterColor = new Color(59, 130, 246, alpha.getIntValue());
        Color chunkColor = new Color(37, 99, 235, 104);

        event.matrixStack.push();
        event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0F));

        if (highlightChunks.getValue()) {
            int rendered = 0;
            for (ChunkPos chunkPos : flaggedChunks) {
                if (rendered++ >= 24) {
                    break;
                }

                double x = chunkPos.getStartX() - camPos.x;
                double y = 45.0D - camPos.y;
                double z = chunkPos.getStartZ() - camPos.z;
                RenderUtils.renderFilledBox(event.matrixStack, (float) x, (float) y, (float) z,
                        (float) (x + 16.0D), (float) (y + 0.35D), (float) (z + 16.0D), chunkColor);
                RenderUtils.renderOutlinedBox(event.matrixStack, (float) x, (float) y, (float) z,
                        (float) (x + 16.0D), (float) (y + 0.35D), (float) (z + 16.0D), clusterColor);
            }
        }

        int renderedClusters = 0;
        for (BlockPos pos : clusterPositions) {
            if (renderedClusters++ >= 800) {
                break;
            }

            if (mc.player.squaredDistanceTo(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) > 65_536.0D) {
                continue;
            }

            double x = pos.getX() - camPos.x;
            double y = pos.getY() - camPos.y;
            double z = pos.getZ() - camPos.z;
            RenderUtils.renderFilledBox(event.matrixStack, (float) x, (float) y, (float) z,
                    (float) (x + 1.0D), (float) (y + 1.0D), (float) (z + 1.0D), clusterColor);
            RenderUtils.renderOutlinedBox(event.matrixStack, (float) x, (float) y, (float) z,
                    (float) (x + 1.0D), (float) (y + 1.0D), (float) (z + 1.0D), clusterColor);

            if (tracers.getValue()) {
                Vec3d origin = new Vec3d(0.0D, 0.0D, 150.0D)
                        .rotateX(-(float) Math.toRadians(camera.getPitch()))
                        .rotateY(-(float) Math.toRadians(camera.getYaw()));
                RenderUtils.renderLine(event.matrixStack, clusterColor, origin, new Vec3d(x + 0.5D, y + 0.5D, z + 0.5D));
            }
        }

        event.matrixStack.pop();
    }

    private void cleanup() {
        if (mc.player == null) {
            return;
        }

        ChunkPos playerChunk = mc.player.getChunkPos();
        chunkData.keySet().removeIf(chunkPos -> Math.abs(chunkPos.x - playerChunk.x) > 8 || Math.abs(chunkPos.z - playerChunk.z) > 8);
        flaggedChunks.removeIf(chunkPos -> Math.abs(chunkPos.x - playerChunk.x) > 8 || Math.abs(chunkPos.z - playerChunk.z) > 8);
        clusterPositions.removeIf(pos -> {
            ChunkPos chunkPos = new ChunkPos(pos);
            return Math.abs(chunkPos.x - playerChunk.x) > 8 || Math.abs(chunkPos.z - playerChunk.z) > 8;
        });
    }

    private void scanChunk(Chunk chunk) {
        if (chunk == null) {
            return;
        }

        ChunkPos chunkPos = chunk.getPos();
        ChunkData data = new ChunkData();
        int foundCount = 0;

        int topY = mc.world.getBottomY() + mc.world.getHeight();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                for (int y = chunk.getBottomY(); y < topY; y++) {
                    BlockPos pos = new BlockPos(chunkPos.getStartX() + x, y, chunkPos.getStartZ() + z);
                    if (isAmethystGrowth(chunk.getBlockState(pos))) {
                        data.clusters.add(pos);
                        foundCount++;
                    }
                }
            }
        }

        if (foundCount == 0) {
            chunkData.remove(chunkPos);
            flaggedChunks.remove(chunkPos);
            return;
        }

        data.clusterCount = foundCount;
        chunkData.put(chunkPos, data);
        clusterPositions.addAll(data.clusters);
        evaluateChunk(chunkPos, data);
    }

    private boolean isAmethystGrowth(BlockState state) {
        return state.isOf(Blocks.AMETHYST_CLUSTER)
                || state.isOf(Blocks.LARGE_AMETHYST_BUD)
                || state.isOf(Blocks.MEDIUM_AMETHYST_BUD)
                || state.isOf(Blocks.SMALL_AMETHYST_BUD);
    }

    private void evaluateChunk(ChunkPos chunkPos, ChunkData data) {
        boolean shouldFlag = data.clusterCount >= clusterThreshold.getIntValue();
        if (!shouldFlag) {
            flaggedChunks.remove(chunkPos);
            return;
        }

        if (!flaggedChunks.add(chunkPos)) {
            return;
        }

        long now = System.currentTimeMillis();
        if (notificationCooldowns.putIfAbsent(chunkPos, now) != null) {
            return;
        }

        mc.execute(() -> {
            CustomToast.show(Items.AMETHYST_SHARD, "Amethyst ESP", "Found " + data.clusterCount + " clusters");
            mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.7F, 0.8F));
            if (chatFeedback.getValue() && mc.player != null) {
                mc.player.sendMessage(Text.literal("[Amethyst ESP] Rich amethyst chunk found (" + data.clusterCount + " growths)"), false);
            }
        });
    }

    private static final class ChunkData {
        private final Set<BlockPos> clusters = ConcurrentHashMap.newKeySet();
        private int clusterCount;
    }
}
