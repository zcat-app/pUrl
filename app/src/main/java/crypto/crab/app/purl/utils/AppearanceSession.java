package crypto.crab.app.purl.utils;

import java.util.HashSet;
import java.util.Set;

/** Main-thread presentation pin. Configuration gaps never activate a new appearance. */
public final class AppearanceSession {
    private final Set<Object> owners = new HashSet<>();
    private Appearance.Effective active;
    public Appearance.Effective attach(Object owner, Appearance desired, boolean systemDark) {
        if (active == null) active = desired.effective(systemDark);
        owners.add(owner);
        return active;
    }
    public void detach(Object owner, boolean changingConfiguration) {
        if (!owners.remove(owner)) return;
        if (owners.isEmpty() && !changingConfiguration) active = null;
    }
    public boolean pending(Appearance desired, boolean systemDark) {
        return active != null && !active.equals(desired.effective(systemDark));
    }
}
