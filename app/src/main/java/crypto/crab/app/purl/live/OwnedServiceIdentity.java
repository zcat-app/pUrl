package crypto.crab.app.purl.live;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;
import crypto.crab.app.purl.model.OwnedContentFdGuard;
import crypto.crab.app.purl.model.OwnedContentService;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/** An identity-only challenge for an existing private service. It grants no operation or retirement. */
public final class OwnedServiceIdentity {
    public static final int TRANSACTION = IBinder.FIRST_CALL_TRANSACTION + 12;
    private static final int MAGIC = 0x50424931;
    public static final int CHALLENGE_BYTES = 128, BIRTH_BYTES = 48;
    private static final int REPLY_BYTES = 4 + CHALLENGE_BYTES + BIRTH_BYTES;
    private static final long DEADLINE_MS = 5000;
    private static final Semaphore IDENTITY_RPC = new Semaphore(1);

    public enum Role {
        STORAGE(OwnedContentService.class, ":owned_content"),
        TRANSFER(OwnedTransferService.class, ":live_transfer");

        private final Class<?> component;
        private final String suffix;

        Role(Class<?> component, String suffix) {
            this.component = component;
            this.suffix = suffix;
        }
    }

    private OwnedServiceIdentity() { }

    public record Challenge(OwnedTransferService.Job job, UUID nonce) {
        public Challenge {
            if (job == null || !OwnedTransferService.Job.uuid(nonce)) throw new IllegalArgumentException("Identity challenge");
        }

        public static Challenge fresh(OwnedTransferService.Job job) { return new Challenge(job, UUID.randomUUID()); }

        public boolean matches(Challenge other) {
            return other != null && nonce.equals(other.nonce) && job.same(other.job);
        }

        public void write(Parcel data) {
            data.writeInt(job.incoming ? 1 : 0);
            job.write(data);
            writeUuid(data, nonce);
        }

        public static Challenge read(Parcel data) throws IOException {
            if (data.dataAvail() < CHALLENGE_BYTES) throw refused();
            final int direction = data.readInt();
            if (direction != 0 && direction != 1) throw refused();
            final var job = direction == 1 ? OwnedTransferService.Job.readReceive(data) : OwnedTransferService.Job.read(data);
            return new Challenge(job, readUuid(data));
        }
    }

    public record Birth(int pid, int uid, long ticks, UUID boot, UUID incarnation) {
        public Birth {
            if (pid <= 0 || uid < 10000 || ticks <= 0 || !OwnedTransferService.Job.uuid(boot)
                    || !OwnedTransferService.Job.uuid(incarnation)) throw new IllegalArgumentException("Service birth");
        }

        public boolean matchesCaller(int callerPid, int callerUid, UUID expectedBoot) {
            return pid == callerPid && uid == callerUid && boot.equals(expectedBoot);
        }

        public void write(Parcel data) {
            data.writeInt(pid);
            data.writeInt(uid);
            data.writeLong(ticks);
            writeUuid(data, boot);
            writeUuid(data, incarnation);
        }

        public static Birth read(Parcel data) throws IOException {
            if (data.dataAvail() < BIRTH_BYTES) throw refused();
            try {
                return new Birth(data.readInt(), data.readInt(), data.readLong(), readUuid(data), readUuid(data));
            } catch (IllegalArgumentException rejected) { throw refused(); }
        }
    }

    /** Produced only from a matching response by the framework-delivered exact component. */
    public static final class Verified {
        public final IBinder endpoint;
        public final Birth birth;

        private Verified(IBinder endpoint, Birth birth) {
            this.endpoint = endpoint;
            this.birth = birth;
        }

        public boolean current() { return endpoint.isBinderAlive(); }
    }

    public static Birth self(Context context, Role role, UUID boot, UUID incarnation) throws IOException {
        final var packageName = context.getPackageName();
        if (!(packageName + role.suffix).equals(Application.getProcessName())) throw refused();
        if (role == Role.TRANSFER) OwnedTransferBoundary.requireAdmitted();
        else OwnedContentFdGuard.requireAdmitted();
        final int pid = Process.myPid(), uid = Process.myUid();
        final long ticks = OwnedProcessObserver.forSelf(packageName, pid, uid, role.suffix, boot).observe();
        return new Birth(pid, uid, ticks, boot, incarnation);
    }

    public static Challenge request(Parcel data, Parcel reply, int flags) throws IOException {
        if (reply == null || !OwnedTransferService.synchronous(flags) || Binder.getCallingUid() != Process.myUid()
                || Binder.getCallingPid() <= 0 || Binder.getCallingPid() == Process.myPid() || data.hasFileDescriptors()
                || data.dataSize() > 256 || data.dataAvail() < 4 || data.readInt() != MAGIC) throw refused();
        return Challenge.read(data);
    }

