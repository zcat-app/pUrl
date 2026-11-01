package crypto.crab.app.purl.ui.addressbook;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.TextUtils.DD_MM_YY_HH_MM_DATE_FORMAT;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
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
import android.widget.Toast;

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
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.model.AddressBookException;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.BookmarkUrlValidator;
import crypto.crab.app.purl.utils.DestinationLabels;
import crypto.crab.app.purl.utils.ViewerDestination;


public class AddressBookDetailActivity extends crypto.crab.app.purl.ui.AppearanceActivity {

    public static final String EDIT_URL_DETAIL = "crypto.crab.app.purl.EDIT_URL_DETAIL";
    public static final String EDIT_URL_NAME = "crypto.crab.app.purl.EDIT_URL_NAME";
    public static final String EDIT_EXISTING = "crypto.crab.app.purl.EDIT_EXISTING";
    private Context context;
    private Dialog deleteDialog;
    private boolean editMode;
    private String originalUrl;
    private String originalName;
    /** Last-save time of the loaded record (0 when new or unknown); shown only, the DAO alone writes it on success. */
    private long savedTimestamp;
    /** The draft URL a refused Save found already saved: Open the existing saved link opens exactly that record. */
    private String conflictUrl;
    private boolean storageAvailable = true;
    private int storageError;
    private int nameError;
    private int urlError;
    private boolean zorro;
    private View removeButton;
    private EditText addressName;
    private TextView addressNameError;
    private EditText addressTopic;
    private EditText addressUrl;
    private TextView addressUrlError;
    private EditText addressDescription;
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

        commonLayout();

        if (savedInstanceState != null && savedInstanceState.containsKey("bookmark.edit")) {
            editMode = savedInstanceState.getBoolean("bookmark.edit");
            originalUrl = savedInstanceState.getString("bookmark.originalUrl");
            originalName = savedInstanceState.getString("bookmark.originalName");
            storageAvailable = savedInstanceState.getBoolean("bookmark.available");
            savedTimestamp = savedInstanceState.getLong("bookmark.timestamp");
            configureMode();
            restoreDraft(savedInstanceState);
            return;
        }

