package crypto.crab.app.purl.live;

import org.junit.Test;
import static org.junit.Assert.*;
import static crypto.crab.app.purl.live.OwnedInboundStorageAdapter.Attempts.*;

/** Actual adapter-local producer admission, without Android Parcel/stub or a parallel owner model. */
public final class OwnedInboundStorageAttemptsTest {
    @Test public void initialAllowanceExhaustsAndNeverRefunds() {
        final var a=new OwnedInboundStorageAdapter.Attempts();
        for(int i=0;i<32;i++)assertTrue(a.take());
        for(int i=0;i<64;i++)assertFalse(a.take());
        a.terminal(FAILED);for(int i=0;i<64;i++)assertFalse(a.take());
    }
    @Test public void onlyAcknowledgedAcceptanceAddsExactChunksOnce() {
        final var a=new OwnedInboundStorageAdapter.Attempts();assertTrue(a.take());
        a.accepted(32769);for(int i=0;i<33;i++)assertTrue(a.take());assertFalse(a.take());
        try{a.accepted(32769);fail();}catch(IllegalStateException expected){}
        assertFalse(a.take());
    }
    @Test public void zeroAndMaximumAcceptanceUseExactFiniteProfile() {
        final var empty=new OwnedInboundStorageAdapter.Attempts();empty.accepted(0);
        for(int i=0;i<32;i++)assertTrue(empty.take());assertFalse(empty.take());
        final var maximum=new OwnedInboundStorageAdapter.Attempts();maximum.accepted(16L*1024*1024);
        for(int i=0;i<32+512;i++)assertTrue(maximum.take());assertFalse(maximum.take());
    }
    @Test public void failureBeforeAcceptanceCannotCreateExpansion() {
        final var a=new OwnedInboundStorageAdapter.Attempts();assertTrue(a.take());a.terminal(FAILED);
        try{a.accepted(32769);fail();}catch(IllegalStateException expected){}
        for(int i=0;i<31;i++)assertTrue(a.take());assertFalse(a.take());
    }
    @Test public void controlAndActiveObservationsCannotSeedTerminalCache() {
        final var a=new OwnedInboundStorageAdapter.Attempts();a.observed(4);assertFalse(a.retired());
        a.accepted(1);a.observed(4);assertFalse(a.retired());a.terminal(DRAINED);assertFalse(a.retired());
        a.observed(4);assertFalse(a.retired());a.observed(7);assertTrue(a.retired());
    }
    @Test public void authenticatedTerminalCacheIsPhaseScopedForDrainAbortAndFailure() {
        final var a=new OwnedInboundStorageAdapter.Attempts();a.accepted(0);a.terminal(DRAINED);a.observed(7);assertTrue(a.retired());
        a.terminal(ABORTED);assertFalse(a.retired());a.observed(0);assertFalse(a.retired());a.observed(4);assertTrue(a.retired());
        a.terminal(FAILED);assertFalse(a.retired());a.observed(4);assertTrue(a.retired());a.terminal(FAILED);assertTrue(a.retired());
    }
    @Test public void preparedWriteIsDebitedOnceAndConsumedOnlyOnceByExactChunk() {
        final var a=new OwnedInboundStorageAdapter.Attempts();a.accepted(32769);
        assertTrue(a.prepare(0,32768));assertFalse(a.prepare(0,32768));
        assertFalse(a.consume(1,32768));assertFalse(a.consume(0,1));assertTrue(a.consume(0,32768));assertFalse(a.consume(0,32768));
        for(int i=0;i<33;i++)assertTrue(a.take());assertFalse(a.take());
    }
    @Test public void terminalPhaseRevokesPreparedWriteWithoutReplenishment() {
        final var a=new OwnedInboundStorageAdapter.Attempts();a.accepted(1);assertTrue(a.prepare(0,1));a.terminal(FAILED);
        assertFalse(a.consume(0,1));for(int i=0;i<32;i++)assertTrue(a.take());assertFalse(a.prepare(0,1));assertFalse(a.take());
    }
}
