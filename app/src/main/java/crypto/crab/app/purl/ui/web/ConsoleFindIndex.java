package crypto.crab.app.purl.ui.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A local, cancellable find over one immutable snapshot of visible console rows. */
final class ConsoleFindIndex {
    static final int MAX_QUERY_UNITS = 256;
    static final int MAX_ROWS = 512;
    static final int MAX_ROW_UNITS = 16_384;
    static final int MAX_TEXT_UNITS = 262_144;
    static final int MAX_HITS_PER_ROW = 128;
    static final int MAX_HITS = 1_000;

    record Hit(int row, int start, int end, int position) { }
    record Snapshot(List<WebConsoleItem> rows, int firstRow) { }
    record Result(List<Hit> hits, Map<Integer, List<Hit>> byRow, boolean partial) {
        static final Result EMPTY = new Result(List.of(), Map.of(), false);

        int positionOf(Hit previous) {
            for (final var hit : byRow.getOrDefault(previous.row(), List.of())) {
                if (hit.start() == previous.start() && hit.end() == previous.end()) return hit.position();
            }
            return -1;
        }
    }
    private record Normalized(String chars, int[] starts, int[] ends) { }

    private ConsoleFindIndex() { }

    /** Copy a bounded recent suffix on the UI thread. The log and Copy retain the original rows. */
    static Snapshot snapshot(List<WebConsoleItem> rows, boolean searchText) {
        final int size = rows.size();
        final int floor = Math.max(0, size - MAX_ROWS);
        int first = size;
        int units = 0;
        while (first > floor) {
            final int length = searchText ? Math.min(MAX_ROW_UNITS, rows.get(first - 1).message.length()) : 0;
            if (units + length > MAX_TEXT_UNITS) break;
            units += length;
            first--;
        }
        return new Snapshot(List.copyOf(rows.subList(first, size)), first);
    }

    static Result search(Snapshot snapshot, String text, WebConsoleItem.Phase phase) throws InterruptedException {
        if (text.length() > MAX_QUERY_UNITS) throw new IllegalArgumentException("Find query exceeds limit");
        final String query = normalize(text, text.length(), false).chars();
        if (query.isEmpty() && phase == null) return Result.EMPTY;
        final var all = new ArrayList<Hit>();
        final var byRow = new java.util.HashMap<Integer, List<Hit>>();
        boolean partial = snapshot.firstRow() > 0;
        for (int index = 0; index < snapshot.rows().size(); index++) {
            checkInterrupted();
            final int row = snapshot.firstRow() + index;
            final var item = snapshot.rows().get(index);
            if (phase != null && phase != item.phase) continue;
            final var matches = new ArrayList<Hit>();
            if (query.isEmpty()) {
                matches.add(new Hit(row, -1, -1, all.size()));
            } else {
                final int prefix = Math.min(MAX_ROW_UNITS, item.message.length());
                final boolean cut = prefix < item.message.length();
                partial |= cut;
                final int units = cut && Character.isHighSurrogate(item.message.charAt(prefix - 1)) ? prefix - 1 : prefix;
                final var source = normalize(item.message, units, true);
                int offset = source.chars().indexOf(query);
                final int rowBudget = Math.min(MAX_HITS_PER_ROW, MAX_HITS - all.size());
                while (offset >= 0 && matches.size() < rowBudget) {
                    checkInterrupted();
                    final int end = offset + query.length();
                    matches.add(new Hit(row, source.starts()[offset], source.ends()[end - 1], all.size() + matches.size()));
                    offset = source.chars().indexOf(query, end);
                }
                partial |= offset >= 0;
            }
            if (!matches.isEmpty()) {
                byRow.put(row, List.copyOf(matches));
                all.addAll(matches);
            }
        }
        return new Result(List.copyOf(all), Map.copyOf(byRow), partial);
    }

    /** Collapse whitespace within a message and retain the original UTF-16 span for each normalized code unit. */
    private static Normalized normalize(String text, int length, boolean offsets) throws InterruptedException {
        final var normalized = new StringBuilder(length);
        final int[] starts = offsets ? new int[length] : null;
        final int[] ends = offsets ? new int[length] : null;
        for (int index = 0; index < length;) {
            checkInterrupted();
            final int start = index;
            final char value = text.charAt(index++);
            final char output;
            if (Character.isWhitespace(value)) {
                while (index < length && Character.isWhitespace(text.charAt(index))) index++;
                if (normalized.length() == 0 || index == length) continue;
                output = ' ';
            } else {
                output = Character.toLowerCase(Character.toUpperCase(value));
            }
            if (offsets) {
                starts[normalized.length()] = start;
                ends[normalized.length()] = index;
            }
            normalized.append(output);
        }
        return new Normalized(normalized.toString(), starts, ends);
    }

    private static void checkInterrupted() throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException();
    }
}
