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
    private var started = false
    private var logged = 0

    fun start() {
        if (started) return
        started = true
        val h = Handler(Looper.getMainLooper())
        val main = Looper.getMainLooper().thread
        Thread({
            val pong = Runnable { answered = SystemClock.uptimeMillis() }
            while (true) {
                try {
                    val asked = SystemClock.uptimeMillis()
                    answered = 0L
                    h.post(pong)
                    var stack: Array<StackTraceElement>? = null
                    while (answered == 0L) {
                        Thread.sleep(25)
                        val late = SystemClock.uptimeMillis() - asked
                        if (stack == null && late >= 300) stack = main.stackTrace
                        if (late > 30_000) break                  // asleep / debugger: not a freeze worth noting
                    }
                    val took = (if (answered > 0) answered else SystemClock.uptimeMillis()) - asked
                    val st = stack
                    if (st != null && took in 300..30_000 && logged < 30) {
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
