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
 * Speech in a sound (requests 338, 343, 344): per 100 ms step, 0…100, how much of it is a voice speaking.
 *  - 0.18.9 took the voice band's loudness: a sitcom's laugh track and music are as loud there as the actors, fall in
 *    the gaps between lines and pulled the match down (S04E18: "speech in 85 %", match 2.8 of 4 a minute out).
 *  - Now each 20 ms frame is also checked for a voice's pitch (the sound repeating itself every 2.5–12.5 ms, 80–400 Hz,
 *    on the voice band brought down to ≈8 kHz): one voice repeats clearly, a crowd laughing, applause, effects and
 *    noise don't. A step's level = its voiced frames, each weighted by how far it stands over the quiet level.
 * Each step handed to [onBin] (video time step, level).
 */
class VadCore(private val onBin: (Long, Int) -> Unit) {
    private var sr = 0
    private var aHp = 0f; private var kLp = 0f
    private var xPrev = 0f; private var hp = 0f; private var band = 0f; private var band2 = 0f
    private var eBand = 0.0; private var n = 0
    private var floorDb = 200.0
    // Syllable rhythm (358): the level's rise and fall at 2–8 Hz (≈ 4 syllables a second) over the last quarter second.
    private var envSlow = -75.0; private var envFast = -75.0; private var modE = 0.0; private var envInit = false
    private var binSum = 0.0; private var frames = 0; private var curBin = Long.MIN_VALUE
    // The voice band brought down to ≈8 kHz for the pitch check: the frame (FR) and the longest pitch period before it.
    private var dec = 6; private var decN = 0; private var lagLo = 20; private var lagHi = 100
    private val FR = 160
    private val KEEP = FR + 128
    private val buf = FloatArray(2 * KEEP); private var bufN = 0

    /** One sample (mono, −1…1) at [timeUs] of the video's time. */
    fun feed(x: Float, rate: Int, timeUs: Long) {
        if (rate != sr) {
            sr = rate
            aHp = kotlin.math.exp(-2.0 * Math.PI * 250.0 / rate).toFloat()
            kLp = (1.0 - kotlin.math.exp(-2.0 * Math.PI * 3500.0 / rate)).toFloat()
            dec = maxOf(1, Math.round(rate / 8000.0).toInt())
            val dr = rate.toDouble() / dec
            lagLo = maxOf(2, (dr / 400).toInt()); lagHi = minOf(127, Math.ceil(dr / 80).toInt())
            bufN = 0; decN = 0
        }
        hp = aHp * (hp + x - xPrev); xPrev = x
        band += kLp * (hp - band)
        band2 += kLp * (band - band2)                  // a second stage: less above 4 kHz folded into the pitch check (356+)
        eBand += (band * band).toDouble(); n++
        if (++decN >= dec) {
            decN = 0
            if (bufN == buf.size) { System.arraycopy(buf, buf.size - KEEP, buf, 0, KEEP); bufN = KEEP }
            buf[bufN++] = band2
        }
        if (n >= sr / 50) {                           // a 20 ms frame
            binSum += frameLevel(eBand / n); frames++
            eBand = 0.0; n = 0
            val bin = (timeUs / 1000) / SpeechVad.BIN_MS
            if (bin != curBin) {
                if (curBin != Long.MIN_VALUE && frames > 0) onBin(curBin, (binSum * 100 / frames).toInt().coerceIn(0, 100))
                curBin = bin; binSum = 0.0; frames = 0
            }
        }
    }

