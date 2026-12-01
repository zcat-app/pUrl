package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

/**
 * Cycle 9 coverage cells the cycle-8 review listed as missing, each the production Activity in both skins (the matrix renders both), with the matrix's fit/target assertions:
 * Czech/Spanish warnings (edited output) and no-parameters at 130%/150%, dark at 130%/150%, the wide pane's error/no-parameters/edited/Original-editing states, and the route sheets
 * at the compact window (320x480 at 200%). Host renders only (they do not prove device glyphs).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle9CoverageHostTest {
    static final ActualCleaningHostTest.Scenario EDITED = (activity, name) -> {
        final var output = (EditText) activity.findViewById(R.id.base_url);
        output.setText(output.getText() + "&manual=1");
        assertEquals(name + ": the edited-output warning", View.VISIBLE, activity.findViewById(R.id.cleaning_output_explanation).getVisibility());
    };
    static final ActualCleaningHostTest.Scenario NO_PARAMS = ActualCleaningHostTest::assertNoParameters;
    static final ActualCleaningHostTest.Scenario ERROR = (activity, name) -> {
        ((EditText) activity.findViewById(R.id.base_url)).setText("");
        activity.findViewById(R.id.action_copy).performClick();
        assertTrue(name + ": the error is shown", activity.findViewById(R.id.cleaning_input_feedback).isShown());
    };
    static final ActualCleaningHostTest.Scenario ORIGINAL_EDITING = (activity, name) -> {
        activity.findViewById(R.id.original_edit).performClick();
        assertTrue(name + ": the editable original is shown", activity.findViewById(R.id.original_url).isShown());
        assertFalse(name + ": the read-only original is hidden", activity.findViewById(R.id.original_view).isShown());
    };

    @Test public void dismissingTheEditWarningKeepsValidationAndTheOriginalLinkExplanation() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 1, skin, Appearance.Mode.LIGHT);
            final var intent = new Intent(application, PurlActivity.class)
                    .putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            final var controller = Robolectric.buildActivity(PurlActivity.class, intent).setup();
            try {
                PurlActivity activity = controller.get();
                EditText output = activity.findViewById(R.id.base_url);
                assertFalse(skin.toString(), output.isActivated());
                output.setText("");
                assertTrue(skin.toString(), output.isActivated());
                final View dismiss = activity.findViewById(R.id.cleaning_dismiss_output_warning);
                assertTrue(skin.toString(), dismiss.isShown());
                assertTrue(skin.toString(), dismiss.performClick());
                assertFalse(skin.toString(), dismiss.isShown());
                assertTrue(skin.toString(), output.isActivated());
                assertTrue(skin.toString(), activity.findViewById(R.id.cleaning_input_feedback).isShown());
                controller.recreate();
                activity = controller.get();
                output = activity.findViewById(R.id.base_url);
                assertFalse(skin.toString(), activity.findViewById(R.id.cleaning_dismiss_output_warning).isShown());
                assertTrue(skin.toString(), output.isActivated());
                final TextView detail = activity.findViewById(R.id.cleaning_output_warning_detail);
                if (!detail.isShown()) activity.findViewById(R.id.original_toggle).performClick();
                assertTrue(skin.toString(), detail.isShown());
                assertEquals(skin.toString(), activity.getString(R.string.cleaning_direct_output_warning), detail.getText().toString());
                output.setText("https://example.invalid/edited");
                assertTrue(skin.toString(), activity.findViewById(R.id.cleaning_dismiss_output_warning).isShown());
                assertFalse(skin.toString(), output.isActivated());
                assertFalse(skin.toString(), detail.isShown());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void undoAcrossRecreationRestoresDismissalAndTheOriginalLinkExplanation() {
        final Application application = ApplicationProvider.getApplicationContext();
        final String first = "https://example.invalid/first";
        final String second = "https://example.invalid/second";
        for (var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 1, skin, Appearance.Mode.LIGHT);
            final var intent = new Intent(application, PurlActivity.class)
                    .putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            final var controller = Robolectric.buildActivity(PurlActivity.class, intent).setup();
            try {
                PurlActivity activity = controller.get();
                final EditText output = activity.findViewById(R.id.base_url);
                output.setText(first);
                assertTrue(skin.toString(), activity.findViewById(R.id.cleaning_dismiss_output_warning).performClick());
                assertFalse(skin.toString(), activity.findViewById(R.id.cleaning_output_notice).isShown());
                output.setText(second);
                assertTrue(skin.toString(), activity.findViewById(R.id.cleaning_output_notice).isShown());

                controller.recreate();
                activity = controller.get();
                assertEquals(second, activity.<EditText>findViewById(R.id.base_url).getText().toString());
                assertTrue(skin.toString(), activity.findViewById(R.id.cleaning_output_notice).isShown());
                assertTrue(skin.toString(), activity.findViewById(R.id.action_undo).performClick());
                assertDismissedRestoredEdit(activity, first);

                controller.recreate();
                assertDismissedRestoredEdit(controller.get(), first);
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static void assertDismissedRestoredEdit(PurlActivity activity, String expected) {
        assertEquals(expected, activity.<EditText>findViewById(R.id.base_url).getText().toString());
        assertFalse(activity.findViewById(R.id.cleaning_output_notice).isShown());
        if (!activity.findViewById(R.id.original_source).isShown()) {
            assertTrue(activity.findViewById(R.id.original_toggle).performClick());
        }
        final TextView explanation = activity.findViewById(R.id.cleaning_output_warning_detail);
        assertTrue(explanation.isShown());
        assertEquals(activity.getString(R.string.cleaning_direct_output_warning), explanation.getText().toString());
    }

    @Test public void clearWarningTextUsesTheFullWidthBelowTheCloseButtonAtLargeText() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (int profile : new int[]{0, 1, 2}) {
            ActualCleaningHostTest.select(application, "en", profile, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var intent = new Intent(application, PurlActivity.class)
                    .putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN);
            final var controller = Robolectric.buildActivity(PurlActivity.class, intent).setup();
            try {
                final var activity = controller.get();
                EDITED.run(activity, "profile " + profile);
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                final TextView body = activity.findViewById(R.id.cleaning_output_explanation);
                final View dismiss = activity.findViewById(R.id.cleaning_dismiss_output_warning);
                final View notice = activity.findViewById(R.id.cleaning_output_notice);
                final int minTarget = Math.round(48 * dismiss.getResources().getDisplayMetrics().density);
                assertTrue(dismiss.getWidth() >= minTarget && dismiss.getHeight() >= minTarget);
                assertEquals(activity.getString(R.string.cleaning_direct_output_warning), body.getText().toString());
                if (profile == 0) {
                    assertEquals(dismiss.getTop(), body.getTop());
                    assertTrue(body.getRight() <= dismiss.getLeft());
                } else {
                    assertTrue(body.getTop() >= dismiss.getBottom());
                    assertEquals(notice.getPaddingLeft(), body.getLeft());
                    assertEquals(notice.getWidth() - notice.getPaddingRight(), body.getRight());
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    @Test public void czechAndSpanishWarningsAndNoParametersAt130And150() throws Exception {
        ActualCleaningHostTest.matrix("c9-edited", new int[]{6, 7}, new int[]{}, ActualCleaningHostTest.CLEAN, false, EDITED, new String[]{"cs", "es"});
        ActualCleaningHostTest.matrix("c9-noparams", new int[]{6, 7}, new int[]{}, ActualCleaningHostTest.NO_PARAMS, false, NO_PARAMS, new String[]{"cs", "es"});
    }

    @Test public void darkAt130And150() throws Exception {
        ActualCleaningHostTest.matrix("c9-clean", new int[]{}, new int[]{6, 7}, ActualCleaningHostTest.CLEAN, false, null, new String[]{"ru", "cs"});
        ActualCleaningHostTest.matrix("c9-edited", new int[]{}, new int[]{6, 7}, ActualCleaningHostTest.CLEAN, false, EDITED, new String[]{"es"});
        ActualCleaningHostTest.matrix("c9-noparams", new int[]{}, new int[]{7}, ActualCleaningHostTest.NO_PARAMS, false, NO_PARAMS, new String[]{"en"});
    }

    @Test public void widePaneErrorNoParametersEditedAndOriginalEditing() throws Exception {
        ActualCleaningHostTest.matrix("c9-error", new int[]{3}, new int[]{}, ActualCleaningHostTest.CLEAN, false, ERROR, new String[]{"en", "ru"});
        ActualCleaningHostTest.matrix("c9-noparams", new int[]{3}, new int[]{}, ActualCleaningHostTest.NO_PARAMS, false, NO_PARAMS, new String[]{"en", "cs"});
        ActualCleaningHostTest.matrix("c9-edited", new int[]{3}, new int[]{}, ActualCleaningHostTest.CLEAN, false, EDITED, new String[]{"en", "es"});
        ActualCleaningHostTest.matrix("c9-original-editing", new int[]{3}, new int[]{}, ActualCleaningHostTest.CLEAN, false, ORIGINAL_EDITING, new String[]{"en", "ru"});
    }

    /**
     * The wide pane (100% and 200%), both skins: an already clean link is one centred column of the single-column width (the tablet designs), the normal state keeps the two
     * panes, and an edit that brings the parameters head (Undo/Reset) back restores the two panes in the same Activity.
     */
    @Test public void widePaneAlreadyCleanLinkIsOneCentredColumnAndTwoPanesReturn() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (int profile : new int[]{3, 4}) for (var skin : Appearance.Skin.values()) {
            final String cell = skin + " profile " + profile;
            ActualCleaningHostTest.select(application, "en", profile, skin, Appearance.Mode.LIGHT);
            var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.NO_PARAMS)).setup();
            try {
                final PurlActivity activity = controller.get();
                final View content = activity.findViewById(android.R.id.content);
                ActualCleaningHostTest.layoutContent(content, profile);
                final View pane = activity.findViewById(R.id.cleaning_scroll), group = activity.findViewById(R.id.clean_result_group);
                assertEquals(cell + ": the empty parameters pane is not drawn", View.GONE, pane.getVisibility());
                final View column = (View) group.getParent();
                final float density = activity.getResources().getDisplayMetrics().density;
                final int max = activity.getResources().getDimensionPixelSize(skin == Appearance.Skin.ZORRO ? R.dimen.e_column_max : R.dimen.b_column_max);
                assertEquals(cell + ": the single-column width", Math.min(column.getWidth() - column.getPaddingLeft() - column.getPaddingRight(), max), group.getWidth());
                assertEquals(cell + ": centred", group.getLeft() - column.getPaddingLeft(), column.getWidth() - column.getPaddingRight() - group.getRight(), 1);
                assertTrue(cell + ": the result column is shown", ((ViewGroup) group).getChildAt(0).isShown());
                final var output = (EditText) activity.findViewById(R.id.base_url);
                output.setText(output.getText() + "x");
                ActualCleaningHostTest.layoutContent(content, profile);
                assertEquals(cell + ": the edit shows the parameters head, so the two panes return", View.VISIBLE, pane.getVisibility());
                assertTrue(cell + ": wider than one column again", group.getWidth() > max || group.getWidth() == column.getWidth() - column.getPaddingLeft() - column.getPaddingRight());
                assertTrue(cell + ": " + density, density > 0);
            } finally { controller.pause().stop().destroy(); }
            controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN)).setup();
            try {
                assertEquals(cell + ": parameters keep the two panes", View.VISIBLE, controller.get().findViewById(R.id.cleaning_scroll).getVisibility());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** The route sheet at the compact window in both skins: Czech and Russian, direct and the forced I2P route; confirm and Cancel inside the window, the confirm one line. */
    @Test public void compactRouteSheetsInBothSkins() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final var output = ActualCleaningHostTest.output();
        final int profile = 2;
        int cells = 0;
        for (var skin : Appearance.Skin.values()) for (String locale : new String[]{"cs", "ru"}) for (String url : new String[]{ActualCleaningHostTest.CLEAN, "http://synthetic.i2p/page?utm_source=a&id=3"}) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.LIGHT);
            final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, url)).setup();
            try {
                final PurlActivity activity = controller.get();
                final View trigger = skin == Appearance.Skin.ZORRO ? activity.findViewById(R.id.action_preview) : activity.findViewById(R.id.editor_route);
                assertNotNull(trigger);
                assertTrue(trigger.performClick());
                final var dialog = ShadowDialog.getLatestDialog();
                assertNotNull(dialog);
                final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                ActualCleaningCycle7HostTest.layoutWindow(dialog, w, h);
                final View decor = dialog.getWindow().getDecorView();
                final String cell = skin + " " + locale + " " + (url.contains("i2p") ? "i2p" : "direct");
                for (final int id : new int[]{R.id.route_sheet_confirm, R.id.route_sheet_cancel}) {
                    final View action = dialog.findViewById(id);
                    final var box = ActualCleaningCycle7HostTest.inWindow(action, decor);
                    assertTrue(cell + ": action inside the window " + box, box.left >= 0 && box.top >= 0 && box.right <= w && box.bottom <= h);
                    assertTrue(cell + ": a 48dp target", box.height() >= 96);
                }
                final var confirm = (TextView) dialog.findViewById(R.id.route_sheet_confirm);
                assertEquals(cell + ": the confirm label is one line", 1, confirm.getLayout().getLineCount());
                ActualCleaningCycle7HostTest.savePng(dialog, w, h, skin.name().toLowerCase() + "-light-" + locale + "-" + profile + "-c9-route-" + (url.contains("i2p") ? "i2p" : "direct"));
                dialog.dismiss();
                cells++;
            } finally { controller.pause().stop().destroy(); }
        }
        assertEquals(8, cells);
        assertTrue(output.isDirectory());
    }
}
