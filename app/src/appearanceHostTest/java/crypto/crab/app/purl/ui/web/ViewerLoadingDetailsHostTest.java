package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.Locale;
import okhttp3.OkHttpClient;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

/** Exercises the real presentation using controlled route and page observations without network I/O. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerLoadingDetailsHostTest {
    private static final String LOADING_URL = "https://purl.invalid/loading-example";
    private static final String DETAILS_URL = "https://purl.invalid/network-display";
    private static final int HEIGHT = 640;

    @Test public void loadingLineKeepsTheOriginalStatusAndPageViewport() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            checkLoading(app, skin, 320, 1);
            checkLoading(app, skin, 320, 2);
            checkLoading(app, skin, 720, 2);
        }
    }

    private void checkLoading(Application app, Appearance.Skin skin, int width, int scale) throws Exception {
        final String prefix = configure(app, skin, width, scale, false);
        final var owner = Robolectric.buildActivity(WebActivity.class, viewerIntent(app, LOADING_URL)).create().visible();
        try {
            final WebActivity activity = owner.get();
            final ViewGroup root = activity.findViewById(R.id.main);
            final ViewGroup pane = root.findViewById(R.id.viewer_page_pane);
            final View renderer = pane.findViewById(R.id.activity_web_view);
            if (renderer != null) {
                renderer.setVisibility(View.VISIBLE);
                renderer.setAlpha(0f);
            }
            final var document = new TextView(activity);
            document.setBackgroundColor(Color.WHITE);
            document.setTextColor(Color.BLACK);
            document.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 18);
            document.setPadding(16, 16, 16, 16);
            document.setText("Dříve načtená stránka");
            pane.addView(document, renderer == null ? 0 : pane.indexOfChild(renderer) + 1,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            for (int id : new int[]{R.id.tor_connection_panel, R.id.tor_connection_message, R.id.tor_javascript_panel,
                    R.id.archive_recovery_panel, R.id.i2p_controls_container}) root.findViewById(id).setVisibility(View.GONE);
            final var page = new ViewerPageState();
            page.prepare();
            ReflectionHelpers.setField(activity, "displayedPage", page);
            final boolean zorro = skin == Appearance.Skin.ZORRO;
            ViewerPresentation.showStatus(root, zorro, activity.getString(R.string.viewer_route_direct),
                    ViewerNetworkDisplay.Stage.DIRECT, activity.getString(R.string.viewer_scripts_off), false);
            final ViewGroup strip = root.findViewById(R.id.activity_web_view_loading);
            final View body = root.findViewById(R.id.viewer_body);
            final ViewGroup stage = (ViewGroup) body.getParent();
            assertSame(stage, strip.getParent());
            assertEquals(stage.indexOfChild(body) - 1, stage.indexOfChild(strip));
            assertEquals(1, strip.getChildCount());
            final var indicator = (LinearProgressIndicator) strip.getChildAt(0);
            assertTrue(indicator.isIndeterminate());
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, indicator.getImportantForAccessibility());
            ReflectionHelpers.callInstanceMethod(activity, "updatePageDisplay");
            strip.setVisibility(View.GONE);
            settle(activity, root, width);
            final Rect fullPage = bounds(root, document);
            final Rect dock = bounds(root, root.findViewById(R.id.viewer_task_bar));

            strip.setVisibility(View.VISIBLE);
            settle(activity, root, width);
            final Rect line = bounds(root, strip);
            final Rect retained = bounds(root, document);
            assertEquals(4, line.height());
            assertEquals(line.bottom, retained.top);
            assertEquals(fullPage.top, line.top);
            assertEquals(fullPage.bottom, retained.bottom);
            assertTrue(retained.height() > 0);
            if (renderer != null) assertSame(renderer, pane.findViewById(R.id.activity_web_view));
            assertEquals(dock, bounds(root, root.findViewById(R.id.viewer_task_bar)));
            assertTrue(new Rect(0, 0, width, HEIGHT).contains(dock));
            final TextView label = root.findViewById(R.id.private_viewer_page_status);
            assertEquals(activity.getString(R.string.nym_viewer_page_loading), label.getText().toString());
            assertTrue(label.isShown());
            assertTrue(root.findViewById(R.id.viewer_cancel_loading).isShown());
            if (System.getProperty("purl.viewer.frames") != null) {
                // Capture an actual Material indeterminate frame without supplying a progress percentage.
                final Object animator = ReflectionHelpers.callInstanceMethod(
                        indicator.getIndeterminateDrawable(), "getAnimatorDelegate");
                ReflectionHelpers.callInstanceMethod(animator, "setAnimationFraction",
                        ReflectionHelpers.ClassParameter.from(float.class, 0.44f));
                save(activity, root, width, prefix + "-loading", line,
                        activity.getColor(zorro ? R.color.e_primary : R.color.b_primary));
            }
            System.out.printf("%s loading line=%s retained=%s dock=%s%n", prefix, line, retained, dock);
        } finally {
            owner.destroy();
        }
    }

    @Test public void blockedTorDetailsMovesTheOriginalChecklistUntilCloseOrRecovery() throws Exception {
        final Application app = ApplicationProvider.getApplicationContext();
        for (final var skin : Appearance.Skin.values()) {
            checkDetails(app, skin, 320, 1);
            checkDetails(app, skin, 320, 2);
            checkDetails(app, skin, 720, 2);
        }
    }

    private void checkDetails(Application app, Appearance.Skin skin, int width, int scale) throws Exception {
        final String prefix = configure(app, skin, width, scale, true);
        final var owner = Robolectric.buildActivity(WebActivity.class, viewerIntent(app, DETAILS_URL)).create().visible();
        try {
            final WebActivity activity = owner.get();
            final ViewGroup root = activity.findViewById(R.id.main);
            final TorController tor = ReflectionHelpers.getField(activity, "torController");
            final var constructor = TorController.Snapshot.class.getDeclaredConstructor(TorController.State.class,
                    TorController.Failure.class, long.class, long.class, OkHttpClient.class);
            constructor.setAccessible(true);
            final var original = tor.snapshot();
            final var blocked = constructor.newInstance(TorController.State.FAILED,
                    TorController.Failure.UNAVAILABLE, 1L, 0L, null);
            try {
                ReflectionHelpers.setField(activity, "displayedPage", new ViewerPageState());
                observe(activity, tor, blocked);
                settle(activity, root, width);
                final View retry = root.findViewById(R.id.tor_retry);
                final View recovery = root.findViewById(R.id.viewer_state_bar);
                final View details = root.findViewById(R.id.viewer_network_details);
                final View toggle = root.findViewById(R.id.viewer_network_details_toggle);
                final View close = root.findViewById(R.id.viewer_details_close);
                final ScrollView scroll = root.findViewById(R.id.viewer_details_scroll);
                final ViewGroup checklist = root.findViewById(R.id.viewer_checklist);
                final var home = (ViewGroup) checklist.getParent();
                final int slot = home.indexOfChild(checklist);
                final var homeLayout = checklist.getLayoutParams();
                final int originalInk = ((TextView) checklist.getChildAt(0)).getCurrentTextColor();
                final View dock = root.findViewById(R.id.viewer_task_bar);
                final Rect blockedDock = bounds(root, dock);
                assertTrue(retry.isShown());
                save(activity, root, width, prefix + "-tor-blocked", null, 0);

                assertTrue(toggle.performClick());
                settle(activity, root, width);
                assertTrue(close.isShown() && close.isEnabled());
                assertTrue(new Rect(0, 0, width, HEIGHT).contains(bounds(root, close)));
                if (width >= 600) {
                    assertSame(home, checklist.getParent());
                    assertTrue(retry.isShown());
                    assertTrue(close.performClick());
                    return;
                }
                final ViewGroup detailsChecks = root.findViewById(R.id.viewer_details_route_checks);
                final ViewGroup activeChecklist;
                if (detailsChecks != null) {
                    assertSame(home, checklist.getParent());
                    if (!detailsChecks.isShown()) {
                        assertTrue(root.findViewById(R.id.viewer_details_connection).performClick());
                        settle(activity, root, width);
                    }
                    assertTrue(detailsChecks.isShown());
                    assertEquals(checklist.getChildCount(), detailsChecks.getChildCount());
                    activeChecklist = detailsChecks;
                } else {
                    assertSame(details, checklist.getParent());
                    assertSame(checklist, ((ViewGroup) details).getChildAt(0));
                    assertSame(checklist, root.findViewById(R.id.viewer_checklist));
                    activeChecklist = checklist;
                }
                assertFalse(retry.isShown());
                assertEquals("Details borrows recovery space without changing the dock", blockedDock, bounds(root, dock));
                assertTrue(scroll.getHeight() > 0);
                if (skin == Appearance.Skin.ZORRO) {
                    for (int i = 0; i < activeChecklist.getChildCount(); i++)
                        assertEquals(activity.getColor(R.color.e_ink),
                                ((TextView) activeChecklist.getChildAt(i)).getCurrentTextColor());
                }
                save(activity, root, width, prefix + "-tor-details-top", null, 0);
                final View last = activeChecklist.getChildAt(activeChecklist.getChildCount() - 1);
                final Rect row = bounds(scroll, last);
                scroll.scrollTo(0, Math.max(0, row.bottom - scroll.getHeight() + scroll.getPaddingBottom()));
                assertTrue("The last route check is readable",
                        last.getLocalVisibleRect(row) && row.height() >= last.getHeight() - 1);
                save(activity, root, width, prefix + "-tor-details-lower", null, 0);

                assertTrue(close.performClick());
                settle(activity, root, width);
                assertFalse(details.isShown());
                assertSame(home, checklist.getParent());
                assertEquals(slot, home.indexOfChild(checklist));
                assertSame(homeLayout, checklist.getLayoutParams());
                assertEquals(originalInk, ((TextView) checklist.getChildAt(0)).getCurrentTextColor());
                assertTrue(retry.isShown());
                assertSame(retry, root.findViewById(R.id.tor_retry));
                save(activity, root, width, prefix + "-tor-close-return", null, 0);

                assertTrue(toggle.performClick());
                final var connecting = constructor.newInstance(TorController.State.STARTING,
                        null, 2L, 0L, null);
                observe(activity, tor, connecting);
                settle(activity, root, width);
                assertTrue("An observation change leaves the open Details sheet available", details.isShown());
                assertTrue("Leaving blocked state restores the original recovery bar", recovery.isShown());
                assertSame(home, checklist.getParent());
                assertFalse(retry.isShown());
                assertEquals(0, (int) ReflectionHelpers.<Integer>getField(activity, "requestCounter"));
                System.out.printf("%s Details viewport=%d heading=%s%n",
                        prefix, scroll.getHeight(), activity.getString(R.string.checklist_title));
            } finally {
                ReflectionHelpers.setField(tor, "current", original);
            }
        } finally {
            owner.destroy();
        }
    }

    private static void observe(WebActivity activity, TorController tor, TorController.Snapshot status) {
        ReflectionHelpers.setField(tor, "current", status);
        activity.onTorStateChanged(status);
    }

    private static String configure(Application app, Appearance.Skin skin, int width, int scale, boolean tor) {
        RuntimeEnvironment.setQualifiers("cs-w" + width + "dp-h" + HEIGHT + "dp-"
                + (width > HEIGHT ? "land" : "port") + "-notnight-mdpi");
        RuntimeEnvironment.setFontScale(scale);
        assertTrue(SharedPreferencesUtils.setAppLanguage(app, "cs"));
        SharedPreferencesUtils.setAppUseJavascript(app, false);
        SharedPreferencesUtils.setAppUseTor(app, tor);
        final var mode = skin == Appearance.Skin.ZORRO ? Appearance.Mode.DARK : Appearance.Mode.LIGHT;
        assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(skin).mode(mode)));
        return skin.name().toLowerCase(Locale.ROOT) + "-" + scale * 100 + "-" + width;
    }

    private static Intent viewerIntent(Application app, String url) {
        return new Intent(app, WebActivity.class).putExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW, url);
    }

    private static void settle(WebActivity activity, View root, int width) {
        for (int pass = 0; pass < 3; pass++) {
            ReflectionHelpers.callInstanceMethod(activity, "syncScene");
            root.requestLayout();
            root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, width, HEIGHT);
        }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(240));
        assertEquals(width, root.getWidth());
        assertEquals(HEIGHT, root.getHeight());
    }

    private static Rect bounds(ViewGroup root, View child) {
        final var rect = new Rect();
        child.getDrawingRect(rect);
        root.offsetDescendantRectToMyCoords(child, rect);
        return rect;
    }

    private static void save(WebActivity activity, View root, int width, String name,
                             Rect indicator, int ink) throws Exception {
        final String output = System.getProperty("purl.viewer.frames");
        if (output == null) return;
        final var image = Bitmap.createBitmap(width, HEIGHT, Bitmap.Config.ARGB_8888);
        try {
            final var canvas = new Canvas(image);
            canvas.drawColor(AppearanceResources.color(activity, R.attr.purlBackground));
            root.draw(canvas);
            if (indicator != null) {
                int colored = 0;
                for (int y = indicator.top; y < indicator.bottom; y++)
                    for (int x = indicator.left; x < indicator.right; x++)
                        if (image.getPixel(x, y) == ink) colored++;
                assertTrue("The active progress segment is painted", colored >= 12);
            }
            try (var stream = new FileOutputStream(new File(output, name + ".png"))) {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, stream));
            }
        } finally {
            image.recycle();
        }
    }
}
