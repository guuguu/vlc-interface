package app.prj007.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared time and date text (organisation 2026-12-10): one place instead of a formatter made at every use.
 * Formatters are kept per pattern and language, and are safe to use from any thread.
 */
object Fmt {
    private val cache = ConcurrentHashMap<String, DateTimeFormatter>()

    private fun formatter(pattern: String, us: Boolean): DateTimeFormatter {
        val loc = if (us) Locale.US else Locale.getDefault()
        return cache.getOrPut(pattern + '|' + loc.toLanguageTag()) { DateTimeFormatter.ofPattern(pattern, loc) }
    }

    /**
     * [t] (ms since 1970, default now) as [pattern]. [zone]: the time zone (default the phone's);
     * [us]: English month and day names (for file names and logs), otherwise the phone's language.
     */
    fun at(pattern: String, t: Long = System.currentTimeMillis(), zone: TimeZone? = null, us: Boolean = false): String = try {
        formatter(pattern, us).format(Instant.ofEpochMilli(t).atZone(zone?.toZoneId() ?: ZoneId.systemDefault()))
    } catch (e: Exception) {
        // Never a crash over a date: the old formatter instead, noted once per pattern in the "selfcheck" debugging log.
        if (failed.add(pattern)) try { app.prj007.data.ServerLog.log("selfcheck", "dates", "", "", false,
            "Date pattern \"$pattern\" not handled by the new formatter (${e.javaClass.simpleName}): old one used") } catch (_: Throwable) {}
        java.text.SimpleDateFormat(pattern, if (us) Locale.US else Locale.getDefault()).apply { if (zone != null) timeZone = zone }.format(java.util.Date(t))
    }
    private val failed = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    /** A formatter kept for repeated use: `val f = Fmt.of("HH:mm"); f(t)`. */
    fun of(pattern: String, zone: TimeZone? = null, us: Boolean = false): (Long) -> String = { t -> at(pattern, t, zone, us) }
}

/** A play time as m:ss, or h:mm:ss from one hour; 0 or less → "0:00". */
fun fmtTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val s = ms / 1000
    val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
