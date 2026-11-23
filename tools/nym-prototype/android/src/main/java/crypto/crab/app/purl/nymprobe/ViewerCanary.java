package crypto.crab.app.purl.nymprobe;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

/** Own-package TCP accept witness. No TLS key, response, payload read or persistent storage. */
final class ViewerCanary implements AutoCloseable {
    private final ServerSocket listener=new ServerSocket();
    private final Thread worker;
    private volatile boolean closed;
    final AtomicInteger accepts=new AtomicInteger();
    ViewerCanary() throws IOException {
        listener.bind(new InetSocketAddress("127.0.0.1",0));
        worker=new Thread(() -> {
            while(!closed) {
                try(Socket accepted=listener.accept()) { accepts.incrementAndGet(); }
                catch(IOException error) { if(!closed)throw new IllegalStateException(error); }
            }
        },"nym-own-canary");
        worker.start();
    }
    String url() { return HeadlessViewer.unique("https://127.0.0.1:"+listener.getLocalPort()+"/","owned-canary"); }
    @Override public void close() throws IOException {
        closed=true; listener.close();
        try { worker.join(2000); } catch(InterruptedException error) { Thread.currentThread().interrupt(); throw new IOException(error); }
        if(worker.isAlive())throw new IOException("Own canary did not retire");
    }
}
