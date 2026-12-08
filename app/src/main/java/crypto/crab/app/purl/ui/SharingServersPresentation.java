package crypto.crab.app.purl.ui;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.google.android.material.button.MaterialButton;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.AddressTextView;

/** Reuses the original bounded native fields; only their composition changes. */
final class SharingServersPresentation {
    final SharingServersActivity activity;
    final SettingsSurfaces ui;
    final LinearLayout root,body,form,saved,feedback,intro,officialPanel,customPanel,effectivePanel,actions,restoreHome;
    final TextView selector,status;
    final CompoundButton official,custom;
    private final View legacy;
    private final TextView restore;
    private final LinearLayout fileLimit;
    private final TextView fileLimitValue;
    private final LinearLayout savedActions,savedProvider;
    private final TextView savedHeading;
    // Original fields this composition gave a minimum height, with that height.
    private final java.util.List<EditText> minimumOwners=new java.util.ArrayList<>();
    // The open selector sheet and its rows: a rendering of the screen's draft mode, never a choice of its own.
    private RadioGroup sheet;
    private boolean renderingSheet;
    // State restored from the saved state and not in place yet. A restored surface ("servers" or "server-info") opens once the
    // root is attached or, for a selector, once the screen's own store read has settled: a sheet offered over that read could
    // show a choice the settled draft does not hold. The page position is applied with it. Each is saved as it was restored
    // until then, and a surface opened meanwhile replaces a selector still waiting.
    private String restoredSurface;
    private int restoredSurfaceScroll,restoredPageScroll;
    private boolean pageScrollPending;

