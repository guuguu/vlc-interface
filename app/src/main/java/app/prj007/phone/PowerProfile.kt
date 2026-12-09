package app.prj007.phone

import android.content.Context
import android.os.BatteryManager
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Transparent profiling (2026-12-08 23:39): while the app runs, every 30 s, what it is doing (a song with the screen
 * off, the player on screen, a visualisation style, the radio, a video …), how much CPU time the app used and how much
 * charge the battery lost meanwhile (not while charging). Kept per kind of use, so Phone capabilities can say what
 * each use costs on this phone — measured, not guessed. One small background thread, at the lowest priority; written
 * to its file every 5 minutes.
 *
 * Battery history: Android doesn't let apps read its own battery history, so the app keeps one from its install: once
 * an hour (while it runs) the level, temperature and charging, and per day the battery drained while the app was
 * running and the part of it while prj007 played.
 */
object PowerProfile {
    class Bucket(var ms: Long = 0, var cpuMs: Long = 0, var uAh: Long = 0, var frames: Long = 0)

    private lateinit var file: File
    private val buckets = HashMap<String, Bucket>()
    private val days = LinkedHashMap<String, LongArray>()        // day → [onBatteryMs, drainUAh, playMs, playUAh]
    private val hours = ArrayList<LongArray>()                   // [time, level, temp×10, charging]
    @Volatile var shown = false                                  // the app on screen (MainActivity resumed)
    @Volatile private var visAt = 0L
    @Volatile private var visName = ""
    @Volatile private var frames = 0L
    private var started = false

    // 2026-12-09 00:15 (no watcher eating battery by itself): it samples only while something plays or the app is on
    // screen; otherwise its thread sleeps on a lock — no timer, no wake-up — until playback starts or the app is opened.
    private val gate = Object()
    @Volatile private var poked = false
    /** Something to measure may have started (the app opened, playback started). */
    fun poke() { synchronized(gate) { poked = true; gate.notifyAll() } }

    /** A visualisation drew a frame ([name] = its style). */
    fun visFrame(name: String) { visAt = SystemClock.uptimeMillis(); visName = name; frames++ }

