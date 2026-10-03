package crypto.crab.app.purl.tor;

/** Main-thread-owned leases prevent a timed-out control call accumulating workers. */
final class TorProbeGate {
    static final class Probe {
        final long generation;
        final long startedAt;
        final long timeoutMs;

        private Probe(final long generation, final long startedAt, final long timeoutMs) {
            this.generation = generation;
            this.startedAt = startedAt;
            this.timeoutMs = timeoutMs;
        }

        boolean expired(final long now) {
            return now - startedAt >= timeoutMs;
        }
    }

    private long generation;
    private Probe active;

    long nextGeneration() {
        return ++generation;
    }

    long generation() {
        return generation;
    }

    boolean isBusy() {
        return active != null;
    }

    Probe acquire(final long now, final long timeoutMs) {
        if (active != null) return null;
        active = new Probe(generation, now, timeoutMs);
        return active;
    }

    boolean isCurrent(final Probe probe) {
        return active == probe && probe.generation == generation;
    }

    /** Called only after the actual worker exits, including for stale generations. */
    boolean release(final Probe probe) {
        if (active != probe) return false;
        boolean current = probe.generation == generation;
        active = null;
        return current;
    }
}
