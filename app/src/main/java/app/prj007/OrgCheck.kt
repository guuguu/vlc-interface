package app.prj007

import android.content.ComponentName
import android.content.Context
import app.prj007.data.ServerLog

/**
 * Debugging checks for the code reorganisation and Plex (2026-12-10 01:00, "set debugging logs to cover these possible
 * issues"). Once after each install / update, in the background, written to the "selfcheck" debugging log; anything
 * wrong is an error line, so it shows in "Collect error logs". Checks what a build can't: the moved ReplayGain service
 * is found by Android at its new place, the MP3 encoder's native functions answer under their new names, the shared
 * date formatter gives the same text as before for every pattern the app uses, the web clients share one connection
 * pool, and where Plex stands.
 */
object OrgCheck {
    private const val LOG = "selfcheck"

    fun run(ctx: Context, updated: Boolean) {
        if (!updated) return
        Thread({
            try { Thread.sleep(15_000) } catch (_: InterruptedException) {}       // after the start's own work
            val bad = ArrayList<String>()
            fun ok(msg: String) = ServerLog.log(LOG, "check", "", "", true, msg)
            fun fail(msg: String, detail: String = "") { bad += msg; ServerLog.log(LOG, "check", "", "", false, msg, detail) }

            // 1. The ReplayGain scan service moved to sources.replaygain: the manifest must name it there.
            try {
                ctx.packageManager.getServiceInfo(ComponentName(ctx, app.prj007.sources.replaygain.RgScanService::class.java), 0)
                ok("ReplayGain scan service found at its new place (sources.replaygain)")
            } catch (e: Exception) { fail("ReplayGain scan service NOT found by Android (manifest name): ${e.javaClass.simpleName}") }

            // 2. MP3 encoder (radio song saving): native functions renamed to Java_app_prj007_sources_radio_Mp3Encoder_*.
            try {
                val v = app.prj007.sources.radio.Mp3Encoder.version
                if (v.isNotEmpty()) ok("MP3 encoder answers (LAME $v)") else fail("MP3 encoder doesn't answer: native library not loaded or names not matching")
            } catch (e: Throwable) { fail("MP3 encoder check failed: ${e.javaClass.simpleName}: ${e.message}") }

            // 3. Dates: every pattern the app uses, the new shared formatter against the old one (same text expected).
            val t = System.currentTimeMillis()
            val patterns = listOf("yyyy-MM-dd HH:mm", "HH:mm", "h:mm a", "EEE d MMM, HH:mm", "EEE d MMM", "d MMM yyyy, HH:mm",
                "dd MMM HH:mm", "yyyy-MM-dd HH:mm:ss", "yyyyMMdd", "yyyyMMdd_HHmmss", "yyyyMMdd-HHmmss", "yyyyMMdd-HHmm",
                "yyyy-MM-dd", "LLLL yyyy", "d MMM, HH:mm", "EEE HH:mm", "yy_MM_dd_HH_mm", "d MMM yyyy HH:mm")
            var same = 0
            for (p in patterns) for (us in listOf(false, true)) {
                val loc = if (us) java.util.Locale.US else java.util.Locale.getDefault()
                val old = try { java.text.SimpleDateFormat(p, loc).format(java.util.Date(t)) } catch (e: Exception) { "!" + e.javaClass.simpleName }
                val new = try { app.prj007.util.Fmt.at(p, t, us = us) } catch (e: Exception) { "!" + e.javaClass.simpleName }
                if (old == new) same++ else ServerLog.log(LOG, "dates", "", "", !new.startsWith("!"),
                    "Date text differs for \"$p\" (${loc.toLanguageTag()}): before \"$old\", now \"$new\"")
            }
            ok("Dates: $same of ${patterns.size * 2} patterns give the same text as before")

            // 4. One web client: the others made from Net.base share its connections and threads.
            try {
                val b = app.prj007.sources.Net.base
                val shared = app.prj007.sources.Net.http.connectionPool === b.connectionPool && app.prj007.sources.Net.client(10).dispatcher === b.dispatcher
                if (shared) ok("Web clients share one connection pool and dispatcher") else fail("Web clients don't share the connection pool")
            } catch (e: Throwable) { fail("Web client check failed: ${e.message}") }

            // 5. Plex: where it stands (nothing is asked from the server here).
            val px = app.prj007.sources.plex.Plex.state.value
            ok("Plex: " + if (!px.signedIn) "not signed in" else "signed in as ${px.user.ifEmpty { "?" }}, ${px.servers.size} server(s), " +
                "chosen ${px.server?.name ?: "none"}, last address ${px.base.ifEmpty { "none yet" }}, write progress ${if (px.writeProgress) "on" else "off"}")

            ServerLog.log(LOG, "check", "", "", bad.isEmpty(),
                if (bad.isEmpty()) "Checks after the update: all fine" else "Checks after the update: ${bad.size} problem(s) — " + bad.joinToString("; "))
        }, "prj007-orgcheck").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }
}
