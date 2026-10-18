package crypto.crab.app.purl.live;

import org.junit.Test;
import static org.junit.Assert.*;

/** Pure pre-producer accounting/endpoint regressions; no Binder/controller/native readiness claim. */
public class OwnedReceiveRoutePolicyTest {
    @Test public void exactNativeGenerationDoesNotAdoptAnotherOperation() {
        assertTrue(OwnedReceiveRouteLease.generationMatches(17,17));
        assertFalse(OwnedReceiveRouteLease.generationMatches(18,17));
        assertFalse(OwnedReceiveRouteLease.generationMatches(0,0));
        assertFalse(OwnedReceiveRouteLease.generationMatches(-1,-1));
    }
    @Test public void numericProxyRefusesNamesForeignAddressesAndAmbiguity() {
        for(final var value:new String[]{null,"localhost","127.0.0.1.invalid","127.0.0.1.","127.00.0.1",
                "127.0.0.256","127.0.0.-1","127.0.0.1:9050","127.0.0.1\n","192.0.2.1","0.0.0.0","[::1]","::1%lo"})
            assertFalse(String.valueOf(value),OwnedReceiveRouteLease.numericLoopback(value,9050));
    }
    @Test public void numericProxyPreservesActualLoopbackAddressesAndValidPorts() {
        for(final var value:new String[]{"127.0.0.1","127.0.0.2","127.255.255.255","::1","0:0:0:0:0:0:0:1"}) {
            assertTrue(value,OwnedReceiveRouteLease.numericLoopback(value,1));
            assertTrue(value,OwnedReceiveRouteLease.numericLoopback(value,65535));
            assertFalse(value,OwnedReceiveRouteLease.numericLoopback(value,0));
            assertFalse(value,OwnedReceiveRouteLease.numericLoopback(value,65536));
        }
    }
    @Test public void fixedCurrentBackingSupportsMaximumPayloadEvenAtOneByteGatePairs() throws Exception {
        final var metadata=new OwnedTransferMetadata();metadata.control();metadata.control();
        metadata.charge(OwnedReceiveRouteLease.FIXED_METADATA);
        final long before=metadata.charged();final var calls=new OwnedReceiveRouteLease.CurrentCalls();
        // Two gates per ONE BYTE of the full16MiB: the control backing has no callback-count multiplier.
        final long checks=2L*16*1024*1024;
        for(long index=0;index<checks;index++) {
            if(!calls.begin())fail("Retained request was not available");
            calls.end();
        }
        assertTrue(calls.allowed());assertFalse(calls.inFlight());assertEquals(before,metadata.charged());
        assertTrue(before<OwnedTransferMetadata.LIMIT);
    }
    @Test public void fenceWhileEnteredRetainsCurrentUntilActualReturnAndNeverRestarts() {
        final var calls=new OwnedReceiveRouteLease.CurrentCalls();assertTrue(calls.begin());
        calls.fence();assertTrue(calls.inFlight());assertFalse(calls.allowed());assertFalse(calls.begin());
        calls.end();assertFalse(calls.inFlight());assertFalse(calls.allowed());assertFalse(calls.begin());
    }
    @Test public void secondEntryCannotMutateAnEnteredOriginalRequest() {
        final var calls=new OwnedReceiveRouteLease.CurrentCalls();assertTrue(calls.begin());
        assertFalse(calls.begin());assertTrue(calls.inFlight());calls.end();
        assertTrue(calls.begin());calls.end();assertFalse(calls.inFlight());
    }
    @Test public void insufficientFixedLifetimeReservationCannotPartiallyAdmitConstruction() throws Exception {
        final var metadata=new OwnedTransferMetadata();
        metadata.charge(OwnedTransferMetadata.LIMIT-metadata.charged()-OwnedReceiveRouteLease.FIXED_METADATA+1);
        final long before=metadata.charged();
        assertThrows(java.io.IOException.class,()->metadata.charge(OwnedReceiveRouteLease.FIXED_METADATA));
        assertEquals(before,metadata.charged());
    }
    @Test public void fenceDoesNotWaitForAStillEnteredCall() throws Exception {
        final var calls=new OwnedReceiveRouteLease.CurrentCalls();
        final var entered=new java.util.concurrent.CountDownLatch(1);
        final var release=new java.util.concurrent.CountDownLatch(1);
        final var worker=new Thread(()-> {
            if(!calls.begin())throw new AssertionError("Original entry refused");entered.countDown();
            try {if(!release.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Release absent");}
            catch(InterruptedException failure){throw new AssertionError(failure);}
            finally {calls.end();}
        },"retained-route-call-test");
        worker.start();
        try {
            assertTrue(entered.await(2,java.util.concurrent.TimeUnit.SECONDS));
            calls.fence();assertTrue(calls.inFlight());assertTrue(worker.isAlive());assertFalse(calls.allowed());
        } finally {release.countDown();worker.join(3000);}
        assertFalse(worker.isAlive());assertFalse(calls.inFlight());assertFalse(calls.begin());
    }
    @Test public void routeLossBeforeLocalHandoffCannotBeReinterpretedAsCompletedLocalOwner() {
        final var calls=new OwnedReceiveRouteLease.CurrentCalls();assertTrue(calls.fence());
        assertFalse(calls.local());assertFalse(calls.localOnly());assertFalse(calls.begin());
    }
    @Test public void localHandoffAfterActualCallerProofIgnoresLaterRouteLoss() {
        final var calls=new OwnedReceiveRouteLease.CurrentCalls();assertTrue(calls.local());
        assertTrue(calls.localOnly());assertFalse(calls.fence());assertFalse(calls.allowed());assertFalse(calls.begin());
    }
    @Test public void enteredCurrentCannotHandOffUntilActualBinderReturn() {
        final var calls=new OwnedReceiveRouteLease.CurrentCalls();assertTrue(calls.begin());
        assertFalse(calls.local());assertTrue(calls.inFlight());calls.end();assertTrue(calls.local());
    }
    @Test public void concurrentRouteLossAndLocalHandoffHaveExactlyOneWinner() throws Exception {
        for(int iteration=0;iteration<64;iteration++) {
            final var calls=new OwnedReceiveRouteLease.CurrentCalls();
            final var ready=new java.util.concurrent.CountDownLatch(1);
            final var won=new java.util.concurrent.atomic.AtomicBoolean();
            final var thread=new Thread(()->{try {ready.await();won.set(calls.fence());}catch(InterruptedException error){throw new AssertionError(error);}},"route-handoff-race");
            thread.start();ready.countDown();final boolean local=calls.local();thread.join(2000);
            assertFalse(thread.isAlive());assertNotEquals(local,won.get());assertEquals(local,calls.localOnly());assertFalse(calls.begin());
        }
    }

    @Test public void invalidationRequiresOriginalOwnerAndBothCapturedGenerations() throws Exception {
        final var owner=new Object();final var binding=invalidationBinding(owner,17);
        assertTrue(bindInvalidation(binding,3));
        assertTrue(admitInvalidation(binding,owner,17,3));
        final var calls=new OwnedReceiveRouteLease.CurrentCalls();assertTrue(calls.begin());
        if(admitInvalidation(binding,owner,17,3))calls.fence();
        assertTrue(calls.inFlight());assertFalse(calls.allowed());calls.end();assertFalse(calls.begin());
    }
    @Test public void foreignOwnerCannotRevokeOrPoisonConstruction() throws Exception {
        final var owner=new Object();final var binding=invalidationBinding(owner,17);
        assertFalse(admitInvalidation(binding,null,17,3));
        assertFalse(admitInvalidation(binding,new Object(),17,3));
        assertTrue(bindInvalidation(binding,3));
        assertFalse(admitInvalidation(binding,new Object(),17,3));
        assertTrue(admitInvalidation(binding,owner,17,3));
    }
    @Test public void foreignNativeGenerationCannotRevokeOrPoisonConstruction() throws Exception {
        final var owner=new Object();final var binding=invalidationBinding(owner,17);
        for(long generation:new long[]{0,-1,16,18})assertFalse(admitInvalidation(binding,owner,generation,3));
        assertTrue(bindInvalidation(binding,3));
        for(long generation:new long[]{0,-1,16,18})assertFalse(admitInvalidation(binding,owner,generation,3));
        assertTrue(admitInvalidation(binding,owner,17,3));
    }
    @Test public void foreignTorGenerationCannotRevokeAndZeroActualGenerationIsExact() throws Exception {
        final var owner=new Object();final var binding=invalidationBinding(owner,17);
        assertFalse(admitInvalidation(binding,owner,17,-1));assertTrue(bindInvalidation(binding,0));
        for(long generation:new long[]{-2,-1,1,3,Long.MAX_VALUE})assertFalse(admitInvalidation(binding,owner,17,generation));
        assertTrue(admitInvalidation(binding,owner,17,0));
    }
    @Test public void authenticatedInvalidationBeforeClaimReplyMakesConstructionRefuse() throws Exception {
        final var owner=new Object();final var binding=invalidationBinding(owner,17);
        assertFalse(admitInvalidation(binding,owner,17,3));
        assertFalse(bindInvalidation(binding,3));assertFalse(bindInvalidation(binding,4));
        assertFalse(admitInvalidation(binding,owner,17,3));assertFalse(admitInvalidation(binding,owner,17,4));
    }
    @Test public void capturedTorGenerationCannotBeReboundOrRevived() throws Exception {
        final var owner=new Object();final var binding=invalidationBinding(owner,17);
        assertFalse(bindInvalidation(binding,-1));assertTrue(bindInvalidation(binding,3));
        assertFalse(bindInvalidation(binding,3));assertFalse(bindInvalidation(binding,4));
        assertFalse(admitInvalidation(binding,owner,17,4));assertTrue(admitInvalidation(binding,owner,17,3));
        assertThrows(java.lang.reflect.InvocationTargetException.class,()->invalidationBinding(null,17));
        assertThrows(java.lang.reflect.InvocationTargetException.class,()->invalidationBinding(owner,0));
    }
    @Test public void invalidationFrameAllowsReceiverReplyWrapperButRefusesSynchronousFdOversizeAndUnknownFlags() throws Exception {
        assertTrue(invalidationFrame(1,1,false,false,44));assertTrue(invalidationFrame(1,17,false,false,44));
        for(int flags:new int[]{0,2,3,4,5,16,32,33,-1})assertFalse(invalidationFrame(1,flags,false,false,44));
        assertFalse(invalidationFrame(2,1,false,false,44));
        assertTrue(invalidationFrame(1,1,true,false,44));assertTrue(invalidationFrame(1,17,true,false,44));
        assertFalse(invalidationFrame(1,0,true,false,44));assertFalse(invalidationFrame(1,1,true,true,44));
        assertFalse(invalidationFrame(1,1,false,true,44));
        for(int bytes:new int[]{-1,0,4,19,65,8192})assertFalse(invalidationFrame(1,1,false,false,bytes));
    }
    @Test public void concurrentClaimBindingAndInvalidationNeverLoseTheOriginalRevocation() throws Exception {
        for(int iteration=0;iteration<128;iteration++) {
            final var owner=new Object();final var binding=invalidationBinding(owner,17);
            final var start=new java.util.concurrent.CountDownLatch(1);
            final var result=new java.util.concurrent.atomic.AtomicReference<Boolean>();
            final var failure=new java.util.concurrent.atomic.AtomicReference<Throwable>();
            final var thread=new Thread(()->{
                try {start.await();result.set(admitInvalidation(binding,owner,17,3));}
                catch(Throwable error){failure.set(error);}
            },"invalidation-binding-race");
            thread.start();start.countDown();final boolean bound=bindInvalidation(binding,3);thread.join(2000);
            assertFalse(thread.isAlive());assertNull(failure.get());assertNotNull(result.get());
            assertEquals(bound,result.get().booleanValue());
            // Either construction refused, or the bound original callback revokes. Neither permits continuation.
            final var calls=new OwnedReceiveRouteLease.CurrentCalls();assertTrue(calls.begin());
            if(!bound || result.get())calls.fence();
            assertFalse(calls.allowed());assertTrue(calls.inFlight());assertFalse(calls.local());
            calls.end();assertFalse(calls.begin());
        }
    }
    private static Object invalidationBinding(Object owner,long generation) throws Exception {
        final var type=Class.forName(OwnedReceiveRouteLease.class.getName()+"$InvalidationBinding");
        final var constructor=type.getDeclaredConstructor(Object.class,long.class);constructor.setAccessible(true);
        return constructor.newInstance(owner,generation);
    }
    private static boolean bindInvalidation(Object binding,long generation) throws Exception {
        final var method=binding.getClass().getDeclaredMethod("bind",long.class);method.setAccessible(true);
        return (Boolean)method.invoke(binding,generation);
    }
    private static boolean admitInvalidation(Object binding,Object owner,long generation,long torGeneration) throws Exception {
        final var method=binding.getClass().getDeclaredMethod("admit",Object.class,long.class,long.class);method.setAccessible(true);
        return (Boolean)method.invoke(binding,owner,generation,torGeneration);
    }
    private static boolean invalidationFrame(int code,int flags,boolean reply,boolean descriptors,int bytes) throws Exception {
        final var method=OwnedReceiveRouteLease.class.getDeclaredMethod("invalidationFrame",int.class,int.class,boolean.class,boolean.class,int.class);
        method.setAccessible(true);return (Boolean)method.invoke(null,code,flags,reply,descriptors,bytes);
    }
}
