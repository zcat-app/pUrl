package crypto.crab.app.purl.nym;

import android.content.Context;

import crypto.crab.app.purl.nym.NymRequesterPolicy.Provider;
import crypto.crab.app.purl.nym.WebDnsPreferences.Choice;

/** One offline editing session. Saving from a visit does not own that visit or its exit. */
public final class WebDnsEditor {
    public enum Item { DEFAULTS, QUAD9, CLOUDFLARE, GOOGLE, CUSTOM, INVALID }
    public enum Scope { SETTINGS, DIRECT, NYM }
    public enum Status { READY, DIRECT_ONLY, NYM_ONLY, UNAVAILABLE, EXIT, INVALID, FAILED, CHANGED }
    public enum AddressIssue { NONE, HTTPS, HOST, PORT, CREDENTIALS, QUERY, FRAGMENT, PATH, PRESET, LENGTH }
    public record Problems(AddressIssue address, boolean invalidIp) { }

    /** Diagnose rejected input only. These labels carry no user text and confer no admission. */
    public static Problems problems(String url, String numeric) {
        return new Problems(addressIssue(url), NymCustomDns.checkedAddress(numeric) == null);
    }

    private static AddressIssue addressIssue(String url) {
        if (NymCustomDns.checkedEndpoint(url) != null) return AddressIssue.NONE;
        if (url == null || !url.regionMatches(true, 0, "https://", 0, 8)) return AddressIssue.HTTPS;
        if (url.length() > 2048) return AddressIssue.LENGTH;
        try {
            var uri = new java.net.URI(url);
            var authority = uri.getRawAuthority();
            if (authority == null) return AddressIssue.HOST;
            if (authority.contains("@")) return AddressIssue.CREDENTIALS;
            if (uri.getRawQuery() != null) return AddressIssue.QUERY;
            if (uri.getRawFragment() != null) return AddressIssue.FRAGMENT;
            if (authority.startsWith("[")) return AddressIssue.HOST;
            if (authority.contains(":") && uri.getPort() != 443 && !authority.endsWith(":443"))
                return AddressIssue.PORT;
            var endpoint = okhttp3.HttpUrl.parse(url);
            if (endpoint != null) {
                if (NymCustomDns.presetHost(endpoint.host())) return AddressIssue.PRESET;
                if (endpoint.toString().length() > 2048) return AddressIssue.LENGTH;
                if (!uri.getRawPath().isEmpty() && !endpoint.encodedPath().equals(uri.getRawPath()))
                    return AddressIssue.PATH;
            }
        } catch (java.net.URISyntaxException | IllegalArgumentException malformed) {
            if (url.contains("?")) return AddressIssue.QUERY;
            if (url.contains("#")) return AddressIssue.FRAGMENT;
            if (url.indexOf('/', 8) >= 0) return AddressIssue.PATH;
        }
        return AddressIssue.HOST;
    }

    private final WebDnsPreferences store;
    private final Choice initial;
    private final Scope scope;

    public WebDnsEditor(Context context, Scope scope) {
        this(WebDnsPreferences.from(context), scope);
    }

    WebDnsEditor(WebDnsPreferences store, Scope scope) {
        this.store = store;
        initial = store.read();
        this.scope = scope;
    }

    public Item selected() {
        if (initial.originalDefaults()) return Item.DEFAULTS;
        if (initial.custom() != null) return Item.CUSTOM;
        if (initial.provider() == null) return Item.INVALID;
        return switch (initial.provider()) {
            case QUAD9_SECURE -> Item.QUAD9;
            case CLOUDFLARE_STANDARD -> Item.CLOUDFLARE;
            case GOOGLE_PUBLIC -> Item.GOOGLE;
        };
    }

    public String address() {
        return initial.savedCustom() == null ? "" : initial.savedCustom().endpoint().toString();
    }

    public String ip() {
        return initial.savedCustom() == null ? "" : initial.savedCustom().numeric();
    }

    private Choice choice(Item item, String url, String numeric) {
        var exit = initial.requester();
        return switch (item) {
            case DEFAULTS -> Choice.defaults(exit);
            case QUAD9 -> new Choice(Provider.QUAD9_SECURE, exit);
            case CLOUDFLARE -> new Choice(Provider.CLOUDFLARE_STANDARD, exit);
            case GOOGLE -> new Choice(Provider.GOOGLE_PUBLIC, exit);
            case CUSTOM -> new Choice(null, exit, NymCustomDns.parse(url, numeric));
            case INVALID -> new Choice(null, exit);
        };
    }

    public Status status(Item item, String url, String numeric) {
        var value = choice(item, url, numeric);
        if (value.custom() == null && value.provider() == null) return Status.INVALID;
        boolean direct = value.directAvailable();
        if (value.exits(store.policy()).isEmpty())
            return direct ? Status.DIRECT_ONLY : Status.UNAVAILABLE;
        if (!direct) return Status.NYM_ONLY;
        return value.available(store.policy()) ? Status.READY : Status.EXIT;
    }

    public boolean allowed(Status status) {
        return switch (status) {
            case READY, EXIT -> true; // Exit selection is separate and never implicitly repaired here.
            case DIRECT_ONLY -> scope != Scope.NYM;
            case NYM_ONLY -> scope != Scope.DIRECT;
            default -> false;
        };
    }

    public Status save(Item item, String url, String numeric) {
        Status status = status(item, url, numeric);
        if (!allowed(status)) return status;
        return switch (store.saveProvider(initial, choice(item, url, numeric))) {
            case SAVED -> Status.READY;
            case FAILED -> Status.FAILED;
            case CHANGED -> Status.CHANGED;
            case UNAVAILABLE -> Status.UNAVAILABLE;
        };
    }
}
