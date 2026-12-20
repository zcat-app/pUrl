package crypto.crab.app.purl.model;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;

/**
 * Service-owned cooperative quarantine store. All entry points run off the UI thread.
 * Only Files below touches private paths/descriptors. No provider/native delegation,
 * delegated content reader, preview, scan receipt, library listing, user Keep or Send API exists.
 * Retention here transfers accounting only; a future admitted product owner must
 * supply its own exact-byte scan and confirmation authority before using that seam.
 */
final class OwnedContentStore {
    /** Narrow private-files seam for Android operations and deterministic JVM I/O failures. */
    interface Files {
        default int ownershipVersion() { return OwnedContentJournal.LEGACY_MAIN; }
        default OwnedContentJournal.State reconcile(OwnedContentJournal.Generation old,
                OwnedContentJournal.ProcessIdentity current) throws IOException { throw new IOException("No retirement authority"); }
        /** Actual foreign UI-process heap retirement; default refuses. */
        default void proveUiRetirement(OwnedContentJournal.UiHolder holder,
                OwnedContentJournal.ProcessIdentity current) throws IOException {throw new IOException("No UI retirement authority");}
        /** Trusted authenticated Binder handshake only. Default refuses; no Android worker exists. */
        default WorkerIdentity authenticateWorker(OwnedContentJournal.Worker pending) throws IOException {
            throw new IOException("No authenticated external worker adapter");
        }
        default WorkerIdentity authenticateWorker(OwnedContentJournal.Worker pending, UUID owner) throws IOException {
            return authenticateWorker(pending); // Existing byte-model seam; Android overrides the epoch-bound form.
        }
        /** Trusted local capability only; no consumer-reported workspace ceiling. Default refuses. */
        default void requireFileSpace(long maximum) throws IOException { } // JVM models do not establish free-disk admission.
        default void requireArchiveSpace(long outstanding) throws IOException {
            throw new IOException("No aggregate disk admission");
        }
        default void requireTransferWorkspace(long maximum) throws IOException {
            throw new IOException("No bounded private transfer workspace");
        }
        /** Exact retained authenticated raster endpoint only: lookup, never bind/IPC/grant. */
        default OwnedRasterDerivation.Worker rasterWorker(OwnedContentJournal.Worker registered) throws IOException {
            throw new IOException("No authenticated raster endpoint");
        }
        default AndroidOwnedRasterWorker pixelsWorker(OwnedContentJournal.Worker registered) throws IOException {
            throw new IOException("No authenticated final-pixel endpoint");
        }
        /** Exact worker AND independent helpers/backing-resource retirement, never owner ESRCH. */
        default void proveWorkerRetirement(OwnedContentJournal.Worker worker,
                OwnedContentJournal.ProcessIdentity current) throws IOException {
            throw new IOException("No independent external retirement proof");
        }
        default void closeNamespace() throws IOException { throw new IOException("No close authority"); }
        OwnedContentJournal.ProcessIdentity processIdentity() throws IOException;
        boolean initialize() throws IOException;
        byte[] readCurrent() throws IOException;
        void checkInventory(HashSet<Long> allocations) throws IOException;
        Handle createNext() throws IOException;
        void replaceCurrent() throws IOException;
        void forceDirectory() throws IOException;
        Handle createPayload(long allocation) throws IOException;
        /** Exact journaled payload ceiling; Android enforces it on the physical descriptor. */
        default Handle createPayload(long allocation,long maximum)throws IOException {return createPayload(allocation);}
        default ReadHandle openPayload(long allocation) throws IOException { throw new IOException("No private read adapter"); }
        void removePayload(long allocation, long[] identity, long maximum) throws IOException;
    }
    interface Handle extends AutoCloseable {
        int write(byte[] bytes, int offset, int length) throws IOException;
        long[] identity() throws IOException;
        void force() throws IOException;
        @Override void close() throws IOException;
    }
    /** Private adapter only; no actual descriptor or path crosses this seam. EOF is POSIX zero. */
    interface ReadHandle extends AutoCloseable {
        int read(byte[] bytes, int offset, int length) throws IOException;
        default int readAt(long position,byte[] bytes,int offset,int length) throws IOException {
            throw new IOException("No positioned owned read");
        }
        long[] identity() throws IOException; // device, inode, current length
        /** Compatibility default; actual Android overrides without a fresh backing array. */
        default void checkIdentity(long device, long inode, long length) throws IOException {
            final var actual=identity();
            if(actual==null || actual.length!=3 || actual[0]!=device || actual[1]!=inode || actual[2]!=length)
                throw new IOException("Owned read identity or length changed");
        }
        @Override void close() throws IOException;
    }
    static final int READ_CHUNK_LIMIT = 65536;
    /** Facts returned only by the trusted Files authenticator, never self-reported caller arguments. */
    static final class WorkerIdentity {
        final UUID job, boot, incarnation;
        final long operation, generation, pid, startTicks;
        WorkerIdentity(UUID job, UUID boot, UUID incarnation, long operation, long generation, long pid, long ticks) {
            this.job = job; this.boot = boot; this.incarnation = incarnation;
            this.operation = operation; this.generation = generation; this.pid = pid; this.startTicks = ticks;
        }
    }

    /** Exact returned-byte identity only: no scan, external-worker or publication permission. */
    final class ReadReceipt {
        private final Allocation allocation;
        private final Operation action;
        private final StoredIdentity identity;
        private ReadReceipt(Allocation allocation, Operation action, StoredIdentity identity) {
            this.allocation = allocation; this.action = action; this.identity = identity;
        }
        long allocationId() { return identity.allocation; }
        long sourceOperation() { return identity.sourceOperation; }
        long sourceGeneration() { return identity.sourceGeneration; }
        long actionId() { return action.id; }
        long actionGeneration() { return action.generation; }
        UUID ownerEpoch() { return owner; }
        long length() { return identity.length; }
        byte[] sha256() { return identity.digest(); }
        void checkCurrent() {
            synchronized (OwnedContentStore.this) { ledger.checkStoredIdentityCurrent(allocation, action); }
        }
    }
    static final class Failed extends IllegalStateException {
        Failed(IOException failure) { super("Owned storage blocked or failed", failure); }
    }
    private static final UUID PROCESS = UUID.randomUUID();
    private final Files files;
    private final UUID owner, process;
    private final OwnedContentJournal.ProcessIdentity kernel;
    private final OwnedContentLedger ledger;
    private final java.util.ArrayList<ReceivedContentClassifier> classifications = new java.util.ArrayList<>();
    private boolean recoveredDecision;
    private long sequence;
    private final int version;
    private int journalVersion;
    private InboundWriter activeInbound; // Original buffer/handles retained even after an ambiguous create/close.

    /** Android callers use AndroidOwnedContentFiles.open; this constructor is the JVM seam. */
    OwnedContentStore(Files files) throws IOException {
        this(files, ArchiveLimits.current());
    }

