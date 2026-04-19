package radon.module.modules.donut;

import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;

import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.text.Text;

public final class HomeSetter extends Module {

    private final BooleanSetting chatFeedback = new BooleanSetting(EncryptedString.of("Chat Feedback"), true);

    private final NumberSetting homeSlot = new NumberSetting(EncryptedString.of("Home Slot"), 1, 5, 1, 1);

    private final NumberSetting delayMs = new NumberSetting(EncryptedString.of("Delay ms"), 100, 5000, 750, 50);

    private volatile boolean running = false;

    public HomeSetter() {
        super(
                EncryptedString.of("HomeSetter"),
                EncryptedString.of("Runs /delhome and /sethome for a selected slot"),
                -1,
                Category.DONUT);

        this.addSettings(chatFeedback, homeSlot, delayMs);
    }

    @Override
    public void onEnable() {
        super.onEnable();

        if (running)
            return;

        if (mc == null || mc.player == null || mc.world == null) {
            this.toggle();
            return;
        }

        running = true;

        final int slot = homeSlot.getIntValue();
        final int wait = Math.max(0, delayMs.getIntValue());

        mc.execute(() -> {
            sendServerCommand("/delhome " + slot);

            new Thread(() -> {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException ignored) {
                }

                mc.execute(() -> {
                    sendServerCommand("/sethome " + slot);

                    if (chatFeedback.getValue()) {
                        try {
                            mc.inGameHud.getChatHud().addMessage(
                                    Text.literal("Home " + slot + " deleted and set successfully!"));
                        } catch (Exception ignored) {
                        }
                    }

                    running = false;
                    this.toggle();
                });
            }, "HomeSetter-DelayThread").start();
        });
    }

    @Override
    public void onDisable() {
        super.onDisable();
        running = false;
    }

    private void sendServerCommand(String command) {
        if (mc == null)
            return;

        ClientPlayNetworkHandler nh = null;
        try {
            if (mc.player != null)
                nh = mc.player.networkHandler;
        } catch (Throwable ignored) {
        }

        if (nh == null) {
            try {
                nh = mc.getNetworkHandler();
            } catch (Throwable ignored) {
            }
        }

        if (nh == null)
            return;

        String cmdNoSlash = command.startsWith("/") ? command.substring(1) : command;

        try {
            nh.sendChatCommand(cmdNoSlash);
            return;
        } catch (Throwable ignored) {
        }

        try {
            nh.sendChatMessage(command);
        } catch (Throwable ignored) {
        }
    }
}
