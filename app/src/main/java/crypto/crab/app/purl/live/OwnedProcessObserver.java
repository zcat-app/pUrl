package crypto.crab.app.purl.live;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Fresh bounded kernel identity observation; never a worker/descriptor/quota retirement receipt. */
public final class OwnedProcessObserver {
    public static final int BUFFER_BYTES = 8193, FIXED_BACKING = 16384,
            MAX_SOURCE_ATTEMPTS = (int)((LiveFilePolicy.MAX_BYTES+32767)/32768 + (LiveFilePolicy.MAX_BYTES+1048575)/1048576)+36;
    interface Inputs { InputStream open(int field) throws IOException; }
    private final Inputs inputs;
    private final byte[] scratch = new byte[BUFFER_BYTES], command, boot;
    private final long expectedPid, expectedUid, expectedTicks;
    private final AtomicBoolean entered = new AtomicBoolean(), cancelled = new AtomicBoolean();
    private volatile InputStream active;
    private int sourceAttempts;
    private final int sourceAttemptLimit;
    static int attemptsForSource(long bytes)throws IOException {
        if(bytes<0 || bytes>LiveFilePolicy.MAX_BYTES)throw refused();
        return (int)((bytes+32767)/32768 + Math.max(1,(bytes+1048575)/1048576))+36;
    }
    public static OwnedProcessObserver forSource(String packageName,int pid,int uid,UUID boot,long startTicks,long bytes)throws IOException {
        return forRole(packageName,pid,uid,":live_transfer",boot,startTicks,attemptsForSource(bytes));
    }

