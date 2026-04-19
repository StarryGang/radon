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
import net.minecraft.block.BeehiveBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.client.render.Camera;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.TraderLlamaEntity;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

import java.awt.Color;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class SusESP extends Module {
    private final BooleanSetting beeHives = new BooleanSetting(EncryptedString.of("Bee Hives"), true);
    private final BooleanSetting sweetBerries = new BooleanSetting(EncryptedString.of("Sweet Berries"), true);
    private final BooleanSetting longVines = new BooleanSetting(EncryptedString.of("Long Vines"), true);
    private final BooleanSetting wanderingESP = new BooleanSetting(EncryptedString.of("Wandering ESP"), true);
    private final BooleanSetting llamaESP = new BooleanSetting(EncryptedString.of("Llama ESP"), true);
    private final BooleanSetting tracers = new BooleanSetting(EncryptedString.of("Tracers"), true);
    private final BooleanSetting toastFeedback = new BooleanSetting(EncryptedString.of("Toast"), true);
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 0.0D, 255.0D, 138.0D, 1.0D);
    private final NumberSetting scanRadius = new NumberSetting(EncryptedString.of("Scan Radius"), 1.0D, 8.0D, 3.0D, 1.0D);
    private final NumberSetting maxRendered = new NumberSetting(EncryptedString.of("Max Rendered"), 8.0D, 160.0D, 42.0D, 1.0D);
    private final NumberSetting minVineLength = new NumberSetting(EncryptedString.of("Vine Length"), 6.0D, 40.0D, 18.0D, 1.0D);

    private final Map<ChunkPos, ChunkHighlights> chunkHighlights = new ConcurrentHashMap<>();
    private final Set<UUID> detectedTraders = ConcurrentHashMap.newKeySet();
    private final Set<UUID> detectedLlamas = ConcurrentHashMap.newKeySet();
    private final Set<String> notifiedFindings = ConcurrentHashMap.newKeySet();

    private ExecutorService scannerThread;
    private Future<?> currentScanTask;
    private long lastScanAt;
    private long lastCleanupAt;

    public SusESP() {
        super(EncryptedString.of("Sus ESP"),
                EncryptedString.of("Optimized suspicious-tell ESP for Donut with cached chunk scanning and cleaner visuals."),
                -1,
                Category.RENDER);
        this.addSettings(new Setting[]{
                beeHives,
                sweetBerries,
                longVines,
                wanderingESP,
                llamaESP,
                tracers,
                toastFeedback,
                alpha,
                scanRadius,
                maxRendered,
                minVineLength
        });
    }

    @Override
    public void onEnable() {
        clearCaches();
        scannerThread = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "Radon-SusESP");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        scheduleScan(true);
    }

    @Override
    public void onDisable() {
        if (scannerThread != null) {
            scannerThread.shutdownNow();
            scannerThread = null;
        }
        currentScanTask = null;
        clearCaches();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.world == null || mc.player == null) {
            return;
        }

        updateEntityFindings();

        long now = System.currentTimeMillis();
        if (now - lastScanAt >= 2000L) {
            scheduleScan(false);
            lastScanAt = now;
        }

        if (now - lastCleanupAt >= 2500L) {
            cleanupFarChunks();
            lastCleanupAt = now;
        }
    }

    @EventListener
    public void onChunkData(ChunkDataEvent event) {
        chunkHighlights.remove(new ChunkPos(event.packet.getChunkX(), event.packet.getChunkZ()));
        scheduleScan(false);
    }

    @EventListener
    public void onBlockUpdate(SetBlockStateEvent event) {
        chunkHighlights.remove(new ChunkPos(event.pos));
        if (isRelevantBlock(event.newState) || isRelevantBlock(event.oldState)) {
            scheduleScan(false);
        }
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
        int maxBlockRenderCount = maxRendered.getIntValue();

        List<BlockMarker> markers = collectBlockMarkers();
        markers.sort(Comparator.comparingDouble(marker -> mc.player.squaredDistanceTo(
                marker.pos().getX() + 0.5D,
                marker.pos().getY() + 0.5D,
                marker.pos().getZ() + 0.5D)));

        event.matrixStack.push();
        event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0F));

        int rendered = 0;
        for (BlockMarker marker : markers) {
            if (rendered++ >= maxBlockRenderCount) {
                break;
            }

            double x = marker.pos().getX() - cameraPos.x;
            double y = marker.pos().getY() - cameraPos.y;
            double z = marker.pos().getZ() - cameraPos.z;
            int pulsedAlpha = getPulsedAlpha(marker.pos().asLong());
            Color fill = withAlpha(marker.color(), pulsedAlpha);
            Color outline = withAlpha(marker.color(), 245);

            RenderUtils.renderFilledBox(event.matrixStack, (float) x, (float) y, (float) z,
                    (float) (x + 1.0D), (float) (y + 1.0D), (float) (z + 1.0D), fill);
            RenderUtils.renderOutlinedBox(event.matrixStack, (float) x, (float) y, (float) z,
                    (float) (x + 1.0D), (float) (y + 1.0D), (float) (z + 1.0D), outline);

            if (tracers.getValue()) {
                RenderUtils.renderLine(event.matrixStack, outline, tracerOrigin, new Vec3d(x + 0.5D, y + 0.5D, z + 0.5D));
            }
        }

        renderEntityMarkers(event, cameraPos, tracerOrigin, detectedTraders, 0.3D, 2.0D, new Color(59, 130, 246));
        renderEntityMarkers(event, cameraPos, tracerOrigin, detectedLlamas, 0.4D, 1.8D, new Color(14, 165, 233));

        event.matrixStack.pop();
    }

    private void scheduleScan(boolean force) {
        if (mc.world == null || mc.player == null || scannerThread == null || scannerThread.isShutdown()) {
            return;
        }

        if (!force && currentScanTask != null && !currentScanTask.isDone()) {
            return;
        }

        currentScanTask = scannerThread.submit(this::scanNearbyChunks);
    }

    private void scanNearbyChunks() {
        if (mc.world == null || mc.player == null) {
            return;
        }

        int radius = getEffectiveScanRadius();
        ChunkPos playerChunk = mc.player.getChunkPos();

        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(playerChunk.x + x, playerChunk.z + z);
                if (chunk == null) {
                    continue;
                }

                ChunkHighlights highlights = scanChunk(chunk);
                if (highlights.isEmpty()) {
                    chunkHighlights.remove(chunk.getPos());
                } else {
                    chunkHighlights.put(chunk.getPos(), highlights);
                }
            }
        }
    }

    private ChunkHighlights scanChunk(WorldChunk chunk) {
        ChunkHighlights highlights = new ChunkHighlights();

        if (beeHives.getValue()) {
            for (BlockPos pos : chunk.getBlockEntityPositions()) {
                BlockState state = chunk.getBlockState(pos);
                if (isFullBeeHive(state)) {
                    BlockPos immutable = pos.toImmutable();
                    highlights.beeHives.add(immutable);
                    notifyFinding("hive:" + immutable.asLong(), Items.BEEHIVE, "Sus ESP", "Full hive detected");
                }
            }
        }

        int startX = chunk.getPos().getStartX();
        int startZ = chunk.getPos().getStartZ();
        int berryMinY = Math.max(chunk.getBottomY(), 48);
        int berryMaxY = Math.min(chunk.getBottomY() + chunk.getHeight() - 1, 120);
        int vineMinY = Math.max(chunk.getBottomY(), 32);
        int vineMaxY = Math.min(chunk.getBottomY() + chunk.getHeight() - 1, 180);
        if (sweetBerries.getValue()) {
            for (int x = startX; x < startX + 16; x++) {
                for (int z = startZ; z < startZ + 16; z++) {
                    for (int y = berryMinY; y <= berryMaxY; y++) {
                        BlockPos pos = new BlockPos(x, y, z);
                        BlockState state = chunk.getBlockState(pos);
                        if (isMatureBerryBush(state)) {
                            BlockPos immutable = pos.toImmutable();
                            highlights.sweetBerries.add(immutable);
                            notifyFinding("berry:" + immutable.asLong(), Items.SWEET_BERRIES, "Sus ESP", "Berry patch detected");
                        }
                    }
                }
            }
        }

        if (longVines.getValue()) {
            for (int x = startX; x < startX + 16; x++) {
                for (int z = startZ; z < startZ + 16; z++) {
                    for (int y = vineMinY; y <= vineMaxY; y++) {
                        BlockPos pos = new BlockPos(x, y, z);
                        BlockState state = chunk.getBlockState(pos);
                        if (isLongVineTop(state, pos)) {
                            BlockPos immutable = pos.toImmutable();
                            highlights.longVines.add(immutable);
                            notifyFinding("vine:" + immutable.asLong(), Items.VINE, "Sus ESP", "Long vine chain detected");
                        }
                    }
                }
            }
        }

        return highlights;
    }

    private void updateEntityFindings() {
        Set<UUID> currentTraders = ConcurrentHashMap.newKeySet();
        Set<UUID> currentLlamas = ConcurrentHashMap.newKeySet();

        for (Entity entity : mc.world.getEntities()) {
            if (wanderingESP.getValue() && entity instanceof WanderingTraderEntity) {
                currentTraders.add(entity.getUuid());
                notifyFinding("trader:" + entity.getUuid(), Items.EMERALD, "Sus ESP", "Wandering trader detected");
            }

            if (llamaESP.getValue() && entity instanceof TraderLlamaEntity) {
                currentLlamas.add(entity.getUuid());
                notifyFinding("llama:" + entity.getUuid(), Items.LEAD, "Sus ESP", "Trader llama detected");
            }
        }

        detectedTraders.clear();
        detectedTraders.addAll(currentTraders);
        detectedLlamas.clear();
        detectedLlamas.addAll(currentLlamas);
    }

    private void renderEntityMarkers(Render3DEvent event, Vec3d cameraPos, Vec3d tracerOrigin,
                                     Set<UUID> uuids, double halfWidth, double height, Color color) {
        for (UUID uuid : uuids) {
            Entity entity = findEntity(uuid);
            if (entity == null) {
                continue;
            }

            double x = MathHelper.lerp(event.tickDelta, entity.prevX, entity.getX()) - cameraPos.x;
            double y = MathHelper.lerp(event.tickDelta, entity.prevY, entity.getY()) - cameraPos.y;
            double z = MathHelper.lerp(event.tickDelta, entity.prevZ, entity.getZ()) - cameraPos.z;
            int pulsedAlpha = getPulsedAlpha(uuid.hashCode());
            Color fill = withAlpha(color, pulsedAlpha);
            Color outline = withAlpha(color, 245);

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
    }

    private List<BlockMarker> collectBlockMarkers() {
        List<BlockMarker> markers = new ArrayList<>();
        for (ChunkHighlights highlights : chunkHighlights.values()) {
            for (BlockPos pos : highlights.beeHives) {
                markers.add(new BlockMarker(pos, new Color(96, 165, 250)));
            }
            for (BlockPos pos : highlights.sweetBerries) {
                markers.add(new BlockMarker(pos, new Color(14, 165, 233)));
            }
            for (BlockPos pos : highlights.longVines) {
                markers.add(new BlockMarker(pos, new Color(37, 99, 235)));
            }
        }
        return markers;
    }

    private void cleanupFarChunks() {
        if (mc.player == null) {
            return;
        }

        int radius = getEffectiveScanRadius() + 1;
        ChunkPos playerChunk = mc.player.getChunkPos();
        chunkHighlights.keySet().removeIf(chunkPos -> Math.abs(chunkPos.x - playerChunk.x) > radius || Math.abs(chunkPos.z - playerChunk.z) > radius);
    }

    private int getEffectiveScanRadius() {
        int viewDistance = mc.options.getViewDistance().getValue();
        return Math.max(1, Math.min(scanRadius.getIntValue(), viewDistance + 1));
    }

    private boolean isRelevantBlock(BlockState state) {
        if (state == null) {
            return false;
        }

        return state.isOf(Blocks.BEEHIVE)
                || state.isOf(Blocks.BEE_NEST)
                || state.isOf(Blocks.SWEET_BERRY_BUSH)
                || state.isOf(Blocks.VINE);
    }

    private boolean isFullBeeHive(BlockState state) {
        return (state.isOf(Blocks.BEEHIVE) || state.isOf(Blocks.BEE_NEST))
                && state.contains(BeehiveBlock.HONEY_LEVEL)
                && state.get(BeehiveBlock.HONEY_LEVEL) == 5;
    }

    private boolean isMatureBerryBush(BlockState state) {
        return state.isOf(Blocks.SWEET_BERRY_BUSH)
                && state.contains(SweetBerryBushBlock.AGE)
                && state.get(SweetBerryBushBlock.AGE) >= 3;
    }

    private boolean isLongVineTop(BlockState state, BlockPos pos) {
        if (!state.isOf(Blocks.VINE) || mc.world == null || mc.world.getBlockState(pos.up()).isOf(Blocks.VINE)) {
            return false;
        }

        int length = 1;
        BlockPos cursor = pos.down();
        while (length < 64 && mc.world.getBlockState(cursor).isOf(Blocks.VINE)) {
            length++;
            cursor = cursor.down();
        }

        return length >= minVineLength.getIntValue();
    }

    private void notifyFinding(String key, net.minecraft.item.Item icon, String title, String subtitle) {
        if (!toastFeedback.getValue() || !notifiedFindings.add(key)) {
            return;
        }

        mc.execute(() -> {
            CustomToast.show(icon, title, subtitle);
            mc.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, 0.65F, 0.85F));
        });
    }

    private int getPulsedAlpha(long seed) {
        double base = alpha.getValue();
        double pulse = 0.85D + (0.15D * Math.sin((System.currentTimeMillis() / 220.0D) + seed));
        return (int) MathHelper.clamp(base * pulse, 35.0D, 255.0D);
    }

    private Color withAlpha(Color color, int alphaValue) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), MathHelper.clamp(alphaValue, 0, 255));
    }

    private Entity findEntity(UUID uuid) {
        for (Entity entity : mc.world.getEntities()) {
            if (entity.getUuid().equals(uuid)) {
                return entity;
            }
        }
        return null;
    }

    private void clearCaches() {
        chunkHighlights.clear();
        detectedTraders.clear();
        detectedLlamas.clear();
        notifiedFindings.clear();
    }

    private record BlockMarker(BlockPos pos, Color color) {
    }

    private static final class ChunkHighlights {
        private final Set<BlockPos> beeHives = new LinkedHashSet<>();
        private final Set<BlockPos> sweetBerries = new LinkedHashSet<>();
        private final Set<BlockPos> longVines = new LinkedHashSet<>();

        private boolean isEmpty() {
            return beeHives.isEmpty()
                    && sweetBerries.isEmpty()
                    && longVines.isEmpty();
        }
    }
}
