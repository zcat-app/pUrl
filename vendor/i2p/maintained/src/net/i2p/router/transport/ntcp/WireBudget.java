package net.i2p.router.transport.ntcp;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.SocketChannel;

/** One generation's actual NTCP and owned TLS channel bytes. No rate/readiness or retirement receipt. */
public final class WireBudget {
    public static final long LIMIT_BYTES = 256L * 1024 * 1024;
    public enum Cause { BYTE_LIMIT, CHANNEL_LIMIT, OWNERSHIP, CLOSE_UNPROVED, COUNTER_OVERFLOW, STOP }
    public interface TerminalOwner {
        /** Must retire the private process without returning. No counter/lease monitor is held. */
        void retire(Cause cause);
    }
    public static final class Snapshot {
        public final long received, sent, total;
        public final int peers, reseeds, peerLimit;
        public final Cause terminal;
        private Snapshot(WireBudget budget) {
            received = budget.received; sent = budget.sent; total = budget.total;
            peers = budget.peers; reseeds = budget.reseeds; peerLimit = budget.peerLimit;
            terminal = budget.terminal;
        }
    }
    private final TerminalOwner owner;
    private long received, sent, total;
    private int peers, reseeds, peerLimit;
    private Cause terminal;
    public WireBudget(TerminalOwner owner) {
        if (owner == null) throw new IllegalArgumentException("Missing terminal owner");
        this.owner = owner;
    }
    /** Called by the binding at transport startup with the existing effective upstream peer limit. */
    void freezePeerLimit(int value) {
        boolean invalid, first = false;
        Cause retained;
        synchronized (this) {
            invalid = terminal != null || value <= 0 || peerLimit != 0 && peerLimit != value;
            if (!invalid) peerLimit = value;
            else if (terminal == null) { terminal = Cause.OWNERSHIP; first = true; }
            retained = terminal;
        }
        if (invalid) terminalOutsideMonitor(retained, first);
    }
    public synchronized Snapshot snapshot() { return new Snapshot(this); }
    public synchronized void requireOpen() throws ClosedChannelException {
        if (terminal != null) throw new ClosedChannelException();
    }
    Lease reservePeer() { return reserve(true); }
    /** Only one owned fixed reseed channel, sharing the same immutable aggregate ceiling. */
    public Lease reserveReseed() { return reserve(false); }
    private Lease reserve(boolean peer) {
        Cause failure = null;
        boolean first = false;
        synchronized (this) {
            if (terminal != null) failure = terminal;
            else if (peer && peerLimit <= 0) failure = Cause.OWNERSHIP;
            else if (peer ? peers >= peerLimit : reseeds >= 1) failure = Cause.CHANNEL_LIMIT;
            else if (peer) peers++;
            else reseeds++;
            if (failure != null && terminal == null) { terminal = failure; first = true; }
        }
        if (failure != null) terminalOutsideMonitor(failure, first);
        return new Lease(this, peer);
    }
    private void release(boolean peer) {
        boolean invalid;
        synchronized (this) {
            invalid = peer ? peers <= 0 : reseeds <= 0;
            if (!invalid) { if (peer) peers--; else reseeds--; }
        }
        if (invalid) refuse(Cause.OWNERSHIP);
    }
    /** Charge even a previously admitted operation returning after concurrent close/terminal. */
    private void charge(boolean receive, int actual) {
        if (actual <= 0) return;
        Cause failure = null;
        boolean first = false;
        synchronized (this) {
            try {
                long direction = Math.addExact(receive ? received : sent, actual);
                long combined = Math.addExact(total, actual);
                if (receive) received = direction; else sent = direction;
                total = combined;
                if (combined >= LIMIT_BYTES && terminal == null) failure = Cause.BYTE_LIMIT;
            } catch (ArithmeticException overflow) { failure = Cause.COUNTER_OVERFLOW; }
            if (failure != null && terminal == null) { terminal = failure; first = true; }
        }
        if (failure != null) terminalOutsideMonitor(failure, first);
    }
    public void stop() { refuse(Cause.STOP); }
    void refuse(Cause cause) {
        boolean first;
        Cause retained;
        synchronized (this) {
            first = terminal == null;
            if (first) terminal = cause;
            retained = terminal;
        }
        terminalOutsideMonitor(retained, first);
    }
    private void terminalOutsideMonitor(Cause retained, boolean first) {
        if (first) owner.retire(retained);
        // An owner returning/throwing cannot reopen this budget or authorize further I/O.
        throw new TerminalReturnedError();
    }
    public static final class TerminalReturnedError extends Error {
        private TerminalReturnedError() { super("Wire budget terminal owner did not retire"); }
    }
    /** Single actual channel incarnation. Close and cleanup do not release a returning I/O operation. */
    public static final class Lease {
        private final WireBudget budget;
        private final boolean peer;
        private SocketChannel channel;
        private boolean bound, closing, cleanup, released;
        private boolean closeClaimed, closeProved, closeFailed;
        private int inFlight;
        private Lease(WireBudget budget, boolean peer) { this.budget = budget; this.peer = peer; }
        /** Bounded scalar observation only; no admission or physical-retirement authority. */
        public synchronized int activeOperations() { return inFlight; }
        public void bind(SocketChannel value) {
            boolean invalid;
            synchronized (this) {
                invalid = value == null || bound || closing || released;
                try { budget.requireOpen(); }
                catch (ClosedChannelException stopped) { invalid = true; }
                if (!invalid) { channel = value; bound = true; }
            }
            if (invalid) budget.refuse(Cause.OWNERSHIP);
        }
        public void requireOpen() throws ClosedChannelException {
            synchronized (this) {
                budget.requireOpen();
                if (closing || released) throw new ClosedChannelException();
            }
        }
        private SocketChannel begin() throws IOException {
            synchronized (this) {
                budget.requireOpen();
                if (!bound || closing || released) throw new ClosedChannelException();
                inFlight++;
                return channel;
            }
        }
        private void end() {
            boolean release;
            synchronized (this) {
                inFlight--;
                if (inFlight < 0) throw new AssertionError("Unpaired channel operation");
                release = cleanup && closeProved && !closeFailed && inFlight == 0 && !released;
                if (release) released = true;
            }
            if (release) budget.release(peer);
        }
        /** Exactly one actual read return, charged before any caller validation or next read. */
        public int read(ByteBuffer target) throws IOException {
            SocketChannel owned = begin();
            try {
                int actual = owned.read(target);
                budget.charge(true, actual);
                return actual;
            } finally { end(); }
        }
        /** Exactly one actual write return, not a requested length or completed-buffer capacity. */
        public int write(ByteBuffer source) throws IOException {
            SocketChannel owned = begin();
            try {
                int actual = owned.write(source);
                budget.charge(false, actual);
                return actual;
            } finally { end(); }
        }
        void requireChannel(SocketChannel value) {
            boolean invalid;
            synchronized (this) { invalid = !bound || channel != value; }
            if (invalid) budget.refuse(Cause.OWNERSHIP);
        }
        /** Stops new I/O; occupancy stays held through upstream cleanup and previously admitted I/O. */
        public void closeChannel() {
            SocketChannel owned;
            boolean invalid;
            synchronized (this) {
                closing = true;
                if (closeProved && !closeFailed) return;
                invalid = closeClaimed || closeFailed;
                if (invalid) closeFailed = true;
                else closeClaimed = true;
                owned = channel;
            }
            if (invalid) budget.refuse(Cause.CLOSE_UNPROVED);
            boolean proved = owned == null;
            if (owned != null) {
                try { owned.close(); proved = !owned.isOpen(); }
                catch (IOException unproved) { proved = false; }
            }
            synchronized (this) {
                if (!proved) closeFailed = true;
                closeProved = proved && !closeFailed;
                invalid = !closeProved;
            }
            if (invalid) budget.refuse(Cause.CLOSE_UNPROVED);
        }
        public void cleanupComplete() {
            boolean invalid, release;
            synchronized (this) {
                invalid = !closing || !closeProved || closeFailed || channel != null && channel.isOpen();
                release = !invalid && inFlight == 0 && !released;
                if (!invalid) cleanup = true;
                if (release) released = true;
            }
            if (invalid) budget.refuse(Cause.CLOSE_UNPROVED);
            if (release) budget.release(peer);
        }
        /** For a null accept or an unpublished failed channel: no engine cleanup owner exists. */
        void closeUnpublished() { closeChannel(); cleanupComplete(); }
    }
}
