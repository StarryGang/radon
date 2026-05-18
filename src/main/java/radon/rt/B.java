package radon.rt;

import radon.auth.model.DeviceIdentity;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

public final class B {
    private static final String P = "/radon/rt/windows-x86_64/r.dll";
    private static final int D = 1;
    private static final int E = 1 << 1;
    private static final int F = 1 << 2;
    private static final int G = 1 << 3;
    private static final int H = 1 << 4;
    private static volatile boolean X;
    private static volatile boolean Y;
    private static volatile String Z = "";

    private B() {
    }

    public static boolean r() {
        return u();
    }

    public static boolean f() {
        return Boolean.getBoolean("radon.rt.f") || h();
    }

    public static String l() {
        return Z;
    }

    public static DeviceIdentity i() {
        v();
        String encoded = n0();
        String[] parts = encoded.split("\\|", 4);
        if (parts.length != 4) {
            throw new IllegalStateException("Native auth helper returned an invalid device identity");
        }

        return new DeviceIdentity(
            parts[0],
            parts[1],
            "dpapi:" + parts[2],
            Long.parseLong(parts[3])
        );
    }

    public static String s(DeviceIdentity identity, String action, String bindingValue, String hwid, long timestamp,
                           String challengeId, String challenge) {
        v();
        return n1(
            action == null ? "" : action,
            identity.deviceId(),
            w(identity.privateKey()),
            bindingValue == null ? "" : bindingValue,
            hwid == null ? "" : hwid,
            timestamp,
            challengeId == null ? "" : challengeId,
            challenge == null ? "" : challenge
        );
    }

    public static byte[] k(String storageSeed, byte[] salt) {
        v();
        String derived = n2(
            storageSeed == null ? "" : storageSeed,
            Base64.getEncoder().encodeToString(salt == null ? new byte[0] : salt)
        );
        return Base64.getDecoder().decode(derived);
    }

    public static S n() {
        if (!u()) {
            return new S(0, false, "native-unavailable");
        }

        String runtimeArgs = String.join(" ", ManagementFactory.getRuntimeMXBean().getInputArguments());
        String classPath = System.getProperty("java.class.path", "");
        String commandLine = System.getProperty("sun.java.command", "");
        int flags = n3(commandLine, runtimeArgs, classPath, h());
        return new S(flags, true, g(flags));
    }

    private static boolean u() {
        if (Y) {
            return true;
        }

        if (X) {
            return Y;
        }

        synchronized (B.class) {
            if (Y) {
                return true;
            }
            if (X) {
                return Y;
            }

            X = true;
            try {
                if (Boolean.getBoolean("radon.rt.disable")
                    || "1".equals(System.getenv("RADON_RT_DISABLE"))) {
                    Z = "Native auth helper disabled";
                    return false;
                }

                if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
                    Z = "Unsupported OS";
                    return false;
                }

                String osArch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
                if (!(osArch.contains("amd64") || osArch.contains("x86_64"))) {
                    Z = "Unsupported architecture: " + osArch;
                    return false;
                }

                byte[] libraryBytes = m();
                String checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(libraryBytes)).substring(0, 16);
                Path nativeDir = Path.of(System.getProperty("java.io.tmpdir"), "radon-native");
                Files.createDirectories(nativeDir);
                Path nativeLibrary = nativeDir.resolve("r-" + checksum + ".dll");

                if (!Files.exists(nativeLibrary) || Files.size(nativeLibrary) != libraryBytes.length) {
                    Files.write(nativeLibrary, libraryBytes);
                }

                System.load(nativeLibrary.toAbsolutePath().toString());
                Y = true;
                Z = "";
                return true;
            } catch (Exception exception) {
                Z = exception.getClass().getSimpleName() + ": " + exception.getMessage();
                Y = false;
                return false;
            }
        }
    }

    private static void v() {
        if (!u()) {
            throw new IllegalStateException("Native auth helper unavailable: " + Z);
        }
    }

    private static byte[] m() throws IOException {
        try (InputStream stream = B.class.getResourceAsStream(P)) {
            if (stream == null) {
                throw new IOException("Missing bundled native helper: " + P);
            }
            return stream.readAllBytes();
        }
    }

    private static String w(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.startsWith("dpapi:") ? value.substring("dpapi:".length()) : value;
    }

    private static boolean h() {
        try {
            String classPath = System.getProperty("java.class.path", "");
            return classPath.contains("build\\classes") || classPath.contains("out\\production");
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String g(int flags) {
        if (flags == 0) {
            return "clean";
        }

        StringBuilder builder = new StringBuilder();
        p(builder, flags, D, "debugger");
        p(builder, flags, E, "remote-debugger");
        p(builder, flags, F, "debug-arguments");
        p(builder, flags, G, "java-agent");
        p(builder, flags, H, "suspicious-module");
        return builder.toString();
    }

    private static void p(StringBuilder builder, int flags, int mask, String label) {
        if ((flags & mask) == 0) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(',');
        }
        builder.append(label);
    }

    private static native String n0();

    private static native String n1(String action, String deviceId, String sealedPrivateKey, String bindingValue,
                                    String hwid, long timestamp, String challengeId, String challenge);

    private static native String n2(String storageSeed, String base64Salt);

    private static native int n3(String commandLine, String runtimeArgs, String classPath, boolean developmentMode);

    public static final class S {
        private final int a;
        private final boolean b;
        private final String c;

        public S(int flags, boolean nativeBacked, String summary) {
            this.a = flags;
            this.b = nativeBacked;
            this.c = summary == null ? "" : summary;
        }

        public int a() {
            return a;
        }

        public boolean b() {
            return b;
        }

        public String c() {
            return c;
        }

        public boolean d() {
            return a != 0;
        }

        public boolean e() {
            return (a & (D | E)) != 0;
        }

        public boolean f() {
            return (a & (F | G | H)) != 0;
        }
    }
}
