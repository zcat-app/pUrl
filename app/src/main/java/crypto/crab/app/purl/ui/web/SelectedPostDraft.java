package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.SelectedPostCodec;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Process-local selection from immutable saved bytes. Contains no Activity, provider or network.
 * This model does not grant raster, scanner, storage/publication or user confirmation authority.
 */
final class SelectedPostDraft {
    record Candidate(int sourceOrdinal, String text, String mime, int width, int height,
                     SelectedPostSource.Omission omission) {
        boolean image() { return mime != null && omission == null; }
    }
    record Selection(int sourceOrdinal, String text) {
        boolean image() { return text == null; }
    }
    /** Implemented only by the owning production raster adapter after its exact-byte/retirement gates.
     * A model implementation is not image sanitization evidence or a trusted scan issuer.
     */
    interface RasterDeriver {
        SelectedPostCodec.Record derive(int sourceOrdinal, String mime, byte[] exactSource) throws IOException;
    }
    static final class Decision {
        private final UUID id = UUID.randomUUID();
        private final long generation;
        private final byte[] bytes, digest;
        private Decision(long generation, byte[] bytes) {
            this.generation = generation; this.bytes = bytes.clone(); digest = sha256(bytes);
        }
        UUID id() { return id; }
        long generation() { return generation; }
        byte[] bytes() { return bytes.clone(); }
        byte[] digest() { return digest.clone(); }
        SelectedPostCodec.Envelope envelope() { return SelectedPostCodec.decode(bytes); }
    }
    record Content(UUID owner,long generation,List<Selection> records,String source,String author,String date) {
        Content {records=List.copyOf(records);}
    }
    interface SourceConsumer<T> {T use(String mime,int width,int height,byte[] borrowed) throws IOException;}
    private final UUID owner=UUID.randomUUID();
    private final SelectedPostSource.Quarantine saved;
    private final List<Candidate> candidates;
    private final ArrayList<Selection> selected = new ArrayList<>();
    private String source = "", author = "", date = "";
    private long generation = 1;
    private boolean closed;
    private Decision decision;

    SelectedPostDraft(SelectedPostSource.Quarantine saved) throws IOException {
        this(saved, () -> false);
    }

    SelectedPostDraft(SelectedPostSource.Quarantine saved, BooleanSupplier cancelled) throws IOException {
        if (saved == null || cancelled == null) throw new IllegalArgumentException("Missing saved source");
        this.saved = saved;
        final var entries = new ArrayList<Candidate>();
        final var inspected = new HashMap<Integer, int[]>();
        for (int i = 0; i < saved.entries().size(); i++) {
            if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
                throw new InterruptedIOException("Cancelled");
            final var entry = saved.entries().get(i);
            if (entry.text() != null) {
                entries.add(new Candidate(i, entry.text(), null, 0, 0, null));
            } else if (entry.part() != null && entry.omission() == null) {
                final var part = entry.part();
                if (part.width() > 0 && part.height() > 0) {
                    entries.add(new Candidate(i, null, part.mimeType(), part.width(), part.height(), null));
                } else if (part.inMemory()) {
                    if (!inspected.containsKey(part.ordinal())) {
                        final byte[] bytes = part.bytes();
                        try {
                            final var structure = SelectedPostRaster.inspectSource(bytes, part.mimeType(), cancelled);
                            inspected.put(part.ordinal(), new int[]{structure.width(), structure.height()});
                        } catch (SelectedPostRaster.Refused refused) {
                            inspected.put(part.ordinal(), null);
                        } finally { java.util.Arrays.fill(bytes, (byte) 0); }
                    }
                    final int[] dimensions = inspected.get(part.ordinal());
                    if (dimensions != null) entries.add(new Candidate(i, null, part.mimeType(), dimensions[0], dimensions[1], null));
                    else entries.add(new Candidate(i, null, null, 0, 0, SelectedPostSource.Omission.UNSUPPORTED));
                } else {
                    entries.add(new Candidate(i, null, null, 0, 0, SelectedPostSource.Omission.UNSUPPORTED));
                }
            } else entries.add(new Candidate(i, null, null, 0, 0, entry.omission()));
        }
        candidates = List.copyOf(entries);
    }
    List<Candidate> candidates() { return candidates; }
    synchronized List<Selection> selections() { current(); return List.copyOf(selected); }
    synchronized long generation() { current(); return generation; }
    synchronized int count() { current(); return selected.size(); }
    synchronized String source() { current(); return source; }
    synchronized String author() { current(); return author; }
    synchronized String date() { current(); return date; }
    synchronized Decision decision() { current(); return decision; }

