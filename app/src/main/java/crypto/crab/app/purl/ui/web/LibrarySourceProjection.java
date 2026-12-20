package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.utils.ViewerDestination;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bounded derived labels only; no payload, URL, settings, durable index or route authority. */
final class LibrarySourceProjection {
    static final int MAX_ITEMS=128;
    static final long METADATA_BYTES=128L*1024;
    interface Reader {ViewerDestination.Kind read(OwnedLibraryClient.Item item) throws IOException;}
    static final class Entry {
        private final long id,length;
        private final byte[] digest;
        // null is unavailable; INVALID is a successfully parsed absent/ambiguous source.
        final ViewerDestination.Kind source;
        private Entry(OwnedLibraryClient.Item item,ViewerDestination.Kind source) {
            id=item.id();length=item.length();digest=item.digest();this.source=source;
        }
        boolean matches(OwnedLibraryClient.Item item) {
            return item!=null && item.kind()==OwnedLibraryClient.Kind.RAW_PAGE && id==item.id()
                    && length==item.length() && Arrays.equals(digest,item.digest());
        }
    }
    static Map<Long,Entry> refresh(List<OwnedLibraryClient.Item> items,Map<Long,Entry> previous,
            OwnedLibraryClient.Item seed,ViewerDestination.Kind seedSource,boolean scan,
            boolean retryUnavailable,Reader reader) throws IOException {
        return refresh(items, previous, seed, seedSource, scan, retryUnavailable, reader, ArchiveLimits.current());
    }
    static Map<Long,Entry> refresh(List<OwnedLibraryClient.Item> items,Map<Long,Entry> previous,
            OwnedLibraryClient.Item seed,ViewerDestination.Kind seedSource,boolean scan,
            boolean retryUnavailable,Reader reader,ArchiveLimits limits) throws IOException {
        if(items==null || items.size()>MAX_ITEMS || previous==null || previous.size()>MAX_ITEMS)throw new IOException("Library projection bound");
        // Refuse incoherent native metadata before any payload read.
        final var ids=new HashSet<Long>();
        for(final var item:items) {
            if(item==null || item.id()<1 || item.kind()==null || !ids.add(item.id()))throw new IOException("Library projection identity");
            if(item.kind()==OwnedLibraryClient.Kind.RAW_PAGE
                    && (item.length()<1 || item.length()>limits.supportedBytes || item.digest().length!=32))
                throw new IOException("Library projection source bounds");
        }
        final var next=new LinkedHashMap<Long,Entry>();
        final var seeded=seed!=null && seed.kind()==OwnedLibraryClient.Kind.RAW_PAGE && seedSource!=null?new Entry(seed,seedSource):null;
        for(final var item:items) {
            if(item.kind()!=OwnedLibraryClient.Kind.RAW_PAGE)continue;
            final var retained=previous.get(item.id());
            final Entry entry;
            if(seeded!=null && seeded.matches(item))entry=seeded;
            else if(retained!=null && retained.matches(item) && (retained.source!=null || !retryUnavailable))entry=retained;
            else entry=new Entry(item,scan?reader.read(item):null);
            next.put(item.id(),entry);
        }
        return Collections.unmodifiableMap(next);
    }
    static ViewerDestination.Kind source(Map<Long,Entry> entries,OwnedLibraryClient.Item item) {
        final var entry=entries.get(item.id());return entry!=null && entry.matches(item)?entry.source:null;
    }
    private LibrarySourceProjection() { }
}
