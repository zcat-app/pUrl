package crypto.crab.app.purl.ui;

import android.app.Application;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.button.MaterialButtonToggleGroup;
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
import java.io.File;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/** Real Settings controls and asynchronous durable writer, without production native engines. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class AppearanceSettingsHostTest {
    private Application application;
    @Before public void setup() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
        application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, "en"));
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> Appearance.defaults()));
    }

    @Test public void actualControlsRememberIndependentModesWhileTheirWindowStaysPinned() throws Exception {
        for (var initialSkin : Appearance.Skin.values()) {
            final var initial = Appearance.defaults().select(initialSkin);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> initial));
            final boolean globalTor = SharedPreferencesUtils.isAppUseTor(application);
            final var owner = Robolectric.buildActivity(SettingsActivity.class).setup();
            try {
                final var settings = owner.get();
                final var pinned = settings.presentation();
                var expected = initial.select(Appearance.Skin.ZORRO);
                choose(settings, R.id.skin_zorro, expected);
                assertEquals(Appearance.Mode.DARK, expected.mode());
                expected = expected.mode(Appearance.Mode.LIGHT);
                choose(settings, R.id.mode_light, expected);
                expected = expected.select(Appearance.Skin.CLEAR);
                choose(settings, R.id.skin_clear, expected);
                assertEquals(Appearance.Mode.SYSTEM, expected.mode());
                expected = expected.mode(Appearance.Mode.DARK);
                choose(settings, R.id.mode_dark, expected);
                expected = expected.select(Appearance.Skin.ZORRO);
                choose(settings, R.id.skin_zorro, expected);
                assertEquals(Appearance.Mode.LIGHT, expected.mode());
                expected = expected.mode(Appearance.Mode.SYSTEM);
                choose(settings, R.id.mode_system, expected);
                expected = expected.select(Appearance.Skin.CLEAR);
                choose(settings, R.id.skin_clear, expected);
                assertEquals(Appearance.Mode.DARK, expected.mode());
                assertSame(settings, owner.get());
                assertEquals(pinned, settings.presentation());
                assertEquals(View.VISIBLE, settings.findViewById(R.id.appearance_pending_notice).getVisibility());
                assertEquals(globalTor, SharedPreferencesUtils.isAppUseTor(application));
                assertNull(Shadows.shadowOf(settings).getNextStartedActivity());
            } finally { owner.pause().stop().destroy(); }
        }
    }

    @Test public void failedActualSelectionRestoresTheAcceptedControlsAndReportsFailure() throws Exception {
        final var pending = new File(application.getFilesDir(), "appearance-v1.pending");
        assertTrue(pending.mkdir());
        final var blocker = new File(pending, "fixture");
        assertTrue(blocker.createNewFile());
        final var owner = Robolectric.buildActivity(SettingsActivity.class).setup();
        try {
            final var settings = owner.get();
            assertTrue(settings.findViewById(R.id.skin_zorro).isEnabled());
            settings.findViewById(R.id.skin_zorro).performClick();
            awaitSettled(settings, Appearance.defaults());
            assertEquals(R.id.skin_clear, ((MaterialButtonToggleGroup) settings.findViewById(R.id.appearance_skin)).getCheckedButtonId());
            assertEquals(R.id.mode_system, ((MaterialButtonToggleGroup) settings.findViewById(R.id.appearance_mode)).getCheckedButtonId());
            assertEquals(settings.getString(R.string.appearance_failed),
                    ((TextView) settings.findViewById(R.id.appearance_status)).getText().toString());
            assertEquals(View.GONE, settings.findViewById(R.id.appearance_pending_notice).getVisibility());
            assertNull(Shadows.shadowOf(settings).getNextStartedActivity());
        } finally {
            owner.pause().stop().destroy();
            assertTrue(blocker.delete()); assertTrue(pending.delete());
        }
    }

    private void choose(SettingsActivity settings, int control, Appearance expected) throws Exception {
        assertTrue(settings.findViewById(control).isEnabled());
        settings.findViewById(control).performClick();
        awaitSettled(settings, expected);
        assertEquals(expected.skin() == Appearance.Skin.CLEAR ? R.id.skin_clear : R.id.skin_zorro,
                ((MaterialButtonToggleGroup) settings.findViewById(R.id.appearance_skin)).getCheckedButtonId());
        assertEquals(switch (expected.mode()) {
            case SYSTEM -> R.id.mode_system; case LIGHT -> R.id.mode_light; case DARK -> R.id.mode_dark;
        }, ((MaterialButtonToggleGroup) settings.findViewById(R.id.appearance_mode)).getCheckedButtonId());
    }
    private void awaitSettled(SettingsActivity settings, Appearance expected) throws Exception {
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if (expected.equals(SharedPreferencesUtils.getAppearance(application))
                    && settings.findViewById(R.id.mode_light).isEnabled()) return;
            Thread.sleep(5);
        }
        fail("Actual Settings save did not settle with " + expected);
    }
}
