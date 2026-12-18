package app.prj007.player

import app.prj007.data.ServerLog
import app.prj007.data.CrashLog

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import app.prj007.App
import app.prj007.BgStartNote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Keeps playback alive in the background; the notification itself is built and updated by [MediaCenter]. */
class PlaybackService : Service() {
    private val scope = CoroutineScope(Dispatchers.Main + CrashLog.guard)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        app.prj007.App.entered("the playback service (" + (intent?.action ?: "started again by Android") + ")")
        val app = App.instance
        // A start left over from an Exit, carried out by Android in a new process (19:31): nothing was opened, nothing is
        // playing — the promised foreground is kept, the service ends, and so does the process.
        if (app.exiting || (App.startedAfterExit && !App.uiStarted && !App.everPlayed && intent?.action == null)) {
            promised(); finish()
            if (!app.exiting) try { ServerLog.log("player", "start", "", "", false,
                "Android started the playback service again after Exit (${intent?.action ?: "restart"}) — closed at once") } catch (_: Exception) {}
            if (!app.exiting) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (!App.uiStarted && !App.everPlayed) BgStartNote.killSelf() }, 1_000)
            return START_NOT_STICKY
        }
        val player = app.player
        val step = app.store.current.settings.doubleTapSeekSec * 1000L
        when (intent?.action) {
            ACTION_TOGGLE -> player.togglePause()
            ACTION_NEXT -> player.next()
            ACTION_PREV -> player.prev()
            ACTION_BACK -> player.seekBy(-step)
            ACTION_FWD -> player.seekBy(step)
            ACTION_STOP -> { player.stop(); promised(); finish(); return START_NOT_STICKY }
        }
        val st = player.state.value
        // 14:40 crash (ForegroundServiceDidNotStartInTimeException, a playlist page, nothing playing): started with
        // startForegroundService, the service must go to the foreground even when it stops at once — the player had
        // already been emptied (a list loading, a stop) and it ended without that, so Android closed the app.
        if (st.item == null) { promised(); finish(); return START_NOT_STICKY }
        foreground(st)
        if (job == null) {
            // Only react to "has item" / "is playing" changes; MediaCenter updates the notification content.
            job = scope.launch {
                // Stays in the foreground (and keeps the phone awake) through the gap between two songs: losing it there
                // let Android freeze the app right after a song ended, so the next one never started and the
                // notification vanished. Only a real pause (or the end) lets it go.
                // Wi-Fi is held only for music from the network: playing phone files leaves the 2.4 GHz radio
                // quieter, which Bluetooth (same band) is grateful for.
                player.state.map { Triple(it.item != null, it.isPlaying || !it.userPaused, it.item?.uri?.let { u -> !u.startsWith("content://") && !u.startsWith("file://") && !u.startsWith("/") } == true) }
                    .distinctUntilChanged().collect { (hasItem, active, net) ->
                    when {
                        !hasItem -> finish()
                        active -> { foreground(player.state.value); hold(true, net) }
                        // Paused: classic notification (Android 12): stays in the foreground, so the notification stays at the top
                        // of the bar with its icon while a player is on (11:57); the phone may sleep (no wake / Wi-Fi lock).
                        // Modern: let go of the foreground, Android's media card stays as long as the session is active.
                        else -> { if (App.instance.media.modern) stopForeground(STOP_FOREGROUND_DETACH) else foreground(player.state.value); hold(false) }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    /**
     * In the foreground with the player notification. Android 12+ can refuse that while the app is in the background
     * (e.g. playback resumed by Bluetooth after a pause): the notification is then still shown as a plain one, so a
     * working player always has its notification and status-bar icon.
     */
    private fun foreground(st: PlayerState) {
        val app = App.instance
        try { startForeground(MediaCenter.ID, app.media.build(st), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) }
        catch (_: Exception) {
            try { getSystemService(android.app.NotificationManager::class.java).notify(MediaCenter.ID, app.media.build(st)) } catch (_: Exception) {}
        }
    }

    // CPU (and Wi-Fi for network music) kept awake while a queue is playing, so the next song starts with the screen off.
    private var wake: android.os.PowerManager.WakeLock? = null
    private var wifi: android.net.wifi.WifiManager.WifiLock? = null

    /**
     * 2026-12-18 (error log: the screen stopped 339 ms in WifiLock.acquire): the wake / Wi-Fi locks are taken and let go
     * on one background thread, in the order asked (Android's Wi-Fi service can be slow to answer).
     */
    private val lockThread = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "playback-locks") }
    private fun hold(on: Boolean, net: Boolean = false) { try { lockThread.execute { holdNow(on, net) } } catch (_: Exception) { holdNow(on, net) } }

    @Suppress("DEPRECATION")   // WIFI_MODE_FULL_HIGH_PERF, see below
    private fun holdNow(on: Boolean, net: Boolean = false) {
        try {
            if (on) {
                if (wake == null) wake = (getSystemService(POWER_SERVICE) as android.os.PowerManager)
                    .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "prj007:playback").apply { setReferenceCounted(false) }
                wake?.acquire(4 * 60 * 60 * 1000L)
                if (net) {
                    // HIGH_PERF is marked deprecated but still keeps Wi-Fi awake for streaming; LOW_LATENCY (its
                    // replacement) disturbs Bluetooth audio on some phones, so it is kept on purpose.
                    if (wifi == null) wifi = (applicationContext.getSystemService(WIFI_SERVICE) as android.net.wifi.WifiManager)
                        .createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "prj007:playback").apply { setReferenceCounted(false) }
                    wifi?.acquire()
                } else wifi?.takeIf { it.isHeld }?.release()
            } else {
                wake?.takeIf { it.isHeld }?.release()
                wifi?.takeIf { it.isHeld }?.release()
            }
        } catch (_: Exception) {}
    }

    /** The foreground start Android was promised, kept even when the service ends right away. */
    private fun promised() {
        val n = try { App.instance.media.build(App.instance.player.state.value) } catch (_: Throwable) {
            try { android.app.Notification.Builder(this, MediaCenter.CHANNEL).setSmallIcon(app.prj007.R.drawable.ic_stat_cone)
                .setContentTitle("prj007").build() } catch (_: Throwable) { null } }
        if (n != null) try { startForeground(MediaCenter.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) } catch (_: Throwable) {}
    }

    private fun finish() {
        hold(false)
        App.instance.media.cancelAll()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        hold(false)
        try { lockThread.shutdown() } catch (_: Exception) {}      // the release above still runs
        job?.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE = "toggle"
        const val ACTION_STOP = "stop"
        const val ACTION_NEXT = "next"
        const val ACTION_PREV = "prev"
        const val ACTION_BACK = "back"
        const val ACTION_FWD = "fwd"
    }
}
