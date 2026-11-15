package crypto.crab.app.purl.ui.web;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsProvider;
import java.io.File;
import java.io.FileNotFoundException;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Test APK only: newly generated synthetic export files; never serves app/user content. */
public final class LiveExportProvider extends DocumentsProvider {
    static final String AUTHORITY="crypto.crab.app.purl.test.live_export";
    static Uri tree(){return DocumentsContract.buildTreeDocumentUri(AUTHORITY,"root");}
    private File current;
    private String currentId;
    private boolean fail;
    private volatile CountDownLatch gate;
    private int created,opened,closed;
    @Override public boolean onCreate(){return true;}
    @Override public synchronized Bundle call(String method,String arg,Bundle extras) {
        if(!java.util.Set.of("reset","fail","block","release","status").contains(method))return super.call(method,arg,extras);
        if("reset".equals(method)) {release();if(current!=null)current.delete();current=null;currentId=null;created=opened=closed=0;fail=false;}
        if("fail".equals(method))fail=true;
        if("block".equals(method))gate=new CountDownLatch(1);
        if("release".equals(method))release();
        final var result=new Bundle();result.putInt("created",created);result.putInt("opened",opened);result.putInt("closed",closed);
        try{if(current!=null && current.exists()){final var hash=MessageDigest.getInstance("SHA-256");long length=0;final var block=new byte[32768];
            try(final var input=new java.io.FileInputStream(current)){int count;while((count=input.read(block))!=-1){hash.update(block,0,count);length+=count;}}
            result.putLong("length",length);result.putString("sha256",crypto.crab.app.purl.DeviceTestDigest.hex(hash.digest()));}}
        catch(Exception e){throw new IllegalStateException("Synthetic output unavailable");}return result;
    }
    private void release(){final var original=gate;if(original!=null)original.countDown();gate=null;}
    @Override public synchronized String createDocument(String parent,String mime,String name)throws FileNotFoundException {
        if(!"root".equals(parent) || !"application/octet-stream".equals(mime) || !name.matches("received-[a-f0-9-]{36}\\.bin") || fail)
            throw new FileNotFoundException("Synthetic create refusal");
        currentId=UUID.randomUUID().toString();current=new File(getContext().getCacheDir(),"live-export-"+currentId);created++;return currentId;
    }
    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal)throws FileNotFoundException {
        final File file;final CountDownLatch held;
        synchronized(this){if(!id.equals(currentId) || !"w".equals(mode))throw new FileNotFoundException("Synthetic document refusal");opened++;file=current;held=gate;}
        if(held!=null)try{if(!held.await(30,TimeUnit.SECONDS))throw new FileNotFoundException("Synthetic gate deadline");}catch(InterruptedException e){throw new FileNotFoundException("Synthetic interrupted open");}
        try{return ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_CREATE|ParcelFileDescriptor.MODE_WRITE_ONLY,
            new android.os.Handler(android.os.Looper.getMainLooper()),error->{synchronized(this){closed++;}});}
        catch(java.io.IOException e){throw new FileNotFoundException("Synthetic open failure");}
    }
    private static Cursor document(String id,String[] projection) {
        final var c=new MatrixCursor(projection==null?new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_FLAGS}:projection);
        final var row=c.newRow();for(final var column:c.getColumnNames())row.add(switch(column){
            case DocumentsContract.Document.COLUMN_DOCUMENT_ID->id;
            case DocumentsContract.Document.COLUMN_MIME_TYPE->"root".equals(id)?DocumentsContract.Document.MIME_TYPE_DIR:"application/octet-stream";
            case DocumentsContract.Document.COLUMN_DISPLAY_NAME->"Synthetic new destination";
            case DocumentsContract.Document.COLUMN_FLAGS->DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE|DocumentsContract.Document.FLAG_SUPPORTS_WRITE;
            default->null;
        });return c;
    }
    @Override public Cursor queryRoots(String[] projection){return new MatrixCursor(projection==null?new String[]{DocumentsContract.Root.COLUMN_ROOT_ID}:projection);}
    @Override public Cursor queryDocument(String id,String[] projection){return document(id,projection);}
    @Override public Cursor queryChildDocuments(String parent,String[] projection,String sort){return new MatrixCursor(projection==null?new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID}:projection);}
    @Override public boolean isChildDocument(String parent,String child){return "root".equals(parent) && child.equals(currentId);}
}
