package crypto.crab.app.purl;

/** Exact synthetic SHA256 observations on the minimum Android runtime. */
public final class DeviceTestDigest {
    private DeviceTestDigest() { }
    public static String hex(byte[] digest) {
        if(digest==null || digest.length!=32)throw new IllegalArgumentException("SHA256 digest required");
        final String digits="0123456789abcdef";
        final char[] text=new char[64];
        for(int i=0;i<digest.length;i++){
            final int value=digest[i]&255;
            text[2*i]=digits.charAt(value>>>4);text[2*i+1]=digits.charAt(value&15);
        }
        return new String(text);
    }
}
