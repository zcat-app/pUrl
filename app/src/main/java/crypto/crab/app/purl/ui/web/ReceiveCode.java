package crypto.crab.app.purl.ui.web;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Local syntax only. A matching code still needs the peer handshake. */
final class ReceiveCode {
    enum Status { EMPTY, TOO_LONG, PREFIX, WORD_COUNT, WORD, VALID }

    private ReceiveCode() {}

    static boolean completeInsertion(String value, int inserted) {
        return inserted == value.length() && wordsMissing(value) <= 0;
    }

    // Display only. Empty slots are not words and never repair an invalid code.
    static int wordsMissing(String code) {
        final String[] parts = code.split("-", -1);
        int missing = 6;
        for (int i = 1; i < parts.length; i++) {
            if (!parts[i].isBlank()) missing--;
        }
        return missing;
    }

    static Status check(String code) {
        if (code.length() > 255 || code.getBytes(StandardCharsets.UTF_8).length > 255)
            return Status.TOO_LONG;
        if (code.isBlank()) return Status.EMPTY;
        final String[] parts = code.split("-", -1);
        final String prefix = parts[0];
        if (prefix.isEmpty() || prefix.length() > 10 || prefix.charAt(0) == '0')
            return Status.PREFIX;
        long value = 0;
        for (int i = 0; i < prefix.length(); i++) {
            final char c = prefix.charAt(i);
            if (c < '0' || c > '9') return Status.PREFIX;
            value = value * 10 + (c - '0');
        }
        if (value > 0xffff_ffffL) return Status.PREFIX;
        if (parts.length != 7) return Status.WORD_COUNT;
        for (int i = 1; i < parts.length; i++) {
            if (!(i % 2 == 1 ? ODD : EVEN).contains(parts[i])) return Status.WORD;
        }
        return Status.VALID;
    }

    // Mirror liveDeliveryNative/src/main/go/core/wordlist/wordlist.go in byte order.
    // deliverycore/receive_operation.go checks Odd first. ReceiveCodeTest checks parity.
    private static final Set<String> ODD = Set.of(
            "adroitness", "adviser", "aftermath", "aggregate", "alkali", "almighty", "amulet", "amusement",
            "antenna", "applicant", "apollo", "armistice", "article", "asteroid", "atlantic", "atmosphere",
            "autopsy", "babylon", "backwater", "barbecue", "belowground", "bifocals", "bodyguard", "bookseller",
            "borderline", "bottomless", "bradbury", "bravado", "brazilian", "breakaway", "burlington", "businessman",
            "butterfat", "camelot", "candidate", "cannonball", "capricorn", "caravan", "caretaker", "celebrate",
            "cellulose", "certify", "chambermaid", "cherokee", "chicago", "clergyman", "coherence", "combustion",
            "commando", "company", "component", "concurrent", "confidence", "conformist", "congregate", "consensus",
            "consulting", "corporate", "corrosion", "councilman", "crossover", "crucifix", "cumbersome", "customer",
            "dakota", "decadence", "december", "decimal", "designing", "detector", "detergent", "determine",
            "dictator", "dinosaur", "direction", "disable", "disbelief", "disruptive", "distortion", "document",
            "embezzle", "enchanting", "enrollment", "enterprise", "equation", "equipment", "escapade", "eskimo",
            "everyday", "examine", "existence", "exodus", "fascinate", "filament", "finicky", "forever",
            "fortitude", "frequency", "gadgetry", "galveston", "getaway", "glossary", "gossamer", "graduate",
            "gravity", "guitarist", "hamburger", "hamilton", "handiwork", "hazardous", "headwaters", "hemisphere",
            "hesitate", "hideaway", "holiness", "hurricane", "hydraulic", "impartial", "impetus", "inception",
            "indigo", "inertia", "infancy", "inferno", "informant", "insincere", "insurgent", "integrate",
            "intention", "inventive", "istanbul", "jamaica", "jupiter", "leprosy", "letterhead", "liberty",
            "maritime", "matchmaker", "maverick", "medusa", "megaton", "microscope", "microwave", "midsummer",
            "millionaire", "miracle", "misnomer", "molasses", "molecule", "montana", "monument", "mosquito",
            "narrative", "nebula", "newsletter", "norwegian", "october", "ohio", "onlooker", "opulent",
            "orlando", "outfielder", "pacific", "pandemic", "pandora", "paperweight", "paragon", "paragraph",
            "paramount", "passenger", "pedigree", "pegasus", "penetrate", "perceptive", "performance", "pharmacy",
            "phonetic", "photograph", "pioneer", "pocketful", "politeness", "positive", "potato", "processor",
            "provincial", "proximate", "puberty", "publisher", "pyramid", "quantity", "racketeer", "rebellion",
            "recipe", "recover", "repellent", "replica", "reproduce", "resistor", "responsive", "retraction",
            "retrieval", "retrospect", "revenue", "revival", "revolver", "sandalwood", "sardonic", "saturday",
            "savagery", "scavenger", "sensation", "sociable", "souvenir", "specialist", "speculate", "stethoscope",
            "stupendous", "supportive", "surrender", "suspicious", "sympathy", "tambourine", "telephone", "therapist",
            "tobacco", "tolerance", "tomorrow", "torpedo", "tradition", "travesty", "trombonist", "truncated",
            "typewriter", "ultimate", "undaunted", "underfoot", "unicorn", "unify", "universe", "unravel",
            "upcoming", "vacancy", "vagabond", "vertigo", "virginia", "visitor", "vocalist", "voyager",
            "warranty", "waterloo", "whimsical", "wichita", "wilmington", "wyoming", "yesteryear", "yucatan");

