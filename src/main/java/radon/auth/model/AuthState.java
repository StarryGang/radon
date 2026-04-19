package radon.auth.model;

public enum AuthState {
    SUCCESS,
    ALREADY_REDEEMED,
    INVALID_KEY,
    BANNED,
    EXPIRED,
    INVALID_HWID,
    HWID_MISMATCH,
    RATE_LIMITED,
    SERVER_ERROR
}

