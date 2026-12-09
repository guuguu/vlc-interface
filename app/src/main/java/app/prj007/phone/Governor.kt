package app.prj007.phone

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager

/**
 * Phone capabilities (2026-12-08 23:39 / 2026-12-09 00:06): how much background work prj007 may do on this phone, now.
 *
 *  - The phone's class (LOW / MID / HIGH, from the evaluation done at installation and at every update) sets how many
 *    background jobs may run at once (indexing, queue-length look-ups — one of a kind at a time in any case), how many
 *    songs a ReplayGain scan decodes together, how many folders indexing reads together, how many covers are looked
 *    up together, and how big covers are kept in memory.
 *  - Background work (ReplayGain scans, indexing, cover search, length look-ups) waits while the phone is hot (over
 *    40 °C), while the battery is under 20 % and not charging, and while Android's Battery Saver is on.
 *  - Battery Saver: the visualisations draw at 30 frames a second, songs aren't cached ahead.
 *  - Screen off: nothing is fed to the visualisations (they don't draw anyway).
 * Everything here is read from cached values: cheap to ask from any thread, any number of times.
 */
object Governor {
    enum class Cls { LOW, MID, HIGH }
    @Volatile var cls = Cls.MID
    @Volatile var screenOn = true
        private set
    // 2026-12-09 00:28 (old rule: prj007 is never woken by a system event, only by your alarms and timers): no manifest
    // receiver, no scheduled job; battery, temperature and Battery Saver aren't followed by a listener either (the battery
    // broadcast comes often) — they're read when the app asks, at most every 30 s, from Android's last battery notice.
    // The only listener is screen on / off, and it lives only while the app runs.
    val saver: Boolean get() { refresh(); return saverV }
    val tempC: Float get() { refresh(); return tempV }
    val level: Int get() { refresh(); return levelV }
    val charging: Boolean get() { refresh(); return chargingV }
    @Volatile private var saverV = false
    @Volatile private var tempV = 0f
    @Volatile private var levelV = 100
    @Volatile private var chargingV = false
    @Volatile private var readAt = 0L
    @Volatile private var lowRam = false
    private var started = false
    private var appCtx: Context? = null

    private fun refresh() {
        val now = android.os.SystemClock.uptimeMillis()
        if (readAt != 0L && now - readAt < 30_000) return
        readAt = now
        val c = appCtx ?: return
        try { c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { battery(it) } } catch (_: Exception) {}
        saverV = try { c.getSystemService(PowerManager::class.java).isPowerSaveMode } catch (_: Exception) { false }
    }

