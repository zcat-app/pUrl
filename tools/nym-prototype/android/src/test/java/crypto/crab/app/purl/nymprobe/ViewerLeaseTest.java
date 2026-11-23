package crypto.crab.app.purl.nymprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class ViewerLeaseTest {
    @Test public void conflictsAndEveryOriginalBarrierRefuseReplacement() {
        ViewerLease lease = new ViewerLease();
        long one = lease.acquire();
        assertFalse(lease.admits(one));
        assertThrows(IllegalStateException.class, lease::acquire);
        assertTrue(lease.applied(one));
        assertTrue(lease.admits(one));
        lease.retire(one);
        assertFalse(lease.admits(one));
        for (boolean[] witnesses : new boolean[][]{{false,true,true},{true,false,true},{true,true,false}}) {
            assertThrows(IllegalStateException.class, () -> lease.clearing(one,witnesses[0],witnesses[1],witnesses[2]));
        }
        assertThrows(IllegalStateException.class, lease::acquire);
        lease.clearing(one,true,true,true);
        assertThrows(IllegalStateException.class, lease::acquire);
        assertTrue(lease.cleared(one));
        long two = lease.acquire();
        assertFalse(lease.applied(one));
        assertFalse(lease.cleared(one));
        assertTrue(lease.applied(two));
    }
    @Test public void lateApplyAndFailedClearCannotReopenSlot() {
        ViewerLease lease = new ViewerLease();
        long one = lease.acquire();
        lease.retire(one);
        assertFalse(lease.applied(one));
        lease.clearing(one,true,true,true);
        lease.blocked(one);
        assertFalse(lease.cleared(one));
        assertThrows(IllegalStateException.class, () -> lease.retire(one));
        assertThrows(IllegalStateException.class, lease::acquire);
    }
}
