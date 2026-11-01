package crypto.crab.app.purl.ui.web;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.os.SystemClock;
import android.text.Spannable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/**
 * The selection contract on the REAL connected surfaces that are selectable: the archive "Open online?" confirmation message (built by the production
 * presenter with its caller spans, as {@code ArchiveLinksController.confirm} builds it) and the shared I2P destination field inflated from the viewer's
 * layouts, in both skins. Real MotionEvents and the platform's long-press timer; the platform's copy command. Host only.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6SelectionSurfacesHostTest {
    private static void longPressAt(ViewerUrlTextView f, int offset) {
        final android.text.Layout l = f.getLayout();
        final int line = l.getLineForOffset(offset);
        final float x = (l.getPrimaryHorizontal(offset) + l.getPrimaryHorizontal(offset + 1)) / 2f + f.getTotalPaddingLeft() - f.getScrollX(), y = (l.getLineTop(line) + l.getLineBottom(line)) / 2f + f.getTotalPaddingTop() - f.getScrollY();
        final long down = SystemClock.uptimeMillis();
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            if (action == MotionEvent.ACTION_UP) ShadowLooper.idleMainLooper(ViewConfiguration.getLongPressTimeout() + 100, TimeUnit.MILLISECONDS);
            final MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
            try { f.dispatchTouchEvent(event); } finally { event.recycle(); }
        }
        ShadowLooper.idleMainLooper();
    }

    private static String selected(ViewerUrlTextView f) { return f.getText().subSequence(Math.min(f.getSelectionStart(), f.getSelectionEnd()), Math.max(f.getSelectionStart(), f.getSelectionEnd())).toString(); }

    @Test public void theArchiveConfirmationMessageAndTheI2pDestinationSelectTheIntendedWordInBothSkins() {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final boolean zorro = skin == Appearance.Skin.values()[0] ? AppearanceActivity.isZorro(application) : AppearanceActivity.isZorro(application);
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final boolean isZorro = AppearanceActivity.isZorro(host);
                final String destination = "https://a.example/?id=abc&x=1";
                // the confirmation exactly as ArchiveLinksController.confirm builds it
                final String confirmation = host.getString(R.string.archive_online_confirmation, destination, host.getString(R.string.archive_route_direct));
                final ViewerUrlTextView message = new ViewerUrlTextView(host);
                message.setUrlsOnly(true);
                message.setId(android.R.id.message);
                message.setTextSize(16);
                message.setTextIsSelectable(true);
                final View content = ViewerPresentation.archiveConfirmation(host, isZorro, message, "Web");
                ViewerPresentation.styleArchiveMessage(message, confirmation, destination, ViewerPresentation.routeGlyph(host, isZorro, false));
                final FrameLayout frame = new FrameLayout(host);
                frame.addView(content, new FrameLayout.LayoutParams(Math.round(380 * host.getResources().getDisplayMetrics().density), -2));
                host.setContentView(frame);
                ShadowLooper.idleMainLooper();
                assertTrue(skin + ": laid out", message.getLayout() != null && message.getHeight() > 0);
                final int at = message.getText().toString().indexOf("abc");
                assertTrue(skin + ": the address carries unit spans before selection", message.unitSpans() > 0);
                longPressAt(message, at + 1);
                assertEquals(skin + ": the intended value, without its separator", "abc", selected(message));
                assertTrue(skin + ": platform wrapping while selecting; caller spans kept", message.selecting() && message.unitSpans() == 0
                        && ((android.text.Spanned) message.getText()).getSpans(0, message.length(), ViewerPresentation.RouteGlyphSpan.class).length == 1); // (E also insets the destination paragraph: WellInsetSpan)
                assertEquals(skin + ": the canonical confirmation", confirmation, message.getText().toString());
                assertTrue(message.onTextContextMenuItem(android.R.id.copy));
                assertEquals("abc", ((android.content.ClipboardManager) application.getSystemService(android.content.Context.CLIPBOARD_SERVICE)).getPrimaryClip().getItemAt(0).getText().toString());
                android.text.Selection.setSelection((Spannable) message.getText(), 0);
                ShadowLooper.idleMainLooper();
                assertFalse(skin + ": ended", message.selecting());
                assertTrue(skin + ": design wrapping back", message.unitSpans() > 0);

                // the shared I2P destination field
                final FrameLayout i2pFrame = new FrameLayout(host);
                final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.i2p_visit_activity), i2pFrame, false);
                i2pFrame.addView(root, new FrameLayout.LayoutParams(Math.round(380 * host.getResources().getDisplayMetrics().density), -2));
                host.setContentView(i2pFrame);
                final ViewerUrlTextView field = (ViewerUrlTextView) root.findViewById(R.id.i2p_visit_destination);
                ViewerUrlBreaks.show(field, "http://stats.i2p/cgi-bin/x", ViewerUrlBreaks.Kind.URL, false);
                ShadowLooper.idleMainLooper();
                assertTrue(field.isTextSelectable() && field.getLayout() != null);
                longPressAt(field, "http://stats.i2p/cgi-bin/x".indexOf("i2p") + 1);
                assertEquals(skin + ": the domain without the trailing slash", "stats.i2p", selected(field));
                assertTrue(field.selecting() && field.unitSpans() == 0);
                assertEquals("http://stats.i2p/cgi-bin/x", field.getText().toString());
            } finally { controller.pause().stop().destroy(); }
        }
    }
}
