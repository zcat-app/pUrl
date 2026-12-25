package crypto.crab.app.purl.ui.web;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.PersistableBundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import crypto.crab.app.purl.live.LiveFilePolicy;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.constraintlayout.widget.ConstraintLayout;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.ui.DisabledActionStyle;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerSaveGate;
import crypto.crab.app.purl.utils.DestinationLabels;
import crypto.crab.app.purl.utils.DisplayBreaks;
import crypto.crab.app.purl.ui.web.LibraryViews.TransferStatus;
import crypto.crab.app.purl.ui.web.PrivateLibrarySession.WarningScope;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Native library, explicit saved selection and inert complete selected-post review. */
public final class PrivateLibraryActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    private static final int IMPORT=480,EXPORT_OPAQUE=481,IMPORT_FILE=482;
    // Three minimum touch targets and a small separation keep the list usable.
    private static final int MIN_CONTENT_VIEWPORT_DP=3*48+16;
    public static final String RECEIVE_LIVE="crypto.crab.app.purl.RECEIVE_LIVE";
    public static final String SEND_LIVE="crypto.crab.app.purl.SEND_LIVE";
    private boolean receiveEntry,sendEntry;
    private static final String CAPTURE_TICKET="private_library_capture_ticket";
    private static PendingPage offered;
    private record PendingPage(String ticket,long deadline,PrivateLibrarySession owner) implements Runnable {
        @Override public void run(){
            if(offered==this){offered=null;owner.close();}
        }
    }

    /** Main-thread single-use handoff. No bytes, ID, URL, filename or route enter the Intent. */
    static void openCapturedPage(android.app.Activity activity,PrivateLibrarySession owner){
        if(offered!=null || !owner.canHandOff())throw new IllegalStateException("Private page handoff unavailable");
        final var pending=new PendingPage(java.util.UUID.randomUUID().toString(),
                android.os.SystemClock.elapsedRealtime()+15000,owner);
        offered=pending;
        try{
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(pending,15000);
            activity.startActivity(new Intent(activity,PrivateLibraryActivity.class).putExtra(CAPTURE_TICKET,pending.ticket()));
        }catch(RuntimeException failure){pending.run();throw failure;}
    }

    private static PrivateLibrarySession claimCapturedPage(String ticket){
        final var pending=offered;
        if(pending==null || !pending.ticket().equals(ticket))return null;
        if(android.os.SystemClock.elapsedRealtime()>=pending.deadline() || !pending.owner().canHandOff()){pending.run();return null;}
        offered=null;
        return pending.owner();
    }
    private static final String LOST="private_library_owner_was_present";
    private PrivateLibrarySession session;
    private RecyclerView rows;
    private Rows adapter;
    private boolean rendering,lost;
    private String language;
    private RawPageRenderer rawRenderer;
    private ArchiveLinksController rawLinks;
    private Button rawKeep,rawSend;
    private boolean limitsOpen;
    private TextView rawStatus,rawWait;
    private boolean resumed;
    private long codeCopyGeneration=-1;
    private int codeCopyMessage;
    private Runnable refreshSetup;
    private Button liveTorStart;
    private TextView liveTorStatus;
    private final crypto.crab.app.purl.tor.TorController.Listener liveReadiness=this::liveTorState;
    private void liveTorState(crypto.crab.app.purl.tor.TorController.Snapshot snapshot) {
        if(!isSafeContext(this))return;
        if(session!=null && adapter!=null && adapter.codeReady && session.liveTor && session.shareableSendCode().isEmpty()){
            render();
            return;
        }
        if(refreshSetup!=null && session.liveTor && modeLive() && !session.liveRunning && !session.liveDone){
            if(confirmation!=null && session.liveReady!=null && !session.liveReady.isCurrent()){
                dismissConfirmation();
            }
            refreshSetup.run();
        }
        if(liveTorStart==null || liveTorStatus==null)return;
        final var route=setupRoute();
        liveTorStart.setText(route==LiveSetupRoute.FAILED?R.string.tor_retry:R.string.live_start_tor);
        liveTorStart.setVisibility(route==LiveSetupRoute.RESTART?View.GONE:View.VISIBLE);
        liveTorStatus.setText(setupMessage(route,true));
    }
    private LibraryWarnings libraryWarningRow;
    private AlertDialog warningDialog;
    private BooleanSupplier warningCurrent;
    private AlertDialog confirmation;
    private crypto.crab.app.purl.ui.FileLimitEditor limitEditor;
    private Bundle limitDraft;
    private record RetainedLimit(PrivateLibrarySession owner, Bundle draft) {}
    private final LibraryCatalog.State catalog = new LibraryCatalog.State();
    private boolean returnToCatalog;
    private Child child;
    private boolean childPaused=true;
    private final class Child {
        final RawSavedPage page=session.raw;
        final String destination;final NativeRouteIdentity.Policy policy;
        long generation;
        Runnable drain;
        crypto.crab.app.purl.tor.TorController.ReadyRoute ready;
        crypto.crab.app.purl.tor.TorController.Listener listener;
        NativeFormProxyCoordinator.Observation observation;
        Child(String destination,NativeRouteIdentity.Policy policy){this.destination=destination;this.policy=policy;}
    }
    private final Runnable changed=this::render;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(updateBaseContextLocale(base));}
    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);ScreenCapturePolicy.attachActivity(this);
        // Only this Activity: its dialogs, including the hosted viewer-owned Links list and child confirmation, pin their actions.
        getTheme().applyStyle(isZorro(this)?R.style.LibraryPinnedDialogsE:R.style.LibraryPinnedDialogsB,true);
        setContentView(R.layout.private_library_activity);
        language=SharedPreferencesUtils.getAppLanguage(this);receiveEntry=state==null && getIntent().getBooleanExtra(RECEIVE_LIVE,false);
        sendEntry=state==null && !receiveEntry && getIntent().getBooleanExtra(SEND_LIVE,false);
        rows=findViewById(R.id.library_rows);rows.setLayoutManager(new LinearLayoutManager(this));
        final var root=findViewById(R.id.library_main);
        ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
            final var bars=insets.getInsets(WindowInsetsCompat.Type.systemBars());
            final var ime=insets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));return insets;
        });
        final var previous=getLastCustomNonConfigurationInstance();
        final var retained=previous instanceof RetainedLimit limit?limit.owner():previous;
        final String ticket=state==null && retained==null?getIntent().getStringExtra(CAPTURE_TICKET):null;
        if(ticket!=null){
            session=claimCapturedPage(ticket);
            if(session==null){showUnavailable(R.string.save_extract_failed);return;}
        }else try{session=PrivateLibrarySession.acquire(this,retained instanceof PrivateLibrarySession p?p:null);}
        catch(IllegalStateException busy){showUnavailable(R.string.library_closing);return;}
        lost=state!=null && state.getBoolean(LOST) && retained==null;
        findViewById(R.id.library_back).setOnClickListener(v->back());
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){back();}
        });
        session.fenceLostSelection();
        session.attach(changed);
        if(previous instanceof RetainedLimit limit && limit.owner()==session)limitDraft=limit.draft();
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        // Reordering a draft or an operation only brings it back into view.
        // Consume a Home direction once, without saving it for a later state.
        if(session==null || isFinishing())return;
        if(!intent.getBooleanExtra(RECEIVE_LIVE,false) && !intent.getBooleanExtra(SEND_LIVE,false))return;
        if(session.state!=PrivateLibrarySession.State.LIBRARY || session.busy || session.picker || confirmation!=null){
            showReturnNotice();
            return;
        }
        if(intent.getBooleanExtra(RECEIVE_LIVE,false)){
            session.receiveFromHome=true;
            session.openLive(true);
        }else if(intent.getBooleanExtra(SEND_LIVE,false)){
            sendEntry=true;
            offerSendEntry();
        }
    }

    private View returnNotice;
    private PrivateLibrarySession.State returnState;
    private void clearReturnNotice(){
        if(returnNotice!=null && returnNotice.getParent() instanceof ViewGroup parent)parent.removeView(returnNotice);
        returnNotice=null;
        returnState=null;
    }
    private void showReturnNotice(){
        clearReturnNotice();
        if(rows==null || !(rows.getParent() instanceof LinearLayout parent))return;
        returnState=session.state;
        final boolean draft=!session.kept && switch(returnState){
            case CHOICE,SELECT,POST,RAW,OPAQUE -> true;
            default -> false;
        };
        final var card=LibraryViews.card(this,false);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14),dp(6),dp(4),dp(6));
        final var message=LibraryViews.line(this,getText(draft?R.string.live_return_draft:R.string.live_return_busy),15,false,false);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(message,new LinearLayout.LayoutParams(0,-2,1));
        final var dismiss=new android.widget.ImageButton(this);
        dismiss.setImageResource(LibraryViews.icon(this,R.drawable.b_ic_close,R.drawable.e_ic_close));
        dismiss.setImageTintList(message.getTextColors());
        dismiss.setBackgroundResource(android.R.drawable.list_selector_background);
        dismiss.setContentDescription(getText(R.string.library_warning_dismiss));
        dismiss.setOnClickListener(v->clearReturnNotice());
        card.addView(dismiss,new LinearLayout.LayoutParams(dp(48),dp(48)));
        parent.addView(card,parent.indexOfChild(rows));
        returnNotice=card;
    }

    @Override public Object onRetainCustomNonConfigurationInstance(){
        return limitDraft==null?session:new RetainedLimit(session,limitDraft);
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean(LOST,true);super.onSaveInstanceState(state);}
    private SharingServerSaveGate.Watch serverWatch;
    private final Runnable saveChanged=()->runOnUiThread(this::checkSavedServers);
    private void checkSavedServers(){
        if(serverWatch==null || !resumed || session==null || !isSafeContext(this))return;
        if(SharingServerSaveGate.isBusy()){session.stopServerRead();return;}
        session.refreshLiveServerNotice(()->{
            if(serverWatch!=null && resumed && isSafeContext(this) && adapter!=null && adapter.current())
                adapter.showServerNotice();
        });
    }
    @Override protected void onStart(){
        super.onStart();
        serverWatch=SharingServerSaveGate.observe(saveChanged);
        crypto.crab.app.purl.tor.TorController.get(this).addListener(liveReadiness);
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;childPaused=false;
        if(session!=null)session.fenceLostSelection();
        if(language!=null && !language.equals(SharedPreferencesUtils.getAppLanguage(this))){recreate();return;}
        checkSavedServers();
        if(limitDraft!=null){
            final var draft=limitDraft;
            limitDraft=null;
            if(session!=null && confirmation==null)showFileLimit(draft);
        }
        if(session!=null && confirmation==null)session.refreshFileLimit();
        offerSendEntry();
    }
    @Override protected void onPause(){
        childPaused=true;cancelChild();super.onPause();
    }
    @Override protected void onStop(){
        clearReturnNotice();
        if(serverWatch!=null){serverWatch.close();serverWatch=null;}
        if(session!=null)session.stopServerRead();
        // Only a configuration handoff can reopen this local editor. Never retain a confirmation.
        if(isChangingConfigurations() && limitEditor!=null && confirmation==limitEditor.dialog()
                && confirmation.isShowing())limitDraft=limitEditor.snapshot();
        crypto.crab.app.purl.tor.TorController.get(this).removeListener(liveReadiness);resumed=false;dismissWarning();dismissConfirmation();cancelChild();if(rawLinks!=null)rawLinks.dismiss();super.onStop();}
    @Override protected void onDestroy(){
        dismissWarning();clearViews();if(session!=null){session.detach(changed);if(!isChangingConfigurations())session.close();}super.onDestroy();
    }
    private void showUnavailable(int reason){
        final var layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(text(getString(reason)));final var close=button(R.id.library_back,R.string.close,this::finish);layout.addView(close);
        rows.setAdapter(new SingleRow(layout));findViewById(R.id.library_back).setOnClickListener(v->finish());
    }
    private void closeLiveSetup(){
        if(session.receiveFromHome && session.editingReceive()){
            // Home launched Receive directly. Only an idle setup may bypass Library.
            finish();
            return;
        }
        session.leaveLive();
    }
    private void back(){
        if(session==null){finish();return;}
        if(session.state==PrivateLibrarySession.State.LIVE){
            if(transferSettingsOpen()){session.transferSettingsOpen=false;render();}
            else closeLiveSetup();
            return;
        }
        if(session.busy){if(!session.committing())session.cancel();return;}
        if(session.state==PrivateLibrarySession.State.LIBRARY || session.state==PrivateLibrarySession.State.UNAVAILABLE){finish();return;}
        if(session.kept){session.backToLibrary();return;}
        confirm(R.string.library_abandon_question,session::backToLibrary);
    }
    /** The skin's dialog with only its body scrolling: title and actions stay inside the window at large text and on short screens. */
    private AlertDialog.Builder dialogBuilder(){return new AlertDialog.Builder(this,isZorro(this)?R.style.E_Dialog_Pinned:R.style.B_Dialog_Pinned);}
    private AlertDialog.Builder receivedWarningDialog(int messageResource){
        final var builder=dialogBuilder();
        final String warning=getString(messageResource);
        if(!isZorro(this) || session.state!=PrivateLibrarySession.State.OPAQUE || session.localFile())
            return builder.setMessage(DisplayBreaks.text(warning));
        final var body=new android.widget.ScrollView(this);
        final var message=LibraryViews.line(this,warning,15,false,false);
        message.setId(R.id.live_received_warning_message);
        body.addView(LibraryViews.receivedSpeech(this,message,false),
            new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        return builder.setView(body);
    }
    private void confirm(int message,Runnable yes){
        cancelChild();dismissConfirmation();final long generation=session.actionGeneration();
        final android.content.DialogInterface.OnClickListener accept=(d,w)->{
            if(d!=confirmation || !confirmation.isShowing() || session.busy
                    || generation!=session.actionGeneration() || !isSafeContext(this))return;
            confirmation=null;yes.run();
        };
        final var builder=receivedWarningDialog(message);
        final boolean draft=message==R.string.library_abandon_question;
        if(draft)builder.setPositiveButton(R.string.draft_keep_editing,null)
                .setNegativeButton(R.string.library_delete_pending_short,accept);
        else builder.setPositiveButton(R.string.library_delete,accept)
                .setNegativeButton(android.R.string.cancel,null);
        final var dialog=builder.create();
        confirmation=dialog;dialog.setOnDismissListener(d->{if(d==confirmation)confirmation=null;});
        ScreenCapturePolicy.showDialog(dialog,this);
        if(draft)ViewerPresentation.adaptDialog(dialog,this);
    }
    private void dismissWarning(){
        final var prior=warningDialog;
        warningDialog=null;warningCurrent=null;
        if(prior!=null)prior.dismiss();
    }
    private LibraryWarnings.Card scanWarning(boolean dismissible, boolean storage){
        final String risk=getString(R.string.live_received_scan_risk);
        return new LibraryWarnings.Card(R.string.live_received_scan_title,
            storage?risk+"\n\n"+getString(R.string.library_private_notice):risk,dismissible);
    }
    private LibraryWarnings.Card sendScanWarning(boolean dismissible){
        return new LibraryWarnings.Card(R.string.live_review_scan_title,getText(R.string.live_review_scan_risk),dismissible);
    }
    private LibraryWarnings warningRow(WarningScope scope,List<LibraryWarnings.Card> warnings,BooleanSupplier current,int focusId){
        session.syncWarnings();
        final long generation=session.actionGeneration();
        final var visible=warnings.stream().filter(card->!card.dismissible() || !session.warningDismissed(scope,card.title())).toList();
        if(visible.isEmpty())return null;
        final BooleanSupplier active=()->session.actionGeneration()==generation && current.getAsBoolean() && isSafeContext(this);
        final var row=new LibraryWarnings(this,visible,warnings.size()==1,
            selection->openWarning(scope,selection,active,focusId));
        row.setTag(scope);
        return row;
    }
    private View scanWarnings(WarningScope scope,List<LibraryWarnings.Card> warnings,BooleanSupplier current,
            int scanTitle,int statusTitle){
        return scanWarnings(scope,warnings,current,scanTitle,statusTitle,R.id.library_retained_scan_status);
    }
    private View scanWarnings(WarningScope scope,List<LibraryWarnings.Card> warnings,BooleanSupplier current,
            int scanTitle,int statusTitle,int statusId){
        final var section=new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        final var status=scanStatus(statusId,statusTitle);
        status.setVisibility(session.warningDismissed(scope,scanTitle)?View.VISIBLE:View.GONE);
        final var row=warningRow(scope,warnings,current,View.NO_ID);
        if(row!=null){
            row.retainScanStatus(scanTitle,status);
            section.addView(row);
        }
        section.addView(status);
        return section;
    }
    private View fileScanWarnings(WarningScope scope,List<LibraryWarnings.Card> warnings,BooleanSupplier current){
        return scanWarnings(scope,warnings,current,R.string.live_received_scan_title,R.string.live_received_scan_title);
    }
    private void openWarning(WarningScope scope,LibraryWarnings.Selection selection,BooleanSupplier current,int focusId){
        if(warningDialog!=null || !current.getAsBoolean())return;
        final var card=selection.card();
        final boolean zorro=isZorro(this);
        final int titleSize=zorro && getResources().getConfiguration().fontScale<1.5f?18:16;
        final var title=LibraryViews.line(this,getText(card.title()),titleSize,true,false);
        title.setAccessibilityHeading(true);
        title.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        title.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        final View header;
        if(zorro){
            title.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));
            header=LibraryViews.warningHeading(this,title);
            if(header instanceof crypto.crab.app.purl.ui.ResponsiveIllustrationRow speech){
                // Center in the side bubble's fill, excluding the bottom print shadow.
                title.setPaddingRelative(title.getPaddingStart(),dp(14),title.getPaddingEnd(),dp(18));
                speech.setStackedProseInsets(dp(6),-dp(6));
            }
        }else{
            final var line=new LinearLayout(this);
            line.setGravity(android.view.Gravity.CENTER_VERTICAL);
            final var iconParams=new LinearLayout.LayoutParams(dp(20),dp(20));
            iconParams.setMarginEnd(dp(10));
            line.addView(LibraryWarnings.warningIcon(this),iconParams);
            line.addView(title,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            header=line;
        }
        final var content=new LibraryWarningDialog(this,header,DisplayBreaks.text(card.message()),card.dismissible());
        final var dialog=dialogBuilder().setView(content).create();
        content.close.setOnClickListener(v->dialog.dismiss());
        if(content.dismiss!=null)content.dismiss.setOnClickListener(v->{
            if(dialog==warningDialog && current.getAsBoolean()){
                session.dismissWarning(scope,card.title());
                final View root=warningRoot(scope);
                final LibraryWarnings row=root.findViewWithTag(scope);
                final View focus=focusId==View.NO_ID?null:root.findViewById(focusId);
                if(row!=null)row.remove(card,focus);
            }
            dialog.dismiss();
        });
        warningDialog=dialog;
        warningCurrent=current;
        dialog.setOnDismissListener(d->{
            if(d!=warningDialog)return;
            warningDialog=null;warningCurrent=null;
            if(current.getAsBoolean() && !session.warningDismissed(scope,card.title())){
                if(selection.trigger().isAttachedToWindow())selection.trigger().requestFocus();
                else {
                    final LibraryWarnings currentRow=warningRoot(scope).findViewWithTag(scope);
                    if(currentRow!=null)currentRow.focusCard(card.title());
                }
            }
        });
        ScreenCapturePolicy.showDialog(dialog,this);
        final View panel=dialog.findViewById(androidx.appcompat.R.id.parentPanel);
        if(panel!=null && zorro){
            // Draw the whole printed frame inside the window, including its offset shadow.
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            panel.setBackgroundResource(R.drawable.e_bg_panel);
            final int ink=getResources().getDimensionPixelSize(R.dimen.e_stroke_panel);
            final int edge=ink+getResources().getDimensionPixelSize(R.dimen.e_panel_shadow);
            panel.setPadding(ink,ink,edge,edge);
        }else if(panel!=null)panel.setPadding(0,0,0,0);
        content.close.requestFocus();
    }
    private View warningRoot(WarningScope scope){
        return (scope==WarningScope.REVIEW_SEND || scope==WarningScope.REVIEW_RECEIVE) && confirmation!=null?confirmation.getWindow().getDecorView():
            findViewById(R.id.library_main);
    }
    private void dismissConfirmation(){
        final var prior=confirmation;confirmation=null;
        if(prior!=null)prior.dismiss();
        if(warningCurrent!=null && !warningCurrent.getAsBoolean())dismissWarning();
    }
    private void delete(){if(session.kept)confirm(R.string.library_delete_question,session::delete);else session.delete();}
    private void picker(){
        if(session.busy || session.picker || session.state!=PrivateLibrarySession.State.LIBRARY)return;
        session.picker=true;lost=false;
        final var intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        try{startActivityForResult(intent,IMPORT);}catch(android.content.ActivityNotFoundException failure){session.picker=false;session.notice=PrivateLibrarySession.Notice.PROVIDER;render();}
    }
    private void showFileLimit(){showFileLimit(null);}
    private void showFileLimit(@Nullable Bundle draft){
        if(session.busy || session.liveRunning || !isSafeContext(this))return;
        dismissConfirmation();
        final var editor=new crypto.crab.app.purl.ui.FileLimitEditor(this,dialogBuilder(),
                session.liveLimitAvailable?Integer.toString(session.liveLimitMiB):"");
        final var dialog=editor.dialog();
        confirmation=dialog;
        limitEditor=editor;
        dialog.setOnDismissListener(d->{
            if(d==confirmation)confirmation=null;
            if(limitEditor==editor)limitEditor=null;
        });
        ScreenCapturePolicy.showDialog(dialog,this);
        if(draft!=null)editor.restore(draft);
        if(!session.liveLimitAvailable)editor.feedback(getText(R.string.live_limit_read_error));
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(dialog!=confirmation || session.busy || session.liveRunning || !isSafeContext(this))return;
            final Integer mib=editor.requestedLimit();
            if(mib==null)return;
            confirmation=null;dialog.dismiss();session.updateFileLimit(mib);
        });
    }
    private void filePicker(){
        if(session.busy || session.picker || session.state!=PrivateLibrarySession.State.LIBRARY)return;
        dismissConfirmation();session.picker=true;lost=false;
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT_FILE);}
        catch(android.content.ActivityNotFoundException failure){session.picker=false;session.notice=PrivateLibrarySession.Notice.PROVIDER;render();}
    }
    @Override protected void onActivityResult(int request,int result,@Nullable Intent data){
        super.onActivityResult(request,result,data);
        if(request==IMPORT_FILE && session!=null && session.picker){session.picker=false;
            if(result==RESULT_OK && data!=null && data.getData()!=null)session.importFile(data.getData());else render();return;}
        if(request==EXPORT_OPAQUE && session!=null && session.picker){session.picker=false;
            if(result==RESULT_OK && data!=null && data.getData()!=null)session.exportOpaque(data.getData());else render();return;}
        if(request!=IMPORT || session==null || !session.picker)return;
        session.picker=false;if(result==RESULT_OK && data!=null && data.getData()!=null){lost=false;session.importSaved(data.getData());}else render();
    }
    private void clearViews(){
        if(warningCurrent!=null && !warningCurrent.getAsBoolean())dismissWarning();
        if(libraryWarningRow!=null){((ViewGroup)rows.getParent()).removeView(libraryWarningRow);libraryWarningRow=null;}
        refreshSetup=null;liveTorStart=null;liveTorStatus=null;dismissConfirmation();cancelChild();if(rawLinks!=null){rawLinks.replace(null);rawLinks=null;}rawKeep=null;rawSend=null;rawStatus=null;rawWait=null;clearPinned();
        if(rawRenderer!=null)try{rawRenderer.destroy();rawRenderer=null;}
        catch(java.io.IOException|RuntimeException failure){if(session!=null)session.rendererRetirementFailed();}
        if(adapter==null)return;rendering=true;
        try{adapter.clear();rows.setAdapter(null);rows.getRecycledViewPool().clear();adapter=null;}finally{rendering=false;}
    }
    // Consume a Home request on the first settled result. Never replay a picker or a transfer.
    private void offerSendEntry(){
        if(!sendEntry || session==null || session.busy)return;
        if(session.state!=PrivateLibrarySession.State.LIBRARY){sendEntry=false;return;}
        if(!resumed)return;
        sendEntry=false;
        if(confirmation==null)showSendChooser();
    }
    private void render(){
        if(session==null || !isSafeContext(this))return;
        if(returnNotice!=null && session.state!=returnState)clearReturnNotice();
        if(session.selectionLost() && !session.liveRunning && session.state!=PrivateLibrarySession.State.UNAVAILABLE){
            session.fenceLostSelection();
            return;
        }
        // A fresh Receive entry is offered by the first non-busy result only, whatever state it is: a later library state never starts it.
        if(receiveEntry && !session.busy){
            receiveEntry=false;
            if(session.state==PrivateLibrarySession.State.LIBRARY){
                session.receiveFromHome=true;
                session.openLive(true);
                return;
            }
        }
        if(session.state==PrivateLibrarySession.State.LIBRARY)session.receiveFromHome=false;
        // Keep the ready screen's scroll and copy feedback during unchanged waiting updates.
        if(adapter!=null && adapter.codeReady && adapter.sameOperation() && !session.shareableSendCode().isEmpty()){
            final TextView expiry=findViewById(R.id.live_expiry);
            if(expiry!=null)bindCodeReadyExpiry(expiry);
            return;
        }
        if(adapter!=null && adapter.updateLiveReadings())return;
        // A File limit commit can overlap a save. Live admission also invalidates pending
        // comparisons, but a local refusal returns to the editable draft without a resume.
        final boolean wasWorking=adapter!=null
            && (adapter.mode==PrivateLibrarySession.State.WORKING || adapter.live!=null);
        // Reveal newly appended content. Preserve the reading position for other
        // edits, but expose a refusal at the top.
        final var layout=(LinearLayoutManager)rows.getLayoutManager();
        int anchor=RecyclerView.NO_POSITION, offset=0;
        if(adapter!=null && adapter.mode==PrivateLibrarySession.State.SELECT && !session.busy
                && session.state==adapter.mode && session.draft==adapter.draft && session.notice==PrivateLibrarySession.Notice.NONE){
            final int first=layout.findFirstVisibleItemPosition();
            final View visible=layout.findViewByPosition(first);
            final int count=session.draft.count();
            if(count>adapter.selected){
                anchor=count; // Leave room for the selection heading above the new item.
                offset=rows.getHeight()/4;
            }else if(visible!=null && first>=0){
                anchor=first>adapter.selected?first+count-adapter.selected:Math.min(first,count+1);
                offset=layout.getDecoratedTop(visible)-rows.getPaddingTop()
                        -((RecyclerView.LayoutParams)visible.getLayoutParams()).topMargin;
            }
        }
        clearViews();rendering=true;
        try{adapter=new Rows();bindHeader(adapter.mode,adapter.codeReady);rows.setAdapter(adapter);adapter.bindLibraryWarnings();adapter.bindPinned();findViewById(R.id.library_back).setEnabled(!session.committing());}
        finally{rendering=false;}
        if(anchor>=0 && adapter.mode==PrivateLibrarySession.State.SELECT)
            layout.scrollToPositionWithOffset(Math.min(anchor,adapter.baseCount()-1),offset);
        if(wasWorking && modeLive() && !session.liveRunning && !session.liveDone)checkSavedServers();
        offerSendEntry();
        if(returnToCatalog && adapter.mode==PrivateLibrarySession.State.LIBRARY){
            returnToCatalog=false;
            final var current=adapter;
            rows.post(()->{if(resumed && adapter==current && current.libraryCurrent())current.showCatalog();});
        }
    }
    /** Each state names itself in the app bar (Zorro adds its subtitle); only the presentation of the state the session already owns. */
    private void bindHeader(PrivateLibrarySession.State mode,boolean codeReady){
        final var title=(TextView)findViewById(R.id.library_title);final var subtitle=(TextView)findViewById(R.id.library_subtitle);
        final boolean zorro=isZorro(this);int name=zorro?R.string.library_title:R.string.appearance_library;String sub=null;
        switch(mode){
            case CHOICE->{if(zorro){name=R.string.library_title_imported;sub=getString(R.string.library_sub_pending,getString(R.string.library_sub_choose));}}
            case SELECT->name=R.string.library_choose_post;
            case POST->name=R.string.library_selected_post;
            case RAW->{name=R.string.library_raw_page;if(zorro)sub=getString(R.string.destination_offline_snapshot);}
            case OPAQUE->name=session.localFile()?R.string.live_local_file_ready:R.string.library_title_received;
            case WORKING->{
                if(session.liveOpening!=PrivateLibrarySession.LiveOpening.NONE){
                    name=session.liveOpening==PrivateLibrarySession.LiveOpening.RECEIVE
                        ?R.string.live_entry_receive:R.string.live_entry_send;
                    if(zorro)sub=getString(R.string.live_protocol_name);
                }
            }
            case LIVE->{
                if(transferSettingsOpen())name=R.string.live_transfer_settings;
                else {
                    name=session.liveReceive?R.string.live_entry_receive:R.string.live_entry_send;
                    if(zorro)sub=getString(R.string.live_protocol_name);
                }
            }
            default->{}
        }
        title.setText(name);
        if(zorro)layoutReceivedHeader(title,mode==PrivateLibrarySession.State.OPAQUE && !session.localFile() && narrowDecisionDialog());
        if(!zorro){
            final int phone=!codeReady && getResources().getInteger(R.integer.b_vis_phone)==0?View.VISIBLE:View.GONE;
            final int wide=!codeReady && getResources().getInteger(R.integer.b_vis_wide)==0?View.VISIBLE:View.GONE;
            findViewById(R.id.design_settings).setVisibility(offerCurrent() || mode==PrivateLibrarySession.State.POST || mode==PrivateLibrarySession.State.RAW?View.GONE:phone);
            findViewById(R.id.library_phone_navigation).setVisibility(phone);
            findViewById(R.id.library_wide_navigation).setVisibility(wide);
        }
        if(subtitle!=null){subtitle.setText(sub);subtitle.setVisibility(sub==null?View.GONE:View.VISIBLE);}
        // Zorro's Refresh / retry cleanup is the named header icon; it runs the existing reload and is only usable in the Library list.
        final View refresh=findViewById(R.id.library_refresh);
        if(refresh!=null && isZorro(this) && refresh.getParent() instanceof LinearLayout){
            final boolean listed=mode==PrivateLibrarySession.State.LIBRARY || mode==PrivateLibrarySession.State.OPENING
                || (mode==PrivateLibrarySession.State.WORKING && session.liveOpening==PrivateLibrarySession.LiveOpening.NONE);
            refresh.setVisibility(listed?View.VISIBLE:View.GONE);
            refresh.setEnabled(mode==PrivateLibrarySession.State.LIBRARY);refresh.setAlpha(mode==PrivateLibrarySession.State.LIBRARY?1f:0.45f);
            refresh.setOnClickListener(v->{if(!rendering && isSafeContext(this) && adapter!=null && adapter.libraryCurrent()){lost=false;session.reload();}});
        }
        // Library actions and the review content share the reading measure.
        final var column=findViewById(R.id.library_column);
        if(column!=null && column.getLayoutParams() instanceof androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp){
            lp.matchConstraintMaxWidth=getResources().getDimensionPixelSize(R.dimen.library_reading_max);
            column.setLayoutParams(lp);
        }
    }
    private void layoutReceivedHeader(TextView title,boolean stacked){
        final var titleBlock=(LinearLayout)title.getParent();
        final var header=(LinearLayout)titleBlock.getParent();
        header.setOrientation(stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        final var params=(LinearLayout.LayoutParams)titleBlock.getLayoutParams();
        params.width=stacked?ViewGroup.LayoutParams.MATCH_PARENT:0;
        params.weight=stacked?0:1;
        params.setMarginStart(dp(stacked?4:12));
        titleBlock.setLayoutParams(params);
    }
    private void clearPinned(){
        final var bar=(ViewGroup)findViewById(R.id.library_pinned_bar);if(bar==null)return;
        for(int i=bar.getChildCount()-1;i>=0;i--){final var v=bar.getChildAt(i);if(v.getId()==R.id.library_pinned_title || v.getId()==R.id.library_pinned_flow)continue;bar.removeViewAt(i);}
        findViewById(R.id.library_pinned_title).setVisibility(View.VISIBLE);
        ((androidx.constraintlayout.helper.widget.Flow)findViewById(R.id.library_pinned_flow)).setReferencedIds(new int[0]);bar.setVisibility(View.GONE);
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value){
        final var v=new TextView(this);LibraryViews.display(v,value);v.setTextSize(16);v.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this, R.attr.purlText));
        v.setPadding(0,dp(6),0,dp(6));v.setSaveEnabled(false);v.setAutoLinkMask(0);v.setLinksClickable(false);return v;
    }
    /** Selected-design building blocks: tonal/warning notes, section labels, code and progress. State and text stay the session's. */
    private TextView note(String value,boolean warn){
        final var v=text(value);final boolean zorro=isZorro(this);
        v.setPadding(dp(14),dp(12),dp(14),dp(12));
        v.setBackgroundResource(zorro?(warn?R.drawable.e_bg_bubble_banner_limit:R.drawable.e_bg_bubble_banner_tip):R.drawable.b_bg_round12);
        if(!zorro)v.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(warn?R.color.b_warn_container:R.color.b_surface_container)));
        v.setTextSize(15);
        final var icon=getDrawable(warn?(zorro?R.drawable.e_ic_warning:R.drawable.b_ic_warning):(zorro?R.drawable.e_ic_info:R.drawable.b_ic_info));
        icon.mutate().setTint(LibraryViews.onTone(this,warn));v.setTextColor(LibraryViews.onTone(this,warn));
        v.setCompoundDrawablePadding(dp(12));v.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,null,null,null);v.setGravity(android.view.Gravity.TOP);
        final var params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);params.topMargin=dp(8);v.setLayoutParams(params);
        return v;
    }
    /** Unboxed template prose (no panel, no icon); the text and its order are the production strings. */
    private TextView proseLine(String value,int sp,boolean muted){
        final var v=LibraryViews.line(this,value,sp,false,muted);
        v.setLineSpacing(0,1.2f);
        v.setPadding(dp(2),0,dp(2),0);
        ((LinearLayout.LayoutParams)v.getLayoutParams()).topMargin=dp(10);
        return v;
    }
    private TextView label(String value){
        final var v=text(value);v.setTextSize(14);v.setTypeface(v.getTypeface(),android.graphics.Typeface.BOLD);
        v.setPadding(0,dp(10),0,dp(2));return v;
    }
    private TextView liveCodeText(String value,boolean selectable){
        final var v=text(value);v.setTypeface(android.graphics.Typeface.MONOSPACE);v.setTextSize(22);v.setTextIsSelectable(selectable);
        // Preserve the exact hyphens in the displayed code, including when Android wraps it.
        v.setText(value);v.setContentDescription(null);
        v.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        v.setPadding(dp(14),dp(12),dp(14),dp(12));
        v.setBackgroundResource(isZorro(this)?R.drawable.e_bg_well:R.drawable.b_bg_round12);
        if(!isZorro(this))v.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.b_primary_container)));
        return v;
    }
    /** Only the readings change on an ordinary poll. A different offer, phase or owner needs new actions. */
    private record LiveLayout(boolean receive,boolean cancelling,boolean declining,boolean accepted,
                              String offer,long offeredBytes,String filename,boolean fileOnly,boolean tor,
                              PrivateLibrarySession.Notice notice) {}
    private LiveLayout liveLayout(){
        if(!session.liveRunning || session.liveDone || session.state!=PrivateLibrarySession.State.LIVE
                || !session.shareableSendCode().isEmpty())return null;
        final String offer=offerCurrent()?session.liveOffer:"";
        return new LiveLayout(session.liveReceive,session.liveCancel,
            session.liveEnd==PrivateLibrarySession.LiveEnd.DECLINED,session.liveOfferDecided,
            offer,offer.isEmpty()?0:session.liveTotal,session.liveFileName,session.liveFileOnly,session.liveTor,session.notice);
    }

    private static void reading(TextView view,String value){
        if(!android.text.TextUtils.equals(view.getText(),DisplayBreaks.text(value)))LibraryViews.display(view,value);
    }

    /** Skin buttons: Primary (Keep/Import/Start), Danger (Delete/Decline; Clear's Delete and Decline are red text buttons, never a filled invitation beside the filled Receive), otherwise Outlined; same actions, same ids. */
    private MaterialButton button(int id,int label,Runnable click){
        final boolean danger = id == R.id.library_delete || id == R.id.live_decline;
        final boolean primary = id == R.id.library_keep || (id == R.id.library_choose_post && isZorro(this)) || id == R.id.library_import || id == R.id.live_start || id == R.id.live_copy_code || id == R.id.live_accept;
        final boolean zorro = isZorro(this);
        final int overlay = zorro ? (danger ? R.style.E_ThemeOverlay_Btn_Danger : primary ? R.style.E_ThemeOverlay_Btn_Primary : R.style.E_ThemeOverlay_Btn_Outlined)
                : (danger ? R.style.B_ThemeOverlay_BtnDangerText : primary ? R.style.B_ThemeOverlay_BtnFilled : R.style.B_ThemeOverlay_BtnOutlined);
        return button(id,label,click,overlay);
    }
    private MaterialButton button(int id,int label,Runnable click,int overlay){
        final var b=new MaterialButton(new android.view.ContextThemeWrapper(this,overlay));
        final int shortLabel=label==R.string.library_prepare?R.string.library_prepare_short:
            label==R.string.library_delete_pending?R.string.library_delete_pending_short:label;
        b.setId(id);b.setText(DisplayBreaks.text(getString(shortLabel)));b.setAllCaps(false);b.setMinHeight(dp(48));
        if(shortLabel!=label)b.setContentDescription(getString(label));
        final int glyph=id==R.id.live_back && label==R.string.back
                ?LibraryViews.icon(this,R.drawable.b_ic_arrow_back,R.drawable.e_ic_arrow_back):buttonIcon(id);
        if(glyph!=0){b.setIcon(getDrawable(glyph));b.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);b.setIconPadding(dp(8));b.setIconTint(b.getTextColors());}
        final var params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin=dp(8);b.setLayoutParams(params);
        b.setOnClickListener(v->{if(!rendering && isSafeContext(PrivateLibraryActivity.this))click.run();});return b;
    }
    private void paintClearOutlinedDiscard(MaterialButton discard){
        final var error=getColorStateList(R.color.b_error);
        discard.setBackgroundTintList(getColorStateList(R.color.b_surface));
        discard.setTextColor(error);
        discard.setIconTint(error);
        discard.setStrokeColor(error);
    }
    /** The design's "outline + icon + verb" glyph of each command; decoration only (ids and actions are the owner's). */
    private int buttonIcon(int id){
        final boolean z=isZorro(this);
        if(id==R.id.library_keep || id==R.id.library_prepare)return z?R.drawable.e_ic_check:R.drawable.b_ic_check;
        if(id==R.id.library_delete)return z?R.drawable.e_ic_delete:R.drawable.b_ic_delete;
        if(id==R.id.live_send)return z?R.drawable.e_ic_send:R.drawable.b_ic_send;
        if(id==R.id.live_limit || id==R.id.library_edit || id==R.id.library_choose_post)return z?R.drawable.e_ic_edit:R.drawable.b_ic_edit;
        if(id==R.id.library_preview_storage_details)return z?R.drawable.e_ic_info:R.drawable.b_ic_info;
        if(id==R.id.library_display_raw || id==R.id.archive_links)return z?R.drawable.e_ic_open:R.drawable.b_ic_open;
        if(id==R.id.library_import)return z?R.drawable.e_ic_upload:R.drawable.b_ic_upload;
        if(id==R.id.live_accept || id==R.id.live_save)return z?R.drawable.e_ic_download:R.drawable.b_ic_download;
        if(id==R.id.live_start)return z?R.drawable.e_ic_key:R.drawable.b_ic_key;
        if(id==R.id.library_cancel || id==R.id.live_decline || id==R.id.live_back)return z?R.drawable.e_ic_close:R.drawable.b_ic_close;
        if(id==R.id.library_choose_raw)return z?R.drawable.e_ic_offline:R.drawable.b_ic_offline;
        if(id==R.id.live_start_tor)return z?R.drawable.e_ic_tor:R.drawable.b_ic_tor;
        return 0;
    }
    /** Sets the owner's enabled flag unchanged, then paints the skin's disabled-action look (or restores the enabled one). */
    private void setActionEnabled(View action,boolean enabled,DisabledActionStyle.Kind kind){action.setEnabled(enabled);DisabledActionStyle.apply(action,isZorro(this),kind);}
    /** Joined Send|Receive control: shared outline, checked segment = tinted fill + check icon on that segment only (appearance only). */
    /**
     * Clear: Material outlined field; Zorro: its well. In both skins the label sits outside the box (see {@link #label}) in full, because a Material
     * floating label is single-line and would be ellipsized at 200% text or in long translations. The description names the field.
     */
    private EditText edit(int id,int label,String value,int maximum,java.util.function.BiConsumer<String,Integer> changed){
        final boolean zorro=isZorro(this);final EditText e;
        if(zorro){e=new EditText(this);e.setBackgroundResource(R.drawable.e_bg_well);e.setPadding(dp(12),dp(12),dp(12),dp(12));}
        else{final var field=(com.google.android.material.textfield.TextInputLayout)getLayoutInflater().inflate(R.layout.b_library_field,null,false);
            field.setHintEnabled(false);e=field.getEditText();}
        e.setId(id);e.setContentDescription(getString(label));
        e.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this, R.attr.purlText));
        e.setHintTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this, R.attr.purlMuted));
        e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setSaveEnabled(false);e.setText(value);e.setMinHeight(dp(48));
        e.setFilters(new InputFilter[]{(source,start,end,dest,from,to)->{
            final long next=(long)dest.length()-(to-from)+(end-start);
            final boolean fits=id==R.id.library_selected_text
                ? e.getTag() instanceof Integer index && next<=Integer.MAX_VALUE && session.acceptsEditLength(index,(int)next)
                : next<=4L*maximum;
            if(fits)return null;
            e.post(()->{if(e.isAttachedToWindow())e.setError(getString(R.string.library_limit_error));});
            return dest.subSequence(from,to); // Refuse the whole edit; never truncate its proposed replacement.
        }});
        e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int before,int count){
            if(!rendering && !session.busy)changed.accept(s.toString(),count);
        }public void afterTextChanged(Editable value){}});return e;
    }
    /** The view that holds a field in the list: its Material layout in Clear, the box itself in Zorro. */
    private static View fieldRoot(EditText e){return e.getParent() instanceof ViewGroup frame && frame.getParent() instanceof com.google.android.material.textfield.TextInputLayout til?til:e;}
    private static final ActionMode.Callback LOCAL_SELECTION=new ActionMode.Callback(){
        public boolean onCreateActionMode(ActionMode mode,Menu menu){return true;}
        public boolean onPrepareActionMode(ActionMode mode,Menu menu){
            for(int i=menu.size()-1;i>=0;i--){final int id=menu.getItem(i).getItemId();if(id!=android.R.id.copy && id!=android.R.id.selectAll)menu.removeItem(id);}return true;
        }
        public boolean onActionItemClicked(ActionMode mode,MenuItem item){return false;}
        public void onDestroyActionMode(ActionMode mode){}
    };
    /** "Text · 2 images", "Text only" or "3 images", with the locale's plural forms. */
    private String summaryText(LibrarySummary.Summary summary){
        final String images=summary.images()==0?"":getResources().getQuantityString(R.plurals.library_summary_images,summary.images(),summary.images());
        if(!summary.text())return images;
        return summary.images()==0?getString(R.string.library_summary_text_only):getString(R.string.library_summary_text_images,images);
    }
    /** Image glyph for a post whose approved summary counted images; document otherwise (text-only and unknown); Raw keeps the offline glyph. */
    private int itemGlyph(OwnedLibraryClient.Item item){
        if(item.kind()==OwnedLibraryClient.Kind.RAW_PAGE)return LibraryViews.icon(this,R.drawable.b_ic_offline,R.drawable.e_ic_offline);
        return LibraryViews.postGlyph(this,LibrarySummary.summary(session.summaryRows,item));
    }
    /** Size, then the approved summary of a post or the Raw snapshot facts; only already-local data. */
    private String itemMeta(OwnedLibraryClient.Item item){
        String meta=getString(R.string.live_bytes,item.length());
        if(item.kind()==OwnedLibraryClient.Kind.RAW_PAGE){
            final var source=LibrarySourceProjection.source(session.sourceRows,item);
            return meta+"\n"+getString(R.string.destination_offline_snapshot)+"\n"+(source==null?getString(R.string.destination_source_unavailable):
                DestinationLabels.savedSource(this,source));
        }
        final var summary=LibrarySummary.summary(session.summaryRows,item);
        return summary==null?meta:meta+"\n"+summaryText(summary);
    }
    private String kind(OwnedLibraryClient.Item item){return getString(item.kind()==OwnedLibraryClient.Kind.OPAQUE?R.string.live_file:item.kind()==OwnedLibraryClient.Kind.SELECTED_POST?R.string.library_selected_post:R.string.library_raw_page);}
    private String noticeBody(){return noticeBody(session.notice);}
    private String noticeBody(PrivateLibrarySession.Notice notice){
        return switch(notice){
            case LIMITS_CHANGED->getString(R.string.size_limits_changed);
            case ARCHIVE_SETTING->getString(R.string.size_archive_repair);
            case ARCHIVE_CHANGED->getString(R.string.size_archive_changed);
            case LOW_SPACE->getString(R.string.size_space_low);
            case NONE->"";case FORMAT->getString(R.string.library_format_error);
            case SOURCE->getString(R.string.library_source_error);case PROVIDER->getString(R.string.library_provider_error);
            case ARCHIVE_LIMIT->getString(R.string.save_extract_structure_limit);
            case ARCHIVE_SIZE->getString(R.string.size_archive_exceeded,session.archiveNoticeMiB);
            case ARCHIVE_TEXT->getString(R.string.save_extract_text_limit);
            case ARCHIVE_ITEMS->getString(R.string.save_extract_item_limit);
            case LIMIT->getString(R.string.library_limit_error);case POST_LIMIT->getString(R.string.library_post_limit_error);case FILE_LIMIT->
                getString(session.fileLimitNoticeMiB==LiveFilePolicy.MAX_MIB
                        ?R.string.live_maximum_error:R.string.live_file_limit_error,session.fileLimitNoticeMiB);case CANCELLED->getString(R.string.library_cancelled);
            case COPY_CANCELLED->getString(R.string.live_copy_cancelled);
            case CLEANUP->getString(R.string.library_cleanup_error);case CAPABILITY->getString(R.string.library_capability);
            case STORAGE->getString(R.string.library_storage_error);
        };
    }
    private CharSequence unavailableReason(){
        final var reason=noticeBody();
        return reason.isEmpty()?getText(R.string.library_could_not_open):reason;
    }
    private String notice(){
        final String body=noticeBody();
        return (lost || session.recoveredDecision)?getString(R.string.library_lost)+(body.isEmpty()?"":"\n"+body):body;
    }
    private final class Rows extends RecyclerView.Adapter<Rows.Holder> {
        final List<Holder> holders=new ArrayList<>();
        final PrivateLibrarySession.State mode=session.liveRunning?PrivateLibrarySession.State.LIVE:session.busy?PrivateLibrarySession.State.WORKING:session.state;
        final long generation=session.actionGeneration();
        final PrivateLibrarySession.CleanupSnapshot checking=mode==PrivateLibrarySession.State.WORKING
                && !session.cancelling()?session.cleanupSnapshot:null;
        final PrivateLibrarySession.LiveOpening openingLive=mode==PrivateLibrarySession.State.WORKING
                ?session.liveOpening:PrivateLibrarySession.LiveOpening.NONE;
        final boolean codeReady=mode==PrivateLibrarySession.State.LIVE && !session.shareableSendCode().isEmpty();
        final LiveLayout live=liveLayout();
        private boolean updateLiveReadings(){
            if(codeReady || live==null || !current() || !live.equals(liveLayout()))return false;
            for(final var holder:holders)if(holder.updateReadings!=null)holder.updateReadings.run();
            return true;
        }
        final SelectedPostDraft draft=mode==PrivateLibrarySession.State.SELECT?session.draft:null;
        final PostComposerViews composer=draft==null?null:new PostComposerViews(PrivateLibraryActivity.this);
        final int selected=mode==PrivateLibrarySession.State.SELECT?session.draft.count():0;
        final int candidates=draft==null?0:draft.candidates().size();
        final long availableItems=draft==null?0:draft.candidates().stream()
                .filter(v->v.text()!=null || v.image()).count();
        /** Short screens carry decisions in the scrolling content. A measured fallback below also handles large text. */
        boolean inline=mode!=PrivateLibrarySession.State.SELECT && getResources().getConfiguration().screenHeightDp<560 && !offerCurrent();
        final List<View> inlineViews=new ArrayList<>();
        int decisionTitle=R.string.library_pinned_decide;
        android.view.ViewTreeObserver.OnGlobalLayoutListener viewportListener;
        Rows(){if(inline && !receivedFile())decisionTitle=collectDecision(inlineViews);}
        private boolean receivedFile(){return mode==PrivateLibrarySession.State.OPAQUE && !session.localFile();}
        private boolean compactCancelledCopy(){
            return receivedFile() && session.notice==PrivateLibrarySession.Notice.COPY_CANCELLED
                && getResources().getConfiguration().fontScale>=1.5f;
        }
        private int baseCount(){return switch(mode){
            case SELECT->3+selected+candidates;default->1;
        };}
        private boolean current(){
            return adapter==this && sameOperation() && (mode==PrivateLibrarySession.State.UNAVAILABLE || !session.selectionLost())
                && (mode!=PrivateLibrarySession.State.SELECT || session.draft==draft
                    && draft.count()==selected && session.textEdits.size()==selected);
        }
        private boolean sameOperation(){
            return generation==session.actionGeneration()
                && mode==(session.liveRunning?PrivateLibrarySession.State.LIVE:session.busy?PrivateLibrarySession.State.WORKING:session.state);
        }
        boolean libraryCurrent(){return mode==PrivateLibrarySession.State.LIBRARY && sameOperation();}
        private boolean actionCurrent(){
            if(mode!=PrivateLibrarySession.State.UNAVAILABLE && session.selectionLost())return false;
            return mode==PrivateLibrarySession.State.SELECT || mode==PrivateLibrarySession.State.LIVE?current():sameOperation();
        }
        private MaterialButton button(int id,int label,Runnable click){
            return PrivateLibraryActivity.this.button(id,label,()->{if(actionCurrent())click.run();});
        }
        private EditText edit(int id,int label,String value,int maximum,Consumer<String> changed){
            return PrivateLibraryActivity.this.edit(id,label,value,maximum,(v,count)->{if(actionCurrent())changed.accept(v);});
        }
        // A late save updates the message only. Leave input, dialogs and consent with their owners.
        private void showServerNotice(){
            for(final var holder:holders){
                final var message=holder.serverMessage;
                if(message==null)continue;
                if(session.liveServersChanged){
                    final String label=transferSettingsOpen()
                        ?getString(R.string.live_setup_servers_back,getString(R.string.back))
                        :getString(R.string.live_setup_servers_changed,getString(R.string.close),
                            getString(session.liveReceive?R.string.live_entry_receive:R.string.live_send));
                    LibraryViews.display(message,label);
                }
                message.setVisibility(session.liveServersChanged?View.VISIBLE:View.GONE);
            }
        }
        final class Holder extends RecyclerView.ViewHolder {
            TextView serverMessage;
            Runnable updateReadings;
            final LinearLayout body;final List<TextView> texts=new ArrayList<>();final List<ImageView> images=new ArrayList<>();
            Holder(LinearLayout body){super(body);this.body=body;}
            void clear(){updateReadings=null;serverMessage=null;final boolean prior=rendering;rendering=true;try{for(final var t:texts)t.setText("");for(final var i:images)i.setImageDrawable(null);texts.clear();images.clear();body.removeAllViews();}finally{rendering=prior;}}
            void text(String value){final var t=PrivateLibraryActivity.this.text(value);texts.add(t);body.addView(t);}
            void text(int value){text(getString(value));}
            void label(int value){final var t=PrivateLibraryActivity.this.label(getString(value));texts.add(t);body.addView(t);}
            void note(int value,boolean warn){final var t=PrivateLibraryActivity.this.note(getString(value),warn);texts.add(t);body.addView(t);}
            void add(View v){body.addView(v);register(v);}
            private void register(View v){if(v instanceof TextView t)texts.add(t);if(v instanceof ImageView i)images.add(i);
                if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)register(g.getChildAt(i));}
            void action(int id,int label,Runnable click){add(button(id,label,click));}
            void addTo(ViewGroup parent,View v){parent.addView(v);if(parent==body)register(v);}
        }
        void clear(){stopViewportObservation();for(final var h:new ArrayList<>(holders))h.clear();holders.clear();}
        private void stopViewportObservation(){
            if(viewportListener!=null && rows.getViewTreeObserver().isAlive())rows.getViewTreeObserver().removeOnGlobalLayoutListener(viewportListener);
            viewportListener=null;
        }
        private boolean crowdedViewport(){
            // A zero height after a completed layout means the dock consumed the
            // entire viewport; before the first layout it is only an unknown size.
            if(!rows.isLaidOut() || rows.getWidth()<=0)return false;
            final int height=rows.getHeight();if(height<=0)return true;
            int needed=dp(MIN_CONTENT_VIEWPORT_DP);
            // These are single actionable controls, not the potentially long text cards.
            for(int id:new int[]{R.id.library_choose_post,R.id.library_choose_raw,R.id.library_add_range,R.id.library_add_image}){
                final View control=rows.findViewById(id);
                if(control!=null && control.getVisibility()==View.VISIBLE)needed=Math.max(needed,control.getHeight());
            }
            return height<needed;
        }
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type){
            final var body=new LinearLayout(PrivateLibraryActivity.this);body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(16),dp(8),dp(16),dp(12));
            body.setBackgroundResource(isZorro(PrivateLibraryActivity.this)?R.drawable.e_bg_panel_flat:R.drawable.b_bg_round16_outline);
            final var params=new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin=dp(8);body.setLayoutParams(params);
            final var h=new Holder(body);holders.add(h);return h;
        }
        @Override public void onViewRecycled(Holder h){h.clear();super.onViewRecycled(h);}
        @Override public int getItemCount(){return baseCount()+(inlineViews.isEmpty()?0:1);}
        @Override public void onBindViewHolder(Holder h,int position){
            final boolean prior=rendering;rendering=true;
            try{h.clear();
                if(position==0){h.body.setBackground(null);h.body.setPadding(0,0,0,0);}
                else{h.body.setBackgroundResource(isZorro(PrivateLibraryActivity.this)?R.drawable.e_bg_panel_flat:R.drawable.b_bg_round16_outline);h.body.setPadding(dp(16),dp(8),dp(16),dp(12));}
                // RecyclerView may still deliver a binding for a retired layout.
                // Its captured counts grant no access to the replacement draft.
                if(!current())return;
                if(position==0){header(h);return;}
                if(position==baseCount() && !inlineViews.isEmpty()){inlineDecision(h);return;}
                switch(mode){
                    case SELECT->{if(position<=selected)selection(h,position-1);else if(position==selected+1){
                        h.body.setBackground(null);h.body.setPadding(0,0,0,0);
                        final var available=composer.chapter(R.string.composer_available);
                        if(availableItems==0)
                            available.addView(text(getString(R.string.library_no_candidates)));
                        else if(draft.candidates().stream().anyMatch(v->v.text()!=null))
                            available.addView(proseLine(getString(R.string.composer_hint),15,true));
                        h.add(available);
                    }else if(position==baseCount()-1){
                        h.body.setBackground(null);h.body.setPadding(0,0,0,0);
                        final var info=composer.chapter(R.string.composer_info);
                        info.addView(label(getString(R.string.library_source)));
                        info.addView(fieldRoot(edit(R.id.library_source,R.string.library_source,session.source,2048,v->session.metadataChanged(0,v))));
                        info.addView(label(getString(R.string.library_author)));
                        info.addView(fieldRoot(edit(R.id.library_author,R.string.library_author,session.author,1024,v->session.metadataChanged(1,v))));
                        info.addView(label(getString(R.string.library_date)));
                        info.addView(fieldRoot(edit(R.id.library_date,R.string.library_date,session.date,128,v->session.metadataChanged(2,v))));
                        h.add(info);
                        if(session.status!=null)h.add(LibraryViews.quotaCard(PrivateLibraryActivity.this,session.status));
                    }else candidate(h,position-selected-2);}
                    default->{}
                }
            }finally{rendering=prior;}
        }
        private boolean zorro(){return isZorro(PrivateLibraryActivity.this);}
        private int icon(int clear,int z){return LibraryViews.icon(PrivateLibraryActivity.this,clear,z);}
        /** Builds the state's decision actions (the same commands in the pinned bar or inline) and returns the title that introduces them. */
        private int collectDecision(List<View> views){
            int title=R.string.library_pinned_decide;
            switch(mode){
                case CHOICE->{if(!zorro())views.add(button(R.id.library_delete,R.string.library_delete_pending,session::delete));}
                case SELECT->views.add(composerActions());
                case OPAQUE->{if(!receivedFile())views.add(localFileActions());}
                case LIVE->{if(offerCurrent()){title=R.string.live_pinned_offer;
                    final var accept=button(R.id.live_accept,R.string.live_accept,()->session.decideLive(2));setActionEnabled(accept,session.liveTotal<=session.receiveMaximum(),DisabledActionStyle.Kind.LATER);views.add(accept);
                    final var decline=button(R.id.live_decline,R.string.live_decline,()->session.decideLive(3));styleOfferSecondary(decline);views.add(decline);}}
                default->{}
            }
            return title;
        }
        private View composerActions(){
            final var preview=PrivateLibraryActivity.this.button(R.id.library_prepare,R.string.library_prepare,
                    ()->{if(current() && selected>0)session.previewSelected();},
                    zorro()?R.style.E_ThemeOverlay_Btn_Primary:R.style.B_ThemeOverlay_BtnFilled);
            final var discard=button(R.id.library_delete,R.string.library_delete_pending,session::delete);
            if(!zorro())paintClearOutlinedDiscard(discard);
            final var dock=composer.decisions(preview,discard);
            if(selected==0)setActionEnabled(preview,false,availableItems==0?DisabledActionStyle.Kind.UNAVAILABLE:DisabledActionStyle.Kind.LATER);
            return dock;
        }
        private LinearLayout localFileActions(){
            final var column=LibraryViews.localActions(PrivateLibraryActivity.this);
            final var send=fileAction(R.id.live_send,R.string.live_send,()->session.openLive(false),
                zorro()?R.style.E_ThemeOverlay_Btn_Primary:R.style.B_ThemeOverlay_BtnFilled);
            final var save=fileAction(R.id.live_save,R.string.live_save,PrivateLibraryActivity.this::exportOpaque,
                zorro()?R.style.E_ThemeOverlay_Btn_Outlined:R.style.B_ThemeOverlay_BtnOutlined);
            final var discard=fileAction(R.id.library_delete,R.string.library_delete_pending,session::delete,
                zorro()?R.style.E_ThemeOverlay_Btn_Danger:R.style.B_ThemeOverlay_BtnOutlined);
            if(!zorro()){
                save.setBackgroundTintList(getColorStateList(R.color.b_surface));
                paintClearOutlinedDiscard(discard);
            }
            for(final var action:List.of(send,save,discard)){
                action.setInsetTop(0);
                action.setInsetBottom(0);
                action.setMaxLines(Integer.MAX_VALUE);
                action.setEllipsize(null);
                column.addView(action);
            }
            return column;
        }
        /** Decision actions live in the pinned bar outside the list so they stay reachable while the page scrolls (short screens: see {@link #inline}). */
        void bindPinned(){
            final var bar=(ViewGroup)findViewById(R.id.library_pinned_bar);clearPinned();
            if(codeReady){
                if(!inline){
                    bindFullWidthDock(bar,codeReadyFooter(this));
                    moveDecisionInlineIfCrowded(()->notifyItemChanged(0));
                }
                return;
            }
            if(offerCurrent()){
                if(getResources().getConfiguration().fontScale<1.5f)return;
                final var decision=new LinearLayout(PrivateLibraryActivity.this);
                decision.setOrientation(LinearLayout.VERTICAL);
                final List<View> actions=new ArrayList<>();
                collectDecision(actions);
                if(!compactOffer())actions.add(button(R.id.library_cancel,android.R.string.cancel,session::cancel));
                for(final var action:actions){
                    if(action instanceof MaterialButton control){
                        control.setInsetTop(0);control.setInsetBottom(0);
                        control.setPaddingRelative(dp(12),dp(5),dp(12),dp(5));
                        if(action.getId()==R.id.library_cancel && !zorro())styleOfferSecondary(control);
                    }
                    decision.addView(action);
                }
                inlineViews.clear();
                inline=false;
                bindFullWidthDock(bar,decision);
                return;
            }
            if(inline)return;
            if(composer!=null){
                final View actions=composerActions();
                bindFullWidthDock(bar,actions);
                moveDecisionInlineIfCrowded(()->{inlineViews.add(actions);notifyItemInserted(baseCount());});
                return;
            }
            if(receivedFile()){
                if(!zorro() || compactCancelledCopy())bindReceivedSave(bar);
                return;
            }
            final List<View> views=new ArrayList<>();final int title=collectDecision(views);
            if(views.isEmpty())return;
            ((TextView)findViewById(R.id.library_pinned_title)).setText(title);
            if(mode==PrivateLibrarySession.State.OPAQUE){
                final var params=new ConstraintLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT);
                params.startToStart=params.endToEnd=params.bottomToBottom=ConstraintLayout.LayoutParams.PARENT_ID;
                params.topToBottom=R.id.library_pinned_title;
                params.matchConstraintMaxWidth=getResources().getDimensionPixelSize(R.dimen.library_reading_max);
                bar.addView(views.get(0),params);
            }else{
                final int[] ids=new int[views.size()];
                for(int i=0;i<ids.length;i++){final var v=views.get(i);v.setLayoutParams(new ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT));bar.addView(v);ids[i]=v.getId();}
                ((androidx.constraintlayout.helper.widget.Flow)findViewById(R.id.library_pinned_flow)).setReferencedIds(ids);
            }
            bar.setVisibility(View.VISIBLE);
            // Use the measured list viewport, not a screen-size guess: a large-font dock or IME
            // can otherwise leave less room than even one useful content row. Move the existing
            // actions without rebuilding the adapter, draft or current text selection.
            moveDecisionInlineIfCrowded(()->{
                decisionTitle=title;inlineViews.addAll(views);notifyItemInserted(baseCount());
            });
        }
        private void bindReceivedSave(ViewGroup bar){
            final var saveRow=new LinearLayout(PrivateLibraryActivity.this);
            saveRow.setOrientation(LinearLayout.VERTICAL);
            if(!compactCancelledCopy())saveRow.addView(LibraryViews.line(PrivateLibraryActivity.this,getString(R.string.live_save_folder_hint),14,false,true));
            final var save=receivedSave();
            if(compactCancelledCopy())((LinearLayout.LayoutParams)save.getLayoutParams()).topMargin=0;
            saveRow.addView(save);
            bindFullWidthDock(bar,saveRow);
            moveDecisionInlineIfCrowded(()->notifyItemChanged(0));
        }
        private void bindFullWidthDock(ViewGroup bar,View contents){
            final var params=new ConstraintLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT);
            params.startToStart=params.endToEnd=params.topToTop=params.bottomToBottom=ConstraintLayout.LayoutParams.PARENT_ID;
            params.matchConstraintMaxWidth=getResources().getDimensionPixelSize(R.dimen.library_reading_max);
            bar.addView(contents,params);
            findViewById(R.id.library_pinned_title).setVisibility(View.GONE);
            bar.setVisibility(View.VISIBLE);
        }
        private void moveDecisionInlineIfCrowded(Runnable move){
            viewportListener=()->{
                if(crowdedViewport())rows.post(()->{
                    if(adapter!=this || inline || !sameOperation() || !crowdedViewport())return;
                    stopViewportObservation();
                    inline=true;clearPinned();move.run();
                });
            };
            rows.getViewTreeObserver().addOnGlobalLayoutListener(viewportListener);
        }
        private void inlineDecision(Holder h){
            if(composer!=null){h.add(composerActions());return;}
            final var title=text(getString(decisionTitle));title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);h.texts.add(title);h.body.addView(title);
            // Recreate these views on each bind: recycling clears holder text and would
            // otherwise leave reused action buttons blank when the user scrolls back.
            final List<View> actions=new ArrayList<>();collectDecision(actions);
            for(final var v:actions){
                final var params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);params.topMargin=dp(8);v.setLayoutParams(params);h.add(v);
            }
        }
        void bindLibraryWarnings(){
            if(mode!=PrivateLibrarySession.State.LIBRARY && mode!=PrivateLibrarySession.State.UNAVAILABLE && checking==null)return;
            final var cards=new ArrayList<LibraryWarnings.Card>();
            if(lost || (checking==null?session.recoveredDecision:checking.recoveredDecision()))cards.add(new LibraryWarnings.Card(R.string.library_warning_lost_title,
                getText(R.string.library_lost),true));
            final boolean listed=mode==PrivateLibrarySession.State.LIBRARY || checking!=null;
            if(listed)cards.add(scanWarning(true,true));
            if(session.notice!=PrivateLibrarySession.Notice.NONE || mode==PrivateLibrarySession.State.UNAVAILABLE){
                final CharSequence message=mode==PrivateLibrarySession.State.UNAVAILABLE?unavailableReason():noticeBody();
                final int title=switch(session.notice){
                    case ARCHIVE_SETTING, ARCHIVE_CHANGED, ARCHIVE_LIMIT, ARCHIVE_TEXT, ARCHIVE_ITEMS -> R.string.size_archive_title;
                    case FILE_LIMIT, ARCHIVE_SIZE -> R.string.library_warning_file_limit_title;
                    case NONE, CAPABILITY -> R.string.library_unavailable_title;
                    case STORAGE -> R.string.library_warning_storage_title;
                    case PROVIDER -> R.string.library_import_failed_title;
                    case CANCELLED -> R.string.library_action_cancelled_title;
                    case COPY_CANCELLED -> R.string.live_copy_cancelled;
                    case CLEANUP -> R.string.library_cleanup_still_pending;
                    case LIMIT, POST_LIMIT, LIMITS_CHANGED -> R.string.size_limits;
                    case LOW_SPACE -> R.string.library_low_space_title;
                    case FORMAT, SOURCE -> R.string.library_check_content_title;
                };
                cards.add(new LibraryWarnings.Card(title,message,true));
            }
            final var status=checking==null?session.status:checking.status();
            if(status!=null && listed){
                if(status.tombstones()>0)cards.add(new LibraryWarnings.Card(R.string.library_pending_cleanup_title,
                    getString(R.string.library_pending_cleanup,status.tombstones()),true));
                if(status.keptItemLimitReached())cards.add(new LibraryWarnings.Card(R.string.library_warning_capacity_title,
                    getText(R.string.library_warning_capacity_body),true));
            }
            libraryWarningRow=warningRow(WarningScope.LIBRARY,cards,()->checking==null && session.state==mode,View.NO_ID);
            if(libraryWarningRow!=null){
                final var parent=(ViewGroup)rows.getParent();
                parent.addView(libraryWarningRow,parent.indexOfChild(rows));
            }
        }
        private void addFileScanWarnings(Holder holder,WarningScope scope,List<LibraryWarnings.Card> warnings){
            holder.add(fileScanWarnings(scope,warnings,this::actionCurrent));
        }
        private void header(Holder h){
            if(mode==PrivateLibrarySession.State.LIBRARY || checking!=null){libraryHeader(h);return;}
            if(mode==PrivateLibrarySession.State.UNAVAILABLE){
                h.add(cleanupCard(R.string.library_unavailable_title,unavailableReason(),true));
                return;
            }
            if(openingLive!=PrivateLibrarySession.LiveOpening.NONE){workingHeader(h);return;}
            final var message=notice();
            if(!message.isEmpty() && !(receivedFile() && session.notice==PrivateLibrarySession.Notice.COPY_CANCELLED))
                showNotice(h,message);
            if(mode==PrivateLibrarySession.State.WORKING || mode==PrivateLibrarySession.State.OPENING){workingHeader(h);return;}
            final String shareableCode=mode==PrivateLibrarySession.State.LIVE?session.shareableSendCode():"";
            if(!shareableCode.isEmpty()){sendCodeReady(h,shareableCode);return;}
            if(mode==PrivateLibrarySession.State.CHOICE || mode==PrivateLibrarySession.State.SELECT)
                addFileScanWarnings(h,WarningScope.CONTENT,List.of(scanWarning(true,false)));
            final var status=session.status;
            if(status!=null && !receivedFile() && mode!=PrivateLibrarySession.State.LIVE
                && mode!=PrivateLibrarySession.State.POST && mode!=PrivateLibrarySession.State.RAW){
                if(mode!=PrivateLibrarySession.State.SELECT && mode!=PrivateLibrarySession.State.CHOICE)
                    h.text(getString(R.string.library_quota,status.pending(),status.kept(),status.items()));
                if(status.tombstones()>0)h.text(getString(R.string.library_pending_cleanup,status.tombstones()));
            }
            switch(mode){
                case CHOICE->{
                    final boolean z=zorro();
                    final var card=LibraryViews.card(PrivateLibraryActivity.this,true);
                    final var question=LibraryViews.line(PrivateLibraryActivity.this,getString(R.string.library_choice_title),z?22:20,!z,false);question.setAccessibilityHeading(true);
                    if(z)question.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));card.addView(question);
                    if(z){card.addView(LibraryViews.line(PrivateLibraryActivity.this,getString(R.string.composer_notice),15,false,false));
                        card.addView(button(R.id.library_choose_post,R.string.library_choose_post,session::selectSaved));
                        card.addView(button(R.id.library_choose_raw,R.string.library_choose_raw,session::previewRaw));
                        card.addView(LibraryViews.line(PrivateLibraryActivity.this,getString(R.string.library_choose_raw_desc),14,false,true));
                        card.addView(button(R.id.library_delete,R.string.library_delete_pending,session::delete));}
                    h.add(card);
                    if(!z){h.note(R.string.composer_notice,false);
                        choice(h,R.id.library_choose_post,R.string.library_choose_post,R.string.library_choose_post_desc,icon(R.drawable.b_ic_edit,R.drawable.e_ic_edit),false,session::selectSaved);
                        choice(h,R.id.library_choose_raw,R.string.library_choose_raw,R.string.library_choose_raw_desc,icon(R.drawable.b_ic_offline,R.drawable.e_ic_offline),true,session::previewRaw);}
                    if(status!=null)h.action(R.id.library_preview_storage_details,R.string.library_storage_title,PrivateLibraryActivity.this::showPreviewStorage);
                }
                case SELECT->{
                    h.add(composer.guidance());
                    final var selection=composer.chapter(R.string.composer_selection);
                    selection.addView(proseLine(getString(R.string.library_count,selected,availableItems),15,true));
                    if(selected==0 && availableItems>0)selection.addView(proseLine(getString(R.string.composer_empty),15,false));
                    h.add(selection);
                }
                case POST->postReview(h);
                case RAW->rawHeader(h);
                case LIVE->liveHeader(h);
                case OPAQUE->{
                    final var context=PrivateLibraryActivity.this;
                    final var file=LibraryViews.card(context,false);
                    if(receivedFile() && zorro())file.setBackgroundResource(R.drawable.e_bg_panel);
                    if(compactCancelledCopy()){
                        file.setPadding(dp(11),dp(7),dp(11),dp(7));
                        ((LinearLayout.LayoutParams)file.getLayoutParams()).topMargin=dp(8);
                    }
                    file.addView(offerLine(getText(session.localFile()?R.string.live_local_file_ready:
                        compactCancelledCopy()?R.string.live_file_still_here:R.string.live_received_local_title),16,!compactCancelledCopy(),false,0));
                    final var name=LibraryViews.line(context,session.liveFileName,15,true,false);
                    name.setTypeface(android.graphics.Typeface.MONOSPACE,android.graphics.Typeface.BOLD);
                    final var size=LibraryViews.line(context,getString(R.string.live_bytes,session.item.length()),15,false,true);
                    if(receivedFile() && !compactCancelledCopy()){
                        file.addView(LibraryViews.line(context,getText(R.string.live_unverified_filename),14,false,true));
                        file.addView(name);
                        file.addView(LibraryViews.line(context,getText(R.string.live_verified_size),14,false,true));
                        file.addView(size);
                    }else{
                        if(receivedFile()){
                            name.setContentDescription(getString(R.string.live_unverified_filename)+", "+session.liveFileName);
                            size.setContentDescription(getString(R.string.live_verified_size)+", "+getString(R.string.live_bytes,session.item.length()));
                        }
                        file.addView(name);
                        file.addView(size);
                    }
                    h.add(file);
                    if(receivedFile()){
                        final var cards=new ArrayList<LibraryWarnings.Card>();
                        if(session.notice==PrivateLibrarySession.Notice.COPY_CANCELLED)
                            cards.add(new LibraryWarnings.Card(R.string.live_copy_cancelled,getText(R.string.live_copy_cancelled_detail),true));
                        cards.add(new LibraryWarnings.Card(R.string.live_received_scan_title,getText(R.string.live_received_short_risk),true));
                        addFileScanWarnings(h,WarningScope.RECEIVED,cards);
                        receivedLimits(h);
                        final var scope=LibraryViews.card(PrivateLibraryActivity.this,false);
                        scope.setPadding(dp(11),dp(8),dp(11),dp(9));
                        if(compactCancelledCopy())((LinearLayout.LayoutParams)scope.getLayoutParams()).topMargin=dp(8);
                        scope.addView(offerLine(getText(R.string.live_received_opaque_title),15,true,false,0));
                        scope.addView(offerLine(getText(R.string.live_received_opaque_body),15,false,false,3));
                        h.add(scope);
                    }else addFileScanWarnings(h,WarningScope.CONTENT,List.of(scanWarning(true,false)));
                    if(session.opaqueSaved())h.text(R.string.live_saved);
                    if(receivedFile())receivedFileActions(h);
                }
                default->{}
            }
        }
        private void showNotice(Holder h,String message){
            final var context=PrivateLibraryActivity.this;
            final View status=receivedFile() && zorro()
                ?LibraryViews.receivedSpeech(context,LibraryViews.line(context,message,15,false,false),session.notice!=PrivateLibrarySession.Notice.NONE)
                :note(message,true);
            status.setId(R.id.library_info);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            h.add(status);
        }
        private void receivedLimits(Holder h){
            final var panel=LibraryViews.card(PrivateLibraryActivity.this,false);
            panel.setPadding(0,0,0,0);
            if(compactCancelledCopy())((LinearLayout.LayoutParams)panel.getLayoutParams()).topMargin=dp(8);
            final var status=session.status;
            final String quota=status==null?"":getString(R.string.library_quota,status.pending(),status.kept(),status.items())+"\n\n";
            final var details=LibraryViews.line(PrivateLibraryActivity.this,
                quota+getString(R.string.library_received_validation)+"\n\n"+getString(R.string.library_private_notice),15,false,false);
            details.setPadding(dp(12),dp(4),dp(12),dp(10));
            final var disclosure=button(R.id.library_limits,R.string.library_limits,()->{});
            disclosure.setStrokeWidth(0);
            disclosure.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
            disclosure.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this,R.attr.purlText));
            disclosure.setIconTint(disclosure.getTextColors());
            disclosure.setInsetTop(0);disclosure.setInsetBottom(0);
            ((LinearLayout.LayoutParams)disclosure.getLayoutParams()).topMargin=0;
            final Runnable update=()->{
                details.setVisibility(limitsOpen?View.VISIBLE:View.GONE);
                disclosure.setIconResource(icon(limitsOpen?R.drawable.b_ic_expand_less:R.drawable.b_ic_expand_more,
                    limitsOpen?R.drawable.e_ic_expand_less:R.drawable.e_ic_expand_more));
                disclosure.setStateDescription(getString(limitsOpen?R.string.design_disclosure_expanded:R.string.design_disclosure_collapsed));
            };
            disclosure.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            disclosure.setOnClickListener(v->{if(current() && v.isAttachedToWindow()){limitsOpen=!limitsOpen;update.run();}});
            panel.addView(disclosure);panel.addView(details);
            update.run();
            h.add(panel);
        }
        private MaterialButton fileAction(int id,int label,Runnable click,int overlay){
            final var action=PrivateLibraryActivity.this.button(id,label,()->{
                if(adapter==this && actionCurrent())click.run();
            },overlay);
            if(compactCancelledCopy()){
                action.setInsetTop(0);action.setInsetBottom(0);
                ((LinearLayout.LayoutParams)action.getLayoutParams()).topMargin=dp(2);
            }
            return action;
        }
        private MaterialButton receivedSave(){
            final int overlay=zorro()?R.style.E_ThemeOverlay_Btn_Primary:R.style.B_ThemeOverlay_BtnFilled;
            return fileAction(R.id.live_save,R.string.live_save,PrivateLibraryActivity.this::exportOpaque,overlay);
        }
        private void receivedFileActions(Holder h){
            final var context=PrivateLibraryActivity.this;
            if(zorro() && !compactCancelledCopy()){
                h.add(getLayoutInflater().inflate(R.layout.e_received_file_save_guidance,h.body,false));
                h.add(receivedSave());
            }else if(inline){
                h.add(LibraryViews.line(context,getString(R.string.live_save_folder_hint),14,false,true));
                h.add(receivedSave());
            }

            final int panelStyle=zorro()?R.style.E_ThemeOverlay_Btn_Outlined:R.style.B_ThemeOverlay_BtnOutlined;
            final var send=fileAction(R.id.live_send,R.string.live_send,()->session.openLive(false),panelStyle);
            if(!zorro())send.setBackgroundTintList(getColorStateList(R.color.b_surface));
            h.add(send);

            final var discard=fileAction(R.id.library_delete,R.string.library_delete_pending,session::delete,
                zorro()?R.style.E_ThemeOverlay_Btn_Danger:R.style.B_ThemeOverlay_BtnOutlined);
            if(!zorro())paintClearOutlinedDiscard(discard);
            h.add(discard);
            if(zorro()){
                final var close=fileAction(R.id.library_received_close,R.string.close,context::back,panelStyle);
                close.setIconResource(R.drawable.e_ic_close);
                close.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
                h.add(close);
            }
        }
        /**
         * Work in progress: the status card (glyph, dashed no-estimate track, reason, Cancel inside), then what the session already knows,
         * read-only: Import gated with its reason, the last listed Kept items and the last Storage status. Nothing here is an action
         * except Cancel, and nothing is fabricated: absent status or an empty list simply shows nothing.
         */
        private void workingHeader(Holder h){
            final boolean closing=session.cancelling();
            if(openingLive!=PrivateLibrarySession.LiveOpening.NONE){
                final View cancel=session.committing()?null:button(R.id.library_cancel,android.R.string.cancel,session::cancel);
                final int title=closing?R.string.library_closing
                    :openingLive==PrivateLibrarySession.LiveOpening.RECEIVE
                        ?R.string.live_opening_receive:R.string.live_opening_send;
                h.add(LibraryViews.workingCard(PrivateLibraryActivity.this,getString(title),
                    getString(R.string.library_working_no_estimate),cancel,false));
                return;
            }
            View cancel=null;
            if(!session.committing())cancel=button(R.id.library_cancel,R.string.library_cancel,session::cancel);
            h.add(LibraryViews.workingCard(PrivateLibraryActivity.this,getString(closing?R.string.library_closing:R.string.library_working),getString(R.string.library_working_no_estimate),cancel));
            final var later=button(R.id.library_import,R.string.library_import,()->{});setActionEnabled(later,false,DisabledActionStyle.Kind.LATER);
            ((LinearLayout.LayoutParams)later.getLayoutParams()).topMargin=dp(16);h.add(later);
            final var reason=LibraryViews.statusLine(PrivateLibraryActivity.this,icon(R.drawable.b_ic_hourglass,R.drawable.e_ic_wait),getString(R.string.library_working_import_waits));
            reason.setTypeface(android.graphics.Typeface.DEFAULT);reason.setTextSize(14);reason.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this,R.attr.purlMuted));h.add(reason);
            if(!session.items.isEmpty())h.add(catalogEntry(session.items.size(),false));
            final var status=session.status;
            if(status!=null)h.add(LibraryViews.quotaCard(PrivateLibraryActivity.this,status));
        }
        private View storageCard(OwnedLibraryClient.Status status,boolean retry){
            final var card=LibraryViews.quotaCard(PrivateLibraryActivity.this,status);
            if(retry)card.addView(retryCleanup(R.string.library_refresh));
            return card;
        }
        private View retryCleanup(int label){
            return button(R.id.library_retry_cleanup,label,()->{
                if(!current())return;
                if(session.canRetryCleanup()){lost=false;session.reload();}
                else if(session.state==PrivateLibrarySession.State.LIBRARY && !session.busy)render();
            });
        }
        private View catalogEntry(int count,boolean enabled){
            final String label=count==1?getString(R.string.library_catalog_one):getString(R.string.library_catalog_all,count);
            final var entry=button(R.id.library_kept_card,R.string.library_kept_items,this::showCatalog);
            LibraryViews.display(entry,label);
            entry.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
            entry.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this,R.attr.purlText));
            entry.setIconTint(entry.getTextColors());
            entry.setIconResource(icon(R.drawable.b_ic_chevron_right,R.drawable.e_ic_chevron_right));
            entry.setIconGravity(MaterialButton.ICON_GRAVITY_END);
            setActionEnabled(entry,enabled,DisabledActionStyle.Kind.LATER);
            return entry;
        }
        private void showCatalog(){
            if(!libraryCurrent() || session.items.isEmpty() || !isSafeContext(PrivateLibraryActivity.this))return;
            dismissConfirmation();
            final var content=new LibraryCatalog(PrivateLibraryActivity.this,catalog,session.items,
                item->getString(R.string.library_item_title,kind(item),item.id()),
                PrivateLibraryActivity.this::itemMeta,PrivateLibraryActivity.this::itemGlyph,item->{
                    if(!current() || !isSafeContext(PrivateLibraryActivity.this))return;
                    returnToCatalog=true;
                    dismissConfirmation();
                    session.open(item);
                });
            final var dialog=dialogBuilder().setCustomTitle(pinnedScreenTitle(R.string.library_kept_items))
                .setView(content).setNegativeButton(R.string.close,null).create();
            confirmation=dialog;
            dialog.setOnDismissListener(d->{if(d==confirmation)confirmation=null;});
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                |android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            ScreenCapturePolicy.showDialog(dialog,PrivateLibraryActivity.this);
            final var close=dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
            close.setId(R.id.library_catalog_close);
            LibraryViews.closeGlyph(PrivateLibraryActivity.this,close);
            insetDecisionDialog(dialog);
        }
        private void landingAction(Holder h,int id,int label,int hint,int glyph,Runnable click){
            final var row=LibraryViews.itemRow(PrivateLibraryActivity.this,glyph,false,getString(label),
                hint==0 || zorro()?"":getString(hint),true,()->{if(checking==null && current() && !rendering && isSafeContext(PrivateLibraryActivity.this))click.run();});
            row.setMinimumHeight(dp(zorro()?48:56));
            row.setId(id);
            if(checking!=null)LibraryViews.disableLandingRow(row);
            h.add(row);
        }
        private LinearLayout cleanupCard(int title,CharSequence reason,boolean unavailable){
            final var c=PrivateLibraryActivity.this;
            final var card=LibraryViews.card(c,false);
            card.setId(R.id.library_cleanup_status);
            card.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            if(title!=0){
                final boolean compact=getResources().getConfiguration().fontScale>=1.5f;
                final var heading=LibraryViews.line(c,getText(title),zorro()?(unavailable?(compact?16:18):19):17,true,false);
                if(zorro())heading.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));
                heading.setAccessibilityHeading(true);
                if(zorro() && unavailable){
                    heading.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
                    heading.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                    card.addView(LibraryViews.warningHeading(c,heading));
                }else card.addView(heading);
            }
            if(reason!=null)card.addView(LibraryViews.line(c,reason,15,false,false));
            return card;
        }
        private View checkedStatus(){
            final var c=PrivateLibraryActivity.this;
            if(zorro())return cleanupCard(R.string.library_cleanup_checked,getText(R.string.library_no_cleanup_pending),false);
            final var status=new LinearLayout(c);
            status.setId(R.id.library_cleanup_status);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            status.setLayoutParams(LibraryViews.match(c,12));
            status.setGravity(android.view.Gravity.CENTER_VERTICAL);
            status.setPadding(dp(14),dp(10),dp(14),dp(10));
            final var background=new android.graphics.drawable.GradientDrawable();
            background.setColor(getColor(R.color.b_surface_container));
            background.setCornerRadius(dp(12));
            status.setBackground(background);
            final var check=new ImageView(c);
            check.setImageResource(R.drawable.b_ic_check_circle);
            check.setImageTintList(getColorStateList(R.color.b_on_bg));
            check.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final var iconParams=new LinearLayout.LayoutParams(dp(20),dp(20));
            iconParams.setMarginEnd(dp(10));
            status.addView(check,iconParams);
            final var labels=new LinearLayout(c);
            labels.setOrientation(LinearLayout.VERTICAL);
            final var heading=offerLine(getText(R.string.library_cleanup_checked),15,true,false,0);
            heading.setAccessibilityHeading(true);
            heading.setTextColor(getColor(R.color.b_on_bg));
            labels.addView(heading);
            final var detail=offerLine(getText(R.string.library_no_cleanup_pending),14,false,false,3);
            detail.setTextColor(getColor(R.color.b_on_bg));
            labels.addView(detail);
            status.addView(labels,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
            return status;
        }
        private boolean libraryCleanupStatus(Holder h,boolean canRetry){
            final var c=PrivateLibraryActivity.this;
            if(checking!=null){
                final var card=cleanupCard(R.string.library_checking_cleanup,null,false);
                LibraryViews.appendWorkingProgress(c,card,getText(R.string.library_working_no_estimate),
                        session.committing()?null:button(R.id.library_cancel,R.string.library_cancel,session::cancel));
                h.add(card);
                return false;
            }
            final var status=session.status;
            switch(session.cleanupOutcome){
                case CHECKED->h.add(checkedStatus());
                case PENDING->{
                    if(status!=null)h.add(cleanupCard(R.string.library_cleanup_still_pending,
                            getString(R.string.library_pending_cleanup,status.tombstones()),false));
                }
                case REFUSED->h.add(cleanupCard(status!=null && status.tombstones()>0?R.string.library_cleanup_still_pending:0,
                        noticeBody(session.cleanupRefusal),false));
                case TRANSFER_FAILED->{
                    final var card=cleanupCard(R.string.library_transfer_failed,getText(R.string.library_cleanup_error),false);
                    if(canRetry)card.addView(retryCleanup(R.string.library_check_cleanup));
                    h.add(card);
                    return canRetry;
                }
                default->{}
            }
            return false;
        }
        private void libraryHeader(Holder h){
            final boolean comic=zorro();
            if(comic){
                final var guide=neutralSpeech(offerLine(getText(R.string.library_landing_guide),15,false,false,0),
                        false,R.drawable.library_zorro_padlock,false);
                guide.setStackedProseInsets(dp(8),dp(5));
                h.add(guide);
            }
            final boolean canRetry=checking==null && session.canRetryCleanup();
            // Keep Clear's action targets stable through checking and completion.
            boolean retryInStatus=comic && libraryCleanupStatus(h,canRetry);
            landingAction(h,R.id.library_import,R.string.library_import,R.string.library_import_hint,
                icon(R.drawable.b_ic_upload,R.drawable.e_ic_upload),PrivateLibraryActivity.this::picker);
            landingAction(h,R.id.live_receive,R.string.live_entry_receive,R.string.library_receive_hint,
                icon(R.drawable.b_ic_download,R.drawable.e_ic_download),()->session.openLive(true));
            final int keptCount=checking==null?session.items.size():checking.keptCount();
            landingAction(h,R.id.library_send_kept,R.string.live_entry_send,keptCount==0?R.string.live_choose_file:R.string.library_send_hint,
                icon(R.drawable.b_ic_send,R.drawable.e_ic_send),PrivateLibraryActivity.this::showSendChooser);
            if(!comic){
                landingAction(h,R.id.library_refresh,canRetry?R.string.library_refresh:R.string.library_refresh_list,0,
                    R.drawable.b_ic_refresh,()->{lost=false;session.reload();});
                retryInStatus=libraryCleanupStatus(h,canRetry);
            }
            if(keptCount==0){
                final var empty=LibraryViews.card(PrivateLibraryActivity.this,false);
                empty.addView(LibraryViews.line(PrivateLibraryActivity.this,getText(R.string.library_catalog_empty),15,false,true));
                h.add(empty);
            }else h.add(catalogEntry(keptCount,checking==null));
            final var status=checking==null?session.status:checking.status();
            if(status!=null)h.add(storageCard(status,canRetry && !retryInStatus));
        }
        /** Clear's choice card: tonal disc, title, one-line description and trailing chevron; the id and action are the session's. */
        private void choice(Holder h,int id,int label,int description,int iconRes,boolean warn,Runnable click){
            final var row=LibraryViews.itemRow(PrivateLibraryActivity.this,iconRes,warn,getString(label),getString(description),false,()->{if(!rendering && isSafeContext(PrivateLibraryActivity.this) && actionCurrent())click.run();});
            row.setId(id);h.add(row);
        }
        private void metadata(Holder h,int label,String value){h.label(label);h.text(value.isEmpty()?getString(R.string.library_absent):value);}
        private void selection(Holder h,int index){
            final var value=session.draft.selections().get(index);
            final var up=button(R.id.library_move_up,R.string.library_up,()->session.move(index,index-1));
            final var down=button(R.id.library_move_down,R.string.library_down,()->session.move(index,index+1));
            final var remove=button(R.id.library_remove,R.string.library_remove,()->session.remove(index));
            up.setTag(index);down.setTag(index);remove.setTag(index);
            up.setEnabled(index>0);down.setEnabled(index<selected-1);
            final var tools=composer.tools(index+1,up,down,remove);
            if(zorro()){
                h.body.setBackgroundResource(R.drawable.e_bg_panel);
                h.add(tools);
            }
            if(value.image())h.text(getString(R.string.composer_image,index+1));
            else {
                final var input=edit(R.id.library_selected_text,R.string.composer_selection,session.textEdits.get(index),32768,v->{
                    if(!session.textChanged(index,v))((EditText)h.body.findViewById(R.id.library_selected_text)).setError(getString(R.string.library_format_error));
                });
                input.setTag(index);
                input.setContentDescription(getString(R.string.composer_text,index+1));
                input.setMaxLines(8);
                h.add(fieldRoot(input));
            }
            if(!zorro())h.add(tools);
        }
        private void candidate(Holder h,int index){
            final var value=session.draft.candidates().get(index);
            if(value.text()!=null){
                final var input=new EditText(PrivateLibraryActivity.this);input.setId(R.id.library_candidate);input.setTag(index);
                input.setText(value.text());input.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this, R.attr.purlText));input.setTextSize(16);input.setSaveEnabled(false);
                input.setKeyListener(null);input.setTextIsSelectable(true);input.setFocusable(true);input.setFocusableInTouchMode(true);input.setCursorVisible(false);
                input.setCustomSelectionActionModeCallback(LOCAL_SELECTION);input.setContentDescription(getString(R.string.composer_candidate,index+1));h.add(input);
                final var add=button(R.id.library_add_range,R.string.library_add_range_short,()->session.addRange(index,input.getSelectionStart(),input.getSelectionEnd()));candidateButton(h,add,index,R.string.library_add_range);
            } else if(value.image()){
                h.text(getString(R.string.library_image_description,value.width(),value.height()));final var add=button(R.id.library_add_image,R.string.library_add_image,()->session.addImage(index));candidateButton(h,add,index,R.string.library_add_image);
            } else h.text(R.string.library_image_omitted);
        }
        private void candidateButton(Holder h,MaterialButton add,int index,int description){
            add.setIconResource(icon(R.drawable.b_ic_add,R.drawable.e_ic_add));
            add.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            add.setIconTint(add.getTextColors());
            add.setContentDescription(getString(R.string.composer_action,getString(description),index+1));
            add.setTag(index);
            h.add(add);
        }
        private void postReview(Holder h){
            final var context=PrivateLibraryActivity.this;
            final int recordCount=session.description.records().size();
            if(zorro())h.add(neutralSpeech(offerLine(getText(recordCount>1?R.string.library_post_guide:
                R.string.library_post_guide_one),15,false,false,0),false,R.drawable.settings_zorro_calm,false));
            final var summary=LibrarySummary.of(session.description);
            final String state=getString(session.kept?R.string.library_kept:R.string.library_stamp_pending);
            final String bytes=getString(R.string.live_bytes,session.item.length());
            h.add(LibraryViews.line(context,state+" · "+bytes+(summary==null?"":" · "+summaryText(summary)),14,false,true));
            final var card=reviewPanel();
            final var heading=LibraryViews.section(context,getString(R.string.library_record,session.page+1,recordCount));
            heading.setPadding(0,0,0,dp(6));
            if(!zorro())heading.setTextColor(heading.getContext().getColor(R.color.b_on_bg));
            card.addView(heading);
            addRecord(card);
            if(recordCount>1){
                final var previous=button(R.id.library_previous,R.string.library_previous,()->session.turn(session.page-1));
                final var next=button(R.id.library_next,R.string.library_next,()->session.turn(session.page+1));
                setActionEnabled(previous,session.page>0,DisabledActionStyle.Kind.LATER);
                setActionEnabled(next,session.page+1<recordCount,DisabledActionStyle.Kind.LATER);
                previous.setIconResource(icon(R.drawable.b_ic_arrow_back,R.drawable.e_ic_arrow_back));
                next.setIconResource(icon(R.drawable.b_ic_chevron_right,R.drawable.e_ic_chevron_right));
                card.addView(actionPair(previous,next));
            }
            h.add(card);
            h.add(attribution());
            addFileScanWarnings(h,WarningScope.CONTENT,List.of(new LibraryWarnings.Card(R.string.live_received_scan_title,
                getString(R.string.library_warning_risk)+"\n\n"+getString(R.string.library_warning_selected_post),true)));
            final var actions=zorro()?h.body:LibraryViews.card(context,false);
            final var actionHeading=LibraryViews.section(context,getText(R.string.library_actions));
            if(!zorro()){
                actionHeading.setTextColor(getColor(R.color.b_on_bg));
                actionHeading.setPadding(0,0,0,dp(4));
            }
            h.addTo(actions,actionHeading);
            final var keep=button(R.id.library_keep,session.kept?R.string.library_kept:R.string.library_keep,session::keep);
            setActionEnabled(keep,!session.kept,DisabledActionStyle.Kind.DONE);
            final var discard=button(R.id.library_delete,session.kept?R.string.library_delete:R.string.library_delete_pending,context::delete);
            if(!zorro()){
                final var tone=discard.getTextColors();
                discard.setStrokeWidth(dp(1));discard.setStrokeColor(tone);
            }
            h.addTo(actions,actionPair(keep,discard));
            addPostAction(h,actions,R.id.live_send,R.string.live_send,()->session.openLive(false));
            if(session.original!=null)addPostAction(h,actions,R.id.library_edit,R.string.library_edit,session::selectSaved);
            addPostAction(h,actions,R.id.library_preview_storage_details,R.string.library_preview_storage_details,context::showPreviewStorage);
            if(!zorro())h.add(actions);
            else{
                final var close=button(R.id.library_received_close,R.string.close,context::back);
                close.setIconResource(R.drawable.e_ic_close);
                close.setStrokeWidth(dp(2));
                close.setBackgroundTintList(getColorStateList(R.color.e_surface));
                h.add(close);
            }
        }

        private void addPostAction(Holder h,LinearLayout actions,int id,int label,Runnable click){
            final var control=button(id,label,click);
            control.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this,R.attr.purlText));
            control.setIconTint(control.getTextColors());
            if(zorro()){
                control.setStrokeWidth(dp(1));
                control.setBackgroundTintList(android.content.res.ColorStateList.valueOf(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this,R.attr.purlBackground)));
            }
            h.addTo(actions,control);
        }

        private View actionPair(View first,View second){
            final var configuration=getResources().getConfiguration();
            final boolean stacked=configuration.fontScale>=1.5f && configuration.screenWidthDp<440;
            final var pair=new LinearLayout(PrivateLibraryActivity.this);
            pair.setOrientation(stacked?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            pair.setBaselineAligned(false);
            pair.setLayoutParams(LibraryViews.match(PrivateLibraryActivity.this,4));
            for(final var action:List.of(first,second)){
                final var params=new LinearLayout.LayoutParams(stacked?ViewGroup.LayoutParams.MATCH_PARENT:0,
                    stacked?ViewGroup.LayoutParams.WRAP_CONTENT:ViewGroup.LayoutParams.MATCH_PARENT,stacked?0:1);
                if(action==second){if(stacked)params.topMargin=dp(4);else params.setMarginStart(dp(8));}
                pair.addView(action,params);
            }
            return pair;
        }

        private View attribution(){
            final var context=PrivateLibraryActivity.this;
            final var panel=LibraryViews.metadata(context);
            panel.setPadding(zorro()?dp(10):0,0,zorro()?dp(10):0,0);
            if(!zorro()){
                panel.setBackground(null);
                addAttributionDivider(panel);
            }
            final var labels=new int[]{R.string.library_source,R.string.library_author,R.string.library_date};
            final var values=new String[]{session.description.source(),session.description.author(),session.description.date()};
            final var fields=new LinearLayout(context);
            fields.setOrientation(LinearLayout.VERTICAL);
            fields.setPadding(0,0,0,dp(8));
            for(int index=0;index<labels.length;index++){
                fields.addView(LibraryViews.line(context,getText(labels[index]),13,true,true));
                fields.addView(LibraryViews.line(context,values[index].isEmpty()?getString(R.string.library_absent):values[index],15,false,false));
            }
            fields.setVisibility(View.GONE);
            final var toggle=button(R.id.library_attribution,R.string.library_attribution,()->{});
            styleOfferSecondary(toggle);
            toggle.setInsetTop(0);toggle.setInsetBottom(0);
            toggle.setStrokeWidth(0);
            toggle.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
            toggle.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
            toggle.setIconGravity(MaterialButton.ICON_GRAVITY_END);
            final Runnable update=()->{
                final boolean open=fields.getVisibility()==View.VISIBLE;
                toggle.setIconResource(icon(open?R.drawable.b_ic_expand_less:R.drawable.b_ic_expand_more,
                    open?R.drawable.e_ic_expand_less:R.drawable.e_ic_expand_more));
                toggle.setStateDescription(getString(open?R.string.design_disclosure_expanded:R.string.design_disclosure_collapsed));
            };
            toggle.setOnClickListener(view->{
                if(!current() || !view.isAttachedToWindow())return;
                fields.setVisibility(fields.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
                update.run();
            });
            update.run();
            panel.addView(toggle,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
            panel.addView(fields);
            if(!zorro())addAttributionDivider(panel);
            return panel;
        }

        private void addAttributionDivider(LinearLayout panel){
            final var divider=new View(PrivateLibraryActivity.this);
            divider.setBackgroundColor(getColor(R.color.b_outline));
            divider.setAlpha(0.34f);
            divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            panel.addView(divider,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(1)));
        }

        private void addRecord(LinearLayout card){
            final var value=session.description.records().get(session.page);
            if(value.isText()){
                final var content=text(value.text());
                content.setId(R.id.library_record);
                content.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.NORMAL));
                card.addView(content);
                return;
            }
            if(session.picture==null){
                card.addView(button(R.id.library_image,R.string.library_display_image,()->session.turn(session.page)));
                return;
            }
            final var image=new ImageView(PrivateLibraryActivity.this);
            image.setId(R.id.library_image);
            image.setImageBitmap(session.picture.bitmap);
            final String description=getString(R.string.library_image_description,value.width(),value.height());
            image.setContentDescription(description);
            if(session.actualSize){
                final var scroll=new HorizontalScrollView(PrivateLibraryActivity.this);
                image.setLayoutParams(new ViewGroup.LayoutParams(value.width(),value.height()));
                scroll.addView(image);
                card.addView(scroll);
            }else{
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                image.setAdjustViewBounds(true);
                image.setMaxHeight(dp(360));
                card.addView(image,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            card.addView(LibraryViews.line(PrivateLibraryActivity.this,description,14,false,true));
            card.addView(button(R.id.library_image_size,session.actualSize?R.string.library_fit:R.string.library_actual_size,
                ()->{session.actualSize=!session.actualSize;render();}));
        }
        private void rawHeader(Holder h){renderRaw(h);}
    }
    private void addSendItem(Rows.Holder h){
        final var box=LibraryViews.card(this,false);
        box.addView(LibraryViews.section(this,kind(session.item)));
        box.addView(LibraryViews.line(this,offeredSendName(),15,false,false));
        box.addView(LibraryViews.line(this,getString(R.string.live_bytes,session.liveTotal),15,false,true));
        final var warnings=new ArrayList<LibraryWarnings.Card>();
        if(session.item.kind()==OwnedLibraryClient.Kind.RAW_PAGE)
            warnings.add(new LibraryWarnings.Card(R.string.library_raw_page,getText(R.string.library_raw_notice),false));
        warnings.add(sendScanWarning(true));
        box.addView(scanWarnings(WarningScope.SEND_SETUP,warnings,()->modeLive() && !session.liveReceive && !session.liveRunning,
            R.string.live_review_scan_title,R.string.live_review_scan_title));
        box.addView(offerLine(session.liveLimitAvailable?getString(R.string.live_limit_action,session.liveLimitMiB)
                :getString(R.string.size_send_repair),14,false,true,4));
        h.add(box);
    }
    private void sharingServersRow(Rows.Holder h){
        final var row=sharingServersAction();
        if(row!=null)h.add(row);
    }
    private View sharingServersAction(){
        final var servers=session.liveServers;if(servers==null)return null;
        final String line=getString(R.string.live_servers,servers.mailboxUrl(),(servers.fileRelay().host().contains(":")?"["+servers.fileRelay().host()+"]":servers.fileRelay().host()),servers.fileRelay().port());
        // The existing Sharing servers screen; the running session keeps the pair it was confirmed with.
        final var row=LibraryViews.itemRow(this,R.drawable.e_ic_server,false,getString(R.string.sharing_title),line,false,
            ()->{if(!rendering && isSafeContext(this))startActivity(new Intent(this,crypto.crab.app.purl.ui.SharingServersActivity.class));});
        row.setId(R.id.live_servers_open);return row;
    }
    private void sendCodeReady(Rows.Holder holder,String code){
        final boolean zorro=isZorro(this);
        final var guidance=offerLine("",15,false,false,0);
        guidance.setId(R.id.live_code_share_guidance);
        guidance.setText(android.text.TextUtils.expandTemplate(getText(R.string.live_code_share_guidance),
            getText(R.string.live_entry_receive)));
        if(zorro){
            final var speech=neutralSpeech(guidance,false);
            speech.setStackedProseTopInset(dp(8));
            holder.add(speech);
        }else{
            final var panel=reviewPanel();
            panel.addView(guidance);
            holder.add(panel);
        }

        holder.add(LibraryViews.transferStatus(this,TransferStatus.WAITING));
        holder.add(LibraryViews.routePill(this,session.liveTor));
        addShareableCode(holder,code);
        addActiveTransferDetails(holder);
        if(adapter.inline)holder.add(codeReadyFooter(adapter));
    }

    private void bindCodeReadyExpiry(TextView expiry){
        final long deadline=session.liveAbsoluteDeadline;
        if(deadline<=0){
            expiry.setVisibility(View.GONE);
            return;
        }
        final String label=expiryLabel(deadline);
        if(!android.text.TextUtils.equals(label,expiry.getText()))expiry.setText(label);
        expiry.setVisibility(View.VISIBLE);
    }

    private View codeReadyFooter(Rows owner){
        final var footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        final var expiry=offerLine("",14,false,false,0);
        expiry.setId(R.id.live_expiry);
        bindCodeReadyExpiry(expiry);
        footer.addView(expiry);
        final var cancel=owner.button(R.id.library_cancel,android.R.string.cancel,session::cancel);
        if(!isZorro(this)){
            final var accent=getColorStateList(R.color.b_primary);
            cancel.setBackgroundTintList(getColorStateList(R.color.b_surface));
            cancel.setStrokeColor(accent);
            cancel.setIconTint(accent);
            cancel.setTextColor(accent);
        }
        footer.addView(cancel);
        return footer;
    }
    private void addActiveTransferDetails(Rows.Holder holder){
        final boolean zorro=isZorro(this);
        final var details=new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setLayoutParams(LibraryViews.match(this,8));
        final var contents=LibraryViews.card(this,false);
        contents.setLayoutParams(LibraryViews.match(this,4));
        final var toggle=button(R.id.live_code_ready_details,R.string.live_code_ready_details,()->{});
        if(!zorro)toggle.setBackgroundTintList(getColorStateList(R.color.b_surface));
        final Runnable update=()->{
            final boolean open=session.liveCodeDetailsExpanded;
            contents.setVisibility(open?View.VISIBLE:View.GONE);
            toggle.setStateDescription(getString(open?R.string.design_disclosure_expanded:R.string.design_disclosure_collapsed));
            toggle.setIconResource(LibraryViews.icon(this,open?R.drawable.b_ic_expand_less:R.drawable.b_ic_expand_more,
                open?R.drawable.e_ic_expand_less:R.drawable.e_ic_expand_more));
            toggle.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_END);
            toggle.setIconTint(toggle.getTextColors());
        };
        final var owner=adapter;
        toggle.setOnClickListener(view->{
            if(rendering || !view.isAttachedToWindow() || !owner.current())return;
            session.liveCodeDetailsExpanded=!session.liveCodeDetailsExpanded;
            update.run();
        });
        update.run();
        details.addView(toggle);
        details.addView(contents);
        if(!session.shareableSendCode().isEmpty()){
            final var file=reviewPanel();
            file.setId(R.id.live_code_file_facts);
            file.addView(offerLine(offeredSendName(),15,true,false,0));
            file.addView(offerLine(getString(R.string.live_bytes,session.liveTotal),14,false,true,3));
            contents.addView(file);
        }else if(session.liveReceive){
            final var limits=ReceiveLimits.of(session.liveFileOnly,session.receiveMaximum());
            final var facts=LibraryViews.metadata(this);
            addSessionFact(facts,R.string.library_warning_receive_mode,getText(limits.fileOnly?R.string.live_file_only:R.string.live_preview_mode));
            addSessionFact(facts,R.string.library_warning_receive_limit,receiveLimitText(limits));
            contents.addView(facts);
        }
        contents.addView(fileScanWarnings(WarningScope.ACTIVE_TRANSFER,List.of(scanWarning(true,false)),
            ()->modeLive() && session.liveRunning));
        for(final int message:new int[]{R.string.library_private_notice,R.string.live_notice,R.string.live_server_notice})
            contents.addView(LibraryViews.line(this,getString(message),14,false,false));
        final var servers=sharingServersAction();
        if(servers!=null)contents.addView(servers);
        holder.add(details);
    }
    private void addShareableCode(Rows.Holder holder,String code) {
        final boolean zorro=isZorro(this);
        final var card=reviewPanel();
        final var title=LibraryViews.section(this,getText(R.string.live_share_privately));
        card.addView(title);
        final var copy=button(R.id.live_copy_code,R.string.live_copy_code,()->{});
        copy.setIconResource(zorro?R.drawable.e_ic_copy:R.drawable.b_ic_copy);
        copy.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        final var value=liveCodeText(code,false);
        value.setTextSize(zorro?14:18);
        if(!zorro)value.setTypeface(android.graphics.Typeface.MONOSPACE,android.graphics.Typeface.BOLD);
        value.setText(DisplayBreaks.url(code));
        value.setContentDescription(code);
        value.setId(R.id.live_code);
        final var valueParams=LibraryViews.match(this,6);
        card.addView(value,valueParams);
        card.addView(copy);
        final var feedback=LibraryViews.line(this,"",14,false,false);
        feedback.setId(R.id.live_copy_code_status);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        card.addView(feedback);
        final var privacy=offerLine(getString(R.string.live_one_use)+" "+getString(R.string.library_warning_code_access),14,false,false,6);
        card.addView(privacy);
        if(!zorro){
            final var accent=android.content.res.ColorStateList.valueOf(getColor(R.color.b_primary));
            final var background=new android.graphics.drawable.GradientDrawable();
            background.setColor(getColor(R.color.b_primary_container));
            background.setCornerRadius(dp(20));
            background.setStroke(dp(1),accent.getDefaultColor());
            card.setBackground(background);
            final int ink=getColor(R.color.b_on_primary_container);
            title.setTextColor(ink);
            value.setTextColor(ink);
            value.setBackground(null);
            value.setPadding(0,0,0,0);
            feedback.setTextColor(ink);
            privacy.setTextColor(ink);
        }

        final var owner=adapter;
        setCodeCopyFeedback(feedback,codeCopyGeneration==owner.generation?codeCopyMessage:0);
        copy.setOnClickListener(view->{
            if(rendering || !resumed || !isSafeContext(this) || !view.isAttachedToWindow() || !owner.current())return;
            final String exact=session.shareableSendCode();
            if(exact.isEmpty()){render();return;}
            if(!exact.contentEquals(value.getContentDescription()))return;
            codeCopyMessage=copySendCode(exact)?R.string.live_code_copied:R.string.live_code_copy_unconfirmed;
            codeCopyGeneration=owner.generation;
            if(feedback.getVisibility()!=View.VISIBLE)
                feedback.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
                    @Override public void onLayoutChange(View view,int left,int top,int right,int bottom,
                            int oldLeft,int oldTop,int oldRight,int oldBottom){
                        view.removeOnLayoutChangeListener(this);
                        view.requestRectangleOnScreen(new android.graphics.Rect(0,0,right-left,bottom-top),true);
                    }
                });
            setCodeCopyFeedback(feedback,codeCopyMessage);
        });
        holder.add(card);
    }
    private static void setCodeCopyFeedback(TextView feedback,int message) {
        if(message!=0)feedback.setText(message);
        feedback.setVisibility(message==0?View.GONE:View.VISIBLE);
    }
    private boolean copySendCode(String exact) {
        final var clipboard=getSystemService(ClipboardManager.class);
        if(clipboard==null)return false;
        try {
            final var clip=ClipData.newPlainText(getString(R.string.live_code),exact);
            final var extras=new PersistableBundle();
            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
            clip.getDescription().setExtras(extras);
            if(!exact.equals(session.shareableSendCode()))return false;
            clipboard.setPrimaryClip(clip);
            return true;
        }catch(RuntimeException unconfirmed){return false;}
    }
    private boolean modeLive(){return session.state==PrivateLibrarySession.State.LIVE;}
    private boolean transferSettingsOpen(){
        return modeLive() && session.transferSettingsOpen && !session.liveRunning && !session.liveDone;
    }
    private boolean compactOffer(){
        final var configuration=getResources().getConfiguration();
        return configuration.fontScale>=1.5f && configuration.screenHeightDp<600;
    }
    private boolean offerCurrent(){
        return session.state==PrivateLibrarySession.State.LIVE && session.liveRunning && session.liveReceive
            && !session.liveCancel && !session.liveOfferDecided && !session.liveOffer.isEmpty();
    }
    private TextView scanStatus(int id,int title){
        final var status=LibraryViews.line(this,getText(title),14,true,false);
        status.setId(id);
        return status;
    }
    private void addFileFact(LinearLayout panel,int label,CharSequence value){
        panel.addView(LibraryViews.line(this,getText(label),14,false,true));
        panel.addView(LibraryViews.line(this,value,16,false,false));
    }
    private crypto.crab.app.purl.ui.ResponsiveIllustrationRow neutralSpeech(TextView line,boolean cue){
        return neutralSpeech(line,cue,R.drawable.settings_zorro_calm,true);
    }
    private crypto.crab.app.purl.ui.ResponsiveIllustrationRow neutralSpeech(TextView line,boolean cue,int portraitResource,boolean center){
        final var frame=new crypto.crab.app.purl.ui.ResponsiveIllustrationRow(this,R.drawable.e_library_neutral_bubble_top,center);
        frame.setLayoutParams(LibraryViews.match(this,8));
        final var portrait=new ImageView(this);
        portrait.setImageResource(portraitResource);
        portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        portrait.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frame.addView(portrait,new LinearLayout.LayoutParams(dp(56),dp(56)));
        line.setBackgroundResource(R.drawable.e_library_neutral_bubble);
        line.setTextColor(getColor(R.color.e_speech_neutral_ink));
        line.setPadding(dp(22),dp(10),dp(10),dp(10));
        line.setMinHeight(dp(48));
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        if(cue)reviewCueIcon(line,R.drawable.e_ic_expand_more);
        frame.addView(line,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        return frame;
    }
    private void styleOfferSecondary(MaterialButton control){
        final boolean zorro=isZorro(this);
        control.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(this,R.attr.purlText));
        control.setStrokeColor(getColorStateList(zorro?R.color.e_bubble_border:R.color.b_outline));
        control.setStrokeWidth(dp(zorro?2:1));
        control.setBackgroundTintList(getColorStateList(zorro?R.color.e_surface:R.color.b_surface));
        control.setIconTint(control.getTextColors());
    }
    private TextView offerLine(CharSequence value,int size,boolean bold,boolean muted,int top){
        final var text=LibraryViews.line(this,value,size,bold,muted);
        text.setIncludeFontPadding(false);
        text.setLayoutParams(LibraryViews.match(this,top));
        return text;
    }
    private void addOfferFact(LinearLayout panel,int label,CharSequence value,boolean exact){
        panel.addView(offerLine(getText(label),14,false,true,5));
        final var fact=offerLine(value,14,false,false,2);
        if(exact)fact.setTypeface(android.graphics.Typeface.MONOSPACE);
        panel.addView(fact);
    }
    private void incomingOffer(Rows.Holder holder){
        final boolean zorro=isZorro(this);
        final boolean large=getResources().getConfiguration().fontScale>=1.5f;
        final boolean aboveMaximum=session.liveTotal>LiveFilePolicy.configuredBytes(LiveFilePolicy.MAX_MIB);
        if(zorro)holder.add(offerGuidance(aboveMaximum));
        final var file=LibraryViews.card(this,false);
        if(zorro)file.setBackgroundResource(R.drawable.e_bg_panel);
        file.setPadding(dp(10),dp(6),dp(10)+(zorro?dp(2):0),dp(9));
        final var title=offerLine(getText(zorro && !aboveMaximum?R.string.live_offer_title:R.string.live_incoming_offer),large?18:22,!zorro,false,0);
        if(zorro)title.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));
        title.setAccessibilityHeading(true);
        file.addView(title);
        final var facts=LibraryViews.metadata(this);
        if(!zorro && large)facts.setBackground(null);
        facts.setPadding(dp(!zorro && large?0:8),0,dp(!zorro && large?0:8),dp(!zorro && large?0:5));
        addOfferFact(facts,R.string.live_unverified_filename,session.liveOffer,true);
        addOfferFact(facts,R.string.live_declared_size,getString(R.string.live_bytes,session.liveTotal),false);
        file.addView(facts);
        if(aboveMaximum)
            file.addView(note(getString(R.string.live_offer_above_maximum,LiveFilePolicy.MAX_MIB),true));
        else if(session.liveTotal>session.receiveMaximum())
            file.addView(note(getString(R.string.live_offer_over_limit,session.receiveMaximum()/1048576),true));
        final var scanStatus=offerLine(getText(R.string.live_received_scan_title),14,true,false,4);
        scanStatus.setId(R.id.live_offer_not_scanned);
        scanStatus.setVisibility(session.warningDismissed(WarningScope.OFFER,R.string.live_received_scan_title)?View.VISIBLE:View.GONE);
        final var scan=new LibraryWarnings.Card(R.string.live_received_scan_title,getText(R.string.library_warning_risk),true);
        final var warning=warningRow(WarningScope.OFFER,List.of(scan),this::offerCurrent,R.id.live_offer_not_scanned);
        if(warning!=null){
            warning.retainScanStatus(R.string.live_received_scan_title,scanStatus);
            file.addView(warning);
        }
        file.addView(scanStatus);
        file.addView(offerLine(getText(R.string.live_offer_choice),14,false,false,6));
        final var actions=new ArrayList<View>();
        if(!large)adapter.collectDecision(actions);
        if(zorro)for(final var action:actions)file.addView(action);
        holder.add(file);
        if(!zorro)for(final var action:actions)holder.add(action);
        final var countdown=offerLine("",14,true,false,6);
        countdown.setId(R.id.live_expiry);
        holder.add(countdown);
        final var route=LibraryViews.routePill(this,session.liveTor);
        if(zorro && aboveMaximum && !session.liveTor){
            route.setTextColor(getColor(R.color.e_on_primary));
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(route,getColorStateList(R.color.e_on_primary));
        }
        holder.add(route);
        holder.add(receiveModeSummary());
        final var absolute=offerLine("",14,false,true,4);
        holder.updateReadings=()->{
            final long remaining=Math.max(0,(session.liveDeadline-android.os.SystemClock.elapsedRealtime()+999)/1000);
            final String clock=String.format(java.util.Locale.ROOT,"%d:%02d",remaining/60,remaining%60);
            reading(countdown,getString(R.string.live_offer_countdown,clock));
            final boolean separate=session.liveAbsoluteDeadline>0 && session.liveAbsoluteDeadline!=session.liveDeadline;
            if(separate)reading(absolute,expiryLabel(session.liveAbsoluteDeadline));
            absolute.setVisibility(separate?View.VISIBLE:View.GONE);
        };
        holder.updateReadings.run();
        holder.add(offerSessionDetails(absolute));
        if(!large || compactOffer())holder.action(R.id.library_cancel,android.R.string.cancel,session::cancel);
    }
    private View offerGuidance(boolean aboveMaximum){
        final var frame=new LinearLayout(this);
        frame.setLayoutParams(LibraryViews.match(this,8));
        frame.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final var portrait=new ImageView(this);
        portrait.setImageResource(R.drawable.settings_zorro_calm);
        portrait.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final int size=dp(getResources().getConfiguration().fontScale>=1.5f?40:56);
        frame.addView(portrait,new LinearLayout.LayoutParams(size,size));
        final var text=LibraryViews.line(this,getText(aboveMaximum?R.string.live_offer_too_large_guidance:R.string.live_offer_guidance),14,false,false);
        text.setBackgroundResource(R.drawable.e_library_neutral_bubble);
        text.setTextColor(getColor(R.color.e_speech_neutral_ink));
        text.setPadding(dp(22),dp(7),dp(9),dp(9));
        frame.addView(text,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        return frame;
    }
    private void addSessionFact(LinearLayout root,int label,CharSequence value){
        root.addView(offerLine(getText(label),14,false,true,5));
        root.addView(offerLine(value,14,true,false,2));
    }
    private LinearLayout offerSessionDetails(TextView absolute){
        final boolean zorro=isZorro(this);
        final boolean compact=!zorro && getResources().getConfiguration().fontScale>=1.5f;
        final var panel=LibraryViews.card(this,false);
        panel.setPadding(dp(10),0,dp(10),dp(8));
        final var labels=new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(absolute);
        final var note=offerLine(getText(R.string.library_warning_confirmed_settings),14,false,true,6);
        if(!compact)labels.addView(note);
        final var facts=LibraryViews.metadata(this);
        facts.setPadding(dp(compact?0:8),0,dp(compact?0:8),dp(compact?0:5));
        if(compact)facts.setBackground(null);
        addSessionFact(facts,R.string.library_warning_receive_mode,getText(session.liveFileOnly?R.string.live_file_only:R.string.live_preview_mode));
        final boolean stackMeta=getResources().getConfiguration().fontScale>=1.5f;
        final var routeAndLimit=new LinearLayout(this);
        routeAndLimit.setOrientation(stackMeta?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        final var route=new LinearLayout(this);
        final var limit=new LinearLayout(this);
        route.setOrientation(LinearLayout.VERTICAL);
        limit.setOrientation(LinearLayout.VERTICAL);
        addSessionFact(route,R.string.live_review_route,getText(session.liveTor?R.string.live_tor:R.string.live_direct));
        addSessionFact(limit,R.string.library_warning_receive_limit,
                receiveLimitText(ReceiveLimits.of(session.liveFileOnly,session.receiveMaximum())));
        routeAndLimit.addView(route,new LinearLayout.LayoutParams(stackMeta?ViewGroup.LayoutParams.MATCH_PARENT:0,ViewGroup.LayoutParams.WRAP_CONTENT,stackMeta?0:1));
        routeAndLimit.addView(limit,new LinearLayout.LayoutParams(stackMeta?ViewGroup.LayoutParams.MATCH_PARENT:0,ViewGroup.LayoutParams.WRAP_CONTENT,stackMeta?0:1));
        facts.addView(routeAndLimit);
        labels.addView(facts);
        if(compact)labels.addView(note);
        if(session.liveServers!=null){
            labels.addView(offerLine(getText(session.liveServers.mode()==crypto.crab.app.purl.utils.SharingServerConfig.Mode.OFFICIAL
                ?R.string.sharing_official:R.string.sharing_custom),14,true,false,8));
            showServerFacts(labels,session.liveServers);
            labels.addView(offerLine(getText(R.string.live_server_notice),14,false,true,6));
        }
        final var toggle=button(R.id.live_offer_session_details,R.string.live_code_ready_details,()->{});
        toggle.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        toggle.setStrokeWidth(0);
        toggle.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(this,R.attr.purlText));
        toggle.setPaddingRelative(0,0,0,0);
        toggle.setInsetTop(0);toggle.setInsetBottom(0);
        toggle.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
        ((LinearLayout.LayoutParams)toggle.getLayoutParams()).topMargin=0;
        final var disclosureIcon=getDrawable(zorro?R.drawable.e_ic_server:R.drawable.b_ic_info);
        if(!compact)toggle.setIcon(disclosureIcon);
        toggle.setIconTint(toggle.getTextColors());
        toggle.setIconGravity(MaterialButton.ICON_GRAVITY_START);
        final Runnable sync=()->{
            labels.setVisibility(session.offerDetailsOpen?View.VISIBLE:View.GONE);
            toggle.setStateDescription(getString(session.offerDetailsOpen?R.string.design_disclosure_expanded:R.string.design_disclosure_collapsed));
            reviewCueIcon(toggle,LibraryViews.icon(this,session.offerDetailsOpen?R.drawable.b_ic_expand_less_s:R.drawable.b_ic_expand_more_s,
                session.offerDetailsOpen?R.drawable.e_ic_expand_less:R.drawable.e_ic_expand_more));
        };
        toggle.setOnClickListener(v->{if(offerCurrent() && v.isAttachedToWindow()){session.offerDetailsOpen=!session.offerDetailsOpen;sync.run();}});
        panel.addView(toggle);
        panel.addView(labels);
        sync.run();
        return panel;
    }
    private void liveHeader(Rows.Holder h) {
        if(transferSettingsOpen()){transferSettings(h);return;}
        if(!session.liveRunning && !session.liveDone){
            if(session.liveReceive)receiveSetup(h);else sendSetup(h);
            return;
        }
        if(session.liveDone){transferResult(h);return;}
        if(offerCurrent()){incomingOffer(h);return;}
        final boolean receive=session.liveReceive;
        final boolean cancelling=session.liveCancel;
        final boolean declining=session.liveEnd==PrivateLibrarySession.LiveEnd.DECLINED;
        final boolean waiting=receive && !session.liveOfferDecided;
        final TextView heading;
        if(cancelling || waiting && !declining){
            heading=null;
            h.add(LibraryViews.transferStatus(this,cancelling?TransferStatus.CANCELLING:TransferStatus.LISTENING));
        }else{
            final int status=declining?R.string.live_closing:receive?R.string.live_receiving:
                session.liveProgress>0?R.string.live_sending:R.string.live_preparing_send;
            heading=LibraryViews.section(this,getText(status));
            h.add(heading);
        }
        h.add(LibraryViews.routePill(this,session.liveTor));
        if(receive)h.add(receiveModeSummary());
        final Runnable updateFile;
        if(!waiting && !declining && !cancelling){
            final var file=reviewPanel();
            file.addView(offerLine(receive?getString(R.string.live_unverified_filename)+" · "+session.liveFileName:
                offeredSendName(),16,true,false,0));
            final var bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            final var params=LibraryViews.match(this,8);
            params.height=dp(12);
            file.addView(bar,params);
            final var percent=offerLine("",16,true,false,4);
            final var bytes=offerLine("",15,true,false,4);
            file.addView(percent);
            file.addView(bytes);
            updateFile=()->{
                final long done=session.liveProgress,total=session.liveTotal;
                if(!receive)reading(heading,getString(done>0?R.string.live_sending:R.string.live_preparing_send));
                bar.setMax(total>0?(int)Math.min(Integer.MAX_VALUE,total):1);
                bar.setProgress((int)Math.min(Integer.MAX_VALUE,Math.max(0,done)));
                if(total>0)reading(percent,getString(R.string.live_percent,100L*done/total));
                percent.setVisibility(total>0?View.VISIBLE:View.GONE);
                reading(bytes,getString(R.string.live_progress,done,total));
            };
            h.add(file);
        }else updateFile=null;
        if(waiting && declining)h.add(offerLine(getText(R.string.live_stay_active),14,false,false,6));
        else if(!waiting && !cancelling)h.add(offerLine(getText(R.string.live_cancel_risk),14,false,false,6));
        if(!cancelling){
            final var expiry=offerLine("",14,false,false,6);
            expiry.setId(R.id.live_expiry);
            h.add(expiry);
            h.updateReadings=()->{
                if(updateFile!=null)updateFile.run();
                if(session.liveDeadline>0)reading(expiry,expiryLabel(session.liveDeadline));
                expiry.setVisibility(session.liveDeadline>0?View.VISIBLE:View.GONE);
            };
            h.updateReadings.run();
        }
        if(!cancelling)h.action(R.id.library_cancel,android.R.string.cancel,session::cancel);
        addActiveTransferDetails(h);
    }

    private String expiryLabel(long deadline){
        final long seconds=Math.max(0,(deadline-android.os.SystemClock.elapsedRealtime()+999)/1000);
        final String clock=seconds>=3600
            ?String.format(java.util.Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60)
            :String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
        return getString(R.string.live_expires_clock,clock);
    }

    static final class ReceiveLimits {
        final boolean fileOnly;
        final int receiveMiB,postMiB;
        private ReceiveLimits(boolean fileOnly,int receiveMiB,int postMiB){
            this.fileOnly=fileOnly;this.receiveMiB=receiveMiB;this.postMiB=postMiB;
        }
        static ReceiveLimits from(crypto.crab.app.purl.model.ArchiveLimits.Transfer transfer){
            return of(transfer.fileOnly(),transfer.receiveBytes);
        }
        static ReceiveLimits of(boolean fileOnly,long receiveBytes){
            final int receiveMiB=(int)(receiveBytes/1048576L);
            final int postMiB=fileOnly?receiveMiB
                :(int)(Math.min(receiveBytes,crypto.crab.app.purl.model.SelectedPostCodec.MAX_PACKAGE_BYTES)/1048576L);
            return new ReceiveLimits(fileOnly,receiveMiB,postMiB);
        }
        boolean split(){return !fileOnly && receiveMiB>postMiB;}
    }

    private String receiveOptionLimitText(ReceiveLimits limits){
        if(limits.fileOnly)return getString(R.string.live_mode_file_limit,limits.receiveMiB);
        return limits.split()
            ?getString(R.string.live_mode_preview_limit_split,limits.receiveMiB,limits.postMiB)
            :getString(R.string.live_mode_preview_limit,limits.receiveMiB);
    }

    private String receiveModeConciseText(ReceiveLimits limits){
        if(limits.fileOnly)return getString(R.string.live_mode_compact_file,limits.receiveMiB);
        return limits.split()
            ?getString(R.string.live_mode_compact_preview_split,limits.receiveMiB,limits.postMiB)
            :getString(R.string.live_mode_compact_preview,limits.receiveMiB);
    }

    private String receiveLimitText(ReceiveLimits limits){
        return limits.split()
            ?getString(R.string.live_offer_limit_split,limits.receiveMiB,limits.postMiB)
            :getString(R.string.live_offer_limit_value,limits.receiveMiB);
    }

    private TextView receiveModeSummary(){
        if(!session.liveRunning && (!session.liveLimitAvailable || !session.liveFileOnly && session.liveArchive==null))
            return offerLine(getText(R.string.live_limit_unavailable),14,true,false,4);
        return offerLine(receiveModeConciseText(ReceiveLimits.of(session.liveFileOnly,session.receiveMaximum())),14,true,false,4);
    }

    private void transferResult(Rows.Holder h){
        final boolean receive=session.liveReceive;
        final boolean zorro=isZorro(this);
        h.add(LibraryViews.directionHeader(this,
            LibraryViews.icon(this,receive?R.drawable.b_ic_download:R.drawable.b_ic_send,receive?R.drawable.e_ic_download:R.drawable.e_ic_send),
            getString(receive?R.string.live_entry_receive:R.string.live_entry_send)));
        h.add(LibraryViews.routePill(this,session.liveTor));
        switch(session.liveEnd){
            case ACK->h.add(LibraryViews.transferStatus(this,TransferStatus.ACK));
            case EXPIRED->h.add(LibraryViews.transferStatus(this,TransferStatus.EXPIRED));
            case FAILED,NONE->h.add(LibraryViews.transferStatus(this,TransferStatus.FAILED));
            case DECLINED->h.text(R.string.live_declined);
            case CANCELLED->h.text(R.string.library_cancelled);
            case REFUSED->h.text(R.string.live_refused);
            case ROUTE_LOST->h.text(R.string.live_tor_unavailable);
        }
        h.add(fileScanWarnings(WarningScope.TRANSFER_RESULT,List.of(
            scanWarning(true,false),
            new LibraryWarnings.Card(R.string.library_warning_private_code,getText(R.string.live_notice),true),
            new LibraryWarnings.Card(R.string.library_warning_server_security,getText(R.string.live_server_notice),true)),
            ()->modeLive() && session.liveDone));
        final var close=adapter.button(R.id.live_back,R.string.close,PrivateLibraryActivity.this::closeLiveSetup);
        close.setBackgroundTintList(getColorStateList(zorro?R.color.e_surface:R.color.b_surface));
        h.add(close);
    }
    // Android can emergency-wrap a long hyphenated code inside a word. Give the
    // line breaker an object boundary at each existing separator. Each span covers
    // just one ASCII character so every native caret and selection offset survives.
    private static final class CodeSeparator extends android.text.style.ReplacementSpan implements android.text.NoCopySpan {
        @Override public int getSize(android.graphics.Paint paint,CharSequence text,int start,int end,
                android.graphics.Paint.FontMetricsInt metrics){
            if(metrics!=null)paint.getFontMetricsInt(metrics);
            return (int)Math.ceil(paint.measureText(text,start,end));
        }
        @Override public void draw(android.graphics.Canvas canvas,CharSequence text,int start,int end,float x,
                int top,int baseline,int bottom,android.graphics.Paint paint){
            canvas.drawText(text,start,end,x,baseline,paint);
        }

        static void apply(Editable text){
            for(final var old:text.getSpans(0,text.length(),CodeSeparator.class))text.removeSpan(old);
            // Leave oversized and arbitrary pasted text to the normal editor, including
            // any combining or bidirectional runs. Validation still sees the entire draft.
            if(text.length()>255)return;
            int separators=0;
            for(int i=0;i<text.length();i++){
                final char ch=text.charAt(i);
                if(ch=='-'){
                    if(++separators>6)return;
                }else if(!(ch>='0' && ch<='9' || ch>='a' && ch<='z'))return;
            }
            for(int i=0;i<text.length();i++){
                if(text.charAt(i)=='-')text.setSpan(new CodeSeparator(),i,i+1,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    private void receiveSetup(Rows.Holder h){
        final boolean zorro=isZorro(this);
        final var codePanel=reviewPanel();
        final var consent=liveConsent(R.string.live_origin);
        consent.setSaveEnabled(false);
        final var review=button(R.id.live_start,R.string.live_review_connection,this::confirmLive);
        final var helper=proseLine("",14,false);
        helper.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        final var normal=helper.getTextColors();
        final var direction=offerLine("",14,true,false,4);
        direction.setId(R.id.live_receive_guide);
        direction.setFocusable(true);
        final var codeHeading=offerLine(getText(R.string.live_receive_sender_code),zorro?17:16,true,false,0);
        final var headingInk=codeHeading.getTextColors();
        final class CodeFeedback {
            EditText field;
            boolean finished,marked;
            void mark(boolean invalid){
                if(marked==invalid)return;
                marked=invalid;
                final var danger=getColorStateList(R.color.live_receive_code_error);
                codeHeading.setTextColor(invalid?danger:headingInk);
                if(fieldRoot(field) instanceof com.google.android.material.textfield.TextInputLayout box){
                    box.setBoxStrokeColorStateList(invalid?new android.content.res.ColorStateList(
                            new int[][]{{android.R.attr.state_focused},{}},
                            new int[]{danger.getDefaultColor(),danger.getDefaultColor()}):getColorStateList(R.color.b_field_stroke));
                    box.setBoxStrokeWidth(dp(invalid?2:1));
                }else if(field.getBackground().mutate() instanceof android.graphics.drawable.GradientDrawable well){
                    if(invalid)well.setStroke(dp(3),danger);
                    else well.setStroke(Math.round(1.5f*getResources().getDisplayMetrics().density),getColor(R.color.e_outline_soft));
                }
            }
            String countMessage(){
                final int missing=ReceiveCode.wordsMissing(session.liveCode);
                if(missing==0)return getString(R.string.live_code_separator);
                final int count=Math.abs(missing);
                return getResources().getQuantityString(missing>0?R.plurals.live_code_missing:
                        R.plurals.live_code_extra,count,count);
            }
            void sync(){
                final var status=session.receiveCodeStatus();
                final String message=switch(status){
                    case EMPTY -> getString(R.string.live_code_format);
                    case TOO_LONG -> getString(R.string.live_code_too_long);
                    case PREFIX -> getString(R.string.live_code_prefix);
                    case WORD_COUNT -> countMessage();
                    case WORD -> ReceiveCode.wordsMissing(session.liveCode)>0?
                            countMessage():getString(R.string.live_code_words);
                    case VALID -> getString(R.string.live_code_helper);
                };
                final boolean error=status!=ReceiveCode.Status.EMPTY && status!=ReceiveCode.Status.VALID
                        && (finished || status==ReceiveCode.Status.TOO_LONG);
                mark(error);
                helper.setTextColor(error?getColorStateList(R.color.live_receive_code_error):normal);
                final String hint=error || status==ReceiveCode.Status.VALID?message:getString(R.string.live_code_format);
                if(!hint.contentEquals(helper.getText()))helper.setText(hint);
                consent.setEnabled(status==ReceiveCode.Status.VALID);
                consent.setChecked(session.liveConsent);
                // Only the inline helper announces edits. The cue never moves focus on its own.
                final String step=getString(status!=ReceiveCode.Status.VALID?R.string.live_receive_enter_code:
                        session.liveConsent?R.string.live_receive_review_guide:R.string.live_receive_check_guide);
                final String cue=zorro?step:getString(R.string.live_receive_next_label)+" · "+step;
                if(!cue.contentEquals(direction.getText()))direction.setText(cue);
                refreshSetup.run();
            }
            void changed(String value,int inserted){
                if(!consent.isAttachedToWindow() || session.liveCode.equals(value))return;
                // A whole code inserted at once can be checked immediately. A single
                // keystroke or an IME completing one word is still an edit.
                finished=ReceiveCode.completeInsertion(value,inserted);
                session.updateReceiveCode(value);
                dismissConfirmation();
                sync();
            }
        }
        final var feedback=new CodeFeedback();
        final var code=edit(R.id.live_code,R.string.live_code,session.liveCode,255,feedback::changed);
        feedback.field=code;
        code.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        code.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        CodeSeparator.apply(code.getText());
        code.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence value,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence value,int start,int before,int count){}
            @Override public void afterTextChanged(Editable value){CodeSeparator.apply(value);}
        });
        // Keep edit()'s wrapping layout. Advertise a single-line keyboard without
        // applying a transformation or stripping line breaks from malformed pastes.
        code.setRawInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD|
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setHorizontallyScrolling(false);
        code.setMinLines(zorro?2:1);
        code.setTextDirection(View.TEXT_DIRECTION_LTR);
        code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        code.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|
                android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        code.setOnEditorActionListener((view,action,event)->{
            if(event!=null && event.getKeyCode()!=android.view.KeyEvent.KEYCODE_ENTER &&
                    event.getKeyCode()!=android.view.KeyEvent.KEYCODE_NUMPAD_ENTER)return false;
            feedback.finished=true;
            feedback.sync();
            getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .hideSoftInputFromWindow(view.getWindowToken(),0);
            return true;
        });
        if(zorro)codeHeading.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));
        codeHeading.setAccessibilityHeading(true);
        codePanel.addView(codeHeading);
        codePanel.addView(fieldRoot(code),LibraryViews.match(this,6));
        codePanel.addView(helper);
        h.add(zorro?neutralSpeech(direction,true):clearReviewCue(direction));
        h.add(codePanel);
        final var mode=reviewPanel();
        final var modeHeading=offerLine(getText(R.string.live_how_receive),zorro?17:16,true,false,0);
        if(zorro)modeHeading.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));
        modeHeading.setAccessibilityHeading(true);
        mode.addView(modeHeading);
        final var options=new android.widget.RadioGroup(this);
        options.setSaveEnabled(false);
        final var policy=session.liveArchive;
        options.addView(receiveOption(R.id.live_mode_preview,getText(R.string.live_mode_preview_short),
                policy==null || !session.liveLimitAvailable ? getString(R.string.live_limit_unavailable)
                : receiveOptionLimitText(ReceiveLimits.from(policy.transfer(session.liveLimitMiB,false)))));
        options.addView(receiveOption(R.id.live_file_only,getText(R.string.live_mode_file_short),
                !session.liveLimitAvailable ? getString(R.string.live_limit_unavailable)
                : receiveOptionLimitText(ReceiveLimits.of(true,session.liveLimitMiB*1048576L))));
        options.check(session.liveFileOnly?R.id.live_file_only:R.id.live_mode_preview);
        final var owner=adapter;
        options.setOnCheckedChangeListener((group,id)->{
            if(rendering || !group.isAttachedToWindow() || !owner.current() || session.busy)return;
            session.liveFileOnly=id==R.id.live_file_only;
            dismissConfirmation();
            feedback.sync();
        });
        mode.addView(options);
        if(!session.liveLimitAvailable)mode.addView(offerLine(getText(R.string.live_limit_read_error),14,false,false,4));
        if(policy==null)mode.addView(offerLine(getText(session.liveLimitAvailable
                ?R.string.size_preview_unavailable:R.string.size_archive_repair),14,false,false,4));
        h.add(mode);
        h.add(transferSettingsEntry());
        final var consentPanel=reviewPanel();
        consentPanel.addView(offerLine(getText(R.string.library_warning_code_access),14,false,false,0));
        consentPanel.addView(consent);
        h.add(consentPanel);
        direction.setOnClickListener(v->{
            if(!v.isAttachedToWindow() || !owner.current() || session.busy || session.liveRunning ||
                    session.liveDone || !session.liveReceive)return;
            final View target=session.receiveCodeStatus()!=ReceiveCode.Status.VALID?code:
                    session.liveConsent?review:options.findViewById(options.getCheckedRadioButtonId());
            if(target==null || !target.isAttachedToWindow())return;
            // A blocked Review remains disabled. Reveal it alongside the route explanation.
            target.requestRectangleOnScreen(new android.graphics.Rect(0,0,target.getWidth(),target.getHeight()),true);
            final var accessibility=getSystemService(android.view.accessibility.AccessibilityManager.class);
            if(accessibility.isTouchExplorationEnabled()){
                target.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,null);
            }else if(target.isEnabled()){
                // Keep later direct taps single-tap after leaving the guided control.
                if(target.isInTouchMode() && !target.isFocusableInTouchMode()){
                    target.setFocusableInTouchMode(true);
                    target.setOnFocusChangeListener((control,focused)->{
                        if(!focused){
                            control.setOnFocusChangeListener(null);
                            control.setFocusableInTouchMode(false);
                        }
                    });
                }
                target.requestFocus();
            }
        });
        setupFeedback(h,review,session::canReviewReceive);
        feedback.sync();
        consent.setOnCheckedChangeListener((control,value)->{
            if(rendering || !control.isAttachedToWindow() || value==session.liveConsent)return;
            session.setReceiveConsent(value);
            if(!session.liveConsent)dismissConfirmation();
            feedback.sync();
        });
        h.add(review);
        addReceiveLater(h);
        h.action(R.id.live_back,R.string.close,PrivateLibraryActivity.this::closeLiveSetup);
    }

    private android.widget.RadioButton receiveOption(int id,CharSequence title,CharSequence limit){
        final var option=new android.widget.RadioButton(this);
        option.setSaveEnabled(false);
        option.setId(id);
        final var text=new android.text.SpannableStringBuilder();
        text.append(DisplayBreaks.text(title));
        text.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                0,text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        final int subStart=text.length();
        text.append('\n').append(DisplayBreaks.text(limit));
        text.setSpan(new android.text.style.RelativeSizeSpan(0.875f),
                subStart,text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        text.setSpan(new android.text.style.ForegroundColorSpan(
                crypto.crab.app.purl.utils.AppearanceResources.color(this,R.attr.purlMuted)),
                subStart,text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        option.setText(text);
        option.setContentDescription(title+". "+limit);
        option.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(this,R.attr.purlText));
        option.setTextSize(16);
        option.setLineSpacing(dp(2),1f);
        option.setPaddingRelative(dp(6),dp(8),dp(4),dp(8));
        option.setMinHeight(dp(48));
        return option;
    }

    private android.widget.CheckBox liveConsent(int text){
        final var consent=new android.widget.CheckBox(this);
        consent.setId(R.id.live_consent);
        consent.setText(text);
        consent.setMinHeight(dp(48));
        consent.setChecked(session.liveConsent);
        return consent;
    }
    private void addReceiveLater(Rows.Holder h){
        final var later=button(R.id.live_later,R.string.live_later,()->{});
        setActionEnabled(later,false,DisabledActionStyle.Kind.LATER);
        h.add(later);
        h.add(offerLine(getText(R.string.live_later_notice),14,false,true,4));
    }
    private LiveSetupRoute setupRoute(){
        if(!session.liveTor)return LiveSetupRoute.direct(session.liveServers);
        final var controller=TorController.get(this);
        final var snapshot=controller.snapshot();
        boolean usable=false;
        if(snapshot.state==TorController.State.READY){
            try{controller.requireReadyRoute();usable=true;}
            catch(java.io.IOException unavailable){/* A READY snapshot can be stale. */}
        }
        return LiveSetupRoute.tor(controller.hasStarted(),snapshot.state,snapshot.failure,usable);
    }

    private String setupMessage(LiveSetupRoute route,boolean settings){
        return switch(route){
            case DIRECT -> "";
            case ONION -> settings?getString(R.string.live_setup_onion_here):
                    getString(R.string.live_setup_onion,getString(R.string.live_transfer_settings));
            case OFF,FAILED -> {
                final String status=getString(route==LiveSetupRoute.OFF?R.string.live_setup_off:R.string.live_setup_failed);
                final String action=getString(route==LiveSetupRoute.OFF?R.string.live_start_tor:R.string.tor_retry);
                yield settings?getString(R.string.live_setup_start_here,status,action):
                    getString(R.string.live_setup_start,status,action,getString(R.string.live_transfer_settings));
            }
            case STARTING -> getString(R.string.live_tor_wait);
            case RESTART -> getString(R.string.live_setup_restart);
            case LOST -> getString(R.string.live_setup_lost);
            case READY -> getString(R.string.live_tor_ready);
        };
    }

    private void serverNotice(Rows.Holder h){
        h.serverMessage=offerLine("",14,true,false,5);
        h.serverMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        h.add(h.serverMessage);
        adapter.showServerNotice();
    }

    private void setupFeedback(Rows.Holder h,Button review,BooleanSupplier consented){
        serverNotice(h);
        final var reason=offerLine("",14,true,false,5);
        reason.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        h.add(reason);
        refreshSetup=()->{
            final var route=setupRoute();
            final String message=setupMessage(route,false);
            reason.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);
            if(!message.contentEquals(reason.getText()))reason.setText(message);
            setActionEnabled(review,consented.getAsBoolean() && route.allowsReview(),DisabledActionStyle.Kind.LATER);
        };
    }

    private View transferSettingsEntry(){
        final var servers=session.liveServers;
        final int pair=servers!=null && servers.mode()==crypto.crab.app.purl.utils.SharingServerConfig.Mode.CUSTOM
            ?R.string.sharing_custom:R.string.library_warning_official_servers;
        final var row=LibraryViews.itemRow(this,LibraryViews.icon(this,R.drawable.b_ic_settings,R.drawable.e_ic_server),
            false,getString(R.string.live_transfer_settings),getString(session.liveTor?R.string.live_tor:R.string.live_direct)
                +" · "+getString(pair),false,()->{
                if(modeLive() && !session.busy && !session.liveRunning){session.transferSettingsOpen=true;render();}
            });
        row.setId(R.id.live_transfer_settings);
        return row;
    }
    private void sendSetup(Rows.Holder h){
        final boolean zorro=isZorro(this);
        final boolean received=session.item.kind()==OwnedLibraryClient.Kind.OPAQUE && !session.localFile();
        final var guidance=offerLine("",14,true,false,0);
        if(zorro)h.add(neutralSpeech(guidance,true));
        else if(received)h.add(offerLine(getText(R.string.live_received_send_guidance),14,false,false,6));
        addSendItem(h);
        final var settings=transferSettingsEntry();
        h.add(settings);
        final var consentPanel=reviewPanel();
        final var heading=offerLine(getText(R.string.library_warning_private_code),zorro?17:16,true,false,0);
        if(zorro)heading.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));
        consentPanel.addView(heading);
        final var terms=offerLine(getText(R.string.library_warning_code_terms),14,false,false,5);
        consentPanel.addView(terms);
        final var consent=liveConsent(R.string.live_private);
        consent.setSaveEnabled(false);
        consent.setEnabled(session.liveLimitAvailable);
        consentPanel.addView(consent);
        h.add(consentPanel);
        final var reason=offerLine(getText(R.string.live_setup_need_consent),14,false,true,3);
        if(zorro)consentPanel.addView(reason);
        else h.add(reason);
        final var review=button(R.id.live_start,R.string.live_review_send,this::confirmLive);
        setupFeedback(h,review,session::canReviewSend);
        final Runnable checkRoute=refreshSetup;
        refreshSetup=()->{
            checkRoute.run();
            reason.setVisibility(session.liveConsent || !session.liveLimitAvailable?View.GONE:View.VISIBLE);
            if(zorro){
                final String next=getString(!session.liveLimitAvailable?R.string.live_transfer_settings:
                        !session.liveConsent?R.string.live_setup_cue_consent:
                        review.isEnabled()?R.string.live_setup_cue_review:R.string.live_transfer_settings);
                guidance.setText(received?getString(R.string.live_received_send_guidance)+" "+next:next);
            }
        };
        if(zorro){
            guidance.setOnClickListener(v->{
                if(!session.liveLimitAvailable)settings.requestFocus();
                else if(!session.liveConsent)consent.requestFocus();
                else if(review.isEnabled())review.requestFocus();
                else settings.requestFocus();
            });
            guidance.setFocusable(true);
        }
        consent.setOnCheckedChangeListener((control,value)->{
            if(!rendering && control.isAttachedToWindow() && session.liveLimitAvailable && !session.busy){
                session.liveConsent=value;refreshSetup.run();
            }
        });
        refreshSetup.run();
        h.add(review);
        addReceiveLater(h);
        h.action(R.id.live_back,R.string.close,PrivateLibraryActivity.this::closeLiveSetup);
    }
    private void transferSettings(Rows.Holder h){
        final boolean zorro=isZorro(this);
        final var route=reviewPanel();
        final var selected=LibraryViews.line(this,getString(R.string.live_route_line,getString(session.liveTor?R.string.live_tor:R.string.live_direct)),zorro?18:16,true,false);
        selected.setAccessibilityHeading(true);
        if(zorro)selected.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));
        selected.setId(R.id.live_route_line);
        route.addView(selected);
        final var tor=new android.widget.CheckBox(this);
        tor.setId(R.id.live_tor);tor.setText(R.string.live_tor_this_transfer);tor.setMinHeight(dp(48));tor.setChecked(session.liveTor);
        tor.setOnCheckedChangeListener((control,value)->{if(!rendering){session.liveTor=value;session.liveReady=null;render();}});
        route.addView(tor);
        if(session.liveTor){
            final var controller=crypto.crab.app.purl.tor.TorController.get(this);
            liveTorStart=button(R.id.live_start_tor,R.string.live_start_tor,()->{
                if(controller.snapshot().state==crypto.crab.app.purl.tor.TorController.State.FAILED)controller.retry();
                else controller.start();
            });
            route.addView(liveTorStart);
            liveTorStatus=text("");
            route.addView(liveTorStatus);
            liveTorState(controller.snapshot());
        }
        else if(setupRoute()==LiveSetupRoute.ONION)
            route.addView(offerLine(getText(R.string.live_setup_onion_here),14,true,false,4));
        h.add(route);
        sharingServersRow(h);
        serverNotice(h);
        final var limit=button(R.id.live_limit,R.string.live_limit_title,this::showFileLimit);
        if(session.liveLimitAvailable)limit.setText(DisplayBreaks.text(getString(R.string.live_limit_action,session.liveLimitMiB)));
        h.add(limit);
        h.action(R.id.library_preview_storage_details,R.string.library_storage_title,this::showPreviewStorage);
        final var back=adapter.button(R.id.live_back,R.string.back,()->{session.transferSettingsOpen=false;render();});
        if(zorro)back.setStrokeWidth(0);
        ((LinearLayout.LayoutParams)back.getLayoutParams()).topMargin=dp(24);
        h.add(back);
    }
    /**
     * Explicit source chooser for Send. A new file opens the document picker; a kept-item row
     * runs {@code session.open(item)} into its existing POST/RAW review before separate Send confirmation.
     */
    private void showSendChooser() {
        if (rendering || !isSafeContext(this) || session.busy || session.state != PrivateLibrarySession.State.LIBRARY) return;
        dismissConfirmation();
        final var builder = dialogBuilder().setTitle(R.string.live_entry_send).setPositiveButton(R.string.live_choose_file,(d,w)->filePicker()).setNeutralButton(R.string.live_limit_title,(d,w)->showFileLimit()).setNegativeButton(android.R.string.cancel, null);
        final List<OwnedLibraryClient.Item> items = new ArrayList<>(session.items);
        AlertDialog[] holder = new AlertDialog[1];
        if (items.isEmpty()) builder.setMessage(R.string.live_choose_source);
        else {
            final var column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setPadding(dp(8), dp(4), dp(8), dp(8));
            column.addView(LibraryViews.line(this, getString(R.string.library_send_kept_hint), 14, false, true));
            for (final var item : items) {
                final boolean raw = item.kind() == OwnedLibraryClient.Kind.RAW_PAGE;
                final var row = LibraryViews.itemRow(this, itemGlyph(item), raw,
                        getString(R.string.library_item_title, kind(item), item.id()), itemMeta(item), true, () -> {
                            final var dialog = holder[0];
                            if (dialog != confirmation || !dialog.isShowing() || rendering || !isSafeContext(this) || session.busy
                                    || session.state != PrivateLibrarySession.State.LIBRARY || !session.items.contains(item)) return;
                            dismissConfirmation();
                            session.open(item);
                        });
                row.setId(R.id.library_item);row.setTag(item.id());
                column.addView(row);
            }
            // The pinned dialog layout limits this list to the room left between the title and the actions.
            final var scroll = new android.widget.ScrollView(this);
            scroll.addView(column);
            builder.setView(scroll);
        }
        holder[0] = builder.create();
        confirmation = holder[0];
        holder[0].setOnDismissListener(d -> { if (d == confirmation) confirmation = null; });
        ScreenCapturePolicy.showDialog(holder[0], this);
    }
    private void confirmLive() {
        if(session.busy || !session.liveConsent || session.state!=PrivateLibrarySession.State.LIVE)return;
        if(!(session.liveReceive?session.canReviewReceive():session.canReviewSend()))return;
        final long revision=session.receiveRevision();
        if(refreshSetup==null)return;
        if(!setupRoute().allowsReview()){refreshSetup.run();return;}
        final TorController.ReadyRoute ready;
        try{
            session.liveServers.requireRoute(session.liveTor);
            ready=session.liveTor?TorController.get(this).requireReadyRoute():null;
        }catch(java.io.IOException | crypto.crab.app.purl.utils.SharingServerConfig.Invalid missing){
            refreshSetup.run();return;
        }
        session.liveReady=ready;
        final boolean tor=session.liveTor,fileOnly=session.liveFileOnly;final int limit=session.liveLimitMiB;final String code=session.liveCode;final long generation=session.actionGeneration();final var servers=session.liveServers;
        final boolean receive=session.liveReceive;
        final var reviewedItem=session.item;
        final boolean zorro=isZorro(this);
        final var content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0,dp(4),0,dp(8));
        final var cards=new ArrayList<LibraryWarnings.Card>();
        if(!receive && session.item.kind()==OwnedLibraryClient.Kind.RAW_PAGE)
            cards.add(new LibraryWarnings.Card(R.string.library_raw_page,getText(R.string.library_raw_notice),false));
        cards.add(receive?new LibraryWarnings.Card(R.string.live_receive_scan_title,getText(R.string.live_receive_scan_risk),true):sendScanWarning(true));
        final boolean[] current={false};
        final BooleanSupplier reviewing=()->current[0] && modeLive() && !session.busy && confirmation!=null && confirmation.isShowing();
        final var warning=receive
            ?scanWarnings(WarningScope.REVIEW_RECEIVE,cards,reviewing,R.string.live_receive_scan_title,R.string.live_receive_review_scan_status)
            :scanWarnings(WarningScope.REVIEW_SEND,cards,reviewing,R.string.live_review_scan_title,R.string.live_review_scan_title,R.id.live_review_file_scan_status);
        final TextView cue=!receive && zorro?offerLine(getText(R.string.live_review_send_guidance),14,true,false,8):null;
        if(receive)reviewReceive(content,warning,servers,tor,(fileOnly
                ? crypto.crab.app.purl.model.ArchiveLimits.current() : session.liveArchive).transfer(limit,fileOnly));
        else reviewSend(content,warning,cue,servers,tor,limit);
        final var scroll=new android.widget.ScrollView(this);
        scroll.addView(content);
        final var title=pinnedScreenTitle(receive?R.string.live_review_connection:R.string.live_review_send);
        if(!zorro)title.setGravity(android.view.Gravity.CENTER);
        final var dialog=dialogBuilder()
            .setCustomTitle(title)
            .setView(scroll)
            .setPositiveButton(receive?R.string.live_receive_review_connect:R.string.live_create_reviewed_code,(d,w)->{
            if(d!=confirmation || !confirmation.isShowing() || !isSafeContext(this) || session.busy || generation!=session.actionGeneration()
                    || revision!=session.receiveRevision() || !(receive?session.canReviewReceive():session.canReviewSend())
                    || !session.liveConsent || session.liveReceive!=receive || session.item!=reviewedItem || session.liveTor!=tor || session.liveFileOnly!=fileOnly || session.liveLimitMiB!=limit || !session.liveCode.equals(code) || session.liveServers!=servers)return;
            confirmation=null;
            if(ready!=session.liveReady || ready!=null && !ready.isCurrent()){refreshSetup.run();return;}
            session.startLive(limit);
        }).setNegativeButton(android.R.string.cancel,null).create();
        dismissConfirmation();confirmation=dialog;current[0]=true;
        dialog.setOnDismissListener(d->{current[0]=false;if(d==confirmation)confirmation=null;});
        ScreenCapturePolicy.showDialog(dialog,this);
        if(narrowDecisionDialog())insetDecisionDialog(dialog);
        else {
            final View panel=dialog.findViewById(androidx.appcompat.R.id.parentPanel);
            if(panel!=null)panel.setPadding(dp(14),0,dp(14),dp(10));
        }
        scroll.setVerticalScrollBarEnabled(false);
        dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE)
            .setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(this,R.attr.purlText));
        final var positive=dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        final var key=getDrawable(zorro?R.drawable.e_ic_key:R.drawable.b_ic_key).mutate();
        key.setTint(positive.getCurrentTextColor());
        positive.setCompoundDrawablesRelativeWithIntrinsicBounds(key,null,null,null);
        positive.setCompoundDrawablePadding(dp(6));
        if(cue!=null){
            cue.setOnClickListener(v->positive.requestFocus());
            cue.setFocusable(true);
        }
    }
    private void reviewReceive(LinearLayout content,View warning,crypto.crab.app.purl.utils.SharingServerConfig servers,
            boolean tor,crypto.crab.app.purl.model.ArchiveLimits.Transfer reviewed){
        final boolean zorro=isZorro(this);
        if(zorro){
            final var guidance=offerLine(getText(R.string.live_receive_review_guidance),14,false,false,4);
            content.addView(neutralSpeech(guidance,false));
        }
        final var summary=reviewPanel();
        summary.setPadding(dp(12),dp(6),dp(12),dp(10));
        final var facts=LibraryViews.metadata(this);
        facts.setPadding(dp(10),dp(4),dp(10),dp(8));
        addSessionFact(facts,R.string.library_warning_receive_mode,getText(reviewed.fileOnly()?R.string.live_mode_file_short:R.string.live_mode_preview_short));
        addSessionFact(facts,R.string.library_warning_receive_limit,receiveLimitText(ReceiveLimits.from(reviewed)));
        addSessionFact(facts,R.string.live_review_route,getText(tor?R.string.live_tor:R.string.live_direct));
        facts.addView(offerLine(getText(R.string.live_receive_sender_code),14,true,false,6));
        final var reviewedCode=liveCodeText(session.liveCode,false);
        reviewedCode.setSaveEnabled(false);
        reviewedCode.setTextSize(16);
        facts.addView(reviewedCode);
        summary.addView(facts);
        addReviewServersSection(summary,servers);
        content.addView(summary);
        content.addView(warning);
        addReviewPrivacySummary(content,tor);
        final var details=new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(2),0,dp(2),dp(4));
        details.addView(offerLine(getText(R.string.live_receive_review_after_connect),14,false,false,4));
        details.addView(offerLine(getText(R.string.live_review_security),14,false,false,6));
        details.addView(offerLine(getText(R.string.live_one_use),14,false,false,6));
        details.addView(offerLine(getText(R.string.live_stay_active),14,false,false,4));
        content.addView(reviewDetailsDisclosure(details));
    }
    private void reviewSend(LinearLayout content,View warning,TextView cue,crypto.crab.app.purl.utils.SharingServerConfig servers,
            boolean tor,int limit){
        if(cue!=null)content.addView(neutralSpeech(cue,true));
        final var summary=reviewPanel();
        summary.setPadding(dp(12),dp(6),dp(12),dp(10));
        summary.addView(offerLine(session.item.kind()==OwnedLibraryClient.Kind.OPAQUE?
            getText(R.string.live_file):kind(session.item),15,true,false,2));
        summary.addView(offerLine(getText(R.string.live_offered_filename),13,false,true,4));
        final var name=offerLine(offeredSendName(),15,true,false,2);
        name.setTypeface(android.graphics.Typeface.MONOSPACE,android.graphics.Typeface.BOLD);
        summary.addView(name);
        summary.addView(offerLine(getString(R.string.live_bytes,session.liveTotal),14,false,true,3));
        final boolean stackMeta=getResources().getConfiguration().fontScale>=1.5f;
        final var routeAndLimit=new LinearLayout(this);
        routeAndLimit.setOrientation(stackMeta?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        final var route=new LinearLayout(this);
        final var limitCol=new LinearLayout(this);
        route.setOrientation(LinearLayout.VERTICAL);
        limitCol.setOrientation(LinearLayout.VERTICAL);
        addSessionFact(route,R.string.live_review_route,getText(tor?R.string.live_tor:R.string.live_direct));
        addSessionFact(limitCol,R.string.live_limit_title,getString(R.string.live_limit_value_text,limit));
        routeAndLimit.addView(route,new LinearLayout.LayoutParams(stackMeta?ViewGroup.LayoutParams.MATCH_PARENT:0,ViewGroup.LayoutParams.WRAP_CONTENT,stackMeta?0:1));
        routeAndLimit.addView(limitCol,new LinearLayout.LayoutParams(stackMeta?ViewGroup.LayoutParams.MATCH_PARENT:0,ViewGroup.LayoutParams.WRAP_CONTENT,stackMeta?0:1));
        summary.addView(routeAndLimit);
        addReviewServersSection(summary,servers);
        content.addView(summary);
        if(warning!=null)content.addView(warning);
        addReviewPrivacySummary(content,tor);
        final var details=new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(dp(2),0,dp(2),dp(4));
        details.addView(offerLine(getText(R.string.live_review_security),14,false,false,4));
        details.addView(offerLine(getText(R.string.live_one_use),14,false,false,6));
        details.addView(offerLine(getText(R.string.library_warning_session_terms),14,false,false,4));
        content.addView(reviewDetailsDisclosure(details));
    }
    private void addReviewServersSection(LinearLayout parent,crypto.crab.app.purl.utils.SharingServerConfig servers){
        parent.addView(offerLine(getText(reviewedServerName(servers)),14,true,false,8));
        parent.addView(reviewAddresses(servers));
        if(servers.mode()==crypto.crab.app.purl.utils.SharingServerConfig.Mode.CUSTOM)
            parent.addView(offerLine(getText(R.string.sharing_matching_help),13,false,true,6));
    }
    private void addReviewPrivacySummary(LinearLayout content,boolean tor){
        content.addView(offerLine(getText(tor?R.string.sharing_privacy_help:R.string.live_direct_visibility),14,false,false,6));
        content.addView(offerLine(getText(R.string.library_warning_code_access),14,true,false,4));
    }
    private View reviewDetailsDisclosure(LinearLayout details){
        final boolean zorro=isZorro(this);
        final var panel=LibraryViews.card(this,false);
        if(zorro)panel.setBackgroundResource(R.drawable.e_bg_panel);
        panel.setPadding(dp(10),0,dp(10),dp(6));
        final boolean[] open={false};
        final var toggle=button(R.id.live_review_details,R.string.live_review_details,()->{});
        toggle.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        toggle.setStrokeWidth(0);
        toggle.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(this,R.attr.purlText));
        toggle.setPaddingRelative(0,0,0,0);
        toggle.setInsetTop(0);toggle.setInsetBottom(0);
        toggle.setGravity(android.view.Gravity.START|android.view.Gravity.CENTER_VERTICAL);
        ((LinearLayout.LayoutParams)toggle.getLayoutParams()).topMargin=0;
        final var leading=getDrawable(zorro?R.drawable.e_ic_server:R.drawable.b_ic_info);
        toggle.setIcon(leading);
        toggle.setIconTint(toggle.getTextColors());
        toggle.setIconGravity(MaterialButton.ICON_GRAVITY_START);
        final Runnable sync=()->{
            details.setVisibility(open[0]?View.VISIBLE:View.GONE);
            toggle.setStateDescription(getString(open[0]?R.string.design_disclosure_expanded:R.string.design_disclosure_collapsed));
            reviewCueIcon(toggle,LibraryViews.icon(this,open[0]?R.drawable.b_ic_expand_less_s:R.drawable.b_ic_expand_more_s,
                open[0]?R.drawable.e_ic_expand_less:R.drawable.e_ic_expand_more));
        };
        toggle.setOnClickListener(v->{
            if(!v.isAttachedToWindow())return;
            open[0]=!open[0];
            sync.run();
        });
        panel.addView(toggle);
        panel.addView(details);
        sync.run();
        return panel;
    }
    private int reviewedServerName(crypto.crab.app.purl.utils.SharingServerConfig servers){
        return servers.mode()==crypto.crab.app.purl.utils.SharingServerConfig.Mode.OFFICIAL?
            R.string.library_warning_official_servers:R.string.sharing_custom;
    }
    private LinearLayout reviewAddresses(crypto.crab.app.purl.utils.SharingServerConfig servers){
        final boolean paper=isZorro(this);
        final var facts=paper?LibraryViews.metadata(this):new LinearLayout(this);
        facts.setOrientation(LinearLayout.VERTICAL);
        if(paper)facts.setPadding(dp(8),dp(4),dp(8),dp(6));
        addReviewEndpoint(facts,R.string.sharing_label_mailbox,servers.mailboxUrl());
        addReviewEndpoint(facts,R.string.sharing_label_relay,servers.fileRelay().authority());
        return facts;
    }
    private LinearLayout reviewPanel(){
        final var panel=LibraryViews.card(this,false);
        if(isZorro(this))panel.setBackgroundResource(R.drawable.e_bg_panel);
        return panel;
    }
    private View clearReviewCue(TextView cue){
        final var frame=new android.widget.FrameLayout(this);
        final var accent=new android.graphics.drawable.GradientDrawable();
        accent.setColor(getColor(R.color.b_primary));
        accent.setCornerRadius(dp(9));
        frame.setBackground(accent);
        frame.setLayoutParams(LibraryViews.match(this,8));
        final var surface=new android.graphics.drawable.GradientDrawable();
        surface.setColor(getColor(R.color.b_surface));
        surface.setStroke(dp(1),getColor(R.color.b_outline_variant));
        surface.setCornerRadius(dp(9));
        cue.setBackground(surface);
        cue.setMinHeight(dp(48));
        cue.setGravity(android.view.Gravity.CENTER_VERTICAL);
        cue.setPadding(dp(10),dp(4),dp(10),dp(4));
        final var inset=new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        inset.setMarginStart(dp(3));
        frame.addView(cue,inset);
        reviewCueIcon(cue,R.drawable.b_ic_expand_more_s);
        return frame;
    }
    private void reviewCueIcon(TextView control,int icon){
        final var chevron=getDrawable(icon).mutate();
        chevron.setTint(control.getCurrentTextColor());
        chevron.setBounds(0,0,dp(16),dp(16));
        final var existing=control.getCompoundDrawablesRelative();
        control.setCompoundDrawablesRelative(existing[0],null,chevron,null);
        control.setCompoundDrawablePadding(dp(8));
    }
    private void addReviewEndpoint(LinearLayout panel,int label,String canonical){
        panel.addView(offerLine(getText(label),13,true,true,4));
        final var value=offerLine(canonical,13,false,false,1);
        value.setTypeface(android.graphics.Typeface.MONOSPACE);
        value.setTextDirection(View.TEXT_DIRECTION_LTR);
        panel.addView(value);
    }
    private String offeredSendName(){
        return session.item.kind()==OwnedLibraryClient.Kind.OPAQUE?session.liveFileName:
            crypto.crab.app.purl.live.LiveFilePolicy.reviewedName(session.item.kind()==OwnedLibraryClient.Kind.SELECTED_POST);
    }
    private void showServerFacts(LinearLayout content,crypto.crab.app.purl.utils.SharingServerConfig servers){
        final String host=servers.fileRelay().host();
        addFileFact(content,R.string.sharing_label_mailbox,servers.mailboxUrl());
        addFileFact(content,R.string.sharing_label_relay,(host.contains(":")?"["+host+"]":host)+":"+servers.fileRelay().port());
    }
    private void exportOpaque() {
        if(session.busy || session.picker || session.state!=PrivateLibrarySession.State.OPAQUE)return;
        final var builder=session.localFile()?receivedWarningDialog(R.string.live_export_warning):receivedSaveDialog();
        final var dialog=builder.setPositiveButton(R.string.live_save,(d,w)->{
            if(d!=confirmation || !confirmation.isShowing() || session.busy || !isSafeContext(this))return;
            confirmation=null;session.picker=true;
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),EXPORT_OPAQUE);}
            catch(android.content.ActivityNotFoundException missing){session.picker=false;session.notice=PrivateLibrarySession.Notice.PROVIDER;render();}
        }).setNegativeButton(android.R.string.cancel,null).create();
        dismissConfirmation();confirmation=dialog;dialog.setOnDismissListener(d->{if(d==confirmation)confirmation=null;});ScreenCapturePolicy.showDialog(dialog,this);
        if(!session.localFile())insetDecisionDialog(dialog);
    }
    private AlertDialog.Builder receivedSaveDialog(){
        final var content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        final String risk=getString(R.string.live_received_save_risk)+"\n"+getString(R.string.live_received_partial_risk);
        if(isZorro(this)){
            final var message=offerLine(risk,15,false,false,0);
            message.setId(R.id.live_received_warning_message);
            final var speech=LibraryViews.receivedSpeech(this,message,false);
            message.setPaddingRelative(dp(19),dp(13),dp(11),dp(9));
            content.addView(speech);
        }else{
            final var warning=offerLine(risk,15,false,false,4);
            final var shape=new android.graphics.drawable.GradientDrawable();
            shape.setColor(getColor(R.color.b_warn_container));
            shape.setStroke(dp(1),getColor(R.color.library_warning_utility_border));
            shape.setCornerRadius(dp(10));
            warning.setBackground(shape);
            warning.setTextColor(getColor(R.color.b_on_warn_container));
            warning.setPadding(dp(10),dp(8),dp(10),dp(8));
            content.addView(warning);
        }
        content.addView(offerLine(getText(R.string.live_received_save_folder),15,false,false,8));
        final var scroll=new android.widget.ScrollView(this);
        scroll.addView(content);
        return dialogBuilder().setCustomTitle(pinnedScreenTitle(R.string.live_received_save_title)).setView(scroll);
    }
    private TextView pinnedScreenTitle(int title){
        final boolean zorro=isZorro(this);
        final boolean narrowLarge=narrowDecisionDialog();
        final int titleSize=zorro?(narrowLarge?20:24):22;
        final var label=offerLine(getText(title),titleSize,true,false,0);
        label.setPadding(dp(narrowLarge?4:8),dp(10),dp(narrowLarge?4:8),dp(6));
        label.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        label.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        label.setAccessibilityHeading(true);
        if(zorro)label.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));
        return label;
    }
    private void showPreviewStorage(){
        if(session.busy || !isSafeContext(this))return;
        dismissConfirmation();
        final var panel=reviewPanel();
        final int inset=dp(narrowDecisionDialog()?8:12);
        panel.setPadding(inset,dp(8),inset,dp(10));
        if(session.state==PrivateLibrarySession.State.POST)
            panel.addView(storageLine(getText(R.string.library_conversion),2));
        panel.addView(storageLine(getText(R.string.library_private_notice),8));
        final var status=session.status;
        if(status!=null){
            panel.addView(storageLine(getString(R.string.library_pending_bytes,status.pending()),8));
            panel.addView(storageLine(getString(R.string.library_meter_bytes,status.kept()),4));
            panel.addView(storageLine(getString(R.string.library_meter_items,status.items()),4));
        }
        final var scroll=new android.widget.ScrollView(this);
        scroll.addView(panel);
        final var dialog=dialogBuilder().setCustomTitle(pinnedScreenTitle(R.string.library_preview_storage_details))
            .setView(scroll).setPositiveButton(R.string.close,null).create();
        confirmation=dialog;
        dialog.setOnDismissListener(d->{if(d==confirmation)confirmation=null;});
        ScreenCapturePolicy.showDialog(dialog,this);
        insetDecisionDialog(dialog);
        if(isZorro(this)){
            final View frame=dialog.findViewById(androidx.appcompat.R.id.parentPanel);
            if(frame!=null)frame.setPadding(dp(14),dp(6),dp(14),dp(14));
        }
    }
    private TextView storageLine(CharSequence copy,int top){
        final var line=offerLine(copy,narrowDecisionDialog()?14:15,false,false,top);
        line.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        line.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        return line;
    }
    private boolean narrowDecisionDialog(){
        final var configuration=getResources().getConfiguration();
        return configuration.fontScale>=1.5f && configuration.screenWidthDp<=360;
    }
    private void insetDecisionDialog(AlertDialog dialog){
        final View panel=dialog.findViewById(androidx.appcompat.R.id.parentPanel);
        final int inset=dp(narrowDecisionDialog()?3:9);
        if(panel!=null)panel.setPadding(inset,0,inset,dp(6));
    }
    private void renderRaw(Rows.Holder h){
        final String sourceLabel=DestinationLabels.savedSource(this, session.raw == null
                ? crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID : session.raw.document.sourceKind);
        final boolean zorro=isZorro(this);
        final var guidance=offerLine(getText(R.string.library_raw_links_start),15,false,false,0);
        if(zorro)h.add(neutralSpeech(guidance,false,R.drawable.library_zorro_padlock,false));
        else h.add(clearReviewCue(guidance));
        final var local=reviewPanel();
        final var heading=LibraryViews.section(this,getText(R.string.destination_offline_snapshot));
        LibraryViews.display(heading,getText(R.string.destination_offline_snapshot));
        heading.setPadding(0,0,0,0);
        local.addView(heading);
        final String state=getString(session.kept?R.string.library_kept:R.string.library_stamp_pending);
        final String bytes=session.item==null?"":getString(R.string.live_bytes,session.item.length());
        local.addView(LibraryViews.line(this,sourceLabel+" · "+bytes+" · "+state,14,false,true));
        if(session.raw!=null){
            local.addView(adapter.button(R.id.library_display_raw,R.string.library_display_raw,()->{
                cancelChild();session.rawDisplayRequested=true;render();
            }));
            if(session.rawDisplayRequested)addRawPage(local);
        }
        h.add(local);
        adapter.addFileScanWarnings(h,WarningScope.CONTENT,List.of(
            new LibraryWarnings.Card(R.string.library_raw_page,getText(R.string.library_raw_notice),true),scanWarning(true,false)));
        h.add(LibraryViews.section(this,getText(R.string.library_actions)));
        rawWait=LibraryViews.line(this,getText(R.string.library_raw_waiting),14,false,true);
        rawWait.setVisibility(session.rawReady?View.GONE:View.VISIBLE);
        h.add(rawWait);
        rawKeep=adapter.button(R.id.library_keep,session.kept?R.string.library_kept:R.string.library_keep,session::keep);
        setActionEnabled(rawKeep,!session.kept && session.rawReady,session.kept?DisabledActionStyle.Kind.DONE:DisabledActionStyle.Kind.LATER);
        final var owner=adapter;
        final var discard=button(R.id.library_delete,session.kept?R.string.library_delete:R.string.library_delete_pending,
            ()->{if(owner.actionCurrent())delete();},zorro?R.style.E_ThemeOverlay_Btn_Danger:R.style.B_ThemeOverlay_BtnOutlined);
        if(!zorro)paintClearOutlinedDiscard(discard);
        h.add(adapter.actionPair(rawKeep,discard));
        rawSend=adapter.button(R.id.live_send,R.string.live_send,()->session.openLive(false));
        setActionEnabled(rawSend,session.rawReady,DisabledActionStyle.Kind.LATER);
        h.add(rawSend);
        final var links=adapter.button(R.id.archive_links,R.string.archive_links,()->{});
        h.add(links);
        final var status=LibraryViews.line(this,"",14,false,true);
        status.setId(R.id.archive_links_status);
        h.add(status);
        h.action(R.id.library_preview_storage_details,R.string.library_preview_storage_details,this::showPreviewStorage);
        if(zorro)h.action(R.id.library_received_close,R.string.close,this::back);
        if(rawLinks!=null)rawLinks.replace(null);
        rawLinks=new ArchiveLinksController(this,session.rawTor,
            ()->resumed && !childPaused && !session.busy && session.state==PrivateLibrarySession.State.RAW && !session.selectionLost(),
            this::openRawLink,this::cancelChild,links,status);
        rawLinks.replace(session.raw==null?null:session.raw.document);
    }

    private void addRawPage(LinearLayout local){
        rawStatus=text(getString(R.string.library_working));
        local.addView(rawStatus);
        try {
            if(rawRenderer==null)rawRenderer=new RawPageRenderer(this,session.raw,ready->{
                session.rawReady=ready;if(rawSend!=null)setActionEnabled(rawSend,ready && !session.busy,DisabledActionStyle.Kind.LATER);
                if(rawKeep!=null)setActionEnabled(rawKeep,ready && !session.kept && !session.busy,session.kept?DisabledActionStyle.Kind.DONE:DisabledActionStyle.Kind.LATER);
                if(rawWait!=null)rawWait.setVisibility(ready?View.GONE:View.VISIBLE);
                if(rawStatus!=null)rawStatus.setText(ready?"":getString(rawRenderer!=null && rawRenderer.limited()?R.string.library_limit_error:R.string.library_raw_display_error));
            });
            else if(!rawRenderer.owns(session.raw))throw new java.io.IOException("Previous raw renderer remains owned by another page");
            if(rawRenderer.view.getParent() instanceof ViewGroup previous)previous.removeView(rawRenderer.view);
            if(session.rawReady)rawStatus.setText("");
            else if(rawRenderer.failed())rawStatus.setText(getString(rawRenderer.limited()?R.string.library_limit_error:R.string.library_raw_display_error));
            rawRenderer.view.setId(R.id.library_raw_view);
            rawRenderer.view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(480)));
            local.addView(rawRenderer.view);
        }catch(java.io.IOException|RuntimeException failure){session.rawDisplayRequested=false;rawStatus.setText(R.string.library_capability);}
    }
    private void cancelChild(){
        final var old=child;child=null;
        if(old!=null){
            if(old.drain!=null){old.drain.run();old.drain=null;}
            if(old.observation!=null){old.observation.close();old.observation=null;}
            if(old.listener!=null){
                crypto.crab.app.purl.tor.TorController.get(getApplicationContext()).removeListener(old.listener);
                old.listener=null;
            }
        }
    }
    private boolean currentChild(Child operation){return child==operation && resumed && !childPaused && isSafeContext(this)
        && !session.busy && session.state==PrivateLibrarySession.State.RAW && session.raw==operation.page
        && !session.selectionLost() && !operation.page.hasRenderer();}
    private void openRawLink(String destination, NativeRouteIdentity.Policy policy){
        if(!resumed || childPaused || session.busy || session.raw==null)return;
        if(!ArchiveChildRoute.permits(destination,policy))return;
        if(session.selectionLost()){session.fenceLostSelection();return;}
        cancelChild();
        // Consume display authority before preparing a different online renderer. Recovery is local and explicit.
        if(session.rawDisplayRequested || rawRenderer!=null){
            session.rawDisplayRequested=false;render();
        }
        if(!resumed || childPaused || session.busy || rawRenderer!=null
                || session.state!=PrivateLibrarySession.State.RAW || session.raw==null
                || session.raw.hasRenderer() || session.selectionLost())return;
        final var operation=new Child(destination,policy);child=operation;
        final var cancelDrain=session.drainForChild(operation.page,retired->{
            if(!currentChild(operation))return;
            operation.drain=null;
            if(!retired){cancelChild();childRefused();return;}
            prepareChild(operation);
        });
        if(child==operation)operation.drain=cancelDrain;
        else cancelDrain.run();
    }
    private void prepareChild(Child operation){
        final var policy=operation.policy;
        final var coordinator=NativeFormProxyCoordinator.getInstance(getApplicationContext());
        operation.observation=coordinator.observeAvailability(()->progressChild(operation));
        if(policy==NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION){
            final var controller=crypto.crab.app.purl.tor.TorController.get(getApplicationContext());controller.start();
            operation.generation=controller.snapshot().generation;
            operation.listener=snapshot->{
                if(!currentChild(operation))return;
                if(snapshot.generation!=operation.generation || snapshot.state==crypto.crab.app.purl.tor.TorController.State.FAILED){cancelChild();childRefused();return;}
                progressChild(operation);
            };controller.addListener(operation.listener);
        }
        progressChild(operation);
    }
    private void childRefused(){android.widget.Toast.makeText(this,R.string.archive_child_cancelled,android.widget.Toast.LENGTH_LONG).show();}
    private void progressChild(Child operation){
        if(!currentChild(operation))return;
        if(operation.policy==NativeRouteIdentity.Policy.TOR_HTTP_AND_ONION){
            final var controller=crypto.crab.app.purl.tor.TorController.get(getApplicationContext());
            if(controller.snapshot().generation!=operation.generation){cancelChild();childRefused();return;}
            if(controller.snapshot().state!=crypto.crab.app.purl.tor.TorController.State.READY)return;
            try{operation.ready=controller.requireReadyRoute();if(!operation.ready.isCurrent())throw new java.io.IOException("Retired route");}
            catch(java.io.IOException failure){cancelChild();childRefused();return;}
        }
        final var availability=NativeFormProxyCoordinator.getInstance().availability();
        if(availability==NativeFormProxyCoordinator.Availability.RETIREMENT_BLOCKED
                || availability==NativeFormProxyCoordinator.Availability.QUARANTINED || availability==NativeFormProxyCoordinator.Availability.FAILED){cancelChild();childRefused();return;}
        if(availability!=NativeFormProxyCoordinator.Availability.IDLE && availability!=NativeFormProxyCoordinator.Availability.READY)return;
        final Intent intent;
        try{intent=ArchiveOnlineActivity.intent(this,operation.destination,operation.policy,operation.ready);}
        catch(java.io.IOException failure){cancelChild();childRefused();return;}
        cancelChild();
        try{startActivity(intent);}catch(RuntimeException failure){ArchiveOnlineActivity.revoke(intent);childRefused();}
    }
    private static final class SingleRow extends RecyclerView.Adapter<SingleRow.Holder>{
        final View content;SingleRow(View content){this.content=content;}
        static final class Holder extends RecyclerView.ViewHolder{Holder(View v){super(v);}}
        public Holder onCreateViewHolder(ViewGroup parent,int type){return new Holder(content);}
        public void onBindViewHolder(Holder h,int p){}public int getItemCount(){return 1;}
    }
}
