package radon.auth.model;

public record HWIDResult(
    String hwid,
    String raw,
    String salt,
    long generatedAt
) {
}

