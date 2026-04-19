package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

public final class ChestStealer extends Module {
    private final NumberSetting delayTicks = new NumberSetting(EncryptedString.of("Delay"), 0.0D, 20.0D, 2.0D, 1.0D);
    private final BooleanSetting closeWhenDone = new BooleanSetting(EncryptedString.of("Close"), true);

    private int cooldown;

    public ChestStealer() {
        super(EncryptedString.of("Chest Stealer"),
                EncryptedString.of("Quick-moves items from opened containers without blocking the client"),
                -1,
                Category.MISC);
        this.addSettings(delayTicks, closeWhenDone);
    }

    @Override
    public void onEnable() {
        cooldown = 0;
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (!(mc.currentScreen instanceof HandledScreen<?>) || !(mc.player != null && mc.interactionManager != null)) {
            cooldown = 0;
            return;
        }

        if (!(mc.player.currentScreenHandler instanceof GenericContainerScreenHandler handler)) {
            cooldown = 0;
            return;
        }

        if (cooldown > 0) {
            cooldown--;
            return;
        }

        int containerSlots = handler.getRows() * 9;
        for (int slot = 0; slot < containerSlots; slot++) {
            ItemStack stack = handler.getSlot(slot).getStack();
            if (stack.isEmpty()) {
                continue;
            }

            mc.interactionManager.clickSlot(handler.syncId, slot, 0, SlotActionType.QUICK_MOVE, mc.player);
            cooldown = delayTicks.getIntValue();
            return;
        }

        if (closeWhenDone.getValue()) {
            mc.player.closeHandledScreen();
        }
    }
}
