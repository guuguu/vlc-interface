package app.vlcinterface

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * 2026-12-06 19:55: any start of the app's process in the background (not by opening it) shows a quiet notification —
 * "vlc interface started in the background", then what started it — for as long as the process runs in the background.
 * It goes when the screen opens, when the app ends itself (an unsolicited start after Exit, nothing to do, Exit), and
 * one left by a process Android ended is removed at the next start.
 */
object BgStartNote {
    private const val CH = "bg_start"
    private const val ID = 7320
    @Volatile private var shown = false

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    fun show(ctx: Context, text: String) {
        try {
            val n = nm(ctx)
            if (n.getNotificationChannel(CH) == null) n.createNotificationChannel(
                NotificationChannel(CH, "Started in the background", NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null); enableVibration(false) })
            val open = PendingIntent.getActivity(ctx, 7320, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
            n.notify(ID, Notification.Builder(ctx, CH).setSmallIcon(R.drawable.ic_stat_cone)
                .setContentTitle("vlc interface started in the background").setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setOnlyAlertOnce(true)
                .setShowWhen(true).setWhen(System.currentTimeMillis()).build())
            shown = true
        } catch (_: Exception) {}
    }

    /** Text changed only when it's showing. */
    fun update(ctx: Context, text: String) { if (shown) show(ctx, text) }

    fun off(ctx: Context = App.instance) {
        try { nm(ctx).cancel(ID) } catch (_: Exception) {}
        shown = false
    }

    /** The app ends itself now: the notification first. */
    fun killSelf() {
        try { off() } catch (_: Throwable) {}
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
