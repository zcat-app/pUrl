package crypto.crab.app.purl.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.widget.SwitchCompat;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.nym.WebDnsEditor;
import crypto.crab.app.purl.nym.NymMixnetSettingsActivity;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Approved Settings pages within the original Activity; feature owners remain in SettingsActivity. */
final class SettingsPresentation {
    enum Page { HOME, BROWSING, PROTECTION, APPEARANCE }
    final SettingsActivity activity;
    final SettingsSurfaces ui;
    final LinearLayout root, header;
    final FrameLayout pages;
    final Map<Page,ScrollView> screens=new LinkedHashMap<>();
    final RadioGroup languages;
    final LinearLayout languageHome;
    final SizeLimitSettings sizes;
    TextView languageError, browsingError;
    Page page=Page.HOME;
    // Reading positions restored from the saved state, each applied when its page is next laid out: a hidden page has no
    // scroll range yet, so a position posted while it is hidden would be clamped away. A position stays here, and is saved as
    // it was restored, until the layout that applies it.
    private final Map<Page,Integer> restoredScroll=new EnumMap<>(Page.class);
    // The modal restored from the saved state, with its reading position. It opens once the root is attached; until then it is
    // state as well, so a save before that moment keeps it.
    private String restoredModal;
    private int restoredModalScroll;

    SettingsPresentation(SettingsActivity activity) {
        this.activity=activity;ui=new SettingsSurfaces(activity);root=ui.column();root.setId(R.id.settings_root);root.setBackgroundColor(ui.background);
        header=ui.header(R.string.purl_settings,R.id.back_arrow,this::back,true,this::menu);ui.add(root,header);
        pages=new FrameLayout(activity);root.addView(pages,new LinearLayout.LayoutParams(-1,0,1));
        for(Page value:Page.values()){
            var body=ui.column();body.setTag("settings.body."+value.name());var scroll=ui.scroller(body);scroll.setTag("settings.page."+value.name());
            screens.put(value,scroll);pages.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        }
        sizes=new SizeLimitSettings(activity,ui);
        home(body(Page.HOME));browsing(body(Page.BROWSING));protection(body(Page.PROTECTION));appearance(body(Page.APPEARANCE));
        languageHome=ui.column();languageHome.setVisibility(View.GONE);languages=new RadioGroup(activity);languages.setOrientation(LinearLayout.VERTICAL);ui.add(languageHome,languages);ui.add(root,languageHome);
        languages.setSaveFromParentEnabled(false);
        languageError=preferenceMessage(languages,R.id.settings_language_error);
        ui.choice(languages,R.id.czech,ui.str(R.string.language_endonym_cs),0);
        ui.choice(languages,R.id.english,ui.str(R.string.language_endonym_en),1);
        ui.choice(languages,R.id.spanish,ui.str(R.string.language_endonym_es),2);
        ui.choice(languages,R.id.russian,ui.str(R.string.language_endonym_ru),3);
        activity.getOnBackPressedDispatcher().addCallback(activity,new OnBackPressedCallback(true){@Override public void handleOnBackPressed(){back();}});
        show(Page.HOME);
    }
    private LinearLayout body(Page p){return (LinearLayout)((LinearLayout)screens.get(p).getChildAt(0)).getChildAt(0);}
    void refreshWebDns(){
        var editor = new WebDnsEditor(activity, WebDnsEditor.Scope.SETTINGS);
        var selected = editor.selected();
        root.<TextView>findViewById(R.id.web_dns_summary).setText(selected == WebDnsEditor.Item.DEFAULTS
                ? R.string.web_dns_defaults_summary : WebDnsPicker.title(selected));
    }

