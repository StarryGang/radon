package radon.auth.model;

public record AuthResult(
    AuthState state,
    UserData user,
    String token,
    String message,
    Long expiry,
    String sessionId
) {
    public static AuthResult error(AuthState state, String message) {
        return new AuthResult(state, null, null, message, null, null);
    }
}

