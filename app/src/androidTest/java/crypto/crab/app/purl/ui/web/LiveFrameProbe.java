package crypto.crab.app.purl.ui.web;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.TextView;
import androidx.test.platform.app.InstrumentationRegistry;
import crypto.crab.app.purl.R;
import crypto.crab.app.purl.utils.DisplayBreaks;

/** One Direct receive. Local observations only. Never requests a draw or controls a transfer. */
final class LiveFrameProbe implements ViewTreeObserver.OnPreDrawListener {
    private final View root;
    private final PrivateLibrarySession session;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Sample offer=new Sample(),progress=new Sample(),terminal=new Sample(),cancel=new Sample();
    private final boolean cancelling;
    private final long stop=SystemClock.elapsedRealtime()+300_000;
    private long bytes;
    private boolean closed;
    private final Runnable observe=new Runnable(){
        @Override public void run(){
            if(closed || SystemClock.elapsedRealtime()>=stop)return;
            sample();
            main.postDelayed(this,16);
        }
    };

    LiveFrameProbe(PrivateLibraryActivity activity,PrivateLibrarySession session,boolean cancelling){
        root=activity.getWindow().getDecorView();
        this.session=session;
        this.cancelling=cancelling;
        root.getViewTreeObserver().addOnPreDrawListener(this);
        if(!cancelling)main.post(observe);
    }

    private static final class Sample {
        long start=-1;
        volatile long elapsed=-1;
        boolean submitted;
        void begin(){if(start<0)start=SystemClock.elapsedRealtime();}
        boolean pending(){return start>=0 && !submitted;}
        void submit(View root){
            if(!pending())return;
            submitted=true;
            root.getViewTreeObserver().registerFrameCommitCallback(()->elapsed=SystemClock.elapsedRealtime()-start);
        }
    }

    void beforeCancelClick(){cancel.begin();}

    private void sample(){
        if(cancelling)return;
        if(session.liveRunning && !session.liveOffer.isEmpty())offer.begin();
        long value=session.liveProgress;
        if(session.liveRunning && session.liveOfferDecided && value>0 && value<session.liveTotal && !progress.submitted){
            if(bytes!=value){bytes=value;progress.start=SystemClock.elapsedRealtime();}
        }
        if(!session.liveRunning && !session.busy && session.state==PrivateLibrarySession.State.OPAQUE)terminal.begin();
    }

    private boolean visible(View view,String text){
        if(!view.isShown() || view.getAlpha()==0)return false;
        if(view instanceof TextView label && text.contentEquals(label.getText()))
            return view.getGlobalVisibleRect(new android.graphics.Rect());
        if(view instanceof ViewGroup group)
            for(int i=0;i<group.getChildCount();i++)if(visible(group.getChildAt(i),text))return true;
        return false;
    }

    @Override public boolean onPreDraw(){
        if(closed || !root.isHardwareAccelerated() || !root.hasWindowFocus())return true;
        sample();
        var context=root.getContext();
        if(offer.pending() && session.liveRunning && !session.liveOffer.isEmpty()
                && (visible(root,context.getString(R.string.live_offer_title))
                || visible(root,context.getString(R.string.live_incoming_offer))))offer.submit(root);
        if(progress.pending() && session.liveRunning && session.liveProgress==bytes
                && visible(root,DisplayBreaks.text(context.getString(R.string.live_progress,bytes,session.liveTotal))))progress.submit(root);
        if(terminal.pending() && session.item!=null && visible(root,DisplayBreaks.text(context.getString(R.string.live_bytes,session.item.length()))))
            terminal.submit(root);
        if(cancel.pending() && !session.liveRunning && !session.busy && session.liveEnd==PrivateLibrarySession.LiveEnd.CANCELLED
                && visible(root,context.getString(R.string.library_cancelled)))cancel.submit(root);
        return true;
    }

    void finish(){
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            closed=true;
            main.removeCallbacks(observe);
            if(root.getViewTreeObserver().isAlive())root.getViewTreeObserver().removeOnPreDrawListener(this);
        });
        if(cancelling)report("click_to_cancel_result",cancel);
        else{report("offer",offer);report("partial_progress",progress);report("received_size",terminal);}
    }

    private static void report(String label,Sample sample){
        long ms=sample.elapsed;
        android.util.Log.i("LiveFrameProbe",label+" commit_ms="+(ms>=0 && ms<=300_000?Long.toString(ms):"missing"));
    }
}
