package radon.util;

import net.minecraft.item.Item;

public final class CustomToast {
    private CustomToast() {
    }

    public static void show(Item icon, String title, String subtitle) {
        NotificationOverlay.push(icon, title, subtitle);
    }
}
