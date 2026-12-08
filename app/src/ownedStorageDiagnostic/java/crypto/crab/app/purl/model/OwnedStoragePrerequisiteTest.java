package crypto.crab.app.purl.model;

import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteFullException;
import android.os.Build;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.FileDescriptor;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;
import static org.junit.Assert.*;

/** Opt-in synthetic prerequisites only. No restart, durable store, scan or publication authority. */
@RunWith(AndroidJUnit4.class)
public class OwnedStoragePrerequisiteTest {
    private static final String TAG = "PurlOwnedStorage";
    private static final String SOURCE_ID =
            "2025-02-19 00:18:53 f1e31fd9961ac82535a5d0702b127d84de8ca21d4df1c51c73e078ea0ad4afa8";
    private static final long PAGE = 4096, PAGES = 512, DB_MAX = PAGE * PAGES;
    private static final long JOURNAL_MAX = 3L * 1024 * 1024;
    private static final long DERIVED_MAX = 2L * 65536 + PAGES * (PAGE + 8) + 1;

    @Test public void nativeIdentityAndCooperativeFileRetirement() throws Exception {
        cell();
        // Memory-only SQLite identifies the engine even if the disk derivation cannot admit it.
        try (final var memory = SQLiteDatabase.create(null)) { identity(memory); }
        final Path root = fresh();
        final Path payload = root.resolve("payload");
        final var ledger = new OwnedContentLedger();
        final var operation = ledger.operation(ledger.epoch());
        final var allocation = ledger.reserve(operation, Kind.RECEIVED_BYTES, 8192);
        final var actor = new HeldWriter(ledger, allocation, payload);
        try {
            forceDirectory(root); forceDirectory(root.getParent());
            actor.start(); actor.awaitOpen();
            assertEquals(4096, Os.fstat(actor.descriptor).st_size);
            final var before = Os.lstat(payload.toString());
            assertTrue(OsConstants.S_ISREG(before.st_mode)); assertEquals(1, before.st_nlink);
            ledger.cancel(operation);
            assertEquals(Reason.BUSY, assertThrows(Refused.class, () -> ledger.beginCleanup(allocation)).reason);
            assertEquals(8192, ledger.status().pendingBytes);
            assertTrue(actor.worker.isAlive());
            actor.releaseAndJoin(); // Exact thread return, successful descriptor close, then scope retirement.
            assertEquals(OsConstants.EBADF, assertThrows(ErrnoException.class,
                    () -> Os.fstat(actor.descriptor)).errno);
            assertEquals(0, ledger.status().scopes);
            assertEquals(8192, ledger.status().pendingBytes);
            final var after = Os.lstat(payload.toString());
            assertEquals(before.st_dev, after.st_dev); assertEquals(before.st_ino, after.st_ino);
            assertEquals(4096, after.st_size);
            assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(HeldWriter.BYTES),
                    MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(payload)));
            forceDirectory(root);
            final var cleanup = ledger.beginCleanup(allocation);
            Files.delete(payload); forceDirectory(root); cleanup.removed();
            assertEquals(0, ledger.status().pendingBytes);
            Log.i(TAG, "cooperativeThreadJoined=true; ownedDescriptorClosed=true; fileForce=true; directoryForce=true"
                    + "; canceledChargeHeld=true; physicalRemovalBeforeRelease=true; restartProof=false");
        } finally {
            actor.releaseAndJoin();
            // Only the exact fixture path, after its actual cooperative actor has retired.
            if (Files.exists(payload)) Files.delete(payload);
            Files.delete(root); forceDirectory(root.getParent());
        }
    }

    @Test public void pinnedRollbackSettingsAndBoundedChurn() throws Exception {
        cell();
        try (final var memory = SQLiteDatabase.create(null)) {
            identity(memory);
            assertEquals("Unmatched native source: disk envelope is unavailable", SOURCE_ID,
                    scalar(memory, "SELECT sqlite_source_id()"));
            final Set<String> options = options(memory);
            assertTrue("Disk statement journals would invalidate this envelope",
                    options.contains("TEMP_STORE=1") || options.contains("TEMP_STORE=2")
                            || options.contains("TEMP_STORE=3"));
        }
        assertTrue(DERIVED_MAX < JOURNAL_MAX);
        final Path root = fresh();
        final Path file = root.resolve("control.db");
        SQLiteDatabase db = null;
        try {
            if (Build.VERSION.SDK_INT < 28) throw new AssertionError("This diagnostic requires API 36");
            final var parameters = new SQLiteDatabase.OpenParams.Builder()
                    .setOpenFlags(SQLiteDatabase.CREATE_IF_NECESSARY | SQLiteDatabase.NO_LOCALIZED_COLLATORS)
                    .setJournalMode("TRUNCATE").setSynchronousMode("FULL")
                    .setIdleConnectionTimeout(Long.MAX_VALUE)
                    .setErrorHandler(corrupt -> { throw new SQLiteException("Diagnostic corruption: preserve owned files"); })
                    .build();
            db = SQLiteDatabase.openDatabase(file.toFile(), parameters);
            footprint(root);
            configure(db);
            db.execSQL("CREATE TABLE sample(id INTEGER PRIMARY KEY, payload BLOB NOT NULL)");
            final byte[] bytes = new byte[3000]; Arrays.fill(bytes, (byte) 17);
            db.beginTransaction();
            try (final var insert = db.compileStatement("INSERT INTO sample VALUES(?,?)")) {
                for (int i = 1; i <= 450; i++) {
                    insert.bindLong(1, i); insert.bindBlob(2, bytes); insert.executeInsert();
                }
                db.setTransactionSuccessful();
            } finally { db.endTransaction(); }
            settings(db); footprint(root);
            assertEquals(450, number(db, "SELECT count(*) FROM sample"));
            final long originalPages = number(db, "PRAGMA page_count");
            assertTrue(originalPages <= PAGES);
            for (int round = 0; round < 3; round++) {
                db.beginTransaction();
                try (final var update = db.compileStatement("UPDATE sample SET payload=?")) {
                    long firstLength = -1;
                    for (int pass = 0; pass < 4; pass++) {
                        Arrays.fill(bytes, (byte) (32 + round * 4 + pass));
                        update.bindBlob(1, bytes); assertEquals(450, update.executeUpdateDelete());
                        final long journalLength = journal(root.resolve("control.db-journal"), originalPages);
                        if (firstLength < 0) firstLength = journalLength;
                        assertEquals("Repeated page changes must not append duplicate originals", firstLength, journalLength);
                        footprint(root);
                    }
                    db.setTransactionSuccessful();
                } finally { db.endTransaction(); }
                assertEquals(0, Files.size(root.resolve("control.db-journal")));
                settings(db); footprint(root);
            }
            boolean full = false;
            db.beginTransaction();
            try { db.execSQL("INSERT INTO sample VALUES(451,zeroblob(2097152))"); }
            catch (SQLiteFullException expected) { full = true; }
            finally { db.endTransaction(); }
            assertTrue("Database cap must refuse oversized growth", full);
            assertEquals(450, number(db, "SELECT count(*) FROM sample"));
            settings(db); footprint(root);
            Log.i(TAG, "pinnedRollback=true; databaseCap=" + DB_MAX + "; journalReservation=" + JOURNAL_MAX
                    + "; derivedJournalUpperBound=" + DERIVED_MAX + "; originalPages=" + originalPages
                    + "; measuredHeldTransactions=3; repeatedUpdatesPerTransaction=4; fullRefused=true"
                    + "; crashProof=false; arbitraryPlatformProof=false");
        } finally {
            if (db != null) db.close();
            footprint(root); // Refuse to sweep any unexpected sidecar or file.
            for (final String name : new String[]{"control.db-journal", "control.db"}) {
                final Path owned = root.resolve(name);
                if (Files.exists(owned)) Files.delete(owned);
            }
            Files.delete(root); forceDirectory(root.getParent());
        }
    }

    private static void configure(SQLiteDatabase db) {
        db.disableWriteAheadLogging();
        assertEquals("truncate", scalar(db, "PRAGMA journal_mode=TRUNCATE"));
        db.execSQL("PRAGMA synchronous=FULL"); db.execSQL("PRAGMA temp_store=MEMORY");
        db.execSQL("PRAGMA cache_spill=OFF"); assertEquals(0, number(db, "PRAGMA mmap_size=0"));
        db.execSQL("PRAGMA auto_vacuum=NONE"); db.execSQL("PRAGMA cache_size=512");
        assertEquals(PAGE, db.getPageSize());
        assertEquals(DB_MAX, db.setMaximumSize(DB_MAX));
        settings(db);
    }
    private static void settings(SQLiteDatabase db) {
        assertFalse(db.isWriteAheadLoggingEnabled());
        assertEquals("truncate", scalar(db, "PRAGMA journal_mode"));
        assertEquals(2, number(db, "PRAGMA synchronous"));
        assertEquals(2, number(db, "PRAGMA temp_store"));
        assertEquals(0, number(db, "PRAGMA cache_spill"));
        assertEquals(0, number(db, "PRAGMA mmap_size"));
        assertEquals(0, number(db, "PRAGMA auto_vacuum"));
        assertEquals(PAGES, number(db, "PRAGMA max_page_count"));
        try (final var cursor = db.rawQuery("PRAGMA database_list", null)) {
            assertTrue(cursor.moveToFirst()); assertEquals("main", cursor.getString(1));
            assertFalse("No attached/temp disk database admitted", cursor.moveToNext());
        }
    }
    private static long journal(Path journal, long originalPages) throws Exception {
        final long length = Files.size(journal);
        assertTrue(length >= 28 && length <= DERIVED_MAX);
        try (final var input = new RandomAccessFile(journal.toFile(), "r")) {
            input.seek(16); final long original = Integer.toUnsignedLong(input.readInt());
            final long sector = Integer.toUnsignedLong(input.readInt());
            final long page = Integer.toUnsignedLong(input.readInt());
            assertEquals(originalPages, original); assertEquals(PAGE, page);
            assertTrue(sector >= 32 && sector <= 65536 && (sector & (sector - 1)) == 0);
            assertEquals(0, (length - sector) % (page + 8));
            final long records = (length - sector) / (page + 8);
            assertTrue(records > 1 && records <= originalPages);
            final Set<Long> pages = new HashSet<>();
            for (int i = 0; i < records; i++) {
                input.seek(sector + i * (page + 8));
                final long pageNumber = Integer.toUnsignedLong(input.readInt());
                assertTrue(pageNumber > 0 && pageNumber <= originalPages);
                assertTrue("Repeated original page in single-header journal", pages.add(pageNumber));
            }
            Log.i(TAG, "heldJournalBytes=" + length + "; sector=" + sector + "; uniqueOriginalPages=" + records);
        }
        return length;
    }
    private static void footprint(Path root) throws Exception {
        try (final var files = Files.newDirectoryStream(root)) {
            for (final Path path : files) {
                final String name = path.getFileName().toString();
                assertTrue("Unadmitted owned sidecar: " + name,
                        name.equals("control.db") || name.equals("control.db-journal"));
                final var stat = Os.lstat(path.toString());
                assertTrue(OsConstants.S_ISREG(stat.st_mode)); assertEquals(1, stat.st_nlink);
                assertTrue(stat.st_size <= (name.equals("control.db") ? DB_MAX : JOURNAL_MAX));
            }
        }
    }
    private static void cell() throws Exception {
        assertEquals("true", InstrumentationRegistry.getArguments().getString("purlOwnedStorageDiagnostic"));
        assertEquals(36, Build.VERSION.SDK_INT); assertTrue(Process.is64Bit());
        assertTrue(Arrays.asList(Build.SUPPORTED_64_BIT_ABIS).contains("x86_64"));
        assertTrue("x86_64".equals(System.getProperty("os.arch")) || "amd64".equals(System.getProperty("os.arch")));
        assertEquals(4096, Os.sysconf(OsConstants._SC_PAGESIZE));
        Log.i(TAG, "sdk=" + Build.VERSION.SDK_INT + "; abi=" + System.getProperty("os.arch")
                + "; processPageSize=4096; fingerprint=" + Build.FINGERPRINT);
    }
    private static void identity(SQLiteDatabase db) {
        Log.i(TAG, "sqliteVersion=" + scalar(db, "SELECT sqlite_version()")
                + "; sqliteSourceId=" + scalar(db, "SELECT sqlite_source_id()"));
        for (final String option : options(db)) Log.i(TAG, "sqliteCompileOption=" + option);
    }
    private static Set<String> options(SQLiteDatabase db) {
        final Set<String> options = new HashSet<>();
        try (final var cursor = db.rawQuery("PRAGMA compile_options", null)) {
            while (cursor.moveToNext()) { assertTrue(options.size() < 256); options.add(cursor.getString(0)); }
        }
        return options;
    }
    private static String scalar(SQLiteDatabase db, String sql) {
        try (final var cursor = db.rawQuery(sql, null)) {
            assertTrue("Missing configuration observation: " + sql, cursor.moveToFirst());
            final String value = cursor.getString(0); assertFalse(cursor.moveToNext()); return value;
        }
    }
    private static long number(SQLiteDatabase db, String sql) { return Long.parseLong(scalar(db, sql)); }
    private static Path fresh() throws Exception {
        final Path parent = InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getNoBackupFilesDir().getCanonicalFile().toPath();
        final Path root = parent.resolve("owned-storage-probe-" + UUID.randomUUID());
        Files.createDirectory(root); assertEquals(root, root.toRealPath());
        Log.i(TAG, "newPrivateFixture=" + root.getFileName() + "; priorNamespaceAdmitted=false");
        return root;
    }
    private static void forceDirectory(Path directory) throws Exception {
        final var fd = Os.open(directory.toString(), OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW
                | OsConstants.O_CLOEXEC, 0);
        try { assertTrue(OsConstants.S_ISDIR(Os.fstat(fd).st_mode)); Os.fsync(fd); }
        finally { Os.close(fd); }
    }

    /** Exact fixture-owned adapter; no writable path/descriptor is handed to a producer. */
    private static final class HeldWriter {
        private static final byte[] BYTES = new byte[4096];
        static { Arrays.fill(BYTES, (byte) 42); }
        private final CountDownLatch opened = new CountDownLatch(1), release = new CountDownLatch(1);
        private final AtomicReference<Throwable> failure = new AtomicReference<>();
        private final Scope workerScope;
        private final Thread worker;
        private FileDescriptor descriptor;
        private boolean started;
        HeldWriter(OwnedContentLedger ledger, Allocation allocation, Path path) {
            final var writer = ledger.writer(allocation); workerScope = ledger.callback(writer);
            worker = new Thread(() -> {
                try {
                    descriptor = Os.open(path.toString(), OsConstants.O_WRONLY | OsConstants.O_CREAT
                            | OsConstants.O_EXCL | OsConstants.O_NOFOLLOW | OsConstants.O_CLOEXEC, 0600);
                    try {
                        int offset = 0;
                        while (offset < BYTES.length) {
                            try (final var permit = ledger.beginWrite(writer, BYTES.length - offset)) {
                                final int written = Os.write(descriptor, BYTES, offset, BYTES.length - offset);
                                assertTrue(written > 0); permit.completed(written); offset += written;
                            }
                        }
                        opened.countDown(); assertTrue(release.await(5, TimeUnit.SECONDS));
                        Os.fsync(descriptor);
                    } finally { Os.close(descriptor); }
                    writer.close(); // Only after successful actual close; failure pins both scopes.
                } catch (Throwable problem) { failure.set(problem); opened.countDown(); }
            }, "owned-storage-cooperative-fixture");
        }
        void start() { worker.start(); started = true; }
        void awaitOpen() throws Exception { assertTrue(opened.await(5, TimeUnit.SECONDS)); assertNull(failure.get()); }
        void releaseAndJoin() throws Exception {
            if (!started) return;
            release.countDown(); worker.join(5000);
            assertFalse("Timeout does not establish retirement", worker.isAlive());
            assertNull("Failed close does not establish retirement", failure.get());
            workerScope.close(); // The separately registered worker pin outlives actual Thread return.
        }
    }
}
