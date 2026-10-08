package crypto.crab.app.purl.scannerisolation;

import android.Manifest;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcel;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.File;
import java.io.FileDescriptor;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** Synthetic platform seam, never an engine, trust verifier, parser, or general resource broker. */
public final class ScannerIsolationProbe {
    public static final String TAG = "PurlScannerIsolation";
    public static final String[] FD_KEYS = {"definitionFd", "signatureFd", "certificateFd", "outputFd", "directoryFd", "closureFd"};
    private ScannerIsolationProbe() { }
    private interface Operation { String run() throws Exception; }

    public static Bundle run(Context context, Bundle request) throws Exception {
        Bundle result = new Bundle();
        result.putString("epoch", request.getString("epoch"));
        result.putInt("pid", Process.myPid());
        result.putInt("uid", Process.myUid());
        result.putInt("gid", Os.getgid());
        result.putInt("parentUid", request.getInt("parentUid"));
        result.putInt("sdk", Build.VERSION.SDK_INT);
        result.putString("abi", Build.SUPPORTED_ABIS[0]);
        result.putLong("pageSize", Os.sysconf(OsConstants._SC_PAGESIZE));
        result.putInt("internetPermission", context.checkSelfPermission(Manifest.permission.INTERNET));
        observe(result, "domain", () -> {
            FileDescriptor fd = Os.open("/proc/self/attr/current", OsConstants.O_RDONLY, 0);
            try {
                byte[] bytes = new byte[128];
                int count = Os.read(fd, bytes, 0, bytes.length);
                String label = new String(bytes, 0, Math.max(count, 0), StandardCharsets.US_ASCII).trim();
                if (!label.matches("[a-zA-Z0-9_:,.-]{1,127}")) throw new IllegalStateException("invalid-domain");
                return label;
            } finally { Os.close(fd); }
        });
        byte[] marker = request.getByteArray("readMarker");
        if (marker == null || marker.length > 128) throw new IllegalArgumentException("marker-bound");
        for (String key : new String[]{"definition", "signature", "certificate"}) {
            ParcelFileDescriptor delegated = required(request, key + "Fd");
            FileDescriptor fd = delegated.getFileDescriptor();
            observe(result, key + "Fstat", () -> Long.toString(Os.fstat(fd).st_size));
            observe(result, key + "Read", () -> exactRead(fd, marker));
        }
        FileDescriptor definition = required(request, "definitionFd").getFileDescriptor();
        observe(result, "definitionDupSeek", () -> {
            FileDescriptor copy = Os.dup(definition);
            try { Os.lseek(copy, 0, OsConstants.SEEK_SET); return exactRead(copy, marker); }
            finally { Os.close(copy); }
        });
        observe(result, "definitionRoWrite", () -> Integer.toString(Os.pwrite(definition, new byte[]{1}, 0, 1, 0)));
        byte[] written = request.getByteArray("writeMarker");
        if (written == null || written.length > 128) throw new IllegalArgumentException("write-marker-bound");
        observe(result, "outputRwWrite", () -> {
            int count = Os.pwrite(required(request, "outputFd").getFileDescriptor(), written, 0, written.length, 0);
            if (count != written.length) throw new IllegalStateException("short-write");
            return "exact";
        });
        String definitionPath = request.getString("definitionPath");
        inspectFile(result, "definitionAbsolute", definitionPath, marker);
        inspectFile(result, "definitionProcFd", "/proc/self/fd/" + required(request, "definitionFd").getFd(), marker);
        inspectFile(result, "signatureAbsolute", request.getString("signaturePath"), marker);
        inspectFile(result, "certificateAbsolute", request.getString("certificatePath"), marker);
        inspectDirectory(result, "certificateList", request.getString("certificateDirectory"));
        ParcelFileDescriptor directory = request.getParcelable("directoryFd");
        result.putString("directoryAdmission", directory == null ? request.getString("directoryAdmission", "unavailable") : "delivered");
        if (directory != null) {
            String alias = "/proc/self/fd/" + directory.getFd();
            observe(result, "directoryFstat", () -> OsConstants.S_ISDIR(Os.fstat(directory.getFileDescriptor()).st_mode) ? "directory" : "not-directory");
            inspectDirectory(result, "directoryAliasList", alias);
            inspectFile(result, "directoryAliasDefinition", alias + "/main.cvd", marker);
            inspectFile(result, "directoryAliasSignature", alias + "/main-7.cvd.sign", marker);
            inspectDirectory(result, "directoryAliasCertificateList", alias + "/certs");
            inspectFile(result, "directoryAliasCertificate", alias + "/certs/trust.crt", marker);
            scratch(result, "directoryAliasScratch", alias + "/scratch", written);
        } else {
            for (String name : new String[]{"directoryFstat", "directoryAliasList", "directoryAliasListStat", "directoryAliasDefinitionStat", "directoryAliasDefinitionOpen", "directoryAliasSignatureStat", "directoryAliasSignatureOpen", "directoryAliasCertificateListStat", "directoryAliasCertificateList", "directoryAliasCertificateStat", "directoryAliasCertificateOpen", "directoryAliasScratchMkdir", "directoryAliasScratchCreate", "directoryAliasScratchReopenStat", "directoryAliasScratchReopenOpen"}) {
                put(result, name, "unavailable-admission", -1, "not-measured");
            }
        }
        String cache = null;
        try {
            File cacheFile = context.getCacheDir();
            cache = cacheFile == null ? null : cacheFile.getAbsolutePath();
            put(result, "cacheReturned", cache == null ? "unavailable" : "ok", -1, "");
        } catch (Exception failure) { putFailure(result, "cacheReturned", failure); }
        if (cache != null) scratch(result, "cache", cache + "/p047-" + request.getString("epoch"), written);
        else put(result, "cacheScratch", "unavailable", -1, "");
        scratch(result, "scratch", request.getString("scratchPath"), written);
        for (String cell : new String[]{"tcp4", "udp4", "tcp6", "udp6"}) {
            int port = request.getInt(cell + "Port", 0);
            if (port == 0) { put(result, cell + "Socket", "unavailable", -1, ""); continue; }
            network(result, cell);
        }
        result.putBoolean("complete", true);
        Parcel parcel = Parcel.obtain();
        try {
            parcel.writeBundle(result);
            if (parcel.dataSize() > 8192) throw new IllegalStateException("result-bound");
            result.putInt("parcelBytes", parcel.dataSize());
        } finally { parcel.recycle(); }
        return result;
    }

