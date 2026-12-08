package crypto.crab.app.purl.i2p;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButton;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.RequestUtils;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

/** Renders the production implementation without starting a route or sending a request. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class P077StructuredProductHostTest {
    private static final String I2P_URL = "http://preview.i2p/example";
    private static final String NYM_URL = "https://example.com/purl-preview";
    private static final String CONNECT = "Připojit a otevřít";

    @Test public void capturesProductionSectionsAndPlainStart() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app, "cs"));
        SharedPreferencesUtils.setAppUseJavascript(app, false);
        SharedPreferencesUtils.setAppUseTor(app, false);
        for (int[] profile : new int[][]{{320, 640, 1}, {320, 640, 2}, {900, 600, 2}}) {
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                final boolean zorro = skin == Appearance.Skin.ZORRO;
                final var mode = zorro ? Appearance.Mode.DARK : Appearance.Mode.LIGHT;
                RuntimeEnvironment.setQualifiers("cs-w" + profile[0] + "dp-h" + profile[1] + "dp-"
                        + (profile[0] >= 600 ? "land" : "port") + "-notnight-mdpi");
                RuntimeEnvironment.setFontScale(profile[2]);
                assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(mode)));
                final String prefix = skin.name().toLowerCase(Locale.ROOT) + "-" + profile[0] + "-" + profile[2] * 100;
                captureI2p(app, profile, prefix + "-i2p", zorro, false);
                captureI2p(app, profile, prefix + "-i2p", zorro, true);
                captureNym(app, profile, prefix + "-nym", zorro, false);
                captureNym(app, profile, prefix + "-nym", zorro, true);
            }
        }
    }

    @Test public void allFourLanguagesFitAndNameTheActualControls() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        SharedPreferencesUtils.setAppUseJavascript(app, false);
        SharedPreferencesUtils.setAppUseTor(app, false);
        for (String language : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(app, language));
            RuntimeEnvironment.setQualifiers(language + "-w320dp-h640dp-port-notnight-mdpi");
            RuntimeEnvironment.setFontScale(2);
            for (Appearance.Skin skin : Appearance.Skin.values()) {
                final boolean zorro = skin == Appearance.Skin.ZORRO;
                assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin)
                        .mode(zorro ? Appearance.Mode.DARK : Appearance.Mode.LIGHT)));
                final var i2pOwner = Robolectric.buildActivity(VisitActivity.class, new Intent(app, VisitActivity.class))
                        .create().visible();
                try {
                    final var host = i2pOwner.get();
                    final var start = I2pVisitDialogs.start(host, I2P_URL, true,
                            (owner, checked) -> fail("The host never starts I2P"));
                    final var dialog = start.dialog();
                    ScreenCapturePolicy.showDialog(dialog, host);
                    I2pVisitDialogs.decorateStart(start, host, () -> fail("The host never starts I2P"));
                    try {
                        verifyLanguage(host, dialog, language, R.string.i2p_visit_start_confirm, R.string.load_page);
                        assertEquals(host.getText(R.string.i2p_confirm_identity_label), start.identity().getText());
                        assertFalse(start.identity().isChecked());
                    } finally { dialog.dismiss(); }
                } finally { i2pOwner.destroy(); }

                final var nymOwner = Robolectric.buildActivity(NymVisitActivity.class, RequestUtils.nymViewerIntent(app, NYM_URL))
                        .create().visible();
                try {
                    final var host = nymOwner.get();
                    ReflectionHelpers.setField(host, "foreground", true);
                    final AlertDialog dialog = openNymStartDialog(host, true);
                    try {
                        verifyLanguage(host, dialog, language, R.string.nym_start, R.string.nym_load);
                        assertTrue(dialog.<TextView>findViewById(R.id.nym_start_disclosure).getText().toString().contains("dns.quad9.net"));
                        assertNotNull(dialog.findViewById(R.id.nym_start_change_entry));
                        assertNotNull(dialog.findViewById(R.id.nym_start_change_exit));
                    } finally {
                        dialog.dismiss();
                        ReflectionHelpers.setField(host, "foreground", false);
                    }
                } finally { nymOwner.destroy(); }
            }
        }
    }

    @Test public void i2pConnectAndOpenButtonInvokesCombinedCallbackAndOwnerGrantIsOneUse() {
        final Application app = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app, "en"));
        SharedPreferencesUtils.setAppUseJavascript(app, false);
        SharedPreferencesUtils.setAppUseTor(app, false);
        RuntimeEnvironment.setQualifiers("en-w320dp-h640dp-port-notnight-mdpi");
        RuntimeEnvironment.setFontScale(1);

        final var owner = Robolectric.buildActivity(VisitActivity.class, new Intent(app, VisitActivity.class))
                .create().start().resume().visible();
        try {
            final var host = owner.get();
            final var plainClicks = new AtomicInteger();
            final var combinedClicks = new AtomicInteger();
            final var start = I2pVisitDialogs.start(host, I2P_URL, true, (dialog, checked) -> plainClicks.incrementAndGet());
            final var dialog = start.dialog();
            ScreenCapturePolicy.showDialog(dialog, host);
            I2pVisitDialogs.decorateStart(start, host, combinedClicks::incrementAndGet);
            try {
                final Button connect = dialog.findViewById(R.id.viewer_connect_and_open);
                assertNotNull(connect);
                assertTrue(connect.performClick());
                assertEquals(0, plainClicks.get());
                assertEquals(1, combinedClicks.get());
                assertFalse("Connect and open dismisses the confirmation dialog", dialog.isShowing());
            } finally {
                if (dialog.isShowing()) dialog.dismiss();
            }
        } finally {
            owner.pause().stop().destroy();
        }

        // Verify I2pGenerationOwner initial-visit grant is one-use, refused after first readiness, and cancelled cleanly.
        final var policy = new crypto.crab.app.purl.ui.web.I2pRoutePolicy(1, java.util.Collections.emptyMap());
        final Object network = new Object();
        final Object renderer = new Object();
        final Object binder = new Object();
        final var generation = new I2pGenerationOwner(0L, () -> 0L, policy, network, renderer);
        final var session = generation.initialSession();
        final var visit = generation.prepareInitialVisit(session, I2P_URL);
        assertNotNull("Initial visit can be prepared before first readiness", visit);
        final var cohort = generation.reserveNative(generation.epoch());
        assertNotNull(cohort);
        assertTrue(generation.beginServiceStart(generation.epoch(), cohort));
        final var accepted = generation.acceptWorker(generation.epoch(), 10, 100, 50, binder);
        assertEquals(I2pGenerationOwner.Acceptance.ACCEPTED, accepted.acceptance);
        assertTrue(generation.claimRun(accepted.worker));
        assertTrue(generation.engineReady(accepted.worker, policy, network));
        final var full = generation.reportFullReady(session, accepted.worker, cohort, renderer, new Object());
        assertNotNull(full);
        assertEquals(I2P_URL, generation.consume(visit, full));
        assertNull("Consuming the one-use initial visit a second time is refused", generation.consume(visit, full));
        assertNull("Initial visit cannot be prepared retroactively after first readiness",
                generation.prepareInitialVisit(session, I2P_URL));

        // Second generation: cancelling a prepared initial visit before readiness prevents consumption.
        final var second = new I2pGenerationOwner(0L, () -> 0L, policy, network, renderer);
        final var secondSession = second.initialSession();
        final var cancelled = second.prepareInitialVisit(secondSession, I2P_URL);
        assertNotNull(cancelled);
        second.cancelVisit(cancelled);
        final var cohort2 = second.reserveNative(second.epoch());
        assertTrue(second.beginServiceStart(second.epoch(), cohort2));
        final var accepted2 = second.acceptWorker(second.epoch(), 11, 100, 51, new Object());
        assertTrue(second.claimRun(accepted2.worker));
        assertTrue(second.engineReady(accepted2.worker, policy, network));
        final var full2 = second.reportFullReady(secondSession, accepted2.worker, cohort2, renderer, new Object());
        assertNotNull(full2);
        assertNull("Cancelled initial visit cannot be consumed", second.consume(cancelled, full2));
    }

    private static void verifyLanguage(AppearanceActivity host, AlertDialog dialog, String locale, int startLabel, int loadLabel) {
        assertEquals(locale, host.getResources().getConfiguration().getLocales().get(0).getLanguage());
        final var decor = dialog.getWindow().getDecorView();
        final Button start = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        final Button combined = dialog.findViewById(R.id.viewer_connect_and_open);
        settle(decor, 304, 640);
        assertFooter(decor, start, cancel, combined);
        assertEquals(host.getText(startLabel), start.getText());
        assertEquals(host.getText(R.string.viewer_connect_and_open), combined.getText());
        assertTrue(containsText(decor, host.getString(R.string.viewer_start_open_separate,
                start.getText(), host.getText(loadLabel))));
        assertTrue(containsText(decor, host.getString(R.string.viewer_start_open_together, combined.getText())));
    }

    private static boolean containsText(View current, String value) {
        if (current instanceof TextView text && value.contentEquals(text.getText())) return true;
        if (current instanceof ViewGroup parent)
            for (int child = 0; child < parent.getChildCount(); child++)
                if (containsText(parent.getChildAt(child), value)) return true;
        return false;
    }

    private void captureI2p(Application app, int[] profile, String prefix, boolean zorro, boolean eligible) throws Exception {
        final var owner = Robolectric.buildActivity(VisitActivity.class, new Intent(app, VisitActivity.class)).create().visible();
        try {
            final AppearanceActivity host = owner.get();
            final var start = I2pVisitDialogs.start(host, I2P_URL, eligible, (ownerDialog, checked) -> fail("The host never starts I2P"));
            final var dialog = start.dialog();
            ScreenCapturePolicy.showDialog(dialog, host);
            I2pVisitDialogs.decorateStart(start, host, eligible ? () -> fail("The preview never starts I2P") : null);
            try {
                assertFalse(start.identity().isChecked());
                assertEquals(I2P_URL, ((TextView) dialog.findViewById(R.id.i2p_visit_dialog_destination)).getText().toString());
                capture(host, dialog, profile, prefix, zorro, false, eligible);
                assertFalse("The exact identity option remains unchecked", start.identity().isChecked());
            } finally { dialog.dismiss(); }
        } finally { owner.destroy(); }
    }

    private static AlertDialog openNymStartDialog(NymVisitActivity host, boolean eligible) throws Exception {
        final Object profile = ReflectionHelpers.callStaticMethod(NymVisitActivity.class, "profileFor",
                ReflectionHelpers.ClassParameter.from(String.class, null));
        Class<?> pendingType = null;
        for (Class<?> candidate : NymVisitActivity.class.getDeclaredClasses()) {
            if ("PendingStart".equals(candidate.getSimpleName())) { pendingType = candidate; break; }
        }
        assertNotNull(pendingType);
        final var ctor = pendingType.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        final Object pending = ctor.newInstance(NYM_URL, NYM_URL, null, null, profile);
        ReflectionHelpers.setField(host, "mayOfferInitialOpen", eligible);
        ReflectionHelpers.setField(host, "pendingStart", pending);
        ReflectionHelpers.callInstanceMethod(host, "showStartConfirmation");
        final AlertDialog dialog = ReflectionHelpers.getField(host, "confirmation");
        assertNotNull("The current Nym confirmation opens on the real Activity", dialog);
        return dialog;
    }

    private void captureNym(Application app, int[] profile, String prefix, boolean zorro, boolean eligible) throws Exception {
        final var owner = Robolectric.buildActivity(NymVisitActivity.class, RequestUtils.nymViewerIntent(app, NYM_URL))
                .create().visible();
        try {
            final NymVisitActivity host = owner.get();
            ReflectionHelpers.setField(host, "foreground", true);
            final AlertDialog dialog = openNymStartDialog(host, eligible);
            try {
                assertTrue(((TextView) dialog.findViewById(R.id.nym_start_destination)).getText().toString().contains(NYM_URL));
                assertNotNull(dialog.findViewById(R.id.nym_start_change_entry));
                assertNotNull(dialog.findViewById(R.id.nym_start_change_exit));
                capture(host, dialog, profile, prefix, zorro, true, eligible);
                assertNull("The fixture never starts a Nym worker", ReflectionHelpers.getField(host, "controller"));
            } finally {
                dialog.dismiss();
                ReflectionHelpers.setField(host, "foreground", false);
            }
        } finally { owner.destroy(); }
    }

    private void capture(AppearanceActivity host, AlertDialog dialog, int[] profile, String prefix,
                         boolean zorro, boolean nym, boolean eligible) throws Exception {
        assertEquals("cs", host.getResources().getConfiguration().getLocales().get(0).getLanguage());
        assertEquals((float) profile[2], host.getResources().getConfiguration().fontScale, 0.001f);
        final var decor = dialog.getWindow().getDecorView();
        final int width = Math.min(560, profile[0] - 16);
        final Button start = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        final Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        final CharSequence startLabel = start.getText();
        final CharSequence cancelLabel = cancel.getText();

        settle(decor, width, profile[1]);
        resolveButtonIcon(start);
        settle(decor, width, profile[1]);
        if (!eligible) {
            assertNull(dialog.findViewById(R.id.viewer_connect_and_open));
            assertFooter(decor, start, cancel);
            captureTwoPositions(host, decor, profile, prefix + "-plain");
            return;
        }
        final Button connect = dialog.findViewById(R.id.viewer_connect_and_open);
        assertNotNull(connect);
        assertEquals(CONNECT, connect.getText());
        assertTrue(connect.isClickable() && connect.isFocusable());
        if (!nym) assertTrue(connect.isEnabled());
        assertFooter(decor, start, cancel, connect);
        final var headings = new ArrayList<TextView>();
        collectSectionHeadings(decor, headings);
        assertEquals(nym ? 6 : 4, headings.size());
        assertEquals("Cíl a trasa", headings.get(0).getText().toString());
        assertEquals("Otevření stránky", headings.get(1).getText().toString());
        final var aligned = boundsIn((ViewGroup) decor, start);
        aligned.union(boundsIn((ViewGroup) decor, cancel));
        final var combinedBounds = boundsIn((ViewGroup) decor, connect);
        assertEquals(aligned.left, combinedBounds.left);
        assertEquals(aligned.right, combinedBounds.right);
        assertEquals(startLabel, start.getText());
        assertEquals(cancelLabel, cancel.getText());
        assertSame(start, dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        assertSame(cancel, dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        captureTwoPositions(host, decor, profile, prefix + "-structured");
        if (profile[2] == 2) captureDisclosureHeadings(host, decor, profile, prefix, headings);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        final Object root = ReflectionHelpers.callInstanceMethod(decor, "getViewRootImpl");
        assertNotNull("The dialog decor has a ViewRootImpl", root);
        ReflectionHelpers.callInstanceMethod(root, "ensureTouchModeLocally",
                ReflectionHelpers.ClassParameter.from(boolean.class, false));
        assertFalse("The host window left touch mode for keyboard focus", decor.isInTouchMode());
        if (connect.isEnabled()) {
            assertTrue("The combined command takes focus in the real footer", connect.requestFocus());
            assertTrue(connect.isFocused());
        }
        save(host, decor, profile, prefix + "-focus");
    }

    private static Rect boundsIn(ViewGroup decor, View child) {
        final var bounds = new Rect();
        child.getDrawingRect(bounds);
        decor.offsetDescendantRectToMyCoords(child, bounds);
        return bounds;
    }

    private static void collectSectionHeadings(View view, List<TextView> result) {
        if (view instanceof TextView text && text.isAccessibilityHeading() && view.getId() != R.id.alertTitle)
            result.add(text);
        if (view instanceof ViewGroup group)
            for (int child = 0; child < group.getChildCount(); child++) collectSectionHeadings(group.getChildAt(child), result);
    }

    private static void captureDisclosureHeadings(AppearanceActivity host, View decor, int[] profile,
                                                  String prefix, java.util.List<TextView> headings) throws Exception {
        for (int section = 1; section < headings.size(); section++) {
            final var heading = headings.get(section);
            View parent = heading;
            while (!(parent instanceof ScrollView) && parent.getParent() instanceof View view) parent = view;
            assertTrue(parent instanceof ScrollView);
            final ScrollView scroller = (ScrollView) parent;
            final var bounds = new Rect();
            heading.getDrawingRect(bounds);
            scroller.offsetDescendantRectToMyCoords(heading, bounds);
            scroller.scrollTo(0, bounds.top - 10);
            save(host, decor, profile, prefix + "-section-" + section);
            scroller.scrollTo(0, 0);
        }
    }

    private static void assertFooter(View decor, Button... controls) {
        for (Button button : controls) {
            final var bounds = new Rect();
            button.getDrawingRect(bounds);
            ((ViewGroup) decor).offsetDescendantRectToMyCoords(button, bounds);
            assertEquals(button.getText() + " remains visible", View.VISIBLE, button.getVisibility());
            assertTrue(button.getText() + " fits inside the measured window: " + bounds + " of " + decor.getHeight(),
                    bounds.top >= 0 && bounds.bottom <= decor.getHeight());
            assertTrue(button.getText() + " retains a 48dp target", button.getHeight() >= 48);
            assertTrue(button.getText() + " has composed text", button.getLayout() != null
                    && button.getLayout().getHeight() <= button.getHeight() - button.getCompoundPaddingTop()
                            - button.getCompoundPaddingBottom() + 1);
        }
    }

    private static void captureTwoPositions(AppearanceActivity host, View decor, int[] profile,
                                            String prefix) throws Exception {
        final var scrollers = new ArrayList<ScrollView>();
        collectScrollers(decor, scrollers);
        for (ScrollView scroll : scrollers) scroll.scrollTo(0, 0);
        save(host, decor, profile, prefix + "-top");
        int distance = 0;
        for (ScrollView scroll : scrollers) {
            if (scroll.isShown() && scroll.getChildCount() != 0) {
                scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                distance += scroll.getScrollY();
            }
        }
        save(host, decor, profile, prefix + "-lower");
        for (ScrollView scroll : scrollers) scroll.scrollTo(0, 0);
    }

    private static void collectScrollers(View view, List<ScrollView> scrollers) {
        if (view instanceof ScrollView scroll) scrollers.add(scroll);
        if (view instanceof ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++)
                collectScrollers(group.getChildAt(i), scrollers);
    }

    private static void settle(View decor, int width, int height) {
        for (int pass = 0; pass < 3; pass++) {
            forceLayout(decor);
            decor.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST));
            decor.layout(0, 0, decor.getMeasuredWidth(), decor.getMeasuredHeight());
            ReflectionHelpers.callInstanceMethod(decor.getViewTreeObserver(), "dispatchOnGlobalLayout");
        }
    }

    private static void forceLayout(View view) {
        view.forceLayout();
        if (view instanceof ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) forceLayout(group.getChildAt(i));
    }

    private static void resolveButtonIcon(Button button) {
        if (button instanceof MaterialButton material && material.getIcon() != null
                && button.getCompoundDrawables()[0] == null) {
            final var icon = material.getIcon();
            final int size = material.getIconSize() > 0 ? material.getIconSize() : icon.getIntrinsicWidth();
            final int offset = crypto.crab.app.purl.ui.web.ActualI2pVisitSceneHostTest.centredOffset(material, false);
            icon.setBounds(offset, 0, offset + size, size);
            material.setCompoundDrawablePadding(material.getIconPadding());
            material.setCompoundDrawables(icon, null, null, null);
        }
    }

    private static void save(AppearanceActivity host, View decor, int[] profile, String name) throws Exception {
        final String output = System.getProperty("p077.structure.output");
        if (output == null || output.isBlank()) return;
        final Bitmap image = Bitmap.createBitmap(profile[0], profile[1], Bitmap.Config.ARGB_8888);
        try {
            final var canvas = new Canvas(image);
            canvas.drawColor(AppearanceResources.color(host, R.attr.purlBackground));
            canvas.translate((profile[0] - decor.getMeasuredWidth()) / 2f,
                    Math.max(0, (profile[1] - decor.getMeasuredHeight()) / 2f));
            decor.draw(canvas);
            try (var stream = new FileOutputStream(new File(output, name + ".png"))) {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, stream));
            }
        } finally { image.recycle(); }
    }
}
