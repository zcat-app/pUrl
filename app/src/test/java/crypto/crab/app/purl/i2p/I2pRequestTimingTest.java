package crypto.crab.app.purl.i2p;

import static org.junit.Assert.*;
import crypto.crab.app.purl.ui.web.I2pRoutePolicy;
import crypto.crab.app.purl.ui.web.NativeRouteBroker;
import crypto.crab.app.purl.ui.web.NativeRouteUpstream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import org.junit.Test;

/** Real published-client/loopback SOCKS metadata; no Android worker, native I2P or readiness claim. */
public final class I2pRequestTimingTest {
    private static final String URL = "http://aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.b32.i2p/";

    @Test public void actualCallEventsBindOriginalSocketAndSharedReuseCannotReviveReleasedCall() throws Exception {
        final var requests = new AtomicInteger(); final var accepted = new AtomicInteger(); final var failure = new AtomicReference<Throwable>();
        try (final var http = server(); final var broker = broker(http)) {
            final var peer = new Thread(() -> {
                try (final var socket = http.accept()) {
                    accepted.incrementAndGet(); socket.setSoTimeout(3000);
                    for (int i=0;i<2;i++) {
                        readHeaders(socket); requests.incrementAndGet();
                        socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 4\r\nConnection: keep-alive\r\n\r\npage".getBytes(StandardCharsets.US_ASCII));
                    }
                } catch (Throwable error) { failure.set(error); }
            }, "p053-timing-owned-http"); peer.setDaemon(true); peer.start();
            final var owner = new Object(); final var source = new Source(broker);
            final var client = client(broker, owner);
            try {
                final var first = new I2pRequestTiming(owner, source);
                assertEquals(I2pRequestTiming.Kind.NOT_CONNECTED, first.snapshot().kind);
                try (final var response = client.newCall(new Request.Builder().url(URL+"first").tag(I2pRequestTiming.class,first).build()).execute()) {
                    source.stale.set(true);
                    assertEquals(I2pRequestTiming.Kind.UNAVAILABLE, first.snapshot().kind);
                    source.stale.set(false);
                    final var held = awaitConnection(first); assertEquals(I2pRequestTiming.Kind.CONNECTION,held.kind);
                    assertTrue(held.incarnation>0); assertTrue(held.idleMs>0 && held.idleMs<=60000);
                    assertTrue(held.activeMs>0 && held.activeMs<=900000);
                    source.include.set(false); assertEquals(I2pRequestTiming.Kind.UNAVAILABLE,first.snapshot().kind); source.include.set(true);
                    assertEquals(held.incarnation,first.snapshot().incarnation);
                    try { client.newCall(new Request.Builder().url(URL+"clone").tag(I2pRequestTiming.class,first).build()); fail("Reused original timing tag admitted another Call"); }
                    catch (IllegalStateException expected) { }
                    assertArrayEquals("page".getBytes(StandardCharsets.US_ASCII),response.body().bytes());
                    assertEquals(I2pRequestTiming.Kind.RELEASED,first.snapshot().kind);
                    final var second = new I2pRequestTiming(owner,source); final var derived = client.newBuilder().build();
                    assertSame(client.connectionPool(),derived.connectionPool());
                    try (final var reused = derived.newCall(new Request.Builder().url(URL+"second").tag(I2pRequestTiming.class,second).build()).execute()) {
                        assertEquals(I2pRequestTiming.Kind.CONNECTION,awaitConnection(second).kind);
                        assertEquals(held.incarnation,second.snapshot().incarnation);
                        assertEquals(I2pRequestTiming.Kind.RELEASED,first.snapshot().kind);
                        source.current.set(false); assertEquals(I2pRequestTiming.Kind.UNAVAILABLE,second.snapshot().kind); source.current.set(true);
                        assertArrayEquals("page".getBytes(StandardCharsets.US_ASCII),reused.body().bytes());
                    }
                    assertEquals(I2pRequestTiming.Kind.RELEASED,second.snapshot().kind); second.close();
                    assertEquals(I2pRequestTiming.Kind.UNAVAILABLE,second.snapshot().kind);
                }
                first.close(); assertEquals(I2pRequestTiming.Kind.UNAVAILABLE,first.snapshot().kind);
                assertEquals(2,requests.get()); assertEquals(1,accepted.get());
            } finally { client.connectionPool().evictAll(); broker.close(); assertTrue(broker.awaitStopped(2000)); http.close(); peer.join(3000); assertFalse(peer.isAlive()); }
            if (failure.get()!=null) throw new AssertionError(failure.get());
        }
    }

