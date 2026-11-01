package crypto.crab.app.purl.ui.cleaning;

import androidx.annotation.StringRes;

import crypto.crab.app.purl.R;
import crypto.crab.app.purl.enums.FastCleanEnum;

/**
 * Presentation-only display names of the built-in keep rules. The rule's constant name stays the internal identity (session records, matching,
 * persistence); it is never shown. An unknown identity has no display name and callers use their general wording.
 */
public final class CleaningRuleNames {
    private CleaningRuleNames() { }

    /** The site name resource of a rule; the switch has no default, so a new rule is a compile error until it is named. */
    @StringRes
    public static int of(final FastCleanEnum rule) {
        return switch (rule) {
            case YOUTUBE -> R.string.rule_name_youtube;
            case YOUTU_BE -> R.string.rule_name_youtu_be;
            case ALL_INTERNET -> R.string.rule_name_all_internet;
            case AOL -> R.string.rule_name_aol;
            case ARCHIVE -> R.string.rule_name_archive;
            case ASK -> R.string.rule_name_ask;
            case BAIDU -> R.string.rule_name_baidu;
            case BASE -> R.string.rule_name_base;
            case BING -> R.string.rule_name_bing;
            case BRAVE -> R.string.rule_name_brave;
            case CENTRUM -> R.string.rule_name_centrum;
            case DOGPILE -> R.string.rule_name_dogpile;
            case DUCkDUCK -> R.string.rule_name_duckduck;
            case ECOSIA -> R.string.rule_name_ecosia;
            case EGERIN -> R.string.rule_name_egerin;
            case FIREBALL -> R.string.rule_name_fireball;
            case GOO -> R.string.rule_name_goo;
            case GOOGLE -> R.string.rule_name_google;
            case LYCOS -> R.string.rule_name_lycos;
            case MOJEEK -> R.string.rule_name_mojeek;
            case NAVER -> R.string.rule_name_naver;
            case NATE -> R.string.rule_name_nate;
            case QUANT -> R.string.rule_name_quant;
            case RAMBLER -> R.string.rule_name_rambler;
            case SEZNAM -> R.string.rule_name_seznam;
            case SOGOU -> R.string.rule_name_sogou;
            case SWISSCOWS -> R.string.rule_name_swisscows;
            case YANDEX -> R.string.rule_name_yandex;
            case YAHOO -> R.string.rule_name_yahoo;
            case YOUDAO -> R.string.rule_name_youdao;
            case YEP -> R.string.rule_name_yep;
            case WEBCRAWLER -> R.string.rule_name_webcrawler;
            case WOLFRAM -> R.string.rule_name_wolfram;
        };
    }

    /** The display name resource of a recorded rule identity, or 0 when the identity is not a built-in rule. */
    @StringRes
    public static int of(final String ruleIdentity) {
        if (ruleIdentity == null) return 0;
        try {
            return of(FastCleanEnum.valueOf(ruleIdentity));
        } catch (IllegalArgumentException unknown) {
            return 0;
        }
    }
}
