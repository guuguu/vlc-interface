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
}

/** One per AppDsp (per player): its own filter state and glide. */
class SpatialStage {
    private var sr = 0
    private var hpA = 0f
    private var sPrev = 0f; private var hpPrev = 0f
    private var k = 0f                   // strength reached at the end of the last buffer

    fun rate(rate: Int) {
        if (rate == sr || rate <= 0) return
        sr = rate
        // First-order high-pass on the side signal, ~180 Hz.
        val rc = 1f / (2f * PI.toFloat() * 180f)
        val dt = 1f / rate
        hpA = rc / (rc + dt)
        reset()
    }

    fun reset() { sPrev = 0f; hpPrev = 0f }

    /** Anything to do this buffer (switched on, or still gliding down to 0)? */
    fun active(): Boolean = SpatialTarget.target > 0f || k > 0f

    /** Starts a buffer of [frames]: returns the strength at its first frame; [step] is added per frame (glide, no clicks). */
    var step = 0f
        private set
    fun begin(frames: Int): Float {
        val t = SpatialTarget.target.coerceIn(0f, 1f)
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
        if (kNow <= 0f) return
        val m = (l + r) * 0.5f
        val s2 = s + kNow * SpatialTarget.MAX_BOOST * hp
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
    fun strength(dev: String): Int = kotlin.math.abs(raw(dev)).coerceIn(5, 100)
    fun setOn(dev: String, on: Boolean) {
        if (dev.isBlank()) return
        val v = strength(dev).let { if (on) it else -it }
        store.update { it.copy(deviceSpatial = it.deviceSpatial + (dev to v)) }
        app.prj007.App.instance.player.applySoundChain()
    }
    fun setStrength(dev: String, pct: Int) {
        if (dev.isBlank()) return
        val p = pct.coerceIn(5, 100)
        store.update { it.copy(deviceSpatial = it.deviceSpatial + (dev to if (on(dev)) p else -p)) }
        app.prj007.App.instance.player.applySoundChain()
    }
}
