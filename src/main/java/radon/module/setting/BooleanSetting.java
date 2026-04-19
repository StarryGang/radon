package radon.module.setting;

public final class BooleanSetting extends Setting {
    private final boolean defaultValue;
    private boolean value;
    private Setting linkedSetting;

    public BooleanSetting(final CharSequence charSequence, final boolean value) {
        super(charSequence);
        this.value = value;
        this.defaultValue = value;
    }

    public void toggle() {
        this.setValue(!this.value);
    }

    public boolean getDefaultValue() {
        return this.defaultValue;
    }

    public boolean getValue() {
        return this.value;
    }

    public void setValue(final boolean a) {
        this.value = a;
    }

    public BooleanSetting setDescription(final CharSequence charSequence) {
        super.setDescription(charSequence);
        return this;
    }

    public Setting getLinkedSetting() {
        return this.linkedSetting;
    }

    public BooleanSetting setLinkedSetting(Setting setting) {
        this.linkedSetting = setting;
        return this;
    }
}
