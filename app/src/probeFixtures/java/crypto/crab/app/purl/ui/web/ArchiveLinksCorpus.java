package crypto.crab.app.purl.ui.web;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Synthetic inputs shared by host and device experiments. */
public final class ArchiveLinksCorpus {
    private ArchiveLinksCorpus() { }
    public static byte[] archive(String html, String location) {
        return multipart("", part("<root>", location, html));
    }
    public static String part(String id, String location, String html) {
        return "Content-Type: text/html; charset=UTF-8\r\nContent-ID: " + id
                + "\r\nContent-Location: " + location + "\r\nContent-Transfer-Encoding: base64\r\n\r\n"
                + Base64.getMimeEncoder(76, new byte[]{13, 10}).encodeToString(html.getBytes(StandardCharsets.UTF_8));
    }
    public static byte[] multipart(String params, String... parts) {
        StringBuilder out = new StringBuilder("MIME-Version: 1.0\r\nContent-Type: multipart/related; "
                + "type=\"text/html\"; boundary=probe" + params + "\r\n\r\n");
        for (String part : parts) out.append("--probe\r\n").append(part).append("\r\n");
        return out.append("--probe--\r\n").toString().getBytes(StandardCharsets.UTF_8);
    }
}
