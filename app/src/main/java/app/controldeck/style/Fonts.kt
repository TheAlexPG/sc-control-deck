@file:OptIn(ExperimentalTextApi::class)

package app.controldeck.style

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.controldeck.R

/** All of these cover Ukrainian. A variable file is listed once per weight that the deck uses. */
object DeckFonts {
    private fun variable(res: Int) = FontFamily(
        listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map {
            Font(res, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
        },
    )

    val Exo = variable(R.font.exo2)
    val SofiaExtraCondensed = variable(R.font.sofia_xcond)
    val SofiaSemiCondensed = variable(R.font.sofia_scond)
    val Oswald = variable(R.font.oswald)
    val Tektur = variable(R.font.tektur)
    val Geologica = variable(R.font.geologica)
    val Rubik = variable(R.font.rubik)
    val Unbounded = variable(R.font.unbounded)
    val Advent = variable(R.font.advent)
    val Jura = variable(R.font.jura)
    val Kelly = FontFamily(Font(R.font.kelly))
    val Russo = FontFamily(Font(R.font.russo))
    val Play = FontFamily(Font(R.font.play_regular, FontWeight.Normal), Font(R.font.play_bold, FontWeight.Bold))
}
