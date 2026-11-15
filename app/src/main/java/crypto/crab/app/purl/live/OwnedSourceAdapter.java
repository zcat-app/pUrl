package crypto.crab.app.purl.live;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;

import crypto.crab.app.purl.model.OwnedContentService;
import deliverycore.Client;
import deliverycore.Events;
import deliverycore.SendOperation;
import deliverycore.Source;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Dormant callback prerequisite. No Start, selected/kept source, quota, scan or publication grant. */
final class OwnedSourceAdapter implements Source {
    private final Connection connection;
    private final Client nativeClient;
    private final OwnedSourceState state;
    private volatile SendOperation nativeOperation;
    private boolean constructionFailed;
    private OwnedSourceAdapter(Connection connection, Client client, OwnedSourceReceipt receipt) {
        this.connection = connection; nativeClient = client;
        state = new OwnedSourceState(receipt.facts, receipt.digest);
    }
    /** Caller receives the retained failure owner too; it must not discard/rebind/release quotas. */
    static OwnedSourceAdapter capture(Connection connection, Client client, long allocation,
            long length, byte[] digest, String suggestedName, Events events) throws IOException {
        worker();
        if (connection == null || client == null || digest == null || digest.length != 32
                || allocation <= 0 || length < 0 || length > LiveFilePolicy.MAX_BYTES) throw OwnedSourceReceipt.refused();
        final OwnedSourceAdapter result;
        synchronized (connection.rpc) {
            connection.current();
            if (connection.sourceClaimed) throw OwnedSourceReceipt.refused();
            connection.working.sourceCall();
            connection.sourceClaimed = true; // Unknown OPEN cannot authorize a replacement.
            final var opened = connection.source(OwnedSourceReceipt.OPEN,
                    body(OwnedSourceReceipt.OPEN, allocation, length, digest), 0, null);
            opened.check(connection.high, connection.low, connection.pid, connection.sequence,
                    allocation, length, digest, null);
            result = new OwnedSourceAdapter(connection, client, opened);
            connection.adapter = result;
        }
        try {
            connection.current();
            // Sole native factory: no caller-provided/default SendOperation, equals or guessed ID.
            result.nativeOperation = result.nativeClient.newSend(result.state.facts[2], length,
                    suggestedName, result, events);
            if (result.nativeOperation == null) throw OwnedSourceReceipt.refused();
            connection.current();
            result.state.bind(result.nativeOperation.id(), result.nativeOperation.sourceGeneration(),
                    result.nativeOperation.declaredBytes());
        } catch (Exception | LinkageError unavailable) {
            result.constructionFailed = true; result.state.fence();
            // Retain any actual returned native reference, including unknown metadata.
            if (result.nativeOperation != null) {
                try { result.nativeOperation.cancel(); }
                catch (RuntimeException | LinkageError unknown) { /* No native retirement claim. */ }
            }
            try { result.cancelOriginal(); }
            catch (IOException unknownClose) { /* Original action and connection remain owned. */ }
        } finally { result.state.leave(); }
        return result;
    }
    SendOperation capturedOperation() { return constructionFailed || !state.bound() ? null : nativeOperation; }
    boolean constructionFailed() { return constructionFailed; }
    /** Original leased object graph, never a caller-created Source or scalar retirement grant. */
    boolean originalFor(Client client, SendOperation operation, OwnedTransferService.Job job, long storagePid) {
        return job!=null && !job.incoming && !constructionFailed && client==nativeClient
                && operation!=null && operation==nativeOperation && state.currentOwner()
                && connection.sourceVersion==3 && !connection.dead && connection.pid==storagePid
                && connection.endpoint!=null && connection.endpoint.isBinderAlive() && connection.token.isBinderAlive()
                && state.facts[0]==job.source && state.facts[3]==job.operation
                && state.facts[4]==job.generation && state.facts[5]==job.length
                && java.security.MessageDigest.isEqual(state.digest,job.digest);
    }
    private void fenceNative() {
        state.fence();
        final var actual=nativeOperation;
        if(actual!=null)try{actual.cancel();}catch(RuntimeException | LinkageError retained){/* No retirement fact. */}
    }

