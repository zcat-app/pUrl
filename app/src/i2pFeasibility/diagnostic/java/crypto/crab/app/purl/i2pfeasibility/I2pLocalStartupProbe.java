package crypto.crab.app.purl.i2pfeasibility;

import crypto.crab.app.purl.i2p.I2pSessionProbeAccess;

import android.Manifest;
import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import crypto.crab.app.purl.BuildConfig;

import net.i2p.CoreVersion;
import net.i2p.crypto.EncType;
import net.i2p.data.Certificate;
import net.i2p.data.LeaseSet2;
import net.i2p.data.i2np.DataMessage;
import net.i2p.data.i2np.DeliveryInstructions;
import net.i2p.data.i2np.GarlicClove;
import net.i2p.router.crypto.ratchet.MuxedSKM;
import net.i2p.router.message.CloveSet;
import net.i2p.I2PAppContext;
import net.i2p.client.streaming.I2PServerSocket;
import net.i2p.client.streaming.I2PSocket;
import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.client.streaming.I2PSocketManagerFactory;
import net.i2p.client.streaming.IncomingConnectionFilter;
import net.i2p.data.Destination;
import net.i2p.router.Router;
import net.i2p.router.RouterClock;
import net.i2p.router.RouterContext;
import net.i2p.router.RouterVersion;
import net.i2p.router.TunnelPoolSettings;
import net.i2p.router.time.RouterTimestamper;
import net.i2p.util.NativeBigInteger;
import net.i2p.util.SystemVersion;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Real startup with two local clients. No peer transport or remote readiness claim. */
final class I2pLocalStartupProbe {
    static final int SESSION_A = 1, SESSION_B = 2, EXCHANGE = 3, CLEANUP = 4;
    private static final AtomicInteger CONSTRUCTIONS = new AtomicInteger();
    private static final byte[] REQUEST = "p046-local-request-\u0000\u007f".getBytes(StandardCharsets.UTF_8);
    private static final byte[] RESPONSE = "p046-local-response-\u0001\u007e".getBytes(StandardCharsets.UTF_8);
    private static final int SERVER_PORT = 18080, CLIENT_PORT = 17070;
    private I2pLocalStartupProbe() { }

    interface Authority {
        void enter(int stage);
        void complete();
        void disconnected();
        default void invalidateAdmission() { }
        default void lifetimeFault(Runnable fault) { throw new IllegalStateException("Lifetime mode not admitted"); }
    }

    static int constructionCount() { return CONSTRUCTIONS.get(); }

    static Bundle run(Context context, String epoch, Authority authority) {
        return run(context, epoch, authority, false, false, false);
    }

    /** Separate process-Stop cell; never reports graceful router shutdown. */
    static Bundle runForProcessStop(Context context, String epoch, Authority authority) {
        return run(context, epoch, authority, true, false, false);
    }

    static Bundle runForTransport(Context context, String epoch, Authority authority) {
        return run(context, epoch, authority, true, true, false);
    }

    static Bundle runForLifetime(Context context, String epoch, Authority authority) {
        return run(context, epoch, authority, true, true, true);
    }

