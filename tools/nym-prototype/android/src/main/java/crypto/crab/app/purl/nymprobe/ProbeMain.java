package crypto.crab.app.purl.nymprobe;

import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

final class ProbeMain {
    static <T> T call(Callable<T> action) throws Exception {
        if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("Main-thread reentry would block the original action");
        CountDownLatch done=new CountDownLatch(1);
        AtomicBoolean pending=new AtomicBoolean(true);
        AtomicReference<T> result=new AtomicReference<>();
        AtomicReference<Throwable> failure=new AtomicReference<>();
        new Handler(Looper.getMainLooper()).post(() -> {
            if(!pending.compareAndSet(true,false))return;
            try { result.set(action.call()); } catch(Throwable error) { failure.set(error); }
            finally { done.countDown(); }
        });
        if(!done.await(15,TimeUnit.SECONDS)) { pending.set(false); throw new IOException("Main action deadline; retain original ownership"); }
        if(failure.get()!=null)throw new IOException("Main action failed",failure.get());
        return result.get();
    }
    private ProbeMain() {}
}
