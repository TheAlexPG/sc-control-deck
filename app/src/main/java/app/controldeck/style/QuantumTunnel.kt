package app.controldeck.style

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import app.controldeck.style.HeroKind.*
import kotlin.math.*

/** One set of prints per instrument. The parent display list owns the aperture clip. */
internal class QuantumTunnel(private val b: Bezel, colors: DeckColors) {
    val aperture = b.arc(.936f)
    private val bounds = RectF(-1150f, -1150f, 1150f, 1150f)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val collar: Bitmap
    private val rays: Bitmap
    private val edge: Bitmap
    private val wave: Bitmap
    private val kind = b.kind
    private val rotation = when (kind) {
        Orbit -> 17f
        Porcelain -> -12f
        Binnacle -> -19f
        Tool -> 26f
        Crystal -> -8f
        Filigree -> 21f
        else -> 0f
    }
    private val pace = when (kind) {
        Porcelain -> .24f
        Filigree -> .29f
        Seed -> .38f
        Nacelle -> .36f
        Binnacle -> .34f
        Orbit -> .44f
        Cargo -> .47f
        Armour -> .48f
        Tool -> .51f
        Jaws -> .54f
        Salvage -> .56f
        Crystal -> .59f
        Carrier -> .62f
        Visor -> .82f
    }

    init {
        val art = TunnelArt(b, colors)
        collar = art.print(art::collar)
        rays = art.print(art::rays)
        edge = art.print(art::edge)
        wave = art.print(art::wave)
    }

    private fun Canvas.stamp(image: Bitmap, alpha: Float, radius: Float = 1f, angle: Float = 0f) {
        if (alpha <= .003f) return
        paint.alpha = (255f * alpha).toInt().coerceAtMost(255)
        save()
        scale(radius, radius)
        if (angle != 0f) rotate(angle)
        drawBitmap(image, null, bounds, paint)
        restore()
    }

    // Everything moves away from the same point just above the nose. Stagger the
    // two trains so an entire collar can pass the rim without a lull in the rays.
    fun draw(canvas: Canvas, age: Float, flow: Float, brake: Float, collapse: Float, burst: Float,
             exiting: Boolean, power: Float) = with(canvas) {
        val release = if (exiting) (age/.82f).coerceIn(0f,1f) else 0f
        val opacity = 1f-release
        val light = power * (1f-.88f*collapse) * (1f-release*release)
        val surge = burst + 4f*release*opacity
        save()
        translate(b.centre.x, b.centre.y)
        scale(b.x/1000f, b.y/1000f)
        val glow = if (exiting) .56f*(1f-age/3f).coerceAtLeast(0f) else 0f
        stamp(edge, glow + light*(.76f+.10f*sin(flow*pace*7f)) + .6f*surge)
        if (opacity > 0f) {
            save()
            translate(0f, -148f)
            val expansion = 1f-.13f*brake + .56f*release + .26f*burst
            val turn = rotation*flow
            for (i in 0..2) {
                val z = (flow*pace + i/3f)%1f
                val radius = (.075f + 1.76f*z*z)*expansion
                val fade = min(1f,z*2.6f) * min(1f,(1f-z)*5f)
                stamp(collar, light*fade*(.79f+.42f*surge), radius,
                    if (rotation == 0f) 0f else turn + i*120f)
            }
            for (i in 0..3) {
                val z = (flow*(.75f+.52f*pace) + i*.25f)%1f
                val radius = (.05f + 2.1f*z*z)*expansion
                val fade = min(1f,z*2.85f) * min(1f,(1f-z)*6f)
                stamp(rays, light*fade*(.94f+.54f*surge), radius, i*137.51f - turn*.32f)
            }
            if (collapse > 0f || burst > 0f || exiting) {
                val r = when {
                    exiting -> .17f + 2.18f*release
                    age < .24f -> 1.35f - age*5.25f
                    else -> .09f + (age-.24f)*3.1f
                }
                val flash = if (exiting) min(1f,opacity*2f) else max(collapse,burst)
                stamp(wave, flash, r)
                stamp(wave, flash*.72f, r*.68f)
            }
            restore()
        }
        restore()
    }
}

/** All paths, gradients and repeated details are rasterised here, never in draw(). */
private class TunnelArt(private val b: Bezel, colors: DeckColors) {
    private val kind = b.kind
    private val main = colors.accent.toArgb()
    private val trim = colors.secondary.toArgb()
    private val white = if (kind == Porcelain) 0xffffffff.toInt() else colors.ink.toArgb()
    private val metal = if (kind == Porcelain) 0xff54858e.toInt() else main
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val body = Path()
    private val seam = Path()
    private val inlay = Path()
    private val spark = Path()

