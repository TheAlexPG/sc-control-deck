package app.controldeck.style

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp

/** Silhouette of every panel and button. */
enum class PanelShape { Chamfer, Rounded, Square, Bracket, Notched, Leaf }

/** How a 0..1 value is drawn as a bar. */
enum class GaugeKind { Solid, Segments, Blocks, Ticks, Hairline, Taper }

/** Placement of the main instrument, service panels and pinned controls. */
enum class Bridge { Observatory, Combat, Workshop, Freight, Driver, Atrium }

enum class HeroKind(val bridge: Bridge) {
    Orbit(Bridge.Observatory), Porcelain(Bridge.Observatory), Nacelle(Bridge.Observatory),
    Armour(Bridge.Combat), Carrier(Bridge.Combat),
    Salvage(Bridge.Workshop), Tool(Bridge.Workshop),
    Cargo(Bridge.Freight), Jaws(Bridge.Freight),
    Visor(Bridge.Driver), Binnacle(Bridge.Driver),
    Seed(Bridge.Atrium), Crystal(Bridge.Atrium), Filigree(Bridge.Atrium),
}

/** Quiet texture behind the panels. */
enum class Backdrop { Plain, Grid, Scanlines, Hazard, Dots, Contours, Plates, Rays }

/**
 * ok, caution and warning are reserved for ship status. They never decorate, and wherever they
 * appear there is also a word or a shape, so state is never shown by colour alone.
 */
data class DeckColors(
    val ground: Color,
    val panel: Color,
    val edge: Color,
    val ink: Color,
    val inkDim: Color,
    val accent: Color,
    /** Text and icons placed on top of [accent]. */
    val onAccent: Color,
    val secondary: Color,
    /** Empty part of a gauge. */
    val track: Color,
    val ok: Color,
    val caution: Color,
    val warning: Color,
)

data class DeckStyle(
    val id: String,
    val title: String,
    val colors: DeckColors,
    val display: FontFamily,
    val body: FontFamily,
    val shape: PanelShape,
    val corner: Dp,
    val stroke: Dp,
    val gauge: GaugeKind,
    val hero: HeroKind,
    val backdrop: Backdrop,
)

val LocalDeckStyle = staticCompositionLocalOf<DeckStyle> { error("No DeckStyle provided") }
