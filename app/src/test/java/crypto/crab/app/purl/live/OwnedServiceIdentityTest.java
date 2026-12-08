package crypto.crab.app.purl.live;

import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public class OwnedServiceIdentityTest {
    @Test public void challengeMatchesOnlyTheExactNonceAndCompleteImmutableJob() throws Exception {
        final var id=UUID.randomUUID();
        final var boot=UUID.randomUUID();
        final var nonce=UUID.randomUUID();
        final byte[] digest=new byte[32];digest[0]=1;
        final var job=new OwnedTransferService.Job(id,boot,2,3,4,5,6,digest);
        final var original=new OwnedServiceIdentity.Challenge(job,nonce);
        final var exact=new OwnedTransferService.Job(id,boot,2,3,4,5,6,digest);
        assertTrue(original.matches(new OwnedServiceIdentity.Challenge(exact,nonce)));
        assertFalse(original.matches(OwnedServiceIdentity.Challenge.fresh(exact)));
        assertFalse(original.matches(null));
        digest[0]=9;
        job.digest()[1]=9;
        assertTrue(original.matches(new OwnedServiceIdentity.Challenge(exact,nonce)));
        for(final var wrong:new OwnedTransferService.Job[]{
                new OwnedTransferService.Job(UUID.randomUUID(),boot,2,3,4,5,6,exact.digest()),
                new OwnedTransferService.Job(id,UUID.randomUUID(),2,3,4,5,6,exact.digest()),
                new OwnedTransferService.Job(id,boot,9,3,4,5,6,exact.digest()),
                new OwnedTransferService.Job(id,boot,2,9,4,5,6,exact.digest()),
                new OwnedTransferService.Job(id,boot,2,3,9,5,6,exact.digest()),
                new OwnedTransferService.Job(id,boot,2,3,4,9,6,exact.digest()),
                new OwnedTransferService.Job(id,boot,2,3,4,5,9,exact.digest()),
                new OwnedTransferService.Job(id,boot,2,3,4,5,6,digest),
                OwnedTransferService.Job.incoming(id,boot,2,3,4)}) {
            assertFalse(original.matches(new OwnedServiceIdentity.Challenge(wrong,nonce)));
        }
        assertThrows(IllegalArgumentException.class,()->new OwnedServiceIdentity.Challenge(exact,new UUID(0,0)));
    }

    @Test public void birthRequiresExactKernelPidUidBootAndPositiveOriginalIncarnation() {
        final var boot=UUID.randomUUID();final var incarnation=UUID.randomUUID();
        final var original=new OwnedServiceIdentity.Birth(100,10001,201,boot,incarnation);
        assertTrue(original.matchesCaller(100,10001,boot));
        assertFalse(original.matchesCaller(0,10001,boot));
        assertFalse(original.matchesCaller(101,10001,boot));
        assertFalse(original.matchesCaller(100,10002,boot));
        assertFalse(original.matchesCaller(100,10001,UUID.randomUUID()));
        assertNotEquals(original,new OwnedServiceIdentity.Birth(100,10001,202,boot,incarnation));
        assertNotEquals(original,new OwnedServiceIdentity.Birth(100,10001,201,boot,UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class,()->new OwnedServiceIdentity.Birth(100,10001,0,boot,incarnation));
        assertThrows(IllegalArgumentException.class,()->new OwnedServiceIdentity.Birth(100,10001,201,boot,new UUID(0,0)));
    }
}
