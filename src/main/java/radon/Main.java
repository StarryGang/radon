package radon;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

public final class Main implements ModInitializer {

    @Override
    public void onInitialize() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> client.execute(() -> {
            if (Radon.INSTANCE == null) {
                new Radon();
            }
        }));
    }
}
