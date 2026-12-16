package app.prj007.player

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Gravity
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import app.prj007.data.SubStyle
import kotlin.math.cos
import kotlin.math.sin

/**
 * The picture formats of the video player (names kept from libVLC's, so the formats kept per video still match).
 * Fit and 1:1: the video's own shape as large as the area allows; 16:9, 4:3 …: that shape; Fill: the whole area
 * (stretched); Crop: the whole area covered, the picture cut at two edges.
 */
enum class ScaleType {
    SURFACE_BEST_FIT, SURFACE_FIT_SCREEN, SURFACE_FILL, SURFACE_16_9, SURFACE_4_3, SURFACE_ORIGINAL,
    SURFACE_16_10, SURFACE_221_1, SURFACE_235_1, SURFACE_239_1, SURFACE_5_4;
}

/**
 * engine007's video view (2026-12-10, replaces libVLC's VLCVideoLayout): the picture on a SurfaceView (lightest on
 * the battery), or on a TextureView when it has to be turned (Rotate) or coloured (hue / saturation / bright areas —
 * a colour matrix on the view, live while dragging, for any decoder); the subtitles drawn over it by [SubtitleView]
 * in the chosen style. The view sizes the picture itself for the chosen format.
 */
class VideoView007(ctx: Context) : FrameLayout(ctx) {
    val surface = SurfaceView(ctx)
    val texture = TextureView(ctx)
    val subs = SubtitleView(ctx)
    var textureMode = false
        private set
    private var vw = 0
    private var vh = 0
    private var par = 1f
    var scale = ScaleType.SURFACE_BEST_FIT
        set(v) { field = v; fit() }

