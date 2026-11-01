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

public class BookmarkTransferActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    private static final int IMPORT = 391, EXPORT = 392;
    private static final String DEFAULT_NAME = "purl-bookmarks.json";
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
        crypto.crab.app.purl.ui.ResponsiveActivityLayout.readingPanes(this, R.layout.bookmark_transfer_activity, R.layout.bookmark_transfer_single_activity, R.id.transfer_scroll, R.id.transfer_rows_scroll);
        boundWideReadingPane();
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (view, insets) -> {
            final Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        final TextView importAction = findViewById(R.id.transfer_import), exportAction = findViewById(R.id.transfer_export);
        importAction.setText(R.string.transfer_import_short);
        importAction.setContentDescription(getString(R.string.transfer_import));
        exportAction.setText(R.string.transfer_export_short);
        exportAction.setContentDescription(getString(R.string.transfer_export));
        findViewById(R.id.transfer_back).setOnClickListener(view -> finish());
        findViewById(R.id.transfer_done).setOnClickListener(view -> finish());
        findViewById(R.id.transfer_import).setOnClickListener(view -> {
            lost = false;
            if (coordinator.chooseImport(token)) launchPicker(IMPORT);
            render();
        });
        findViewById(R.id.transfer_export).setOnClickListener(view -> {
            lost = false; coordinator.export(token); render();
        });
        findViewById(R.id.transfer_destination).setOnClickListener(view -> { launchPicker(EXPORT); render(); });
        findViewById(R.id.transfer_apply).setOnClickListener(view -> { coordinator.apply(token); render(); });
        findViewById(R.id.transfer_cancel).setOnClickListener(view -> { coordinator.cancel(token); render(); });
        final RecyclerView list = findViewById(R.id.transfer_rows);
        list.setLayoutManager(new LinearLayoutManager(this));
        BookmarkTransferPresentation.arrangeTiles(this);
        // Clear's wide rail: this screen belongs to Saved, so Saved is the selected destination and returns to the list; the
        // other destinations keep the shared navigation commands. Leaving through Saved finishes this screen like Back.
        final View saved = findViewById(R.id.nav_saved);
        if (saved != null) {
            saved.setSelected(true);
            // RadioGroup treats the shared binding's setChecked(false) as a selection of that button; reset the group so Saved is checked.
            if (saved.getParent() instanceof android.widget.RadioGroup group) { group.clearCheck(); group.check(R.id.nav_saved); }
            saved.setStateDescription(getString(R.string.appearance_selected));
            saved.setOnClickListener(view -> {
                startActivity(new Intent(this, AddressBookActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                finish();
            });
        }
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
        if (kind == EXPORT) intent.putExtra(Intent.EXTRA_TITLE, DEFAULT_NAME);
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
    private void boundWideReadingPane() {
        if(findViewById(R.id.transfer_rows_scroll)==null) return;
        android.widget.ScrollView scroll=findViewById(R.id.transfer_scroll);
        View content=scroll.getChildAt(0);scroll.removeView(content);
        var frame=new androidx.constraintlayout.widget.ConstraintLayout(this);
        var params=new androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0,-2);
        params.startToStart=params.endToEnd=params.topToTop=androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
        params.matchConstraintMaxWidth=Math.round(640*getResources().getDisplayMetrics().density);
        frame.addView(content,params);
        scroll.addView(frame,new android.widget.FrameLayout.LayoutParams(-1,-2));
    }

    private void render() {
        final var snapshot = coordinator.snapshot(token); if (snapshot == null) return;
        final var state = snapshot.state;
        final boolean zorro = isZorro(this);
        final boolean idle = state == BookmarkTransferCoordinator.State.IDLE || state == BookmarkTransferCoordinator.State.COMPLETE
                || state == BookmarkTransferCoordinator.State.FAILED || state == BookmarkTransferCoordinator.State.CANCELLED;
        final boolean startable = idle && picker == 0 && !snapshot.busy;
        for (final int id : new int[]{R.id.transfer_import, R.id.transfer_export}) {
            final View start = findViewById(id);
            start.setEnabled(startable);
            start.setStateDescription(startable ? null : getString(R.string.transfer_unavailable_now));
        }
        final boolean exportStep = state == BookmarkTransferCoordinator.State.PICK_EXPORT;
        findViewById(R.id.transfer_destination_panel).setVisibility(exportStep ? View.VISIBLE : View.GONE);
        findViewById(R.id.transfer_destination).setEnabled(picker == 0);
        ((TextView) findViewById(R.id.transfer_destination_hint)).setText(getString(R.string.transfer_default_name, DEFAULT_NAME) + ". " + getString(R.string.transfer_provider_note));
        final boolean cancellable = !idle && state != BookmarkTransferCoordinator.State.APPLYING;
        final View cancel = findViewById(R.id.transfer_cancel);
        cancel.setVisibility(idle ? View.GONE : View.VISIBLE);
        cancel.setEnabled(cancellable);
        cancel.setStateDescription(cancellable ? null : getString(R.string.transfer_cancel_unavailable));
        final TextView info = findViewById(R.id.transfer_info);
        var shown = BookmarkTransferPresentation.Tone.INFO;
        if (lost) { info.setText(R.string.transfer_lost); shown = BookmarkTransferPresentation.Tone.WARN; }
        else if (snapshot.failure != BookmarkTransferCoordinator.Failure.NONE) {
            shown = snapshot.failure == BookmarkTransferCoordinator.Failure.BUSY
                    ? BookmarkTransferPresentation.Tone.WARN : BookmarkTransferPresentation.Tone.ERROR;
            switch (snapshot.failure) {
                case STORAGE: info.setText(R.string.transfer_storage_failure); break;
                case FORMAT: info.setText(R.string.transfer_format_failure); break;
                case BUSY: info.setText(R.string.transfer_busy); break;
                default: info.setText(R.string.transfer_provider_failure);
            }
        } else switch (state) {
            case PICK_EXPORT:
                // The staged file is only READY to be written; the Done tone belongs to COMPLETE after the provider closed the document.
                info.setText(snapshot.legacyInvalid ? R.string.transfer_export_legacy : R.string.transfer_export_ready);
                shown = snapshot.legacyInvalid ? BookmarkTransferPresentation.Tone.WARN : BookmarkTransferPresentation.Tone.READY; break;
            case APPLYING: info.setText(R.string.transfer_finishing); shown = BookmarkTransferPresentation.Tone.WORKING; break;
            case COMPLETE: info.setText(snapshot.preview == null ? getString(R.string.transfer_export_success)
                    : getString(R.string.transfer_import_success, snapshot.added)); shown = BookmarkTransferPresentation.Tone.DONE; break;
            case PREVIEW:
                info.setText(snapshot.refreshed ? R.string.transfer_reconfirm : R.string.transfer_preview_notice);
                if (snapshot.refreshed) shown = BookmarkTransferPresentation.Tone.WARN; break;
            case CANCELLED: info.setText(R.string.transfer_cancelled); break;
            case APPLY_PENDING: case READING: case WRITING: case EXPORTING:
                info.setText(snapshot.slow ? R.string.transfer_slow : R.string.transfer_working);
                shown = snapshot.slow ? BookmarkTransferPresentation.Tone.SLOW : BookmarkTransferPresentation.Tone.WORKING; break;
            default: info.setText(R.string.transfer_notice);
        }
        BookmarkTransferPresentation.tone(this, shown, zorro);
        final boolean working = state == BookmarkTransferCoordinator.State.APPLY_PENDING || state == BookmarkTransferCoordinator.State.READING
                || state == BookmarkTransferCoordinator.State.WRITING || state == BookmarkTransferCoordinator.State.EXPORTING
                || state == BookmarkTransferCoordinator.State.APPLYING;
        findViewById(R.id.transfer_progress).setVisibility(working ? View.VISIBLE : View.GONE);
        findViewById(R.id.transfer_done).setVisibility(state == BookmarkTransferCoordinator.State.COMPLETE && snapshot.failure == BookmarkTransferCoordinator.Failure.NONE
                ? View.VISIBLE : View.GONE);
        final boolean preview = state == BookmarkTransferCoordinator.State.PREVIEW;
        int selected = 0;
        if (snapshot.selected != null) for (final boolean value : snapshot.selected) if (value) selected++;
        final Button apply = findViewById(R.id.transfer_apply);
        apply.setText(getString(R.string.transfer_apply, selected)); apply.setEnabled(preview && selected != 0 && !snapshot.busy);
        apply.setStateDescription(preview && selected == 0 ? getString(R.string.transfer_apply_unavailable) : null);
        apply.setVisibility(preview ? View.VISIBLE : View.GONE);
        final View bar = findViewById(R.id.transfer_bar);
        if (bar != null) bar.setVisibility(idle ? View.GONE : View.VISIBLE);
        final View head = findViewById(R.id.transfer_preview_head);
        head.setVisibility(preview ? View.VISIBLE : View.GONE);
        final View empty = findViewById(R.id.transfer_preview_empty);
        if (empty != null) empty.setVisibility(View.GONE);
        // A wide preview pane earns space only when it contains records or an active
        // command. Keep its original views/owners so Preview, Cancel and Done survive.
        final View previewPane = findViewById(R.id.transfer_rows_scroll);
        if (previewPane != null) previewPane.setVisibility(preview || cancel.getVisibility() == View.VISIBLE
                || findViewById(R.id.transfer_done).getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
        final View frame = findViewById(R.id.transfer_rows_frame); frame.setVisibility(preview ? View.VISIBLE : View.GONE);
        final RecyclerView list = findViewById(R.id.transfer_rows);
        final TextView line = findViewById(R.id.transfer_selected);
        if (!preview) {
            // Everything derived from a preview is released with it, so a later Import/Export/error never shows stale counts as current.
            if (line != null) { line.setText(""); line.setVisibility(View.GONE); }
            head.setStateDescription(null);
            if (displayed != null) { displayed = null; list.setAdapter(null); }
        }
        if (preview) {
            final var c = snapshot.preview.counts;
            final String summary = getString(R.string.transfer_counts, c[0], c[1], c[2], c[3], c[4], c[5], snapshot.preview.ignoredFields, selected);
            head.setStateDescription(summary);
            final int[] values = {c[0], c[1], c[2], c[3], c[4], c[5], snapshot.preview.ignoredFields, selected};
            for (int i = 0; i < values.length; i++) {
                final TextView count = findViewById(BookmarkTransferPresentation.COUNT_IDS[i]);
                final View tile = findViewById(BookmarkTransferPresentation.TILE_IDS[i]);
                if (count == null || tile == null) continue;
                count.setText(String.valueOf(values[i]));
                tile.setContentDescription(getString(BookmarkTransferPresentation.TILE_LABELS[i]) + ": " + values[i]);
            }
            final TextView ignored = findViewById(R.id.transfer_ignored);
            if (ignored != null) ignored.setText(getString(R.string.transfer_tile_ignored) + ": " + snapshot.preview.ignoredFields);
            if (line != null) {
                line.setText(getString(R.string.transfer_selected_line, selected, c[BookmarkTransferPreview.Status.NEW.ordinal()]));
                // On a short window at large text the pinned bar would take over the screen; the same number stays in the Apply label and its tile.
                final var configuration = getResources().getConfiguration();
                line.setVisibility(configuration.fontScale >= 1.5f && configuration.screenHeightDp < 600 ? View.GONE : View.VISIBLE);
            }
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
            final View divider;
            final android.graphics.drawable.Drawable box;
            final android.content.res.ColorStateList boxTint;
            Row(View layout) {
                super(layout);
                choice = layout.findViewById(R.id.transfer_row_choice); detail = layout.findViewById(R.id.transfer_row_detail);
                divider = layout.findViewById(R.id.transfer_row_divider);
                box = choice.getButtonDrawable(); boxTint = androidx.core.widget.CompoundButtonCompat.getButtonTintList(choice);
            }
        }
        @Override public Row onCreateViewHolder(ViewGroup parent, int type) {
            return new Row(getLayoutInflater().inflate(skinLayout(BookmarkTransferActivity.this, R.layout.bookmark_transfer_row), parent, false));
        }
        @Override public void onBindViewHolder(Row view, int index) {
            final var row = preview.records.get(index); final var status = preview.statuses.get(index);
            view.choice.setTag(index);
            view.detail.setTag(index);
            final int[] labels = {R.string.transfer_new,R.string.transfer_saved,R.string.transfer_conflict,
                    R.string.transfer_duplicate,R.string.transfer_ambiguous,R.string.transfer_invalid};
            final boolean selectable = status == BookmarkTransferPreview.Status.NEW;
            final int text = crypto.crab.app.purl.utils.AppearanceResources.color(BookmarkTransferActivity.this, R.attr.purlText);
            final int muted = crypto.crab.app.purl.utils.AppearanceResources.color(BookmarkTransferActivity.this, R.attr.purlMuted);
            view.choice.setOnCheckedChangeListener(null); view.choice.setText(getString(labels[status.ordinal()]));
            view.choice.setEnabled(selectable); view.choice.setChecked(selected[index]);
            // An excluded row keeps its (disabled) check box as the owner of the status word. Zorro shows the original disabled empty
            // box; Clear replaces the box with its block glyph.
            final boolean zorro = isZorro(BookmarkTransferActivity.this);
            if (selectable || zorro) { view.choice.setButtonDrawable(view.box); androidx.core.widget.CompoundButtonCompat.setButtonTintList(view.choice, view.boxTint); }
            else {
                view.choice.setButtonDrawable(androidx.appcompat.content.res.AppCompatResources.getDrawable(BookmarkTransferActivity.this, R.drawable.b_ic_block));
                androidx.core.widget.CompoundButtonCompat.setButtonTintList(view.choice, android.content.res.ColorStateList.valueOf(muted));
            }
            view.choice.setTextColor(selectable || zorro ? text : muted);
            view.choice.setContentDescription(getString(labels[status.ordinal()]) + ": " + shorten(row.name));
            view.choice.setOnCheckedChangeListener((button, checked) -> {
                selected[index] = checked; coordinator.select(token, index, checked); render();
            });
            view.detail.setText(BookmarkTransferPresentation.detail(new String[]{shorten(row.name), shorten(row.url), shorten(row.topic),
                    shorten(row.description), time(row.timestamp)}, text, muted));
            view.divider.setVisibility(index == preview.records.size() - 1 ? View.INVISIBLE : View.VISIBLE);
        }
        @Override public int getItemCount() { return preview.records.size(); }
        /** Localized date and time for reading, with the exact signed millisecond value kept beside it. */
        private String time(long millis) {
            final var format = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT,
                    getResources().getConfiguration().getLocales().get(0));
            return getString(R.string.transfer_row_time, format.format(new java.util.Date(millis)), millis);
        }
        private String shorten(String value) {
            if (value == null) return getString(R.string.transfer_null);
            return value.length() <= 256 ? value : value.substring(0,256) + "…";
        }
    }
}
