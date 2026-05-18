package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import net.minecraft.item.Items;

public final class RainNotifier extends Module {
    private final BooleanSetting popupAlerts = new BooleanSetting(EncryptedString.of("Popup Alert"), true);
    private final BooleanSetting notifyClear = new BooleanSetting(EncryptedString.of("Notify Clear"), true);

    private boolean wasRaining;
    private boolean wasThundering;
    private boolean primed;

    public RainNotifier() {
        super(EncryptedString.of("Rain Notifier"),
                EncryptedString.of("Shows Radon weather alerts when rain or thunder starts and ends."),
                -1,
                Category.DONUT);
        this.addSettings(popupAlerts, notifyClear);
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
            notifyWeather("Storm moving in", "Rain started over the island.");
        } else if (!raining && wasRaining && notifyClear.getValue()) {
            notifyWeather("Skies cleared", "Rain has stopped.");
        }

        if (thundering && !wasThundering) {
            notifyWeather("Thunder overhead", "Lightning weather just started.");
        } else if (!thundering && wasThundering && notifyClear.getValue()) {
            notifyWeather("Thunder faded", "Storm thunder has cleared.");
        }

        wasRaining = raining;
        wasThundering = thundering;
    }

    private void notifyWeather(String title, String message) {
        if (popupAlerts.getValue()) {
            CustomToast.show(Items.WATER_BUCKET, title, message);
        }
    }
}
