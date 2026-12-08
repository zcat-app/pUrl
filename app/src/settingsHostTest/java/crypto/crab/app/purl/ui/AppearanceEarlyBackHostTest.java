package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioGroup;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class AppearanceEarlyBackHostTest {
    private static final Appearance INITIAL = Appearance.defaults().mode(Appearance.Mode.LIGHT);
    private static final Appearance CHOSEN = INITIAL.select(Appearance.Skin.ZORRO);
    private static final String DRAFT = "https://example.invalid/p076?utm_source=fixture";

    private enum Completion { LANDING, HOME, BEFORE_HOME_FOCUS }

    @Test public void acceptedSaveUpdatesFocusedSettingsLandingAndItsHome() throws Exception {
        observe(Completion.LANDING, false, false);
    }

    @Test public void acceptedSaveUpdatesTheReturnedHomeAfterBothBacks() throws Exception {
        observe(Completion.HOME, false, false);
    }

    @Test public void acceptedSaveWaitsForOriginalHomesFocusAcrossSettingsDestruction() throws Exception {
        observe(Completion.BEFORE_HOME_FOCUS, false, false);
    }

    @Test public void anotherOwnerInvalidatesTheAcceptedHandoff() throws Exception {
        observe(Completion.BEFORE_HOME_FOCUS, true, false);
    }

    @Test public void aDifferentSavedChoiceInvalidatesTheAcceptedHandoff() throws Exception {
        observe(Completion.BEFORE_HOME_FOCUS, false, true);
    }

    private void observe(Completion completion, boolean anotherOwner, boolean superseded) throws Exception {
        final var app = initializeAppearance();
        final var preference = app.getFilesDir().toPath().resolve("appearance-v1");
        final String oldRecord = Files.readString(preference);
        final var home = Robolectric.buildActivity(MainActivity.class).setup();
        final var originalHome = home.get();
        ((EditText) originalHome.findViewById(R.id.home_field)).setText(DRAFT);
        final int route = SharedPreferencesUtils.isAppUseTor(app) ? R.id.visit_route_direct : R.id.visit_route_tor;
        originalHome.findViewById(R.id.home_route_toggle).performClick();
        originalHome.findViewById(route).performClick();
        assertEquals(route, ((RadioGroup) originalHome.findViewById(R.id.home_route_choices)).getCheckedRadioButtonId());
        home.windowFocusChanged(false).pause().stop();
        final var settings = Robolectric.buildActivity(SettingsActivity.class).setup().windowFocusChanged(true);
        final var originalSettings = settings.get();
        assertEquals(originalHome.getTaskId(), originalSettings.getTaskId());

        boolean settingsDestroyed = false;
        boolean homeResumed = false;
        try (var writer = new PausedWriter()) {
            chooseZorro(originalSettings);
            assertEquals(oldRecord, Files.readString(preference));

            originalSettings.getOnBackPressedDispatcher().onBackPressed();
            assertTrue(originalSettings.findViewById(R.id.settings_appearance_open).isShown());
            assertTrue(originalSettings.hasWindowFocus());
            assertEquals(INITIAL, SharedPreferencesUtils.getAppearance(app));
            assertEquals(oldRecord, Files.readString(preference));

            if (completion == Completion.LANDING) {
                writer.completeSave();
                assertAccepted(app, preference);
                assertNotSame(originalSettings, settings.get());
                assertTrue(settings.get().findViewById(R.id.settings_appearance_open).isShown());
                assertEquals(CHOSEN.effective(false), settings.get().presentation());
                assertNotSame(originalHome, home.get());
            }

            settings.get().getOnBackPressedDispatcher().onBackPressed();
            assertTrue("Back finishes Settings even while the writer is blocked", settings.get().isFinishing());
            if (completion == Completion.BEFORE_HOME_FOCUS) {
                writer.completeSave();
                assertAccepted(app, preference);
                assertSame("Settings is finishing and Home cannot be recreated before focus", originalHome, home.get());
            }
            settings.windowFocusChanged(false).pause().stop().destroy();
            settingsDestroyed = true;
            home.restart().resume().visible();
            homeResumed = true;
            if (completion == Completion.BEFORE_HOME_FOCUS) {
                assertSame("Resumed Home is still waiting for window focus", originalHome, home.get());
                if (anotherOwner) {
                    var intervening = Robolectric.buildActivity(SettingsActivity.class).setup();
                    intervening.pause().stop().destroy();
                }
                if (superseded) {
                    assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> CHOSEN.mode(Appearance.Mode.LIGHT)));
                }
            }
            home.windowFocusChanged(true);

            if (completion == Completion.HOME) {
                assertEquals(INITIAL, SharedPreferencesUtils.getAppearance(app));
                assertEquals(oldRecord, Files.readString(preference));
                assertEquals(View.GONE, originalHome.findViewById(R.id.appearance_pending_notice).getVisibility());
                writer.completeSave();
                assertAccepted(app, preference);
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            final var returned = home.get();
            if (anotherOwner || superseded) {
                assertSame(originalHome, returned);
                assertEquals(INITIAL.effective(false), returned.presentation());
                returned.refreshAppearanceNotice();
                assertEquals(View.VISIBLE, returned.findViewById(R.id.appearance_pending_notice).getVisibility());
            } else {
                assertNotSame("The existing Home owner was recreated in place", originalHome, returned);
                assertEquals(CHOSEN.effective(false), returned.presentation());
                assertEquals(View.GONE, returned.findViewById(R.id.appearance_pending_notice).getVisibility());
            }
            assertEquals(originalHome.getTaskId(), returned.getTaskId());
            assertEquals(DRAFT, ((EditText) returned.findViewById(R.id.home_field)).getText().toString());
            assertEquals(route, ((RadioGroup) returned.findViewById(R.id.home_route_choices)).getCheckedRadioButtonId());
        } finally {
            if (!settingsDestroyed) settings.pause().stop().destroy();
            if (homeResumed) home.pause().stop();
            home.destroy();
        }
    }

    @Test public void failedSaveAfterBackDoesNotRelaunchHome() throws Exception {
        final var app = initializeAppearance();
        final var directory = app.getFilesDir().toPath();
        final var pending = Files.createDirectory(directory.resolve("appearance-v1.pending"));
        final var blocker = Files.createFile(pending.resolve("fixture"));
        final var preference = directory.resolve("appearance-v1");
        final var oldRecord = Files.readString(preference);
        final var home = Robolectric.buildActivity(MainActivity.class).setup();
        final var originalHome = home.get();
        ((EditText) originalHome.findViewById(R.id.home_field)).setText(DRAFT);
        home.windowFocusChanged(false).pause().stop();
        final var settings = Robolectric.buildActivity(SettingsActivity.class).setup().windowFocusChanged(true);
        boolean settingsDestroyed = false;
        try (var writer = new PausedWriter()) {
            chooseZorro(settings.get());
            backTwice(settings.get());
            settings.pause().stop().destroy();
            settingsDestroyed = true;
            home.restart().resume().visible().windowFocusChanged(true);
            writer.completeSave();
            assertSame(originalHome, home.get());
            assertEquals(DRAFT, ((EditText) originalHome.findViewById(R.id.home_field)).getText().toString());
            assertEquals(INITIAL.effective(false), originalHome.presentation());
            assertEquals(INITIAL, SharedPreferencesUtils.getAppearance(app));
            assertEquals(oldRecord, Files.readString(preference));
            assertEquals(View.GONE, originalHome.findViewById(R.id.appearance_pending_notice).getVisibility());
        } finally {
            if (!settingsDestroyed) settings.pause().stop().destroy();
            home.destroy();
            Files.delete(blocker);
            Files.delete(pending);
        }
    }

    @Test public void anOpenCleaningDraftStillDefersAfterEarlyBack() throws Exception {
        final var app = initializeAppearance();
        final var launch = new Intent(app, PurlActivity.class).putExtra(ViewUtils.URL_TYPED_ENTRY, DRAFT);
        final var cleaning = Robolectric.buildActivity(PurlActivity.class, launch).setup();
        final var editor = cleaning.get();
        cleaning.windowFocusChanged(false).pause().stop();
        final var settings = Robolectric.buildActivity(SettingsActivity.class).setup().windowFocusChanged(true);
        boolean settingsDestroyed = false;
        try (var writer = new PausedWriter()) {
            chooseZorro(settings.get());
            backTwice(settings.get());
            settings.pause().stop().destroy();
            settingsDestroyed = true;
            cleaning.restart().resume().visible().windowFocusChanged(true);
            writer.completeSave();
            assertAccepted(app, app.getFilesDir().toPath().resolve("appearance-v1"));
            assertSame(editor, cleaning.get());
            assertEquals(DRAFT, ((EditText) editor.findViewById(R.id.original_url)).getText().toString());
            assertEquals(INITIAL.effective(false), editor.presentation());
            assertEquals(View.VISIBLE, editor.findViewById(R.id.appearance_pending_notice).getVisibility());
        } finally {
            if (!settingsDestroyed) settings.pause().stop().destroy();
            cleaning.destroy();
        }
    }

    private static Application initializeAppearance() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        final Application app = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app, "en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(app, old -> INITIAL));
        return app;
    }

    private static void chooseZorro(SettingsActivity settings) {
        assertTrue(settings.findViewById(R.id.settings_appearance_open).performClick());
        settings.findViewById(R.id.skin_zorro).performClick();
        assertFalse("Settings reflects the queued write", settings.findViewById(R.id.skin_zorro).isEnabled());
    }

    private static void backTwice(SettingsActivity settings) {
        settings.getOnBackPressedDispatcher().onBackPressed();
        assertTrue(settings.findViewById(R.id.settings_appearance_open).isShown());
        settings.getOnBackPressedDispatcher().onBackPressed();
        assertTrue(settings.isFinishing());
    }

    private static final class PausedWriter implements AutoCloseable {
        private final ExecutorService writer;
        private final CountDownLatch release = new CountDownLatch(1);
        private final Future<Void> gate;

        PausedWriter() throws Exception {
            final var field = SettingsActivity.class.getDeclaredField("APPEARANCE_WRITER");
            field.setAccessible(true);
            writer = (ExecutorService) field.get(null);
            final var entered = new CountDownLatch(1);
            gate = writer.submit(() -> {
                entered.countDown();
                if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("Appearance writer barrier timed out");
                return null;
            });
            assertTrue("Barrier occupies the actual appearance writer", entered.await(5, TimeUnit.SECONDS));
        }

        void completeSave() throws Exception {
            release.countDown();
            writer.submit(() -> {}).get(5, TimeUnit.SECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }

        @Override public void close() throws Exception {
            release.countDown();
            gate.get(5, TimeUnit.SECONDS);
        }
    }

    private static void assertAccepted(Application app, java.nio.file.Path preference) throws Exception {
        assertEquals(CHOSEN, SharedPreferencesUtils.getAppearance(app));
        assertEquals("1:" + CHOSEN.skin().ordinal() + CHOSEN.clearMode().ordinal() + CHOSEN.zorroMode().ordinal() + "\n",
                Files.readString(preference));
    }
}
