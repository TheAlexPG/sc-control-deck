package app.controldeck.text

import app.controldeck.model.DeckState

/**
 * Optional bridge between the game's own localization and the names the
 * telemetry carries. Star Citizen ships a UTF-8 key=value `global.ini` per
 * language. Translating by key is not enough for live telemetry: the game
 * sends the English display name. We therefore build an English text ->
 * selected-language text index from two files that share the same keys.
 *
 * This is a best-effort display dictionary only. Ambiguous English values
 * (the same word translated differently in different game contexts) are
 * deliberately skipped instead of guessing. Values missing from the chosen
 * file fall back to the original game text.
 */
class GameGlossary private constructor(private val dictionary: Map<String, String>) {
    val size: Int get() = dictionary.size

    /** Translate a whole game-provided display name; unknown text is returned untouched. */
    fun translate(text: String): String = dictionary[normalize(text)] ?: text

    /** Localize only display names; ids, class names and the player's name stay exact. */
    fun localize(state: DeckState): DeckState {
        if (dictionary.isEmpty()) return state
        return state.copy(
            ship = state.ship?.let { ship ->
                ship.copy(
                    name = translate(ship.name),
                    manufacturer = translate(ship.manufacturer),
                    quantum = ship.quantum?.let { q ->
                        q.copy(
                            destination = q.destination?.let(::translate),
                            origin = q.origin?.let(::translate),
                        )
                    },
                )
            },
            pilot = state.pilot?.let { pilot ->
                pilot.copy(
                    seat = translate(pilot.seat),
                    location = pilot.location.map(::translate),
                    jurisdiction = pilot.jurisdiction?.let(::translate),
                    contract = pilot.contract?.let { c ->
                        c.copy(
                            title = translate(c.title),
                            giver = translate(c.giver),
                            objective = c.objective?.let(::translate),
                        )
                    },
                )
            },
            weapons = state.weapons?.let { w ->
                w.copy(
                    group = translate(w.group),
                    list = w.list.map { it.copy(name = translate(it.name)) },
                )
            },
        )
    }

    companion object {
        val Empty = GameGlossary(emptyMap())

        private val spaces = Regex("[\\s\\u00A0\\u2007\\u202F]+")

        private fun normalize(text: String): String =
            text.replace("\uFEFF", "").replace(spaces, " ").trim().lowercase()

        /**
         * [english] is the game's `english/global.ini`, [localized] is another
         * language of the same release. A key is used only when it exists in
         * both files and has a genuinely translated, unambiguous display value.
         */
        fun parse(english: String?, localized: String?): GameGlossary {
            if (english.isNullOrBlank() || localized.isNullOrBlank()) return Empty
            val en = parseFile(english)
            val loc = parseFile(localized)
            if (en.isEmpty() || loc.isEmpty()) return Empty

            // normalized English -> normalized translation -> raw translation counts
            val groups = HashMap<String, HashMap<String, HashMap<String, Int>>>()
            for ((key, englishValue) in en) {
                val translated = loc[key] ?: continue
                if (englishValue == translated) continue
                if (englishValue.length > MAX_VALUE || translated.length > MAX_VALUE) continue
                // Multi-line paragraphs and template placeholders are game story text, not display names.
                if (englishValue.contains("\\n") || translated.contains("\\n")) continue
                if (englishValue.contains('{') || englishValue.contains("<EM4>")) continue
                val from = normalize(englishValue)
                if (from.isEmpty()) continue
                val to = translated.trim().trim('\u00A0', '\uFEFF')
                if (to.isEmpty()) continue
                val toKey = normalize(to)
                groups.getOrPut(from) { HashMap() }
                    .getOrPut(toKey) { HashMap() }[to] = (groups[from]!![toKey]!![to] ?: 0) + 1
            }

            val out = HashMap<String, String>()
            for ((from, variants) in groups) {
                // Singular labels are usually title case; type tables are
                // often ALL CAPS and plural ("Quantum Drive" -> "КВАНТОВЫЕ ДВИГАТЕЛИ").
                // When natural mixed-case translations exist, ignore the shouting
                // variants; only genuinely different normal meanings are ambiguous.
                val sourceShouting = from.filter { it.isLetter() }.let { it.isNotEmpty() && it.all(Char::isUpperCase) }
                val natural = if (sourceShouting) variants else variants.filterValues { raw -> raw.keys.any { !isShouting(it) } }
                val pool = natural.ifEmpty { variants }
                // Same English word has different meanings in different game contexts.
                if (pool.size != 1) continue
                val raw = pool.values.first()
                out[from] = choose(raw)
            }
            return GameGlossary(out)
        }

        private fun isShouting(text: String): Boolean {
            val letters = text.filter { it.isLetter() }
            return letters.isNotEmpty() && letters.all(Char::isUpperCase)
        }

        /** Prefer the normal mixed-case wording over an all-caps HUD variant. */
        private fun choose(raw: Map<String, Int>): String {
            return raw.entries.maxWithOrNull(
                compareBy<Map.Entry<String, Int>> { entry ->
                    if (isShouting(entry.key)) 0 else 1
                }.thenBy { it.value }
                    .thenBy { if (it.key.firstOrNull()?.isUpperCase() == true) 1 else 0 }
                    .thenByDescending { it.key.length }
            )!!.key
        }

        private fun parseFile(text: String): Map<String, String> {
            val map = HashMap<String, String>(96_000)
            for (line in text.removePrefix("\uFEFF").lineSequence()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed[0] == '#' || trimmed[0] == ';') continue
                val eq = trimmed.indexOf('=')
                if (eq <= 0) continue
                val key = trimmed.substring(0, eq).trim().lowercase()
                val value = trimmed.substring(eq + 1).trim().trim('\u00A0', '\uFEFF')
                if (value.isNotEmpty()) map[key] = value
            }
            return map
        }

        private const val MAX_VALUE = 160
    }
}
