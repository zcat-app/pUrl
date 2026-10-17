package crypto.crab.app.purl.utils;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

/** Immutable local endpoint policy only. No resolution, dial, trust, native lease or scan authority. */
public final class SharingServerConfig {
    public enum Mode { OFFICIAL, CUSTOM }
    public enum Field { MAILBOX, FILE_HOST, FILE_PORT }
    public enum Problem { INVALID, TOO_LONG, I2P_UNAVAILABLE, ONION_REQUIRES_TOR }
    public static final int MAILBOX_LIMIT = 2048, FILE_HOST_LIMIT = 255;
    public static final String OFFICIAL_MAILBOX = "wss://relay.magic-wormhole.io:443/v1";
    public static final String OFFICIAL_FILE_HOST = "transit.magic-wormhole.io";
    public static final int OFFICIAL_FILE_PORT = 4001;

    public static final class Invalid extends IllegalArgumentException {
        private final Field field;
        private final Problem problem;
        private Invalid(Field field, Problem problem) { super(field.name() + ":" + problem.name()); this.field = field; this.problem = problem; }
        public Field field() { return field; }
        public Problem problem() { return problem; }
    }
    public static final class Endpoint {
        private final String host;
        private final int port;
        private final ViewerDestination.Kind kind;
        private Endpoint(String host, int port, ViewerDestination.Kind kind) { this.host = host; this.port = port; this.kind = kind; }
        /** Canonical ASCII socket hostname, without IPv6 brackets. */
        public String host() { return host; }
        public int port() { return port; }
        public String authority() { return (host.indexOf(':') >= 0 ? "[" + host + "]" : host) + ":" + port; }
    }
    private final Mode mode;
    private final Endpoint mailbox, fileRelay;
    private final String mailboxPath, mailboxUrl;
    private SharingServerConfig(Mode mode, Endpoint mailbox, String path, Endpoint fileRelay) {
        this.mode = mode; this.mailbox = mailbox; mailboxPath = path; this.fileRelay = fileRelay;
        mailboxUrl = "wss://" + mailbox.authority() + path;
    }
    public Mode mode() { return mode; }
    public Endpoint mailbox() { return mailbox; }
    public String mailboxPath() { return mailboxPath; }
    public String mailboxUrl() { return mailboxUrl; }
    public Endpoint fileRelay() { return fileRelay; }
    public static SharingServerConfig official() {
        return parse(Mode.OFFICIAL, OFFICIAL_MAILBOX, OFFICIAL_FILE_HOST, Integer.toString(OFFICIAL_FILE_PORT));
    }
    public static SharingServerConfig custom(String mailboxUrl, String fileHost, String filePort) {
        return parse(Mode.CUSTOM, mailboxUrl, fileHost, filePort);
    }
    /** Pre-start local policy only. Future start still requires its exact native route/lease and all gates. */
    public SharingServerConfig requireRoute(boolean tor) {
        if (!tor && mailbox.kind == ViewerDestination.Kind.ONION) throw invalid(Field.MAILBOX, Problem.ONION_REQUIRES_TOR);
        if (!tor && fileRelay.kind == ViewerDestination.Kind.ONION) throw invalid(Field.FILE_HOST, Problem.ONION_REQUIRES_TOR);
        return this;
    }
    private static SharingServerConfig parse(Mode mode, String url, String fileHost, String filePort) {
        checked(url, MAILBOX_LIMIT, Field.MAILBOX);
        final Endpoint mailbox;
        final String path;
        try {
            final var uri = new URI(url);
            if (uri.isOpaque() || !"wss".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null) throw invalid(Field.MAILBOX, Problem.INVALID);
            final var authority = uri.getRawAuthority();
            if (authority == null || authority.isEmpty() || authority.indexOf('@') >= 0) throw invalid(Field.MAILBOX, Problem.INVALID);
            final String host, port;
            if (authority.startsWith("[")) {
                final int close = authority.indexOf(']');
                if (close < 0) throw invalid(Field.MAILBOX, Problem.INVALID);
                host = authority.substring(0, close + 1);
                final var rest = authority.substring(close + 1);
                if (!rest.isEmpty() && !rest.startsWith(":")) throw invalid(Field.MAILBOX, Problem.INVALID);
                port = rest.isEmpty() ? "443" : rest.substring(1);
            } else {
                final int colon = authority.indexOf(':');
                if (colon != authority.lastIndexOf(':')) throw invalid(Field.MAILBOX, Problem.INVALID);
                host = colon < 0 ? authority : authority.substring(0, colon);
                port = colon < 0 ? "443" : authority.substring(colon + 1);
            }
            mailbox = endpoint(host, port, Field.MAILBOX, Field.MAILBOX);
            final var rawPath = new URI(uri.toASCIIString()).getRawPath();
            path = rawPath == null || rawPath.isEmpty() ? "/v1" : rawPath;
            if (!path.startsWith("/")) throw invalid(Field.MAILBOX, Problem.INVALID);
            if (uri.getPath() != null && !uri.getPath().isEmpty()) checked(uri.getPath(), MAILBOX_LIMIT, Field.MAILBOX);
            // A percent-escaped control/space is not an alternative way to enter it.
            for (int i = 0; i < path.length(); i++) if (path.charAt(i) == '%') {
                final int value = Integer.parseInt(path.substring(i + 1, i + 3), 16);
                if (value <= 32 || value == 127) throw invalid(Field.MAILBOX, Problem.INVALID);
                i += 2;
            }
        } catch (URISyntaxException failure) { throw invalid(Field.MAILBOX, Problem.INVALID); }
        checked(fileHost, FILE_HOST_LIMIT, Field.FILE_HOST);
        final var file = endpoint(fileHost, filePort, Field.FILE_HOST, Field.FILE_PORT);
        final var result = new SharingServerConfig(mode, mailbox, path, file);
        checked(result.mailboxUrl, MAILBOX_LIMIT, Field.MAILBOX);
        checked(result.fileRelay.host, FILE_HOST_LIMIT, Field.FILE_HOST);
        return result;
    }
    private static Endpoint endpoint(String entered, String port, Field hostField, Field portField) {
        final var result = ViewerDestination.classifyHost(entered);
        if (result.kind() == ViewerDestination.Kind.UNSUPPORTED_I2P) throw invalid(hostField, Problem.I2P_UNAVAILABLE);
        if (result.kind() == ViewerDestination.Kind.INVALID) throw invalid(hostField, Problem.INVALID);
        final var host = result.host().indexOf(':') >= 0 ? ipv6(result.host()) : result.host();
        return new Endpoint(host, port(port, portField), result.kind());
    }
    private static int port(String entered, Field field) {
        if (entered == null || entered.isEmpty()) throw invalid(field, Problem.INVALID);
        if (entered.length() > MAILBOX_LIMIT) throw invalid(field, Problem.TOO_LONG);
        int value = 0;
        for (int i = 0; i < entered.length(); i++) {
            final char character = entered.charAt(i);
            if (character < '0' || character > '9') throw invalid(field, Problem.INVALID);
            value = value * 10 + character - '0';
            if (value > 65535) throw invalid(field, Problem.INVALID);
        }
        if (value == 0) throw invalid(field, Problem.INVALID);
        return value;
    }
    private static void checked(String entered, int maximum, Field field) {
        if (entered == null || entered.isEmpty()) throw invalid(field, Problem.INVALID);
        if (entered.length() > maximum) throw invalid(field, Problem.TOO_LONG);
        for (int i = 0; i < entered.length(); i++) {
            final char character = entered.charAt(i);
            if (Character.isWhitespace(character) || Character.isSpaceChar(character) || Character.isISOControl(character)
                    || Character.getType(character) == Character.FORMAT || character == '\\') throw invalid(field, Problem.INVALID);
            if (Character.isHighSurrogate(character)) {
                if (i + 1 >= entered.length() || !Character.isLowSurrogate(entered.charAt(++i))) throw invalid(field, Problem.INVALID);
            } else if (Character.isLowSurrogate(character)) throw invalid(field, Problem.INVALID);
        }
        if (entered.getBytes(StandardCharsets.UTF_8).length > maximum) throw invalid(field, Problem.TOO_LONG);
    }
    /** Normalize already validated IPv6 locally, including IPv4 tails; never call InetAddress. */
    private static String ipv6(String host) {
        final int split = host.indexOf("::");
        final var left = groups(split < 0 ? host : host.substring(0, split));
        final var right = groups(split < 0 ? "" : host.substring(split + 2));
        final int[] values = new int[8];
        for (int i = 0; i < left.size(); i++) values[i] = left.get(i);
        for (int i = 0; i < right.size(); i++) values[8 - right.size() + i] = right.get(i);
        int best = -1, longest = 1;
        for (int i = 0; i < 8;) {
            if (values[i] != 0) { i++; continue; }
            final int start = i;
            while (i < 8 && values[i] == 0) i++;
            if (i - start > longest) { best = start; longest = i - start; }
        }
        final var result = new StringBuilder();
        for (int i = 0; i < 8;) {
            if (i == best) { result.append("::"); i += longest; }
            else {
                if (result.length() > 0 && result.charAt(result.length() - 1) != ':') result.append(':');
                result.append(Integer.toHexString(values[i++]));
            }
        }
        return result.toString().toLowerCase(Locale.ROOT);
    }
    private static ArrayList<Integer> groups(String part) {
        final var result = new ArrayList<Integer>();
        if (part.isEmpty()) return result;
        for (final var group : part.split(":")) {
            if (group.indexOf('.') < 0) result.add(Integer.parseInt(group, 16));
            else {
                final var octets = group.split("\\.");
                result.add(Integer.parseInt(octets[0]) * 256 + Integer.parseInt(octets[1]));
                result.add(Integer.parseInt(octets[2]) * 256 + Integer.parseInt(octets[3]));
            }
        }
        return result;
    }
    private static Invalid invalid(Field field, Problem problem) { return new Invalid(field, problem); }
}
