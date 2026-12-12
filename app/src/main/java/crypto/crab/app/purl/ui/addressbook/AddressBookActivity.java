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
    private final List<String> availableTopics = new ArrayList<>();
    private RecyclerView addressRecyclerView;
    private TextView addressListInfo;
    private Parcelable addressRecyclerViewState;
    private RecyclerView topicRecyclerView;
    private TextView topicListInfo;
    private Parcelable topicRecyclerViewState;
    private Set<String> selectedTopics;
    /** Stored values meaning "no topic" (null from legacy or imported rows, "" or blank from Detail): one No-topic chip stands for all of them. */
    private final Set<String> noTopicValues = new HashSet<>();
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
        // Local search over the already-loaded records; nothing is stored or sent.
        ((android.widget.EditText) findViewById(R.id.address_search)).addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable text) { searchChanged(); }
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

        topicRecyclerView = findViewById(R.id.topic_list);
        topicListInfo = findViewById(R.id.topic_list_info);

        //swipeRefreshLayout.setRefreshing(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadData();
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
    }

    @Override
    protected void onPause() {
        if (savedChoice != null) { savedChoice.dismiss(); savedChoice=null; }
        if (addressAdapter != null) addressAdapter.dismissMenu();
        super.onPause();
        if (addressRecyclerView.getLayoutManager() != null) {
            addressRecyclerViewState = addressRecyclerView.getLayoutManager().onSaveInstanceState();
        }
        if (topicRecyclerView.getLayoutManager() != null) {
            topicRecyclerViewState = topicRecyclerView.getLayoutManager().onSaveInstanceState();
        }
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
        if (isSafeContext(context)) {
            // One All, one No topic (for null and blank values alike), then each named topic once.
            final var topicList = new ArrayList<String>();
            noTopicValues.clear();
            for (final String topic : readTopics()) {
                if (topic == null || topic.isBlank()) noTopicValues.add(topic);
                else if (!topicList.contains(topic)) topicList.add(topic);
            }

            availableTopics.clear();
            if (topicList.isEmpty() && noTopicValues.isEmpty()) {
                findViewById(R.id.topic_layout).setVisibility(GONE);
                return;
            }

            if (!noTopicValues.isEmpty()) topicList.add(0, "");
            topicList.add(0, null); // add all
            if (selectedTopics.contains(null)) {
                selectedTopics.addAll(topicList);
            }

            findViewById(R.id.topic_layout).setVisibility(VISIBLE);
            availableTopics.addAll(topicList);
            updateTopicsLabel();

        }
    }

    /** The topics sent to storage: choosing No topic also asks for the null/blank values it stands for. */
    private Set<String> queryTopics() {
        final Set<String> topics = new HashSet<>(selectedTopics);
        if (topics.contains("")) topics.addAll(noTopicValues);
        return topics;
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
            final var records = readRecords(queryTopics());
            search = new SavedSearch(records == null ? List.of() : records, sortMode,
                    getResources().getConfiguration().getLocales().get(0));
            displayResults();
        } catch (AddressBookException failure) {
            showStorageFailure();
        }
    }

    private void displayResults() {
        final var query = ((android.widget.EditText) findViewById(R.id.address_search)).getText().toString()
                .trim().toLowerCase(java.util.Locale.ROOT);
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

            try {
                if (addressRecyclerViewState != null && addressRecyclerView.getLayoutManager() != null) {
                    addressRecyclerView.getLayoutManager().onRestoreInstanceState(addressRecyclerViewState);
                }
            } catch (Exception e) {
                //failed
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
            for(int i=0;i<labels.length;i++){final int index=i;var row=SavedUi.choice(this,labels[i],labels[i],R.drawable.b_ic_sort,portraits[i],()->{sortMode=index;addressRecyclerViewState=null;dialog.dismiss();reloadUrlRecords();});if(i==sortMode){var check=SavedUi.art(this,isZorro(this)?R.drawable.e_ic_check:R.drawable.b_ic_check,24);check.setImageTintList(android.content.res.ColorStateList.valueOf(SavedUi.color(this,R.attr.purlText)));row.addView(check);}
                row.setSelected(i==sortMode);row.setStateDescription(i==sortMode?getString(R.string.appearance_selected):null);body.addView(row);}
        });
    }
    private void updateTopicsLabel() {
        final String selected=selectedTopics.contains(null)?getString(R.string.saved_ui_all):availableTopics.stream().filter(t->t!=null&&selectedTopics.contains(t)).map(t->t.isBlank()?getString(R.string.ux_saved_no_topic):t).collect(java.util.stream.Collectors.joining(", "));
        ((TextView)findViewById(R.id.saved_topics)).setText(getString(R.string.saved_ui_topics)+": "+selected);
    }
    private void showTopics() {
        savedChoice=SavedUi.dropdown(this,findViewById(R.id.saved_topics),R.string.saved_ui_topics,true,(body,dialog)->{
            final List<android.widget.CheckBox> choices=new ArrayList<>();
            for(final String topic:availableTopics){var box=new android.widget.CheckBox(this);box.setText(topic==null?getString(R.string.saved_ui_all):topic.isBlank()?getString(R.string.ux_saved_no_topic):topic);box.setTextColor(SavedUi.color(this,R.attr.purlText));box.setTextSize(16);box.setMinHeight(SavedUi.dp(this,52));box.setChecked(selectedTopics.contains(topic));body.addView(box,new android.widget.LinearLayout.LayoutParams(-1,-2));choices.add(box);}
            for(int i=0;i<choices.size();i++){final String topic=availableTopics.get(i);choices.get(i).setOnClickListener(v->{
                final boolean checked=((android.widget.CheckBox)v).isChecked();
                if(topic==null){selectedTopics.clear();if(checked)selectedTopics.addAll(availableTopics);}
                else {selectedTopics.remove(null);if(checked)selectedTopics.add(topic);else selectedTopics.remove(topic);if(selectedTopics.containsAll(availableTopics.subList(1,availableTopics.size())))selectedTopics.add(null);}
                for(int j=0;j<choices.size();j++)choices.get(j).setChecked(selectedTopics.contains(availableTopics.get(j)));
                updateTopicsLabel();reloadUrlRecords();
            });}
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
        setVisible(R.id.address_search, true);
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
        setVisible(R.id.topic_layout, !bookIsEmpty && !availableTopics.isEmpty());
        setVisible(R.id.address_search, !bookIsEmpty);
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
        final String shownName = record.name == null || record.name.isBlank() ? record.url : record.name;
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
        setVisible(R.id.address_search, false);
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
