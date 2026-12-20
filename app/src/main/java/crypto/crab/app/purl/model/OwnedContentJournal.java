package crypto.crab.app.purl.model;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static crypto.crab.app.purl.model.OwnedContentLedger.*;

/** Complete bounded accounting generations. No payload strings, paths or admission receipts. */
final class OwnedContentJournal {
    static final int LEGACY_MAIN = 1, UNCAPPED_SERVICE = 2, CAPPED_SERVICE = 3, WORKER_SERVICE = 4, TRANSFER_SERVICE = 5, PIXEL_SERVICE = 6, INBOUND_SERVICE = 7, LIBRARY_SERVICE = 8, UI_SERVICE = 9, LIVE_SERVICE = 10, GENERIC_SERVICE = 11, CONFIG_SERVICE = 12;
    // Same physical record layout. Preserve the exact accounting domain even on a small clone.
    static final int ARCHIVE_SERVICE = 13, EXPERIMENT_SERVICE = 14;
    /** Decoder provenance for published pages migrated into an archive journal. */
    static final int LEGACY_RAW = 4096;
    static boolean archiveVersion(int version) {
        return version == ARCHIVE_SERVICE || version == EXPERIMENT_SERVICE;
    }
    // Same v9 holder framing; renderer copies need a different recovery proof from filtered main-only copies.
    static final long UI_RENDERER_POLICY=0x10009L;
    static boolean uiPolicy(long value){return value==UI_SERVICE || value==UI_RENDERER_POLICY;}
    private static final long MAGIC = 0x5055524c4f574e31L; // PURLOWN1
    static final int HEADER_BYTES = 104, ENTRY_BYTES = 112, ACTOR_BYTES = 48, DIGEST_BYTES = 32;
    static final int MAX_BYTES = HEADER_BYTES + DIGEST_BYTES
            + ALLOCATION_LIMIT * ENTRY_BYTES + SCOPE_LIMIT * ACTOR_BYTES;
    static final long CAPACITY = 2L * MAX_BYTES;
    static final int WORKER_BYTES = 160, WORKER_HEADER_BYTES = HEADER_BYTES + 4;
    static final int WORKER_MAX_BYTES = MAX_BYTES + 4 + WORKER_BYTES;
    static final long WORKER_CAPACITY = 2L * WORKER_MAX_BYTES;
    static final int TRANSFER_WORKER_BYTES = WORKER_BYTES + 4;
    static final int TRANSFER_MAX_BYTES = WORKER_MAX_BYTES + 4;
    static final long TRANSFER_CAPACITY = 2L * TRANSFER_MAX_BYTES;
    static final int PIXEL_EXTRA_BYTES = 48;
    static final int PIXEL_MAX_BYTES = TRANSFER_MAX_BYTES + PIXEL_EXTRA_BYTES;
    static final long PIXEL_CAPACITY = 2L * PIXEL_MAX_BYTES;
    static final int INBOUND_EXTRA_BYTES = 4;
    static final int INBOUND_MAX_BYTES = PIXEL_MAX_BYTES + INBOUND_EXTRA_BYTES;
    static final long INBOUND_CAPACITY = 2L * INBOUND_MAX_BYTES;
    static final int UI_ACTOR_EXTRA_BYTES = 40;
    static final int UI_MAX_BYTES = INBOUND_MAX_BYTES + SCOPE_LIMIT * UI_ACTOR_EXTRA_BYTES;
    static final long UI_CAPACITY = 2L * UI_MAX_BYTES;
    private static int actorBytes(int version) {return ACTOR_BYTES + (version>=UI_SERVICE?UI_ACTOR_EXTRA_BYTES:0);}
    static long capacity(int version) {
        return version >= UI_SERVICE ? UI_CAPACITY : version >= INBOUND_SERVICE ? INBOUND_CAPACITY : version == PIXEL_SERVICE ? PIXEL_CAPACITY : version == TRANSFER_SERVICE ? TRANSFER_CAPACITY : version == WORKER_SERVICE ? WORKER_CAPACITY : CAPACITY;
    }
    static int maximum(int version) {
        return version >= UI_SERVICE ? UI_MAX_BYTES : version >= INBOUND_SERVICE ? INBOUND_MAX_BYTES : version == PIXEL_SERVICE ? PIXEL_MAX_BYTES : version == TRANSFER_SERVICE ? TRANSFER_MAX_BYTES : version == WORKER_SERVICE ? WORKER_MAX_BYTES : MAX_BYTES;
    }
    // Same fixed four wire arenas, four bounded IPC buffers and both maximum row arrays;
    // parser text/metadata capacities remain independent of selected PNG/package length.
    static final long PIXEL_WORKSPACE_POOL_BYTES = 4L*60*1024 + 4L*65536 + 8L*4096
            + 2L*SelectedPostCodec.MAX_TOTAL_TEXT_BYTES + 4L*SelectedPostCodec.MAX_TEXT_BYTES
            + 16L*(SelectedPostCodec.MAX_SOURCE_BYTES + SelectedPostCodec.MAX_AUTHOR_BYTES + SelectedPostCodec.MAX_DATE_BYTES);
    static long pixelParserBytes(long packageLength) {
        if(packageLength<1 || packageLength>SelectedPostCodec.MAX_PACKAGE_BYTES)
            throw new IllegalArgumentException("Final package bound");
        return Math.addExact(packageLength,PIXEL_WORKSPACE_POOL_BYTES);
    }
    static long pixelWorkspaceBytes(long packageLength,int encoded,int width,int height) {
        if(encoded<1 || encoded>SelectedPostCodec.MAX_PNG_BYTES || encoded>packageLength
                || width<1 || height<1 || width>SelectedPostCodec.MAX_DIMENSION || height>SelectedPostCodec.MAX_DIMENSION
                || (long)width*height>SelectedPostCodec.MAX_IMAGE_PIXELS)
            throw new IllegalArgumentException("Final image bounds");
        // One borrowed package, selected worker input/JNI bytes and original+fresh full ARGB.
        return Math.addExact(pixelParserBytes(packageLength),Math.addExact(2L*encoded,8L*width*height));
    }
    private static int workerBytes(int version) { return version >= INBOUND_SERVICE ? TRANSFER_WORKER_BYTES + PIXEL_EXTRA_BYTES + INBOUND_EXTRA_BYTES : version == PIXEL_SERVICE ? TRANSFER_WORKER_BYTES + PIXEL_EXTRA_BYTES : version == TRANSFER_SERVICE ? TRANSFER_WORKER_BYTES : WORKER_BYTES; }
    enum WorkerKind { RASTER, TRANSFER, PIXELS, INBOUND }
    enum InboundStage { NONE, CONTROL, ACCEPTED, STAGED }
    enum WorkerPhase { SPAWN_PENDING, REGISTERED, RETIRING, RETIRED }
    /** One typed byte-only worker; no descriptor/path, decode or publication authority. */
    static final class Worker {
        final long id, operation, generation, source, copy, output, length, pid, startTicks;
        final UUID job, incarnation, boot;
        final WorkerPhase phase;
        final WorkerKind kind;
        final InboundStage inboundStage;
        final boolean cancelled;
        private final byte[] digest;
        final int ordinal, width, height, imageLength;
        private final byte[] imageDigest;
        Worker(long id, long operation, long generation, long source, long copy, long output,
                long length, byte[] digest, WorkerPhase phase, boolean cancelled,
                UUID job, UUID incarnation, UUID boot, long pid, long startTicks) {
            this(WorkerKind.RASTER, id, operation, generation, source, copy, output, length, digest,
                    phase, cancelled, job, incarnation, boot, pid, startTicks);
        }
        Worker(WorkerKind kind, long id, long operation, long generation, long source, long copy, long output,
                long length, byte[] digest, WorkerPhase phase, boolean cancelled,
                UUID job, UUID incarnation, UUID boot, long pid, long startTicks) {
            this(kind,id,operation,generation,source,copy,output,length,digest,phase,cancelled,
                    job,incarnation,boot,pid,startTicks,-1,0,0,0,new byte[32], InboundStage.NONE);
        }
        private Worker(WorkerKind kind,long id,long operation,long generation,long source,long copy,long output,
                long length,byte[] digest,WorkerPhase phase,boolean cancelled,UUID job,UUID incarnation,
                UUID boot,long pid,long startTicks,int ordinal,int width,int height,int imageLength,byte[] imageDigest,InboundStage inboundStage) {
            this.inboundStage=inboundStage;
            this.ordinal=ordinal;this.width=width;this.height=height;this.imageLength=imageLength;
            this.imageDigest=imageDigest.clone();
            this.kind = kind;
            this.id = id; this.operation = operation; this.generation = generation;
            this.source = source; this.copy = copy; this.output = output; this.length = length;
            this.digest = digest.clone(); this.phase = phase; this.cancelled = cancelled;
            this.job = job; this.incarnation = incarnation; this.boot = boot;
            this.pid = pid; this.startTicks = startTicks;
        }
        byte[] digest() { return digest.clone(); }
        byte[] imageDigest() { return imageDigest.clone(); }
        Worker pixels(int ordinal,int width,int height,int length,byte[] hash) {
            return new Worker(kind,id,operation,generation,source,copy,output,this.length,digest,phase,cancelled,
                    job,incarnation,boot,pid,startTicks,ordinal,width,height,length,hash,inboundStage);
        }
        Worker inbound(InboundStage stage,long output,long length,byte[] digest) {
            return new Worker(kind,id,operation,generation,source,copy,output,length,digest,phase,cancelled,
                    job,incarnation,boot,pid,startTicks,ordinal,width,height,imageLength,imageDigest,stage);
        }
        boolean pins(long allocation) { return allocation == source || allocation == copy || allocation == output; }
        Worker change(WorkerPhase next, boolean cancel, UUID identity, long process, long start) {
            return new Worker(kind, id, operation, generation, source, copy, output, length, digest,
                    next,cancel,job,identity,boot,process,start,ordinal,width,height,imageLength,imageDigest,inboundStage);
        }
    }
    private OwnedContentJournal() { }

