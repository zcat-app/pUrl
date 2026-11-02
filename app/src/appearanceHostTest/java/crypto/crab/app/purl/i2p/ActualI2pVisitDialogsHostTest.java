package crypto.crab.app.purl.i2p;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/**
 * The Start and Stop confirmations of the I2P visit screen, built by the PRODUCTION {@link I2pVisitDialogs} builders and
 * decorated by the same {@code decorate} call I2pVisitActivity makes after {@code ScreenCapturePolicy.showDialog}. The
 * listeners are trapped recorders: nothing starts or stops, and no controller, owner, route or naming exists on the host.
 * Asserts the exact message/checkbox/button contract the device tests rely on, plus real bounds; it proves composition only.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualI2pVisitDialogsHostTest {
    private static final String URL = "http://stats.i2p/cgi-bin/newhosts.cgi?synthetic=a-very-long-query-value-that-needs-its-own-wrapping-0123456789abcdef";

    @Test public void startAndStopConfirmationsKeepTheirContractAndFitEverySize() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/responsive-i2p-visit-dialog-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        int captures = 0;
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            final float[][] profiles = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}, {900, 600, 2}};
            final String[] names = {"phone", "font200", "compact320x480-font200", "wide", "wide-font200"};
            for (int p = 0; p < profiles.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + (int) profiles[p][0] + "dp-h" + (int) profiles[p][1] + "dp-"
                        + (p >= 3 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profiles[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                    controller.setup();
                    try {
                        final AppearanceActivity host = controller.get();
                        final boolean zorro = skin == Appearance.Skin.ZORRO;
                        for (String which : new String[]{"start", "stop"}) {
                            final List<String> dispatched = new ArrayList<>();
                            final AlertDialog dialog;
                            CheckBox identity = null;
                            if (which.equals("start")) {
                                final var start = I2pVisitDialogs.start(host, URL, checked -> dispatched.add("start:" + checked));
                                dialog = start.dialog(); identity = start.identity();
                            } else dialog = I2pVisitDialogs.stop(host, () -> dispatched.add("stop"));
                            ScreenCapturePolicy.showDialog(dialog, host);
                            I2pVisitDialogs.decorate(dialog, host, which.equals("stop"));
                            final String name = skin.name().toLowerCase() + "-" + mode.name().toLowerCase() + "-" + locale + "-" + names[p] + "-" + which;
                            final float density = host.getResources().getDisplayMetrics().density;
                            final int w = Math.round(profiles[p][0] * density), h = Math.round(profiles[p][1] * density);
                            final View decor = dialog.getWindow().getDecorView();
                            final int dialogWidth = dialog.getWindow().getAttributes().width;
                            decor.measure(View.MeasureSpec.makeMeasureSpec(dialogWidth, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST));
                            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
                            // Zorro's stack-when-needed decision runs in a layout listener (as on a device); a second pass lays out its result.
                            settle(decor, dialogWidth, h);
                            // ----- exact contract (device tests read these) -----
                            final String notice = host.getString(which.equals("start") ? R.string.i2p_visit_resource_notice : R.string.i2p_visit_stop_shared);
                            final List<TextView> bodies = new ArrayList<>();
                            if (which.equals("start")) {
                                // Start's disclosure is three real views with their own complete text; there is no second copy in a message widget.
                                final TextView destination = decor.findViewById(R.id.i2p_visit_dialog_destination), body = decor.findViewById(R.id.i2p_visit_dialog_notice);
                                assertNotNull(name + ": destination view", destination); assertNotNull(name + ": notice view", body);
                                assertEquals(name + ": the exact destination", URL, destination.getText().toString());
                                assertEquals(name + ": the full resource notice", notice, body.getText().toString());
                                final View message = decor.findViewById(android.R.id.message);
                                assertTrue(name + ": no hidden message copy", message == null || message.getVisibility() == View.GONE && ((TextView) message).getText().length() == 0);
                                assertTrue(name + ": the destination is a boxed view with a background", destination.getBackground() != null);
                                // Order: Zorro destination, consent, notice; Clear destination, notice, consent (each wholly below the one before).
                                final View first = zorro ? identity : body, second = zorro ? body : identity;
                                assertTrue(name + ": destination precedes the next block", bottomIn(decor, destination) <= topIn(decor, first) + 1);
                                assertTrue(name + ": template order of consent and notice", bottomIn(decor, first) <= topIn(decor, second) + 1);
                                for (TextView prose : new TextView[] {body, identity}) {
                                    assertEquals(name + ": long words break at syllables with a hyphen, not mid-word", android.text.Layout.HYPHENATION_FREQUENCY_FULL, prose.getHyphenationFrequency());
                                    assertEquals(name + ": prose uses the quality line breaker", android.graphics.text.LineBreaker.BREAK_STRATEGY_HIGH_QUALITY, prose.getBreakStrategy());
                                }
                                bodies.add(destination); bodies.add(body);
                            } else {
                                final TextView message = decor.findViewById(android.R.id.message);
                                assertNotNull(name + ": message", message);
                                assertEquals(name + ": Stop's message is exactly i2p_visit_stop_shared, no prefix, suffix or hidden character", notice, message.getText().toString());
                                final int spans = message.getText() instanceof Spanned sp ? sp.getSpans(0, message.getText().length(), Object.class).length : 0;
                                assertEquals(name + ": Clear sets its last sentence apart with display spans; Zorro's message is plain", !zorro, spans > 0);
                                assertNull(name + ": no identity choice on Stop", decor.findViewById(R.id.i2p_first_identity_consent));
                                bodies.add(message);
                            }
                            // The kicker is its own view with its info icon (Zorro only), never text inside the message.
                            final View kickerRow = decor.findViewById(R.id.i2p_visit_dialog_kicker);
                            assertEquals(name + ": the kicker exists on Zorro only", zorro, kickerRow != null);
                            if (zorro) {
                                final var kicker = (TextView) ((ViewGroup) kickerRow).getChildAt(1);
                                assertEquals(name + ": kicker text", host.getString(which.equals("start") ? R.string.i2p_visit_start_kicker : R.string.i2p_visit_stop_kicker), kicker.getText().toString());
                                assertNotNull(name + ": kicker has its info icon", ((ImageView) ((ViewGroup) kickerRow).getChildAt(0)).getDrawable());
                                assertTrue(name + ": the kicker sits above the title", kickerRow.getTop() < decor.findViewById(R.id.title_template).getTop() + 1
                                        && ((View) kickerRow.getParent()).getId() == R.id.topPanel);
                                assertEquals(name + ": kicker wholly laid out", kicker.getText().length(), kicker.getLayout().getLineEnd(kicker.getLineCount() - 1));
                                final View label = decor.findViewById(R.id.i2p_visit_dialog_destination_label);
                                assertEquals(name + ": Zorro labels the destination chip on Start only", which.equals("start"), label != null);
                                if (label != null) assertEquals(name + ": chip label", host.getString(R.string.i2p_visit_destination_label, host.getString(R.string.destination_eepsite)), ((TextView) label).getText().toString());
                            }
                            if (identity != null) {
                                assertSame(name + ": the checkbox keeps its id inside the dialog", identity, decor.findViewById(R.id.i2p_first_identity_consent));
                                assertFalse(name + ": first identity is unchecked", identity.isChecked());
                                assertEquals(name + ": the complete consent sentence", host.getString(R.string.i2p_first_identity_consent), identity.getText().toString());
                                final boolean bold = identity.getText() instanceof Spanned sp && sp.getSpans(0, identity.getText().length(), StyleSpan.class).length > 0;
                                assertEquals(name + ": Clear sets the first sentence apart; Zorro keeps the plain sentence", !zorro, bold);
                                assertTrue(name + ": checkbox keeps a 48dp target", identity.getHeight() >= Math.round(48 * density) - 1);
                                assertEquals(name + ": the checkbox is top-aligned with its sentence", Gravity.TOP, identity.getGravity() & Gravity.VERTICAL_GRAVITY_MASK);
                                final android.text.Layout layout = identity.getLayout();
                                assertEquals(name + ": whole sentence is laid out", identity.getText().length(), layout.getLineEnd(layout.getLineCount() - 1));
                            }
                            for (TextView body : bodies) {
                                assertEquals(name + ": body wholly laid out", body.getText().length(), body.getLayout().getLineEnd(body.getLineCount() - 1));
                                for (int line = 0; line < body.getLineCount(); line++) assertEquals(name + ": body not ellipsized", 0, body.getLayout().getEllipsisCount(line));
                            }
                            final TextView title = decor.findViewById(R.id.alertTitle);
                            assertEquals(name + ": title", host.getString(which.equals("start") ? R.string.i2p_visit_start_title
                                    : R.string.i2p_visit_stop_title), title.getText().toString());
                            assertEquals(name + ": no ellipsized title", 0, title.getLayout().getEllipsisCount(title.getLineCount() - 1));
                            assertEquals(name + ": title wholly laid out", title.getText().length(), title.getLayout().getLineEnd(title.getLineCount() - 1));
                            assertEquals(name + ": icon on Clear only", zorro ? View.GONE : View.VISIBLE,
                                    ((View) decor.findViewById(android.R.id.icon)).getVisibility());
                            final Button positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE), negative = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
                            for (Button button : new Button[]{positive, negative}) {
                                assertEquals(name + ": action visible", View.VISIBLE, button.getVisibility());
                                assertTrue(name + ": action keeps a 48dp target", button.getHeight() >= Math.round(48 * density) - 1);
                                assertTrue(name + ": action is inside the dialog", button.getWidth() > 0 && button.getRight() <= decor.getWidth());
                                assertTrue(name + ": action pinned in the first viewport", topIn(decor, button) >= 0 && bottomIn(decor, button) <= decor.getHeight());
                                final android.text.Layout layout = button.getLayout();
                                assertEquals(name + ": action label whole", button.getText().length(), layout.getLineEnd(layout.getLineCount() - 1));
                                for (int line = 0; line < layout.getLineCount(); line++) assertEquals(name + ": action not ellipsized", 0, layout.getEllipsisCount(line));
                            }
                            final boolean sideBySide = positive.getLeft() != negative.getLeft();
                            if (zorro) {
                                final boolean fits = positive.getLineCount() <= 1 && negative.getLineCount() <= 1;
                                assertEquals(name + ": Zorro's actions share a row while both labels fit one line, else stack full-width (lines " + positive.getLineCount() + "/" + negative.getLineCount() + ")", true, !fits ? !sideBySide : true);
                                if (sideBySide) assertTrue(name + ": a shared row never wraps a label", fits);
                                if (sideBySide) assertTrue(name + ": the command precedes Cancel", positive.getRight() <= negative.getLeft() + 1);
                                else assertTrue(name + ": stacked actions keep the command first and both full-width (pos "+positive.getLeft()+","+positive.getTop()+","+positive.getRight()+","+positive.getBottom()+" neg "+negative.getLeft()+","+negative.getTop()+","+negative.getRight()+","+negative.getBottom()+")", positive.getBottom() <= negative.getTop() + 1 && positive.getWidth() == negative.getWidth());
                            } else {
                                assertFalse(name + ": Clear stacks its filled command over a plain Cancel", sideBySide);
                                assertEquals(name + ": Clear's Cancel is a plain text action", 0, ((com.google.android.material.button.MaterialButton) negative).getStrokeWidth());
                            }
                            assertEquals(name+": one-word confirm",1,positive.getText().toString().trim().split("\\s+").length);
                            assertEquals(name+": confirm word fits whole",1,positive.getLineCount());
                            assertEquals(name + ": confirm label", host.getString(which.equals("start") ? R.string.i2p_visit_start_confirm
                                    : R.string.i2p_visit_stop_confirm), positive.getText().toString());
                            assertNotNull(name + ": confirm carries its icon", ((com.google.android.material.button.MaterialButton) positive).getIcon());
                            if (zorro) assertNotEquals(name + ": Zorro's title is not centred", android.view.Gravity.CENTER_HORIZONTAL, title.getGravity() & android.view.Gravity.HORIZONTAL_GRAVITY_MASK);
                            final var scroll = decor.findViewById(R.id.parentPanel).getParent();
                            assertTrue(name + ": the dialog scrolls when taller than the screen", scroll instanceof android.widget.ScrollView);
                            // ----- trapped dispatch: Cancel does nothing; Confirm dispatches exactly once with the checkbox value -----
                            negative.performClick();
                            org.robolectric.shadows.ShadowLooper.idleMainLooper(); // button listeners are delivered through the main looper
                            assertEquals(name + ": Cancel dispatches nothing", List.of(), dispatched);
                            if (identity != null) identity.setChecked(true);
                            positive.performClick();
                            org.robolectric.shadows.ShadowLooper.idleMainLooper();
                            assertEquals(name + ": Confirm dispatches once", List.of(which.equals("start") ? "start:true" : "stop"), dispatched);
                            // ----- raster -----
                            final AlertDialog shown = rebuild(host, which, URL);
                            ScreenCapturePolicy.showDialog(shown, host);
                            I2pVisitDialogs.decorate(shown, host, which.equals("stop"));
                            final View frame = shown.getWindow().getDecorView();
                            settle(frame, dialogWidth, h);
                            resolveButtonIcons(frame);
                            settle(frame, dialogWidth, h);
                            final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            final var canvas = new Canvas(bitmap);
                            canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                            canvas.translate((w - frame.getMeasuredWidth()) / 2f, Math.max(0, (h - frame.getMeasuredHeight()) / 2f));
                            frame.draw(canvas);
                            try (var stream = new FileOutputStream(new File(output, name + ".png"))) {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                            } finally { bitmap.recycle(); }
                            // Scrolled to the END of a dialog taller than the screen (checkbox, notice and both actions as a user reaches them),
                            // and for the compact profile also the whole natural-height dialog.
                            final var scroller = (android.widget.ScrollView) frame.findViewById(R.id.parentPanel).getParent();
                            final int range = Math.max(0, scroller.getChildAt(0).getHeight() - scroller.getHeight());
                            if (range > 0) {
                                scroller.scrollTo(0, range);
                                assertEquals(name + ": the dialog's end is reachable by scrolling", range, scroller.getScrollY());
                                final Button endPositive = shown.getButton(AlertDialog.BUTTON_POSITIVE), endNegative = shown.getButton(AlertDialog.BUTTON_NEGATIVE);
                                for (Button button : new Button[]{endPositive, endNegative}) {
                                    assertTrue(name + ": action stays pinned after body scrolling",
                                            topIn(frame, button) >= 0 && bottomIn(frame, button) <= frame.getHeight());
                                }
                                final var end = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                                final var endCanvas = new Canvas(end);
                                endCanvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                                endCanvas.translate((w - frame.getMeasuredWidth()) / 2f, Math.max(0, (h - frame.getMeasuredHeight()) / 2f));
                                frame.draw(endCanvas);
                                try (var stream = new FileOutputStream(new File(output, name + "-end.png"))) {
                                    assertTrue(end.compress(Bitmap.CompressFormat.PNG, 100, stream));
                                } finally { end.recycle(); }
                                scroller.scrollTo(0, 0);
                            }
                            if (p == 2) {
                                final var content = scroller.getChildAt(0);
                                final var full = Bitmap.createBitmap(Math.max(1, content.getWidth()), Math.max(1, content.getHeight()), Bitmap.Config.ARGB_8888);
                                final var fullCanvas = new Canvas(full);
                                fullCanvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
                                content.draw(fullCanvas);
                                try (var stream = new FileOutputStream(new File(output, name + "-full.png"))) {
                                    assertTrue(full.compress(Bitmap.CompressFormat.PNG, 100, stream));
                                } finally { full.recycle(); }
                            }
                            shown.dismiss();
                            captures++;
                        }
                    } finally { controller.pause().stop().destroy(); }
                }
            }
        }
        assertEquals(4 * 5 * 4 * 2, captures);
    }

    /**
     * Layout passes until every label has its layout: shared button helpers change hyphenation from a layout callback (as on a
     * device, where the next frame lays out again), which clears a TextView's layout until the next measure.
     */
    private static void settle(View root, int width, int height) {
        for (int pass = 0; pass < 4; pass++) {
            if (pass > 0) forceLayout(root); // a detached host does not propagate a child's request from inside a layout callback
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST));
            root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
            if (allLaidOut(root)) return;
        }
        fail("the dialog did not settle: " + unsettled(root));
    }
    private static void forceLayout(View view) {
        view.forceLayout();
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) forceLayout(group.getChildAt(i));
    }
    private static String unsettled(View view) {
        if (view.getVisibility() != View.VISIBLE) return "";
        if (view instanceof TextView text && text.getText().length() > 0 && text.getLayout() == null)
            return view.getClass().getSimpleName() + " id=" + view.getId() + " text=" + text.getText() + " hyph=" + text.getHyphenationFrequency();
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final String found = unsettled(group.getChildAt(i)); if (!found.isEmpty()) return found; }
        return "";
    }
    private static boolean allLaidOut(View view) {
        if (view.getVisibility() != View.VISIBLE) return true; // a hidden container (e.g. the unused message panel) is never laid out
        if (view instanceof TextView text && text.getVisibility() == View.VISIBLE && text.getText().length() > 0 && text.getLayout() == null) return false;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) if (!allLaidOut(group.getChildAt(i))) return false;
        return true;
    }

    private static int topIn(View root, View view) { int y = 0; for (View v = view; v != root; v = (View) v.getParent()) y += v.getTop(); return y; }
    private static int bottomIn(View root, View view) { return topIn(root, view) + view.getHeight(); }

    private static AlertDialog rebuild(AppearanceActivity host, String which, String url) {
        return which.equals("start") ? I2pVisitDialogs.start(host, url, checked -> { }).dialog() : I2pVisitDialogs.stop(host, () -> { });
    }

    /** Host raster aid only (as the other dialog tests): place a MaterialButton's relative icon where the framework would. */
    private static void resolveButtonIcons(View view) {
        if (view instanceof com.google.android.material.button.MaterialButton button && button.getIcon() != null
                && button.getCompoundDrawables()[0] == null && button.getCompoundDrawables()[2] == null) {
            final var icon = button.getIcon();
            // MaterialButton's own TEXT_START rule (updateIconPosition): icon + gap + text are centred as a group.
            final int offset = crypto.crab.app.purl.ui.web.ActualI2pVisitSceneHostTest.centredOffset(button, false);
            icon.setBounds(offset, 0, offset + button.getIconSize(), button.getIconSize());
            button.setCompoundDrawablePadding(button.getIconPadding());
            button.setCompoundDrawables(icon, null, null, null);
        }
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) resolveButtonIcons(group.getChildAt(i));
    }
}
