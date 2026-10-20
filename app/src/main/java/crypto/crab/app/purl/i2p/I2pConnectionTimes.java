package crypto.crab.app.purl.i2p;

/** Bounded immutable worker observations. Never route, pause, progress or retirement authority. */
public final class I2pConnectionTimes {
    static final int MAX_CONNECTIONS = 16;
    static final long MAX_AGE_MS = 2000;
    private final long observedAtMs;
    private final Entry[] entries;
    private record Entry(int port, long incarnation, long idleMs, long activeMs) { }

    private I2pConnectionTimes(long at, Entry[] entries) { observedAtMs = at; this.entries = entries; }

    static I2pConnectionTimes decode(long at, int[] ports, long[] incarnations, long[] idle,
                                     long[] active, long now) {
        if (at < 0 || now < at || now - at > MAX_AGE_MS || ports == null || incarnations == null
                || idle == null || active == null || ports.length > MAX_CONNECTIONS
                || incarnations.length != ports.length || idle.length != ports.length || active.length != ports.length)
            throw new IllegalArgumentException("Unavailable connection timing table");
        final var entries = new Entry[ports.length];
        for (int i = 0; i < ports.length; i++) {
            if (ports[i] < 1 || ports[i] > 65535 || incarnations[i] < 1 || idle[i] < 0 || idle[i] > 60000
                    || active[i] < 0 || active[i] > 900000)
                throw new IllegalArgumentException("Invalid connection timing row");
            for (int j = 0; j < i; j++)
                if (ports[j] == ports[i] || incarnations[j] == incarnations[i])
                    throw new IllegalArgumentException("Ambiguous connection timing row");
            entries[i] = new Entry(ports[i], incarnations[i], idle[i], active[i]);
        }
        return new I2pConnectionTimes(at, entries);
    }

    boolean observedAfter(long at) { return observedAtMs > at; }

    /** Initial identity lookup uses zero; an already observed connection retains its exact id. */
    public Remaining find(int port, long incarnation, long now) {
        if (port < 1 || port > 65535 || incarnation < 0 || now < observedAtMs || now - observedAtMs > MAX_AGE_MS)
            return null;
        for (final var entry : entries) {
            if (entry.port != port) continue;
            if (incarnation != 0 && incarnation != entry.incarnation) return null;
            final long elapsed = now - observedAtMs;
            return new Remaining(entry.incarnation, Math.max(0, entry.idleMs - elapsed),
                    Math.max(0, entry.activeMs - elapsed));
        }
        return null;
    }

    /** Zero is an elapsed observed allowance, not socket-closure or cancellation proof. */
    public static final class Remaining {
        public final long incarnation, idleMs, activeMs;
        private Remaining(long incarnation, long idleMs, long activeMs) {
            this.incarnation = incarnation; this.idleMs = idleMs; this.activeMs = activeMs;
        }
    }
}
