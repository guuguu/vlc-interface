package app.prj007.phone

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.view.Display
import app.prj007.App
import app.prj007.data.ServerLog
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Phone capabilities (2026-12-08 23:39 – 2026-12-09 00:06): what this phone can do for prj007, measured.
 *
 * At installation and at every update (and on "Evaluate again"), once the app is opened, ~20 s at the lowest priority:
 *  - the phone's facts: CPU cores and their speeds, its chip, RAM (total, free, Android's low-RAM flag), Android's own
 *    media performance class, the screen (size, refresh rates, HDR, OLED or LCD — guessed, then confirmed by you),
 *    the battery (size, health, charge cycles where Android gives them, temperature);
 *  - real work timed on this phone: engine007's sound chain on 10 s of sound with every band and the treble working,
 *    a phone song decoded for 10 s, a plain CPU loop;
 *  - the class (LOW / MID / HIGH) that sets how much background work the app does at once ([Governor]).
 * Visualisation styles: those added since the last evaluation are noted as new — measured the first time they show
 * ([PowerProfile]) — and the evaluation runs again at the next launch.
 */
object PhoneCaps {
    private fun file(ctx: Context) = File(ctx.filesDir, "phone-caps.json")
    val state = MutableStateFlow<JSONObject?>(null)
    val running = MutableStateFlow("")
    @Volatile private var due = ""
    @Volatile private var ranThisRun = false

