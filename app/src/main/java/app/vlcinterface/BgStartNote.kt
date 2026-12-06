package app.vlcinterface

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/**
 * "vlc interface is running" (2026-12-06 19:55 / 19:58): a quiet notification shown always while the app's process runs —
 * opened or started in the background (then saying what started it) — and gone whenever the process ends.
 *
 * It belongs to a small foreground service ([RunningService]): when the process is ended — by the app itself, by Exit,
 * or by Android — Android removes the service's notification with it, so it never stays behind. Where Android doesn't
 * let a service start (some background starts on Android 12+), a plain notification is shown instead and removed when
 * the app ends itself; one left over by a process Android ended goes at the next start.
 */
object BgStartNote {
    private const val CH = "running"
    const val ID = 7320
    @Volatile var text = "Running"
        private set
    @Volatile private var asService = false

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    fun build(ctx: Context): Notification {
        val n = nm(ctx)
        if (n.getNotificationChannel(CH) == null) n.createNotificationChannel(
            NotificationChannel(CH, "App running", NotificationManager.IMPORTANCE_MIN).apply { setSound(null, null); enableVibration(false); setShowBadge(false) })
        val open = PendingIntent.getActivity(ctx, ID, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(ctx, CH).setSmallIcon(R.drawable.ic_stat_cone)
            .setContentTitle(ctx.getString(R.string.app_name) + " is running").setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setOnlyAlertOnce(true)
            .setOngoing(true).setShowWhen(false).build()
    }

    /** Shown (or its text changed). */
    fun show(ctx: Context, t: String) {
        text = t
        if (asService) { try { nm(ctx).notify(ID, build(ctx)) } catch (_: Exception) {}; return }
        try {
            ctx.startForegroundService(Intent(ctx, RunningService::class.java))
            asService = true
        } catch (_: Exception) {
            // Not allowed now (background start): a plain one, removed when the app ends itself.
            try { nm(ctx).notify(ID, build(ctx)) } catch (_: Exception) {}
        }
    }

    fun update(ctx: Context, t: String) = show(ctx, t)

    fun off(ctx: Context = App.instance) {
        try { ctx.stopService(Intent(ctx, RunningService::class.java)) } catch (_: Exception) {}
        try { nm(ctx).cancel(ID) } catch (_: Exception) {}
        asService = false
    }

    /** The app ends itself now: the notification first. */
    fun killSelf() {
        try { off() } catch (_: Throwable) {}
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

/** Holds the "running" notification; ends with the process, and the notification with it. */
class RunningService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(BgStartNote.ID, BgStartNote.build(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(BgStartNote.ID, BgStartNote.build(this))
        } catch (_: Exception) { stopSelf() }
        return START_NOT_STICKY
    }
}
