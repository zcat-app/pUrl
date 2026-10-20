package crypto.crab.app.purl.dnsvpn;

import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import android.os.Binder;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Opt-in emulator discriminator. No production integration, forwarding or automatic restart. */
public final class DnsVpnTrialService extends VpnService {
    public static final long MAX_LIFETIME_MS = 120_000;
    private Session session;

    public final class LocalBinder extends Binder {
        public Session begin() throws Exception { return beginTrial(); }
    }
    @Override public IBinder onBind(Intent intent) {
        if (SERVICE_INTERFACE.equals(intent.getAction())) return super.onBind(intent);
        return new LocalBinder();
    }
    private Session beginTrial() throws Exception {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper())
            throw new IllegalStateException("Main-thread trial admission");
        if (session != null) throw new IllegalStateException("One attempt per binding; no restart");
        if (!(android.os.Build.HARDWARE.equals("ranchu") || android.os.Build.HARDWARE.equals("goldfish")))
            throw new IllegalStateException("Disposable emulator only");
        if (VpnService.prepare(this) != null) throw new IllegalStateException("VPN consent absent");
        final var connectivity = getSystemService(ConnectivityManager.class);
        for (final var network : connectivity.getAllNetworks()) {
            final var capabilities = connectivity.getNetworkCapabilities(network);
            if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
                throw new IllegalStateException("Existing VPN: refuse replacement");
        }
        final var builder = new Builder().setSession("P-053 disposable DNS trial").setMtu(DnsRefusalPacket.MTU)
                .addAddress("192.0.2.1", 32).addAddress("2001:db8::1", 128)
                .addDnsServer(DnsRefusalPacket.DNS4).addDnsServer(DnsRefusalPacket.DNS6)
                .addRoute(DnsRefusalPacket.DNS4, 32).addRoute(DnsRefusalPacket.DNS6, 128)
                .addAllowedApplication(getPackageName()).setBlocking(false);
        // Q+ target defaults to an independently metered VPN. false requests
        // Android's documented inheritance from actual underlying networks;
        // it does not force an unmetered fact or change I2P admission predicates.
        if (android.os.Build.VERSION.SDK_INT >= 29) builder.setMetered(false);
        final var tun = builder.establish();
        if (tun == null) throw new IllegalStateException("VPN establishment refused");
        session = new Session(tun);
        try { session.thread.start(); }
        catch (Throwable failure) { tun.close(); throw failure; }
        return session;
    }
    @Override public void onRevoke() {
        if (session != null) { session.revoked.set(true); session.stop(); }
        super.onRevoke();
    }
    @Override public void onDestroy() {
        if (session != null) session.stop();
        super.onDestroy();
    }

    public static final class Receipt {
        public final String host;
        public final int type, family, ordinal, sourcePort, destinationPort;
        private final byte[] sourceAddress, destinationAddress;
        public final long wallMs, elapsedMs;
        private Receipt(DnsRefusalPacket.Reply reply, int ordinal) {
            host = reply.host; type = reply.type; family = reply.family;
            this.ordinal = ordinal; sourcePort = reply.sourcePort; destinationPort = reply.destinationPort;
            sourceAddress = reply.sourceAddress(); destinationAddress = reply.destinationAddress();
            wallMs = System.currentTimeMillis(); elapsedMs = SystemClock.elapsedRealtime();
        }
        public byte[] sourceAddress() { return sourceAddress.clone(); }
        public byte[] destinationAddress() { return destinationAddress.clone(); }
    }
    public static final class Snapshot {
        public final int packets, refused, ignored;
        public final boolean closed, revoked, deadline;
        public final String failure;
        public final List<Receipt> receipts;
        private Snapshot(Session owner) {
            packets = owner.packets; refused = owner.refused; ignored = owner.ignored;
            closed = owner.closed; revoked = owner.revoked.get(); deadline = owner.deadline;
            failure = owner.failure; receipts = List.copyOf(owner.receipts);
        }
    }
    public static final class Session {
        private final ParcelFileDescriptor tun;
        private final AtomicBoolean stopping = new AtomicBoolean(), revoked = new AtomicBoolean();
        private final CountDownLatch retired = new CountDownLatch(1);
        private final ArrayList<Receipt> receipts = new ArrayList<>();
        private int packets, refused, ignored;
        private boolean closed, deadline;
        private String failure;
        private final Thread thread;
        public final long startedMs = SystemClock.elapsedRealtime();
        public final int originalFd;
        private Session(ParcelFileDescriptor tun) {
            this.tun = tun; originalFd = tun.getFd();
            thread = new Thread(this::read, "p053-dns-tun"); thread.setDaemon(true);
        }
        public void stop() { stopping.set(true); }
        public synchronized Snapshot snapshot() { return new Snapshot(this); }
        public boolean awaitRetired(long milliseconds) throws InterruptedException {
            if (!retired.await(milliseconds, TimeUnit.MILLISECONDS)) return false;
            thread.join(Math.min(milliseconds, 1000));
            return !thread.isAlive() && !tun.getFileDescriptor().valid() && snapshot().closed;
        }
        private void read() {
            final byte[] buffer = new byte[DnsRefusalPacket.MTU + 1];
            final var poll = new StructPollfd(); poll.fd = tun.getFileDescriptor(); poll.events = (short) OsConstants.POLLIN;
            try {
                while (!stopping.get()) {
                    if (SystemClock.elapsedRealtime() - startedMs >= MAX_LIFETIME_MS) {
                        synchronized (this) { deadline = true; }
                        break;
                    }
                    final int ready = Os.poll(new StructPollfd[]{poll}, 100);
                    if (ready == 0) continue;
                    if ((poll.revents & (OsConstants.POLLERR | OsConstants.POLLHUP | OsConstants.POLLNVAL)) != 0)
                        throw new java.io.IOException("Original TUN unavailable");
                    if ((poll.revents & OsConstants.POLLIN) == 0) continue;
                    final int count = Os.read(poll.fd, buffer, 0, buffer.length);
                    if (count <= 0 || count > DnsRefusalPacket.MTU) throw new java.io.IOException("TUN packet bound");
                    synchronized (this) {
                        if (++packets > 512) throw new java.io.IOException("Trial packet bound");
                    }
                    final var reply = DnsRefusalPacket.refuse(buffer, count);
                    if (reply == null) { synchronized (this) { ignored++; } continue; }
                    if (Os.write(poll.fd, reply.packet, 0, reply.packet.length) != reply.packet.length)
                        throw new java.io.IOException("Incomplete local DNS refusal");
                    synchronized (this) {
                        refused++;
                        if (reply.isSynthetic() || "reseed.stormycloud.org".equals(reply.host)) {
                            if (receipts.size() >= 256) throw new java.io.IOException("Observed receipt bound");
                            receipts.add(new Receipt(reply, receipts.size()));
                        }
                    }
                }
            } catch (Exception error) {
                synchronized (this) { failure = error.getClass().getSimpleName() + ": " + error.getMessage(); }
            } finally {
                // Only the original reader closes its FD, after leaving all poll/read/write calls.
                try { tun.close(); synchronized (this) { closed = true; } }
                catch (java.io.IOException error) { synchronized (this) { failure = "Original TUN close failed"; } }
                retired.countDown();
            }
        }
    }
}
