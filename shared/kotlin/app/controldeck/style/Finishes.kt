package app.controldeck.style

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import app.controldeck.style.HeroKind.*
import kotlin.math.min
import kotlin.random.Random

fun DeckStyle.silhouette(scale: Float = 1f): Shape {
    val cut = corner * scale
    return when (shape) {
        PanelShape.Square -> RoundedCornerShape(cut)
        PanelShape.Rounded -> RoundedCornerShape(cut)
        PanelShape.Chamfer -> CutCornerShape(topStart = cut, bottomEnd = cut)
        PanelShape.Notched -> CutCornerShape(topEnd = cut, bottomStart = cut)
        PanelShape.Leaf -> RoundedCornerShape(cut, 4.dp, cut, 4.dp)
        PanelShape.Bracket -> RectangleShape
    }
}


// The painting worker owns this tile. Each finished print contains its own baked-in grain.
private var lastGrain: Pair<HeroKind, Brush>? = null

internal fun DrawScope.grain(kind: HeroKind): Brush {
    lastGrain?.takeIf { it.first == kind }?.let { return it.second }
    val n = 192
    val tile = ImageBitmap(n, n)
    val random = Random(41 + kind.ordinal)
    CanvasDrawScope().draw(this, layoutDirection, Canvas(tile), Size(n.toFloat(), n.toFloat())) {
        fun coord() = n * random.nextFloat()
        val white = Color.White
        val dark = Color.Black
        when (kind) {
            Visor -> {
                // Two-over-two carbon weave, with a highlight along individual fibres.
                for (y in 0..23) for (x in 0..23) {
                    val across = (x+y)%4 < 2
                    val a = Offset(x*8f, y*8f)
                    repeat(4) { i ->
                        val p = a + if (across) Offset(0f,2f*i) else Offset(2f*i,0f)
                        drawLine(if (across) white.copy(.034f+i*.017f) else dark.copy(.12f+i*.05f),
                            p, p + if (across) Offset(8f,0f) else Offset(0f,8f), 1.65f)
                    }
                }
            }
            Porcelain, Nacelle -> {
                // A continuous enamel glaze. No dirt or scratches on the porcelain.
                drawRect(Brush.horizontalGradient(listOf(Color.Transparent, white.copy(.042f), Color.Transparent)))
            }
            Seed, Filigree, Crystal -> {
                repeat(12) {
                    val y = it*16f
                    val line = Path().apply {
                        moveTo(0f,y)
                        when (kind) {
                            Seed -> cubicTo(56f,y-25f,128f,y+25f,192f,y)
                            Crystal -> { lineTo(64f,y-24f); lineTo(192f,y) }
                            else -> { quadraticTo(48f,y-24f,96f,y); quadraticTo(144f,y+24f,192f,y) }
                        }
                    }
                    drawPath(line, white.copy(.065f), style = Stroke(1.15f))
                }
            }
            Orbit, Cargo, Salvage -> repeat(540) {
                val p = Offset(coord(), coord())
                val shade = if (it%2==0) white.copy(.066f) else dark.copy(.17f)
                val length = 8 + coord()*.46f
                drawLine(shade, p, p + Offset(length,0f), .85f)
                if (p.x + length > n) drawLine(shade,Offset(0f,p.y),Offset(p.x+length-n,p.y),.85f)
            }
            else -> repeat(if (kind == Binnacle) 950 else 3900) {
                val p = Offset(coord(),coord())
                val r = .35f + random.nextFloat() * if (kind == Binnacle) 2.6f else 1.1f
                val q = p + Offset(if (kind == Binnacle) r*1.6f else .1f, r*.42f)
                drawLine(white.copy(.105f),p+Offset(0f,1f),q+Offset(0f,1f),r,StrokeCap.Round)
                drawLine(dark.copy(.22f),p,q,r,StrokeCap.Round)
            }
        }
    }
    return ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated)).also { lastGrain = kind to it }
}

private fun HeroKind.trim(c: DeckColors) = when (this) {
    Porcelain -> Color(0xFFBC9763)
    Binnacle -> Color(0xFFDA8954)
    Orbit -> Color(0xFF88ABCA)
    Nacelle -> Color(0xFFAFD3E7)
    Armour, Salvage, Tool, Jaws -> Color(0xFF919794)
    Carrier -> Color(0xFF99A481)
    Cargo -> Color(0xFF92ABB5)
    Crystal, Seed, Filigree, Visor -> c.accent
}

internal fun machining(kind: HeroKind, c: DeckColors, center: Offset): Brush {
    val metal = kind.trim(c)
    val glint = lerp(metal, Color.White, .66f)
    val shadow = lerp(metal, c.ground, .77f)
    return Brush.sweepGradient(listOf(shadow, metal, glint, shadow, c.edge, metal,
        shadow, glint, metal, c.edge, glint, shadow), center)
}

