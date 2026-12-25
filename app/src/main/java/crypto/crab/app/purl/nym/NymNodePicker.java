package crypto.crab.app.purl.nym;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.text.LineBreaker;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.text.style.RelativeSizeSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.OperationFailure;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** One picker for the saved default and the pending Start choice. It never starts a route. */
abstract class NymNodePicker extends Dialog {

    private final Activity owner;
    private final boolean zorro;
    private final View panel;
    private final ListView list;
    private final EditText search;
    private final TextView empty;
    private final TextView apply;
    private final NodeRows rows;
    private final View noticeRow;
    private final View failureIcon;
    private boolean directoryFailed;
    private final TextView notice;
    private String selected;

    NymNodePicker(Activity owner, int title, int hint, int noMatches, boolean session, String selected,
                  Supplier<List<Choice>> choices, Consumer<String> accept) {
        super(owner, android.R.style.Theme_Material_Light_NoActionBar);
        this.owner = owner;
        setOwnerActivity(owner);
        this.zorro = AppearanceActivity.isZorro(owner);
        this.selected = selected;
        final View pane = owner.getLayoutInflater().inflate(zorro ? R.layout.e_nym_exit_picker : R.layout.b_nym_exit_picker, null);
        setContentView(withSystemInsets(pane));
        panel = pane.findViewById(R.id.nym_picker_panel);
        list = pane.findViewById(R.id.nym_exit_list);
        installAdaptiveBodyScroll();
        search = pane.findViewById(R.id.nym_exit_search);
        empty = pane.findViewById(R.id.nym_exit_empty);
        empty.setText(noMatches);
        noticeRow = pane.findViewById(R.id.nym_picker_notice_row);
        failureIcon = pane.findViewById(R.id.nym_entry_failure_icon);
        notice = pane.findViewById(R.id.nym_picker_notice);
        notice.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (failureIcon.getVisibility() != View.VISIBLE) return;
            // Center on the first line of type, independent of wrapping and extra line spacing.
            final var metrics = notice.getPaint().getFontMetrics();
            final float center = notice.getBaseline() + (metrics.ascent + metrics.descent) / 2;
            failureIcon.setTranslationY(Math.max(0, center - failureIcon.getMeasuredHeight() / 2f));
        });
        search.setHint(hint);
        apply = pane.findViewById(R.id.nym_exit_apply);
        pane.setAccessibilityPaneTitle(owner.getText(title));
        ((TextView) pane.findViewById(R.id.nym_exit_title)).setText(title);
        ((TextView) pane.findViewById(R.id.nym_exit_scope)).setText(
                session ? R.string.nym_exit_session_scope : R.string.nym_exit_default_scope);
        apply.setText(session ? R.string.nym_exit_apply : R.string.save);
        pane.findViewById(R.id.nym_exit_back).setOnClickListener(view -> dismiss());

        rows = new NodeRows();
        rows.setChoices(choices.get());
        list.setAdapter(rows);
        list.setOnItemClickListener((parent, view, position, id) -> {
            final Row choice = rows.getItem(position);
            if (choice.heading()) return;
            this.selected = choice.identity();
            apply.setEnabled(true);
        });
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable text) { updateRows(); }
        });
        apply.setOnClickListener(view -> {
            final var current = choices.get();
            if (this.selected != null && current.stream().noneMatch(choice -> choice.identity().equals(this.selected))) {
                rows.setChoices(current);
                updateRows();
                return;
            }
            accept.accept(this.selected);
            dismiss();
        });
        updateRows();
    }

    private View withSystemInsets(View pane) {
        final var outer = new LinearLayout(owner);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(owner.getColor(zorro ? R.color.e_paper : R.color.b_bg));
        final var status = new View(owner);
        status.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        status.setBackgroundColor(owner.getColor(zorro ? R.color.e_header_band : R.color.b_bg));
        outer.addView(status, new LinearLayout.LayoutParams(-1, 0));
        outer.addView(pane, new LinearLayout.LayoutParams(-1, 0, 1));
        ViewCompat.setOnApplyWindowInsetsListener(outer, (view, insets) -> {
            final var edges = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(edges.left, 0, edges.right, edges.bottom);
            status.getLayoutParams().height = edges.top;
            status.requestLayout();
            return WindowInsetsCompat.CONSUMED;
        });
        return outer;
    }

    /** Keep the pinned list layout at ordinary heights, and scroll the body when short heights would collapse the list. */
    private void installAdaptiveBodyScroll() {
        final View listSlot = (View) panel.getParent();
        final LinearLayout body = (LinearLayout) listSlot.getParent();
        final ViewGroup host = (ViewGroup) body.getParent();
        final int index = host.indexOfChild(body);
        final ViewGroup.LayoutParams hostParams = body.getLayoutParams();
        host.removeViewAt(index);
        final var scroller = new BodyScrollView(owner, body, listSlot, list, dp(112));
        scroller.setFillViewport(true);
        scroller.addView(body, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        host.addView(scroller, index, hostParams);
    }

    private static final class BodyScrollView extends ScrollView {
        private final LinearLayout body;
        private final View listSlot;
        private final ListView list;
        private final int minListHeight;
        private float downY;
        private boolean touchInList;

        BodyScrollView(Context context, LinearLayout body, View listSlot, ListView list, int minListHeight) {
            super(context);
            this.body = body;
            this.listSlot = listSlot;
            this.list = list;
            this.minListHeight = minListHeight;
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final int heightMode = MeasureSpec.getMode(heightMeasureSpec);
            final int availH = MeasureSpec.getSize(heightMeasureSpec);
            final int availW = MeasureSpec.getSize(widthMeasureSpec);
            if (heightMode != MeasureSpec.UNSPECIFIED && availH > 0 && availW > 0) {
                final int innerW = Math.max(0, availW - getPaddingLeft() - getPaddingRight()
                        - body.getPaddingLeft() - body.getPaddingRight());
                final int childWSpec = MeasureSpec.makeMeasureSpec(innerW, MeasureSpec.EXACTLY);
                final int unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
                int chromeH = body.getPaddingTop() + body.getPaddingBottom();
                final var listLp = (LinearLayout.LayoutParams) listSlot.getLayoutParams();
                chromeH += listLp.topMargin + listLp.bottomMargin;
                for (int i = 0; i < body.getChildCount(); i++) {
                    final View child = body.getChildAt(i);
                    if (child == listSlot || child.getVisibility() == View.GONE) continue;
                    final var lp = (LinearLayout.LayoutParams) child.getLayoutParams();
                    final int w = Math.max(0, innerW - lp.leftMargin - lp.rightMargin);
                    child.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), unspecified);
                    chromeH += child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;
                }
                final int remaining = availH - chromeH;
                if (remaining >= minListHeight) {
                    listLp.height = 0;
                    listLp.weight = 1f;
                } else {
                    final int capH = Math.max(minListHeight, (availH * 3) / 5);
                    listSlot.measure(childWSpec, MeasureSpec.makeMeasureSpec(capH, MeasureSpec.AT_MOST));
                    final int desired = listSlot.getMeasuredHeight();
                    if (desired <= remaining) {
                        listLp.height = 0;
                        listLp.weight = 1f;
                    } else {
                        listLp.height = Math.max(desired, Math.min(minListHeight, capH));
                        listLp.weight = 0f;
                    }
                }
            }
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent ev) {
            if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downY = ev.getY();
                touchInList = isInsideList(ev);
                return super.onInterceptTouchEvent(ev);
            }
            if (touchInList && list.isShown() && ev.getActionMasked() == MotionEvent.ACTION_MOVE) {
                final float dy = ev.getY() - downY;
                if ((dy > 0 && list.canScrollVertically(-1)) || (dy < 0 && list.canScrollVertically(1))) {
                    return false;
                }
            }
            return super.onInterceptTouchEvent(ev);
        }

        private boolean isInsideList(MotionEvent ev) {
            if (!list.isShown() || list.getWidth() <= 0 || list.getHeight() <= 0) return false;
            final int[] selfPos = new int[2];
            final int[] listPos = new int[2];
            getLocationOnScreen(selfPos);
            list.getLocationOnScreen(listPos);
            final float sx = selfPos[0] + ev.getX();
            final float sy = selfPos[1] + ev.getY();
            return sx >= listPos[0] && sx <= listPos[0] + list.getWidth()
                    && sy >= listPos[1] && sy <= listPos[1] + list.getHeight();
        }
    }

    public void showForOwner() {
        final var window = Objects.requireNonNull(getWindow());
        final var ownerWindow = owner.getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        ScreenCapturePolicy.showDialog(this, owner);
        final var bars = window.getInsetsController();
        final var parentBars = ownerWindow.getInsetsController();
        if (bars != null && parentBars != null) {
            final int lightMask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            bars.setSystemBarsAppearance(parentBars.getSystemBarsAppearance(), lightMask);
        }
    }

    private void updateRows() {
        rows.filter(search.getText().toString().strip().toLowerCase(Locale.ROOT));
        list.clearChoices();
        final int checked = rows.positionOf(selected);
        if (checked >= 0) list.setItemChecked(checked, true);
        list.setSelection(0);
        final boolean noResults = rows.getCount() == 0;
        panel.setVisibility(noResults ? View.GONE : View.VISIBLE);
        empty.setVisibility(noResults && !directoryFailed ? View.VISIBLE : View.GONE);
        apply.setEnabled(checked >= 0);
    }

    record Label(String name, String identifier) {
        CharSequence rowText() {
            if (identifier.isEmpty()) return name;
            final var text = new SpannableString(name + "\n" + identifier);
            text.setSpan(new RelativeSizeSpan(.8f), name.length() + 1, text.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
            return text;
        }
    }

    record Choice(String identity, Label label, String country, String region, boolean unknownLocation) {}

    static String country(Context owner, Locale locale, String countryCode) {
        return countryCode == null ? owner.getString(R.string.nym_exit_unknown_location)
                : new Locale.Builder().setRegion(countryCode).build().getDisplayCountry(locale);
    }

    void replaceChoices(List<Choice> choices) {
        rows.setChoices(choices);
        updateRows();
    }

    private int dp(int value) {
        return Math.round(value * owner.getResources().getDisplayMetrics().density);
    }

    void notice(int message) {
        final boolean failed = message == R.string.nym_entry_load_failed;
        failureIcon.setVisibility(failed ? View.VISIBLE : View.GONE);
        directoryFailed = failed;
        empty.setVisibility(!failed && rows.getCount() == 0 ? View.VISIBLE : View.GONE);
        notice.setBreakStrategy(failed ? LineBreaker.BREAK_STRATEGY_BALANCED : LineBreaker.BREAK_STRATEGY_HIGH_QUALITY);
        if (failed) {
            OperationFailure.surface(owner, zorro, noticeRow, notice);
            noticeRow.setPadding(dp(12), dp(10), dp(12), dp(10));
            notice.setText(OperationFailure.copy(owner, zorro, owner.getString(message,
                    owner.getString(R.string.back).trim(), owner.getString(R.string.nym_mixnet_entry))));
        } else {
            noticeRow.setBackground(null);
            noticeRow.setBackgroundTintList(null);
            noticeRow.setPadding(0, 0, 0, 0);
            notice.setTextColor(owner.getColor(zorro ? R.color.e_ink_soft : R.color.b_on_surface_variant));
            if (message != 0) notice.setText(message);
        }
        notice.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        noticeRow.setVisibility(notice.getVisibility());
    }

    private record Row(CharSequence label, String identity, boolean heading, boolean striped) {}

    private final class NodeRows extends BaseAdapter {
        private final List<Row> items = new ArrayList<>();
        private final Locale locale = owner.getResources().getConfiguration().getLocales().get(0);
        private List<Choice> choices = List.of();

        void setChoices(List<Choice> available) {
            final Collator collator = Collator.getInstance(locale);
            choices = available.stream()
                    .sorted(Comparator.comparing(Choice::unknownLocation)
                            .thenComparing(Choice::country, collator)
                            .thenComparing(Choice::region, collator)
                            .thenComparing(choice -> choice.label().name(), collator)
                            .thenComparing(Choice::identity))
                    .toList();
        }

        void filter(String query) {
            items.clear();
            final String automatic = owner.getString(R.string.nym_exit_automatic);
            if (matches(automatic, query)) items.add(new Row(automatic, null, false, false));
            String country = null;
            boolean striped = true;
            for (var choice : choices) {
                if (!matches(choice.label().name(), query) && !matches(choice.label().identifier(), query)
                        && !matches(choice.country(), query) && !matches(choice.region(), query)) continue;
                if (!choice.country().equals(country)) {
                    country = choice.country();
                    striped = true;
                    items.add(new Row(country, null, true, false));
                }
                items.add(new Row(choice.label().rowText(), choice.identity(), false, striped));
                striped = !striped;
            }
            notifyDataSetChanged();
        }

        private boolean matches(String value, String query) {
            return value.toLowerCase(Locale.ROOT).contains(query);
        }

        int positionOf(String requester) {
            for (int position = 0; position < items.size(); position++) {
                final Row row = items.get(position);
                if (!row.heading() && Objects.equals(row.identity(), requester)) return position;
            }
            return -1;
        }

        @Override public int getCount() { return items.size(); }
        @Override public Row getItem(int position) { return items.get(position); }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int position) { return !getItem(position).heading(); }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int position) { return isEnabled(position) ? 0 : 1; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            final Row item = getItem(position);
            final int ink = owner.getColor(zorro ? R.color.e_ink : R.color.b_on_bg);
            if (item.heading()) {
                final TextView heading = recycled instanceof TextView old ? old : new TextView(owner);
                heading.setText(item.label());
                heading.setTextColor(ink);
                heading.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                heading.setTextSize(16);
                heading.setPaddingRelative(0, dp(9), dp(8), dp(5));
                heading.setAccessibilityHeading(true);
                return heading;
            }
            final CheckedTextView option = recycled instanceof CheckedTextView old ? old
                    : (CheckedTextView) owner.getLayoutInflater().inflate(android.R.layout.simple_list_item_single_choice, parent, false);
            option.getLayoutParams().height = ViewGroup.LayoutParams.WRAP_CONTENT;
            option.setText(item.label());
            option.setTextColor(ink);
            option.setTextSize(17);
            option.setMinHeight(dp(52));
            option.setSingleLine(false);
            final boolean countryBreak = position + 1 < items.size() && items.get(position + 1).heading();
            int background = zorro ? R.drawable.e_bg_row_focus : 0;
            if (item.striped() && countryBreak) {
                background = zorro ? R.drawable.e_bg_nym_picker_stripe_break : R.drawable.b_bg_nym_picker_stripe_break;
            } else if (item.striped()) {
                background = zorro ? R.drawable.e_bg_nym_picker_stripe : R.drawable.b_bg_nym_picker_stripe;
            } else if (countryBreak) {
                background = zorro ? R.drawable.e_bg_nym_picker_row : R.drawable.b_bg_nym_picker_row;
            }
            option.setBackgroundResource(background);
            option.setPaddingRelative(dp(item.identity() == null ? 0 : 12), dp(6), dp(8), dp(6));
            option.setCheckMarkTintList(owner.getColorStateList(zorro ? R.color.e_control_tint : R.color.b_radio_tint));
            return option;
        }
    }
}
