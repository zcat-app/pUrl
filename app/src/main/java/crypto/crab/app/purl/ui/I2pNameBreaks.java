package crypto.crab.app.purl.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ReplacementSpan;

/**
 * Line-break opportunities for names and b32 addresses (after a hyphen, around an inner dot, never inside {@code .b32.i2p} or before the final
 * {@code .i2p}) so a narrow line does not split inside a hyphen-separated word. No character is ever added: the text is exactly the canonical
 * value and every view holds an ordinary, self-consistent {@link CharSequence}. Each break point is a one-character {@link Glyph} span over the
 * hyphen or dot that already exists; the framework's line breaker treats a replaced character as an object boundary (a break may occur on either side
 * of it), and the span draws that same character. Copy, Share, Process-text, drag, accessibility node text/selection, Assist/ContentCapture and
 * TextClassifier therefore all see the real text and real offsets, and spans never leave the process in a clip or node.
 */
final class I2pNameBreaks {
    private I2pNameBreaks() { }

    /** Draws and measures exactly the one character it covers; its only effect is the break opportunity around it. */
    static final class Glyph extends ReplacementSpan {
        @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) { return (int) Math.ceil(paint.measureText(text, start, end)); }
        @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) { canvas.drawText(text, start, end, x, y, paint); }
    }

    /** A canonical name or b32 value that {@link #format} gives break points. */
    static final class Value {
        final String canonical;
        Value(String canonical) { this.canonical = canonical; }
    }

    static Value value(String canonical) { return new Value(canonical); }

    /** The canonical value itself with break points; its characters are exactly {@code canonical}. */
    static Spannable text(String canonical) {
        final var out = new SpannableStringBuilder(canonical);
        apply(out, 0, canonical);
        return out;
    }

    /** Adds break points over {@code canonical}, which occupies {@code target} from {@code offset} on. */
    static void apply(Spannable target, int offset, String canonical) {
        final String b32 = ".b32.i2p";
        final int suffix = canonical.endsWith(b32) && canonical.length() > b32.length() ? canonical.length() - b32.length() : -1;
        for (int i = 0; i < canonical.length(); i++) {
            final char c = canonical.charAt(i);
            final boolean hyphen = c == '-' && i + 1 < canonical.length() && Character.isLetterOrDigit(canonical.charAt(i + 1));
            // An inner dot; the dot of the final ".i2p" stays with its label. Inside ".b32.i2p" no character is a break point: a line may end only before the whole suffix.
            final boolean dot = c == '.' && i > 0 && Character.isLetterOrDigit(canonical.charAt(i - 1)) && !(i + 4 == canonical.length() && canonical.startsWith(".i2p", i))
                    && (suffix < 0 || i < suffix);
            // The last character of the address hash carries the break that lets the whole ".b32.i2p" move to the next line (the hash itself has no word to protect).
            final boolean beforeSuffix = i + 1 == suffix && Character.isLetterOrDigit(c);
            if (hyphen && (suffix < 0 || i < suffix) || dot || beforeSuffix) target.setSpan(new Glyph(), offset + i, offset + i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    /**
     * {@link Context#getString(int, Object[])} whose {@link Value} arguments carry break points. The result's characters are exactly the formatted
     * string; the other arguments are used as they are.
     */
    static SpannableStringBuilder format(Context context, int resource, Object... args) {
        // Mask each Value with a private-use marker that no other argument contains, format once, then substitute the real value at each marker.
        int values = 0;
        for (Object arg : args) if (arg instanceof Value) values++;
        char base = 0xE000;
        while (base + values < 0xF8FF && clash(args, base, values)) base += (char) values;
        final var masked = args.clone(); final var canonicals = new String[values];
        for (int i = 0, k = 0; i < args.length; i++) if (args[i] instanceof Value v) { canonicals[k] = v.canonical; masked[i] = String.valueOf((char) (base + k)); k++; }
        final String template = context.getString(resource, masked);
        final var out = new SpannableStringBuilder();
        for (int i = 0; i < template.length(); i++) {
            final char c = template.charAt(i);
            final int k = c - base;
            if (values > 0 && k >= 0 && k < values) { final int at = out.length(); out.append(canonicals[k]); apply(out, at, canonicals[k]); }
            else out.append(c);
        }
        return out;
    }

    private static boolean clash(Object[] args, char base, int count) {
        for (Object arg : args) {
            if (arg instanceof Value) continue;
            final String s = String.valueOf(arg);
            for (int i = 0; i < s.length(); i++) if (s.charAt(i) >= base && s.charAt(i) < base + count) return true;
        }
        return false;
    }
}
