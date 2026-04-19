package radon;

import radon.auth.AuthService;
import radon.manager.EventManager;
import radon.module.ModuleManager;
import radon.util.NotificationOverlay;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;

import java.nio.file.Path;

public final class Radon {
    public static Radon INSTANCE;
    public static MinecraftClient mc;

    public final EventManager EVENT_BUS;
    public final ModuleManager MODULE_MANAGER;
    public final NotificationOverlay NOTIFICATION_OVERLAY;

    public Radon() {
        INSTANCE = this;
        mc = MinecraftClient.getInstance();
        EVENT_BUS = new EventManager();
        NOTIFICATION_OVERLAY = new NotificationOverlay();
        EVENT_BUS.register(NOTIFICATION_OVERLAY);
        MODULE_MANAGER = new ModuleManager();
        EVENT_BUS.register(MODULE_MANAGER);
    }

    public void tickClient() {
        if (!hasRuntimeAccess()) {
            return;
        }
        MODULE_MANAGER.tick();
    }

    public void lockdownForAuth() {
        MODULE_MANAGER.disableAllForAuthLockdown();
    }

    public ModuleManager getModuleManager() {
        return MODULE_MANAGER;
    }

    public EventManager getEventBus() {
        return EVENT_BUS;
    }

    public static Path getConfigDirectory() {
        return FabricLoader.getInstance().getConfigDir().resolve("radon");
    }

    public static boolean hasRuntimeAccess() {
        AuthService service = AuthService.getInstance();
        return service != null && service.isAuthenticated();
    }
}
