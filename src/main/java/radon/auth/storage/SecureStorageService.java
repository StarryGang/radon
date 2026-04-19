package radon.auth.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import radon.auth.crypto.AesGcmCodec;
import radon.auth.model.DeviceIdentity;
import radon.auth.model.LocalAuthState;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public final class SecureStorageService {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LOG_LIST_TYPE = new TypeToken<List<String>>() {}.getType();
    private final AesGcmCodec codec = new AesGcmCodec();
    private final SecureRandom secureRandom = new SecureRandom();
    private final Path authDir;
    private final Path stateFile;
    private final Path deviceFile;
    private final Path logFile;
    private final Path keySaltFile;
    private final String storageSeed;
    private final List<String> legacySeeds;

    public SecureStorageService(Path runDirectory, String storageSeed, String... legacySeeds) {
        this.authDir = runDirectory.resolve("Radon").resolve("auth");
        this.stateFile = authDir.resolve("state.enc");
        this.deviceFile = authDir.resolve("device.enc");
        this.logFile = authDir.resolve("audit.enc");
        this.keySaltFile = authDir.resolve("key.salt");
        this.storageSeed = storageSeed == null || storageSeed.isBlank() ? "radon-storage-fallback" : storageSeed;
        this.legacySeeds = new ArrayList<>();
        if (legacySeeds != null) {
            for (String seed : legacySeeds) {
                if (seed != null && !seed.isBlank() && !this.storageSeed.equals(seed)) {
                    this.legacySeeds.add(seed);
                }
            }
        }
    }

    public LocalAuthState readState() {
        ensureDirectory();
        if (!Files.exists(stateFile)) {
            return LocalAuthState.empty();
        }

        try {
            String decrypted = decryptStoredPayload(stateFile);
            LocalAuthState parsed = GSON.fromJson(decrypted, LocalAuthState.class);
            return parsed == null ? LocalAuthState.empty() : parsed;
        } catch (Exception ignored) {
            return LocalAuthState.empty();
        }
    }

    public LocalAuthState writeState(LocalAuthState state) {
        ensureDirectory();
        try {
            String payload = GSON.toJson(state);
            Files.writeString(stateFile, codec.encrypt(payload, deriveKey(storageSeed)), StandardCharsets.UTF_8);
            return state;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to persist auth state", exception);
        }
    }

    public LocalAuthState clearState() {
        ensureDirectory();
        try {
            Files.deleteIfExists(stateFile);
        } catch (IOException ignored) {
        }
        return LocalAuthState.empty();
    }

    public DeviceIdentity readDeviceIdentity() {
        ensureDirectory();
        if (!Files.exists(deviceFile)) {
            return null;
        }

        try {
            String decrypted = decryptStoredPayload(deviceFile);
            return GSON.fromJson(decrypted, DeviceIdentity.class);
        } catch (Exception ignored) {
            return null;
        }
    }

    public DeviceIdentity writeDeviceIdentity(DeviceIdentity identity) {
        ensureDirectory();
        try {
            Files.writeString(deviceFile, codec.encrypt(GSON.toJson(identity), deriveKey(storageSeed)), StandardCharsets.UTF_8);
            return identity;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to persist device identity", exception);
        }
    }

    public List<String> appendLog(String entry) {
        ensureDirectory();
        List<String> entries = readLogs();
        entries.add(entry);
        try {
            Files.writeString(logFile, codec.encrypt(GSON.toJson(entries), deriveKey(storageSeed)), StandardCharsets.UTF_8);
            return entries;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to persist auth log", exception);
        }
    }

    public List<String> readLogs() {
        ensureDirectory();
        if (!Files.exists(logFile)) {
            return new ArrayList<>();
        }

        try {
            String decrypted = decryptStoredPayload(logFile);
            List<String> parsed = GSON.fromJson(decrypted, LOG_LIST_TYPE);
            return parsed == null ? new ArrayList<>() : new ArrayList<>(parsed);
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    private void ensureDirectory() {
        try {
            Files.createDirectories(authDir);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to create auth directory", exception);
        }
    }

    private String decryptStoredPayload(Path file) throws IOException {
        String encrypted = Files.readString(file, StandardCharsets.UTF_8);
        List<String> candidates = new ArrayList<>();
        candidates.add(storageSeed);
        candidates.addAll(legacySeeds);

        for (String seed : candidates) {
            try {
                return codec.decrypt(encrypted, deriveKey(seed));
            } catch (Exception ignored) {
            }
        }

        throw new IllegalStateException("Unable to decrypt auth payload");
    }

    private byte[] deriveKey(String seed) {
        try {
            byte[] salt = loadOrCreateSalt();
            PBEKeySpec spec = new PBEKeySpec(seed.toCharArray(), salt, 120_000, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to derive local auth key", exception);
        }
    }

    private byte[] loadOrCreateSalt() throws IOException {
        ensureDirectory();
        if (Files.exists(keySaltFile)) {
            return Base64.getDecoder().decode(Files.readString(keySaltFile, StandardCharsets.UTF_8));
        }

        byte[] salt = new byte[32];
        secureRandom.nextBytes(salt);
        Files.writeString(keySaltFile, Base64.getEncoder().encodeToString(salt), StandardCharsets.UTF_8);
        return salt;
    }
}

