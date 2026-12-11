package app.prj007.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import app.prj007.data.DeviceEq
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Equaliser calibration (request 262, 2026-12-11 22:40): bands over 20 Hz – 20 kHz in equal musical steps. With N bands
 * each covers log2(1000) / N octaves (≈ 9.97 / N); band i spans 20·2^(i·w) … 20·2^((i+1)·w), its centre the geometric
 * middle, its filter a peaking filter as wide as the band.
 */
object EqBands {
    const val LO = 20f
    const val HI = 20000f
    private val OCTAVES = (Math.log(1000.0) / Math.log(2.0)).toFloat()

    fun width(n: Int): Float = OCTAVES / n.coerceIn(1, 64)
    fun lowEdge(i: Int, n: Int): Float = LO * 2f.pow(i * width(n))
    fun highEdge(i: Int, n: Int): Float = LO * 2f.pow((i + 1) * width(n))
    fun centre(i: Int, n: Int): Float = LO * 2f.pow((i + 0.5f) * width(n))
    /** Q of a band one band wide (bandwidth in octaves → Q). */
    fun q(n: Int): Float { val k = 2f.pow(width(n)); return sqrt(k) / (k - 1f) }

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

    /** The whole curve at [hz], dB: every band's filter together, for [gains] (dB per band) at 48 kHz. */
    fun response(hz: Float, gains: FloatArray, sr: Int = 48000): Float {
        val n = gains.size; if (n == 0) return 0f
        val c = FloatArray(5); val q = q(n)
        val w = 2.0 * PI * hz.coerceAtMost(sr * 0.49f) / sr
        val c1 = cos(w); val s1 = sin(w); val c2 = cos(2 * w); val s2 = sin(2 * w)
        var db = 0.0
        for (i in 0 until n) {
            if (abs(gains[i]) < 0.001f) continue
            peaking(c, centre(i, n), q, gains[i], sr)
            val nr = c[0] + c[1] * c1 + c[2] * c2; val ni = -(c[1] * s1 + c[2] * s2)
            val dr = 1.0 + c[3] * c1 + c[4] * c2; val di = -(c[3] * s1 + c[4] * s2)
            db += 10.0 * log10(((nr * nr + ni * ni) / (dr * dr + di * di)).coerceAtLeast(1e-12))
        }
        return db.toFloat()
    }

    /** Highest point of the curve over 20 Hz – 20 kHz, dB. */
    fun peak(gains: FloatArray): Float {
        var m = -99f
        for (k in 0..240) { val f = LO * 1000f.pow(k / 240f); val r = response(f, gains); if (r > m) m = r }
        return m
    }

    /** Band values moved to another band count: each new band takes the value at its centre (between old centres, in steps). */
    fun resample(v: List<Float>, to: Int): List<Float> {
        val from = v.size
        if (from == to || from == 0) return if (from == 0) List(to) { 0f } else v
        return List(to) { i ->
            val pos = (i + 0.5f) * from / to - 0.5f            // position on the old bands' scale (same octave span)
            val a = pos.toInt().coerceIn(0, from - 1); val b = (a + 1).coerceAtMost(from - 1)
            val t = (pos - a).coerceIn(0f, 1f)
            val x = v[a] + (v[b] - v[a]) * (if (pos < 0f) 0f else t)
            Math.round(x * 2f) / 2f
        }
    }
}

/** What the sound processing applies now: the output device's equaliser, per side (set by PlayerController.applySoundChain). */
object UserEqTarget {
    class Snap(val n: Int, val left: FloatArray, val right: FloatArray, val preDb: Float)
    @Volatile var snap = Snap(0, FloatArray(0), FloatArray(0), 0f)
        private set
    /** Lowered by this much now to prevent clipping (dB, ≤ 0): for the settings page. */
    @Volatile var headroomDb = 0f
        private set

