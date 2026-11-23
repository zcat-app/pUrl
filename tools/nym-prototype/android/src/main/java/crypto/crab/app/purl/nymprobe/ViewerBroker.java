package crypto.crab.app.purl.nymprobe;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONObject;

/** Excluded bounded HTTP CONNECT adapter. TLS remains between WebView and the public site. */
final class ViewerBroker implements AutoCloseable {
    private final ServerSocket listener = new ServerSocket();
    private final BooleanSupplier current;
    private final Set<Session> sessions = ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedQueue<Trace> traces = new ConcurrentLinkedQueue<>();
    private final ThreadPoolExecutor workers = pool("nym-connect");
    private final ThreadPoolExecutor pumps = pool("nym-reply");
    private final ScheduledExecutorService watcher = Executors.newSingleThreadScheduledExecutor();
    private final Thread acceptor;
    private final boolean holdTls;
    private volatile boolean closed;
    final CountDownLatch tlsReached = new CountDownLatch(1);
    final CountDownLatch tlsRelease = new CountDownLatch(1);
    private final java.util.concurrent.atomic.AtomicReference<Session> heldTls=new java.util.concurrent.atomic.AtomicReference<>();
    private final AtomicLong nextConnectionId=new AtomicLong();
    volatile int heldTlsFirstByte;
    ViewerBroker(BooleanSupplier current, boolean holdTls) throws IOException {
        this.current = current;
        this.holdTls = holdTls;
        listener.bind(new InetSocketAddress("127.0.0.1", 0));
        acceptor = new Thread(this::accept, "nym-connect-accept");
        acceptor.start();
        watcher.scheduleWithFixedDelay(() -> {
            if (!current.getAsBoolean()) close();
            else for(Session session:sessions)if(!session.valid())session.close();
        },50,50,TimeUnit.MILLISECONDS);
    }
    private static ThreadPoolExecutor pool(String name) {
        return new ThreadPoolExecutor(4,4,0,TimeUnit.MILLISECONDS,new SynchronousQueue<>(),
                r -> new Thread(r,name),new ThreadPoolExecutor.AbortPolicy());
    }
    int port() { return listener.getLocalPort(); }
    private void accept() {
        while (!closed) {
            try {
                Socket socket = listener.accept();
                Session session = new Session(socket);
                sessions.add(session);
                if (closed || sessions.size() > 4 || !current.getAsBoolean()) {
                    session.close(); sessions.remove(session); continue;
                }
                try { workers.execute(() -> serve(session)); }
                catch (java.util.concurrent.RejectedExecutionException full) {
                    session.close(); sessions.remove(session);
                }
            } catch (IOException error) { if (!closed) close(); }
        }
    }
    private void serve(Session session) {
        java.util.concurrent.Future<?> response = null;
        Trace trace = session.trace;
        traces.add(trace);
        try {
            session.client.setSoTimeout(3000);
            InputStream in = session.client.getInputStream();
            String line = line(session,in);
            String[] words = line.split(" ", -1);
            int total = line.length();
            int headers = 0;
            while (!(line = line(session,in)).isEmpty()) {
                total += line.length();
                if (++headers > 32 || total > 4096) throw new IOException("CONNECT header bound");
            }
            if (words.length != 3 || !words[0].equals("CONNECT") || !words[2].equals("HTTP/1.1")) {
                throw new IOException("HTTPS CONNECT required");
            }
            trace.authority = words[1];
            String host;
            try { host = ViewerPolicy.connectHost(words[1]); }
            catch (IOException refused) {
                trace.refused = true;
                session.client.getOutputStream().write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                return;
            }
            if (!session.valid()) throw new IOException("Original Nym route retired");
            Socket upstream = new Socket(Proxy.NO_PROXY);
            synchronized (session) {
                if (!session.valid()) { upstream.close(); throw new IOException("Original route retired"); }
                session.upstream = upstream;
            }
            // The only dial is numeric SDK loopback. The destination is carried as SOCKS5 ATYP3.
            trace.upstreamAttempted = true;
            upstream.connect(new InetSocketAddress("127.0.0.1",31561),5000);
            upstream.setSoTimeout(5000);
            if (!session.valid()) throw new IOException("Original route retired");
            socks(upstream, host);
            if (!session.valid()) throw new IOException("Original route retired");
            trace.socksConnected = true;
            session.client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            session.client.setSoTimeout(15000);
            upstream.setSoTimeout(15000);
            response = pumps.submit(() -> relay(session,upstream,session.client,trace,false));
            relay(session,session.client,upstream,trace,true);
            response.get();
        } catch (Exception failure) { trace.failure = failure.getClass().getName(); }
        finally {
            session.close();
            if (response != null) {
                boolean interrupted = false;
                while (!response.isDone()) {
                    try { response.get(); }
                    catch (InterruptedException error) { interrupted = true; }
                    catch (java.util.concurrent.ExecutionException error) { break; }
                }
                if (interrupted) Thread.currentThread().interrupt();
            }
            sessions.remove(session);
        }
    }
    private void relay(Session session, Socket from, Socket to, Trace trace, boolean outbound) {
        byte[] buffer = new byte[8192];
        try {
            while (session.valid()) {
                int count = from.getInputStream().read(buffer);
                if (count < 0) { to.shutdownOutput(); return; }
                if (!session.valid()) return;
                if (outbound) trace.sent.addAndGet(count); else trace.received.addAndGet(count);
                boolean paused=false;
                if (!outbound && holdTls) synchronized(session) {
                    if(session.valid() && heldTls.compareAndSet(null,session) && session.checkpoint.reached()) {
                        heldTlsFirstByte=buffer[0] & 255;
                        trace.tlsCheckpoint=true;
                        paused=true; tlsReached.countDown();
                    }
                }
                if(paused) {
                    try {
                        if (!tlsRelease.await(10,TimeUnit.SECONDS)) { session.checkpoint.expired(); return; }
                    } catch (InterruptedException error) {
                        // Stop closes sockets before interrupting the executor, after releasing this barrier.
                        if (tlsRelease.getCount() != 0) session.checkpoint.interrupted();
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (!session.valid()) return;
                to.getOutputStream().write(buffer,0,count);
            }
        } catch (IOException error) { trace.failure = error.getClass().getName(); session.close(); }
    }
    /** Claim and close the exact paused Session under its original first-close lock. */
    boolean stopHeldTls(Runnable revokeAdmission) {
        Session original=heldTls.get();
        if(original==null)return false;
        synchronized(original) {
            if(!original.valid() || original.upstream==null || original.client.isClosed()
                    || original.upstream.isClosed() || !original.checkpoint.claimStop())return false;
            try {
                revokeAdmission.run();
                original.closeByStop();
                if(!original.client.isClosed() || !original.upstream.isClosed())throw new IllegalStateException("Original sockets remain open");
                original.checkpoint.stopped();
                tlsRelease.countDown();
                return true;
            } catch(RuntimeException | Error failure) {
                original.checkpoint.independentClose(); original.trace.closedByStop=false; original.close();
                throw failure;
            }
        }
    }
    boolean tlsStopValid() { Session s=heldTls.get(); return s!=null && s.checkpoint.validStop(); }
    boolean tlsBarrierFailed() { Session s=heldTls.get(); return s==null || s.checkpoint.barrierFailed(); }
    long stoppedConnectionId() { Session s=heldTls.get(); return s==null?0:s.trace.id; }
    private static void socks(Socket socket, String host) throws IOException {
        var out = socket.getOutputStream();
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        out.write(new byte[]{5,1,0});
        if (socksOctet(socket,deadline) != 5 || socksOctet(socket,deadline) != 0) throw new IOException("SOCKS authentication refused");
        byte[] name = host.getBytes(StandardCharsets.US_ASCII);
        out.write(new byte[]{5,1,0,3,(byte)name.length}); out.write(name); out.write(new byte[]{1,(byte)187});
        if (socksOctet(socket,deadline) != 5 || socksOctet(socket,deadline) != 0 || socksOctet(socket,deadline) != 0) throw new IOException("Nym CONNECT refused");
        int type = socksOctet(socket,deadline);
        int length = switch (type) { case 1 -> 4; case 4 -> 16; case 3 -> socksOctet(socket,deadline); default -> throw new IOException("SOCKS reply type"); };
        for (int i=0;i<length+2;i++) socksOctet(socket,deadline);
    }
    private static int octet(InputStream in) throws IOException { int b=in.read(); if(b<0)throw new EOFException(); return b; }
    private static int socksOctet(Socket socket,long deadline) throws IOException {
        long remaining=deadline-System.nanoTime();
        if(remaining<=0)throw new java.net.SocketTimeoutException("SOCKS acquisition deadline");
        socket.setSoTimeout((int)Math.max(1,TimeUnit.NANOSECONDS.toMillis(remaining)));
        return octet(socket.getInputStream());
    }
    private static int framedOctet(Session session,InputStream in) throws IOException {
        long remaining=session.framingDeadline-System.nanoTime();
        if(remaining<=0)throw new java.net.SocketTimeoutException("CONNECT framing deadline");
        session.client.setSoTimeout((int)Math.max(1,TimeUnit.NANOSECONDS.toMillis(remaining)));
        return octet(in);
    }
    private static String line(Session session,InputStream in) throws IOException {
        StringBuilder line = new StringBuilder();
        while (line.length()<1024) {
            int b=framedOctet(session,in);
            if (b==13) { if(framedOctet(session,in)!=10)throw new IOException("Bad CONNECT line"); return line.toString(); }
            if (b<32 || b>126) throw new IOException("Bad CONNECT character");
            line.append((char)b);
        }
        throw new IOException("CONNECT line bound");
    }
    JSONArray snapshot() throws Exception {
        JSONArray result = new JSONArray();
        for (Trace t:traces) result.put(new JSONObject().put("authority",t.authority).put("refused",t.refused)
                .put("connectionId",t.id).put("tlsCheckpoint",t.tlsCheckpoint).put("closedByStop",t.closedByStop)
                .put("independentClose",t.independentClose)
                .put("upstreamAttempted",t.upstreamAttempted).put("socksConnected",t.socksConnected)
                .put("destinationNameViaSocks",t.socksConnected).put("sentBytes",t.sent.get()).put("receivedBytes",t.received.get())
                .put("failure",t.failure));
        return result;
    }
    @Override public void close() {
        if (closed) return;
        closed = true;
        tlsRelease.countDown();
        try { listener.close(); } catch (IOException ignored) {}
        for (Session s:sessions) s.close();
        watcher.shutdownNow(); workers.shutdownNow(); pumps.shutdownNow();
    }
    boolean awaitStopped() throws InterruptedException {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        acceptor.join(1000);
        for (var executor:new java.util.concurrent.ExecutorService[]{watcher,workers,pumps}) {
            if(!executor.awaitTermination(Math.max(0,deadline-System.nanoTime()),TimeUnit.NANOSECONDS))return false;
        }
        return !acceptor.isAlive() && sessions.isEmpty();
    }
    private final class Session {
        final Socket client; Socket upstream; boolean ended;
        final ViewerTunnelCheckpoint checkpoint=new ViewerTunnelCheckpoint();
        final Trace trace=new Trace(nextConnectionId.incrementAndGet());
        final long framingDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
        final long lifetimeDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(60);
        Session(Socket client) { this.client=client; }
        synchronized boolean valid() { return !ended && !closed && System.nanoTime()<lifetimeDeadline && current.getAsBoolean(); }
        synchronized void close() {
            if(ended)return;
            ended=true;
            checkpoint.independentClose(); trace.independentClose=true;
            closeSockets();
        }
        synchronized void closeByStop() {
            if(ended)throw new IllegalStateException("Original session already closed");
            ended=true; trace.closedByStop=true; closeSockets();
        }
        private void closeSockets() {
            try { client.close(); } catch(IOException ignored){}
            if(upstream!=null)try { upstream.close(); }catch(IOException ignored){}
        }
    }
    private static final class Trace {
        final long id;
        Trace(long id) { this.id=id; }
        volatile String authority="",failure="";
        volatile boolean refused,upstreamAttempted,socksConnected;
        volatile boolean tlsCheckpoint,closedByStop,independentClose;
        final AtomicLong sent=new AtomicLong(),received=new AtomicLong();
    }
}
