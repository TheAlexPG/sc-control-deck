package app.controldeck

import app.controldeck.model.*
import app.controldeck.text.ActionTexts
import app.controldeck.text.EnglishStrings
import app.controldeck.text.Language
import app.controldeck.text.RussianStrings
import app.controldeck.text.Strings
import app.controldeck.text.UkrainianStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LanguageTest {
    private val cyrillic = Regex("\\p{IsCyrillic}")
    private val placeholder = Regex("\\{[A-Za-z_]\\w*}|%\\d*\\$?[sd]|%[sd]")

    /** Game terms, units and product names that stay as they are in every language. */
    private val sameInEveryLanguage = setOf("NAV", "SCM", "Stealth", "VTOL", "G-Safe", "ESP", "mobiGlas")

    /** Every text of one language, by the name of the member and its argument. */
    private fun all(s: Strings): Map<String, String> {
        val out = linkedMapOf<String, String>()
        Strings::class.java.methods.filter { it.parameterCount == 0 && it.name.startsWith("get") && it.name != "getLocale" }.sortedBy { it.name }.forEach { m ->
            when (val v = m.invoke(s)) {
                is String -> out[m.name] = v
                is List<*> -> v.forEachIndexed { i, x -> out["${m.name}[$i]"] = x as String }
            }
        }
        LinkPhase.entries.forEach { p ->
            out["link.$p"] = s.link(p)
            for (pilot in listOf(true, false)) {
                out["title.$p.$pilot"] = s.noShipTitle(p, pilot)
                out["help.$p.$pilot"] = s.noShipHelp(p, pilot)
            }
        }
        repeat(4) { out["face.$it"] = s.shieldFace(it); out["faceShort.$it"] = s.shieldFaceShort(it) }
        LampId.entries.forEach { out["lamp.$it"] = s.lamp(it) }
        LampLevel.entries.forEach { out["level.$it"] = s.level(it) }
        MasterMode.entries.forEach { out["mode.$it"] = s.mode(it) }
        Deploy.entries.forEach { out["deploy.$it"] = s.deploy(it) }
        QuantumPhase.entries.forEach { out["quantum.$it"] = s.quantum(it) }
        SystemId.entries.forEach { out["system.$it"] = s.system(it) }
        Situation.entries.forEach { out["situation.$it"] = s.situation(it) }
        PressResult.entries.forEach { out["press.$it"] = s.press(it) }
        ActionTexts.actions.keys.forEach { out["action.$it"] = s.action(it) ?: "" }
        ActionTexts.categories.keys.forEach { out["category.$it"] = s.category(it) ?: "" }
        listOf(5.0, 5e3, 5e6, 5e9).forEach { out["distance.$it"] = s.distance(it) }
        out["progress"] = s.progress(1, 4)
        return out
    }

    @Test fun englishIsTheDefaultAndLocalesAreParsed() {
        assertEquals(Language.English, Language.of(null))
        assertEquals(Language.English, Language.of(""))
        assertEquals(Language.English, Language.of("xx"))
        assertEquals(Language.English, Language.of("en-US"))
        assertEquals(Language.English, Language.of("rus"))
        assertEquals(Language.Ukrainian, Language.of("uk"))
        assertEquals(Language.Ukrainian, Language.of("uk-UA"))
        assertEquals(Language.Ukrainian, Language.of("UK_ua"))
        assertEquals(Language.Russian, Language.of("ru"))
        assertEquals(Language.Russian, Language.of("ru-RU"))
        assertEquals(Language.Russian, Language.of(" RU_ru "))
        Language.entries.forEach { assertEquals(it, Language.of(it.tag)) }
        assertEquals(listOf("en", "uk", "ru"), Language.entries.map { it.tag })
        assertEquals(listOf("English", "Українська", "Русский"), Language.entries.map { it.label })
    }

    @Test fun everyTextExistsInEveryLanguage() {
        val expected = Language.entries.associateWith { all(it.strings) }
        val en = expected.getValue(Language.English)
        assertTrue("too few texts were checked: ${en.size}", en.size > 450)
        assertEquals("all interface strings and action ids", en.size, all(RussianStrings).size)
        val bad = mutableListOf<String>()
        for ((language, texts) in expected) {
            if (texts.keys != en.keys) {
                bad += "${language.tag}: missing ${en.keys - texts.keys}, extra ${texts.keys - en.keys}"
            }
            texts.forEach { (key, text) ->
                if (text.isBlank()) bad += "${language.tag}: $key is empty"
                if (language == Language.English) {
                    if (cyrillic.containsMatchIn(text)) bad += "en: $key is not English: $text"
                } else if (!cyrillic.containsMatchIn(text) && text !in sameInEveryLanguage + language.tag) {
                    bad += "${language.tag}: $key is not ${language.name}: $text"
                }
                if (key in en) {
                    val wanted = placeholder.findAll(en.getValue(key)).map { it.value }.sorted().toList()
                    val actual = placeholder.findAll(text).map { it.value }.sorted().toList()
                    if (actual != wanted) bad += "${language.tag}: $key has placeholders $actual instead of $wanted"
                }
            }
        }
        assertTrue("\n" + bad.joinToString("\n"), bad.isEmpty())
        assertNull(EnglishStrings.action("v_some_new_thing"))
        assertNull(RussianStrings.category("some_new_category"))
    }

    @Test fun numberFormatsFollowTheLanguage() {
        assertEquals("1.5", EnglishStrings.decimal(1.5f))
        assertEquals("1,5", UkrainianStrings.decimal(1.5f))
        assertEquals("1,5", RussianStrings.decimal(1.5f))
        assertEquals("1,234,567", EnglishStrings.grouped(1_234_567))
        assertEquals("1\u2009234\u2009567", UkrainianStrings.grouped(1_234_567))
        assertEquals("1\u00A0234\u00A0567", RussianStrings.grouped(1_234_567))
        assertEquals("5 тыс. км", RussianStrings.distance(5e6))
        assertEquals("5,0 млн км", RussianStrings.distance(5e9))
        assertEquals("5,0 км", RussianStrings.distance(5e3))
        assertEquals("5 м", RussianStrings.distance(5.0))
    }

    @Test fun formattedValuesCarryTheirArgumentsInEveryLanguage() {
        for (language in Language.entries) {
            val s = language.strings
            val progress = s.progress(2, 7)
            assertTrue("${language.tag}: $progress", progress.contains("2") && progress.contains("7"))
            val temperature = s.temperatureValue(12.5f)
            assertTrue("${language.tag}: $temperature", temperature.startsWith(s.decimal(12.5f)) && temperature.endsWith("°C"))
            assertTrue("${language.tag}: ${s.gravityValue(1.5f)}", s.gravityValue(1.5f).endsWith("G"))
            assertTrue("${language.tag}: ${s.credits(1_234_567)}", s.credits(1_234_567).startsWith(s.grouped(1_234_567)) && s.credits(1_234_567).endsWith("aUEC"))
            assertEquals("25%", s.percent(.25f))
            assertEquals("1:05", s.clock(65f))
        }
    }

    /** Text written straight into a screen would not be translated, so only the dictionary may hold it. */
    @Test fun noScreenHasItsOwnText() {
        val roots = listOf("src/main/java", "../shared/kotlin", "../web/src/webMain/kotlin").map(::File)
        roots.forEach { assertTrue("$it is missing", it.isDirectory) }
        val words = Regex("\"[A-Z][a-z]+( [a-z]+)+[.!?]?\"")
        val bad = roots.asSequence().flatMap { it.walkTopDown() }.filter { it.extension == "kt" && it.parentFile.name != "text" }.flatMap { file ->
            file.readLines().mapIndexedNotNull { i, line ->
                val code = line.substringBefore("//")
                val literal = cyrillic.containsMatchIn(code) || (file.parentFile.name == "ui" && words.containsMatchIn(code))
                if (literal) "${file.name}:${i + 1} ${line.trim()}" else null
            }
        }.toList()
        assertTrue("\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
