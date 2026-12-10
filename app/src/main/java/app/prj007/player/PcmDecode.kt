package app.prj007.player

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The small decoder shared by BeatSync (lead-in of the next song) and PhoneCaps (decoding speed test)
 * (organisation 2026-12-10): the phone's own decoder, run on the calling thread.
 */
object PcmDecode {
    /** Sample rate, channels and sample type of the decoded sound (they may change once the decoder starts). */
    class Format(var rate: Int, var ch: Int, var isFloat: Boolean = false) {
        val frameBytes get() = (if (isFloat) 4 else 2) * ch
    }

    /**
     * Decodes the first sound track of [url] ("/path", content://, file:// or http(s)://) for at most [maxMs].
     * [onBlock] gets each decoded block (little-endian, positioned on its sound) and returns false to stop.
     * Returns false when the file can't be opened or has no sound track.
     */
    fun run(ctx: Context, url: String, maxMs: Long, waitUs: Long, onBlock: (ByteBuffer, Format) -> Boolean): Boolean {
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            when {
                url.startsWith("/") -> ex.setDataSource(url)
                url.startsWith("content://") || url.startsWith("file://") -> ex.setDataSource(ctx, Uri.parse(url), null)
                else -> ex.setDataSource(url, emptyMap())
            }
            val tr = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return false
            ex.selectTrack(tr)
            val f = ex.getTrackFormat(tr)
            val c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
            codec = c
            c.configure(f, null, null, 0)
            c.start()
            val fmt = Format(f.getInteger(MediaFormat.KEY_SAMPLE_RATE), f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1))
            val info = MediaCodec.BufferInfo()
            val t0 = System.currentTimeMillis()
            var inDone = false
            while (System.currentTimeMillis() - t0 < maxMs) {
                if (!inDone) {
                    val ii = c.dequeueInputBuffer(waitUs)
                    if (ii >= 0) {
                        val sz = ex.readSampleData(c.getInputBuffer(ii)!!, 0)
                        if (sz < 0) { c.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { c.queueInputBuffer(ii, 0, sz, ex.sampleTime.coerceAtLeast(0), 0); ex.advance() }
                    }
                }
                val oi = c.dequeueOutputBuffer(info, waitUs)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val of = c.outputFormat
                    fmt.rate = of.getInteger(MediaFormat.KEY_SAMPLE_RATE); fmt.ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                    fmt.isFloat = of.containsKey(MediaFormat.KEY_PCM_ENCODING) && of.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    continue
                }
                if (oi < 0) continue
                val ob = c.getOutputBuffer(oi)!!.order(ByteOrder.LITTLE_ENDIAN)
                ob.position(info.offset); ob.limit(info.offset + info.size)
                val more = onBlock(ob, fmt)
                c.releaseOutputBuffer(oi, false)
                if (!more || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            return true
        } catch (e: Exception) {
            app.prj007.data.ServerLog.log("sound-engine", "decode", "", "", false,
                "Shared decoder couldn't read ${app.prj007.sources.plex.Plex.mask(url).substringAfterLast('/').take(80)}: ${e.javaClass.simpleName} ${e.message ?: ""}")
            return false
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { ex.release() } catch (_: Exception) {}
        }
    }
}