    // Four ARGB prints, bounded even on a large external display.
    fun print(paint: (Canvas) -> Unit): Bitmap {
        val side = (2.3f * max(b.x,b.y)).roundToInt().coerceIn(1,768)
        val bitmap = Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.translate(side*.5f,side*.5f)
        canvas.scale(side/2300f,side/2300f)
        paint(canvas)
        bitmap.prepareToDraw()
        return bitmap
    }

    init {
        // Shape one sector, then cast the complete collar once. Two-sided
        // sections reflect instead of rotating, to preserve the direction of flow.
        fun Path.line(x: Float, y: Float, u: Float, v: Float) {
            moveTo(x,y)
            lineTo(u,v)
        }
        fun Path.face(vararg xy: Float) {
            moveTo(xy[0],xy[1])
            for (i in 2 until xy.size step 2) lineTo(xy[i],xy[i+1])
            close()
        }
        fun Path.cast(count: Int) {
            if (isEmpty) return
            val tile = Path(this)
            val transform = Matrix()
            for (i in 1 until count) {
                if (count == 2) transform.setScale(-1f,1f) else transform.setRotate(i*360f/count)
                addPath(tile,transform)
            }
        }
        val count = when (kind) {
            Orbit -> {
                seam.arcTo(-960f,-960f,960f,960f,-19f,39f,true)
                seam.arcTo(-910f,-910f,910f,910f,-18f,24f,true)
                for (i in 0..3) {
                    val a = i*PI/16
                    val x = cos(a).toFloat()
                    val y = sin(a).toFloat()
                    val inner = if (i == 0) 840f else 919f
                    spark.line(x*972,y*972,x*inner,y*inner)
                }
                inlay.addCircle(960f,0f,32f,Path.Direction.CW)
                8
            }
            Armour -> {
                body.face(1010f,-422f,1010f,422f,836f,295f,836f,-295f)
                seam.moveTo(842f,-302f)
                seam.lineTo(842f,302f)
                seam.lineTo(955f,383f)
                spark.line(903f,-190f,903f,190f)
                inlay.face(944f,-84f,1000f,-124f,1000f,124f,944f,84f)
                8
            }
            Carrier -> {
                seam.moveTo(420f,-720f)
                seam.lineTo(910f,-720f)
                seam.lineTo(910f,690f)
                seam.lineTo(530f,690f)
                for (i in -3..3) {
                    val y = 172f*i
                    body.face(768f,y-32f,900f,y-32f,900f,y+32f,768f,y+32f)
                    if (i%2 == 0) spark.line(670f,y,870f,y)
                }
                inlay.addRect(878f,-590f,944f,-415f,Path.Direction.CW)
                2
            }
            Salvage -> {
                // Spliced CRT raster with a broken joint and offset amber stripes.
                for (i in -5..5) {
                    val y = i*127f
                    val edge = if (i == -2 || i == 3) 810f else 1010f
                    seam.line(516f+(i*89%217),y,edge,y)
                    if (i%3 == 0) spark.line(793f,y+33f,edge,y+33f)
                }
                for (i in 0..4) {
                    val x = 335f+i*137
                    body.face(x,790f,x+87f,790f,x+180f,639f,x+93f,639f)
                }
                inlay.addRect(936f,-403f,988f,-116f,Path.Direction.CW)
                2
            }
            Porcelain -> {
                body.moveTo(930f,-335f)
                body.cubicTo(709f,-95f,704f,371f,847f,540f)
                body.quadTo(619f,294f,711f,-188f)
                body.close()
                seam.moveTo(930f,-335f)
                seam.cubicTo(709f,-95f,704f,371f,847f,540f)
                spark.arcTo(-981f,-981f,981f,981f,-18f,34f,true)
                9
            }
            Nacelle -> {
                for (i in 0..2) {
                    val x = 625f+i*138f
                    body.moveTo(x,-834f)
                    body.cubicTo(x+341f,-278f,x+67f,302f,x-246f,775f)
                    body.quadTo(x+270f,270f,x,-834f)
                    seam.moveTo(x,-834f)
                    seam.cubicTo(x+341f,-278f,x+67f,302f,x-246f,775f)
                }
                spark.moveTo(802f,-327f)
                spark.quadTo(805f,-41f,605f,326f)
                2
            }
            Cargo -> {
                seam.addRoundRect(616f,-814f,974f,814f,112f,112f,Path.Direction.CW)
                for (i in -3..3) {
                    val y = i*195f
                    body.addRoundRect(671f,y-67f,909f,y+67f,28f,28f,Path.Direction.CW)
                    spark.line(704f,y-37f,704f,y+37f)
                }
                inlay.addRect(802f,-55f,900f,55f,Path.Direction.CW)
                2
            }
            Visor -> {
                body.face(335f,-892f,1000f,562f,946f,530f)
                seam.line(240f,-800f,906f,811f)
                spark.line(570f,-590f,995f,341f)
                inlay.face(624f,-872f,976f,-36f,929f,-68f)
                2
            }
            Jaws -> {
                for (i in -1..1) {
                    val y = i*515f
                    body.face(970f,y-245f,970f,y+58f,653f,y+275f,653f,y+17f)
                    seam.line(664f,y+17f,972f,y-240f)
                    inlay.face(968f,y+97f,968f,y+144f,758f,y+279f,758f,y+232f)
                }
                2
            }
            Binnacle -> {
                seam.arcTo(-977f,-977f,977f,977f,-43f,86f,true)
                seam.moveTo(655f,-655f)
                seam.quadTo(1127f,0f,655f,655f)
                body.face(990f,0f,818f,-74f,464f,0f,818f,74f)
                spark.line(464f,0f,900f,0f)
                inlay.addCircle(674f,674f,31f,Path.Direction.CW)
                4
            }
            Seed -> {
                for (i in 0..2) {
                    val x = 479f+i*103f
                    seam.moveTo(x-225f,-844f)
                    seam.cubicTo(x-238f,-337f,x+543f,-179f,x+196f,298f)
                    seam.quadTo(x-67f,530f,x-95f,926f)
                    body.moveTo(x-60f,-479f)
                    body.quadTo(x+370f,-61f,x+196f,298f)
                    body.quadTo(x+442f,-47f,x-60f,-479f)
                    inlay.addCircle(x+196f,298f,25f,Path.Direction.CW)
                }
                spark.moveTo(524f,-384f)
                spark.quadTo(737f,-300f,928f,-327f)
                2
            }
            Crystal -> {
                body.face(422f,-603f,1010f,-148f,738f,614f)
                seam.moveTo(422f,-603f)
                seam.lineTo(1010f,-148f)
                seam.lineTo(738f,614f)
                spark.line(422f,-603f,738f,614f)
                inlay.face(932f,-126f,744f,530f,780f,59f)
                2
            }
            Filigree -> {
                body.moveTo(498f,0f)
                body.quadTo(809f,-349f,1000f,0f)
                body.quadTo(809f,349f,498f,0f)
                seam.addPath(body)
                spark.moveTo(697f,0f)
                spark.quadTo(793f,-117f,934f,0f)
                inlay.addCircle(839f,0f,31f,Path.Direction.CW)
                12
            }
            Tool -> {
                body.face(866f,-143f,866f,143f,729f,102f,729f,-102f)
                seam.arcTo(-918f,-918f,918f,918f,-10f,20f,true)
                inlay.addRect(786f,-31f,938f,31f,Path.Direction.CW)
                spark.line(711f,-74f,711f,74f)
                16
            }
        }
        body.cast(count)
        seam.cast(count)
        spark.cast(count)
        inlay.cast(count)
    }

