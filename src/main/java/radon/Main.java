package radon;

import radon.auth.ClientAuthBootstrap;
import net.fabricmc.api.ModInitializer;

public final class Main implements ModInitializer {

    @Override
    public void onInitialize() {
        ClientAuthBootstrap.install();
    }
}
