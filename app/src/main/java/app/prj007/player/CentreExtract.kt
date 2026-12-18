package app.prj007.player

/**
 * Dialogue out of a stereo sound for the auto sync's speech finder (2026-12-18, request 358 — "filter voices on the
 * analyse thread"): films and series put the voices in the middle — the same on both sides — while music, the laugh
 * track and effects differ between left and right. Per frequency, over 1024-sample frames (half overlapping), only
 * what both sides share in step is kept: its share = 2·Re(L·R̄) / (|L|² + |R|²), 1 for a sound in the middle, 0 for
 * one on a side, out of step, or different on each; raised to the 3rd so a part-shared sound counts little.
 * Gives mono samples with their time ([out]), [N] − [H] samples late (their times carried with them).
 * Not thread-safe: one per reader.
 */
class CentreExtract(private val out: (Float, Long) -> Unit) {
    private val N = 1024
    private val H = N / 2
    private val win = FloatArray(N) { kotlin.math.sqrt(0.5 - 0.5 * kotlin.math.cos(2 * Math.PI * it / N)).toFloat() }
    private val cosT = DoubleArray(N / 2) { kotlin.math.cos(2 * Math.PI * it / N) }
    private val sinT = DoubleArray(N / 2) { kotlin.math.sin(2 * Math.PI * it / N) }
    private val rev = IntArray(N).also { r -> val bits = 10; for (i in 0 until N) { var x = i; var y = 0; repeat(bits) { y = (y shl 1) or (x and 1); x = x shr 1 }; r[i] = y } }
    private val inL = FloatArray(N); private val inR = FloatArray(N); private val tIn = LongArray(N)
    private var n = 0                       // samples in the buffers (up to N)
    private val re = DoubleArray(N); private val im = DoubleArray(N)
    private val ola = FloatArray(N)
    // Each side's power and their shared part, smoothed over a few frames (≈ 30 ms) per frequency.
    private val sll = DoubleArray(N / 2 + 1); private val srr = DoubleArray(N / 2 + 1); private val slr = DoubleArray(N / 2 + 1)
    private var first = true
    private val cRe = DoubleArray(N / 2 + 1); private val cIm = DoubleArray(N / 2 + 1)

    /** One stereo sample (−1…1 each side) at [tUs] of the video's time. */
    fun feed(l: Float, r: Float, tUs: Long) {
        inL[n] = l; inR[n] = r; tIn[n] = tUs; n++
        if (n < N) return
        frame()
        // The first H samples are done: handed on, the buffers moved along by H.
        for (j in 0 until H) out(ola[j], tIn[j])
        System.arraycopy(inL, H, inL, 0, N - H); System.arraycopy(inR, H, inR, 0, N - H); System.arraycopy(tIn, H, tIn, 0, N - H)
        System.arraycopy(ola, H, ola, 0, N - H); java.util.Arrays.fill(ola, N - H, N, 0f)
        n = N - H
    }

    /** A jump (seek): everything gathered dropped. */
    fun reset() { n = 0; java.util.Arrays.fill(ola, 0f); first = true }

    private fun frame() {
        // Both sides in one transform: z = L + iR.
        for (i in 0 until N) { val k = rev[i]; re[k] = (inL[i] * win[i]).toDouble(); im[k] = (inR[i] * win[i]).toDouble() }
        fft(false)
        val a = if (first) 0.0 else 0.5
        first = false
        // Spectrum of the centre (mono), put back into re / im as a whole spectrum (Hermitian).
        for (k in 0..N / 2) {
            val k2 = (N - k) and (N - 1)
            val lr = (re[k] + re[k2]) * 0.5; val li = (im[k] - im[k2]) * 0.5          // L
            val rr = (im[k] + im[k2]) * 0.5; val ri = (re[k2] - re[k]) * 0.5          // R
            val pl = lr * lr + li * li; val pr = rr * rr + ri * ri
            val x = lr * rr + li * ri                                                  // Re(L·R̄)
            sll[k] = a * sll[k] + (1 - a) * pl; srr[k] = a * srr[k] + (1 - a) * pr; slr[k] = a * slr[k] + (1 - a) * x
            val psi = (2 * slr[k] / (sll[k] + srr[k] + 1e-18)).coerceIn(0.0, 1.0)
            val m = psi * psi * psi * 0.5
            cRe[k] = (lr + rr) * m; cIm[k] = (li + ri) * m
        }
        for (k in 0 until N) {
            val j = rev[k]
            if (k <= N / 2) { re[j] = cRe[k]; im[j] = cIm[k] } else { re[j] = cRe[N - k]; im[j] = -cIm[N - k] }
        }
        fft(true)
        for (i in 0 until N) ola[i] += (re[i] / N).toFloat() * win[i]
    }

    /** In place, bit-reversed input already placed; [inv] the inverse (no 1/N). */
    private fun fft(inv: Boolean) {
        var len = 2
        while (len <= N) {
            val half = len / 2; val step = N / len
            var i = 0
            while (i < N) {
                for (j in 0 until half) {
                    val c = cosT[j * step]; val s = if (inv) sinT[j * step] else -sinT[j * step]
                    val a = i + j; val b = a + half
                    val tr = re[b] * c - im[b] * s; val ti = re[b] * s + im[b] * c
                    re[b] = re[a] - tr; im[b] = im[a] - ti; re[a] += tr; im[a] += ti
                }
                i += len
            }
            len = len shl 1
        }
    }
}