    fun set(eq: DeviceEq?) {
        if (eq == null || !eq.on || eq.flat) { snap = Snap(0, FloatArray(0), FloatArray(0), 0f); headroomDb = 0f; return }
        val n = eq.bands
        val l = FloatArray(n) { eq.leftDb(it) }; val r = FloatArray(n) { eq.rightDb(it) }
        val pre = if (eq.noClip) -maxOf(0f, EqBands.peak(l), EqBands.peak(r)) else 0f
        headroomDb = pre
        snap = Snap(n, l, r, pre)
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
    /** Level before the filters (linear): the clipping headroom. */
    var pre = 1f
        private set

    fun reset() { for (b in 0 until m) { zl[b].fill(0f); zr[b].fill(0f); usedL[b] = 99f; usedR[b] = 99f } }

    private fun glide(c: Float, t: Float): Float { var v = c + (t - c) * 0.5f; if (abs(t - v) < 0.02f) v = t; return v }

    /** Once per block of samples. */
    fun update(rate: Int) {
        val s = UserEqTarget.snap
        if (rate != sr) { sr = rate; reset() }
        if (s.n != n && (0 until n).all { curL[it] == 0f && curR[it] == 0f }) {
            n = s.n; for (b in 0 until m) { curL[b] = 0f; curR[b] = 0f }; reset()
        }
        val same = s.n == n
        val q = if (n > 0) EqBands.q(n) else 1f
        for (b in 0 until n) {
            curL[b] = glide(curL[b], if (same) s.left[b] else 0f)
            curR[b] = glide(curR[b], if (same) s.right[b] else 0f)
            if (abs(curL[b] - usedL[b]) > 0.001f) { EqBands.peaking(cl[b], EqBands.centre(b, n), q, curL[b], sr); usedL[b] = curL[b] }
            if (abs(curR[b] - usedR[b]) > 0.001f) { EqBands.peaking(cr[b], EqBands.centre(b, n), q, curR[b], sr); usedR[b] = curR[b] }
        }
        preCur = glide(preCur, s.preDb)
        pre = if (preCur == 0f) 1f else 10f.pow(preCur / 20f)
    }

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
    @Volatile private var run = false
    private var thread: Thread? = null
    private val lock = Object()

    /** What to play: the whole band ([isBand] false) or [low]…[high] Hz, at [test] dB of full scale plus [l] / [r] dB. */
    fun set(test: Float, isBand: Boolean, low: Float, high: Float, l: Float, r: Float) {
        testDb = test; leftDb = l; rightDb = r
        if (isBand != band || low != lo || high != hi) { band = isBand; lo = low; hi = high; gen++ }
    }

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
        val k = 1f - kotlin.math.exp(-1f / (0.02f * SR))
        try {
            track.play()
            while (run) {
                if (!playing.value) {
                    // Fade out, then wait (the track paused) until play / stop.
                    if (aL > 1e-4f || aR > 1e-4f) { fill(buf, rnd, cur, old, 0, 0f, 0f, k, aL, aR).let { aL = it.first; aR = it.second }; track.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING); continue }
                    track.pause()
                    synchronized(lock) { while (run && !playing.value) lock.wait(1000) }
                    if (!run) break
                    track.flush(); track.play(); aL = 0f; aR = 0f
                }
                val g = gen
                if (g != usedGen) {
                    old = cur; cur = Chain(lo, hi, !band); usedGen = g; xf = if (old != null) xfLen else 0
                }
                val base = 10f.pow(testDb / 20f)
                val tL = base * 10f.pow(leftDb / 20f); val tR = base * 10f.pow(rightDb / 20f)
                val r = fill(buf, rnd, cur, if (xf > 0) old else null, xf, tL, tR, k, aL, aR)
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
                     aL0: Float, aR0: Float): Pair<Float, Float> {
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
            buf[i * 2] = soft(y * aL); buf[i * 2 + 1] = soft(y * aR)
        }
        return aL to aR
    }
}
