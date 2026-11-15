package crypto.crab.app.purl.live;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.UUID;

import static org.junit.Assert.*;

/** Explicit wire/lifecycle models, not Android Parcel/Binder/Service or generated JNI fakes. */
public final class OwnedSourceAdapterModelTest {
    private static final UUID EPOCH = UUID.fromString("b3ec16c2-e2cf-4b9e-8a80-08dd457a8a3d");
    private static final long PID = 123, SEQUENCE = 7, NATIVE = 100;
    private static final long[] FACTS = {11, 21, 3, 31, 1, 3};
    private static byte[] hash() throws Exception { return MessageDigest.getInstance("SHA-256").digest(new byte[]{1, 2, 3}); }
    private static long[] status() {
        return new long[]{0, EPOCH.getMostSignificantBits(), EPOCH.getLeastSignificantBits(), PID,
                82192 + 65536 + 3, 0, 0, 1, 0, 0, FACTS[0], SEQUENCE};
    }
    private static byte[] frame(int command, long[] status, long[] facts, byte[] digest, byte[] payload) throws Exception {
        final var bytes = new ByteArrayOutputStream(); final var out = new DataOutputStream(bytes);
        out.writeInt(OwnedSourceReceipt.MAGIC); out.writeInt(2); out.writeInt(command);
        out.writeInt(status.length); for (long value : status) out.writeLong(value);
        out.writeInt(facts.length); for (long value : facts) out.writeLong(value);
        out.writeInt(digest.length); out.write(digest); out.writeInt(payload.length); out.write(payload);
        for (int i = payload.length; i < ((payload.length + 3) & ~3); i++) out.writeByte(0);
        return bytes.toByteArray();
    }
    private static final class ModelInput implements OwnedSourceReceipt.Input {
        final byte[] encoded;
        final DataInputStream input;
        boolean descriptors;
        int byteCalls;
        ModelInput(byte[] encoded) { this.encoded = encoded; input = new DataInputStream(new ByteArrayInputStream(encoded)); }
        @Override public int size() { return encoded.length; }
        @Override public boolean hasDescriptors() { return descriptors; }
        @Override public int available() { try { return input.available(); } catch (IOException e) { throw new AssertionError(e); } }
        @Override public int integer() throws IOException { return input.readInt(); }
        @Override public long wide() throws IOException { return input.readLong(); }
        @Override public void bytes(byte[] value) throws IOException {
            byteCalls++; input.readFully(value);
            for (int i = value.length; i < ((value.length + 3) & ~3); i++) input.readByte();
        }
    }
    private interface Attempt { void run() throws Exception; }
    private static void refused(Attempt attempt) throws Exception {
        try { attempt.run(); fail("Expected bounded/currentness refusal"); }
        catch (IOException expected) { assertEquals("Owned source receipt refused", expected.getMessage()); }
    }
    private static OwnedSourceReceipt decode(ModelInput input, int command, int maximum) throws Exception {
        return OwnedSourceReceipt.decode(input, command, maximum);
    }
    private static OwnedSourceState state() throws Exception {
        final var state = new OwnedSourceState(FACTS, hash());
        state.bind(NATIVE, FACTS[2], FACTS[5]); state.verifiedStep(0); state.leave(); return state;
    }

    @Test public void verificationMustCompleteBeforeFirstPayloadAndCannotReplay()throws Exception {
        final var facts=FACTS.clone();facts[5]=OwnedSourceReceipt.VERIFY_STEP+1;
        final var state=new OwnedSourceState(facts,hash());state.bind(NATIVE,3,facts[5]);state.leave();
        refused(()->state.readRequest(0,1));refused(()->state.verificationRequest(1));
        state.verifiedStep(0);refused(()->state.readRequest(0,1));refused(()->state.verifiedStep(0));
        state.verifiedStep(OwnedSourceReceipt.VERIFY_STEP);state.readRequest(0,1);
        refused(()->state.verificationRequest(facts[5]));
    }

