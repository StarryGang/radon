package radon.auth.model;

public record ValidationResult(
    boolean valid,
    UserData userData,
    String newToken,
    String reason
) {
    public static ValidationResult invalid(String reason) {
        return new ValidationResult(false, null, null, reason);
    }
}

