package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Selection;
import android.text.Spannable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.ViewUtils;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

/**
 * Cycle 8 coverage cells the cycle-7 review listed as missing: the phone at 130% and 150% text (both skins, light and dark, four locales distributed over hard states), the sheets at
 * those sizes, and the ACTIVE-selection state of the Original in the wide pane (both skins) with its restored state. Every cell is the production Activity; host renders only.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle8ProfilesHostTest {
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};

    @Test public void fontScale130And150StatesRenderAndFit() throws Exception {
        final int[] both = {6, 7};
        ActualCleaningHostTest.matrix("clean", both, new int[]{6}, ActualCleaningHostTest.CLEAN, false, null, new String[]{"en", "ru"});
        ActualCleaningHostTest.matrix("clean", both, new int[]{}, ActualCleaningHostTest.CLEAN, false, null, new String[]{"cs", "es"});
        ActualCleaningHostTest.matrix("rule", both, new int[]{7}, ActualCleaningHostTest.RULE, false, null, new String[]{"cs", "ru"});
        ActualCleaningHostTest.matrix("noparams", both, new int[]{}, ActualCleaningHostTest.NO_PARAMS, false, null, new String[]{"es", "en"});
        ActualCleaningHostTest.matrix("error", both, new int[]{7}, ActualCleaningHostTest.CLEAN, false, (activity, name) -> {
            ((android.widget.EditText) activity.findViewById(R.id.base_url)).setText("");
            activity.findViewById(R.id.action_copy).performClick();
            assertTrue(name + ": the error is shown", activity.findViewById(R.id.cleaning_error_text).isShown());
        }, new String[]{"ru", "cs"});
        ActualCleaningHostTest.matrix("edited", both, new int[]{}, ActualCleaningHostTest.CLEAN, false, (activity, name) -> {
            final var output = (android.widget.EditText) activity.findViewById(R.id.base_url);
            output.setText(output.getText() + "&manual=1");
            assertEquals(name, View.VISIBLE, activity.findViewById(R.id.cleaning_output_explanation).getVisibility());
        }, new String[]{"es", "en"});
    }

    private static void draw(View root, int w, int h, int profileWidthDp, String name, File output) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, w, root.getMeasuredHeight());
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
        root.layout(0, 0, w, root.getMeasuredHeight());
        ActualCleaningHostTest.settle(root);
        ActualCleaningHostTest.assertFits(root, name, profileWidthDp, false);
        final var bitmap = Bitmap.createBitmap(w, Math.max(1, root.getMeasuredHeight()), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        try (var stream = new FileOutputStream(new File(output, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)); }
        finally { bitmap.recycle(); }
    }

    /** The explanation sheet and the route sheet at 130% and 150%, both skins; locales distributed so that every locale is on both sheets at some size. */
    @Test public void fontScale130And150SheetsRenderAndFit() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = ActualCleaningHostTest.output();
        final String[] explainLocale = {"en", "es"}, routeLocale = {"cs", "ru"};
        for (int profile : new int[]{6, 7}) for (var skin : Appearance.Skin.values()) for (int which = 0; which < 2; which++) {
            final String explainLoc = explainLocale[(profile + which) % 2], routeLoc = routeLocale[(profile + which) % 2];
            // explanation sheet
            ActualCleaningHostTest.select(application, explainLoc, profile, skin, Appearance.Mode.LIGHT);
            var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, which == 0 ? ActualCleaningHostTest.CLEAN : ActualCleaningHostTest.RULE)).setup();
            try {
                final PurlActivity activity = controller.get();
                final View why = CleaningTestRows.reveal(activity, 0).findViewById(R.id.parameter_why);
                assertNotNull(why);
                why.performClick();
                final var dialog = ShadowDialog.getLatestDialog();
                assertNotNull(dialog);
                final String name = skin.name().toLowerCase() + "-light-" + explainLoc + "-" + profile + "-c8-explain-" + (which == 0 ? "default" : "rule");
                draw(dialog.getWindow().getDecorView(), ActualCleaningHostTest.PROFILES[profile][0] * 2, ActualCleaningHostTest.PROFILES[profile][1] * 2, ActualCleaningHostTest.PROFILES[profile][0], name, output);
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
            // route sheet
            ActualCleaningHostTest.select(application, routeLoc, profile, skin, Appearance.Mode.LIGHT);
            controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, which == 0 ? ActualCleaningHostTest.CLEAN : "http://synthetic.i2p/page?utm_source=a&id=3")).setup();
            try {
                final PurlActivity activity = controller.get();
                final View trigger = skin == Appearance.Skin.ZORRO ? activity.findViewById(R.id.action_preview) : activity.findViewById(R.id.editor_route);
                assertNotNull(trigger);
                assertTrue(trigger.performClick());
                final var dialog = ShadowDialog.getLatestDialog();
                assertNotNull(dialog);
                final String name = skin.name().toLowerCase() + "-light-" + routeLoc + "-" + profile + "-c8-route-" + (which == 0 ? "direct" : "i2p");
                draw(dialog.getWindow().getDecorView(), ActualCleaningHostTest.PROFILES[profile][0] * 2, ActualCleaningHostTest.PROFILES[profile][1] * 2, ActualCleaningHostTest.PROFILES[profile][0], name, output);
                dialog.dismiss();
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /** The Original in the wide pane with a word selected (the gesture), and again after the selection ended: both drawn, both skins. */
    @Test public void activeAndRestoredSelectionRenderInTheWidePane() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = ActualCleaningHostTest.output();
        final String url = ActualCleaningHostTest.CLEAN + "&" + "campaign=segment_name.part-two&".repeat(6) + "needle=1";
        for (var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 3, skin, Appearance.Mode.LIGHT);
            final var controller = ActualCleaningCycle5HostTest.launch(application, ViewUtils.URL_TO_PROCESS, url);
            try {
                final PurlActivity activity = controller.get();
                ActualCleaningCycle5HostTest.layout(activity, 3, 3);
                final var original = (UrlTextView) activity.findViewById(R.id.original_view);
                assertTrue(original.isShown());
                final View content = activity.findViewById(android.R.id.content);
                final String text = original.getText().toString();
                ActualCleaningHostTest.capture(activity, content, 3, new File(output, skin.name().toLowerCase() + "-light-en-3-c8-selection-0-inactive.png"));
                final int target = text.indexOf("needle") + 2;
                final var g = new ActualCleaningCycle8GestureHostTest.Gesture(original, ActualCleaningCycle8GestureHostTest.touchOf(original, target)).alone().hold();
                assertEquals("needle", ActualCleaningCycle8GestureHostTest.selected(original));
                assertTrue(UrlBreaks.isPlainDisplay(original));
                ActualCleaningCycle5HostTest.layout(activity, 3, 1);
                ActualCleaningHostTest.capture(activity, content, 3, new File(output, skin.name().toLowerCase() + "-light-en-3-c8-selection-1-active.png"));
                g.up(0, 0);
                ActualCleaningCycle8GestureHostTest.idle();
                Selection.setSelection((Spannable) original.getText(), 0);
                ActualCleaningCycle8GestureHostTest.idle();
                assertFalse(UrlBreaks.isPlainDisplay(original));
                ActualCleaningCycle5HostTest.layout(activity, 3, 3);
                ActualCleaningHostTest.capture(activity, content, 3, new File(output, skin.name().toLowerCase() + "-light-en-3-c8-selection-2-restored.png"));
            } finally { controller.pause().stop().destroy(); }
        }
    }

    /**
     * The expanded explanation sheet in DARK at the compact window (320x480 at 200%), both skins, two locales: inside the window, Done a whole 48dp target inside the sheet, the body viewport
     * clear of Done, the body scrolling to its last row (top and bottom images saved), and a real touch on Done dismissing the sheet. The cycle-7 batch of this check was light only.
     */
    @Test public void darkCompactExplainSheetKeepsDoneInsideAndTheWholeBodyReachable() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final int profile = 2;
        int cells = 0;
        for (var skin : Appearance.Skin.values()) for (String locale : new String[]{"ru", "es"}) {
            ActualCleaningHostTest.select(application, locale, profile, skin, Appearance.Mode.DARK);
            final var controller = Robolectric.buildActivity(PurlActivity.class, new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.CLEAN)).setup();
            try {
                final PurlActivity activity = controller.get();
                final String cell = skin + " dark " + locale;
                CleaningTestRows.reveal(activity, 0).findViewById(R.id.parameter_why).performClick();
                final var dialog = ShadowDialog.getLatestDialog();
                final int w = ActualCleaningHostTest.PROFILES[profile][0] * 2, h = ActualCleaningHostTest.PROFILES[profile][1] * 2;
                ActualCleaningCycle7HostTest.layoutWindow(dialog, w, h);
                final View decor = dialog.getWindow().getDecorView();
                final View frame = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
                final var sheet = ActualCleaningCycle7HostTest.inWindow(frame, decor);
                assertTrue(cell + ": the sheet lies inside the window " + sheet, sheet.left >= 0 && sheet.top >= 0 && sheet.right <= w && sheet.bottom <= h);
                final View done = dialog.findViewById(R.id.explain_done);
                final var doneBox = ActualCleaningCycle7HostTest.inWindow(done, decor);
                assertTrue(cell + ": Done lies completely inside the window " + doneBox, doneBox.left >= 0 && doneBox.top >= 0 && doneBox.right <= w && doneBox.bottom <= h);
                assertTrue(cell + ": Done is a 48dp target", doneBox.height() >= 96);
                assertTrue(cell + ": Done is inside the sheet", doneBox.top >= sheet.top && doneBox.bottom <= sheet.bottom);
                final var scroll = ActualCleaningCycle7HostTest.findNested(frame);
                final var column = (ViewGroup) scroll.getChildAt(0);
                final var viewport = ActualCleaningCycle7HostTest.inWindow(scroll, decor);
                assertTrue(cell + ": the body viewport does not overlap Done", viewport.bottom <= doneBox.top);
                scroll.scrollTo(0, 0);
                org.robolectric.shadows.ShadowLooper.idleMainLooper();
                ActualCleaningCycle7HostTest.savePng(dialog, w, h, "c8-" + skin.name().toLowerCase() + "-dark-" + locale + "-" + profile + "-explain-top");
                final int overflow = column.getHeight() - scroll.getHeight();
                assertTrue(cell + ": at 200% in 320x480 the body does scroll (the check is meaningful)", overflow > 0);
                scroll.scrollTo(0, overflow);
                org.robolectric.shadows.ShadowLooper.idleMainLooper();
                assertEquals(cell + ": the body scrolls to its end", overflow, scroll.getScrollY());
                final var last = ActualCleaningCycle7HostTest.inWindow(column.getChildAt(column.getChildCount() - 1), decor);
                assertTrue(cell + ": the last body row is inside the viewport at the end " + last + " in " + viewport, last.bottom <= viewport.bottom + 1 && last.bottom > viewport.top);
                assertEquals(cell + ": Done stays where it is while the body scrolls", doneBox, ActualCleaningCycle7HostTest.inWindow(done, decor));
                ActualCleaningCycle7HostTest.savePng(dialog, w, h, "c8-" + skin.name().toLowerCase() + "-dark-" + locale + "-" + profile + "-explain-bottom");
                final long now = android.os.SystemClock.uptimeMillis();
                final float x = doneBox.exactCenterX(), y = doneBox.exactCenterY();
                decor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0));
                decor.dispatchTouchEvent(android.view.MotionEvent.obtain(now, now + 60, android.view.MotionEvent.ACTION_UP, x, y, 0));
                org.robolectric.shadows.ShadowLooper.idleMainLooper(600, java.util.concurrent.TimeUnit.MILLISECONDS);
                assertFalse(cell + ": a real touch on Done dismissed the sheet", dialog.isShowing());
                cells++;
            } finally { controller.pause().stop().destroy(); }
        }
        assertEquals(4, cells);
    }
}
