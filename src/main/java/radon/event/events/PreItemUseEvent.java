package radon.event.events;

import radon.event.CancellableEvent;

public class PreItemUseEvent extends CancellableEvent {
    public int cooldown;

    public PreItemUseEvent(final int cooldown) {
        this.cooldown = cooldown;
    }
}
