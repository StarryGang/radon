package radon.module.modules.render;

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
import net.minecraft.block.BlockState;
import net.minecraft.client.gl.ShaderProgramKeys;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.*;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;
import org.joml.Matrix4f;

import java.awt.*;
import java.util.*;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class HoleESP extends Module {
    private static final Color SAFE_COLOR = new Color(0, 255, 0);
    private static final Color UNSAFE_COLOR = new Color(255, 255, 0);
    private static final Color DEEP_COLOR = new Color(255, 100, 0);
    private final NumberSetting alpha = new NumberSetting(EncryptedString.of("Fill Alpha"), 0, 255, 60, 1);
    private final NumberSetting outlineAlpha = new NumberSetting(EncryptedString.of("Outline Alpha"), 0, 255, 180, 1);
    private final NumberSetting range = new NumberSetting(EncryptedString.of("Range"), 16, 128, 64, 16);
    private final NumberSetting minDepth = new NumberSetting(EncryptedString.of("Min Depth"), 10, 50, 16, 1);
    private final BooleanSetting showOutline = new BooleanSetting(EncryptedString.of("Show Outline"), true);
    private final BooleanSetting gradientFill = new BooleanSetting(EncryptedString.of("Gradient Fill"), true);
    private final NumberSetting lineWidth = new NumberSetting(EncryptedString.of("Line Width"), 0.5, 5.0, 2.0, 0.5);
    private final Map<Long, TChunk> chunks = new ConcurrentHashMap<>();
    private final Queue<Chunk> chunkQueue = new LinkedList<>();
    private final Set<HoleData> holes = Collections.newSetFromMap(new ConcurrentHashMap<HoleData, Boolean>());
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private int tickCounter = 0;

    public HoleESP() {
        super(EncryptedString.of("Hole ESP"), EncryptedString.of("Detects deep vertical holes with improved rendering"),
                -1,
                Category.RENDER);
        this.addSettings(alpha, outlineAlpha, range, minDepth, showOutline, gradientFill, lineWidth);
    }

    @Override
    public void onDisable() {
        this.clear();
        super.onDisable();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.world == null || mc.player == null)
            return;

        tickCounter++;

        this.updateChunks();
    }

    @EventListener
    public void onRender3D(Render3DEvent event) {
        if (mc.world == null || mc.player == null)
            return;

        Camera cam = RenderUtils.getCamera();
        if (cam == null)
            return;

        Vec3d camPos = RenderUtils.getCameraPos();
        int fillAlpha = (int) alpha.getValue();
        int outAlpha = (int) outlineAlpha.getValue();
        float lw = lineWidth.getFloatValue();
        boolean showOutlines = showOutline.getValue();
        boolean gradient = gradientFill.getValue();

        MatrixStack matrices = event.matrixStack;
        matrices.push();

        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_X.rotationDegrees(cam.getPitch()));
        matrices.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Y.rotationDegrees(cam.getYaw() + 180.0f));

        for (HoleData hole : holes) {

            if (!hole.isReadyToRender()) {
                continue;
            }

            Color baseColor = getHoleColor(hole);
            Color fillColor = new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), fillAlpha);
            Color outlineColor = new Color(baseColor.getRed(), baseColor.getGreen(), baseColor.getBlue(), outAlpha);

            double dx = hole.box.minX - camPos.x;
            double dy = hole.box.minY - camPos.y;
            double dz = hole.box.minZ - camPos.z;
            double dx2 = hole.box.maxX - camPos.x;
            double dy2 = hole.box.maxY - camPos.y;
            double dz2 = hole.box.maxZ - camPos.z;

            Box relativeBox = new Box(dx, dy, dz, dx2, dy2, dz2);

            if (gradient) {
                renderGradientBox(matrices, relativeBox, fillColor, baseColor);
            } else {
                renderFilledBox(matrices, relativeBox, fillColor);
            }

            if (showOutlines) {
                renderBoxOutline(matrices, relativeBox, outlineColor, lw);
            }
        }

        matrices.pop();
    }

    private Color getHoleColor(HoleData hole) {
        if (hole.depth >= 10) {
            return DEEP_COLOR;
        } else if (hole.is1x1) {
            return SAFE_COLOR;
        } else {
            return UNSAFE_COLOR;
        }
    }

    private void renderFilledBox(MatrixStack matrices, Box box, Color color) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_COLOR);

        float r = color.getRed() / 255f;
        float g = color.getGreen() / 255f;
        float b = color.getBlue() / 255f;
        float a = color.getAlpha() / 255f;

        float minX = (float) box.minX;
        float minY = (float) box.minY;
        float minZ = (float) box.minZ;
        float maxX = (float) box.maxX;
        float maxY = (float) box.maxY;
        float maxZ = (float) box.maxZ;

        buffer.vertex(matrix, minX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, minY, maxZ).color(r, g, b, a);

        buffer.vertex(matrix, minX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, minZ).color(r, g, b, a);

        buffer.vertex(matrix, minX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, minZ).color(r, g, b, a);

        buffer.vertex(matrix, minX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, maxZ).color(r, g, b, a);

        buffer.vertex(matrix, minX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, minZ).color(r, g, b, a);

        buffer.vertex(matrix, maxX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, maxZ).color(r, g, b, a);

        BufferRenderer.drawWithGlobalProgram(buffer.end());

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private void renderGradientBox(MatrixStack matrices, Box box, Color bottomColor, Color topColor) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,
                VertexFormats.POSITION_COLOR);

        float br = bottomColor.getRed() / 255f;
        float bg = bottomColor.getGreen() / 255f;
        float bb = bottomColor.getBlue() / 255f;
        float ba = bottomColor.getAlpha() / 255f;

        float tr = topColor.getRed() / 255f;
        float tg = topColor.getGreen() / 255f;
        float tb = topColor.getBlue() / 255f;
        float ta = 0.1f;

        float minX = (float) box.minX;
        float minY = (float) box.minY;
        float minZ = (float) box.minZ;
        float maxX = (float) box.maxX;
        float maxY = (float) box.maxY;
        float maxZ = (float) box.maxZ;

        buffer.vertex(matrix, minX, minY, minZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, maxX, minY, minZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, maxX, minY, maxZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, minX, minY, maxZ).color(br, bg, bb, ba);

        buffer.vertex(matrix, minX, minY, minZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, minX, maxY, minZ).color(tr, tg, tb, ta);
        buffer.vertex(matrix, maxX, maxY, minZ).color(tr, tg, tb, ta);
        buffer.vertex(matrix, maxX, minY, minZ).color(br, bg, bb, ba);

        buffer.vertex(matrix, minX, minY, maxZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, maxX, minY, maxZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, maxX, maxY, maxZ).color(tr, tg, tb, ta);
        buffer.vertex(matrix, minX, maxY, maxZ).color(tr, tg, tb, ta);

        buffer.vertex(matrix, minX, minY, minZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, minX, minY, maxZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, minX, maxY, maxZ).color(tr, tg, tb, ta);
        buffer.vertex(matrix, minX, maxY, minZ).color(tr, tg, tb, ta);

        buffer.vertex(matrix, maxX, minY, minZ).color(br, bg, bb, ba);
        buffer.vertex(matrix, maxX, maxY, minZ).color(tr, tg, tb, ta);
        buffer.vertex(matrix, maxX, maxY, maxZ).color(tr, tg, tb, ta);
        buffer.vertex(matrix, maxX, minY, maxZ).color(br, bg, bb, ba);

        BufferRenderer.drawWithGlobalProgram(buffer.end());

        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private void renderBoxOutline(MatrixStack matrices, Box box, Color color, float lineWidth) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.lineWidth(lineWidth);
        RenderSystem.setShader(ShaderProgramKeys.POSITION_COLOR);

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        BufferBuilder buffer = Tessellator.getInstance().begin(VertexFormat.DrawMode.DEBUG_LINES,
                VertexFormats.POSITION_COLOR);

        float r = color.getRed() / 255f;
        float g = color.getGreen() / 255f;
        float b = color.getBlue() / 255f;
        float a = color.getAlpha() / 255f;

        float minX = (float) box.minX;
        float minY = (float) box.minY;
        float minZ = (float) box.minZ;
        float maxX = (float) box.maxX;
        float maxY = (float) box.maxY;
        float maxZ = (float) box.maxZ;

        buffer.vertex(matrix, minX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, minY, minZ).color(r, g, b, a);

        buffer.vertex(matrix, minX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, minZ).color(r, g, b, a);

        buffer.vertex(matrix, minX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, minZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, maxX, maxY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, minY, maxZ).color(r, g, b, a);
        buffer.vertex(matrix, minX, maxY, maxZ).color(r, g, b, a);

        BufferRenderer.drawWithGlobalProgram(buffer.end());

        RenderSystem.lineWidth(1.0f);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private void updateChunks() {
        if (mc.player == null)
            return;

        for (TChunk tChunk : chunks.values()) {
            tChunk.marked = false;
        }

        int viewDist = (int) range.getValue() / 16;
        int pChunkX = mc.player.getChunkPos().x;
        int pChunkZ = mc.player.getChunkPos().z;

        for (int cx = pChunkX - viewDist; cx <= pChunkX + viewDist; ++cx) {
            for (int cz = pChunkZ - viewDist; cz <= pChunkZ + viewDist; ++cz) {
                WorldChunk chunk = mc.world.getChunk(cx, cz);
                if (chunk == null)
                    continue;

                long key = ChunkPos.toLong(cx, cz);
                if (chunks.containsKey(key)) {
                    chunks.get(key).marked = true;
                    continue;
                }

                if (chunkQueue.contains(chunk))
                    continue;
                chunkQueue.add(chunk);
            }
        }

        processChunkQueue();
        chunks.values().removeIf(tChunk -> !tChunk.marked);

        Set<Long> activeKeys = chunks.keySet();
        holes.removeIf(hole -> !isBoxInActiveChunks(hole.box, activeKeys));
    }

    private boolean isBoxInActiveChunks(Box box, Set<Long> activeKeys) {
        int cx = (int) Math.floor(box.getCenter().x) >> 4;
        int cz = (int) Math.floor(box.getCenter().z) >> 4;
        return activeKeys.contains(ChunkPos.toLong(cx, cz));
    }

    private void processChunkQueue() {
        int maxChunksPerTick = 200;
        int processed = 0;
        while (!chunkQueue.isEmpty() && processed < maxChunksPerTick) {
            Chunk chunk = chunkQueue.poll();
            if (chunk == null)
                continue;

            TChunk tChunk = new TChunk(chunk.getPos().x, chunk.getPos().z);
            chunks.put(tChunk.getKey(), tChunk);

            executor.execute(() -> searchChunk(chunk));
            processed++;
        }
    }

    private void searchChunk(Chunk chunk) {
        if (mc.world == null)
            return;
        ChunkSection[] sections = chunk.getSectionArray();
        int Ymin = mc.world.getBottomY();
        int Ymax = Ymin + (sections.length * 16);
        int Y = Ymin;

        for (ChunkSection section : sections) {
            if (section != null && !section.isEmpty()) {
                for (int z = 0; z < 16; ++z) {
                    for (int x = 0; x < 16; ++x) {
                        for (int y = 0; y < 16; ++y) {
                            int currentY = Y + y;
                            if (currentY <= Ymin || currentY >= Ymax)
                                continue;

                            BlockPos pos = chunk.getPos().getBlockPos(x, currentY, z);

                            checkHole(pos);
                            check3x1Hole(pos);
                        }
                    }
                }
            }
            Y += 16;
        }
    }

    private void checkHole(BlockPos pos) {
        if (isValidHoleSection(pos) && !isValidHoleSection(pos.up())) {
            BlockPos.Mutable currentPos = pos.mutableCopy();
            while (isValidHoleSection(currentPos)) {
                currentPos.move(Direction.DOWN);
            }
            int depth = pos.getY() - currentPos.getY();
            if (depth >= minDepth.getValue()) {
                double y1 = pos.getY() + 1;
                double y2 = currentPos.getY() + 1;

                Box box = new Box(pos.getX(), y2, pos.getZ(), pos.getX() + 1, y1, pos.getZ() + 1);
                HoleData holeData = new HoleData(box, depth, true);

                if (!containsIntersecting(holes, box)) {
                    holes.add(holeData);
                }
            }
        }
    }

    private void check3x1Hole(BlockPos pos) {
        if (isValid3x1HoleSectionX(pos) && !isValid3x1HoleSectionX(pos.up())) {
            BlockPos.Mutable currentPos = pos.mutableCopy();
            while (isValid3x1HoleSectionX(currentPos)) {
                currentPos.move(Direction.DOWN);
            }
            int depth = pos.getY() - currentPos.getY();
            if (depth >= minDepth.getValue()) {
                double y1 = pos.getY() + 1;
                double y2 = currentPos.getY() + 1;
                Box box = new Box(pos.getX(), y2, pos.getZ(), pos.getX() + 3, y1, pos.getZ() + 1);

                if (!containsIntersecting(holes, box)) {
                    holes.add(new HoleData(box, depth, false));
                }
            }
        }

        if (isValid3x1HoleSectionZ(pos) && !isValid3x1HoleSectionZ(pos.up())) {
            BlockPos.Mutable currentPos = pos.mutableCopy();
            while (isValid3x1HoleSectionZ(currentPos)) {
                currentPos.move(Direction.DOWN);
            }
            int depth = pos.getY() - currentPos.getY();
            if (depth >= minDepth.getValue()) {
                double y1 = pos.getY() + 1;
                double y2 = currentPos.getY() + 1;
                Box box = new Box(pos.getX(), y2, pos.getZ(), pos.getX() + 1, y1, pos.getZ() + 3);

                if (!containsIntersecting(holes, box)) {
                    holes.add(new HoleData(box, depth, false));
                }
            }
        }
    }

    private boolean containsIntersecting(Set<HoleData> set, Box box) {
        for (HoleData data : set) {
            if (data.box.equals(box) || data.box.intersects(box)) {
                return true;
            }
        }
        return false;
    }

    private boolean isTransparentBlock(BlockState state) {
        net.minecraft.block.Block block = state.getBlock();
        return

                block == net.minecraft.block.Blocks.OAK_LEAVES ||
                        block == net.minecraft.block.Blocks.SPRUCE_LEAVES ||
                        block == net.minecraft.block.Blocks.BIRCH_LEAVES ||
                        block == net.minecraft.block.Blocks.JUNGLE_LEAVES ||
                        block == net.minecraft.block.Blocks.ACACIA_LEAVES ||
                        block == net.minecraft.block.Blocks.DARK_OAK_LEAVES ||
                        block == net.minecraft.block.Blocks.CHERRY_LEAVES ||
                        block == net.minecraft.block.Blocks.MANGROVE_LEAVES ||
                        block == net.minecraft.block.Blocks.AZALEA_LEAVES ||
                        block == net.minecraft.block.Blocks.FLOWERING_AZALEA_LEAVES ||

                        block == net.minecraft.block.Blocks.GLASS ||
                        block == net.minecraft.block.Blocks.GLASS_PANE ||

                        block == net.minecraft.block.Blocks.VINE ||
                        block == net.minecraft.block.Blocks.CAVE_VINES ||
                        block == net.minecraft.block.Blocks.CAVE_VINES_PLANT ||
                        block == net.minecraft.block.Blocks.WEEPING_VINES ||
                        block == net.minecraft.block.Blocks.WEEPING_VINES_PLANT ||
                        block == net.minecraft.block.Blocks.TWISTING_VINES ||
                        block == net.minecraft.block.Blocks.TWISTING_VINES_PLANT ||
                        block == net.minecraft.block.Blocks.GLOW_LICHEN ||
                        block == net.minecraft.block.Blocks.HANGING_ROOTS ||
                        block == net.minecraft.block.Blocks.SPORE_BLOSSOM ||

                        block == net.minecraft.block.Blocks.BAMBOO ||
                        block == net.minecraft.block.Blocks.BAMBOO_SAPLING ||

                        block == net.minecraft.block.Blocks.KELP ||
                        block == net.minecraft.block.Blocks.KELP_PLANT ||
                        block == net.minecraft.block.Blocks.SEAGRASS ||
                        block == net.minecraft.block.Blocks.TALL_SEAGRASS ||

                        block == net.minecraft.block.Blocks.SHORT_GRASS ||
                        block == net.minecraft.block.Blocks.TALL_GRASS ||
                        block == net.minecraft.block.Blocks.FERN ||
                        block == net.minecraft.block.Blocks.LARGE_FERN ||

                        block == net.minecraft.block.Blocks.SUGAR_CANE ||
                        block == net.minecraft.block.Blocks.DEAD_BUSH ||

                        block == net.minecraft.block.Blocks.SWEET_BERRY_BUSH;
    }

    private boolean isSolidWall(BlockPos pos) {
        if (mc.world == null)
            return false;
        BlockState state = mc.world.getBlockState(pos);

        return !state.isAir() && !isTransparentBlock(state);
    }

    private boolean isValidHoleSection(BlockPos pos) {

        return isPassable(pos)
                && isSolidWall(pos.north())
                && isSolidWall(pos.south())
                && isSolidWall(pos.east())
                && isSolidWall(pos.west());
    }

    private boolean isValid3x1HoleSectionX(BlockPos pos) {
        return isPassable(pos) && isPassable(pos.east()) && isPassable(pos.east(2))
                && isSolidWall(pos.north()) && isSolidWall(pos.south())
                && isSolidWall(pos.west()) && isSolidWall(pos.east(3));
    }

    private boolean isValid3x1HoleSectionZ(BlockPos pos) {
        return isPassable(pos) && isPassable(pos.south()) && isPassable(pos.south(2))
                && isSolidWall(pos.east()) && isSolidWall(pos.west())
                && isSolidWall(pos.north()) && isSolidWall(pos.south(3));
    }

    private boolean isPassable(BlockPos pos) {
        if (mc.world == null)
            return false;
        BlockState state = mc.world.getBlockState(pos);

        if (!state.isAir()) {
            return false;
        }

        BlockState below = mc.world.getBlockState(pos.down());
        BlockState above = mc.world.getBlockState(pos.up());

        if (isPlantBlock(below) || isPlantBlock(above)) {
            return false;
        }

        return !isMineshaftBlock(below) && !isMineshaftBlock(above);
    }

    private boolean isPlantBlock(BlockState state) {
        net.minecraft.block.Block block = state.getBlock();
        return block == net.minecraft.block.Blocks.KELP ||
                block == net.minecraft.block.Blocks.KELP_PLANT ||
                block == net.minecraft.block.Blocks.SEAGRASS ||
                block == net.minecraft.block.Blocks.TALL_SEAGRASS ||
                block == net.minecraft.block.Blocks.VINE ||
                block == net.minecraft.block.Blocks.CAVE_VINES ||
                block == net.minecraft.block.Blocks.CAVE_VINES_PLANT ||
                block == net.minecraft.block.Blocks.WEEPING_VINES ||
                block == net.minecraft.block.Blocks.WEEPING_VINES_PLANT ||
                block == net.minecraft.block.Blocks.TWISTING_VINES ||
                block == net.minecraft.block.Blocks.TWISTING_VINES_PLANT ||
                block == net.minecraft.block.Blocks.GLOW_LICHEN ||
                block == net.minecraft.block.Blocks.HANGING_ROOTS ||
                block == net.minecraft.block.Blocks.SPORE_BLOSSOM;
    }

    private boolean isMineshaftBlock(BlockState state) {
        net.minecraft.block.Block block = state.getBlock();

        return block == net.minecraft.block.Blocks.RAIL ||
                block == net.minecraft.block.Blocks.POWERED_RAIL ||
                block == net.minecraft.block.Blocks.DETECTOR_RAIL ||
                block == net.minecraft.block.Blocks.ACTIVATOR_RAIL ||
                block == net.minecraft.block.Blocks.OAK_FENCE ||
                block == net.minecraft.block.Blocks.DARK_OAK_FENCE ||
                block == net.minecraft.block.Blocks.SPRUCE_FENCE ||
                block == net.minecraft.block.Blocks.COBWEB;
    }

    private void clear() {
        chunks.clear();
        chunkQueue.clear();
        holes.clear();
    }

    private static class HoleData {
        public final Box box;
        public final int depth;
        public final boolean is1x1;
        public final long createdAt;

        public HoleData(Box box, int depth, boolean is1x1) {
            this.box = box;
            this.depth = depth;
            this.is1x1 = is1x1;
            this.createdAt = System.currentTimeMillis();
        }

        public boolean isReadyToRender() {
            return true;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o)
                return true;
            if (o == null || getClass() != o.getClass())
                return false;
            HoleData holeData = (HoleData) o;
            return Objects.equals(box, holeData.box);
        }

        @Override
        public int hashCode() {
            return Objects.hash(box);
        }
    }

    private static class TChunk {
        private final int x;
        private final int z;
        public boolean marked;

        public TChunk(int x, int z) {
            this.x = x;
            this.z = z;
            this.marked = true;
        }

        public long getKey() {
            return ChunkPos.toLong(x, z);
        }
    }
}
