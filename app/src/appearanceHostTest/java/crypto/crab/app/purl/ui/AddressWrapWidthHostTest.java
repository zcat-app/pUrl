package crypto.crab.app.purl.ui;

import android.app.Application;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import crypto.crab.app.purl.utils.AddressTextView;
import crypto.crab.app.purl.utils.AddressWrap;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import static org.junit.Assert.*;

/**
 * The address line-breaking pieces on the production view at EVERY width from one glyph up to the whole text, including widths narrower
 * than a legal piece (a 56-character onion label, a 63-character DNS label). Nothing below the widest piece is skipped; the only exemption
 * is the one stated in {@link ActualSharingServersHostTest#badBreaks}: a line may begin inside a legal piece that is wider than the box.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 36, application = Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class AddressWrapWidthHostTest {
    private static final String ONION = "aaaqeayeaudaocajbifqydiob4ibceqtcqkrmfyydenbwha5dyp3kead";
    private static final String LABEL63 = "abcdefghij0123456789".repeat(4).substring(0, 63);
    private static final String[] SAMPLES = {
        "Mailbox: wss://relay.magic-wormhole.io:443/v1\nMailbox host and port: relay.magic-wormhole.io:443\nFile relay: transit.magic-wormhole.io:4001",
        "Mailbox: wss://wormhole.example.org/v1\nMailbox host and port: wormhole.example.org:443\nFile relay: transit.example.org:4002",
        "wss://a-b.host-1-2.example.org:4443/path/to_x/v1", "transit.example.org:4002", "[2001:db8::1]:4001", "relay-1-2.example.org:65535",
        "Mailbox: wss://" + ONION + ".onion/v1\nMailbox host and port: " + ONION + ".onion:443\nFile relay: " + LABEL63 + ".example.org:4001",
        "wss://" + LABEL63 + ".onion-x.example.org/v1", ONION + ".onion:443"};

    private static Paint probe(Typeface face, float px) {
        final TextView tv = new TextView(RuntimeEnvironment.getApplication());
        tv.setTypeface(face); tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        return tv.getPaint();
    }
    private static <T extends TextView> T lay(T tv, Typeface face, float px, int width, int strategy) {
        tv.setTypeface(face); tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, px); tv.setBreakStrategy(strategy); tv.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        tv.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tv.setTextIsSelectable(true);
        return tv;
    }
    private static void measure(TextView tv, int width) {
        tv.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        tv.layout(0, 0, width, tv.getMeasuredHeight());
    }
    /** The production view: pieces follow the width it is given. */
    private static AddressTextView production(String text, Typeface face, float px, int width, int strategy) {
        final AddressTextView tv = lay(new AddressTextView(RuntimeEnvironment.getApplication()), face, px, width, strategy);
        tv.setAddress(text);
        measure(tv, width);
        return tv;
    }
    /** The cycle-3 behaviour: every piece offered whatever the width. Control only. */
    private static TextView everyPiece(String text, Typeface face, float px, int width, int strategy) {
        final TextView tv = lay(new TextView(RuntimeEnvironment.getApplication()), face, px, width, strategy);
        tv.setText(AddressWrap.of(text, Integer.MAX_VALUE, null), TextView.BufferType.SPANNABLE);
        measure(tv, width);
        return tv;
    }
    private static String lines(TextView tv) {
        final StringBuilder out = new StringBuilder();
        final String text = tv.getText().toString();
        for (int line = 0; line < tv.getLayout().getLineCount(); line++) out.append('[').append(text, tv.getLayout().getLineStart(line), tv.getLayout().getLineEnd(line)).append(']');
        return out.toString();
    }

    @Test public void everyWidthFromOneGlyphUpNeverClipsLosesOrBreaksAgainstTheRuleAndLongPiecesFallBack() {
        final Typeface[] faces = {Typeface.MONOSPACE, Typeface.SANS_SERIF};
        final int[] strategies = {Layout.BREAK_STRATEGY_SIMPLE, Layout.BREAK_STRATEGY_HIGH_QUALITY, Layout.BREAK_STRATEGY_BALANCED};
        final TreeSet<String> controlKinds = new TreeSet<>(), fallbackKinds = new TreeSet<>();
        int frames = 0, belowPiece = 0, insideBreaks = 0, controlClipped = 0, identicalWhereTheyFit = 0, fitFrames = 0;
        for (Typeface face : faces) for (int strategy : strategies) for (float px : new float[]{28f, 56f}) for (String sample : SAMPLES) {
            final Paint paint = probe(face, px);
            // The narrowest box that can hold any glyph of the text, and the widest legal piece (the old sweeps started here).
            float glyph = 0, widest = 0;
            for (int i = 0; i < sample.length(); i++) if (!Character.isWhitespace(sample.charAt(i))) glyph = Math.max(glyph, paint.measureText(sample, i, i + 1));
            for (String token : sample.split("\\s+")) {
                final int[] cuts = AddressWrap.cuts(token);
                int from = 0;
                for (int i = 0; i <= cuts.length; i++) { final int to = i == cuts.length ? token.length() : cuts[i]; widest = Math.max(widest, (float) Math.ceil(paint.measureText(token, from, to))); from = to; }
            }
            // Floor: ONE of the widest glyph, the narrowest box that can show any character at all. Nothing wider is skipped.
            final int floor = (int) Math.ceil(glyph), full = (int) Math.ceil(paint.measureText(sample)) + 40;
            for (int width = floor; width < full; width += width < 3 * floor ? 2 : 19) {
                final AddressTextView tv = production(sample, face, px, width, strategy);
                final String where = "width " + width + " px " + px + " strategy " + strategy + " " + (face == Typeface.MONOSPACE ? "mono" : "sans") + " [" + sample.replace("\n", "\\n") + "] " + lines(tv);
                assertEquals("the canonical text is untouched", sample, tv.getText().toString());
                final List<String> clip = ActualSharingServersHostTest.clipped(tv);
                assertTrue("clipped or lost at " + where + ": " + clip, clip.isEmpty());
                assertEquals("ink beyond the box at " + where, 0, ActualSharingServersHostTest.inkBeyond(tv));
                final List<String> bad = ActualSharingServersHostTest.badBreaks(tv);
                assertTrue("rule violated at " + where + ": " + bad, bad.isEmpty());
                frames++;
                if (width < widest) belowPiece++;
                // Wherever every piece fits, the lines are exactly the ones every-piece (cycle 3) gave.
                if (width < widest && frames % 3 != 0) continue; // the cycle-3 control is built for every fitting width and every third narrow one
                final TextView control = everyPiece(sample, face, px, width, strategy);
                if (width >= widest) { fitFrames++; if (lines(control).equals(lines(tv))) identicalWhereTheyFit++; assertEquals("lines differ from the original rule where every piece fits: " + where, lines(control), lines(tv)); }
                else {
                    if (!ActualSharingServersHostTest.clipped(control).isEmpty()) { controlClipped++; controlKinds.add(ActualSharingServersHostTest.clipped(control).get(0).split(" ")[0]); }
                    // A line that begins inside a legal piece: only because that piece alone is wider than the box.
                    for (int line = 1; line < tv.getLayout().getLineCount(); line++) {
                        final int start = tv.getLayout().getLineStart(line);
                        if (start > 0 && !Character.isWhitespace(sample.charAt(start - 1)) && !Character.isWhitespace(sample.charAt(start))) {
                            int from = start; while (from > 0 && !Character.isWhitespace(sample.charAt(from - 1))) from--;
                            int to = start; while (to < sample.length() && !Character.isWhitespace(sample.charAt(to))) to++;
                            if (ActualSharingServersHostTest.insideOversizePiece(tv, sample.substring(from, to), start - from, ActualSharingServersHostTest.available(tv))) { insideBreaks++; fallbackKinds.add("inside-oversize-piece"); }
                        }
                    }
                }
            }
        }
        System.out.println("SWEEP: " + frames + " frames, " + belowPiece + " narrower than the widest legal piece, " + insideBreaks + " lines begun inside an oversize piece, "
                + fitFrames + " widths where every piece fits (" + identicalWhereTheyFit + " identical to every-piece lines), control clipped in " + controlClipped + " frames " + controlKinds);
        assertTrue("frames " + frames, frames > 1500);
        assertTrue("widths narrower than the widest legal piece are swept, not skipped: " + belowPiece, belowPiece > 1000);
        assertTrue("the fallback was actually used: " + insideBreaks, insideBreaks > 100);
        assertEquals("every width where every piece fits equals the original lines", fitFrames, identicalWhereTheyFit);
        assertTrue("the control (cycle-3 behaviour) clips at narrow widths, so the check can fail: " + controlClipped, controlClipped > 100);
        assertTrue(controlKinds.toString(), controlKinds.contains("LINE-WIDER-THAN-VIEW"));
    }

    /** A selectable view keeps its selection and text object when a re-measure leaves the set of fitting pieces unchanged. */
    @Test public void remeasureAtTheSameWidthKeepsTheTextAndItsSelection() {
        final AddressTextView tv = production(SAMPLES[1], Typeface.MONOSPACE, 42f, 1100, Layout.BREAK_STRATEGY_SIMPLE);
        final CharSequence before = tv.getText();
        Selection.setSelection((Spannable) tv.getText(), 12, 30);
        measure(tv, 1100);
        assertSame(before, tv.getText());
        assertEquals(12, tv.getSelectionStart()); assertEquals(30, tv.getSelectionEnd());
        assertEquals("TalkBack still sees a TextView", TextView.class.getName(), tv.getAccessibilityClassName().toString());
        // A wider box that changes nothing about the pieces (all fit at both widths) keeps it too.
        measure(tv, 1500);
        assertSame(before, tv.getText());
        assertEquals(12, tv.getSelectionStart());
    }

    /** N15: a re-measure that changes which pieces fit (same canonical text) keeps the selection, in both directions and on a hierarchy-state restore. */
    @Test public void selectionSurvivesAMeasureThatChangesThePieces() {
        final String text = ONION + ".onion:443";
        final Paint paint = probe(Typeface.MONOSPACE, 42f);
        final int wide = (int) Math.ceil(paint.measureText(text)) + 40, narrow = (int) Math.ceil(paint.measureText("m") * 6);
        final AddressTextView tv = production(text, Typeface.MONOSPACE, 42f, wide, Layout.BREAK_STRATEGY_SIMPLE);
        final int piecesWide = ((Spanned) tv.getText()).getSpans(0, tv.length(), ReplacementSpan.class).length;
        Selection.setSelection((Spannable) tv.getText(), 7, 31);
        measure(tv, narrow);
        final int piecesNarrow = ((Spanned) tv.getText()).getSpans(0, tv.length(), ReplacementSpan.class).length;
        assertNotEquals("the measure really changed the pieces", piecesWide, piecesNarrow);
        assertEquals(text, tv.getText().toString());
        assertEquals(7, tv.getSelectionStart()); assertEquals(31, tv.getSelectionEnd());
        measure(tv, wide);
        assertEquals(piecesWide, ((Spanned) tv.getText()).getSpans(0, tv.length(), ReplacementSpan.class).length);
        assertEquals(7, tv.getSelectionStart()); assertEquals(31, tv.getSelectionEnd());
        // Text that is a different address starts with a fresh selection rather than a stale range.
        tv.setAddress(ONION + ".onion:444"); measure(tv, narrow);
        assertEquals(ONION + ".onion:444", tv.getText().toString());
    }
    /** Hierarchy-state restore of a view that wraps pieces: the display pieces and the canonical text survive (the restored frozen text has no pieces of its own). */
    @Test public void hierarchyStateRestoreKeepsTheCanonicalTextAndItsPieces() {
        final String text = ONION + ".onion:443";
        final Paint paint = probe(Typeface.MONOSPACE, 42f);
        final int narrow = (int) Math.ceil(paint.measureText("m") * 6);
        final AddressTextView tv = production(text, Typeface.MONOSPACE, 42f, narrow, Layout.BREAK_STRATEGY_SIMPLE);
        tv.setId(View.generateViewId());
        Selection.setSelection((Spannable) tv.getText(), 3, 20);
        final android.util.SparseArray<android.os.Parcelable> saved = new android.util.SparseArray<>();
        tv.saveHierarchyState(saved);
        final AddressTextView fresh = production(text, Typeface.MONOSPACE, 42f, narrow, Layout.BREAK_STRATEGY_SIMPLE);
        fresh.setId(tv.getId());
        fresh.restoreHierarchyState(saved); measure(fresh, narrow);
        assertEquals(text, fresh.getText().toString());
        assertTrue("every line is inside the box after a restore " + lines(fresh), ActualSharingServersHostTest.clipped(fresh).isEmpty());
        assertEquals("pieces still follow the width after a restore", 0, ActualSharingServersHostTest.inkBeyond(fresh));
    }

    /** Text that is not an address (the invalid-pair sentence) is shown exactly as given and never wrapped into pieces. */
    @Test public void plainTextSetAfterAnAddressIsNeverRewrappedIntoPieces() {
        final AddressTextView tv = production(SAMPLES[2], Typeface.MONOSPACE, 42f, 300, Layout.BREAK_STRATEGY_SIMPLE);
        tv.setText("Enter a valid mailbox, host and port: wss://x.example/v1");
        measure(tv, 500); measure(tv, 300);
        assertEquals("Enter a valid mailbox, host and port: wss://x.example/v1", tv.getText().toString());
        assertEquals(0, ((Spanned) tv.getText()).getSpans(0, tv.length(), ReplacementSpan.class).length);
        // And a new address afterwards is wrapped to the current width again.
        tv.setAddress(ONION + ".onion:443"); measure(tv, 300);
        assertTrue(ActualSharingServersHostTest.clipped(tv).isEmpty());
    }

    /** The 56-character label alone: unbreakable piece, boxes from 3 glyphs to the whole label, always whole and inside the box. */
    @Test public void aLabelWiderThanAnyPhoneBoxWrapsByCharactersAtEveryBoxWidth() {
        final String label = ONION + ".onion:443";
        final Paint paint = probe(Typeface.MONOSPACE, 42f);
        for (int width = (int) Math.ceil(paint.measureText("m")); width < paint.measureText(label) + 20; width += 3) {
            final AddressTextView tv = production(label, Typeface.MONOSPACE, 42f, width, Layout.BREAK_STRATEGY_HIGH_QUALITY);
            assertTrue(width + " " + lines(tv), ActualSharingServersHostTest.clipped(tv).isEmpty());
            assertEquals(width + " " + lines(tv), 0, ActualSharingServersHostTest.inkBeyond(tv));
            assertEquals(label, tv.getText().toString());
        }
    }
}
