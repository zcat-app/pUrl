package crypto.crab.app.purl.model;

import crypto.crab.app.purl.live.LiveFilePolicy;
import java.io.IOException;

/**
 * Immutable admission snapshot. No preference access on a read, write, or transport callback.
 * The current profile is the default for new intake. Worker-owned settings snapshots
 * may select 128 MiB. No IPC request, filename or journal selects a larger policy.
 */
public final class ArchiveLimits {
    private static final int MIB = 1024 * 1024;
    public static final int CURRENT_BYTES = 16 * MIB;
    static final int FORMAT_BYTES = 128 * MIB;
    static final long TEMPORARY_BYTES = 2L * FORMAT_BYTES;
    static final ArchiveLimits LEGACY = new ArchiveLimits(OwnedContentJournal.CONFIG_SERVICE, CURRENT_BYTES);
    private static final ArchiveLimits CURRENT = future(64);

    final int version;
    public final int inputBytes;
    public final int supportedBytes;

    private ArchiveLimits(int version, int input) {
        this.version = version;
        inputBytes = input;
        supportedBytes = version == OwnedContentJournal.CONFIG_SERVICE ? CURRENT_BYTES : FORMAT_BYTES;
    }

    public static ArchiveLimits current() { return CURRENT; }

    static ArchiveLimits future(int mib) {
        if (mib != 64 && mib != 128) throw new IllegalArgumentException("Invalid archive allowance");
        return new ArchiveLimits(OwnedContentJournal.ARCHIVE_SERVICE, mib * MIB);
    }

    /** Reopening is independent of the current admission setting. */
    ArchiveLimits stored() {
        return supportedBytes == inputBytes ? this : new ArchiveLimits(version, supportedBytes);
    }

    interface Preference { Object read() throws IOException; }

    static ArchiveLimits snapshot(Preference preference) throws IOException {
        try {
            if (preference.read() instanceof Integer mib) return future(mib);
            throw new IOException("Missing archive allowance");
        } catch (RuntimeException failure) {
            throw new IOException("Invalid archive allowance", failure);
        }
    }

    static ArchiveLimits experiment512() {
        return new ArchiveLimits(OwnedContentJournal.EXPERIMENT_SERVICE, FORMAT_BYTES);
    }

    /** -1 is an unknown provider length. Actual bytes remain bounded regardless of the declaration. */
    long reservation(long declared) throws IOException {
        if (declared == -1) return inputBytes;
        if (declared < 1 || declared > inputBytes) throw new IOException("Archive length");
        return declared;
    }

    long advance(long reserved, long consumed, long count) throws IOException {
        if (reserved < 1 || reserved > inputBytes || consumed < 0 || count < 0 || count > reserved - consumed)
            throw new IOException("Archive byte limit");
        return consumed + count;
    }

    public long receiveMaximum(long fileBytes, boolean fileOnly) {
        if (fileBytes < 1 || fileBytes > LiveFilePolicy.MAX_BYTES) throw new IllegalArgumentException("File limit");
        return fileOnly ? fileBytes : Math.min(fileBytes, inputBytes);
    }

    public static int fileLimitMiB(long maximumBytes) throws IOException {
        if (maximumBytes < MIB || maximumBytes > LiveFilePolicy.configuredBytes(LiveFilePolicy.MAX_MIB)
                || maximumBytes % MIB != 0)
            throw new IOException("Invalid live limit snapshot");
        return (int) (maximumBytes / MIB);
    }

    /** Freeze at Start/Connect, after review. An existing Raw item uses the format ceiling. */
    public Transfer transfer(int fileMiB, boolean fileOnly) {
        final long fileBytes = LiveFilePolicy.configuredBytes(fileMiB);
        return new Transfer(fileBytes, receiveMaximum(fileBytes, fileOnly), supportedBytes, fileOnly);
    }

    public static final class Transfer {
        public final long fileBytes, receiveBytes, receiveMillis;
        private final int supported;
        private final boolean fileOnly;

        private Transfer(long fileBytes, long receiveBytes, int supported, boolean fileOnly) {
            this.fileBytes = fileBytes;
            this.receiveBytes = receiveBytes;
            this.supported = supported;
            this.fileOnly = fileOnly;
            receiveMillis = fileOnly || receiveBytes > CURRENT_BYTES
                    ? LiveFilePolicy.MAX_SESSION_MS : LiveFilePolicy.SHORT_SESSION_MS;
        }

        public boolean fileOnly() { return fileOnly; }

        public int supportedBytes() { return supported; }

        public boolean matchesStart(int persistedFileMiB, ArchiveLimits persistedArchive) {
            return persistedArchive != null && LiveFilePolicy.configuredBytes(persistedFileMiB) == fileBytes
                    && persistedArchive.receiveMaximum(fileBytes, fileOnly) == receiveBytes
                    && persistedArchive.supportedBytes == supported;
        }

        public boolean matchesSendStart(int persistedFileMiB, ArchiveLimits persistedArchive) {
            return !fileOnly && persistedArchive != null
                    && LiveFilePolicy.configuredBytes(persistedFileMiB) == fileBytes
                    && persistedArchive.supportedBytes == supported;
        }

        public boolean matchesLimits(ArchiveLimits active) {
            return active != null && active.receiveMaximum(fileBytes, fileOnly) == receiveBytes
                    && active.supportedBytes == supported;
        }

        public boolean reviewed(long length, boolean selectedPost) {
            return !fileOnly && length > 0 && length <= fileBytes
                    && length <= (selectedPost ? SelectedPostCodec.MAX_PACKAGE_BYTES : supported);
        }

        public boolean opaque(long length) {
            return !fileOnly && length >= 0 && length <= fileBytes;
        }

        public boolean acceptsOffer(long declaredBytes) {
            return declaredBytes >= 0 && declaredBytes <= receiveBytes;
        }

        public long sendMillis(long length) {
            return LiveFilePolicy.sendSessionMillis(length);
        }

        void requireSendIdentity(OwnedContentLedger.StoredIdentity identity, boolean reviewed) throws IOException {
            if (fileOnly || identity == null) throw new IOException("Invalid send source");
            OwnedContentLedger.requirePayloadLength(identity.length, fileBytes);
            if (reviewed) {
                if (identity.kind != OwnedContentLedger.Kind.SELECTED_POST
                        && identity.kind != OwnedContentLedger.Kind.RAW_PAGE)
                    throw new IOException("Source class unavailable");
                final boolean selectedPost = identity.kind == OwnedContentLedger.Kind.SELECTED_POST;
                if (identity.length < 1) throw new IOException("Empty reviewed source");
                if (!reviewed(identity.length, selectedPost))
                    OwnedContentLedger.requirePayloadLength(identity.length,
                            selectedPost ? SelectedPostCodec.MAX_PACKAGE_BYTES : supported);
            } else {
                if (identity.kind != OwnedContentLedger.Kind.GENERIC_FILE
                        && identity.kind != OwnedContentLedger.Kind.INBOUND_QUARANTINE)
                    throw new IOException("Generic source confirmation changed");
                if (!opaque(identity.length))
                    OwnedContentLedger.requirePayloadLength(identity.length, fileBytes);
            }
        }
    }
}
