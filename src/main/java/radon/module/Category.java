package radon.module;

public enum Category {
    COMBAT("Combat"),
    DONUT("Donut"),
    RENDER("Render"),
    MISC("Misc"),
    CLIENT("Client");

    private final String displayName;

    Category(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
