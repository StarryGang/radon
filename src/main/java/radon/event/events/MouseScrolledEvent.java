package radon.event.events;

import radon.event.CancellableEvent;

public class MouseScrolledEvent extends CancellableEvent {
    public double amount;

    public MouseScrolledEvent(final double amount) {
        this.amount = amount;
    }
}
