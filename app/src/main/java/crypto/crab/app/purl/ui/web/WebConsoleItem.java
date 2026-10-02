package crypto.crab.app.purl.ui.web;

/**
 * Log message data folder for request debug
 */
public class WebConsoleItem {
    public final String timestamp;
    public final String message;

    public WebConsoleItem(final String timestamp, final String message) {
        this.timestamp = timestamp;
        this.message = message;
    }
}
