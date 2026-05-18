package radon.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import radon.Radon;
import radon.module.Module;
import radon.module.ModuleManager;
import radon.module.setting.BindSetting;
import radon.module.setting.BooleanSetting;
import radon.module.setting.MinMaxSetting;
import radon.module.setting.ModeSetting;
import radon.module.setting.NumberSetting;
import radon.module.setting.Setting;
import radon.module.setting.StringSetting;
import radon.module.modules.client.ThemeModule;
import radon.util.ClientTheme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

import java.awt.Color;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.lwjgl.nanovg.NanoVG.*;
import static org.lwjgl.nanovg.NanoVGGL3.*;

public final class ClickGUI extends Screen {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PANEL_FILE = Radon.getConfigDirectory().resolve("clickgui-panels.json");

    private static final int PANEL_WIDTH = 160;
    private static final int HEADER_HEIGHT = 18;
    private static final int ROW_HEIGHT = 16;
    private static final int SETTING_ROW_HEIGHT = 18;
    private static final int PANEL_RADIUS = 8;
    private static final double BODY_INSET = 2.0D;
    private static final double LAST_ROW_BOTTOM_GAP = 2.0D;
    private static int PANEL_BORDER = 0x663B82F6;
    private static int PANEL_BACKGROUND = 0xEB09101C;
    private static int HEADER_LEFT = 0xFF0A2A63;
    private static int HEADER_RIGHT = 0xFF091735;
    private static int HEADER_TEXT = 0xFFBFDBFE;
    private static int MODULE_TEXT_DISABLED = 0xFF64748B;
    private static int MODULE_TEXT_ENABLED = 0xFF93C5FD;
    private static int MODULE_TEXT_HOVER = 0xFFE0F2FE;
    private static int MODULE_BG_ENABLED = 0x333B82F6;
    private static int MODULE_BG_HOVER = 0x1E60A5FA;
    private static int MODULE_BG_FLASH = 0x663B82F6;
    private static int MODULE_TOGGLE_ON = 0xFF3B82F6;
    private static int MODULE_TOGGLE_OFF = 0xFF22324A;
    private static int SETTINGS_TEXT = 0xFF64748B;

    private static final long GUI_FADE_IN_MS = 200L;
    private static final long GUI_SLIDE_IN_MS = 220L;
    private static final long PANEL_STAGGER_MS = 25L;
    private static final long GUI_FADE_OUT_MS = 150L;
    private static final long COLLAPSE_MS = 180L;
    private static final long EXPAND_MS = 200L;
    private static final long HOVER_MS = 80L;
    private static final long TOGGLE_FLASH_MS = 300L;
    private static final long TOGGLE_SCALE_MS = 220L;
    private static final long BORDER_ON_MS = 150L;
    private static final long BORDER_OFF_MS = 120L;
    private static final long DRAG_SETTLE_MS = 220L;
    private static final long SETTINGS_OPEN_MS = 180L;
    private static final long DOUBLE_CLICK_MS = 225L;
    private static final String FONT_REGULAR = "radon-ui";
    private static final String FONT_BOLD = "radon-ui-bold";
    private static final String[] REGULAR_FONT_CANDIDATES = {
            "C:\\Windows\\Fonts\\segoeui.ttf",
            "C:\\Windows\\Fonts\\tahoma.ttf",
            "C:\\Windows\\Fonts\\arial.ttf"
    };
    private static final String[] BOLD_FONT_CANDIDATES = {
            "C:\\Windows\\Fonts\\segoeuib.ttf",
            "C:\\Windows\\Fonts\\tahomabd.ttf",
            "C:\\Windows\\Fonts\\arialbd.ttf"
    };

    private final List<Panel> panels = new ArrayList<>();
    private final HashMap<String, double[]> savedPanelPositions = new HashMap<>();
    private final NVGColor colorA = NVGColor.create();
    private final NVGColor colorB = NVGColor.create();
    private final NVGPaint paint = NVGPaint.create();
    private final FloatBuffer textBounds = BufferUtils.createFloatBuffer(4);

    private Panel settingsPanel;
    private long vg = -1L;
    private long openedAt;
    private long closeRequestedAt = -1L;
    private long lastRenderAt;
    private boolean closeCommitted;
    private boolean layoutBuilt;
    private boolean positionsPersisted;
    private double frameDeltaMs = 16.0D;
    private ThemeModule.FontMode loadedFontMode;
    private int previousGlProgram;
    private int previousGlVertexArray;
    private int previousGlArrayBuffer;
    private int previousGlElementArrayBuffer;
    private int previousGlActiveTexture;
    private int previousGlTexture2D;
    private boolean previousGlBlend;
    private boolean previousGlCull;
    private boolean previousGlDepth;
    private boolean previousGlScissor;
    private boolean previousGlStencil;

    public ClickGUI() {
        super(Text.literal("Radon ClickGUI"));
        long now = now();
        openedAt = now;
        lastRenderAt = now;
    }

