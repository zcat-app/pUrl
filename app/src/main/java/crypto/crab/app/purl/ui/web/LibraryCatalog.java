package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.OwnedLibraryClient.Item;

/** The kept catalog only filters and orders the facts already present in the Library. */
final class LibraryCatalog extends LinearLayout {
    static final class State {
        String query = "";
        boolean oldestFirst;
        int page;
    }

    private static final int PAGE_SIZE = 10;
    private final State state;
    private final List<Item> items;
    private final Function<Item, String> title;
    private final Function<Item, String> facts;
    private final ToIntFunction<Item> glyph;
    private final Consumer<Item> open;
    private final LinearLayout results;
    private final ScrollView viewport;
    private final TextView range;
    private final MaterialButton previous;
    private final MaterialButton next;

    LibraryCatalog(Context context, State state, List<Item> items, Function<Item, String> title,
                   Function<Item, String> facts, ToIntFunction<Item> glyph, Consumer<Item> open) {
        super(context);
        this.state = state;
        this.items = items;
        this.title = title;
        this.facts = facts;
        this.glyph = glyph;
        this.open = open;
        setOrientation(VERTICAL);
        final int inset = LibraryViews.dp(context, 12);
        final boolean compact = context.getResources().getConfiguration().screenHeightDp
                < (context.getResources().getConfiguration().fontScale >= 1.5f ? 650 : 460);
        viewport = new ScrollView(context);
        viewport.setFillViewport(false);
        final LinearLayout column;
        if (compact) {
            column = new LinearLayout(context);
            column.setOrientation(VERTICAL);
            viewport.addView(column);
            addView(viewport, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        } else column = this;
        final var header = new LinearLayout(context);
        header.setOrientation(VERTICAL);
        header.setPaddingRelative(inset, 0, inset, inset);
        column.addView(header, LibraryViews.match(context, 0));
        final var search = new EditText(context);
        search.setId(R.id.library_catalog_search);
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setSingleLine(true);
        search.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(256)});
        search.setSaveEnabled(false);
        search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        search.setMinimumHeight(LibraryViews.dp(context, 48));
        search.setText(state.query);
        search.setPaddingRelative(inset, inset / 2, inset, inset / 2);
        search.setBackground(searchOutline(context));
        addLabel(header, R.string.library_catalog_search, search);

