package radon.module.modules.combat;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;
import radon.util.FakeInvScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;

import java.util.Random;

public final class AutoInventoryTotem extends Module {

    private static final int STATE_IDLE = 0;
    private static final int STATE_WAIT_OPEN = 1;
    private static final int STATE_INV_OPEN = 2;
    private static final int STATE_SWAPPED = 3;
    private final NumberSetting delay = new NumberSetting(EncryptedString.of("Delay"), 0.0, 20.0, 2.0, 1.0)
            .getValue(EncryptedString.of("Ticks to wait between each action"));
    private final BooleanSetting hotbar = new BooleanSetting(EncryptedString.of("Hotbar"), false)
            .setDescription(EncryptedString.of("Also puts a totem in your selected hotbar slot"));
    private final NumberSetting totemSlot = new NumberSetting(EncryptedString.of("Totem Slot"), 1.0, 9.0, 1.0, 1.0)
            .getValue(EncryptedString.of("Preferred hotbar slot for the totem"));
    private final BooleanSetting forceTotem = new BooleanSetting(EncryptedString.of("Force Totem"), false)
            .setDescription(EncryptedString.of("Replace items in the totem slot even if occupied"));
    private final BooleanSetting autoOpen = new BooleanSetting(EncryptedString.of("Auto Open"), false)
            .setDescription(
                    EncryptedString.of("Automatically opens inventory after totem pop, equips totem, then closes"));
    private final NumberSetting closeDelay = new NumberSetting(EncryptedString.of("Close Delay"), 1.0, 20.0, 3.0, 1.0)
            .getValue(EncryptedString.of("Ticks to wait before closing inventory after totem swap"));
    private final Random random = new Random();
    private int state = STATE_IDLE;
    private int tickCounter = 0;
    private boolean wasTotemInOffhand = true;

    public AutoInventoryTotem() {
        super(EncryptedString.of("Auto Inv Totem"),
                EncryptedString.of("Automatically equips a totem in your offhand via inventory"),
                -1, Category.COMBAT);
        this.addSettings(this.delay, this.hotbar, this.totemSlot, this.forceTotem, this.autoOpen, this.closeDelay);
    }

    private static int convertToHandlerSlot(final int invSlot) {
        if (invSlot < 9) {
            return 36 + invSlot;
        }
        return invSlot;
    }

    @Override
    public void onEnable() {
        this.state = STATE_IDLE;
        this.tickCounter = 0;
        this.wasTotemInOffhand = true;
        super.onEnable();
    }

    @Override
    public void onDisable() {
        this.state = STATE_IDLE;
        this.tickCounter = 0;
        super.onDisable();
    }

    @EventListener
    public void onTick(final TickEvent event) {
        if (this.mc.player == null || this.mc.interactionManager == null) {
            return;
        }

        final PlayerInventory inv = this.mc.player.getInventory();
        final boolean totemInOffhand = inv.offHand.get(0).getItem() == Items.TOTEM_OF_UNDYING;

        if (this.autoOpen.getValue()) {
            this.handleAutoOpen(inv, totemInOffhand);
            this.wasTotemInOffhand = totemInOffhand;
            return;
        }

        this.wasTotemInOffhand = totemInOffhand;

        if (!(this.mc.currentScreen instanceof InventoryScreen)) {
            this.tickCounter = 0;
            return;
        }

        if (this.tickCounter < this.delay.getIntValue() + randomJitter()) {
            this.tickCounter++;
            return;
        }

        if (!totemInOffhand) {
            if (this.swapTotemToOffhand(inv)) {
                this.tickCounter = 0;
                return;
            }
        }

        if (this.hotbar.getValue()) {
            this.tryHotbarTotem(inv);
        }

        this.tickCounter = 0;
    }

