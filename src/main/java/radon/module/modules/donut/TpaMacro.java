package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.ModeSetting;
import radon.module.setting.NumberSetting;
import radon.module.setting.StringSetting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

import java.util.Objects;

public final class TpaMacro extends Module {
    private static final long GUI_TIMEOUT_MS = 5000L;

    private final StringSetting targetPlayer = new StringSetting(EncryptedString.of("Target"), "DrDonutt");
    private final ModeSetting<TpaMode> mode = new ModeSetting<>(EncryptedString.of("Mode"), TpaMode.TPA, TpaMode.class);
    private final NumberSetting delayTicks = new NumberSetting(EncryptedString.of("Delay"), 10.0D, 200.0D, 40.0D, 1.0D);

    private int tickCounter;
    private boolean waitingForConfirm;
    private long guiWaitStart;

    public TpaMacro() {
        super(EncryptedString.of("Tpa Macro"),
                EncryptedString.of("Sends targeted /tpa requests and accepts the confirm GUI automatically"),
                -1,
                Category.DONUT);
        this.addSettings(targetPlayer, mode, delayTicks);
    }

    @Override
    public void onEnable() {
        tickCounter = 0;
        waitingForConfirm = false;
        guiWaitStart = 0L;
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.getNetworkHandler() == null) {
            return;
        }

        String targetName = targetPlayer.getValue().trim();
        if (targetName.isEmpty()) {
            return;
        }

        PlayerEntity target = mc.world.getPlayers().stream()
                .filter(player -> player != mc.player && Objects.equals(player.getGameProfile().getName(), targetName))
                .findFirst()
                .orElse(null);

        if (target != null && mc.player.distanceTo(target) < 5.0F) {
            CustomToast.show(Items.ENDER_PEARL, "Tpa Macro", targetName + " is nearby");
            this.toggle();
            return;
        }

        if (waitingForConfirm && mc.currentScreen instanceof HandledScreen<?>) {
            clickConfirmButtonIfPresent();
            return;
        }

        if (waitingForConfirm && guiWaitStart > 0L && System.currentTimeMillis() - guiWaitStart > GUI_TIMEOUT_MS) {
            waitingForConfirm = false;
            guiWaitStart = 0L;
        }

        if (waitingForConfirm) {
            return;
        }

        tickCounter++;
        if (tickCounter < delayTicks.getIntValue()) {
            return;
        }

        String command = (mode.getValue() == TpaMode.TPA ? "tpa " : "tpahere ") + targetName;
        mc.getNetworkHandler().sendChatCommand(command);
        tickCounter = 0;
        waitingForConfirm = true;
        guiWaitStart = System.currentTimeMillis();
        CustomToast.show(Items.ENDER_PEARL, "Tpa Macro", "Sent /" + command);
    }

    private void clickConfirmButtonIfPresent() {
        if (!(mc.currentScreen instanceof HandledScreen<?> screen) || mc.player == null || mc.interactionManager == null) {
            return;
        }

        for (int i = 0; i < screen.getScreenHandler().slots.size(); i++) {
            ItemStack stack = screen.getScreenHandler().getSlot(i).getStack();
            if (stack.isEmpty()) {
                continue;
            }

            String key = stack.getItem().getTranslationKey().toLowerCase();
            String name = stack.getName().getString().toLowerCase();
            if (!key.contains("lime_stained_glass_pane") && !name.contains("confirm")) {
                continue;
            }

            mc.interactionManager.clickSlot(screen.getScreenHandler().syncId, i, 0, SlotActionType.PICKUP, mc.player);
            mc.player.closeHandledScreen();
            waitingForConfirm = false;
            guiWaitStart = 0L;
            CustomToast.show(Items.LIME_STAINED_GLASS_PANE, "Tpa Macro", "Accepted the teleport menu");
            return;
        }
    }

    public enum TpaMode {
        TPA("Tpa"),
        TPAHERE("Tpahere");

        private final String label;

        TpaMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
