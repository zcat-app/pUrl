package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;

import java.io.File;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.NymVisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowLooper;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class HomeVisitRoutesHostTest {
    private static final String WEB = "https://example.org/clanek";
    private static final String ONION =
            "http://pk7ncez47vbd3gafunfqfiylirydkukwwcvckevle75eod4cy7ognsqd.onion/";
    private static final String I2P = "http://navod.i2p/";

    @Implements(NymVisitActivity.class)
    public static class AvailableNym {
        @Implementation
        protected static boolean isAvailableForVisit(Context context) { return true; }

        @Implementation
        protected static int offerRefusal(Context context) { return 0; }
    }

    @Test
    @Config(shadows = AvailableNym.class)
    public void nativeHomeFrames() throws Exception {
        for (String locale : new String[]{"cs", "en", "es", "ru"}) {
            for (var skin : Appearance.Skin.values()) {
                for (int size : new int[]{1, 2}) {
                    for (var mode : new Appearance.Mode[]{Appearance.Mode.LIGHT, Appearance.Mode.DARK}) {
                        compose(skin, locale, mode, size);
                    }
                }
            }
        }
    }

    private static void compose(Appearance.Skin skin, String locale, Appearance.Mode mode, int scale) throws Exception {
        configure(skin, mode, locale, scale);
        var owner = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            var home = owner.get();
            assertEquals(skin, home.presentation().skin());
            assertEquals(mode == Appearance.Mode.DARK, home.presentation().dark());
            EditText field = home.findViewById(R.id.home_field);
            var toggle = home.findViewById(R.id.home_route_toggle);
            TextView visit = home.findViewById(R.id.home_visit);
            View root = home.findViewById(android.R.id.content);
            field.setText(WEB);
            assertTrue(toggle.performClick());
            layout(root);
            assertTrue(home.findViewById(R.id.home_route_chooser).isShown());
            RadioButton nym = home.findViewById(R.id.visit_route_nym);
            assertTrue(nym.isEnabled());
            final String prefix = skin + "-" + mode + "-" + locale + "-" + scale * 100;
            capture(root, prefix + "-web");
            final int target = Math.round(48 * home.getResources().getDisplayMetrics().density);
            assertTrue(prefix + " Nym radio height " + nym.getHeight() + " with min " + nym.getMinimumHeight(),
                    nym.getHeight() >= target);
            assertTrue(prefix + " toggle width " + toggle.getWidth(), toggle.getWidth() >= target);
            if ("cs".equals(locale) && mode == Appearance.Mode.LIGHT) {
                final View chooser = home.findViewById(R.id.home_route_chooser);
                final View scroll = home.findViewById(R.id.home_task_scroll);
                final var chooserRect = inRoot((ViewGroup) root, chooser);
                final var scrollRect = inRoot((ViewGroup) root, scroll);
                assertTrue(prefix + " complete route choices " + chooserRect + " in " + scrollRect,
                        scrollRect.contains(chooserRect));
            }
            checkVisibleText(root, prefix);

            field.setText(ONION);
            layout(root);
            assertEquals(View.GONE, toggle.getVisibility());
            assertTrue(visit.getText().toString().endsWith(home.getString(R.string.home_visit_via_tor)));
            capture(root, prefix + "-onion");

            field.setText(I2P);
            layout(root);
            assertEquals(View.GONE, toggle.getVisibility());
            assertTrue(visit.getText().toString().endsWith(home.getString(R.string.home_visit_via_i2p)));
            capture(root, prefix + "-i2p");

            assertNull(Shadows.shadowOf(home).getNextStartedActivity());
        } finally {
            owner.pause().stop().destroy();
        }
    }

    @Test
    @Config(shadows = AvailableNym.class)
    public void selectionSurvivesRecreationAndSeedsExactlyOneVisit() {
        var app = configure(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 1);
        var owner = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            var home = owner.get();
            final var url = WEB + "?q=%2f&q=2#fragment";
            home.<EditText>findViewById(R.id.home_field).setText(url);
            home.findViewById(R.id.home_route_toggle).performClick();
            home.findViewById(R.id.visit_route_nym).performClick();
            assertNull(Shadows.shadowOf(home).getNextStartedActivity());
            assertFalse(SharedPreferencesUtils.isAppUseTor(app));

            owner.recreate();
            home = owner.get();
            TextView action = home.findViewById(R.id.home_visit);
            assertTrue(action.getText().toString().endsWith(home.getString(R.string.home_visit_via_nym)));
            assertNull(Shadows.shadowOf(home).getNextStartedActivity());
            action.performClick();
            var next = Shadows.shadowOf(home).getNextStartedActivity();
            assertEquals(VisitActivity.class.getName(), next.getComponent().getClassName());
            assertTrue(action.getText().toString().endsWith(home.getString(R.string.design_route_direct_short)));
            assertNull(Shadows.shadowOf(home).getNextStartedActivity());

            var visit = Robolectric.buildActivity(VisitActivity.class, next).setup();
            try {
                final var entry = visit.get();
                EditText field = entry.findViewById(R.id.visit_url);
                assertEquals(url, field.getText().toString());
                final var choices = entry.<com.google.android.material.button.MaterialButtonToggleGroup>findViewById(R.id.visit_route_group);
                assertEquals(R.id.visit_route_nym, choices.getCheckedButtonId());
                assertNull(Shadows.shadowOf(entry).getNextStartedActivity());
                entry.findViewById(R.id.visit_open).performClick();
                assertEquals(NymVisitActivity.class.getName(), Shadows.shadowOf(entry).getNextStartedActivity().getComponent().getClassName());
            } finally {
                visit.pause().stop().destroy();
            }
        } finally {
            owner.pause().stop().destroy();
        }
    }

    @Test
    public void unqualifiedNymAndUnsupportedAddressesStayLocal() {
        configure(Appearance.Skin.ZORRO, Appearance.Mode.LIGHT, "cs", 2);
        var owner = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            var home = owner.get();
            EditText field = home.findViewById(R.id.home_field);
            field.setText(WEB);
            home.findViewById(R.id.home_route_toggle).performClick();
            assertFalse(home.findViewById(R.id.visit_route_nym).isEnabled());
            TextView reason = home.findViewById(R.id.home_route_reason);
            assertEquals(home.getString(R.string.nym_platform_unqualified), reason.getText().toString());
            assertTrue(reason.isShown());
            home.findViewById(R.id.visit_route_nym).performClick();
            assertTrue(reason.isShown());
            home.findViewById(R.id.visit_route_tor).performClick();

            field.setText("http://navod.i2p:81/");
            assertFalse(home.findViewById(R.id.home_visit).isEnabled());
            assertTrue(home.findViewById(R.id.home_route_error).isShown());
            assertEquals(View.GONE, home.findViewById(R.id.home_route_toggle).getVisibility());
            home.findViewById(R.id.home_visit).performClick();
            assertNull(Shadows.shadowOf(home).getNextStartedActivity());

            field.setText("http://example.org/clanek");
            home.findViewById(R.id.home_route_toggle).performClick();
            assertEquals(home.getString(R.string.nym_destination_unavailable), reason.getText().toString());
            assertTrue(home.<RadioButton>findViewById(R.id.visit_route_direct).isChecked());
            assertNull(Shadows.shadowOf(home).getNextStartedActivity());
        } finally {
            owner.pause().stop().destroy();
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.LEGACY) // Exercise field filters and lifecycle independently of native text reflow.
    public void homeAddressesStayExactAtVisitFilterBoundaryAndHomeLimit() {
        final String start = WEB + "?q=%2f%20&long=";
        final String suffix = "#exact-tail";
        for (var skin : Appearance.Skin.values()) {
            configure(skin, Appearance.Mode.LIGHT, "en", 1);
            for (int size : new int[]{5_000, 5_001, HomeDraftLimit.MAX_UNITS}) {
                final String exact = start + "a".repeat(size - start.length() - suffix.length()) + suffix;
                final var home = Robolectric.buildActivity(MainActivity.class).setup();
                try {
                    final EditText source = home.get().findViewById(R.id.home_field);
                    source.setText(exact);
                    assertEquals(exact, source.getText().toString());
                    home.get().findViewById(R.id.home_visit).performClick();
                    final var entryIntent = Shadows.shadowOf(home.get()).getNextStartedActivity();
                    assertEquals(VisitActivity.class.getName(), entryIntent.getComponent().getClassName());
                    final var visit = Robolectric.buildActivity(VisitActivity.class, entryIntent).setup();
                    try {
                        final EditText address = visit.get().findViewById(R.id.visit_url);
                        assertEquals(skin + " initial draft length", size, address.length());
                        assertEquals(exact, address.getText().toString());
                        if (size == HomeDraftLimit.MAX_UNITS) {
                            address.getText().append("a");
                            assertEquals("Visit refuses an oversized edit whole", exact, address.getText().toString());
                        }
                        assertNull(Shadows.shadowOf(visit.get()).getNextStartedActivity());
                        visit.recreate();
                        final EditText restored = visit.get().findViewById(R.id.visit_url);
                        assertEquals(exact, restored.getText().toString());
                        assertNull(Shadows.shadowOf(visit.get()).getNextStartedActivity());
                        visit.get().findViewById(R.id.visit_open).performClick();
                        final var browser = Shadows.shadowOf(visit.get()).getNextStartedActivity();
                        assertEquals(exact, browser.getStringExtra(crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW));
                    } finally {
                        visit.pause().stop().destroy();
                    }
                } finally {
                    home.pause().stop().destroy();
                }
            }
        }
    }

    @Test
    public void unchangedDraftKeepsTorAndActualEditClearsIt() {
        configure(Appearance.Skin.CLEAR, Appearance.Mode.LIGHT, "en", 1);
        final var owner = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            final var home = owner.get();
            final EditText field = home.findViewById(R.id.home_field);
            final TextView action = home.findViewById(R.id.home_visit);
            final String tor = home.getString(R.string.home_visit_via_tor);
            field.setText(WEB);
            final View chooser = home.findViewById(R.id.home_route_toggle);
            final View torRow = home.findViewById(R.id.visit_route_tor);
            chooser.performClick();
            torRow.performClick();
            field.getText().replace(field.length() - 1, field.length(), "a".repeat(HomeDraftLimit.MAX_UNITS));
            assertEquals(WEB, field.getText().toString());
            assertTrue(action.getText().toString().endsWith(tor));
            field.getText().replace(0, field.length(), WEB);
            assertTrue(action.getText().toString().endsWith(tor));
            field.append("?q=edited");
            assertTrue(action.getText().toString().endsWith(home.getString(R.string.design_route_direct_short)));
            chooser.performClick();
            torRow.performClick();
            field.getText().replace(0, field.length(), WEB + "?q=edited");
            action.performClick();
            final var intent = Shadows.shadowOf(home).getNextStartedActivity();
            final var visit = Robolectric.buildActivity(VisitActivity.class, intent).setup();
            try {
                final var routes = visit.get().<com.google.android.material.button.MaterialButtonToggleGroup>findViewById(R.id.visit_route_group);
                assertEquals(R.id.visit_route_tor, routes.getCheckedButtonId());
                assertNull(Shadows.shadowOf(visit.get()).getNextStartedActivity());
            } finally {
                visit.pause().stop().destroy();
            }
        } finally {
            owner.pause().stop().destroy();
        }
    }

    private static Application configure(Appearance.Skin skin, Appearance.Mode mode, String locale, int scale) {
        RuntimeEnvironment.setQualifiers(locale + "-w411dp-h891dp-port-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(scale);
        final var app = ApplicationProvider.<Application>getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app, locale));
        assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(mode)));
        SharedPreferencesUtils.setAppUseTor(app, false); // Its return is false when false was already saved.
        return app;
    }

    private static void layout(View root) {
        for (int pass = 0; pass < 3; pass++) {
            root.measure(View.MeasureSpec.makeMeasureSpec(822, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1782, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, 822, 1782);
            ShadowLooper.idleMainLooper();
        }
    }

    private static android.graphics.Rect inRoot(ViewGroup root, View view) {
        final var bounds = new android.graphics.Rect(0, 0, view.getWidth(), view.getHeight());
        root.offsetDescendantRectToMyCoords(view, bounds);
        return bounds;
    }

    private static void checkVisibleText(View view, String label) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView text && !(view instanceof EditText) && text.getLayout() != null) {
            for (String word : text.getText().toString().split("\\s+")) {
                assertTrue(label + " " + word, text.getPaint().measureText(word) <= text.getLayout().getWidth() + 2);
            }
        }
        if (view instanceof ViewGroup parent) {
            for (int i = 0; i < parent.getChildCount(); i++) checkVisibleText(parent.getChildAt(i), label);
        }
    }

    private static void capture(View root, String name) throws Exception {
        final String output = System.getProperty("purl.home.route.captures");
        if (output == null) return;
        final var dir = new File(output);
        if (!dir.isDirectory()) assertTrue(dir.mkdirs());
        final Bitmap bitmap = Bitmap.createBitmap(822, 1782, Bitmap.Config.ARGB_8888);
        try (var stream = new java.io.FileOutputStream(new File(dir, name + ".png"))) {
            root.draw(new Canvas(bitmap));
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream));
        } finally {
            bitmap.recycle();
        }
    }
}
