package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.ViewMatchers.withContentDescription;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static org.hamcrest.Matchers.startsWith;

import android.app.AlertDialog;
import android.app.UiAutomation;
import android.content.Intent;
import android.os.Build;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.ui.MainActivity;
import okhttp3.Request;

/** Test-only native selection experiment. Does not implement the production viewer/route policy. */
@RunWith(AndroidJUnit4.class)
public class ArchiveLinksSelectionTest {
    private static final String LINKS = "P034 Links", ROW = "P034 Destination";
    private static final String OPEN = "P034 Open", CANCEL = "P034 Cancel";
    private enum Input { TOUCH, KEYBOARD, ACCESSIBILITY }

    @Test public void touchSelectsAndConfirmsExactDestination() throws Exception { open(Input.TOUCH); }
    @Test public void keyboardSelectsAndConfirmsExactDestination() throws Exception { open(Input.KEYBOARD); }
    @Test public void accessibilitySelectsAndConfirmsExactDestination() throws Exception { open(Input.ACCESSIBILITY); }

    private void open(Input input) throws Exception {
        try (var fixture = new ArchivePolicyFixture(); var host = new Host(fixture)) {
            assertEquals(0, fixture.connections.get());
            activate(LINKS, input); activate(ROW, input);
            onView(withText(host.destination + "\nRoute: direct local test fixture"))
                    .inRoot(isDialog()).check(matches(isDisplayed()));
            assertEquals("Selecting/listing never connects", 0, fixture.connections.get());
            activate(OPEN, input);
            awaitReceipt(fixture, host);
            assertEquals(List.of("GET /chosen?q=1&q=2"), fixture.receipts());
            assertTrue(host.confirmed.get());
            Log.i("PurlArchiveLinks", input + " selected=" + host.destination + " receipts=" + fixture.receipts());
        }
    }

    @Test public void cancellationAndRepeatedAccessibilityConfirmationSendAtMostOnce() throws Exception {
        try (var fixture = new ArchivePolicyFixture(); var host = new Host(fixture)) {
            activate(LINKS, Input.TOUCH); activate(ROW, Input.TOUCH); activate(CANCEL, Input.TOUCH);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertFalse(host.confirmed.get()); assertEquals(0, fixture.connections.get());
            activate(ROW, Input.TOUCH);
            AccessibilityNodeInfo node = awaitNode(OPEN);
            try {
                assertTrue(node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                // A stale second action may be refused by Android; the app callback also has a one-shot guard.
                boolean secondAccepted = node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                Log.i("PurlArchiveLinks", "duplicateActionAccepted=" + secondAccepted);
            } finally { node.recycle(); }
            awaitReceipt(fixture, host);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertEquals(List.of("GET /chosen?q=1&q=2"), fixture.receipts());
        }
    }

    @Test public void realSavedArchiveExtractsOnDeviceWithoutOpeningIt() throws Exception {
        assertNotEquals(Looper.getMainLooper(), Looper.myLooper());
        try (var input = InstrumentationRegistry.getInstrumentation().getContext().getAssets()
                .open("p034/webview-synthetic.mht")) {
            long started = SystemClock.elapsedRealtime();
            var result = ArchiveLinksProbe.extract(input, () -> false);
            assertEquals(1, result.links.size()); assertEquals(2, result.parts);
            assertEquals("https://archive-probe.invalid/89fd1a0ca9e441648b420c69f73ed5fa?value=SYNTHETIC", result.links.get(0).url);
            Log.i("PurlArchiveLinks", "realSavedArchive bytes=" + result.bytes + " parts=" + result.parts
                    + " links=" + result.links.size() + " elapsedMs=" + (SystemClock.elapsedRealtime() - started));
        }
    }

    private static final class Host implements AutoCloseable {
        final ActivityScenario<MainActivity> scenario;
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        final AtomicBoolean confirmed = new AtomicBoolean(), alive = new AtomicBoolean(true);
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        final AtomicBoolean completed = new AtomicBoolean();
        final String destination;
        AlertDialog dialog;
        Host(ArchivePolicyFixture fixture) throws Exception {
            assertNotEquals(Looper.getMainLooper(), Looper.myLooper());
            fixture.html("/chosen?q=1&q=2", "<p>Opened</p>");
            byte[] bytes = ArchiveLinksCorpus.archive("<a href='/chosen?q=1&amp;q=2#saved'>Saved destination</a>"
                    + "<form action='/not-a-link'><input name='secret' value='SYNTHETIC'></form>", fixture.url("/saved"));
            var result = ArchiveLinksProbe.extract(new ByteArrayInputStream(bytes), () -> false);
            assertEquals(1, result.links.size()); destination = result.links.get(0).url;
            var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
            scenario = ActivityScenario.launch(new Intent(context, MainActivity.class));
            BoundedActivityAction.onActivity(scenario, activity -> {
                var layout = new LinearLayout(activity); layout.setOrientation(LinearLayout.VERTICAL);
                var title = new TextView(activity); title.setText("Saved snapshot — native selection experiment");
                layout.addView(title);
                Button links = button(activity, LINKS); layout.addView(links);
                links.setOnClickListener(v -> {
                    links.setEnabled(false);
                    Button row = button(activity, ROW); row.setText(result.links.get(0).label + "\n" + destination);
                    row.setContentDescription(ROW + ": " + result.links.get(0).label + " " + destination);
                    layout.addView(row); row.requestFocus();
                    row.setOnClickListener(selected -> {
                        if (!alive.get() || confirmed.get() || dialog != null && dialog.isShowing()) return;
                        dialog = new AlertDialog.Builder(activity).setTitle("Open saved link?")
                                .setMessage(destination + "\nRoute: direct local test fixture")
                                .setNegativeButton("Cancel", (d, which) -> { })
                                .setPositiveButton("Open", (d, which) -> {
                                    if (!alive.get() || !confirmed.compareAndSet(false, true)) return;
                                    worker.execute(() -> {
                                        try (var response = fixture.client.newCall(new Request.Builder().url(destination).get().build()).execute()) {
                                            if (response.code() != 200) throw new AssertionError("Fixture response");
                                        } catch (Throwable error) { failure.set(error); }
                                        finally { completed.set(true); }
                                    });
                                }).create();
                        dialog.setOnShowListener(d -> {
                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setContentDescription(OPEN);
                            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setContentDescription(CANCEL);
                            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).requestFocus();
                        });
                        dialog.show();
                    });
                });
                activity.setContentView(layout); links.requestFocus();
            });
        }
        @Override public void close() throws Exception {
            alive.set(false);
            try { BoundedActivityAction.onActivity(scenario, activity -> { if (dialog != null) dialog.dismiss(); }); }
            finally {
                scenario.close(); worker.shutdownNow();
                assertTrue("Fixture worker stopped", worker.awaitTermination(6, TimeUnit.SECONDS));
            }
        }
    }

