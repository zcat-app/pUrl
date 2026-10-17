// Opt-in host JDI functional fault driver. Never an Android build input.
import com.sun.jdi.*;
import com.sun.jdi.event.*;
import com.sun.jdi.request.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class I2pByteFence {
    private static final String PACKAGE = "crypto.crab.app.purl";
    private static String adb, serial, nonce;
    private static int pid, uid;
    private static long ticks;
    private static Path output;

    private static void require(boolean value, String reason) {
        if (!value) throw new IllegalStateException(reason);
    }
    private static String command(byte[] input, String... args) throws Exception {
        return command(input, false, args);
    }
    private static String command(byte[] input, boolean fdInventory, String... args) throws Exception {
        final var cmd = new ArrayList<String>(List.of(adb, "-s", serial)); cmd.addAll(List.of(args));
        final var child = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        try {
            try (var stream = child.getOutputStream()) { if (input != null) stream.write(input); }
            require(child.waitFor(5, TimeUnit.SECONDS), "Bounded owned ADB command timed out");
            final byte[] bytes = child.getInputStream().readNBytes(65537);
            // Unrelated descriptors may close during ls. Only that inventory
            // permits exit1; every selected FD/stat/incarnation check stays strict.
            require(bytes.length <= 65536 && (child.exitValue() == 0 || fdInventory && child.exitValue() == 1), "Owned ADB command refused");
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8).strip();
        } finally { if (child.isAlive()) { child.destroyForcibly(); child.waitFor(2, TimeUnit.SECONDS); } }
    }
    private static String owned(String... args) throws Exception {
        final var all = new ArrayList<String>(List.of("shell", "run-as", PACKAGE)); all.addAll(List.of(args));
        return command(null, all.toArray(String[]::new));
    }
    private static void incarnation() throws Exception {
        final var name = owned("cat", "/proc/" + pid + "/cmdline");
        require(name.indexOf('\0') > 0 && name.substring(0, name.indexOf('\0')).equals(PACKAGE + ":i2p_prepare"), "Wrong worker process");
        final String stat = owned("cat", "/proc/" + pid + "/stat");
        final String[] fields = stat.substring(stat.lastIndexOf(')') + 1).strip().split("\\s+");
        require(Long.parseLong(fields[19]) == ticks, "Original worker incarnation changed");
        require(owned("cat", "/proc/" + pid + "/status").lines()
                .anyMatch(line -> line.startsWith("Uid:") && Integer.parseInt(line.split("\\s+")[1]) == uid), "Wrong original UID");
    }
    private static Field field(ObjectReference object, String name) {
        final var value = object.referenceType().fieldByName(name);
        require(value != null, "Missing actual field " + object.referenceType().name() + "." + name); return value;
    }
    private static ObjectReference object(ObjectReference owner, String name) {
        final var value = owner.getValue(field(owner, name)); require(value instanceof ObjectReference, "Missing owned object " + name);
        return (ObjectReference) value;
    }
    private static Value invoke(ObjectReference object, ThreadReference thread, String name, String signature, Value... args) throws Exception {
        final var method = ((ClassType) object.referenceType()).concreteMethodByName(name, signature);
        require(method != null, "Missing actual method " + name + signature);
        return object.invokeMethod(thread, method, List.of(args), ObjectReference.INVOKE_SINGLE_THREADED);
    }
    private static ClassType type(VirtualMachine vm, String name) {
        final var values = vm.classesByName(name); require(values.size() == 1, "One loaded actual class required: " + name);
        return (ClassType) values.getFirst();
    }
    private static BreakpointRequest breakpoint(VirtualMachine vm, String name, String method, String signature) {
        final var methods = type(vm, name).methodsByName(method, signature);
        require(methods.size() == 1, "One exact breakpoint method required");
        final var point = vm.eventRequestManager().createBreakpointRequest(methods.getFirst().location());
        point.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD); point.enable(); return point;
    }
    private static String quote(String text) { return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""; }

    private static Value call(ClassType type, ThreadReference thread, String name, String signature, Value... args) throws Exception {
        final var m = type.concreteMethodByName(name, signature); require(m != null, "Missing static method " + name);
        return type.invokeMethod(thread, m, List.of(args), ObjectReference.INVOKE_SINGLE_THREADED);
    }
    private static ClassType load(VirtualMachine vm, ThreadReference thread, String name) throws Exception {
        call(type(vm, "java.lang.Class"), thread, "forName", "(Ljava/lang/String;)Ljava/lang/Class;", vm.mirrorOf(name));
        return type(vm, name);
    }
    private static int number(ObjectReference o, String field) { return ((IntegerValue) o.getValue(field(o, field))).value(); }
    private static long scalar(ObjectReference o, String field) { return ((LongValue) o.getValue(field(o, field))).value(); }
    public static void main(String[] args) throws Exception {
        require(args.length == 9, "port adb serial pid uid ticks nonce output guestPort required");
        adb=args[1]; serial=args[2]; pid=Integer.parseInt(args[3]); uid=Integer.parseInt(args[4]); ticks=Long.parseLong(args[5]); nonce=args[6]; output=Path.of(args[7]);
        require(serial.equals("emulator-5556") && nonce.matches("[a-f0-9]{32}"), "Owned disposable arguments required");
        final int guestPort = Integer.parseInt(args[8]); require(guestPort > 1024 && guestPort <= 65535, "Owned reverse port required");
        incarnation();
        final var connector=Bootstrap.virtualMachineManager().attachingConnectors().stream().filter(c->c.name().equals("com.sun.jdi.SocketAttach")).findFirst().orElseThrow();
        final var options=connector.defaultArguments(); options.get("hostname").setValue("127.0.0.1"); options.get("port").setValue(args[0]); options.get("timeout").setValue("10000");
        final var vm=connector.attach(options);
        final long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(420);
        final String runtimeName=PACKAGE+".i2p.I2pRouterRuntime";
        BreakpointRequest entry=null;
        final var prepare=vm.eventRequestManager().createClassPrepareRequest(); prepare.addClassFilter(runtimeName); prepare.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
        if (vm.classesByName(runtimeName).isEmpty()) prepare.enable(); else entry=breakpoint(vm,runtimeName,"run","(ZJLjava/lang/String;Lcrypto/crab/app/purl/i2p/I2pProcessIdentity$Snapshot;Ljava/lang/String;Ljava/lang/String;[BLandroid/os/IBinder;)V");
        final var exit=vm.eventRequestManager().createMethodExitRequest(); exit.addClassFilter("net.i2p.router.transport.ntcp.NTCPWireBudget"); exit.setSuspendPolicy(EventRequest.SUSPEND_ALL); exit.enable();
        ObjectReference runtime=null, input=null, outputChannel=null, buffer=null;
        boolean finalWrite=false; long received=0, sent=0;
        command(nonce.getBytes(java.nio.charset.StandardCharsets.US_ASCII), "shell","run-as",PACKAGE,"sh","-c","'cat > code_cache/i2p-byte-"+nonce+".ack.tmp && mv code_cache/i2p-byte-"+nonce+".ack.tmp code_cache/i2p-byte-"+nonce+".ack'");
        try {
            while (System.nanoTime()<until) {
                final var events=vm.eventQueue().remove(1000); if(events==null)continue;
                try {
                    for(final var event:events) {
                        if(event instanceof VMDisconnectEvent) throw new IllegalStateException("Premature VM loss");
                        if(event instanceof ClassPrepareEvent) {
                            prepare.disable(); entry=breakpoint(vm,runtimeName,"run","(ZJLjava/lang/String;Lcrypto/crab/app/purl/i2p/I2pProcessIdentity$Snapshot;Ljava/lang/String;Ljava/lang/String;[BLandroid/os/IBinder;)V");
                        } else if(event instanceof BreakpointEvent hit && hit.request()==entry) {
                            entry.disable(); final var thread=hit.thread(); runtime=thread.frame(0).thisObject(); runtime.disableCollection();
                            final var addressType=load(vm,thread,"java.net.InetSocketAddress");
                            final var address=addressType.newInstance(thread,addressType.concreteMethodByName("<init>","(Ljava/lang/String;I)V"),List.of(vm.mirrorOf("127.0.0.1"),vm.mirrorOf(guestPort)),ObjectReference.INVOKE_SINGLE_THREADED);
                            final var socketType=load(vm,thread,"java.nio.channels.SocketChannel");
                            input=(ObjectReference)call(socketType,thread,"open","(Ljava/net/SocketAddress;)Ljava/nio/channels/SocketChannel;",address); input.disableCollection();
                            outputChannel=(ObjectReference)call(socketType,thread,"open","(Ljava/net/SocketAddress;)Ljava/nio/channels/SocketChannel;",address); outputChannel.disableCollection();
                            buffer=(ObjectReference)call(load(vm,thread,"java.nio.ByteBuffer"),thread,"allocateDirect","(I)Ljava/nio/ByteBuffer;",vm.mirrorOf(16384)); buffer.disableCollection();
                        } else if(event instanceof MethodExitEvent hit && hit.method().name().equals("transportStarting")) {
                            exit.disable(); require(runtime!=null && input!=null && buffer!=null,"Original runtime channels required");
                            final var thread=hit.thread(); final var bindingType=type(vm,"net.i2p.router.transport.ntcp.NTCPWireBudget");
                            final var binding=object((ObjectReference)bindingType.getValue(bindingType.fieldByName("INSTALLED")),"value"); final var budget=object(binding,"budget");
                            require(budget.uniqueID()==object(runtime,"wireBudget").uniqueID(),"Actual installed production authority required");
                            require(((LongValue) type(vm,"net.i2p.router.transport.ntcp.WireBudget").getValue(type(vm,"net.i2p.router.transport.ntcp.WireBudget").fieldByName("LIMIT_BYTES"))).value()==268435456L,"Unchanged ordinary ceiling required");
                            final var snapshot=(ObjectReference)invoke(budget,thread,"snapshot","()Lnet/i2p/router/transport/ntcp/WireBudget$Snapshot;");
                            require(scalar(snapshot,"received")==0 && scalar(snapshot,"sent")==0 && scalar(snapshot,"total")==0 && number(snapshot,"peers")==0 && number(snapshot,"reseeds")==0 && number(snapshot,"peerLimit")>0,"Zero actual starting counters required");
                            final var peer=(ObjectReference)invoke(budget,thread,"reservePeer","()Lnet/i2p/router/transport/ntcp/WireBudget$Lease;");
                            final var reseed=(ObjectReference)invoke(budget,thread,"reserveReseed","()Lnet/i2p/router/transport/ntcp/WireBudget$Lease;");
                            invoke(peer,thread,"bind","(Ljava/nio/channels/SocketChannel;)V",input); invoke(reseed,thread,"bind","(Ljava/nio/channels/SocketChannel;)V",outputChannel);
                            Files.writeString(output.resolve("channels-bound"),nonce,StandardOpenOption.CREATE_NEW);
                            final long ordinaryLimit=268435456L, prefix=(ordinaryLimit-24576)/2;
                            while(received<prefix) {
                                require(System.nanoTime()<until,"Bounded finite transfer deadline");
                                final int length=(int)Math.min(16384,prefix-received);
                                invoke(buffer,thread,"clear","()Ljava/nio/Buffer;"); invoke(buffer,thread,"limit","(I)Ljava/nio/Buffer;",vm.mirrorOf(length));
                                int read=0;
                                while(read<length) { int count=((IntegerValue)invoke(peer,thread,"read","(Ljava/nio/ByteBuffer;)I",buffer)).value(); require(count>0,"Actual producer bytes required"); read+=count; received+=count; }
                                invoke(buffer,thread,"flip","()Ljava/nio/Buffer;");
                                int wrote=0;
                                while(wrote<length) { int count=((IntegerValue)invoke(reseed,thread,"write","(Ljava/nio/ByteBuffer;)I",buffer)).value(); require(count>0,"Actual receiver write required"); wrote+=count; sent+=count; }
                            }
                            invoke(buffer,thread,"clear","()Ljava/nio/Buffer;"); int read=0;
                            while(read<16384) { int count=((IntegerValue)invoke(peer,thread,"read","(Ljava/nio/ByteBuffer;)I",buffer)).value(); require(count>0,"Final producer bytes required"); read+=count; received+=count; }
                            require(received==134221824 && sent==134205440,"Actual below-limit prefix and final read required");
                            invoke(buffer,thread,"flip","()Ljava/nio/Buffer;");
                            Files.writeString(output.resolve("before-final-write.json"),"{\"nonce\":"+quote(nonce)+",\"received\":"+received+",\"sent\":"+sent+",\"limit\":268435456,\"buffer\":16384,\"same_installed_budget\":true,\"zero_starting_counts\":true}\n",StandardOpenOption.CREATE_NEW);
                            finalWrite=true;
                            while(sent<received) { int count=((IntegerValue)invoke(reseed,thread,"write","(Ljava/nio/ByteBuffer;)I",buffer)).value(); require(count>0,"Final actual write required"); sent+=count; }
                            throw new IllegalStateException("Byte ceiling returned without private retirement");
                        }
                    }
                } finally { try { events.resume(); } catch(VMDisconnectedException gone) { if(!finalWrite)throw gone; } }
            }
            throw new IllegalStateException("Actual finite fence observation deadline");
        } catch(VMDisconnectedException retired) {
            require(finalWrite && received==134221824 && sent>=134205440 && sent<134213632,"Retirement must occur inside the actual ceiling-crossing write");
            Files.writeString(output.resolve("private-retirement.json"),"{\"nonce\":"+quote(nonce)+",\"vm_disconnected_during_final_write\":true}\n",StandardOpenOption.CREATE_NEW);
        } finally { try { vm.dispose(); } catch(VMDisconnectedException gone) { } }
    }
}
