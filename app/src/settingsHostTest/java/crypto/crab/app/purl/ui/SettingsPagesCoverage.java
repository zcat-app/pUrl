package crypto.crab.app.purl.ui;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.Appearance;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

/**
 * Approved Settings composition checks shared by the Settings host group and the mixed core-screens render matrix (the
 * appearance opt-in includes both source groups). They replace the retired landing geometry: Clear's decorative setting tiles
 * and inline Details labels. Host structure only; no speech or device claim.
 */
final class SettingsPagesCoverage {
    private SettingsPagesCoverage() { }

    private static final int[][] ENTRIES = {
            {R.id.settings_browsing_open, R.string.settings_section_browsing}, {R.id.nym_settings_open, R.string.nym_mixnet_title},
            {R.id.i2p_names_open, R.string.settings_section_addresses}, {R.id.sharing_servers_open, R.string.settings_section_servers},
            {R.id.settings_appearance_open, 0}, {R.id.settings_language_open, R.string.language}, {R.id.settings_protection_open, R.string.settings_section_protection}};
    private static final int[][] BROWSING = {
            {R.id.tor_switch, R.string.settings_tor_title, R.string.settings_section_tor_short},
            {R.id.js_switch, R.string.enable_javascript, R.string.settings_section_js_short},
            {R.id.safe_browsing_switch, R.string.settings_section_web_checks, R.string.settings_section_web_checks_short}};

    /**
     * Every entry, title, short line and switch stays present at every text size: the seven landing entries keep their whole
     * titles and icons; no decorative setting tiles remain; each switch sits in its own card on its focused page, with its title
     * beside it and its short line under it. Leaves the screen on Home, laid out again.
     */
    static void assertSettingsRows(Activity activity, View content, Appearance.Skin skin, String locale, int profile) throws Exception {
        final String name = skin + "-" + locale + "-" + profile;
        final SettingsPresentation presentation = SettingsSectionsHostTest.settings((SettingsActivity) activity);
        for (int[] entry : ENTRIES) {
            final View row = activity.findViewById(entry[0]);
            assertNotNull(name + ": landing entry " + entry[0], row);
            assertTrue(name + ": landing entry is shown " + entry[0], row.isShown());
            TextView title = null; int icons = 0;
            for (View view : views(row)) {
                if (title == null && view instanceof TextView text && view.isShown() && text.getText().length() > 0) title = text;
                if (view instanceof android.widget.ImageView image && image.isShown()) icons++;
            }
            assertNotNull(name + ": the entry has a title " + entry[0], title);
            whole(name + ": entry title '" + title.getText() + "'", title);
            if (entry[1] != 0) assertEquals(name + ": the entry is named " + entry[1], activity.getString(entry[1]), title.getText().toString());
            assertTrue(name + ": the entry keeps its icon " + entry[0], icons >= 1);
        }
        // Clear's former decorative setting tiles are retired at every text size, in both skins.
        int tiles = 0;
        for (View view : views(content)) if ("b_row_icon".equals(view.getTag())) tiles++;
        assertEquals(name + ": no decorative setting tiles", 0, tiles);
        for (var page : new SettingsPresentation.Page[]{SettingsPresentation.Page.BROWSING, SettingsPresentation.Page.PROTECTION}) {
            presentation.show(page);
            layOut(content);
            if (page == SettingsPresentation.Page.BROWSING) for (int[] setting : BROWSING) assertSetting(name, activity, setting[0], setting[1], setting[2]);
            else assertSetting(name, activity, R.id.screen_capture_switch, R.string.settings_section_protect_content, 0);
        }
        presentation.show(SettingsPresentation.Page.HOME);
        layOut(content);
    }

    private static void assertSetting(String name, Activity activity, int switchId, int title, int description) {
        final var toggle = (androidx.appcompat.widget.SwitchCompat) activity.findViewById(switchId);
        final String where = name + ": setting " + activity.getString(title);
        assertTrue(where + ": the switch is shown", toggle.isShown());
        assertTrue(where + ": the switch is a full target", toggle.getHeight() > 0);
        final TextView label = textNamed(activity, activity.getString(title));
        assertNotNull(where + ": the title is shown", label);
        whole(where, label);
        assertSame(where + ": the title has its own row beside its switch", label.getParent(), toggle.getParent());
        if (description != 0) {
            final TextView line = textNamed(activity, activity.getString(description));
            assertNotNull(where + ": the short line is shown", line);
            whole(where + ": short line", line);
        }
    }

    private static TextView textNamed(Activity activity, String text) {
        TextView found = null;
        for (View view : views(activity.findViewById(android.R.id.content)))
            if (view instanceof TextView candidate && candidate.isShown() && text.contentEquals(candidate.getText())) {
                assertNull("one shown view carries '" + text + "'", found);
                found = candidate;
            }
        return found;
    }
    private static void whole(String where, TextView text) {
        final var layout = text.getLayout();
        assertNotNull(where, layout);
        for (int line = 0; line < layout.getLineCount(); line++) assertEquals(where + ": not ellipsized on line " + line, 0, layout.getEllipsisCount(line));
        assertEquals(where + ": every character is laid out", text.length(), layout.getLineEnd(layout.getLineCount() - 1));
    }
    private static void layOut(View content) {
        content.measure(View.MeasureSpec.makeMeasureSpec(content.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(content.getHeight(), View.MeasureSpec.EXACTLY));
        content.layout(0, 0, content.getWidth(), content.getHeight());
    }
    private static void views(View view, List<View> out) {
        out.add(view);
        if (view instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) views(group.getChildAt(i), out);
    }
    private static List<View> views(View root) { final var out = new ArrayList<View>(); views(root, out); return out; }
}
