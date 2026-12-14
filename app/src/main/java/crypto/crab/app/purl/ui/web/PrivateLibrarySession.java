package crypto.crab.app.purl.ui.web;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import crypto.crab.app.purl.live.LiveFilePolicy;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.model.SelectedPostCodec;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** One process-retained native screen owner and one original off-main storage client.
 * No Activity/provider URI enters saved state; a blocked original job admits no replacement. */
final class PrivateLibrarySession {
    enum State { OPENING, LIBRARY, CHOICE, SELECT, POST, RAW, WORKING, CLOSING, UNAVAILABLE, LIVE, OPAQUE }
    enum Notice { NONE, CANCELLED, COPY_CANCELLED, FORMAT, SOURCE, LIMIT, PROVIDER, STORAGE, CAPABILITY, CLEANUP, FILE_LIMIT }
    private static final class SourceUnavailable extends IOException {SourceUnavailable(IOException cause){super("Saved source unavailable",cause);}}
    private static final class ProjectionCleanupFailure extends IOException {ProjectionCleanupFailure(Exception cause){super("Source label memory retirement unproved",cause);}}
    private static final class ProviderUnavailable extends IOException {ProviderUnavailable(Exception cause){super("Saved provider unavailable",cause);}}
    private static final class FileTooLarge extends IOException {
        final int limitMiB;
        FileTooLarge(long maximum,IOException cause){super("File exceeds captured limit",cause);limitMiB=(int)(maximum/(1024*1024));}
    }
    int fileLimitNoticeMiB;
    private static final long MIB=1024L*1024;
    private static PrivateLibrarySession active;
    static synchronized PrivateLibrarySession acquire(Context context,PrivateLibrarySession retained) {
        if(retained!=null && active==retained && !retained.closing)return retained;
        if(active!=null)throw new IllegalStateException("Original library owner remains active");
        active=new PrivateLibrarySession(context.getApplicationContext());return active;
    }
    private final Context context;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ThreadPoolExecutor worker;
    private final java.util.concurrent.ExecutorService limitIo=java.util.concurrent.Executors.newSingleThreadExecutor(task->{
        final var t=new Thread(task,"private-library-limit");t.setDaemon(true);return t;
    });
    private long limitRefreshSequence;
    private volatile Thread ownerThread;
    private volatile OwnedLibraryClient client;
    private volatile long generation;
    private volatile boolean closing,cancelled,commit;
    private volatile ArchiveTransferWorker.Operation provider;
    private WeakReference<Runnable> observer=new WeakReference<>(null);
    private final LinkedHashMap<Long,OwnedLibraryClient.Item> pending=new LinkedHashMap<>();
    State state=State.OPENING;
    Notice notice=Notice.NONE;
    boolean busy=true,picker,kept,recoveredDecision;
    List<OwnedLibraryClient.Item> items=List.of();
    Map<Long,LibrarySourceProjection.Entry> sourceRows=Map.of();
    private OwnedLibraryClient.Memory sourceMetadata;
    private boolean sourceMetadataAttempted;
    /** Kept Selected-post list labels (text / image occurrences) from the owner's own preview description; unknown items are absent. */
    Map<Long,LibrarySummary.Entry> summaryRows=Map.of();
    private final Map<Long,LibrarySummary.Entry> observedSummaries=new java.util.LinkedHashMap<>();
    private boolean summariesLoaded;
    OwnedLibraryClient.Status status;
    enum CleanupOutcome { NONE, CHECKING, CHECKED, PENDING, REFUSED, TRANSFER_FAILED }
    record CleanupSnapshot(OwnedLibraryClient.Status status,int keptCount,boolean recoveredDecision) { }
    CleanupOutcome cleanupOutcome=CleanupOutcome.NONE;
    Notice cleanupRefusal=Notice.STORAGE;
    CleanupSnapshot cleanupSnapshot;

    boolean canRetryCleanup() {
        return state==State.LIBRARY && !busy && !closing && hasRetryableCleanup();
    }

