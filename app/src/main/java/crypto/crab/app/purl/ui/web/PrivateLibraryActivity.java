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
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.utils.ScreenCapturePolicy;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Native library, explicit saved selection and inert complete selected-post review. */
public final class PrivateLibraryActivity extends AppCompatActivity {
    private static final int IMPORT=480;
    private static final String LOST="private_library_owner_was_present";
    private PrivateLibrarySession session;
    private RecyclerView rows;
    private Rows adapter;
    private boolean rendering,lost;
    private String language;
    private RawPageRenderer rawRenderer;
    private ArchiveLinksController rawLinks;
    private Button rawKeep;
    private TextView rawStatus;
    private boolean resumed;
    private AlertDialog confirmation;
    private Child child;
    private final class Child {
        final RawSavedPage page=session.raw;
        final String destination;final boolean tor;
        long generation;
        crypto.crab.app.purl.tor.TorController.ReadyRoute ready;
        crypto.crab.app.purl.tor.TorController.Listener listener;
        NativeFormProxyCoordinator.Observation observation;
        Child(String destination,boolean tor){this.destination=destination;this.tor=tor;}
    }
    private final Runnable changed=this::render;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(updateBaseContextLocale(base));}
    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);ScreenCapturePolicy.attachActivity(this);setContentView(R.layout.private_library_activity);
        language=SharedPreferencesUtils.getAppLanguage(this);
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
    @Override protected void onResume(){
        super.onResume();resumed=true;if(language!=null && !language.equals(SharedPreferencesUtils.getAppLanguage(this)))recreate();
    }
    @Override protected void onStop(){resumed=false;dismissConfirmation();cancelChild();if(rawLinks!=null)rawLinks.dismiss();super.onStop();}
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
        if(session.busy){if(!session.committing())session.cancel();return;}
        if(session.state==PrivateLibrarySession.State.LIBRARY || session.state==PrivateLibrarySession.State.UNAVAILABLE){finish();return;}
        if(session.kept){session.backToLibrary();return;}
        confirm(R.string.library_abandon_question,session::backToLibrary);
    }
    private void confirm(int message,Runnable yes){
        dismissConfirmation();final long generation=session.actionGeneration();
        final var dialog=new AlertDialog.Builder(this).setMessage(message)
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
    @Override protected void onActivityResult(int request,int result,@Nullable Intent data){
        super.onActivityResult(request,result,data);
        if(request!=IMPORT || session==null || !session.picker)return;
        session.picker=false;if(result==RESULT_OK && data!=null && data.getData()!=null){lost=false;session.importSaved(data.getData());}else render();
    }
    private void clearViews(){
        dismissConfirmation();cancelChild();if(rawLinks!=null){rawLinks.replace(null);rawLinks=null;}rawKeep=null;rawStatus=null;
        if(rawRenderer!=null)try{rawRenderer.destroy();rawRenderer=null;}
        catch(java.io.IOException|RuntimeException failure){if(session!=null)session.rendererRetirementFailed();}
        if(adapter==null)return;rendering=true;
        try{adapter.clear();rows.setAdapter(null);rows.getRecycledViewPool().clear();adapter=null;}finally{rendering=false;}
    }
    private void render(){
        if(session==null || !isSafeContext(this))return;clearViews();rendering=true;
        try{adapter=new Rows();rows.setAdapter(adapter);findViewById(R.id.library_back).setEnabled(!session.committing());}
        finally{rendering=false;}
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(String value){
        final var v=new TextView(this);v.setText(value);v.setTextSize(16);v.setTextColor(getColor(R.color.cloud));
        v.setPadding(0,dp(6),0,dp(6));v.setSaveEnabled(false);v.setAutoLinkMask(0);v.setLinksClickable(false);return v;
    }
    private Button button(int id,int label,Runnable click){
        final var b=new Button(this);b.setId(id);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(48));
        b.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        b.setOnClickListener(v->{if(!rendering && isSafeContext(PrivateLibraryActivity.this))click.run();});return b;
    }
    private EditText edit(int id,int label,String value,int maximum,Consumer<String> changed){
        final var e=new EditText(this);e.setId(id);e.setHint(label);e.setContentDescription(getString(label));
        e.setTextColor(getColor(R.color.cloud));e.setHintTextColor(getColor(R.color.cloud));e.setTextSize(16);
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
    private static final ActionMode.Callback LOCAL_SELECTION=new ActionMode.Callback(){
        public boolean onCreateActionMode(ActionMode mode,Menu menu){return true;}
        public boolean onPrepareActionMode(ActionMode mode,Menu menu){
            for(int i=menu.size()-1;i>=0;i--){final int id=menu.getItem(i).getItemId();if(id!=android.R.id.copy && id!=android.R.id.selectAll)menu.removeItem(id);}return true;
        }
        public boolean onActionItemClicked(ActionMode mode,MenuItem item){return false;}
        public void onDestroyActionMode(ActionMode mode){}
    };
    private String kind(OwnedLibraryClient.Item item){return getString(item.kind()==OwnedLibraryClient.Kind.SELECTED_POST?R.string.library_selected_post:R.string.library_raw_page);}
    private String notice(){
        final var actual=switch(session.notice){
            case NONE->"";case FORMAT->getString(R.string.library_format_error);
            case SOURCE->getString(R.string.library_source_error);case PROVIDER->getString(R.string.library_provider_error);
            case LIMIT->getString(R.string.library_limit_error);case CANCELLED->getString(R.string.library_cancelled);
            case CLEANUP->getString(R.string.library_cleanup_error);case CAPABILITY->getString(R.string.library_capability);
            case STORAGE->getString(R.string.library_storage_error);
        };
        return (lost || session.recoveredDecision)?getString(R.string.library_lost)+(actual.isEmpty()?"":"\n"+actual):actual;
    }
    private final class Rows extends RecyclerView.Adapter<Rows.Holder> {
        final List<Holder> holders=new ArrayList<>();
        final PrivateLibrarySession.State mode=session.busy?PrivateLibrarySession.State.WORKING:session.state;
        final int selected=mode==PrivateLibrarySession.State.SELECT?session.draft.count():0;
        final int candidates=mode==PrivateLibrarySession.State.SELECT?session.draft.candidates().size():0;
        final class Holder extends RecyclerView.ViewHolder {
            final LinearLayout body;final List<TextView> texts=new ArrayList<>();final List<ImageView> images=new ArrayList<>();
            Holder(LinearLayout body){super(body);this.body=body;}
            void clear(){final boolean prior=rendering;rendering=true;try{for(final var t:texts)t.setText("");for(final var i:images)i.setImageDrawable(null);texts.clear();images.clear();body.removeAllViews();}finally{rendering=prior;}}
            void text(String value){final var t=PrivateLibraryActivity.this.text(value);texts.add(t);body.addView(t);}
            void text(int value){text(getString(value));}
            void add(View v){body.addView(v);if(v instanceof TextView t)texts.add(t);}
            void action(int id,int label,Runnable click){add(button(id,label,click));}
        }
        void clear(){for(final var h:new ArrayList<>(holders))h.clear();holders.clear();}
        @Override public Holder onCreateViewHolder(ViewGroup parent,int type){
            final var body=new LinearLayout(PrivateLibraryActivity.this);body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(0,dp(4),0,dp(12));body.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
            final var h=new Holder(body);holders.add(h);return h;
        }
        @Override public void onViewRecycled(Holder h){h.clear();super.onViewRecycled(h);}
        @Override public int getItemCount(){return switch(mode){
            case LIBRARY->1+session.items.size();case SELECT->2+selected+candidates;
            case POST->3;default->1;
        };}
        @Override public void onBindViewHolder(Holder h,int position){
            final boolean prior=rendering;rendering=true;
            try{h.clear();
                if(position==0){header(h);return;}
                switch(mode){
                    case LIBRARY->{final var item=session.items.get(position-1);final var b=button(R.id.library_item,R.string.library_keep,()->session.open(item));
                        b.setText(getString(R.string.library_item,kind(item),item.id(),item.length()));b.setTag(item.id());h.add(b);}
                    case SELECT->{if(position<=selected)selection(h,position-1);else if(position==selected+1)h.text(R.string.library_candidates);else candidate(h,position-selected-2);}
                    case POST->{if(position==1)record(h);else navigation(h);}
                    default->{}
                }
            }finally{rendering=prior;}
        }
        private void header(Holder h){
            final var message=notice();if(!message.isEmpty()){final var status=text(message);status.setId(R.id.library_info);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);h.add(status);}
            if(mode==PrivateLibrarySession.State.WORKING || mode==PrivateLibrarySession.State.OPENING){
                h.text(session.cancelling()?R.string.library_closing:R.string.library_working);
                if(!session.committing())h.action(R.id.library_cancel,R.string.library_cancel,session::cancel);return;
            }
            if(mode==PrivateLibrarySession.State.UNAVAILABLE){if(session.notice==PrivateLibrarySession.Notice.NONE)h.text(R.string.library_capability);return;}
            h.text(R.string.library_not_scanned);h.text(R.string.library_private_notice);
            final var status=session.status;if(status!=null){h.text(getString(R.string.library_quota,status.pending(),status.kept(),status.items()));if(status.tombstones()>0)h.text(getString(R.string.library_pending_cleanup,status.tombstones()));}
            switch(mode){
                case LIBRARY->{h.text(R.string.library_intro);h.action(R.id.library_import,R.string.library_import,PrivateLibraryActivity.this::picker);h.action(R.id.library_refresh,R.string.library_refresh,()->{lost=false;session.reload();});if(session.items.isEmpty())h.text(R.string.library_empty);}
                case CHOICE->{h.text(R.string.library_select_notice);h.action(R.id.library_choose_post,R.string.library_choose_post,session::selectSaved);
                    h.action(R.id.library_choose_raw,R.string.library_choose_raw,session::previewRaw);h.action(R.id.library_delete,R.string.library_delete_pending,session::delete);}
                case SELECT->{h.text(R.string.library_select_notice);h.text(getString(R.string.library_count,selected,candidates));
                    if(session.draft.candidates().stream().noneMatch(v->v.text()!=null || v.image()))h.text(R.string.library_no_candidates);
                    h.text(R.string.library_source);h.add(edit(R.id.library_source,R.string.library_source,session.source,2048,v->session.metadataChanged(0,v)));
                    h.text(R.string.library_author);h.add(edit(R.id.library_author,R.string.library_author,session.author,1024,v->session.metadataChanged(1,v)));
                    h.text(R.string.library_date);h.add(edit(R.id.library_date,R.string.library_date,session.date,128,v->session.metadataChanged(2,v)));
                    h.action(R.id.library_prepare,R.string.library_prepare,session::previewSelected);h.action(R.id.library_delete,R.string.library_delete_pending,session::delete);}
                case POST->{h.text(R.string.library_selected_post);h.text(R.string.library_final_notice);h.text(R.string.library_conversion);
                    metadata(h,R.string.library_source,session.description.source());metadata(h,R.string.library_author,session.description.author());metadata(h,R.string.library_date,session.description.date());
                    final var keep=button(R.id.library_keep,session.kept?R.string.library_kept:R.string.library_keep,session::keep);keep.setEnabled(!session.kept);h.add(keep);
                    h.action(R.id.library_delete,session.kept?R.string.library_delete:R.string.library_delete_pending,PrivateLibraryActivity.this::delete);
                    if(session.original!=null)h.action(R.id.library_edit,R.string.library_edit,session::selectSaved);}
                case RAW->rawHeader(h);
                default->{}
            }
        }
        private void metadata(Holder h,int label,String value){h.text(getString(label)+"\n"+(value.isEmpty()?getString(R.string.library_absent):value));}
        private void selection(Holder h,int index){
            final var value=session.draft.selections().get(index);
            if(value.image())h.text(R.string.library_add_image);
            else {final var input=edit(R.id.library_selected_text,R.string.library_selected_post,session.textEdits.get(index),32768,v->{
                if(!session.textChanged(index,v))((EditText)h.body.findViewById(R.id.library_selected_text)).setError(getString(R.string.library_format_error));
            });input.setTag(index);h.add(input);}
            final var controls=new LinearLayout(PrivateLibraryActivity.this);
            final var up=button(R.id.library_move_up,R.string.library_up,()->session.move(index,index-1));up.setTag(index);up.setEnabled(index>0);
            final var down=button(R.id.library_move_down,R.string.library_down,()->session.move(index,index+1));down.setTag(index);down.setEnabled(index<selected-1);
            final var remove=button(R.id.library_remove,R.string.library_remove,()->session.remove(index));remove.setTag(index);
            for(final var b:new Button[]{up,down,remove}){b.setLayoutParams(new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));controls.addView(b);}h.add(controls);
        }
        private void candidate(Holder h,int index){
            final var value=session.draft.candidates().get(index);
            if(value.text()!=null){
                final var input=new EditText(PrivateLibraryActivity.this);input.setId(R.id.library_candidate);input.setTag(index);
                input.setText(value.text());input.setTextColor(getColor(R.color.cloud));input.setTextSize(16);input.setSaveEnabled(false);
                input.setKeyListener(null);input.setTextIsSelectable(true);input.setFocusable(true);input.setFocusableInTouchMode(true);input.setCursorVisible(false);
                input.setCustomSelectionActionModeCallback(LOCAL_SELECTION);input.setContentDescription(getString(R.string.library_add_range));h.add(input);
                final var add=button(R.id.library_add_range,R.string.library_add_range,()->session.addRange(index,input.getSelectionStart(),input.getSelectionEnd()));add.setTag(index);h.add(add);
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
    private void renderRaw(Rows.Holder h){
        h.text(R.string.library_raw_notice);
        rawKeep=button(R.id.library_keep,session.kept?R.string.library_kept:R.string.library_keep,session::keep);
        rawKeep.setEnabled(!session.kept && session.rawReady);h.add(rawKeep);
        h.action(R.id.library_delete,session.kept?R.string.library_delete:R.string.library_delete_pending,this::delete);
        final var links=button(R.id.archive_links,R.string.archive_links,()->{});h.add(links);
        final var status=text("");status.setId(R.id.archive_links_status);h.add(status);
        rawLinks=new ArchiveLinksController(this,session.rawTor,()->resumed && !session.busy && session.state==PrivateLibrarySession.State.RAW,
            this::openRawLink,links,status);rawLinks.replace(session.raw==null?null:session.raw.document);
        if(session.raw==null)return;
        h.action(R.id.library_display_raw,R.string.library_display_raw,()->{cancelChild();session.rawDisplayRequested=true;render();});
        if(!session.rawDisplayRequested)return;
        rawStatus=text(getString(R.string.library_working));h.add(rawStatus);
        try {
            if(rawRenderer!=null)throw new java.io.IOException("Previous raw renderer remains owned");
            rawRenderer=new RawPageRenderer(this,session.raw,ready->{
                session.rawReady=ready;
                if(rawKeep!=null)rawKeep.setEnabled(ready && !session.kept && !session.busy);
                if(rawStatus!=null)rawStatus.setText(ready?"":getString(rawRenderer!=null && rawRenderer.limited()?R.string.library_limit_error:R.string.library_raw_display_error));
            });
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
    private void openRawLink(String destination){
        if(!resumed || session.busy || session.raw==null || child!=null)return;
        final var classification=crypto.crab.app.purl.utils.ViewerDestination.classifyUrl(destination);
        final boolean tor=session.rawTor || classification.kind()==crypto.crab.app.purl.utils.ViewerDestination.Kind.ONION;
        if(!classification.permits(tor))return;
        // Consume display authority before preparing a different online renderer. Recovery is local and explicit.
        session.rawDisplayRequested=false;render();
        if(rawRenderer!=null || session.state!=PrivateLibrarySession.State.RAW)return;
        final var operation=new Child(destination,tor);child=operation;
        final var coordinator=NativeFormProxyCoordinator.getInstance(getApplicationContext());
        operation.observation=coordinator.observeAvailability(()->progressChild(operation));
        if(tor){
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
        if(operation.tor){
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
        try{intent=ArchiveOnlineActivity.intent(this,operation.destination,operation.tor,operation.ready);}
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
