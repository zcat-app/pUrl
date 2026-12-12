package crypto.crab.app.purl.ui.web;

import org.junit.Test;

import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class LivePollTest {
    @Test public void onlyFirstMinuteAfterStartAndNeverMoreThan120FastIntervals() {
        LivePoll poll = new LivePoll(2048);
        assertEquals(4000, poll.interval(0));
        poll.started(32000);
        assertEquals(4000, poll.interval(31999));
        assertEquals(500, poll.interval(32000));
        assertEquals(500, poll.interval(91999));
        poll.started(91999);
        assertEquals(4000, poll.interval(92000));

        LivePoll interrupted = new LivePoll(2048);
        interrupted.started(0);
        for (int i = 0; i < 120; i++) assertEquals(500, interrupted.interval(i));
        assertEquals(4000, interrupted.interval(120));
    }

    @Test public void unchangedObservationsOnlyRefreshExistingCountdownAtRegularRate() {
        LivePoll poll = new LivePoll(2048);
        assertTrue(poll.render(0, false, false));
        assertFalse(poll.render(5000, false, false));
        assertTrue(poll.render(5500, true, true));
        assertFalse(poll.render(9499, false, true));
        assertTrue(poll.render(9500, false, true));
        assertTrue(poll.render(9501, true, true));
    }

    @Test public void pendingBeforeWaitIsImmediateAndConsumedActionCannotWakeAgain() throws Exception {
        LivePoll poll = new LivePoll(2048);
        AtomicInteger decision = new AtomicInteger(2);
        poll.signal();
        assertTrue(poll.await(100, 4, decision, () -> false));
        assertEquals(2, decision.getAndSet(0));
        poll.signal();
        assertFalse(poll.await(10, 2, decision, () -> false));
        assertTrue(poll.await(100, 4, decision, () -> true));
        assertFalse(poll.await(10, 5, decision, () -> true));
    }

    @Test public void onlyOriginalPendingDecisionOrCancelEndsWait() throws Exception {
        for (boolean cancel : new boolean[]{true, false}) {
            LivePoll old = new LivePoll(2048), current = new LivePoll(2048);
            AtomicInteger decision = new AtomicInteger();
            AtomicBoolean cancelled = new AtomicBoolean();
            CountDownLatch checked = new CountDownLatch(1);
            FutureTask<Boolean> waiting = new FutureTask<>(() ->
                    current.await(3000, 4, decision, () -> {
                        checked.countDown();
                        return cancelled.get();
                    }));
            Thread thread = new Thread(waiting);
            thread.start();
            try {
                assertTrue(checked.await(1, TimeUnit.SECONDS));
                // Acquire only after the worker releases its monitor into timedWait.
                synchronized (current) {
                    old.signal();
                    current.signal();
                }
                assertFalse(waiting.isDone());
                if (cancel) cancelled.set(true);
                else decision.set(3);
                current.signal();
                assertTrue(waiting.get(1, TimeUnit.SECONDS));
                assertEquals(cancel ? 0 : 3, decision.get());
            } finally {
                waiting.cancel(true);
                thread.join(1000);
                assertFalse(thread.isAlive());
            }
        }
    }

    @Test public void setupStartTwoHoursBothWakesAndDrainFitWithRoomForRetirement() throws Exception {
        LivePoll poll = new LivePoll(2048);
        int charges = 0;
        for (int t = 0; t <= 32000; t += poll.interval(t)) {
            poll.charge();
            charges++;
        }
        poll.charge(); // Start
        charges++;
        poll.started(32000);
        long now = 32000;
        while (now < 32000 + 7200000) {
            now += poll.interval(now);
            poll.charge();
            charges++;
        }
        poll.charge(); // decision
        poll.charge(); // first cancellation
        charges += 2;
        assertEquals(1917, charges);
        assertEquals(8, LivePoll.DRAIN_CALLS);
        for (; charges < 2048 - LivePoll.DRAIN_CALLS; charges++) poll.charge();
        assertThrows(IOException.class, poll::charge);
    }
}
