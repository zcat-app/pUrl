package crypto.crab.app.purl.i2p;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class I2pPeerProcessTest {
    private static final String MAIN = "crypto.crab.app.purl";
    private static final String WORKER = "crypto.crab.app.purl:i2p_prepare";
    private static final String OTHER = "crypto.crab.app.purl:owned_content";
    private static final int UID = 11103;

    @Test public void matchesPeerRequiresSelfAndExactUniquePeer() {
        final List<I2pPeerProcess.Entry> valid = Arrays.asList(
                new I2pPeerProcess.Entry(100, UID, MAIN),
                new I2pPeerProcess.Entry(200, UID, WORKER)
        );
        assertTrue(I2pPeerProcess.matchesPeer(valid, 100, UID, MAIN, 200, WORKER));
        assertTrue(I2pPeerProcess.matchesPeer(valid, 200, UID, WORKER, 100, MAIN));
        // Wrong UID, own PID, wrong role, missing self, null list, duplicate peer.
        assertFalse(I2pPeerProcess.matchesPeer(valid, 100, UID + 1, MAIN, 200, WORKER));
        assertFalse(I2pPeerProcess.matchesPeer(valid, 100, UID, MAIN, 100, WORKER));
        assertFalse(I2pPeerProcess.matchesPeer(valid, 100, UID, MAIN, 200, OTHER));
        assertFalse(I2pPeerProcess.matchesPeer(null, 100, UID, MAIN, 200, WORKER));
        assertFalse(I2pPeerProcess.matchesPeer(Collections.singletonList(new I2pPeerProcess.Entry(200, UID, WORKER)),
                100, UID, MAIN, 200, WORKER));
        final List<I2pPeerProcess.Entry> duplicate = Arrays.asList(
                new I2pPeerProcess.Entry(100, UID, MAIN),
                new I2pPeerProcess.Entry(200, UID, WORKER),
                new I2pPeerProcess.Entry(200, UID, WORKER)
        );
        assertFalse(I2pPeerProcess.matchesPeer(duplicate, 100, UID, MAIN, 200, WORKER));
        assertFalse(I2pPeerProcess.matchesPeer(valid, 100, UID, MAIN, 200, MAIN));
    }

    @Test public void workerPresenceRequiresPositiveSelfObservation() {
        assertEquals(I2pPeerProcess.WorkerPresence.ABSENT, I2pPeerProcess.workerPresence(
                Collections.singletonList(new I2pPeerProcess.Entry(100, UID, MAIN)), 100, UID, MAIN, WORKER));
        assertEquals(I2pPeerProcess.WorkerPresence.PRESENT, I2pPeerProcess.workerPresence(
                Arrays.asList(new I2pPeerProcess.Entry(100, UID, MAIN), new I2pPeerProcess.Entry(200, UID, WORKER)),
                100, UID, MAIN, WORKER));
        assertEquals(I2pPeerProcess.WorkerPresence.UNKNOWN, I2pPeerProcess.workerPresence(null, 100, UID, MAIN, WORKER));
        assertEquals(I2pPeerProcess.WorkerPresence.UNKNOWN, I2pPeerProcess.workerPresence(
                Collections.emptyList(), 100, UID, MAIN, WORKER));
        assertEquals(I2pPeerProcess.WorkerPresence.UNKNOWN, I2pPeerProcess.workerPresence(
                Collections.singletonList(new I2pPeerProcess.Entry(100, UID, OTHER)), 100, UID, MAIN, WORKER));
    }

    @Test public void classifyPidDistinguishesSameRoleOtherRoleAbsentAndUnknown() {
        final List<I2pPeerProcess.Entry> entries = Arrays.asList(
                new I2pPeerProcess.Entry(100, UID, MAIN),
                new I2pPeerProcess.Entry(200, UID, WORKER),
                new I2pPeerProcess.Entry(300, UID, OTHER)
        );
        assertEquals(I2pPeerProcess.PidRole.SAME_ROLE, I2pPeerProcess.classifyPid(entries, 100, UID, MAIN, 200, WORKER));
        assertEquals(I2pPeerProcess.PidRole.OTHER_ROLE, I2pPeerProcess.classifyPid(entries, 100, UID, MAIN, 300, WORKER));
        assertEquals(I2pPeerProcess.PidRole.ABSENT, I2pPeerProcess.classifyPid(entries, 100, UID, MAIN, 400, WORKER));
        assertEquals(I2pPeerProcess.PidRole.UNKNOWN, I2pPeerProcess.classifyPid(null, 100, UID, MAIN, 200, WORKER));
        assertEquals(I2pPeerProcess.PidRole.UNKNOWN, I2pPeerProcess.classifyPid(
                Collections.singletonList(new I2pPeerProcess.Entry(300, UID, OTHER)), 100, UID, MAIN, 300, WORKER));
        final List<I2pPeerProcess.Entry> conflicting = Arrays.asList(
                new I2pPeerProcess.Entry(100, UID, MAIN),
                new I2pPeerProcess.Entry(300, UID, WORKER),
                new I2pPeerProcess.Entry(300, UID, OTHER)
        );
        assertEquals(I2pPeerProcess.PidRole.UNKNOWN, I2pPeerProcess.classifyPid(conflicting, 100, UID, MAIN, 300, WORKER));
    }
}
