package radon.util;

import radon.event.EventListener;
import radon.event.events.Render2DEvent;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.Item;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public final class NotificationOverlay {
    private static final long ENTER_DURATION = 180L;
    private static final long HOLD_DURATION = 2500L;
    private static final long EXIT_DURATION = 170L;
    private static final double WIDTH = 220.0D;
    private static final double HEIGHT = 48.0D;
    private static final double GAP = 7.0D;
    private static final double RADIUS = 9.0D;
    private static final double HEADER_HEIGHT = 14.0D;
    private static final List<NotificationEntry> QUEUE = new CopyOnWriteArrayList<>();

    public static void push(Item icon, String title, String subtitle) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return;
        }

        client.execute(() -> QUEUE.add(new NotificationEntry(
                icon,
                title == null || title.isBlank() ? "Radon" : title,
                subtitle == null ? "" : subtitle,
                System.currentTimeMillis()
        )));
    }

    @EventListener
    public void onRender2D(Render2DEvent event) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || QUEUE.isEmpty()) {
            return;
        }

        long now = System.currentTimeMillis();
        pruneExpired(now);
        if (QUEUE.isEmpty() || !NanoVGOverlay.beginFrame(client)) {
            return;
        }

        List<NotificationEntry> entries = new ArrayList<>(QUEUE);
        double baseX = client.getWindow().getScaledWidth() - WIDTH - 10.0D;
        double y = 10.0D;

        for (int i = 0; i < entries.size(); i++) {
            NotificationEntry entry = entries.get(i);
            double state = entry.getVisualProgress(now);
            double opacity = entry.getOpacity(now);
            double translateX = (1.0D - state) * 22.0D;
            double drawX = baseX + translateX;
            double drawY = y + (i * (HEIGHT + GAP));
            int fillColor = withAlpha(ClientTheme.getHudBackgroundColor(), opacity);
            int borderColor = withAlpha(ClientTheme.getHudBorderColor(), opacity);
            int accentColor = withAlpha(ClientTheme.getToggleOnColor(), opacity);
            int titleColor = withAlpha(ClientTheme.getHeaderTextColor(), opacity);
            int bodyColor = withAlpha(ClientTheme.getHudPrimaryTextColor(), opacity);
            int metaColor = withAlpha(ClientTheme.getHudSecondaryTextColor(), opacity);
            int progressColor = withAlpha(ClientTheme.getClickGuiHeaderRightColor(), opacity);
            double progressWidth = (WIDTH - 18.0D) * entry.getLifetimeProgress(now);

            NanoVGOverlay.fillRoundedRect(drawX, drawY, WIDTH, HEIGHT, RADIUS, RADIUS, RADIUS, RADIUS, fillColor);
            NanoVGOverlay.fillHorizontalRoundedGradient(drawX, drawY, WIDTH, HEADER_HEIGHT,
                    RADIUS, RADIUS, 0.0D, 0.0D,
                    accentColor, withAlpha(ClientTheme.getClickGuiHeaderRightColor(), opacity));
            NanoVGOverlay.drawRoundedOutline(drawX, drawY, WIDTH, HEIGHT,
                    RADIUS, RADIUS, RADIUS, RADIUS, borderColor);
            NanoVGOverlay.fillRoundedRect(drawX + 10.0D, drawY + 20.0D, 6.0D, 16.0D,
                    3.0D, 3.0D, 3.0D, 3.0D, accentColor);
            NanoVGOverlay.drawText(entry.title(), drawX + 22.0D, drawY + 4.0D, 8.2D, true, 0.38D, titleColor);
            NanoVGOverlay.drawText(entry.subtitle(), drawX + 22.0D, drawY + 21.0D, 8.0D, false, 0.0D, bodyColor);
            NanoVGOverlay.drawText("RADON", drawX + WIDTH - 35.0D, drawY + 4.0D, 6.9D, true, 0.72D, metaColor);
            NanoVGOverlay.fillRoundedRect(drawX + 9.0D, drawY + HEIGHT - 6.0D, WIDTH - 18.0D, 2.0D,
                    1.0D, 1.0D, 1.0D, 1.0D, progressColor);
            NanoVGOverlay.fillRoundedRect(drawX + 9.0D, drawY + HEIGHT - 6.0D, progressWidth, 2.0D,
                    1.0D, 1.0D, 1.0D, 1.0D, accentColor);
        }

        NanoVGOverlay.endFrame();
    }

    private void pruneExpired(long now) {
        Iterator<NotificationEntry> iterator = QUEUE.iterator();
        while (iterator.hasNext()) {
            NotificationEntry entry = iterator.next();
            if (entry.isExpired(now)) {
                QUEUE.remove(entry);
            }
        }
    }

    private static int withAlpha(int color, double alphaMultiplier) {
        int sourceAlpha = (color >>> 24) & 0xFF;
        int alpha = MathHelper.clamp((int) Math.round(sourceAlpha * Math.max(0.0D, Math.min(1.0D, alphaMultiplier))), 0, 255);
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private record NotificationEntry(Item icon, String title, String subtitle, long createdAt) {
        private long getTotalDuration() {
            return ENTER_DURATION + HOLD_DURATION + EXIT_DURATION;
        }

        private boolean isExpired(long now) {
            return now - createdAt > getTotalDuration();
        }

        private double getVisualProgress(long now) {
            long age = now - createdAt;
            if (age <= ENTER_DURATION) {
                return easeOutCubic(age / (double) ENTER_DURATION);
            }

            long exitStart = ENTER_DURATION + HOLD_DURATION;
            if (age >= exitStart) {
                double progress = (age - exitStart) / (double) EXIT_DURATION;
                return 1.0D - easeInCubic(progress);
            }

            return 1.0D;
        }

        private double getOpacity(long now) {
            long age = now - createdAt;
            if (age <= ENTER_DURATION) {
                return easeOutCubic(age / (double) ENTER_DURATION);
            }

            long exitStart = ENTER_DURATION + HOLD_DURATION;
            if (age >= exitStart) {
                return 1.0D - easeInCubic((age - exitStart) / (double) EXIT_DURATION);
            }

            return 1.0D;
        }

        private double getLifetimeProgress(long now) {
            long age = now - createdAt;
            double progress = 1.0D - (age / (double) getTotalDuration());
            return Math.max(0.0D, Math.min(1.0D, progress));
        }

        private double easeOutCubic(double progress) {
            double clamped = Math.max(0.0D, Math.min(1.0D, progress));
            return 1.0D - Math.pow(1.0D - clamped, 3.0D);
        }

        private double easeInCubic(double progress) {
            double clamped = Math.max(0.0D, Math.min(1.0D, progress));
            return clamped * clamped * clamped;
        }
    }
}