    OwnedLibraryClient.Item original,item;
    OwnedLibraryClient.Review review;
    SelectedPostCodec.Description description;
    SelectedPostDraft draft;
    SelectedPostDraft.Content reedit;
    String source="",author="",date="";
    int page;
    boolean actualSize;
    final ArrayList<String> textEdits=new ArrayList<>();
    Picture picture;
    RawSavedPage raw;
    boolean rawReady,rawDisplayRequested;
    final boolean rawTor;
    boolean liveReceive,liveTor,liveRunning,liveDone,liveAcknowledged,liveConsent,liveServersChanged;
    private long localFileId,savedFileId;
    boolean localFile(){return item!=null && item.kind()==OwnedLibraryClient.Kind.OPAQUE && item.id()==localFileId;}
    boolean opaqueSaved(){return item!=null && item.kind()==OwnedLibraryClient.Kind.OPAQUE && item.id()==savedFileId;}
    boolean liveCodeDetailsExpanded;
    volatile String liveCode="";
    private volatile boolean liveSendCodeWithdrawn;
    String liveOffer="",liveFileName="shared-file.bin";
    boolean liveFileOnly;
    int liveLimitMiB=LiveFilePolicy.RECOMMENDED_MIB;
    boolean liveLimitAvailable=true;
    private long activeReceiveMaximum;
    long receiveMaximum() {
        if(liveRunning)return activeReceiveMaximum;
        return receiveMaximum(LiveFilePolicy.configuredBytes(liveLimitMiB),liveFileOnly);
    }
    private static long receiveMaximum(long maximum,boolean fileOnly) {
        return fileOnly?maximum:Math.min(maximum,16*MIB);
    }
    private int readFileLimit() throws IOException {
        try {
            liveLimitMiB=LiveFileSettings.read(context);
            liveLimitAvailable=true;
            return liveLimitMiB;
        }catch(IOException|RuntimeException failure){
            liveLimitAvailable=false;
            throw failure;
        }
    }
    void refreshFileLimit() {
        requireMain();if(closing || liveRunning || busy || state==State.UNAVAILABLE)return;
        final long request=++limitRefreshSequence;
        try {
            limitIo.execute(()->{
                int loaded=liveLimitMiB;boolean available;
                try{loaded=LiveFileSettings.read(context);available=true;}
                catch(IOException|RuntimeException failure){available=false;}
                final int finalLoaded=loaded;final boolean finalAvailable=available;
                main.post(()->{
                    if(closing || liveRunning || busy || state==State.UNAVAILABLE || request!=limitRefreshSequence)return;
                    if(finalAvailable!=liveLimitAvailable || finalAvailable && finalLoaded!=liveLimitMiB){
                        if(finalAvailable)liveLimitMiB=finalLoaded;
                        liveLimitAvailable=finalAvailable;
                        notifyUi();
                    }
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException ignored){}
    }
    void updateFileLimit(int mib) {
        requireMain();if(liveRunning || busy || closing || state==State.UNAVAILABLE)return;
        LiveFilePolicy.configuredBytes(mib);
        ++limitRefreshSequence;
        final State previous=state;commit=true; // Save is one atomic preference commit, not cancellation of the pending file.
        start(previous,false,token->{
            try {
                LiveFileSettings.save(context,mib);
                liveLimitMiB=mib;liveLimitAvailable=true;state=previous;
            }catch(IOException|RuntimeException failure){
                try{readFileLimit();}catch(IOException|RuntimeException unreadable){failure.addSuppressed(unreadable);}
                throw failure;
            }
        });
    }
    private boolean importedForSend;
    volatile long liveProgress;
    long liveTotal,liveDeadline,liveAbsoluteDeadline;
    enum LiveEnd { NONE, ACK, DECLINED, CANCELLED, EXPIRED, ROUTE_LOST, REFUSED, FAILED }
    LiveEnd liveEnd=LiveEnd.NONE;
    volatile boolean liveOfferDecided;
    final java.util.concurrent.atomic.AtomicInteger liveDecision=new java.util.concurrent.atomic.AtomicInteger();
    volatile boolean liveCancel,liveTransportRetired;
    private LivePoll livePoll;
    private State liveReturn;
    private Runnable liveExpiry;
    private volatile crypto.crab.app.purl.live.OwnedReceiveRouteLease liveRoute;
    crypto.crab.app.purl.tor.TorController.ReadyRoute liveReady;
    crypto.crab.app.purl.utils.SharingServerConfig liveServers;
    private SelectedPostSource.Quarantine extraction;
    private OwnedLibraryClient.Memory extractionMemory,descriptionMemory,mementoMemory,rawMemory;
    private PrivateLibrarySession(Context context) {
        this.context=context;
        rawTor=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(context);
        worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1),task->{
            final var t=new Thread(task,"private-library");t.setDaemon(true);ownerThread=t;return t;
        });
        worker.execute(()->{
            try{client=new OwnedLibraryClient(context);try{readFileLimit();}catch(IOException unavailable){/* Refuse file operations until the setting is readable. */}refresh();finish(State.LIBRARY,Notice.NONE);}
            catch(Exception|Error failure){
                Thread.interrupted();
                if(cancelled && !closing && failure instanceof IOException && !(failure instanceof ProjectionCleanupFailure)
                        && client!=null && client.isAlive()) {
                    try{refresh();finish(State.LIBRARY,Notice.CANCELLED);return;}catch(Exception retained){/* Original cleanup refusal below. */}
                }
                finish(State.UNAVAILABLE,failure instanceof OwnedLibraryClient.CapabilityUnavailable?Notice.CAPABILITY:Notice.CLEANUP);
            }
        });
    }
    boolean committing(){return commit;}
    enum WarningScope { LIBRARY, CONTENT, RECEIVED, SEND_SETUP, ACTIVE_TRANSFER, TRANSFER_RESULT, REVIEW_SEND, REVIEW_RECEIVE, OFFER }
    private final java.util.EnumMap<WarningScope,java.util.Set<Integer>> dismissedWarnings=new java.util.EnumMap<>(WarningScope.class);
    private long warningGeneration=Long.MIN_VALUE;
    private long warningSendItem=Long.MIN_VALUE;
    private final java.util.Set<Integer> dismissedSendReviewWarnings=new java.util.HashSet<>();
    boolean offerDetailsOpen=true;
    boolean transferSettingsOpen;

    void syncWarnings(){
        requireMain();
        final long selection=item==null?Long.MIN_VALUE:item.id();
        if(warningSendItem!=selection){
            warningSendItem=selection;
            dismissedSendReviewWarnings.clear();
        }
        if(warningGeneration!=generation){
            warningGeneration=generation;
            dismissedWarnings.clear();
            offerDetailsOpen=true;
        }
    }

    boolean warningDismissed(WarningScope scope,int title){
        syncWarnings();
        return scope==WarningScope.REVIEW_SEND?dismissedSendReviewWarnings.contains(title):
            dismissedWarnings.getOrDefault(scope,java.util.Set.of()).contains(title);
    }

    void dismissWarning(WarningScope scope,int title){
        syncWarnings();
        if(scope==WarningScope.REVIEW_SEND)dismissedSendReviewWarnings.add(title);
        else dismissedWarnings.computeIfAbsent(scope,key->new java.util.HashSet<>()).add(title);
    }

    // A code restored after an intervening edit must not revive an old confirmation.
    private long receiveRevision;
    long receiveRevision(){return receiveRevision;}
    ReceiveCode.Status receiveCodeStatus(){return ReceiveCode.check(liveCode);}

    private boolean editingReceive(){
        return state==State.LIVE && liveReceive && !busy && !closing && !liveRunning && !liveDone;
    }

    boolean canReviewReceive(){
        return editingReceive() && liveConsent && receiveCodeStatus()==ReceiveCode.Status.VALID;
    }

    void setReceiveConsent(boolean checked){
        requireMain();
        if(!editingReceive())return;
        liveConsent=checked && receiveCodeStatus()==ReceiveCode.Status.VALID;
        if(!liveConsent)receiveRevision++;
    }

    void updateReceiveCode(String value){
        requireMain();
        if(!editingReceive() || liveCode.equals(value))return;
        receiveRevision++;
        dismissedWarnings.remove(WarningScope.REVIEW_RECEIVE);
        liveConsent=false;
        liveCode=value;
    }

    long actionGeneration(){return generation;}
    void rendererRetirementFailed(){requireMain();generation++;state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
    boolean cancelling(){return cancelled;}
    boolean acceptsEditLength(int index,int nextLength){
        if(nextLength>65536)return false;long total=nextLength;
        for(int i=0;i<textEdits.size();i++)if(i!=index && textEdits.get(i)!=null)total+=textEdits.get(i).length();
        return total<=512*1024;
    }
    void attach(Runnable next){requireMain();observer=new WeakReference<>(next);notifyUi();}
    void detach(Runnable exact){requireMain();if(observer.get()==exact)observer.clear();}
    private void notifyUi(){final var o=observer.get();if(o!=null)o.run();}
    private static void requireMain(){if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("Main owner required");}
    private boolean current(long token){return !closing && !cancelled && token==generation;}
    private void check(long token) throws IOException {if(!current(token))throw new IOException("Private action cancelled");}
    private interface Work {void run(long token) throws Exception;}
    private void start(State fallback,Work work){start(fallback,true,work);}
    private void start(State fallback,boolean retireImage,Work work) {
        start(fallback,retireImage,Notice.CANCELLED,work);
    }
    private void start(State fallback,boolean retireImage,Notice cancellation,Work work) {
        requireMain();if(busy || closing || state==State.UNAVAILABLE)return;
        final boolean checking=cleanupOutcome==CleanupOutcome.CHECKING;
        if(!checking)cleanupOutcome=CleanupOutcome.NONE;
        cancelled=false;busy=true;notice=Notice.NONE;state=State.WORKING;final long token=++generation;
        // Native Activity synchronously detaches all old private Views before a worker can release them.
        notifyUi();
        if(state==State.UNAVAILABLE){
            if(checking){cleanupOutcome=CleanupOutcome.NONE;cleanupSnapshot=null;}
            busy=false;commit=false;notifyUi();return;
        }
        worker.execute(()->{
            State next=fallback;Notice result=Notice.NONE;boolean projectionCleanupFailed=false;
            try{if(retireImage)retirePicture();work.run(token);check(token);next=state;}
            catch(Exception|Error failure) {
                projectionCleanupFailed=failure instanceof ProjectionCleanupFailure;
                result=failure instanceof OwnedLibraryClient.Refused r && r.code==5?Notice.LIMIT:Notice.STORAGE;
                if(failure instanceof SourceUnavailable)result=Notice.SOURCE;
                if(failure instanceof ArchiveTransferWorker.LimitExceeded)result=Notice.LIMIT;
                if(failure instanceof FileTooLarge tooLarge){fileLimitNoticeMiB=tooLarge.limitMiB;result=Notice.FILE_LIMIT;}
                if(failure instanceof OwnedLibraryClient.Refused r && r.code==OwnedLibraryClient.FORMAT_REFUSED)result=Notice.SOURCE;
                if(failure instanceof ProviderUnavailable)result=Notice.PROVIDER;
                if(cancelled)result=cancellation;
                if(next==State.SELECT && draft==null)next=State.CHOICE;
                if(failure instanceof Error || failure instanceof ProjectionCleanupFailure || client==null || !client.isAlive()
                        || client.status()!=null && client.status().recoveryBlocked())next=State.UNAVAILABLE;
            } finally {
                provider=null;commit=false;Thread.interrupted();
                if(closing){cleanupAndClose();return;}
                if(cancelled && !projectionCleanupFailed) {
                    result=cancellation;
                    try{if(fallback==State.OPAQUE){next=State.OPAQUE;savedFileId=0;}else{clearPending();refresh();next=State.LIBRARY;}}
                    catch(Exception failure){next=State.UNAVAILABLE;result=Notice.CLEANUP;}
                }
                finish(next,result);
            }
        });
    }
    private void finish(State next,Notice result) {
        main.post(()->{
            if(closing){worker.execute(this::cleanupAndClose);return;}
            if(cleanupOutcome==CleanupOutcome.CHECKING){
                cleanupOutcome=cleanupResult(next,result,status);
                if(cleanupOutcome==CleanupOutcome.REFUSED && result!=Notice.NONE)cleanupRefusal=result;
                cleanupSnapshot=null;
            }
            state=next;notice=result;busy=false;
            if(importedForSend){importedForSend=false;if(result==Notice.NONE && next==State.OPAQUE && !cancelled){openLive(false);return;}}
            notifyUi();
        });
    }
    private void refresh() throws IOException {refresh(false);}
    private void refresh(boolean retryUnavailable) throws IOException {
        final long token=generation;
        try{readFileLimit();}catch(IOException|RuntimeException unavailable){/* Keep liveLimitAvailable false until readable. */}
        final var currentItems=List.copyOf(client.list());
        status=client.refresh();recoveredDecision=client.recoveredDecision();
        final boolean scan=current(token);
        if(scan && sourceMetadata==null && !sourceMetadataAttempted
                && currentItems.stream().anyMatch(value->value.kind()==OwnedLibraryClient.Kind.RAW_PAGE)) {
            sourceMetadataAttempted=true;
            try{sourceMetadata=client.reserveMemory(LibrarySourceProjection.METADATA_BYTES);check(token);}
            catch(OwnedLibraryClient.Refused limit){
                if(limit.code!=5 || !client.isAlive())throw limit;check(token);
            }
        }
        if(sourceMetadata!=null) {
            final var seed=raw!=null?item:null;
            final var seedKind=raw!=null?raw.document.sourceKind:null;
            sourceRows=LibrarySourceProjection.refresh(currentItems,sourceRows,seed,seedKind,scan,retryUnavailable,
                    value->readSourceCategory(value,token));
        } else sourceRows=Map.of();
        reconcileSummaries(currentItems);
        items=currentItems;
    }
    /** Admitted observation: the exact reviewed item's complete owner preview. No payload is read and no RPC is made for a label. */
    private void observeSummary(OwnedLibraryClient.Item exact,SelectedPostCodec.Description described) {
        final var summary=exact==null || exact.kind()!=OwnedLibraryClient.Kind.SELECTED_POST?null:LibrarySummary.of(described);
        if(summary!=null)observedSummaries.put(exact.id(),new LibrarySummary.Entry(exact,summary));
    }
    private java.io.File summaryFile(){return new java.io.File(context.getNoBackupFilesDir(),"library-summary-v1");}
    private void reconcileSummaries(List<OwnedLibraryClient.Item> listed) throws IOException {
        if(!summariesLoaded){summaryRows=LibrarySummary.load(summaryFile());summariesLoaded=true;}
        final var next=LibrarySummary.reconcile(listed,summaryRows,observedSummaries);
        final var ids=new java.util.HashSet<Long>();for(final var value:listed)ids.add(value.id());
        observedSummaries.keySet().retainAll(ids);
        if(!LibrarySummary.sameLabels(next,summaryRows)){
            // A failed label save only costs persistence: the label stays valid for this process and never affects the item.
            try{LibrarySummary.save(summaryFile(),next);}catch(IOException|RuntimeException ignored){}
        }
        summaryRows=next;
    }
    private crypto.crab.app.purl.utils.ViewerDestination.Kind readSourceCategory(OwnedLibraryClient.Item exact,long token) throws IOException {
        check(token);
        final long charge=Math.addExact(8*MIB,Math.multiplyExact(5,exact.length()));
        if(charge>64*MIB)return null; // Same existing Raw reservation maximum, never raised for a label.
        final OwnedLibraryClient.Memory memory;
        try{memory=client.reserveMemory(charge);}
        catch(OwnedLibraryClient.Refused limit){if(limit.code!=5 || !client.isAlive())throw limit;check(token);return null;}
        byte[] bytes=null;Throwable primary=null;
        try {
            check(token);bytes=client.read(exact,memory);check(token); // Read/integrity failures remain storage failures.
            try {
                final var source=ArchiveDocument.read(new ByteArrayInputStream(bytes),()->!current(token)).sourceKind;
                check(token);return source;
            } catch(IOException parse){check(token);return null;}
        } catch(IOException|RuntimeException|Error failed){primary=failed;throw failed;}
        finally {
            if(bytes!=null)Arrays.fill(bytes,(byte)0);
            try{memory.close();}catch(IOException|RuntimeException retained){final var failure=new ProjectionCleanupFailure(retained);if(primary!=null)failure.addSuppressed(primary);throw failure;}
        }
    }
    private void closeSourceMetadata() throws IOException {
        sourceRows=Map.of();
        if(sourceMetadata!=null){sourceMetadata.close();sourceMetadata=null;}
    }
    static CleanupOutcome cleanupResult(State next, Notice notice, OwnedLibraryClient.Status receipt) {
        if(next!=State.LIBRARY || notice==Notice.CANCELLED)return CleanupOutcome.NONE;
        if(notice!=Notice.NONE || receipt==null || receipt.recoveryBlocked())return CleanupOutcome.REFUSED;
        return receipt.tombstones()>0?CleanupOutcome.PENDING:CleanupOutcome.CHECKED;
    }
    void reload(){
        requireMain();
        if(state!=State.LIBRARY || busy || closing)return;
        final var original=client;
        if(original==null || !original.isAlive() || status!=null && status.recoveryBlocked()){
            cleanupOutcome=CleanupOutcome.NONE;
            state=State.UNAVAILABLE;notice=Notice.CLEANUP;notifyUi();return;
        }
        cleanupSnapshot=new CleanupSnapshot(status,items.size(),recoveredDecision);
        cleanupRefusal=Notice.STORAGE;
        cleanupOutcome=CleanupOutcome.CHECKING;
        start(State.LIBRARY,token->{
            original.acknowledgeRecovery();original.sweep();
            if(sourceMetadata==null)sourceMetadataAttempted=false;
            refresh(true);
            if(status.recoveryBlocked())throw new IOException("Library cleanup remains blocked");
            state=State.LIBRARY;
        });
    }
    void importSaved(Uri uri) {
        if(state!=State.LIBRARY || uri==null)return;
        if(!"content".equals(uri.getScheme()) || uri.toString().length()>8192){notice=Notice.PROVIDER;notifyUi();return;}
        start(State.LIBRARY,token->{
            client.acknowledgeRecovery();recoveredDecision=false;
            final long id=client.begin(OwnedLibraryClient.Kind.RAW_PAGE,ArchiveDocument.INPUT_LIMIT);
            final var operation=new ArchiveTransferWorker.Operation();provider=operation;
            try {
                ArchiveTransferWorker.copy(operation,()->{
                    final java.io.InputStream input;
                    try{input=context.getContentResolver().openInputStream(uri);if(input==null)throw new IOException("Missing saved document stream");}
                    catch(IOException|SecurityException failure){throw new ProviderUnavailable(failure);}
                    return new java.io.FilterInputStream(input){
                        @Override public int read(byte[] bytes,int at,int count) throws IOException {
                            check(token);final int n;
                            try{n=in.read(bytes,at,count);if(n==0 || n < -1 || n>count)throw new IOException("Invalid saved document read");}
                            catch(IOException|SecurityException failure){throw new ProviderUnavailable(failure);}check(token);return n;
                        }
                        @Override public void close() throws IOException {try{in.close();}catch(IOException|SecurityException failure){throw new ProviderUnavailable(failure);}}
                    };
                },()->new OutputStream(){
                    boolean closed;
                    @Override public void write(int value) throws IOException {write(new byte[]{(byte)value},0,1);}
                    @Override public void write(byte[] bytes,int offset,int count) throws IOException {
                        check(token);for(int at=0;at<count;at+=32768)client.write(id,bytes,offset+at,Math.min(32768,count-at));
                    }
                    @Override public void close() throws IOException {if(!closed){closed=true;client.finish(id);}}
                },ArchiveDocument.INPUT_LIMIT);
                check(token);final var saved=client.info(id);pending.put(id,saved);
                final var accepted=client.review(saved,token);client.invalidate(accepted);check(token);
                original=saved;item=null;kept=false;reedit=null;source="";author="";date="";state=State.CHOICE;
            } catch(Exception failure) {
                try{client.discard(id);pending.remove(id);}catch(Exception retained){failure.addSuppressed(retained);}throw failure;
            }
        });
    }
    void importFile(Uri uri) {
        requireMain();if(uri==null || busy || closing || state!=State.LIBRARY)return;
        if(!"content".equals(uri.getScheme()) || uri.toString().length()>8192){notice=Notice.PROVIDER;notifyUi();return;}
        ++limitRefreshSequence;
        start(State.LIBRARY,token->{
            check(token);
            final long maximum=LiveFilePolicy.configuredBytes(readFileLimit());
            check(token);
            clearPending();
            final long id=client.begin(OwnedLibraryClient.Kind.OPAQUE,maximum);
            try(final var memory=client.reserveMemory(128*1024)) {
                String display=null;
                try(final var cursor=context.getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)) {
                    if(cursor!=null && cursor.moveToFirst())display=cursor.getString(0);
                }catch(RuntimeException ignored){ /* Metadata is optional and never a pathname. */ }
                final String name=crypto.crab.app.purl.live.LiveFilePolicy.offeredName(display);
                final var operation=new ArchiveTransferWorker.Operation();provider=operation;
                ArchiveTransferWorker.copy(operation,()->{
                    check(token);final var input=context.getContentResolver().openInputStream(uri);
                    if(input==null)throw new IOException("File source unavailable");return input;
                },()->new OutputStream(){
                    @Override public void write(int value)throws IOException{write(new byte[]{(byte)value},0,1);}
                    @Override public void write(byte[] bytes,int offset,int count)throws IOException{check(token);client.write(id,bytes,offset,count);}
                },maximum);
                check(token);final var exact=client.finish(id);check(token);pending.put(id,exact);
                item=exact;localFileId=exact.id();savedFileId=0;kept=false;liveFileName=name;state=State.OPAQUE;
                importedForSend=true;
            }catch(Exception failure){
                boolean discarded=false;
                try{client.discard(id);pending.remove(id);discarded=true;}catch(Exception retained){failure.addSuppressed(retained);}
                if(discarded && failure instanceof ArchiveTransferWorker.LimitExceeded tooLarge)throw new FileTooLarge(maximum,tooLarge);
                throw failure;
            }
        });
    }
    void selectSaved() {
        if(original==null || !(state==State.CHOICE || state==State.POST))return;
        final var retained=reedit;
        start(State.CHOICE,token->{
            invalidate();releaseExtraction();releaseRaw();
            for(final var old:new ArrayList<>(pending.values()))if(original==null || old.id()!=original.id()){
                client.discard(old.id());pending.remove(old.id());
            }
            item=null;kept=original!=null && !pending.containsKey(original.id());
            final var memory=client.reserveMemory(Math.addExact(16*MIB,Math.multiplyExact(4,original.length())));
            byte[] bytes=null;SelectedPostSource.Quarantine next=null;OwnedLibraryClient.Memory held=null;
            try {
                bytes=client.read(original,memory);
                try{next=SelectedPostSource.read(bytes,()->!current(token));}catch(IOException failure){throw new SourceUnavailable(failure);}
                final var editor=new SelectedPostDraft(next);if(retained!=null)editor.restore(retained);
                held=client.reserveMemory(next.retainedByteBudget());check(token);
                extraction=next;next=null;extractionMemory=held;held=null;draft=editor;
                source=editor.source();author=editor.author();date=editor.date();reedit=null;
                textEdits.clear();for(final var record:editor.selections())textEdits.add(record.text());
                if(mementoMemory!=null){mementoMemory.close();mementoMemory=null;}state=State.SELECT;
            } finally {
                if(bytes!=null)Arrays.fill(bytes,(byte)0);if(next!=null)next.close();if(held!=null)held.close();memory.close();
            }
        });
    }
    void metadataChanged(int field,String value) {
        requireMain();if(busy || state!=State.SELECT || draft==null)return;
        if(field==0)source=value;else if(field==1)author=value;else date=value;draft.edited();
    }
    boolean textChanged(int index,String value) {
        requireMain();if(busy || state!=State.SELECT || draft==null)return false;
        textEdits.set(index,value);
        try{draft.editText(index,value);notice=Notice.NONE;return true;}
        catch(IllegalArgumentException invalid){notice=Notice.FORMAT;return false;}
    }
    void addRange(int candidate,int start,int end) {
        requireMain();if(busy || state!=State.SELECT || draft==null)return;
        try{draft.addText(candidate,start,end);textEdits.add(draft.selections().get(draft.count()-1).text());notice=Notice.NONE;}
        catch(IllegalArgumentException invalid){notice=Notice.FORMAT;}notifyUi();
    }
    void addImage(int candidate) {
        requireMain();if(busy || state!=State.SELECT || draft==null)return;
        try{draft.addImage(candidate);textEdits.add(null);notice=Notice.NONE;}
        catch(IllegalArgumentException invalid){notice=Notice.FORMAT;}notifyUi();
    }
    void remove(int index) {
        requireMain();if(busy || state!=State.SELECT || draft==null)return;
        draft.remove(index);textEdits.remove(index);notice=Notice.NONE;notifyUi();
    }
    void move(int from,int to) {
        requireMain();if(busy || state!=State.SELECT || draft==null || to<0 || to>=draft.count())return;
        draft.move(from,to);textEdits.add(to,textEdits.remove(from));notice=Notice.NONE;notifyUi();
    }

    void previewSelected() {
        if(state!=State.SELECT || draft==null)return;
        final var editor=draft;
        try{
            editor.metadata(source,author,date);
            for(int i=0;i<editor.selections().size();i++)if(!editor.selections().get(i).image())editor.editText(i,textEdits.get(i));
        }catch(IllegalArgumentException invalid){notice=Notice.FORMAT;notifyUi();return;}
        final SelectedPostDraft.Content selected;
        try{selected=editor.snapshot();}catch(IllegalArgumentException empty){notice=Notice.FORMAT;notifyUi();return;}
        start(State.SELECT,token->{
            final var temporary=new ArrayList<OwnedLibraryClient.Item>();
            long target=0;
            Throwable failed=null;
            try(final var wireMemory=client.reserveMemory(512*1024)) {
                long maximum=28+2048+1024+128;
                for(final var record:selected.records())maximum+=record.image()?16+SelectedPostCodec.MAX_PNG_BYTES:8+SelectedPostCodec.MAX_TEXT_BYTES;
                target=client.begin(OwnedLibraryClient.Kind.SELECTED_POST,Math.min(SelectedPostCodec.MAX_PACKAGE_BYTES,maximum));
                append(target,SelectedPostCodec.frameHeader(selected.source(),selected.author(),selected.date(),selected.records().size()));
                for(int i=0;i<selected.records().size();i++) {
                    check(token);editor.requireContent(selected);final var record=selected.records().get(i);
                    if(!record.image())append(target,SelectedPostCodec.frameText(record.text()));
                    else {
                        final int ordinal=i;
                        final OwnedLibraryClient.Item sourceItem;
                        try(final var sourceMemory=client.reserveMemory(4*MIB+128*1024)) {
                            sourceItem=editor.withSource(selected,ordinal,(mime,width,height,borrowed)->{
                                final var stored=client.store(OwnedLibraryClient.Kind.SOURCE_RASTER,borrowed);
                                pending.put(stored.id(),stored);temporary.add(stored);return stored;
                            });
                        } // Exact source storage completed; withSource scrubbed the borrowed main copy.
                        check(token);editor.requireContent(selected);
                        final var dimensions=editor.candidates().get(record.sourceOrdinal());
                        final var derived=client.derive(sourceItem,dimensions.mime(),dimensions.width(),dimensions.height());
                        pending.put(derived.id(),derived);temporary.add(derived);
                        client.discard(sourceItem.id());pending.remove(sourceItem.id());temporary.remove(sourceItem);
                        append(target,SelectedPostCodec.framePng(dimensions.width(),dimensions.height(),derived.length()));
                        client.copyToWriter(derived,target,wireMemory,()->!current(token));
                        client.discard(derived.id());pending.remove(derived.id());temporary.remove(derived);
                    }
                }
                final var complete=client.finish(target);pending.put(complete.id(),complete);target=0;
                check(token);editor.requireContent(selected);
                if(mementoMemory==null)mementoMemory=client.reserveMemory(MIB);reedit=selected;
                releaseExtraction(); // Old private Views were synchronously detached before this task.
                review=client.review(complete,token);item=complete;kept=false;
                descriptionMemory=client.reserveMemory(2*MIB);description=client.description(review,descriptionMemory);
                page=0;
                if(!description.records().get(0).isText())picture=picture(description.records().get(0),0,token);
                state=State.POST;
            } catch(Exception|Error failure){failed=failure;throw failure;
            } finally {
                IOException cleanup=null;
                if(target!=0)try{client.discard(target);}catch(IOException failure){cleanup=failure;}
                for(final var value:temporary)try{client.discard(value.id());pending.remove(value.id());}
                catch(IOException failure){if(cleanup==null)cleanup=failure;else cleanup.addSuppressed(failure);}
                if(cleanup!=null){if(failed!=null)failed.addSuppressed(cleanup);else throw cleanup;}
            }
        });
    }
    void previewRaw() {
        if(state!=State.CHOICE || original==null)return;
        start(State.CHOICE,token->{
            invalidate();releaseExtraction();releaseRaw();item=original;kept=!pending.containsKey(item.id());
            review=client.review(item,token);prepareRaw(token);state=State.RAW;
        });
    }
    private void prepareRaw(long token) throws IOException {
        final var memory=client.reserveRendererMemory(Math.addExact(8*MIB,Math.multiplyExact(5,item.length())));
        byte[] bytes=null;RawSavedPage next=null;boolean transferred=false;
        try {
            bytes=client.read(item,memory);
            try{next=RawSavedPage.read(bytes,()->!current(token));}catch(IOException failure){throw new SourceUnavailable(failure);}check(token);
            raw=next;next=null;rawMemory=memory;rawReady=false;rawDisplayRequested=true;transferred=true;
        } finally {
            if(bytes!=null)Arrays.fill(bytes,(byte)0);if(next!=null)next.close();if(!transferred)memory.close();
        }
    }
    private void releaseRaw() throws IOException {
        if(raw!=null){raw.close();raw=null;}
        if(rawMemory!=null){rawMemory.close();rawMemory=null;}rawReady=false;rawDisplayRequested=false;
    }
    private void append(long target,byte[] frame) throws IOException {
        try{for(int at=0;at<frame.length;at+=32768)client.write(target,frame,at,Math.min(32768,frame.length-at));}
        finally{Arrays.fill(frame,(byte)0);}
    }
    void open(OwnedLibraryClient.Item selected) {
        if(state!=State.LIBRARY || selected==null)return;
        ++limitRefreshSequence;
        start(State.LIBRARY,token->{
            try{readFileLimit();}catch(IOException|RuntimeException unavailable){/* Keep liveLimitAvailable false until readable. */}
            clearPending();item=selected;original=selected.kind()==OwnedLibraryClient.Kind.RAW_PAGE?selected:null;kept=true;
            review=client.review(selected,token);
            if(selected.kind()==OwnedLibraryClient.Kind.SELECTED_POST) {
                descriptionMemory=client.reserveMemory(2*MIB);description=client.description(review,descriptionMemory);page=0;
                observeSummary(review.item(),description);reconcileSummaries(items);
                if(!description.records().get(0).isText())picture=picture(description.records().get(0),0,token);
                state=State.POST;
            } else {prepareRaw(token);state=State.RAW;}
        });
    }
    void turn(int ordinal) {
        if(state!=State.POST || description==null || ordinal<0 || ordinal>=description.records().size())return;
        start(State.POST,token->{
            page=ordinal;final var record=description.records().get(ordinal);
            if(!record.isText())picture=picture(record,ordinal,token);state=State.POST;
        });
    }
    private Picture picture(SelectedPostCodec.PreviewRecord record,int ordinal,long token) throws IOException {
        OwnedLibraryClient.Memory memory=null;
        Bitmap bitmap=null;int[] row=null;boolean opened=false,transferred=false;Throwable failed=null;
        try {
            final var shape=client.openPixels(review,ordinal);opened=true;
            if(shape[0]!=record.width() || shape[1]!=record.height())throw new IOException("Final image changed");
            // No UI pixels exist during backend decoding. Reserve their unchanged
            // maximum only after the contained worker retired, before Bitmap/row allocation.
            memory=client.reserveMemory(Math.addExact(8L*record.width()*record.height(),128*1024));
            bitmap=Bitmap.createBitmap(shape[0],shape[1],Bitmap.Config.ARGB_8888);bitmap.setDensity(Bitmap.DENSITY_NONE);row=new int[shape[0]];
            for(int y=0;y<shape[1];y++){check(token);client.row(review,y,row);bitmap.setPixels(row,0,row.length,0,y,row.length,1);}
            client.closePixels(review);opened=false;check(token);
            final var result=new Picture(bitmap,memory);bitmap=null;transferred=true;return result;
        } catch(IOException|RuntimeException|Error failure){failed=failure;throw failure;}
        finally {
            if(row!=null)Arrays.fill(row,0);if(bitmap!=null)bitmap.recycle();
            Exception cleanup=null;
            try{if(opened)client.closePixels(review);}catch(IOException|RuntimeException failure){cleanup=failure;}
            try{if(!transferred && memory!=null)memory.close();}
            catch(IOException|RuntimeException failure){if(cleanup==null)cleanup=failure;else cleanup.addSuppressed(failure);}
            if(cleanup!=null){if(failed!=null)failed.addSuppressed(cleanup);else if(cleanup instanceof IOException io)throw io;else throw (RuntimeException)cleanup;}
        }
    }
    static final class Picture {
        final Bitmap bitmap;final OwnedLibraryClient.Memory memory;
        Picture(Bitmap bitmap,OwnedLibraryClient.Memory memory){this.bitmap=bitmap;this.memory=memory;}
        void close() throws IOException {bitmap.recycle();memory.close();}
    }
    private void retirePicture() throws IOException {if(picture!=null){picture.close();picture=null;}}
    void keep() {
        if(!(state==State.POST || state==State.RAW) || review==null || kept || busy || closing
                || state==State.RAW && !rawReady)return;
        commit=true;
        start(state,false,token->{final long id=client.keep(review);pending.remove(id);kept=true;observeSummary(review.item(),description);refresh();state=item.kind()==OwnedLibraryClient.Kind.SELECTED_POST?State.POST:State.RAW;});
    }
    void delete() {
        if(!(state==State.POST || state==State.RAW || state==State.CHOICE || state==State.SELECT || state==State.OPAQUE))return;
        start(State.LIBRARY,token->{if(item!=null){client.delete(item);pending.remove(item.id());}clearPending();refresh();state=State.LIBRARY;});
    }
    void backToLibrary() {
        if(state==State.LIBRARY)return;
        start(State.LIBRARY,token->{clearPending();refresh();state=State.LIBRARY;});
    }
    void cancel() {
        requireMain();if(liveRunning){liveEnd=LiveEnd.CANCELLED;liveCancel=true;liveCode="";final var original=client;if(original!=null)original.cancelLive();if(livePoll!=null)livePoll.signal();notifyUi();return;}if(!busy || commit)return;cancelled=true;generation++;state=State.CLOSING;notifyUi();
        final var original=provider;if(original!=null)original.cancel();final var c=client;if(c!=null)c.cancelCurrent();
        final var thread=ownerThread;if(thread!=null)thread.interrupt();
    }
    private void invalidate() throws IOException {
        retirePicture();if(review!=null){client.invalidate(review);review=null;}
        description=null;if(descriptionMemory!=null){descriptionMemory.close();descriptionMemory=null;}
    }
    private void releaseExtraction() throws IOException {
        if(draft!=null){draft.close();draft=null;}if(extraction!=null){extraction.close();extraction=null;}
        if(extractionMemory!=null){extractionMemory.close();extractionMemory=null;}
    }
    private void clearPending() throws IOException {
        invalidate();releaseExtraction();releaseRaw();
        for(final var owned:new ArrayList<>(pending.values())){client.discard(owned.id());pending.remove(owned.id());}
        original=null;item=null;reedit=null;textEdits.clear();actualSize=false;
        if(mementoMemory!=null){mementoMemory.close();mementoMemory=null;}
        source="";author="";date="";kept=false;liveFileName="shared-file.bin";localFileId=savedFileId=0;
    }
    void openLive(boolean receive) {
        requireMain();
        if(busy || closing || receive && state!=State.LIBRARY || !receive && !(state==State.POST || state==State.RAW || state==State.OPAQUE) || !receive && state!=State.OPAQUE && review==null)return;
        cleanupOutcome=CleanupOutcome.NONE;
        dismissedWarnings.remove(WarningScope.SEND_SETUP);
        dismissedWarnings.remove(WarningScope.REVIEW_RECEIVE);
        liveCodeDetailsExpanded=false;
        transferSettingsOpen=false;
        liveReturn=state;liveEnd=LiveEnd.NONE;liveOfferDecided=false;liveReceive=receive;liveCode="";liveOffer="";liveProgress=0;liveTotal=receive?0:item.length();
        liveDone=liveAcknowledged=liveRunning=liveConsent=liveServersChanged=false;liveReady=null;liveTor=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(context);notice=Notice.NONE;
        try{liveServers=crypto.crab.app.purl.utils.SharedPreferencesUtils.getSharingServerConfig(context);state=State.LIVE;}
        catch(Exception failure){notice=Notice.STORAGE;}
        notifyUi();
        refreshFileLimit();
    }
    // Compare only. A settings worker can finish after Back. Never replace the reviewed pair.
    private long serverRead;
    void stopServerRead(){requireMain();serverRead++;}
    private boolean unstartedDraft(){
        return !closing && !busy && state==State.LIVE && !liveRunning && !liveDone && liveServers!=null;
    }
    void refreshLiveServerNotice(Runnable display){
        requireMain();
        final long request=++serverRead;
        if(!unstartedDraft())return;
        final var draft=liveServers;
        final var owner=observer;
        final long token=generation;
        try{
            limitIo.execute(()->{
                final boolean changed;
                try{
                    changed=!LiveSetupRoute.sameServers(draft,
                        crypto.crab.app.purl.utils.SharedPreferencesUtils.getSharingServerConfig(context));
                }catch(IOException|RuntimeException unreadable){return;}
                main.post(()->{
                    if(request!=serverRead || generation!=token || owner!=observer || owner.get()==null
                            || !unstartedDraft() || liveServers!=draft || changed==liveServersChanged)return;
                    liveServersChanged=changed;
                    display.run();
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException retired){/* No work on a retired owner. */}
    }

    String shareableSendCode() {
        requireMain();
        final String code=liveCode;
        return state==State.LIVE && liveRunning && !liveReceive && !liveDone && !liveCancel && !closing
                && !liveTransportRetired && !liveSendCodeWithdrawn && liveProgress==0
                && liveAbsoluteDeadline>android.os.SystemClock.elapsedRealtime()
                && (!liveTor || liveReady!=null && liveReady.isCurrent())
                ?code:"";
    }
    private void observeSenderCode(OwnedLibraryClient.LiveFacts facts,long token) {
        if(facts.outcome()!=0 || facts.fenced() || facts.retired() || facts.received()!=0){
            // Sharing authority ends with the terminal observation. Retirement still owns the drain.
            liveSendCodeWithdrawn=true;
            liveCode="";
        }
        if(!facts.code().isEmpty()){
            liveAbsoluteDeadline=facts.deadline();
            if(!liveSendCodeWithdrawn && !liveCancel && !closing)liveCode=facts.code();
            main.post(()->scheduleLiveExpiry(token));
        }
    }
    void decideLive(int decision) {
        requireMain();if(!liveRunning || liveOffer.isEmpty() || liveOfferDecided || (decision!=2 && decision!=3))return;
        if(decision==2 && liveTotal>receiveMaximum()){notice=Notice.LIMIT;notifyUi();return;}
        liveOfferDecided=true;liveOffer="";if(decision==3)liveEnd=LiveEnd.DECLINED;
        liveDecision.set(decision);
        if(livePoll!=null)livePoll.signal();
        notifyUi();
    }
    int nextLiveAction() {
        final int decision=liveDecision.getAndSet(0);
        return liveCancel || closing?5:decision!=0?decision:4;
    }
    void leaveLive() {
        requireMain();if(liveRunning){cancel();return;}
        if(state!=State.LIVE)return;liveCode="";liveOffer="";
        final var destination=liveReturn;
        if(destination==State.LIBRARY && liveDone && liveEnd==LiveEnd.FAILED && hasRetryableCleanup())
            cleanupOutcome=CleanupOutcome.TRANSFER_FAILED;
        if(destination==State.RAW){start(State.RAW,token->{prepareRaw(token);state=State.RAW;});}
        else{state=destination;notifyUi();refreshFileLimit();}
    }
    private boolean hasRetryableCleanup(){
        final var original=client;
        return original!=null && original.isAlive() && status!=null && !status.recoveryBlocked() && status.tombstones()>0;
    }
    void startLive(int reviewedLimitMiB) {
        requireMain();
        if(state!=State.LIVE || busy || closing || liveRunning || liveDone || liveServers==null
                || !liveReceive && item==null)return;
        if(liveReceive && !canReviewReceive())return;
        if(liveTor ? liveReady==null || !liveReady.isCurrent() : !LiveSetupRoute.direct(liveServers).allowsReview())return;
        final long maximum=LiveFilePolicy.configuredBytes(reviewedLimitMiB);
        ++limitRefreshSequence;
        final String code=liveCode;
        final boolean receive=liveReceive,tor=liveTor,fileOnly=liveFileOnly;
        final String offered=liveFileName;
        final var file=!receive && item.kind()==OwnedLibraryClient.Kind.OPAQUE?item:null;
        final long sendLength=receive?0:item.length();
        final var servers=liveServers;final var exact=receive?null:review;
        activeReceiveMaximum=receiveMaximum(maximum,fileOnly);
        liveEnd=LiveEnd.NONE;
        liveSendCodeWithdrawn=false;
        final var poll=new LivePoll(crypto.crab.app.purl.live.OwnedTransferService.MAX_LIVE_CONTROLS);
        livePoll=poll;
        liveRunning=true;liveCancel=liveTransportRetired=false;liveDecision.set(0);cancelled=false;busy=true;notice=Notice.NONE;
        liveDeadline=liveAbsoluteDeadline=receive?android.os.SystemClock.elapsedRealtime()+(fileOnly?crypto.crab.app.purl.live.LiveFilePolicy.MAX_SESSION_MS:300000):0;
        final long token=++generation;notifyUi();
        worker.execute(()->{
            final int persistedLimit;
            try{persistedLimit=readFileLimit();}
            catch(IOException|RuntimeException unavailable){finishLiveAdmissionRefusal(Notice.LIMIT);return;}
            if(liveCancel || closing){finishLiveAdmissionRefusal(Notice.CANCELLED);return;}
            if(receive && android.os.SystemClock.elapsedRealtime()>=liveAbsoluteDeadline){
                liveEnd=LiveEnd.EXPIRED;
                finishLiveAdmissionRefusal(Notice.CANCELLED);return;
            }
            if(!receive && sendLength>LiveFilePolicy.configuredBytes(persistedLimit)){
                fileLimitNoticeMiB=persistedLimit;
                finishLiveAdmissionRefusal(Notice.FILE_LIMIT);return;
            }
            if(persistedLimit!=reviewedLimitMiB){
                finishLiveAdmissionRefusal(Notice.NONE);return;
            }
            // This read is the operation's admission point. Later settings writes cannot change its bounds.
            if(receive)main.post(()->scheduleLiveExpiry(token));
            boolean finished=false,reserved=false;
            try {
                retirePicture();releaseRaw();releaseExtraction();
                final var reservation=client.reserveLive(exact,file,offered,fileOnly,tor,servers,maximum);reserved=true;
                if(tor) {
                    final var ready=new java.util.concurrent.CountDownLatch(1);
                    main.post(()->{try{if(!closing && !liveCancel)liveRoute=crypto.crab.app.purl.live.OwnedReceiveRouteLease.captureLive(context,reservation,liveReady);}
                        catch(Exception rejected){liveEnd=LiveEnd.ROUTE_LOST;liveCancel=true;}finally{ready.countDown();}});
                    if(!ready.await(15,TimeUnit.SECONDS) || liveRoute==null || liveCancel)throw new IOException("Confirmed Tor route unavailable");
                }
                client.bindLive(liveRoute==null?null:liveRoute.liveEndpoint());
                final long setupDeadline=android.os.SystemClock.elapsedRealtime()+30000;
                boolean started=false;
                for(;;) {
                    if(tor && liveReady!=null && !liveReady.isCurrent()){liveEnd=LiveEnd.ROUTE_LOST;liveCancel=true;}
                    poll.charge();
                    final int action=nextLiveAction();
                    final var facts=client.liveControl(action,"");
                    final long previousDeadline=liveDeadline,previousProgress=liveProgress,previousTotal=liveTotal;
                    final String previousOffer=liveOffer,previousCode=liveCode;
                    if(!receive)observeSenderCode(facts,token);
                    if(facts.deadline()>0)liveDeadline=facts.deadline();
                    if(!liveOfferDecided)liveOffer=facts.name();
                    if(receive && !facts.name().isEmpty())liveFileName=crypto.crab.app.purl.live.LiveFilePolicy.offeredName(facts.name());
                    liveProgress=facts.progress();liveTotal=facts.total();
                    if(facts.received()!=0) {
                        finished=liveTransportRetired=true; // Original storage/native/process retirement precedes this reply.
                        if(facts.received()==-2)liveEnd=LiveEnd.REFUSED;
                        liveAcknowledged=!receive && facts.outcome()==1 && !facts.fenced() && !liveCancel && !closing;
                        if(liveAcknowledged)liveEnd=LiveEnd.ACK;
                        else if(liveEnd==LiveEnd.NONE)liveEnd=liveDeadline>0 && android.os.SystemClock.elapsedRealtime()>=liveDeadline?LiveEnd.EXPIRED:LiveEnd.FAILED;
                        if(facts.received()>0) {
                            final var received=client.info(facts.received());pending.put(received.id(),received);
                            if(liveCancel || closing){client.discard(received.id());pending.remove(received.id());liveEnd=LiveEnd.CANCELLED;state=State.LIVE;finished=true;break;}
                            invalidate();item=received;original=received.kind()==OwnedLibraryClient.Kind.RAW_PAGE?received:null;kept=false;reedit=null;
                            if(received.kind()==OwnedLibraryClient.Kind.OPAQUE)state=State.OPAQUE;
                            else {
                                review=client.review(received,token);
                                if(received.kind()==OwnedLibraryClient.Kind.SELECTED_POST){descriptionMemory=client.reserveMemory(2*MIB);description=client.description(review,descriptionMemory);page=0;
                                    if(!description.records().get(0).isText())picture=picture(description.records().get(0),0,token);state=State.POST;}
                                else{prepareRaw(token);state=State.RAW;}
                            }
                        } else {state=State.LIVE;if(liveCancel || closing)notice=Notice.CANCELLED;else if(!liveAcknowledged)notice=Notice.STORAGE;}
                        finished=true;break;
                    }
                    if(facts.fenced())liveCancel=true;
                    final long now=android.os.SystemClock.elapsedRealtime();
                    if(!started && now>=setupDeadline || liveAbsoluteDeadline>0 && now>=liveAbsoluteDeadline){liveEnd=LiveEnd.EXPIRED;liveCancel=true;}
                    if(!started && facts.prepared() && !liveCancel) {
                        poll.charge();
                        final var startedFacts=client.startLive(receive?code:"",receive?liveAbsoluteDeadline:0);
                        if(!receive)observeSenderCode(startedFacts,token);
                        started=true;
                        poll.started(android.os.SystemClock.elapsedRealtime());
                    }
                    final long observed=android.os.SystemClock.elapsedRealtime();
                    final boolean changed=previousDeadline!=liveDeadline || previousProgress!=liveProgress
                            || previousTotal!=liveTotal || !previousOffer.equals(liveOffer) || !previousCode.equals(liveCode);
                    if(poll.render(observed,changed,liveDeadline>0))
                        main.post(()->{if(!closing && token==generation && liveRunning)notifyUi();});
                    poll.await(poll.interval(observed),action,liveDecision,()->liveCancel || closing);
                }
            }catch(Exception rejected){
                notice=liveCancel?Notice.CANCELLED:Notice.STORAGE;state=State.UNAVAILABLE;
                if(!finished && reserved) {
                    client.cancelLive();
                    final long drain=android.os.SystemClock.elapsedRealtime()+LivePoll.DRAIN_MS;
                    try {
                        for(int i=0;i<LivePoll.DRAIN_CALLS && android.os.SystemClock.elapsedRealtime()<drain;i++) {
                            final var facts=client.liveControl(5,"");
                            if(facts.received()!=0){finished=true;state=State.LIVE;break;}
                            Thread.sleep(LivePoll.REGULAR_MS);
                        }
                    }catch(Exception retained){/* Unknown retirement retains ownership below. */}
                }
                if(finished && liveEnd==LiveEnd.NONE)liveEnd=liveCancel?LiveEnd.CANCELLED:LiveEnd.FAILED;
                if(rejected instanceof OwnedLibraryClient.Refused refused && refused.code==OwnedLibraryClient.FORMAT_REFUSED && client.isAlive()) {
                    try{clearPending();state=State.LIVE;liveEnd=LiveEnd.REFUSED;notice=Notice.NONE;finished=true;}
                    catch(Exception retained){notice=Notice.CLEANUP;}
                }
            }
            finally {
                final var route=liveRoute;liveRoute=null;
                if(route!=null){final var detached=new java.util.concurrent.CountDownLatch(1);main.post(()->{try{route.close();}finally{detached.countDown();}});
                    try{if(!detached.await(15,TimeUnit.SECONDS))finished=false;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();finished=false;}}
                if(liveCancel && finished && item!=null && liveReceive && state!=State.LIVE) {
                    try{clearPending();state=State.LIVE;liveEnd=LiveEnd.CANCELLED;}catch(Exception retained){state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
                }
                liveCode="";liveOffer="";liveDeadline=0;liveDone=true;liveRunning=false;
                main.post(()->{if(liveExpiry!=null){main.removeCallbacks(liveExpiry);liveExpiry=null;}});
                try{if(finished)client.finishLive();else{client.cancelLive();client.close();state=State.UNAVAILABLE;notice=Notice.CLEANUP;}}catch(Exception retained){state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
                if(closing){cleanupAndClose();return;}
                try{refresh();}catch(IOException rejected){state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
                finish(state,notice);
            }
        });
    }
    private void finishLiveAdmissionRefusal(Notice refusal) {
        main.post(()->{
            if(closing){worker.execute(this::cleanupAndClose);return;}
            liveRunning=false;
            busy=false;
            liveConsent=false;
            liveDeadline=liveAbsoluteDeadline=0;
            notice=liveCancel?Notice.CANCELLED:refusal;
            notifyUi();
        });
    }
    private void scheduleLiveExpiry(long token) {
        requireMain();if(!liveRunning || closing || token!=generation || liveAbsoluteDeadline<=0)return;
        if(liveExpiry!=null)main.removeCallbacks(liveExpiry);
        liveExpiry=()->{
            if(!liveRunning || liveTransportRetired || closing || token!=generation)return;
            if(android.os.SystemClock.elapsedRealtime()<liveAbsoluteDeadline){scheduleLiveExpiry(token);return;}
            // Expiry revokes transport only. The storage owner arbitrates against actual
            // retirement; a synchronous local-admission reply may still be in flight.
            liveCode="";final var original=client;if(original!=null)original.expireLive();notifyUi();
        };
        main.postDelayed(liveExpiry,Math.max(0,liveAbsoluteDeadline-android.os.SystemClock.elapsedRealtime()));
    }
    void exportOpaque(Uri tree) {
        if(state!=State.OPAQUE || item==null || item.kind()!=OwnedLibraryClient.Kind.OPAQUE || busy || tree==null)return;
        final var exact=item;savedFileId=0;
        start(State.OPAQUE,false,Notice.COPY_CANCELLED,token->{
            final var memory=client.reserveMemory(128*1024);
            try {
                final var operation=new ArchiveTransferWorker.Operation();provider=operation;
                client.copyTo(exact,()->{
                    check(token);operation.check();
                    final var parent=android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,android.provider.DocumentsContract.getTreeDocumentId(tree));
                    final var created=android.provider.DocumentsContract.createDocument(context.getContentResolver(),parent,"application/octet-stream","received-"+java.util.UUID.randomUUID()+".bin");
                    if(created==null)throw new IOException("New document unavailable");check(token);operation.check();
                    // copyTo owns the returned stream, including cancellation immediately after open.
                    return context.getContentResolver().openOutputStream(created,"w");
                },memory,()->!current(token) || operation.isCancelled());
                check(token);savedFileId=exact.id();state=State.OPAQUE;
            }finally{memory.close();}
        });
    }
    void close() {
        requireMain();if(closing)return;closing=true;generation++;observer.clear();
        if(liveRunning){cancel();return;}
        if(busy){final var op=provider;if(op!=null)op.cancel();final var c=client;if(c!=null && !commit)c.cancelCurrent();
            final var thread=ownerThread;if(thread!=null && !commit)thread.interrupt();return;}
        busy=true;worker.execute(this::cleanupAndClose);
    }
    private void cleanupAndClose() {
        try{if(client!=null){clearPending();closeSourceMetadata();client.close();}synchronized(PrivateLibrarySession.class){if(active==this)active=null;}limitIo.shutdown();worker.shutdown();}
        catch(Exception failure){
            state=State.UNAVAILABLE;notice=Notice.CLEANUP;
            if(client!=null)client.close(); // Still unbind the original client so private workers receive owner retirement.
            limitIo.shutdown();
            /* Unproved physical/UI resources retain this owner and all charges. */
        }
    }
}
