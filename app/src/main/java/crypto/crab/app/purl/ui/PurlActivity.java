package crypto.crab.app.purl.ui;

import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
import static crypto.crab.app.purl.utils.ParseURLUtils.parseURLWithParams;
import static crypto.crab.app.purl.utils.ParseURLUtils.rebuildURL;
import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.URL_TO_PROCESS;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.Objects;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.url.UrlWithParams;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

public class PurlActivity extends AppCompatActivity {

    private Context context;
    //UI
    private EditText originalUrlEditText;
    private EditText editedURLEditText;
    private LinearLayout dynamicLayout;
    private Switch torSwitch;
    private TextView torConnectionInfo;
    private ImageView attentionImageView;
    private ImageView refreshImageView;
    private ImageView infoImageView;

    // data
    private String originalUrl;
    private UrlWithParams urlWithParams;
    private String resultUrl;
    private String customMessage = "";
    private boolean detailsVisible;
    private boolean isTriggeredFromOutside = false;

    private boolean automaticSwitch;
    private long timestampCheck;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.purl_activity);

        context = this;
        dynamicLayout = findViewById(R.id.dynamicLayout);

        originalUrl = "";

        initTor();
        initTextFields();
        processIntent();
        initButtons();

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            getOnBackPressedDispatcher().onBackPressed();
        });
    }

    private void initTor() {
        torConnectionInfo = findViewById(R.id.tor_connection_info);
        torSwitch = findViewById(R.id.tor_switch);
        torSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            SharedPreferencesUtils.setAppUseTor(context, isChecked);
        });
    }

    private void initTextFields() {
        originalUrlEditText = findViewById(R.id.original_url);
        originalUrlEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                //empty
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                final var nextUrl = s.toString();
                if (urlWithParams == null || !Objects.equals(originalUrl, nextUrl)) {
                    originalUrl = nextUrl;
                    updateUrls();
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
                //empty
            }
        });
        editedURLEditText = findViewById(R.id.base_url);
        editedURLEditText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                //empty
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                resultUrl = s.toString();
            }

            @Override
            public void afterTextChanged(Editable s) {
                //empty
            }
        });
        attentionImageView = findViewById(R.id.alert_params);
        refreshImageView = findViewById(R.id.action_refresh);
        infoImageView = findViewById(R.id.action_info);
        infoImageView.setOnClickListener(v -> {
            //createDialog();
        });
    }
    private void processIntent() {
        var intent = getIntent();
        if (intent != null) {
            if (intent.hasExtra(URL_TO_PROCESS)) {
                isTriggeredFromOutside = true;
                originalUrl = intent.getStringExtra(URL_TO_PROCESS);
                originalUrlEditText.setText(originalUrl);
                editedURLEditText.setHint(R.string.hint);
                originalUrlEditText.setEnabled(false);
                refreshImageView.setOnClickListener(v -> {
                    dynamicLayout.removeAllViews();
                    updateUrls();
                    showDetail();
                });
                updateUrls();
                showDetail();
            }
            else {
                editedURLEditText.setEnabled(false);
                originalUrlEditText.setHint(R.string.hint);
                refreshImageView.setVisibility(GONE);
            }
        }
    }

    private void updateUrls() {
        // A changed source or explicit reset starts a new set of automatic defaults.
        urlWithParams = parseURLWithParams(originalUrl);
        attentionImageView.setVisibility(urlWithParams.parameters.isEmpty() ? GONE : VISIBLE);
        updateOutput();
        if (detailsVisible) {
            createDetailLayout();
        }
    }

    private void updateOutput() {
        resultUrl = rebuildURL(urlWithParams);
        editedURLEditText.setText(resultUrl);
    }

    private void showDetail() {
        if (resultUrl == null || resultUrl.isEmpty()) {
            showInfoView(R.string.error_empty_url);
            return;
        }
        createDetailLayout();
    }

    private void initButtons() {
        findViewById(R.id.action_detail).setOnClickListener(v->{
            showDetail();
        });
        findViewById(R.id.action_preview).setOnClickListener(v->{
            if (resultUrl == null || resultUrl.isEmpty()) {
                showInfoView(R.string.error_empty_url);
                return;
            }
            showPreview();
        });
        findViewById(R.id.action_share).setOnClickListener(v->{
            if (resultUrl == null || resultUrl.isEmpty()) {
                showInfoView(R.string.error_empty_url);
                return;
            }
            share();
        });
        findViewById(R.id.action_info).setOnClickListener(v->{
            final var intent = new Intent(this, UserGuideActivity.class);
            startActivity(intent);
        });
    }

    private void resetDynamicLayout() {
        dynamicLayout.removeAllViews();
    }

    private View createDynamicLayout(final int layoutId) {
        return LayoutInflater.from(context).inflate(layoutId, dynamicLayout, false);
    }

    // -------------------------------------Detail--------------------------------------------
    private void createDetailLayout() {
        detailsVisible = true;
        resetDynamicLayout();
        initDetail();
    }

    private void showInfoView(final int stringResourceId) {
        showInfoView(stringResourceId, true);
    }
    private void showInfoView(final int stringResourceId, final boolean delete) {
        if (delete) {
            dynamicLayout.removeAllViews();
        }
        final View view = createDynamicLayout(R.layout.info_layout);
        final TextView infoTexView = view.findViewById(R.id.info_view);
        infoTexView.setText(stringResourceId);

        if (delete) {
            view.setBackground(getDrawable(R.drawable.background_red));
        }
        else {
            view.setBackground(getDrawable(R.drawable.background_violet));
        }

        dynamicLayout.addView(view);
    }

    private void initDetail() {
        if (!(resultUrl.startsWith("http://") || resultUrl.startsWith("https://"))) {
            showInfoView(R.string.warning_not_http, false);
        }

        if (urlWithParams.parameters == null || urlWithParams.parameters.isEmpty()) {
            showInfoView(R.string.no_parameters, false);
        }

        for (final var parameter : urlWithParams.parameters) {
            final View view = createDynamicLayout(R.layout.parameter_layout);

            final ImageView removeView = view.findViewById(R.id.parameter_name_remove);
            final ImageView addView = view.findViewById(R.id.parameter_name_add);

            removeView.setId(View.generateViewId());
            addView.setId(View.generateViewId());

            if (parameter.shouldBeAdded) {
                setParamButtons(addView, removeView, true);
                view.setBackground(getDrawable(R.drawable.background_green));
            }
            else {
                setParamButtons(addView, removeView, false);
                view.setBackground(getDrawable(R.drawable.background_red));
            }

            addView.setOnClickListener(v -> {
                parameter.shouldBeAdded = true;
                setParamButtons(addView, removeView, parameter.shouldBeAdded);
                view.setBackground(getDrawable(R.drawable.background_green));
                updateOutput();
            });
            removeView.setOnClickListener(v -> {
                parameter.shouldBeAdded = false;
                setParamButtons(addView, removeView, parameter.shouldBeAdded);
                view.setBackground(getDrawable(R.drawable.background_red));
                updateOutput();
            });

            TextView nameTextView = view.findViewById(R.id.parameter_name);
            TextView valueTextView = view.findViewById(R.id.parameter_value);

            nameTextView.setText(parameter.key == null ? "" : parameter.key);
            valueTextView.setText(parameter.value == null ? "" : parameter.value);

            dynamicLayout.addView(view);
        }
    }

    private void setParamButtons(final ImageView addView, final ImageView removeView, final boolean shouldBeAdded) {
        if (shouldBeAdded) {
            addView.setVisibility(GONE);
            removeView.setVisibility(VISIBLE);
        }
        else {
            addView.setVisibility(VISIBLE);
            removeView.setVisibility(GONE);
        }
    }

    // -------------------------------------Preview--------------------------------------------
    private void showPreview() {
        if (isSafeContext(context)) {
            var intent = new Intent(this, WebActivity.class);
            intent.putExtra(URL_TO_LOAD_IN_WEBVIEW, resultUrl);
            startActivity(intent);
        }
    }

    // -------------------------------------Share---------------------------------------------
    private void share() {
        Intent sendIntent = new Intent();
        sendIntent.setAction(Intent.ACTION_SEND);
        sendIntent.putExtra(Intent.EXTRA_TEXT, resultUrl);
        sendIntent.setType("text/plain");

        Intent shareIntent = Intent.createChooser(sendIntent, null);
        context.startActivity(shareIntent);

        if (isTriggeredFromOutside) {
            finish();
        }
    }


    @Override
    protected void onSaveInstanceState(final Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("cleaning.source", originalUrl);
        state.putString("cleaning.output", resultUrl);
        state.putBoolean("cleaning.details", detailsVisible);
        if (urlWithParams != null) {
            final var selected = new boolean[urlWithParams.parameters.size()];
            for (int i = 0; i < selected.length; i++) {
                selected[i] = urlWithParams.parameters.get(i).shouldBeAdded;
            }
            state.putBooleanArray("cleaning.selected", selected);
        }
    }

    @Override
    protected void onRestoreInstanceState(final Bundle state) {
        super.onRestoreInstanceState(state);
        originalUrlEditText.setText(state.getString("cleaning.source", ""));
        originalUrl = originalUrlEditText.getText().toString();
        urlWithParams = parseURLWithParams(originalUrl);
        final var selected = state.getBooleanArray("cleaning.selected");
        if (selected != null && selected.length == urlWithParams.parameters.size()) {
            for (int i = 0; i < selected.length; i++) {
                urlWithParams.parameters.get(i).shouldBeAdded = selected[i];
            }
        }
        attentionImageView.setVisibility(urlWithParams.parameters.isEmpty() ? GONE : VISIBLE);
        updateOutput();
        editedURLEditText.setText(state.getString("cleaning.output", resultUrl));
        detailsVisible = state.getBoolean("cleaning.details");
        if (detailsVisible) {
            createDetailLayout();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();

    }

    @Override
    protected void onResume() {
        super.onResume();
        torSwitch.setChecked(SharedPreferencesUtils.isAppUseTor(context));
    }

    // to enforce reloading of language after change
    @Override
    protected void attachBaseContext(final Context context) {
        super.attachBaseContext(updateBaseContextLocale(context));
    }
}
