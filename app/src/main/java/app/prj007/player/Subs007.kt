package app.prj007.player

import android.content.Context
import android.net.Uri

/**
 * Subtitle files for engine007's video player (2026-12-10, libVLC removed): SRT, WebVTT, SSA / ASS (text only, the
 * styling tags dropped), MicroDVD (.sub, frame numbers at the video's frame rate) and MPL2. Read once into cues; the
 * player shows the cue at the playing time plus the subtitle delay, so a delay works both ways.
 */
object Subs007 {
    class Cue(val start: Long, val end: Long, val text: String)

    /**
     * [scale]: the cues' times stretched by it (request 366 — a subtitle timed for another frame rate, e.g. made for
     * 23.976 fps on a 25 fps video, drifts ~2.6 s a minute); [base] the file's own cues.
     */
    class Track(val name: String, val uri: String, val cues: List<Cue>, val scale: Double = 1.0, val base: List<Cue> = cues) {
        /** The same file with its times stretched by [k] (1 = as in the file). */
        fun scaled(k: Double): Track = if (k == scale) this else
            Track(name, uri, if (k == 1.0) base else base.map { Cue(Math.round(it.start * k), Math.round(it.end * k), it.text) }, k, base)
        private var last = 0
        /** The text to show at [ms] ("" = none); cues that overlap are shown together. */
        fun at(ms: Long): String {
            if (cues.isEmpty()) return ""
            var i = last.coerceIn(0, cues.size - 1)
            if (cues[i].start > ms) {
                // Jumped back: search from the start (binary search by start time).
                var lo = 0; var hi = cues.size - 1
                while (lo < hi) { val m = (lo + hi + 1) / 2; if (cues[m].start <= ms) lo = m else hi = m - 1 }
                i = lo
            }
            while (i + 1 < cues.size && cues[i + 1].start <= ms) i++
            last = i
            val out = StringBuilder()
            var k = i
            // Earlier cues still running (overlaps), at most a few back.
            var back = 0
            while (k >= 0 && back < 6) {
                val c = cues[k]
                if (c.start <= ms && ms < c.end) { if (out.isNotEmpty()) out.insert(0, "\n"); out.insert(0, c.text) }
                k--; back++
            }
            return out.toString()
        }
    }

