package app.prj007.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import app.prj007.data.DeviceEq
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Equaliser bands (requests 262, 269): N bands in equal musical steps whose centres go from 20 Hz (the first) to 20 kHz
 * (the last), at any count — w = log2(1000) / (N − 1) octaves between centres; band i centred on 20·2^(i·w), spanning half
 * a step each side; its filter a peaking filter one step wide. (Until 2026-12-12 the bands split 20 Hz – 20 kHz and were
 * named by their middles, so with few bands the last one sat at 14–17 kHz.)
 */
object EqBands {
    const val LO = 20f
    const val HI = 20000f
    private val OCTAVES = (Math.log(1000.0) / Math.log(2.0)).toFloat()

    fun width(n: Int): Float = OCTAVES / (n.coerceIn(2, 64) - 1)
    fun centre(i: Int, n: Int): Float = LO * 2f.pow(i * width(n))
    fun lowEdge(i: Int, n: Int): Float = LO * 2f.pow((i - 0.5f) * width(n))
    fun highEdge(i: Int, n: Int): Float = LO * 2f.pow((i + 0.5f) * width(n))
    /** Q of a band one band wide (bandwidth in octaves → Q). */
    fun q(n: Int): Float = qOfWidth(width(n))
    fun qOfWidth(oct: Float): Float { val k = 2f.pow(oct.coerceAtLeast(0.01f)); return sqrt(k) / (k - 1f) }
    /** Bandwidth in octaves of a peaking filter of quality [q] (the inverse of [qOfWidth]). */
    fun widthOfQ(q: Float): Float { val x = 1.0 / (2.0 * q); return (2.0 * ln(x + sqrt(x * x + 1.0)) / ln(2.0)).toFloat() }

    // ---- one profile's bands, even or placed by hand (requests 285, 286) ----

    /** Band [i]'s centre, Hz. */
    fun centre(eq: DeviceEq, i: Int): Float = if (eq.freqs.size == eq.bands) eq.freqs[i] else centre(i, eq.bands)
    fun centres(eq: DeviceEq): FloatArray = FloatArray(eq.bands) { centre(eq, it) }
    private fun oct(a: Float, b: Float): Float = (ln(b / a) / ln(2f)).coerceAtLeast(0.001f)
    /** The calculated Q: the width at which band [i] meets its neighbours evenly (the even spread's Q when evenly spread). */
    fun qCalc(eq: DeviceEq, i: Int): Float {
        val n = eq.bands
        if (eq.freqs.size != n) return q(n)
        val lo = if (i > 0) oct(eq.freqs[i - 1], eq.freqs[i]) else null
        val hi = if (i < n - 1) oct(eq.freqs[i], eq.freqs[i + 1]) else null
        val w = when { lo != null && hi != null -> (lo + hi) / 2f; lo != null -> lo; hi != null -> hi; else -> width(n) }
        return qOfWidth(w).coerceIn(DeviceEq.MIN_Q, DeviceEq.MAX_Q)
    }
    /** Band [i]'s Q as used: typed, or calculated. */
    fun q(eq: DeviceEq, i: Int): Float = eq.qSet(i).takeIf { it > 0f } ?: qCalc(eq, i)
    fun qs(eq: DeviceEq): FloatArray = FloatArray(eq.bands) { q(eq, it) }
    /** Band [i]'s edges, Hz: its width (from its Q) around its centre — the calibration's band noise. */
    fun lowEdge(eq: DeviceEq, i: Int): Float = centre(eq, i) / 2f.pow(widthOfQ(q(eq, i)) / 2f)
    fun highEdge(eq: DeviceEq, i: Int): Float = centre(eq, i) * 2f.pow(widthOfQ(q(eq, i)) / 2f)

