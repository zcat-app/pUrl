// Opt-in host JDI functional fault driver. Never an Android build input.
import com.sun.jdi.*;
import com.sun.jdi.event.*;
import com.sun.jdi.request.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class I2pWriteFault {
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

    public static void main(String[] args) throws Exception {
        require(args.length == 8, "port adb serial pid uid ticks nonce output required");
        adb = args[1]; serial = args[2]; pid = Integer.parseInt(args[3]); uid = Integer.parseInt(args[4]);
        ticks = Long.parseLong(args[5]); nonce = args[6]; output = Path.of(args[7]);
        require(serial.matches("emulator-[0-9]+") && nonce.matches("[a-f0-9]{32}") && pid > 0 && uid >= 0 && ticks > 0,
                "Disposable exact-incarnation arguments required");
        incarnation();
        final var connector = Bootstrap.virtualMachineManager().attachingConnectors().stream()
                .filter(c -> c.name().equals("com.sun.jdi.SocketAttach")).findFirst().orElseThrow();
        final var values = connector.defaultArguments(); values.get("hostname").setValue("127.0.0.1");
        values.get("port").setValue(args[0]); values.get("timeout").setValue("10000");
        final var vm = connector.attach(values);
        boolean proofPublished = false;
        final long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(70);
        try {
            final var runtimePoint = breakpoint(vm, PACKAGE + ".i2p.I2pRouterRuntime", "pause", "()V");
            final var writePoint = breakpoint(vm, "net.i2p.data.router.RouterInfo", "writeBytes", "(Ljava/io/OutputStream;)V");
            long entryId = -1, writerId = -1;
            String expectedPath = null;
            String routerRoot = null;
            while (System.nanoTime() < limit) {
                final var events = vm.eventQueue().remove(1000); if (events == null) continue;
                boolean hold = false;
                try {
                    for (final var event : events) {
                        if (event instanceof VMDisconnectEvent) { require(proofPublished, "Worker lost before controlled write"); return; }
                        if (!(event instanceof BreakpointEvent hit)) continue;
                        final var thread = hit.thread();
                        if (hit.request() == runtimePoint) {
                            final var runtime = thread.frame(0).thisObject();
                            if (!((BooleanValue) runtime.getValue(field(runtime, "ready"))).value()) continue;
                            runtimePoint.disable();
                            final var bindingClass = type(vm, "net.i2p.router.transport.ntcp.NTCPWireBudget");
                            final var installed = (ObjectReference) bindingClass.getValue(bindingClass.fieldByName("INSTALLED"));
                            final var binding = object(installed, "value");
                            require(object(binding, "budget").uniqueID() == object(runtime, "wireBudget").uniqueID(), "Wrong production wire authority");
                            final var context = object(binding, "context");
                            final var rootFile = (ObjectReference) invoke(context, thread, "getRouterDir", "()Ljava/io/File;");
                            routerRoot = ((StringReference) invoke(rootFile, thread, "getCanonicalPath", "()Ljava/lang/String;")).value();
                            require(routerRoot.matches("/data/(?:data|user/0)/crypto\\.crab\\.app\\.purl/no_backup/i2p-router-v1"), "Actual canonical owned router root required");
                            final var router = (ObjectReference) invoke(context, thread, "router", "()Lnet/i2p/router/Router;");
                            final var info = (ObjectReference) invoke(router, thread, "getRouterInfo", "()Lnet/i2p/data/router/RouterInfo;");
                            final var hash = (ObjectReference) invoke(router, thread, "getRouterHash", "()Lnet/i2p/data/Hash;");
                            require(((BooleanValue) invoke(info, thread, "isValid", "()Z")).value(), "Current signed descriptor required");
                            require(((IntegerValue) invoke(info, thread, "getNetworkId", "()I")).value() == 2, "Wrong public network");
                            final var db = (ObjectReference) invoke(context, thread, "netDb", "()Lnet/i2p/router/NetworkDatabaseFacade;");
                            final var store = object(db, "_ds"); final var writer = object(store, "_writer");
                            final var relative = ((StringReference) invoke(store, thread, "getRouterInfoName", "(Lnet/i2p/data/Hash;)Ljava/lang/String;", hash)).value();
                            final var directory = ((StringReference) invoke(object(store, "_dbDir"), thread, "getAbsolutePath", "()Ljava/lang/String;")).value();
                            expectedPath = directory + "/" + relative;
                            require(expectedPath.startsWith(routerRoot + "/")
                                    && expectedPath.substring(routerRoot.length() + 1).matches("netDb/(r[A-Za-z0-9~\\-]/)?routerInfo-[A-Za-z0-9~+=\\-]{44}\\.dat"), "Exact original store cache path required");
                            final var candidates = new ArrayList<ThreadReference>();
                            for (final var candidate : vm.allThreads()) {
                                final var target = candidate.referenceType().fieldByName("target");
                                if (target != null && candidate.getValue(target) instanceof ObjectReference value && value.uniqueID() == writer.uniqueID())
                                    candidates.add(candidate);
                            }
                            require(candidates.size() == 1 && candidates.getFirst().name().equals("DBWriter"), "Original upstream writer thread required");
                            writerId = candidates.getFirst().uniqueID(); entryId = info.uniqueID();
                            invoke(writer, thread, "queue", "(Lnet/i2p/data/Hash;Lnet/i2p/data/DatabaseEntry;)V", hash, info);
                            // Wake the original queue consumer without its ten-minute wait;
                            // no file/counter/clock/descriptor bytes are altered here.
                            candidates.getFirst().interrupt();
                        } else if (hit.request() == writePoint && entryId >= 0
                                && thread.uniqueID() == writerId && thread.frame(0).thisObject().uniqueID() == entryId) {
                            final var frames = thread.frames(0, Math.min(8, thread.frameCount()));
                            require(frames.stream().anyMatch(f -> f.location().declaringType().name().equals("net.i2p.router.networkdb.kademlia.PersistentDataStore")
                                    && f.location().method().name().equals("write")), "Actual upstream write caller required");
                            require(frames.stream().anyMatch(f -> f.location().declaringType().name().equals("net.i2p.router.networkdb.kademlia.PersistentDataStore$Writer")
                                    && f.location().method().name().equals("run")), "Original writer consumer required");
                            final var linked = new ArrayList<Integer>();
                            final var inventory = command(null, true, "shell", "run-as", PACKAGE, "ls", "-l", "/proc/" + pid + "/fd");
                            for (final var line : inventory.split("\n")) {
                                final int arrow = line.indexOf(" -> ");
                                if (arrow < 0 || !line.substring(arrow + 4).equals(expectedPath)) continue;
                                final var columns = line.substring(0, arrow).strip().split("\\s+");
                                final int candidate = Integer.parseInt(columns[columns.length - 1]);
                                final var candidateFlags = owned("cat", "/proc/" + pid + "/fdinfo/" + candidate).lines()
                                        .filter(value -> value.startsWith("flags:")).toList();
                                require(candidateFlags.size() == 1, "Actual candidate flags required");
                                final long mode = Long.parseLong(candidateFlags.getFirst().substring(6).strip(), 8) & 3;
                                if (mode == 1 || mode == 2) linked.add(candidate);
                            }
                            require(linked.size() == 1, "Unique actual writable queued-descriptor FD required");
                            final int fd = linked.getFirst();
                            require(fd >= 0 && fd < 1024, "Admitted actual descriptor required");
                            final var fdPath = "/proc/" + pid + "/fd/" + fd;
                            final var path = owned("readlink", fdPath);
                            final var prefix = routerRoot + "/";
                            require(path.startsWith(prefix) && path.substring(prefix.length()).matches("netDb/(r[A-Za-z0-9~\\-]/)?routerInfo-[A-Za-z0-9~+=\\-]{44}\\.dat"), "Exact owned netDb path required");
                            final var actual = owned("stat", "-L", "-c", "%d:%i:%s:%u:%h:%f", fdPath);
                            require(actual.equals(owned("stat", "-c", "%d:%i:%s:%u:%h:%f", path)), "FD/path inode mismatch");
                            final var facts = actual.split(":"); require(facts.length == 6 && facts[2].equals("0")
                                    && facts[3].equals(Integer.toString(uid)) && facts[4].equals("1")
                                    && (Integer.parseInt(facts[5], 16) & 0170000) == 0100000, "Actual truncated owned regular file required");
                            final var infoText = owned("cat", "/proc/" + pid + "/fdinfo/" + fd);
                            final var flag = infoText.lines().filter(line -> line.startsWith("flags:")).toList(); require(flag.size() == 1, "FD flags required");
                            final long flags = Long.parseLong(flag.getFirst().substring(6).strip(), 8);
                            require((flags & 3) == 1 || (flags & 3) == 2, "Actual writable descriptor required");
                            final var clock = type(vm, "android.os.SystemClock");
                            final long at = ((LongValue) clock.invokeMethod(thread, clock.concreteMethodByName("elapsedRealtime", "()J"), List.of(), ObjectReference.INVOKE_SINGLE_THREADED)).value();
                            incarnation();
                            final String proof = "{\"nonce\":" + quote(nonce) + ",\"pid\":" + pid + ",\"uid\":" + uid
                                    + ",\"ticks\":" + ticks + ",\"fd\":" + fd + ",\"device\":" + facts[0] + ",\"inode\":" + facts[1]
                                    + ",\"size\":0,\"links\":1,\"path\":" + quote(path.substring(prefix.length()))
                                    + ",\"captured_elapsed_ms\":" + at + ",\"writer_runnable_matched\":true,\"original_write_stack\":true}\n";
                            Files.writeString(output.resolve("write-proof.json"), proof, StandardOpenOption.CREATE_NEW);
                            command(proof.getBytes(java.nio.charset.StandardCharsets.UTF_8), "shell", "run-as", PACKAGE, "sh", "-c",
                                    "'umask 077; cat > code_cache/i2p-write-" + nonce + ".json.tmp && mv code_cache/i2p-write-"
                                            + nonce + ".json.tmp code_cache/i2p-write-" + nonce + ".json'");
                            proofPublished = true; hold = true; writePoint.disable();
                            final long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                            while (System.nanoTime() < until) {
                                final var terminal = vm.eventQueue().remove(200);
                                if (terminal == null) continue;
                                for (final var last : terminal) if (last instanceof VMDisconnectEvent) return;
                                terminal.resume();
                            }
                            throw new IllegalStateException("No controlled worker retirement while write held");
                        }
                    }
                } finally { if (!hold) events.resume(); }
            }
            throw new IllegalStateException("Actual upstream write breakpoint deadline");
        } catch (VMDisconnectedException stopped) { require(proofPublished, "Worker disconnected without actual write proof"); }
        finally { try { vm.dispose(); } catch (VMDisconnectedException alreadyGone) { } }
    }
}
