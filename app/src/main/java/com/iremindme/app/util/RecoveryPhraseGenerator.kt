package com.iremindme.app.util

import java.security.SecureRandom
import java.util.Locale

/**
 * Generates and validates 12-word recovery phrases using [SecureRandom] over a compact
 * unambiguous word list. Used alongside [RecoveryEnvelopeCrypto] for key recovery.
 */
object RecoveryPhraseGenerator {

    private val WORD_LIST = listOf(
        "amber", "anchor", "apple", "arch", "arrow", "aspen", "atlas", "autumn",
        "badge", "bamboo", "beacon", "berry", "birch", "blade", "bloom", "boulder",
        "breeze", "bridge", "bright", "brook", "canyon", "carbon", "cedar", "chalk",
        "charm", "cipher", "circle", "clay", "cloud", "clover", "cobalt", "comet",
        "coral", "crane", "creek", "crest", "crown", "crystal", "daisy", "dawn",
        "delta", "desert", "drift", "dune", "eagle", "echo", "ember", "emerald",
        "fable", "falcon", "feather", "fern", "field", "flame", "flint", "flora",
        "forest", "forge", "frost", "garden", "garnet", "glade", "glacier", "globe",
        "grain", "granite", "grove", "harbor", "harvest", "haven", "hazel", "hearth",
        "heron", "hollow", "horizon", "ivory", "jasper", "journey", "juniper", "kernel",
        "kettle", "lantern", "larch", "laurel", "leaf", "legend", "linen", "lotus",
        "lunar", "magnet", "maple", "marble", "meadow", "melody", "mesa", "mint",
        "mirror", "mist", "moss", "nectar", "needle", "north", "nutmeg", "oasis",
        "ocean", "olive", "onyx", "opal", "orbit", "orchid", "origin", "otter",
        "palace", "paper", "pebble", "pepper", "petal", "pine", "planet", "plume",
        "pocket", "pollen", "pond", "poplar", "prism", "pulse", "quartz", "quest",
        "quill", "rain", "raven", "reef", "ridge", "ripple", "river", "robin",
        "rocket", "saffron", "sage", "sail", "sand", "sapphire", "scale", "scroll",
        "shadow", "shell", "shield", "silver", "slate", "slope", "solar", "spark",
        "sparrow", "spire", "spring", "spruce", "star", "stone", "stream", "summit",
        "sun", "swift", "symbol", "terra", "thistle", "thorn", "tide", "timber",
        "topaz", "torch", "trail", "tulip", "tundra", "umber", "valley", "vault",
        "velvet", "verse", "violet", "voyage", "wave", "willow", "wind", "winter"
    )

    private val WORD_SET = WORD_LIST.toSet()

    fun generatePhrase(wordCount: Int = 12, random: SecureRandom = SecureRandom()): List<String> {
        require(wordCount in 12..24) { "wordCount must be between 12 and 24" }
        return List(wordCount) {
            WORD_LIST[random.nextInt(WORD_LIST.size)]
        }
    }

    fun normalize(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
            .joinToString(" ")

    fun isValidFormat(raw: String, expectedWordCount: Int = 12): Boolean {
        val words = normalize(raw).split(" ").filter { it.isNotBlank() }
        return words.size == expectedWordCount && words.all { it in WORD_SET }
    }
}
