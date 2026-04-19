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

public final class TpaAllMacro extends Module {
    private final NumberSetting delaySeconds = new NumberSetting(EncryptedString.of("Delay"), 1.0D, 60.0D, 12.0D, 1.0D);
    private final BooleanSetting toastFeedback = new BooleanSetting(EncryptedString.of("Toast"), false);
    private final BooleanSetting chatFeedback = new BooleanSetting(EncryptedString.of("Chat"), false);

    private int cooldownTicks;

    public TpaAllMacro() {
        super(EncryptedString.of("Tpa All Macro"), EncryptedString.of("Repeats /tpaall on a timer for Donut utility runs."), -1, Category.DONUT);
        this.addSettings(delaySeconds, toastFeedback, chatFeedback);
    }

    @Override
    public void onEnable() {
        cooldownTicks = 0;
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.getNetworkHandler() == null) {
            return;
        }

        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        mc.getNetworkHandler().sendChatCommand("tpaall");
        if (toastFeedback.getValue()) {
            CustomToast.show(Items.ENDER_PEARL, "Tpa All Macro", "Sent /tpaall");
        }
        if (chatFeedback.getValue() && mc.player != null) {
            mc.player.sendMessage(Text.literal("[Tpa All Macro] Sent /tpaall"), false);
        }

        cooldownTicks = delaySeconds.getIntValue() * 20;
    }
}
