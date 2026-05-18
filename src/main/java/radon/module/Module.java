package radon.module;

import radon.Radon;
import radon.module.setting.Setting;
import radon.util.EncryptedString;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.glfw.GLFW;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class Module implements Serializable {
    protected final MinecraftClient mc;
    private final List<Setting> settings = new ArrayList<>();
    private final Category category;
    private final String name;
    private final String description;
    private final boolean locked;

    private int keyCode;
    private boolean enabled;

    public Module(CharSequence name, CharSequence description, int keyCode, Category category) {
        this(name, description, keyCode, category, false, false);
    }

    public Module(CharSequence name, CharSequence description, int keyCode, Category category, boolean enabled,
                  boolean locked) {
        this.mc = MinecraftClient.getInstance();
        this.name = materialize(name);
        this.description = materialize(description);
        this.keyCode = keyCode;
        this.category = category;
        this.enabled = enabled;
        this.locked = locked;
    }

    private String materialize(CharSequence value) {
        if (value == null) {
            return "";
        }

        if (value instanceof EncryptedString encryptedString) {
            try {
                return encryptedString.a();
            } catch (Throwable ignored) {
                return "";
            }
        }

        try {
            return String.valueOf((Object) value);
        } catch (Throwable ignored) {
            if (value instanceof String string) {
                return string;
            }
            return "";
        }
    }

    public void toggle() {
        if (locked) {
            return;
        }

        setEnabled(!enabled);
    }

    public void setEnabled(boolean enabled) {
        if (locked && !enabled) {
            return;
        }

        if (enabled && category != Category.CLIENT && !Radon.hasRuntimeAccess()) {
            return;
        }

        if (this.enabled == enabled) {
            return;
        }

        this.enabled = enabled;
        if (enabled) {
            onEnable();
        } else {
            onDisable();
        }
    }

    public void clearKeybind() {
        if (!locked) {
            keyCode = GLFW.GLFW_KEY_UNKNOWN;
        }
    }

    public boolean isBoundTo(int key) {
        return keyCode != GLFW.GLFW_KEY_UNKNOWN && keyCode == key;
    }

    public void addSetting(Setting setting) {
        settings.add(setting);
    }

    public void addSettings(Setting... moduleSettings) {
        settings.addAll(Arrays.asList(moduleSettings));
    }

    public void onEnable() {
    }

    public void onDisable() {
    }

    public void tick() {
    }

    public MinecraftClient getClient() {
        return mc;
    }

    public List<Setting> getSettings() {
        return settings;
    }

    public Category getCategory() {
        return category;
    }

    public String getCategoryName() {
        return category.getDisplayName();
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public int getKeyCode() {
        return keyCode;
    }

    public void setKeyCode(int keyCode) {
        this.keyCode = keyCode;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isLocked() {
        return locked;
    }
}
