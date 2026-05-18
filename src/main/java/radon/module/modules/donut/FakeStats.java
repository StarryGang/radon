package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.module.setting.Setting;
import radon.module.setting.StringSetting;
import radon.util.EncryptedString;
import net.minecraft.scoreboard.ScoreAccess;
import net.minecraft.scoreboard.ScoreHolder;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardCriterion;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.scoreboard.number.BlankNumberFormat;
import net.minecraft.scoreboard.number.NumberFormat;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TextColor;

import java.util.ArrayList;
import java.util.List;

public final class FakeStats extends Module {
    private static final String OBJECTIVE_NAME = "radon_fake_stats";
    private static final int TITLE_LEFT = 0x007CF9;
    private static final int TITLE_RIGHT = 0x00C6F9;
    private static final int LABEL_COLOR = 0xFFFFFF;
    private static final int MUTED_COLOR = 0xA8A8A8;

    private final StringSetting serverName = new StringSetting(EncryptedString.of("Server Name"), "DonutSMP");
    private final StringSetting money = new StringSetting(EncryptedString.of("Money"), "142M");
    private final StringSetting shards = new StringSetting(EncryptedString.of("Shards"), "0");
    private final StringSetting kills = new StringSetting(EncryptedString.of("Kills"), "0");
    private final StringSetting deaths = new StringSetting(EncryptedString.of("Deaths"), "0");
    private final StringSetting keyall = new StringSetting(EncryptedString.of("Key All"), "0");
    private final StringSetting playtime = new StringSetting(EncryptedString.of("Playtime"), "0h 0m");
    private final StringSetting region = new StringSetting(EncryptedString.of("Region"), "NA East");

    private ScoreboardObjective customObjective;
    private ScoreboardObjective originalObjective;
    private Scoreboard attachedScoreboard;

    public FakeStats() {
        super(EncryptedString.of("Fake Scoreboard"),
                EncryptedString.of("Shows a DonutSMP-style fake sidebar with editable values"),
                -1,
                Category.DONUT);
        this.addSettings(new Setting[]{serverName, money, shards, kills, deaths, keyall, playtime, region});
    }

    @Override
    public void onEnable() {
        super.onEnable();
        this.attachedScoreboard = null;
        this.customObjective = null;
        this.originalObjective = null;
    }

    @Override
    public void onDisable() {
        restoreOriginalScoreboard();
        super.onDisable();
    }

    @EventListener
    public void onTick(TickEvent event) {
        if (this.mc.player == null || this.mc.world == null) {
            return;
        }

        Scoreboard scoreboard = this.mc.world.getScoreboard();
        if (this.attachedScoreboard != null && this.attachedScoreboard != scoreboard) {
            restoreScoreboard(this.attachedScoreboard);
        }

        this.attachedScoreboard = scoreboard;
        if (this.originalObjective == null) {
            ScoreboardObjective sidebar = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
            if (sidebar != null && !OBJECTIVE_NAME.equals(sidebar.getName())) {
                this.originalObjective = sidebar;
            }
        }

        updateCustomScoreboard(scoreboard);
    }

    private void updateCustomScoreboard(Scoreboard scoreboard) {
        ScoreboardObjective existing = scoreboard.getNullableObjective(OBJECTIVE_NAME);
        if (existing != null) {
            scoreboard.removeObjective(existing);
        }

        this.customObjective = scoreboard.addObjective(
                OBJECTIVE_NAME,
                ScoreboardCriterion.DUMMY,
                buildTitle(),
                ScoreboardCriterion.RenderType.INTEGER,
                false,
                (NumberFormat) null);

        scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, this.customObjective);
        List<Text> lines = getScoreboardLines();
        for (int i = 0; i < lines.size(); i++) {
            ScoreHolder holder = ScoreHolder.fromName("\u00A7" + i + "\u00A7r");
            ScoreAccess score = scoreboard.getOrCreateScore(holder, this.customObjective);
            score.setScore(lines.size() - i);
            score.setDisplayText(lines.get(i));
            score.setNumberFormat(BlankNumberFormat.INSTANCE);
        }
    }

    private List<Text> getScoreboardLines() {
        ArrayList<Text> lines = new ArrayList<>();
        lines.add(Text.literal(" "));
        lines.add(buildLine("$ ", 0x00FC00, "Money ", money.getValue(), 0x00FC00));
        lines.add(buildLine("\u2605 ", 0xA303F9, "Shards ", shards.getValue(), 0xA303F9));
        lines.add(buildLine("\uD83D\uDDE1 ", 0xFC0000, "Kills ", kills.getValue(), 0xFC0000));
        lines.add(buildLine("\u2620 ", 0xF97603, "Deaths ", deaths.getValue(), 0xF97603));
        lines.add(buildLine("\u231B ", 0x00A4FC, "Keyall ", keyall.getValue(), 0x00A4FC));
        lines.add(buildLine("\u231A ", 0xFCE300, "Playtime ", playtime.getValue(), 0xFCE300));
        lines.add(Text.literal("  "));
        lines.add(Text.literal("")
                .append(Text.literal(region.getValue() + " (").setStyle(Style.EMPTY.withColor(TextColor.fromRgb(MUTED_COLOR))))
                .append(Text.literal(getPingLabel()).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(0x00A4FC))))
                .append(Text.literal(")").setStyle(Style.EMPTY.withColor(TextColor.fromRgb(MUTED_COLOR)))));
        return lines;
    }

    private Text buildTitle() {
        String label = serverName.getValue().isBlank() ? "DonutSMP" : serverName.getValue().replace(" ", "");
        int split = Math.max(1, Math.min(label.length() - 1, 5));
        String left = label.substring(0, split);
        String right = label.substring(split);
        return Text.literal(" ")
                .append(Text.literal(left).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(TITLE_LEFT)).withBold(true)))
                .append(Text.literal(right).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(TITLE_RIGHT)).withBold(true)))
                .append(Text.literal(" "));
    }

    private Text buildLine(String prefix, int prefixColor, String label, String value, int valueColor) {
        return Text.literal("")
                .append(Text.literal(prefix).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(prefixColor)).withBold(true)))
                .append(Text.literal(label).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(LABEL_COLOR))))
                .append(Text.literal(value).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(valueColor))));
    }

    private void restoreOriginalScoreboard() {
        if (this.attachedScoreboard != null) {
            restoreScoreboard(this.attachedScoreboard);
        } else if (this.mc.world != null) {
            restoreScoreboard(this.mc.world.getScoreboard());
        }

        this.attachedScoreboard = null;
        this.customObjective = null;
        this.originalObjective = null;
    }

    private void restoreScoreboard(Scoreboard scoreboard) {
        ScoreboardObjective existing = scoreboard.getNullableObjective(OBJECTIVE_NAME);
        if (existing != null) {
            scoreboard.removeObjective(existing);
        }

        ScoreboardObjective sidebar = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (sidebar != null && OBJECTIVE_NAME.equals(sidebar.getName())) {
            scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, null);
        }

        if (this.originalObjective != null && scoreboard.getNullableObjective(this.originalObjective.getName()) != null) {
            scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, this.originalObjective);
        }
    }

    private String getPingLabel() {
        if (this.mc.player == null || this.mc.getNetworkHandler() == null) {
            return "0ms";
        }

        var entry = this.mc.getNetworkHandler().getPlayerListEntry(this.mc.player.getUuid());
        return entry == null ? "0ms" : entry.getLatency() + "ms";
    }
}