    SharingServersPresentation(SharingServersActivity activity,View legacy){
        this.activity=activity;this.legacy=legacy;ui=new SettingsSurfaces(activity);
        root=ui.column();root.setId(R.id.sharing_main);root.setBackgroundColor(ui.background);
        ui.add(root,ui.header(R.string.settings_section_servers,R.id.sharing_back,activity::finish,false,null));
        body=ui.column();body.setId(R.id.sharing_content);var scroll=ui.scroller(body);scroll.setId(R.id.sharing_scroll);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        intro=ui.column();intro.setId(R.id.settings_servers_intro);ui.add(body,intro);guidance();
        fileLimit=ui.row();
        fileLimit.setId(R.id.sharing_file_limit);
        fileLimit.setMinimumHeight(ui.dp(56));
        fileLimit.setPadding(ui.dp(16),ui.dp(12),ui.dp(16),ui.dp(12));
        fileLimit.setBackground(ui.shape(ui.panel,ui.outline,ui.zorro?6:16));
        fileLimit.setFocusable(true);
        fileLimit.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(host,info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
        final var limitLabel=ui.text(ui.str(R.string.live_limit_title),16,true,ui.ink);
        fileLimitValue=ui.text("",15,false,ui.muted);
        fileLimitValue.setId(R.id.sharing_file_limit_value);
        final boolean stacked=activity.getResources().getConfiguration().fontScale>=1.5f
                || activity.getResources().getConfiguration().screenWidthDp<360;
        final LinearLayout copy=stacked?ui.column():ui.row();
        if(stacked){ui.add(copy,limitLabel);ui.add(copy,fileLimitValue);}
        else{
            copy.addView(limitLabel,new LinearLayout.LayoutParams(0,-2,1));
            copy.addView(fileLimitValue,new LinearLayout.LayoutParams(-2,-2));
        }
        fileLimit.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
        final var chevron=new android.widget.ImageView(activity);
        chevron.setImageResource(ui.zorro?R.drawable.e_ic_chevron_right:R.drawable.b_ic_chevron_right_s);
        chevron.setImageTintList(ColorStateList.valueOf(ui.primary));
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        final var glyph=new LinearLayout.LayoutParams(ui.dp(22),ui.dp(22));
        glyph.setMarginStart(ui.dp(12));
        fileLimit.addView(chevron,glyph);
        final var limitPlacement=new LinearLayout.LayoutParams(-1,-2);
        limitPlacement.bottomMargin=ui.dp(18);
        body.addView(fileLimit,limitPlacement);
        feedback=ui.column();feedback.setId(R.id.sharing_status_panel);feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);ui.add(body,feedback);status=take(R.id.sharing_status);ui.add(feedback,status);
        form=ui.column();form.setId(R.id.sharing_form_group);ui.add(body,form);
        var hidden=ui.column();hidden.setVisibility(View.GONE);ui.add(form,hidden);official=take(R.id.sharing_official);custom=take(R.id.sharing_custom);ui.add(hidden,official);ui.add(hidden,custom);
        var selectorLabel=ui.text(ui.str(R.string.settings_section_server_label),14,true,ui.muted);selectorLabel.setPadding(0,0,0,ui.dp(7));ui.add(form,selectorLabel);
        selector=ui.text("",16,false,ui.ink);selector.setId(R.id.sharing_selector);selector.setMinimumHeight(ui.dp(60));selector.setCompoundDrawablePadding(ui.dp(16));selector.setPadding(ui.dp(16),ui.dp(12),ui.dp(16),ui.dp(12));
        selector.setCompoundDrawablesRelativeWithIntrinsicBounds(0,0,R.drawable.b_ic_expand_more_s,0);selector.setCompoundDrawableTintList(ColorStateList.valueOf(ui.primary));selector.setCompoundDrawablePadding(ui.dp(12));selector.setFocusable(true);selector.setClickable(true);selector.setBackground(ui.shape(ui.panel,ui.outline,ui.zorro?6:12));selector.setOnClickListener(v->select());ui.add(form,selector);ui.gap(form,18);
        officialPanel=ui.group(form,R.string.settings_section_official_title,false);officialPanel.setId(R.id.sharing_official_card);
        ui.add(officialPanel,operator());ui.add(officialPanel,ui.paragraph(ui.str(R.string.settings_section_official_limits),true));
        AddressTextView officialAddresses=take(R.id.sharing_official_addresses);styleAddress(officialAddresses);ui.add(officialPanel,officialAddresses);
        customPanel=ui.column();customPanel.setId(R.id.sharing_custom_card);ui.add(form,customPanel);
        var mailbox=ui.group(customPanel,R.string.settings_section_mailbox,false);field(mailbox,R.id.sharing_mailbox,R.id.sharing_mailbox_layout,R.id.sharing_mailbox_label,R.id.sharing_mailbox_error_row,R.string.settings_section_wss);
        var files=ui.group(customPanel,R.string.settings_section_files,false);field(files,R.id.sharing_host,R.id.sharing_host_layout,R.id.sharing_host_label,R.id.sharing_host_error_row,R.string.settings_section_host);ui.gap(files,12);field(files,R.id.sharing_port,R.id.sharing_port_layout,R.id.sharing_port_label,R.id.sharing_port_error_row,R.string.settings_section_port);
        effectivePanel=ui.group(form,R.string.settings_section_effective,false);AddressTextView effective=take(R.id.sharing_effective);styleAddress(effective);ui.add(effectivePanel,effective);
        saved=ui.column();saved.setId(R.id.sharing_saved_group);saved.setVisibility(View.GONE);ui.add(body,saved);
        var savedPanel=ui.group(saved,R.string.settings_section_effective,false);
        savedHeading=((ViewGroup)savedPanel.getParent()).findViewWithTag("settings.group.heading");
        savedProvider=ui.column();ui.add(savedProvider,operator());ui.add(savedProvider,ui.paragraph(ui.str(R.string.settings_section_official_limits),true));ui.add(savedPanel,savedProvider);
        int[] values={R.id.sharing_saved_mailbox,R.id.sharing_saved_mailbox_host,R.id.sharing_saved_relay};int[] labels={R.string.settings_section_mailbox,R.string.settings_section_mailbox_host,R.string.settings_section_files};
        for(int i=0;i<values.length;i++){var label=ui.text(ui.str(labels[i]),14,true,ui.muted);label.setPadding(0,ui.dp(8),0,ui.dp(6));ui.add(savedPanel,label);AddressTextView v=new AddressTextView(activity);v.setId(values[i]);styleAddress(v);ui.add(savedPanel,v);}
        var edit=ui.button(R.string.settings_section_edit,false);edit.setId(R.id.sharing_edit);
        ui.add(body,ui.paragraph(ui.str(R.string.settings_section_local),true));
        if(!ui.zorro){body.removeView(feedback);ui.add(body,feedback);}
        savedActions=ui.column();ui.add(body,savedActions);ui.add(savedActions,edit);ui.gap(savedActions,12);savedActions.setVisibility(View.GONE);
        restoreHome=ui.column();restoreHome.setId(R.id.sharing_restore_home);ui.add(form,restoreHome);
        restore=take(R.id.sharing_restore);styleButton(restore,R.string.settings_section_restore,false);ui.add(restoreHome,restore);
        actions=ui.column();actions.setId(R.id.sharing_form_actions);actions.setPadding(ui.dp(16),ui.dp(8),ui.dp(16),ui.dp(8));ui.add(root,actions);
        View save=take(R.id.sharing_save);styleButton((TextView)save,R.string.settings_section_save,true);ui.add(actions,save);ui.add(actions,take(R.id.sharing_save_reason_row));
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->placeActions());
    }
    @SuppressWarnings("unchecked") private <T extends View>T take(int id){T v=(T)legacy.findViewById(id);if(v==null)throw new IllegalStateException("Missing original server control "+id);if(v.getParent() instanceof ViewGroup group)group.removeView(v);v.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));return v;}
    private void styleAddress(AddressTextView v){v.setTextSize(14);v.setTextColor(ui.ink);v.setTypeface(Typeface.MONOSPACE);v.setTextIsSelectable(true);v.setPadding(0,ui.dp(6),0,ui.dp(6));}
    private TextView operator(){var label=ui.text(ui.str(R.string.settings_section_official_operator),16,true,ui.ink);label.setPadding(0,ui.dp(8),0,ui.dp(12));return label;}
    private void field(LinearLayout parent,int fieldId,int boxId,int labelId,int errorId,int shortLabel){
        EditText field=legacy.findViewById(fieldId);
        TextView label=ui.zorro?take(labelId):ui.text(ui.str(shortLabel),14,true,ui.muted);
        label.setId(labelId);label.setText(shortLabel);label.setLabelFor(fieldId);label.setPadding(0,0,0,ui.dp(7));ui.add(parent,label);
        if(ui.zorro){ui.add(parent,take(fieldId));ui.add(parent,take(errorId));}
        else{
            // Reparent the original EditText without floating-label chrome. The existing
            // Activity error-row path owns validation, just as it does in Zorro.
            ui.add(parent,take(fieldId));field.setHint(null);field.setBackground(ui.shape(ui.panel,ui.outline,12));field.setPadding(ui.dp(16),ui.dp(12),ui.dp(16),ui.dp(12));field.setMinimumHeight(ui.dp(60));minimumOwners.add(field);
            var error=ui.row();error.setId(errorId);error.setVisibility(View.GONE);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            int textId=fieldId==R.id.sharing_mailbox?R.id.sharing_mailbox_error:fieldId==R.id.sharing_host?R.id.sharing_host_error:R.id.sharing_port_error;
            var errorText=ui.text("",14,false,ui.color(R.color.b_error));errorText.setId(textId);errorText.setPadding(0,ui.dp(6),0,0);ui.add(error,errorText);ui.add(parent,error);
            androidx.core.view.ViewCompat.setAccessibilityDelegate(field,new androidx.core.view.AccessibilityDelegateCompat(){
                @Override public void onInitializeAccessibilityNodeInfo(View host,androidx.core.view.accessibility.AccessibilityNodeInfoCompat info){
                    super.onInitializeAccessibilityNodeInfo(host,info);
                    boolean invalid=error.getVisibility()==View.VISIBLE;info.setContentInvalid(invalid);if(invalid)info.setError(errorText.getText());
                }
            });
        }
        // Preserve the original EditText, input bounds, native selection and key listener.
        field.setTextSize(16);
    }
    /**
     * Re-applies the minimum height this composition gave its Clear fields. The original layout wraps each in a Material
     * TextInputLayout; the field is reparented here, but that retired container still observes it and, whenever its line count
     * falls, restores the minimum height it saw at inflation (zero), which would let the field shrink under its 48dp target.
     * The screen's own text watcher is registered after the container's, so it calls this once that has run.
     */
    void keepFieldMinimum(){for(EditText field:minimumOwners)if(field.getMinimumHeight()!=ui.dp(60))field.setMinimumHeight(ui.dp(60));}
    void fieldError(EditText field,TextView label,boolean invalid){
        int start=field.getPaddingStart(),top=field.getPaddingTop(),end=field.getPaddingEnd(),bottom=field.getPaddingBottom();
        if(ui.zorro)field.setBackgroundResource(invalid?R.drawable.e_bg_field_error:R.drawable.e_bg_field);
        else field.setBackground(ui.shape(ui.panel,invalid?ui.color(R.color.b_error):ui.outline,12));
        field.setPaddingRelative(start,top,end,bottom);label.setTextColor(invalid?ui.color(ui.zorro?R.color.e_cut_text:R.color.b_error):(ui.zorro?ui.ink:ui.muted));
    }
    void placeActions(){
        if(root.getHeight()==0)return;
        float height=root.getHeight()/activity.getResources().getDisplayMetrics().density;
        boolean inline=height<500||(activity.getResources().getConfiguration().fontScale>=1.5f&&height<700);
        ViewGroup target=inline?body:root;
        if(actions.getParent()==target)return;
        ((ViewGroup)actions.getParent()).removeView(actions);
        actions.setPadding(inline?0:ui.dp(16),ui.dp(inline?16:8),inline?0:ui.dp(16),inline?0:ui.dp(8));ui.add(target,actions);
    }
    private void styleButton(TextView view,int title,boolean filled){
        view.setText(title);view.setTextSize(16);view.setAllCaps(false);view.setMinimumHeight(ui.dp(48));view.setPadding(ui.dp(16),ui.dp(12),ui.dp(16),ui.dp(12));
        if(view instanceof MaterialButton b){b.setIcon(null);b.setInsetTop(0);b.setInsetBottom(0);b.setCornerRadius(ui.dp(ui.zorro?6:28));b.setStrokeWidth(ui.dp(ui.zorro?1.5f:1));b.setStrokeColor(ColorStateList.valueOf(ui.zorro?ui.outline:ui.primary));b.setBackgroundTintList(ColorStateList.valueOf(filled&&!ui.zorro?ui.primary:ui.panel));b.setTextColor(filled&&!ui.zorro?ui.background:ui.primary);
            // Clear keeps Material's background so the existing disabled owner can set its
            // contrasting stroke. Zorro owns a separate comic surface restored after disablement.
            if(ui.zorro){b.setBackground(ui.shape(ui.panel,ui.outline,6));b.setBackgroundTintList(null);}
        }
    }
    CharSequence pair(crypto.crab.app.purl.utils.SharingServerConfig config){
        var text=new android.text.SpannableStringBuilder();
        int[] labels={R.string.settings_section_mailbox,R.string.settings_section_mailbox_host,R.string.settings_section_files};
        String[] values={config.mailboxUrl(),config.mailbox().authority(),config.fileRelay().authority()};
        for(int i=0;i<labels.length;i++){
            if(i>0){text.append('\n');int gap=text.length();text.append('\n');text.setSpan(new android.text.style.LineHeightSpan.Standard(ui.dp(12)),gap,gap+1,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);}int start=text.length();text.append(ui.str(labels[i]));int end=text.length();text.append('\n').append(values[i]);
            text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),start,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new android.text.style.TypefaceSpan("sans-serif"),start,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new android.text.style.ForegroundColorSpan(ui.muted),start,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return text;
    }
    private void guidance(){intro.removeAllViews();if(ui.zorro)ui.add(intro,ui.message(ui.str(R.string.settings_section_server_intro),R.drawable.settings_zorro_servers,this::info));else{var line=ui.row();ui.surface(line,ui.panel);line.setPadding(ui.dp(16),ui.dp(16),ui.dp(16),ui.dp(16));line.addView(ui.text(ui.str(R.string.settings_section_server_intro),16,false,ui.muted),new LinearLayout.LayoutParams(0,-2,1));var help=ui.icon(R.drawable.settings_help_glyph,View.generateViewId(),R.string.settings_section_info,true);line.addView(help,new LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));help.setOnClickListener(v->info());ui.add(intro,line);}ui.gap(intro,18);}
    void bindFileLimit(Runnable open){fileLimit.setOnClickListener(v->open.run());}
    void fileLimit(CharSequence value,boolean ready){
        fileLimitValue.setText(value);
        fileLimit.setContentDescription(ui.str(R.string.live_limit_title)+", "+value);
        fileLimit.setEnabled(ready);
    }
    void renderMode(boolean customMode){
        selector.setText(ui.str(customMode?R.string.settings_section_custom:R.string.settings_section_official));selector.setEnabled(official.isEnabled()&&custom.isEnabled());
        ui.groupVisible(officialPanel,!customMode);customPanel.setVisibility(customMode?View.VISIBLE:View.GONE);ui.groupVisible(effectivePanel,customMode);restoreHome.setVisibility(customMode?View.VISIBLE:View.GONE);
        savedHeading.setText(customMode?R.string.settings_section_effective:R.string.settings_section_official_title);savedProvider.setVisibility(customMode?View.GONE:View.VISIBLE);
        renderSheet();
    }
    void showSaved(boolean value){
        form.setVisibility(value?View.GONE:View.VISIBLE);saved.setVisibility(value?View.VISIBLE:View.GONE);savedActions.setVisibility(value?View.VISIBLE:View.GONE);actions.setVisibility(value?View.GONE:View.VISIBLE);
        if(restore.getParent() instanceof ViewGroup parent)parent.removeView(restore);ui.add(value?savedActions:restoreHome,restore);
    }
    void status(int message){
        status.setText(message);feedback.removeAllViews();
        boolean savedState=message==R.string.sharing_saved;
        boolean quiet=message==R.string.sharing_local_notice||message==R.string.sharing_draft_notice;
        intro.setVisibility(savedState&&ui.zorro?View.GONE:View.VISIBLE);feedback.setVisibility(quiet?View.GONE:View.VISIBLE);
        if(quiet)return;
        if(ui.zorro){
            CharSequence shown=savedState?ui.str(R.string.settings_section_server_saved):status.getText();status.setText(shown);
            var speech=ui.message(shown,message==R.string.sharing_load_failed||message==R.string.sharing_save_failed?R.drawable.settings_zorro_warning:R.drawable.settings_zorro_calm,this::info);
            TextView drawn=speech.findViewWithTag("settings.speech.text");ViewGroup slot=(ViewGroup)drawn.getParent();int at=slot.indexOfChild(drawn);var params=drawn.getLayoutParams();slot.removeView(drawn);if(status.getParent() instanceof ViewGroup old)old.removeView(status);slot.addView(status,at,params);status.setTextSize(16);status.setTextColor(ui.ink);status.setIncludeFontPadding(false);ui.add(feedback,speech);
        }else{
            if(savedState){feedback.setBackground(null);feedback.setPadding(0,0,0,0);ui.add(feedback,ui.heading(R.string.sharing_state_saved));status.setText(R.string.settings_section_saved_result);}
            else{ui.surface(feedback,ui.panel);feedback.setPadding(ui.dp(16),ui.dp(12),ui.dp(16),ui.dp(12));}
            ui.add(feedback,status);
        }
    }
    private void select(){
        // One single-choice collection for accessibility (2 rows, selected = checked), as the former on-page mode group was.
        final var group=new RadioGroup(activity);group.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);boolean customChosen=custom.isChecked();
        ui.choice(group,View.generateViewId(),ui.str(R.string.settings_section_official),0).setChecked(!customChosen);ui.choice(group,View.generateViewId(),ui.str(R.string.settings_section_custom),1).setChecked(customChosen);
        group.setOnCheckedChangeListener((g,id)->{
            if(renderingSheet)return;
            // The screen's own mode controls are what admit a choice. A tap it cannot accept is undone at once,
            // so the sheet never shows a choice the draft did not accept; the sheet stays for Close or Back.
            if(!official.isEnabled()||!custom.isEnabled()){renderSheet();return;}
            boolean customChoice=g.getChildAt(1).getId()==id;ui.dismiss();(customChoice?custom:official).setChecked(true);
        });
        // The dismiss listener runs on a later main-loop message: assign after show(), and only release this sheet.
        ui.show("servers",R.string.settings_section_server_label,group,true,()->{if(sheet==group)sheet=null;});sheet=group;
    }
    /** The open sheet shows the draft and admits exactly what the screen admits. Rendering never fires a choice. */
    private void renderSheet(){
        if(sheet==null)return;renderingSheet=true;
        try{
            boolean admitted=official.isEnabled()&&custom.isEnabled();boolean customChosen=custom.isChecked();
            for(int i=0;i<2;i++){var row=(CompoundButton)sheet.getChildAt(i);row.setEnabled(admitted);row.setChecked((i==1)==customChosen);}
        }finally{renderingSheet=false;}
    }
    void info(){
        restoredSurface=null; // a surface that is opened now replaces a selector still waiting for the read
        ui.info("server-info",R.string.settings_section_servers,new int[]{R.string.settings_section_operator,R.string.settings_section_privacy,R.string.settings_section_matching,R.string.settings_section_roles,R.string.settings_section_saving,R.string.settings_section_controls},new CharSequence[]{ui.str(R.string.settings_section_provider_info),ui.str(R.string.sharing_privacy_help),ui.str(R.string.sharing_matching_help),ui.str(R.string.sharing_roles_help),ui.str(R.string.sharing_local_notice),activity.getString(R.string.settings_section_server_commands,ui.str(R.string.settings_section_save),ui.str(R.string.settings_section_restore))});
    }
    void save(Bundle state){
        // The surface that should be open: one that is open, else one restored and not opened yet (a selector still waiting
        // for its own load). The sheet is deliberately closed while it waits, so the dialog helper cannot read its position:
        // it is saved with its identity.
        if(ui.modal==null&&restoredSurface!=null){state.putString("sharing.ui.modal",restoredSurface);state.putInt("sharing.ui.modal.scroll",restoredSurfaceScroll);}
        else ui.saveModal(state,"sharing.ui.");
        // A page position still waiting to be applied is saved as it was restored.
        state.putInt("sharing.ui.scroll",pageScrollPending?restoredPageScroll:((ScrollView)root.findViewById(R.id.sharing_scroll)).getScrollY());
    }
    void restore(Bundle state){
        if(state==null)return;
        restoredSurface=state.getString("sharing.ui.modal");restoredSurfaceScroll=state.getInt("sharing.ui.modal.scroll");
        restoredPageScroll=state.getInt("sharing.ui.scroll");pageScrollPending=true;
        // The selector is not opened here: this screen is still reading its store, and a sheet offered over that
        // read could show a choice the settled draft does not hold. loadSettled() opens it from the settled draft.
        root.post(()->{
            if(activity.isFinishing()||activity.isDestroyed())return;
            ((ScrollView)root.findViewById(R.id.sharing_scroll)).scrollTo(0,restoredPageScroll);pageScrollPending=false;
            if("server-info".equals(restoredSurface))info();
            ui.restoreModalScroll(restoredSurfaceScroll);
        });
    }
    /**
     * Called once the store read has settled. A selector that was open before recreation returns now, showing the settled draft;
     * no choice, Save or Restore is replayed. A surface opened since restoration has already replaced it.
     */
    void loadSettled(){
        if(!"servers".equals(restoredSurface)||ui.dialog!=null)return;
        restoredSurface=null;select();ui.restoreModalScroll(restoredSurfaceScroll);
    }
    void close(){ui.dismiss();}
}
