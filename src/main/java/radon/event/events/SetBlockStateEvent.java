package radon.event.events;

import radon.event.CancellableEvent;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;

public final class SetBlockStateEvent extends CancellableEvent {
    public final BlockPos pos;
    public final BlockState newState;
    public final BlockState oldState;

    public SetBlockStateEvent(BlockPos pos, BlockState newState, BlockState oldState) {
        this.pos = pos;
        this.newState = newState;
        this.oldState = oldState;
    }
}
