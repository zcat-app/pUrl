package crypto.crab.app.purl.ui.web;

import static org.junit.Assert.*;

import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.model.SelectedPostCodec;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** Derivation, identity binding and label-file robustness of the kept Selected-post list summary. */
public final class LibrarySummaryTest {
    private static SelectedPostCodec.PreviewRecord text(String value) { return new SelectedPostCodec.PreviewRecord(value, 0, 0); }
    private static SelectedPostCodec.PreviewRecord image(int w, int h) { return new SelectedPostCodec.PreviewRecord(null, w, h); }
    private static SelectedPostCodec.Description described(String source, String author, String date, SelectedPostCodec.PreviewRecord... records) {
        return new SelectedPostCodec.Description(source, author, date, List.of(records));
    }
    private static OwnedLibraryClient.Item post(long id, long length, int seed) {
        final byte[] digest = new byte[32]; java.util.Arrays.fill(digest, (byte) seed);
        return new OwnedLibraryClient.Item(id, OwnedLibraryClient.Kind.SELECTED_POST, length, digest);
    }

    @Test public void textAndImagesAreCountedFromThePreviewOccurrences() {
        assertEquals(new LibrarySummary.Summary(true, 2), LibrarySummary.of(described("", "", "", text("a"), image(10, 10), text("b"), image(20, 20))));
        assertEquals(new LibrarySummary.Summary(true, 0), LibrarySummary.of(described("", "", "", text("a"), text("b"))));
        assertEquals(new LibrarySummary.Summary(false, 3), LibrarySummary.of(described("", "", "", image(1, 1), image(2, 2), image(3, 3))));
    }
    @Test public void duplicateImagesAreSeparateOccurrences() {
        assertEquals(3, LibrarySummary.of(described("", "", "", text("x"), image(5, 5), image(5, 5), image(5, 5))).images());
    }
    @Test public void metadataAndBlankTextAreNotKeptText() {
        // Source/author/date are labels, and whitespace is not text content: an image-only post has no text.
        final var onlyImage = LibrarySummary.of(described("https://example.invalid/a", "Author", "2026-10-25", image(4, 4)));
        assertFalse(onlyImage.text()); assertEquals(1, onlyImage.images());
        assertFalse(LibrarySummary.of(described("", "", "", text("  \n"), image(4, 4))).text());
        assertNull("nothing real to summarize", LibrarySummary.of(described("s", "a", "d", text("   "))));
    }
    @Test public void invalidDescriptionsHaveNoSummary() {
        assertNull(LibrarySummary.of(null));
        assertNull(LibrarySummary.of(new SelectedPostCodec.Description("", "", "", List.of())));
        final var many = new ArrayList<SelectedPostCodec.PreviewRecord>();
        for (int i = 0; i < 65; i++) many.add(image(1, 1));
        assertNull("beyond the 64 record package bound", LibrarySummary.of(new SelectedPostCodec.Description("", "", "", many)));
        assertThrows(IllegalArgumentException.class, () -> new LibrarySummary.Summary(false, 0));
        assertThrows(IllegalArgumentException.class, () -> new LibrarySummary.Summary(true, 65));
        assertThrows(IllegalArgumentException.class, () -> new LibrarySummary.Summary(true, -1));
    }

