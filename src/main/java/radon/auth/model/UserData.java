package radon.auth.model;

import java.util.List;

public record UserData(
    String username,
    Rank rank,
    KeyType keyType,
    String hwid,
    Long expiry,
    String discordId,
    int loginCount,
    long lastLogin,
    List<String> features
) {
}

