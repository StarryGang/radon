package radon.module.modules.render;

import com.mojang.blaze3d.systems.RenderSystem;
import radon.event.EventListener;
import radon.event.events.Render3DEvent;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import radon.util.RenderUtils;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class LightESP extends Module {
    private static final int CHUNK_RADIUS = 10;
    private static final int MIN_Y = -64;
    private static final int MAX_Y = -35;
    private static final int MIN_LIGHT_LEVEL = 5;
    private static final long SCAN_COOLDOWN = 1800L;

    private final NumberSetting red = new NumberSetting(EncryptedString.of("Red"), 0, 255, 255, 1);
    private final NumberSetting green = new NumberSetting(EncryptedString.of("Green"), 0, 255, 255, 1);
    private final NumberSetting blue = new NumberSetting(EncryptedString.of("Blue"), 0, 255, 0, 1);
    private final NumberSetting black = new NumberSetting(EncryptedString.of("Black"), 0, 255, 0, 1);
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Alpha"), 0, 255, 100, 1);

    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread worker = new Thread(runnable, "Radon-LightESP");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        return worker;
    });
    private final AtomicBoolean isScanning = new AtomicBoolean(false);

    private volatile Map<Integer, List<BlockPos>> groupedLights = new HashMap<>();
    private volatile Set<BlockPos> allLightPositions = new HashSet<>();
    private long lastScanTime = 0L;

    public LightESP() {
        super(EncryptedString.of("Light ESP"),
                EncryptedString.of("Shows exposed block-light pockets from Y=-64 to Y=-35"),
                -1, Category.RENDER);
        this.addSettings(red, green, blue, black, alpha);
    }

    private static boolean shouldRenderBlock(BlockPos pos, Set<BlockPos> allLightPositions) {
        for (Direction dir : Direction.values()) {
            if (!allLightPositions.contains(pos.offset(dir))) return true;
        }
        return false;
    }

    private static void renderExposedFaces(BufferBuilder buffer, Matrix4f matrix,
                                           float x, float y, float z,
                                           BlockPos currentPos, Set<BlockPos> allLightPositions,
                                           float r, float g, float b, float a) {
        if (!allLightPositions.contains(currentPos.down())) {
            buffer.vertex(matrix, x, y, z).color(r, g, b, a);
            buffer.vertex(matrix, x, y, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y, z).color(r, g, b, a);
        }
        if (!allLightPositions.contains(currentPos.up())) {
            buffer.vertex(matrix, x, y + 1.0f, z).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y + 1.0f, z).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y + 1.0f, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x, y + 1.0f, z + 1.0f).color(r, g, b, a);
        }
        if (!allLightPositions.contains(currentPos.north())) {
            buffer.vertex(matrix, x, y, z).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y, z).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y + 1.0f, z).color(r, g, b, a);
            buffer.vertex(matrix, x, y + 1.0f, z).color(r, g, b, a);
        }
        if (!allLightPositions.contains(currentPos.south())) {
            buffer.vertex(matrix, x, y, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x, y + 1.0f, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y + 1.0f, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y, z + 1.0f).color(r, g, b, a);
        }
        if (!allLightPositions.contains(currentPos.west())) {
            buffer.vertex(matrix, x, y, z).color(r, g, b, a);
            buffer.vertex(matrix, x, y + 1.0f, z).color(r, g, b, a);
            buffer.vertex(matrix, x, y + 1.0f, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x, y, z + 1.0f).color(r, g, b, a);
        }
        if (!allLightPositions.contains(currentPos.east())) {
            buffer.vertex(matrix, x + 1.0f, y, z).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y + 1.0f, z + 1.0f).color(r, g, b, a);
            buffer.vertex(matrix, x + 1.0f, y + 1.0f, z).color(r, g, b, a);
        }
    }

    @Override
    public void onEnable() {
        this.groupedLights = new HashMap<>();
        this.allLightPositions = new HashSet<>();
        this.lastScanTime = 0L;
        if (this.isScanning.compareAndSet(false, true)) {
            this.executor.submit(this::updateLights);
        }
    }

    @Override
    public void onDisable() {
        this.groupedLights = new HashMap<>();
        this.allLightPositions = new HashSet<>();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.world == null || mc.player == null) return;

        long currentTime = System.currentTimeMillis();
        if (currentTime - lastScanTime > SCAN_COOLDOWN) {
            if (this.isScanning.compareAndSet(false, true)) {
                this.lastScanTime = currentTime;
                this.executor.submit(this::updateLights);
            }
        }
    }

    private void updateLights() {
        try {
            if (mc.world == null || mc.player == null) return;

            Map<Integer, List<BlockPos>> newGroupedLights = new ConcurrentHashMap<>();
            Set<BlockPos> newAllLightPositions = ConcurrentHashMap.newKeySet();

            ChunkPos playerChunkPos = mc.player.getChunkPos();

            for (int chunkX = playerChunkPos.x - CHUNK_RADIUS; chunkX <= playerChunkPos.x + CHUNK_RADIUS; chunkX++) {
                for (int chunkZ = playerChunkPos.z - CHUNK_RADIUS; chunkZ <= playerChunkPos.z + CHUNK_RADIUS; chunkZ++) {
                    WorldChunk chunk = mc.world.getChunkManager().getWorldChunk(chunkX, chunkZ);
                    if (chunk == null) continue;

                    int startX = chunk.getPos().getStartX();
                    int startZ = chunk.getPos().getStartZ();

                    for (int x = 0; x < 16; x++) {
                        for (int z = 0; z < 16; z++) {
                            int worldX = startX + x;
                            int worldZ = startZ + z;

                            for (int y = MIN_Y; y <= MAX_Y; y++) {
                                BlockPos pos = new BlockPos(worldX, y, worldZ);
                                int blockLight = mc.world.getLightLevel(LightType.BLOCK, pos);
                                if (blockLight < MIN_LIGHT_LEVEL) continue;

                                int skyLight = mc.world.getLightLevel(LightType.SKY, pos);
                                if (blockLight <= skyLight) continue;

                                newAllLightPositions.add(pos);
                                newGroupedLights
                                        .computeIfAbsent(blockLight, k -> Collections.synchronizedList(new ArrayList<>()))
                                        .add(pos);
                            }
                        }
                    }
                }
            }

            this.allLightPositions = newAllLightPositions;
            Map<Integer, List<BlockPos>> visibleLights = new HashMap<>();
            for (Map.Entry<Integer, List<BlockPos>> entry : newGroupedLights.entrySet()) {
                List<BlockPos> visibleInLevel = new ArrayList<>();
                for (BlockPos blockPos : entry.getValue()) {
                    if (entry.getKey() >= 15 || shouldRenderBlock(blockPos, newAllLightPositions)) {
                        visibleInLevel.add(blockPos);
                    }
                }

                if (!visibleInLevel.isEmpty()) {
                    visibleLights.put(entry.getKey(), Collections.unmodifiableList(visibleInLevel));
                }
            }

            this.groupedLights = visibleLights;

        } catch (Exception ignored) {
        } finally {
            this.isScanning.set(false);
        }
    }

    @EventListener
    public void onRender3D(Render3DEvent event) {
        if (mc.player == null || mc.world == null) return;

        Map<Integer, List<BlockPos>> currentGroupedLights = this.groupedLights;
        Set<BlockPos> currentAllLightPositions = this.allLightPositions;
        if (currentGroupedLights.isEmpty() || currentAllLightPositions.isEmpty()) return;

        float baseR = (float) red.getValue() / 255.0f;
        float baseG = (float) green.getValue() / 255.0f;
        float baseB = (float) blue.getValue() / 255.0f;
        float baseK = (float) black.getValue() / 255.0f;
        float baseA = (float) alpha.getValue() / 255.0f;

        net.minecraft.client.render.Camera camera = RenderUtils.getCamera();
        Vec3d camPos = camera.getPos();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        event.matrixStack.push();
        event.matrixStack.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        event.matrixStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0f));

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_COLOR);
        Matrix4f matrix = event.matrixStack.peek().getPositionMatrix();

        for (Map.Entry<Integer, List<BlockPos>> entry : currentGroupedLights.entrySet()) {
            int lightLevel = entry.getKey();
            float intensity = lightLevel / 15.0f;

            float r = baseR * intensity * (1.0f - baseK);
            float g = baseG * intensity * (1.0f - baseK);
            float b = baseB * intensity * (1.0f - baseK);
            float a = baseA * (0.3f + 0.7f * intensity);

            for (BlockPos pos : entry.getValue()) {
                float x = (float) (pos.getX() - camPos.x);
                float y = (float) (pos.getY() - camPos.y);
                float z = (float) (pos.getZ() - camPos.z);
                renderExposedFaces(buffer, matrix, x, y, z, pos, currentAllLightPositions, r, g, b, a);
            }
        }

        BufferRenderer.drawWithGlobalProgram(buffer.end());
        event.matrixStack.pop();

        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }
}
