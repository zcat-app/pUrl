package crypto.crab.app.purl.ui.addressbook;

import android.app.Application;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.*;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.*;
import java.time.Duration;
import static org.junit.Assert.*;

/** Actual Activities/resources using synthetic detached reads, never private data or network.
 * Transfer states requiring Realm are labelled fixtures: they prove presentation, not transaction success. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ApprovedSavedHostTest {
    static int source;
    static UrlRecord record(String url,String name,String topic,long timestamp){var r=new UrlRecord();r.url=url;r.name=name;r.topic=topic;r.description="Synthetic description";r.timestamp=timestamp;return r;}
    static List<UrlRecord> data(){return new ArrayList<>(List.of(record("https://example.invalid/guide?ref=mail","Dokumentace","Čtení",1700000000000L),record("http://demo.i2p/","Komunita I2P","Čtení",1700100000000L),record("https://example.invalid/","Example",null,1700200000000L)));}
    public static class Saved extends AddressBookActivity {
        @Override List<String> readTopics(){return source==1?new ArrayList<>():new ArrayList<>(Arrays.asList(null,"Čtení"));}
        @Override List<UrlRecord> readRecords(Set<String> topics){if(source==2)return super.readRecords(topics);var records=source==1?new ArrayList<UrlRecord>():data();records.removeIf(r->!topics.contains(r.topic));return records;}
    }
    public static class Editor extends AddressBookDetailActivity {
        @Override UrlRecord readRecord(String url){return data().get(0);}
        @Override List<String> readTopics(){return new ArrayList<>(List.of("Čtení","Práce"));}
    }
    private static void config(String language,Appearance.Skin skin,Appearance.Mode mode,int scale,int width,int height){
        var app=ApplicationProvider.<Application>getApplicationContext();SharedPreferencesUtils.setAppLanguage(app,language);SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(mode));RuntimeEnvironment.setQualifiers(language+"-w"+width+"dp-h"+height+"dp-"+(width>height?"land":"port")+"-notnight-xhdpi");RuntimeEnvironment.setFontScale(scale);
    }
    private static View root(AppearanceActivity activity){return ((ViewGroup)activity.findViewById(android.R.id.content)).getChildAt(0);}
    private static void layout(View v,int width,int height){float d=v.getResources().getDisplayMetrics().density;for(int i=0;i<4;i++){v.measure(View.MeasureSpec.makeMeasureSpec(Math.round(width*d),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.round(height*d),View.MeasureSpec.EXACTLY));v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight());ShadowLooper.idleMainLooper(20,java.util.concurrent.TimeUnit.MILLISECONDS);}}
    private static void image(View view,String name,int width,int height)throws Exception{
        layout(view,width,height);File dir=new File("build/approved-saved-renders");assertTrue(dir.isDirectory()||dir.mkdirs());var bitmap=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);var canvas=new Canvas(bitmap);canvas.drawColor(AppearanceResources.color(view.getContext(),R.attr.purlBackground));view.draw(canvas);try(var out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}finally{bitmap.recycle();}
    }
    private static void dialog(String name,int width,int height)throws Exception{Dialog d=ShadowDialog.getLatestDialog();assertNotNull(d);assertTrue(d.isShowing());image(d.getWindow().getDecorView(),name,width,height);}
    private static void topicsOnList(AppearanceActivity activity, String name) throws Exception {
        Dialog dialog = ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
        var window = dialog.getWindow();
        var placement = window.getAttributes();
        View popup = window.getDecorView();
        assertTrue(placement.width > 0 && placement.height > 0);
        popup.measure(View.MeasureSpec.makeMeasureSpec(placement.width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(placement.height, View.MeasureSpec.EXACTLY));
        popup.layout(0, 0, placement.width, placement.height);
        ShadowLooper.idleMainLooper(250, java.util.concurrent.TimeUnit.MILLISECONDS);
        ViewGroup content = dialog.findViewById(android.R.id.content);
        var scroll = (android.widget.ScrollView) content.getChildAt(0);
        var choices = (ViewGroup) scroll.getChildAt(0);
        assertEquals(3, choices.getChildCount());
        for (int i = 0; i < choices.getChildCount(); i++) {
            var checkbox = (android.widget.CheckBox) choices.getChildAt(i);
            assertTrue("All topics are selected when opened", checkbox.isChecked());
            checkbox.jumpDrawablesToCurrentState();
        }
        int surface = activity.getColor(activity.presentation().skin() == Appearance.Skin.ZORRO
                ? R.color.e_surface : R.color.b_surface);
        assertEquals("Topics surface fills the popup window", surface, backgroundFill(popup));

        View screen = root(activity);
        var frame = new android.graphics.Rect();
        activity.findViewById(R.id.saved_topics).getWindowVisibleDisplayFrame(frame);
        if (frame.isEmpty()) frame.set(0, 0, screen.getWidth(), screen.getHeight());
        boolean centered = placement.gravity == android.view.Gravity.CENTER;
        int left = frame.left + (centered ? (frame.width() - placement.width) / 2 : placement.x);
        int top = frame.top + (centered ? (frame.height() - placement.height) / 2 : placement.y);
        var bitmap = Bitmap.createBitmap(screen.getWidth(), screen.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            var canvas = new Canvas(bitmap);
            screen.draw(canvas);
            if ((placement.flags & android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) {
                canvas.drawColor(android.graphics.Color.argb(Math.round(255 * placement.dimAmount), 0, 0, 0));
            }
            canvas.translate(left, top);
            popup.draw(canvas);
            try (var out = new FileOutputStream(new File("build/approved-saved-renders", name + ".png"))) {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        } finally {
            bitmap.recycle();
        }
    }

    private static int backgroundFill(View owner) {
        var background = owner.getBackground();
        assertNotNull(background);
        var original = new android.graphics.Rect(background.getBounds());
        var bitmap = Bitmap.createBitmap(owner.getWidth(), owner.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            background.setBounds(0, 0, owner.getWidth(), owner.getHeight());
            background.draw(new Canvas(bitmap));
            return bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 2);
        } finally {
            background.setBounds(original);
            bitmap.recycle();
        }
    }
    @Test public void listAndEditorActualResourceMatrix()throws Exception{
        for(String lang:List.of("en","cs","es","ru"))for(var skin:Appearance.Skin.values())for(var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))for(int scale:new int[]{1,2}){
            config(lang,skin,mode,scale,411,891);String key=skin.name().toLowerCase()+"-"+mode.name().toLowerCase()+"-"+lang+"-"+scale;source=0;
            var c=Robolectric.buildActivity(Saved.class).setup();try{image(root(c.get()),key+"-list",411,891);
                if (skin == Appearance.Skin.CLEAR) {
                    View trigger = c.get().findViewById(R.id.saved_topics);
                    var tint = trigger.getBackgroundTintList();
                    assertNotNull("Closed Topics has a solid fill", tint);
                    assertEquals("Closed Topics uses the popup surface color",
                            c.get().getColor(R.color.b_surface),
                            tint.getColorForState(trigger.getDrawableState(), tint.getDefaultColor()));
                }
                var topic=c.get().findViewById(R.id.address_topic);var timestamp=c.get().findViewById(R.id.address_timestamp);var tr=new android.graphics.Rect();var dr=new android.graphics.Rect();topic.getGlobalVisibleRect(tr);timestamp.getGlobalVisibleRect(dr);assertFalse("Topic and time must not overlap",android.graphics.Rect.intersects(tr,dr));
                c.get().findViewById(R.id.saved_overflow).performClick();dialog(key+"-menu",411,760);ShadowDialog.getLatestDialog().findViewById(R.string.saved_ui_sort).performClick();dialog(key+"-sort",411,760);ShadowDialog.getLatestDialog().dismiss();c.get().findViewById(R.id.saved_topics).performClick();topicsOnList(c.get(),key+"-topics");ShadowDialog.getLatestDialog().dismiss();}finally{c.pause().stop().destroy();}
            Intent intent=new Intent(ApplicationProvider.getApplicationContext(),Editor.class).putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL,"https://example.invalid/guide?ref=mail").putExtra(AddressBookDetailActivity.EDIT_EXISTING,true);
            var e=Robolectric.buildActivity(Editor.class,intent).setup();try{image(root(e.get()),key+"-edit",411,891);var nameNode=e.get().findViewById(R.id.add_name).createAccessibilityNodeInfo();assertEquals(e.get().getString(R.string.ux_saved_name_required),nameNode.getHintText().toString());assertTrue(nameNode.getText().toString().contains("Dokumentace"));assertTrue(e.get().findViewById(R.id.remove_address).isShown());e.get().findViewById(R.id.saved_details).performClick();assertEquals(View.GONE,e.get().findViewById(R.id.saved_optional).getVisibility());var state=new Bundle();e.saveInstanceState(state);assertFalse(state.getBoolean("bookmark.detailsExpanded"));e.get().findViewById(R.id.remove_address).performClick();dialog(key+"-delete",379,650);ShadowDialog.getLatestDialog().dismiss();}finally{e.pause().stop().destroy();}
        }
    }
    @Test public void stateAndSortControlsPreserveData()throws Exception{
        config("cs",Appearance.Skin.CLEAR,Appearance.Mode.LIGHT,1,411,891);source=0;var c=Robolectric.buildActivity(Saved.class).setup();try{
            c.get().findViewById(R.id.saved_overflow).performClick();Dialog menu=ShadowDialog.getLatestDialog();menu.findViewById(R.string.saved_ui_sort).performClick();var sort=ShadowDialog.getLatestDialog();sort.findViewById(R.string.saved_ui_sort_new).performClick();var state=new Bundle();c.saveInstanceState(state);assertEquals(3,state.getInt("saved.sort"));
            var list=data();var originalUrls=list.stream().map(r->r.url).collect(java.util.stream.Collectors.toSet());var adapter=new AddressRecycleAdapter(c.get(),list,v->{});adapter.sortBy(3);assertEquals(1700200000000L,list.get(0).timestamp);adapter.sortBy(4);assertEquals(1700000000000L,list.get(0).timestamp);assertEquals(originalUrls,list.stream().map(r->r.url).collect(java.util.stream.Collectors.toSet()));
        }finally{c.pause().stop().destroy();}
        for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2})for(int kind:new int[]{1,2,3}){
            config("cs",skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,411,891);source=kind==3?0:kind;var v=Robolectric.buildActivity(Saved.class).setup();try{if(kind==3)((EditText)v.get().findViewById(R.id.address_search)).setText("no-match");image(root(v.get()),skin.name().toLowerCase()+"-cs-"+scale+"-state"+kind,411,891);}finally{v.pause().stop().destroy();}
        }
    }
    private static BookmarkTransferCoordinator.Session fixture(BookmarkTransferActivity a,BookmarkTransferCoordinator.State state)throws Exception{
        var coordinator=BookmarkTransferCoordinator.get(a);var f=BookmarkTransferCoordinator.class.getDeclaredField("current");f.setAccessible(true);var s=(BookmarkTransferCoordinator.Session)f.get(coordinator);s.state=state;s.failure=BookmarkTransferCoordinator.Failure.NONE;s.started=System.nanoTime();return s;
    }
    private static void render(BookmarkTransferActivity a)throws Exception{var m=BookmarkTransferActivity.class.getDeclaredMethod("render");m.setAccessible(true);m.invoke(a);}
    @Test public void transferActualResourceMatrix()throws Exception{
        for(String lang:List.of("en","cs","es","ru"))for(var skin:Appearance.Skin.values())for(var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))for(int scale:new int[]{1,2}){
            config(lang,skin,mode,scale,411,891);String key=skin.name().toLowerCase()+"-"+mode.name().toLowerCase()+"-"+lang+"-"+scale;var c=Robolectric.buildActivity(BookmarkTransferActivity.class).setup();try{
                var a=c.get();image(root(a),key+"-transfer",411,891);
                var session=fixture(a,BookmarkTransferCoordinator.State.PICK_EXPORT);render(a);image(root(a),key+"-export-ready-fixture",411,891);assertTrue(a.findViewById(R.id.transfer_destination).isShown());assertEquals(View.GONE,a.findViewById(R.id.transfer_done).getVisibility());
                verifyExportWarning(a, key, skin, scale);
                a.findViewById(R.id.saved_transfer_help).performClick();dialog(key+"-export-help",379,750);ShadowDialog.getLatestDialog().dismiss();
                var r=new BookmarkTransferRecord("https://example.invalid/new","Průvodce","Čtení","Krátký průvodce",1760875500000L,true);
                var saved=new BookmarkTransferRecord("https://example.invalid/saved","Saved",null,null,5,true);
                var old=new BookmarkTransferRecord("https://example.invalid/conflict","Old",null,null,6,true);
                var conflict=new BookmarkTransferRecord(old.url,"New",null,null,7,true);
                var ambiguous1=new BookmarkTransferRecord("https://example.invalid/ambiguous","One",null,null,8,true);
                var ambiguous2=new BookmarkTransferRecord(ambiguous1.url,"Two",null,null,8,true);
                var invalid=new BookmarkTransferRecord("invalid","Invalid",null,null,9,true);
                session.preview=new BookmarkTransferPreview(List.of(r,saved,conflict,r,ambiguous1,ambiguous2,invalid),1,Map.of(saved.url,saved,old.url,old));session.selected=new boolean[7];session.selected[0]=true;session.state=BookmarkTransferCoordinator.State.PREVIEW;render(a);image(root(a),key+"-import-preview-fixture",411,891);a.findViewById(R.id.saved_transfer_help).performClick();dialog(key+"-import-help",379,750);ShadowDialog.getLatestDialog().dismiss();
                var rows=(androidx.recyclerview.widget.RecyclerView)a.findViewById(R.id.transfer_rows);rows.scrollToPosition(1);image(root(a),key+"-import-rows-fixture",411,891);
                var holder=rows.findViewHolderForAdapterPosition(1);assertNotNull(holder);holder.itemView.findViewById(R.id.saved_row_more).performClick();image(root(a),key+"-import-details-fixture",411,891);
                ((android.widget.CheckBox)holder.itemView.findViewById(R.id.transfer_row_choice)).performClick();assertFalse(a.findViewById(R.id.transfer_apply).isEnabled());
            }finally{c.pause().stop().destroy();}
        }
    }
    private static void verifyExportWarning(BookmarkTransferActivity activity, String key, Appearance.Skin skin, int scale) throws Exception {
        View file = activity.findViewById(R.id.transfer_destination_panel);
        TextView warning = SavedReviewRegressionHostTest.text(root(activity), activity.getString(R.string.saved_ui_provider));
        assertNotNull(warning);
        int[] filePosition = new int[2];
        int[] warningPosition = new int[2];
        file.getLocationOnScreen(filePosition);
        warning.getLocationOnScreen(warningPosition);
        if (skin == Appearance.Skin.ZORRO) {
            assertTrue("Warning follows the File panel", warningPosition[1] >= filePosition[1] + file.getHeight());
            assertEquals(activity.getColor(R.color.e_bubble_limit), backgroundFill((View) warning.getParent()));
            assertEquals(activity.getColor(R.color.e_on_bubble), warning.getCurrentTextColor());
            if (scale == 2) {
                android.widget.ScrollView scroll = activity.findViewById(R.id.transfer_scroll);
                scroll.scrollTo(0, scroll.getChildAt(0).getHeight());
                image(root(activity), key + "-export-ready-scrolled", 411, 891);
                var visible = new android.graphics.Rect();
                assertTrue(warning.getLocalVisibleRect(visible));
                assertEquals(warning.getHeight(), visible.height());
                assertTrue(activity.findViewById(R.id.transfer_cancel).isShown());
                scroll.scrollTo(0, 0);
            }
        } else {
            assertTrue("Clear warning precedes the File panel", warningPosition[1] < filePosition[1]);
        }
    }
    @Test public void transferCutoffAndStatusFixtures()throws Exception{
        for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}){
            config("cs",skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,411,891);var c=Robolectric.buildActivity(BookmarkTransferActivity.class).setup();try{
                var a=c.get();for(var state:List.of(BookmarkTransferCoordinator.State.READING,BookmarkTransferCoordinator.State.EXPORTING,BookmarkTransferCoordinator.State.WRITING,BookmarkTransferCoordinator.State.APPLY_PENDING,BookmarkTransferCoordinator.State.APPLYING,BookmarkTransferCoordinator.State.CANCELLED,BookmarkTransferCoordinator.State.COMPLETE)){
                    var s=fixture(a,state);render(a);image(root(a),skin.name().toLowerCase()+"-cs-"+scale+"-"+state.name().toLowerCase()+"-fixture",411,891);if(state==BookmarkTransferCoordinator.State.APPLYING)assertFalse(a.findViewById(R.id.transfer_cancel).isEnabled());if(state==BookmarkTransferCoordinator.State.APPLY_PENDING)assertTrue(a.findViewById(R.id.transfer_cancel).isEnabled());
                }
                var slow=fixture(a,BookmarkTransferCoordinator.State.READING);slow.started=System.nanoTime()-java.util.concurrent.TimeUnit.SECONDS.toNanos(31);render(a);image(root(a),skin.name().toLowerCase()+"-cs-"+scale+"-slow-fixture",411,891);
                fixture(a,BookmarkTransferCoordinator.State.IDLE);var lost=BookmarkTransferActivity.class.getDeclaredField("lost");lost.setAccessible(true);lost.set(a,true);render(a);image(root(a),skin.name().toLowerCase()+"-cs-"+scale+"-lost-fixture",411,891);lost.set(a,false);
                var legacy=fixture(a,BookmarkTransferCoordinator.State.PICK_EXPORT);legacy.legacyInvalid=true;render(a);image(root(a),skin.name().toLowerCase()+"-cs-"+scale+"-export-legacy-fixture",411,891);
                for(var failure:List.of(BookmarkTransferCoordinator.Failure.FORMAT,BookmarkTransferCoordinator.Failure.STORAGE,BookmarkTransferCoordinator.Failure.PROVIDER,BookmarkTransferCoordinator.Failure.BUSY)) {var s=fixture(a,BookmarkTransferCoordinator.State.FAILED);s.failure=failure;var busy=BookmarkTransferCoordinator.class.getDeclaredField("busy");busy.setAccessible(true);busy.set(BookmarkTransferCoordinator.get(a),failure==BookmarkTransferCoordinator.Failure.BUSY);render(a);image(root(a),skin.name().toLowerCase()+"-cs-"+scale+"-failure-"+failure.name().toLowerCase()+"-fixture",411,891);busy.set(BookmarkTransferCoordinator.get(a),false);}
            }finally{c.pause().stop().destroy();}
        }
    }
    @Test public void connectedEditorAndWideFrames()throws Exception{
        for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}){
            config("cs",skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,411,891);String key=skin.name().toLowerCase()+"-cs-"+scale;
            source=0;var listScreen=Robolectric.buildActivity(Saved.class).setup();try{
                image(root(listScreen.get()),key+"-record-before",411,891);listScreen.get().findViewById(R.id.address_more).performClick();dialog(key+"-record-menu",379,520);ShadowDialog.getLatestDialog().findViewById(R.id.address_menu_delete).performClick();dialog(key+"-record-delete",379,650);var confirmation=ShadowDialog.getLatestDialog();confirmation.findViewById(R.id.address_remove_yes).performClick();assertTrue(confirmation.isShowing());assertEquals(View.VISIBLE,confirmation.findViewById(R.id.address_remove_error).getVisibility());dialog(key+"-record-delete-failure",379,650);confirmation.dismiss();
            }finally{listScreen.pause().stop().destroy();}
            var add=Robolectric.buildActivity(Editor.class).setup();try{image(root(add.get()),key+"-add",411,891);}finally{add.pause().stop().destroy();}
            Intent intent=new Intent(ApplicationProvider.getApplicationContext(),Editor.class).putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL,"https://example.invalid/guide?ref=mail").putExtra(AddressBookDetailActivity.EDIT_EXISTING,true);
            var e=Robolectric.buildActivity(Editor.class,intent).setup();try{
                Editor a=e.get();((EditText)a.findViewById(R.id.add_url)).setText("invalid URL");image(root(a),key+"-invalid",411,891);assertFalse(a.findViewById(R.id.add_save).isEnabled());assertEquals(skin==Appearance.Skin.ZORRO,a.findViewById(R.id.add_visit).isEnabled());
                ((EditText)a.findViewById(R.id.add_url)).setText("https://example.invalid/collision");var field=AddressBookDetailActivity.class.getDeclaredField("conflictUrl");field.setAccessible(true);field.set(a,"https://example.invalid/collision");var show=AddressBookDetailActivity.class.getDeclaredMethod("showStorageFailure",int.class);show.setAccessible(true);show.invoke(a,R.string.address_book_url_conflict);image(root(a),key+"-conflict-fixture",411,891);
                ((android.widget.ScrollView)a.findViewById(R.id.editor_scroll)).fullScroll(View.FOCUS_DOWN);image(root(a),key+"-editor-end",411,891);
                Bundle saved=new Bundle();e.saveInstanceState(saved);assertEquals("https://example.invalid/guide?ref=mail",saved.getString("bookmark.originalUrl"));assertEquals("https://example.invalid/collision",saved.getString("bookmark.url"));
            }finally{e.pause().stop().destroy();}
        }
        for(int width:new int[]{600,900})for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}){
            config("en",skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,width,800);source=0;var a=Robolectric.buildActivity(Saved.class).setup();try{image(root(a.get()),skin.name().toLowerCase()+"-wide"+width+"-"+scale+"-list",width,800);}finally{a.pause().stop().destroy();}
        }
    }

    @Test public void wideClearTopicsKeepsTheSurfaceInBothLayouts() throws Exception {
        for (int width : new int[]{600, 900, 1200}) {
            for (var mode : List.of(Appearance.Mode.LIGHT, Appearance.Mode.DARK)) {
                for (int scale : new int[]{1, 2}) {
                    config("en", Appearance.Skin.CLEAR, mode, scale, width, 800);
                    source = 0;
                    var controller = Robolectric.buildActivity(Saved.class).setup();
                    try {
                        var activity = controller.get();
                        String key = "clear-" + mode.name().toLowerCase() + "-wide" + width + "-" + scale;
                        image(root(activity), key + "-list", width, 800);
                        View detail = activity.findViewById(R.id.address_detail_pane);
                        assertEquals(key + ": selected layout", width == 1200 || (width == 900 && scale == 1),
                                detail != null && detail.isShown());
                        var trigger = (com.google.android.material.button.MaterialButton) activity.findViewById(R.id.saved_topics);
                        var tint = trigger.getBackgroundTintList();
                        assertNotNull(tint);
                        assertEquals(key, activity.getColor(R.color.b_surface),
                                tint.getColorForState(trigger.getDrawableState(), tint.getDefaultColor()));
                        assertEquals(activity.getString(R.string.saved_ui_topics) + ": " + activity.getString(R.string.saved_ui_all),
                                trigger.getText().toString());
                        assertTrue(trigger.getStrokeWidth() > 0);
                        assertTrue(trigger.getHeight() >= SavedUi.dp(activity, 48));
                        assertTrue(trigger.performClick());
                        topicsOnList(activity, key + "-topics");
                        ShadowDialog.getLatestDialog().dismiss();
                    } finally {
                        controller.pause().stop().destroy();
                    }
                }
            }
        }
    }

    @Test public void clearTopicUsesOneOutlineAndRetainsEditing()throws Exception{
        for(String lang:List.of("en","cs","es","ru"))for(var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))for(int scale:new int[]{1,2}){
            config(lang,Appearance.Skin.CLEAR,mode,scale,411,891);String key="clear-"+mode.name().toLowerCase()+"-"+lang+"-"+scale;
            Intent intent=new Intent(ApplicationProvider.getApplicationContext(),Editor.class).putExtra(AddressBookDetailActivity.EDIT_URL_DETAIL,"https://example.invalid/guide?ref=mail").putExtra(AddressBookDetailActivity.EDIT_EXISTING,true);
            var c=Robolectric.buildActivity(Editor.class,intent).setup();try{
                Editor a=c.get();image(root(a),key+"-edit",411,891);
                com.google.android.material.textfield.TextInputLayout topic=a.findViewById(R.id.add_topic_layout);
                assertEquals("No second outlined wrapper",R.id.saved_optional,((View)topic.getParent()).getId());
                assertNull("No detached arrow",a.findViewById(R.id.saved_topic_arrow));
                assertEquals(com.google.android.material.textfield.TextInputLayout.END_ICON_CUSTOM,topic.getEndIconMode());
                android.widget.ScrollView scroll=a.findViewById(R.id.editor_scroll);var region=new android.graphics.Rect();topic.getDrawingRect(region);scroll.offsetDescendantRectToMyCoords(topic,region);scroll.scrollTo(0,Math.max(0,region.top-16));
                image(root(a),key+"-topic-fixed",411,891);
                View arrow=topic.findViewById(com.google.android.material.R.id.text_input_end_icon);assertTrue(arrow.isShown());assertTrue("48dp dropdown target",arrow.getWidth()>=SavedUi.dp(a,48)&&arrow.getHeight()>=SavedUi.dp(a,48));
                var fieldRect=new android.graphics.Rect();var arrowRect=new android.graphics.Rect();topic.getGlobalVisibleRect(fieldRect);arrow.getGlobalVisibleRect(arrowRect);assertTrue("Arrow is inside the field",fieldRect.contains(arrowRect));
                EditText edit=a.findViewById(R.id.add_topic);edit.setText("New topic Ω");arrow.performClick();Dialog popup=ShadowDialog.getLatestDialog();assertTrue(popup.isShowing());popup.dismiss();assertEquals("Typing survives dropdown cancellation","New topic Ω",edit.getText().toString());
                arrow.performClick();popup=ShadowDialog.getLatestDialog();View existing=findTopicText(popup.getWindow().getDecorView(),"Práce");assertNotNull("Existing topics remain reachable",existing);existing.performClick();assertEquals("Práce",edit.getText().toString());assertFalse(popup.isShowing());
                assertEquals("https://example.invalid/guide?ref=mail",((EditText)a.findViewById(R.id.add_url)).getText().toString());
            }finally{c.pause().stop().destroy();}
        }
    }
    private static View findTopicText(View view,String text){
        if(view instanceof TextView value&&text.equals(value.getText().toString()))return view;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){View found=findTopicText(group.getChildAt(i),text);if(found!=null)return found;}
        return null;
    }

}
