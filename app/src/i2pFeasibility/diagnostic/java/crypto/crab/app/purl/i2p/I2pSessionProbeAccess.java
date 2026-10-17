package crypto.crab.app.purl.i2p;

import net.i2p.client.streaming.I2PSocketManager;
import java.util.Properties;
import java.util.function.BooleanSupplier;

/** Opt-in source only. The fixture keeps a raw reference for supported fault injection/observations. */
public final class I2pSessionProbeAccess {
    private I2pSessionProbeAccess() { }
    public static Properties options(Properties supplied) { return I2pOwnedSession.fixedOptions(supplied); }
    public static I2pOwnedSession adopt(I2PSocketManager manager, BooleanSupplier current,
                                       I2pOwnedSession.Retirement retirement) {
        return new I2pOwnedSession(manager, current, retirement);
    }
}
