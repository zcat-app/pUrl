package crypto.crab.app.purl.ui.web;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import crypto.crab.app.purl.utils.NymDestinationPolicy.CredentialLink;
import okhttp3.HttpUrl;

/**
 * One WebView's internal load capabilities. URL equality only restricts a capability;
 * it never establishes which browser document initiated an unmarked callback.
 *
 * Retained payloads remain owned by this registry until claimed or disposed. The
 * disposer must retire the request handle (which queues response cleanup), never
 * synchronously close an unread body. All disposer calls occur outside the lock.
 * The Activity supplies monotonic milliseconds and schedules expire at deadlines.
 */
final class RedirectHandoffRegistry<T> implements AutoCloseable {
    public static final String HEADER = "X-Purl-Redirect-Token";
    static final int MAX_RESERVED_TARGETS = 256;
    static final int MAX_ACTIVE_TICKETS = 16;
    static final long TTL_MILLIS = 30_000;

    enum Outcome { NORMAL, FETCH, RETAINED, REJECT }

    static final class Ticket {
        final String nonce;
        final String target;
        final long expiresAtMillis;
        private final CredentialLink initialLink;

        private Ticket(final String target, final long expiresAtMillis, final CredentialLink initialLink) {
            nonce = UUID.randomUUID().toString();
            this.target = target;
            this.expiresAtMillis = expiresAtMillis;
            this.initialLink = initialLink;
        }
    }

    static final class Decision<T> {
        final Outcome outcome;
        final T payload;
        final CredentialLink initialLink;
        private final Object epoch;

        private Decision(final Outcome outcome, final T payload, final Object epoch) {
            this(outcome, payload, epoch, null);
        }

        private Decision(final Outcome outcome, final T payload, final Object epoch, final CredentialLink initialLink) {
            this.outcome = outcome;
            this.payload = payload;
            this.epoch = epoch;
            this.initialLink = initialLink;
        }
    }

    private static final class Entry<T> {
        final Ticket ticket;
        final T payload; // Null only for an explicit application-authorized fetch.

        private Entry(final Ticket ticket, final T payload) {
            this.ticket = ticket;
            this.payload = payload;
        }
    }

    private final Object lock = new Object();
    private final Map<String, Entry<T>> active = new HashMap<>();
    // Never evict while this WebView exists: an old carrier can lose its marker.
    private final Set<String> reserved = new HashSet<>();
    private final Consumer<T> disposer;
    private Object epoch = new Object();
    private boolean accepting = true;
    private boolean closed;

    RedirectHandoffRegistry(final Consumer<T> disposer) {
        this.disposer = Objects.requireNonNull(disposer);
    }

    /** Takes ownership even on rejection. Null return means no load may be issued. */
    Ticket retain(final String address, final T payload, final long nowMillis) {
        return issue(address, Objects.requireNonNull(payload), nowMillis, null);
    }

    /** Only an explicit app load/reload action may call this, never an ambient callback. */
    Ticket authorizeFetch(final String address, final long nowMillis) {
        return issue(address, null, nowMillis, null);
    }

    /** The initial explicit Nym load may carry the separately confirmed original address. */
    Ticket authorizeNymInitial(final CredentialLink link, final long nowMillis) {
        return issue(link.original(), null, nowMillis, link);
    }

    /** Advisory for explicit app loading only; claim always makes the admission decision. */
    boolean requiresFetchToken(final String address) {
        final String target = canonicalTarget(address);
        synchronized (lock) { return target != null && reserved.contains(target); }
    }

    /** Recheck immediately before the UI issues its queued internal load. */
    boolean isActive(final Ticket ticket, final long nowMillis) {
        final var abandoned = new ArrayList<T>();
        final boolean result;
        synchronized (lock) {
            expireLocked(nowMillis, abandoned);
            final var entry = ticket == null ? null : active.get(ticket.nonce);
            result = accepting && !closed && entry != null && entry.ticket == ticket;
        }
        dispose(abandoned);
        return result;
    }

    long nextExpiryMillis() {
        synchronized (lock) {
            long next = Long.MAX_VALUE;
            for (final var entry : active.values()) next = Math.min(next, entry.ticket.expiresAtMillis);
            return next;
        }
    }

    private Ticket issue(final String address, final T payload, final long nowMillis, final CredentialLink initialLink) {
        final var abandoned = new ArrayList<T>();
        final String target = canonicalTarget(address);
        final String withoutCredentials = initialLink == null ? null : canonicalTarget(initialLink.clean());
        Ticket ticket = null;
        synchronized (lock) {
            expireLocked(nowMillis, abandoned);
            final int newTarget = reserved.contains(target) ? 0 : 1;
            final int newCleanTarget = withoutCredentials == null || withoutCredentials.equals(target)
                    || reserved.contains(withoutCredentials) ? 0 : 1;
            if (accepting && !closed && target != null
                    && active.size() < MAX_ACTIVE_TICKETS
                    && reserved.size() + newTarget + newCleanTarget <= MAX_RESERVED_TARGETS) {
                ticket = new Ticket(target, nowMillis + TTL_MILLIS, initialLink);
                reserved.add(target);
                // A provider can omit the user information from its callback.
                if (withoutCredentials != null) reserved.add(withoutCredentials);
                active.put(ticket.nonce, new Entry<>(ticket, payload));
            } else if (payload != null) abandoned.add(payload);
        }
        dispose(abandoned);
        return ticket;
    }

