package crypto.crab.app.purl.i2pfeasibility;

import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.SharedMemory;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.i2p.I2pProcessIdentity;
import net.i2p.router.transport.ntcp.OwnedNtcpPeer;
import net.i2p.router.transport.ntcp.WireBudget;
import okhttp3.tls.HandshakeCertificates;
import okhttp3.tls.HeldCertificate;
import org.junit.Test;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.net.ServerSocket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.SSLServerSocket;
import static org.junit.Assert.*;

/** One selected cell, not part of the offline or ordinary suite. Never opens production RUN. */
@androidx.test.filters.SdkSuppress(minSdkVersion = 36, maxSdkVersion = 36)
public final class I2pNtcpWireDeviceTest {
    @Test public void realMaintainedNtcpAndCountedTlsCrossTheCombinedFence() throws Exception {
        Bundle arguments = InstrumentationRegistry.getArguments();
        assertEquals("true", arguments.getString("purlI2pNtcpWire"));
        assertEquals("1024", arguments.getString("purlI2pDiagnosticKiB"));
        assertEquals(36, Build.VERSION.SDK_INT); assertTrue(Process.is64Bit());
        assertEquals("x86_64", Build.SUPPORTED_ABIS[0]); assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.i2pfeasibility", context.getPackageName());
        assertEquals(Application.class, context.getApplicationContext().getClass());
        OwnedNtcpPeer.requireLoopbackOnly();
        final long receiveMaximum = kernelMaximum("tcp_rmem"), sendMaximum = kernelMaximum("tcp_wmem");
        final long started = SystemClock.elapsedRealtime();
        try (ActivityScenario<I2pOfflineProbeActivity> activity = ActivityScenario.launch(I2pOfflineProbeActivity.class);
             Peer first = new Peer(context, activity, I2pNtcpPeerService.First.class);
             Peer second = new Peer(context, activity, I2pNtcpPeerService.Second.class)) {
            first.create(); second.create();
            assertNotEquals(first.pid, second.pid);
            try (I2pNtcpWireRelay towardFirst = new I2pNtcpWireRelay(first.port, false);
                 I2pNtcpWireRelay towardSecond = new I2pNtcpWireRelay(second.port, true);
                 TlsFixture tls = new TlsFixture();
                 I2pNtcpWireRelay tlsRelay = new I2pNtcpWireRelay(tls.port(), true)) {
                first.select(second.descriptor(towardSecond.port())); second.select(first.descriptor(towardFirst.port()));
                first.send(1).get(35, TimeUnit.SECONDS);
                awaitPayload(second);
                first.targetRelays = new I2pNtcpWireRelay[]{towardFirst, towardSecond};
                long[] a = first.observe(), b = second.observe();
                assertEquals(1, a[7]); assertEquals(1, b[6]); // actual outbound and accepted connections
                first.call(I2pNtcpPeerService.DISCONNECT, new Bundle());
                second.call(I2pNtcpPeerService.DISCONNECT, new Bundle());
                assertEquals(0, first.observe()[3]); assertEquals(0, second.observe()[3]);
                second.send(1).get(35, TimeUnit.SECONDS); // opposite actual accept/outbound paths
                awaitPayload(first);
                a = first.observe(); b = second.observe(); assertEquals(1, a[6]); assertEquals(1, b[7]);
                long beforeTls = a[2];
                Bundle request = new Bundle(); request.putInt("port", tlsRelay.port());
                request.putByteArray("certificate", tls.certificate.certificate().getEncoded());
                CompletableFuture<Bundle> fetch = first.request(I2pNtcpPeerService.TLS, request);
                assertTrue(tls.requestSeen.await(10, TimeUnit.SECONDS));
                // Peer traffic proceeds while the same first-peer aggregate owns a counted TLS channel.
                second.send(OwnedNtcpPeer.MAX_BATCH).get(35, TimeUnit.SECONDS);
                tls.release.countDown(); assertTrue(fetch.get(35, TimeUnit.SECONDS).getLong("tlsBytes") >= 1024 * 1024);
                tls.done(); assertEquals(0, first.observe()[4]);
                assertTrue("TLS and peer bytes share the actual aggregate", first.observe()[2] > beforeTls + 1024 * 1024);
                long tlsDrainDeadline = SystemClock.elapsedRealtime() + 5000;
                while (!tlsRelay.allPumpsStopped() && SystemClock.elapsedRealtime() < tlsDrainDeadline) SystemClock.sleep(10);
                assertTrue("completed owned TLS relay", tlsRelay.allPumpsStopped());
                assertTrue(tlsRelay.total() > 1024 * 1024);
                long maximumObservedReceive = 0, maximumObservedSend = 0;
                while (first.died.getCount() != 0 && SystemClock.elapsedRealtime() - started < 240000) {
                    try { a = first.observe(); }
                    catch (Exception terminalObservation) {
                        // The real byte fence can retire the peer after the loop condition.
                        // Accept only confirmed Binder death here; exact cause and original
                        // kernel/PID retirement are still mandatory immediately after the loop.
                        if (!first.died.await(5, TimeUnit.SECONDS)) throw terminalObservation;
                        break;
                    }
                    assertEquals("exactly one fixture peer at crossing", 1, a[3]);
                    maximumObservedReceive = Math.max(maximumObservedReceive, a[8]);
                    maximumObservedSend = Math.max(maximumObservedSend, a[9]);
                    assertTrue(a[8] <= receiveMaximum * 2); assertTrue(a[9] <= sendMaximum * 2);
                    CompletableFuture<Bundle> one = first.send(OwnedNtcpPeer.MAX_BATCH);
                    CompletableFuture<Bundle> two = second.send(OwnedNtcpPeer.MAX_BATCH);
                    try { one.get(35, TimeUnit.SECONDS); two.get(35, TimeUnit.SECONDS); }
                    catch (Exception stopped) { if (first.died.getCount() != 0) throw stopped; }
                }
                assertTrue("real target Binder death", first.died.await(5, TimeUnit.SECONDS));
                first.assertByteLimitRetired();
                long drainDeadline = SystemClock.elapsedRealtime() + 5000;
                while ((!towardFirst.allPumpsStopped() || !towardSecond.allPumpsStopped())
                        && SystemClock.elapsedRealtime() < drainDeadline) SystemClock.sleep(10);
                assertTrue("first peer relay stopped", towardFirst.allPumpsStopped());
                assertTrue("second peer relay stopped", towardSecond.allPumpsStopped());
                long independent = towardFirst.total() + towardSecond.total() + tlsRelay.total();
                // One active NTCP socket, a single pumper syscall, and completed TLS. Linux may
                // double the configured/autotuned socket accounting; include both kernel caps.
                long lowerUnobserved = 2 * sendMaximum;
                long upperUnconsumed = 2 * receiveMaximum + towardFirst.maximumTargetWriteBuffer
                        + towardSecond.maximumTargetWriteBuffer + 2L * I2pNtcpWireRelay.BUFFER;
                long maximumSingleNtcpReturn = 65537; // complete NTCP2 length-prefixed frame ceiling
                assertTrue("independent lower boundary", independent >= WireBudget.LIMIT_BYTES - lowerUnobserved);
                assertTrue("independent bounded diagnostic overshoot", independent <= WireBudget.LIMIT_BYTES
                        + maximumSingleNtcpReturn + upperUnconsumed);
                android.util.Log.i("PurlI2pWire", "diagnosticKiB=1024 ceiling=" + WireBudget.LIMIT_BYTES
                        + " independent=" + independent + " lowerUnobserved=" + lowerUnobserved
                        + " upperUnconsumed=" + upperUnconsumed + " syscall=" + maximumSingleNtcpReturn
                        + " targetReceiveBuffer=" + maximumObservedReceive + " targetSendBuffer=" + maximumObservedSend
                        + " relayPumpIoTerminations=" + (towardFirst.pumpIoTerminations.get() + towardSecond.pumpIoTerminations.get())
                        + " sampledEndpointMatchingOnly=true production64KiBOrAllPeerAdmission=false");
            }
        }
    }

