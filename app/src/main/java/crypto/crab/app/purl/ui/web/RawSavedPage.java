package crypto.crab.app.purl.ui.web;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.DataInputStream;
import java.security.MessageDigest;
import java.util.concurrent.*;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** Original saved HTML plus uniquely identified saved resources. No rewritten HTML,
 * pathname, provider access, network client or selected-post authority. */
final class RawSavedPage implements AutoCloseable {
    private final ArchiveDocument.Source source;
    final ArchiveDocument document;
    final String base;
    private final okhttp3.HttpUrl virtualRoot;
    private final long streamLimit;
    private final Map<String,ArchiveDocument.Part> resources=new HashMap<>();
    private final HashSet<String> ambiguous=new HashSet<>();
    private final List<Resource> readers=new ArrayList<>();
    private boolean closed,rendering,mainServed,revoked,failed;
    interface Frames {byte[] read(int number)throws IOException;}
    private ThreadPoolExecutor owner;
    private Frames frames;
    private byte[][] hashes;
    private int stored;
    private BooleanSupplier alive=()->true;
    private Runnable onFailure;
    private long generation;
    private long granted;
    static final class Limit extends IOException {Limit(){super("Raw local resource budget exhausted");}}
    private RawSavedPage(ArchiveDocument.Source source,ArchiveDocument document,int inputBytes,boolean indexed) {
        this.source=source;this.document=document;
        final String host=java.util.UUID.randomUUID()+".purl-snapshot.invalid";
        virtualRoot=source.location==null?okhttp3.HttpUrl.get("https://"+host+"/"):
            source.location.newBuilder().host(host).port(source.location.isHttps()?443:80).fragment(null).build();
        base=virtualRoot.toString();streamLimit=2L*inputBytes;
        for(final var part:source.parts) {
            if(!indexed && (part==source.root || part.decoded==null))continue;
            final var location=ArchiveDocument.destination(part.headers.get("content-location"),source.location);
            if(location!=null)alias(withoutFragment(location.toString()),part);
            final var id=part.headers.get("content-id");
            if(id!=null && id.startsWith("<") && id.endsWith(">"))alias("cid:"+id.substring(1,id.length()-1),part);
        }
    }
    static RawSavedPage read(byte[] bytes,BooleanSupplier cancelled) throws IOException {
        var source=ArchiveDocument.rawSource(bytes,cancelled);
        // Structural standalone source borrows the caller's bytes; this retained owner
        // needs its own bounded copy before the caller scrubs its read workspace.
        if(source.format==ArchiveDocument.Format.HTML){
            final var root=new ArchiveDocument.Part();root.html=bytes.clone();root.decoded=root.html;root.mimeType="text/html";
            source=new ArchiveDocument.Source(source.format,root,List.of(root),null);
        }
        boolean transferred=false;
        try {
            final var document=ArchiveDocument.read(new ByteArrayInputStream(bytes),cancelled);
            if(cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())throw new IOException("Raw preparation cancelled");
            final var page=new RawSavedPage(source,document,bytes.length,false);transferred=true;return page;
        } finally {if(!transferred)scrub(source);}
    }
    private static String string(DataInputStream input)throws IOException{
        int n=input.readInt();
        if(n==-1)return null;
        if(n<0 || n>512*1024 || n>input.available())throw new IOException("Raw string bounds");
        byte[] bytes=new byte[n];input.readFully(bytes);
        return new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Exact byte-only storage reply. Rebuild the link index locally from the
     * reviewed root. Resource offsets refer only to the private decoded file. */
    static RawSavedPage restore(byte[] index,OwnedLibraryClient.Item exact,ThreadPoolExecutor owner,
                                Frames frames,BooleanSupplier alive,BooleanSupplier cancelled)throws IOException{
        var in=new DataInputStream(new ByteArrayInputStream(index));
        byte[] digest=new byte[32];in.readFully(digest);
        int length=in.readInt(),format=in.readUnsignedByte();
        if(!MessageDigest.isEqual(digest,exact.digest()) || length!=exact.length()
                || format>=ArchiveDocument.Format.values().length)throw new IOException("Raw index identity");
        var rootLocation=string(in);
        var location=ArchiveDocument.destination(rootLocation,null);
        var root=new ArchiveDocument.Part();root.mimeType="text/html";root.charset=string(in);
        root.headers.put("content-location",rootLocation);root.headers.put("content-id",string(in));
        int html=in.readInt();
        if(html<0 || html>ArchiveDocument.HTML_LIMIT || html>in.available())throw new IOException("Raw root bounds");
        try{
            root.html=root.decoded=new byte[html];in.readFully(root.html);
            int stored=in.readInt(),count=in.readInt();
            if(stored<0 || stored>length-html || count<0 || count>=ArchiveDocument.PART_LIMIT)throw new IOException("Raw part bounds");
            var parts=new ArrayList<ArchiveDocument.Part>();parts.add(root);
            int position=0;
            for(int i=0;i<count;i++){
                var part=new ArchiveDocument.Part();part.mimeType=string(in);part.charset=string(in);
                part.headers.put("content-location",string(in));part.headers.put("content-id",string(in));
                part.offset=in.readInt();part.length=in.readInt();
                if(part.length<0 || part.offset< -1 || (part.offset>=0)!=ArchiveDocument.supportedResource(part.mimeType))
                    throw new IOException("Raw resource shape");
                if(part.offset>=0){
                    if(part.offset!=position || part.length>stored-position)throw new IOException("Raw resource range");
                    position+=part.length;
                }
                parts.add(part);
            }
            byte[][] hashes=new byte[(stored+32767)/32768][32];
            for(byte[] hash:hashes)in.readFully(hash);
            if(in.available()!=0 || position!=stored)throw new IOException("Raw index tail");
            var source=new ArchiveDocument.Source(ArchiveDocument.Format.values()[format],root,parts,location);
            var document=ArchiveDocument.restored(source.format,source,length,digest,cancelled);
            var page=new RawSavedPage(source,document,length,true);
            page.alive=alive;page.frames=frames;page.owner=owner;page.hashes=hashes;page.stored=stored;
            return page;
        }catch(IOException|RuntimeException|Error failure){
            if(root.html!=null)Arrays.fill(root.html,(byte)0);
            throw failure;
        }
    }
    private void alias(String name,ArchiveDocument.Part part) {
        if(ambiguous.contains(name))return;
        final var previous=resources.putIfAbsent(name,part);
        if(previous!=null && previous!=part){resources.remove(name);ambiguous.add(name);}
    }
    static String withoutFragment(String url){final int at=url.indexOf('#');return at<0?url:url.substring(0,at);}
    synchronized long beginRenderer() throws IOException {
        if(closed || rendering || !readers.isEmpty() || !alive.getAsBoolean())throw new IOException("Original raw renderer still owned");
        revoked=false;failed=false;rendering=true;mainServed=false;granted=0;return ++generation;
    }
    synchronized Resource main(long token,String method,String url) throws IOException {
        require(token);
        if(mainServed || !"GET".equals(method) || !base.equals(url))return null;
        final var resource=grant(token,source.root);mainServed=true;return resource;
    }
    synchronized boolean current(long token){return !closed && rendering && !revoked && !failed && token==generation && alive.getAsBoolean();}
    private void require(long token) throws IOException {if(!current(token))throw new IOException("Raw renderer retired");}
    synchronized Resource open(long token,String method,String url) throws IOException {
        require(token);
        if(!"GET".equals(method) || url==null || url.length()>ArchiveDocument.URL_LIMIT+128)return null;
        final String key;
        if(url.startsWith("cid:"))key=withoutFragment(url);
        else {
            var parsed=okhttp3.HttpUrl.parse(url);if(parsed==null)return null;
            if(parsed.host().equals(virtualRoot.host())) {
                if(source.location==null || !parsed.scheme().equals(virtualRoot.scheme()) || parsed.port()!=virtualRoot.port())return null;
                if(frames!=null){
                    // Validate the literal authority before normalization. The
                    // random origin has its own overhead, never charged to a
                    // relative URL after mapping to the saved origin.
                    try{
                        var uri=new java.net.URI(url);
                        if(uri.getRawUserInfo()!=null || !virtualRoot.host().equalsIgnoreCase(uri.getHost())
                                || uri.getPort()!=-1 && uri.getPort()!=virtualRoot.port())return null;
                        String authority=uri.getRawAuthority();
                        if(!authority.equalsIgnoreCase(virtualRoot.host())
                                && !authority.equalsIgnoreCase(virtualRoot.host()+":"+virtualRoot.port()))return null;
                        int path=uri.getScheme().length()+3+authority.length();
                        var origin=source.location.newBuilder().encodedPath("/").query(null).fragment(null).build().toString();
                        parsed=ArchiveDocument.destination(origin.substring(0,origin.length()-1)+url.substring(path),null);
                    }catch(java.net.URISyntaxException invalid){return null;}
                }else{
                    parsed=parsed.newBuilder().scheme(source.location.scheme()).host(source.location.host()).port(source.location.port()).build();
                    parsed=ArchiveDocument.destination(parsed.toString(),null);
                }
            } else parsed=ArchiveDocument.destination(url,null);
            if(parsed==null)return null;
            key=withoutFragment(parsed.toString());
        }
        final var part=resources.get(key);
        if(part==null || ambiguous.contains(key) || !supported(part.mimeType))return null;
        return grant(token,part);
    }
    private Resource grant(long token,ArchiveDocument.Part part) throws IOException {
        int length=part.decoded==null?part.length:part.decoded.length;
        if(readers.size()>=32 || length>streamLimit-granted)throw new Limit();
        granted+=length;final var result=new Resource(token,part);readers.add(result);return result;
    }
    private static boolean supported(String mime) {
        return mime!=null && (mime.equals("text/css") || mime.startsWith("image/")
            || mime.startsWith("font/") || mime.equals("application/font-woff") || mime.equals("application/vnd.ms-fontobject"));
    }
    synchronized void watch(long token,Runnable listener)throws IOException{
        require(token);onFailure=listener;
    }
    synchronized void rendererFailed(long token){
        if(!rendering || generation!=token || revoked)return;
        failed=true;
        for(var resource:new ArrayList<>(readers))resource.close();
    }
    /** Revoke before WebView.destroy. Never wait here on an RPC or renderer.
     * The owner queue orders physical close behind the final running read. */
    synchronized void revoke(long token)throws IOException {
        if(!rendering || token!=generation)throw new IOException("Stale renderer");
        revoked=true;onFailure=null;
        for(var resource:new ArrayList<>(readers))resource.close();
    }
    /** Invoke only AFTER the exact WebView.destroy() returned. All stream reads serialize
     * with this fence; no borrowed decoder resource outlives the closure receipt. */
    synchronized void rendererDestroyed(long token) throws IOException {
        revoke(token);rendering=false;generation++;
        for(final var resource:new ArrayList<>(readers))resource.close();
        if(!readers.isEmpty())throw new IOException("Raw resource readers remain");
    }
    synchronized boolean hasRenderer(){return rendering || !readers.isEmpty();}
    synchronized long retirementEpoch(){return generation;}
    @Override public synchronized void close() throws IOException {
        if(closed)return;if(rendering || !readers.isEmpty())throw new IOException("Raw renderer closure required");
        closed=true;generation++;resources.clear();ambiguous.clear();scrub(source);
    }
    private static void scrub(ArchiveDocument.Source source) {
        for(final var part:source.parts){if(part.html!=null)Arrays.fill(part.html,(byte)0);if(part.decoded!=null)Arrays.fill(part.decoded,(byte)0);}
    }
    final class Resource extends InputStream {
        final String mime,charset;
        private final long token;
        private ArchiveDocument.Part part;
        private int offset;
        Resource(long token,ArchiveDocument.Part part){this.token=token;this.part=part;mime=part.mimeType.toLowerCase(Locale.ROOT);charset=part.charset;}
        private FutureTask<byte[]> pending;
        private byte[] cached;
        private int cachedIndex=-1;
        @Override public int read() throws IOException {
            byte[] single=new byte[1];return read(single,0,1)<0?-1:single[0]&255;
        }
        @Override public int read(byte[] bytes,int at,int count) throws IOException {
            java.util.Objects.checkFromIndexSize(at,count,bytes.length);
            final FutureTask<byte[]> task;
            final int number;
            synchronized(RawSavedPage.this){
                require(token);
                if(part==null || pending!=null)throw new IOException("Resource closed or busy");
                if(count==0)return 0;
                if(part.decoded!=null){
                    if(offset==part.decoded.length)return -1;
                    int n=Math.min(32768,Math.min(count,part.decoded.length-offset));
                    System.arraycopy(part.decoded,offset,bytes,at,n);offset+=n;return n;
                }
                if(offset==part.length)return -1;
                number=(part.offset+offset)/32768;
                if(cachedIndex==number)return copy(bytes,at,count);
                task=pending=new FutureTask<>(()->{
                    var frame=frames.read(number);
                    if(frame.length!=Math.min(32768,stored-number*32768)
                            || !MessageDigest.isEqual(ArchiveWalk.sha256().digest(frame),hashes[number]))
                        throw new IOException("Raw frame changed");
                    return frame;
                });
                try{owner.execute(task);}
                catch(RejectedExecutionException full){pending=null;failure();throw new Limit();}
            }
            // Never hold the page monitor or a UI lock during storage work.
            try{
                byte[] result=task.get();
                synchronized(RawSavedPage.this){
                    require(token);
                    if(part==null || task!=pending)throw new IOException("Retired frame");
                    if(cached!=null)Arrays.fill(cached,(byte)0);
                    cached=result;cachedIndex=number;pending=null;
                    return copy(bytes,at,count);
                }
            }catch(InterruptedException|ExecutionException|CancellationException unavailable){
                if(unavailable instanceof InterruptedException)Thread.currentThread().interrupt();
                synchronized(RawSavedPage.this){if(part!=null && rendering && generation==token && !revoked)failure();}
                throw new IOException("Raw resource unavailable",unavailable);
            }
        }
        private void failure(){
            rendererFailed(token);
            if(onFailure!=null)onFailure.run();
        }
        private int copy(byte[] bytes,int at,int count){
            int start=(part.offset+offset)%32768;
            int n=Math.min(count,Math.min(part.length-offset,cached.length-start));
            System.arraycopy(cached,start,bytes,at,n);offset+=n;return n;
        }
        @Override public void close(){
            synchronized(RawSavedPage.this){
                if(pending!=null){pending.cancel(false);owner.remove(pending);pending=null;}
                if(cached!=null){Arrays.fill(cached,(byte)0);cached=null;}
                part=null;readers.remove(this);
            }
        }
    }
}
