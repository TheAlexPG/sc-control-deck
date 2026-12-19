package app.controldeck.style

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.State
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.controldeck.style.HeroKind.*
import kotlin.math.*

/** All paths use the same local coordinates. One unit is the radius of the shield track. */
internal class Bezel(size: Size, val kind: HeroKind) {
    val centre = Offset(size.width / 2, size.height / 2)
    val y = min(size.height, size.width * when (kind) {
        Orbit, Porcelain, Binnacle, Tool, Filigree, Seed, Crystal -> 1f
        Visor -> .82f
        else -> 1.18f
    }) * .414f
    val x = min(size.width * .414f, y * when (kind) {
        Orbit, Porcelain, Tool, Binnacle -> 1f
        Filigree -> 1.38f
        Seed -> 1.58f
        Crystal -> 1.78f
        Visor -> 1.65f
        else -> 1.35f
    })
    val unit = min(x, y)
    fun at(u: Float, v: Float) = centre + Offset(u * x, v * y)

    fun point(angle: Float, radius: Float = 1f): Offset {
        val t = angle * PI / 180.0
        val u = cos(t).toFloat()
        val v = sin(t).toFloat()
        val a = abs(u)
        val b = abs(v)
        fun chamfer(cut: Float) = 1f / max(max(a,b), (a+b)/(2f-cut))
        val r = radius * when (kind) {
            Armour -> chamfer(.53f)
            Carrier -> chamfer(.24f)
            Salvage -> chamfer(.09f)
            Cargo -> 1f / (a.pow(6) + b.pow(6)).pow(1f/6)
            Jaws -> chamfer(.31f)
            Visor -> 1f / max(b, a + b * .34f)
            Crystal -> 1f / max(a*.58f + b, a + b*.27f)
            Seed -> 1f - .16f * sin(2*t).toFloat().pow(2)
            Filigree -> .98f + .02f * cos(12*t).toFloat()
            Nacelle -> 1f / (a.pow(3) + b.pow(3)).pow(1f/3)
            else -> 1f
        }
        return at(u*r,v*r)
    }

    fun arc(radius: Float, start: Float = 0f, sweep: Float = 360f) = Path().apply {
        val steps = ceil(sweep).toInt()
        for (i in 0..steps) {
            val p = point(start + sweep * i / steps, radius)
            if (i == 0) moveTo(p.x,p.y) else lineTo(p.x,p.y)
        }
        if (sweep == 360f) close()
    }

    fun bearing(index: Int) = when (index) {
        0 -> -90f
        1 -> 90f
        2 -> 180f
        else -> 0f
    }

    fun sweep(count: Int) = if (count == 1) 360f else 360f / count - 5f

    fun shieldTrack(index: Int, count: Int): Path {
        val sweep = sweep(count)
        val start = if (count == 1) -90f else bearing(index) - sweep / 2
        // Straight steel rails only need their actual corners. Avoid measuring and
        // stroking hundreds of collinear vertices three times on every shield hit.
        val slope = when (kind) {
            Armour -> .47f
            Carrier -> .76f
            Salvage -> .91f
            Jaws -> .69f
            Crystal -> .42f / .73f
            Visor -> 1f / .66f
            else -> return arc(1f, start, sweep)
        }
        val angle = Math.toDegrees(atan(slope.toDouble())).toFloat()
        val corners = when (kind) {
            Crystal -> floatArrayOf(0f,angle,90f,180-angle)
            Visor -> floatArrayOf(0f,angle,180-angle)
            else -> floatArrayOf(angle,90-angle,90+angle,180-angle)
        }
        return Path().apply {
            val a = point(start)
            moveTo(a.x,a.y)
            for (half in -1..2) for (corner in corners) {
                val t = 180*half + corner
                if (t > start && t < start+sweep) {
                    val p = point(t)
                    lineTo(p.x,p.y)
                }
            }
            if (count == 1) close() else {
                val z = point(start+sweep)
                lineTo(z.x,z.y)
            }
        }
    }

    val shieldWidth get() = unit * when (kind) {
        Porcelain, Filigree -> .034f
        Jaws, Salvage, Armour -> .087f
        else -> .061f
    }

    fun plate(vararg xy: Float) = Path().apply {
        for (i in xy.indices step 2) {
            val p = at(xy[i],xy[i+1])
            if (i == 0) moveTo(p.x,p.y) else lineTo(p.x,p.y)
        }
        close()
    }

    fun ticks(count: Int, every: Int, r: Float, length: Float, major: Boolean) = Path().apply {
        repeat(count) {
            if ((it % every == 0) == major) {
                val a = it * 360f / count
                val p = point(a,r)
                val q = point(a,r-length)
                moveTo(p.x,p.y)
                lineTo(q.x,q.y)
            }
        }
    }
}

