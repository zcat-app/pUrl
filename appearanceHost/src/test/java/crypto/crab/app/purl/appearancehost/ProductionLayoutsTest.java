package crypto.crab.app.purl.appearancehost;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;
import static org.junit.Assert.*;

/** Actual production resources with synthetic text only. This does not execute feature controllers. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=36)
public class ProductionLayoutsTest {
 private static final int[] THEMES={R.style.Theme_PUrl_Clear_Light,R.style.Theme_PUrl_Clear_Dark,
  R.style.Theme_PUrl_Zorro_Light,R.style.Theme_PUrl_Zorro_Dark};
 private static final String[] NAMES={"clear-light","clear-dark","zorro-parchment","zorro-midnight"};
 @Test public void everyProductionLayoutInflatesInEverySkinAndMode() throws Exception {
  RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-port-notnight-xhdpi");
  int count=0;
  for(int i=0;i<THEMES.length;i++)for(Field field:R.layout.class.getFields()) {
   if(!java.lang.reflect.Modifier.isStatic(field.getModifiers()))continue;
   // App resource names are distinct from dependency layouts. Check exactly the production list.
   if(!PRODUCTION.contains(field.getName())&&!field.getName().startsWith("e_")&&!field.getName().startsWith("b_"))continue;
   var view=inflate(field.getInt(null),i); measure(view,822,1782);
   assertTrue(field.getName(),view.getMeasuredWidth()>0);count++;
  }
  assertTrue(count>=PRODUCTION.size()*4);
 }
 /** Screens rendered per skin/mode. The base name is Clear; Zorro resolves e_&lt;name&gt; exactly like AppearanceActivity. */
 private static final String[] SCREENS=System.getProperty("purl.render.screens","visit_activity,address_book_activity,address_book_detail_activity,about_activity,guide_activity,sharing_servers_activity,private_library_activity,i2p_names_activity,i2p_visit_activity,bookmark_transfer_activity,webview_activity,address_book_dialog_remove,webview_save_dialog,webview_info_dialog,webview_console_dialog,route_sheet,info_layout").split(",");
 @Test public void actualScreensAcrossSkinsModesLocalesTextScalesAndWidths() throws Exception {
  var output=new File(System.getProperty("purl.render.output"));assertTrue(output.isDirectory()||output.mkdirs());
  // Complete comparable matrix: every locale x every skin/mode x phone, 200% text, genuine short 320x480 compact at 200%, wide landscape.
  String[] profiles={"phone","font200","compact320x480-font200","tablet"};
  int[][] sizes={{411,0},{411,0},{320,480},{900,600}};
  int tall=Integer.getInteger("purl.render.height",891);
  int count=0;
  for(String locale:new String[]{"en","cs","es","ru"})for(int profile=0;profile<4;profile++) {
   int w=sizes[profile][0],h=profile<2?tall:sizes[profile][1];
   for(int i=0;i<THEMES.length;i++)for(String screen:SCREENS) {
    RuntimeEnvironment.setQualifiers(locale+"-w"+w+"dp-h"+h+"dp-"+(profile==3?"land":"port")+(i%2==1?"-night":"-notnight")+"-xhdpi");
    RuntimeEnvironment.setFontScale(profile==0||profile==3?1:2);
    currentProfile=profile;
    int layout=resolve(screen,i>=2);
    var view=inflate(layout,i);
    fixture(screen,view,i>=2);
    measure(view,w*2,h*2);
    var bitmap=Bitmap.createBitmap(w*2,h*2,Bitmap.Config.ARGB_8888);
    var canvas=new Canvas(bitmap);
    canvas.drawColor(color(new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),THEMES[i]),R.attr.purlBackground));
    view.draw(canvas);
    try(var out=new FileOutputStream(new File(output,NAMES[i]+"-"+locale+"-"+profiles[profile]+"-"+screen+".png"))) {
     assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));
    }finally{bitmap.recycle();}
    count++;
   }
  }
  assertEquals(4*4*4*SCREENS.length,count);
 }
 private static int currentProfile;
 private int resolve(String screen,boolean zorro) {
  Context c=ApplicationProvider.getApplicationContext();
  int e=zorro?c.getResources().getIdentifier("e_"+screen,"layout",c.getPackageName()):0;
  return e!=0?e:c.getResources().getIdentifier(screen,"layout",c.getPackageName());
 }
 /** Synthetic, labelled test content only: it exercises real production rows and never ships. */
 private void fixture(String screen,View root,boolean zorro) {
  // Core editor/home/settings states render through the REAL activities in ActualCoreScreensHostTest. This fixture only
  // binds clearly synthetic text into other production layouts; no sample content ships and no controller runs.
  if(screen.equals("address_book_activity")) {
   var list=(androidx.recyclerview.widget.RecyclerView)root.findViewById(R.id.address_list);
   list.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(root.getContext()));
   String[][] data={{"Synthetic page","Synthetic description","https://example.invalid/a","Privacy"},{"Synthetic onion","","https://example.invalid/b.onion/","News"}};
   list.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>(){
    @Override public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(android.view.ViewGroup p,int t){return new androidx.recyclerview.widget.RecyclerView.ViewHolder(android.view.LayoutInflater.from(p.getContext()).inflate(zorro?R.layout.e_address_book_item:R.layout.address_book_item,p,false)){};}
    @Override public void onBindViewHolder(androidx.recyclerview.widget.RecyclerView.ViewHolder h,int i){var v=h.itemView;text(v,R.id.address_group_header,v.getResources().getString(R.string.saved_group_header,data[i][3],1));show(v,R.id.address_group_header);text(v,R.id.address_name,data[i][0]);text(v,R.id.address_description,data[i][1]);text(v,R.id.address_url,data[i][2]);text(v,R.id.address_topic,data[i][3]);text(v,R.id.address_destination,"Web");text(v,R.id.address_timestamp,"14.10.26 21:07");}
    @Override public int getItemCount(){return data.length;}});
   var topics=(androidx.recyclerview.widget.RecyclerView)root.findViewById(R.id.topic_list);
   topics.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(root.getContext(),androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL,false));
   String[] names={"All","News","Privacy"};
   topics.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>(){
    @Override public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(android.view.ViewGroup p,int t){return new androidx.recyclerview.widget.RecyclerView.ViewHolder(android.view.LayoutInflater.from(p.getContext()).inflate(zorro?R.layout.e_address_book_topic_item:R.layout.address_book_topic_item,p,false)){};}
    @Override public void onBindViewHolder(androidx.recyclerview.widget.RecyclerView.ViewHolder h,int i){var chip=(com.google.android.material.chip.Chip)h.itemView.findViewById(R.id.topic);chip.setText(names[i]);chip.setChecked(i==0);}
    @Override public int getItemCount(){return names.length;}});
  }
  if(screen.equals("webview_activity")) {
   // Show the panels a loaded viewer can reveal so their composition is inspected (synthetic strings only).
   for(int id:new int[]{R.id.advanced_layout,R.id.viewer_route_reason,R.id.tor_javascript_panel,R.id.native_forms_notice,R.id.archive_panel,R.id.archive_recovery_panel,R.id.tor_connection_panel,R.id.request_body_inspection_notice,R.id.redirect_cookie_notice}) root.findViewById(id).setVisibility(View.VISIBLE);
   text(root,R.id.web_url,"https://example.invalid/synthetic-page?x=1");
   // Synthetic identifiers/URLs only. Every consent, route, privacy and warning body below is the REAL localized production resource.
   var r=root.getResources();
   text(root,R.id.viewer_route_summary,r.getString(R.string.viewer_tor_ready));text(root,R.id.viewer_page_summary,r.getString(R.string.viewer_page_loaded));
   text(root,R.id.viewer_route_reason,r.getString(R.string.viewer_route_timeout));text(root,R.id.viewer_vpn_compact,r.getString(R.string.viewer_vpn_none));
   text(root,R.id.viewer_route_details,r.getString(R.string.viewer_tor_details));text(root,R.id.viewer_vpn_details,r.getString(R.string.viewer_vpn_none));
   text(root,R.id.tor_javascript_notice,r.getString(R.string.tor_javascript_warning_title)+"\n"+r.getString(R.string.tor_javascript_warning));
   text(root,R.id.native_forms_status,r.getString(R.string.native_forms_warning_title)+"\n"+r.getString(R.string.native_forms_warning));
   text(root,R.id.tor_connection_message,r.getString(R.string.viewer_tor_blocked));
   text(root,R.id.request_type,"GET");text(root,R.id.request_url,"https://example.invalid/synthetic");text(root,R.id.request_proxy,"SOCKS 127.0.0.1:0");text(root,R.id.request_user_agent,"Synthetic user agent");
   text(root,R.id.response_code,"200");text(root,R.id.response_date,"Thu, 22 Oct 2026 00:00:00 GMT");text(root,R.id.response_type,"text/html");text(root,R.id.response_content_length,"1024");
   text(root,R.id.archive_recovery_status,r.getString(R.string.archive_links_none_loaded));text(root,R.id.status,r.getString(R.string.viewer_page_loading));
   text(root,R.id.request_counter_value,"37");
   if(currentProfile!=0) root.findViewById(R.id.viewer_network_details).setVisibility(View.VISIBLE);
   var info=(TextView)root.findViewById(R.id.redirect_cookie_notice).findViewById(R.id.info_view);info.setText(root.getResources().getString(R.string.redirect_cookies_blocked));
   root.findViewById(R.id.i2p_debugger_unavailable).setVisibility(View.VISIBLE);root.findViewById(R.id.tor_retry).setVisibility(View.VISIBLE);
  }
  if(screen.equals("i2p_visit_activity")) {text(root,R.id.i2p_visit_destination,"example.i2p (synthetic)");text(root,R.id.i2p_visit_notice,root.getResources().getString(R.string.i2p_visit_cancelled_owner));root.findViewById(R.id.i2p_visit_progress).setVisibility(View.VISIBLE);}
  if(screen.equals("sharing_servers_activity")){text(root,R.id.sharing_official_addresses,"synthetic.invalid:443");text(root,R.id.sharing_effective,"Synthetic effective servers");text(root,R.id.sharing_status,"Synthetic status");}
  if(screen.equals("i2p_names_activity")){text(root,R.id.i2p_names_status,"Synthetic naming status");}
  if(screen.equals("bookmark_transfer_activity")){text(root,R.id.transfer_info,"Synthetic transfer information");}
 }
 private static void text(View root,int id,String value){var v=root.findViewById(id);if(v instanceof TextView t)t.setText(value);}

 /**
  * Named, mutually consistent presentation states of the production viewer/I2P/names layouts and the real skin dialogs.
  * Identifiers, URLs, counts and mappings are synthetic; every warning/consent/notice body is the REAL localized resource.
  * No controller, native route, WebView content or network runs here: this checks composition only.
  */
 private static final String[] BOUND_STATES={"viewer@tor-ready","viewer@tor-connecting","viewer@tor-blocked","viewer@direct-loaded","viewer@details-open","viewer@inspect-open","viewer@js-choice","viewer@archive-snapshot",
  "i2p@connecting","i2p@limit","i2p@ready","names@confirm-add","names@confirm-replace","names@confirm-delete","dialog@onion","dialog@archive-online","dialog@debug-prompt","dialog@save","dialog@console"};
 @Test public void boundViewerI2pNamesAndDecisionDialogStates() throws Exception {
  var output=new File(System.getProperty("purl.render.output")+"-bound");assertTrue(output.isDirectory()||output.mkdirs());
  String[] profiles={"phone","font200","compact320x480-font200","tablet"};int[][] sizes={{411,891},{411,891},{320,480},{900,600}};
  int count=0;
  for(String locale:new String[]{"en","cs","es","ru"})for(int profile=0;profile<4;profile++){
   int w=sizes[profile][0],h=sizes[profile][1];
   for(int i=0;i<THEMES.length;i++)for(String state:BOUND_STATES){
    RuntimeEnvironment.setQualifiers(locale+"-w"+w+"dp-h"+h+"dp-"+(profile==3?"land":"port")+(i%2==1?"-night":"-notnight")+"-xhdpi");
    RuntimeEnvironment.setFontScale(profile==0||profile==3?1:2);
    boolean zorro=i>=2;
    final var controller=org.robolectric.Robolectric.buildActivity(RenderActivity.class);final var activity=controller.get();activity.setTheme(THEMES[i]);controller.create();
    View view;
    try{
     if(state.startsWith("dialog@")) view=dialogView(activity,state.substring(7),w);
     else {
      String base=state.startsWith("viewer")?"webview_activity":state.startsWith("i2p")?"i2p_visit_activity":"i2p_names_activity";
      int id=resolve(base,zorro);view=activity.getLayoutInflater().inflate(id,null,false);
      bind(state,view,profile);
     }
     var bitmap=Bitmap.createBitmap(w*2,h*2,Bitmap.Config.ARGB_8888);var canvas=new Canvas(bitmap);
     canvas.drawColor(color(new ContextThemeWrapper(ApplicationProvider.getApplicationContext(),THEMES[i]),R.attr.purlBackground));
     if(state.startsWith("dialog@")){ // Dialogs wrap their content and sit centred with a side margin, like the real window.
      view.measure(View.MeasureSpec.makeMeasureSpec(w*2-96,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h*2,View.MeasureSpec.AT_MOST));
      view.layout(0,0,view.getMeasuredWidth(),view.getMeasuredHeight());canvas.translate(48,Math.max(0,(h*2-view.getMeasuredHeight())/2f));
     } else measure(view,w*2,h*2);
     view.draw(canvas);
     try(var out=new FileOutputStream(new File(output,NAMES[i]+"-"+locale+"-"+profiles[profile]+"-"+state.replace('@','-')+".png"))){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}finally{bitmap.recycle();}
     count++;
    } finally { controller.destroy(); }
   }
  }
  assertEquals(4*4*4*BOUND_STATES.length,count);
 }
 // Viewport/geometry coverage moved to app's ActualViewerSceneHostTest, which drives the production ViewerPresentation
 // (the round-4 resource-only geometry test assumed the old guideline layout and bypassed the presenter).
 private static void gone(View root,int... ids){for(int id:ids){var v=root.findViewById(id);if(v!=null)v.setVisibility(View.GONE);}}
 private static void show(View root,int... ids){for(int id:ids){var v=root.findViewById(id);if(v!=null)v.setVisibility(View.VISIBLE);}}
 private void bind(String state,View root,int profile){
  var r=root.getResources();
  if(state.startsWith("viewer@")){
   gone(root,R.id.tor_privacy_notice,R.id.tor_connection_panel,R.id.tor_javascript_panel,R.id.redirect_cookie_notice,R.id.request_body_failure_notice,R.id.native_forms_notice,R.id.request_body_inspection_notice,R.id.archive_panel,R.id.viewer_route_reason,R.id.viewer_details_sheet,R.id.advanced_layout,R.id.viewer_network_details,R.id.tor_retry,R.id.tor_load_page,R.id.viewer_cancel_loading,R.id.open_archive,R.id.archive_recovery_panel);
   text(root,R.id.web_url,"https://example.invalid/synthetic-page?x=1");text(root,R.id.request_counter_value,"37");
   text(root,R.id.activity_web_view_loading,"Synthetic page area (resource fixture: WebView content is not rendered)");
   text(root,R.id.viewer_vpn_compact,r.getString(R.string.viewer_vpn_none));text(root,R.id.viewer_vpn_details,r.getString(R.string.viewer_vpn_none));
   text(root,R.id.viewer_route_details,r.getString(R.string.viewer_tor_details));
   text(root,R.id.viewer_scripts_pill,r.getString(R.string.viewer_scripts_off));
   text(root,R.id.status,r.getString(R.string.viewer_page_loaded));
   boolean tor=!state.equals("viewer@direct-loaded")&&!state.equals("viewer@archive-snapshot");
   text(root,R.id.viewer_route_summary,r.getString(state.equals("viewer@tor-connecting")?R.string.viewer_tor_connecting:state.equals("viewer@tor-blocked")?R.string.viewer_tor_blocked:tor?R.string.viewer_tor_ready:R.string.viewer_route_direct));
   text(root,R.id.viewer_page_summary,r.getString(state.equals("viewer@tor-ready")||state.equals("viewer@direct-loaded")||state.equals("viewer@details-open")||state.equals("viewer@inspect-open")?R.string.viewer_page_loaded:R.string.viewer_page_not_loaded));
   if(tor){show(root,R.id.tor_privacy_notice);gone(root,R.id.viewer_direct_checks);}
   switch(state){
    case "viewer@tor-ready"->{show(root,R.id.native_forms_notice);text(root,R.id.native_forms_status,r.getString(R.string.native_forms_blocked));root.findViewById(R.id.activity_web_view_loading).setVisibility(View.VISIBLE);}
    case "viewer@tor-connecting"->{show(root,R.id.tor_connection_panel,R.id.tor_connection_message,R.id.viewer_cancel_loading);text(root,R.id.tor_connection_message,r.getString(R.string.tor_connecting_blocked));gone(root,R.id.viewer_scripts_pill);}
    case "viewer@tor-blocked"->{show(root,R.id.tor_connection_panel,R.id.tor_connection_message,R.id.tor_retry,R.id.viewer_route_reason);text(root,R.id.tor_connection_message,r.getString(R.string.tor_timeout));text(root,R.id.viewer_route_reason,r.getString(R.string.viewer_route_timeout));}
    case "viewer@direct-loaded"->{show(root,R.id.native_forms_notice);text(root,R.id.native_forms_status,r.getString(R.string.native_forms_blocked));}
    case "viewer@details-open"->{show(root,R.id.viewer_details_sheet,R.id.viewer_network_details);text(root,R.id.viewer_details_title,r.getString(R.string.viewer_network_details));}
    case "viewer@inspect-open"->{show(root,R.id.viewer_details_sheet,R.id.advanced_layout);text(root,R.id.viewer_details_title,r.getString(R.string.viewer_inspect));
      text(root,R.id.request_type,"GET");text(root,R.id.request_url,"https://example.invalid/synthetic");text(root,R.id.request_proxy,"SOCKS 127.0.0.1:0 (synthetic)");text(root,R.id.request_user_agent,"Synthetic user agent");
      text(root,R.id.response_code,"200");text(root,R.id.response_date,"Thu, 22 Oct 2026 00:00:00 GMT");text(root,R.id.response_type,"text/html; charset=UTF-8");text(root,R.id.response_content_length,"1024");
      text(root,R.id.debug_paused,"GET https://example.invalid/synthetic (synthetic paused request)");show(root,R.id.debug_paused);}
    case "viewer@js-choice"->{show(root,R.id.tor_javascript_panel);text(root,R.id.tor_javascript_notice,r.getString(R.string.tor_javascript_warning_title)+"\n"+r.getString(R.string.tor_javascript_warning));}
    case "viewer@archive-snapshot"->{show(root,R.id.archive_panel,R.id.archive_source_category);text(root,R.id.archive_source_category,r.getString(R.string.destination_offline_snapshot));
      gone(root,R.id.viewer_network_panel,R.id.viewer_online_actions,R.id.advanced,R.id.viewer_network_details_toggle);text(root,R.id.web_url,"synthetic-snapshot.mht");}
    default->{}
   }
  }
  if(state.startsWith("i2p@")){
   text(root,R.id.i2p_visit_destination,"synthetic.i2p (synthetic)");
   boolean ready=state.equals("i2p@ready");
   root.findViewById(R.id.i2p_visit_progress).setVisibility(ready?View.GONE:View.VISIBLE);
   text(root,R.id.i2p_visit_elapsed,r.getString(R.string.i2p_visit_elapsed,95,205));
   if(state.equals("i2p@limit")){show(root,R.id.i2p_visit_limit_panel);text(root,R.id.i2p_visit_notice,r.getString(R.string.i2p_visit_five_minutes));}
   root.findViewById(R.id.i2p_visit_start).setEnabled(false);root.findViewById(R.id.i2p_visit_cancel).setEnabled(!ready);root.findViewById(R.id.i2p_visit_load).setEnabled(ready);root.findViewById(R.id.i2p_visit_stop).setEnabled(true);root.findViewById(R.id.i2p_visit_check_stop).setEnabled(false);
  }
  if(state.startsWith("names@")){
   String mapping="synthetic.i2p -> synthetic-destination (synthetic)";
   text(root,R.id.i2p_names_status,"Synthetic naming status");show(root,R.id.i2p_names_confirmation,R.id.i2p_names_confirm,R.id.i2p_names_cancel);
   boolean add=state.endsWith("add"),replace=state.endsWith("replace");
   String replacement="synthetic.i2p -> synthetic-replacement-destination (synthetic)";
   text(root,R.id.i2p_names_confirmation,r.getString(R.string.i2p_names_confirmation,r.getString(add?R.string.i2p_names_add:replace?R.string.i2p_names_replace:R.string.i2p_names_delete),add?"(none)":mapping,add?mapping:replace?replacement:"(deleted)"));
  }
 }
 /**
  * Real AlertDialog / skin dialog layouts with the real localized bodies; same builder arguments as the production Activities.
  * The Tor/I2P JavaScript and native-forms consent dialogs are deliberately NOT here: their production bodies come from
  * ViewerPresentation (app module), which this resource-only module cannot reach, and a mirrored builder contradicted production
  * (round 6 G3). Their production-builder renders are app's ActualConsentDialogsHostTest (actual-consent-renders).
  */
 private View dialogView(androidx.appcompat.app.AppCompatActivity a,String name,int widthDp){
  androidx.appcompat.app.AlertDialog d=null;
  switch(name){
   case "onion"->d=new androidx.appcompat.app.AlertDialog.Builder(a).setTitle(R.string.onion_route_confirmation_title)
     .setMessage(a.getString(R.string.onion_route_confirmation_message,"http://synthetic.onion/")+"\n\n"+a.getString(R.string.tor_network_privacy_limits))
     .setPositiveButton(R.string.onion_route_open,null).setNegativeButton(android.R.string.cancel,null).create();
   case "archive-online"->d=new androidx.appcompat.app.AlertDialog.Builder(a).setTitle(R.string.archive_online_question)
     .setMessage(a.getString(R.string.archive_online_confirmation,"https://example.invalid/synthetic",a.getString(R.string.archive_route_tor)))
     .setPositiveButton(R.string.archive_open_online,null).setNegativeButton(android.R.string.cancel,null).create();
   case "debug-prompt"->d=new androidx.appcompat.app.AlertDialog.Builder(a).setTitle(R.string.debug_prompt_title).setMessage(a.getString(R.string.debug_prompt_message,"GET https://example.invalid/synthetic"))
     .setPositiveButton(R.string.debug_prompt_keep,null).setNegativeButton(R.string.debug_prompt_drop,null).setNeutralButton(R.string.debug_prompt_run,null).create();
   default->{}
  }
  if(d!=null){d.show();return d.getWindow().getDecorView();}
  // Save/info/console are plain skin dialog layouts hosted exactly like the production Dialog (transparent window, panel in the layout).
  int layout=resolve(name.equals("save")?"webview_save_dialog":"webview_console_dialog",a.getTheme()!=null&&isZorro(a));
  var content=a.getLayoutInflater().inflate(layout,null,false);
  if(name.equals("console")){
   var list=(androidx.recyclerview.widget.RecyclerView)content.findViewById(R.id.dialog_console_log);
   list.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(a));
   String[] lines={"ERROR synthetic console message one","WARNING synthetic console message two"};
   list.setAdapter(new androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>(){
    @Override public androidx.recyclerview.widget.RecyclerView.ViewHolder onCreateViewHolder(android.view.ViewGroup p,int t){return new androidx.recyclerview.widget.RecyclerView.ViewHolder(android.view.LayoutInflater.from(p.getContext()).inflate(resolve("webview_console_item",isZorro(a)),p,false)){};}
    @Override public void onBindViewHolder(androidx.recyclerview.widget.RecyclerView.ViewHolder h,int i){text(h.itemView,R.id.message,lines[i]);}
    @Override public int getItemCount(){return lines.length;}});
  }
  return content;
 }
 private static boolean isZorro(android.content.Context c){var out=new android.util.TypedValue();return c.getTheme().resolveAttribute(R.attr.purlHeading,out,true)&&c.getResources().getResourceEntryName(out.resourceId).contains("Zorro");}
 @Test public void themeContrastAndChromeRoles() {
  Context application=ApplicationProvider.getApplicationContext();
  for(int theme:THEMES) {
   var context=new ContextThemeWrapper(application,theme);
   assertTrue(contrast(color(context,R.attr.purlText),color(context,R.attr.purlBackground))>=7);
   assertTrue(contrast(color(context,R.attr.purlText),color(context,R.attr.purlSurface))>=7);
   assertTrue(contrast(color(context,R.attr.purlOnPrimary),color(context,R.attr.purlPrimary))>=4.5);
   assertTrue(contrast(color(context,R.attr.purlDanger),color(context,R.attr.purlSurface))>=4.5);
   assertTrue(contrast(color(context,R.attr.purlLink),color(context,R.attr.purlSurface))>=4.5);
   assertNotEquals(color(context,R.attr.purlBrand),color(context,R.attr.purlDanger));
  }
 }
 private View inflate(int layout,int theme) {
  Context app=ApplicationProvider.getApplicationContext();
  final var controller = org.robolectric.Robolectric.buildActivity(RenderActivity.class);
  final var activity = controller.get();
  activity.setTheme(THEMES[theme]);
  controller.create();
  final var result = activity.getLayoutInflater().inflate(layout, null, false);
  controller.destroy();
  return result;
 }
 public static class RenderActivity extends androidx.appcompat.app.AppCompatActivity { }
 private static int color(Context c,int id){var a=c.obtainStyledAttributes(new int[]{id});try{return a.getColor(0,0);}finally{a.recycle();}}
 private static double luminance(int c){double v=0;double[] weights={0.2126,0.7152,0.0722};for(int i=0;i<3;i++){double x=((c>>(16-i*8))&255)/255.;v+=weights[i]*(x<=0.04045?x/12.92:Math.pow((x+.055)/1.055,2.4));}return v;}
 private static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
 private static void measure(View v,int w,int h){v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);}
 private static final Set<String> PRODUCTION=Set.of(
"about_activity",
"address_book_activity",
"address_book_detail_activity",
"address_book_dialog_remove",
"address_book_item",
"address_book_topic_item",
"bookmark_transfer_activity",
"guide_activity",
"guide_adjust",
"guide_dictionary",
"guide_trigger",
"i2p_names_activity",
"i2p_visit_activity",
"info_layout",
"main_activity",
"parameter_layout","route_sheet",
"private_library_activity",
"purl_activity",
"settings_activity",
"sharing_servers_activity",
"visit_activity",
"webview_activity",
"webview_console_dialog",
"webview_console_item",
"webview_info_dialog",
"webview_save_dialog");
}
