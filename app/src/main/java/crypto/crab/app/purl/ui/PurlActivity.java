package crypto.crab.app.purl.ui;

import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import static android.view.View.GONE;
import static android.view.View.VISIBLE;

import static crypto.crab.app.purl.ui.web.WebActivity.URL_TO_LOAD_IN_WEBVIEW;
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
import android.widget.Toast;


import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.web.WebActivity;
import crypto.crab.app.purl.ui.cleaning.CleaningSession;
import crypto.crab.app.purl.url.Parameter;
import crypto.crab.app.purl.url.UrlWithParams;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

public class PurlActivity extends AppCompatActivity {
    private static final String NON_HTTP_NOTICE = "cleaning.nonhttp";

    private Context context;
    private CleaningSession session;
    private boolean rendering;
    private TextView undoAction;
    private TextView outputExplanation;
    private TextView historyNotice;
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
        ScreenCapturePolicy.attachActivity(this);
        setContentView(R.layout.purl_activity);
        initLayout();

        context = this;
        dynamicLayout = findViewById(R.id.dynamicLayout);

        final Object retained = getLastCustomNonConfigurationInstance();
        session = retained instanceof CleaningSession ? (CleaningSession) retained
                : savedInstanceState == null ? new CleaningSession(getIntent().getStringExtra(URL_TO_PROCESS))
                : new CleaningSession(readDraft(savedInstanceState));
        detailsVisible = savedInstanceState != null && savedInstanceState.getBoolean("cleaning.details");
        rendering = true;
        initTor();
        initTextFields();
        processIntent();
        initButtons();
        rendering = false;
        renderState(true);

