package crypto.crab.app.purl.utils;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.PersistableBundle;
import android.widget.Toast;

import java.util.function.Consumer;
import java.util.function.Supplier;

import crypto.crab.app.purl.R;

/** One explicit exact write. Even a normal return cannot attest to the system clipboard contents. */
public final class LinkCopy {
    private LinkCopy() { }

    public static void copy(Context context, String exact) {
        final int result = write(exact, () -> {
            final var service = context.getSystemService(ClipboardManager.class);
            return service == null ? null : service::setPrimaryClip;
        });
        if (result == R.string.url_copied_private && android.os.Build.VERSION.SDK_INT >= 33) return;
        Toast.makeText(context, result, result == R.string.url_copied_private
                ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
    }

    static int write(String exact, Supplier<Consumer<ClipData>> resolve) {
        final Consumer<ClipData> sink;
        final ClipData clip;
        try {
            sink = resolve.get();
            if (sink == null) return R.string.link_copy_unavailable;
            clip = ClipData.newPlainText("text", exact);
            final var extras = new PersistableBundle();
            // Compatibility spelling of ClipDescription.EXTRA_IS_SENSITIVE, including pre-33 hosts.
            extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
            clip.getDescription().setExtras(extras);
        } catch (RuntimeException unavailable) { return R.string.link_copy_unavailable; }
        try {
            sink.accept(clip);
            return R.string.url_copied_private;
        } catch (RuntimeException uncertain) { return R.string.link_copy_uncertain; }
    }
}
