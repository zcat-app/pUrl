package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.Okio;
import okio.Source;
import okio.Timeout;

public class ViewerRequestScopeTest {
    @Test public void retainedTransferBindingKeepsChargeUntilActualBindingExitAfterDisposal() throws Exception {
        final var path = java.nio.file.Files.createTempFile("p053-original-binding-", ".bin");
        java.nio.file.Files.write(path, new byte[]{1,2,3,4});
        final var file = new java.io.FileInputStream(path.toFile());
        final var original = Okio.buffer(Okio.source(file));
        final var entered = new CountDownLatch(1); final var release = new CountDownLatch(1);
        final var closes = new AtomicInteger(); final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor); final var work = scope.beginRequest();
        final var budget = new I2pDebuggerCapacity(); final var call = new FakeCall();
        final var transferred = new AtomicReference<java.io.InputStream>(); final var failure = new AtomicReference<Throwable>();
        final var body = new ResponseBody() {
            @Override public MediaType contentType() { return MediaType.get("application/octet-stream"); }
            @Override public long contentLength() { return 4; }
            @Override public BufferedSource source() {
                entered.countDown();
                try { if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Original body binding release missing"); }
                catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
                return original;
            }
            @Override public void close() {
                try { original.close(); closes.incrementAndGet(); }
                catch (IOException error) { throw new IllegalStateException(error); }
            }
        };
        final var consumer = new Thread(() -> {
            try { transferred.set(work.transferBody()); } catch (Throwable error) { failure.set(error); }
        }, "p053-original-retained-consumer");
        try {
            assertTrue(work.ownDebugger(budget.tryAcquire())); assertTrue(work.registerCall(call));
            assertTrue(work.ownResponse(response(body)));
            work.producerFinished(); // The original adapter returned a retained response.
            consumer.start(); assertTrue(entered.await(2, TimeUnit.SECONDS));
            work.finish(); executor.runAll();
            assertEquals(1, call.cancels.get()); assertEquals(1, closes.get());
            assertFalse("Original physical file has actually closed", file.getChannel().isOpen());
            assertEquals("The later original body binding is still executing", 1, budget.occupied());
            release.countDown(); consumer.join(2000); assertFalse(consumer.isAlive());
            assertNull(failure.get()); assertNotNull(transferred.get());
            assertEquals(0, budget.occupied()); fails(() -> transferred.get().read());
            assertEquals(1, closes.get());
        } finally {
            release.countDown(); consumer.join(2000); scope.close(); executor.runAll();
            original.close(); java.nio.file.Files.deleteIfExists(path);
            assertFalse("Original consumer joined", consumer.isAlive());
        }
    }

    @Test public void actualBodyReadFailureReportsOnceAndStillDisposesOriginalOwnership() throws Exception {
        for (final boolean bulk : new boolean[]{false,true}) {
            final var executor = new ManualExecutor(); final var scope = new ViewerRequestScope(executor);
            final var handle = scope.beginRequest(); final var call = new FakeCall();
            final var body = new CountingBody("broken", true); final var feedback = new AtomicInteger();
            handle.registerCall(call); handle.ownResponse(response(body));
            handle.onBodyFailure(() -> { feedback.incrementAndGet(); throw new IllegalStateException("UI failed"); });
            final var stream = handle.transferBody();
            fails(() -> { if (bulk) stream.read(new byte[4]); else stream.read(); });
            fails(stream::read); assertEquals(1,feedback.get());
            executor.runAll(); assertEquals(1,call.cancels.get()); assertEquals(1,body.closes.get());
            assertEquals(0,scope.activeCount()); scope.close();
        }
    }

    @Test public void cancellationDuringReadCannotInventExpiryFeedback() throws Exception {
        final var executor = new ManualExecutor(); final var scope = new ViewerRequestScope(executor);
        final var handle = scope.beginRequest(); final var body = new CountingBody("cancelled",true);
        body.onRead = scope::pause; final var feedback = new AtomicInteger();
        handle.onBodyFailure(feedback::incrementAndGet); handle.ownResponse(response(body));
        final var stream = handle.transferBody(); fails(stream::read); assertEquals(0,feedback.get());
        executor.runAll(); assertEquals(1,body.closes.get()); scope.close();
    }