/** The same tooling cuts the fascia, the panel lip and the switch, at their actual size. */
internal fun DrawScope.paintFinish(s: DeckStyle, surface: Surface) {
    val key = surface == Surface.Key || surface == Surface.LitKey
    val lit = surface == Surface.LitKey
    val header = surface == Surface.Header
    val c = s.colors
    val kind = s.hero
    val trim = kind.trim(c)
    val light = kind == Porcelain
    val d = 1.dp.toPx()
    val w = size.width
    val h = size.height
    val hard = kind.bridge == Bridge.Workshop || kind.bridge == Bridge.Combat || kind.bridge == Bridge.Freight
    val depth = (if (hard) 5.6f else if (light) 3.1f else 4.4f)*d
    val shape = if (header) RectangleShape else s.silhouette(if (key) .78f else 1f)
    val path = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@paintFinish)) }
    val base = if (lit) c.accent else if (header) lerp(c.panel,c.ground,.42f) else c.panel
    val highlight = if (lit) c.onAccent else trim
    val glint = lerp(trim, Color.White, .52f)
    val shadow = lerp(c.ground, Color.Black, if (light) .16f else .57f)
    val moulded = kind == Nacelle || light || kind == Tool || kind == Binnacle
    val shoulder = min(.24f, (if (moulded) 17 else 10)*d/h)
    clipPath(path) {
        drawRect(Brush.verticalGradient(
            0f to lerp(base, if (lit) c.onAccent else glint, if (lit) .07f else .24f),
            shoulder to lerp(base, if (lit) base else trim, if (key) .085f else .034f),
            .56f to base,
            1f-shoulder to lerp(base, c.ground, if (lit) .025f else .2f),
            1f to lerp(base, shadow, if (lit) .10f else .75f),
        ))
        drawRect(grain(kind), alpha = if (lit) .23f else if (key) .69f else .54f)
        // Inset display gasket or the underside of a raised key.
        val edge = Brush.verticalGradient(
            0f to glint, .06f to trim, .28f to c.edge, .61f to shadow, .94f to c.edge, 1f to shadow,
        )
        drawPath(path, if (lit) c.onAccent.copy(.38f) else shadow, style = Stroke(depth*2.1f))
        drawPath(path, edge, alpha = if (lit) .63f else .91f, style = Stroke(depth*1.48f))
        drawPath(path, if (lit) c.accent else glint.copy(.75f), style = Stroke(1.45f*d))
        val inset = maxOf(12*d, s.corner.toPx())
        if (w > inset*2 + 12*d) {
            val length = w - 2*inset
            translate(inset, 0f) { lip(kind, c, highlight, length, d, key) }
            rotate(180f) { translate(inset, 0f) { lip(kind, c, highlight, length, d, key) } }
        }
        if (hard && !header) {
            val r = if (key) 2.75f*d else 3.65f*d
            val x = if (kind == Tool) 8*d else 6.5f*d
            if (kind != Cargo) {
                val a = if (kind == Armour) Offset(x,x) else Offset(x,h-x)
                rivet(a,r)
                rivet(Offset(w-a.x,h-a.y),r)
            }
            if (kind == Jaws || kind == Carrier || kind == Salvage || kind == Armour || kind == Tool) {
                val rng = Random(w.toInt()*7 + h.toInt())
                val chips = when (kind) { Salvage -> 12; Jaws -> 7; Armour -> 2; else -> 4 }
                repeat(chips) {
                    val p = Offset((10 + rng.nextFloat()*24)*d, (2+rng.nextFloat()*2)*d)
                    val a = if (it%2 == 0) p else Offset(w-p.x,h-p.y)
                    val b = a + Offset((3 + rng.nextFloat()*4)*d, -rng.nextFloat()*d)
                    val wear = if (kind == Salvage) Color(0xFF90451D) else shadow
                    drawLine(if (it%3 == 1) glint.copy(.68f) else wear,a,b,1.8f*d,StrokeCap.Round)
                }
            }
        }
        if (!key && !header && h > 64*d) {
            val height = h - inset*2
            if (height > 22*d) {
                translate(0f,inset) { spine(kind, c, trim, height, d) }
                rotate(180f) { translate(0f,inset) { spine(kind, c, trim, height, d) } }
            }
        }
    }
}

