package crypto.crab.app.purl.i2p;

import java.util.IdentityHashMap;
import java.util.Objects;

/** Main-process observations, never Start, route, navigation or retirement authority. */
public final class I2pParentAdmissionFacts {
    public enum Signal { UNKNOWN, YES, NO, UNSUPPORTED }
    public enum Visibility { UNKNOWN, VISIBLE, CONFIGURATION_GAP, UNOWNED }
    public enum Refusal { NONE, CLOSED, VISIBILITY, DEVICE_UNKNOWN, DEVICE_INACTIVE, DEVICE_LOCKED,
        NO_DEFAULT, CAPABILITIES_UNKNOWN, NETWORK_UNUSABLE, METERED,
        SUSPENSION_UNSUPPORTED, SUSPENSION_UNKNOWN, SUSPENDED,
        BLOCKING_UNSUPPORTED, BLOCKING_UNKNOWN, BLOCKED, OBSERVATION_FAILED, NETWORK_REPLACED }

    /** Revocation is permanent. This only fences observations; all controller gates remain external. */
    public static final class Fence {
        private volatile Refusal revoked = Refusal.NONE;
        private Fence() { }
        public boolean isCurrent() { return revoked == Refusal.NONE; }
        public Refusal revokedBecause() { return revoked; }
    }
    public static final class NetworkFacts {
        public final Object token;
        public final Signal internet, validated, unmetered, unsuspended, unblocked;
        private NetworkFacts(Object token, Signal internet, Signal validated, Signal unmetered,
                             Signal unsuspended, Signal unblocked) {
            this.token = token; this.internet = internet; this.validated = validated;
            this.unmetered = unmetered; this.unsuspended = unsuspended; this.unblocked = unblocked;
        }
    }
    public static final class Snapshot {
        public final Object registration;
        public final long revision;
        public final Visibility visibility;
        public final int visibleActivities;
        public final Signal interactive, unlocked;
        public final NetworkFacts network;
        public final Refusal refusal;
        public final Fence fence;
        private Snapshot(Object registration, long revision, Visibility visibility, int visibleActivities, Signal interactive,
                         Signal unlocked, NetworkFacts network, Refusal refusal, Fence fence) {
            this.registration = registration; this.revision = revision; this.visibility = visibility; this.visibleActivities = visibleActivities;
            this.interactive = interactive; this.unlocked = unlocked; this.network = network;
            this.refusal = refusal; this.fence = fence;
        }
    }
    static final class Registration { private Registration() { } }
    private static final class ActivityFact { boolean started; }
    private final IdentityHashMap<Object, ActivityFact> activities = new IdentityHashMap<>();
    private Registration registration;
    private Object networkValue, networkToken;
    private boolean blockingSupported, suspensionSupported, failed;
    private Visibility visibility = Visibility.UNKNOWN;
    private Signal interactive = Signal.UNKNOWN, unlocked = Signal.UNKNOWN;
    private Signal internet = Signal.UNKNOWN, validated = Signal.UNKNOWN, unmetered = Signal.UNKNOWN;
    private Signal unsuspended = Signal.UNKNOWN, unblocked = Signal.UNKNOWN;
    private long revision;
    private Fence fence;
    private Snapshot snapshot = new Snapshot(null, 0, visibility, 0, interactive, unlocked,
            new NetworkFacts(null, internet, validated, unmetered, unsuspended, unblocked), Refusal.CLOSED, null);

