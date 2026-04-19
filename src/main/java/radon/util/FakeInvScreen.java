package radon.util;

import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.player.PlayerEntity;
import org.lwjgl.glfw.GLFW;

public class FakeInvScreen extends InventoryScreen {

    public FakeInvScreen(PlayerEntity playerEntity) {
        super(playerEntity);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {

        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {

        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {

        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {

        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {

            return true;
        }

        return true;
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {

        return true;
    }
}
