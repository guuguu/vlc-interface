package app.prj007.player

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import app.prj007.data.ServerLog
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * "Notifications active" / "Notifications silenced" on the players' front (request 307, 2026-12-14 16:15–16:20).
 *
 * Silenced: playback ignores the other apps' notifications (Android's short "let me sound" request no longer pauses it,
 * 2026-12-06's pause-while-it-sounds), and — with Android's "Do Not Disturb access" given to prj007 — Do Not Disturb is
 * switched on in a mode that lets calls (they still ring and pause the music), alarms and media through and keeps every
 * notification silent and still. Without that access only the first part works (the button says so once).
 *
 * Active again — by the button, Exit, a restart of the app — puts Do Not Disturb back exactly as it was (its mode and its
 * list of what may come through). After a crash, or Android ending the app, the next start does it (the state before is
 * kept in a small file until then). Always active at a start.
 */
object NotifQuiet {
    val silenced = MutableStateFlow(false)
    /** When a timed silence ends (ms); 0 = until turned back. */
    val until = MutableStateFlow(0L)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** The last length chosen in the window, minutes (remembered — 2026-12-14 16:33: "value set should not reset"). */
    fun lastMinutes(ctx: Context): Int = try { ctx.getSharedPreferences("uiChoices", Context.MODE_PRIVATE).getInt("notifQuietMin", 60) } catch (_: Exception) { 60 }
    fun setLastMinutes(ctx: Context, m: Int) { try { ctx.getSharedPreferences("uiChoices", Context.MODE_PRIVATE).edit().putInt("notifQuietMin", m).apply() } catch (_: Exception) {} }

    /**
     * Silenced for [minutes] (null = until turned back). The end isn't a phone alarm (no wake-ups): it runs in the app,
     * so with the screen off it comes when the phone next wakes; Exit / a restart / the next start end it in any case.
     */
    fun silenceFor(ctx: Context, minutes: Int?) {
        val end = if (minutes == null) 0L else System.currentTimeMillis() + minutes * 60_000L
        until.value = end
        if (!silenced.value) silence(ctx)
        else ServerLog.log("player", "notif", "", "", true, "Notifications silenced " + if (minutes == null) "until turned back" else "for $minutes min")
        main.removeCallbacksAndMessages(null)
        if (end > 0) main.postDelayed({ if (silenced.value && until.value == end) activate(ctx.applicationContext, "its time was up") }, end - System.currentTimeMillis())
    }
    /** Shown once when silenced without the access: "" = nothing to say. */
    val note = MutableStateFlow("")
    /** The helper after silencing (309): where apps that ignore Do Not Disturb are switched off; "" = none. Once a session. */
    val dndHelp = MutableStateFlow("")
    private var dndHelpShown = false

