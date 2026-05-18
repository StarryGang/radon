package radon.util;

import radon.module.modules.client.ThemeModule;

import java.awt.Color;

public final class ClientTheme {
    private static final Color BASE_SURFACE = new Color(9, 16, 28);
    private static final Color BASE_MUTED = new Color(100, 116, 139);
    private static final Color BASE_TEXT = new Color(226, 232, 240);

    private ClientTheme() {
    }

    public static Color getAccentColor() {
        ThemeModule.checkAndApplyPreset();
        return new Color(
                ThemeModule.accentRed.getIntValue(),
                ThemeModule.accentGreen.getIntValue(),
                ThemeModule.accentBlue.getIntValue());
    }

    public static int getClickGuiBorderColor() {
        return toArgb(withAlpha(getAccentColor(), 102));
    }

    public static int getClickGuiBackgroundColor() {
        Color surface = mix(BASE_SURFACE, getAccentColor(), 0.1D);
        return toArgb(withAlpha(surface, ThemeModule.surfaceAlpha.getIntValue()));
    }

    public static int getClickGuiHeaderLeftColor() {
        return toArgb(mix(new Color(6, 20, 45), getAccentColor(), 0.38D));
    }

    public static int getClickGuiHeaderRightColor() {
        return toArgb(mix(new Color(7, 16, 34), getAccentColor(), 0.18D));
    }

    public static int getHeaderTextColor() {
        return toArgb(mix(new Color(235, 245, 255), getAccentColor(), 0.22D));
    }

    public static int getModuleTextDisabledColor() {
        return toArgb(BASE_MUTED);
    }

    public static int getModuleTextEnabledColor() {
        return toArgb(mix(new Color(220, 242, 255), getAccentColor(), 0.35D));
    }

    public static int getModuleTextHoverColor() {
        return toArgb(new Color(240, 249, 255));
    }

    public static int getModuleEnabledFillColor() {
        return toArgb(withAlpha(getAccentColor(), 58));
    }

    public static int getModuleHoverFillColor() {
        return toArgb(withAlpha(getAccentColor(), 38));
    }

    public static int getModuleFlashColor() {
        return toArgb(withAlpha(getAccentColor(), 120));
    }

    public static int getToggleOnColor() {
        return toArgb(getAccentColor());
    }

    public static int getToggleOffColor() {
        return toArgb(new Color(34, 50, 74));
    }

    public static int getSettingsTextColor() {
        return toArgb(BASE_MUTED);
    }

    public static int getHudBackgroundColor() {
        return toArgb(withAlpha(mix(BASE_SURFACE, getAccentColor(), 0.09D), 195));
    }

    public static int getHudBorderColor() {
        return toArgb(withAlpha(getAccentColor(), 155));
    }

    public static int getHudAccentTextColor() {
        return toArgb(mix(BASE_TEXT, getAccentColor(), 0.25D));
    }

    public static int getHudPrimaryTextColor() {
        return toArgb(BASE_TEXT);
    }

    public static int getHudSecondaryTextColor() {
        return toArgb(BASE_MUTED);
    }

    public static String[] getRegularFontCandidates() {
        return switch (ThemeModule.getFontMode()) {
            case CALIBRI -> new String[]{"C:\\Windows\\Fonts\\calibri.ttf", "C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\arial.ttf"};
            case TREBUCHET -> new String[]{"C:\\Windows\\Fonts\\trebuc.ttf", "C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\verdana.ttf"};
            case CONSOLAS -> new String[]{"C:\\Windows\\Fonts\\consola.ttf", "C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\arial.ttf"};
            case GEORGIA -> new String[]{"C:\\Windows\\Fonts\\georgia.ttf", "C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\arial.ttf"};
            case TAHOMA -> new String[]{"C:\\Windows\\Fonts\\tahoma.ttf", "C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\arial.ttf"};
            case ARIAL -> new String[]{"C:\\Windows\\Fonts\\arial.ttf", "C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\tahoma.ttf"};
            case VERDANA -> new String[]{"C:\\Windows\\Fonts\\verdana.ttf", "C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\arial.ttf"};
            case SEGOE -> new String[]{"C:\\Windows\\Fonts\\segoeui.ttf", "C:\\Windows\\Fonts\\tahoma.ttf", "C:\\Windows\\Fonts\\arial.ttf"};
        };
    }

    public static String[] getBoldFontCandidates() {
        return switch (ThemeModule.getFontMode()) {
            case CALIBRI -> new String[]{"C:\\Windows\\Fonts\\calibrib.ttf", "C:\\Windows\\Fonts\\segoeuib.ttf", "C:\\Windows\\Fonts\\arialbd.ttf"};
            case TREBUCHET -> new String[]{"C:\\Windows\\Fonts\\trebucbd.ttf", "C:\\Windows\\Fonts\\segoeuib.ttf", "C:\\Windows\\Fonts\\verdanab.ttf"};
            case CONSOLAS -> new String[]{"C:\\Windows\\Fonts\\consolab.ttf", "C:\\Windows\\Fonts\\segoeuib.ttf", "C:\\Windows\\Fonts\\arialbd.ttf"};
            case GEORGIA -> new String[]{"C:\\Windows\\Fonts\\georgiab.ttf", "C:\\Windows\\Fonts\\segoeuib.ttf", "C:\\Windows\\Fonts\\arialbd.ttf"};
            case TAHOMA -> new String[]{"C:\\Windows\\Fonts\\tahomabd.ttf", "C:\\Windows\\Fonts\\segoeuib.ttf", "C:\\Windows\\Fonts\\arialbd.ttf"};
            case ARIAL -> new String[]{"C:\\Windows\\Fonts\\arialbd.ttf", "C:\\Windows\\Fonts\\segoeuib.ttf", "C:\\Windows\\Fonts\\tahomabd.ttf"};
            case VERDANA -> new String[]{"C:\\Windows\\Fonts\\verdanab.ttf", "C:\\Windows\\Fonts\\segoeuib.ttf", "C:\\Windows\\Fonts\\arialbd.ttf"};
            case SEGOE -> new String[]{"C:\\Windows\\Fonts\\segoeuib.ttf", "C:\\Windows\\Fonts\\tahomabd.ttf", "C:\\Windows\\Fonts\\arialbd.ttf"};
        };
    }

    private static Color mix(Color a, Color b, double progress) {
        double clamped = Math.max(0.0D, Math.min(1.0D, progress));
        int red = (int) Math.round(a.getRed() + ((b.getRed() - a.getRed()) * clamped));
        int green = (int) Math.round(a.getGreen() + ((b.getGreen() - a.getGreen()) * clamped));
        int blue = (int) Math.round(a.getBlue() + ((b.getBlue() - a.getBlue()) * clamped));
        int alpha = (int) Math.round(a.getAlpha() + ((b.getAlpha() - a.getAlpha()) * clamped));
        return new Color(red, green, blue, alpha);
    }

    private static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    private static int toArgb(Color color) {
        return ((color.getAlpha() & 0xFF) << 24)
                | ((color.getRed() & 0xFF) << 16)
                | ((color.getGreen() & 0xFF) << 8)
                | (color.getBlue() & 0xFF);
    }
}
