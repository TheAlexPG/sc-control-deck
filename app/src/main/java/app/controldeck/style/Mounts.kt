package app.controldeck.style

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.controldeck.style.HeroKind.*

/** Outer tooling never enters the shield track. Angles follow the actual contour,
 * including the straight sides of a clamp and the lobes of the organic instruments. */
internal fun DrawScope.mount(b: Bezel, c: DeckColors) {
    val d = b.unit
    val minimum = 1.5.dp.toPx()
    val metal = machining(b.kind, c, b.centre)
    val black = Color(0xFF090D12)
    fun rail(r: Float, a: Float, sweep: Float, width: Float, ink: Color) =
        drawPath(b.arc(r,a,sweep),ink,style = Stroke(maxOf(d*width, minimum), join = StrokeJoin.Round))
    fun seat(r: Float, a: Float, sweep: Float, width: Float) {
        val cut = b.arc(r,a,sweep)
        drawPath(cut,black,style = Stroke(d*(width+.024f)))
        drawPath(cut,metal,style = Stroke(d*width))
        drawPath(cut,grain(b.kind),style = Stroke(d*width))
    }
    repeat(4) { quadrant ->
        val a = quadrant*90f
        when (b.kind) {
            Orbit -> {
                rail(1.075f,a+7,76f,.051f,black)
                rail(1.075f,a+10,70f,.018f,c.edge)
                rivet(b.point(a,1.076f),.032f*d)
            }
            Porcelain -> {
                rail(1.088f,a+1,88f,.007f,Color.White)
                rail(1.048f,a+2,86f,.007f,c.secondary)
            }
            Nacelle -> {
                seat(1.118f,a+29,32f,.064f)
                rail(1.115f,a+31,28f,.024f,c.accent)
                rail(1.132f,a+32,26f,.006f,Color.White)
            }
            Armour, Carrier, Jaws -> {
                val t = if (b.kind==Carrier) a+45 else a
                seat(1.112f,t-15,30f,.098f)
                rail(1.115f,t-10,20f,.056f,c.ground)
                repeat(5) {
                    val u = t+(it-2)*3.8f
                    drawLine(c.edge,b.point(u,1.09f),b.point(u,1.135f),maxOf(minimum,d*.02f))
                }
                for (i in listOf(-1,1)) rivet(b.point(t+i*12,1.11f),d*.029f)
            }
            Cargo -> {
                seat(1.116f,a-24,48f,.077f)
                rail(1.116f,a-20,40f,.062f,black)
                repeat(15) {
                    val t = a + (it-7)*2.55f
                    drawLine(if (it%5==0) c.secondary else c.edge,b.point(t,1.09f),b.point(t,1.14f),.029f*d)
                }
            }
            Visor -> {
                rail(1.127f,a+9,69f,.085f,c.ground)
                drawPath(b.arc(1.127f,a+9,69f),grain(b.kind),style = Stroke(.084f*d))
                rail(1.166f,a+9,34f,.008f,c.secondary)
                rail(1.166f,a+43,35f,.008f,c.accent)
            }
            Binnacle -> {
                rail(1.114f,a,90f,.037f,c.ground)
                repeat(12) { rail(1.115f,a+it*7.5f,4.7f,.013f,c.secondary) }
            }
            Seed -> {
                repeat(2) { i ->
                    val p = b.point(a,1.105f)
                    val q = b.point(a+39+i*18,1.058f)
                    val tip = b.point(a+21+i*9,1.23f)
                    val vein = Path().apply {
                        moveTo(p.x,p.y)
                        quadraticTo(tip.x,tip.y,q.x,q.y)
                    }
                    drawPath(vein,c.accent.copy(.55f-i*.2f),style = Stroke(maxOf(minimum,.014f*d)))
                }
            }
            Crystal -> {
                rail(1.14f,a+7,41f,.014f,c.secondary)
                rail(1.16f,a+26,57f,.006f,c.accent)
            }
            Filigree -> repeat(6) {
                val angle = a+it*15
                val p = b.point(angle,1.105f)
                drawCircle(black,.041f*d,p)
                drawCircle(metal,.035f*d,p)
                drawCircle(c.ground,.028f*d,p)
                if (.009f*d >= minimum) drawCircle(Color.White,.009f*d,p-Offset(.012f*d,.014f*d))
                rail(1.115f,angle+2,11f,.009f,c.accent)
            }
            Tool -> {
                rail(1.064f,a,90f,.057f,black)
                repeat(18) {
                    val t = a+it*5f
                    drawLine(lerp(c.edge,c.inkDim,.36f),b.point(t,1.04f),b.point(t+1f,1.09f),.036f*d)
                }
            }
            Salvage -> Unit // patina and fasteners are part of the patched glass
        }
    }
}
