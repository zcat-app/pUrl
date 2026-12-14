package crypto.crab.app.purl.ui.cleaning;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import crypto.crab.app.purl.enums.FastCleanEnum;
import crypto.crab.app.purl.url.Parameter;
import crypto.crab.app.purl.url.UrlWithParams;
import crypto.crab.app.purl.utils.BookmarkUrlValidator;
import crypto.crab.app.purl.utils.ParseURLUtils;

/** UI-thread-owned editor data. Contains no Activity, View, saved-history or global owner. */
public final class CleaningSession {
    public static final int MAX_STEPS = 20;
    public static final long MAX_PAYLOAD = 256 * 1024;
    public enum Field { SOURCE, OUTPUT }
    public enum Reason { DEFAULT_DROP, RULE_KEEP, RULE_LATER, MANUAL_KEEP, MANUAL_DROP }

    public static final class Occurrence {
        public final String key, value, rule;
        public final boolean inFragment, selected;
        public final Reason reason;
        private Occurrence(String key, String value, boolean inFragment, boolean selected,
                           Reason reason, String rule) {
            this.key = key; this.value = value; this.inFragment = inFragment;
            this.selected = selected; this.reason = reason; this.rule = rule;
        }
        public boolean manual() { return reason == Reason.MANUAL_KEEP || reason == Reason.MANUAL_DROP; }
        private Occurrence choose(boolean keep) {
            return new Occurrence(key, value, inFragment, keep,
                    keep ? Reason.MANUAL_KEEP : Reason.MANUAL_DROP, rule);
        }
        private Parameter parameter() {
            final var p = new Parameter(key, value, inFragment);
            p.shouldBeAdded = selected;
            return p;
        }
        private boolean same(Occurrence other) {
            return Objects.equals(key, other.key) && Objects.equals(value, other.value)
                    && inFragment == other.inFragment && selected == other.selected
                    && reason == other.reason && Objects.equals(rule, other.rule);
        }
    }

    public static final class State {
        public final String source, output, base, fragment;
        public final List<Occurrence> occurrences;
        public final boolean directOutput, outputWarningDismissed, legacyDefaults;
        public final int sourceStart, sourceEnd, outputStart, outputEnd;
        private State(String source, String output, String base, String fragment,
                      List<Occurrence> occurrences, boolean directOutput, boolean outputWarningDismissed,
                      int sourceStart, int sourceEnd, int outputStart, int outputEnd, boolean legacyDefaults) {
            this.legacyDefaults = legacyDefaults;
            this.source = source; this.output = output; this.base = base; this.fragment = fragment;
            this.occurrences = Collections.unmodifiableList(new ArrayList<>(occurrences));
            this.directOutput = directOutput;
            this.outputWarningDismissed = directOutput && outputWarningDismissed;
            this.sourceStart = sourceStart; this.sourceEnd = sourceEnd;
            this.outputStart = outputStart; this.outputEnd = outputEnd;
        }
        public UrlWithParams parsed() {
            final var list = new ArrayList<Parameter>();
            for (final var o : occurrences) list.add(o.parameter());
            return new UrlWithParams(base, fragment, list);
        }
        private State with(String output, List<Occurrence> rows, boolean direct, boolean dismissed) {
            return new State(source, output, base, fragment, rows, direct, dismissed,
                    sourceStart, sourceEnd, outputStart, outputEnd, legacyDefaults);
        }
        public State selections(int ss, int se, int os, int oe) {
            return new State(source, output, base, fragment, occurrences, directOutput, outputWarningDismissed,
                    clamp(ss, source.length()), clamp(se, source.length()),
                    clamp(os, output.length()), clamp(oe, output.length()), legacyDefaults);
        }
        /** Deterministic serialized payload accounting; never claims JVM allocation size. */
        public long payload() {
            long size = stringSize(source) + stringSize(output) + stringSize(base)
                    + stringSize(fragment) + 2 + 4 * 4 + 4;
            for (final var o : occurrences)
                size += stringSize(o.key) + stringSize(o.value) + stringSize(o.rule) + 2 + 4;
            return size;
        }
        public boolean sameContent(State other) {
            if (!source.equals(other.source) || !output.equals(other.output)
                    || !base.equals(other.base) || !fragment.equals(other.fragment)
                    || directOutput != other.directOutput || outputWarningDismissed != other.outputWarningDismissed
                    || occurrences.size() != other.occurrences.size()) return false;
            for (int i = 0; i < occurrences.size(); i++)
                if (!occurrences.get(i).same(other.occurrences.get(i))) return false;
            return true;
        }
    }

