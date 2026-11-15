package crypto.crab.app.purl.ui.web;

import static crypto.crab.app.purl.utils.LanguageUtils.updateBaseContextLocale;
import static crypto.crab.app.purl.utils.ViewUtils.isSafeContext;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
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
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.ui.DisabledActionStyle;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.DestinationLabels;
import crypto.crab.app.purl.utils.DisplayBreaks;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Native library, explicit saved selection and inert complete selected-post review. */
public final class PrivateLibraryActivity extends crypto.crab.app.purl.ui.AppearanceActivity {
    private static final int IMPORT=480,EXPORT_OPAQUE=481,IMPORT_FILE=482;
    // Three minimum touch targets and a small separation keep the list usable.
    private static final int MIN_CONTENT_VIEWPORT_DP=3*48+16;
    public static final String RECEIVE_LIVE="crypto.crab.app.purl.RECEIVE_LIVE";
    private boolean receiveEntry;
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
    private TextView rawStatus;
    private boolean resumed;
    private Button liveTorStart;
    private TextView liveTorStatus;
    private final crypto.crab.app.purl.tor.TorController.Listener liveReadiness=this::liveTorState;
    private void liveTorState(crypto.crab.app.purl.tor.TorController.Snapshot snapshot) {
        if(!isSafeContext(this) || liveTorStart==null || liveTorStatus==null)return;
        final boolean failed=snapshot.state==crypto.crab.app.purl.tor.TorController.State.FAILED;
        liveTorStart.setText(failed?R.string.tor_retry:R.string.live_start_tor);
        liveTorStatus.setText(snapshot.state==crypto.crab.app.purl.tor.TorController.State.READY?getString(R.string.live_tor_ready):
            failed?getString(R.string.live_tor_unavailable):snapshot.generation>0?getString(R.string.live_tor_wait):"");
    }
    private AlertDialog confirmation;
    private Child child;
    private final class Child {
        final RawSavedPage page=session.raw;
        final String destination;final NativeRouteIdentity.Policy policy;
        long generation;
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
        rows=findViewById(R.id.library_rows);rows.setLayoutManager(new LinearLayoutManager(this));
        final var root=findViewById(R.id.library_main);
        ViewCompat.setOnApplyWindowInsetsListener(root,(view,insets)->{
            final var bars=insets.getInsets(WindowInsetsCompat.Type.systemBars());
            final var ime=insets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom));return insets;
        });
        final var retained=getLastCustomNonConfigurationInstance();
        try{session=PrivateLibrarySession.acquire(this,retained instanceof PrivateLibrarySession p?p:null);}
        catch(IllegalStateException busy){showUnavailable();return;}
        lost=state!=null && state.getBoolean(LOST) && retained==null;
        findViewById(R.id.library_back).setOnClickListener(v->back());
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){back();}
        });
        session.attach(changed);
    }
    @Override public Object onRetainCustomNonConfigurationInstance(){return session;}
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean(LOST,true);super.onSaveInstanceState(state);}
    @Override protected void onStart(){super.onStart();crypto.crab.app.purl.tor.TorController.get(this).addListener(liveReadiness);}
    @Override protected void onResume(){
        super.onResume();resumed=true;if(language!=null && !language.equals(SharedPreferencesUtils.getAppLanguage(this)))recreate();
    }
    @Override protected void onStop(){crypto.crab.app.purl.tor.TorController.get(this).removeListener(liveReadiness);resumed=false;dismissConfirmation();cancelChild();if(rawLinks!=null)rawLinks.dismiss();super.onStop();}
    @Override protected void onDestroy(){
        clearViews();if(session!=null){session.detach(changed);if(!isChangingConfigurations())session.close();}super.onDestroy();
    }
    private void showUnavailable(){
        final var layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(text(getString(R.string.library_closing)));final var close=button(R.id.library_back,R.string.close,this::finish);layout.addView(close);
        rows.setAdapter(new SingleRow(layout));findViewById(R.id.library_back).setOnClickListener(v->finish());
    }
    private void back(){
        if(session==null){finish();return;}
        if(session.state==PrivateLibrarySession.State.LIVE){session.leaveLive();return;}
        if(session.busy){if(!session.committing())session.cancel();return;}
        if(session.state==PrivateLibrarySession.State.LIBRARY || session.state==PrivateLibrarySession.State.UNAVAILABLE){finish();return;}
        if(session.kept){session.backToLibrary();return;}
        confirm(R.string.library_abandon_question,session::backToLibrary);
    }
    /** The skin's dialog with only its body scrolling: title and actions stay inside the window at large text and on short screens. */
    private AlertDialog.Builder dialogBuilder(){return new AlertDialog.Builder(this,isZorro(this)?R.style.E_Dialog_Pinned:R.style.B_Dialog_Pinned);}
    private void confirm(int message,Runnable yes){
        dismissConfirmation();final long generation=session.actionGeneration();
        final var dialog=dialogBuilder().setMessage(DisplayBreaks.text(getString(message)))
            .setPositiveButton(R.string.library_delete,(d,w)->{
                if(d!=confirmation || !confirmation.isShowing() || session.busy
                        || generation!=session.actionGeneration() || !isSafeContext(this))return;
                confirmation=null;yes.run();
            })
            .setNegativeButton(android.R.string.cancel,null).create();
        confirmation=dialog;dialog.setOnDismissListener(d->{if(d==confirmation)confirmation=null;});
        ScreenCapturePolicy.showDialog(dialog,this);
    }
    private void dismissConfirmation(){final var prior=confirmation;confirmation=null;if(prior!=null)prior.dismiss();}
    private void delete(){if(session.kept)confirm(R.string.library_delete_question,session::delete);else session.delete();}
    private void picker(){
        if(session.busy || session.picker || session.state!=PrivateLibrarySession.State.LIBRARY)return;
        session.picker=true;lost=false;
        final var intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        try{startActivityForResult(intent,IMPORT);}catch(android.content.ActivityNotFoundException failure){session.picker=false;session.notice=PrivateLibrarySession.Notice.PROVIDER;render();}
    }
    private void showFileLimit(){
        if(session.busy || session.liveRunning || !isSafeContext(this))return;
        dismissConfirmation();
        final var input=new android.widget.EditText(this);input.setId(R.id.live_limit_value);input.setSingleLine(true);input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setText(Integer.toString(session.liveLimitMiB));
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});input.setContentDescription(getString(R.string.live_limit_title));
        final var content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(8),dp(20),dp(8));
        content.addView(LibraryViews.line(this,getString(R.string.live_limit_help),14,false,true));content.addView(input);
        final var dialog=dialogBuilder().setTitle(R.string.live_limit_title).setView(content).setPositiveButton(R.string.save,(d,w)->{}).setNegativeButton(android.R.string.cancel,null).create();
        confirmation=dialog;dialog.setOnDismissListener(d->{if(d==confirmation)confirmation=null;});ScreenCapturePolicy.showDialog(dialog,this);
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(dialog!=confirmation || session.busy || session.liveRunning || !isSafeContext(this))return;
            try{final int mib=Integer.parseInt(input.getText().toString());crypto.crab.app.purl.live.LiveFilePolicy.configuredBytes(mib);
                confirmation=null;dialog.dismiss();session.updateFileLimit(mib);
            }catch(IllegalArgumentException invalid){input.setError(getString(R.string.live_limit_invalid));}
        });
    }
    private void filePicker(){
        if(!session.liveLimitAvailable){showFileLimit();return;}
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
        liveTorStart=null;liveTorStatus=null;dismissConfirmation();cancelChild();if(rawLinks!=null){rawLinks.replace(null);rawLinks=null;}rawKeep=null;rawSend=null;rawStatus=null;clearPinned();
        if(rawRenderer!=null)try{rawRenderer.destroy();rawRenderer=null;}
        catch(java.io.IOException|RuntimeException failure){if(session!=null)session.rendererRetirementFailed();}
        if(adapter==null)return;rendering=true;
        try{adapter.clear();rows.setAdapter(null);rows.getRecycledViewPool().clear();adapter=null;}finally{rendering=false;}
    }
    private void render(){
        if(session==null || !isSafeContext(this))return;
        // A fresh Receive entry is offered by the first non-busy result only, whatever state it is: a later library state never starts it.
        if(receiveEntry && !session.busy){receiveEntry=false;if(session.state==PrivateLibrarySession.State.LIBRARY){session.openLive(true);return;}}
        clearViews();rendering=true;
        try{adapter=new Rows();bindHeader(adapter.mode);rows.setAdapter(adapter);adapter.bindPinned();findViewById(R.id.library_back).setEnabled(!session.committing());}
        finally{rendering=false;}
    }
    /** Each state names itself in the app bar (Zorro adds its subtitle); only the presentation of the state the session already owns. */
    private void bindHeader(PrivateLibrarySession.State mode){
        final var title=(TextView)findViewById(R.id.library_title);final var subtitle=(TextView)findViewById(R.id.library_subtitle);
        final boolean zorro=isZorro(this);int name=zorro?R.string.library_title:R.string.appearance_library;String sub=null;
        switch(mode){
            case CHOICE->{if(zorro){name=R.string.library_title_imported;sub=getString(R.string.library_sub_pending,getString(R.string.library_sub_choose));}}
            case SELECT->name=R.string.library_choose_post;
            case POST->name=R.string.library_selected_post;
            case RAW->{name=R.string.library_raw_page;if(zorro)sub=getString(R.string.library_sub_pending,getString(R.string.destination_offline_snapshot));}
            case OPAQUE->name=session.localFile()?R.string.live_local_file_ready:R.string.library_title_received;
            case LIVE->{if(zorro){name=R.string.live_title;sub=getString(R.string.live_subtitle);}else name=session.liveReceive?R.string.live_receive:R.string.live_send;}
            default->{}
        }
        title.setText(name);
        if(subtitle!=null){subtitle.setText(sub==null?"":sub);subtitle.setVisibility(sub==null?View.GONE:View.VISIBLE);}
        // Zorro's Refresh / retry cleanup is the named header icon; it runs the existing reload and is only usable in the Library list.
        final View refresh=findViewById(R.id.library_refresh);
        if(refresh!=null && isZorro(this) && refresh.getParent() instanceof LinearLayout){
            final boolean listed=mode==PrivateLibrarySession.State.LIBRARY || mode==PrivateLibrarySession.State.WORKING || mode==PrivateLibrarySession.State.OPENING;
            refresh.setVisibility(listed?View.VISIBLE:View.GONE);
            refresh.setEnabled(mode==PrivateLibrarySession.State.LIBRARY);refresh.setAlpha(mode==PrivateLibrarySession.State.LIBRARY?1f:0.45f);
            refresh.setOnClickListener(v->{if(!rendering && isSafeContext(this) && adapter!=null && adapter.libraryCurrent()){lost=false;session.reload();}});
        }
        // Wide windows keep the two-pane Library at full width; every decision/preview screen keeps a reading measure.
        final var column=findViewById(R.id.library_column);
        if(column!=null && column.getLayoutParams() instanceof androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp){
            lp.matchConstraintMaxWidth=mode==PrivateLibrarySession.State.LIBRARY?dp(1120):getResources().getDimensionPixelSize(R.dimen.library_reading_max);
            column.setLayoutParams(lp);
        }
    }
    private void clearPinned(){
        final var bar=(ViewGroup)findViewById(R.id.library_pinned_bar);if(bar==null)return;
        for(int i=bar.getChildCount()-1;i>=0;i--){final var v=bar.getChildAt(i);if(v.getId()==R.id.library_pinned_title || v.getId()==R.id.library_pinned_flow)continue;bar.removeViewAt(i);}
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
    private TextView mono(String value){
        final var v=text(value);v.setTypeface(android.graphics.Typeface.MONOSPACE);v.setTextSize(22);v.setTextIsSelectable(true);
        // A selectable transfer code is the canonical value, including for the platform Copy
        // menu. Android can wrap its existing hyphens without inserting display characters.
        v.setText(value);v.setContentDescription(null);
        v.setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE);
        v.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        v.setPadding(dp(14),dp(12),dp(14),dp(12));
        v.setBackgroundResource(isZorro(this)?R.drawable.e_bg_well:R.drawable.b_bg_round12);
        if(!isZorro(this))v.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.b_primary_container)));
        return v;
    }
    private View progress(long done,long total){
        final var bar=new android.widget.ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(total>0?(int)Math.min(Integer.MAX_VALUE,total):1);bar.setProgress((int)Math.min(Integer.MAX_VALUE,Math.max(0,done)));
        bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final var params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(12));params.topMargin=dp(8);bar.setLayoutParams(params);return bar;
    }
    /** Skin buttons: Primary (Keep/Import/Start), Danger (Delete/Decline; Clear's Delete and Decline are red text buttons, never a filled invitation beside the filled Receive), otherwise Outlined; same actions, same ids. */
    private Button button(int id,int label,Runnable click){
        final boolean danger = id == R.id.library_delete || id == R.id.live_decline;
        final boolean primary = id == R.id.library_keep || (id == R.id.library_choose_post && isZorro(this)) || id == R.id.library_import || id == R.id.live_start || id == R.id.live_accept;
        final boolean zorro = isZorro(this);
        final int overlay = zorro ? (danger ? R.style.E_ThemeOverlay_Btn_Danger : primary ? R.style.E_ThemeOverlay_Btn_Primary : R.style.E_ThemeOverlay_Btn_Outlined)
                : (danger ? R.style.B_ThemeOverlay_BtnDangerText : primary ? R.style.B_ThemeOverlay_BtnFilled : R.style.B_ThemeOverlay_BtnOutlined);
        final var b=new com.google.android.material.button.MaterialButton(new android.view.ContextThemeWrapper(this, overlay));
        final int shortLabel=label==R.string.library_prepare?R.string.library_prepare_short:
            label==R.string.library_delete_pending?R.string.library_delete_pending_short:label;
        b.setId(id);b.setText(DisplayBreaks.text(getString(shortLabel)));b.setAllCaps(false);b.setMinHeight(dp(48));
        if(shortLabel!=label)b.setContentDescription(getString(label));
        final int glyph=buttonIcon(id);
        if(glyph!=0){b.setIcon(getDrawable(glyph));b.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);b.setIconPadding(dp(8));b.setIconTint(b.getTextColors());}
        final var params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin=dp(8);b.setLayoutParams(params);
        b.setOnClickListener(v->{if(!rendering && isSafeContext(PrivateLibraryActivity.this))click.run();});return b;
    }
    /** The design's "outline + icon + verb" glyph of each command; decoration only (ids and actions are the owner's). */
    private int buttonIcon(int id){
        final boolean z=isZorro(this);
        if(id==R.id.library_keep || id==R.id.library_prepare)return z?R.drawable.e_ic_check:R.drawable.b_ic_check;
        if(id==R.id.library_delete)return z?R.drawable.e_ic_delete:R.drawable.b_ic_delete;
        if(id==R.id.live_send)return z?R.drawable.e_ic_send:R.drawable.b_ic_send;
        if(id==R.id.library_edit || id==R.id.library_choose_post)return z?R.drawable.e_ic_edit:R.drawable.b_ic_edit;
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
    private void joinSegments(com.google.android.material.button.MaterialButton send,com.google.android.material.button.MaterialButton receive,boolean receiveSelected){
        final boolean zorro=isZorro(this);
        // The inner corners are squared by the row, which alone knows whether the segments sit side by side or stacked.
        for(final var segment:new com.google.android.material.button.MaterialButton[]{send,receive}){
            final boolean selected=segment==(receiveSelected?receive:send);
            if(zorro){
                segment.setBackgroundTintList(getColorStateList(R.color.e_toggle_bg));
                segment.setStrokeColor(getColorStateList(R.color.e_toggle_stroke));
                segment.setStrokeWidth(dp(2));
                segment.setTextColor(getColorStateList(R.color.e_toggle_text));
                segment.setIconTint(getColorStateList(R.color.e_toggle_text));
            } else {
                segment.setBackgroundTintList(android.content.res.ColorStateList.valueOf(selected?getColor(R.color.b_primary_container):android.graphics.Color.TRANSPARENT));
                segment.setStrokeColor(android.content.res.ColorStateList.valueOf(getColor(R.color.b_outline)));
                segment.setStrokeWidth(dp(1));
                segment.setTextColor(getColor(selected?R.color.b_on_primary_container:R.color.b_on_bg));
                segment.setIconTint(android.content.res.ColorStateList.valueOf(getColor(selected?R.color.b_on_primary_container:R.color.b_on_bg)));
            }
            // Only the selected segment carries the check glyph, so the unselected label keeps the same inset as a plain button.
            segment.setIcon(selected?getDrawable(zorro?R.drawable.e_ic_check_toggle:R.drawable.b_ic_check):null);
            segment.setIconGravity(com.google.android.material.button.MaterialButton.ICON_GRAVITY_TEXT_START);
            segment.setCheckable(true);segment.setChecked(selected);
            // A tap must not flip the visual selection: only the real direction state selects a segment.
            segment.addOnCheckedChangeListener((view,checked)->{if(checked!=selected)view.post(()->view.setChecked(selected));});
        }
    }
    /**
     * Clear: Material outlined field; Zorro: its well. In both skins the label sits outside the box (see {@link #label}) in full, because a Material
     * floating label is single-line and would be ellipsized at 200% text or in long translations. The description names the field.
     */
    private EditText edit(int id,int label,String value,int maximum,Consumer<String> changed){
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
            if(!rendering && !session.busy)changed.accept(s.toString());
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
    private String notice(){
        final var actual=switch(session.notice){
            case NONE->"";case FORMAT->getString(R.string.library_format_error);
            case SOURCE->getString(R.string.library_source_error);case PROVIDER->getString(R.string.library_provider_error);
            case LIMIT->getString(R.string.library_limit_error);case FILE_LIMIT->getString(R.string.live_file_limit_error,session.fileLimitNoticeMiB);case CANCELLED->getString(R.string.library_cancelled);
            case CLEANUP->getString(R.string.library_cleanup_error);case CAPABILITY->getString(R.string.library_capability);
            case STORAGE->getString(R.string.library_storage_error);
        };
        return (lost || session.recoveredDecision)?getString(R.string.library_lost)+(actual.isEmpty()?"":"\n"+actual):actual;
    }
    private final class Rows extends RecyclerView.Adapter<Rows.Holder> {
        final List<Holder> holders=new ArrayList<>();
        final PrivateLibrarySession.State mode=session.liveRunning?PrivateLibrarySession.State.LIVE:session.busy?PrivateLibrarySession.State.WORKING:session.state;
        final long generation=session.actionGeneration();
        final SelectedPostDraft draft=mode==PrivateLibrarySession.State.SELECT?session.draft:null;
        final int selected=mode==PrivateLibrarySession.State.SELECT?session.draft.count():0;
        final int candidates=mode==PrivateLibrarySession.State.SELECT?session.draft.candidates().size():0;
        /** Short screens carry decisions in the scrolling content. A measured fallback below also handles large text. */
        boolean inline=getResources().getConfiguration().screenHeightDp<560;
        final List<View> inlineViews=new ArrayList<>();
        int decisionTitle=R.string.library_pinned_decide;
        android.view.ViewTreeObserver.OnGlobalLayoutListener viewportListener;
        Rows(){if(inline)decisionTitle=collectDecision(inlineViews);}
        private boolean wide(){return getResources().getBoolean(R.bool.clean_original_expanded);}
        private int baseCount(){return switch(mode){
            case LIBRARY->wide()||zorro()?1:1+session.items.size();case SELECT->2+selected+candidates;
            case POST->3;default->1;
        };}
        private boolean current(){
            return adapter==this && sameOperation()
                && (mode!=PrivateLibrarySession.State.SELECT || session.draft==draft
                    && draft.count()==selected && session.textEdits.size()==selected);
        }
        private boolean sameOperation(){
            return generation==session.actionGeneration()
                && mode==(session.liveRunning?PrivateLibrarySession.State.LIVE:session.busy?PrivateLibrarySession.State.WORKING:session.state);
        }
        boolean libraryCurrent(){return mode==PrivateLibrarySession.State.LIBRARY && sameOperation();}
        private boolean actionCurrent(){return mode==PrivateLibrarySession.State.SELECT?current():sameOperation();}
        private Button button(int id,int label,Runnable click){
            return PrivateLibraryActivity.this.button(id,label,()->{if(actionCurrent())click.run();});
        }
        private EditText edit(int id,int label,String value,int maximum,Consumer<String> changed){
            return PrivateLibraryActivity.this.edit(id,label,value,maximum,v->{if(actionCurrent())changed.accept(v);});
        }
        final class Holder extends RecyclerView.ViewHolder {
            final LinearLayout body;final List<TextView> texts=new ArrayList<>();final List<ImageView> images=new ArrayList<>();
            Holder(LinearLayout body){super(body);this.body=body;}
            void clear(){final boolean prior=rendering;rendering=true;try{for(final var t:texts)t.setText("");for(final var i:images)i.setImageDrawable(null);texts.clear();images.clear();body.removeAllViews();}finally{rendering=prior;}}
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
                // Library entries are themselves cards; every other row is one designed panel.
                final boolean entry=mode==PrivateLibrarySession.State.LIBRARY && position>0;
                if(entry || position==0){h.body.setBackground(null);h.body.setPadding(0,0,0,0);}
                else{h.body.setBackgroundResource(isZorro(PrivateLibraryActivity.this)?R.drawable.e_bg_panel_flat:R.drawable.b_bg_round16_outline);h.body.setPadding(dp(16),dp(8),dp(16),dp(12));}
                // RecyclerView may still deliver a binding for a retired layout.
                // Its captured counts grant no access to the replacement draft.
                if(!current())return;
                if(position==0){header(h);return;}
                if(position==baseCount() && !inlineViews.isEmpty()){inlineDecision(h);return;}
                switch(mode){
                    case LIBRARY->h.add(keptRow(session.items.get(position-1)));
                    case SELECT->{if(position<=selected)selection(h,position-1);else if(position==selected+1)h.text(R.string.library_candidates);else candidate(h,position-selected-2);}
                    case POST->{if(position==1)record(h);else navigation(h);}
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
                case SELECT->{views.add(button(R.id.library_prepare,R.string.library_prepare,session::previewSelected));views.add(button(R.id.library_delete,R.string.library_delete_pending,session::delete));}
                case POST->{final var keep=button(R.id.library_keep,session.kept?R.string.library_kept:R.string.library_keep,session::keep);setActionEnabled(keep,!session.kept,DisabledActionStyle.Kind.DONE);views.add(keep);
                    views.add(button(R.id.library_delete,session.kept?R.string.library_delete:R.string.library_delete_pending,PrivateLibraryActivity.this::delete));}
                case RAW->{rawKeep=button(R.id.library_keep,session.kept?R.string.library_kept:R.string.library_keep,session::keep);
                    setActionEnabled(rawKeep,!session.kept && session.rawReady,session.kept?DisabledActionStyle.Kind.DONE:DisabledActionStyle.Kind.LATER);views.add(rawKeep);
                    views.add(button(R.id.library_delete,session.kept?R.string.library_delete:R.string.library_delete_pending,PrivateLibraryActivity.this::delete));}
                case OPAQUE->{views.add(button(R.id.live_send,R.string.live_send,()->session.openLive(false)));views.add(button(R.id.live_save,R.string.live_save,PrivateLibraryActivity.this::exportOpaque));views.add(button(R.id.library_delete,R.string.library_delete_pending,session::delete));}
                case LIVE->{if(session.liveRunning && !session.liveOffer.isEmpty()){title=R.string.live_pinned_offer;
                    final var accept=button(R.id.live_accept,R.string.live_accept,()->session.decideLive(2));setActionEnabled(accept,session.liveTotal<=session.receiveMaximum(),DisabledActionStyle.Kind.LATER);views.add(accept);views.add(button(R.id.live_decline,R.string.live_decline,()->session.decideLive(3)));}}
                default->{}
            }
            return title;
        }
        /** Decision actions live in the pinned bar outside the list so they stay reachable while the page scrolls (short screens: see {@link #inline}). */
        void bindPinned(){
            final var bar=(ViewGroup)findViewById(R.id.library_pinned_bar);clearPinned();
            if(inline)return;
            final List<View> views=new ArrayList<>();final int title=collectDecision(views);
            if(views.isEmpty())return;
            ((TextView)findViewById(R.id.library_pinned_title)).setText(title);
            final int[] ids=new int[views.size()];
            for(int i=0;i<ids.length;i++){final var v=views.get(i);v.setLayoutParams(new androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT));bar.addView(v);ids[i]=v.getId();}
            ((androidx.constraintlayout.helper.widget.Flow)findViewById(R.id.library_pinned_flow)).setReferencedIds(ids);bar.setVisibility(View.VISIBLE);
            // Use the measured list viewport, not a screen-size guess: a large-font dock or IME
            // can otherwise leave less room than even one useful content row. Move the existing
            // actions without rebuilding the adapter, draft or current text selection.
            viewportListener=()->{
                if(crowdedViewport())rows.post(()->{
                    if(adapter!=this || inline || !sameOperation() || !crowdedViewport())return;
                    stopViewportObservation();
                    inline=true;decisionTitle=title;inlineViews.addAll(views);clearPinned();notifyItemInserted(baseCount());
                });
            };
            rows.getViewTreeObserver().addOnGlobalLayoutListener(viewportListener);
        }
        private void inlineDecision(Holder h){
            final var title=text(getString(decisionTitle));title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);h.texts.add(title);h.body.addView(title);
            // Recreate these views on each bind: recycling clears holder text and would
            // otherwise leave reused action buttons blank when the user scrolls back.
            final List<View> actions=new ArrayList<>();collectDecision(actions);
            for(final var v:actions){
                final var params=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);params.topMargin=dp(8);v.setLayoutParams(params);h.add(v);
            }
        }
        /** Tiles (Import / Receive live / Send a kept item / Refresh): two across, full-width rows at large text, in Zorro and in the wide left pane. */
        private View tiles(boolean column){
            final boolean stacked=getResources().getConfiguration().fontScale>=1.3f || zorro() || column;
            final var all=new LinearLayout(PrivateLibraryActivity.this);all.setOrientation(LinearLayout.VERTICAL);all.setLayoutParams(LibraryViews.match(PrivateLibraryActivity.this,12));
            final List<Object[]> defs=new ArrayList<>();
            defs.add(new Object[]{R.id.library_import,R.string.library_import,icon(R.drawable.b_ic_upload,R.drawable.e_ic_upload),(Runnable)PrivateLibraryActivity.this::picker});
            defs.add(new Object[]{R.id.live_receive,R.string.live_receive,icon(R.drawable.b_ic_download,R.drawable.e_ic_download),(Runnable)()->session.openLive(true)});
            // Both designs offer the explicit source chooser: a new file or an existing kept item.
            defs.add(new Object[]{R.id.library_send_kept,R.string.live_send,icon(R.drawable.b_ic_send,R.drawable.e_ic_send),(Runnable)this::sendKeptGuide});
            // Zorro's Refresh is the named header icon (bound in bindHeader); Clear keeps its tile.
            if(!zorro())defs.add(new Object[]{R.id.library_refresh,R.string.library_refresh,icon(R.drawable.b_ic_refresh,R.drawable.e_ic_refresh),(Runnable)()->{lost=false;session.reload();}});
            final int perRow=stacked?1:2;
            LinearLayout row=null;
            for(int i=0;i<defs.size();i++){
                if(i%perRow==0){row=new LinearLayout(PrivateLibraryActivity.this);row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));all.addView(row);}
                final int id=(Integer)defs.get(i)[0];final Runnable action=(Runnable)defs.get(i)[3];
                final var tile=LibraryViews.tile(PrivateLibraryActivity.this,(Integer)defs.get(i)[2],getString((Integer)defs.get(i)[1]),stacked);tile.setId(id);
                tile.setOnClickListener(v->{if(!rendering && isSafeContext(PrivateLibraryActivity.this) && actionCurrent())action.run();});
                final int columnIndex=i%perRow;
                final var params=stacked?new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT):new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.MATCH_PARENT,1);
                params.setMargins(stacked?0:(columnIndex==0?0:dp(4)),i<perRow?0:dp(8),stacked?0:(columnIndex==perRow-1?0:dp(4)),0);
                if(stacked&&i>0)params.topMargin=dp(8);
                tile.setLayoutParams(params);row.addView(tile);
            }
            return all;
        }
        private void sendKeptGuide(){showSendChooser();}
        private LinearLayout decisionCard(Holder h,int titleRes,String detail,boolean raw){return decisionCard(h,titleRes,detail,raw,null,true);}
        /** Pending-decision card: Zorro's tinted card with the Pending stamp, Clear's warm-outline card with the hourglass line. {@code extra} adds the state's own children before the card is placed. */
        private LinearLayout decisionCard(Holder h,int titleRes,String detail,boolean raw,Consumer<LinearLayout> extra,boolean question){
            final var card=LibraryViews.card(PrivateLibraryActivity.this,true);
            String title=getString(titleRes);if(session.item!=null)title+=" · "+getString(R.string.live_bytes,session.item.length());
            if(zorro()){
                card.addView(LibraryViews.stampHead(PrivateLibraryActivity.this,LibraryViews.pendingStamp(PrivateLibraryActivity.this),LibraryViews.line(PrivateLibraryActivity.this,title,14,false,true)));
                if(question){final var heading=LibraryViews.line(PrivateLibraryActivity.this,getString(R.string.library_decide),22,false,false);
                    heading.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));heading.setAccessibilityHeading(true);card.addView(heading);}
            } else {
                card.addView(LibraryViews.statusLine(PrivateLibraryActivity.this,icon(R.drawable.b_ic_hourglass,R.drawable.e_ic_wait),getString(R.string.library_decide)));
                card.addView(LibraryViews.line(PrivateLibraryActivity.this,title,18,true,false));
            }
            if(!detail.isEmpty())card.addView(LibraryViews.line(PrivateLibraryActivity.this,detail,14,false,true));
            if(extra!=null)extra.accept(card);
            h.add(card);return card;
        }
        private void header(Holder h){
            final var message=notice();if(!message.isEmpty()){final var status=note(message,true);status.setId(R.id.library_info);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);h.add(status);}
            if(mode==PrivateLibrarySession.State.WORKING || mode==PrivateLibrarySession.State.OPENING){workingHeader(h);return;}
            if(mode==PrivateLibrarySession.State.UNAVAILABLE){if(session.notice==PrivateLibrarySession.Notice.NONE)h.text(R.string.library_capability);return;}
            if(mode==PrivateLibrarySession.State.LIBRARY){libraryHeader(h);return;}
            // The private-content warning stays on screen in every state, live setup, running and offer included.
            h.add(limits());
            final var status=session.status;if(status!=null){h.text(getString(R.string.library_quota,status.pending(),status.kept(),status.items()));if(status.tombstones()>0)h.text(getString(R.string.library_pending_cleanup,status.tombstones()));}
            switch(mode){
                case CHOICE->{
                    final boolean z=zorro();
                    decisionCard(h,R.string.library_pending_item,"",false,card->{
                        final var question=LibraryViews.line(PrivateLibraryActivity.this,getString(R.string.library_choice_title),z?22:20,!z,false);question.setAccessibilityHeading(true);
                        if(z)question.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));card.addView(question);
                        if(z){card.addView(LibraryViews.line(PrivateLibraryActivity.this,getString(R.string.library_select_notice),15,false,false));
                            card.addView(button(R.id.library_choose_post,R.string.library_choose_post,session::selectSaved));
                            card.addView(button(R.id.library_choose_raw,R.string.library_choose_raw,session::previewRaw));
                            card.addView(button(R.id.library_delete,R.string.library_delete_pending,session::delete));}
                    },!z);
                    if(!z){h.note(R.string.library_select_notice,false);
                        choice(h,R.id.library_choose_post,R.string.library_choose_post,R.string.library_choose_post_desc,icon(R.drawable.b_ic_edit,R.drawable.e_ic_edit),false,session::selectSaved);
                        choice(h,R.id.library_choose_raw,R.string.library_choose_raw,R.string.library_choose_raw_desc,icon(R.drawable.b_ic_offline,R.drawable.e_ic_offline),true,session::previewRaw);}}
                case SELECT->{h.note(R.string.library_select_notice,false);h.text(getString(R.string.library_count,selected,candidates));
                    if(session.draft.candidates().stream().noneMatch(v->v.text()!=null || v.image()))h.text(R.string.library_no_candidates);
                    h.label(R.string.library_source);h.add(fieldRoot(edit(R.id.library_source,R.string.library_source,session.source,2048,v->session.metadataChanged(0,v))));
                    h.label(R.string.library_author);h.add(fieldRoot(edit(R.id.library_author,R.string.library_author,session.author,1024,v->session.metadataChanged(1,v))));
                    h.label(R.string.library_date);h.add(fieldRoot(edit(R.id.library_date,R.string.library_date,session.date,128,v->session.metadataChanged(2,v))));}
                case POST->{
                    final var observed=LibrarySummary.of(session.description);
                    decisionCard(h,R.string.library_selected_post,observed==null?"":summaryText(observed),false);
                    h.note(R.string.library_final_notice,true);h.note(R.string.library_conversion,false);
                    final var box=LibraryViews.metadata(PrivateLibraryActivity.this);
                    for(final Object[] pair:new Object[][]{{R.string.library_source,session.description.source()},{R.string.library_author,session.description.author()},{R.string.library_date,session.description.date()}}){
                        box.addView(LibraryViews.line(PrivateLibraryActivity.this,getString((Integer)pair[0]),13,true,true));
                        box.addView(LibraryViews.line(PrivateLibraryActivity.this,((String)pair[1]).isEmpty()?getString(R.string.library_absent):(String)pair[1],15,false,false));}
                    h.add(box);
                    final var follow=new LinearLayout(PrivateLibraryActivity.this);follow.setOrientation(LinearLayout.VERTICAL);
                    follow.addView(button(R.id.live_send,R.string.live_send,()->session.openLive(false)));
                    if(session.original!=null)follow.addView(button(R.id.library_edit,R.string.library_edit,session::selectSaved));
                    h.add(follow);}
                case RAW->rawHeader(h);
                case LIVE->liveHeader(h);
                case OPAQUE->{final boolean local=session.localFile();
                    h.add(LibraryViews.directionHeader(PrivateLibraryActivity.this,local?icon(R.drawable.b_ic_send,R.drawable.e_ic_send):icon(R.drawable.b_ic_download,R.drawable.e_ic_download),getString(local?R.string.live_local_file_ready:R.string.live_received)));
                    h.note(local?R.string.live_local_file_notice:R.string.live_opaque,true);
                    final var box=LibraryViews.metadata(PrivateLibraryActivity.this);box.addView(LibraryViews.line(PrivateLibraryActivity.this,session.liveFileName,15,false,false));box.addView(LibraryViews.line(PrivateLibraryActivity.this,getString(R.string.live_bytes,session.item.length()),15,false,false));h.add(box);
                    if(session.opaqueSaved())h.text(R.string.live_saved);}
                default->{}
            }
        }
        /**
         * Work in progress: the status card (glyph, dashed no-estimate track, reason, Cancel inside), then what the session already knows,
         * read-only: Import gated with its reason, the last listed Kept items and the last Storage status. Nothing here is an action
         * except Cancel, and nothing is fabricated: absent status or an empty list simply shows nothing.
         */
        private void workingHeader(Holder h){
            final boolean closing=session.cancelling();
            View cancel=null;
            if(!session.committing())cancel=button(R.id.library_cancel,R.string.library_cancel,session::cancel);
            h.add(LibraryViews.workingCard(PrivateLibraryActivity.this,getString(closing?R.string.library_closing:R.string.library_working),getString(R.string.library_working_no_estimate),cancel));
            final var later=button(R.id.library_import,R.string.library_import,()->{});setActionEnabled(later,false,DisabledActionStyle.Kind.LATER);
            ((LinearLayout.LayoutParams)later.getLayoutParams()).topMargin=dp(16);h.add(later);
            final var reason=LibraryViews.statusLine(PrivateLibraryActivity.this,icon(R.drawable.b_ic_hourglass,R.drawable.e_ic_wait),getString(R.string.library_working_import_waits));
            reason.setTypeface(android.graphics.Typeface.DEFAULT);reason.setTextSize(14);reason.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this,R.attr.purlMuted));h.add(reason);
            if(!session.items.isEmpty())h.add(keptList(true));
            final var status=session.status;
            if(status!=null)h.add(LibraryViews.quotaCard(PrivateLibraryActivity.this,status));
        }
        private View storageCard(OwnedLibraryClient.Status status){
            final var card=LibraryViews.quotaCard(PrivateLibraryActivity.this,status);
            if(status.tombstones()>0)card.addView(button(R.id.library_retry_cleanup,R.string.library_refresh,()->{lost=false;session.reload();}));
            return card;
        }
        private View limits(){return LibraryViews.limitsNote(PrivateLibraryActivity.this,getString(R.string.library_not_scanned),getString(R.string.library_private_notice),limitsOpen,()->limitsOpen=!limitsOpen);}
        private View keptRow(OwnedLibraryClient.Item item){return keptRow(item,false);}
        /** {@code readOnly}: the same facts while work is running; the row is not a control then. */
        private View keptRow(OwnedLibraryClient.Item item,boolean readOnly){
            final boolean raw=item.kind()==OwnedLibraryClient.Kind.RAW_PAGE;
            final int glyph=itemGlyph(item);
            final String title=getString(R.string.library_item_title,kind(item),item.id());
            final Runnable open=()->{if(!rendering && isSafeContext(PrivateLibraryActivity.this) && actionCurrent())session.open(item);};
            final var row=zorro()?LibraryViews.groupedRow(PrivateLibraryActivity.this,glyph,title,itemMeta(item),!readOnly,open)
                :LibraryViews.itemRow(PrivateLibraryActivity.this,glyph,raw,title,itemMeta(item),false,readOnly?()->{}:open);
            if(readOnly){row.setClickable(false);row.setFocusable(false);}
            else{row.setId(R.id.library_item);row.setTag(item.id());}
            return row;
        }
        /** Kept rows: one card with divided rows in Zorro, separate cards in Clear. */
        private View keptList(boolean readOnly){
            final List<View> rows=new ArrayList<>();
            for(final var item:session.items)rows.add(keptRow(item,readOnly));
            if(zorro())return LibraryViews.groupedCard(PrivateLibraryActivity.this,getString(R.string.library_kept_items),rows);
            final var all=new LinearLayout(PrivateLibraryActivity.this);all.setOrientation(LinearLayout.VERTICAL);
            all.addView(LibraryViews.section(PrivateLibraryActivity.this,getString(R.string.library_kept_items)));
            for(final var row:rows)all.addView(row);
            return all;
        }
        /**
         * Library list. Wide windows are two panes (warning, storage and actions | kept items); narrower ones keep one column with the
         * items as list positions. Counts and sizes come from the owner's real status/items only.
         */
        private void libraryHeader(Holder h){
            final boolean wide=wide();
            final var panes=new crypto.crab.app.purl.ui.ResponsiveColumns(PrivateLibraryActivity.this);panes.setOrientation(LinearLayout.HORIZONTAL);
            final var left=new LinearLayout(PrivateLibraryActivity.this);left.setOrientation(LinearLayout.VERTICAL);
            final var right=new LinearLayout(PrivateLibraryActivity.this);right.setOrientation(LinearLayout.VERTICAL);
            final ViewGroup first=wide?left:h.body,second=wide?right:h.body;
            if(wide){
                panes.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
                final var lp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,5);left.setLayoutParams(lp);
                final var rp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,6);rp.setMarginStart(dp(24));right.setLayoutParams(rp);
                panes.addView(left);panes.addView(right);
            }
            h.addTo(first,limits());
            final var status=session.status;
            // Zorro's single-column Library puts Storage after the Kept card (the design's order); every other arrangement leads with it.
            if(status!=null && (wide || !zorro()))h.addTo(first,storageCard(status));
            h.addTo(first,tiles(wide));
            h.addTo(first,text(getString(R.string.library_intro)));
            // Zorro's Kept list is one card (heading and divided rows); Clear keeps its separate rows, as list positions on narrow windows.
            final boolean grouped=zorro();
            if(session.items.isEmpty())h.addTo(second,text(getString(R.string.library_empty)));
            else if(grouped)h.addTo(second,keptList(false));
            else h.addTo(second,LibraryViews.section(PrivateLibraryActivity.this,getString(R.string.library_kept_items)));
            if(wide){if(!grouped)for(final var item:session.items)h.addTo(right,keptRow(item));h.add(panes);}
            else if(grouped && status!=null)h.addTo(first,storageCard(status));
        }
        /** Clear's choice card: tonal disc, title, one-line description and trailing chevron; the id and action are the session's. */
        private void choice(Holder h,int id,int label,int description,int iconRes,boolean warn,Runnable click){
            final var row=LibraryViews.itemRow(PrivateLibraryActivity.this,iconRes,warn,getString(label),getString(description),false,()->{if(!rendering && isSafeContext(PrivateLibraryActivity.this) && actionCurrent())click.run();});
            row.setId(id);h.add(row);
        }
        private void metadata(Holder h,int label,String value){h.label(label);h.text(value.isEmpty()?getString(R.string.library_absent):value);}
        private void selection(Holder h,int index){
            final var value=session.draft.selections().get(index);
            if(value.image())h.text(R.string.library_add_image);
            else {h.label(R.string.library_selected_post);
                final var input=edit(R.id.library_selected_text,R.string.library_selected_post,session.textEdits.get(index),32768,v->{
                if(!session.textChanged(index,v))((EditText)h.body.findViewById(R.id.library_selected_text)).setError(getString(R.string.library_format_error));
            });input.setTag(index);h.add(fieldRoot(input));}
            final var controls=new LinearLayout(PrivateLibraryActivity.this);controls.setOrientation(LinearLayout.VERTICAL);
            final var order=new LinearLayout(PrivateLibraryActivity.this); // 2+1 as in the templates: ordering side by side, Remove on its own row
            final var up=button(R.id.library_move_up,R.string.library_up,()->session.move(index,index-1));up.setTag(index);up.setEnabled(index>0);
            final var down=button(R.id.library_move_down,R.string.library_down,()->session.move(index,index+1));down.setTag(index);down.setEnabled(index<selected-1);
            final var remove=button(R.id.library_remove,R.string.library_remove,()->session.remove(index));remove.setTag(index);
            for(final var b:new Button[]{up,down}){b.setLayoutParams(new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));order.addView(b);}
            controls.addView(order,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
            controls.addView(remove,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));h.add(controls);
        }
        private void candidate(Holder h,int index){
            final var value=session.draft.candidates().get(index);
            if(value.text()!=null){
                final var input=new EditText(PrivateLibraryActivity.this);input.setId(R.id.library_candidate);input.setTag(index);
                input.setText(value.text());input.setTextColor(crypto.crab.app.purl.utils.AppearanceResources.color(PrivateLibraryActivity.this, R.attr.purlText));input.setTextSize(16);input.setSaveEnabled(false);
                input.setKeyListener(null);input.setTextIsSelectable(true);input.setFocusable(true);input.setFocusableInTouchMode(true);input.setCursorVisible(false);
                input.setCustomSelectionActionModeCallback(LOCAL_SELECTION);input.setContentDescription(getString(R.string.library_add_range));h.add(input);
                final var add=button(R.id.library_add_range,R.string.library_add_range_short,()->session.addRange(index,input.getSelectionStart(),input.getSelectionEnd()));add.setContentDescription(getString(R.string.library_add_range));add.setTag(index);h.add(add);
            } else if(value.image()){
                h.text(getString(R.string.library_image_description,value.width(),value.height()));final var add=button(R.id.library_add_image,R.string.library_add_image,()->session.addImage(index));add.setTag(index);h.add(add);
            } else h.text(R.string.library_image_omitted);
        }
        private void record(Holder h){
            final var value=session.description.records().get(session.page);h.text(getString(R.string.library_record,session.page+1,session.description.records().size()));
            if(value.isText()){final var content=text(value.text());content.setId(R.id.library_record);h.add(content);return;}
            if(session.picture==null){h.action(R.id.library_image,R.string.library_display_image,()->session.turn(session.page));return;}
            final var image=new ImageView(PrivateLibraryActivity.this);image.setId(R.id.library_image);image.setImageBitmap(session.picture.bitmap);
            image.setContentDescription(getString(R.string.library_image_description,value.width(),value.height()));h.images.add(image);
            if(session.actualSize){final var scroll=new HorizontalScrollView(PrivateLibraryActivity.this);image.setLayoutParams(new ViewGroup.LayoutParams(value.width(),value.height()));scroll.addView(image);h.add(scroll);}
            else {image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(360)));h.add(image);}
            h.action(R.id.library_image_size,session.actualSize?R.string.library_fit:R.string.library_actual_size,()->{session.actualSize=!session.actualSize;render();});
        }
        private void navigation(Holder h){
            final var prev=button(R.id.library_previous,R.string.library_previous,()->session.turn(session.page-1));prev.setEnabled(session.page>0);h.add(prev);
            final var next=button(R.id.library_next,R.string.library_next,()->session.turn(session.page+1));next.setEnabled(session.page+1<session.description.records().size());h.add(next);
        }
        private void rawHeader(Holder h){renderRaw(h);}
    }
    private void addSendItem(Rows.Holder h){
        final var box=LibraryViews.metadata(this);box.addView(LibraryViews.line(this,kind(session.item),15,true,false));
        if(session.item.kind()==OwnedLibraryClient.Kind.OPAQUE)box.addView(LibraryViews.line(this,session.liveFileName,15,false,false));
        box.addView(LibraryViews.line(this,getString(R.string.live_bytes,session.liveTotal),15,false,false));h.add(box);
    }
    private void sharingServersRow(Rows.Holder h){
        final var servers=session.liveServers;if(servers==null)return;
        final String line=getString(R.string.live_servers,servers.mailboxUrl(),(servers.fileRelay().host().contains(":")?"["+servers.fileRelay().host()+"]":servers.fileRelay().host()),servers.fileRelay().port());
        // The existing Sharing servers screen; the running session keeps the pair it was confirmed with.
        final var row=LibraryViews.itemRow(this,R.drawable.e_ic_server,false,getString(R.string.sharing_title),line,false,
            ()->{if(!rendering && isSafeContext(this))startActivity(new Intent(this,crypto.crab.app.purl.ui.SharingServersActivity.class));});
        row.setId(R.id.live_servers_open);h.add(row);
    }
    private void liveHeader(Rows.Holder h) {
        final boolean zorro=isZorro(this);
        // Setup and running show the joined Send|Receive control (running: locked to the real direction); done states keep the direction header.
        final boolean segmented=!session.liveDone;
        if(!segmented)h.add(LibraryViews.directionHeader(this,LibraryViews.icon(this,session.liveReceive?R.drawable.b_ic_download:R.drawable.b_ic_send,session.liveReceive?R.drawable.e_ic_download:R.drawable.e_ic_send),
                getString(session.liveReceive?R.string.live_receive:R.string.live_send)));
        if(!segmented)h.add(LibraryViews.routePill(this,session.liveTor));
        boolean itemShown=false;
        if(segmented){
            // Direction selector. Navigation only: it never changes an active transfer or discards a pending decision.
            // At large text or on a narrow screen the two whole labels cannot share one row without breaking inside a word, so the joined control stacks.
            // The joined row measures both whole labels itself and stacks them (equal, complete outlines) when either would wrap.
            final var segments=new LibraryViews.SegmentRow(this);segments.setId(R.id.live_segments);segments.setLayoutParams(LibraryViews.match(this,8));
            final var send=button(R.id.live_direction_send,R.string.live_send,()->{if(session.liveReceive && !session.liveRunning){session.leaveLive();if(session.state==PrivateLibrarySession.State.LIBRARY)showSendChooser();}});
            final var receive=button(R.id.live_direction_receive,R.string.live_receive,()->{});
            final View current=session.liveReceive?receive:send;
            current.setSelected(true);current.setStateDescription(getString(R.string.appearance_selected));
            joinSegments((com.google.android.material.button.MaterialButton)send,(com.google.android.material.button.MaterialButton)receive,session.liveReceive);
            if(!session.liveReceive && !session.liveRunning)receive.setEnabled(false);
            segments.addView(send);segments.addView(receive);h.add(segments);
            if(!zorro)h.add(LibraryViews.routePill(this,session.liveTor));
            if(session.liveRunning){
                final var locked=LibraryViews.line(this,getString(R.string.live_locked),14,false,true);locked.setId(R.id.live_locked);locked.setCompoundDrawablePadding(dp(8));
                final var lock=getDrawable(zorro?R.drawable.e_ic_lock:R.drawable.b_ic_lock);lock.mutate().setTint(crypto.crab.app.purl.utils.AppearanceResources.color(this,R.attr.purlMuted));
                locked.setCompoundDrawablesRelativeWithIntrinsicBounds(lock,null,null,null);locked.setGravity(android.view.Gravity.CENTER_VERTICAL);h.add(locked);
            }
            if(!session.liveReceive && !session.liveRunning){addSendItem(h);itemShown=true;} // the item being sent leads, before every note and the server text
        }
        // Zorro's pre-start screen reads as the template does: plain prose, then the session card, with the direction hint as a footnote.
        final boolean prose=zorro && !session.liveRunning && !session.liveDone;
        if(prose){h.add(proseLine(getString(R.string.live_notice),16,false));h.add(proseLine(getString(R.string.live_server_notice),14,false));}
        else{h.note(R.string.live_notice,true);h.note(R.string.live_server_notice,false);}
        if(prose && !session.liveReceive)h.add(proseLine(getString(R.string.live_direction_receive_blocked),13,true));
        if(session.liveRouteUnavailable)h.note(R.string.live_tor_unavailable,true);
        if(session.liveRunning){
            if(!session.liveCode.isEmpty()){h.label(R.string.live_code);final var code=mono(session.liveCode);code.setId(R.id.live_code);h.add(code);}
            if(zorro){final var route=LibraryViews.line(this,getString(R.string.live_route_line,getString(session.liveTor?R.string.live_tor:R.string.live_direct)),15,true,false);
                route.setId(R.id.live_route_line);h.add(route);}
            final String expiry=session.liveDeadline>0?getString(R.string.live_expiry,Math.max(0,(session.liveDeadline-android.os.SystemClock.elapsedRealtime()+999)/1000)):"";
            if(!session.liveOffer.isEmpty()){
                // Decision panel; Receive/Decline are pinned below the list so the choice never scrolls away.
                final var card=LibraryViews.card(this,true);
                if(zorro){card.addView(LibraryViews.stampHead(this,LibraryViews.pendingStamp(this),LibraryViews.line(this,getString(R.string.live_pinned_offer),14,false,true)));
                    final var question=LibraryViews.line(this,getString(R.string.live_offer_title),22,false,false);question.setTypeface(android.graphics.Typeface.create("serif",android.graphics.Typeface.BOLD_ITALIC));question.setAccessibilityHeading(true);card.addView(question);}
                else card.addView(LibraryViews.statusLine(this,LibraryViews.icon(this,R.drawable.b_ic_file,R.drawable.e_ic_file),getString(R.string.live_offer_title)));
                final var box=LibraryViews.metadata(this);box.addView(LibraryViews.line(this,getString(R.string.live_offer,session.liveOffer,session.liveTotal),15,false,false));
                card.addView(box);
                if(session.liveTotal>session.receiveMaximum())card.addView(LibraryViews.line(this,getString(R.string.live_offer_over_limit,session.receiveMaximum()/1048576),14,true,false));
                // The not-scanned warning sits inside the offer, where the receiver decides.
                final var scanned=LibraryViews.line(this,getString(R.string.live_opaque),14,false,false);scanned.setId(R.id.live_offer_not_scanned);card.addView(scanned);
                if(!expiry.isEmpty()){final var left=LibraryViews.line(this,expiry,14,true,false);left.setId(R.id.live_expiry);card.addView(left);}
                h.add(card);
            }
            h.text(getString(R.string.live_progress,session.liveProgress,session.liveTotal));h.add(progress(session.liveProgress,session.liveTotal));
            if(session.liveOffer.isEmpty() && !expiry.isEmpty())h.text(expiry);
            h.action(R.id.library_cancel,R.string.library_cancel,session::cancel);
            sharingServersRow(h);return;
        }
        if(session.liveDone){h.text(switch(session.liveEnd){case ACK->R.string.live_ack;case DECLINED->R.string.live_declined;case CANCELLED->R.string.library_cancelled;
            case REFUSED->R.string.live_refused;case EXPIRED->R.string.live_expired;case ROUTE_LOST->R.string.live_tor_unavailable;default->R.string.live_failed;});h.action(R.id.live_back,R.string.close,session::leaveLive);return;}
        if(!session.liveReceive){if(!itemShown)addSendItem(h);
            if(session.item.kind()==OwnedLibraryClient.Kind.RAW_PAGE)h.note(R.string.library_raw_notice,true);}
        if(session.liveReceive) {
            final var fileOnly=new android.widget.CheckBox(this);fileOnly.setId(R.id.live_file_only);fileOnly.setText(R.string.live_file_only);fileOnly.setMinHeight(dp(48));fileOnly.setChecked(session.liveFileOnly);
            fileOnly.setOnCheckedChangeListener((button,value)->{if(!rendering)session.liveFileOnly=value;});h.add(fileOnly);
            h.text(getString(R.string.live_file_limit,session.liveLimitMiB));
            if(!session.liveLimitAvailable)h.note(R.string.live_limit_read_error,true);
            final var code=edit(R.id.live_code,R.string.live_code,session.liveCode,255,v->session.liveCode=v);
            code.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            code.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);code.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
            // The exact privacy flags above are what the helper states.
            h.label(R.string.live_code);
            if(zorro){h.add(code);h.add(proseLine(getString(R.string.live_code_helper),13,true));}
            else{final var field=(com.google.android.material.textfield.TextInputLayout)fieldRoot(code);field.setHelperText(getString(R.string.live_code_helper));h.add(field);}
        }
        final var tor=new android.widget.CheckBox(this);tor.setId(R.id.live_tor);tor.setText(R.string.live_tor);tor.setChecked(session.liveTor);tor.setMinHeight(dp(48));
        tor.setOnCheckedChangeListener((button,value)->{if(!rendering){session.liveTor=value;render();}});
        // Zorro groups the session route choice, its readiness and the consent in one panel; Clear keeps its flat list.
        final LinearLayout group=zorro?LibraryViews.card(this,false):null;
        if(group!=null){group.addView(LibraryViews.line(this,getString(R.string.live_session_tor_title),16,true,false));
            final var route=LibraryViews.line(this,getString(R.string.live_route_line,getString(session.liveTor?R.string.live_tor:R.string.live_direct)),14,false,true);route.setId(R.id.live_route_line);group.addView(route);h.add(group);}
        final Consumer<View> place=view->{if(group!=null)group.addView(view);else h.add(view);};
        place.accept(tor);
        if(session.liveTor){final var controller=crypto.crab.app.purl.tor.TorController.get(this);
            liveTorStart=button(R.id.live_start_tor,R.string.live_start_tor,()->{
                if(controller.snapshot().state==crypto.crab.app.purl.tor.TorController.State.FAILED)controller.retry();else controller.start();});
            place.accept(liveTorStart);liveTorStatus=text("");place.accept(liveTorStatus);liveTorState(controller.snapshot());}
        final var consent=new android.widget.CheckBox(this);consent.setId(R.id.live_consent);consent.setText(session.liveReceive?R.string.live_origin:R.string.live_private);consent.setMinHeight(dp(48));
        consent.setChecked(session.liveConsent);consent.setOnCheckedChangeListener((button,value)->{if(!rendering)session.liveConsent=value;});place.accept(consent);
        h.action(R.id.live_start,session.liveReceive?R.string.live_connect:R.string.live_create,PrivateLibraryActivity.this::confirmLive);
        final var later=button(R.id.live_later,R.string.live_later,()->{});setActionEnabled(later,false,DisabledActionStyle.Kind.LATER);h.add(later);h.note(R.string.live_later_notice,false);
        final var limit=button(R.id.live_limit,R.string.live_limit_title,this::showFileLimit);limit.setText(getString(R.string.live_limit_action,session.liveLimitMiB));h.add(limit);
        sharingServersRow(h);
        h.action(R.id.live_back,R.string.close,session::leaveLive);
    }
    /**
     * Explicit source chooser for Send. A new file opens the document picker; a kept-item row
     * runs {@code session.open(item)} into its existing POST/RAW review before separate Send confirmation.
     */
    private void showSendChooser() {
        if (rendering || !isSafeContext(this) || session.busy || session.state != PrivateLibrarySession.State.LIBRARY) return;
        dismissConfirmation();
        final var builder = dialogBuilder().setTitle(R.string.live_send).setPositiveButton(R.string.live_choose_file,(d,w)->filePicker()).setNeutralButton(R.string.live_limit_title,(d,w)->showFileLimit()).setNegativeButton(android.R.string.cancel, null);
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
        try{session.liveServers.requireRoute(session.liveTor);if(session.liveTor)session.liveReady=crypto.crab.app.purl.tor.TorController.get(this).requireReadyRoute();}
        catch(Exception missing){session.liveRouteUnavailable=true;render();return;}
        final boolean tor=session.liveTor,fileOnly=session.liveFileOnly;final int limit=session.liveLimitMiB;final String code=session.liveCode;final long generation=session.actionGeneration();final var servers=session.liveServers;
        final String message=getString(R.string.live_servers,servers.mailboxUrl(),(servers.fileRelay().host().contains(":")?"["+servers.fileRelay().host()+"]":servers.fileRelay().host()),servers.fileRelay().port())+"\n"
            +getString(tor?R.string.live_tor:R.string.live_direct)+"\n"+getString(R.string.live_limit_action,limit)+"\n"+getString(R.string.live_bytes,session.liveTotal)+"\n"+getString(R.string.library_not_scanned)
            +(session.liveReceive?"":"\n"+kind(session.item)+(session.item.kind()==OwnedLibraryClient.Kind.OPAQUE?"\n"+session.liveFileName:""));
        final var dialog=dialogBuilder().setMessage(DisplayBreaks.text(message)).setPositiveButton(session.liveReceive?R.string.live_connect:R.string.live_create,(d,w)->{
            if(d!=confirmation || !confirmation.isShowing() || !isSafeContext(this) || session.busy || generation!=session.actionGeneration()
                    || session.liveTor!=tor || session.liveFileOnly!=fileOnly || session.liveLimitMiB!=limit || !session.liveCode.equals(code) || session.liveServers!=servers)return;
            confirmation=null;session.startLive();
        }).setNegativeButton(android.R.string.cancel,null).create();
        dismissConfirmation();confirmation=dialog;dialog.setOnDismissListener(d->{if(d==confirmation)confirmation=null;});ScreenCapturePolicy.showDialog(dialog,this);
    }
    private void exportOpaque() {
        if(session.busy || session.picker || session.state!=PrivateLibrarySession.State.OPAQUE)return;
        final var dialog=dialogBuilder().setMessage(DisplayBreaks.text(getString(R.string.live_export_warning))).setPositiveButton(R.string.live_save,(d,w)->{
            if(d!=confirmation || !confirmation.isShowing() || session.busy || !isSafeContext(this))return;
            confirmation=null;session.picker=true;
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),EXPORT_OPAQUE);}
            catch(android.content.ActivityNotFoundException missing){session.picker=false;session.notice=PrivateLibrarySession.Notice.PROVIDER;render();}
        }).setNegativeButton(android.R.string.cancel,null).create();
        dismissConfirmation();confirmation=dialog;dialog.setOnDismissListener(d->{if(d==confirmation)confirmation=null;});ScreenCapturePolicy.showDialog(dialog,this);
    }
    private void renderRaw(Rows.Holder h){
        final String sourceLabel=DestinationLabels.savedSource(this, session.raw == null
                ? crypto.crab.app.purl.utils.ViewerDestination.Kind.INVALID : session.raw.document.sourceKind);
        adapter.decisionCard(h,R.string.library_raw_page,getString(R.string.destination_offline_snapshot)+" · "+sourceLabel,true);
        h.note(R.string.library_raw_notice,true);
        if(!session.rawReady && !session.kept)h.text(R.string.library_raw_waiting); // the disabled Keep/Send state names its real reason
        rawSend=button(R.id.live_send,R.string.live_send,()->session.openLive(false));setActionEnabled(rawSend,session.rawReady,DisabledActionStyle.Kind.LATER);h.add(rawSend);
        final var links=button(R.id.archive_links,R.string.archive_links,()->{});h.add(links);
        final var status=text("");status.setId(R.id.archive_links_status);h.add(status);
        if(rawLinks!=null)rawLinks.replace(null);
        rawLinks=new ArchiveLinksController(this,session.rawTor,()->resumed && !session.busy && session.state==PrivateLibrarySession.State.RAW,
            this::openRawLink,links,status);rawLinks.replace(session.raw==null?null:session.raw.document);
        if(session.raw==null)return;
        h.action(R.id.library_display_raw,R.string.library_display_raw,()->{cancelChild();session.rawDisplayRequested=true;render();});
        if(!session.rawDisplayRequested)return;
        rawStatus=text(getString(R.string.library_working));h.add(rawStatus);
        try {
            if(rawRenderer==null)rawRenderer=new RawPageRenderer(this,session.raw,ready->{
                session.rawReady=ready;if(rawSend!=null)setActionEnabled(rawSend,ready && !session.busy,DisabledActionStyle.Kind.LATER);
                if(rawKeep!=null)setActionEnabled(rawKeep,ready && !session.kept && !session.busy,session.kept?DisabledActionStyle.Kind.DONE:DisabledActionStyle.Kind.LATER);
                if(rawStatus!=null)rawStatus.setText(ready?"":getString(rawRenderer!=null && rawRenderer.limited()?R.string.library_limit_error:R.string.library_raw_display_error));
            });
            else if(!rawRenderer.owns(session.raw))throw new java.io.IOException("Previous raw renderer remains owned by another page");
            if(rawRenderer.view.getParent() instanceof ViewGroup previous)previous.removeView(rawRenderer.view);
            if(session.rawReady)rawStatus.setText("");
            else if(rawRenderer.failed())rawStatus.setText(getString(rawRenderer.limited()?R.string.library_limit_error:R.string.library_raw_display_error));
            rawRenderer.view.setId(R.id.library_raw_view);
            rawRenderer.view.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,dp(480)));
            h.add(rawRenderer.view);
        }catch(java.io.IOException|RuntimeException failure){session.rawDisplayRequested=false;h.text(R.string.library_capability);}
    }
    private void cancelChild(){
        final var old=child;child=null;
        if(old!=null){if(old.observation!=null)old.observation.close();if(old.listener!=null)
            crypto.crab.app.purl.tor.TorController.get(getApplicationContext()).removeListener(old.listener);}
    }
    private boolean currentChild(Child operation){return child==operation && resumed && isSafeContext(this)
        && !session.busy && session.state==PrivateLibrarySession.State.RAW && session.raw==operation.page;}
    private void openRawLink(String destination, NativeRouteIdentity.Policy policy){
        if(!resumed || session.busy || session.raw==null || child!=null)return;
        if(!ArchiveChildRoute.permits(destination,policy))return;
        // Consume display authority before preparing a different online renderer. Recovery is local and explicit.
        session.rawDisplayRequested=false;render();
        if(rawRenderer!=null || session.state!=PrivateLibrarySession.State.RAW)return;
        final var operation=new Child(destination,policy);child=operation;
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
