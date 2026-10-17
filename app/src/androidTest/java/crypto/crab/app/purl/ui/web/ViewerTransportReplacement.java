package crypto.crab.app.purl.ui.web;

import java.lang.reflect.Field;

import crypto.crab.app.purl.tor.TorController;
import okhttp3.OkHttpClient;

/** Explicit negative fixture: same generation/endpoint, different exact client, no notification. */
final class ViewerTransportReplacement implements AutoCloseable {
    private final TorController controller;
    private final Field current;
    private final Object previous;

    ViewerTransportReplacement(TorController controller, OkHttpClient replacement) throws Exception {
        this.controller=controller;
        current=TorController.class.getDeclaredField("current"); current.setAccessible(true); previous=current.get(controller);
        TorController.Snapshot before=controller.snapshot();
        var constructor=TorController.Snapshot.class.getDeclaredConstructor(TorController.State.class,TorController.Failure.class,
                long.class,long.class,OkHttpClient.class,java.net.InetSocketAddress.class);
        constructor.setAccessible(true);
        Object changed=constructor.newInstance(before.state,before.failure,before.generation,value(before,"verifiedAt"),replacement,value(before,"endpoint"));
        current.set(controller,changed);
    }
    private static Object value(Object object,String name) throws Exception { Field field=object.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(object); }
    @Override public void close() throws Exception { current.set(controller,previous); }
}