    /** "1234 Hz", "12.35 kHz": a centre placed by hand, to the hertz. */
    fun exact(hz: Float): String = if (hz < 10_000f) "${Math.round(hz)} Hz"
        else String.format(java.util.Locale.US, "%.2f kHz", Math.round(hz) / 1000f).replace(Regex("\\.?0+ kHz$"), " kHz")
    /** Band [i]'s name: rounded when evenly spread, to the hertz when placed by hand. */
    fun name(eq: DeviceEq, i: Int): String = if (eq.freqs.size == eq.bands) exact(centre(eq, i)) else label(centre(eq, i))

    /** Every band at its own centre: the even spread written out (before a band is moved, added or deleted). */
    private fun placed(eq: DeviceEq): DeviceEq = if (eq.freqs.size == eq.bands) eq
        else eq.copy(freqs = List(eq.bands) { Math.round(centre(it, eq.bands)).toFloat() })
    private data class B(val f: Float, val g: Float, val b: Float, val q: Float)
    private fun list(eq: DeviceEq): MutableList<B> { val e = placed(eq); return MutableList(e.bands) { B(e.freqs[it], e.gain(it), e.balance(it), e.qSet(it)) } }
    private fun DeviceEq.from(l: List<B>): DeviceEq { val s = l.sortedBy { it.f }
        return copy(bands = s.size, freqs = s.map { it.f }, gains = s.map { it.g }, bal = s.map { it.b }, qs = if (s.any { it.q > 0f }) s.map { it.q } else emptyList()) }
    /** Another band already on [hz] (to the hertz), [skip] apart. */
    fun taken(eq: DeviceEq, hz: Float, skip: Int = -1): Boolean = (0 until eq.bands).any { it != skip && Math.round(centre(eq, it)) == Math.round(hz) }

    /** Band [i] moved to [hz] (its level, Q and balance go with it); null when another band is on that frequency. */
    fun moveBand(eq: DeviceEq, i: Int, hz: Float): DeviceEq? {
        val f = Math.round(hz.coerceIn(LO, HI)).toFloat()
        if (taken(eq, f, i)) return null
        val l = list(eq); l[i] = l[i].copy(f = f); return eq.from(l)
    }
    /** A new band at [hz]: 0 dB, centred, calculated Q; null when the frequency is taken or there are 60 bands. */
    fun addBand(eq: DeviceEq, hz: Float): DeviceEq? {
        val f = Math.round(hz.coerceIn(LO, HI)).toFloat()
        if (eq.bands >= DeviceEq.MAX_BANDS || taken(eq, f)) return null
        val l = list(eq); l += B(f, 0f, 0f, 0f); return eq.from(l)
    }
    /** Band [i] taken away (3 bands at least stay). */
    fun deleteBand(eq: DeviceEq, i: Int): DeviceEq? {
        if (eq.bands <= DeviceEq.MIN_BANDS || i !in 0 until eq.bands) return null
        val l = list(eq); l.removeAt(i); return eq.from(l)
    }
    /** Band [i]'s Q: [q] typed (MIN_Q … MAX_Q), or 0 = back to calculated. */
    fun setQ(eq: DeviceEq, i: Int, q: Float): DeviceEq {
        val v = if (q <= 0f) 0f else (Math.round(q * 100f) / 100f).coerceIn(DeviceEq.MIN_Q, DeviceEq.MAX_Q)
        val l = List(eq.bands) { if (it == i) v else eq.qSet(it) }
        return eq.copy(qs = if (l.any { it > 0f }) l else emptyList())
    }

