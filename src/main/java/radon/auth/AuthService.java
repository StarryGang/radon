package radon.auth;

import radon.auth.device.DeviceIdentityService;
import radon.auth.hwid.HWIDService;
import radon.auth.model.ApiEnvelope;
import radon.auth.model.AuthChallengeData;
import radon.auth.model.AuthResult;
import radon.auth.model.AuthState;
import radon.auth.model.DeviceIdentity;
import radon.auth.model.HWIDResult;
import radon.auth.model.KeyType;
import radon.auth.model.LaunchAuthState;
import radon.auth.model.LocalAuthState;
import radon.auth.model.StatusData;
import radon.auth.model.UserData;
import radon.auth.model.ValidationResult;
import radon.auth.network.AuthApiClient;
import radon.auth.storage.SecureStorageService;
import radon.rt.B;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

public final class AuthService {
    private static final long EXPIRY_WARNING_WINDOW_MS = Duration.ofDays(7).toMillis();
    private static final long HEARTBEAT_INTERVAL_MS = Duration.ofSeconds(45).toMillis();
    private static final long HEARTBEAT_RETRY_MS = Duration.ofSeconds(15).toMillis();
    private static final long HEARTBEAT_GRACE_MS = Duration.ofMinutes(2).toMillis();
    private static final long HARD_VALIDATION_GRACE_MS = Duration.ofSeconds(90).toMillis();
    private static final int MAX_HARD_VALIDATION_FAILURES = 3;
    private static volatile AuthService instance;

    private final AuthApiClient apiClient;
    private final HWIDService hwidService;
    private final SecureStorageService storageService;
    private final DeviceIdentityService deviceIdentityService;
    private final ExecutorService executor;
    private final AtomicReference<LaunchAuthState> launchState = new AtomicReference<>(LaunchAuthState.BOOTSTRAPPING);
    private final AtomicReference<String> statusMessage = new AtomicReference<>("Bootstrapping auth...");
    private final AtomicReference<UserData> authenticatedUser = new AtomicReference<>();
    private final AtomicReference<LocalAuthState> localState = new AtomicReference<>(LocalAuthState.empty());
    private final AtomicReference<DeviceIdentity> deviceIdentity = new AtomicReference<>();
    private final AtomicReference<String> serverSalt = new AtomicReference<>("");
    private final AtomicReference<String> warningMessage = new AtomicReference<>("");
    private final AtomicReference<String> warningTitle = new AtomicReference<>("Subscription Notice");
    private final AtomicReference<CompletableFuture<LaunchAuthState>> bootstrapFuture = new AtomicReference<>();
    private final Set<String> unlockedFeatures = new HashSet<>();
    private final AtomicBoolean warningPending = new AtomicBoolean(false);
    private final AtomicBoolean exitScheduled = new AtomicBoolean(false);
    private final AtomicBoolean activationInFlight = new AtomicBoolean(false);
    private final AtomicBoolean challengeMode = new AtomicBoolean(false);
    private final AtomicBoolean validationInFlight = new AtomicBoolean(false);
    private final AtomicInteger hardValidationFailures = new AtomicInteger(0);
    private final AtomicLong exitAtMillis = new AtomicLong(-1L);
    private final AtomicLong firstHardValidationAt = new AtomicLong(0L);
    private final AtomicLong nextHeartbeatAt = new AtomicLong(0L);
    private final AtomicLong lastSuccessfulValidationAt = new AtomicLong(0L);

