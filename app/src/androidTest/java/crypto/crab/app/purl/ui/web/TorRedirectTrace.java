package crypto.crab.app.purl.ui.web;

import android.os.SystemClock;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;

/** Only the synthetic Tor redirect test opts in. Join relay and TLS observations by loopback port. */
final class TorRedirectTrace {
    private final long start = SystemClock.elapsedRealtime();
    private final List<String> events = new ArrayList<>();
    private final Set<Integer> upstream = new HashSet<>();
    private final Set<Integer> finished = new HashSet<>();
    private final List<Integer> peers = new ArrayList<>();
    private final List<String> requests = new ArrayList<>();

    synchronized void event(String message) {
        if (events.size() < 64) events.add((SystemClock.elapsedRealtime() - start) + "ms " + message);
    }

    synchronized void connected(int client, int source, int destination) {
        upstream.add(source);
        event("SOCKS client=" + client + " source=" + source + " target=127.0.0.1:" + destination);
    }

    synchronized void request(int peer, String method, String path) {
        peers.add(peer);
        requests.add(method + " " + path);
        event("TLS peer=" + peer + " " + method + " " + path);
    }

    synchronized void assertRelayed(List<String> expected) {
        assertEquals(expected, requests);
        assertEquals("Each request arrived from a distinct relay socket", expected.size(), new HashSet<>(peers).size());
        assertEquals("Only relay sockets delivered requests", upstream, new HashSet<>(peers));
    }

    synchronized void finished(int peer) {
        finished.add(peer);
        event("closed peer=" + peer);
        notifyAll();
    }

    synchronized String describeAfterDrain() {
        final long deadline = SystemClock.elapsedRealtime() + 4500;
        while (!finished.containsAll(upstream)) {
            long remaining = deadline - SystemClock.elapsedRealtime();
            if (remaining <= 0) break;
            try { wait(remaining); }
            catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return events.toString();
    }
}
