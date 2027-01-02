package im.voai.twinkeys

import android.content.Context
import android.graphics.Color as AColor
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.kyant.backdrop.highlight.HighlightStyle
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/** What Compose needs to run inside a keyboard, which is not an activity. */
class ImeOwner : SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry
    init { saved.performRestore(null as Bundle?); registry.currentState = Lifecycle.State.RESUMED }
    fun attach(v: View) { v.setViewTreeLifecycleOwner(this); v.setViewTreeSavedStateRegistryOwner(this) }
    fun close() { registry.currentState = Lifecycle.State.DESTROYED }
}

/** Tells when a phone is too slow: two times in a row, more than a third of sixty pictures took longer than 28 ms. */
class Pace {
    private var all = 0; private var late = 0; private var bad = 0
    fun clear() { all = 0; late = 0; bad = 0 }
    fun slow(nanos: Long): Boolean {
        all++; if (nanos > 28_000_000) late++
        if (all < 60) return false
        bad = if (late > 20) bad + 1 else 0; all = 0; late = 0
        return bad >= 2
    }
}

/** Android's own blur of the app behind the keyboard. Many phones have it, some makers turn it off. */
class BehindBlur(private val window: Window, private val top: () -> Int, private val report: (Boolean) -> Unit) {
    private val d = window.context.resources.displayMetrics.density
    private fun clear() = GradientDrawable().apply { setColor(AColor.TRANSPARENT); cornerRadius = 27 * d }
    private var shape = clear()
    private val manager = window.context.getSystemService(WindowManager::class.java)
    var on = false; set(v) { if (field != v) { field = v; window.setBackgroundBlurRadius(if (v) (24 * d).toInt() else 0); watch() } }
    /** Called once when this phone cannot keep up with the blur. Null: nobody wants to know. */
    var tooSlow: (() -> Unit)? = null; set(v) { field = v; watch() }
    private val pace = Pace(); private var watching = false
    private val frames = Window.OnFrameMetricsAvailableListener { _, f, _ ->
        if (live && f.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 0L && pace.slow(f.getMetric(FrameMetrics.TOTAL_DURATION))) tooSlow?.let { tooSlow = null; it() }
    }
    private var live = false
    private fun watch() {
        val want = on && tooSlow != null; if (want == watching) return
        watching = want; pace.clear()
        if (want) window.addOnFrameMetricsAvailableListener(frames, Handler(Looper.getMainLooper())) else window.removeOnFrameMetricsAvailableListener(frames)
    }

    init {
        window.setBackgroundDrawable(shape)
        // Android turns the blur on a moment after it is asked for, and off to save power, so look before every frame.
        window.decorView.viewTreeObserver.addOnPreDrawListener { check(); true }
    }
    /** Android puts its blur and our background into one drawable. That one is not in decorView.background, but our part knows it. */
    internal fun layers() = shape.callback as? LayerDrawable
    internal fun check() {
        // When the blur starts, Android cuts our part's link to the combined drawable. A new part keeps it.
        if (on && shape.callback == null) { shape = clear(); window.setBackgroundDrawable(shape) }
        val l = layers()
        if (l != null && l.numberOfLayers == 2 && l.getLayerInsetTop(0) != top()) {
            // The window also holds the see-through part above the keyboard. Keep the blur out of that, and its lower corners off screen.
            l.setLayerInsetTop(0, top()); l.setLayerInsetBottom(0, -(27 * d).toInt())
            val b = android.graphics.Rect(l.bounds); l.setBounds(0, 0, 0, 0); l.bounds = b; l.invalidateSelf()
        }
        live = on && l != null && manager.isCrossWindowBlurEnabled; report(live)
    }
}

/** Draws the keyboard in liquid glass, with the Backdrop library. */
@RequiresApi(33)
class Glass(context: Context, private val board: BoardView) {
    private var frame by mutableIntStateOf(0)
    private var on by mutableStateOf(true)
    /** The app behind shines through, so the panel must not be solid. */
    var live by mutableStateOf(false)