    private static final Set<String> EVEN = Set.of(
            "aardvark", "absurd", "accrue", "acme", "adrift", "adult", "afflict", "ahead",
            "aimless", "algol", "allow", "alone", "ammo", "ancient", "apple", "artist",
            "assume", "athens", "atlas", "aztec", "baboon", "backfield", "backward", "banjo",
            "beaming", "bedlamp", "beehive", "beeswax", "befriend", "belfast", "berserk", "billiard",
            "bison", "blackjack", "blockade", "blowtorch", "bluebird", "bombast", "bookshelf", "brackish",
            "breadline", "breakup", "brickyard", "briefcase", "burbank", "button", "buzzard", "cement",
            "chairlift", "chatter", "checkup", "chisel", "choking", "chopper", "christmas", "clamshell",
            "classic", "classroom", "cleanup", "clockwork", "cobra", "commence", "concert", "cowbell",
            "crackdown", "cranky", "crowfoot", "crucial", "crumpled", "crusade", "cubic", "dashboard",
            "deadbolt", "deckhand", "dogsled", "dragnet", "drainage", "dreadful", "drifter", "dropper",
            "drumbeat", "drunken", "dupont", "dwelling", "eating", "edict", "egghead", "eightball",
            "endorse", "endow", "enlist", "erase", "escape", "exceed", "eyeglass", "eyetooth",
            "facial", "fallout", "flagpole", "flatfoot", "flytrap", "fracture", "framework", "freedom",
            "frighten", "gazelle", "geiger", "glitter", "glucose", "goggles", "goldfish", "gremlin",
            "guidance", "hamlet", "highchair", "hockey", "indoors", "indulge", "inverse", "involve",
            "island", "jawbone", "keyboard", "kickoff", "kiwi", "klaxon", "locale", "lockup",
            "merit", "minnow", "miser", "mohawk", "mural", "music", "necklace", "neptune",
            "newborn", "nightbird", "oakland", "obtuse", "offload", "optic", "orca", "payday",
            "peachy", "pheasant", "physique", "playhouse", "pluto", "preclude", "prefer", "preshrunk",
            "printer", "prowler", "pupil", "puppy", "python", "quadrant", "quiver", "quota",
            "ragtime", "ratchet", "rebirth", "reform", "regain", "reindeer", "rematch", "repay",
            "retouch", "revenge", "reward", "rhythm", "ribcage", "ringbolt", "robust", "rocker",
            "ruffled", "sailboat", "sawdust", "scallion", "scenic", "scorecard", "scotland", "seabird",
            "select", "sentence", "shadow", "shamrock", "showgirl", "skullcap", "skydive", "slingshot",
            "slowdown", "snapline", "snapshot", "snowcap", "snowslide", "solo", "southward", "soybean",
            "spaniel", "spearhead", "spellbind", "spheroid", "spigot", "spindle", "spyglass", "stagehand",
            "stagnate", "stairway", "standard", "stapler", "steamship", "sterling", "stockman", "stopwatch",
            "stormy", "sugar", "surmount", "suspense", "sweatband", "swelter", "tactics", "talon",
            "tapeworm", "tempest", "tiger", "tissue", "tonic", "topmost", "tracker", "transit",
            "trauma", "treadmill", "trojan", "trouble", "tumor", "tunnel", "tycoon", "uncut",
            "unearth", "unwind", "uproot", "upset", "upshot", "vapor", "village", "virus",
            "vulcan", "waffle", "wallet", "watchword", "wayside", "willow", "woodlark", "zulu");
}
