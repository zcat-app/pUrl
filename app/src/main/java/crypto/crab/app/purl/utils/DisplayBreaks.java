package crypto.crab.app.purl.utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Display-only line-break control for non-editable, non-selectable text. The design's one break rule: a URL, host or file name may
 * break after {@code / ? & # = . - _} (and after {@code ://}), never before a hyphen, never inside {@code https:} and never inside a
 * letter or digit run; a number and its unit, and the groups of a number, never separate. Callers show the returned copy and keep the
 * canonical string for every outgoing value, copy and accessibility name; the inserted characters (zero-width space, word joiner,
 * no-break space) are invisible and are never stored.
 */
public final class DisplayBreaks {
    public static final char ZWSP = '​', WJ = '⁠', NBSP = ' ';
    private static final Pattern NUMBER_UNIT = Pattern.compile("(?<=\\d) (?=[\\p{L}\\d])");
    private static final Pattern ACRONYM_PAIR = Pattern.compile("(\\p{Lu}{2,}/)(?=\\p{Lu}{2,})");
    private static final Pattern COMPOUND = Pattern.compile("(?<=\\p{L})-(?=\\p{L})");
    private static final Pattern URL = Pattern.compile("[A-Za-z][A-Za-z0-9+.-]*://[^\\s\\u200B]+");
    private static final Pattern HOST = Pattern.compile("(?<![\\w.@/-])(?:[A-Za-z0-9][A-Za-z0-9-]*\\.)+[A-Za-z]{2,}(?::\\d{1,5})?(?![\\w-])");
    private static final String AFTER = "/?&#=.-_";
    private static final String NO_BREAK_BEFORE = "-/?&#=.:_" + ZWSP;

    private DisplayBreaks() { }

    /** Prose, facts and tile labels: unit groups stay whole, "HTML/MHT" stays whole and every scheme URL gets its break opportunities. */
    public static String text(CharSequence value) {
        if (value == null) return "";
        String result = value.toString();
        if (result.isEmpty()) return result;
        result = NUMBER_UNIT.matcher(result).replaceAll(String.valueOf(NBSP));
        result = ACRONYM_PAIR.matcher(result).replaceAll("$1" + WJ);
        // URLs and hosts first (they place their own opportunities); then plain compound words ("Офлайн-снимок").
        return COMPOUND.matcher(hosts(urls(result))).replaceAll("-" + ZWSP);
    }

    private static String urls(String value) {
        final Matcher urls = URL.matcher(value);
        final StringBuilder out = new StringBuilder();
        int last = 0;
        while (urls.find()) {
            out.append(value, last, urls.start()).append(url(urls.group()));
            last = urls.end();
        }
        return last == 0 ? value : out.append(value, last, value.length()).toString();
    }

    /** Bare host[:port] and file-name tokens (outside a scheme URL, which {@link #urls} already handled). */
    private static String hosts(String value) {
        final Matcher hosts = HOST.matcher(value);
        final StringBuilder out = new StringBuilder();
        int last = 0;
        while (hosts.find()) {
            out.append(value, last, hosts.start()).append(url(hosts.group()));
            last = hosts.end();
        }
        return last == 0 ? value : out.append(value, last, value.length()).toString();
    }

    /** One URL, host:port or file name. Break opportunities only where the rule allows them. */
    public static String url(String value) {
        if (value == null) return "";
        final StringBuilder out = new StringBuilder(value.length() + value.length() / 4);
        for (int i = 0; i < value.length(); i++) {
            final char c = value.charAt(i);
            out.append(c);
            if (AFTER.indexOf(c) < 0 || i + 1 >= value.length()) continue;
            if (NO_BREAK_BEFORE.indexOf(value.charAt(i + 1)) >= 0) continue;
            out.append(ZWSP);
        }
        return out.toString();
    }
}
