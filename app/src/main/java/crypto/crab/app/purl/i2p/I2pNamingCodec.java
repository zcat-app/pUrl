package crypto.crab.app.purl.i2p;

import crypto.crab.app.purl.ui.web.I2pRoutePolicy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.TreeMap;

/** Naming-only canonical bounded record. Integrity is corruption detection, not authentication. */
public final class I2pNamingCodec {
    public static final int MAX_MAPPINGS = 1024;
    public static final int MAX_DESTINATION_BYTES = 8192;
    public static final int MAX_PROVENANCE_BYTES = 4096;
    private static final int MAX_NAME_BYTES = 253;
    private static final int MAGIC = 0x50324e4d; // P2NM
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 4 + 4 + 8 + 4;
    private static final int DIGEST_BYTES = 32;
    public static final int MAX_RECORD_BYTES = HEADER_BYTES + DIGEST_BYTES
            + MAX_MAPPINGS * (12 + MAX_NAME_BYTES + MAX_DESTINATION_BYTES + MAX_PROVENANCE_BYTES);

    private I2pNamingCodec() { }

    public static final class Entry {
        public final String name, destination, provenance, standardB32;
        public Entry(final String name, final String destination, final String provenance) throws IOException {
            utf8(name, MAX_NAME_BYTES);
            utf8(destination, MAX_DESTINATION_BYTES);
            utf8(provenance, MAX_PROVENANCE_BYTES);
            standardB32 = I2pRoutePolicy.validateMapping(name, destination);
            this.name = name;
            this.destination = destination;
            this.provenance = provenance;
        }
    }

    /** Immutable complete authority; creation is validation, never evidence of human acceptance. */
    public static final class Snapshot {
        public final long generation;
        public final List<Entry> entries;
        private Snapshot(final long generation, final List<Entry> entries) {
            this.generation = generation;
            this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        }
        public I2pRoutePolicy policy() {
            final var mappings = new LinkedHashMap<String, String>();
            for (final var entry : entries) mappings.put(entry.name, entry.destination);
            return new I2pRoutePolicy(generation, mappings);
        }
    }

    public static Snapshot snapshot(final long generation, final Collection<Entry> entries) throws IOException {
        if (generation < 1 || entries == null || entries.size() > MAX_MAPPINGS)
            throw new IOException("Invalid naming generation or count");
        final var sorted = new TreeMap<String, Entry>();
        int count = 0;
        for (final var entry : entries) {
            if (entry == null || ++count > MAX_MAPPINGS) throw new IOException("Invalid naming entry count");
            if (sorted.put(entry.name, entry) != null) throw new IOException("Duplicate naming entry");
        }
        return new Snapshot(generation, new ArrayList<>(sorted.values()));
    }

    public static byte[] encode(final Snapshot snapshot) throws IOException {
        if (snapshot == null) throw new IOException("Missing naming snapshot");
        final var bytes = new ByteArrayOutputStream();
        final var output = new DataOutputStream(bytes);
        output.writeInt(MAGIC);
        output.writeInt(VERSION);
        output.writeLong(snapshot.generation);
        output.writeInt(snapshot.entries.size());
        for (final var entry : snapshot.entries) {
            write(output, entry.name, MAX_NAME_BYTES);
            write(output, entry.destination, MAX_DESTINATION_BYTES);
            write(output, entry.provenance, MAX_PROVENANCE_BYTES);
        }
        output.flush();
        final var body = bytes.toByteArray();
        output.write(digest(body, body.length));
        output.flush();
        if (bytes.size() > MAX_RECORD_BYTES) throw new IOException("Naming record bound");
        return bytes.toByteArray();
    }

    public static Snapshot decode(final byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < HEADER_BYTES + DIGEST_BYTES || bytes.length > MAX_RECORD_BYTES)
            throw new IOException("Naming record bound");
        final int bodyLength = bytes.length - DIGEST_BYTES;
        final var supplied = new byte[DIGEST_BYTES];
        System.arraycopy(bytes, bodyLength, supplied, 0, supplied.length);
        if (!MessageDigest.isEqual(supplied, digest(bytes, bodyLength)))
            throw new IOException("Naming record integrity");
        final var input = new DataInputStream(new ByteArrayInputStream(bytes, 0, bodyLength));
        if (input.readInt() != MAGIC || input.readInt() != VERSION) throw new IOException("Unknown naming format");
        final long generation = input.readLong();
        final int count = input.readInt();
        if (generation < 1 || count < 0 || count > MAX_MAPPINGS) throw new IOException("Naming header bound");
        final var entries = new ArrayList<Entry>(count);
        String previous = null;
        for (int index = 0; index < count; index++) {
            final var name = read(input, MAX_NAME_BYTES);
            if (previous != null && previous.compareTo(name) >= 0) throw new IOException("Noncanonical naming order");
            final var destination = read(input, MAX_DESTINATION_BYTES);
            final var provenance = read(input, MAX_PROVENANCE_BYTES);
            entries.add(new Entry(name, destination, provenance));
            previous = name;
        }
        if (input.available() != 0) throw new IOException("Trailing naming data");
        return new Snapshot(generation, entries);
    }

    private static byte[] utf8(final String value, final int maximum) throws IOException {
        // UTF-8 cannot use fewer bytes than UTF-16 code units; reject large strings before encoding.
        if (value == null || value.length() > maximum) throw new IOException("Naming field bound");
        try {
            final var buffer = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(value));
            if (buffer.remaining() > maximum) throw new IOException("Naming field bound");
            final var bytes = new byte[buffer.remaining()]; buffer.get(bytes); return bytes;
        } catch (CharacterCodingException invalid) { throw new IOException("Invalid naming UTF-8", invalid); }
    }
    private static void write(final DataOutputStream output, final String value, final int maximum) throws IOException {
        final var bytes = utf8(value, maximum); output.writeInt(bytes.length); output.write(bytes);
    }
    private static String read(final DataInputStream input, final int maximum) throws IOException {
        final int count = input.readInt();
        if (count < 0 || count > maximum || count > input.available()) throw new IOException("Naming field bound");
        final var bytes = new byte[count]; input.readFully(bytes);
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException invalid) { throw new IOException("Invalid naming UTF-8", invalid); }
    }
    private static byte[] digest(final byte[] bytes, final int length) {
        try {
            final var digest = MessageDigest.getInstance("SHA-256"); digest.update(bytes, 0, length); return digest.digest();
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
