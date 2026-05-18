package radon.module.setting;

import radon.util.EncryptedString;

import java.util.function.Supplier;

public abstract class Setting {
    public String description;
    private String name;
    private Supplier<Boolean> visibility = () -> true;

    public Setting(final CharSequence a) {
        this.name = materialize(a);
    }

    public void getDescription(final CharSequence a) {
        this.description = materialize(a);
    }

    public String getName() {
        return this.name;
    }

    public String getDescription() {
        return this.description;
    }

    public Setting setDescription(final CharSequence description) {
        this.description = materialize(description);
        return this;
    }

    public Setting setVisibility(Supplier<Boolean> visibility) {
        this.visibility = visibility;
        return this;
    }

    public boolean isVisible() {
        return this.visibility.get();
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
}