    @Test public void labelsBindToTheExactItemIdentity() throws Exception {
        final var item = post(7, 100, 1);
        final var known = Map.of(7L, new LibrarySummary.Entry(item, new LibrarySummary.Summary(true, 2)));
        assertEquals(new LibrarySummary.Summary(true, 2), LibrarySummary.summary(LibrarySummary.reconcile(List.of(item), known, Map.of()), item));
        for (final var changed : List.of(post(7, 101, 1), post(7, 100, 2), post(8, 100, 1))) {
            final var rows = LibrarySummary.reconcile(List.of(changed), known, Map.of());
            assertNull("a different generation/length/digest/id is unknown, never stale", LibrarySummary.summary(rows, changed));
        }
        final var raw = new OwnedLibraryClient.Item(7, OwnedLibraryClient.Kind.RAW_PAGE, 100, item.digest());
        assertNull("Raw rows never take a post label", LibrarySummary.summary(LibrarySummary.reconcile(List.of(raw), known, Map.of()), raw));
    }
    @Test public void observedWinsAndDeletedItemsAreDropped() throws Exception {
        final var item = post(3, 50, 3);
        final var gone = post(4, 60, 4);
        final var known = Map.of(3L, new LibrarySummary.Entry(item, new LibrarySummary.Summary(true, 0)), 4L, new LibrarySummary.Entry(gone, new LibrarySummary.Summary(true, 1)));
        final var observed = Map.of(3L, new LibrarySummary.Entry(item, new LibrarySummary.Summary(true, 5)));
        final var rows = LibrarySummary.reconcile(List.of(item), known, observed);
        assertEquals(1, rows.size());
        assertEquals(5, LibrarySummary.summary(rows, item).images());
    }
    @Test public void legacyItemsWithoutAnObservationStayUnknown() throws Exception {
        final var rows = LibrarySummary.reconcile(List.of(post(1, 10, 1), post(2, 20, 2)), Map.of(), Map.of());
        assertTrue(rows.isEmpty());
        assertNull(LibrarySummary.summary(rows, post(1, 10, 1)));
    }
    @Test public void listBoundIsEnforced() {
        final var many = new ArrayList<OwnedLibraryClient.Item>();
        for (int i = 1; i <= 129; i++) many.add(post(i, 10, 1));
        assertThrows(java.io.IOException.class, () -> LibrarySummary.reconcile(many, Map.of(), Map.of()));
    }

    @Test public void labelFileRoundTripsAtomically() throws Exception {
        final File dir = Files.createTempDirectory("library-summary").toFile(), file = new File(dir, "library-summary-v1");
        final var a = post(7, 100, 1); final var b = post(12, 200, 2);
        final var entries = LibrarySummary.reconcile(List.of(a, b), Map.of(), Map.of(7L, new LibrarySummary.Entry(a, new LibrarySummary.Summary(true, 2)), 12L, new LibrarySummary.Entry(b, new LibrarySummary.Summary(false, 3))));
        LibrarySummary.save(file, entries);
        assertFalse("no temporary file is left", new File(dir, "library-summary-v1.tmp").exists());
        final var loaded = LibrarySummary.load(file);
        assertTrue(LibrarySummary.sameLabels(entries, loaded));
        assertEquals(new LibrarySummary.Summary(false, 3), LibrarySummary.summary(loaded, b));
        LibrarySummary.save(file, Map.of());
        assertTrue("replacing keeps a valid file", LibrarySummary.load(file).isEmpty());
    }
    @Test public void missingOrMalformedLabelFilesAreSimplyNoLabels() throws Exception {
        final File dir = Files.createTempDirectory("library-summary").toFile(), file = new File(dir, "library-summary-v1");
        assertTrue("no file (legacy library)", LibrarySummary.load(file).isEmpty());
        final var a = post(7, 100, 1);
        LibrarySummary.save(file, Map.of(7L, new LibrarySummary.Entry(a, new LibrarySummary.Summary(true, 2))));
        final byte[] good = Files.readAllBytes(file.toPath());
        assertEquals(1, LibrarySummary.load(file).size());
        final List<byte[]> bad = new ArrayList<>();
        bad.add(new byte[0]); bad.add(java.util.Arrays.copyOf(good, good.length - 1)); // truncated
        bad.add(java.util.Arrays.copyOf(good, good.length + 1)); // trailing byte
        final byte[] magic = good.clone(); magic[0] ^= 1; bad.add(magic);
        final byte[] version = good.clone(); version[7] = 9; bad.add(version);
        final byte[] count = good.clone(); count[11] = 2; bad.add(count); // claims two entries
        final byte[] flag = good.clone(); flag[good.length - 2] = 2; bad.add(flag); // text flag outside 0/1
        final byte[] images = good.clone(); images[good.length - 1] = 65; bad.add(images); // beyond bound
        final byte[] empty = good.clone(); empty[good.length - 2] = 0; empty[good.length - 1] = 0; bad.add(empty); // neither text nor image
        final byte[] id = good.clone(); id[12] = (byte) 0x80; bad.add(id); // negative id
        for (final byte[] bytes : bad) {
            Files.write(file.toPath(), bytes);
            assertTrue("malformed label file is ignored", LibrarySummary.load(file).isEmpty());
        }
        Files.write(file.toPath(), new byte[2000]); // over the file bound
        assertTrue(LibrarySummary.load(file).isEmpty());
    }
}