    private void home(LinearLayout body){
        if(ui.zorro)ui.add(body,ui.message(ui.str(R.string.settings_section_home_prompt),R.drawable.settings_zorro_settings,null,false,true));
        var connection=ui.group(body,R.string.settings_section_connection,false);
        nav(connection,R.id.settings_browsing_open,R.string.settings_section_browsing,R.string.settings_section_browsing_summary,R.drawable.b_ic_shield,()->show(Page.BROWSING));
        var dns = nav(connection,R.id.web_dns_open,R.string.web_dns_title,0,R.drawable.b_ic_dns,
                opener -> WebDnsPicker.showFrom(activity, WebDnsEditor.Scope.SETTINGS, null, this::refreshWebDns, opener));
        var provider = ui.text("",14,false,ui.muted);
        provider.setId(R.id.web_dns_summary);
        ui.add((LinearLayout)dns.getChildAt(1),provider);
        nav(connection,R.id.nym_settings_open,R.string.nym_mixnet_title,R.string.settings_section_nym_summary,R.drawable.b_ic_nym_on_s,()->activity.startActivity(new Intent(activity,NymMixnetSettingsActivity.class)));
        var namesRow=nav(connection,R.id.i2p_names_open,R.string.settings_section_addresses,0,R.drawable.b_ic_i2p,()->I2pNamesActivity.open(activity));
        // The observer can still publish the accepted count, without inventing a zero while unknown.
        var names=ui.text("",14,false,ui.muted);names.setId(R.id.i2p_names_summary);names.setVisibility(View.GONE);ui.add((LinearLayout)namesRow.getChildAt(1),names);
        var serverRow=nav(connection,R.id.sharing_servers_open,R.string.settings_section_servers,0,R.drawable.b_ic_dns,()->activity.startActivity(new Intent(activity,SharingServersActivity.class)));
        var summary=ui.text("",14,false,ui.muted);summary.setId(R.id.sharing_servers_summary);summary.setVisibility(View.GONE);ui.add((LinearLayout)serverRow.getChildAt(1),summary);ui.finishRows(connection);
        final var limits=ui.group(body,R.string.size_limits,false);
        if(crypto.crab.app.purl.model.ArchiveLimitSettings.available()){
            sizes.bind(nav(limits,R.id.settings_archive_limit,R.string.size_archive_title,0,
                    R.drawable.b_ic_file,sizes::openArchive),true);
        }
        sizes.bind(nav(limits,R.id.settings_file_limit,R.string.size_file_title,0,
                R.drawable.b_ic_send,sizes::openFile),false);
        ui.finishRows(limits);
        var app=ui.group(body,R.string.settings_section_app,false);
        nav(app,R.id.settings_appearance_open,R.string.appearance_title,ui.zorro?R.string.appearance_zorro:R.string.appearance_clear,R.drawable.b_ic_contrast,()->show(Page.APPEARANCE));
        var language=nav(app,R.id.settings_language_open,R.string.language,0,R.drawable.b_ic_translate,this::language);
        var languageName=ui.text("",14,false,ui.muted);languageName.setId(R.id.settings_language_summary);ui.add((LinearLayout)language.getChildAt(1),languageName);
        var protect=nav(app,R.id.settings_protection_open,R.string.settings_section_protection,0,R.drawable.b_ic_lock,()->show(Page.PROTECTION));
        var status=ui.text("",14,false,ui.muted);status.setId(R.id.settings_protection_summary);ui.add((LinearLayout)protect.getChildAt(1),status);ui.finishRows(app);
    }
    private LinearLayout nav(LinearLayout parent,int id,int title,int subtitle,int icon,Runnable action){
        return nav(parent,id,title,subtitle,icon,v -> action.run());
    }
    private LinearLayout nav(LinearLayout parent,int id,int title,int subtitle,int icon,View.OnClickListener action){
        var row=ui.row();row.setId(id);row.setMinimumHeight(ui.dp(64));row.setPadding(0,ui.dp(12),0,ui.dp(12));row.setClickable(true);row.setFocusable(true);
        var image=new ImageView(activity);image.setImageResource(icon);image.setImageTintList(android.content.res.ColorStateList.valueOf(ui.primary));image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(image,new LinearLayout.LayoutParams(ui.dp(24),ui.dp(24)));
        var labels=ui.column();var lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginStart(ui.dp(16));lp.setMarginEnd(ui.dp(12));row.addView(labels,lp);
        ui.add(labels,ui.text(ui.str(title),17,true,ui.zorro?ui.ink:ui.primary));if(subtitle!=0)ui.add(labels,ui.text(ui.str(subtitle),14,false,ui.muted));
        var chevron=new ImageView(activity);chevron.setImageResource(R.drawable.b_ic_chevron_right);chevron.setImageTintList(android.content.res.ColorStateList.valueOf(ui.muted));chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(chevron,new LinearLayout.LayoutParams(ui.dp(20),ui.dp(20)));
        row.setOnClickListener(action);androidx.core.view.ViewCompat.setScreenReaderFocusable(row,true);row.setBackgroundResource(android.R.drawable.list_selector_background);ui.add(parent,row);ui.divider(parent);return row;
    }
    private TextView preferenceMessage(LinearLayout parent,int id){
        var message=ui.text("",16,true,ui.ink);
        message.setId(id);
        message.setVisibility(View.GONE);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setCompoundDrawablePadding(ui.dp(10));
        ui.add(parent,message);
        ((LinearLayout.LayoutParams) message.getLayoutParams()).bottomMargin=ui.dp(12);
        return message;
    }
    void stylePreferenceMessage(TextView message, boolean warning) {
        final boolean zorro = ui.zorro;
        final int fill = ui.color(warning
                ? zorro ? R.color.e_bubble_limit : R.color.b_warn_container
                : zorro ? R.color.e_bubble_stop : R.color.b_error_container);
        final int accent = ui.color(warning
                ? zorro ? R.color.e_label_limit : R.color.b_warn
                : zorro ? R.color.e_stop_border : R.color.b_error);
        final int ink = ui.color(zorro ? R.color.e_on_bubble
                : warning ? R.color.b_on_warn_container : R.color.b_on_error_container);
        ui.surface(message, fill, accent);
        message.setPadding(ui.dp(12), ui.dp(12), ui.dp(zorro ? 14 : 12), ui.dp(zorro ? 16 : 12));
        message.setTextColor(ink);
        final var glyph = activity.getDrawable(warning
                ? zorro ? R.drawable.e_ic_warning : R.drawable.b_ic_warning
                : zorro ? R.drawable.e_ic_block : R.drawable.b_ic_error);
        if (glyph != null) {
            glyph.mutate().setTint(accent);
            message.setCompoundDrawablesRelativeWithIntrinsicBounds(glyph, null, null, null);
        }
    }

