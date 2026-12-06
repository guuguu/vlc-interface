package app.vlcinterface.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import app.vlcinterface.data.ServerLog
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Timer from the clock's hourglass (2026-12-06 02:24): 1…999 minutes. While it runs, the time left shows under the
 * hourglass; at the end every player is paused (the app's own, and other apps through Android's "pause for a moment"),
 * a sound rings (Android-timer-like beeps by default) and a full-screen "Time's up" shows over the lock screen with Stop,
 * +1 and +5 min. Settings: Settings → Alarm clock → Timer.
 */
data class TimerSet(
    /** Show the hourglass on the clock. */
    val show: Boolean = true,
    /** "beep" = beeps like Android's timer; "" = the phone's alarm sound; else a sound / song uri. */
    val sound: String = "beep",
    val soundName: String = "",
    /** % of the alarm volume. */
    val volume: Int = 80,
    /** Gentle start: seconds from quiet to the set volume (0 = at once). */
    val rampSec: Int = 0,
    /** Rings at most this many minutes, then stops by itself. */
    val maxMin: Int = 5,
    val vibrate: Boolean = true,
    /** After the alert (Stop, +1 / +5, or its time over) the app's player plays again if the timer paused it (default on, 2026-12-06 15:52). */
    val resume: Boolean = true,
    /** Minutes last set (the set dialog starts there). */
    val lastMin: Int = 10,
)

/** endAt > 0: running; left > 0: paused with that much left; ringing: its time came. total: the minutes set. */
data class TimerRun(val endAt: Long = 0L, val left: Long = 0L, val total: Int = 0, val ringing: Boolean = false) {
    val active get() = endAt > 0L || left > 0L || ringing
    val paused get() = left > 0L && endAt == 0L
    fun leftMs(now: Long = System.currentTimeMillis()): Long = when { ringing -> 0L; endAt > 0L -> (endAt - now).coerceAtLeast(0L); else -> left }
}

object ClockTimer {
    const val ACTION_FIRE = "app.vlcinterface.TIMER_FIRE"
    const val ACTION_STOP = "app.vlcinterface.TIMER_STOP"
    const val ACTION_ADD = "app.vlcinterface.TIMER_ADD"
    private const val CH_RUN = "clock_timer_run"
    private const val CH_RING = "clock_timer_ring"
    // 7311: 7301 is the "next alarm" notification's number (the two replaced each other).
    const val NOTIF_ID = 7311

    val set = MutableStateFlow(TimerSet())
    val run = MutableStateFlow(TimerRun())
    private var loaded = false

    private fun pSet(ctx: Context) = ctx.getSharedPreferences("timer_set", Context.MODE_PRIVATE)
    private fun pRun(ctx: Context) = ctx.getSharedPreferences("timer_run", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = pSet(ctx)
        set.value = TimerSet(p.getBoolean("show", true), p.getString("sound", "beep") ?: "beep", p.getString("soundName", "") ?: "",
            p.getInt("volume", 80).coerceIn(5, 100), p.getInt("rampSec", 0).coerceIn(0, 30), p.getInt("maxMin", 5).coerceIn(1, 30),
            p.getBoolean("vibrate", true), p.getBoolean("resumeAfter", true), p.getInt("lastMin", 10).coerceIn(1, 999))
        val r = pRun(ctx)
        run.value = TimerRun(r.getLong("endAt", 0L), r.getLong("left", 0L), r.getInt("total", 0), false)
        // Its time passed while the app was closed (and Android's timer didn't wake it): ring now.
        if (run.value.endAt in 1..System.currentTimeMillis()) Handler(Looper.getMainLooper()).post { fire(ctx.applicationContext) }
    }

    fun setSettings(ctx: Context, s: TimerSet) {
        set.value = s
        pSet(ctx).edit().putBoolean("show", s.show).putString("sound", s.sound).putString("soundName", s.soundName).putInt("volume", s.volume)
            .putInt("rampSec", s.rampSec).putInt("maxMin", s.maxMin).putBoolean("vibrate", s.vibrate).putBoolean("resumeAfter", s.resume)
            .putInt("lastMin", s.lastMin).apply()
    }

    private fun saveRun(ctx: Context, r: TimerRun) {
        run.value = r
        pRun(ctx).edit().putLong("endAt", r.endAt).putLong("left", r.left).putInt("total", r.total).apply()
        notifyRunning(ctx)
    }

