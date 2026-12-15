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
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkTransferPreview;
import crypto.crab.app.purl.model.UrlRecordDao;

public class BookmarkTransferActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    private static final int IMPORT = 391, EXPORT = 392;
    private static final String DEFAULT_NAME = "purl-bookmarks.json";
    private static final String TOKEN = "bookmark_transfer_token", PICKER = "bookmark_transfer_picker";
    private static final String LOST = "bookmark_transfer_lost";
    private BookmarkTransferCoordinator coordinator;
    private String token;
    private int picker;
    private boolean lost;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private BookmarkTransferPreview displayed;
    private View normalContent, previewContent;
    private android.widget.FrameLayout contentSlot;
    private boolean showingPreview;
    private View exportReview;
    private UrlRecordDao.Candidate reviewing;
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
        lost = savedInstanceState != null && savedInstanceState.getBoolean(LOST);
        if (token == null || !coordinator.exists(token)) {
            lost |= token != null;
            token = coordinator.create().token;
        } else picker = savedInstanceState.getInt(PICKER);
        setContentView(R.layout.saved_transfer_activity);
        // Restore the existing wide Clear destinations outside the swapping scene.
        // Saved returns to the list and closes transfer; other destinations retain Back.
        final View saved = findViewById(R.id.nav_saved);
        if (saved != null) {
            saved.setSelected(true);
            if (saved.getParent() instanceof android.widget.RadioGroup group) {
                group.clearCheck(); group.check(R.id.nav_saved);
            }
            saved.setStateDescription(getString(R.string.appearance_selected));
            saved.setOnClickListener(view -> {
                startActivity(new Intent(this, AddressBookActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
                finish();
            });
        }
        approvedScene=new SavedTransferScene(this);
        exportOperation=savedInstanceState!=null&&savedInstanceState.getBoolean("saved.exportOperation");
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
            lost = false; exportOperation=false;
            if (coordinator.chooseImport(token)) launchPicker(IMPORT);
            render();
        });
        findViewById(R.id.transfer_export).setOnClickListener(view -> {
            lost = false; exportOperation=true; coordinator.export(token); render();
        });
        findViewById(R.id.saved_transfer_help).setOnClickListener(view->showExportHelp());
        findViewById(R.id.transfer_destination).setOnClickListener(view -> { launchPicker(EXPORT); render(); });
        findViewById(R.id.transfer_apply).setOnClickListener(view -> { coordinator.apply(token); render(); });
        findViewById(R.id.transfer_cancel).setOnClickListener(view -> { coordinator.cancel(token); render(); });
        final RecyclerView list = findViewById(R.id.transfer_rows);
        list.setLayoutManager(new LinearLayoutManager(this));
        BookmarkTransferPresentation.arrangeTiles(this);
        // Retain the ordinary transfer presentation, but give review a single scroll
        // owner. Only one composition is attached, so ids and accessibility nodes
        // never describe a hidden duplicate screen. Coordinator ownership is unchanged.
        normalContent = findViewById(R.id.main);
        final ViewGroup parent = (ViewGroup) normalContent.getParent();
        final int position = parent.indexOfChild(normalContent);
        final ViewGroup.LayoutParams slot = normalContent.getLayoutParams();
        parent.removeView(normalContent);
        contentSlot = new android.widget.FrameLayout(this);
        contentSlot.addView(normalContent, new android.widget.FrameLayout.LayoutParams(-1, -1));
        parent.addView(contentSlot, position, slot);
        render();
    }
    @Override protected void attachBaseContext(Context context) { super.attachBaseContext(updateBaseContextLocale(context)); }
    @Override protected void onResume() { super.onResume(); handler.post(observe); }
    @Override protected void onPause() { handler.removeCallbacks(observe); if(savedInfo!=null){savedInfo.dismiss();savedInfo=null;} super.onPause(); }
    @Override protected void onDestroy() {
        handler.removeCallbacks(observe);
        if (isFinishing()) coordinator.cancel(token);
        super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("saved.exportOperation", exportOperation);
        state.putBoolean(LOST, lost);
        state.putString(TOKEN, token);
        state.putInt(PICKER, picker);
        super.onSaveInstanceState(state);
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
    private SavedTransferScene approvedScene;
    private android.app.Dialog savedInfo;
    private boolean exportOperation;

    private void render() {
        final var snapshot = coordinator.snapshot(token); if (snapshot == null) return;
        final var state = snapshot.state;
        if (state == BookmarkTransferCoordinator.State.REVIEW_EXPORT) {
            if (reviewing != snapshot.candidate) showExportReview(snapshot.candidate);
            return;
        }
        if (reviewing != null) {
            contentSlot.removeAllViews();
            contentSlot.addView(normalContent);
            reviewing = null;
            exportReview = null;
        }
        if (state == BookmarkTransferCoordinator.State.PREVIEW) {
            renderPreview(snapshot);
            return;
        }
        if (showingPreview) {
            contentSlot.removeAllViews();
            contentSlot.addView(normalContent);
            showingPreview = false;
            displayed = null;
            ((RecyclerView) previewContent.findViewById(R.id.transfer_rows)).setAdapter(null);
        }
        approvedScene.render(snapshot,lost,picker,exportOperation);
    }

    private void showExportReview(UrlRecordDao.Candidate candidate) {
        reviewing = candidate;
        exportReview = getLayoutInflater().inflate(skinLayout(this, R.layout.bookmark_transfer_preview),
                contentSlot, false);
        ViewCompat.setOnApplyWindowInsetsListener(exportReview, (view, insets) -> {
            final Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        ((TextView) exportReview.findViewById(R.id.transfer_title_text)).setText(R.string.saved_ui_export_title);
        exportReview.findViewById(R.id.transfer_back).setOnClickListener(v -> finish());
        exportReview.findViewById(R.id.transfer_selected).setVisibility(View.GONE);
        exportReview.findViewById(R.id.transfer_apply).setVisibility(View.GONE);
        exportReview.findViewById(R.id.transfer_cancel).setOnClickListener(v -> {
            if (reviewing == candidate) { coordinator.cancel(token); render(); }
        });
        final RecyclerView list = exportReview.findViewById(R.id.transfer_rows);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(new OmissionAdapter(candidate));
        contentSlot.removeAllViews();
        contentSlot.addView(exportReview);
    }

    /** Keep the explanation and action scrollable even in landscape at large text. */
    private final class OmissionAdapter extends RecyclerView.Adapter<OmissionAdapter.Item> {
        private final UrlRecordDao.Candidate candidate;
        OmissionAdapter(UrlRecordDao.Candidate candidate) { this.candidate = candidate; }
        final class Item extends RecyclerView.ViewHolder {
            final android.widget.LinearLayout column;
            Item(android.widget.LinearLayout column) { super(column); this.column = column; }
        }
        @Override public int getItemCount() { return 1 + candidate.omissions().size(); }
        @Override public int getItemViewType(int position) { return position == 0 ? 0 : 1; }
        @Override public Item onCreateViewHolder(ViewGroup parent, int type) {
            final var column = SavedUi.column(parent.getContext());
            column.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new Item(column);
        }
        @Override public void onBindViewHolder(Item item, int position) {
            final var column = item.column;
            column.removeAllViews();
            final var context = column.getContext();
            if (position == 0) {
                final int count = candidate.omissions().size();
                final boolean single = count == 1;
                final int title = single ? R.string.saved_export_long_one : R.string.saved_export_long;
                final int body;
                if (candidate.included() == 0) {
                    body = single ? R.string.saved_export_empty_one : R.string.saved_export_empty;
                } else {
                    body = single ? R.string.saved_export_review_one : R.string.saved_export_review;
                }
                final String explanation = getString(body, crypto.crab.app.purl.model.BookmarkTransferCodec.MAX_URL);
                final boolean blocked = candidate.included() == 0;
                final var message = SavedUi.message(context, title, explanation,
                        blocked ? R.drawable.e_saved_stop_error : R.drawable.e_saved_alert_warning,
                        blocked ? SavedUi.MessageKind.EXPORT_ERROR : SavedUi.MessageKind.WARNING);
                SavedUi.space(message, 12, 12);
                column.addView(message);
                column.addView(SavedUi.text(context, getString(R.string.saved_export_counts,
                        candidate.included(), count), true));
                if (candidate.included() > 0) {
                    final var consent = SavedUi.button(context, R.id.saved_export_without,
                            R.string.saved_ui_export, true);
                    consent.setText(getResources().getQuantityString(R.plurals.saved_export_without, count, count));
                    consent.setSingleLine(false);
                    SavedUi.space(consent, 12, 4);
                    consent.setOnClickListener(v -> {
                        if (isSafeContext(BookmarkTransferActivity.this)
                                && coordinator.consent(token, candidate)) render();
                    });
                    column.addView(consent);
                }
                return;
            }
            final var row = candidate.omissions().get(position - 1);
            final var panel = SavedUi.column(context);
            SavedUi.panel(panel, false);
            SavedUi.space(panel, 12, 0);
            final String name = row.label().isEmpty() ? getString(R.string.saved_export_unnamed) : row.label();
            final String time = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM,
                    java.text.DateFormat.SHORT, getResources().getConfiguration().getLocales().get(0))
                    .format(new java.util.Date(row.timestamp()));
            panel.addView(SavedUi.text(context, name, true));
            panel.addView(SavedUi.text(context, time, false));
            final var edit = SavedUi.button(context, R.id.saved_export_edit, R.string.saved_export_edit, false);
            edit.setContentDescription(edit.getText() + ", " + name + ", " + time);
            SavedUi.space(edit, 8, 0);
            edit.setOnClickListener(v -> {
                if (!isSafeContext(BookmarkTransferActivity.this)
                        || !coordinator.abandonToEdit(token, candidate)) return;
                render();
                startActivity(new Intent(BookmarkTransferActivity.this, AddressBookDetailActivity.class)
                        .putExtra(AddressBookDetailActivity.EDIT_EXISTING, true)
                        .putExtra(AddressBookDetailActivity.EXPORT_INDEX, row.index())
                        .putExtra(AddressBookDetailActivity.EXPORT_FINGERPRINT, row.fingerprint()));
            });
            panel.addView(edit);
            column.addView(panel);
        }
    }

    private void renderPreview(BookmarkTransferCoordinator.Snapshot snapshot) {
        if (!showingPreview) {
            if (previewContent == null) {
                previewContent = getLayoutInflater().inflate(skinLayout(this, R.layout.bookmark_transfer_preview), contentSlot, false);
                previewContent.findViewById(R.id.transfer_back).setOnClickListener(view -> finish());
                previewContent.findViewById(R.id.transfer_cancel).setOnClickListener(view -> { coordinator.cancel(token); render(); });
                previewContent.findViewById(R.id.transfer_apply).setOnClickListener(view -> { coordinator.apply(token); render(); });
                final RecyclerView list = previewContent.findViewById(R.id.transfer_rows);
                list.setLayoutManager(new LinearLayoutManager(this));
                arrangePreviewActions(previewContent.findViewById(R.id.transfer_actions));
            }
            contentSlot.removeAllViews();
            contentSlot.addView(previewContent);
            showingPreview = true;
        }
        int selected = 0;
        for (final boolean value : snapshot.selected) if (value) selected++;
        final TextView count = findViewById(R.id.transfer_selected);
        final String selectedLabel = getString(R.string.transfer_selected_count, selected);
        // Polling the retained owner must not repeat a live-region announcement.
        if (!android.text.TextUtils.equals(count.getText(), selectedLabel)) count.setText(selectedLabel);
        final Button apply = findViewById(R.id.transfer_apply);
        apply.setEnabled(selected != 0 && !snapshot.busy);
        apply.setStateDescription(selected == 0 ? getString(R.string.transfer_apply_unavailable) : null);
        if (displayed != snapshot.preview) {
            displayed = snapshot.preview;
            final RecyclerView list = findViewById(R.id.transfer_rows);
            list.setAdapter(new ConcatAdapter(new SummaryAdapter(snapshot), new PreviewAdapter(displayed, snapshot.selected)));
            list.scrollToPosition(0); // Every new/refreshed review starts with its complete result summary.
        }
    }

    /** A word keeps its actual font and padding. When either half-width action
     * cannot contain its longest word, both complete actions use full-width rows. */
    private void arrangePreviewActions(android.widget.LinearLayout actions) {
        actions.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom) -> {
            final int width=right-left-actions.getPaddingLeft()-actions.getPaddingRight();
            if(width<=0)return;
            final int gap=Math.round(8*getResources().getDisplayMetrics().density);
            final int share=(width-gap)/2;
            boolean fits=true;
            for(int i=0;i<actions.getChildCount();i++) {
                final Button button=(Button)actions.getChildAt(i);
                float word=0;
                for(final String part:button.getText().toString().split("\\s+"))
                    word=Math.max(word,button.getPaint().measureText(part));
                final float needed=word+button.getCompoundPaddingLeft()+button.getCompoundPaddingRight();
                if(needed>share||Math.max(button.getMinimumWidth(),button.getMinWidth())>share)fits=false;
            }
            final int orientation=fits?android.widget.LinearLayout.HORIZONTAL:android.widget.LinearLayout.VERTICAL;
            if(actions.getOrientation()==orientation)return;
            actions.setOrientation(orientation);
            for(int i=0;i<actions.getChildCount();i++) {
                final View button=actions.getChildAt(i);
                final var params=(android.widget.LinearLayout.LayoutParams)button.getLayoutParams();
                params.width=fits?0:ViewGroup.LayoutParams.MATCH_PARENT;
                params.weight=fits?1:0;
                params.setMarginEnd(fits&&i==0?gap:0);
                params.topMargin=!fits&&i!=0?gap:0;
                button.setLayoutParams(params);
            }
        });
    }

    private void showExportHelp(){
        savedInfo=SavedUi.info(this,R.string.saved_ui_file,root->{
            final var current = coordinator.snapshot(token);
            final boolean partial = current != null && current.candidate != null && !current.candidate.omissions().isEmpty();
            int[] titles={R.string.saved_ui_help_content,R.string.saved_ui_help_location,R.string.saved_ui_help_risk};int[] bodies={partial ? R.string.saved_export_contents : R.string.saved_ui_export_contents,R.string.saved_ui_export_location,R.string.saved_ui_export_risk};
            for(int i=0;i<3;i++){View row=SavedUi.message(this,titles[i],getString(bodies[i]),i==2?R.drawable.e_saved_alert_warning:R.drawable.e_saved_export_info,i==2?SavedUi.MessageKind.WARNING:SavedUi.MessageKind.NEUTRAL);SavedUi.space(row,0,12);root.addView(row);}
            var snapshot=coordinator.snapshot(token);if(snapshot!=null&&snapshot.legacyInvalid){var legacy=SavedUi.text(this,getString(R.string.transfer_export_legacy),false);root.addView(legacy);}
        });
    }

    private void showResultsHelp(){
        int[] titles={R.string.saved_ui_new,R.string.saved_ui_saved,R.string.saved_ui_conflict,R.string.saved_ui_duplicate,R.string.saved_ui_ambiguous,R.string.saved_ui_invalid,R.string.saved_ui_ignored};
        int[] bodies={R.string.saved_ui_help_new,R.string.saved_ui_help_saved,R.string.saved_ui_help_conflict,R.string.saved_ui_help_duplicate,R.string.saved_ui_help_ambiguous,R.string.saved_ui_help_invalid,R.string.saved_ui_help_ignored};
        savedInfo=SavedUi.info(this,R.string.saved_ui_help,root->{for(int i=0;i<titles.length;i++){var section=SavedUi.message(this,titles[i],getString(bodies[i]),i==0?R.drawable.e_saved_calm_info:R.drawable.e_saved_stop_error,i==0?SavedUi.MessageKind.NEUTRAL:SavedUi.MessageKind.STATUS);SavedUi.space(section,0,12);root.addView(section);}});
    }

    /** All classification counts remain in the same review scroll as every original row. */
    private final class SummaryAdapter extends RecyclerView.Adapter<SummaryAdapter.Summary> {
        private final BookmarkTransferCoordinator.Snapshot snapshot;
        SummaryAdapter(BookmarkTransferCoordinator.Snapshot snapshot) { this.snapshot = snapshot; }
        final class Summary extends RecyclerView.ViewHolder {
            Summary(View view) { super(view); }
        }
        @Override public Summary onCreateViewHolder(ViewGroup parent, int type) {
            View root=getLayoutInflater().inflate(skinLayout(BookmarkTransferActivity.this,R.layout.bookmark_transfer_preview_summary),parent,false);
            if(isZorro(BookmarkTransferActivity.this)){
                TextView notice=root.findViewById(R.id.transfer_info);android.widget.LinearLayout owner=(android.widget.LinearLayout)notice.getParent();int index=owner.indexOfChild(notice);owner.removeView(notice);
                android.widget.LinearLayout row=new android.widget.LinearLayout(BookmarkTransferActivity.this);boolean stacked=getResources().getConfiguration().fontScale>=1.6f;row.setOrientation(stacked?android.widget.LinearLayout.VERTICAL:android.widget.LinearLayout.HORIZONTAL);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.addView(SavedUi.art(BookmarkTransferActivity.this,R.drawable.e_saved_import_info,80));
                notice.setLayoutParams(new android.widget.LinearLayout.LayoutParams(stacked?-1:0,-2,stacked?0:1));SavedUi.speech(notice,stacked);row.addView(notice);SavedUi.space(row,16,0);owner.addView(row,index);
            }
            return new Summary(root);
        }
        @Override public void onBindViewHolder(Summary holder, int position) {
            final TextView notice = holder.itemView.findViewById(R.id.transfer_info);
            notice.setText(snapshot.refreshed ? getString(R.string.transfer_reconfirm)+"\n\n"+getString(R.string.saved_ui_preview_intro):getString(R.string.saved_ui_preview_intro));
            for(int i=0;i<7;i++)((TextView)holder.itemView.findViewById(BookmarkTransferPresentation.COUNT_IDS[i])).setText(Integer.toString(i==6?snapshot.preview.ignoredFields:snapshot.preview.counts[i]));
            holder.itemView.findViewById(R.id.saved_transfer_help).setOnClickListener(v->showResultsHelp());
        }
        @Override public int getItemCount() { return 1; }
    }

    private final class PreviewAdapter extends RecyclerView.Adapter<PreviewAdapter.Row> {
        private final BookmarkTransferPreview preview;
        private final boolean[] selected;
        private final java.util.Set<Integer> expanded=new java.util.HashSet<>();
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
            final int[] labels = {R.string.saved_ui_new,R.string.saved_ui_saved,R.string.saved_ui_conflict,
                    R.string.saved_ui_duplicate,R.string.saved_ui_ambiguous,R.string.saved_ui_invalid};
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
            ((TextView)view.itemView.findViewById(R.id.saved_row_name)).setText(row.name);
            final TextView url=view.itemView.findViewById(R.id.saved_row_url);url.setText(row.url);url.setMovementMethod(new android.text.method.ScrollingMovementMethod());
            bindUrlScroll(url);
            view.detail.setText(BookmarkTransferPresentation.detail(new String[]{getString(R.string.editor_topic)+": "+shorten(row.topic),getString(R.string.editor_description)+": "+shorten(row.description),time(row.timestamp)},text,muted));
            view.detail.setVisibility(expanded.contains(index)?View.VISIBLE:View.GONE);
            final View disclosure=view.itemView.findViewById(R.id.saved_row_more);
            disclosure.setStateDescription(getString(expanded.contains(index)?R.string.saved_ui_expanded:R.string.saved_ui_collapsed));
            disclosure.setOnClickListener(v->{if(!expanded.add(index))expanded.remove(index);notifyItemChanged(index);});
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
            return value;
        }
    }

    /** The four-line URL owns a drag while it has text in that direction.
     * At its boundary, the RecyclerView can continue the same gesture. No text,
     * selection offsets, input bounds or platform movement behavior is changed. */
    private static void bindUrlScroll(TextView url) {
        final float[] lastY = {0};
        url.setOnTouchListener((view, event) -> {
            final var parent = view.getParent();
            if (parent == null) return false;
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN -> {
                    lastY[0] = event.getY();
                    parent.requestDisallowInterceptTouchEvent(view.canScrollVertically(-1) || view.canScrollVertically(1));
                }
                case android.view.MotionEvent.ACTION_MOVE -> {
                    final float delta = event.getY() - lastY[0];
                    if (delta != 0) parent.requestDisallowInterceptTouchEvent(view.canScrollVertically(delta < 0 ? 1 : -1));
                    lastY[0] = event.getY();
                }
                case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> parent.requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });
    }
}
