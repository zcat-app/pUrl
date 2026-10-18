package crypto.crab.app.purl.ui.web;

import java.io.ByteArrayInputStream;
import java.io.IOException;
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
    private boolean closed,rendering,mainServed;
    private long generation;
    private long granted;
    static final class Limit extends IOException {Limit(){super("Raw local resource budget exhausted");}}
    private RawSavedPage(ArchiveDocument.Source source,ArchiveDocument document,int inputBytes) {
        this.source=source;this.document=document;
        final String host=java.util.UUID.randomUUID()+".purl-snapshot.invalid";
        virtualRoot=source.location==null?okhttp3.HttpUrl.get("https://"+host+"/"):
            source.location.newBuilder().host(host).port(source.location.isHttps()?443:80).fragment(null).build();
        base=virtualRoot.toString();streamLimit=2L*inputBytes;
        for(final var part:source.parts) {
            if(part==source.root || part.decoded==null)continue;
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
            final var page=new RawSavedPage(source,document,bytes.length);transferred=true;return page;
        } finally {if(!transferred)scrub(source);}
    }
    private void alias(String name,ArchiveDocument.Part part) {
        if(ambiguous.contains(name))return;
        final var previous=resources.putIfAbsent(name,part);
        if(previous!=null && previous!=part){resources.remove(name);ambiguous.add(name);}
    }
    static String withoutFragment(String url){final int at=url.indexOf('#');return at<0?url:url.substring(0,at);}
    synchronized long beginRenderer() throws IOException {
        if(closed || rendering || !readers.isEmpty())throw new IOException("Original raw renderer still owned");
        rendering=true;mainServed=false;granted=0;return ++generation;
    }
    synchronized Resource main(long token,String method,String url) throws IOException {
        require(token);
        if(mainServed || !"GET".equals(method) || !base.equals(url))return null;
        final var resource=grant(token,source.root);mainServed=true;return resource;
    }
    synchronized boolean current(long token){return !closed && rendering && token==generation;}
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
                parsed=parsed.newBuilder().scheme(source.location.scheme()).host(source.location.host()).port(source.location.port()).build();
                parsed=ArchiveDocument.destination(parsed.toString(),null);
            } else parsed=ArchiveDocument.destination(url,null);
            if(parsed==null)return null;
            key=withoutFragment(parsed.toString());
        }
        final var part=resources.get(key);
        if(part==null || ambiguous.contains(key) || !supported(part.mimeType))return null;
        return grant(token,part);
    }
    private Resource grant(long token,ArchiveDocument.Part part) throws IOException {
        if(readers.size()>=32 || part.decoded.length>streamLimit-granted)throw new Limit();
        granted+=part.decoded.length;final var result=new Resource(token,part);readers.add(result);return result;
    }
    private static boolean supported(String mime) {
        return mime!=null && (mime.equals("text/css") || mime.startsWith("image/")
            || mime.startsWith("font/") || mime.equals("application/font-woff") || mime.equals("application/vnd.ms-fontobject"));
    }
    /** Invoke only AFTER the exact WebView.destroy() returned. All stream reads serialize
     * with this fence; no borrowed decoder resource outlives the closure receipt. */
    synchronized void rendererDestroyed(long token) throws IOException {
        require(token);rendering=false;generation++;
        for(final var resource:new ArrayList<>(readers))resource.close();
        if(!readers.isEmpty())throw new IOException("Raw resource readers remain");
    }
    synchronized boolean hasRenderer(){return rendering || !readers.isEmpty();}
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
        @Override public int read() throws IOException {
            synchronized(RawSavedPage.this){require(token);if(part==null)throw new IOException("Resource closed");return offset==part.decoded.length?-1:part.decoded[offset++]&255;}
        }
        @Override public int read(byte[] bytes,int at,int count) throws IOException {
            synchronized(RawSavedPage.this){
                java.util.Objects.checkFromIndexSize(at,count,bytes.length);require(token);
                if(part==null)throw new IOException("Resource closed");if(count==0)return 0;
                if(offset==part.decoded.length)return -1;
                final int n=Math.min(32768,Math.min(count,part.decoded.length-offset));
                System.arraycopy(part.decoded,offset,bytes,at,n);offset+=n;return n;
            }
        }
        @Override public void close(){synchronized(RawSavedPage.this){part=null;readers.remove(this);}}
    }
}
