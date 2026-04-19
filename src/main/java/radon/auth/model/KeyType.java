package radon.auth.model;

public enum KeyType {
    MONTHLY,
    LIFETIME;

    public static KeyType fromString(String value) {
        if (value == null || value.isBlank()) {
            return MONTHLY;
        }

        for (KeyType keyType : values()) {
            if (keyType.name().equalsIgnoreCase(value.trim())) {
                return keyType;
            }
        }

        return MONTHLY;
    }
}