    @Test public void rendererNavigationRetiresPriorCallsAndRetainedBodiesBeforeNewAdmission() throws Exception {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var previous = scope.beginNavigation();
        final var call = new FakeCall();
        final var body = new CountingBody("obsolete redirect");
        assertTrue(previous.registerCall(call));
        assertTrue(previous.ownResponse(response(body)));
        final var embedded = scope.beginRequest();
        final var current = scope.beginNavigation();
        assertFalse(previous.isCurrent());
        assertFalse(embedded.isCurrent());
        assertTrue(current.isCurrent());
        assertEquals(1, scope.activeCount());
        fails(previous::transferBody);
        assertEquals(0, call.cancels.get());
        assertEquals(0, body.closes.get());
        executor.runAll();
        assertEquals(1, call.cancels.get());
        assertEquals(1, body.closes.get());
        assertTrue(current.isCurrent());
        scope.pause();
        assertNull(scope.beginNavigation());
        scope.resume();
        assertNotNull(scope.beginNavigation());
        scope.close();
        assertNull(scope.beginNavigation());
    }

    @Test public void invalidationDuringReadDoesNotReturnLateBytes() throws Exception {
        for (final boolean bulk : new boolean[]{false, true}) {
            final var executor = new ManualExecutor();
            final var scope = new ViewerRequestScope(executor);
            final var work = scope.beginRequest();
            final var body = new CountingBody("late bytes");
            body.onRead = scope::pause;
            work.ownResponse(response(body));
            final var stream = work.transferBody();
            fails(() -> {
                if (bulk) stream.read(new byte[16]);
                else stream.read();
            });
            executor.runAll();
            assertEquals(1, body.closes.get());
            assertEquals(0, scope.activeCount());
        }
    }

    @Test public void replacementHasIdentityIndependentOfUrlAndCompletedUiToken() throws Exception {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var first = scope.beginRequest();
        final var body = new CountingBody("one");
        assertTrue(first.ownResponse(response(body)));
        final var stream = first.transferBody();
        assertEquals('o', stream.read());
        stream.close();
        assertEquals(0, scope.activeCount());
        assertTrue(first.isCurrent());
        scope.replaceWork(); // The class deliberately takes no URL to compare or authenticate.
        final var second = scope.beginRequest();
        assertFalse(first.isCurrent());
        assertTrue(second.isCurrent());
        second.finish();
        assertTrue(second.isCurrent());
        executor.runAll();
        assertEquals(1, body.closes.get());
    }

    @Test public void pauseRejectsNewWorkResumeDoesNotReviveAndCloseIsPermanent() {
        final var scope = new ViewerRequestScope(new ManualExecutor());
        final var first = scope.beginRequest();
        scope.pause();
        assertNull(scope.beginRequest());
        scope.replaceWork();
        assertNull(scope.beginRequest());
        scope.resume();
        assertFalse(first.isCurrent());
        assertEquals(0, scope.activeCount()); // Resume did not create or replay any work.
        final var next = scope.beginRequest();
        scope.resume(); // Reapplying resume while already open does not discard live requests.
        assertTrue(next.isCurrent());
        scope.close();
        scope.resume();
        assertNull(scope.beginRequest());
        assertFalse(next.isCurrent());
    }

    @Test public void cancellationWinsRegistrationBeforeAndAfterInvalidation() {
        for (final boolean late : new boolean[] {false, true}) {
            final var executor = new ManualExecutor();
            final var scope = new ViewerRequestScope(executor);
            final var handle = scope.beginRequest();
            final var call = new FakeCall();
            if (!late) assertTrue(handle.registerCall(call));
            scope.pause();
            if (late) assertFalse(handle.registerCall(call));
            assertEquals(0, call.cancels.get()); // No network operation on lifecycle caller.
            executor.runAll();
            assertEquals(1, call.cancels.get());
            assertEquals(0, scope.activeCount());
        }
    }

