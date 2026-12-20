package app.controldeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.controldeck.model.LampLevel
import app.controldeck.style.*

@Composable
fun DeckText(
    text: String, modifier: Modifier = Modifier, size: TextUnit = 16.sp,
    color: Color = LocalDeckStyle.current.colors.ink, weight: FontWeight = FontWeight.Medium,
    font: FontFamily = LocalDeckStyle.current.body, lines: Int = 1, align: TextAlign = TextAlign.Start,
) = BasicText(
    text, modifier, maxLines = lines,
    style = TextStyle(color, size, weight, fontFamily = font, fontFeatureSettings = "tnum", textAlign = align),
)

@Composable
fun FitText(
    text: String, modifier: Modifier = Modifier, max: TextUnit = 18.sp,
    color: Color = LocalDeckStyle.current.colors.ink, weight: FontWeight = FontWeight.SemiBold,
    font: FontFamily = LocalDeckStyle.current.body, lines: Int = 1, align: TextAlign = TextAlign.Start,
) {
    val min = LocalForm.current.smallest
    BasicText(
        // A single word shrinks to its line. Two lines would break it in the middle.
        text, modifier, maxLines = if (' ' in text.trim()) lines else 1,
        style = TextStyle(color = color, fontWeight = weight, fontFamily = font, fontFeatureSettings = "tnum", textAlign = align),
        autoSize = remember(min, max) { TextAutoSize.StepBased(min, max, 1.sp) },
    )
}

@Composable
fun Panel(modifier: Modifier = Modifier, title: String? = null, padding: Dp = 13.dp, content: @Composable ColumnScope.() -> Unit) {
    val s = LocalDeckStyle.current
    Box(modifier.surface(s, Surface.Panel), propagateMinConstraints = true) {
        FrameLight(Modifier.matchParentSize(), .25f)
        // The frames carry fasteners and contacts on their sides, so content stands further off them.
        Column(Modifier.padding(horizontal = padding + 4.dp, vertical = padding)) {
            if (title != null) {
                Section(title)
                Spacer(Modifier.height(6.dp))
            }
            content()
        }
    }
}

@Composable
fun Section(text: String, modifier: Modifier = Modifier) {
    val s = LocalDeckStyle.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DeckText(text, size = 17.sp, color = s.colors.accent, weight = FontWeight.Bold)
        Spacer(Modifier.weight(1f).height(1.dp).background(s.colors.edge.copy(.52f)))
    }
}

fun DeckColors.level(level: LampLevel) = when (level) {
    LampLevel.Nominal -> ok
    LampLevel.Minor -> caution
    LampLevel.Major -> warning
    LampLevel.Off, LampLevel.Unknown -> inkDim
}

@Composable
fun GaugeRow(label: String, ratio: Float, value: String, modifier: Modifier = Modifier, level: LampLevel = LampLevel.Unknown) {
    val s = LocalDeckStyle.current
    val alert = level == LampLevel.Major || level == LampLevel.Minor
    val fill = if (alert) s.colors.level(level) else s.colors.accent
    Column(modifier, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            FitText(label, Modifier.weight(1f), 16.sp, color = s.colors.inkDim)
            DeckText((if (alert) "! " else "") + value, size = 18.sp, font = DeckFonts.Play,
                color = if (alert) fill else s.colors.ink, weight = FontWeight.Bold)
        }
        Spacer(Modifier.height(3.dp))
        Meter(ratio, fill, Modifier.fillMaxWidth().height(8.dp))
    }
}

@Composable
fun Meter(ratio: Float, fill: Color, modifier: Modifier) =
    Meter(rememberUpdatedState<Float?>(ratio), fill, modifier)

