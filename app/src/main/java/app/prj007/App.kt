package app.prj007

import app.prj007.data.CrashLog

import kotlinx.coroutines.launch
import android.app.Application
import android.media.AudioManager
import app.prj007.data.ServerLog
import app.prj007.data.Store
import app.prj007.data.TagCache
import app.prj007.player.MediaCenter
import app.prj007.player.OutputKind
import app.prj007.player.OutputRouter
import app.prj007.player.PlayerController
import app.prj007.player.muteFor
import app.prj007.player.setAppVolume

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
        app.prj007.alarm.TimeChangeReceiver.set(this, true)
        store = Store(this)
        ServerLog.init(this)
        app.prj007.data.CrashLog.init(this)        // crashes now, and why the app ended last time
        app.prj007.player.MainStall.start()        // freezes of the screen's thread logged with what it was doing (227)
        // "prj007 is running" (2026-12-06 19:55 / 19:58): shown for as long as the process runs; in the background it
        // says what started it. Gone with the process (see BgStartNote).
        BgStartNote.off(this)
        BgStartNote.show(this, "Starting…")
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (uiStarted || MainActivity.instance != null) BgStartNote.update(this, "Running")
            else BgStartNote.update(this, "Running in the background — started by " + (firstEntry ?: "Android itself (nothing of the app asked for)") +
                (if (!human(firstEntry)) " — not a request of yours: closing" else ""))
        }, 1_100)
        // Started again soon after Exit (2026-11-28 03:09): what started it is written to the Player log (Android 15+
        // says why: an alarm, a broadcast, a service, a screen saver …; older phones: just that it started).
        try {
            val exitAt = getSharedPreferences("volkeep", MODE_PRIVATE).getLong("exitAt", 0L)
            if (exitAt > 0) {      // exited, and nothing of yours has opened it since (2026-12-06 19:45: no 24 h limit any more)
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
                // 2026-12-06 19:31 / 19:45: "once exited, the app should never start back without a human request" —
                // alarms and the timer still ring. Whatever started the process (Android 10–14 don't say why), the first
                // part of the app that runs decides, 1 s after the start: a human request (the screen opened, an alarm or
                // the timer, a player button, the clock screen saver you chose) → it stays; anything else (a service started again by Android, nothing at all) → the process ends
                // at once, before loading anything visible. Until a human request comes the app stays "exited" (the next
                // start is judged the same way, not only within a day).
            }
        } catch (_: Exception) {}
        // 2026-12-06 19:59 (low storage check, Wi-Fi ↔ mobile data: "in these cases it restarted"): the same rule for EVERY
        // start, not only after Exit — 1 s after the start, unless something of yours asked (the screen, an alarm, the
        // timer, a player button, the screen saver) or an alarm / the timer is ringing, the process ends at once. A change
        // of the phone's time (sent by Android when the network changes) only sets the alarms again, then ends too.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(object : Runnable { override fun run() {
            val f = firstEntry
            if (human(f) || uiStarted || MainActivity.instance != null || everPlayed || app.prj007.alarm.Alarms.active.isNotEmpty() ||
                app.prj007.alarm.ClockTimer.run.value.ringing) return
            ServerLog.log("player", "start", "", "", true, "Started by " + (f ?: "Android itself (storage check, network change, housekeeping …)") +
                (if (startedAfterExit) " after Exit" else "") + " — not a request of yours: closed at once")
            BgStartNote.killSelf()
        } }, 1_000)

        app.prj007.data.CrashLog.state = {
            val s = player.state.value
            "Playing: ${s.item?.title ?: "nothing"} (${s.item?.uri ?: ""})\nOutput: " +
                "engine007" +
                "\nApp version: $VERSION"
        }
        TagCache.init(this)
        try { app.prj007.ui.ScreenOn.load() } catch (_: Exception) {}
        app.prj007.sources.replaygain.RgStore.init(this)
        app.prj007.player.BatteryGuard.init(this)   // 15 % warning, stop at 10 %
        app.prj007.player.ToneStore.init(this)      // loudness / treble per song
        app.prj007.player.NetGuard.init(this)       // radio: Wi-Fi lost → ask; mobile data counter
        app.prj007.sources.replaygain.RgScanner.flushPendingSoon(this)   // cached ReplayGain writes left from last time
        app.prj007.sources.media.CoverArt.init(this)
        app.prj007.sources.library.NetIndex.init(this)
        app.prj007.sources.replaygain.RgScanner.restore(this)   // ReplayGain scans left from last time (2026-11-30 20:07)
        // Home-network indexing starts when the app's screen is opened (uiOpened), not when Android starts the process in
        // the background for an alarm, a broadcast or a job (13:20: 149 % CPU in a process nobody had opened).
        // The volume is kept only when the app was restarted by a short hiccup of Bluetooth / the sound system (back within
        // 2 min, not after Exit). Otherwise — after Exit too — the start volume.
        val vk = getSharedPreferences("volkeep", MODE_PRIVATE)
        val asleep = System.currentTimeMillis() - vk.getLong("alive", 0)
        // After Exit: kept within Settings → Audio → "Reset volume after" (0 = never kept); a restart from the app: never kept.
        // 2026-12-08 17:18: an update of the app restarts it within seconds, which counted as a hiccup and kept the volume
        // of the minute before — loud, after the silent 0.4.0 had made you turn it up. An update is a fresh start: the
        // start volume, always.
        val verNow = try { packageManager.getPackageInfo(packageName, 0).longVersionCode } catch (_: Exception) { -1L }
        val updated = vk.getLong("ver", -1L) != verNow           // none kept yet: the first start after installing this
        vk.edit().putLong("ver", verNow).apply()
        // Phone capabilities (2026-12-08 23:39): conditions watched, use profiled, an evaluation due after install / update.
        app.prj007.phone.Governor.init(this)
        app.prj007.phone.PhoneCaps.onAppStart(this, updated)
        // 307: notifications always active at a start; Do Not Disturb put back if a crash left it on.
        try { app.prj007.player.NotifQuiet.onAppStart(this) } catch (_: Exception) {}
        // 2026-12-08 21:08 (your choice): Exit ends the session — every start after Exit plays at the start volume, whatever
        // was set meanwhile (it used to keep the volume of the moment of Exit within "Reset volume after"). Only a restart by
        // a short hiccup (not Exit, back within 2 min) keeps the volume.
        val keep = !updated && !vk.getBoolean("cleanExit", false) && vk.getLong("alive", 0) > 0L && asleep <= BLIP_MS
        // Decided now, set right before the first sound (PlayerController.volumeAfterIdle): a process Android starts in the
        // background (an update, an alarm to set again …) changes nothing, and a volume set by hand before pressing play
        // doesn't win over the start volume.
        if (!keep) {
            pendingVolPct = store.current.settings.startVolume.coerceIn(0, 100); pendingIsStart = true
            pendingWhy = if (updated) "app updated" else if (vk.getBoolean("cleanExit", false)) "after Exit" else "fresh start"
        } else vk.getInt("pct", -1).takeIf { it >= 0 }?.let { p ->
            pendingVolPct = p; pendingIsStart = false
            pendingWhy = "restarted after a short hiccup"
        }
        vk.edit().putBoolean("cleanExit", false).apply()
        player = PlayerController(this, store)
        app.prj007.phone.PowerProfile.start(this)          // Phone capabilities: use measured while something plays / the app is shown
        app.prj007.sources.plex.Plex.init(this)             // Plex sign-in and server kept (request 243); nothing runs by itself
        app.prj007.sources.plex.PlexProgress.start(player)  // Plex songs: where you are sent back to Plex (its switch)
        app.prj007.OrgCheck.run(this, updated)              // after an update: checks of the reorganised code and Plex → "selfcheck" log
        output = OutputRouter(this)
        media = MediaCenter(this, player)
        app.prj007.sources.radio.RadioCapture.init(this)
        app.prj007.sources.net.Prefetch.init(this)            // next network song cached ahead
        app.prj007.sources.replaygain.RgScanner.recoverPatches(this) // an interrupted in-place tag update put right
        app.prj007.player.QueueKeeper.init(this)          // queue and song kept over a restart
        try { app.prj007.sources.net.SftpAccess.mergeTwins() } catch (_: Exception) {}   // NAS saved twice → one share (Samba + SFTP)
        // 2026-12-06 17:34 (Android 12, error log: after Exit "the playback service started again" 16:46, 16:55, 17:19, 17:31):
        // a start of the process after Exit (by Android, a broadcast, a timer …) loaded the kept queue at once — which starts
        // the playback service, and the guard then had to close the app. After Exit the queue is now loaded only when the
        // screen opens (MainActivity), so such a start has nothing running and ends quietly.
        // 2026-12-06 19:30 ("started in the background with its notification, on a paused radio — also at 15 % battery"):
        // not only after Exit — any start of the process without the screen (Android restarting it after it was closed for
        // memory, an update, power saving …) loaded the kept queue, which showed the player's notification. The kept queue
        // is now loaded only when the screen opens or play is asked for (headset / notification button).

        app.prj007.alarm.Alarms.init(this)               // alarm clock: set again, missed ones handled
        app.prj007.alarm.Weather.init(this)
        app.prj007.player.VideoAuto.init(this)
        // Phone videos deleted since last time: forget what was kept for them (a few seconds after start, off the main thread).
        Thread { try { Thread.sleep(5000); app.prj007.player.VideoFileCleanup.checkPhone(this) } catch (_: Exception) {} }.start()
        app.prj007.alarm.AlarmScheduler.reschedule(this, checkMissed = true)
        try { app.prj007.alarm.ShortAlarms.scheduleAll(this) } catch (_: Exception) {}
        try { app.prj007.alarm.ClockTimer.load(this); app.prj007.alarm.ClockTimer.rearm(this) } catch (_: Exception) {}
        if (app.prj007.alarm.Alarms.active.isNotEmpty()) app.prj007.alarm.AlarmEngine.guardCheck(this)
        app.prj007.sources.net.VpnLink.init(this)          // home NAS over a VPN (ZeroTier …)   // radio: keeps the playing station ready to save songs
        // 0.11.0's equaliser per device becomes its first profile, named generic (request 263).
        try { app.prj007.player.EqProfiles.migrate() } catch (_: Exception) {}
        player.currentOutputName = output.active?.name ?: ""
        // Started in the background with nothing to do (13:20): no screen opened, nothing played, no alarm ringing / snoozed,
        // no screen saver, no ReplayGain scan, no radio recording — after 90 s the process ends itself (logged). Alarms still
        // ring: Android starts the app again for them.
        android.os.Handler(android.os.Looper.getMainLooper()).let { h ->
            h.postDelayed(object : Runnable { override fun run() {
                if (uiStarted || everPlayed) return
                val busy = try {
                    app.prj007.alarm.AlarmEngine.ui.value.phase != "idle" || app.prj007.alarm.ClockDream.on ||
                        app.prj007.sources.replaygain.RgScanner.state.value.running || app.prj007.sources.radio.RadioCapture.status.value.running
                } catch (_: Exception) { true }
                if (busy) { h.postDelayed(this, 60_000); return }
                BgStartNote.killSelf()
            } }, 90_000)
        }
        // Every second: the volume of the output in use, kept per output (put back exactly after a short change of output).
        android.os.Handler(android.os.Looper.getMainLooper()).let { h ->
            h.post(object : Runnable { override fun run() {
                try { output.active?.name?.let { n -> volByOutput.put(n, output.volumePercent()) } } catch (_: Exception) {}
                h.postDelayed(this, app.prj007.player.Idle.period(h, this, 1_000))   // 30 s while idle (2026-12-09)
            } })
        }
        // Every minute: alive, and the volume now (kept over a restart / a Bluetooth drop shorter than 30 min).
        android.os.Handler(android.os.Looper.getMainLooper()).let { h ->
            h.post(object : Runnable { override fun run() {
                // Not after Exit / Restart: their own note must stay (a late write made a restart keep the old volume).
                // Only a process in use (its screen opened or something played): a background start Android makes (and the
                // app ends) isn't "alive" — it made the next opening within 2 min count as a hiccup, keeping the volume.
                if (!exiting && (uiStarted || everPlayed)) try { vk.edit().putLong("alive", System.currentTimeMillis()).putInt("pct", output.volumePercent()).apply() } catch (_: Exception) {}
                h.postDelayed(this, 60_000)
            } })
        }
        // The output in use as soon as the first device list is in (read in the background since 0.19.0): its name and its
        // sound (spatializer, equaliser profile, device Preamp / Loudness / Treble / Balance, audio sync) — no volume change.
        output.onFirstList = { first ->
            if (first != null && player.currentOutputName != first.name) {
                player.currentOutputName = first.name
                try { player.preForOutput(first.name) } catch (_: Exception) {}
                try { player.applySoundChain() } catch (_: Exception) {}
                try { player.applyAudioSync() } catch (_: Exception) {}
            }
        }
        output.onActiveChanged = { before, after, picked ->
            // 310: a station's own Preamp for the new output, if one is kept.
            if (after != null && before?.name != after.name) try { player.preForOutput(after.name) } catch (_: Exception) {}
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
                app.prj007.player.BtCodec.linkRateHz = 0
                app.prj007.player.BtQuality.apply(this@App)
            }
        }
    }

    /** The playback and ReplayGain services available to Android again (switched off by Exit); called right before use. */
    fun servicesOn() {
        for (c in listOf(app.prj007.player.PlaybackService::class.java, app.prj007.sources.replaygain.RgScanService::class.java)) try {
            val cn = android.content.ComponentName(this, c)
            if (packageManager.getComponentEnabledSetting(cn) == android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
                packageManager.setComponentEnabledSetting(cn, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, android.content.pm.PackageManager.DONT_KILL_APP)
        } catch (_: Exception) {}
    }

    /** Fresh app start: set the phone's media volume to the chosen start volume before any sound plays. */
    /** When the start volume was last set (an output coming back right after doesn't get its older level back). */
    @Volatile var startVolumeAt = 0L
    /** The volume to set right before the app's first sound (%, -1 = none): the start volume or the one kept. */
    @Volatile var pendingVolPct = -1
    @Volatile var pendingIsStart = false
    @Volatile var pendingWhy = ""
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
            app.prj007.player.HalfVol.clear()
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
        fun entered(what: String) {
            if (firstEntry == null) firstEntry = what
            // Opening the app (or a player button) ends the "exited" state; an alarm, the timer or the screen saver doesn't —
            // after them the app is still "exited" for any later start by Android.
            if (startedAfterExit && (what.startsWith("the screen") || (what.startsWith("the playback service") && human(what)))) try {
                instance.getSharedPreferences("volkeep", MODE_PRIVATE).edit().remove("exitAt").apply()
            } catch (_: Exception) {}
        }
        /** What counts as your request after Exit: opening the app, an alarm / the timer, a player button, the screen saver. */
        fun human(what: String?): Boolean {
            val w = what ?: return false
            if (w.contains("started again by Android")) return false
            return w.startsWith("the screen") || w.startsWith("an alarm timer") || w.startsWith("the timer") ||
                w.startsWith("the clock screen saver") ||
                w.startsWith("the alarm service") || w.startsWith("the playback service")
        }
        @Volatile var uiStarted = false
        /** This process started within a day of an Exit (19:31). */
        @Volatile var startedAfterExit = false
        @Volatile var everPlayed = false
        /** The screen opened: the background work held back for it starts now (once). */
        fun uiOpened() {
            if (uiStarted) return
            uiStarted = true
            try { app.prj007.player.BatteryGuard.onUiOpened(instance) } catch (_: Exception) {}
            try { app.prj007.sources.library.NetIndex.autoStart() } catch (_: Exception) {}
        }
        /** This build's version (2026-12-06: was a fixed "0.3.0"; now the installed version, e.g. 1.143.0). */
        val VERSION: String get() = try {
            instance.packageManager.getPackageInfo(instance.packageName, 0).versionName ?: "?"
        } catch (_: Throwable) { "?" }
    }
}
