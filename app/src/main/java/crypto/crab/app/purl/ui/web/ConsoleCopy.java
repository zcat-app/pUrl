package crypto.crab.app.purl.ui.web;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.Context;
import android.os.Build;
import android.os.PersistableBundle;
import android.view.View;
import android.widget.Toast;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import crypto.crab.app.purl.R;

/**
 * The console's explicit "Copy console log" command (SPEC B-5a, both skins). One plain-text string is built from exactly the listed
 * rows ({@code <timestamp> <message>}, joined by one newline) and handed to the clipboard once, only when the user taps it.
 * Nothing is read back, retried, logged or added to the console, and an over-long log is refused whole (never truncated).
 */
final class ConsoleCopy {
    /** Android {@code String} length (UTF-16 code units), separators included. */
    static final int MAX_UNITS = 65_536;

    private ConsoleCopy() { }

    enum Kind { EMPTY, TOO_LONG, TEXT }

    record Built(Kind kind, String text) { }

    enum Outcome {
        /** No clipboard call was made: no rows. */
        EMPTY,
        /** No clipboard call was made: the full text would exceed {@link #MAX_UNITS}. */
        TOO_LONG,
        /** No clipboard call was made: the clip could not be built. */
        NOT_COPIED,
        /** {@code setPrimaryClip} returned; the platform's acceptance is not verified. */
        COPIED,
        /** {@code setPrimaryClip} threw: the clipboard may or may not have changed. */
        UNCONFIRMED
    }

    /** The one place a clip leaves the process; production passes {@code ClipboardManager::setPrimaryClip}. */
    interface ClipSink { void set(ClipData clip); }

    /** Measures first (stopping once the bound is exceeded), and builds the string only when it fits. */
    static Built build(List<WebConsoleItem> rows) {
        if (rows.isEmpty()) return new Built(Kind.EMPTY, "");
        long total = rows.size() - 1L; // the separators
        for (final WebConsoleItem row : rows) {
            total += (long) row.timestamp.length() + 1 + row.message.length();
            if (total > MAX_UNITS) return new Built(Kind.TOO_LONG, "");
        }
        final var text = new StringBuilder((int) total);
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) text.append('\n');
            text.append(rows.get(i).timestamp).append(' ').append(rows.get(i).message);
        }
        return new Built(Kind.TEXT, text.toString());
    }

    /** The sensitive-content hint exists from API 33 (a rendering hint only, not a privacy guarantee). */
    static boolean sensitiveHintSupported(int sdk) { return sdk >= Build.VERSION_CODES.TIRAMISU; }

    static Outcome copy(List<WebConsoleItem> rows, String label, int sdk, ClipSink sink) {
        final Built built = build(rows);
        if (built.kind() == Kind.EMPTY) return Outcome.EMPTY;
        if (built.kind() == Kind.TOO_LONG) return Outcome.TOO_LONG;
        final ClipData clip;
        try {
            clip = ClipData.newPlainText(label, built.text());
            if (sensitiveHintSupported(sdk)) {
                final var extras = new PersistableBundle();
                extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true);
                clip.getDescription().setExtras(extras);
            }
        } catch (RuntimeException failure) {
            return Outcome.NOT_COPIED; // nothing was handed to the system
        }
        if (sink == null) return Outcome.NOT_COPIED;
        try {
            sink.set(clip);
        } catch (RuntimeException failure) {
            return Outcome.UNCONFIRMED; // the platform may or may not have stored it; no retry, no read-back
        }
        return Outcome.COPIED;
    }

    /** Wires the existing console button: enabled state follows the rows, a tap runs {@link #copy} once and reports the outcome. */
    static void bind(View button, List<WebConsoleItem> rows, BooleanSupplier contextValid, ClipSink sink) {
        bind(button, () -> rows, contextValid, sink);
    }

    static void bind(View button, Supplier<List<WebConsoleItem>> displayedRows, BooleanSupplier contextValid, ClipSink sink) {
        if (button == null) return;
        button.setOnClickListener(v -> {
            if (!contextValid.getAsBoolean()) return; // no clipboard call and no message without a valid context
            final Context context = v.getContext();
            final Outcome outcome = copy(displayedRows.get(), context.getString(R.string.console_copy_clip_label), Build.VERSION.SDK_INT, sink);
            final int message = switch (outcome) {
                case COPIED -> R.string.console_copied;
                case TOO_LONG -> R.string.console_copy_too_long;
                case UNCONFIRMED -> R.string.console_copy_unconfirmed;
                case NOT_COPIED, EMPTY -> R.string.console_copy_not_copied;
            };
            Toast.makeText(context, message, Toast.LENGTH_LONG).show();
        });
        refresh(button, displayedRows.get());
    }

    /** Enabled exactly while at least one row exists; the console's own empty text states the reason. */
    static void refresh(View button, List<WebConsoleItem> rows) {
        if (button == null) return;
        final boolean enabled = !rows.isEmpty();
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.38f);
    }
}
