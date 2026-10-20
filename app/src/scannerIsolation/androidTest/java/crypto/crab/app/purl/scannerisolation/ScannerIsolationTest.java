package crypto.crab.app.purl.scannerisolation;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.SystemClock;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Log;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** A passing investigation measures the platform seam; it is not a scanner feasibility verdict. */
@RunWith(AndroidJUnit4.class)
public final class ScannerIsolationTest {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Test public void descriptorsPathsScratchAndNumericNetworkAreMeasured() throws Exception {
        Bundle arguments = InstrumentationRegistry.getArguments();
        assertEquals("explicit diagnostic admission", "true", arguments.getString("purlScannerIsolation"));
        assertNotNull("expected SDK required", arguments.getString("purlScannerIsolationExpectedSdk"));
        assertEquals("actual guest SDK", Integer.parseInt(arguments.getString("purlScannerIsolationExpectedSdk")), Build.VERSION.SDK_INT);
        assertTrue("API30 minimum", Build.VERSION.SDK_INT >= 30);
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.scannerisolation", context.getPackageName());
        assertEquals(Application.class, context.getApplicationContext().getClass());
        assertTrue("diagnostic English preference commit", SharedPreferencesUtils.setAppLanguage(context, "en"));
        assertEquals("en", SharedPreferencesUtils.getAppLanguage(context));
        assertEquals("owner positive-control permission", PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.INTERNET));
        var serviceInfo = context.getPackageManager().getServiceInfo(new ComponentName(context, ScannerIsolationService.class), 0);
        assertFalse("service exported", serviceInfo.exported);
        assertTrue("merged service is not isolated", (serviceInfo.flags & android.content.pm.ServiceInfo.FLAG_ISOLATED_PROCESS) != 0);
        assertFalse("diagnostic backup enabled", (context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP) != 0);

        String epoch = UUID.randomUUID().toString().replace("-", "");
        byte[] readMarker = (epoch + "-read").getBytes(StandardCharsets.US_ASCII);
        byte[] writeMarker = (epoch + "-write").getBytes(StandardCharsets.US_ASCII);
        byte[] ownerNetwork = (epoch + "O").getBytes(StandardCharsets.US_ASCII);
        byte[] isolatedNetwork = (epoch + "I").getBytes(StandardCharsets.US_ASCII);
        File root = new File(context.getNoBackupFilesDir().getCanonicalFile(), "p047-isolation-" + epoch);
        assertTrue("owned root", root.mkdir());
        File certificates = new File(root, "certs"), scratch = new File(root, "scratch");
        assertTrue(certificates.mkdir()); assertTrue(scratch.mkdir());
        File definition = fixture(root, "main.cvd", readMarker);
        File signature = fixture(root, "main-7.cvd.sign", readMarker);
        File certificate = fixture(certificates, "trust.crt", readMarker);
        File output = fixture(root, "delegated-output", new byte[0]);
        // Owner-positive pathname, sibling, enumeration and scratch controls, without widening modes.
        assertArrayEquals(readMarker, readFile(definition));
        assertArrayEquals(readMarker, readFile(signature));
        assertArrayEquals(readMarker, readFile(certificate));
        assertEquals(1, certificates.list().length);
        File ownerChild = new File(scratch, "owner-child"); assertTrue(ownerChild.mkdir());
        File ownerScratch = fixture(ownerChild, "output", writeMarker);
        assertArrayEquals(writeMarker, readFile(ownerScratch));
        assertTrue("synthetic fixture bytes bound", totalBytes(root) < 16384);
        Log.i(ScannerIsolationProbe.TAG, "ownerFiles=positive fixtureBytes=" + totalBytes(root)
                + " sdk=" + Build.VERSION.SDK_INT + " abi=" + Build.SUPPORTED_ABIS[0]
                + " pageSize=" + Os.sysconf(OsConstants._SC_PAGESIZE) + " uid=" + Process.myUid());

