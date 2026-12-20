package app.controldeck.style

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import app.controldeck.platform.locked
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class Surface { Backdrop, Instrument, Header, Panel, Key, LitKey }

/** Placement runs even under a completely transparent layer. Wait for the real measured
 * prints (including subcompositions), without estimating panel sizes or drawing placeholders. */
internal class SurfaceBatch {
    val placed = CompletableDeferred<Unit>()
    private val pending = MutableStateFlow(0)
    fun started() { pending.update { it + 1 } }
    fun finished() { pending.update { it - 1 } }
    suspend fun awaitReady() {
        placed.await()
        pending.first { it == 0 }
    }
}

internal val LocalSurfaceBatch = staticCompositionLocalOf<SurfaceBatch?> { null }

private data class Print(
    val style: DeckStyle, val surface: Surface, val faces: Int,
    val size: Size, val density: Float, val direction: LayoutDirection,
) {
    fun render(): ImageBitmap {
        val bitmap = ImageBitmap(size.width.toInt(), size.height.toInt())
        CanvasDrawScope().draw(Density(density), direction, Canvas(bitmap), size) {
            when (surface) {
                Surface.Backdrop -> paintBackdrop(style)
                Surface.Instrument -> paintInstrument(style, faces)
                else -> paintFinish(style, surface)
            }
        }
        bitmap.prepareToDraw()
        return bitmap
    }
}

// One worker also coalesces the identical caps of a keyboard. Keep both flight and
// route sizes warm. Visible draw nodes retain their own reference across LRU eviction.
private val painter = Dispatchers.Default.limitedParallelism(1)
private val prints = PrintCache(40 * 1024 * 1024)

private class PrintCache(private val limit: Int) {
    private val prints = LinkedHashMap<Print, ImageBitmap>()
    private var bytes = 0

    fun get(key: Print): ImageBitmap? = locked(this) {
        // The least recently used print stays in front.
        prints.remove(key)?.also { prints[key] = it }
    }

    fun put(key: Print, value: ImageBitmap) = locked(this) {
        prints.remove(key)?.let { bytes -= it.bytes }
        prints[key] = value
        bytes += value.bytes
        val oldest = prints.keys.iterator()
        while (bytes > limit && prints.size > 1) {
            val next = oldest.next()
            bytes -= prints.getValue(next).bytes
            oldest.remove()
        }
    }

    private val ImageBitmap.bytes get() = width * height * 4
}

private fun Print.cached() = prints.get(this) ?: render().also { prints.put(this, it) }

internal fun Modifier.surface(style: DeckStyle, surface: Surface, faces: Int = 0): Modifier =
    then(SurfaceElement(style, surface, faces))

private data class SurfaceElement(val style: DeckStyle, val surface: Surface, val faces: Int) :
    ModifierNodeElement<SurfaceNode>() {
    override fun create() = SurfaceNode(this)
    override fun update(node: SurfaceNode) { node.spec = this }
}

private class SurfaceNode(var spec: SurfaceElement) : Modifier.Node(), DrawModifierNode,
    LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var requested: Print? = null
    private var image: ImageBitmap? = null
    private var pending: Job? = null

    override fun onDetach() {
        pending?.cancel()
        requested = null
        image = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        request(coordinates.size.toSize(), requireDensity().density, requireLayoutDirection())
    }

    private fun request(size: Size, density: Float, layoutDirection: LayoutDirection) {
        if (size.isEmpty()) return
        val (style, surface, faces) = spec
        val last = requested
        if (last == null || last.size != size || last.style !== style || last.surface != surface ||
            last.faces != faces || last.density != density || last.direction != layoutDirection) {
            pending?.cancel()
            val key = Print(style, surface, faces, size, density, layoutDirection)
            requested = key
            image = prints.get(key)
            // A press can happen as soon as a cap comes into view. Prepare both states.
            val alternate = when (surface) {
                Surface.Key -> key.copy(surface = Surface.LitKey)
                Surface.LitKey -> key.copy(surface = Surface.Key)
                else -> null
            }
            if (image == null || (alternate != null && prints.get(alternate) == null)) {
                val batch = currentValueOf(LocalSurfaceBatch)
                batch?.started()
                pending = coroutineScope.launch {
                    val result = withContext(painter) {
                        alternate?.cached()
                        key.cached()
                    }
                    if (isAttached && requested == key) {
                        image = result
                        invalidateDraw()
                    }
                }.also { job -> job.invokeOnCompletion { batch?.finished() } }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        if (size.isEmpty()) return
        request(size, density, layoutDirection)
        val (style, surface) = spec
        val ready = image
        if (ready != null) drawImage(ready)
        else when (surface) {
            Surface.Backdrop -> drawRect(style.colors.ground)
            // Keep the live figures on a calm backing while the new bezel is being machined.
            Surface.Instrument -> drawRect(style.colors.ground)
            Surface.LitKey -> drawRect(style.colors.accent)
            else -> drawRect(style.colors.panel)
        }
        drawContent()
    }
}
