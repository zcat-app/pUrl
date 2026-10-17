package net.i2p.router.transport.ntcp;

import java.nio.channels.ClosedChannelException;
import java.nio.channels.SocketChannel;
import java.util.concurrent.atomic.AtomicReference;
import net.i2p.router.RouterContext;

/** One private-process RouterContext binding, installed before runRouter; never reset or replaced. */
public final class NTCPWireBudget {
    private static final AtomicReference<Binding> INSTALLED = new AtomicReference<Binding>();
    private NTCPWireBudget() { }
    private static final class Binding {
        final RouterContext context;
        final WireBudget budget;
        final AtomicReference<NTCPTransport> transport = new AtomicReference<NTCPTransport>();
        Binding(RouterContext context, WireBudget budget) { this.context = context; this.budget = budget; }
    }
    public static void install(RouterContext context, WireBudget budget) {
        if (context == null || budget == null) throw new IllegalArgumentException("Missing wire authority");
        if (!INSTALLED.compareAndSet(null, new Binding(context, budget)))
            INSTALLED.get().budget.refuse(WireBudget.Cause.OWNERSHIP);
    }
    static WireBudget require(RouterContext context) {
        Binding binding = INSTALLED.get();
        if (binding == null) throw new IllegalStateException("Missing mandatory wire budget");
        if (binding.context != context) binding.budget.refuse(WireBudget.Cause.OWNERSHIP);
        try { binding.budget.requireOpen(); }
        catch (ClosedChannelException closed) { throw new IllegalStateException("Terminal wire budget"); }
        return binding.budget;
    }
    static WireBudget.Lease accepted(RouterContext context, SocketChannel channel) {
        WireBudget.Lease permit = require(context).reservePeer();
        permit.bind(channel);
        return permit;
    }
    static void requireTransport(RouterContext context, NTCPTransport transport) {
        WireBudget budget = require(context);
        if (INSTALLED.get().transport.get() != transport) budget.refuse(WireBudget.Cause.OWNERSHIP);
    }
    static void transportStarting(RouterContext context, NTCPTransport transport, int peerLimit) {
        WireBudget budget = require(context);
        Binding binding = INSTALLED.get();
        NTCPTransport prior = binding.transport.get();
        if (prior == null) {
            if (!binding.transport.compareAndSet(null, transport)) prior = binding.transport.get();
        }
        if (prior != null && prior != transport) budget.refuse(WireBudget.Cause.OWNERSHIP);
        budget.freezePeerLimit(peerLimit);
    }
}
