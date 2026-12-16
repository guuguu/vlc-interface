package app.prj007.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.SubtitleParser

/**
 * Every line of a subtitle inside a video (2026-12-16 20:11 / 20:12, request 332: "choosing the line heard is not
 * syncing" / "on embedded subtitles i still cannot see the entire content"). The player only hands over a subtitle's
 * lines as they come up, so they can't be listed ahead nor moved earlier. Here the whole file is read once (Matroska:
 * .mkv / .webm; SubRip text tracks), the lines kept with their times, and written as an .srt kept in the app — the video
 * then uses it like any subtitle file: the whole list, and a sync in both directions.
 */
@UnstableApi
object EmbeddedSubs {
    fun canRead(uri: String): Boolean = uri.substringBefore('?').lowercase().let { it.endsWith(".mkv") || it.endsWith(".webm") || it.endsWith(".mka") }

    /** The text subtitle tracks of the file, in their order, each with its language and its lines. Null: couldn't be read. */
    fun read(factory: DataSource.Factory, url: String, progress: (Float) -> Unit, cancelled: () -> Boolean): List<Pair<String, List<Subs007.Cue>>>? {
        val uri = if (url.startsWith("/")) Uri.fromFile(java.io.File(url)) else Uri.parse(url)
        val ext = MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED, MatroskaExtractor.FLAG_EMIT_RAW_SUBTITLE_DATA)
        val outs = java.util.TreeMap<Int, Out>()
        ext.init(object : ExtractorOutput {
            override fun track(id: Int, type: Int): TrackOutput = outs.getOrPut(id) { Out() }
            override fun endTracks() {}
            override fun seekMap(seekMap: SeekMap) {}
        })
        val ph = PositionHolder()
        var ds = factory.createDataSource()
        return try {
            val len = ds.open(DataSpec.Builder().setUri(uri).build())
            var input: ExtractorInput = DefaultExtractorInput(ds, 0, len)
            var last = 0f
            while (!cancelled()) {
                val r = ext.read(input, ph)
                if (r == Extractor.RESULT_END_OF_INPUT) break
                if (r == Extractor.RESULT_SEEK) {
                    ds.close(); ds = factory.createDataSource()
                    val l2 = ds.open(DataSpec.Builder().setUri(uri).setPosition(ph.position).build())
                    input = DefaultExtractorInput(ds, ph.position, if (l2 == C.LENGTH_UNSET.toLong()) C.LENGTH_UNSET.toLong() else ph.position + l2)
                }
                if (len > 0) { val f = input.position.toFloat() / len; if (f - last >= 0.01f) { last = f; progress(f.coerceIn(0f, 1f)) } }
            }
            if (cancelled()) null
            else outs.values.filter { it.text }.map { o -> (o.format?.language ?: "") to o.cues.sortedBy { it.start } }
        } catch (e: Exception) {
            android.util.Log.w("prj007", "embedded subtitles: ${e.message}")
            null
        } finally { try { ds.close() } catch (_: Exception) {} }
    }

    /** One track of the file: its lines kept when it's a SubRip text track; everything else read and dropped. */
    private class Out : TrackOutput {
        var format: Format? = null
        val text get() = format?.sampleMimeType == MimeTypes.APPLICATION_SUBRIP
        val cues = ArrayList<Subs007.Cue>()
        private var buf = ByteArray(4096)
        private var n = 0
        private val skip = ByteArray(16 * 1024)

        override fun format(format: Format) { this.format = format }

        override fun sampleData(input: DataReader, length: Int, allowEndOfInput: Boolean, sampleDataPart: Int): Int {
            if (!text) return input.read(skip, 0, minOf(length, skip.size))
            if (n + length > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, n + length))
            val r = input.read(buf, n, length)
            if (r > 0) n += r
            return r
        }

        override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            if (!text) { data.skipBytes(length); return }
            if (n + length > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, n + length))
            data.readBytes(buf, n, length); n += length
        }

        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
            if (!text) return
            val from = (n - offset - size).coerceAtLeast(0)
            val s = String(buf, from, size.coerceAtMost(n - from), Charsets.UTF_8)
            n = 0
            // The raw SubRip sample: "1\n00:00:00,000 --> HH:MM:SS,mmm\n<text>" — the end is the line's duration.
            val lines = s.split('\n')
            val arrow = lines.indexOfFirst { it.contains("-->") }
            val dur = if (arrow >= 0) srtMs(lines[arrow].substringAfter("-->").trim()) else 3000L
            val body = (if (arrow >= 0) lines.drop(arrow + 1) else lines).joinToString("\n")
                .replace(Regex("<[^>]+>"), "").replace(Regex("\\{\\\\[^}]*\\}"), "").trim()
            if (body.isEmpty()) return
            val start = timeUs / 1000
            cues += Subs007.Cue(start, start + dur.coerceAtLeast(300L), body)
        }

        private fun srtMs(t: String): Long = try {
            val (hms, ms) = t.replace('.', ',').split(',').let { it[0] to (it.getOrNull(1)?.take(3)?.padEnd(3, '0') ?: "0") }
            val p = hms.split(':').map { it.trim().toLong() }
            ((p[0] * 60 + p[1]) * 60 + p[2]) * 1000 + ms.toLong()
        } catch (_: Exception) { 3000L }
    }

    /** Written as a SubRip file in the app: [name] (e.g. "Movie.en.srt") in its own folder per video. */
    fun writeSrt(dir: java.io.File, name: String, cues: List<Subs007.Cue>): java.io.File {
        dir.mkdirs()
        val f = java.io.File(dir, name)
        fun t(ms: Long) = "%02d:%02d:%02d,%03d".format(java.util.Locale.US, ms / 3600000, (ms / 60000) % 60, (ms / 1000) % 60, ms % 1000)
        f.writeText(buildString { cues.forEachIndexed { i, c -> append(i + 1).append('\n').append(t(c.start)).append(" --> ").append(t(c.end)).append('\n').append(c.text).append("\n\n") } })
        return f
    }
}
