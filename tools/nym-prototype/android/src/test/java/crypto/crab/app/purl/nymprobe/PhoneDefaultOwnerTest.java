package crypto.crab.app.purl.nymprobe;

import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneDefaultOwnerTest {
    @Test public void replacementWithoutOldLostRevokesOriginal() {
        PhoneEpisode episode=new PhoneEpisode();int[] revoked={0};episode.bind(() -> revoked[0]++);
        PhoneDefaultOwner owner=new PhoneDefaultOwner("A",episode);
        assertFalse(owner.available("A"));assertTrue(episode.current());
        assertTrue(owner.available("B"));assertEquals(0,owner.lost.getCount());
        assertEquals("NETWORK_REPLACED",episode.reason());assertEquals(1,revoked[0]);
    }
    @Test public void originalLossRemainsDistinctAndOldCallbacksCannotTouchReplacement() {
        PhoneEpisode original=new PhoneEpisode();PhoneDefaultOwner old=new PhoneDefaultOwner("A",original);
        assertFalse(old.disconnected("B"));assertTrue(old.disconnected("A"));assertEquals("NETWORK_LOST",original.reason());
        PhoneEpisode fresh=new PhoneEpisode();PhoneDefaultOwner replacement=new PhoneDefaultOwner("B",fresh);
        assertTrue(old.close());assertFalse(old.close());assertFalse(old.available("C"));
        assertFalse(replacement.available("B"));assertTrue(fresh.current());
    }
    @Test public void registrationRaceCannotAdmitRoute() {
        PhoneEpisode original=new PhoneEpisode();PhoneDefaultOwner owner=new PhoneDefaultOwner("A",original);
        owner.registered("B");assertFalse(original.current());assertEquals(0,owner.lost.getCount());
        assertEquals("NETWORK_CHANGED_DURING_REGISTRATION",original.reason());
    }
}
