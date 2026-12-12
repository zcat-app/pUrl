package crypto.crab.app.purl.ui.web;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Test-only bounded SOCKS5 relay admitting one owned numeric-loopback origin, no DNS. */
final class ViewerOwnedSocksFixture implements Closeable {
    final AtomicInteger connects = new AtomicInteger();
    private final int allowedPort;
    private final TorRedirectTrace trace;
    private final java.util.function.BiConsumer<String, Integer> refusalObserver;
    private final ServerSocket listener;
    private final Thread acceptor;
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final ThreadPoolExecutor sessions = pool(4), pumps = pool(8);
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private volatile boolean closed;

    ViewerOwnedSocksFixture(String ownedOrigin) throws IOException {
        this(ownedOrigin, (host, port) -> { });
    }
    ViewerOwnedSocksFixture(String ownedOrigin, java.util.function.BiConsumer<String, Integer> refusalObserver) throws IOException {
        this(ownedOrigin, refusalObserver, null);
    }
    ViewerOwnedSocksFixture(String ownedOrigin, java.util.function.BiConsumer<String, Integer> refusalObserver,
                            TorRedirectTrace trace) throws IOException {
        this.trace = trace;
        URI uri = URI.create(ownedOrigin);
        if (!"127.0.0.1".equals(uri.getHost()) || uri.getPort() < 1) throw new IllegalArgumentException("Owned loopback origin required");
        allowedPort = uri.getPort();
        this.refusalObserver = java.util.Objects.requireNonNull(refusalObserver);
        listener = new ServerSocket(0, 8, InetAddress.getByAddress(new byte[]{127,0,0,1}));
        acceptor = new Thread(() -> {
            while (!closed) {
                try {
                    Socket client = listener.accept(); sockets.add(client);
                    try { sessions.execute(() -> serve(client)); }
                    catch (RuntimeException full) { sockets.remove(client); client.close(); throw full; }
                } catch (Exception error) { if (!closed) failure.compareAndSet(null, error); }
            }
        }, "p049-owned-socks"); acceptor.start();
    }
    InetSocketAddress endpoint() { return new InetSocketAddress(listener.getInetAddress(), listener.getLocalPort()); }
    void healthy() { if (failure.get() != null) throw new AssertionError("Owned SOCKS fixture", failure.get()); }

    private void serve(Socket client) {
        try (client) {
            client.setSoTimeout(5000); InputStream in = client.getInputStream();
            if (read(in) != 5) throw new IOException("SOCKS version");
            int methods = read(in); boolean noAuth = false;
            if (methods < 1 || methods > 16) throw new IOException("SOCKS methods bound");
            for (int i=0;i<methods;i++) noAuth |= read(in) == 0;
            if (!noAuth) throw new IOException("SOCKS auth");
            client.getOutputStream().write(new byte[]{5,0}); client.getOutputStream().flush();
            if (read(in)!=5 || read(in)!=1 || read(in)!=0) throw new IOException("Only SOCKS CONNECT allowed");
            int type=read(in); String host;
            if (type==1) host = read(in)+"."+read(in)+"."+read(in)+"."+read(in);
            else if(type==3) {
                int length=read(in); if(length<1 || length>253) throw new IOException("SOCKS hostname bound");
                byte[] bytes=new byte[length]; for(int i=0;i<length;i++) bytes[i]=(byte)read(in);
                host=new String(bytes,StandardCharsets.US_ASCII);
            } else throw new IOException("Numeric fixture refuses address type");
            int port=(read(in)<<8)|read(in);
            if (!"127.0.0.1".equals(host) || port!=allowedPort) {
                refusalObserver.accept(host, port);
                throw new IOException("Request escaped owned origin");
            }
            Socket upstream=new Socket(); sockets.add(upstream);
            try(upstream) {
                upstream.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127,0,0,1}), allowedPort),3000);
                if (trace != null) trace.connected(client.getPort(), upstream.getLocalPort(), port);
                upstream.setSoTimeout(5000); connects.incrementAndGet();
                client.getOutputStream().write(new byte[]{5,0,0,1,127,0,0,1,0,0}); client.getOutputStream().flush();
                java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
                pumps.execute(() -> { try { copy(client,upstream); } finally { done.countDown(); } });
                copy(upstream,client);
                if(!done.await(6,TimeUnit.SECONDS) && !closed) throw new IOException("Relay did not unwind");
            } finally { sockets.remove(upstream); }
        } catch(java.net.SocketException | java.net.SocketTimeoutException | java.io.EOFException abandoned) {
            // WebView/OkHttp cancellation deliberately closes its request sockets.
        } catch(Exception error) { if(!closed) failure.compareAndSet(null,error); }
        finally { sockets.remove(client); }
    }
    private static void copy(Socket from,Socket to) {
        try { byte[] bytes=new byte[8192]; int count;
            while((count=from.getInputStream().read(bytes))!=-1) { to.getOutputStream().write(bytes,0,count); to.getOutputStream().flush(); }
        } catch(IOException abandoned) { /* scoped canceled relay */ }
        finally { try { to.shutdownOutput(); } catch(IOException ignored) { } }
    }
    private static int read(InputStream in) throws IOException { int value=in.read(); if(value<0) throw new java.io.EOFException(); return value; }
    private static ThreadPoolExecutor pool(int threads) { return new ThreadPoolExecutor(threads,threads,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(16)); }
    @Override public void close() throws IOException {
        closed=true; listener.close(); for(Socket socket:sockets) socket.close(); sessions.shutdownNow(); pumps.shutdownNow();
        try { acceptor.join(5000); if(acceptor.isAlive() || !sessions.awaitTermination(5,TimeUnit.SECONDS)
                || !pumps.awaitTermination(5,TimeUnit.SECONDS)) throw new IOException("SOCKS fixture failed to stop"); }
        catch(InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IOException(interrupted); }
        healthy();
    }
}