    private void handleAutoOpen(final PlayerInventory inv, final boolean totemInOffhand) {
        switch (this.state) {
            case STATE_IDLE:

                if (this.wasTotemInOffhand && !totemInOffhand) {

                    if (this.findTotemSlot(inv) != -1) {
                        this.state = STATE_WAIT_OPEN;

                        this.tickCounter = this.delay.getIntValue() <= 0 ? 1 + random.nextInt(2) : 1 + random.nextInt(3);
                    }
                }

                if (!totemInOffhand && this.state == STATE_IDLE
                        && !(this.mc.currentScreen instanceof InventoryScreen)) {
                    if (this.findTotemSlot(inv) != -1) {
                        this.state = STATE_WAIT_OPEN;
                        this.tickCounter = this.delay.getIntValue() <= 0 ? 1 + random.nextInt(2) : 1 + random.nextInt(3);
                    }
                }
                break;

            case STATE_WAIT_OPEN:
                if (this.tickCounter > 0) {
                    this.tickCounter--;
                    return;
                }

                if (!(this.mc.currentScreen instanceof InventoryScreen)) {

                    if (this.delay.getIntValue() <= 3) {
                        this.mc.setScreen(new FakeInvScreen(this.mc.player));
                    } else {
                        this.mc.setScreen(new InventoryScreen(this.mc.player));
                    }
                }
                this.state = STATE_INV_OPEN;

                this.tickCounter = this.delay.getIntValue() + randomJitter();
                break;

            case STATE_INV_OPEN:

                if (!(this.mc.currentScreen instanceof InventoryScreen)) {

                    this.state = STATE_IDLE;
                    return;
                }

                if (this.tickCounter > 0) {
                    this.tickCounter--;
                    return;
                }

                boolean didSwapOffhand = false;
                if (!totemInOffhand) {
                    didSwapOffhand = this.swapTotemToOffhand(inv);
                }

                boolean didSwapHotbar = false;
                if (this.hotbar.getValue()) {
                    didSwapHotbar = this.tryHotbarTotem(inv);
                }

                if (didSwapOffhand || didSwapHotbar || totemInOffhand) {
                    this.state = STATE_SWAPPED;

                    this.tickCounter = this.closeDelay.getIntValue() + randomJitter();
                } else {

                    this.state = STATE_SWAPPED;
                    this.tickCounter = 1;
                }
                break;

            case STATE_SWAPPED:
                if (this.tickCounter > 0) {
                    this.tickCounter--;
                    return;
                }

                if (this.mc.currentScreen instanceof FakeInvScreen) {
                    this.mc.player.closeHandledScreen();
                    this.mc.setScreen(null);
                }

                this.state = STATE_IDLE;
                break;
        }
    }

    private boolean swapTotemToOffhand(final PlayerInventory inv) {
        final int invSlot = this.findTotemSlot(inv);
        if (invSlot == -1) {
            return false;
        }

        final int handlerSlot = convertToHandlerSlot(invSlot);

        this.mc.interactionManager.clickSlot(
                this.mc.player.currentScreenHandler.syncId,
                handlerSlot,
                40,
                SlotActionType.SWAP,
                this.mc.player);

        return true;
    }

    private boolean tryHotbarTotem(final PlayerInventory inv) {
        final int preferredSlot = this.totemSlot.getIntValue() - 1;

        if (inv.getStack(preferredSlot).getItem() == Items.TOTEM_OF_UNDYING) {
            return false;
        }

        if (!inv.getStack(preferredSlot).isEmpty() && !this.forceTotem.getValue()) {
            return false;
        }

        final int totemSlotIdx = this.findTotemSlotMainOnly(inv);
        if (totemSlotIdx == -1) {
            return false;
        }

        final int handlerSlot = convertToHandlerSlot(totemSlotIdx);

        this.mc.interactionManager.clickSlot(
                this.mc.player.currentScreenHandler.syncId,
                handlerSlot,
                preferredSlot,
                SlotActionType.SWAP,
                this.mc.player);

        return true;
    }

    private int findTotemSlot(final PlayerInventory inv) {

        for (int i = 9; i < 36; i++) {
            if (inv.main.get(i).getItem() == Items.TOTEM_OF_UNDYING) {
                return i;
            }
        }

        for (int i = 0; i < 9; i++) {
            if (inv.main.get(i).getItem() == Items.TOTEM_OF_UNDYING) {
                return i;
            }
        }
        return -1;
    }

    private int findTotemSlotMainOnly(final PlayerInventory inv) {
        for (int i = 9; i < 36; i++) {
            if (inv.main.get(i).getItem() == Items.TOTEM_OF_UNDYING) {
                return i;
            }
        }
        return -1;
    }

    private int randomJitter() {

        if (this.delay.getIntValue() <= 0) {
            return 0;
        }
        return random.nextInt(2);
    }
}
