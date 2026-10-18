package crypto.crab.app.purl.model;

import java.io.IOException;

/** Exact identity/bounds boundary. There is no malware scanner or scan receipt.
 * Current policy is explicitly Not scanned; a future requested scan must add its
 * separately approved exact-byte/coverage/freshness policy and cannot fail open.
 */
final class OwnedRasterAdmission {
    private OwnedRasterAdmission() { }
    static void source(OwnedContentStore.ReadReceipt exact,String mime,int width,int height) throws IOException {
        exact.checkCurrent();dimensions(width,height);
        if(exact.length()<1 || exact.length()>SelectedPostCodec.MAX_PNG_BYTES
                || !("image/png".equals(mime) || "image/jpeg".equals(mime)))throw new IOException("Source raster bounds");
    }
    static void finalPng(OwnedContentStore.ReadReceipt exact,int ordinal,int width,int height,byte[] digest) throws IOException {
        exact.checkCurrent();dimensions(width,height);
        if(exact.length()<1 || exact.length()>SelectedPostCodec.MAX_PACKAGE_BYTES || ordinal<0
                || ordinal>=SelectedPostCodec.MAX_RECORDS || digest==null || digest.length!=32)
            throw new IOException("Final raster identity bounds");
    }
    private static void dimensions(int width,int height) throws IOException {
        if(width<1 || height<1 || width>4096 || height>4096 || (long)width*height>4000000)
            throw new IOException("Raster dimension bounds");
    }
}
