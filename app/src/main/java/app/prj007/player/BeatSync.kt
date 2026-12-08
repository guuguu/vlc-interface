package app.prj007.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/**
 * Crossfade on a beat (2026-12-08 22:29, "only beat sync as possible, no big math"): where the next song's first sound
 * is. Its first seconds are decoded (the phone's decoder, off the main thread) and the first 10 ms with a level above
 * −50 dBFS is taken as its start — the silence before it is skipped, so that first sound lands on the beat of the song
 * ending. Nothing more: no tempo matching, no time-stretching.
 */
object BeatSync {
    /** Milliseconds of silence at the start of [url] (0 when it starts at once or can't be read; at most 8 s looked at). */
    fun leadInMs(ctx: Context, url: String): Long {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            when {
                url.startsWith("/") -> ex.setDataSource(url)
                url.startsWith("content://") || url.startsWith("file://") -> ex.setDataSource(ctx, Uri.parse(url), null)
                else -> ex.setDataSource(url, emptyMap())
            }
            val tr = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return 0L
            ex.selectTrack(tr)
            val f = ex.getTrackFormat(tr)
            val c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(f, null, null, 0)
            c.start()
            var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            var isFloat = false
            val info = MediaCodec.BufferInfo()
            val t0 = System.currentTimeMillis()
            var inDone = false
            var frames = 0L
            var acc = 0.0; var n = 0
            while (System.currentTimeMillis() - t0 < 4_000) {
                if (!inDone) {
                    val ii = c.dequeueInputBuffer(5_000)
                    if (ii >= 0) {
                        val b = c.getInputBuffer(ii)!!
                        val sz = ex.readSampleData(b, 0)
                        if (sz < 0) { c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { c.queueInputBuffer(ii, 0, sz, ex.sampleTime.coerceAtLeast(0), 0); ex.advance() }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, 5_000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = c.outputFormat
                    rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    isFloat = of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    continue
                }
                if (oi < 0) continue
                val ob = c.getOutputBuffer(oi)!!.order(ByteOrder.LITTLE_ENDIAN)
                ob.position(info.offset); ob.limit(info.offset + info.size)
                val block = (rate / 100).coerceAtLeast(1)
                while (ob.remaining() >= (if (isFloat) 4 else 2) * ch) {
                    var m = 0.0
                    for (k in 0 until ch) m += if (isFloat) ob.float.toDouble() else ob.short / 32768.0
                    m /= ch
                    acc += m * m; n++; frames++
                    if (n >= block) {
                        // −50 dBFS: the first sound (a quiet fade-in already counts as sound).
                        if (acc / n > 1e-5) { c.releaseOutputBuffer(oi, false); return ((frames - n) * 1000L / rate).coerceAtLeast(0L) }
                        acc = 0.0; n = 0
                    }
                }
                c.releaseOutputBuffer(oi, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || frames > rate * 8L) break
            }
            return 0L
        } catch (_: Exception) {
            return 0L
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { ex.release() } catch (_: Exception) {}
        }
    }
}
