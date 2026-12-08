package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.AppearanceResources;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.util.ReflectionHelpers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=36,application=Application.class,shadows=LibraryCleanupHostTest.LocalStorage.class,
        instrumentedPackages="crypto.crab.app.purl.model")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class LibraryCleanupHostTest {
    private static final long IDLE_BYTES=1_151_688L;
    private static final OwnedLibraryClient.Status EMPTY=new OwnedLibraryClient.Status(IDLE_BYTES,0,0,0,false);
    private static final OwnedLibraryClient.Status PENDING=new OwnedLibraryClient.Status(IDLE_BYTES+8192,0,0,2,false);
    private static final int HEIGHT=1782;

    /** Controlled typed replies exercise the real session entry and render without a private Android service. */
    @Implements(value=OwnedLibraryClient.class,isInAndroidSdk=false)
    public static class LocalStorage {
        static volatile boolean alive;
        static volatile boolean refused;
        static volatile OwnedLibraryClient.Status stored;
        static volatile OwnedLibraryClient.Status next;
        static volatile CountDownLatch drain;
        static final AtomicInteger sweeps=new AtomicInteger();

        @Implementation protected void __constructor__(Context context){}
        @Implementation public boolean isAlive(){return alive;}
        @Implementation public List<OwnedLibraryClient.Item> list(){return List.of();}
        @Implementation public OwnedLibraryClient.Status refresh(){return stored;}
        @Implementation public OwnedLibraryClient.Status status(){return stored;}
        @Implementation public boolean recoveredDecision(){return false;}
        @Implementation public void acknowledgeRecovery(){}
        @Implementation public void close(){}
        @Implementation public void cancelCurrent(){}
        @Implementation public void sweep() throws IOException{
            sweeps.incrementAndGet();
            try{
                if(!drain.await(5,TimeUnit.SECONDS))throw new IOException("Host fixture did not release its receipt");
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();throw new IOException(stopped);}
            if(refused)throw new IOException("Controlled cleanup refusal");
            stored=next;
        }

        static void open(){
            alive=true;
            refused=false;
            stored=next=PENDING;
            drain=new CountDownLatch(0);
            sweeps.set(0);
        }
    }

    @Test public void actualRecoveryCommandsRenderTypedResultsAndPreserveOriginalControls()throws Exception{
        final Application app=ApplicationProvider.getApplicationContext();
        assertTrue(SharedPreferencesUtils.setAppLanguage(app,"en"));
        for(final var skin:Appearance.Skin.values())for(int scale:new int[]{1,2}){
            final boolean zorro=skin==Appearance.Skin.ZORRO;
            final var mode=zorro?Appearance.Mode.DARK:Appearance.Mode.LIGHT;
            final int width=scale==1?822:624;
            final String profile=skin.name().toLowerCase(Locale.ROOT)+"-"+scale*100;
            RuntimeEnvironment.setQualifiers("en-w"+width/2+"dp-h891dp-port-"+(zorro?"night":"notnight")+"-xhdpi");
            RuntimeEnvironment.setFontScale(scale);
            assertTrue(SharedPreferencesUtils.updateAppearance(app,old->Appearance.defaults().select(skin).mode(mode)));
            await(()->ReflectionHelpers.getStaticField(PrivateLibrarySession.class,"active")==null);
            LocalStorage.open();
            final var controller=Robolectric.buildActivity(PrivateLibraryActivity.class,
                    new Intent(app,PrivateLibraryActivity.class)).setup();
            try{exercise(controller.get(),profile,width,zorro);}
            finally{LocalStorage.drain.countDown();controller.pause().stop().destroy();}
        }
    }

    private static void exercise(PrivateLibraryActivity screen,String profile,int width,boolean zorro)throws Exception{
        final PrivateLibrarySession session=ReflectionHelpers.getField(screen,"session");
        await(()->!session.busy && session.state==PrivateLibrarySession.State.LIBRARY);
        final View root=screen.findViewById(android.R.id.content);
        layout(root,width);

        // A terminal failure on this same session can present the existing retry with failure context.
        session.liveDone=true;
        session.liveEnd=PrivateLibrarySession.LiveEnd.FAILED;
        session.state=PrivateLibrarySession.State.LIVE;
        ReflectionHelpers.setField(session,"liveReturn",PrivateLibrarySession.State.LIBRARY);
        session.leaveLive();
        layout(root,width);
        assertEquals(PrivateLibrarySession.CleanupOutcome.TRANSFER_FAILED,session.cleanupOutcome);
        final View failed=screen.findViewById(R.id.library_cleanup_status);
        assertNotNull(text(failed,screen.getText(R.string.library_transfer_failed)));
        assertNotNull(failed.findViewById(R.id.library_retry_cleanup));
        capture(screen,root,profile+"-transfer-failed",width);

        LocalStorage.next=EMPTY;
        LocalStorage.drain=new CountDownLatch(1);
        click(failed,R.id.library_retry_cleanup);
        await(()->LocalStorage.sweeps.get()==1);
        assertEquals(PrivateLibrarySession.CleanupOutcome.CHECKING,session.cleanupOutcome);
        assertSame(PENDING,session.cleanupSnapshot.status());
        layout(root,width);
        final View checking=screen.findViewById(R.id.library_cleanup_status);
        assertNotNull(text(checking,screen.getText(R.string.library_checking_cleanup)));
        assertTrue(checking.findViewById(R.id.library_cancel).isEnabled());
        assertTrue(screen.findViewById(R.id.library_back).isEnabled());
        assertFalse(screen.findViewById(R.id.library_refresh).isEnabled());
        assertNull(screen.findViewById(R.id.library_retry_cleanup));
        for(final int id:new int[]{R.id.library_import,R.id.live_receive,R.id.library_send_kept})
            assertFalse(screen.findViewById(id).isEnabled());
        assertNotNull(text(root,screen.getText(R.string.library_import)));
        assertNotNull(text(root,screen.getText(R.string.live_receive)));
        assertNotNull(text(root,screen.getText(R.string.live_send)));
        if(zorro){
            assertNotNull(text(root,screen.getText(R.string.library_landing_guide)));
            assertTrue(drawable(root,screen.getDrawable(R.drawable.library_zorro_padlock)));
        }
        capture(screen,root,profile+"-checking",width);
        LocalStorage.drain.countDown();

        await(()->!session.busy && session.cleanupOutcome==PrivateLibrarySession.CleanupOutcome.CHECKED);
        assertSame(EMPTY,session.status);
        assertNull(session.cleanupSnapshot);
        layout(root,width);
        assertNotNull(text(root,screen.getText(R.string.library_no_cleanup_pending)));
        assertNotNull(text(root,screen.getText(R.string.library_catalog_empty)));
        assertNull(screen.findViewById(R.id.library_retry_cleanup));
        capture(screen,root,profile+"-checked-empty",width);

        LocalStorage.next=PENDING;
        click(root,R.id.library_refresh);
        await(()->!session.busy && session.cleanupOutcome==PrivateLibrarySession.CleanupOutcome.PENDING);
        layout(root,width);
        assertSame(PENDING,session.status);
        assertNotNull(text(root,screen.getText(R.string.library_cleanup_still_pending)));
        assertNotNull(text(screen.findViewById(R.id.library_cleanup_status),screen.getString(R.string.library_pending_cleanup,2)));
        capture(screen,root,profile+"-still-pending",width);

        LocalStorage.refused=true;
        click(root,R.id.library_retry_cleanup);
        await(()->!session.busy && session.cleanupOutcome==PrivateLibrarySession.CleanupOutcome.REFUSED);
        layout(root,width);
        assertNotNull(text(screen.findViewById(R.id.library_cleanup_status),screen.getText(R.string.library_storage_error)));
        assertSame(PENDING,session.status);

        LocalStorage.refused=false;
        LocalStorage.next=EMPTY;
        LocalStorage.drain=new CountDownLatch(1);
        click(root,R.id.library_refresh);
        await(()->LocalStorage.sweeps.get()==4);
        layout(root,width);
        click(root,R.id.library_cancel);
        await(()->!session.busy && session.notice==PrivateLibrarySession.Notice.CANCELLED);
        LocalStorage.drain.countDown();
        assertSame(PENDING,session.status);
        assertEquals(PrivateLibrarySession.CleanupOutcome.NONE,session.cleanupOutcome);
        layout(root,width);

        LocalStorage.alive=false;
        click(root,R.id.library_refresh);
        layout(root,width);
        assertEquals(PrivateLibrarySession.State.UNAVAILABLE,session.state);
        assertEquals("Dead owner did not sweep",4,LocalStorage.sweeps.get());
        assertNull(screen.findViewById(R.id.library_retry_cleanup));
        assertNull(screen.findViewById(R.id.live_receive));
        assertNotNull(text(root,screen.getText(R.string.library_cleanup_error)));
        capture(screen,root,profile+"-unavailable",width);
        session.dismissWarning(PrivateLibrarySession.WarningScope.LIBRARY,R.string.library_warning_storage_title);
        ReflectionHelpers.callInstanceMethod(screen,"render");
        layout(root,width);
        assertNull(screen.findViewById(R.id.library_warning_row));
        final View status=screen.findViewById(R.id.library_cleanup_status);
        assertNotNull(text(status,screen.getText(R.string.library_cleanup_error)));
        if(zorro)assertTrue(drawable(status,screen.getDrawable(R.drawable.settings_zorro_warning)));
        assertTrue(screen.findViewById(R.id.library_back).isEnabled());
        capture(screen,root,profile+"-unavailable-dismissed",width);
    }

    private static void click(View root,int id){
        final View action=root.findViewById(id);
        assertNotNull(action);
        assertTrue(action.isEnabled() && action.performClick());
    }

    private static void await(BooleanSupplier done)throws InterruptedException{
        for(int i=0;i<300;i++){
            ShadowLooper.idleMainLooper();
            if(done.getAsBoolean())return;
            Thread.sleep(10);
        }
        fail("Library owner state did not settle");
    }

    private static void layout(View root,int width){
        for(int i=0;i<3;i++){
            root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(HEIGHT,View.MeasureSpec.EXACTLY));
            root.layout(0,0,width,HEIGHT);
            ShadowLooper.idleMainLooper();
        }
    }

    private static TextView text(View view,CharSequence value){
        if(view instanceof TextView text && normalize(text.getText()).equals(normalize(value)))return text;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            final var match=text(group.getChildAt(i),value);
            if(match!=null)return match;
        }
        return null;
    }
    private static String normalize(CharSequence value){
        return value.toString().replace("\u200b","").replace("\u2060","").replace('\u00a0',' ').replace('\u202f',' ').trim();
    }
    private static boolean drawable(View view,Drawable expected){
        if(view instanceof ImageView image && image.getDrawable()!=null
                && image.getDrawable().getConstantState()==expected.getConstantState())return true;
        if(view instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++)
            if(drawable(group.getChildAt(i),expected))return true;
        return false;
    }

    private static void capture(PrivateLibraryActivity screen,View root,String file,int width)throws Exception{
        final String destination=System.getProperty("purl.p071.implementation.library");
        if(destination==null)return;
        final var path=Files.createDirectories(Path.of(destination));
        final androidx.recyclerview.widget.RecyclerView rows=screen.findViewById(R.id.library_rows);
        rows.scrollBy(0,-HEIGHT*4);
        layout(root,width);
        save(screen,root,path.resolve(file+".png"),width);
        if(rows.canScrollVertically(1)){
            final View first=screen.findViewById(R.id.library_import);
            if(first!=null && width==624){
                final var position=new android.graphics.Rect();
                first.getDrawingRect(position);
                rows.offsetDescendantRectToMyCoords(first,position);
                rows.scrollBy(0,Math.max(0,position.top-16));
                layout(root,width);
                save(screen,root,path.resolve(file+"-actions.png"),width);
            }
            rows.scrollBy(0,HEIGHT*4);
            layout(root,width);
            save(screen,root,path.resolve(file+"-lower.png"),width);
        }
        rows.scrollBy(0,-HEIGHT*4);
        layout(root,width);
    }

    private static void save(PrivateLibraryActivity screen,View root,Path path,int width)throws IOException{
        final var bitmap=Bitmap.createBitmap(width,HEIGHT,Bitmap.Config.ARGB_8888);
        try{
            final var canvas=new Canvas(bitmap);
            canvas.drawColor(AppearanceResources.color(screen,R.attr.purlBackground));
            root.draw(canvas);
            try(final var stream=Files.newOutputStream(path)){
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,stream));
            }
        }finally{bitmap.recycle();}
    }
}