    @Test public void registrationAndResponseArrivalRacesNeverLeak() throws Exception {
        for (int attempt = 0; attempt < 40; attempt++) {
            final var executor = new ManualExecutor();
            final var scope = new ViewerRequestScope(executor);
            final var handle = scope.beginRequest();
            final var call = new FakeCall();
            race(() -> handle.registerCall(call), scope::replaceWork);
            executor.runAll();
            assertEquals(1, call.cancels.get());
            assertFalse(handle.isCurrent());

            final var responseHandle = scope.beginRequest();
            final var body = new CountingBody("arrived");
            final var response = response(body);
            race(() -> responseHandle.ownResponse(response), scope::pause);
            executor.runAll();
            assertEquals(1, body.closes.get());
            assertEquals(0, scope.activeCount());
        }
    }

    @Test public void failureClosesRetainedResponseAndCancelsExactlyOnce() {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var handle = scope.beginRequest();
        final var call = new FakeCall();
        final var body = new CountingBody("retained");
        assertTrue(handle.registerCall(call));
        assertTrue(handle.ownResponse(response(body)));
        handle.finish(); // Conversion failure, debugger DROP, or pre-transfer exception.
        handle.finish();
        scope.close();
        assertEquals(0, body.closes.get());
        executor.runAll();
        assertEquals(1, call.cancels.get());
        assertEquals(1, body.closes.get());
        assertEquals(0, scope.activeCount());
    }

    @Test public void rejectedLateResponseIsClosedAfterFailureWithoutCall() {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var handle = scope.beginRequest();
        handle.finish();
        final var body = new CountingBody("late");
        assertFalse(handle.ownResponse(response(body)));
        executor.runAll();
        assertEquals(1, body.closes.get());
        assertEquals(0, scope.activeCount());
    }

    @Test public void transferredResponseStaysOwnedUntilEofAndCannotTransferTwice() throws Exception {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var handle = scope.beginRequest();
        final var call = new FakeCall();
        final var body = new CountingBody("abc");
        assertTrue(handle.registerCall(call));
        assertTrue(handle.ownResponse(response(body)));
        final var stream = handle.transferBody();
        fails(handle::transferBody);
        executor.runAll();
        assertEquals(1, scope.activeCount());
        assertEquals(0, body.closes.get());
        final var buffer = new byte[10];
        assertEquals(3, stream.read(buffer));
        assertEquals(-1, stream.read(buffer));
        assertEquals(-1, stream.read());
        assertEquals(0, scope.activeCount());
        assertTrue(handle.isCurrent());
        stream.close();
        handle.finish();
        scope.close();
        executor.runAll();
        assertEquals(1, body.closes.get());
        assertEquals(0, call.cancels.get());
    }

    @Test public void invalidationCancelsTransferredBodyAndReadFailsClosed() throws Exception {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var handle = scope.beginRequest();
        final var call = new FakeCall();
        final var body = new CountingBody("abcdef");
        handle.registerCall(call);
        handle.ownResponse(response(body));
        final var stream = handle.transferBody();
        assertEquals('a', stream.read());
        scope.replaceWork();
        fails(stream::read);
        stream.close();
        executor.runAll();
        assertEquals(1, body.closes.get());
        assertEquals(1, call.cancels.get());
        assertEquals(0, scope.activeCount());
    }

    @Test public void streamReadFailureReleasesOwnershipAndClosesBody() throws Exception {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var handle = scope.beginRequest();
        final var body = new CountingBody("", true);
        handle.ownResponse(response(body));
        final var stream = handle.transferBody();
        fails(stream::read);
        stream.close();
        executor.runAll();
        assertEquals(1, body.closes.get());
        assertEquals(0, scope.activeCount());
    }

    @Test public void earlyCloseReleasesAndMissingBodyCannotTransfer() throws Exception {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var handle = scope.beginRequest();
        fails(handle::transferBody);
        final var body = new CountingBody("unread");
        handle.ownResponse(response(body));
        final var stream = handle.transferBody();
        stream.close();
        stream.close();
        fails(stream::read);
        executor.runAll();
        assertEquals(1, body.closes.get());
        assertEquals(0, scope.activeCount());
    }

