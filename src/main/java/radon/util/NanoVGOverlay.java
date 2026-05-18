package radon.util;

import com.mojang.blaze3d.systems.RenderSystem;
import radon.module.modules.client.ThemeModule;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.BufferUtils;
import org.lwjgl.nanovg.NVGColor;
import org.lwjgl.nanovg.NVGPaint;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;

import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.lwjgl.nanovg.NanoVG.*;
import static org.lwjgl.nanovg.NanoVGGL3.*;

public final class NanoVGOverlay {
    private static final String FONT_REGULAR = "radon-overlay";
    private static final String FONT_BOLD = "radon-overlay-bold";
    private static final NVGColor COLOR_A = NVGColor.create();
    private static final NVGColor COLOR_B = NVGColor.create();
    private static final NVGPaint PAINT = NVGPaint.create();
    private static final FloatBuffer TEXT_BOUNDS = BufferUtils.createFloatBuffer(4);

    private static long vg = -1L;
    private static ThemeModule.FontMode loadedFontMode;
    private static int previousGlProgram;
    private static int previousGlVertexArray;
    private static int previousGlArrayBuffer;
    private static int previousGlElementArrayBuffer;
    private static int previousGlActiveTexture;
    private static int previousGlTexture2D;
    private static boolean previousGlBlend;
    private static boolean previousGlCull;
    private static boolean previousGlDepth;
    private static boolean previousGlScissor;
    private static boolean previousGlStencil;

    private NanoVGOverlay() {
    }

