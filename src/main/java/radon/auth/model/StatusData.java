package radon.auth.model;

public record StatusData(
    String salt,
    String environment,
    int activeSessionCount,
    Integer protocolVersion,
    Boolean challengeRequired
) {
}