    @Test public void manyAbandonedResponsesScheduleOneDrainAndCleanupCanReenter() {
        final var executor = new ManualExecutor();
        final var scope = new ViewerRequestScope(executor);
        final var bodies = new ArrayList<CountingBody>();
        for (int index = 0; index < 200; index++) {
            final var handle = scope.beginRequest();
            final var body = new CountingBody("unread");
            body.onClose = () -> {
                assertEquals(0, scope.activeCount());
                scope.pause();
            };
            handle.ownResponse(response(body));
            bodies.add(body);
        }
        scope.close();
        assertEquals(1, executor.size());
        executor.runAll();
        for (final var body : bodies) assertEquals(1, body.closes.get());
    }

    @Test public void rejectedExecutorFallsBackToOffCallerCleanup() throws Exception {
        final Thread caller = Thread.currentThread();
        final var closed = new CountDownLatch(1);
        final var closureThread = new AtomicReference<Thread>();
        final var scope = new ViewerRequestScope(task -> { throw new RejectedExecutionException(); });
        final var body = new CountingBody("unread");
        body.onClose = () -> {
            closureThread.set(Thread.currentThread());
            closed.countDown();
        };
        scope.beginRequest().ownResponse(response(body));
        scope.close();
        assertTrue(closed.await(3, TimeUnit.SECONDS));
        assertNotSame(caller, closureThread.get());
        assertEquals(1, body.closes.get());
    }

    @Test public void blockedBodyClosureDoesNotStarveLaterCallCancellation() throws Exception {
        final var scope = new ViewerRequestScope();
        final var closeStarted = new CountDownLatch(1);
        final var releaseClose = new CountDownLatch(1);
        final var closeFinished = new CountDownLatch(1);
        final var body = new CountingBody("blocked");
        body.onClose = () -> {
            closeStarted.countDown();
            try {
                if (!releaseClose.await(5, TimeUnit.SECONDS)) throw new AssertionError("Close remained blocked");
            } catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
            finally { closeFinished.countDown(); }
        };
        final var first = scope.beginRequest();
        first.ownResponse(response(body));
        first.finish();
        assertTrue(closeStarted.await(3, TimeUnit.SECONDS));
        try {
            final var later = scope.beginRequest();
            final var call = new FakeCall();
            final var cancelled = new CountDownLatch(1);
            call.onCancel = cancelled::countDown;
            later.registerCall(call);
            scope.close();
            assertTrue("Cancellation must not await the blocked body", cancelled.await(3, TimeUnit.SECONDS));
            assertEquals(1, call.cancels.get());
        } finally {
            releaseClose.countDown();
            assertTrue(closeFinished.await(3, TimeUnit.SECONDS));
        }
    }

    @Test public void debugCapacityCountsBothScopesUntilActualCancellationAndBodyDisposal() {
        final var budget = new I2pDebuggerCapacity(); final var executor = new ManualExecutor();
        final var first = new ViewerRequestScope(executor); final var second = new ViewerRequestScope(executor);
        final var calls = new ArrayList<FakeCall>(); final var bodies = new ArrayList<CountingBody>();
        for (int i=0;i<16;i++) {
            final var work=(i%2==0?first:second).beginRequest(); final var claim=budget.tryAcquire(); assertNotNull(claim);
            assertTrue(work.ownDebugger(claim)); final var call=new FakeCall(); final var body=new CountingBody("held");
            calls.add(call); bodies.add(body); assertTrue(work.registerCall(call)); assertTrue(work.ownResponse(response(body))); work.producerFinished();
        }
        assertEquals(16,budget.occupied()); assertNull(budget.tryAcquire());
        first.close(); second.close(); assertEquals(0,first.activeCount()); assertEquals(0,second.activeCount());
        assertEquals(16,budget.occupied()); assertNull(budget.tryAcquire());
        executor.runAll(); assertEquals(0,budget.occupied());
        for(final var call:calls)assertEquals(1,call.cancels.get());
        for(final var body:bodies)assertEquals(1,body.closes.get());
        final var fresh=budget.tryAcquire(); assertNotNull(fresh); fresh.releaseIfUnattached(); fresh.releaseIfUnattached(); assertEquals(0,budget.occupied());
    }