    /**
     * [n] bands (request 286, the Bands slider): evenly spread bands are spread again (values carried by position, as before);
     * bands placed by hand stay: more bands = new ones in the middle of the widest gaps (20 Hz and 20 kHz count as ends), fewer =
     * the two closest neighbours combined into one between them. A new or combined band takes the level and balance between
     * its neighbours and the calculated Q.
     */
    fun reband(eq: DeviceEq, n0: Int): DeviceEq {
        val n = n0.coerceIn(DeviceEq.MIN_BANDS, DeviceEq.MAX_BANDS)
        if (n == eq.bands) return eq
        if (!eq.custom) return eq.copy(bands = n, gains = resample(List(eq.bands) { eq.gain(it) }, n), bal = resample(List(eq.bands) { eq.balance(it) }, n),
            freqs = emptyList(), qs = emptyList())
        val l = list(eq)
        fun mid(a: Float, b: Float) = Math.round(sqrt(a * b)).toFloat()
        fun r1(v: Float) = Math.round(v * 10f) / 10f
        while (l.size < n) {
            val pts = listOf(LO) + l.map { it.f } + listOf(HI)
            var k = -1; var best = 0f
            for (j in 0 until pts.size - 1) {
                val f = mid(pts[j], pts[j + 1])
                if (Math.round(f) == Math.round(pts[j]) || Math.round(f) == Math.round(pts[j + 1]) || l.any { Math.round(it.f) == Math.round(f) }) continue
                val w = oct(pts[j], pts[j + 1]); if (w > best) { best = w; k = j }
            }
            if (k < 0) break
            val f = mid(pts[k], pts[k + 1])
            val lo = l.getOrNull(k - 1); val hi = l.getOrNull(k)      // neighbours (k = gap index: between band k-1 and band k)
            val g: Float; val b: Float
            if (lo != null && hi != null) { val t = (ln(f / lo.f) / ln(hi.f / lo.f)).coerceIn(0f, 1f); g = lo.g + (hi.g - lo.g) * t; b = lo.b + (hi.b - lo.b) * t }
            else { val o = lo ?: hi!!; g = o.g; b = o.b }
            l.add(k, B(f, r1(g), r1(b), 0f))
        }
        while (l.size > n) {
            var k = 0; var best = Float.MAX_VALUE
            for (j in 0 until l.size - 1) { val w = oct(l[j].f, l[j + 1].f); if (w < best) { best = w; k = j } }
            val a = l[k]; val c = l[k + 1]
            l[k] = B(mid(a.f, c.f), r1((a.g + c.g) / 2f), r1((a.b + c.b) / 2f), 0f); l.removeAt(k + 1)
        }
        return eq.from(l)
    }

    /** "63 Hz", "1.3 kHz", "16 kHz". */
    fun label(hz: Float): String = when {
        hz >= 10_000f -> "${Math.round(hz / 1000f)} kHz"
        hz >= 1_000f -> String.format(java.util.Locale.US, "%.1f kHz", hz / 1000f).replace(".0 kHz", " kHz")
        hz >= 100f -> "${Math.round(hz / 10f) * 10} Hz"
        else -> "${Math.round(hz)} Hz"
    }
    /** Short label for the band buttons: "63", "630", "1.3k", "16k". */
    fun short(hz: Float): String = when {
        hz >= 10_000f -> "${Math.round(hz / 1000f)}k"
        hz >= 1_000f -> String.format(java.util.Locale.US, "%.1fk", hz / 1000f).replace(".0k", "k")
        hz >= 100f -> "${Math.round(hz / 10f) * 10}"
        else -> "${Math.round(hz)}"
    }

    /** Peaking filter coefficients b0, b1, b2, a1, a2 (a0 = 1), the same as the sound processing uses. */
    fun peaking(out: FloatArray, f0: Float, q: Float, db: Float, sr: Int) {
        var f = f0; if (f > sr * 0.45f) f = sr * 0.45f
        val a = 10f.pow(db / 40f); val w0 = 2f * PI.toFloat() * f / sr; val cw = cos(w0); val al = sin(w0) / (2f * q)
        val a0 = 1f + al / a
        out[0] = (1f + al * a) / a0; out[1] = -2f * cw / a0; out[2] = (1f - al * a) / a0; out[3] = -2f * cw / a0; out[4] = (1f - al / a) / a0
    }

