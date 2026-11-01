package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.model.SelectedPostCodec;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Kept Selected-post list summary: whether the preview holds text and how many saved-image occurrences it shows.
 *
 * <p>Provenance: only the owner's own complete preview description ({@link SelectedPostCodec.Description}, derived inside the confined storage
 * process and read through {@code OwnedLibraryClient.description} for the exact reviewed item) when a post is Kept or opened. Nothing is parsed
 * from payload bytes here and the list never triggers a read. The label (two small integers) is bound to the item's generated id, exact length and
 * SHA-256, kept in a bounded app-private no-backup label file (SPEC D-4 "indexes, labels"), and discarded the moment the item changes or disappears.
 * Items without a matching admitted observation (legacy items, a lost label file) are unknown and show only kind and size.
 */
final class LibrarySummary {
    static final int MAX_ITEMS = 128;
    static final int MAX_IMAGES = 64;
    private static final int MAGIC = 0x4C53554D, VERSION = 1;
    private static final long MAX_FILE = 16 + (long) MAX_ITEMS * 50;

    /** Text means kept text content; images counts the image occurrences the preview shows (duplicates included). */
    record Summary(boolean text, int images) {
        Summary {
            if (images < 0 || images > MAX_IMAGES || !text && images < 1) throw new IllegalArgumentException("Library summary bounds");
        }
    }

    static final class Entry {
        private final long id, length;
        private final byte[] digest;
        final Summary summary;
        Entry(OwnedLibraryClient.Item item, Summary summary) {
            id = item.id(); length = item.length(); digest = item.digest(); this.summary = summary;
        }
        boolean matches(OwnedLibraryClient.Item item) {
            return item != null && item.kind() == OwnedLibraryClient.Kind.SELECTED_POST && id == item.id() && length == item.length()
                    && Arrays.equals(digest, item.digest());
        }
    }

    /** The summary of a complete owner preview, or null when it is not a valid selected-post description. */
    static Summary of(SelectedPostCodec.Description description) {
        if (description == null) return null;
        final List<SelectedPostCodec.PreviewRecord> records = description.records();
        if (records.isEmpty() || records.size() > 64) return null;
        boolean text = false; int images = 0;
        for (final var record : records) {
            if (record.isText()) { if (!record.text().isBlank()) text = true; }
            else images++;
        }
        if (images > MAX_IMAGES || !text && images == 0) return null;
        return new Summary(text, images);
    }

    /** Current entries for the listed items: exact identity matches from {@code known} or {@code observed}, observed winning; everything else is dropped. */
    static Map<Long, Entry> reconcile(List<OwnedLibraryClient.Item> items, Map<Long, Entry> known, Map<Long, Entry> observed) throws IOException {
        if (items == null || items.size() > MAX_ITEMS) throw new IOException("Library summary bound");
        final var next = new LinkedHashMap<Long, Entry>();
        for (final var item : items) {
            if (item == null || item.kind() != OwnedLibraryClient.Kind.SELECTED_POST) continue;
            final var seen = observed.get(item.id());
            if (seen != null && seen.matches(item)) next.put(item.id(), seen);
            else { final var old = known.get(item.id()); if (old != null && old.matches(item)) next.put(item.id(), old); }
        }
        return Collections.unmodifiableMap(next);
    }

    static Summary summary(Map<Long, Entry> entries, OwnedLibraryClient.Item item) {
        final var entry = entries.get(item.id());
        return entry != null && entry.matches(item) ? entry.summary : null;
    }

    static boolean sameLabels(Map<Long, Entry> a, Map<Long, Entry> b) {
        if (a.size() != b.size()) return false;
        for (final var e : a.entrySet()) {
            final var other = b.get(e.getKey());
            if (other == null || other.id != e.getValue().id || other.length != e.getValue().length
                    || !Arrays.equals(other.digest, e.getValue().digest) || !other.summary.equals(e.getValue().summary)) return false;
        }
        return true;
    }

    /** The label file. A missing, oversized, malformed or truncated file is simply no labels: it can never fail the library or invent a count. */
    static Map<Long, Entry> load(File file) {
        try {
            if (!file.isFile() || file.length() > MAX_FILE) return Map.of();
            final byte[] bytes = Files.readAllBytes(file.toPath());
            final var in = new DataInputStream(new java.io.ByteArrayInputStream(bytes));
            if (in.readInt() != MAGIC || in.readInt() != VERSION) return Map.of();
            final int count = in.readInt();
            if (count < 0 || count > MAX_ITEMS) return Map.of();
            final var out = new LinkedHashMap<Long, Entry>();
            for (int i = 0; i < count; i++) {
                final long id = in.readLong(), length = in.readLong();
                final byte[] digest = new byte[32]; in.readFully(digest);
                final int text = in.readUnsignedByte(), images = in.readUnsignedByte();
                if (id < 1 || length < 1 || text > 1 || images > MAX_IMAGES || text == 0 && images == 0) return Map.of();
                final var item = new OwnedLibraryClient.Item(id, OwnedLibraryClient.Kind.SELECTED_POST, length, digest);
                if (out.put(id, new Entry(item, new Summary(text == 1, images))) != null) return Map.of();
            }
            return in.available() == 0 ? Collections.unmodifiableMap(out) : Map.of();
        } catch (IOException | RuntimeException failure) { return Map.of(); }
    }

    /** Atomic replace through a sibling temporary file. A failed save leaves the previous file and costs only the label's persistence. */
    static void save(File file, Map<Long, Entry> entries) throws IOException {
        if (entries.size() > MAX_ITEMS) throw new IOException("Library summary bound");
        final var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC); out.writeInt(VERSION); out.writeInt(entries.size());
            for (final var e : entries.values()) {
                out.writeLong(e.id); out.writeLong(e.length); out.write(e.digest);
                out.writeByte(e.summary.text() ? 1 : 0); out.writeByte(e.summary.images());
            }
        }
        final File temporary = new File(file.getParentFile(), file.getName() + ".tmp");
        try {
            Files.write(temporary.toPath(), bytes.toByteArray());
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { if (temporary.exists()) temporary.delete(); }
    }

    private LibrarySummary() { }
}
