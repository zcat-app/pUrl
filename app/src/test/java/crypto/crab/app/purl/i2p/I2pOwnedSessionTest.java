package crypto.crab.app.purl.i2p;

import net.i2p.client.I2PSession;
import net.i2p.client.I2PSessionException;
import net.i2p.client.I2PSessionListener;
import net.i2p.client.streaming.I2PSocket;
import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.client.streaming.I2PSocketOptions;
import org.junit.Test;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** Ownership/dispatch invariants only. Real upstream ordering and process death remain device gates. */
public final class I2pOwnedSessionTest {
    @Test public void constructionPinsIndependentOptionsAndDoesNotConnectOrReplaceStreamingListener() throws Exception {
        final var fake = new Fake();
        final var defaults = new Properties(); defaults.setProperty("inbound.length", "2");
        final var supplied = new Properties(defaults);
        supplied.setProperty("i2p.streaming.enforceProtocol", "false");
        supplied.setProperty("i2cp.closeOnIdle", "true"); supplied.setProperty("i2cp.reduceOnIdle", "true");
        final var copied = new AtomicReference<Properties>();
        final var owned = I2pOwnedSession.create(supplied, () -> true, reason -> { throw new Retired(); }, options -> {
            copied.set(options); return fake.manager;
        });
        supplied.clear(); defaults.clear();
        assertEquals("2", copied.get().getProperty("inbound.length"));
        assertEquals("true", copied.get().getProperty("i2p.streaming.enforceProtocol"));
        assertEquals("false", copied.get().getProperty("i2cp.closeOnIdle"));
        assertEquals("false", copied.get().getProperty("i2cp.reduceOnIdle"));
        assertEquals("-1", copied.get().getProperty("i2p.streaming.connectDelay"));
        assertEquals(254, fake.protocol); assertEquals(0, fake.port); assertNotNull(fake.listener);
        assertEquals(0, fake.initialConnects.get()); assertFalse(owned.isCurrent());
        refused(owned::options); refused(() -> owned.lookup("x", 10)); refused(() -> owned.connect(null, fake.options));
        assertEquals(0, fake.lookups.get()); assertEquals(0, fake.streamConnects.get());
        owned.connectInitial(); assertTrue(owned.isCurrent());
        refused(owned::connectInitial); assertEquals(1, fake.initialConnects.get());
    }

    @Test public void staleConstructionCreatesNoManagerAndStartupFailureIsTerminal() throws Exception {
        final var calls = new AtomicInteger();
        refused(() -> I2pOwnedSession.create(new Properties(), () -> false, reason -> { throw new Retired(); },
                options -> { calls.incrementAndGet(); return new Fake().manager; }));
        assertEquals(0, calls.get());
        final var fake = new Fake(); fake.failInitial = true;
        final var reason = new AtomicReference<I2pOwnedSession.Reason>();
        final var owned = new I2pOwnedSession(fake.manager, () -> true, why -> { reason.set(why); throw new Retired(); });
        terminated(owned::connectInitial);
        assertEquals(I2pOwnedSession.Reason.START_FAILED, reason.get());
        assertFalse(owned.isCurrent()); refused(owned::connectInitial); assertEquals(1, fake.initialConnects.get());
    }

    @Test public void errorAndDisconnectAlwaysRetireEvenWhileFirstRetirementIsBlocked() throws Exception {
        final var fake = new Fake();
        final var first = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var calls = new AtomicInteger();
        final var owned = new I2pOwnedSession(fake.manager, () -> true, why -> {
            if (calls.incrementAndGet() == 1) {
                first.countDown();
                try { if (!release.await(2, TimeUnit.SECONDS)) throw new AssertionError("Test release missing"); }
                catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
            }
            throw new Retired();
        });
        owned.connectInitial();
        final var error = new AtomicReference<Throwable>();
        final var thread = new Thread(() -> {
            try { fake.listener.errorOccurred(fake.session, "rejection", new IOException()); }
            catch (Retired expected) { }
            catch (Throwable failure) { error.set(failure); }
        });
        thread.start();
        try {
            assertTrue(first.await(1, TimeUnit.SECONDS)); assertFalse(owned.isCurrent());
            terminated(() -> fake.listener.disconnected(fake.session));
            terminated(fake.managerLost::sessionDisconnected);
            assertEquals(3, calls.get()); refused(owned::connectInitial);
            refused(() -> owned.connect(null, fake.options)); assertEquals(0, fake.streamConnects.get());
        } finally { release.countDown(); thread.join(2000); }
        assertFalse(thread.isAlive()); assertNull(error.get());
    }

