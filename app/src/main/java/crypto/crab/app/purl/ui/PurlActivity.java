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
import android.text.Layout;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.Switch;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.Objects;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.url.Parameter;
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
        initLayout();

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

    private void initLayout() {
        final View root = findViewById(R.id.cleaning_root);
        final int left = root.getPaddingLeft(), top = root.getPaddingTop();
        final int right = root.getPaddingRight(), bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            final var edges = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(left + edges.left, top + edges.top, right + edges.right, bottom + edges.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

        final LinearLayout actions = findViewById(R.id.cleaning_actions);
        actions.addOnLayoutChangeListener((view, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l > 0) fitActions(actions);
        });
    }

    private void fitActions(final LinearLayout actions) {
        final int gap = getResources().getDimensionPixelSize(R.dimen.general_8dp);
        float widest = getResources().getDimensionPixelSize(R.dimen.cleaning_touch_target);
        for (int i = 0; i < actions.getChildCount(); i++) {
            final TextView button = (TextView) actions.getChildAt(i);
            final var transform = button.getTransformationMethod();
            final var text = transform == null ? button.getText() : transform.getTransformation(button.getText(), button);
            widest = Math.max(widest, Math.max(button.getMinimumWidth(),
                    Layout.getDesiredWidth(text, button.getPaint()) + button.getPaddingLeft() + button.getPaddingRight()));
        }
        // Equal-width buttons fit only when the longest translated label fits each slot.
        final boolean stacked = widest * actions.getChildCount() + gap * 2
                > actions.getWidth() - actions.getPaddingLeft() - actions.getPaddingRight();
        final int orientation = stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL;
        if (actions.getOrientation() == orientation) return;
        actions.setOrientation(orientation);
        for (int i = 0; i < actions.getChildCount(); i++) {
            final View button = actions.getChildAt(i);
            final var params = (LinearLayout.LayoutParams) button.getLayoutParams();
            params.width = stacked ? LinearLayout.LayoutParams.MATCH_PARENT : 0;
            params.weight = stacked ? 0 : 1;
            params.setMarginStart(!stacked && i == 1 ? gap : 0);
            params.setMarginEnd(!stacked && i == 1 ? gap : 0);
            params.topMargin = stacked && i > 0 ? gap : 0;
            button.setLayoutParams(params);
        }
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
                editedURLEditText.setHint(R.string.cleaning_output_hint);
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
                originalUrlEditText.setHint(R.string.insert_url);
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

        for (int index = 0; index < urlWithParams.parameters.size(); index++) {
            final var parameter = urlWithParams.parameters.get(index);
            final int occurrence = index + 1;
            final View view = createDynamicLayout(R.layout.parameter_layout);

            final ImageView actionView = view.findViewById(R.id.parameter_name_add);
            actionView.setId(View.generateViewId());
            // Each row has a distinct action identity; keep the heading constraint on that identity.
            final View heading = view.findViewById(R.id.cleaning_parameter_label);
            ((RelativeLayout.LayoutParams) heading.getLayoutParams()).addRule(RelativeLayout.START_OF, actionView.getId());
            updateParameterControl(view, actionView, parameter, occurrence);
            actionView.setOnClickListener(v -> {
                parameter.shouldBeAdded = !parameter.shouldBeAdded;
                updateParameterControl(view, actionView, parameter, occurrence);
                updateOutput();
            });

            TextView nameTextView = view.findViewById(R.id.parameter_name);
            TextView valueTextView = view.findViewById(R.id.parameter_value);

            nameTextView.setText(parameter.key == null ? "" : parameter.key);
            valueTextView.setText(parameter.value == null ? "" : parameter.value);
            nameTextView.setContentDescription(getString(R.string.cleaning_parameter_name, parameterName(parameter)));
            final var spokenValue = parameter.value == null ? getString(R.string.cleaning_flag_value)
                    : parameter.value.isEmpty() ? getString(R.string.cleaning_empty_value) : parameter.value;
            valueTextView.setContentDescription(getString(R.string.cleaning_parameter_value, spokenValue));

            dynamicLayout.addView(view);
        }
    }

    private String parameterName(final Parameter parameter) {
        return parameter.key == null || parameter.key.isEmpty() ? getString(R.string.cleaning_empty_name) : parameter.key;
    }

    private void updateParameterControl(final View row, final ImageView action,
                                        final Parameter parameter, final int occurrence) {
        row.setBackground(getDrawable(parameter.shouldBeAdded ? R.drawable.background_green : R.drawable.background_red));
        action.setImageResource(parameter.shouldBeAdded ? android.R.drawable.ic_delete : android.R.drawable.ic_menu_add);
        final var location = getString(parameter.inFragment ? R.string.cleaning_fragment : R.string.cleaning_query);
        action.setContentDescription(getString(parameter.shouldBeAdded ? R.string.cleaning_drop_parameter
                        : R.string.cleaning_keep_parameter,
                occurrence, urlWithParams.parameters.size(), location, parameterName(parameter)));
        ViewCompat.setStateDescription(action, getString(parameter.shouldBeAdded
                ? R.string.cleaning_kept : R.string.cleaning_dropped));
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