    private static Bundle run(Context context, String epoch, Authority authority,
                              boolean processStop, boolean transport, boolean lifetime) {
        final var result = new Bundle();
        result.putString("epoch", epoch);
        result.putInt("pid", Process.myPid());
        final long started = SystemClock.elapsedRealtime();
        final var clientCheckpoint = new AtomicReference<>("not-entered");
        final var fixtureCheckpoint = new AtomicReference<>("not-entered");
        final var clientBeforeClose = new AtomicReference<>("not-entered");
        final var fixtureBeforeClose = new AtomicReference<>("not-entered");
        var phase = "permission";
        Router router = null;
        I2PSocketManager client = null, server = null;
        I2PServerSocket listener = null;
        I2pSessionLifetimeProbe lifetimeProbe = null;
        Thread fixture = null;
        final var cleaningUp = new AtomicBoolean();
        try {
            require(context.checkSelfPermission(Manifest.permission.INTERNET)
                    == PackageManager.PERMISSION_DENIED, "Socket permission present");
            require(context.getApplicationContext().getClass() == Application.class,
                    "Production application active");
            require(epoch.matches("[a-f0-9]{32}"), "Invalid diagnostic epoch");
            phase = "assets";
            var root = new File(context.getNoBackupFilesDir().getCanonicalFile(), (processStop ? "p046-process-stop/" : "p046-local-startup/") + epoch);
            require(root.mkdirs(), "Fresh owned directory unavailable");
            for (String name : new String[]{"hosts.txt", "clients.config", "router.config"}) {
                try (var input = context.getAssets().open("i2p-local-startup/" + name);
                     var output = new FileOutputStream(new File(root, name))) {
                    byte[] buffer = new byte[1024];
                    int total = 0, count;
                    while ((count = input.read(buffer)) != -1) {
                        total += count;
                        require(total <= 4096, "Diagnostic asset too large");
                        output.write(buffer, 0, count);
                    }
                }
            }
            Properties properties = new Properties();
            try (var input = context.getAssets().open("i2p-local-startup/router.config")) {
                properties.load(input);
            }
            for (String directory : new String[]{"base", "config", "router", "app", "log", "pid"})
                properties.setProperty("i2p.dir." + directory, root.getAbsolutePath());
            properties.setProperty("router.configLocation", new File(root, "router.config").getAbsolutePath());
            for (String property : new String[]{"I2P_DISABLE_DNS_CACHE_OVERRIDE",
                    "I2P_DISABLE_HTTP_KEEPALIVE_OVERRIDE", "I2P_DISABLE_TIMEZONE_OVERRIDE",
                    "I2P_DISABLE_OUTPUT_OVERRIDE"}) System.setProperty(property, "true");
            System.setProperty("i2p.dir.migrate", "false");
            System.setProperty("jbigi.enable", "false");
            phase = "pinned-classes";
            require(SystemVersion.isAndroid(), "Upstream Android detection failed");
            require(BuildConfig.I2P_RUNTIME_VERSION.equals(CoreVersion.getVersion())
                    && BuildConfig.I2P_RUNTIME_VERSION.equals(RouterVersion.VERSION), "Wrong pinned version");
            require(!NativeBigInteger.isNative(), "Native jbigi unexpectedly active");
            Set<String> socketsBefore = socketDescriptors();
            phase = "router-constructor";
            require(CONSTRUCTIONS.incrementAndGet() == 1, "Second local router refused");
            router = new Router(properties);
            router.setKillVMOnEnd(false);
            RouterContext owner = router.getContext();
            require(I2PAppContext.getGlobalContext() == owner, "Wrong global router context");
            require(router.getNetworkID() == 3, "Public network identity selected");
            phase = "real-router-startup";
            // runRouter alone owns initAll and StartupJob/client startup.
            router.runRouter();
            requireClass(owner.netDbSegmentor(), "net.i2p.router.networkdb.kademlia.FloodfillNetworkDatabaseSegmentor");
            requireClass(owner.peerManager(), "net.i2p.router.peermanager.PeerManagerFacadeImpl");
            requireClass(owner.tunnelManager(), "net.i2p.router.tunnel.pool.TunnelPoolManager");
            requireClass(owner.commSystem(), "net.i2p.router.transport.CommSystemFacadeImpl");
            requireClass(owner.clientManager(), "net.i2p.router.client.ClientManagerFacadeImpl");
            while (router.getRouterInfo() == null || !owner.clientManager().isAlive()
                    || !owner.netDb().isInitialized()) Thread.sleep(25);
            require(router.getRouterInfo().isValid(), "Generated RouterInfo invalid");
            require(new File(root, "router.info").isFile(), "Owned RouterInfo output missing");
            require(new File(root, "router.keys.dat").isFile(), "Owned identity output missing");
            assertControls(owner, router, socketsBefore);
            result.putBoolean("realSubsystems", true);
            result.putLong("startupMs", SystemClock.elapsedRealtime() - started);

            authority.enter(SESSION_A);
            phase = "session-a-options";
            final var clientOptions = sessionProperties(context);
            phase = "session-a-manager";
            client = I2PSocketManagerFactory.createDisconnectedManager(null, null, 0,
                    lifetime ? I2pSessionProbeAccess.options(clientOptions) : clientOptions, IncomingConnectionFilter.DENY);
            if (lifetime) {
                phase = "session-a-lifetime-receipt";
                lifetimeProbe = new I2pSessionLifetimeProbe(root, client);
            }
            phase = "session-a-listeners";
            I2PSocketManager.DisconnectListener lost = () -> {
                if (!cleaningUp.get()) authority.disconnected();
            };
            client.addDisconnectListener(lost);
            phase = "session-a-connect";
            if (lifetimeProbe != null) lifetimeProbe.session.connectInitial();
            else client.getSession().connect(); // One call; independent process authority bounds upstream wait.
            phase = "session-a-admission";
            Destination clientDestination = client.getSession().getMyDestination();
            assertSession(owner, client, socketsBefore, router);

            authority.enter(SESSION_B);
            phase = "session-b";
            server = I2PSocketManagerFactory.createDisconnectedManager(null, null, 0,
                    sessionProperties(context), destination -> clientDestination.equals(destination));
            server.addDisconnectListener(lost);
            server.getSession().connect();
            Destination serverDestination = server.getSession().getMyDestination();
            require(!clientDestination.equals(serverDestination), "Destinations are not distinct");
            assertSession(owner, server, socketsBefore, router);
            require(owner.clientManager().listClients().size() == 2, "Expected exactly two clients");
            result.putBoolean("connectedSessions", true);

            authority.enter(EXCHANGE);
            phase = "actual-dual-client-ecies";
            assertFullEcies(owner, clientDestination, serverDestination);
            assertControls(owner, router, socketsBefore);
            result.putBoolean("registeredDualKeyManagers", true);
            result.putBoolean("dualSignedLocalLeaseSets", true);
            result.putBoolean("fullEciesPayloads", true);
            result.putBoolean("eciesTamperRefused", true);
            result.putBoolean("eciesPostTamperPayload", true);
            phase = "local-duplex-exchange";
            listener = server.getServerSocket(); // I2P stream accept only; no native ServerSocket shim.
            listener.setSoTimeout(10000);
            final I2PServerSocket serverListener = listener;
            final var fixtureFailure = new AtomicReference<Throwable>();
            final var fixtureDone = new CountDownLatch(1);
            fixture = new Thread(() -> {
                checkpoint(fixtureCheckpoint, "fixture", "accept-enter", started);
                try (var resource = new CheckpointSocket(serverListener.accept(),
                        fixtureCheckpoint, fixtureBeforeClose, "fixture", started)) {
                    I2PSocket incoming = resource.socket;
                    checkpoint(fixtureCheckpoint, "fixture", "accept-returned", started);
                    require(serverDestination.equals(incoming.getThisDestination())
                            && clientDestination.equals(incoming.getPeerDestination()), "Wrong fixture identity");
                    require(incoming.getLocalPort() == SERVER_PORT
                            && incoming.getPort() == CLIENT_PORT, "Wrong fixture ports");
                    incoming.setReadTimeout(10000);
                    var incomingOptions = incoming.getOptions();
                    incomingOptions.setWriteTimeout(10000);
                    incomingOptions.setMaxBufferSize(16384);
                    incoming.setOptions(incomingOptions);
                    checkpoint(fixtureCheckpoint, "fixture", "request-read-enter", started);
                    require(Arrays.equals(REQUEST, readExact(incoming.getInputStream(), REQUEST.length)),
                            "Wrong request bytes");
                    checkpoint(fixtureCheckpoint, "fixture", "request-read-exact", started);
                    checkpoint(fixtureCheckpoint, "fixture", "response-write-enter", started);
                    incoming.getOutputStream().write(RESPONSE);
                    checkpoint(fixtureCheckpoint, "fixture", "response-write-returned", started);
                    checkpoint(fixtureCheckpoint, "fixture", "response-flush-enter", started);
                    incoming.getOutputStream().flush();
                    checkpoint(fixtureCheckpoint, "fixture", "response-flush-returned", started);
                    if (processStop) {
                        checkpoint(fixtureCheckpoint, "fixture", "output-close-enter", started);
                        incoming.getOutputStream().close();
                        checkpoint(fixtureCheckpoint, "fixture", "output-close-returned", started);
                    }
                } catch (Throwable failure) {
                    Log.i(I2pOfflineProbe.TAG, "local fixture failure checkpoint="
                            + fixtureCheckpoint.get() + " beforeClose=" + fixtureBeforeClose.get()
                            + " failure=" + failure.getClass().getName()
                            + " cause=" + causeClass(failure) + " elapsedMs="
                            + (SystemClock.elapsedRealtime() - started) + " pid=" + Process.myPid());
                    fixtureFailure.set(failure);
                } finally {
                    if (fixtureFailure.get() == null)
                        checkpoint(fixtureCheckpoint, "fixture", "done", started);
                    fixtureDone.countDown();
                }
            }, "p046-local-fixture");
            fixture.start();
            require(!client.getSession().isClosed() && !server.getSession().isClosed(),
                    "Session retired before stream; no automatic reconnect authorized");
            var options = client.buildOptions();
            options.setConnectTimeout(10000);
            options.setReadTimeout(10000);
            options.setWriteTimeout(10000);
            options.setMaxBufferSize(16384);
            options.setPort(SERVER_PORT);
            options.setLocalPort(CLIENT_PORT);
            checkpoint(clientCheckpoint, "client", "connect-enter", started);
            try (var resource = new CheckpointSocket(lifetimeProbe == null ? client.connect(serverDestination, options)
                    : lifetimeProbe.session.connect(serverDestination, options),
                    clientCheckpoint, clientBeforeClose, "client", started)) {
                I2PSocket outgoing = resource.socket;
                checkpoint(clientCheckpoint, "client", "connect-returned", started);
                require(serverDestination.equals(outgoing.getPeerDestination())
                        && clientDestination.equals(outgoing.getThisDestination()), "Wrong client identity");
                require(outgoing.getPort() == SERVER_PORT && outgoing.getLocalPort() == CLIENT_PORT,
                        "Wrong client ports");
                checkpoint(clientCheckpoint, "client", "request-write-enter", started);
                outgoing.getOutputStream().write(REQUEST);
                checkpoint(clientCheckpoint, "client", "request-write-returned", started);
                checkpoint(clientCheckpoint, "client", "request-flush-enter", started);
                outgoing.getOutputStream().flush();
                checkpoint(clientCheckpoint, "client", "request-flush-returned", started);
                checkpoint(clientCheckpoint, "client", "response-read-enter", started);
                require(Arrays.equals(RESPONSE, readExact(outgoing.getInputStream(), RESPONSE.length)),
                        "Wrong response bytes");
                checkpoint(clientCheckpoint, "client", "response-read-exact", started);
                checkpoint(clientCheckpoint, "client", "eof-read-enter", started);
                require(outgoing.getInputStream().read() == -1, "Extra response bytes or missing EOF");
                checkpoint(clientCheckpoint, "client", "eof-received", started);
            }
            checkpoint(clientCheckpoint, "client", "fixture-await-enter", started);
            require(fixtureDone.await(10, TimeUnit.SECONDS), "Fixture failed to finish");
            checkpoint(clientCheckpoint, "client", "fixture-await-completed", started);
            if (fixtureFailure.get() != null) throw fixtureFailure.get();
            fixture.join();
            if (transport) {
                phase = "local-production-stream-connector";
                I2pTransportProbe.run(client, server, listener, result,
                        lifetimeProbe == null ? null : lifetimeProbe.session);
            }
            assertControls(owner, router, socketsBefore);
            if (lifetimeProbe != null) {
                final var readyProbe = lifetimeProbe;
                authority.lifetimeFault(() -> readyProbe.rejectRouterDuringConnect(owner, serverDestination));
                result.putBoolean("lifetimeFixtureReady", true);
            }
            result.putBoolean("duplexExchange", true);
            result.putInt("requestBytes", REQUEST.length);
            result.putInt("responseBytes", RESPONSE.length);
            result.putInt("destinationPort", SERVER_PORT);
            result.putInt("clients", owner.clientManager().listClients().size());
            result.putInt("additionalSocketDescriptors", 0);
            result.putBoolean("passed", true);
            phase = "complete-local-startup-cell";
        } catch (Throwable failure) {
            Log.i(I2pOfflineProbe.TAG, "local failure checkpoints client=" + clientCheckpoint.get()
                    + " clientBeforeClose=" + clientBeforeClose.get()
                    + " fixture=" + fixtureCheckpoint.get()
                    + " fixtureBeforeClose=" + fixtureBeforeClose.get() + " elapsedMs="
                    + (SystemClock.elapsedRealtime() - started) + " pid=" + Process.myPid());
            recordFailure(result, phase, failure);
        } finally {
            // Process Stop closes generation admission before any handle cleanup.
            // The legacy cell retains its original shutdown/assertion path.
            if (processStop) authority.invalidateAdmission();
            authority.enter(CLEANUP);
            cleaningUp.set(true);
            try {
                if (lifetimeProbe != null) {
                    if (!result.getBoolean("passed")) lifetimeProbe.session.stop();
                    // The guarded manager cannot be destroyed/reconnected. Private death owns all handles.
                    result.putBoolean("ownedUntilPrivateRetirement", true);
                } else {
                    if (listener != null) listener.close();
                    if (fixture != null) fixture.join();
                    if (client != null) client.destroySocketManager();
                    if (server != null) server.destroySocketManager();
                }
                if (processStop) {
                    result.putBoolean("ordinaryHandlesClosed", lifetimeProbe == null);
                } else {
                    if (router != null) router.shutdown(Router.EXIT_HARD);
                    result.putBoolean("shutdownReturned", true); // Still not proof of graceful production Stop.
                }
            } catch (Throwable failure) {
                if (result.getBoolean("passed") || !result.containsKey("failureClass"))
                    recordFailure(result, "cleanup", failure);
            }
            authority.complete();
        }
        if (!result.containsKey("phase")) result.putString("phase", phase);
        result.putLong("elapsedMs", SystemClock.elapsedRealtime() - started);
        if (processStop) {
            // This is only an exchange observation. Parent admits Stop after death.
            result.putBoolean("exchangeComplete", result.getBoolean("passed")
                    && (result.getBoolean("ordinaryHandlesClosed") || result.getBoolean("ownedUntilPrivateRetirement")));
            result.remove("passed");
            result.putBoolean("processStopObservation", true);
            result.putBoolean("routerShutdownInvoked", false);
            if (result.getBoolean("exchangeComplete")) result.putString("phase", "process-stop-exchange-complete");
            Log.i(I2pOfflineProbe.TAG, "process-stop exchange observation="
                    + result.getBoolean("exchangeComplete") + " phase=" + result.getString("phase")
                    + " failure=" + result.getString("failureClass", "none")
                    + " elapsedMs=" + result.getLong("elapsedMs") + " pid=" + Process.myPid());
            return result;
        }
        Log.i(I2pOfflineProbe.TAG, "local startup result=" + result.getBoolean("passed")
                + " phase=" + result.getString("phase") + " failure="
                + result.getString("failureClass", "none") + " cause="
                + result.getString("causeClass", "none") + " elapsedMs="
                + result.getLong("elapsedMs") + " pid=" + Process.myPid());
        return result;
    }