    synchronized Content snapshot() {
        current();if(selected.isEmpty())throw new IllegalArgumentException("Nothing selected");
        return new Content(owner,generation,selected,source,author,date);
    }
    synchronized void requireContent(Content exact) {
        current();if(exact==null || !owner.equals(exact.owner()) || generation!=exact.generation())
            throw new IllegalStateException("Stale selected generation");
    }
    synchronized int sourceLength(Content exact, int ordinal) {
        requireContent(exact);
        final var chosen = exact.records().get(ordinal);
        if (!chosen.image()) throw new IllegalArgumentException("Not a selected image");
        return saved.entries().get(chosen.sourceOrdinal()).part().length();
    }
    /** Streams one selected image in authenticated <=32 KiB chunks without allocating an image-sized buffer. */
    void copySource(Content exact, int ordinal, SelectedPostSource.ByteSink sink, BooleanSupplier cancelled) throws IOException {
        final SelectedPostSource.Part part;
        synchronized (this) {
            requireContent(exact); final var chosen = exact.records().get(ordinal);
            if (!chosen.image() || sink == null) throw new IllegalArgumentException("Not a selected image");
            part = saved.entries().get(chosen.sourceOrdinal()).part();
        }
        saved.copyPart(part, sink, () -> cancelled.getAsBoolean() || !isContentCurrent(exact));
        synchronized (this) { requireContent(exact); }
    }
    /** One bounded source copy, borrowed synchronously and scrubbed before returning. */
    <T> T withSource(Content exact,int ordinal,SourceConsumer<T> consumer) throws IOException {
        final Candidate candidate;final SelectedPostSource.Part part;
        synchronized(this) {
            requireContent(exact);final var chosen=exact.records().get(ordinal);
            if(!chosen.image() || consumer==null)throw new IllegalArgumentException("Not a selected image");
            candidate=candidate(chosen.sourceOrdinal());
            part=saved.entries().get(candidate.sourceOrdinal()).part();
        }
        final byte[] bytes=saved.readPartBytes(part,()->!isContentCurrent(exact));
        try {
            final T result=consumer.use(candidate.mime(),candidate.width(),candidate.height(),bytes);
            synchronized(this){requireContent(exact);}return result;
        } finally {java.util.Arrays.fill(bytes,(byte)0);}
    }
    /** Explicit Re-edit on the same retained immutable saved identity only. The UI owner
     * verifies that identity first; this never restores a provider or process-loss receipt. */
    synchronized void restore(Content retained) {
        current();if(!selected.isEmpty() || retained==null)throw new IllegalStateException("Draft already selected");
        for(final var record:retained.records()) {
            if(record.image())addImage(record.sourceOrdinal());
            else {
                if(candidate(record.sourceOrdinal()).text()==null)throw new IllegalArgumentException("Changed saved candidate");
                add(new Selection(record.sourceOrdinal(),normalize(record.text())));
            }
        }
        metadata(retained.source(),retained.author(),retained.date());
    }

