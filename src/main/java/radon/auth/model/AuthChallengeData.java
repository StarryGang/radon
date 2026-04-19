package radon.auth.model;

public record AuthChallengeData(
    String challengeId,
    String challenge,
    long expiresAt
) {
}
