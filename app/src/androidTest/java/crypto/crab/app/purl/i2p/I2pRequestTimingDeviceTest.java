package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import android.os.SystemClock;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import crypto.crab.app.purl.ui.web.NativeRouteBroker;
import crypto.crab.app.purl.ui.web.NativeRouteUpstream;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.*;
import okhttp3.*;
import okhttp3.tls.*;
import org.junit.Test;
import org.junit.runner.RunWith;

/** Published Android client/TLS through an owned numeric broker. Not private-worker/I2P routing proof. */
@RunWith(AndroidJUnit4.class)
public final class I2pRequestTimingDeviceTest {
    private static final String HOST = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.b32.i2p";
    private static final InetAddress LOOPBACK;
    static { try { LOOPBACK = InetAddress.getByAddress(new byte[]{127,0,0,1}); } catch (IOException impossible) { throw new AssertionError(impossible); } }

    @Test public void androidTlsHttp1ReusesOneConnectionWithDistinctRequestTimes() throws Exception { exercise(false); }
    @Test public void androidTlsHttp2SharedTrafficRefreshesHeldConnectionIdleOnly() throws Exception { exercise(true); }

    private void exercise(boolean h2) throws Exception {
        final String alpn = h2 ? "h2" : "http/1.1";
        final var root = new HeldCertificate.Builder().commonName("Owned timing test CA").certificateAuthority(0).build();
        final var leaf = new HeldCertificate.Builder().commonName("Owned timing test leaf").addSubjectAlternativeName(HOST).signedBy(root).build();
        final var serverTls = new HandshakeCertificates.Builder().heldCertificate(leaf,root.certificate()).build();
        final var clientTls = new HandshakeCertificates.Builder().addTrustedCertificate(root.certificate()).build();
        final var accepted = new AtomicInteger(); final var requests = new AtomicInteger();
        final var peerFailure = new AtomicReference<Throwable>(); final var originalSocket = new AtomicReference<Socket>();
        final var finishFirst = new CountDownLatch(1);
        try (final var server = (SSLServerSocket)serverTls.sslContext().getServerSocketFactory().createServerSocket(0,1,LOOPBACK)) {
            server.setSoTimeout(8000);
            final var parameters = server.getSSLParameters(); parameters.setApplicationProtocols(new String[]{alpn}); server.setSSLParameters(parameters);
            try (final var broker = broker(server)) {
                final var peer = new Thread(() -> {
                    try (final var socket = (SSLSocket)server.accept()) {
                        originalSocket.set(socket); accepted.incrementAndGet(); socket.setSoTimeout(8000);
                        final var selected = socket.getSSLParameters(); selected.setApplicationProtocols(new String[]{alpn}); socket.setSSLParameters(selected);
                        socket.startHandshake(); assertEquals(alpn,socket.getApplicationProtocol());
                        if (h2) {
                            final var input = new DataInputStream(socket.getInputStream()); final var output = new DataOutputStream(socket.getOutputStream());
                            final byte[] preface = new byte[24]; input.readFully(preface);
                            assertArrayEquals("PRI * HTTP/2.0\r\n\r\nSM\r\n\r\n".getBytes(StandardCharsets.US_ASCII),preface);
                            final int first = request(input); requests.incrementAndGet();
                            frame(output,4,0,0,new byte[0]); frame(output,1,4,first,new byte[]{(byte)0x88}); output.flush();
                            final int second = request(input); assertNotEquals(first,second); requests.incrementAndGet();
                            frame(output,1,4,second,new byte[]{(byte)0x88}); frame(output,0,1,second,"two".getBytes(StandardCharsets.US_ASCII)); output.flush();
                            assertTrue(finishFirst.await(8,TimeUnit.SECONDS));
                            frame(output,0,1,first,"one".getBytes(StandardCharsets.US_ASCII)); output.flush();
                        } else {
                            for (int i=0;i<2;i++) {
                                headers(socket.getInputStream()); requests.incrementAndGet();
                                socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: 3\r\nConnection: keep-alive\r\n\r\n"+(i==0?"one":"two")).getBytes(StandardCharsets.US_ASCII));
                            }
                        }
                        while(socket.getInputStream().read()!=-1) { /* Original client EOF, not a timeout receipt. */ }
                    } catch(Throwable error) { peerFailure.set(error); }
                },"p053-owned-timing-tls-peer"); peer.start();
                final var source = new Source(broker); final var owner = new Object();
                final var client = new OkHttpClient.Builder().proxy(new Proxy(Proxy.Type.SOCKS,broker.endpoint()))
                        .sslSocketFactory(clientTls.sslSocketFactory(),clientTls.trustManager())
                        .dns(host -> { throw new UnknownHostException("No destination DNS"); })
                        .retryOnConnectionFailure(false).readTimeout(5,TimeUnit.SECONDS).connectTimeout(3,TimeUnit.SECONDS)
                        .protocols(h2?List.of(Protocol.HTTP_2,Protocol.HTTP_1_1):List.of(Protocol.HTTP_1_1))
                        .eventListenerFactory(call -> call.request().tag(I2pRequestTiming.class).listenerFor(owner,call)).build();
                final var first = new I2pRequestTiming(owner,source); final var second = new I2pRequestTiming(owner,source);
                try {
                    try (final var response = client.newCall(request(first,"first")).execute()) {
                        assertEquals(h2?Protocol.HTTP_2:Protocol.HTTP_1_1,response.protocol());
                        assertNotNull(response.handshake());
                        final var before = connection(first); assertTrue(before.idleMs>0); assertTrue(before.activeMs>0);
                        SystemClock.sleep(350); final var stalled = connection(first); assertTrue(stalled.idleMs < before.idleMs);
                        if (!h2) {
                            assertEquals("one",response.body().string()); assertEquals(I2pRequestTiming.Kind.RELEASED,first.snapshot().kind);
                        }
                        final var derived = client.newBuilder().build(); assertSame(client.connectionPool(),derived.connectionPool());
                        try (final var reused = derived.newCall(request(second,"second")).execute()) {
                            assertEquals(response.protocol(),reused.protocol());
                            final var current = connection(second); assertEquals(before.incarnation,current.incarnation);
                            if(h2) {
                                final var refreshed = connection(first); assertEquals(before.incarnation,refreshed.incarnation);
                                assertTrue("Actual second-stream traffic refreshes original idle",refreshed.idleMs>stalled.idleMs);
                                assertTrue("Shared traffic never resets active lifetime",refreshed.activeMs<=stalled.activeMs);
                            } else assertEquals(I2pRequestTiming.Kind.RELEASED,first.snapshot().kind);
                            assertEquals("two",reused.body().string());
                        }
                        assertEquals(I2pRequestTiming.Kind.RELEASED,second.snapshot().kind);
                        if(h2) { assertEquals(I2pRequestTiming.Kind.CONNECTION,first.snapshot().kind); finishFirst.countDown(); assertEquals("one",response.body().string()); }
                    }
                    assertEquals(I2pRequestTiming.Kind.RELEASED,first.snapshot().kind);
                    assertEquals(1,accepted.get()); assertEquals(2,requests.get());
                    android.util.Log.i("PurlTiming053","protocol="+alpn+" shared_connection=true exact_bodies=true idle_refresh="+h2);
                } finally {
                    finishFirst.countDown(); client.connectionPool().evictAll(); client.dispatcher().executorService().shutdownNow();
                    peer.join(5000);
                    if(peer.isAlive()) { final var socket=originalSocket.get(); if(socket!=null)socket.close(); server.close(); peer.join(3000); }
                    broker.close(); assertTrue(broker.awaitStopped(3000));
                    assertFalse("Original peer retired",peer.isAlive()); first.close(); second.close();
                }
                if(peerFailure.get()!=null)throw new AssertionError("Original TLS peer failed",peerFailure.get());
            }
        }
    }
    private static Request request(I2pRequestTiming timing,String path) { return new Request.Builder().url("https://"+HOST+"/"+path).tag(I2pRequestTiming.class,timing).build(); }
    private static I2pRequestTiming.Snapshot connection(I2pRequestTiming timing) throws Exception {
        final long until=SystemClock.elapsedRealtime()+2000;
        do { final var observed=timing.snapshot(); if(observed.kind==I2pRequestTiming.Kind.CONNECTION)return observed; Thread.sleep(2); }
        while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError("Actual Android connection timing unavailable: "+timing.snapshot().kind);
    }
    private static NativeRouteBroker broker(SSLServerSocket server) throws IOException {
        return NativeRouteBroker.i2p(new I2pRoutePolicy(1,Collections.emptyMap()),()->true,(host,port,owner)->{
            assertEquals(HOST,host); assertEquals(443,port);
            final var socket=new Socket(); final NativeRouteUpstream stream=new NativeRouteUpstream() {
                public InputStream input() throws IOException{return socket.getInputStream();}
                public OutputStream output() throws IOException{return socket.getOutputStream();}
                public void finishOutput() throws IOException{socket.shutdownOutput();}
                public void abort(){try{socket.close();}catch(IOException ignored){}}
                public boolean isConnected(){return socket.isConnected();} public boolean isClosed(){return socket.isClosed();}
            };
            if(!owner.own(stream)||!owner.beginConnect())throw new IOException("Original stream refused");
            socket.connect(new InetSocketAddress(LOOPBACK,server.getLocalPort()),2000);return stream;
        });
    }
    private static final class Source implements I2pRequestTiming.Source {
        final NativeRouteBroker broker; Source(NativeRouteBroker broker){this.broker=broker;}
        public boolean current(){return true;} public InetSocketAddress endpoint(){return broker.endpoint();}
        public long nowMs(){return SystemClock.elapsedRealtime();} public long sessionRemainingMs(){return 600000;}
        public I2pConnectionTimes times(){
            final long at=nowMs(); final var rows=broker.observeConnections(); final var ports=new int[rows.length];
            final var ids=new long[rows.length];final var idle=new long[rows.length];final var active=new long[rows.length];
            for(int i=0;i<rows.length;i++){ports[i]=rows[i].clientPort;ids[i]=rows[i].incarnation;idle[i]=TimeUnit.NANOSECONDS.toMillis(rows[i].idleRemainingNanos);active[i]=TimeUnit.NANOSECONDS.toMillis(rows[i].activeRemainingNanos);}
            return I2pConnectionTimes.decode(at,ports,ids,idle,active,nowMs());
        }
    }
    private static void headers(InputStream input)throws IOException {
        int matched=0;
        for(int count=0;count<8192;count++){int b=input.read();if(b<0)throw new EOFException();matched=b==(matched==0||matched==2?'\r':'\n')?matched+1:(b=='\r'?1:0);if(matched==4)return;}
        throw new IOException("Owned header bound");
    }
    private static int request(DataInputStream input)throws IOException {
        for(int count=0;count<32;count++){
            final int n=input.readUnsignedByte()<<16|input.readUnsignedByte()<<8|input.readUnsignedByte();
            final int type=input.readUnsignedByte();input.readUnsignedByte();final int id=input.readInt()&0x7fffffff;
            if(n>16384)throw new IOException("Owned frame bound");final byte[] bytes=new byte[n];input.readFully(bytes);
            if(type==1&&id!=0)return id;
        }throw new IOException("No owned request frame");
    }
    private static void frame(DataOutputStream out,int type,int flags,int id,byte[] bytes)throws IOException {
        out.writeByte(bytes.length>>>16);out.writeByte(bytes.length>>>8);out.writeByte(bytes.length);out.writeByte(type);out.writeByte(flags);out.writeInt(id);out.write(bytes);
    }
}