    private final ArchiveLimits limits;
    ArchiveLimits storedLimits() { return limits.stored(); }
    ArchiveLimits admissionLimits() { return limits; }
    OwnedContentStore(Files files, ArchiveLimits limits) throws IOException {
        this.files = files;
        final int domain = files.ownershipVersion();
        this.limits = domain < OwnedContentJournal.CONFIG_SERVICE ? ArchiveLimits.LEGACY : limits;
        if (domain > OwnedContentJournal.CONFIG_SERVICE
                || domain != OwnedContentJournal.CONFIG_SERVICE && limits != ArchiveLimits.current())
            throw new IOException("Unsupported storage profile");
        version = domain == OwnedContentJournal.CONFIG_SERVICE ? limits.version : domain;
        journalVersion = version;
        final var currentProcess = files.processIdentity();
        if (files.initialize()) {
            owner = UUID.randomUUID(); process = PROCESS; kernel = currentProcess;
            ledger = new OwnedContentLedger();ledger.configureProfile(version);
            ledger.infrastructure(OwnedContentJournal.capacity(version));
            ledger.attachJournal(this::commit);
        } else {
            // The sole current record is the only authority. Never read/promote next as fallback.
            final var current = OwnedContentJournal.decode(files.readCurrent());
            if (OwnedContentJournal.archiveVersion(current.version) && current.version > version)
                throw new IOException("Newer archive journal requires its original storage profile");
            owner = current.owner; sequence = current.sequence;
            recoveredDecision=current.version>=OwnedContentJournal.LIBRARY_SERVICE && uncommittedDecision(current.state);
            final var ids = new HashSet<Long>();
            for (final var e : current.state.entries) if ((e.flags & 256) == 0) ids.add(e.id);
            files.checkInventory(ids);
            if ((version == OwnedContentJournal.CAPPED_SERVICE && current.version == OwnedContentJournal.CAPPED_SERVICE)
                    || (version == OwnedContentJournal.WORKER_SERVICE
                    && (current.version == OwnedContentJournal.CAPPED_SERVICE || current.version == OwnedContentJournal.WORKER_SERVICE))
                    || (version == OwnedContentJournal.TRANSFER_SERVICE
                    && (current.version == OwnedContentJournal.CAPPED_SERVICE || current.version == OwnedContentJournal.WORKER_SERVICE
                    || current.version == OwnedContentJournal.TRANSFER_SERVICE))
                    || ((version == OwnedContentJournal.PIXEL_SERVICE || version >= OwnedContentJournal.INBOUND_SERVICE)
                    && current.version >= OwnedContentJournal.CAPPED_SERVICE && current.version <= version)) {
                // Proven capped generations only. Opening old bytes never confers new provenance.
                // Remove no external record on storage-owner death/ESRCH alone. A successful trusted
                // proof must cover this exact worker and all helpers/backing resources, even
                // SPAWN_PENDING/RETIRED records. No automatic bind/replay occurs here.
                OwnedContentJournal.Generation retired = current;
                if (current.state.worker != null) {
                    files.proveWorkerRetirement(current.state.worker, currentProcess);
                    retired = withoutWorker(current);
                }
                for(final var actor:retired.state.actors)if(actor.holder!=null)
                    files.proveUiRetirement(actor.holder,currentProcess);
                retired=withoutUiActors(retired);
                final var reconciled = files.reconcile(retired, currentProcess);
                process = PROCESS; kernel = currentProcess;
                ledger = OwnedContentLedger.restoreConfined(reconciled,current.version);
                if(current.version<OwnedContentJournal.LIBRARY_SERVICE) {
                    // Preserve accepted v3-v7 migration admission/commit cuts: no cleanup or
                    // replacement is permitted merely to make room for a newer metadata domain.
                    ledger.upgradeProfile(version);
                    ledger.attachRecoveredJournal(this::commit);
                    cleanupHidden();
                } else {
                    // v8+ provenance permits a durable same-format recovery owner first.
                    // Retire proven hidden stages before charging the larger foreign-UI journal.
                    journalVersion=current.version;
                    ledger.attachRecoveredJournal(this::commit);
                    cleanupHidden();
                    journalVersion=version;
                    ledger.upgradeProfile(version);
                }
            } else {
                // Valid legacy data stays visible as blocked accounting, with no attached writer journal.
                // Its CLEAN bit, a new process cap or a changed boot cannot promote its provenance.
                process = current.process; kernel = current.kernel;
                ledger = OwnedContentLedger.restoreBlocked(current.state,current.version);
            }
        }
    }
    private static boolean uncommittedDecision(OwnedContentJournal.State state) {
        for(final var entry:state.entries)
            if((entry.flags&4)==0 && (entry.kind==OwnedContentLedger.Kind.RAW_PAGE.ordinal()
                    || entry.kind==OwnedContentLedger.Kind.SELECTED_POST.ordinal() || entry.kind==OwnedContentLedger.Kind.GENERIC_FILE.ordinal() || entry.kind==OwnedContentLedger.Kind.INBOUND_QUARANTINE.ordinal()))return true;
        return false;
    }
    synchronized boolean recoveredDecision(){return recoveredDecision;}
    synchronized boolean hasUncommittedLibraryDecision(){return uncommittedDecision(ledger.durableState());}
    private static OwnedContentJournal.Generation withoutWorker(OwnedContentJournal.Generation g) {
        final var s = g.state;
        return new OwnedContentJournal.Generation(g.version, g.owner, g.process, g.kernel, g.sequence,
                new OwnedContentJournal.State(s.nextIdentity, s.flags, s.entries, s.actors));
    }
    private static OwnedContentJournal.Generation withoutUiActors(OwnedContentJournal.Generation g) {
        final var s=g.state;final var actors=new java.util.ArrayList<OwnedContentJournal.Actor>();
        for(final var actor:s.actors)if(actor.holder==null)actors.add(actor);
        return new OwnedContentJournal.Generation(g.version,g.owner,g.process,g.kernel,g.sequence,
            new OwnedContentJournal.State(s.nextIdentity,s.flags,s.entries,actors,s.worker));
    }
    private void commit(OwnedContentLedger source) {
        try {
            if (sequence == Long.MAX_VALUE) throw new IOException("Owned generation exhausted");
            final var bytes = OwnedContentJournal.encode(new OwnedContentJournal.Generation(
                    journalVersion, owner, process, kernel, sequence + 1, source.durableState()));
            try (final var next = files.createNext()) {
                int offset = 0;
                while (offset < bytes.length) {
                    final int written = next.write(bytes, offset, bytes.length - offset);
                    if (written <= 0 || written > bytes.length - offset) throw new IOException("Invalid metadata write");
                    offset += written;
                }
                next.force();
            }
            files.replaceCurrent();
            files.forceDirectory();
            sequence++;
        } catch (IOException failure) { throw new Failed(failure); }
    }
    synchronized Operation operation() {
        return OwnedContentJournal.archiveVersion(version) ? operation(limits) : ledger.operation(ledger.epoch());
    }
    synchronized Operation operation(ArchiveLimits frozen) {
        return ledger.operation(ledger.epoch(), frozen);
    }
    private void requireSpace(long additional, Allocation startingWriter) throws IOException {
        if (OwnedContentJournal.archiveVersion(version)) {
            if (additional < 0 || additional > GENERAL_PENDING_LIMIT) throw new IOException("Disk reservation range");
            files.requireArchiveSpace(Math.addExact(ledger.outstandingFileBytes(startingWriter), additional));
        }
    }
    synchronized Operation nextGeneration(Operation previous) { return ledger.nextGeneration(previous); }
    synchronized Allocation reserve(Operation operation, Kind kind, long maximum) {
        if(kind==Kind.GENERIC_FILE && version<OwnedContentJournal.GENERIC_SERVICE)throw new IllegalArgumentException("Generic source requires v11 provenance");
        try {
            if (OwnedContentJournal.archiveVersion(version) && fileReservation(kind)) {
                requirePayloadLength(maximum, payloadLimit(kind, version));
                requireSpace(maximum, null);
            } else if (kind == Kind.GENERIC_FILE) files.requireFileSpace(maximum);
        } catch (IOException failure) { throw new Failed(failure); }
        return ledger.reserve(operation, kind, maximum);
    }
    /** Durable spawn permission only; no source bytes, bind implementation or DECODE grant. */
    synchronized WorkerToken spawnPending(Operation operation, Allocation source, Allocation copy, Allocation output) {
        if (version != OwnedContentJournal.WORKER_SERVICE && version != OwnedContentJournal.TRANSFER_SERVICE
                && version != OwnedContentJournal.PIXEL_SERVICE && version < OwnedContentJournal.INBOUND_SERVICE)
            throw new IllegalStateException("No worker journal provenance");
        return ledger.spawnPending(operation, source, copy, output, kernel.boot);
    }
    /** Durable copy reservations/worker intent only; no reading, spawning, native or Send grant. */
    synchronized TransferReservation reserveTransfer(Operation action, Allocation source) throws IOException {
        if (version != OwnedContentJournal.TRANSFER_SERVICE && version != OwnedContentJournal.PIXEL_SERVICE
                && version < OwnedContentJournal.INBOUND_SERVICE)
            throw new IOException("No transfer journal provenance");
        ledger.storedIdentity(source, action); // Refuse stale authority before observing a capability.
        files.requireTransferWorkspace(workingBytes(version));
        return ledger.reserveTransfer(action, source, kernel.boot);
    }
    /** Durable incoming accounting/registration intent; no payload or network grant. */
    synchronized InboundReservation reserveInbound(Operation action) throws IOException {
        if(version<OwnedContentJournal.INBOUND_SERVICE) throw new IOException("No incoming journal provenance");
        return ledger.reserveInbound(action,kernel.boot);
    }
    synchronized OwnedContentJournal.ProcessIdentity incomingStorageIdentity() {return kernel;}
    synchronized UUID incomingOwnerEpoch() {return owner;}
    synchronized void reserveInboundStorageProfile(WorkerToken token) {ledger.reserveInboundStorageProfile(token);}
    synchronized OwnedContentJournal.Worker currentInboundWorker(WorkerToken token) {return ledger.currentInboundWorker(token);}
    synchronized Allocation acceptInboundStorage(WorkerToken token,long declared) throws IOException {
        OwnedContentLedger.requirePayloadLength(declared,payloadLimit(Kind.INBOUND_QUARANTINE,version));
        if (OwnedContentJournal.archiveVersion(version)) requireSpace(declared, null);
        else files.requireFileSpace(declared);
        return ledger.acceptInboundStorage(token,declared);
    }
    synchronized Allocation acceptInbound(WorkerToken token,long declared) throws IOException {
        OwnedContentLedger.requirePayloadLength(declared,payloadLimit(Kind.INBOUND_QUARANTINE,version));
        if(version<OwnedContentJournal.INBOUND_SERVICE) throw new IOException("No incoming journal provenance");
        requireSpace(declared, null);
        return ledger.acceptInbound(token,declared);
    }
    synchronized InboundWriter originalInboundActor(WorkerToken token) {
        ledger.worker(token);return activeInbound!=null && activeInbound.token==token?activeInbound:null;
    }
    synchronized OwnedContentJournal.Worker originalWorker(WorkerToken token){return ledger.worker(token);}
    synchronized boolean inboundActorsRetired(WorkerToken token) {
        return ledger.inboundActorsRetired(token) && (activeInbound==null || activeInbound.actorRetired());
    }
    synchronized InboundWriter inboundWriter(WorkerToken token) throws IOException {
        if(version<OwnedContentJournal.INBOUND_SERVICE || activeInbound!=null) throw new IOException("Incoming writer unavailable");
        requireSpace(0, null);
        final var allocation=ledger.inboundOutput(token);
        final var arenaScope=ledger.inboundArena(token); // Durable BEFORE original arena producer.
        final var scope=ledger.inboundWriter(token); // Durable BEFORE private file creation.
        activeInbound=new InboundWriter(token,allocation,ledger.inboundAction(token),scope,arenaScope);
        try {
            activeInbound.handle=files.createPayload(allocation.id,ledger.usage(allocation).chargedBytes);
            final var identity=activeInbound.handle.identity();
            if(identity==null || identity.length!=2) throw new IOException("Incoming private identity unavailable");
            ledger.fileOpened(allocation,identity[0],identity[1]);files.forceDirectory();return activeInbound;
        } catch(IOException | RuntimeException | Error failure) {
            activeInbound.failed=true;
            // Retain exact handle, original array and both actor identities. A missing
            // returned handle is not create retirement, and no retry producer is admitted.
            try { ledger.unknownRetirement(allocation); }
            catch(RuntimeException | Error checkpointFailure) { failure.addSuppressed(checkpointFailure); }
            throw failure;
        }
    }
    /** Closed/reopened bytes only. No transport authentication, scanner or publication grant. */
    final class InboundReceipt {
        private final OwnedContentStore issuingStore=OwnedContentStore.this;
        private final Allocation allocation;
        private final Operation action;
        private final StoredIdentity identity;
        private final UUID job,incarnation;
        private InboundReceipt(InboundWriter writer,ReadReceipt read) {
            allocation=writer.allocation;action=writer.action;identity=read.identity;
            final var original=ledger.worker(writer.token);job=original.job;incarnation=original.incarnation;
        }
        UUID ownerEpoch() { return owner; }
        UUID job() { return job; }
        UUID incarnation() { return incarnation; }
        long allocationId() { return identity.allocation; }
        long operationId() { return action.id; }
        long generation() { return action.generation; }
        long length() { return identity.length; }
        byte[] sha256() { return identity.digest(); }
        void checkCurrent() { synchronized(OwnedContentStore.this) { ledger.checkStoredIdentityCurrent(allocation,action); } }
    }
    static final long COPY_WORKSPACE_BYTES=128L*1024;
    /** Structural quarantine classification only. Original scratch/actor remains charged and retained.
     * No scanner, transport identity, preview or cleanup authority is granted. */
    synchronized ReceivedContentClassifier classification(InboundReceipt receipt) {
        requireInboundReceipt(receipt);
        for(final var owner:classifications) if(owner.allocationId()==receipt.allocationId())
            throw new IllegalStateException("Received bytes already have a classification owner");
        final long maximum=OwnedContentJournal.archiveVersion(version)
                ?ReceivedContentClassifier.streamingWorkingBytes(receipt.length())
                :ReceivedContentClassifier.workingBytes(receipt.length());
        final var scratch=ledger.reserve(receipt.action,Kind.SCANNER_SCRATCH,maximum);
        final var actor=ledger.memoryActor(scratch,receipt.action); // Durable BEFORE source/parser producers.
        final var owner=new ReceivedContentClassifier(this,receipt,actor);
        classifications.add(owner);return owner;
    }
    Allocation admitIncoming(InboundReceipt receipt) throws IOException {
        return admitIncoming(receipt,false,limits,()->false);
    }
    Allocation admitIncoming(InboundReceipt receipt,boolean fileOnly) throws IOException {
        return admitIncoming(receipt,fileOnly,limits,()->false);
    }
    Allocation admitIncoming(InboundReceipt receipt,boolean fileOnly,BooleanSupplier cancelled) throws IOException {
        return admitIncoming(receipt,fileOnly,limits,cancelled);
    }
    Allocation admitIncoming(InboundReceipt receipt,boolean fileOnly,ArchiveLimits admissionLimits,BooleanSupplier cancelled) throws IOException {
        if(cancelled==null)throw new IllegalArgumentException("Missing cancellation owner");
        checkIncomingCancelled(cancelled);
        final ArchiveLimits activeLimits;
        synchronized(this) {
            requireInboundReceipt(receipt);
            if(status().externalWorkers!=0 || activeInbound!=null && !activeInbound.actorRetired())
                throw new IOException("Original incoming actors remain owned");
            activeLimits=admissionLimits==null?limits:admissionLimits;
            if(OwnedContentJournal.archiveVersion(version)) {
                if(activeLimits.version!=version)throw new IllegalArgumentException("Different archive admission profile");
            } else if(activeLimits!=ArchiveLimits.LEGACY) {
                throw new IllegalArgumentException("Legacy storage requires the legacy archive profile");
            }
        }
        if(fileOnly) {
            final Operation action;final Allocation scratch;final Scope actor;
            synchronized(this) {
                checkIncomingCancelled(cancelled);requireInboundReceipt(receipt);
                action=operation();scratch=reserve(action,Kind.PIXEL_WORKSPACE,65536);actor=memoryActor(scratch,action);
            }
            final var frame=new byte[32768];
            Throwable primary=null;
            try {
                try(final var reader=reader(receipt.allocation,receipt.action)) {
                    for(long offset=0;offset<receipt.length();) {
                        checkIncomingCancelled(cancelled);
                        final int count=reader.readFullyInto(offset,frame,0,(int)Math.min(frame.length,receipt.length()-offset));
                        if(count<=0)throw new IOException("Truncated incoming file-only read");
                        offset+=count;checkIncomingCancelled(cancelled);
                    }
                    checkIncomingCancelled(cancelled);
                    final var closed=reader.finish();closed.checkCurrent();
                    if(closed.length()!=receipt.length() || !MessageDigest.isEqual(closed.sha256(),receipt.sha256()))
                        throw new IOException("Incoming bytes changed");
                }
                checkIncomingCancelled(cancelled);receipt.checkCurrent();return receipt.allocation;
            } catch(IOException|RuntimeException|Error failure){primary=failure;throw failure;}
            finally{Arrays.fill(frame,(byte)0);retireScratch(actor,scratch,primary);}
        }
        if(receipt.length()>activeLimits.inputBytes)
            throw new ReceivedContentClassifier.Refused(ReceivedContentClassifier.Refusal.LIMIT);
        final Operation classifyAction;final Allocation scratch;final Scope actor;
        synchronized(this) {
            checkIncomingCancelled(cancelled);requireInboundReceipt(receipt);
            classifyAction=operation();
            scratch=reserve(classifyAction,Kind.SCANNER_SCRATCH,ReceivedContentClassifier.streamingWorkingBytes(receipt.length()));
            actor=memoryActor(scratch,classifyAction);
        }
        final ReceivedContentClassifier.ContentClass classification;
        Throwable classifyPrimary=null;
        try {
            final var verified=ReceivedContentClassifier.identifyOwnedStreamReceipt(this,receipt,activeLimits,cancelled);
            checkIncomingCancelled(cancelled);verified.exact().checkCurrent();
            classification=verified.kind();
        } catch(IOException|RuntimeException|Error failure){classifyPrimary=failure;throw failure;}
        finally{retireScratch(actor,scratch,classifyPrimary);}
        checkIncomingCancelled(cancelled);
        if(classification==ReceivedContentClassifier.ContentClass.OPAQUE) {
            receipt.checkCurrent();return receipt.allocation;
        }
        // Retire the streaming parser workspace before admitting the separate verified typed-copy writer.
        final var kind=classification==ReceivedContentClassifier.ContentClass.SELECTED_POST?Kind.SELECTED_POST:Kind.RAW_PAGE;
        final Operation copyAction;final Allocation copy;final Scope copyActor;
        synchronized(this) {
            checkIncomingCancelled(cancelled);requireInboundReceipt(receipt);
            copyAction=operation();copy=reserve(copyAction,Kind.PIXEL_WORKSPACE,COPY_WORKSPACE_BYTES);
            copyActor=memoryActor(copy,copyAction);
        }
        final var frame=new byte[32768];
        Allocation target=null;Operation targetAction=null;Throwable copyPrimary=null;
        try {
            synchronized(this) {
                checkIncomingCancelled(cancelled);requireInboundReceipt(receipt);
                // Check free space for the overlapping target while receipt.allocation remains on disk.
                if(OwnedContentJournal.archiveVersion(version))requireSpace(receipt.length(),null);
                else files.requireFileSpace(receipt.length());
                targetAction=OwnedContentJournal.archiveVersion(version)?operation(activeLimits):operation();
                target=reserve(targetAction,kind,receipt.length());
            }
            boolean writerClosed=false;
            final var reader=reader(receipt.allocation,receipt.action);
            Writer writer=null;
            try {
                writer=writer(target);
                long offset=0;
                while(offset<receipt.length()) {
                    checkIncomingCancelled(cancelled);
                    final int count=reader.readFullyInto(offset,frame,0,(int)Math.min(frame.length,receipt.length()-offset));
                    if(count<=0)throw new IOException("Truncated typed copy source read");
                    checkIncomingCancelled(cancelled);
                    writer.write(frame,0,count);offset+=count;
                    checkIncomingCancelled(cancelled);
                }
                checkIncomingCancelled(cancelled);
                final var closed=reader.finish();closed.checkCurrent();
                if(closed.length()!=receipt.length() || !MessageDigest.isEqual(closed.sha256(),receipt.sha256()))
                    throw new IOException("Typed copy source changed");
                checkIncomingCancelled(cancelled);
                writerClosed=true;writer.close();
            } catch(IOException|RuntimeException|Error failure) {
                if(writer!=null && !writerClosed) {
                    if(!status().recoveryBlocked) {
                        try{cancel(targetAction);}catch(RuntimeException|Error cancelFailure){failure.addSuppressed(cancelFailure);}
                    }
                    try{writer.close();}catch(IOException|RuntimeException|Error closeFailure){failure.addSuppressed(closeFailure);}
                }
                try{reader.close();}catch(IOException|RuntimeException|Error closeFailure){failure.addSuppressed(closeFailure);}
                throw failure;
            }
            synchronized(this) {
                checkIncomingCancelled(cancelled);requireInboundReceipt(receipt);
                final var copied=storedIdentity(target,operation());
                if(copied.length!=receipt.length() || !MessageDigest.isEqual(copied.digest(),receipt.sha256()))
                    throw new IOException("Typed copy changed");
                checkIncomingCancelled(cancelled);
                discard(receipt.allocation);cleanup(receipt.allocation);return target;
            }
        } catch(IOException|RuntimeException|Error failure) {
            copyPrimary=failure;
            if(target!=null && !status().recoveryBlocked) {
                try {
                    if(!usage(target).tombstone)discard(target);
                    cleanup(target);
                } catch(IOException|RuntimeException|Error cleanupFailure){failure.addSuppressed(cleanupFailure);}
            }
            throw failure;
        } finally {
            Arrays.fill(frame,(byte)0);
            retireScratch(copyActor,copy,copyPrimary);
        }
    }
    private static void checkIncomingCancelled(BooleanSupplier cancelled) throws InterruptedIOException {
        if(cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new InterruptedIOException("Incoming admission cancelled");
    }
    private void retireScratch(Scope actor,Allocation scratch,Throwable primary) throws IOException {
        Throwable cleanupFailure=null;
        try{actor.close();}catch(RuntimeException|Error failure){cleanupFailure=closeFailure(cleanupFailure,failure);}
        if(!status().recoveryBlocked) {
            try{discard(scratch);cleanup(scratch);}
            catch(IOException|RuntimeException|Error failure){cleanupFailure=closeFailure(cleanupFailure,failure);}
        }
        if(cleanupFailure!=null) {
            if(primary!=null)primary.addSuppressed(cleanupFailure);
            else throwCloseFailure(cleanupFailure);
        }
    }
    synchronized Reader classificationReader(InboundReceipt receipt) throws IOException {
        requireInboundReceipt(receipt);return reader(receipt.allocation,receipt.action);
    }
    private void requireInboundReceipt(InboundReceipt receipt) {
        if(receipt==null || receipt.issuingStore!=this || receipt.identity.kind!=Kind.INBOUND_QUARANTINE)
            throw new IllegalArgumentException("Different incoming byte owner");
        receipt.checkCurrent();
    }
    private static Throwable closeFailure(Throwable first,Throwable next) {
        if(first==null)return next;if(first!=next)first.addSuppressed(next);return first;
    }
    private static void throwCloseFailure(Throwable failure)throws IOException {
        if(failure==null)return;
        if(failure instanceof IOException io)throw io;
        if(failure instanceof RuntimeException runtime)throw runtime;
        if(failure instanceof Error error)throw error;
        throw new IOException("Original physical retirement failed",failure);
    }
    /** Reuse one original durable write intent over at most1 MiB, never a larger buffer.
     * A crash sees pendingMaximum and retains the full reservation as uncertain.
     * Every physical call still checks the same scope; cancellation grants no next call. */
    private final class WriteBatch {
        private final Allocation allocation;
        private final Scope scope;
        private final boolean batched;
        private Write active;
        private long maximum,written;
        WriteBatch(Allocation allocation,Scope scope) {
            this.allocation=allocation;this.scope=scope;batched=ledger.batchFileWrites(allocation);
        }
        int write(Handle handle,byte[] bytes,int offset,int count)throws IOException {
            scope.checkCurrent();
            if(active==null) {
                requireSpace(0, null);
                maximum=batched?Math.min(1024*1024,ledger.usage(allocation).remainingCapacity):count;
                active=ledger.beginWrite(scope,maximum);written=0; // Durable before any physical byte in this batch.
            }
            final int admitted=(int)Math.min(count,maximum-written);
            try {
                final int actual=handle.write(bytes,offset,admitted);
                if(actual<=0 || actual>admitted)throw new IOException("Invalid payload write count");
                written+=actual;
                if(!batched || written==maximum)finish();
                return actual;
            }catch(IOException|RuntimeException|Error failure){
                try{abandon();}catch(RuntimeException|Error checkpoint){failure.addSuppressed(checkpoint);}throw failure;
            }
        }
        void finish() {
            if(active!=null){try{active.completed(written);}finally{active=null;written=maximum=0;}}
        }
        private void abandon() {
            if(active!=null){try{active.close();}finally{active=null;written=maximum=0;}}
        }
    }
    /** One original private arena, never exposed through a mutable getter. */
    final class InboundWriter implements AutoCloseable {
        private final WorkerToken token;
        private final Allocation allocation;
        private final Operation action;
        private final Scope scope,arenaScope;
        private final Thread thread=Thread.currentThread();
        private final MessageDigest digest=OwnedContentJournal.sha256();
        private final WriteBatch writes;
        private byte[] arena=new byte[INBOUND_WRITER_BYTES];
        private Handle handle;
        private Reader verification;
        private long offset;
        private boolean failed,closeAttempted,finishAttempted;
        private InboundWriter(WorkerToken token,Allocation allocation,Operation action,Scope scope,Scope arenaScope) {
            this.token=token;this.allocation=allocation;this.action=action;this.scope=scope;this.arenaScope=arenaScope;writes=new WriteBatch(allocation,scope);
        }
        void write(long expectedOffset,byte[] bytes,int start,int count) throws IOException {
            synchronized(OwnedContentStore.this) {
                sameThread();ledger.checkInboundWriter(token,allocation);scope.checkCurrent();arenaScope.checkCurrent();
                if(handle==null || failed || finishAttempted || arena==null) throw new IOException("Incoming writer fenced");
                if(bytes==null || start<0 || count<=0 || count>INBOUND_WRITER_BYTES || start>bytes.length-count
                        || expectedOffset!=offset || count>ledger.worker(token).length-offset)
                    throw new IllegalArgumentException("Incoming chunk bounds");
                System.arraycopy(bytes,start,arena,0,count); // Fixed snapshot; no cumulative per-chunk array producer.
                int consumed=0;
                while(consumed<count) {
                    try {
                        final int actual=writes.write(handle,arena,consumed,count-consumed);
                        digest.update(arena,consumed,actual);offset+=actual;consumed+=actual;
                        scope.checkCurrent();arenaScope.checkCurrent();
                    } catch(IOException | RuntimeException | Error failure) { failed=true;throw failure; }
                }
            }
        }
        InboundReceipt closeVerified(long declared,byte[] expectedHash) throws IOException {
            synchronized(OwnedContentStore.this) {
                sameThread();ledger.checkInboundWriter(token,allocation);scope.checkCurrent();arenaScope.checkCurrent();
                if(handle==null || failed || finishAttempted || arena==null) throw new IOException("Incoming finish fenced");
                finishAttempted=true;
                final var actual=digest.digest();
                if(expectedHash==null || expectedHash.length!=32 || declared!=ledger.worker(token).length
                        || offset!=declared || !MessageDigest.isEqual(actual,expectedHash)) {
                    failed=true;closeFailedPhysical();throw new IOException("Incoming transport/staging mismatch");
                }
                closePhysical();
                ledger.sealInbound(token,allocation,actual); // One checkpoint for seal and STAGED digest.
                files.forceDirectory();
                verification=reader(allocation,action); // Exact original inode/length and full stored SHA, not filename.
                long consumed=0;
                while(consumed<declared) {
                    final int count=verification.readInto(consumed,arena,0,(int)Math.min(INBOUND_WRITER_BYTES,declared-consumed));
                    if(count<=0) throw new IOException("Incoming reopened EOF");consumed+=count;
                }
                final var closed=verification.finish();verification=null;
                ledger.checkStoredIdentityCurrent(allocation,action);
                return new InboundReceipt(this,closed);
            }
        }
        private void closePhysical() throws IOException {
            if(handle==null)return;
            if(closeAttempted)throw new IOException("Incoming physical close uncertain");
            Throwable failure=null;
            try{writes.finish();}catch(RuntimeException|Error error){failed=true;failure=error;}
            try{handle.force();}catch(IOException|RuntimeException|Error error){failed=true;failure=closeFailure(failure,error);}
            closeAttempted=true; // Only an actual close call makes physical retirement uncertain.
            try{handle.close();}
            catch(IOException|RuntimeException|Error error) {
                failed=true;failure=closeFailure(failure,error);
                try{ledger.unknownRetirement(allocation);}catch(RuntimeException|Error checkpoint){failure=closeFailure(failure,checkpoint);}
                throwCloseFailure(failure);return; // Retain exact handle/scope/arena; never attempt close again.
            }
            handle=null;
            try{scope.close();}catch(RuntimeException|Error error){failed=true;failure=closeFailure(failure,error);}
            if(failed)try{ledger.retiringWorker(token);}catch(RuntimeException|Error error){failure=closeFailure(failure,error);}
            throwCloseFailure(failure);
        }
        private void closeFailedPhysical()throws IOException {
            if(closeAttempted && handle!=null)throw new IOException("Incoming physical close already uncertain");
            failed=true;Throwable failure=null;
            try{ledger.retiringWorker(token);}catch(RuntimeException|Error error){failure=error;}
            try{closePhysical();}catch(IOException|RuntimeException|Error error){failure=closeFailure(failure,error);}
            throwCloseFailure(failure);
        }
        @Override public void close() throws IOException {
            synchronized(OwnedContentStore.this) {
                sameThread();failed=true;Throwable failure=null;
                if(handle!=null)try{closeFailedPhysical();}catch(IOException|RuntimeException|Error error){failure=error;}
                if(verification!=null)try{verification.close();verification=null;}
                    catch(IOException|RuntimeException|Error error){failure=closeFailure(failure,error);}
                throwCloseFailure(failure);
            }
        }
        /** Only this creating actor, after exact physical handles returned. No external retirement/quota grant. */
        void retireArena() throws IOException {
            synchronized(OwnedContentStore.this) {
                sameThread();
                if(handle!=null || verification!=null)throw new IOException("Incoming original handles still owned");
                if(arena!=null) { arena=null;arenaScope.close(); }
                if(activeInbound==this)activeInbound=null;
            }
        }
        boolean actorRetired() {sameThread();return handle==null && verification==null && arena==null;}
        private void sameThread() { if(thread!=Thread.currentThread())throw new IllegalStateException("Incoming actor thread mismatch"); }
    }
    void registerWorker(WorkerToken token) throws IOException {
        final OwnedContentJournal.Worker pending;
        synchronized(this) { pending = ledger.worker(token); }
        // Validate current token/state before making an external handshake observation.
        if (status().ownerLost || status().recoveryBlocked || pending.cancelled
                || pending.phase != OwnedContentJournal.WorkerPhase.SPAWN_PENDING)
            throw new IOException("Stale pending worker");
        try {
            final var actual = files.authenticateWorker(pending, owner);
            if (actual == null || !pending.job.equals(actual.job) || !pending.boot.equals(actual.boot)
                    || pending.operation != actual.operation || pending.generation != actual.generation
                    || actual.pid == kernel.pid) throw new IOException("Worker identity mismatch");
            synchronized(this) {
                if(ledger.worker(token)!=pending) throw new IOException("Raster registration fenced during observation");
                ledger.registerWorker(token, actual.incarnation, actual.pid, actual.startTicks);
            }
        } catch (IOException | RuntimeException | Error failure) {
            // An ambiguous handshake/bind may already have created a survivor. Never retry it.
            try { ledger.retiringWorker(token); }
            catch (RuntimeException | Error fenced) { failure.addSuppressed(fenced); }
            throw failure;
        }
    }
    /** Current original incoming CONTROL metadata only; no Source/payload/completion grant. */
    synchronized OwnedContentJournal.Worker incomingControlWorker(WorkerToken token) {
        return ledger.registeredInboundControl(token);
    }
    /** Immutable correlation only; no input/decode/retirement or writer grant. */
    synchronized OwnedContentJournal.Worker handoffWorker(WorkerToken token) {
        return ledger.completingWorker(token);
    }
    synchronized OwnedRasterDerivation.Worker rasterWorker(WorkerToken token) throws IOException {
        final var registered = ledger.completingWorker(token);
        if (registered.kind != OwnedContentJournal.WorkerKind.RASTER) throw new IOException("Different worker purpose");
        final var endpoint = files.rasterWorker(registered);
        if (endpoint == null) throw new IOException("Missing authenticated raster endpoint");
        return endpoint;
    }
    synchronized AndroidOwnedRasterWorker pixelsWorker(WorkerToken token) throws IOException {
        final var registered=ledger.completingWorker(token);
        if(registered.kind!=OwnedContentJournal.WorkerKind.PIXELS)throw new IOException("Different worker purpose");
        return files.pixelsWorker(registered);
    }
    synchronized Allocation[] allocations() { return ledger.ownedAllocations(); }
    synchronized Allocation find(long id) {
        for(final var allocation:ledger.ownedAllocations())if(allocation.id==id)return allocation;
        throw new IllegalArgumentException("Unknown owned allocation");
    }
    synchronized void publishLibraryItem(Allocation exact,ReadReceipt receipt) {
        if(version<OwnedContentJournal.LIBRARY_SERVICE || receipt==null || receipt.allocation!=exact)
            throw new IllegalStateException("No library publication domain");
        receipt.checkCurrent();ledger.publishLibraryItem(exact);
    }
    synchronized void retireWorker(WorkerToken token) throws IOException {
        ledger.retiringWorker(token); // Durable fencing before any retirement observation/request.
        final var retiring = ledger.worker(token);
        files.proveWorkerRetirement(retiring, files.processIdentity());
        ledger.workerRetired(token);
    }
    /** No result/publication grant: release exact proven worker pins for this still-current operation. */
    void completeWorker(WorkerToken token) throws IOException {
        final OwnedContentJournal.Worker expected;
        synchronized (this) { expected = ledger.completingWorker(token); }
        // Cancellation/owner loss must remain able to fence the operation during this observation.
        files.proveWorkerRetirement(expected, files.processIdentity());
        synchronized (this) { ledger.completedWorker(token, expected); }
    }
    boolean pixelBackend() { return version==OwnedContentJournal.PIXEL_SERVICE || version>=OwnedContentJournal.INBOUND_SERVICE; }
    /** Foreign copied UI resources. Created before the first producer; no URI/FD delegated. */
    final class UiMemory {
        final Allocation allocation;final Operation action;final Scope actor;
        final OwnedContentJournal.UiHolder holder;private boolean closed;
        private UiMemory(Allocation allocation,Operation action,Scope actor,OwnedContentJournal.UiHolder holder) {
            this.allocation=allocation;this.action=action;this.actor=actor;this.holder=holder;
        }
        long id(){return allocation.id;}
        long maximum(){return usage(allocation).chargedBytes;}
        void closeAfterResourcesRetired() throws IOException {
            synchronized(OwnedContentStore.this) {
                if(closed)return;
                actor.close();discard(allocation);cleanup(allocation);closed=true;
            }
        }
        void closeAfterProcessRetired() throws IOException {
            synchronized(OwnedContentStore.this) {
                if(closed)return;
                files.proveUiRetirement(holder,files.processIdentity());
                cancel(action);closeAfterResourcesRetired();
            }
        }
    }
    synchronized UiMemory reserveUiMemory(OwnedContentJournal.UiHolder holder,long maximum) {
        if(version<OwnedContentJournal.UI_SERVICE || holder==null || !OwnedContentJournal.uiPolicy(holder.policy)
                || holder.process==null || holder.process.boot==null || holder.process.boot.version()!=4 || holder.process.boot.variant()!=2
                || !kernel.boot.equals(holder.process.boot) || holder.process.pid<1 || holder.process.pid>Integer.MAX_VALUE
                || holder.process.startTicks<1 || holder.process.pid==kernel.pid)
            throw new IllegalArgumentException("No UI ownership domain");
        final var action=operation();final var allocation=reserve(action,Kind.PIXEL_WORKSPACE,maximum);
        return new UiMemory(allocation,action,ledger.uiMemoryActor(allocation,action,holder),holder);
    }
    synchronized Scope memoryActor(Allocation allocation,Operation action) { return ledger.memoryActor(allocation,action); }
    synchronized void expandWorkspace(Allocation allocation,long maximum) { ledger.expandWorkspace(allocation,maximum); }
    synchronized WorkerToken spawnPixels(Operation action,Allocation source,Allocation copy,Allocation output,
            int ordinal,int width,int height,int length,byte[] digest,Scope memory) {
        if(!pixelBackend()) throw new IllegalStateException("No pixel journal provenance");
        return ledger.spawnPixels(action,source,copy,output,kernel.boot,ordinal,width,height,length,digest,memory);
    }
    synchronized Status status() { return ledger.status(); }
    synchronized Usage usage(Allocation allocation) { return ledger.usage(allocation); }
    synchronized Operation originalRasterOperation(Allocation source) {return ledger.originalRasterOperation(source);}
    synchronized StoredIdentity storedIdentity(Allocation allocation, Operation action) {
        return ledger.storedIdentity(allocation, action);
    }
    synchronized void cancel(Operation operation) { ledger.cancel(operation); }
    synchronized void ownerLost() { ledger.ownerLost(ledger.epoch()); }
    synchronized RetainedAccounting accountRetainedGroup(Allocation... allocations) {
        return ledger.accountRetainedGroup(allocations);
    }
    synchronized Writer writer(Allocation allocation) throws IOException {
        requireSpace(0, allocation);
        final var scope = ledger.writer(allocation); // Checkpoint before any open/create authority.
        Handle handle = null;
        try {
            handle = files.createPayload(allocation.id,ledger.usage(allocation).chargedBytes);
            final var identity = handle.identity();
            ledger.fileOpened(allocation, identity[0], identity[1]);
            files.forceDirectory();
            return new Writer(allocation, scope, handle);
        } catch (IOException | RuntimeException | Error failure) {
            boolean closed = handle == null;
            if (handle != null) {
                try { handle.close(); closed = true; }
                catch (IOException closeFailure) { failure.addSuppressed(closeFailure); }
            }
            // Open/create failures can leave an uncertain owned file. Never guess its identity or retry the producer.
            try { ledger.unknownRetirement(allocation); }
            catch (RuntimeException checkpointFailure) { failure.addSuppressed(checkpointFailure); }
            if (closed) {
                try { scope.close(); }
                catch (RuntimeException checkpointFailure) { failure.addSuppressed(checkpointFailure); }
            }
            throw failure;
        }
    }
    synchronized Reader reader(Allocation allocation, Operation action) throws IOException {
        final var identity = ledger.storedIdentity(allocation, action);
        final var scope = ledger.reader(allocation, action); // Durable actor before private descriptor authority.
        ReadHandle handle = null;
        try {
            handle = files.openPayload(allocation.id);
            return new Reader(allocation, action, identity, scope, handle);
        } catch (IOException | RuntimeException | Error failure) {
            // An adapter open failure has no returned handle/close proof: keep the durable actor.
            boolean closed = false;
            if (handle != null) {
                try { handle.close(); closed = true; }
                catch (IOException | RuntimeException | Error closeFailure) { failure.addSuppressed(closeFailure); }
            }
            try { ledger.unknownRetirement(allocation); }
            catch (RuntimeException checkpointFailure) { failure.addSuppressed(checkpointFailure); }
            if (closed) {
                try { scope.close(); }
                catch (RuntimeException checkpointFailure) { failure.addSuppressed(checkpointFailure); }
            }
            throw failure;
        }
    }
    static final int SOURCE_VERIFY_STEP = 1024 * 1024;
    static final int SOURCE_AUTH_CHUNK = 32768;
    static final int SOURCE_HASH_BYTES = (int)((crypto.crab.app.purl.live.LiveFilePolicy.MAX_BYTES + SOURCE_AUTH_CHUNK - 1) / SOURCE_AUTH_CHUNK) * 32;

    /** One original action: verify/close privately, then authenticate every published chunk.
     * Arrays belong to the storage process's pre-reserved, single-consumer source pool. */
    final class VerifiedReader implements AutoCloseable {
        private final Allocation allocation;
        private final Operation action;
        private final Reader preflight;
        private final byte[] verificationFrame, authenticationFrame, hashes;
        private final MessageDigest chunkDigest = OwnedContentJournal.sha256();
        private Reader publication;
        private ReadReceipt admission;
        private boolean failed, closed;
        private VerifiedReader(Allocation allocation, Operation action, byte[] verificationFrame,
                byte[] authenticationFrame, byte[] hashes) throws IOException {
            if(verificationFrame==null || verificationFrame.length!=SOURCE_AUTH_CHUNK
                    || authenticationFrame==null || authenticationFrame.length!=SOURCE_AUTH_CHUNK
                    || verificationFrame==authenticationFrame || hashes==null || hashes.length!=SOURCE_HASH_BYTES)
                throw new IllegalArgumentException("Invalid original source verification pool");
            this.allocation=allocation;this.action=action;this.verificationFrame=verificationFrame;
            this.authenticationFrame=authenticationFrame;this.hashes=hashes;
            Arrays.fill(hashes,(byte)0);Arrays.fill(authenticationFrame,(byte)0);
            preflight=reader(allocation,action);
        }
        boolean ready() { synchronized(OwnedContentStore.this){return admission!=null && publication!=null && !failed && !closed;} }
        void verifyStep(long offset) throws IOException {
            synchronized(OwnedContentStore.this) {
                if(failed || closed || publication!=null || offset!=preflight.offset())throw new IOException("Stale source verification step");
                try {
                    final long end=Math.min(preflight.expected.length,offset+SOURCE_VERIFY_STEP);
                    while(offset<end) {
                        final int maximum=(int)Math.min(SOURCE_AUTH_CHUNK,end-offset);
                        final int count=preflight.readFullyInto(offset,verificationFrame,0,maximum);
                        if(count!=maximum)throw new IOException("Source verification truncated");
                        chunkDigest.update(verificationFrame,0,count);
                        chunkDigest.digest(hashes,(int)(offset/SOURCE_AUTH_CHUNK)*32,32);
                        Arrays.fill(verificationFrame,0,count,(byte)0);offset+=count;
                    }
                    if(offset==preflight.expected.length) {
                        admission=preflight.finish(); // Actual EOF/hash/physical-close proof before any output.
                        admission.checkCurrent();
                        // Never reopen after an uncertain close. The original action/allocation
                        // remains pinned; chunk hashes also fence mutations after the preflight.
                        publication=reader(allocation,action);
                        publication.authenticationFrame=authenticationFrame;
                        publication.authenticationHashes=hashes;
                        publication.authenticationDigest=new byte[32];
                        publication.chunkDigest=OwnedContentJournal.sha256();
                    }
                }catch(java.security.DigestException impossible){failed=true;throw new IOException("Source hash output unavailable",impossible);}
                catch(IOException|RuntimeException|Error failure){failed=true;throw failure;}
            }
        }
        int readFullyInto(long offset,byte[] into,int start,int maximum)throws IOException {
            synchronized(OwnedContentStore.this) {
                if(!ready())throw new IOException("Source not verified for publication");
                try{admission.checkCurrent();return publication.readFullyInto(offset,into,start,maximum);}
                catch(IOException|RuntimeException|Error failure){failed=true;throw failure;}
            }
        }
        ReadReceipt finish()throws IOException {
            synchronized(OwnedContentStore.this) {
                if(!ready())throw new IOException("Source not verified for publication");
                try{admission.checkCurrent();final var receipt=publication.finish();closed=true;wipe();return receipt;}
                catch(IOException|RuntimeException|Error failure){failed=true;throw failure;}
            }
        }
        private void wipe(){Arrays.fill(verificationFrame,(byte)0);Arrays.fill(authenticationFrame,(byte)0);Arrays.fill(hashes,(byte)0);}
        @Override public void close()throws IOException {
            synchronized(OwnedContentStore.this) {
                if(closed)return;
                try{if(publication!=null)publication.close();else preflight.close();closed=true;}
                finally{wipe();}
            }
        }
    }
    synchronized VerifiedReader verifiedReader(Allocation allocation,Operation action,byte[] verificationFrame,
            byte[] authenticationFrame,byte[] hashes)throws IOException {
        return new VerifiedReader(allocation,action,verificationFrame,authenticationFrame,hashes);
    }
    final class Reader implements AutoCloseable {
        private final Allocation allocation;
        private final Operation action;
        private final StoredIdentity expected;
        private final Scope scope;
        private final Thread thread = Thread.currentThread();
        private final MessageDigest digest = OwnedContentJournal.sha256();
        private ReadHandle handle;
        private long consumed;
        private boolean failed, closeAttempted;
        private byte[] authenticationFrame, authenticationHashes;
        private byte[] authenticationDigest;
        private MessageDigest chunkDigest;
        private long authenticatedBytes;
        private int authenticatedAt, authenticatedEnd;
        private Reader(Allocation allocation, Operation action, StoredIdentity expected, Scope scope, ReadHandle handle)
                throws IOException {
            this.allocation = allocation; this.action = action; this.expected = expected; this.scope = scope; this.handle = handle;
            exactIdentity();
        }
        /** Only private derived data. No monotone receipt or publication is possible from these reads. */
        byte[] resourceFrame(int index, byte[] hash) throws IOException {
            synchronized (OwnedContentStore.this) {
                sameThread(); active(); scope.checkCurrent();
                long at=(long)index*SOURCE_AUTH_CHUNK;
                if(expected.kind!=Kind.ARCHIVE_TEMPORARY || at<0 || at>=expected.length || hash.length!=32)
                    throw new IOException("Invalid resource frame");
                var frame=new byte[(int)Math.min(SOURCE_AUTH_CHUNK,expected.length-at)];
                try {
                    exactIdentity();
                    for(int n=0;n<frame.length;){
                        int read=handle.readAt(at+n,frame,n,frame.length-n);
                        if(read<1 || read>frame.length-n)throw new IOException("Truncated resource");
                        n+=read;
                    }
                    exactIdentity();
                    if(!MessageDigest.isEqual(OwnedContentJournal.sha256().digest(frame),hash))
                        throw new IOException("Resource digest changed");
                    scope.checkCurrent();
                    return frame;
                }catch(IOException|RuntimeException|Error failure){
                    Arrays.fill(frame,(byte)0);integrityFailure(failure);throw failure;
                }
            }
        }
        long offset() { synchronized (OwnedContentStore.this) { sameThread(); return consumed; } }
        /** Trusted same-worker reusable buffer. No descriptor or allocation/scan authority. */
        int readInto(long offset, byte[] bytes, int start, int maximum) throws IOException {
            synchronized (OwnedContentStore.this) {
                sameThread(); active(); scope.checkCurrent();
                if (offset != consumed || bytes == null || start < 0 || maximum < 1
                        || maximum > READ_CHUNK_LIMIT || start > bytes.length - maximum)
                    throw new IllegalArgumentException("Invalid monotonic owned buffer read");
                if(authenticationHashes!=null)return readAuthenticated(bytes,start,maximum);
                final int count;
                try {
                    exactIdentity();
                    final int length = (int) Math.min(maximum, expected.length - consumed);
                    if (length == 0) return 0;
                    count = handle.read(bytes, start, length);
                    if (count <= 0 || count > length) throw new IOException("Truncated or invalid owned read");
                    digest.update(bytes, start, count); consumed += count;
                } catch (IOException | RuntimeException | Error failure) { integrityFailure(failure); throw failure; }
                scope.checkCurrent(); // Actual I/O completed, but cancellation cannot return authorized bytes.
                return count;
            }
        }
        private int readAuthenticated(byte[] bytes,int start,int maximum)throws IOException {
            try {
                exactIdentity();
                if(consumed==expected.length)return 0;
                if(authenticatedAt==authenticatedEnd) {
                    final int length=(int)Math.min(SOURCE_AUTH_CHUNK,expected.length-authenticatedBytes);
                    int count=0;
                    while(count<length) {
                        scope.checkCurrent();exactIdentity();
                        final int n=handle.read(authenticationFrame,count,length-count);
                        if(n<=0 || n>length-count)throw new IOException("Authenticated source truncated");
                        count+=n;
                    }
                    exactIdentity();chunkDigest.update(authenticationFrame,0,length);
                    chunkDigest.digest(authenticationDigest,0,32);
                    final int hashOffset=(int)(authenticatedBytes/SOURCE_AUTH_CHUNK)*32;
                    int difference=0;
                    for(int n=0;n<32;n++)difference|=authenticationDigest[n]^authenticationHashes[hashOffset+n];
                    if(difference!=0)throw new IOException("Source changed after publication admission");
                    digest.update(authenticationFrame,0,length);authenticatedBytes+=length;
                    authenticatedAt=0;authenticatedEnd=length;
                }
                scope.checkCurrent();
                final int count=Math.min(maximum,authenticatedEnd-authenticatedAt);
                System.arraycopy(authenticationFrame,authenticatedAt,bytes,start,count);
                Arrays.fill(authenticationFrame,authenticatedAt,authenticatedAt+count,(byte)0);
                authenticatedAt+=count;consumed+=count;scope.checkCurrent();return count;
            }catch(java.security.DigestException impossible){integrityFailure(impossible);throw new IOException("Source hash output unavailable",impossible);}
            catch(IOException|RuntimeException|Error failure){integrityFailure(failure);throw failure;}
        }
        /** Fill one admitted reply across short physical reads; finish alone verifies actual EOF. */
        int readFullyInto(long offset, byte[] bytes, int start, int maximum) throws IOException {
            synchronized (OwnedContentStore.this) {
                int total = readInto(offset, bytes, start, maximum);
                while (total > 0 && total < maximum) {
                    final int count = readInto(offset + total, bytes, start + total, maximum - total);
                    if (count == 0) break;
                    total += count;
                }
                return total;
            }
        }
        byte[] read(long offset, int maximum) throws IOException {
            synchronized (OwnedContentStore.this) {
                sameThread(); active(); scope.checkCurrent();
                if (offset != consumed || maximum < 1 || maximum > READ_CHUNK_LIMIT)
                    throw new IllegalArgumentException("Invalid monotonic owned read");
                if(authenticationHashes!=null) {
                    final var bytes=new byte[(int)Math.min(maximum,expected.length-consumed)];
                    if(bytes.length==0)return bytes;
                    final int count=readAuthenticated(bytes,0,bytes.length);
                    return count==bytes.length?bytes:Arrays.copyOf(bytes,count);
                }
                try {
                    exactIdentity();
                    final int length = (int) Math.min(maximum, expected.length - consumed);
                    if (length == 0) return new byte[0];
                    final var bytes = new byte[length];
                    final int count = handle.read(bytes, 0, length);
                    if (count <= 0 || count > length) throw new IOException("Truncated or invalid owned read");
                    digest.update(bytes, 0, count); consumed += count;
                    return count == length ? bytes : Arrays.copyOf(bytes, count);
                } catch (IOException | RuntimeException | Error failure) { integrityFailure(failure); throw failure; }
            }
        }
        /** Consumes EOF, checks exact digest/fstat, then closes the actual handle before minting a receipt. */
        ReadReceipt finish() throws IOException {
            synchronized (OwnedContentStore.this) {
                sameThread(); active();
                try {
                    scope.checkCurrent();
                    if (consumed != expected.length) throw new IOException("Incomplete owned read");
                    try {
                        exactIdentity();
                        if (handle.read(new byte[1], 0, 1) != 0) throw new IOException("Owned read has surplus bytes");
                        exactIdentity();
                        if (!MessageDigest.isEqual(digest.digest(), expected.digest())) throw new IOException("Owned read digest changed");
                    } catch (IOException | RuntimeException | Error failure) { integrityFailure(failure); throw failure; }
                    close();
                    ledger.checkStoredIdentityCurrent(allocation, action); // Cancellation/deletion/owner loss during close cannot confirm.
                    return new ReadReceipt(allocation, action, expected);
                } catch (IOException | RuntimeException | Error failure) {
                    failed = true;
                    if (handle != null) {
                        try { close(); }
                        catch (IOException | RuntimeException | Error closeFailure) { failure.addSuppressed(closeFailure); }
                    }
                    throw failure;
                }
            }
        }
        @Override public void close() throws IOException {
            synchronized (OwnedContentStore.this) {
                sameThread(); if (handle == null) return;
                if (closeAttempted) throw new IOException("Owned descriptor close already uncertain");
                closeAttempted = true;
                try { handle.close(); }
                catch (IOException | RuntimeException | Error failure) {
                    failed = true;
                    try { ledger.unknownRetirement(allocation); }
                    catch (RuntimeException checkpointFailure) { failure.addSuppressed(checkpointFailure); }
                    // Retain this exact descriptor AND scope after uncertain close. Never authorize a replacement.
                    throw failure;
                }
                handle = null;
                scope.close(); // Only successful physical close retires the owner-thread reader.
            }
        }
        private void active() throws IOException {
            if (handle == null || failed) throw new IOException("Owned reader closed or failed");
        }
        private void exactIdentity() throws IOException {
            handle.checkIdentity(expected.device, expected.inode, expected.length);
        }
        private void integrityFailure(Throwable failure) {
            failed = true;
            try { ledger.unknownRetirement(allocation); }
            catch (RuntimeException checkpointFailure) { failure.addSuppressed(checkpointFailure); }
        }
        private void sameThread() {
            if (Thread.currentThread() != thread) throw new IllegalStateException("Owned actor thread mismatch");
        }
    }
    final class Writer implements AutoCloseable {
        private final Allocation allocation;
        private final Scope scope;
        private final Thread thread = Thread.currentThread();
        private final MessageDigest digest = OwnedContentJournal.sha256();
        private final WriteBatch writes;
        private Handle handle;
        private boolean failed,closeAttempted;
        private Writer(Allocation allocation, Scope scope, Handle handle) {
            this.allocation = allocation; this.scope = scope; this.handle = handle;writes=new WriteBatch(allocation,scope);
        }
        void write(byte[] bytes, int offset, int length) throws IOException {
            synchronized (OwnedContentStore.this) {
                sameThread();
                if (handle == null || bytes == null || offset < 0 || length < 0 || offset > bytes.length - length)
                    throw new IllegalArgumentException("Invalid owned write");
                scope.checkCurrent();
                // Copy each chunk before OS use; callers cannot mutate the bytes being written/hashed.
                int consumed = 0;
                while (consumed < length) {
                    final var chunk = Arrays.copyOfRange(bytes, offset + consumed,
                            offset + consumed + Math.min(65536, length - consumed));
                    int position = 0;
                    while (position < chunk.length) {
                        try {
                            final int count = writes.write(handle,chunk,position,chunk.length-position);
                            digest.update(chunk, position, count); position += count;
                        } catch (IOException | RuntimeException failure) { failed = true; throw failure; }
                    }
                    consumed += chunk.length;
                }
            }
        }
        @Override public void close() throws IOException {
            synchronized (OwnedContentStore.this) {
                sameThread();if(handle==null)return;
                if(closeAttempted)throw new IOException("Owned physical close uncertain");
                Throwable failure=null;
                try{writes.finish();}catch(RuntimeException|Error error){failed=true;failure=error;}
                try{handle.force();}catch(IOException|RuntimeException|Error error){failed=true;failure=closeFailure(failure,error);}
                closeAttempted=true;
                try{handle.close();}
                catch(IOException|RuntimeException|Error error) {
                    failed=true;failure=closeFailure(failure,error);
                    try{ledger.unknownRetirement(allocation);}catch(RuntimeException|Error checkpoint){failure=closeFailure(failure,checkpoint);}
                    throwCloseFailure(failure);return; // Exact uncertain handle/scope remain pinned; no retry.
                }
                handle=null;
                if(failed && !ledger.status().recoveryBlocked)try{ledger.discard(allocation);}
                    catch(RuntimeException|Error error){failure=closeFailure(failure,error);}
                try{scope.close();}catch(RuntimeException|Error error){failed=true;failure=closeFailure(failure,error);}
                if(failure==null && !failed) {
                    final var usage=ledger.usage(allocation);
                    if(!usage.tombstone && !ledger.status().recoveryBlocked)ledger.sealStored(allocation,digest.digest());
                }
                throwCloseFailure(failure);
            }
        }
        private void sameThread() {
            if (Thread.currentThread() != thread) throw new IllegalStateException("Owned actor thread mismatch");
        }
    }
    synchronized void cleanupHidden() throws IOException {
        for (final var a : ledger.ownedAllocations()) {
            // A grouped cleanup may already have removed a later snapshot member.
            boolean present = false;
            for (final var live : ledger.ownedAllocations()) if (live == a) present = true;
            if (present && ledger.usage(a).tombstone) cleanup(a);
        }
    }
    synchronized void cleanClose() throws IOException {
        if (version != OwnedContentJournal.CAPPED_SERVICE && version != OwnedContentJournal.WORKER_SERVICE
                && version != OwnedContentJournal.TRANSFER_SERVICE && version != OwnedContentJournal.PIXEL_SERVICE
                && version < OwnedContentJournal.INBOUND_SERVICE)
            throw new IOException("Legacy close is not a recovery receipt");
        ledger.cleanClose(); // Terminal before releasing the exact mutex/channel.
        try { files.closeNamespace(); }
        catch (IOException failure) {
            ledger.ownerLost(ledger.epoch()); // Journal already detached; expose blocked without an old-owner write.
            throw failure;
        }
    }
    synchronized void discard(Allocation allocation) { ledger.discard(allocation); }
    synchronized void cleanup(Allocation allocation) throws IOException {
        final var members = ledger.groupMembers(allocation);
        ledger.requireRetiredGroup(allocation);
        for (final var member : members) {
            try (final var cleanup = ledger.beginCleanup(member)) {
                final var usage = ledger.usage(member);
                final var identity = ledger.optionalFileIdentity(member);
                files.removePayload(member.id, identity, usage.chargedBytes);
                files.forceDirectory();
                cleanup.removed(); // Physical removal AND directory force precede durable charge release.
            } catch (IOException failure) {
                // A failed unlink/barrier must not become an uncharged or replacement generation.
                try { ledger.unknownRetirement(member); }
                catch (RuntimeException checkpointFailure) { failure.addSuppressed(checkpointFailure); }
                throw failure;
            }
        }
    }
}
