package crypto.crab.app.purl.nymprobe;

import java.io.IOException;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneNetworkSelectionTest {
    @Test public void changedDefaultBeforeRecoveryCannotStartOrDispatch() {
        PhoneNetworkSelection selected=new PhoneNetworkSelection("B",true,false);int[] actions={0};
        assertThrows(IOException.class,() -> { selected.require("C",false,false,true);actions[0]++; });
        assertEquals(0,actions[0]);
        assertThrows(IOException.class,() -> { selected.require("C",true,false,true);actions[0]++; });
        assertEquals(0,actions[0]);
    }
    @Test public void matchingValidatedWifiPermitsExplicitRecovery() throws Exception {
        PhoneNetworkSelection selected=new PhoneNetworkSelection("B",true,false);
        selected.require("B",true,false,true);assertTrue(selected.matches("B",true,false,true));
    }
    @Test public void sameIdentityDoesNotPermitVpnUnvalidatedOrNonWifi() {
        PhoneNetworkSelection selected=new PhoneNetworkSelection("B",true,false);
        assertFalse(selected.matches("B",true,true,true));assertFalse(selected.matches("B",true,false,false));
        assertFalse(selected.matches("B",false,false,true));
    }
}