    boolean readerRetired() { return state.retired(); } // Not native/JNI/pool/common-budget retirement.
    private static void worker() {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IllegalStateException("Owned source requires a worker");
    }
    @Override public int verify(long operation,long generation,long offset)throws Exception {
        worker();state.enter(operation,generation,false);
        try {
            synchronized(connection.rpc) {
                state.verificationRequest(offset);connection.working.sourceCall();
                final var reply=connection.source(OwnedSourceReceipt.VERIFY,
                        body(OwnedSourceReceipt.VERIFY,state.facts[3],state.facts[4],offset),0,state);
                check(reply);state.verifiedStep(offset);return 1;
            }
        }catch(IOException|RuntimeException failure){state.fence();throw OwnedSourceReceipt.refused();}
        finally{state.leave();}
    }
    @Override public byte[] read(long operation, long generation, long offset, int maximum) throws Exception {
        worker(); state.enter(operation, generation, false);
        try {
            synchronized (connection.rpc) {
                state.readRequest(offset, maximum);
                connection.working.sourceCall();
                final var reply = connection.source(OwnedSourceReceipt.READ,
                        readBody(state.facts[3], state.facts[4], offset, maximum), maximum, state);
                check(reply); state.readReturned(offset, maximum, reply.payload.length);
                return reply.payload; // Fresh bounded array, never mutated/reused by this adapter.
            }
        } catch (IOException | RuntimeException failure) { state.fence(); throw OwnedSourceReceipt.refused(); }
        finally { state.leave(); }
    }
    @Override public int closeVerified(long operation, long generation, long length, byte[] digest) throws Exception {
        worker(); state.enter(operation, generation, false);
        try {
            synchronized (connection.rpc) {
                state.finishRequest(length, digest);
                connection.working.sourceCall();
                final var reply = connection.source(OwnedSourceReceipt.FINISH,
                        body(OwnedSourceReceipt.FINISH, state.facts[3], state.facts[4], length, digest), 0, state);
                check(reply);
                return state.closePublicationAllowed() ? 1 : 0;
            }
        } catch (IOException | RuntimeException failure) { state.fence(); throw OwnedSourceReceipt.refused(); }
        finally { state.leave(); }
    }
    @Override public int cancel(long operation, long generation) throws Exception {
        worker(); state.enter(operation, generation, true); state.fence();
        try { return cancelOriginal(); } finally { state.leave(); }
    }
    private int cancelOriginal() throws IOException {
        state.fence();
        synchronized (connection.rpc) {
            if (!state.issueCancel()) return state.closed() ? 1 : 0;
            connection.working.sourceCall();
            final var reply = connection.source(OwnedSourceReceipt.CANCEL,
                    body(OwnedSourceReceipt.CANCEL, state.facts[3], state.facts[4]), 0, state);
            check(reply); return 1;
        }
    }
    @Override public int retired(long operation, long generation) throws Exception {
        worker(); state.tags(operation, generation);
        return state.retired() ? 1 : 0; // Own observation excluded; Go separately owns its callback return.
    }
    private void check(OwnedSourceReceipt reply) throws IOException {
        reply.check(connection.high, connection.low, connection.pid, connection.sequence,
                state.facts[0], state.facts[5], state.digest, state.facts);
    }
    private static byte[] body(int command, Object... values) throws IOException {
        final var bytes = new ByteArrayOutputStream(60); final var out = new DataOutputStream(bytes);
        out.writeInt(command);
        for (final var value : values) {
            if (value instanceof Long) out.writeLong((Long) value);
            else if (value instanceof byte[]) out.write((byte[]) value);
            else throw OwnedSourceReceipt.refused();
        }
        return bytes.toByteArray();
    }
    private static byte[] readBody(long action, long generation, long offset, int maximum) throws IOException {
        final var bytes = new ByteArrayOutputStream(32); final var out = new DataOutputStream(bytes);
        out.writeInt(OwnedSourceReceipt.READ); out.writeLong(action); out.writeLong(generation);
        out.writeLong(offset); out.writeInt(maximum); return bytes.toByteArray();
    }

