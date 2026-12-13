package app.prj007

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The phone's notifications for the full-screen clock (request 297, 2026-12-13 23:17): every app's except prj007's own.
 * Needs Android's "Notification access" for prj007 (given once, in Android's settings).
 *
 * Battery (no self-running watcher): Android keeps a notification reader connected all the time once allowed. This one
 * asks Android to disconnect it unless the full-screen clock is on screen ([want]), and to connect it again when the
 * clock opens — nothing of it runs otherwise. Android connects it once after the phone starts: it disconnects itself
 * at once, and the start guard closes the process as for any start nothing of yours asked for.
 */
class NotifListen : NotificationListenerService() {
    override fun onCreate() { super.onCreate(); starting = true }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this; starting = false
        if (!wanted) { try { requestUnbind() } catch (_: Throwable) {}; return }
        refresh()
    }

    override fun onListenerDisconnected() { super.onListenerDisconnected(); if (instance === this) instance = null; items.value = emptyList(); starting = false }
    override fun onDestroy() { if (instance === this) instance = null; starting = false; super.onDestroy() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) { if (wanted) refresh() }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) { if (wanted) refresh() }

    private val labels = HashMap<String, String>()
    private fun label(pkg: String): String = labels.getOrPut(pkg) {
        try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { pkg.substringAfterLast('.') }
    }

    private fun refresh() {
        val all = try { activeNotifications?.toList() ?: emptyList() } catch (_: Exception) { emptyList() }
        items.value = all.asSequence()
            .filter { it.packageName != packageName && it.packageName != "app.vlcinterface" }
            .mapNotNull { sbn ->
                val n = sbn.notification ?: return@mapNotNull null
                val ex = n.extras
                val title = ex?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val lines = ex?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") { it.toString() }
                val text = (ex?.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: lines ?: ex?.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
                // A group's summary only repeats its children (shown one by one); empty ones say nothing.
                if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0 && all.any { it.groupKey == sbn.groupKey && it.key != sbn.key }) return@mapNotNull null
                if (title.isEmpty() && text.isEmpty()) return@mapNotNull null
                Item(sbn.key, label(sbn.packageName), title, text, sbn.postTime)
            }
            .sortedByDescending { it.time }.toList()
    }

    data class Item(val key: String, val app: String, val title: String, val text: String, val time: Long)

    companion object {
        val items = MutableStateFlow<List<Item>>(emptyList())
        @Volatile var instance: NotifListen? = null
        /** Connected by Android and not settled yet (the start guard waits for it). */
        @Volatile var starting = false
        @Volatile var wanted = false

        /** prj007 is allowed in Android's "Notification access". */
        fun granted(ctx: Context): Boolean = try {
            androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
        } catch (_: Exception) { false }

        /** The full-screen clock shows ([on]) or went: the reader is connected for it, disconnected after. */
        fun want(ctx: Context, on: Boolean) {
            wanted = on
            if (on) {
                if (!granted(ctx)) return
                val i = instance
                if (i != null) i.refresh()
                else try { requestRebind(ComponentName(ctx, NotifListen::class.java)) } catch (_: Throwable) {}
            } else {
                items.value = emptyList()
                try { instance?.requestUnbind() } catch (_: Throwable) {}
            }
        }

        fun openSettings(ctx: Context) {
            try { ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }
}
