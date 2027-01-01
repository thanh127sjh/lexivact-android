package com.lexivact.app.domain.reading

import java.util.Locale

/**
 * Pure Kotlin offline English lemmatizer for tap-to-lookup in Reading passages.
 *
 * Strips surrounding punctuation and possessive suffixes, checks common irregular
 * verbs/nouns/adjectives, and yields ordered suffix-stripped candidates so the
 * offline glossary DAO can match the underlying headword.
 */
object SimpleLemmatizer {

    private val NON_CVC_TRAILING_CONSONANTS = setOf('w', 'x', 'y')

    private val IRREGULAR_LEMMAS: Map<String, String> = mapOf(
        // Be / Have / Do / Modals
        "am" to "be",
        "is" to "be",
        "are" to "be",
        "was" to "be",
        "were" to "be",
        "been" to "be",
        "being" to "be",
        "has" to "have",
        "had" to "have",
        "does" to "do",
        "did" to "do",
        "done" to "do",
        "goes" to "go",
        "went" to "go",
        "gone" to "go",
        // Irregular verbs
        "arose" to "arise",
        "arisen" to "arise",
        "awoke" to "awake",
        "awoken" to "awake",
        "bore" to "bear",
        "borne" to "bear",
        "born" to "bear",
        "beat" to "beat",
        "beaten" to "beat",
        "became" to "become",
        "began" to "begin",
        "begun" to "begin",
        "bent" to "bend",
        "bet" to "bet",
        "bit" to "bite",
        "bitten" to "bite",
        "bled" to "bleed",
        "blew" to "blow",
        "blown" to "blow",
        "broke" to "break",
        "broken" to "break",
        "bred" to "breed",
        "brought" to "bring",
        "built" to "build",
        "burnt" to "burn",
        "bought" to "buy",
        "caught" to "catch",
        "chose" to "choose",
        "chosen" to "choose",
        "clung" to "cling",
        "came" to "come",
        "crept" to "creep",
        "dealt" to "deal",
        "dug" to "dig",
        "drew" to "draw",
        "drawn" to "draw",
        "dreamt" to "dream",
        "drank" to "drink",
        "drunk" to "drink",
        "drove" to "drive",
        "driven" to "drive",
        "ate" to "eat",
        "eaten" to "eat",
        "fell" to "fall",
        "fallen" to "fall",
        "fed" to "feed",
        "felt" to "feel",
        "fought" to "fight",
        "found" to "find",
        "fled" to "flee",
        "flung" to "fling",
        "flew" to "fly",
        "flown" to "fly",
        "forbade" to "forbid",
        "forbidden" to "forbid",
        "forgot" to "forget",
        "forgotten" to "forget",
        "forgave" to "forgive",
        "forgiven" to "forgive",
        "froze" to "freeze",
        "frozen" to "freeze",
        "got" to "get",
        "gotten" to "get",
        "gave" to "give",
        "given" to "give",
        "ground" to "grind",
        "grew" to "grow",
        "grown" to "grow",
        "hung" to "hang",
        "heard" to "hear",
        "hid" to "hide",
        "hidden" to "hide",
        "held" to "hold",
        "kept" to "keep",
        "knelt" to "kneel",
        "knew" to "know",
        "known" to "know",
        "laid" to "lay",
        "led" to "lead",
        "leant" to "lean",
        "leapt" to "leap",
        "learnt" to "learn",
        "left" to "leave",
        "lent" to "lend",
        "lay" to "lie",
        "lain" to "lie",
        "lit" to "light",
        "lost" to "lose",
        "made" to "make",
        "meant" to "mean",
        "met" to "meet",
        "mistook" to "mistake",
        "mistaken" to "mistake",
        "overcame" to "overcome",
        "oversaw" to "oversee",
        "overseen" to "oversee",
        "paid" to "pay",
        "proven" to "prove",
        "ran" to "run",
        "rang" to "ring",
        "rung" to "ring",
        "rose" to "rise",
        "risen" to "rise",
        "said" to "say",
        "saw" to "see",
        "seen" to "see",
        "sought" to "seek",
        "sold" to "sell",
        "sent" to "send",
        "sewn" to "sew",
        "shook" to "shake",
        "shaken" to "shake",
        "shone" to "shine",
        "shot" to "shoot",
        "shown" to "show",
        "shrank" to "shrink",
        "shrunk" to "shrink",
        "sang" to "sing",
        "sung" to "sing",
        "sank" to "sink",
        "sunk" to "sink",
        "sat" to "sit",
        "slept" to "sleep",
        "slid" to "slide",
        "smelt" to "smell",
        "sown" to "sow",
        "spoke" to "speak",
        "spoken" to "speak",
        "sped" to "speed",
        "spelt" to "spell",
        "spent" to "spend",
        "spilt" to "spill",
        "spun" to "spin",
        "spat" to "spit",
        "spoilt" to "spoil",
        "sprang" to "spring",
        "sprung" to "spring",
        "stood" to "stand",
        "stole" to "steal",
        "stolen" to "steal",
        "stuck" to "stick",
        "stung" to "sting",
        "stank" to "stink",
        "stunk" to "stink",
        "strode" to "stride",
        "stridden" to "stride",
        "struck" to "strike",
        "stricken" to "strike",
        "strove" to "strive",
        "striven" to "strive",
        "swore" to "swear",
        "sworn" to "swear",
        "swept" to "sweep",
        "swam" to "swim",
        "swum" to "swim",
        "swung" to "swing",
        "took" to "take",
        "taken" to "take",
        "taught" to "teach",
        "tore" to "tear",
        "torn" to "tear",
        "told" to "tell",
        "thought" to "think",
        "threw" to "throw",
        "thrown" to "throw",
        "trod" to "tread",
        "trodden" to "tread",
        "underwent" to "undergo",
        "undergone" to "undergo",
        "understood" to "understand",
        "undertook" to "undertake",
        "undertaken" to "undertake",
        "woke" to "wake",
        "woken" to "wake",
        "wore" to "wear",
        "worn" to "wear",
        "wove" to "weave",
        "woven" to "weave",
        "wept" to "weep",
        "won" to "win",
        "wound" to "wind",
        "withdrew" to "withdraw",
        "withdrawn" to "withdraw",
        "withstood" to "withstand",
        "wrung" to "wring",
        "wrote" to "write",
        "written" to "write",
        // Irregular nouns
        "children" to "child",
        "men" to "man",
        "women" to "woman",
        "people" to "person",
        "mice" to "mouse",
        "geese" to "goose",
        "teeth" to "tooth",
        "feet" to "foot",
        "oxen" to "ox",
        "lice" to "louse",
        "cacti" to "cactus",
        "fungi" to "fungus",
        "nuclei" to "nucleus",
        "radii" to "radius",
        "stimuli" to "stimulus",
        "alumni" to "alumnus",
        "syllabi" to "syllabus",
        "analyses" to "analysis",
        "bases" to "basis",
        "crises" to "crisis",
        "diagnoses" to "diagnosis",
        "hypotheses" to "hypothesis",
        "oases" to "oasis",
        "parentheses" to "parenthesis",
        "syntheses" to "synthesis",
        "theses" to "thesis",
        "criteria" to "criterion",
        "phenomena" to "phenomenon",
        "curricula" to "curriculum",
        "bacteria" to "bacterium",
        "media" to "medium",
        "data" to "datum",
        "appendices" to "appendix",
        "indices" to "index",
        "matrices" to "matrix",
        "vertices" to "vertex",
        // Irregular comparatives & superlatives
        "better" to "good",
        "best" to "good",
        "worse" to "bad",
        "worst" to "bad",
        "farther" to "far",
        "farthest" to "far",
        "further" to "far",
        "furthest" to "far",
        "less" to "little",
        "least" to "little",
        "more" to "much",
        "most" to "much"
    )

