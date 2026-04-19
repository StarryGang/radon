package radon.auth.model;

public enum Rank {
    USER,
    VIP,
    BETA,
    STAFF,
    ADMIN,
    OWNER;

    public static Rank fromString(String value) {
        if (value == null || value.isBlank()) {
            return USER;
        }

        try {
            return Rank.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            return USER;
        }
    }
}