    private static Properties sessionProperties(Context context) throws Exception {
        var properties = new Properties();
        try (var input = context.getAssets().open("i2p-local-startup/session.properties")) {
            properties.load(input);
        }
        return properties;
    }

    private static void assertSession(RouterContext owner, I2PSocketManager manager,
                                      Set<String> socketsBefore, Router router) throws Exception {
        require(!manager.getSession().isClosed(), "Session did not connect");
        Destination destination = manager.getSession().getMyDestination();
        require(owner.clientManager().isLocal(destination), "Session not registered in owned router");
        require(!owner.clientManager().shouldPublishLeaseSet(destination.calculateHash()),
                "Fixture LeaseSet publication enabled");
        var tunnels = owner.tunnelManager();
        assertPool(tunnels.getInboundSettings(destination.calculateHash()), true);
        assertPool(tunnels.getOutboundSettings(destination.calculateHash()), true);
        var inbound = tunnels.selectInboundTunnel(destination.calculateHash());
        var outbound = tunnels.selectOutboundTunnel(destination.calculateHash());
        var leaseSet = owner.clientNetDb(destination.calculateHash()).lookupLeaseSetLocally(destination.calculateHash());
        // I2CP queues and the delayed outbound pool may still be finishing after connect returns.
        // Observe under this session's independent phase deadline; never retry connect/build.
        while (inbound == null || outbound == null || leaseSet == null) {
            require(!manager.getSession().isClosed(), "Session retired during admission");
            Thread.sleep(10);
            inbound = tunnels.selectInboundTunnel(destination.calculateHash());
            outbound = tunnels.selectOutboundTunnel(destination.calculateHash());
            leaseSet = owner.clientNetDb(destination.calculateHash()).lookupLeaseSetLocally(destination.calculateHash());
        }
        require(inbound != null && inbound.getLength() == 1
                && outbound != null && outbound.getLength() == 1
                && router.getRouterHash().equals(inbound.getPeer(0))
                && router.getRouterHash().equals(outbound.getPeer(0)), "Actual client zero-hop tunnels missing");
        require(destination.equals(leaseSet.getDestination()), "Actual local LeaseSet identity mismatch");
        var config = owner.clientManager().getClientSessionConfig(destination);
        require(config != null && "4,0".equals(config.getOptions().getProperty("i2cp.leaseSetEncType")),
                "Actual registered session dual option missing");
        var keys = owner.keyManager().getKeys(destination);
        var expected = new HashSet<>(Arrays.asList(EncType.ECIES_X25519, EncType.ELGAMAL_2048));
        require(keys != null && expected.equals(keys.getSupportedEncryption()), "Actual registered dual keys missing");
        require(keys.getDecryptionKey(EncType.ECIES_X25519) != null
                && keys.getDecryptionKey(EncType.ELGAMAL_2048) != null, "Actual private key overlap missing");
        var sessionKeys = owner.clientManager().getClientSessionKeyManager(destination.calculateHash());
        require(sessionKeys instanceof MuxedSKM, "Actual client MuxedSKM missing");
        var muxed = (MuxedSKM) sessionKeys;
        require(muxed.getECSKM() != null && muxed.getElgSKM() != null, "Actual MuxedSKM components missing");
        require(leaseSet instanceof LeaseSet2 && leaseSet.verifySignature(), "Actual signed LeaseSet2 missing");
        var dual = (LeaseSet2) leaseSet;
        require(dual.getEncryptionKeys().size() == 2, "Actual LS2 does not contain exactly two keys");
        for (var type : expected) {
            var selected = dual.getEncryptionKey(java.util.Collections.singleton(type));
            require(selected != null && type == selected.getType()
                    && selected.equals(owner.keyGenerator().getPublicKey(keys.getDecryptionKey(type))),
                    "Actual LS2 public/private key mismatch");
        }
        assertControls(owner, router, socketsBefore);
    }

