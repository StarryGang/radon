package radon.module.modules.client;

import radon.module.Category;
import radon.module.Module;
import radon.module.setting.ModeSetting;
import radon.module.setting.NumberSetting;
import radon.util.EncryptedString;

public final class ThemeModule extends Module {
    public static final ModeSetting<ThemePreset> preset = new ModeSetting<>(EncryptedString.of("Preset"),
            ThemePreset.BLUE, ThemePreset.class);
    public static final NumberSetting accentRed = new NumberSetting(EncryptedString.of("Accent Red"), 0.0, 255.0,
            59.0, 1.0);
    public static final NumberSetting accentGreen = new NumberSetting(EncryptedString.of("Accent Green"), 0.0, 255.0,
            130.0, 1.0);
    public static final NumberSetting accentBlue = new NumberSetting(EncryptedString.of("Accent Blue"), 0.0, 255.0,
            246.0, 1.0);
    public static final NumberSetting surfaceAlpha = new NumberSetting(EncryptedString.of("Surface Alpha"), 120.0,
            255.0, 235.0, 1.0);
    public static final ModeSetting<FontMode> fontMode = new ModeSetting<>(EncryptedString.of("Font"),
            FontMode.SEGOE, FontMode.class);
    private static int lastPresetIndex = -1;

    public ThemeModule() {
        super(EncryptedString.of("Theme"),
                EncryptedString.of("Controls Radon's accent color and ClickGUI font"),
                -1,
                Category.CLIENT,
                true,
                true);
        this.addSettings(preset, accentRed, accentGreen, accentBlue, surfaceAlpha, fontMode);
        applyPreset(ThemePreset.BLUE);
        lastPresetIndex = preset.getModeIndex();
    }

    @Override
    public void tick() {
        checkAndApplyPreset();
    }

    public static void checkAndApplyPreset() {
        int currentPresetIndex = preset.getModeIndex();
        if (currentPresetIndex != lastPresetIndex) {
            applyPreset((ThemePreset) preset.getValue());
            lastPresetIndex = currentPresetIndex;
        }
    }

    public static FontMode getFontMode() {
        checkAndApplyPreset();
        return (FontMode) fontMode.getValue();
    }

    private static void applyPreset(ThemePreset themePreset) {
        switch (themePreset) {
            case BLUE -> {
                accentRed.getValue(59.0);
                accentGreen.getValue(130.0);
                accentBlue.getValue(246.0);
            }
            case CYAN -> {
                accentRed.getValue(14.0);
                accentGreen.getValue(165.0);
                accentBlue.getValue(233.0);
            }
            case EMERALD -> {
                accentRed.getValue(16.0);
                accentGreen.getValue(185.0);
                accentBlue.getValue(129.0);
            }
            case CRIMSON -> {
                accentRed.getValue(239.0);
                accentGreen.getValue(68.0);
                accentBlue.getValue(68.0);
            }
            case SLATE -> {
                accentRed.getValue(148.0);
                accentGreen.getValue(163.0);
                accentBlue.getValue(184.0);
            }
            case CUSTOM -> {
            }
        }
    }

    public enum ThemePreset {
        BLUE("Blue"),
        CYAN("Cyan"),
        EMERALD("Emerald"),
        CRIMSON("Crimson"),
        SLATE("Slate"),
        CUSTOM("Custom");

        private final String label;

        ThemePreset(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public enum FontMode {
        SEGOE("Segoe"),
        VERDANA("Verdana"),
        TAHOMA("Tahoma"),
        ARIAL("Arial"),
        CALIBRI("Calibri"),
        TREBUCHET("Trebuchet"),
        CONSOLAS("Consolas"),
        GEORGIA("Georgia");

        private final String label;

        FontMode(String label) {
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
