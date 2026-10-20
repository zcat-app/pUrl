package crypto.crab.app.purl.i2p;

import android.content.Context;

import crypto.crab.app.purl.ui.web.I2pRouteConnector;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import crypto.crab.app.purl.ui.web.NativeRouteBroker;

import net.i2p.CoreVersion;
import net.i2p.I2PAppContext;
import net.i2p.router.Router;
import net.i2p.router.RouterContext;
import net.i2p.router.RouterVersion;
import net.i2p.router.transport.ntcp.NTCPWireBudget;
import net.i2p.router.transport.ntcp.WireBudget;
import net.i2p.util.NativeBigInteger;
import net.i2p.util.SystemVersion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

/** One engine in the authenticated private incarnation; terminal owners self-retire without reconnecting. */
final class I2pRouterRuntime {
    interface Generation extends I2pCountedTlsChannel.FetchOwner {
        void requireAlive() throws IOException;
        boolean destinationAllowed();
        void stage(String observed);
        void engineReady(int brokerPort);
        /** Original broker reference for bounded read-only status; grants no route or pause. */
        default void observeBroker(NativeRouteBroker broker) { }
        /** Must self-retire current private process and never return, on every caller/thread. */
        void retire();
        /** Fixed local-state refusal observation followed by nonreturning private retirement. */
        void savedStateUnavailable();
        /** Prebuilt terminal observation then nonreturning retirement, with no snapshot/monitor. */
        void wireRetire(WireBudget.Cause cause);
        /** Ordinary immutable counter observation only; not terminal/retirement authority. */
        void wireSnapshot(WireBudget.Snapshot snapshot);
    }
    private final Context context;
    private final Generation generation;
    private final AtomicBoolean started = new AtomicBoolean();
    private volatile boolean ready;
    private WireBudget wireBudget;
    private I2pOwnedSession client;
    private NativeRouteBroker broker;
    I2pRouterRuntime(Context context, Generation generation) { this.context = context.getApplicationContext(); this.generation = generation; }
    /** Parent, platform and native admission precede filesystem open. */
    void run(boolean explicitFirstIdentity, long namingGeneration, String boot,
             I2pProcessIdentity.Snapshot own, String epoch, String nonce,
             byte[] retiredWriter, android.os.IBinder retiredBinder) {
        if (!started.compareAndSet(false, true)) { generation.retire(); throw new AssertionError("Retirement returned"); }
        try {
            I2pRunAdmission.requireAvailable(); I2pFdGuard.requireAdmitted(); generation.requireAlive();
            installPureJavaProperties();
            generation.stage("claiming-router-writer");
            final var writer = I2pWriterOwnership.claim(context, explicitFirstIdentity, boot, own, epoch, nonce,
                    retiredWriter, retiredBinder);
            generation.requireAlive();
            generation.stage("opening-router-state");
            final I2pRouterState state;
            try { state = I2pRouterState.admitOwned(writer.root.getParent(), writer); }
            catch (IOException refusedState) {
                ready = false; generation.savedStateUnavailable();
                throw new AssertionError("Saved-state refusal retirement returned", refusedState);
            }
            final I2pRoutePolicy policy;
            generation.stage("reading-local-naming");
            policy = AndroidI2pNamingFiles.readAccepted(context, namingGeneration).policy();
            generation.requireAlive();
            generation.stage("verifying-bootstrap-certificates");
            if (state.initializing) installFrozenCertificates(state);
            else verifyFrozenCertificates(state);
            generation.stage("validating-router-state");
            state.config(); // Reject persisted path/type/rebuild/unknown overrides before constructor.
            if (!state.initializing) state.validateAuthority();
            generation.requireAlive();
            if (!SystemVersion.isAndroid() || !"2.13.0".equals(CoreVersion.VERSION) || !"2.13.0".equals(RouterVersion.VERSION)
                    || NativeBigInteger.isNative()) throw new IOException("Pinned pure-Java runtime required");
            // Constructor may already write config metadata. Parent claimRun preceded this responsibility.
            writer.requireCurrent(); generation.requireAlive();
            final var router = new Router(I2pRouterPolicy.environment(state.root)); router.setKillVMOnEnd(false);
            final var owner = router.getContext();
            if (owner != I2PAppContext.getGlobalContext() || router.getNetworkID() != 2) throw new IOException("Wrong owned router context");
            I2pRouterPolicy.requireConfigured(owner, state.root); generation.requireAlive();
            wireBudget = new WireBudget(cause -> {
                // This callback holds no byte-counter/lease lock and cannot await IPC or graceful cleanup.
                ready = false; generation.wireRetire(cause); throw new AssertionError("Wire-budget retirement returned");
            });
            NTCPWireBudget.install(owner, wireBudget); // Same immutable authority BEFORE transport starts.
            generation.stage("starting-router"); router.runRouter();
            while (router.getRouterIdentity() == null || !owner.clientManager().isAlive() || !owner.netDb().isInitialized()) pause();
            I2pRouterPolicy.requireEffective(owner, state.root);
            boolean enrolled = !state.initializing;
            generation.stage("verifying-bootstrap");
            if (!state.initializing && reusablePeers(owner) >= 20) {
                generation.stage("using-cached-peers");
            } else {
                I2pReseedBootstrap.run(owner, state.root.toFile(), generation::requireAlive, generation::stage,
                        owner.clock()::now, owner.netDb().reseedChecker()::requestReseed, wireBudget, generation);
            }
            I2pReseedBootstrap.awaitPeers(() -> {
                int count = 0; for (final var peer : owner.netDb().getAllRouters()) if (!peer.equals(router.getRouterHash())) count++;
                return count;
            }, generation::requireAlive, generation::stage);
            generation.stage("connecting-client");
            client = I2pOwnedSession.create(sessionOptions(), () -> {
                try { generation.requireAlive(); return true; } catch (IOException lost) { return false; }
            }, reason -> { ready = false; generation.retire(); throw new AssertionError("Retirement returned"); });
            client.connectInitial();
            final var destination = client.ownedDestination();
            generation.stage("establishing-tunnels");
            while (!effectiveReady(owner, destination)) {
                if (!enrolled) enrolled = state.enrollIfComplete(router);
                pause();
            }
            if (!enrolled) { while (!state.enrollIfComplete(router)) pause(); }
            I2pRouterPolicy.requireEffective(owner, state.root); generation.requireAlive();
            ready = true;
            broker = NativeRouteBroker.i2p(policy, () -> {
                        try { generation.requireAlive(); return ready && client.isCurrent(); }
                        catch (IOException lost) { return false; }
                    }, () -> ready && generation.destinationAllowed(),
                    I2pRouteConnector.forOwnedSession(policy, client, () -> ready && generation.destinationAllowed()),
                    () -> { ready = false; generation.retire(); throw new AssertionError("Broker retirement returned"); });
            generation.observeBroker(broker);
            generation.engineReady(broker.port()); // Engine-only; no native lease/full-viewer-green observation.
            while (true) {
                generation.requireAlive();
                if (!client.isCurrent() || !effectiveReady(owner, destination)) throw new IOException("Effective router/client readiness lost");
                I2pRouterPolicy.requireEffective(owner, state.root); pause();
            }
        } catch (Throwable refused) {
            // No IPC/logging/cleanup or Router.shutdown can delay a terminal private callback.
            ready = false; generation.retire(); throw new AssertionError("Private router retirement returned", refused);
        }
    }
    private void pause() throws IOException, InterruptedException {
        generation.requireAlive();
        if (wireBudget != null) generation.wireSnapshot(wireBudget.snapshot());
        Thread.sleep(25);
    }
    private static int reusablePeers(RouterContext owner) {
        int count = 0;
        final long now = owner.clock().now(); final var local = owner.routerHash();
        for (final var hash : owner.netDb().getAllRouters()) {
            if (reusablePeer(owner.netDb().lookupRouterInfoLocally(hash), local, now) && ++count >= 20) break;
        }
        return count;
    }
    /** A fresh signed peer can avoid a download; it never grants client/tunnel readiness. */
    static boolean reusablePeer(net.i2p.data.router.RouterInfo info, net.i2p.data.Hash local, long now) {
        if (info == null || local == null || now < 0) return false;
        try {
            return !local.equals(info.getIdentity().calculateHash()) && info.getNetworkId() == 2 && info.isValid()
                    && info.getPublished() > 0 && info.getPublished() >= now - 24L * 60 * 60 * 1000
                    && info.getPublished() <= now + 10L * 60 * 1000
                    && info.getTargetAddress("NTCP2") != null;
        } catch (RuntimeException rejected) { return false; }
    }
    private static boolean effectiveReady(RouterContext owner, net.i2p.data.Destination destination) throws IOException {
        final var hash = destination.calculateHash();
        if (!owner.clientManager().isAlive() || owner.clientManager().listClients().size() != 1
                || !owner.clientManager().isLocal(destination) || owner.clientManager().shouldPublishLeaseSet(hash))
            throw new IOException("Internal client admission/publication changed");
        final var registered = owner.clientManager().getClientSessionConfig(destination);
        if (registered == null || !"4,0".equals(registered.getOptions().getProperty("i2cp.leaseSetEncType")))
            throw new IOException("Internal client encryption configuration changed");
        final var keys = owner.keyManager().getKeys(destination);
        if (keys == null) return false; // Initial I2CP lease/key production may still be finishing.
        if (!java.util.Set.of(net.i2p.crypto.EncType.ECIES_X25519, net.i2p.crypto.EncType.ELGAMAL_2048)
                .equals(keys.getSupportedEncryption())) throw new IOException("Internal client encryption keys changed");
        final var sessionKeys = owner.clientManager().getClientSessionKeyManager(hash);
        if (!(sessionKeys instanceof net.i2p.router.crypto.ratchet.MuxedSKM muxed)
                || muxed.getECSKM() == null || muxed.getElgSKM() == null)
            throw new IOException("Internal client encryption manager unavailable");
        if (owner.netDb().floodfillEnabled() || owner.tunnelManager().getParticipatingCount() != 0
                || owner.commSystem().getTransports().keySet().stream().anyMatch(key -> !"NTCP".equals(key)))
            throw new IOException("Effective forbidden peer participation/transport");
        final var in = owner.tunnelManager().selectInboundTunnel(hash); final var out = owner.tunnelManager().selectOutboundTunnel(hash);
        for (final var p : new net.i2p.router.TunnelPoolSettings[]{owner.tunnelManager().getInboundSettings(hash), owner.tunnelManager().getOutboundSettings(hash)})
            if (p == null || p.getLength() != 2 || p.getLengthVariance() != 0 || p.getQuantity() != 1
                    || p.getBackupQuantity() != 0 || p.getAllowZeroHop()) throw new IOException("Effective client tunnel policy changed");
        return in != null && out != null && in.getLength() > 1 && out.getLength() > 1
                && !owner.commSystem().getTransports().isEmpty() && owner.commSystem().countActivePeers() > 0;
    }
    static Properties sessionOptions() {
        final var p = new Properties(); p.setProperty("i2cp.destination.sigType", "EdDSA_SHA512_Ed25519");
        p.setProperty("i2cp.leaseSetEncType", "4,0"); p.setProperty("i2cp.dontPublishLeaseSet", "true");
        for (final var d : new String[]{"inbound", "outbound"}) {
            p.setProperty(d + ".length", "2"); p.setProperty(d + ".lengthVariance", "0"); p.setProperty(d + ".quantity", "1");
            p.setProperty(d + ".backupQuantity", "0"); p.setProperty(d + ".allowZeroHop", "false");
        }
        p.setProperty("i2p.streaming.connectDelay", "-1"); p.setProperty("i2p.streaming.maxBufferSize", "16384");
        p.setProperty("i2p.streaming.connectTimeout", "30000"); p.setProperty("i2p.streaming.readTimeout", "30000");
        p.setProperty("i2p.streaming.writeTimeout", "30000"); return p;
    }
    private static void installPureJavaProperties() {
        for (final var key : new String[]{"jbigi.enable", "jcpuid.enable", "i2p.dir.migrate"}) System.setProperty(key, "false");
        for (final var key : new String[]{"I2P_DISABLE_DNS_CACHE_OVERRIDE", "I2P_DISABLE_HTTP_KEEPALIVE_OVERRIDE",
                "I2P_DISABLE_TIMEZONE_OVERRIDE", "I2P_DISABLE_OUTPUT_OVERRIDE"}) System.setProperty(key, "true");
    }
    private void installFrozenCertificates(I2pRouterState state) throws IOException {
        Files.createDirectory(state.root.resolve("certificates"));
        for (final var directory : new String[]{"reseed", "ssl"}) Files.createDirectory(state.root.resolve("certificates").resolve(directory));
        for (final var name : new String[]{"reseed/admin_at_stormycloud.org.crt", "ssl/isrgrootx1.crt"})
            try (final var input = context.getAssets().open("i2p-router/certificates/" + name)) {
                byte[] bytes = bounded(input); verifyCertificate(name, bytes);
                Files.write(state.root.resolve("certificates/" + name), bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
            }
        verifyFrozenCertificates(state);
    }
    private void verifyFrozenCertificates(I2pRouterState state) throws IOException {
        state.requireRoot();
        final var certificates = state.root.resolve("certificates");
        requireEntries(certificates, java.util.Set.of("reseed", "ssl"));
        requireEntries(certificates.resolve("reseed"), java.util.Set.of("admin_at_stormycloud.org.crt"));
        requireEntries(certificates.resolve("ssl"), java.util.Set.of("isrgrootx1.crt"));
        for (final var name : new String[]{"reseed/admin_at_stormycloud.org.crt", "ssl/isrgrootx1.crt"})
            verifyCertificate(name, I2pRouterState.read(state.root.resolve("certificates/" + name), 8192));
    }
    private static void requireEntries(java.nio.file.Path directory, java.util.Set<String> expected) throws IOException {
        I2pRouterState.requireDirectory(directory); final var names = new java.util.HashSet<String>();
        try (final var entries = Files.newDirectoryStream(directory)) {
            for (final var entry : entries) names.add(entry.getFileName().toString());
        }
        if (!names.equals(expected)) throw new IOException("Unselected bootstrap trust asset");
    }
    private static void verifyCertificate(String name, byte[] bytes) throws IOException {
        final var expected = name.startsWith("reseed/") ? "61a7535ab16975635483dc8c3a5d7c36ab075d467fab4bac61c395d1072948f5"
                : "22b557a27055b33606b6559f37703928d3e4ad79f110b407d04986e1843543d1";
        if (!expected.equals(I2pRouterState.digest(bytes))) throw new IOException("Frozen bootstrap certificate changed");
    }
    private static byte[] bounded(java.io.InputStream input) throws IOException {
        final var output = new java.io.ByteArrayOutputStream(); final byte[] bytes = new byte[1024]; int count;
        while ((count = input.read(bytes)) != -1) { if (count <= 0 || count > 8192 - output.size()) throw new IOException("Certificate bound"); output.write(bytes, 0, count); }
        return output.toByteArray();
    }
}
