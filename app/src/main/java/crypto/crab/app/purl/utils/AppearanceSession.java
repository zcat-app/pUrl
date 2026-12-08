package crypto.crab.app.purl.utils;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Main-thread presentation pin shared by every attached appearance owner. */
public final class AppearanceSession {
    private final Map<Object, String> owners = new IdentityHashMap<>();
    private final Set<String> replacing = new HashSet<>();
    private Appearance.Effective active;
    public Appearance.Effective attach(Object owner, Appearance desired, boolean systemDark) {
        if (active == null) active = desired.effective(systemDark);
        owners.put(owner, null);
        return active;
    }

    /** Match a saved Activity identity after Android has attached its replacement context. */
    public void created(Object owner, String identity) {
        if (!owners.containsKey(owner)) return;
        owners.put(owner, identity);
        replacing.remove(identity);
    }

    public void detach(Object owner, boolean changingConfiguration) {
        if (!owners.containsKey(owner)) return;
        final String identity = owners.remove(owner);
        if (changingConfiguration && identity != null) replacing.add(identity);
        if (owners.isEmpty() && replacing.isEmpty() && !changingConfiguration) active = null;
    }

    public boolean apply(Set<?> knownIdleOwners, Appearance.Effective desired) {
        if (!replacing.isEmpty() || owners.containsValue(null) || !owners.keySet().equals(knownIdleOwners)
                || active == null || active.equals(desired)) return false;
        active = desired;
        return true;
    }

    /** Recover the former pin when admission did not bind any replacement context. */
    public void restore(Appearance.Effective attempted, Appearance.Effective previous) {
        if (attempted.equals(active)) active = previous;
    }

    public boolean pending(Appearance desired, boolean systemDark) {
        return active != null && !active.equals(desired.effective(systemDark));
    }
}
