const std = @import("std");
const crypto = std.crypto;
const Ed25519 = crypto.sign.Ed25519;

const c = @cImport({
    @cDefine("WIN32_LEAN_AND_MEAN", "1");
    @cInclude("jni.h");
    @cInclude("windows.h");
    @cInclude("wincrypt.h");
    @cInclude("bcrypt.h");
});

const allocator = std.heap.c_allocator;
const base64_encoder = std.base64.standard.Encoder;
const base64_decoder = std.base64.standard.Decoder;

const FLAG_DEBUGGER: c.jint = 1;
const FLAG_REMOTE_DEBUGGER: c.jint = 1 << 1;
const FLAG_DEBUG_ARGUMENTS: c.jint = 1 << 2;
const FLAG_JAVA_AGENT: c.jint = 1 << 3;
const FLAG_SUSPICIOUS_MODULE: c.jint = 1 << 4;
const ed25519_spki_prefix = [_]u8{ 0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00 };

fn throwIllegalState(env: *c.JNIEnv, message: []const u8) void {
    const class_name = "java/lang/IllegalStateException";
    const clazz = env.*.*.FindClass.? (env, class_name.ptr);
    if (clazz == null) {
        return;
    }

    const z_message = allocator.dupeZ(u8, message) catch return;
    defer allocator.free(z_message);
    _ = env.*.*.ThrowNew.? (env, clazz, z_message.ptr);
}

fn newJString(env: *c.JNIEnv, value: []const u8) c.jstring {
    const z_value = allocator.dupeZ(u8, value) catch {
        throwIllegalState(env, "Failed to allocate JNI string");
        return null;
    };
    defer allocator.free(z_value);
    return env.*.*.NewStringUTF.? (env, z_value.ptr);
}

fn jStringToOwned(env: *c.JNIEnv, value: c.jstring) ![]u8 {
    if (value == null) {
        return allocator.dupe(u8, "");
    }

    const chars = env.*.*.GetStringUTFChars.? (env, value, null);
    if (chars == null) {
        return error.InvalidString;
    }
    defer env.*.*.ReleaseStringUTFChars.? (env, value, chars);
    return allocator.dupe(u8, std.mem.span(chars));
}

fn trimAscii(value: []const u8) []const u8 {
    return std.mem.trim(u8, value, " \t\r\n");
}

fn lowerAlloc(value: []const u8) ![]u8 {
    const out = try allocator.dupe(u8, value);
    for (out) |*char| {
        char.* = std.ascii.toLower(char.*);
    }
    return out;
}

fn encodeBase64(data: []const u8) ![]u8 {
    const size = base64_encoder.calcSize(data.len);
    const out = try allocator.alloc(u8, size);
    _ = base64_encoder.encode(out, data);
    return out;
}

fn decodeBase64(value: []const u8) ![]u8 {
    const upper = try base64_decoder.calcSizeUpperBound(value.len);
    var out = try allocator.alloc(u8, upper);
    errdefer allocator.free(out);
    try base64_decoder.decode(out, value);
    const exact = try base64_decoder.calcSizeForSlice(value);
    return out[0..exact];
}

fn encodeEd25519Spki(raw_public_key: []const u8) ![]u8 {
    if (raw_public_key.len != 32) {
        return error.InvalidPublicKeyLength;
    }

    const encoded = try allocator.alloc(u8, ed25519_spki_prefix.len + raw_public_key.len);
    @memcpy(encoded[0..ed25519_spki_prefix.len], &ed25519_spki_prefix);
    @memcpy(encoded[ed25519_spki_prefix.len..], raw_public_key);
    return encoded;
}

fn uuidV4() ![]u8 {
    var bytes: [16]u8 = undefined;
    try fillSecureRandom(&bytes);
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;

    const p1 = std.fmt.bytesToHex(bytes[0..4], .lower);
    const p2 = std.fmt.bytesToHex(bytes[4..6], .lower);
    const p3 = std.fmt.bytesToHex(bytes[6..8], .lower);
    const p4 = std.fmt.bytesToHex(bytes[8..10], .lower);
    const p5 = std.fmt.bytesToHex(bytes[10..16], .lower);

    return std.fmt.allocPrint(allocator,
        "{s}-{s}-{s}-{s}-{s}",
        .{
            &p1,
            &p2,
            &p3,
            &p4,
            &p5,
        },
    );
}