/** Exposed sides of a module, in the clearance between its wall and its readouts. */
private fun DrawScope.spine(kind: HeroKind, c: DeckColors, trim: Color, h: Float, d: Float) {
    val dark = lerp(Color.Black,c.ground,.35f)
    val span = min(h*.68f,126*d)
    val top = (h-span)/2
    fun rail(x: Float, y: Float, length: Float, width: Float, ink: Color) =
        drawLine(ink,Offset(x*d,y),Offset(x*d,y+length),width*d,StrokeCap.Round)
    when (kind) {
        Orbit -> {
            rail(3.5f,top,span,5f,dark)
            rail(3.5f,top,span,2f,c.edge)
        }
        Armour, Jaws, Salvage, Carrier, Cargo, Tool -> {
            val length = min(h*.35f, if (kind==Cargo) 83*d else 51*d)
            val start = if (kind==Carrier || kind==Jaws) h*.07f else (h-length)/2
            rail(4f,start,length,7.2f,dark)
            val step = when (kind) {
                Tool, Cargo -> 7*d
                Jaws -> 8*d
                else -> 6*d
            }
            if (kind==Salvage) {
                rail(3f,start,length,2.4f,Color(0xFFAD522A))
                rail(5.4f,start,length,1.6f,trim)
            }
            val n = (length/step).toInt().coerceAtLeast(1)
            repeat(n) {
                val y = start+it*step
                val ink = when (kind) {
                    Cargo -> if (it%5==0) c.secondary else trim
                    Carrier -> c.secondary
                    Jaws -> if (it%2==0) c.secondary else c.edge
                    Salvage -> if (it%4==0) trim else return@repeat
                    else -> trim
                }
                val slant = when (kind) { Tool -> 2*d; Jaws -> 4*d; else -> 0f }
                val p = Offset(1.8f*d,y+slant)
                val q = Offset(6.6f*d,y)
                drawLine(ink,p,q,step*.56f)
            }
        }
        Nacelle, Porcelain -> {
            rail(3.7f,top,span,5.3f,if (kind==Porcelain) c.track else c.ground)
            rail(3.7f,top,span,3.3f,trim)
            rail(4.6f,top,span,1f,Color.White)
            if (kind==Nacelle) rail(3f,top,span,1.4f,c.accent)
        }
        Binnacle -> {
            rail(2f,0f,h,1.5f,trim)
            rail(5f,0f,h,2.8f,c.ground)
            repeat((h/(15*d)).toInt()) { rail(5f,it*15*d,9*d,1.8f,c.secondary) }
        }
        Visor, Crystal -> {
            val p = Path().apply {
                moveTo(d,top); lineTo(7.5f*d,top+span*.32f); lineTo(1.5f*d,top+span); close()
            }
            drawPath(p,Brush.verticalGradient(listOf(c.secondary,c.edge,c.accent),top,top+span))
            if (kind==Visor) {
                repeat(3) {
                    val y = top+span*.45f+it*4*d
                    drawLine(c.ground,Offset(d,y),Offset(8*d,y-2*d),1.7f*d)
                }
            }
        }
        Seed, Filigree -> {
            val n = (h/(if (kind==Seed) 48*d else 30*d)).toInt().coerceAtLeast(1)
            repeat(n) {
                val y = h*it/n
                val interval = h/n
                val p = Path().apply {
                    moveTo(3*d,y)
                    quadraticTo(11*d,y+interval*.5f,3*d,y+interval)
                    quadraticTo(-d,y+interval*.5f,3*d,y)
                }
                drawPath(p,c.ground)
                drawPath(p,trim,style = Stroke(1.6f*d))
                drawCircle(c.secondary,1.6f*d,Offset(4*d,y+interval*.5f))
            }
        }
    }
}