    val view = ComposeView(context).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { if (on) Keyboard() }
    }
    init { board.changed = { frame++ }; board.glass = true }
    fun show(glass: Boolean) { on = glass; board.glass = glass }

    @Composable
    private fun Keyboard() {
        frame // Look again whenever the keyboard changes. Keys that stay the same are skipped.
        val b = board.board; val m = b.m; val look = board.look
        val behind = rememberLayerBackdrop()
        val whole = rememberLayerBackdrop()
        val r = if (m.compact) 19.dp else 27.dp
        val panel = RoundedCornerShape(topStart = r, topEnd = r)
        val top = board.headPt; val total = board.heightPt; val dark = look.dark
        val beside = Modifier.fillMaxSize().padding(start = board.besideLeft.dp, end = board.besideRight.dp)
        Box(Modifier.fillMaxWidth().height(total.dp)) {
            Box(Modifier.fillMaxSize().layerBackdrop(whole)) {
                // What the glass keys bend and blur.
                Canvas(Modifier.offset(y = top.dp).fillMaxWidth().height((total - top).dp).clip(panel).layerBackdrop(behind)) { background(look, live) }
                // Reaches below the screen, so the bright edge shows only on top and, thinly, at the sides.
                Box(Modifier.offset(y = top.dp).fillMaxWidth().height((total - top).dp).wrapContentSize(Alignment.TopCenter, unbounded = true).requiredSize((board.fullPt + board.besideLeft + board.besideRight + 1.4f).dp, (total - top + 30).dp).drawBackdrop(
                    backdrop = behind, shape = { panel },
                    effects = {},
                    highlight = { Highlight(width = .8.dp, alpha = if (dark) .22f else .75f, style = HighlightStyle.Plain) }, shadow = { Shadow(radius = 10.dp, color = Color.Black.copy(alpha = .09f)) },
                    onDrawSurface = { drawRect(tone(look, live).copy(alpha = if (live) .38f else .84f)) }
                ))
                Box(beside) {
                // The panel behind the keys has one color, so there is nothing for them to bend or blur. Plain shapes look the
                // same, and spare the phone some thirty glass effects for every key press.
                if (board.keysShown) Canvas(Modifier.fillMaxSize()) {
                    frame; val under = tone(look, live).copy(alpha = if (live) .25f else .70f)
                    for (k in board.board.keys) if (!k.strip && (!board.bare(k) || board.held(k))) {
                        val held = board.held(k); val at = Offset((board.leftPt + k.x).dp.toPx(), (board.lift + k.y).dp.toPx()); val size = Size(k.w.dp.toPx(), k.h.dp.toPx())
                        val round = CornerRadius(minOf(board.radius(k), k.h / 2, k.w / 2).dp.toPx())
                        drawRoundRect(under, at, size, round); drawRoundRect(cap(k, held, look), at, size, round)
                    }
                }
                val fix = board.fixSlot
                if (fix >= 0) { val w = board.slotW; Cap(behind, board.leftPt + fix * w + 3, board.lift + m.bar / 2 - 18, w - 6, 36f, 18f, if (dark) Color.White.copy(alpha = .16f) else Color.White.copy(alpha = .9f), dark, false) }
                Canvas(Modifier.fillMaxSize()) { frame; drawIntoCanvas { board.drawBase(it.nativeCanvas) } }
                }
            }
            val tint = Color(look.float)
            Box(beside) {
            Canvas(Modifier.fillMaxSize()) { frame; drawIntoCanvas { board.drawOver(it.nativeCanvas, 0) } }
            board.popupBox()?.let { Pop(.9f, it.centerX(), it.bottom) { Lens(whole, it, tint.copy(alpha = .90f), 14f); Over(1) } }
            board.menuBox()?.let { Pop(.5f, 42f, it.bottom) { Lens(whole, it, tint.copy(alpha = .84f), 20f); Over(2) } }
            }
        }
    }

    /** Grows out of the key it belongs to with a small spring, like on iOS. [x] and [y] are that place. */
    @Composable private fun Pop(from: Float, x: Float, y: Float, content: @Composable () -> Unit) {
        val p = remember { Animatable(0f) }
        LaunchedEffect(Unit) { p.animateTo(1f, spring(dampingRatio = .78f, stiffness = 650f)) }
        Box(Modifier.fillMaxSize().graphicsLayer {
            val s = from + (1 - from) * p.value; scaleX = s; scaleY = s; alpha = (p.value * 2.5f).coerceIn(0f, 1f)
            transformOrigin = TransformOrigin(x / board.fullPt, (y + board.lift) / board.heightPt)
        }) { content() }
    }

    @Composable private fun Over(what: Int) = Canvas(Modifier.fillMaxSize()) { frame; drawIntoCanvas { board.drawOver(it.nativeCanvas, what) } }

    @Composable
    private fun Lens(back: Backdrop, r: android.graphics.RectF, tint: Color, soft: Float) = Box(
        Modifier.offset(r.left.dp, (r.top + board.lift).dp).size(r.width().dp, r.height().dp).drawBackdrop(back, { RoundedCornerShape(24.dp) },
            { vibrancy(); blur(soft.dp.toPx()); lens(16.dp.toPx(), 32.dp.toPx(), depthEffect = true) },
            highlight = { Highlight(width = .8.dp, alpha = if (board.look.dark) .35f else .9f, style = HighlightStyle.Plain) }, shadow = { Shadow(20.dp, DpOffset(0.dp, 4.dp), Color.Black.copy(alpha = .20f)) }, onDrawSurface = { drawRect(tint) })
    )

    private fun cap(k: Key, held: Boolean, look: Look) = when {
        board.strong(k) -> Color(look.blue).copy(alpha = if (held) .65f else .92f)
        board.side(k) -> if (look.dark) Color.White.copy(alpha = if (held) .18f else .105f) else Color(if (held) look.key else look.side).copy(alpha = .9f)
        held -> Color.White.copy(alpha = if (look.dark) .06f else .34f)
        else -> Color.White.copy(alpha = if (look.dark) .16f else .96f)
    }
    private fun tone(look: Look, live: Boolean) = Color(look.tone(live))

    private fun DrawScope.background(look: Look, live: Boolean) {
        val base = tone(look, live)
        // Without blur, what is behind only tints the panel, so its text cannot get in the way of ours.
        drawRect(base.copy(alpha = if (live) .25f else .70f))
    }
}

@Composable
private fun Cap(back: Backdrop, x: Float, y: Float, w: Float, h: Float, r: Float, color: Color, dark: Boolean, edge: Boolean) = Box(
    Modifier.offset(x.dp, y.dp).size(w.dp, h.dp).drawBackdrop(back, { RoundedCornerShape(r.dp) },
        { vibrancy(); lens(5.dp.toPx(), 12.dp.toPx()) },
        highlight = if (!edge) null else ({ Highlight(width = .5.dp, alpha = if (dark) .16f else .35f, style = HighlightStyle.Plain) }), shadow = null, onDrawSurface = { drawRect(color) })
)
