package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import net.i2p.client.streaming.I2PSocket;
import net.i2p.client.streaming.I2PSocketOptions;
import net.i2p.data.Base64;
import net.i2p.data.Destination;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Deterministic public-API doubles, no router/network; actual I2P EOF/reset is a device gate. */
public final class I2pRouteConnectorTest {
    private static Destination destination(final int discriminator) throws Exception {
        final var bytes = new byte[387]; bytes[0] = (byte) discriminator;
        return new Destination(Base64.encode(bytes)); // fixed public key/certificate shape, no private keys
    }
    private static String b32(final Destination destination) { return destination.toBase32(); }

    @Test public void exactPolicyAndSnapshotRefuseUntrustedAliasesAndMalformedB32() throws Exception {
        final var target = destination(1);
        final var original = new HashMap<String, String>(); original.put("accepted.i2p", target.toBase64());
        final var policy = new I2pRoutePolicy(9, original); original.clear();
        assertEquals(9, policy.namingGeneration()); assertEquals("accepted.i2p", policy.admit("accepted.i2p", 80));
        assertEquals(b32(target), policy.admit(b32(target), 443));
        for (final var host : new String[]{"ACCEPTED.i2p", "accepted.i2p.", "sub.accepted.i2p", "other.i2p",
                "example.com", "a.onion", "127.0.0.1", "::1", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaab.b32.i2p"})
            assertNull(host, policy.admit(host, 80));
        assertNull(policy.admit(b32(target), 8080));
        assertNotSame(policy.mapped("accepted.i2p"), policy.mapped("accepted.i2p"));
        assertEquals(target, policy.mapped("accepted.i2p"));
        for (final var name : new String[]{b32(target), "UPPER.i2p", "name.i2p."}) {
            try { new I2pRoutePolicy(1, Collections.singletonMap(name, target.toBase64())); fail("Invalid mapping name"); }
            catch (IllegalArgumentException expected) { }
        }
        final var unsupported = new byte[387]; unsupported[384] = 1; // hashcash certificate is not admitted
        for (final var text : new String[]{"invalid", Base64.encode(unsupported), target.toBase64() + "A"}) {
            try { new I2pRoutePolicy(1, Collections.singletonMap("accepted.i2p", text)); fail("Invalid Destination"); }
            catch (IllegalArgumentException expected) { }
        }
    }

    @Test public void rejectedTargetAndStaleAuthorityCauseZeroLookupOptionsOrConnect() throws Exception {
        final var backend = new Fake(destination(1)); final var owner = new Owner();
        final var connector = new I2pRouteConnector(new I2pRoutePolicy(1, Collections.emptyMap()), backend);
        for (final var host : new String[]{"example.com", "unknown.i2p", "127.0.0.1"}) refuse(() -> connector.connect(host, 80, owner));
        assertNull(owner.pending); assertEquals(0, backend.lookups.get()); assertEquals(0, backend.options.get());
        owner.current.set(false); refuse(() -> connector.connect(b32(backend.destination), 80, owner));
        assertEquals(0, backend.lookups.get()); assertEquals(0, backend.connects.get());
    }

    @Test public void unsupportedPortsRefuseBothNamesBeforeAnyDestinationAcquisition() throws Exception {
        final var backend = new Fake(destination(1));
        final var connector = new I2pRouteConnector(new I2pRoutePolicy(1,
                Collections.singletonMap("accepted.i2p", backend.destination.toBase64())), backend);
        for (final var host : new String[]{b32(backend.destination), "accepted.i2p"}) for (final int port : new int[]{0, 81, 4444, 65536}) {
            final var owner = new Owner();
            refuse(() -> connector.connect(host, port, owner));
            assertNull(owner.pending);
        }
        assertEquals(0, backend.lookups.get()); assertEquals(0, backend.options.get());
        assertEquals(0, backend.connects.get()); assertEquals(0, backend.resets.get());
    }

    @Test public void b32MismatchAndGenerationLossAfterLookupNeverConnect() throws Exception {
        final var expected = destination(1); final var backend = new Fake(destination(2));
        final var connector = new I2pRouteConnector(new I2pRoutePolicy(1, Collections.emptyMap()), backend);
        refuse(() -> connector.connect(b32(expected), 80, new Owner()));
        assertEquals(1, backend.lookups.get()); assertEquals(0, backend.options.get()); assertEquals(0, backend.connects.get());
        backend.destination = expected; backend.onLookup = () -> backend.current.set(false);
        refuse(() -> connector.connect(b32(expected), 80, new Owner()));
        assertEquals(2, backend.lookups.get()); assertEquals(0, backend.connects.get());
    }

    @Test public void trustedMappingSkipsLookupAndCreatesIndependentOptions() throws Exception {
        final var backend = new Fake(destination(1));
        final var connector = new I2pRouteConnector(new I2pRoutePolicy(1,
                Collections.singletonMap("accepted.i2p", backend.destination.toBase64())), backend);
        for (final int port : new int[]{80, 443}) {
            final var owner = new Owner(); final var stream = connector.connect("accepted.i2p", port, owner);
            assertSame(owner.pending, stream); assertTrue(stream.isConnected());
            assertEquals(port, backend.last.get("Port")); assertEquals(0, backend.last.get("LocalPort"));
            assertEquals(30000L, backend.last.get("WriteTimeout")); assertEquals(-1L, backend.last.get("ReadTimeout"));
            assertEquals(16384, backend.last.get("MaxBufferSize")); assertEquals(1234L, backend.last.get("ConnectTimeout"));
            stream.output().write(new byte[]{0, (byte)255}); stream.finishOutput();
            assertTrue(backend.outputClosed.get()); assertArrayEquals(new byte[]{0, (byte)255}, backend.output.toByteArray());
            assertEquals(9, stream.input().read()); stream.abort(); assertTrue(stream.isClosed());
        }
        assertEquals(0, backend.lookups.get()); assertEquals(2, backend.options.get()); assertEquals(2, backend.connects.get());
        assertEquals(2, backend.resets.get());
    }

    @Test public void lateConnectAfterPendingAbortResetsWithoutPublishing() throws Exception {
        final var backend = new Fake(destination(1)); final var owner = new Owner();
        backend.onConnect = () -> { owner.current.set(false); owner.pending.abort(); };
        refuse(() -> new I2pRouteConnector(new I2pRoutePolicy(1, Collections.emptyMap()), backend)
                .connect(b32(backend.destination), 80, owner));
        assertEquals(1, backend.resets.get()); assertTrue(owner.pending.isClosed()); assertFalse(owner.pending.isConnected());
    }

    @Test public void wrongReturnedPeerOrPortIsResetAndCannotBeDelivered() throws Exception {
        final var backend = new Fake(destination(1)); backend.returnedPeer = destination(2);
        final var connector = new I2pRouteConnector(new I2pRoutePolicy(1, Collections.emptyMap()), backend);
        refuse(() -> connector.connect(b32(backend.destination), 80, new Owner())); assertEquals(1, backend.resets.get());
        backend.returnedPeer = backend.destination; backend.returnedPort = 8080;
        refuse(() -> connector.connect(b32(backend.destination), 80, new Owner())); assertEquals(2, backend.resets.get());
    }

    private interface Work { void run() throws Exception; }
    private static void refuse(final Work work) throws Exception {
        try { work.run(); fail("Expected refusal"); } catch (IOException expected) { }
    }
    private static final class Owner implements NativeRouteBroker.StreamOwner {
        final AtomicBoolean current = new AtomicBoolean(true); NativeRouteUpstream pending; boolean connect;
        @Override public boolean own(final NativeRouteUpstream stream) {
            if (!current.get() || pending != null) { stream.abort(); return false; } pending = stream; return true;
        }
        @Override public boolean isCurrent() { return current.get(); }
        @Override public boolean beginConnect() { if (!current.get() || connect) return false; connect = true; return true; }
        @Override public int remainingAcquisitionMs() throws IOException {
            if (!current.get()) throw new IOException("Retired"); return 1234;
        }
    }
    private static final class Fake implements I2pRouteConnector.Backend {
        Destination destination, returnedPeer; int returnedPort;
        final AtomicBoolean current = new AtomicBoolean(true), outputClosed = new AtomicBoolean();
        final AtomicInteger lookups = new AtomicInteger(), options = new AtomicInteger(), connects = new AtomicInteger(), resets = new AtomicInteger();
        Runnable onLookup = () -> { }, onConnect = () -> { };
        Map<String, Object> last;
        ByteArrayOutputStream output;
        Fake(final Destination destination) { this.destination = destination; }
        @Override public boolean current() { return current.get(); }
        @Override public Destination lookup(final String host, final long timeout) {
            assertTrue(timeout > 0 && timeout <= 30000); lookups.incrementAndGet(); onLookup.run(); return destination;
        }
        @Override public I2PSocketOptions options() {
            options.incrementAndGet(); final var values = new HashMap<String, Object>(); last = values;
            return (I2PSocketOptions) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{I2PSocketOptions.class},
                    (proxy, method, args) -> {
                        if (method.getName().startsWith("set")) { values.put(method.getName().substring(3), args[0]); return null; }
                        if (method.getName().startsWith("get")) return values.get(method.getName().substring(3));
                        throw new AssertionError("Unsupported options operation");
                    });
        }
        @Override public I2PSocket connect(final Destination target, final I2PSocketOptions selected) {
            connects.incrementAndGet(); assertEquals(destination, target); onConnect.run();
            outputClosed.set(false); final var closed = new AtomicBoolean();
            output = new ByteArrayOutputStream() { @Override public void close() { outputClosed.set(true); } };
            return (I2PSocket) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{I2PSocket.class},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "reset": resets.incrementAndGet(); closed.set(true); return null;
                            case "isClosed": return closed.get();
                            case "getPort": return returnedPort == 0 ? selected.getPort() : returnedPort;
                            case "getPeerDestination": return returnedPeer == null ? destination : returnedPeer;
                            case "getInputStream": return new ByteArrayInputStream(new byte[]{9});
                            case "getOutputStream": return output;
                            default: throw new AssertionError("Unsupported socket operation");
                        }
                    });
        }
    }
}
