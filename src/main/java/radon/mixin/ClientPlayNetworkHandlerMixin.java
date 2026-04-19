package radon.mixin;

import radon.event.events.ChunkDataEvent;
import radon.event.events.EntitySpawnEvent;
import radon.manager.EventManager;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientPlayNetworkHandler.class})
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = {"onChunkData"}, at = {@At("TAIL")})
    private void onChunkData(final ChunkDataS2CPacket packet, final CallbackInfo ci) {
        EventManager.b(new ChunkDataEvent(packet));
    }

    @Inject(method = {"onEntitySpawn"}, at = {@At("HEAD")}, cancellable = true)
    private void onEntitySpawn(final EntitySpawnS2CPacket packet, final CallbackInfo ci) {
        final EntitySpawnEvent event = new EntitySpawnEvent(packet);
        EventManager.b(event);
        if (event.isCancelled()) ci.cancel();
    }
}
