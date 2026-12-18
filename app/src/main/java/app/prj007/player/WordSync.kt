package app.prj007.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * Word recognition for the subtitle auto sync (2026-12-18, request 367 — "the autosync will never work without word
 * recognition"; chosen: the model downloaded on first use, any language picked, words first with the speech timing as
 * the fallback, helpers).
 *
 *  - [VoskModels]: Vosk's small offline speech models (Apache 2.0, alphacephei.com), one per language, downloaded and
 *    unpacked into the app's files on request; nothing is sent anywhere — the recognition runs on the phone.
 *  - [WordReader]: fed the dialogue the read-ahead finds (AheadSpeech: the stereo centre / centre channel), brought down
 *    to 16 kHz; gives each word heard with its time in the video.
 *  - [WordSync.match]: the words heard against the subtitle's words — pairs of words in a row found in both are anchors
 *    (subtitle time → video time); the straight line through most anchors (RANSAC) gives at once the subtitle's offset
 *    and its stretch (a subtitle timed for another frame rate drifts: 23.976 fps lines on a 25 fps video run 4 % slow).
 */
object VoskModels {
    /** code, language, model name, size (MB). */
    class M(val code: String, val label: String, val name: String, val mb: Int)
    val list = listOf(
        M("en-us", "English", "vosk-model-small-en-us-0.15", 40),
        M("en-in", "English (India)", "vosk-model-small-en-in-0.4", 36),
        M("fr", "French", "vosk-model-small-fr-0.22", 41),
        M("de", "German", "vosk-model-small-de-0.15", 45),
        M("es", "Spanish", "vosk-model-small-es-0.42", 39),
        M("it", "Italian", "vosk-model-small-it-0.22", 48),
        M("pt", "Portuguese", "vosk-model-small-pt-0.3", 31),
        M("nl", "Dutch", "vosk-model-small-nl-0.22", 39),
        M("ru", "Russian", "vosk-model-small-ru-0.22", 45),
        M("uk", "Ukrainian", "vosk-model-small-uk-v3-nano", 73),
        M("pl", "Polish", "vosk-model-small-pl-0.22", 50),
        M("cs", "Czech", "vosk-model-small-cs-0.4-rhasspy", 44),
        M("tr", "Turkish", "vosk-model-small-tr-0.3", 35),
        M("ca", "Catalan", "vosk-model-small-ca-0.4", 42),
        M("sv", "Swedish", "vosk-model-small-sv-rhasspy-0.15", 289),
        M("eo", "Esperanto", "vosk-model-small-eo-0.42", 42),
        M("fa", "Farsi", "vosk-model-small-fa-0.42", 53),
        M("hi", "Hindi", "vosk-model-small-hi-0.22", 42),
        M("cn", "Chinese", "vosk-model-small-cn-0.22", 42),
        M("ja", "Japanese", "vosk-model-small-ja-0.22", 48),
        M("ko", "Korean", "vosk-model-small-ko-0.22", 82),
        M("vn", "Vietnamese", "vosk-model-small-vn-0.4", 32),
        M("kz", "Kazakh", "vosk-model-small-kz-0.42", 58),
        M("uz", "Uzbek", "vosk-model-small-uz-0.22", 49),
        M("ka", "Georgian", "vosk-model-small-ka-0.42", 45),
    )
    fun of(code: String): M? = list.firstOrNull { it.code == code }
    private const val BASE = "https://alphacephei.com/vosk/models/"

    /** Per model code: "" not on the phone, "ready", "downloading NN %", "unpacking", "failed: …". */
    val state = MutableStateFlow<Map<String, String>>(emptyMap())

    fun dir(c: Context, m: M) = File(c.filesDir, "vosk/" + m.name)
    /** The model is on the phone and complete (its "am" or "conf" folder and the "ready" mark). */
    fun ready(c: Context, code: String): Boolean = of(code)?.let { m -> File(dir(c, m), ".ready").exists() } ?: false
    fun stateOf(c: Context, code: String): String = state.value[code] ?: if (ready(c, code)) "ready" else ""
    private fun set(code: String, v: String) { state.value = state.value + (code to v) }

