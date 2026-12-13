package crypto.crab.app.purl.tor;

import static org.junit.Assert.assertEquals;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import crypto.crab.app.purl.BoundedActivityAction;

import okhttp3.OkHttpClient;

/** Instrumentation-only readiness backend. It never binds or starts native Tor. */
public final class TorFixtureController implements AutoCloseable {
    private final ReadyBackend backend;
    private final TorController controller;
    private final TorController previous;

    public TorFixtureController(final InetSocketAddress endpoint,
                                final Function<InetSocketAddress, OkHttpClient> clientFactory) {
        this(endpoint, clientFactory, new TorController.Timing(2_000, 4_000, 1_000, 250, 10_000));
    }

    /** The Forms recovery journey uses the application's probe lease and polling cadence. */
    public static TorFixtureController withProductionTiming(
            InetSocketAddress endpoint, Function<InetSocketAddress, OkHttpClient> clientFactory) {
        return new TorFixtureController(endpoint, clientFactory,
                new TorController.Timing(30_000, 90_000, 5_000, 5_000, 10_000));
    }

    private TorFixtureController(InetSocketAddress endpoint, Function<InetSocketAddress, OkHttpClient> clientFactory,
                                 TorController.Timing timing) {
        backend = new ReadyBackend(endpoint);
        controller = new TorController(new Handler(Looper.getMainLooper()), backend,
                SystemClock::elapsedRealtime, timing, clientFactory);
        previous = TorController.setInstanceForTests(controller);
        onMain(controller::start);
        await(TorController.State.READY);
    }

    public void markUnavailable() {
        backend.available = false;
        onMain(() -> backend.events.unavailable(false));
        await(TorController.State.FAILED);
    }

    /** The broker test holds its stop receipt independently of the failed generation's poll. */
    public void awaitProbeRetirementForBrokerRetry() throws ReflectiveOperationException {
        final var field = TorController.class.getDeclaredField("probes");
        field.setAccessible(true);
        final var gate = (TorProbeGate) field.get(controller);
        final var idle = new AtomicBoolean();
        final long deadline = SystemClock.elapsedRealtime() + 1500;
        for (long remaining = 1500; remaining > 0; remaining = deadline - SystemClock.elapsedRealtime()) {
            BoundedActivityAction.onMain(() -> {
                final var snapshot = controller.snapshot();
                assertEquals(TorController.State.FAILED, snapshot.state);
                assertEquals(TorController.Failure.UNAVAILABLE, snapshot.failure);
                idle.set(!gate.isBusy());
            }, remaining);
            if (idle.get()) return;
            SystemClock.sleep(10);
        }
        throw new AssertionError("Previous probe lease still held: " + controller.snapshot().failure);
    }

    /** Controlled recovery alone must not authorize any page or form replay. */
    public void recover() {
        backend.available = true;
        onMain(controller::retry);
        await(TorController.State.READY);
    }

    public TorController controller() { return controller; }

    private void await(final TorController.State expected) {
        final long deadline = SystemClock.elapsedRealtime() + 5000;
        while (controller.snapshot().state != expected && SystemClock.elapsedRealtime() < deadline)
            SystemClock.sleep(20);
        final var actual = controller.snapshot();
        assertEquals("Synthetic controller state (failure=" + actual.failure + ")", expected, actual.state);
    }

    @Override public void close() {
        onMain(controller::closeForTests);
        TorController.setInstanceForTests(previous);
    }

    private static void onMain(final Runnable action) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(action);
    }

    private static final class ReadyBackend implements TorController.Backend {
        final InetSocketAddress endpoint;
        volatile boolean available = true;
        volatile TorController.BackendEvents events;
        ReadyBackend(final InetSocketAddress endpoint) { this.endpoint = endpoint; }
        @Override public void bind(final TorController.BackendEvents events) {
            this.events = events;
            events.bound();
        }
        @Override public TorController.ProbeResult probe() throws IOException {
            if (!available) throw new IOException("Synthetic readiness unavailable");
            return TorController.ProbeResult.ready(endpoint);
        }
    }
}