    fun candidateLemmas(rawToken: String): List<String> {
        val base = normalizeToken(rawToken) ?: return emptyList()
        val candidates = LinkedHashSet<String>()
        candidates.add(base)

        IRREGULAR_LEMMAS[base]?.let { candidates.add(it) }

        addIngCandidates(base, candidates)
        addEdCandidates(base, candidates)
        addPluralOrVerbSCandidates(base, candidates)
        addComparativeSuperlativeCandidates(base, candidates)
        addAdverbCandidates(base, candidates)

        return candidates.toList()
    }

    private fun normalizeToken(rawToken: String): String? {
        val normalizedQuotes = rawToken
            .trim()
            .lowercase(Locale.ROOT)
            .replace('\u2019', '\'')
            .replace('\u2018', '\'')

        val strippedOuter = normalizedQuotes.trim { !it.isLetterOrDigit() }
        if (strippedOuter.isEmpty()) return null

        val withoutPossessive = if (strippedOuter.endsWith("'s") && strippedOuter.length > 2) {
            strippedOuter.dropLast(2).trim { !it.isLetterOrDigit() }
        } else {
            strippedOuter
        }

        return withoutPossessive.ifEmpty { null }
    }

    private fun addIngCandidates(base: String, out: MutableSet<String>) {
        if (!base.endsWith("ing") || base.length <= 4) return
        val stem = base.dropLast(3)
        if (base.endsWith("ying")) {
            out.add(stem)
            if (base.length <= 6) {
                out.add(base.dropLast(4) + "ie")
            }
            return
        }
        addStemCandidates(stem, out)
    }