    @Test public void returningRetirementCannotReturnToCallerAsSuccessfulCallback() throws Exception {
        final var fake = new Fake(); final var calls = new AtomicInteger();
        final var owned = new I2pOwnedSession(fake.manager, () -> true, why -> calls.incrementAndGet());
        owned.connectInitial();
        try { fake.listener.errorOccurred(fake.session, "error", null); fail(); }
        catch (IllegalStateException expected) { }
        assertEquals(1, calls.get()); assertFalse(owned.isCurrent());
        refused(owned::connectInitial);
    }

    @Test public void generationLossResetsLateStreamAndNeverReconnects() throws Exception {
        final var fake = new Fake(); final var current = new AtomicBoolean(true);
        final var owned = new I2pOwnedSession(fake.manager, current::get, why -> { throw new Retired(); });
        owned.connectInitial();
        fake.duringStream = () -> current.set(false);
        refused(() -> owned.connect(null, fake.options));
        assertEquals(1, fake.resets.get()); assertEquals(1, fake.streamConnects.get());
        refused(() -> owned.lookup("x", 10)); assertEquals(0, fake.lookups.get());
        current.set(true); assertFalse(owned.isCurrent());
        refused(() -> owned.connect(null, fake.options));
        refused(owned::connectInitial); assertEquals(1, fake.initialConnects.get());
    }

    @Test public void closedSessionObservationTerminatesBeforeManagerCanAutoConnect() throws Exception {
        final var fake = new Fake(); final var reason = new AtomicReference<I2pOwnedSession.Reason>();
        final var owned = new I2pOwnedSession(fake.manager, () -> true, why -> { reason.set(why); throw new Retired(); });
        owned.connectInitial(); fake.closed = true;
        terminated(() -> owned.connect(null, fake.options));
        assertEquals(I2pOwnedSession.Reason.SESSION_DISCONNECTED, reason.get());
        assertEquals(0, fake.streamConnects.get()); assertEquals(1, fake.initialConnects.get());
    }

    private interface Work { void run() throws Exception; }
    private static void refused(Work work) throws Exception {
        try { work.run(); fail("Expected local refusal"); } catch (IOException expected) { }
    }
    private static void terminated(Work work) throws Exception {
        try { work.run(); fail("Retirement must not return"); } catch (Retired expected) { }
    }
    private static final class Retired extends Error { }

    private static final class Fake {
        final AtomicInteger initialConnects = new AtomicInteger(), lookups = new AtomicInteger(),
                streamConnects = new AtomicInteger(), resets = new AtomicInteger();
        boolean closed = true, failInitial;
        int protocol, port;
        I2PSessionListener listener;
        I2PSocketManager.DisconnectListener managerLost;
        Runnable duringStream = () -> { };
        final I2PSocketOptions options = (I2PSocketOptions) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{I2PSocketOptions.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getLocalPort")) return 0;
                    throw new AssertionError(method);
                });
        final I2PSession session = (I2PSession) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{I2PSession.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isClosed": return closed;
                        case "addSessionListener":
                            listener = (I2PSessionListener) args[0]; protocol = (int) args[1]; port = (int) args[2]; return null;
                        case "connect": initialConnects.incrementAndGet();
                            if (failInitial) throw new I2PSessionException("initial failure"); closed = false; return null;
                        case "lookupDest": lookups.incrementAndGet(); return null;
                        default: throw new AssertionError("Unexpected session method: " + method);
                    }
                });
        final I2PSocketManager manager = (I2PSocketManager) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{I2PSocketManager.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getSession": return session;
                        case "isDestroyed": return false;
                        case "getSubsessions": return Collections.emptyList();
                        case "getDefaultOptions": return options;
                        case "addDisconnectListener": managerLost = (I2PSocketManager.DisconnectListener) args[0]; return null;
                        case "buildOptions": return options;
                        case "connect": streamConnects.incrementAndGet(); duringStream.run();
                            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{I2PSocket.class},
                                    (socket, operation, values) -> {
                                        if (operation.getName().equals("reset")) { resets.incrementAndGet(); return null; }
                                        throw new AssertionError(operation);
                                    });
                        default: throw new AssertionError("Unexpected manager method: " + method);
                    }
                });
    }
}
