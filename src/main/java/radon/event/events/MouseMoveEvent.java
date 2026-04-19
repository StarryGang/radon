package radon.event.events;

import radon.event.CancellableEvent;

public class MouseMoveEvent extends CancellableEvent {
    public double deltaX;
    public double deltaY;

    public MouseMoveEvent(double deltaX, double deltaY) {
        this.deltaX = deltaX;
        this.deltaY = deltaY;
    }
}
