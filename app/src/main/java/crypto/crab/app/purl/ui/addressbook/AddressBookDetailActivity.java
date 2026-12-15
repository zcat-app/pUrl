package crypto.crab.app.purl.ui.addressbook;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.TextUtils.DD_MM_YY_HH_MM_DATE_FORMAT;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.BookmarkSavePolicy;
import crypto.crab.app.purl.model.BookmarkSavePolicy.Status;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.model.AddressBookException;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.DisabledActionStyle;
import crypto.crab.app.purl.ui.UrlDraftEditText;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.BookmarkUrlValidator;
import crypto.crab.app.purl.utils.DestinationLabels;
import crypto.crab.app.purl.utils.ViewerDestination;


public class AddressBookDetailActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    public static final String EDIT_URL_DETAIL = "crypto.crab.app.purl.EDIT_URL_DETAIL";
    public static final String EDIT_URL_NAME = "crypto.crab.app.purl.EDIT_URL_NAME";
    public static final String EDIT_EXISTING = "crypto.crab.app.purl.EDIT_EXISTING";
    private Context context;
    private boolean detailsExpanded=true;
    private Dialog savedChoice;
    private Dialog deleteDialog;
    private boolean editMode;
    static final String EXPORT_INDEX = "export.index", EXPORT_FINGERPRINT = "export.fingerprint";
    private String originalUrl;
    private String originalName;
    /** Last-save time of the loaded record (0 when new or unknown); shown only, the DAO alone writes it on success. */
    private long savedTimestamp;
    /** The draft URL a refused Save found already saved: Open the existing saved link opens exactly that record. */
    private String conflictUrl;
    private boolean storageAvailable = true;
    private int storageError;
    private boolean staleOmission;
    private Bundle restoredDraft;
    private boolean editable() { return storageAvailable && !staleOmission; }

    // Retain a detached comparison source across rotation without putting another long note in Binder.
    public static final class EditorSource extends androidx.lifecycle.ViewModel {
        private UrlRecord record;
        private Fields baseline;
        private final EditorDraft draft = new EditorDraft();
        private boolean nameBlocks, topicBlocks, noteBlocks;

        private void set(UrlRecord value) {
            record = value;
            nameBlocks = value != null && BookmarkSavePolicy.name(value.name, value) == Status.BLOCKS_BACKUP;
            topicBlocks = value != null && BookmarkSavePolicy.topic(value.topic, value) == Status.BLOCKS_BACKUP;
            noteBlocks = value != null && BookmarkSavePolicy.description(value.description, value) == Status.BLOCKS_BACKUP;
        }
    }
    private record Fields(String name, String url, String topic, String note, boolean keepName, boolean keepTopic) { }
    private Fields fields() {
        return new Fields(addressName.getText().toString(), addressUrl.getText().toString(),
                addressTopic.getText().toString(), addressDescription.getText().toString(), keepName, keepTopic);
    }

    private EditorSource source;
    private int topicError, noteError;
    private int nameError;
    private int urlError;
    private boolean zorro;
    private View removeButton;
    private MetadataEditText addressName;
    private TextView addressNameError;
    private MetadataEditText addressTopic;
    private String legacyTopic;
    private boolean keepName, keepTopic;
    private UrlDraftEditText addressUrl;
    private TextView addressUrlError;
    private NoteEditText addressDescription;
    private MaterialButton saveButton;
    private ButtonLook saveLook;
    private ButtonLook visitLook;
    private ButtonLook copyLook;
    private final List<Chip> topicChips = new ArrayList<>();

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScreenCapturePolicy.attachActivity(this);
        this.context = this;

        source = new androidx.lifecycle.ViewModelProvider(this).get(EditorSource.class);
        commonLayout();
        initializeDraft(savedInstanceState);
        if (isFinishing()) return;
        if (source.baseline == null) {
            source.baseline = restoredDraft != null && restoredDraft.containsKey("bookmark.baselineName")
                    ? new Fields(restoredDraft.getString("bookmark.baselineName"), restoredDraft.getString("bookmark.baselineUrl"),
                    restoredDraft.getString("bookmark.baselineTopic"), restoredDraft.getString("bookmark.baselineNote"),
                    restoredDraft.getBoolean("bookmark.baselineKeepName"), restoredDraft.getBoolean("bookmark.baselineKeepTopic"))
                    : fields();
        }
        new crypto.crab.app.purl.ui.DraftBack(this, () -> !source.baseline.equals(fields()));
    }

    private void initializeDraft(Bundle savedInstanceState) {

        if (savedInstanceState != null && savedInstanceState.containsKey("bookmark.edit")) {
            restoredDraft = source.draft.restore(savedInstanceState);
            if (restoredDraft == null) {
                finish();
                return;
            }
            savedInstanceState = restoredDraft;
            staleOmission = savedInstanceState.getBoolean("bookmark.stale");
            editMode = savedInstanceState.getBoolean("bookmark.edit");
            originalUrl = savedInstanceState.getString("bookmark.originalUrl");
            originalName = savedInstanceState.getString("bookmark.originalName");
            storageAvailable = savedInstanceState.getBoolean("bookmark.available");
            savedTimestamp = savedInstanceState.getLong("bookmark.timestamp");
            if (editMode && editable() && source.record == null) {
                try {
                    source.set(readRecord(originalUrl));
                } catch (AddressBookException failure) {
                    storageAvailable = false;
                }
            }
            legacyTopic = savedInstanceState.getString("bookmark.legacyTopic");
            configureMode();
            restoreDraft(savedInstanceState);
            return;
        }

        final String fingerprint = getIntent().getStringExtra(EXPORT_FINGERPRINT);
        final var intentUrl = getIntent().getStringExtra(EDIT_URL_DETAIL);
        if (intentUrl == null && fingerprint == null) {
            configureMode();
            return;
        }
        // A list row is always an edit, even if another editor deleted it before launch.
        editMode = getIntent().getBooleanExtra(EDIT_EXISTING, false);
        originalUrl = editMode ? intentUrl : null;
        originalName = getIntent().getStringExtra(EDIT_URL_NAME);
        try {
            final var record = fingerprint == null ? readRecord(intentUrl)
                    : UrlRecordDao.resolveOmission(getIntent().getIntExtra(EXPORT_INDEX, -1), fingerprint);
            if (record == null && fingerprint != null) {
                staleOmission = true;
                configureMode();
                showStorageFailure(R.string.editor_changed_source);
                return;
            }
            if (record == null) {
                addressUrl.loadBookmark(intentUrl);
                addressName.setText(originalName);
                if (editMode) showStorageFailure(R.string.address_book_missing_original);
            } else {
                editMode = true;
                originalUrl = record.url;
                source.set(record);
                originalName = record.name;
                savedTimestamp = record.timestamp;
                if (BookmarkSavePolicy.oversized(record.topic, addressTopic.limit())) legacyTopic = record.topic;
                bindMetadata(addressName, record.name, true);
                bindMetadata(addressTopic, record.topic, true);
                addressUrl.loadBookmark(record.url);
                addressDescription.loadNote(record.description);
            }
        } catch (AddressBookException failure) {
            storageAvailable = false;
            showStorageFailure(R.string.address_book_unavailable);
        }
        configureMode();
    }

    /** Read-only storage seam (detached copy). Excluded host tests may answer with an immutable synthetic record; writes stay direct. */
    UrlRecord readRecord(final String url) {
        return UrlRecordDao.findByUrl(url);
    }

    /** Read-only storage seam for the topic suggestions: the distinct stored topics. */
    List<String> readTopics() {
        return UrlRecordDao.findAllTopics();
    }

    private void renderDetails(){
        findViewById(R.id.saved_optional).setVisibility(detailsExpanded?View.VISIBLE:View.GONE);
        View title=findViewById(R.id.saved_details);title.setStateDescription(getString(detailsExpanded?R.string.saved_ui_expanded:R.string.saved_ui_collapsed));
        ((ImageView)findViewById(R.id.saved_details_chevron)).setImageResource(zorro?(detailsExpanded?R.drawable.e_ic_chevron_up:R.drawable.e_ic_chevron_down):(detailsExpanded?R.drawable.b_ic_chevron_up:R.drawable.b_ic_chevron_down));
    }
    /** The preview never becomes an editable draft or a persistence value. */
    private void bindMetadata(MetadataEditText field, String draft, boolean preserve) {
        final boolean name = field == addressName;
        final String original = name ? originalName : legacyTopic;
        final boolean legacy = editMode && BookmarkSavePolicy.oversized(original, field.limit());
        final boolean keeping = legacy && preserve;
        if (name) keepName = keeping;
        else keepTopic = keeping;
        final View preview = findViewById(name ? R.id.add_name_preview : R.id.add_topic_preview);
        final MaterialButton toggle = findViewById(name ? R.id.add_replace_name : R.id.add_replace_topic);
        preview.setVisibility(keeping ? View.VISIBLE : View.GONE);
        toggle.setVisibility(legacy && editable() ? View.VISIBLE : View.GONE);
        toggle.setText(name ? (keeping ? R.string.editor_replace_name : R.string.editor_keep_name)
                : (keeping ? R.string.editor_replace_topic : R.string.editor_keep_topic));
        field.setEnabled(!keeping);
        field.setText(keeping ? MetadataEditText.preview(original, 32) : draft);
        if (!name) setTopicChoicesAvailable(!topicChips.isEmpty());
        toggle.setOnClickListener(v -> {
            bindMetadata(field, "", !keeping);
            if (keeping) field.requestFocus();
            renderSaveReason();
        });
    }

    private boolean suggestedTopic(String value) {
        return value != null && !BookmarkSavePolicy.oversized(value, addressTopic.limit()) && !value.isBlank();
    }

    private void showTopicChoices(){
        if (keepTopic) return;
        final List<String> values=new ArrayList<>();try{for(String value:readTopics())if(suggestedTopic(value)&&!values.contains(value))values.add(value);}catch(AddressBookException failure){return;}
        setTopicChoicesAvailable(!values.isEmpty());
        if (values.isEmpty()) return; // A stale arrow must not open a blank chooser.
        savedChoice=SavedUi.dropdown(this,findViewById(R.id.add_topic),R.string.saved_ui_topics,false,(body,dialog)->{for(String value:values){var row=SavedUi.text(this,value,false);row.setMinHeight(SavedUi.dp(this,52));row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setFocusable(true);row.setOnClickListener(v->{addressTopic.setText(value);dialog.dismiss();});body.addView(row);}});
    }
    private void setTopicChoicesAvailable(boolean available) {
        available &= !keepTopic;
        findViewById(R.id.add_topic_help).setVisibility(available ? View.VISIBLE : View.GONE);
        if (zorro) findViewById(R.id.saved_topic_arrow).setVisibility(available ? View.VISIBLE : View.GONE);
        else ((TextInputLayout)findViewById(R.id.add_topic_layout)).setEndIconVisible(available);
    }
    private void showEditorMenu(){
        savedChoice=SavedUi.sheet(this,R.string.saved_ui_menu,(body,dialog)->{
            body.addView(SavedUi.choice(this,R.string.saved_ui_home,R.string.saved_ui_home,R.drawable.b_ic_home,R.drawable.e_saved_home_menu,()->{dialog.dismiss();startActivity(new Intent(this,crypto.crab.app.purl.ui.MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));}));
            body.addView(SavedUi.choice(this,R.string.saved_ui_settings,R.string.saved_ui_settings,R.drawable.b_ic_settings,R.drawable.e_saved_settings_menu,()->{dialog.dismiss();startActivity(new Intent(this,crypto.crab.app.purl.ui.SettingsActivity.class));}));
        });
    }

    /** Preserve native editing/selection while the bounded field owns its inner drag.
     * Uses the established Cleaning gesture policy; no URL text or selection is rewritten. */
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void enableEditableViewportScrolling(final EditText field) {
        final float[] lastY = {0}, downY = {0};
        final boolean[] ownsGesture = {false}, selectedAtDown = {false}, selecting = {false};
        final int touchSlop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        field.setOnTouchListener((view, event) -> {
            if (!event.isFromSource(android.view.InputDevice.SOURCE_TOUCHSCREEN)) return false;
            final var parent = view.getParent();
            if (parent == null) return false;
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN -> {
                    downY[0] = lastY[0] = event.getY();
                    selectedAtDown[0] = field.getSelectionStart() >= 0 && field.getSelectionEnd() >= 0
                            && field.getSelectionStart() != field.getSelectionEnd();
                    selecting[0] = false;
                    ownsGesture[0] = view.canScrollVertically(-1) || view.canScrollVertically(1);
                    if (ownsGesture[0]) parent.requestDisallowInterceptTouchEvent(true);
                }
                case android.view.MotionEvent.ACTION_MOVE -> {
                    if (ownsGesture[0]) {
                        final boolean hasSelection = field.getSelectionStart() >= 0 && field.getSelectionEnd() >= 0
                                && field.getSelectionStart() != field.getSelectionEnd();
                        if (hasSelection && (!selectedAtDown[0] || event.getEventTime() - event.getDownTime()
                                >= android.view.ViewConfiguration.getLongPressTimeout())) selecting[0] = true;
                        final float dy = event.getY() - lastY[0];
                        // Once a long press or double tap starts selecting, the platform must keep
                        // the whole held-finger gesture even when the field is at its scroll edge.
                        if (selecting[0]) parent.requestDisallowInterceptTouchEvent(true);
                        else if (dy != 0 && Math.abs(event.getY() - downY[0]) >= touchSlop)
                            parent.requestDisallowInterceptTouchEvent(view.canScrollVertically(dy < 0 ? 1 : -1));
                        lastY[0] = event.getY();
                    }
                }
                case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    if (ownsGesture[0]) parent.requestDisallowInterceptTouchEvent(false);
                    ownsGesture[0] = false;
                    selecting[0] = false;
                }
            }
            return false;
        });
    }

    private void commonLayout() {
        //EdgeToEdge.enable(this);
        setContentView(R.layout.address_book_detail_activity);
        zorro = AppearanceActivity.isZorro(this);
        keepFooterReachable();

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.add_main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });
        markSavedDestination();
        findViewById(R.id.saved_overflow).setOnClickListener(v->showEditorMenu());
        findViewById(R.id.saved_details).setOnClickListener(v->{detailsExpanded=!detailsExpanded;renderDetails();});
        if(zorro) findViewById(R.id.saved_topic_arrow).setOnClickListener(v->showTopicChoices());
        else ((TextInputLayout)findViewById(R.id.add_topic_layout)).setEndIconOnClickListener(v->showTopicChoices());
        renderDetails();
        if(zorro){
            LinearLayout guidance=findViewById(R.id.saved_guidance);boolean stacked=getResources().getConfiguration().fontScale>=1.6f;
            guidance.setOrientation(stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            View speech=guidance.getChildAt(1);var lp=new LinearLayout.LayoutParams(stacked?-1:0,-2,stacked?0:1);lp.topMargin=SavedUi.dp(this,stacked?8:0);speech.setLayoutParams(lp);SavedUi.speech(speech,stacked);
            LinearLayout error=findViewById(R.id.address_storage_card);error.setOrientation(stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);View errorBubble=findViewById(R.id.saved_editor_error_bubble);errorBubble.setLayoutParams(new LinearLayout.LayoutParams(stacked?-1:0,-2,stacked?0:1));SavedUi.statusSpeech(errorBubble,stacked);
        }

        addressName = findViewById(R.id.add_name);
        addressNameError = findViewById(R.id.add_name_error);
        addressTopic = findViewById(R.id.add_topic);
        addressUrl = findViewById(R.id.add_url);
        addressUrlError = findViewById(R.id.add_url_error);
        addressDescription = findViewById(R.id.add_description);
        addressName.onRefusal = (status, clipboard) -> {
            nameError = status == Status.MALFORMED ? R.string.editor_bad_text : R.string.editor_name_limit;
            renderNameError();
        };
        addressTopic.onRefusal = (status, clipboard) -> {
            topicError = status == Status.MALFORMED ? R.string.editor_bad_text : R.string.editor_topic_limit;
            renderOptionalErrors();
        };
        addressDescription.onRefusal = (status, clipboard) -> {
            noteError = status == Status.MALFORMED ? R.string.editor_bad_text
                    : clipboard ? R.string.editor_note_paste_refused : R.string.editor_note_refused;
            renderOptionalErrors();
        };
        // Keep the approved short visual labels, with full required-field wording in speech.
        // Wrap Material's existing delegate so native value/error/action semantics remain intact.
        for(final int[] entry:new int[][]{{R.id.add_name,R.string.ux_saved_name_required},{R.id.add_url,R.string.ux_saved_url_required}}){
            final EditText field=findViewById(entry[0]);final android.view.View.AccessibilityDelegate original=field.getAccessibilityDelegate();
            field.setAccessibilityDelegate(new android.view.View.AccessibilityDelegate(){
                @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                    if(original!=null)original.onInitializeAccessibilityNodeInfo(host,info);else super.onInitializeAccessibilityNodeInfo(host,info);
                    info.setHintText(getString(entry[1]));if(field.getText().length()==0)info.setText(getString(entry[1]));
                }
                @Override public boolean dispatchPopulateAccessibilityEvent(View host,android.view.accessibility.AccessibilityEvent event){return original!=null?original.dispatchPopulateAccessibilityEvent(host,event):super.dispatchPopulateAccessibilityEvent(host,event);}
                @Override public void onInitializeAccessibilityEvent(View host,android.view.accessibility.AccessibilityEvent event){if(original!=null)original.onInitializeAccessibilityEvent(host,event);else super.onInitializeAccessibilityEvent(host,event);}
                @Override public void onPopulateAccessibilityEvent(View host,android.view.accessibility.AccessibilityEvent event){if(original!=null)original.onPopulateAccessibilityEvent(host,event);else super.onPopulateAccessibilityEvent(host,event);}
                @Override public boolean onRequestSendAccessibilityEvent(ViewGroup host,View child,android.view.accessibility.AccessibilityEvent event){return original!=null?original.onRequestSendAccessibilityEvent(host,child,event):super.onRequestSendAccessibilityEvent(host,child,event);}
                @Override public void sendAccessibilityEvent(View host,int type){if(original!=null)original.sendAccessibilityEvent(host,type);else super.sendAccessibilityEvent(host,type);}
                @Override public void sendAccessibilityEventUnchecked(View host,android.view.accessibility.AccessibilityEvent event){if(original!=null)original.sendAccessibilityEventUnchecked(host,event);else super.sendAccessibilityEventUnchecked(host,event);}
                @Override public boolean performAccessibilityAction(View host,int action,Bundle args){return original!=null?original.performAccessibilityAction(host,action,args):super.performAccessibilityAction(host,action,args);}
                @Override public android.view.accessibility.AccessibilityNodeProvider getAccessibilityNodeProvider(View host){return original!=null?original.getAccessibilityNodeProvider(host):super.getAccessibilityNodeProvider(host);}
            });
        }
        // Names and topics wrap. UrlDraftEditText switches very long links to horizontal scrolling. Enter moves on in all three fields.
        for (final EditText field : new EditText[]{addressName, addressTopic, addressUrl}) {
            if (field != addressUrl) {
                // Reject whole edits in code points before any platform clipping.
                field.setFilters(java.util.Arrays.stream(field.getFilters())
                        .filter(filter -> !(filter instanceof android.text.InputFilter.LengthFilter))
                        .toArray(android.text.InputFilter[]::new));
                field.setHorizontallyScrolling(false);
            }
            field.setMaxLines(field.getId()==R.id.add_url?4:2);
        }
        for (final EditText field : new EditText[]{addressName, addressTopic, addressUrl, addressDescription}) {
            field.setSaveEnabled(false); // The editor owns text and selection exactly once.
            enableEditableViewportScrolling(field);
        }
        if (!zorro) for (final int id : new int[]{R.id.add_name_layout, R.id.add_url_layout}) {
            final TextInputLayout layout = findViewById(id);
            layout.setEndIconMode(TextInputLayout.END_ICON_CUSTOM);
            layout.setEndIconDrawable(R.drawable.b_ic_error);
            layout.setEndIconTintList(ColorStateList.valueOf(getColor(R.color.b_error)));
            layout.setEndIconContentDescription(R.string.editor_field_error);
            layout.setEndIconOnClickListener(null); // a status mark, not a button: the reason below is the announced text
            layout.setEndIconVisible(false);
        }
        addressUrl.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                renderDestination();
                // A non-empty link is checked as it is typed; an empty one keeps only an error a command already showed.
                final var entered = text.toString();
                urlError = !entered.isEmpty() ? (BookmarkUrlValidator.isValid(entered) ? 0 : R.string.error_add_not_valid_url)
                        : urlError == R.string.error_add_empty_url ? urlError : 0;
                renderUrlError();
                updateCommands();
                renderOpenExisting();
            }
            @Override public void afterTextChanged(Editable text) { }
        });
        for (final EditText field : new EditText[]{addressName, addressTopic, addressDescription}) {
            field.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
                @Override public void afterTextChanged(Editable text) { }
                @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                    if (field == addressTopic) syncTopicChips();
                    if (field == addressName && nameError != 0) {
                        nameError = nameProblem();
                        renderNameError();
                    } else if (field == addressTopic && topicError != 0) {
                        topicError = topicProblem();
                        renderOptionalErrors();
                    } else if (field == addressDescription) {
                        noteError = 0;
                        renderNoteFeedback();
                    }
                    if (source.nameBlocks || source.topicBlocks || source.noteBlocks) renderSaveReason();
                }
            });
        }
        renderDestination();

        removeButton = findViewById(R.id.remove_address);
        saveButton = findViewById(R.id.add_save);
        saveLook = new ButtonLook(saveButton);
        visitLook = new ButtonLook(findViewById(R.id.add_visit));
        copyLook = new ButtonLook(findViewById(R.id.add_clipboard));
        balanceEditActions();

        saveButton.setOnClickListener(v->{
            //validation
            if (editable() && validate()) {
                var newRecordUrl = new UrlRecord();
                newRecordUrl.name = nameValue();
                final String topic = topicValue();
                newRecordUrl.topic = source.record != null && java.util.Objects.equals(topic, source.record.topic)
                        ? source.record.topic : topic.trim();
                newRecordUrl.url = addressUrl.getText().toString();
                newRecordUrl.description = noteValue();
                newRecordUrl.timestamp = System.currentTimeMillis();
                try {
                    final var result = editMode ? UrlRecordDao.edit(originalUrl, newRecordUrl)
                            : UrlRecordDao.create(newRecordUrl);
                    if (result == UrlRecordDao.SaveResult.SAVED) {
                        finish();
                    } else if (result == UrlRecordDao.SaveResult.INVALID_DRAFT) {
                        // Only the transaction can know if the legacy exception still applies.
                        conflictUrl = null;
                        showStorageFailure(R.string.editor_changed_source);
                    } else {
                        conflictUrl = result == UrlRecordDao.SaveResult.CONFLICT ? newRecordUrl.url : null;
                        showStorageFailure(result == UrlRecordDao.SaveResult.CONFLICT
                                ? R.string.address_book_url_conflict : R.string.address_book_missing_original);
                    }
                } catch (AddressBookException failure) {
                    conflictUrl = null;
                    showStorageFailure(R.string.address_book_save_failed);
                }
            }
        });
        // Read-only navigation to the record that already owns the URL; this draft stays here underneath.
        findViewById(R.id.address_open_existing).setOnClickListener(v -> {
            if (isSafeContext(context) && conflictUrl != null) startActivity(new Intent(this, AddressBookDetailActivity.class)
                    .putExtra(EDIT_URL_DETAIL, conflictUrl).putExtra(EDIT_EXISTING, true));
        });
    }

    private void configureMode() {
        setTitle(editMode ? R.string.editor_title_edit : R.string.editor_title_add); // the window's accessible name
        saveButton.setText(R.string.saved_ui_save);
        removeButton.setVisibility(editMode && editable() ? View.VISIBLE : View.GONE);
        findViewById(R.id.add_visit).setVisibility(editMode && editable() ? View.VISIBLE : View.GONE);
        findViewById(R.id.add_clipboard).setVisibility(editMode && editable() ? View.VISIBLE : View.GONE);
        findViewById(R.id.add_actions).setVisibility(editMode && editable() ? View.VISIBLE : View.GONE);
        if (editable()) loadTopicSuggestions();
        else setTopicChoicesAvailable(false);
        renderDestination();
        updateCommands();
        if (!editMode) return;
        ((TextView) findViewById(R.id.label)).setText(R.string.editor_title_edit);
        if (!editable()) return;
        removeButton.setOnClickListener(v -> showDeleteDialog());
        findViewById(R.id.add_visit).setOnClickListener(v -> {
            if (isSafeContext(context) && validateUrl()) {
                final var intent = crypto.crab.app.purl.utils.RequestUtils.viewerIntent(this, addressUrl.getText().toString());
                startActivity(intent);
            }
        });
        findViewById(R.id.add_clipboard).setOnClickListener(v -> {
            if (isSafeContext(context) && validateUrl()) {
                final var visibleUrl = addressUrl.getText().toString();
                crypto.crab.app.purl.utils.LinkCopy.copy(context, visibleUrl);
            }
        });
    }

    @Override
    protected void onSaveInstanceState(final Bundle out) {
        super.onSaveInstanceState(out);
        final var state = new Bundle();
        state.putBoolean("bookmark.stale", staleOmission);
        state.putInt("bookmark.nameStart", addressName.getSelectionStart());
        state.putInt("bookmark.nameEnd", addressName.getSelectionEnd());
        state.putInt("bookmark.topicStart", addressTopic.getSelectionStart());
        state.putInt("bookmark.topicEnd", addressTopic.getSelectionEnd());
        state.putBoolean("bookmark.edit", editMode);
        state.putString("bookmark.originalUrl", originalUrl);
        state.putString("bookmark.originalName", originalName);
        state.putString("bookmark.legacyTopic", legacyTopic);
        state.putBoolean("bookmark.keepName", keepName);
        state.putBoolean("bookmark.keepTopic", keepTopic);
        state.putBoolean("bookmark.available", storageAvailable);
        state.putLong("bookmark.timestamp", savedTimestamp);
        state.putBoolean("bookmark.detailsExpanded",detailsExpanded);
        state.putString("bookmark.name", addressName.getText().toString());
        state.putString("bookmark.topic", addressTopic.getText().toString());
        addressUrl.saveDraft(state, "bookmark.url");
        state.putString("bookmark.description", addressDescription.getText().toString());
        state.putInt("bookmark.storageError", storageError);
        state.putString("bookmark.conflictUrl", conflictUrl);
        state.putInt("bookmark.nameError", nameError);
        state.putInt("bookmark.topicError", topicError);
        state.putInt("bookmark.noteError", noteError);
        state.putInt("bookmark.noteStart", addressDescription.getSelectionStart());
        state.putInt("bookmark.noteEnd", addressDescription.getSelectionEnd());
        state.putInt("bookmark.urlError", urlError);
        final var baseline = source.baseline;
        if (baseline != null) {
            state.putString("bookmark.baselineName", baseline.name());
            state.putString("bookmark.baselineUrl", baseline.url());
            state.putString("bookmark.baselineTopic", baseline.topic());
            state.putString("bookmark.baselineNote", baseline.note());
            state.putBoolean("bookmark.baselineKeepName", baseline.keepName());
            state.putBoolean("bookmark.baselineKeepTopic", baseline.keepTopic());
        }
        source.draft.save(out, state);
    }

    @Override
    protected void onRestoreInstanceState(final Bundle state) {
        super.onRestoreInstanceState(state);
        // Explicit draft state wins over the framework's widget restoration ordering.
        if (restoredDraft != null) restoreDraft(restoredDraft);
        restoredDraft = null;
    }

    private static void restoreSelection(Bundle state, String key, EditText field) {
        int start = state.getInt(key + "Start", -1), end = state.getInt(key + "End", -1);
        if (Math.min(start, end) >= 0 && Math.max(start, end) <= field.length())
            field.setSelection(start, end);
    }

    private void restoreDraft(final Bundle state) {
        detailsExpanded=state.getBoolean("bookmark.detailsExpanded",true);renderDetails();
        bindMetadata(addressName, state.getString("bookmark.name", ""), state.getBoolean("bookmark.keepName"));
        bindMetadata(addressTopic, state.getString("bookmark.topic", ""), state.getBoolean("bookmark.keepTopic"));
        restoreSelection(state, "bookmark.name", addressName);
        restoreSelection(state, "bookmark.topic", addressTopic);
        addressUrl.restoreDraft(state, "bookmark.url");
        addressDescription.loadNote(state.getString("bookmark.description", ""));
        final int start = state.getInt("bookmark.noteStart", -1);
        final int end = state.getInt("bookmark.noteEnd", -1);
        if (Math.min(start, end) >= 0 && Math.max(start, end) <= addressDescription.length())
            addressDescription.setSelection(start, end);
        storageError = storageAvailable ? state.getInt("bookmark.storageError") : R.string.address_book_unavailable;
        conflictUrl = state.getString("bookmark.conflictUrl");
        nameError = state.getInt("bookmark.nameError");
        topicError = state.getInt("bookmark.topicError");
        noteError = state.getInt("bookmark.noteError");
        renderOptionalErrors();
        urlError = state.getInt("bookmark.urlError");
        renderStorageError();
        renderNameError();
        renderUrlError();
        updateCommands();
    }

    private static void renderError(final TextView view, final int message) {
        view.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) view.setText(message);
    }

    @Override
    protected void onPause() {
        super.onPause();
        resetDeleteDialog();
        if(savedChoice!=null){savedChoice.dismiss();savedChoice=null;}
    }

    @Override protected void onResume() {
        super.onResume();
        refreshLanguage();
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

    // Empty fields cannot represent the difference between imported null and empty.
    private String value(EditText field, String original) {
        return source.record != null && original == null && field.length() == 0 ? null : field.getText().toString();
    }

    private String nameValue() { return keepName ? originalName : value(addressName, source.record == null ? null : source.record.name); }
    private String topicValue() { return keepTopic ? legacyTopic : value(addressTopic, source.record == null ? null : source.record.topic); }
    private String noteValue() { return value(addressDescription, source.record == null ? null : source.record.description); }

    private int problem(Status status, int limitMessage) {
        return switch (status) {
            case REQUIRED -> R.string.error_add_empty_name;
            case TOO_LONG -> limitMessage;
            case MALFORMED -> R.string.editor_bad_text;
            default -> 0;
        };
    }

    private int nameProblem() {
        return problem(BookmarkSavePolicy.name(nameValue(), source.record), R.string.editor_name_limit);
    }

    private int topicProblem() {
        return problem(BookmarkSavePolicy.topic(topicValue(), source.record), R.string.editor_topic_limit);
    }

    private int noteProblem() {
        return problem(BookmarkSavePolicy.description(noteValue(), source.record), R.string.editor_note_limit);
    }

    private void renderOptionalErrors() {
        final TextInputLayout topic = findViewById(R.id.add_topic_layout);
        final TextInputLayout note = findViewById(R.id.add_description_layout);
        final var color = ColorStateList.valueOf(getColor(zorro ? R.color.e_cut_text : R.color.b_error));
        topic.setErrorTextColor(color);
        note.setErrorTextColor(color);
        topic.setErrorIconDrawable(null); // Preserve the topic chooser.
        note.setErrorIconDrawable(null);
        topic.setError(topicError == 0 ? null : getString(topicError));
        renderNoteFeedback();
    }

    private void renderNoteFeedback() {
        final TextInputLayout note = findViewById(R.id.add_description_layout);
        note.setError(noteError == 0 ? null : getString(noteError));
        final int hint = noteError != 0 ? 0 : BookmarkSavePolicy.noteAtLimit(addressDescription.getText())
                ? R.string.editor_note_exact : zorro ? 0 : R.string.editor_optional_clear;
        note.setHelperText(hint == 0 ? null : getString(hint));
    }

    private boolean validate() {
        nameError = nameProblem();
        topicError = topicProblem();
        noteError = noteProblem();
        renderNameError();
        final boolean validUrl = validateUrl();
        if (topicError != 0 || noteError != 0) {
            detailsExpanded = true;
            renderDetails();
        }
        renderOptionalErrors();
        if (nameError != 0 || !validUrl || topicError != 0 || noteError != 0) {
            final View target = findViewById(nameError != 0 ? R.id.add_name_error
                    : !validUrl ? R.id.add_url_error
                    : topicError != 0 ? R.id.add_topic_layout : R.id.add_description_layout);
            target.post(() -> target.requestRectangleOnScreen(
                    new android.graphics.Rect(0, 0, target.getWidth(), target.getHeight())));
            return false;
        }
        return !BookmarkSavePolicy.url(addressUrl.getText().toString(), originalUrl).refused();
    }

    private boolean validateUrl() {
        final var entered = addressUrl.getText().toString();
        urlError = entered.isEmpty() ? R.string.error_add_empty_url
                : BookmarkUrlValidator.isValid(entered) ? 0 : R.string.error_add_not_valid_url;
        renderUrlError();
        return urlError == 0;
    }

    private void showDeleteDialog() {
        if (deleteDialog != null) {
            deleteDialog.dismiss();
        }

        // The confirmation names the SAVED record (original key), never the edited draft: that key is what Delete removes.
        final String shownName = originalName == null || originalName.isBlank() ? originalUrl : MetadataEditText.preview(originalName, BookmarkSavePolicy.MAX_NAME);
        deleteDialog = new Dialog(context);
        deleteDialog.setTitle(context.getString(R.string.saved_ui_delete_title));
        deleteDialog.setContentView(skinLayout(this, R.layout.address_book_editor_delete_dialog));
        deleteDialog.setCanceledOnTouchOutside(true);

        final TextView name = deleteDialog.findViewById(R.id.editor_delete_name);
        if (name != null) { // Zorro: fixed question, the record's name and URL in a well
            name.setText(shownName);
            name.setVisibility(originalName == null || originalName.isBlank() ? View.GONE : View.VISIBLE);
        } else {
            ((TextView) deleteDialog.findViewById(R.id.editor_delete_title)).setText(
                    context.getString(R.string.saved_ui_delete_title));
        }
        ((TextView) deleteDialog.findViewById(R.id.editor_delete_url)).setText(originalUrl);

        deleteDialog.findViewById(R.id.address_remove_yes).setOnClickListener(v1 -> {
            try {
                UrlRecordDao.deleteAddress(originalUrl);
                resetDeleteDialog();
                finish();
            } catch (AddressBookException failure) {
                resetDeleteDialog();
                conflictUrl = null;
                showStorageFailure(R.string.address_book_delete_failed);
            }
        });
        deleteDialog.findViewById(R.id.address_remove_no).setOnClickListener(v2 -> {
            resetDeleteDialog();
        });

        // A cancel is delivered later through the message queue: it may only close the dialog it belongs to.
        final Dialog shown = deleteDialog;
        deleteDialog.setOnCancelListener(dialogLocal -> {
            if (deleteDialog == shown) resetDeleteDialog();
        });

        // The designed panel carries its own surface: a transparent window, at most 420dp wide and 16dp from each screen edge.
        final float density = getResources().getDisplayMetrics().density;
        deleteDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        WindowManager.LayoutParams params = deleteDialog.getWindow().getAttributes();
        params.width = Math.min(Math.round(420 * density), getResources().getDisplayMetrics().widthPixels - Math.round(32 * density));
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        deleteDialog.getWindow().setAttributes(params);
        ScreenCapturePolicy.showDialog(deleteDialog, this);
    }

    private void resetDeleteDialog() {
        if (deleteDialog != null) {
            deleteDialog.dismiss();
            deleteDialog = null;
        }
    }

    private void showStorageFailure(final int messageResource) {
        storageError = messageResource;
        renderStorageError();
        final ScrollView scroll = findViewById(R.id.editor_scroll);
        scroll.post(() -> scroll.smoothScrollTo(0, 0)); // the banner heads the form
    }

    // ---- Presentation of the existing state (no command or storage authority below) ----

    /** Banner: what did not happen (title) and the existing localized reason; a conflict also offers the record that owns the URL. */
    private void renderStorageError() {
        findViewById(R.id.address_storage_card).setVisibility(storageError == 0 ? View.GONE : View.VISIBLE);
        renderError(findViewById(R.id.address_storage_error), storageError==R.string.address_book_url_conflict?R.string.saved_ui_conflict_body:storageError);
        if (storageError != 0) ((TextView) findViewById(R.id.address_storage_title)).setText(
                storageError == R.string.address_book_unavailable ? R.string.editor_unavailable_title
                        : storageError == R.string.address_book_delete_failed ? R.string.editor_not_deleted : R.string.editor_not_saved);
        renderOpenExisting();
        if(zorro) findViewById(R.id.saved_guidance).setVisibility(storageError==0?View.VISIBLE:View.GONE);
    }

    /** Open the existing saved link only while the visible link is exactly the one the refused Save found already saved. */
    private void renderOpenExisting() {
        final boolean visibleConflict = conflictUrl != null && addressUrl != null && conflictUrl.equals(addressUrl.getText().toString());
        findViewById(R.id.address_open_existing).setVisibility(
                storageError == R.string.address_book_url_conflict && visibleConflict ? View.VISIBLE : View.GONE);
    }

    private void renderNameError() {
        renderError(addressNameError, nameError);
        renderFieldError(R.id.add_name_layout, R.id.add_name_error_row, R.id.add_name_label, nameError != 0);
    }

    private void renderUrlError() {
        renderError(addressUrlError, urlError);
        renderFieldError(R.id.add_url_layout, R.id.add_url_error_row, R.id.add_url_label, urlError != 0);
    }

    /** B: 2dp error stroke, error label and end error mark. E: cut-colour label, 3dp cut stroke and the warning row. */
    private void renderFieldError(final int layoutId, final int rowId, final int labelId, final boolean error) {
        final TextInputLayout layout = findViewById(layoutId);
        final float density = getResources().getDisplayMetrics().density;
        final int errorColor = getColor(zorro ? R.color.e_cut_text : R.color.b_error);
        final var errorStroke = new ColorStateList(new int[][]{{android.R.attr.state_focused}, {}}, new int[]{errorColor, errorColor});
        layout.setBoxStrokeColorStateList(error ? errorStroke
                : getColorStateList(zorro ? R.color.e_field_stroke : R.color.b_field_stroke));
        if (zorro) {
            layout.setBoxStrokeWidth(Math.round((error ? 3 : 2) * density));
            layout.setBoxStrokeWidthFocused(Math.round(3 * density));
            final View row = findViewById(rowId);
            if (row != null) row.setVisibility(error ? View.VISIBLE : View.GONE);
            final TextView label = findViewById(labelId);
            if (label != null) label.setTextColor(getColor(error ? R.color.e_cut_text : R.color.e_ink));
        } else {
            layout.setBoxStrokeWidth(Math.round((error ? 2 : 1) * density));
            layout.setBoxStrokeWidthFocused(Math.round(2 * density));
            layout.setHintTextColor(error ? ColorStateList.valueOf(errorColor) : ColorStateList.valueOf(getColor(R.color.b_primary)));
            layout.setDefaultHintTextColor(error ? ColorStateList.valueOf(errorColor)
                    : ColorStateList.valueOf(getColor(R.color.b_on_surface_variant)));
            layout.setEndIconVisible(error);
        }
    }

    /** Destination recomputed locally from the visible link (D-2), with the record's last-save time in Edit. */
    private void renderDestination() {
        final TextView destination = findViewById(R.id.address_destination);
        final TextView meta = findViewById(R.id.address_meta);
        final String visible = addressUrl == null ? "" : addressUrl.getText().toString();
        final var kind = ViewerDestination.classifyUrl(visible).kind();
        final var label = DestinationLabels.destination(context, visible);
        if (!label.contentEquals(destination.getText())) destination.setText(label);
        final String saved = editMode && savedTimestamp > 0
                ? getString(R.string.editor_saved_at, DD_MM_YY_HH_MM_DATE_FORMAT.format(new Date(savedTimestamp))) : null;
        // An empty field has no destination yet. Required-field errors remain
        // owned by Save/Visit/Copy; a loaded record keeps its actual saved time.
        final boolean entered = !visible.isEmpty();
        destination.setVisibility(entered ? View.VISIBLE : View.GONE);
        findViewById(R.id.address_meta_row).setVisibility(entered || (!zorro && saved != null) ? View.VISIBLE : View.GONE);
        final String described = getString(R.string.editor_destination_description, label);
        if (zorro) {
            meta.setVisibility(saved == null ? View.GONE : View.VISIBLE);
            if (saved != null) meta.setText(saved);
            final ImageView icon = findViewById(R.id.address_destination_icon);
            icon.setImageResource(kind == ViewerDestination.Kind.ONION ? R.drawable.e_ic_tor
                    : kind == ViewerDestination.Kind.UNSUPPORTED_I2P ? R.drawable.e_ic_i2p
                    : kind == ViewerDestination.Kind.INVALID ? R.drawable.e_ic_warning : R.drawable.e_ic_globe);
            findViewById(R.id.address_meta_row).setContentDescription(described);
        } else {
            final String prefix = getString(R.string.editor_destination_prefix);
            meta.setText(!entered ? saved : saved == null ? prefix : saved + " · " + prefix);
            findViewById(R.id.address_meta_row).setContentDescription(!entered ? saved : saved == null ? described : saved + " · " + described);
        }
    }

    /** Equal space for the two local editor commands; complete labels stack
     * when either icon/text group would not fit half of the actual pane. */
    private void balanceEditActions() {
        final LinearLayout actions = findViewById(R.id.add_actions);
        final MaterialButton visit = findViewById(R.id.add_visit), copy = findViewById(R.id.add_clipboard);
        final int gap = Math.round(12 * getResources().getDisplayMetrics().density);
        final int[] applied = {-1};
        actions.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            final int available = right - left - actions.getPaddingLeft() - actions.getPaddingRight();
            if (available <= 0) return;
            final int half = (available - gap) / 2;
            boolean fits = true;
            for (final MaterialButton button : new MaterialButton[]{visit, copy}) {
                final int chrome = button.getPaddingLeft() + button.getPaddingRight()
                        + (button.getIcon() == null ? 0 : button.getIconSize() + button.getIconPadding());
                if (android.text.Layout.getDesiredWidth(button.getText(), button.getPaint()) + chrome > half) fits = false;
            }
            final int orientation = fits ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL;
            if (orientation == applied[0]) return;
            actions.post(() -> {
                if (orientation == applied[0]) return;
                applied[0] = orientation;
                actions.setOrientation(orientation);
                final var first = new LinearLayout.LayoutParams(orientation == LinearLayout.HORIZONTAL ? 0 : -1, -2,
                        orientation == LinearLayout.HORIZONTAL ? 1 : 0);
                final var second = new LinearLayout.LayoutParams(first);
                if (orientation == LinearLayout.HORIZONTAL) second.setMarginStart(gap);
                else second.topMargin = gap;
                visit.setLayoutParams(first);
                copy.setLayoutParams(second);
            });
        });
    }

    /**
     * A non-empty link that fails validation can only be refused, so Save waits with its reason (both skins) and Clear also locks
     * Visit/Copy link as drawn. Empty fields keep the original Save-time errors. Storage unavailability disables Save as before.
     */
    private void updateCommands() {
        if (saveButton == null) return;
        final var url = addressUrl.getText().toString();
        final boolean linkBlocked = !url.isEmpty() && !BookmarkUrlValidator.isValid(url);
        saveLook.apply(editable() && !linkBlocked && (url.isEmpty()
                || !BookmarkSavePolicy.url(url, originalUrl).refused()));
        if (!zorro) {
            visitLook.apply(!linkBlocked);
            copyLook.apply(!linkBlocked);
        }
        renderSaveReason();
    }

    private void renderSaveReason() {
        if (saveButton == null) return;
        final String url = addressUrl.getText().toString();
        final int reason;
        if (staleOmission) reason = 0; // The specific banner already explains why.
        else if (!storageAvailable) reason = R.string.editor_save_unavailable;
        else if (!url.isEmpty() && urlError != 0) reason = zorro ? R.string.editor_save_reason_zorro
                : editMode ? R.string.editor_save_reason_clear : R.string.editor_save_reason_add_clear;
        else reason = switch (BookmarkSavePolicy.url(url, originalUrl)) {
            case AT_LIMIT -> R.string.editor_url_fits;
            case TOO_LONG -> R.string.editor_url_limit;
            case UNCHANGED_LONG_URL -> R.string.editor_url_unchanged;
            case BLOCKS_BACKUP -> R.string.editor_url_backup;
            default -> 0;
        };
        final var messages = new ArrayList<String>();
        if (reason != 0) messages.add(getString(reason));
        final var original = source.record;
        if (storageAvailable && original != null) {
            final var fields = new ArrayList<String>();
            if (source.nameBlocks && original.name.equals(nameValue()))
                fields.add(getString(R.string.editor_name));
            if (source.topicBlocks && original.topic.equals(topicValue()))
                fields.add(getString(R.string.editor_topic));
            if (source.noteBlocks && original.description.contentEquals(addressDescription.getText()))
                fields.add(getString(R.string.editor_description_clear));
            if (!fields.isEmpty()) messages.add(getString(R.string.editor_backup_fields, String.join(", ", fields)));
        }
        final TextView reasonText = findViewById(R.id.add_save_reason);
        final String message = String.join("\n", messages);
        findViewById(R.id.add_save_reason_row).setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
        // Zorro's hourglass belongs only to a disabled command. Clear's icon is informational.
        findViewById(R.id.add_save_reason_icon).setVisibility(zorro && saveButton.isEnabled() ? View.GONE : View.VISIBLE);
        if (!message.contentEquals(reasonText.getText())) reasonText.setText(message);
    }

    /** Enabled versus waiting look of one command button, reversible without restyling (same view, id and listener). */
    private final class ButtonLook {
        private final MaterialButton button;
        private final Drawable icon;
        private final ColorStateList background, stroke, text, iconTint;
        private final int strokeWidth;

        ButtonLook(final MaterialButton button) {
            this.button = button;
            icon = button.getIcon();
            // Restore the enabled fill after a long or invalid link becomes valid.
            final var tint = button.getBackgroundTintList();
            background = !zorro && button == saveButton ? DisabledActionStyle.enabledFill(tint) : tint;
            stroke = button.getStrokeColor();
            text = button.getTextColors();
            iconTint = button.getIconTint();
            strokeWidth = button.getStrokeWidth();
        }

        void apply(final boolean enabled) {
            button.setEnabled(enabled);
            if (zorro) { // E Button.Off: page fill and dim label from the button's own selectors, hourglass, dashed outline
                button.setIcon(enabled ? icon : getDrawable(R.drawable.e_ic_wait));
                button.setStrokeWidth(enabled ? strokeWidth : 0);
                button.setForeground(enabled ? null : getDrawable(R.drawable.e_editor_button_off_outline));
                return;
            }
            // B Btn.Disabled: disabled container, 2dp disabled outline, lock icon
            final int disabled = getColor(R.color.b_on_disabled);
            button.setIcon(enabled ? icon : getDrawable(R.drawable.b_ic_lock));
            button.setBackgroundTintList(enabled ? background : ColorStateList.valueOf(getColor(R.color.b_disabled_container)));
            button.setStrokeColor(enabled ? stroke : ColorStateList.valueOf(getColor(R.color.b_disabled_outline)));
            button.setStrokeWidth(enabled ? strokeWidth : Math.round(2 * getResources().getDisplayMetrics().density));
            button.setTextColor(enabled ? text : ColorStateList.valueOf(disabled));
            button.setIconTint(enabled ? iconTint : ColorStateList.valueOf(disabled));
        }
    }

    /** Existing topics from the address book (read-only), each a chip that fills in the topic; the typed topic is the checked one. */
    private void loadTopicSuggestions() {
        final ViewGroup group = findViewById(R.id.add_topic_suggestions);
        group.removeAllViews();
        topicChips.clear();
        final List<String> topics = new ArrayList<>();
        try {
            for (final String stored : readTopics()) {
                if (!suggestedTopic(stored)) continue;
                final String topic = stored.trim();
                if (!topics.contains(topic)) topics.add(topic);
            }
        } catch (AddressBookException failure) {
            topics.clear(); // suggestions are optional; Save reports its own storage result
        }
        setTopicChoicesAvailable(!topics.isEmpty());
        group.setVisibility(View.GONE);
        group.setContentDescription(getString(zorro ? R.string.editor_topic_existing_zorro : R.string.editor_topic_help_clear));
        final var inflater = LayoutInflater.from(this);
        for (final String topic : topics) {
            final Chip chip = (Chip) inflater.inflate(skinLayout(this, R.layout.address_book_editor_topic_chip), group, false);
            chip.setText(topic);
            chip.setOnClickListener(v -> {
                if (keepTopic) return;
                final boolean selected = topic.equals(addressTopic.getText().toString().trim());
                addressTopic.setText(selected ? "" : topic);
                addressTopic.setSelection(addressTopic.getText().length());
                syncTopicChips();
            });
            group.addView(chip);
            topicChips.add(chip);
        }
        syncTopicChips();
    }

    private void syncTopicChips() {
        if (addressTopic == null) return;
        final String typed = addressTopic.getText().toString().trim();
        for (final Chip chip : topicChips) chip.setChecked(typed.equals(chip.getText().toString()));
    }

    /** Wide Clear rail: the editor belongs to Saved, so Saved is the selected destination (selected destinations do nothing). */
    private void markSavedDestination() {
        final View saved = findViewById(R.id.nav_saved);
        if (saved == null) return;
        saved.setSelected(true);
        // bindCommands unchecked it, and a RadioGroup keeps that id: re-checking the button alone is undone by the group.
        if (saved.getParent() instanceof RadioGroup group) {
            group.clearCheck();
            group.check(R.id.nav_saved);
        } else if (saved instanceof CompoundButton radio) radio.setChecked(true);
        saved.setStateDescription(getString(R.string.appearance_selected));
        saved.setOnClickListener(null);
        saved.setClickable(true);
    }

    /** Retain a usable editor viewport on very short screens at large text. */
    private void keepFooterReachable() {
        var configuration = getResources().getConfiguration();
        if (configuration.fontScale < 1.3f || configuration.screenHeightDp >= 600) return;

        View footer = findViewById(R.id.add_footer);
        LinearLayout form = findViewById(R.id.editor_form);
        ((ViewGroup) footer.getParent()).removeView(footer);
        if (zorro) {
            footer.setBackground(null);
            footer.setPadding(0, SavedUi.dp(this, 16), 0, 0);
        } else {
            footer.findViewById(R.id.add_footer_divider).setVisibility(View.GONE);
            footer.findViewById(R.id.add_footer_surface).setBackground(null);
            footer.findViewById(R.id.add_footer_column).setPadding(0, SavedUi.dp(this, 16), 0, 0);
        }
        form.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

}
