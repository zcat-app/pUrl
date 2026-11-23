package crypto.crab.app.purl.ui.web;

/**
 * Log message data folder for request debug
 */
public class WebConsoleItem {
    enum Phase { BEFORE_SEND, RESPONSE }

    public final String timestamp;
    public final String message;
    final Phase phase;

    public WebConsoleItem(final String timestamp, final String message) {
        this(timestamp, message, null);
    }

    WebConsoleItem(String timestamp, String message, Phase phase) {
        this.timestamp = timestamp;
        this.message = message;
        this.phase = phase;
    }
}
