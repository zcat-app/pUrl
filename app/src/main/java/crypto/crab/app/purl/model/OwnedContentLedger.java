package crypto.crab.app.purl.model;

import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Arrays;
import java.util.Set;

/**
 * Serialized byte accounting. The optional trusted journal commits complete state
 * before a mutation returns authority; a commit failure fences the whole owner.
 * No scan result, user confirmation, content visibility or publication authority.
 * Constructing another ledger is NOT restart reconciliation.
 *
 * Scope.close belongs only in a trusted cooperative adapter after its actual work
 * and owned stream closure. It is not evidence of another process/native actor's
 * death. A byte-only worker record pins reservations independently; no delegated
 * descriptor admission exists. Confined restoration is
 * reachable only behind Store and its trusted service-files reconciliation.
 * Cancellation fences new work, never releases a scope, write or byte charge.
 */
final class OwnedContentLedger {
    static final long ITEM_LIMIT = ArchiveLimits.CURRENT_BYTES;
    static final long FILE_LIMIT = 20L*1024*1024; // Unreleased v11 evidence remains decodable.
    static final long GENERAL_PENDING_LIMIT = 8L*1024*1024*1024;
    static boolean transferKind(Kind kind) { return kind==Kind.GENERIC_FILE || kind==Kind.INBOUND_QUARANTINE || kind==Kind.INBOUND_WORKSPACE || kind==Kind.TRANSFER_COPY || kind==Kind.TRANSFER_SCRATCH || kind==Kind.EXPORT_COPY; }
    static long workingBytes(int version) { return version>=OwnedContentJournal.CONFIG_SERVICE ? crypto.crab.app.purl.live.LiveFilePolicy.WORKING_BYTES : TRANSFER_WORKING_BYTES; }
    static boolean archiveDisk(Kind kind, int version) {
        return version >= OwnedContentJournal.ARCHIVE_SERVICE
                && (kind == Kind.RAW_PAGE || kind == Kind.ARCHIVE_TEMPORARY);
    }
    static long keptLimit(int version) {
        return version == OwnedContentJournal.EXPERIMENT_SERVICE ? 2 * KEPT_LIMIT : KEPT_LIMIT;
    }
    static long payloadLimit(Kind kind,int version) {
        if (archiveDisk(kind, version)) return ArchiveLimits.FORMAT_BYTES;
        return transferKind(kind) ? (version>=OwnedContentJournal.CONFIG_SERVICE ? crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES : version>=OwnedContentJournal.GENERIC_SERVICE ? FILE_LIMIT : ITEM_LIMIT) : ITEM_LIMIT; }
    static long payloadLimit(Kind kind) { return kind==Kind.GENERIC_FILE || kind==Kind.INBOUND_QUARANTINE || kind==Kind.TRANSFER_COPY || kind==Kind.EXPORT_COPY ? FILE_LIMIT : ITEM_LIMIT; }
    static void requirePayloadLength(long length,long maximum) { require(length>=0 && length<=maximum,Reason.LIMIT); }
    static final long PENDING_LIMIT = 64L * 1024 * 1024;
    static final long KEPT_LIMIT = 256L * 1024 * 1024;
    static final long THUMBNAIL_LIMIT = 8L * 1024 * 1024;
    static final int KEPT_ITEM_LIMIT = 128;
    // Internal metadata bounds, including zero-byte sealed objects and tombstones.
    static final int ALLOCATION_LIMIT = 256, SCOPE_LIMIT = 256;

    enum Kind {
        SELECTED_POST(true), RAW_PAGE(true), RECEIVED_BYTES(true),
        DECODED_PART(false), SOURCE_RASTER(false), DERIVATIVE(false),
        THUMBNAIL(false), EXPORT_COPY(true), TRANSFER_COPY(true),
        SCANNER_SCRATCH(false), METADATA(false), TRANSFER_SCRATCH(false), RASTER_WORKSPACE(false), PIXEL_WORKSPACE(false), PIXEL_PLANE(false), INBOUND_WORKSPACE(false), INBOUND_QUARANTINE(true), GENERIC_FILE(true),
        ARCHIVE_TEMPORARY(true); // v13+ stage or resource file. No retention, review or transfer authority.
        final boolean payload;
        Kind(boolean payload) { this.payload = payload; }
    }
    enum Reason { INVALID, STALE, BUSY, LIMIT, RECOVERY_BLOCKED }
    static final class Refused extends IllegalStateException {
        final Reason reason;
        private Refused(Reason reason) { super(reason.name()); this.reason = reason; }
    }
    static final class Epoch {
        private Epoch() { }
    }
    static final class Operation {
        private final Epoch epoch;
        final long id, generation;
        private boolean cancelled;
        private final int inputBytes;
        private Operation(Epoch epoch, long id, long generation) {
            this(epoch, id, generation, ArchiveLimits.CURRENT_BYTES);
        }
        private Operation(Epoch epoch, long id, long generation, int inputBytes) {
            this.inputBytes = inputBytes;
            this.epoch = epoch; this.id = id; this.generation = generation;
        }
    }
    static final class Allocation {
        private final OwnedContentLedger ledger;
        private final Operation operation;
        private final Kind kind;
        private final Set<Scope> scopes = new LinkedHashSet<>();
        final long id;
        private long charged, actual, device, inode;
        private byte[] digest = new byte[32];
        private boolean infrastructure, fileOpened;
        private boolean published, legacyRaw;
        private boolean writerClaimed, sealed, kept, tombstone, uncertainWrite, blocked, cleanupFailed;
        private Write pendingWrite;
        private Cleanup cleanup;
        private RetainedAccounting retained;
        private Allocation(OwnedContentLedger ledger, Operation operation, Kind kind, long capacity, long id) {
            this.id = id;
            this.ledger = ledger; this.operation = operation; this.kind = kind; charged = capacity;
        }
    }
    /** Idempotent budget-transfer identity; never a Keep, scan or preview receipt. */
    static final class RetainedAccounting {
        private final long id;
        private RetainedAccounting(long id) { this.id = id; }
    }
    enum Role { WRITER, READER, CALLBACK }
    static final class Scope implements AutoCloseable {
        private final OwnedContentLedger ledger;
        private final Allocation allocation;
        private final Operation operation;
        private final Role role;
        private final long id, threadId;
        private final OwnedContentJournal.UiHolder holder;
        private boolean closed;
        private Scope(OwnedContentLedger ledger,Allocation allocation,Operation operation,Role role,long id,long threadId) {
            this(ledger,allocation,operation,role,id,threadId,null);
        }
        private Scope(OwnedContentLedger ledger,Allocation allocation,Operation operation,Role role,long id,long threadId,OwnedContentJournal.UiHolder holder) {
            this.holder=holder;this.id = id; this.threadId = threadId;
            this.ledger = ledger; this.allocation = allocation; this.operation = operation; this.role = role;
        }
        void checkCurrent() { ledger.checkScope(this); }
        @Override public void close() { ledger.closeScope(this); }
    }
    /** One in-flight write, pre-admitted within an already charged reservation. */
    static final class Write implements AutoCloseable {
        private final OwnedContentLedger ledger;
        private final Scope writer;
        private final long maximum;
        private boolean finished;
        private Write(OwnedContentLedger ledger, Scope writer, long maximum) {
            this.ledger = ledger; this.writer = writer; this.maximum = maximum;
        }
        /** Account actual returned write bytes even after cancellation; grants no new work. */
        void completed(long count) { ledger.completeWrite(this, count); }
        /** Unknown/partial write failure retains full charge and makes the object discard-only. */
        @Override public void close() { ledger.abandonWrite(this); }
    }
    static final class Cleanup implements AutoCloseable {
        private final OwnedContentLedger ledger;
        private final Allocation allocation;
        private boolean finished;
        private Cleanup(OwnedContentLedger ledger, Allocation allocation) {
            this.ledger = ledger; this.allocation = allocation;
        }
        /** Trusted filesystem adapter only, after actual exact-owned physical removal. No I/O here. */
        void removed() { ledger.finishCleanup(this); }
        /** Failure/abandonment keeps all bytes charged, permitting an explicit later retry. */
        @Override public void close() { ledger.failCleanup(this); }
    }
    static final class Status {
        final long pendingBytes, keptBytes, thumbnailBytes;
        final int allocations, keptItems, scopes, tombstones, failedCleanups, externalWorkers;
        final boolean recoveryBlocked, ownerLost;
        private Status(OwnedContentLedger ledger) {
            externalWorkers = ledger.worker == null ? 0 : 1;
            pendingBytes = ledger.pendingBytes; keptBytes = ledger.keptBytes;
            thumbnailBytes = ledger.thumbnailBytes; allocations = ledger.allocations.size();
            keptItems = ledger.keptItems; scopes = ledger.scopeCount;
            recoveryBlocked = ledger.recoveryBlocked; ownerLost = !ledger.ownerAlive;
            int deleted = 0, failed = 0;
            for (final var allocation : ledger.allocations) {
                if (allocation.tombstone) deleted++;
                if (allocation.cleanupFailed) failed++;
            }
            tombstones = deleted; failedCleanups = failed;
        }
    }
    static final class Usage {
        final long actualBytes, chargedBytes, remainingCapacity;
        final boolean actualKnown, sealed, kept, published, tombstone, recoveryBlocked;
        private Usage(Allocation allocation) {
            actualBytes = allocation.actual; chargedBytes = allocation.charged;
            remainingCapacity = allocation.charged - allocation.actual;
            actualKnown = !allocation.uncertainWrite && allocation.pendingWrite == null && !allocation.blocked;
            sealed = allocation.sealed; kept = allocation.kept; published = allocation.published;
            tombstone = allocation.tombstone; recoveryBlocked = allocation.blocked;
        }
    }