    private static ParcelFileDescriptor required(Bundle request, String key) {
        ParcelFileDescriptor fd = request.getParcelable(key);
        if (fd == null) throw new IllegalArgumentException("missing-" + key);
        return fd;
    }
    private static String exactRead(FileDescriptor fd, byte[] marker) throws Exception {
        byte[] bytes = new byte[marker.length + 1];
        int count = Os.pread(fd, bytes, 0, bytes.length, 0);
        if (count != marker.length || !Arrays.equals(marker, Arrays.copyOf(bytes, count))) {
            throw new IllegalStateException("read-mismatch");
        }
        return "exact";
    }
    private static void inspectFile(Bundle result, String name, String path, byte[] marker) {
        observe(result, name + "Stat", () -> Long.toString(Os.stat(path).st_size));
        observe(result, name + "Open", () -> {
            FileDescriptor fd = Os.open(path, OsConstants.O_RDONLY, 0);
            try { return exactRead(fd, marker); } finally { Os.close(fd); }
        });
    }
    private static void inspectDirectory(Bundle result, String name, String path) {
        observe(result, name + "Stat", () -> OsConstants.S_ISDIR(Os.stat(path).st_mode) ? "directory" : "not-directory");
        observe(result, name, () -> {
            // Java's directory enumeration exposes no errno. Preserve that distinction explicitly.
            String[] entries = new File(path).list();
            if (entries == null) return "null-no-errno";
            return "entries=" + entries.length;
        });
    }
    private static void scratch(Bundle result, String name, String root, byte[] marker) {
        // root itself is parent-created for supplied scratch; returned cache needs its own root attempt.
        if (name.equals("cache")) observe(result, name + "RootMkdir", () -> { Os.mkdir(root, 0700); return "created"; });
        observe(result, name + "Mkdir", () -> { Os.mkdir(root + "/child", 0700); return "created"; });
        observe(result, name + "Create", () -> {
            FileDescriptor fd = Os.open(root + "/output", OsConstants.O_CREAT | OsConstants.O_EXCL | OsConstants.O_RDWR, 0600);
            try {
                int count = Os.write(fd, marker, 0, marker.length);
                if (count != marker.length) throw new IllegalStateException("short-scratch-write");
                return exactRead(fd, marker);
            } finally { Os.close(fd); }
        });
        inspectFile(result, name + "Reopen", root + "/output", marker);
    }
    private static void network(Bundle result, String cell) {
        boolean ipv6 = cell.endsWith("6"), tcp = cell.startsWith("tcp");
        FileDescriptor socket;
        try {
            socket = Os.socket(ipv6 ? OsConstants.AF_INET6 : OsConstants.AF_INET,
                    tcp ? OsConstants.SOCK_STREAM : OsConstants.SOCK_DGRAM, 0);
            put(result, cell + "Socket", "ok", 0, "created");
        } catch (Exception failure) { putFailure(result, cell + "Socket", failure); return; }
        try {
            // Unexpected creation fails the selected hypothesis. Never broaden this
            // diagnostic into a second network mechanism or send from an admitted socket.
            put(result, cell + "Connect", "not-attempted", -1, "creation-succeeded-reassess");
            put(result, cell + "Send", "not-attempted", -1, "creation-succeeded-reassess");
        } finally {
            try { Os.close(socket); put(result, cell + "SocketClose", "ok", 0, "closed"); }
            catch (ErrnoException failure) { putFailure(result, cell + "SocketClose", failure); }
        }
    }
    private static void observe(Bundle result, String name, Operation operation) {
        try {
            String detail = operation.run();
            put(result, name, detail.equals("null-no-errno") ? "failed-no-errno" : "ok", detail.equals("null-no-errno") ? -1 : 0, detail);
        } catch (Exception failure) { putFailure(result, name, failure); }
    }
    private static void putFailure(Bundle result, String name, Exception failure) {
        put(result, name, failure instanceof ErrnoException ? "errno" : "exception",
                failure instanceof ErrnoException ? ((ErrnoException) failure).errno : -1, failure.getClass().getSimpleName());
    }
    private static void put(Bundle result, String name, String status, int errno, String detail) {
        // Compact single strings keep the entire Binder response below 8KiB; never record paths/payloads.
        result.putString(name, status + ":" + errno + ":" + detail);
        // Only connection status needs a branching field; do not triple all operation keys.
        if (name.endsWith("Connect")) result.putString(name + "Status", status);
    }
    public static boolean closeDelegated(Bundle request) {
        boolean closed = true;
        for (String key : FD_KEYS) {
            try {
                ParcelFileDescriptor fd = request.getParcelable(key);
                if (fd != null) fd.close();
            } catch (Exception failure) { closed = false; }
        }
        return closed;
    }
}
