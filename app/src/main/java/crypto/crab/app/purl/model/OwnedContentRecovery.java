package crypto.crab.app.purl.model;

import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;

/** Pure reconciliation after, never instead of, the adapter's exact service-owner retirement proof. */
final class OwnedContentRecovery {
    private OwnedContentRecovery() { }
    static final class FileState {
        final long device, inode, length;
        final byte[] digest;
        FileState(long device, long inode, long length, byte[] digest) {
            this.device = device; this.inode = inode; this.length = length;
            this.digest = digest == null ? null : digest.clone();
        }
    }
    /** Adapter must supply positively reread current kernel identity before pure reconciliation.
     * The prior storage FD proof does not retire copied parent heap backing for pixel and incoming private payload kinds. */
    static void requirePixelMemoryRetirement(OwnedContentJournal.Generation old,
            OwnedContentJournal.ProcessIdentity current) throws IOException {
        // The provisional v8 component exposed copied client bytes without a durable foreign UI holder.
        // Parent ESRCH cannot upgrade that missing provenance. Preserve it until an actual new boot.
        if(old.version==OwnedContentJournal.LIBRARY_SERVICE) {
            OwnedContentJournal.encode(old);
            boolean content=false;for(final var e:old.state.entries)content|=(e.flags&256)==0;
            if(content && (current==null || current.boot==null || current.boot.version()!=4 || current.boot.variant()!=2
                    || current.pid<1 || current.startTicks<1 || old.kernel.boot.equals(current.boot)))
                throw new IOException("Prior provisional library UI retirement unavailable");
            return;
        }
        if(old.version!=OwnedContentJournal.PIXEL_SERVICE && old.version!=OwnedContentJournal.INBOUND_SERVICE)return;
        OwnedContentJournal.encode(old);
        boolean held=false;
        for(final var entry:old.state.entries) {
            final var kind=crypto.crab.app.purl.model.OwnedContentLedger.Kind.values()[entry.kind];
            held |= kind==crypto.crab.app.purl.model.OwnedContentLedger.Kind.RASTER_WORKSPACE
                    || kind==crypto.crab.app.purl.model.OwnedContentLedger.Kind.PIXEL_WORKSPACE
                    || kind==crypto.crab.app.purl.model.OwnedContentLedger.Kind.PIXEL_PLANE
                    || kind==crypto.crab.app.purl.model.OwnedContentLedger.Kind.INBOUND_WORKSPACE
                    || kind==crypto.crab.app.purl.model.OwnedContentLedger.Kind.INBOUND_QUARANTINE;
        }
        if(!held)return;
        if(current==null || current.boot==null || current.boot.version()!=4 || current.boot.variant()!=2
                || current.pid<1 || current.startTicks<1 || old.kernel.boot.equals(current.boot))
            throw new IOException(old.version==OwnedContentJournal.INBOUND_SERVICE
                    ? "Prior incoming owner heap/helper retirement unavailable" : "Prior pixel owner heap/helper retirement unavailable");
        // A positively different actual kernel boot retires old storage-parent and child heap/helpers.
        // No PID/ESRCH, actor callback, file absence or CLEAN flag substitutes for this proof.
    }
    /** Renderer copies cannot inherit a filtered-main ESRCH proof after their closure receipt is lost.
     * The Android adapter supplies positively reread actual kernel context, never a boot counter. */
    static void requireUiPolicyRetirement(OwnedContentJournal.UiHolder holder,
            OwnedContentJournal.ProcessIdentity current) throws IOException {
        if(holder==null || holder.process==null || !OwnedContentJournal.uiPolicy(holder.policy)
                || current==null || current.boot==null)throw new IOException("Unknown UI retirement policy");
        if(holder.policy==OwnedContentJournal.UI_RENDERER_POLICY && holder.process.boot.equals(current.boot))
            throw new IOException("Prior renderer retirement unavailable in this boot");
    }
    static OwnedContentJournal.State plan(OwnedContentJournal.Generation old,
            Map<Long, FileState> files) throws IOException {
        OwnedContentJournal.encode(old); // Validate the complete input, including old actor identities.
        if (old.version != OwnedContentJournal.CAPPED_SERVICE && old.version != OwnedContentJournal.WORKER_SERVICE
                && old.version != OwnedContentJournal.TRANSFER_SERVICE && old.version != OwnedContentJournal.PIXEL_SERVICE
                && old.version != OwnedContentJournal.INBOUND_SERVICE && old.version != OwnedContentJournal.LIBRARY_SERVICE && old.version != OwnedContentJournal.UI_SERVICE && old.version != OwnedContentJournal.LIVE_SERVICE && old.version != OwnedContentJournal.GENERIC_SERVICE && old.version != OwnedContentJournal.CONFIG_SERVICE
                && !OwnedContentJournal.archiveVersion(old.version))
            throw new IOException("Legacy ownership");
        if (old.state.worker != null) throw new IOException("External worker not independently retired");
        for(final var actor:old.state.actors)if(actor.holder!=null)throw new IOException("Foreign UI holder not independently retired");
        final var entries = new ArrayList<OwnedContentJournal.Entry>();
        int expectedFiles = 0;
        for (final var e : old.state.entries) {
            int flags = e.flags & ~(32 | 64 | 1024);
            long device = e.device, inode = e.inode;
            final var file = files.get(e.id);
            if ((flags & 256) != 0) {
                if (file != null) throw new IOException("Infrastructure payload");
            } else {
                if (file != null) expectedFiles++;
                if ((flags & 512) != 0) {
                    if (file == null) {
                        if ((e.flags & 8) == 0 || (e.flags & (64 | 1024)) == 0)
                            throw new IOException("Missing committed payload");
                        // A prior durable cleanup intent plus proven retirement and the adapter
                        // directory barrier permits omission in the NEW complete generation only.
                        continue;
                    } else {
                        if (file.device != device || file.inode != inode || file.length > e.charged
                                || file.length < e.actual) throw new IOException("Changed payload identity or size");
                        if ((flags & 2) != 0 && (file.length != e.actual || file.digest == null
                                || !MessageDigest.isEqual(file.digest, e.digest)))
                            throw new IOException("Changed sealed bytes");
                        if ((flags & 2) == 0 && (flags & 16) == 0
                                && file.length - e.actual > e.pendingMaximum)
                            throw new IOException("Unjournaled write");
                    }
                } else if (file != null) {
                    // The only create-before-identity window precedes every payload write.
                    if ((flags & 1) == 0 || file.length != 0 || file.device < 0 || file.inode <= 0)
                        throw new IOException("Unjournaled payload bytes");
                    device = file.device; inode = file.inode; flags |= 512;
                }
                if ((flags & 4) == 0) flags |= 8; // All unfinished decisions become hidden, still fully charged.
                if (e.pendingMaximum != 0) flags |= 16 | 8;
            }
            entries.add(new OwnedContentJournal.Entry(e.id, e.operation, e.generation, e.kind,
                    flags, e.charged, e.actual, e.group, device, inode, e.digest, 0));
        }
        if (expectedFiles != files.size()) throw new IOException("Unexpected payload inventory");
        final var result = new OwnedContentJournal.State(old.state.nextIdentity, 1, entries, Collections.emptyList());
        // Reuse all format/group/quota invariants, not a second admission policy.
        OwnedContentJournal.encode(new OwnedContentJournal.Generation(old.version, old.owner, old.process,
                old.kernel, old.sequence, result));
        return result;
    }
}
