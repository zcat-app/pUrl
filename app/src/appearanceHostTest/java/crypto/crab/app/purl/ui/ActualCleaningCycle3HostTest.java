package crypto.crab.app.purl.ui;

import android.app.Application;
import android.content.Intent;
import android.graphics.Rect;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Checkable;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.enums.FastCleanEnum;
import crypto.crab.app.purl.ui.cleaning.CleaningRuleNames;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ViewUtils;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/** Cycle-3 regressions for the URL-cleaning editor (PurlActivity): shared navigation, rule names, already-clean Original, accessibility, layout and sheets. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class ActualCleaningCycle3HostTest {
    private static final String CLEAN = ActualCleaningHostTest.CLEAN;
    private static final String[] LOCALES = {"en", "cs", "es", "ru"};
    private static final int[] DESTINATIONS = {R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings};
    private static final String[] NAMES = {"Clean", "Saved", "Visit", "Library", "Settings"};

    private static ActivityController<PurlActivity> launch(Application application, String extra, String value) {
        final var intent = new Intent(application, PurlActivity.class);
        if (extra != null) intent.putExtra(extra, value);
        return Robolectric.buildActivity(PurlActivity.class, intent).setup();
    }

    private static void collect(View view, int id, List<View> out) {
        if (view.getId() == id) out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) collect(group.getChildAt(i), id, out);
    }

    private static List<View> all(PurlActivity activity, int id) {
        final var out = new ArrayList<View>();
        collect(activity.getWindow().getDecorView(), id, out);
        return out;
    }

    // ------------------------------------------------------------------------------------------------ N-1 shared navigation
    /** Purl owns exactly one selection, Clean, in every copy of the bar and the rail: views, RadioGroup record, state description and accessibility node. */
    private static void assertCleanOwnsTheSelection(String where, PurlActivity activity) {
        for (int i = 0; i < DESTINATIONS.length; i++) {
            final boolean owned = DESTINATIONS[i] == R.id.nav_clean;
            for (View view : all(activity, DESTINATIONS[i])) {
                assertEquals(where + ": " + NAMES[i] + " checked", owned, ((Checkable) view).isChecked());
                assertEquals(where + ": " + NAMES[i] + " selected", owned, view.isSelected());
                if (DESTINATIONS[i] != R.id.nav_settings) // the shared helper names Settings only by its checked state
                    assertEquals(where + ": " + NAMES[i] + " state description", activity.getString(owned ? R.string.appearance_selected : R.string.appearance_destination),
                            String.valueOf(view.getStateDescription()));
                final AccessibilityNodeInfo info = view.createAccessibilityNodeInfo();
                assertEquals(where + ": " + NAMES[i] + " node checked", owned, info.isChecked());
                assertEquals(where + ": " + NAMES[i] + " node selected", owned, info.isSelected());
                if (view.getParent() instanceof RadioGroup group)
                    assertEquals(where + ": the rail group records Clean", R.id.nav_clean, group.getCheckedRadioButtonId());
            }
        }
    }

    @Test public void barAndRailTapsLeaveCleanTheOnlySelectionAfterReturnAndRecreation() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final Class<?>[] owners = {PurlActivity.class, crypto.crab.app.purl.ui.addressbook.AddressBookActivity.class, VisitActivity.class,
                crypto.crab.app.purl.ui.web.PrivateLibraryActivity.class, SettingsActivity.class};
        for (String locale : new String[]{"en", "ru"}) for (int profile : new int[]{0, 1, 2, 3, 4}) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final String cell = locale + "-p" + profile;
                final boolean rail = profile >= 3;
                assertEquals(cell + ": the rail is shown only on wide windows", rail, controller.get().findViewById(R.id.nav_settings).isShown());
                assertCleanOwnsTheSelection(cell + " initially", controller.get());
                assertNull(cell + ": opening starts nothing", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                for (int i = 0; i < DESTINATIONS.length; i++) {
                    if (DESTINATIONS[i] == R.id.nav_settings && !rail) continue;
                    View tapped = null;
                    for (View v : all(controller.get(), DESTINATIONS[i])) if (v.isShown()) tapped = v;
                    assertNotNull(cell + ": " + NAMES[i] + " is shown", tapped);
                    final String where = cell + " tapping " + NAMES[i];
                    final var shadow = Shadows.shadowOf(controller.get());
                    assertTrue(where + ": the real tap reaches the item", tapped.performClick());
                    final Intent started = shadow.getNextStartedActivity();
                    if (DESTINATIONS[i] == R.id.nav_clean) assertNull(where + ": Clean is already here", started);
                    else {
                        assertNotNull(where, started);
                        assertEquals(where, owners[i].getName(), started.getComponent().getClassName());
                        if (DESTINATIONS[i] != R.id.nav_settings) assertTrue(where + ": REORDER_TO_FRONT", (started.getFlags() & Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0);
                        assertNull(where + ": exactly one Activity", shadow.getNextStartedActivity());
                    }
                    assertCleanOwnsTheSelection(where, controller.get());
                    controller.pause().resume();
                    assertCleanOwnsTheSelection(where + ", resumed", controller.get());
                    controller.pause().stop().restart().start().resume();
                    assertCleanOwnsTheSelection(where + ", stopped and returned", controller.get());
                    if (i == 1 || DESTINATIONS[i] == R.id.nav_settings) {
                        View again = null;
                        for (View v : all(controller.get(), DESTINATIONS[i])) if (v.isShown()) again = v;
                        again.performClick();
                        Shadows.shadowOf(controller.get()).getNextStartedActivity();
                        controller.recreate();
                        assertCleanOwnsTheSelection(where + ", recreated", controller.get());
                        assertNull(where + ": recreation replays nothing", Shadows.shadowOf(controller.get()).getNextStartedActivity());
                    }
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static void layOut(View content, int widthDp, int heightDp) {
        final int w = widthDp * 2, h = heightDp * 2;
        content.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        content.layout(0, 0, w, h);
        ActualCleaningHostTest.settle(content);
    }

    private static TextView shownItem(PurlActivity activity, int id) {
        for (View v : all(activity, id)) if (v.isShown()) return (TextView) v;
        fail("not shown: " + activity.getResources().getResourceEntryName(id));
        return null;
    }

    private static Rect inWindow(View view) {
        final var r = new Rect(0, 0, view.getWidth(), view.getHeight());
        final var offset = new int[2];
        view.getLocationInWindow(offset);
        r.offset(offset[0], offset[1]);
        return r;
    }

    @Test public void navigationLabelsAreWholeSelectedAndCentredAtEveryWidthAndTextSize() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2, 3, 4}) {
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final View content = activity.findViewById(android.R.id.content);
                ActualCleaningHostTest.layoutContent(content, profile);
                final String cell = locale + "-p" + profile;
                final boolean rail = profile >= 3;
                final int count = rail ? 5 : 4;
                int labelled = 0;
                for (int i = 0; i < count; i++) {
                    final TextView item = shownItem(activity, DESTINATIONS[i]);
                    final String name = cell + " " + NAMES[i];
                    final boolean drawn = item.getText().length() > 0;
                    if (drawn) labelled++;
                    assertTrue(name + " keeps an accessible name", drawn || (item.getContentDescription() != null && item.getContentDescription().length() > 0));
                    if (!drawn) { assertNotNull(name + " icon-only keeps a tooltip", item.getTooltipText()); continue; }
                    final Layout layout = item.getLayout();
                    assertNotNull(name, layout);
                    final int available = item.getWidth() - item.getCompoundPaddingLeft() - item.getCompoundPaddingRight();
                    final Rect box = inWindow(item);
                    for (int line = 0; line < layout.getLineCount(); line++) {
                        assertEquals(name + " line " + line + " is not ellipsized", 0, layout.getEllipsisCount(line));
                        assertTrue(name + " line " + line + " is whole (" + layout.getLineMax(line) + " <= " + available + ")", layout.getLineMax(line) <= available + 1);
                        assertEquals(name + " line " + line + " is centred", box.centerX(),
                                box.left + item.getCompoundPaddingLeft() + layout.getLineLeft(line) + layout.getLineMax(line) / 2f, 3f);
                    }
                    ActualCleaningHostTest.assertNoMidWordBreak(name, "nav", item);
                }
                final TextView clean = shownItem(activity, R.id.nav_clean);
                assertTrue(cell + ": the selected destination's label is never dropped", clean.getText().length() > 0);
                if (rail || profile == 0) assertEquals(cell + ": every label stays at ordinary text and on the rail", count, labelled);
                if (profile == 1 && locale.equals("en")) assertEquals(cell + ": English 411dp at 200% keeps all four labels", 4, labelled);
                if (profile == 2) assertTrue(cell + ": the compact 320x480 bar at 200% keeps at least the selected label", labelled >= 1);
                if (rail) {
                    final View rule = (View) shownItem(activity, R.id.nav_clean).getParent();
                    final View column = rule.getParent() instanceof ScrollView ? (View) rule.getParent().getParent() : (View) rule.getParent();
                    assertTrue(cell + ": the rail stays within 30% of the window (" + column.getWidth() + ")", column.getWidth() <= PROFILES_W(profile) * 2 * 0.3f + 1);
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static int PROFILES_W(int profile) { return ActualCleaningHostTest.PROFILES[profile][0]; }

    @Test public void settingsStaysReachableOnAShortLandscapeRail() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : new String[]{"en", "ru"}) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w800dp-h360dp-land-notnight-xhdpi");
            RuntimeEnvironment.setFontScale(1f);
            final var selected = Appearance.defaults().select(Appearance.Skin.CLEAR).mode(Appearance.Mode.LIGHT);
            assertTrue(SharedPreferencesUtils.updateAppearance(application, old -> selected));
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                layOut(activity.findViewById(android.R.id.content), 800, 360);
                final View settings = shownItem(activity, R.id.nav_settings);
                ScrollView scroll = null;
                for (View p = settings; p.getParent() instanceof View parent; p = parent) if (parent instanceof ScrollView s && s.getChildAt(0).getHeight() > 0) { scroll = s; break; }
                assertNotNull(locale + ": the rail's items sit in a scroller on a short window", scroll);
                scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                final var rect = new Rect();
                settings.getDrawingRect(rect);
                scroll.offsetDescendantRectToMyCoords(settings, rect);
                assertTrue(locale + ": Settings is inside the viewport once scrolled (" + rect + " in " + scroll.getHeight() + ", scrollY " + scroll.getScrollY() + ")",
                        rect.top - scroll.getScrollY() >= 0 && rect.bottom - scroll.getScrollY() <= scroll.getHeight() + 1);
                assertTrue(locale + ": Settings is a 48dp target", settings.getHeight() >= 95 && settings.getWidth() >= 95);
                assertTrue(locale + ": Settings still starts SettingsActivity", settings.performClick());
                assertEquals(SettingsActivity.class.getName(), Shadows.shadowOf(activity).getNextStartedActivity().getComponent().getClassName());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ N-2 friendly rule names
    private static String[] domainsOf(FastCleanEnum rule) throws Exception {
        final var field = FastCleanEnum.class.getDeclaredField("domains");
        field.setAccessible(true);
        return (String[]) field.get(rule);
    }

    private static final java.util.Set<String> BRAND_ACRONYMS = java.util.Set.of("AOL", "BASE");

    /** No internal constant name appears as a word in shown text; a brand acronym that equals a constant is allowed only inside its own display name. */
    private static void assertNoInternalName(String where, String text, String displayName) {
        String rest = text.replace(displayName, "");
        for (FastCleanEnum rule : FastCleanEnum.values())
            assertFalse(where + ": shows the internal identity " + rule.name() + " in: " + text,
                    java.util.regex.Pattern.compile("(?<![\\p{L}\\p{N}_])" + rule.name() + "(?![\\p{L}\\p{N}_])").matcher(rest).find());
    }

    @Test public void everyBuiltInRuleHasAFriendlyNameInEveryLocaleAndNeverShowsItsConstant() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final var seen = new java.util.HashSet<String>();
        for (FastCleanEnum rule : FastCleanEnum.values()) {
            final int id = CleaningRuleNames.of(rule);
            assertNotEquals(rule.name(), 0, id);
            assertEquals(rule.name(), id, CleaningRuleNames.of(rule.name()));
            final String name = application.getString(id);
            assertFalse(rule.name(), name.isBlank());
            assertTrue(rule.name() + " has a distinct name", seen.add(name));
            assertTrue(rule.name() + " is not shown as its constant unless it is a brand acronym", !name.equals(rule.name()) || BRAND_ACRONYMS.contains(name));
        }
        assertEquals("unknown identity has no display name", 0, CleaningRuleNames.of("NOT_A_RULE"));
        assertEquals("a missing identity has no display name", 0, CleaningRuleNames.of((String) null));
        // The general wording is localized and never mentions an identity.
        for (String locale : LOCALES) {
            assertTrue(SharedPreferencesUtils.setAppLanguage(application, locale));
            RuntimeEnvironment.setQualifiers(locale + "-w411dp-h891dp-port-notnight-xhdpi");
            for (int id : new int[]{R.string.cleaning_reason_rule_keep_general, R.string.cleaning_reason_rule_later_general})
                assertTrue(locale, application.getString(id).length() > 20 && !application.getString(id).contains("%"));
        }
    }

    @Test public void rowReasonsSheetsAndKeptSectionNameTheSiteForEveryRuleInBothSkins() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (var skin : Appearance.Skin.values()) for (String locale : new String[]{"en", "ru"}) {
            ActualCleaningHostTest.select(application, locale, 0, skin, Appearance.Mode.LIGHT);
            for (FastCleanEnum rule : FastCleanEnum.values()) {
                final String host = domainsOf(rule)[0];
                final String url = "https://" + host + "/s?" + rule.keptParameter + "=a&" + rule.keptParameter + "=b&utm_source=z";
                final var controller = launch(application, ViewUtils.URL_TO_PROCESS, url);
                try {
                    final PurlActivity activity = controller.get();
                    final String display = activity.getString(CleaningRuleNames.of(rule));
                    final String where = skin + " " + locale + " " + rule.name();
                    assertEquals(where, 3, CleaningTestRows.childCountAfterTraversal(activity));
                    final View keptAction = CleaningTestRows.existing(activity, 0).findViewById(R.id.cleaning_parameter_explanation);
                    final View laterAction = CleaningTestRows.existing(activity, 1).findViewById(R.id.cleaning_parameter_explanation);
                    final String kept = keptAction.getContentDescription().toString();
                    final String later = laterAction.getContentDescription().toString();
                    assertTrue(where + " kept row names the site: " + kept, kept.contains(display));
                    assertTrue(where + " later row names the site: " + later, later.contains(display));
                    assertNoInternalName(where + " kept row", kept, display);
                    assertNoInternalName(where + " later row", later, display);
                    final String plain = CleaningTestRows.existing(activity, 2)
                            .findViewById(R.id.cleaning_parameter_explanation).getContentDescription().toString();
                    assertFalse(where + ": an unrelated parameter is not credited to the rule", plain.contains(display));
                    assertTrue(where, CleaningTestRows.reveal(activity, 0).findViewById(R.id.cleaning_parameter_explanation).performClick());
                    final var dialog = ShadowDialog.getLatestDialog();
                    assertNotNull(where, dialog);
                    assertTrue(where, dialog.isShowing());
                    final String why = String.valueOf(((TextView) dialog.findViewById(R.id.explain_why)).getText());
                    final String keeps = String.valueOf(((TextView) dialog.findViewById(R.id.explain_keeps)).getText());
                    assertTrue(where + " sheet reason names the site: " + why, why.contains(display));
                    assertTrue(where + " kept section names the actual host, site and parameter: " + keeps,
                            keeps.contains(host) && keeps.contains(display) && keeps.contains(rule.keptParameter));
                    assertNoInternalName(where + " sheet reason", why, display);
                    assertNoInternalName(where + " kept section", keeps, display);
                    assertEquals(where + ": internal identity unchanged", rule.name(), ruleIdentityOf(activity, 0));
                    dialog.dismiss();
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }

    private static String ruleIdentityOf(PurlActivity activity, int index) throws Exception {
        final var field = PurlActivity.class.getDeclaredField("session");
        field.setAccessible(true);
        return ((crypto.crab.app.purl.ui.cleaning.CleaningSession) field.get(activity)).state().occurrences.get(index).rule;
    }

    @Test public void anUnknownRuleIdentityGetsTheGeneralWordingNotTheIdentity() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : LOCALES) {
            ActualCleaningHostTest.select(application, locale, 0, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, ActualCleaningHostTest.RULE);
            try {
                final PurlActivity activity = controller.get();
                final var constructor = crypto.crab.app.purl.ui.cleaning.CleaningSession.Occurrence.class.getDeclaredConstructor(
                        String.class, String.class, boolean.class, boolean.class, crypto.crab.app.purl.ui.cleaning.CleaningSession.Reason.class, String.class);
                constructor.setAccessible(true);
                final var method = PurlActivity.class.getDeclaredMethod("reasonText", crypto.crab.app.purl.ui.cleaning.CleaningSession.Occurrence.class);
                method.setAccessible(true);
                for (var reason : new crypto.crab.app.purl.ui.cleaning.CleaningSession.Reason[]{crypto.crab.app.purl.ui.cleaning.CleaningSession.Reason.RULE_KEEP,
                        crypto.crab.app.purl.ui.cleaning.CleaningSession.Reason.RULE_LATER}) {
                    final var occurrence = constructor.newInstance("v", "1", false, true, reason, "FUTURE_RULE");
                    final String text = (String) method.invoke(activity, occurrence);
                    assertFalse(locale + ": " + text, text.contains("FUTURE_RULE"));
                    assertEquals(locale, activity.getString(reason == crypto.crab.app.purl.ui.cleaning.CleaningSession.Reason.RULE_KEEP
                            ? R.string.cleaning_reason_rule_keep_general : R.string.cleaning_reason_rule_later_general), text);
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ N-3 already clean keeps the Original
    @Test public void alreadyCleanKeepsOriginalAndEditOriginalReachableInBothSkins() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        final String source = ActualCleaningHostTest.NO_PARAMS;
        for (var skin : Appearance.Skin.values()) for (int profile : new int[]{0, 3}) {
            ActualCleaningHostTest.select(application, "en", profile, skin, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, source);
            try {
                final String cell = skin + " p" + profile;
                PurlActivity activity = controller.get();
                assertTrue(cell + ": the already-clean message is shown", activity.findViewById(R.id.cleaning_clean_note).isShown());
                assertFalse(cell + ": Undo is not offered with nothing to undo", activity.findViewById(R.id.action_undo).isShown());
                final View toggle = activity.findViewById(R.id.original_toggle);
                if (profile == 0) {
                    assertTrue(cell + ": the Original toggle stays", toggle.isShown());
                    assertFalse(cell + ": the source starts collapsed", activity.findViewById(R.id.original_source).isShown());
                    assertTrue(toggle.performClick());
                } else assertFalse(cell + ": a wide pane shows the source open with no toggle", toggle != null && toggle.isShown());
                assertTrue(cell + ": the Original opens", activity.findViewById(R.id.original_source).isShown());
                assertEquals(cell + ": the exact source", source, ((TextView) activity.findViewById(R.id.original_view)).getText().toString());
                final View edit = activity.findViewById(R.id.original_edit);
                assertTrue(cell + ": Edit original is reachable", edit.isShown());
                assertTrue(edit.performClick());
                final EditText field = activity.findViewById(R.id.original_url);
                assertTrue(cell, field.isShown());
                assertEquals(cell, source, field.getText().toString());
                field.setText(source + "?utm_source=x&id=7");
                final var rows = (ViewGroup) activity.findViewById(R.id.dynamicLayout);
                assertEquals(cell + ": the commit rebuilds the rows in order", 2, CleaningTestRows.childCountAfterTraversal(activity));
                assertEquals(cell + ": the rebuilt output drops by default", source, ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
                assertTrue(cell + ": the head with Undo now shows because it can act", activity.findViewById(R.id.action_undo).isShown() || activity.findViewById(R.id.cleaning_head).isShown());
                field.setSelection(5, 9);
                controller.recreate();
                activity = controller.get();
                final EditText again = activity.findViewById(R.id.original_url);
                assertTrue(cell + ": editing survives recreation", again.isShown() && activity.findViewById(R.id.original_source).isShown());
                assertEquals(cell, source + "?utm_source=x&id=7", again.getText().toString());
                assertEquals(cell + ": the caret survives", 5, again.getSelectionStart());
                assertEquals(cell, 9, again.getSelectionEnd());
                assertEquals(cell + ": two rows, no replay", 2, CleaningTestRows.childCountAfterTraversal(activity));
                assertTrue(cell + ": Undo history is retained", activity.findViewById(R.id.action_undo).isEnabled());
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ R-1 accessibility of the Zorro row
    @Test public void zorroRowKeepsItsFullContentForAccessibilityAndExplainsThroughANamedAction() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : LOCALES) {
            ActualCleaningHostTest.select(application, locale, 0, Appearance.Skin.ZORRO, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                final String[] keys = {"utm_source", "page", "utm_source", "dop_ab_variant", "source"};
                for (int i = 0; i < keys.length; i++) {
                    CleaningTestRows.prepare(activity, i); // explicit setup before passive node observations
                    final View item = CleaningTestRows.existing(activity, i);
                    final View row = item.findViewById(R.id.cleaning_parameter_row);
                    assertNull(locale + " row " + i + ": no description replaces the row's contents", row.getContentDescription());
                    final View reason = item.findViewById(R.id.cleaning_parameter_explanation);
                    final String location = activity.getString(i < 3 ? R.string.cleaning_query : R.string.cleaning_fragment);
                    final String why = activity.getString(R.string.cleaning_explain_parameter, i + 1, keys.length, location, keys[i]);
                    final AccessibilityNodeInfo node = reason.createAccessibilityNodeInfo();
                    try {
                        assertTrue(node.isClickable() && node.isFocusable());
                        final var clicks = node.getActionList().stream()
                                .filter(action -> action.getId() == AccessibilityNodeInfo.ACTION_CLICK).toList();
                        assertEquals(1, clicks.size());
                        assertEquals(locale + " row " + i + ": named explanation action", why, clicks.get(0).getLabel());
                    } finally {
                        node.recycle();
                    }
                    // value, state, reason/occurrence and the independent Keep/Drop action all stay readable nodes
                    for (int id : new int[]{R.id.parameter_name, R.id.cleaning_parameter_state, R.id.cleaning_parameter_label, R.id.cleaning_parameter_explanation}) {
                        final TextView text = item.findViewById(id);
                        assertTrue(locale + " " + i + " " + id, text.getVisibility() == View.VISIBLE && text.getImportantForAccessibility() != View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        final var info = text.createAccessibilityNodeInfo();
                        assertTrue(locale + " " + i + " " + id + " speaks content", (info.getContentDescription() != null && info.getContentDescription().length() > 0)
                                || (info.getText() != null && info.getText().length() > 0));
                    }
                    final View action = item.findViewById(R.id.parameter_name_add);
                    final AccessibilityNodeInfo actionNode = action.createAccessibilityNodeInfo();
                    assertTrue(actionNode.isClickable());
                    assertEquals(locale + " " + i + ": Keep/Drop speaks the row's state", String.valueOf(((TextView) item.findViewById(R.id.cleaning_parameter_state)).getText()),
                            String.valueOf(actionNode.getStateDescription()));
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    // ------------------------------------------------------------------------------------------------ polish: counts, notice colour, B legend
    @Test public void zorroCountsKeepEachNumberWithItsLabelAndTheDirectNoticeUsesTheLimitColour() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : LOCALES) for (int profile : new int[]{0, 2, 3, 4}) for (var mode : Appearance.Mode.values()) {
            if (mode == Appearance.Mode.SYSTEM) continue;
            ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.ZORRO, mode);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                final PurlActivity activity = controller.get();
                ((EditText) activity.findViewById(R.id.base_url)).setText(((EditText) activity.findViewById(R.id.base_url)).getText() + "&m=1");
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                final String cell = locale + " p" + profile + " " + mode;
                final String direct = activity.getString(R.string.design_notice_direct_title);
                TextView title = null;
                for (View v : all(activity, R.id.cleaning_output_notice)) if (title == null) title = findText(v, direct);
                assertNotNull(cell + ": the Changed directly title", title);
                assertEquals(cell + ": the Limit label colour", activity.getColor(R.color.e_label_limit), title.getCurrentTextColor());
                // un-edit: Reset gives counts again
                activity.findViewById(R.id.action_refresh).performClick();
                ActualCleaningHostTest.layoutContent(activity.findViewById(android.R.id.content), profile);
                final TextView counts = activity.findViewById(R.id.cleaning_counts);
                final String text = counts.getText().toString();
                assertTrue(cell + ": counts " + text, text.matches("(?s).*\\d.*"));
                assertFalse(cell + ": a number is never separated from its label by a breaking space: " + text, text.matches("(?s).*[^\\d\\s\\u00A0·,][ \\t]\\d+.*"));
                final Layout layout = counts.getLayout();
                for (int line = 0; line < layout.getLineCount(); line++) {
                    final String piece = text.substring(layout.getLineStart(line), layout.getLineEnd(line)).replace("·", "").replace(",", "").trim();
                    assertFalse(cell + ": line " + line + " orphans a bare number: '" + piece + "'", piece.matches("\\d+"));
                }
            } finally { controller.pause().stop().destroy(); }
        }
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView t && text.contentEquals(t.getText())) return t;
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) { final var found = findText(group.getChildAt(i), text); if (found != null) return found; }
        return null;
    }

    @Test public void clearEntryLegendAndResultLabelKeepTheFieldReadable() {
        final Application application = ApplicationProvider.getApplicationContext();
        for (String locale : LOCALES) for (int profile : new int[]{0, 1, 2}) {
            for (boolean entry : new boolean[]{true, false}) {
                ActualCleaningHostTest.select(application, locale, profile, Appearance.Skin.CLEAR, Appearance.Mode.LIGHT);
                final var controller = launch(application, entry ? null : ViewUtils.URL_TO_PROCESS, entry ? null : CLEAN);
                try {
                    final PurlActivity activity = controller.get();
                    if (!entry) { ((EditText) activity.findViewById(R.id.base_url)).setText(""); activity.findViewById(R.id.action_copy).performClick(); }
                    else activity.findViewById(R.id.entry_paste).performClick();
                    final View content = activity.findViewById(android.R.id.content);
                    ActualCleaningHostTest.layoutContent(content, profile);
                    ActualCleaningHostTest.layoutContent(content, profile);
                    final String cell = locale + " p" + profile + (entry ? " entry" : " result");
                    if (!entry) {
                        final TextView label = activity.findViewById(R.id.cleaning_output_label);
                        final EditText field = activity.findViewById(R.id.base_url);
                        assertTrue(cell, label.isShown() && field.isShown());
                        assertEquals(cell, field.getId(), label.getLabelFor());
                        assertEquals(cell, activity.getString(R.string.feedback_output_label), label.getText().toString());
                        assertFalse(cell, activity.findViewById(R.id.cleaning_output_legend).isShown());
                        ActualCleaningHostTest.assertNoMidWordBreak(cell, "result label", label);
                        final int[] labelPosition = new int[2];
                        final int[] fieldPosition = new int[2];
                        label.getLocationInWindow(labelPosition);
                        field.getLocationInWindow(fieldPosition);
                        assertTrue(cell, labelPosition[1] + label.getHeight() <= fieldPosition[1]);
                        assertTrue(cell, activity.findViewById(R.id.cleaning_input_feedback).isShown());
                        assertNull(cell, Shadows.shadowOf(activity).getNextStartedActivity());
                        continue;
                    }
                    final View legend = activity.findViewById(R.id.entry_legend);
                    final View frame = (View) legend.getParent();
                    final float density = activity.getResources().getDisplayMetrics().density;
                    assertTrue(cell + ": the legend stops short of the far corner (" + legend.getRight() + " of " + frame.getWidth() + ")",
                            legend.getRight() <= frame.getWidth() - 40 * density + 1);
                    final EditText field = activity.findViewById(R.id.original_url);
                    final float lineCentre = field.getTop() + field.getPaddingTop() + field.getLineHeight() / 2f;
                    for (int id : new int[]{R.id.entry_link_icon, R.id.entry_error_icon}) {
                        final View icon = activity.findViewById(id);
                        assertEquals(cell + ": icon " + id + " centred on the first text line", lineCentre, icon.getTop() + icon.getHeight() / 2f, 3 * density);
                    }
                    assertTrue(cell + ": the legend itself is whole", ((TextView) legend).getLayout().getEllipsisCount(0) == 0);
                } finally { controller.pause().stop().destroy(); }
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ sheets are transient
    @Test public void sheetsAreDismissedByRecreationAndNeverReplayAnything() throws Exception {
        final Application application = ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppUseTor(application, false));
        for (var skin : Appearance.Skin.values()) {
            ActualCleaningHostTest.select(application, "en", 0, skin, Appearance.Mode.LIGHT);
            final var controller = launch(application, ViewUtils.URL_TO_PROCESS, CLEAN);
            try {
                PurlActivity activity = controller.get();
                assertTrue(CleaningTestRows.reveal(activity, 0).findViewById(R.id.parameter_name_add).performClick());
                final String output = ((TextView) activity.findViewById(R.id.base_url)).getText().toString();
                assertTrue(CleaningTestRows.reveal(activity, 1).findViewById(R.id.cleaning_parameter_explanation).performClick());
                final var explain = ShadowDialog.getLatestDialog();
                assertNotNull(skin + ": the explanation was created", explain);
                assertTrue(skin + ": the explanation sheet is open", explain.isShowing());
                controller.recreate();
                assertTrue(skin + ": recreation dismisses the explanation sheet", Shadows.shadowOf(explain).hasBeenDismissed() || !explain.isShowing());
                activity = controller.get();
                assertEquals(skin + ": the draft and manual choice survive", output, ((TextView) activity.findViewById(R.id.base_url)).getText().toString());
                assertTrue(skin + ": Undo remains available", activity.findViewById(R.id.action_undo).isEnabled());
                assertNull(skin + ": nothing is started", Shadows.shadowOf(activity).getNextStartedActivity());
                assertFalse(skin + ": the global route is untouched", SharedPreferencesUtils.isAppUseTor(application));
            } finally { controller.pause().stop().destroy(); ShadowDialog.reset(); }
        }
    }
}