    @Test public void debugCancellationAcknowledgementCannotRefundBeforeProducerAndLateBodyReturn() {
        final var budget=new I2pDebuggerCapacity(); final var executor=new ManualExecutor(); final var scope=new ViewerRequestScope(executor);
        final var work=scope.beginRequest(); assertTrue(work.ownDebugger(budget.tryAcquire())); final var call=new FakeCall(); assertTrue(work.registerCall(call));
        scope.pause(); executor.runAll(); assertEquals(1,call.cancels.get()); assertEquals(1,budget.occupied());
        final var late=new CountingBody("late response"); assertFalse(work.ownResponse(response(late))); work.producerFinished();
        assertEquals(1,budget.occupied()); assertEquals(0,late.closes.get());
        executor.runAll(); assertEquals(1,late.closes.get()); assertEquals(0,budget.occupied());
        work.finish(); work.producerFinished(); executor.runAll(); assertEquals(0,budget.occupied());
    }

    @Test public void originalResponseIdentityPreventsLateDuplicateClosureBeforeAndAfterRefund() {
        final var executor = new ManualExecutor(); final var budget = new I2pDebuggerCapacity();
        final var scope = new ViewerRequestScope(executor); final var work = scope.beginRequest();
        final var call = new FakeCall(); final var body = new CountingBody("original held response");
        final var response = response(body);
        assertTrue(work.ownDebugger(budget.tryAcquire())); assertTrue(work.registerCall(call));
        assertTrue(work.ownResponse(response)); work.producerFinished(); work.finish();
        assertEquals(0, scope.activeCount()); assertEquals(1, budget.occupied());
        assertFalse(work.ownResponse(response)); assertEquals(0, body.closes.get());
        executor.runAll();
        assertEquals(1, call.cancels.get()); assertEquals(1, body.closes.get()); assertEquals(0, budget.occupied());
        assertFalse(work.ownResponse(response)); work.finish(); scope.close(); executor.runAll();
        assertEquals(1, call.cancels.get()); assertEquals(1, body.closes.get()); assertEquals(0, budget.occupied());
    }

    @Test public void exactLengthReadWithoutEofStaysChargedUntilNavigationActuallyDisposesIt() throws Exception {
        final var budget=new I2pDebuggerCapacity(); final var executor=new ManualExecutor(); final var scope=new ViewerRequestScope(executor);
        final var work=scope.beginRequest(); assertTrue(work.ownDebugger(budget.tryAcquire()));
        final var call=new FakeCall(); final var body=new CountingBody("body");
        assertTrue(work.registerCall(call)); assertTrue(work.ownResponse(response(body)));
        final var stream=work.transferBody(); work.producerFinished();
        final var bytes=new byte[4]; assertEquals(4,stream.read(bytes,0,bytes.length));
        assertArrayEquals("body".getBytes(java.nio.charset.StandardCharsets.UTF_8),bytes);
        assertEquals(1,scope.activeCount()); assertEquals(1,budget.occupied()); assertEquals(0,body.closes.get());
        scope.replaceWork(); assertEquals(1,budget.occupied()); assertEquals(0,body.closes.get());
        executor.runAll(); assertEquals(1,call.cancels.get()); assertEquals(1,body.closes.get()); assertEquals(0,budget.occupied());
        assertThrows(java.io.IOException.class,stream::read); scope.close(); executor.runAll(); assertEquals(1,body.closes.get());
    }

    @Test public void debugTransferredBodyAndQueuedClosureStayChargedAfterProducerExit() throws Exception {
        final var budget=new I2pDebuggerCapacity(); final var executor=new ManualExecutor(); final var scope=new ViewerRequestScope(executor);
        final var work=scope.beginRequest(); assertTrue(work.ownDebugger(budget.tryAcquire())); final var body=new CountingBody("body");
        assertTrue(work.ownResponse(response(body))); final var stream=work.transferBody(); work.producerFinished();
        assertEquals(1,budget.occupied()); assertArrayEquals("body".getBytes(java.nio.charset.StandardCharsets.UTF_8),stream.readAllBytes());
        assertEquals(0,scope.activeCount()); assertEquals(1,budget.occupied()); assertEquals(0,body.closes.get());
        executor.runAll(); assertEquals(1,body.closes.get()); assertEquals(0,budget.occupied());
        stream.close(); work.finish(); work.producerFinished(); executor.runAll(); assertEquals(0,budget.occupied());
    }

