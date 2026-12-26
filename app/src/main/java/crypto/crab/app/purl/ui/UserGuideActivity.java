package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

import crypto.crab.app.purl.R;

/**
 * Activity for User Guide Screen that tries to explain features of the app. Zorro has four pages: how cleaning works, viewer and
 * routes, saving and the library, live sharing. Clear has the three of its design: the same first two, then saving, the library
 * and live sharing together (every statement of both Zorro pages is kept). The earlier How To Use / adjustments / Dictionary topics
 * are retained as current "More detail" sections, with localized themed examples and explicit Android-owned menu illustrations. The guide only
 * reads; it starts no route, writes no preference and opens nothing. The page index is ordinary view state saved with the
 * instance, so a recreation shows the same page and (through the ScrollView's own state) the same offset on it.
 */
public class UserGuideActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    //enum for dedicated screen/section of the user guide
    enum Page {
        CLEAN(R.layout.guide_page_clean, R.string.guide_page_name_1, 0),
        ROUTES(R.layout.guide_page_routes, R.string.guide_page_name_2, R.string.guide_next_topic_2),
        SAVING(R.layout.guide_page_saving, R.string.guide_page_name_3, R.string.guide_next_topic_3),
        LIVE(R.layout.guide_page_live, R.string.guide_page_name_4, R.string.guide_next_topic_4),
        /** Clear only: saving, the library and live sharing on the design's third page (no Zorro twin layout). */
        LIBRARY(R.layout.guide_page_library, R.string.guide_page_name_b3, R.string.guide_next_topic_b3);

        final int layoutId;
        final int nameId;
        /** Short topic name shown separately from the previous page's Next button. */
        final int nextTopicId;

        Page(final int layoutId, final int nameId, final int nextTopicId) {
            this.layoutId = layoutId;
            this.nameId = nameId;
            this.nextTopicId = nextTopicId;
        }
    }

    private static final String STATE_PAGE = "guide_page";
    private static final Page[] ZORRO_PAGES = {Page.CLEAN, Page.ROUTES, Page.SAVING, Page.LIVE};
    private static final Page[] CLEAR_PAGES = {Page.CLEAN, Page.ROUTES, Page.LIBRARY};

    /** The pages of the selected appearance; every paging rule below uses this array's length. */
    private Page[] pages = CLEAR_PAGES;
    private int pageIndex;
    private MaterialButton next;
    private MaterialButton back;
    private TextView position;
    private LinearLayout dynamicLayout;
    private ScrollView scrollView;


    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

        setContentView(R.layout.guide_activity);
        pages = isZorro(this) ? ZORRO_PAGES : CLEAR_PAGES;
        // A saved index may come from the other appearance's page set (or be damaged): keep it inside this one.
        pageIndex = savedInstanceState == null ? 0 : Math.max(0, Math.min(pages.length - 1, savedInstanceState.getInt(STATE_PAGE, 0)));
        hyphenateWhereNeeded(findViewById(android.R.id.content));

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });
        // The wide rail's Settings item brings the existing Settings screen forward instead of stacking another one on top of it.
        final View settings = findViewById(R.id.nav_settings);
        if (settings != null) {
            settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
        }

        widenRailForLargeText();

        scrollView = findViewById(R.id.scroll_view);
        dynamicLayout = findViewById(R.id.dynamic_guide_layout);
        position = findViewById(R.id.guide_page_position);

        next = findViewById(R.id.next);
        next.setOnClickListener(v -> {
            if (pageIndex == pages.length - 1) {
                // Done: the same close command as the back arrow.
                getOnBackPressedDispatcher().onBackPressed();
            } else {
                setPage(pageIndex + 1);
            }
        });

        back = findViewById(R.id.back);
        back.setOnClickListener(v->{
            setPage(pageIndex - 1);
        });

        findViewById(R.id.buttons).addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) arrangeDock(isZorro(this));
        });
        setPage(pageIndex);
    }

    /** Read-only instructions use the actual localized controls, not independently maintained copies of their names. */
    private void bindCurrentInstructions(View view, Page page, boolean zorro) {
        switch (page) {
            case CLEAN -> {
                instruction(view, R.id.guide_cleanup_summary, zorro ? R.string.guide_e1_s3_d : R.string.guide_b1_s2_d,
                        R.string.design_undo_short);
                instruction(view, R.id.guide_cleanup_details,
                        zorro ? R.string.guide_zorro_detail_description : R.string.guide_adjustment_detail_description,
                        R.string.design_undo_short, R.string.clean_reset_short, R.string.clean_original);
                view.findViewById(R.id.guide_example_routes).setContentDescription(instructionText(
                        R.string.guide_route_example_cd, R.string.archive_route_direct, R.string.archive_route_tor,
                        R.string.nym_route_name, R.string.design_route_i2p));
                view.findViewById(R.id.guide_example_parameters).setContentDescription(getString(
                        R.string.guide_parameter_example_cd, getString(R.string.design_keep), getString(R.string.design_drop)));
            }
            case ROUTES -> bindRouteInstructions(view, zorro);
            case SAVING -> bindSavingInstructions(view);
            case LIVE -> bindLiveInstructions(view);
            case LIBRARY -> {
                bindSavingInstructions(view);
                bindLiveInstructions(view);
            }
        }
    }

    private void bindRouteInstructions(View view, boolean zorro) {
        instruction(view, R.id.guide_route_summary, R.string.guide_e2_s1_d,
                R.string.appearance_visit, R.string.design_route_direct_short, R.string.archive_route_tor, R.string.nym_route_name);
        instruction(view, R.id.guide_route_scripts, R.string.guide_e2_s4_d, R.string.tor_javascript_choose_off);
        instruction(view, R.id.guide_opening_body, R.string.guide_opening_body,
                R.string.appearance_visit, R.string.visit_open_action, R.string.clean_route_web,
                R.string.archive_route_tor, R.string.nym_route_name, R.string.clean_browser);
        instruction(view, R.id.guide_nym_body, R.string.guide_nym_body,
                R.string.nym_sign_in_clean, R.string.nym_sign_in_continue, R.string.i2p_visit_cancel, R.string.nym_start,
                R.string.nym_viewer_load, R.string.nym_viewer_tools, R.string.nym_stop);
        taskCopy(view, R.id.guide_i2p_body, R.string.guide_i2p_d, R.string.i2p_visit_start, R.string.load_page);
        instruction(view, R.id.guide_inspect_body, R.string.guide_inspect_body,
                R.string.i2p_connection_options, R.string.viewer_inspect, R.string.viewer_debug_pause_title,
                R.string.i2p_connection_privacy, R.string.js_title, R.string.viewer_network_details);
        instruction(view, R.id.guide_names_body, R.string.guide_names_d,
                R.string.appearance_visit, R.string.visit_more, R.string.i2p_names_title, R.string.purl_settings);
        taskCopy(view, R.id.guide_debug_body, R.string.guide_debug_d, R.string.step, R.string.drop, R.string.run_all, R.string.reload);
        taskCopy(view, R.id.guide_i2p_debug_body, R.string.guide_i2p_debug_d, R.string.step);
        instruction(view, R.id.guide_settings_body, R.string.guide_settings_body,
                R.string.settings_section_browsing, R.string.appearance_title, R.string.settings_section_system,
                zorro ? R.string.appearance_zorro_light_short : R.string.appearance_light_short,
                zorro ? R.string.appearance_zorro_dark_short : R.string.appearance_dark_short,
                R.string.settings_section_protection);
    }

    private void bindSavingInstructions(View view) {
        instruction(view, R.id.guide_library_body, R.string.guide_library_d,
                R.string.design_save, R.string.save_extract_selected);
        instruction(view, R.id.guide_archive_body, R.string.guide_archive_d,
                R.string.appearance_visit, R.string.visit_more, R.string.design_offline_page);
        instruction(view, R.id.guide_saved_body, R.string.guide_saved_d,
                R.string.appearance_saved, R.string.saved_ui_topics, R.string.saved_ui_transfer);
        instruction(view, R.id.guide_scan_warning_title, R.string.guide_scan_warning_title, R.string.live_received_scan_title);
        instruction(view, R.id.guide_scan_warning_body, R.string.guide_scan_warning_body,
                R.string.library_warning_details, R.string.library_warning_dismiss, R.string.live_received_scan_title);
    }

    private void bindLiveInstructions(View view) {
        instruction(view, R.id.guide_live_overview, R.string.guide_e4_s1_d, R.string.live_entry_send, R.string.live_entry_receive);
        instruction(view, R.id.guide_send_body, R.string.guide_send_body,
                R.string.ux_home_transfer, R.string.live_entry_send, R.string.live_choose_file, R.string.library_display_raw,
                R.string.live_review_send, R.string.live_create_reviewed_code, R.string.live_send, R.string.ux_home_tools);
        instruction(view, R.id.guide_receive_body, R.string.guide_receive_body,
                R.string.ux_home_transfer, R.string.live_entry_receive, R.string.live_how_receive, R.string.live_review_connection,
                R.string.live_receive_review_connect, R.string.live_accept, R.string.live_decline, R.string.ux_home_tools);
        instruction(view, R.id.guide_received_body, R.string.guide_received_body,
                R.string.library_title_received, R.string.live_save, R.string.library_keep,
                R.string.library_delete_pending_short, R.string.live_received_scan_title);
    }

    private void instruction(View page, int viewId, int copyId, int... labelIds) {
        page.<TextView>findViewById(viewId).setText(instructionText(copyId, labelIds));
    }

    /** Expand the localized caption slots without discarding the resource's emphasis spans. */
    private CharSequence instructionText(int copyId, int... labelIds) {
        final CharSequence[] labels = new CharSequence[labelIds.length];
        for (int i = 0; i < labels.length; i++) labels[i] = getString(labelIds[i]).trim();
        return TextUtils.expandTemplate(getText(copyId), labels);
    }

    private void taskCopy(View page, int viewId, int copyId, int... labelIds) {
        final TextView text = page.findViewById(viewId);
        if (text == null) return;
        final Object[] labels = new Object[labelIds.length];
        for (int i = 0; i < labels.length; i++) labels[i] = getString(labelIds[i]).trim();
        text.setText(getString(copyId, labels));
    }

    private void setPage(final int modifiedIndex) {
        if (modifiedIndex < 0 || modifiedIndex >= pages.length) {
            return;
        }

        pageIndex = modifiedIndex;
        final Page page = pages[pageIndex];
        final boolean last = pageIndex == pages.length - 1;
        final boolean zorro = isZorro(this);

        back.setVisibility(pageIndex == 0 ? GONE : VISIBLE);
        if (pageIndex > 0) {
            // Clear's dock says Previous, so it is not mistaken for the top-bar Back arrow that closes the guide.
            final String previousName = getString(pages[pageIndex - 1].nameId);
            back.setText(zorro ? R.string.back : R.string.guide_previous);
            back.setContentDescription(getString(zorro ? R.string.guide_back_named : R.string.guide_previous_named, previousName));
        }
        if (last) {
            next.setText(R.string.guide_done);
            next.setContentDescription(getString(R.string.guide_done_cd));
            next.setIconResource(zorro ? R.drawable.e_ic_check : R.drawable.b_ic_check);
            // The Zorro design leads Done with its check; Clear keeps the trailing icon of its Next.
            next.setIconGravity(zorro ? MaterialButton.ICON_GRAVITY_TEXT_START : MaterialButton.ICON_GRAVITY_TEXT_END);
        } else {
            final Page following = pages[pageIndex + 1];
            // Both skins use a short action; the next topic is separate prose and remains in the spoken name.
            next.setText(R.string.guide_next_short);
            next.setContentDescription(getString(R.string.guide_next_named, getString(following.nameId)));
            next.setIconResource(zorro ? R.drawable.e_ic_chevron_right : R.drawable.b_ic_arrow_forward);
            next.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_END);
        }

        dynamicLayout.removeAllViews();
        View view = LayoutInflater.from(this).inflate(skinLayout(this, page.layoutId), dynamicLayout, false);
        bindCurrentInstructions(view, page, zorro);
        dynamicLayout.addView(view);
        if (!last) {
            final TextView topic = new TextView(this);
            topic.setId(R.id.guide_next_topic);
            topic.setTextAppearance(zorro ? R.style.E_Purl_Text_Small : R.style.B_Text_Secondary);
            topic.setText(getString(R.string.guide_next_named, getString(pages[pageIndex + 1].nameId)));
            topic.setPadding(0, Math.round(16 * getResources().getDisplayMetrics().density), 0, 0);
            ((LinearLayout) view).addView(topic, new LinearLayout.LayoutParams(-1, -2));
        }
        // Supplementary instructions can follow the four overview panels on every page.
        if (zorro) getLayoutInflater().inflate(R.layout.e_guide_dots, (LinearLayout) view, true);
        nameSteps(view);
        hyphenateWhereNeeded(view);

        // Page position: spoken (polite live region) and drawn; Zorro also names the page, as its header does.
        position.setText(zorro
                ? getString(R.string.guide_page_position_named, pageIndex + 1, pages.length, getString(page.nameId))
                : getString(R.string.guide_page_position, pageIndex + 1, pages.length));
        // Clear's dots sit in the dock; Zorro's follow the panels of the page just inflated. They repeat the position text above, which is
        // the one spoken carrier of "Page n of N" (a polite live region); the dots are hidden from accessibility so it is not read twice.
        final ViewGroup dots = findViewById(R.id.guide_dots);
        for (int i = 0; i < dots.getChildCount(); i++) {
            final View dot = dots.getChildAt(i);
            final boolean current = i == pageIndex;
            dot.setActivated(current);
            if (!zorro) {
                dot.getLayoutParams().width = Math.round((current ? 24 : 8) * getResources().getDisplayMetrics().density);
                dot.requestLayout();
            }
        }

        arrangeDock(zorro);


        scrollView.scrollTo(0,0);
    }

    /**
     * Clear's wide rail is 96dp. At large text a destination label (Settings in medium weight, Сохранённое, Biblioteca) is wider than
     * its cell and would break inside the word, so the rail takes the width of its longest label; nothing else about it changes.
     */
    private void widenRailForLargeText() {
        if (isZorro(this) || getResources().getConfiguration().screenWidthDp < 600 || findViewById(R.id.nav_settings) == null) {
            return;
        }
        float longest = 0;
        for (final int id : new int[]{R.id.nav_clean, R.id.nav_saved, R.id.nav_browse, R.id.nav_library, R.id.nav_settings}) {
            if (findViewById(id) instanceof TextView label) {
                longest = Math.max(longest, label.getPaint().measureText(label.getText().toString()));
            }
        }
        final int need = Math.round(longest) + Math.round(16 * getResources().getDisplayMetrics().density) + 2;
        View rail = findViewById(R.id.nav_settings);
        for (int depth = 0; depth < 3 && rail.getParent() instanceof View parent; depth++) {
            rail = parent; // button -> group -> scroll -> rail column
        }
        if (rail.getLayoutParams() != null && rail.getLayoutParams().width < need) {
            rail.getLayoutParams().width = need;
            rail.requestLayout();
        }
    }

    /**
     * Back and Next share one row while both labels fit it on one line; at large text, or with a long label, Next takes the whole
     * row and Back sits under it (same buttons, ids and listeners), so a label is never cut or broken inside a word. Estimated from the
     * screen width and each button's own paint, because the row is not laid out yet while a page is being set.
     */
    private void arrangeDock(final boolean zorro) {
        final LinearLayout dock = findViewById(R.id.buttons);
        final var metrics = getResources().getDisplayMetrics();
        final var configuration = getResources().getConfiguration();
        final float rail = !zorro && configuration.screenWidthDp >= 600 ? 96 * metrics.density : 0;
        final float column = getResources().getDimension(zorro ? R.dimen.e_column_max : R.dimen.b_column_max);
        final float gutter = getResources().getDimension(zorro ? R.dimen.e_gutter : R.dimen.b_gutter);
        final float row = dock.getWidth() > 0 ? dock.getWidth() - dock.getPaddingLeft() - dock.getPaddingRight()
                : Math.min(column, metrics.widthPixels - rail) - 2 * gutter;
        final float gap = 12 * metrics.density;
        final float zorroChrome = 44 * metrics.density + getResources().getDimension(R.dimen.e_icon_button);
        final float normalWidth = zorro
                ? 2 * (Math.max(labelWidth(back), labelWidth(next)) + zorroChrome) + gap
                : oneLine(back) + gap + oneLine(next);
        final boolean compact = zorro && configuration.fontScale >= 1.3f
                && (normalWidth > row || configuration.screenHeightDp < 480);
        final View guideRoot = findViewById(R.id.guide_root);
        if (guideRoot instanceof ResponsiveGuideColumn columnView) columnView.setCompactPaging(compact);
        if (zorro) {
            final View dockFrame = (View) dock.getParent();
            final int dockPad = Math.round((compact ? 5 : 12) * metrics.density);
            dockFrame.setPadding(0, dockPad, 0, dockPad);
            final float cell = back.getVisibility() == VISIBLE ? (row - 8 * metrics.density) / 2 : row;
            for (MaterialButton button : new MaterialButton[]{back, next}) {
                final int side = Math.round((compact ? 6 : 18) * metrics.density);
                final int vertical = Math.round((compact ? 4 : 10) * metrics.density);
                button.setPaddingRelative(side, vertical, side, vertical);
                button.setMinHeight(Math.round((compact ? 48 : 52) * metrics.density));
                button.setIconPadding(Math.round((compact ? 4 : 8) * metrics.density));
                // Leave the full text readable in locales that need the icon's space.
                final int icon = Math.round(compact ? 18 * metrics.density
                        : getResources().getDimension(R.dimen.e_icon_button));
                button.setIconSize(icon);
                final int resource = button == back ? R.drawable.e_ic_chevron_left
                        : pageIndex == pages.length - 1 ? R.drawable.e_ic_check : R.drawable.e_ic_chevron_right;
                final boolean showIcon = !compact || labelWidth(button) + 2 * side + icon
                        + button.getIconPadding() <= cell;
                if (showIcon != (button.getIcon() != null)) button.setIconResource(showIcon ? resource : 0);
            }
        }
        final float activeGap = compact ? 8 * metrics.density : gap;
        final float need = Math.max(oneLine(back), oneLine(next));
        final boolean stack = back.getVisibility() == VISIBLE
                && (zorro ? 2 * need + activeGap : oneLine(back) + activeGap + oneLine(next)) > row;
        dock.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        dock.removeView(next);
        dock.addView(next, stack ? 0 : dock.getChildCount());
        final int gapPx = Math.round(activeGap);
        for (final MaterialButton button : new MaterialButton[]{back, next}) {
            final LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) button.getLayoutParams();
            final boolean fill = stack;
            params.width = fill ? ViewGroup.LayoutParams.MATCH_PARENT : (button == next || zorro ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT);
            params.weight = fill ? 0 : (button == next || zorro ? 1 : 0);
            params.setMarginEnd(!stack && button == back ? gapPx : 0);
            params.topMargin = stack && button == back ? gapPx : 0;
            button.setLayoutParams(params);
        }
        dock.requestLayout();
    }

    private static float labelWidth(final MaterialButton button) {
        return button.getPaint().measureText(button.getText().toString());
    }

    /** Width the whole label needs on one line: text, icon, icon gap and horizontal padding. */
    private static float oneLine(final MaterialButton button) {
        return labelWidth(button) + button.getPaddingStart() + button.getPaddingEnd()
                + (button.getIcon() == null ? 0 : button.getIconSize() + button.getIconPadding());
    }

    /**
     * A single word ("Предварительный", "Parámetros") can be wider than its column, most often at large text or on a compact window; only
     * then does that text hyphenate (properly, at the language's points). Every other text keeps whole words, so a word that fits is
     * never split to squeeze it onto the previous line. The check follows each layout, so it tracks width and font
     * changes. Wording is unchanged and the buttons keep their own wrapping.
     */
    private static void hyphenateWhereNeeded(final View view) {
        if (view instanceof TextView text && !(view instanceof MaterialButton)) {
            text.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> adaptHyphenation(text));
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                hyphenateWhereNeeded(group.getChildAt(i));
            }
        }
    }

    private static void adaptHyphenation(final TextView text) {
        final int column = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
        if (column <= 0) {
            return;
        }
        float longest = 0;
        for (final String word : text.getText().toString().split("[\\s\\u200B]+")) {
            longest = Math.max(longest, text.getPaint().measureText(word));
        }
        final boolean needed = longest > column;
        final int frequency = needed ? android.text.Layout.HYPHENATION_FREQUENCY_NORMAL : android.text.Layout.HYPHENATION_FREQUENCY_NONE;
        if (text.getHyphenationFrequency() != frequency) {
            text.setHyphenationFrequency(frequency);
        }
    }

    /** Zorro's numbered panels: each title's accessible name carries its position, derived from the title actually shown. */
    private void nameSteps(final View page) {
        final List<TextView> steps = new ArrayList<>();
        collectSteps(page, steps);
        for (int i = 0; i < steps.size(); i++) {
            steps.get(i).setContentDescription(getString(R.string.guide_step_cd, i + 1, steps.size(), steps.get(i).getText()));
        }
    }

    private static void collectSteps(final View view, final List<TextView> out) {
        if (view instanceof TextView text && "guide_step".equals(view.getTag())) {
            out.add(text);
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                collectSteps(group.getChildAt(i), out);
            }
        }
    }

    @Override
    protected void onSaveInstanceState(final Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_PAGE, pageIndex);
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

}
