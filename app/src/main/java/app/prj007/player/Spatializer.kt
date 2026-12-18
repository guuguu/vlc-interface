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

    fun rate(rate: Int) {
        if (rate == sr || rate <= 0) return
        sr = rate
        // First-order high-pass on the side signal, ~180 Hz.
        val rc = 1f / (2f * PI.toFloat() * 180f)
        val dt = 1f / rate
        hpA = rc / (rc + dt)
        dLen = Math.round(SpatialTarget.XT_MS / 1000f * rate).coerceIn(1, dl.size - 1)
        lpA = (1f - kotlin.math.exp(-2f * PI.toFloat() * 7000f / rate)).coerceIn(0.01f, 1f)
        reset()
    }

    fun reset() { sPrev = 0f; hpPrev = 0f; dl.fill(0f); dPos = 0; lpY = 0f }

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
}
