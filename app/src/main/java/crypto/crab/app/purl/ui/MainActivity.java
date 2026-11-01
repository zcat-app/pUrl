package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.addressbook.AddressBookActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.web.PrivateLibraryActivity;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/**
 * Home screen activity with the main menu.
 */
public class MainActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    private String originalLanguage;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);

        originalLanguage = SharedPreferencesUtils.getAppLanguage(this);
        setContentView(R.layout.main_activity);
        click(R.id.guide, v -> startActivity(new Intent(this, UserGuideActivity.class)));
        click(R.id.action_info, v -> startActivity(new Intent(this, UserGuideActivity.class)));

        click(R.id.manual, v -> openEditor());
        final var field = (android.widget.EditText) findViewById(R.id.home_field);
        if (field != null) {
            field.setFilters(new android.text.InputFilter[] {this::refuseOverlongText});
            field.setOnEditorActionListener((view, action, event) -> {
                if (action != android.view.inputmethod.EditorInfo.IME_ACTION_GO) return false;
                openEditor();
                return true;
            });
            // The field wraps long links, so its keyboard offers Enter, not Go; a link never contains a line break, so Enter is Go.
            field.setOnKeyListener((view, keyCode, event) -> {
                if (keyCode != android.view.KeyEvent.KEYCODE_ENTER && keyCode != android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) return false;
                if (event.getAction() == android.view.KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) openEditor();
                return true;
            });
        }
        stackToolTilesWhenTheirWordsDoNotFit();
        stackPanesWhenTheirWordsDoNotFit();
        compactTipRowsWhenTheirWordsDoNotFit();
        // Clear's Hide only folds the tip card for this screen visit; nothing is persisted or sent.
        click(R.id.tips_hide, v -> setTipsHidden(findViewById(R.id.tips_card).getVisibility() == android.view.View.VISIBLE));
        if (savedInstanceState != null && savedInstanceState.getBoolean(TIPS_HIDDEN) && findViewById(R.id.tips_card) != null)
            setTipsHidden(true);

        click(R.id.home_settings, view -> startActivity(new Intent(this, SettingsActivity.class)));
        click(R.id.home_paste, view -> paste());
        click(R.id.address, v->{
            final var intent = new Intent(this, AddressBookActivity.class);
            startActivity(intent);
        });

        click(R.id.archive, v->{
            final var intent = new Intent(this, WebActivity.class);
            startActivity(intent);
        });
        // Clear's way row and Zorro's Send-or-receive tile are one entry: the Library's own Receive screen, whose joined Send|Receive control
        // (Zorro) already leads to the kept-item chooser. Home adds no choice of its own.
        click(R.id.live_receive, v -> openReceive());
        click(R.id.home_overflow, v -> showOverflow());
        click(R.id.private_library, v->startActivity(new Intent(this,PrivateLibraryActivity.class)));

        click(R.id.settings, v->{
            final var intent = new Intent(this, SettingsActivity.class);
            startActivity(intent);
        });

        click(R.id.about, v->{
            final var intent = new Intent(this, AboutActivity.class);
            startActivity(intent);
        });

        click(R.id.exit, v->{
            finish();
        });

        originalLanguage = SharedPreferencesUtils.getAppLanguage(this);
    }

    private static final String TIPS_HIDDEN = "home.tipsHidden";
    /** The same finite bound the viewer console copy uses: UTF-16 code units. A longer text is refused whole, never truncated. */
    static final int MAX_TEXT = 65_536;
    private android.app.Dialog choice;

    private void openReceive() {
        startActivity(new Intent(this, PrivateLibraryActivity.class).putExtra(PrivateLibraryActivity.RECEIVE_LIVE, true));
    }

    /** Clear's header overflow: About and Exit, the original Home commands the design's bar no longer shows. */
    private void showOverflow() {
        if (!crypto.crab.app.purl.utils.ViewUtils.isSafeContext(this)) return;
        dismissChoice();
        final var builder = new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(R.string.address_more_actions).setNegativeButton(android.R.string.cancel, null);
        final var themed = builder.getContext();
        final float density = getResources().getDisplayMetrics().density;
        final var ripple = new android.util.TypedValue();
        themed.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        final int[] labels = {R.string.home_about, R.string.purl_exit};
        final Runnable[] actions = {() -> startActivity(new Intent(this, AboutActivity.class)), this::finish};
        // Whole 48dp+ rows in a plain column. The dialog layout's own sheet is the one scroller (its title, rows and Cancel scroll together),
        // so the rows add no nested scroll view; the rows' text starts where the title's does (the panel's padding is the only indent).
        final var column = new android.widget.LinearLayout(themed);
        column.setOrientation(android.widget.LinearLayout.VERTICAL);
        column.setPadding(0, Math.round(4 * density), 0, Math.round(8 * density));
        final var holder = new androidx.appcompat.app.AlertDialog[1];
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            final var row = new android.widget.TextView(themed);
            row.setText(labels[i]);
            row.setTag(CHOICE_ROW);
            row.setTextSize(16);
            row.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(this, R.attr.purlText));
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setMinHeight(Math.round(56 * density));
            row.setPadding(0, Math.round(10 * density), 0, Math.round(10 * density));
            row.setBackgroundResource(ripple.resourceId);
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                final var dialog = holder[0];
                if (dialog == null || dialog != choice || !dialog.isShowing() || !crypto.crab.app.purl.utils.ViewUtils.isSafeContext(this)) return;
                dialog.dismiss();
                actions[which].run();
            });
            column.addView(row, new android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        builder.setView(column);
        final var dialog = builder.create();
        holder[0] = dialog;
        choice = dialog;
        dialog.setOnDismissListener(d -> { if (d == choice) choice = null; });
        ScreenCapturePolicy.showDialog(dialog, this);
    }

    static final String CHOICE_ROW = "home.choice.row";

    private void dismissChoice() {
        final var prior = choice;
        choice = null;
        if (prior != null) prior.dismiss();
    }

    @Override
    protected void onStop() {
        dismissChoice();
        super.onStop();
    }

    /** Explicit Paste only: the clipboard is not read by create/resume/restore. Nothing usable leaves the current text alone. */
    private void paste() {
        final var clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        final var clip = clipboard == null ? null : clipboard.getPrimaryClip();
        final CharSequence text = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).getText() : null;
        if (text == null || text.length() == 0) {
            android.widget.Toast.makeText(this, R.string.home_clip_empty, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (text.length() > MAX_TEXT) { // refused whole before it can replace the draft: setText filters against an empty text
            tooLongFeedback();
            return;
        }
        ((android.widget.EditText) findViewById(R.id.home_field)).setText(text);
    }

    private void tooLongFeedback() {
        android.widget.Toast.makeText(this, getString(R.string.home_too_long, String.format(java.util.Locale.getDefault(), "%,d", MAX_TEXT)),
                android.widget.Toast.LENGTH_LONG).show();
    }

    /** Keeps the field, the Intent extra and the saved view state under the bound: an edit that would exceed it changes nothing. */
    private CharSequence refuseOverlongText(final CharSequence source, final int start, final int end,
                                            final android.text.Spanned dest, final int dstart, final int dend) {
        if (dest.length() - (dend - dstart) + (end - start) <= MAX_TEXT) return null;
        tooLongFeedback();
        return dest.subSequence(dstart, dend);
    }

    private void setTipsHidden(final boolean hide) {
        findViewById(R.id.tips_card).setVisibility(hide ? android.view.View.GONE : android.view.View.VISIBLE);
        final var toggle = (android.widget.TextView) findViewById(R.id.tips_hide);
        toggle.setText(hide ? R.string.action_show : R.string.action_hide);
        toggle.setContentDescription(getString(hide ? R.string.cd_show_tips : R.string.cd_hide_tips));
    }

    @Override
    protected void onSaveInstanceState(final Bundle state) {
        final var card = findViewById(R.id.tips_card);
        if (card != null) state.putBoolean(TIPS_HIDDEN, card.getVisibility() == android.view.View.GONE);
        super.onSaveInstanceState(state);
    }

    private void openEditor() {
        final var typed = ((android.widget.EditText) findViewById(R.id.home_field)).getText().toString();
        if (typed.length() > MAX_TEXT) { // not reachable through the field's filter; a defensive refusal, never a truncation
            tooLongFeedback();
            return;
        }
        startActivity(new Intent(this, PurlActivity.class).putExtra(crypto.crab.app.purl.utils.ViewUtils.URL_TYPED_ENTRY, typed));
    }

    /**
     * Zorro's tool tiles share a row two by two. When the longest word of a tile's title or caption cannot fit its half of the row
     * (large text on a narrow phone) the tiles stack one per row, the same tiles and ids, so no word is cut into pieces.
     * Wide screens and fitting text keep the pairs.
     */
    private void stackToolTilesWhenTheirWordsDoNotFit() {
        final var configuration = getResources().getConfiguration();
        final var first = findViewById(R.id.address);
        if (first == null || !(first.getParent() instanceof android.widget.LinearLayout)) return;
        final var rows = new java.util.ArrayList<android.widget.LinearLayout>();
        for (final int id : new int[] {R.id.address, R.id.private_library, R.id.settings})
            if (findViewById(id) != null && findViewById(id).getParent() instanceof android.widget.LinearLayout row) rows.add(row);
        toolRows = rows;
        final float density = getResources().getDisplayMetrics().density;
        if (configuration.screenWidthDp >= 600) {
            // Wide: the tools pane's real width is only known once laid out, so decide on its first layout (a stacked pane keeps its tiles).
            final var firstRow = rows.get(0);
            firstRow.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                if (toolsStacked || right - left <= 0) return;
                final var paneRow = findViewById(R.id.home_pane_row); // a pane row that is about to stack gives the tiles a wider column: judge them afterwards
                if (paneRow != null && !panesStacked && !everyWordFits(paneRow, true)) return;
                if (!toolWordsFit(rows, (right - left - firstRow.getPaddingLeft() - firstRow.getPaddingRight() - 12 * density) / 2)) {
                    toolsStacked = true;
                    firstRow.post(() -> stackRows(rows, density));
                }
            });
            return;
        }
        final float column = Math.min(configuration.screenWidthDp, getResources().getDimension(R.dimen.e_column_max) / density) * density
                - 2 * getResources().getDimension(R.dimen.e_gutter);
        if (!toolWordsFit(rows, (column - 12 * density) / 2)) stackRows(rows, density);
    }

    private boolean panesStacked;

    /**
     * Wide Home shows the clean pane and the ways (Zorro: tools) pane side by side. On a small landscape window at large text, the widened navigation rail
     * leaves each pane too narrow for its own words (a heading, a tip title or a button label would break inside itself). The decision is made on the real
     * laid-out text, never on assumed sizes: once any word of a shown text is wider than its own text column, the second pane moves under the first
     * (Clear: inside the one scroller, as on a phone; Zorro: the row becomes one column), keeping the same views and ids. Windows where every word fits keep the pair; a pane folded away is re-judged when it returns.
     */
    private void stackPanesWhenTheirWordsDoNotFit() {
        final var row = findViewById(R.id.home_pane_row);
        if (row == null) return;
        row.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (panesStacked || right - left <= 0 || everyWordFits(view, true)) return;
            panesStacked = true;
            view.post(this::stackPanes);
        });
    }

    private boolean tipRowsCompact;

    /**
     * Clear's tip rows (Share, Select-and-cut, Select-and-edit, Receive) put a 40dp icon column beside the text, and Receive also a chevron after it. At large text on
     * a 320dp phone that leaves the text a column of about 150dp, narrower than an ordinary word ("Открывается"), which would break inside itself. The decision is
     * made on the real laid-out text of the card, never on assumed sizes: once any word is wider than its own text box, every tip row stacks its icon above its text
     * (Receive's chevron sits at the end of the icon line). The same views, ids, icon, text, typography, chevron and click owner are kept and all copy is shown; rows
     * whose words fit keep the original beside-the-text arrangement. A pane that is about to stack is judged afterwards, with the wider column it will get, and tips
     * that are folded away are judged when they return.
     */
    private void compactTipRowsWhenTheirWordsDoNotFit() {
        final var card = findViewById(R.id.tips_card);
        if (card == null) return;
        card.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (tipRowsCompact || right - left <= 0 || everyWordFits(view, false)) return;
            final var paneRow = findViewById(R.id.home_pane_row);
            if (paneRow != null && !panesStacked && !everyWordFits(paneRow, true)) return; // the panes stack first and give the rows a wider column
            tipRowsCompact = true;
            view.post(this::compactTipRows);
        });
    }

    private void compactTipRows() {
        final var column = (android.view.ViewGroup) ((android.view.ViewGroup) findViewById(R.id.tips_card)).getChildAt(0);
        final float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < column.getChildCount(); i++) {
            final var child = column.getChildAt(i);
            if (child instanceof android.widget.LinearLayout row && row.getOrientation() == android.widget.LinearLayout.HORIZONTAL && row.getChildCount() >= 2) {
                final var icon = row.getChildAt(0);
                final var text = row.getChildAt(1);
                final var chevron = row.getChildCount() > 2 ? row.getChildAt(2) : null;
                row.setOrientation(android.widget.LinearLayout.VERTICAL);
                row.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
                final var textParams = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                text.setLayoutParams(textParams);
                final var iconParams = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                if (chevron == null) {
                    iconParams.bottomMargin = Math.round(8 * density);
                    icon.setLayoutParams(iconParams);
                    continue;
                }
                // the icon line: icon at the start, chevron at the end
                row.removeView(icon);
                row.removeView(chevron);
                final var head = new android.widget.LinearLayout(row.getContext());
                head.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                head.setGravity(android.view.Gravity.CENTER_VERTICAL);
                head.addView(icon, iconParams);
                head.addView(new android.view.View(row.getContext()), new android.widget.LinearLayout.LayoutParams(0, 0, 1f));
                head.addView(chevron, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
                final var headParams = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                headParams.bottomMargin = Math.round(8 * density);
                row.addView(head, 0, headParams);
            } else if (!(child instanceof android.view.ViewGroup) && child.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams divider) {
                divider.setMarginStart(0); // the divider no longer starts at a text column that sits beside an icon
                child.setLayoutParams(divider);
            }
        }
    }

    /** Whether every word of the shown texts under {@code view} fits its own text box. Zorro's tool tiles have their own fallback and are left to it. */
    private boolean everyWordFits(final android.view.View view, final boolean leaveToolTiles) {
        if (view.getVisibility() != android.view.View.VISIBLE) return true;
        if (leaveToolTiles && toolRows.contains(view)) return true;
        if (view instanceof android.widget.TextView text && !(text instanceof android.widget.EditText) && text.getLayout() != null && text.getWidth() > 0) {
            final var layout = text.getLayout();
            for (final var word : layout.getText().toString().split("\\s+"))
                if (text.getPaint().measureText(word) > layout.getWidth()) return false;
        }
        if (view instanceof android.view.ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) if (!everyWordFits(group.getChildAt(i), leaveToolTiles)) return false;
        return true;
    }

    private void stackPanes() {
        if (findViewById(R.id.home_pane_ways_column) == null) { // Zorro: the same two panes in one row become one column
            if (findViewById(R.id.home_pane_row) instanceof android.widget.LinearLayout row) {
                row.setOrientation(android.widget.LinearLayout.VERTICAL);
                for (int i = 0; i < row.getChildCount(); i++) {
                    final var params = (android.widget.LinearLayout.LayoutParams) row.getChildAt(i).getLayoutParams();
                    params.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
                    params.weight = 0;
                    params.setMarginEnd(0);
                    row.getChildAt(i).setLayoutParams(params);
                }
            }
            return;
        }
        final var clean = (android.view.ViewGroup) findViewById(R.id.home_pane_clean_column);
        final var ways = (android.view.ViewGroup) findViewById(R.id.home_pane_ways_column);
        final var waysScroller = findViewById(R.id.home_pane_ways);
        if (clean == null || ways == null || waysScroller == null) return;
        final var focused = ways.findFocus();
        ((android.view.ViewGroup) ways.getParent()).removeView(ways);
        clean.setPadding(clean.getPaddingLeft(), clean.getPaddingTop(), clean.getPaddingRight(), 0); // the moved column brings its own bottom padding
        clean.addView(ways, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        waysScroller.setVisibility(android.view.View.GONE);
        findViewById(R.id.home_pane_gap).setVisibility(android.view.View.GONE);
        if (focused != null) focused.requestFocus();
    }

    private boolean toolsStacked;
    private java.util.List<android.widget.LinearLayout> toolRows = java.util.List.of();

    private static boolean toolWordsFit(final java.util.List<android.widget.LinearLayout> rows, final float share) {
        for (final var row : rows) for (int i = 0; i < row.getChildCount(); i++) {
            if (!(row.getChildAt(i) instanceof android.view.ViewGroup tile)) continue;
            for (int t = 0; t < tile.getChildCount(); t++) {
                if (!(tile.getChildAt(t) instanceof android.widget.TextView text)) continue;
                for (final var word : text.getText().toString().split("\\s+"))
                    if (text.getPaint().measureText(word) > share - tile.getPaddingStart() - tile.getPaddingEnd()) return false;
            }
        }
        return true;
    }

    private static void stackRows(final java.util.List<android.widget.LinearLayout> rows, final float density) {
        for (final var row : rows) {
            row.setOrientation(android.widget.LinearLayout.VERTICAL);
            for (int i = 0; i < row.getChildCount(); i++) {
                final var params = (android.widget.LinearLayout.LayoutParams) row.getChildAt(i).getLayoutParams();
                params.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
                params.height = android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
                params.weight = 0;
                params.setMarginStart(0);
                params.topMargin = i == 0 ? 0 : Math.round(12 * density);
                row.getChildAt(i).setLayoutParams(params);
            }
        }
    }

    private void click(int id, android.view.View.OnClickListener action) {
        // Clear and Zorro compose different screens; a control the active skin does not place is absent.
        final var view = findViewById(id);
        if (view != null) view.setOnClickListener(action);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!originalLanguage.equals(SharedPreferencesUtils.getAppLanguage(this))) {
            recreate();
        }
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }
}