    // Only the incoming ACTION_SEND message has this identity. Its candidates are never actions.
    private final String message;
    private State current;
    private final ArrayDeque<State> predecessors = new ArrayDeque<>();
    private long payload;
    private Field activeField;
    private State activePredecessor;
    private boolean interrupted;

    public CleaningSession(String source) { this(defaults(source == null ? "" : source), null); }
    /** A draft-only restore deliberately creates no predecessor history. */
    public CleaningSession(State draft) { this(draft, null); }
    public CleaningSession(State draft, String message) {
        this.message = message;
        current = Objects.requireNonNull(draft);
    }

    /** A caption is plain text until a user chooses or edits a link. */
    public static State messageDraft(String source, String output, boolean direct, boolean dismissed) {
        return new State(source, output, source, "", Collections.emptyList(), direct, direct && dismissed,
                source.length(), source.length(), output.length(), output.length(), false);
    }

    private State fresh(String source) {
        return source.equals(message) ? messageDraft(source, source, false, false) : defaults(source);
    }

    public void chooseLink(String link) {
        closeField();
        if (!link.equals(current.source)) change(fresh(link));
    }
    public State state() { return current; }
    public int historySize() { return predecessors.size(); }
    public long historyPayload() { return payload; }
    public boolean canUndo() { return !predecessors.isEmpty(); }
    public boolean takeInterruption() { final boolean value = interrupted; interrupted = false; return value; }
    public void selections(int ss, int se, int os, int oe) { current = current.selections(ss, se, os, oe); }

    public void edit(Field field, String text) {
        if (text.equals(field == Field.SOURCE ? current.source : current.output)) return;
        final var next = field == Field.SOURCE ? fresh(text) : current.with(text, current.occurrences, true, false);
        if (current.sameContent(next)) return;
        if (activeField != field) {
            closeField();
            activePredecessor = retain(current) ? current : null;
            activeField = field;
        }
        current = next;
        // Return to the exact starting editing state: discard the net-no-op group.
        if (activePredecessor != null && current.sameContent(activePredecessor)) {
            removeLast();
            activePredecessor = null;
            activeField = null;
        }
    }
    public void closeField() { activeField = null; activePredecessor = null; }
    /** Closing the notice updates the current edit without creating an Undo step. */
    public void dismissOutputWarning() {
        closeField();
        if (current.directOutput && !current.outputWarningDismissed)
            current = current.with(current.output, current.occurrences, true, true);
    }

    public void toggle(int index) {
        closeField();
        final var rows = new ArrayList<>(current.occurrences);
        rows.set(index, rows.get(index).choose(!rows.get(index).selected));
        final var parsed = new ArrayList<Parameter>();
        for (final var row : rows) parsed.add(row.parameter());
        final var result = ParseURLUtils.rebuildURL(new UrlWithParams(current.base, current.fragment, parsed));
        change(current.with(rebuildPadding(current.source, result, current.legacyDefaults),
                rows, false, false));
    }
    /** An old opaque fragment may now have editable rows even when the saved draft had none. */
    public boolean legacyResetChangesResult() {
        if (!current.legacyDefaults || !current.occurrences.isEmpty()) return false;
        final var next = fresh(current.source);
        return !next.occurrences.isEmpty() || !next.output.equals(current.output);
    }

    public void reset() {
        closeField();
        final var next = fresh(current.source).selections(current.sourceStart, current.sourceEnd,
                current.outputStart, current.outputEnd);
        if (current.legacyDefaults && current.sameContent(next)) current = next;
        else change(next);
    }
    private void change(State next) {
        if (current.sameContent(next)) return;
        retain(current);
        current = next;
    }
    public boolean undo() {
        closeField();
        if (!canUndo()) return false;
        current = removeLast();
        return true;
    }
    public void clear() { predecessors.clear(); payload = 0; closeField(); }
    private boolean retain(State state) {
        final long bytes = state.payload();
        if (bytes > MAX_PAYLOAD) {
            clear();
            interrupted = true;
            return false;
        }
        while (!predecessors.isEmpty()
                && (predecessors.size() >= MAX_STEPS || payload + bytes > MAX_PAYLOAD)) {
            payload -= predecessors.removeFirst().payload();
        }
        predecessors.addLast(state);
        payload += bytes;
        return true;
    }
    private State removeLast() {
        final var state = predecessors.removeLast();
        payload -= state.payload();
        return state;
    }
    private static State defaults(String source) {
        return defaults(source, false);
    }

