package app.controldeck

import androidx.compose.ui.graphics.Color
import app.controldeck.style.DeckStyles
import app.controldeck.style.StyleMatch
import app.controldeck.telemetry.DemoFlight
import app.controldeck.text.EnglishStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow
import kotlin.math.sqrt

class StylesTest {
    private fun lin(c: Float) = if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    private fun lum(c: Color) = 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    private fun ratio(a: Color, b: Color): Double {
        val (x, y) = listOf(lum(a), lum(b)).sortedDescending()
        return (x + 0.05) / (y + 0.05)
    }

    private fun oklab(c: Color): DoubleArray {
        val r = lin(c.red); val g = lin(c.green); val b = lin(c.blue)
        val l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return doubleArrayOf(
            0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s,
        )
    }

    private fun distance(a: Color, b: Color): Double {
        val x = oklab(a); val y = oklab(b)
        return 100 * sqrt((0..2).sumOf { (x[it] - y[it]).pow(2) })
    }

    @Test fun everyStyleIsReadable() {
        val bad = mutableListOf<String>()
        DeckStyles.all.forEach { s ->
            val c = s.colors
            fun min(name: String, a: Color, b: Color, limit: Double) {
                val r = ratio(a, b)
                if (r < limit) bad += "${s.id}: $name %.2f < $limit".format(r)
            }
            min("ink/panel", c.ink, c.panel, 7.0)
            min("ink/ground", c.ink, c.ground, 7.0)
            min("inkDim/panel", c.inkDim, c.panel, 4.5)
            min("inkDim/ground", c.inkDim, c.ground, 4.5)
            min("accent/panel", c.accent, c.panel, 4.5)
            min("onAccent/accent", c.onAccent, c.accent, 4.5)
            min("secondary/panel", c.secondary, c.panel, 3.0)
            min("ok/panel", c.ok, c.panel, 3.0)
            min("caution/panel", c.caution, c.panel, 3.0)
            min("warning/panel", c.warning, c.panel, 3.0)
            min("track/panel", c.track, c.panel, 1.15)
            min("edge/panel", c.edge, c.panel, 1.3)
            if (ratio(c.track, c.panel) > 3.0) bad += "${s.id}: track too strong %.2f".format(ratio(c.track, c.panel))
            listOf("caution" to c.caution, "warning" to c.warning).forEach { (name, x) ->
                val d = distance(x, c.accent)
                if (d < 10) bad += "${s.id}: $name looks like the accent, dE %.1f".format(d)
            }
            val d = distance(c.caution, c.warning)
            if (d < 10) bad += "${s.id}: caution looks like warning, dE %.1f".format(d)
        }
        for (a in DeckStyles.all) for (b in DeckStyles.all) if (a.id < b.id) {
            val d = distance(a.colors.ground, b.colors.ground)
            if (d < 2.0) bad += "${a.id}/${b.id}: grounds look the same, dE %.1f".format(d)
        }
        assertTrue("\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun matchesShipsToMakers() {
        assertEquals(14, DeckStyles.all.map { it.id }.toSet().size)
        assertEquals("drake", StyleMatch.idFor("DRAK_Cutlass_Black", "Drake Interplanetary"))
        assertEquals("rsi", StyleMatch.idFor("RSI_Aurora_MR", ""))
        assertEquals("misc", StyleMatch.idFor("", "Musashi Industrial & Starflight Concern"))
        assertEquals("anvil", StyleMatch.idFor("unknown", "Anvil Aerospace"))
        assertNull(StyleMatch.idFor("ZZZZ_Thing", "Nobody"))
        DeckStyles.all.forEach { s ->
            val ship = DemoFlight.at(20f, s.id, EnglishStrings).ship!!
            assertEquals(s.id, StyleMatch.idFor(ship.className, ship.manufacturer))
        }
    }
}
