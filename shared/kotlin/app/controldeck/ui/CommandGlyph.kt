package app.controldeck.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Concrete control symbols are used only for ids whose function is known. */
@Composable
internal fun CommandGlyph(id: String, color: Color) {
    val kind = when (id) {
        "v_toggle_landing_system" -> Symbol.Gear
        "v_deploy_landing_system" -> Symbol.Lower
        "v_lights" -> Symbol.Light
        "v_invoke_ping" -> Symbol.Ping
        "v_master_mode_set_scm" -> Symbol.Scm
        "v_master_mode_set_stealth" -> Symbol.Stealth
        "v_ifcs_reset_gmeter_max" -> Symbol.Reset
        "v_toggle_qdrive_engagement" -> Symbol.Jump
        "v_master_mode_cycle" -> Symbol.Mode
        "v_atc_request" -> Symbol.Tower
        "v_flightready" -> Symbol.Ready
        else -> return
    }
    val small = LocalForm.current.pocket
    Spacer(Modifier.size(if (small) 18.dp else 24.dp, if (small) 16.dp else 21.dp).drawBehind {
        val d = size.width / 24
        val pen = Stroke(d * 1.65f)
        fun line(x: Int, y: Int, u: Int, v: Int) =
            drawLine(color,Offset(x*d,y*d),Offset(u*d,v*d),pen.width)
        fun circle(x: Int, y: Int, r: Int) = drawCircle(color,r*d,Offset(x*d,y*d),style = pen)
        when (kind) {
            Symbol.Gear, Symbol.Lower -> {
                line(6,2,18,2)
                line(12,2,12,8)
                line(5,8,19,8)
                for (x in listOf(5,19)) {
                    line(x,8,x,12)
                    circle(x,15,3)
                }
                if (kind == Symbol.Lower) {
                    line(12,11,12,18)
                    line(9,15,12,18)
                    line(15,15,12,18)
                }
            }
            Symbol.Light -> {
                drawArc(color,90f,180f,false,Offset(2*d,3*d),Size(18*d,14*d),style = pen)
                line(11,3,11,17)
                repeat(3) { line(14,4+it*5,23,6+it*5) }
            }
            Symbol.Ping -> {
                circle(12,10,8)
                circle(12,10,4)
                line(12,10,21,1)
            }
            Symbol.Scm -> {
                circle(12,10,7)
                line(12,0,12,6)
                line(12,14,12,20)
                line(2,10,8,10)
                line(16,10,22,10)
            }
            Symbol.Stealth -> {
                drawArc(color,210f,120f,false,Offset(0f,5*d),Size(24*d,15*d),style = pen)
                drawArc(color,30f,120f,false,Offset(0f,0f),Size(24*d,15*d),style = pen)
                circle(12,10,3)
                line(3,19,21,1)
            }
            Symbol.Jump -> {
                circle(14,10,8)
                line(1,7,11,7)
                line(3,13,11,13)
                line(10,5,17,10)
                line(17,10,10,15)
            }
            Symbol.Mode -> {
                line(2,6,21,6)
                line(16,1,21,6)
                line(3,15,22,15)
                line(3,15,8,20)
            }
            Symbol.Tower -> {
                line(8,20,12,5)
                line(16,20,12,5)
                line(9,15,15,15)
                circle(12,5,2)
                for (a in listOf(135f,315f)) drawArc(color,a,90f,false,Offset(5*d,-2*d),Size(14*d,14*d),style=pen)
            }
            Symbol.Ready -> {
                drawArc(color,0f,300f,false,Offset(3*d,2*d),Size(17*d,17*d),style=pen)
                line(8,9,12,13)
                line(12,13,22,2)
            }
            Symbol.Reset -> {
                drawArc(color,-80f,304f,false,Offset(4*d,2*d),Size(16*d,16*d),style = pen)
                line(6,1,6,6)
                line(6,6,11,6)
                line(12,11,16,7)
            }
        }
    })
}

private enum class Symbol { Gear, Lower, Light, Ping, Scm, Stealth, Reset, Jump, Mode, Tower, Ready }
