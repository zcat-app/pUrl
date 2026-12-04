package crypto.crab.app.purl.ui.web;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Bounded, address-free adapter trace for one explicitly observed load. Install and remove on the UI thread. */
public final class ViewerAdapterProbe {
    public record Outcome(int status, String failure) { }

    private final AtomicReference<Outcome> main = new AtomicReference<>();
    private final AtomicReference<Outcome> favicon = new AtomicReference<>();
    private final AtomicInteger otherResponses = new AtomicInteger();
    private final Consumer<WebActivity.AdapterOutcome> observer = observation -> {
        switch (observation.resource()) {
            case DOCUMENT -> main.set(new Outcome(observation.status(), observation.failure().name()));
            case FAVICON -> favicon.set(new Outcome(observation.status(), observation.failure().name()));
            case OTHER -> otherResponses.incrementAndGet();
        }
    };

    private ViewerAdapterProbe() { }

    public static ViewerAdapterProbe install(WebActivity activity) {
        if (activity.adapterOutcomeObserverForTests != null) throw new IllegalStateException("Adapter probe already installed");
        final var probe = new ViewerAdapterProbe();
        activity.adapterOutcomeObserverForTests = probe.observer;
        return probe;
    }

    public void uninstall(WebActivity activity) {
        if (activity.adapterOutcomeObserverForTests == observer) activity.adapterOutcomeObserverForTests = null;
    }

    public Outcome main() { return main.get(); }
    public Outcome favicon() { return favicon.get(); }
    public int otherResponses() { return otherResponses.get(); }
}
