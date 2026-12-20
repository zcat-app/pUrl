package crypto.crab.app.purl.live;

import java.nio.charset.StandardCharsets;

/** General byte-transfer policy, separate from archive/package decoder admission. */
public final class LiveFilePolicy {
    // Keep deprecated int-sized offer fields representable on 32-bit Go targets.
    // This is an implementation boundary, not a Wormhole protocol restriction.
    public static final long MAX_BYTES = Integer.MAX_VALUE;
    public static final int MAX_MIB = 2047, RECOMMENDED_MIB = 128;
    public static final long WORKING_BYTES = 128L*1024*1024;
    public static final long SHORT_SESSION_MAX_BYTES = 16L*1024*1024;
    public static final long SHORT_SESSION_MS = 5L*60*1000;
    public static final long MAX_SESSION_MS = 2L*60*60*1000;
    public static final long OFFER_DECISION_MS = 60L*1000;
    public static final long IDLE_TIMEOUT_MS = 60L*1000;
    public static long configuredBytes(int mib) {
        if(mib<1 || mib>MAX_MIB)throw new IllegalArgumentException("File limit outside supported range");
        return mib*1024L*1024;
    }
    public static long sendSessionMillis(long length) {
        if(length<0 || length>MAX_BYTES)throw new IllegalArgumentException("Send length outside supported range");
        return length<=SHORT_SESSION_MAX_BYTES ? SHORT_SESSION_MS : MAX_SESSION_MS;
    }
    private LiveFilePolicy() { }

    public static String reviewedName(boolean selectedPost) {
        return selectedPost ? "selected-post.purlpost" : "raw-saved-page.mht";
    }

    public static String offeredName(String displayName) {
        if (displayName == null || displayName.isEmpty() || displayName.length()>255 || displayName.equals(".")
                || displayName.equals("..") || Character.isWhitespace(displayName.codePointAt(0)) || Character.isWhitespace(displayName.codePointBefore(displayName.length()))
                || Character.isSpaceChar(displayName.codePointAt(0)) || Character.isSpaceChar(displayName.codePointBefore(displayName.length()))
                || displayName.indexOf('/') >= 0 || displayName.indexOf('\\') >= 0
                || displayName.getBytes(StandardCharsets.UTF_8).length > 255) return "shared-file.bin";
        for (int at = 0; at < displayName.length();) {
            final int cp = displayName.codePointAt(at);
            final int type = Character.getType(cp);
            if (Character.isISOControl(cp) || type == Character.FORMAT
                    || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR
                    || cp >= 0xd800 && cp <= 0xdfff) return "shared-file.bin";
            at += Character.charCount(cp);
        }
        return displayName;
    }
}
