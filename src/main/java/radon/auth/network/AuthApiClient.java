package radon.auth.network;

import com.google.gson.JsonObject;
import radon.auth.codec.AuthJsonCodec;
import radon.auth.model.ApiEnvelope;
import radon.auth.model.AuthChallengeData;
import radon.auth.model.AuthResult;
import radon.auth.model.StatusData;
import radon.auth.model.ValidationResult;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

public final class AuthApiClient {
    private static final String NETWORK_ERROR_MESSAGE = "Unable to reach auth service";
    private final AuthJsonCodec codec = new AuthJsonCodec();
    private final HttpClient httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build();
    private final String apiBaseUrl;

    public AuthApiClient(String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl.endsWith("/") ? apiBaseUrl.substring(0, apiBaseUrl.length() - 1) : apiBaseUrl;
    }

    public CompletableFuture<ApiEnvelope<ValidationResult>> validate(String token, String hwid, String deviceId,
                                                                     String proof, long timestamp) {
        JsonObject payload = new JsonObject();
        payload.addProperty("token", token == null ? "" : token);
        payload.addProperty("hwid", hwid);
        payload.addProperty("deviceId", deviceId);
        payload.addProperty("proof", proof);
        payload.addProperty("timestamp", timestamp);
        return postValidation("/auth/validate", payload);
    }

    public CompletableFuture<ApiEnvelope<ValidationResult>> validate(String token, String hwid, String deviceId,
                                                                     String challengeId, String challenge,
                                                                     String proof, long timestamp) {
        JsonObject payload = new JsonObject();
        payload.addProperty("token", token == null ? "" : token);
        payload.addProperty("hwid", hwid);
        payload.addProperty("deviceId", deviceId);
        payload.addProperty("challengeId", challengeId);
        payload.addProperty("challenge", challenge);
        payload.addProperty("proof", proof);
        payload.addProperty("timestamp", timestamp);
        return postValidation("/auth/validate", payload);
    }

    public CompletableFuture<ApiEnvelope<AuthResult>> activate(String key, String hwid, String deviceId,
                                                               String devicePublicKey, String proof, long timestamp) {
        JsonObject payload = new JsonObject();
        payload.addProperty("key", key);
        payload.addProperty("hwid", hwid);
        payload.addProperty("deviceId", deviceId);
        payload.addProperty("devicePublicKey", devicePublicKey);
        payload.addProperty("proof", proof);
        payload.addProperty("timestamp", timestamp);
        return postAuthResult("/auth/activate", payload);
    }

    public CompletableFuture<ApiEnvelope<AuthResult>> activate(String key, String hwid, String deviceId,
                                                               String devicePublicKey, String challengeId,
                                                               String challenge, String proof, long timestamp) {
        JsonObject payload = new JsonObject();
        payload.addProperty("key", key);
        payload.addProperty("hwid", hwid);
        payload.addProperty("deviceId", deviceId);
        payload.addProperty("devicePublicKey", devicePublicKey);
        payload.addProperty("challengeId", challengeId);
        payload.addProperty("challenge", challenge);
        payload.addProperty("proof", proof);
        payload.addProperty("timestamp", timestamp);
        return postAuthResult("/auth/activate", payload);
    }

    public CompletableFuture<ApiEnvelope<AuthChallengeData>> requestChallenge(String action, String deviceId) {
        JsonObject payload = new JsonObject();
        payload.addProperty("action", action);
        payload.addProperty("deviceId", deviceId);
        return postChallenge("/auth/challenge", payload);
    }

    public CompletableFuture<ApiEnvelope<JsonObject>> alert(java.util.Map<String, Object> payload) {
        JsonObject root = new JsonObject();
        for (java.util.Map.Entry<String, Object> entry : payload.entrySet()) {
            Object value = entry.getValue();
            if (value == null) {
                root.add(entry.getKey(), null);
            } else if (value instanceof Number number) {
                root.addProperty(entry.getKey(), number);
            } else if (value instanceof Boolean flag) {
                root.addProperty(entry.getKey(), flag);
            } else {
                root.addProperty(entry.getKey(), String.valueOf(value));
            }
        }
        return postJson("/auth/alert", root);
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
            return CompletableFuture.completedFuture(codec.parseStatusEnvelope(response.body()));
        } catch (Exception exception) {
            return CompletableFuture.completedFuture(new ApiEnvelope<>(false, null, NETWORK_ERROR_MESSAGE, "NETWORK_ERROR", System.currentTimeMillis()));
        }
    }

    private CompletableFuture<ApiEnvelope<ValidationResult>> postValidation(String path, JsonObject payload) {
        try {
            return CompletableFuture.completedFuture(codec.parseValidationEnvelope(post(path, payload)));
        } catch (Exception exception) {
            return CompletableFuture.completedFuture(new ApiEnvelope<>(false, ValidationResult.invalid(NETWORK_ERROR_MESSAGE), NETWORK_ERROR_MESSAGE, "NETWORK_ERROR", System.currentTimeMillis()));
        }
    }

    private CompletableFuture<ApiEnvelope<AuthResult>> postAuthResult(String path, JsonObject payload) {
        try {
            return CompletableFuture.completedFuture(codec.parseAuthResultEnvelope(post(path, payload)));
        } catch (Exception exception) {
            return CompletableFuture.completedFuture(new ApiEnvelope<>(false, AuthResult.error(radon.auth.model.AuthState.SERVER_ERROR, NETWORK_ERROR_MESSAGE), NETWORK_ERROR_MESSAGE, "NETWORK_ERROR", System.currentTimeMillis()));
        }
    }

    private CompletableFuture<ApiEnvelope<AuthChallengeData>> postChallenge(String path, JsonObject payload) {
        try {
            return CompletableFuture.completedFuture(codec.parseChallengeEnvelope(post(path, payload)));
        } catch (Exception exception) {
            return CompletableFuture.completedFuture(new ApiEnvelope<>(false, null, NETWORK_ERROR_MESSAGE, "NETWORK_ERROR", System.currentTimeMillis()));
        }
    }

    private CompletableFuture<ApiEnvelope<JsonObject>> postJson(String path, JsonObject payload) {
        try {
            return CompletableFuture.completedFuture(codec.parseJsonEnvelope(post(path, payload)));
        } catch (Exception exception) {
            return CompletableFuture.completedFuture(new ApiEnvelope<>(false, null, NETWORK_ERROR_MESSAGE, "NETWORK_ERROR", System.currentTimeMillis()));
        }
    }

    private String post(String path, JsonObject payload) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(apiBaseUrl + path))
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .timeout(Duration.ofSeconds(12))
            .POST(HttpRequest.BodyPublishers.ofString(codec.toJson(payload)))
            .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.body() == null || response.body().isBlank()) {
            throw new IOException("Empty API response");
        }
        return response.body();
    }
}