    /** Downloads and unpacks [code]'s model (in the background, by hand). */
    fun download(c: Context, code: String) {
        val m = of(code) ?: return
        if (stateOf(c, code).startsWith("downloading") || stateOf(c, code) == "unpacking") return
        set(code, "downloading 0 %")
        Thread {
            val tmp = File(c.cacheDir, m.name + ".zip")
            try {
                val req = okhttp3.Request.Builder().url(BASE + m.name + ".zip").header("User-Agent", app.prj007.sources.Net.UA).build()
                app.prj007.sources.Net.client(120, 20).newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw Exception("the server answered ${r.code}")
                    val body = r.body ?: throw Exception("nothing came")
                    val total = body.contentLength().takeIf { it > 0 } ?: (m.mb * 1_000_000L)
                    body.byteStream().use { inp -> tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024); var n: Int; var got = 0L; var shown = -1
                        while (inp.read(buf).also { n = it } > 0) {
                            out.write(buf, 0, n); got += n
                            val pct = (got * 100 / total).toInt().coerceIn(0, 99)
                            if (pct != shown) { shown = pct; set(code, "downloading $pct %") }
                        }
                    } }
                }
                set(code, "unpacking")
                val dest = dir(c, m); dest.deleteRecursively(); dest.mkdirs()
                java.util.zip.ZipInputStream(tmp.inputStream().buffered()).use { z ->
                    var e = z.nextEntry
                    while (e != null) {
                        // The zip holds one folder named as the model: its content goes straight into dest.
                        val rel = e.name.substringAfter('/', "")
                        if (rel.isNotEmpty() && !rel.contains("..")) {
                            val f = File(dest, rel)
                            if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { z.copyTo(it) } }
                        }
                        e = z.nextEntry
                    }
                }
                if (!File(dest, "am").exists() && !File(dest, "conf").exists()) throw Exception("the model's files weren't in the download")
                File(dest, ".ready").writeText(m.name)
                set(code, "ready")
                log(true, "${m.label} model downloaded (${m.name})")
            } catch (e: Throwable) {
                set(code, "failed: " + (e.message ?: e.javaClass.simpleName))
                log(false, "${m.label} model: " + (e.message ?: e.javaClass.simpleName))
            } finally { tmp.delete() }
        }.apply { name = "prj007-vosk-dl"; isDaemon = true }.start()
    }

    fun delete(c: Context, code: String) {
        val m = of(code) ?: return
        dir(c, m).deleteRecursively(); set(code, "")
    }

    fun log(ok: Boolean, msg: String) {
        try { app.prj007.data.ServerLog.log(PlayerController.SYNC_LOG, "words", "", "", ok, msg) } catch (_: Exception) {}
    }
}

/** A word heard: its time in the video (ms), its letters (normalised), how sure the recogniser was (0…1). */
class HeardWord(val t: Long, val w: String, val conf: Float)

/**
 * Feeds one reader's sound to Vosk. Not thread-safe: only from the read-ahead's thread. [onWord] gets each word heard.
 * Built only once a model is on the phone; any failure (library, model) leaves it switched off ([ok] false).
 */
class WordReader(modelDir: File, private val onWord: (HeardWord) -> Unit) {
    private var model: org.vosk.Model? = null
    private var rec: org.vosk.Recognizer? = null
    var ok = false
        private set
    init {
        try {
            try { org.vosk.LibVosk.setLogLevel(org.vosk.LogLevel.WARNINGS) } catch (_: Throwable) {}
            val m = org.vosk.Model(modelDir.absolutePath)
            val r = org.vosk.Recognizer(m, 16000f)
            r.setWords(true)
            model = m; rec = r; ok = true
        } catch (e: Throwable) {
            VoskModels.log(false, "word recognition could not start: " + (e.message ?: e.javaClass.simpleName))
        }
    }
    // Down to 16 kHz: two low-pass stages (~6.5 kHz), then one sample every sr / 16000 (linear in between).
    private var sr = 0; private var step = 1.0; private var pos = 0.0
    private var a = 0f; private var l1 = 0f; private var l2 = 0f; private var prev = 0f
    private val buf = ShortArray(4000); private var n = 0
    /** Video time (ms) of the recogniser's 0: the first sample fed since the last [reset]. */
    private var baseMs = Long.MIN_VALUE
    private var fed = 0L

