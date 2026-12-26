package crypto.crab.app.purl.ui.addressbook;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.model.AddressBookException;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.ui.DisabledActionStyle;
import crypto.crab.app.purl.ui.PurlActivity;


public class AddressBookActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    private Context context;
    private int sortMode;
    private SavedSearch search;
    private UrlRecordDao.SearchRevision searchRevision;
    private android.app.Dialog savedChoice;
    private final SavedTopics topics = new SavedTopics();
    private RecyclerView addressRecyclerView;
    private TextView addressListInfo;
    private Set<String> selectedTopics;
    private ScrollPosition pendingScroll;
    private record ScrollPosition(String query, Set<String> topics, int sort, Parcelable position) { }
    private AddressRecycleAdapter addressAdapter;
    /** Wide Clear only: the record shown in the detail pane, by its stored URL. */
    private String selectedUrl;
    private static final String STATE_SELECTED_URL = "selected_url";
    private static final int MAX_SAVED_TOPIC_UNITS = 8192;
    /** Configuration changes retain large filters without sending the book through Binder.
     * Small filters also survive process loss. An oversized process-lost filter returns
     * to the original All default; it never restores a partial selection. */
    public static final class TopicSelection extends androidx.lifecycle.ViewModel {
        final Set<String> topics = new HashSet<>();
        boolean initialized;
        private ScrollPosition scroll;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        this.context = this;
        final TopicSelection selection = new androidx.lifecycle.ViewModelProvider(this).get(TopicSelection.class);
        this.selectedTopics = selection.topics;
        if (!selection.initialized) {
            selectedTopics.add(null);
            if (savedInstanceState != null && savedInstanceState.containsKey("saved.topics")) {
                final var restored = savedInstanceState.getStringArrayList("saved.topics");
                if (restored != null) { selectedTopics.clear(); selectedTopics.addAll(restored); }
            }
            if (savedInstanceState != null && savedInstanceState.containsKey("saved.scroll")) {
                selection.scroll = new ScrollPosition(savedInstanceState.getString("saved.scrollQuery"),
                        new HashSet<>(selectedTopics), savedInstanceState.getInt("saved.sort"),
                        savedInstanceState.getParcelable("saved.scroll"));
            }
            selection.initialized = true;
        }
        if (savedInstanceState != null) {
            selectedUrl = savedInstanceState.getString(STATE_SELECTED_URL);
            sortMode = savedInstanceState.getInt("saved.sort",0);
        }

        //EdgeToEdge.enable(this);
        crypto.crab.app.purl.ui.ResponsiveActivityLayout.readingPanes(this, R.layout.address_book_activity, R.layout.address_book_single_activity, R.id.address_list_pane, R.id.address_detail_pane, R.id.address_list);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });


        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });

        findViewById(R.id.add_address).setOnClickListener(v->{
            final var intent = new Intent(context, AddressBookDetailActivity.class);
            //intent.putExtra("url", resultUrl);
            startActivity(intent);
        });

        findViewById(R.id.saved_overflow).setOnClickListener(v -> showSavedMenu());
        findViewById(R.id.saved_topics).setOnClickListener(v -> showTopics());
        if(isZorro(this)){
            android.widget.LinearLayout bubble=findViewById(R.id.saved_error_bubble);android.widget.LinearLayout row=(android.widget.LinearLayout)bubble.getParent();boolean stacked=getResources().getConfiguration().fontScale>=1.6f;row.setOrientation(stacked?android.widget.LinearLayout.VERTICAL:android.widget.LinearLayout.HORIZONTAL);bubble.setLayoutParams(new android.widget.LinearLayout.LayoutParams(stacked?-1:0,-2,stacked?0:1));SavedUi.statusSpeech(bubble,stacked);
            android.widget.LinearLayout noMatch=findViewById(R.id.saved_no_match_bubble);android.widget.LinearLayout noMatchRow=(android.widget.LinearLayout)noMatch.getParent();noMatchRow.setOrientation(stacked?android.widget.LinearLayout.VERTICAL:android.widget.LinearLayout.HORIZONTAL);noMatch.setLayoutParams(new android.widget.LinearLayout.LayoutParams(stacked?-1:0,-2,stacked?0:1));SavedUi.speech(noMatch,stacked);
        }
        addressRecyclerView = findViewById(R.id.address_list);
        // Restore only the position matched to the actual query, topic selection and sort.
        addressRecyclerView.setSaveEnabled(false);
        // Local search over the already-loaded records; nothing is stored or sent.
        final android.widget.EditText query = findViewById(R.id.address_search);
        final View clear = findViewById(R.id.address_clear_search);
        final int originalEnd = query.getPaddingEnd();
        final int buttonSpace = clear.getLayoutParams().width
                + ((android.view.ViewGroup.MarginLayoutParams) clear.getLayoutParams()).getMarginEnd();
        clear.setOnClickListener(v -> query.getText().clear());
        query.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable text) {
                final boolean hasQuery = text.length() != 0;
                if (hasQuery != (clear.getVisibility() == View.VISIBLE)) {
                    clear.setVisibility(hasQuery ? View.VISIBLE : View.GONE);
                    query.setPaddingRelative(query.getPaddingStart(), query.getPaddingTop(),
                            hasQuery ? buttonSpace : originalEnd, query.getPaddingBottom());
                }
                searchChanged();
            }
        });
        final View.OnClickListener openTransfer = view -> startActivity(new Intent(this, BookmarkTransferActivity.class));
        findViewById(R.id.bookmark_transfer).setOnClickListener(openTransfer);
        // Empty-state shortcuts reuse the same commands as the bar (Add, transfer) and the Clean destination.
        bindIfPresent(R.id.address_empty_import, openTransfer);
        bindIfPresent(R.id.address_transfer_card, openTransfer);
        bindIfPresent(R.id.address_error_transfer, openTransfer); // approved: the entry stays available in a storage failure
        bindIfPresent(R.id.address_empty_add, view -> findViewById(R.id.add_address).performClick());
        bindIfPresent(R.id.address_empty_clean, view ->
                startActivity(new Intent(this, PurlActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)));
        // Try again re-reads the same read-only sources as a fresh resume; nothing is reset or replayed.
        final View.OnClickListener retry = view -> loadData();
        bindIfPresent(R.id.address_retry, retry);
        bindIfPresent(R.id.address_refresh, retry);
        addressListInfo = findViewById(R.id.address_list_info);


        //swipeRefreshLayout.setRefreshing(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (refreshLanguage()) return;
        final var selection = new androidx.lifecycle.ViewModelProvider(this).get(TopicSelection.class);
        pendingScroll = selection.scroll;
        selection.scroll = null;
        loadData();
        pendingScroll = null;
    }

    @Override
    protected void onSaveInstanceState(final Bundle outState) {
        super.onSaveInstanceState(outState);
        if (selectedUrl != null) outState.putString(STATE_SELECTED_URL, selectedUrl);
        outState.putInt("saved.sort",sortMode);
        final var savedTopics = new ArrayList<String>();
        if (selectedTopics.contains(null)) savedTopics.add(null); // All is one sentinel, not every stored topic.
        else {
            int units = 0;
            for (final String topic : selectedTopics) {
                units += topic.length() + 8; // Includes per-string Parcel overhead, including empty topics.
                if (units > MAX_SAVED_TOPIC_UNITS) { savedTopics.clear(); savedTopics.add(null); break; }
                savedTopics.add(topic);
            }
        }
        outState.putStringArrayList("saved.topics", savedTopics);
        final var scroll = new androidx.lifecycle.ViewModelProvider(this).get(TopicSelection.class).scroll;
        if (scroll != null && scroll.query().length() <= MAX_SAVED_TOPIC_UNITS
                && scroll.topics().equals(new HashSet<>(savedTopics))) {
            outState.putParcelable("saved.scroll", scroll.position());
            outState.putString("saved.scrollQuery", scroll.query());
        }
    }

    @Override
    protected void onPause() {
        if (savedChoice != null) { savedChoice.dismiss(); savedChoice=null; }
        if (addressAdapter != null) addressAdapter.dismissMenu();
        super.onPause();
        final var manager = addressRecyclerView.getLayoutManager();
        final var selection = new androidx.lifecycle.ViewModelProvider(this).get(TopicSelection.class);
        selection.scroll = manager == null || addressRecyclerView.getVisibility() != VISIBLE ? null
                : new ScrollPosition(currentQuery(), selectedFilter(), sortMode, manager.onSaveInstanceState());
    }

    private Set<String> selectedFilter() {
        return selectedTopics.contains(null) ? java.util.Collections.singleton(null) : new HashSet<>(selectedTopics);
    }

    private String currentQuery() {
        return ((android.widget.EditText) findViewById(R.id.address_search)).getText().toString()
                .trim().toLowerCase(java.util.Locale.ROOT);
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

    private void loadData () {
        if (isSafeContext(context)) {
            try {
                // Stamp before either read. A concurrent import invalidates the entire pair.
                searchRevision = new UrlRecordDao.SearchRevision();
                loadTopics();
                reloadUrlRecords();
            } catch (AddressBookException failure) {
                showStorageFailure();
            }
        }
    }

    private void loadTopics(Void unused) {
        if (isSafeContext(context)) {
            loadData();
        }
    }

    private void loadTopics() {
        topics.refresh(readTopics(), selectedTopics);
        updateTopicsLabel();
    }

    private void searchChanged() {
        if (!isSafeContext(context)) return;
        try {
            if (search == null || searchRevision == null || !searchRevision.isCurrent()) {
                loadData();
            } else {
                displayResults();
            }
        } catch (AddressBookException failure) {
            showStorageFailure();
        }
    }

    private void reloadUrlRecords() {
        if (!isSafeContext(context)) return;
        try {
            final var records = readRecords(topics.query(selectedTopics));
            search = new SavedSearch(records == null ? List.of() : records, sortMode,
                    getResources().getConfiguration().getLocales().get(0));
            displayResults();
        } catch (AddressBookException failure) {
            showStorageFailure();
        }
    }

    private void displayResults() {
        final var query = currentQuery();
        final var addressList = search.results(query);
        if (addressList.isEmpty()) {
            // A truly empty book (no search, All topics) is the designed empty state; a filter with no match is not "empty".
            showEmpty(query.isEmpty() && selectedTopics.contains(null));
        } else {
            showAvailable();
            final var layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
            addressRecyclerView.setLayoutManager(layoutManager);
            final var adapter = new AddressRecycleAdapter(context, addressList, sortMode, this::loadTopics);
            addressAdapter = adapter;
            if (findViewById(R.id.address_detail_pane) != null) { // wide Clear: cards select, the pane acts on the selection
                adapter.enableSelection(selectedUrl, this::showDetail);
                showDetail(adapter.resolveSelection());
            }
            addressRecyclerView.setAdapter(adapter);
            adapter.notifyDataSetChanged();

            if (pendingScroll != null && pendingScroll.sort() == sortMode
                    && pendingScroll.query().equals(query) && pendingScroll.topics().equals(selectedFilter())) {
                layoutManager.onRestoreInstanceState(pendingScroll.position());
            }
            addressRecyclerView.setVisibility(VISIBLE);
        }
    }

    private void showSavedMenu() {
        savedChoice=SavedUi.sheet(this,R.string.saved_ui_menu,(body,dialog)-> {
            int[] labels={R.string.saved_ui_home,R.string.saved_ui_add,R.string.saved_ui_transfer,R.string.saved_ui_sort,R.string.saved_ui_settings};
            int[] icons={R.drawable.b_ic_home,R.drawable.b_ic_add,R.drawable.b_ic_import_export,R.drawable.b_ic_sort,R.drawable.b_ic_settings};
            int[] portraits={R.drawable.e_saved_home_menu,R.drawable.e_saved_add_menu,R.drawable.e_saved_import_menu,R.drawable.e_saved_sort_az_menu,R.drawable.e_saved_settings_menu};
            Runnable[] commands={()->startActivity(new Intent(this,crypto.crab.app.purl.ui.MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)),()->findViewById(R.id.add_address).performClick(),()->findViewById(R.id.bookmark_transfer).performClick(),this::showSort,()->startActivity(new Intent(this,crypto.crab.app.purl.ui.SettingsActivity.class))};
            for(int i=0;i<labels.length;i++){final int index=i;var row=SavedUi.choice(this,labels[i],labels[i],icons[i],portraits[i],()->{dialog.dismiss();commands[index].run();});
                if(i==1&&!findViewById(R.id.add_address).isEnabled())SavedUi.disableChoice(row,R.string.address_book_unavailable);body.addView(row);}
        });
    }
    private void showSort() {
        savedChoice=SavedUi.sheet(this,R.string.saved_ui_sort,(body,dialog)->{
            int[] labels={R.string.saved_ui_sort_topics,R.string.saved_ui_sort_az,R.string.saved_ui_sort_za,R.string.saved_ui_sort_new,R.string.saved_ui_sort_old};
            int[] portraits={R.drawable.e_saved_topics_menu,R.drawable.e_saved_sort_az_menu,R.drawable.e_saved_sort_za_menu,R.drawable.e_saved_newest_menu,R.drawable.e_saved_oldest_menu};
            for(int i=0;i<labels.length;i++){final int index=i;var row=SavedUi.choice(this,labels[i],labels[i],R.drawable.b_ic_sort,portraits[i],()->{sortMode=index;dialog.dismiss();reloadUrlRecords();});if(i==sortMode){var check=SavedUi.art(this,isZorro(this)?R.drawable.e_ic_check:R.drawable.b_ic_check,24);check.setImageTintList(android.content.res.ColorStateList.valueOf(SavedUi.color(this,R.attr.purlText)));row.addView(check);}
                row.setSelected(i==sortMode);row.setStateDescription(i==sortMode?getString(R.string.appearance_selected):null);body.addView(row);}
        });
    }
    private String topicLabel(String topic) {
        return topic == null ? getString(R.string.saved_ui_all)
                : topic.isEmpty() ? getString(R.string.ux_saved_no_topic) : MetadataEditText.preview(topic, 60);
    }

    private void updateTopicsLabel() {
        final var choices = topics.choices(selectedTopics);
        setVisible(R.id.topic_layout, !choices.isEmpty());
        final String selected = selectedTopics.contains(null) ? topicLabel(null)
                : selectedTopics.isEmpty() ? getString(R.string.saved_ui_none_selected)
                : choices.stream().filter(selectedTopics::contains).map(this::topicLabel)
                        .collect(java.util.stream.Collectors.joining(", "));
        ((TextView)findViewById(R.id.saved_topics)).setText(getString(R.string.saved_ui_topics)+": "+selected);
    }

    private void showTopics() {
        savedChoice = SavedUi.dropdown(this, findViewById(R.id.saved_topics), R.string.saved_ui_topics, true, (body, dialog) -> {
            final var displayed = topics.choices(selectedTopics);
            final List<android.widget.CheckBox> choices = new ArrayList<>();
            for (final String topic : displayed) {
                final var box = new android.widget.CheckBox(this);
                box.setText(topicLabel(topic));
                box.setTextColor(SavedUi.color(this, R.attr.purlText));
                box.setTextSize(16);
                box.setMinHeight(SavedUi.dp(this,52));
                box.setChecked(selectedTopics.contains(topic));
                body.addView(box, new android.widget.LinearLayout.LayoutParams(-1,-2));
                choices.add(box);
                box.setOnClickListener(v -> {
                    topics.choose(selectedTopics, topic, box.isChecked());
                    final var remaining = new HashSet<>(topics.choices(selectedTopics));
                    for (int j = 0; j < choices.size(); j++) {
                        choices.get(j).setChecked(selectedTopics.contains(displayed.get(j)));
                        choices.get(j).setVisibility(remaining.contains(displayed.get(j)) ? VISIBLE : GONE);
                    }
                    if (remaining.isEmpty()) dialog.dismiss();
                    updateTopicsLabel();
                    reloadUrlRecords();
                });
            }
        });
    }

    /** Storage reads. Package-private only so excluded host tests can place synthetic detached data behind the real screen binding. */
    List<String> readTopics() {
        return UrlRecordDao.findAllTopics();
    }

    List<UrlRecord> readRecords(final Set<String> topics) {
        return UrlRecordDao.findAllByTopics(topics);
    }

    private void bindIfPresent(final int id, final View.OnClickListener listener) {
        final View view = findViewById(id);
        if (view != null) view.setOnClickListener(listener);
    }

    private void setVisible(final int id, final boolean visible) {
        final View view = findViewById(id);
        final int visibility = visible ? VISIBLE : GONE;
        if (view != null && view.getVisibility() != visibility) view.setVisibility(visibility);
    }

    /**
     * Add is enabled and visible exactly while the address book is readable (during failure the locked Add row explains it).
     * The transfer entry is never touched: Import and Export both depend on the same storage, but the transfer screen owns that
     * failure and reports it itself, so its availability stays what it was before this presentation.
     */
    private void setBookCommands(final boolean available) {
        final View add = findViewById(R.id.add_address);
        add.setEnabled(available);
        add.setVisibility(available ? VISIBLE : GONE);
        setVisible(R.id.address_refresh, !available);
    }

    private void showAvailable() {
        showReadableBook();
        setVisible(R.id.saved_no_match_card, false);
    }

    /** Common readable state, without briefly retiring an already visible no-match status. */
    private void showReadableBook() {
        setBookCommands(true);
        setFullState(false);
        setVisible(R.id.address_state_scroll, false);
        setVisible(R.id.address_error_card, false);
        setVisible(R.id.address_error_actions, false);
        setVisible(R.id.address_empty, false);
        setVisible(R.id.address_search_box, true);
        addressListInfo.setVisibility(GONE);
    }

    private void showEmpty(final boolean bookIsEmpty) {
        ((android.widget.LinearLayout)findViewById(R.id.address_state)).setGravity(android.view.Gravity.TOP);
        showReadableBook();
        addressRecyclerView.setVisibility(GONE);
        showDetail(null);
        setVisible(R.id.address_pane_empty, false); // nothing is listed, so there is nothing to "select"
        setFullState(bookIsEmpty);
        setVisible(R.id.address_state_scroll, bookIsEmpty);
        setVisible(R.id.address_empty, bookIsEmpty);
        setVisible(R.id.saved_no_match_card, !bookIsEmpty);
        setVisible(R.id.topic_layout, !bookIsEmpty && !topics.choices(selectedTopics).isEmpty());
        setVisible(R.id.address_search_box, !bookIsEmpty);
        // Empty Zorro already offers the same Add command as a labelled button.
        // Keep Transfer: it is also the separate entry to Export.
        if (isZorro(this)) setVisible(R.id.add_address, !bookIsEmpty);
    }

    /** Wide layouts: an empty book or a storage failure replaces the search/list/detail split with one centred state column. */
    private void setFullState(final boolean full) {
        setVisible(R.id.address_split, !full);
        setVisible(R.id.address_full_state, full);
    }

    /** Fills the wide detail pane for {@code record}, or its placeholder when nothing is selected. Visit, Copy link, Edit and Delete reuse the card commands. */
    private void showDetail(final UrlRecord record) {
        final View empty = findViewById(R.id.address_pane_empty);
        final View card = findViewById(R.id.address_pane_card);
        if (empty == null || card == null) return;
        empty.setVisibility(record == null ? VISIBLE : GONE);
        card.setVisibility(record == null ? GONE : VISIBLE);
        if (record == null || addressAdapter == null) return;
        selectedUrl = record.url;
        final String shownName = record.name == null || record.name.isBlank() ? record.url : MetadataEditText.preview(record.name, 200);
        card.setAccessibilityPaneTitle(getString(R.string.address_menu_title, shownName));
        ((TextView) findViewById(R.id.address_pane_name)).setText(shownName);
        final TextView description = findViewById(R.id.address_pane_description);
        description.setText(record.description);
        description.setVisibility(record.description == null || record.description.isBlank() ? GONE : VISIBLE);
        ((TextView) findViewById(R.id.address_pane_url)).setText(record.url);
        final TextView chip = findViewById(R.id.address_pane_destination);
        addressAdapter.styleDestinationFor(chip, true, record.url);
        ((TextView) findViewById(R.id.address_pane_meta)).setText(getString(R.string.address_pane_saved,
                crypto.crab.app.purl.utils.TextUtils.DD_MM_YY_HH_MM_DATE_FORMAT.format(new Date(record.timestamp)), chip.getText()));
        final AddressRecycleAdapter adapter = addressAdapter;
        findViewById(R.id.address_pane_visit).setOnClickListener(v -> adapter.visit(record.url));
        findViewById(R.id.address_pane_copy).setOnClickListener(v -> adapter.copy(record.url));
        findViewById(R.id.address_pane_edit).setOnClickListener(v -> adapter.edit(record));
        findViewById(R.id.address_pane_delete).setOnClickListener(v -> adapter.confirmDelete(record));
    }

    /** Storage failure is never shown as empty: designed error card, Try again, and a locked Add with its reason. */
    private void showStorageFailure() {
        search = null;
        searchRevision = null;
        if (savedChoice != null) { savedChoice.dismiss(); savedChoice = null; }
        ((android.widget.LinearLayout)findViewById(R.id.address_state)).setGravity(android.view.Gravity.CENTER_VERTICAL);
        setBookCommands(false);
        addressListInfo.setText(R.string.saved_ui_error_body);
        addressListInfo.setVisibility(VISIBLE);
        addressRecyclerView.setVisibility(GONE);
        findViewById(R.id.topic_layout).setVisibility(GONE);
        setVisible(R.id.address_empty, false);
        setVisible(R.id.saved_no_match_card, false);
        setVisible(R.id.address_search_box, false);
        setVisible(R.id.address_error_card, true);
        setVisible(R.id.address_error_actions, true);
        showDetail(null);
        setFullState(true);
        setVisible(R.id.address_state_scroll, true);
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(this);
        for (final int id : new int[] {R.id.address_locked_add}) {
            final View locked = findViewById(id);
            if (locked != null) { DisabledActionStyle.apply(locked, zorro, DisabledActionStyle.Kind.UNAVAILABLE);if(locked instanceof com.google.android.material.button.MaterialButton button)button.setIcon(null); }
        }
    }

}
