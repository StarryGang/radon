package radon.auth.model;

public record ApiEnvelope<T>(
    boolean success,
    T data,
    String error,
    String code,
    long timestamp
) {
}