@Composable
internal fun Meter(amount: State<Float?>, fill: Color, modifier: Modifier) {
    val s = LocalDeckStyle.current
    val face = remember(s, fill, amount) {
        Modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val path = Path()
            val hairline = s.gauge == GaugeKind.Hairline
            when (s.gauge) {
                GaugeKind.Segments, GaugeKind.Blocks, GaugeKind.Ticks -> {
                    val count = when (s.gauge) {
                        GaugeKind.Segments -> 24
                        GaugeKind.Blocks -> 10
                        else -> 48
                    }
                    val dx = w / count
                    val gap = dx * (if (count == 48) .44f else .19f)
                    repeat(count) {
                        val top = if (count == 48 && it % 6 != 0) h * .29f else 0f
                        path.addRect(androidx.compose.ui.geometry.Rect(dx * it, top, dx * (it + 1) - gap, h))
                    }
                }
                GaugeKind.Taper -> {
                    path.moveTo(0f, h * .7f)
                    path.lineTo(w, 0f)
                    path.lineTo(w, h)
                    path.lineTo(0f, h)
                    path.close()
                }
                else -> {
                    val y = if (hairline) h * .36f else 0f
                    val r = if (s.shape == PanelShape.Rounded) h / 2 else 0f
                    path.addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, y, w, h - y, CornerRadius(r)))
                }
            }
            onDrawBehind {
                val x = w * (amount.value?.coerceIn(0f, 1f) ?: return@onDrawBehind)
                drawPath(path, s.colors.track)
                clipRect(right = x) { drawPath(path, fill) }
                if (hairline) drawCircle(fill, h / 2, Offset(x.coerceIn(h / 2, w - h / 2), h / 2))
            }
        }
    }
    Spacer(modifier.graphicsLayer().then(face))
}

@Composable
fun KeySurface(
    modifier: Modifier, on: Boolean, guarded: Boolean = false,
    input: (MutableInteractionSource) -> Modifier, content: @Composable ColumnScope.(Color) -> Unit,
) {
    val s = LocalDeckStyle.current
    val c = s.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lit = on || pressed
    val travel = when (s.hero) {
        HeroKind.Salvage, HeroKind.Tool, HeroKind.Jaws -> 2.4.dp
        HeroKind.Carrier, HeroKind.Armour, HeroKind.Cargo, HeroKind.Binnacle -> 1.6.dp
        HeroKind.Nacelle, HeroKind.Orbit -> 1.dp
        else -> .45.dp
    }
    val rim = if (guarded) Modifier.border(2.dp, c.warning, s.silhouette(.78f)) else Modifier
    val cap = if (lit) Surface.LitKey else Surface.Key
    Column(modifier.then(input(source)).then(rim).surface(s, cap)
        .drawBehind {
            if (pressed) {
                val inset = maxOf(10.dp.toPx(), s.corner.toPx())
                val y = 3.dp.toPx()
                val left = Offset(inset, y)
                val right = Offset(size.width-inset, y)
                val foot = size.height-y
                val span = right.x-left.x
                drawLine(c.onAccent.copy(.58f), left, right, travel.toPx()*2)
                when (s.hero) {
                    HeroKind.Armour, HeroKind.Jaws, HeroKind.Salvage, HeroKind.Carrier, HeroKind.Tool -> {
                        // A boot compresses against two side stops.
                        for (x in listOf(y*1.4f,size.width-y*1.4f)) {
                            drawLine(c.onAccent,Offset(x,size.height*.28f),Offset(x,size.height*.72f),travel.toPx()*1.7f)
                        }
                    }
                    HeroKind.Orbit, HeroKind.Cargo -> repeat(6) {
                        val x = inset+it*span/6
                        drawLine(c.onAccent,Offset(x,foot),Offset(x+span*.12f,foot),y)
                    }
                    HeroKind.Visor, HeroKind.Crystal -> repeat(4) {
                        val x = center.x+(it-2)*y*2
                        drawLine(c.onAccent,Offset(x,foot+y),Offset(x+y,foot-y),y*.85f)
                    }
                    HeroKind.Seed, HeroKind.Filigree -> repeat(5) {
                        drawCircle(c.onAccent,y*.84f,Offset(inset+it*span/4,foot))
                    }
                    else -> drawLine(c.onAccent,Offset(inset,foot),Offset(right.x,foot),y*.74f,StrokeCap.Round)
                }
            }
        }.offset(y = if (pressed) travel else 0.dp).padding(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        content(if (lit) c.onAccent else c.ink)
    }
}

@Composable
fun DeckButton(label: String, onClick: () -> Unit, modifier: Modifier, on: Boolean = false) {
    KeySurface(modifier, on, input = { Modifier.clickable(it, null, role = Role.Button, onClick = onClick) }) { ink ->
        FitText(label, max = 18.sp, color = ink, lines = 2, align = TextAlign.Center)
    }
}