    fun read(ctx: Context, uri: Uri, fps: Float): Track? = try {
        val bytes = (if (uri.scheme == "file" || uri.scheme == null) java.io.File(uri.path ?: uri.toString()).readBytes()
            else ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }) ?: throw IllegalStateException("unreadable")
        val text = decode(bytes)
        val name = Uri.decode(uri.lastPathSegment ?: "subtitles").substringAfterLast('/')
        val ext = name.substringAfterLast('.', "").lowercase()
        val cues = when {
            ext == "ass" || ext == "ssa" || text.contains("[Events]") -> ass(text)
            ext == "vtt" || text.startsWith("WEBVTT") -> srt(text)
            text.trimStart().startsWith("{") && Regex("^\\{\\d+\\}\\{\\d*\\}", RegexOption.MULTILINE).containsMatchIn(text) -> microDvd(text, if (fps > 1f) fps else 25f)
            Regex("^\\[\\d+\\]\\[\\d*\\]", RegexOption.MULTILINE).containsMatchIn(text) -> mpl2(text)
            else -> srt(text)
        }.filter { it.text.isNotBlank() && it.end > it.start }.sortedBy { it.start }
        if (cues.isEmpty()) null else Track(name, uri.toString(), cues)
    } catch (_: Exception) { null }

    private fun decode(b: ByteArray): String {
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) return String(b, 3, b.size - 3, Charsets.UTF_8)
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16LE)
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, 2, b.size - 2, Charsets.UTF_16BE)
        val u = String(b, Charsets.UTF_8)
        return if (u.contains('�')) String(b, charset("windows-1252")) else u
    }

    /** "00:01:02,345" / "01:02.345" / "1:02:03.45" → ms. */
    private fun time(s: String): Long? {
        val t = s.trim().replace(',', '.')
        val parts = t.split(':')
        if (parts.size < 2 || parts.size > 3) return null
        val sec = parts.last().toDoubleOrNull() ?: return null
        val min = parts[parts.size - 2].toLongOrNull() ?: return null
        val hr = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
        return hr * 3_600_000 + min * 60_000 + (sec * 1000).toLong()
    }

    private val tags = Regex("<[^>]+>")
    private fun cleanHtml(s: String) = s.replace(tags, "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ")

    /** SRT and WebVTT: blocks with "start --> end" then the text. */
    private fun srt(text: String): List<Cue> {
        val out = ArrayList<Cue>()
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            val k = l.indexOf("-->")
            if (k > 0) {
                val a = time(l.substring(0, k).trim().split(' ').last())
                val b = time(l.substring(k + 3).trim().split(' ', '\t').first())
                i++
                val sb = StringBuilder()
                while (i < lines.size && lines[i].isNotBlank() && !lines[i].contains("-->")) { if (sb.isNotEmpty()) sb.append('\n'); sb.append(lines[i]); i++ }
                if (a != null && b != null) out += Cue(a, b, cleanHtml(sb.toString()).trim())
            } else i++
        }
        return out
    }

    /** SSA / ASS: "Dialogue:" lines; the Format line says where Start, End and Text are. */
    private fun ass(text: String): List<Cue> {
        val out = ArrayList<Cue>()
        var fields = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
        for (raw in text.replace("\r\n", "\n").split('\n')) {
            val l = raw.trim()
            if (l.startsWith("Format:", true) && fields.isNotEmpty() && l.lowercase().contains("start")) {
                fields = l.substringAfter(':').split(',').map { it.trim().lowercase() }
            } else if (l.startsWith("Dialogue:", true)) {
                val parts = l.substringAfter(':').split(',', limit = fields.size)
                if (parts.size < fields.size) continue
                val s = time(parts[fields.indexOf("start").coerceAtLeast(0)]) ?: continue
                val e = time(parts[fields.indexOf("end").coerceAtLeast(0)]) ?: continue
                val t = parts[fields.indexOf("text").let { if (it < 0) fields.size - 1 else it }]
                    .replace(Regex("\\{[^}]*\\}"), "").replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ")
                out += Cue(s, e, t.trim())
            }
        }
        return out
    }

    /** MicroDVD: {startFrame}{endFrame}text|second line. */
    private fun microDvd(text: String, fps: Float): List<Cue> {
        val out = ArrayList<Cue>()
        val re = Regex("^\\{(\\d+)\\}\\{(\\d*)\\}(.*)$")
        var rate = fps
        for (l in text.replace("\r\n", "\n").split('\n')) {
            val m = re.find(l.trim()) ?: continue
            val a = m.groupValues[1].toLongOrNull() ?: continue
            val b = m.groupValues[2].toLongOrNull() ?: (a + (rate * 3).toLong())
            val t = m.groupValues[3].replace(Regex("\\{[^}]*\\}"), "").replace('|', '\n')
            // A first line "{1}{1}23.976" gives the frame rate.
            if (a <= 1 && b <= 1 && t.trim().toFloatOrNull() != null) { rate = t.trim().toFloat(); continue }
            out += Cue((a * 1000 / rate).toLong(), (b * 1000 / rate).toLong(), t.trim())
        }
        return out
    }

    /** MPL2: [start][end]text, times in tenths of a second. */
    private fun mpl2(text: String): List<Cue> {
        val out = ArrayList<Cue>()
        val re = Regex("^\\[(\\d+)\\]\\[(\\d*)\\](.*)$")
        for (l in text.replace("\r\n", "\n").split('\n')) {
            val m = re.find(l.trim()) ?: continue
            val a = m.groupValues[1].toLongOrNull() ?: continue
            val b = m.groupValues[2].toLongOrNull() ?: (a + 30)
            out += Cue(a * 100, b * 100, m.groupValues[3].replace('|', '\n').replace("/", "").trim())
        }
        return out
    }
}
