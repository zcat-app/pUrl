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
        final var context = instrumentation.getTargetContext();
        final var previous = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : new crypto.crab.app.purl.utils.Appearance.Skin[]{
                    crypto.crab.app.purl.utils.Appearance.Skin.CLEAR,
                    crypto.crab.app.purl.utils.Appearance.Skin.ZORRO}) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, current -> current.select(skin)));
                final var children = new java.util.ArrayList<AppearanceActivity>();
                try (var home = ActivityScenario.launch(MainActivity.class)) {
                    final var homeRef = new java.util.concurrent.atomic.AtomicReference<MainActivity>();
                    final var noLaunch = instrumentation.addMonitor(PurlActivity.class.getName(), null, false);
                    try {
                        home.onActivity(activity -> {
                            assertEquals(skin, activity.presentation().skin());
                            homeRef.set(activity);
                            final com.google.android.material.textfield.TextInputLayout box =
                                    activity.findViewById(R.id.home_route_field_box);
                            final EditText field = activity.findViewById(R.id.home_field);
                            final TextView refusal = activity.findViewById(R.id.url_edit_refusal);
                            assertFalse("End clear icon hidden while Home field is empty", box.isEndIconVisible());
                            // Tapping Clean on genuinely empty Home stays on Home with inline refusal and zero launch.
                            assertTrue(activity.findViewById(R.id.manual).performClick());
                            assertEquals(android.view.View.VISIBLE, activity.findViewById(R.id.url_edit_message).getVisibility());
                            assertEquals(activity.getString(R.string.design_entry_error_empty), refusal.getText().toString());
                        });
                        assertNull(skin + " empty Home Clean must not launch PurlActivity",
                                instrumentation.waitForMonitorWithTimeout(noLaunch, 300));
                        home.onActivity(activity -> {
                            final com.google.android.material.textfield.TextInputLayout box =
                                    activity.findViewById(R.id.home_route_field_box);
                            final EditText field = activity.findViewById(R.id.home_field);
                            final TextView refusal = activity.findViewById(R.id.url_edit_refusal);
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
                        });
                        assertNull(skin + " cleared Home Clean must not launch PurlActivity",
                                instrumentation.waitForMonitorWithTimeout(noLaunch, 300));
                    } finally {
                        instrumentation.removeMonitor(noLaunch);
                    }

                    // Enter a link and open Cleaning from Home, then confirm Clear -> returns to the SAME Home cleared.
                    home.onActivity(activity -> {
                        activity.<EditText>findViewById(R.id.home_field).setText("https://example.invalid/old?utm_source=1");
                        assertTrue(activity.findViewById(R.id.manual).performClick());
                    });
                    final var editor = resumed(PurlActivity.class);
                    children.add(editor);
                    instrumentation.runOnMainSync(() -> {
                        assertEquals("https://example.invalid/old", editor.<EditText>findViewById(R.id.base_url).getText().toString());
                        assertTrue(editor.findViewById(R.id.clear_link).performClick());
                    });
                    onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                    final var returnedHome = resumed(MainActivity.class);
                    assertSame(skin + " Clear must return to the originating Home instance", homeRef.get(), returnedHome);
                    home.onActivity(activity -> {
                        final com.google.android.material.textfield.TextInputLayout box =
                                activity.findViewById(R.id.home_route_field_box);
                        final EditText field = activity.findViewById(R.id.home_field);
                        assertEquals("", field.getText().toString());
                        assertFalse("End clear icon hidden after Cleaning Clear returned to Home", box.isEndIconVisible());
                        assertEquals(android.view.View.GONE, activity.findViewById(R.id.url_edit_message).getVisibility());
                        assertTrue("Home-opened Cleaning finished after confirmed Clear", editor.isFinishing() || editor.isDestroyed());
                        field.setText("https://example.invalid/fresh");
                    });
                    home.recreate();
                    home.onActivity(activity -> {
                        homeRef.set(activity);
                        assertEquals("https://example.invalid/fresh",
                                activity.<EditText>findViewById(R.id.home_field).getText().toString());
                        // Open Cleaning for draft A, return to Home and re-enter via REORDER_TO_FRONT, then Clear -> same Home cleared.
                        assertTrue(activity.findViewById(R.id.manual).performClick());
                    });
                    final var reordered = resumed(PurlActivity.class);
                    children.add(reordered);
                    instrumentation.runOnMainSync(() -> reordered.startActivity(
                            new Intent(reordered, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
                    assertSame(homeRef.get(), resumed(MainActivity.class));
                    home.onActivity(activity -> assertTrue(activity.findViewById(R.id.manual).performClick()));
                    assertSame(reordered, resumed(PurlActivity.class));
                    instrumentation.runOnMainSync(() -> assertTrue(reordered.findViewById(R.id.clear_link).performClick()));
                    onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                    assertSame(skin + " Reordered Clear must return to the originating Home instance",
                            homeRef.get(), resumed(MainActivity.class));
                    home.onActivity(activity -> {
                        assertEquals("", activity.<EditText>findViewById(R.id.home_field).getText().toString());
                        // Competing draft in the SAME Home: open A, replace Home with B, bring A forward, Clear A -> B survives.
                        activity.<EditText>findViewById(R.id.home_field).setText("https://example.invalid/draft-a");
                        assertTrue(activity.findViewById(R.id.manual).performClick());
                    });
                    final var oldEditor = resumed(PurlActivity.class);
                    children.add(oldEditor);
                    instrumentation.runOnMainSync(() -> oldEditor.startActivity(
                            new Intent(oldEditor, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
                    assertSame(homeRef.get(), resumed(MainActivity.class));
                    home.onActivity(activity -> activity.<EditText>findViewById(R.id.home_field)
                            .setText("https://example.invalid/competing"));
                    instrumentation.runOnMainSync(() -> oldEditor.startActivity(
                            new Intent(oldEditor, PurlActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
                    resumed(PurlActivity.class);
                    instrumentation.runOnMainSync(() -> assertTrue(oldEditor.findViewById(R.id.clear_link).performClick()));
                    onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
                    assertSame(homeRef.get(), resumed(MainActivity.class));
                    home.onActivity(activity -> assertEquals("Clearing an older link must not clobber a newer Home draft",
                            "https://example.invalid/competing",
                            activity.<EditText>findViewById(R.id.home_field).getText().toString()));
                } finally {
                    instrumentation.runOnMainSync(() -> {
                        for (var child : children) if (!child.isFinishing() && !child.isDestroyed()) child.finish();
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
        }
    }

    @Test public void homeClearRejectsForgedOriginHandlesTwoHomesDestroyedHomeAndAbsentHome() {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var context = instrumentation.getTargetContext();
        final var children = new java.util.ArrayList<AppearanceActivity>();

        // 1. Forged external launch supplying Home extras must stay standalone in empty entry with zero Home launch.
        final var homeMonitor = instrumentation.addMonitor(MainActivity.class.getName(), null, false);
        try (var forged = ActivityScenario.<PurlActivity>launch(new Intent(context, PurlActivity.class)
                .putExtra(crypto.crab.app.purl.utils.ViewUtils.URL_TYPED_ENTRY, "https://example.invalid/forged?utm=1")
                .putExtra(MainActivity.HOME_ENTRY, "forged-entry")
                .putExtra(MainActivity.HOME_CLEAR_TOKEN, "forged-token"))) {
            forged.onActivity(activity -> {
                assertEquals("https://example.invalid/forged",
                        activity.<EditText>findViewById(R.id.base_url).getText().toString());
                assertTrue(activity.findViewById(R.id.clear_link).performClick());
            });
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            assertNull("Forged external launch must not open MainActivity on Clear",
                    instrumentation.waitForMonitorWithTimeout(homeMonitor, 300));
            forged.onActivity(activity -> {
                assertFalse("Forged external launch must not finish", activity.isFinishing());
                assertEquals(android.view.View.VISIBLE, activity.findViewById(R.id.clean_entry_panel).getVisibility());
                assertEquals("", activity.<EditText>findViewById(R.id.original_url).getText().toString());
            });
        } finally {
            instrumentation.removeMonitor(homeMonitor);
        }

        // 2. Two distinct Home owners in one task: Clear preserves Home B and clears originating Home A via ActivityResult.
        try (var homeScenario = ActivityScenario.launch(MainActivity.class)) {
            final var homeARef = new java.util.concurrent.atomic.AtomicReference<MainActivity>();
            homeScenario.onActivity(homeA -> {
                homeARef.set(homeA);
                homeA.<EditText>findViewById(R.id.home_field).setText("https://example.invalid/home-a?utm=1");
                assertTrue(homeA.findViewById(R.id.manual).performClick());
            });
            final var editorA = resumed(PurlActivity.class);
            children.add(editorA);
            instrumentation.runOnMainSync(() -> editorA.startActivity(new Intent(editorA, MainActivity.class)));
            final var homeB = (MainActivity) resumedAfter(MainActivity.class, homeARef.get());
            children.add(homeB);
            assertNotSame("Second Home owner must be a distinct instance", homeARef.get(), homeB);
            instrumentation.runOnMainSync(() -> {
                homeB.<EditText>findViewById(R.id.home_field).setText("https://example.invalid/home-b");
                homeB.startActivity(new Intent(homeB, PurlActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            });
            assertSame(editorA, resumed(PurlActivity.class));
            instrumentation.runOnMainSync(() -> assertTrue(editorA.findViewById(R.id.clear_link).performClick()));
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            // Existing Back order resumes Home B with Home B's draft untouched; finishing Home B delivers RESULT_OK to Home A.
            assertSame("Back order resumes Home B directly beneath Editor A", homeB, resumed(MainActivity.class));
            instrumentation.runOnMainSync(() -> {
                assertEquals("Home B draft must remain untouched",
                        "https://example.invalid/home-b",
                        homeB.<EditText>findViewById(R.id.home_field).getText().toString());
                homeB.finish();
            });
            assertSame("Finishing Home B resumes originating Home A", homeARef.get(), resumed(MainActivity.class));
            instrumentation.runOnMainSync(() -> assertEquals("Originating Home A must clear its discarded link",
                    "", homeARef.get().<EditText>findViewById(R.id.home_field).getText().toString()));

            // 3. Originating Home recreated while editor is open -> recreated Home restores clearToken/registry and clears its draft.
            final var recreatedPrior = new java.util.concurrent.atomic.AtomicReference<MainActivity>();
            instrumentation.runOnMainSync(() -> {
                final var homeA = homeARef.get();
                recreatedPrior.set(homeA);
                homeA.<EditText>findViewById(R.id.home_field).setText("https://example.invalid/restored?utm=1");
                assertTrue(homeA.findViewById(R.id.manual).performClick());
            });
            final var editorR = resumed(PurlActivity.class);
            children.add(editorR);
            instrumentation.runOnMainSync(() -> recreatedPrior.get().recreate());
            instrumentation.runOnMainSync(() -> assertTrue(editorR.findViewById(R.id.clear_link).performClick()));
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            final var recreatedHome = (MainActivity) resumedAfter(MainActivity.class, recreatedPrior.get());
            assertNotSame("Originating Home was recreated before Clear delivered", recreatedPrior.get(), recreatedHome);
            awaitCondition("Prior Home instance destroyed by recreation", () -> recreatedPrior.get().isDestroyed());
            instrumentation.runOnMainSync(() -> {
                assertEquals("Recreated originating Home must clear its restored draft",
                        "", recreatedHome.<EditText>findViewById(R.id.home_field).getText().toString());
                homeARef.set(recreatedHome);
            });

            // 4. Absent originating Home (finished while editor stays alive) -> Clear stays on editor in standalone empty entry.
            instrumentation.runOnMainSync(() -> {
                final var homeNow = homeARef.get();
                homeNow.<EditText>findViewById(R.id.home_field).setText("https://example.invalid/orphan?utm=1");
                assertTrue(homeNow.findViewById(R.id.manual).performClick());
            });
            final var orphanEditor = resumed(PurlActivity.class);
            children.add(orphanEditor);
            instrumentation.runOnMainSync(() -> homeARef.get().finish());
            awaitCondition("Originating Home finished before Clear", () -> homeARef.get().isDestroyed());
            instrumentation.runOnMainSync(() -> assertTrue(orphanEditor.findViewById(R.id.clear_link).performClick()));
            onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(click());
            awaitCondition("Orphaned editor stays in standalone empty entry after Clear", () -> {
                final var ok = new java.util.concurrent.atomic.AtomicBoolean();
                instrumentation.runOnMainSync(() -> ok.set(!orphanEditor.isFinishing()
                        && orphanEditor.findViewById(R.id.clean_entry_panel) != null
                        && orphanEditor.findViewById(R.id.clean_entry_panel).getVisibility() == android.view.View.VISIBLE
                        && "".equals(orphanEditor.<EditText>findViewById(R.id.original_url).getText().toString())));
                return ok.get();
            });
        } finally {
            instrumentation.runOnMainSync(() -> {
                for (var child : children) if (!child.isFinishing() && !child.isDestroyed()) child.finish();
            });
        }
    }

    private static void awaitCondition(String message, java.util.function.BooleanSupplier check) {
        final long deadline = android.os.SystemClock.elapsedRealtime() + 5000;
        while (android.os.SystemClock.elapsedRealtime() < deadline) {
            if (check.getAsBoolean()) return;
            android.os.SystemClock.sleep(30);
        }
        fail(message);
    }
}
