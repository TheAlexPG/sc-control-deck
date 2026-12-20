package app.controldeck

import app.controldeck.model.*
import app.controldeck.text.EnglishStrings
import app.controldeck.text.Language
import app.controldeck.text.Strings
import app.controldeck.text.UkrainianStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LanguageTest {
    private val cyrillic = Regex("\\p{IsCyrillic}")

    /** Game terms and units that are the same in both languages. */
    private val sameInBoth = setOf("NAV", "SCM", "Stealth", "VTOL", "G-Safe", "ESP", UkrainianStrings.tag)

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
        listOf("v_toggle_landing_system", "v_deploy_landing_system", "v_lights", "v_invoke_ping", "v_master_mode_set_scm", "v_master_mode_set_stealth", "v_ifcs_reset_gmeter_max", "v_eject")
            .forEach { out["action.$it"] = s.action(it) ?: "" }
        listOf(5.0, 5e3, 5e6, 5e9).forEach { out["distance.$it"] = s.distance(it) }
        out["progress"] = s.progress(1, 4)
        return out
    }

    @Test fun englishIsTheDefault() {
        assertEquals(Language.English, Language.of(null))
        assertEquals(Language.English, Language.of("xx"))
        assertEquals(Language.Ukrainian, Language.of("uk"))
    }

    @Test fun everyTextExistsInBothLanguages() {
        val en = all(EnglishStrings)
        val uk = all(UkrainianStrings)
        assertEquals(en.keys, uk.keys)
        assertTrue("too few texts were checked: ${en.size}", en.size > 150)
        val bad = en.keys.filter { en.getValue(it).isBlank() || uk.getValue(it).isBlank() } +
            en.filterValues { cyrillic.containsMatchIn(it) }.map { "${it.key} is not English: ${it.value}" } +
            uk.filterValues { !cyrillic.containsMatchIn(it) && it !in sameInBoth }.map { "${it.key} is not Ukrainian: ${it.value}" }
        assertTrue("\n" + bad.joinToString("\n"), bad.isEmpty())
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
