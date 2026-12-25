package crypto.crab.app.purl.ui;

import android.content.Context;
import android.os.Parcelable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RotateDrawable;
import android.widget.TextView;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.button.MaterialButton;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.i2p.I2pNamingCodec;
import crypto.crab.app.purl.utils.AppearanceResources;

/** The bounded, local address book projection. This view has no naming or routing authority. */
final class I2pNamesOverview extends LinearLayout {
    private final boolean zorro;
    private final boolean wide;
    private final Rows rows = new Rows();
    private final RecyclerView entries;
    private final LinearLayoutManager layout;
    private final SwipeRefreshLayout refresh;
    private final EditText search;
    private final LinearLayout header, trust, searchBar, listHeader, actions;
    private final FrameLayout lead, tail;
    private final TextView status, generation, empty;
    private final LinearLayout statusBlock;
    private final I2pNamesViews.ZorroMessage zorroStatus;
    private final MaterialButton add, firstAdd, setup, resume, trustToggle;
    private final Consumer<I2pNamingCodec.Entry> select;
    private final Runnable filterChanged;
    private I2pNamingCodec.Snapshot snapshot;
    private List<I2pNamingCodec.Entry> matching = List.of();
    private String selection;
    private boolean expanded;
    private Parcelable pendingPosition;

