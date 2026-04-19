package radon.module.modules.client;

import radon.event.EventListener;
import radon.event.events.MouseButtonEvent;
import radon.event.events.MouseMoveEvent;
import radon.gui.HudEditorScreen;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.glfw.GLFW;

public final class HudEditorModule extends Module {
    public static HudEditorModule INSTANCE;

    public HudEditorModule() {
        super(EncryptedString.of("HUDEditor"),
                EncryptedString.of("Lets you drag the NanoVG HUD in the editor screen or while chat is open"),
                -1,
                Category.CLIENT);
        INSTANCE = this;
    }

    @Override
    public void onEnable() {
        if (this.mc != null) {
            this.mc.setScreen(new HudEditorScreen());
        }
    }

    @Override
    public void onDisable() {
        if (HudModule.INSTANCE != null) {
            HudModule.INSTANCE.cancelDrag();
        }

        if (this.mc != null && this.mc.currentScreen instanceof HudEditorScreen) {
            this.mc.setScreen(null);
        }
    }

    public static boolean isOverlayEditing(Screen screen) {
        return screen instanceof HudEditorScreen
                || (INSTANCE != null && INSTANCE.isEnabled() && screen instanceof ChatScreen);
    }

    @EventListener
    public void onMouseButton(MouseButtonEvent event) {
        if (HudModule.INSTANCE == null || !canDragHud(this.mc.currentScreen) || event.button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return;
        }

        int mouseX = getScaledMouseX();
        int mouseY = getScaledMouseY();
        if (event.actions == GLFW.GLFW_PRESS && HudModule.INSTANCE.beginDrag(mouseX, mouseY)) {
            event.cancel();
            return;
        }

        if (event.actions == GLFW.GLFW_RELEASE && HudModule.INSTANCE.endDrag(mouseX, mouseY)) {
            event.cancel();
        }
    }

    @EventListener
    public void onMouseMove(MouseMoveEvent event) {
        if (HudModule.INSTANCE == null || !HudModule.INSTANCE.isDragging() || !canDragHud(this.mc.currentScreen)) {
            return;
        }

        if (HudModule.INSTANCE.dragTo(getScaledMouseX(), getScaledMouseY())) {
            event.cancel();
        }
    }

    private boolean canDragHud(Screen screen) {
        return screen instanceof HudEditorScreen || screen instanceof ChatScreen;
    }

    private int getScaledMouseX() {
        return (int) Math.round(this.mc.mouse.getX() / this.mc.getWindow().getScaleFactor());
    }

    private int getScaledMouseY() {
        return (int) Math.round(this.mc.mouse.getY() / this.mc.getWindow().getScaleFactor());
    }
}
