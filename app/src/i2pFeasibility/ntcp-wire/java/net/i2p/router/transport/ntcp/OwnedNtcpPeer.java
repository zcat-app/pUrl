package net.i2p.router.transport.ntcp;

import net.i2p.data.router.RouterAddress;
import net.i2p.data.router.RouterInfo;
import net.i2p.data.i2np.DataMessage;
import net.i2p.router.JobImpl;
import net.i2p.router.OutNetMessage;
import net.i2p.router.Router;
import net.i2p.router.RouterContext;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual maintained NTCP callers, diagnostic-only. One instance per private process. */
public final class OwnedNtcpPeer {
    private static final AtomicBoolean CREATED = new AtomicBoolean();
    public static final int MESSAGE_BYTES = 16 * 1024;
    public static final int MAX_BATCH = 16;
    public static final int DIAGNOSTIC_KIB_PER_SECOND = 1024;
    private final Router router;
    private final RouterContext context;
    public final WireBudget budget;
    private NTCPTransport transport;
    private volatile RouterInfo remote;
    private final AtomicInteger receivedMessages = new AtomicInteger();

    public OwnedNtcpPeer(File freshRoot, int port, WireBudget.TerminalOwner terminal) throws Exception {
        require(CREATED.compareAndSet(false, true), "One router per process");
        require(port > 1024 && port < 65536, "Explicit owned loopback port");
        require(freshRoot.isDirectory() && freshRoot.list() != null && freshRoot.list().length == 0,
                "Fresh owned router state required");
        requireLoopbackOnly();
        // Bounded diagnostic logs; ordinary defaults must not stringify every stress payload.
        final var logger = new File(freshRoot, "logger.config");
        Files.writeString(logger.toPath(), "logger.defaultLevel=WARN\nlogger.displayOnScreen=false\n"
                + "logger.logFileSize=64k\nlogger.logRotationLimit=2\nlogger.logBufferSize=8\n"
                + "logger.consoleBufferSize=8\nlogger.dropOnOverflow=true\nlogger.gzip=false\n",
                StandardOpenOption.CREATE_NEW);
        final var props = new Properties();
        props.setProperty("loggerConfigLocation", logger.getCanonicalPath());
        props.setProperty("router.keepHistory", "false");
        for (String name : new String[]{"base", "config", "router", "app", "log", "pid", "temp"})
            props.setProperty("i2p.dir." + name, freshRoot.getCanonicalPath());
        props.setProperty("router.configLocation", new File(freshRoot, "router.config").getCanonicalPath());
        props.setProperty("i2p.naming.impl", "net.i2p.client.naming.DummyNamingService");
        for (String name : new String[]{"i2p.dummyClientFacade", "i2p.dummyNetDb", "i2p.dummyPeerManager",
                "i2p.dummyTunnelManager", "i2p.vmCommSystem", "i2np.udp.enable", "i2np.upnp.enable",
                "routerconsole.geoip.enable", "i2np.ntcp.autoport", "i2np.ntcp.autoip"})
            props.setProperty(name, "false");
        for (String name : new String[]{"time.disabled", "router.reseedDisable", "i2cp.disableInterface",
                "i2np.ntcp.enable", "i2np.allowLocal"}) props.setProperty(name, "true");
        props.setProperty("i2np.ntcp.hostname", "127.0.0.1");
        props.setProperty("i2np.ntcp.bindInterface", "127.0.0.1");
        props.setProperty("i2np.ntcp.port", Integer.toString(port));
        props.setProperty("i2np.ntcp.ipv6", "false");
        props.setProperty("router.networkID", "3");
        props.setProperty("router.maxParticipatingTunnels", "0");
        props.setProperty("router.buildHandlerThreads", "1");
        props.setProperty("router.sharePercentage", "0");
        for (String direction : new String[]{"inbound", "outbound"}) {
            props.setProperty("i2np.bandwidth." + direction + "KBytesPerSecond", Integer.toString(DIAGNOSTIC_KIB_PER_SECOND));
            props.setProperty("i2np.bandwidth." + direction + "BurstKBytesPerSecond", Integer.toString(DIAGNOSTIC_KIB_PER_SECOND));
            props.setProperty("router." + direction + "Pool.length", "0");
            props.setProperty("router." + direction + "Pool.lengthVariance", "0");
            props.setProperty("router." + direction + "Pool.quantity", "1");
            props.setProperty("router." + direction + "Pool.backupQuantity", "0");
        }
        for (String name : new String[]{"jbigi.enable", "jcpuid.enable", "i2p.dir.migrate"}) System.setProperty(name, "false");
        for (String name : new String[]{"I2P_DISABLE_DNS_CACHE_OVERRIDE", "I2P_DISABLE_HTTP_KEEPALIVE_OVERRIDE",
                "I2P_DISABLE_TIMEZONE_OVERRIDE", "I2P_DISABLE_OUTPUT_OVERRIDE"}) System.setProperty(name, "true");
        router = new Router(props); router.setKillVMOnEnd(false); context = router.getContext();
        require(router.getNetworkID() == 3, "Private test network");
        budget = new WireBudget(terminal); NTCPWireBudget.install(context, budget);
    }

