package app.prj007.player

import kotlin.math.PI

/**
 * prj007's own spatializer (request 349, 2026-12-18): stereo widening by mid / side.
 *
 * The centre (mid = (L + R) / 2) is never touched, so vocals, bass and kick stay where they are and the mono sum of the
 * output is exactly the mono sum of the input. Only the side signal (S = (L − R) / 2) above ~180 Hz is raised — bass is
 * kept out so it never thins or spreads. No delays, no comb filters: nothing but a level change on the side's upper part,
 * so no pitch or timing is touched.
 *
 * Strength 0…1 (the slider's 0…100 %): the side above 180 Hz gets up to × 2.4 (+7.6 dB) at 100 %. Off and the glide
 * finished at 0: bypassed, bit-identical. Every engine007 player follows [SpatialTarget.target] (crossfade's second too).
 */
object SpatialTarget {
    /** 0 = off; 0…1 = strength. Set by PlayerController.applySoundChain for the output in use. */
    @Volatile var target = 0f
    /** Extra side gain above 180 Hz at full strength (side × (1 + 1.4)). */
    const val MAX_BOOST = 1.4f
    /** Tone correction (370), 0…1 (the slider's 0…100 %): the widened sound's spectrum brought back to the original's. */
    @Volatile var corr = 0f
    /** Compact speaker mode (359): one box or a phone — the side's own echo added (crosstalk cancellation). */
    @Volatile var compact = false
    /** Compact: the side raised more (× 3 at 100 %) and its echo, delayed [XT_MS] and above ~180 Hz / below ~7 kHz. */
    const val C_BOOST = 2.0f
    const val C_ECHO = 1.2f
    const val XT_MS = 0.2f
}

/** One per AppDsp (per player): its own filter state and glide. */
class SpatialStage {
    private var sr = 0
    private var hpA = 0f
    private var sPrev = 0f; private var hpPrev = 0f
    private var k = 0f                   // strength reached at the end of the last buffer
    // Compact speaker (359): a short delay line of the side's upper part and a low-pass on it (the head's shadow).
    private val dl = FloatArray(64); private var dPos = 0; private var dLen = 10
    private var lpA = 0f; private var lpY = 0f
    // Tone correction (370): the sound split in bands by one-pole low-passes at 180 / 700 / 2500 / 7000 Hz — band n =
    // lp(n) − lp(n−1), the top one what's above 7 kHz, so with all gains at 1 they add up to the sound exactly. The energy
    // per band of the sound before the widening and after it (both sides) is followed over ~2 s; each band (the lowest
    // too: the side's 180 Hz filter leaks a little below it) gets the gain that brings it back to its energy before — so the tone stays the original's, the width stays.
    private val cfA = FloatArray(4)
    private val zIn = Array(2) { FloatArray(4) }; private val zOut = Array(2) { FloatArray(4) }
    private val eIn = DoubleArray(5); private val eOut = DoubleArray(5)
    private val sIn = DoubleArray(5); private val sOut = DoubleArray(5)
    private val gNow = FloatArray(5) { 1f }; private val gStep = FloatArray(5)
    private val bnd = FloatArray(5)
    private var cOn = false

    fun rate(rate: Int) {
        if (rate == sr || rate <= 0) return
        sr = rate
        // First-order high-pass on the side signal, ~180 Hz.
        val rc = 1f / (2f * PI.toFloat() * 180f)
        val dt = 1f / rate
        hpA = rc / (rc + dt)
        dLen = Math.round(SpatialTarget.XT_MS / 1000f * rate).coerceIn(1, dl.size - 1)
        lpA = (1f - kotlin.math.exp(-2f * PI.toFloat() * 7000f / rate)).coerceIn(0.01f, 1f)
        floatArrayOf(180f, 700f, 2500f, 7000f).forEachIndexed { i, f -> cfA[i] = (1f - kotlin.math.exp(-2f * PI.toFloat() * f / rate)).coerceIn(0.001f, 1f) }
        reset()
    }

    fun reset() {
        sPrev = 0f; hpPrev = 0f; dl.fill(0f); dPos = 0; lpY = 0f
        for (c in 0..1) { zIn[c].fill(0f); zOut[c].fill(0f) }
        eIn.fill(0.0); eOut.fill(0.0); sIn.fill(0.0); sOut.fill(0.0); gNow.fill(1f); gStep.fill(0f)
    }

    /** Anything to do this buffer (switched on, or still gliding down to 0)? */
    fun active(): Boolean = SpatialTarget.target > 0f || k > 0f

