package radon.module.modules.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import radon.Radon;
import radon.event.EventListener;
import radon.event.events.Render2DEvent;
import radon.gui.ClickGUI;
import radon.gui.HudEditorScreen;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.ClientTheme;
import radon.util.EncryptedString;
import radon.util.NanoVGOverlay;
import net.minecraft.client.network.PlayerListEntry;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class HudModule extends Module {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path LAYOUT_FILE = Radon.getConfigDirectory().resolve("hud-layout.json");
    private static final int PANEL_RADIUS = 8;
    private static final int HEADER_HEIGHT = 14;
    private static final int BODY_PADDING = 6;
    private static final int LINE_HEIGHT = 11;
    private static final int DEFAULT_LAYOUT_MARGIN = 8;
    private static final int SCREEN_EDGE_PADDING = 0;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static HudModule INSTANCE;

    private final BooleanSetting showWatermark = new BooleanSetting(EncryptedString.of("Watermark"), true);
    private final BooleanSetting showStats = new BooleanSetting(EncryptedString.of("Stats"), true);
    private final BooleanSetting showArrayList = new BooleanSetting(EncryptedString.of("ArrayList"), true);
    private final BooleanSetting showCoordinates = new BooleanSetting(EncryptedString.of("Coordinates"), true);

    private final NumberSetting watermarkX = new NumberSetting(EncryptedString.of("Watermark X"), 0.0, 4096.0, 8.0, 1.0);
    private final NumberSetting watermarkY = new NumberSetting(EncryptedString.of("Watermark Y"), 0.0, 4096.0, 8.0, 1.0);
    private final NumberSetting statsX = new NumberSetting(EncryptedString.of("Stats X"), 0.0, 4096.0, 0.0, 1.0);
    private final NumberSetting statsY = new NumberSetting(EncryptedString.of("Stats Y"), 0.0, 4096.0, 8.0, 1.0);
    private final NumberSetting arrayListX = new NumberSetting(EncryptedString.of("ArrayList X"), 0.0, 4096.0, 0.0, 1.0);
    private final NumberSetting arrayListY = new NumberSetting(EncryptedString.of("ArrayList Y"), 0.0, 4096.0, 8.0, 1.0);
    private final NumberSetting coordsX = new NumberSetting(EncryptedString.of("Coords X"), 0.0, 4096.0, 8.0, 1.0);
    private final NumberSetting coordsY = new NumberSetting(EncryptedString.of("Coords Y"), 0.0, 4096.0, 0.0, 1.0);

    private boolean defaultsApplied;
    private boolean layoutLoaded;
    private WidgetType activeDragWidget;
    private int dragOffsetX;
    private int dragOffsetY;

    public HudModule() {
        super(EncryptedString.of("HUD"),
                EncryptedString.of("Draws Radon's NanoVG watermark, stats, modules, and coordinates"),
                -1,
                Category.CLIENT,
                true,
                false);
        INSTANCE = this;
        this.addSettings(showWatermark, showStats, showArrayList, showCoordinates);
    }

    @EventListener
    public void onRender2D(Render2DEvent event) {
        if (this.mc.player == null) {
            return;
        }

        if (this.mc.currentScreen instanceof ClickGUI || this.mc.currentScreen instanceof HudEditorScreen) {
            return;
        }

        if (!NanoVGOverlay.beginFrame(this.mc)) {
            return;
        }

        boolean preview = HudEditorModule.isOverlayEditing(this.mc.currentScreen);
        WidgetType highlighted = preview ? getWidgetAt(getScaledMouseX(), getScaledMouseY(), true) : null;
        renderWidgets(preview, activeDragWidget != null ? activeDragWidget : highlighted);
        NanoVGOverlay.endFrame();
    }

    public void renderWidgets(boolean preview, WidgetType highlightedWidget) {
        ensureDefaultLayout();
        for (WidgetSnapshot snapshot : getWidgetSnapshots(preview)) {
            drawWidget(snapshot, snapshot.type() == highlightedWidget);
        }
    }

    public List<WidgetSnapshot> getWidgetSnapshots(boolean preview) {
        ensureDefaultLayout();

        int screenWidth = this.mc.getWindow().getScaledWidth();
        int screenHeight = this.mc.getWindow().getScaledHeight();
        List<WidgetSnapshot> snapshots = new ArrayList<>();

        addSnapshot(snapshots, preview, WidgetType.WATERMARK, "RADON", List.of("Best DonutSMP 1.21.4 Client"),
                watermarkX.getIntValue(), watermarkY.getIntValue(), screenWidth, screenHeight);

        String statsLine = "FPS " + this.mc.getCurrentFps() + " | " + getPingLabel() + " | " + TIME_FORMATTER.format(LocalTime.now());
        addSnapshot(snapshots, preview, WidgetType.STATS, "STATUS", List.of(statsLine),
                statsX.getIntValue(), statsY.getIntValue(), screenWidth, screenHeight);

        addSnapshot(snapshots, preview, WidgetType.ARRAYLIST, "MODULES", getArrayListLines(preview),
                arrayListX.getIntValue(), arrayListY.getIntValue(), screenWidth, screenHeight);

        addSnapshot(snapshots, preview, WidgetType.COORDS, "POSITION", List.of(getCoordinatesLabel(preview)),
                coordsX.getIntValue(), coordsY.getIntValue(), screenWidth, screenHeight);
        return snapshots;
    }

    public WidgetSnapshot getWidgetSnapshot(WidgetType type, boolean preview) {
        return getWidgetSnapshots(preview).stream()
                .filter(snapshot -> snapshot.type() == type)
                .findFirst()
                .orElseThrow();
    }

    public void moveWidget(WidgetType type, int x, int y) {
        WidgetSnapshot snapshot = getRawWidgetSnapshot(type, true);
        int screenWidth = this.mc.getWindow().getScaledWidth();
        int screenHeight = this.mc.getWindow().getScaledHeight();
        int clampedX = Math.max(SCREEN_EDGE_PADDING, Math.min(x, Math.max(SCREEN_EDGE_PADDING, screenWidth - snapshot.width() - SCREEN_EDGE_PADDING)));
        int clampedY = Math.max(SCREEN_EDGE_PADDING, Math.min(y, Math.max(SCREEN_EDGE_PADDING, screenHeight - snapshot.height() - SCREEN_EDGE_PADDING)));

        setWidgetPosition(type, clampedX, clampedY);
        saveLayout();
    }

    public boolean beginDrag(int mouseX, int mouseY) {
        WidgetType widgetType = getWidgetAt(mouseX, mouseY, true);
        if (widgetType == null) {
            return false;
        }

        WidgetSnapshot snapshot = getWidgetSnapshot(widgetType, true);
        activeDragWidget = widgetType;
        dragOffsetX = mouseX - snapshot.x();
        dragOffsetY = mouseY - snapshot.y();
        moveWidget(widgetType, mouseX - dragOffsetX, mouseY - dragOffsetY);
        return true;
    }

    public boolean dragTo(int mouseX, int mouseY) {
        if (activeDragWidget == null) {
            return false;
        }

        moveWidget(activeDragWidget, mouseX - dragOffsetX, mouseY - dragOffsetY);
        return true;
    }

    public boolean endDrag(int mouseX, int mouseY) {
        if (activeDragWidget == null) {
            return false;
        }

        moveWidget(activeDragWidget, mouseX - dragOffsetX, mouseY - dragOffsetY);
        activeDragWidget = null;
        return true;
    }

    public void cancelDrag() {
        activeDragWidget = null;
    }

    public boolean isDragging() {
        return activeDragWidget != null;
    }

    public WidgetType getDraggedWidget() {
        return activeDragWidget;
    }

    public WidgetType getWidgetAt(int mouseX, int mouseY, boolean preview) {
        for (WidgetSnapshot snapshot : getWidgetSnapshots(preview)) {
            if (mouseX >= snapshot.x() && mouseX <= snapshot.x() + snapshot.width()
                    && mouseY >= snapshot.y() && mouseY <= snapshot.y() + snapshot.height()) {
                return snapshot.type();
            }
        }
        return null;
    }

    private void drawWidget(WidgetSnapshot snapshot, boolean highlighted) {
        int outlineColor = highlighted ? ClientTheme.getToggleOnColor() : ClientTheme.getHudBorderColor();
        NanoVGOverlay.fillRoundedRect(snapshot.x(), snapshot.y(), snapshot.width(), snapshot.height(),
                PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, ClientTheme.getHudBackgroundColor());
        NanoVGOverlay.fillHorizontalRoundedGradient(snapshot.x(), snapshot.y(), snapshot.width(), HEADER_HEIGHT,
                PANEL_RADIUS, PANEL_RADIUS, 0.0D, 0.0D,
                ClientTheme.getClickGuiHeaderLeftColor(), ClientTheme.getClickGuiHeaderRightColor());
        NanoVGOverlay.drawRoundedOutline(snapshot.x(), snapshot.y(), snapshot.width(), snapshot.height(),
                PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, outlineColor);
        NanoVGOverlay.drawText(snapshot.title(), snapshot.x() + 8.0D, snapshot.y() + 3.0D, 8.5D, true, 1.02D,
                ClientTheme.getHeaderTextColor());

        for (int i = 0; i < snapshot.lines().size(); i++) {
            int lineColor = snapshot.type() == WidgetType.WATERMARK || snapshot.type() == WidgetType.ARRAYLIST
                    ? ClientTheme.getHudAccentTextColor()
                    : ClientTheme.getHudPrimaryTextColor();
            NanoVGOverlay.drawText(snapshot.lines().get(i),
                    snapshot.x() + BODY_PADDING,
                    snapshot.y() + HEADER_HEIGHT + BODY_PADDING + (i * LINE_HEIGHT),
                    8.0D,
                    false,
                    0.0D,
                    lineColor);
        }
    }

    private WidgetSnapshot buildSnapshot(WidgetType type, String title, List<String> lines, int x, int y,
                                         int screenWidth, int screenHeight) {
        int contentWidth = this.mc.textRenderer.getWidth(title);
        contentWidth = Math.max(contentWidth, (int) Math.ceil(NanoVGOverlay.getTextWidth(title, 8.5D, true, 1.02D)));
        for (String line : lines) {
            contentWidth = Math.max(contentWidth, this.mc.textRenderer.getWidth(line));
            contentWidth = Math.max(contentWidth, (int) Math.ceil(NanoVGOverlay.getTextWidth(line, 8.0D, false, 0.0D)));
        }

        int width = Math.max(68, contentWidth + (BODY_PADDING * 2));
        int bodyHeight = Math.max(20, (lines.size() * LINE_HEIGHT) + (BODY_PADDING * 2));
        int height = HEADER_HEIGHT + bodyHeight;
        int clampedX = Math.max(SCREEN_EDGE_PADDING, Math.min(x, Math.max(SCREEN_EDGE_PADDING, screenWidth - width - SCREEN_EDGE_PADDING)));
        int clampedY = Math.max(SCREEN_EDGE_PADDING, Math.min(y, Math.max(SCREEN_EDGE_PADDING, screenHeight - height - SCREEN_EDGE_PADDING)));
        return new WidgetSnapshot(type, title, clampedX, clampedY, width, height, lines);
    }

    private void ensureDefaultLayout() {
        if (defaultsApplied || this.mc == null || this.mc.getWindow() == null) {
            return;
        }

        if (!layoutLoaded) {
            loadLayout();
            layoutLoaded = true;
        }

        if (defaultsApplied) {
            return;
        }

        int screenWidth = this.mc.getWindow().getScaledWidth();
        int screenHeight = this.mc.getWindow().getScaledHeight();

        watermarkX.getValue((double) DEFAULT_LAYOUT_MARGIN);
        watermarkY.getValue((double) DEFAULT_LAYOUT_MARGIN);
        statsX.getValue(Math.max((double) DEFAULT_LAYOUT_MARGIN, (screenWidth / 2.0D) - 110.0D));
        statsY.getValue((double) DEFAULT_LAYOUT_MARGIN);
        arrayListX.getValue(Math.max((double) DEFAULT_LAYOUT_MARGIN, screenWidth - 170.0D - DEFAULT_LAYOUT_MARGIN));
        arrayListY.getValue((double) DEFAULT_LAYOUT_MARGIN);
        coordsX.getValue((double) DEFAULT_LAYOUT_MARGIN);
        coordsY.getValue(Math.max((double) DEFAULT_LAYOUT_MARGIN, screenHeight - 42.0D - DEFAULT_LAYOUT_MARGIN));
        defaultsApplied = true;
        saveLayout();
    }

    private void addSnapshot(List<WidgetSnapshot> snapshots, boolean preview, WidgetType type, String title, List<String> lines,
                             int x, int y, int screenWidth, int screenHeight) {
        if (!preview && !isWidgetEnabled(type)) {
            return;
        }

        snapshots.add(buildSnapshot(type, title, lines, x, y, screenWidth, screenHeight));
    }

    private WidgetSnapshot getRawWidgetSnapshot(WidgetType type, boolean preview) {
        int screenWidth = this.mc.getWindow().getScaledWidth();
        int screenHeight = this.mc.getWindow().getScaledHeight();
        return switch (type) {
            case WATERMARK -> buildSnapshot(WidgetType.WATERMARK, "RADON", List.of("Best DonutSMP 1.21.4 Client"),
                    watermarkX.getIntValue(), watermarkY.getIntValue(), screenWidth, screenHeight);
            case STATS -> buildSnapshot(WidgetType.STATS, "STATUS",
                    List.of("FPS " + this.mc.getCurrentFps() + " | " + getPingLabel() + " | " + TIME_FORMATTER.format(LocalTime.now())),
                    statsX.getIntValue(), statsY.getIntValue(), screenWidth, screenHeight);
            case ARRAYLIST -> buildSnapshot(WidgetType.ARRAYLIST, "MODULES", getArrayListLines(preview),
                    arrayListX.getIntValue(), arrayListY.getIntValue(), screenWidth, screenHeight);
            case COORDS -> buildSnapshot(WidgetType.COORDS, "POSITION", List.of(getCoordinatesLabel(preview)),
                    coordsX.getIntValue(), coordsY.getIntValue(), screenWidth, screenHeight);
        };
    }

    private void setWidgetPosition(WidgetType type, int x, int y) {
        switch (type) {
            case WATERMARK -> {
                watermarkX.getValue(x);
                watermarkY.getValue(y);
            }
            case STATS -> {
                statsX.getValue(x);
                statsY.getValue(y);
            }
            case ARRAYLIST -> {
                arrayListX.getValue(x);
                arrayListY.getValue(y);
            }
            case COORDS -> {
                coordsX.getValue(x);
                coordsY.getValue(y);
            }
        }
    }

    private List<String> getArrayListLines(boolean preview) {
        List<String> lines = Radon.INSTANCE.getModuleManager().getModules().stream()
                .filter(Module::isEnabled)
                .filter(module -> module.getCategory() != Category.CLIENT)
                .map(Module::getName)
                .sorted(Comparator.comparingInt((String name) -> this.mc.textRenderer.getWidth(name)).reversed())
                .toList();

        if (lines.isEmpty() && preview) {
            lines = List.of("Freecam", "AutoTotem", "Storage ESP", "Fast Place");
        }

        int maxLines = Math.max(3, (this.mc.getWindow().getScaledHeight() - arrayListY.getIntValue() - 24) / LINE_HEIGHT);
        if (lines.size() > maxLines) {
            return new ArrayList<>(lines.subList(0, maxLines));
        }
        return new ArrayList<>(lines);
    }

    private String getCoordinatesLabel(boolean preview) {
        if (preview && this.mc.player == null) {
            return "X 120.0 Y 64.0 Z -45.0";
        }

        if (this.mc.player == null) {
            return "X 0.0 Y 0.0 Z 0.0";
        }

        String conversion = "";
        if (this.mc.world != null) {
            String path = this.mc.world.getRegistryKey().getValue().getPath();
            if (path.contains("nether")) {
                conversion = String.format(" [%.1f %.1f]", this.mc.player.getX() * 8.0D, this.mc.player.getZ() * 8.0D);
            } else if (path.contains("overworld")) {
                conversion = String.format(" [%.1f %.1f]", this.mc.player.getX() / 8.0D, this.mc.player.getZ() / 8.0D);
            }
        }

        return String.format("X %.1f Y %.1f Z %.1f%s", this.mc.player.getX(), this.mc.player.getY(), this.mc.player.getZ(), conversion);
    }

    private String getPingLabel() {
        if (this.mc.player == null || this.mc.getNetworkHandler() == null) {
            return "PING --";
        }

        PlayerListEntry entry = this.mc.getNetworkHandler().getPlayerListEntry(this.mc.player.getUuid());
        return entry == null ? "PING --" : "PING " + entry.getLatency() + "ms";
    }

    private boolean isWidgetEnabled(WidgetType type) {
        return switch (type) {
            case WATERMARK -> showWatermark.getValue();
            case STATS -> showStats.getValue();
            case ARRAYLIST -> showArrayList.getValue();
            case COORDS -> showCoordinates.getValue();
        };
    }

    public enum WidgetType {
        WATERMARK,
        STATS,
        ARRAYLIST,
        COORDS
    }

    public record WidgetSnapshot(WidgetType type, String title, int x, int y, int width, int height, List<String> lines) {
        public WidgetSnapshot withPosition(int newX, int newY) {
            return new WidgetSnapshot(type, title, newX, newY, width, height, lines);
        }
    }

    private void loadLayout() {
        if (!Files.exists(LAYOUT_FILE)) {
            return;
        }

        try {
            JsonObject root = JsonParser.parseString(Files.readString(LAYOUT_FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            readPoint(root, "watermark", watermarkX, watermarkY);
            readPoint(root, "stats", statsX, statsY);
            readPoint(root, "arrayList", arrayListX, arrayListY);
            readPoint(root, "coords", coordsX, coordsY);
            defaultsApplied = true;
        } catch (Exception ignored) {
        }
    }

    private void saveLayout() {
        JsonObject root = new JsonObject();
        writePoint(root, "watermark", watermarkX, watermarkY);
        writePoint(root, "stats", statsX, statsY);
        writePoint(root, "arrayList", arrayListX, arrayListY);
        writePoint(root, "coords", coordsX, coordsY);

        try {
            Files.createDirectories(LAYOUT_FILE.getParent());
            Files.writeString(LAYOUT_FILE, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private void readPoint(JsonObject root, String key, NumberSetting x, NumberSetting y) {
        if (!root.has(key) || !root.get(key).isJsonObject()) {
            return;
        }

        JsonObject point = root.getAsJsonObject(key);
        if (point.has("x")) {
            x.getValue(point.get("x").getAsDouble());
        }
        if (point.has("y")) {
            y.getValue(point.get("y").getAsDouble());
        }
    }

    private void writePoint(JsonObject root, String key, NumberSetting x, NumberSetting y) {
        JsonObject point = new JsonObject();
        point.addProperty("x", x.getValue());
        point.addProperty("y", y.getValue());
        root.add(key, point);
    }

    private int getScaledMouseX() {
        return (int) Math.round(this.mc.mouse.getX() / this.mc.getWindow().getScaleFactor());
    }

    private int getScaledMouseY() {
        return (int) Math.round(this.mc.mouse.getY() / this.mc.getWindow().getScaleFactor());
    }
}
