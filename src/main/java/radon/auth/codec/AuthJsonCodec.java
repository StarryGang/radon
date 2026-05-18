package radon.auth.codec;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import radon.auth.model.ApiEnvelope;
import radon.auth.model.AuthChallengeData;
import radon.auth.model.AuthResult;
import radon.auth.model.AuthState;
import radon.auth.model.DeviceIdentity;
import radon.auth.model.HWIDResult;
import radon.auth.model.KeyType;
import radon.auth.model.LocalAuthState;
import radon.auth.model.Rank;
import radon.auth.model.StatusData;
import radon.auth.model.UserData;
import radon.auth.model.ValidationResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AuthJsonCodec {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    public String toJson(JsonObject payload) {
        return GSON.toJson(payload);
    }

    public String toJson(LocalAuthState state) {
        JsonObject root = new JsonObject();
        addString(root, "token", state.token());
        addString(root, "sessionId", state.sessionId());
        addString(root, "encryptedHwid", state.encryptedHwid());
        addString(root, "salt", state.salt());
        addLong(root, "expiry", state.expiry());
        root.addProperty("lastValidatedAt", state.lastValidatedAt());
        addString(root, "username", state.username());
        addString(root, "rank", state.rank());
        addString(root, "keyType", state.keyType());
        root.add("features", toJsonArray(state.features()));
        return GSON.toJson(root);
    }

    public String toJson(DeviceIdentity identity) {
        JsonObject root = new JsonObject();
        addString(root, "deviceId", identity.deviceId());
        addString(root, "publicKey", identity.publicKey());
        addString(root, "privateKey", identity.privateKey());
        root.addProperty("createdAt", identity.createdAt());
        return GSON.toJson(root);
    }

    public String toJson(List<String> entries) {
        return GSON.toJson(toJsonArray(entries));
    }

    public LocalAuthState parseLocalAuthState(String body) {
        JsonObject root = parseObject(body);
        return new LocalAuthState(
            getString(root, "token"),
            getString(root, "sessionId"),
            getString(root, "encryptedHwid"),
            getString(root, "salt"),
            getNullableLong(root, "expiry"),
            getLong(root, "lastValidatedAt", 0L),
            getString(root, "username"),
            getString(root, "rank"),
            getString(root, "keyType"),
            getStringList(root.get("features"))
        );
    }

    public DeviceIdentity parseDeviceIdentity(String body) {
        JsonObject root = parseObject(body);
        return new DeviceIdentity(
            getString(root, "deviceId"),
            getString(root, "publicKey"),
            getString(root, "privateKey"),
            getLong(root, "createdAt", 0L)
        );
    }

    public List<String> parseLogList(String body) {
        JsonElement root = JsonParser.parseString(body == null ? "[]" : body);
        return getStringList(root);
    }

    public ApiEnvelope<StatusData> parseStatusEnvelope(String body) {
        return parseEnvelope(body, this::parseStatusData);
    }

    public ApiEnvelope<AuthResult> parseAuthResultEnvelope(String body) {
        return parseEnvelope(body, this::parseAuthResult);
    }

    public ApiEnvelope<ValidationResult> parseValidationEnvelope(String body) {
        return parseEnvelope(body, this::parseValidationResult);
    }

    public ApiEnvelope<AuthChallengeData> parseChallengeEnvelope(String body) {
        return parseEnvelope(body, this::parseChallengeData);
    }

    public ApiEnvelope<JsonObject> parseJsonEnvelope(String body) {
        return parseEnvelope(body, element -> element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject());
    }

    private <T> ApiEnvelope<T> parseEnvelope(String body, Parser<T> parser) {
        try {
            JsonObject root = parseObject(body);
            T data = null;
            if (root.has("data") && !root.get("data").isJsonNull()) {
                data = parser.parse(root.get("data"));
            }
            return new ApiEnvelope<>(
                getBoolean(root, "success", false),
                data,
                getString(root, "error"),
                getString(root, "code"),
                getLong(root, "timestamp", System.currentTimeMillis())
            );
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to parse API response: " + body, exception);
        }
    }

    private StatusData parseStatusData(JsonElement element) {
        JsonObject root = asObject(element);
        return new StatusData(
            getString(root, "salt"),
            getString(root, "environment"),
            getInt(root, "activeSessionCount", 0),
            getNullableInt(root, "protocolVersion"),
            getNullableBoolean(root, "challengeRequired")
        );
    }

    private AuthChallengeData parseChallengeData(JsonElement element) {
        JsonObject root = asObject(element);
        return new AuthChallengeData(
            getString(root, "challengeId"),
            getString(root, "challenge"),
            getLong(root, "expiresAt", 0L)
        );
    }

    private AuthResult parseAuthResult(JsonElement element) {
        JsonObject root = asObject(element);
        return new AuthResult(
            parseAuthState(getString(root, "state")),
            root.has("user") && root.get("user").isJsonObject() ? parseUserData(root.get("user")) : null,
            getString(root, "token"),
            getString(root, "message"),
            getNullableLong(root, "expiry"),
            getString(root, "sessionId")
        );
    }

    private ValidationResult parseValidationResult(JsonElement element) {
        JsonObject root = asObject(element);
        return new ValidationResult(
            getBoolean(root, "valid", false),
            root.has("userData") && root.get("userData").isJsonObject() ? parseUserData(root.get("userData")) : null,
            getString(root, "newToken"),
            getString(root, "reason")
        );
    }

    private UserData parseUserData(JsonElement element) {
        JsonObject root = asObject(element);
        return new UserData(
            getString(root, "username"),
            Rank.fromString(getString(root, "rank")),
            KeyType.fromString(getString(root, "keyType")),
            getString(root, "hwid"),
            getNullableLong(root, "expiry"),
            getString(root, "discordId"),
            getInt(root, "loginCount", 0),
            getLong(root, "lastLogin", 0L),
            getStringList(root.get("features"))
        );
    }

    private AuthState parseAuthState(String value) {
        if (value == null || value.isBlank()) {
            return AuthState.SERVER_ERROR;
        }

        try {
            return AuthState.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return AuthState.SERVER_ERROR;
        }
    }

    private JsonObject parseObject(String body) {
        JsonElement element = JsonParser.parseString(body == null || body.isBlank() ? "{}" : body);
        return asObject(element);
    }

    private JsonObject asObject(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            throw new JsonParseException("Expected JSON object");
        }
        return element.getAsJsonObject();
    }

    private JsonArray toJsonArray(List<String> values) {
        JsonArray array = new JsonArray();
        if (values == null) {
            return array;
        }

        for (String value : values) {
            if (value == null) {
                array.add((String) null);
            } else {
                array.add(value);
            }
        }
        return array;
    }

    private List<String> getStringList(JsonElement element) {
        List<String> values = new ArrayList<>();
        if (element == null || element.isJsonNull() || !element.isJsonArray()) {
            return values;
        }

        for (JsonElement entry : element.getAsJsonArray()) {
            if (entry != null && !entry.isJsonNull()) {
                values.add(entry.getAsString());
            }
        }
        return values;
    }

    private void addString(JsonObject root, String key, String value) {
        if (value == null) {
            root.add(key, null);
        } else {
            root.addProperty(key, value);
        }
    }

    private void addLong(JsonObject root, String key, Long value) {
        if (value == null) {
            root.add(key, null);
        } else {
            root.addProperty(key, value);
        }
    }

    private String getString(JsonObject root, String key) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return null;
        }
        return root.get(key).getAsString();
    }

    private long getLong(JsonObject root, String key, long fallback) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return root.get(key).getAsLong();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private Long getNullableLong(JsonObject root, String key) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return null;
        }
        try {
            return root.get(key).getAsLong();
        } catch (Exception ignored) {
            return null;
        }
    }

    private int getInt(JsonObject root, String key, int fallback) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return root.get(key).getAsInt();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private Integer getNullableInt(JsonObject root, String key) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return null;
        }
        try {
            return root.get(key).getAsInt();
        } catch (Exception ignored) {
            return null;
        }
    }

    private Boolean getNullableBoolean(JsonObject root, String key) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return null;
        }
        try {
            return root.get(key).getAsBoolean();
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean getBoolean(JsonObject root, String key, boolean fallback) {
        if (!root.has(key) || root.get(key).isJsonNull()) {
            return fallback;
        }
        try {
            return root.get(key).getAsBoolean();
        } catch (Exception ignored) {
            return fallback;
        }
    }

    @FunctionalInterface
    private interface Parser<T> {
        T parse(JsonElement element);
    }
}
