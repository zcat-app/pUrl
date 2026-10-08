package crypto.crab.app.purl.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Complete analysis; statuses refer to rows, not a truncated visible list. */
public final class BookmarkTransferPreview {
    public enum Status { NEW, SAVED, CONFLICT, DUPLICATE, AMBIGUOUS, INVALID }
    public final List<BookmarkTransferRecord> records;
    public final List<Status> statuses;
    public final int ignoredFields;
    public final int[] counts;

    public BookmarkTransferPreview(List<BookmarkTransferRecord> rows, int ignoredFields,
                                   Map<String, BookmarkTransferRecord> saved) {
        this(rows, ignoredFields, saved, null);
    }

    public BookmarkTransferPreview(List<BookmarkTransferRecord> rows, int ignoredFields,
                                   Map<String, BookmarkTransferRecord> saved, BookmarkTransferPreview previous) {
        records = Collections.unmodifiableList(new ArrayList<>(rows));
        this.ignoredFields = ignoredFields;
        final var result = new ArrayList<Status>(Collections.nCopies(rows.size(), Status.INVALID));
        final var groups = new HashMap<String, List<Integer>>();
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).url != null)
                groups.computeIfAbsent(rows.get(i).url, unused -> new ArrayList<>()).add(i);
        }
        for (final var group : groups.values()) {
            final var first = rows.get(group.get(0));
            boolean ambiguous = false;
            if (group.size() > 1) for (final int index : group) {
                final var row = rows.get(index);
                if (!row.valid || !first.sameFields(row)) ambiguous = true;
            }
            if (ambiguous) {
                for (final int index : group) result.set(index, Status.AMBIGUOUS);
            } else {
                final var existing = saved.get(first.url);
                result.set(group.get(0), !first.valid ? Status.INVALID : existing == null ? Status.NEW
                        : first.sameFields(existing) ? Status.SAVED : Status.CONFLICT);
                for (int i = 1; i < group.size(); i++) result.set(group.get(i), Status.DUPLICATE);
            }
        }
        if (previous != null) for (int i = 0; i < result.size(); i++) {
            if (result.get(i) == Status.NEW && previous.statuses.get(i) != Status.NEW)
                result.set(i, previous.statuses.get(i));
        }
        statuses = Collections.unmodifiableList(result);
        counts = new int[Status.values().length];
        for (final var status : statuses) counts[status.ordinal()]++;
    }
}
