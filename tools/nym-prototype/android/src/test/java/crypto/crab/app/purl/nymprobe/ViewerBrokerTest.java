package crypto.crab.app.purl.nymprobe;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import static org.junit.Assert.*;

public class ViewerBrokerTest {
    @Test public void partialHeaderProgressDoesNotExtendOriginalFramingDeadline() throws Exception {
        ViewerBroker broker=new ViewerBroker(() -> true,false);
        try(Socket client=new Socket()) {
            client.connect(new InetSocketAddress("127.0.0.1",broker.port()),1000);
            client.setSoTimeout(4500);
            client.getOutputStream().write("CONNECT zecsite.org:443 HTTP/1.1\r\n".getBytes(StandardCharsets.US_ASCII));
            Thread trickle=new Thread(() -> {
                try { Thread.sleep(2000); client.getOutputStream().write('H'); }
                catch(Exception error) { throw new AssertionError(error); }
            });
            trickle.start();
            assertEquals(-1,client.getInputStream().read());
            trickle.join(1000);
            assertFalse(trickle.isAlive());
        } finally {
            broker.close(); assertTrue(broker.awaitStopped());
        }
    }
}
