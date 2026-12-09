package app.prj007.player

import android.os.Handler
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 2026-12-09 00:39 (recheck, third approach — what wakes the phone): the player's watches (end of song, stalled stream,
 * calls, sleep fade, radio sound / titles), the output check, the volume keeper, the mobile-data counter and the radio
 * recording's tick ran every 0.5–3 s for as long as the app ran — also paused, with the screen off: several wake-ups a
 * second for nothing. Now, while nothing plays, nothing is about to play or needs watching (a call pause, a sleep timer, a
 * station reconnecting) and no window of the app is shown, they look every 30 s instead; they're run at once again when
 * a window is shown or playback starts ([kick]). Their own logic is unchanged.
 */
object Idle {
    private val regs = java.util.concurrent.CopyOnWriteArraySet<Pair<Handler, Runnable>>()
    /** Bumped on every [kick]: coroutines waiting the long way wake on it. */
    val kicks = MutableStateFlow(0)

    /** Nothing to watch closely now. */
    fun slow(): Boolean = !app.prj007.ui.UiAlive.anyShown() && !(try { app.prj007.App.instance.player.watchNeeded() } catch (_: Throwable) { true })

    /** The delay before a watch's next look: [normal], or 30 s while idle; the watch is noted, to be run at once by [kick]. */
    fun period(h: Handler, r: Runnable, normal: Long): Long {
        regs.add(h to r)
        return if (slow()) maxOf(normal, 30_000L) else normal
    }

    /** Something to watch closely again (a window shown, playback starting): every noted watch looks now. */
    fun kick() {
        kicks.value = kicks.value + 1
        for ((h, r) in regs) { h.removeCallbacks(r); h.post(r) }
    }
}