    @Test public void exactAlignedReplyAuthenticatesEveryLineageWithoutAliasing() throws Exception {
        final var payload = new byte[]{1, 2, 3};
        final var input = new ModelInput(frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), payload));
        final var reply = decode(input, OwnedSourceReceipt.READ, 3);
        assertEquals(OwnedSourceReceipt.ENVELOPE + 4, input.size()); assertEquals(0, input.available());
        reply.check(EPOCH.getMostSignificantBits(), EPOCH.getLeastSignificantBits(), PID, SEQUENCE, 11, 3, hash(), FACTS);
        payload[0] = 9; assertArrayEquals(new byte[]{1, 2, 3}, reply.payload);
        assertNotEquals(reply.facts[1], reply.facts[3]); assertNotEquals(reply.facts[3], NATIVE);
    }
    @Test public void prefixesAndDescriptorsRefuseBeforePayloadAllocation() throws Exception {
        final var fd = new ModelInput(frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), new byte[0]));
        fd.descriptors = true; refused(() -> decode(fd, OwnedSourceReceipt.READ, 1)); assertEquals(0, fd.byteCalls);
        final var wrongArity = frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), new byte[0]);
        wrongArity[15] = 11;
        final var arity = new ModelInput(wrongArity);
        refused(() -> decode(arity, OwnedSourceReceipt.READ, 1)); assertEquals(0, arity.byteCalls);
        final var wrongFacts = frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), new byte[0]);
        wrongFacts[115] = 7;
        final var factsArity = new ModelInput(wrongFacts);
        refused(() -> decode(factsArity, OwnedSourceReceipt.READ, 1)); assertEquals(0, factsArity.byteCalls);
        final var wrongDigest = frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), new byte[0]);
        wrongDigest[167] = 31;
        final var digestArity = new ModelInput(wrongDigest);
        refused(() -> decode(digestArity, OwnedSourceReceipt.READ, 1)); assertEquals(0, digestArity.byteCalls);
        final var raw = frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), new byte[0]);
        raw[200] = 0x7f; raw[201] = (byte) 0xff; raw[202] = (byte) 0xff; raw[203] = (byte) 0xff;
        final var huge = new ModelInput(raw); refused(() -> decode(huge, OwnedSourceReceipt.READ, 1));
        assertEquals(1, huge.byteCalls); // Only fixed32B digest, never peer-sized payload.
    }
    @Test public void frameBoundsCommandsAndTrailingDataRefuse() throws Exception {
        refused(() -> decode(new ModelInput(frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), new byte[32769])), OwnedSourceReceipt.READ, 32768));
        refused(() -> decode(new ModelInput(frame(OwnedSourceReceipt.CANCEL, status(), FACTS, hash(), new byte[0])), OwnedSourceReceipt.FINISH, 0));
        final var raw = frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), new byte[0]);
        final var extra = java.util.Arrays.copyOf(raw, raw.length + 4);
        refused(() -> decode(new ModelInput(extra), OwnedSourceReceipt.READ, 1));
        refused(() -> decode(new ModelInput(raw), OwnedSourceReceipt.READ, -1));
    }
    @Test public void exactMaximumChunkAndTerminalEmptyDecode() throws Exception {
        final var maximum = new byte[32768]; maximum[32767] = 7;
        final var reply = decode(new ModelInput(frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), maximum)), OwnedSourceReceipt.READ, 32768);
        assertEquals(32972, OwnedSourceReceipt.ENVELOPE + reply.payload.length); assertEquals(7, reply.payload[32767]);
        assertEquals(0, decode(new ModelInput(frame(OwnedSourceReceipt.READ, status(), FACTS, hash(), new byte[0])), OwnedSourceReceipt.READ, 1).payload.length);
    }
    @Test public void sourceActionEpochPidSequenceDigestAndErrorAreDistinct() throws Exception {
        for (int index : new int[]{0, 1, 2, 3, 9, 10, 11}) {
            final var status = status(); status[index]++;
            final var reply = decode(new ModelInput(frame(OwnedSourceReceipt.READ, status, FACTS, hash(), new byte[0])), OwnedSourceReceipt.READ, 1);
            refused(() -> reply.check(EPOCH.getMostSignificantBits(), EPOCH.getLeastSignificantBits(), PID, SEQUENCE, 11, 3, hash(), FACTS));
        }
        for (int index = 0; index < 6; index++) {
            final var facts = FACTS.clone(); facts[index]++;
            final var reply = decode(new ModelInput(frame(OwnedSourceReceipt.READ, status(), facts, hash(), new byte[0])), OwnedSourceReceipt.READ, 1);
            refused(() -> reply.check(EPOCH.getMostSignificantBits(), EPOCH.getLeastSignificantBits(), PID, SEQUENCE, 11, 3, hash(), FACTS));
        }
        final var wrong = hash(); wrong[0] ^= 1;
        final var reply = decode(new ModelInput(frame(OwnedSourceReceipt.READ, status(), FACTS, wrong, new byte[0])), OwnedSourceReceipt.READ, 1);
        refused(() -> reply.check(EPOCH.getMostSignificantBits(), EPOCH.getLeastSignificantBits(), PID, SEQUENCE, 11, 3, hash(), FACTS));
    }
    @Test public void nonReadPayloadNeverBecomesClosureFact() throws Exception {
        final var reply = decode(new ModelInput(frame(OwnedSourceReceipt.FINISH, status(), FACTS, hash(), new byte[]{1})), OwnedSourceReceipt.FINISH, 1);
        refused(() -> reply.check(EPOCH.getMostSignificantBits(), EPOCH.getLeastSignificantBits(), PID, SEQUENCE, 11, 3, hash(), FACTS));
    }
    @Test public void exactOffsetPositiveProgressAndSeparateTerminalReadRequired() throws Exception {
        final var state = state();
        refused(() -> state.readReturned(0, 3, 0)); refused(() -> state.readRequest(1, 3));
        refused(() -> state.readRequest(0, 32769)); state.readReturned(0, 2, 2);
        refused(() -> state.readReturned(0, 1, 1)); state.readReturned(2, 1, 1);
        refused(() -> state.finishRequest(3, hash())); state.readReturned(3, 1, 0);
        state.finishRequest(3, hash()); final var wrong = hash(); wrong[0] ^= 1;
        refused(() -> state.finishRequest(3, wrong)); refused(() -> state.finishRequest(4, hash()));
        assertFalse(state.retired());
    }
    @Test public void successfulReaderClosePreservesOriginalSendOwnerUntilExplicitFence() throws Exception {
        final var state=state();state.readReturned(0,3,3);state.readReturned(3,1,0);
        state.enter(NATIVE,3,false);state.transaction(true);
        state.finishRequest(3,hash());assertTrue(state.closeObserved());assertFalse(state.retired());
        state.transaction(false);assertFalse(state.retired());state.leave();
        assertTrue(state.retired());assertTrue(state.currentOwner());
        state.fence();assertFalse(state.currentOwner());assertTrue(state.retired());
    }
    @Test public void nativeTagCannotBeSourceOrActionId() throws Exception {
        final var state = state();
        refused(() -> state.tags(FACTS[1], FACTS[2])); refused(() -> state.tags(FACTS[3], FACTS[4]));
        refused(() -> state.tags(NATIVE, FACTS[2] + 1)); state.tags(NATIVE, FACTS[2]);
    }
    @Test public void successfulFinishRacingFenceRetainsCloseButNeverPublication() throws Exception {
        final var state = state(); state.readReturned(0, 3, 3); state.readReturned(3, 1, 0);
        state.enter(NATIVE, 3, false); state.transaction(true); state.finishRequest(3, hash());
        state.fence(); assertFalse(state.closeObserved()); assertFalse(state.retired());
        state.transaction(false); assertFalse(state.retired()); state.leave(); assertTrue(state.retired());
        refused(() -> state.readRequest(3, 1)); assertFalse(state.issueCancel());
    }
    @Test public void cancelWhileReadHeldCannotReleaseEnteredBodyOrLateBytes() throws Exception {
        final var state = state(); state.enter(NATIVE, 3, false); state.transaction(true);
        state.enter(NATIVE, 3, true); state.fence(); assertTrue(state.issueCancel());
        refused(() -> state.readReturned(0, 3, 3)); assertFalse(state.retired());
        state.transaction(false); state.closeObserved(); state.leave(); assertFalse(state.retired());
        state.leave(); assertTrue(state.retired());
    }
    @Test public void deathAndFailedLostCloseNeverMintRetirementOrRetry() throws Exception {
        final var state = state(); state.enter(NATIVE, 3, false); state.transaction(true);
        state.fence(); state.transaction(false); state.leave(); assertFalse(state.retired());
        assertTrue(state.issueCancel()); assertFalse(state.issueCancel()); assertFalse(state.retired());
        assertArrayEquals(FACTS, state.facts); refused(() -> state.readRequest(0, 1));
    }
    @Test public void constructionFailureClosesOriginalActionWithoutGuessedNativeId() throws Exception {
        final var state = new OwnedSourceState(FACTS, hash()); // Explicit unbound model, no fake JNI constructor.
        state.fence(); refused(() -> state.tags(1, 3)); assertFalse(state.bound());
        assertTrue(state.issueCancel()); assertEquals(31, state.facts[3]); assertEquals(1, state.facts[4]);
        state.transaction(true); state.closeObserved(); assertFalse(state.retired());
        state.transaction(false); assertFalse(state.retired()); state.leave(); assertTrue(state.retired());
        assertFalse(state.issueCancel());
    }
    @Test public void invalidNativeMetadataKeepsOriginalActionUntilPositiveCleanup() throws Exception {
        for (long[] metadata : new long[][]{{0, 3, 3}, {1, 4, 3}, {1, 3, 4}}) {
            final var state = new OwnedSourceState(FACTS, hash());
            refused(() -> state.bind(metadata[0], metadata[1], metadata[2]));
            state.fence(); assertTrue(state.issueCancel()); state.leave();
            assertFalse(state.retired()); assertEquals(31, state.facts[3]);
            state.closeObserved(); assertTrue(state.retired());
        }
    }
    @Test public void emptySourceStillRequiresTerminalObservationAndClose() throws Exception {
        final var facts = FACTS.clone(); facts[5] = 0;
        final var state = new OwnedSourceState(facts, hash()); state.bind(NATIVE, 3, 0); state.verifiedStep(0); state.leave();
        refused(() -> state.finishRequest(0, hash())); state.readReturned(0, 1, 0);
        state.finishRequest(0, hash()); assertFalse(state.retired()); state.closeObserved(); assertTrue(state.retired());
    }
    @Test public void callbackBoundFencesWithoutManufacturingClose() throws Exception {
        final var state = state();
        for (int i = 0; i < 64; i++) state.enter(NATIVE, 3, false);
        refused(() -> state.enter(NATIVE, 3, true)); assertFalse(state.retired());
        for (int i = 0; i < 64; i++) state.leave();
        assertFalse(state.retired()); refused(() -> state.readRequest(0, 1));
        state.closeObserved(); assertTrue(state.retired());
    }
    @Test public void actualHeldModelBodyReturnsBeforePhysicalFactCanRetire() throws Exception {
        final var state = state(); final var entered = new java.util.concurrent.CountDownLatch(1);
        final var release = new java.util.concurrent.CountDownLatch(1);
        final var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        final var thread = new Thread(() -> {
            try {
                state.enter(NATIVE, 3, false); state.transaction(true); entered.countDown();
                try {
                    if (!release.await(3, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Held model release missing");
                    refused(() -> state.readReturned(0, 3, 3));
                } finally { state.transaction(false); state.leave(); }
            } catch (Throwable error) { failure.set(error); }
        });
        thread.start();
        try {
            assertTrue(entered.await(3, java.util.concurrent.TimeUnit.SECONDS));
            state.fence(); state.closeObserved(); assertFalse(state.retired());
        } finally { release.countDown(); thread.join(4000); }
        assertFalse(thread.isAlive()); assertNull(failure.get()); assertTrue(state.retired());
    }
    @Test public void authenticatedCloseSurvivesDeathFenceButErrorOrForeignActionCannot() throws Exception {
        for (int command : new int[]{OwnedSourceReceipt.FINISH, OwnedSourceReceipt.CANCEL}) {
            final var state = state(); state.enter(NATIVE, 3, true); state.transaction(true);
            final var reply = decode(new ModelInput(frame(command, status(), FACTS, hash(), new byte[0])), command, 0);
            state.fence(); // Models death delivered after reply bytes arrived, before currentness observation.
            state.authenticatedClose(reply, EPOCH.getMostSignificantBits(), EPOCH.getLeastSignificantBits(), PID, SEQUENCE);
            assertTrue(state.closed()); assertFalse(state.closePublicationAllowed()); assertFalse(state.retired());
            state.transaction(false); state.leave(); assertTrue(state.retired());
            for (boolean explicitError : new boolean[]{false, true}) {
                final var unknown = state(); unknown.fence();
                final var status = status(); final var facts = FACTS.clone();
                if (explicitError) status[0] = 1; else facts[3]++;
                final var invalid = decode(new ModelInput(frame(command, status, facts, hash(), new byte[0])), command, 0);
                refused(() -> unknown.authenticatedClose(invalid, EPOCH.getMostSignificantBits(), EPOCH.getLeastSignificantBits(), PID, SEQUENCE));
                assertFalse(unknown.closed()); assertFalse(unknown.retired());
            }
        }
    }
    @Test public void fencedOriginalCloseRejectsForeignNativeSourceActionEpochAndGenerationWithoutRetiringAnotherReader() throws Exception {
        final var original=state();original.fence();
        refused(()->original.enter(NATIVE+1,FACTS[2],true));
        refused(()->original.enter(NATIVE,FACTS[2]+1,true));
        refused(()->original.enter(FACTS[3],FACTS[4],true));
        assertFalse(original.closed());assertFalse(original.retired());
        for(int changed=0;changed<FACTS.length;changed++) {
            final var foreign=FACTS.clone();foreign[changed]++;
            final var reply=decode(new ModelInput(frame(OwnedSourceReceipt.CANCEL,status(),foreign,hash(),new byte[0])),OwnedSourceReceipt.CANCEL,0);
            refused(()->original.authenticatedClose(reply,EPOCH.getMostSignificantBits(),EPOCH.getLeastSignificantBits(),PID,SEQUENCE));
            assertFalse(original.closed());assertFalse(original.retired());
        }
        final var reply=decode(new ModelInput(frame(OwnedSourceReceipt.CANCEL,status(),FACTS,hash(),new byte[0])),OwnedSourceReceipt.CANCEL,0);
        refused(()->original.authenticatedClose(reply,EPOCH.getMostSignificantBits()+1,EPOCH.getLeastSignificantBits(),PID,SEQUENCE));
        refused(()->original.authenticatedClose(reply,EPOCH.getMostSignificantBits(),EPOCH.getLeastSignificantBits(),PID+1,SEQUENCE));
        original.enter(NATIVE,FACTS[2],true);assertTrue(original.issueCancel());
        original.authenticatedClose(reply,EPOCH.getMostSignificantBits(),EPOCH.getLeastSignificantBits(),PID,SEQUENCE);
        assertTrue(original.closed());assertFalse(original.retired());original.leave();assertTrue(original.retired());
        assertFalse(original.closePublicationAllowed());
    }

}