    /** One mono sample (−1…1) at [tUs] of the video's time. */
    fun feed(x: Float, rate: Int, tUs: Long) {
        if (!ok) return
        if (rate != sr) {
            sr = rate; step = rate / 16000.0; pos = 0.0
            a = (1f - kotlin.math.exp(-2f * Math.PI.toFloat() * 6500f / rate)).coerceIn(0.01f, 1f)
        }
        l1 += a * (x - l1); l2 += a * (l1 - l2)
        if (baseMs == Long.MIN_VALUE) { baseMs = tUs / 1000; fed = 0 }
        pos += 1.0
        while (pos >= step) {
            pos -= step
            val fr = (1.0 - pos / step).toFloat()
            val y = prev + (l2 - prev) * fr
            buf[n++] = (y * 32767f).toInt().coerceIn(-32768, 32767).toShort()
            fed++
            if (n == buf.size) flushBuf()
        }
        prev = l2
    }

    private fun flushBuf() {
        val r = rec ?: return
        try { if (r.acceptWaveForm(buf, n)) words(r.result) } catch (_: Throwable) { ok = false }
        n = 0
    }

    private fun words(json: String) {
        try {
            val arr = org.json.JSONObject(json).optJSONArray("result") ?: return
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val w = WordSync.norm(o.optString("word"))
                if (w.isEmpty()) continue
                onWord(HeardWord(baseMs + Math.round(o.optDouble("start") * 1000), w, o.optDouble("conf", 1.0).toFloat()))
            }
        } catch (_: Exception) {}
    }

    /** A jump (seek): what was heard so far is finished, the times start again from the next sample. */
    fun reset() {
        val r = rec
        if (r != null && ok) try { if (n > 0) { r.acceptWaveForm(buf, n) }; words(r.finalResult); r.reset() } catch (_: Throwable) {}
        n = 0; baseMs = Long.MIN_VALUE; l1 = 0f; l2 = 0f; prev = 0f; pos = 0.0
    }

    fun close() {
        reset()
        try { rec?.close() } catch (_: Throwable) {}
        try { model?.close() } catch (_: Throwable) {}
        rec = null; model = null; ok = false
    }
}

object WordSync {
    /** Lower case, no accents, letters and digits only ("Don't" → "dont"). */
    fun norm(s: String): String {
        val d = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        val b = StringBuilder(d.length)
        for (ch in d) if (Character.isLetterOrDigit(ch)) b.append(ch)
        return b.toString()
    }

    /** [k]: video time = subtitle time × k + [d]; [anchors] pairs found, [inliers] on the line; [sure] when clear. */
    class Fit(val k: Double, val d: Long, val anchors: Int, val inliers: Int, val heard: Int, val sure: Boolean)

    /** Frame-rate stretches a subtitle may carry (video time = subtitle time × k): k snaps to one when close. */
    private val KNOWN = doubleArrayOf(1.0, 23.976 / 25.0, 24.0 / 25.0, 25.0 / 23.976, 25.0 / 24.0, 23.976 / 24.0, 24.0 / 23.976)

