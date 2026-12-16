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
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.RequestUtils;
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

    /** Exercise real Settings writes and About link dispatch without bootstrapping a native service in the host. */
    public static final class LocalAbout extends AboutActivity {
        @Override protected boolean shouldStartTor() { return false; }
    }

    @Test public void aboutLinksUseOnlyTheLatestConfirmedChoiceAtTap() throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        SettingsWriterFixture.reset();
        try {
            for (boolean original : new boolean[]{false, true}) {
                for (boolean refuse : new boolean[]{false, true}) {
                    assertTrue(SharedPreferencesUtils.setAppUseTor(app, original));
                    var pending = app.getFilesDir().toPath().resolve("browsing-v1.new");
                    var release = new java.util.concurrent.CountDownLatch(1);
                    var settings = Robolectric.buildActivity(SettingsActivity.class).setup();
                    try {
                        if (refuse) Files.createDirectory(pending);
                        var hold = SettingsWriterFixture.writer().submit(() -> {
                            assertTrue(release.await(15, java.util.concurrent.TimeUnit.SECONDS));
                            return null;
                        });
                        SettingsSectionsHostTest.settings(settings.get()).show(SettingsPresentation.Page.BROWSING);
                        CompoundButton toggle = settings.get().findViewById(R.id.tor_switch);
                        assertTrue(toggle.isEnabled());
                        toggle.performClick();
                        assertFalse(toggle.isEnabled());
                        assertEquals(original, SharedPreferencesUtils.isAppUseTor(app));
                        var about = Robolectric.buildActivity(LocalAbout.class).setup();
                        try {
                            assertLink(about.get(), R.id.about_bluesky, RequestUtils.BLUESKY_URL, original);
                            release.countDown();
                            hold.get(5, java.util.concurrent.TimeUnit.SECONDS);
                            SettingsWriterFixture.settle();
                            boolean confirmed = refuse ? original : !original;
                            assertTrue(toggle.isEnabled());
                            assertEquals(confirmed, toggle.isChecked());
                            assertEquals(confirmed, SharedPreferencesUtils.isAppUseTor(app));
                            assertLink(about.get(), R.id.about_github, RequestUtils.PROJECT_GITHUB_URL, confirmed);
                            about.recreate();
                            assertLink(about.get(), R.id.about_bluesky, RequestUtils.BLUESKY_URL, confirmed);
                        } finally { about.pause().stop().destroy(); }
                    } finally {
                        release.countDown();
                        SettingsWriterFixture.settle();
                        settings.pause().stop().destroy();
                        if (refuse) Files.deleteIfExists(pending);
                    }
                }
            }
        } finally { SettingsWriterFixture.reset(); }
    }

    @Test public void restoredDirectAboutUsesUnreadableFallbackForNewLinksWithoutStartingTor() throws Exception {
        Application app = ApplicationProvider.getApplicationContext();
        SettingsWriterFixture.reset();
        var file = app.getFilesDir().toPath().resolve("browsing-v1");
        byte[] corrupt = {1, 7, 101, 110, 0};
        try {
            assertTrue(SharedPreferencesUtils.setAppUseTor(app, false));
            var state = new android.os.Bundle();
            var prior = Robolectric.buildActivity(AboutActivity.class).setup();
            prior.pause().saveInstanceState(state).stop().destroy();
            assertFalse(state.getBoolean("viewer.withTor", true));
            SettingsWriterFixture.reset();
            Files.write(file, corrupt);
            SharedPreferencesUtils.initializeBrowsing(app);
            assertTrue(SharedPreferencesUtils.didBrowsingLoadFail(app));
            var restored = Robolectric.buildActivity(AboutActivity.class).setup(state);
            try {
                assertFalse(TorController.get(app).hasStarted());
                assertLink(restored.get(), R.id.about_github, RequestUtils.PROJECT_GITHUB_URL, true);
                assertFalse(TorController.get(app).hasStarted());
                assertArrayEquals(corrupt, Files.readAllBytes(file));
            } finally { restored.pause().stop().destroy(); }
        } finally {
            Files.deleteIfExists(file);
            SettingsWriterFixture.reset();
        }
    }

    private static void assertLink(AboutActivity about, int id, String address, boolean tor) {
        assertTrue(about.findViewById(id).performClick());
        var launch = Shadows.shadowOf(about).getNextStartedActivity();
        assertNotNull(launch);
        // No external browser is installed in this host. Direct takes the explicit in-app fallback.
        assertEquals(ExplicitVisitActivity.class.getName(), launch.getComponent().getClassName());
        assertEquals(tor, launch.getBooleanExtra(ExplicitVisitActivity.WITH_TOR, !tor));
        assertEquals(address, launch.getStringExtra(WebActivity.URL_TO_LOAD_IN_WEBVIEW));
        assertNull(Shadows.shadowOf(about).getNextStartedActivity());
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
