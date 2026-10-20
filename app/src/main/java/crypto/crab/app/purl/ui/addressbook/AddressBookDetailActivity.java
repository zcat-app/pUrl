package crypto.crab.app.purl.ui.addressbook;

import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.model.AddressBookException;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.utils.BookmarkUrlValidator;
import crypto.crab.app.purl.utils.DestinationLabels;


public class AddressBookDetailActivity extends AppCompatActivity {

    public static final String EDIT_URL_DETAIL = "crypto.crab.app.purl.EDIT_URL_DETAIL";
    public static final String EDIT_URL_NAME = "crypto.crab.app.purl.EDIT_URL_NAME";
    public static final String EDIT_EXISTING = "crypto.crab.app.purl.EDIT_EXISTING";
    private Context context;
    private Dialog deleteDialog;
    private boolean editMode;
    private String originalUrl;
    private String originalName;
    private boolean storageAvailable = true;
    private int storageError;
    private int nameError;
    private int urlError;
    private View removeButton;
    private EditText addressName;
    private TextView addressNameError;
    private EditText addressTopic;
    private EditText addressUrl;
    private TextView addressUrlError;
    private EditText addressDescription;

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
            final var record = UrlRecordDao.findByUrl(intentUrl);
            if (record == null) {
                addressUrl.setText(intentUrl);
                addressName.setText(originalName);
                if (editMode) showStorageFailure(R.string.address_book_missing_original);
            } else {
                editMode = true;
                originalUrl = record.url;
                originalName = record.name;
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

    private void commonLayout() {
        //EdgeToEdge.enable(this);
        setContentView(R.layout.address_book_detail_activity);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.add_main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });

        addressName = findViewById(R.id.add_name);
        addressNameError = findViewById(R.id.add_name_error);
        addressTopic = findViewById(R.id.add_topic);
        addressUrl = findViewById(R.id.add_url);
        addressUrlError = findViewById(R.id.add_url_error);
        addressDescription = findViewById(R.id.add_description);
        final TextView destination = findViewById(R.id.address_destination);
        addressUrl.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                final var label = DestinationLabels.destination(context, text.toString());
                if (!label.contentEquals(destination.getText())) destination.setText(label);
            }
            @Override public void afterTextChanged(Editable text) { }
        });
        destination.setText(DestinationLabels.destination(context, addressUrl.getText().toString()));

        removeButton = findViewById(R.id.remove_address);

        findViewById(R.id.add_save).setOnClickListener(v->{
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
                        showStorageFailure(result == UrlRecordDao.SaveResult.CONFLICT
                                ? R.string.address_book_url_conflict : R.string.address_book_missing_original);
                    }
                } catch (AddressBookException failure) {
                    showStorageFailure(R.string.address_book_save_failed);
                }
            }
        });
    }

    private void configureMode() {
        findViewById(R.id.add_save).setEnabled(storageAvailable);
        removeButton.setVisibility(editMode && storageAvailable ? View.VISIBLE : View.GONE);
        findViewById(R.id.add_visit).setVisibility(editMode && storageAvailable ? View.VISIBLE : View.GONE);
        findViewById(R.id.add_clipboard).setVisibility(editMode && storageAvailable ? View.VISIBLE : View.GONE);
        if (!editMode) return;
        ((TextView) findViewById(R.id.label)).setText(R.string.edit_address_record);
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
        state.putString("bookmark.name", addressName.getText().toString());
        state.putString("bookmark.topic", addressTopic.getText().toString());
        state.putString("bookmark.url", addressUrl.getText().toString());
        state.putString("bookmark.description", addressDescription.getText().toString());
        state.putInt("bookmark.storageError", storageError);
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
        nameError = state.getInt("bookmark.nameError");
        urlError = state.getInt("bookmark.urlError");
        renderError(findViewById(R.id.address_storage_error), storageError);
        renderError(addressNameError, nameError);
        renderError(addressUrlError, urlError);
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
        renderError(addressNameError, nameError);
        final boolean validUrl = validateUrl();
        return nameError == 0 && validUrl;
    }

    private boolean validateUrl() {
        final var entered = addressUrl.getText().toString();
        urlError = entered.isEmpty() ? R.string.error_add_empty_url
                : BookmarkUrlValidator.isValid(entered) ? 0 : R.string.error_add_not_valid_url;
        renderError(addressUrlError, urlError);
        return urlError == 0;
    }

    private void showDeleteDialog() {
        if (deleteDialog != null) {
            deleteDialog.dismiss();
        }

        deleteDialog = new Dialog(context);
        deleteDialog.setTitle(context.getString(R.string.address_dialog_remove));
        deleteDialog.setContentView(R.layout.address_book_dialog_remove);
        deleteDialog.setCanceledOnTouchOutside(true);

        ((TextView)deleteDialog.findViewById(R.id.address_remove_label)).setText(
                context.getString(R.string.address_remove_label, originalName == null ? originalUrl : originalName)
        );

        deleteDialog.findViewById(R.id.address_remove_yes).setOnClickListener(v1 -> {
            try {
                UrlRecordDao.deleteAddress(originalUrl);
                resetDeleteDialog();
                finish();
            } catch (AddressBookException failure) {
                resetDeleteDialog();
                showStorageFailure(R.string.address_book_delete_failed);
            }
        });
        deleteDialog.findViewById(R.id.address_remove_no).setOnClickListener(v2 -> {
            resetDeleteDialog();
        });

        deleteDialog.setOnCancelListener(dialogLocal -> {
            resetDeleteDialog();
        });

        WindowManager.LayoutParams params = deleteDialog.getWindow().getAttributes();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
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
        renderError(findViewById(R.id.address_storage_error), storageError);
    }

}