    public synchronized Snapshot snapshot() { return snapshot; }
    public synchronized boolean isVisibleActivity(Object activity) {
        final var value = activities.get(activity);
        return registration != null && !failed && value != null && value.started;
    }
    synchronized Registration start(boolean blockingSupported, boolean suspensionSupported) {
        if (registration != null) throw new IllegalStateException("Observation already registered");
        this.blockingSupported = blockingSupported; this.suspensionSupported = suspensionSupported;
        registration = new Registration(); failed = false; visibility = Visibility.UNKNOWN;
        interactive = unlocked = Signal.UNKNOWN; activities.clear(); clearNetwork(); publish(); return registration;
    }
    synchronized Snapshot stop(Registration owner) {
        if (!current(owner)) return null;
        registration = null; activities.clear(); visibility = Visibility.UNKNOWN;
        interactive = unlocked = Signal.UNKNOWN; clearNetwork(); return publish();
    }
    synchronized Snapshot unavailable(Registration owner) {
        if (!current(owner)) return null;
        failed = true; return publish(); // No automatic retry of an unreliable registration.
    }
    synchronized Snapshot created(Registration owner, Object activity) {
        if (!current(owner) || activity == null || activities.containsKey(activity)) return null;
        activities.put(activity, new ActivityFact()); return publish();
    }
    synchronized Snapshot started(Registration owner, Object activity) {
        if (!current(owner)) return null;
        ActivityFact fact = activities.get(activity);
        if (fact == null || fact.started) return null;
        fact.started = true; visibility = Visibility.VISIBLE; return publish();
    }
    synchronized Snapshot stopped(Registration owner, Object activity, boolean configuration) {
        if (!current(owner)) return null;
        ActivityFact fact = activities.get(activity);
        if (fact == null || !fact.started) return null;
        fact.started = false;
        if (visibleCount() == 0) visibility = configuration ? Visibility.CONFIGURATION_GAP : Visibility.UNOWNED;
        return publish();
    }
    synchronized Snapshot destroyed(Registration owner, Object activity) {
        if (!current(owner)) return null;
        ActivityFact removed = activities.remove(activity);
        if (removed == null) return null;
        if (removed.started && visibleCount() == 0) visibility = Visibility.UNOWNED;
        return publish();
    }
    synchronized Snapshot device(Registration owner, Signal interactive, Signal unlocked) {
        if (!current(owner)) return null;
        this.interactive = Objects.requireNonNull(interactive); this.unlocked = Objects.requireNonNull(unlocked);
        return publish();
    }
    synchronized Snapshot available(Registration owner, Object network) {
        if (!current(owner) || network == null) return null;
        if (Objects.equals(networkValue, network)) return null;
        revoke(Refusal.NETWORK_REPLACED); clearNetwork(); networkValue = network; networkToken = new Object(); return publish();
    }
    synchronized Snapshot capabilities(Registration owner, Object network, Signal internet, Signal validated,
                                   Signal unmetered, Signal unsuspended) {
        if (!matches(owner, network)) return null;
        this.internet = Objects.requireNonNull(internet); this.validated = Objects.requireNonNull(validated);
        this.unmetered = Objects.requireNonNull(unmetered);
        this.unsuspended = suspensionSupported ? Objects.requireNonNull(unsuspended) : Signal.UNSUPPORTED;
        return publish();
    }
    synchronized Snapshot blocked(Registration owner, Object network, boolean blocked) {
        if (!matches(owner, network) || !blockingSupported) return null;
        unblocked = blocked ? Signal.NO : Signal.YES; return publish();
    }
    synchronized Snapshot lost(Registration owner, Object network) {
        if (!matches(owner, network)) return null;
        clearNetwork(); return publish();
    }
    private boolean current(Registration owner) { return owner != null && owner == registration; }
    private boolean matches(Registration owner, Object network) {
        return current(owner) && networkValue != null && Objects.equals(networkValue, network);
    }
    private int visibleCount() { int count = 0; for (ActivityFact a : activities.values()) if (a.started) count++; return count; }
    private void clearNetwork() {
        networkValue = networkToken = null; internet = validated = unmetered = Signal.UNKNOWN;
        unsuspended = suspensionSupported ? Signal.UNKNOWN : Signal.UNSUPPORTED;
        unblocked = blockingSupported ? Signal.UNKNOWN : Signal.UNSUPPORTED;
    }
    private Refusal refusal() {
        if (registration == null) return Refusal.CLOSED;
        if (failed) return Refusal.OBSERVATION_FAILED;
        if (visibility != Visibility.VISIBLE) return Refusal.VISIBILITY;
        if (interactive == Signal.NO) return Refusal.DEVICE_INACTIVE;
        if (unlocked == Signal.NO) return Refusal.DEVICE_LOCKED;
        if (interactive != Signal.YES || unlocked != Signal.YES) return Refusal.DEVICE_UNKNOWN;
        if (networkToken == null) return Refusal.NO_DEFAULT;
        if (internet == Signal.NO || validated == Signal.NO) return Refusal.NETWORK_UNUSABLE;
        if (internet != Signal.YES || validated != Signal.YES || unmetered == Signal.UNKNOWN || unmetered == Signal.UNSUPPORTED)
            return Refusal.CAPABILITIES_UNKNOWN;
        if (unmetered == Signal.NO) return Refusal.METERED;
        if (unsuspended == Signal.UNSUPPORTED) return Refusal.SUSPENSION_UNSUPPORTED;
        if (unsuspended == Signal.UNKNOWN) return Refusal.SUSPENSION_UNKNOWN;
        if (unsuspended == Signal.NO) return Refusal.SUSPENDED;
        if (unblocked == Signal.UNSUPPORTED) return Refusal.BLOCKING_UNSUPPORTED;
        if (unblocked == Signal.UNKNOWN) return Refusal.BLOCKING_UNKNOWN;
        if (unblocked == Signal.NO) return Refusal.BLOCKED;
        return Refusal.NONE;
    }
    private void revoke(Refusal reason) { if (fence != null) { fence.revoked = reason; fence = null; } }
    private Snapshot publish() {
        Refusal refusal = refusal();
        if (refusal != Refusal.NONE) revoke(refusal);
        else if (fence == null) fence = new Fence();
        snapshot = new Snapshot(registration, ++revision, visibility, visibleCount(), interactive, unlocked,
                new NetworkFacts(networkToken, internet, validated, unmetered, unsuspended, unblocked), refusal, fence);
        return snapshot;
    }
}
