package radon.auth.device;

import radon.auth.model.DeviceIdentity;
import radon.auth.storage.SecureStorageService;
import radon.rt.B;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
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
        if (persisted != null && persisted.isUsable() && !shouldRegenerate(persisted)) {
            return persisted;
        }

        if (B.r()) {
            DeviceIdentity created = B.i();
            storageService.writeDeviceIdentity(created);
            return created;
        }

        DeviceIdentity created = createJavaIdentity();
        storageService.writeDeviceIdentity(created);
        return created;
    }

    public boolean isUsable(DeviceIdentity identity) {
        return identity != null && identity.isUsable() && !shouldRegenerate(identity);
    }

    private DeviceIdentity createJavaIdentity() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
            KeyPair pair = generator.generateKeyPair();
            return new DeviceIdentity(
                UUID.randomUUID().toString(),
                Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
                Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
                Instant.now().toEpochMilli()
            );
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to generate device identity", exception);
        }
    }

    public String signActivationProof(DeviceIdentity identity, String licenseKey, String hwid, long timestamp,
                                      String challengeId, String challenge) {
        String normalizedKey = licenseKey == null ? "" : licenseKey.trim().toUpperCase(Locale.ROOT);
        if (B.r() && isNativeSealedIdentity(identity)) {
            return B.s(identity, "ACTIVATE", normalizedKey, hwid, timestamp, challengeId, challenge);
        }
        return sign(identity, buildPayload("ACTIVATE", normalizedKey, hwid, identity.deviceId(), timestamp, challengeId, challenge));
    }

    public String signActivationProof(DeviceIdentity identity, String licenseKey, String hwid, long timestamp) {
        return signActivationProof(identity, licenseKey, hwid, timestamp, "", "");
    }

    public String signValidationProof(DeviceIdentity identity, String token, String hwid, long timestamp,
                                      String challengeId, String challenge) {
        if (B.r() && isNativeSealedIdentity(identity)) {
            return B.s(identity, "VALIDATE", token == null ? "" : token.trim(), hwid, timestamp, challengeId, challenge);
        }
        return sign(identity, buildPayload("VALIDATE", token == null ? "" : token.trim(), hwid, identity.deviceId(), timestamp, challengeId, challenge));
    }

    public B.S inspectBootstrapIntegrity() {
        return B.n();
    }

    private boolean isNativeSealedIdentity(DeviceIdentity identity) {
        return identity != null
            && identity.privateKey() != null
            && identity.privateKey().startsWith("dpapi:");
    }

    private boolean shouldRegenerate(DeviceIdentity identity) {
        if (identity == null || !identity.isUsable()) {
            return true;
        }

        if (!hasSupportedPublicKey(identity.publicKey())) {
            return true;
        }

        return isNativeSealedIdentity(identity) && !B.r();
    }

    private boolean hasSupportedPublicKey(String publicKey) {
        if (publicKey == null || publicKey.isBlank()) {
            return false;
        }

        try {
            byte[] encoded = Base64.getDecoder().decode(publicKey);
            KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(encoded));
            return true;
        } catch (Exception ignored) {
            return false;
        }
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
