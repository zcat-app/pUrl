package crypto.crab.app.purl.nymprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhonePolicyTest {
    @Test public void unsupportedOrChargingGaugeCannotBecomeBatteryCost() {
        PhoneWindow charging=new PhoneWindow(0,0,0,100,true,1000,1000);
        charging.sample(1000,100,100,90,false);
        assertTrue(charging.trafficValid());assertFalse(charging.batteryComparable());
        PhoneWindow unsupported=new PhoneWindow(0,0,0,-1,true,1000,1000);
        unsupported.sample(1000,0,0,-1,true);assertFalse(unsupported.batteryComparable());
    }
    @Test public void increasingGaugeWithinWindowIsNotBatteryCost() {
        PhoneWindow window=new PhoneWindow(0,0,0,100,true,2000,1000);
        window.sample(1000,1,1,90,true);window.sample(2000,2,2,95,true);
        assertFalse(window.batteryComparable());assertTrue(window.trafficValid());
    }
    @Test public void capIsBoundedButCannotCertifyFullDuration() {
        PhoneWindow window=new PhoneWindow(0,10,20,100,true,10000,1000);
        assertTrue(window.sample(1000,600,600,99,true));
        assertFalse(window.durationComplete());assertFalse(window.batteryComparable());
    }
    @Test public void regressingCountersRefuseTrafficAndBatteryConclusion() {
        PhoneWindow window=new PhoneWindow(0,10,20,100,true,1000,1000);
        assertTrue(window.sample(1000,9,30,99,true));assertFalse(window.trafficValid());assertFalse(window.batteryComparable());
        assertThrows(IllegalStateException.class,window::bytes);
    }
    @Test public void validUnpluggedIntervalPreservesMeasuredByteCount() {
        PhoneWindow window=new PhoneWindow(0,10,20,100,true,1000,1000);
        assertTrue(window.sample(1000,100,200,99,true));assertEquals(270,window.bytes());assertTrue(window.batteryComparable());
    }
    @Test public void originalInvalidationCannotAttachOrRetireAReplacement() {
        PhoneEpisode first=new PhoneEpisode();int[] counts={0,0};
        assertTrue(first.invalidate("BACKGROUND"));first.bind(() -> counts[0]++);
        assertEquals(1,counts[0]);assertFalse(first.current());
        assertThrows(IllegalStateException.class,() -> first.bind(() -> counts[1]++));
        PhoneEpisode replacement=new PhoneEpisode();replacement.bind(() -> counts[1]++);
        assertFalse(first.invalidate("LATE_NETWORK"));assertTrue(replacement.current());assertEquals(0,counts[1]);
    }
}
