package crypto.crab.app.purl.ui.web;

import java.io.IOException;

/** One native destination for one accepted capture. Collection owns it through writer retirement. */
abstract class ArchiveCapture {
    abstract String destination();
    abstract boolean beginNative();
    abstract void complete(String result);
    abstract void refuseBeforeInvocation();
    abstract void invocationFailed(RuntimeException error);
    abstract ArchiveTransferWorker.Receipt collect() throws IOException;
}
