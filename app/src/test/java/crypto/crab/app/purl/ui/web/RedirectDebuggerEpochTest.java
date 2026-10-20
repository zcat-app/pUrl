package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import crypto.crab.app.purl.i2p.I2pRequestTiming;
import crypto.crab.app.purl.i2p.RedirectTimingFixture;
import crypto.crab.app.purl.utils.RedirectTimingCallFixture;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** The actual debugger admission remains the original epoch across production redirect hops. */
public final class RedirectDebuggerEpochTest {
    @Test public void successfulRedirectKeepsOriginalEligibleAdmissionThroughFinalResponse() throws Exception {
        for(final boolean replace:new boolean[]{false,true}) {
            final var debugger=new RequestDebugger(() -> { }); debugger.setPausing(true);
            final var context=new Object(); final var admission=debugger.admit(context);
            try(final var fixture=new RedirectTimingFixture(replace)) {
                final var hops=new AtomicInteger();
                final var call=RedirectTimingCallFixture.create(fixture.client,fixture.request(),hop -> {
                    assertSame(context,admission.context()); assertTrue(admission.wasEligible());
                    assertTrue(debugger.canPause(admission)); hops.incrementAndGet();
                },() -> { if(!debugger.canPause(admission))throw new IOException("Original epoch revoked"); });
                try(final var response=call.execute()) {
                    assertSame(call,fixture.original.get()); assertTrue(debugger.canPause(admission));
                    assertEquals(2,hops.get()); assertNotNull(response.handshake()); assertEquals(200,response.code());
                    assertEquals(fixture.hops.get(1).incarnation,fixture.connection().incarnation);
                    fixture.releaseBody.countDown(); assertEquals(RedirectTimingFixture.BODY,response.body().string());
                }
                fixture.verify(replace);
            } finally { debugger.run(); }
        }
    }
    @Test public void debugOffOnDuringRedirectCannotReadmitOriginalCallOrSendFinalHop() throws Exception {
        final var debugger=new RequestDebugger(() -> { }); debugger.setPausing(true);
        final var context=new Object(); final var admission=debugger.admit(context);
        try(final var fixture=new RedirectTimingFixture(true)) {
            fixture.expectCancellation(); final var hops=new AtomicInteger();
            final var request=fixture.request();
            final var call=RedirectTimingCallFixture.create(fixture.client,request,hop -> {
                assertSame(context,admission.context()); assertTrue(admission.wasEligible());
                if(hops.incrementAndGet()==2) {
                    assertEquals(fixture.hops.get(0).incarnation,fixture.connection().incarnation);
                    debugger.run(); debugger.setPausing(true);
                    assertFalse(debugger.canPause(admission));
                    assertTrue(debugger.canPause(debugger.admit(new Object())));
                    fixture.original.get().cancel();
                }
            },() -> { if(!debugger.canPause(admission))throw new IOException("Original epoch revoked"); });
            try(final var response=call.execute()){fail("Revoked redirect returned final bytes");}
            catch(IOException expected){assertTrue(call.isCanceled());}
            assertEquals(2,hops.get()); assertEquals(List.of("/start"),fixture.wire);
            assertEquals(1,fixture.accepted.get()); assertEquals(1,fixture.connections.size());
            assertEquals(I2pRequestTiming.Kind.FAILED,fixture.timing.get().snapshot().kind);
            assertEquals(0,debugger.pendingCount());
        } finally { debugger.run(); }
    }
}