    fun start(ctx: Context) {
        if (started) return
        started = true
        val app = ctx.applicationContext
        file = File(app.filesDir, "power-profile.json")
        load()
        val bm = app.getSystemService(BatteryManager::class.java)
        // Playback starting wakes it (state changes only — nothing runs while nothing changes).
        try {
            kotlinx.coroutines.MainScope().launch {
                app.prj007.App.instance.player.state.map { it.isPlaying }.distinctUntilChanged().collect { if (it) poke() }
            }
        } catch (_: Throwable) {}
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_LOWEST)
            var tPrev = 0L; var cpuPrev = 0L; var chPrev = Long.MIN_VALUE; var fPrev = 0L; var savedAt = SystemClock.uptimeMillis(); var hourAt = 0L
            var lvlPrev = -1
            while (true) {
                try {
                    val t = SystemClock.uptimeMillis()
                    val cpu = android.os.Process.getElapsedCpuTime()
                    val ch = chargeUAh(bm)
                    val lvl = Governor.level
                    val f = frames
                    val dt = t - tPrev
                    if (tPrev > 0 && dt in 20_000..120_000 && !Governor.charging) {
                        // The charge counter when the phone has one; older phones without it (Android 10 era): the battery
                        // level's 1 % steps × the battery's size (coarser, evens out over time).
                        val drop = if (ch > 0 && chPrev > 0) (chPrev - ch).coerceAtLeast(0)
                            else if (lvlPrev in 1..100 && lvl in 0 until lvlPrev) (lvlPrev - lvl) * capUAh() / 100 else 0L
                        val k = kind()
                        synchronized(buckets) {
                            if (k.isNotEmpty()) buckets.getOrPut(k) { Bucket() }.apply { ms += dt; cpuMs += (cpu - cpuPrev).coerceAtLeast(0); uAh += drop; frames += f - fPrev }
                            val d = days.getOrPut(dayNow()) { LongArray(4) }
                            d[0] += dt; d[1] += drop
                            if (k.isNotEmpty() && !k.startsWith("App open")) { d[2] += dt; d[3] += drop }
                            while (days.size > 30) days.remove(days.keys.first())
                        }
                    }
                    tPrev = t; cpuPrev = cpu; chPrev = ch; fPrev = f; lvlPrev = lvl
                    val wall = System.currentTimeMillis()
                    if (wall - hourAt >= 3_600_000L) {
                        hourAt = wall
                        synchronized(buckets) {
                            hours += longArrayOf(wall, Governor.level.toLong(), (Governor.tempC * 10).toLong(), if (Governor.charging) 1 else 0)
                            while (hours.size > 24 * 14) hours.removeAt(0)
                        }
                    }
                    if (t - savedAt >= 300_000L) { savedAt = t; save() }
                    if (kind().isEmpty()) {
                        // Nothing to measure: saved, then asleep until playback starts or the app is opened.
                        save(); savedAt = SystemClock.uptimeMillis()
                        synchronized(gate) { poked = false; while (!poked) gate.wait() }
                        tPrev = 0L                       // the time asleep isn't counted
                        continue
                    }
                    Thread.sleep(30_000)
                } catch (_: InterruptedException) { return@Thread } catch (_: Throwable) { try { Thread.sleep(30_000) } catch (_: Exception) {} }
            }
        }, "prj007-profile").apply { isDaemon = true }.start()
    }

    /** The battery's charge now in µAh, or -1 when the phone doesn't give it. Some older phones report it in mAh: those
     *  small numbers are scaled up. */
    fun chargeUAh(bm: BatteryManager): Long {
        val c = try { bm.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) } catch (_: Exception) { Long.MIN_VALUE }
        return when { c <= 0L || c == Long.MIN_VALUE -> -1L; c < 100_000L -> c * 1000L; else -> c }
    }

    /** The battery's size in µAh (from Phone capabilities; 4000 mAh until known). */
    private fun capUAh(): Long = (PhoneCaps.state.value?.optLong("mAh", 4000L) ?: 4000L).coerceIn(1000L, 25_000L) * 1000L

    private fun dayNow(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    /** What the app is doing now, as a kind of use ("" = nothing worth counting). */
    private fun kind(): String {
        val s = try { app.prj007.App.instance.player.state.value } catch (_: Throwable) { return "" }
        val item = s.item
        val playing = s.isPlaying && item != null
        val vis = SystemClock.uptimeMillis() - visAt < 3_000
        val what = when {
            !playing -> return if (shown && Governor.screenOn) "App open, nothing playing" else ""
            item!!.isRadio -> "Radio"
            item.isMusic -> "Song"
            else -> return "Video"
        }
        val net = if (item.isRadio) (if (app.prj007.player.NetGuard.cellular.value) " on mobile data" else "")
            else if (item.uri.contains("://") && !item.uri.startsWith("content://") && !item.uri.startsWith("file://")) " from the NAS" else ""
        val where = when {
            !Governor.screenOn -> "screen off"
            vis && shown -> "visualisation: " + visName
            shown -> "player on screen"
            else -> "app in the background"
        }
        return "$what$net · $where"
    }

    /** Kinds of use measured so far: name → bucket copy. */
    fun snapshot(): Map<String, Bucket> = synchronized(buckets) { buckets.mapValues { (_, b) -> Bucket(b.ms, b.cpuMs, b.uAh, b.frames) } }

    /** Per day (newest last): day, time on battery with the app running, drained µAh, time playing, drained while playing. */
    fun daysSnapshot(): List<Pair<String, LongArray>> = synchronized(buckets) { days.map { it.key to it.value.copyOf() } }
    fun hoursSnapshot(): List<LongArray> = synchronized(buckets) { hours.map { it.copyOf() } }

    fun reset() { synchronized(buckets) { buckets.clear() }; save() }

    private fun load() {
        try {
            if (!file.isFile) return
            val o = JSONObject(file.readText())
            o.optJSONObject("buckets")?.let { b -> b.keys().forEach { k -> val a = b.getJSONArray(k); buckets[k] = Bucket(a.getLong(0), a.getLong(1), a.getLong(2), a.optLong(3)) } }
            o.optJSONObject("days")?.let { d -> d.keys().forEach { k -> val a = d.getJSONArray(k); days[k] = LongArray(4) { a.optLong(it) } } }
            o.optJSONArray("hours")?.let { h -> for (i in 0 until h.length()) { val a = h.getJSONArray(i); hours += LongArray(4) { a.optLong(it) } } }
        } catch (_: Exception) {}
    }

    fun save() {
        if (!::file.isInitialized) return
        try {
            val o = JSONObject()
            synchronized(buckets) {
                o.put("buckets", JSONObject().apply { buckets.forEach { (k, b) -> put(k, JSONArray(listOf(b.ms, b.cpuMs, b.uAh, b.frames))) } })
                o.put("days", JSONObject().apply { days.forEach { (k, a) -> put(k, JSONArray(a.toList())) } })
                o.put("hours", JSONArray().apply { hours.forEach { put(JSONArray(it.toList())) } })
            }
            val t = File(file.path + ".tmp"); t.writeText(o.toString()); t.renameTo(file)
        } catch (_: Exception) {}
    }
}