    /**
     * The subtitle's [cues] (its own times, unstretched) against the [heard] words. Every pair of words heard one after
     * the other (within 2 s) that the subtitle also has one after the other gives an anchor; rare single words (at most
     * twice in the subtitle, 5 letters or more) too. The line through most anchors (within 0.8 s) is the answer.
     */
    fun match(cues: List<Subs007.Cue>, heard: List<HeardWord>): Fit? {
        // The subtitle's words, each with its own time (spread evenly over its line).
        val sw = ArrayList<Pair<String, Long>>()
        for (c in cues) {
            val toks = AutoSubSync.spoken(c.text).split(' ', '\n', '-', '—', '…').map { norm(it) }.filter { it.isNotEmpty() }
            if (toks.isEmpty()) continue
            val len = (c.end - c.start).coerceAtLeast(300L)
            toks.forEachIndexed { i, w -> sw.add(w to c.start + len * (2 * i + 1) / (2 * toks.size)) }
        }
        if (sw.size < 20) return null
        val pairs = HashMap<String, MutableList<Long>>()
        val count = HashMap<String, Int>()
        for (i in sw.indices) {
            count[sw[i].first] = (count[sw[i].first] ?: 0) + 1
            if (i + 1 < sw.size) pairs.getOrPut(sw[i].first + " " + sw[i + 1].first) { ArrayList() }.add(sw[i].second)
        }
        val single = HashMap<String, MutableList<Long>>()
        for ((w, s) in sw) if (w.length >= 5 && (count[w] ?: 0) <= 2) single.getOrPut(w) { ArrayList() }.add(s)
        val hw = heard.filter { it.conf >= 0.5f }.sortedBy { it.t }
        if (hw.size < 15) return null
        // Anchors: (subtitle time, video time).
        val an = ArrayList<LongArray>()
        for (i in hw.indices) {
            val a = hw[i]
            if (i + 1 < hw.size && hw[i + 1].t - a.t <= 2000L) {
                pairs[a.w + " " + hw[i + 1].w]?.let { l -> if (l.size <= 3) l.forEach { s -> an.add(longArrayOf(s, a.t)) } }
            }
            single[a.w]?.forEach { s -> an.add(longArrayOf(s, a.t)) }
        }
        if (an.size < 8) return Fit(1.0, 0, an.size, 0, hw.size, false)
        val rnd = java.util.Random(7)
        fun inl(k: Double, d: Double): Int { var c = 0; for (p in an) if (kotlin.math.abs(p[1] - (k * p[0] + d)) <= 800.0) c++; return c }
        var bk = 1.0; var bd = 0.0; var bn = 0
        // Offset only (k = 1): every anchor's own offset tried.
        for (p in an) { val d = (p[1] - p[0]).toDouble(); val c = inl(1.0, d); if (c > bn) { bn = c; bk = 1.0; bd = d } }
        // A stretch too: two anchors at least a minute apart (subtitle time) give a line.
        repeat(minOf(600, an.size * an.size)) {
            val p = an[rnd.nextInt(an.size)]; val q = an[rnd.nextInt(an.size)]
            val ds = (q[0] - p[0]).toDouble()
            if (kotlin.math.abs(ds) < 60_000.0) return@repeat
            val k = (q[1] - p[1]) / ds
            if (k < 0.93 || k > 1.07) return@repeat
            val d = p[1] - k * p[0]
            val c = inl(k, d)
            if (c > bn + 2) { bn = c; bk = k; bd = d }
        }
        // Refined on its anchors (least squares), the stretch snapped to a frame-rate one when within 0.4 %.
        val ins = an.filter { kotlin.math.abs(it[1] - (bk * it[0] + bd)) <= 800.0 }
        if (ins.size >= 2) {
            val ms = ins.map { it[0].toDouble() }.average(); val mt = ins.map { it[1].toDouble() }.average()
            var sxy = 0.0; var sxx = 0.0
            for (p in ins) { sxy += (p[0] - ms) * (p[1] - mt); sxx += (p[0] - ms) * (p[0] - ms) }
            var k = if (sxx > 3.6e9) sxy / sxx else bk           // a stretch only over a minute of subtitle or more
            KNOWN.minByOrNull { kotlin.math.abs(it - k) }?.let { if (kotlin.math.abs(it - k) < 0.004) k = it }
            val d = ins.map { it[1] - k * it[0] }.sorted()[ins.size / 2]
            bk = k; bd = d
        }
        val n = inl(bk, bd)
        // Clear: 10 anchors or more on the line, and a fair share of all of them (chance pairs scatter).
        val sure = n >= 10 && n * 4 >= an.size
        return Fit(bk, Math.round(bd), an.size, n, hw.size, sure)
    }
}
