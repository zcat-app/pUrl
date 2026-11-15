package crypto.crab.app.purl.live;

import android.content.Context;
import android.util.AtomicFile;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Small atomic local preference. No cache, network action or change to a running operation. */
public final class LiveFileSettings {
    private static final Object LOCK=new Object();
    private LiveFileSettings() { }
    private static AtomicFile file(Context context) {
        return new AtomicFile(new java.io.File(context.getFilesDir(),"live-file-limit-v1"));
    }
    public static int read(Context context)throws IOException {
        synchronized(LOCK) {
            final var record=file(context);
            try(final var input=record.openRead()) {
                final var bytes=new byte[17];int count=0,n;
                while(count<bytes.length && (n=input.read(bytes,count,bytes.length-count))!=-1) {if(n==0)throw new IOException("File limit read stalled");count+=n;}
                if(count>16 || input.read()!=-1)throw new IOException("File limit record too large");
                final String text=new String(bytes,0,count,StandardCharsets.US_ASCII);
                if(!text.matches("[1-9][0-9]{0,3}\\n"))throw new IOException("Invalid file limit record");
                final int mib=Integer.parseInt(text.substring(0,text.length()-1));
                try{LiveFilePolicy.configuredBytes(mib);}catch(IllegalArgumentException invalid){throw new IOException("Invalid file limit",invalid);}
                return mib;
            }catch(java.io.FileNotFoundException missing) {
                if(record.getBaseFile().exists())throw missing;
                return LiveFilePolicy.RECOMMENDED_MIB;
            }
        }
    }
    public static void save(Context context,int mib)throws IOException {
        LiveFilePolicy.configuredBytes(mib);
        synchronized(LOCK) {
            final var record=file(context);java.io.FileOutputStream output=null;
            try {
                output=record.startWrite();output.write((mib+"\n").getBytes(StandardCharsets.US_ASCII));output.getFD().sync();record.finishWrite(output);
                if(read(context)!=mib)throw new IOException("File limit write not preserved");
            }catch(IOException|RuntimeException failure){if(output!=null)record.failWrite(output);throw failure;}
        }
    }
}
