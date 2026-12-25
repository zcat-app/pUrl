package crypto.crab.app.purl.ui;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.junit.Assert.*;

import android.app.Instrumentation;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.view.ContentInfoCompat;
import androidx.core.view.ViewCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.atomic.AtomicInteger;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.addressbook.AddressBookDetailActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

@RunWith(AndroidJUnit4.class)
public final class NavigationDeviceTest {
    @Test public void disabledVisitAndGoRefuseSameInputsAndPreserveValidControls() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var opens = new AtomicInteger();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (!intent.hasExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW)) return null;
                opens.incrementAndGet();
                return new Instrumentation.ActivityResult(0, null);
            }
        };
        instrumentation.addMonitor(monitor);
        try (var scenario = ActivityScenario.launch(VisitActivity.class)) {
            scenario.onActivity(activity -> {
                EditText input = activity.findViewById(R.id.visit_url);
                TextView reason = activity.findViewById(R.id.visit_route_desc);
                var open = activity.findViewById(R.id.visit_open);
                for (String exact : new String[]{"https://example.org:0", "http://example.i2p:8080",
                        "http://Example.i2p/", "http://abc.b32.i2p/", "http://example.onion/", "https://example.org/ "}) {
                    input.setText(exact);
                    assertFalse(exact, open.isEnabled());
                    assertTrue(exact, reason.isShown());
                    assertEquals(activity.getString(OpeningPresentation.correction(exact)), reason.getText().toString());
                    open.performClick();
                    input.onEditorAction(EditorInfo.IME_ACTION_GO);
                    assertEquals(exact, input.getText().toString());
                    assertEquals(0, opens.get());
                }
                for (String valid : new String[]{"https://example.org:443", "http://example.i2p/"}) {
                    input.setText(valid);
                    assertTrue(valid, open.isEnabled());
                    assertEquals(0, opens.get());
                }
            });
        } finally { instrumentation.removeMonitor(monitor); }
    }

    @Test public void unsupportedPasteKeepsSelectionAndValidationThroughDismissal() {
        try (var home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> {
                final EditText field = activity.findViewById(R.id.home_field);
                final TextView error = activity.findViewById(R.id.home_route_error);
                final String original = "https://example.org:0";
                field.setText(original);
                field.setSelection(4, 8);
                final var clip = ClipData.newRawUri("fixture", Uri.parse("content://example.invalid/no-open"));
                assertNull(ViewCompat.performReceiveContent(field,
                        new ContentInfoCompat.Builder(clip, ContentInfoCompat.SOURCE_CLIPBOARD).build()));
                assertEquals(original, field.getText().toString());
                assertEquals(4, field.getSelectionStart());
                assertEquals(8, field.getSelectionEnd());
                assertTrue(activity.findViewById(R.id.url_edit_refusal).isShown());
                assertTrue(activity.findViewById(R.id.url_edit_dismiss).performClick());
                assertFalse(activity.findViewById(R.id.url_edit_refusal).isShown());
                assertEquals(activity.getString(R.string.visit_fix_port), error.getText().toString());
                assertTrue(error.isShown());
                field.setText("x".repeat(65537));
                assertTrue(activity.findViewById(R.id.url_edit_refusal).isShown());
                field.getText().append("1");
                assertFalse(activity.findViewById(R.id.url_edit_refusal).isShown());
                assertFalse(error.isShown());
            });
        }
    }

    @Test public void bookmarkKeepEditingThenRevertBackWithoutSaving() {
        try (var scenario = ActivityScenario.launch(AddressBookDetailActivity.class)) {
            scenario.onActivity(activity -> activity.<EditText>findViewById(R.id.add_name).setText("draft"));
            scenario.recreate();
            scenario.onActivity(activity -> activity.findViewById(R.id.back_arrow).performClick());
            onView(withId(android.R.id.button1)).inRoot(isDialog())
                    .check(androidx.test.espresso.assertion.ViewAssertions.matches(
                            androidx.test.espresso.matcher.ViewMatchers.withText(R.string.draft_keep_editing))).perform(click());
            scenario.onActivity(activity -> {
                EditText field = activity.findViewById(R.id.add_name);
                assertEquals("draft", field.getText().toString());
                field.setText("");
                activity.getOnBackPressedDispatcher().onBackPressed();
                assertTrue(activity.isFinishing());
            });
        }
    }

    @Test public void lateRouteCommitsUpdateHomeUnlessAnExplicitChoiceWins() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        boolean original = SharedPreferencesUtils.isAppUseTor(context);
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(context, false));
            try (var home = ActivityScenario.launch(MainActivity.class)) {
                home.onActivity(a -> a.<EditText>findViewById(R.id.home_field).setText("https://example.invalid/"));
                for (boolean old : new boolean[]{false, true}) {
                    for (boolean reject : new boolean[]{true, false}) {
                        DelayedSettings.change(home, MainActivity.class, reject, R.id.tor_switch);
                        boolean expected = reject ? old : !old;
                        assertEquals(expected, SharedPreferencesUtils.isAppUseTor(context));
                        home.onActivity(a -> assertTrue(a.<TextView>findViewById(R.id.home_visit).getText().toString()
                                .endsWith(a.getString(expected ? R.string.home_visit_via_tor : R.string.design_route_direct_short))));
                    }
                }
                home.onActivity(a -> {
                    assertTrue(a.findViewById(R.id.home_route_toggle).performClick());
                    assertTrue(a.findViewById(R.id.visit_route_direct).performClick());
                });
                DelayedSettings.change(home, MainActivity.class, false, R.id.tor_switch);
                assertTrue(SharedPreferencesUtils.isAppUseTor(context));
                home.onActivity(a -> {
                    assertTrue(a.<TextView>findViewById(R.id.home_visit).getText().toString()
                            .endsWith(a.getString(R.string.design_route_direct_short)));
                    assertTrue(a.findViewById(R.id.home_visit).performClick());
                });
                var visit = resumed(VisitActivity.class);
                InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                    try { assertTrue(visit.<com.google.android.material.button.MaterialButton>findViewById(R.id.visit_route_direct).isChecked()); }
                    finally { visit.finish(); }
                });
            }
        } finally { assertTrue(SharedPreferencesUtils.setAppUseTor(context, original)); }
    }

    @Test public void sameHomeResumesEditedDraftAndChangedInputCreatesAnother() {
        exerciseReentry(VisitActivity.class, R.id.home_visit, R.id.visit_url);
        exerciseReentry(PurlActivity.class, R.id.manual, R.id.base_url);
    }

    private static void exerciseReentry(Class<? extends AppearanceActivity> target, int button, int field) {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final String original = "https://example.invalid/original";
        final String edited = "https://example.invalid/edited";
        final String replacement = "https://example.invalid/replacement";
        try (var home = ActivityScenario.launch(MainActivity.class)) {
            final var children = new java.util.ArrayList<AppearanceActivity>();
            try {
                home.onActivity(activity -> {
                    activity.<EditText>findViewById(R.id.home_field).setText(original);
                    assertTrue(activity.findViewById(button).performClick());
                });
                final var first = resumed(target);
                children.add(first);
                instrumentation.runOnMainSync(() -> {
                    first.<EditText>findViewById(field).setText(edited);
                    first.startActivity(new Intent(first, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                });
                resumed(MainActivity.class);
                home.onActivity(activity -> assertTrue(activity.findViewById(button).performClick()));
                final var second = resumed(target);
                children.add(second);
                assertSame(first, second);
                instrumentation.runOnMainSync(() -> {
                    assertEquals(edited, second.<EditText>findViewById(field).getText().toString());
                    second.startActivity(new Intent(second, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                });
                resumed(MainActivity.class);
                home.onActivity(activity -> {
                    activity.<EditText>findViewById(R.id.home_field).setText(replacement);
                    assertTrue(activity.findViewById(button).performClick());
                });
                final var fresh = resumed(target);
                children.add(fresh);
                assertNotSame(first, fresh);
                instrumentation.runOnMainSync(() ->
                        assertEquals(replacement, fresh.<EditText>findViewById(field).getText().toString()));
            } finally {
                instrumentation.runOnMainSync(() -> {
                    for (var child : children) if (!child.isFinishing() && !child.isDestroyed()) child.finish();
                });
            }
        }
    }

    static AppearanceActivity resumed(Class<? extends AppearanceActivity> type) {
        return resumedAfter(type, null);
    }

    static AppearanceActivity resumedAfter(Class<? extends AppearanceActivity> type, AppearanceActivity prior) {
        final var active = new java.util.concurrent.atomic.AtomicReference<AppearanceActivity>();
        final long deadline = android.os.SystemClock.elapsedRealtime() + 5000;
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                for (var owner : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                    if (owner != prior && type.isInstance(owner) && owner.hasWindowFocus()) active.set(type.cast(owner));
                }
            });
            if (active.get() != null) return active.get();
            android.os.SystemClock.sleep(30);
        }
        throw new AssertionError("No resumed " + type.getSimpleName());
    }

    @Test public void confirmedLanguageChangeRefreshesRetainedEditorWithSelection() throws Exception {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final String original = SharedPreferencesUtils.getAppLanguage(context);
        final String next = original.equals("cs") ? "es" : "cs";
        final String url = "https://example.invalid/local";
        final Intent intent = new Intent(context, PurlActivity.class)
                .putExtra(crypto.crab.app.purl.utils.ViewUtils.URL_TYPED_ENTRY, url);
        try (var scenario = ActivityScenario.<PurlActivity>launch(intent)) {
            scenario.onActivity(activity -> {
                EditText field = activity.findViewById(R.id.base_url);
                field.setText(url + "?edited");
                field.setSelection(4, 8);
            });
            DelayedSettings.language(scenario, PurlActivity.class,
                    next.equals("cs") ? R.id.czech : R.id.spanish, next);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                assertEquals(next, activity.getResources().getConfiguration().getLocales().get(0).getLanguage());
                EditText field = activity.findViewById(R.id.base_url);
                assertEquals(url + "?edited", field.getText().toString());
                assertEquals(4, field.getSelectionStart());
                assertEquals(8, field.getSelectionEnd());
                assertTrue(activity.findViewById(R.id.action_undo).isEnabled());
                assertTrue(activity.findViewById(R.id.action_undo).performClick());
                assertEquals(url, field.getText().toString());
            });
        } finally { assertTrue(SharedPreferencesUtils.setAppLanguage(context, original)); }
    }

    @Test public void homeClearIconWipesDraftEmptyCleanStaysOnHomeAndCleaningClearReturnsHome() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var children = new java.util.ArrayList<AppearanceActivity>();
        try (var home = ActivityScenario.launch(MainActivity.class)) {
            home.onActivity(activity -> {
                final com.google.android.material.textfield.TextInputLayout box =
                        activity.findViewById(R.id.home_route_field_box);
                final EditText field = activity.findViewById(R.id.home_field);
                final android.widget.TextView refusal = activity.findViewById(R.id.url_edit_refusal);
                assertFalse("End clear icon hidden while Home field is empty", box.isEndIconVisible());
                // Tapping Clean on empty Home stays on Home with inline empty-input refusal.
                assertTrue(activity.findViewById(R.id.manual).performClick());
                assertEquals(android.view.View.VISIBLE, activity.findViewById(R.id.url_edit_message).getVisibility());
                assertEquals(activity.getString(R.string.design_entry_error_empty), refusal.getText().toString());
                field.setText("https://example.invalid/old?utm_source=1");
                assertEquals(android.view.View.GONE, activity.findViewById(R.id.url_edit_message).getVisibility());
                assertTrue("End clear icon visible once Home field has text", box.isEndIconVisible());
                assertEquals(activity.getString(R.string.home_clear_link), String.valueOf(box.getEndIconContentDescription()));
                // Home end clear icon wipes unfocused non-empty draft and hides itself.
                field.clearFocus();
                assertTrue("End clear icon stays visible on unfocused non-empty Home draft", box.isEndIconVisible());
                final android.view.View clearIcon = box.findViewById(com.google.android.material.R.id.text_input_end_icon);
                assertNotNull(clearIcon);
                assertTrue(clearIcon.performClick());
                assertEquals("", field.getText().toString());
                assertFalse("End clear icon hides after clearing Home draft", box.isEndIconVisible());
                assertTrue(activity.findViewById(R.id.manual).performClick());
                assertEquals(android.view.View.VISIBLE, activity.findViewById(R.id.url_edit_message).getVisibility());
                assertEquals(activity.getString(R.string.design_entry_error_empty), refusal.getText().toString());

                // Enter a link and open Cleaning from Home.
                field.setText("https://example.invalid/old?utm_source=1");
                assertTrue(activity.findViewById(R.id.manual).performClick());
            });
            final var editor = resumed(PurlActivity.class);
            children.add(editor);
            instrumentation.runOnMainSync(() -> {
                assertEquals("https://example.invalid/old", editor.<EditText>findViewById(R.id.base_url).getText().toString());
                assertTrue(editor.findViewById(R.id.clear_link).performClick());
            });
            // Confirming Clear on a Home-opened Cleaning screen returns straight to cleared Home.
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button1))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click());
            resumed(MainActivity.class);
            home.onActivity(activity -> {
                final com.google.android.material.textfield.TextInputLayout box =
                        activity.findViewById(R.id.home_route_field_box);
                final EditText field = activity.findViewById(R.id.home_field);
                assertEquals("", field.getText().toString());
                assertFalse("End clear icon hidden after Cleaning Clear returned to Home", box.isEndIconVisible());
                assertEquals(android.view.View.GONE, activity.findViewById(R.id.url_edit_message).getVisibility());
                assertTrue("Home-opened Cleaning finished after confirmed Clear", editor.isFinishing() || editor.isDestroyed());
                // Typing a new link and recreating Home must keep the new link (CLEAR_DRAFT was consumed).
                field.setText("https://example.invalid/fresh");
                // Spoofed external CLEAR_DRAFT intent without matching Home token must be ignored.
                activity.startActivity(new Intent(activity, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        .putExtra(MainActivity.HOME_CLEAR_TOKEN, "forged-token")
                        .putExtra(MainActivity.CLEAR_DRAFT, "https://example.invalid/fresh"));
            });
            home.recreate();
            home.onActivity(activity -> {
                final EditText field = activity.findViewById(R.id.home_field);
                assertEquals("https://example.invalid/fresh", field.getText().toString());
                // Open Cleaning for draft A, return to Home and replace with competing draft B, then Clear A: B must survive.
                assertTrue(activity.findViewById(R.id.manual).performClick());
            });
            final var oldEditor = resumed(PurlActivity.class);
            children.add(oldEditor);
            instrumentation.runOnMainSync(() -> oldEditor.startActivity(
                    new Intent(oldEditor, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
            resumed(MainActivity.class);
            home.onActivity(activity -> activity.<EditText>findViewById(R.id.home_field)
                    .setText("https://example.invalid/competing"));
            instrumentation.runOnMainSync(() -> oldEditor.startActivity(
                    new Intent(oldEditor, PurlActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
            resumed(PurlActivity.class);
            instrumentation.runOnMainSync(() -> assertTrue(oldEditor.findViewById(R.id.clear_link).performClick()));
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button1))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click());
            resumed(MainActivity.class);
            home.onActivity(activity -> assertEquals("Clearing an older link must not clobber a newer Home draft",
                    "https://example.invalid/competing",
                    activity.<EditText>findViewById(R.id.home_field).getText().toString()));
        } finally {
            instrumentation.runOnMainSync(() -> {
                for (var child : children) if (!child.isFinishing() && !child.isDestroyed()) child.finish();
            });
        }
    }
}
