package crypto.crab.app.purl.ui.web;

import crypto.crab.app.purl.model.ArchiveAdmissionException;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import crypto.crab.app.purl.live.LiveFilePolicy;
import crypto.crab.app.purl.live.LiveFileSettings;
import crypto.crab.app.purl.model.ArchiveLimits;
import crypto.crab.app.purl.model.ArchiveLimitSettings;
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
    enum LiveOpening { NONE, RECEIVE, SEND }
    enum Notice { NONE, CANCELLED, COPY_CANCELLED, FORMAT, SOURCE, LIMIT, POST_LIMIT, ARCHIVE_LIMIT, ARCHIVE_SIZE, ARCHIVE_TEXT, ARCHIVE_ITEMS, PROVIDER, STORAGE, CAPABILITY, CLEANUP, FILE_LIMIT, LIMITS_CHANGED, ARCHIVE_SETTING, ARCHIVE_CHANGED, LOW_SPACE }
    private static final class SourceUnavailable extends IOException {SourceUnavailable(IOException cause){super("Saved source unavailable",cause);}}
    private static final class ProjectionCleanupFailure extends IOException {ProjectionCleanupFailure(Exception cause){super("Source label memory retirement unproved",cause);}}
    private static final class ProviderUnavailable extends IOException {ProviderUnavailable(Exception cause){super("Saved provider unavailable",cause);}}
    private static final class PackageLimitExceeded extends IOException {PackageLimitExceeded(){super("Selected post exceeds package limit");}}
    private static final class CleanupFailure extends IOException {CleanupFailure(Throwable cause){super("Private cleanup unproved",cause);}}
    static volatile java.util.function.BiConsumer<State,Runnable> finishPostForTests;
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
    volatile boolean rawTor;
    boolean receiveFromHome;
    boolean liveReceive,liveTor,liveRunning,liveDone,liveAcknowledged,liveConsent,liveServersChanged;
    LiveOpening liveOpening=LiveOpening.NONE;
    private long localFileId,savedFileId;
    boolean localFile(){return item!=null && item.kind()==OwnedLibraryClient.Kind.OPAQUE && item.id()==localFileId;}
    boolean opaqueSaved(){return item!=null && item.kind()==OwnedLibraryClient.Kind.OPAQUE && item.id()==savedFileId;}
    boolean liveCodeDetailsExpanded;
    volatile String liveCode="";
    private volatile boolean liveSendCodeWithdrawn;
    volatile String liveOffer="",liveFileName="shared-file.bin";
    boolean liveFileOnly;
    int liveLimitMiB=LiveFilePolicy.RECOMMENDED_MIB;
    boolean liveLimitAvailable=true;
    ArchiveLimits liveArchive=ArchiveLimits.current();
    int archiveNoticeMiB=ArchiveLimits.current().inputBytes / 1048576;

    private ArchiveLimits readArchiveLimit() {
        try { return ArchiveLimitSettings.snapshot(context); }
        catch (IOException | RuntimeException unavailable) { return null; }
    }
    private long activeReceiveMaximum;
    private volatile ArchiveLimits.Transfer activeTransfer;
    long receiveMaximum() {
        if(liveRunning)return activeReceiveMaximum;
        if (!liveFileOnly && liveArchive == null) return 0;
        return (liveFileOnly ? ArchiveLimits.current() : liveArchive)
                .receiveMaximum(LiveFilePolicy.configuredBytes(liveLimitMiB),liveFileOnly);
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
                final var nextArchive=readArchiveLimit();
                final int finalLoaded=loaded;final boolean finalAvailable=available;
                main.post(()->{
                    if(closing || liveRunning || busy || state==State.UNAVAILABLE || request!=limitRefreshSequence)return;
                    final boolean archiveChanged=liveArchive==null ? nextArchive!=null
                            : nextArchive==null || liveArchive.inputBytes!=nextArchive.inputBytes;
                    final boolean fileChanged=finalAvailable!=liveLimitAvailable || finalAvailable && finalLoaded!=liveLimitMiB;
                    final boolean obsoleteLimit=state==State.LIBRARY && !picker && notice==Notice.FILE_LIMIT
                            && finalAvailable && finalLoaded!=fileLimitNoticeMiB;
                    if(archiveChanged || fileChanged || obsoleteLimit){
                        if(obsoleteLimit)notice=Notice.NONE;
                        if((editingReceive() && (fileChanged || !liveFileOnly))
                                || (editingSend() && fileChanged)){
                            receiveRevision++;
                            liveConsent=false;
                            notice=!liveReceive && !finalAvailable ? Notice.NONE : Notice.LIMITS_CHANGED;
                        }
                        liveArchive=nextArchive;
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
        if(editingSend()){
            liveConsent=false;
            receiveRevision++;
        }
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
    volatile long liveTotal,liveDeadline,liveAbsoluteDeadline;
    enum LiveEnd { NONE, ACK, DECLINED, CANCELLED, EXPIRED, ROUTE_LOST, REFUSED, FAILED }
    volatile LiveEnd liveEnd=LiveEnd.NONE;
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
    private OwnedLibraryClient.Review extractionReview;
    private boolean capturedSource;
    private OwnedLibraryClient captureOwner;
    private final Object captureLock=new Object();
    private volatile DirectExtractionDeadline captureDeadline;
    private boolean captureActive,captureReadyPosted,cleanupScheduled;
    boolean captureCapacityLimit;
    ArchiveAdmissionException.Reason captureAdmission;
    boolean captureCleanupUncertain;
    private static ArchiveAdmissionException.Reason admissionFailure(Throwable failure){
        if(failure instanceof ArchiveAdmissionException refusal)return refusal.reason;
        if(failure instanceof OwnedLibraryClient.Refused refusal){
            if(refusal.code==OwnedLibraryClient.SPACE_LIMIT)return ArchiveAdmissionException.Reason.SPACE;
            if(refusal.code==OwnedLibraryClient.ARCHIVE_SETTING)return ArchiveAdmissionException.Reason.SETTING;
            if(refusal.code==OwnedLibraryClient.LIMIT_CHANGED)return ArchiveAdmissionException.Reason.CHANGED;
        }
        return null;
    }
    private static boolean cleanupUncertain(Throwable failure){
        return failure instanceof OwnedLibraryClient.Refused refusal && refusal.code==OwnedLibraryClient.CLEANUP_UNCERTAIN;
    }
    ArchiveDocument.Limit.Kind captureLimit;
    private static ArchiveDocument.Limit.Kind archiveLimit(Throwable failure){
        if(failure instanceof ArchiveDocument.Limit limit)return limit.kind;
        if(failure instanceof ArchiveTransferWorker.LimitExceeded)return ArchiveDocument.Limit.Kind.SIZE;
        if(failure instanceof OwnedLibraryClient.MemoryLimit ||
                failure instanceof OwnedLibraryClient.Refused refused && refused.code==OwnedLibraryClient.ARCHIVE_LIMIT)
            return ArchiveDocument.Limit.Kind.STRUCTURE;
        return null;
    }
    private static boolean capacityLimit(Throwable failure){
        return failure instanceof OwnedLibraryClient.Refused refused && refused.code==OwnedLibraryClient.CAPACITY_LIMIT;
    }

    private boolean originalAlive(){
        final var original=captureOwner;
        return original!=null && client==original && original.isAlive();
    }
    boolean canHandOff(){
        requireMain();
        return active==this && generation==1 && !busy && !closing && !cancelled && capturedSource
                && (captureDeadline==null || !captureDeadline.isStopped())
                && originalAlive() && state==State.SELECT && draft!=null && extraction!=null
                && extractionMemory!=null
                && (ArchiveLimits.current().supportedBytes==ArchiveLimits.CURRENT_BYTES || extractionReview!=null)
                && original!=null && pending.get(original.id())==original
                && status!=null && !status.recoveryBlocked();
    }
    boolean selectionLost(){
        return !busy && !closing && (capturedSource && !originalAlive()
                || (raw!=null || extractionReview!=null) && ArchiveLimits.current().supportedBytes>ArchiveLimits.CURRENT_BYTES
                        && (client==null || !client.isAlive()));
    }
    void fenceLostSelection(){
        requireMain();
        if(selectionLost() && !liveRunning && state!=State.UNAVAILABLE){
            generation++;
            detachRawDrainObserver();
            if(raw!=null){rawReady=false;rawDisplayRequested=false;}
            state=State.UNAVAILABLE;
            liveOpening=LiveOpening.NONE;
            notice=Notice.CLEANUP;
            notifyUi();
        }
    }

    /** The same singleton, serialized worker and binding own capture, selection and later edits. */
    static synchronized PrivateLibrarySession capturePage(Context context, ArchiveHandoff.Capture capture,
                                                         java.util.function.Consumer<PrivateLibrarySession> ready) {
        return capturePage(context,capture,null,ready);
    }
    static synchronized PrivateLibrarySession capturePage(Context context, ArchiveHandoff.Capture capture,
                                                         DirectExtractionDeadline deadline,
                                                         java.util.function.Consumer<PrivateLibrarySession> ready) {
        requireMain();
        if(active!=null)return null;
        final var session=new PrivateLibrarySession(context.getApplicationContext(),capture,deadline,ready);
        active=session;
        return session;
    }

    private PrivateLibrarySession(Context context) {this(context,null,null,null);}
    private PrivateLibrarySession(Context context, ArchiveHandoff.Capture capture,
                                  DirectExtractionDeadline deadline,
                                  java.util.function.Consumer<PrivateLibrarySession> ready) {
        this.context=context;
        worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(34),task->{ // 32 Raw readers, one coalesced drain and one serialized lifecycle command.
            final var t=new Thread(task,"private-library");t.setDaemon(true);ownerThread=t;return t;
        });
        if(capture!=null){
            generation=1; // OwnedLibrary requires a positive review revision, as in start().
            synchronized(captureLock){captureActive=true;captureDeadline=deadline;}
            worker.execute(()->preparePage(capture,deadline,ready));
            return;
        }
        worker.execute(()->{
            try{rawTor=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(context);
                client=new OwnedLibraryClient(context);
                if(ArchiveLimits.current().supportedBytes>ArchiveLimits.CURRENT_BYTES)
                    client.onLoss(()->main.post(this::fenceLostSelection));
                try{readFileLimit();}catch(IOException unavailable){/* Refuse file operations until the setting is readable. */}refresh();finish(0,State.LIBRARY,Notice.NONE,false,null,State.LIBRARY,Notice.CANCELLED);}
            catch(Exception|Error failure){
                Thread.interrupted();
                if(cancelled && !closing && failure instanceof IOException && !(failure instanceof ProjectionCleanupFailure)
                        && client!=null && client.isAlive()) {
                    try{refresh();finish(0,State.LIBRARY,Notice.CANCELLED,true,null,State.LIBRARY,Notice.CANCELLED);return;}catch(Exception retained){/* Original cleanup refusal below. */}
                }
                finish(0,State.UNAVAILABLE,failure instanceof OwnedLibraryClient.CapabilityUnavailable?Notice.CAPABILITY:Notice.CLEANUP,true,null,State.LIBRARY,Notice.CANCELLED);
            }
        });
    }
    private void preparePage(ArchiveHandoff.Capture capture,DirectExtractionDeadline deadline,
                             java.util.function.Consumer<PrivateLibrarySession> ready) {
        long writer=0;
        final long token=generation;
        try {
            rawTor=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(context);
            captureOwner=client=new OwnedLibraryClient(context);
            captureOwner.onLoss(()->main.post(this::fenceLostSelection));
            check(token);
            final var limits = ArchiveLimitSettings.snapshot(context);
            archiveNoticeMiB=limits.inputBytes/1048576;
            final long id = writer = client.begin(OwnedLibraryClient.Kind.RAW_PAGE, limits.inputBytes);
            final var operation = new ArchiveTransferWorker.Operation();
            provider = operation;
            try (final var memory = client.reserveMemory(ArchiveHandoff.WORKSPACE)) {
                check(token);
                var receipt = ArchiveHandoff.transfer(WebViewExportActivity.archiveWorker(), limits, capture, () -> new OutputStream() {
                    @Override public void write(int value) throws IOException { throw new IOException("Expected block"); }
                    @Override public void write(byte[] bytes, int offset, int count) throws IOException {
                        check(token);
                        client.write(id, bytes, offset, count);
                    }
                }, operation);
                check(token);
                original = client.finish(writer);
                pending.put(writer, original);
                writer = 0;
                if (original.kind() != OwnedLibraryClient.Kind.RAW_PAGE)
                    throw new IOException("Private capture identity changed");
                receipt.verify(original.length(), original.digest());
                if (deadline != null && !deadline.markReceiptSealedAndVerified())
                    throw new java.io.InterruptedIOException("Direct archive capture timed out");
            } finally { provider = null; }
            check(token);
            final boolean streamed=limits.supportedBytes>ArchiveLimits.CURRENT_BYTES;
            if(!streamed){
                final var accepted=client.review(original,token);
                client.invalidate(accepted);
                check(token);
            }
            capturedSource=true;
            status=client.refresh();recoveredDecision=client.recoveredDecision();
            prepareSelection(token,null);
            check(token);
            if(!originalAlive())throw new IOException("Private capture owner lost");
            final boolean handoffPending;
            synchronized(captureLock){
                handoffPending=!closing && !cancelled && (deadline==null || !deadline.isStopped());
                if(handoffPending)captureReadyPosted=true;
            }
            if(!handoffPending)throw new java.io.InterruptedIOException("Direct archive extraction stopped");
            main.post(()->{
                busy=false;
                if(closing){scheduleCleanupOnce();return;}
                if(cancelled || (deadline!=null && deadline.isStopped()) || !canHandOff()){close();ready.accept(null);return;}
                ready.accept(this);
            });
        } catch(Exception|OutOfMemoryError failure){
            captureLimit=archiveLimit(failure);
            captureCapacityLimit=capacityLimit(failure);
            captureAdmission=admissionFailure(failure);
            captureCleanupUncertain=cleanupUncertain(failure) || failure instanceof CleanupFailure;
            Thread.interrupted();
            if(writer!=0)try{client.discard(writer);}catch(Exception retained){captureCleanupUncertain=true;failure.addSuppressed(retained);}
            synchronized(captureLock){closing=true;}
            runCleanupOnce();
            captureCleanupUncertain |= notice==Notice.CLEANUP;
            main.post(()->ready.accept(null));
        }
    }
    /** Off-main fail-closed abort when the direct large extraction deadline expires. */
    void expireCapture() {
        final boolean schedule;
        synchronized(captureLock){
            if(closing || !captureActive)return;
            cancelled=true;
            schedule=captureReadyPosted && !cleanupScheduled;
            if(schedule){closing=true;cleanupScheduled=true;}
        }
        final var op=provider;if(op!=null)op.cancel();
        final var c=client;if(c!=null && !commit)c.cancelCurrent();
        final var thread=ownerThread;if(thread!=null && !commit)thread.interrupt();
        if(schedule){
            try{worker.execute(this::cleanupAndClose);}
            catch(java.util.concurrent.RejectedExecutionException ignored){}
        }
    }
    void clearCaptureDeadline() {
        requireMain();
        synchronized(captureLock){
            captureActive=false;
            captureReadyPosted=false;
            captureDeadline=null;
        }
    }

    boolean committing(){return commit;}
    enum WarningScope { LIBRARY, CONTENT, RECEIVED, SEND_SETUP, ACTIVE_TRANSFER, TRANSFER_RESULT, REVIEW_SEND, REVIEW_RECEIVE, OFFER }
    private final java.util.EnumMap<WarningScope,java.util.Set<Integer>> dismissedWarnings=new java.util.EnumMap<>(WarningScope.class);
    private long warningGeneration=Long.MIN_VALUE;
    private long warningSendItem=Long.MIN_VALUE;
    private final java.util.Set<Integer> dismissedSendReviewWarnings=new java.util.HashSet<>();
    boolean offerDetailsOpen;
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
            offerDetailsOpen=false;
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
    // A changed file allowance also invalidates a Send review, including a
    // repair that restores the same number after an unreadable record.
    private long receiveRevision;
    long receiveRevision(){return receiveRevision;}
    ReceiveCode.Status receiveCodeStatus(){return ReceiveCode.check(liveCode);}

    boolean editingReceive(){
        return state==State.LIVE && liveReceive && !busy && !closing && !liveRunning && !liveDone;
    }

    private boolean editingSend(){
        return state==State.LIVE && !liveReceive && !busy && !closing && !liveRunning && !liveDone;
    }

    boolean canReviewSend(){
        return editingSend() && liveLimitAvailable && liveConsent;
    }

    boolean canReviewReceive(){
        return editingReceive() && liveConsent && liveLimitAvailable && (liveFileOnly || liveArchive!=null)
                && receiveCodeStatus()==ReceiveCode.Status.VALID;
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
    void rendererRetirementFailed(){requireMain();generation++;detachRawDrainObserver();liveOpening=LiveOpening.NONE;state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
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
    private boolean current(long token){
        if(closing || cancelled || token!=generation)return false;
        final var deadline=captureDeadline;
        return deadline==null || !deadline.isStopped();
    }
    private void check(long token) throws IOException {if(!current(token))throw new IOException("Private action cancelled");}
    private interface Work {void run(long token) throws Exception;}
    private interface CommitWork {void run(long token,java.util.function.Consumer<State> committed) throws Exception;}
    private void start(State fallback,Work work){start(fallback,true,work);}
    private void start(State fallback,boolean retireImage,Work work) {
        start(fallback,retireImage,Notice.CANCELLED,work);
    }
    private void start(State fallback,boolean retireImage,Notice cancellation,Work work) {
        start(fallback,retireImage,cancellation,(token,committed)->work.run(token));
    }
    private void start(State fallback,boolean retireImage,Notice cancellation,CommitWork work) {
        requireMain();if(busy || closing || state==State.UNAVAILABLE)return;
        detachRawDrainObserver();
        final boolean checking=cleanupOutcome==CleanupOutcome.CHECKING;
        if(!checking)cleanupOutcome=CleanupOutcome.NONE;
        cancelled=false;busy=true;liveOpening=LiveOpening.NONE;notice=Notice.NONE;state=State.WORKING;final long token=++generation;
        // Native Activity synchronously detaches all old private Views before a worker can release them.
        notifyUi();
        if(state==State.UNAVAILABLE){
            if(checking){cleanupOutcome=CleanupOutcome.NONE;cleanupSnapshot=null;}
            busy=false;commit=false;notifyUi();return;
        }
        worker.execute(()->{
            if(current(token))Thread.interrupted();
            State next=fallback;Notice result=Notice.NONE;boolean cleanupFailed=false;
            final State[] committedDestination=new State[1];
            try{
                if(retireImage)retirePicture();
                work.run(token,destination->{
                    if(destination==null || destination==State.OPENING || destination==State.WORKING
                            || destination==State.CLOSING || destination==State.UNAVAILABLE)
                        throw new IllegalArgumentException("Invalid committed destination");
                    committedDestination[0]=destination;
                });
                if(committedDestination[0]!=null)next=committedDestination[0];
                else{check(token);next=state;}
            }
            catch(Exception|Error failure) {
                cleanupFailed=cleanupUncertain(failure) || failure instanceof ProjectionCleanupFailure || failure instanceof CleanupFailure
                        || (failure instanceof PackageLimitExceeded && failure.getSuppressed().length>0);
                final var limit=archiveLimit(failure);
                if(cleanupFailed)result=Notice.CLEANUP;
                else if(admissionFailure(failure)==ArchiveAdmissionException.Reason.SPACE)result=Notice.LOW_SPACE;
                else if(admissionFailure(failure)==ArchiveAdmissionException.Reason.SETTING)result=Notice.ARCHIVE_SETTING;
                else if(admissionFailure(failure)==ArchiveAdmissionException.Reason.CHANGED)result=Notice.ARCHIVE_CHANGED;
                else if(limit==ArchiveDocument.Limit.Kind.SIZE)result=Notice.ARCHIVE_SIZE;
                else if(limit==ArchiveDocument.Limit.Kind.TEXT)result=Notice.ARCHIVE_TEXT;
                else if(limit==ArchiveDocument.Limit.Kind.ITEMS)result=Notice.ARCHIVE_ITEMS;
                else if(limit==ArchiveDocument.Limit.Kind.STRUCTURE)result=Notice.ARCHIVE_LIMIT;
                else if(failure instanceof PackageLimitExceeded)result=Notice.POST_LIMIT;
                else result=capacityLimit(failure)?Notice.LIMIT:Notice.STORAGE;
                if(!cleanupFailed){
                    if(failure instanceof SourceUnavailable)result=Notice.SOURCE;
                    if(failure instanceof FileTooLarge tooLarge){fileLimitNoticeMiB=tooLarge.limitMiB;result=Notice.FILE_LIMIT;}
                    if(failure instanceof OwnedLibraryClient.Refused r && r.code==OwnedLibraryClient.FORMAT_REFUSED)result=Notice.SOURCE;
                    if(failure instanceof ProviderUnavailable)result=Notice.PROVIDER;
                    if(cancelled && committedDestination[0]==null)result=cancellation;
                }
                if(failure instanceof Error || cleanupFailed || client==null || !client.isAlive()
                        || client.status()!=null && client.status().recoveryBlocked())next=State.UNAVAILABLE;
                else if(committedDestination[0]!=null)next=committedDestination[0];
                else if(next==State.SELECT && draft==null && current(token)){
                    // A late Preview or Edit refusal may have released the extraction.
                    // Restore once from the same sealed source. Never replay Preview or enter Raw choice.
                    next=State.UNAVAILABLE;
                    if(reedit!=null && original!=null && mementoMemory!=null && (!capturedSource || originalAlive())){
                        try{
                            prepareSelection(token,reedit);
                            check(token);
                            next=State.SELECT;
                        }catch(Exception|OutOfMemoryError unavailable){result=Notice.CLEANUP;}
                    }
                }
                if(result==Notice.POST_LIMIT && (next!=State.SELECT || draft==null)){
                    next=State.UNAVAILABLE;result=Notice.CLEANUP;
                }
            } finally {
                provider=null;Thread.interrupted();
                if(closing){runCleanupOnce();return;}
                final State committedOnWorker=committedDestination[0];
                boolean cancelledOnWorker=false;
                if(cancelled && !cleanupFailed && committedOnWorker==null) {
                    cancelledOnWorker=true;
                    result=cancellation;
                    try{if(fallback==State.OPAQUE){next=State.OPAQUE;savedFileId=0;}else{clearPending();refresh();next=State.LIBRARY;}}
                    catch(Exception failure){next=State.UNAVAILABLE;result=Notice.CLEANUP;}
                }
                if(capturedSource && next==State.CHOICE){
                    try{clearPending();refresh();next=State.LIBRARY;}
                    catch(Exception failure){next=State.UNAVAILABLE;result=Notice.CLEANUP;}
                }
                if(next==State.UNAVAILABLE)cancelledOnWorker=true;
                finish(token,next,result,cancelledOnWorker,committedOnWorker,fallback,cancellation);
            }
        });
    }
    private void finish(long token,State next,Notice result,boolean cancelledOnWorker,State committedDestination,State fallback,Notice cancellation) {
        final Runnable publish=()->{
            if(closing){commit=false;scheduleCleanupOnce();return;}
            if(!cancelledOnWorker && committedDestination==null && (cancelled || token!=generation)) {
                final long cancelToken=generation;
                state=State.CLOSING;
                try {
                    worker.execute(()->{
                        Thread.interrupted();
                        State cleanNext=fallback;Notice cleanResult=cancellation;
                        try{
                            if(closing){runCleanupOnce();return;}
                            if(fallback==State.OPAQUE){cleanNext=State.OPAQUE;savedFileId=0;}
                            else{clearPending();refresh();cleanNext=State.LIBRARY;}
                        }catch(Exception|Error failure){cleanNext=State.UNAVAILABLE;cleanResult=Notice.CLEANUP;}
                        if(closing){runCleanupOnce();return;}
                        finish(cancelToken,cleanNext,cleanResult,true,null,fallback,cancellation);
                    });
                }catch(java.util.concurrent.RejectedExecutionException rejected){
                    commit=false;state=State.UNAVAILABLE;notice=Notice.CLEANUP;busy=false;notifyUi();
                }
                return;
            }
            commit=false;
            if(committedDestination!=null)cancelled=false;
            if(cleanupOutcome==CleanupOutcome.CHECKING){
                cleanupOutcome=cleanupResult(next,result,status);
                if(cleanupOutcome==CleanupOutcome.REFUSED && result!=Notice.NONE)cleanupRefusal=result;
                cleanupSnapshot=null;
            }
            state=next;notice=result;busy=false;
            if(selectionLost()){state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
            if(importedForSend){importedForSend=false;if(result==Notice.NONE && next==State.OPAQUE && !cancelled){openLive(false);return;}}
            notifyUi();
        };
        final var hook=finishPostForTests;
        if(hook!=null && !cancelledOnWorker)hook.accept(next,()->main.post(publish));
        else main.post(publish);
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
            catch(OwnedLibraryClient.MemoryLimit limit){
                if(!client.isAlive())throw limit;check(token);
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
        if(ArchiveLimits.current().supportedBytes>ArchiveLimits.CURRENT_BYTES){
            final var kind=client.category(exact);check(token);return kind;
        }
        final long charge=Math.addExact(8*MIB,Math.multiplyExact(5,exact.length()));
        if(charge>64*MIB)return null; // Same existing Raw reservation maximum, never raised for a label.
        final OwnedLibraryClient.Memory memory;
        try{memory=client.reserveMemory(charge);}
        catch(OwnedLibraryClient.MemoryLimit limit){if(!client.isAlive())throw limit;check(token);return null;}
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
            final int maximum=ArchiveLimitSettings.snapshot(context).inputBytes;
            archiveNoticeMiB=maximum/1048576;
            final long id=client.begin(OwnedLibraryClient.Kind.RAW_PAGE,maximum);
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
                },maximum);
                check(token);final var saved=client.info(id);pending.put(id,saved);
                final var accepted=client.review(saved,token);client.invalidate(accepted);check(token);
                original=saved;item=null;kept=false;reedit=null;source="";author="";date="";state=State.CHOICE;
            } catch(Exception failure) {
                try{client.discard(id);pending.remove(id);}
                catch(Exception retained){failure.addSuppressed(retained);throw new CleanupFailure(failure);}
                throw failure;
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
        start(retained==null?State.CHOICE:State.SELECT,token->prepareSelection(token,retained));
    }
    private void prepareSelection(long token,SelectedPostDraft.Content retained) throws IOException {
        invalidate();releaseExtraction();releaseRaw();
        for(final var old:new ArrayList<>(pending.values()))if(original==null || old.id()!=original.id()){
            client.discard(old.id());pending.remove(old.id());
        }
        item=null;kept=original!=null && !pending.containsKey(original.id());
        final var limits=ArchiveLimits.current();
        if(limits.supportedBytes==ArchiveLimits.CURRENT_BYTES){
            final var memory=client.reserveMemory(Math.addExact(16*MIB,Math.multiplyExact(4,original.length())));
            byte[] bytes=null;SelectedPostSource.Quarantine next=null;OwnedLibraryClient.Memory held=null;
            try {
                bytes=client.read(original,memory);
                try{next=SelectedPostSource.read(bytes,()->!current(token));}
                catch(ArchiveDocument.Limit limit){throw limit;}
                catch(IOException failure){throw new SourceUnavailable(failure);}
                if(capturedSource && next.format()!=ArchiveDocument.Format.MHT)throw new IOException("Expected WebView MHT");
                final var editor=new SelectedPostDraft(next,()->!current(token));if(retained!=null)editor.restore(retained);
                held=client.reserveMemory(next.retainedByteBudget());check(token);
                extraction=next;next=null;extractionMemory=held;held=null;draft=editor;
                source=editor.source();author=editor.author();date=editor.date();reedit=null;
                textEdits.clear();for(final var record:editor.selections())textEdits.add(record.text());
                if(mementoMemory!=null){mementoMemory.close();mementoMemory=null;}state=State.SELECT;
            } finally {
                if(bytes!=null)Arrays.fill(bytes,(byte)0);if(next!=null)next.close();if(held!=null)held.close();memory.close();
            }
            return;
        }
        final var memory=client.reserveMemory(8*MIB);
        OwnedLibraryClient.Review sourceReview=null;
        byte[] index=null;SelectedPostSource.Quarantine next=null;OwnedLibraryClient.Memory held=null;
        boolean transferred=false;Throwable failed=null;
        try {
            check(token);
            final var opened=client.reviewAndOpenSelection(original,token,()->!current(token));
            sourceReview=opened.review();index=opened.index();
            check(token);
            final var exact=sourceReview;
            try {
                next=SelectedPostSource.restore(index,original.length(),original.digest(),limits.supportedBytes,
                        number->client.resourceFrame(exact,number),client::isAlive,()->!current(token));
            } catch(ArchiveDocument.Limit limit){throw limit;}
            catch(SelectedPostSource.SourceFormatException failure){throw new SourceUnavailable(failure);}
            if(capturedSource && next.format()!=ArchiveDocument.Format.MHT)throw new IOException("Expected WebView MHT");
            final var editor=new SelectedPostDraft(next,()->!current(token));if(retained!=null)editor.restore(retained);
            held=client.reserveMemory(next.retainedByteBudget());check(token);
            extraction=next;next=null;extractionMemory=held;held=null;extractionReview=sourceReview;draft=editor;
            source=editor.source();author=editor.author();date=editor.date();reedit=null;
            textEdits.clear();for(final var record:editor.selections())textEdits.add(record.text());
            if(mementoMemory!=null){mementoMemory.close();mementoMemory=null;}
            transferred=true;state=State.SELECT;
        } catch(IOException|RuntimeException|Error error){
            failed=error;throw error;
        } finally {
            if(index!=null)Arrays.fill(index,(byte)0);
            if(next!=null)next.close();
            IOException cleanup=null;
            if(held!=null && (failed==null || client.isAlive())){
                try{held.close();}
                catch(IOException|RuntimeException e){cleanup=e instanceof IOException io?io:new IOException(e);}
            }
            if(!transferred && sourceReview!=null && client!=null && client.isAlive()){
                try{client.invalidate(sourceReview);}
                catch(IOException|RuntimeException e){if(cleanup==null)cleanup=e instanceof IOException io?io:new IOException(e);else cleanup.addSuppressed(e);}
            }
            if(failed==null || client!=null && client.isAlive()){
                try{memory.close();}
                catch(IOException|RuntimeException e){if(cleanup==null)cleanup=e instanceof IOException io?io:new IOException(e);else cleanup.addSuppressed(e);}
            }
            if(cleanup!=null){if(failed!=null)failed.addSuppressed(cleanup);else throw cleanup;}
        }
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
                byte[] header=SelectedPostCodec.frameHeader(selected.source(),selected.author(),selected.date(),selected.records().size());
                try {
                    long remainingFixed=0;int imageCount=0;
                    for(final var record:selected.records()){
                        if(record.image()){remainingFixed+=16L;imageCount++;}
                        else remainingFixed+=8L+record.text().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                    }
                    if(header.length>SelectedPostCodec.MAX_PACKAGE_BYTES-remainingFixed)throw new PackageLimitExceeded();
                    final long maximum=header.length+remainingFixed+(long)imageCount*SelectedPostCodec.MAX_PNG_BYTES;
                    target=client.begin(OwnedLibraryClient.Kind.SELECTED_POST,Math.min(SelectedPostCodec.MAX_PACKAGE_BYTES,maximum));
                    long written=header.length;
                    append(target,header);header=null;
                    for(int i=0;i<selected.records().size();i++) {
                        check(token);editor.requireContent(selected);final var record=selected.records().get(i);
                        if(!record.image()){
                            final byte[] frame=SelectedPostCodec.frameText(record.text());
                            remainingFixed-=frame.length;
                            if(frame.length>SelectedPostCodec.MAX_PACKAGE_BYTES-written
                                    || remainingFixed>SelectedPostCodec.MAX_PACKAGE_BYTES-written-frame.length){
                                Arrays.fill(frame,(byte)0);throw new PackageLimitExceeded();
                            }
                            append(target,frame);written+=frame.length;
                        } else {
                            final int ordinal=i;
                            final var dimensions=editor.candidates().get(record.sourceOrdinal());
                            final OwnedLibraryClient.Item sourceItem;
                            if(extractionReview!=null){
                                final int sourceLength=editor.sourceLength(selected,ordinal);
                                final long sourceId=client.begin(OwnedLibraryClient.Kind.SOURCE_RASTER,sourceLength);
                                Throwable copyFailed=null;
                                try{
                                    editor.copySource(selected,ordinal,(bytes,offset,count)->{
                                        check(token);editor.requireContent(selected);
                                        client.write(sourceId,bytes,offset,count);
                                    },()->!current(token));
                                    check(token);editor.requireContent(selected);
                                    sourceItem=client.finish(sourceId);
                                    pending.put(sourceItem.id(),sourceItem);temporary.add(sourceItem);
                                }catch(Exception|Error failure){
                                    copyFailed=failure;
                                    if(client.isAlive())try{client.discard(sourceId);}catch(Exception retained){failure.addSuppressed(retained);}
                                    throw failure;
                                }finally{
                                    if(copyFailed==null || client.isAlive()){
                                        try{client.drainRaw(extractionReview);}
                                        catch(IOException|RuntimeException drainFailure){
                                            if(copyFailed!=null)copyFailed.addSuppressed(drainFailure);
                                            else throw drainFailure;
                                        }
                                    }
                                }
                            }else{
                                try(final var sourceMemory=client.reserveMemory(4*MIB+128*1024)) {
                                    sourceItem=editor.withSource(selected,ordinal,(mime,width,height,borrowed)->{
                                        final var stored=client.store(OwnedLibraryClient.Kind.SOURCE_RASTER,borrowed);
                                        pending.put(stored.id(),stored);temporary.add(stored);return stored;
                                    });
                                } // Exact source storage completed; withSource scrubbed the borrowed main copy.
                            }
                            check(token);editor.requireContent(selected);
                            final var derived=client.derive(sourceItem,dimensions.mime(),dimensions.width(),dimensions.height());
                            pending.put(derived.id(),derived);temporary.add(derived);
                            client.discard(sourceItem.id());pending.remove(sourceItem.id());temporary.remove(sourceItem);
                            final long pngLength=derived.length();
                            final long recordBytes=16L+pngLength;
                            remainingFixed-=16L;
                            if(pngLength<1 || pngLength>SelectedPostCodec.MAX_PNG_BYTES
                                    || recordBytes>SelectedPostCodec.MAX_PACKAGE_BYTES-written
                                    || remainingFixed>SelectedPostCodec.MAX_PACKAGE_BYTES-written-recordBytes)
                                throw new PackageLimitExceeded();
                            append(target,SelectedPostCodec.framePng(dimensions.width(),dimensions.height(),pngLength));
                            client.copyToWriter(derived,target,wireMemory,()->!current(token));
                            written+=recordBytes;
                            client.discard(derived.id());pending.remove(derived.id());temporary.remove(derived);
                        }
                    }
                } finally { if(header!=null)Arrays.fill(header,(byte)0); }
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
                Exception cleanup=null;
                if(target!=0)try{client.discard(target);}catch(IOException|RuntimeException failure){cleanup=failure;}
                for(final var value:temporary)try{client.discard(value.id());pending.remove(value.id());}
                catch(IOException|RuntimeException failure){if(cleanup==null)cleanup=failure;else cleanup.addSuppressed(failure);}
                if(cleanup!=null){
                    final var unproved=new CleanupFailure(cleanup);
                    if(failed!=null)unproved.addSuppressed(failed);
                    throw unproved;
                }
            }
        });
    }
    void previewRaw() {
        if(capturedSource || state!=State.CHOICE || original==null)return;
        start(State.CHOICE,token->{
            invalidate();releaseExtraction();releaseRaw();item=original;kept=!pending.containsKey(item.id());
            review=client.review(item,token);prepareRaw(token);state=State.RAW;
        });
    }
    private void prepareRaw(long token) throws IOException {
        if(raw!=null || rawMemory!=null)throw new IOException("Previous raw page still owned");
        final boolean streamed=ArchiveLimits.current().supportedBytes>ArchiveLimits.CURRENT_BYTES;
        final var memory=client.reserveRendererMemory(streamed?24*MIB:Math.addExact(8*MIB,Math.multiplyExact(5,item.length())));
        byte[] bytes=null;RawSavedPage next=null;boolean transferred=false;
        try {
            if(streamed){
                final var exact=review;
                bytes=client.openRaw(exact,()->!current(token));
                next=RawSavedPage.restore(bytes,item,worker,number->client.resourceFrame(exact,number),client::isAlive,()->!current(token));
            }else{
                bytes=client.read(item,memory);
                try{next=RawSavedPage.read(bytes,()->!current(token));}catch(IOException failure){throw new SourceUnavailable(failure);}
            }
            check(token);
            raw=next;next=null;rawMemory=memory;rawReady=false;rawDisplayRequested=true;transferred=true;
        } finally {
            if(bytes!=null)Arrays.fill(bytes,(byte)0);
            if(next!=null)next.close();
            if(!transferred){
                if(streamed && bytes!=null)client.closeRaw(review);
                memory.close();
            }
        }
    }
    private final Object rawDrainLock=new Object();
    private RawDrain rawDrain;
    private static final class DrainObserver {
        final long token;
        final RawSavedPage page;
        final OwnedLibraryClient.Review exact;
        final OwnedLibraryClient client;
        final long epoch;
        java.util.function.Consumer<Boolean> done;
        DrainObserver(long token,RawSavedPage page,OwnedLibraryClient.Review exact,
                      OwnedLibraryClient client,long epoch,java.util.function.Consumer<Boolean> done){
            this.token=token;this.page=page;this.exact=exact;this.client=client;this.epoch=epoch;this.done=done;
        }
    }
    private final class RawDrain implements Runnable {
        private static final int QUEUED=0,RUNNING=1,DONE=2;
        final RawSavedPage page;
        final OwnedLibraryClient.Review exact;
        final OwnedLibraryClient original;
        int phase=QUEUED;
        long epoch;
        boolean succeeded;
        DrainObserver observer;
        RawDrain(RawSavedPage page,OwnedLibraryClient.Review exact,OwnedLibraryClient original,
                 long epoch,DrainObserver observer){
            this.page=page;this.exact=exact;this.original=original;this.epoch=epoch;this.observer=observer;
        }
        boolean sameTarget(RawSavedPage page,OwnedLibraryClient.Review exact,OwnedLibraryClient original){
            return this.page==page && this.exact==exact && this.original==original;
        }
        @Override public void run(){
            synchronized(rawDrainLock){phase=RUNNING;}
            boolean ok=false;
            try{
                if(!closing && original.isAlive()){
                    original.drainRaw(exact);
                    ok=true;
                }
            }catch(IOException|RuntimeException failure){
                ok=false;
            }finally{
                synchronized(rawDrainLock){
                    succeeded=ok;
                    phase=DONE;
                }
                main.post(this::deliver);
            }
        }
        private void deliver(){
            final DrainObserver target;
            final boolean ok;
            synchronized(rawDrainLock){
                if(rawDrain==this)rawDrain=null;
                target=observer;
                observer=null;
                ok=succeeded;
            }
            if(target==null || target.done==null)return;
            final var callback=target.done;
            target.done=null;
            callback.accept(ok && current(target.token) && target.client.isAlive()
                    && review==target.exact && raw==target.page
                    && !target.page.hasRenderer() && target.page.retirementEpoch()==target.epoch
                    && !busy && state==State.RAW);
        }
    }
    private void detachRawDrainObserver(){
        synchronized(rawDrainLock){
            if(rawDrain!=null && rawDrain.observer!=null){
                rawDrain.observer.done=null;
                rawDrain.observer=null;
            }
        }
    }
    /** The caller already destroyed the renderer and revoked every stream.
     * Coalesce at most one physical drain per exact page/decision behind any executing
     * frame (cancel(false) is no retirement receipt). Cancelling detaches the observer
     * immediately without discarding physical closure. Only the main owner may consume completion. */
    Runnable drainForChild(RawSavedPage page,java.util.function.Consumer<Boolean> done){
        requireMain();
        if(raw!=page || page.hasRenderer() || review==null || client==null || !client.isAlive()
                || state!=State.RAW || busy || closing){
            done.accept(false);return ()->{};
        }
        if(ArchiveLimits.current().supportedBytes==ArchiveLimits.CURRENT_BYTES){done.accept(true);return ()->{};}
        final var exact=review;
        final var original=client;
        final long token=generation;
        final long epoch=page.retirementEpoch();
        final var nextObserver=new DrainObserver(token,page,exact,original,epoch,done);
        final RawDrain owner;
        boolean enqueue=false;
        synchronized(rawDrainLock){
            final var existing=rawDrain;
            if(existing!=null && existing.sameTarget(page,exact,original)
                    && (existing.phase==RawDrain.QUEUED
                    || existing.epoch==epoch && (existing.phase==RawDrain.RUNNING || existing.succeeded))){
                if(existing.phase==RawDrain.QUEUED)existing.epoch=epoch;
                if(existing.observer!=null)existing.observer.done=null;
                existing.observer=nextObserver;
                owner=existing;
            }else{
                if(existing!=null && existing.observer!=null){
                    existing.observer.done=null;
                    existing.observer=null;
                }
                owner=new RawDrain(page,exact,original,epoch,nextObserver);
                rawDrain=owner;
                enqueue=true;
            }
        }
        if(enqueue){
            try{worker.execute(owner);}
            catch(java.util.concurrent.RejectedExecutionException full){
                synchronized(rawDrainLock){
                    if(rawDrain==owner)rawDrain=null;
                    if(owner.observer==nextObserver)owner.observer=null;
                    nextObserver.done=null;
                }
                done.accept(false);return ()->{};
            }
        }
        return ()->{
            requireMain();
            synchronized(rawDrainLock){
                nextObserver.done=null;
                if(owner.observer==nextObserver)owner.observer=null;
            }
        };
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
        start(State.LIBRARY,true,Notice.CANCELLED,(token,committed)->{
            if(item!=null){client.delete(item);pending.remove(item.id());committed.accept(State.LIBRARY);}
            clearPending();
            committed.accept(State.LIBRARY);
            Thread.interrupted();
            refresh();
        });
    }
    void backToLibrary() {
        if(state==State.LIBRARY)return;
        start(State.LIBRARY,token->{clearPending();refresh();state=State.LIBRARY;});
    }
    void cancel() {
        requireMain();if(liveRunning){liveEnd=LiveEnd.CANCELLED;liveCancel=true;liveCode="";final var original=client;if(original!=null)original.cancelLive();if(livePoll!=null)livePoll.signal();notifyUi();return;}if(!busy || commit || cancelled)return;cancelled=true;generation++;state=State.CLOSING;notifyUi();
        final var original=provider;if(original!=null)original.cancel();final var c=client;if(c!=null)c.cancelCurrent();
        final var thread=ownerThread;if(thread!=null)thread.interrupt();
    }
    private void invalidate() throws IOException {
        retirePicture();if(review!=null){client.invalidate(review);review=null;}
        description=null;if(descriptionMemory!=null){descriptionMemory.close();descriptionMemory=null;}
    }
    private void releaseExtraction() throws IOException {
        if(draft!=null){draft.close();draft=null;}if(extraction!=null){extraction.close();extraction=null;}
        IOException cleanup=null;
        if(extractionMemory!=null){
            try{extractionMemory.close();}catch(IOException failure){cleanup=failure;}
            finally{extractionMemory=null;}
        }
        if(extractionReview!=null){
            final var old=extractionReview;extractionReview=null;
            try{if(client!=null)client.invalidate(old);}
            catch(IOException failure){if(cleanup==null)cleanup=failure;else cleanup.addSuppressed(failure);}
        }
        if(cleanup!=null)throw cleanup;
    }
    private void clearPending() throws IOException {
        invalidate();releaseExtraction();releaseRaw();
        for(final var owned:new ArrayList<>(pending.values())){client.discard(owned.id());pending.remove(owned.id());}
        capturedSource=false;original=null;item=null;reedit=null;textEdits.clear();actualSize=false;
        if(mementoMemory!=null){mementoMemory.close();mementoMemory=null;}
        source="";author="";date="";kept=false;liveFileName="shared-file.bin";localFileId=savedFileId=0;
    }
    void openLive(boolean receive) {
        requireMain();
        if(busy || closing || receive && state!=State.LIBRARY
                || !receive && !(state==State.POST || state==State.RAW || state==State.OPAQUE)
                || !receive && state!=State.OPAQUE && review==null
                || !receive && item==null)return;
        final State previous=state;
        final OwnedLibraryClient.Item expectedItem=receive?null:item;
        final OwnedLibraryClient.Review expectedReview=!receive && previous!=State.OPAQUE?review:null;
        detachRawDrainObserver();
        cleanupOutcome=CleanupOutcome.NONE;
        cancelled=false;busy=true;notice=Notice.NONE;liveServers=null;liveOpening=receive?LiveOpening.RECEIVE:LiveOpening.SEND;state=State.WORKING;
        final long token=++generation;
        ++serverRead;
        ++limitRefreshSequence;
        notifyUi();
        if(state==State.UNAVAILABLE){
            liveOpening=LiveOpening.NONE;busy=false;notifyUi();return;
        }
        try {
            worker.execute(()->{
                if(current(token))Thread.interrupted();
                crypto.crab.app.purl.utils.SharingServerConfig servers=null;
                boolean tor=false,loaded=false,limitAvailable=false,fatal=false;
                int loadedLimit=LiveFilePolicy.RECOMMENDED_MIB;
                ArchiveLimits loadedArchive=null;
                try {
                    if(current(token)) {
                        servers=crypto.crab.app.purl.utils.SharedPreferencesUtils.getSharingServerConfig(context);
                        tor=crypto.crab.app.purl.utils.SharedPreferencesUtils.isAppUseTor(context);
                        loaded=true;
                        if(current(token)) {
                            try {
                                loadedArchive=readArchiveLimit();
                                loadedLimit=LiveFileSettings.read(context);
                                limitAvailable=true;
                            } catch(IOException|RuntimeException unreadable) {
                                limitAvailable=false;
                            }
                        }
                    }
                } catch(Exception failure) {
                    loaded=false;
                } catch(Error error) {
                    fatal=true;
                } finally {
                    Thread.interrupted();
                    if(closing){runCleanupOnce();return;}
                    final var finalServers=servers;
                    final boolean finalTor=tor,finalLoaded=loaded,finalLimitAvailable=limitAvailable,finalFatal=fatal;
                    final int finalLimit=loadedLimit;
                    final var finalArchive=loadedArchive;
                    main.post(()->finishOpenLive(token,previous,receive,expectedItem,expectedReview,
                            finalLoaded,finalFatal,finalServers,finalTor,finalLimit,finalLimitAvailable,finalArchive));
                }
            });
        } catch(java.util.concurrent.RejectedExecutionException rejected) {
            liveOpening=LiveOpening.NONE;state=State.UNAVAILABLE;notice=Notice.CLEANUP;busy=false;notifyUi();
        }
    }
    private void finishOpenLive(long token,State previous,boolean receive,
                                OwnedLibraryClient.Item expectedItem,
                                OwnedLibraryClient.Review expectedReview,
                                boolean loaded,boolean fatal,
                                crypto.crab.app.purl.utils.SharingServerConfig servers,
                                boolean tor,int loadedLimit,boolean limitAvailable,ArchiveLimits loadedArchive) {
        if(closing){liveOpening=LiveOpening.NONE;scheduleCleanupOnce();return;}
        final boolean stale=cancelled || token!=generation;
        cancelled=false;busy=false;liveOpening=LiveOpening.NONE;
        if(fatal || selectionLost()
                || !receive && (item!=expectedItem || expectedReview!=null && review!=expectedReview)) {
            state=State.UNAVAILABLE;notice=Notice.CLEANUP;notifyUi();return;
        }
        if(stale || !loaded || servers==null) {
            liveServers=null;
            restoreAfterOpenLive(previous,stale?Notice.CANCELLED:Notice.STORAGE);
            return;
        }
        dismissedWarnings.remove(WarningScope.SEND_SETUP);
        dismissedWarnings.remove(WarningScope.REVIEW_RECEIVE);
        liveCodeDetailsExpanded=false;
        transferSettingsOpen=false;
        liveReturn=previous;liveEnd=LiveEnd.NONE;liveOfferDecided=false;liveReceive=receive;liveCode="";liveOffer="";
        liveProgress=0;liveTotal=receive?0:expectedItem.length();
        liveDone=liveAcknowledged=liveRunning=liveConsent=liveServersChanged=false;liveReady=null;
        liveTor=tor;liveServers=servers;
        if(limitAvailable)liveLimitMiB=loadedLimit;
        liveLimitAvailable=limitAvailable;
        liveArchive=loadedArchive;
        ++serverRead;
        ++limitRefreshSequence;
        notice=Notice.NONE;
        state=State.LIVE;
        notifyUi();
    }
    private void restoreAfterOpenLive(State previous,Notice result) {
        if(previous==State.RAW) {
            if(raw==null || rawMemory==null || raw.hasRenderer() || client==null || !client.isAlive()
                    || review==null || item==null || review.item().id()!=item.id()) {
                rendererRetirementFailed();notifyUi();return;
            }
            generation++;rawReady=false;rawDisplayRequested=true;
        }
        state=previous;notice=result;notifyUi();refreshFileLimit();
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
        final var transfer=activeTransfer;
        final boolean allowed=transfer!=null?transfer.acceptsOffer(liveTotal):liveTotal>=0 && liveTotal<=receiveMaximum();
        if(decision==2 && !allowed){notice=Notice.LIMIT;notifyUi();return;}
        if(decision==2)liveDeadline=liveAbsoluteDeadline;
        if(decision==3)liveEnd=LiveEnd.DECLINED;
        liveOffer="";
        liveOfferDecided=true;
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
        if(state!=State.LIVE || liveReturn==State.RAW && (busy || closing))return;liveCode="";liveOffer="";
        final var destination=liveReturn;
        if(destination==State.LIBRARY && liveDone && liveEnd==LiveEnd.FAILED && hasRetryableCleanup())
            cleanupOutcome=CleanupOutcome.TRANSFER_FAILED;
        if(destination==State.RAW && (raw!=null || rawMemory!=null)){
            // Setup detached the renderer but retained the exact page and its charge.
            // Rebind only after destroy and stream closure. A started transfer releases both.
            if(raw==null || rawMemory==null || raw.hasRenderer() || client==null || !client.isAlive()
                    || review==null || item==null || review.item().id()!=item.id()){
                rendererRetirementFailed();notifyUi();return;
            }
            generation++;notice=Notice.NONE;rawReady=false;rawDisplayRequested=true;
            state=State.RAW;notifyUi();refreshFileLimit();
        }
        else if(destination==State.RAW){start(State.RAW,token->{prepareRaw(token);state=State.RAW;});}
        else{state=destination;notifyUi();refreshFileLimit();}
    }
    private boolean hasRetryableCleanup(){
        final var original=client;
        return original!=null && original.isAlive() && status!=null && !status.recoveryBlocked() && status.tombstones()>0;
    }
    void startLive(int reviewedLimitMiB) {
        requireMain();
        if(state!=State.LIVE || busy || closing || liveRunning || liveDone || liveServers==null
                || reviewedLimitMiB<1 || reviewedLimitMiB>LiveFilePolicy.MAX_MIB
                || !liveReceive && (item==null || item.kind()!=OwnedLibraryClient.Kind.OPAQUE && review==null))return;
        if(reviewedLimitMiB!=liveLimitMiB || !(liveReceive?canReviewReceive():canReviewSend()))return;
        if(liveTor ? liveReady==null || !liveReady.isCurrent() : !LiveSetupRoute.direct(liveServers).allowsReview())return;
        detachRawDrainObserver();
        final boolean receive=liveReceive,tor=liveTor,fileOnly=receive && liveFileOnly;
        final var frozen = (receive && !fileOnly ? liveArchive : ArchiveLimits.current())
                .transfer(reviewedLimitMiB, fileOnly);
        ++limitRefreshSequence;
        final String code=liveCode;
        final String offered=liveFileName;
        final var sendKind=receive?null:item.kind();
        final var file=!receive && sendKind==OwnedLibraryClient.Kind.OPAQUE?item:null;
        final long sendLength=receive?0:item.length();
        final var servers=liveServers;final var exact=!receive && file==null?review:null;
        activeTransfer=frozen;
        activeReceiveMaximum=frozen.receiveBytes;
        liveEnd=LiveEnd.NONE;
        liveSendCodeWithdrawn=false;
        final var poll=new LivePoll(crypto.crab.app.purl.live.OwnedTransferService.MAX_LIVE_CONTROLS);
        livePoll=poll;
        liveRunning=true;liveCancel=liveTransportRetired=false;liveDecision.set(0);cancelled=false;busy=true;notice=Notice.NONE;
        liveDeadline=liveAbsoluteDeadline=receive?android.os.SystemClock.elapsedRealtime()+frozen.receiveMillis:0;
        final long token=++generation;notifyUi();
        worker.execute(()->{
            final int persistedLimit;
            try{persistedLimit=LiveFileSettings.read(context);}
            catch(IOException|RuntimeException unavailable){
                finishLimitRefusal(0,readArchiveLimit());return;
            }
            if(liveCancel || closing){finishLiveAdmissionRefusal(Notice.CANCELLED);return;}
            if(receive && android.os.SystemClock.elapsedRealtime()>=liveAbsoluteDeadline){
                liveEnd=LiveEnd.EXPIRED;
                finishLiveAdmissionRefusal(Notice.CANCELLED);return;
            }
            if(tor && (liveReady==null || !liveReady.isCurrent())){
                liveEnd=LiveEnd.ROUTE_LOST;
                finishLiveAdmissionRefusal(Notice.NONE);return;
            }
            final var persistedArchive=receive && !fileOnly ? readArchiveLimit() : ArchiveLimits.current();
            if(!receive){
                if(sendLength>LiveFilePolicy.configuredBytes(persistedLimit)){
                    fileLimitNoticeMiB=persistedLimit;
                    finishLiveAdmissionRefusal(Notice.FILE_LIMIT,persistedLimit,readArchiveLimit());return;
                }
                if(!frozen.matchesSendStart(persistedLimit, persistedArchive)){
                    finishLimitRefusal(persistedLimit,readArchiveLimit());return;
                }
                if(file!=null){
                    if(!frozen.opaque(sendLength)){
                        fileLimitNoticeMiB=persistedLimit;
                        finishLiveAdmissionRefusal(Notice.FILE_LIMIT);return;
                    }
                }else{
                    final boolean selectedPost=sendKind==OwnedLibraryClient.Kind.SELECTED_POST;
                    if(!frozen.reviewed(sendLength, selectedPost)){
                        finishLiveAdmissionRefusal(selectedPost?Notice.POST_LIMIT:Notice.ARCHIVE_SIZE);return;
                    }
                }
            }else if(!frozen.matchesStart(persistedLimit, persistedArchive)){
                finishLimitRefusal(persistedLimit,fileOnly?readArchiveLimit():persistedArchive);return;
            }
            // Storage independently checks preview capacity before reserving the original operation.
            if(receive)main.post(()->scheduleLiveExpiry(token));
            boolean finished=false,reserved=false,policyRefused=false;
            try {
                retirePicture();
                if(raw!=null && ArchiveLimits.current().supportedBytes>ArchiveLimits.CURRENT_BYTES)client.closeRaw(review);
                releaseRaw();releaseExtraction();
                final var reservation=client.reserveLive(exact,file,offered,tor,servers,frozen);reserved=true;
                if(tor) {
                    final var ready=new java.util.concurrent.CountDownLatch(1);
                    main.post(()->{try{if(!closing && !liveCancel)liveRoute=crypto.crab.app.purl.live.OwnedReceiveRouteLease.captureLive(context,reservation,liveReady);}
                        catch(Exception rejected){liveEnd=LiveEnd.ROUTE_LOST;liveCancel=true;}finally{ready.countDown();}});
                    if(!ready.await(15,TimeUnit.SECONDS) || liveRoute==null || liveCancel)throw new IOException("Confirmed Tor route unavailable");
                }
                client.bindLive(liveRoute==null?null:liveRoute.liveEndpoint());
                final long setupDeadline=android.os.SystemClock.elapsedRealtime()+30000;
                boolean started=false,offerAccepted=false;
                for(;;) {
                    if(tor && liveReady!=null && !liveReady.isCurrent()){liveEnd=LiveEnd.ROUTE_LOST;liveCancel=true;}
                    poll.charge();
                    final int action=nextLiveAction();
                    if(receive && action==2){offerAccepted=true;liveDeadline=liveAbsoluteDeadline;}
                    final var facts=client.liveControl(action,"");
                    final long previousDeadline=liveDeadline,previousProgress=liveProgress,previousTotal=liveTotal;
                    final String previousOffer=liveOffer,previousCode=liveCode;
                    if(!receive)observeSenderCode(facts,token);
                    final boolean decisionPending=receive && (offerAccepted || liveOfferDecided || liveDecision.get()!=0);
                    if(offerAccepted)liveDeadline=liveAbsoluteDeadline;
                    else if(facts.deadline()>0 && !decisionPending)liveDeadline=facts.deadline();
                    if(receive && !facts.name().isEmpty())liveFileName=crypto.crab.app.purl.live.LiveFilePolicy.offeredName(facts.name());
                    liveProgress=facts.progress();liveTotal=facts.total();
                    if(offerAccepted)liveOffer="";
                    else if(!decisionPending)liveOffer=facts.name();
                    if(facts.received()!=0) {
                        finished=liveTransportRetired=true; // Original storage/native/process retirement precedes this reply.
                        if(facts.received()==-2)liveEnd=LiveEnd.REFUSED;
                        liveAcknowledged=!receive && facts.outcome()==1 && !facts.fenced() && !liveCancel && !closing;
                        if(liveAcknowledged)liveEnd=LiveEnd.ACK;
                        else if(tor && liveReady!=null && !liveReady.isCurrent() && liveEnd==LiveEnd.NONE)liveEnd=LiveEnd.ROUTE_LOST;
                        else if(liveEnd==LiveEnd.NONE) {
                            final long effectiveDeadline=receive && !offerAccepted && facts.deadline()>0?facts.deadline():liveDeadline;
                            liveEnd=effectiveDeadline>0 && android.os.SystemClock.elapsedRealtime()>=effectiveDeadline?LiveEnd.EXPIRED:LiveEnd.FAILED;
                        }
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
                // These specific policy replies precede the live-owner claim. All other
                // failures retain the original retirement path, even without a receipt.
                if(receive && !reserved && rejected instanceof OwnedLibraryClient.Refused policy
                        && (policy.code==OwnedLibraryClient.LIMIT_CHANGED || policy.code==OwnedLibraryClient.ARCHIVE_SETTING)
                        && client.isAlive() && !client.status().recoveryBlocked()){
                    policyRefused=true;
                }else{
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
                    if(rejected instanceof OwnedLibraryClient.Refused refused && (refused.code==OwnedLibraryClient.FORMAT_REFUSED || refused.code==OwnedLibraryClient.ARCHIVE_LIMIT) && client.isAlive()) {
                        try{clearPending();state=State.LIVE;liveEnd=LiveEnd.REFUSED;notice=Notice.NONE;finished=true;}
                        catch(Exception retained){notice=Notice.CLEANUP;}
                    }
                }
            }
            finally {
                if(policyRefused){
                    int latest;
                    try{latest=LiveFileSettings.read(context);}catch(IOException|RuntimeException unreadable){latest=0;}
                    finishLimitRefusal(latest,readArchiveLimit());
                    return;
                }
                final var route=liveRoute;liveRoute=null;
                if(route!=null){final var detached=new java.util.concurrent.CountDownLatch(1);main.post(()->{try{route.close();}finally{detached.countDown();}});
                    try{if(!detached.await(15,TimeUnit.SECONDS))finished=false;}catch(InterruptedException interrupted){Thread.currentThread().interrupt();finished=false;}}
                if(liveCancel && finished && (item!=null || !pending.isEmpty()) && liveReceive && state!=State.LIVE && client!=null && client.isAlive()) {
                    try{clearPending();state=State.LIVE;liveEnd=LiveEnd.CANCELLED;}catch(Exception retained){state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
                }
                liveCode="";liveOffer="";liveDeadline=0;liveDone=true;liveRunning=false;activeTransfer=null;
                main.post(()->{if(liveExpiry!=null){main.removeCallbacks(liveExpiry);liveExpiry=null;}});
                try{if(finished)client.finishLive();else{client.cancelLive();client.close();state=State.UNAVAILABLE;notice=Notice.CLEANUP;}}catch(Exception retained){state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
                if(closing){runCleanupOnce();return;}
                try{refresh();}catch(IOException rejected){state=State.UNAVAILABLE;notice=Notice.CLEANUP;}
                finish(token,state,notice,true,null,State.LIVE,Notice.CANCELLED);
            }
        });
    }
    private void finishLiveAdmissionRefusal(Notice refusal) {
        finishLiveAdmissionRefusal(refusal,null,null);
    }
    private void finishLimitRefusal(int file,ArchiveLimits archive) {
        finishLiveAdmissionRefusal(!liveReceive && file==0 ? Notice.NONE : Notice.LIMITS_CHANGED,file,archive);
    }
    private void finishLiveAdmissionRefusal(Notice refusal,Integer file,ArchiveLimits archive) {
        main.post(()->{
            if(closing){scheduleCleanupOnce();return;}
            // Publish the exact worker readings before making the form editable again.
            if(file!=null){
                dismissedWarnings.remove(WarningScope.REVIEW_RECEIVE);
                ++limitRefreshSequence;
                ++receiveRevision;
                liveLimitAvailable=file>0;
                if(liveLimitAvailable)liveLimitMiB=file;
                liveArchive=archive;
            }
            if(liveExpiry!=null){main.removeCallbacks(liveExpiry);liveExpiry=null;}
            liveRunning=false;
            activeTransfer=null;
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
        start(State.OPAQUE,false,Notice.COPY_CANCELLED,(token,committed)->{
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
                savedFileId=exact.id();committed.accept(State.OPAQUE);
            }finally{memory.close();}
        });
    }
    void close() {
        requireMain();
        final boolean alreadyClosing;
        synchronized(captureLock){
            alreadyClosing=closing;
            closing=true;
        }
        if(alreadyClosing)return;
        generation++;observer.clear();detachRawDrainObserver();
        if(liveRunning){cancel();return;}
        if(busy){final var op=provider;if(op!=null)op.cancel();final var c=client;if(c!=null && !commit)c.cancelCurrent();
            final var thread=ownerThread;if(thread!=null && !commit)thread.interrupt();return;}
        busy=true;scheduleCleanupOnce();
    }
    private void scheduleCleanupOnce() {
        final boolean schedule;
        synchronized(captureLock){schedule=!cleanupScheduled;cleanupScheduled=true;}
        if(schedule){
            try{worker.execute(this::cleanupAndClose);}
            catch(java.util.concurrent.RejectedExecutionException ignored){}
        }
    }
    private void runCleanupOnce() {
        final boolean run;
        synchronized(captureLock){run=!cleanupScheduled;cleanupScheduled=true;}
        if(run)cleanupAndClose();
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
