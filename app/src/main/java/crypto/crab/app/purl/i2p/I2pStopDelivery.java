package crypto.crab.app.purl.i2p;

import java.util.function.BooleanSupplier;

/** One command slot, one original STOP payload. Dispatch never proves worker retirement. */
final class I2pStopDelivery {
    private I2pStopDelivery() { }

    interface Transaction { void send() throws Exception; }

    static void send(BooleanSupplier stillTargeted, Transaction original) throws Exception {
        if (!stillTargeted.getAsBoolean()) return;
        try {
            original.send();
        } catch (Exception failed) {
            if (!stillTargeted.getAsBoolean()) throw failed;
            original.send();
        }
    }
}
