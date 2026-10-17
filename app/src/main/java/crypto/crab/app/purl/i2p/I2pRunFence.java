package crypto.crab.app.purl.i2p;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;

import java.io.IOException;
import java.util.function.IntSupplier;

/** Same-incarnation parent admission observation, not Binder-alive/readiness inference. */
final class I2pRunFence extends Binder {
    static final int TERMINAL = 0, OWNED = 1, CONFIGURATION_GAP = 2;
    private static final String TOKEN = "crypto.crab.app.purl.i2p.RUN_FENCE_1";
    private final IntSupplier observed;
    I2pRunFence(IntSupplier observed) { this.observed = observed; }
    @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (code != FIRST_CALL_TRANSACTION) return super.onTransact(code, data, reply, flags);
        if (getCallingUid() != Process.myUid() || reply == null) return false;
        data.enforceInterface(TOKEN); reply.writeNoException(); reply.writeInt(observed.getAsInt()); return true;
    }
    static int read(IBinder parent) throws IOException {
        if (parent == null) throw new IOException("Missing parent RUN fence");
        final var request = Parcel.obtain(); final var response = Parcel.obtain();
        try {
            request.writeInterfaceToken(TOKEN);
            if (!parent.transact(FIRST_CALL_TRANSACTION, request, response, 0)) throw new IOException("Parent admission refused");
            response.readException(); int value = response.readInt();
            if (value < TERMINAL || value > CONFIGURATION_GAP) throw new IOException("Invalid parent admission");
            return value;
        } catch (RemoteException | RuntimeException unavailable) { throw new IOException("Parent admission unavailable", unavailable); }
        finally { response.recycle(); request.recycle(); }
    }
}