    private static void awaitPayload(Peer peer) throws Exception {
        long deadline = SystemClock.elapsedRealtime() + 5000;
        while (SystemClock.elapsedRealtime() < deadline) {
            if (peer.observe()[10] > 0) return;
            SystemClock.sleep(10);
        }
        fail("Actual remote NTCP parser did not deliver an owned payload");
    }

    private static long kernelMaximum(String name) throws Exception {
        try (var input = new FileInputStream("/proc/sys/net/ipv4/" + name)) {
            byte[] bytes = input.readNBytes(128); assertEquals(-1, input.read());
            String[] fields = new String(bytes, StandardCharsets.US_ASCII).trim().split("\\s+");
            assertEquals(3, fields.length); long value = Long.parseLong(fields[2]); assertTrue(value > 0); return value;
        }
    }
    private static final class Peer implements AutoCloseable {
        final Context context; final Intent intent; final String epoch = UUID.randomUUID().toString().replace("-", "");
        final CountDownLatch connected = new CountDownLatch(1), died = new CountDownLatch(1);
        final Map<Integer, CompletableFuture<Bundle>> pending = new HashMap<>();
        final SharedMemory shared; final ByteBuffer receipt; final Messenger replies;
        final ServiceConnection connection; Messenger remote; int next, pid, port; boolean bound;
        I2pProcessIdentity.Snapshot identity;
        I2pNtcpWireRelay[] targetRelays;
        Peer(Context context, ActivityScenario<I2pOfflineProbeActivity> activity, Class<?> service) throws Exception {
            this.context = context; intent = new Intent(context, service);
            shared = SharedMemory.create("p046-wire-cause", I2pNtcpPeerService.RECEIPT_BYTES);
            receipt = shared.mapReadWrite().order(ByteOrder.BIG_ENDIAN);
            receipt.putInt(0, I2pNtcpPeerService.RECEIPT_MAGIC);
            replies = new Messenger(new Handler(Looper.getMainLooper(), message -> {
                CompletableFuture<Bundle> future;
                synchronized (pending) { future = pending.remove(message.arg1); }
                if (future == null) return true;
                Bundle data = new Bundle(message.getData());
                if (message.sendingUid != Process.myUid() || (pid != 0 && pid != data.getInt("pid"))
                        || message.what != I2pNtcpPeerService.RESULT || !epoch.equals(data.getString("epoch"))
                        || !data.getBoolean("passed")) future.completeExceptionally(new AssertionError(data.toString()));
                else future.complete(data);
                return true;
            }));
            connection = new ServiceConnection() {
                @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                    try {
                        binder.linkToDeath(() -> {
                            died.countDown(); synchronized (pending) {
                                for (var future : pending.values()) future.completeExceptionally(new IllegalStateException("Owned peer died"));
                                pending.clear();
                            }
                        }, 0);
                        remote = new Messenger(binder); connected.countDown();
                    } catch (Exception error) { connected.countDown(); }
                }
                @Override public void onServiceDisconnected(ComponentName name) { }
            };
            try {
                activity.onActivity(a -> a.startService(intent));
                bound = context.bindService(intent, connection, 0);
                assertTrue(bound); assertTrue(connected.await(5, TimeUnit.SECONDS)); assertNotNull(remote);
            } catch (Exception | Error failure) {
                if (bound) { context.unbindService(connection); bound = false; }
                context.stopService(intent); SharedMemory.unmap(receipt); shared.close();
                throw failure;
            }
        }
        void create() throws Exception {
            try (ServerSocket reservation = new ServerSocket(0, 1, I2pNtcpWireRelay.loopback())) { port = reservation.getLocalPort(); }
            Bundle data = new Bundle(); data.putInt("port", port); data.putParcelable("receipt", shared);
            Bundle result = call(I2pNtcpPeerService.CREATE, data); pid = result.getInt("pid");
            assertTrue(pid > 0 && pid != Process.myPid()); identity = I2pProcessIdentity.read(pid, Process.myUid());
        }
        synchronized CompletableFuture<Bundle> request(int operation, Bundle data) throws Exception {
            data.putString("epoch", epoch); int id = ++next; final var future = new CompletableFuture<Bundle>();
            synchronized (pending) { pending.put(id, future); }
            Message message = Message.obtain(null, operation); message.arg1 = id; message.replyTo = replies; message.setData(data); remote.send(message); return future;
        }
        Bundle call(int operation, Bundle data) throws Exception { return request(operation, data).get(35, TimeUnit.SECONDS); }
        byte[] descriptor(int port) throws Exception { Bundle d = new Bundle(); d.putInt("relayPort", port); return call(I2pNtcpPeerService.DESCRIPTOR, d).getByteArray("descriptor"); }
        void select(byte[] descriptor) throws Exception { Bundle d = new Bundle(); d.putByteArray("descriptor", descriptor); call(I2pNtcpPeerService.SELECT, d); }
        CompletableFuture<Bundle> send(int count) throws Exception { Bundle d = new Bundle(); d.putInt("count", count); return request(I2pNtcpPeerService.SEND, d); }
        long[] observe() throws Exception {
            Bundle result = call(I2pNtcpPeerService.OBSERVE, new Bundle());
            if (targetRelays != null) {
                int[] endpoints = result.getIntArray("endpoints"); assertNotNull(endpoints);
                assertEquals(0, endpoints.length % 3);
                for (int i = 0; i < endpoints.length; i += 3) {
                    boolean matched = false;
                    for (var relay : targetRelays) matched |= relay.observedTargetTuple(endpoints[i], endpoints[i + 1]);
                    assertTrue("actual current peer socket is independently observed by a relay", matched);
                }
            }
            return result.getLongArray("observation");
        }
        void assertByteLimitRetired() throws Exception {
            assertEquals(1, receipt.getInt(4)); assertEquals(pid, receipt.getInt(8));
            assertEquals(WireBudget.Cause.BYTE_LIMIT.ordinal(), receipt.getInt(12)); assertTrue(receipt.getLong(16) > 0);
            long deadline = SystemClock.elapsedRealtime() + 5000;
            while (SystemClock.elapsedRealtime() < deadline && !I2pProcessIdentity.retired(identity)) SystemClock.sleep(10);
            assertTrue("authenticated original PID/kernel retirement", I2pProcessIdentity.retired(identity));
        }
        @Override public void close() throws Exception {
            if (remote != null && died.getCount() != 0) {
                try { request(I2pNtcpPeerService.RETIRE, new Bundle()); } catch (Exception alreadyDead) { }
                assertTrue(died.await(5, TimeUnit.SECONDS));
            }
            if (bound) context.unbindService(connection);
            SharedMemory.unmap(receipt); shared.close();
        }
    }
    private static final class TlsFixture implements AutoCloseable {
        final HeldCertificate certificate = new HeldCertificate.Builder().commonName("localhost").addSubjectAlternativeName("localhost").build();
        final SSLServerSocket server; final CountDownLatch requestSeen = new CountDownLatch(1), release = new CountDownLatch(1);
        final AtomicReference<Throwable> failure = new AtomicReference<>(); final Thread worker; volatile java.net.Socket active;
        TlsFixture() throws Exception {
            var identity = new HandshakeCertificates.Builder().heldCertificate(certificate).build();
            server = (SSLServerSocket) identity.sslContext().getServerSocketFactory().createServerSocket(0, 1, I2pNtcpWireRelay.loopback());
            worker = new Thread(() -> {
                try (var socket = server.accept()) {
                    active = socket; socket.setSoTimeout(15000); final var header = new ByteArrayOutputStream();
                    int value;
                    while ((value = socket.getInputStream().read()) >= 0) {
                        if (header.size() >= 4096) throw new IllegalStateException("Request bound"); header.write(value);
                        if (header.toString(StandardCharsets.US_ASCII).endsWith("\r\n\r\n")) break;
                    }
                    assertTrue(header.toString(StandardCharsets.US_ASCII).startsWith("GET /owned HTTP/1.1\r\n"));
                    assertTrue(header.toString(StandardCharsets.US_ASCII).endsWith("\r\n\r\n"));
                    requestSeen.countDown(); assertTrue(release.await(15, TimeUnit.SECONDS));
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 1048576\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    byte[] body = new byte[8192]; for (int n = 0; n < 128; n++) socket.getOutputStream().write(body);
                } catch (Throwable error) { failure.set(error); }
            }, "p046-owned-tls-server"); worker.start();
        }
        int port() { return server.getLocalPort(); }
        void done() throws Exception { worker.join(5000); assertFalse(worker.isAlive()); assertNull(failure.get()); }
        @Override public void close() throws Exception { release.countDown(); server.close(); if (active != null) active.close(); worker.join(5000); assertFalse(worker.isAlive()); }
    }
}
