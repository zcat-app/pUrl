package crypto.crab.app.purl.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcel;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.util.Log;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.lang.reflect.Method;

import crypto.crab.app.purl.ui.cleaning.CleaningSession;

/** Exact-method opt-in. Local parcels only, without launching an Activity or sending Binder traffic. */
public class CleaningDraftParcelTest {
    @Test
    public void measureExplicitDraftRestore() throws Exception {
        assumeTrue((getClass().getName() + "#measureExplicitDraftRestore").equals(
                InstrumentationRegistry.getArguments().getString("class")));
        final var decoder = PurlActivity.class.getDeclaredMethod("readDraft", Bundle.class);
        decoder.setAccessible(true);
        measure(decoder, "control", "https://google.com/search?q=Prague&utm=example", 2);
        measure(decoder, "dense", "https://example.org/?x" + "&x".repeat(32767), 32768);
        final var text = "https://example.org/" + "wrapped line\n".repeat(12000) + "?x=1";
        measure(decoder, "valid-long", "https://example.org/" + "wrapped-line/".repeat(12000) + "?x=1", 1);
        measure(decoder, "plain", text, 0);
        final var styled = new SpannableString(text);
        for (int i = 0; i < styled.length(); i += 512) {
            styled.setSpan(new StyleSpan(Typeface.BOLD), i, Math.min(i + 128, styled.length()),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        measure(decoder, "styled", styled, 0);
    }

    private static void measure(Method decoder, String label, CharSequence input, int rows) throws Exception {
        final var incoming = Parcel.obtain();
        final var saved = Parcel.obtain();
        try {
            new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, input)
                    .writeToParcel(incoming, 0);
            incoming.setDataPosition(0);
            final var intent = Intent.CREATOR.createFromParcel(incoming);
            if (input instanceof Spanned) {
                assertTrue(intent.getCharSequenceExtra(Intent.EXTRA_TEXT) instanceof Spanned);
            }
            final var source = TextEntryActivity.plainText(intent, Intent.ACTION_SEND);
            assertEquals(input.toString(), source);
            final var session = new CleaningSession(source);
            assertEquals(rows, session.state().occurrences.size());
            if (rows > 0) session.toggle(rows - 1);
            else assertEquals(source, session.state().output);
            session.edit(CleaningSession.Field.OUTPUT, source + "#edited");
            session.closeField();
            session.selections(2, 8, 1, 7);
            assertTrue(session.historyPayload() <= CleaningSession.MAX_PAYLOAD);
            final var expected = session.state();
            final var legacy = legacyState(expected);
            assertTrue(expected.sameContent(CleaningDraftState.read(legacy)));
            saved.writeBundle(legacy);
            final int legacyBytes = saved.dataSize();
            saved.setDataSize(0);
            saved.setDataPosition(0);
            final var compact = new Bundle();
            compact.putBoolean("cleaning.details", true);
            compact.putBoolean("cleaning.originalOpen", false);
            compact.putBoolean("cleaning.originalEditing", false);
            compact.putBoolean("cleaning.entry", false);
            CleaningDraftState.write(compact, expected, false);
            saved.writeBundle(compact);
            if (source.length() > 65536) assertTrue(saved.dataSize() < legacyBytes);

            for (int trial = 0; trial < 3; trial++) {
                saved.setDataPosition(0);
                final long start = SystemClock.elapsedRealtimeNanos();
                final var bundle = saved.readBundle(CleaningDraftParcelTest.class.getClassLoader());
                final var restored = new CleaningSession((CleaningSession.State) decoder.invoke(null, bundle));
                final long elapsed = SystemClock.elapsedRealtimeNanos() - start;
                final var actual = restored.state();
                assertTrue(expected.sameContent(actual));
                assertEquals(expected.sourceStart, actual.sourceStart);
                assertEquals(expected.sourceEnd, actual.sourceEnd);
                assertEquals(expected.outputStart, actual.outputStart);
                assertEquals(expected.outputEnd, actual.outputEnd);
                assertEquals(0, restored.historySize());
                Log.i("CleaningDraftParcel", "sdk=" + Build.VERSION.SDK_INT + " case=" + label
                        + " units=" + source.length() + " rows=" + rows + " intentBytes=" + incoming.dataSize()
                        + " legacyBytes=" + legacyBytes + " draftBytes=" + saved.dataSize() + " trial=" + trial + " restoreNs=" + elapsed);
            }
        } finally {
            saved.recycle();
            incoming.recycle();
        }
    }

    // The pre-C9 explicit keys. Framework view state is excluded from both measurements.
    private static Bundle legacyState(CleaningSession.State draft) {
        final var state = new Bundle();
        state.putString("cleaning.source", draft.source);
        state.putString("cleaning.output", draft.output);
        state.putBoolean("cleaning.details", true);
        state.putBoolean("cleaning.originalOpen", false);
        state.putBoolean("cleaning.originalEditing", false);
        state.putBoolean("cleaning.outputWarningDismissed", draft.outputWarningDismissed);
        state.putBoolean("cleaning.entry", false);
        state.putBoolean("cleaning.direct", draft.directOutput);
        final var selected = new boolean[draft.occurrences.size()];
        final var manual = new boolean[selected.length];
        for (int i = 0; i < selected.length; i++) {
            selected[i] = draft.occurrences.get(i).selected;
            manual[i] = draft.occurrences.get(i).manual();
        }
        state.putBooleanArray("cleaning.selected", selected);
        state.putBooleanArray("cleaning.manual", manual);
        state.putIntArray("cleaning.carets", new int[]{draft.sourceStart, draft.sourceEnd,
                draft.outputStart, draft.outputEnd});
        return state;
    }
}
