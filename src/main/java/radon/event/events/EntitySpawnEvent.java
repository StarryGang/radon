package radon.event.events;

import radon.event.CancellableEvent;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;

public class EntitySpawnEvent extends CancellableEvent {
    public EntitySpawnS2CPacket packet;

    public EntitySpawnEvent(final EntitySpawnS2CPacket packet) {
        this.packet = packet;
    }
}
