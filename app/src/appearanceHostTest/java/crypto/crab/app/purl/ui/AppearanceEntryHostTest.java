package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.widget.EditText;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import static org.junit.Assert.*;

/** Actual home/editor entry provenance; the host records outgoing intents without launching recipients. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class AppearanceEntryHostTest {
    private Application application;
    @Before public void setup() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
    }

    @Test public void typedHomeEntrySharesExactEditedOutputWithoutClosingTheManualEditor() {
        final String source = "https://example.com/?a=1&a=2";
        final String edited = "https://example.com/manual?kept=1&kept=2#exact";
        for (var skin : Appearance.Skin.values()) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application,
                    old -> old.select(skin).mode(Appearance.Mode.LIGHT)));
            final var home = Robolectric.buildActivity(MainActivity.class).setup();
            try {
                assertNull(Shadows.shadowOf(home.get()).getNextStartedActivity());
                ((EditText) home.get().findViewById(R.id.home_field)).setText(source);
                assertTrue(home.get().findViewById(R.id.manual).performClick());
                final var entry = Shadows.shadowOf(home.get()).getNextStartedActivity();
                assertNotNull(entry);
                assertEquals(PurlActivity.class.getName(), entry.getComponent().getClassName());
                assertEquals(source, entry.getStringExtra(ViewUtils.URL_TYPED_ENTRY));
                assertFalse(entry.hasExtra(ViewUtils.URL_TO_PROCESS));
                final var editor = Robolectric.buildActivity(PurlActivity.class, entry).setup();
                try {
                    assertEquals(source, ((EditText) editor.get().findViewById(R.id.original_url)).getText().toString());
                    ((EditText) editor.get().findViewById(R.id.base_url)).setText(edited);
                    assertTrue(editor.get().findViewById(R.id.action_share).performClick());
                    assertShared(editor.get(), edited);
                    assertFalse(editor.get().isFinishing());
                } finally { editor.pause().stop().destroy(); }
            } finally { home.pause().stop().destroy(); }
        }
    }

    @Test public void externalEntryRetainsItsOriginalCloseAfterExplicitShareBehavior() {
        final String source = "https://example.com/?a=1&a=2";
        for (var skin : Appearance.Skin.values()) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application,
                    old -> old.select(skin).mode(Appearance.Mode.LIGHT)));
            final var entry = new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, source);
            final var editor = Robolectric.buildActivity(PurlActivity.class, entry).setup();
            try {
                assertTrue(editor.get().findViewById(R.id.action_share).performClick());
                assertShared(editor.get(), "https://example.com/");
                assertTrue(editor.get().isFinishing());
            } finally { editor.pause().stop().destroy(); }
        }
    }

    @Test public void homeDraftAndFoldedTipsSurviveConfigurationRecreation() {
        final String draft = "https://example.com/?draft=not-yet-submitted";
        for (var skin : Appearance.Skin.values()) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application,
                    old -> old.select(skin).mode(Appearance.Mode.LIGHT)));
            final var home = Robolectric.buildActivity(MainActivity.class).setup();
            try {
                ((EditText) home.get().findViewById(R.id.home_field)).setText(draft);
                final boolean hasTips = home.get().findViewById(R.id.tips_card) != null;
                if (hasTips) {
                    assertTrue(home.get().findViewById(R.id.tips_hide).performClick());
                    assertEquals(View.GONE, home.get().findViewById(R.id.tips_card).getVisibility());
                }
                home.recreate();
                assertEquals(draft, ((EditText) home.get().findViewById(R.id.home_field)).getText().toString());
                if (hasTips) assertEquals(View.GONE, home.get().findViewById(R.id.tips_card).getVisibility());
                assertNull(Shadows.shadowOf(home.get()).getNextStartedActivity());
            } finally { home.pause().stop().destroy(); }
        }
    }

    @Test public void actualEditorFieldsKeepTheirVisibleLabelRelationshipsInBothSkins() {
        for (var skin : Appearance.Skin.values()) {
            assertTrue(SharedPreferencesUtils.updateAppearance(application,
                    old -> old.select(skin).mode(Appearance.Mode.LIGHT)));
            final var editor = Robolectric.buildActivity(PurlActivity.class,
                    new Intent(application, PurlActivity.class)
                            .putExtra(ViewUtils.URL_TO_PROCESS, "https://example.com/?a=1")).setup();
            try {
                assertEquals("Visible output heading labels the real editor", R.id.base_url,
                        editor.get().findViewById(R.id.cleaning_output_label).getLabelFor());
                assertEquals("Source heading labels the explicit original editor", R.id.original_url,
                        editor.get().findViewById(R.id.cleaning_source_label).getLabelFor());
            } finally { editor.pause().stop().destroy(); }
        }
    }

    private static void assertShared(PurlActivity editor, String exactOutput) {
        final var chooser = Shadows.shadowOf(editor).getNextStartedActivity();
        assertNotNull(chooser);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        final Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(send);
        assertEquals(Intent.ACTION_SEND, send.getAction());
        assertEquals(exactOutput, send.getStringExtra(Intent.EXTRA_TEXT));
        assertNull(Shadows.shadowOf(editor).getNextStartedActivity());
    }
}
