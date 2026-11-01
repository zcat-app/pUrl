package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.content.res.Configuration;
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
import java.io.File;
import static org.junit.Assert.*;

/** Actual editor/presentation contexts on the host; deliberately no production Application/native engines. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class AppearanceHostLifecycleTest {
    private Application application;
    @Before public void setup() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults()));
    }
    @Test public void rejectedDurableWriteKeepsPublishedSelectionAndUnrelatedPreference() throws Exception {
        var selected = Appearance.defaults().select(Appearance.Skin.ZORRO).mode(Appearance.Mode.LIGHT);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
        boolean oldTor = SharedPreferencesUtils.isAppUseTor(application);
        File blockedPending = new File(application.getFilesDir(), "appearance-v1.pending");
        assertTrue(blockedPending.mkdir());
        final var retained = new File(blockedPending, "fixture");
        assertTrue(retained.createNewFile());
        try {
            assertFalse(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults()));
            assertEquals(selected, SharedPreferencesUtils.getAppearance(application));
            assertEquals(oldTor, SharedPreferencesUtils.isAppUseTor(application));
        } finally { assertTrue(retained.delete()); assertTrue(blockedPending.delete()); }
    }
    @Test public void pendingSkinChangeKeepsActualDraftContextAndStartsNoActivity() {
        final String source = "https://example.com/?utm_source=synthetic&id=7";
        final var intent = new Intent(application, PurlActivity.class).putExtra(ViewUtils.URL_TO_PROCESS, source);
        final var owner = Robolectric.buildActivity(PurlActivity.class, intent).setup();
        try {
            final var editor = owner.get();
            final EditText output = editor.findViewById(R.id.base_url);
            output.setText("https://example.com/?manual=changed");
            assertTrue(output.requestFocus());
            output.setSelection(5, 12);
            final String before = output.getText().toString();
            assertNull(Shadows.shadowOf(editor).getNextStartedActivity());
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> old.select(Appearance.Skin.ZORRO)));
            AppearanceActivity.appearanceSaved();
            assertSame(editor, owner.get());
            assertEquals(Appearance.Skin.CLEAR, editor.presentation().skin());
            assertEquals(source, ((EditText) editor.findViewById(R.id.original_url)).getText().toString());
            assertEquals(before, output.getText().toString());
            assertTrue(output.isFocused());
            assertEquals(5, output.getSelectionStart());
            assertEquals(12, output.getSelectionEnd());
            assertEquals(View.VISIBLE, editor.findViewById(R.id.appearance_pending_notice).getVisibility());
            assertNull(Shadows.shadowOf(editor).getNextStartedActivity());
            editor.findViewById(R.id.action_undo).performClick();
            assertNotEquals(before, output.getText().toString());
        } finally { owner.pause().stop().destroy(); }
    }
    @Test public void normalFinalClosureAllowsNextSessionToUseSavedSkin() {
        final var oldOwner = Robolectric.buildActivity(PurlActivity.class).setup();
        assertEquals(Appearance.Skin.CLEAR, oldOwner.get().presentation().skin());
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> old.select(Appearance.Skin.ZORRO)));
        oldOwner.pause().stop().destroy();
        final var next = Robolectric.buildActivity(PurlActivity.class).setup();
        try {
            assertEquals(Appearance.Skin.ZORRO, next.get().presentation().skin());
            assertTrue(next.get().presentation().dark());
            assertNull(Shadows.shadowOf(next.get()).getNextStartedActivity());
        } finally { next.pause().stop().destroy(); }
    }
    @Test public void systemUiModeEventPinsExistingEditorAndItsDraftWithoutLaunchingWork() {
        final var owner = Robolectric.buildActivity(PurlActivity.class).setup();
        try {
            final var editor = owner.get();
            ((EditText) editor.findViewById(R.id.original_url)).setText("https://example.com/?x=1");
            final var config = new Configuration(editor.getResources().getConfiguration());
            config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | Configuration.UI_MODE_NIGHT_YES;
            editor.onConfigurationChanged(config);
            assertSame(editor, owner.get());
            assertFalse(editor.presentation().dark());
            assertEquals("https://example.com/?x=1", ((EditText) editor.findViewById(R.id.original_url)).getText().toString());
            assertEquals(View.VISIBLE, editor.findViewById(R.id.appearance_pending_notice).getVisibility());
            assertNull(Shadows.shadowOf(editor).getNextStartedActivity());
        } finally { owner.pause().stop().destroy(); }
    }
}