    /** Caller supplies the already authenticated original role and birth; no caller-selected pathname. */
    public static OwnedProcessObserver forRole(String packageName, int pid, int uid, String suffix,
            UUID boot, long startTicks) throws IOException {
        return forRole(packageName,pid,uid,suffix,boot,startTicks,MAX_SOURCE_ATTEMPTS);
    }
    private static OwnedProcessObserver forRole(String packageName,int pid,int uid,String suffix,
            UUID boot,long startTicks,int sourceAttemptLimit)throws IOException {
        if (pid <= 0 || uid < 0 || startTicks < 0 || boot == null || boot.version() != 4 || boot.variant() != 2
                || !(":owned_content".equals(suffix) || ":live_transfer".equals(suffix))
                || packageName == null || packageName.isEmpty() || packageName.length() > 255)
            throw refused();
        for (int i=0;i<packageName.length();i++) {
            final char c=packageName.charAt(i);
            if (!(c>='a'&&c<='z' || c>='A'&&c<='Z' || c>='0'&&c<='9' || c=='_' || c=='.')) throw refused();
        }
        final var role=(packageName+suffix).getBytes(StandardCharsets.US_ASCII);
        final var root="/proc/"+pid+"/";
        final var files=new File[]{new File("/proc/sys/kernel/random/boot_id"),new File(root+"cmdline"),
                new File(root+"status"),new File(root+"stat")};
        return new OwnedProcessObserver(field->new FileInputStream(files[field]),pid,uid,role,
                boot.toString().getBytes(StandardCharsets.US_ASCII),startTicks,sourceAttemptLimit);
    }
    // Package-local fixture seam; not process authority or a positive Files profile.
    OwnedProcessObserver(Inputs inputs,long pid,long uid,byte[] command,byte[] boot,long ticks) throws IOException {
        this(inputs,pid,uid,command,boot,ticks,MAX_SOURCE_ATTEMPTS);
    }
    OwnedProcessObserver(Inputs inputs,long pid,long uid,byte[] command,byte[] boot,long ticks,int sourceAttemptLimit) throws IOException {
        if(sourceAttemptLimit<36 || sourceAttemptLimit>MAX_SOURCE_ATTEMPTS)throw refused();
        this.sourceAttemptLimit=sourceAttemptLimit;
        if(inputs==null || pid<=0 || pid>Integer.MAX_VALUE || uid<0 || uid>Integer.MAX_VALUE
                || ticks<0 || command==null || command.length<1 || command.length>280 || boot==null || boot.length!=36)
            throw refused();
        this.inputs=inputs;expectedPid=pid;expectedUid=uid;expectedTicks=ticks;
        this.command=command.clone();this.boot=boot.clone();
    }
    /** Parent-side attempt cap precedes all per-RPC request/replay/status producers. */
    public long observeSourceAttempt() throws IOException {
        if(!entered.compareAndSet(false,true)) throw refused();
        try {
            if(sourceAttempts>=sourceAttemptLimit) {cancel();throw refused();}
            sourceAttempts++;
            return observeEntered();
        } finally {entered.set(false);}
    }
    public long observe() throws IOException {
        if(!entered.compareAndSet(false,true)) throw refused();
        try {return observeEntered();} finally {entered.set(false);}
    }
    private long observeEntered() throws IOException {
        try {
            current();
            int n=read(0,64);
            if(n!=37 || scratch[36]!='\n' || !same(boot,0,36)) throw refused();
            n=read(1,1024);
            if(n<=command.length || scratch[command.length]!=0 || !same(command,0,command.length)) throw refused();
            n=read(2,8192);checkStatus(n);
            n=read(3,8192);final long ticks=checkStat(n);
            if(expectedTicks!=0 && ticks!=expectedTicks) throw refused();
            current();return ticks;
        } catch(IOException | RuntimeException failed) {cancel();throw refused();}
    }
    private int read(int field,int maximum) throws IOException {
        current();
        if(active!=null) throw refused(); // An uncertain earlier close never permits replacement.
        active=inputs.open(field);
        if(active==null) throw refused();
        int n=0;
        // cmdline authority is the first exact role plus its NUL, never later argv.
        // The expected role was already admitted (<=280B); no read exceeds its NUL window.
        final int bound=field==1?Math.min(maximum,command.length+1):maximum+1;
        try {
            while(n<bound) {
                current();final int count=active.read(scratch,n,bound-n);
                if(count<0) break;
                if(count==0 || count>bound-n) throw refused();
                final int start=n;n+=count;
                if(field==1) for(int at=start;at<n;at++) if(scratch[at]==0) {
                    current();return at+1;
                }
            }
            if(field==1 || n==0 || n>maximum) throw refused();
            current();return n;
        } finally {
            // Keep the exact stream reference if Close throws or stalls. Cancellation
            // cannot clear/reuse scratch, grant retirement or start another probe.
            active.close();active=null;
        }
    }
    private boolean same(byte[] expected,int at,int n) {
        if(expected.length!=n) return false;
        for(int i=0;i<n;i++) if(expected[i]!=scratch[at+i]) return false;
        return true;
    }
    private void current() throws IOException {if(cancelled.get()) throw refused();}
    public void cancel() {cancelled.set(true);}
    public boolean entered() {return entered.get();}
    public boolean probeQuiescent() {return !entered.get() && active==null;} // Constituent fact only.
    private static IOException refused() {return new IOException("Process observation refused");}
    private static boolean space(byte b) {return b==' ' || b=='\t' || b=='\n' || b=='\r';}
    private static boolean liveState(byte b) {return b=='R' || b=='S' || b=='D';}
    private boolean prefix(int start,int end,String value) {
        if(end-start<value.length()) return false;
        for(int i=0;i<value.length();i++) if(scratch[start+i]!=value.charAt(i)) return false;
        return true;
    }
    // Parse directly from the single backing; no decimal String/subarray/split.
    private long number(int start,int end,boolean signed) throws IOException {
        if(start>=end) throw refused();
        boolean negative=false;
        if(scratch[start]=='-') {if(!signed) throw refused();negative=true;start++;}
        if(start>=end) throw refused();
        long value=0;
        for(int i=start;i<end;i++) {
            int digit=scratch[i]-'0';if(digit<0 || digit>9 || value>(Long.MAX_VALUE-digit)/10) throw refused();
            value=value*10+digit;
        }
        return negative?-value:value;
    }
    private void checkStatus(int n) throws IOException {
        if(scratch[n-1]!='\n') throw refused();
        boolean pid=false,uid=false,state=false;
        for(int start=0;start<n;) {
            int end=start;while(end<n && scratch[end]!='\n') end++;
            if(prefix(start,end,"Pid:")) {
                if(pid) throw refused();int a=start+4;while(a<end && space(scratch[a])) a++;
                if(number(a,end,false)!=expectedPid) throw refused();pid=true;
            } else if(prefix(start,end,"Uid:")) {
                if(uid) throw refused();int a=start+4;
                for(int field=0;field<4;field++) {
                    while(a<end && space(scratch[a])) a++;int b=a;while(b<end && !space(scratch[b])) b++;
                    if(number(a,b,false)!=expectedUid) throw refused();a=b;
                }
                while(a<end && space(scratch[a])) a++;if(a!=end) throw refused();uid=true;
            } else if(prefix(start,end,"State:")) {
                if(state) throw refused();int a=start+6;while(a<end && space(scratch[a])) a++;
                if(a>=end || !liveState(scratch[a]) || a+1<end && !space(scratch[a+1])) throw refused();state=true;
            }
            start=end+1;
        }
        if(!pid || !uid || !state) throw refused();
    }
    private long checkStat(int n) throws IOException {
        if(scratch[n-1]!='\n') throw refused();
        int first=0;while(first<n && scratch[first]!=' ') first++;
        if(number(0,first,false)!=expectedPid || first+1>=n || scratch[first+1]!='(') throw refused();
        int close=-1;
        for(int i=first+2;i+3<n;i++) if(scratch[i]==')' && scratch[i+1]==' ') close=i;
        if(close<0 || !liveState(scratch[close+2]) || scratch[close+3]!=' ') throw refused();
        int at=close+4;
        for(int field=4;field<=22;field++) {
            while(at<n && space(scratch[at])) at++;
            int end=at;while(end<n && !space(scratch[end])) end++;
            final long value=number(at,end,field!=22);
            if(field==22) {if(value<=0) throw refused();return value;}
            at=end;
        }
        throw refused();
    }
}
