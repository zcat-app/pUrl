package crypto.crab.app.purl;
public final class SharingServersDeadlineBridge {
    private SharingServersDeadlineBridge() { }
    public static <A extends android.app.Activity> void onActivity(androidx.test.core.app.ActivityScenario<A> scenario,
            androidx.test.core.app.ActivityScenario.ActivityAction<A> action, long remaining) {
        BoundedActivityAction.onActivity(scenario, action, remaining);
    }
}
