package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.VisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import static org.junit.Assert.*;

/** The child's header caption through the PRODUCTION skinned header layouts and the production hook. No viewer, route or WebView exists. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class ArchiveOnlineCaptionHostTest {
    private static final String WEB = "https://www.bbc.com/news/articles/c0lz3x#frag";
    private static final String ONION = "https://pg6mmjiyjmcrsslvykfwnntlaru7p5svn6y2ymmju6nubxndf4pscryd.onion/";
    private static final String[][] EXPECT = {
            {"en", "Web", "Onion service"}, {"cs", "Web", "Onion služba"},
            {"es", "Web", "Servicio onion"}, {"ru", "Веб", "Onion-сервис"}};

    @Test public void childHeaderNamesItsDestinationInBothSkinsAndAllLocalesWithoutPreview() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String[] locale : EXPECT) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale[0]));
            RuntimeEnvironment.setQualifiers(locale[0] + "-w411dp-h891dp-port-notnight-xhdpi");
            for (var skin : Appearance.Skin.values()) {
                final var selected = Appearance.defaults().select(skin);
                assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
                final var controller = Robolectric.buildActivity(VisitActivity.class, new Intent(application, VisitActivity.class));
                controller.setup();
                try {
                    final AppearanceActivity host = controller.get();
                    final View root = host.getLayoutInflater().inflate(AppearanceActivity.skinLayout(host, R.layout.webview_activity), null, false);
                    final TextView caption = root.findViewById(R.id.label);
                    final String preview = caption.getText().toString();
                    final String name = skin + "/" + locale[0];
                    ArchiveOnlineActivity.captionDestination(caption, host, WEB);
                    assertEquals(name, locale[1], caption.getText().toString());
                    assertNotEquals(name, preview, caption.getText().toString());
                    ArchiveOnlineActivity.captionDestination(caption, host, ONION);
                    assertEquals(name, locale[2], caption.getText().toString());
                    assertTrue(name + " keeps the heading role", caption.isAccessibilityHeading());
                    assertEquals(name, View.VISIBLE, caption.getVisibility());
                    assertNotNull(name + " host title and URL rows stay", root.findViewById(R.id.viewer_host_title));
                    assertNotNull(root.findViewById(R.id.web_url));
                    // An unusable destination changes nothing (the Activity finishes on it anyway) and a missing caption is ignored.
                    caption.setText("kept");
                    ArchiveOnlineActivity.captionDestination(caption, host, "file:///no");
                    ArchiveOnlineActivity.captionDestination(caption, host, null);
                    assertEquals("kept", caption.getText().toString());
                    ArchiveOnlineActivity.captionDestination(null, host, WEB);
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }
}