fn fillSecureRandom(buffer: []u8) !void {
    const status = c.BCryptGenRandom(
        null,
        @ptrCast(buffer.ptr),
        @as(c.ULONG, @intCast(buffer.len)),
        c.BCRYPT_USE_SYSTEM_PREFERRED_RNG,
    );
    if (status != 0) {
        return error.RandomUnavailable;
    }
}

fn protectBytes(bytes: []const u8) ![]u8 {
    var input_blob = c.DATA_BLOB{
        .cbData = @as(c.DWORD, @intCast(bytes.len)),
        .pbData = @constCast(@ptrCast(bytes.ptr)),
    };
    var output_blob: c.DATA_BLOB = undefined;
    if (c.CryptProtectData(&input_blob, null, null, null, null, c.CRYPTPROTECT_UI_FORBIDDEN, &output_blob) == 0) {
        return error.CryptProtectFailed;
    }
    defer _ = c.LocalFree(output_blob.pbData);

    const out_ptr: [*]u8 = @ptrCast(output_blob.pbData);
    return allocator.dupe(u8, out_ptr[0..output_blob.cbData]);
}

fn unprotectBytes(bytes: []const u8) ![]u8 {
    var input_blob = c.DATA_BLOB{
        .cbData = @as(c.DWORD, @intCast(bytes.len)),
        .pbData = @constCast(@ptrCast(bytes.ptr)),
    };
    var output_blob: c.DATA_BLOB = undefined;
    if (c.CryptUnprotectData(&input_blob, null, null, null, null, c.CRYPTPROTECT_UI_FORBIDDEN, &output_blob) == 0) {
        return error.CryptUnprotectFailed;
    }
    defer _ = c.LocalFree(output_blob.pbData);

    const out_ptr: [*]u8 = @ptrCast(output_blob.pbData);
    return allocator.dupe(u8, out_ptr[0..output_blob.cbData]);
}

fn buildPayload(action: []const u8, device_id: []const u8, binding_value: []const u8, hwid: []const u8, timestamp: i64, challenge_id: []const u8, challenge: []const u8) ![]u8 {
    const normalized_action = trimAscii(action);
    const normalized_device = trimAscii(device_id);
    const normalized_binding = trimAscii(binding_value);
    const normalized_hwid = trimAscii(hwid);
    const normalized_challenge_id = trimAscii(challenge_id);
    const normalized_challenge = trimAscii(challenge);
    const lower_hwid = try lowerAlloc(normalized_hwid);
    defer allocator.free(lower_hwid);

    return std.fmt.allocPrint(
        allocator,
        "radon-auth|{s}|{s}|{s}|{d}|{s}|{s}|{s}",
        .{ normalized_action, normalized_device, lower_hwid, timestamp, normalized_binding, normalized_challenge_id, normalized_challenge },
    );
}

fn suspiciousTokenPresent(haystack: []const u8) bool {
    const tokens = [_][]const u8{
        "jdwp",
        "-xdebug",
        "-agentlib",
        "-javaagent",
        "frida",
        "x64dbg",
        "ollydbg",
        "dnspy",
        "fiddler",
        "charles",
        "wireshark",
        "mitmproxy",
    };
    for (tokens) |token| {
        if (std.mem.indexOf(u8, haystack, token) != null) {
            return true;
        }
    }
    return false;
}

fn currentTimeMillis() i64 {
    var file_time: c.FILETIME = undefined;
    c.GetSystemTimeAsFileTime(&file_time);
    const high = @as(u64, file_time.dwHighDateTime);
    const low = @as(u64, file_time.dwLowDateTime);
    const windows_ticks = (high << 32) | low;
    const unix_ticks = windows_ticks - 116444736000000000;
    return @as(i64, @intCast(unix_ticks / 10_000));
}

