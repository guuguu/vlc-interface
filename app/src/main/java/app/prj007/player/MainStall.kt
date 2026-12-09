package app.prj007.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import app.prj007.data.ServerLog

/**
 * 2026-12-08 22:54 ("the player and the VU meters freeze for ~0.5 s, sometimes only 4 s apart, local songs too"): a
 * watch on the screen's thread. A small background thread asks it to answer every 200 ms; when it doesn't answer for
 * 300 ms, what it is busy with right then (its call stack) is taken, and when it answers again the freeze is written in
 * the Player log as an error (so it is in the error log) with its length and that stack — at most 30 per app run.
 * Costs nothing noticeable: one tiny message to the screen's thread every 200 ms.
 */
object MainStall {
    @Volatile private var answered = 0L
    /** Freezes seen in this run: count and the last one (when, how long, where in the app) — for Phone capabilities. */
    @Volatile var count = 0
    @Volatile var last: Triple<Long, Long, String>? = null
    private var started = false
    private var logged = 0

    // 2026-12-09 00:15 ("do not create an overviewing service to eat battery by itself"): the watch runs only while the app
    // is open on screen; otherwise its thread sleeps on a lock — no timer, no wake-up — until the app comes back.
    private val gate = Object()
    @Volatile private var awake = false
    /** The app's screen is shown (MainActivity resumed) / gone. */
    fun wake() { synchronized(gate) { awake = true; gate.notifyAll() } }
    fun sleep() { awake = false }

    fun start() {
        if (started) return
        started = true
        val h = Handler(Looper.getMainLooper())
        val main = Looper.getMainLooper().thread
        Thread({
            val pong = Runnable { answered = SystemClock.uptimeMillis() }
            while (true) {
                try {
                    synchronized(gate) { while (!awake) gate.wait() }
                    val asked = SystemClock.uptimeMillis()
                    answered = 0L
                    h.post(pong)
                    var stack: Array<StackTraceElement>? = null
                    while (answered == 0L) {
                        Thread.sleep(25)
                        val late = SystemClock.uptimeMillis() - asked
                        if (stack == null && late >= 300) stack = main.stackTrace
                        if (late > 30_000 || !awake) break        // left the screen / asleep: not a freeze worth noting
                    }
                    val took = (if (answered > 0) answered else SystemClock.uptimeMillis()) - asked
                    val st = stack
                    if (st != null && took in 300..30_000 && awake) {
                        count++
                        last = Triple(System.currentTimeMillis(), took, st.firstOrNull { it.className.startsWith("app.prj007") }?.let { "${it.className.substringAfterLast('.')}.${it.methodName}" } ?: (st.firstOrNull()?.toString() ?: ""))
                    }
                    if (st != null && took in 300..30_000 && awake && logged < 30) {
                        logged++
                        val where = st.take(18).joinToString("\n") { "  at " + it.toString() }
                        ServerLog.log("player", "stall", "", "", false, "The screen stopped for $took ms (the player, lists and meters froze) — busy with:", where)
                    }
                    Thread.sleep(200)
                } catch (_: InterruptedException) { return@Thread } catch (_: Throwable) { try { Thread.sleep(1000) } catch (_: Exception) {} }
            }
        }, "prj007-stall-watch").apply { isDaemon = true; priority = Thread.MIN_PRIORITY + 1 }.start()
    }
}
