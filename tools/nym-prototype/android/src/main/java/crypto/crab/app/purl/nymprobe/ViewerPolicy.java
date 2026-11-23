package crypto.crab.app.purl.nymprobe;

import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.Set;

/** Diagnostic allowlist only; no DNS or general public-address inference. */
final class ViewerPolicy {
    static final Set<String> HOSTS = Set.of("zecsite.org", "api.ipify.org");
    static URI admit(String value) throws IOException {
        try {
            URI url = new URI(value);
            String host = url.getHost();
            if (!"https".equalsIgnoreCase(url.getScheme()) || host == null
                    || !HOSTS.contains(host.toLowerCase(Locale.ROOT))
                    || (url.getPort() != -1 && url.getPort() != 443)
                    || url.getRawUserInfo() != null || url.getRawFragment() != null) {
                throw new IOException("Destination refused");
            }
            return url;
        } catch (java.net.URISyntaxException | IllegalArgumentException error) {
            throw new IOException("Invalid destination", error);
        }
    }
    static URI redirect(URI from, String location) throws IOException {
        if (location == null || location.length() > 2048) throw new IOException("Invalid redirect");
        try { return admit(from.resolve(location).toString()); }
        catch (IllegalArgumentException error) { throw new IOException("Invalid redirect", error); }
    }
    static String connectHost(String authority) throws IOException {
        URI url = admit("https://" + authority + "/");
        if (url.getPort() != 443 || !authority.equalsIgnoreCase(url.getHost() + ":443")) {
            throw new IOException("Exact HTTPS CONNECT authority required");
        }
        return url.getHost().toLowerCase(Locale.ROOT);
    }
    /** Reapply only the measured preserved-or-dropped query shape to a fresh probe request. */
    static String equivalentRedirect(String originalStart,String observedFinal,String freshStart) throws IOException {
        URI original=admit(originalStart), observed=admit(observedFinal), fresh=admit(freshStart);
        if(!original.getHost().equals(fresh.getHost()) || !original.getPath().equals(fresh.getPath())) {
            throw new IOException("Different redirect source");
        }
        String query;
        if(java.util.Objects.equals(observed.getRawQuery(),original.getRawQuery()))query=fresh.getQuery();
        else if(observed.getRawQuery()==null)query=null;
        else throw new IOException("Unmeasured redirect query rewrite");
        try { return admit(new URI(observed.getScheme(),null,observed.getHost(),observed.getPort(),observed.getPath(),query,null).toString()).toString(); }
        catch(java.net.URISyntaxException error) { throw new IOException(error); }
    }
    private ViewerPolicy() {}
}
