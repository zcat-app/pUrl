package crypto.crab.app.purl.ui;

import static org.junit.Assert.*;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;
import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.os.SystemClock;
import android.os.Build;
import android.util.Log;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.BooleanSupplier;
import crypto.crab.app.purl.BoundedActivityAction;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Real cleaner controls, service nodes, input and rendered layout; no destination is fetched. */
@RunWith(AndroidJUnit4.class)
public class CleaningAccessibilityTest {
    private static final String BASE = "https://www.novinky.cz/p";
    private static final String SOURCE = BASE + "?a=1&a=1&=blank&flag&empty=&raw=%2f%2B"
            + "&long_parameter_name_abcdefghijklmnopqrstuvwxyz=long_value_abcdefghijklmnopqrstuvwxyz_0123456789"
            + "#same=query&a=1";
    private static final String[] KEYS = {"a", "a", "", "flag", "empty", "raw",
            "long_parameter_name_abcdefghijklmnopqrstuvwxyz", "same", "a"};
    private static final String[] VALUES = {"1", "1", "blank", null, "", "%2f%2B",
            "long_value_abcdefghijklmnopqrstuvwxyz_0123456789", "query", "1"};
    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final Context context = instrumentation.getTargetContext();
    private final UiAutomation automation = instrumentation.getUiAutomation();

