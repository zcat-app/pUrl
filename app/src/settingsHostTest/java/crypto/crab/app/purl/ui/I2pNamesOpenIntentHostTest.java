package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

/** Verifies that all I2P addresses entry points request same-task editor reuse. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
public final class I2pNamesOpenIntentHostTest {
    @Test public void openIntentReordersExistingSameTaskEditorToFront() {
        final Application app = ApplicationProvider.getApplicationContext();
        final Intent intent = I2pNamesActivity.openIntent(app);
        assertNotNull(intent.getComponent());
        assertEquals(I2pNamesActivity.class.getName(), intent.getComponent().getClassName());
        assertTrue("Requests same-task reuse without clearing intervening screens",
                (intent.getFlags() & Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0);
        assertEquals(0, intent.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TOP);
        assertEquals(0, intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Test public void settingsRowLaunchesAddressesWithReorderToFront() {
        final Application app = ApplicationProvider.getApplicationContext();
        assertTrue(crypto.crab.app.purl.utils.SharedPreferencesUtils.setAppLanguage(app, "en"));
        final var controller = Robolectric.buildActivity(SettingsActivity.class, new Intent(app, SettingsActivity.class))
                .create().start().resume().visible();
        try {
            final SettingsActivity activity = controller.get();
            assertTrue(activity.findViewById(R.id.i2p_names_open).performClick());
            final Intent started = Shadows.shadowOf(activity).getNextStartedActivity();
            assertNotNull("Settings row starts I2pNamesActivity", started);
            assertEquals(I2pNamesActivity.class.getName(), started.getComponent().getClassName());
            assertTrue((started.getFlags() & Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0);
        } finally {
            controller.pause().stop().destroy();
        }
    }
}
