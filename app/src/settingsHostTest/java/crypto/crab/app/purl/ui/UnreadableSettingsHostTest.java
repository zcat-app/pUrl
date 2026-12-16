package crypto.crab.app.purl.ui;

import static org.junit.Assert.*;

import android.app.Application;
import android.content.Intent;
import android.widget.CompoundButton;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.nio.file.Files;
import java.util.Locale;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.ui.web.ExplicitVisitActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class UnreadableSettingsHostTest {
    @Test public void coldUnreadableAuthorityLocksBothPagesAndNeverStartsTorForAbout() throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        SettingsWriterFixture.reset();
        var original = Locale.getDefault();
        var file = app.getFilesDir().toPath().resolve("browsing-v1");
        byte[] corrupt = {1, 7, 101, 110, 0};
        try {
            Files.write(file, corrupt);
            Locale.setDefault(Locale.forLanguageTag("es"));
            SharedPreferencesUtils.initializeBrowsing(app);
            assertTrue(SharedPreferencesUtils.didBrowsingLoadFail(app));
            assertEquals("es", SharedPreferencesUtils.getAppLanguage(app));
            assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> Appearance.defaults().select(Appearance.Skin.CLEAR)));
            assertFalse(TorController.get(app).hasStarted());
            var home = Robolectric.buildActivity(MainActivity.class).setup();
            try {
                assertTrue(home.get().findViewById(R.id.home_overflow).performClick());
                var field = MainActivity.class.getDeclaredField("choice");
                field.setAccessible(true);
                var menu = (android.app.Dialog) field.get(home.get());
                assertTrue(menu.findViewById(R.id.about).performClick());
                checkAbout(Shadows.shadowOf(home.get()).getNextStartedActivity());
            } finally { home.pause().stop().destroy(); }
            var owner = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                for (int pass = 0; pass < 2; pass++) {
                    if (pass == 1) owner.recreate();
                    var screen = owner.get();
                    var pages = SettingsSectionsHostTest.settings(screen);
                    pages.show(SettingsPresentation.Page.BROWSING);
                    SettingsSectionsHostTest.layout(pages.root);
                    assertTrue(pages.browsingError.isShown());
                    assertEquals(screen.getString(R.string.preference_load_failed), pages.browsingError.getText().toString());
                    for (int id : new int[]{R.id.tor_switch, R.id.js_switch, R.id.safe_browsing_switch}) {
                        CompoundButton toggle = screen.findViewById(id);
                        assertFalse(toggle.isEnabled());
                        assertEquals(id != R.id.js_switch, toggle.isChecked());
                    }
                    pages.show(SettingsPresentation.Page.HOME);
                    pages.language();
                    SettingsSectionsHostTest.dialogLayout(pages.ui.dialog);
                    assertTrue(pages.languageError.isShown());
                    assertEquals(screen.getString(R.string.preference_load_failed), pages.languageError.getText().toString());
                    for (int id : new int[]{R.id.english, R.id.spanish, R.id.czech, R.id.russian})
                        assertFalse(pages.languages.findViewById(id).isEnabled());
                    assertEquals(R.id.spanish, pages.languages.getCheckedRadioButtonId());
                    pages.ui.dismiss();
                    assertTrue(screen.findViewById(R.id.settings_sections_menu).performClick());
                    assertTrue(pages.ui.dialog.findViewById(R.id.about).performClick());
                    checkAbout(Shadows.shadowOf(screen).getNextStartedActivity());
                    assertArrayEquals(corrupt, Files.readAllBytes(file));
                }
            } finally { owner.pause().stop().destroy(); }
            assertFalse(SharedPreferencesUtils.setAppUseTor(app, false));
            assertArrayEquals(corrupt, Files.readAllBytes(file));
            assertFalse(TorController.get(app).hasStarted());
        } finally {
            Locale.setDefault(original);
            Files.deleteIfExists(file);
            SettingsWriterFixture.reset();
        }
    }

    private static void checkAbout(Intent intent) {
        assertEquals(AboutActivity.class.getName(), intent.getComponent().getClassName());
        var about = Robolectric.buildActivity(AboutActivity.class, intent).setup();
        try {
            assertFalse(TorController.get(about.get()).hasStarted());
            about.recreate();
            assertFalse(TorController.get(about.get()).hasStarted());
            assertTrue(about.get().findViewById(R.id.about_github).performClick());
            Intent viewer = Shadows.shadowOf(about.get()).getNextStartedActivity();
            assertEquals(ExplicitVisitActivity.class.getName(), viewer.getComponent().getClassName());
            assertTrue(viewer.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, false));
            assertFalse(TorController.get(about.get()).hasStarted());
        } finally { about.pause().stop().destroy(); }
    }
}
