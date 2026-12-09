package app.prj007.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Anything that moves on screen stops when nothing of the app is seen (2026-12-09 00:34 / 00:36: "VU meters, visualisation,
 * clock drawings and movement, title autoscroll, anything that moves" — screen off is a throttle by itself).
 *
 * What Compose draws frame by frame (meters, visualisations, scrolling names, animations) already stops by itself when its
 * window isn't shown. The loops that move or refresh things with plain waits (clock seconds, the clock walking round the
 * screen, the meters' idle check, scrolling titles' pauses, counters, refreshed values) call [await] each round: while no
 * window of the app is shown (the app, the alarm / timer screens, the clock screen saver) they sleep — no wake-ups — and
 * carry on when one is shown again.
 */
object UiAlive {
    private val shown = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val any = MutableStateFlow(false)
    fun show(who: String) { val was = any.value; shown.add(who); any.value = true; if (!was) try { app.prj007.player.Idle.kick() } catch (_: Throwable) {} }
    fun anyShown(): Boolean = any.value
    fun hide(who: String) { shown.remove(who); any.value = shown.isNotEmpty() }
    /** Returns at once while a window of the app is shown; otherwise waits until one is. */
    suspend fun await() { if (!any.value) any.first { it } }
}
