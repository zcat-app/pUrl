package crypto.crab.app.purl.live;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class OwnedProcessObserverTest {
    private static final String BOOT="aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
    private static final String ROLE="crypto.crab.app.purl:live_transfer";
    private static final String STATUS="Pid:\t123\nUid:\t1000\t1000\t1000\t1000\nState:\tS (sleeping)\n";

    @Test public void acceptsTheExactOwnRoleUidAndStartTickWithinTheFirstArgument() throws Exception {
        final var opened=new AtomicInteger();
        final var observer=observer(BOOT+"\n",ROLE+"\0ignored",STATUS,stat(123,456),opened);
        assertEquals(456,observer.observe());
        assertEquals(4,opened.get());
    }

    @Test public void refusesOtherBootRolesUidsPidsOrStartTicks() throws Exception {
        assertRefused("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb\n",ROLE+"\0",STATUS,stat(123,456));
        assertRefused(BOOT+"\n",ROLE+"_other\0",STATUS,stat(123,456));
        assertRefused(BOOT+"\n",ROLE,STATUS,stat(123,456));
        assertRefused(BOOT+"\n",ROLE+"\0",STATUS.replace("1000\t1000\n", "1000\t1001\n"),stat(123,456));
        assertRefused(BOOT+"\n",ROLE+"\0",STATUS,stat(124,456));
        assertRefused(BOOT+"\n",ROLE+"\0",STATUS,stat(123,457));
    }

    private static void assertRefused(String boot,String role,String status,String stat) throws Exception {
        final var opens=new AtomicInteger();
        final var observer=observer(boot,role,status,stat,opens);
        assertThrows(IOException.class,observer::observe);
        final int attempted=opens.get();
        assertThrows(IOException.class,observer::observe);
        assertEquals(attempted,opens.get());
    }

    private static OwnedProcessObserver observer(String boot,String role,String status,String stat,AtomicInteger opens)
            throws IOException {
        final String[] fields={boot,role,status,stat};
        return new OwnedProcessObserver(field->{
            opens.incrementAndGet();
            return new ByteArrayInputStream(fields[field].getBytes(StandardCharsets.US_ASCII));
        },123,1000,ROLE.getBytes(StandardCharsets.US_ASCII),BOOT.getBytes(StandardCharsets.US_ASCII),456);
    }

    private static String stat(int pid,int ticks) {
        final var result=new StringBuilder(pid+" (live_transfer) S");
        for(int field=4;field<=22;field++)result.append(' ').append(field==22?ticks:0);
        return result.append('\n').toString();
    }
}
