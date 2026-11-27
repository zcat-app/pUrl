package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.web.PrivateLibraryActivity;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/**
 * P-054 cycle 5 (Home B-1). Clear's destinations are RadioButtons: a real tap toggles the tapped button BEFORE its click owner starts the other
 * screen, so a tap used to leave the old and the new destination both checked (phone bar) or move the check away from the screen's own destination
 * (rail), and a restored instance state could do the same after recreation. The real Activity owns the selected destination. These tests use real
 * performClick on the shown production items, real pause/resume/stop/start and recreate(), and check EVERY destination copy (shown and hidden):
 * checked, selected, stateDescription, label colour and the baked icon pill. Host evidence only: no device, TalkBack or real task stack.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualNavigationSelectionHostTest {
    private static final int[] DESTINATIONS = {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library};
    private static final int[] ALL = {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings};

    private final List<ActivityController<?>> opened = new ArrayList<>();
    @After public void closeEveryActivity() {
        for (var controller : opened) if (!((android.app.Activity) controller.get()).isDestroyed()) controller.pause().stop().destroy();
        opened.clear();
    }
    private <T extends AppearanceActivity> ActivityController<T> launch(Class<T> type) {
        final var controller = Robolectric.buildActivity(type).setup();
        opened.add(controller);
        return controller;
    }

    /** Same sizes as the Home matrix: 0 phone, 1 320@200%, 2 wide, 3 compact 320x480@200%, 5 411@200%, 7 wide@200%, 8 landscape phone, 9 landscape phone@200%. */
    private static void select(Appearance.Mode mode, String locale, int profile) {
        final boolean wide = profile == 2 || profile == 7 || profile == 8 || profile == 9;
        final int width = profile == 2 || profile == 7 ? 900 : profile == 8 || profile == 9 ? 891 : profile == 1 || profile == 3 ? 320 : 411;
        final int height = profile == 2 || profile == 7 ? 700 : profile == 8 || profile == 9 ? 411 : profile == 3 ? 480 : 891;
        final float font = profile == 1 || profile == 3 || profile == 5 || profile == 7 || profile == 9 ? 2 : 1;
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
        RuntimeEnvironment.setQualifiers(locale + "-w" + width + "dp-h" + height + "dp-" + (wide ? "land" : "port") + "-notnight-xhdpi");
        RuntimeEnvironment.setFontScale(font);
        final var selected = Appearance.defaults().select(Appearance.Skin.CLEAR).mode(mode);
        assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
    }

    @Test public void homeNavigationKeepsCleanEnglish() { homeCases("en", Appearance.Mode.LIGHT, 0, Appearance.Mode.LIGHT, 2); }
    @Test public void homeNavigationKeepsCleanCzech() { homeCases("cs", Appearance.Mode.DARK, 5, Appearance.Mode.DARK, 7); }
    @Test public void homeNavigationKeepsCleanSpanish() { homeCases("es", Appearance.Mode.DARK, 3, Appearance.Mode.LIGHT, 8); }
    @Test public void homeNavigationKeepsCleanRussian() { homeCases("ru", Appearance.Mode.LIGHT, 1, Appearance.Mode.DARK, 9); }

    private void homeCases(String locale, Appearance.Mode barMode, int barProfile, Appearance.Mode railMode, int railProfile) {
        select(barMode, locale, barProfile);
        drive(MainActivity.class, R.id.nav_clean, false, locale + " bar p" + barProfile);
        select(railMode, locale, railProfile);
        drive(MainActivity.class, R.id.nav_clean, true, locale + " rail p" + railProfile);
    }

    /** Clear callers of the same shared binder (Saved, Library, Settings, Clean-with-a-link): each keeps ITS OWN destination checked. */
    @Test public void everyClearCallerOfTheSharedBinderKeepsItsOwnDestination() {
        select(Appearance.Mode.LIGHT, "en", 2);
        drive(AddressBookActivity.class, R.id.nav_saved, true, "Saved rail");
        drive(PrivateLibraryActivity.class, R.id.nav_library, true, "Library rail");
        drive(SettingsActivity.class, R.id.nav_settings, true, "Settings rail");
        select(Appearance.Mode.DARK, "cs", 0);
        drive(AddressBookActivity.class, R.id.nav_saved, false, "Saved bar");
        drive(PrivateLibraryActivity.class, R.id.nav_library, false, "Library bar");
        select(Appearance.Mode.DARK, "ru", 7);
        drive(AddressBookActivity.class, R.id.nav_saved, true, "Saved rail ru 200%");
    }

    /** A Clear screen whose layout has NO selected destination keeps that state: nothing is forced to Clean (or anything else). */
    @Test public void aScreenWithNoSelectedDestinationStaysWithoutOne() {
        select(Appearance.Mode.LIGHT, "en", 2);
        final var controller = launch(MainActivity.class);
        final MainActivity activity = controller.get();
        final var cleanCopies = copies(activity, R.id.nav_clean);
        assertFalse(cleanCopies.isEmpty());
        // The shared binder initializes both the visible rail and the hidden bar.
        for (View clean : cleanCopies) {
            clean.setSelected(false);
            if (clean.getParent() instanceof RadioGroup group) group.clearCheck();
            else ((CompoundButton) clean).setChecked(false);
        }
        for (int id : new int[]{R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings}) {
            final View item = shown(activity, id);
            while (shadowOf(activity).getNextStartedActivity() != null) { }
            item.performClick();
            assertNotNull(shadowOf(activity).getNextStartedActivity());
            for (int other : ALL) for (View copy : copies(activity, other))
                assertFalse(name(activity, other) + " must not be checked after tapping " + name(activity, id), ((CompoundButton) copy).isChecked());
            assertEquals(-1, ((RadioGroup) item.getParent()).getCheckedRadioButtonId());
        }
        controller.pause().resume();
        for (int id : ALL) for (View copy : copies(activity, id)) assertFalse(name(activity, id), ((CompoundButton) copy).isChecked());
    }

    private void drive(Class<? extends AppearanceActivity> type, int own, boolean rail, String label) {
        @SuppressWarnings("unchecked") final var controller = (ActivityController<AppearanceActivity>) launch(type);
        final var icons = new java.util.HashMap<Integer, List<Object>>();
        Snapshot snapshot = snapshot(controller.get(), own, rail, label + " launch", icons);
        // every destination in turn through a real tap, then the owner's own tap (a no-op)
        final int[] taps = rail ? ALL : DESTINATIONS;
        for (int id : taps) {
            final AppearanceActivity activity = controller.get();
            while (shadowOf(activity).getNextStartedActivity() != null) { } // the started-activity queue is shared by every Activity of the test
            shown(activity, id).performClick();
            final Intent started = shadowOf(activity).getNextStartedActivity();
            final boolean isOwn = id == own;
            if (isOwn && id != R.id.nav_settings) assertNull(label + ": the current screen never re-launches itself", started);
            else {
                assertNotNull(label + ": " + name(activity, id) + " reaches its owner", started);
                assertEquals(label + ": " + name(activity, id), id == R.id.nav_clean ? PurlActivity.class.getName()
                        : id == R.id.nav_saved ? AddressBookActivity.class.getName() : id == R.id.nav_browse ? VisitActivity.class.getName()
                        : id == R.id.nav_library ? PrivateLibraryActivity.class.getName() : SettingsActivity.class.getName(), started.getComponent().getClassName());
                assertEquals(label + ": original flags", id == R.id.nav_settings ? 0 : Intent.FLAG_ACTIVITY_REORDER_TO_FRONT, started.getFlags());
            }
            snapshot(activity, own, rail, label + " after tap " + name(activity, id), icons);
        }
        controller.pause().resume();
        snapshot(controller.get(), own, rail, label + " pause/resume", icons);
        controller.pause().stop().start().resume();
        snapshot(controller.get(), own, rail, label + " stop/start", icons);
        // recreation right after a tap on another destination, then again after every tap
        shown(controller.get(), taps[1]).performClick();
        controller.recreate();
        final var fresh = new java.util.HashMap<Integer, List<Object>>();
        snapshot(controller.get(), own, rail, label + " recreate after one tap", fresh);
        for (int id : taps) shown(controller.get(), id).performClick();
        controller.recreate();
        snapshot(controller.get(), own, rail, label + " recreate after every tap", new java.util.HashMap<>());
        controller.pause().resume();
        snapshot(controller.get(), own, rail, label + " resume after recreate", new java.util.HashMap<>());
    }

    private record Snapshot(int checkedCount) { }

    /** Asserts the whole navigation for ONE canonical destination: all copies (shown and hidden) and the group's own record. */
    private Snapshot snapshot(AppearanceActivity activity, int own, boolean rail, String where, java.util.Map<Integer, List<Object>> icons) {
        int checked = 0;
        for (int id : ALL) {
            final boolean want = id == own;
            for (View copy : copies(activity, id)) {
                final String who = where + ": " + name(activity, id) + (copy.isShown() ? " (shown)" : " (hidden copy)");
                final CompoundButton radio = (CompoundButton) copy;
                assertEquals(who + " checked", want, radio.isChecked());
                assertEquals(who + " selected", want, radio.isSelected());
                if (id != R.id.nav_settings)
                    assertEquals(who + " stateDescription", activity.getString(want ? R.string.appearance_selected : R.string.appearance_destination), String.valueOf(radio.getStateDescription()));
                assertEquals(who + " label colour", activity.getColor(want ? R.color.b_primary : R.color.b_on_surface_variant), ((TextView) copy).getCurrentTextColor());
                if (copy.isShown() && want) checked++;
                // the icon instance never changes with a tap; the pill is baked into the screen's own destination drawable, so it stays with the owner only while checked stays with it
                final Object icon = ((TextView) copy).getCompoundDrawables()[1];
                final var seen = icons.computeIfAbsent(id * 2 + (copy.isShown() ? 1 : 0), key -> new ArrayList<>());
                if (seen.isEmpty()) seen.add(icon); else assertSame(who + " icon instance", seen.get(0), icon);
            }
            if (rail) for (View copy : copies(activity, id)) if (copy.isShown() && copy.getParent() instanceof RadioGroup group)
                assertEquals(where + ": the rail's group records " + name(activity, own), own, group.getCheckedRadioButtonId());
        }
        assertEquals(where + ": exactly one shown destination checked", 1, checked);
        return new Snapshot(checked);
    }

    private static List<View> copies(AppearanceActivity activity, int id) {
        final var found = new ArrayList<View>();
        collect(activity.findViewById(android.R.id.content), id, found);
        return found;
    }
    private static void collect(View node, int id, List<View> found) {
        if (node.getId() == id) found.add(node);
        if (node instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), id, found);
    }
    private static View shown(AppearanceActivity activity, int id) {
        for (View copy : copies(activity, id)) if (copy.isShown()) return copy;
        fail("no shown " + name(activity, id));
        return null;
    }
    private static String name(AppearanceActivity activity, int id) { return activity.getResources().getResourceEntryName(id); }
}