    /** The whole curve at [hz], dB: every band's filter together, for [gains] (dB per band) at centres [f] with widths [q], at 48 kHz. */
    fun response(hz: Float, gains: FloatArray, f: FloatArray, q: FloatArray, sr: Int = 48000): Float {
        val n = gains.size; if (n == 0) return 0f
        val c = FloatArray(5)
        val w = 2.0 * PI * hz.coerceAtMost(sr * 0.49f) / sr
        val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
        var db = 0.0
        for (i in 0 until n) {
            if (abs(gains[i]) < 0.001f) continue
            peaking(c, f[i], q[i], gains[i], sr)
            val nr = c[0] + c[1] * c1 + c[2] * c2; val ni = -(c[1] * s1 + c[2] * s2)
            val dr = 1.0 + c[3] * c1 + c[4] * c2; val di = -(c[3] * s1 + c[4] * s2)
            db += 10.0 * log10(((nr * nr + ni * ni) / (dr * dr + di * di)).coerceAtLeast(1e-12))
        }
        return db.toFloat()
    }

    /** Highest point of the curve over 20 Hz – 20 kHz, dB. */
    fun peak(gains: FloatArray, fs: FloatArray, qs: FloatArray): Float {
        var m = -99f
        for (k in 0..240) { val f = LO * 1000f.pow(k / 240f); val r = response(f, gains, fs, qs); if (r > m) m = r }
        return m
    }

    /** Band values moved to another band count: each new band takes the value at its centre (between old centres, 0.1 dB steps). */
    fun resample(v: List<Float>, to: Int): List<Float> {
        val from = v.size
        if (from == to || from == 0) return if (from == 0) List(to) { 0f } else v
        if (from == 1) return List(to) { v[0] }
        return List(to) { i ->
            val pos = i * (from - 1f) / (to - 1f).coerceAtLeast(1f)    // position on the old bands (first and last centres shared)
            val a = pos.toInt().coerceIn(0, from - 1); val b = (a + 1).coerceAtMost(from - 1)
            val t = (pos - a).coerceIn(0f, 1f)
            Math.round((v[a] + (v[b] - v[a]) * t) * 10f) / 10f
        }
    }
}

/** What the sound processing applies now: the output device's equaliser, per side (set by PlayerController.applySoundChain). */
object UserEqTarget {
    class Snap(val n: Int, val left: FloatArray, val right: FloatArray, val preDb: Float, val f: FloatArray = FloatArray(0), val q: FloatArray = FloatArray(0))
    @Volatile var snap = Snap(0, FloatArray(0), FloatArray(0), 0f)
        private set
    /** Lowered by this much now to prevent clipping (dB, ≤ 0): for the settings page. */
    @Volatile var headroomDb = 0f
        private set

    /** The playing song's loudest peak as it reaches the equaliser (dB, ≤ ~0), from its ReplayGain peak and the level the
     *  song started at; null = unknown (radio, a song without ReplayGain yet): the full headroom, as before (request 315). */
    @Volatile var songPeakDb: Float? = null
        private set
    /** Set once when a song starts — kept for the whole song, so the level never moves while it plays (315). */
    fun songPeak(db: Float?) { if (db != songPeakDb) { songPeakDb = db; lastSet = false; apply(preview ?: saved) } }

    /** The profile in use on this output, as saved (kept while a preview plays). */
    @Volatile private var saved: DeviceEq? = null
    /** The profile page's curve heard on the song (request 271), until [endPreview]. */
    @Volatile var preview: DeviceEq? = null
        private set

    /** The profile in use on this output ([eq] null = equaliser off); a preview playing stays heard. */
    fun set(eq: DeviceEq?) { saved = eq; apply(preview ?: eq) }
    fun startPreview(eq: DeviceEq) { preview = eq; apply(eq) }
    fun endPreview() { if (preview != null) { preview = null; apply(saved) } }

    /** The last profile worked out (applySoundChain runs on every slider move and volume step: the curve's peak — a few
     *  thousand filter evaluations — is worked out again only when the profile itself changed; 270). */
    @Volatile private var lastEq: DeviceEq? = null
    @Volatile private var lastSet = false

