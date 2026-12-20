package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.webkit.WebView;
import android.widget.EditText;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.DeviceTestDigest;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.tor.IsolatedTorProbe;
import crypto.crab.app.purl.tor.TorController;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.action.ViewActions.scrollTo;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withTagValue;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.Assert.*;

/**
 * Opt-in S5 A11 Wormhole transfer probes for 16 (dormant), 64, 128 MiB candidates and older
 * unmodified ordinary U1 debug APKs (same package + current test APK). Excluded from ordinary
 * suites and the existing LiveDeliveryDeviceTest matrix via @IsolatedTorProbe.
 */
@IsolatedTorProbe
@RunWith(AndroidJUnit4.class)
public final class S5LiveTransferDeviceTest {
    private static final String TAG = "PurlS5Live";
    private static final int MIB = 1024 * 1024;
    private static final int LEGACY_RAW_MHT_BYTES = 4 * MIB;

    private final LiveDeliveryDeviceTest live = new LiveDeliveryDeviceTest();
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private int targetId(String name) {
        final int id = context.getResources().getIdentifier(name, "id", context.getPackageName());
        assertTrue("Missing target APK view id: " + name, id != 0);
        return id;
    }

    private int targetIdOptional(String name) {
        return context.getResources().getIdentifier(name, "id", context.getPackageName());
    }

    private String targetString(String name) {
        final int id = context.getResources().getIdentifier(name, "string", context.getPackageName());
        assertTrue("Missing target APK string id: " + name, id != 0);
        return context.getString(id);
    }

    /** Returns -1 on older APKs that predate ArchiveLimits; otherwise the active archive allowance. */
    private static int targetArchiveInputBytes() {
        try {
            final Class<?> cls = Class.forName("crypto.crab.app.purl.model.ArchiveLimits");
            Object current;
            try {
                var settings = Class.forName("crypto.crab.app.purl.model.ArchiveLimitSettings");
                current = settings.getMethod("snapshot", android.content.Context.class)
                        .invoke(null, InstrumentationRegistry.getInstrumentation().getTargetContext());
            } catch (ClassNotFoundException beforeSettings) {
                current = cls.getMethod("current").invoke(null);
            }
            return cls.getField("inputBytes").getInt(current);
        } catch (ClassNotFoundException legacy) {
            return -1;
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Unable to inspect selected archive limit", error);
        }
    }

    /** True only on S5+ APKs; U1 (before.tree) has 16 MiB ArchiveLimits but predates OwnedIncomingAdmission. */
    private static boolean hasS5IncomingAdmission() {
        try {
            Class.forName("crypto.crab.app.purl.model.OwnedIncomingAdmission");
            return true;
        } catch (ClassNotFoundException legacy) {
            return false;
        }
    }

    private static void assertLegacyU1Target() {
        assertFalse("Older unmodified ordinary U1 debug APK required (must predate S5 OwnedIncomingAdmission)",
                hasS5IncomingAdmission());
        final int inputBytes = targetArchiveInputBytes();
        assertTrue("Legacy U1 archive intake must be 16 MiB or pre-ArchiveLimits; got " + inputBytes,
                inputBytes == -1 || inputBytes == 16 * MIB);
    }

    private static Object reflectField(Object owner, String name) {
        try {
            final Field f = owner.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(owner);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Missing field " + name + " on " + owner.getClass().getName(), error);
        }
    }

