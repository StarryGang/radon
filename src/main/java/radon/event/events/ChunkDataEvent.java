package radon.event.events;

import radon.event.CancellableEvent;
import net.minecraft.network.packet.s2c.play.ChunkDataS2CPacket;

public class ChunkDataEvent extends CancellableEvent {
    public ChunkDataS2CPacket packet;

    public ChunkDataEvent(final ChunkDataS2CPacket packet) {
        this.packet = packet;
    }
}