    /** Actual explicit Service binding; one client/token/sequence and no extra executor/worker. */
    static final class Connection implements ServiceConnection, AutoCloseable {
        private final Object rpc = new Object();
        private final Context context;
        private final OwnedTransferMetadata working;
        private final IBinder token;
        private final CountDownLatch connected = new CountDownLatch(1);
        private volatile IBinder endpoint;
        private volatile boolean dead;
        private volatile OwnedSourceAdapter adapter;
        private boolean binding, sourceClaimed;
        private long high, low, pid, sequence;
        private int sourceVersion = 2;
        private Connection(Context context) { this.context = context; token = new Binder(); working = new OwnedTransferMetadata(); }
        private Connection(IBinder endpoint, IBinder token, long high, long low, long pid, OwnedTransferMetadata working) throws IOException {
            if (endpoint == null || token == null || pid == Process.myPid() || working == null) throw OwnedSourceReceipt.refused();
            this.context = null; this.working = working; this.endpoint = endpoint; this.token = token;
            this.high = high; this.low = low; this.pid = pid; sourceVersion = 3;
            OwnedSourceReceipt.checkStatus(new long[]{0, high, low, pid, 0, 0, 0, 0, 0, 0, 0, 0}, high, low, pid, 0);
            try { endpoint.linkToDeath(this::invalidate, 0); }
            catch (android.os.RemoteException failure) { invalidate(); throw OwnedSourceReceipt.refused(); }
        }
        static Connection leased(IBinder endpoint, IBinder token, long high, long low, long pid) throws IOException {
            return leased(endpoint, token, high, low, pid, new OwnedTransferMetadata());
        }
        static Connection leased(IBinder endpoint, IBinder token, long high, long low, long pid,
                OwnedTransferMetadata working) throws IOException {
            worker(); return new Connection(endpoint, token, high, low, pid, working);
        }
        static Connection bind(Context context) throws Exception {
            worker();
            if (context == null) throw OwnedSourceReceipt.refused();
            final var connection = new Connection(context.getApplicationContext());
            connection.binding = connection.context.bindService(new Intent(connection.context, OwnedContentService.class),
                    connection, Context.BIND_AUTO_CREATE);
            if (!connection.binding) throw OwnedSourceReceipt.refused();
            try {
                if (!connection.connected.await(30, TimeUnit.SECONDS)) throw OwnedSourceReceipt.refused();
                synchronized (connection.rpc) { connection.open(); }
                return connection;
            } catch (Exception | LinkageError failure) {
                connection.close(); throw failure;
            }
        }
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            if (!new ComponentName(context, OwnedContentService.class).equals(name) || service == null || dead) {
                invalidate(); connected.countDown(); return;
            }
            endpoint = service;
            try { service.linkToDeath(this::invalidate, 0); }
            catch (android.os.RemoteException failure) { invalidate(); }
            connected.countDown();
        }
        @Override public void onServiceDisconnected(ComponentName name) { invalidate(); }
        @Override public void onBindingDied(ComponentName name) { invalidate(); }
        @Override public void onNullBinding(ComponentName name) { invalidate(); connected.countDown(); }
        private void invalidate() {
            dead = true;
            final var owned = adapter; if (owned != null) owned.fenceNative();
            // Request cancellation on this exact retained native result; never wait for Source I/O.
        }
        private void current() throws IOException { if (dead || endpoint == null) throw OwnedSourceReceipt.refused(); }
        private void open() throws Exception {
            final var values = v1(body(0), true);
            high = values[1]; low = values[2]; pid = values[3];
            OwnedSourceReceipt.checkStatus(values, high, low, pid, 0);
            if (pid == Process.myPid()) { invalidate(); throw OwnedSourceReceipt.refused(); }
        }
        /** Existing bounded v1 producer/status seam on THIS client only; no product admission. */
        long[] v1(byte[] request) throws Exception {
            worker(); synchronized (rpc) {
                if (sourceClaimed || sourceVersion != 2) throw OwnedSourceReceipt.refused();
                return v1(request, false);
            }
        }
        private long[] v1(byte[] body, boolean opening) throws Exception {
            current();
            if (body == null || body.length < 4 || body.length > OwnedContentService.MAX_BODY) throw OwnedSourceReceipt.refused();
            final long request = opening ? 0 : next();
            final var data = Parcel.obtain(); final var reply = Parcel.obtain();
            try {
                envelope(data, 1, request, body.clone());
                if (!endpoint.transact(OwnedContentService.TRANSACTION, data, reply, 0)
                        || reply.hasFileDescriptors() || reply.dataSize() != 100 || reply.readInt() != 12) throw OwnedSourceReceipt.refused();
                final var values = new long[12]; for (int i = 0; i < 12; i++) values[i] = reply.readLong();
                current();
                if (!opening) OwnedSourceReceipt.checkStatus(values, high, low, pid, request);
                return values;
            } catch (Exception failure) { invalidate(); throw OwnedSourceReceipt.refused(); }
            finally { data.recycle(); reply.recycle(); }
        }
        private long next() throws IOException {
            if (sequence == Long.MAX_VALUE) { invalidate(); throw OwnedSourceReceipt.refused(); }
            return ++sequence; // Reserve once; no automatic replay/rebind after unknown delivery.
        }
        private void envelope(Parcel data, int version, long request, byte[] body) {
            data.writeInt(OwnedSourceReceipt.MAGIC); data.writeInt(version); data.writeStrongBinder(token);
            data.writeLong(high); data.writeLong(low); data.writeLong(request); data.writeByteArray(body);
        }
        private OwnedSourceReceipt source(int command, byte[] body, int maximum, OwnedSourceState owner) throws IOException {
            current();
            if (body.length < 4 || body.length > 60) throw OwnedSourceReceipt.refused();
            final long request = next();
            final var data = Parcel.obtain(); final var reply = Parcel.obtain();
            if (owner != null) owner.transaction(true);
            try {
                envelope(data, sourceVersion, request, body);
                if (!endpoint.transact(OwnedContentService.TRANSACTION + 1, data, reply, 0)) throw OwnedSourceReceipt.refused();
                final var value = OwnedSourceReceipt.decode(new ParcelInput(reply), command, maximum, sourceVersion,
                        sourceVersion == 3 && command == OwnedSourceReceipt.READ && owner != null ? owner::chargeReply : null);
                if (value.status[0] < 0 || value.status[0] > 1) throw OwnedSourceReceipt.refused();
                final var status = value.status.clone(); status[0] = 0;
                OwnedSourceReceipt.checkStatus(status, high, low, pid, request);
                if (owner != null && (command == OwnedSourceReceipt.FINISH || command == OwnedSourceReceipt.CANCEL))
                    owner.authenticatedClose(value, high, low, pid, request);
                // A fully authenticated close fact is retained before a concurrent death/fence
                // refuses logical return. Error/malformed/lost receipts never reach that fact.
                current();
                return value; // Explicit error is authenticated, allowing only original-action cancellation.
            } catch (IOException | android.os.RemoteException | RuntimeException failure) {
                invalidate(); throw OwnedSourceReceipt.refused();
            } finally {
                data.recycle(); reply.recycle(); if (owner != null) owner.transaction(false);
            }
        }
        @Override public void close() {
            invalidate();
            if (binding) {
                try { context.unbindService(this); binding = false; }
                catch (RuntimeException unknown) { /* No handle/pool/worker retirement inference. */ }
            }
        }
    }
    static final class ParcelInput implements OwnedSourceReceipt.Input {
        private final Parcel parcel;
        ParcelInput(Parcel parcel) { this.parcel = parcel; }
        @Override public int size() { return parcel.dataSize(); }
        @Override public boolean hasDescriptors() { return parcel.hasFileDescriptors(); }
        @Override public int available() { return parcel.dataAvail(); }
        @Override public int integer() { return parcel.readInt(); }
        @Override public long wide() { return parcel.readLong(); }
        @Override public void bytes(byte[] value) {
            parcel.setDataPosition(parcel.dataPosition() - 4);
            parcel.readByteArray(value); // Reconsume validated prefix; framework consumes padding.
        }
    }
}
