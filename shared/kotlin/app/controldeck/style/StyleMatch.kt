package app.controldeck.style

/** Picks a style from what the game says about the ship. */
object StyleMatch {
    // The class prefix is checked first: it is an internal id, while the maker's name is translated.
    private val prefixes = mapOf(
        "RSI" to "rsi", "AEGS" to "aegis", "ANVL" to "anvil", "DRAK" to "drake", "ORIG" to "origin",
        "CRUS" to "crusader", "MISC" to "misc", "MRAI" to "mirai", "ARGO" to "argo", "CNOU" to "outland",
        "XIAN" to "xian", "XNAA" to "xian", "GAMA" to "xian", "ESPR" to "esperia", "VNCL" to "esperia",
        "BANU" to "banu", "GRIN" to "greycat", "TMBL" to "greycat", "KRIG" to "aegis",
    )
    private val names = listOf(
        "roberts" to "rsi", "aegis" to "aegis", "anvil" to "anvil", "drake" to "drake", "origin" to "origin",
        "crusader" to "crusader", "musashi" to "misc", "misc" to "misc", "mirai" to "mirai", "argo" to "argo",
        "outland" to "outland", "aopoa" to "xian", "gatac" to "xian", "esperia" to "esperia", "vanduul" to "esperia",
        "banu" to "banu", "greycat" to "greycat", "tumbril" to "greycat", "kruger" to "aegis",
    )

    /** Null for a maker the deck does not know, so the caller can keep the current style. */
    fun idFor(className: String, manufacturer: String): String? =
        prefixes[className.substringBefore('_').uppercase()]
            ?: manufacturer.lowercase().let { maker -> names.firstOrNull { it.first in maker }?.second }
}
