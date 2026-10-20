package crypto.crab.app.purl.ui.web;

/** Sixteen logical app-owned requests, including cleanup retained from an older generation. */
public final class I2pDebuggerCapacity {
    private static final int LIMIT = 16;
    private int occupied;

    /** Reservation only. Current generation/renderer/request admission remains independently required. */
    public synchronized Claim tryAcquire() {
        if (occupied >= LIMIT) return null;
        occupied++;
        return new Claim(this);
    }
    public synchronized int occupied() { return occupied; }

    public static final class Claim {
        private final I2pDebuggerCapacity capacity;
        private boolean attached, released;
        private Claim(I2pDebuggerCapacity capacity) { this.capacity = capacity; }
        boolean attach() {
            synchronized (capacity) {
                if (attached || released) return false;
                attached = true; return true;
            }
        }
        /** Only unallocated/unattached work may release without the original scope's disposal barrier. */
        public void releaseIfUnattached() {
            synchronized (capacity) { if (!attached && !released) { released = true; capacity.occupied--; } }
        }
        void disposed() {
            synchronized (capacity) {
                if (attached && !released) { released = true; capacity.occupied--; }
            }
        }
    }
}
