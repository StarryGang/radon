package radon.auth.hwid;

import radon.auth.model.HWIDResult;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public final class HWIDService {
    public HWIDResult generate(String salt) {
        long generatedAt = Instant.now().toEpochMilli();
        String raw = buildRawFingerprint();
        String normalizedSalt = salt == null ? "" : salt.trim();
        String hwid = sha256(raw + "|" + normalizedSalt);
        return new HWIDResult(hwid, raw, normalizedSalt, generatedAt);
    }

    public String buildMachineSeed() {
        return sha256(buildRawFingerprint());
    }

    public String buildStorageSeed() {
        return sha256("radon-storage|" + firstNonBlank(readMachineGuid(), safe("COMPUTERNAME")) + "|" + safe("COMPUTERNAME"));
    }

    private String buildRawFingerprint() {
        List<String> parts = new ArrayList<>();
        parts.add("machine-guid:" + firstNonBlank(readMachineGuid(), safe("COMPUTERNAME")));
        parts.add("board-uuid:" + firstNonBlank(runPowerShell("(Get-CimInstance Win32_ComputerSystemProduct | Select-Object -ExpandProperty UUID)"), safe("COMPUTERNAME")));
        parts.add("board-serial:" + firstNonBlank(runPowerShell("(Get-CimInstance Win32_BaseBoard | Select-Object -First 1 -ExpandProperty SerialNumber)"), safe("COMPUTERNAME")));
        parts.add("bios-serial:" + firstNonBlank(runPowerShell("(Get-CimInstance Win32_BIOS | Select-Object -First 1 -ExpandProperty SerialNumber)"), safe("COMPUTERNAME")));
        parts.add("cpu:" + firstNonBlank(runPowerShell("(Get-CimInstance Win32_Processor | Select-Object -First 1 -ExpandProperty ProcessorId)"), safe("PROCESSOR_IDENTIFIER")));
        parts.add("disk:" + firstNonBlank(runPowerShell("(Get-CimInstance Win32_DiskDrive | Select-Object -First 1 -ExpandProperty SerialNumber)"), safe("SystemDrive")));
        parts.add("macs:" + firstNonBlank(readMacAddresses(), safe("unknown-mac")));
        return String.join("|", parts);
    }

    private String readMacAddresses() {
        try {
            List<NetworkInterface> interfaces = Collections.list(NetworkInterface.getNetworkInterfaces());
            interfaces.sort(Comparator.comparing(NetworkInterface::getName, String.CASE_INSENSITIVE_ORDER));
            Set<String> values = new LinkedHashSet<>();
            for (NetworkInterface networkInterface : interfaces) {
                if (networkInterface == null || networkInterface.isLoopback() || networkInterface.isVirtual()) {
                    continue;
                }

                byte[] hardwareAddress = networkInterface.getHardwareAddress();
                if (hardwareAddress == null || hardwareAddress.length == 0) {
                    continue;
                }

                StringBuilder builder = new StringBuilder();
                for (byte value : hardwareAddress) {
                    if (builder.length() > 0) {
                        builder.append('-');
                    }
                    builder.append(String.format(Locale.ROOT, "%02X", value));
                }
                values.add(builder.toString());
            }
            if (!values.isEmpty()) {
                return String.join(",", values);
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private String readMachineGuid() {
        return runPowerShell("Get-ItemPropertyValue -Path 'HKLM:\\SOFTWARE\\Microsoft\\Cryptography' -Name 'MachineGuid'");
    }

    private String runPowerShell(String expression) {
        ProcessBuilder builder = new ProcessBuilder(
            "powershell",
            "-NoProfile",
            "-ExecutionPolicy",
            "Bypass",
            "-Command",
            expression
        );
        builder.redirectErrorStream(true);

        try {
            Process process = builder.start();
            process.getOutputStream().close();

            if (!process.waitFor(4L, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                process.waitFor(1L, TimeUnit.SECONDS);
                return "";
            }

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder output = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) {
                        output.append(line.trim());
                    }
                }
                return output.toString();
            }
        } catch (Exception ignored) {
            return "";
        }
    }

    private String safe(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) {
            value = System.getProperty(key, "");
        }
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim();
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "unknown";
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(Objects.requireNonNullElse(input, "").getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte value : hash) {
                builder.append(String.format(Locale.ROOT, "%02x", value));
            }
            return builder.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to hash HWID", exception);
        }
    }
}