    static final class Entry {
        final long id, operation, generation, charged, actual, group, device, inode, pendingMaximum;
        final int kind, flags;
        final byte[] digest;
        Entry(long id, long operation, long generation, int kind, int flags, long charged,
              long actual, long group, long device, long inode, byte[] digest, long pendingMaximum) {
            this.id = id; this.operation = operation; this.generation = generation;
            this.kind = kind; this.flags = flags; this.charged = charged; this.actual = actual;
            this.group = group; this.device = device; this.inode = inode;
            this.digest = digest.clone(); this.pendingMaximum = pendingMaximum;
        }
    }
    /** Fixed trusted UI policy, before granting copies; not a scan or user confirmation. */
    static final class UiHolder {
        final ProcessIdentity process;final long policy;
        UiHolder(ProcessIdentity process,long policy){this.process=process;this.policy=policy;}
    }
    static final class Actor {
        final long id, allocation, operation, generation, thread;
        final int role;
        final boolean cancelled;
        final UiHolder holder;
        Actor(long id,long allocation,long operation,long generation,int role,long thread,boolean cancelled) {
            this(id,allocation,operation,generation,role,thread,cancelled,null);
        }
        Actor(long id,long allocation,long operation,long generation,int role,long thread,boolean cancelled,UiHolder holder) {
            this.holder=holder;this.id = id; this.allocation = allocation; this.operation = operation;
            this.generation = generation; this.role = role; this.thread = thread; this.cancelled = cancelled;
        }
    }
    static final class State {
        final long nextIdentity;
        final int flags;
        final List<Entry> entries;
        final List<Actor> actors;
        final Worker worker;
        State(long nextIdentity, int flags, List<Entry> entries, List<Actor> actors) {
            this(nextIdentity, flags, entries, actors, null);
        }
        State(long nextIdentity, int flags, List<Entry> entries, List<Actor> actors, Worker worker) {
            this.worker = worker;
            this.nextIdentity = nextIdentity; this.flags = flags;
            this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
            this.actors = Collections.unmodifiableList(new ArrayList<>(actors));
        }
    }
    static final class ProcessIdentity {
        final UUID boot;
        final long pid, startTicks;
        ProcessIdentity(UUID boot, long pid, long startTicks) {
            this.boot = boot; this.pid = pid; this.startTicks = startTicks;
        }
    }
    static final class Generation {
        final UUID owner, process;
        final int version;
        final long sequence;
        final ProcessIdentity kernel;
        final State state;
        Generation(UUID owner, UUID process, ProcessIdentity kernel, long sequence, State state) {
            this(LEGACY_MAIN, owner, process, kernel, sequence, state);
        }
        Generation(int version, UUID owner, UUID process, ProcessIdentity kernel, long sequence, State state) {
            this.version = version; this.owner = owner; this.process = process; this.kernel = kernel; this.sequence = sequence; this.state = state;
        }
    }
    static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    static byte[] encode(Generation generation) throws IOException {
        validate(generation);
        final var bytes = new ByteArrayOutputStream(maximum(generation.version));
        final var out = new DataOutputStream(bytes);
        out.writeLong(MAGIC); out.writeInt(generation.version);
        uuid(out, generation.owner); uuid(out, generation.process);
        uuid(out, generation.kernel.boot); out.writeLong(generation.kernel.pid); out.writeLong(generation.kernel.startTicks);
        out.writeLong(generation.sequence);
        final var s = generation.state;
        out.writeLong(s.nextIdentity); out.writeInt(s.flags);
        out.writeInt(s.entries.size()); out.writeInt(s.actors.size());
        if (generation.version >= WORKER_SERVICE) out.writeInt(s.worker == null ? 0 : 1);
        for (final var e : s.entries) {
            out.writeLong(e.id); out.writeLong(e.operation); out.writeLong(e.generation);
            out.writeInt(e.kind); out.writeInt(e.flags); out.writeLong(e.charged); out.writeLong(e.actual);
            out.writeLong(e.group); out.writeLong(e.device); out.writeLong(e.inode);
            out.write(e.digest); out.writeLong(e.pendingMaximum);
        }
        for (final var a : s.actors) {
            out.writeLong(a.id); out.writeLong(a.allocation); out.writeLong(a.operation); out.writeLong(a.generation);
            out.writeInt(a.role); out.writeLong(a.thread); out.writeInt(a.cancelled ? 1 : 0);
            if(generation.version>=UI_SERVICE) {
                final var h=a.holder;uuid(out,h==null?new UUID(0,0):h.process.boot);
                out.writeLong(h==null?0:h.process.pid);out.writeLong(h==null?0:h.process.startTicks);out.writeLong(h==null?0:h.policy);
            }
        }
        if (s.worker != null) {
            final var w = s.worker;
            if (generation.version >= TRANSFER_SERVICE) out.writeInt(w.kind.ordinal());
            out.writeLong(w.id); out.writeLong(w.operation); out.writeLong(w.generation);
            out.writeLong(w.source); out.writeLong(w.copy); out.writeLong(w.output); out.writeLong(w.length);
            out.write(w.digest); out.writeInt(w.phase.ordinal()); out.writeInt(w.cancelled ? 1 : 0);
            uuid(out, w.job); uuid(out, w.incarnation); uuid(out, w.boot);
            out.writeLong(w.pid); out.writeLong(w.startTicks);
            if(generation.version>=PIXEL_SERVICE) {
                out.writeInt(w.ordinal);out.writeInt(w.width);out.writeInt(w.height);out.writeInt(w.imageLength);out.write(w.imageDigest);
            }
            if(generation.version>=INBOUND_SERVICE) out.writeInt(w.inboundStage.ordinal());
        }
        final var body = bytes.toByteArray();
        require(body.length == (generation.version >= WORKER_SERVICE ? WORKER_HEADER_BYTES : HEADER_BYTES)
                + s.entries.size() * ENTRY_BYTES + s.actors.size() * actorBytes(generation.version) + (s.worker == null ? 0 : workerBytes(generation.version)));
        out.write(sha256().digest(body)); out.flush();
        require(bytes.size() <= maximum(generation.version)); return bytes.toByteArray();
    }
    static Generation decode(byte[] bytes) throws IOException {
        require(bytes != null && bytes.length >= HEADER_BYTES + DIGEST_BYTES && bytes.length <= UI_MAX_BYTES);
        final int bodyLength = bytes.length - DIGEST_BYTES;
        require(MessageDigest.isEqual(sha256().digest(Arrays.copyOf(bytes, bodyLength)),
                Arrays.copyOfRange(bytes, bodyLength, bytes.length)));
        final var in = new DataInputStream(new ByteArrayInputStream(bytes, 0, bodyLength));
        require(in.readLong() == MAGIC);
        final int version = in.readInt(); require(version == LEGACY_MAIN || version == UNCAPPED_SERVICE || version == CAPPED_SERVICE || version == WORKER_SERVICE || version == TRANSFER_SERVICE || version == PIXEL_SERVICE || version == INBOUND_SERVICE || version == LIBRARY_SERVICE || version == UI_SERVICE || version == LIVE_SERVICE || version == GENERIC_SERVICE || version == CONFIG_SERVICE || archiveVersion(version));
        final var owner = uuid(in); final var process = uuid(in);
        final var kernel = new ProcessIdentity(uuid(in), in.readLong(), in.readLong());
        final long sequence = in.readLong();
        final long next = in.readLong(); final int flags = in.readInt();
        final int count = in.readInt(), actors = in.readInt();
        final int workers = version >= WORKER_SERVICE ? in.readInt() : 0;
        require(workers == 0 || workers == 1);
        require(count >= 1 && count <= ALLOCATION_LIMIT && actors >= 0 && actors <= SCOPE_LIMIT);
        require(bodyLength == (version >= WORKER_SERVICE ? WORKER_HEADER_BYTES : HEADER_BYTES)
                + count * ENTRY_BYTES + actors * actorBytes(version) + workers * workerBytes(version));
        final var entries = new ArrayList<Entry>(count);
        final var scopes = new ArrayList<Actor>(actors);
        for (int i = 0; i < count; i++) {
            final long id = in.readLong(), operation = in.readLong(), generation = in.readLong();
            final int kind = in.readInt(), f = in.readInt();
            final long charged = in.readLong(), actual = in.readLong(), group = in.readLong();
            final long device = in.readLong(), inode = in.readLong();
            final var digest = new byte[DIGEST_BYTES]; in.readFully(digest);
            entries.add(new Entry(id, operation, generation, kind, f, charged, actual, group,
                    device, inode, digest, in.readLong()));
        }
        for (int i = 0; i < actors; i++) {
            final long id = in.readLong(), allocation = in.readLong(), operation = in.readLong(), generation = in.readLong();
            final int role = in.readInt(); final long thread = in.readLong(); final int cancelled = in.readInt();
            require(cancelled == 0 || cancelled == 1);
            UiHolder holder=null;
            if(version>=UI_SERVICE) {
                final var boot=uuid(in);final long pid=in.readLong(),ticks=in.readLong(),policy=in.readLong();
                if(pid==0){require(boot.equals(new UUID(0,0)) && ticks==0 && policy==0);}
                else holder=new UiHolder(new ProcessIdentity(boot,pid,ticks),policy);
            }
            scopes.add(new Actor(id,allocation,operation,generation,role,thread,cancelled==1,holder));
        }
        Worker worker = null;
        if (workers == 1) {
            final int kind = version >= TRANSFER_SERVICE ? in.readInt() : WorkerKind.RASTER.ordinal();
            require(kind >= 0 && kind < WorkerKind.values().length);
            final long id = in.readLong(), operation = in.readLong(), generation = in.readLong();
            final long source = in.readLong(), copy = in.readLong(), output = in.readLong(), length = in.readLong();
            final var digest = new byte[DIGEST_BYTES]; in.readFully(digest);
            final int phase = in.readInt(), cancelled = in.readInt();
            require(phase >= 0 && phase < WorkerPhase.values().length && (cancelled == 0 || cancelled == 1));
            worker = new Worker(WorkerKind.values()[kind], id, operation, generation, source, copy, output, length, digest,
                    WorkerPhase.values()[phase], cancelled == 1, uuid(in), uuid(in), uuid(in), in.readLong(), in.readLong());
            if(version>=PIXEL_SERVICE) {
                final int ordinal=in.readInt(),width=in.readInt(),height=in.readInt(),imageLength=in.readInt();
                final var imageDigest=new byte[32];in.readFully(imageDigest);
                worker=worker.pixels(ordinal,width,height,imageLength,imageDigest);
            }
            if(version>=INBOUND_SERVICE) {
                final int stage=in.readInt();require(stage>=0 && stage<InboundStage.values().length);
                worker=worker.inbound(InboundStage.values()[stage],worker.output,worker.length,worker.digest());
            }
        }
        require(in.available() == 0);
        final var result = new Generation(version, owner, process, kernel, sequence, new State(next, flags, entries, scopes, worker));
        validate(result); return result;
    }
    private static void validate(Generation g) throws IOException {
        require(g != null && (g.version == LEGACY_MAIN || g.version == UNCAPPED_SERVICE || g.version == CAPPED_SERVICE
                || g.version == WORKER_SERVICE || g.version == TRANSFER_SERVICE || g.version == PIXEL_SERVICE || g.version == INBOUND_SERVICE || g.version == LIBRARY_SERVICE || g.version == UI_SERVICE || g.version == LIVE_SERVICE || g.version == GENERIC_SERVICE || g.version == CONFIG_SERVICE || archiveVersion(g.version))
                && g.owner != null && g.process != null && g.sequence > 0);
        require(g.kernel != null && g.kernel.boot != null && g.kernel.pid > 0 && g.kernel.startTicks > 0);
        final var s = g.state;
        require(s != null && s.nextIdentity > 0 && (s.flags & ~(g.version >= UNCAPPED_SERVICE ? 7 : 3)) == 0);
        require(s.entries.size() >= 1 && s.entries.size() <= ALLOCATION_LIMIT && s.actors.size() <= SCOPE_LIMIT);
        require(g.version >= WORKER_SERVICE || s.worker == null);
        if ((s.flags & 4) != 0) require(s.flags == 4 && s.entries.size() == 1 && s.actors.isEmpty() && s.worker == null);
        final var ids = new HashMap<Long, String>();
        final var operations = new HashMap<Long, String>();
        final var entries = new HashMap<Long, Entry>();
        final var groups = new HashMap<Long, List<Entry>>();
        long pending = 0, kept = 0, thumbs = 0, ordinary = 0, disk = 0;
        int infrastructure = 0;
        for (final var e : s.entries) {
            identity(ids, e.id, "allocation", s.nextIdentity, false);
            operation(ids, operations, e.operation, e.generation, (e.flags & 128) != 0, s.nextIdentity);
            require(e.kind >= 0 && e.kind < Kind.values().length && (e.flags & ~(archiveVersion(g.version) ? 8191 : g.version >= LIBRARY_SERVICE ? 4095 : 2047)) == 0);
            require(e.charged >= 0 && e.actual >= 0 && e.actual <= e.charged && e.digest.length == DIGEST_BYTES);
            final var kind = Kind.values()[e.kind];
            require(g.version >= TRANSFER_SERVICE || kind != Kind.TRANSFER_SCRATCH);
            require(g.version>=GENERIC_SERVICE || kind!=Kind.GENERIC_FILE);
            require(archiveVersion(g.version) || kind != Kind.ARCHIVE_TEMPORARY);
            require(e.charged <= (kind.payload ? payloadLimit(kind,g.version) : (g.version>=CONFIG_SERVICE && transferKind(kind)?GENERAL_PENDING_LIMIT:PENDING_LIMIT)));
            require(g.version>=PIXEL_SERVICE || (kind!=Kind.RASTER_WORKSPACE && kind!=Kind.PIXEL_WORKSPACE && kind!=Kind.PIXEL_PLANE));
            require(g.version>=INBOUND_SERVICE || (kind!=Kind.INBOUND_WORKSPACE && kind!=Kind.INBOUND_QUARANTINE));
            require(e.pendingMaximum >= 0 && e.pendingMaximum <= e.charged - e.actual);
            final boolean writer = (e.flags & 1) != 0, sealed = (e.flags & 2) != 0, retained = (e.flags & 4) != 0;
            final boolean infra = (e.flags & 256) != 0, opened = (e.flags & 512) != 0;
            require((e.flags & 2048) == 0 || (retained && sealed
                    && (kind == Kind.SELECTED_POST || kind == Kind.RAW_PAGE)));
            require((e.flags & LEGACY_RAW) == 0 || (kind == Kind.RAW_PAGE && (e.flags & 2048) != 0
                    && e.actual > 0 && e.actual <= ArchiveLimits.CURRENT_BYTES));
            require(!opened || (writer && e.device >= 0 && e.inode > 0));
            require(opened || (e.device == 0 && e.inode == 0));
            require(!sealed || (writer && opened && e.actual == e.charged && e.pendingMaximum == 0 && (e.flags & 16) == 0));
            require(e.actual == 0 || (writer && opened));
            require((e.flags & 16) == 0 || (writer && (e.flags & 8) != 0));
            require((e.flags & 64) == 0 || (e.flags & 8) != 0);
            require((e.flags & 1024) == 0 || ((e.flags & 8) != 0 && e.pendingMaximum == 0));
            require(!retained || sealed);
            require(retained == (e.group != 0));
            if (infra) {
                infrastructure++;
                require(kind == Kind.METADATA && e.charged == capacity(g.version) && e.actual == 0
                        && !writer && !opened && !sealed && !retained && e.pendingMaximum == 0
                        && (e.flags & (8 | 16 | 64 | 1024)) == 0);
            }
            if (retained) {
                require(kind == Kind.SELECTED_POST || kind == Kind.RAW_PAGE || kind == Kind.METADATA || kind == Kind.DERIVATIVE);
                identity(ids, e.group, "group", s.nextIdentity, true);
                groups.computeIfAbsent(e.group, key -> new ArrayList<>()).add(e);
                kept = add(kept, e.charged, keptLimit(g.version));
            } else {
                pending = add(pending, e.charged, g.version>=CONFIG_SERVICE?GENERAL_PENDING_LIMIT:PENDING_LIMIT);
                if (archiveDisk(kind, g.version)) disk = add(disk, e.charged, ArchiveLimits.TEMPORARY_BYTES);
                else if(g.version>=CONFIG_SERVICE && !transferKind(kind))ordinary=add(ordinary,e.charged,PENDING_LIMIT);
                if (kind == Kind.THUMBNAIL) thumbs = add(thumbs, e.charged, THUMBNAIL_LIMIT);
            }
            entries.put(e.id, e);
        }
        require(infrastructure == 1 && groups.size() <= KEPT_ITEM_LIMIT);
        for (final var group : groups.values()) {
            int roots = 0; final var first = group.get(0);
            for (final var member : group) {
                require(member.operation == first.operation && member.generation == first.generation);
                require((member.flags & 8) == (first.flags & 8));
                if (member.kind == Kind.SELECTED_POST.ordinal() || member.kind == Kind.RAW_PAGE.ordinal()) roots++;
            }
            // Deleted roots may already be physically removed; hidden remaining members retain the item slot.
            require(roots == 1 || (roots == 0 && (first.flags & 8) != 0));
        }
        final var writers = new HashSet<Long>();
        for (final var a : s.actors) {
            identity(ids, a.id, "scope", s.nextIdentity, false);
            operation(ids, operations, a.operation, a.generation, a.cancelled, s.nextIdentity);
            final var e = entries.get(a.allocation);
            require(e != null && (e.flags & 256) == 0 && a.thread > 0 && a.role >= 0 && a.role < Role.values().length);
            require((e.flags & 1024) == 0);
            if(a.holder!=null) {
                final var h=a.holder;
                require(g.version>=UI_SERVICE && uiPolicy(h.policy) && h.process!=null
                        && h.process.boot!=null && h.process.boot.version()==4 && h.process.boot.variant()==2
                        && h.process.boot.equals(g.kernel.boot) && h.process.pid>0 && h.process.pid<=Integer.MAX_VALUE
                        && h.process.pid!=g.kernel.pid && h.process.startTicks>0
                        && a.role==Role.CALLBACK.ordinal() && e.kind==Kind.PIXEL_WORKSPACE.ordinal()
                        && (e.flags&(1|2|4|16|256|512))==0);
            }
            if (a.role == Role.WRITER.ordinal()) {
                require(writers.add(a.allocation) && (e.flags & 1) != 0 && (e.flags & 2) == 0);
                require(a.operation == e.operation && a.generation == e.generation);
            }
        }
        for (final var e : s.entries) require(e.pendingMaximum == 0 || writers.contains(e.id));
        if (s.worker != null) {
            final var w = s.worker;
            identity(ids, w.id, "external worker", s.nextIdentity, false);
            operation(ids, operations, w.operation, w.generation, w.cancelled, s.nextIdentity);
            require(w.phase != null && w.job != null && w.job.version() == 4 && w.job.variant() == 2);
            require(w.boot != null && w.boot.equals(g.kernel.boot) && w.boot.version() == 4 && w.boot.variant() == 2);
            require(w.kind != null && (g.version >= TRANSFER_SERVICE || w.kind == WorkerKind.RASTER));
            require(w.incarnation != null && w.digest.length == DIGEST_BYTES && w.length >= 0
                    && w.length <= (w.kind == WorkerKind.RASTER ? 4L * 1024 * 1024 : payloadLimit(Kind.GENERIC_FILE,g.version)));
            if(w.kind==WorkerKind.INBOUND) validateInbound(g,w,entries);
            else {
            require(w.inboundStage==InboundStage.NONE);
            require(w.source != w.copy && w.source != w.output && w.copy != w.output);
            for (long id : new long[]{w.source, w.copy, w.output}) {
                final var e = entries.get(id);
                require(e != null);
                if (w.kind == WorkerKind.RASTER || id != w.source) {
                    require(e.operation == w.operation && e.generation == w.generation);
                    require((e.flags & 4) == 0);
                }
                require((e.flags & (256 | 1024)) == 0);
            }
            final var source = entries.get(w.source);
            final var copy = entries.get(w.copy);
            final var output = entries.get(w.output);
            require((source.flags & 2) != 0 && source.actual == w.length && MessageDigest.isEqual(source.digest, w.digest));
            if (w.kind == WorkerKind.RASTER) {
                require(source.kind == Kind.SOURCE_RASTER.ordinal() && copy.kind == Kind.DECODED_PART.ordinal()
                        && output.kind == Kind.DERIVATIVE.ordinal());
                require(copy.charged >= w.length && output.charged > 0);
            } else if(w.kind==WorkerKind.PIXELS) {
                require(g.version>=PIXEL_SERVICE && source.operation!=w.operation && source.kind==Kind.SELECTED_POST.ordinal());
                require(w.ordinal>=0 && w.ordinal<64 && w.width>0 && w.height>0 && w.width<=4096 && w.height<=4096
                        && (long)w.width*w.height<=4_000_000 && w.imageLength>0 && w.imageLength<=4*1024*1024
                        && w.length>=1 && w.length<=SelectedPostCodec.MAX_PACKAGE_BYTES && w.imageLength<=w.length);
                require(copy.kind==Kind.PIXEL_WORKSPACE.ordinal() && output.kind==Kind.PIXEL_PLANE.ordinal()
                        && copy.charged>=pixelWorkspaceBytes(w.length,w.imageLength,w.width,w.height) && output.charged>=4L*w.width*w.height);
                for(final var e:new Entry[]{copy,output}) require(e.actual==0 && e.pendingMaximum==0 && (e.flags&(1|2|16|512))==0);
            } else {
                require(source.operation != w.operation && (source.kind == Kind.SELECTED_POST.ordinal()
                        || source.kind == Kind.RAW_PAGE.ordinal() || g.version>=GENERIC_SERVICE && (source.kind==Kind.GENERIC_FILE.ordinal() || source.kind==Kind.INBOUND_QUARANTINE.ordinal())));
                require((source.flags & 16) == 0 && (source.flags & 512) != 0);
                require(copy.kind == Kind.TRANSFER_COPY.ordinal() && output.kind == Kind.TRANSFER_SCRATCH.ordinal());
                require(copy.charged == Math.max(1, w.length)
                        && output.charged == Math.max(1, w.length) + workingBytes(g.version));
                require(w.cancelled || (source.flags & 8) == 0);
                for (final var e : new Entry[]{copy, output})
                    require(e.actual == 0 && e.pendingMaximum == 0 && (e.flags & (1 | 2 | 16 | 512)) == 0
                            && ((e.flags & 8) != 0) == w.cancelled);
            }
            }
            require(w.kind==WorkerKind.PIXELS || (w.ordinal==-1 && w.width==0 && w.height==0 && w.imageLength==0
                    && MessageDigest.isEqual(w.imageDigest,new byte[32])));
            final boolean unknown = w.pid == 0 && w.startTicks == 0 && w.incarnation.equals(new UUID(0, 0));
            final boolean known = w.pid > 0 && w.pid <= Integer.MAX_VALUE && w.startTicks > 0
                    && w.incarnation.version() == 4 && w.incarnation.variant() == 2 && w.pid != g.kernel.pid;
            require(unknown || known);
            require(w.phase != WorkerPhase.SPAWN_PENDING || unknown);
            require(w.phase != WorkerPhase.REGISTERED || known);
            require((w.phase != WorkerPhase.RETIRING && w.phase != WorkerPhase.RETIRED) || w.cancelled);
            require((w.phase != WorkerPhase.SPAWN_PENDING && w.phase != WorkerPhase.REGISTERED) || !w.cancelled);
        }
    }
    private static void validateInbound(Generation g,Worker w,Map<Long,Entry> entries) throws IOException {
        require(g.version>=INBOUND_SERVICE && w.source==0 && w.inboundStage!=null && w.inboundStage!=InboundStage.NONE);
        final var control=entries.get(w.copy);
        require(control!=null && control.kind==Kind.INBOUND_WORKSPACE.ordinal()
                && control.operation==w.operation && control.generation==w.generation
                && control.charged>=workingBytes(g.version)+INBOUND_WRITER_BYTES && control.actual==0 && control.pendingMaximum==0
                && (control.flags&(1|2|4|16|256|512|1024))==0 && ((control.flags&8)!=0)==w.cancelled);
        if(w.inboundStage==InboundStage.CONTROL) {
            require(w.output==0 && w.length==0 && MessageDigest.isEqual(w.digest,new byte[32]));
        } else {
            require(w.phase!=WorkerPhase.SPAWN_PENDING && w.pid>0 && w.startTicks>0
                    && w.incarnation.version()==4 && w.incarnation.variant()==2);
            require(w.output>0 && w.output!=w.copy);
            final var output=entries.get(w.output);
            require(output!=null && output.kind==Kind.INBOUND_QUARANTINE.ordinal()
                    && output.operation==w.operation && output.generation==w.generation
                    && output.charged==w.length && (output.flags&(4|256|1024))==0
                    && ((output.flags&8)!=0)==w.cancelled);
            if(w.inboundStage==InboundStage.ACCEPTED) {
                require((output.flags&2)==0 && MessageDigest.isEqual(w.digest,new byte[32]));
            } else require((output.flags&2)!=0 && (output.flags&16)==0 && output.actual==w.length
                    && MessageDigest.isEqual(output.digest,w.digest));
        }
    }
    private static void identity(Map<Long, String> ids, long id, String role, long next, boolean repeated) throws IOException {
        require(id > 0 && id < next);
        final var old = ids.putIfAbsent(id, role);
        require(old == null || (repeated && old.equals(role)));
    }
    private static void operation(Map<Long, String> ids, Map<Long, String> operations,
                                  long id, long generation, boolean cancelled, long next) throws IOException {
        require(generation > 0); identity(ids, id, "operation", next, true);
        final String value = generation + ":" + cancelled;
        final var old = operations.putIfAbsent(id, value); require(old == null || old.equals(value));
    }
    private static long add(long before, long amount, long limit) throws IOException {
        require(amount >= 0 && amount <= limit - before); return before + amount;
    }
    private static void uuid(DataOutputStream out, UUID value) throws IOException {
        out.writeLong(value.getMostSignificantBits()); out.writeLong(value.getLeastSignificantBits());
    }
    private static UUID uuid(DataInputStream in) throws IOException { return new UUID(in.readLong(), in.readLong()); }
    private static void require(boolean value) throws IOException { if (!value) throw new IOException("Invalid owned journal"); }
}