    fun totalRamMb(ctx: Context): Long = ActivityManager.MemoryInfo().also { ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.totalMem / 1_048_576L

    fun loadClass(ctx: Context): Governor.Cls? = try { read(ctx)?.optString("cls")?.let { Governor.Cls.valueOf(it) } } catch (_: Exception) { null }

    private fun read(ctx: Context): JSONObject? = try { file(ctx).takeIf { it.isFile }?.let { JSONObject(it.readText()) } } catch (_: Exception) { null }

    /** App start: decides whether an evaluation is due (installed / updated / new visualisation styles). */
    fun onAppStart(ctx: Context, updated: Boolean) {
        val o = read(ctx)
        state.value = o
        val seen = o?.optJSONArray("visSeen")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
        val newVis = app.prj007.ui.VIS_STYLES.map { it.first }.filter { it !in seen }
        due = when {
            o == null -> "first start after installing"
            updated -> "app updated"
            newVis.isNotEmpty() && o.has("visSeen") -> "new visualisation styles"
            else -> ""
        }
    }

    /** The screen is open: a due evaluation starts 20 s later, in the background. */
    fun runIfDue(ctx: Context) {
        if (due.isEmpty() || ranThisRun || !Governor.auto()) return          // automatic profile off: only by hand
        ranThisRun = true
        val why = due
        val app = ctx.applicationContext
        Thread({ try { Thread.sleep(20_000) } catch (_: Exception) {}; evaluate(app, why) }, "prj007-caps").apply { isDaemon = true }.start()
    }

    /** "Evaluate again". */
    fun evaluateNow(ctx: Context) {
        if (running.value.isNotEmpty()) return
        val app = ctx.applicationContext
        Thread({ evaluate(app, "asked from Phone capabilities") }, "prj007-caps").apply { isDaemon = true }.start()
    }

    @Synchronized
    private fun evaluate(ctx: Context, why: String) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_LOWEST)
        running.value = "Reading the phone…"
        val old = read(ctx)
        val o = JSONObject().put("at", System.currentTimeMillis()).put("why", why).put("version", App.VERSION)
        try {
            // ---- CPU ----
            val cores = Runtime.getRuntime().availableProcessors()
            val freqs = (0 until cores).mapNotNull { i -> try { File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").readText().trim().toLong() / 1000 } catch (_: Exception) { null } }
            o.put("cores", cores).put("freqs", JSONArray(freqs.groupingBy { it }.eachCount().toSortedMap(compareByDescending { it }).map { (f, n) -> "$n × ${f} MHz" }))
            o.put("model", Build.MANUFACTURER + " " + Build.MODEL).put("android", Build.VERSION.RELEASE)
            if (Build.VERSION.SDK_INT >= 31) {
                o.put("soc", (Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL).trim())
                o.put("perfClass", Build.VERSION.MEDIA_PERFORMANCE_CLASS)
            }
            // ---- RAM ----
            val am = ctx.getSystemService(ActivityManager::class.java)
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            o.put("ramMb", mi.totalMem / 1_048_576L).put("ramFreeMb", mi.availMem / 1_048_576L).put("lowRam", am.isLowRamDevice).put("heapMb", am.memoryClass)
            // ---- display ----
            display(ctx, o)
            // ---- battery ----
            battery(ctx, o)
            // ---- the model's published details (Wikipedia), Wi-Fi only (2026-12-09 00:18 / 00:20) ----
            // Transparent: used only to complete what the phone itself couldn't tell (screen type, battery size, chip),
            // never shown on its own and never over a value read on the phone — and looked up only when one is missing.
            val gaps = o.optString("oledGuess") == "unknown" || !o.has("mAh") || o.optString("soc").isBlank()
            if (gaps) {
                if (!app.prj007.player.NetGuard.cellular.value) {
                    running.value = "Completing the phone's details…"
                    try { online(o) } catch (_: Exception) {}
                }
                if (!o.has("online")) old?.optJSONObject("online")?.let { o.put("online", it) }
                o.optJSONObject("online")?.let { w ->
                    if (o.optString("oledGuess") == "unknown") w.optString("oled").takeIf { it == "oled" || it == "lcd" }?.let { o.put("oledGuess", it) }
                    if (!o.has("mAh")) Regex("(\\d{4,5})\\s*mAh", RegexOption.IGNORE_CASE).find(w.optString("battery"))?.let { o.put("mAh", it.groupValues[1].toInt()) }
                    if (o.optString("soc").isBlank()) w.optString("soc").substringBefore(';').substringBefore('(').trim().takeIf { it.isNotEmpty() }?.let { o.put("soc", it.take(60)) }
                }
            }
            // ---- work timed on this phone ----
            running.value = "Timing the sound chain…"
            o.put("dspPct", dspBench())
            running.value = "Timing a song's decoding…"
            decodeBench(o)
            running.value = "Timing the processor…"
            o.put("cpuMs", cpuBench())
            // ---- class ----
            val ram = mi.totalMem / 1_048_576L
            val dsp = o.optDouble("dspPct", 5.0)
            val perf = o.optInt("perfClass", 0)
            val cls = when {
                am.isLowRamDevice || ram <= 3_300 || cores <= 4 || dsp > 8.0 -> Governor.Cls.LOW
                perf >= 31 || (ram >= 5_800 && cores >= 8 && dsp < 3.0) -> Governor.Cls.HIGH
                else -> Governor.Cls.MID
            }
            o.put("cls", cls.name)
            Governor.cls = cls
            // ---- visualisation styles ----
            val seen = old?.optJSONArray("visSeen")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
            val all = app.prj007.ui.VIS_STYLES.map { it.first }
            o.put("visNew", JSONArray(if (old?.has("visSeen") == true) all.filter { it !in seen } else emptyList()))
            o.put("visSeen", JSONArray(all))
            // Kept from before: the NAS speed test and your answer about the screen.
            old?.optJSONObject("nas")?.let { o.put("nas", it) }
            val t = File(file(ctx).path + ".tmp"); t.writeText(o.toString()); t.renameTo(file(ctx))
            state.value = o
            ServerLog.log("player", "phone", "", "", true, "Phone capabilities evaluated ($why): class $cls · ${o.optString("model")} · $cores cores · " +
                "%.1f GB RAM".format(java.util.Locale.US, ram / 1024.0) + " · sound chain %.1f %% of a core".format(java.util.Locale.US, dsp) +
                (if (o.has("decodeX")) " · decoding ×%.0f real time".format(java.util.Locale.US, o.optDouble("decodeX")) else ""))
        } catch (e: Throwable) {
            ServerLog.log("player", "phone", "", "", false, "Phone capabilities: evaluation failed (${e.message ?: e.javaClass.simpleName})")
        } finally { running.value = "" }
    }

    private fun display(ctx: Context, o: JSONObject) {
        val d = ctx.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY) ?: return
        val modes = d.supportedModes
        val maxHz = modes.maxOfOrNull { it.refreshRate } ?: d.refreshRate
        o.put("hzMax", Math.round(maxHz)).put("hzNow", Math.round(d.refreshRate))
        d.mode?.let { o.put("px", "${it.physicalWidth} × ${it.physicalHeight}") }
        @Suppress("DEPRECATION")
        val hdr = try { d.hdrCapabilities?.supportedHdrTypes?.toList() ?: emptyList() } catch (_: Exception) { emptyList() }
        o.put("hdr", hdr.isNotEmpty())
        // Android never says OLED or LCD: guessed from the model and the screen's abilities, then asked once.
        val m = Build.MODEL.uppercase(); val mf = Build.MANUFACTURER.lowercase()
        val oled = when {
            mf == "samsung" && Regex("^SM-(S|N|F|G9|A[3-9]|M[3-5]|E[5-6])").containsMatchIn(m) -> true
            mf == "google" && m.contains("PIXEL") -> true
            mf == "oneplus" -> true
            hdr.isNotEmpty() && maxHz >= 89f -> true
            else -> null
        }
        o.put("oledGuess", oled?.let { if (it) "oled" else "lcd" } ?: "unknown")
    }