    public static boolean beginFrame(MinecraftClient client) {
        if (client == null || !ensureContext()) {
            return false;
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
        return true;
    }

    public static void endFrame() {
        if (vg == -1L) {
            return;
        }

        nvgEndFrame(vg);
        GL11C.glDisable(GL11C.GL_STENCIL_TEST);
        GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        restoreGlState();
    }

    public static void fillRect(double x, double y, double width, double height, int color) {
        if (vg == -1L || ((color >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgBeginPath(vg);
        nvgRect(vg, (float) x, (float) y, (float) width, (float) height);
        nvgFillColor(vg, toColor(color, COLOR_A));
        nvgFill(vg);
    }

    public static void fillRoundedRect(double x, double y, double width, double height,
                                       double topLeft, double topRight, double bottomRight, double bottomLeft,
                                       int color) {
        if (vg == -1L || ((color >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgBeginPath(vg);
        nvgRoundedRectVarying(vg, (float) x, (float) y, (float) width, (float) height,
                (float) topLeft, (float) topRight, (float) bottomRight, (float) bottomLeft);
        nvgFillColor(vg, toColor(color, COLOR_A));
        nvgFill(vg);
    }

    public static void drawRoundedOutline(double x, double y, double width, double height,
                                          double topLeft, double topRight, double bottomRight, double bottomLeft,
                                          int color) {
        if (vg == -1L || ((color >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgBeginPath(vg);
        nvgRoundedRectVarying(vg, (float) x, (float) y, (float) width, (float) height,
                (float) topLeft, (float) topRight, (float) bottomRight, (float) bottomLeft);
        nvgStrokeWidth(vg, 1.0F);
        nvgStrokeColor(vg, toColor(color, COLOR_A));
        nvgStroke(vg);
    }

    public static void fillHorizontalRoundedGradient(double x, double y, double width, double height,
                                                     double topLeft, double topRight, double bottomRight, double bottomLeft,
                                                     int leftColor, int rightColor) {
        if (vg == -1L) {
            return;
        }

        nvgBeginPath(vg);
        nvgRoundedRectVarying(vg, (float) x, (float) y, (float) width, (float) height,
                (float) topLeft, (float) topRight, (float) bottomRight, (float) bottomLeft);
        nvgLinearGradient(vg, (float) x, (float) y, (float) (x + width), (float) y,
                toColor(leftColor, COLOR_A), toColor(rightColor, COLOR_B), PAINT);
        nvgFillPaint(vg, PAINT);
        nvgFill(vg);
    }

    public static void drawShadow(double x, double y, double width, double height, double radius, int shadowColor) {
        if (vg == -1L || ((shadowColor >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgSave(vg);
        nvgResetScissor(vg);
        nvgGlobalCompositeOperation(vg, NVG_SOURCE_OVER);
        drawShadowLayer(x - 11.0D, y - 7.0D, width + 22.0D, height + 22.0D, radius + 11.0D, applyAlpha(shadowColor, 0.18D));
        drawShadowLayer(x - 7.0D, y - 4.0D, width + 14.0D, height + 14.0D, radius + 7.0D, applyAlpha(shadowColor, 0.28D));
        drawShadowLayer(x - 3.0D, y - 1.0D, width + 6.0D, height + 6.0D, radius + 3.0D, applyAlpha(shadowColor, 0.42D));
        nvgRestore(vg);
    }

    public static void drawText(String text, double x, double y, double size, boolean bold, double letterSpacing, int color) {
        if (vg == -1L || text == null || text.isEmpty()) {
            return;
        }

        nvgFontFace(vg, bold ? FONT_BOLD : FONT_REGULAR);
        nvgFontSize(vg, (float) size);
        nvgTextLetterSpacing(vg, (float) letterSpacing);
        nvgTextAlign(vg, NVG_ALIGN_LEFT | NVG_ALIGN_TOP);
        nvgFillColor(vg, toColor(color, COLOR_A));
        nvgText(vg, (float) x, (float) y, text);
    }

    public static double getTextWidth(String text, double size, boolean bold, double letterSpacing) {
        if (vg == -1L || text == null || text.isEmpty()) {
            return 0.0D;
        }

        nvgFontFace(vg, bold ? FONT_BOLD : FONT_REGULAR);
        nvgFontSize(vg, (float) size);
        nvgTextLetterSpacing(vg, (float) letterSpacing);
        TEXT_BOUNDS.clear();
        nvgTextBounds(vg, 0.0F, 0.0F, text, TEXT_BOUNDS);
        return TEXT_BOUNDS.get(2) - TEXT_BOUNDS.get(0);
    }

    private static boolean ensureContext() {
        ThemeModule.FontMode requestedFontMode = ThemeModule.getFontMode();
        if (vg != -1L && requestedFontMode == loadedFontMode) {
            return true;
        }

        destroy();
        vg = nvgCreate(NVG_ANTIALIAS | NVG_STENCIL_STROKES);
        if (vg == 0L) {
            vg = -1L;
            return false;
        }

        String regularFont = findFontPath(ClientTheme.getRegularFontCandidates());
        String boldFont = findFontPath(ClientTheme.getBoldFontCandidates());
        if (regularFont == null) {
            destroy();
            return false;
        }

        if (nvgCreateFont(vg, FONT_REGULAR, regularFont) == -1) {
            destroy();
            return false;
        }

        String resolvedBold = boldFont != null ? boldFont : regularFont;
        if (nvgCreateFont(vg, FONT_BOLD, resolvedBold) == -1) {
            destroy();
            return false;
        }

        loadedFontMode = requestedFontMode;
        return true;
    }

    private static void destroy() {
        if (vg != -1L) {
            nvgDelete(vg);
            vg = -1L;
        }
        loadedFontMode = null;
    }

    private static void captureGlState() {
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

    private static void restoreGlState() {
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

    private static String findFontPath(String[] candidates) {
        for (String candidate : candidates) {
            if (Files.exists(Path.of(candidate))) {
                return candidate;
            }
        }
        return null;
    }

    private static NVGColor toColor(int color, NVGColor target) {
        target.r(((color >> 16) & 0xFF) / 255.0F);
        target.g(((color >> 8) & 0xFF) / 255.0F);
        target.b((color & 0xFF) / 255.0F);
        target.a(((color >>> 24) & 0xFF) / 255.0F);
        return target;
    }

    private static int applyAlpha(int color, double alphaScale) {
        int alpha = (int) Math.round(((color >>> 24) & 0xFF) * Math.max(0.0D, Math.min(1.0D, alphaScale)));
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private static void drawShadowLayer(double x, double y, double width, double height, double radius, int color) {
        if (((color >>> 24) & 0xFF) == 0) {
            return;
        }

        nvgBeginPath(vg);
        nvgRoundedRectVarying(vg, (float) x, (float) y, (float) width, (float) height,
                (float) radius, (float) radius, (float) radius, (float) radius);
        nvgFillColor(vg, toColor(color, COLOR_A));
        nvgFill(vg);
    }
}