    private static String rebuildPadding(String source, String result, boolean legacy) {
        // Old rows already contain the outer padding. Preserve it exactly once even if
        // the final parameter carrying trailing whitespace has just been dropped.
        return CleaningAddress.padded(source, legacy ? CleaningAddress.core(result) : result);
    }

    private static State defaults(String source, boolean legacy) {
        final var core = CleaningAddress.core(source);
        if (!legacy && !BookmarkUrlValidator.isValid(core)) return messageDraft(source, source, false, false);
        // Pre-C9 arrays index the untrimmed parse. Leading whitespace can prevent both
        // host matching and fragment recognition, changing the actual occurrence map.
        final var parsed = ParseURLUtils.parseURLWithParams(legacy ? source : core);
        final var rule = FastCleanEnum.forUrl(parsed.baseUrl);
        final var rows = new ArrayList<Occurrence>();
        final var keptKeys = new HashSet<String>();
        for (final var p : parsed.parameters) {
            // The pre-C9 draft used only the first raw primary key, including an empty value.
            if (legacy) p.shouldBeAdded = rule != null && rule.keptParameter.equals(p.key)
                    && !keptKeys.contains(p.key);
            if (p.shouldBeAdded) keptKeys.add(p.key);
            final boolean matching = rule != null && !p.inFragment && keptKeys.contains(p.key);
            final Reason reason = p.shouldBeAdded ? Reason.RULE_KEEP
                    : matching ? Reason.RULE_LATER : Reason.DEFAULT_DROP;
            rows.add(new Occurrence(p.key, p.value, p.inFragment, p.shouldBeAdded,
                    reason, matching ? rule.name() : null));
        }
        final var output = rebuildPadding(source, ParseURLUtils.rebuildURL(parsed), legacy);
        return new State(source, output, parsed.baseUrl, parsed.fragmentSuffix, rows, false, false,
                source.length(), source.length(), output.length(), output.length(), legacy);
    }
    /** Restore current draft selections and explicit provenance without creating history. */
    public static State draft(String source, String output, boolean[] selected, boolean[] manual,
                              boolean direct, boolean dismissed, int ss, int se, int os, int oe) {
        return draft(source, output, selected, manual, direct, dismissed, ss, se, os, oe, false);
    }

    public static State draft(String source, String output, boolean[] selected, boolean[] manual,
                              boolean direct, boolean dismissed, int ss, int se, int os, int oe, boolean legacy) {
        final var initial = defaults(source == null ? "" : source, legacy && selected != null);
        // An empty saved map can represent a literal draft. Never invent rows for it.
        if (legacy && selected != null && selected.length == 0 && !initial.occurrences.isEmpty())
            return messageDraft(initial.source, output == null ? initial.source : output, direct, dismissed)
                    .selections(ss, se, os, oe);
        final var rows = new ArrayList<>(initial.occurrences);
        if (selected != null && manual != null && selected.length == rows.size() && manual.length == rows.size()) {
            for (int i = 0; i < rows.size(); i++) {
                final var row = rows.get(i);
                if (manual[i]) rows.set(i, row.choose(selected[i]));
                else if (row.selected != selected[i]) {
                    // Saved automatic choices are authoritative even if a bundled rule has changed.
                    final var rule = FastCleanEnum.forUrl(initial.base);
                    rows.set(i, new Occurrence(row.key, row.value, row.inFragment, selected[i],
                            selected[i] ? Reason.RULE_KEEP : Reason.DEFAULT_DROP,
                            selected[i] && rule != null ? rule.name() : null));
                }
            }
        }
        return initial.with(output == null ? initial.output : output, rows, direct, dismissed).selections(ss, se, os, oe);
    }
    private static int clamp(int n, int length) { return Math.max(0, Math.min(n, length)); }
    private static long stringSize(String text) { return 4L + (text == null ? 0 : 2L * text.length()); }
}
