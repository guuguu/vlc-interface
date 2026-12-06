package app.vlcinterface

import app.vlcinterface.data.CrashLog

import kotlinx.coroutines.launch
import android.app.Application
import android.media.AudioManager
import app.vlcinterface.data.ServerLog
import app.vlcinterface.data.Store
import app.vlcinterface.data.TagCache
import app.vlcinterface.player.MediaCenter
import app.vlcinterface.player.OutputKind
import app.vlcinterface.player.OutputRouter
import app.vlcinterface.player.PlayerController

class App : Application() {
    lateinit var store: Store
        private set
    lateinit var player: PlayerController
        private set
    lateinit var output: OutputRouter
        private set
    /** The output router, or null while the app is still starting (the player is made before it). */
    fun outputOrNull(): OutputRouter? = if (::output.isInitialized) output else null
    lateinit var media: MediaCenter
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Exit switches the playback and ReplayGain services off for Android (see exitApp, 2026-11-29 12:32). 2026-12-06 14:22
        // (Android 12, error log: after Exit the process came back again and again, each time "the playback service started
        // again by Android — closed at once"): they were switched on again here, at ANY start of the process — so the start
        // of the service Android still had pending from before Exit went through, and the app came back. Now they're switched
        // on only right before the app itself starts one (servicesOn: playing, a ReplayGain scan) or the screen opens.
        app.vlcinterface.alarm.TimeChangeReceiver.set(this, true)
        store = Store(this)
        ServerLog.init(this)
        app.vlcinterface.data.CrashLog.init(this)        // crashes now, and why the app ended last time
        // Started again soon after Exit (2026-11-28 03:09): what started it is written to the Player log (Android 15+
        // says why: an alarm, a broadcast, a service, a screen saver …; older phones: just that it started).
        try {
            val exitAt = getSharedPreferences("volkeep", MODE_PRIVATE).getLong("exitAt", 0L)
            if (exitAt > 0 && System.currentTimeMillis() - exitAt < 24 * 3600_000L) {      // the first start within a day of Exit (19:07)
                startedAfterExit = true
                var why = "reason not given by Android before version 15"
                var byHand = false
                if (android.os.Build.VERSION.SDK_INT >= 35) try {
                    val am = getSystemService(android.app.ActivityManager::class.java)
                    am.getHistoricalProcessStartReasons(1).firstOrNull()?.let { r ->
                        byHand = r.reason == 6 || r.reason == 7 || r.reason == 11
                        val names = mapOf(0 to "an alarm", 1 to "a backup", 2 to "the phone starting", 3 to "a broadcast", 4 to "a content provider",
                            5 to "a scheduled job", 6 to "the launcher (opened by hand)", 7 to "recent apps", 8 to "other", 9 to "a push message",
                            10 to "a service", 11 to "an activity being opened")
                        why = "started by " + (names[r.reason] ?: "reason ${r.reason}") +
                            (r.intent?.let { i -> " · " + listOfNotNull(i.action, i.component?.shortClassName).joinToString(" ") } ?: "")
                    }
                } catch (_: Throwable) {}
                // An error entry, so it is in "Collect error logs" (2026-11-28 10:10: the process still seen after Exit).
                // Only an unexpected start is written (13:28: no entry for each start — opened by hand isn't logged).
                if (android.os.Build.VERSION.SDK_INT >= 35 && !byHand) ServerLog.log("player", "start", "", "", false, "App started again ${(System.currentTimeMillis() - exitAt) / 1000} s after Exit — $why")
                // Android 10–14 don't say why (2026-11-28 19:07, Android 12: woken after Exit): the first part of the app
                // that runs after the start tells — an alarm timer (which), a service started again, the screen saver,
                // the screen. Looked at 3 s after the start; the screen opened by hand isn't logged.
                if (android.os.Build.VERSION.SDK_INT < 35) {
                    val secs = (System.currentTimeMillis() - exitAt) / 1000
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        val f = firstEntry
                        // 2026-12-06 18:12 ("installing another app launched the application"): Android 12 starts an app's
                        // process by itself at times (another app installed, the system's own housekeeping) without asking
                        // anything of it — nothing of the app runs, and it closes again. Noted as information, not an error.
                        if (f != null && f != "the screen (opened)") ServerLog.log("player", "start", "", "", false,
                            "App started again $secs s after Exit — first: $f")
                        // 2026-12-06 (Android 12: after Exit the app came back each time a battery level was reached):
                        // started by Android with nothing of the app asking for it, nothing open and nothing playing —
                        // it closes again at once, saying nothing.
                        if (f == null && !uiStarted && !everPlayed && MainActivity.instance == null &&
                            app.vlcinterface.alarm.Alarms.active.isEmpty()) {
                            ServerLog.log("player", "start", "", "", true, "Android started the app's process by itself $secs s after Exit (e.g. another app installed) — nothing of the app was asked for: closed again")
                            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 300)
                        }
                    }, 1_500)
                }
            }
            getSharedPreferences("volkeep", MODE_PRIVATE).edit().remove("exitAt").apply()
        } catch (_: Exception) {}
        app.vlcinterface.data.CrashLog.state = {
            val s = player.state.value
            "Playing: ${s.item?.title ?: "nothing"} (${s.item?.uri ?: ""})\nOutput: " +
                (if (app.vlcinterface.player.NativeAudio.active) "app output" else "libVLC (" + app.vlcinterface.player.NativeAudio.reason + ")") +
                "\nApp version: $VERSION"
        }
        TagCache.init(this)
        try { app.vlcinterface.ui.ScreenOn.load() } catch (_: Exception) {}
        app.vlcinterface.sources.RgStore.init(this)
        app.vlcinterface.player.BatteryGuard.init(this)   // 15 % warning, stop at 10 %
        app.vlcinterface.player.ToneStore.init(this)      // loudness / treble per song
        app.vlcinterface.player.NetGuard.init(this)       // radio: Wi-Fi lost → ask; mobile data counter
        app.vlcinterface.sources.RgScanner.flushPendingSoon(this)   // cached ReplayGain writes left from last time
        app.vlcinterface.sources.CoverArt.init(this)
        app.vlcinterface.sources.NetIndex.init(this)
        app.vlcinterface.sources.RgScanner.restore(this)   // ReplayGain scans left from last time (2026-11-30 20:07)
        // Home-network indexing starts when the app's screen is opened (uiOpened), not when Android starts the process in
        // the background for an alarm, a broadcast or a job (13:20: 149 % CPU in a process nobody had opened).
        // The volume is kept only: after Exit and opened again (within "Reset volume after"), or when the app was restarted by a
        // short hiccup of Bluetooth / the sound system (back within 2 min). Otherwise: the start volume.
        val vk = getSharedPreferences("volkeep", MODE_PRIVATE)
        val asleep = System.currentTimeMillis() - vk.getLong("alive", 0)
        // After Exit: kept within Settings → Audio → "Reset volume after" (0 = never kept); a restart from the app: never kept.
        val keepMs = store.current.settings.idleResetMin.let { if (it <= 0) 0L else it * 60_000L }
        val keep = vk.getLong("alive", 0) > 0L && (if (vk.getBoolean("cleanExit", false)) asleep <= keepMs else asleep <= BLIP_MS)
        if (!keep) applyStartVolume()
        else vk.getInt("pct", -1).takeIf { it >= 0 }?.let { p -> try {
            val am = getSystemService(AudioManager::class.java); val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(p * max / 100f), 0) } catch (_: Exception) {} }
        vk.edit().putBoolean("cleanExit", false).apply()
        // libVLC's subtitle text engine (fontconfig) scanned every font of the phone each time a video's picture output was
        // made — no place to keep its font list — seconds of work with libVLC's player lock held (15:41 "not responding").
        // A cache folder of the app's own, so the list is made once and read back after.
        try {
            val fc = java.io.File(cacheDir, "fontconfig").apply { mkdirs() }
            android.system.Os.setenv("XDG_CACHE_HOME", cacheDir.absolutePath, true)
            android.system.Os.setenv("FONTCONFIG_CACHE", fc.absolutePath, true)
            if (android.system.Os.getenv("HOME").isNullOrEmpty()) android.system.Os.setenv("HOME", filesDir.absolutePath, true)
        } catch (_: Throwable) {}
        player = PlayerController(this, store)
        output = OutputRouter(this)
        media = MediaCenter(this, player)
        app.vlcinterface.sources.RadioCapture.init(this)
        app.vlcinterface.sources.Prefetch.init(this)            // next network song cached ahead
        app.vlcinterface.sources.RgScanner.recoverPatches(this) // an interrupted in-place tag update put right
        app.vlcinterface.player.QueueKeeper.init(this)          // queue and song kept over a restart
        try { app.vlcinterface.sources.SftpAccess.mergeTwins() } catch (_: Exception) {}   // NAS saved twice → one share (Samba + SFTP)
        // 2026-12-06 17:34 (Android 12, error log: after Exit "the playback service started again" 16:46, 16:55, 17:19, 17:31):
        // a start of the process after Exit (by Android, a broadcast, a timer …) loaded the kept queue at once — which starts
        // the playback service, and the guard then had to close the app. After Exit the queue is now loaded only when the
        // screen opens (MainActivity), so such a start has nothing running and ends quietly.
        // 2026-12-06 19:30 ("started in the background with its notification, on a paused radio — also at 15 % battery"):
        // not only after Exit — any start of the process without the screen (Android restarting it after it was closed for
        // memory, an update, power saving …) loaded the kept queue, which showed the player's notification. The kept queue
        // is now loaded only when the screen opens or play is asked for (headset / notification button).

        app.vlcinterface.alarm.Alarms.init(this)               // alarm clock: set again, missed ones handled
        app.vlcinterface.alarm.Weather.init(this)
        app.vlcinterface.player.VideoAuto.init(this)
        // Phone videos deleted since last time: forget what was kept for them (a few seconds after start, off the main thread).
        Thread { try { Thread.sleep(5000); app.vlcinterface.player.VideoFileCleanup.checkPhone(this) } catch (_: Exception) {} }.start()
        app.vlcinterface.alarm.AlarmScheduler.reschedule(this, checkMissed = true)
        try { app.vlcinterface.alarm.ShortAlarms.scheduleAll(this) } catch (_: Exception) {}
        try { app.vlcinterface.alarm.ClockTimer.load(this); app.vlcinterface.alarm.ClockTimer.rearm(this) } catch (_: Exception) {}
        if (app.vlcinterface.alarm.Alarms.active.isNotEmpty()) app.vlcinterface.alarm.AlarmEngine.guardCheck(this)
        app.vlcinterface.sources.VpnLink.init(this)          // home NAS over a VPN (ZeroTier …)   // radio: keeps the playing station ready to save songs
        player.currentOutputName = output.active?.name ?: ""
        // Started in the background with nothing to do (13:20): no screen opened, nothing played, no alarm ringing / snoozed,
        // no screen saver, no ReplayGain scan, no radio recording — after 90 s the process ends itself (logged). Alarms still
        // ring: Android starts the app again for them.
        android.os.Handler(android.os.Looper.getMainLooper()).let { h ->
            h.postDelayed(object : Runnable { override fun run() {
                if (uiStarted || everPlayed) return
                val busy = try {
                    app.vlcinterface.alarm.AlarmEngine.ui.value.phase != "idle" || app.vlcinterface.alarm.ClockDream.on ||
                        app.vlcinterface.sources.RgScanner.state.value.running || app.vlcinterface.sources.RadioCapture.status.value.running
                } catch (_: Exception) { true }
                if (busy) { h.postDelayed(this, 60_000); return }
                android.os.Process.killProcess(android.os.Process.myPid())
            } }, 90_000)
        }
        // Every second: the volume of the output in use, kept per output (put back exactly after a short change of output).
        android.os.Handler(android.os.Looper.getMainLooper()).let { h ->
            h.post(object : Runnable { override fun run() {
                try { output.active?.name?.let { n -> volByOutput.put(n, output.volumePercent()) } } catch (_: Exception) {}
                h.postDelayed(this, 1_000)
            } })
        }
        // Every minute: alive, and the volume now (kept over a restart / a Bluetooth drop shorter than 30 min).
        android.os.Handler(android.os.Looper.getMainLooper()).let { h ->
            h.post(object : Runnable { override fun run() {
                // Not after Exit / Restart: their own note must stay (a late write made a restart keep the old volume).
                if (!exiting) try { vk.edit().putLong("alive", System.currentTimeMillis()).putInt("pct", output.volumePercent()).apply() } catch (_: Exception) {}
                h.postDelayed(this, 60_000)
            } })
        }
        output.onActiveChanged = { before, after, picked ->
            player.currentOutputName = after?.name ?: ""
            // Video playing: the audio sync kept for the new device (and this video) is put on at once.
            try { player.applyAudioSync() } catch (_: Exception) {}
            val now = System.currentTimeMillis()
            // An output that went away: its volumes kept, to put back if it returns within 30 min (Bluetooth stack
            // restarting, a short drop) instead of falling back to the defaults.
            if (before != null && (after == null || after.name != before.name)) {
                // The volume it had (2026-11-22 19:46): taken from the last reading while it was the output — read now, after the
                // change, it was the NEW output's volume (a notification moving the sound for a moment, then back, left the
                // device at the wrong level).
                // 2026-12-06 11:43: kept per output (was one only): a notification moving the sound to another output and back
                // overwrote the one kept, so the device it came back to got the start volume instead of its own level.
                kept[before.name] = Kept(volByOutput.getOrDefault(before.name, -1), player.appVolume, now)
            }
            // A short drop only — and not when the start volume was set meanwhile (2026-11-23 00:55: the old level, noted
            // before the reset, was put back over it).
            val k = after?.let { kept[it.name] }?.takeIf { now - it.at < BLIP_MS }
            val back = k != null
            if (k != null && after != null) {
                val want = k.pct
                if (want >= 0) {
                    try {
                        if (output.volumePercent() != want) {
                            output.setVolumePercent(want)
                            ServerLog.log("player", "volume", "", "", true, (after?.name ?: "") + " back after a short change: volume put back to " + want + " %")
                        }
                    } catch (_: Exception) {}
                }
                player.setAppVolume(k.app)
                kept.remove(after.name)
                // Android may put the device's own remembered level back a moment after it reconnects (Bluetooth absolute
                // volume): checked again shortly after, like for a new output.
                if (want >= 0) {
                    val dev = after.name
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        try {
                            if (output.active?.name == dev && output.volumePercent() != want) {
                                output.setVolumePercent(want)
                                ServerLog.log("player", "volume", "", "", true, dev + ": level changed by Android after coming back — put back to " + want + " %")
                            }
                        } catch (_: Exception) {}
                    }, 1200)
                }
            } else if (!output.overriding) player.setAppVolume(1f)   // back on Android's routing: Android's volume again
            // The start volume was just set (a reset after the quiet time, or the app's start) and the sound moved to another
            // output within 15 s — e.g. Bluetooth connecting when playback started: that output gets the start volume too,
            // so it doesn't play at its old level (2026-11-23 00:55).
            if (!back && after != null && before?.name != after.name && startVolumeAt > 0 && now - startVolumeAt < 15_000 && !output.overriding) {
                applyStartVolume(newOutput = true)
                ServerLog.log("player", "volume", "", "", true, after.name + " came in right after the start volume was set: set to it too")
            } else if (!back && after != null && before != null && before.name != after.name && store.current.settings.startVolOnOutput) {
                // 2026-11-28 01:12 (Settings → Audio → "Start volume on a new output"): the sound moved to another output
                // device — it starts at the Start volume there (a short drop of the same device coming back doesn't count).
                // 2026-11-30 15:33 (a short bit was heard at the old level first): the app's sound is silenced at once, the
                // volume set, and the sound comes back 0.4 s later, at the new level.
                player.muteFor(400)
                applyStartVolume(newOutput = true)
                if (!output.overriding) player.setAppVolume(1f)
                else player.setAppVolume(store.current.settings.startVolume / output.volumePercent().coerceAtLeast(1).toFloat())
                ServerLog.log("player", "volume", "", "", true, "Output changed to " + after.name + ": set to the start volume (" + store.current.settings.startVolume + " %)")
                // Android may put the device's own remembered level back a moment after it connects (Bluetooth absolute
                // volume): checked again shortly after, and set once more if it was overwritten.
                val dev = after.name
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    try {
                        if (output.active?.name == dev && output.volumePercent() != store.current.settings.startVolume) {
                            applyStartVolume(newOutput = true)
                            ServerLog.log("player", "volume", "", "", true, dev + ": level changed by Android after connecting — start volume set again")
                        }
                    } catch (_: Exception) {}
                }, 1200)
            }
            // Picked in the app: the sound was already moved to it (outputChanged would send it back to Android's default).
            if (before?.name != after?.name && !picked) player.outputChanged()
            if (after != null) store.update { it.copy(lastOutput = after.name) }
            // Headphones unplugged / Bluetooth lost: fall back to the speaker paused, never blasting audio.
            val lostPersonal = before != null && before.kind != OutputKind.SPEAKER &&
                (after == null || after.kind == OutputKind.SPEAKER)
            // Not when you picked the speaker yourself in Sound output: then it just keeps playing there.
            if (lostPersonal && !picked && store.current.settings.pauseOnDisconnect) player.pause()
            // Bluetooth quality mode: link rate and 100 % app volume follow the output.
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + CrashLog.guard).launch {
                kotlinx.coroutines.delay(800)
                app.vlcinterface.player.BtCodec.linkRateHz = 0
                app.vlcinterface.player.BtQuality.apply(this@App)
            }
        }
    }

    /** The playback and ReplayGain services available to Android again (switched off by Exit); called right before use. */
    fun servicesOn() {
        for (c in listOf(app.vlcinterface.player.PlaybackService::class.java, app.vlcinterface.sources.RgScanService::class.java)) try {
            val cn = android.content.ComponentName(this, c)
            if (packageManager.getComponentEnabledSetting(cn) == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
                packageManager.setComponentEnabledSetting(cn, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, android.content.pm.PackageManager.DONT_KILL_APP)
        } catch (_: Exception) {}
    }

    /** Fresh app start: set the phone's media volume to the chosen start volume before any sound plays. */
    /** When the start volume was last set (an output coming back right after doesn't get its older level back). */
    @Volatile var startVolumeAt = 0L
    /**
     * [newOutput] false (app start, quiet time over, back from a video): a deliberate reset, so the levels kept for outputs
     * that went away are forgotten (they'd otherwise be put back over it); true: just this new output.
     */
    fun applyStartVolume(newOutput: Boolean = false) {
        if (!newOutput) kept.clear()
        try {
            val am = getSystemService(AudioManager::class.java)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val pct = store.current.settings.startVolume.coerceIn(0, 100)
            val v = Math.round(pct * max / 100f)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
            startVolumeAt = System.currentTimeMillis()
            try { output.active?.name?.let { n -> volByOutput.put(n, pct) } } catch (_: Exception) {}
        } catch (_: Exception) {
        }
    }

    /** Set by Exit / Restart the app: the minute "alive" note stops. */
    @Volatile var exiting = false
    /** The media volume of each output, read every second while it is the one in use (see onActiveChanged). */
    private val volByOutput = java.util.concurrent.ConcurrentHashMap<String, Int>()
    /** Outputs that went away: their media volume, the app's own volume and when (put back if one returns within 2 min). */
    private data class Kept(val pct: Int, val app: Float, val at: Long)
    private val kept = java.util.concurrent.ConcurrentHashMap<String, Kept>()

    companion object {
        /** After Exit: the volume is kept if the app is opened again within this. */
        const val KEEP_MS = 30 * 60_000L
        /** Bluetooth / sound system hiccup (output gone and back, app restarted by it): kept if shorter than this. */
        const val BLIP_MS = 2 * 60_000L
        lateinit var instance: App
            private set
        /**
         * The app's screen was opened in this process / something was played (2026-11-28 13:20: the process seen at 149 %
         * CPU with the screen saver off — started in the background by an alarm or broadcast, it began indexing).
         */
        /** The first part of the app that ran after the process started (19:07: why it was woken, on Android 10–14). */
        @Volatile var firstEntry: String? = null
        fun entered(what: String) { if (firstEntry == null) firstEntry = what }
        @Volatile var uiStarted = false
        /** This process started within a day of an Exit (19:31). */
        @Volatile var startedAfterExit = false
        @Volatile var everPlayed = false
        /** The screen opened: the background work held back for it starts now (once). */
        fun uiOpened() {
            if (uiStarted) return
            uiStarted = true
            try { app.vlcinterface.player.BatteryGuard.onUiOpened(instance) } catch (_: Exception) {}
            try { app.vlcinterface.sources.NetIndex.autoStart() } catch (_: Exception) {}
        }
        /** This build's version (2026-12-06: was a fixed "0.3.0"; now the installed version, e.g. 1.143.0). */
        val VERSION: String get() = try {
            instance.packageManager.getPackageInfo(instance.packageName, 0).versionName ?: "?"
        } catch (_: Throwable) { "?" }
    }
}