    /** Actual engine plus registered client key managers; no extra Router, SKM or transport. */
    private static void assertFullEcies(RouterContext owner, Destination a, Destination b) throws Exception {
        final long deadline = SystemClock.elapsedRealtime() + 2000;
        // These are direct crypto calls, not dispatched garlic messages or an HTTP/peer probe.
        eciesPayload(owner, a, b, "owned full-engine forward", false, true, deadline);
        eciesPayload(owner, b, a, "owned full-engine reverse", false, false, deadline);
        eciesPayload(owner, a, b, "owned full-engine tamper", true, false, deadline);
        // Fresh ciphertext after the refused tag: never reuse a consumed packet/tag.
        eciesPayload(owner, a, b, "owned full-engine after refusal", false, true, deadline);
    }

    private static void eciesPayload(RouterContext owner, Destination from, Destination to,
                                     String payload, boolean tamper, boolean useMuxed,
                                     long deadline) throws Exception {
        require(SystemClock.elapsedRealtime() < deadline, "Full ECIES successful-return budget expired");
        var senderKeys = owner.keyManager().getKeys(from);
        var receiverKeys = owner.keyManager().getKeys(to);
        var sender = (MuxedSKM) owner.clientManager().getClientSessionKeyManager(from.calculateHash());
        var receiver = (MuxedSKM) owner.clientManager().getClientSessionKeyManager(to.calculateHash());
        byte[] expected = payload.getBytes(StandardCharsets.US_ASCII);
        var message = new DataMessage(owner);
        message.setData(expected);
        var clove = new GarlicClove(owner);
        clove.setData(message);
        clove.setInstructions(DeliveryInstructions.LOCAL);
        clove.setCertificate(Certificate.NULL_CERT);
        clove.setCloveId(tamper ? 103 : (useMuxed ? 104 : 102));
        clove.setExpiration(owner.clock().now() + 30000);
        var cloves = new CloveSet(new GarlicClove[]{clove}, Certificate.NULL_CERT,
                clove.getCloveId(), clove.getExpiration());
        var target = owner.keyGenerator().getPublicKey(receiverKeys.getDecryptionKey(EncType.ECIES_X25519));
        var engine = owner.eciesEngine();
        require(engine != null, "Owned context ECIES engine missing");
        byte[] encrypted = engine.encrypt(cloves, target, to,
                senderKeys.getDecryptionKey(EncType.ECIES_X25519), sender.getECSKM(), null);
        require(encrypted != null && encrypted.length > expected.length && encrypted.length <= 4096,
                "Actual ECIES encryption failed or exceeded fixture bound");
        if (tamper) encrypted[encrypted.length - 1] ^= 1;
        CloveSet decrypted = useMuxed
                ? engine.decrypt(encrypted, receiverKeys.getDecryptionKey(EncType.ELGAMAL_2048),
                        receiverKeys.getDecryptionKey(EncType.ECIES_X25519), receiver)
                : engine.decrypt(encrypted, receiverKeys.getDecryptionKey(EncType.ECIES_X25519), receiver.getECSKM());
        require(SystemClock.elapsedRealtime() < deadline, "Full ECIES successful-return budget expired");
        if (tamper) {
            // Public engine reports refusal as null or its zero-clove sentinel.
            require(decrypted == null || decrypted.getCloveCount() == 0, "Tampered full ECIES payload accepted");
        } else {
            require(decrypted != null && decrypted.getCloveCount() == 1
                    && decrypted.getClove(0).getData() instanceof DataMessage, "Actual ECIES payload missing");
            require(Arrays.equals(expected, ((DataMessage) decrypted.getClove(0).getData()).getData()),
                    "Actual ECIES plaintext bytes mismatch");
        }
    }

