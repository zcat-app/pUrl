package crypto.crab.app.purl.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.app.Instrumentation;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.widget.TextView;
import android.widget.EditText;

import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

@RunWith(AndroidJUnit4.class)
public final class LongUrlEntryTest {
    public static String segmented(int units) {
        return address(units, "articles/2026/12/page-123/");
    }

    private static String exact(int units) {
        return address(units, "x");
    }

    private static String address(int units, String segment) {
        final String prefix = "https://example.invalid/";
        final String tail = "?x=%2f#é🌍";
        final int remaining = units - prefix.length() - tail.length();
        return prefix + segment.repeat(remaining / segment.length())
                + segment.substring(0, remaining % segment.length()) + tail;
    }

    private static void replacements(EditText field) {
        for (final int units : new int[]{4999, 5000, 5001, 6026}) {
            final String value = exact(units);
            field.getText().replace(0, field.length(), value);
            assertEquals(value, field.getText().toString());
        }
        field.setSelection(30, 35);
        field.getText().replace(field.getSelectionStart(), field.getSelectionEnd(), segmented(65537 - 6026 + 5));
        assertEquals(exact(6026), field.getText().toString());
        field.setText(segmented(65537));
        assertEquals(exact(6026), field.getText().toString());
    }

    // Exercise the real installed admission policy without laying out a 65k unbroken token.
    private static void assertUnbrokenAdmission(EditText field) {
        final var filters = field.getFilters();
        assertEquals(1, filters.length);
        final var source = exact(65536);
        assertNull(filters[0].filter(source, 0, source.length(), field.getText(), 0, field.length()));
    }