    /** How strongly the last frame repeats at a voice's pitch: the best normalised self-similarity, 0…1. */
    private fun pitch(): Double {
        val end = bufN; val st = end - FR
        if (st - lagHi < 0) return 0.0
        var e0 = 0.0; for (i in st until end) e0 += buf[i] * buf[i]
        if (e0 <= 1e-12) return 0.0
        var best = 0.0
        // The lagged energy slid along instead of summed again for each lag.
        var eL = 0.0; for (i in st - lagLo until end - lagLo) eL += buf[i] * buf[i]
        for (lag in lagLo..lagHi) {
            if (lag > lagLo) { val a = buf[end - lag]; val b = buf[st - lag]; eL += b * b - a * a }
            var c = 0.0
            for (i in st until end) c += buf[i] * buf[i - lag]
            if (c > 0) { val r = c / kotlin.math.sqrt(e0 * eL + 1e-20); if (r > best) best = r }
        }
        return best
    }

    /** A frame's share of speech, 0…1: voiced (pitch) × standing over the quiet level. */
    private fun frameLevel(b: Double): Double {
        val db = 10 * kotlin.math.log10(b + 1e-10)
        // Silence (digital zero between scenes, a pause) is left out of the quiet level: it used to drag it to −100 dB,
        // from where it took minutes to rise, every frame meanwhile counted as "loud" (2026-12-18, refined parser).
        rhythm(maxOf(db, -75.0))
        if (db < -75) return 0.0
        // The quiet level: follows the quietest frames at once, rises 2 dB per 10 s.
        floorDb = if (db < floorDb) db else floorDb + 0.004
        val loud = ((db - floorDb) / 12.0).coerceIn(0.0, 1.0)
        if (loud <= 0.0) return 0.0
        // Voiced: 0.45 and up counts in part (a voice over music or a laugh track rarely repeats better than 0.6).
        val v = ((pitch() - 0.45) / 0.3).coerceIn(0.0, 1.0)
        // Speech rises and falls with its syllables (6–10 dB at ≈ 4 a second); a steady music bed, a hum or a long
        // laugh much less: a frame without that rhythm counts down to a third.
        val depth = kotlin.math.sqrt(modE)
        val rh = 0.35 + 0.65 * ((depth - 2.0) / 4.0).coerceIn(0.0, 1.0)
        return loud * v * rh
    }

    /** Follows the frame level (50 a second) through a 2–8 Hz band: [modE] its power. */
    private fun rhythm(db: Double) {
        if (!envInit) { envSlow = db; envFast = db; envInit = true }
        envFast += 0.634 * (db - envFast)               // up to 8 Hz
        envSlow += 0.222 * (db - envSlow)               // from 2 Hz
        val b = envFast - envSlow
        modE = 0.92 * modE + 0.08 * b * b
    }

    /** A jump (seek): the step being gathered is dropped, the quiet level learnt again. */
    fun restart() { curBin = Long.MIN_VALUE; binSum = 0.0; frames = 0; floorDb = 200.0; eBand = 0.0; n = 0; bufN = 0; decN = 0; band2 = 0f; envInit = false; modE = 0.0 }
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

