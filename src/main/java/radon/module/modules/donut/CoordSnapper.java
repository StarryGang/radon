package radon.module.modules.donut;

import radon.module.Category;
import radon.module.Module;
import radon.module.setting.BooleanSetting;
import radon.module.setting.ModeSetting;
import radon.util.CustomToast;
import radon.util.EncryptedString;
import net.minecraft.item.Items;
import net.minecraft.text.Text;

public final class CoordSnapper extends Module {
    private final ModeSetting<Format> format = new ModeSetting<>(EncryptedString.of("Format"), Format.PLAIN, Format.class);
    private final BooleanSetting toastFeedback = new BooleanSetting(EncryptedString.of("Toast"), true);
    private final BooleanSetting chatFeedback = new BooleanSetting(EncryptedString.of("Chat"), true);

    public CoordSnapper() {
        super(EncryptedString.of("Coord Snapper"), EncryptedString.of("Copies your current coordinates in a Donut-friendly format."), -1, Category.DONUT);
        this.addSettings(format, toastFeedback, chatFeedback);
    }

    @Override
    public void onEnable() {
        if (mc.player == null || mc.keyboard == null) {
            setEnabled(false);
            return;
        }

        String payload = buildPayload();
        mc.keyboard.setClipboard(payload);

        if (toastFeedback.getValue()) {
            CustomToast.show(Items.FILLED_MAP, "Coord Snapper", payload);
        }
        if (chatFeedback.getValue()) {
            mc.player.sendMessage(Text.literal("[Coord Snapper] Copied " + payload), false);
        }

        setEnabled(false);
    }

    private String buildPayload() {
        int x = (int) Math.floor(mc.player.getX());
        int y = (int) Math.floor(mc.player.getY());
        int z = (int) Math.floor(mc.player.getZ());

        if (format.getValue().equals(Format.CHUNK)) {
            return "Chunk " + (x >> 4) + ", " + (z >> 4);
        }
        if (format.getValue().equals(Format.COMMAND)) {
            return "/msg " + mc.player.getName().getString() + " " + x + " " + y + " " + z;
        }
        return x + " " + y + " " + z;
    }

    enum Format {
        PLAIN("Plain"),
        COMMAND("Command"),
        CHUNK("Chunk");

        Format(String label) {
        }
    }
}
