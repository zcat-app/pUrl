package crypto.crab.app.purl.i2p;

import net.i2p.data.Base64;
import net.i2p.data.router.RouterInfo;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

/** Read-only supported netDb admission. Not a writer fence or permission to recover/reuse. */
final class I2pNetDbState {
    // Pinned PersistentDataStore's largest initial-load selection, not a disk quota.
    static final int MAX_ROUTERS = 4000;
    private static final String PREFIX = "routerInfo-", SUFFIX = ".dat";
    private I2pNetDbState() { }

    static void validate(Path root) throws IOException {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return;
        final var directories = new LinkedHashMap<Path, BasicFileAttributes>();
        final var files = new LinkedHashMap<Path, String>();
        final var hashes = new HashSet<String>();
        directory(root, directories);
        try (final var children = Files.newDirectoryStream(root)) {
            for (final var child : children) {
                final String name = child.getFileName().toString();
                if (name.length() == 2 && name.charAt(0) == 'r'
                        && Base64.ALPHABET_I2P.indexOf(name.charAt(1)) >= 0) {
                    directory(child, directories);
                    try (final var entries = Files.newDirectoryStream(child)) {
                        for (final var entry : entries) file(entry, name.charAt(1), files, hashes);
                    }
                } else file(child, null, files, hashes);
            }
        }
        // Inventory bounds are checked before cryptographic parsing, including malformed caches.
        final var fileKeys = new HashMap<Path, BasicFileAttributes>();
        for (final var entry : files.entrySet()) {
            final var path = entry.getKey();
            final var before = I2pRouterState.attrs(path);
            final byte[] bytes = I2pRouterState.read(path, RouterInfo.MAX_UNCOMPRESSED_SIZE);
            final var after = I2pRouterState.attrs(path);
            if (!before.fileKey().equals(after.fileKey())) throw new IOException("netDb file replaced");
            fileKeys.put(path, after);
            try {
                final var input = new ByteArrayInputStream(bytes);
                final var info = new RouterInfo(); info.readBytes(input, true);
                if (input.available() != 0 || info.getNetworkId() != 2 || info.getPublished() <= 0
                        || !entry.getValue().equals(info.getIdentity().calculateHash().toBase64()))
                    throw new IOException("Conflicting netDb descriptor");
            } catch (net.i2p.data.DataFormatException | RuntimeException invalid) {
                throw new IOException("Corrupt netDb descriptor; preserve cache", invalid);
            }
        }
        // No authority is granted by this check; retain fail-closed detection of observed changes.
        for (final var entry : directories.entrySet()) {
            I2pRouterState.requireDirectory(entry.getKey());
            final var after = I2pRouterState.attrs(entry.getKey());
            if (!entry.getValue().fileKey().equals(after.fileKey())
                    || !entry.getValue().lastModifiedTime().equals(after.lastModifiedTime()))
                throw new IOException("netDb directory changed");
        }
        for (final var entry : fileKeys.entrySet()) {
            final var after = I2pRouterState.attrs(entry.getKey());
            if (!after.isRegularFile() || !entry.getValue().fileKey().equals(after.fileKey())
                    || entry.getValue().size() != after.size()
                    || !entry.getValue().lastModifiedTime().equals(after.lastModifiedTime())
                    || ((Number) Files.getAttribute(entry.getKey(), "unix:nlink", LinkOption.NOFOLLOW_LINKS)).longValue() != 1)
                throw new IOException("netDb file changed");
        }
    }

    private static void directory(Path path, Map<Path, BasicFileAttributes> directories) throws IOException {
        I2pRouterState.requireDirectory(path);
        final var attributes = I2pRouterState.attrs(path);
        if (attributes.fileKey() == null || directories.put(path, attributes) != null || directories.size() > 65)
            throw new IOException("netDb directory bound/identity");
    }

    private static void file(Path path, Character shard, Map<Path, String> files,
                             HashSet<String> hashes) throws IOException {
        final String name = path.getFileName().toString();
        if (name.length() != PREFIX.length() + 44 + SUFFIX.length()
                || !name.startsWith(PREFIX) || !name.endsWith(SUFFIX))
            throw new IOException("Unknown netDb path");
        final String hash = name.substring(PREFIX.length(), name.length() - SUFFIX.length());
        final byte[] decoded = Base64.decode(hash);
        if (decoded == null || decoded.length != 32 || !Base64.encode(decoded).equals(hash)
                || shard != null && shard != hash.charAt(0)) throw new IOException("netDb hash/shard mismatch");
        if (!hashes.add(hash)) throw new IOException("Duplicate netDb identity");
        if (files.size() >= MAX_ROUTERS) throw new IOException("netDb entry bound");
        final var attributes = I2pRouterState.attrs(path);
        if (!attributes.isRegularFile() || attributes.fileKey() == null
                || attributes.size() > RouterInfo.MAX_UNCOMPRESSED_SIZE)
            throw new IOException("Unsafe netDb file shape/bound");
        files.put(path, hash);
    }
}
