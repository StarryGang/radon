package radon.gui;

import radon.module.modules.client.HudModule;
import radon.util.ClientTheme;
import radon.util.NanoVGOverlay;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class HudEditorScreen extends Screen {
    private static final int PANEL_RADIUS = 8;
    private static final int HEADER_HEIGHT = 14;

    public HudEditorScreen() {
        super(Text.literal("Radon HUD Editor"));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        if (!NanoVGOverlay.beginFrame(this.client)) {
            return;
        }

        HudModule hudModule = HudModule.INSTANCE;
        if (hudModule != null) {
            HudModule.WidgetType highlighted = hudModule.getWidgetAt(mouseX, mouseY, true);
            hudModule.renderWidgets(true, hudModule.isDragging() ? hudModule.getDraggedWidget() : highlighted);
        }

        drawInfoPanel();
        NanoVGOverlay.endFrame();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || HudModule.INSTANCE == null) {
            return super.mouseClicked(mouseX, mouseY, button);
        }

        return HudModule.INSTANCE.beginDrag((int) mouseX, (int) mouseY) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && HudModule.INSTANCE != null
                && HudModule.INSTANCE.dragTo((int) mouseX, (int) mouseY)) {
            return true;
        }

        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (HudModule.INSTANCE != null && HudModule.INSTANCE.endDrag((int) mouseX, (int) mouseY)) {
                return true;
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void close() {
        if (HudModule.INSTANCE != null) {
            HudModule.INSTANCE.cancelDrag();
        }
        if (this.client != null) {
            this.client.setScreen(null);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private void drawInfoPanel() {
        double width = 220.0D;
        double height = 40.0D;
        double x = Math.max(8.0D, this.width - width - 10.0D);
        double y = Math.max(8.0D, this.height - height - 10.0D);

        NanoVGOverlay.fillRoundedRect(x, y, width, height, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS,
                ClientTheme.getHudBackgroundColor());
        NanoVGOverlay.fillHorizontalRoundedGradient(x, y, width, HEADER_HEIGHT, PANEL_RADIUS, PANEL_RADIUS, 0.0D, 0.0D,
                ClientTheme.getClickGuiHeaderLeftColor(), ClientTheme.getClickGuiHeaderRightColor());
        NanoVGOverlay.drawRoundedOutline(x, y, width, height, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS, PANEL_RADIUS,
                ClientTheme.getHudBorderColor());
        NanoVGOverlay.drawText("HUD EDITOR", x + 8.0D, y + 3.0D, 8.5D, true, 1.02D, ClientTheme.getHeaderTextColor());
        NanoVGOverlay.drawText("Drag here or leave HUDEditor on and press T.", x + 8.0D, y + HEADER_HEIGHT + 6.0D,
                8.0D, false, 0.0D, ClientTheme.getHudPrimaryTextColor());
    }
}