    private fun apply(eq: DeviceEq?) {
        if (lastSet && eq == lastEq) return
        lastEq = eq; lastSet = true
        if (eq == null || (eq.flat && eq.preampDb == 0f)) { snap = Snap(0, FloatArray(0), FloatArray(0), 0f); headroomDb = 0f; return }
        val n = eq.bands
        val l = FloatArray(n) { eq.leftDb(it) }; val r = FloatArray(n) { eq.rightDb(it) }
        val f = EqBands.centres(eq); val q = EqBands.qs(eq)
        // The profile's preamp moves the whole curve; Headroom then lowers what would still go over 0 dB.
        // 2026-12-14 17:39 (request 315, "B for songs"): a song whose peak is known only gives up what its own loudest peak
        // would put over 0 dB — a quiet master keeps (almost) all its level, a hot one gets the full headroom.
        val head = if (eq.noClip) -maxOf(0f, maxOf(EqBands.peak(l, f, q), EqBands.peak(r, f, q)) + eq.preampDb + (songPeakDb ?: 0f)) else 0f
        headroomDb = head
        snap = Snap(n, l, r, eq.preampDb + head, f, q)
    }
}

/**
 * The equaliser stage of one engine007 player (inside AppDsp): up to 24 peaking filters per side. Changes glide (half way
 * each block, like the loudness bands); a new band count waits until the old bands have glided to 0.
 */
class UserEqFilter {
    private val m = DeviceEq.MAX_BANDS
    private val cl = Array(m) { FloatArray(5) }; private val cr = Array(m) { FloatArray(5) }
    private val zl = Array(m) { FloatArray(2) }; private val zr = Array(m) { FloatArray(2) }
    private val curL = FloatArray(m); private val curR = FloatArray(m)
    private val usedL = FloatArray(m) { 99f }; private val usedR = FloatArray(m) { 99f }
    private var n = 0; private var sr = 0; private var preCur = 0f
    /** The bands' centres and widths in use; a new layout (count, a band moved, a Q typed) waits like a new count. */
    private val fNow = FloatArray(m); private val qNow = FloatArray(m)
    /** Level before the filters (linear): the clipping headroom. */
    var pre = 1f
        private set

    fun reset() { for (b in 0 until m) { zl[b].fill(0f); zr[b].fill(0f); usedL[b] = 99f; usedR[b] = 99f } }

    private fun glide(c: Float, t: Float): Float { var v = c + (t - c) * 0.5f; if (abs(t - v) < 0.02f) v = t; return v }

    /** Once per block of samples. */
    fun update(rate: Int) {
        val s = UserEqTarget.snap
        if (rate != sr) { sr = rate; reset() }
        var same = s.n == n && s.f.size >= n && s.q.size >= n
        if (same) for (b in 0 until n) if (s.f[b] != fNow[b] || s.q[b] != qNow[b]) { same = false; break }
        if (!same && (0 until n).all { curL[it] == 0f && curR[it] == 0f }) {
            n = s.n; for (b in 0 until m) { curL[b] = 0f; curR[b] = 0f }; reset()
            for (b in 0 until n) { fNow[b] = s.f.getOrElse(b) { EqBands.centre(b, n) }; qNow[b] = s.q.getOrElse(b) { EqBands.q(n) } }
            same = true
        }
        for (b in 0 until n) {
            curL[b] = glide(curL[b], if (same) s.left[b] else 0f)
            curR[b] = glide(curR[b], if (same) s.right[b] else 0f)
            if (abs(curL[b] - usedL[b]) > 0.001f) { EqBands.peaking(cl[b], fNow[b], qNow[b], curL[b], sr); usedL[b] = curL[b] }
            if (abs(curR[b] - usedR[b]) > 0.001f) { EqBands.peaking(cr[b], fNow[b], qNow[b], curR[b], sr); usedR[b] = curR[b] }
        }
        preCur = glide(preCur, s.preDb)
        pre = if (preCur == 0f) 1f else 10f.pow(preCur / 20f)
    }

