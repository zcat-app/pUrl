package crypto.crab.app.purl.model;

import java.io.IOException;

/** A known policy or storage refusal. Retiring the producer requires separate proof. */
public final class ArchiveAdmissionException extends IOException {
    public enum Reason { SETTING, CHANGED, SPACE, STAGE_FULL, BUSY, UNAVAILABLE }
    public final Reason reason;

    public ArchiveAdmissionException(Reason reason) { this(reason, null); }

    public ArchiveAdmissionException(Reason reason, Throwable cause) {
        super(reason.name(), cause);
        this.reason = reason;
    }
}