    private static Button button(android.content.Context context, String label) {
        var button = new Button(context); button.setText(label); button.setContentDescription(label);
        button.setAllCaps(false); // A URL's case must not be changed by the host Activity's theme.
        button.setFocusable(true); button.setFocusableInTouchMode(true); return button;
    }
    private static void activate(String label, Input input) {
        if (input == Input.TOUCH) { onView(withContentDescription(startsWith(label))).perform(click()); return; }
        AccessibilityNodeInfo node = awaitNode(label);
        try {
            if (input == Input.ACCESSIBILITY) {
                assertTrue("Native accessibility action accepted", node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            } else {
                // Navigate using hardware keys, observing focus; do not invoke the control's callback.
                for (int i = 0; i < 8; i++) {
                    if (node.refresh() && node.isFocused()) break;
                    InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
                }
                assertTrue("Destination control receives keyboard focus", node.refresh() && node.isFocused());
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER);
            }
        } finally { node.recycle(); }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }
    private static AccessibilityNodeInfo awaitNode(String label) {
        UiAutomation automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        long until = SystemClock.elapsedRealtime() + 4000;
        do {
            if (Build.VERSION.SDK_INT >= 34) automation.clearCache();
            AccessibilityNodeInfo root = automation.getRootInActiveWindow();
            if (root != null) {
                try {
                    var found = find(root, label, 0);
                    if (found != null) return found;
                } finally { root.recycle(); }
            }
            SystemClock.sleep(50);
        } while (SystemClock.elapsedRealtime() < until);
        throw new AssertionError("Native control unavailable: " + label);
    }
    private static AccessibilityNodeInfo find(AccessibilityNodeInfo node, String label, int depth) {
        if (depth > 24) return null;
        if (String.valueOf(node.getContentDescription()).startsWith(label) && node.isVisibleToUser() && node.isClickable())
            return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < node.getChildCount(); i++) {
            var child = node.getChild(i); if (child == null) continue;
            try { var found = find(child, label, depth + 1); if (found != null) return found; }
            finally { child.recycle(); }
        }
        return null;
    }
    private static void awaitReceipt(ArchivePolicyFixture fixture, Host host) {
        long until = SystemClock.elapsedRealtime() + 6000;
        while (!host.completed.get() && SystemClock.elapsedRealtime() < until) SystemClock.sleep(25);
        assertTrue("Confirmed request completed", host.completed.get());
        if (host.failure.get() != null) throw new AssertionError("Confirmed request failed", host.failure.get());
        fixture.healthy();
    }
}
