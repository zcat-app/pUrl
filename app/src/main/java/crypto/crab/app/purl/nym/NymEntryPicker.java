package crypto.crab.app.purl.nym;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.List;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;

/** Entry directory and the local default or disposable pending Start selection. */
final class NymEntryPicker extends NymNodePicker {
    private static final String DEFAULT_GATEWAY = "APP_NYM_DEFAULT_GATEWAY";
    private final Context app;
    private final DirectoryChoices directory;

    private static final class DirectoryChoices {
        List<Choice> rows = List.of();
    }

    static NymEntryPicker forSettings(Activity owner, Runnable onSaved) {
        return forSession(owner, false, savedGateway(owner), gateway -> {
            SharedPreferencesUtils.getSharedPreferences(owner).edit()
                    .putString(DEFAULT_GATEWAY, gateway).apply();
            onSaved.run();
        });
    }

    static NymEntryPicker forSession(Activity owner, boolean session, String selected, Consumer<String> accept) {
        return new NymEntryPicker(owner, session, selected, accept, new DirectoryChoices());
    }

    static String savedGateway(Context context) {
        try {
            return SharedPreferencesUtils.getSharedPreferences(context).getString(DEFAULT_GATEWAY, null);
        } catch (ClassCastException incompatiblePreference) {
            return "";
        }
    }

    static String choiceSummary(Context context, String selected) {
        if (selected == null) return context.getString(R.string.nym_exit_automatic);
        if (!NymEntryCatalog.validIdentity(selected)) return context.getString(R.string.nym_entry_unavailable);
        final var gateway = NymEntryCatalog.recentGateway(selected);
        final String id = gateway == null
                ? NymRequesterPolicy.fingerprint(selected).substring(0, 6) : gateway.shortId();
        return context.getString(R.string.nym_exit_id, id);
    }

    private NymEntryPicker(Activity owner, boolean session, String selected, Consumer<String> accept,
                           DirectoryChoices directory) {
        super(owner, R.string.nym_entry_title, R.string.nym_entry_search_hint, R.string.nym_entry_no_matches,
                session, selected, () -> directory.rows, accept);
        app = owner.getApplicationContext();
        this.directory = directory;
    }

    @Override public void showForOwner() {
        super.showForOwner();
        notice(R.string.nym_entry_loading);
        final var main = new Handler(Looper.getMainLooper());
        NymEntryCatalog.fetch(app).whenComplete((gateways, error) -> main.post(() -> {
            if (!isShowing()) return;
            if (error != null) {
                notice(R.string.nym_entry_load_failed);
                return;
            }
            final var context = getOwnerActivity() == null ? getContext() : getOwnerActivity();
            final var locale = context.getResources().getConfiguration().getLocales().get(0);
            directory.rows = gateways.stream().map(gateway -> {
                final boolean unknown = gateway.country() == null;
                final var label = new Label(context.getString(unknown ? R.string.nym_entry_unnamed : R.string.nym_entry_gateway),
                        context.getString(R.string.nym_exit_id, gateway.shortId()));
                return new Choice(gateway.identity(), label, country(context, locale, gateway.country()), "", unknown);
            }).toList();
            replaceChoices(directory.rows);
            notice(directory.rows.isEmpty() ? R.string.nym_entry_empty : 0);
        }));
    }
}