    interface Journal { void commit(OwnedContentLedger ledger); }
    private Journal journal;
    private boolean journalFailed;
    private long nextIdentity = 1;
    private long mint() {
        require(nextIdentity > 0 && nextIdentity < Long.MAX_VALUE, Reason.LIMIT);
        return nextIdentity++;
    }
    /** Bind only the store's precharged, not-yet-opened initial authority. */
    synchronized void attachJournal(Journal value) {
        require(journal == null && value != null && allocations.size() == 1, Reason.INVALID);
        require(allocations.iterator().next().infrastructure, Reason.INVALID);
        journal = value; checkpoint();
    }
    synchronized void infrastructure(long capacity) {
        require(journal == null && allocations.isEmpty(), Reason.INVALID);
        final var allocation = reserve(operation(epoch), Kind.METADATA, capacity);
        allocation.infrastructure = true;
    }
    private void checkpoint() {
        if (journal == null || journalFailed) return;
        try { journal.commit(this); }
        catch (RuntimeException | Error failure) {
            // Never roll memory back to a state that might disagree with a renamed current file.
            journalFailed = true; ownerAlive = false; recoveryBlocked = true;
            for (final var allocation : allocations) allocation.blocked = true;
            throw failure;
        }
    }

    private int policyVersion=OwnedContentJournal.GENERIC_SERVICE;
    void configureProfile(int version) { policyVersion=version; }
    private long maximumPending() {return policyVersion>=OwnedContentJournal.CONFIG_SERVICE ? GENERAL_PENDING_LIMIT : PENDING_LIMIT;}
    private long controlBytes() {return workingBytes(policyVersion)+INBOUND_WRITER_BYTES;}
    private void roomPending(Kind kind,long additional) {
        room(pendingBytes,additional,maximumPending());
        if(policyVersion>=OwnedContentJournal.CONFIG_SERVICE && !transferKind(kind)) {
            final boolean disk = archiveDisk(kind, policyVersion);
            long used = 0;
            for (final var a : allocations)
                if (!a.kept && !transferKind(a.kind) && archiveDisk(a.kind, policyVersion) == disk)
                    used += a.charged;
            room(used, additional, disk ? ArchiveLimits.TEMPORARY_BYTES : PENDING_LIMIT);
        }
    }
    /** Space not yet reflected by durable completed byte counts. Pending batches remain
     * fully reserved. Already sealed files consume real filesystem space, including tombstones. */
    static boolean fileReservation(Kind kind) {
        return kind != null && kind.payload && kind != Kind.TRANSFER_COPY;
    }
    synchronized long outstandingFileBytes(Allocation startingWriter) {
        long remaining = 0;
        for (final var a : allocations)
            if (!a.sealed && !a.infrastructure && (fileReservation(a.kind) || a.writerClaimed || a == startingWriter))
                remaining = Math.addExact(remaining, a.charged - a.actual);
        return remaining;
    }
    private final Epoch epoch = new Epoch();
    private Set<Allocation> allocations = new LinkedHashSet<>();
    private boolean ownerAlive = true, recoveryBlocked, cleanClosed;
    private OwnedContentJournal.Worker worker;
    private long pendingBytes, keptBytes, thumbnailBytes;
    private int keptItems, scopeCount;

