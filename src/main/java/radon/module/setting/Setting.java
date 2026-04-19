package radon.module.setting;

import java.util.function.Supplier;

public abstract class Setting {
    public CharSequence description;
    private CharSequence name;
    private Supplier<Boolean> visibility = () -> true;

    public Setting(final CharSequence a) {
        this.name = a;
    }

    public void getDescription(final CharSequence a) {
        this.name = a;
    }

    public CharSequence getName() {
        return this.name;
    }

    public CharSequence getDescription() {
        return this.description;
    }

    public Setting setDescription(final CharSequence description) {
        this.description = description;
        return this;
    }

    public Setting setVisibility(Supplier<Boolean> visibility) {
        this.visibility = visibility;
        return this;
    }

    public boolean isVisible() {
        return this.visibility.get();
    }
}
