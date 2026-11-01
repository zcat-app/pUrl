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

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        this.context = this;
        this.selectedTopics = new HashSet<>();
        this.selectedTopics.add(null);
        if (savedInstanceState != null) selectedUrl = savedInstanceState.getString(STATE_SELECTED_URL);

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

        addressRecyclerView = findViewById(R.id.address_list);
        // Local search over the already-loaded records; nothing is stored or sent.
        ((android.widget.EditText) findViewById(R.id.address_search)).addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { }
            @Override public void afterTextChanged(android.text.Editable text) { reloadUrlRecords(); }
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
    }

    @Override
    protected void onPause() {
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
            // Chips wrap onto further rows (bounded, then scrolling) so none is clipped behind a horizontal scroller.
            final float density = getResources().getDisplayMetrics().density;
            // Bounded so a short window keeps room for the cards: two chip rows (one on a very short window) up to ~15% of the window;
            // more rows scroll inside the chip area.
            final boolean veryShort = getResources().getConfiguration().screenHeightDp < 520;
            // Wide E keeps the chips in their own column above the transfer card: they take the height left once the card keeps its
            // natural height (never less than the usual two rows); a longer set scrolls inside the area.
            final View transferCard = findViewById(R.id.address_transfer_card);
            final int maxRows = Math.max(Math.round((veryShort ? 52 : 112) * density),
                    Math.min(Math.round(152 * density * Math.max(1f, getResources().getConfiguration().fontScale)),
                            Math.round(getResources().getDisplayMetrics().heightPixels * 0.15f)));
            topicRecyclerView.setLayoutManager(transferCard == null ? new TopicFlowLayoutManager(maxRows)
                    : new TopicFlowLayoutManager(Integer.MAX_VALUE, width -> {
                        final var margins = (ViewGroup.MarginLayoutParams) transferCard.getLayoutParams();
                        transferCard.measure(View.MeasureSpec.makeMeasureSpec(Math.max(0, width - margins.leftMargin - margins.rightMargin), View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                        return transferCard.getMeasuredHeight() + margins.topMargin + margins.bottomMargin;
                    }, maxRows));
            final var adapter = new AddressTopicRecycleAdapter(context, topicList, selectedTopics, topic -> reloadUrlRecords());
            topicRecyclerView.setAdapter(adapter);
            adapter.notifyDataSetChanged();
        }
    }

    /** The topics sent to storage: choosing No topic also asks for the null/blank values it stands for. */
    private Set<String> queryTopics() {
        final Set<String> topics = new HashSet<>(selectedTopics);
        if (topics.contains("")) topics.addAll(noTopicValues);
        return topics;
    }

    private void reloadUrlRecords() {
        if (isSafeContext(context)) {
            final List<UrlRecord> addressList;
            try {
                addressList = readRecords(queryTopics());
            } catch (AddressBookException failure) {
                showStorageFailure();
                return;
            }
            final var query = ((android.widget.EditText) findViewById(R.id.address_search)).getText().toString()
                    .trim().toLowerCase(java.util.Locale.ROOT);
            if (addressList != null && !query.isEmpty()) addressList.removeIf(record -> !matches(record, query));
            if (addressList == null || addressList.isEmpty()) {
                // A truly empty book (no search, All topics) is the designed empty state; a filter with no match is not "empty".
                showEmpty(query.isEmpty() && selectedTopics.contains(null));
            } else {
                showAvailable();
                final var layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
                addressRecyclerView.setLayoutManager(layoutManager);
                final var adapter = new AddressRecycleAdapter(context, addressList, this::loadTopics);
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
    }

    private static boolean matches(final UrlRecord record, final String query) {
        for (final String field : new String[]{record.name, record.url, record.description, record.topic})
            if (field != null && field.toLowerCase(java.util.Locale.ROOT).contains(query)) return true;
        return false;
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
        if (view != null) view.setVisibility(visible ? VISIBLE : GONE);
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
        setBookCommands(true);
        setFullState(false);
        setVisible(R.id.address_state_scroll, false);
        setVisible(R.id.address_error_card, false);
        setVisible(R.id.address_error_actions, false);
        setVisible(R.id.address_empty, false);
        setVisible(R.id.address_no_match, false);
        setVisible(R.id.address_search, true);
        addressListInfo.setVisibility(GONE);
    }

    private void showEmpty(final boolean bookIsEmpty) {
        showAvailable();
        addressRecyclerView.setVisibility(GONE);
        showDetail(null);
        setVisible(R.id.address_pane_empty, false); // nothing is listed, so there is nothing to "select"
        setFullState(bookIsEmpty);
        setVisible(R.id.address_state_scroll, bookIsEmpty);
        setVisible(R.id.address_empty, bookIsEmpty);
        setVisible(R.id.address_no_match, !bookIsEmpty);
        setVisible(R.id.address_search, !bookIsEmpty);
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
        setBookCommands(false);
        addressListInfo.setText(R.string.address_book_unavailable);
        addressListInfo.setVisibility(VISIBLE);
        addressRecyclerView.setVisibility(GONE);
        findViewById(R.id.topic_layout).setVisibility(GONE);
        setVisible(R.id.address_empty, false);
        setVisible(R.id.address_no_match, false);
        setVisible(R.id.address_search, false);
        setVisible(R.id.address_error_card, true);
        setVisible(R.id.address_error_actions, true);
        showDetail(null);
        setFullState(true);
        setVisible(R.id.address_state_scroll, true);
        final boolean zorro = crypto.crab.app.purl.ui.AppearanceActivity.isZorro(this);
        for (final int id : new int[] {R.id.address_locked_add}) {
            final View locked = findViewById(id);
            if (locked != null) DisabledActionStyle.apply(locked, zorro, DisabledActionStyle.Kind.UNAVAILABLE);
        }
    }

}
