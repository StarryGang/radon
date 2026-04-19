package radon.auth.network;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import radon.auth.model.ApiEnvelope;
import radon.auth.model.AuthChallengeData;
import radon.auth.model.AuthResult;
import radon.auth.model.StatusData;
import radon.auth.model.ValidationResult;

import java.io.IOException;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class AuthApiClient {
    private static final Gson GSON = new Gson();
    private static final String NETWORK_ERROR_MESSAGE = "Unable to reach auth service";
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build();
    private final String apiBaseUrl;

    public AuthApiClient(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl.endsWith("/") ? apiBaseUrl.substring(0, apiBaseUrl.length() - 1) : apiBaseUrl;
    }

    public CompletableFuture<ApiEnvelope<ValidationResult>> validate(String token, String hwid, String deviceId,
                                                                     String proof, long timestamp) {
        return post("/auth/validate", Map.of(
            "token", token == null ? "" : token,
            "hwid", hwid,
            "deviceId", deviceId,
            "proof", proof,
            "timestamp", timestamp
        ), new TypeToken<ApiEnvelope<ValidationResult>>() {}.getType());
    }

    public CompletableFuture<ApiEnvelope<ValidationResult>> validate(String token, String hwid, String deviceId,
                                                                     String challengeId, String challenge,
                                                                     String proof, long timestamp) {
        return post("/auth/validate", Map.of(
            "token", token == null ? "" : token,
            "hwid", hwid,
            "deviceId", deviceId,
            "challengeId", challengeId,
            "challenge", challenge,
            "proof", proof,
            "timestamp", timestamp
        ), new TypeToken<ApiEnvelope<ValidationResult>>() {}.getType());
    }

    public CompletableFuture<ApiEnvelope<AuthResult>> activate(String key, String hwid, String deviceId,
                                                               String devicePublicKey, String proof, long timestamp) {
        return post("/auth/activate", Map.of(
            "key", key,
            "hwid", hwid,
            "deviceId", deviceId,
            "devicePublicKey", devicePublicKey,
            "proof", proof,
            "timestamp", timestamp
        ), new TypeToken<ApiEnvelope<AuthResult>>() {}.getType());
    }

    public CompletableFuture<ApiEnvelope<AuthResult>> activate(String key, String hwid, String deviceId,
                                                               String devicePublicKey, String challengeId,
                                                               String challenge, String proof, long timestamp) {
        return post("/auth/activate", Map.of(
            "key", key,
            "hwid", hwid,
            "deviceId", deviceId,
            "devicePublicKey", devicePublicKey,
            "challengeId", challengeId,
            "challenge", challenge,
            "proof", proof,
            "timestamp", timestamp
        ), new TypeToken<ApiEnvelope<AuthResult>>() {}.getType());
    }

    public CompletableFuture<ApiEnvelope<AuthChallengeData>> requestChallenge(String action, String deviceId) {
        return post("/auth/challenge", Map.of(
            "action", action,
            "deviceId", deviceId
        ), new TypeToken<ApiEnvelope<AuthChallengeData>>() {}.getType());
    }

    public CompletableFuture<ApiEnvelope<JsonObject>> alert(Map<String, Object> payload) {
        return post("/auth/alert", payload, new TypeToken<ApiEnvelope<JsonObject>>() {}.getType());
    }

    public CompletableFuture<ApiEnvelope<StatusData>> status() {
        HttpRequest request = HttpRequest.newBuilder()
            .GET()
            .uri(URI.create(apiBaseUrl + "/auth/status"))
            .header("Accept", "application/json")
            .timeout(Duration.ofSeconds(8))
            .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return CompletableFuture.completedFuture(parse(response.body(), new TypeToken<ApiEnvelope<StatusData>>() {}.getType()));
        } catch (Exception exception) {
            return CompletableFuture.completedFuture(new ApiEnvelope<>(false, null, NETWORK_ERROR_MESSAGE, "NETWORK_ERROR", System.currentTimeMillis()));
        }
    }

    private <T> CompletableFuture<T> post(String path, Object payload, Type type) {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(apiBaseUrl + path))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .timeout(Duration.ofSeconds(12))
            .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload)))
            .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            return CompletableFuture.completedFuture(parse(response.body(), type));
        } catch (Exception exception) {
            return CompletableFuture.completedFuture(networkFallback(type, exception));
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T networkFallback(Type type, Throwable throwable) {
        String message = NETWORK_ERROR_MESSAGE;

        if (type.getTypeName().contains("AuthResult")) {
            return (T) new ApiEnvelope<>(false, AuthResult.error(radon.auth.model.AuthState.SERVER_ERROR, message), message, "NETWORK_ERROR", System.currentTimeMillis());
        }
        if (type.getTypeName().contains("ValidationResult")) {
            return (T) new ApiEnvelope<>(false, ValidationResult.invalid(message), message, "NETWORK_ERROR", System.currentTimeMillis());
        }
        return (T) new ApiEnvelope<>(false, null, message, "NETWORK_ERROR", System.currentTimeMillis());
    }

    private <T> T parse(String body, Type type) {
        try {
            T parsed = GSON.fromJson(body, type);
            if (parsed == null) {
                throw new IOException("Empty API response");
            }
            return parsed;
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to parse API response: " + body, exception);
        }
    }
}