private class Etching(private val b: Bezel, val c: DeckColors) {
    private val layers = mutableListOf<DrawScope.() -> Unit>()
    private val d = b.unit
    private val accent = c.accent
    private val trim = c.secondary
    private val edge = c.edge
    private val metal = Brush.linearGradient(
        listOf(c.ground, edge, c.panel, c.track, edge, c.ground), b.at(-1f,-1f), b.at(.9f,1f),
    )

    private fun line(path: Path, color: Color, width: Float) {
        val pen = Stroke(max(.9f, width*d), join = StrokeJoin.Round)
        layers += { drawPath(path, color, style = pen) }
    }
    private fun ring(r: Float, color: Color, width: Float) = line(b.arc(r), color, width)
    private fun band(r: Float, color: Color, width: Float, start: Float, sweep: Float) =
        line(b.arc(r,start,sweep),color,width)

    private fun facets(path: Path, color: Color) {
        layers += { drawPath(path, metal) }
        line(path, color, .007f)
    }

    private fun studs(u: Float, v: Float) {
        for (i in listOf(-1,1)) for (j in listOf(-1,1)) {
            val p = b.at(i*u, j*v)
            val slot = Offset(.017f*d,.011f*d*j)
            layers += {
                drawCircle(c.ground, .039f*d, p)
                drawCircle(edge, .029f*d, p)
                drawLine(c.ground, p-slot, p+slot, .011f*d)
            }
        }
    }

    private fun scale(count: Int, major: Int, radius: Float, ink: Color, long: Float = .065f) {
        val minorTicks = b.ticks(count,major,radius,long*.44f,false)
        val majorTicks = b.ticks(count,major,radius,long,true)
        layers += {
            if (d >= 100.dp.toPx()) drawPath(minorTicks, ink.copy(.45f), style = Stroke(1.5.dp.toPx()))
            drawPath(majorTicks, ink, style = Stroke(max(1.8.dp.toPx(), .013f*d)))
        }
    }