    @Override
    protected void init() {
        if (!layoutBuilt) {
            buildPanels();
            layoutBuilt = true;
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        long now = now();
        frameDeltaMs = Math.max(1.0D, now - lastRenderAt);
        lastRenderAt = now;
        refreshThemeColors();

        if (!ensureNanoVG()) {
            return;
        }

        if (closeRequestedAt > 0L && !closeCommitted && now - closeRequestedAt >= GUI_FADE_OUT_MS) {
            finalizeClose();
            return;
        }

        beginNanoFrame();
        for (Panel panel : panels) {
            panel.update(now, frameDeltaMs, mouseX, mouseY);
        }

        for (Panel panel : panels) {
            panel.render(context, mouseX, mouseY, now);
        }

        if (settingsPanel != null) {
            settingsPanel.update(now, frameDeltaMs, mouseX, mouseY);
            if (settingsPanel.shouldStayAttached()) {
                settingsPanel.render(context, mouseX, mouseY, now);
            } else {
                settingsPanel = null;
            }
        }
        endNanoFrame();
    }

    public void requestClose() {
        if (closeRequestedAt < 0L) {
            closeRequestedAt = now();
        }
    }

    @Override
    public void close() {
        requestClose();
    }

    @Override
    public void removed() {
        persistPanelPositions();
        destroyNanoVG();
        super.removed();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (settingsPanel != null && settingsPanel.keyPressed(keyCode, scanCode, modifiers)) {
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            requestClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (settingsPanel != null && settingsPanel.charTyped(chr, modifiers)) {
            return true;
        }

        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (closeRequestedAt > 0L) {
            return true;
        }

        long now = now();

        if (settingsPanel != null && settingsPanel.mouseClicked(mouseX, mouseY, button, now)) {
            return true;
        }

        for (int i = panels.size() - 1; i >= 0; i--) {
            Panel panel = panels.get(i);
            if (panel.mouseClicked(mouseX, mouseY, button, now)) {
                if (panels.remove(panel)) {
                    panels.add(panel);
                }
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        boolean handled = false;

        if (settingsPanel != null) {
            handled |= settingsPanel.mouseReleased(mouseX, mouseY, button);
        }

        for (Panel panel : panels) {
            handled |= panel.mouseReleased(mouseX, mouseY, button);
        }

        return handled || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        for (int i = panels.size() - 1; i >= 0; i--) {
            Panel panel = panels.get(i);
            if (panel.mouseDragged(mouseX, mouseY, button)) {
                return true;
            }
        }

        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (settingsPanel != null && settingsPanel.mouseScrolled(mouseX, mouseY, verticalAmount)) {
            return true;
        }

        for (int i = panels.size() - 1; i >= 0; i--) {
            Panel panel = panels.get(i);
            if (panel.mouseScrolled(mouseX, mouseY, verticalAmount)) {
                return true;
            }
        }

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void buildPanels() {
        loadPanelPositions();

        panels.clear();
        settingsPanel = null;

        ModuleManager moduleManager = Radon.INSTANCE.getModuleManager();
        int index = 0;
        int gridXStep = PANEL_WIDTH + 20;
        int gridYStep = HEADER_HEIGHT + (ROW_HEIGHT * 5) + 20;

        for (Map.Entry<String, List<Module>> entry : moduleManager.getCategories().entrySet()) {
            double defaultX = 20 + (index % 3) * gridXStep;
            double defaultY = 20 + (index / 3) * gridYStep;
            double[] saved = savedPanelPositions.get(entry.getKey());

            Panel panel = new Panel(entry.getKey(), entry.getValue(), index,
                    saved != null ? saved[0] : defaultX,
                    saved != null ? saved[1] : defaultY);
            panels.add(panel);
            index++;
        }
    }

    private void toggleSettingsPanel(Panel parent, ModuleButton moduleButton) {
        if (settingsPanel != null && settingsPanel.attachedButton == moduleButton) {
            settingsPanel = null;
            return;
        }

        settingsPanel = new Panel(parent, moduleButton, panels.size());
    }

    private void finalizeClose() {
        if (closeCommitted) {
            return;
        }

        closeCommitted = true;
        persistPanelPositions();
        if (client != null) {
            client.setScreen(null);
        }
    }

    private void loadPanelPositions() {
        savedPanelPositions.clear();
        if (!Files.exists(PANEL_FILE)) {
            return;
        }

        try {
            JsonObject root = JsonParser.parseString(Files.readString(PANEL_FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                if (!entry.getValue().isJsonObject()) {
                    continue;
                }

                JsonObject point = entry.getValue().getAsJsonObject();
                if (point.has("x") && point.has("y")) {
                    savedPanelPositions.put(entry.getKey(), new double[] {
                            point.get("x").getAsDouble(),
                            point.get("y").getAsDouble()
                    });
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void persistPanelPositions() {
        if (positionsPersisted) {
            return;
        }

        positionsPersisted = true;
        JsonObject root = new JsonObject();

        for (Panel panel : panels) {
            if (panel.settingsStub) {
                continue;
            }

            JsonObject point = new JsonObject();
            point.addProperty("x", panel.x);
            point.addProperty("y", panel.y);
            root.add(panel.title, point);
        }

        try {
            Files.createDirectories(PANEL_FILE.getParent());
            Files.writeString(PANEL_FILE, GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    private long now() {
        return System.currentTimeMillis();
    }

    private double getPanelFade(long now, int index) {
        double enter = easeOut(clamp01((now - openedAt - (index * PANEL_STAGGER_MS)) / (double) GUI_FADE_IN_MS));
        double exit = closeRequestedAt < 0L
                ? 1.0D
                : 1.0D - easeIn(clamp01((now - closeRequestedAt) / (double) GUI_FADE_OUT_MS));
        return clamp01(enter * exit);
    }

    private double getPanelTranslateY(long now, int index) {
        double enter = lerp(-8.0D, 0.0D, cubicBezier(
                clamp01((now - openedAt - (index * PANEL_STAGGER_MS)) / (double) GUI_SLIDE_IN_MS),
                0.22D, 1.0D, 0.36D, 1.0D));

        double exit = closeRequestedAt < 0L
                ? 0.0D
                : lerp(0.0D, -6.0D, easeIn(clamp01((now - closeRequestedAt) / (double) GUI_FADE_OUT_MS)));

        return enter + exit;
    }

    private boolean ensureNanoVG() {
        ThemeModule.FontMode requestedFontMode = ThemeModule.getFontMode();
        if (vg != -1L && loadedFontMode == requestedFontMode) {
            return true;
        }

        if (vg != -1L) {
            destroyNanoVG();
        }

        vg = nvgCreate(NVG_ANTIALIAS | NVG_STENCIL_STROKES);
        if (vg == 0L) {
            vg = -1L;
            return false;
        }

        String regularPath = findFontPath(ClientTheme.getRegularFontCandidates());
        String boldPath = findFontPath(ClientTheme.getBoldFontCandidates());
        if (regularPath == null) {
            destroyNanoVG();
            return false;
        }

        if (nvgCreateFont(vg, FONT_REGULAR, regularPath) == -1) {
            destroyNanoVG();
            return false;
        }

        String resolvedBoldPath = boldPath != null ? boldPath : regularPath;
        if (nvgCreateFont(vg, FONT_BOLD, resolvedBoldPath) == -1) {
            destroyNanoVG();
            return false;
        }

        loadedFontMode = requestedFontMode;
        return true;
    }

    private void beginNanoFrame() {
        if (client == null || vg == -1L) {
            return;
        }

        captureGlState();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
        GL11C.glDisable(GL11C.GL_STENCIL_TEST);

        nvgBeginFrame(vg, client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight(),
                (float) client.getWindow().getScaleFactor());
        nvgReset(vg);
        nvgResetScissor(vg);
        nvgGlobalAlpha(vg, 1.0F);
        nvgGlobalCompositeOperation(vg, NVG_SOURCE_OVER);
    }

    private void endNanoFrame() {
        if (vg == -1L) {
            return;
        }

        nvgEndFrame(vg);
        GL11C.glDisable(GL11C.GL_STENCIL_TEST);
        GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        restoreGlState();
    }

    private void destroyNanoVG() {
        if (vg != -1L) {
            nvgDelete(vg);
            vg = -1L;
        }
        loadedFontMode = null;
    }

    private String findFontPath(String[] candidates) {
        for (String candidate : candidates) {
            if (Files.exists(Path.of(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    private NVGColor toColor(int color, NVGColor target) {
        target.r(((color >> 16) & 0xFF) / 255.0F);
        target.g(((color >> 8) & 0xFF) / 255.0F);
        target.b((color & 0xFF) / 255.0F);
        target.a(((color >>> 24) & 0xFF) / 255.0F);
        return target;
    }

    private void fillRoundedRect(DrawContext context, double x, double y, double width, double height,
                                 double topLeft, double topRight, double bottomRight, double bottomLeft, int color) {
        if (vg == -1L || ((color >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgBeginPath(vg);
        nvgRoundedRectVarying(vg, (float) x, (float) y, (float) width, (float) height,
                (float) topLeft, (float) topRight, (float) bottomRight, (float) bottomLeft);
        nvgFillColor(vg, toColor(color, colorA));
        nvgFill(vg);
    }

    private void drawRoundedOutline(DrawContext context, double x, double y, double width, double height,
                                    double topLeft, double topRight, double bottomRight, double bottomLeft, int color) {
        if (vg == -1L || ((color >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgBeginPath(vg);
        nvgRoundedRectVarying(vg, (float) x, (float) y, (float) width, (float) height,
                (float) topLeft, (float) topRight, (float) bottomRight, (float) bottomLeft);
        nvgStrokeWidth(vg, 1.0F);
        nvgStrokeColor(vg, toColor(color, colorA));
        nvgStroke(vg);
    }

    private void fillHorizontalRoundedGradient(DrawContext context, double x, double y, double width, double height,
                                               double topLeft, double topRight, double bottomRight, double bottomLeft,
                                               int leftColor, int rightColor) {
        if (vg == -1L) {
            return;
        }

        nvgBeginPath(vg);
        nvgRoundedRectVarying(vg, (float) x, (float) y, (float) width, (float) height,
                (float) topLeft, (float) topRight, (float) bottomRight, (float) bottomLeft);
        nvgLinearGradient(vg, (float) x, (float) y, (float) (x + width), (float) y,
                toColor(leftColor, colorA), toColor(rightColor, colorB), paint);
        nvgFillPaint(vg, paint);
        nvgFill(vg);
    }

    private void drawScaledText(DrawContext context, String text, double x, double y, double scale, int color) {
        drawText(text, x, y, 9.0D * scale, false, 0.0D, color);
    }

    private void drawSpacedHeaderText(DrawContext context, String text, double x, double y, int color) {
        drawText(text.toUpperCase(), x, y, 9.0D, true, 1.08D, color);
    }

    private void drawChevron(DrawContext context, double centerX, double centerY, double rotationDegrees, int color) {
        if (vg == -1L) {
            return;
        }

        nvgSave(vg);
        nvgTranslate(vg, (float) centerX, (float) centerY);
        nvgRotate(vg, (float) Math.toRadians(rotationDegrees));
        nvgBeginPath(vg);
        nvgMoveTo(vg, -3.0F, -3.0F);
        nvgLineTo(vg, 1.5F, 0.0F);
        nvgLineTo(vg, -3.0F, 3.0F);
        nvgStrokeWidth(vg, 1.2F);
        nvgStrokeColor(vg, toColor(color, colorA));
        nvgStroke(vg);
        nvgRestore(vg);
    }

    private void drawCloseX(DrawContext context, double centerX, double centerY, int color) {
        if (vg == -1L) {
            return;
        }

        nvgBeginPath(vg);
        nvgMoveTo(vg, (float) (centerX - 3.5D), (float) (centerY - 3.5D));
        nvgLineTo(vg, (float) (centerX + 3.5D), (float) (centerY + 3.5D));
        nvgMoveTo(vg, (float) (centerX + 3.5D), (float) (centerY - 3.5D));
        nvgLineTo(vg, (float) (centerX - 3.5D), (float) (centerY + 3.5D));
        nvgStrokeWidth(vg, 1.2F);
        nvgStrokeColor(vg, toColor(color, colorA));
        nvgStroke(vg);
    }

    private void fillCircle(DrawContext context, double centerX, double centerY, double radius, int color) {
        if (vg == -1L || ((color >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgBeginPath(vg);
        nvgCircle(vg, (float) centerX, (float) centerY, (float) radius);
        nvgFillColor(vg, toColor(color, colorA));
        nvgFill(vg);
    }

    private void fillRect(DrawContext context, double x, double y, double width, double height, int color) {
        if (vg == -1L || ((color >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgBeginPath(vg);
        nvgRect(vg, (float) x, (float) y, (float) width, (float) height);
        nvgFillColor(vg, toColor(color, colorA));
        nvgFill(vg);
    }

    private void beginClip(double x, double y, double width, double height) {
        if (vg == -1L) {
            return;
        }

        nvgSave(vg);
        nvgScissor(vg, (float) x, (float) y, (float) width, (float) height);
    }

    private void endClip() {
        if (vg != -1L) {
            nvgRestore(vg);
        }
    }

    private double getTextWidth(String text, double size, boolean bold, double letterSpacing) {
        if (vg == -1L || text.isEmpty()) {
            return 0.0D;
        }

        nvgFontFace(vg, bold ? FONT_BOLD : FONT_REGULAR);
        nvgFontSize(vg, (float) size);
        nvgTextLetterSpacing(vg, (float) letterSpacing);
        textBounds.clear();
        nvgTextBounds(vg, 0.0F, 0.0F, text, textBounds);
        return textBounds.get(2) - textBounds.get(0);
    }

    private void drawText(String text, double x, double y, double size, boolean bold, double letterSpacing, int color) {
        if (vg == -1L || text.isEmpty()) {
            return;
        }

        nvgFontFace(vg, bold ? FONT_BOLD : FONT_REGULAR);
        nvgFontSize(vg, (float) size);
        nvgTextLetterSpacing(vg, (float) letterSpacing);
        nvgTextAlign(vg, NVG_ALIGN_LEFT | NVG_ALIGN_TOP);
        nvgFillColor(vg, toColor(color, colorA));
        nvgText(vg, (float) x, (float) y, text);
    }

    private double cubicBezier(double progress, double x1, double y1, double x2, double y2) {
        progress = clamp01(progress);
        if (progress == 0.0D || progress == 1.0D) {
            return progress;
        }

        double lower = 0.0D;
        double upper = 1.0D;
        double t = progress;

        for (int i = 0; i < 12; i++) {
            double x = bezier(t, x1, x2);
            if (Math.abs(x - progress) < 1.0E-5D) {
                break;
            }

            if (x < progress) {
                lower = t;
            } else {
                upper = t;
            }
            t = (lower + upper) * 0.5D;
        }

        return bezier(t, y1, y2);
    }

    private double bezier(double t, double p1, double p2) {
        double u = 1.0D - t;
        return (3.0D * u * u * t * p1) + (3.0D * u * t * t * p2) + (t * t * t);
    }

    private double easeOut(double progress) {
        double inverse = 1.0D - clamp01(progress);
        return 1.0D - (inverse * inverse * inverse);
    }

    private double easeIn(double progress) {
        progress = clamp01(progress);
        return progress * progress;
    }

    private double clamp01(double value) {
        return MathHelper.clamp(value, 0.0D, 1.0D);
    }

    private double lerp(double start, double end, double progress) {
        return start + ((end - start) * progress);
    }

    private int blend(int startColor, int endColor, double progress) {
        progress = clamp01(progress);

        int startA = (startColor >>> 24) & 0xFF;
        int startR = (startColor >>> 16) & 0xFF;
        int startG = (startColor >>> 8) & 0xFF;
        int startB = startColor & 0xFF;

        int endA = (endColor >>> 24) & 0xFF;
        int endR = (endColor >>> 16) & 0xFF;
        int endG = (endColor >>> 8) & 0xFF;
        int endB = endColor & 0xFF;

        int a = (int) Math.round(lerp(startA, endA, progress));
        int r = (int) Math.round(lerp(startR, endR, progress));
        int g = (int) Math.round(lerp(startG, endG, progress));
        int b = (int) Math.round(lerp(startB, endB, progress));

        return ((a & 0xFF) << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    private int applyAlpha(int color, double alphaScale) {
        int alpha = (int) Math.round(((color >>> 24) & 0xFF) * clamp01(alphaScale));
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private int lerpColor(int startColor, int endColor, double progress) {
        return blend(startColor, endColor, progress);
    }

    private void refreshThemeColors() {
        PANEL_BORDER = ClientTheme.getClickGuiBorderColor();
        PANEL_BACKGROUND = ClientTheme.getClickGuiBackgroundColor();
        HEADER_LEFT = ClientTheme.getClickGuiHeaderLeftColor();
        HEADER_RIGHT = ClientTheme.getClickGuiHeaderRightColor();
        HEADER_TEXT = ClientTheme.getHeaderTextColor();
        MODULE_TEXT_DISABLED = ClientTheme.getModuleTextDisabledColor();
        MODULE_TEXT_ENABLED = ClientTheme.getModuleTextEnabledColor();
        MODULE_TEXT_HOVER = ClientTheme.getModuleTextHoverColor();
        MODULE_BG_ENABLED = ClientTheme.getModuleEnabledFillColor();
        MODULE_BG_HOVER = ClientTheme.getModuleHoverFillColor();
        MODULE_BG_FLASH = ClientTheme.getModuleFlashColor();
        MODULE_TOGGLE_ON = ClientTheme.getToggleOnColor();
        MODULE_TOGGLE_OFF = ClientTheme.getToggleOffColor();
        SETTINGS_TEXT = ClientTheme.getSettingsTextColor();
    }

    private String getSettingValueText(Setting setting, boolean editingString, boolean listeningBind) {
        if (setting instanceof BooleanSetting booleanSetting) {
            return booleanSetting.getValue() ? "ON" : "OFF";
        }
        if (setting instanceof NumberSetting numberSetting) {
            return formatNumber(numberSetting.getValue());
        }
        if (setting instanceof MinMaxSetting minMaxSetting) {
            return formatNumber(minMaxSetting.getCurrentMin()) + "-" + formatNumber(minMaxSetting.getCurrentMax());
        }
        if (setting instanceof ModeSetting<?> modeSetting) {
            return String.valueOf(modeSetting.getValue());
        }
        if (setting instanceof ModuleKeybindSetting moduleKeybindSetting) {
            return listeningBind ? "PRESS KEY" : getKeyName(moduleKeybindSetting.getValue());
        }
        if (setting instanceof BindSetting bindSetting) {
            return listeningBind ? "PRESS KEY" : getKeyName(bindSetting.getValue());
        }
        if (setting instanceof StringSetting stringSetting) {
            String value = stringSetting.getValue();
            if (value == null || value.isBlank()) {
                value = "EMPTY";
            }
            return editingString ? value + "_" : value;
        }
        return "";
    }

    private String formatNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001D) {
            return Long.toString(Math.round(value));
        }

        String text = String.format(java.util.Locale.US, "%.2f", value);
        while (text.contains(".") && (text.endsWith("0") || text.endsWith("."))) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    private String getKeyName(int keyCode) {
        if (keyCode == GLFW.GLFW_KEY_UNKNOWN || keyCode < 0) {
            return "NONE";
        }

        try {
            String translated = InputUtil.fromKeyCode(keyCode, 0).getLocalizedText().getString();
            if (translated != null && !translated.isBlank()) {
                return translated.toUpperCase();
            }
        } catch (Exception ignored) {
        }

        String fallback = GLFW.glfwGetKeyName(keyCode, 0);
        return fallback == null || fallback.isBlank() ? ("KEY " + keyCode) : fallback.toUpperCase();
    }

    private void captureGlState() {
        previousGlProgram = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
        previousGlVertexArray = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
        previousGlArrayBuffer = GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
        previousGlElementArrayBuffer = GL11C.glGetInteger(GL15C.GL_ELEMENT_ARRAY_BUFFER_BINDING);
        previousGlActiveTexture = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        GL13C.glActiveTexture(previousGlActiveTexture);
        previousGlTexture2D = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        previousGlBlend = GL11C.glIsEnabled(GL11C.GL_BLEND);
        previousGlCull = GL11C.glIsEnabled(GL11C.GL_CULL_FACE);
        previousGlDepth = GL11C.glIsEnabled(GL11C.GL_DEPTH_TEST);
        previousGlScissor = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
        previousGlStencil = GL11C.glIsEnabled(GL11C.GL_STENCIL_TEST);
    }

    private void restoreGlState() {
        if (previousGlBlend) {
            RenderSystem.enableBlend();
        } else {
            RenderSystem.disableBlend();
        }

        if (previousGlCull) {
            RenderSystem.enableCull();
        } else {
            RenderSystem.disableCull();
        }

        if (previousGlDepth) {
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.disableDepthTest();
        }

        if (previousGlScissor) {
            GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
        } else {
            GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
        }

        if (previousGlStencil) {
            GL11C.glEnable(GL11C.GL_STENCIL_TEST);
        } else {
            GL11C.glDisable(GL11C.GL_STENCIL_TEST);
        }

        GL20C.glUseProgram(previousGlProgram);
        GL30C.glBindVertexArray(previousGlVertexArray);
        GL15C.glBindBuffer(GL15C.GL_ARRAY_BUFFER, previousGlArrayBuffer);
        GL15C.glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, previousGlElementArrayBuffer);
        GL13C.glActiveTexture(previousGlActiveTexture);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, previousGlTexture2D);
    }

    private boolean isThemeInteractiveNumberSetting(NumberSetting numberSetting) {
        return numberSetting == ThemeModule.accentRed
                || numberSetting == ThemeModule.accentGreen
                || numberSetting == ThemeModule.accentBlue
                || numberSetting == ThemeModule.surfaceAlpha;
    }

    private int getThemeSliderStartColor(NumberSetting numberSetting) {
        Color accent = ClientTheme.getAccentColor();
        if (numberSetting == ThemeModule.accentRed) {
            return createArgb(120, 0, accent.getGreen(), accent.getBlue());
        }
        if (numberSetting == ThemeModule.accentGreen) {
            return createArgb(120, accent.getRed(), 0, accent.getBlue());
        }
        if (numberSetting == ThemeModule.accentBlue) {
            return createArgb(120, accent.getRed(), accent.getGreen(), 0);
        }
        return createArgb(60, accent.getRed(), accent.getGreen(), accent.getBlue());
    }

    private int getThemeSliderEndColor(NumberSetting numberSetting) {
        Color accent = ClientTheme.getAccentColor();
        if (numberSetting == ThemeModule.accentRed) {
            return createArgb(255, 255, accent.getGreen(), accent.getBlue());
        }
        if (numberSetting == ThemeModule.accentGreen) {
            return createArgb(255, accent.getRed(), 255, accent.getBlue());
        }
        if (numberSetting == ThemeModule.accentBlue) {
            return createArgb(255, accent.getRed(), accent.getGreen(), 255);
        }
        return createArgb(255, accent.getRed(), accent.getGreen(), accent.getBlue());
    }

    private void setThemeSliderValue(NumberSetting numberSetting, double mouseX, double sliderX, double sliderWidth) {
        double progress = clamp01((mouseX - sliderX) / sliderWidth);
        double nextValue = numberSetting.getMin() + ((numberSetting.getMax() - numberSetting.getMin()) * progress);
        numberSetting.getValue(nextValue);
        ThemeModule.preset.setMode(ThemeModule.ThemePreset.CUSTOM);
        ThemeModule.checkAndApplyPreset();
    }

    private int createArgb(int alpha, int red, int green, int blue) {
        return ((MathHelper.clamp(alpha, 0, 255) & 0xFF) << 24)
                | ((MathHelper.clamp(red, 0, 255) & 0xFF) << 16)
                | ((MathHelper.clamp(green, 0, 255) & 0xFF) << 8)
                | (MathHelper.clamp(blue, 0, 255) & 0xFF);
    }

    private final class SettingRow {
        private final Panel parent;
        private final Setting setting;
        private final int index;

        private double renderX;
        private double renderY;
        private double renderWidth;
        private double renderHeight;
        private double hoverProgress;

        private SettingRow(Panel parent, Setting setting, int index) {
            this.parent = parent;
            this.setting = setting;
            this.index = index;
        }

        private void update(double deltaMs, double mouseX, double mouseY) {
            boolean hovered = hitTest(mouseX, mouseY);
            double hoverTarget = hovered ? 1.0D : 0.0D;
            hoverProgress += (hoverTarget - hoverProgress) * Math.min(1.0D, deltaMs / HOVER_MS);
        }

        private void render(DrawContext context, int mouseX, int mouseY, long now, double panelAlpha) {
            boolean hovered = hitTest(mouseX, mouseY);
            boolean active = parent.isSettingActive(setting);
            double effectiveHover = hovered ? Math.max(hoverProgress, 0.2D) : hoverProgress;
            int backgroundColor = blend(0x00000000, MODULE_BG_HOVER, effectiveHover);
            if (active) {
                backgroundColor = blend(backgroundColor, MODULE_BG_ENABLED, 0.9D);
            }

            if (((backgroundColor >>> 24) & 0xFF) > 0) {
                fillRect(context, renderX, renderY, renderWidth, renderHeight, applyAlpha(backgroundColor, panelAlpha));
            }

            int textColor = blend(MODULE_TEXT_DISABLED, MODULE_TEXT_HOVER, effectiveHover);
            if (active) {
                textColor = blend(textColor, MODULE_TEXT_ENABLED, 0.9D);
            }

            String valueText = getSettingValueText(setting,
                    setting == parent.editingStringSetting,
                    setting == parent.listeningBindSetting);
            int valueColor = active ? MODULE_TEXT_HOVER : MODULE_TEXT_DISABLED;
            valueColor = blend(valueColor, MODULE_TEXT_HOVER, effectiveHover);

            drawScaledText(context, setting.getName().toString(), renderX + 10.0D, renderY + 5.0D, 8.0D / 9.0D,
                    applyAlpha(textColor, panelAlpha));

            double valueWidth = getTextWidth(valueText, 8.0D, false, 0.0D);
            drawScaledText(context, valueText, renderX + renderWidth - valueWidth - 10.0D, renderY + 5.0D,
                    8.0D / 9.0D, applyAlpha(valueColor, panelAlpha));

            if (setting instanceof NumberSetting numberSetting && isThemeInteractiveNumberSetting(numberSetting)) {
                double sliderX = renderX + 10.0D;
                double sliderWidth = renderWidth - 20.0D;
                double sliderY = renderY + renderHeight - 4.0D;
                double sliderHeight = 3.0D;
                double progress = (numberSetting.getValue() - numberSetting.getMin())
                        / (numberSetting.getMax() - numberSetting.getMin());
                double knobX = sliderX + ((sliderWidth - 6.0D) * clamp01(progress));

                fillRoundedRect(context, sliderX, sliderY, sliderWidth, sliderHeight,
                        1.5D, 1.5D, 1.5D, 1.5D, applyAlpha(blend(MODULE_TOGGLE_OFF, PANEL_BORDER, 0.45D), panelAlpha));
                fillHorizontalRoundedGradient(context, sliderX, sliderY, sliderWidth, sliderHeight,
                        1.5D, 1.5D, 1.5D, 1.5D,
                        applyAlpha(getThemeSliderStartColor(numberSetting), panelAlpha),
                        applyAlpha(getThemeSliderEndColor(numberSetting), panelAlpha));
                fillRoundedRect(context, knobX, sliderY - 2.0D, 6.0D, 7.0D,
                        3.0D, 3.0D, 3.0D, 3.0D, applyAlpha(ClientTheme.getHeaderTextColor(), panelAlpha));
            }
        }

        private boolean mouseClicked(double mouseX, int button) {
            parent.editingStringSetting = null;
            parent.listeningBindSetting = null;

            if (setting instanceof BooleanSetting booleanSetting) {
                booleanSetting.toggle();
                return true;
            }

            if (setting instanceof NumberSetting numberSetting) {
                if (isThemeInteractiveNumberSetting(numberSetting)) {
                    setThemeSliderValue(numberSetting, mouseX, renderX + 10.0D, renderWidth - 20.0D);
                    return true;
                }
                double delta = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT ? -numberSetting.getFormat() : numberSetting.getFormat();
                numberSetting.getValue(numberSetting.getValue() + delta);
                return true;
            }

            if (setting instanceof MinMaxSetting minMaxSetting) {
                boolean adjustMin = mouseX < renderX + (renderWidth * 0.5D);
                double direction = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT ? -1.0D : 1.0D;
                double step = minMaxSetting.getStep() * direction;
                if (adjustMin) {
                    double nextMin = Math.min(minMaxSetting.getCurrentMax(), minMaxSetting.getCurrentMin() + step);
                    minMaxSetting.setCurrentMin(nextMin);
                } else {
                    double nextMax = Math.max(minMaxSetting.getCurrentMin(), minMaxSetting.getCurrentMax() + step);
                    minMaxSetting.setCurrentMax(nextMax);
                }
                return true;
            }

            if (setting instanceof ModeSetting<?> modeSetting) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    modeSetting.cycleDown();
                } else {
                    modeSetting.cycleUp();
                }
                return true;
            }

            if (setting instanceof ModuleKeybindSetting moduleKeybindSetting) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                    moduleKeybindSetting.clear();
                    parent.listeningModuleKeybindSetting = null;
                    return true;
                }

                parent.listeningModuleKeybindSetting = moduleKeybindSetting;
                return true;
            }

            if (setting instanceof BindSetting bindSetting) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                    bindSetting.setValue(GLFW.GLFW_KEY_UNKNOWN);
                    bindSetting.setListening(false);
                    return true;
                }

                bindSetting.setListening(true);
                parent.listeningBindSetting = bindSetting;
                return true;
            }

            if (setting instanceof StringSetting stringSetting) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    stringSetting.setValue("");
                    return true;
                }

                parent.editingStringSetting = stringSetting;
                return true;
            }

            return false;
        }

        private void setBounds(double x, double y, double width, double height) {
            this.renderX = x;
            this.renderY = y;
            this.renderWidth = width;
            this.renderHeight = height;
        }

        private boolean hitTest(double mouseX, double mouseY) {
            return mouseX >= renderX && mouseX <= renderX + renderWidth && mouseY >= renderY && mouseY <= renderY + renderHeight;
        }
    }

    private final class Panel {
        private final String title;
        private final List<ModuleButton> moduleButtons = new ArrayList<>();
        private final List<SettingRow> settingRows = new ArrayList<>();
        private final boolean settingsStub;
        private final Panel parentPanel;
        private final ModuleButton attachedButton;
        private final int openIndex;

        private double x;
        private double y;
        private double scroll;
        private double scrollTarget;

        private boolean collapsed;
        private boolean headerPressed;
        private boolean dragging;
        private boolean dragMoved;
        private double dragOffsetX;
        private double dragOffsetY;
        private double pressedX;
        private double pressedY;
        private double lastHeaderClickX;
        private double lastHeaderClickY;
        private long lastHeaderClickAt;
        private long dragReleasedAt = -1L;
        private long expansionStartedAt;
        private long expansionDuration = EXPAND_MS;
        private double expansionStart = 1.0D;
        private double expansionTarget = 1.0D;
        private long settingsOpenedAt;
        private StringSetting editingStringSetting;
        private BindSetting listeningBindSetting;
        private ModuleKeybindSetting moduleKeybindSetting;
        private ModuleKeybindSetting listeningModuleKeybindSetting;

        private Panel(String title, List<Module> modules, int openIndex, double x, double y) {
            this.title = title;
            this.settingsStub = false;
            this.parentPanel = null;
            this.attachedButton = null;
            this.openIndex = openIndex;
            this.x = x;
            this.y = y;
            this.expansionStartedAt = now();

            for (int i = 0; i < modules.size(); i++) {
                moduleButtons.add(new ModuleButton(this, modules.get(i), i));
            }
        }

        private Panel(Panel parentPanel, ModuleButton attachedButton, int openIndex) {
            this.title = attachedButton.module.getName();
            this.settingsStub = true;
            this.parentPanel = parentPanel;
            this.attachedButton = attachedButton;
            this.openIndex = openIndex;
            this.settingsOpenedAt = now();
            this.expansionStartedAt = settingsOpenedAt;
            this.moduleKeybindSetting = new ModuleKeybindSetting(attachedButton.module);
            syncSettingRows();
        }

        private void update(long now, double deltaMs, double mouseX, double mouseY) {
            if (settingsStub) {
                syncSettingRows();
            }

            scroll += (scrollTarget - scroll) * Math.min(1.0D, deltaMs / 60.0D);
            scroll = Math.max(0.0D, scroll);

            for (ModuleButton moduleButton : moduleButtons) {
                moduleButton.update(now, deltaMs, mouseX, mouseY);
            }

            for (SettingRow settingRow : settingRows) {
                settingRow.update(deltaMs, mouseX, mouseY);
            }

            if (!dragging && dragReleasedAt > 0L && now - dragReleasedAt >= DRAG_SETTLE_MS) {
                dragReleasedAt = -1L;
            }
        }

        private void render(DrawContext context, int mouseX, int mouseY, long now) {
            double baseX = getRenderX(now);
            double baseY = getRenderY(now);
            double alpha = getPanelAlpha(now);
            if (alpha <= 0.0D) {
                return;
            }

            double expansion = settingsStub ? 1.0D : getExpansion(now);
            double visibleBodyHeight = Math.min(getContentHeight(), getMaxBodyHeight(baseY));
            double animatedBodyHeight = settingsStub
                    ? visibleBodyHeight
                    : Math.max(0.0D, visibleBodyHeight * Math.max(0.0D, expansion));
            double panelHeight = HEADER_HEIGHT + animatedBodyHeight;

            fillRoundedRect(context, baseX, baseY, PANEL_WIDTH, panelHeight,
                    PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS,
                    applyAlpha(PANEL_BACKGROUND, alpha));
            fillHorizontalRoundedGradient(context, baseX, baseY, PANEL_WIDTH, HEADER_HEIGHT,
                    PANEL_RADIUS, PANEL_RADIUS, 0.0D, 0.0D,
                    applyAlpha(HEADER_LEFT, alpha), applyAlpha(HEADER_RIGHT, alpha));

            fillRect(context, baseX + 1.0D, baseY + HEADER_HEIGHT - 1.0D, PANEL_WIDTH - 2.0D, 2.0D,
                    applyAlpha(PANEL_BACKGROUND, alpha));
            if (settingsStub) {
                drawScaledText(context, title, baseX + 8.0D, baseY + 5.0D, 0.9D, applyAlpha(HEADER_TEXT, alpha));
                drawCloseX(context, baseX + PANEL_WIDTH - 10.0D, baseY + 9.0D, applyAlpha(MODULE_TOGGLE_ON, alpha));

                if (settingRows.isEmpty()) {
                    double messageWidth = getTextWidth("No settings available.", 8.0D, false, 0.0D);
                    drawScaledText(context, "No settings available.",
                            baseX + ((PANEL_WIDTH - messageWidth) * 0.5D),
                            baseY + HEADER_HEIGHT + ((visibleBodyHeight - 8.0D) * 0.5D),
                            8.0D / 9.0D,
                            applyAlpha(SETTINGS_TEXT, alpha));
                } else {
                    beginClip(baseX + BODY_INSET, baseY + HEADER_HEIGHT, PANEL_WIDTH - (BODY_INSET * 2.0D),
                            Math.max(0.0D, animatedBodyHeight - 1.0D));
                    for (int i = 0; i < settingRows.size(); i++) {
                        SettingRow settingRow = settingRows.get(i);
                        double rowY = baseY + HEADER_HEIGHT + (i * SETTING_ROW_HEIGHT) - scroll;
                        settingRow.setBounds(baseX + BODY_INSET, rowY, PANEL_WIDTH - (BODY_INSET * 2.0D), SETTING_ROW_HEIGHT);
                        settingRow.render(context, mouseX, mouseY, now, alpha);
                    }
                    endClip();
                }

                drawRoundedOutline(context, baseX, baseY, PANEL_WIDTH, panelHeight,
                        PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS,
                        applyAlpha(PANEL_BORDER, alpha));
                fillRoundedRect(context, baseX + BODY_INSET, baseY + panelHeight - 4.0D,
                        PANEL_WIDTH - (BODY_INSET * 2.0D), 3.0D,
                        0.0D, 0.0D, PANEL_RADIUS - 1.0D, PANEL_RADIUS - 1.0D,
                        applyAlpha(PANEL_BACKGROUND, alpha));
                return;
            }

            drawSpacedHeaderText(context, title, baseX + 8.0D, baseY + 5.0D, applyAlpha(HEADER_TEXT, alpha));
            drawChevron(context, baseX + PANEL_WIDTH - 12.0D, baseY + (HEADER_HEIGHT / 2.0D),
                    lerp(0.0D, 90.0D, Math.min(1.0D, Math.max(0.0D, expansion))),
                    applyAlpha(HEADER_TEXT, alpha));

            if (animatedBodyHeight <= 0.5D) {
                return;
            }

            beginClip(baseX + BODY_INSET, baseY + HEADER_HEIGHT, PANEL_WIDTH - (BODY_INSET * 2.0D),
                    Math.max(0.0D, animatedBodyHeight - 1.0D));
            for (int i = 0; i < moduleButtons.size(); i++) {
                ModuleButton moduleButton = moduleButtons.get(i);
                double rowY = baseY + HEADER_HEIGHT + (i * ROW_HEIGHT) - scroll;
                moduleButton.setBounds(baseX + BODY_INSET, rowY, PANEL_WIDTH - (BODY_INSET * 2.0D), ROW_HEIGHT);
                moduleButton.render(context, mouseX, mouseY, now, alpha);
            }
            endClip();

            drawRoundedOutline(context, baseX, baseY, PANEL_WIDTH, panelHeight,
                    PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS,
                    applyAlpha(PANEL_BORDER, alpha));
            fillRoundedRect(context, baseX + BODY_INSET, baseY + panelHeight - 4.0D,
                    PANEL_WIDTH - (BODY_INSET * 2.0D), 3.0D,
                    0.0D, 0.0D, PANEL_RADIUS - 1.0D, PANEL_RADIUS - 1.0D,
                    applyAlpha(PANEL_BACKGROUND, alpha));
        }

        private boolean mouseClicked(double mouseX, double mouseY, int button, long now) {
            if (settingsStub) {
                return handleSettingsClick(mouseX, mouseY, button, now);
            }

            double renderX = getRenderX(now);
            double renderY = getRenderY(now);
            double renderHeight = HEADER_HEIGHT
                    + (Math.min(getContentHeight(), getMaxBodyHeight(renderY)) * Math.max(0.0D, getExpansion(now)));

            if (!contains(mouseX, mouseY, renderX, renderY, PANEL_WIDTH, renderHeight)) {
                return false;
            }

            if (contains(mouseX, mouseY, renderX, renderY, PANEL_WIDTH, HEADER_HEIGHT)) {
                headerPressed = true;
                dragging = false;
                dragMoved = false;
                dragOffsetX = mouseX - x;
                dragOffsetY = mouseY - y;
                pressedX = mouseX;
                pressedY = mouseY;
                return true;
            }

            for (ModuleButton moduleButton : moduleButtons) {
                if (moduleButton.hitTest(mouseX, mouseY)) {
                    return moduleButton.mouseClicked(button, now);
                }
            }

            return true;
        }

        private boolean mouseReleased(double mouseX, double mouseY, int button) {
            if (settingsStub) {
                return false;
            }

            if (!headerPressed) {
                return dragging;
            }

            long now = now();
            boolean wasDragging = dragging;
            headerPressed = false;
            dragging = false;

            if (wasDragging) {
                dragReleasedAt = now;
                return true;
            }

            boolean stillOnHeader = contains(mouseX, mouseY, getRenderX(now), getRenderY(now), PANEL_WIDTH, HEADER_HEIGHT);
            boolean sameSpot = Math.abs(mouseX - pressedX) < 3.0D && Math.abs(mouseY - pressedY) < 3.0D;
            if (stillOnHeader && sameSpot && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                if (now - lastHeaderClickAt <= DOUBLE_CLICK_MS
                        && Math.abs(mouseX - lastHeaderClickX) < 4.0D
                        && Math.abs(mouseY - lastHeaderClickY) < 4.0D) {
                    lastHeaderClickAt = 0L;
                    return true;
                }

                toggleCollapsed(now);
                lastHeaderClickAt = now;
                lastHeaderClickX = mouseX;
                lastHeaderClickY = mouseY;
                return true;
            }

            return false;
        }

        private boolean mouseDragged(double mouseX, double mouseY, int button) {
            if (settingsStub || !headerPressed || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                return false;
            }

            if (!dragMoved && (Math.abs(mouseX - pressedX) > 2.0D || Math.abs(mouseY - pressedY) > 2.0D)) {
                dragMoved = true;
                dragging = true;
            }

            if (dragging) {
                x = MathHelper.clamp(mouseX - dragOffsetX, 8.0D, Math.max(8.0D, width - PANEL_WIDTH - 8.0D));
                y = MathHelper.clamp(mouseY - dragOffsetY, 8.0D, Math.max(8.0D, height - HEADER_HEIGHT - 8.0D));
                return true;
            }

            return false;
        }

        private boolean mouseScrolled(double mouseX, double mouseY, double verticalAmount) {
            long now = now();
            double renderX = getRenderX(now);
            double renderY = getRenderY(now);
            double viewportHeight = Math.min(getContentHeight(), getMaxBodyHeight(renderY));
            double currentBodyHeight = settingsStub
                    ? viewportHeight
                    : viewportHeight * Math.max(0.0D, getExpansion(now));

            if (!contains(mouseX, mouseY, renderX, renderY + HEADER_HEIGHT, PANEL_WIDTH, currentBodyHeight)) {
                return false;
            }

            double maxScroll = Math.max(0.0D, getContentHeight() - viewportHeight);
            if (maxScroll <= 0.0D) {
                return false;
            }

            scrollTarget = MathHelper.clamp(scrollTarget - (verticalAmount * 14.0D), 0.0D, maxScroll);
            return true;
        }

        private boolean shouldStayAttached() {
            return !settingsStub || (parentPanel != null && attachedButton != null && panels.contains(parentPanel));
        }

        private boolean handleSettingsClick(double mouseX, double mouseY, int button, long now) {
            double renderX = getRenderX(now);
            double renderY = getRenderY(now);
            double panelHeight = HEADER_HEIGHT + Math.min(getContentHeight(), getMaxBodyHeight(renderY));

            if (!contains(mouseX, mouseY, renderX, renderY, PANEL_WIDTH, panelHeight)) {
                return false;
            }

            if (contains(mouseX, mouseY, renderX + PANEL_WIDTH - 15.0D, renderY + 4.0D, 10.0D, 10.0D)) {
                settingsPanel = null;
                return true;
            }

            for (SettingRow settingRow : settingRows) {
                if (settingRow.hitTest(mouseX, mouseY) && (button == GLFW.GLFW_MOUSE_BUTTON_LEFT
                        || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT
                        || button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE)) {
                    return settingRow.mouseClicked(mouseX, button);
                }
            }

            editingStringSetting = null;
            listeningBindSetting = null;
            listeningModuleKeybindSetting = null;
            return button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        }

        private double getPanelAlpha(long now) {
            double alpha = getPanelFade(now, openIndex);
            if (settingsStub) {
                alpha *= easeOut(clamp01((now - settingsOpenedAt) / (double) SETTINGS_OPEN_MS));
            }
            alpha *= lerp(1.0D, 0.85D, getDragVisual(now));
            return alpha;
        }

        private double getRenderX(long now) {
            if (!settingsStub) {
                return x;
            }

            double targetX = parentPanel.getRenderX(now) + PANEL_WIDTH + 10.0D;
            double progress = easeOut(clamp01((now - settingsOpenedAt) / (double) SETTINGS_OPEN_MS));
            return targetX + lerp(-10.0D, 0.0D, progress);
        }

        private double getRenderY(long now) {
            if (!settingsStub) {
                return y + getPanelTranslateY(now, openIndex);
            }

            double maxPanelHeight = HEADER_HEIGHT + Math.min(getContentHeight(), getMaxBodyHeight(20.0D));
            double targetY = attachedButton != null
                    ? MathHelper.clamp(attachedButton.getRenderY(), 20.0D, Math.max(20.0D, height - maxPanelHeight - 20.0D))
                    : 20.0D;
            return targetY + getPanelTranslateY(now, openIndex);
        }

        private double getDragVisual(long now) {
            if (dragging) {
                return 1.0D;
            }

            if (dragReleasedAt < 0L) {
                return 0.0D;
            }

            return 1.0D - easeOut(clamp01((now - dragReleasedAt) / (double) DRAG_SETTLE_MS));
        }

        private double getContentHeight() {
            if (settingsStub) {
                return settingRows.isEmpty() ? 40.0D : settingRows.size() * SETTING_ROW_HEIGHT;
            }

            return moduleButtons.size() * ROW_HEIGHT;
        }

        private double getMaxBodyHeight(double renderY) {
            return Math.max(0.0D, height - renderY - HEADER_HEIGHT - 20.0D);
        }

        private double getExpansion(long now) {
            if (settingsStub) {
                return 1.0D;
            }

            double progress = clamp01((now - expansionStartedAt) / (double) expansionDuration);
            if (progress >= 1.0D) {
                return expansionTarget;
            }

            double eased = expansionTarget > expansionStart
                    ? cubicBezier(progress, 0.34D, 1.56D, 0.64D, 1.0D)
                    : cubicBezier(progress, 0.4D, 0.0D, 0.2D, 1.0D);
            return lerp(expansionStart, expansionTarget, eased);
        }

        private void toggleCollapsed(long now) {
            expansionStart = Math.max(0.0D, getExpansion(now));
            collapsed = !collapsed;
            expansionTarget = collapsed ? 0.0D : 1.0D;
            expansionStartedAt = now;
            expansionDuration = collapsed ? COLLAPSE_MS : EXPAND_MS;

            if (collapsed && settingsPanel != null && settingsPanel.parentPanel == this) {
                settingsPanel = null;
            }
        }

        private void syncSettingRows() {
            if (!settingsStub || attachedButton == null) {
                return;
            }

            settingRows.clear();
            int rowIndex = 0;
            if (moduleKeybindSetting != null) {
                settingRows.add(new SettingRow(this, moduleKeybindSetting, rowIndex++));
            }
            for (Setting setting : attachedButton.module.getSettings()) {
                if (!setting.isVisible()) {
                    continue;
                }

                settingRows.add(new SettingRow(this, setting, rowIndex++));
            }

            if (editingStringSetting != null && settingRows.stream().noneMatch(row -> row.setting == editingStringSetting)) {
                editingStringSetting = null;
            }
            if (listeningBindSetting != null && settingRows.stream().noneMatch(row -> row.setting == listeningBindSetting)) {
                listeningBindSetting.setListening(false);
                listeningBindSetting = null;
            }
            if (listeningModuleKeybindSetting != null && settingRows.stream().noneMatch(row -> row.setting == listeningModuleKeybindSetting)) {
                listeningModuleKeybindSetting = null;
            }
        }

        private boolean isSettingActive(Setting setting) {
            return setting == editingStringSetting || setting == listeningBindSetting || setting == listeningModuleKeybindSetting;
        }

        private boolean isLastVisibleSettingRow(int rowIndex, long now) {
            if (!settingsStub || rowIndex != settingRows.size() - 1) {
                return false;
            }

            return scroll <= 0.01D
                    && getContentHeight() <= getMaxBodyHeight(getRenderY(now)) + 0.01D;
        }

        private boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (!settingsStub) {
                return false;
            }

            if (listeningBindSetting != null) {
                if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
                    listeningBindSetting.setValue(GLFW.GLFW_KEY_UNKNOWN);
                } else {
                    listeningBindSetting.setValue(keyCode);
                }
                listeningBindSetting.setListening(false);
                listeningBindSetting = null;
                return true;
            }

            if (listeningModuleKeybindSetting != null) {
                if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
                    listeningModuleKeybindSetting.clear();
                } else {
                    listeningModuleKeybindSetting.setValue(keyCode);
                }
                listeningModuleKeybindSetting = null;
                return true;
            }

            if (editingStringSetting == null) {
                return false;
            }

            if (keyCode == GLFW.GLFW_KEY_ESCAPE || keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                editingStringSetting = null;
                return true;
            }

            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                String value = editingStringSetting.getValue();
                if (value != null && !value.isEmpty()) {
                    editingStringSetting.setValue(value.substring(0, value.length() - 1));
                }
                return true;
            }

            return false;
        }

        private boolean charTyped(char chr, int modifiers) {
            if (!settingsStub || editingStringSetting == null) {
                return false;
            }

            if (chr < 32 || chr == 127) {
                return false;
            }

            String current = editingStringSetting.getValue();
            if (current == null) {
                current = "";
            }

            if (current.length() >= 32) {
                return true;
            }

            editingStringSetting.setValue(current + chr);
            return true;
        }

        private boolean contains(double mouseX, double mouseY, double x, double y, double width, double height) {
            return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        }
    }

    private static final class ModuleKeybindSetting extends Setting {
        private final Module module;

        private ModuleKeybindSetting(Module module) {
            super("Keybind");
            this.module = module;
            this.description = "Primary toggle keybind";
        }

        private int getValue() {
            return module.getKeyCode();
        }

        private void setValue(int keyCode) {
            module.setKeyCode(keyCode);
        }

        private void clear() {
            module.clearKeybind();
        }
    }

    private final class ModuleButton {
        private final Panel parent;
        private final Module module;
        private final int index;

        private double renderX;
        private double renderY;
        private double renderWidth;
        private double renderHeight;
        private double hoverProgress;
        private double borderProgress;
        private double borderStartProgress;
        private double borderTargetProgress;
        private long borderAnimationStartedAt;
        private long borderAnimationDuration = BORDER_ON_MS;
        private long toggleFlashStartedAt = -1L;
        private long toggleScaleStartedAt = -1L;

        private ModuleButton(Panel parent, Module module, int index) {
            this.parent = parent;
            this.module = module;
            this.index = index;
            this.borderProgress = module.isEnabled() ? 1.0D : 0.0D;
            this.borderStartProgress = borderProgress;
            this.borderTargetProgress = borderProgress;
            this.borderAnimationStartedAt = now();
        }

        private void update(long now, double deltaMs, double mouseX, double mouseY) {
            boolean hovered = hitTest(mouseX, mouseY);
            double hoverTarget = hovered ? 1.0D : 0.0D;
            hoverProgress += (hoverTarget - hoverProgress) * Math.min(1.0D, deltaMs / HOVER_MS);

            double borderElapsed = clamp01((now - borderAnimationStartedAt) / (double) borderAnimationDuration);
            double eased = borderTargetProgress > borderStartProgress ? easeOut(borderElapsed) : easeIn(borderElapsed);
            borderProgress = lerp(borderStartProgress, borderTargetProgress, eased);
            if (borderElapsed >= 1.0D) {
                borderProgress = borderTargetProgress;
            }
        }

        private void render(DrawContext context, int mouseX, int mouseY, long now, double panelAlpha) {
            boolean hovered = hitTest(mouseX, mouseY);
            double effectiveHover = hovered ? Math.max(hoverProgress, 0.25D) : hoverProgress;
            double enabledProgress = borderProgress;

            int textColor = blend(MODULE_TEXT_DISABLED, MODULE_TEXT_ENABLED, enabledProgress);
            textColor = blend(textColor, MODULE_TEXT_HOVER, effectiveHover);
            textColor = applyAlpha(textColor, panelAlpha);

            int backgroundColor = blend(0x00000000, MODULE_BG_ENABLED, enabledProgress);
            backgroundColor = blend(backgroundColor, MODULE_BG_HOVER, effectiveHover);

            if (toggleFlashStartedAt > 0L) {
                double flashProgress = clamp01((now - toggleFlashStartedAt) / (double) TOGGLE_FLASH_MS);
                int flashColor = blend(MODULE_BG_FLASH, blend(0x00000000, MODULE_BG_ENABLED, enabledProgress), easeOut(flashProgress));
                backgroundColor = blend(backgroundColor, flashColor, 0.85D);
                if (flashProgress >= 1.0D) {
                    toggleFlashStartedAt = -1L;
                }
            }

            if (((backgroundColor >>> 24) & 0xFF) > 0) {
                fillRect(context, renderX, renderY, renderWidth, renderHeight, applyAlpha(backgroundColor, panelAlpha));
            }

            drawScaledText(context, module.getName(), renderX + 10.0D, renderY + 4.0D, 8.0D / 9.0D, textColor);

            double indicatorScale = 1.0D;
            if (toggleScaleStartedAt > 0L) {
                double pulseProgress = clamp01((now - toggleScaleStartedAt) / (double) TOGGLE_SCALE_MS);
                indicatorScale = pulseProgress < 0.5D
                        ? lerp(1.0D, 1.4D, pulseProgress / 0.5D)
                        : lerp(1.4D, 1.0D, (pulseProgress - 0.5D) / 0.5D);
                if (pulseProgress >= 1.0D) {
                    toggleScaleStartedAt = -1L;
                }
            }

            int indicatorColor = blend(MODULE_TOGGLE_OFF, MODULE_TOGGLE_ON, enabledProgress);
            fillCircle(context, renderX + renderWidth - 12.0D, renderY + 8.0D, 3.0D * indicatorScale,
                    applyAlpha(indicatorColor, panelAlpha));
        }

        private boolean mouseClicked(int button, long now) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                if (!module.isLocked()) {
                    module.toggle();
                    animateToggle(now);
                }
                return true;
            }

            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                toggleSettingsPanel(parent, this);
                return true;
            }

            if (button == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
                module.clearKeybind();
                return true;
            }

            return false;
        }

        private void animateToggle(long now) {
            toggleFlashStartedAt = now;
            toggleScaleStartedAt = now;
            borderStartProgress = borderProgress;
            borderTargetProgress = module.isEnabled() ? 1.0D : 0.0D;
            borderAnimationStartedAt = now;
            borderAnimationDuration = module.isEnabled() ? BORDER_ON_MS : BORDER_OFF_MS;
        }

        private void setBounds(double x, double y, double width, double height) {
            this.renderX = x;
            this.renderY = y;
            this.renderWidth = width;
            this.renderHeight = height;
        }

        private boolean hitTest(double mouseX, double mouseY) {
            return mouseX >= renderX && mouseX <= renderX + renderWidth && mouseY >= renderY && mouseY <= renderY + renderHeight;
        }

        private double getRenderY() {
            return renderY;
        }

        private boolean isLastVisibleRow(long now) {
            if (index != parent.moduleButtons.size() - 1 || parent.settingsStub) {
                return false;
            }

            double expansion = parent.getExpansion(now);
            if (expansion < 0.999D) {
                return false;
            }

            return parent.scroll <= 0.01D
                    && parent.getContentHeight() <= parent.getMaxBodyHeight(parent.getRenderY(now)) + 0.01D;
        }
    }
}
