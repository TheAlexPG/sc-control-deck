package app.controldeck.style

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import kotlin.random.Random

private val iron = Color(0xFF131617)
private val bare = Color(0xFFB1BAB9)
private val oxide = Color(0xFFB35326)
private val primer = Color(0xFF8E5933)

internal fun DrawScope.rivet(p: Offset, d: Float) {
    drawCircle(iron, d, p)
    drawCircle(bare.copy(.55f), d*.72f, p - Offset(0f,d*.12f))
    if (d >= 3.dp.toPx()) {
        drawLine(iron, p - Offset(d*.53f,d*.19f), p + Offset(d*.53f,d*.19f), maxOf(1.5.dp.toPx(),d*.28f))
    }
}

/** Seeded once per plate size. Corrosion collects at the welded edges and under fasteners. */
internal fun DrawScope.wornSteel() {
    val w = size.width
    val h = size.height
    val d = w / 1138
    val random = Random(705)
    val panel = Brush.linearGradient(listOf(Color(0xFF484942), Color(0xFF242523), Color(0xFF373835),
        Color(0xFF202120), Color(0xFF4F4F49)), Offset(w*.26f,0f), Offset(w*.69f,h))
    drawRect(panel)
    repeat(1450) {
        val p = Offset(w*random.nextFloat(), h*random.nextFloat())
        val delta = Offset(d*(4+random.nextFloat()*86), d*random.nextFloat())
        drawLine(if (it%3 == 0) bare.copy(.046f) else Color.Black.copy(.09f), p, p+delta, d*.46f)
    }
    if (w < 500) return
    // The harness, seams and their corrosion terminate below both rows of type.
    clipRect(top = 120*d, bottom = h - 105*d) { repairs(w, h, d, random) }
}

private fun DrawScope.repairs(w: Float, h: Float, d: Float, random: Random) {
    for (x in listOf(.244f*w,.702f*w)) {
        drawLine(iron, Offset(x,0f), Offset(x,h), d*12)
        drawLine(bare.copy(.37f), Offset(x-6*d,0f), Offset(x-6*d,h), d)
        repeat(160) {
            val p = Offset(x+d*(random.nextFloat()-.5f)*7, h*it/160)
            drawCircle(oxide.copy(.18f), (2+random.nextFloat()*10)*d, p)
            drawLine(Color(0xFF5B5550), p-Offset(4*d,0f), p+Offset(3*d,2*d), d*4, StrokeCap.Round)
            drawLine(bare.copy(.52f), p-Offset(3*d,d), p+Offset(d,0f), d*.8f)
        }
    }
    // Loop the harness around the instrument, clear of the legends and data well.
    for (i in 0..2) {
        val cable = Path().apply {
            moveTo(w*.245f + i*d*10,h*.28f)
            cubicTo(w*.29f,h*(.08f+i*.021f), w*.37f,h*(.31f+i*.014f), w*.415f,h*.235f)
            moveTo(w*.54f,h*.77f)
            cubicTo(w*.60f,h*.88f-i*d*17,w*.693f,h*.81f-i*d*8,w*.71f,h*.66f)
        }
        drawPath(cable, Color.Black.copy(.72f), style = Stroke(11*d))
        drawPath(cable, if (i == 1) Color(0xFF863F20) else iron, style = Stroke(8*d))
        drawPath(cable, bare.copy(.32f), style = Stroke(1.1f*d))
    }
    for (sign in listOf(-1,1)) {
        val p = Offset(w*(.478f+sign*.154f),h*(.506f-sign*.298f))
        rotate(sign*6f, p) {
            val a = p - Offset(43*d,20*d)
            val patch = Size(86*d, 40*d)
            drawRect(iron, a-Offset(2*d,d), Size(90*d,46*d))
            drawRect(if (sign > 0) Color(0xFF596162) else Color(0xFF775035), a, patch)
            drawLine(bare, a, a + Offset(patch.width,0f), d)
            for (u in listOf(-1,1)) for (v in listOf(-1,1)) rivet(p+Offset(u*36*d,v*13*d),4*d)
            repeat(5) {
                val q = a + Offset((18+it*10)*d,29*d)
                drawLine(iron, q, q+Offset(10*d,-18*d), 5*d)
            }
        }
    }
}

/** A patched cast-metal flange. Only the corner of the glass takes a fracture. */
internal fun DrawScope.salvagedGlass(center: Offset, x: Float, y: Float) {
    fun p(u: Float, v: Float) = center + Offset(x*u, y*v)
    val d = minOf(x,y)
    val random = Random(83)
    for (side in listOf(-1f,1f)) {
        val seam = 1.09f*side
        val a = p(-.93f,seam)
        val b = p(.93f,seam)
        drawLine(iron,a,b,.105f*d)
        drawLine(if (side < 0) Color(0xFF666763) else Color(0xFF514538),a,b,.079f*d)
        drawLine(bare.copy(.67f),p(-.93f,seam-.032f),p(.93f,seam-.032f),.006f*d)
        for (i in -4..4) rivet(p(i*.214f,seam),d*.024f)
        repeat(64) {
            val u = (random.nextFloat()-.5f)*1.86f
            val t = random.nextFloat()
            val q = p(u,seam+(t-.5f)*.082f)
            val rust = (u*side > .42f || u < -.78f)
            val chip = Offset((.018f+random.nextFloat()*.04f)*d,-.008f*d)
            if (rust) drawCircle(oxide.copy(.44f),d*(.014f+.017f*random.nextFloat()),q)
            val wear = if (it%4 == 0) bare.copy(.62f) else if (rust) primer else iron.copy(.55f)
            drawLine(wear,q,q+chip,maxOf(1.5.dp.toPx(),.012f*d),StrokeCap.Round)
        }
        for (i in 0..4) {
            val q = p(side*1.085f,(random.nextFloat()-.5f)*1.7f)
            val r = d*(.018f+.04f*random.nextFloat())
            drawCircle(bare.copy(.38f),r,q+Offset(0f,.009f*d))
            drawCircle(Brush.radialGradient(listOf(iron,Color.Transparent),q,r),r,q)
        }
    }
    val crack = Path().apply {
        fun branch(vararg points: Float) {
            val start = p(points[0],points[1])
            moveTo(start.x,start.y)
            for (i in 2 until points.size step 2) {
                val next = p(points[i],points[i+1])
                lineTo(next.x,next.y)
            }
        }
        branch(-.9f,-.87f,-.81f,-.73f,-.84f,-.67f,-.73f,-.58f,-.71f,-.47f)
        branch(-.81f,-.73f,-.69f,-.76f,-.63f,-.69f,-.49f,-.66f)
        branch(-.73f,-.58f,-.66f,-.6f,-.58f,-.53f)
        branch(-.84f,-.67f,-.91f,-.58f)
    }
    drawPath(crack,iron,style = Stroke(.013f*d))
    drawPath(crack,bare.copy(.75f),style = Stroke(.005f*d))
    val tape = p(-.82f,-.83f)
    rotate(-39f,tape) {
        drawRect(Color(0xFF858372),tape-Offset(.206f*d,.055f*d),Size(.412f*d,.11f*d))
        repeat(12) {
            val q = tape+Offset(-.195f*d,(it-6)*.0085f*d)
            drawLine(if (it%3 == 0) bare.copy(.42f) else iron.copy(.22f),q,q+Offset(.39f*d,.003f*d),d*.004f)
        }
    }
}
