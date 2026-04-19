package radon.module.modules.misc;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.NumberSetting;
import radon.module.setting.Setting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

import java.util.HashSet;
import java.util.Set;

public final class PlayerDetector extends Module {
    private final BooleanSetting toastFeedback = new BooleanSetting(EncryptedString.of("Toast"), true);
    private final BooleanSetting chatFeedback = new BooleanSetting(EncryptedString.of("Chat"), true);
    private final BooleanSetting ignoreCreative = new BooleanSetting(EncryptedString.of("Ignore Creative"), false);
    private final NumberSetting range = new NumberSetting(EncryptedString.of("Range"), 16.0D, 512.0D, 160.0D, 1.0D);

    private final Set<String> trackedPlayers = new HashSet<>();

    public PlayerDetector() {
        super(EncryptedString.of("Player Detector"), EncryptedString.of("Alerts you when another player enters your range."), -1, Category.DONUT);
        this.addSettings(new Setting[]{toastFeedback, chatFeedback, ignoreCreative, range});
    }

    @Override
    public void onEnable() {
        trackedPlayers.clear();
    }

    @Override
    public void onDisable() {
        trackedPlayers.clear();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.player == null || mc.world == null) {
            return;
        }

        Set<String> currentlyVisible = new HashSet<>();
        double maxDistanceSq = range.getValue() * range.getValue();

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player) {
                continue;
            }
            if (ignoreCreative.getValue() && player.getAbilities().creativeMode) {
                continue;
            }
            if (mc.player.squaredDistanceTo(player) > maxDistanceSq) {
                continue;
            }

            String name = player.getName().getString();
            currentlyVisible.add(name);
            if (trackedPlayers.add(name)) {
                notifyPlayerDetected(player, name);
            }
        }

        trackedPlayers.retainAll(currentlyVisible);
    }

    private void notifyPlayerDetected(PlayerEntity player, String name) {
        String subtitle = name + " @ " + Math.round(player.getX()) + ", " + Math.round(player.getZ());
        if (toastFeedback.getValue()) {
            CustomToast.show(Items.PLAYER_HEAD, "Player Detector", subtitle);
        }

        if (chatFeedback.getValue() && mc.player != null) {
            mc.player.sendMessage(Text.literal("[Player Detector] " + subtitle), false);
        }
    }
}
