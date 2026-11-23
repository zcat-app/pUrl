package crypto.crab.app.purl.nymprobe;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneControlsTest {
    @Test public void stoppedOwnerRejectsAllLaterWarmRegistrationsEvenIfListenerReady() throws Exception {
        PhoneControls controls=new PhoneControls(new PhoneEpisode(),() -> true);controls.revoke(() -> {});
        OkHttpClient client=new OkHttpClient();
        for(int i=0;i<3;i++)try(PhoneControls.Permit permit=controls.permit()) {
            var call=client.newCall(new Request.Builder().url("https://api.ipify.org").build());
            assertThrows(IOException.class,() -> permit.register(call));assertTrue(call.isCanceled());assertTrue(permit.registrationRefused);
        }
        assertEquals(0,controls.registered());assertEquals(3,controls.refused());assertTrue(controls.awaitRetired());
    }
    @Test public void registeredCallIsCancelledAndCallerRetiresBeforeOwnerRelease() throws Exception {
        CountDownLatch headers=new CountDownLatch(1),releaseServer=new CountDownLatch(1);
        AtomicReference<Throwable> failure=new AtomicReference<>();PhoneControls controls=new PhoneControls(new PhoneEpisode(),() -> true);
        OkHttpClient client=new OkHttpClient.Builder().readTimeout(10,TimeUnit.SECONDS).build();
        try(ServerSocket server=new ServerSocket(0,1,InetAddress.getLoopbackAddress())) {
            Thread endpoint=new Thread(() -> {
                try(Socket accepted=server.accept()) {
                    var reader=new java.io.BufferedReader(new java.io.InputStreamReader(accepted.getInputStream(),java.nio.charset.StandardCharsets.US_ASCII));
                    String line;while((line=reader.readLine())!=null && !line.isEmpty()) {}
                    headers.countDown();releaseServer.await(5,TimeUnit.SECONDS);
                }catch(Exception ignored){}
            });endpoint.start();
            var call=client.newCall(new Request.Builder().url("http://127.0.0.1:"+server.getLocalPort()+"/").build());
            Thread caller=new Thread(() -> {
                try(PhoneControls.Permit permit=controls.permit()) { permit.register(call);try(var response=call.execute()) { failure.set(new AssertionError("Unexpected response")); } }
                catch(Throwable error) { failure.set(error); }
            });caller.start();
            try {
                assertTrue(headers.await(3,TimeUnit.SECONDS));assertEquals(1,controls.active());
                controls.revoke(() -> {});assertTrue(call.isCanceled());caller.join(3000);
                assertFalse(caller.isAlive());assertTrue(failure.get() instanceof IOException);assertTrue(controls.awaitRetired());
            }finally { call.cancel();releaseServer.countDown();caller.join(3000);endpoint.join(3000); }
        }
    }
    @Test public void deadOriginalCannotRegisterIntoItsReplacement() throws Exception {
        PhoneControls old=new PhoneControls(new PhoneEpisode(),() -> false),fresh=new PhoneControls(new PhoneEpisode(),() -> true);
        var call=new OkHttpClient().newCall(new Request.Builder().url("https://api.ipify.org").build());
        try(PhoneControls.Permit permit=old.permit()) { assertThrows(IOException.class,() -> permit.register(call)); }
        old.revoke(() -> {});assertEquals(0,fresh.active());assertEquals(0,fresh.refused());
    }
}
