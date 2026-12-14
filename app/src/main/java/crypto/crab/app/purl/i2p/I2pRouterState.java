package crypto.crab.app.purl.i2p;

import net.i2p.crypto.EncType;
import net.i2p.crypto.SigType;
import net.i2p.data.Base64;
import net.i2p.data.PrivateKey;
import net.i2p.data.SigningPrivateKey;
import net.i2p.data.router.RouterIdentity;
import net.i2p.data.router.RouterInfo;
import net.i2p.data.router.RouterPrivateKeyFile;
import net.i2p.router.Router;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Properties;
import java.util.UUID;

/** Strict owned authority with read-only known clean-cache admission, not cache recovery. Every refusal leaves existing bytes untouched.
 * The caller must first establish native confinement and the exact retired-writer handoff.
 */
final class I2pRouterState {
    interface Writer {
        Path root();
        boolean fresh();
        void requireCurrent() throws IOException;
    }
    final Path root;
    final boolean initializing;
    private final Object rootKey;
    private final String intent;
    private final byte[] enrolledHash;
    private java.util.Map<String, java.util.List<Object>> pendingInitialAuthority;
    private I2pRouterState(Path root, boolean initializing, String intent, byte[] hash) throws IOException {
        this.root = root; this.initializing = initializing; this.intent = intent; this.enrolledHash = hash;
        rootKey = attrs(root).fileKey(); if (rootKey == null) throw new IOException("Root identity unavailable");
    }
    /** Called only after all named RUN gates. No implicit initialization of partial existing state. */
    static I2pRouterState admit(Path base, boolean explicitFirstIdentity) throws IOException {
        return admit(base, explicitFirstIdentity, null);
    }
    /** Production entry: provenance has committed before any initial authority/configuration write. */
    static I2pRouterState admitOwned(Path base, Writer writer) throws IOException {
        if (writer == null) throw new IOException("Current writer lease required");
        writer.requireCurrent();
        if (!base.resolve("i2p-router-v1").equals(writer.root())) throw new IOException("Writer root mismatch");
        return admit(base, writer.fresh(), writer);
    }
    private static I2pRouterState admit(Path base, boolean explicitFirstIdentity, Writer writer) throws IOException {
        requireDirectory(base); final Path root = base.resolve("i2p-router-v1");
        if ((writer != null && writer.fresh()) || !Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
            if (!explicitFirstIdentity) throw new IOException("First router identity needs explicit Start");
            if (writer == null) Files.createDirectory(root); // Unowned test fixture entry only.
            else {
                writer.requireCurrent();
                final var names = new java.util.HashSet<String>();
                try (final var entries = Files.newDirectoryStream(root)) {
                    for (final var entry : entries) names.add(entry.getFileName().toString());
                }
                if (!names.equals(java.util.Set.of("writer-v1"))) throw new IOException("Initial writer root not empty");
            }
            String intent = UUID.randomUUID().toString().replace("-", "");
            writeNew(root.resolve("enrollment.intent"), (intent + "\n").getBytes(StandardCharsets.US_ASCII));
            forceDirectory(root);
            writeNew(root.resolve("router.config"), I2pRouterPolicy.initialConfig());
            writeNew(root.resolve("clients.config"), new byte[0]); writeNew(root.resolve("hosts.txt"), new byte[0]);
            Files.createDirectory(root.resolve("tmp"));
            return new I2pRouterState(root, true, intent, null);
        }
        requireDirectory(root);
        String intent = intent(root); byte[] hash = record(root, intent);
        final var state = new I2pRouterState(root, false, intent, hash);
        state.validateAuthority(); return state;
    }
    static String intent(Path root) throws IOException {
        String value = new String(read(root.resolve("enrollment.intent"), 33), StandardCharsets.US_ASCII);
        if (!value.matches("[a-f0-9]{32}\\n")) throw new IOException("Corrupt enrollment intent");
        return value.substring(0, 32);
    }
    static byte[] record(Path root, String intent) throws IOException {
        if (!Files.exists(root.resolve("enrollment-v1"), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Interrupted initial authority; preserve existing identity");
        final var lines = new String(read(root.resolve("enrollment-v1"), 256), StandardCharsets.US_ASCII).split("\n", -1);
        if (lines.length != 5 || !"PURL-I2P-STATE-1".equals(lines[0]) || !intent.equals(lines[1])
                || !digest(I2pRouterPolicy.initialConfig()).equals(lines[2]) || !lines[4].isEmpty())
            throw new IOException("Corrupt or unsupported enrollment");
        byte[] hash = Base64.decode(lines[3]);
        if (hash == null || hash.length != 32 || !Base64.encode(hash).equals(lines[3]))
            throw new IOException("Corrupt enrollment identity");
        return hash;
    }
    void requireRoot() throws IOException {
        requireDirectory(root); if (!rootKey.equals(attrs(root).fileKey())) throw new IOException("Router root replaced");
    }
    Properties config() throws IOException {
        requireRoot();
        if (Files.exists(root.resolve("router.config.tmp"), LinkOption.NOFOLLOW_LINKS)
                || Files.exists(root.resolve("enrollment-v1.new"), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Interrupted or ambiguous authority write");
        return I2pRouterPolicy.parse(read(root.resolve("router.config"), I2pRouterPolicy.MAX_CONFIG));
    }
    private static final class Keys {
        final RouterIdentity routerIdentity;
        final PrivateKey privateKey;
        final SigningPrivateKey signingPrivateKey;
        private Keys(RouterIdentity identity, PrivateKey encryption, SigningPrivateKey signing) {
            routerIdentity = identity; privateKey = encryption; signingPrivateKey = signing;
        }
    }
    /** Existing-file parsing only. A legacy alternate filename is always ambiguous. */
    private Keys keys() throws IOException {
        requireRoot();
        if (Files.exists(root.resolve("router.keys"), LinkOption.NOFOLLOW_LINKS)) throw new IOException("Legacy/ambiguous identity");
        byte[] bytes = read(root.resolve("router.keys.dat"), 1024);
        try {
            final var file = new RouterPrivateKeyFile(root.resolve("router.keys.dat").toFile());
            final var identity = file.getRouterIdentity(); // Populates cached key fields; never createIfAbsent/open/write.
            if (!file.validateKeyPairs()) throw new IOException("Conflicting private/public key pairs");
            final var keys = new Keys(identity, file.getPrivKey(), file.getSigningPrivKey());
            if (keys.routerIdentity.getPublicKey().getType() != EncType.ECIES_X25519
                    || keys.routerIdentity.getSigningPublicKey().getType() != SigType.EdDSA_SHA512_Ed25519
                    || keys.privateKey.getType() != EncType.ECIES_X25519
                    || keys.signingPrivateKey.getType() != SigType.EdDSA_SHA512_Ed25519)
                throw new IOException("Identity type changed");
            final var canonical = new ByteArrayOutputStream(); keys.routerIdentity.writeBytes(canonical);
            keys.privateKey.writeBytes(canonical); keys.signingPrivateKey.writeBytes(canonical);
            if (!Arrays.equals(bytes, canonical.toByteArray()) || !Arrays.equals(bytes, read(root.resolve("router.keys.dat"), 1024)))
                throw new IOException("Noncanonical or changed private identity");
            return keys;
        } catch (net.i2p.data.DataFormatException | RuntimeException invalid) {
            throw new IOException("Corrupt private identity; recovery blocked", invalid);
        }
    }
    /** Display evidence only. Private key and signed descriptor validation stay in RUN. */
    static void requirePublicEnrollment(Path root) throws IOException {
        record(root, intent(root));
        requireFileShape(root.resolve("router.keys.dat"), 1024);
        requireFileShape(root.resolve("router.info"), 8192);
        requireFileShape(root.resolve("router.config"), I2pRouterPolicy.MAX_CONFIG);
        for (String name : new String[]{"router.keys", "router.config.tmp", "enrollment-v1.new"})
            if (!Files.notExists(root.resolve(name), LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Ambiguous enrollment");
    }

    private static void requireFileShape(Path path, int bound) throws IOException {
        final var file = attrs(path);
        if (!file.isRegularFile() || file.size() <= 0 || file.size() > bound
                || !(Files.getAttribute(path, "unix:nlink", LinkOption.NOFOLLOW_LINKS) instanceof Number links)
                || links.longValue() != 1) throw new IOException("Incomplete enrollment");
    }

    private RouterInfo descriptor(Keys keys) throws IOException {
        byte[] bytes = read(root.resolve("router.info"), 8192);
        try {
            final var input = new ByteArrayInputStream(bytes); final var info = new RouterInfo(); info.readBytes(input);
            if (input.available() != 0 || !info.isValid() || !info.getIdentity().equals(keys.routerIdentity)
                    || info.getPublished() <= 0 || info.getNetworkId() != 2 || info.getOption("family") != null)
                throw new IOException("Corrupt or conflicting signed descriptor");
            // Old signed descriptor refresh uses the selected same-key upstream path only after
            // old-writer/cache-recovery gates; malformed/missing descriptors never enter Router.
            return info;
        } catch (net.i2p.data.DataFormatException | RuntimeException invalid) {
            throw new IOException("Corrupt signed descriptor; recovery blocked", invalid);
        }
    }
    void validateAuthority() throws IOException {
        final var config = config(); final var keys = keys(); descriptor(keys);
        if (enrolledHash != null && !MessageDigest.isEqual(enrolledHash, keys.routerIdentity.calculateHash().getData()))
            throw new IOException("Known router identity changed");
        for (final var key : new String[]{"router.firstVersion", "router.firstInstalled", "router.updateLastInstalled",
                "router.previousVersion", "router.inboundPool.randomKey", "router.outboundPool.randomKey",
                "i2np.ntcp.port", "i2np.ntcp2.sp", "i2np.ntcp2.iv"})
            if (!config.containsKey(key)) throw new IOException("Partial persistent configuration");
        final var backups = java.util.Set.of("privateEncryption.key", "publicEncryption.key", "privateSigning.key", "publicSigning.key");
        final var seen = new java.util.HashSet<String>(); requireDirectory(root.resolve("keyBackup"));
        try (final var entries = Files.newDirectoryStream(root.resolve("keyBackup"))) {
            for (final var entry : entries) seen.add(entry.getFileName().toString());
        }
        if (!seen.equals(backups)) throw new IOException("Unknown or incomplete key backup shape");
        backup("privateEncryption.key", keys.privateKey.getData()); backup("publicEncryption.key", keys.routerIdentity.getPublicKey().getData());
        backup("privateSigning.key", keys.signingPrivateKey.getData()); backup("publicSigning.key", keys.routerIdentity.getSigningPublicKey().getData());
        // Read-only cache shapes below do not prove writer confinement or interrupted recovery.
        // Unknown top-level state is refused; no recursive delete/recovery is authorized here.
        final var allowed = java.util.Set.of("enrollment.intent", "enrollment-v1", "router.config", "router.keys.dat",
                "router.info", "keyBackup", "clients.config", "hosts.txt", "certificates", "tmp", "netDb", "peerProfiles",
                "logs", "eventlog.txt", "prngseed.rnd", "writer-v1");
        try (final var entries = Files.newDirectoryStream(root)) {
            for (final var p : entries) if (!allowed.contains(p.getFileName().toString()) || attrs(p).isSymbolicLink())
                throw new IOException("Unsafe or unknown router state; recovery blocked");
        }
        I2pNetDbState.validate(root.resolve("netDb"));
        I2pWorkingCacheState.validate(root);
        if (read(root.resolve("clients.config"), 1).length != 0 || read(root.resolve("hosts.txt"), 1).length != 0)
            throw new IOException("Auxiliary client/naming authority refused");
    }
    private void backup(String name, byte[] expected) throws IOException {
        requireDirectory(root.resolve("keyBackup"));
        if (!MessageDigest.isEqual(read(root.resolve("keyBackup").resolve(name), 64), expected))
            throw new IOException("Conflicting or partial backup; preserve authority");
    }
    /** Initial publication only, called under the existing router-info and KeyManager locks.
     * Identity/backups precede NTCP construction in pinned startup. A complete bounded snapshot
     * must repeat on the next poll before the unchanged full authority validator is invoked.
     * This is observed stability, not an atomic filesystem snapshot or interrupted-write recovery.
     */
    boolean validateInitialAuthorityWhenReady() throws IOException {
        if (!initializing) throw new IOException("Initial completion check requires initial ownership");
        requireRoot();
        if (Files.exists(root.resolve("router.config.tmp"), LinkOption.NOFOLLOW_LINKS)) {
            pendingInitialAuthority = null; return false;
        }
        final var config = config(); // Malformed present values remain immediate refusal.
        for (final var key : new String[]{"router.firstVersion", "router.firstInstalled", "router.updateLastInstalled",
                "router.previousVersion", "router.inboundPool.randomKey", "router.outboundPool.randomKey",
                "i2np.ntcp.port", "i2np.ntcp2.sp", "i2np.ntcp2.iv"}) {
            if (!config.containsKey(key)) { pendingInitialAuthority = null; return false; }
        }
        final var bounds = java.util.Map.of("router.config", I2pRouterPolicy.MAX_CONFIG,
                "router.keys.dat", 1024, "router.info", 8192,
                "keyBackup/privateEncryption.key", 64, "keyBackup/publicEncryption.key", 64,
                "keyBackup/privateSigning.key", 64, "keyBackup/publicSigning.key", 64);
        for (final var name : bounds.keySet()) {
            if (!Files.exists(root.resolve(name), LinkOption.NOFOLLOW_LINKS)) {
                pendingInitialAuthority = null; return false;
            }
        }
        final var snapshot = new java.util.HashMap<String, java.util.List<Object>>();
        for (final var entry : bounds.entrySet()) {
            final var path = root.resolve(entry.getKey());
            final byte[] bytes = read(path, entry.getValue()); // All original no-alias/read bounds apply.
            final var metadata = attrs(path);
            snapshot.put(entry.getKey(), java.util.List.of(metadata.fileKey(), metadata.size(),
                    metadata.lastModifiedTime(), digest(bytes)));
        }
        final boolean stable = snapshot.equals(pendingInitialAuthority);
        pendingInitialAuthority = snapshot;
        if (!stable) return false;
        validateAuthority(); // No exception is converted into pending or success.
        return true;
    }
    /** Upstream lock covers completed initial descriptor/key writes; backup synchronization is
     * checked under its existing KeyManager monitor. This is not a durability or confinement proof.
     */
    boolean enrollIfComplete(Router router) throws IOException {
        if (!initializing) return true;
        synchronized (router.routerInfoFileLock) {
            synchronized (router.getContext().keyManager()) {
                if (router.getRouterIdentity() == null || !Files.exists(root.resolve("keyBackup/publicSigning.key"))) return false;
                if (!validateInitialAuthorityWhenReady()) return false;
                final var keys = keys();
                if (!router.getRouterIdentity().equals(keys.routerIdentity)) throw new IOException("Initial identity conflict");
                for (final var name : new String[]{"router.config", "router.keys.dat", "router.info"})
                    try (final var file = FileChannel.open(root.resolve(name), StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) { file.force(true); }
                final var bytes = ("PURL-I2P-STATE-1\n" + intent + "\n" + digest(I2pRouterPolicy.initialConfig()) + "\n"
                        + keys.routerIdentity.calculateHash().toBase64() + "\n").getBytes(StandardCharsets.US_ASCII);
                writeNew(root.resolve("enrollment-v1.new"), bytes);
                if (Files.exists(root.resolve("enrollment-v1"), LinkOption.NOFOLLOW_LINKS)) throw new IOException("Enrollment target unexpectedly present");
                Files.move(root.resolve("enrollment-v1.new"), root.resolve("enrollment-v1"), StandardCopyOption.ATOMIC_MOVE);
                forceDirectory(root); // Actual platform durability/interruption still require their named gate.
                return true;
            }
        }
    }
    static BasicFileAttributes attrs(Path path) throws IOException {
        return Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }
    static void requireDirectory(Path path) throws IOException {
        if (!path.toAbsolutePath().equals(path.toFile().getCanonicalFile().toPath()) || !attrs(path).isDirectory())
            throw new IOException("Owned directory unavailable or aliased");
    }
    static byte[] read(Path path, int bound) throws IOException {
        if (!path.toAbsolutePath().equals(path.toFile().getCanonicalFile().toPath())) throw new IOException("State alias");
        final var before = attrs(path);
        final Object links;
        try { links = Files.getAttribute(path, "unix:nlink", LinkOption.NOFOLLOW_LINKS); }
        catch (RuntimeException unsupported) { throw new IOException("Hard-link admission unsupported", unsupported); }
        if (!(links instanceof Number) || ((Number) links).longValue() != 1) throw new IOException("State hard-link alias");
        if (!before.isRegularFile() || before.fileKey() == null || before.size() > bound) throw new IOException("State shape/bound");
        byte[] bytes;
        try (final var input = Files.newInputStream(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            final var output = new ByteArrayOutputStream(); final byte[] buffer = new byte[Math.min(bound + 1, 4096)];
            int count; while ((count = input.read(buffer, 0, Math.min(buffer.length, bound + 1 - output.size()))) != -1) {
                if (count <= 0 || count > bound - output.size()) throw new IOException("State read bound");
                output.write(buffer, 0, count);
            }
            bytes = output.toByteArray();
        }
        final var after = attrs(path);
        if (!after.isRegularFile() || !before.fileKey().equals(after.fileKey()) || before.size() != bytes.length || after.size() != bytes.length
                || ((Number) Files.getAttribute(path, "unix:nlink", LinkOption.NOFOLLOW_LINKS)).longValue() != 1)
            throw new IOException("State changed while reading");
        return bytes;
    }
    private static void writeNew(Path path, byte[] bytes) throws IOException {
        try (final var file = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
            final var buffer = ByteBuffer.wrap(bytes); while (buffer.hasRemaining()) file.write(buffer); file.force(true);
        }
    }
    private static void forceDirectory(Path path) throws IOException {
        try (final var file = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) { file.force(true); }
    }
    static String digest(byte[] bytes) throws IOException {
        try {
            final var result = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) result.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
            return result.toString();
        }
        catch (java.security.NoSuchAlgorithmException unavailable) { throw new IOException("SHA256 unavailable", unavailable); }
    }
}
