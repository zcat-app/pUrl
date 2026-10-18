package crypto.crab.app.purl.model;

import android.app.backup.BackupAgent;
import android.app.backup.BackupDataInput;
import android.app.backup.BackupDataOutput;
import android.app.backup.FullBackupDataOutput;
import android.app.backup.FullRestoreDataInput;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;

/** Preserve ordinary Android full backup, including existing bookmarks. No iOS
 * counterpart or cross-platform private-content export has been selected. */
public class PrivateContentBackupAgent extends BackupAgent {
    @Override public void onBackup(ParcelFileDescriptor oldState,BackupDataOutput output,ParcelFileDescriptor newState) { }
    @Override public void onRestore(BackupDataInput input,int version,ParcelFileDescriptor state) { }
    @Override public void onFullBackup(FullBackupDataOutput output) throws IOException {
        if(Build.VERSION.SDK_INT>=36 && (output.getTransportFlags()&FLAG_CROSS_PLATFORM_DATA_TRANSFER_IOS)!=0)return;
        super.onFullBackup(output);
    }
    static boolean privatePath(File dataRoot,File noBackup,File destination) throws IOException {
        final var path=destination.getCanonicalFile().toPath();
        if(path.startsWith(noBackup.getCanonicalFile().toPath()))return true;
        final var root=dataRoot.getCanonicalFile().toPath();if(!path.startsWith(root))return false;
        final var relative=root.relativize(path);if(relative.getNameCount()==0)return false;
        final var first=relative.getName(0).toString();
        return first.equals("app_webview") || first.startsWith("app_webview_")
            || first.equals("shared_prefs") && relative.getNameCount()>1
                && relative.getName(1).toString().startsWith("WebViewChromiumPrefs.xml");
    }
    /** Refuse private/profile files from old restore streams without deleting or
     * migrating existing data. Do not trust the source backup's exclusion rules. */
    @Override public void onRestoreFile(ParcelFileDescriptor data,long size,File destination,int type,long mode,long mtime) throws IOException {
        final var device=createDeviceProtectedStorageContext();
        if(privatePath(getFilesDir().getParentFile(),getNoBackupFilesDir(),destination)
                || privatePath(device.getFilesDir().getParentFile(),device.getNoBackupFilesDir(),destination)) {
            drain(data,size);
            return;
        }
        super.onRestoreFile(data,size,destination,type,mode,mtime);
    }
    /** New framework dispatch (36.1+) must share the same refusal, independent of
     * whether a provider delegates its default implementation to the old callback. */
    @Override @android.annotation.SuppressLint("NewApi")
    public void onRestoreFile(FullRestoreDataInput data) throws IOException {
        if((data.getTransportFlags()&FLAG_CROSS_PLATFORM_DATA_TRANSFER_IOS)!=0){drain(data.getData(),data.getSize());return;}
        onRestoreFile(data.getData(),data.getSize(),data.getDestination(),data.getType(),data.getMode(),data.getModificationTimeSeconds());
    }
    private static void drain(ParcelFileDescriptor data,long size) throws IOException {
        if(size<0)throw new IOException("Invalid restore length");
        final var buffer=new byte[8192];
        try(final var input=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(data.getFileDescriptor()))) {
            for(long left=size;left>0;){final int n=input.read(buffer,0,(int)Math.min(buffer.length,left));if(n<=0)throw new IOException("Incomplete ignored restore");left-=n;}
        } finally {Arrays.fill(buffer,(byte)0);}
    }

}