    init {
        val porcelain = b.kind == Porcelain
        val well = b.arc(1.06f)
        val halo = Brush.radialGradient(
            0f to Color.Transparent, .6f to Color.Transparent,
            .80f to accent.copy(.18f), 1f to Color.Transparent,
            center = b.centre, radius = d * 1.27f,
        )
        val dial = Brush.radialGradient(
            0f to c.panel, .68f to if (porcelain) c.panel else c.ground,
            .98f to lerp(c.panel, c.edge, .32f), 1f to c.ground,
            center = b.centre, radius = max(b.x,b.y) * 1.06f,
        )
        val rim = Stroke(.082f*d, join = StrokeJoin.Round)
        layers += {
            drawRect(halo)
            drawPath(well, dial)
            drawPath(well, machining(b.kind, c, b.centre), style = rim)
            drawPath(well, grain(b.kind), style = rim)
            mount(b, c)
        }
        ring(1.108f, edge.copy(.69f), .007f)
        ring(.935f, accent.copy(.30f), .006f)
        when (b.kind) {
            Orbit -> {
                ring(1.155f, accent.copy(.38f), .005f)
                scale(120, 5, 1.175f, accent)
                repeat(4) {
                    band(.86f, accent.copy(.72f), .013f, it*90f+12, 66f)
                    band(.815f, edge, .006f, it*90f+19, 52f)
                    band(1.11f, accent, .019f, it*90f+43, 4f)
                }
            }
            Porcelain -> {
                ring(1.11f, trim, .009f)
                ring(.905f, edge, .006f)
                ring(.775f, trim.copy(.69f), .004f)
                scale(60,5,.887f,c.ink,.095f)
                repeat(12) { band(1.063f, trim, .026f, it*30f-1,2f) }
            }
            Nacelle -> {
                for (i in listOf(-1f,1f)) {
                    repeat(4) {
                        val y = .32f + it * .074f
                        val wing = b.plate(.79f*i,-y, 1.17f*i,-y-.19f, 1.17f*i,-y-.15f, .8f*i,-y+.025f)
                        layers += { drawPath(wing, accent.copy(.76f-it*.13f)) }
                    }
                    band(.865f,accent.copy(.48f),.024f, if (i>0) -16f else 164f,32f)
                }
                band(.885f,c.inkDim,.009f,32f,116f)
                band(.829f,accent,.006f,50f,80f)
            }
            Armour -> {
                repeat(4) {
                    val a = it*90f+45
                    band(1.115f, c.ground, .135f, a-17,34f)
                    band(1.11f, edge, .087f, a-16,32f)
                    band(1.11f, accent, .024f, a-8,16f)
                    band(.85f, accent.copy(.62f), .017f, a-19,38f)
                }
                studs(.77f,.77f)
            }
            Carrier -> {
                for (i in listOf(-1f,1f)) {
                    for (j in listOf(-1f,1f)) {
                        val p = b.at(.83f*i,.67f*j)
                        layers += {
                            drawLine(accent,p,b.at(.83f*i,.4f*j),.022f*d)
                            drawLine(accent,p,b.at(.69f*i,.67f*j),.022f*d)
                        }
                    }
                    repeat(9) {
                        val y = (it-4)*.078f
                        layers += { drawLine(c.inkDim,b.at(.9f*i,y),b.at((if (it%4==0) .78f else .84f)*i,y),.01f*d) }
                    }
                }
                repeat(4) { band(1.09f,accent,.043f,it*90f-8,16f) }
            }
            Salvage -> {
                ring(1.105f,c.ground,.062f)
                ring(1.13f,edge,.016f)
                studs(.87f,.86f)
                for (i in listOf(-1f,1f)) {
                    repeat(8) {
                        val x = (.22f + it*.064f)*i
                        val p = b.plate(x,-.9f*i,x+.036f*i,-.9f*i,x+.083f*i,-.78f*i,x+.047f*i,-.78f*i)
                        layers += { drawPath(p,accent.copy(.66f)) }
                    }
                }
                layers += { salvagedGlass(b.centre, b.x, b.y) }
            }
            Tool -> {
                scale(96,4,1.15f,c.inkDim,.084f)
                ring(.865f,c.ground,.082f)
                ring(.84f,edge,.009f)
                repeat(4) { band(.887f,accent,.036f,it*90f+26,38f) }
                studs(.81f,.81f)
            }
            Cargo -> {
                repeat(4) {
                    val a = it*90f
                    repeat(12) { k -> band(.87f,accent.copy(.50f),.081f,a-29+k*5f,3.3f) }
                    band(1.095f,trim,.014f,a+32,26f)
                }
                ring(.78f,edge,.006f)
            }
            Jaws -> {
                repeat(4) {
                    band(1.1f,trim,.092f, it*90f+24,42f)
                    band(.86f,edge,.041f,it*90f+16,58f)
                    repeat(5) { k -> band(1.1f,c.ground,.096f,it*90f+34+k*5f,2f) }
                }
                studs(.73f,.73f)
            }
            Visor -> {
                for (i in listOf(-1f,1f)) repeat(6) {
                    val x = (.67f + it * .056f)*i
                    val cut = b.plate(x,-.64f,x+.027f*i,-.64f,x+.19f*i,-.06f,x+.16f*i,-.06f)
                    layers += { drawPath(cut, if (it==5) trim else accent.copy(.10f+it*.085f)) }
                }
                band(.845f,trim,.014f,57f,66f)
                band(.9f,accent,.038f,39f,102f)
            }
            Binnacle -> {
                ring(1.14f,trim,.009f)
                ring(1.17f,accent,.012f)
                scale(72,6,.91f,trim,.11f)
                band(.745f,accent,.012f,36f,108f)
                band(.78f,trim,.006f,25f,130f)
                repeat(12) { band(.945f,accent,.021f,it*30f-1,2f) }
            }
            Seed -> {
                repeat(4) {
                    val a = it*90f
                    repeat(6) { j ->
                        val vein = b.arc(.84f+j*.018f,a-36f,72f)
                        line(vein,accent.copy(.1f+j*.073f),.009f)
                    }
                    val tip = b.point(a,1.105f)
                    layers += {
                        drawCircle(trim.copy(.18f),.061f*d,tip)
                        drawCircle(trim,.022f*d,tip)
                    }
                }
            }
            Crystal -> {
                for (i in listOf(-1f,1f)) for (j in listOf(-1f,1f)) {
                    facets(b.plate(.49f*i,.65f*j,1.15f*i,.22f*j,.82f*i,.59f*j),accent)
                    facets(b.plate(.36f*i,.90f*j,1.08f*i,.39f*j,.72f*i,.73f*j),trim)
                }
                ring(.87f,accent.copy(.54f),.009f)
            }
            Filigree -> {
                ring(.89f,trim,.008f)
                ring(.76f,accent.copy(.56f),.007f)
                repeat(24) { i ->
                    val a = i * 15f
                    val p = b.point(a-7.5f,.886f)
                    val q = b.point(a+7.5f,.886f)
                    val tip = b.point(a,.716f)
                    val lace = Path().apply {
                        moveTo(p.x,p.y)
                        quadraticTo(tip.x,tip.y,q.x,q.y)
                    }
                    line(lace,accent.copy(.83f),.008f)
                    val jewel = b.point(a,1.105f)
                    layers += { drawCircle(if (i%3==0) trim else accent, if (i%3==0) .026f*d else .012f*d,jewel) }
                }
            }
        }
    }