    @Test public void uncertainDebugCancelOrBodyCloseKeepsItsChargeWithoutAutomaticRetry() {
        for (final boolean failCancel:new boolean[]{false,true}) {
            final var budget=new I2pDebuggerCapacity(); final var executor=new ManualExecutor(); final var scope=new ViewerRequestScope(executor);
            final var work=scope.beginRequest(); assertTrue(work.ownDebugger(budget.tryAcquire())); final var call=new FakeCall(); final var body=new CountingBody("uncertain");
            if(failCancel)call.onCancel=()->{throw new IllegalStateException("Controlled cancellation failure");};
            else body.onClose=()->{throw new IllegalStateException("Controlled body close failure");};
            assertTrue(work.registerCall(call)); assertTrue(work.ownResponse(response(body))); work.producerFinished(); work.finish(); executor.runAll();
            assertEquals(1,budget.occupied()); assertEquals(1,call.cancels.get()); assertEquals(1,body.closes.get());
            work.finish(); work.producerFinished(); scope.close(); executor.runAll(); assertEquals(1,budget.occupied());
            assertEquals(1,call.cancels.get()); assertEquals(1,body.closes.get());
        }
    }

    @Test public void blockedDebugBodyDoesNotRefundOrStarveAnotherCancellation() throws Exception {
        final var budget=new I2pDebuggerCapacity(); final var scope=new ViewerRequestScope();
        final var entered=new CountDownLatch(1); final var release=new CountDownLatch(1); final var cancelled=new CountDownLatch(1);
        final var body=new CountingBody("blocked"); body.onClose=()->{
            entered.countDown(); try { if(!release.await(5,TimeUnit.SECONDS))throw new AssertionError("Controlled close not released"); }
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new AssertionError(interrupted);}
        };
        final var work=scope.beginRequest(); assertTrue(work.ownDebugger(budget.tryAcquire())); assertTrue(work.ownResponse(response(body)));
        try {
            work.producerFinished(); work.finish(); assertTrue(entered.await(3,TimeUnit.SECONDS)); assertEquals(1,budget.occupied());
            final var later=scope.beginRequest(); assertTrue(later.ownDebugger(budget.tryAcquire())); final var call=new FakeCall();call.onCancel=cancelled::countDown;
            assertTrue(later.registerCall(call)); later.producerFinished(); later.finish(); assertTrue(cancelled.await(3,TimeUnit.SECONDS));
            awaitCapacity(budget,1); assertEquals(1,body.closes.get());
        } finally { release.countDown(); scope.close(); }
        awaitCapacity(budget,0);
    }

    @Test public void debugClaimCannotAttachTwiceAfterAllocationOrAfterTerminalWork() {
        final var budget=new I2pDebuggerCapacity(); final var executor=new ManualExecutor(); final var scope=new ViewerRequestScope(executor);
        final var first=scope.beginRequest(); final var second=scope.beginRequest(); final var claim=budget.tryAcquire();
        assertTrue(first.ownDebugger(claim)); assertFalse(second.ownDebugger(claim)); claim.releaseIfUnattached(); assertEquals(1,budget.occupied());
        second.finish(); second.producerFinished(); assertEquals(1,budget.occupied());
        assertFalse(second.ownDebugger(budget.tryAcquire())); assertEquals(1,budget.occupied());
        first.finish(); first.producerFinished(); assertEquals(0,budget.occupied());
        final var allocated=scope.beginRequest(); assertTrue(allocated.registerCall(new FakeCall()));
        assertFalse(allocated.ownDebugger(budget.tryAcquire())); assertEquals(0,budget.occupied());
        scope.close(); executor.runAll();
    }

    private static void awaitCapacity(I2pDebuggerCapacity capacity,int expected) throws Exception {
        final long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
        while(capacity.occupied()!=expected && System.nanoTime()<end)Thread.sleep(5);
        assertEquals(expected,capacity.occupied());
    }

    private static Response response(final ResponseBody body) {
        return new Response.Builder().request(new Request.Builder().url("https://fixture.invalid/").build())
                .protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body).build();
    }

    private interface Action { void run() throws IOException; }
    private static void fails(final Action action) throws Exception {
        try { action.run(); fail("Expected ownership/read rejection"); }
        catch (IOException expected) { /* Explicit failure, no fallback. */ }
    }

    private static void race(final Runnable left, final Runnable right) throws Exception {
        final var ready = new CountDownLatch(2);
        final var start = new CountDownLatch(1);
        final var failure = new AtomicReference<Throwable>();
        final var workers = new ArrayList<Thread>();
        for (final var action : new Runnable[] {left, right}) {
            final var worker = new Thread(() -> {
                ready.countDown();
                try {
                    if (!start.await(3, TimeUnit.SECONDS)) throw new AssertionError("Race did not start");
                    action.run();
                } catch (Throwable exception) { failure.set(exception); }
            });
            workers.add(worker);
            worker.start();
        }
        assertTrue(ready.await(3, TimeUnit.SECONDS));
        start.countDown();
        for (final var worker : workers) {
            worker.join(3000);
            assertFalse("Race must not deadlock", worker.isAlive());
        }
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static final class ManualExecutor implements Executor {
        private final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
        @Override public synchronized void execute(final Runnable task) { tasks.add(task); }
        synchronized int size() { return tasks.size(); }
        void runAll() {
            while (true) {
                final Runnable task;
                synchronized (this) { task = tasks.poll(); }
                if (task == null) return;
                task.run();
            }
        }
    }

    private static final class CountingBody extends ResponseBody {
        final AtomicInteger closes = new AtomicInteger();
        Runnable onClose;
        Runnable onRead;
        final BufferedSource source;
        final int length;
        CountingBody(final String text) { this(text, false); }
        CountingBody(final String text, final boolean failRead) {
            length = text.length();
            final var bytes = new Buffer().writeUtf8(text);
            source = Okio.buffer(new Source() {
                @Override public long read(final Buffer sink, final long count) throws IOException {
                    if (onRead != null) onRead.run();
                    if (failRead) throw new IOException("Synthetic read failure");
                    return bytes.read(sink, count);
                }
                @Override public Timeout timeout() { return Timeout.NONE; }
                @Override public void close() { bytes.close(); }
            });
        }
        @Override public MediaType contentType() { return MediaType.get("text/plain"); }
        @Override public long contentLength() { return length; }
        @Override public BufferedSource source() { return source; }
        @Override public void close() {
            closes.incrementAndGet();
            super.close();
            if (onClose != null) onClose.run();
        }
    }

    private static final class FakeCall implements Call {
        final AtomicInteger cancels = new AtomicInteger();
        Runnable onCancel;
        @Override public Request request() { return new Request.Builder().url("https://fixture.invalid/").build(); }
        @Override public Response execute() { throw new UnsupportedOperationException(); }
        @Override public void enqueue(final Callback callback) { throw new UnsupportedOperationException(); }
        @Override public void cancel() {
            cancels.incrementAndGet();
            if (onCancel != null) onCancel.run();
        }
        @Override public boolean isExecuted() { return false; }
        @Override public boolean isCanceled() { return cancels.get() > 0; }
        @Override public Timeout timeout() { return Timeout.NONE; }
        @Override public void addEventListener(final okhttp3.EventListener listener) {
            throw new UnsupportedOperationException();
        }
        @Override public <T> T tag(final kotlin.reflect.KClass<T> type) {
            throw new UnsupportedOperationException();
        }
        @Override public <T> T tag(final Class<? extends T> type) {
            throw new UnsupportedOperationException();
        }
        @Override public <T> T tag(final kotlin.reflect.KClass<T> type,
                                   final kotlin.jvm.functions.Function0<? extends T> factory) {
            throw new UnsupportedOperationException();
        }
        @Override public <T> T tag(final Class<T> type,
                                   final kotlin.jvm.functions.Function0<? extends T> factory) {
            throw new UnsupportedOperationException();
        }
        @Override public Call clone() { return new FakeCall(); }
    }
}
