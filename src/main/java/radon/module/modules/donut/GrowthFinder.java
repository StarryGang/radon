package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.Render3DEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

import java.awt.*;
import java.util.*;
import java.util.List;

public class GrowthFinder extends Module {
    private static final int SCAN_RADIUS = 8;
    private static final int CHUNKS_PER_TICK = 12;
    private static final int MIN_VINE_LENGTH = 6;
    private static final int MAX_VINE_SCAN_PER_CHUNK = 2;
    private static final double PLATE_HEIGHT = 0.08;

    private static final Color HIGH_SUSPICION_GRAY = new Color(135, 135, 135);
    private static final Color LOW_SUSPICION_GRAY = new Color(100, 100, 100);
    private static final Color SOURCE_PLATE_COLOR_BASE = new Color(203, 64, 255);
    private static final Color EXTREME_PLATE_COLOR_BASE = new Color(255, 198, 64);
    private final BooleanSetting renderVines = new BooleanSetting(EncryptedString.of("Render Vines"), true);
    private final BooleanSetting renderDripstone = new BooleanSetting(EncryptedString.of("Render Dripstone"), true);
    private final BooleanSetting renderBerries = new BooleanSetting(EncryptedString.of("Render Berries"), true);
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 0, 255, 80, 1);
    private final Set<ChunkPos> scannedChunks = new HashSet<>();
    private final Map<ChunkPos, SuspiciousGrowthData> suspiciousChunks = new HashMap<>();
    private final List<ChunkPos> scanQueue = new ArrayList<>();
    private final Map<ChunkPos, Double> sourceHistory = new HashMap<>();
    private ChunkPos lastQueueCenter = null;
    private int scanCursor = 0;
    private final List<ChunkPos> lockedBaseChunks = new ArrayList<>();

    public GrowthFinder() {
        super(EncryptedString.of("Growth Finder"),
                EncryptedString.of("Detects suspicious chunk loading patterns"), -1, Category.DONUT);
        this.addSettings(renderVines, renderDripstone, renderBerries, alpha);
    }

    @Override
    public void onEnable() {
        clearData();
    }

    @Override
    public void onDisable() {
        clearData();
    }

    private void clearData() {
        suspiciousChunks.clear();
        scannedChunks.clear();
        scanQueue.clear();
        scanCursor = 0;
        lastQueueCenter = null;
        lockedBaseChunks.clear();
        sourceHistory.clear();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null)
            return;

        ChunkPos playerChunk = new ChunkPos(mc.player.getBlockPos());
        rebuildScanQueueIfNeeded(playerChunk);
        processChunkBatch(mc.world);
        pruneFarChunks(playerChunk, SCAN_RADIUS);

        if (mc.world.getTime() % 20 == 0) {
            refreshLockedBaseChunk();
        }
    }

    private void rebuildScanQueueIfNeeded(ChunkPos playerChunk) {
        if (lastQueueCenter == null
                || playerChunk.x != lastQueueCenter.x || playerChunk.z != lastQueueCenter.z
                || scanCursor >= scanQueue.size()) {
            scanQueue.clear();
            for (int x = -SCAN_RADIUS; x <= SCAN_RADIUS; x++) {
                for (int z = -SCAN_RADIUS; z <= SCAN_RADIUS; z++) {
                    scanQueue.add(new ChunkPos(playerChunk.x + x, playerChunk.z + z));
                }
            }
            scanCursor = 0;
            lastQueueCenter = playerChunk;
        }
    }

    private void processChunkBatch(World world) {
        int processed = 0;
        while (scanCursor < scanQueue.size() && processed < CHUNKS_PER_TICK) {
            ChunkPos chunkPos = scanQueue.get(scanCursor++);
            if (scannedChunks.contains(chunkPos))
                continue;

            WorldChunk chunk = world.getChunkManager().getWorldChunk(chunkPos.x, chunkPos.z);
            if (chunk != null) {
                analyzeChunk(chunk, chunkPos);
                scannedChunks.add(chunkPos);
            }
            processed++;
        }
    }

    private void pruneFarChunks(ChunkPos playerChunk, int radius) {
        int maxDistance = radius + 2;
        int pX = playerChunk.x;
        int pZ = playerChunk.z;

        suspiciousChunks.entrySet().removeIf(entry -> Math.abs(entry.getKey().x - pX) > maxDistance
                || Math.abs(entry.getKey().z - pZ) > maxDistance);
        scannedChunks.removeIf(chunkPos -> Math.abs(chunkPos.x - pX) > maxDistance
                || Math.abs(chunkPos.z - pZ) > maxDistance);
    }

    private void refreshLockedBaseChunk() {
        if (suspiciousChunks.isEmpty()) {
            sourceHistory.clear();
            return;
        }

        for (SuspiciousGrowthData data : suspiciousChunks.values()) {
            ChunkPos sourceChunk = data.baseChunk;
            sourceHistory.merge(sourceChunk, (double) data.suspicionLevel, Double::sum);
        }

        sourceHistory.entrySet().removeIf(e -> {
            double val = e.getValue() * 0.95;
            e.setValue(val);
            return val < 0.5;
        });

        List<Map.Entry<ChunkPos, Double>> ranked = new ArrayList<>(sourceHistory.entrySet());
        ranked.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));

        lockedBaseChunks.clear();
        for (int i = 0; i < Math.min(2, ranked.size()); i++) {
            lockedBaseChunks.add(ranked.get(i).getKey());
        }
    }

    private void analyzeChunk(WorldChunk chunk, ChunkPos chunkPos) {
        int xStart = chunkPos.getStartX();
        int zStart = chunkPos.getStartZ();

        List<VineCluster> vineClusters = renderVines.getValue() ? detectTallGroundedVines(chunk, xStart, zStart)
                : Collections.emptyList();

        List<DripstoneCluster> dripstoneClusters = renderDripstone.getValue()
                ? detectMaxDripstoneClusters(chunk, xStart, zStart)
                : Collections.emptyList();
        List<BerryCluster> berryClusters = renderBerries.getValue() ? detectMaxGrownBerries(chunk, xStart, zStart)
                : Collections.emptyList();

        List<WeightedEvidence> evidencePoints = new ArrayList<>();
        double vineWeight = 0;
        int maxVineLength = 0;
        for (VineCluster cluster : vineClusters) {
            double weight = cluster.length;
            vineWeight += weight;
            if (cluster.length > maxVineLength) {
                maxVineLength = cluster.length;
            }
            evidencePoints.add(new WeightedEvidence(cluster.centroid(), weight));
        }

        double dripWeight = 0;
        for (DripstoneCluster cluster : dripstoneClusters) {
            dripWeight += 2.5;
            evidencePoints.add(new WeightedEvidence(cluster.center(), 2.5));
        }
        double berryWeight = 0;
        for (BerryCluster cluster : berryClusters) {
            berryWeight += 1.0;
            evidencePoints.add(new WeightedEvidence(cluster.pos, 1.0));
        }

        int suspicionLevel = (int) Math
                .round(vineWeight * 0.5 + dripWeight * 0.75 + berryWeight);
        if (suspicionLevel > 0) {
            BlockPos estimatedSource = calculateWeightedSource(evidencePoints, chunkPos);
            boolean isExtreme = maxVineLength >= 100;
            boolean isSource = maxVineLength >= 25;

            suspiciousChunks.put(chunkPos, new SuspiciousGrowthData(chunkPos, suspicionLevel,
                    new ChunkPos(estimatedSource), isExtreme, isSource, maxVineLength));
        } else {
            suspiciousChunks.remove(chunkPos);
        }
    }

    private List<VineCluster> detectTallGroundedVines(WorldChunk chunk, int xStart, int zStart) {
        List<VineCluster> clusters = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        int groundY = chunk.getBottomY();
        int tallClusters = 0;

        for (int x = xStart; x < xStart + 16; x += 2) {
            for (int z = zStart; z < zStart + 16; z += 2) {
                if (tallClusters >= MAX_VINE_SCAN_PER_CHUNK)
                    break;

                int y = chunk.getHeightmap(Heightmap.Type.MOTION_BLOCKING).get(x - xStart, z - zStart);
                while (y >= groundY) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (visited.contains(pos)) {
                        y--;
                        continue;
                    }

                    BlockState state = chunk.getBlockState(pos);
                    if (!isVineBlock(state.getBlock())) {
                        y--;
                        continue;
                    }

                    List<BlockPos> positions = new ArrayList<>();
                    BlockPos currTrace = pos;
                    while (currTrace.getY() >= groundY && isVineBlock(chunk.getBlockState(currTrace).getBlock())) {
                        visited.add(currTrace);
                        positions.add(currTrace);
                        currTrace = currTrace.down();
                    }

                    if (positions.size() >= MIN_VINE_LENGTH) {
                        clusters.add(new VineCluster(positions));
                        tallClusters++;
                    }
                    y = currTrace.getY() - 1;
                }
            }
        }
        return clusters;
    }

    private boolean isVineBlock(Block block) {
        return block instanceof VineBlock
                || block == Blocks.CAVE_VINES
                || block == Blocks.CAVE_VINES_PLANT
                || block == Blocks.WEEPING_VINES
                || block == Blocks.WEEPING_VINES_PLANT
                || block == Blocks.TWISTING_VINES
                || block == Blocks.TWISTING_VINES_PLANT;
    }

    private List<DripstoneCluster> detectMaxDripstoneClusters(WorldChunk chunk, int xStart, int zStart) {
        List<DripstoneCluster> clusters = new ArrayList<>();
        for (int x = xStart; x < xStart + 16; x += 4) {
            for (int z = zStart; z < zStart + 16; z += 4) {
                int heightmapY = chunk.getHeightmap(Heightmap.Type.MOTION_BLOCKING).get(x - xStart, z - zStart);
                for (int y = -64; y <= heightmapY; y += 4) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (chunk.getBlockState(pos).getBlock() instanceof PointedDripstoneBlock) {
                        clusters.add(new DripstoneCluster(pos));
                        break;
                    }
                }
            }
        }
        return clusters;
    }

    private List<BerryCluster> detectMaxGrownBerries(WorldChunk chunk, int xStart, int zStart) {
        List<BerryCluster> clusters = new ArrayList<>();
        for (int x = xStart; x < xStart + 16; x += 2) {
            for (int z = zStart; z < zStart + 16; z += 2) {
                int heightmapY = chunk.getHeightmap(Heightmap.Type.MOTION_BLOCKING).get(x - xStart, z - zStart);
                for (int y = heightmapY; y >= heightmapY - 5; y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    BlockState state = chunk.getBlockState(pos);
                    if (state.getBlock() instanceof SweetBerryBushBlock) {
                        try {
                            if (state.get(SweetBerryBushBlock.AGE) == 3) {
                                clusters.add(new BerryCluster(pos));
                            }
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }
        return clusters;
    }

    private BlockPos calculateWeightedSource(List<WeightedEvidence> evidencePoints, ChunkPos chunkPos) {
        if (evidencePoints.isEmpty())
            return new BlockPos(chunkPos.getStartX() + 8, 30, chunkPos.getStartZ() + 8);
        double sumX = 0, sumY = 0, sumZ = 0, sumW = 0;
        for (WeightedEvidence e : evidencePoints) {
            sumX += e.pos.getX() * e.weight;
            sumY += e.pos.getY() * e.weight;
            sumZ += e.pos.getZ() * e.weight;
            sumW += e.weight;
        }
        return new BlockPos((int) (sumX / sumW), (int) (sumY / sumW), (int) (sumZ / sumW));
    }

    @EventListener
    public void onRender3D(Render3DEvent event) {
        if (suspiciousChunks.isEmpty())
            return;

        net.minecraft.client.render.Camera cam = RenderUtils.getCamera();
        Vec3d camPos = cam.getPos();

        event.matrixStack.push();
        event.matrixStack.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(cam.getPitch()));
        event.matrixStack
                .multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(cam.getYaw() + 180.0f));

        RenderSystem.disableDepthTest();

        for (SuspiciousGrowthData data : suspiciousChunks.values()) {
            double startX = data.chunkPos.getStartX();
            double startZ = data.chunkPos.getStartZ();
            double y = 30.0;

            if (!(data.extreme || data.source)) {
                continue;
            }

            Color baseColor;
            if (data.extreme) {
                baseColor = EXTREME_PLATE_COLOR_BASE;
            } else if (data.source) {
                baseColor = SOURCE_PLATE_COLOR_BASE;
            } else if (data.suspicionLevel >= 5 || data.maxVineLength >= 4) {
                baseColor = HIGH_SUSPICION_GRAY;
            } else {
                baseColor = LOW_SUSPICION_GRAY;
            }

            Color finalColor = new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(),
                    alpha.getIntValue());

            RenderUtils.renderFilledBox(event.matrixStack,
                    (float) (startX - camPos.x), (float) (y - camPos.y), (float) (startZ - camPos.z),
                    (float) (startX + 16 - camPos.x), (float) (y + PLATE_HEIGHT - camPos.y),
                    (float) (startZ + 16 - camPos.z),
                    finalColor);
        }

        RenderSystem.enableDepthTest();
        event.matrixStack.pop();
    }

    private static class VineCluster {
        final int length;
        final List<BlockPos> positions;

        VineCluster(List<BlockPos> p) {
            positions = p;
            length = p.size();
        }

        BlockPos centroid() {
            long x = 0, y = 0, z = 0;
            for (BlockPos p : positions) {
                x += p.getX();
                y += p.getY();
                z += p.getZ();
            }
            return new BlockPos((int) (x / positions.size()), (int) (y / positions.size()),
                    (int) (z / positions.size()));
        }
    }

    private record DripstoneCluster(BlockPos center) {
    }

    private record BerryCluster(BlockPos pos) {
    }

    private record WeightedEvidence(BlockPos pos, double weight) {
    }

    private record SuspiciousGrowthData(ChunkPos chunkPos, int suspicionLevel, ChunkPos baseChunk, boolean extreme,
                                        boolean source, int maxVineLength) {
    }
}
