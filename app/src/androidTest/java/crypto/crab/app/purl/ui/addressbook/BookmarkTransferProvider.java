package crypto.crab.app.purl.ui.addressbook;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/** Test APK only; one synthetic JSON document and one disposable destination. */
public class BookmarkTransferProvider extends ContentProvider {
    private static final String AUTHORITY="crypto.crab.app.purl.test.bookmark_transfer";
    private volatile CountDownLatch release=new CountDownLatch(1);
    private final AtomicInteger opened=new AtomicInteger(),closed=new AtomicInteger();
    private File source,destination;
    public static Uri uri(String mode){return Uri.parse("content://"+AUTHORITY+"/"+mode);}
    @Override public boolean onCreate(){source=new File(getContext().getCacheDir(),"p039-source.json");destination=new File(getContext().getCacheDir(),"p039-destination.json");return true;}
    @Override public Bundle call(String method,String arg,Bundle extras){
        final var result=new Bundle();
        try{
            switch(method){
                case "reset":release.countDown();release=new CountDownLatch(1);opened.set(0);closed.set(0);source.delete();destination.delete();break;
                case "source":Files.write(source.toPath(),extras.getByteArray("bytes"));break;
                case "oversize":
                    try(final var output=Files.newOutputStream(source.toPath())){
                        final var bytes=new byte[65536];for(int i=0;i<128;i++)output.write(bytes);output.write(1);
                    }
                    break;
                case "release":release.countDown();break;
                case "output":result.putByteArray("bytes",Files.readAllBytes(destination.toPath()));break;
                case "status":result.putInt("opened",opened.get());result.putInt("closed",closed.get());break;
                default:throw new IllegalArgumentException("Unknown fixture action");
            }
        }catch(IOException failure){throw new IllegalStateException("Fixture I/O failed");}
        return result;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        final String action=uri.getLastPathSegment();opened.incrementAndGet();
        if("fail".equals(action))throw new FileNotFoundException("Synthetic provider failure");
        if("blocked".equals(action)){
            boolean interrupted=false;
            while(true)try{release.await();break;}catch(InterruptedException ignored){interrupted=true;}
            if(interrupted)Thread.currentThread().interrupt();
        }
        final boolean writing=mode.contains("w");
        try{
            return ParcelFileDescriptor.open(writing?destination:source,writing?
                    ParcelFileDescriptor.MODE_CREATE|ParcelFileDescriptor.MODE_TRUNCATE|ParcelFileDescriptor.MODE_WRITE_ONLY:
                    ParcelFileDescriptor.MODE_READ_ONLY,new Handler(Looper.getMainLooper()),error->closed.incrementAndGet());
        }catch(IOException failure){throw new FileNotFoundException("Fixture open failed");}
    }
    @Override public String getType(Uri uri){return "application/json";}
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){return null;}
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
}