    /**
     * Request 309 (2026-12-14 16:57): the paths, for this phone's Android (and Samsung's One UI), to stop an app sounding
     * through Do Not Disturb. Which apps do can't be read by prj007 — that needs the notification reader Play Protect
     * blocks (298) — so the helper shows where to look.
     */
    fun dndPaths(): String {
        val v = Build.VERSION.SDK_INT
        val av = Build.VERSION.RELEASE ?: "$v"
        val samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)
        val head = "Calls and alarms still come through. Some apps can still sound: those allowed through Do Not Disturb, or with a notification category set to ignore it. To stop one (Android $av" + (if (samsung) ", Samsung" else "") + "):\n\n"
        val list = if (samsung) when {
            v >= 34 -> "• Allowed apps: Settings → Notifications → Do not disturb → App notifications — remove the app.\n" +
                "• Per category: Settings → Apps → the app → Notifications → Notification categories → the category → switch off \"Ignore Do not disturb\"."
            else -> "• Allowed apps: Settings → Notifications → Do not disturb → Allowed during Do not disturb → Apps — remove the app.\n" +
                "• Per category: Settings → Apps → the app → Notifications → the category → switch off \"Ignore Do not disturb\"."
        } else when {
            v >= 35 -> "• Allowed apps: Settings → Modes → Do Not Disturb → Apps — remove the app.\n" +
                "• Per category: Settings → Apps → the app → Notifications → the category → switch off \"Override Do Not Disturb\"."
            else -> "• Allowed apps: Settings → Sound & vibration → Do Not Disturb → Apps — remove the app.\n" +
                "• Per category: Settings → Apps → the app → Notifications → the category → switch off \"Override Do Not Disturb\"."
        }
        return head + list
    }

    /** Opens the phone's Do Not Disturb settings (else its notification settings). */
    fun openDndSettings(ctx: Context) {
        for (a in listOf("android.settings.ZEN_MODE_SETTINGS", "android.settings.NOTIFICATION_SETTINGS", android.provider.Settings.ACTION_SOUND_SETTINGS)) {
            try { ctx.startActivity(Intent(a).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: Exception) {}
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("notifquiet", Context.MODE_PRIVATE)
    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    fun granted(ctx: Context): Boolean = try { nm(ctx).isNotificationPolicyAccessGranted } catch (_: Exception) { false }

    fun toggle(ctx: Context) { if (silenced.value) activate(ctx, "the button") else silence(ctx) }

    fun silence(ctx: Context) {
        silenced.value = true
        val nm = nm(ctx)
        if (!granted(ctx)) {
            note.value = "Notifications won't pause the music now. To make them silent too, allow prj007 in Android's \"Do Not Disturb access\" (once)."
            ServerLog.log("player", "notif", "", "", true, "Notifications silenced: playback ignores them (no Do Not Disturb access — their sounds still play)")
            return
        }
        try {
            val p = prefs(ctx)
            if (!p.getBoolean("changed", false)) {
                val old = nm.notificationPolicy
                val e = p.edit().putBoolean("changed", true).putInt("filter", nm.currentInterruptionFilter)
                    .putInt("cat", old.priorityCategories).putInt("calls", old.priorityCallSenders).putInt("msgs", old.priorityMessageSenders)
                    .putInt("visual", old.suppressedVisualEffects)
                if (Build.VERSION.SDK_INT >= 30) e.putInt("conv", old.priorityConversationSenders)
                e.commit()
            }
            val cats = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS or
                NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA
            // 2026-12-14 16:50 (a Mattermost message was still heard): since Android 11 "priority conversations" come through
            // Do Not Disturb unless the policy says none — the 3-value policy left that as it was. Now none, and no
            // messages category: only calls, repeat callers, alarms and media.
            // 2026-12-14 16:52 ("hidden"): the silenced notifications don't show either — no pop-up on top, no screen waking,
            // no light, no status-bar icon, badge or always-on-display note; they wait in the notification list. (Calls and
            // alarms, let through, aren't touched by this.)
            val hide = NotificationManager.Policy.SUPPRESSED_EFFECT_PEEK or NotificationManager.Policy.SUPPRESSED_EFFECT_SCREEN_ON or
                NotificationManager.Policy.SUPPRESSED_EFFECT_LIGHTS or NotificationManager.Policy.SUPPRESSED_EFFECT_FULL_SCREEN_INTENT or
                NotificationManager.Policy.SUPPRESSED_EFFECT_STATUS_BAR or NotificationManager.Policy.SUPPRESSED_EFFECT_BADGE or
                NotificationManager.Policy.SUPPRESSED_EFFECT_AMBIENT
            nm.notificationPolicy = if (Build.VERSION.SDK_INT >= 30)
                NotificationManager.Policy(cats, NotificationManager.Policy.PRIORITY_SENDERS_ANY, NotificationManager.Policy.PRIORITY_SENDERS_ANY,
                    hide, NotificationManager.Policy.CONVERSATION_SENDERS_NONE)
            else NotificationManager.Policy(cats, NotificationManager.Policy.PRIORITY_SENDERS_ANY, NotificationManager.Policy.PRIORITY_SENDERS_ANY, hide)
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            ServerLog.log("player", "notif", "", "", true, "Notifications silenced: Do Not Disturb on (calls, alarms and media still come through; filter now " +
                nm.currentInterruptionFilter + ")")
            if (!dndHelpShown) { dndHelpShown = true; dndHelp.value = dndPaths() }
        } catch (e: Exception) {
            ServerLog.log("player", "notif", "", "", false, "Notifications silenced, but Do Not Disturb couldn't be switched on: ${e.message}")
        }
    }

    /** Active again: Do Not Disturb as it was before (if prj007 changed it). */
    fun activate(ctx: Context, why: String) {
        silenced.value = false; until.value = 0L; main.removeCallbacksAndMessages(null)
        restore(ctx, why)
    }

    /** At every start (a crash or Android ending the app left it silenced): put back what was there before. */
    fun onAppStart(ctx: Context) { silenced.value = false; until.value = 0L; restore(ctx, "the app's start") }

    private fun restore(ctx: Context, why: String) {
        val p = prefs(ctx)
        if (!p.getBoolean("changed", false)) return
        try {
            val nm = nm(ctx)
            if (granted(ctx)) {
                val pol = if (Build.VERSION.SDK_INT >= 30) NotificationManager.Policy(p.getInt("cat", 0), p.getInt("calls", 0), p.getInt("msgs", 0),
                        p.getInt("visual", 0), p.getInt("conv", NotificationManager.Policy.CONVERSATION_SENDERS_NONE))
                    else NotificationManager.Policy(p.getInt("cat", 0), p.getInt("calls", 0), p.getInt("msgs", 0), p.getInt("visual", 0))
                nm.notificationPolicy = pol
                nm.setInterruptionFilter(p.getInt("filter", NotificationManager.INTERRUPTION_FILTER_ALL))
            }
            ServerLog.log("player", "notif", "", "", true, "Notifications active again ($why): Do Not Disturb put back as it was")
        } catch (e: Exception) {
            ServerLog.log("player", "notif", "", "", false, "Notifications active again ($why), but Do Not Disturb couldn't be put back: ${e.message}")
        }
        p.edit().clear().commit()
    }

    fun openAccess(ctx: Context) {
        try { ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }
}