    private fun battery(ctx: Context, o: JSONObject) {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val ch = PowerProfile.chargeUAh(bm)
        // Size from the charge counter (older phones may not have one: then on line, else unknown); nonsense values left out.
        if (ch > 0 && lvl in 10..100) (ch * 100 / lvl / 1000).takeIf { it in 1_000..25_000 }?.let { o.put("mAh", it) }
        o.put("health", when (i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "good"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "overheating"; BatteryManager.BATTERY_HEALTH_DEAD -> "worn out"
            BatteryManager.BATTERY_HEALTH_COLD -> "cold"; BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "over voltage"; else -> "not given"
        })
        if (Build.VERSION.SDK_INT >= 34) i.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1).takeIf { it >= 0 }?.let { o.put("cycles", it) }
        o.put("tempC", i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0)
    }

    /** engine007's sound chain, all ten bands and the treble working, on 10 s of stereo 44.1 kHz: % of one core. */
    private fun dspBench(): Double {
        val d = app.prj007.player.AppDsp()
        d.visOn = false
        d.configure(44_100, 2, androidx.media3.common.C.ENCODING_PCM_16BIT)
        d.treble(false, 4000f, 0.7f)
        d.set(1f, 1f, false, FloatArray(11) { if (it < 10) -3f + it * 0.5f else 2f })
        val frames = 4096
        val inp = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        val out = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        val rnd = java.util.Random(7)
        for (k in 0 until frames * 2) inp.putShort((rnd.nextGaussian() * 6000).toInt().coerceIn(-32768, 32767).toShort())
        val blocks = 44_100 * 10 / frames
        var pts = 0L
        repeat(3) { inp.rewind(); out.clear(); d.process(inp, out, pts) }          // warm-up (filters settle, code compiled)
        val t0 = System.nanoTime()
        for (b in 0 until blocks) { inp.rewind(); out.clear(); d.process(inp, out, pts); pts += frames * 1_000_000L / 44_100 }
        val ms = (System.nanoTime() - t0) / 1e6
        return ms / 10_000.0 * 100.0
    }

    /** A phone song from the list decoded for 10 s: how many times faster than real time. */
    private fun decodeBench(o: JSONObject) {
        val items = try { App.instance.player.state.value.queue } catch (_: Throwable) { emptyList() }
        val it = items.firstOrNull { p -> p.isMusic && (p.uri.startsWith("content://") || p.uri.startsWith("file://") || p.uri.startsWith("/")) } ?: return
        val ex = MediaExtractor(); var c: MediaCodec? = null
        try {
            if (it.uri.startsWith("/")) ex.setDataSource(it.uri) else ex.setDataSource(App.instance, Uri.parse(it.uri), null)
            val tr = (0 until ex.trackCount).firstOrNull { k -> ex.getTrackFormat(k).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return
            ex.selectTrack(tr)
            val f = ex.getTrackFormat(tr)
            val codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!); c = codec
            codec.configure(f, null, null, 0); codec.start()
            val info = MediaCodec.BufferInfo()
            var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1); var bytes = 2
            var frames = 0L; var inDone = false
            val t0 = System.nanoTime()
            while (frames < rate * 10L && System.nanoTime() - t0 < 8_000_000_000L) {
                if (!inDone) {
                    val ii = codec.dequeueInputBuffer(2_000)
                    if (ii >= 0) {
                        val sz = ex.readSampleData(codec.getInputBuffer(ii)!!, 0)
                        if (sz < 0) { codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { codec.queueInputBuffer(ii, 0, sz, ex.sampleTime.coerceAtLeast(0), 0); ex.advance() }
                    }
                }
                val oi = codec.dequeueOutputBuffer(info, 2_000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = codec.outputFormat
                    rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    bytes = if (of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                } else if (oi >= 0) {
                    frames += info.size / (bytes * ch)
                    codec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            val sec = (System.nanoTime() - t0) / 1e9
            if (frames > rate && sec > 0) o.put("decodeX", frames.toDouble() / rate / sec).put("decodeOf", it.ext.uppercase().ifEmpty { "song" } + " · " + rate / 1000.0 + " kHz")
        } catch (_: Exception) {
        } finally { try { c?.stop() } catch (_: Exception) {}; try { c?.release() } catch (_: Exception) {}; try { ex.release() } catch (_: Exception) {} }
    }

    /** A plain processor loop on one core: milliseconds (lower = faster). */
    private fun cpuBench(): Long {
        var x = 1.0001; var y = 0.0
        val t0 = System.nanoTime()
        for (i in 0 until 20_000_000) { x = x * 1.0000001 + 0.0000001; y += x * 0.5 }
        val ms = (System.nanoTime() - t0) / 1_000_000
        if (y == 42.0) println(y)          // keeps the loop from being thrown away
        return ms
    }

    // ---------- the model on line (2026-12-09 00:18) ----------

    /**
     * The phone model's published details: Wikipedia is searched for the model number (e.g. SM-A566B), and a page found
     * is used only if it names that model; its summary box gives the display (OLED / LCD, refresh rate), battery, chip and
     * memory. Kept with the evaluation; the display type found there replaces the app's guess (your own choice still
     * wins). Wi-Fi only; one search and at most three page reads, at the evaluation. Nothing is sent but the model number.
     */
    private fun online(o: JSONObject) {
        val model = Build.MODEL.trim()
        if (model.length < 3) return
        val http = okhttp3.OkHttpClient.Builder().connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build()
        val ua = "prj007/${App.VERSION} ( https://github.com/guuguu/vlc-interface )"
        fun get(url: String): String? = http.newCall(okhttp3.Request.Builder().url(url).header("User-Agent", ua).build()).execute()
            .use { r -> if (r.isSuccessful) r.body?.string() else null }
        val q = java.net.URLEncoder.encode("\"" + model + "\"", "UTF-8")
        val hits = JSONObject(get("https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=3&srsearch=$q") ?: return)
            .optJSONObject("query")?.optJSONArray("search") ?: return
        val base = model.uppercase().let { if (it.length > 7 && it.last().isLetter()) it.dropLast(1) else it }
        for (i in 0 until hits.length()) {
            val title = hits.getJSONObject(i).optString("title")
            val page = get("https://en.wikipedia.org/w/api.php?action=parse&format=json&prop=wikitext&redirects=1&page=" +
                java.net.URLEncoder.encode(title, "UTF-8")) ?: continue
            val wt = JSONObject(page).optJSONObject("parse")?.optJSONObject("wikitext")?.optString("*") ?: continue
            if (!wt.uppercase().contains(base)) continue
            fun field(vararg names: String): String {
                for (n in names) {
                    val m = Regex("\\n\\s*\\|\\s*" + n + "\\s*=\\s*(.*)", RegexOption.IGNORE_CASE).find(wt) ?: continue
                    val v = clean(m.groupValues[1])
                    if (v.isNotBlank()) return v
                }
                return ""
            }
            val disp = field("display", "screen"); val bat = field("battery"); val soc = field("soc", "cpu", "processor"); val mem = field("memory", "ram")
            val d = disp.lowercase()
            val oled = when { "oled" in d -> "oled"; "lcd" in d || "ips" in d || "tft" in d -> "lcd"; else -> "" }
            o.put("online", JSONObject().put("title", title).put("url", "https://en.wikipedia.org/wiki/" + title.replace(' ', '_'))
                .put("display", disp.take(220)).put("battery", bat.take(160)).put("soc", soc.take(160)).put("memory", mem.take(160))
                .put("oled", oled).put("at", System.currentTimeMillis()))
            ServerLog.log("player", "phone", "", "", true, "Phone model on line: $model → \"$title\" (Wikipedia)" +
                if (oled.isNotEmpty()) " · display " + oled.uppercase() else "")
            return
        }
        ServerLog.log("player", "phone", "", "", true, "Phone model on line: nothing found for $model")
    }

    /** Wiki markup to plain text: references, templates (convert kept as "6.7 in"), links, tags. */
    private fun clean(v0: String): String {
        var v = v0.replace(Regex("<ref[^>]*/>"), "").replace(Regex("<ref[^>]*>.*?</ref>"), "")
        v = v.replace(Regex("\\{\\{\\s*convert\\s*\\|([^|}]+)\\|([^|}]+)[^}]*\\}\\}", RegexOption.IGNORE_CASE), "$1 $2")
        repeat(3) { v = v.replace(Regex("\\{\\{[^{}]*\\}\\}"), "") }
        v = v.replace(Regex("\\[\\[(?:[^|\\]]*\\|)?([^\\]]+)\\]\\]"), "$1")
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "; ").replace(Regex("<[^>]+>"), "")
        v = v.replace("'''", "").replace("''", "").replace(Regex("\\s+"), " ")
        return v.trim().trim(';').trim()
    }

    // ---------- NAS speed test (2026-12-08 23:41) ----------

    val nasRunning = MutableStateFlow(false)

    /** Reads up to 20 MB (15 s at most) of a NAS song the way the player reads it, through the VPN when it is up. */
    fun nasSpeedTest(ctx: Context) {
        if (nasRunning.value) return
        nasRunning.value = true
        val app = ctx.applicationContext
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            val res = JSONObject().put("at", System.currentTimeMillis())
            try {
                val t = App.instance.player.nasTestTarget()
                if (t == null) res.put("error", "no NAS song in the list that can be read now")
                else {
                    val (item, url) = t
                    val host = item.uri.substringAfter("://").substringBefore('/').substringAfter('@')
                    res.put("host", host).put("proto", if (item.uri.startsWith("sftp://") || app.prj007.sources.SftpAccess.viaSftp(item) != null) "SFTP" else "SMB")
                        .put("vpn", app.prj007.sources.VpnLink.overVpn(item.uri)).put("file", item.title)
                    val client = okhttp3.OkHttpClient.Builder().readTimeout(15, java.util.concurrent.TimeUnit.SECONDS).build()
                    val t0 = System.nanoTime(); var got = 0L; var firstAt = 0L
                    if (url.startsWith("/")) res.put("error", "the song is on the phone (cached), nothing to test")
                    else client.newCall(okhttp3.Request.Builder().url(url).build()).execute().use { r ->
                        val src = r.body?.byteStream() ?: throw java.io.IOException("no answer")
                        val buf = ByteArray(65_536)
                        while (got < 20L * 1_048_576 && System.nanoTime() - t0 < 15_000_000_000L) {
                            val n = src.read(buf); if (n < 0) break
                            if (firstAt == 0L) firstAt = System.nanoTime()
                            got += n
                        }
                    }
                    val sec = (System.nanoTime() - (if (firstAt > 0) firstAt else t0)) / 1e9
                    if (got > 256 * 1024 && sec > 0) {
                        val mbps = got * 8 / sec / 1e6
                        res.put("mbps", mbps).put("mb", got / 1_048_576.0).put("startMs", (firstAt - t0) / 1_000_000)
                        ServerLog.log(host, "speed test", res.optString("proto"), item.user, true,
                            "Speed test%s: %.1f Mbit/s (%.1f MB in %.1f s, first byte after %d ms)".format(java.util.Locale.US,
                                if (res.optBoolean("vpn")) " over the VPN" else "", mbps, got / 1_048_576.0, sec, (firstAt - t0) / 1_000_000))
                    } else if (!res.has("error")) res.put("error", "too little came in (${got / 1024} KB)")
                }
            } catch (e: Exception) { res.put("error", e.message ?: e.javaClass.simpleName) }
            try {
                val o = read(app) ?: JSONObject()
                o.put("nas", res)
                val f = File(file(app).path + ".tmp"); f.writeText(o.toString()); f.renameTo(file(app))
                state.value = o
            } catch (_: Exception) {}
            nasRunning.value = false
        }, "prj007-nas-test").apply { isDaemon = true }.start()
    }
}
