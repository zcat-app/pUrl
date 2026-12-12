package crypto.crab.app.purl.nym;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.LanguageUtils;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;

/** Local defaults for a future explicit Nym Start. */
public final class NymMixnetSettingsActivity extends AppearanceActivity {
    private NymNodePicker picker;
    private View entry, exit;

    @Override protected void attachBaseContext(Context context) {
        super.attachBaseContext(LanguageUtils.updateBaseContextLocale(context));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScreenCapturePolicy.attachActivity(this);
        setContentView(R.layout.nym_mixnet_settings_activity);
        findViewById(R.id.nym_mixnet_back).setOnClickListener(view -> finish());
        final View infoIcon = findViewById(R.id.nym_mixnet_info_icon);
        if (infoIcon != null && getResources().getConfiguration().fontScale >= 1.5f) {
            infoIcon.setVisibility(View.GONE);
        }
        entry = findViewById(R.id.nym_mixnet_entry_open);
        exit = findViewById(R.id.nym_mixnet_exit_open);
        ((TextView) entry.findViewById(R.id.nym_mixnet_choice_title)).setText(R.string.nym_mixnet_entry);
        ((TextView) exit.findViewById(R.id.nym_mixnet_choice_title)).setText(R.string.nym_mixnet_exit);
        entry.setOnClickListener(view -> {
            if (picker == null) showPicker(NymEntryPicker.forSettings(this, this::renderChoices));
        });
        exit.setOnClickListener(view -> {
            if (picker == null) showPicker(NymExitPicker.forSettings(this, this::renderChoices));
        });
    }

    @Override protected void onStart() {
        super.onStart();
        renderChoices();
    }

    @Override protected void onStop() {
        final var open = picker;
        picker = null;
        if (open != null) open.dismiss();
        super.onStop();
    }

    private void showPicker(NymNodePicker choice) {
        picker = choice;
        picker.setOnDismissListener(dialog -> {
            if (picker == choice) picker = null;
        });
        picker.showForOwner();
    }

    private void renderChoices() {
        ((TextView) entry.findViewById(R.id.nym_mixnet_choice_value))
                .setText(NymEntryPicker.choiceSummary(this, NymEntryPicker.savedGateway(this)));
        final var choice = WebDnsPreferences.from(this).read();
        final String requester = choice.requester();
        final var profile = choice.exactExit(NymRequesterPolicy.PRODUCTION);
        ((TextView) exit.findViewById(R.id.nym_mixnet_choice_value))
                .setText(NymExitPicker.choiceSummary(this, requester, profile));
    }
}