    public static void reply(Parcel reply, Challenge challenge, Birth birth) {
        reply.writeInt(MAGIC);
        challenge.write(reply);
        birth.write(reply);
    }

    /** No AUTO_CREATE and no retry. The nested proof RPCs are scalar Binder handlers only. */
    public static Verified verifyExisting(Context context, Role role, Challenge challenge, IBinder witness) throws IOException {
        if (Looper.getMainLooper() == Looper.myLooper() || (role == Role.STORAGE) != (witness != null)) throw refused();
        final var connection = new Connection(new ComponentName(context, role.component));
        final long deadline = SystemClock.elapsedRealtime() + DEADLINE_MS;
        boolean bound = false;
        try {
            bound = context.bindService(new Intent().setComponent(connection.expected), connection, 0);
            if (!bound || !connection.finished.await(DEADLINE_MS, TimeUnit.MILLISECONDS)) throw refused();
            final var endpoint = connection.endpoint;
            if (endpoint == null || !endpoint.isBinderAlive() || connection.invalid.get()) throw refused();
            return receiveBounded(connection,endpoint,challenge,witness,deadline);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw refused();
        } catch (RuntimeException rejected) { throw refused(); }
        finally {
            connection.invalid.set(true);
            if (bound) context.unbindService(connection);
        }
    }

    /** A timed-out Binder call keeps its own slot until it actually returns. */
    private static Verified receiveBounded(Connection connection, IBinder endpoint, Challenge challenge,
            IBinder witness,long deadline) throws IOException,InterruptedException {
        if (SystemClock.elapsedRealtime()>=deadline || !IDENTITY_RPC.tryAcquire()) throw refused();
        final var receive=new FutureTask<Verified>(() -> receive(connection,endpoint,challenge,witness,deadline));
        try {
            final var thread=new Thread(() -> {
                try { receive.run(); }
                finally { IDENTITY_RPC.release(); }
            },"owned-service-identity");
            thread.setDaemon(true);
            thread.start();
        } catch (RuntimeException | LinkageError rejected) {
            IDENTITY_RPC.release();
            throw refused();
        }
        try {
            final long left=deadline-SystemClock.elapsedRealtime();
            if (left<=0) throw refused();
            final var proof=receive.get(left,TimeUnit.MILLISECONDS);
            if (!proof.current() || connection.invalid.get() || SystemClock.elapsedRealtime()>=deadline) throw refused();
            return proof;
        } catch (ExecutionException | TimeoutException rejected) { throw refused(); }
        finally { if (!receive.isDone()) receive.cancel(false); }
    }

    private static Verified receive(Connection connection, IBinder endpoint, Challenge challenge,
            IBinder witness,long deadline) throws IOException, RemoteException {
        final var data=Parcel.obtain();
        final var response=Parcel.obtain();
        try {
            data.writeInt(MAGIC);
            challenge.write(data);
            if (witness!=null) data.writeStrongBinder(witness);
            if (connection.invalid.get() || SystemClock.elapsedRealtime()>=deadline
                    || !endpoint.transact(TRANSACTION,data,response,0) || response.hasFileDescriptors()
                    || response.dataSize()!=REPLY_BYTES || response.readInt()!=MAGIC
                    || !challenge.matches(Challenge.read(response))) throw refused();
            final var birth=Birth.read(response);
            if (birth.uid!=Process.myUid() || birth.pid==Process.myPid() || !birth.boot.equals(challenge.job.boot)
                    || response.dataAvail()!=0 || !endpoint.isBinderAlive() || connection.invalid.get()) throw refused();
            return new Verified(endpoint,birth);
        } finally { data.recycle(); response.recycle(); }
    }

    private static final class Connection implements ServiceConnection {
        private final ComponentName expected;
        private final CountDownLatch finished = new CountDownLatch(1);
        private final AtomicBoolean invalid = new AtomicBoolean();
        private volatile IBinder endpoint;

        private Connection(ComponentName expected) { this.expected = expected; }

        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            if (invalid.get() || !expected.equals(name) || endpoint != null || service == null) invalidate();
            else { endpoint = service; finished.countDown(); }
        }
        @Override public void onServiceDisconnected(ComponentName name) { invalidate(); }
        @Override public void onBindingDied(ComponentName name) { invalidate(); }
        @Override public void onNullBinding(ComponentName name) { invalidate(); }

        private void invalidate() {
            invalid.set(true);
            finished.countDown();
        }
    }

    public static void writeUuid(Parcel data, UUID value) {
        data.writeLong(value.getMostSignificantBits());
        data.writeLong(value.getLeastSignificantBits());
    }

    public static UUID readUuid(Parcel data) throws IOException {
        if (data.dataAvail() < 16) throw refused();
        final var value = new UUID(data.readLong(), data.readLong());
        if (!OwnedTransferService.Job.uuid(value)) throw refused();
        return value;
    }

    private static IOException refused() { return new IOException("Original service identity refused"); }
}
