package radon.auth.model;

public enum LaunchAuthState {
    BOOTSTRAPPING,
    READY,
    CHECKING,
    AUTH_REQUIRED,
    AUTHENTICATED,
    ERROR,
    EXITING
}

