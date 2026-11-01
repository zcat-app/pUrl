package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.widget.FrameLayout;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

/**
 * Shared-caller FIELD contract of the I2P destination (cycle 6). The I2P Visit consumer is a separate Activity and is neither reviewed nor
 * edited here; this only checks that the field it inflates from the viewer's layouts is still the viewer's own URL owner, selectable as in the
 * original app, showing the canonical destination, in both skins, with the shared owner's lifecycle (lazy spans, unchanged characters).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ViewerCycle6SharedFieldHostTest {
    @Test public void theI2pDestinationFieldIsTheViewersOwnerInBothSkinsAndStaysSelectableAndCanonical() {
        final Application application = ApplicationProvider.getApplicationContext();
        final String destination = "http://stats.i2p/cgi-bin/newhosts.cgi?id=abc&x=1#section-fragment_one";
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        for (var skin : Appearance.Skin.values()) {
            final var selected = Appearance.defaults().select(skin).mode(Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class)).setup();
            try {
                final AppearanceActivity host = controller.get();
                final FrameLayout frame = new FrameLayout(host);
                final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.i2p_visit_activity), frame, false);
                frame.addView(root);
                final View field = root.findViewById(R.id.i2p_visit_destination);
                assertTrue(skin + ": the destination field is the viewer's URL owner", field instanceof ViewerUrlTextView);
                final ViewerUrlTextView url = (ViewerUrlTextView) field;
                assertTrue(skin + ": selectable, as in the original layout", url.isTextSelectable());
                ViewerUrlBreaks.show(url, destination, ViewerUrlBreaks.Kind.URL, false);
                assertEquals(skin + ": the canonical destination", destination, url.getText().toString());
                assertEquals("no span work before the field is measured (a hidden panel pays nothing)", 0, url.installs());
                final int w = Math.round(160 * host.getResources().getDisplayMetrics().density);
                url.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                url.layout(0, 0, url.getMeasuredWidth(), url.getMeasuredHeight());
                assertEquals(skin + ": still canonical after layout", destination, url.getText().toString());
                assertTrue(skin + ": the units were applied at the real width", url.installs() == 1 && url.unitSpans() > 0);
                assertNull(skin + ": no second spoken copy", url.getContentDescription());
            } finally { controller.pause().stop().destroy(); }
        }
    }
}
