package crypto.crab.app.purl.nymprobe;

/** Diagnostic policy only. Timeouts close admission but never free an occupied slot. */
final class NymGeneration {
    private long next;
    private long current;
    private boolean ready;
    private boolean retiring;
    synchronized long start() {
        if (current != 0) throw new IllegalStateException("Original generation still owns resources");
        current = ++next;
        ready = false;
        retiring = false;
        return current;
    }
    synchronized boolean ready(long generation) {
        if (generation != current || current == 0 || retiring) return false;
        ready = true;
        return true;
    }
    synchronized boolean admits(long generation) {
        return generation == current && current != 0 && ready && !retiring;
    }
    synchronized void observedDeath(long generation) {
        if (generation == current && current != 0) {
            retiring = true;
            ready = false;
        }
    }
    synchronized void stop(long generation) {
        if (generation != current || current == 0) throw new IllegalStateException("Wrong generation");
        retiring = true;
        ready = false;
    }
    synchronized void retiredUnstarted(long generation,boolean startDispatched,boolean boundResourcesRetired,boolean callerJoined) {
        if(generation!=current || !retiring || startDispatched || !boundResourcesRetired || !callerJoined)
            throw new IllegalStateException("Unstarted original resources have not retired");
        current=0;
    }
    synchronized void retired(long generation, boolean binderDead, boolean listenerRefused,
            boolean callerJoined) {
        if (generation != current || !retiring || !binderDead || !listenerRefused || !callerJoined) {
            throw new IllegalStateException("Original resources have not retired");
        }
        current = 0;
    }
}
