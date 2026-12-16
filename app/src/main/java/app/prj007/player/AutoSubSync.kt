package app.prj007.player

/**
 * Automatic subtitle sync (2026-12-16 22:19–22:23, request 338): the times someone is speaking in the video's sound,
 * against the times the subtitle's lines are on, slid one against the other to find where they line up best.
 *  - Speech is found in the sound the app plays itself (no microphone): energy in the voice band (≈250–3500 Hz) well
 *    above the background, in 100 ms steps, kept for the last 40 minutes with their times in the video.
 *  - Checked at the interval set (Settings → Video, default every minute) on the last 3 minutes: a spot or an ad put
 *    into the film moves everything after it, and the next check finds the new offset.
 *  - Lines for the hard of hearing ([door slams], (LAUGHS), ♪ …, "BERNARD:") are left out of the matching, always.
 *  - Times rounded in the file (whole seconds, tenths) get that much slack; lines are taken in time order, overlaps
 *    joined; a whole stretch is matched at once, so its lines keep their order.
 */
/**
 * Speech in a sound (request 338): energy in the voice band (≈250–3500 Hz) well above an adaptive background, in 20 ms
 * frames, gathered into 100 ms steps; each step handed to [onBin] (video time step, 1 speech / 0 none).
 */
class VadCore(private val onBin: (Long, Int) -> Unit) {
    private var sr = 0
    private var aHp = 0f; private var kLp = 0f
    private var xPrev = 0f; private var hp = 0f; private var band = 0f
    private var eBand = 0.0; private var eAll = 0.0; private var n = 0
    private var noise = 1e-4
    private var frameSpeech = 0; private var frames = 0; private var curBin = Long.MIN_VALUE

    /** One sample (mono, −1…1) at [timeUs] of the video's time. */
    fun feed(x: Float, rate: Int, timeUs: Long) {
        if (rate != sr) {
            sr = rate
            aHp = kotlin.math.exp(-2.0 * Math.PI * 250.0 / rate).toFloat()
            kLp = (1.0 - kotlin.math.exp(-2.0 * Math.PI * 3500.0 / rate)).toFloat()
        }
        hp = aHp * (hp + x - xPrev); xPrev = x
        band += kLp * (hp - band)
        eBand += (band * band).toDouble(); eAll += (x * x).toDouble(); n++
        if (n >= sr / 50) {                           // a 20 ms frame
            val b = eBand / n; val a = eAll / n
            // The background follows the quietest frames (falls at once, rises slowly).
            noise = if (b < noise) maxOf(b, 1e-9) else noise * 1.003
            if (b > noise * 6 && b > 2e-6 && b / (a + 1e-12) > 0.35) frameSpeech++
            frames++
            eBand = 0.0; eAll = 0.0; n = 0
            val bin = (timeUs / 1000) / SpeechVad.BIN_MS
            if (bin != curBin) {
                if (curBin != Long.MIN_VALUE && frames > 0) onBin(curBin, if (frameSpeech * 2 >= frames) 1 else 0)
                curBin = bin; frameSpeech = 0; frames = 0
            }
        }
    }

    /** A jump (seek): the step being gathered is dropped, the background learnt again. */
    fun restart() { curBin = Long.MIN_VALUE; frameSpeech = 0; frames = 0; noise = 1e-4; eBand = 0.0; eAll = 0.0; n = 0 }
}

/** Speech heard while the video plays, from the app's own sound output (the fallback when it can't be read ahead). */
object SpeechVad {
    @Volatile var on = false
    const val BIN_MS = 100L
    private const val RING = 24000           // 40 minutes of 100 ms steps (a long intermission and both sides of it)
    private val binIdx = LongArray(RING) { Long.MIN_VALUE }
    private val binVal = ByteArray(RING)
    private val core = VadCore { bin, v -> put(bin, v) }

    /** One sample (mono, −1…1) at [ptsUs] of the sound output's clock (audio thread). */
    fun feed(x: Float, rate: Int, ptsUs: Long) = core.feed(x, rate, ptsUs)

    private fun put(bin: Long, v: Int) = synchronized(this) { val i = Math.floorMod(bin, RING.toLong()).toInt(); binIdx[i] = bin; binVal[i] = v.toByte() }

    /** Speech (1), none (0) or unknown (−1) for each 100 ms step from [fromBin] (count steps). */
    fun window(fromBin: Long, count: Int): ByteArray = synchronized(this) {
        ByteArray(count) { k -> val b = fromBin + k; val i = Math.floorMod(b, RING.toLong()).toInt(); if (binIdx[i] == b) binVal[i] else -1 }
    }

    fun reset() = synchronized(this) { java.util.Arrays.fill(binIdx, Long.MIN_VALUE); core.restart() }
}