export fn Java_radon_rt_B_n0(env: *c.JNIEnv, _: c.jclass) callconv(.winapi) c.jstring {
    var seed: [Ed25519.KeyPair.seed_length]u8 = undefined;
    fillSecureRandom(&seed) catch {
        throwIllegalState(env, "Failed to gather secure random bytes");
        return null;
    };
    const key_pair = Ed25519.KeyPair.generateDeterministic(seed) catch {
        throwIllegalState(env, "Failed to generate native Ed25519 identity");
        return null;
    };

    const public_bytes = key_pair.public_key.toBytes();
    const device_id = uuidV4() catch {
        throwIllegalState(env, "Failed to generate native device id");
        return null;
    };
    defer allocator.free(device_id);

    const sealed_seed = protectBytes(&seed) catch {
        throwIllegalState(env, "Failed to seal native device secret");
        return null;
    };
    defer allocator.free(sealed_seed);

    const der_public = encodeEd25519Spki(&public_bytes) catch {
        throwIllegalState(env, "Failed to encode native public key");
        return null;
    };
    defer allocator.free(der_public);

    const encoded_public = encodeBase64(der_public) catch {
        throwIllegalState(env, "Failed to encode native public key");
        return null;
    };
    defer allocator.free(encoded_public);

    const encoded_sealed = encodeBase64(sealed_seed) catch {
        throwIllegalState(env, "Failed to encode sealed native secret");
        return null;
    };
    defer allocator.free(encoded_sealed);

    const now = currentTimeMillis();
    const result = std.fmt.allocPrint(allocator, "{s}|{s}|{s}|{d}", .{ device_id, encoded_public, encoded_sealed, now }) catch {
        throwIllegalState(env, "Failed to assemble native identity");
        return null;
    };
    defer allocator.free(result);

    return newJString(env, result);
}

export fn Java_radon_rt_B_n1(
    env: *c.JNIEnv,
    _: c.jclass,
    action: c.jstring,
    device_id: c.jstring,
    sealed_private_key: c.jstring,
    binding_value: c.jstring,
    hwid: c.jstring,
    timestamp: c.jlong,
    challenge_id: c.jstring,
    challenge: c.jstring,
) callconv(.winapi) c.jstring {
    const action_bytes = jStringToOwned(env, action) catch {
        throwIllegalState(env, "Failed to decode action");
        return null;
    };
    defer allocator.free(action_bytes);
    const device_id_bytes = jStringToOwned(env, device_id) catch {
        throwIllegalState(env, "Failed to decode device id");
        return null;
    };
    defer allocator.free(device_id_bytes);
    const sealed_key_bytes = jStringToOwned(env, sealed_private_key) catch {
        throwIllegalState(env, "Failed to decode sealed private key");
        return null;
    };
    defer allocator.free(sealed_key_bytes);
    const binding_bytes = jStringToOwned(env, binding_value) catch {
        throwIllegalState(env, "Failed to decode binding value");
        return null;
    };
    defer allocator.free(binding_bytes);
    const hwid_bytes = jStringToOwned(env, hwid) catch {
        throwIllegalState(env, "Failed to decode hwid");
        return null;
    };
    defer allocator.free(hwid_bytes);
    const challenge_id_bytes = jStringToOwned(env, challenge_id) catch {
        throwIllegalState(env, "Failed to decode challenge id");
        return null;
    };
    defer allocator.free(challenge_id_bytes);
    const challenge_bytes = jStringToOwned(env, challenge) catch {
        throwIllegalState(env, "Failed to decode challenge");
        return null;
    };
    defer allocator.free(challenge_bytes);

    const sealed_blob = decodeBase64(trimAscii(sealed_key_bytes)) catch {
        throwIllegalState(env, "Failed to decode sealed native device secret");
        return null;
    };
    defer allocator.free(sealed_blob);

    const seed_bytes = unprotectBytes(sealed_blob) catch {
        throwIllegalState(env, "Failed to unseal native device secret");
        return null;
    };
    defer allocator.free(seed_bytes);
    if (seed_bytes.len != Ed25519.KeyPair.seed_length) {
        throwIllegalState(env, "Native device secret length mismatch");
        return null;
    }

    const seed: [Ed25519.KeyPair.seed_length]u8 = seed_bytes[0..Ed25519.KeyPair.seed_length].*;
    const key_pair = Ed25519.KeyPair.generateDeterministic(seed) catch {
        throwIllegalState(env, "Failed to rebuild native signing key");
        return null;
    };

    const payload = buildPayload(action_bytes, device_id_bytes, binding_bytes, hwid_bytes, timestamp, challenge_id_bytes, challenge_bytes) catch {
        throwIllegalState(env, "Failed to build native auth payload");
        return null;
    };
    defer allocator.free(payload);

    const signature = key_pair.sign(payload, null) catch {
        throwIllegalState(env, "Failed to sign native auth payload");
        return null;
    };
    const signature_bytes = signature.toBytes();
    const encoded_signature = encodeBase64(&signature_bytes) catch {
        throwIllegalState(env, "Failed to encode native auth signature");
        return null;
    };
    defer allocator.free(encoded_signature);

    return newJString(env, encoded_signature);
}

