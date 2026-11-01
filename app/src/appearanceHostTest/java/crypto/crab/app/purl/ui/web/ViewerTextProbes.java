package crypto.crab.app.purl.ui.web;

import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.lang.reflect.Method;
import java.text.BreakIterator;
import java.util.List;
import java.util.Locale;

/**
 * Drawn-text probes shared by the viewer host tests: every visible, laid-out TextView is checked line by line for (1) an ordinary word
 * cut in two without a drawn hyphen, (2) a line that ends inside a grapheme cluster or surrogate pair, and (3) the URL line-break rule
 * for the view's skin and value kind (an independent oracle: a line may end only after a permitted delimiter followed by a letter or
 * digit; never inside {@code https:}, never before a delimiter). A unit wider than the whole text area cannot be kept whole; those are
 * returned separately as unavoidable cases, never silently dropped. There is no per-paragraph exemption. No marker character exists any
 * more: the probes read the real laid-out characters.
 */
final class ViewerTextProbes {
    private static Method hyphenEdit;
    private static boolean hyphenSearched;

    private ViewerTextProbes() { }

    /** The platform's own record that line {@code line} ends with a drawn hyphen (hidden API, searched once); false when unknowable. */
    static boolean hyphenDrawn(Layout layout, int line) {
        if (!hyphenSearched) {
            hyphenSearched = true;
            for (String name : new String[] {"getEndHyphenEdit", "getHyphen"}) {
                for (Class<?> type = Layout.class; type != null && hyphenEdit == null; type = type.getSuperclass()) {
                    try { hyphenEdit = type.getDeclaredMethod(name, int.class); hyphenEdit.setAccessible(true); } catch (ReflectiveOperationException | RuntimeException ignored) { hyphenEdit = null; }
                }
                if (hyphenEdit != null) break;
            }
            if (hyphenEdit == null) { try { hyphenEdit = Class.forName("android.text.StaticLayout").getDeclaredMethod("getHyphen", int.class); hyphenEdit.setAccessible(true); } catch (ReflectiveOperationException | RuntimeException ignored) { hyphenEdit = null; } }
        }
        if (hyphenEdit == null) return false;
        try { return ((Number) hyphenEdit.invoke(layout, line)).intValue() != 0; } catch (ReflectiveOperationException | RuntimeException failure) { return false; }
    }

    /** All visible TextViews below {@code root}. Violations go to {@code findings}, cases no wrapping can fix to {@code unavoidable}. */
    static void scan(String name, View root, List<String> findings, List<String> unavoidable) {
        if (root.getVisibility() != View.VISIBLE) return;
        if (root instanceof TextView text && text.getLayout() != null && text.getWidth() > 0 && text.getText().length() > 0 && text.getLineCount() > 1) scanText(name, text, findings, unavoidable);
        if (root instanceof ViewGroup group) for (int i = 0; i < group.getChildCount(); i++) scan(name, group.getChildAt(i), findings, unavoidable);
    }

    private static void scanText(String name, TextView view, List<String> findings, List<String> unavoidable) {
        final Layout layout = view.getLayout();
        final String text = layout.getText().toString();
        final int available = view.getWidth() - view.getTotalPaddingLeft() - view.getTotalPaddingRight();
        final boolean zorro = view instanceof ViewerUrlTextView own ? own.zorroRule() : crypto.crab.app.purl.ui.AppearanceActivity.isZorro(view.getContext());
        final ViewerUrlBreaks.Kind kind = view instanceof ViewerUrlTextView own ? own.kind() : ViewerUrlBreaks.Kind.URL;
        final String label = name + " " + describe(view) + " \"" + abbreviate(text) + "\"";
        final BreakIterator graphemes = BreakIterator.getCharacterInstance(Locale.ROOT);
        graphemes.setText(text);
        for (int line = 0; line < layout.getLineCount() - 1; line++) {
            final int end = layout.getLineEnd(line);
            if (end <= 0 || end >= text.length()) continue;
            final String where = " [line " + line + " \"" + text.substring(layout.getLineStart(line), end) + "\" | next \"" + text.substring(end, Math.min(text.length(), end + 6)) + "\"]";
            if (Character.isLowSurrogate(text.charAt(end)) && Character.isHighSurrogate(text.charAt(end - 1))) { findings.add(label + where + " a line ends inside a surrogate pair"); continue; }
            final int before = end - 1, after = end;
            final boolean spaced = Character.isWhitespace(text.charAt(before)) || Character.isWhitespace(text.charAt(after));
            if (spaced) continue;
            if (!graphemes.isBoundary(end)) { findings.add(label + where + " a line ends inside a grapheme cluster"); continue; }
            final int tokenStart = tokenStart(text, before), tokenEnd = tokenEnd(text, after);
            final String token = text.substring(tokenStart, tokenEnd);
            final boolean urlsOnly = view instanceof ViewerUrlTextView own && own.urlsOnly();
            final boolean url = token.contains("://") || urlsOnly && token.indexOf('/') >= 0 || view instanceof ViewerUrlTextView && !urlsOnly;
            final boolean runBreak = Character.isLetterOrDigit(text.codePointBefore(end)) && Character.isLetterOrDigit(text.codePointAt(end));
            final float wordWidth = url ? 0 : tokenWidth(view, text, tokenStart, tokenEnd); // a whitespace-delimited token (hyphenated compounds included) is the platform's break unit
            if (url) {
                if (allowed(zorro, kind, text, tokenStart, tokenEnd, end)) continue;
                final int[] unit = unit(zorro, kind, text, tokenStart, tokenEnd, end);
                final float width = tokenWidth(view, text, unit[0], unit[1]);
                if (width > available) {
                    // an over-wide unit is cut at a legal internal - or _ boundary first; only a piece that still does not fit may be cut anywhere
                    if (internalBoundary(text, unit[0], unit[1], end)) continue;
                    int ps = end; while (ps > unit[0] && !internalBoundary(text, unit[0], unit[1], ps)) ps--;
                    int pe = end; while (pe < unit[1] && !internalBoundary(text, unit[0], unit[1], pe)) pe++;
                    final float piece = tokenWidth(view, text, ps, pe);
                    if (piece > available) { unavoidable.add(label + where + " unbreakable URL piece wider than the line (" + Math.round(piece) + " > " + available + ")"); continue; }
                    findings.add(label + where + " AVOIDABLE mid-word cut: the piece between internal - or _ boundaries fits (" + Math.round(piece) + " <= " + available + ")");
                    continue;
                }
                findings.add(label + where + " URL line break violates the rule (unit " + Math.round(width) + " <= " + available + ")");
            } else if (runBreak) {
                if (hyphenDrawn(layout, line)) continue;
                if (wordWidth > available) { unavoidable.add(label + where + " word wider than the line (" + Math.round(wordWidth) + " > " + available + ")"); continue; }
                findings.add(label + where + " ordinary word cut without a hyphen");
            }
        }
    }

