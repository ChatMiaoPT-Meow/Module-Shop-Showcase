package cn.autoforged.module_shop_showcase.client;

public final class HoverBridge {
    public enum State { IDLE, PENDING, HOVER_OPEN, BRIDGE, IN_POPOVER, LIGHTBOX }
    private State state = State.IDLE;
    private long since;
    private float exitX, exitY;

    public State state() { return state; }
    public boolean visible() { return state != State.IDLE && state != State.PENDING; }

    public static boolean inside(float x, float y, float ax, float ay, float edge, float top, float bottom) {
        if (edge == ax) return x == edge && y >= top && y <= bottom;
        float t = (x - ax) / (edge - ax);
        return t >= 0 && t <= 1 && y >= ay + t * (top - ay) && y <= ay + t * (bottom - ay);
    }

    public void move(long now, boolean slot, boolean popover, float x, float y,
                     float edge, float top, float bottom) {
        if (state == State.LIGHTBOX) return;
        if (visible() && popover) {
            state = State.IN_POPOVER;
        } else if (slot) {
            exitX = x;
            exitY = y;
            if (state == State.IDLE) {
                state = State.PENDING;
                since = now;
            } else if (visible() || now - since >= 300) state = State.HOVER_OPEN;
        } else {
            if (state == State.HOVER_OPEN) {
                state = State.BRIDGE;
                since = now;
            }
            if (state != State.BRIDGE || now - since > 250 ||
                    !inside(x, y, exitX, exitY, edge, top, bottom)) reset();
        }
    }

    public void enlarge() { if (visible()) state = State.LIGHTBOX; }
    public void escape() {
        if (state == State.LIGHTBOX) state = State.IN_POPOVER;
        else reset();
    }
    public void reset() { state = State.IDLE; }
}