    private void browsing(LinearLayout body){
        browsingError=preferenceMessage(body,R.id.settings_browsing_error);
        if(ui.zorro)ui.add(body,ui.message(ui.str(R.string.settings_section_browsing_zorro),R.drawable.settings_zorro_calm,null,false,ui.dark));
        else ui.add(body,ui.paragraph(ui.str(R.string.settings_section_browsing_lead),false));
        setting(body,R.id.tor_switch,R.string.settings_tor_title,R.string.settings_section_tor_short,()->info("tor"));
        setting(body,R.id.js_switch,R.string.enable_javascript,R.string.settings_section_js_short,()->info("js"));
        setting(body,R.id.safe_browsing_switch,R.string.settings_section_web_checks,R.string.settings_section_web_checks_short,()->info("safe"));
    }
    private void setting(LinearLayout parent,int id,int label,int description,Runnable info){
        var card=ui.column();ui.surface(card,ui.panel);card.setPadding(ui.dp(16),ui.dp(16),ui.dp(16),ui.dp(16));var line=ui.row();
        var title=ui.text(ui.str(label),17,true,ui.ink);ui.add(card,line);line.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        if(info!=null){var help=ui.icon(R.drawable.settings_help_glyph,View.generateViewId(),R.string.settings_section_info,true);help.setContentDescription(activity.getString(R.string.settings_section_info_for,ui.str(label)));help.setOnClickListener(v->info.run());line.addView(help,new LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));help.setTag("settings.help."+id);}
        var toggle=ui.toggle(id,label);line.addView(toggle,new LinearLayout.LayoutParams(ui.dp(52),ui.dp(48)));
        if(description!=0)ui.add(card,ui.paragraph(ui.str(description),true));ui.add(parent,card);ui.gap(parent,12);
    }
    private void protection(LinearLayout body){
        setting(body,R.id.screen_capture_switch,R.string.settings_section_protect_content,0,null);
        var status=ui.text("",14,false,ui.muted);status.setId(R.id.screen_capture_status);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);ui.add(body,status);
        String[] paragraphs=ui.str(R.string.screen_capture_description).split("\\n");
        if(ui.zorro){String s=paragraphs[0];int end=s.indexOf(". ");ui.add(body,ui.message(end<0?s:s.substring(0,end+1),R.drawable.settings_zorro_calm,null,false,ui.dark));paragraphs[0]=end<0?"":s.substring(end+2);}
        int[] headings={R.string.settings_section_limits,R.string.settings_section_accessibility,R.string.settings_section_capture};
        for(int i=0;i<paragraphs.length;i++)if(!paragraphs[i].isEmpty())ui.add(ui.group(body,headings[Math.min(i,2)],false),ui.paragraph(paragraphs[i],false));
    }
    private void appearance(LinearLayout body){
        var guidance=ui.column();guidance.setId(R.id.settings_appearance_message);ui.add(body,guidance);
        if(ui.zorro)ui.add(guidance,ui.message(ui.str(R.string.settings_section_mode_help),R.drawable.settings_zorro_calm,null,false,ui.dark));
        var styles=ui.group(body,R.string.settings_section_style,false);tableInsets(styles);var skin=new RadioGroup(activity);skin.setId(R.id.appearance_skin);skin.setSaveFromParentEnabled(false);ui.add(styles,skin);
        ui.choice(skin,R.id.skin_clear,ui.str(R.string.appearance_clear),0);ui.choice(skin,R.id.skin_zorro,ui.str(R.string.appearance_zorro),1);
        var modes=ui.group(body,R.string.settings_section_mode,false);tableInsets(modes);var mode=new RadioGroup(activity);mode.setId(R.id.appearance_mode);mode.setSaveFromParentEnabled(false);ui.add(modes,mode);
        ui.choice(mode,R.id.mode_system,ui.str(R.string.settings_section_system),0);
        ui.choice(mode,R.id.mode_light,ui.str(ui.zorro?R.string.appearance_zorro_light_short:R.string.appearance_light_short),1);
        ui.choice(mode,R.id.mode_dark,ui.str(ui.zorro?R.string.appearance_zorro_dark_short:R.string.appearance_dark_short),2);
        if(!ui.zorro)ui.add(body,ui.paragraph(ui.str(R.string.settings_section_mode_help),true));
        var status=ui.text("",14,false,ui.muted);status.setId(R.id.appearance_status);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);if(!ui.zorro){ui.surface(status,ui.panel);status.setPadding(ui.dp(16),ui.dp(16),ui.dp(16),ui.dp(16));}ui.add(body,status);
    }
    private void tableInsets(LinearLayout box){
        box.setPadding(ui.dp(1),ui.dp(12),ui.dp(3),ui.dp(12));
        if(ui.zorro&&box.getChildCount()>0)box.getChildAt(0).setPadding(ui.dp(16),ui.dp(8),ui.dp(16),ui.dp(12));
    }
    void appearanceMessage(int message){
        if(!ui.zorro)return;LinearLayout host=activity.findViewById(R.id.settings_appearance_message);String next=ui.str(message==0?R.string.settings_section_mode_help:message);
        if(next.equals(host.getTag()))return;host.setAccessibilityLiveRegion(message==0?View.ACCESSIBILITY_LIVE_REGION_NONE:View.ACCESSIBILITY_LIVE_REGION_POLITE);host.setTag(next);host.removeAllViews();ui.add(host,ui.message(next,message==0?R.drawable.settings_zorro_calm:R.drawable.settings_zorro_warning,null,false,message==0&&ui.dark));
    }
    void show(Page next){
        if(next!=Page.APPEARANCE && next!=Page.HOME)activity.cancelAppearanceSave();
        page=next;for(var e:screens.entrySet())e.getValue().setVisibility(e.getKey()==next?View.VISIBLE:View.GONE);
        ((TextView)header.getChildAt(1)).setText(switch(next){case HOME->ui.str(R.string.purl_settings);case BROWSING->ui.str(R.string.settings_section_browsing);case PROTECTION->ui.str(R.string.settings_section_protection);case APPEARANCE->ui.str(R.string.appearance_title);});
        header.findViewById(R.id.settings_sections_menu).setVisibility(next==Page.HOME?View.VISIBLE:View.GONE);
        applyRestoredScroll(next);
        activity.renderAppearance();
        screens.get(next).sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
    }
    /** Applies a page's restored reading position once that page has a real viewport (as a modal's scroll is restored). */
    private void applyRestoredScroll(Page target){
        final Integer position=restoredScroll.get(target);if(position==null)return;
        final ScrollView scroll=screens.get(target);
        // The position is consumed only by the layout that applies it: a save before that layout still writes it. A second
        // registration before then is harmless; both apply the same position in the same layout pass.
        scroll.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                if(scroll.getHeight()==0||scroll.getChildCount()==0||scroll.getChildAt(0).getHeight()==0)return;
                v.removeOnLayoutChangeListener(this);restoredScroll.remove(target);scroll.scrollTo(0,Math.min(position,range(scroll)));
            }
        });
    }
    private static int range(ScrollView scroll){return Math.max(0,scroll.getChildAt(0).getHeight()-scroll.getHeight()+scroll.getPaddingTop()+scroll.getPaddingBottom());}
    void back(){if(page==Page.HOME)activity.finishAfterAppearance();else show(Page.HOME);}
    void language(){
        ((android.view.ViewGroup)languages.getParent()).removeView(languages);
        ui.show("language",R.string.language,languages,true,()->{((android.view.ViewGroup)languages.getParent()).removeView(languages);ui.add(languageHome,languages);});
    }
    private void menu(){
        var body=ui.column();int[] titles={R.string.purl_guide,R.string.purl_about,R.string.purl_exit};int[] ids={R.id.guide,R.id.about,R.id.exit};int[] art={R.drawable.settings_zorro_guide,R.drawable.settings_zorro_about,R.drawable.settings_zorro_exit};int[] icons={R.drawable.b_ic_help,R.drawable.b_ic_info,R.drawable.b_ic_close};
        for(int i=0;i<titles.length;i++){
            final int at=i;var row=ui.row();row.setId(ids[i]);ui.surface(row,ui.panel);row.setMinimumHeight(ui.dp(64));row.setPadding(ui.dp(12),ui.dp(12),ui.dp(12),ui.dp(12));
            var image=new ImageView(activity);image.setImageResource(ui.zorro?art[i]:icons[i]);if(!ui.zorro)image.setImageTintList(android.content.res.ColorStateList.valueOf(ui.primary));image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(image,new LinearLayout.LayoutParams(ui.dp(ui.zorro?48:24),ui.dp(ui.zorro?48:24)));
            var text=ui.text(ui.str(titles[i]),17,true,ui.primary);var lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMarginStart(ui.dp(16));row.addView(text,lp);row.setClickable(true);row.setFocusable(true);row.setOnClickListener(v->{ui.dismiss();if(at==2)activity.finishAffinity();else activity.startActivity(new Intent(activity,at==0?UserGuideActivity.class:AboutActivity.class));});ui.add(body,row);ui.gap(body,12);
        }
        ui.show("menu",R.string.settings_section_menu,body,true,null);
    }
    void info(String key){
        switch(key){
            case "tor"->ui.info(key,R.string.settings_tor_title,new int[]{R.string.settings_section_new_visits,R.string.settings_section_route},new CharSequence[]{ui.str(R.string.enable_tor_description),ui.str(R.string.settings_section_fixed_route)});
            case "js"->ui.info(key,R.string.enable_javascript,new int[]{R.string.settings_section_code,R.string.settings_section_consent},new CharSequence[]{ui.str(R.string.enable_javascript_description)+" "+ui.str(R.string.settings_section_js_safety),ui.str(R.string.settings_section_js_consent)});
            case "safe"->ui.info(key,R.string.settings_section_safe_title,new int[]{R.string.settings_section_web_checks,R.string.settings_section_lookup},new CharSequence[]{ui.str(R.string.safe_browsing_description),ui.str(R.string.settings_sb_route_unverified)});
            default->throw new IllegalArgumentException("Unknown Settings Info");
        }
    }
    void save(Bundle out){
        out.putString("settings.page",page.name());
        // The modal that should be open: one that is open, else one restored and not opened yet.
        if(ui.modal==null&&restoredModal!=null){out.putString("settings.modal",restoredModal);out.putInt("settings.modal.scroll",restoredModalScroll);}
        else ui.saveModal(out,"settings.");
        // A position still waiting for its page to be laid out is saved as it was restored. The hidden page's own offset is
        // zero until then, so a further recreation must not overwrite the waiting position with it.
        for(var e:screens.entrySet()){final Integer waiting=restoredScroll.get(e.getKey());out.putInt("settings.scroll."+e.getKey().name(),waiting!=null?waiting:e.getValue().getScrollY());}
    }
    void restore(Bundle state){if(state==null)return;for(var e:screens.entrySet()){int position=state.getInt("settings.scroll."+e.getKey().name());if(position>0)restoredScroll.put(e.getKey(),position);}try{show(Page.valueOf(state.getString("settings.page","HOME")));}catch(IllegalArgumentException ignored){show(Page.HOME);}
        final String modal=state.getString("settings.modal");restoredModal=modal;restoredModalScroll=state.getInt("settings.modal.scroll");if(modal==null)return;
        // The modal opens once the root is attached. From then on the open dialog is the state.
        root.post(()->{if(activity.isFinishing()||activity.isDestroyed())return;restoredModal=null;switch(modal){case "language"->language();case "menu"->menu();case "tor","js","safe"->info(modal);default->{}}ui.restoreModalScroll(restoredModalScroll);});}
    void close(){ui.dismiss();}
}