    private static void assertControls(RouterContext owner, Router router,
                                       Set<String> socketsBefore) throws Exception {
        for (String control : new String[]{"i2p.dummyClientFacade", "i2p.dummyNetDb", "i2p.dummyPeerManager",
                "i2p.dummyTunnelManager", "i2p.vmCommSystem", "i2np.udp.enable", "i2np.ntcp.enable",
                "i2np.upnp.enable", "routerconsole.geoip.enable", "i2cp.disableLoopback"})
            require("false".equals(owner.getProperty(control)), "Required disabled control absent");
        for (String control : new String[]{"time.disabled", "router.reseedDisable", "i2cp.disableInterface"})
            require("true".equals(owner.getProperty(control)), "Required enabled control absent");
        require(((RouterTimestamper) ((RouterClock) owner.clock()).getTimestamper()).getIsDisabled(),
                "SNTP enabled");
        require(router.getRouterInfo().getAddresses().isEmpty()
                && owner.commSystem().getTransports().isEmpty()
                && owner.commSystem().countActivePeers() == 0
                && owner.commSystem().getEstablished().isEmpty(), "Transport address or peer present");
        for (var peer : owner.netDb().getAllRouters())
            require(peer.equals(router.getRouterHash()), "Unowned netdb peer present");
        require(!owner.netDb().reseedChecker().inProgress(), "Reseed unexpectedly started");
        assertPool(owner.tunnelManager().getInboundSettings(), false);
        assertPool(owner.tunnelManager().getOutboundSettings(), false);
        require(socketsBefore.containsAll(socketDescriptors()), "New socket descriptor present");
    }