    private fun pi(ctx: Context) = PendingIntent.getBroadcast(ctx, "clock-timer".hashCode(),
        Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun arm(ctx: Context, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        try { am.cancel(pi(ctx)) } catch (_: Exception) {}
        if (at <= 0L) return
        // Shown by Android as an alarm (exact, also in Doze); the plain exact way if that's refused.
        try {
            val show = PendingIntent.getActivity(ctx, 0, Intent(ctx, app.vlcinterface.MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pi(ctx))
        } catch (_: Exception) {
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx)) }
            catch (_: Exception) { try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx)) } catch (_: Exception) {} }
        }
    }

    /** Android's timer set again (app start, phone restarted, time changed). */
    fun rearm(ctx: Context) { val r = run.value; if (r.endAt > System.currentTimeMillis()) { arm(ctx.applicationContext, r.endAt); notifyRunning(ctx.applicationContext) } }

    fun start(ctx: Context, minutes: Int) {
        val app = ctx.applicationContext
        val m = minutes.coerceIn(1, 999)
        if (run.value.ringing) stopRing(app, resumeOk = false)
        setSettings(app, set.value.copy(lastMin = m))
        val at = System.currentTimeMillis() + m * 60_000L
        saveRun(app, TimerRun(endAt = at, total = m))
        arm(app, at)
        // Kept switched on after Exit while it runs.
        try { for (c in listOf(AlarmReceiver::class.java, TimerService::class.java)) TimeChangeReceiver.enable(app, c, true) } catch (_: Exception) {}
        ServerLog.log("alarm", "timer", "", "", true, "Timer: started for $m min")
    }

    fun pause(ctx: Context) {
        val r = run.value
        if (r.endAt <= 0L) return
        arm(ctx, 0L)
        saveRun(ctx.applicationContext, r.copy(endAt = 0L, left = (r.endAt - System.currentTimeMillis()).coerceAtLeast(1000L)))
    }

    fun resume(ctx: Context) {
        val r = run.value
        if (!r.paused) return
        val at = System.currentTimeMillis() + r.left
        saveRun(ctx.applicationContext, r.copy(endAt = at, left = 0L))
        arm(ctx.applicationContext, at)
    }

    /** +n minutes: added while it runs (or is paused); while it rings, it stops and starts again for n minutes. */
    fun add(ctx: Context, n: Int) {
        val r = run.value
        when {
            // The alert is over: the player goes on (it was paused for the alert only) and a new timer runs.
            r.ringing -> { stopRing(ctx.applicationContext, resumeOk = true); start(ctx, n) }
            r.paused -> saveRun(ctx.applicationContext, r.copy(left = (r.left + n * 60_000L).coerceAtMost(999 * 60_000L)))
            r.endAt > 0L -> { val at = r.endAt + n * 60_000L; saveRun(ctx.applicationContext, r.copy(endAt = at)); arm(ctx.applicationContext, at) }
            else -> start(ctx, n)
        }
    }

    fun cancel(ctx: Context) {
        val app = ctx.applicationContext
        if (run.value.ringing) { stopRing(app, resumeOk = true); return }
        arm(app, 0L)
        saveRun(app, TimerRun())
        ServerLog.log("alarm", "timer", "", "", true, "Timer: cancelled")
    }

    // ------------------------------------------------------------------------------------------------ ringing

    private val h = Handler(Looper.getMainLooper())
    private var mp: android.media.MediaPlayer? = null
    private var tone: android.media.ToneGenerator? = null
    private var focus: android.media.AudioFocusRequest? = null
    private var pausedPlayer = false
    private fun appPlayer(): app.vlcinterface.player.PlayerController = app.vlcinterface.App.instance.player

    /** Its time came (Android's timer, or found passed on start). */
    fun fire(ctx: Context) {
        val app = ctx.applicationContext
        load(app)
        val r = run.value
        if (r.ringing || r.endAt <= 0L) return
        if (r.endAt > System.currentTimeMillis() + 1500L) { arm(app, r.endAt); return }
        run.value = r.copy(endAt = 0L, left = 0L, ringing = true)
        pRun(app).edit().putLong("endAt", 0L).putLong("left", 0L).apply()
        try { app.startForegroundService(Intent(app, TimerService::class.java)) } catch (e: Exception) {
            ServerLog.log("alarm", "timer", "", "", false, "Timer: the ringing service couldn't start (${e.message}); ringing anyway")
            ring(app)
        }
    }

    /** Called by [TimerService] once in the foreground. */
    fun ring(ctx: Context) {
        val app = ctx.applicationContext
        if (mp != null || tone != null) return
        val s = set.value
        val am = app.getSystemService(AudioManager::class.java)
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        // Every player paused: the app's own, and other apps (Android's "pause for a moment").
        val player = try { appPlayer() } catch (_: Throwable) { null }
        pausedPlayer = try { player?.state?.value?.isPlaying == true } catch (_: Throwable) { false }
        if (pausedPlayer) try { player?.pause() } catch (_: Throwable) {}
        focus = try { android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build() } catch (_: Exception) { null }
        try { focus?.let { am.requestAudioFocus(it) } } catch (_: Exception) {}
        val t0 = System.currentTimeMillis()
        fun level(): Float {
            val k = if (s.rampSec <= 0) 1f else ((System.currentTimeMillis() - t0) / (s.rampSec * 1000f)).coerceIn(0.05f, 1f)
            return s.volume / 100f * k
        }
        if (s.sound != "beep") {
            val tries = listOfNotNull(
                if (s.sound.isNotEmpty()) android.net.Uri.parse(s.sound) else null,
                RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_ALARM),
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            for (u in tries) {
                try {
                    mp = android.media.MediaPlayer().apply { setAudioAttributes(attrs); setDataSource(app, u); isLooping = true; prepare() }
                    mp?.setVolume(level(), level()); mp?.start()
                    ServerLog.log("alarm", "timer", "", "", true, "Timer: time's up — sound $u" + (if (pausedPlayer) ", player paused" else ""))
                    break
                } catch (_: Exception) { try { mp?.release() } catch (_: Exception) {}; mp = null }
            }
            if (mp != null && s.rampSec > 0) {
                val ramp = object : Runnable { override fun run() { val v = level(); try { mp?.setVolume(v, v) } catch (_: Exception) {}; if (mp != null && v < s.volume / 100f) h.postDelayed(this, 250) } }
                h.postDelayed(ramp, 250)
            }
        }
        if (mp == null) {
            // Beeps like Android's timer: four short beeps, a pause, again.
            ServerLog.log("alarm", "timer", "", "", true, "Timer: time's up — beeps" + (if (pausedPlayer) ", player paused" else ""))
            val beeps = object : Runnable {
                override fun run() {
                    if (!ClockTimer.run.value.ringing) return
                    try { tone?.release() } catch (_: Exception) {}
                    tone = try { android.media.ToneGenerator(AudioManager.STREAM_ALARM, (level() * 100).toInt().coerceIn(1, 100)) } catch (_: Exception) { null }
                    var i = 0
                    val one = object : Runnable { override fun run() {
                        if (!ClockTimer.run.value.ringing) return
                        try { tone?.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 120) } catch (_: Exception) {}
                        if (++i < 4) h.postDelayed(this, 220)
                    } }
                    h.post(one)
                    h.postDelayed(this, 1800)
                }
            }
            tone = try { android.media.ToneGenerator(AudioManager.STREAM_ALARM, 1) } catch (_: Exception) { null }
            h.post(beeps)
        }
        if (s.vibrate) try {
            val vib = if (android.os.Build.VERSION.SDK_INT >= 31) app.getSystemService(android.os.VibratorManager::class.java).defaultVibrator
                else @Suppress("DEPRECATION") app.getSystemService(android.os.Vibrator::class.java)
            vib?.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 500, 1300), 1), attrs)
        } catch (_: Exception) {}
        // Rings at most the set time.
        h.postDelayed({ if (run.value.ringing) { ServerLog.log("alarm", "timer", "", "", true, "Timer: stopped by itself after ${s.maxMin} min"); stopRing(app, resumeOk = true) } }, s.maxMin * 60_000L)
    }

    /** Stop the ringing (Stop on the screen or the notification, +1 / +5, or its time over). */
    fun stopRing(ctx: Context, resumeOk: Boolean) {
        val app = ctx.applicationContext
        h.removeCallbacksAndMessages(null)
        try { mp?.stop() } catch (_: Exception) {}; try { mp?.release() } catch (_: Exception) {}; mp = null
        try { tone?.release() } catch (_: Exception) {}; tone = null
        try {
            val vib = if (android.os.Build.VERSION.SDK_INT >= 31) app.getSystemService(android.os.VibratorManager::class.java).defaultVibrator
                else @Suppress("DEPRECATION") app.getSystemService(android.os.Vibrator::class.java)
            vib?.cancel()
        } catch (_: Exception) {}
        try { focus?.let { app.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) } } catch (_: Exception) {}
        focus = null
        // 2026-12-06 15:52 ("the player was closed completely, not paused for the alert only"): it plays on after the
        // alert — a station paused meanwhile (its stream closed after a while) is opened again, live.
        if (resumeOk && pausedPlayer && set.value.resume) {
            ServerLog.log("alarm", "timer", "", "", true, "Timer: alert over — the player plays on")
            h.postDelayed({ try { appPlayer().resume() } catch (_: Throwable) {} }, 400)
        }
        pausedPlayer = false
        val was = run.value.ringing
        saveRun(app, TimerRun())
        try { app.stopService(Intent(app, TimerService::class.java)) } catch (_: Exception) {}
        try { app.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID) } catch (_: Exception) {}
        TimerActivity.close()
        if (was) ServerLog.log("alarm", "timer", "", "", true, "Timer: stopped")
    }

    // ------------------------------------------------------------------------------------------------ notifications

    private fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_RUN) == null) nm.createNotificationChannel(NotificationChannel(CH_RUN, "Timer running", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null); enableVibration(false) })
        if (nm.getNotificationChannel(CH_RING) == null) nm.createNotificationChannel(NotificationChannel(CH_RING, "Timer: time's up", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false) })
    }

    private fun action(ctx: Context, act: String, n: Int = 0) = PendingIntent.getBroadcast(ctx, (act + n).hashCode(),
        Intent(ctx, AlarmReceiver::class.java).setAction(act).putExtra("n", n), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** While it runs: a quiet notification counting down (with Cancel); gone when not running. */
    private fun notifyRunning(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val r = run.value
        if (r.ringing) return
        if (!r.active) { try { nm.cancel(NOTIF_ID) } catch (_: Exception) {}; return }
        channels(ctx)
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, app.vlcinterface.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(ctx, CH_RUN).setSmallIcon(app.vlcinterface.R.drawable.ic_stat_cone).setContentIntent(open).setOngoing(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .addAction(Notification.Action.Builder(null, "Cancel timer", action(ctx, ACTION_STOP)).build())
        if (r.paused) b.setContentTitle("Timer paused").setContentText(fmt(r.left) + " left")
        else b.setContentTitle("Timer · ${r.total} min").setWhen(r.endAt).setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
        try { nm.notify(NOTIF_ID, b.build()) } catch (_: Exception) {}
    }

    /** The ringing notification: full screen over the lock screen, with Stop and +1 min. */
    fun ringNotification(ctx: Context): Notification {
        channels(ctx)
        val screen = PendingIntent.getActivity(ctx, 1, Intent(ctx, TimerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(ctx, CH_RING).setSmallIcon(app.vlcinterface.R.drawable.ic_stat_cone)
            .setContentTitle("Time's up").setContentText("Timer · ${run.value.total} min").setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true).setFullScreenIntent(screen, true).setContentIntent(screen)
            .addAction(Notification.Action.Builder(null, "Stop", action(ctx, ACTION_STOP)).build())
            .addAction(Notification.Action.Builder(null, "+1 min", action(ctx, ACTION_ADD, 1)).build())
            .build()
    }

    fun fmt(ms: Long): String {
        val s = (ms + 999) / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    fun soundLabel(s: TimerSet = set.value): String = when {
        s.sound == "beep" -> "Timer beeps"
        s.sound.isEmpty() -> "Phone's alarm sound"
        else -> s.soundName.ifEmpty { "Chosen sound" }
    }
}

/** Keeps the app alive (foreground) while the timer rings. */
class TimerService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        app.vlcinterface.App.entered("the timer ringing")
        // Started with startForegroundService: in the foreground first, always — even when it ends at once (stopped
        // meanwhile); Android ends the whole app otherwise ("did not start in time", 2026-12-06 15:54: the player died).
        try { startForeground(ClockTimer.NOTIF_ID, ClockTimer.ringNotification(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) }
        catch (e: Exception) {
            try { startForeground(ClockTimer.NOTIF_ID, ClockTimer.ringNotification(this)) } catch (e2: Exception) {
                ServerLog.log("alarm", "timer", "", "", false, "Timer: couldn't go to the foreground (${e2.javaClass.simpleName}: ${e2.message})")
            }
        }
        if (!ClockTimer.run.value.ringing) { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        ClockTimer.ring(this)
        // The screen too when the phone is in use (the full-screen notification only shows it when locked / off).
        try { startActivity(Intent(this, TimerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        return START_NOT_STICKY
    }
}
