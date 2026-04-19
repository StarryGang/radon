package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

public final class HomeReset extends Module {
    private final BooleanSetting chatFeedback = new BooleanSetting(EncryptedString.of("Chat"), true);
    private final NumberSetting homeSlot = new NumberSetting(EncryptedString.of("Slot"), 1.0D, 5.0D, 1.0D, 1.0D);

    private int pendingTicks = -1;

    public HomeReset() {
        super(EncryptedString.of("Home Reset"), EncryptedString.of("Runs /delhome and /sethome for the chosen slot."), -1, Category.DONUT);
        this.addSettings(chatFeedback, homeSlot);
    }

    @Override
    public void onEnable() {
        if (mc.getNetworkHandler() == null) {
            setEnabled(false);
            return;
        }

        int slot = homeSlot.getIntValue();
        mc.getNetworkHandler().sendChatCommand("delhome " + slot);
        pendingTicks = 20;

        if (chatFeedback.getValue() && mc.player != null) {
            mc.player.sendMessage(Text.literal("[Home Reset] Deleted home " + slot + ", resetting..."), false);
        }
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (pendingTicks < 0 || mc.getNetworkHandler() == null) {
            return;
        }

        if (pendingTicks-- > 0) {
            return;
        }

        int slot = homeSlot.getIntValue();
        mc.getNetworkHandler().sendChatCommand("sethome " + slot);
        CustomToast.show(Items.COMPASS, "Home Reset", "Reset home " + slot);
        if (chatFeedback.getValue() && mc.player != null) {
            mc.player.sendMessage(Text.literal("[Home Reset] Reset home " + slot), false);
        }

        pendingTicks = -1;
        setEnabled(false);
    }

    @Override
    public void onDisable() {
        pendingTicks = -1;
    }
}
