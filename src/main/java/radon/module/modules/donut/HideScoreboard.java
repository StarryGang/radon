package radon.module.modules.donut;

import radon.event.EventListener;
import radon.event.events.TickEvent;
import radon.module.Category;
import radon.module.Module;
import radon.util.EncryptedString;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;

public final class HideScoreboard extends Module {
    private ScoreboardObjective savedObjective;

    public HideScoreboard() {
        super(EncryptedString.of("HideScoreboard"), EncryptedString.of("Hides the sidebar scoreboard."), -1,
                Category.DONUT);
    }

    @EventListener
    public void onTick(final TickEvent event) {
        if (this.mc.world == null) {
            return;
        }

        final Scoreboard scoreboard = this.mc.world.getScoreboard();
        final ScoreboardObjective current = scoreboard.getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
        if (current == null) {
            return;
        }

        if (this.savedObjective == null) {
            this.savedObjective = current;
        }
        scoreboard.setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, null);
    }

    @Override
    public void onDisable() {
        if (this.mc.world != null && this.savedObjective != null) {
            this.mc.world.getScoreboard().setObjectiveSlot(ScoreboardDisplaySlot.SIDEBAR, this.savedObjective);
        }
        this.savedObjective = null;
        super.onDisable();
    }
}