    init {
        setBackgroundColor(0xFF000000.toInt())
        clipChildren = true
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        addView(texture, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        addView(subs, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        texture.visibility = View.GONE
    }

    /** The view the picture goes to now. */
    val active: View get() = if (textureMode) texture else surface

    /** TextureView (turnable, colourable) or SurfaceView; only the one in use is shown. */
    fun useTexture(on: Boolean) {
        if (on == textureMode) return
        textureMode = on
        surface.visibility = if (on) View.GONE else View.VISIBLE
        texture.visibility = if (on) View.VISIBLE else View.GONE
        fit()
    }

    /** The picture's size (pixels) and pixel shape. */
    fun setVideoSize(w: Int, h: Int, pixelRatio: Float) {
        vw = w; vh = h; par = if (pixelRatio > 0f) pixelRatio else 1f
        fit()
    }

    /** Colour of the picture (TextureView only): hue in degrees, saturation 0…2, contrast, brightness, gamma ≈ 1. */
    fun setColour(on: Boolean, hue: Float, sat: Float, contrast: Float, brightness: Float, gamma: Float) {
        if (!on) { texture.setLayerPaint(null); return }
        val m = ColorMatrix()
        m.setSaturation(sat.coerceIn(0f, 3f))
        if (kotlin.math.abs(hue) > 0.05f) m.postConcat(hueMatrix(hue))
        // Contrast round mid-grey, brightness as an offset; gamma (no matrix form) approximated by a lift of the darks.
        val c = contrast.coerceIn(0.2f, 3f)
        val lift = (gamma - 1f) * 40f
        val off = (1f - c) * 128f + (brightness - 1f) * 255f + lift
        m.postConcat(ColorMatrix(floatArrayOf(c, 0f, 0f, 0f, off, 0f, c, 0f, 0f, off, 0f, 0f, c, 0f, off, 0f, 0f, 0f, 1f, 0f)))
        texture.setLayerPaint(Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
    }

    private fun hueMatrix(deg: Float): ColorMatrix {
        val a = Math.toRadians(deg.toDouble()); val cs = cos(a).toFloat(); val sn = sin(a).toFloat()
        val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
        return ColorMatrix(floatArrayOf(
            lr + cs * (1 - lr) + sn * (-lr), lg + cs * (-lg) + sn * (-lg), lb + cs * (-lb) + sn * (1 - lb), 0f, 0f,
            lr + cs * (-lr) + sn * 0.143f, lg + cs * (1 - lg) + sn * 0.140f, lb + cs * (-lb) + sn * (-0.283f), 0f, 0f,
            lr + cs * (-lr) + sn * (-(1 - lr)), lg + cs * (-lg) + sn * lg, lb + cs * (1 - lb) + sn * lb, 0f, 0f,
            0f, 0f, 0f, 1f, 0f))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { fit() }
    }

    /** Size the picture should have in a [w] × [h] view for the chosen format; null when the video's size isn't known. */
    fun wanted(w: Int, h: Int): Pair<Int, Int>? {
        if (w <= 0 || h <= 0 || vw <= 0 || vh <= 0) return null
        val a = vw.toDouble() * par / vh
        fun fit(ar: Double) = if (w.toDouble() / h > ar) Pair((h * ar).toInt(), h) else Pair(w, (w / ar).toInt())
        return when (scale) {
            ScaleType.SURFACE_FILL -> Pair(w, h)
            ScaleType.SURFACE_FIT_SCREEN -> if (w.toDouble() / h > a) Pair(w, (w / a).toInt()) else Pair((h * a).toInt(), h)
            ScaleType.SURFACE_16_9 -> fit(16.0 / 9)
            ScaleType.SURFACE_4_3 -> fit(4.0 / 3)
            ScaleType.SURFACE_16_10 -> fit(16.0 / 10)
            ScaleType.SURFACE_221_1 -> fit(2.21)
            ScaleType.SURFACE_235_1 -> fit(2.35)
            ScaleType.SURFACE_239_1 -> fit(2.39)
            ScaleType.SURFACE_5_4 -> fit(5.0 / 4)
            else -> fit(a)
        }
    }

    private fun fit() {
        val want = wanted(width, height)
        val v = active
        val lp = v.layoutParams as LayoutParams
        val nw = want?.first ?: LayoutParams.MATCH_PARENT
        val nh = want?.second ?: LayoutParams.MATCH_PARENT
        if (lp.width != nw || lp.height != nh || lp.gravity != Gravity.CENTER) {
            lp.width = nw; lp.height = nh; lp.gravity = Gravity.CENTER
            v.layoutParams = lp
        }
        subs.pictureHeight = want?.second?.coerceAtMost(height) ?: height
    }
}

/**
 * Subtitles drawn over the picture in the style chosen in Settings → Video → Subtitles (font, size, bold, colour,
 * border, shadow, box, height on the picture). Text only (SRT, VTT, SSA / ASS text, MicroDVD; text tracks inside the
 * video) — picture subtitles (DVD / Blu-ray) are not shown (decided 2026-12-10 20:57).
 */
class SubtitleView(ctx: Context) : View(ctx) {
    private var lines: String = ""
    var style: SubStyle = SubStyle()
        set(v) { field = v; invalidate() }
    /** Height of the picture inside the view (the text size follows it). */
    var pictureHeight = 0
        set(v) { if (field != v) { field = v; invalidate() } }
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val box = Paint().apply { color = 0x99000000.toInt() }
    /**
     * Room kept free at the bottom while the position bar (and its buttons) is shown over the picture (2026-12-16 19:49,
     * request 329: the subtitles were drawn under the bar): the lines are lifted above it, and go back down when it hides.
     */
    var liftPx = 0
        set(v) { if (field != v) { field = v; invalidate() } }

    fun show(text: String) {
        val t = text.trim()
        if (t == lines) return
        lines = t
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (lines.isEmpty() || width <= 0 || height <= 0) return
        val st = style
        val ph = (if (pictureHeight > 0) pictureHeight else height).toFloat()
        // Base size: 1/18 of the picture's height at 100 %.
        tp.textSize = (ph / 18f * st.sizePct / 100f).coerceIn(10f, 400f)
        tp.typeface = Typeface.create(st.font.ifBlank { "sans-serif" }, if (st.bold) Typeface.BOLD else Typeface.NORMAL)
        val w = (width * 0.92f).toInt().coerceAtLeast(10)
        val layoutText = StaticLayout.Builder.obtain(lines, 0, lines.length, tp, w).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val h = layoutText.height
        val step = st.posStep.coerceIn(1, 10)
        val bottomGap = maxOf(height * (0.04f + (step - 1) * 0.09f), liftPx.toFloat())
        val top = (height - bottomGap - h).coerceAtLeast(0f)
        val left = (width - w) / 2f
        canvas.save()
        canvas.translate(left, top)
        if (st.box) {
            for (i in 0 until layoutText.lineCount) {
                val l = layoutText.getLineLeft(i); val r = layoutText.getLineRight(i)
                canvas.drawRect(l - tp.textSize * 0.25f, layoutText.getLineTop(i).toFloat(), r + tp.textSize * 0.25f, layoutText.getLineBottom(i).toFloat(), box)
            }
        }
        // Shadow, then the border, then the letters.
        if (st.shadowWidth > 0) {
            val d = tp.textSize * 0.03f * st.shadowWidth
            val a = Math.toRadians(st.shadowAngle.toDouble())
            canvas.save()
            canvas.translate((cos(a) * d).toFloat(), (-sin(a) * d).toFloat())
            tp.style = Paint.Style.FILL_AND_STROKE; tp.strokeWidth = tp.textSize * 0.012f * st.outlineWidth
            tp.color = (0xFF000000.toInt() and (((100 - st.shadowTransp.coerceIn(0, 100)) * 255 / 100) shl 24)) or (st.shadowColor and 0xFFFFFF)
            layoutText.draw(canvas)
            canvas.restore()
        }
        if (st.outlineWidth > 0) {
            tp.style = Paint.Style.STROKE; tp.strokeJoin = Paint.Join.ROUND
            tp.strokeWidth = tp.textSize * 0.024f * st.outlineWidth
            tp.color = 0xFF000000.toInt() or (st.outlineColor and 0xFFFFFF)
            layoutText.draw(canvas)
        }
        tp.style = Paint.Style.FILL
        tp.color = 0xFF000000.toInt() or (st.color and 0xFFFFFF)
        layoutText.draw(canvas)
        canvas.restore()
    }
}
