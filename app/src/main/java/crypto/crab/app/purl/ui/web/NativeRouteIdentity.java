package crypto.crab.app.purl.ui.web;

import java.net.InetSocketAddress;
import java.util.Objects;

/** Fixed destination policy and controller generation, independent of a broker's listening port. */
public final class NativeRouteIdentity {
    public enum Policy { DIRECT_HTTP, TOR_HTTP_AND_ONION }

    private final Policy policy;
    private final long generation;
    private final InetSocketAddress upstream;
    private final boolean legacy;

    private NativeRouteIdentity(Policy policy, long generation, InetSocketAddress upstream, boolean legacy) {
        this.policy = policy;
        this.generation = generation;
        this.upstream = upstream;
        this.legacy = legacy;
    }

    public static NativeRouteIdentity direct() {
        return new NativeRouteIdentity(Policy.DIRECT_HTTP, 0, null, false);
    }

    public static NativeRouteIdentity tor(long generation, InetSocketAddress upstream) {
        if (generation < 0 || upstream == null || upstream.isUnresolved()
                || !upstream.getAddress().isLoopbackAddress() || upstream.getPort() < 1) {
            throw new IllegalArgumentException("Invalid Tor route identity");
        }
        return new NativeRouteIdentity(Policy.TOR_HTTP_AND_ONION, generation, upstream, false);
    }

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
                && Objects.equals(upstream, route.upstream);
    }

    @Override public int hashCode() { return Objects.hash(policy, generation, upstream, legacy); }
}
