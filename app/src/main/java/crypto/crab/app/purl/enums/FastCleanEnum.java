package crypto.crab.app.purl.enums;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Offline essential-parameter defaults for explicit HTTP(S) hosts. */
public enum FastCleanEnum {
    YOUTUBE("v", "youtube.com"),
    YOUTU_BE("v", "youtu.be"),

    ALL_INTERNET("q", "alltheinternet.com"),
    AOL("q", "search.aol.com"),
    ARCHIVE("query", "archive.org"),
    ASK("q", "ask.com"),
    BAIDU("wd", "baidu.com"),
    BASE("lookfor", "base-search.net"),
    BING("q", "bing.com"),
    BRAVE("q", "search.brave.com"),
    CENTRUM("q", "search.centrum.cz"),
    DOGPILE("q", "dogpile.com"),
    DUCkDUCK("q", "duckduckgo.com"),
    ECOSIA("q", "ecosia.org"),
    EGERIN("s", "egerin.com"),
    FIREBALL("q", "fireball.com"),
    GOO("MT", "search.goo.ne.jp"),
    // Snapshot of https://www.google.com/supported_domains, 2026-10-03 (187 domains).
    // Explicit domains: neither a public suffix nor a provider-shaped label proves ownership.
    GOOGLE("q",
            "google.com", "google.ad", "google.ae", "google.com.af", "google.com.ag", "google.al",
            "google.am", "google.co.ao", "google.com.ar", "google.as", "google.at", "google.com.au",
            "google.az", "google.ba", "google.com.bd", "google.be", "google.bf", "google.bg",
            "google.com.bh", "google.bi", "google.bj", "google.com.bn", "google.com.bo", "google.com.br",
            "google.bs", "google.bt", "google.co.bw", "google.by", "google.com.bz", "google.ca",
            "google.cd", "google.cf", "google.cg", "google.ch", "google.ci", "google.co.ck", "google.cl",
            "google.cm", "google.cn", "google.com.co", "google.co.cr", "google.com.cu", "google.cv",
            "google.com.cy", "google.cz", "google.de", "google.dj", "google.dk", "google.dm",
            "google.com.do", "google.dz", "google.com.ec", "google.ee", "google.com.eg", "google.es",
            "google.com.et", "google.fi", "google.com.fj", "google.fm", "google.fr", "google.ga",
            "google.ge", "google.gg", "google.com.gh", "google.com.gi", "google.gl", "google.gm",
            "google.gr", "google.com.gt", "google.gy", "google.com.hk", "google.hn", "google.hr",
            "google.ht", "google.hu", "google.co.id", "google.ie", "google.co.il", "google.im",
            "google.co.in", "google.iq", "google.is", "google.it", "google.je", "google.com.jm",
            "google.jo", "google.co.jp", "google.co.ke", "google.com.kh", "google.ki", "google.kg",
            "google.co.kr", "google.com.kw", "google.kz", "google.la", "google.com.lb", "google.li",
            "google.lk", "google.co.ls", "google.lt", "google.lu", "google.lv", "google.com.ly",
            "google.co.ma", "google.md", "google.me", "google.mg", "google.mk", "google.ml",
            "google.com.mm", "google.mn", "google.com.mt", "google.mu", "google.mv", "google.mw",
            "google.com.mx", "google.com.my", "google.co.mz", "google.com.na", "google.com.ng",
            "google.com.ni", "google.ne", "google.nl", "google.no", "google.com.np", "google.nr",
            "google.nu", "google.co.nz", "google.com.om", "google.com.pa", "google.com.pe", "google.com.pg",
            "google.com.ph", "google.com.pk", "google.pl", "google.pn", "google.com.pr", "google.ps",
            "google.pt", "google.com.py", "google.com.qa", "google.ro", "google.ru", "google.rw",
            "google.com.sa", "google.com.sb", "google.sc", "google.se", "google.com.sg", "google.sh",
            "google.si", "google.sk", "google.com.sl", "google.sn", "google.so", "google.sm", "google.sr",
            "google.st", "google.com.sv", "google.td", "google.tg", "google.co.th", "google.com.tj",
            "google.tl", "google.tm", "google.tn", "google.to", "google.com.tr", "google.tt",
            "google.com.tw", "google.co.tz", "google.com.ua", "google.co.ug", "google.co.uk",
            "google.com.uy", "google.co.uz", "google.com.vc", "google.co.ve", "google.co.vi",
            "google.com.vn", "google.vu", "google.ws", "google.rs", "google.co.za", "google.co.zm",
            "google.co.zw", "google.cat"),
    LYCOS("q", "search.lycos.com"),
    MOJEEK("q", "mojeek.com", "mojeek.co.uk", "mojeek.de", "mojeek.fr"),
    NAVER("query", "search.naver.com"),
    NATE("q", "search.daum.net"),
    QUANT("q", "qwant.com", "qwant.fr", "qwant.ch", "qwant.de", "qwant.re",
            "qwant.bzh", "qwant.corsica", "qwant.eus", "qwant.net"),
    RAMBLER("query", "rambler.ru"),
    SEZNAM("q", "search.seznam.cz"),
    SOGOU("query", "sogou.com"),
    SWISSCOWS("query", "swisscows.com"),
    // Country hosts published by Yandex; provenance/extension rules: docs/design/cleaning.md.
    YANDEX("text", "yandex.az", "yandex.by", "yandex.co.il", "yandex.com", "yandex.com.am",
            "yandex.com.ge", "yandex.com.tr", "yandex.ee", "yandex.fr", "yandex.kg", "yandex.kz",
            "yandex.lt", "yandex.lv", "yandex.md", "yandex.ru", "yandex.tj", "yandex.tm",
            "yandex.ua", "yandex.uz"),
    YAHOO("p", "search.yahoo.com", "search.yahoo.co.jp", "search.yahoo.co.uk",
            "search.yahoo.de", "search.yahoo.fr", "search.yahoo.it", "search.yahoo.ca",
            "search.yahoo.com.au", "search.yahoo.co.in", "search.yahoo.com.hk",
            "search.yahoo.com.tw", "search.yahoo.co.nz"),
    YOUDAO("word", "youdao.com"),
    YEP("p", "yep.com"),
    WEBCRAWLER("q", "webcrawler.com"),
    WOLFRAM("i", "wolframalpha.com");

    public final String keptParameter;
    private final String[] domains;

    FastCleanEnum(final String keptParameter, final String... domains) {
        this.keptParameter = keptParameter;
        this.domains = domains;
    }

    /** Returns the first matching rule; malformed/partial/non-HTTP input has no defaults. */
    public static FastCleanEnum forUrl(final String baseUrl) {
        if (baseUrl == null) {
            return null;
        }
        try {
            final var uri = new URI(baseUrl);
            if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
                return null;
            }
            var host = uri.getHost();
            if (host == null || uri.getPort() > 65535) {
                return null;
            }
            host = host.toLowerCase(Locale.ROOT);
            if (host.endsWith(".")) {
                host = host.substring(0, host.length() - 1);
            }
            for (final var rule : values()) {
                for (final var domain : rule.domains) {
                    // Deliberately includes dot-delimited subdomains of each listed host.
                    if (host.equals(domain) || host.endsWith("." + domain)) {
                        return rule;
                    }
                }
            }
        } catch (URISyntaxException ignored) {
            // Partial editor input does not activate an essential-parameter rule.
        }
        return null;
    }
}
