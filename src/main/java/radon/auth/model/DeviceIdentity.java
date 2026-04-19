package radon.auth.model;

public record DeviceIdentity(
    String deviceId,
    String publicKey,
    String privateKey,
    long createdAt
) {
    public boolean isUsable() {
        return deviceId != null && !deviceId.isBlank()
            && publicKey != null && !publicKey.isBlank()
            && privateKey != null && !privateKey.isBlank();
    }
}