    /**
     * Call before notice attribution, accounting, local fallbacks or network creation.
     * FETCH requires removing HEADER before printing/building/sending the request.
     * RETAINED transfers the payload; caller must recheck handle/transport and dispose
     * it on every failed conversion/delivery. Only FETCH permits one new HTTP call;
     * a RETAINED claim must never refetch its already acquired response.
     */
    Decision<T> claim(final Map<String, String> headers, final String address,
                      final boolean mainFrame, final String method, final long nowMillis) {
        return claim(headers, address, mainFrame, method, nowMillis, false);
    }

    Decision<T> claim(final Map<String, String> headers, final String address,
                      final boolean mainFrame, final String method, final long nowMillis,
                      final boolean allowNymInitial) {
        int markerCount = 0;
        String marker = null;
        for (final var header : headers.entrySet()) {
            if (HEADER.equalsIgnoreCase(header.getKey())) {
                markerCount++;
                marker = header.getValue();
            }
        }
        final var abandoned = new ArrayList<T>();
        final String target = canonicalTarget(address);
        Decision<T> result;
        synchronized (lock) {
            expireLocked(nowMillis, abandoned);
            if (!accepting || closed) {
                result = new Decision<>(Outcome.REJECT, null, epoch);
            } else if (markerCount == 0) {
                result = new Decision<>(target != null && reserved.contains(target)
                        ? Outcome.REJECT : Outcome.NORMAL, null, epoch);
            } else {
                final var entry = markerCount == 1 && marker != null ? active.get(marker) : null;
                if (entry == null || !mainFrame || !"GET".equals(method)
                        || !matchesTarget(entry.ticket, target, allowNymInitial)) {
                    // Do not consume a valid entry on wrong-target/method/frame claims.
                    result = new Decision<>(Outcome.REJECT, null, epoch);
                } else {
                    active.remove(marker);
                    result = new Decision<>(entry.payload == null ? Outcome.FETCH : Outcome.RETAINED,
                            entry.payload, epoch, entry.ticket.initialLink);
                }
            }
        }
        dispose(abandoned);
        return result;
    }

    private static boolean matchesTarget(final Ticket ticket, final String target, final boolean allowNymInitial) {
        if (ticket.initialLink == null) return ticket.target.equals(target);
        return allowNymInitial && (ticket.target.equals(target)
                || java.util.Objects.equals(canonicalTarget(ticket.initialLink.clean()), target));
    }

    /** Recheck FETCH after creating its request handle, closing the claim/admission race. */
    boolean isCurrent(final Decision<T> decision) {
        synchronized (lock) {
            return accepting && !closed && decision != null && decision.epoch == epoch;
        }
    }

    void cancel(final Ticket ticket) {
        if (ticket == null) return;
        final var abandoned = new ArrayList<T>();
        synchronized (lock) {
            final var entry = active.get(ticket.nonce);
            if (entry != null && entry.ticket == ticket) {
                active.remove(ticket.nonce);
                if (entry.payload != null) abandoned.add(entry.payload);
            }
        }
        dispose(abandoned);
    }

    void expire(final long nowMillis) {
        final var abandoned = new ArrayList<T>();
        synchronized (lock) { expireLocked(nowMillis, abandoned); }
        dispose(abandoned);
    }

    private void expireLocked(final long nowMillis, final List<T> abandoned) {
        final var iterator = active.values().iterator();
        while (iterator.hasNext()) {
            final var entry = iterator.next();
            if (nowMillis >= entry.ticket.expiresAtMillis) {
                iterator.remove();
                if (entry.payload != null) abandoned.add(entry.payload);
            }
        }
    }

    void invalidate() { invalidate(false, false); }
    void pause() { invalidate(true, false); }
    @Override public void close() { invalidate(true, true); }

    void resume() {
        synchronized (lock) { if (!closed) accepting = true; }
    }

    private void invalidate(final boolean pause, final boolean destroy) {
        final var abandoned = new ArrayList<T>();
        synchronized (lock) {
            epoch = new Object();
            if (pause) accepting = false;
            if (destroy) closed = true;
            for (final var entry : active.values()) {
                if (entry.payload != null) abandoned.add(entry.payload);
            }
            active.clear();
        }
        dispose(abandoned);
    }

    private void dispose(final List<T> abandoned) {
        for (final var payload : abandoned) {
            try { disposer.accept(payload); }
            catch (RuntimeException ignored) {
                // A failing cleanup must not strand the remaining owned payloads.
            }
        }
    }

    static String canonicalTarget(final String address) {
        if (address == null) return null;
        final var url = HttpUrl.parse(address);
        return url == null ? null : url.newBuilder().fragment(null).build().toString();
    }
}
