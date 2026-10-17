package crypto.crab.app.purl.i2pfeasibility;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Faults and delivery orders for the same pure observer used by the process-Stop parent. */
public class I2pProcessStopBindingObserverTest {
    private static final String OWNED = "owned.test/owned.test.ProcessService";
    private static final String OTHER = "other.test/other.test.ProcessService";

    @Test public void terminalBeforeAnyConnectionPoisonsLaterAdmission() {
        var observer = new I2pProcessStopBindingObserver(OWNED);
        String failure = observer.bindingDied(OWNED);
        assertEquals("Binding died before normal explicit Stop", failure);
        assertEquals(failure, observer.connected(OWNED));
        assertEquals(failure, observer.requestNormalStop());
    }

    @Test public void connectedButNoNormalStopCannotUseAbortCleanupAsAuthority() {
        var observer = connected();
        // Abort cleanup sends the existing IPC command but never calls requestNormalStop.
        assertEquals("Binding died before normal explicit Stop", observer.bindingDied(OWNED));
        assertEquals(observer.failure(), observer.requestNormalStop());
    }

    @Test public void wrongOrMissingInitialComponentNeverAdmits() {
        for (String component : new String[]{OTHER, null, ""}) {
            var observer = new I2pProcessStopBindingObserver(OWNED);
            assertEquals("Wrong process service component", observer.connected(component));
            assertEquals(observer.failure(), observer.connected(OWNED));
            assertEquals(observer.failure(), observer.requestNormalStop());
        }
    }

    @Test public void wrongTerminalComponentFailsEvenAfterNormalStop() {
        var observer = connected();
        assertNull(observer.requestNormalStop());
        assertEquals("Wrong terminal binding component", observer.bindingDied(OTHER));
        assertEquals(observer.failure(), observer.bindingDied(OWNED));
    }

    @Test public void duplicateOrReplacementConnectionNeverResetsOneGeneration() {
        for (int stage = 0; stage < 3; stage++) {
            var observer = connected();
            if (stage >= 1) assertNull(observer.requestNormalStop());
            if (stage >= 2) assertNull(observer.bindingDied(OWNED));
            assertEquals("Replacement binding", observer.connected(OWNED));
            assertEquals(observer.failure(), observer.requestNormalStop());
        }
    }

    @Test public void duplicateTerminalNotificationRemainsFailure() {
        var observer = connected();
        assertNull(observer.requestNormalStop());
        assertNull(observer.bindingDied(OWNED));
        assertEquals("Duplicate terminal binding", observer.bindingDied(OWNED));
        assertEquals(observer.failure(), observer.bindingDied(OTHER));
    }

    @Test public void prematureAndDuplicateNormalStopFail() {
        var fresh = new I2pProcessStopBindingObserver(OWNED);
        assertEquals("Normal Stop before connection", fresh.requestNormalStop());
        var observer = connected();
        assertNull(observer.requestNormalStop());
        assertEquals("Duplicate normal Stop request", observer.requestNormalStop());
        assertEquals(observer.failure(), observer.bindingDied(OWNED));
    }

    @Test public void ackBeforeOrAfterTerminalFactCannotConferProcessProof() {
        for (boolean ackFirst : new boolean[]{false, true}) {
            var observer = connected();
            var ack = new CountDownLatch(1);
            var binderDeath = new CountDownLatch(1);
            var kernelAbsent = new AtomicBoolean();
            assertNull(observer.requestNormalStop());
            if (ackFirst) ack.countDown(); // Independent message handler delivery.
            assertNull(observer.bindingDied(OWNED));
            assertNull(observer.failure());
            assertEquals(ackFirst ? 0L : 1L, ack.getCount());
            assertEquals(1L, binderDeath.getCount());
            assertFalse(kernelAbsent.get());
            if (!ackFirst) ack.countDown();
            assertEquals(0L, ack.getCount());
            assertEquals(1L, binderDeath.getCount());
            assertFalse(kernelAbsent.get());
        }
    }

    @Test public void racedTerminalCallbacksSerializeAndPreserveFirstFailure() throws Exception {
        var observer = connected();
        assertNull(observer.requestNormalStop());
        var release = new CountDownLatch(1);
        var done = new CountDownLatch(2);
        var first = new AtomicReference<String>();
        var second = new AtomicReference<String>();
        var threadFailure = new AtomicReference<Throwable>();
        Thread one = terminal(observer, release, done, first, threadFailure);
        Thread two = terminal(observer, release, done, second, threadFailure);
        one.start(); two.start();
        try {
            release.countDown();
            assertTrue(done.await(5, TimeUnit.SECONDS));
        } finally {
            release.countDown(); one.join(5000); two.join(5000);
        }
        assertFalse(one.isAlive()); assertFalse(two.isAlive()); assertNull(threadFailure.get());
        assertTrue((first.get() == null) != (second.get() == null));
        assertEquals("Duplicate terminal binding", observer.failure());
        assertEquals(observer.failure(), observer.connected(OWNED));
    }

    private static I2pProcessStopBindingObserver connected() {
        var observer = new I2pProcessStopBindingObserver(OWNED);
        assertNull(observer.connected(OWNED));
        return observer;
    }

    private static Thread terminal(I2pProcessStopBindingObserver observer, CountDownLatch release,
                                   CountDownLatch done, AtomicReference<String> result,
                                   AtomicReference<Throwable> failure) {
        return new Thread(() -> {
            try {
                if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Fixture deadline");
                result.set(observer.bindingDied(OWNED));
            } catch (Throwable problem) { failure.compareAndSet(null, problem); }
            finally { done.countDown(); }
        }, "binding-terminal-fixture");
    }
}