    private static void assertPool(TunnelPoolSettings pool, boolean client) {
        require(pool != null && pool.getLength() == 0 && pool.getLengthVariance() == 0
                && pool.getQuantity() == 1 && pool.getBackupQuantity() == 0
                && (!client || pool.getAllowZeroHop()), "Zero-hop pool controls missing");
    }

    private static Set<String> socketDescriptors() throws Exception {
        var files = new File("/proc/self/fd").listFiles();
        require(files != null, "Cannot inspect own descriptor inventory");
        var sockets = new HashSet<String>();
        for (var descriptor : files) {
            try {
                String target = Os.readlink(descriptor.getAbsolutePath());
                if (target.startsWith("socket:[")) sockets.add(target);
            } catch (ErrnoException failure) {
                if (failure.errno != OsConstants.ENOENT && failure.errno != OsConstants.EBADF) throw failure;
            }
        }
        return sockets;
    }

    private static byte[] readExact(InputStream input, int length) throws Exception {
        require(length > 0 && length <= 1024, "Fixture bound invalid");
        byte[] bytes = new byte[length];
        int offset = 0;
        while (offset < length) {
            int count = input.read(bytes, offset, length - offset);
            require(count > 0, "Fixture ended before exact byte count");
            offset += count;
        }
        return bytes;
    }

