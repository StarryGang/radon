package radon.module.modules.donut;
import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.Items;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

public final class BoneDropper extends Module {

    private final NumberSetting dropDelay = new NumberSetting(
            EncryptedString.of("Drop Delay (s)"), 0.0D, 60.0D, 1.0D, 0.1D)
            .getValue(EncryptedString.of("Seconds to wait after dropping the page"));

    private final NumberSetting pageSwitchDelay = new NumberSetting(
            EncryptedString.of("Switch Delay (s)"), 0.0D, 60.0D, 2.0D, 0.1D)
            .getValue(EncryptedString.of("Seconds to wait after clicking next page"));

    private int delayCounter = 20;

    public BoneDropper() {
        super(EncryptedString.of("Bone Dropper"),
                EncryptedString.of("Drops bones page by page using the Dispenser."),
                -1,
                Category.DONUT);
        this.addSettings(this.dropDelay, this.pageSwitchDelay);
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.delayCounter = 20;
    }

    @Override
    public void onDisable() {
        super.onDisable();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null)
            return;

        if (this.delayCounter > 0) {
            --this.delayCounter;
            return;
        }

        if (!(mc.player.currentScreenHandler instanceof GenericContainerScreenHandler handler)) {

            KeyBinding.onKeyPressed(InputUtil.Type.MOUSE.createFromCode(1));
            this.delayCounter = 20;
            return;
        }

        if (handler.getRows() < 6)
            return;

        boolean guiLoaded = false;
        for (int i = 45; i < 54; i++) {
            if (!handler.getSlot(i).getStack().isEmpty()) {
                guiLoaded = true;
                break;
            }
        }

        if (!guiLoaded) {
            return;
        }

        for (int i = 0; i < 45; i++) {
            if (handler.getSlot(i).getStack().isOf(Items.ARROW)) {
                mc.player.closeHandledScreen();
                this.delayCounter = 20;
                this.toggle();
                return;
            }
        }

        int dispenserSlot = -1;
        int nextArrowSlot = -1;

        for (int i = 45; i < 54; i++) {
            if (handler.getSlot(i).getStack().isOf(Items.DISPENSER)
                    || handler.getSlot(i).getStack().isOf(Items.DROPPER)) {
                dispenserSlot = i;
            } else if (handler.getSlot(i).getStack().isOf(Items.ARROW)) {
                nextArrowSlot = i;
            }
        }

        boolean hasBones = false;
        for (int i = 0; i < 45; i++) {
            if (handler.getSlot(i).getStack().isOf(Items.BONE)) {
                hasBones = true;
                break;
            }
        }

        if (hasBones) {

            if (dispenserSlot != -1) {
                mc.interactionManager.clickSlot(handler.syncId, dispenserSlot, 0, SlotActionType.PICKUP, mc.player);
                this.delayCounter = (int) (this.dropDelay.getFloatValue() * 20.0f);
            } else {

                for (int i = 0; i < 45; i++) {
                    if (handler.getSlot(i).getStack().isOf(Items.BONE)) {
                        mc.interactionManager.clickSlot(handler.syncId, i, 1, SlotActionType.THROW, mc.player);
                        this.delayCounter = (int) (this.dropDelay.getFloatValue() * 20.0f);
                        break;
                    }
                }
            }
        } else {

            if (nextArrowSlot != -1) {
                mc.interactionManager.clickSlot(handler.syncId, nextArrowSlot, 0, SlotActionType.PICKUP, mc.player);

                this.delayCounter = (int) (this.pageSwitchDelay.getFloatValue() * 20.0f) + 5;
            } else {

                mc.player.closeHandledScreen();
                this.toggle();
            }
        }
    }
}
