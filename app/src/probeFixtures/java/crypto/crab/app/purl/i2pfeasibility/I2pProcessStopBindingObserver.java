package crypto.crab.app.purl.i2pfeasibility;

/** Test-only binding facts. A terminal binding is provisional, never ACK or process-death proof. */
public final class I2pProcessStopBindingObserver {
    private enum State { NEW, CONNECTED, NORMAL_STOP_REQUESTED, TERMINAL, FAILED }
    private final String expectedComponent;
    private State state = State.NEW;
    private String failure;

    public I2pProcessStopBindingObserver(String expectedComponent) {
        if (expectedComponent == null || expectedComponent.isEmpty())
            throw new IllegalArgumentException("Missing expected component");
        this.expectedComponent = expectedComponent;
    }

    /** Exactly one connection to the explicitly requested concrete component. */
    public synchronized String connected(String component) {
        if (state == State.FAILED) return failure;
        if (!expectedComponent.equals(component)) return fail("Wrong process service component");
        if (state != State.NEW) return fail("Replacement binding");
        state = State.CONNECTED;
        return null;
    }

    /** Called only on the normal validated observation/status path, never abort cleanup. */
    public synchronized String requestNormalStop() {
        if (state == State.FAILED) return failure;
        if (state == State.NORMAL_STOP_REQUESTED || state == State.TERMINAL)
            return fail("Duplicate normal Stop request");
        if (state != State.CONNECTED) return fail("Normal Stop before connection");
        state = State.NORMAL_STOP_REQUESTED;
        return null;
    }

    /** ACK delivery may precede or follow this fact; independent retirement proofs stay outside. */
    public synchronized String bindingDied(String component) {
        if (state == State.FAILED) return failure;
        if (!expectedComponent.equals(component)) return fail("Wrong terminal binding component");
        if (state == State.TERMINAL) return fail("Duplicate terminal binding");
        if (state != State.NORMAL_STOP_REQUESTED) return fail("Binding died before normal explicit Stop");
        state = State.TERMINAL;
        return null;
    }

    public synchronized String failure() { return failure; }

    private String fail(String reason) {
        failure = reason;
        state = State.FAILED;
        return reason;
    }
}