    public void start() throws Exception {
        requireLoopbackOnly(); router.runRouter();
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            requireLoopbackOnly();
            final var transports = context.commSystem().getTransports();
            if (router.getRouterInfo() != null && router.getRouterInfo().isValid()
                    && transports.size() == 1 && transports.get("NTCP") instanceof NTCPTransport ntcp
                    && ntcp.isAlive() && !ntcp.getCurrentAddresses().isEmpty()) {
                transport = ntcp;
                require(ntcp.allowLocal(), "Owned local peers admitted");
                require(budget.snapshot().peerLimit == ntcp.getMaxConnections(), "Actual startup binding");
                require(!context.netDb().reseedChecker().inProgress(), "No automatic reseed");
                // A bounded diagnostic destination after the unchanged real NTCP parser. No
                // response, retained payload, extra job, or warning/hex dump per DataMessage.
                require(context.inNetMessagePool().registerHandlerJobBuilder(DataMessage.MESSAGE_TYPE,
                        (message, identity, hash) -> {
                            require(message instanceof DataMessage data && data.getData().length == MESSAGE_BYTES,
                                    "Exact owned payload");
                            receivedMessages.incrementAndGet(); return null;
                        }) == null, "No ordinary DataMessage handler replaced");
                return;
            }
            Thread.sleep(20);
        }
        throw new IllegalStateException("Actual NTCP startup deadline");
    }

    /** Only a signed copy sent to the other owned test peer advertises its counted relay. */
    public byte[] descriptorForRelay(int relayPort) throws Exception {
        require(transport != null && relayPort > 1024 && relayPort < 65536, "Ready relay");
        final var copy = new RouterInfo(router.getRouterInfo());
        final var addresses = new ArrayList<RouterAddress>();
        for (RouterAddress address : copy.getAddresses()) {
            require(Arrays.equals(address.getIP(), new byte[]{127, 0, 0, 1}), "Loopback publication only");
            final var options = new Properties(); options.putAll(address.getOptions());
            options.setProperty("host", "127.0.0.1"); options.setProperty("port", Integer.toString(relayPort));
            final var relayed = new RouterAddress(); relayed.setTransportStyle(address.getTransportStyle());
            relayed.setCost(address.getCost()); relayed.setOptions(options); addresses.add(relayed);
        }
        require(addresses.size() == 1, "One owned NTCP address");
        copy.setAddresses(addresses); copy.sign(context.keyManager().getSigningPrivateKey());
        require(copy.isValid() && copy.getNetworkId() == 3, "Signed private relay descriptor");
        final var output = new ByteArrayOutputStream(); copy.writeBytes(output);
        require(output.size() <= 8192, "Descriptor bound"); return output.toByteArray();
    }

    public void selectRemote(byte[] descriptor) throws Exception {
        require(remote == null && descriptor != null && descriptor.length <= 8192, "One remote identity");
        final var input = new ByteArrayInputStream(descriptor); final var peer = new RouterInfo(); peer.readBytes(input);
        require(input.available() == 0 && peer.isValid() && peer.getNetworkId() == 3
                && !peer.getHash().equals(router.getRouterHash()), "Exact distinct owned descriptor");
        require(peer.getAddresses().size() == 1, "One remote endpoint");
        for (RouterAddress address : peer.getAddresses())
            require(Arrays.equals(address.getIP(), new byte[]{127, 0, 0, 1}) && address.getPort() > 1024,
                    "Remote loopback only");
        remote = peer;
    }

    /** At most16 outstanding real I2NP messages; completion is the transport's actual send job. */
    public void sendBatch(int count) throws Exception {
        requireLoopbackOnly(); require(remote != null && count > 0 && count <= MAX_BATCH, "Bounded selected peer batch");
        final var done = new CountDownLatch(count); final var failed = new AtomicInteger();
        for (int n = 0; n < count; n++) {
            budget.requireOpen();
            final var message = new DataMessage(context); final byte[] bytes = new byte[MESSAGE_BYTES];
            context.random().nextBytes(bytes); message.setData(bytes); message.setMessageExpiration(context.clock().now() + 30000);
            require(transport.bid(remote, message.getMessageSize()) != null, "Actual transport bid");
            final var outbound = new OutNetMessage(context, message, context.clock().now() + 30000, 100, remote);
            outbound.setOnSendJob(new JobImpl(context) {
                @Override public String getName() { return "pURL owned NTCP sent"; }
                @Override public void runJob() { done.countDown(); }
            });
            outbound.setOnFailedSendJob(new JobImpl(context) {
                @Override public String getName() { return "pURL owned NTCP refused"; }
                @Override public void runJob() { failed.incrementAndGet(); done.countDown(); }
            });
            transport.send(outbound);
        }
        require(done.await(30, TimeUnit.SECONDS) && failed.get() == 0, "Actual bounded NTCP send completion");
    }

    public long[] observe() throws Exception {
        requireLoopbackOnly(); final var snapshot = budget.snapshot(); long receiveBuffers = 0, sendBuffers = 0;
        int inbound = 0, outbound = 0;
        for (NTCPConnection connection : transport.getPeers()) {
            if (connection.isInbound()) inbound++; else outbound++;
            final var channel = connection.getChannel();
            require(channel != null && channel.socket().getInetAddress().isLoopbackAddress(), "Owned loopback channel");
            receiveBuffers += channel.socket().getReceiveBufferSize(); sendBuffers += channel.socket().getSendBufferSize();
        }
        return new long[]{snapshot.received, snapshot.sent, snapshot.total, snapshot.peers, snapshot.reseeds,
                snapshot.peerLimit, inbound, outbound, receiveBuffers, sendBuffers, receivedMessages.get()};
    }

    /** Actual socket tuples, independently matched to the relay's socket tuples by the test. */
    public int[] endpoints() throws Exception {
        requireLoopbackOnly(); final var peers = transport.getPeers();
        require(peers.size() <= 2, "Bounded fixture endpoint observation");
        final int[] endpoints = new int[peers.size() * 3]; int offset = 0;
        for (NTCPConnection connection : peers) {
            final var channel = connection.getChannel();
            require(channel != null && channel.socket().getInetAddress().isLoopbackAddress(), "Local actual endpoint");
            endpoints[offset++] = channel.socket().getLocalPort();
            endpoints[offset++] = channel.socket().getPort();
            endpoints[offset++] = connection.isInbound() ? 1 : 0;
        }
        require(offset == endpoints.length, "Stable endpoint observation"); return endpoints;
    }

    public void disconnectRemote() throws Exception {
        require(remote != null, "Remote selected"); transport.forceDisconnect(remote.getHash());
        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline && budget.snapshot().peers != 0) Thread.sleep(10);
        require(budget.snapshot().peers == 0 && transport.getPeers().isEmpty(), "Actual channel cleanup releases occupancy");
    }

    /** The separate selected emulator must have no non-loopback network path. Never changes device settings. */
    public static void requireLoopbackOnly() throws Exception {
        final var interfaces = NetworkInterface.getNetworkInterfaces();
        require(interfaces != null, "Interface facts unavailable");
        while (interfaces.hasMoreElements()) {
            final var network = interfaces.nextElement();
            require(!network.isUp() || network.isLoopback() || !network.getInetAddresses().hasMoreElements(),
                    "Non-loopback interface active");
        }
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
