package crypto.crab.app.purl.model;

import android.app.ActivityManager;
import android.app.Application;
import android.content.Context;
import android.os.Build;
import android.os.Process;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Own-process observations only. The all-thread native filter, not zygote ancestry,
 * prevents payload-bearing descendants; no private file/FD enters this process. */
public final class OwnedRasterBirth {
    private OwnedRasterBirth() { }
    static String role(Context context) { return context.getPackageName() + ":post_raster"; }
    static String processName(Context context) {
        if(Build.VERSION.SDK_INT>=28)return Application.getProcessName();
        final var manager=(ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
        if(manager!=null && manager.getRunningAppProcesses()!=null)
            for(final var process:manager.getRunningAppProcesses())if(process.pid==Process.myPid())return process.processName;
        return null;
    }
    static boolean matchesRole(String packageName,String actual) {
        final var declared=packageName+":post_raster";
        // API26's declared name and the newer non-shared isolated-component name.
        // Both are exact fixed roles, never a prefix/substring or caller-supplied class.
        return declared.equals(actual) || (declared+":crypto.crab.app.purl.model.OwnedRasterService").equals(actual);
    }
    public static boolean isRasterProcess(Context context) {return matchesRole(context.getPackageName(),processName(context));}
    static void requireIdentity(Context context) throws IOException {
        if(Build.VERSION.SDK_INT<26 || !isRasterProcess(context))throw new IOException("Wrong isolated raster role");
        // The native bootstrap separately admits the kernel isolated UID and zero capabilities.
        boot();ticks();
    }
    static void require(Context context) throws IOException {
        requireIdentity(context);OwnedRasterNative.requireReady();
    }
    static UUID boot() throws IOException {
        final var text = read("/proc/sys/kernel/random/boot_id", 64).trim();
        try {
            final var value = UUID.fromString(text);
            if (!value.toString().equals(text) || value.version() != 4 || value.variant() != 2)
                throw new IllegalArgumentException();
            return value;
        } catch (IllegalArgumentException malformed) { throw new IOException("Raster boot identity", malformed); }
    }
    static long ticks() throws IOException {
        final var stat = read("/proc/self/stat", 8192);
        final int end = stat.lastIndexOf(") ");
        try {
            if (end < 0 || !stat.startsWith(Process.myPid() + " (")) throw new IllegalArgumentException();
            final var fields = stat.substring(end + 2).trim().split(" +");
            final long ticks = Long.parseLong(fields[19]);
            if (ticks <= 0) throw new IllegalArgumentException();
            return ticks;
        } catch (IllegalArgumentException | IndexOutOfBoundsException bad) {
            throw new IOException("Raster incarnation observation", bad);
        }
    }
    private static String read(String path, int maximum) throws IOException {
        final var buffer = new byte[maximum + 1]; int length = 0;
        try (final var input = new FileInputStream(path)) {
            while (length < buffer.length) {
                final int got = input.read(buffer, length, buffer.length - length);
                if (got < 0) break;
                if (got == 0) throw new IOException("Raster proc read stalled");
                length += got;
            }
        }
        if (length == 0 || length > maximum) throw new IOException("Raster proc bound");
        return new String(buffer, 0, length, StandardCharsets.US_ASCII);
    }
}