        final var intentUrl = getIntent().getStringExtra(EDIT_URL_DETAIL);
        if (intentUrl == null) {
            configureMode();
            return;
        }
        // A list row is always an edit, even if another editor deleted it before launch.
        editMode = getIntent().getBooleanExtra(EDIT_EXISTING, false);
        originalUrl = editMode ? intentUrl : null;
        originalName = getIntent().getStringExtra(EDIT_URL_NAME);
        try {
            final var record = readRecord(intentUrl);
            if (record == null) {
                addressUrl.setText(intentUrl);
                addressName.setText(originalName);
                if (editMode) showStorageFailure(R.string.address_book_missing_original);
            } else {
                editMode = true;
                originalUrl = record.url;
                originalName = record.name;
                savedTimestamp = record.timestamp;
                addressName.setText(record.name);
                addressTopic.setText(record.topic);
                addressUrl.setText(record.url);
                addressDescription.setText(record.description);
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

    private void commonLayout() {
        //EdgeToEdge.enable(this);
        setContentView(R.layout.address_book_detail_activity);
        zorro = AppearanceActivity.isZorro(this);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.add_main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });
        markSavedDestination();
        if (!zorro) keepFooterReachable();

        addressName = findViewById(R.id.add_name);
        addressNameError = findViewById(R.id.add_name_error);
        addressTopic = findViewById(R.id.add_topic);
        addressUrl = findViewById(R.id.add_url);
        addressUrlError = findViewById(R.id.add_url_error);
        addressDescription = findViewById(R.id.add_description);
        // Names, topics and links wrap to show the whole value but stay one logical line: Enter moves on, never inserts a newline.
        for (final EditText field : new EditText[]{addressName, addressTopic, addressUrl}) {
            field.setHorizontallyScrolling(false);
            field.setMaxLines(Integer.MAX_VALUE);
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
        addressName.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (nameError != 0 && text.length() > 0) {
                    nameError = 0;
                    renderNameError();
                }
            }
            @Override public void afterTextChanged(Editable text) { }
        });
        addressTopic.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { syncTopicChips(); }
            @Override public void afterTextChanged(Editable text) { }
        });
        renderDestination();

        removeButton = findViewById(R.id.remove_address);
        saveButton = findViewById(R.id.add_save);
        saveLook = new ButtonLook(saveButton);
        visitLook = new ButtonLook(findViewById(R.id.add_visit));
        copyLook = new ButtonLook(findViewById(R.id.add_clipboard));

        saveButton.setOnClickListener(v->{
            //validation
            if (validate()) {
                var newRecordUrl = new UrlRecord();
                newRecordUrl.name = addressName.getText().toString();
                newRecordUrl.topic = addressTopic.getText().toString().trim();
                newRecordUrl.url = addressUrl.getText().toString();
                newRecordUrl.description = addressDescription.getText().toString();
                newRecordUrl.timestamp = System.currentTimeMillis();
                try {
                    final var result = editMode ? UrlRecordDao.edit(originalUrl, newRecordUrl)
                            : UrlRecordDao.create(newRecordUrl);
                    if (result == UrlRecordDao.SaveResult.SAVED) {
                        finish();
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
        saveButton.setText(zorro ? R.string.editor_save_zorro
                : editMode ? R.string.editor_save_changes_clear : R.string.editor_save_new_clear);
        removeButton.setVisibility(editMode && storageAvailable ? View.VISIBLE : View.GONE);
        findViewById(R.id.add_visit).setVisibility(editMode && storageAvailable ? View.VISIBLE : View.GONE);
        findViewById(R.id.add_clipboard).setVisibility(editMode && storageAvailable ? View.VISIBLE : View.GONE);
        findViewById(R.id.add_actions).setVisibility(editMode && storageAvailable ? View.VISIBLE : View.GONE);
        if (storageAvailable) loadTopicSuggestions();
        renderDestination();
        updateCommands();
        if (!editMode) return;
        ((TextView) findViewById(R.id.label)).setText(R.string.editor_title_edit);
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
                final var clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                clipboardManager.setPrimaryClip(ClipData.newPlainText("text", visibleUrl));
                Toast.makeText(context, SharedPreferencesUtils.isAppProtectScreenContent(context)
                        ? context.getString(R.string.url_copied_private)
                        : context.getString(R.string.copied_clipboard, visibleUrl),
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    protected void onSaveInstanceState(final Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("bookmark.edit", editMode);
        state.putString("bookmark.originalUrl", originalUrl);
        state.putString("bookmark.originalName", originalName);
        state.putBoolean("bookmark.available", storageAvailable);
        state.putLong("bookmark.timestamp", savedTimestamp);
        state.putString("bookmark.name", addressName.getText().toString());
        state.putString("bookmark.topic", addressTopic.getText().toString());
        state.putString("bookmark.url", addressUrl.getText().toString());
        state.putString("bookmark.description", addressDescription.getText().toString());
        state.putInt("bookmark.storageError", storageError);
        state.putString("bookmark.conflictUrl", conflictUrl);
        state.putInt("bookmark.nameError", nameError);
        state.putInt("bookmark.urlError", urlError);
    }

    @Override
    protected void onRestoreInstanceState(final Bundle state) {
        super.onRestoreInstanceState(state);
        // Explicit draft state wins over the framework's widget restoration ordering.
        restoreDraft(state);
    }

    private void restoreDraft(final Bundle state) {
        addressName.setText(state.getString("bookmark.name", ""));
        addressTopic.setText(state.getString("bookmark.topic", ""));
        addressUrl.setText(state.getString("bookmark.url", ""));
        addressDescription.setText(state.getString("bookmark.description", ""));
        storageError = state.getInt("bookmark.storageError");
        conflictUrl = state.getString("bookmark.conflictUrl");
        nameError = state.getInt("bookmark.nameError");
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
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }

    private boolean validate() {
        nameError = addressName.getText().length() == 0 ? R.string.error_add_empty_name : 0;
        renderNameError();
        final boolean validUrl = validateUrl();
        return nameError == 0 && validUrl;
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
        final String shownName = originalName == null || originalName.isBlank() ? originalUrl : originalName;
        deleteDialog = new Dialog(context);
        deleteDialog.setTitle(context.getString(R.string.editor_delete_title_clear, shownName));
        deleteDialog.setContentView(skinLayout(this, R.layout.address_book_editor_delete_dialog));
        deleteDialog.setCanceledOnTouchOutside(true);

        final TextView name = deleteDialog.findViewById(R.id.editor_delete_name);
        if (name != null) { // Zorro: fixed question, the record's name and URL in a well
            name.setText(shownName);
            name.setVisibility(originalName == null || originalName.isBlank() ? View.GONE : View.VISIBLE);
        } else {
            ((TextView) deleteDialog.findViewById(R.id.editor_delete_title)).setText(
                    context.getString(R.string.editor_delete_title_clear, shownName));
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
        renderError(findViewById(R.id.address_storage_error), storageError);
        if (storageError != 0) ((TextView) findViewById(R.id.address_storage_title)).setText(
                storageError == R.string.address_book_unavailable ? R.string.editor_unavailable_title
                        : storageError == R.string.address_book_delete_failed ? R.string.editor_not_deleted : R.string.editor_not_saved);
        renderOpenExisting();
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
            meta.setText(saved == null ? prefix : saved + " · " + prefix);
            findViewById(R.id.address_meta_row).setContentDescription(saved == null ? described : saved + " · " + described);
        }
    }

    /**
     * A non-empty link that fails validation can only be refused, so Save waits with its reason (both skins) and Clear also locks
     * Visit/Copy link as drawn. Empty fields keep the original Save-time errors. Storage unavailability disables Save as before.
     */
    private void updateCommands() {
        if (saveButton == null) return;
        final var url = addressUrl.getText().toString();
        final boolean linkBlocked = !url.isEmpty() && !BookmarkUrlValidator.isValid(url);
        saveLook.apply(storageAvailable && !linkBlocked);
        if (!zorro) {
            visitLook.apply(!linkBlocked);
            copyLook.apply(!linkBlocked);
        }
        final int reason = !storageAvailable ? R.string.editor_save_unavailable
                : linkBlocked ? (zorro ? R.string.editor_save_reason_zorro
                        : editMode ? R.string.editor_save_reason_clear : R.string.editor_save_reason_add_clear) : 0; // Add has no Visit/Copy
        findViewById(R.id.add_save_reason_row).setVisibility(reason == 0 ? View.GONE : View.VISIBLE);
        final TextView reasonText = findViewById(R.id.add_save_reason);
        if (reason != 0 && !getString(reason).contentEquals(reasonText.getText())) reasonText.setText(reason);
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
            background = button.getBackgroundTintList();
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
                if (stored == null || stored.isBlank()) continue;
                final String topic = stored.trim();
                if (!topics.contains(topic)) topics.add(topic);
            }
        } catch (AddressBookException failure) {
            topics.clear(); // suggestions are optional; Save reports its own storage result
        }
        final int visibility = topics.isEmpty() ? View.GONE : View.VISIBLE;
        findViewById(R.id.add_topic_help).setVisibility(visibility);
        group.setVisibility(visibility);
        group.setContentDescription(getString(zorro ? R.string.editor_topic_existing_zorro : R.string.editor_topic_help_clear));
        final var inflater = LayoutInflater.from(this);
        for (final String topic : topics) {
            final Chip chip = (Chip) inflater.inflate(skinLayout(this, R.layout.address_book_editor_topic_chip), group, false);
            chip.setText(topic);
            chip.setOnClickListener(v -> {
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

    /**
     * Clear's sticky Save stays sticky, except on a short screen at large text where a fixed footer would leave too little room
     * for the fields: there it becomes the end of the form, still after every field and with its reason.
     */
    private void keepFooterReachable() {
        final var configuration = getResources().getConfiguration();
        if (configuration.fontScale < 1.3f || configuration.screenHeightDp >= 600) return;
        final View footer = findViewById(R.id.add_footer);
        final LinearLayout form = findViewById(R.id.editor_form);
        ((ViewGroup) footer.getParent()).removeView(footer); // detached: its parts are found on the footer itself
        footer.findViewById(R.id.add_footer_divider).setVisibility(View.GONE);
        footer.findViewById(R.id.add_footer_surface).setBackground(null);
        final View column = footer.findViewById(R.id.add_footer_column);
        column.setPadding(0, Math.round(16 * getResources().getDisplayMetrics().density), 0, 0);
        form.addView(footer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

}
