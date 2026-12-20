package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveAdmissionException;

import crypto.crab.app.purl.model.ArchiveLimits;
import java.io.IOException;

/** One charge per process-owned browser file, including preparation, cancellation,
 * blocked producers and retired readers. User-published files leave this budget. */
final class ArchiveDiskBudget {
    static final long MAX = 256L << 20;
    private static final long FREE_MARGIN = 16L << 20;
    private long charged, writing;

    synchronized Charge reserve(ArchiveLimits limits, long usable) throws IOException {
        int capacity = limits.inputBytes;
        if (capacity > MAX - charged)
            throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.STAGE_FULL);
        if (usable < writing + capacity + FREE_MARGIN)
            throw new ArchiveAdmissionException(ArchiveAdmissionException.Reason.SPACE);
        var charge = new Charge(capacity);
        charged += capacity;
        writing += capacity;
        return charge;
    }

    synchronized long charged() { return charged; }

    final class Charge {
        final int capacity;
        private int bytes;
        private boolean sealed;
        private Charge(int capacity) { this.capacity = bytes = capacity; }

        void seal(int length) {
            synchronized (ArchiveDiskBudget.this) {
                if (sealed || length <= 0 || length > bytes) throw new IllegalStateException();
                writing -= capacity;
                charged -= bytes - length;
                bytes = length;
                sealed = true;
            }
        }

        void release() {
            synchronized (ArchiveDiskBudget.this) {
                if (bytes == 0) throw new IllegalStateException();
                if (!sealed) writing -= capacity;
                charged -= bytes;
                bytes = 0;
            }
        }
    }
}
