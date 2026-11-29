package crypto.crab.app.purl.ui.web;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ApplicationProvider;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.model.OwnedLibraryClient;
import crypto.crab.app.purl.tor.TorController;
import crypto.crab.app.purl.utils.Appearance;
import crypto.crab.app.purl.utils.SharedPreferencesUtils;
import crypto.crab.app.purl.utils.SharingServerConfig;
import okhttp3.OkHttpClient;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=36, application=Application.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LiveSenderReviewHostTest {
    private static final String CODE="106-bison-dragnet-hamlet-igloo-ratchet-tunnel";
    private static final String SENTINEL="clipboard before Copy";
    private static final OwnedLibraryClient.Item FILE=
        new OwnedLibraryClient.Item(11,OwnedLibraryClient.Kind.OPAQUE,32769,new byte[32]);

    @Test public void staleTorGenerationBlocksRenderedCopyBeforeTheWorkerPoll() throws Exception {
        for(final var skin:Appearance.Skin.values())try(final var view=new SenderView(skin)){
            final var controller=TorController.get(view.activity);
            final var current=field(TorController.class,"current");
            final var original=controller.snapshot();
            final var endpoint=new InetSocketAddress("127.0.0.1",9050);
            try{
                final var ready=new OkHttpClient.Builder().proxy(new Proxy(Proxy.Type.SOCKS,endpoint)).build();
                current.set(controller,readySnapshot(11,ready,endpoint));
                view.session.liveTor=true;
                view.session.liveReady=controller.requireReadyRoute();
                final var copy=view.showCode();
                assertTrue(copy.performClick());
                assertEquals(CODE,view.clipboardText());
                view.seedClipboard();
                // Same client and endpoint, new readiness generation. The old displayed control
                // is still attached and no session poll has run since the route changed.
                current.set(controller,readySnapshot(12,ready,endpoint));
                assertTrue(controller.requireReadyRoute().isCurrent());
                assertFalse(view.session.liveReady.isCurrent());
                assertTrue(copy.isAttachedToWindow());
                assertTrue(copy.performClick());
                view.layout();
                assertEquals(SENTINEL,view.clipboardText());
                assertNull(view.activity.findViewById(R.id.live_copy_code_status));
                assertNull(view.activity.findViewById(R.id.live_copy_code));
                assertTrue(view.session.liveRunning);
                assertFalse(view.session.liveCancel);
            }finally{current.set(controller,original);}
        }
    }

    @Test public void terminalOutcomeWithdrawsCodeWhileOriginalRetirementIsHeld() throws Exception {
        for(final var skin:Appearance.Skin.values())try(final var view=new SenderView(skin)){
            final var copy=view.showCode();
            view.seedClipboard();
            final var observe=PrivateLibrarySession.class.getDeclaredMethod(
                "observeSenderCode",OwnedLibraryClient.LiveFacts.class,long.class);
            observe.setAccessible(true);
            // Inject the worker reply consumed in the real wait loop. In particular, the
            // outcome is known while result/retirement are zero and no payload has moved.
            observe.invoke(view.session,view.facts(2,""),view.session.actionGeneration());
            // Later pending observations cannot republish a code for this operation.
            observe.invoke(view.session,view.facts(0,CODE),view.session.actionGeneration());
            assertTrue(copy.isAttachedToWindow());
            assertTrue(copy.performClick());
            view.layout();
            assertEquals(SENTINEL,view.clipboardText());
            assertNull(view.activity.findViewById(R.id.live_copy_code_status));
            assertNull(view.activity.findViewById(R.id.live_copy_code));
            assertEquals("",view.session.liveCode);
            assertTrue(view.session.liveRunning);
            assertTrue(view.session.busy);
            assertFalse(view.session.liveTransportRetired);
            assertEquals(0,view.session.liveProgress);
        }
    }

    @Test public void cancelledSaveAndReturningFromCancelledResendUseDifferentMessages() throws Exception {
        for(final var skin:Appearance.Skin.values())try(final var view=new SenderView(skin)){
            final var session=view.session;
            session.state=PrivateLibrarySession.State.OPAQUE;
            view.render();
            session.openLive(false);
            session.liveRunning=true;
            session.cancel();
            assertEquals(PrivateLibrarySession.LiveEnd.CANCELLED,session.liveEnd);
            // Model the completed worker retirement, then use the real Close control.
            session.liveRunning=false;
            session.liveDone=true;
            session.notice=PrivateLibrarySession.Notice.CANCELLED;
            view.render();
            final View close=view.activity.findViewById(R.id.live_back);
            assertNotNull(close);
            assertTrue(close.performClick());
            view.layout();
            assertEquals(PrivateLibrarySession.State.OPAQUE,session.state);
            assertSame(FILE,session.item);
            final var ordinary=view.notice();
            assertTrue(ordinary.contains(view.activity.getString(R.string.library_cancelled)));
            assertFalse(ordinary.contains(view.activity.getString(R.string.live_copy_cancelled_detail)));

            final var worker=(ThreadPoolExecutor)field(PrivateLibrarySession.class,"worker").get(session);
            final var waiting=new CountDownLatch(1);
            final var release=new CountDownLatch(1);
            worker.execute(()->{
                waiting.countDown();
                while(release.getCount()!=0){
                    try{release.await();}
                    catch(InterruptedException cancelled){/* Hold the controlled save preflight until the test has tapped Cancel. */}
                }
            });
            try{
                assertTrue(waiting.await(5,TimeUnit.SECONDS));
                // Uses the actual export operation and cancellation path. No provider is opened
                // by this host fixture. The device export test separately exercises an open stream.
                session.exportOpaque(Uri.parse("content://synthetic.example/tree/folder"));
                assertEquals(PrivateLibrarySession.State.WORKING,session.state);
                view.layout();
                final View cancel=view.activity.findViewById(R.id.library_cancel);
                assertNotNull(cancel);
                assertTrue(cancel.performClick());
            }finally{release.countDown();}
            await(()->!session.busy);
            view.layout();
            assertEquals(PrivateLibrarySession.State.OPAQUE,session.state);
            assertEquals(PrivateLibrarySession.Notice.COPY_CANCELLED,session.notice);
            assertSame(FILE,session.item);
            assertTrue(view.tapWarning(view.content,R.string.live_copy_cancelled).isShowing());
            final var shown=org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertTrue(SenderView.text(shown.getWindow().getDecorView()).contains(view.activity.getString(R.string.live_copy_cancelled_detail)));
        }
    }

    @Test public void dismissedWarningFollowsTheDecisionAcrossRebinds() throws Exception {
        for(final var skin:Appearance.Skin.values())try(final var view=new SenderView(skin)){
            testReview(view);
            testOffer(view);
        }
    }

    @Test public void warningAppearanceAtNormalAndLargeText() throws Exception {
        for(final var skin:Appearance.Skin.values())for(final var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))
            for(final boolean large:List.of(false,true))try(final var view=new SenderView(skin,mode,large,"en")){
                testLibrary(view);
                testReview(view);
                testOffer(view);
                testReceived(view);
                testCodeReady(view);
            }
        for(final var skin:Appearance.Skin.values())for(final String locale:List.of("cs","es","ru")){
            try(final var view=new SenderView(skin,Appearance.Mode.DARK,true,locale)){
                testLibrary(view);testReview(view);testOffer(view);testReceived(view);
            }
            if(locale.equals("es"))try(final var view=new SenderView(skin,Appearance.Mode.DARK,false,locale)){
                testLibrary(view);testReview(view);testOffer(view);testReceived(view);
            }
        }
    }

    @Test public void confirmationScreensAtBothScales() throws Exception {
        for(final var skin:Appearance.Skin.values())for(final var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))
            for(final boolean large:List.of(false,true)){
                captureConfirmation(skin,mode,large,true,false);
                captureConfirmation(skin,mode,large,true,true);
                captureConfirmation(skin,mode,large,false,true);
            }
    }

    private static void captureConfirmation(Appearance.Skin skin,Appearance.Mode mode,boolean large,
            boolean receive,boolean fromSettings) throws Exception {
        try(final var view=new SenderView(skin,mode,large,"en")){
            final var session=view.session;
            session.state=PrivateLibrarySession.State.LIVE;
            session.liveReceive=receive;
            session.liveCode=receive?CODE:"";
            session.liveTotal=receive?0:FILE.length();
            session.liveFileName="field-notes.zip";
            session.liveServers=SharingServerConfig.official();
            view.render();
            if(fromSettings){
                assertTrue(view.content.findViewById(R.id.live_transfer_settings).performClick());
                view.layout();
                assertTrue(session.transferSettingsOpen);
                assertTrue(view.content.findViewById(R.id.live_back).performClick());
                view.layout();
            }
            final var review=view.content.findViewById(R.id.live_start);
            assertFalse(review.isEnabled());
            final var consent=(android.widget.CheckBox)view.content.findViewById(R.id.live_consent);
            consent.performClick();
            assertTrue(consent.isChecked());
            assertTrue(review.isEnabled());
            assertTrue(review.performClick());
            final var dialog=view.dialog("confirmation");
            final String name=fromSettings?(receive?"settings-receive":"settings-send"):"receive-review";
            view.capture(name,dialog);
            final var decor=view.layoutDialog(dialog);
            final View custom=decor.findViewById(androidx.appcompat.R.id.custom);
            assertTrue(custom instanceof ViewGroup);
            final var scroll=(android.widget.ScrollView)((ViewGroup)custom).getChildAt(0);
            scroll.scrollTo(0,scroll.getChildAt(0).getHeight());
            view.capture(name+"-warnings",dialog);
            final var row=(LibraryWarnings)decor.findViewById(R.id.library_warning_row);
            assertNotNull(row);
            final int count=receive?3:2;
            assertEquals(count,row.getAdapter().getItemCount());
            final String displayed=SenderView.text(decor);
            assertTrue(displayed.contains(view.activity.getString(R.string.library_warning_relay_certificate)));
            assertFalse(displayed.contains(view.activity.getString(R.string.live_server_notice)));
            if(receive){
                assertTrue(displayed.contains(view.activity.getString(R.string.library_warning_code_access)));
                assertFalse(displayed.contains(view.activity.getString(R.string.live_notice)));
            }

            row.scrollToPosition(count-1);
            view.layoutDialog(dialog);
            final var server=view.tapWarning(decor,R.string.library_warning_server_security);
            assertTrue(SenderView.text(server.getWindow().getDecorView()).contains(
                view.activity.getString(R.string.live_server_notice)));
            view.capture(name+"-server-details",server);
            assertTrue(server.findViewById(R.id.library_warning_close_action).performClick());
            ShadowLooper.idleMainLooper();
            assertEquals(count,row.getAdapter().getItemCount());
            view.press(view.tapWarning(decor,R.string.library_warning_server_security),android.content.DialogInterface.BUTTON_NEUTRAL);
            assertEquals(count-1,row.getAdapter().getItemCount());
            assertTrue(SenderView.text(decor).contains(view.activity.getString(R.string.library_warning_relay_certificate)));

            if(receive){
                row.scrollToPosition(1);
                view.layoutDialog(dialog);
                final var code=view.tapWarning(decor,R.string.library_warning_private_code);
                assertTrue(SenderView.text(code.getWindow().getDecorView()).contains(view.activity.getString(R.string.live_notice)));
                view.capture(name+"-code-details",code);
                view.press(code,android.content.DialogInterface.BUTTON_NEUTRAL);
                row.scrollToPosition(0);
                view.layoutDialog(dialog);
                view.press(view.tapWarning(decor,R.string.live_receive_scan_title),android.content.DialogInterface.BUTTON_NEUTRAL);
                final var retained=decor.findViewById(R.id.library_retained_scan_status);
                assertEquals(View.VISIBLE,retained.getVisibility());
                assertEquals(view.activity.getText(R.string.live_receive_review_scan_status),((TextView)retained).getText());
                assertEquals(0,row.getAdapter().getItemCount());
            }
            view.capture(name+"-dismissed",dialog);
            assertFalse(session.liveRunning);
            view.press(dialog,android.content.DialogInterface.BUTTON_NEGATIVE);
            if(receive){
                assertTrue(view.content.findViewById(R.id.live_start).performClick());
                final var reopened=view.dialog("confirmation");
                assertNull(view.layoutDialog(reopened).findViewById(R.id.library_warning_row));
                view.press(reopened,android.content.DialogInterface.BUTTON_NEGATIVE);
                ((android.widget.EditText)view.content.findViewById(R.id.live_code)).setText(CODE.replace("106-","107-"));
                assertTrue(view.content.findViewById(R.id.live_start).performClick());
                final var fresh=view.dialog("confirmation");
                final var restored=(LibraryWarnings)view.layoutDialog(fresh).findViewById(R.id.library_warning_row);
                assertNotNull(restored);
                assertEquals(count,restored.getAdapter().getItemCount());
                view.press(fresh,android.content.DialogInterface.BUTTON_NEGATIVE);
            }
        }
    }

    private static void testLibrary(SenderView view) throws Exception {
        view.session.state=PrivateLibrarySession.State.LIBRARY;
        view.session.recoveredDecision=true;
        view.render();
        final var row=(LibraryWarnings)view.content.findViewById(R.id.library_warning_row);
        assertNotNull(row);
        assertSame(view.content.findViewById(R.id.library_rows).getParent(),row.getParent());
        assertEquals(2,row.getAdapter().getItemCount());
        assertTrue(row.canScrollHorizontally(1));
        view.capture("library",null);
        final var details=view.tapWarning(view.content,R.string.library_warning_lost_title);
        view.capture("library-dialog",details);
        view.press(details,android.content.DialogInterface.BUTTON_NEUTRAL);
        assertEquals(1,row.getAdapter().getItemCount());
        view.session.recoveredDecision=false;
        view.advance();
    }

    private static void testReview(SenderView view) throws Exception {
        final var s=view.session;
        s.state=PrivateLibrarySession.State.LIVE;
        s.item=FILE;
        s.liveFileName="synthetic.bin";
        s.liveReceive=false;s.busy=false;s.liveRunning=false;s.liveConsent=false;s.liveDone=false;
        s.liveTotal=FILE.length();
        s.liveServers=crypto.crab.app.purl.utils.SharingServerConfig.official();
        view.render();
        assertTrue(SenderView.text(view.content).contains(view.activity.getString(R.string.live_received_send_guidance)));
        final var open=view.content.findViewById(R.id.live_start);
        assertNotNull(open);
        assertFalse(open.isEnabled());
        view.capture("send-setup-received",null);
        final var consent=(android.widget.CheckBox)view.content.findViewById(R.id.live_consent);
        assertFalse(consent.isChecked());
        consent.performClick();
        assertTrue(consent.isChecked());
        assertTrue(s.liveConsent);
        assertTrue(open.isEnabled());
        s.liveFileName="Weekend-maps.zip";
        assertTrue(open.performClick());
        final var review=view.dialog("confirmation");
        final View decor=view.layoutDialog(review);
        final String facts=SenderView.text(decor);
        assertTrue(facts.contains("Weekend-maps.zip"));
        assertTrue(facts.contains(s.liveServers.mailboxUrl()));
        assertTrue(facts.contains(s.liveServers.fileRelay().host()+":"+s.liveServers.fileRelay().port()));
        assertNotNull(decor.findViewById(R.id.live_review_file_scan_status));
        view.capture("review-send",review);
        final var details=view.tapWarning(decor,R.string.live_review_scan_title);
        view.capture("review-send-dialog",details);
        view.press(details,android.content.DialogInterface.BUTTON_NEUTRAL);
        assertTrue(review.isShowing());
        assertNotNull(decor.findViewById(R.id.live_review_file_scan_status));
        assertNull(warning(decor,R.string.live_review_scan_title));
        assertTrue(s.liveConsent);
        assertFalse(s.liveRunning);
        view.capture("review-send-dismissed",review);
        view.press(review,android.content.DialogInterface.BUTTON_NEGATIVE);
        view.advance(); // Raw re-preparation can advance the worker generation for the same file.
        view.recreate();
        assertTrue(view.content.findViewById(R.id.live_start).performClick());
        final var reopened=view.dialog("confirmation");
        assertNull(warning(view.layoutDialog(reopened),R.string.live_review_scan_title));
        view.press(reopened,android.content.DialogInterface.BUTTON_NEGATIVE);
        view.advance();
        s.liveFileName="field-notes.txt";
        s.item=new OwnedLibraryClient.Item(FILE.id()+1,FILE.kind(),4096,FILE.digest());
        s.liveTotal=s.item.length();
        view.render();
        assertTrue(view.content.findViewById(R.id.live_start).performClick());
        final var next=view.dialog("confirmation");
        assertNotNull(warning(view.layoutDialog(next),R.string.live_review_scan_title));
        view.capture("review-send-fresh",next);
        view.press(next,android.content.DialogInterface.BUTTON_NEGATIVE);
        s.item=FILE;
        view.advance();
    }

    private static void testOffer(SenderView view) throws Exception {
        final var s=view.session;
        s.state=PrivateLibrarySession.State.LIVE;
        s.liveReceive=true;s.liveRunning=s.busy=true;s.liveOfferDecided=false;s.liveDone=false;
        s.liveTotal=FILE.length();s.liveOffer="synthetic.bin";
        s.liveDeadline=SystemClock.elapsedRealtime()+60_000;
        s.liveServers=crypto.crab.app.purl.utils.SharingServerConfig.official();
        view.render();
        final var accept=view.content.findViewById(R.id.live_accept);
        final var decline=view.content.findViewById(R.id.live_decline);
        assertNotNull(accept);assertNotNull(decline);
        if(view.large){
            final var first=new int[2];final var second=new int[2];
            accept.getLocationOnScreen(first);decline.getLocationOnScreen(second);
            assertTrue(first[1]+accept.getHeight()<=second[1]);
            assertTrue(second[1]+decline.getHeight()<=view.height);
        }
        final var sessionDetails=view.content.findViewById(R.id.live_offer_session_details);
        assertEquals(view.activity.getString(R.string.design_disclosure_expanded),sessionDetails.getStateDescription());
        assertTrue(sessionDetails.performClick());
        assertEquals(view.activity.getString(R.string.design_disclosure_collapsed),sessionDetails.getStateDescription());
        assertTrue(sessionDetails.performClick());
        view.capture("incoming-offer",null);
        final var details=view.tapWarning(view.content,R.string.live_received_scan_title);
        view.capture("incoming-offer-dialog",details);
        view.render();
        assertTrue(details.isShowing());
        view.press(details,android.content.DialogInterface.BUTTON_NEUTRAL);
        assertFalse(s.liveOfferDecided);
        assertNotNull(view.content.findViewById(R.id.live_offer_not_scanned));
        assertNull(warning(view.content,R.string.live_received_scan_title));
        view.render();
        assertNull(warning(view.content,R.string.live_received_scan_title));
        view.recreate();
        assertNotNull(view.content.findViewById(R.id.live_offer_not_scanned));
        assertNull(warning(view.content,R.string.live_received_scan_title));
        view.capture("incoming-offer-dismissed",null);
        view.advance();
        view.render();
        assertNotNull(warning(view.content,R.string.live_received_scan_title));
        view.capture("incoming-offer-fresh",null);
        s.liveRunning=s.busy=false;s.liveOffer="";
        view.advance();
    }

    private static void testReceived(SenderView view) throws Exception {
        view.session.state=PrivateLibrarySession.State.OPAQUE;
        view.session.liveFileName="synthetic.bin";
        view.session.notice=PrivateLibrarySession.Notice.COPY_CANCELLED;
        view.render();
        final var row=(LibraryWarnings)view.content.findViewById(R.id.library_warning_row);
        assertEquals(2,row.getAdapter().getItemCount());
        assertNotNull(view.content.findViewById(R.id.library_limits));
        view.capture("received-file",null);
        if(view.large && view.profile.startsWith("zorro") && view.profile.endsWith("-en")){
            final View close=view.content.findViewById(R.id.library_received_close);
            final View dock=view.content.findViewById(R.id.library_pinned_bar);
            final var action=new int[2];
            final var footer=new int[2];
            close.getLocationOnScreen(action);dock.getLocationOnScreen(footer);
            assertTrue(view.profile+" Close bottom="+(action[1]+close.getHeight())+" footer top="+footer[1],
                action[1]+close.getHeight()<=footer[1]);
        }
        final var details=view.tapWarning(view.content,R.string.live_copy_cancelled);
        view.capture("received-file-dialog",details);
        assertTrue(SenderView.text(details.getWindow().getDecorView()).contains(view.activity.getString(R.string.live_copy_cancelled_detail)));
        view.press(details,android.content.DialogInterface.BUTTON_NEUTRAL);
        assertEquals(1,row.getAdapter().getItemCount());
        final var scan=view.tapWarning(view.content,R.string.live_received_scan_title);
        view.press(scan,android.content.DialogInterface.BUTTON_NEUTRAL);
        assertEquals(0,row.getAdapter().getItemCount());
        assertEquals(View.VISIBLE,view.content.findViewById(R.id.library_retained_scan_status).getVisibility());
        view.capture("received-file-scan-dismissed",null);
    }

    private static void testCodeReady(SenderView view) throws Exception {
        final var pair=SharingServerConfig.custom("wss://mailbox.example.test:8443/wormhole/v1","2001:db8::18","4401");
        final var previous=SharedPreferencesUtils.getSharingServerConfig(view.activity);
        view.session.liveServers=pair;
        view.session.liveFileName="synthetic.bin";
        view.session.liveReceive=false;
        view.session.notice=PrivateLibrarySession.Notice.NONE;
        view.advance();
        final View copy=view.showCode();
        final var expiry=(TextView)view.content.findViewById(R.id.live_expiry);
        assertNotNull(expiry);
        assertTrue(expiry.isShown());
        assertNotNull(view.content.findViewById(R.id.library_cancel));
        view.capture("code-ready",null);
        assertTrue(copy.performClick());
        assertEquals(CODE,view.clipboardText());
        view.layout();
        final var feedback=(TextView)view.content.findViewById(R.id.live_copy_code_status);
        assertTrue(feedback.isShown());
        assertEquals(view.activity.getString(R.string.live_code_copied),feedback.getText().toString());
        view.capture("code-ready-copied",null);

        final View readyDetails=view.content.findViewById(R.id.live_code_ready_details);
        assertNotNull(readyDetails);
        assertEquals(view.activity.getString(R.string.design_disclosure_collapsed),readyDetails.getStateDescription());
        assertTrue(readyDetails.performClick());
        view.layout();
        final var rows=(androidx.recyclerview.widget.RecyclerView)view.content.findViewById(R.id.library_rows);
        rows.scrollBy(0,view.height*3);
        view.layout();
        final int scroll=rows.computeVerticalScrollOffset();
        final String initialExpiry=expiry.getText().toString();
        try{
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(view.activity,pair));
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(view.activity,SharingServerConfig.official()));
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(7));
            view.render();
            assertNotEquals(initialExpiry,expiry.getText().toString());
            final long remaining=(view.session.liveAbsoluteDeadline-SystemClock.elapsedRealtime()+999)/1000;
            assertEquals(view.activity.getString(R.string.live_expiry,remaining),expiry.getText().toString());
            assertSame(copy,view.content.findViewById(R.id.live_copy_code));
            assertSame(feedback,view.content.findViewById(R.id.live_copy_code_status));
            assertEquals(view.activity.getString(R.string.live_code_copied),feedback.getText().toString());
            assertEquals(scroll,rows.computeVerticalScrollOffset());
            final String facts=SenderView.text(view.content.findViewById(R.id.live_servers_open))
                .replace("\u200b","").replace("\u2060","");
            assertTrue(facts,facts.contains(pair.mailboxUrl()));
            assertTrue(facts,facts.contains("[2001:db8::18]:4401"));
            view.capture("code-ready-details",null);
            assertTrue(readyDetails.performClick());
        }finally{
            assertTrue(SharedPreferencesUtils.setSharingServerConfig(view.activity,previous));
        }
        view.session.liveProgress=1;
        view.render();
        assertNull(view.content.findViewById(R.id.live_copy_code));
        final View details=view.content.findViewById(R.id.live_code_ready_details);
        assertNotNull(details);
        assertEquals(view.activity.getString(R.string.design_disclosure_collapsed),details.getStateDescription());
        assertTrue(details.performClick());
        view.layout();
        view.capture("active-send-details",null);
        final var dialog=view.tapWarning(view.content,R.string.live_received_scan_title);
        final var dismiss=(android.widget.Button)dialog.findViewById(R.id.library_warning_dismiss_action);
        final var close=(android.widget.Button)dialog.findViewById(R.id.library_warning_close_action);
        assertNotNull(dismiss);
        assertEquals(android.view.Gravity.CENTER,dismiss.getGravity());
        assertEquals(android.view.Gravity.CENTER,close.getGravity());
        if(dismiss.getTop()==close.getTop())assertEquals(dismiss.getHeight(),close.getHeight());
        view.capture("active-send-warning",dialog);
        view.press(dialog,android.content.DialogInterface.BUTTON_NEUTRAL);
        assertEquals(View.VISIBLE,view.content.findViewById(R.id.library_retained_scan_status).getVisibility());
        assertFalse(view.session.warningDismissed(PrivateLibrarySession.WarningScope.TRANSFER_RESULT,R.string.live_received_scan_title));
        view.capture("active-send-scan-dismissed",null);
    }

    @Test public void transferResultWarningDetailsAndClose() throws Exception {
        for(final var skin:Appearance.Skin.values())for(final var mode:List.of(Appearance.Mode.LIGHT,Appearance.Mode.DARK))
            for(final boolean large:List.of(false,true)){
                final String locale=mode==Appearance.Mode.LIGHT?"en":!large?"es":skin==Appearance.Skin.ZORRO?"cs":"ru";
                try(final var view=new SenderView(skin,mode,large,locale)){testTransferResult(view);}
            }
    }

    private static void testTransferResult(SenderView view) throws Exception {
        final var session=view.session;
        session.state=PrivateLibrarySession.State.LIVE;
        session.liveReceive=true;
        session.liveDone=true;
        session.liveEnd=PrivateLibrarySession.LiveEnd.ACK;
        field(PrivateLibrarySession.class,"liveReturn").set(session,PrivateLibrarySession.State.LIBRARY);
        view.render();
        final var row=(LibraryWarnings)view.content.findViewById(R.id.library_warning_row);
        assertEquals(3,row.getAdapter().getItemCount());
        for(final int[] warning:new int[][]{
            {R.string.library_warning_server_security,R.string.live_server_notice},
            {R.string.library_warning_private_code,R.string.live_notice}
        }){
            row.focusCard(warning[0]);
            view.layout();
            final var dialog=view.tapWarning(view.content,warning[0]);
            assertTrue(SenderView.text(dialog.getWindow().getDecorView()).contains(view.activity.getString(warning[1])));
            view.capture(warning[0]==R.string.library_warning_server_security?"result-server-security":"result-private-code",dialog);
            view.press(dialog,android.content.DialogInterface.BUTTON_NEUTRAL);
        }
        assertEquals(1,row.getAdapter().getItemCount());
        view.press(view.tapWarning(view.content,R.string.live_received_scan_title),android.content.DialogInterface.BUTTON_NEUTRAL);
        assertEquals(View.VISIBLE,view.content.findViewById(R.id.library_retained_scan_status).getVisibility());
        assertTrue(SenderView.text(view.content).contains(view.activity.getString(R.string.live_ack)));
        assertTrue(view.content.findViewById(R.id.live_back).performClick());
        assertEquals(PrivateLibrarySession.State.LIBRARY,session.state);
    }

    private static View warning(View root,int title){
        if(root.getVisibility()!=View.VISIBLE)return null;
        if(Integer.valueOf(title).equals(root.getTag(R.id.library_warning_title)))return root;
        if(root instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            final var child=warning(group.getChildAt(i),title);
            if(child!=null)return child;
        }
        return null;
    }

    private static TorController.Snapshot readySnapshot(long generation,OkHttpClient client,
            InetSocketAddress endpoint) throws Exception {
        final var constructor=TorController.Snapshot.class.getDeclaredConstructor(TorController.State.class,
            TorController.Failure.class,long.class,long.class,OkHttpClient.class,InetSocketAddress.class);
        constructor.setAccessible(true);
        return constructor.newInstance(TorController.State.READY,null,generation,
            SystemClock.elapsedRealtime(),client,endpoint);
    }

    private static Field field(Class<?> owner,String name)throws Exception{
        final var field=owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void await(BooleanSupplier condition)throws InterruptedException{
        for(int attempt=0;attempt<300&&!condition.getAsBoolean();attempt++){
            ShadowLooper.idleMainLooper();
            Thread.sleep(10);
        }
        assertTrue(condition.getAsBoolean());
    }

    private static final class SenderView implements AutoCloseable {
        final ActivityController<PrivateLibraryActivity> controller;
        PrivateLibraryActivity activity;
        final PrivateLibrarySession session;
        View content;
        private final ClipboardManager clipboard;
        final int width,height=1782;
        final boolean large;
        final String profile;

        SenderView(Appearance.Skin skin)throws Exception{this(skin,Appearance.Mode.LIGHT,false,"en");}

        SenderView(Appearance.Skin skin,Appearance.Mode mode,boolean large,String locale)throws Exception{
            this.large=large;
            width=(large?312:411)*2;
            profile=skin.name().toLowerCase(java.util.Locale.ROOT)+"-"+(large?200:100)+"-"+mode.name().toLowerCase(java.util.Locale.ROOT)+"-"+locale;
            final var app=ApplicationProvider.<Application>getApplicationContext();
            assertTrue(SharedPreferencesUtils.setAppLanguage(app,locale));
            assertTrue(SharedPreferencesUtils.updateAppearance(app,
                ignored->Appearance.defaults().select(skin).mode(mode)));
            RuntimeEnvironment.setQualifiers(locale+"-w"+(width/2)+"dp-h891dp-port-"+(mode==Appearance.Mode.DARK?"night":"notnight")+"-xhdpi");
            RuntimeEnvironment.setFontScale(large?2:1);
            final var owner=field(PrivateLibraryActivity.class,"session");
            ActivityController<PrivateLibraryActivity> created=null;
            PrivateLibrarySession acquired=null;
            for(int attempt=0;attempt<300&&acquired==null;attempt++){
                created=Robolectric.buildActivity(PrivateLibraryActivity.class,new Intent(app,PrivateLibraryActivity.class)).setup();
                acquired=(PrivateLibrarySession)owner.get(created.get());
                if(acquired==null){created.pause().stop().destroy();ShadowLooper.idleMainLooper();Thread.sleep(10);}
            }
            assertNotNull(acquired);
            controller=created;activity=controller.get();session=acquired;
            await(()->session.state==PrivateLibrarySession.State.UNAVAILABLE);
            session.items=List.of();session.item=FILE;session.notice=PrivateLibrarySession.Notice.NONE;
            content=activity.findViewById(android.R.id.content);
            clipboard=app.getSystemService(ClipboardManager.class);
        }

        View showCode()throws Exception{
            session.state=PrivateLibrarySession.State.LIVE;
            session.busy=session.liveRunning=true;
            session.liveTotal=FILE.length();
            session.liveAbsoluteDeadline=session.liveDeadline=SystemClock.elapsedRealtime()+120_000;
            session.liveCode=CODE;
            render();
            final View copy=content.findViewById(R.id.live_copy_code);
            assertNotNull(copy);
            return copy;
        }

        OwnedLibraryClient.LiveFacts facts(int outcome,String code){
            return new OwnedLibraryClient.LiveFacts(true,false,outcome,false,0,FILE.length(),code,"",
                session.liveAbsoluteDeadline,0);
        }

        void render()throws Exception{
            final var render=PrivateLibraryActivity.class.getDeclaredMethod("render");
            render.setAccessible(true);
            render.invoke(activity);
            layout();
        }

        void layout(){
            for(int pass=0;pass<2;pass++){
                content.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
                content.layout(0,0,width,height);
                ShadowLooper.idleMainLooper();
            }
        }

        void recreate() throws Exception{
            controller.recreate();
            activity=controller.get();
            content=activity.findViewById(android.R.id.content);
            assertSame(session,field(PrivateLibraryActivity.class,"session").get(activity));
            layout();
        }

        void advance() throws Exception{
            final var generation=field(PrivateLibrarySession.class,"generation");
            generation.setLong(session,session.actionGeneration()+1);
        }
        androidx.appcompat.app.AlertDialog dialog(String name) throws Exception{
            ShadowLooper.idleMainLooper();
            final var result=(androidx.appcompat.app.AlertDialog)field(PrivateLibraryActivity.class,name).get(activity);
            assertNotNull(result);
            assertTrue(result.isShowing());
            return result;
        }
        View layoutDialog(androidx.appcompat.app.AlertDialog dialog){
            final var decor=dialog.getWindow().getDecorView();
            decor.measure(View.MeasureSpec.makeMeasureSpec(width-64,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.AT_MOST));
            decor.layout(0,0,decor.getMeasuredWidth(),decor.getMeasuredHeight());
            return decor;
        }
        androidx.appcompat.app.AlertDialog tapWarning(View root,int title) throws Exception{
            final var card=warning(root,title);
            assertNotNull("attached warning "+activity.getString(title),card);
            assertTrue(card.performClick());
            final var dialog=dialog("warningDialog");
            final var decor=layoutDialog(dialog);
            final var close=decor.findViewById(R.id.library_warning_close_action);
            final var dismiss=decor.findViewById(R.id.library_warning_dismiss_action);
            assertNotNull(close);
            assertTrue(close.getHeight()>=96);
            if(dismiss!=null && profile.endsWith("-en"))assertEquals(close.getTop(),dismiss.getTop());
            return dialog;
        }
        void press(androidx.appcompat.app.AlertDialog dialog,int which){
            final View action=which==android.content.DialogInterface.BUTTON_NEUTRAL
                ?dialog.findViewById(R.id.library_warning_dismiss_action):dialog.getButton(which);
            assertNotNull(action);
            assertTrue(action.performClick());
            ShadowLooper.idleMainLooper();
            layout();
        }
        void capture(String name,androidx.appcompat.app.AlertDialog dialog) throws Exception{
            final String output=System.getProperty("purl.warning.captures");
            if(output==null)return;
            final var directory=java.nio.file.Path.of(output,profile);
            java.nio.file.Files.createDirectories(directory);
            final var bitmap=android.graphics.Bitmap.createBitmap(width,height,android.graphics.Bitmap.Config.ARGB_8888);
            final var canvas=new android.graphics.Canvas(bitmap);
            canvas.drawColor(crypto.crab.app.purl.utils.AppearanceResources.color(activity,R.attr.purlBackground));
            content.draw(canvas);
            if(dialog!=null){
                final var underneath=(androidx.appcompat.app.AlertDialog)field(PrivateLibraryActivity.class,"confirmation").get(activity);
                if(underneath!=null && underneath!=dialog && underneath.isShowing())drawDialog(canvas,underneath);
                drawDialog(canvas,dialog);
            }
            try(var outputStream=java.nio.file.Files.newOutputStream(directory.resolve(name+".png"))){
                assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,outputStream));
            }finally{bitmap.recycle();}
        }

        private void drawDialog(android.graphics.Canvas canvas,androidx.appcompat.app.AlertDialog dialog){
            final var decor=layoutDialog(dialog);
            canvas.drawColor(0x99000000);
            canvas.save();
            canvas.translate(32,Math.max(0,(height-decor.getHeight())/2f));
            decor.draw(canvas);
            canvas.restore();
        }

        void seedClipboard(){clipboard.setPrimaryClip(ClipData.newPlainText("test",SENTINEL));}
        String clipboardText(){return clipboard.getPrimaryClip().getItemAt(0).getText().toString();}

        String notice(){
            final View status=content.findViewById(R.id.library_info);
            assertNotNull(status);
            return text(status);
        }

        private static String text(View view){
            if(view instanceof TextView label)return label.getText().toString().replace("\u200b","");
            final var out=new StringBuilder();
            if(view instanceof ViewGroup group)
                for(int i=0;i<group.getChildCount();i++)out.append(text(group.getChildAt(i)));
            return out.toString();
        }

        @Override public void close(){
            clipboard.clearPrimaryClip();
            session.liveRunning=false;session.busy=false;session.liveCode="";session.liveOffer="";
            session.item=null;session.state=PrivateLibrarySession.State.UNAVAILABLE;
            controller.pause().stop().destroy();
        }
    }
}