    /** Starts a buffer of [frames]: returns the strength at its first frame; [step] is added per frame (glide, no clicks). */
    var step = 0f
        private set
    fun begin(frames: Int): Float {
        val t = SpatialTarget.target.coerceIn(0f, 2f)       // up to 200 % (365: maximum doubled)
        val k0 = k
        step = if (frames > 0) (t - k0) / frames else 0f
        k = t
        if (t == 0f && k0 == 0f) reset()
        // Tone correction (370): the energies of the last buffer into the ~2 s average, the gains to reach this buffer.
        val c = SpatialTarget.corr.coerceIn(0f, 1f)
        cOn = c > 0f
        for (b in 0..4) {
            sIn[b] = 0.985 * sIn[b] + eIn[b]; sOut[b] = 0.985 * sOut[b] + eOut[b]
            eIn[b] = 0.0; eOut[b] = 0.0
            val want = if (!cOn || sOut[b] <= 1e-12) 1f
                else Math.pow((sIn[b] / sOut[b]).coerceIn(0.0, 1.0), 0.5 * c).toFloat().coerceIn(0.25f, 1f)
            gStep[b] = if (frames > 0) (want - gNow[b]) / frames else 0f
        }
        return k0
    }

    /** Widens one stereo frame in place ([lr] = left, right) at strength [kNow]. */
    fun frame(lr: FloatArray, kNow: Float) {
        val l = lr[0]; val r = lr[1]
        val s = (l - r) * 0.5f
        val hp = hpA * (hpPrev + s - sPrev)
        sPrev = s; hpPrev = hp
        // The delay line runs always (no click when the mode changes).
        val old = dl[(dPos - dLen + dl.size) % dl.size]
        dl[dPos] = hp; dPos = (dPos + 1) % dl.size
        lpY += lpA * (old - lpY)
        if (kNow <= 0f) return
        val m = (l + r) * 0.5f
        // Compact (359): what crosstalk cancellation does to the side — each speaker's sound reaching the far ear is met
        // by a copy of the other side 0.2 ms later — added to the side only: the centre (voices, bass) and the mono sum
        // stay exactly as they were.
        val s2 = if (SpatialTarget.compact) s + kNow * (SpatialTarget.C_BOOST * hp + SpatialTarget.C_ECHO * lpY)
            else s + kNow * SpatialTarget.MAX_BOOST * hp
        lr[0] = m + s2; lr[1] = m - s2
        if (cOn) correct(l, r, lr)
    }

    /** Splits [x] in its five bands into [bnd] (filter state [z]); the bands add up to [x]. */
    private fun split(x: Float, z: FloatArray) {
        var prev = 0f
        for (i in 0..3) { z[i] += cfA[i] * (x - z[i]); bnd[i] = z[i] - prev; prev = z[i] }
        bnd[4] = x - prev
    }

    /** Tone correction (370): measures the bands before ([l], [r]) and after ([lr]), and puts each band back near its level. */
    private fun correct(l: Float, r: Float, lr: FloatArray) {
        split(l, zIn[0]); for (b in 0..4) eIn[b] += (bnd[b] * bnd[b]).toDouble()
        split(r, zIn[1]); for (b in 0..4) eIn[b] += (bnd[b] * bnd[b]).toDouble()
        for (c in 0..1) {
            split(lr[c], zOut[c])
            var y = 0f
            for (b in 0..4) { eOut[b] += (bnd[b] * bnd[b]).toDouble(); y += bnd[b] * gNow[b] }
            lr[c] = y
        }
        for (b in 0..4) gNow[b] += gStep[b]
    }
}

/** The spatializer's per-device setting (request 349), for the settings card and the players' header button. */
object SpatialSettings {
    const val DEFAULT = 40
    private val store get() = app.prj007.App.instance.store
    /** Stored value: > 0 on at that %, < 0 off (its % kept). */
    private fun raw(dev: String): Int = store.current.deviceSpatial[dev] ?: -DEFAULT
    fun on(dev: String): Boolean = dev.isNotBlank() && raw(dev) > 0
    fun strength(dev: String): Int = kotlin.math.abs(raw(dev)).coerceIn(5, 200)
    fun setOn(dev: String, on: Boolean) {
        if (dev.isBlank()) return
        val v = strength(dev).let { if (on) it else -it }
        store.update { it.copy(deviceSpatial = it.deviceSpatial + (dev to v)) }
        app.prj007.App.instance.player.applySoundChain()
    }
    fun setStrength(dev: String, pct: Int) {
        if (dev.isBlank()) return
        val p = pct.coerceIn(5, 200)
        store.update { it.copy(deviceSpatial = it.deviceSpatial + (dev to if (on(dev)) p else -p)) }
        app.prj007.App.instance.player.applySoundChain()
    }
    /** Compact speaker (true) or Wide (false) for this device (359). */
    fun setCompact(dev: String, on: Boolean) {
        if (dev.isBlank()) return
        store.update { it.copy(deviceSpatialCompact = if (on) it.deviceSpatialCompact + dev else it.deviceSpatialCompact - dev) }
        app.prj007.App.instance.player.applySoundChain()
    }
    /** Tone correction 0…100 % for this device (370). */
    fun corr(dev: String): Int = (app.prj007.App.instance.store.current.deviceSpatialCorr[dev] ?: 0).coerceIn(0, 100)
    fun setCorr(dev: String, pct: Int) {
        if (dev.isBlank()) return
        val p = pct.coerceIn(0, 100)
        store.update { it.copy(deviceSpatialCorr = if (p > 0) it.deviceSpatialCorr + (dev to p) else it.deviceSpatialCorr - dev) }
        app.prj007.App.instance.player.applySoundChain()
    }
}