internal fun DrawScope.lip(kind: HeroKind, c: DeckColors, metal: Color, w: Float, d: Float, key: Boolean) {
    val dark = Color(0xFF0B1016)
    val gleam = lerp(metal,Color.White,.38f)
    val mid = w/2
    fun line(color: Color, x: Float, y: Float, end: Float, bottom: Float, width: Float) =
        drawLine(color, Offset(x,y*d), Offset(end,bottom*d), width*d)
    fun strip(color: Color, x: Float, y: Float, length: Float, height: Float) =
        drawRect(color, Offset(x,y*d), Size(length,height*d))
    val bank = min(w*.70f, if (key) 60*d else 132*d)
    val left = mid-bank/2
    when (kind) {
        Orbit -> Unit // Uninterrupted brushed bevel. FrameLight supplies the reflection.
        Armour -> {
            strip(dark,left,0f,bank,6f)
            repeat(2) {
                val x = left + it*bank*.54f
                strip(metal,x,.65f,bank*.46f,4.2f)
                line(gleam,x,1f,x+bank*.46f,1f,1.5f)
                line(c.accent,x+bank*.1f,4f,x+bank*.32f,4f,1.8f)
            }
        }
        Carrier -> {
            strip(c.ground,0f,1f,w,4.7f)
            repeat(5) {
                val x = mid+(it-2)*8*d
                line(if (it==2) c.accent else c.secondary,x,1f,x,if (it%2==0) 6.5f else 4f,2f)
            }
            line(metal,0f,3f,w*.19f,3f,3f)
        }
        Salvage -> {
            strip(dark, left,1f,bank,4.7f)
            repeat(3) { strip(metal,mid+(it-1)*9*d-3*d,2f,6*d,2.6f) }
            line(Color(0xFF985032),0f,2.4f,w*.16f,1.8f,2.3f)
        }
        Porcelain -> {
            line(Color.White,0f,3.6f,w,3.6f,1.4f)
            line(metal,w*.08f,2.6f,w*.92f,2.6f,.92f)
            repeat(3) {
                val x = mid+(it-1)*8*d
                line(c.secondary,x,1f,x,if (it==1) 6f else 4.5f,1.8f)
            }
        }
        Nacelle -> {
            val a = Offset(left,3.7f*d)
            val b = Offset(left+bank,3.7f*d)
            drawLine(c.ground,a,b,6*d,StrokeCap.Round)
            drawLine(metal,a,b,4.4f*d,StrokeCap.Round)
            drawLine(c.accent,a,b,2.1f*d,StrokeCap.Round)
            line(gleam,left,2f,left+bank,2f,.8f)
        }
        Cargo -> {
            strip(dark,left,.6f,bank,6.2f)
            val n = (bank/(10*d)).toInt().coerceAtLeast(1)
            repeat(n) {
                val x = left + bank*it/n
                strip(if (it in n/3..n*2/3) c.secondary else metal,x,1.2f,bank*.58f/n,4.4f)
            }
        }
        Visor -> {
            line(c.secondary,0f,2.8f,w*.47f,2.8f,1.6f)
            repeat(3) {
                val x = mid + it*d*8
                line(if (it==0) c.secondary else c.accent,x,6f,x+5*d,1f,2.5f)
            }
        }
        Jaws -> {
            val count = if (key) 4 else 7
            strip(dark, left,0f,bank,6.2f)
            repeat(count) {
                val x = left + it*bank/count
                line(c.secondary,x,5.5f,x+4*d,.8f,3.8f)
            }
        }
        Binnacle -> {
            line(metal,0f,1.4f,w,1.4f,2.3f)
            line(gleam,0f,.9f,w,.9f,.6f)
            line(c.ground,0f,5f,w,5f,3.4f)
            val n = (w/(15*d)).toInt().coerceAtLeast(1)
            repeat(n) {
                val x = it*w/n
                line(c.secondary.copy(.87f),x,5f,x+.62f*w/n,5f,1.8f)
            }
        }
        Seed -> {
            val vein = Path().apply {
                moveTo(0f,d)
                cubicTo(w*.18f,4*d,w*.33f,6*d,mid,3*d)
                cubicTo(w*.65f,6*d,w*.77f,4*d,w,d)
            }
            drawPath(vein,metal.copy(.86f),style = Stroke(2*d))
            drawCircle(c.ground,3.7f*d,Offset(mid,3.6f*d))
            drawCircle(c.secondary,2.2f*d,Offset(mid,3.6f*d))
        }
        Crystal -> {
            repeat(3) { i ->
                val x = w*.18f*i
                val shard = Path().apply {
                    moveTo(x,0f); lineTo(x+w*.44f,d); lineTo(x+w*.16f,6.8f*d); close()
                }
                drawPath(shard,Brush.linearGradient(listOf(c.edge,metal,c.ground),Offset(x,0f),Offset(x+w*.44f,6*d)))
                line(c.secondary,x+w*.16f,6f,x+w*.44f,1f,1.6f)
            }
        }
        Filigree -> {
            strip(c.ground,0f,0f,w,6.7f)
            val n = (w/(24*d)).toInt().coerceAtLeast(1)
            repeat(n) {
                val x = w*it/n
                val loop = Path().apply {
                    moveTo(x,3.4f*d)
                    quadraticTo(x+w/n*.5f,-2*d,x+w/n,3.4f*d)
                    quadraticTo(x+w/n*.5f,8.8f*d,x,3.4f*d)
                }
                drawPath(loop,metal,style = Stroke(1.6f*d))
            }
        }
        Tool -> {
            strip(dark, left,0f,bank,6.4f)
            val n = (bank/(8*d)).toInt().coerceAtLeast(1)
            repeat(n) {
                val x = left+it*bank/n
                line(metal,x,5.4f,x+3*d,1f,3f)
            }
        }
    }
}
