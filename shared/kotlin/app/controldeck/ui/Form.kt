package app.controldeck.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Four arrangements of the same cockpit. [width] and [height] are the least an arrangement needs in dp.
 * A smaller window gets the whole deck scaled down a little instead of a fifth arrangement, and on a
 * large monitor everything grows with the window.
 */
internal enum class Form(val width: Int, val height: Int) {
    /** A tablet or a monitor on its side. */
    Wide(1180, 720),
    /** A tablet held upright. */
    Tall(740, 1040),
    /** A phone held upright, or a narrow window. */
    Phone(380, 690),
    /** A phone on its side. */
    Strip(780, 350);

    /** Small enough to hold in one hand: fewer words, smaller type, lists instead of whole panels. */
    val pocket get() = this == Phone || this == Strip
    val smallest: TextUnit get() = if (pocket) 11.sp else 14.sp

    fun scale(w: Float, h: Float): Float {
        val fit = minOf(w / width, h / height)
        return if (fit < 1f) fit.coerceAtLeast(.6f) else maxOf(1f, fit / 1.25f)
    }

    companion object {
        fun of(w: Float, h: Float) = when {
            w >= h * 1.1f -> if (h < 500f) Strip else Wide
            w < 560f -> Phone
            else -> Tall
        }
    }
}

internal val LocalForm = staticCompositionLocalOf { Form.Wide }

@Composable
internal fun Formed(content: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = maxWidth.value
    val h = maxHeight.value
    val form = Form.of(w, h)
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalForm provides form,
        LocalDensity provides Density(density.density * form.scale(w, h), density.fontScale),
        content = content,
    )
}
