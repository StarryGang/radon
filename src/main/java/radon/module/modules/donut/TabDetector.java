package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.StringSetting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

public final class TabDetector extends Module {
    private final BooleanSetting trackEveryone = new BooleanSetting(EncryptedString.of("Track Everyone"), false);
    private final BooleanSetting notifyLeaves = new BooleanSetting(EncryptedString.of("Notify Leaves"), true);
    private final BooleanSetting toastFeedback = new BooleanSetting(EncryptedString.of("Toast"), true);
    private final BooleanSetting chatFeedback = new BooleanSetting(EncryptedString.of("Chat"), true);
    private final StringSetting targets = new StringSetting(EncryptedString.of("Targets"), "");

    private final Set<String> previousMatches = new HashSet<>();
    private long lastCheckAt;

    public TabDetector() {
        super(EncryptedString.of("Tab Detector"), EncryptedString.of("Alerts when tracked players show up in the tab list."), -1, Category.DONUT);
        this.addSettings(trackEveryone, notifyLeaves, toastFeedback, chatFeedback, targets);
    }

    @Override
    public void onEnable() {
        previousMatches.clear();
        lastCheckAt = 0L;
        primeCurrentPlayers();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (mc.getNetworkHandler() == null || mc.player == null) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now - lastCheckAt < 750L) {
            return;
        }
        lastCheckAt = now;

        Set<String> currentMatches = getCurrentMatches();
        Set<String> joined = new HashSet<>(currentMatches);
        joined.removeAll(previousMatches);
        Set<String> left = new HashSet<>(previousMatches);
        left.removeAll(currentMatches);

        if (!joined.isEmpty()) {
            notifyPlayers("joined", joined, Items.PLAYER_HEAD);
        }
        if (notifyLeaves.getValue() && !left.isEmpty()) {
            notifyPlayers("left", left, Items.BARRIER);
        }

        previousMatches.clear();
        previousMatches.addAll(currentMatches);
    }

    private void primeCurrentPlayers() {
        previousMatches.clear();
        previousMatches.addAll(getCurrentMatches());
    }

    private Set<String> getCurrentMatches() {
        Set<String> targetSet = parseTargets();
        Set<String> matches = new HashSet<>();

        for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList()) {
            String name = entry.getProfile().getName();
            if (name == null || name.equalsIgnoreCase(mc.player.getName().getString())) {
                continue;
            }
            if (trackEveryone.getValue() || targetSet.contains(name.toLowerCase(Locale.ROOT))) {
                matches.add(name);
            }
        }

        return matches;
    }

    private Set<String> parseTargets() {
        String raw = targets.getValue();
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }

        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

    private void notifyPlayers(String action, Set<String> players, net.minecraft.item.Item icon) {
        String body = String.join(", ", players);
        String message = players.size() == 1 ? body + " " + action : players.size() + " players " + action + ": " + body;

        if (toastFeedback.getValue()) {
            CustomToast.show(icon, "Tab Detector", message);
        }
        if (chatFeedback.getValue() && mc.player != null) {
            mc.player.sendMessage(Text.literal("[Tab Detector] " + message), false);
        }
    }
}
