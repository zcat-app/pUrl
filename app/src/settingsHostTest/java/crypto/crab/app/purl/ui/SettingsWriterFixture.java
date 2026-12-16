package crypto.crab.app.purl.ui;

import static org.junit.Assert.*;

import android.os.Looper;
import android.widget.RadioButton;

import org.robolectric.Robolectric;
import org.robolectric.Shadows;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** One barrier behind the actual Settings writer, followed by its posted UI completion. */
public final class SettingsWriterFixture {
    private static java.lang.reflect.Field field(Class<?> owner, String name) throws Exception {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    static ExecutorService writer() throws Exception {
        return (ExecutorService) field(SettingsActivity.class, "writer").get(null);
    }

    static void settle() throws Exception {
        writer().submit(() -> {}).get(5, TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(((java.util.Set<?>) field(SettingsActivity.class, "pending").get(null)).isEmpty());
    }

    static void reset() throws Exception {
        settle();
        field(SharedPreferencesUtils.class, "browsing").set(null, null);
        for (String name : new String[]{"browsingFailed", "languageFailed"})
            field(SettingsActivity.class, name).setBoolean(null, false);
    }

    public static final class Counted extends SettingsActivity {
        static int creates, refreshes;
        @Override public void onCreate(android.os.Bundle state) { creates++; super.onCreate(state); }
        @Override public void recreate() { refreshes++; super.recreate(); }
    }

    static void chooseLanguage(int id, String code) throws Exception {
        org.robolectric.RuntimeEnvironment.setQualifiers("+w411dp-h540dp-port-xhdpi");
        Counted.creates = Counted.refreshes = 0;
        var controller = Robolectric.buildActivity(Counted.class).setup();
        try {
            var original = controller.get();
            boolean changed = !code.equals(SharedPreferencesUtils.getAppLanguage(original));
            var before = SettingsSectionsHostTest.settings(original);
            layoutPage(before);
            var scroll = before.screens.get(before.page);
            scroll.scrollTo(0, 40);
            int position = scroll.getScrollY();
            assertTrue("Exercise a scrolled Settings page", position > 0);
            before.language();
            RadioButton row = before.languages.findViewById(id);
            assertTrue(row.isShown() && row.isClickable());
            assertTrue(row.performClick());
            settle();
            var current = controller.get();
            var after = SettingsSectionsHostTest.settings(current);
            layoutPage(after);
            assertEquals(changed ? 1 : 0, Counted.refreshes);
            assertEquals(changed ? 2 : 1, Counted.creates);
            assertEquals(changed, original != current);
            assertFalse(current.isFinishing());
            assertNull(Shadows.shadowOf(original).getNextStartedActivity());
            assertNull(Shadows.shadowOf(current).getNextStartedActivity());
            assertEquals(code, SharedPreferencesUtils.getAppLanguage(current));
            assertEquals(code, current.getResources().getConfiguration().getLocales().get(0).getLanguage());
            assertEquals(before.page, after.page);
            assertEquals(position, after.screens.get(after.page).getScrollY());
            assertNull(after.ui.dialog);
            after.language();
            SettingsSectionsHostTest.dialogLayout(after.ui.dialog);
            assertTrue(after.languages.findViewById(id).createAccessibilityNodeInfo().isChecked());
            assertEquals(id, after.languages.getCheckedRadioButtonId());
            after.ui.dismiss();
        } finally { controller.pause().stop().destroy(); }
    }

    private static void layoutPage(SettingsPresentation page) {
        android.view.View root = page.root;
        final int exact = android.view.View.MeasureSpec.EXACTLY;
        root.measure(android.view.View.MeasureSpec.makeMeasureSpec(822, exact),
                android.view.View.MeasureSpec.makeMeasureSpec(1080, exact));
        root.layout(0, 0, 822, 1080);
    }

    private SettingsWriterFixture() { }
}
