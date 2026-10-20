package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import crypto.crab.app.purl.utils.RedirectTimingCallFixture;
import org.junit.Test;

/** Production manual traversal plus actual published Call events and broker observations. */
public final class I2pRedirectTimingTest {
    @Test public void originalRedirectCallReusesConnectionAndKeepsExactTiming() throws Exception { exchange(false); }
    @Test public void originalRedirectCallReplacesConnectionAndDiscardsPriorHopTiming() throws Exception { exchange(true); }
    private void exchange(boolean replace) throws Exception {
        try (final var fixture = new RedirectTimingFixture(replace)) {
            final var admitted = new AtomicInteger();
            final var request = fixture.request();
            final var call = RedirectTimingCallFixture.create(fixture.client,request,
                    hop -> { assertSame(request.tag(I2pRequestTiming.class),hop.tag(I2pRequestTiming.class)); admitted.incrementAndGet(); },
                    () -> { if (!fixture.current.get()) throw new IOException("Retired original generation"); });
            assertSame(call,fixture.original.get());
            try (final var response = call.execute()) {
                assertNotNull(response.handshake()); assertEquals(200,response.code()); assertEquals(302,response.priorResponse().code());
                assertEquals(RedirectTimingFixture.ORIGIN+"/final",response.request().url().toString());
                assertSame(request.tag(I2pRequestTiming.class),response.request().tag(I2pRequestTiming.class));
                fixture.verify(replace);
                final var current = fixture.connection(); assertEquals(fixture.hops.get(1).incarnation,current.incarnation);
                assertTrue(current.idleMs>0 && current.activeMs>0);
                fixture.current.set(false); assertEquals(I2pRequestTiming.Kind.UNAVAILABLE,fixture.timing.get().snapshot().kind);
                fixture.current.set(true); assertEquals(current.incarnation,fixture.connection().incarnation);
                fixture.releaseBody.countDown(); assertEquals(RedirectTimingFixture.BODY,response.body().string());
                assertEquals(I2pRequestTiming.Kind.RELEASED,fixture.timing.get().snapshot().kind);
            }
            assertEquals(2,admitted.get()); fixture.verify(replace);
        }
    }
    @Test public void cancellationBetweenRedirectHopsCannotAcquireFinalConnectionOrReviveTiming() throws Exception {
        try (final var fixture = new RedirectTimingFixture(true)) {
            fixture.expectCancellation(); final var admissions = new AtomicInteger();
            final var request = fixture.request();
            final var call = RedirectTimingCallFixture.create(fixture.client,request, hop -> {
                if (admissions.incrementAndGet()==2) {
                    assertEquals(fixture.hops.get(0).incarnation,fixture.connection().incarnation);
                    fixture.current.set(false); fixture.original.get().cancel();
                }
            }, () -> { if (!fixture.current.get()) throw new IOException("Retired original generation"); });
            try (final var response = call.execute()) { fail("Cancelled original redirect delivered a response"); }
            catch (IOException expected) { assertTrue(call.isCanceled()); }
            assertEquals(2,admissions.get()); assertEquals(List.of("/start"),fixture.wire);
            assertEquals(1,fixture.accepted.get()); assertEquals(1,fixture.connections.size());
            assertEquals(I2pRequestTiming.Kind.UNAVAILABLE,fixture.timing.get().snapshot().kind);
            fixture.current.set(true); assertEquals(I2pRequestTiming.Kind.FAILED,fixture.timing.get().snapshot().kind);
        }
    }
}