    /** Speech level 0…100, or unknown (−1), for each 100 ms step from [fromBin] (count steps). */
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
        /** Each spoken line's own start (no slack), for [startNear]. */
        private val first: LongArray
        val slackMs: Long
        init {
            val st = cues.take(200).map { it.start }
            slackMs = when { st.isNotEmpty() && st.all { it % 1000 == 0L } -> 500L; st.isNotEmpty() && st.all { it % 100 == 0L } -> 100L; else -> 0L }
            val l = cues.mapNotNull { c -> spoken(c.text).takeIf { it.isNotEmpty() }?.let { c to it.length } }.sortedBy { it.first.start }
            // A line stays on well after it's said (to be read): only the time it takes to say it counts as speech —
            // ≈ 70 ms a letter, 0.6 s at least, never past its end (2026-12-18). The rest of it otherwise matched the
            // laugh track or music right after the line, and pulled the match late.
            starts = LongArray(l.size) { l[it].first.start - slackMs }
            ends = LongArray(l.size) { val (c, n) = l[it]; minOf(c.end, c.start + maxOf(600L, n * 70L)) + slackMs }
            first = LongArray(l.size) { l[it].first.start }
        }
        /** A spoken line starts within [tolMs] of [ms] (the slack added). */
        fun startNear(ms: Long, tolMs: Long): Boolean {
            val tol = tolMs + slackMs
            var lo = 0; var hi = first.size - 1
            while (lo <= hi) { val m = (lo + hi) ushr 1; if (first[m] < ms - tol) lo = m + 1 else hi = m - 1 }
            return lo < first.size && first[lo] <= ms + tol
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

    /** Speech levels of a stretch, centred and scaled (unknown steps 0, [known] false): the matching's input. */
    private class Speech(raw: ByteArray, onsets: Boolean = false) {
        val x = FloatArray(raw.size); val known = BooleanArray(raw.size)
        var n = 0; var talk = 0
        init {
            var sum = 0.0; var sq = 0.0
            // Onsets: how much speech rises over the half second before — someone starting to talk, what a line's start
            // marks. Sharper than speech on / off, and a laugh after a line doesn't start where a line does.
            val v0 = if (!onsets) raw else ByteArray(raw.size) { k -> rise(raw, k).toByte() }
            for (k in v0.indices) { val v = v0[k].toInt(); if (v >= 0) { known[k] = true; n++; sum += v; sq += v.toDouble() * v; if (v >= 30) talk++ } }
            val mean = if (n > 0) sum / n else 0.0
            val sd = if (n > 1) kotlin.math.sqrt(maxOf(1e-6, sq / n - mean * mean)) else 1.0
            for (k in v0.indices) if (known[k]) x[k] = ((v0[k] - mean) / sd).toFloat()
        }
        companion object {
            /** Step [k]'s rise over the 5 steps before it, 0…100; −1 unknown. */
            fun rise(raw: ByteArray, k: Int): Int {
                val v = raw[k].toInt()
                if (v < 0 || k < 5) return -1
                var s = 0; var m = 0
                for (j in k - 5 until k) { val p = raw[j].toInt(); if (p >= 0) { s += p; m++ } }
                return if (m < 3) -1 else (v - s / m).coerceIn(0, 100)
            }
        }
        /** Correlation (−1…1) with lines on / off given by [on] for each step. */
        inline fun r(on: (Int) -> Boolean): Double {
            var s1 = 0.0; var nu = 0
            for (k in x.indices) if (known[k] && on(k)) { s1 += x[k]; nu++ }
            if (n < 2 || nu == 0 || nu == n) return 0.0
            return s1 / (kotlin.math.sqrt(n.toDouble()) * kotlin.math.sqrt(nu - nu.toDouble() * nu / n))
        }
    }

    /**
     * How well the lines fit the speech at delay [delayMs] over the [winBins] steps ending at [endBin] (video time):
     * their correlation (higher better). Null when too little to judge.
     */
    fun fit(tl: Timeline, endBin: Long, winBins: Int, delayMs: Long, src: (Long, Int) -> ByteArray): Double? {
        val bin = SpeechVad.BIN_MS
        val from = endBin - winBins
        val sp = Speech(src(from, winBins))
        if (sp.n < winBins * 3 / 4) return null
        if (tl.linesIn(from * bin - delayMs, endBin * bin - delayMs) < 4) return null
        return sp.r { k -> tl.on((from + k) * bin - delayMs) }
    }

    /** Per step: what lines on / off at a delay add to the fit, balanced so a chance alignment adds nothing. */
    private fun gains(sp: Speech, on: (Int) -> Boolean): DoubleArray {
        var nu = 0; for (k in sp.x.indices) if (sp.known[k] && on(k)) nu++
        val p = (nu.toDouble() / maxOf(1, sp.n)).coerceIn(0.1, 0.9)
        val rho = p / (1 - p)
        return DoubleArray(sp.x.size) { k -> if (!sp.known[k]) 0.0 else sp.x[k] * (if (on(k)) 1.0 else -rho) }
    }

    /** Where the lines stop fitting the speech at [d] in the stretch checked (a break begins): video time (ms). */
    fun fitEnd(tl: Timeline, endBin: Long, winBins: Int, d: Long, src: (Long, Int) -> ByteArray): Long {
        val bin = SpeechVad.BIN_MS
        val from = endBin - winBins
        val sp = Speech(src(from, winBins))
        val g1 = gains(sp) { k -> tl.on((from + k) * bin - d) }
        val g0 = gains(sp) { false }   // no lines at all after it
        val post = DoubleArray(winBins + 1)
        for (k in winBins - 1 downTo 0) post[k] = post[k + 1] + g0[k]
        var pre = 0.0; var best = winBins; var bestS = Double.NEGATIVE_INFINITY
        for (st in 0..winBins) {
            val sc = pre + post[st]
            if (sc > bestS) { bestS = sc; best = st }
            if (st < winBins) pre += g1[st]
        }
        return (from + best) * bin
    }

    /**
     * Where a break (intermission, spot — anything put into the film) sits in the stretch checked, the lines being at
     * [d1] before and [d2] after: video times (ms) of its start and end. When the film was cut ([d2] < [d1]) start = end.
     */
    fun spot(tl: Timeline, endBin: Long, winBins: Int, d1: Long, d2: Long, src: (Long, Int) -> ByteArray): Pair<Long, Long> {
        val bin = SpeechVad.BIN_MS
        val from = endBin - winBins
        val sp = Speech(src(from, winBins))
        val g1 = gains(sp) { k -> tl.on((from + k) * bin - d1) }
        val g2 = gains(sp) { k -> tl.on((from + k) * bin - d2) }
        val len = maxOf(0L, (d2 - d1) / bin).toInt()
        val pre = DoubleArray(winBins + 1); val post = DoubleArray(winBins + 1)
        for (k in 0 until winBins) pre[k + 1] = pre[k] + g1[k]
        for (k in winBins - 1 downTo 0) post[k] = post[k + 1] + g2[k]
        var best = 0; var bestS = Double.NEGATIVE_INFINITY
        for (st in 0..maxOf(0, winBins - len)) { val sc = pre[st] + post[minOf(winBins, st + len)]; if (sc > bestS) { bestS = sc; best = st } }
        return (from + best) * bin to (from + minOf(winBins, best + len)) * bin
    }

    /** [known] / [speech]: 100 ms steps with sound read / with speech in them; [z]: how far the best stands out. */
    class Result(val delayMs: Long, val score: Double, val sure: Boolean, val known: Int = 0, val speech: Int = 0, val enough: Boolean = true, val z: Double = 0.0, val winBins: Int = 1800, val zs: Double = 0.0)

    /**
     * The subtitle delay where the lines best fit the speech of the last [winBins] steps ending at [endBin], searched
     * from [loMs] to [hiMs] (request 341: after a break, only from the last good offset forward).
     */
    fun find(cues: List<Subs007.Cue>, endBin: Long, winBins: Int, loMs: Long, hiMs: Long, src: (Long, Int) -> ByteArray): Result? {
        val bin = SpeechVad.BIN_MS
        val from = endBin - winBins
        val raw = src(from, winBins)
        val sp = Speech(raw)
        // At least 2 minutes of sound known and 30 s of talk (2026-12-18 log: a first "sure" on 47 s was 10.8 s wrong).
        if (sp.n < 1200 || sp.talk < 300) return Result(0, 0.0, false, sp.n, sp.talk, enough = false)
        val ons = Speech(raw, onsets = true)
        val tl = Timeline(cues)
        val slack = (tl.slackMs / bin).toInt()
        val lo = Math.floorDiv(loMs, bin); val hi = maxOf(lo + 1, Math.floorDiv(hiMs + bin - 1, bin))
        val n = (hi - lo).toInt()
        // The subtitle's own timeline (its times, no delay) over everything the search can reach.
        val subFrom = from - hi - slack - 1
        val subLen = winBins + n + 2 * slack + 3
        val sub = BooleanArray(subLen) { k -> tl.on((subFrom + k) * bin) }
        val subSt = BooleanArray(subLen) { k -> tl.startNear((subFrom + k) * bin, 250L) }
        if (tl.linesIn(from * bin - hi * bin, endBin * bin - lo * bin) < 8) return Result(0, 0.0, false, sp.n, sp.talk, enough = false)
        // Shown at video time t = line time + delay: speech step (from + k) against subtitle step (from + k − d).
        val scores = DoubleArray(n + 1)
        for (j in 0..n) {
            val base = (from - (lo + j) - subFrom).toInt()
            // Speech while lines are said, plus — counted double — speech starting where lines start (2026-12-18).
            scores[j] = sp.r { k -> sub[base + k] } + 2.0 * ons.r { k -> subSt[base + k] }
        }
        var bi = 0; for (j in scores.indices) if (scores[j] > scores[bi]) bi = j
        val mean = scores.average()
        val sd = kotlin.math.sqrt(scores.sumOf { (it - mean) * (it - mean) } / scores.size).coerceAtLeast(1e-9)
        var second = Double.NEGATIVE_INFINITY
        // A rival is another peak, more than 5 s away: a sitcom's peak has shoulders ±2 s around it (log: −14.20 / −16.39).
        for (j in scores.indices) if (kotlin.math.abs(j - bi) > 50 && scores[j] > second) second = scores[j]
        // Between steps: the top of the parabola through the best and its neighbours.
        var frac = 0.0
        if (bi in 1 until scores.size - 1) {
            val y0 = scores[bi - 1]; val y1 = scores[bi]; val y2 = scores[bi + 1]
            val den = y0 - 2 * y1 + y2; if (den < 0) frac = (0.5 * (y0 - y2) / den).coerceIn(-0.5, 0.5)
        }
        val d = ((lo + bi) + frac) * bin
        val z = (scores[bi] - mean) / sd
        val zs = (scores[bi] - second) / sd
        val sure = z > 4.0 && scores[bi] > 0.2 && zs > 0.8
        return Result(Math.round(d), scores[bi], sure, sp.n, sp.talk, z = z, winBins = winBins, zs = zs)
    }

    /**
     * [find] on the last 3 minutes, then — when nothing stands out there — on 6 and 10 minutes of the known speech
     * (request 344): more lines, so the right offset stands out further (S04E18: 2.8 of 4 on 3 min, a minute out).
     * Also sure when two lengths agree on the offset (within 0.3 s) and both stand out at 3 or more. The result
     * carries the length used ([Result.winBins]), so a break's place is then looked for over that length.
     */
    fun findWide(cues: List<Subs007.Cue>, endBin: Long, loMs: Long, hiMs: Long, src: (Long, Int) -> ByteArray): Result? {
        val first = find(cues, endBin, 1800, loMs, hiMs, src) ?: return null
        if (!first.enough || first.sure) return first
        var best = first; var prev = first
        for (w in intArrayOf(3600, 6000)) {
            val r = find(cues, endBin, w, loMs, hiMs, src) ?: break
            if (!r.enough || r.known < w * 6 / 10) break           // not that much speech known yet
            if (r.sure) return r
            if (prev.z >= 3.0 && r.z >= 3.0 && kotlin.math.abs(r.delayMs - prev.delayMs) <= 300L)
                return Result(r.delayMs, r.score, true, r.known, r.speech, z = r.z, winBins = r.winBins, zs = r.zs)
            if (r.z > best.z) best = r
            prev = r
        }
        // Unsure: the speech figures of the 3 minutes, the best of all lengths.
        return Result(best.delayMs, best.score, false, first.known, first.speech, z = best.z, winBins = best.winBins, zs = best.zs)
    }
}