    private static void recordFailure(Bundle result, String phase, Throwable failure) {
        result.putBoolean("passed", false);
        result.putString("phase", phase);
        result.putString("failureClass", failure.getClass().getName());
        result.putString("causeClass", causeClass(failure));
        Log.i(I2pOfflineProbe.TAG, "local first failure phase=" + phase + " failure="
                + result.getString("failureClass") + " cause=" + result.getString("causeClass"));
    }

    private static void checkpoint(AtomicReference<String> state, String thread,
                                   String next, long started) {
        state.set(next);
        Log.i(I2pOfflineProbe.TAG, "local checkpoint thread=" + thread + " stage=" + next
                + " elapsedMs=" + (SystemClock.elapsedRealtime() - started)
                + " pid=" + Process.myPid());
    }

    /** Retains try-with-resources close/suppression and the original socket close operation. */
    private static final class CheckpointSocket implements AutoCloseable {
        final I2PSocket socket;
        private final AtomicReference<String> state;
        private final AtomicReference<String> beforeClose;
        private final String thread;
        private final long started;

        CheckpointSocket(I2PSocket socket, AtomicReference<String> state,
                         AtomicReference<String> beforeClose, String thread, long started) {
            this.socket = socket;
            this.state = state;
            this.beforeClose = beforeClose;
            this.thread = thread;
            this.started = started;
        }

        @Override public void close() throws IOException {
            if (socket != null) {
                beforeClose.set(state.get());
                checkpoint(state, thread, "socket-close-enter", started);
                socket.close();
                checkpoint(state, thread, "socket-close-returned", started);
            }
        }
    }

    private static String causeClass(Throwable failure) {
        Throwable cause = failure;
        for (int i = 0; i < 4 && cause.getCause() != null; i++) cause = cause.getCause();
        return cause.getClass().getName();
    }

    private static void requireClass(Object value, String expected) {
        require(value.getClass().getName().equals(expected), "Wrong real subsystem");
    }

    private static void require(boolean condition, String diagnostic) {
        if (!condition) throw new IllegalStateException(diagnostic);
    }
}
