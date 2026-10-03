package crypto.crab.app.purl.ui.addressbook;

import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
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

import java.util.Date;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.UrlRecord;
import crypto.crab.app.purl.model.UrlRecordDao;
import crypto.crab.app.purl.model.AddressBookException;
import crypto.crab.app.purl.ui.web.WebActivity;


public class AddressBookDetailActivity extends AppCompatActivity {

    public static final String EDIT_URL_DETAIL = "crypto.crab.app.purl.EDIT_URL_DETAIL";
    public static final String EDIT_URL_NAME = "crypto.crab.app.purl.EDIT_URL_NAME";
    private Context context;
    private Dialog deleteDialog;

    private UrlRecord urlRecord;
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
        this.context = this;

        commonLayout();

        final var intentUrl = getIntent().getStringExtra(EDIT_URL_DETAIL);
        //add
        if (intentUrl == null) {
            addUrl();
            return;
        }

        try {
            urlRecord = UrlRecordDao.findByUrl(intentUrl);
        } catch (AddressBookException failure) {
            showStorageFailure(R.string.address_book_unavailable);
            findViewById(R.id.add_save).setEnabled(false);
            removeButton.setVisibility(View.GONE);
            return;
        }
        if (urlRecord == null) {
            final var intentName = getIntent().getStringExtra(EDIT_URL_NAME);
            addUrl(intentUrl, intentName);
            return;
        }

        editUrl();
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

        removeButton = findViewById(R.id.remove_address);

        findViewById(R.id.add_save).setOnClickListener(v->{
            //validation
            if (validate()) {
                var newRecordUrl = new UrlRecord();
                newRecordUrl.name = addressName.getText().toString();
                newRecordUrl.topic = addressTopic.getText().toString().trim();
                newRecordUrl.url = addressUrl.getText().toString();
                newRecordUrl.description = addressDescription.getText().toString();
                newRecordUrl.timestamp = new Date().getTime();
                try {
                    UrlRecordDao.updateOrCreate(newRecordUrl);
                    finish();
                } catch (AddressBookException failure) {
                    showStorageFailure(R.string.address_book_save_failed);
                }
            }
        });
    }

    private void addUrl(final String url, final String name) {
        addressUrl.setText(url);
        if (name != null) {
            addressName.setText(name);
        }
        addUrl();
    }
    private void addUrl() {
        removeButton.setVisibility(View.GONE);
    }

    private void editUrl () {
        TextView labelTextView = findViewById(R.id.label);
        labelTextView.setText(R.string.edit_address_record);

        //fill
        addressName.setText(urlRecord.name);
        addressTopic.setText(urlRecord.topic);
        addressUrl.setText(urlRecord.url);
        addressDescription.setText(urlRecord.description);

        removeButton.setVisibility(View.VISIBLE);
        removeButton.setOnClickListener(v->{
            showDeleteDialog();
        });

        final var visitButton = findViewById(R.id.add_visit);
        visitButton.setVisibility(View.VISIBLE);
        visitButton.setOnClickListener(v -> {
            if (isSafeContext(context)) {
                var intent = new Intent(this, WebActivity.class);
                intent.putExtra(URL_TO_LOAD_IN_WEBVIEW, urlRecord.url);
                startActivity(intent);
            }
        });

        final var clipboardButton = findViewById(R.id.add_clipboard);
        clipboardButton.setVisibility(View.VISIBLE);
        clipboardButton.setOnClickListener(v -> {
            if (isSafeContext(context)) {
                final var clipData = ClipData.newPlainText("text", urlRecord.url);
                final var clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                clipboardManager.setPrimaryClip(clipData);

                Toast.makeText(context, context.getString(R.string.copied_clipboard, urlRecord.url), Toast.LENGTH_SHORT).show();
            }
        });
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
        boolean result = true;
        if (addressName.getText().length() == 0) {
            addressNameError.setText(R.string.error_add_empty_name);
            addressNameError.setVisibility(View.VISIBLE);
            result = false;
        }
        else {
            addressNameError.setVisibility(View.GONE);
        }

        final var addressUrlString = addressUrl.getText().toString();
        if (addressUrlString.length() == 0) {
            addressUrlError.setText(R.string.error_add_empty_url);
            addressUrlError.setVisibility(View.VISIBLE);
            result = false;
        }
        else if (!(addressUrlString.startsWith("http://") || addressUrlString.startsWith("https://"))) {
            addressUrlError.setText(R.string.error_add_not_valid_url);
            addressUrlError.setVisibility(View.VISIBLE);
            result = false;
        }
        else {
            addressUrlError.setVisibility(View.GONE);
        }
        return result;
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
                context.getString(R.string.address_remove_label, urlRecord.name)
        );

        deleteDialog.findViewById(R.id.address_remove_yes).setOnClickListener(v1 -> {
            try {
                UrlRecordDao.deleteAddress(urlRecord.url);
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
        deleteDialog.show();
    }

    private void resetDeleteDialog() {
        if (deleteDialog != null) {
            deleteDialog.dismiss();
            deleteDialog = null;
        }
    }

    private void showStorageFailure(final int messageResource) {
        final TextView error = findViewById(R.id.address_storage_error);
        error.setText(messageResource);
        error.setVisibility(View.VISIBLE);
    }

}