    Epoch epoch() { return epoch; }
    synchronized Operation operation(Epoch requested) {
        require(requested == epoch, Reason.STALE); admit();
        return new Operation(epoch, mint(), 1);
    }
    /** Re-edit/correction fences prior generation; pending bytes stay charged until cleanup. */
    synchronized Operation operation(Epoch requested, ArchiveLimits limits) {
        require(requested == epoch && limits.version == policyVersion, Reason.STALE);
        admit();
        return new Operation(epoch, mint(), 1, limits.inputBytes);
    }
    synchronized Operation nextGeneration(Operation previous) {
        current(previous);
        require(previous.generation < Long.MAX_VALUE, Reason.LIMIT);
        cancel(previous);
        return new Operation(epoch, mint(), previous.generation + 1, previous.inputBytes);
    }
    synchronized Allocation reserve(Operation operation, Kind kind, long maximum) {
        current(operation); require(kind != null, Reason.INVALID);
        require(kind != Kind.TRANSFER_SCRATCH && kind != Kind.INBOUND_WORKSPACE
                && kind != Kind.INBOUND_QUARANTINE, Reason.INVALID); // Only atomic transfer admission creates this pin.
        require(maximum > 0, Reason.INVALID);
        require(kind != Kind.ARCHIVE_TEMPORARY || archiveDisk(kind, policyVersion), Reason.INVALID);
        if (kind == Kind.RAW_PAGE) require(maximum <= operation.inputBytes, Reason.LIMIT);
        require(maximum <= (kind.payload ? payloadLimit(kind,policyVersion) : (transferKind(kind)?maximumPending():PENDING_LIMIT)), Reason.LIMIT);
        require(allocations.size() < ALLOCATION_LIMIT, Reason.LIMIT);
        roomPending(kind,maximum);
        if (kind == Kind.THUMBNAIL) room(thumbnailBytes, maximum, THUMBNAIL_LIMIT);
        final var allocation = new Allocation(this, operation, kind, maximum, mint());
        allocations.add(allocation); pendingBytes += maximum;
        if (kind == Kind.THUMBNAIL) thumbnailBytes += maximum;
        checkpoint(); return allocation;
    }
    /** Trusted in-memory owner only. Close after owned buffer/resource retirement, never worker callback alone. */
    synchronized Scope memoryActor(Allocation allocation, Operation action) {
        mutable(allocation); current(action);
        require(allocation.kind == Kind.RASTER_WORKSPACE || allocation.kind == Kind.PIXEL_WORKSPACE
                || allocation.kind == Kind.PIXEL_PLANE || allocation.kind == Kind.SELECTED_POST
                || allocation.kind == Kind.SCANNER_SCRATCH, Reason.INVALID);
        final var result = scope(allocation, action, Role.CALLBACK); checkpoint(); return result;
    }
    synchronized Scope uiMemoryActor(Allocation allocation,Operation action,OwnedContentJournal.UiHolder holder) {
        mutable(allocation);current(action);
        require(allocation.kind==Kind.PIXEL_WORKSPACE && holder!=null && OwnedContentJournal.uiPolicy(holder.policy),Reason.INVALID);
        final var result=scope(allocation,action,Role.CALLBACK,holder);checkpoint();return result;
    }
    synchronized void expandWorkspace(Allocation allocation, long maximum) {
        mutable(allocation); current(allocation.operation);
        require(allocation.kind == Kind.PIXEL_WORKSPACE && !allocation.writerClaimed && !allocation.sealed
                && !workerPins(allocation) && maximum >= allocation.charged, Reason.INVALID);
        roomPending(allocation.kind,maximum-allocation.charged);
        pendingBytes += maximum - allocation.charged; allocation.charged = maximum; checkpoint();
    }
    synchronized WorkerToken spawnPixels(Operation action, Allocation source, Allocation copy, Allocation output,
            java.util.UUID boot, int ordinal, int width, int height, int imageLength, byte[] imageDigest, Scope parentMemory) {
        current(action); require(worker == null, Reason.BUSY); mutable(source); mutable(copy); mutable(output);
        require(source.kind == Kind.SELECTED_POST && source.operation != action && source.sealed && source.fileOpened
                && source.scopes.isEmpty() && copy.operation == action && output.operation == action
                && copy.kind == Kind.PIXEL_WORKSPACE && output.kind == Kind.PIXEL_PLANE
                && !copy.writerClaimed && !output.writerClaimed && output.scopes.isEmpty(), Reason.INVALID);
        checkScope(parentMemory);
        require(parentMemory.allocation==copy && parentMemory.role==Role.CALLBACK && parentMemory.holder==null && copy.scopes.size()==1
                && parentMemory.threadId==Thread.currentThread().getId(),Reason.INVALID);
        require(ordinal >= 0 && ordinal < 64 && width >= 1 && height >= 1 && width <= 4096 && height <= 4096
                && (long)width*height <= 4_000_000 && imageLength > 0 && imageLength <= 4*1024*1024
                && imageDigest != null && imageDigest.length == 32 && boot != null, Reason.INVALID);
        require(source.actual>=1 && source.actual<=SelectedPostCodec.MAX_PACKAGE_BYTES && imageLength<=source.actual,Reason.INVALID);
        require(copy.charged>=OwnedContentJournal.pixelWorkspaceBytes(source.actual,imageLength,width,height),Reason.LIMIT);
        require(output.charged >= 4L*width*height, Reason.LIMIT);
        worker = new OwnedContentJournal.Worker(OwnedContentJournal.WorkerKind.PIXELS, mint(), action.id, action.generation,
                source.id, copy.id, output.id, source.actual, source.digest,
                OwnedContentJournal.WorkerPhase.SPAWN_PENDING, false, java.util.UUID.randomUUID(),
                new java.util.UUID(0,0), boot, 0, 0).pixels(ordinal,width,height,imageLength,imageDigest);
        // Atomic ownership handoff: no instant where these parent buffers are unpinned.
        parentMemory.closed=true;copy.scopes.remove(parentMemory);scopeCount--;
        checkpoint(); return new WorkerToken(this,worker.id);
    }
    synchronized Scope writer(Allocation allocation) {
        mutable(allocation); current(allocation.operation);
        require(allocation.kind != Kind.INBOUND_WORKSPACE && allocation.kind != Kind.INBOUND_QUARANTINE, Reason.INVALID);
        require(!workerPins(allocation), Reason.BUSY);
        require(!allocation.writerClaimed && !allocation.sealed, Reason.STALE);
        final var scope = scope(allocation, allocation.operation, Role.WRITER);
        allocation.writerClaimed = true;
        checkpoint(); return scope;
    }
    synchronized Scope reader(Allocation allocation, Operation action) {
        mutable(allocation); current(action);
        require(allocation.sealed, Reason.STALE);
        final var scope = scope(allocation, action, Role.READER);
        checkpoint(); return scope;
    }
    /**
     * Register before scheduling/entering a callback. Close only after it returns,
     * or after positively removing it from a queue that cannot invoke it later.
     * Parent closure/cancellation cannot retire the separately registered callback.
     */
    synchronized Scope callback(Scope parent) {
        checkScope(parent);
        require(parent.role != Role.CALLBACK, Reason.INVALID);
        final var scope = scope(parent.allocation, parent.operation, Role.CALLBACK);
        checkpoint(); return scope;
    }
    private Scope scope(Allocation allocation,Operation operation,Role role) {return scope(allocation,operation,role,null);}
    private Scope scope(Allocation allocation,Operation operation,Role role,OwnedContentJournal.UiHolder holder) {
        require(scopeCount < SCOPE_LIMIT, Reason.LIMIT);
        final var scope = new Scope(this, allocation, operation, role, mint(), Thread.currentThread().getId(),holder);
        allocation.scopes.add(scope); scopeCount++;
        return scope;
    }
    synchronized Write beginWrite(Scope writer, long maximum) {
        checkScope(writer); require(writer.role == Role.WRITER, Reason.INVALID);
        require(maximum > 0, Reason.INVALID);
        final var allocation = writer.allocation;
        require(allocation.pendingWrite == null, Reason.BUSY);
        require(maximum <= allocation.charged - allocation.actual, Reason.LIMIT);
        final var write = new Write(this, writer, maximum);
        allocation.pendingWrite = write;
        checkpoint(); return write;
    }
    private synchronized void completeWrite(Write write, long count) {
        knownWrite(write);
        require(count >= 0 && count <= write.maximum, Reason.INVALID);
        final var allocation = write.writer.allocation;
        // No current-epoch/action check: already granted writes can finish late and must be charged.
        require(count <= allocation.charged - allocation.actual, Reason.LIMIT);
        allocation.actual += count;
        allocation.pendingWrite = null; write.finished = true;
        checkpoint();
    }
    private synchronized void abandonWrite(Write write) {
        if (write.finished) return;
        knownWrite(write);
        final var allocation = write.writer.allocation;
        allocation.pendingWrite = null; write.finished = true;
        allocation.uncertainWrite = true; allocation.tombstone = true;
        // The journal requires inbound output/control tombstones to agree with
        // the worker's cancelled state in this SAME durable checkpoint.
        if(worker!=null && worker.kind==OwnedContentJournal.WorkerKind.INBOUND && worker.output==allocation.id)
            retireWorkerState(worker);
        checkpoint();
    }
    private void knownWrite(Write write) {
        require(write != null && write.ledger == this && !write.finished, Reason.STALE);
        knownScope(write.writer);
        require(write.writer.allocation.pendingWrite == write, Reason.STALE);
    }
    private synchronized void checkScope(Scope scope) {
        knownScope(scope); mutable(scope.allocation); current(scope.operation);
    }
    private void knownScope(Scope scope) {
        require(scope != null && scope.ledger == this && !scope.closed, Reason.STALE);
        known(scope.allocation);
        require(scope.allocation.scopes.contains(scope), Reason.STALE);
    }
    private synchronized void closeScope(Scope scope) {
        if (scope.closed) return;
        knownScope(scope);
        require(scope.role != Role.WRITER || scope.allocation.pendingWrite == null, Reason.BUSY);
        scope.closed = true; scope.allocation.scopes.remove(scope); scopeCount--; checkpoint();
    }
    /** Accounting seal only: caller still owes exact-byte/close/sync/hash/persistence validation. */
    synchronized void sealAccounting(Allocation allocation) {
        mutable(allocation); current(allocation.operation);
        require(allocation.kind != Kind.INBOUND_WORKSPACE && allocation.kind != Kind.INBOUND_QUARANTINE, Reason.INVALID);
        if (allocation.sealed) return;
        require(allocation.writerClaimed, Reason.STALE);
        require(allocation.scopes.isEmpty() && allocation.pendingWrite == null, Reason.BUSY);
        require(!allocation.uncertainWrite, Reason.STALE);
        require(journal == null || allocation.fileOpened, Reason.STALE);
        final long unused = allocation.charged - allocation.actual;
        pendingBytes -= unused;
        if (allocation.kind == Kind.THUMBNAIL) thumbnailBytes -= unused;
        allocation.charged = allocation.actual; allocation.sealed = true; checkpoint();
    }
    /**
     * Model a pending-to-library budget transfer, not Keep/scan/confirmation.
     * There is deliberately no content/file/visible item returned by this method.
     */
    synchronized RetainedAccounting accountRetained(Allocation allocation) {
        return accountRetainedGroup(allocation);
    }
    /** Atomic complete-item accounting only; there is no content or Keep authority. */
    synchronized RetainedAccounting accountRetainedGroup(Allocation... members) {
        return accountGroup(false, members);
    }
    /** Product owner only, after exact immutable review; one journal publication. */
    synchronized void publishLibraryItem(Allocation item) { accountGroup(true, item); }
    private RetainedAccounting accountGroup(boolean publish, Allocation... members) {
        require(members != null && members.length > 0 && members.length <= ALLOCATION_LIMIT, Reason.INVALID);
        final var exact = new LinkedHashSet<Allocation>();
        RetainedAccounting retained = null;
        Operation operation = null;
        long total = 0;
        int roots = 0;
        for (final var allocation : members) {
            mutable(allocation); current(allocation.operation);
            require(exact.add(allocation), Reason.INVALID);
            if (operation == null) operation = allocation.operation;
            require(operation == allocation.operation, Reason.INVALID);
            if (allocation.kind == Kind.SELECTED_POST || allocation.kind == Kind.RAW_PAGE) roots++;
            else require(allocation.kind == Kind.METADATA || allocation.kind == Kind.DERIVATIVE, Reason.INVALID);
            require(allocation.sealed, Reason.STALE);
            require(!workerPins(allocation) && (allocation.kept || allocation.scopes.isEmpty()), Reason.BUSY);
            room(total, allocation.charged, keptLimit(policyVersion)); total += allocation.charged;
            if (allocation.kept) {
                if (retained == null) retained = allocation.retained;
                require(retained == allocation.retained, Reason.STALE);
            }
        }
        require(roots == 1, Reason.INVALID);
        if (retained != null) {
            for (final var allocation : members) require(allocation.retained == retained, Reason.STALE);
            for (final var allocation : allocations)
                if (allocation.retained == retained) require(exact.contains(allocation), Reason.STALE);
            if (publish) for (final var allocation : members) require(allocation.published, Reason.STALE);
            return retained;
        }
        room(keptBytes, total, keptLimit(policyVersion)); require(keptItems < KEPT_ITEM_LIMIT, Reason.LIMIT);
        retained = new RetainedAccounting(mint());
        for (final var allocation : members) {
            allocation.kept = true; allocation.retained = retained;
            if (publish) allocation.published = true;
        }
        pendingBytes -= total; keptBytes += total; keptItems++;
        checkpoint(); return retained;
    }
    /** Immutable durable-worker token held only by this ledger/store epoch. */
    static final class WorkerToken {
        private final OwnedContentLedger ledger;
        private final long id;
        private WorkerToken(OwnedContentLedger ledger, long id) { this.ledger = ledger; this.id = id; }
    }
    // Policy allowance, not proof of complete platform/network workspace containment.
    static final long TRANSFER_WORKING_BYTES = 2L * 1024 * 1024;
    static final int INBOUND_WRITER_BYTES = 32768;
    static final long INBOUND_CONTROL_BYTES = TRANSFER_WORKING_BYTES + INBOUND_WRITER_BYTES;
    static final class InboundReservation {
        final WorkerToken worker;
        final Allocation control;
        private InboundReservation(WorkerToken worker,Allocation control) { this.worker=worker;this.control=control; }
    }
    synchronized InboundReservation reserveInbound(Operation action,java.util.UUID boot) {
        current(action);require(worker==null,Reason.BUSY);
        require(boot!=null && boot.version()==4 && boot.variant()==2,Reason.INVALID);
        require(allocations.size()<ALLOCATION_LIMIT && nextIdentity<Long.MAX_VALUE-2,Reason.LIMIT);
        roomPending(Kind.INBOUND_WORKSPACE,controlBytes());
        final var control=new Allocation(this,action,Kind.INBOUND_WORKSPACE,controlBytes(),nextIdentity);
        final var admitted=new LinkedHashSet<>(allocations);admitted.add(control);
        final var next=new OwnedContentJournal.Worker(OwnedContentJournal.WorkerKind.INBOUND,nextIdentity+1,
                action.id,action.generation,0,control.id,0,0,new byte[32],OwnedContentJournal.WorkerPhase.SPAWN_PENDING,
                false,java.util.UUID.randomUUID(),new java.util.UUID(0,0),boot,0,0)
                .inbound(OwnedContentJournal.InboundStage.CONTROL,0,0,new byte[32]);
        final var reservation=new InboundReservation(new WorkerToken(this,next.id),control);
        allocations=admitted;pendingBytes+=controlBytes();nextIdentity+=2;worker=next;checkpoint();return reservation;
    }
    private Allocation inboundAllocation(long id) {
        for(final var a:allocations) if(a.id==id) return a;
        throw new Refused(Reason.STALE);
    }
    private OwnedContentJournal.Worker registeredInbound(WorkerToken token) {
        admit();final var w=worker(token);
        require(w.kind==OwnedContentJournal.WorkerKind.INBOUND && !w.cancelled
                && w.phase==OwnedContentJournal.WorkerPhase.REGISTERED,Reason.STALE);
        final var control=inboundAllocation(w.copy);mutable(control);current(control.operation);
        require(control.operation.id==w.operation && control.operation.generation==w.generation,Reason.STALE);
        return w;
    }
    /** Immutable original CONTROL correlation only; no payload, completion or retirement grant. */
    synchronized OwnedContentJournal.Worker registeredInboundControl(WorkerToken token) {
        final var w=registeredInbound(token);
        require(w.inboundStage==OwnedContentJournal.InboundStage.CONTROL,Reason.STALE);
        return w;
    }
    static final long INBOUND_STORAGE_FIXED_BYTES=2L*INBOUND_WRITER_BYTES+32768;
    synchronized void reserveInboundStorageProfile(WorkerToken token) {
        final var w=registeredInboundControl(token);final var control=inboundAllocation(w.copy);
        require(control.charged==controlBytes(),Reason.STALE);
        roomPending(Kind.INBOUND_WORKSPACE,INBOUND_STORAGE_FIXED_BYTES);
        control.charged+=INBOUND_STORAGE_FIXED_BYTES;pendingBytes+=INBOUND_STORAGE_FIXED_BYTES;checkpoint();
    }
    synchronized OwnedContentJournal.Worker currentInboundWorker(WorkerToken token) {return registeredInbound(token);}
    synchronized Allocation acceptInboundStorage(WorkerToken token,long declared) {
        final var w=registeredInboundControl(token);final var control=inboundAllocation(w.copy);
        require(control.charged==controlBytes()+INBOUND_STORAGE_FIXED_BYTES,Reason.STALE);
        require(declared>=0 && declared<=payloadLimit(Kind.INBOUND_QUARANTINE,policyVersion),Reason.LIMIT);
        require(allocations.size()<ALLOCATION_LIMIT && nextIdentity<Long.MAX_VALUE-1,Reason.LIMIT);
        final long chunks=(declared+INBOUND_WRITER_BYTES-1)/INBOUND_WRITER_BYTES;
        final long copies=2*chunks*INBOUND_WRITER_BYTES+1024*chunks;
        roomPending(Kind.INBOUND_QUARANTINE,declared+copies);
        final var output=new Allocation(this,control.operation,Kind.INBOUND_QUARANTINE,declared,nextIdentity);
        final var admitted=new LinkedHashSet<>(allocations);admitted.add(output);
        final var next=w.inbound(OwnedContentJournal.InboundStage.ACCEPTED,output.id,declared,new byte[32]);
        allocations=admitted;control.charged+=copies;pendingBytes+=declared+copies;nextIdentity++;worker=next;checkpoint();return output;
    }
    synchronized Allocation acceptInbound(WorkerToken token,long declared) {
        final var w=registeredInbound(token);
        require(w.inboundStage==OwnedContentJournal.InboundStage.CONTROL,Reason.STALE);
        require(declared>=0 && declared<=payloadLimit(Kind.INBOUND_QUARANTINE,policyVersion),Reason.LIMIT);
        require(allocations.size()<ALLOCATION_LIMIT && nextIdentity<Long.MAX_VALUE-1,Reason.LIMIT);
        roomPending(Kind.INBOUND_QUARANTINE,declared);
        final var control=inboundAllocation(w.copy);
        final var output=new Allocation(this,control.operation,Kind.INBOUND_QUARANTINE,declared,nextIdentity);
        final var admitted=new LinkedHashSet<>(allocations);admitted.add(output);
        final var next=w.inbound(OwnedContentJournal.InboundStage.ACCEPTED,output.id,declared,new byte[32]);
        allocations=admitted;pendingBytes+=declared;nextIdentity++;worker=next;checkpoint();return output;
    }
    synchronized Scope inboundArena(WorkerToken token) {
        final var w=registeredInbound(token);
        require(w.inboundStage==OwnedContentJournal.InboundStage.ACCEPTED,Reason.STALE);
        final var control=inboundAllocation(w.copy);require(control.scopes.isEmpty(),Reason.BUSY);
        final var result=scope(control,control.operation,Role.CALLBACK);checkpoint();return result;
    }
    synchronized Scope inboundWriter(WorkerToken token) {
        final var w=registeredInbound(token);require(w.inboundStage==OwnedContentJournal.InboundStage.ACCEPTED,Reason.STALE);
        final var output=inboundAllocation(w.output);mutable(output);current(output.operation);
        require(!output.writerClaimed && !output.sealed,Reason.STALE);
        final var result=scope(output,output.operation,Role.WRITER);output.writerClaimed=true;checkpoint();return result;
    }
    synchronized boolean inboundActorsRetired(WorkerToken token) {
        final var original=worker(token);require(original.kind==OwnedContentJournal.WorkerKind.INBOUND,Reason.INVALID);
        for(final var a:allocations)if(original.pins(a.id))
            if(!a.scopes.isEmpty() || a.pendingWrite!=null)return false;
        return true;
    }
    synchronized Allocation inboundOutput(WorkerToken token) {
        final var w=registeredInbound(token);require(w.inboundStage!=OwnedContentJournal.InboundStage.CONTROL,Reason.STALE);
        return inboundAllocation(w.output);
    }
    synchronized Operation inboundAction(WorkerToken token) {
        final var w=registeredInbound(token);return inboundAllocation(w.copy).operation;
    }
    synchronized void checkInboundWriter(WorkerToken token,Allocation allocation) {
        final var w=registeredInbound(token);require(w.output==allocation.id && w.inboundStage==OwnedContentJournal.InboundStage.ACCEPTED,Reason.STALE);
        mutable(allocation);current(allocation.operation);
    }
    synchronized void sealInbound(WorkerToken token,Allocation allocation,byte[] digest) {
        checkInboundWriter(token,allocation);final var w=worker(token);
        require(digest!=null && digest.length==32 && allocation.writerClaimed && allocation.fileOpened
                && allocation.actual==w.length && allocation.charged==w.length && !allocation.uncertainWrite,Reason.STALE);
        require(allocation.scopes.isEmpty() && allocation.pendingWrite==null,Reason.BUSY);
        allocation.digest=digest.clone();allocation.sealed=true;
        worker=w.inbound(OwnedContentJournal.InboundStage.STAGED,w.output,w.length,digest);checkpoint();
    }
    static final class TransferReservation {
        final WorkerToken worker;
        final Allocation nativeCopy, javaScratch;
        private TransferReservation(WorkerToken worker, Allocation nativeCopy, Allocation javaScratch) {
            this.worker = worker; this.nativeCopy = nativeCopy; this.javaScratch = javaScratch;
        }
    }
    /** One checkpoint before any consumer/read/allocation grant; the original is already charged. */
    synchronized TransferReservation reserveTransfer(Operation action, Allocation source, java.util.UUID boot) {
        current(action); mutable(source); require(worker == null, Reason.BUSY);
        require(action != source.operation && source.scopes.isEmpty() && source.pendingWrite == null
                && source.cleanup == null, Reason.BUSY);
        require((source.kind == Kind.SELECTED_POST || source.kind == Kind.RAW_PAGE || source.kind == Kind.GENERIC_FILE || source.kind == Kind.INBOUND_QUARANTINE)
                && source.sealed && source.fileOpened && !source.uncertainWrite
                && source.actual <= payloadLimit(source.kind,policyVersion), Reason.INVALID);
        require(boot != null && boot.version() == 4 && boot.variant() == 2, Reason.INVALID);
        require(allocations.size() <= ALLOCATION_LIMIT - 2 && nextIdentity < Long.MAX_VALUE - 3, Reason.LIMIT);
        final long copyBytes = Math.max(1, source.actual); // Explicit empty-source reservation sentinel.
        final long scratchBytes = copyBytes + workingBytes(policyVersion);
        roomPending(Kind.TRANSFER_COPY,copyBytes+scratchBytes);
        // Prepare bounded metadata before mutating any admitted state, including ID exhaustion/allocation failures.
        final var copy = new Allocation(this, action, Kind.TRANSFER_COPY, copyBytes, nextIdentity);
        final var scratch = new Allocation(this, action, Kind.TRANSFER_SCRATCH, scratchBytes, nextIdentity + 1);
        final var admitted = new LinkedHashSet<>(allocations); admitted.add(copy); admitted.add(scratch);
        final var nextWorker = new OwnedContentJournal.Worker(OwnedContentJournal.WorkerKind.TRANSFER,
                nextIdentity + 2, action.id, action.generation, source.id, copy.id, scratch.id, source.actual, source.digest,
                OwnedContentJournal.WorkerPhase.SPAWN_PENDING, false, java.util.UUID.randomUUID(),
                new java.util.UUID(0, 0), boot, 0, 0);
        final var reservation = new TransferReservation(new WorkerToken(this, nextWorker.id), copy, scratch);
        allocations = admitted; pendingBytes += copyBytes + scratchBytes; nextIdentity += 3; worker = nextWorker;
        checkpoint(); // Failure retains full conservative charge and returns no authority.
        return reservation;
    }
    synchronized WorkerToken spawnPending(Operation operation, Allocation source, Allocation copy,
            Allocation output, java.util.UUID boot) {
        current(operation); require(worker == null, Reason.BUSY);
        for (final var a : new Allocation[]{source, copy, output}) {
            mutable(a); require(a.operation == operation && !a.kept && a.scopes.isEmpty()
                    && a.pendingWrite == null && a.cleanup == null, Reason.BUSY);
        }
        require(source != copy && source != output && copy != output, Reason.INVALID);
        require(source.kind == Kind.SOURCE_RASTER && copy.kind == Kind.DECODED_PART
                && output.kind == Kind.DERIVATIVE, Reason.INVALID);
        require(source.sealed && source.fileOpened && source.actual <= 4L * 1024 * 1024
                && !source.uncertainWrite && !copy.writerClaimed && !output.writerClaimed
                && copy.charged >= source.actual, Reason.INVALID);
        require(boot != null && boot.version() == 4 && boot.variant() == 2, Reason.INVALID);
        worker = new OwnedContentJournal.Worker(mint(), operation.id, operation.generation,
                source.id, copy.id, output.id, source.actual, source.digest,
                OwnedContentJournal.WorkerPhase.SPAWN_PENDING, false, java.util.UUID.randomUUID(),
                new java.util.UUID(0, 0), boot, 0, 0);
        checkpoint(); // Must return BEFORE any bind/grant. Failure returns no token.
        return new WorkerToken(this, worker.id);
    }
    synchronized OwnedContentJournal.Worker worker(WorkerToken token) {
        require(token != null && token.ledger == this && worker != null && token.id == worker.id, Reason.STALE);
        return worker;
    }
    synchronized void registerWorker(WorkerToken token, java.util.UUID incarnation, long pid, long ticks) {
        admit(); final var w = worker(token);
        require(!w.cancelled && w.phase == OwnedContentJournal.WorkerPhase.SPAWN_PENDING, Reason.STALE);
        for (final var a : allocations) if (w.pins(a.id)) {
            mutable(a);
            if (w.kind == OwnedContentJournal.WorkerKind.RASTER || a.id != w.source) current(a.operation);
        }
        require(incarnation != null && incarnation.version() == 4 && incarnation.variant() == 2
                && pid > 0 && pid <= Integer.MAX_VALUE && ticks > 0, Reason.INVALID);
        worker = w.change(OwnedContentJournal.WorkerPhase.REGISTERED, false, incarnation, pid, ticks);
        checkpoint();
    }
    /** Exact successful operation only. All delegated input actors must already have closed. */
    synchronized OwnedContentJournal.Worker completingWorker(WorkerToken token) {
        admit(); final var w = worker(token);
        require(w.phase == OwnedContentJournal.WorkerPhase.REGISTERED && !w.cancelled, Reason.STALE);
        if(w.kind==OwnedContentJournal.WorkerKind.INBOUND) {
            require(w.inboundStage==OwnedContentJournal.InboundStage.STAGED,Reason.STALE);
            final var control=inboundAllocation(w.copy);final var output=inboundAllocation(w.output);
            for(final var a:new Allocation[]{control,output}) {
                mutable(a);current(a.operation);
                require(a.scopes.isEmpty() && a.pendingWrite==null && !a.uncertainWrite,Reason.BUSY);
            }
            require(control.kind==Kind.INBOUND_WORKSPACE && output.kind==Kind.INBOUND_QUARANTINE
                    && output.sealed && output.fileOpened && output.actual==w.length
                    && java.security.MessageDigest.isEqual(output.digest,w.digest()),Reason.STALE);
            return w;
        }
        int pins = 0;
        for (final var a : allocations) if (w.pins(a.id)) {
            mutable(a);
            if (w.kind == OwnedContentJournal.WorkerKind.RASTER || a.id != w.source) {
                current(a.operation);
                require(a.operation.id == w.operation && a.operation.generation == w.generation, Reason.STALE);
            }
            require(a.scopes.isEmpty() && a.pendingWrite == null && !a.uncertainWrite, Reason.BUSY);
            if (a.id == w.source) {
                require(a.sealed && a.fileOpened && a.actual == w.length
                        && java.security.MessageDigest.isEqual(a.digest, w.digest()), Reason.STALE);
            } else require(!a.writerClaimed && !a.sealed, Reason.STALE);
            pins++;
        }
        require(pins == 3, Reason.STALE);
        return w;
    }
    /** Store only, after exact trusted retirement proof and immutable snapshot revalidation. */
    synchronized void completedWorker(WorkerToken token, OwnedContentJournal.Worker expected) {
        final var w = completingWorker(token);
        require(w == expected, Reason.STALE);
        worker = null;
        try { checkpoint(); } // Removal must be durable before any same-operation writer permission.
        catch (RuntimeException | Error failure) {
            // Add only conservative pins. Checkpoint's blocked owner/allocations remain terminal.
            worker = w;
            throw failure;
        }
    }
    synchronized void retiringWorker(WorkerToken token) {
        admit(); final var w = worker(token);
        require(w.phase != OwnedContentJournal.WorkerPhase.RETIRED, Reason.STALE);
        retireWorkerState(w);checkpoint();
    }
    private void retireWorkerState(OwnedContentJournal.Worker w) {
        worker = w.change(OwnedContentJournal.WorkerPhase.RETIRING, true, w.incarnation, w.pid, w.startTicks);
        for (final var a : allocations) if (a.operation.id == w.operation) {
            a.operation.cancelled = true; if (!a.kept && !a.infrastructure) a.tombstone = true;
        }
    }
    /** Store only, after its trusted independent retirement observation; no callback/close shortcut. */
    synchronized void workerRetired(WorkerToken token) {
        admit(); final var w = worker(token);
        require(w.phase == OwnedContentJournal.WorkerPhase.RETIRING, Reason.STALE);
        if(w.kind==OwnedContentJournal.WorkerKind.INBOUND) for(final var a:allocations) if(w.pins(a.id))
            require(a.scopes.isEmpty() && a.pendingWrite==null,Reason.BUSY); // Parent original arena/FD actors too.
        worker = w.change(OwnedContentJournal.WorkerPhase.RETIRED, true, w.incarnation, w.pid, w.startTicks);
        checkpoint(); // Retired fact first. A failed checkpoint preserves recovery fencing.
        worker = null; checkpoint(); // Only this separate durable checkpoint releases pins.
    }
    private boolean workerPins(Allocation a) { return worker != null && worker.pins(a.id); }
    synchronized void cancel(Operation operation) {
        sameEpoch(operation);
        if (operation.cancelled) return;
        operation.cancelled = true;
        boolean sourceCancelled = false;
        if (worker != null && worker.kind != OwnedContentJournal.WorkerKind.RASTER)
            for (final var a : allocations) if (a.id == worker.source && a.operation == operation) sourceCancelled = true;
        if (worker != null && (worker.operation == operation.id || sourceCancelled)) {
            worker = worker.change(OwnedContentJournal.WorkerPhase.RETIRING, true,
                    worker.incarnation, worker.pid, worker.startTicks);
            for (final var a : allocations) if (a.operation.id == worker.operation) {
                a.operation.cancelled = true;
                if (!a.kept && !a.infrastructure) a.tombstone = true;
            }
        }
        for (final var allocation : allocations) {
            if (allocation.operation == operation && !allocation.kept) allocation.tombstone = true;
        }
        checkpoint();
    }
    /** Higher layer owes explicit kept-item Delete confirmation. This only fences accounting. */
    synchronized void discard(Allocation allocation) {
        known(allocation); admit(); require(!allocation.infrastructure, Reason.INVALID);
        final var members = groupMembers(allocation);
        for (final var member : members) if (workerPins(member)) {
            if (worker.kind != OwnedContentJournal.WorkerKind.RASTER) retiringWorker(new WorkerToken(this, worker.id));
            else cancel(member.operation);
            break; // One worker slot; all affected group members are invalidated below.
        }
        for (final var member : members) member.tombstone = true;
        checkpoint();
    }
    synchronized Cleanup beginCleanup(Allocation allocation) {
        known(allocation); admit();
        require(!allocation.infrastructure, Reason.INVALID);
        require(!allocation.blocked, Reason.RECOVERY_BLOCKED);
        require(allocation.tombstone, Reason.STALE);
        require(!workerPins(allocation) && allocation.scopes.isEmpty() && allocation.pendingWrite == null && allocation.cleanup == null, Reason.BUSY);
        allocation.cleanup = new Cleanup(this, allocation);
        checkpoint(); return allocation.cleanup;
    }
    private synchronized void finishCleanup(Cleanup cleanup) {
        knownCleanup(cleanup); admit();
        final var allocation = cleanup.allocation;
        require(!allocation.blocked, Reason.RECOVERY_BLOCKED);
        require(allocation.scopes.isEmpty() && allocation.pendingWrite == null, Reason.BUSY);
        if (allocation.kept) {
            keptBytes -= allocation.charged;
            boolean other = false;
            for (final var member : allocations)
                if (member != allocation && member.retained == allocation.retained) other = true;
            if (!other) keptItems--;
        }
        else {
            pendingBytes -= allocation.charged;
            if (allocation.kind == Kind.THUMBNAIL) thumbnailBytes -= allocation.charged;
        }
        cleanup.finished = true; allocation.cleanup = null; allocations.remove(allocation); checkpoint();
    }
    private synchronized void failCleanup(Cleanup cleanup) {
        if (cleanup.finished) return;
        knownCleanup(cleanup);
        cleanup.finished = true; cleanup.allocation.cleanup = null; cleanup.allocation.cleanupFailed = true; checkpoint();
    }
    private void knownCleanup(Cleanup cleanup) {
        require(cleanup != null && cleanup.ledger == this && !cleanup.finished, Reason.STALE);
        known(cleanup.allocation);
        require(cleanup.allocation.cleanup == cleanup, Reason.STALE);
    }
    /** Missing actor/incarnation/descriptor proof: no caller boolean can unblock recovery. */
    synchronized void unknownRetirement(Allocation allocation) {
        known(allocation); allocation.blocked = true; recoveryBlocked = true; checkpoint();
    }
    synchronized void ownerLost(Epoch requested) {
        require(requested == epoch, Reason.STALE);
        if (worker != null && worker.kind != OwnedContentJournal.WorkerKind.RASTER && !worker.cancelled) {
            worker = worker.change(OwnedContentJournal.WorkerPhase.RETIRING, true,
                    worker.incarnation, worker.pid, worker.startTicks);
            for (final var allocation : allocations)
                if (allocation.operation.id == worker.operation) allocation.operation.cancelled = true;
        }
        ownerAlive = false; recoveryBlocked = true;
        for (final var allocation : allocations) {
            allocation.blocked = true;
            if (!allocation.kept && !allocation.infrastructure) allocation.tombstone = true;
        }
        checkpoint();
    }
    synchronized void fileOpened(Allocation allocation, long device, long inode) {
        mutable(allocation); current(allocation.operation);
        require(allocation.writerClaimed && !allocation.fileOpened && device >= 0 && inode > 0, Reason.STALE);
        allocation.device = device; allocation.inode = inode; allocation.fileOpened = true; checkpoint();
    }
    synchronized void sealStored(Allocation allocation, byte[] digest) {
        mutable(allocation); require(allocation.kind != Kind.INBOUND_WORKSPACE && allocation.kind != Kind.INBOUND_QUARANTINE, Reason.INVALID);
        require(digest != null && digest.length == 32, Reason.INVALID);
        if (allocation.sealed) { require(Arrays.equals(allocation.digest, digest), Reason.STALE); return; }
        allocation.digest = digest.clone(); sealAccounting(allocation);
    }
    synchronized long[] optionalFileIdentity(Allocation allocation) {
        known(allocation);
        return allocation.fileOpened ? new long[]{allocation.device, allocation.inode} : null;
    }
    /** Exact immutable stored identity for the existing current-action reader seam. */
    static final class StoredIdentity {
        final Kind kind;
        final boolean legacyRaw;
        final long allocation, sourceOperation, sourceGeneration, device, inode, length;
        private final byte[] digest;
        private StoredIdentity(Allocation value) {
            kind = value.kind;legacyRaw=value.legacyRaw;
            allocation = value.id; sourceOperation = value.operation.id; sourceGeneration = value.operation.generation;
            device = value.device; inode = value.inode; length = value.actual; digest = value.digest.clone();
        }
        byte[] digest() { return digest.clone(); }
    }
    synchronized void checkStoredIdentityCurrent(Allocation allocation, Operation action) {
        mutable(allocation); current(action);
        require(allocation.sealed && allocation.fileOpened && !allocation.uncertainWrite
                && allocation.pendingWrite == null, Reason.STALE);
    }
    synchronized Operation originalRasterOperation(Allocation source) {
        mutable(source);current(source.operation);
        require(source.kind==Kind.SOURCE_RASTER && source.sealed && source.fileOpened && !source.kept,Reason.INVALID);
        require(!workerPins(source) && source.scopes.isEmpty(),Reason.BUSY);
        return source.operation;
    }
    synchronized StoredIdentity storedIdentity(Allocation allocation, Operation action) {
        checkStoredIdentityCurrent(allocation, action);
        return new StoredIdentity(allocation); // Original independently cloned snapshot API.
    }
    synchronized void requireRetiredGroup(Allocation allocation) {
        admit();
        for (final var member : groupMembers(allocation)) {
            require(member.tombstone, Reason.STALE);
            require(!workerPins(member) && member.scopes.isEmpty() && member.pendingWrite == null && member.cleanup == null, Reason.BUSY);
        }
    }
    synchronized Allocation[] groupMembers(Allocation allocation) {
        known(allocation);
        final var members = new ArrayList<Allocation>();
        for (final var member : allocations)
            if (member == allocation || (allocation.retained != null && member.retained == allocation.retained))
                members.add(member);
        return members.toArray(new Allocation[0]);
    }
    synchronized OwnedContentJournal.State durableState() {
        final var entries = new ArrayList<OwnedContentJournal.Entry>();
        final var actors = new ArrayList<OwnedContentJournal.Actor>();
        for (final var a : allocations) {
            int flags = (a.writerClaimed ? 1 : 0) | (a.sealed ? 2 : 0) | (a.kept ? 4 : 0)
                    | (a.tombstone ? 8 : 0) | (a.uncertainWrite ? 16 : 0) | (a.blocked ? 32 : 0)
                    | (a.cleanupFailed ? 64 : 0) | (a.operation.cancelled ? 128 : 0)
                    | (a.infrastructure ? 256 : 0) | (a.fileOpened ? 512 : 0) | (a.cleanup != null ? 1024 : 0)
                    | (a.published ? 2048 : 0) | (a.legacyRaw ? OwnedContentJournal.LEGACY_RAW : 0);
            entries.add(new OwnedContentJournal.Entry(a.id, a.operation.id, a.operation.generation,
                    a.kind.ordinal(), flags, a.charged, a.actual, a.retained == null ? 0 : a.retained.id,
                    a.device, a.inode, a.digest, a.pendingWrite == null ? 0 : a.pendingWrite.maximum));
            for (final var scope : a.scopes)
                actors.add(new OwnedContentJournal.Actor(scope.id, a.id, scope.operation.id,
                        scope.operation.generation, scope.role.ordinal(), scope.threadId, scope.operation.cancelled,scope.holder));
        }
        return new OwnedContentJournal.State(nextIdentity, (ownerAlive ? 1 : 0) | (recoveryBlocked ? 2 : 0) | (cleanClosed ? 4 : 0), entries, actors, worker);
    }
    /** Decode is validated by the journal; this restores charges, NEVER old byte authority. */
    static OwnedContentLedger restoreBlocked(OwnedContentJournal.State state) {return restoreBlocked(state,OwnedContentJournal.GENERIC_SERVICE);}
    static OwnedContentLedger restoreBlocked(OwnedContentJournal.State state,int version) {
        final var ledger = new OwnedContentLedger();ledger.configureProfile(version);
        ledger.worker = state.worker;
        ledger.nextIdentity = state.nextIdentity; ledger.ownerAlive = false; ledger.recoveryBlocked = true;
        final var operations = new HashMap<Long, Operation>();
        final var retained = new HashMap<Long, RetainedAccounting>();
        final var byId = new HashMap<Long, Allocation>();
        for (final var e : state.entries) {
            final var op = operations.computeIfAbsent(e.operation, id -> new Operation(ledger.epoch, id, e.generation));
            op.cancelled = (e.flags & 128) != 0;
            final var a = new Allocation(ledger, op, Kind.values()[e.kind], e.charged, e.id);
            a.actual = e.actual; a.writerClaimed = (e.flags & 1) != 0; a.sealed = (e.flags & 2) != 0;
            a.legacyRaw = (e.flags & OwnedContentJournal.LEGACY_RAW) != 0;
            a.kept = (e.flags & 4) != 0; a.published = (e.flags & 2048) != 0;
            a.tombstone = (e.flags & 8) != 0 || (!a.kept && (e.flags & 256) == 0);
            a.uncertainWrite = (e.flags & 16) != 0 || e.pendingMaximum != 0;
            a.blocked = true; a.cleanupFailed = (e.flags & (64 | 1024)) != 0;
            a.infrastructure = (e.flags & 256) != 0; a.fileOpened = (e.flags & 512) != 0;
            a.device = e.device; a.inode = e.inode; a.digest = e.digest.clone();
            if (a.kept) { a.retained = retained.computeIfAbsent(e.group, RetainedAccounting::new); ledger.keptBytes += a.charged; }
            else { ledger.pendingBytes += a.charged; if (a.kind == Kind.THUMBNAIL) ledger.thumbnailBytes += a.charged; }
            ledger.allocations.add(a); byId.put(a.id, a);
        }
        ledger.keptItems = retained.size();
        for (final var actor : state.actors) {
            final var op = operations.computeIfAbsent(actor.operation,
                    id -> new Operation(ledger.epoch, id, actor.generation));
            op.cancelled = actor.cancelled;
            final var a = byId.get(actor.allocation);
            a.scopes.add(new Scope(ledger, a, op, Role.values()[actor.role], actor.id, actor.thread,actor.holder));
            ledger.scopeCount++;
        }
        return ledger;
    }
    /** Only Store invokes this after its trusted confined-files adapter reconciles the old owner. */
    static OwnedContentLedger restoreConfined(OwnedContentJournal.State state) {return restoreConfined(state,OwnedContentJournal.GENERIC_SERVICE);}
    static OwnedContentLedger restoreConfined(OwnedContentJournal.State state,int version) {
        if (!state.actors.isEmpty() || state.worker != null || state.flags != 1) throw new IllegalArgumentException("Unreconciled state");
        final var ledger = restoreBlocked(state,version);
        ledger.ownerAlive = true; ledger.recoveryBlocked = false;
        for (final var a : ledger.allocations) a.blocked = false;
        return ledger;
    }
    /** After hidden-stage cleanup, charge metadata growth and record legacy
     * Raw provenance in the same checkpoint as the new journal format.
     * Neither intake size nor a caller-supplied filename conveys this bit. */
    synchronized void upgradeProfile(int version) {
        if (OwnedContentJournal.archiveVersion(version) && policyVersion <= OwnedContentJournal.CONFIG_SERVICE) {
            for (var a : allocations)
                if (a.published && a.kept && a.kind==Kind.RAW_PAGE) a.legacyRaw=true;
        }
        configureProfile(version);
        upgradeInfrastructure(OwnedContentJournal.capacity(version));
    }
    synchronized void upgradeInfrastructure(long capacity) {
        admit(); require(worker == null && scopeCount == 0, Reason.INVALID);
        for (final var a : allocations) if (a.infrastructure) {
            require(capacity >= a.charged, Reason.INVALID);
            roomPending(a.kind,capacity-a.charged);
            pendingBytes += capacity - a.charged; a.charged = capacity; if(journal!=null)checkpoint(); return;
        }
        throw new IllegalArgumentException("Missing infrastructure");
    }
    synchronized void attachRecoveredJournal(Journal next) {
        require(journal == null && ownerAlive && !recoveryBlocked && scopeCount == 0, Reason.INVALID);
        journal = next; checkpoint(); // New owner is durable before exposing any token or cleanup.
    }
    synchronized Allocation[] ownedAllocations() {
        admit(); return allocations.stream().filter(a -> !a.infrastructure).toArray(Allocation[]::new);
    }
    synchronized void cleanClose() {
        admit(); require(allocations.size() == 1 && scopeCount == 0 && worker == null, Reason.BUSY);
        final var only = allocations.iterator().next(); require(only.infrastructure, Reason.INVALID);
        ownerAlive = false; cleanClosed = true; checkpoint();
        journal = null; // Terminal old callbacks/cancellation must never overwrite a successor generation.
    }
    synchronized Status status() { return new Status(this); }
    synchronized boolean batchFileWrites(Allocation allocation) {
        known(allocation);
        return archiveDisk(allocation.kind, policyVersion)
                || policyVersion == OwnedContentJournal.CONFIG_SERVICE && allocation.kind == Kind.RAW_PAGE
                || policyVersion >= OwnedContentJournal.CONFIG_SERVICE
                    && (allocation.kind == Kind.GENERIC_FILE || allocation.kind == Kind.INBOUND_QUARANTINE);
    }
    synchronized Usage usage(Allocation allocation) { known(allocation); return new Usage(allocation); }
    private void known(Allocation allocation) {
        require(allocation != null && allocation.ledger == this && allocations.contains(allocation), Reason.STALE);
    }
    private void mutable(Allocation allocation) {
        known(allocation); admit();
        require(!allocation.infrastructure, Reason.INVALID);
        require(!allocation.blocked, Reason.RECOVERY_BLOCKED);
        require(!allocation.tombstone && allocation.cleanup == null, Reason.STALE);
    }
    private void sameEpoch(Operation operation) {
        require(operation != null && operation.epoch == epoch, Reason.STALE);
    }
    private void current(Operation operation) {
        sameEpoch(operation); admit(); require(!operation.cancelled, Reason.STALE);
    }
    private void admit() { require(ownerAlive && !recoveryBlocked, Reason.RECOVERY_BLOCKED); }
    private static void room(long charged, long added, long limit) {
        require(added >= 0 && charged >= 0 && charged <= limit && added <= limit - charged, Reason.LIMIT);
    }
    private static void require(boolean value, Reason reason) { if (!value) throw new Refused(reason); }
}
