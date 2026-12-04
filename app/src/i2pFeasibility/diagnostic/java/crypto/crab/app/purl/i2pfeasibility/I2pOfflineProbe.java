package crypto.crab.app.purl.i2pfeasibility;

import android.Manifest;
import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import crypto.crab.app.purl.BuildConfig;

import net.i2p.CoreVersion;
import net.i2p.I2PAppContext;
import net.i2p.client.I2PClient;
import net.i2p.client.streaming.I2PSocketManager;
import net.i2p.client.streaming.I2PSocketManagerFactory;
import net.i2p.client.streaming.IncomingConnectionFilter;
import net.i2p.crypto.SigType;
import net.i2p.data.SigningPrivateKey;
import net.i2p.data.SigningPublicKey;
import net.i2p.data.i2cp.GetDateMessage;
import net.i2p.data.i2cp.SetDateMessage;
import net.i2p.internal.I2CPMessageQueue;
import net.i2p.router.Router;
import net.i2p.router.RouterClock;
import net.i2p.router.RouterContext;
import net.i2p.router.RouterVersion;
import net.i2p.router.time.RouterTimestamper;
import net.i2p.util.NativeBigInteger;
import net.i2p.util.SystemVersion;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicInteger;

/** Pinned class/context compatibility, never network readiness or graceful product Stop. */
final class I2pOfflineProbe {
    static final String TAG = "PurlI2pProbe";
    private static final AtomicInteger CONSTRUCTIONS = new AtomicInteger();
    private I2pOfflineProbe() { }
    static int constructionCount() { return CONSTRUCTIONS.get(); }