    private void requireS5OptIn(String caseName) throws Exception {
        final var args = InstrumentationRegistry.getArguments();
        assertEquals("S5 live transfer probe requires explicit purlS5Live=true", "true", args.getString("purlS5Live"));
        final String nonce = args.getString("purlLiveNonce", "");
        assertTrue("S5 live transfer probe requires owned scripts/live-transfer-peer.py nonce", nonce.matches("[a-f0-9]{32}"));
        final PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        final String expectedVersion = args.getString("purlExpectedAppVersion");
        if (expectedVersion != null && !expectedVersion.isEmpty()) {
            assertEquals("Target APK versionName mismatch", expectedVersion, info.versionName);
        }
        final int inputBytes = targetArchiveInputBytes();
        Log.i(TAG, "case=" + caseName
                + " versionName=" + info.versionName
                + " versionCode=" + info.getLongVersionCode()
                + " lastUpdateTime=" + info.lastUpdateTime
                + " archiveInputBytes=" + (inputBytes == -1 ? "pre-ArchiveLimits-16MiB" : Integer.toString(inputBytes))
                + " s5IncomingAdmission=" + hasS5IncomingAdmission()
                + " sdk=" + Build.VERSION.SDK_INT
                + " abi=" + Build.SUPPORTED_ABIS[0]
                + " page=" + android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE)
                + " hardware=" + Build.HARDWARE);
    }

    private void tapByName(ActivityScenario<PrivateLibraryActivity> screen, String idName) throws Exception {
        final int id = targetId(idName);
        final int rowsId = targetId("library_rows");
        final int[] step = {0};
        LiveDeliveryDeviceTest.await(() -> {
            final var found = new AtomicBoolean();
            BoundedActivityAction.onActivity(screen, a -> {
                final View content = a.findViewById(android.R.id.content);
                final View direct = LiveDeliveryDeviceTest.find(content, id);
                if (direct != null && direct.isShown()) {
                    direct.requestRectangleOnScreen(new Rect(0, 0, direct.getWidth(), direct.getHeight()), true);
                    found.set(true);
                    return;
                }
                final RecyclerView rows = a.findViewById(rowsId);
                if (rows != null && rows.getAdapter() != null && rows.getAdapter().getItemCount() > 0) {
                    final int count = rows.getAdapter().getItemCount();
                    final int targetPos;
                    final int s = step[0]++;
                    if (s % count == 0) targetPos = 0;
                    else if (s % count == 1) targetPos = count - 1;
                    else targetPos = (s % count) - 1;
                    rows.scrollToPosition(targetPos);
                }
            });
            return found.get();
        }, 15000, "S5 control reachable: " + idName + "; " + LiveDeliveryDeviceTest.read(screen, s -> s.state + " / " + s.notice));
        onView(withId(id)).perform(click());
    }

    private void enterCode(ActivityScenario<PrivateLibraryActivity> screen, String code) throws Exception {
        final int codeId = targetId("live_code");
        final int rowsId = targetId("library_rows");
        LiveDeliveryDeviceTest.await(() -> {
            final var ready = new AtomicBoolean();
            BoundedActivityAction.onActivity(screen, a -> {
                final View v = LiveDeliveryDeviceTest.find(a.findViewById(android.R.id.content), codeId);
                if (v instanceof EditText input) {
                    assertFalse(input.isSaveEnabled());
                    input.setText(code);
                    ready.set(true);
                } else {
                    final RecyclerView rows = a.findViewById(rowsId);
                    if (rows != null) rows.scrollToPosition(0);
                }
            });
            return ready.get();
        }, 10000, "Live code field reachable");
    }

    private void confirmStart(ActivityScenario<PrivateLibraryActivity> screen) throws Exception {
        tapByName(screen, "live_consent");
        tapByName(screen, "live_start");
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
    }

    private void selectRoute(ActivityScenario<PrivateLibraryActivity> screen, boolean tor) throws Exception {
        final boolean change = LiveDeliveryDeviceTest.read(screen, s -> s.liveTor) != tor;
        if (change || tor) {
            tapByName(screen, "live_transfer_settings");
            LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> s.transferSettingsOpen),
                    10_000L, "Transfer settings open");
            LiveDeliveryDeviceTest.awaitRowsBound(screen, "Transfer settings bound");
        }
        if (change) {
            tapByName(screen, "live_tor");
            LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> s.liveTor == tor),
                    10_000L, "Transfer route toggled");
            LiveDeliveryDeviceTest.awaitRowsBound(screen, "Transfer settings bound after route toggle");
        }
        if (tor) {
            final var controller = TorController.get(context);
            tapByName(screen, "live_start_tor");
            LiveDeliveryDeviceTest.awaitTorSettled(screen, controller);
            final var first = controller.snapshot();
            if (first.state == TorController.State.FAILED && first.failure == TorController.Failure.TIMEOUT) {
                Log.i(TAG, "explicitRetryAfterTimeout; " + LiveDeliveryDeviceTest.torFailureObservation(screen, controller, first));
                onView(withId(targetId("live_start_tor"))).check(matches(withText(targetString("tor_retry"))));
                tapByName(screen, "live_start_tor");
                LiveDeliveryDeviceTest.awaitTorSettled(screen, controller);
                assertTrue(controller.snapshot().generation > first.generation);
            }
            final var snapshot = controller.snapshot();
            final String obs = snapshot.state == TorController.State.READY ? ""
                    : "; " + LiveDeliveryDeviceTest.torFailureObservation(screen, controller, snapshot);
            assertEquals("Actual native Tor readiness" + obs, TorController.State.READY, snapshot.state);
        }
        if (change || tor) {
            tapByName(screen, "live_back");
            LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.transferSettingsOpen),
                    10_000L, "Returned from Transfer settings");
            LiveDeliveryDeviceTest.awaitRowsBound(screen, "Setup bound after Transfer settings");
        }
    }

    private void setFileLimitFromLibrary(ActivityScenario<PrivateLibraryActivity> screen, int mib) throws Exception {
        tapByName(screen, "library_send_kept");
        onView(withId(android.R.id.button3)).inRoot(isDialog()).perform(click());
        onView(withId(targetId("live_limit_value"))).inRoot(isDialog()).perform(replaceText(Integer.toString(mib)), closeSoftKeyboard());
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIBRARY);
        assertEquals(mib, (int) LiveDeliveryDeviceTest.read(screen, s -> s.liveLimitMiB));
        assertEquals(mib, LiveFileSettings.read(context));
    }

    private void setFileLimitInLive(ActivityScenario<PrivateLibraryActivity> screen, int mib) throws Exception {
        if (!LiveDeliveryDeviceTest.read(screen, s -> s.transferSettingsOpen)) {
            tapByName(screen, "live_transfer_settings");
            LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> s.transferSettingsOpen),
                    10_000L, "Transfer settings open for File limit");
            LiveDeliveryDeviceTest.awaitRowsBound(screen, "Transfer settings bound for File limit");
        }
        tapByName(screen, "live_limit");
        onView(withId(targetId("live_limit_value"))).inRoot(isDialog()).perform(replaceText(Integer.toString(mib)), closeSoftKeyboard());
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        assertEquals(mib, (int) LiveDeliveryDeviceTest.read(screen, s -> s.liveLimitMiB));
        assertEquals(mib, LiveFileSettings.read(context));
        tapByName(screen, "live_back");
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.transferSettingsOpen),
                10_000L, "Returned from Transfer settings after File limit");
        LiveDeliveryDeviceTest.awaitRowsBound(screen, "Setup bound after File limit");
    }

    private void restoreDefaultFileLimit() {
        try {
            LiveFileSettings.save(context, 128);
        } catch (Exception ignored) {
            // Preserve the original failure if any; cleanup still runs.
        }
    }

    private void deleteItem(ActivityScenario<PrivateLibraryActivity> screen) throws Exception {
        final boolean wasKept = LiveDeliveryDeviceTest.read(screen, s -> s.kept);
        tapByName(screen, "library_delete");
        if (wasKept) {
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
        }
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIBRARY);
    }

    private void verifyRawPreview(ActivityScenario<PrivateLibraryActivity> screen, int expectedSize, String expectedDigest) throws Exception {
        final long wait = expectedSize > 16 * MIB ? 600_000L : 120_000L;
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s ->
                !s.busy && (s.state == PrivateLibrarySession.State.RAW && s.rawReady
                        || s.state != PrivateLibrarySession.State.RAW)), wait, "Raw preview ready for size=" + expectedSize);
        assertEquals(LiveDeliveryDeviceTest.read(screen, s -> s.notice.toString()),
                PrivateLibrarySession.State.RAW, LiveDeliveryDeviceTest.read(screen, s -> s.state));
        assertTrue("Raw renderer ready", LiveDeliveryDeviceTest.read(screen, s -> s.rawReady));
        final var item = LiveDeliveryDeviceTest.read(screen, s -> s.item);
        assertNotNull(item);
        assertEquals(OwnedLibraryClient.Kind.RAW_PAGE, item.kind());
        assertEquals((long) expectedSize, item.length());
        assertEquals(expectedDigest, DeviceTestDigest.hex(item.digest()));

        final var rendererRef = new AtomicReference<Object>();
        BoundedActivityAction.onActivity(screen, a -> rendererRef.set(reflectField(a, "rawRenderer")));
        assertNotNull("Actual RawPageRenderer mounted", rendererRef.get());
        final String expectedTitle = S5MhtFixture.title(expectedSize);
        final int rowsId = targetId("library_rows");
        final int[] scrollStep = {0};
        final Bitmap image = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        try {
            LiveDeliveryDeviceTest.await(() -> {
                final var matched = new AtomicBoolean();
                BoundedActivityAction.onActivity(screen, a -> {
                    final Object renderer = reflectField(a, "rawRenderer");
                    if (renderer == null) return;
                    final WebView view = (WebView) reflectField(renderer, "view");
                    assertFalse(view.getSettings().getJavaScriptEnabled());
                    assertTrue(view.getSettings().getBlockNetworkLoads());
                    assertFalse(view.getSettings().getAllowContentAccess());
                    assertFalse(view.getSettings().getAllowFileAccess());
                    if (view.getWidth() <= 0 || view.getHeight() <= 0) {
                        final RecyclerView rows = a.findViewById(rowsId);
                        if (rows != null && rows.getAdapter() != null && rows.getAdapter().getItemCount() > 0) {
                            rows.scrollToPosition(scrollStep[0]++ % rows.getAdapter().getItemCount());
                        }
                        return;
                    }
                    image.eraseColor(0);
                    view.draw(new Canvas(image));
                    if (expectedTitle.equals(view.getTitle()) && image.getPixel(12, 12) == 0xffff00ff) {
                        matched.set(true);
                    }
                });
                return matched.get();
            }, 15_000L, "Offline Raw preview rendered expected title and magenta badge for size=" + expectedSize);
        } finally {
            image.recycle();
        }
    }

    private void keepRaw(ActivityScenario<PrivateLibraryActivity> screen) throws Exception {
        final long id = LiveDeliveryDeviceTest.read(screen, s -> s.item.id());
        assertFalse(LiveDeliveryDeviceTest.read(screen, s -> s.kept));
        tapByName(screen, "library_keep");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.RAW);
        assertTrue(LiveDeliveryDeviceTest.read(screen, s -> s.kept && s.item.id() == id
                && s.items.stream().anyMatch(entry -> entry.id() == id)));
    }

    private OwnedLibraryClient.Item openKeptRaw(ActivityScenario<PrivateLibraryActivity> screen, int expectedSize, String expectedDigest) throws Exception {
        final OwnedLibraryClient.Item match = LiveDeliveryDeviceTest.read(screen, s -> {
            for (final var entry : s.items) {
                if (entry.kind() == OwnedLibraryClient.Kind.RAW_PAGE
                        && entry.length() == expectedSize
                        && expectedDigest.equals(DeviceTestDigest.hex(entry.digest()))) {
                    return entry;
                }
            }
            return null;
        });
        assertNotNull("Expected kept MHT item length=" + expectedSize + " sha256=" + expectedDigest
                + " from prior seed step before force-stop", match);
        final int cardId = targetIdOptional("library_kept_card");
        final int searchId = targetIdOptional("library_catalog_search");
        final int itemId = targetIdOptional("library_item");
        if (cardId != 0 && searchId != 0 && itemId != 0) {
            tapByName(screen, "library_kept_card");
            onView(withId(searchId)).inRoot(isDialog()).perform(replaceText(Long.toString(match.id())), closeSoftKeyboard());
            onView(allOf(withId(itemId), withTagValue(is(match.id())))).inRoot(isDialog()).perform(scrollTo(), click());
        } else {
            BoundedActivityAction.onActivity(screen, a -> LiveDeliveryDeviceTest.session(a).open(match));
        }
        verifyRawPreview(screen, expectedSize, expectedDigest);
        assertTrue(LiveDeliveryDeviceTest.read(screen, s -> s.kept && s.item.id() == match.id()));
        return match;
    }

    private void refuseOverLimitBeforeAcceptance(ActivityScenario<PrivateLibraryActivity> screen,
                                                 String kind, int size, boolean tor, long expectedMax) throws Exception {
        final String expectedDigest = "mht".equals(kind) ? S5MhtFixture.sha256(size) : null;
        tapByName(screen, "live_receive");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        if (LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly)) {
            tapByName(screen, "live_mode_preview");
        }
        assertFalse(LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly));
        assertEquals(expectedMax, (long) LiveDeliveryDeviceTest.read(screen, PrivateLibrarySession::receiveMaximum));
        selectRoute(screen, tor);
        final String nonce = live.peer("send", kind, size, "");
        final String code = live.response(nonce, "code").getString("code");
        enterCode(screen, code);
        confirmStart(screen);
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveOffer.isEmpty() || !s.liveRunning),
                90_000L, "Over-limit inert offer arrived");
        assertFalse("Over-limit inert offer visible", LiveDeliveryDeviceTest.read(screen, s -> s.liveOffer.isEmpty()));
        assertEquals((long) size, (long) LiveDeliveryDeviceTest.read(screen, s -> s.liveTotal));
        if (hasS5IncomingAdmission()) {
            assertFalse("Offer Session details start collapsed on S5 APK",
                    LiveDeliveryDeviceTest.read(screen, s -> s.offerDetailsOpen));
        }
        onView(withId(targetId("live_accept"))).check(matches(not(isEnabled())));
        BoundedActivityAction.onActivity(screen, a -> LiveDeliveryDeviceTest.session(a).decideLive(2));
        assertFalse("Over-limit offer must not accept", LiveDeliveryDeviceTest.read(screen, s -> s.liveOfferDecided));
        assertEquals(PrivateLibrarySession.Notice.LIMIT, LiveDeliveryDeviceTest.read(screen, s -> s.notice));
        tapByName(screen, "live_decline");
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveRunning && !s.busy),
                60_000L, "Over-limit offer declined cleanly");
        assertEquals(PrivateLibrarySession.State.LIVE, LiveDeliveryDeviceTest.read(screen, s -> s.state));
        assertEquals(PrivateLibrarySession.LiveEnd.DECLINED, LiveDeliveryDeviceTest.read(screen, s -> s.liveEnd));
        assertNull(LiveDeliveryDeviceTest.read(screen, s -> s.item));
        assertTrue(LiveDeliveryDeviceTest.read(screen, s -> s.liveCode.isEmpty()));
        final JSONObject host = live.response(nonce, "done");
        assertFalse("Over-limit refusal must precede payload ACK", host.getBoolean("ack"));
        LiveDeliveryDeviceTest.assertPeerRetired(host);
        if (expectedDigest != null) {
            assertEquals((long) size, host.getLong("length"));
            assertEquals(expectedDigest, host.getString("sha256"));
        }
        tapByName(screen, "live_back");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIBRARY);
    }

    private void refuseMalformedAfterAck(ActivityScenario<PrivateLibraryActivity> screen, int size, boolean tor) throws Exception {
        final String expectedDigest = S5MhtFixture.sha256(size, true);
        tapByName(screen, "live_receive");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        if (LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly)) {
            tapByName(screen, "live_mode_preview");
        }
        assertFalse(LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly));
        selectRoute(screen, tor);
        final String nonce = live.peer("send", "mht-malformed", size, "");
        final String code = live.response(nonce, "code").getString("code");
        enterCode(screen, code);
        confirmStart(screen);
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveOffer.isEmpty() || !s.liveRunning),
                90_000L, "Malformed MHT offer arrived");
        assertEquals((long) size, (long) LiveDeliveryDeviceTest.read(screen, s -> s.liveTotal));
        tapByName(screen, "live_accept");
        final long wait = size > 16 * MIB ? (tor ? LiveDeliveryDeviceTest.LARGE_TOR_WAIT_MS : 600_000L) : 180_000L;
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveRunning && !s.busy),
                wait, "Post-ACK malformed MHT refusal retired");
        assertEquals(PrivateLibrarySession.State.LIVE, LiveDeliveryDeviceTest.read(screen, s -> s.state));
        assertEquals(PrivateLibrarySession.LiveEnd.REFUSED, LiveDeliveryDeviceTest.read(screen, s -> s.liveEnd));
        assertNull("Malformed MHT must not fall back to opaque or publish", LiveDeliveryDeviceTest.read(screen, s -> s.item));
        assertTrue(LiveDeliveryDeviceTest.read(screen, s -> s.liveCode.isEmpty()));
        final JSONObject host = live.response(nonce, "done");
        assertTrue("Format refusal must follow transport ACK", host.getBoolean("ack"));
        assertEquals((long) size, host.getLong("length"));
        assertEquals(expectedDigest, host.getString("sha256"));
        LiveDeliveryDeviceTest.assertPeerRetired(host);
        tapByName(screen, "live_back");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIBRARY);
    }

    private void receiveMhtFileOnly(ActivityScenario<PrivateLibraryActivity> screen, int size, boolean tor) throws Exception {
        final String expectedDigest = S5MhtFixture.sha256(size, false);
        tapByName(screen, "live_receive");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        if (!LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly)) {
            tapByName(screen, "live_file_only");
        }
        assertTrue(LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly));
        selectRoute(screen, tor);
        final String nonce = live.peer("send", "mht", size, "");
        final String code = live.response(nonce, "code").getString("code");
        enterCode(screen, code);
        confirmStart(screen);
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveOffer.isEmpty() || !s.liveRunning),
                90_000L, "File-only MHT offer arrived");
        assertEquals((long) size, (long) LiveDeliveryDeviceTest.read(screen, s -> s.liveTotal));
        tapByName(screen, "live_accept");
        final long wait = size > 16 * MIB ? (tor ? LiveDeliveryDeviceTest.LARGE_TOR_WAIT_MS : 600_000L) : 180_000L;
        final long[] lastLog = {0};
        LiveDeliveryDeviceTest.await(() -> {
            final long now = SystemClock.uptimeMillis();
            if (now - lastLog[0] >= 15_000L) {
                lastLog[0] = now;
                Log.i(TAG, LiveDeliveryDeviceTest.read(screen, s -> "file-only bytes=" + s.liveProgress + "/" + s.liveTotal + " state=" + s.state));
            }
            return LiveDeliveryDeviceTest.read(screen, s -> !s.liveRunning && !s.busy);
        }, wait, "File-only MHT receive retired");
        assertEquals(PrivateLibrarySession.State.OPAQUE, LiveDeliveryDeviceTest.read(screen, s -> s.state));
        assertNull(LiveDeliveryDeviceTest.read(screen, s -> s.review));
        assertFalse(LiveDeliveryDeviceTest.read(screen, s -> s.kept));
        final var item = LiveDeliveryDeviceTest.read(screen, s -> s.item);
        assertNotNull(item);
        assertEquals(OwnedLibraryClient.Kind.OPAQUE, item.kind());
        assertEquals((long) size, item.length());
        assertEquals(expectedDigest, DeviceTestDigest.hex(item.digest()));
        final JSONObject host = live.response(nonce, "done");
        assertTrue(host.optString("error"), host.getBoolean("ack"));
        assertEquals((long) size, host.getLong("length"));
        assertEquals(expectedDigest, host.getString("sha256"));
        LiveDeliveryDeviceTest.assertPeerRetired(host);
        deleteItem(screen);
    }

    private JSONObject receiveValidMht(ActivityScenario<PrivateLibraryActivity> screen,
                                       String peerMode, int size, boolean tor) throws Exception {
        final String expectedDigest = S5MhtFixture.sha256(size, false);
        tapByName(screen, "live_receive");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        if (LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly)) {
            tapByName(screen, "live_mode_preview");
        }
        assertFalse(LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly));
        selectRoute(screen, tor);
        final String nonce = live.peer(peerMode, "mht", size, "");
        final String code = live.response(nonce, "code").getString("code");
        enterCode(screen, code);
        final long startedAt = SystemClock.elapsedRealtime();
        confirmStart(screen);
        if ("send-beyond-short".equals(peerMode)) {
            final long deadline = LiveDeliveryDeviceTest.read(screen, s -> s.liveAbsoluteDeadline);
            assertTrue("Receiver capacity > 16 MiB must choose 2h deadline before offer size is known",
                    deadline - startedAt > 10L * 60_000L);
        }
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveOffer.isEmpty() || !s.liveRunning),
                90_000L, "Valid MHT offer arrived");
        assertFalse(LiveDeliveryDeviceTest.read(screen, s -> s.liveOffer.isEmpty()));
        assertEquals((long) size, (long) LiveDeliveryDeviceTest.read(screen, s -> s.liveTotal));
        tapByName(screen, "live_accept");
        final long wait = "send-beyond-short".equals(peerMode) ? 660_000L
                : size > 16 * MIB ? (tor ? LiveDeliveryDeviceTest.LARGE_TOR_WAIT_MS : 600_000L) : 240_000L;
        final long[] lastLog = {0};
        LiveDeliveryDeviceTest.await(() -> {
            final long now = SystemClock.uptimeMillis();
            if (now - lastLog[0] >= 15_000L) {
                lastLog[0] = now;
                Log.i(TAG, LiveDeliveryDeviceTest.read(screen, s -> "receive bytes=" + s.liveProgress
                        + "/" + s.liveTotal + " running=" + s.liveRunning + " busy=" + s.busy + " state=" + s.state + " end=" + s.liveEnd));
            }
            return LiveDeliveryDeviceTest.read(screen, s -> !s.liveRunning && !s.busy);
        }, wait, "Valid MHT receive/classification/review retired");
        assertEquals(LiveDeliveryDeviceTest.read(screen, s -> s.notice.toString()),
                PrivateLibrarySession.State.RAW, LiveDeliveryDeviceTest.read(screen, s -> s.state));
        assertFalse(LiveDeliveryDeviceTest.read(screen, s -> s.kept));
        assertTrue(LiveDeliveryDeviceTest.read(screen, s -> s.liveTransportRetired));
        verifyRawPreview(screen, size, expectedDigest);
        final JSONObject host = live.response(nonce, "done");
        assertTrue(host.optString("error"), host.getBoolean("ack"));
        assertEquals((long) size, host.getLong("length"));
        assertEquals(expectedDigest, host.getString("sha256"));
        LiveDeliveryDeviceTest.assertPeerRetired(host);
        return host;
    }

    private void verifyLowerSenderLimitBlocksBeforeCode(ActivityScenario<PrivateLibraryActivity> screen, int lowerMiB) throws Exception {
        final long id = LiveDeliveryDeviceTest.read(screen, s -> s.item.id());
        final byte[] digest = LiveDeliveryDeviceTest.read(screen, s -> s.item.digest());
        tapByName(screen, "live_send");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        selectRoute(screen, false);
        tapByName(screen, "live_consent");
        tapByName(screen, "live_start");
        LiveFileSettings.save(context, lowerMiB);
        onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        assertEquals(PrivateLibrarySession.Notice.FILE_LIMIT, LiveDeliveryDeviceTest.read(screen, s -> s.notice));
        assertEquals(lowerMiB, (int) LiveDeliveryDeviceTest.read(screen, s -> s.liveLimitMiB));
        assertFalse(LiveDeliveryDeviceTest.read(screen, s -> s.liveRunning || s.liveDone || s.liveConsent));
        assertTrue("Over-limit send must block before code creation", LiveDeliveryDeviceTest.read(screen, s -> s.liveCode.isEmpty()));
        assertEquals(id, (long) LiveDeliveryDeviceTest.read(screen, s -> s.item.id()));
        assertArrayEquals(digest, LiveDeliveryDeviceTest.read(screen, s -> s.item.digest()));
        setFileLimitInLive(screen, 128);
        tapByName(screen, "live_back");
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.busy
                && s.state == PrivateLibrarySession.State.RAW && s.rawReady), 120_000L, "Returned to exact Raw review");
    }

    private void resendReviewedItem(ActivityScenario<PrivateLibraryActivity> screen,
                                    int expectedSize, String expectedDigest, String expectedName, boolean tor) throws Exception {
        assertTrue("Resend needs the actual peer window size", expectedSize > 0);
        final var returnState = LiveDeliveryDeviceTest.read(screen, s -> s.state);
        final boolean wasKept = LiveDeliveryDeviceTest.read(screen, s -> s.kept);
        assertTrue(returnState == PrivateLibrarySession.State.RAW || returnState == PrivateLibrarySession.State.POST);
        assertEquals((long) expectedSize, (long) LiveDeliveryDeviceTest.read(screen, s -> s.item.length()));
        assertEquals(expectedDigest, DeviceTestDigest.hex(LiveDeliveryDeviceTest.read(screen, s -> s.item.digest())));

        tapByName(screen, "live_send");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        selectRoute(screen, tor);
        confirmStart(screen);
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveCode.isEmpty() || !s.liveRunning),
                60_000L, "Sender code allocated");
        final String code = LiveDeliveryDeviceTest.read(screen, s -> s.liveCode);
        assertTrue("Six generated words", code.matches("[1-9][0-9]*(?:-[a-z]+){6}"));
        if (!tor) {
            final var owner = LiveDeliveryDeviceTest.read(screen, s -> s);
            screen.recreate();
            assertSame(owner, LiveDeliveryDeviceTest.read(screen, s -> s));
            assertEquals("Rotation retains original private code", code, LiveDeliveryDeviceTest.read(screen, s -> s.liveCode));
        }
        if (hasS5IncomingAdmission()) {
            final int guidanceId = targetIdOptional("live_code_share_guidance");
            final int codeId = targetId("live_code");
            final int detailsId = targetIdOptional("live_code_ready_details");
            if (guidanceId != 0 && detailsId != 0) {
                LiveDeliveryDeviceTest.await(() -> {
                    final var ready = new AtomicBoolean();
                    BoundedActivityAction.onActivity(screen, a -> {
                        final View rows = a.findViewById(targetId("library_rows"));
                        ready.set(LiveDeliveryDeviceTest.find(rows, guidanceId) != null
                                && LiveDeliveryDeviceTest.find(rows, codeId) != null
                                && LiveDeliveryDeviceTest.find(rows, detailsId) != null);
                    });
                    return ready.get();
                }, 10_000L, "S5 Send code-ready view bound");
                assertFalse("Code-ready Session details start collapsed on S5 APK",
                        LiveDeliveryDeviceTest.read(screen, s -> s.liveCodeDetailsExpanded));
                BoundedActivityAction.onActivity(screen, a -> {
                    final View rows = a.findViewById(targetId("library_rows"));
                    LiveDeliveryDeviceTest.assertOrdered(rows, "S5 Send code-ready order",
                            LiveDeliveryDeviceTest.find(rows, guidanceId),
                            LiveDeliveryDeviceTest.find(rows, codeId),
                            LiveDeliveryDeviceTest.find(rows, detailsId));
                });
            }
        }
        // The receiving peer selects its existing large-transfer window from the expected byte count.
        final String nonce = live.peer("receive", "opaque", expectedSize, code);
        final long wait = expectedSize > 16 * MIB ? (tor ? LiveDeliveryDeviceTest.LARGE_TOR_WAIT_MS : 600_000L) : 240_000L;
        final long[] lastLog = {0};
        LiveDeliveryDeviceTest.await(() -> {
            final long now = SystemClock.uptimeMillis();
            if (now - lastLog[0] >= 15_000L) {
                lastLog[0] = now;
                Log.i(TAG, LiveDeliveryDeviceTest.read(screen, s -> "send bytes=" + s.liveProgress
                        + "/" + s.liveTotal + " running=" + s.liveRunning + " busy=" + s.busy + " end=" + s.liveEnd));
            }
            return LiveDeliveryDeviceTest.read(screen, s -> !s.liveRunning && !s.busy);
        }, wait, "Sender transport/storage retirement");
        assertEquals(LiveDeliveryDeviceTest.read(screen, s -> s.notice.toString()),
                PrivateLibrarySession.LiveEnd.ACK, LiveDeliveryDeviceTest.read(screen, s -> s.liveEnd));
        assertTrue(LiveDeliveryDeviceTest.read(screen, s -> s.liveCode.isEmpty()));
        final JSONObject host = live.response(nonce, "done");
        assertTrue(host.optString("error"), host.getBoolean("ack"));
        assertEquals((long) expectedSize, host.getLong("length"));
        assertEquals(expectedDigest, host.getString("sha256"));
        if (host.has("filename")) {
            assertEquals(expectedName, host.getString("filename"));
        }
        LiveDeliveryDeviceTest.assertPeerRetired(host);

        tapByName(screen, "live_back");
        LiveDeliveryDeviceTest.state(screen, returnState);
        if (returnState == PrivateLibrarySession.State.RAW) {
            LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> s.rawReady), 120_000L, "Raw preview rebound after resend");
        }
        assertEquals(wasKept, LiveDeliveryDeviceTest.read(screen, s -> s.kept));
        assertFalse("No automatic resend after ACK", LiveDeliveryDeviceTest.read(screen, s -> s.liveRunning));
        assertTrue(LiveDeliveryDeviceTest.read(screen, s -> s.liveCode.isEmpty()));
    }

    private void receiveAndResendPostMax(ActivityScenario<PrivateLibraryActivity> screen) throws Exception {
        tapByName(screen, "live_receive");
        LiveDeliveryDeviceTest.state(screen, PrivateLibrarySession.State.LIVE);
        if (LiveDeliveryDeviceTest.read(screen, s -> s.liveFileOnly)) {
            tapByName(screen, "live_mode_preview");
        }
        selectRoute(screen, false);
        final String nonce = live.peer("send", "postmax", 0, "");
        final String code = live.response(nonce, "code").getString("code");
        enterCode(screen, code);
        confirmStart(screen);
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveOffer.isEmpty() || !s.liveRunning),
                90_000L, "16 MiB post offer arrived");
        assertEquals(16L * MIB, (long) LiveDeliveryDeviceTest.read(screen, s -> s.liveTotal));
        tapByName(screen, "live_accept");
        LiveDeliveryDeviceTest.await(() -> LiveDeliveryDeviceTest.read(screen, s -> !s.liveRunning && !s.busy),
                240_000L, "16 MiB post receive retired");
        assertEquals(PrivateLibrarySession.State.POST, LiveDeliveryDeviceTest.read(screen, s -> s.state));
        assertEquals(6, LiveDeliveryDeviceTest.read(screen, s -> s.description.records().size()).intValue());
        final String postDigest = DeviceTestDigest.hex(LiveDeliveryDeviceTest.read(screen, s -> s.item.digest()));
        final JSONObject host = live.response(nonce, "done");
        assertTrue(host.optString("error"), host.getBoolean("ack"));
        assertEquals(16L * MIB, host.getLong("length"));
        assertEquals(postDigest, host.getString("sha256"));
        LiveDeliveryDeviceTest.assertPeerRetired(host);
        resendReviewedItem(screen, 16 * MIB, postDigest, "selected-post.purlpost", false);
        deleteItem(screen);
    }

    // ---- Dormant ordinary 16 MiB S5 APK (Direct) ----

    @Test
    public void direct16DormantReceiveReviewKeepAndBoundaries() throws Exception {
        requireS5OptIn("direct16DormantReceiveReviewKeepAndBoundaries");
        assertEquals("Dormant ordinary S5 build must have 16 MiB archive intake", 16 * MIB, targetArchiveInputBytes());
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            refuseOverLimitBeforeAcceptance(screen, "mht", 16 * MIB + 1, false, 16L * MIB);
            receiveMhtFileOnly(screen, 16 * MIB + 1, false);
            refuseMalformedAfterAck(screen, MIB, false);
            receiveValidMht(screen, "send", LEGACY_RAW_MHT_BYTES, false);
            keepRaw(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @Test
    public void direct16DormantColdReopenAndResend() throws Exception {
        requireS5OptIn("direct16DormantColdReopenAndResend");
        assertEquals("Dormant ordinary S5 build must have 16 MiB archive intake", 16 * MIB, targetArchiveInputBytes());
        final String expectedDigest = S5MhtFixture.sha256(LEGACY_RAW_MHT_BYTES);
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            openKeptRaw(screen, LEGACY_RAW_MHT_BYTES, expectedDigest);
            verifyLowerSenderLimitBlocksBeforeCode(screen, 2);
            resendReviewedItem(screen, LEGACY_RAW_MHT_BYTES, expectedDigest, "raw-saved-page.mht", false);
            deleteItem(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    // ---- 64 MiB candidate APK (Direct) ----

    @Test
    public void direct64ReceiveReviewKeepAndBoundaries() throws Exception {
        requireS5OptIn("direct64ReceiveReviewKeepAndBoundaries");
        assertEquals("64 MiB candidate APK required", 64 * MIB, targetArchiveInputBytes());
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            refuseOverLimitBeforeAcceptance(screen, "mht", 64 * MIB + 1, false, 64L * MIB);
            receiveMhtFileOnly(screen, 64 * MIB + 1, false);
            refuseMalformedAfterAck(screen, 16 * MIB + 1, false);

            // Lower receiver File limit (32 MiB < 64 MiB archive allowance).
            setFileLimitFromLibrary(screen, 32);
            refuseOverLimitBeforeAcceptance(screen, "mht", 32 * MIB + 1, false, 32L * MIB);
            receiveValidMht(screen, "send", 32 * MIB, false);
            deleteItem(screen);

            // 16 MiB Selected Post compatibility alongside 64 MiB MHT boundaries.
            setFileLimitFromLibrary(screen, 128);
            receiveAndResendPostMax(screen);

            // Exact 64 MiB - 1 valid MHT receive + offline review.
            receiveValidMht(screen, "send", 64 * MIB - 1, false);
            deleteItem(screen);

            // Exact 64 MiB valid MHT receive + offline review + Keep (retained across force-stop).
            receiveValidMht(screen, "send", 64 * MIB, false);
            keepRaw(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @Test
    public void direct64ColdReopenLowerLimitAndResend() throws Exception {
        requireS5OptIn("direct64ColdReopenLowerLimitAndResend");
        assertEquals("64 MiB candidate APK required", 64 * MIB, targetArchiveInputBytes());
        final String expectedDigest = S5MhtFixture.sha256(64 * MIB);
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            openKeptRaw(screen, 64 * MIB, expectedDigest);
            verifyLowerSenderLimitBlocksBeforeCode(screen, 32);
            resendReviewedItem(screen, 64 * MIB, expectedDigest, "raw-saved-page.mht", false);
            deleteItem(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @Test
    public void direct64SlowProgressBeyondFiveMinutesSucceeds() throws Exception {
        requireS5OptIn("direct64SlowProgressBeyondFiveMinutesSucceeds");
        final int inputBytes = targetArchiveInputBytes();
        assertTrue("Candidate APK with >16 MiB preview intake required", inputBytes >= 64 * MIB);
        final int size = 512 * 1024;
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            final long startedAt = SystemClock.elapsedRealtime();
            final JSONObject host = receiveValidMht(screen, "send-beyond-short", size, false);
            final long elapsed = SystemClock.elapsedRealtime() - startedAt;
            assertTrue("Expected real progress past 5-minute short-session boundary; elapsedMs=" + elapsed, elapsed >= 305_000L);
            assertTrue("Expected sustained payload writes; writes=" + host.getInt("payload_writes"), host.getInt("payload_writes") >= 12);
            deleteItem(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    // ---- 128 MiB candidate APK (Direct, plus 128->64 cold reopen without downgrade) ----

    @Test
    public void direct128ReceiveReviewKeepAndBoundaries() throws Exception {
        requireS5OptIn("direct128ReceiveReviewKeepAndBoundaries");
        seedDirect128(true);
    }

    @Test
    public void direct128ReceiveReviewKeepOnly() throws Exception {
        requireS5OptIn("direct128ReceiveReviewKeepOnly");
        seedDirect128(false);
    }

    private void seedDirect128(boolean boundaries) throws Exception {
        assertEquals("128 MiB candidate APK required", 128 * MIB, targetArchiveInputBytes());
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            if (boundaries) {
                setFileLimitFromLibrary(screen, 256);
                refuseOverLimitBeforeAcceptance(screen, "mht", 128 * MIB + 1, false, 128L * MIB);
                receiveMhtFileOnly(screen, 128 * MIB + 1, false);
            }
            setFileLimitFromLibrary(screen, 128);
            if (boundaries) {
                receiveValidMht(screen, "send", 128 * MIB - 1, false);
                deleteItem(screen);
            }
            receiveValidMht(screen, "send", 128 * MIB, false);
            keepRaw(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @Test
    public void direct128ColdReopenAndResend() throws Exception {
        requireS5OptIn("direct128ColdReopenAndResend");
        coldDirect128(true);
    }

    @Test
    public void direct128ColdReopenAndResendOnly() throws Exception {
        requireS5OptIn("direct128ColdReopenAndResendOnly");
        coldDirect128(false);
    }

    private void coldDirect128(boolean boundaries) throws Exception {
        final int inputBytes = targetArchiveInputBytes();
        if (!boundaries) assertEquals(128 * MIB, inputBytes);
        assertTrue("128 MiB or 64 MiB candidate APK required (proves 128 MiB kept item survives lowering intake to 64 MiB)",
                inputBytes == 128 * MIB || inputBytes == 64 * MIB);
        final String expectedDigest = S5MhtFixture.sha256(128 * MIB);
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            if (inputBytes == 64 * MIB) {
                refuseOverLimitBeforeAcceptance(screen, "mht", 64 * MIB + 1, false, 64L * MIB);
            }
            openKeptRaw(screen, 128 * MIB, expectedDigest);
            if (boundaries) verifyLowerSenderLimitBlocksBeforeCode(screen, 64);
            resendReviewedItem(screen, 128 * MIB, expectedDigest, "raw-saved-page.mht", false);
            deleteItem(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    // ---- Native Tor cases (64 MiB and 128 MiB candidates) ----

    @NativeTorLiveCase
    @Test
    public void tor64ReceiveReviewKeepAndSeed() throws Exception {
        requireS5OptIn("tor64ReceiveReviewKeepAndSeed");
        live.requireNativeTorCell();
        assertEquals("64 MiB candidate APK required", 64 * MIB, targetArchiveInputBytes());
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            receiveValidMht(screen, "send", 64 * MIB, true);
            keepRaw(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @NativeTorLiveCase
    @Test
    public void tor64ColdReopenAndResend() throws Exception {
        requireS5OptIn("tor64ColdReopenAndResend");
        live.requireNativeTorCell();
        assertEquals("64 MiB candidate APK required", 64 * MIB, targetArchiveInputBytes());
        final String expectedDigest = S5MhtFixture.sha256(64 * MIB);
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            openKeptRaw(screen, 64 * MIB, expectedDigest);
            resendReviewedItem(screen, 64 * MIB, expectedDigest, "raw-saved-page.mht", true);
            deleteItem(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @NativeTorLiveCase
    @Test
    public void tor128ReceiveReviewKeepAndSeed() throws Exception {
        requireS5OptIn("tor128ReceiveReviewKeepAndSeed");
        live.requireNativeTorCell();
        assertEquals("128 MiB candidate APK required", 128 * MIB, targetArchiveInputBytes());
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            receiveValidMht(screen, "send", 128 * MIB, true);
            keepRaw(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @NativeTorLiveCase
    @Test
    public void tor128ColdReopenAndResend() throws Exception {
        requireS5OptIn("tor128ColdReopenAndResend");
        live.requireNativeTorCell();
        final int inputBytes = targetArchiveInputBytes();
        assertTrue("128 MiB or 64 MiB candidate APK required", inputBytes == 128 * MIB || inputBytes == 64 * MIB);
        final String expectedDigest = S5MhtFixture.sha256(128 * MIB);
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            openKeptRaw(screen, 128 * MIB, expectedDigest);
            resendReviewedItem(screen, 128 * MIB, expectedDigest, "raw-saved-page.mht", true);
            deleteItem(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    // ---- Older unmodified ordinary U1 debug APK (same package + current test APK) ----

    @Test
    public void oldU1ReceiverOverLimitFormatAndValidMhtDirect() throws Exception {
        requireS5OptIn("oldU1ReceiverOverLimitFormatAndValidMhtDirect");
        assertLegacyU1Target();
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            // Over-limit refusal BEFORE acceptance on older U1 receiver (16 MiB + 1 and 64 MiB MHT).
            refuseOverLimitBeforeAcceptance(screen, "mht", 16 * MIB + 1, false, 16L * MIB);
            refuseOverLimitBeforeAcceptance(screen, "mht", 64 * MIB, false, 16L * MIB);
            // Format refusal AFTER ACK on older U1 receiver (distinct from pre-acceptance refusal).
            refuseMalformedAfterAck(screen, MIB, false);
            // Explicit file-only mode on older U1 receiver still accepts >16 MiB without preview.
            receiveMhtFileOnly(screen, 64 * MIB, false);
            // Valid MHT within legacy 64 MiB Raw renderer memory budget: review + Keep for cold reopen/sender.
            receiveValidMht(screen, "send", LEGACY_RAW_MHT_BYTES, false);
            keepRaw(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @Test
    public void oldU1ColdReopenAndSenderDirect() throws Exception {
        requireS5OptIn("oldU1ColdReopenAndSenderDirect");
        assertLegacyU1Target();
        final String expectedDigest = S5MhtFixture.sha256(LEGACY_RAW_MHT_BYTES);
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            openKeptRaw(screen, LEGACY_RAW_MHT_BYTES, expectedDigest);
            verifyLowerSenderLimitBlocksBeforeCode(screen, 2);
            resendReviewedItem(screen, LEGACY_RAW_MHT_BYTES, expectedDigest, "raw-saved-page.mht", false);
            deleteItem(screen);
            receiveAndResendPostMax(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @NativeTorLiveCase
    @Test
    public void oldU1TorOverLimitAndValidMht() throws Exception {
        requireS5OptIn("oldU1TorOverLimitAndValidMht");
        live.requireNativeTorCell();
        assertLegacyU1Target();
        final String expectedDigest = S5MhtFixture.sha256(LEGACY_RAW_MHT_BYTES);
        try (final var screen = live.open(); final var finish = BoundedActivityAction.finishBeforeClose(screen)) {
            setFileLimitFromLibrary(screen, 128);
            refuseOverLimitBeforeAcceptance(screen, "mht", 16 * MIB + 1, true, 16L * MIB);
            receiveValidMht(screen, "send", LEGACY_RAW_MHT_BYTES, true);
            resendReviewedItem(screen, LEGACY_RAW_MHT_BYTES, expectedDigest, "raw-saved-page.mht", true);
            deleteItem(screen);
        } finally {
            restoreDefaultFileLimit();
        }
    }

    @After
    public void cleanup() throws Exception {
        live.cleanup();
    }
}
