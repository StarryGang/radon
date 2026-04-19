package radon.event.events;

import radon.event.CancellableEvent;

public class PostItemUseEvent extends CancellableEvent {
    public int cooldown;

    public PostItemUseEvent(final int cooldown) {
        this.cooldown = cooldown;
    }
}