    fun init(ctx: Context) {
        if (started) return
        started = true
        val ac = ctx.applicationContext
        appCtx = ac
        val pm = ac.getSystemService(PowerManager::class.java)
        screenOn = try { pm.isInteractive } catch (_: Exception) { true }
        lowRam = try { PhoneCaps.totalRamMb(ac) <= 4_200 } catch (_: Exception) { false }
        PhoneCaps.loadClass(ac)?.let { cls = it }
        val f = IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                when (i.action) {
                    Intent.ACTION_SCREEN_ON -> screenOn = true
                    Intent.ACTION_SCREEN_OFF -> screenOn = false
                }
            }
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) ac.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED) else ac.registerReceiver(r, f)
        } catch (_: Exception) {}
    }

    private fun battery(i: Intent) {
        val l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1); val sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (l >= 0 && sc > 0) levelV = l * 100 / sc
        tempV = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        chargingV = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
    }

    /** Settings → Phone capabilities → "Automatic profile" (2026-12-09 00:22): off = none of the adapting below — the
     *  limits prj007 had before (as for a strong phone), no waiting for heat / battery / Battery Saver, no evaluation by
     *  itself after an update (only "Evaluate again"). The measurements and the advice stay. */
    fun auto(): Boolean = try { app.prj007.App.instance.store.current.settings.autoProfile } catch (_: Throwable) { true }
    /**
     * The level the limits below use now (2026-12-09 00:31 / 00:34): the phone's class, moved by its state at the moment a
     * job or a file starts — one step up while charging and cool (under 35 °C), one step down at 35–40 °C (over 40 °C
     * background work waits), one step down with the battery under 30 % and not charging (under 20 % it waits). Never
     * below LOW nor above HIGH. The screen being off changes nothing here (it only stops what draws — 00:34). Work
     * already running is never cut: the new level applies from its next file.
     */
    internal fun eff(): Cls {
        if (!auto()) return Cls.HIGH
        var l = cls.ordinal
        val t = tempC
        if (charging && t < 35f) l++
        if (t >= 35f) l--
        if (level < 30 && !charging) l--
        return Cls.values()[l.coerceIn(0, 2)]
    }

    /** A song or station from the NAS (or any network song) is playing: background network work goes one at a time. */
    fun netPlaying(): Boolean = try {
        val s = app.prj007.App.instance.player.state.value; val u = s.item?.uri ?: ""
        s.isPlaying && u.contains("://") && !u.startsWith("content://") && !u.startsWith("file://") && s.item?.isRadio != true
    } catch (_: Throwable) { false }

    /** Why background work waits now ("" = it may run). */
    fun holdReason(): String = if (!auto()) "" else when {
        tempC >= 40f -> "the phone is hot (%.0f °C)".format(tempC)
        level < 20 && !charging -> "battery under 20 % and not charging"
        saver -> "Battery Saver is on"
        else -> ""
    }

    /** Waits (on a background coroutine) until background work may run; [onWait] gets the reason once while waiting. */
    suspend fun waitOk(onWait: (String) -> Unit = {}) {
        var told = false
        while (true) {
            val why = holdReason()
            if (why.isEmpty()) return
            if (!told) { told = true; onWait(why) }
            kotlinx.coroutines.delay(30_000)
        }
    }

    /** Same, for plain background threads. */
    fun waitOkBlocking() {
        while (holdReason().isNotEmpty()) try { Thread.sleep(30_000) } catch (_: InterruptedException) { return }
    }

    /** Background jobs at once (indexing runs, queue-length look-ups; ReplayGain scans have their own rules); the limit
     *  follows the class and the switch at once (no restart needed). A job waiting for its turn looks again every 0.5 s. */
    object jobs {
        private val running = java.util.concurrent.atomic.AtomicInteger(0)
        fun limit(): Int = if (!Governor.auto()) 8 else if (Governor.netPlaying()) 1 else when (Governor.eff()) { Cls.LOW -> 1; Cls.MID -> 2; Cls.HIGH -> 3 }
        suspend fun acquire() {
            while (true) {
                val r = running.get()
                if (r < limit() && running.compareAndSet(r, r + 1)) return
                kotlinx.coroutines.delay(500)
            }
        }
        fun release() { running.updateAndGet { maxOf(0, it - 1) } }
    }
    /** Songs a ReplayGain scan decodes together, at most. */
    fun rgDecoders(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        if (auto() && netPlaying()) return 1
        return when (eff()) { Cls.LOW -> 1; Cls.MID -> minOf(2, maxOf(1, cores - 1)); Cls.HIGH -> minOf(4, maxOf(1, cores - 1)) }
    }
    /** Folders indexing reads together. */
    fun indexDirs(): Int = if (auto() && netPlaying()) 2 else when (eff()) { Cls.LOW -> 2; Cls.MID -> 4; Cls.HIGH -> 8 }
    /** Covers looked up together. */
    fun coverParallel(): Int = when (eff()) { Cls.LOW -> 2; Cls.MID -> 4; Cls.HIGH -> 6 }
    /** Covers kept in memory: longest side in pixels, and the memory kept for them. */
    fun coverMaxPx(): Int = if (auto() && (lowRam || cls == Cls.LOW)) 1024 else 2048
    fun coverCacheBytes(): Int = if (auto() && (lowRam || cls == Cls.LOW)) 8 * 1024 * 1024 else 24 * 1024 * 1024
    /** Frames a second the visualisations may draw (0 = as the screen goes). */
    fun visFpsCap(): Int = if (saver && auto()) 30 else 0
    /** Songs may be cached ahead now (not under Battery Saver while the automatic profile is on). */
    fun cacheAheadOk(): Boolean = !(saver && auto())
    /** NAS song lengths may be looked up now (Wi-Fi or charging while the automatic profile is on). */
    fun netLookupsOk(): Boolean = !auto() || charging || !app.prj007.player.NetGuard.cellular.value
}