        final var sort = new Spinner(context);
        sort.setId(R.id.library_catalog_sort);
        sort.setMinimumHeight(LibraryViews.dp(context, 48));
        final var orders = new ArrayAdapter<String>(context, android.R.layout.simple_spinner_item, new String[]{
                context.getString(R.string.library_catalog_newest), context.getString(R.string.library_catalog_oldest)}) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                final var label = LibraryViews.line(context, getItem(position), 15, false, false);
                label.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                label.setPaddingRelative(inset, inset / 2, inset, inset / 2);
                label.setGravity(android.view.Gravity.CENTER_VERTICAL);
                label.setMinimumHeight(LibraryViews.dp(context, 48));
                return label;
            }

            @Override public View getDropDownView(int position, View recycled, ViewGroup parent) {
                return getView(position, recycled, parent);
            }
        };
        sort.setAdapter(orders);
        sort.setSelection(state.oldestFirst ? 1 : 0);
        final var sortFrame = new android.widget.FrameLayout(context);
        sortFrame.setBackground(searchOutline(context));
        sortFrame.addView(sort, new android.widget.FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        final var sortLabel = LibraryViews.line(context, context.getText(R.string.library_catalog_sort), 14, true, false);
        sortLabel.setLabelFor(sort.getId());
        header.addView(sortLabel);
        header.addView(sortFrame, LibraryViews.match(context, 0));
        results = new LinearLayout(context);
        results.setOrientation(VERTICAL);
        results.setPaddingRelative(inset, 0, inset, inset);
        if (compact) column.addView(results, LibraryViews.match(context, 0));
        else {
            viewport.addView(results);
            addView(viewport, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        }

        final var footer = new LinearLayout(context);
        footer.setOrientation(VERTICAL);
        footer.setPaddingRelative(inset, 0, inset, 0);
        column.addView(footer, LibraryViews.match(context, 0));
        range = LibraryViews.line(context, "", 14, false, true);
        range.setGravity(android.view.Gravity.CENTER);
        range.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        footer.addView(range);
        final var pager = new LinearLayout(context);
        previous = pageAction(R.string.library_catalog_previous, -1);
        next = pageAction(R.string.library_catalog_next, 1);
        pager.addView(previous, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        final var following = new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        following.setMarginStart(LibraryViews.dp(context, 8));
        pager.addView(next, following);
        footer.addView(pager, LibraryViews.match(context, 4));

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                state.query = value.toString();
                state.page = 0;
                render();
            }
            @Override public void afterTextChanged(Editable value) { }
        });
        sort.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View child, int position, long id) {
                if (state.oldestFirst == (position == 1)) return;
                state.oldestFirst = position == 1;
                state.page = 0;
                render();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        render();
    }

    private static android.graphics.drawable.Drawable searchOutline(Context context) {
        final boolean zorro = LibraryViews.zorro(context);
        final var states = new android.graphics.drawable.StateListDrawable();
        for (boolean focused : new boolean[]{true, false}) {
            final var shape = new android.graphics.drawable.GradientDrawable();
            shape.setColor(context.getColor(zorro ? R.color.e_surface_alt : R.color.b_surface));
            shape.setCornerRadius(LibraryViews.dp(context, zorro ? 4 : 8));
            shape.setStroke(LibraryViews.dp(context, focused ? 2 : 1),
                    focused ? crypto.crab.app.purl.utils.AppearanceResources.color(context, R.attr.purlLink)
                            : context.getColor(zorro ? R.color.e_outline : R.color.b_outline));
            states.addState(focused ? new int[]{android.R.attr.state_focused} : new int[]{}, shape);
        }
        return states;
    }

    private void addLabel(LinearLayout body, int string, View control) {
        final var label = LibraryViews.line(getContext(), getContext().getText(string), 14, true, false);
        label.setLabelFor(control.getId());
        body.addView(label);
        body.addView(control, LibraryViews.match(getContext(), 0));
    }

    private MaterialButton pageAction(int label, int delta) {
        final var button = new MaterialButton(new android.view.ContextThemeWrapper(getContext(),
                LibraryViews.zorro(getContext()) ? R.style.E_ThemeOverlay_Btn_Outlined : R.style.B_ThemeOverlay_BtnOutlined));
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(LibraryViews.dp(getContext(), 48));
        final int padding=LibraryViews.dp(getContext(), 6);
        button.setPaddingRelative(padding, padding, padding, padding);
        button.setOnClickListener(view -> {
            state.page += delta;
            render();
            viewport.smoothScrollTo(0, results.getTop());
        });
        return button;
    }

    private void render() {
        final var context = getContext();
        final var locale = context.getResources().getConfiguration().getLocales().get(0);
        final var tokens = state.query.strip().toLowerCase(locale).split("\\s+");
        final var byId = Comparator.comparingLong(Item::id);
        final var matches = items.stream().filter(item -> {
            final String visible = (title.apply(item) + " " + facts.apply(item)).toLowerCase(locale);
            for (String token : tokens) if (!visible.contains(token)) return false;
            return true;
        }).sorted(state.oldestFirst ? byId : byId.reversed()).toList();
        final int last = Math.max(0, (matches.size() - 1) / PAGE_SIZE);
        state.page = Math.min(state.page, last);
        final int start = state.page * PAGE_SIZE;
        final int end = Math.min(start + PAGE_SIZE, matches.size());
        results.removeAllViews();
        final boolean zorro = LibraryViews.zorro(context);
        for (int index = start; index < end; index++) {
            final Item item = matches.get(index);
            final Runnable select = () -> { if (isAttachedToWindow()) open.accept(item); };
            if (zorro && index > start) {
                final var divider = new View(context);
                divider.setBackgroundResource(R.drawable.e_bg_divider);
                divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                results.addView(divider, new LayoutParams(LayoutParams.MATCH_PARENT, LibraryViews.dp(context, 1)));
            }
            final var row = zorro
                    ? LibraryViews.groupedRow(context, glyph.applyAsInt(item), title.apply(item), facts.apply(item), true, select)
                    : LibraryViews.itemRow(context, glyph.applyAsInt(item), title.apply(item), facts.apply(item), select);
            row.setId(R.id.library_item);
            row.setTag(item.id());
            results.addView(row);
        }
        if (matches.isEmpty()) results.addView(LibraryViews.line(context, context.getText(R.string.library_catalog_no_match), 15, false, true));
        range.setText(matches.isEmpty() ? "" : context.getString(R.string.library_catalog_range, start + 1, end, matches.size()));
        previous.setEnabled(state.page > 0);
        next.setEnabled(state.page < last);
    }
}
