package crypto.crab.app.purl.i2p;

import net.i2p.data.Base64;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.TreeMap;
import java.util.zip.GZIPOutputStream;

import static org.junit.Assert.*;

/** Actual host filesystem/gzip admission and preservation. No router, network or Android FD proof. */
public class I2pWorkingCacheStateTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    private Path root() throws IOException { return temporary.newFolder().toPath(); }
    private static byte[] gzip(byte[] bytes) throws IOException {
        final var output = new ByteArrayOutputStream();
        try (final var gzip = new GZIPOutputStream(output)) { gzip.write(bytes); }
        return output.toByteArray();
    }
    private static Path profile(Path root, int id, byte[] bytes) throws IOException {
        final var hash = new byte[32]; ByteBuffer.wrap(hash).putInt(id);
        final String encoded = Base64.encode(hash);
        final var shard = root.resolve("peerProfiles/p" + encoded.charAt(0)); Files.createDirectories(shard);
        final var file = shard.resolve("profile-" + encoded + ".txt.gz"); Files.write(file, bytes); return file;
    }
    private static TreeMap<String, String> snapshot(Path root) throws Exception {
        final var result = new TreeMap<String, String>();
        try (final var paths = Files.walk(root)) {
            for (final var p : paths.toList()) {
                final String relative = root.relativize(p).toString();
                if (Files.isSymbolicLink(p)) result.put(relative, "link:" + Files.readSymbolicLink(p));
                else if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) result.put(relative, "directory");
                else result.put(relative, I2pRouterState.digest(Files.readAllBytes(p)));
            }
        }
        return result;
    }
    private static void refusesPreserving(Path root) throws Exception {
        final var before = snapshot(root);
        assertThrows(IOException.class, () -> I2pWorkingCacheState.validate(root));
        assertEquals(before, snapshot(root));
    }
    @Test public void currentShardsGzipAllLogSlotsAndEmptyTempGenerationsArePreserved() throws Exception {
        final var root = root();
        Files.createDirectory(root.resolve("peerProfiles"));
        for (char c : Base64.ALPHABET_I2P.toCharArray()) Files.createDirectory(root.resolve("peerProfiles/p" + c));
        profile(root, 7, gzip("firstHeardAbout=1\nlastSentToSuccessfully=2\n".getBytes(StandardCharsets.UTF_8)));
        Files.createDirectories(root.resolve("tmp/i2p-ABCDEFGH.tmp"));
        Files.createDirectory(root.resolve("logs"));
        for (int slot = 0; slot <= 2; slot++) Files.writeString(root.resolve("logs/log-" + slot + ".txt"), "retained log " + slot);
        final var before = snapshot(root);
        I2pWorkingCacheState.validate(root); I2pWorkingCacheState.validate(root);
        assertEquals(before, snapshot(root));
    }
    @Test public void absentAndEmptyCachesNeedNoCreation() throws Exception {
        final var root = root(); I2pWorkingCacheState.validate(root); assertTrue(snapshot(root).get("").equals("directory"));
        assertEquals(1, snapshot(root).size());
        for (final var name : new String[]{"tmp", "logs", "peerProfiles"}) Files.createDirectory(root.resolve(name));
        final var before = snapshot(root); I2pWorkingCacheState.validate(root); assertEquals(before, snapshot(root));
    }
    @Test public void unknownLegacyWrongShardAndNoncanonicalNamesRefuseWithoutMigration() throws Exception {
        final byte[] valid = gzip("lastSentToSuccessfully=2\n".getBytes(StandardCharsets.UTF_8));
        for (final var relative : new String[]{"peerProfiles/unknown", "peerProfiles/p?", "peerProfiles/pAA", "logs/log-3.txt",
                "logs/log-0.txt.gz", "logs/logger.config", "tmp/i2p-ABC?EFGH.tmp", "tmp/other"}) {
            final var root = root(); final var path = root.resolve(relative); Files.createDirectories(path.getParent()); Files.write(path, valid);
            refusesPreserving(root);
        }
        for (final var replacement : new String[]{"legacy", "plain", "wrong-shard", "noncanonical", "flat"}) {
            final var root = root(); final var file = profile(root, 0, valid); final var name = file.getFileName().toString();
            final Path other;
            switch (replacement) {
                case "legacy": other = file.resolveSibling(name.replace(".txt.gz", ".dat")); break;
                case "plain": other = file.resolveSibling(name.replace(".txt.gz", ".txt")); break;
                case "wrong-shard": Files.createDirectory(root.resolve("peerProfiles/pB")); other = root.resolve("peerProfiles/pB/" + name); break;
                case "noncanonical": other = file.resolveSibling(name.replace("=.txt.gz", "A.txt.gz")); break;
                default: other = root.resolve("peerProfiles/" + name);
            }
            Files.move(file, other); refusesPreserving(root);
        }
    }
    @Test public void interruptedTempContentAndTooManyEmptyGenerationsRemainUntouched() throws Exception {
        final var interrupted = root(); Files.createDirectories(interrupted.resolve("tmp/i2p-ABCDEFGH.tmp"));
        Files.write(interrupted.resolve("tmp/i2p-ABCDEFGH.tmp/manualreseeds-1.su3"), new byte[]{1, 2, 3});
        refusesPreserving(interrupted);
        final var root = root(); Files.createDirectory(root.resolve("tmp"));
        for (int i = 0; i < I2pWorkingCacheState.MAX_TEMP_DIRECTORIES; i++) {
            final byte[] bytes = new byte[6]; ByteBuffer.wrap(bytes).putInt(i);
            Files.createDirectory(root.resolve("tmp/i2p-" + Base64.encode(bytes) + ".tmp"));
        }
        I2pWorkingCacheState.validate(root);
        Files.createDirectory(root.resolve("tmp/i2p-ABCDEFGH.tmp")); refusesPreserving(root);
    }
    @Test public void symlinksHardlinksAndDirectoryWhereFileExpectedRefuse() throws Exception {
        final byte[] valid = gzip("lastSentToSuccessfully=2\n".getBytes(StandardCharsets.UTF_8));
        for (final var kind : new String[]{"file-link", "hard-link", "shard-link", "temp-link", "file-directory"}) {
            final var root = root(); final var file = profile(root, 0, valid); final var outside = temporary.newFolder().toPath();
            if (kind.equals("file-link")) {
                final var target = outside.resolve("profile"); Files.write(target, valid); Files.delete(file); Files.createSymbolicLink(file, target);
            } else if (kind.equals("hard-link")) Files.createLink(outside.resolve("other"), file);
            else if (kind.equals("shard-link")) {
                Files.delete(file); Files.delete(file.getParent()); Files.createSymbolicLink(file.getParent(), outside);
            } else if (kind.equals("temp-link")) {
                Files.createDirectory(root.resolve("tmp")); Files.createSymbolicLink(root.resolve("tmp/i2p-ABCDEFGH.tmp"), outside);
            } else { Files.delete(file); Files.createDirectory(file); }
            refusesPreserving(root);
        }
    }
    @Test public void truncatedCorruptPlaintextAndExpandedProfileBoundsRefuse() throws Exception {
        final byte[] good = gzip("lastSentToSuccessfully=2\n".getBytes(StandardCharsets.UTF_8));
        final byte[] corrupt = good.clone(); corrupt[corrupt.length - 8] ^= 1;
        final byte[] wrongLength = good.clone(); wrongLength[wrongLength.length - 4] ^= 1;
        final byte[] badDeflate = good.clone(); badDeflate[10] = (byte) 0xff; // Reserved DEFLATE block type.
        final byte[] optionalHeader = good.clone(); optionalHeader[3] = 8; // No FNAME in pinned writer output.
        final byte[] garbageTail = Arrays.copyOf(good, good.length + 1); garbageTail[good.length] = 0x2a;
        final byte[] partialHeaderTail = Arrays.copyOf(good, good.length + 3);
        partialHeaderTail[good.length] = 0x1f; partialHeaderTail[good.length + 1] = (byte) 0x8b; partialHeaderTail[good.length + 2] = 8;
        final byte[] secondMember = Arrays.copyOf(good, good.length * 2); System.arraycopy(good, 0, secondMember, good.length, good.length);
        final var valid = root(); profile(valid, 0, good); final var before = snapshot(valid);
        I2pWorkingCacheState.validate(valid); assertEquals(before, snapshot(valid));
        for (final var bytes : new byte[][]{new byte[0], Arrays.copyOf(good, good.length - 1),
                Arrays.copyOf(good, good.length - 8), corrupt, wrongLength, badDeflate, optionalHeader,
                garbageTail, partialHeaderTail, secondMember,
                "# plain profile\nlastSentToSuccessfully=2\n".getBytes(StandardCharsets.UTF_8),
                gzip(new byte[I2pWorkingCacheState.MAX_PROFILE_BYTES + 1]), new byte[I2pWorkingCacheState.MAX_PROFILE_BYTES + 1]}) {
            final var root = root(); profile(root, 0, bytes); refusesPreserving(root);
        }
        final var exact = root(); profile(exact, 0, gzip(new byte[I2pWorkingCacheState.MAX_PROFILE_BYTES]));
        I2pWorkingCacheState.validate(exact);
    }
    @Test public void expandedAggregateAndEntryBoundsAreEnforced() throws Exception {
        final var aggregate = root(); final byte[] bytes = gzip(new byte[I2pWorkingCacheState.MAX_PROFILE_BYTES]);
        int count = (int)(I2pWorkingCacheState.MAX_PROFILE_TOTAL / I2pWorkingCacheState.MAX_PROFILE_BYTES);
        for (int i = 0; i < count; i++) profile(aggregate, i, bytes);
        I2pWorkingCacheState.validate(aggregate); profile(aggregate, count, bytes); refusesPreserving(aggregate);
        final var entries = root(); final byte[] small = gzip("a=1\n".getBytes(StandardCharsets.US_ASCII));
        for (int i = 0; i < I2pWorkingCacheState.MAX_PROFILES; i++) profile(entries, i, small);
        I2pWorkingCacheState.validate(entries); profile(entries, I2pWorkingCacheState.MAX_PROFILES, small); refusesPreserving(entries);
    }
    @Test public void oversizedDefaultLogSlotRefusesWithoutTruncating() throws Exception {
        final var root = root(); Files.createDirectory(root.resolve("logs")); final var log = root.resolve("logs/log-2.txt");
        try (final var channel = FileChannel.open(log, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            channel.position(I2pWorkingCacheState.MAX_LOG_BYTES - 1); channel.write(ByteBuffer.wrap(new byte[]{42}));
        }
        I2pWorkingCacheState.validate(root);
        try (final var channel = FileChannel.open(log, StandardOpenOption.WRITE)) {
            channel.position(I2pWorkingCacheState.MAX_LOG_BYTES); channel.write(ByteBuffer.wrap(new byte[]{43}));
        }
        assertThrows(IOException.class, () -> I2pWorkingCacheState.validate(root));
        assertEquals(I2pWorkingCacheState.MAX_LOG_BYTES + 1, Files.size(log));
        try (final var channel = FileChannel.open(log, StandardOpenOption.READ)) {
            final var tail = ByteBuffer.allocate(2); channel.position(I2pWorkingCacheState.MAX_LOG_BYTES - 1); channel.read(tail);
            assertArrayEquals(new byte[]{42, 43}, tail.array());
        }
    }
}