    synchronized void addText(int candidate, int start, int end) {
        current(); final var text = candidate(candidate).text();
        if (text == null || start < 0 || end <= start || end > text.length()
                || splitsSurrogate(text, start) || splitsSurrogate(text, end))
            throw new IllegalArgumentException("Invalid text range");
        add(new Selection(candidate, normalize(text.substring(start, end))));
    }
    synchronized void addImage(int candidate) {
        current(); if (!candidate(candidate).image()) throw new IllegalArgumentException("Unavailable saved image");
        for (final var entry : selected)
            if (entry.image() && entry.sourceOrdinal() == candidate) throw new IllegalArgumentException("Image already selected");
        int images = 0; long pixels = 0;
        for (final var entry : selected) if (entry.image()) {
            final var item = candidate(entry.sourceOrdinal()); images++; pixels += (long) item.width() * item.height();
        }
        final var item = candidate(candidate);
        if (images >= SelectedPostCodec.MAX_IMAGES
                || pixels + (long) item.width() * item.height() > SelectedPostCodec.MAX_TOTAL_IMAGE_PIXELS)
            throw new IllegalArgumentException("Image selection limit");
        add(new Selection(candidate, null));
    }
    synchronized void editText(int index, String text) {
        current(); final var old = selected.get(index);
        if (old.image()) throw new IllegalArgumentException("Image is not editable text");
        changed(); // Even a temporarily invalid edit retires the old preview.
        final var next = new Selection(old.sourceOrdinal(), normalize(text));
        validateText(next.text(), index); selected.set(index, next);
    }
    synchronized void remove(int index) {
        current(); selected.get(index); changed(); selected.remove(index);
    }
    synchronized void move(int from, int to) {
        current(); selected.get(from); selected.get(to);
        if (from == to) return;
        changed(); selected.add(to, selected.remove(from));
    }
    synchronized void metadata(String source, String author, String date) {
        current();changed();
        final var s = normalize(source); final var a = normalize(author); final var d = normalize(date);
        // Reuse the receiver's exact URL/UTF-8/length contract, without navigation or DNS.
        SelectedPostCodec.create(s, a, d, List.of(SelectedPostCodec.text("validation")));
        this.source = s; this.author = a; this.date = d;
    }
    /** Freeze outside the lock: concurrent edit/cancel must be able to invalidate the result.
     * The owning coordinator reserves all derivative/final budgets before calling this method.
     */
    Decision freeze(RasterDeriver deriver) throws IOException {
        final List<Selection> records; final String s, a, d; final long expected;
        synchronized (this) {
            current(); if (selected.isEmpty()) throw new IllegalArgumentException("Nothing selected");
            if (decision != null) return decision;
            records = List.copyOf(selected); s = source; a = author; d = date; expected = generation;
        }
        final var encoded = new ArrayList<SelectedPostCodec.Record>();
        for (final var selection : records) {
            checkGeneration(expected);
            if (!selection.image()) encoded.add(SelectedPostCodec.text(selection.text()));
            else {
                if (deriver == null) throw new IOException("Raster adapter unavailable");
                final var entry = saved.entries().get(selection.sourceOrdinal());
                final byte[] bytes = saved.readPartBytes(entry.part(), () -> !isGenerationCurrent(expected));
                try {
                    final var pixels = deriver.derive(selection.sourceOrdinal(), entry.part().mimeType(), bytes);
                    final var candidate = candidate(selection.sourceOrdinal());
                    if (pixels == null || pixels.isText() || pixels.getWidth() != candidate.width() || pixels.getHeight() != candidate.height())
                        throw new IOException("Different raster result");
                    encoded.add(pixels);
                } finally { java.util.Arrays.fill(bytes, (byte) 0); }
            }
        }
        final var frozen = new Decision(expected, SelectedPostCodec.create(s, a, d, encoded).getWireBytes());
        synchronized (this) {
            checkGeneration(expected);
            if (decision == null) decision = frozen;
            return decision;
        }
    }
    synchronized void requireDecision(Decision exact) {
        current(); if (exact == null || exact != decision || exact.generation != generation)
            throw new IllegalStateException("Stale final decision");
        if (!MessageDigest.isEqual(exact.digest, sha256(exact.bytes))) throw new IllegalStateException("Final bytes changed");
    }
    synchronized void edited() {current();changed();}
    synchronized void close() { if (!closed) { changed(); closed = true; selected.clear(); } }
    private synchronized void checkGeneration(long expected) {
        current(); if (expected != generation) throw new IllegalStateException("Draft changed during derivation");
    }
    private synchronized boolean isContentCurrent(Content exact) {
        return !closed && exact != null && owner.equals(exact.owner()) && generation == exact.generation();
    }
    private synchronized boolean isGenerationCurrent(long expected) {
        return !closed && expected == generation;
    }
    private void add(Selection selection) {
        if (selected.size() >= SelectedPostCodec.MAX_RECORDS) throw new IllegalArgumentException("Record limit");
        if (!selection.image()) validateText(selection.text(), -1);
        changed(); selected.add(selection);
    }
    private void validateText(String text, int replace) {
        SelectedPostCodec.text(text);
        int bytes = text.getBytes(StandardCharsets.UTF_8).length;
        for (int i = 0; i < selected.size(); i++)
            if (i != replace && !selected.get(i).image()) bytes += selected.get(i).text().getBytes(StandardCharsets.UTF_8).length;
        if (bytes > SelectedPostCodec.MAX_TOTAL_TEXT_BYTES) throw new IllegalArgumentException("Aggregate text limit");
    }
    private Candidate candidate(int ordinal) {
        if (ordinal < 0 || ordinal >= candidates.size()) throw new IllegalArgumentException("Unknown candidate");
        return candidates.get(ordinal);
    }
    private void current() { if (closed) throw new IllegalStateException("Draft closed"); }
    private void changed() {
        if (generation == Long.MAX_VALUE) throw new IllegalStateException("Draft generation exhausted");
        generation++; decision = null;
    }
    private static boolean splitsSurrogate(String s, int offset) {
        return offset > 0 && offset < s.length() && Character.isHighSurrogate(s.charAt(offset - 1))
                && Character.isLowSurrogate(s.charAt(offset));
    }
    private static String normalize(String value) { return SelectedPostCodec.normalizeSenderText(value).getText(); }
    private static byte[] sha256(byte[] bytes) {
        try { return MessageDigest.getInstance("SHA-256").digest(bytes); }
        catch (NoSuchAlgorithmException unavailable) { throw new IllegalStateException(unavailable); }
    }
}