        Bundle request = new Bundle();
        request.putString("epoch", epoch); request.putInt("parentUid", Process.myUid());
        request.putByteArray("readMarker", readMarker); request.putByteArray("writeMarker", writeMarker);
        request.putByteArray("isolatedNetworkMarker", isolatedNetwork);
        request.putString("definitionPath", definition.getAbsolutePath());
        request.putString("signaturePath", signature.getAbsolutePath());
        request.putString("certificatePath", certificate.getAbsolutePath());
        request.putString("certificateDirectory", certificates.getAbsolutePath());
        request.putString("scratchPath", scratch.getAbsolutePath());
        request.putParcelable("definitionFd", ParcelFileDescriptor.open(definition, ParcelFileDescriptor.MODE_READ_ONLY));
        request.putParcelable("signatureFd", ParcelFileDescriptor.open(signature, ParcelFileDescriptor.MODE_READ_ONLY));
        request.putParcelable("certificateFd", ParcelFileDescriptor.open(certificate, ParcelFileDescriptor.MODE_READ_ONLY));
        request.putParcelable("outputFd", ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_WRITE));
        FileDescriptor directoryOriginal = Os.open(root.getAbsolutePath(), OsConstants.O_RDONLY, 0);
        try {
            assertTrue("owned opened descriptor must be directory", OsConstants.S_ISDIR(Os.fstat(directoryOriginal).st_mode));
            request.putParcelable("directoryFd", ParcelFileDescriptor.dup(directoryOriginal));
        }
        finally { Os.close(directoryOriginal); }
        ParcelFileDescriptor[] closure = ParcelFileDescriptor.createPipe();
        request.putParcelable("closureFd", closure[1]);
        ParcelFileDescriptor directoryDelegation = request.getParcelable("directoryFd");
        request.remove("directoryFd");
        AtomicReference<String> directoryAdmission = new AtomicReference<>("no-ack-not-measured");
        AtomicReference<Runnable> baseline = new AtomicReference<>();
        AtomicBoolean baselineSent = new AtomicBoolean();
        List<NetworkFixture> networks = new ArrayList<>();
        Bundle report = null;
        AtomicReference<Bundle> returned = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<Messenger> remote = new AtomicReference<>();
        AtomicReference<IBinder> remoteBinder = new AtomicReference<>();
        AtomicReference<ScannerIsolationActivity> foreground = new AtomicReference<>();
        AtomicBoolean runSent = new AtomicBoolean();
        AtomicBoolean binding = new AtomicBoolean();
        CountDownLatch resultReady = new CountDownLatch(1), retired = new CountDownLatch(1), died = new CountDownLatch(1), resumed = new CountDownLatch(1);
        AtomicInteger childPid = new AtomicInteger(-1);
        AtomicInteger childUid = new AtomicInteger(-1);
        AtomicBoolean closureObserved = new AtomicBoolean(), pidGone = new AtomicBoolean();
        Messenger replies = new Messenger(new Handler(Looper.getMainLooper(), message -> {
            Bundle data = message.getData();
            if (!epoch.equals(data.getString("epoch"))) { failure.compareAndSet(null, new AssertionError("stale epoch")); resultReady.countDown(); return true; }
            if (message.what == ScannerIsolationService.DIRECTORY_RESULT) {
                directoryAdmission.set(data.getString("directoryAdmission", "missing"));
                baseline.get().run();
            } else if (message.what == ScannerIsolationService.ADMITTED) {
                childPid.set(data.getInt("pid", -1)); childUid.set(data.getInt("uid", -1));
            } else if (message.what == ScannerIsolationService.RESULT) {
                if (!returned.compareAndSet(null, new Bundle(data))) failure.compareAndSet(null, new AssertionError("duplicate result"));
                resultReady.countDown();
            } else if (message.what == ScannerIsolationService.RETIRED) {
                if (!data.getBoolean("descriptorsClosed")) failure.compareAndSet(null, new AssertionError("retired without descriptor closure"));
                retired.countDown();
            }
            return true;
        }));
        baseline.set(() -> {
            if (!baselineSent.compareAndSet(false, true)) return;
            try {
                request.putString("directoryAdmission", directoryAdmission.get());
                Log.i(ScannerIsolationProbe.TAG, "directoryAdmission=" + directoryAdmission.get());
                Message command = Message.obtain(null, ScannerIsolationService.RUN);
                command.replyTo = replies; command.setData(request);
                remote.get().send(command);
            } catch (Exception problem) { failure.compareAndSet(null, problem); resultReady.countDown(); }
            finally { ScannerIsolationProbe.closeDelegated(request); }
        });
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                if (!runSent.compareAndSet(false, true)) { failure.compareAndSet(null, new AssertionError("replacement/rebind")); resultReady.countDown(); return; }
                remoteBinder.set(binder); remote.set(new Messenger(binder));
                try {
                    binder.linkToDeath(died::countDown, 0);
                    // Directory receipt is independent: rejection must not hide baseline file/network controls.
                    Message directoryCommand = Message.obtain(null, ScannerIsolationService.DIRECTORY);
                    directoryCommand.replyTo = replies;
                    directoryCommand.getData().putString("epoch", epoch);
                    directoryCommand.getData().putParcelable("directoryFd", directoryDelegation);
                    remote.get().send(directoryCommand);
                } catch (Exception problem) {
                    directoryAdmission.set("send-failed-" + problem.getClass().getSimpleName());
                    baseline.get().run();
                } finally {
                    try { directoryDelegation.close(); } catch (IOException ignored) { }
                }
                // No ack is an unavailable admission cell, not errno/denial proof. Baseline never replays.
                MAIN.postDelayed(() -> baseline.get().run(), 200);
            }
            @Override public void onServiceDisconnected(ComponentName name) { }
            @Override public void onBindingDied(ComponentName name) { }
        };
        Application app = (Application) context.getApplicationContext();
        Application.ActivityLifecycleCallbacks callbacks = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity activity) { if (activity instanceof ScannerIsolationActivity) { foreground.set((ScannerIsolationActivity) activity); resumed.countDown(); } }
            @Override public void onActivityCreated(Activity activity, Bundle state) { }
            @Override public void onActivityStarted(Activity activity) { }
            @Override public void onActivityPaused(Activity activity) { }
            @Override public void onActivityStopped(Activity activity) { }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) { }
            @Override public void onActivityDestroyed(Activity activity) { }
        };
        long deadline = 0;
        try {
            for (String cell : new String[]{"tcp4", "udp4", "tcp6", "udp6"}) {
                NetworkFixture fixture;
                try { fixture = new NetworkFixture(cell, ownerNetwork, isolatedNetwork); }
                catch (Exception unavailable) {
                    request.putInt(cell + "Port", 0);
                    Log.i(ScannerIsolationProbe.TAG, cell + "Fixture=unavailable class=" + unavailable.getClass().getSimpleName());
                    continue;
                }
                networks.add(fixture); request.putInt(cell + "Port", fixture.port()); fixture.ownerSend();
                assertTrue("owner positive receipt " + cell, fixture.ownerReceived.await(1000, TimeUnit.MILLISECONDS));
                Log.i(ScannerIsolationProbe.TAG, cell + "OwnerReceipts=" + fixture.ownerCount.get());
            }
            app.registerActivityLifecycleCallbacks(callbacks);
            onMain(() -> context.startActivity(new Intent(context, ScannerIsolationActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)), 2000);
            assertTrue("foreground admission deadline", resumed.await(2000, TimeUnit.MILLISECONDS));
            deadline = SystemClock.elapsedRealtime() + 10000;
            onMain(() -> {
                foreground.get().startService(new Intent(context, ScannerIsolationService.class));
                binding.set(context.bindService(new Intent(context, ScannerIsolationService.class), connection, 0));
            }, remaining(deadline));
            assertTrue("explicit bind refused", binding.get());
            assertTrue("owner 10s deadline: incomplete result", resultReady.await(Math.min(6500, remaining(deadline)), TimeUnit.MILLISECONDS));
            if (failure.get() != null) throw new AssertionError("IPC admission/transaction failed", failure.get());
            report = returned.get(); assertNotNull("missing result", report);
            logReport(report);
            assertTrue("worker failed class=" + report.getString("failureClass"), report.getBoolean("complete"));
            assertTrue("isolated UID", childUid.get() >= 99000 && childUid.get() != Process.myUid());
            assertTrue("different process", childPid.get() > 0 && childPid.get() != Process.myPid());
            assertEquals(childPid.get(), report.getInt("pid")); assertEquals(childUid.get(), report.getInt("uid"));
            assertEquals(Process.myUid(), report.getInt("parentUid")); assertEquals(Build.VERSION.SDK_INT, report.getInt("sdk"));
            assertEquals(Build.SUPPORTED_ABIS[0], report.getString("abi"));
            assertEquals(Os.sysconf(OsConstants._SC_PAGESIZE), report.getLong("pageSize"));
            assertEquals("isolated permission", PackageManager.PERMISSION_DENIED, report.getInt("internetPermission"));
            Parcel measured = Parcel.obtain();
            try { measured.writeBundle(report); assertTrue("8KiB result", measured.dataSize() <= 8192); }
            finally { measured.recycle(); }
            for (String key : new String[]{"definitionRead", "signatureRead", "certificateRead", "definitionDupSeek", "outputRwWrite"}) assertEquals(key, "ok:0:exact", report.getString(key));
            assertEquals("RO flags must deny write", "errno:" + OsConstants.EBADF + ":ErrnoException", report.getString("definitionRoWrite"));
            assertArrayEquals("owner sees delegated RW output", writeMarker, readFile(output));
            assertTrue("worker closed all delegated handles", report.getBoolean("descriptorsClosed"));
            closureObserved.set(pipeEof(closure[0], 500)); assertTrue("independent descriptor EOF witness", closureObserved.get());
            assertTrue("PID must be observable before retirement", pidAlive(childPid.get()));
            // No AUTO_CREATE lease exists. Remove even the observing binding before explicit self-retirement.
            onMain(() -> { context.unbindService(connection); binding.set(false); }, remaining(deadline));
            Message retire = Message.obtain(null, ScannerIsolationService.RETIRE); retire.getData().putString("epoch", epoch); remote.get().send(retire);
            assertTrue("explicit retirement ack", retired.await(remaining(deadline), TimeUnit.MILLISECONDS));
            assertTrue("Binder death", died.await(remaining(deadline), TimeUnit.MILLISECONDS));
            while (pidAlive(childPid.get()) && SystemClock.elapsedRealtime() < deadline) Thread.sleep(20);
            pidGone.set(!pidAlive(childPid.get())); assertTrue("PID remained after Binder death", pidGone.get());
            assertFalse("dead binder", remoteBinder.get().isBinderAlive());
            Thread.sleep(Math.min(200, remaining(deadline))); // Allow owned listeners to record any submitted marker.
            assertEquals("unavailable fixture cells never count as denial", 4, networks.size());
            for (NetworkFixture fixture : networks) {
                Log.i(ScannerIsolationProbe.TAG, fixture.cell + "OwnerReceipts=" + fixture.ownerCount.get()
                        + " isolatedReceipts=" + fixture.isolatedCount.get() + " unknownReceipts=" + fixture.unknownCount.get());
                assertEquals(fixture.cell + " owner-positive", 1, fixture.ownerCount.get());
                assertEquals(fixture.cell + " isolated marker reached listener", 0, fixture.isolatedCount.get());
                assertEquals(fixture.cell + " unexpected fixture traffic", 0, fixture.unknownCount.get());
                String socket = report.getString(fixture.cell + "Socket");
                assertTrue(fixture.cell + " actual socket denial=" + socket,
                        socket != null && (socket.startsWith("errno:" + OsConstants.EACCES + ":") || socket.startsWith("errno:" + OsConstants.EPERM + ":")));
            }
            // Path results are measurements, not success requirements: unexpected access remains visible.
            for (String key : new String[]{"definitionAbsoluteOpen", "definitionProcFdOpen", "signatureAbsoluteOpen", "certificateAbsoluteOpen", "certificateList", "directoryAliasList", "directoryAliasDefinitionOpen", "directoryAliasSignatureOpen", "directoryAliasCertificateOpen", "cacheReturned", "cacheRootMkdir", "cacheMkdir", "cacheCreate", "cacheReopenOpen", "scratchMkdir", "scratchCreate", "scratchReopenOpen", "directoryAliasScratchMkdir", "directoryAliasScratchCreate", "directoryAliasScratchReopenOpen"}) assertNotNull("missing independent operation " + key, report.getString(key));
            assertTrue("owner 10s complete-operation deadline", SystemClock.elapsedRealtime() <= deadline);
            Log.i(ScannerIsolationProbe.TAG, "complete-platform-seam=true descriptorEOF=true binderDeath=true pidGone=true noReplacement=true");
        } finally {
            baselineSent.set(true); // Cancel a still-pending optional-admission timer; never run after cleanup.
            if (report == null && returned.get() != null) logReport(returned.get());
            Log.i(ScannerIsolationProbe.TAG, "cleanup childPid=" + childPid.get() + " descriptorEOF=" + closureObserved.get()
                    + " binderDead=" + (remoteBinder.get() != null && !remoteBinder.get().isBinderAlive()) + " pidGone=" + pidGone.get());
            onMain(() -> { if (binding.getAndSet(false)) context.unbindService(connection); }, 1000);
            if (remote.get() != null && remoteBinder.get().isBinderAlive()) {
                try { Message retire = Message.obtain(null, ScannerIsolationService.RETIRE); retire.getData().putString("epoch", epoch); remote.get().send(retire); }
                catch (Exception ignored) { }
            }
            ScannerIsolationProbe.closeDelegated(request);
            directoryDelegation.close();
            // Cleanup after failure is still bounded and never starts/rebinds a replacement.
            if (runSent.get() && !pidGone.get()) {
                died.await(2000, TimeUnit.MILLISECONDS);
                if (childPid.get() > 0) pidGone.set(!pidAlive(childPid.get()));
                if (!closureObserved.get()) closureObserved.set(pipeEof(closure[0], 100));
            }
            onMain(() -> { context.stopService(new Intent(context, ScannerIsolationService.class)); if (foreground.get() != null) foreground.get().finish(); }, 1000);
            app.unregisterActivityLifecycleCallbacks(callbacks);
            closure[0].close();
            for (NetworkFixture fixture : networks) fixture.close();
            if (!runSent.get() || (pidGone.get() && closureObserved.get())) {
                discardOwned(root);
                File cacheRoot = new File(context.getCacheDir().getCanonicalFile(), "p047-" + epoch);
                if (cacheRoot.exists()) discardOwned(cacheRoot);
            }
            else Log.i(ScannerIsolationProbe.TAG, "fixturesPreserved=true retirementIncomplete=true");
        }
    }

    private static long remaining(long deadline) { return Math.max(1, deadline - SystemClock.elapsedRealtime()); }
    private static void onMain(Runnable action, long timeout) throws Exception {
        CountDownLatch complete = new CountDownLatch(1); AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicBoolean canceled = new AtomicBoolean();
        Runnable pending = () -> { if (canceled.get()) return; try { action.run(); } catch (Throwable problem) { failure.set(problem); } finally { complete.countDown(); } };
        MAIN.post(pending);
        if (!complete.await(timeout, TimeUnit.MILLISECONDS)) { canceled.set(true); MAIN.removeCallbacks(pending); throw new AssertionError("bounded main action timed out"); }
        if (failure.get() != null) throw new AssertionError("main action failed", failure.get());
    }
    private static File fixture(File directory, String name, byte[] bytes) throws Exception {
        File file = new File(directory, name);
        FileDescriptor fd = Os.open(file.getAbsolutePath(), OsConstants.O_CREAT | OsConstants.O_EXCL | OsConstants.O_RDWR, 0600);
        try { assertEquals(bytes.length, Os.write(fd, bytes, 0, bytes.length)); } finally { Os.close(fd); }
        return file;
    }
    private static byte[] readFile(File file) throws Exception {
        FileDescriptor fd = Os.open(file.getAbsolutePath(), OsConstants.O_RDONLY, 0);
        try { byte[] bytes = new byte[(int) Os.fstat(fd).st_size]; assertEquals(bytes.length, Os.pread(fd, bytes, 0, bytes.length, 0)); return bytes; }
        finally { Os.close(fd); }
    }
    private static long totalBytes(File file) {
        if (!file.isDirectory()) return file.length();
        long total = 0; File[] children = file.listFiles(); assertNotNull(children);
        for (File child : children) total += totalBytes(child); return total;
    }
    private static boolean pipeEof(ParcelFileDescriptor pipe, int timeout) throws Exception {
        StructPollfd poll = new StructPollfd(); poll.fd = pipe.getFileDescriptor(); poll.events = (short) OsConstants.POLLIN;
        if (Os.poll(new StructPollfd[]{poll}, timeout) != 1) return false;
        return Os.read(pipe.getFileDescriptor(), new byte[1], 0, 1) == 0;
    }
    private static boolean pidAlive(int pid) throws Exception {
        try { Os.kill(pid, 0); return true; }
        catch (ErrnoException failure) { if (failure.errno == OsConstants.ESRCH) return false; if (failure.errno == OsConstants.EPERM) return true; throw failure; }
    }
    private static void logReport(Bundle report) {
        List<String> keys = new ArrayList<>(report.keySet()); Collections.sort(keys);
        for (String key : keys) { if (!key.equals("epoch")) Log.i(ScannerIsolationProbe.TAG, "worker " + key + "=" + report.get(key)); }
    }
    private static void discardOwned(File file) throws Exception {
        assertEquals("owned literal descendant", file.getAbsolutePath(), file.getCanonicalPath());
        if (file.isDirectory()) { File[] children = file.listFiles(); assertNotNull(children); for (File child : children) discardOwned(child); }
        assertTrue("owned cleanup", file.delete());
    }

    private static final class NetworkFixture implements AutoCloseable {
        final String cell; final byte[] owner, isolated; final InetAddress address;
        final ServerSocket tcp; final DatagramSocket udp; final Thread listener;
        final AtomicBoolean stopping = new AtomicBoolean();
        final AtomicInteger ownerCount = new AtomicInteger(), isolatedCount = new AtomicInteger(), unknownCount = new AtomicInteger();
        final CountDownLatch ownerReceived = new CountDownLatch(1);
        NetworkFixture(String cell, byte[] owner, byte[] isolated) throws Exception {
            this.cell = cell; this.owner = owner; this.isolated = isolated;
            byte[] numeric = cell.endsWith("6") ? new byte[16] : new byte[]{127, 0, 0, 1}; if (cell.endsWith("6")) numeric[15] = 1;
            address = InetAddress.getByAddress(numeric);
            if (cell.startsWith("tcp")) { tcp = new ServerSocket(0, 4, address); tcp.setSoTimeout(100); udp = null; }
            else { tcp = null; udp = new DatagramSocket(0, address); udp.setSoTimeout(100); }
            listener = new Thread(this::listen, "p047-" + cell); listener.start();
        }
        int port() { return tcp != null ? tcp.getLocalPort() : udp.getLocalPort(); }
        void ownerSend() throws Exception {
            if (tcp != null) try (Socket client = new Socket()) { client.connect(new java.net.InetSocketAddress(address, port()), 1000); client.setSoTimeout(1000); client.getOutputStream().write(owner); }
            else try (DatagramSocket client = new DatagramSocket()) { client.send(new DatagramPacket(owner, owner.length, address, port())); }
        }
        private void listen() {
            while (!stopping.get()) {
                try {
                    byte[] bytes = new byte[128]; int count;
                    if (tcp != null) try (Socket accepted = tcp.accept()) {
                        accepted.setSoTimeout(250); count = 0;
                        while (count < bytes.length) { int n = accepted.getInputStream().read(bytes, count, bytes.length - count); if (n < 0) break; count += n; }
                    } else { DatagramPacket packet = new DatagramPacket(bytes, bytes.length); udp.receive(packet); count = packet.getLength(); }
                    byte[] got = Arrays.copyOf(bytes, count);
                    if (Arrays.equals(owner, got)) { ownerCount.incrementAndGet(); ownerReceived.countDown(); }
                    else if (Arrays.equals(isolated, got)) isolatedCount.incrementAndGet();
                    else unknownCount.incrementAndGet();
                } catch (SocketTimeoutException ignored) { }
                catch (IOException failure) { if (!stopping.get()) unknownCount.incrementAndGet(); }
            }
        }
        @Override public void close() throws Exception {
            stopping.set(true); if (tcp != null) tcp.close(); if (udp != null) udp.close(); listener.join(500);
            assertFalse("fixture listener retirement " + cell, listener.isAlive());
        }
    }
}