    /** The oracle: may a line end at {@code at} inside this token? (B DESIGN / E DESIGN line-break rule, written out independently of the owner.) */
    static boolean allowed(boolean zorro, ViewerUrlBreaks.Kind kind, String text, int tokenStart, int tokenEnd, int at) {
        if (at <= tokenStart || at >= tokenEnd) return false;
        final int before = text.codePointBefore(at), after = text.codePointAt(at);
        if (!Character.isLetterOrDigit(after)) return false;
        if (zorro) return "/?&#=.-_".indexOf(before) >= 0;
        final int scheme = text.indexOf("://", tokenStart);
        final int authorityStart = scheme >= tokenStart && scheme < tokenEnd ? scheme + 3 : tokenStart;
        int authorityEnd = tokenEnd;
        for (int p = authorityStart; p < tokenEnd; p++) if ("/?#".indexOf(text.charAt(p)) >= 0) { authorityEnd = p; break; }
        return switch (kind) {
            case URL -> at < authorityStart ? false : at == authorityStart ? before == '/' && authorityStart > tokenStart : at <= authorityEnd ? before == '.' : "/?&#=-".indexOf(before) >= 0;
            case HOST -> before == '.';
            case FILE -> before == '-' || before == '_';
            case PATH -> before == '/' || before == '-' || before == '_';
        };
    }

    /** A legal internal boundary of an over-wide unit: right after a hyphen or underscore that a letter or digit follows (the unit's own ends count). */
    static boolean internalBoundary(String text, int unitStart, int unitEnd, int at) {
        if (at <= unitStart || at >= unitEnd) return true;
        return (text.charAt(at - 1) == '-' || text.charAt(at - 1) == '_') && Character.isLetterOrDigit(text.codePointAt(at));
    }

    /** The stretch between the permitted break points around {@code at}: what the rule keeps together. */
    private static int[] unit(boolean zorro, ViewerUrlBreaks.Kind kind, String text, int tokenStart, int tokenEnd, int at) {
        int s = at; while (s > tokenStart && !allowed(zorro, kind, text, tokenStart, tokenEnd, s)) s--;
        int e = at; while (e < tokenEnd && !allowed(zorro, kind, text, tokenStart, tokenEnd, e)) e++;
        return new int[] {s, Math.min(e, tokenEnd)};
    }

    /** Width of a stretch, in the paint it is drawn with (spans that change metrics included). */
    private static float tokenWidth(TextView view, String text, int s, int e) {
        final android.text.TextPaint paint = new android.text.TextPaint(view.getPaint());
        if (view.getLayout().getText() instanceof android.text.Spanned spanned)
            for (android.text.style.CharacterStyle style : spanned.getSpans(s, e, android.text.style.CharacterStyle.class)) if (!(style instanceof ViewerUrlBreaks.Unit)) style.updateDrawState(paint);
        return paint.measureText(text.substring(s, e));
    }

    private static int tokenStart(String text, int at) { int i = at; while (i > 0 && !Character.isWhitespace(text.charAt(i - 1))) i--; return i; }

    private static int tokenEnd(String text, int at) { int i = at; while (i < text.length() && !Character.isWhitespace(text.charAt(i))) i++; return i; }

    private static String describe(View view) {
        try { return view.getResources().getResourceEntryName(view.getId()); } catch (RuntimeException unnamed) { return view.getClass().getSimpleName(); }
    }

    private static String abbreviate(String text) {
        final String flat = text.replace('\n', ' ');
        return flat.length() > 48 ? flat.substring(0, 48) + "…" : flat;
    }
}