    private fun ink(color: Int, alpha: Float, width: Float = 0f): Paint {
        pen.color = color
        pen.alpha = (alpha * 255).toInt().coerceIn(0,255)
        pen.style = if (width == 0f) Paint.Style.FILL else Paint.Style.STROKE
        pen.strokeWidth = width
        return pen
    }

    fun collar(canvas: Canvas) = with(canvas) {
        val weight = when (kind) {
            Armour, Jaws, Tool -> 32f
            Salvage, Cargo, Carrier -> 22f
            Porcelain, Filigree -> 11f
            else -> 16f
        }
        val surface = when (kind) {
            Armour, Tool, Jaws -> .58f
            Filigree, Crystal -> .23f
            else -> .4f
        }
        drawPath(body,ink(metal,surface))
        drawPath(seam,ink(metal,.16f,weight*4f))
        translate(11f,0f)
        drawPath(seam,ink(trim,.54f,weight))
        translate(-11f,0f)
        drawPath(seam,ink(metal,.94f,weight))
        drawPath(inlay,ink(trim,1f))
        drawPath(spark,ink(white,.96f,13f))
    }

    fun rays(canvas: Canvas) = with(canvas) {
        val count = when (kind) {
            Visor -> 38
            Orbit, Carrier -> 30
            Crystal, Filigree, Seed -> 13
            Porcelain -> 18
            else -> 22
        }
        val blade = Path()
        repeat(count) { i ->
            save()
            val jitter = (i*31%19)/19f
            rotate(360f*(i + jitter*.68f)/count)
            val tip = 755f + (i*127%327)
            val length = 182f + (i*47%259)
            val color = if (i%5 == 0) trim else metal
            val width = 8f + (i*7%12)
            translate(tip, 0f)
            // Each sector points down its own radius. The tip is the leading edge.
            when (kind) {
                Crystal -> {
                    blade.rewind()
                    blade.moveTo(0f,0f)
                    blade.lineTo(-97f,52f)
                    blade.lineTo(-length*1.19f,-76f)
                    blade.close()
                    drawPath(blade,ink(color,.84f))
                    drawLine(0f,0f,-length*1.19f,-76f,ink(white,1f,11f))
                }
                Seed, Filigree -> {
                    val bead = if (kind == Filigree) 23f else 34f
                    drawCircle(0f,0f,bead*2.6f,ink(color,.21f))
                    drawCircle(0f,0f,bead,ink(color,.93f))
                    drawCircle(0f,0f,bead*.54f,ink(white,.97f))
                    blade.rewind()
                    blade.moveTo(0f,0f)
                    blade.quadTo(-length*.37f,if (kind == Seed) 105f else 40f,-length,0f)
                    drawPath(blade,ink(trim,.65f,width))
                }
                Salvage, Tool -> {
                    // Amber rails break into paired fuse blocks with a hot end cap.
                    drawRect(-length,-width,0f,width,ink(color,.43f))
                    drawRect(-length*.59f,-width*.44f,0f,width*.44f,ink(color,.92f))
                    drawRect(-62f,-width*1.6f,0f,width*1.6f,ink(color,.87f))
                    drawRect(-15f,-width*1.6f,0f,width*1.6f,ink(white,.98f))
                    drawRect(-106f,-width*1.6f,-83f,width*1.6f,ink(trim,.78f))
                }
                Porcelain -> {
                    // Silver jet vanes with a champagne leading edge.
                    blade.rewind()
                    blade.moveTo(0f,0f)
                    blade.quadTo(-length*.44f,61f,-length*1.31f,4f)
                    blade.quadTo(-length*.38f,15f,-23f,-33f)
                    blade.close()
                    drawPath(blade,ink(color,.87f))
                    drawPath(blade,ink(white,.98f,9f))
                    drawLine(-66f,6f,0f,0f,ink(trim,.97f,14f))
                }
                else -> {
                    val tail = -length * when (kind) {
                        Visor -> 1.73f
                        Orbit, Nacelle -> 1.4f
                        else -> 1f
                    }
                    blade.rewind()
                    blade.moveTo(tail,0f)
                    blade.lineTo(0f,-width)
                    blade.lineTo(0f,width)
                    blade.close()
                    drawPath(blade,ink(color,.19f,width*3.4f))
                    drawPath(blade,ink(color,.96f))
                    drawLine(tail*.45f,0f,0f,0f,ink(white,.91f,width*.55f))
                    if (kind == Visor && i%2 == 0) {
                        drawLine(tail*.76f,34f,0f,34f,ink(trim,.97f,11f))
                    }
                    if (kind == Orbit && i%3 == 0) {
                        drawLine(0f,-31f,0f,31f,ink(white,.88f,9f))
                        drawCircle(0f,0f,17f,ink(white,1f))
                    }
                }
            }
            restore()
        }
    }

    fun edge(canvas: Canvas) = with(canvas) {
        // Follow even the square corners and the scallops of the actual bezel.
        val lip = b.arc(.938f).asAndroidPath()
        lip.offset(-b.centre.x,-b.centre.y)
        lip.transform(Matrix().apply { setScale(1000f/b.x,1000f/b.y) })
        for (i in 1..16) {
            val t = i/16f
            drawPath(lip,ink(metal,.14f-.12f*t,36f+540f*t*t))
        }
        drawPath(lip,ink(white,.9f,23f))
    }

    fun wave(canvas: Canvas) = with(canvas) {
        val halo = Paint().apply {
            shader = RadialGradient(0f,0f,1000f,
                intArrayOf(metal and 0xffffff,metal,metal and 0xffffff),
                floatArrayOf(0f,.79f,1f),Shader.TileMode.CLAMP)
        }
        drawCircle(0f,0f,1000f,halo)
        drawCircle(0f,0f,794f,ink(white,1f,47f))
        drawCircle(0f,0f,863f,ink(trim,1f,18f))
    }
}
