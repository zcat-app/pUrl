package crypto.crab.app.purl.ui;

import static crypto.crab.app.purl.FirstLineAlignment.assertAligned;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.UnderlineSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import androidx.test.runner.lifecycle.ActivityLifecycleCallback;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.ui.preprocess.ClipboardActivity;
import crypto.crab.app.purl.ui.preprocess.ContextActivity;
import crypto.crab.app.purl.ui.preprocess.OpenLinkActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class CleaningActivityTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Test
    public void cleaningCuesStayWithFirstLineAndLargeNavigationLeavesRoomForVisit() {
        final var previous = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin)));
                try (final var scenario = launch("https://example.org/a?utm_source=a&x=1")) {
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        final var config = activity.getResources().getConfiguration();
                        final float density = activity.getResources().getDisplayMetrics().density;
                        // The calibrated phone cell. Smaller windows and longer translations can reflow.
                        if (skin == Appearance.Skin.CLEAR && config.screenWidthDp >= 410 && config.screenWidthDp < 600
                                && config.screenHeightDp >= 830 && config.fontScale == 2f
                                && config.getLocales().get(0).getLanguage().equals("en")) {
                            final View column = (View) activity.findViewById(R.id.cleaning_scroll).getParent();
                            final View bar = (View) column.findViewById(R.id.nav_clean).getParent();
                            assertTrue("pinned phone bar", bar instanceof ClearDestinationBar && bar.isShown()
                                    && bar.getHeight() <= Math.round(100 * density));
                            final View web = activity.findViewById(R.id.action_preview);
                            final var rect = new android.graphics.Rect();
                            assertTrue(web.getGlobalVisibleRect(rect));
                            assertEquals("whole Visit action", web.getHeight(), rect.height());
                        }
                        ((EditText) activity.findViewById(R.id.base_url)).setText("");
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        final boolean clear = skin == Appearance.Skin.CLEAR;
                        final EditText output = activity.findViewById(R.id.base_url);
                        assertEquals(activity.getString(R.string.cleaning_empty_output_hint), output.getHint().toString());
                        if (clear) {
                            final View cue = activity.findViewById(R.id.cleaning_error_icon);
                            final int available = output.getWidth() - output.getCompoundPaddingLeft() - output.getCompoundPaddingRight();
                            final var hint = android.text.StaticLayout.Builder.obtain(output.getHint(), 0, output.getHint().length(),
                                    output.getPaint(), available).setIncludePad(output.getIncludeFontPadding()).build();
                            final float firstCenter = hint.getLineCount() == 1 ? output.getHeight() / 2f
                                    : output.getCompoundPaddingTop() + hint.getLineBottom(0) / 2f;
                            assertEquals("Clear error cue beside first hint line", output.getY() + firstCenter,
                                    cue.getY() + cue.getHeight() / 2f, 4 * activity.getResources().getDisplayMetrics().density);
                        }
                        assertEquals(activity.getString(R.string.feedback_edit_output),
                                activity.findViewById(R.id.edit_result).getContentDescription().toString());
                        final var config = activity.getResources().getConfiguration();
                        if (clear && config.screenWidthDp >= 410 && config.screenWidthDp < 600
                                && config.screenHeightDp >= 830 && config.fontScale == 2f
                                && config.getLocales().get(0).getLanguage().equals("en")) {
                            final View original = activity.findViewById(R.id.original_toggle);
                            final var bounds = new android.graphics.Rect();
                            assertEquals("first viewport", 0, activity.findViewById(R.id.cleaning_scroll).getScrollY());
                            assertTrue(original.getGlobalVisibleRect(bounds));
                            assertEquals("whole Original link", original.getHeight(), bounds.height());
                            assertEquals("full disclosure width", original.getWidth(), bounds.width());
                        }
                        final View icon = activity.findViewById(clear ? R.id.cleaning_output_warning_icon : R.id.cleaning_error_icon);
                        final TextView message = activity.findViewById(clear ? R.id.cleaning_output_explanation : R.id.cleaning_input_feedback);
                        assertTrue(icon.isShown() && message.isShown());
                        final int glyph = activity.getResources().getDimensionPixelSize(R.dimen.notice_glyph);
                        assertEquals(glyph, icon.getWidth());
                        assertEquals(glyph, activity.findViewById(R.id.cleaning_output_warning_icon).getLayoutParams().width);
                        final float center = icon.getY() + icon.getHeight() / 2f;
                        assertTrue("cue lies on first line", center >= message.getY()
                                && center <= message.getY() + message.getLayout().getLineBottom(0));
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previous));
        }
    }

    @Test
    public void emptyEditWarningAndDismissalWorkAcrossAllFourAppLanguages() {
        final var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final var previousAppearance = SharedPreferencesUtils.getAppearance(context);
        final var previousLanguage = SharedPreferencesUtils.getAppLanguage(context);
        try {
            for (final var language : new String[]{"en", "cs", "es", "ru"}) {
                assertTrue(SharedPreferencesUtils.setAppLanguage(context, language));
                for (final var mode : new crypto.crab.app.purl.utils.Appearance.Mode[]{
                        crypto.crab.app.purl.utils.Appearance.Mode.DARK,
                        crypto.crab.app.purl.utils.Appearance.Mode.LIGHT}) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(context,
                            a -> a.select(crypto.crab.app.purl.utils.Appearance.Skin.ZORRO).mode(mode)));
                    try (final var scenario = launch("https://example.org/p?utm_source=a&x=1")) {
                        scenario.onActivity(activity ->
                                activity.<EditText>findViewById(R.id.base_url).setText(""));
                        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                        scenario.onActivity(activity -> {
                            final TextView title = activity.findViewById(R.id.cleaning_caution_title);
                            final View notice = activity.findViewById(R.id.cleaning_output_notice);
                            final View dismiss = activity.findViewById(R.id.cleaning_dismiss_output_warning);
                            assertTrue(language + "/" + mode + " caution visible", notice.isShown() && title.isShown());
                            assertEquals(activity.getString(R.string.cleaning_empty_edit_warning), title.getText().toString());
                            final var layout = title.getLayout();
                            assertNotNull(language + " title layout", layout);
                            for (int i = 0; i < layout.getLineCount(); i++) {
                                assertEquals(language + " no ellipsis", 0, layout.getEllipsisCount(i));
                            }
                            assertTrue(language + " full title height fits",
                                    layout.getHeight() <= title.getHeight() - title.getTotalPaddingTop() - title.getTotalPaddingBottom() + 1);
                            assertTrue(dismiss.performClick());
                            assertEquals(View.GONE, notice.getVisibility());
                            final TextView detail = activity.findViewById(R.id.cleaning_output_warning_detail);
                            final View toggle = activity.findViewById(R.id.original_toggle);
                            boolean opened = false;
                            if (!detail.isShown() && toggle != null) {
                                assertTrue(toggle.performClick());
                                opened = true;
                            }
                            assertTrue(language + " dismissed detail shown in Original link", detail.isShown());
                            assertEquals(activity.getString(R.string.cleaning_direct_output_warning), detail.getText().toString());
                            if (opened) assertTrue(toggle.performClick());
                            activity.<EditText>findViewById(R.id.base_url).setText("https://example.org/restored");
                        });
                        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                        scenario.onActivity(activity -> {
                            assertTrue(activity.findViewById(R.id.cleaning_output_notice).isShown());
                            assertEquals(activity.getString(R.string.design_notice_direct_title),
                                    activity.<TextView>findViewById(R.id.cleaning_caution_title).getText().toString());
                            assertTrue(activity.findViewById(R.id.cleaning_output_explanation).isShown());
                            assertTrue(activity.findViewById(R.id.clean_dock).isShown());
                        });
                    }
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.setAppLanguage(context, previousLanguage));
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previousAppearance));
        }
    }

    @Test
    public void clearPhoneDestinationsBalanceAnOrphanAndReturnToFourColumns() {
        final var previous = SharedPreferencesUtils.getAppearance(context);
        assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(Appearance.Skin.CLEAR)));
        try (final var scenario = launch("https://example.org/")) {
            scenario.onActivity(activity -> {
                for (int layout : new int[]{R.layout.b_part_bar_clean, R.layout.b_part_bar_saved,
                        R.layout.b_part_bar_browse, R.layout.b_part_bar_library}) {
                    final View root = activity.getLayoutInflater().inflate(layout, new LinearLayout(activity), false);
                    final var bar = (ClearDestinationBar) root.findViewById(R.id.nav_clean).getParent();
                    final int natural = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
                    int widest = 0;
                    for (int i = 0; i < 4; i++) {
                        final View button = bar.getChildAt(i);
                        button.measure(natural, natural);
                        widest = Math.max(widest, button.getMeasuredWidth());
                    }
                    // Make every button equally wide so exactly three natural widths would fit.
                    for (int i = 0; i < 4; i++) ((TextView) bar.getChildAt(i)).setMinWidth(widest);
                    for (int columns : new int[]{4, 2, 4}) {
                        final int available = widest * (columns == 4 ? 4 : 3);
                        final int width = available + bar.getPaddingLeft() + bar.getPaddingRight();
                        bar.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), natural);
                        bar.layout(0, 0, width, bar.getMeasuredHeight());
                        for (int i = 0; i < 4; i++) {
                            final TextView button = (TextView) bar.getChildAt(i);
                            assertTrue(button.length() > 0);
                            assertEquals(available / columns, button.getWidth());
                            assertEquals(i < columns, button.getTop() == bar.getChildAt(0).getTop());
                            if (i >= columns) assertTrue(button.getTop() >= bar.getChildAt(i - columns).getBottom());
                        }
                    }
                }
            });
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previous));
        }
    }

    @Test
    public void zorroCorrectionKeepsWholeIconAndEmptyEditConsequence() {
        var previous = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(Appearance.Skin.ZORRO).mode(mode)));
                try (var scenario = launch("not-a-url")) {
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        View icon = activity.findViewById(R.id.cleaning_error_icon);
                        View row = (View) icon.getParent();
                        assertTrue(icon.isShown());
                        assertTrue("unclipped top", icon.getY() >= 0);
                        assertTrue("unclipped bottom", icon.getY() + icon.getHeight() <= row.getHeight());
                        TextView correction = activity.findViewById(R.id.cleaning_input_feedback);
                        assertAligned(icon, correction);
                        if (correction.getLineCount() == 1) {
                            assertEquals(correction.getY() + correction.getHeight() / 2f,
                                    icon.getY() + icon.getHeight() / 2f, 2 * activity.getResources().getDisplayMetrics().density);
                        }
                        activity.<EditText>findViewById(R.id.base_url).setText("");
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        View notice = activity.findViewById(R.id.cleaning_output_notice);
                        View visit = activity.findViewById(R.id.cleaning_browser_section);
                        View dismiss = activity.findViewById(R.id.cleaning_dismiss_output_warning);
                        TextView title = activity.findViewById(R.id.cleaning_caution_title);
                        TextView explanation = activity.findViewById(R.id.cleaning_output_explanation);
                        View warnIcon = activity.findViewById(R.id.cleaning_output_warning_icon);
                        assertTrue(notice.isShown() && visit.getBottom() <= notice.getTop());
                        assertTrue(title.isShown());
                        assertEquals(activity.getString(R.string.cleaning_empty_edit_warning), title.getText().toString());
                        assertEquals(View.ACCESSIBILITY_LIVE_REGION_POLITE, title.getAccessibilityLiveRegion());
                        assertEquals(View.GONE, explanation.getVisibility());
                        assertAligned(warnIcon, title);
                        TextView reason = activity.findViewById(R.id.clean_nym_unavailable);
                        assertTrue(reason.isShown() && !activity.findViewById(R.id.clean_open_nym).isEnabled());
                        assertEquals(activity.getString(R.string.nym_destination_unavailable), reason.getText().toString());
                        assertEquals(View.GONE, activity.findViewById(R.id.clean_dock).getVisibility());
                        var config = activity.getResources().getConfiguration();
                        if (config.screenWidthDp >= 410 && config.screenWidthDp < 600 && config.screenHeightDp >= 830
                                && config.fontScale == 2f && config.getLocales().get(0).getLanguage().equals("en")) {
                            var bounds = new android.graphics.Rect();
                            assertEquals("initial viewport", 0, activity.findViewById(R.id.cleaning_scroll).getScrollY());
                            assertTrue(reason.getGlobalVisibleRect(bounds));
                            assertEquals("whole Nym explanation", reason.getHeight(), bounds.height());
                            assertTrue("initial consequence visible", title.getGlobalVisibleRect(bounds));
                            assertEquals("whole empty-edit consequence in initial viewport", title.getHeight(), bounds.height());
                            assertTrue("dismiss button visible", dismiss.getGlobalVisibleRect(bounds));
                            assertEquals("whole dismiss button in initial viewport", dismiss.getHeight(), bounds.height());
                            assertTrue("whole caution card visible initially", notice.getGlobalVisibleRect(bounds));
                            assertEquals("whole caution card in initial viewport", notice.getHeight(), bounds.height());
                        }
                        // Same-editor dismissal preserves detail in Original link disclosure.
                        assertTrue(dismiss.performClick());
                        assertEquals(View.GONE, notice.getVisibility());
                        TextView detail = activity.findViewById(R.id.cleaning_output_warning_detail);
                        assertEquals(View.VISIBLE, detail.getVisibility());
                        assertEquals(activity.getString(R.string.cleaning_direct_output_warning), detail.getText().toString());
                        View originalToggle = activity.findViewById(R.id.original_toggle);
                        boolean openedDisclosure = false;
                        if (!detail.isShown() && originalToggle != null) {
                            assertTrue(originalToggle.performClick());
                            openedDisclosure = true;
                        }
                        assertTrue("dismissed warning detail is shown inside Original link disclosure", detail.isShown());
                        if (openedDisclosure) assertTrue(originalToggle.performClick());
                        // Restored populated direct edit in the same editor restores ordinary title, body, and dock actions.
                        activity.<EditText>findViewById(R.id.base_url).setText("https://example.org/edited");
                    });
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(activity -> {
                        View notice = activity.findViewById(R.id.cleaning_output_notice);
                        View visit = activity.findViewById(R.id.cleaning_browser_section);
                        TextView title = activity.findViewById(R.id.cleaning_caution_title);
                        TextView explanation = activity.findViewById(R.id.cleaning_output_explanation);
                        assertTrue(notice.isShown());
                        assertEquals(activity.getString(R.string.design_notice_direct_title), title.getText().toString());
                        assertEquals(View.ACCESSIBILITY_LIVE_REGION_NONE, title.getAccessibilityLiveRegion());
                        assertTrue(explanation.isShown());
                        assertEquals(activity.getString(R.string.cleaning_direct_output_warning), explanation.getText().toString());
                        assertEquals(View.GONE, activity.findViewById(R.id.cleaning_output_warning_detail).getVisibility());
                        assertTrue(activity.findViewById(R.id.clean_dock).isShown());
                        assertTrue(activity.findViewById(R.id.action_copy).isEnabled());
                        assertTrue(activity.findViewById(R.id.action_share).isEnabled());
                        assertTrue(activity.findViewById(R.id.action_save).isEnabled());
                        assertTrue(activity.findViewById(R.id.clean_open_nym).isEnabled());
                        ViewGroup column = (ViewGroup) visit.getParent();
                        assertTrue(column.indexOfChild(visit) < column.indexOfChild(notice));
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previous));
        }
    }

    @Test
    public void unchangedInvalidTextTracksManualEditingAndUndo() {
        try (final var scenario = launch("not-a-url")) {
            scenario.onActivity(activity -> {
                final TextView label = activity.findViewById(R.id.cleaning_output_label);
                assertEquals(activity.getString(R.string.cleaning_unchanged_text), label.getText().toString());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.cleaning_input_feedback).getVisibility());
                ((EditText) activity.findViewById(R.id.base_url)).setText("edited text");
                assertEquals(activity.getString(R.string.feedback_output_label), label.getText().toString());
                assertTrue(activity.findViewById(R.id.action_undo).performClick());
                assertOutput(activity, "not-a-url");
                assertEquals(activity.getString(R.string.cleaning_unchanged_text), label.getText().toString());
            });
        }
    }

    @Test
    public void clearEmptyActionsExplainRefusalAndRecoverForRawWhitespace() {
        final var previous = SharedPreferencesUtils.getAppearance(context);
        assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(Appearance.Skin.CLEAR)));
        try (final var scenario = launch("https://example.org/")) {
            scenario.onActivity(activity -> {
                final EditText output = activity.findViewById(R.id.base_url);
                // Material's outlined tint can be transparent even when the XML surface draws white.
                // Restore each original tint after the empty correction.
                final var copyTint = activity.findViewById(R.id.action_copy).getBackgroundTintList();
                final var saveTint = activity.findViewById(R.id.action_save).getBackgroundTintList();
                output.setText("");
                final com.google.android.material.button.MaterialButton nym = activity.findViewById(R.id.clean_open_nym);
                assertTrue(!nym.isEnabled() && nym.getIcon() != null);
                assertEquals(Math.round(2 * activity.getResources().getDisplayMetrics().density), nym.getStrokeWidth());
                assertEquals(activity.getColor(R.color.b_outline), nym.getStrokeColor().getDefaultColor());
                assertEquals(activity.getColor(R.color.b_disabled_container), nym.getBackgroundTintList().getDefaultColor());
                assertEquals(activity.getColor(R.color.b_on_disabled), nym.getCurrentTextColor());
                assertEquals(activity.getColor(R.color.b_on_disabled), nym.getIconTint().getDefaultColor());
                for (int id : new int[]{R.id.action_share, R.id.action_copy, R.id.action_save}) {
                    final com.google.android.material.button.MaterialButton action = activity.findViewById(id);
                    assertEquals(id != R.id.action_save, action.isEnabled());
                    assertTrue(action.isFocusable());
                    assertEquals(activity.getColor(R.color.b_on_disabled), action.getCurrentTextColor());
                    assertEquals(activity.getColor(R.color.b_disabled_outline), action.getStrokeColor().getDefaultColor());
                    assertEquals(activity.getColor(R.color.b_disabled_container), action.getBackgroundTintList().getDefaultColor());
                    assertEquals(Math.round(activity.getResources().getDisplayMetrics().density), action.getStrokeWidth());
                    assertTrue(action.performClick());
                    final TextView feedback = activity.findViewById(R.id.cleaning_input_feedback);
                    assertEquals(View.VISIBLE, feedback.getVisibility());
                    assertEquals(activity.getString(R.string.feedback_output_empty), feedback.getText().toString());
                    assertOutput(activity, "");
                }
                TextView warning = activity.findViewById(R.id.cleaning_output_explanation);
                assertEquals(activity.getString(R.string.cleaning_empty_edit_warning), warning.getText().toString());
                output.setText("  ");
                assertOutput(activity, "  ");
                assertEquals(activity.getString(R.string.cleaning_direct_output_warning), warning.getText().toString());
                assertEquals(copyTint, activity.findViewById(R.id.action_copy).getBackgroundTintList());
                assertTrue(!activity.findViewById(R.id.action_save).isEnabled());
                assertEquals(activity.getColor(R.color.b_on_disabled),
                        activity.<TextView>findViewById(R.id.action_save).getCurrentTextColor());
                output.setText("https://example.org/");
                assertTrue(activity.findViewById(R.id.action_save).isEnabled());
                assertEquals(saveTint, activity.findViewById(R.id.action_save).getBackgroundTintList());
                for (int id : new int[]{R.id.action_share, R.id.action_copy, R.id.action_save}) {
                    final TextView action = activity.findViewById(id);
                    assertEquals(activity.getColor(id == R.id.action_share ? R.color.b_on_primary : R.color.b_primary),
                            action.getCurrentTextColor());
                }
            });
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previous));
        }
    }

    @Test
    public void zorroShowsExactPairBeforeStateAndPreservesDuplicateIdentity() {
        final var previous = SharedPreferencesUtils.getAppearance(context);
        assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(Appearance.Skin.ZORRO).mode(Appearance.Mode.DARK)));
        try (final var scenario = launch("https://example.org/?utm_source=first&utm_source=second")) {
            scenario.onActivity(activity -> CleaningTestRows.reveal(activity, 0));
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                final TextView speech = activity.findViewById(R.id.clean_result_advice);
                assertEquals(0xFF1C1517, speech.getCurrentTextColor());
                final var pixels = android.graphics.Bitmap.createBitmap(speech.getWidth(), speech.getHeight(),
                        android.graphics.Bitmap.Config.ARGB_8888);
                final var background = speech.getBackground().mutate();
                background.setBounds(0, 0, speech.getWidth(), speech.getHeight());
                background.draw(new android.graphics.Canvas(pixels));
                assertEquals(0xFFE4E2DF, pixels.getPixel(speech.getWidth() / 2, speech.getHeight() / 2));
                final View visitHelp = activity.findViewById(R.id.clean_open_help);
                final View paramsHelp = activity.findViewById(R.id.clean_params_help);
                final int[] visit = new int[2], params = new int[2];
                visitHelp.getLocationOnScreen(visit);
                paramsHelp.getLocationOnScreen(params);
                if (activity.getResources().getConfiguration().screenWidthDp < 600) assertEquals(visit[0], params[0]);
                final View row = CleaningTestRows.existing(activity, 0);
                final TextView pair = row.findViewById(R.id.parameter_name);
                final View portrait = row.findViewById(R.id.parameter_name_add);
                assertEquals("utm_source = first", pair.getText().toString());
                assertTrue(pair.getHeight() > 0 && pair.getBottom() <= ((View) portrait.getParent()).getTop());
                assertEquals(Math.round(64 * activity.getResources().getDisplayMetrics().density), portrait.getHeight());
                toggle(activity, 1);
                assertOutput(activity, "https://example.org/?utm_source=second");
                final View glyph = activity.findViewById(R.id.cleaning_error_icon);
                assertEquals(View.GONE, glyph.getVisibility());
                ((EditText) activity.findViewById(R.id.base_url)).setText("");
                assertEquals(View.VISIBLE, glyph.getVisibility());
                final com.google.android.material.button.MaterialButton nym = activity.findViewById(R.id.clean_open_nym);
                final TextView reason = activity.findViewById(R.id.clean_nym_unavailable);
                assertTrue(!nym.isEnabled() && nym.getIcon() != null && nym.getForeground() != null);
                assertEquals(View.VISIBLE, reason.getVisibility());
                assertEquals(activity.getString(R.string.nym_destination_unavailable), reason.getText().toString());
                assertTrue(activity.findViewById(R.id.action_undo).performClick());
                assertEquals(View.GONE, glyph.getVisibility());
                assertTrue(nym.isEnabled() && nym.getIcon() == null && nym.getForeground() == null);
                assertEquals(View.GONE, reason.getVisibility());
            });
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previous));
        }
    }

    @Test
    public void droppingLastDefaultParameterStaysEmpty() {
        try (final var scenario = launch("https://www.youtube.com/watch?v=video&utm_source=x")) {
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://www.youtube.com/watch?v=video");
                toggle(activity, 0);
                assertOutput(activity, "https://www.youtube.com/watch");
                assertEquals(View.VISIBLE, activity.findViewById(R.id.dynamicLayout).getVisibility());
                assertTrue(activity.findViewById(R.id.clean_params_disclosure).performClick());
                assertEquals(View.GONE, activity.findViewById(R.id.dynamicLayout).getVisibility());
                assertOutput(activity, "https://www.youtube.com/watch");
                assertTrue(activity.findViewById(R.id.clean_params_disclosure).performClick());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.dynamicLayout).getVisibility());
                assertOutput(activity, "https://www.youtube.com/watch");
            });
        }
    }

    @Test
    public void flagsAndDuplicateSelectionsKeepTheirOriginalOrder() {
        try (final var scenario = launch("https://example.org/?flag&a=1&a=1&empty=")) {
            scenario.onActivity(activity -> {
                toggle(activity, 3);
                toggle(activity, 2);
                toggle(activity, 0);
                toggle(activity, 1);
                assertOutput(activity, "https://example.org/?flag&a=1&a=1&empty=");
                toggle(activity, 1);
                assertOutput(activity, "https://example.org/?flag&a=1&empty=");
            });
        }
    }

    private static void assertMarked(PurlActivity activity, String source, String expected) {
        final CharSequence shown = activity.<TextView>findViewById(R.id.original_view).getText();
        assertEquals(source, shown.toString());
        StringBuilder remaining = new StringBuilder();
        for (int i = 0; i < shown.length(); i++) {
            if (!(shown instanceof Spanned spans) || spans.getSpans(i, i + 1,
                    android.text.style.StrikethroughSpan.class).length == 0) remaining.append(shown.charAt(i));
        }
        assertEquals(expected, remaining.toString());
        assertOutput(activity, expected);
    }

    @Test public void originalMarksOnlySeparatorsRemovedByTheSelectedOccurrences() {
        String base = "https://example.org/p";
        String link = base + "?tag=one&tag=two&utm_source=ad#keep";
        try (var scenario = launch(link)) {
            scenario.onActivity(a -> {
                assertMarked(a, link, base + "#keep");
                toggle(a, 1);
                assertMarked(a, link, base + "?tag=two#keep");
                toggle(a, 0);
                assertMarked(a, link, base + "?tag=one&tag=two#keep");
                toggle(a, 1);
                toggle(a, 2);
                assertMarked(a, link, base + "?tag=one&utm_source=ad#keep");
                a.<EditText>findViewById(R.id.base_url).setText("https://example.org/custom");
                assertOutput(a, "https://example.org/custom");
                a.findViewById(R.id.action_undo).performClick();
                assertMarked(a, link, base + "?tag=one&utm_source=ad#keep");
            });
        }
        try (var scenario = launch(base + "?&flag&&x=%26%3F&")) {
            scenario.onActivity(a -> {
                String original = base + "?&flag&&x=%26%3F&";
                toggle(a, 0);
                assertMarked(a, original, base + "?");
                toggle(a, 3);
                toggle(a, 4);
                assertMarked(a, original, base + "?&x=%26%3F&");
            });
        }
        String both = "https://www.novinky.cz/p?x=query#x=fragment&y=2";
        try (var scenario = launch(both)) {
            scenario.onActivity(a -> {
                assertMarked(a, both, "https://www.novinky.cz/p");
                toggle(a, 2);
                assertMarked(a, both, "https://www.novinky.cz/p#y=2");
            });
        }
        for (String[] pair : new String[][]{
                {base + "?#chapter", base + "#chapter"}, {base + "#?x=1&y=2", base + "#?x=1&y=2"},
                {"  " + base + "?x=1  ", "  " + base + "  "}, {"hello?foo#bar", "hello?foo#bar"}}) {
            try (var scenario = launch(pair[0])) {
                scenario.onActivity(a -> assertMarked(a, pair[0], pair[1]));
            }
        }
    }

    @Test public void plainTextCanBeCopiedButNeedsCorrectionToSaveOrVisit() {
        final var previous = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : Appearance.Skin.values()) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> a.select(skin)));
                try (var scenario = launch("hello")) {
                    scenario.onActivity(a -> {
                        assertTrue(a.findViewById(R.id.action_share).isEnabled());
                        assertTrue(a.findViewById(R.id.action_copy).isEnabled());
                        for (int id : new int[]{R.id.action_save, R.id.action_preview, R.id.clean_open_tor,
                                R.id.clean_open_nym, R.id.action_open_link}) assertTrue(!a.findViewById(id).isEnabled());
                        EditText out = a.findViewById(R.id.base_url);
                        out.setText("https://example.org/p");
                        for (int id : new int[]{R.id.action_save, R.id.action_preview, R.id.clean_open_tor,
                                R.id.clean_open_nym, R.id.action_open_link}) assertTrue(a.findViewById(id).isEnabled());
                        out.setText("http://example.org:0/");
                        assertTrue(a.findViewById(R.id.action_save).isEnabled());
                        assertTrue(!a.findViewById(R.id.action_preview).isEnabled());
                        out.setText("hello");
                        assertTrue(!a.findViewById(R.id.action_save).isEnabled());
                    });
                }
            }
        } finally { assertTrue(SharedPreferencesUtils.updateAppearance(context, a -> previous)); }
    }

    @Test
    public void droppingQueryPreservesAnchor() {
        try (final var scenario = launch("https://example.org/p?utm_source=x#section")) {
            scenario.onActivity(activity -> assertOutput(activity, "https://example.org/p#section"));
        }
    }

    @Test
    public void editingSourceDoesNotReuseOldValuesOrSelections() {
        try (final var scenario = ActivityScenario.launch(PurlActivity.class)) {
            scenario.onActivity(activity -> {
                final EditText source = activity.findViewById(R.id.original_url);
                source.setText("https://www.youtube.com/watch?v=old");
                assertOutput(activity, "https://www.youtube.com/watch?v=old");
                source.setText("https://www.youtube.com/watch?v=new");
                assertOutput(activity, "https://www.youtube.com/watch?v=new");
                source.setText("https://example.org/?v=other");
                assertOutput(activity, "https://example.org/");
            });
        }
    }

    @Test
    public void emptySelectionSurvivesRecreationAndResetRestoresDefaults() {
        try (final var scenario = launch("https://www.youtube.com/watch?v=video&utm=x#section")) {
            scenario.onActivity(activity -> toggle(activity, 0));
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://www.youtube.com/watch#section");
                toggle(activity, 1);
                assertOutput(activity, "https://www.youtube.com/watch?utm=x#section");
                activity.findViewById(R.id.action_refresh).performClick();
                assertOutput(activity, "https://www.youtube.com/watch?v=video#section");
            });
        }
    }

    @Test
    public void manualOutputAndDuplicateChoicesSurviveRecreation() {
        try (final var scenario = launch("https://example.org/?a=1&a=1")) {
            scenario.onActivity(activity -> {
                toggle(activity, 1);
                final EditText output = activity.findViewById(R.id.base_url);
                output.setText("https://example.org/custom");
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://example.org/custom");
                toggle(activity, 0);
                assertOutput(activity, "https://example.org/?a=1&a=1");
            });
        }
    }

    @Test
    public void sourceEditRefreshesVisibleRowsAndControls() {
        try (final var scenario = ActivityScenario.launch(PurlActivity.class)) {
            scenario.onActivity(activity -> {
                final EditText source = activity.findViewById(R.id.original_url);
                source.setText("https://example.org/?old=first");
                activity.findViewById(R.id.action_detail).performClick();
                toggle(activity, 0);
                source.setText("https://example.org/?new=second");
                final LinearLayout rows = activity.findViewById(R.id.dynamicLayout);
                CleaningTestRows.prepare(activity, 0); // explicit preparation after source replacement
                final TextView value = CleaningTestRows.existing(activity, 0).findViewById(R.id.parameter_name);
                assertEquals("new = second", value.getText().toString());
                assertOutput(activity, "https://example.org/");
                toggle(activity, 0);
                assertOutput(activity, "https://example.org/?new=second");
            });
            scenario.recreate();
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://example.org/?new=second");
                toggle(activity, 0);
                assertOutput(activity, "https://example.org/");
            });
        }
    }

    @Test
    public void queryAndFragmentRowsAreIndependentlySelectable() {
        try (final var scenario = launch("https://www.novinky.cz/clanek/fixture?x=query#x=fragment&empty=")) {
            scenario.onActivity(activity -> {
                assertOutput(activity, "https://www.novinky.cz/clanek/fixture");
                toggle(activity, 1);
                toggle(activity, 0);
                toggle(activity, 2);
                assertOutput(activity, "https://www.novinky.cz/clanek/fixture?x=query#x=fragment&empty=");
                toggle(activity, 0);
                assertOutput(activity, "https://www.novinky.cz/clanek/fixture#x=fragment&empty=");
            });
        }
    }

    @Test
    public void clipboardAndOpenLinkRoutesAgreeWithEditorDefaults() throws Exception {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var fixtures = new String[][]{
                {"https://www.youtube.com/watch?v=video&utm=x#section", "https://www.youtube.com/watch?v=video#section"},
                {"https://example.org/?utm=x#x=1", "https://example.org/#x=1"},
                {"https://www.novinky.cz/clanek/fixture#dop_ab_variant=0&dop_req_id=synthetic", "https://www.novinky.cz/clanek/fixture"}
        };
        final var clipboardReference = new AtomicReference<ClipboardManager>();
        instrumentation.runOnMainSync(() -> clipboardReference.set(
                (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE)));
        final var clipboard = clipboardReference.get();
        for (final var fixture : fixtures) {
            try (final var scenario = launch(fixture[0])) {
                final var previousClip = new AtomicReference<ClipData>();
                awaitFocus(scenario);
                scenario.onActivity(activity -> {
                    assertOutput(activity, fixture[1]);
                    previousClip.set(clipboard.getPrimaryClip());
                    clipboard.setPrimaryClip(ClipData.newPlainText("fixture", "not-the-cleaned-url"));
                    activity.startActivity(new Intent(activity, ClipboardActivity.class)
                            .setAction(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                            .putExtra(Intent.EXTRA_PROCESS_TEXT, fixture[0]));
                });
                try {
                    final var result = new AtomicReference<String>();
                    final var deadline = SystemClock.elapsedRealtime() + 10000;
                    while (SystemClock.elapsedRealtime() < deadline) {
                        scenario.onActivity(activity -> {
                            if (activity.hasWindowFocus() && clipboard.getPrimaryClip() != null) {
                                result.set(clipboard.getPrimaryClip().getItemAt(0).getText().toString());
                            }
                        });
                        if (fixture[1].equals(result.get())) { break; }
                        SystemClock.sleep(50);
                    }
                    assertEquals("Clipboard route produced the wrong result", fixture[1], result.get());
                } finally {
                    scenario.onActivity(activity -> {
                        if (previousClip.get() != null) {
                            clipboard.setPrimaryClip(previousClip.get());
                        } else {
                            clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
                        }
                    });
                }
                final var monitor = instrumentation.addMonitor(PurlActivity.class.getName(), null, false);
                try {
                    scenario.onActivity(activity -> activity.startActivity(
                            new Intent(activity, OpenLinkActivity.class)
                                    .setAction(Intent.ACTION_VIEW).setData(Uri.parse(fixture[0]))));
                    final var routed = (PurlActivity) instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                    assertNotNull("Open-link route did not launch the editor", routed);
                    instrumentation.waitForIdleSync();
                    instrumentation.runOnMainSync(() -> {
                        try {
                            assertOutput(routed, fixture[1]);
                        } finally {
                            routed.finish();
                        }
                    });
                } finally {
                    instrumentation.removeMonitor(monitor);
                }
            }
        }
    }

    @Test
    public void textRoutersFinishAndOnlyQuickCleanCanReplaceTheClip() throws Exception {
        final var exact = "HTTPS://example.org/%2f?utm=x#part%2F";
        final var styled = new SpannableString(exact);
        styled.setSpan(new UnderlineSpan(), 0, styled.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        final var caption = "https://example.org/?utm=x read more";
        final var clipboard = context.getSystemService(ClipboardManager.class);
        try (final var host = launch("https://host.example/")) {
            awaitFocus(host);
            final var previous = new AtomicReference<ClipData>();
            host.onActivity(activity -> {
                previous.set(clipboard.getPrimaryClip());
                clipboard.setPrimaryClip(ClipData.newPlainText("fixture", "unchanged"));
            });
            try {
                for (final var router : new Class<?>[]{ShareActivity.class, ContextActivity.class, ClipboardActivity.class}) {
                    final boolean share = router == ShareActivity.class;
                    final var key = share ? Intent.EXTRA_TEXT : Intent.EXTRA_PROCESS_TEXT;
                    final var entry = new Intent(context, router).setType("text/plain")
                            .setAction(share ? Intent.ACTION_SEND : Intent.ACTION_PROCESS_TEXT);
                    dispatch(host, entry, null, "unchanged");
                    dispatch(host, new Intent(entry).putExtra(key, (CharSequence) null), null, "unchanged");
                    dispatch(host, new Intent(entry).putExtra(key, 42), null, "unchanged");
                    dispatch(host, new Intent(entry).setAction(Intent.ACTION_VIEW).putExtra(key, exact), null, "unchanged");
                    if (router == ClipboardActivity.class) {
                        for (final var invalid : new String[]{"https://", caption, " " + exact,
                                "https://example.org/%xz", "http://example.org:65536/", "ftp://example.org/"}) {
                            dispatch(host, new Intent(entry).putExtra(key, invalid), null, "unchanged");
                        }
                        dispatch(host, new Intent(entry).putExtra(key, (CharSequence) styled),
                                null, "HTTPS://example.org/%2f#part%2F");
                    } else {
                        dispatch(host, new Intent(entry).putExtra(key, caption), caption, "unchanged");
                        dispatch(host, new Intent(entry).putExtra(key, (CharSequence) styled), exact, "unchanged");
                    }
                }
            } finally {
                host.onActivity(activity -> {
                    if (previous.get() == null) clipboard.clearPrimaryClip();
                    else clipboard.setPrimaryClip(previous.get());
                });
            }
        }
    }

    private static void dispatch(ActivityScenario<PurlActivity> host, Intent entry,
                                 String expectedEditor, String expectedClip) throws InterruptedException {
        final var instrumentation = InstrumentationRegistry.getInstrumentation();
        final var destroyed = new CountDownLatch(1);
        final ActivityLifecycleCallback observer = (activity, stage) -> {
            if (stage == Stage.DESTROYED && activity.getComponentName().equals(entry.getComponent())) {
                destroyed.countDown();
            }
        };
        final var lifecycle = ActivityLifecycleMonitorRegistry.getInstance();
        final var monitor = instrumentation.addMonitor(PurlActivity.class.getName(), null, false);
        lifecycle.addLifecycleCallback(observer);
        try {
            host.onActivity(activity -> activity.startActivity(entry));
            if (expectedEditor != null) {
                final var editor = instrumentation.waitForMonitorWithTimeout(monitor, 10000);
                assertNotNull("Missing editor", editor);
                instrumentation.runOnMainSync(() -> {
                    try {
                        assertEquals(expectedEditor, editor.getIntent().getStringExtra(URL_TO_PROCESS));
                        final boolean sharedCaption = Intent.ACTION_SEND.equals(entry.getAction())
                                && expectedEditor.contains(" read more");
                        assertEquals(sharedCaption ? View.VISIBLE : View.GONE,
                                editor.findViewById(R.id.clean_choose_link).getVisibility());
                        if (sharedCaption) assertOutput((PurlActivity) editor, expectedEditor);
                    } finally {
                        editor.finish();
                    }
                });
            }
            assertTrue("Router did not finish: " + entry, destroyed.await(10, TimeUnit.SECONDS));
            awaitFocus(host);
            assertEquals(expectedEditor == null ? 0 : 1, monitor.getHits());
            host.onActivity(activity -> {
                final var clip = activity.getSystemService(ClipboardManager.class).getPrimaryClip();
                assertNotNull(clip);
                assertEquals(expectedClip, clip.getItemAt(0).getText().toString());
            });
        } finally {
            lifecycle.removeLifecycleCallback(observer);
            instrumentation.removeMonitor(monitor);
        }
    }

    private static void awaitFocus(ActivityScenario<PurlActivity> scenario) {
        final var focused = new AtomicBoolean();
        final var deadline = SystemClock.elapsedRealtime() + 10000;
        while (SystemClock.elapsedRealtime() < deadline) {
            scenario.onActivity(activity -> focused.set(activity.hasWindowFocus()));
            if (focused.get()) { return; }
            SystemClock.sleep(50);
        }
        fail("Editor did not receive window focus");
    }

    private ActivityScenario<PurlActivity> launch(String url) {
        return ActivityScenario.launch(new Intent(context, PurlActivity.class).putExtra(URL_TO_PROCESS, url));
    }

    private static void assertOutput(PurlActivity activity, String expected) {
        final EditText output = activity.findViewById(R.id.base_url);
        assertEquals(expected, output.getText().toString());
    }

    private static void toggle(PurlActivity activity, int index) {
        final LinearLayout rows = activity.findViewById(R.id.dynamicLayout);
        final View action = CleaningTestRows.reveal(activity, index).findViewById(R.id.parameter_name_add);
        assertNotNull("Parameter action at row " + index, action);
        assertEquals(View.VISIBLE, action.getVisibility());
        assertTrue(action.performClick());
    }

    @Test
    public void clearLinkConfirmationRestoresEmptyEntryAndReacceptsNewLinkInBothSkins() {
        final var previous = SharedPreferencesUtils.getAppearance(context);
        try {
            for (var skin : new Appearance.Skin[]{Appearance.Skin.CLEAR, Appearance.Skin.ZORRO}) {
                assertTrue(SharedPreferencesUtils.updateAppearance(context,
                        a -> a.select(skin).mode(Appearance.Mode.LIGHT)));
                try (ActivityScenario<PurlActivity> scenario = launch("https://example.org/watch?utm_source=test&id=42")) {
                    awaitFocus(scenario);
                    final int[] resultColors = new int[2];
                    scenario.onActivity(activity -> {
                        final View edit = activity.findViewById(R.id.edit_result);
                        final View clear = activity.findViewById(R.id.clear_link);
                        assertNotNull(skin + " clear_link present", clear);
                        assertTrue(skin + " clear_link shown", clear.isShown());
                        final int minPx = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                        final int gapPx = Math.round(8 * activity.getResources().getDisplayMetrics().density);
                        assertTrue(skin + " clear_link width >= 48dp", clear.getWidth() >= minPx);
                        assertTrue(skin + " clear_link height >= 48dp", clear.getHeight() >= minPx);
                        assertEquals(activity.getString(R.string.clean_clear_link), String.valueOf(clear.getContentDescription()));
                        final int[] editLoc = new int[2], clearLoc = new int[2];
                        edit.getLocationOnScreen(editLoc);
                        clear.getLocationOnScreen(clearLoc);
                        assertTrue(skin + " clear_link sits at least 8dp past edit_result",
                                clearLoc[0] - (editLoc[0] + edit.getWidth()) >= gapPx - 1);
                        final EditText orig = activity.findViewById(R.id.original_url);
                        resultColors[0] = orig.getCurrentTextColor();
                        resultColors[1] = orig.getCurrentHintTextColor();
                        assertOutput(activity, "https://example.org/watch");
                    });

                    // Toggle a parameter, then tap Clear -> Cancel preserves both the link and manual parameter choice.
                    scenario.onActivity(activity -> {
                        toggle(activity, 0);
                        assertOutput(activity, "https://example.org/watch?utm_source=test");
                    });
                    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.clear_link))
                            .perform(androidx.test.espresso.action.ViewActions.scrollTo(),
                                    androidx.test.espresso.action.ViewActions.click());
                    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withText(R.string.clean_clear_confirm_title))
                            .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                            .check(androidx.test.espresso.assertion.ViewAssertions.matches(
                                    androidx.test.espresso.matcher.ViewMatchers.isDisplayed()));
                    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button2))
                            .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                            .perform(androidx.test.espresso.action.ViewActions.click());
                    awaitFocus(scenario);
                    scenario.onActivity(activity -> {
                        assertEquals(View.VISIBLE, activity.findViewById(R.id.clean_result_group).getVisibility());
                        assertOutput(activity, "https://example.org/watch?utm_source=test");
                    });

                    // Tap Clear -> Confirm returns to the initial empty entry screen.
                    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.clear_link))
                            .perform(androidx.test.espresso.action.ViewActions.scrollTo(),
                                    androidx.test.espresso.action.ViewActions.click());
                    androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button1))
                            .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                            .perform(androidx.test.espresso.action.ViewActions.click());
                    awaitFocus(scenario);
                    scenario.onActivity(activity -> {
                        assertEquals(View.GONE, activity.findViewById(R.id.clean_result_group).getVisibility());
                        final View entryPanel = activity.findViewById(R.id.clean_entry_panel);
                        assertNotNull(skin + " entry panel inflated on demand", entryPanel);
                        assertEquals(View.VISIBLE, entryPanel.getVisibility());
                        final EditText source = activity.findViewById(R.id.original_url);
                        assertEquals("", source.getText().toString());
                        org.junit.Assert.assertSame(activity.findViewById(R.id.entry_field_host), source.getParent());
                        assertEquals(R.id.original_url, activity.findViewById(R.id.entry_legend).getLabelFor());
                        final View paste = activity.findViewById(R.id.entry_paste);
                        final View clean = activity.findViewById(R.id.entry_check);
                        assertTrue(paste.isShown());
                        assertTrue(clean.isShown());
                        final int min48 = Math.round(48 * activity.getResources().getDisplayMetrics().density);
                        assertTrue(skin + " entry_paste height >= 48dp", paste.getHeight() >= min48);
                        assertTrue(skin + " entry_check height >= 48dp", clean.getHeight() >= min48);
                    });

                    // Recreation preserves the empty entry state, and entering a new link restores result label and colors.
                    scenario.recreate();
                    awaitFocus(scenario);
                    scenario.onActivity(activity -> {
                        assertEquals(View.GONE, activity.findViewById(R.id.clean_result_group).getVisibility());
                        assertEquals(View.VISIBLE, activity.findViewById(R.id.clean_entry_panel).getVisibility());
                        final EditText source = activity.findViewById(R.id.original_url);
                        assertEquals("", source.getText().toString());
                        source.setText("https://seznam.cz/?utm_medium=social");
                        assertTrue(activity.findViewById(R.id.entry_check).performClick());
                        assertEquals(View.VISIBLE, activity.findViewById(R.id.clean_result_group).getVisibility());
                        assertEquals(View.GONE, activity.findViewById(R.id.clean_entry_panel).getVisibility());
                        assertEquals(R.id.original_url, activity.findViewById(R.id.cleaning_source_label).getLabelFor());
                        assertEquals(skin + " text color restored on leaving entry mode",
                                resultColors[0], source.getCurrentTextColor());
                        assertEquals(skin + " hint color restored on leaving entry mode",
                                resultColors[1], source.getCurrentHintTextColor());
                        assertOutput(activity, "https://seznam.cz/");
                    });
                }
            }
        } finally {
            assertTrue(SharedPreferencesUtils.updateAppearance(context, ignored -> previous));
        }
    }

    @Test
    public void clearLinkCancelPreservesFocusAndSelectionAndConfirmWipesNativeUndoAndSharedState() {
        final Intent sharedIntent = new Intent(context, PurlActivity.class)
                .setAction(Intent.ACTION_SEND)
                .putExtra(URL_TO_PROCESS, "Check https://example.org/a?utm_source=1&id=2 and https://example.org/b?x=9");
        try (ActivityScenario<PurlActivity> scenario = ActivityScenario.launch(sharedIntent)) {
            awaitFocus(scenario);
            scenario.onActivity(activity -> {
                assertEquals(View.VISIBLE, activity.findViewById(R.id.clean_choose_link).getVisibility());
                // Edit output directly with a manual selection, then trigger Clear via accessibility ACTION_CLICK.
                final EditText output = activity.findViewById(R.id.base_url);
                output.requestFocus();
                output.setText("https://example.org/edited");
                output.setSelection(8, 15);
                assertTrue(activity.findViewById(R.id.clear_link)
                        .performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null));
            });

            // Cancel preserves focused field, selection, edited output, and closed C-4 Undo step.
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button2))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click());
            awaitFocus(scenario);
            scenario.onActivity(activity -> {
                final EditText output = activity.findViewById(R.id.base_url);
                assertTrue("Cancel must keep editing focus on base_url", output.isFocused());
                assertEquals("https://example.org/edited", output.getText().toString());
                assertEquals(8, output.getSelectionStart());
                assertEquals(15, output.getSelectionEnd());
                assertTrue("C-4 field step remains undoable after Cancel",
                        activity.findViewById(R.id.action_undo).isEnabled());
                // Also verify Back dismissal preserves focus and selection.
                assertTrue(activity.findViewById(R.id.clear_link)
                        .performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, null));
            });
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.isRoot())
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.pressBack());
            awaitFocus(scenario);
            scenario.onActivity(activity -> {
                final EditText output = activity.findViewById(R.id.base_url);
                assertTrue("Back dismissal must keep editing focus on base_url", output.isFocused());
                assertEquals(8, output.getSelectionStart());
                assertEquals(15, output.getSelectionEnd());

                // Delete Original completely via Editable so native TextView Undo has a queued step while already empty.
                final View origToggle = activity.findViewById(R.id.original_toggle);
                if (origToggle != null && !activity.findViewById(R.id.original_edit).isShown()) origToggle.performClick();
                assertTrue(activity.findViewById(R.id.original_edit).performClick());
                final EditText source = activity.findViewById(R.id.original_url);
                source.requestFocus();
                source.getText().delete(0, source.length());
                assertEquals("", source.getText().toString());
            });

            // Confirm Clear while Original is already empty -> native Ctrl+Z Undo must NOT restore discarded text.
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.clear_link))
                    .perform(androidx.test.espresso.action.ViewActions.scrollTo(),
                            androidx.test.espresso.action.ViewActions.click());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button1))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click());
            awaitFocus(scenario);

            final android.os.Bundle repopulatedBundle = new android.os.Bundle();
            scenario.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.clean_choose_link).getVisibility());
                final EditText source = activity.findViewById(R.id.original_url);
                assertEquals("", source.getText().toString());
                source.onTextContextMenuItem(android.R.id.undo);
                assertEquals("Native Undo must not recover discarded source after Clear",
                        "", source.getText().toString());

                // Enter an unrelated URL, commit, collapse Parameters, and verify Reset does not auto-expand it.
                source.setText("https://seznam.cz/?utm_source=1");
                assertTrue(activity.findViewById(R.id.entry_check).performClick());
                assertEquals(View.GONE, activity.findViewById(R.id.clean_choose_link).getVisibility());
                assertOutput(activity, "https://seznam.cz/");
                assertTrue(activity.findViewById(R.id.action_detail).performClick());
                assertEquals(View.GONE, activity.findViewById(R.id.dynamicLayout).getVisibility());
                assertTrue(activity.findViewById(R.id.action_refresh).performClick());
                assertEquals("Reset after clearing external share must keep collapsed Parameters collapsed",
                        View.GONE, activity.findViewById(R.id.dynamicLayout).getVisibility());
            });

            // Live recreation preserves cleared state, hides Choose link, and keeps Reset behavior identical.
            scenario.recreate();
            awaitFocus(scenario);
            scenario.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.clean_choose_link).getVisibility());
                assertOutput(activity, "https://seznam.cz/");
                assertEquals(View.GONE, activity.findViewById(R.id.dynamicLayout).getVisibility());
                assertTrue(activity.findViewById(R.id.action_refresh).performClick());
                assertEquals(View.GONE, activity.findViewById(R.id.dynamicLayout).getVisibility());

                // Save repopulated cleared state and verify process-death restore with original ACTION_SEND intent.
                InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(activity, repopulatedBundle);
                assertTrue(repopulatedBundle.getBoolean("cleaning.cleared"));
                final var restoredPopulated = PurlActivity.restoreEditor(sharedIntent, repopulatedBundle, null);
                assertTrue(restoredPopulated.cleared());
                org.junit.Assert.assertNull(restoredPopulated.message());
                assertTrue(restoredPopulated.links().isEmpty());
                assertEquals("https://seznam.cz/?utm_source=1", restoredPopulated.session().state().source);
                activity.finish();
            });
        }

        // Separately verify empty cleared state survives process-death restore with original ACTION_SEND intent.
        final android.os.Bundle emptyBundle = new android.os.Bundle();
        try (ActivityScenario<PurlActivity> emptyScenario = ActivityScenario.launch(sharedIntent)) {
            awaitFocus(emptyScenario);
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(R.id.clear_link))
                    .perform(androidx.test.espresso.action.ViewActions.scrollTo(),
                            androidx.test.espresso.action.ViewActions.click());
            androidx.test.espresso.Espresso.onView(androidx.test.espresso.matcher.ViewMatchers.withId(android.R.id.button1))
                    .inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog())
                    .perform(androidx.test.espresso.action.ViewActions.click());
            awaitFocus(emptyScenario);
            emptyScenario.onActivity(activity -> {
                InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(activity, emptyBundle);
                assertTrue(emptyBundle.getBoolean("cleaning.cleared"));
                assertTrue(emptyBundle.getBoolean("cleaning.entry"));
                final var restoredEmpty = PurlActivity.restoreEditor(sharedIntent, emptyBundle, null);
                assertTrue(restoredEmpty.cleared());
                org.junit.Assert.assertNull(restoredEmpty.message());
                assertTrue(restoredEmpty.links().isEmpty());
                assertEquals("", restoredEmpty.session().state().source);
                activity.finish();
            });
        }
    }
}
