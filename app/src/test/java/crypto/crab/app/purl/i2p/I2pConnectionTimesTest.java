package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import org.junit.Test;

public final class I2pConnectionTimesTest {
    @Test public void immutableReceiptSubtractsDeliveryDelayAndPreservesIdentity() {
        final var ports = new int[]{41001}; final var ids = new long[]{7};
        final var idle = new long[]{500}; final var active = new long[]{3000};
        final var table = I2pConnectionTimes.decode(1000, ports, ids, idle, active, 1050);
        ports[0] = 42000; ids[0] = 8; idle[0] = 60000; active[0] = 900000;
        final var remaining = table.find(41001, 7, 1200); assertNotNull(remaining);
        assertEquals(7, remaining.incarnation); assertEquals(300, remaining.idleMs); assertEquals(2800, remaining.activeMs);
        assertEquals(7, table.find(41001, 0, 1200).incarnation);
        assertNull(table.find(41001, 8, 1200)); assertNull(table.find(42000, 0, 1200));
        assertNull(table.find(0, 0, 1200)); assertNull(table.find(41001, -1, 1200));
    }

    @Test public void initialIncarnationRequiresObservationStrictlyAfterActualAcquisition() {
        final var table = I2pConnectionTimes.decode(1000, new int[]{41001}, new long[]{7}, new long[]{20}, new long[]{30}, 1000);
        assertFalse(table.observedAfter(1001)); assertFalse(table.observedAfter(1000));
        assertTrue(table.observedAfter(999));
    }

    @Test public void expiryAndStalenessNeverInventAFreshTimeoutOrClosureReceipt() {
        final var table = I2pConnectionTimes.decode(1000, new int[]{41001}, new long[]{7}, new long[]{20}, new long[]{30}, 1000);
        final var elapsed = table.find(41001, 7, 1100); assertNotNull(elapsed);
        assertEquals(0, elapsed.idleMs); assertEquals(0, elapsed.activeMs);
        assertNotNull(table.find(41001, 7, 3000));
        assertNull(table.find(41001, 7, 3001)); assertNull(table.find(41001, 7, 999));
    }

    @Test public void actualRefreshMayExtendIdleWhileActiveOriginRemainsFixed() {
        final var before = I2pConnectionTimes.decode(1000, new int[]{41001}, new long[]{7}, new long[]{50}, new long[]{3000}, 1000);
        final var after = I2pConnectionTimes.decode(1010, new int[]{41001}, new long[]{7}, new long[]{60}, new long[]{2990}, 1010);
        assertTrue(after.find(41001, 7, 1020).idleMs > before.find(41001, 7, 1020).idleMs);
        assertEquals(before.find(41001, 7, 1020).activeMs, after.find(41001, 7, 1020).activeMs);
        final var empty = I2pConnectionTimes.decode(1020, new int[0], new long[0], new long[0], new long[0], 1020);
        assertNull(empty.find(41001, 7, 1020));
    }

    @Test public void malformedLengthsOversizedAndMissingTablesRefuse() {
        refused(1000, null, new long[0], new long[0], new long[0], 1000);
        refused(1000, new int[0], null, new long[0], new long[0], 1000);
        refused(1000, new int[0], new long[0], null, new long[0], 1000);
        refused(1000, new int[0], new long[0], new long[0], null, 1000);
        refused(1000, new int[]{41001}, new long[0], new long[]{1}, new long[]{1}, 1000);
        refused(1000, new int[]{41001}, new long[]{1}, new long[0], new long[]{1}, 1000);
        refused(1000, new int[]{41001}, new long[]{1}, new long[]{1}, new long[0], 1000);
        refused(1000, new int[17], new long[17], new long[17], new long[17], 1000);
    }

    @Test public void invalidClocksAndAmbiguousOrOutOfPolicyRowsRefuse() {
        for (final long[] clock : new long[][]{{-1, 1000}, {1001, 1000}, {1000, 3001}})
            refused(clock[0], new int[]{41001}, new long[]{1}, new long[]{1}, new long[]{1}, clock[1]);
        refused(1000, new int[]{41001,41001}, new long[]{1,2}, new long[]{1,1}, new long[]{1,1},1000);
        refused(1000, new int[]{41001,41002}, new long[]{1,1}, new long[]{1,1}, new long[]{1,1},1000);
        for (final int port : new int[]{0,65536}) refused(1000,new int[]{port},new long[]{1},new long[]{1},new long[]{1},1000);
        refused(1000,new int[]{41001},new long[]{0},new long[]{1},new long[]{1},1000);
        for (final long idle : new long[]{-1,60001}) refused(1000,new int[]{41001},new long[]{1},new long[]{idle},new long[]{1},1000);
        for (final long active : new long[]{-1,900001}) refused(1000,new int[]{41001},new long[]{1},new long[]{1},new long[]{active},1000);
    }

    @Test public void fullPhysicalCapacityIsAcceptedWithoutAnAdditionalQueue() {
        final var ports = new int[16]; final var ids = new long[16]; final var idle = new long[16]; final var active = new long[16];
        for (int i=0;i<16;i++) { ports[i]=41000+i; ids[i]=100+i; idle[i]=60000; active[i]=900000; }
        final var table = I2pConnectionTimes.decode(1000,ports,ids,idle,active,1000);
        for (int i=0;i<16;i++) {
            final var row=table.find(ports[i],ids[i],1500); assertNotNull(row);
            assertEquals(59500,row.idleMs); assertEquals(899500,row.activeMs);
        }
    }

    private static void refused(long at,int[] ports,long[] ids,long[] idle,long[] active,long now) {
        try { I2pConnectionTimes.decode(at,ports,ids,idle,active,now); fail("Invalid timing table accepted"); }
        catch (IllegalArgumentException expected) { }
    }
}