object AutoSubSync {
    /** The words of a line without descriptions for the hard of hearing and speaker names; "" when nothing spoken is left. */
    fun spoken(t: String): String {
        val s = t.replace(Regex("""\[[^\]]*\]|\([^)]*\)|♪[^♪]*♪?|#"""), " ")
        return s.split('\n').joinToString(" ") { it.replace(Regex("""^\s*[-–]?\s*[A-Z][A-Z0-9 .'\-]{1,24}:\s*"""), "") }
            .replace(Regex("\\s+"), " ").trim().takeIf { w -> w.any { it.isLetter() } } ?: ""
    }

    /** The spoken lines of a subtitle as on / off by time, with the slack for rounded times (request 340). */
    class Timeline(cues: List<Subs007.Cue>) {
        private val starts: LongArray; private val ends: LongArray
        val slackMs: Long
        init {
            val st = cues.take(200).map { it.start }
            slackMs = when { st.isNotEmpty() && st.all { it % 1000 == 0L } -> 500L; st.isNotEmpty() && st.all { it % 100 == 0L } -> 100L; else -> 0L }
            val l = cues.filter { spoken(it.text).isNotEmpty() }.sortedBy { it.start }
            starts = LongArray(l.size) { l[it].start - slackMs }; ends = LongArray(l.size) { l[it].end + slackMs }
        }
        /** A spoken line is on at [ms] of the subtitle's own time. */
        fun on(ms: Long): Boolean {
            var lo = 0; var hi = starts.size - 1; var k = -1
            while (lo <= hi) { val m = (lo + hi) ushr 1; if (starts[m] <= ms) { k = m; lo = m + 1 } else hi = m - 1 }
            // Overlapping lines: a few back are enough.
            for (j in k downTo maxOf(0, k - 4)) if (ends[j] > ms) return true
            return false
        }
        fun linesIn(fromMs: Long, toMs: Long): Int { var n = 0; for (i in starts.indices) if (starts[i] < toMs && ends[i] > fromMs) n++; return n }
    }

    private fun score(v: Int, u: Boolean) = if (v == 1) (if (u) 1.0 else -0.6) else (if (u) -0.4 else 0.15)

    /**
     * How well the lines fit the speech at delay [delayMs] over the [winBins] steps ending at [endBin] (video time):
     * speech while a line is on minus speech while none is (0…1, higher better). Null when too little to judge.
     */
    fun fit(tl: Timeline, endBin: Long, winBins: Int, delayMs: Long, src: (Long, Int) -> ByteArray): Double? {
        val bin = SpeechVad.BIN_MS
        val from = endBin - winBins
        val sp = src(from, winBins)
        if (sp.count { it >= 0 } < winBins * 3 / 4) return null
        if (tl.linesIn(from * bin - delayMs, endBin * bin - delayMs) < 4) return null
        var inN = 0; var inS = 0; var outN = 0; var outS = 0
        for (k in 0 until winBins) {
            val v = sp[k].toInt(); if (v < 0) continue
            if (tl.on((from + k) * bin - delayMs)) { inN++; if (v == 1) inS++ } else { outN++; if (v == 1) outS++ }
        }
        if (inN < 30) return null
        return inS.toDouble() / inN - (if (outN > 0) outS.toDouble() / outN else 0.0)
    }

    /** Where the lines stop fitting the speech at [d] in the stretch checked (a break begins): video time (ms). */
    fun fitEnd(tl: Timeline, endBin: Long, winBins: Int, d: Long, src: (Long, Int) -> ByteArray): Long {
        val bin = SpeechVad.BIN_MS
        val from = endBin - winBins
        val sp = src(from, winBins)
        val post = DoubleArray(winBins + 1)
        for (k in winBins - 1 downTo 0) { val v = sp[k].toInt(); post[k] = post[k + 1] + (if (v < 0) 0.0 else score(v, false)) }
        var pre = 0.0; var best = winBins; var bestS = Double.NEGATIVE_INFINITY
        for (st in 0..winBins) {
            val sc = pre + post[st]
            if (sc > bestS) { bestS = sc; best = st }
            if (st < winBins) { val v = sp[st].toInt(); if (v >= 0) pre += score(v, tl.on((from + st) * bin - d)) }
        }
        return (from + best) * bin
    }

