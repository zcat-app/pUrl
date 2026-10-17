package crypto.crab.app.purl.ui.addressbook;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkTransferPreview;

public class BookmarkTransferActivity extends AppCompatActivity {
    private static final int IMPORT = 391, EXPORT = 392;
    private static final String TOKEN = "bookmark_transfer_token", PICKER = "bookmark_transfer_picker";
    private BookmarkTransferCoordinator coordinator;
    private String token;
    private int picker;
    private boolean lost;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BookmarkTransferPreview displayed;
    private final Runnable observe = new Runnable() {
        @Override public void run() {
            if (isSafeContext(BookmarkTransferActivity.this)) { render(); handler.postDelayed(this, 500); }
        }
    };

    @Override public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        coordinator = BookmarkTransferCoordinator.get(this);
        token = savedInstanceState == null ? null : savedInstanceState.getString(TOKEN);
        if (token == null || !coordinator.exists(token)) {
            lost = token != null; token = coordinator.create().token;
        } else picker = savedInstanceState.getInt(PICKER);
        setContentView(R.layout.bookmark_transfer_activity);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            final Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        findViewById(R.id.transfer_back).setOnClickListener(view -> finish());
        findViewById(R.id.transfer_import).setOnClickListener(view -> {
            lost = false;
            if (coordinator.chooseImport(token)) launchPicker(IMPORT);
            render();
        });
        findViewById(R.id.transfer_export).setOnClickListener(view -> {
            lost = false; coordinator.export(token); render();
        });
        findViewById(R.id.transfer_destination).setOnClickListener(view -> launchPicker(EXPORT));
        findViewById(R.id.transfer_apply).setOnClickListener(view -> { coordinator.apply(token); render(); });
        findViewById(R.id.transfer_cancel).setOnClickListener(view -> { coordinator.cancel(token); render(); });
        final RecyclerView list = findViewById(R.id.transfer_rows);
        list.setLayoutManager(new LinearLayoutManager(this));
        render();
    }
    @Override protected void attachBaseContext(Context context) { super.attachBaseContext(updateBaseContextLocale(context)); }
    @Override protected void onResume() { super.onResume(); handler.post(observe); }
    @Override protected void onPause() { handler.removeCallbacks(observe); super.onPause(); }
    @Override protected void onDestroy() {
        handler.removeCallbacks(observe);
        if (isFinishing()) coordinator.cancel(token);
        super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString(TOKEN, token); state.putInt(PICKER, picker); super.onSaveInstanceState(state);
    }
    private void launchPicker(int kind) {
        final var snapshot = coordinator.snapshot(token);
        if (snapshot == null || picker != 0 || (kind == IMPORT && snapshot.state != BookmarkTransferCoordinator.State.PICK_IMPORT)
                || (kind == EXPORT && snapshot.state != BookmarkTransferCoordinator.State.PICK_EXPORT)) return;
        final var intent = new Intent(kind == IMPORT ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        if (kind == EXPORT) intent.putExtra(Intent.EXTRA_TITLE, "purl-bookmarks.json");
        try { picker = kind; startActivityForResult(intent, kind); }
        catch (android.content.ActivityNotFoundException failure) {
            picker = 0; coordinator.pickerFailed(token); render();
        }
    }
    @Override protected void onActivityResult(int request, int result, @Nullable Intent data) {
        super.onActivityResult(request, result, data);
        if ((request != IMPORT && request != EXPORT) || picker != request) return;
        picker = 0;
        if (result != RESULT_OK || data == null || data.getData() == null) coordinator.cancel(token);
        else if (request == IMPORT) coordinator.read(token, data.getData());
        else coordinator.write(token, data.getData());
        render();
    }
    private void render() {
        final var snapshot = coordinator.snapshot(token); if (snapshot == null) return;
        final var state = snapshot.state;
        final boolean idle = state == BookmarkTransferCoordinator.State.IDLE || state == BookmarkTransferCoordinator.State.COMPLETE
                || state == BookmarkTransferCoordinator.State.FAILED || state == BookmarkTransferCoordinator.State.CANCELLED;
        findViewById(R.id.transfer_import).setEnabled(idle && picker == 0 && !snapshot.busy);
        findViewById(R.id.transfer_export).setEnabled(idle && picker == 0 && !snapshot.busy);
        findViewById(R.id.transfer_destination).setVisibility(state == BookmarkTransferCoordinator.State.PICK_EXPORT ? View.VISIBLE : View.GONE);
        findViewById(R.id.transfer_destination).setEnabled(picker == 0);
        findViewById(R.id.transfer_cancel).setEnabled(!idle && state != BookmarkTransferCoordinator.State.APPLYING);
        final TextView info = findViewById(R.id.transfer_info);
        if (lost) info.setText(R.string.transfer_lost);
        else if (snapshot.failure != BookmarkTransferCoordinator.Failure.NONE) {
            switch (snapshot.failure) {
                case STORAGE: info.setText(R.string.transfer_storage_failure); break;
                case FORMAT: info.setText(R.string.transfer_format_failure); break;
                case BUSY: info.setText(R.string.transfer_busy); break;
                default: info.setText(R.string.transfer_provider_failure);
            }
        } else switch (state) {
            case PICK_EXPORT: info.setText(snapshot.legacyInvalid ? R.string.transfer_export_legacy : R.string.transfer_export_ready); break;
            case APPLYING: info.setText(R.string.transfer_finishing); break;
            case COMPLETE: info.setText(snapshot.preview == null ? getString(R.string.transfer_export_success)
                    : getString(R.string.transfer_import_success, snapshot.added)); break;
            case PREVIEW: info.setText(snapshot.refreshed ? R.string.transfer_reconfirm : R.string.transfer_preview_notice); break;
            case CANCELLED: info.setText(R.string.transfer_cancelled); break;
            case APPLY_PENDING: case READING: case WRITING: case EXPORTING: info.setText(snapshot.slow ? R.string.transfer_slow : R.string.transfer_working); break;
            default: info.setText(R.string.transfer_notice);
        }
        final boolean preview = state == BookmarkTransferCoordinator.State.PREVIEW;
        int selected = 0;
        if (snapshot.selected != null) for (final boolean value : snapshot.selected) if (value) selected++;
        final Button apply = findViewById(R.id.transfer_apply);
        apply.setText(getString(R.string.transfer_apply, selected)); apply.setEnabled(preview && selected != 0 && !snapshot.busy);
        apply.setVisibility(preview ? View.VISIBLE : View.GONE);
        final TextView counts = findViewById(R.id.transfer_counts);
        counts.setVisibility(preview ? View.VISIBLE : View.GONE);
        final RecyclerView list = findViewById(R.id.transfer_rows); list.setVisibility(preview ? View.VISIBLE : View.GONE);
        if (preview) {
            final var c = snapshot.preview.counts;
            counts.setText(getString(R.string.transfer_counts, c[0], c[1], c[2], c[3], c[4], c[5], snapshot.preview.ignoredFields, selected));
            if (displayed != snapshot.preview) {
                displayed = snapshot.preview; list.setAdapter(new PreviewAdapter(displayed, snapshot.selected));
            }
        }
    }

    private final class PreviewAdapter extends RecyclerView.Adapter<PreviewAdapter.Row> {
        private final BookmarkTransferPreview preview;
        private final boolean[] selected;
        PreviewAdapter(BookmarkTransferPreview preview, boolean[] selected) { this.preview = preview; this.selected = selected; }
        final class Row extends RecyclerView.ViewHolder {
            final CheckBox choice;
            final TextView detail;
            Row(LinearLayout layout, CheckBox choice, TextView detail) { super(layout); this.choice = choice; this.detail = detail; }
        }
        @Override public Row onCreateViewHolder(ViewGroup parent, int type) {
            final var layout = new LinearLayout(parent.getContext()); layout.setOrientation(LinearLayout.VERTICAL);
            layout.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            final int padding = (int) (12 * getResources().getDisplayMetrics().density); layout.setPadding(padding,padding,padding,padding);
            final var choice = new CheckBox(parent.getContext()); choice.setId(R.id.transfer_row_choice);
            final var detail = new TextView(parent.getContext());
            detail.setId(R.id.transfer_row_detail);
            detail.setTextColor(getColor(R.color.cloud)); detail.setMaxLines(6);
            layout.addView(choice); layout.addView(detail); return new Row(layout, choice, detail);
        }
        @Override public void onBindViewHolder(Row view, int index) {
            final var row = preview.records.get(index); final var status = preview.statuses.get(index);
            view.choice.setTag(index);
            view.detail.setTag(index);
            final int[] labels = {R.string.transfer_new,R.string.transfer_saved,R.string.transfer_conflict,
                    R.string.transfer_duplicate,R.string.transfer_ambiguous,R.string.transfer_invalid};
            view.choice.setOnCheckedChangeListener(null); view.choice.setText(getString(labels[status.ordinal()]));
            view.choice.setEnabled(status == BookmarkTransferPreview.Status.NEW); view.choice.setChecked(selected[index]);
            view.choice.setOnCheckedChangeListener((button, checked) -> {
                selected[index] = checked; coordinator.select(token, index, checked); render();
            });
            view.detail.setText(shorten(row.name) + "\n" + shorten(row.url) + "\n" + shorten(row.topic)
                    + "\n" + shorten(row.description) + "\n" + row.timestamp);
        }
        @Override public int getItemCount() { return preview.records.size(); }
        private String shorten(String value) {
            if (value == null) return getString(R.string.transfer_null);
            return value.length() <= 256 ? value : value.substring(0,256) + "…";
        }
    }
}
