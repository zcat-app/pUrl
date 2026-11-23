package crypto.crab.app.purl.ui.web;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;

/** Owns a single Nym console's layout, visible phase filter and in-place Find. */
final class NymConsoleUi implements AutoCloseable {
    private final WebActivity activity;
    private final Dialog dialog;
    private final List<WebConsoleItem> rows;
    private final boolean zorro;
    private final RecyclerView log;
    private final LinearLayoutManager layout;
    private final WebConsoleRecycleAdapter adapter;
    private final LinearLayout search;
    private final EditText query;
    private final Spinner phase;
    private final TextView count, partial, empty;
    private final Button copy;
    private final ImageButton previous, next, expand;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        final var thread = new Thread(task, "purl-console-find");
        thread.setDaemon(true);
        return thread;
    });
    private final Runnable enqueue = this::enqueue;
    private ConsoleFindIndex.Result matches = ConsoleFindIndex.Result.EMPTY;
    private WebConsoleItem.Phase activePhase;
    private Future<?> scan;
    private int generation, selected = -1;
    private boolean full, closed, rowsDirty;

    NymConsoleUi(WebActivity activity, Dialog dialog) {
        this.activity = activity;
        this.dialog = dialog;
        rows = activity.consoleRows(null);
        zorro = AppearanceActivity.isZorro(activity);

        final var surface = column();
        surface.setPadding(dp(2), dp(2), dp(2), dp(8));
        surface.setBackground(face(color(R.color.b_surface_low, R.color.e_paper)));
        final var header = horizontal();
        header.setPaddingRelative(dp(10), dp(4), dp(10), dp(5));
        final var heading = label(18);
        if (zorro) {
            header.setBackgroundColor(activity.getColor(R.color.e_header_band));
            heading.setTextColor(activity.getColor(R.color.e_on_header_band));
        }
        heading.setText(R.string.viewer_console_log);
        heading.setTypeface(zorro ? Typeface.SERIF : Typeface.DEFAULT, zorro ? Typeface.BOLD_ITALIC : Typeface.BOLD);
        heading.setAccessibilityHeading(true);
        header.addView(heading, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        final var find = icon(R.id.nym_console_find, R.string.nym_viewer_find_log, R.drawable.b_ic_search, R.drawable.e_ic_search);
        expand = icon(R.id.nym_console_expand, R.string.nym_viewer_console_fullscreen,
                R.drawable.nym_ic_fullscreen, R.drawable.nym_ic_fullscreen);
        final var close = icon(R.id.close, R.string.close, R.drawable.b_ic_close, R.drawable.e_ic_close);
        header.addView(find, hitBox());
        header.addView(expand, hitBox());
        header.addView(close, hitBox());
        surface.addView(header);

        search = column();
        search.setVisibility(GONE);
        final var first = horizontal();
        query = new EditText(activity);
        query.setId(R.id.nym_console_query);
        query.setSingleLine(true);
        query.setHint(R.string.nym_viewer_find_log);
        query.setContentDescription(activity.getText(R.string.nym_viewer_find_log));
        query.setTextColor(ink());
        query.setHintTextColor(color(R.color.b_on_surface_variant, R.color.e_ink_soft));
        query.setTextSize(15);
        query.setMinHeight(dp(48));
        query.setPaddingRelative(dp(8), 0, dp(8), 0);
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        query.setBackground(face(color(R.color.b_surface, R.color.e_surface)));
        first.addView(query, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        previous = matchArrow(R.id.nym_console_previous, R.string.nym_viewer_previous_match, R.drawable.b_ic_arrow_up);
        next = matchArrow(R.id.nym_console_next, R.string.nym_viewer_next_match, R.drawable.b_ic_arrow_down);
        first.addView(previous, hitBox());
        first.addView(next, hitBox());
        search.addView(first);

        final var filters = horizontal();
        phase = new Spinner(activity, Spinner.MODE_DROPDOWN);
        phase.setId(R.id.nym_console_phase);
        phase.setMinimumHeight(dp(48));
        phase.setBackground(new InsetDrawable(face(color(R.color.b_surface, R.color.e_surface)), 0, dp(4), 0, dp(7)));
        phase.setPaddingRelative(0, 0, dp(26), 0);
        final var options = List.of(activity.getString(R.string.nym_viewer_phase_any),
                activity.getString(R.string.nym_viewer_phase_before_send), activity.getString(R.string.nym_viewer_phase_response));
        final var phases = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, options) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                final var item = (TextView) super.getView(position, convertView, parent);
                item.setTextSize(13);
                item.setTextColor(ink());
                item.setPaddingRelative(dp(8), 0, dp(4), 0);
                return item;
            }
        };
        phases.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        phase.setAdapter(phases);
        final var phaseField = new FrameLayout(activity);
        phaseField.addView(phase, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        final var phaseChevron = new ImageView(activity);
        phaseChevron.setImageResource(zorro ? R.drawable.e_ic_expand_more : R.drawable.b_ic_expand_more_s);
        phaseChevron.setImageTintList(android.content.res.ColorStateList.valueOf(ink()));
        phaseChevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final var chevronParams = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.END | Gravity.CENTER_VERTICAL);
        chevronParams.setMarginEnd(dp(5));
        phaseField.addView(phaseChevron, chevronParams);
        final var phaseParams = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
        phaseParams.setMarginEnd(dp(8));
        filters.addView(phaseField, phaseParams);
        count = label(13);
        count.setId(R.id.nym_console_matches);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        filters.addView(count);
        search.addView(filters);
        partial = label(13);
        partial.setText(R.string.nym_viewer_find_partial);
        partial.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        partial.setVisibility(GONE);
        search.addView(partial);
        search.setPaddingRelative(dp(10), dp(3), dp(10), 0);
        surface.addView(search);

        final var logFrame = new FrameLayout(activity);
        logFrame.setBackground(face(color(R.color.b_surface, R.color.e_surface)));
        logFrame.setPadding(dp(9), dp(3), dp(9), dp(3));
        log = new RecyclerView(activity);
        log.setId(R.id.dialog_console_log);
        layout = new LinearLayoutManager(activity);
        adapter = new WebConsoleRecycleAdapter(rows, true);
        log.setLayoutManager(layout);
        log.setAdapter(adapter);
        logFrame.addView(log, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));
        empty = label(15);
        empty.setId(R.id.console_empty);
        empty.setText(R.string.console_empty);
        empty.setPadding(dp(8), dp(8), dp(8), dp(8));
        logFrame.addView(empty);
        final var logParams = new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1);
        logParams.setMarginStart(dp(10));
        logParams.setMarginEnd(dp(10));
        surface.addView(logFrame, logParams);

        final var footer = horizontal();
        footer.setGravity(Gravity.END);
        footer.setPaddingRelative(dp(10), dp(4), dp(10), 0);
        copy = button(R.id.console_copy, R.string.nym_viewer_copy_log);
        footer.addView(copy, new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT));
        surface.addView(footer);
        dialog.setContentView(surface);
        final var window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);

        find.setOnClickListener(view -> {
            final boolean open = search.getVisibility() != VISIBLE;
            search.setVisibility(open ? VISIBLE : GONE);
            find.setSelected(open);
            if (open) query.requestFocus();
            else {
                final var ime = activity.getSystemService(android.view.inputmethod.InputMethodManager.class);
                if (ime != null) ime.hideSoftInputFromWindow(query.getWindowToken(), 0);
                find.requestFocus();
            }
            changed(false);
        });
        expand.setOnClickListener(view -> { full = !full; resize(); });
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { changed(false); }
            @Override public void afterTextChanged(Editable text) { }
        });
        query.setOnEditorActionListener((view, action, event) -> {
            if (action == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                    || event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER) {
                if (event == null || event.getAction() == android.view.KeyEvent.ACTION_DOWN) navigate(event != null && event.isShiftPressed() ? -1 : 1);
                return true;
            }
            return false;
        });
        phase.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) { changed(false); }
            @Override public void onNothingSelected(AdapterView<?> parent) { changed(false); }
        });
        previous.setOnClickListener(view -> navigate(-1));
        next.setOnClickListener(view -> navigate(1));
        buttons(null);
    }

    WebConsoleRecycleAdapter adapter() { return adapter; }

    void resize() {
        final var dim = activity.getResources().getDisplayMetrics();
        final int width = full ? MATCH_PARENT : Math.min(dim.widthPixels - dp(20), dp(560));
        final int height = full ? MATCH_PARENT : Math.round(dim.heightPixels * .77f);
        dialog.getWindow().setLayout(width, height);
        final int expandLabel = full ? R.string.nym_viewer_console_shrink : R.string.nym_viewer_console_fullscreen;
        expand.setImageResource(full ? R.drawable.nym_ic_shrink : R.drawable.nym_ic_fullscreen);
        expand.setContentDescription(activity.getText(expandLabel));
        expand.setTooltipText(expand.getContentDescription());
        expand.setSelected(full);
    }

    private void changed(boolean rowsReplaced) {
        if (closed) return;
        generation++;
        main.removeCallbacks(enqueue);
        if (scan != null) scan.cancel(true);
        scan = null;
        rowsDirty = false;
        final boolean hadMatches = !matches.hits().isEmpty();
        matches = ConsoleFindIndex.Result.EMPTY;
        selected = -1;
        final var phaseChoice = search.getVisibility() == VISIBLE ? switch (phase.getSelectedItemPosition()) {
            case 1 -> WebConsoleItem.Phase.BEFORE_SEND;
            case 2 -> WebConsoleItem.Phase.RESPONSE;
            default -> null;
        } : null;
        final boolean filterChanged = activePhase != phaseChoice;
        if (filterChanged || rowsReplaced) {
            activePhase = phaseChoice;
            adapter.showRows(activity.consoleRows(activePhase));
            syncVisibleRows();
            if (filterChanged && adapter.getItemCount() != 0) layout.scrollToPositionWithOffset(0, 0);
        } else if (hadMatches) adapter.showMatches(matches, selected);
        buttons(null);
        scheduleScan();
    }

    void rowsChanged(boolean appended, WebConsoleItem.Phase appendedPhase) {
        if (closed) return;
        if (!appended) {
            changed(true);
            return;
        }
        syncVisibleRows();
        if (activePhase != null && activePhase != appendedPhase) return;
        adapter.notifyDataSetChanged();
        rowsDirty = true;
        if (count.length() > 0) buttons(null);
        scheduleScan();
    }

    private void syncVisibleRows() {
        final var displayed = adapter.displayedRows();
        if (displayed.isEmpty()) empty.setText(rows.isEmpty() ? R.string.console_empty : R.string.nym_viewer_phase_empty);
        empty.setVisibility(displayed.isEmpty() ? VISIBLE : GONE);
        ConsoleCopy.refresh(copy, displayed);
    }

    private void scheduleScan() {
        if (scan == null && !main.hasCallbacks(enqueue) && search.getVisibility() == VISIBLE
                && (activePhase != null || query.length() > ConsoleFindIndex.MAX_QUERY_UNITS
                    || !query.getText().toString().isBlank()))
            main.postDelayed(enqueue, 90);
    }

    private void enqueue() {
        rowsDirty = false;
        final int owner = generation;
        if (query.length() > ConsoleFindIndex.MAX_QUERY_UNITS) {
            buttons(null);
            partial.setText(activity.getString(R.string.nym_viewer_find_query_limit, ConsoleFindIndex.MAX_QUERY_UNITS));
            partial.setVisibility(VISIBLE);
            return;
        }
        final String text = query.getText().toString();
        final var source = ConsoleFindIndex.snapshot(adapter.displayedRows(), !text.isBlank());
        final var filter = activePhase;
        scan = worker.submit(() -> {
            try {
                final var result = ConsoleFindIndex.search(source, text, filter);
                main.post(() -> {
                    if (closed || generation != owner) return;
                    scan = null;
                    if (rowsDirty) {
                        scheduleScan();
                        return;
                    }
                    final var hit = currentHit();
                    selected = hit == null ? -1 : result.positionOf(hit);
                    matches = result;
                    partial.setText(R.string.nym_viewer_find_partial);
                    adapter.showMatches(result, selected);
                    final int total = result.hits().size();
                    buttons(total == 0 && !result.partial() ? activity.getString(R.string.nym_viewer_matches_empty)
                            : selected >= 0 ? activity.getString(R.string.nym_viewer_match_position, selected + 1, total)
                            : activity.getString(R.string.nym_viewer_matches_count, total));
                });
            } catch (InterruptedException cancelled) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private ConsoleFindIndex.Hit currentHit() {
        return selected < 0 ? null : matches.hits().get(selected);
    }

    private void navigate(int direction) {
        if (!next.isEnabled()) return;
        final int total = matches.hits().size();
        selected = selected < 0 ? (direction > 0 ? 0 : total - 1) : Math.floorMod(selected + direction, total);
        final var hit = matches.hits().get(selected);
        adapter.showMatches(matches, selected);
        buttons(activity.getString(R.string.nym_viewer_match_position, selected + 1, total));
        layout.scrollToPositionWithOffset(hit.row(), 0);
        log.postOnAnimation(() -> {
            if (closed || currentHit() != hit || hit.start() < 0) return;
            if (log.findViewHolderForAdapterPosition(hit.row()) instanceof WebConsoleRecycleAdapter.ConsoleLogViewHolder row) {
                final var text = row.message.getLayout();
                if (text != null && hit.start() < row.message.length())
                    log.scrollBy(0, row.message.getTop() + text.getLineTop(text.getLineForOffset(hit.start())));
            }
        });
    }

    private void buttons(String status) {
        count.setText(status);
        partial.setVisibility(status != null && matches.partial() ? VISIBLE : GONE);
        final boolean some = status != null && !matches.hits().isEmpty();
        previous.setEnabled(some);
        next.setEnabled(some);
        previous.setAlpha(some ? 1f : .5f);
        next.setAlpha(some ? 1f : .5f);
    }

    @Override public void close() {
        closed = true;
        main.removeCallbacksAndMessages(null);
        worker.shutdownNow();
    }

    private LinearLayout column() {
        final var column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        return column;
    }

    private LinearLayout horizontal() {
        final var row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private TextView label(float size) {
        final var view = new TextView(activity);
        view.setTextColor(ink());
        view.setTextSize(size);
        return view;
    }

    private Button button(int id, int text) {
        final var button = new Button(activity);
        button.setId(id);
        button.setText(text);
        button.setContentDescription(activity.getText(text));
        button.setAllCaps(false);
        button.setTextColor(ink());
        button.setTextSize(13);
        button.setMinHeight(dp(48));
        button.setMinWidth(0);
        button.setPaddingRelative(dp(7), dp(3), dp(7), dp(3));
        button.setBackground(commandFace());
        button.setForeground(commandFocus());
        return button;
    }

    private ImageButton icon(int id, int label, int clear, int comic) {
        final var button = new ImageButton(activity);
        button.setId(id);
        button.setImageResource(zorro ? comic : clear);
        button.setImageTintList(android.content.res.ColorStateList.valueOf(ink()));
        button.setContentDescription(activity.getText(label));
        button.setTooltipText(button.getContentDescription());
        button.setBackground(commandFace());
        button.setForeground(commandFocus());
        if (zorro) button.setElevation(dp(2));
        return button;
    }

    private ImageButton matchArrow(int id, int label, int arrow) {
        final var button = icon(id, label, arrow, arrow);
        final int padding = dp(zorro ? 7 : 9);
        button.setPadding(padding, padding, padding, padding);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return button;
    }

    private StateListDrawable commandFace() {
        final var states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_selected}, face(color(R.color.b_primary_container, R.color.e_bubble_limit)));
        states.addState(new int[] {android.R.attr.state_pressed}, face(color(R.color.b_primary_container, R.color.e_bubble_limit)));
        states.addState(new int[0], face(color(R.color.b_surface, R.color.e_surface_alt)));
        return states;
    }

    private StateListDrawable commandFocus() {
        final var ring = new GradientDrawable();
        ring.setColor(android.graphics.Color.TRANSPARENT);
        ring.setCornerRadius(dp(zorro ? 3 : 7));
        ring.setStroke(dp(3), ink());
        final var states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_enabled, android.R.attr.state_focused},
                new InsetDrawable(ring, dp(3)));
        states.addState(new int[0], new ColorDrawable(android.graphics.Color.TRANSPARENT));
        return states;
    }

    private GradientDrawable face(int fill) {
        final var background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(zorro ? 6 : 10));
        background.setStroke(dp(zorro ? 2 : 1), color(R.color.b_outline, R.color.e_outline));
        return background;
    }

    private LinearLayout.LayoutParams hitBox() {
        final var params = new LinearLayout.LayoutParams(dp(48), dp(48));
        params.setMarginStart(dp(4));
        return params;
    }
    private int ink() { return color(R.color.b_on_bg, R.color.e_ink); }
    private int color(int clear, int comic) { return activity.getColor(zorro ? comic : clear); }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
}
