package crypto.crab.app.purl.utils;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ReplacementSpan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Display-only line-break opportunities for server addresses (the design's break rule): a line may break only AFTER {@code / ? & # = . _ -},
 * never before {@code -}, never inside a run of letters or digits (so a port number stays whole), never inside a digit-hyphen-digit group
 * and never between {@code scheme://} and the host.
 * <p>
 * The platform line breaker has no break-opportunity span, and a zero-width character in the text would leak into every copy, share,
 * process-text, accessibility and {@code getText()} path. Instead each allowed piece of an address token becomes a {@link ReplacementSpan}
 * that draws exactly its own characters: the text itself is never edited, so every offset, selection and external byte is the canonical
 * one. Tokens that are not plain ASCII are left unspanned (the platform's own breaking applies to them).
 * <p>
 * A piece is a unit the line breaker cannot split, so a legal piece wider than the line (a 56-character onion label or a 63-character DNS
 * label with its dot) would run past the edge and be clipped. A piece that does not fit the available width is therefore cut into chunks
 * that each fit (see {@link #pieces}); nothing is hidden, shrunk or removed.
 */
public final class AddressWrap {
    private static final String AFTER = "/?&#=._", AFTER_HOST = ".", SEPARATORS = "/?&#=._-:,;";

    private AddressWrap() { }

    /**
     * Marks every whitespace-delimited address token of {@code text} in place; characters are not touched. A piece wider than
     * {@code available} pixels (measured with {@code paint}) is marked as chunks that fit; {@code Integer.MAX_VALUE} offers every piece whole.
     */
    public static <T extends Spannable> T apply(@NonNull T text, int available, @Nullable Paint paint) {
        final int[] pieces = pieces(text.toString(), available, paint);
        for (int i = 0; i < pieces.length; i += 2) text.setSpan(new Piece(), pieces[i], pieces[i + 1], Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return text;
    }

    public static SpannableStringBuilder of(@NonNull CharSequence text, int available, @Nullable Paint paint) {
        return apply(new SpannableStringBuilder(text), available, paint);
    }

    /**
     * Start/end offset pairs of the pieces that are offered for {@code chars} at this width (the spans {@link #apply} adds).
     * A legal piece that fits is one pair. A piece (or an ASCII token without any break point, such as an IPv6 literal) that is wider than
     * {@code available} is cut into consecutive chunks that each fit, so no unbreakable unit is ever wider than the box and the platform's
     * own emergency breaker, which can overfill a line by a few pixels, is never relied on. A token that fits whole and has no break
     * point gets no span.
     */
    public static int[] pieces(@NonNull String chars, int available, @Nullable Paint paint) {
        final int limit = paint == null ? Integer.MAX_VALUE : available;
        final List<Integer> out = new ArrayList<>();
        int i = 0;
        while (i < chars.length()) {
            if (Character.isWhitespace(chars.charAt(i))) { i++; continue; }
            int end = i;
            while (end < chars.length() && !Character.isWhitespace(chars.charAt(end))) end++;
            final String token = chars.substring(i, end);
            if (ascii(token)) {
                final int[] cuts = cuts(token);
                int from = i;
                for (int k = 0; k <= cuts.length; k++) {
                    final int to = k == cuts.length ? end : i + cuts[k];
                    if (limit == Integer.MAX_VALUE || width(paint, chars, from, to) <= limit) { if (cuts.length > 0) { out.add(from); out.add(to); } }
                    else chunks(chars, from, to, limit, paint, out);
                    from = to;
                }
            }
            i = end;
        }
        final int[] result = new int[out.size()];
        for (int k = 0; k < result.length; k++) result[k] = out.get(k);
        return result;
    }

    /** Cuts {@code [from, to)} into the longest prefixes that fit; a separator is kept with the letters before it, never starting a line. */
    private static void chunks(String chars, int from, int to, int available, Paint paint, List<Integer> out) {
        int at = from;
        while (at < to) {
            int stop = at + 1; // one character always, even in a box narrower than a glyph
            while (stop < to && width(paint, chars, at, stop + 1) <= available) stop++;
            while (stop < to && stop - at > 1 && SEPARATORS.indexOf(chars.charAt(stop)) >= 0) stop--;
            out.add(at); out.add(stop);
            at = stop;
        }
    }

    private static boolean ascii(String token) {
        for (int i = 0; i < token.length(); i++) if (token.charAt(i) < 0x21 || token.charAt(i) > 0x7e) return false;
        return true;
    }

    private static int width(Paint paint, CharSequence text, int start, int end) { return (int) Math.ceil(paint.measureText(text, start, end)); }

    /** Offsets inside {@code token} at which a line may begin (ascending, each strictly inside the token). Empty: no break is offered. */
    public static int[] cuts(@NonNull String token) {
        if (!ascii(token)) return new int[0];
        final List<Integer> out = new ArrayList<>();
        final int scheme = token.indexOf("://");
        if (scheme < 0) { collect(token, 0, token.length(), AFTER, out); }
        else {
            final int hostFrom = scheme + 3;
            int hostTo = hostFrom;
            while (hostTo < token.length() && "/?#".indexOf(token.charAt(hostTo)) < 0) hostTo++;
            collect(token, hostFrom, hostTo, AFTER_HOST, out);
            collect(token, hostTo, token.length(), AFTER, out);
        }
        final int[] result = new int[out.size()];
        for (int i = 0; i < result.length; i++) result[i] = out.get(i);
        return result;
    }

    private static void collect(String token, int from, int to, String after, List<Integer> out) {
        for (int i = from; i < to; i++) {
            final char c = token.charAt(i);
            final boolean hyphen = c == '-';
            // A hyphen ends a piece, except inside a number group (09-41); nothing may end right before a hyphen.
            final boolean digits = hyphen && i > 0 && i + 1 < token.length() && Character.isDigit(token.charAt(i - 1)) && Character.isDigit(token.charAt(i + 1));
            if (!(hyphen ? !digits : after.indexOf(c) >= 0)) continue;
            if (i + 1 >= token.length() || token.charAt(i + 1) == '-') continue;
            out.add(i + 1);
        }
    }

    /** One allowed piece: reports its own width and draws its own characters, so the line breaker sees an unbreakable unit. */
    private static final class Piece extends ReplacementSpan {
        @Override public int getSize(@NonNull Paint paint, CharSequence text, int start, int end, @Nullable Paint.FontMetricsInt fm) {
            if (fm != null) paint.getFontMetricsInt(fm);
            return width(paint, text, start, end);
        }
        @Override public void draw(@NonNull Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, @NonNull Paint paint) {
            canvas.drawText(text, start, end, x, y, paint);
        }
    }
}