    private fun addEdCandidates(base: String, out: MutableSet<String>) {
        if (!base.endsWith("ed") || base.length <= 3) return
        if (base.endsWith("ied") && base.length > 4) {
            out.add(base.dropLast(3) + "y")
        }
        val stem = base.dropLast(2)
        addStemCandidates(stem, out)
    }

    private fun addPluralOrVerbSCandidates(base: String, out: MutableSet<String>) {
        when {
            base.endsWith("ies") && base.length > 4 -> {
                out.add(base.dropLast(3) + "y")
                out.add(base.dropLast(1))
            }
            base.endsWith("ves") && base.length > 4 -> {
                out.add(base.dropLast(3) + "f")
                out.add(base.dropLast(3) + "fe")
                out.add(base.dropLast(1))
            }
            base.endsWith("es") && base.length > 3 -> {
                val sibilantOrO = base.endsWith("ches") ||
                    base.endsWith("shes") ||
                    base.endsWith("sses") ||
                    base.endsWith("xes") ||
                    base.endsWith("zes") ||
                    base.endsWith("oes")
                if (sibilantOrO) {
                    out.add(base.dropLast(2))
                    out.add(base.dropLast(1))
                } else {
                    out.add(base.dropLast(1))
                    out.add(base.dropLast(2))
                }
            }
            base.endsWith("s") &&
                !base.endsWith("ss") &&
                !base.endsWith("us") &&
                !base.endsWith("is") &&
                base.length > 2 -> {
                out.add(base.dropLast(1))
            }
        }
    }

    private fun addComparativeSuperlativeCandidates(base: String, out: MutableSet<String>) {
        when {
            base.endsWith("ier") && base.length > 4 -> out.add(base.dropLast(3) + "y")
            base.endsWith("er") && base.length > 3 -> addStemCandidates(base.dropLast(2), out)
        }
        when {
            base.endsWith("iest") && base.length > 5 -> out.add(base.dropLast(4) + "y")
            base.endsWith("est") && base.length > 4 -> addStemCandidates(base.dropLast(3), out)
        }
    }

    private fun addAdverbCandidates(base: String, out: MutableSet<String>) {
        if (base.endsWith("ily") && base.length > 4) {
            out.add(base.dropLast(3) + "y")
        } else if (base.endsWith("ly") && base.length > 3) {
            if (base.endsWith("bly") || base.endsWith("ply")) {
                out.add(base.dropLast(1) + "e")
            }
            out.add(base.dropLast(2))
        }
    }

    private fun addStemCandidates(stem: String, out: MutableSet<String>) {
        if (stem.hasTrailingDoubleConsonant()) {
            out.add(stem.dropLast(1))
            out.add(stem)
        } else if (stem.looksLikeShortCvc()) {
            out.add(stem + "e")
            out.add(stem)
        } else {
            out.add(stem)
            out.add(stem + "e")
        }
    }

    private fun Char.isVowel(): Boolean =
        this == 'a' || this == 'e' || this == 'i' || this == 'o' || this == 'u'

    private fun String.hasTrailingDoubleConsonant(): Boolean =
        length >= 3 && last() == this[lastIndex - 1] && !last().isVowel()

    private fun String.looksLikeShortCvc(): Boolean =
        length >= 3 &&
            !last().isVowel() &&
            last() !in NON_CVC_TRAILING_CONSONANTS &&
            this[lastIndex - 1].isVowel() &&
            !this[lastIndex - 2].isVowel()
}