    @Test public void actualSocksRefusalReportsFailureWithoutAllocatingAnUpstream() throws Exception {
        try (final var http = server(); final var broker = broker(http)) {
            final var owner = new Object(); final var timing = new I2pRequestTiming(owner,new Source(broker)); final var client = client(broker,owner);
            try {
                try (final var ignored = client.newCall(new Request.Builder().url("http://example.invalid/").tag(I2pRequestTiming.class,timing).build()).execute()) { fail("Wrong network admitted"); }
                catch (IOException expected) { }
                assertEquals(I2pRequestTiming.Kind.FAILED,timing.snapshot().kind);
                assertEquals(0,broker.observeConnections().length);
            } finally { client.connectionPool().evictAll(); broker.close(); assertTrue(broker.awaitStopped(2000)); }
        }
    }

    private static I2pRequestTiming.Snapshot awaitConnection(I2pRequestTiming timing) throws Exception {
        final long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
        I2pRequestTiming.Snapshot observed;
        do { observed=timing.snapshot(); if(observed.kind==I2pRequestTiming.Kind.CONNECTION)return observed; Thread.sleep(2); }
        while(System.nanoTime()<until);
        throw new AssertionError("Original connection timing unavailable: "+observed.kind);
    }

    private static final class Source implements I2pRequestTiming.Source {
        final NativeRouteBroker broker; final long origin=System.nanoTime();
        final AtomicBoolean current=new AtomicBoolean(true),include=new AtomicBoolean(true),stale=new AtomicBoolean(false);
        Source(NativeRouteBroker broker) { this.broker=broker; }
        public boolean current() { return current.get(); }
        public InetSocketAddress endpoint() { return broker.endpoint(); }
        public long nowMs() { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-origin); }
        public long sessionRemainingMs() { return Math.max(0,600000-nowMs()); }
        public I2pConnectionTimes times() {
            if (!include.get()) return null;
            final long at=stale.get()?0:nowMs(); final var rows=broker.observeConnections();
            final var ports=new int[rows.length]; final var ids=new long[rows.length];
            final var idle=new long[rows.length]; final var active=new long[rows.length];
            for(int i=0;i<rows.length;i++) { ports[i]=rows[i].clientPort;ids[i]=rows[i].incarnation;
                idle[i]=TimeUnit.NANOSECONDS.toMillis(rows[i].idleRemainingNanos);active[i]=TimeUnit.NANOSECONDS.toMillis(rows[i].activeRemainingNanos); }
            return I2pConnectionTimes.decode(at,ports,ids,idle,active,nowMs());
        }
    }
    private static OkHttpClient client(NativeRouteBroker broker,Object owner) {
        return new OkHttpClient.Builder().proxy(new Proxy(Proxy.Type.SOCKS,broker.endpoint()))
                .dns(host->{throw new java.net.UnknownHostException("No destination DNS");})
                .retryOnConnectionFailure(false).connectTimeout(2,TimeUnit.SECONDS).readTimeout(2,TimeUnit.SECONDS)
                .eventListenerFactory(call->call.request().tag(I2pRequestTiming.class).listenerFor(owner,call)).build();
    }
    private static NativeRouteBroker broker(ServerSocket fixture) throws IOException {
        return NativeRouteBroker.i2p(new I2pRoutePolicy(1,Collections.emptyMap()),()->true,(host,port,owner)->{
            final var socket=new Socket(); final NativeRouteUpstream stream=new NativeRouteUpstream() {
                public java.io.InputStream input() throws IOException{return socket.getInputStream();}
                public java.io.OutputStream output() throws IOException{return socket.getOutputStream();}
                public void finishOutput() throws IOException{socket.shutdownOutput();}
                public void abort(){try{socket.close();}catch(IOException ignored){}}
                public boolean isConnected(){return socket.isConnected();}
                public boolean isClosed(){return socket.isClosed();}
            };
            if(!owner.own(stream) || !owner.beginConnect())throw new IOException("Original stream refused");
            socket.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127,0,0,1}),fixture.getLocalPort()),1000);return stream;
        });
    }
    private static ServerSocket server() throws IOException {
        final var server=new ServerSocket();server.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127,0,0,1}),0));server.setSoTimeout(3000);return server;
    }
    private static void readHeaders(Socket socket) throws IOException {
        int matched=0;
        for(int read=0;read<8192;read++) {
            final int b=socket.getInputStream().read();if(b<0)throw new java.io.EOFException();
            matched=b==(matched==0 || matched==2?'\r':'\n')?matched+1:(b=='\r'?1:0);
            if(matched==4)return;
        }
        throw new IOException("Fixture headers exceeded bound");
    }
}
