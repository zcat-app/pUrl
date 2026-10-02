package crypto.crab.app.purl.enums;

public enum FastCleanEnum {

    //FACEBOOK("", ""),
    YOUTUBE("youtube.com", "v"),
    YOUTU_BE("youtu.be","v"),

    //search engines
    ALL_INTERNET("alltheinternet.com", "q"),
    AOL("search.aol.com", "q"),
    ARCHIVE("archive.org", "query"),
    ASK("ask.com", "q"),
    BAIDU(".baidu.", "wd"),
    BASE(".base-search.net", "lookfor"),
    BING(".bing.com", "q"),
    BRAVE("search.brave.com", "q"),
    CENTRUM("search.centrum.cz", "q"),
    DOGPILE("dogpile.com", "q"),
    DUCkDUCK("duckduckgo.com", "q"),
    ECOSIA(".ecosia.org", "q"),
    EGERIN("egerin.com", "s"),
    FIREBALL("fireball.com", "q"),
    GOO("search.goo.ne.jp","MT"),
    GOOGLE(".google.","q"),
    LYCOS("search.lycos","q"),
    MOJEEK("mojeek.","q"),
    NAVER("search.naver.","query"),
    NATE("search.daum.net", "q"),
    QUANT(".qwant.", "q"),
    RAMBLER("rambler.ru", "query"),
    SEZNAM("search.seznam.", "q"),
    SOGOU(".sogou.", "query"),
    SWISSCOWS("swisscows.com", "query"),
    //STARTPAGE(".startpage.com", ""), //empty
    YANDEX("yandex.","text"),
    YAHOO("search.yahoo","p"),
    YOUDAO("youdao.com","word"),
    YEP("yep.com","p"),
    WEBCRAWLER("webcrawler.com","q"),
    WOLFRAM("wolframalpha.com","i"),

    ;


    public String base;

    public String keptParameter;

    FastCleanEnum(String base, String keptParameter) {
        this.base = base;
        this.keptParameter = keptParameter;
    }


}