    static Bundle run(Context context, String epoch) {
        final var result = new Bundle();
        result.putInt("pid", Process.myPid());
        result.putString("epoch", epoch);
        var phase = "permission";
        final long started = SystemClock.elapsedRealtime();
        I2PSocketManager manager = null;
        I2CPMessageQueue queue = null;
        RouterContext routerContext = null;
        try {
            require(context.checkSelfPermission(Manifest.permission.INTERNET)
                    == PackageManager.PERMISSION_DENIED, "socket permission present");
            require(context.getApplicationContext().getClass() == Application.class,
                    "production application active");
            require(epoch.matches("[a-f0-9]{32}"), "invalid diagnostic epoch");
            phase = "assets";
            File root = new File(context.getNoBackupFilesDir(), "p046-offline/" + epoch);
            require(root.mkdirs(), "fresh owned directory unavailable");
            for (String name : new String[]{"hosts.txt", "clients.config", "router.config"}) {
                try (var input = context.getAssets().open("i2p-offline/" + name);
                     var output = new FileOutputStream(new File(root, name))) {
                    byte[] buffer = new byte[1024];
                    int size = 0, count;
                    while ((count = input.read(buffer)) != -1) {
                        size += count;
                        require(size <= 4096, "diagnostic asset too large");
                        output.write(buffer, 0, count);
                    }
                }
            }
            Properties properties = new Properties();
            try (var input = context.getAssets().open("i2p-offline/router.config")) {
                properties.load(input);
            }
            properties.setProperty("i2p.dir.base", root.getAbsolutePath());
            properties.setProperty("i2p.dir.config", root.getAbsolutePath());
            properties.setProperty("router.configLocation", new File(root, "router.config").getAbsolutePath());
            for (String property : new String[]{"I2P_DISABLE_DNS_CACHE_OVERRIDE",
                    "I2P_DISABLE_HTTP_KEEPALIVE_OVERRIDE", "I2P_DISABLE_TIMEZONE_OVERRIDE",
                    "I2P_DISABLE_OUTPUT_OVERRIDE"}) System.setProperty(property, "true");
            System.setProperty("i2p.dir.migrate", "false");
            System.setProperty("jbigi.enable", "false");
            phase = "pinned-classes";
            require(SystemVersion.isAndroid(), "upstream Android detection failed");
            require(BuildConfig.I2P_RUNTIME_VERSION.equals(CoreVersion.getVersion()), "wrong core version");
            require(BuildConfig.I2P_RUNTIME_VERSION.equals(RouterVersion.VERSION), "wrong router version");
            require(!NativeBigInteger.isNative(), "native jbigi unexpectedly active");
            result.putString("version", RouterVersion.FULL_VERSION);
            phase = "router-constructor";
            require(CONSTRUCTIONS.incrementAndGet() == 1, "second router construction refused");
            Router router = new Router(properties);
            router.setKillVMOnEnd(false);
            // Do not call runRouter(): no transport, bootstrap, StartupJob or apps.
            routerContext = router.getContext();
            require(routerContext.isRouterContext(), "not a router context");
            require(I2PAppContext.getGlobalContext() == routerContext, "wrong global context");
            require(!router.isRunning(), "router unexpectedly running");
            phase = "dummy-context-init";
            routerContext.initAll();
            require(routerContext.commSystem().getClass().getName()
                    .equals("net.i2p.router.dummy.VMCommSystem"), "real transport selected");
            require(routerContext.netDbSegmentor().getClass().getName()
                    .equals("net.i2p.router.dummy.DummyNetworkDatabaseSegmentor"), "real netdb selected");
            require(routerContext.peerManager().getClass().getName()
                    .equals("net.i2p.router.dummy.DummyPeerManagerFacade"), "real peer manager selected");
            require(routerContext.tunnelManager().getClass().getName()
                    .equals("net.i2p.router.dummy.DummyTunnelManagerFacade"), "real tunnel manager selected");
            require(((RouterTimestamper) ((RouterClock) routerContext.clock()).getTimestamper()).getIsDisabled(), "SNTP enabled");
            phase = "ed25519-roundtrip";
            require(SigType.EdDSA_SHA512_Ed25519.isAvailable(), "Ed25519 unavailable");
            var keys = routerContext.keyGenerator().generateSigningKeys(SigType.EdDSA_SHA512_Ed25519);
            var data = "purl-p046-offline-fixture".getBytes(StandardCharsets.UTF_8);
            var signature = routerContext.dsa().sign(data, (SigningPrivateKey) keys[1]);
            require(signature != null && routerContext.dsa().verifySignature(signature, data,
                    (SigningPublicKey) keys[0]), "signature positive failed");
            data[0] ^= 1;
            require(!routerContext.dsa().verifySignature(signature, data,
                    (SigningPublicKey) keys[0]), "signature negative failed");
            phase = "real-internal-client";
            require(routerContext.clientManager().getClass().getName()
                    .equals("net.i2p.router.client.ClientManagerFacadeImpl"), "dummy client selected");
            routerContext.clientManager().startup();
            require(routerContext.clientManager().isAlive(), "client manager not alive");
            queue = routerContext.internalClientManager().connect();
            require(queue.offer(new GetDateMessage(CoreVersion.PUBLISHED_VERSION)), "internal queue rejected");
            long replyDeadline = SystemClock.elapsedRealtime() + 5000;
            Object response = null;
            while (response == null && SystemClock.elapsedRealtime() < replyDeadline) {
                response = queue.poll();
                if (response == null) Thread.sleep(10);
            }
            require(response instanceof SetDateMessage, "in-JVM GetDate/SetDate failed");
            result.putBoolean("internalExchange", true);
            phase = "disconnected-streaming-manager";
            properties.setProperty(I2PClient.PROP_SIGTYPE, "EdDSA_SHA512_Ed25519");
            manager = I2PSocketManagerFactory.createDisconnectedManager(null, null, 0,
                    properties, IncomingConnectionFilter.DENY);
            require(manager.getSession().isClosed(), "session unexpectedly connected");
            require(!manager.isDestroyed(), "manager already destroyed");
            manager.destroySocketManager();
            require(manager.isDestroyed(), "manager destruction flag missing");
            manager = null;
            queue.close();
            queue = null;
            routerContext.clientManager().shutdown();
            require(!routerContext.clientManager().isAlive(), "client manager did not stop");
            require(!router.isRunning(), "router unexpectedly started");
            require(RouterContext.listContexts().size() == 1, "extra router context");
            result.putBoolean("passed", true);
            phase = "complete-offline-cell";
        } catch (Throwable failure) {
            result.putBoolean("passed", false);
            result.putString("failureClass", failure.getClass().getName());
            Throwable cause = failure;
            for (int i = 0; i < 4 && cause.getCause() != null; i++) cause = cause.getCause();
            result.putString("causeClass", cause.getClass().getName());
            // Never log exception messages, key bytes, destinations or configuration values.
        } finally {
            // The service watchdog bounds teardown; forced process death retires remaining timers.
            try { if (manager != null) manager.destroySocketManager(); } catch (Throwable ignored) { }
            try { if (queue != null) queue.close(); } catch (Throwable ignored) { }
            try { if (routerContext != null) routerContext.clientManager().shutdown(); }
            catch (Throwable ignored) { }
        }
        result.putString("phase", phase);
        result.putLong("elapsedMs", SystemClock.elapsedRealtime() - started);
        Log.i(TAG, "offline result=" + result.getBoolean("passed") + " phase=" + phase
                + " failure=" + result.getString("failureClass", "none")
                + " cause=" + result.getString("causeClass", "none")
                + " elapsedMs=" + result.getLong("elapsedMs") + " pid=" + Process.myPid());
        return result;
    }

    private static void require(boolean condition, String diagnostic) {
        if (!condition) throw new IllegalStateException(diagnostic);
    }
}