    @Test public void installedFiltersAcceptUnbrokenMaximumWithoutReflow() {
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> assertUnbrokenAdmission(activity.findViewById(R.id.home_field)));
        }
        try (final var visit = ActivityScenario.launch(VisitActivity.class)) {
            visit.onActivity(activity -> assertUnbrokenAdmission(activity.findViewById(R.id.visit_url)));
        }
        try (final var saved = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            saved.onActivity(activity -> assertUnbrokenAdmission(activity.findViewById(R.id.add_url)));
        }
    }

    @Test public void homeAndSavedAcceptSegmentedMaximum() {
        final String value = segmented(65536);
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> assertReplacement(activity.findViewById(R.id.home_field), value));
        }
        try (final var saved = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            saved.onActivity(activity -> assertReplacement(activity.findViewById(R.id.add_url), value));
        }
    }

    private static void assertReplacement(EditText field, String value) {
        field.getText().replace(0, field.length(), value);
        assertEquals(value, field.getText().toString());
    }

    @Test public void longDraftScrollsHorizontallyAndShorterEditRestoresWrapping() {
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> assertWrapping(activity.findViewById(R.id.home_field)));
        }
        try (final var visit = ActivityScenario.launch(VisitActivity.class)) {
            visit.onActivity(activity -> assertWrapping(activity.findViewById(R.id.visit_url)));
        }
        try (final var saved = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            saved.onActivity(activity -> assertWrapping(activity.findViewById(R.id.add_url)));
        }
    }

    public static void assertWrapping(EditText field) {
        final String original = segmented(4096);
        field.setText(original);
        assertFalse(field.isHorizontallyScrollable());
        field.setSelection(30, 35);
        field.getText().replace(30, 35, segmented(65537));
        assertEquals(original, field.getText().toString());
        assertFalse(field.isHorizontallyScrollable());
        field.setSelection(30, 35);
        field.getText().insert(40, "x");
        assertTrue(field.isHorizontallyScrollable());
        assertEquals(30, field.getSelectionStart());
        assertEquals(35, field.getSelectionEnd());
        field.getText().delete(40, 41);
        assertFalse(field.isHorizontallyScrollable());
        assertEquals(original, field.getText().toString());
        assertEquals(30, field.getSelectionStart());
        assertEquals(35, field.getSelectionEnd());
    }

    @Test public void bothSkinsPreserveLongHomePasteThroughVisitAndDispatch() {
        final var app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var original = SharedPreferencesUtils.getAppearance(app);
        try {
            for (final var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> original.select(skin)));
                assertHomeVisit(skin, exact(6026));
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> original));
        }
    }

    private static void assertHomeVisit(Appearance.Skin skin, String value) {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var handoff = new AtomicReference<Intent>();
        final var viewer = new AtomicReference<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (intent.hasExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW)) viewer.set(new Intent(intent));
                else if (intent.getComponent() != null
                        && VisitActivity.class.getName().equals(intent.getComponent().getClassName())
                        && handoff.compareAndSet(null, new Intent(intent))) {
                    // Capture only Home's handoff. The scenario below starts that exact intent.
                } else return null;
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        instrumentation.addMonitor(monitor);
        try {
            try (final var home = ActivityScenario.launch(MainActivity.class)) {
                final var focused = new AtomicBoolean();
                final long deadline = SystemClock.elapsedRealtime() + 5000;
                do {
                    home.onActivity(activity -> focused.set(activity.hasWindowFocus()));
                    if (!focused.get()) SystemClock.sleep(25);
                } while (!focused.get() && SystemClock.elapsedRealtime() < deadline);
                assertTrue(focused.get());
                home.onActivity(activity -> {
                    assertEquals(skin, activity.presentation().skin());
                    final EditText field = activity.findViewById(R.id.home_field);
                    assertWrapping(field);
                    final var clipboard = activity.getSystemService(ClipboardManager.class);
                    final var before = clipboard.getPrimaryClip();
                    try {
                        clipboard.setPrimaryClip(ClipData.newPlainText("fixture", value));
                        activity.findViewById(R.id.home_paste).performClick();
                        assertEquals(value, field.getText().toString());
                        field.setText("different draft");
                        clipboard.setPrimaryClip(ClipData.newRawUri("fixture", Uri.parse(value)));
                        activity.findViewById(R.id.home_paste).performClick();
                        assertEquals(value, field.getText().toString());
                        field.setSelection(30, 35);
                        clipboard.setPrimaryClip(ClipData.newPlainText("fixture", segmented(65537)));
                        activity.findViewById(R.id.home_paste).performClick();
                        assertEquals(value, field.getText().toString());
                        assertEquals(30, field.getSelectionStart());
                        assertEquals(35, field.getSelectionEnd());
                    } finally {
                        if (before == null) clipboard.clearPrimaryClip();
                        else clipboard.setPrimaryClip(before);
                    }
                });
                home.recreate();
                home.onActivity(activity -> {
                    final EditText field = activity.findViewById(R.id.home_field);
                    assertEquals(value, field.getText().toString());
                    assertTrue(field.isHorizontallyScrollable());
                    activity.findViewById(R.id.home_route_toggle).performClick();
                    activity.findViewById(R.id.visit_route_direct).performClick();
                    activity.findViewById(R.id.home_visit).performClick();
                });
            }
            assertNotNull(handoff.get());
            assertNull(viewer.get());
            try (final var visit = ActivityScenario.<VisitActivity>launch(handoff.get())) {
                visit.onActivity(activity -> {
                    assertEquals(skin, activity.presentation().skin());
                    final EditText field = activity.findViewById(R.id.visit_url);
                    assertEquals(value, field.getText().toString());
                    assertTrue(field.isHorizontallyScrollable());
                    assertWrapping(field);
                    final String invalid = value + " bad";
                    field.setText(invalid);
                    activity.findViewById(R.id.visit_open).performClick();
                    field.getText().replace(30, 35, segmented(65537));
                    assertEquals(invalid, field.getText().toString());
                    final TextView error = activity.findViewById(R.id.visit_url_error);
                    assertEquals(activity.getString(R.string.error_add_not_valid_url), error.getText().toString());
                    assertTrue(error.isShown());
                    assertNull(viewer.get());
                    field.selectAll();
                    final var uri = ClipData.newRawUri("fixture", Uri.parse(value));
                    assertNull(ViewCompat.performReceiveContent(field,
                            new ContentInfoCompat.Builder(uri, ContentInfoCompat.SOURCE_CLIPBOARD).build()));
                    assertEquals(value, field.getText().toString());
                });
                visit.recreate();
                visit.onActivity(activity -> {
                    final EditText field = activity.findViewById(R.id.visit_url);
                    assertEquals(value, field.getText().toString());
                    assertTrue(field.isHorizontallyScrollable());
                    activity.findViewById(R.id.visit_open).performClick();
                });
                assertNotNull(viewer.get());
                assertEquals(value, viewer.get().getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                assertFalse(viewer.get().getBooleanExtra(ExplicitVisitActivity.WITH_TOR, true));
            }
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }

    @Test public void homeUnbrokenMaximumThenOversizedEdits() {
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> {
                final EditText field = activity.findViewById(R.id.home_field);
                for (int units : new int[]{4999, 5000, 5001, 6026, 65536}) {
                    assertReplacement(field, exact(units));
                }
                field.setSelection(30, 35);
                field.getText().replace(30, 35, "123456");
                assertEquals(exact(65536), field.getText().toString());
                field.setText(exact(65537));
                assertEquals(exact(65536), field.getText().toString());
                assertEquals(30, field.getSelectionStart());
                assertEquals(35, field.getSelectionEnd());
            });
        }
    }

    @Test public void homeRefusesWholeOversizedReplacement() {
        try (final var home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> replacements(activity.findViewById(R.id.home_field)));
        }
    }

    @Test public void standaloneAndPrefilledVisitDispatchExactRecreatedDraft() {
        assertVisitDispatch(exact(6026));
    }

    @Test public void standaloneAndPrefilledVisitDispatchSegmentedMaximum() {
        assertVisitDispatch(segmented(65536));
    }

    private static void assertVisitDispatch(String expected) {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        final var dispatched = new AtomicReference<String>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!intent.hasExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW)) return null;
                dispatched.set(intent.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        instrumentation.addMonitor(monitor);
        try {
            for (final boolean prefilled : new boolean[]{false, true}) {
                dispatched.set(null);
                final var intent = prefilled
                        ? VisitActivity.intentForHomeDraft(context, exact(6026), R.id.visit_route_direct)
                        : new Intent(context, VisitActivity.class);
                try (final var visit = ActivityScenario.<VisitActivity>launch(intent)) {
                    visit.onActivity(activity -> {
                        final EditText field = activity.findViewById(R.id.visit_url);
                        assertEquals(prefilled ? exact(6026) : "", field.getText().toString());
                        if (expected.length() == 6026) replacements(field);
                        else assertReplacement(field, expected);
                    });
                    visit.recreate();
                    visit.onActivity(activity -> {
                        final EditText field = activity.findViewById(R.id.visit_url);
                        assertEquals(expected, field.getText().toString());
                        activity.findViewById(R.id.visit_open).performClick();
                    });
                    assertNotNull(dispatched.get());
                    assertEquals(expected, dispatched.get());
                }
            }
        } finally {
            instrumentation.removeMonitor(monitor);
        }
    }
}