    private AuthService(Path runDirectory, String apiBaseUrl) {
        this.hwidService = new HWIDService();
        this.storageService = new SecureStorageService(runDirectory, hwidService.buildStorageSeed(), hwidService.buildMachineSeed());
        this.deviceIdentityService = new DeviceIdentityService(storageService);
        this.apiClient = new AuthApiClient(apiBaseUrl);
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "Radon-Auth");
            thread.setDaemon(true);
            return thread;
        });
    }

    public static AuthService initialize(Path runDirectory, String apiBaseUrl) {
        if (instance == null) {
            synchronized (AuthService.class) {
                if (instance == null) {
                    instance = new AuthService(runDirectory, apiBaseUrl);
                }
            }
        }
        return instance;
    }

    public static AuthService getInstance() {
        return instance;
    }

    public CompletableFuture<LaunchAuthState> initializeAsync(boolean force) {
        CompletableFuture<LaunchAuthState> currentFuture = bootstrapFuture.get();
        if (!force && currentFuture != null && !currentFuture.isDone()) {
            return currentFuture;
        }

        if (!force && isAuthenticated()) {
            return CompletableFuture.completedFuture(launchState.get());
        }

        CompletableFuture<LaunchAuthState> created = CompletableFuture.supplyAsync(this::bootstrapBlocking, executor);
        bootstrapFuture.set(created);
        return created;
    }

    public CompletableFuture<AuthResult> activateAsync(String licenseKey) {
        if (!activationInFlight.compareAndSet(false, true)) {
            statusMessage.set("Activation already in progress...");
            return CompletableFuture.completedFuture(AuthResult.error(AuthState.SERVER_ERROR, "Activation already in progress"));
        }

        return CompletableFuture.supplyAsync(() -> {
            try {
                return activateBlocking(licenseKey);
            } finally {
                activationInFlight.set(false);
            }
        }, executor);
    }

    public LaunchAuthState getLaunchState() {
        return launchState.get();
    }

    public String getStatusMessage() {
        return sanitizeStatusMessage(statusMessage.get());
    }

    public int getStatusColor() {
        return switch (launchState.get()) {
            case CHECKING, BOOTSTRAPPING -> 0xFFF4D35E;
            case AUTHENTICATED -> 0xFF7CFF8A;
            case ERROR, AUTH_REQUIRED, EXITING -> 0xFFFF6B6B;
            default -> 0xFFE0E0E0;
        };
    }

    public UserData getAuthenticatedUser() {
        return authenticatedUser.get();
    }

    public boolean isAuthenticated() {
        return launchState.get() == LaunchAuthState.AUTHENTICATED;
    }

    public boolean requiresPanel() {
        return switch (launchState.get()) {
            case BOOTSTRAPPING, CHECKING, AUTH_REQUIRED, ERROR, EXITING -> true;
            default -> false;
        };
    }

    public boolean hasFeature(String featureKey) {
        if (featureKey == null || featureKey.isBlank()) {
            return false;
        }
        synchronized (unlockedFeatures) {
            return unlockedFeatures.contains(featureKey.toLowerCase(Locale.ROOT));
        }
    }

    public boolean hasPendingWarning() {
        return warningPending.get();
    }

    public String getWarningTitle() {
        return warningTitle.get();
    }

    public String consumeWarningMessage() {
        if (!warningPending.compareAndSet(true, false)) {
            return "";
        }
        return warningMessage.get();
    }

    public boolean hasScheduledExit() {
        return exitScheduled.get();
    }

    public long getExitAtMillis() {
        return exitAtMillis.get();
    }

    public boolean processScheduledExit() {
        if (!exitScheduled.get()) {
            return false;
        }

        if (System.currentTimeMillis() < exitAtMillis.get()) {
            return false;
        }

        System.exit(0);
        return true;
    }

    public void pulseSession() {
        if (!isAuthenticated()) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now < nextHeartbeatAt.get()) {
            return;
        }

        if (!validationInFlight.compareAndSet(false, true)) {
            return;
        }

        nextHeartbeatAt.set(now + HEARTBEAT_INTERVAL_MS);
        CompletableFuture.runAsync(() -> {
            try {
                heartbeatBlocking();
            } finally {
                validationInFlight.set(false);
            }
        }, executor);
    }

    public String getPlanLabel() {
        UserData userData = authenticatedUser.get();
        if (userData == null) {
            return "";
        }

        if (userData.keyType() == KeyType.LIFETIME) {
            return "Lifetime";
        }

        if (userData.expiry() == null) {
            return "Monthly";
        }

        long remainingMs = userData.expiry() - System.currentTimeMillis();
        long remainingDays = Math.max(0L, (long) Math.ceil(remainingMs / 86_400_000.0D));
        return "Monthly - " + remainingDays + "d left";
    }

    public String getRememberedUsername() {
        UserData userData = authenticatedUser.get();
        if (userData != null && userData.username() != null && !userData.username().isBlank()) {
            return userData.username();
        }

        LocalAuthState persisted = localState.get();
        if (persisted != null && persisted.username() != null) {
            return persisted.username().trim();
        }
        return "";
    }

    public String getRememberedPlanLabel() {
        UserData userData = authenticatedUser.get();
        if (userData != null) {
            return getPlanLabel();
        }

        LocalAuthState persisted = localState.get();
        if (persisted == null || persisted.keyType() == null || persisted.keyType().isBlank()) {
            return "";
        }

        if ("LIFETIME".equalsIgnoreCase(persisted.keyType())) {
            return "Lifetime";
        }

        if (persisted.expiry() == null) {
            return "Monthly";
        }

        long remainingMs = persisted.expiry() - System.currentTimeMillis();
        long remainingDays = Math.max(0L, (long) Math.ceil(remainingMs / 86_400_000.0D));
        return "Monthly - " + remainingDays + "d left";
    }

    private LaunchAuthState bootstrapBlocking() {
        try {
            if (!enforceBootstrapIntegrity()) {
                return launchState.get();
            }

            launchState.set(LaunchAuthState.CHECKING);
            statusMessage.set("Contacting auth service...");
            exitScheduled.set(false);

            DeviceIdentity identity = getOrCreateDeviceIdentity();
            ApiEnvelope<StatusData> statusEnvelope = apiClient.status().join();
            if (!statusEnvelope.success() || statusEnvelope.data() == null || statusEnvelope.data().salt() == null) {
                authenticatedUser.set(null);
                launchState.set(LaunchAuthState.ERROR);
                statusMessage.set(firstNonBlank(statusEnvelope.error(), "Auth server unavailable"));
                return launchState.get();
            }

            String salt = statusEnvelope.data().salt();
            serverSalt.set(salt);
            challengeMode.set(isChallengeRequired(statusEnvelope.data()));
            LocalAuthState persisted = storageService.readState();
            localState.set(persisted);

            statusMessage.set("Generating device fingerprint...");
            HWIDResult hwidResult = hwidService.generate(salt);
            boolean localHwidChanged = persisted.salt() != null
                && persisted.salt().equals(salt)
                && persisted.encryptedHwid() != null
                && !persisted.encryptedHwid().isBlank()
                && !persisted.encryptedHwid().equals(hwidResult.hwid());
            if (localHwidChanged) {
                statusMessage.set("Verifying saved device session...");
                storageService.appendLog("HWID_RECHECK|" + System.currentTimeMillis());
            }

            statusMessage.set("Checking saved session...");
            if (persisted.token() != null && !persisted.token().isBlank()) {
                ValidationResult validation = validateSession(persisted, hwidResult, identity);
                if (validation.valid()) {
                    return onValidationSuccess(validation, persisted, hwidResult);
                }

                if (isNetworkError(validation.reason())) {
                    authenticatedUser.set(null);
                    launchState.set(LaunchAuthState.ERROR);
                    statusMessage.set("Unable to reach auth service");
                    return launchState.get();
                }

                if (shouldRefreshDeviceIdentity(validation.reason())) {
                    resetDeviceIdentity("BOOTSTRAP_REFRESH");
                }
                localState.set(storageService.clearState());
            }

            authenticatedUser.set(null);
            launchState.set(LaunchAuthState.AUTH_REQUIRED);
            statusMessage.set("Enter your license key to continue");
            return launchState.get();
        } catch (Exception exception) {
            authenticatedUser.set(null);
            launchState.set(LaunchAuthState.ERROR);
            statusMessage.set("Auth bootstrap failed");
            storageService.appendLog("BOOTSTRAP_ERROR|" + exception.getClass().getSimpleName());
            return launchState.get();
        }
    }

    private void heartbeatBlocking() {
        LocalAuthState persisted = localState.get();
        if (!isAuthenticated() || persisted == null || persisted.token() == null || persisted.token().isBlank()) {
            return;
        }

        try {
            DeviceIdentity identity = getOrCreateDeviceIdentity();
            String salt = ensureServerSalt();
            if (salt == null || salt.isBlank()) {
                handleHeartbeatFailure("NETWORK_ERROR");
                return;
            }

            HWIDResult hwidResult = hwidService.generate(salt);
            ValidationResult validation = validateSession(persisted, hwidResult, identity);

            if (validation.valid()) {
                onValidationSuccess(validation, persisted, hwidResult);
                return;
            }

            if (isNetworkError(validation.reason())) {
                handleHeartbeatFailure(validation.reason());
                return;
            }

            handleHardValidationFailure(validation.reason());
        } catch (Exception exception) {
            storageService.appendLog("HEARTBEAT_ERROR|" + exception.getClass().getSimpleName());
            handleHeartbeatFailure("NETWORK_ERROR");
        }
    }

    private LaunchAuthState onValidationSuccess(ValidationResult validation, LocalAuthState persisted, HWIDResult hwidResult) {
        UserData userData = validation.userData();
        if (userData == null) {
            clearAuthState("Session expired. Enter your license key.");
            launchState.set(LaunchAuthState.AUTH_REQUIRED);
            return launchState.get();
        }

        authenticatedUser.set(userData);
        cacheFeatures(userData);

        String token = validation.newToken();
        if (token == null || token.isBlank()) {
            token = persisted.token();
        }

        LocalAuthState refreshed = new LocalAuthState(
            token,
            persisted.sessionId(),
            hwidResult.hwid(),
            hwidResult.salt(),
            resolveExpiry(userData),
            System.currentTimeMillis(),
            userData.username(),
            userData.rank().name(),
            userData.keyType().name(),
            userData.features() == null ? new ArrayList<>() : new ArrayList<>(userData.features())
        );

        storageService.writeState(refreshed);
        localState.set(refreshed);
        queueExpiryWarningIfNeeded(userData);
        hardValidationFailures.set(0);
        firstHardValidationAt.set(0L);
        markAuthenticated("Authenticated successfully");
        statusMessage.set(userData.keyType() == KeyType.LIFETIME ? "Authenticated - Lifetime" : "Authenticated successfully");
        return launchState.get();
    }

    private AuthResult activateBlocking(String licenseKey) {
        try {
            if (!enforceBootstrapIntegrity()) {
                return AuthResult.error(AuthState.SERVER_ERROR, "Integrity check failed");
            }

            String trimmedKey = licenseKey == null ? "" : licenseKey.trim();
            if (trimmedKey.isBlank()) {
                launchState.set(LaunchAuthState.AUTH_REQUIRED);
                statusMessage.set("License key is required");
                return AuthResult.error(AuthState.INVALID_KEY, "License key is required");
            }

            launchState.set(LaunchAuthState.CHECKING);
            statusMessage.set("Contacting auth service...");
            ApiEnvelope<StatusData> statusEnvelope = apiClient.status().join();
            if (!statusEnvelope.success() || statusEnvelope.data() == null || statusEnvelope.data().salt() == null) {
                launchState.set(LaunchAuthState.ERROR);
                statusMessage.set("Unable to reach auth service");
                return AuthResult.error(AuthState.SERVER_ERROR, "Unable to reach auth service");
            }

            DeviceIdentity identity = getOrCreateDeviceIdentity();
            serverSalt.set(statusEnvelope.data().salt());
            challengeMode.set(isChallengeRequired(statusEnvelope.data()));
            statusMessage.set("Generating device fingerprint...");
            HWIDResult hwidResult = hwidService.generate(statusEnvelope.data().salt());
            statusMessage.set("Checking license...");
            ApiEnvelope<AuthResult> envelope = activateAgainstServer(trimmedKey, hwidResult, identity);
            AuthResult result = unwrapAuthResult(envelope);

            if (shouldRetryActivationWithFreshIdentity(result)) {
                DeviceIdentity refreshedIdentity = resetDeviceIdentity("ACTIVATE_RETRY");
                if (refreshedIdentity != null && refreshedIdentity.isUsable()) {
                    statusMessage.set("Refreshing secure device identity...");
                    envelope = activateAgainstServer(trimmedKey, hwidResult, refreshedIdentity);
                    result = unwrapAuthResult(envelope);
                }
            }

            if (result.state() == AuthState.SUCCESS && result.user() != null) {
                authenticatedUser.set(result.user());
                cacheFeatures(result.user());

                LocalAuthState persisted = new LocalAuthState(
                    result.token(),
                    result.sessionId(),
                    hwidResult.hwid(),
                    hwidResult.salt(),
                    resolveExpiry(result.user()),
                    System.currentTimeMillis(),
                    result.user().username(),
                    result.user().rank().name(),
                    result.user().keyType().name(),
                    result.user().features() == null ? new ArrayList<>() : new ArrayList<>(result.user().features())
                );

                storageService.writeState(persisted);
                localState.set(persisted);
                queueExpiryWarningIfNeeded(result.user());
                hardValidationFailures.set(0);
                firstHardValidationAt.set(0L);
                markAuthenticated("Activation successful");
                statusMessage.set(result.user().keyType() == KeyType.LIFETIME ? "Authenticated - Lifetime" : "Activation successful");
                return result;
            }

            storageService.appendLog(System.currentTimeMillis() + "|" + result.state().name() + "|" + hwidResult.hwid() + "|" + maskLicenseKey(trimmedKey));

            if (result.state() == AuthState.INVALID_KEY || result.state() == AuthState.ALREADY_REDEEMED) {
                HashMap<String, Object> payload = new HashMap<>();
                payload.put("key_attempted", maskLicenseKey(trimmedKey));
                payload.put("hwid", hwidResult.hwid());
                payload.put("ip", "");
                payload.put("timestamp", System.currentTimeMillis());
                payload.put("type", "invalid_redemption");
                payload.put("message", result.message());
                payload.put("raw", hwidResult.raw());
                apiClient.alert(payload).join();
                scheduleExit(firstNonBlank(result.message(), "Invalid license key"));
            } else if (result.state() == AuthState.HWID_MISMATCH) {
                launchState.set(LaunchAuthState.AUTH_REQUIRED);
                statusMessage.set(firstNonBlank(result.message(), "HWID mismatch - contact support"));
            } else if (result.state() == AuthState.INVALID_HWID) {
                resetDeviceIdentity("ACTIVATE_INVALID_HWID");
                launchState.set(LaunchAuthState.AUTH_REQUIRED);
                statusMessage.set(firstNonBlank(result.message(), "Device verification failed"));
            } else if (result.state() == AuthState.EXPIRED) {
                launchState.set(LaunchAuthState.AUTH_REQUIRED);
                statusMessage.set(firstNonBlank(result.message(), "Subscription expired"));
            } else if (result.state() == AuthState.BANNED) {
                scheduleExit(firstNonBlank(result.message(), "Access blocked"));
            } else {
                launchState.set(LaunchAuthState.ERROR);
                statusMessage.set(firstNonBlank(result.message(), "Activation failed"));
            }

            return result;
        } catch (Exception exception) {
            launchState.set(LaunchAuthState.ERROR);
            statusMessage.set("Activation failed");
            storageService.appendLog("ACTIVATE_ERROR|" + exception.getClass().getSimpleName());
            return AuthResult.error(AuthState.SERVER_ERROR, "Activation failed");
        }
    }

    private ValidationResult unwrapValidation(ApiEnvelope<ValidationResult> envelope) {
        if (envelope == null) {
            return ValidationResult.invalid("NO_RESPONSE");
        }
        if (envelope.data() != null) {
            return envelope.data();
        }
        return ValidationResult.invalid(firstNonBlank(envelope.code(), envelope.error(), "INVALID"));
    }

    private AuthResult unwrapAuthResult(ApiEnvelope<AuthResult> envelope) {
        if (envelope == null) {
            return AuthResult.error(AuthState.SERVER_ERROR, "Activation failed");
        }
        if (envelope.data() != null) {
            return envelope.data();
        }
        return AuthResult.error(AuthState.SERVER_ERROR, firstNonBlank(envelope.error(), "Activation failed"));
    }

    private ValidationResult validateSession(LocalAuthState persisted, HWIDResult hwidResult, DeviceIdentity identity) {
        long timestamp = System.currentTimeMillis();
        if (challengeMode.get()) {
            AuthChallengeData challenge = requestChallenge("VALIDATE", identity.deviceId());
            if (challenge == null) {
                return ValidationResult.invalid("NETWORK_ERROR");
            }

            String proof = deviceIdentityService.signValidationProof(
                identity,
                persisted.token(),
                hwidResult.hwid(),
                timestamp,
                challenge.challengeId(),
                challenge.challenge()
            );
            return unwrapValidation(
                apiClient.validate(
                    persisted.token(),
                    hwidResult.hwid(),
                    identity.deviceId(),
                    challenge.challengeId(),
                    challenge.challenge(),
                    proof,
                    timestamp
                ).join()
            );
        }

        String proof = deviceIdentityService.signValidationProof(identity, persisted.token(), hwidResult.hwid(), timestamp);
        return unwrapValidation(apiClient.validate(persisted.token(), hwidResult.hwid(), identity.deviceId(), proof, timestamp).join());
    }

    private ApiEnvelope<AuthResult> activateAgainstServer(String trimmedKey, HWIDResult hwidResult, DeviceIdentity identity) {
        long timestamp = System.currentTimeMillis();
        if (challengeMode.get()) {
            AuthChallengeData challenge = requestChallenge("ACTIVATE", identity.deviceId());
            if (challenge == null) {
                return new ApiEnvelope<>(false, null, "Unable to reach auth service", "NETWORK_ERROR", System.currentTimeMillis());
            }

            String proof = deviceIdentityService.signActivationProof(
                identity,
                trimmedKey,
                hwidResult.hwid(),
                timestamp,
                challenge.challengeId(),
                challenge.challenge()
            );
            return apiClient.activate(
                trimmedKey,
                hwidResult.hwid(),
                identity.deviceId(),
                identity.publicKey(),
                challenge.challengeId(),
                challenge.challenge(),
                proof,
                timestamp
            ).join();
        }

        String proof = deviceIdentityService.signActivationProof(identity, trimmedKey, hwidResult.hwid(), timestamp);
        return apiClient.activate(
            trimmedKey,
            hwidResult.hwid(),
            identity.deviceId(),
            identity.publicKey(),
            proof,
            timestamp
        ).join();
    }

    private AuthChallengeData requestChallenge(String action, String deviceId) {
        try {
            ApiEnvelope<AuthChallengeData> envelope = apiClient.requestChallenge(action, deviceId).join();
            if (envelope != null && envelope.success() && envelope.data() != null
                && envelope.data().challengeId() != null && !envelope.data().challengeId().isBlank()
                && envelope.data().challenge() != null && !envelope.data().challenge().isBlank()) {
                return envelope.data();
            }
        } catch (Exception exception) {
            storageService.appendLog("CHALLENGE_ERROR|" + exception.getClass().getSimpleName());
        }
        return null;
    }

    private boolean isChallengeRequired(StatusData statusData) {
        return statusData != null && Boolean.TRUE.equals(statusData.challengeRequired());
    }

    private void queueExpiryWarningIfNeeded(UserData userData) {
        if (userData == null || userData.keyType() == KeyType.LIFETIME || userData.expiry() == null) {
            warningPending.set(false);
            return;
        }

        long now = System.currentTimeMillis();
        long remaining = userData.expiry() - now;
        if (remaining <= 0L) {
            launchState.set(LaunchAuthState.AUTH_REQUIRED);
            statusMessage.set("Subscription expired");
            warningPending.set(false);
            return;
        }

        if (remaining <= EXPIRY_WARNING_WINDOW_MS) {
            long daysLeft = Math.max(1L, (long) Math.ceil(remaining / 86_400_000.0D));
            warningTitle.set("Subscription Expiring Soon");
            warningMessage.set("Your monthly access expires in " + daysLeft + " day" + (daysLeft == 1 ? "" : "s") + ".");
            warningPending.set(true);
        } else {
            warningPending.set(false);
        }
    }

    private void cacheFeatures(UserData userData) {
        synchronized (unlockedFeatures) {
            unlockedFeatures.clear();
            if (userData != null && userData.features() != null) {
                for (String feature : userData.features()) {
                    if (feature != null && !feature.isBlank()) {
                        unlockedFeatures.add(feature.toLowerCase(Locale.ROOT));
                    }
                }
            }
        }
    }

    private void scheduleExit(String message) {
        launchState.set(LaunchAuthState.EXITING);
        statusMessage.set(message);
        exitScheduled.set(true);
        exitAtMillis.set(System.currentTimeMillis() + 3000L);
    }

    private DeviceIdentity getOrCreateDeviceIdentity() {
        DeviceIdentity current = deviceIdentity.get();
        if (deviceIdentityService.isUsable(current)) {
            return current;
        }

        DeviceIdentity loaded = deviceIdentityService.loadOrCreateIdentity();
        deviceIdentity.set(loaded);
        return loaded;
    }

    private void markAuthenticated(String defaultMessage) {
        lastSuccessfulValidationAt.set(System.currentTimeMillis());
        nextHeartbeatAt.set(System.currentTimeMillis() + HEARTBEAT_INTERVAL_MS);
        launchState.set(LaunchAuthState.AUTHENTICATED);
        if (statusMessage.get() == null || statusMessage.get().isBlank()) {
            statusMessage.set(defaultMessage);
        }
    }

    private void clearAuthState(String message) {
        authenticatedUser.set(null);
        localState.set(storageService.clearState());
        synchronized (unlockedFeatures) {
            unlockedFeatures.clear();
        }
        warningPending.set(false);
        nextHeartbeatAt.set(0L);
        lastSuccessfulValidationAt.set(0L);
        hardValidationFailures.set(0);
        firstHardValidationAt.set(0L);
        statusMessage.set(message);
    }

    private String ensureServerSalt() {
        String current = serverSalt.get();
        if (current != null && !current.isBlank()) {
            return current;
        }

        ApiEnvelope<StatusData> statusEnvelope = apiClient.status().join();
        if (!statusEnvelope.success() || statusEnvelope.data() == null || statusEnvelope.data().salt() == null) {
            return "";
        }

        serverSalt.set(statusEnvelope.data().salt());
        challengeMode.set(isChallengeRequired(statusEnvelope.data()));
        return serverSalt.get();
    }

    private void handleHeartbeatFailure(String reason) {
        long now = System.currentTimeMillis();
        if (lastSuccessfulValidationAt.get() <= 0L) {
            lastSuccessfulValidationAt.set(now);
        }

        if (now - lastSuccessfulValidationAt.get() >= HEARTBEAT_GRACE_MS) {
            clearAuthState("Session heartbeat lost. Re-authenticate.");
            launchState.set(LaunchAuthState.AUTH_REQUIRED);
            return;
        }

        statusMessage.set(isNetworkError(reason) ? "Revalidating session..." : "Session check failed");
        nextHeartbeatAt.set(now + HEARTBEAT_RETRY_MS);
    }

    private void handleHardValidationFailure(String reason) {
        String normalized = reason == null ? "" : reason.toUpperCase(Locale.ROOT);
        if (normalized.contains("BANNED")) {
            scheduleExit("Access blocked");
            return;
        }
        if (normalized.contains("EXPIRED")) {
            clearAuthState("Subscription expired");
            launchState.set(LaunchAuthState.AUTH_REQUIRED);
            return;
        }

        if (shouldRefreshDeviceIdentity(reason)) {
            resetDeviceIdentity("HARD_FAILURE_REFRESH");
        }

        long now = System.currentTimeMillis();
        if (firstHardValidationAt.get() <= 0L) {
            firstHardValidationAt.set(now);
        }

        int failures = hardValidationFailures.incrementAndGet();
        if (failures < MAX_HARD_VALIDATION_FAILURES || now - firstHardValidationAt.get() < HARD_VALIDATION_GRACE_MS) {
            statusMessage.set(resolveRetryMessage(reason));
            nextHeartbeatAt.set(now + HEARTBEAT_RETRY_MS);
            return;
        }

        clearAuthState(resolveFailureMessage(reason));
        launchState.set(LaunchAuthState.AUTH_REQUIRED);
    }

    private String resolveRetryMessage(String reason) {
        if (reason == null || reason.isBlank()) {
            return "Rechecking secure session...";
        }

        String normalized = reason.toUpperCase(Locale.ROOT);
        if (normalized.contains("HWID") || normalized.contains("DEVICE")) {
            return "Rechecking device session...";
        }
        if (normalized.contains("TOKEN")) {
            return "Refreshing secure session...";
        }
        return "Rechecking secure session...";
    }

    private String resolveFailureMessage(String reason) {
        if (reason == null || reason.isBlank()) {
            return "Session expired. Enter your license key.";
        }

        String normalized = reason.toUpperCase(Locale.ROOT);
        if (normalized.contains("HWID") || normalized.contains("DEVICE")) {
            return "Device verification changed. Enter your license key.";
        }
        if (normalized.contains("EXPIRED") || normalized.contains("SESSION")) {
            return "Session expired. Enter your license key.";
        }
        if (normalized.contains("TOKEN")) {
            return "Session changed. Re-authenticate to continue.";
        }
        return "Session expired. Enter your license key.";
    }

    private boolean isNetworkError(String reason) {
        if (reason == null) {
            return false;
        }

        String normalized = reason.toUpperCase(Locale.ROOT);
        return normalized.contains("NETWORK")
            || normalized.contains("UNABLE TO REACH AUTH SERVICE")
            || normalized.contains("NO_RESPONSE")
            || normalized.contains("RATE_LIMIT");
    }

    private Long resolveExpiry(UserData userData) {
        if (userData == null || userData.keyType() == KeyType.LIFETIME) {
            return null;
        }
        return userData.expiry();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    private String sanitizeStatusMessage(String message) {
        if (message == null || message.isBlank()) {
            return "";
        }

        String normalized = message.toLowerCase(Locale.ROOT);
        if (normalized.contains("127.0.0.1")
            || normalized.contains("localhost")
            || normalized.contains("http://")
            || normalized.contains("https://")
            || normalized.matches(".*\\b\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d+)?\\b.*")) {
            return "Unable to reach auth service";
        }

        return message;
    }

    private boolean shouldRetryActivationWithFreshIdentity(AuthResult result) {
        if (result == null || result.state() != AuthState.INVALID_HWID) {
            return false;
        }

        String normalized = result.message() == null ? "" : result.message().toUpperCase(Locale.ROOT);
        return normalized.contains("DEVICE")
            || normalized.contains("VERIFY")
            || normalized.contains("CHALLENGE")
            || normalized.isBlank();
    }

    private boolean shouldRefreshDeviceIdentity(String reason) {
        if (reason == null || reason.isBlank()) {
            return false;
        }

        String normalized = reason.toUpperCase(Locale.ROOT);
        return normalized.contains("DEVICE")
            || normalized.contains("PROOF")
            || normalized.contains("CHALLENGE")
            || normalized.contains("INVALID_HWID");
    }

    private DeviceIdentity resetDeviceIdentity(String auditTag) {
        storageService.clearDeviceIdentity();
        deviceIdentity.set(null);
        storageService.appendLog(auditTag + "|" + System.currentTimeMillis());
        return getOrCreateDeviceIdentity();
    }

    private String maskLicenseKey(String key) {
        if (key == null || key.isBlank()) {
            return "unknown";
        }

        String trimmed = key.trim();
        if (trimmed.length() <= 6) {
            return "***" + trimmed.substring(Math.max(0, trimmed.length() - 2));
        }
        return trimmed.substring(0, 4) + "-****-" + trimmed.substring(trimmed.length() - 4);
    }

    private boolean enforceBootstrapIntegrity() {
        B.S snapshot = deviceIdentityService.inspectBootstrapIntegrity();
        if (!snapshot.b()) {
            storageService.appendLog("INTEGRITY_NATIVE_UNAVAILABLE|" + B.l());
            return true;
        }

        if (snapshot.b() && snapshot.e()) {
            storageService.appendLog("INTEGRITY_BLOCK|" + snapshot.c());
            launchState.set(LaunchAuthState.EXITING);
            statusMessage.set("Integrity check failed");
            scheduleExit("Integrity check failed");
            return false;
        }

        if (snapshot.b() && snapshot.f()) {
            storageService.appendLog("INTEGRITY_SOFT|" + snapshot.c());
        }

        return true;
    }
}
