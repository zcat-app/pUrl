package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.ui.AboutActivity;
import crypto.crab.app.purl.ui.UserGuideActivity;
import crypto.crab.app.purl.ui.SharingServersActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.File;
import java.io.FileOutputStream;
import static org.junit.Assert.*;

/**
 * REAL secondary activities (Visit, About, Guide) bound by production code with no native engines, plus a best-effort
 * attempt at the real private Library Activity. Whatever cannot start without native engines is recorded, never faked.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualSecondaryScreensHostTest {
    @Test public void realSecondaryActivitiesRenderBothSkinsModesLocalesAndProfiles() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final File output = new File("build/actual-secondary-renders");
        assertTrue(output.isDirectory() || output.mkdirs());
        // Host provider fixture: no Custom Tabs service exists, so binding must report "unavailable" (as a device without one does)
        // instead of connecting a null binder that fails in CustomTabsClient.warmup. Production code is unchanged.
        org.robolectric.Shadows.shadowOf(application).declareActionUnbindable("android.support.customtabs.action.CustomTabsService");
        final StringBuilder notes = new StringBuilder();
        int captures = 0;
        final Class<?>[] types = {VisitActivity.class, AboutActivity.class, UserGuideActivity.class,
                SharingServersActivity.class, crypto.crab.app.purl.ui.addressbook.AddressBookActivity.class,
                crypto.crab.app.purl.ui.web.PrivateLibraryActivity.class};
        for (String locale : new String[]{"en", "cs", "es", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            // phone, large text, short/compact 320x480 at 200%, wide landscape
            final int[][] profiles = {{411, 891, 1}, {411, 891, 2}, {320, 480, 2}, {900, 600, 1}};
            final String[] names = {"phone", "font200", "compact320x480-font200", "wide"};
            for (int p = 0; p < profiles.length; p++) {
                RuntimeEnvironment.setQualifiers(locale + "-w" + profiles[p][0] + "dp-h" + profiles[p][1] + "dp-"
                        + (p == 3 ? "land" : "port") + "-notnight-xhdpi");
                RuntimeEnvironment.setFontScale(profiles[p][2]);
                for (var skin : Appearance.Skin.values()) for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                    final var selected = Appearance.defaults().select(skin).mode(mode);
                    assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                    for (Class<?> type : types) {
                        final var controller = Robolectric.buildActivity((Class<? extends android.app.Activity>) type,
                                new Intent(application, type));
                        try {
                            controller.setup();
                            try {
                                final AppearanceActivity activity = (AppearanceActivity) controller.get();
                                final View content = activity.findViewById(android.R.id.content);
                                final int w = profiles[p][0] * 2, h = profiles[p][1] * 2;
                                content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                                        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
                                content.layout(0, 0, w, h);
                                collectCutSegments(skin + "-" + mode + "-" + locale + "-" + names[p] + "-" + type.getSimpleName(), content);
                                settleDrawables(content); // raster aid: animated check/radio drawables show their current state in a detached frame
                                final var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                                final var canvas = new Canvas(bitmap);
                                canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity, crypto.crab.app.purl.R.attr.purlBackground));
                                content.draw(canvas);
                                final File image = new File(output, skin.name().toLowerCase() + "-" + mode.name().toLowerCase()
                                        + "-" + locale + "-" + names[p] + "-" + type.getSimpleName() + ".png");
                                try (var stream = new FileOutputStream(image)) {
                                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
                                } finally { bitmap.recycle(); }
                                captures++;
                            } finally { controller.pause().stop().destroy(); }
                        } catch (Throwable unavailable) {
                            // A failed start must still release the pinned appearance window.
                            try { controller.pause().stop().destroy(); } catch (Throwable ignored) { }
                            final var frame = java.util.Arrays.stream(unavailable.getStackTrace()).filter(e -> e.getClassName().startsWith("crypto.crab")).findFirst().orElse(null);
                            final String line = type.getSimpleName() + ": " + unavailable.getClass().getSimpleName() + (frame == null ? "" : " at " + frame) + " :: " + java.util.Arrays.stream(unavailable.getStackTrace()).limit(6).map(Object::toString).collect(java.util.stream.Collectors.joining(" <- "));
                            if (notes.indexOf(line) < 0) notes.append(line).append('\n');
                        }
                    }
                }
            }
        }
        try (var out = new FileOutputStream(new File(output, "NOT-RENDERED.txt"))) { out.write(notes.toString().getBytes()); }
        assertTrue("captures " + captures, captures > 0);
        assertTrue("segmented labels cut to an ellipsis: " + CUT_SEGMENTS, CUT_SEGMENTS.isEmpty());
        // About, Visit, Guide, Sharing and Saved start on the host without native engines; only the private Library may be absent.
        for (String required : new String[]{"VisitActivity", "AboutActivity", "UserGuideActivity", "SharingServersActivity", "AddressBookActivity"})
            assertFalse(required + " must render, not be recorded as unavailable: " + notes, notes.indexOf(required) >= 0);
    }

    private static final java.util.List<String> CUT_SEGMENTS = new java.util.ArrayList<>();
    /** A segmented control's label is never cut to an ellipsis ("Přímé s…"): such a control stacks instead (AppearanceActivity). */
    private static void collectCutSegments(String name, View view) {
        if (view instanceof com.google.android.material.button.MaterialButtonToggleGroup group && group.getVisibility() == View.VISIBLE)
            for (int i = 0; i < group.getChildCount(); i++)
                if (group.getChildAt(i) instanceof android.widget.TextView label && label.getVisibility() == View.VISIBLE && label.getLayout() != null) {
                    final var layout = label.getLayout();
                    if (layout.getEllipsisCount(layout.getLineCount() - 1) > 0) CUT_SEGMENTS.add(name + ": " + label.getText());
                }
        if (view instanceof android.view.ViewGroup box) for (int i = 0; i < box.getChildCount(); i++) collectCutSegments(name, box.getChildAt(i));
    }
    private static void settleDrawables(View view) {
        view.jumpDrawablesToCurrentState();
        if (view instanceof android.view.ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) settleDrawables(group.getChildAt(i));
    }
}
