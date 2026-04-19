package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

public final class RainNotifier extends Module {
    private final BooleanSetting toastFeedback = new BooleanSetting(EncryptedString.of("Toast"), true);
    private final BooleanSetting chatFeedback = new BooleanSetting(EncryptedString.of("Chat"), false);
    private final BooleanSetting notifyClear = new BooleanSetting(EncryptedString.of("Notify Clear"), true);

    private boolean wasRaining;
    private boolean wasThundering;
    private boolean primed;

    public RainNotifier() {
        super(EncryptedString.of("Rain Notifier"), EncryptedString.of("Alerts when rain or thunder starts and stops."), -1, Category.DONUT);
        this.addSettings(toastFeedback, chatFeedback, notifyClear);
    }

    @Override
    public void onEnable() {
        primed = false;
        if (mc.world != null) {
            wasRaining = mc.world.isRaining();
            wasThundering = mc.world.isThundering();
            primed = true;
        }
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.world == null) {
            primed = false;
            return;
        }

        if (!primed) {
            wasRaining = mc.world.isRaining();
            wasThundering = mc.world.isThundering();
            primed = true;
            return;
        }

        boolean raining = mc.world.isRaining();
        boolean thundering = mc.world.isThundering();

        if (raining && !wasRaining) {
            notifyWeather("Rain started");
        } else if (!raining && wasRaining && notifyClear.getValue()) {
            notifyWeather("Rain cleared");
        }

        if (thundering && !wasThundering) {
            notifyWeather("Thunder started");
        } else if (!thundering && wasThundering && notifyClear.getValue()) {
            notifyWeather("Thunder cleared");
        }

        wasRaining = raining;
        wasThundering = thundering;
    }

    private void notifyWeather(String message) {
        if (toastFeedback.getValue()) {
            CustomToast.show(Items.WATER_BUCKET, "Rain Notifier", message);
        }
        if (chatFeedback.getValue() && mc.player != null) {
            mc.player.sendMessage(Text.literal("[Rain Notifier] " + message), false);
        }
    }
}
