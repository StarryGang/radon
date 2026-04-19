package radon.auth.model;

import java.util.ArrayList;
import java.util.List;

public record LocalAuthState(
    String token,
    String sessionId,
    String encryptedHwid,
    String salt,
    Long expiry,
    long lastValidatedAt,
    String username,
    String rank,
    String keyType,
    List<String> features
) {
    public static LocalAuthState empty() {
        return new LocalAuthState(null, null, null, null, null, 0L, null, Rank.USER.name(), KeyType.MONTHLY.name(), new ArrayList<>());
    }
}

