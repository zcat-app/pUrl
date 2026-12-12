package crypto.crab.app.purl.ui.web;

import java.net.InetSocketAddress;
import java.util.Objects;

/** Fixed destination policy and controller generation, independent of a broker's listening port. */
public final class NativeRouteIdentity {
    public enum Policy { DIRECT_HTTP, TOR_HTTP_AND_ONION, I2P_ONLY, NYM_HTTPS }

    private final Policy policy;
    private final long generation;
    private final InetSocketAddress upstream;
    private final boolean legacy;
    private final Object ownerEpoch;

    private NativeRouteIdentity(Policy policy, long generation, InetSocketAddress upstream, boolean legacy) {
        this(policy, generation, upstream, legacy, null);
    }

    private NativeRouteIdentity(Policy policy, long generation, InetSocketAddress upstream, boolean legacy, Object ownerEpoch) {
        this.policy = policy;
        this.generation = generation;
        this.upstream = upstream;
        this.legacy = legacy;
        this.ownerEpoch = ownerEpoch;
    }

    public static NativeRouteIdentity direct() {
        return new NativeRouteIdentity(Policy.DIRECT_HTTP, 0, null, false);
    }

    static NativeRouteIdentity direct(DirectDnsVisit visit) {
        return new NativeRouteIdentity(Policy.DIRECT_HTTP, 0, null, false, Objects.requireNonNull(visit));
    }

    boolean ordinaryDirect() { return policy == Policy.DIRECT_HTTP && !legacy; }
    DirectDnsVisit directVisit() { return ordinaryDirect() ? (DirectDnsVisit) ownerEpoch : null; }

    public static NativeRouteIdentity tor(long generation, InetSocketAddress upstream) {
        if (generation < 0 || upstream == null || upstream.isUnresolved()
                || !upstream.getAddress().isLoopbackAddress() || upstream.getPort() < 1) {
            throw new IllegalArgumentException("Invalid Tor route identity");
        }
        return new NativeRouteIdentity(Policy.TOR_HTTP_AND_ONION, generation, upstream, false);
    }

    /** Opaque authenticated private generation; port equality never identifies its successor. */
    public static NativeRouteIdentity i2p(Object ownerEpoch, long namingGeneration, InetSocketAddress broker) {
        if (ownerEpoch == null || namingGeneration < 1)
            throw new IllegalArgumentException("Owned naming generation required");
        return new NativeRouteIdentity(Policy.I2P_ONLY, namingGeneration,
                NativeRouteRuntime.numericLoopback(broker), false, ownerEpoch);
    }

    /** Epoch and generation identify a worker, without granting readiness. */
    public static NativeRouteIdentity nym(Object ownerEpoch, long generation, InetSocketAddress upstream) {
        if (ownerEpoch == null || generation < 1)
            throw new IllegalArgumentException("Owned Nym generation required");
        return new NativeRouteIdentity(Policy.NYM_HTTPS, generation,
                NativeRouteRuntime.numericLoopback(upstream), false, ownerEpoch);
    }

    boolean ownsPrivateBroker() { return policy == Policy.I2P_ONLY || policy == Policy.NYM_HTTPS; }

    boolean belongsTo(Object epoch) { return epoch != null && ownsPrivateBroker() && ownerEpoch == epoch; }

    /** Existing callers retain their old cohort until the complete fixed-route integration. */
    static NativeRouteIdentity legacy(InetSocketAddress endpoint) {
        return new NativeRouteIdentity(endpoint == null ? Policy.DIRECT_HTTP : Policy.TOR_HTTP_AND_ONION,
                0, endpoint, true);
    }

    public Policy policy() { return policy; }
    public long generation() { return generation; }
    public InetSocketAddress upstream() { return upstream; }

    @Override public boolean equals(Object other) {
        if (!(other instanceof NativeRouteIdentity)) return false;
        final var route = (NativeRouteIdentity) other;
        return policy == route.policy && generation == route.generation && legacy == route.legacy
                && ownerEpoch == route.ownerEpoch && Objects.equals(upstream, route.upstream);
    }

    @Override public int hashCode() { return Objects.hash(policy, generation, upstream, legacy, System.identityHashCode(ownerEpoch)); }
}
