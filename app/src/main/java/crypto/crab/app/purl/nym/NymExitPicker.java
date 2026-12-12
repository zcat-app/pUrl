package crypto.crab.app.purl.nym;

import android.app.Activity;
import android.content.Context;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import crypto.crab.app.purl.R;

/** Selects the exact resolver-qualified exit for a saved default or pending Start. */
public final class NymExitPicker extends NymNodePicker {
    public static NymExitPicker forSettings(Activity owner, Runnable onSaved) {
        var store = WebDnsPreferences.from(owner);
        var saved = store.read();
        return new NymExitPicker(owner, false, saved, requester -> {
            if (store.save(saved, saved.withExit(requester)) == WebDnsPreferences.Result.SAVED)
                onSaved.run();
            else android.widget.Toast.makeText(owner, R.string.web_dns_failed, android.widget.Toast.LENGTH_LONG).show();
        });
    }

    static NymExitPicker forSession(Activity owner, WebDnsPreferences.Choice choice, Consumer<String> accept) {
        return new NymExitPicker(owner, true, choice, accept);
    }

    static String savedRequester(Context context) {
        return WebDnsPreferences.from(context).read().requester();
    }

    public static String settingsSummary(Context context) {
        var choice = WebDnsPreferences.from(context).read();
        final String saved = choice.requester();
        final var profile = choice.exactExit(NymRequesterPolicy.PRODUCTION);
        return summary(context, saved, profile);
    }

    static String summary(Context context, String requested, NymRequesterPolicy.Profile profile) {
        final String choice = choiceSummary(context, requested, profile);
        return profile != null && city(profile).isBlank() ? choice
                : requested != null && profile == null ? choice : context.getString(R.string.nym_exit_summary, choice);
    }

    static String choiceSummary(Context context, String requested, NymRequesterPolicy.Profile profile) {
        if (requested == null) return context.getString(R.string.nym_exit_automatic);
        if (profile == null) return context.getString(R.string.nym_exit_unavailable);
        final var label = label(context, profile);
        return label.identifier().isEmpty() ? label.name()
                : context.getString(R.string.nym_exit_city_and_id, label.name(), label.identifier());
    }

    private static String city(NymRequesterPolicy.Profile profile) {
        return profile.location() == null ? "" : profile.location().city().strip();
    }

    private static Label label(Context context, NymRequesterPolicy.Profile profile) {
        final String city = city(profile);
        final var policy = NymRequesterPolicy.PRODUCTION;
        final boolean unnamed = city.isBlank();
        final boolean needsId = unnamed || policy.configuredProfiles(profile.resolver()).stream()
                .anyMatch(other -> other != profile && city(other).equalsIgnoreCase(city));
        final String name = unnamed ? context.getString(R.string.nym_exit_unnamed) : city;
        final String identifier = needsId ? context.getString(R.string.nym_exit_id, policy.shortDisplayId(profile)) : "";
        return new Label(name, identifier);
    }

    private NymExitPicker(Activity owner, boolean session, WebDnsPreferences.Choice selected, Consumer<String> accept) {
        super(owner, R.string.nym_exit_title, R.string.nym_exit_search_hint, R.string.nym_exit_no_matches,
                session, selected.requester(), () -> choices(owner, selected), accept);
    }

    private static List<Choice> choices(Context owner, WebDnsPreferences.Choice selected) {
        final Locale locale = owner.getResources().getConfiguration().getLocales().get(0);
        return selected.exits(NymRequesterPolicy.PRODUCTION).stream()
                .map(profile -> {
                    final var location = profile.location();
                    return new Choice(profile.requester(), label(owner, profile),
                            country(owner, locale, location == null ? null : location.countryCode()),
                            location == null ? "" : location.region(), location == null);
                }).toList();
    }
}