    @Test public void localizedControlsExposeLabelsStatesAndRealTargetsInBothModes() {
        final var previousLanguage = SharedPreferencesUtils.getAppLanguage(context);
        final var previousLocale = Locale.getDefault();
        final var previousServiceInfo = automation.getServiceInfo();
        final var serviceInfo = automation.getServiceInfo();
        serviceInfo.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        automation.setServiceInfo(serviceInfo);
        try {
            for (final var language : new String[]{"en", "cs", "es", "ru"}) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
                for (final boolean external : new boolean[]{false, true}) {
                    try (final var scenario = launch(external);
                         final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                        awaitReady(scenario);
                        showOriginalEditor(scenario);
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            assertTrue(activity.findViewById(R.id.base_url).isEnabled());
                            assertTrue(activity.findViewById(R.id.original_url).isEnabled());
                            assertEquals(View.VISIBLE, activity.findViewById(R.id.action_refresh).getVisibility());
                            assertEquals(R.id.original_url, activity.findViewById(R.id.cleaning_source_label).getLabelFor());
                            assertEquals(R.id.base_url, activity.findViewById(R.id.cleaning_output_label).getLabelFor());
                        });
                        labeledField(scenario, R.id.original_url, R.id.cleaning_source_label);
                        labeledField(scenario, R.id.base_url, R.id.cleaning_output_label);
                        if (read(scenario, activity -> activity.findViewById(R.id.back_arrow) != null))
                            namedTarget(scenario, R.id.back_arrow, R.string.back);
                        else namedTarget(scenario, R.id.design_settings, R.string.purl_settings);
                        namedTarget(scenario, R.id.action_info, R.string.purl_guide);
                        if (read(scenario, activity -> activity.findViewById(R.id.editor_route) != null))
                            namedTarget(scenario, R.id.editor_route, read(scenario, activity -> activity.getString(
                                    R.string.design_route_label, ((TextView) activity.findViewById(R.id.editor_route)).getText())));
                        namedTarget(scenario, R.id.action_refresh, R.string.cleaning_reset_defaults);
                        for (int index = 0; index < 9; index++) {
                            final int occurrence = index;
                            prepareRow(scenario, occurrence);
                            reveal(scenario, activity -> parameterAction(activity, occurrence));
                            final var expected = read(scenario, activity -> parameterAction(activity, occurrence).getContentDescription().toString());
                            try (final var target = new NodeHandle(node(expected, false))) {
                                assertTrue(target.node.isClickable()); assertTrue(target.node.isEnabled());
                                assertEquals(read(scenario, activity -> activity.getString(R.string.cleaning_dropped)),
                                        String.valueOf(AccessibilityNodeInfoCompat.wrap(target.node).getStateDescription()));
                            }
                            BoundedActivityAction.onActivity(scenario, activity -> {
                                final var action = parameterAction(activity, occurrence); assertTarget(activity, action);
                                noIntersection(row(activity, occurrence).findViewById(R.id.cleaning_parameter_label), action);
                                final var location = activity.getString(occurrence >= 7 ? R.string.cleaning_fragment : R.string.cleaning_query);
                                final var key = KEYS[occurrence];
                                final var name = key.isEmpty() ? activity.getString(R.string.cleaning_empty_name) : key;
                                assertEquals(activity.getString(R.string.cleaning_keep_parameter, occurrence + 1, 9, location, name), expected);
                                // Both skins display one code line; its accessible name still distinguishes
                                // a valueless flag, an empty value, and the complete unchanged raw value.
                                final TextView code = row(activity, occurrence).findViewById(R.id.parameter_name);
                                final String value = VALUES[occurrence];
                                assertEquals(key + (value == null ? "" : " = " + value), code.getText().toString());
                                final String spokenValue = value == null ? activity.getString(R.string.cleaning_flag_value)
                                        : value.isEmpty() ? activity.getString(R.string.cleaning_empty_value) : value;
                                assertEquals(activity.getString(R.string.cleaning_parameter_name, name) + ". "
                                        + activity.getString(R.string.cleaning_parameter_value, spokenValue), code.getContentDescription());
                            });
                        }
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            assertEquals(BASE, output(activity));
                            assertEquals(SOURCE, ((EditText) activity.findViewById(R.id.original_url)).getText().toString());
                        });
                    }
                }
            }
        } finally {
            SharedPreferencesUtils.setAppLanguage(context, previousLanguage); Locale.setDefault(previousLocale);
            automation.setServiceInfo(previousServiceInfo);
        }
    }

    @Test public void realTouchKeyboardAndNodeActionsKeepOccurrenceIdentity() {
        try (final var scenario = launch(true);
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitReady(scenario);
            // Explicit setup for the state/node assertions below; geometry reads remain passive.
            prepareRow(scenario, 8);
            final int firstId = read(scenario, activity -> parameterAction(activity, 0).getId());
            touch(scenario, activity -> parameterAction(activity, 0), true);
            awaitOutput(scenario, BASE + "?a=1"); assertSelections(scenario, true, false, false);
            touch(scenario, activity -> parameterAction(activity, 1), true);
            awaitOutput(scenario, BASE + "?a=1&a=1"); assertSelections(scenario, true, true, false);
            reveal(scenario, activity -> parameterAction(activity, 0));
            // Hardware navigation leaves touch mode; action controls should not consume a tap to take focus.
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
            await(() -> read(scenario, activity -> !parameterAction(activity, 0).isInTouchMode()), "Hardware keyboard mode");
            BoundedActivityAction.onActivity(scenario, activity -> assertTrue(parameterAction(activity, 0).requestFocus()));
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
            awaitOutput(scenario, BASE + "?a=1"); assertSelections(scenario, false, true, false);
            BoundedActivityAction.onActivity(scenario, activity -> {
                assertEquals(firstId, parameterAction(activity, 0).getId());
                assertTrue(parameterAction(activity, 0).isFocused());
            });
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
            awaitOutput(scenario, BASE + "?a=1&a=1");
            assertTrue(read(scenario, activity -> parameterAction(activity, 0).isFocused()));
            // Why is now its own designed action, so keyboard traversal may visit it
            // between occurrence toggles. Still require real bounded TAB navigation.
            for (int tabs = 0; tabs < 8 && !read(scenario, activity -> parameterAction(activity, 1).isFocused()); tabs++)
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB);
            await(() -> read(scenario, activity -> parameterAction(activity, 1).isFocused()), "TAB reached next occurrence through the designed actions");
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
            awaitOutput(scenario, BASE + "?a=1"); assertSelections(scenario, true, false, false);
            reveal(scenario, activity -> parameterAction(activity, 8));
            final var label = read(scenario, activity -> parameterAction(activity, 8).getContentDescription().toString());
            try (final var target = new NodeHandle(node(label, true))) {
                assertTrue(target.node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                awaitOutput(scenario, BASE + "?a=1#a=1"); assertSelections(scenario, true, false, true);
                assertTrue("Same node survives selection", target.node.refresh());
                assertEquals(read(scenario, activity -> parameterAction(activity, 8).getContentDescription()), target.node.getContentDescription());
                assertEquals(read(scenario, activity -> activity.getString(R.string.cleaning_kept)),
                        String.valueOf(AccessibilityNodeInfoCompat.wrap(target.node).getStateDescription()));
                assertTrue(target.node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                awaitOutput(scenario, BASE + "?a=1"); assertSelections(scenario, true, false, false);
            }
            reveal(scenario, activity -> activity.findViewById(R.id.action_refresh));
            final var reset = read(scenario, activity -> activity.getString(R.string.cleaning_reset_defaults));
            try (final var target = new NodeHandle(node(reset, true))) { assertTrue(target.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)); }
            awaitOutput(scenario, BASE); assertSelections(scenario, false, false, false);
        }

        // Block explicit launches before viewer, chooser or Guide work. No network/message is sent.
        final var captured = new AtomicReference<Intent>();
        final var monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(final Intent intent) {
                final var component = intent.getComponent();
                if (Intent.ACTION_CHOOSER.equals(intent.getAction()) || component != null
                        && (WebActivity.class.getName().equals(component.getClassName())
                        || crypto.crab.app.purl.ui.web.ExplicitVisitActivity.class.getName().equals(component.getClassName())
                        || UserGuideActivity.class.getName().equals(component.getClassName()))) {
                    captured.set(new Intent(intent)); return new Instrumentation.ActivityResult(0, null);
                }
                return null;
            }
        };
        instrumentation.addMonitor(monitor);
        try (final var scenario = launch(false);
             final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
            awaitReady(scenario);
            touch(scenario, activity -> activity.findViewById(R.id.action_info), true);
            await(() -> captured.get() != null, "Guide explicit intent");
            assertEquals(UserGuideActivity.class.getName(), captured.getAndSet(null).getComponent().getClassName());
            touch(scenario, activity -> activity.findViewById(R.id.action_detail), false);
            prepareRow(scenario, 0);
            touch(scenario, activity -> parameterAction(activity, 0), true); awaitOutput(scenario, BASE + "?a=1");
            touch(scenario, activity -> activity.findViewById(R.id.action_preview), false);
            if (read(scenario, activity -> activity.presentation().skin() == crypto.crab.app.purl.utils.Appearance.Skin.ZORRO
                    && activity.getResources().getConfiguration().screenWidthDp < 600)) {
                // The designed next-visit sheet needs a separate explicit confirmation; creating
                // or inspecting the sheet is not permission to launch a viewer.
                try (final var target = new NodeHandle(node(context.getResources().getResourceName(R.id.route_sheet_confirm), true))) {
                    assertTrue(target.node.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                }
            }
            await(() -> captured.get() != null, "Preview explicit intent");
            assertEquals(BASE + "?a=1", captured.getAndSet(null).getStringExtra(URL_TO_LOAD_IN_WEBVIEW));
            touch(scenario, activity -> activity.findViewById(R.id.action_share), false);
            await(() -> captured.get() != null, "Share explicit chooser");
            final Intent send = captured.get().getParcelableExtra(Intent.EXTRA_INTENT);
            assertNotNull(send); assertEquals(Intent.ACTION_SEND, send.getAction());
            assertEquals(BASE + "?a=1", send.getStringExtra(Intent.EXTRA_TEXT));
        } finally { instrumentation.removeMonitor(monitor); }
    }

    /** Root repeats this same test under font/window profiles; it does not alter device settings. */
    @Test public void layoutAndImeKeepLocalizedActionsAndLastOccurrenceReachable() {
        final var previousLanguage = SharedPreferencesUtils.getAppLanguage(context);
        final var previousLocale = Locale.getDefault();
        try {
            for (final var language : new String[]{"en", "cs", "es", "ru"}) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
                for (final boolean external : new boolean[]{false, true}) {
                    try (final var scenario = launch(external);
                         final var cleanup = BoundedActivityAction.finishBeforeClose(scenario)) {
                        awaitReady(scenario);
                        if (!external) showOriginalEditor(scenario);
                        // Initial window layout/hide requests must settle before a new
                        // editor's one explicit IME show. This is not a retry loop.
                        awaitGeometrySettled(scenario, null, "before editor IME focus");
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            final var config = activity.getResources().getConfiguration();
                            Log.i("P038Cleaner", "layout " + language + " external=" + external + " font="
                                    + config.fontScale + " width=" + config.screenWidthDp + " height=" + config.screenHeightDp
                                    + " smallest=" + config.smallestScreenWidthDp + " orientation=" + config.orientation);
                            noIntersection(activity.findViewById(R.id.cleaning_actions_label), activity.findViewById(R.id.action_detail));
                            if (!external) noIntersection(activity.findViewById(R.id.cleaning_source_label), activity.findViewById(R.id.original_edit));
                            for (int id : new int[]{R.id.cleaning_source_label, R.id.cleaning_output_label,
                                    R.id.cleaning_actions_label, R.id.action_detail,
                                    R.id.action_preview, R.id.action_share}) assertTextFits(activity.findViewById(id));
                            final EditText field = activity.findViewById(external ? R.id.base_url : R.id.original_url);
                            assertTrue(field.requestFocus());
                        });
                        await(() -> read(scenario, activity -> {
                            final EditText field = activity.findViewById(external ? R.id.base_url : R.id.original_url);
                            return activity.hasWindowFocus() && field.isFocused()
                                    && ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE)).isActive(field);
                        }), "Focused editor is served by IME");
                        final var imeFacts = new AtomicReference<String>();
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            final EditText field = activity.findViewById(external ? R.id.base_url : R.id.original_url);
                            final var imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                            final boolean requested = imm.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
                            final String facts = "showAccepted=" + requested + " served=" + imm.isActive(field)
                                    + " focused=" + field.isFocused() + " " + geometryFacts(activity, field);
                            imeFacts.set(facts); Log.i("P038Ime", facts);
                        });
                        await(() -> read(scenario, activity -> {
                            final EditText field = activity.findViewById(external ? R.id.base_url : R.id.original_url);
                            final var imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                            imeFacts.set("served=" + imm.isActive(field) + " focused=" + field.isFocused()
                                    + " " + geometryFacts(activity, field));
                            return androidx.core.view.ViewCompat.getRootWindowInsets(activity.findViewById(R.id.cleaning_root))
                                    .isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
                        }), "IME visible after single show; initial=" + imeFacts.get());
                        // Use the outer-scroll margin, avoiding the two independent URL viewports.
                        for (int swipe = 0; swipe < 40 && !read(scenario, activity -> fullyVisible(activity, parameterAction(activity, 8))); swipe++) {
                            dragOuterToward(scenario, activity -> parameterAction(activity, 8));
                        }
                        BoundedActivityAction.onActivity(scenario, activity -> {
                            assertTrue("IME remains visible after genuine target drags", androidx.core.view.ViewCompat.getRootWindowInsets(
                                    activity.findViewById(R.id.cleaning_root)).isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()));
                            assertTarget(activity, parameterAction(activity, 8));
                        });
                        reveal(scenario, activity -> row(activity, 8).findViewById(R.id.parameter_name));
                        assertTrue(read(scenario, activity -> fullyVisible(activity, row(activity, 8).findViewById(R.id.parameter_name))));
                        for (final int id : new int[]{R.id.action_detail, R.id.action_preview, R.id.action_share}) {
                            reveal(scenario, activity -> activity.findViewById(id));
                            BoundedActivityAction.onActivity(scenario, activity -> {
                                assertTarget(activity, activity.findViewById(id)); assertTextFits(activity.findViewById(id));
                            });
                        }
                        BoundedActivityAction.onActivity(scenario, activity ->
                                ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE))
                                        .hideSoftInputFromWindow(activity.getWindow().getDecorView().getWindowToken(), 0));
                    }
                }
            }
        } finally { SharedPreferencesUtils.setAppLanguage(context, previousLanguage); Locale.setDefault(previousLocale); }
    }

    private ActivityScenario<PurlActivity> launch(final boolean external) {
        final var intent = new Intent(context, PurlActivity.class); if (external) intent.putExtra(URL_TO_PROCESS, SOURCE);
        final var scenario = ActivityScenario.<PurlActivity>launch(intent);
        if (!external) BoundedActivityAction.onActivity(scenario, activity -> {
            ((EditText) activity.findViewById(R.id.original_url)).setText(SOURCE);
            activity.findViewById(R.id.entry_check).performClick();   // leave the designed empty-entry state, as a user does
            activity.findViewById(R.id.action_detail).performClick(); // fixture setup
        });
        return scenario;
    }
    private void showOriginalEditor(final ActivityScenario<PurlActivity> scenario) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            if (activity.findViewById(R.id.original_source).getVisibility() != View.VISIBLE)
                assertTrue(activity.findViewById(R.id.original_toggle).performClick());
            if (activity.findViewById(R.id.original_url).getVisibility() != View.VISIBLE)
                assertTrue(activity.findViewById(R.id.original_edit).performClick());
            assertEquals(View.VISIBLE, activity.findViewById(R.id.original_url).getVisibility());
            ((InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(activity.getWindow().getDecorView().getWindowToken(), 0);
        });
    }
    private void labeledField(final ActivityScenario<PurlActivity> scenario, final int field, final int label) {
        reveal(scenario, activity -> activity.findViewById(field));
        final var name = context.getResources().getResourceName(field);
        try (final var handle = new NodeHandle(node(name, false))) {
            final var actual = handle.node.getLabeledBy(); assertNotNull("Field has a real node label", actual);
            try { assertEquals(context.getResources().getResourceName(label), actual.getViewIdResourceName());
                assertEquals(read(scenario, activity -> ((TextView) activity.findViewById(label)).getText().toString()), String.valueOf(actual.getText())); }
            finally { actual.recycle(); }
        }
    }
    private void namedTarget(final ActivityScenario<PurlActivity> scenario, final int id, final int label) {
        namedTarget(scenario, id, read(scenario, activity -> activity.getString(label)));
    }
    private void namedTarget(final ActivityScenario<PurlActivity> scenario, final int id, final String expected) {
        reveal(scenario, activity -> activity.findViewById(id));
        try (final var handle = new NodeHandle(node(expected, true))) {
            assertEquals(expected, String.valueOf(handle.node.getContentDescription()));
        }
        BoundedActivityAction.onActivity(scenario, activity -> assertTarget(activity, activity.findViewById(id)));
    }
    private void touch(final ActivityScenario<PurlActivity> scenario, final Function<PurlActivity, View> target, final boolean outer) {
        reveal(scenario, target);
        final var point = read(scenario, activity -> {
            final var view = target.apply(activity); assertTarget(activity, view); final var bounds = global(view);
            final int inset = Math.max(2, Math.round(2 * activity.getResources().getDisplayMetrics().density));
            return new int[]{outer ? bounds.left + inset : bounds.centerX(), outer ? bounds.top + inset : bounds.centerY()};
        });
        final long down = SystemClock.uptimeMillis();
        BoundedActivityAction.onActivity(scenario, activity -> {
            final var view = target.apply(activity);
            touchFacts(activity, view, "planned", point, down);
            // Observe real dispatch without consuming, changing coordinates, or synthesizing a click.
            view.setOnTouchListener((actual, event) -> {
                Log.i("P038Touch", "received action=" + event.getActionMasked() + " down=" + event.getDownTime()
                        + " event=" + event.getEventTime() + " local=" + event.getX() + "," + event.getY()
                        + " raw=" + event.getRawX() + "," + event.getRawY() + " focused=" + actual.isFocused()
                        + " pressed=" + actual.isPressed() + " output=" + output(activity));
                return false;
            });
        });
        try {
            inject(down, MotionEvent.ACTION_DOWN, point[0], point[1]);
            inject(down, MotionEvent.ACTION_UP, point[0], point[1]);
            BoundedActivityAction.onActivity(scenario, activity -> touchFacts(activity, target.apply(activity), "after-up", point, down));
        } finally {
            BoundedActivityAction.onActivity(scenario, activity -> target.apply(activity).setOnTouchListener(null));
        }
    }

    private static void touchFacts(final PurlActivity activity, final View view, final String stage,
                                   final int[] point, final long down) {
        final var visible = new Rect(); final boolean hasVisible = view.getGlobalVisibleRect(visible);
        final var frame = new Rect(); activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
        final var bounds = global(view);
        final var ancestors = new StringBuilder();
        android.view.ViewParent parent = view.getParent();
        for (int depth = 0; parent instanceof View && depth < 16; depth++) {
            final var ancestor = (View) parent;
            ancestors.append(ancestor.getClass().getSimpleName()).append(':').append(global(ancestor))
                    .append(" scroll=").append(ancestor.getScrollX()).append(',').append(ancestor.getScrollY());
            if (ancestor instanceof ViewGroup) ancestors.append(" clip=").append(((ViewGroup) ancestor).getClipChildren());
            ancestors.append("; "); parent = ancestor.getParent();
        }
        Log.i("P038Touch", stage + " id=" + view.getId() + " point=" + point[0] + "," + point[1]
                + " local=" + (point[0] - bounds.left) + "," + (point[1] - bounds.top) + " down=" + down
                + " now=" + SystemClock.uptimeMillis() + " global=" + bounds + " visible=" + hasVisible + ":" + visible
                + " frame=" + frame + " windowFocus=" + activity.hasWindowFocus() + " focus=" + view.isFocused()
                + " focusableInTouchMode=" + view.isFocusableInTouchMode() + " inTouchMode=" + view.isInTouchMode()
                + " output=" + output(activity) + " ancestors=" + ancestors);
    }
    private void dragOuterToward(final ActivityScenario<PurlActivity> scenario,
                                 final Function<PurlActivity, View> target) {
        awaitGeometrySettled(scenario, target, "before real target drag");
        final var before = read(scenario, activity -> geometryFacts(activity, target.apply(activity)));
        final float[] plan = read(scenario, activity -> {
            final android.widget.ScrollView scroll = activity.findViewById(R.id.cleaning_scroll);
            final View view = target.apply(activity);
            final var bounds = new Rect(); final var frame = new Rect();
            activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
            assertTrue("Outer scroll has a visible viewport: " + before, scroll.getGlobalVisibleRect(bounds) && bounds.intersect(frame));
            if (view != null) assertTrue("Viewport can expose the whole target: " + before, bounds.height() >= view.getHeight());
            // The only caller seeks the final occurrence. Until native scrolling materializes it,
            // advance toward the end; never manufacture a target from an observation.
            final float offset = view == null ? bounds.height() : global(view).exactCenterY() - bounds.exactCenterY();
            final int margin = Math.max(4, Math.min(20, bounds.height() / 8));
            final float travel = Math.min(Math.abs(offset), bounds.height() - 2 * margin);
            assertTrue("Measured target drag has positive travel: " + before, travel > 0);
            final float start = offset > 0 ? bounds.bottom - margin : bounds.top + margin;
            return new float[]{bounds.left + 2, start, start - Math.copySign(travel, offset),
                    scroll.getScrollY(), offset > 0 ? 1 : -1};
        });
        Log.i("P038Gesture", "target drag point=" + plan[0] + " start=" + plan[1] + " end=" + plan[2] + " before " + before);
        final long down = SystemClock.uptimeMillis();
        inject(down, MotionEvent.ACTION_DOWN, plan[0], plan[1]);
        for (int step = 1; step <= 12; step++) {
            SystemClock.sleep(25); inject(down, MotionEvent.ACTION_MOVE, plan[0], plan[1] + (plan[2] - plan[1]) * step / 12);
        }
        // Pause with the finger down before release; this positions rather than flings.
        for (int sample = 0; sample < 8; sample++) {
            SystemClock.sleep(25); inject(down, MotionEvent.ACTION_MOVE, plan[0], plan[2]);
        }
        inject(down, MotionEvent.ACTION_UP, plan[0], plan[2]);
        awaitGeometrySettled(scenario, target, "after real target drag");
        final var after = read(scenario, activity -> geometryFacts(activity, target.apply(activity)));
        final int scrollY = read(scenario, activity -> ((android.widget.ScrollView) activity.findViewById(R.id.cleaning_scroll)).getScrollY());
        Log.i("P038Gesture", "target drag after " + after);
        assertTrue("Genuine target drag progressed in measured direction; before " + before + " after " + after,
                (scrollY - plan[3]) * plan[4] > 0);
    }
    private void inject(final long down, final int action, final float x, final float y) {
        final var event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try {
            final boolean accepted = automation.injectInputEvent(event, true);
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP)
                Log.i("P038Touch", "injected action=" + action + " down=" + down + " event=" + event.getEventTime()
                        + " point=" + x + "," + y + " accepted=" + accepted);
            assertTrue(accepted);
        } finally { event.recycle(); }
    }
    private static void prepareRow(final ActivityScenario<PurlActivity> scenario, final int index) {
        BoundedActivityAction.onActivity(scenario, activity -> CleaningTestRows.prepare(activity, index));
    }
    private void reveal(final ActivityScenario<PurlActivity> scenario, final Function<PurlActivity, View> target) {
        awaitGeometrySettled(scenario, null, "before rectangle request");
        BoundedActivityAction.onActivity(scenario, activity -> { final var view = target.apply(activity);
            view.requestRectangleOnScreen(new Rect(0, 0, view.getWidth(), view.getHeight()), true); });
        // One request only. Stable off-screen geometry still fails the unchanged visibility assertion.
        awaitGeometrySettled(scenario, target, "after rectangle request");
    }

    private static void awaitGeometrySettled(final ActivityScenario<PurlActivity> scenario,
                                             final Function<PurlActivity, View> target,
                                             final String phase) {
        final var settled = new CountDownLatch(1);
        final var cancelled = new AtomicBoolean();
        final var sample = new AtomicReference<Runnable>();
        final var sampledRoot = new AtomicReference<View>();
        final var last = new AtomicReference<String>("No animation-frame observation");
        BoundedActivityAction.onActivity(scenario, activity -> {
            final View root = activity.findViewById(R.id.cleaning_root);
            sampledRoot.set(root);
            final Runnable observer = new Runnable() {
                private String previous;
                private long quietSince;
                private int frames;
                @Override public void run() {
                    if (cancelled.get()) return;
                    final String geometry = geometryFacts(activity, target == null ? root : target.apply(activity));
                    last.set(geometry); frames++;
                    final long now = SystemClock.uptimeMillis();
                    if (root.isLayoutRequested() || !geometry.equals(previous)) {
                        previous = geometry; quietSince = now;
                    } else if (now - quietSince >= 200) {
                        Log.i("P038Geometry", phase + " settled frames=" + frames + " quietMs=" + (now - quietSince) + " " + geometry);
                        settled.countDown(); return;
                    }
                    root.postOnAnimation(this);
                }
            };
            sample.set(observer); root.postOnAnimation(observer);
        });
        try {
            final boolean finished = settled.await(5, TimeUnit.SECONDS);
            assertTrue("Geometry did not settle within 5s: " + phase + " " + last.get(), finished);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); throw new AssertionError("Interrupted geometry observation", interrupted);
        } finally {
            cancelled.set(true);
            BoundedActivityAction.onActivity(scenario, activity -> sampledRoot.get().removeCallbacks(sample.get()));
        }
    }

    private static String geometryFacts(final PurlActivity activity, final View target) {
        if (target == null) return "unmaterialized target; " + geometryFacts(activity, activity.findViewById(R.id.cleaning_scroll));
        final var visible = new Rect(); final boolean shown = target.getGlobalVisibleRect(visible);
        final var frame = new Rect(); activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
        final View root = activity.findViewById(R.id.cleaning_root);
        final android.widget.ScrollView scroll = activity.findViewById(R.id.cleaning_scroll);
        final var insets = androidx.core.view.ViewCompat.getRootWindowInsets(root);
        return "id=" + target.getId() + " global=" + global(target) + " visible=" + shown + ":" + visible
                + " frame=" + frame + " windowFocus=" + activity.hasWindowFocus()
                + " scrollY=" + scroll.getScrollY() + " viewport=" + global(scroll)
                + " contentHeight=" + scroll.getChildAt(0).getHeight() + " padding=" + root.getPaddingLeft()
                + "," + root.getPaddingTop() + "," + root.getPaddingRight() + "," + root.getPaddingBottom()
                + " layoutRequested=" + root.isLayoutRequested() + " ime="
                + (insets == null ? "unavailable" : insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
                + ":" + insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()));
    }
    private AccessibilityNodeInfo node(final String labelOrId, final boolean clickable) {
        final var result = new AtomicReference<AccessibilityNodeInfo>();
        await(() -> {
            if (Build.VERSION.SDK_INT >= 34) automation.clearCache();
            final var root = automation.getRootInActiveWindow(); if (root == null) return false;
            try { result.set(findNode(root, labelOrId, clickable, 0)); } finally { root.recycle(); }
            return result.get() != null;
        }, "Service node: " + labelOrId);
        return result.get();
    }
    private static AccessibilityNodeInfo findNode(final AccessibilityNodeInfo root, final String label, final boolean clickable, final int depth) {
        if (depth > 32) return null;
        if (root.isVisibleToUser() && (!clickable || root.isClickable() && root.isEnabled())
                && (label.equals(root.getViewIdResourceName()) || label.equals(String.valueOf(root.getContentDescription()))))
            return AccessibilityNodeInfo.obtain(root);
        for (int i = 0; i < root.getChildCount(); i++) { final var child = root.getChild(i); if (child == null) continue;
            try { final var found = findNode(child, label, clickable, depth + 1); if (found != null) return found; }
            finally { child.recycle(); } }
        return null;
    }
    private static void assertSelections(final ActivityScenario<PurlActivity> scenario, final boolean first, final boolean second, final boolean fragment) {
        BoundedActivityAction.onActivity(scenario, activity -> {
            final boolean[] selected = {first, second, fragment}; final int[] rows = {0, 1, 8};
            for (int i = 0; i < rows.length; i++) assertEquals(activity.getString(selected[i] ? R.string.cleaning_kept : R.string.cleaning_dropped),
                    androidx.core.view.ViewCompat.getStateDescription(parameterAction(activity, rows[i])));
        });
    }
    private static void assertTarget(final PurlActivity activity, final View view) {
        assertNotNull("Target reached through explicit navigation or genuine gestures", view);
        final float density = activity.getResources().getDisplayMetrics().density;
        assertTrue("48dp target width", view.getWidth() / density >= 48 - 0.6f);
        assertTrue("48dp target height", view.getHeight() / density >= 48 - 0.6f);
        final boolean visible = fullyVisible(activity, view);
        if (!visible) Log.e("P038Geometry", "Full-target assertion failed " + geometryFacts(activity, view));
        assertTrue("Whole target inside the current viewport and visible frame: " + geometryFacts(activity, view), visible);
    }
    private static boolean fullyVisible(final PurlActivity activity, final View view) {
        if (view == null) return false;
        final var visible = new Rect(); final var frame = new Rect(); activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(frame);
        return view.getGlobalVisibleRect(visible) && visible.intersect(frame) && visible.contains(global(view));
    }
    private static void assertTextFits(final View view) {
        assertNotNull(view);
        if (!view.isShown()) return;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) assertTextFits(group.getChildAt(i));
            return;
        }
        if (!(view instanceof TextView text)) return;
        final var layout = text.getLayout(); assertNotNull(layout); assertTrue(text.getWidth() > 0);
        for (int line = 0; line < layout.getLineCount(); line++) {
            assertEquals("No ellipsis: " + text.getText(), 0, layout.getEllipsisCount(line));
            assertTrue("Line fits: " + text.getText(), layout.getLineMax(line) <= layout.getWidth() + 1);
        }
        assertTrue("Text height fits", layout.getHeight() <= text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom() + 1);
    }
    private static void noIntersection(final View label, final View action) {
        if (action.getVisibility() == View.VISIBLE) assertFalse("Heading and control do not overlap", Rect.intersects(global(label), global(action)));
    }
    private static View row(final PurlActivity activity, final int index) {
        return CleaningTestRows.existing(activity, index);
    }
    private static View parameterAction(final PurlActivity activity, final int index) {
        final View existing = row(activity, index);
        if (existing == null) return null;
        final View action = existing.findViewById(R.id.parameter_name_add);
        assertNotNull("Parameter action at occurrence " + index, action);
        return action;
    }
    private static Rect global(final View view) { final var xy = new int[2]; view.getLocationOnScreen(xy);
        return new Rect(xy[0], xy[1], xy[0] + view.getWidth(), xy[1] + view.getHeight()); }
    private static String output(final PurlActivity activity) { return ((EditText) activity.findViewById(R.id.base_url)).getText().toString(); }
    private static <T> T read(final ActivityScenario<PurlActivity> scenario, final Function<PurlActivity, T> action) {
        final var value = new AtomicReference<T>(); BoundedActivityAction.onActivity(scenario, activity -> value.set(action.apply(activity))); return value.get();
    }
    private static void awaitReady(final ActivityScenario<PurlActivity> scenario) {
        await(() -> read(scenario, activity -> activity.hasWindowFocus() && activity.findViewById(R.id.action_share).getWidth() > 0
                && !activity.findViewById(R.id.cleaning_root).isLayoutRequested()), "Measured cleaner window");
    }
    private static void awaitOutput(final ActivityScenario<PurlActivity> scenario, final String expected) {
        await(() -> expected.equals(read(scenario, CleaningAccessibilityTest::output)), "Exact cleaner output: " + expected);
    }
    private static void await(final BooleanSupplier check, final String description) {
        final long until = SystemClock.elapsedRealtime() + 5000;
        do { if (check.getAsBoolean()) return; SystemClock.sleep(40); } while (SystemClock.elapsedRealtime() < until);
        fail(description);
    }
    private static final class NodeHandle implements AutoCloseable {
        final AccessibilityNodeInfo node; NodeHandle(final AccessibilityNodeInfo node) { this.node = node; }
        @Override public void close() { node.recycle(); }
    }
}
