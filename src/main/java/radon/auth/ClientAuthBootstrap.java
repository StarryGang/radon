package radon.auth;

import radon.Radon;
import radon.auth.ui.AuthPanelScreen;
import radon.auth.ui.ExpiryWarningScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;

import java.nio.file.Path;

public final class ClientAuthBootstrap {
    private static final String API_ENV_KEY = "RADON_AUTH_API_URL";
    private static Screen lastNonAuthScreen;
    private static boolean warningDisplayed;

    private ClientAuthBootstrap() {
    }

    public static void install() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.execute(() -> initializeService(client)));
        ClientTickEvents.END_CLIENT_TICK.register(ClientAuthBootstrap::onClientTick);
    }

    private static void initializeService(MinecraftClient client) {
        if (client == null || client.runDirectory == null) {
            return;
        }

        Path runDirectory = client.runDirectory.toPath();
        AuthService service = AuthService.initialize(runDirectory, resolveApiBaseUrl());
        service.initializeAsync(false);
    }

    private static void onClientTick(MinecraftClient client) {
        AuthService service = AuthService.getInstance();
        if (service == null) {
            initializeService(client);
            return;
        }

        service.processScheduledExit();
        service.pulseSession();

        Screen currentScreen = client.currentScreen;
        if (currentScreen != null
            && !(currentScreen instanceof AuthPanelScreen)
            && !(currentScreen instanceof ExpiryWarningScreen)) {
            lastNonAuthScreen = currentScreen;
        }

        if (service.requiresPanel()) {
            if (Radon.INSTANCE != null) {
                Radon.INSTANCE.lockdownForAuth();
            }
            warningDisplayed = false;
            if (!(currentScreen instanceof AuthPanelScreen)) {
                client.setScreen(new AuthPanelScreen(service, lastNonAuthScreen));
            }
            return;
        }

        if (service.isAuthenticated() && Radon.INSTANCE == null) {
            new Radon();
        }

        if (service.isAuthenticated() && currentScreen != null && service.hasPendingWarning() && !warningDisplayed) {
            String message = service.consumeWarningMessage();
            if (!message.isBlank()) {
                warningDisplayed = true;
                client.setScreen(new ExpiryWarningScreen(lastNonAuthScreen, service.getWarningTitle(), message));
            }
        }
    }

    private static String resolveApiBaseUrl() {
        String configured = System.getenv(API_ENV_KEY);
        if (configured == null || configured.isBlank()) {
            configured = System.getProperty(API_ENV_KEY);
        }
        return configured == null || configured.isBlank() ? buildDefaultApiUrl() : configured.trim();
    }

    private static String buildDefaultApiUrl() {
        String scheme = new String(new char[]{'h', 't', 't', 'p'});
        String host = String.join(".",
            Integer.toString(45),
            Integer.toString(153),
            Integer.toString(34),
            Integer.toString(126)
        );
        String port = Integer.toString((30 * 100) + 0);
        return scheme + "://" + host + ":" + port;
    }
}