    /** Anything acting now (a band, the preamp)? — the limiter only stands by when something can raise a peak (350). */
    fun active(): Boolean = pre != 1f || (0 until n).any { abs(curL[it]) >= 0.001f || abs(curR[it]) >= 0.001f }

    fun run(x0: Float, c: Int): Float {
        var x = x0 * pre
        val g = if (c == 0) curL else curR; val co = if (c == 0) cl else cr; val zs = if (c == 0) zl else zr
        for (b in 0 until n) {
            if (abs(g[b]) < 0.001f) continue
            val q = co[b]; val zz = zs[b]
            val y = q[0] * x + zz[0]
            zz[0] = q[1] * x - q[3] * y + zz[1]
            zz[1] = q[2] * x - q[4] * y
            x = y
        }
        return x
    }
}

/**
 * The calibration's test sound (request 262): white noise, over the whole 20 Hz – 20 kHz for the test volume, or filtered
 * to one band (4th-order high-pass at its low edge, 4th-order low-pass at its high edge), always at the same loudness
 * (RMS) as the test volume, then raised / lowered by the band's level and balance. Played on its own AudioTrack to the
 * output in use. Changing band keeps it sounding: the old and the new filter cross over in ~40 ms. Only while the
 * calibration page is open and playing: no thread, no track otherwise.
 */
object EqNoise {
    private const val SR = 48000
    val playing = MutableStateFlow(false)
    @Volatile private var band = false
    @Volatile private var lo = EqBands.LO
    @Volatile private var hi = EqBands.HI
    @Volatile private var testDb = -30f
    @Volatile private var leftDb = 0f
    @Volatile private var rightDb = 0f
    @Volatile private var gen = 0
    /** Whole-range check (request 263): white noise over 20 Hz – 20 kHz through the curve on the page (per side). */
    @Volatile private var curve: Pair<FloatArray, FloatArray>? = null
    @Volatile private var curveGen = 0
    @Volatile private var run = false
    private var thread: Thread? = null
    private val lock = Object()

    /** What to play: the whole band ([isBand] false) or [low]…[high] Hz, at [test] dB of full scale plus [l] / [r] dB. */
    fun set(test: Float, isBand: Boolean, low: Float, high: Float, l: Float, r: Float) {
        testDb = test; leftDb = l; rightDb = r
        if (isBand != band || low != lo || high != hi) { band = isBand; lo = low; hi = high; gen++ }
    }

    /** Whole range through [l] / [r] (dB per band, at centres [f], widths [q]) plus [pre] dB; null = back to the plain test noise. */
    fun setCurve(l: FloatArray?, r: FloatArray?, pre: Float, f: FloatArray = FloatArray(0), q: FloatArray = FloatArray(0)) {
        val c = curve
        if (l == null || r == null) { if (c != null) { curve = null; curveGen++; gen++ }; return }
        val lp = l.copyOf(); val rp = r.copyOf()
        if (c == null || !c.first.contentEquals(lp) || !c.second.contentEquals(rp) || curvePre != pre || !curveF.contentEquals(f) || !curveQ.contentEquals(q)) {
            curvePre = pre; curveF = f.copyOf(); curveQ = q.copyOf(); curve = lp to rp; curveGen++
            if (c == null) gen++                         // whole range now: the band filter crosses over to the full one
        }
    }
    @Volatile private var curvePre = 0f
    @Volatile private var curveF = FloatArray(0)
    @Volatile private var curveQ = FloatArray(0)

    fun play() {
        synchronized(lock) {
            playing.value = true
            if (thread?.isAlive != true) { run = true; thread = Thread({ loop() }, "eq-noise").also { it.start() } }
            lock.notifyAll()
        }
    }
    fun pause() { synchronized(lock) { playing.value = false; lock.notifyAll() } }
    fun stop() { synchronized(lock) { run = false; playing.value = false; lock.notifyAll() }; thread = null }