    fun paint(scope: DrawScope) { layers.forEach { it(scope) } }
}

internal fun DrawScope.paintInstrument(style: DeckStyle, count: Int) {
    val b = Bezel(size, style.hero)
    Etching(b, style.colors).paint(this)
    // Long sight lines on narrow dials link each displaced label back to its own face.
    if (count > 0) repeat(count) { i ->
        val tip = b.point(b.bearing(i), 1.198f)
        val end = when (i) {
            0 -> Offset(center.x, 0f)
            1 -> Offset(center.x, size.height)
            2 -> Offset(0f, center.y)
            else -> Offset(size.width, center.y)
        }
        if ((tip-end).getDistance() > b.unit*.075f) {
            drawLine(style.colors.edge, end, tip, b.unit*.007f)
            drawCircle(style.colors.accent, b.unit*.012f, tip)
        }
    }
    val pen = Stroke(b.shieldWidth, join = StrokeJoin.Round)
    repeat(count) { drawPath(b.shieldTrack(it, count), style.colors.track, style = pen) }
}

@Composable
fun Instrument(
    style: DeckStyle, modifier: Modifier, faces: List<State<Float?>> = emptyList(),
    reveal: () -> Float = { 1f },
) {
    val count = faces.size
    val bezel = Modifier.surface(style, Surface.Instrument, count)
    Box(modifier) {
        Spacer(Modifier.matchParentSize().then(bezel))
        faces.forEachIndexed { index, value ->
            ShieldArc(style, count, index, value, Modifier.matchParentSize(), reveal)
        }
    }
}

@Composable
private fun ShieldArc(
    style: DeckStyle, count: Int, index: Int, value: State<Float?>, modifier: Modifier, reveal: () -> Float,
) {
    val arc = remember(style, count, index, value, reveal) {
        Modifier.graphicsLayer().drawWithCache {
            val b = Bezel(size, style.hero)
            val pen = Stroke(b.shieldWidth, join = StrokeJoin.Round)
            val bloom = Stroke(b.shieldWidth * 2.35f, join = StrokeJoin.Round)
            val core = Stroke(b.shieldWidth * .19f)
            val c = style.colors
            val bearing = b.bearing(index)
            val sweep = b.sweep(count)
            val circle = style.hero == Orbit || style.hero == Porcelain || style.hero == Binnacle || style.hero == Tool
            val origin = b.at(-1f,-1f)
            val diameter = Size(2*b.x, 2*b.y)
            val track = if (circle) null else b.shieldTrack(index, count)
            val measure = track?.let { PathMeasure().apply { setPath(it, false) } }
            val lit = Path()
            val breach = b.point(bearing)
            val a = Offset(b.unit*.058f,b.unit*.058f)
            val z = Offset(-a.x,a.y)
            onDrawBehind {
                val v = value.value?.coerceIn(0f, 1f) ?: return@onDrawBehind
                // Open a window around the midpoint of the actual lit span. Colour,
                // breach marks and the external percentage always use the live sample.
                val window = reveal()
                if (window <= 0f) return@onDrawBehind
                val color = c.shieldInk(v)
                if (v <= .02f) {
                    drawLine(color, breach-a, breach+a, b.unit*.026f)
                    drawLine(color, breach-z, breach+z, b.unit*.026f)
                    if (v == 0f) return@onDrawBehind
                }
                if (measure == null) {
                    // HWUI can draw a circular sector directly, without tessellating a moving path.
                    val angle = sweep*v*window
                    val middle = if (count == 1) -90f + sweep*v/2 else bearing
                    val start = middle - angle/2
                    drawArc(color.copy(.14f), start, angle, false, origin, diameter, style = bloom)
                    drawArc(color, start, angle, false, origin, diameter, style = pen)
                    drawArc(c.ink.copy(.48f), start, angle, false, origin, diameter, style = core)
                } else {
                    val fill = if (v == 1f && window == 1f) requireNotNull(track) else {
                        val span = measure.length * v * window
                        val middle = measure.length * (if (count == 1) v else 1f) / 2
                        val start = middle - span / 2
                        lit.reset()
                        measure.getSegment(start, start + span, lit, true)
                        lit
                    }
                    drawPath(fill, color.copy(.14f), style = bloom)
                    drawPath(fill, color, style = pen)
                    drawPath(fill, c.ink.copy(.48f), style = core)
                }
            }
        }
    }
    Spacer(modifier.then(arc))
}

fun DeckColors.shieldInk(value: Float): Color = when {
    value < .2f -> warning
    value < .5f -> caution
    else -> accent
}