        findViewById(R.id.back_arrow).setOnClickListener(v->{
            session.closeField();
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
            session.closeField();
            SharedPreferencesUtils.setAppUseTor(context, isChecked);
        });
    }

    private void initTextFields() {
        originalUrlEditText = findViewById(R.id.original_url);
        editedURLEditText = findViewById(R.id.base_url);
        originalUrlEditText.addTextChangedListener(fieldWatcher(CleaningSession.Field.SOURCE));
        editedURLEditText.addTextChangedListener(fieldWatcher(CleaningSession.Field.OUTPUT));
        originalUrlEditText.setOnFocusChangeListener((v, focused) -> {
            if (!rendering && !focused) session.closeField();
        });
        editedURLEditText.setOnFocusChangeListener((v, focused) -> {
            if (!rendering && !focused) session.closeField();
        });
        undoAction = findViewById(R.id.action_undo);
        outputExplanation = findViewById(R.id.cleaning_output_explanation);
        historyNotice = findViewById(R.id.cleaning_history_notice);
        attentionImageView = findViewById(R.id.alert_params);
        refreshImageView = findViewById(R.id.action_refresh);
        infoImageView = findViewById(R.id.action_info);
        infoImageView.setOnClickListener(v -> {
            //createDialog();
        });
    }
    private TextWatcher fieldWatcher(final CleaningSession.Field field) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                if (!rendering) captureSelections();
            }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (rendering) return;
                session.edit(field, s.toString());
                renderState(false);
            }
            @Override public void afterTextChanged(Editable s) {
                if (!rendering) captureSelections();
            }
        };
    }

    private void processIntent() {
        isTriggeredFromOutside = getIntent().hasExtra(URL_TO_PROCESS);
        if (isTriggeredFromOutside) {
            editedURLEditText.setHint(R.string.cleaning_output_hint);
            originalUrlEditText.setEnabled(false);
            refreshImageView.setOnClickListener(v -> {
                captureSelections();
                session.reset();
                detailsVisible = true;
                renderState(false);
            });
            detailsVisible = true;
        } else {
            editedURLEditText.setEnabled(false);
            originalUrlEditText.setHint(R.string.insert_url);
            refreshImageView.setVisibility(GONE);
        }
    }

    private void captureSelections() {
        session.selections(originalUrlEditText.getSelectionStart(), originalUrlEditText.getSelectionEnd(),
                editedURLEditText.getSelectionStart(), editedURLEditText.getSelectionEnd());
    }

    private void renderState(final boolean restoreSelections) {
        rendering = true;
        final var state = session.state();
        originalUrl = state.source;
        resultUrl = state.output;
        urlWithParams = state.parsed();
        if (!originalUrlEditText.getText().toString().equals(originalUrl)) originalUrlEditText.setText(originalUrl);
        if (!editedURLEditText.getText().toString().equals(resultUrl)) editedURLEditText.setText(resultUrl);
        if (restoreSelections) {
            originalUrlEditText.setSelection(state.sourceStart, state.sourceEnd);
            editedURLEditText.setSelection(state.outputStart, state.outputEnd);
        }
        attentionImageView.setVisibility(urlWithParams.parameters.isEmpty() ? GONE : VISIBLE);
        outputExplanation.setVisibility(state.directOutput ? VISIBLE : GONE);
        undoAction.setEnabled(session.canUndo());
        if (session.takeInterruption()) {
            historyNotice.setVisibility(VISIBLE);
            Toast.makeText(context, R.string.cleaning_undo_interrupted, Toast.LENGTH_LONG).show();
        }
        if (detailsVisible) createDetailLayout();
        rendering = false;
    }

    private void showDetail() {
        if (resultUrl == null || resultUrl.isEmpty()) {
            showInfoView(R.string.error_empty_url);
            return;
        }
        createDetailLayout();
    }

    private void initButtons() {
        undoAction.setOnClickListener(v -> {
            captureSelections();
            if (session.undo()) renderState(true);
        });
        findViewById(R.id.action_detail).setOnClickListener(v->{
            session.closeField();
            showDetail();
        });
        findViewById(R.id.action_preview).setOnClickListener(v->{
            session.closeField();
            if (resultUrl == null || resultUrl.isEmpty()) {
                showInfoView(R.string.error_empty_url);
                return;
            }
            showPreview();
        });
        findViewById(R.id.action_share).setOnClickListener(v->{
            session.closeField();
            if (resultUrl == null || resultUrl.isEmpty()) {
                showInfoView(R.string.error_empty_url);
                return;
            }
            share();
        });
        findViewById(R.id.action_info).setOnClickListener(v->{
            session.closeField();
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
        updateNonHttpNotice();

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
                captureSelections();
                session.toggle(occurrence - 1);
                // Keep the existing action identity and focus, as required by P-038.
                final var state = session.state();
                final var restored = state.occurrences.get(occurrence - 1);
                parameter.shouldBeAdded = restored.selected;
                resultUrl = state.output;
                rendering = true;
                editedURLEditText.setText(resultUrl);
                outputExplanation.setVisibility(GONE);
                updateParameterControl(view, actionView, parameter, occurrence);
                updateExplanation(view, occurrence - 1);
                updateNonHttpNotice();
                undoAction.setEnabled(session.canUndo());
                if (session.takeInterruption()) {
                    historyNotice.setVisibility(VISIBLE);
                    Toast.makeText(context, R.string.cleaning_undo_interrupted, Toast.LENGTH_LONG).show();
                }
                rendering = false;
            });
            updateExplanation(view, index);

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

    private void updateNonHttpNotice() {
        final View existing = dynamicLayout.findViewWithTag(NON_HTTP_NOTICE);
        final boolean needed = !(resultUrl.startsWith("http://") || resultUrl.startsWith("https://"));
        if (needed && existing == null) {
            final View notice = createDynamicLayout(R.layout.info_layout);
            ((TextView) notice.findViewById(R.id.info_view)).setText(R.string.warning_not_http);
            notice.setBackground(getDrawable(R.drawable.background_violet));
            notice.setTag(NON_HTTP_NOTICE);
            dynamicLayout.addView(notice, 0);
        } else if (!needed && existing != null) {
            dynamicLayout.removeView(existing);
        }
    }

    private void updateExplanation(final View row, final int index) {
        final var occurrence = session.state().occurrences.get(index);
        final int resource;
        switch (occurrence.reason) {
            case RULE_KEEP: resource = R.string.cleaning_reason_rule_keep; break;
            case RULE_LATER: resource = R.string.cleaning_reason_rule_later; break;
            case MANUAL_KEEP: resource = R.string.cleaning_reason_manual_keep; break;
            case MANUAL_DROP: resource = R.string.cleaning_reason_manual_drop; break;
            default: resource = R.string.cleaning_reason_default_drop;
        }
        final var reason = occurrence.rule == null ? getString(resource) : getString(resource, occurrence.rule);
        final var location = getString(occurrence.inFragment ? R.string.cleaning_fragment : R.string.cleaning_query);
        ((TextView) row.findViewById(R.id.cleaning_parameter_explanation)).setText(
                getString(R.string.cleaning_occurrence_reason, index + 1, location, reason));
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
            var intent = crypto.crab.app.purl.utils.RequestUtils.viewerIntent(this, resultUrl);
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
        captureSelections();
        // Saving a background draft does not end a field step. Actual recreation
        // closes it in onRetainCustomNonConfigurationInstance below.
        final var draft = session.state();
        state.putString("cleaning.source", draft.source);
        state.putString("cleaning.output", draft.output);
        state.putBoolean("cleaning.details", detailsVisible);
        state.putBoolean("cleaning.direct", draft.directOutput);
        final var selected = new boolean[draft.occurrences.size()];
        final var manual = new boolean[selected.length];
        for (int i = 0; i < selected.length; i++) {
            selected[i] = draft.occurrences.get(i).selected;
            manual[i] = draft.occurrences.get(i).manual();
        }
        state.putBooleanArray("cleaning.selected", selected);
        state.putBooleanArray("cleaning.manual", manual);
        state.putIntArray("cleaning.carets", new int[]{draft.sourceStart, draft.sourceEnd, draft.outputStart, draft.outputEnd});
        super.onSaveInstanceState(state);
    }

    private static CleaningSession.State readDraft(final Bundle state) {
        final var carets = state.getIntArray("cleaning.carets");
        return CleaningSession.draft(state.getString("cleaning.source", ""), state.getString("cleaning.output"),
                state.getBooleanArray("cleaning.selected"), state.getBooleanArray("cleaning.manual"),
                state.getBoolean("cleaning.direct"), carets == null ? 0 : carets[0],
                carets == null ? 0 : carets[1], carets == null ? 0 : carets[2], carets == null ? 0 : carets[3]);
    }

    @Override
    protected void onRestoreInstanceState(final Bundle state) {
        // Framework restores field text too; only the complete session draft is authoritative.
        rendering = true;
        super.onRestoreInstanceState(state);
        rendering = false;
        renderState(true);
    }

    @Override
    public Object onRetainCustomNonConfigurationInstance() {
        session.closeField();
        return session;
    }

    @Override
    protected void onDestroy() {
        if (!isChangingConfigurations()) session.clear();
        super.onDestroy();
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