    private class Chain(lowHz: Float, highHz: Float, full: Boolean) {
        // Two high-pass and two low-pass sections: 4th-order Butterworth edges.
        val c = Array(4) { FloatArray(5) }; val z = Array(4) { FloatArray(2) }
        var norm = 1f
        init {
            val qs = floatArrayOf(0.5412f, 1.3066f)
            val h = if (full) 20000f else highHz.coerceAtMost(SR * 0.45f)
            val l = if (full) 20f else lowHz.coerceAtLeast(10f)
            for (k in 0..1) { pass(c[k], l, qs[k], true); pass(c[k + 2], h, qs[k], false) }
            // Same loudness for every band: measure what 1.5 s of this noise gives after the filters.
            val rnd = java.util.Random(7); var acc = 0.0; var cnt = 0
            for (i in 0 until SR * 2) {
                val y = step((rnd.nextFloat() * 2f - 1f) * 1.7320508f)
                if (i >= SR / 2) { acc += y * y; cnt++ }
            }
            for (k in 0..3) z[k].fill(0f)
            val rms = sqrt(acc / cnt.coerceAtLeast(1)).toFloat()
            norm = if (rms > 1e-6f) 1f / rms else 1f
        }
        private fun pass(o: FloatArray, f: Float, q: Float, high: Boolean) {
            val w0 = 2f * PI.toFloat() * f / SR; val cw = cos(w0); val al = sin(w0) / (2f * q); val a0 = 1f + al
            if (high) { o[0] = (1f + cw) / 2f / a0; o[1] = -(1f + cw) / a0; o[2] = (1f + cw) / 2f / a0 }
            else { o[0] = (1f - cw) / 2f / a0; o[1] = (1f - cw) / a0; o[2] = (1f - cw) / 2f / a0 }
            o[3] = -2f * cw / a0; o[4] = (1f - al) / a0
        }
        fun step(x0: Float): Float {
            var x = x0
            for (k in 0..3) {
                val q = c[k]; val zz = z[k]
                val y = q[0] * x + zz[0]
                zz[0] = q[1] * x - q[3] * y + zz[1]
                zz[1] = q[2] * x - q[4] * y
                x = y
            }
            return x * norm
        }
    }

    /** The page's curve on one side: peaking filters at 48 kHz, as engine007 uses. */
    private class CurveSide(g: FloatArray, f: FloatArray, q: FloatArray) {
        val n = g.size; val c = Array(n) { FloatArray(5) }; val z = Array(n) { FloatArray(2) }; val on = BooleanArray(n)
        init { update(g, f, q) }
        /** New levels, the filters' state kept (no click while a slider moves). */
        fun update(g: FloatArray, f: FloatArray, q: FloatArray) {
            for (i in 0 until n) {
                on[i] = abs(g[i]) > 0.001f
                if (on[i]) EqBands.peaking(c[i], f.getOrElse(i) { EqBands.centre(i, n) }, q.getOrElse(i) { EqBands.q(n) }, g[i], SR) else z[i].fill(0f)
            }
        }
        fun step(x0: Float): Float {
            var x = x0
            for (i in 0 until n) {
                if (!on[i]) continue
                val q = c[i]; val zz = z[i]
                val y = q[0] * x + zz[0]
                zz[0] = q[1] * x - q[3] * y + zz[1]
                zz[1] = q[2] * x - q[4] * y
                x = y
            }
            return x
        }
    }

    private fun soft(x: Float): Float {
        val a = abs(x); if (a <= 0.9f) return x
        val y = 0.9f + 0.1f * kotlin.math.tanh(((a - 0.9f) / 0.1f).toDouble()).toFloat()
        return if (x < 0) -y else y
    }