    /**
     * Where a break (intermission, spot — anything put into the film) sits in the stretch checked, the lines being at [d1] before and [d2]
     * after: video times (ms) of its start and end. When the film was cut instead ([d2] < [d1]) start = end.
     */
    fun spot(tl: Timeline, endBin: Long, winBins: Int, d1: Long, d2: Long, src: (Long, Int) -> ByteArray): Pair<Long, Long> {
        val bin = SpeechVad.BIN_MS
        val from = endBin - winBins
        val sp = src(from, winBins)
        val len = maxOf(0L, (d2 - d1) / bin).toInt()
        val pre = DoubleArray(winBins + 1); val post = DoubleArray(winBins + 1)
        for (k in 0 until winBins) { val v = sp[k].toInt(); pre[k + 1] = pre[k] + (if (v < 0) 0.0 else score(v, tl.on((from + k) * bin - d1))) }
        for (k in winBins - 1 downTo 0) { val v = sp[k].toInt(); post[k] = post[k + 1] + (if (v < 0) 0.0 else score(v, tl.on((from + k) * bin - d2))) }
        var best = 0; var bestS = Double.NEGATIVE_INFINITY
        for (st in 0..maxOf(0, winBins - len)) { val sc = pre[st] + post[minOf(winBins, st + len)]; if (sc > bestS) { bestS = sc; best = st } }
        return (from + best) * bin to (from + minOf(winBins, best + len)) * bin
    }

    /** [known] / [speech]: 100 ms steps with sound heard / with speech in them, in the stretch checked. */
    class Result(val delayMs: Long, val score: Double, val sure: Boolean, val known: Int = 0, val speech: Int = 0, val enough: Boolean = true)

    /**
     * The subtitle delay where the lines best cover the speech of the last [winBins] steps ending at [endBin], searched
     * from [loMs] to [hiMs] (request 341: after a break, only from the last good offset forward). Null when there's too little speech or too few lines in that stretch.
     */
    fun find(cues: List<Subs007.Cue>, endBin: Long, winBins: Int, loMs: Long, hiMs: Long, src: (Long, Int) -> ByteArray): Result? {
        val bin = SpeechVad.BIN_MS
        val from = endBin - winBins
        // [src]: the speech steps by video time (read ahead, or heard and moved from the output's clock).
        val sp = src(from, winBins)
        val known = sp.count { it >= 0 }; val speech = sp.count { it.toInt() == 1 }
        if (known < 450 || speech < 60) return Result(0, 0.0, false, known, speech, enough = false)
        // Rounded times in the file: whole seconds → ±0.5 s slack, tenths → ±0.1 s, else none.
        val starts = cues.take(200).map { it.start }
        val slack = when { starts.isNotEmpty() && starts.all { it % 1000 == 0L } -> 5; starts.isNotEmpty() && starts.all { it % 100 == 0L } -> 1; else -> 0 }
        val lines = cues.filter { spoken(it.text).isNotEmpty() }.sortedBy { it.start }
        val lo = Math.floorDiv(loMs, bin); val hi = maxOf(lo + 1, Math.floorDiv(hiMs + bin - 1, bin))
        val n = (hi - lo).toInt()
        // The subtitle's own timeline (its times, no delay) over everything the search can reach.
        val subFrom = from - hi - slack - 1
        val subLen = winBins + n + 2 * slack + 3
        val sub = ByteArray(subLen)
        var inWin = 0
        for (c in lines) {
            val a = (c.start / bin) - slack - subFrom; val e = (c.end / bin) + slack - subFrom
            if (e < 0 || a >= subLen) continue
            for (k in maxOf(0L, a)..minOf(subLen - 1L, e)) sub[k.toInt()] = 1
            inWin++
        }
        if (inWin < 8) return Result(0, 0.0, false, known, speech, enough = false)
        // Shown at video time t = line time + delay: speech step (from + k) against subtitle step (from + k − d).
        val scores = DoubleArray(n + 1)
        for (j in 0..n) {
            val d = lo + j
            var s = 0.0
            for (k in 0 until winBins) {
                val v = sp[k].toInt(); if (v < 0) continue
                val si = (from + k - d - subFrom).toInt()
                val u = if (si in 0 until subLen) sub[si].toInt() else 0
                s += if (v == 1) (if (u == 1) 1.0 else -0.6) else (if (u == 1) -0.4 else 0.15)
            }
            scores[j] = s
        }
        var bi = 0; for (j in scores.indices) if (scores[j] > scores[bi]) bi = j
        val mean = scores.average()
        val sd = kotlin.math.sqrt(scores.sumOf { (it - mean) * (it - mean) } / scores.size).coerceAtLeast(1e-9)
        var second = Double.NEGATIVE_INFINITY
        for (j in scores.indices) if (kotlin.math.abs(j - bi) > 10 && scores[j] > second) second = scores[j]
        // Between steps: the top of the parabola through the best and its neighbours.
        var frac = 0.0
        if (bi in 1 until scores.size - 1) {
            val y0 = scores[bi - 1]; val y1 = scores[bi]; val y2 = scores[bi + 1]
            val den = y0 - 2 * y1 + y2; if (den < 0) frac = (0.5 * (y0 - y2) / den).coerceIn(-0.5, 0.5)
        }
        val d = ((lo + bi) + frac) * bin
        val z = (scores[bi] - mean) / sd
        val sure = z > 5.0 && scores[bi] - second > 0.08 * speech
        return Result(Math.round(d), z, sure, known, speech)
    }
}
