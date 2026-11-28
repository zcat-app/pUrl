package crypto.crab.app.purl.ui.addressbook;

import android.app.Application;
import android.app.Dialog;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.core.app.ApplicationProvider;
import com.google.android.material.textfield.TextInputLayout;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.*;
import crypto.crab.app.purl.ui.AppearanceActivity;
import crypto.crab.app.purl.utils.*;
import java.io.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

/** Review regressions use actual Activities/resources and synthetic reads. Transfer
 * states marked fixture do not establish database or provider transaction success. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SavedReviewRegressionHostTest {
    static boolean failRead;
    static int emptyKind;
    public static class LargeBook extends AddressBookActivity {
        @Override List<String> readTopics(){var topics=new ArrayList<String>();for(int i=0;i<512;i++)topics.add(i+"x".repeat(2044));return topics;}
        @Override List<UrlRecord> readRecords(Set<String> topics){return new ArrayList<>();}
    }
    public static class EmptyEditor extends AddressBookDetailActivity {
        @Override List<String> readTopics(){return emptyKind==0?new ArrayList<>():new ArrayList<>(Arrays.asList(null,""," "));}
    }
    public static class FilterBook extends AddressBookActivity {
        @Override List<String> readTopics(){return List.of("Reading","Work");}
        @Override List<UrlRecord> readRecords(Set<String> topics){if(failRead)return super.readRecords(topics);var r=new UrlRecord();r.url="https://example.invalid/";r.name="Synthetic saved";r.topic="Reading";return new ArrayList<>(List.of(r));}
    }
    static void config(String lang,Appearance.Skin skin,Appearance.Mode mode,int scale,int width,int height){var app=ApplicationProvider.<Application>getApplicationContext();SharedPreferencesUtils.setAppLanguage(app,lang);SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(mode));RuntimeEnvironment.setQualifiers(lang+"-w"+width+"dp-h"+height+"dp-"+(width>height?"land":"port")+"-notnight-xhdpi");RuntimeEnvironment.setFontScale(scale);}
    static View root(AppearanceActivity a){return ((ViewGroup)a.findViewById(android.R.id.content)).getChildAt(0);}
    static void layout(View v,int width,int height){float d=v.getResources().getDisplayMetrics().density;for(int i=0;i<4;i++){v.measure(View.MeasureSpec.makeMeasureSpec(Math.round(width*d),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(Math.round(height*d),View.MeasureSpec.EXACTLY));v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight());ShadowLooper.idleMainLooper(10,java.util.concurrent.TimeUnit.MILLISECONDS);}}
    static void image(View view,String name,int width,int height)throws Exception{layout(view,width,height);var dir=new File("build/saved-review-fix-renders");assertTrue(dir.isDirectory()||dir.mkdirs());var b=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);try{view.draw(new Canvas(b));try(var out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}}finally{b.recycle();}}
    @SuppressWarnings("unchecked") static Set<String> selection(AddressBookActivity a)throws Exception{var f=AddressBookActivity.class.getDeclaredField("selectedTopics");f.setAccessible(true);return (Set<String>)f.get(a);}
    static int parcelBytes(Bundle state){var p=Parcel.obtain();try{p.writeBundle(state);return p.dataSize();}finally{p.recycle();}}
    @Test public void allAndLargeSubsetKeepSavedStateBoundedAndRetainConfigurationFilter()throws Exception{
        config("en",Appearance.Skin.CLEAR,Appearance.Mode.LIGHT,1,411,891);var c=Robolectric.buildActivity(LargeBook.class).setup();Bundle state=new Bundle();
        try{c.saveInstanceState(state);assertTrue(parcelBytes(state)<32768);assertEquals(1,state.getStringArrayList("saved.topics").size());assertNull(state.getStringArrayList("saved.topics").get(0));System.out.println("ALL_BUNDLE_BYTES="+parcelBytes(state));
            var topics=selection(c.get());topics.remove(null);var expected=new HashSet<>(topics);state=new Bundle();c.saveInstanceState(state);assertTrue(parcelBytes(state)<32768);System.out.println("SUBSET_BUNDLE_BYTES="+parcelBytes(state));c.recreate();assertEquals(expected,selection(c.get()));
            topics=selection(c.get());topics.clear();topics.add("small filter");state=new Bundle();c.saveInstanceState(state);assertEquals(List.of("small filter"),state.getStringArrayList("saved.topics"));c.recreate();assertEquals(Set.of("small filter"),selection(c.get()));
        }finally{c.pause().stop().destroy();}
        // A fresh owner after process loss restores a bounded subset, not a partial large filter.
        var fresh=Robolectric.buildActivity(LargeBook.class).create(state).start().resume().visible();try{assertEquals(Set.of("small filter"),selection(fresh.get()));}finally{fresh.pause().stop().destroy();}
    }
    @Test public void emptyAndBlankOnlyTopicsDoNotOfferAnEmptyChooser()throws Exception{
        for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2})for(emptyKind=0;emptyKind<2;emptyKind++){
            config("cs",skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,411,891);var c=Robolectric.buildActivity(EmptyEditor.class).setup();try{var a=c.get();((EditText)a.findViewById(R.id.add_topic)).setText("My new topic");if(skin==Appearance.Skin.CLEAR){var field=(TextInputLayout)a.findViewById(R.id.add_topic_layout);assertFalse(field.isEndIconVisible());field.findViewById(com.google.android.material.R.id.text_input_end_icon).performClick();}else{assertEquals(View.GONE,a.findViewById(R.id.saved_topic_arrow).getVisibility());a.findViewById(R.id.saved_topic_arrow).performClick();}var d=ShadowDialog.getLatestDialog();assertTrue(d==null||!d.isShowing());assertEquals("My new topic",((EditText)a.findViewById(R.id.add_topic)).getText().toString());if(emptyKind==0){((android.widget.ScrollView)a.findViewById(R.id.editor_scroll)).fullScroll(View.FOCUS_DOWN);image(root(a),skin.name().toLowerCase()+"-cs-"+scale+"-empty-topics",411,891);}}finally{c.pause().stop().destroy();}}
    }
    static TextView text(View v,String value){if(v instanceof TextView t&&value.contentEquals(t.getText()))return t;if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){var found=text(g.getChildAt(i),value);if(found!=null)return found;}return null;}
    @Test public void filterFailureDismissesModalAndDisabledMenuExplainsRefusal()throws Exception{
        for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}){failRead=false;config("cs",skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,411,891);var c=Robolectric.buildActivity(FilterBook.class).setup();try{var a=c.get();layout(root(a),411,891);a.findViewById(R.id.saved_topics).performClick();Dialog topics=ShadowDialog.getLatestDialog();assertTrue(topics.isShowing());failRead=true;var box=text(topics.getWindow().getDecorView(),"Work");assertNotNull(box);box.performClick();assertFalse(topics.isShowing());assertTrue(a.findViewById(R.id.address_error_card).isShown());assertTrue(a.findViewById(R.id.address_refresh).isEnabled());assertTrue(a.findViewById(R.id.address_error_transfer).isEnabled());a.findViewById(R.id.saved_overflow).performClick();Dialog menu=ShadowDialog.getLatestDialog();View add=menu.findViewById(R.string.saved_ui_add);assertFalse(add.isEnabled());assertEquals(a.getString(R.string.address_book_unavailable),add.getStateDescription().toString());assertTrue(menu.findViewById(R.string.saved_ui_transfer).isEnabled());image(menu.getWindow().getDecorView(),skin.name().toLowerCase()+"-cs-"+scale+"-disabled-add",411,760);menu.dismiss();}finally{c.pause().stop().destroy();failRead=false;}}
    }
    @Test public void nameSortUsesCurrentAlphabetWithStableExactUrlTies(){
        String[][] words={{"Árbol","Zorro"},{"Čáp","Dům","Zebra"},{"Арбуз","Ёж","Жук"}};String[] langs={"es","cs","ru"};
        for(int cell=0;cell<langs.length;cell++){config(langs[cell],Appearance.Skin.CLEAR,Appearance.Mode.LIGHT,1,411,891);var c=Robolectric.buildActivity(FilterBook.class).setup();try{var list=new ArrayList<UrlRecord>();for(int i=words[cell].length-1;i>=0;i--){var r=new UrlRecord();r.name=words[cell][i];r.url="https://example.invalid/"+i;list.add(r);}var adapter=new AddressRecycleAdapter(c.get(),list,v->{});adapter.sortBy(1);assertArrayEquals(words[cell],list.stream().map(r->r.name).toArray(String[]::new));adapter.sortBy(2);var reversed=new ArrayList<>(Arrays.asList(words[cell]));Collections.reverse(reversed);assertEquals(reversed,list.stream().map(r->r.name).toList());var tie=new UrlRecord();tie.name=list.get(0).name;tie.url="https://example.invalid/z";list.add(tie);adapter.sortBy(2);assertTrue(list.get(0).url.compareTo(list.get(1).url)<0);}finally{c.pause().stop().destroy();}}
    }
    @Test public void darkClearSelectedSortHasThemeTintAndVisibleCheck()throws Exception{
        for(String lang:List.of("en","cs","es","ru"))for(int scale:new int[]{1,2}){config(lang,Appearance.Skin.CLEAR,Appearance.Mode.DARK,scale,411,891);var c=Robolectric.buildActivity(FilterBook.class).setup();try{var a=c.get();a.findViewById(R.id.saved_overflow).performClick();ShadowDialog.getLatestDialog().findViewById(R.string.saved_ui_sort).performClick();var d=ShadowDialog.getLatestDialog();var row=(LinearLayout)d.findViewById(R.string.saved_ui_sort_topics);ImageView check=(ImageView)row.getChildAt(row.getChildCount()-1);assertNotNull(check.getImageTintList());int ink=check.getImageTintList().getDefaultColor();assertTrue(androidx.core.graphics.ColorUtils.calculateContrast(ink,a.getColor(R.color.b_surface))>=4.5);assertTrue(row.isSelected());assertEquals(a.getString(R.string.appearance_selected),row.getStateDescription().toString());image(d.getWindow().getDecorView(),"clear-dark-"+lang+"-"+scale+"-sort",411,760);d.dismiss();}finally{c.pause().stop().destroy();}}
    }
    static BookmarkTransferCoordinator.Session session(BookmarkTransferActivity a)throws Exception{var f=BookmarkTransferCoordinator.class.getDeclaredField("current");f.setAccessible(true);return (BookmarkTransferCoordinator.Session)f.get(BookmarkTransferCoordinator.get(a));}
    static void render(BookmarkTransferActivity a)throws Exception{var m=BookmarkTransferActivity.class.getDeclaredMethod("render");m.setAccessible(true);m.invoke(a);}
    @Test public void failureCopyMatchesBothOperationDirectionsInEveryLocale()throws Exception{
        for(String lang:List.of("en","cs","es","ru"))for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}){config(lang,skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,411,891);var c=Robolectric.buildActivity(BookmarkTransferActivity.class).setup();try{var a=c.get();var s=session(a);for(boolean export:new boolean[]{false,true}){var direction=BookmarkTransferActivity.class.getDeclaredField("exportOperation");direction.setAccessible(true);direction.setBoolean(a,export);for(var failure:List.of(BookmarkTransferCoordinator.Failure.FORMAT,BookmarkTransferCoordinator.Failure.PROVIDER,BookmarkTransferCoordinator.Failure.STORAGE)){s.state=BookmarkTransferCoordinator.State.FAILED;s.failure=failure;render(a);int expected=failure==BookmarkTransferCoordinator.Failure.FORMAT?(export?R.string.saved_ui_export_format_body:R.string.saved_ui_format_body):failure==BookmarkTransferCoordinator.Failure.PROVIDER?(export?R.string.saved_ui_provider_error_body:R.string.saved_ui_import_provider_error_body):(export?R.string.saved_ui_export_storage_body:R.string.saved_ui_storage_body);assertEquals(a.getString(expected),((TextView)a.findViewById(R.id.transfer_info)).getText().toString());int title=failure==BookmarkTransferCoordinator.Failure.FORMAT?(export?R.string.saved_ui_export_format:R.string.saved_ui_format):failure==BookmarkTransferCoordinator.Failure.PROVIDER?(export?R.string.saved_ui_provider_error:R.string.saved_ui_import_provider_error):R.string.saved_ui_storage;assertNotNull(text(root(a),a.getString(title)));if(lang.equals("cs")&&(failure!=BookmarkTransferCoordinator.Failure.STORAGE||export))image(root(a),skin.name().toLowerCase()+"-cs-"+scale+"-"+(export?"export":"import")+"-"+failure.name().toLowerCase()+"-fixture",411,891);}}}finally{c.pause().stop().destroy();}}
    }
    static void swipe(View root,TextView url){int[] p=new int[2],o=new int[2];url.getLocationOnScreen(p);root.getLocationOnScreen(o);float x=p[0]-o[0]+url.getWidth()/2f,y=p[1]-o[1]+url.getHeight()*.8f;float distance=url.getHeight()*.6f;long t=SystemClock.uptimeMillis();for(int i=0;i<=8;i++){MotionEvent e=MotionEvent.obtain(t,t+i*20,i==0?MotionEvent.ACTION_DOWN:i==8?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE,x,y-i*distance/8,0);root.dispatchTouchEvent(e);e.recycle();}}
    @Test public void parentDispatchedUrlSwipeReadsSuffixThenReturnsScrollToList()throws Exception{
        for(var skin:Appearance.Skin.values()){config("en",skin,Appearance.Mode.LIGHT,2,411,891);var c=Robolectric.buildActivity(BookmarkTransferActivity.class).setup();try{var a=c.get();var s=session(a);String common="https://example.invalid/"+"abcdefghij/".repeat(15);var records=List.of(new BookmarkTransferRecord(common+"first","same",null,null,1,true),new BookmarkTransferRecord(common+"second","same",null,null,2,true));assertTrue(records.get(0).url.length()<256);s.preview=new BookmarkTransferPreview(records,0,Map.of());s.selected=new boolean[]{true,true};s.state=BookmarkTransferCoordinator.State.PREVIEW;render(a);View root=root(a);layout(root,411,891);RecyclerView list=a.findViewById(R.id.transfer_rows);((androidx.recyclerview.widget.LinearLayoutManager)list.getLayoutManager()).scrollToPositionWithOffset(1,0);layout(root,411,891);var row=list.findViewHolderForAdapterPosition(1);assertNotNull(row);TextView url=row.itemView.findViewById(R.id.saved_row_url);assertTrue(url.getLineCount()>4);int before=list.computeVerticalScrollOffset();swipe(root,url);assertTrue("URL must consume the inner swipe",url.getScrollY()>0);assertEquals("Parent stays put while URL can scroll",before,list.computeVerticalScrollOffset());for(int i=0;i<32&&url.canScrollVertically(1);i++)swipe(root,url);assertFalse("Full URL suffix reachable",url.canScrollVertically(1));assertEquals(records.get(0).url,url.getText().toString());assertTrue(s.selected[0]&&s.selected[1]);before=list.computeVerticalScrollOffset();swipe(root,url);assertTrue("List resumes at URL boundary",list.computeVerticalScrollOffset()>before);}finally{c.pause().stop().destroy();}}
    }
    @Test public void wideTransferRailRemainsOutsideEveryScene()throws Exception{
        for(int scale:new int[]{1,2}){config("en",Appearance.Skin.CLEAR,Appearance.Mode.LIGHT,scale,1024,768);var c=Robolectric.buildActivity(BookmarkTransferActivity.class).setup();try{var a=c.get();image(root(a),"clear-en-"+scale+"-wide-transfer",1024,768);assertTrue(a.findViewById(R.id.nav_saved).isShown());var s=session(a);s.preview=new BookmarkTransferPreview(List.of(new BookmarkTransferRecord("https://example.invalid/","Synthetic",null,null,1,true)),0,Map.of());s.selected=new boolean[]{true};s.state=BookmarkTransferCoordinator.State.PREVIEW;render(a);image(root(a),"clear-en-"+scale+"-wide-preview-fixture",1024,768);assertTrue("Rail survives scene swap",a.findViewById(R.id.nav_saved).isShown());assertTrue(((RadioButton)a.findViewById(R.id.nav_saved)).isChecked());}finally{c.pause().stop().destroy();}}
    }
    private static void assertSheetBorderGap(Dialog dialog,int firstRow) {
        final View close=dialog.findViewById(android.R.id.closeButton);
        final View panel=(View)close.getParent();
        final Rect inset=new Rect();panel.getBackground().getPadding(inset);
        final int[] panelAt=new int[2];panel.getLocationInWindow(panelAt);
        final int gap=Math.round(16*panel.getResources().getDisplayMetrics().density);
        // Measure painted border versus actual controls, not XML padding declarations.
        for(View control:new View[]{dialog.findViewById(firstRow),close}) {
            int[] at=new int[2];control.getLocationInWindow(at);
            assertTrue("Left border must stay separate from control",at[0]-(panelAt[0]+inset.left)>=gap);
            assertTrue("Right border must stay separate from control",panelAt[0]+panel.getWidth()-inset.right-(at[0]+control.getWidth())>=gap);
        }
        int[] closeAt=new int[2];close.getLocationInWindow(closeAt);
        assertTrue("Close must stay above the painted bottom edge",panelAt[1]+panel.getHeight()-inset.bottom-(closeAt[1]+close.getHeight())>=gap);
        final var rows=(ViewGroup)dialog.findViewById(firstRow).getParent();
        for(int row=1;row<rows.getChildCount();row++)assertTrue("Outlined rows must not touch",rows.getChildAt(row).getTop()>rows.getChildAt(row-1).getBottom());
    }
    @Test public void menuAndSortKeepTheirControlsInsideThePaintedSheetBorder()throws Exception {
        for(var skin:Appearance.Skin.values())for(var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))for(String lang:List.of("en","cs","es","ru"))for(int scale:new int[]{1,2}) {
            failRead=false;config(lang,skin,mode,scale,411,891);
            var c=Robolectric.buildActivity(FilterBook.class).setup();
            try {
                var a=c.get();layout(root(a),411,891);a.findViewById(R.id.saved_overflow).performClick();
                var menu=ShadowDialog.getLatestDialog();
                String key=skin.name().toLowerCase()+"-"+mode.name().toLowerCase()+"-"+lang+"-"+scale;
                image(menu.getWindow().getDecorView(),key+"-sheet-menu-spacing",411,760);
                assertSheetBorderGap(menu,R.string.saved_ui_home);
                menu.findViewById(R.string.saved_ui_sort).performClick();var sort=ShadowDialog.getLatestDialog();
                image(sort.getWindow().getDecorView(),key+"-sheet-sort-spacing",411,760);
                assertSheetBorderGap(sort,R.string.saved_ui_sort_topics);sort.dismiss();
            } finally { c.pause().stop().destroy(); }
        }
    }

    private static void editorSwipe(View root,EditText field) {
        ShadowLooper.idleMainLooper(600,java.util.concurrent.TimeUnit.MILLISECONDS); // Ordinary drag, not a double-tap selection.
        int[] p=new int[2],o=new int[2];field.getLocationOnScreen(p);root.getLocationOnScreen(o);
        float x=p[0]-o[0]+field.getWidth()*.75f,y=p[1]-o[1]+field.getHeight()*.8f;
        long t=SystemClock.uptimeMillis();
        for(int i=0;i<=8;i++){var e=MotionEvent.obtain(t,t+i*20,i==0?MotionEvent.ACTION_DOWN:i==8?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE,x,y-i*field.getHeight()*.6f/8,0);e.setSource(InputDevice.SOURCE_TOUCHSCREEN);root.dispatchTouchEvent(e);e.recycle();}
    }
    @Test public void boundedEditorFieldsOwnOrdinaryDragsAndKeepExactEditableDraft()throws Exception {
        for(var skin:Appearance.Skin.values()) {
            config("en",skin,Appearance.Mode.LIGHT,2,411,891);
            var c=Robolectric.buildActivity(ApprovedSavedHostTest.Editor.class).setup();
            try {
                var a=c.get();var values=new LinkedHashMap<Integer,String>();
                values.put(R.id.add_name,"Synthetic name ".repeat(30));values.put(R.id.add_url,"https://example.invalid/"+"abcdefghij/".repeat(18)+"distinct-tail");
                values.put(R.id.add_topic,"Synthetic topic ".repeat(30));values.put(R.id.add_description,"Synthetic note ".repeat(50));
                for(var entry:values.entrySet())((EditText)a.findViewById(entry.getKey())).setText(entry.getValue());
                View root=root(a);layout(root,411,891);ScrollView form=a.findViewById(R.id.editor_scroll);
                for(var entry:values.entrySet()) {
                    EditText field=a.findViewById(entry.getKey());field.requestFocus();field.setSelection(0);
                    field.requestRectangleOnScreen(new Rect(0,0,field.getWidth(),field.getHeight()),true);layout(root,411,891);field.scrollTo(0,0);
                    assertTrue("Long field has an inner viewport",field.canScrollVertically(1));
                    int before=form.getScrollY();editorSwipe(root,field);
                    assertTrue("Field consumes inner drag",field.getScrollY()>0);assertEquals("Form does not steal the drag",before,form.getScrollY());
                    assertEquals(entry.getValue(),field.getText().toString());
                    for(int n=0;n<32&&field.canScrollVertically(1);n++)editorSwipe(root,field);
                    assertFalse("Exact suffix is reachable",field.canScrollVertically(1));
                    assertEquals(entry.getValue(),field.getText().toString());
                    field.setSelection(3,10);assertEquals(3,field.getSelectionStart());assertEquals(10,field.getSelectionEnd());
                }
                // Editing stays on the platform's Editable/selection owner, and the draft remains exact across recreation.
                EditText url=a.findViewById(R.id.add_url);url.requestFocus();url.setSelection(url.length());
                url.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_X));url.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_X));
                assertEquals(values.get(R.id.add_url)+"x",url.getText().toString());values.put(R.id.add_url,url.getText().toString());
                c.recreate();for(var entry:values.entrySet())assertEquals(entry.getValue(),((EditText)c.get().findViewById(entry.getKey())).getText().toString());
            } finally { c.pause().stop().destroy(); }
        }
    }
    @Test public void delayedWriteKeepsItsWarningAndCompletionNamesOnlyExistingLinks()throws Exception {
        for(String lang:List.of("en","cs","es","ru"))for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}) {
            config(lang,skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,411,891);
            var c=Robolectric.buildActivity(BookmarkTransferActivity.class).setup();
            try {
                var a=c.get();var s=session(a);s.started=System.nanoTime()-java.util.concurrent.TimeUnit.SECONDS.toNanos(31);
                s.state=BookmarkTransferCoordinator.State.WRITING;render(a);
                assertEquals(a.getString(R.string.saved_ui_slow_writing_body),((TextView)a.findViewById(R.id.transfer_info)).getText().toString());
                assertEquals(a.getString(R.string.saved_ui_slow_writing_body),a.findViewById(R.id.transfer_info).createAccessibilityNodeInfo().getText().toString());
                assertTrue(a.findViewById(R.id.transfer_cancel).isEnabled());
                String key=skin.name().toLowerCase()+"-"+lang+"-"+scale;
                image(root(a),key+"-slow-write-fixture",411,891);
                s.state=BookmarkTransferCoordinator.State.READING;render(a);assertEquals(a.getString(R.string.saved_ui_slow_body),((TextView)a.findViewById(R.id.transfer_info)).getText().toString());
                s.state=BookmarkTransferCoordinator.State.APPLYING;render(a);assertEquals(a.getString(R.string.saved_ui_applying_body),((TextView)a.findViewById(R.id.transfer_info)).getText().toString());assertFalse(a.findViewById(R.id.transfer_cancel).isEnabled());
                var added=new BookmarkTransferRecord("https://example.invalid/new","Synthetic new",null,null,1,true);
                var old=new BookmarkTransferRecord("https://example.invalid/existing","Synthetic existing",null,null,2,true);
                s.preview=new BookmarkTransferPreview(List.of(added),0,Map.of(old.url,old));s.selected=new boolean[]{true};s.added=1;s.state=BookmarkTransferCoordinator.State.COMPLETE;render(a);
                assertEquals(a.getResources().getQuantityString(R.plurals.transfer_imported_bookmarks,1,1),((TextView)a.findViewById(R.id.transfer_info)).getText().toString());
                var other=text(root(a),a.getString(R.string.saved_ui_import_done_body));assertNotNull(other);assertEquals(a.getString(R.string.saved_ui_import_done_body),other.createAccessibilityNodeInfo().getText().toString());
                assertNull(text(root(a),a.getString(R.string.saved_ui_done_body)));assertTrue(a.findViewById(R.id.transfer_done).isShown());
                image(root(a),key+"-import-success-fixture",411,891);
                s.preview=null;s.added=0;render(a);assertEquals(a.getString(R.string.saved_ui_done_body),((TextView)a.findViewById(R.id.transfer_info)).getText().toString());assertNotNull(text(root(a),a.getString(R.string.saved_ui_export_done)));
            }finally{c.pause().stop().destroy();}
        }
    }

    @Test public void compactRussianResultLabelsRemainWholeAndReadable()throws Exception {
        for(var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}) {
            config("ru",skin,skin==Appearance.Skin.CLEAR?Appearance.Mode.LIGHT:Appearance.Mode.DARK,scale,320,480);
            var c=Robolectric.buildActivity(BookmarkTransferActivity.class).setup();
            try {
                var a=c.get();var s=session(a);s.preview=new BookmarkTransferPreview(List.of(new BookmarkTransferRecord("https://example.invalid/","Synthetic",null,null,1,true)),3,Map.of());s.selected=new boolean[]{true};s.state=BookmarkTransferCoordinator.State.PREVIEW;render(a);layout(root(a),320,480);
                TextView label=text(root(a),a.getString(R.string.saved_ui_ignored));assertNotNull(label);var lines=label.getLayout();
                for(int line=0;line<lines.getLineCount()-1;line++){int end=lines.getLineEnd(line);var value=lines.getText();assertTrue(Character.isWhitespace(value.charAt(end-1))||Character.isWhitespace(value.charAt(end)));}
                RecyclerView list=a.findViewById(R.id.transfer_rows);int[] at=new int[2],edge=new int[2];label.getLocationOnScreen(at);list.getLocationOnScreen(edge);
                int delta=at[1]+label.getHeight()-(edge[1]+list.getHeight());if(delta>0)list.scrollBy(0,delta+Math.round(8*a.getResources().getDisplayMetrics().density));
                layout(root(a),320,480);assertTrue(label.getGlobalVisibleRect(new Rect()));image(root(a),skin.name().toLowerCase()+"-ru-"+scale+"-compact-result-labels-fixture",320,480);
            } finally { c.pause().stop().destroy(); }
        }
    }

    @Test public void stackedZorroPortraitAndSpeechTailMatchTheApprovedCentre()throws Exception {
        for(var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))for(String lang:List.of("en","cs","es","ru"))for(int scale:new int[]{1,2}) {
            config(lang,Appearance.Skin.ZORRO,mode,scale,411,891);
            var c=Robolectric.buildActivity(BookmarkTransferActivity.class).setup();
            try {
                var a=c.get();var s=session(a);
                for(String state:List.of("slow-write","import-success")) {
                    s.failure=BookmarkTransferCoordinator.Failure.NONE;
                    if(state.equals("slow-write")){s.state=BookmarkTransferCoordinator.State.WRITING;s.started=System.nanoTime()-java.util.concurrent.TimeUnit.SECONDS.toNanos(31);}
                    else{s.state=BookmarkTransferCoordinator.State.COMPLETE;s.preview=new BookmarkTransferPreview(List.of(new BookmarkTransferRecord("https://example.invalid/","Synthetic",null,null,1,true)),0,Map.of());s.selected=new boolean[]{true};s.added=1;}
                    render(a);layout(root(a),411,891);
                    var body=(TextView)a.findViewById(R.id.transfer_info);var bubble=(LinearLayout)body.getParent();var row=(LinearLayout)bubble.getParent();var art=(ImageView)row.getChildAt(0);
                    assertNotEquals("Text keeps its reading alignment",Gravity.CENTER_HORIZONTAL,body.getGravity()&Gravity.HORIZONTAL_GRAVITY_MASK);
                    int[] artAt=new int[2],bubbleAt=new int[2];art.getLocationOnScreen(artAt);bubble.getLocationOnScreen(bubbleAt);
                    if(scale==2){
                        assertEquals(LinearLayout.VERTICAL,row.getOrientation());
                        assertEquals("Portrait is centred over its bubble",artAt[0]+art.getWidth()/2f,bubbleAt[0]+bubble.getWidth()/2f,1f);
                        var background=bubble.getBackground();var bitmap=Bitmap.createBitmap(bubble.getWidth(),bubble.getHeight(),Bitmap.Config.ARGB_8888);
                        var originalBounds=new Rect(background.getBounds());
                        try{background.setBounds(0,0,bitmap.getWidth(),bitmap.getHeight());background.draw(new Canvas(bitmap));int y=SavedUi.dp(a,5);assertTrue("The tail points beneath the centred portrait",Color.alpha(bitmap.getPixel(bitmap.getWidth()/2,y))>0);assertEquals("The former left tail is absent",0,Color.alpha(bitmap.getPixel(SavedUi.dp(a,2)+30,y)));}finally{background.setBounds(originalBounds);bitmap.recycle();}
                    }else{
                        assertEquals("Normal text stays side by side",LinearLayout.HORIZONTAL,row.getOrientation());
                        assertTrue(artAt[0]+art.getWidth()<=bubbleAt[0]);
                    }
                    image(root(a),"centered-"+mode.name().toLowerCase()+"-"+lang+"-"+scale+"-"+state+"-native",411,891);
                }
            } finally { c.pause().stop().destroy(); }
        }
    }

}
