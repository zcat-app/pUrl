package crypto.crab.app.purl.i2p;

import net.i2p.data.Base64;
import net.i2p.data.DataHelper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Properties;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Read-only admission of pinned 2.13 clean-restart caches. No recovery/deletion/writer authority. */
final class I2pWorkingCacheState {
    // Conservative admission bounds, not upstream disk quotas. Overflow preserves all state.
    static final int MAX_TEMP_DIRECTORIES = 64, MAX_PROFILES = 4000, MAX_PROFILE_BYTES = 64 * 1024;
    static final long MAX_PROFILE_TOTAL = 32L * 1024 * 1024, MAX_LOG_BYTES = 32L * 1024 * 1024;
    private static final String PROFILE_PREFIX = "profile-", PROFILE_SUFFIX = ".txt.gz";
    private I2pWorkingCacheState() { }

    static void validate(Path root) throws IOException {
        final var directories = new HashMap<Path, BasicFileAttributes>();
        final var files = new HashMap<Path, BasicFileAttributes>();
        temporary(root.resolve("tmp"), directories);
        profiles(root.resolve("peerProfiles"), directories, files);
        logs(root.resolve("logs"), directories, files);
        // Old-generation retirement is a separate mandatory gate. Detect observed concurrent change,
        // without claiming a pathname snapshot is an FD fence or an atomic filesystem transaction.
        for (final var entry : directories.entrySet()) {
            I2pRouterState.requireDirectory(entry.getKey());
            unchanged(entry.getValue(), I2pRouterState.attrs(entry.getKey()));
        }
        for (final var entry : files.entrySet()) {
            final var after = regular(entry.getKey(), entry.getValue().size());
            unchanged(entry.getValue(), after);
        }
    }
    private static boolean directory(Path path, HashMap<Path, BasicFileAttributes> seen) throws IOException {
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return false;
        I2pRouterState.requireDirectory(path);
        final var attributes = I2pRouterState.attrs(path);
        if (attributes.fileKey() == null) throw new IOException("Working-cache directory identity unavailable");
        seen.put(path, attributes); return true;
    }
    private static void unchanged(BasicFileAttributes before, BasicFileAttributes after) throws IOException {
        if (!before.fileKey().equals(after.fileKey()) || before.size() != after.size()
                || !before.lastModifiedTime().equals(after.lastModifiedTime()))
            throw new IOException("Working cache changed during admission");
    }
    private static BasicFileAttributes regular(Path path, long bound) throws IOException {
        if (!path.toAbsolutePath().equals(path.toFile().getCanonicalFile().toPath())) throw new IOException("Working-cache alias");
        final var attributes = I2pRouterState.attrs(path);
        final Object links;
        try { links = Files.getAttribute(path, "unix:nlink", LinkOption.NOFOLLOW_LINKS); }
        catch (RuntimeException unsupported) { throw new IOException("Working-cache link admission unsupported", unsupported); }
        if (!attributes.isRegularFile() || attributes.fileKey() == null || attributes.size() > bound
                || !(links instanceof Number) || ((Number) links).longValue() != 1)
            throw new IOException("Working-cache file shape/bound/alias");
        return attributes;
    }
    private static void temporary(Path path, HashMap<Path, BasicFileAttributes> directories) throws IOException {
        if (!directory(path, directories)) return;
        int count = 0;
        try (final var entries = Files.newDirectoryStream(path)) {
            for (final var entry : entries) {
                final var name = entry.getFileName().toString();
                if (++count > MAX_TEMP_DIRECTORIES || name.length() != 16 || !name.startsWith("i2p-") || !name.endsWith(".tmp"))
                    throw new IOException("Unknown or excessive temporary cache");
                for (int i = 4; i < 12; i++) if (Base64.ALPHABET_I2P.indexOf(name.charAt(i)) < 0)
                    throw new IOException("Unknown temporary cache name");
                if (!directory(entry, directories)) throw new IOException("Temporary cache disappeared");
                try (final var children = Files.newDirectoryStream(entry)) {
                    if (children.iterator().hasNext()) throw new IOException("Interrupted temporary cache; preserve for recovery");
                }
            }
        }
    }
    private static void profiles(Path path, HashMap<Path, BasicFileAttributes> directories,
                                 HashMap<Path, BasicFileAttributes> files) throws IOException {
        if (!directory(path, directories)) return;
        final var hashes = new HashSet<String>(); long compressed = 0, decoded = 0;
        try (final var shards = Files.newDirectoryStream(path)) {
            for (final var shard : shards) {
                final var shardName = shard.getFileName().toString();
                if (shardName.length() != 2 || shardName.charAt(0) != 'p' || Base64.ALPHABET_I2P.indexOf(shardName.charAt(1)) < 0)
                    throw new IOException("Unknown profile shard");
                if (!directory(shard, directories)) throw new IOException("Profile shard disappeared");
                try (final var entries = Files.newDirectoryStream(shard)) {
                    for (final var entry : entries) {
                        final var name = entry.getFileName().toString();
                        if (name.length() != PROFILE_PREFIX.length() + 44 + PROFILE_SUFFIX.length()
                                || !name.startsWith(PROFILE_PREFIX) || !name.endsWith(PROFILE_SUFFIX))
                            throw new IOException("Unknown or legacy profile cache");
                        final String hash = name.substring(PROFILE_PREFIX.length(), name.length() - PROFILE_SUFFIX.length());
                        final byte[] hashBytes = Base64.decode(hash);
                        if (hashBytes == null || hashBytes.length != 32 || !Base64.encode(hashBytes).equals(hash)
                                || hash.charAt(0) != shardName.charAt(1) || !hashes.add(hash) || hashes.size() > MAX_PROFILES)
                            throw new IOException("Profile hash/shard/count mismatch");
                        final var before = regular(entry, MAX_PROFILE_BYTES); files.put(entry, before);
                        compressed += before.size();
                        if (compressed > MAX_PROFILE_TOTAL) throw new IOException("Profile compressed aggregate bound");
                        final byte[] bytes = I2pRouterState.read(entry, MAX_PROFILE_BYTES);
                        final byte[] plain = singleMember(bytes, MAX_PROFILE_TOTAL - decoded);
                        decoded += plain.length;
                        // Pinned reader accepts non-authoritative profile properties; these are never
                        // merged into router configuration, identity, naming or filesystem policy.
                        try { DataHelper.loadProps(new Properties(), new ByteArrayInputStream(plain)); }
                        catch (RuntimeException malformed) { throw new IOException("Malformed profile cache", malformed); }
                    }
                }
            }
        }
    }
    /** Exact one-member envelope of the pinned GZIPOutputStream writer, including consumed input.
     * GZIPInputStream EOF can ignore trailing garbage/a partial next header, so it is insufficient here.
     */
    private static byte[] singleMember(byte[] bytes, long aggregateRemaining) throws IOException {
        if (bytes.length < 18 || (bytes[0] & 255) != 0x1f || (bytes[1] & 255) != 0x8b
                || (bytes[2] & 255) != 8 || bytes[3] != 0)
            throw new IOException("Unsupported profile gzip header");
        // The selected writer has no optional fields. MTIME/XFL/OS are metadata, never authority.
        final var inflater = new Inflater(true); final var crc = new CRC32();
        final var output = new ByteArrayOutputStream(); final byte[] buffer = new byte[1024];
        try {
            inflater.setInput(bytes, 10, bytes.length - 10);
            while (!inflater.finished()) {
                final int count = inflater.inflate(buffer);
                if (count > MAX_PROFILE_BYTES - output.size() || count > aggregateRemaining - output.size())
                    throw new IOException("Profile decoded bound");
                if (count > 0) { output.write(buffer, 0, count); crc.update(buffer, 0, count); }
                else if (!inflater.finished()) throw new IOException("Incomplete or stalled profile deflate stream");
                if (inflater.needsDictionary()) throw new IOException("Profile deflate dictionary refused");
            }
            final int trailer = bytes.length - inflater.getRemaining();
            if (bytes.length - trailer != 8) throw new IOException("Profile gzip trailing data or missing trailer");
            if (little32(bytes, trailer) != crc.getValue() || little32(bytes, trailer + 4) != output.size())
                throw new IOException("Profile gzip CRC or length mismatch");
            return output.toByteArray();
        } catch (DataFormatException | RuntimeException malformed) {
            throw new IOException("Malformed profile deflate stream", malformed);
        } finally { inflater.end(); }
    }
    private static long little32(byte[] bytes, int offset) {
        return (bytes[offset] & 255L) | ((bytes[offset + 1] & 255L) << 8)
                | ((bytes[offset + 2] & 255L) << 16) | ((bytes[offset + 3] & 255L) << 24);
    }

    private static void logs(Path path, HashMap<Path, BasicFileAttributes> directories,
                             HashMap<Path, BasicFileAttributes> files) throws IOException {
        if (!directory(path, directories)) return;
        try (final var entries = Files.newDirectoryStream(path)) {
            for (final var entry : entries) {
                final var name = entry.getFileName().toString();
                if (!name.equals("log-0.txt") && !name.equals("log-1.txt") && !name.equals("log-2.txt"))
                    throw new IOException("Unknown working log");
                files.put(entry, regular(entry, MAX_LOG_BYTES));
            }
        }
    }
}