export fn Java_radon_rt_B_n2(
    env: *c.JNIEnv,
    _: c.jclass,
    storage_seed: c.jstring,
    base64_salt: c.jstring,
) callconv(.winapi) c.jstring {
    const seed_bytes = jStringToOwned(env, storage_seed) catch {
        throwIllegalState(env, "Failed to decode storage seed");
        return null;
    };
    defer allocator.free(seed_bytes);
    const salt_base64 = jStringToOwned(env, base64_salt) catch {
        throwIllegalState(env, "Failed to decode storage salt");
        return null;
    };
    defer allocator.free(salt_base64);

    const salt = decodeBase64(trimAscii(salt_base64)) catch {
        throwIllegalState(env, "Failed to decode storage salt");
        return null;
    };
    defer allocator.free(salt);

    var derived: [32]u8 = undefined;
    crypto.pwhash.pbkdf2(&derived, seed_bytes, salt, 120_000, crypto.auth.hmac.sha2.HmacSha256) catch {
        throwIllegalState(env, "Failed to derive native storage key");
        return null;
    };

    const encoded = encodeBase64(&derived) catch {
        throwIllegalState(env, "Failed to encode native storage key");
        return null;
    };
    defer allocator.free(encoded);

    return newJString(env, encoded);
}

export fn Java_radon_rt_B_n3(
    env: *c.JNIEnv,
    _: c.jclass,
    command_line: c.jstring,
    runtime_args: c.jstring,
    class_path: c.jstring,
    development_mode: c.jboolean,
) callconv(.winapi) c.jint {
    if (development_mode != 0) {
        return 0;
    }

    var flags: c.jint = 0;
    if (c.IsDebuggerPresent() != 0) {
        flags |= FLAG_DEBUGGER;
    }

    var remote_debugger: c.BOOL = 0;
    _ = c.CheckRemoteDebuggerPresent(c.GetCurrentProcess(), &remote_debugger);
    if (remote_debugger != 0) {
        flags |= FLAG_REMOTE_DEBUGGER;
    }

    const command_line_bytes = jStringToOwned(env, command_line) catch return flags;
    defer allocator.free(command_line_bytes);
    const runtime_args_bytes = jStringToOwned(env, runtime_args) catch return flags;
    defer allocator.free(runtime_args_bytes);
    const class_path_bytes = jStringToOwned(env, class_path) catch return flags;
    defer allocator.free(class_path_bytes);

    const merged = std.fmt.allocPrint(allocator, "{s} {s} {s}", .{ command_line_bytes, runtime_args_bytes, class_path_bytes }) catch return flags;
    defer allocator.free(merged);
    const lower_merged = lowerAlloc(merged) catch return flags;
    defer allocator.free(lower_merged);

    if (std.mem.indexOf(u8, lower_merged, "jdwp") != null or std.mem.indexOf(u8, lower_merged, "-xdebug") != null or std.mem.indexOf(u8, lower_merged, "-agentlib") != null) {
        flags |= FLAG_DEBUG_ARGUMENTS;
    }
    if (std.mem.indexOf(u8, lower_merged, "-javaagent") != null or std.mem.indexOf(u8, lower_merged, "bytebuddy") != null or std.mem.indexOf(u8, lower_merged, "byteman") != null) {
        flags |= FLAG_JAVA_AGENT;
    }
    if (suspiciousTokenPresent(lower_merged)) {
        flags |= FLAG_SUSPICIOUS_MODULE;
    }

    return flags;
}
