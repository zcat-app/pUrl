package crypto.crab.app.purl.model;

/** All in-process bookmark writers pass through the DAO. Hold no lock during Realm work. */
final class BookmarkWrites {
    private int active;
    private Object revision = new Object();

    synchronized Object revision() {
        return revision;
    }

    boolean isCurrent(final Object marker, final java.util.function.BooleanSupplier readable) {
        return marker != null && marker == revision() && readable.getAsBoolean() && marker == revision();
    }

    void run(final Runnable write) {
        synchronized (this) {
            active++;
            revision = null; // No reusable read while an import or other write can commit.
        }
        try {
            write.run();
        } finally {
            synchronized (this) {
                if (--active == 0) revision = new Object();
            }
        }
    }
}