    I2pNamesOverview(Context context, boolean zorro, boolean wide, Runnable read, Consumer<View> startAdd,
                     Runnable startSetup, Runnable resumeDraft, Consumer<I2pNamingCodec.Entry> select,
                     Runnable filterChanged) {
        super(context);
        this.zorro = zorro;
        this.wide = wide;
        this.select = select;
        this.filterChanged = filterChanged;
        setOrientation(VERTICAL);
        final int gutter = dp(zorro ? 16 : 20);
        setPaddingRelative(gutter, dp(4), gutter, 0);

        searchBar = new LinearLayout(context);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        if (zorro) searchBar.setBackgroundResource(R.drawable.e_bg_names_row);
        else {
            var fieldBackground = I2pNamesViews.rounded(context, R.color.b_surface, 32);
            fieldBackground.setStroke(dp(1), context.getColor(R.color.b_on_surface_variant));
            searchBar.setBackground(fieldBackground);
        }
        searchBar.setPaddingRelative(dp(12), 0, dp(4), 0);
        var icon = new ImageView(context);
        icon.setImageResource(zorro ? R.drawable.e_ic_search : R.drawable.b_ic_search);
        icon.setColorFilter(AppearanceResources.color(context, R.attr.purlText));
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchBar.addView(icon, new LayoutParams(dp(24), dp(24)));
        search = new EditText(context);
        search.setId(R.id.i2p_names_search);
        search.setHint(R.string.i2p_names_search);
        search.setSingleLine(true);
        search.setMaxLines(1);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
        search.setSaveEnabled(false);
        search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(255)});
        search.setMinHeight(dp(48));
        search.setTextSize(16);
        search.setBackground(null);
        search.setPaddingRelative(dp(8), dp(6), dp(4), dp(6));
        search.setTextColor(AppearanceResources.color(context, R.attr.purlText));
        searchBar.addView(search, new LayoutParams(0, -2, 1));
        var clear = I2pNamesViews.button(context, zorro, R.string.i2p_names_clear_search, I2pNamesViews.Action.TEXT);
        clear.setIconResource(zorro ? R.drawable.e_ic_close : R.drawable.b_ic_close_s);
        clear.setText(null);
        clear.setContentDescription(context.getString(R.string.i2p_names_clear_search));
        clear.setMinWidth(dp(48));
        clear.setMinimumWidth(dp(48));
        clear.setVisibility(GONE);
        clear.setOnClickListener(v -> search.setText(""));
        searchBar.addView(clear, new LayoutParams(-2, -2));
        addView(searchBar, new LayoutParams(-1, -2));

        refresh = new SwipeRefreshLayout(context);
        refresh.setOnRefreshListener(read::run);
        refresh.setColorSchemeColors(AppearanceResources.color(context, R.attr.purlText));
        entries = new RecyclerView(context);
        entries.setId(R.id.i2p_names_entries);
        entries.setSaveEnabled(false);
        entries.setClipToPadding(false);
        entries.setPadding(0, dp(8), 0, dp(16));
        entries.setItemAnimator(null);
        layout = new LinearLayoutManager(context);
        entries.setLayoutManager(layout);
        entries.addItemDecoration(new AddressCard());
        refresh.addView(entries, new ViewGroup.LayoutParams(-1, -1));
        addView(refresh, new LayoutParams(-1, 0, 1));

        header = column();
        lead = new FrameLayout(context);
        tail = new FrameLayout(context);
        trust = column();
        final LinearLayout speech;
        if (zorro) {
            var guidance = new I2pNamesViews.ZorroMessage(context);
            guidance.setRole(I2pNamesViews.ZorroRole.TIP);
            guidance.body.setText(R.string.i2p_names_trust_lead);
            speech = guidance.bubble;
            trust.addView(guidance.row, new LayoutParams(-1, -2));
        } else {
            speech = column();
            speech.setPaddingRelative(dp(8), 0, dp(12), 0);
            speech.setBackground(I2pNamesViews.rounded(context, R.color.b_primary_soft, 24));
            trust.addView(speech, new LayoutParams(-1, -2));
        }
        trustToggle = I2pNamesViews.button(context, zorro, R.string.i2p_names_trust_lead, I2pNamesViews.Action.TEXT);
        trustToggle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        trustToggle.setIconGravity(MaterialButton.ICON_GRAVITY_END);
        var arrow = new RotateDrawable();
        arrow.setDrawable(AppCompatResources.getDrawable(context, zorro ? R.drawable.e_ic_expand_more : R.drawable.b_ic_expand_more));
        arrow.setFromDegrees(0);
        arrow.setToDegrees(180);
        trustToggle.setIcon(arrow);
        speech.addView(trustToggle, new LayoutParams(-1, -2));
        var explanation = I2pNamesViews.text(context, zorro, R.string.i2p_names_notice, false);
        explanation.setId(R.id.i2p_names_notice);
        if (zorro && context.getResources().getConfiguration().isNightModeActive()) {
            var ink = context.getColorStateList(R.color.e_speech_neutral_ink);
            trustToggle.setTextColor(ink);
            trustToggle.setIconTint(ink);
            explanation.setTextColor(ink);
        }
        speech.addView(explanation, new LayoutParams(-1, -2));
        trustToggle.setOnClickListener(v -> setTrustExpanded(!expanded));
        setTrustExpanded(false);
        header.addView(lead, new LayoutParams(-1, -2));

        if (zorro) {
            zorroStatus = new I2pNamesViews.ZorroMessage(context);
            statusBlock = zorroStatus.row;
            status = zorroStatus.body;
        } else {
            zorroStatus = null;
            statusBlock = column();
            status = I2pNamesViews.text(context, false, 0, false);
            statusBlock.addView(status, new LayoutParams(-1, -2));
        }
        status.setId(R.id.i2p_names_status);
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        append(header, statusBlock, 8);
        resume = I2pNamesViews.button(context, zorro, R.string.i2p_names_resume_draft, I2pNamesViews.Action.OUTLINE);
        resume.setId(R.id.i2p_names_resume_draft);
        resume.setOnClickListener(v -> resumeDraft.run());
        append(header, resume, 4);
        listHeader = column();
        if (zorro) listHeader.setPaddingRelative(dp(16), dp(8), dp(16), dp(4));
        else listHeader.setPadding(0, 0, 0, dp(8));
        append(header, listHeader, 8);
        var heading = I2pNamesViews.text(context, zorro, R.string.i2p_names_list, true);
        heading.setId(R.id.i2p_names_list_label);
        heading.setAccessibilityHeading(true);
        generation = I2pNamesViews.text(context, zorro, 0, false);
        generation.setId(R.id.i2p_names_generation);
        if (zorro && context.getResources().getConfiguration().fontScale < 1.5f) {
            var headingBand = new LinearLayout(context);
            headingBand.setGravity(Gravity.CENTER_VERTICAL);
            headingBand.addView(heading, new LayoutParams(0, -2, 1.3f));
            generation.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            headingBand.addView(generation, new LayoutParams(0, -2, 1));
            append(listHeader, headingBand, 0);
        } else {
            append(listHeader, heading, 0);
            if (zorro) append(listHeader, generation, 0);
        }
        add = I2pNamesViews.button(context, zorro, R.string.i2p_names_add_entry,
                zorro ? I2pNamesViews.Action.PRIMARY : I2pNamesViews.Action.TONAL);
        firstAdd = I2pNamesViews.button(context, zorro, R.string.i2p_names_add_entry, I2pNamesViews.Action.PRIMARY);
        for (var button : new MaterialButton[]{add, firstAdd}) {
            button.setIconResource(zorro ? R.drawable.e_ic_add : R.drawable.b_ic_add);
            button.setOnClickListener(startAdd::accept);
        }
        actions = new LinearLayout(context);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setOrientation(zorro ? VERTICAL : HORIZONTAL);
        if (!zorro) actions.addView(generation, new LayoutParams(0, -2, 1));
        actions.addView(add, new LayoutParams(zorro ? -1 : -2, -2));
        append(listHeader, actions, 6);
        append(listHeader, firstAdd, 6);
        setup = I2pNamesViews.button(context, zorro, R.string.i2p_names_setup, I2pNamesViews.Action.TONAL);
        setup.setId(R.id.i2p_names_setup_empty);
        setup.setOnClickListener(v -> startSetup.run());
        append(listHeader, setup, 6);
        empty = I2pNamesViews.text(context, zorro, R.string.i2p_names_none, false);
        empty.setId(R.id.i2p_names_list_empty);
        append(listHeader, empty, 6);

        I2pNamesButtons.remember(add);
        I2pNamesButtons.remember(setup);
        updateFilter();
        entries.setAdapter(rows);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                clear.setVisibility(s.length() > 0 ? VISIBLE : GONE);
                updateFilter();
                layout.scrollToPositionWithOffset(0, 0);
                filterChanged.run();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        search.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
            androidx.core.view.ViewCompat.getWindowInsetsController(search).hide(androidx.core.view.WindowInsetsCompat.Type.ime());
            return true;
        });
    }

    String query() { return search.getText().toString(); }
    boolean trustExpanded() { return expanded; }
    void returnToStart() { layout.scrollToPositionWithOffset(0, 0); }
    Parcelable listPosition() { return pendingPosition == null ? layout.onSaveInstanceState() : pendingPosition; }
    void restore(String query, boolean trustExpanded, Parcelable position) {
        search.setText(query);
        setTrustExpanded(trustExpanded);
        pendingPosition = position;
    }

    void show(I2pNamingCodec.Snapshot snapshot, String selection, int message, boolean available,
              boolean firstUse, boolean keptDraft, boolean canRefresh, boolean reading, DisabledActionStyle.Kind reason) {
        boolean selectionChanged = !java.util.Objects.equals(this.selection, selection);
        this.selection = selection;
        if (this.snapshot != snapshot) {
            this.snapshot = snapshot;
            updateFilter();
        } else if (selectionChanged && wide) {
            rows.notifyItemRangeChanged(1, matching.size());
        }
        if (snapshot != null && pendingPosition != null) {
            layout.onRestoreInstanceState(pendingPosition);
            pendingPosition = null;
        }
        showMessage(status, message);
        generation.setVisibility(snapshot == null ? INVISIBLE : VISIBLE);
        if (snapshot != null) generation.setText(getContext().getString(R.string.i2p_names_generation, snapshot.generation));
        searchBar.setVisibility(snapshot == null ? GONE : VISIBLE);
        trust.setVisibility(snapshot == null ? GONE : VISIBLE);
        actions.setVisibility(firstUse ? GONE : VISIBLE);
        firstAdd.setVisibility(firstUse ? VISIBLE : GONE);
        (firstUse ? add : firstAdd).setId(View.NO_ID);
        (firstUse ? firstAdd : add).setId(R.id.i2p_names_add_entry);
        add.setEnabled(available);
        I2pNamesButtons.state(add, zorro, available, reason);
        setup.setVisibility(firstUse ? VISIBLE : GONE);
        setup.setEnabled(firstUse);
        resume.setVisibility(keptDraft ? VISIBLE : GONE);
        // Swipe and the top menu use the Activity's same availability check and manual reread.
        refresh.setEnabled(canRefresh || reading);
        if (!reading && refresh.isRefreshing()) refresh.setRefreshing(false);
    }

    I2pNamingCodec.Entry visibleEntry(String name) {
        if (name != null) for (var entry : matching) if (entry.name.equals(name)) return entry;
        return null;
    }

    void restoreFocus(String name) {
        post(() -> {
            if (!isShown()) return;
            for (int i = 0; i < entries.getChildCount(); i++) {
                var row = entries.getChildAt(i);
                if (!(row.getTag() instanceof I2pNamingCodec.Entry entry) || !entry.name.equals(name)) continue;
                // Restore focus to this row even in touch mode. Ordinary rows still click on their first tap.
                if (row.isInTouchMode()) row.setFocusableInTouchMode(true);
                if (!row.requestFocus()) row.setFocusableInTouchMode(false);
                I2pNamesViews.focusAccessibility(row);
                return;
            }
            search.requestFocus();
        });
    }

    private void setTrustExpanded(boolean expanded) {
        this.expanded = expanded;
        trust.findViewById(R.id.i2p_names_notice).setVisibility(expanded ? VISIBLE : GONE);
        if (zorro) trustToggle.setText(expanded ? R.string.i2p_names_trust_less : R.string.i2p_names_trust_more);
        trustToggle.getIcon().setLevel(expanded ? 10000 : 0);
        trustToggle.setStateDescription(getContext().getString(expanded ? R.string.i2p_names_expanded : R.string.i2p_names_collapsed));
    }

    private void updateFilter() {
        final String filter = query().strip().toLowerCase(Locale.ROOT);
        final var all = snapshot == null ? List.<I2pNamingCodec.Entry>of() : snapshot.entries;
        matching = filter.isEmpty() ? all : all.stream()
                .filter(entry -> entry.name.contains(filter) || entry.standardB32.contains(filter)).toList();
        boolean searchActive = !filter.isEmpty();
        var destination = searchActive ? tail : lead;
        if (trust.getParent() != destination) {
            if (trust.getParent() instanceof ViewGroup parent) parent.removeView(trust);
            var params = new FrameLayout.LayoutParams(-1, -2);
            if (searchActive) params.topMargin = dp(12);
            destination.addView(trust, params);
        }
        empty.setVisibility(snapshot != null && matching.isEmpty() ? VISIBLE : GONE);
        empty.setText(searchActive ? R.string.i2p_names_no_results : R.string.i2p_names_empty_list);
        rows.notifyDataSetChanged();
    }

    private void showMessage(TextView view, int message) {
        statusBlock.setVisibility(message == 0 ? GONE : VISIBLE);
        if (message != 0) {
            String value = getContext().getString(message);
            if (value.contentEquals(view.getText())) return;
            view.setText(value);
            boolean good = message == R.string.i2p_names_saved || message == R.string.i2p_names_empty_saved;
            boolean info = message == R.string.i2p_names_never || message == R.string.i2p_names_loading || message == R.string.i2p_names_busy;
            if (zorroStatus != null) {
                var role = good ? I2pNamesViews.ZorroRole.DONE : info && message != R.string.i2p_names_busy
                        ? I2pNamesViews.ZorroRole.INFO : I2pNamesViews.ZorroRole.LIMIT;
                if (message == R.string.i2p_names_corrupt || message == R.string.i2p_names_ambiguous
                        || message == R.string.i2p_first_use_blocked || message == R.string.i2p_names_unavailable) role = I2pNamesViews.ZorroRole.ERROR;
                zorroStatus.setRole(role);
            } else {
                view.setBackground(I2pNamesViews.rounded(getContext(), info || good ? R.color.b_primary_soft : R.color.b_error_container, 12));
                view.setTextColor(getContext().getColor(info || good ? R.color.b_on_bg : R.color.b_on_error_container));
                view.setPaddingRelative(dp(12), dp(12), dp(12), dp(12));
                var glyph = AppCompatResources.getDrawable(getContext(), good ? R.drawable.b_ic_check : info ? R.drawable.b_ic_info : R.drawable.b_ic_warning);
                glyph.setTint(view.getCurrentTextColor());
                glyph.setBounds(0, 0, dp(20), dp(20));
                view.setCompoundDrawablesRelative(glyph, null, null, null);
                view.setCompoundDrawablePadding(dp(10));
            }
        }
    }

    private LinearLayout column() {
        var column = new LinearLayout(getContext());
        column.setOrientation(VERTICAL);
        return column;
    }

    private void append(LinearLayout parent, View view, int top) {
        var params = new LayoutParams(-1, -2);
        params.topMargin = dp(top);
        parent.addView(view, params);
    }

    private int dp(int value) { return I2pNamesViews.dp(getContext(), value); }

    /** One continuous list surface follows the laid-out rows without measuring offscreen mappings. */
    private final class AddressCard extends RecyclerView.ItemDecoration {
        private Drawable card;

        @Override public void onDraw(Canvas canvas, RecyclerView parent, RecyclerView.State state) {
            final int lastRow = matching.size();
            if (!zorro && lastRow == 0) return;
            int top = Integer.MAX_VALUE;
            int bottom = Integer.MIN_VALUE;
            int lastVisibleRow = 0;
            if (zorro && matchesHeaderParent(parent)) {
                View holder = (View) header.getParent();
                top = holder.getTop() + header.getTop() + listHeader.getTop();
                bottom = top + listHeader.getHeight() + (lastRow == 0 ? dp(8) : 0);
            }
            for (int i = 0; i < parent.getChildCount(); i++) {
                View child = parent.getChildAt(i);
                int position = parent.getChildAdapterPosition(child);
                if (position < 1 || position > lastRow) continue;
                if (position == 1 && top == Integer.MAX_VALUE)
                    top = child.getTop() - dp(6);
                else if (top == Integer.MAX_VALUE)
                    top = -dp(36);
                bottom = Math.max(bottom, child.getBottom() + dp(10));
                lastVisibleRow = Math.max(position, lastVisibleRow);
            }
            if (bottom <= top) return;
            if (lastVisibleRow < lastRow) bottom = Math.max(bottom, parent.getHeight() + dp(36));
            if (card == null) {
                if (zorro) card = AppCompatResources.getDrawable(getContext(), R.drawable.e_bg_panel);
                else {
                    var clearCard = I2pNamesViews.rounded(getContext(), R.color.b_surface, 18);
                    clearCard.setStroke(dp(1), getContext().getColor(R.color.b_outline_variant));
                    card = clearCard;
                }
            }
            card.setBounds(0, top, parent.getWidth(), bottom);
            card.draw(canvas);
        }

        private boolean matchesHeaderParent(RecyclerView parent) {
            return header.getParent() instanceof View holder && holder.getParent() == parent;
        }
    }

    private static final class RowHolder extends RecyclerView.ViewHolder {
        RowHolder(View view) { super(view); }
    }

    private final class Rows extends RecyclerView.Adapter<RowHolder> {
        @Override public int getItemCount() { return matching.size() + 2; }
        @Override public int getItemViewType(int position) {
            return position == 0 ? 0 : position == matching.size() + 1 ? 2 : 1;
        }

        @Override public RowHolder onCreateViewHolder(ViewGroup parent, int type) {
            if (type != 1) {
                var wrapper = new FrameLayout(getContext());
                wrapper.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
                return new RowHolder(wrapper);
            }
            var row = android.view.LayoutInflater.from(getContext()).inflate(
                    AppearanceActivity.skinLayout(getContext(), R.layout.i2p_names_entry_row), parent, false);
            var params = (RecyclerView.LayoutParams) row.getLayoutParams();
            params.topMargin = dp(6);
            params.setMarginStart(dp(zorro ? 16 : 8));
            params.setMarginEnd(dp(zorro ? 16 : 8));
            // In touch mode the row must open on the first tap; a focusable-in-touch-mode row consumes that tap taking input focus.
            row.setFocusable(true);
            row.setOnFocusChangeListener((view, focused) -> {
                if (!focused && view.isFocusableInTouchMode()) view.setFocusableInTouchMode(false);
            });
            row.setScreenReaderFocusable(true);
            row.setOnClickListener(v -> {
                if (v.getTag() instanceof I2pNamingCodec.Entry entry && visibleEntry(entry.name) == entry) select.accept(entry);
            });
            return new RowHolder(row);
        }

        @Override public void onBindViewHolder(RowHolder holder, int position) {
            var row = holder.itemView;
            final int type = getItemViewType(position);
            if (type != 1) {
                var content = type == 0 ? header : tail;
                if (content.getParent() != row) {
                    if (content.getParent() instanceof ViewGroup parent) parent.removeView(content);
                    ((FrameLayout) row).addView(content, new FrameLayout.LayoutParams(-1, -2));
                }
                return;
            }
            var params = (RecyclerView.LayoutParams) row.getLayoutParams();
            params.bottomMargin = position == matching.size() ? dp(12) : 0;
            var entry = matching.get(position - 1);
            boolean checked = wide && entry.name.equals(selection);
            row.setTag(entry);
            ((TextView) row.findViewById(R.id.i2p_names_row_name)).setText(I2pNameBreaks.text(entry.name));
            var detail = (TextView) row.findViewById(R.id.i2p_names_row_detail);
            detail.setText(zorro ? entry.provenance : I2pNameBreaks.text(entry.standardB32));
            detail.setVisibility(zorro && entry.provenance.isEmpty() ? GONE : VISIBLE);
            var radio = (RadioButton) row.findViewById(R.id.i2p_names_row_radio);
            if (radio != null) {
                radio.setVisibility(wide ? VISIBLE : GONE);
                radio.setChecked(checked);
            }
            var check = row.findViewById(R.id.i2p_names_row_pill);
            if (check != null) check.setVisibility(checked ? VISIBLE : GONE);
            row.findViewById(R.id.i2p_names_row_chevron).setVisibility(wide ? GONE : VISIBLE);
            row.setActivated(checked);
            row.setStateDescription(checked ? getContext().getString(R.string.appearance_selected) : null);
        }
    }
}