    private fun loop() {
        val track = try {
            val min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(SR).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
                .setBufferSizeInBytes(maxOf(min, 4096 * 8)).setTransferMode(AudioTrack.MODE_STREAM).build()
        } catch (e: Exception) { playing.value = false; return }
        val buf = FloatArray(1024 * 2)
        val rnd = java.util.Random()
        var usedGen = -1
        var cur: Chain? = null; var old: Chain? = null
        var xf = 0; val xfLen = 2048
        var aL = 0f; var aR = 0f                    // amplitudes now (glide to the targets: no clicks)
        var sideL: CurveSide? = null; var sideR: CurveSide? = null; var usedCurve = -1
        val k = 1f - kotlin.math.exp(-1f / (0.02f * SR))
        try {
            track.play()
            while (run) {
                if (!playing.value) {
                    // Fade out, then wait (the track paused) until play / stop.
                    if (aL > 1e-4f || aR > 1e-4f) { fill(buf, rnd, cur, old, 0, 0f, 0f, k, aL, aR, sideL, sideR).let { aL = it.first; aR = it.second }; track.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING); continue }
                    track.pause()
                    synchronized(lock) { while (run && !playing.value) lock.wait(1000) }
                    if (!run) break
                    track.flush(); track.play(); aL = 0f; aR = 0f
                }
                val g = gen
                if (g != usedGen) {
                    old = cur; cur = Chain(lo, hi, !band || curve != null); usedGen = g; xf = if (old != null) xfLen else 0
                }
                val cv = curve
                if (cv == null) { sideL = null; sideR = null }
                else if (curveGen != usedCurve || sideL == null) {
                    val sl = sideL; val sr = sideR
                    val cf = curveF; val cq = curveQ
                    if (sl != null && sr != null && sl.n == cv.first.size) { sl.update(cv.first, cf, cq); sr.update(cv.second, cf, cq) }
                    else { sideL = CurveSide(cv.first, cf, cq); sideR = CurveSide(cv.second, cf, cq) }
                    usedCurve = curveGen
                }
                val base = 10f.pow(testDb / 20f)
                val tL = if (cv != null) base * 10f.pow(curvePre / 20f) else base * 10f.pow(leftDb / 20f)
                val tR = if (cv != null) base * 10f.pow(curvePre / 20f) else base * 10f.pow(rightDb / 20f)
                val r = fill(buf, rnd, cur, if (xf > 0) old else null, xf, tL, tR, k, aL, aR, sideL, sideR)
                aL = r.first; aR = r.second
                if (xf > 0) { xf = (xf - buf.size / 2).coerceAtLeast(0); if (xf == 0) old = null }
                track.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING)
            }
        } catch (_: Exception) {
        } finally {
            try { track.stop() } catch (_: Exception) {}
            track.release()
            playing.value = false
        }
    }

    /** One block: noise through the filter (crossing over from [old] while [xf] > 0), at the gliding amplitudes. */
    private fun fill(buf: FloatArray, rnd: java.util.Random, cur: Chain?, old: Chain?, xf: Int, tL: Float, tR: Float, k: Float,
                     aL0: Float, aR0: Float, sL: CurveSide? = null, sR: CurveSide? = null): Pair<Float, Float> {
        var aL = aL0; var aR = aR0
        val frames = buf.size / 2
        for (i in 0 until frames) {
            val x = (rnd.nextFloat() * 2f - 1f) * 1.7320508f      // white noise, RMS 1
            var y = cur?.step(x) ?: 0f
            if (old != null && xf > 0) {
                val t = ((xf - i).coerceAtLeast(0)).toFloat() / 2048f   // share of the old filter, 1 → 0
                y = y * (1f - t) + old.step(x) * t
            }
            aL += (tL - aL) * k; aR += (tR - aR) * k
            val yl = sL?.step(y) ?: y; val yr = sR?.step(y) ?: y
            buf[i * 2] = soft(yl * aL); buf[i * 2 + 1] = soft(yr * aR)
        }
        return aL to aR
    }
}
