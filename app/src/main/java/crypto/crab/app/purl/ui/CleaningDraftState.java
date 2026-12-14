package crypto.crab.app.purl.ui;

import android.os.Bundle;

import crypto.crab.app.purl.ui.cleaning.CleaningSession;

/** Only the current draft. Never writes the shared message separately or serializes Undo. */
final class CleaningDraftState {
    private CleaningDraftState() { }

    static void write(Bundle state, CleaningSession.State draft, boolean literal) {
        state.putString("cleaning.source", draft.source);
        final var source = draft.source;
        final var output = draft.output;
        final int common = Math.min(source.length(), output.length());
        int prefix = 0, suffix = 0;
        while (prefix < common && source.charAt(prefix) == output.charAt(prefix)) prefix++;
        while (suffix < common - prefix && source.charAt(source.length() - 1 - suffix)
                == output.charAt(output.length() - 1 - suffix)) suffix++;
        state.putInt("cleaning.prefix", prefix);
        state.putInt("cleaning.suffix", suffix);
        state.putString("cleaning.middle", output.substring(prefix, output.length() - suffix));
        state.putBoolean("cleaning.literal", literal && !draft.legacyDefaults);
        if (draft.legacyDefaults) state.putBoolean("cleaning.legacyDefaults", true);
        else state.remove("cleaning.legacyDefaults");
        state.putBoolean("cleaning.direct", draft.directOutput);
        state.putBoolean("cleaning.outputWarningDismissed", draft.outputWarningDismissed);
        state.putIntArray("cleaning.carets", new int[]{draft.sourceStart, draft.sourceEnd,
                draft.outputStart, draft.outputEnd});

        final int count = draft.occurrences.size();
        final var choices = new byte[(count + 3) / 4];
        for (int i = 0; i < count; i++) {
            final var row = draft.occurrences.get(i);
            final int bits = (row.manual() ? 2 : 0) | (row.selected ? 1 : 0);
            choices[i / 4] |= (byte) (bits << (2 * (i % 4)));
        }
        state.putInt("cleaning.count", count);
        state.putByteArray("cleaning.choices", choices);
    }

    static CleaningSession.State read(Bundle state) {
        final String source = state.getString("cleaning.source", "");
        final boolean direct = state.getBoolean("cleaning.direct");
        final boolean dismissed = state.getBoolean("cleaning.outputWarningDismissed");
        final int[] carets = state.getIntArray("cleaning.carets");
        final var c = carets != null && carets.length == 4 ? carets : new int[4];
        final byte[] choices = state.getByteArray("cleaning.choices");
        if (choices == null) {
            // Previous releases saved full strings and two separate boolean arrays.
            return CleaningSession.draft(source, state.getString("cleaning.output"),
                    state.getBooleanArray("cleaning.selected"), state.getBooleanArray("cleaning.manual"),
                    direct, dismissed, c[0], c[1], c[2], c[3], true);
        }
        final int prefix = state.getInt("cleaning.prefix");
        final int suffix = state.getInt("cleaning.suffix");
        final String output = source.substring(0, prefix) + state.getString("cleaning.middle", "")
                + source.substring(source.length() - suffix);
        if (state.getBoolean("cleaning.literal")) {
            return CleaningSession.messageDraft(source, output, direct, dismissed).selections(c[0], c[1], c[2], c[3]);
        }
        final int count = state.getInt("cleaning.count");
        final var selected = new boolean[count];
        final var manual = new boolean[count];
        for (int i = 0; i < count; i++) {
            final int bits = choices[i / 4] >> (2 * (i % 4));
            selected[i] = (bits & 1) != 0;
            manual[i] = (bits & 2) != 0;
        }
        return CleaningSession.draft(source, output, selected, manual, direct, dismissed,
                c[0], c[1], c[2], c[3], state.getBoolean("cleaning.legacyDefaults"));
    }
}
