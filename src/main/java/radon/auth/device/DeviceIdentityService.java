package radon.auth.device;

import radon.auth.model.DeviceIdentity;
import radon.auth.storage.SecureStorageService;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

public final class DeviceIdentityService {
    private final SecureStorageService storageService;

    public DeviceIdentityService(SecureStorageService storageService) {
        this.storageService = storageService;
    }

    public DeviceIdentity loadOrCreateIdentity() {
        DeviceIdentity persisted = storageService.readDeviceIdentity();
        if (persisted != null && persisted.isUsable()) {
            return persisted;
        }

        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
            KeyPair pair = generator.generateKeyPair();
            DeviceIdentity created = new DeviceIdentity(
                UUID.randomUUID().toString(),
                Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
                Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                Instant.now().toEpochMilli()
            );
            storageService.writeDeviceIdentity(created);
            return created;
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to generate device identity", exception);
        }
    }

    public String signActivationProof(DeviceIdentity identity, String licenseKey, String hwid, long timestamp,
                                      String challengeId, String challenge) {
        String normalizedKey = licenseKey == null ? "" : licenseKey.trim().toUpperCase(Locale.ROOT);
        return sign(identity, buildPayload("ACTIVATE", normalizedKey, hwid, identity.deviceId(), timestamp, challengeId, challenge));
    }

    public String signActivationProof(DeviceIdentity identity, String licenseKey, String hwid, long timestamp) {
        return signActivationProof(identity, licenseKey, hwid, timestamp, "", "");
    }

    public String signValidationProof(DeviceIdentity identity, String token, String hwid, long timestamp,
                                      String challengeId, String challenge) {
        return sign(identity, buildPayload("VALIDATE", token == null ? "" : token.trim(), hwid, identity.deviceId(), timestamp, challengeId, challenge));
    }

    public String signValidationProof(DeviceIdentity identity, String token, String hwid, long timestamp) {
        return signValidationProof(identity, token, hwid, timestamp, "", "");
    }

    private String sign(DeviceIdentity identity, byte[] payload) {
        try {
            KeyFactory keyFactory = KeyFactory.getInstance("Ed25519");
            PrivateKey privateKey = keyFactory.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(identity.privateKey())));
            Signature signature = Signature.getInstance("Ed25519");
            signature.initSign(privateKey);
            signature.update(payload);
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to sign auth proof", exception);
        }
    }

    private byte[] buildPayload(String action, String bindingValue, String hwid, String deviceId, long timestamp,
                                String challengeId, String challenge) {
        return ("radon-auth|" + action + "|" + deviceId.trim() + "|" + hwid.trim().toLowerCase(Locale.ROOT)
            + "|" + timestamp + "|" + bindingValue.trim() + "|" + challengeId.trim() + "|" + challenge.trim())
            .getBytes(StandardCharsets.UTF_8);
    }
}
