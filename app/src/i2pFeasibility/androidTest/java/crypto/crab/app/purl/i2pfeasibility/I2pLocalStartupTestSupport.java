package crypto.crab.app.purl.i2pfeasibility;

import android.Manifest;
import android.app.ActivityManager;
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
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** IPC/ownership harness only for the explicit local connected-startup method. */
final class I2pLocalStartupTestSupport {
    private I2pLocalStartupTestSupport() { }
    static void run() throws Exception {
        final var arguments = InstrumentationRegistry.getArguments();
        assertEquals("explicit diagnostic probe required", "true", arguments.getString("purlI2pFeasibility"));
        assertEquals("explicit local startup required", "true", arguments.getString("purlI2pLocalStartup"));
        String expectedArgument = arguments.getString("purlI2pExpectedSdk");
        assertNotNull("purlI2pExpectedSdk required", expectedArgument);
        int expectedSdk = Integer.parseInt(expectedArgument);
        assertTrue("expected SDK must be >=26", expectedSdk >= 26);
        assertEquals("actual guest SDK", expectedSdk, Build.VERSION.SDK_INT);
        assertTrue("guest ABI facts missing", Build.SUPPORTED_ABIS.length > 0);
        assertEquals("this gate requires actual x86_64", "x86_64", Build.SUPPORTED_ABIS[0]);
        assertTrue("this gate requires actual 64-bit process", Process.is64Bit());
        assertEquals("this gate requires actual 4KiB pages", 4096L, Os.sysconf(OsConstants._SC_PAGESIZE));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("crypto.crab.app.purl.i2pfeasibility", context.getPackageName());
        assertEquals(Application.class, context.getApplicationContext().getClass());
        assertEquals(PackageManager.PERMISSION_DENIED, context.checkSelfPermission(Manifest.permission.INTERNET));
        var info = context.getPackageManager().getPackageInfo(context.getPackageName(), PackageManager.GET_PERMISSIONS);
        assertFalse("merged target requests INTERNET", info.requestedPermissions != null
                && Arrays.asList(info.requestedPermissions).contains(Manifest.permission.INTERNET));
        Log.i("PurlI2pProbe", "cell sdk=" + Build.VERSION.SDK_INT + " abi=" + Build.SUPPORTED_ABIS[0]
                + " parentPid=" + Process.myPid() + " application=" + context.getApplicationContext().getClass().getName());
        String epoch = UUID.randomUUID().toString().replace("-", "");
        final var result = new AtomicReference<Bundle>();
        final var problem = new AtomicReference<Throwable>();
        final var remote = new AtomicReference<Messenger>();
        final var runSent = new AtomicBoolean();
        final var resultArrived = new CountDownLatch(1);
        final var remoteDied = new CountDownLatch(1);
        final var stateArrived = new CountDownLatch(1);
        final var state = new AtomicReference<Bundle>();
        final var admissionArrived = new CountDownLatch(1);
        final var admission = new AtomicReference<Bundle>();
        final var replies = new Messenger(new Handler(Looper.getMainLooper(), message -> {
            if (message.what == I2pOfflineProbeService.STATUS) {
                if (message.arg1 == 1) {
                    admission.set(new Bundle(message.getData()));
                    admissionArrived.countDown();
                } else {
                    state.set(new Bundle(message.getData()));
                    stateArrived.countDown();
                }
            }
            if (message.what == I2pOfflineProbeService.RESULT) {
                if (!epoch.equals(message.getData().getString("epoch"))) {
                    problem.compareAndSet(null, new AssertionError("stale result epoch"));
                } else if (!result.compareAndSet(null, new Bundle(message.getData()))) {
                    problem.compareAndSet(null, new AssertionError("duplicate result"));
                }
                resultArrived.countDown();
            }
            return true;
        }));
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                // No auto-create binding; even an unexpected callback cannot send a second RUN.
                if (!runSent.compareAndSet(false, true)) return;
                Messenger service = new Messenger(binder);
                remote.set(service);
                try {
                    binder.linkToDeath(() -> {
                        remoteDied.countDown();
                        if (result.get() == null) {
                            problem.compareAndSet(null, new AssertionError("Generation retired before result; inspect first phase log"));
                            resultArrived.countDown();
                            admissionArrived.countDown();
                        }
                    }, 0);
                    Message command = Message.obtain(null, I2pOfflineProbeService.RUN_LOCAL_STARTUP);
                    command.replyTo = replies;
                    command.getData().putString("epoch", epoch);
                    service.send(command);
                    Message query = Message.obtain(null, I2pOfflineProbeService.STATE);
                    query.arg1 = 1;
                    query.replyTo = replies;
                    service.send(query);
                } catch (RemoteException failure) {
                    problem.compareAndSet(null, failure);
                    resultArrived.countDown();
                }
            }
            @Override public void onServiceDisconnected(ComponentName name) { }
            @Override public void onBindingDied(ComponentName name) { }
        };
        boolean bound = false;
        int childPid = -1;
        ActivityScenario<I2pOfflineProbeActivity> foreground = ActivityScenario.launch(I2pOfflineProbeActivity.class);
        try {
            foreground.onActivity(activity -> activity.startService(new Intent(activity, I2pOfflineProbeService.class)));
            bound = context.bindService(new Intent(context, I2pOfflineProbeService.class), connection, 0);
            assertTrue("diagnostic service bind refused", bound);
            assertTrue("owned PID handoff missing", admissionArrived.await(5, TimeUnit.SECONDS));
            assertNotNull("no owned PID handoff", admission.get());
            childPid = admission.get().getInt("pid", -1);
            assertTrue("private-process PID missing", childPid > 0 && childPid != Process.myPid());
            assertTrue("wrong admitted command", admission.get().getBoolean("localStartup"));
            assertTrue("result deadline: inspect watchdog/first unsupported phase", resultArrived.await(130, TimeUnit.SECONDS));
            if (problem.get() != null) throw new AssertionError("diagnostic IPC failed", problem.get());
            Bundle report = result.get();
            assertNotNull("no result", report);
            assertEquals("result came from another generation PID", childPid, report.getInt("pid", -1));
            assertTrue("local startup stage=" + report.getString("phase") + " failure="
                    + report.getString("failureClass") + " cause=" + report.getString("causeClass"),
                    report.getBoolean("passed"));
            assertTrue("real subsystems missing", report.getBoolean("realSubsystems"));
            assertTrue("actual connected sessions missing", report.getBoolean("connectedSessions"));
            assertTrue("exact duplex exchange missing", report.getBoolean("duplexExchange"));
            assertTrue("bounded teardown did not return", report.getBoolean("shutdownReturned"));
            assertEquals("complete-local-startup-cell", report.getString("phase"));
            assertEquals("exact fixture client count", 2, report.getInt("clients"));
            assertEquals("I2P destination port", 18080, report.getInt("destinationPort"));
            assertTrue("request byte count missing", report.getInt("requestBytes") > 0);
            assertTrue("response byte count missing", report.getInt("responseBytes") > 0);
            assertEquals("new socket descriptors", 0, report.getInt("additionalSocketDescriptors", -1));
            Message duplicate = Message.obtain(null, I2pOfflineProbeService.RUN_LOCAL_STARTUP);
            duplicate.replyTo = replies;
            duplicate.getData().putString("epoch", epoch);
            remote.get().send(duplicate);
            Message query = Message.obtain(null, I2pOfflineProbeService.STATE);
            query.replyTo = replies;
            remote.get().send(query); // Handler ordering proves duplicate RUN has been processed.
            assertTrue("post-duplicate state missing", stateArrived.await(5, TimeUnit.SECONDS));
            assertEquals("duplicate RUN constructed another router", 1, state.get().getInt("routerConstructions"));
            if (problem.get() != null) throw new AssertionError("duplicate/stale result", problem.get());
        } finally {
            Messenger service = remote.get();
            if (service != null) {
                try { service.send(Message.obtain(null, I2pOfflineProbeService.RETIRE)); }
                catch (RemoteException alreadyDead) { /* watchdog/owner loss may already have retired it */ }
            }
            if (bound) context.unbindService(connection); // flags0: no auto-create/replacement
            context.stopService(new Intent(context, I2pOfflineProbeService.class));
            foreground.close();
            if (runSent.get()) {
                assertTrue("private worker death was not observed", remoteDied.await(10, TimeUnit.SECONDS));
            }
            if (childPid > 0) {
                final int retiredPid = childPid;
                long deadline = SystemClock.elapsedRealtime() + 10000;
                while (pidVisible(context, retiredPid) && SystemClock.elapsedRealtime() < deadline) Thread.sleep(50);
                assertFalse("private process remains after binder death", pidVisible(context, retiredPid));
                // Only generated current epoch paths, after observed worker death; never original user state.
                // Android may alias /data/user/0 to /data/data. Normalize only the
                // trusted Context root; generated descendants must still be literal.
                discardOwned(new File(context.getNoBackupFilesDir().getCanonicalFile(), "p046-local-startup/" + epoch));
            }
        }
    }

    private static boolean pidVisible(Context context, int pid) {
        var manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        var processes = manager.getRunningAppProcesses();
        if (processes == null) return false;
        for (var process : processes) if (process.pid == pid) return true;
        return false;
    }

    private static void discardOwned(File file) throws IOException {
        if (!file.exists()) return;
        assertEquals("unexpected symlink in generated epoch", file.getAbsolutePath(), file.getCanonicalPath());
        if (file.isDirectory()) {
            var children = file.listFiles();
            if (children == null) throw new IOException("Cannot inspect diagnostic directory");
            for (File child : children) discardOwned(child);
        }
        if (!file.delete()) throw new IOException("Cannot remove retired diagnostic file");
    }
}
