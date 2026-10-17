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
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.model.AddressBookException;
import crypto.crab.app.purl.model.UrlRecord;


public class AddressBookActivity extends AppCompatActivity {

    private Context context;
    private RecyclerView addressRecyclerView;
    private TextView addressListInfo;
    private Parcelable addressRecyclerViewState;
    private RecyclerView topicRecyclerView;
    private TextView topicListInfo;
    private Parcelable topicRecyclerViewState;
    private Set<String> selectedTopics;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        this.context = this;
        this.selectedTopics = new HashSet<>();
        this.selectedTopics.add(null);

        //EdgeToEdge.enable(this);
        setContentView(R.layout.address_book_activity);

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
        findViewById(R.id.bookmark_transfer).setOnClickListener(view ->
                startActivity(new Intent(this, BookmarkTransferActivity.class)));
        addressListInfo = findViewById(R.id.address_list_info);

        topicRecyclerView = findViewById(R.id.topic_list);
        topicListInfo = findViewById(R.id.topic_list_info);

        //swipeRefreshLayout.setRefreshing(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        addressListInfo.setText(context.getText(R.string.loading));
        loadData();
    }

    @Override
    protected void onPause() {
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
            var topicList = UrlRecordDao.findAllTopics();

            if (topicList.isEmpty()) {
                findViewById(R.id.topic_layout).setVisibility(GONE);
                return;
            }

            topicList.add(0, null); // add all
            if (selectedTopics.contains(null)) {
                selectedTopics.addAll(topicList);
            }

            findViewById(R.id.topic_layout).setVisibility(VISIBLE);
            final var layoutManager = new LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false);
            topicRecyclerView.setLayoutManager(layoutManager);
            final var adapter = new AddressTopicRecycleAdapter(context, topicList, selectedTopics, topic -> reloadUrlRecords());
            topicRecyclerView.setAdapter(adapter);
            adapter.notifyDataSetChanged();

            try {
                if (topicRecyclerViewState != null && topicRecyclerView.getLayoutManager() != null) {
                    topicRecyclerView.getLayoutManager().onRestoreInstanceState(topicRecyclerViewState);
                }
            } catch (Exception e) {
                //failed
            }
        }
    }

    private void reloadUrlRecords() {
        if (isSafeContext(context)) {
            final List<UrlRecord> addressList;
            try {
                addressList = UrlRecordDao.findAllByTopics(selectedTopics);
            } catch (AddressBookException failure) {
                showStorageFailure();
                return;
            }
            findViewById(R.id.add_address).setEnabled(true);
            if (addressList == null || addressList.isEmpty()) {
                addressListInfo.setVisibility(VISIBLE);
                addressListInfo.setText(context.getText(R.string.no_record));
                addressRecyclerView.setVisibility(GONE);
            } else {
                final var layoutManager = new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false);
                addressRecyclerView.setLayoutManager(layoutManager);
                final var adapter = new AddressRecycleAdapter(context, addressList, this::loadTopics);
                addressRecyclerView.setAdapter(adapter);
                adapter.notifyDataSetChanged();

                try {
                    if (addressRecyclerViewState != null && addressRecyclerView.getLayoutManager() != null) {
                        addressRecyclerView.getLayoutManager().onRestoreInstanceState(addressRecyclerViewState);
                    }
                } catch (Exception e) {
                    //failed
                }

                addressListInfo.setVisibility(GONE);
                addressRecyclerView.setVisibility(VISIBLE);
            }
        }
    }

    private void showStorageFailure() {
        addressListInfo.setText(R.string.address_book_unavailable);
        addressListInfo.setVisibility(VISIBLE);
        addressRecyclerView.setVisibility(GONE);
        findViewById(R.id.topic_layout).setVisibility(GONE);
        findViewById(R.id.add_address).setEnabled(false);
    }

}
