// Opt-in host JDI timing probe. Never an Android build input.
import com.sun.jdi.*;
import com.sun.jdi.event.*;
import com.sun.jdi.request.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class LibraryMemoryReceipt {
    private static final String PACKAGE="crypto.crab.app.purl";
    private static String adb,serial,nonce,directory;
    private static int pid,uid;
    private static long ticks;
    private static Path output;
    private static void require(boolean value,String reason){if(!value)throw new IllegalStateException(reason);}
    private static String command(byte[] input,String...args) throws Exception {
        final var cmd=new ArrayList<String>(List.of(adb,"-s",serial));cmd.addAll(List.of(args));
        final var child=new ProcessBuilder(cmd).redirectErrorStream(true).start();
        try {
            try(final var stdin=child.getOutputStream()){if(input!=null)stdin.write(input);}
            require(child.waitFor(5,TimeUnit.SECONDS),"Owned ADB timeout");
            final var bytes=child.getInputStream().readNBytes(16385);
            require(child.exitValue()==0 && bytes.length<=16384,"Owned ADB refusal/bound");
            return new String(bytes,StandardCharsets.UTF_8).strip();
        } finally {if(child.isAlive()){child.destroyForcibly();child.waitFor(2,TimeUnit.SECONDS);}}
    }
    private static String owned(String...args) throws Exception {
        final var cmd=new ArrayList<String>(List.of("exec-out","run-as",PACKAGE));cmd.addAll(List.of(args));return command(null,cmd.toArray(String[]::new));
    }
    private static void marker(String name,String value) throws Exception {
        require(Set.of("armed","held","detached").contains(name),"Fixed marker required");
        command(value.getBytes(StandardCharsets.UTF_8),"exec-in","run-as",PACKAGE,"tee",directory+"/"+name);
    }
    private static void incarnation() throws Exception {
        final var name=owned("cat","/proc/"+pid+"/cmdline");
        require(name.indexOf('\0')>0 && name.substring(0,name.indexOf('\0')).equals(PACKAGE+":owned_content"),"Original storage process required");
        final var stat=owned("cat","/proc/"+pid+"/stat");
        require(Long.parseLong(stat.substring(stat.lastIndexOf(')')+1).strip().split("\\s+")[19])==ticks,"Original storage incarnation changed");
        require(owned("cat","/proc/"+pid+"/status").lines().anyMatch(line->line.startsWith("Uid:") && Integer.parseInt(line.split("\\s+")[1])==uid),"Original storage UID changed");
    }
    private static Value field(ObjectReference owner,String name) {
        final var f=owner.referenceType().fieldByName(name);require(f!=null,"Missing actual field: "+name);return owner.getValue(f);
    }
    private static long number(ObjectReference owner,String name){return ((LongValue)field(owner,name)).value();}
    public static void main(String[] args) throws Exception {
        require(args.length==9,"port adb serial pid uid ticks nonce directory output required");
        adb=args[1];serial=args[2];pid=Integer.parseInt(args[3]);uid=Integer.parseInt(args[4]);ticks=Long.parseLong(args[5]);
        nonce=args[6];directory=args[7];output=Path.of(args[8]);
        require(serial.matches("emulator-[0-9]+") && nonce.matches("[a-f0-9]{32}") && pid>0 && uid>=0 && ticks>0,"Owned exact-incarnation arguments required");
        require(directory.matches("/data/(?:data|user/0)/crypto\\.crab\\.app\\.purl/cache/p053-memory-receipt-"+nonce),"Exact nonce-bound cache directory required");
        incarnation();
        final var connector=Bootstrap.virtualMachineManager().attachingConnectors().stream().filter(c->c.name().equals("com.sun.jdi.SocketAttach")).findFirst().orElseThrow();
        final var arguments=connector.defaultArguments();arguments.get("hostname").setValue("127.0.0.1");arguments.get("port").setValue(args[0]);arguments.get("timeout").setValue("10000");
        final var vm=connector.attach(arguments);boolean disposed=false;
        try {
            final var types=vm.classesByName(PACKAGE+".model.OwnedContentStore$UiMemory");require(types.size()==1,"Actual loaded original UiMemory required");
            final var methods=types.getFirst().methodsByName("maximum","()J");require(methods.size()==1,"Exact UiMemory maximum required");
            final var point=vm.eventRequestManager().createBreakpointRequest(methods.getFirst().location());
            point.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);point.enable();
            marker("armed","{\"nonce\":\""+nonce+"\"}");
            final long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(40);
            while(System.nanoTime()<end) {
                final var events=vm.eventQueue().remove(500);if(events==null)continue;
                boolean selected=false;
                try {
                    for(final var event:events) {
                        require(!(event instanceof VMDisconnectEvent),"Storage lost before controlled receipt");
                        if(!(event instanceof BreakpointEvent hit))continue;
                        final var thread=hit.thread();final var memory=thread.frame(0).thisObject();
                        final var allocation=(ObjectReference)field(memory,"allocation");
                        if(number(allocation,"charged")!=128L*1024)continue;
                        final var frames=thread.frames(0,Math.min(8,thread.frameCount()));
                        final var frame=frames.stream().filter(f->f.location().declaringType().name().equals(PACKAGE+".model.OwnedContentService$Coordinator") && f.location().method().name().equals("executeLibrary")).findFirst().orElseThrow();
                        final var coordinator=frame.thisObject();final var client=(ObjectReference)field(coordinator,"client");
                        require(((IntegerValue)field(client,"dispatchedCommand")).value()==31,"Actual MEMORY_BEGIN required");
                        final long request=number(client,"dispatchedRequest");
                        require(request>0 && number(client,"last")==request-1
                                && number(client,"binding")==number(coordinator,"activeBinding"),"Original current serialized request/binding required");
                        final var holder=(ObjectReference)field(memory,"holder");
                        final var parent=(ObjectReference)field(holder,"process");
                        final var clientHolder=(ObjectReference)field(client,"uiHolder");
                        final var clientParent=(ObjectReference)field(clientHolder,"process");
                        final long mainPid=number(parent,"pid");
                        require(mainPid>0 && mainPid!=pid && mainPid==number(clientParent,"pid")
                                && number(parent,"startTicks")==number(clientParent,"startTicks"),"Original current UI holder required");
                        final long id=number(allocation,"id");require(id>0 && request>0,"Original reservation identity required");
                        point.disable();incarnation();
                        final String held="{\"nonce\":\""+nonce+"\",\"allocation\":"+id+",\"capacity\":131072,\"request\":"+request+",\"pid\":"+pid+",\"uid\":"+uid+",\"ticks\":"+ticks+",\"mainPid\":"+mainPid+"}";
                        Files.writeString(output.resolve("held.json"),held+"\n");marker("held",held);
                        // Only the original reservation worker is held; the original client
                        // independently checks its structural request is not inFlight.
                        final long releaseEnd=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);boolean release=false;
                        while(System.nanoTime()<releaseEnd) {
                            if(owned("sh","-c","if test -f "+directory+"/release; then echo present; else echo waiting; fi").equals("present")) {release=true;break;}
                            Thread.sleep(50);
                        }
                        require(release,"Original cancel completion handshake missing");
                        final String expected="{\"nonce\":\""+nonce+"\",\"request\":"+request+"}";
                        require(owned("cat",directory+"/release").equals(expected),"Exact original cancel handshake required");
                        incarnation();final long cancelled=number(client,"cancelledRequest");
                        require(cancelled<request,"Structural MEMORY_BEGIN must not be cancellation-fenced");
                        Files.writeString(output.resolve("cancel-observation.json"),"{\"nonce\":\""+nonce+"\",\"allocation\":"+id+",\"request\":"+request+",\"cancelledRequest\":"+cancelled+",\"heldOnlyOriginalWorker\":true}\n");
                        selected=true;
                    }
                } finally {events.resume();}
                if(selected) {
                    vm.dispose();disposed=true;marker("detached","{\"nonce\":\""+nonce+"\"}");
                    Files.writeString(output.resolve("jdi-result.json"),"{\"nonce\":\""+nonce+"\",\"originalAllocationHeld\":true,\"workerResumed\":true,\"jdwpDisposed\":true}\n");return;
                }
            }
            throw new IllegalStateException("No exact original memory reservation");
        } finally {if(!disposed)try{vm.dispose();}catch(VMDisconnectedException retired){/* No acceptance from loss. */}}
    }
}
