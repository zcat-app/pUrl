package crypto.crab.app.purl.live;

import android.content.Context;
import android.os.Process;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Additional pre-signal check for the opted-in, debuggable disposable guest only. */
public final class OwnedTransferFaultObservation {
    private OwnedTransferFaultObservation() { }

    public static long observe(Context context, int pid, UUID boot) throws IOException {
        if (pid<=0 || pid==Process.myPid() || boot==null) throw new IOException("Unresolved fixture worker");
        final var root="/proc/"+pid+"/";
        final var files=new String[]{"/proc/sys/kernel/random/boot_id",root+"cmdline",root+"status",root+"stat"};
        final var role=(context.getPackageName()+":live_transfer").getBytes(StandardCharsets.US_ASCII);
        return new OwnedProcessObserver(field->new FileInputStream(files[field]),pid,Process.myUid(),role,
                boot.toString().getBytes(StandardCharsets.US_ASCII),0).observe();
    }
}
