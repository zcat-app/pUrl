package crypto.crab.app.purl.model;

import android.content.Context;
import android.os.Process;
import android.os.SystemClock;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.Arrays;

import static crypto.crab.app.purl.model.OwnedContentLedger.Kind.RAW_PAGE;

/**
 * Fixed, storage-only transactions for a disposable recovery package. No parser,
 * production service command, caller-controlled bytes or arbitrary path authority.
 * The runner force-stops the diagnostic package between transactions.
 */
final class ArchiveStorageFixture {
    private static final int MIB = 1024 * 1024;
    private static final int[] SEED = {MIB + 17};
    private static final int[] FULL = {MIB + 17, 64 * MIB, 128 * MIB, 63 * MIB - 17};
    private static final int[] EXPERIMENT = {128 * MIB, 128 * MIB, 128 * MIB, 128 * MIB};
    private OwnedContentStore store;
    private OwnedContentStore.Writer interrupted;

    private static void require(boolean passed, String reason) throws IOException {
        if (!passed) throw new IOException(reason);
    }
    private static long now() { return SystemClock.elapsedRealtime(); }

    long[] run(Context context, int code) throws IOException {
        require("crypto.crab.app.purl.ownedrecovery".equals(context.getPackageName())
                && OwnedContentService.isStorageProcess(context) && Process.is64Bit()
                && android.system.Os.sysconf(android.system.OsConstants._SC_PAGESIZE) == 4096
                && "x86_64".equals(android.os.Build.SUPPORTED_ABIS[0])
                && (android.os.Build.VERSION.SDK_INT == 30 || android.os.Build.VERSION.SDK_INT == 36),
                "Archive recovery requires a disposable API 30/36 x86_64 guest");
        final var files = AndroidOwnedContentFiles.confined(context);
        final var limits = switch (code) {
            case 24, 25, 29 -> ArchiveLimits.LEGACY;
            case 26, 27, 30, 33 -> ArchiveLimits.future(128);
            case 28 -> ArchiveLimits.future(64);
            case 31, 32 -> ArchiveLimits.experiment512();
            default -> throw new IOException("Unknown archive probe");
        };
        final long start = now();
        if (code == 29 || code == 33) {
            try {
                store = new OwnedContentStore(files, limits);
            } catch (IOException refused) {
                require("Newer archive journal requires its original storage profile".equals(refused.getMessage()),
                        "Unexpected downgrade failure");
                final var current = OwnedContentJournal.decode(files.readCurrent());
                require(current.version == (code == 29 ? 13 : 14), "Downgrade changed version");
                return new long[]{Process.myPid(),current.version,now()-start,0,0,0,0,1};
            }
            throw new IOException("Downgrade admitted");
        }
        store = new OwnedContentStore(files, limits);
        final long opened = now();
        final var library = new OwnedLibrary(store);
        final var original = library.list();
        final long listed = now();
        final var generation = OwnedContentJournal.decode(files.readCurrent());
        require(generation.version == limits.version && !store.status().recoveryBlocked, "Wrong OPEN generation");
        final int[] expected = switch (code) {
            case 24, 31 -> new int[0];
            case 25, 26 -> SEED;
            case 32 -> EXPERIMENT;
            default -> FULL;
        };
        verify(original, expected);
        require(store.status().allocations == expected.length + 1 && store.status().scopes == 0,
                "Unretired stage or actor");
        final long beforeWork = now();
        if (code == 24) publish(SEED[0], 0);
        if (code == 26 || code == 31) {
            final int[] sizes = code == 26 ? FULL : EXPERIMENT;
            for (int i = original.length; i < sizes.length; i++) publish(sizes[i], i);
            verify(library.list(), sizes);
        }
        if (code == 27) {
            final var raw = store.reserve(store.operation(), RAW_PAGE, 4L * MIB);
            interrupted = store.writer(raw);
            final byte[] frame = new byte[65536];
            for (int i = 0; i < 16; i++) interrupted.write(frame, 0, frame.length);
            interrupted.write(frame, 0, 17);
            final var journal = OwnedContentJournal.decode(files.readCurrent());
            final var partial = journal.state.entries.stream().filter(e -> e.id == raw.id).findFirst().orElseThrow();
            require(partial.actual == MIB && partial.pendingMaximum == MIB && partial.charged == 4L * MIB,
                    "Partial batch lost its charge");
            // Intentionally leave the original writer open until the runner kills this process.
        }
        final var status = store.status();
        return new long[]{Process.myPid(),generation.version,opened-start,listed-opened,
                status.keptItems,status.keptBytes,now()-beforeWork,0};
    }

    private static byte[] frame(int ordinal) {
        final byte[] bytes = new byte[65536];
        new java.util.Random(72L + ordinal).nextBytes(bytes);
        return bytes;
    }

    // Exercise the real durable storage boundary without claiming UI review or format acceptance.
    private void publish(int size, int ordinal) throws IOException {
        final var raw = store.reserve(store.operation(), RAW_PAGE, size);
        final byte[] bytes = frame(ordinal);
        try (final var writer = store.writer(raw)) {
            for (int offset = 0; offset < size; offset += bytes.length)
                writer.write(bytes, 0, Math.min(bytes.length, size - offset));
        }
        final OwnedContentStore.ReadReceipt receipt;
        try (final var reader = store.reader(raw, store.operation())) {
            while (reader.offset() < size) {
                final byte[] chunk = reader.read(reader.offset(), bytes.length);
                require(chunk.length > 0,
                        "Archive payload changed");
            }
            receipt = reader.finish();
        }
        store.publishLibraryItem(raw, receipt);
    }

    private static void verify(OwnedLibrary.Item[] items, int[] sizes) throws IOException {
        require(items.length == sizes.length, "Kept item count");
        Arrays.sort(items, java.util.Comparator.comparingLong(OwnedLibrary.Item::id));
        for (int i = 0; i < items.length; i++) {
            final var digest = OwnedContentJournal.sha256();
            final byte[] bytes = frame(i);
            for (int offset = 0; offset < sizes[i]; offset += bytes.length)
                digest.update(bytes, 0, Math.min(bytes.length, sizes[i] - offset));
            require(items[i].kind() == RAW_PAGE && items[i].length() == sizes[i]
                    && MessageDigest.isEqual(items[i].digest(), digest.digest()), "Kept item identity");
        }
    }
}
