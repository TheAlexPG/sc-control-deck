package app.controldeck.style

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import app.controldeck.style.HeroKind.*
import kotlin.math.*

/**
 * The glass is clipped to the actual aperture, then drawn in thousandths of its
 * two radii. Each depth plane reuses the same tooling, including its highlights.
 * No bitmap, shader, path, particle or paint is constructed by the draw loop.
 */
internal class QuantumTunnel(private val b: Bezel, colors: DeckColors) {
    private val kind = b.kind
    private val aperture = b.arc(.932f).asAndroidPath()
    private val main = colors.accent.toArgb()
    private val trim = colors.secondary.toArgb()
    private val white = colors.ink.toArgb()
    private val base = (if (kind == Porcelain) colors.panel else colors.ground).toArgb()
    private val metal = if (kind == Porcelain) 0xff859ba3.toInt() else main
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeJoin = Paint.Join.ROUND }
    private val bloom = Paint().apply {
        shader = RadialGradient(0f,0f,1000f,
            intArrayOf(metal and 0xffffff, metal and 0xffffff, metal, metal and 0xffffff),
            floatArrayOf(0f,.38f,.76f,1f), Shader.TileMode.CLAMP)
    }
    private val shadow = Paint().apply {
        shader = RadialGradient(0f,0f,1000f, intArrayOf(base,base,base and 0xffffff),
            floatArrayOf(0f,.68f,1f), Shader.TileMode.CLAMP)
    }
    private val scan = Paint().apply {
        shader = LinearGradient(0f,-170f,0f,0f,metal and 0xffffff,metal,Shader.TileMode.CLAMP)
    }
    private val body = Path()
    private val seam = Path()
    private val inlay = Path()
    private val spark = Path()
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

    private val trails = when (kind) {
        Visor -> 46
        Carrier, Salvage, Crystal -> 30
        Porcelain, Filigree, Seed, Nacelle -> 12
        else -> 22
    }
    private val lane = FloatArray(trails) { .19f + .72f*((it*37+11)%47)/47f }
    private val offset = FloatArray(trails) { (it*.618034f)%1f }
    private val rate = FloatArray(trails) { (.68f+(it*13%23)*.025f) * (.48f+pace) }
    private val shard = Path().apply {
        moveTo(0f,0f)
        lineTo(30f,-72f)
        lineTo(-32f,-318f)
        close()
    }

    private fun ink(color: Int, alpha: Float, width: Float = 0f): Paint {
        pen.color = color
        pen.alpha = (alpha * 255).toInt().coerceIn(0,255)
        pen.style = if (width == 0f) Paint.Style.FILL else Paint.Style.STROKE
        pen.strokeWidth = width
        return pen
    }

    private fun Canvas.planes(flow: Float, brightness: Float) {
        val count = when (kind) {
            Visor, Porcelain, Filigree, Seed, Crystal, Nacelle -> 2
            Orbit, Carrier -> 4
            else -> 3
        }
        for (i in 0 until count) {
            val z = (flow*pace+i.toFloat()/count)%1f
            val distance = z*z
            val radius = .26f + 1.04f*distance
            val light = brightness * (z*3f).coerceAtMost(1f) * ((1f-z)*5f).coerceAtMost(1f)
            save()
            translate(0f,-320f + distance*540f)
            scale(radius,radius)
            if (rotation != 0f) rotate(rotation*flow + i*360f/count)
            val weight = when (kind) {
                Armour, Jaws, Tool -> 32f
                Salvage, Cargo, Carrier -> 20f
                Porcelain, Filigree -> 9f
                else -> 14f
            }
            val surface = when (kind) {
                Armour, Tool, Jaws -> .54f
                Filigree, Crystal -> .18f
                else -> .32f
            }
            drawPath(body,ink(metal,light*surface))
            drawPath(seam,ink(metal,.105f*light,weight*4f))
            // A hair of colour separation on the moving edge, even between faults.
            val parallax = (5f+pace*13f)*sin(flow*2.9f+z*4f)
            translate(parallax,0f)
            drawPath(seam,ink(trim,light*.37f,weight*.92f))
            translate(-parallax,0f)
            drawPath(seam,ink(metal,light*.82f,weight))
            drawPath(inlay,ink(trim,light))
            drawPath(spark,ink(if (kind == Porcelain) 0xffffffff.toInt() else white,light*.89f,12f))
            restore()
        }
    }

    private fun Canvas.stream(flow: Float, brightness: Float, burst: Float) {
        val stretch = when (kind) {
            Visor -> 2.95f
            Nacelle, Carrier -> 1.85f
            Salvage, Cargo, Tool -> .64f
            else -> 1f
        }
        for (i in 0 until trails) {
            val z = (flow*rate[i]+offset[i])%1f
            val side = if (i%2 == 0) 1f else -1f
            val y = -859f + 2100f*z*z
            val x = side*(201f + lane[i]*(346f + 864f*z*z))
            val length = (61f + 221f*z*z)*(stretch+burst)
            val dx = side*lane[i]*length*.411f
            val light = brightness * z * min(1f,(1f-z)*7f)
            val color = if (i%4 == 0 && kind != Porcelain) trim else metal
            val width = 5f+z*10f
            when (kind) {
                Crystal -> {
                    save()
                    translate(x,y)
                    scale(side*z,z)
                    rotate(-14f-lane[i]*19f)
                    drawPath(shard,ink(color,light*.87f))
                    drawLine(0f,0f,-32f,-318f,ink(white,light,10f))
                    restore()
                }
                Seed, Filigree -> {
                    val dot = x+side*78f*sin(6f*z)
                    drawCircle(dot,y,width*3.4f,ink(color,light*.24f))
                    drawCircle(dot,y,width*1.48f,ink(color,light))
                }
                Salvage, Tool -> {
                    drawRect(x-51f,y-length,x+51f,y,ink(color,light*.32f))
                    drawLine(x-51f,y,x+51f,y,ink(color,light,width))
                }
                else -> {
                    drawLine(x-dx,y-length,x,y,ink(color,light*.16f,width*3.6f))
                    drawLine(x-dx,y-length,x,y,ink(color,light,width))
                    if (i%3 == 0) drawLine(x-dx*.22f,y-length*.22f,x,y,ink(white,light,width*.7f))
                }
            }
        }
    }

    private fun Canvas.ripple(flow: Float, light: Float, slip: Float, lane: Float) {
        val y = ((flow*(.19f+pace*.39f))%1f)*2220f-1000f
        save()
        translate(0f,y)
        scan.alpha = (light*37).toInt()
        drawRect(-1000f,-170f,1000f,0f,scan)
        drawLine(-1000f,0f,1000f,0f,ink(metal,.32f*light,8f))
        restore()
        if (slip == 0f) return
        val cut = (lane-.5f)*b.centre.y*2f/b.y
        val strength = abs(slip)
        val shift = slip*185f
        drawRect(-1000f,cut,1000f,cut+81f,ink(base,strength*.82f))
        for (i in 0..2) {
            val edge = cut+i*32f
            val join = shift*(i-1)
            val color = if (i == 1) trim else main
            drawLine(-1000f,edge,join+shift,edge,ink(color,strength,11f))
            drawLine(join,edge+shift*.13f,1000f,edge+shift*.13f,ink(white,strength*.65f,7f))
        }
    }

    private fun Canvas.wave(radius: Float, intensity: Float) {
        save()
        scale(radius,radius)
        bloom.alpha = (intensity*145).toInt()
        drawCircle(0f,0f,1000f,bloom)
        drawCircle(0f,0f,775f,ink(metal,intensity,36f))
        drawCircle(0f,0f,810f,ink(white,intensity*.88f,14f))
        restore()
    }

    private fun Canvas.shade(y: Float, w: Float, h: Float, opacity: Float) {
        save()
        translate(0f,y)
        scale(w,h)
        shadow.alpha = (255*opacity).toInt()
        drawCircle(0f,0f,1000f,shadow)
        restore()
    }

    fun draw(canvas: Canvas, age: Float, flow: Float, brake: Float, collapse: Float, burst: Float,
             exiting: Boolean, power: Float, slip: Float, lane: Float) = with(canvas) {
        save()
        clipPath(aperture)
        translate(b.centre.x,b.centre.y)
        scale(b.x/1000f,b.y/1000f)
        val release = if (exiting) (age/.68f).coerceAtMost(1f) else 0f
        if (release < 1f) {
            val opacity = 1f-release
            val light = opacity*power*(1f-.84f*collapse)
            save()
            val radius = 1f-.19f*brake + .52f*release
            scale(radius,radius)
            bloom.alpha = (light*(40f+13f*sin(flow*pace*7f))).toInt()
            drawCircle(0f,0f,1000f,bloom)
            planes(flow,light)
            stream(flow,light,burst)
            restore()
            ripple(flow,light,slip,lane)
            if (collapse > 0f || burst > 0f) {
                // A single contraction into the optical centre, followed by a faster shock front.
                val r = if (age < .24f) 1.19f-age*4.55f else .098f+(age-.24f)*3.35f
                wave(r, max(collapse*.87f,burst))
            }
            if (exiting) wave(.70f+release*.98f,opacity*.72f)
            // Soft windows over heading, speed, units and hull. Leave the wings exposed.
            shade(-410f,.99f,.62f,.96f*opacity)
            shade(647f,.77f,.29f,.95f*opacity)
        }
        if (exiting) {
            bloom.alpha = (54f*(1f-age/3f).coerceAtLeast(0f)).toInt()
            drawCircle(0f,0f,1000f,bloom)
        }
        restore()
    }
}
