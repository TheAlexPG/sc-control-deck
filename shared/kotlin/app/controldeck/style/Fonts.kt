package app.controldeck.style

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import app.controldeck.platform.deckFont

/**
 * All of these cover Ukrainian. A variable file is listed once per weight that the deck uses.
 * The files are in app/src/main/res/font.
 */
object DeckFonts {
    private fun variable(file: String) = FontFamily(
        listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
            .map { deckFont(file, it, variable = true) },
    )

    val Exo = variable("exo2")
    val SofiaExtraCondensed = variable("sofia_xcond")
    val SofiaSemiCondensed = variable("sofia_scond")
    val Oswald = variable("oswald")
    val Tektur = variable("tektur")
    val Geologica = variable("geologica")
    val Rubik = variable("rubik")
    val Unbounded = variable("unbounded")
    val Advent = variable("advent")
    val Jura = variable("jura")
    val Kelly = FontFamily(deckFont("kelly"))
    val Russo = FontFamily(deckFont("russo"))
    val Play = FontFamily(deckFont("play_regular"), deckFont("play_bold", FontWeight.Bold))
}
