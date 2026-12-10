package app.prj007.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import app.prj007.data.ServerLog
import org.json.JSONObject
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * engine007's own decoding with FFmpeg (2026-12-10 20:34, engine step 3, "all missing decoding capabilities compared
 * to libVLC" — step 1: sound). The formats the phone's decoders and Media3's readers can't play (APE, WavPack, DSD,
 * TTA, Musepack, WMA, AC3 / DTS, TAK, AIFF, RealAudio, Shorten …), and any song Media3 failed on, are decoded by
 * FFmpeg (native ff007.c) and handed to Media3 as a plain WAV stream (32-bit float): seeking, gapless, crossfade, the
 * app's sound processing and the meters work exactly as for any other song. libVLC stays as the last fallback.
 */
object FfAudio {
    /** The native part is in the app (the FFmpeg libraries were built in). */
    val available: Boolean by lazy {
        try { System.loadLibrary("ff007"); true } catch (_: Throwable) { false }
    }

    /** What FFmpeg decodes for engine007 straight away (Media3 / the phone can't). */
    val EXT = setOf("ape", "wv", "dsf", "dff", "tta", "mpc", "mp+", "mpp", "wma", "asf", "ac3", "eac3", "ec3", "dts", "tak", "ra", "rm",
        "aif", "aiff", "aifc", "caf", "shn", "au", "snd", "voc", "w64", "rf64", "spx", "mlp", "thd", "ofr", "xa", "mp1", "mp2", "mpga", "alac", "amr", "awb", "3ga")

    fun wants(item: PlayItem) = available && item.isMusic && item.ext in EXT

    /** engine007 reads a FFmpeg-decoded song through this address (served by [FfWavDataSource]). */
    fun urlFor(source: String): String = "ffwav://play?u=" + Uri.encode(source)

    val version: String get() = if (available) try { nVersion() } catch (_: Throwable) { "" } else ""

    @JvmStatic external fun nOpen(url: String?, fd: Int): Long
    @JvmStatic external fun nOpenError(url: String?, fd: Int): String
    @JvmStatic external fun nInfo(h: Long): String
    @JvmStatic external fun nRead(h: Long, out: FloatArray): Int
    @JvmStatic external fun nSeek(h: Long, ms: Long): Int
    @JvmStatic external fun nClose(h: Long)
    @JvmStatic external fun nVersion(): String

    /** An open file: its handle, info and (content://) the open descriptor. */
    class Opened(val h: Long, val info: JSONObject, private val pfd: ParcelFileDescriptor?) {
        val outRate get() = info.optInt("outRate", 44100)
        val outCh get() = info.optInt("outChannels", 2)
        val durationMs get() = info.optLong("durationMs", -1)
        fun close() { try { nClose(h) } catch (_: Throwable) {}; try { pfd?.close() } catch (_: Throwable) {} }
    }

    /** Opens [source]: a path, an http(s) address, file:// or content:// (through its file descriptor). */
    fun open(ctx: Context, source: String): Opened {
        if (!available) throw IOException("FFmpeg isn't in this build")
        var pfd: ParcelFileDescriptor? = null
        val (url, fd) = when {
            source.startsWith("content://") -> {
                pfd = ctx.contentResolver.openFileDescriptor(Uri.parse(source), "r") ?: throw IOException("can't open the file")
                null to pfd.fd
            }
            source.startsWith("file://") -> Uri.parse(source).path to -1
            else -> source to -1
        }
        val h = nOpen(url, fd)
        if (h <= 0) {
            val why = try { nOpenError(url, fd) } catch (_: Throwable) { "" }
            try { pfd?.close() } catch (_: Throwable) {}
            throw IOException("FFmpeg couldn't open it" + if (why.isNotEmpty()) ": $why" else "")
        }
        return Opened(h, try { JSONObject(nInfo(h)) } catch (_: Exception) { JSONObject() }, pfd)
    }
}

/**
 * A FFmpeg-decoded song as a WAV stream (32-bit float, the song's own rate, stereo or mono) for Media3: a 44-byte
 * header, then the samples. Opened at a position (a seek), it moves FFmpeg there, exact to the sample.
 */
class FfWavDataSource(private val ctx: Context) : BaseDataSource(false) {
    private var f: FfAudio.Opened? = null
    private var uri: Uri? = null
    private var header = ByteArray(0)
    private var pos = 0L            // byte position in the WAV
    private var end = 0L            // total WAV length (header + data)
    private var buf = FloatArray(0)
    private val out: ByteBuffer = ByteBuffer.allocate(65536 * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.limit(0) }
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        uri = dataSpec.uri
        val src = dataSpec.uri.getQueryParameter("u") ?: throw IOException("no source")
        val o = FfAudio.open(ctx, src)
        f = o
        val ch = o.outCh; val rate = o.outRate
        val frames = if (o.durationMs > 0) o.durationMs * rate / 1000 else 0L
        val dataBytes = if (frames > 0) frames * ch * 4 else 0xFFFFFFFFL - 44
        header = wavHeader(ch, rate, dataBytes)
        end = 44 + dataBytes
        pos = dataSpec.position
        if (pos > 44) {
            val frame = (pos - 44) / (ch * 4)
            FfAudio.nSeek(o.h, frame * 1000 / rate)
            pos = 44 + frame * ch * 4
        }
        if (dataSpec.position == 0L) logOpen(src, o)
        buf = FloatArray(16384 * ch)
        out.clear(); out.limit(0)
        opened = true
        transferStarted(dataSpec)
        val remaining = end - pos
        return if (dataSpec.length != C.LENGTH_UNSET.toLong()) minOf(dataSpec.length, remaining) else if (frames > 0) remaining else C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (pos >= end) return C.RESULT_END_OF_INPUT
        val o = f ?: return C.RESULT_END_OF_INPUT
        var n = 0
        // The header first.
        if (pos < 44) {
            val k = minOf(length, (44 - pos).toInt())
            System.arraycopy(header, pos.toInt(), buffer, offset, k)
            pos += k; n = k
            bytesTransferred(k)
            return n
        }
        if (!out.hasRemaining()) {
            val got = FfAudio.nRead(o.h, buf)
            if (got < 0) throw IOException("FFmpeg decoding error ($got)")
            if (got == 0) return C.RESULT_END_OF_INPUT          // shorter than its stated length: ends here
            out.clear()
            for (i in 0 until got) out.putFloat(buf[i])
            out.flip()
        }
        val k = minOf(length.toLong(), out.remaining().toLong(), end - pos).toInt()
        out.get(buffer, offset, k)
        pos += k
        bytesTransferred(k)
        return k
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        f?.close(); f = null
        if (opened) { opened = false; transferEnded() }
    }

    private fun wavHeader(ch: Int, rate: Int, dataBytes: Long): ByteArray {
        val b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()); b.putInt((36 + dataBytes).coerceAtMost(0xFFFFFFFFL).toInt())
        b.put("WAVE".toByteArray()); b.put("fmt ".toByteArray()); b.putInt(16)
        b.putShort(3)                                   // IEEE float
        b.putShort(ch.toShort()); b.putInt(rate); b.putInt(rate * ch * 4); b.putShort((ch * 4).toShort()); b.putShort(32)
        b.put("data".toByteArray()); b.putInt(dataBytes.coerceAtMost(0xFFFFFFFFL).toInt())
        return b.array()
    }

    private fun logOpen(src: String, o: FfAudio.Opened) {
        val i = o.info
        ServerLog.log("sound-engine", "engine007", "FFmpeg", "", true,
            "FFmpeg decodes for engine007: ${i.optString("codec")} in ${i.optString("container")}, ${i.optInt("rate")} Hz" +
                (if (i.optInt("outRate") != i.optInt("rate")) " (played at ${i.optInt("outRate")} Hz)" else "") +
                ", ${i.optInt("bits")}-bit, ${i.optInt("channels")} ch" + (if (i.optInt("channels") > 2) " (mixed to stereo)" else "") +
                (if (i.optLong("bitrate") > 0) ", ${i.optLong("bitrate") / 1000} kbps" else "") + " → 32-bit float",
            app.prj007.sources.plex.Plex.mask(src).substringAfterLast('/').take(120))
    }
}

/** engine007's sources: ffwav:// to FFmpeg ([FfWavDataSource]), ffdemux:// to FFmpeg's demuxer, everything else to [up]. */
class FfRouteDataSource(private val ctx: Context, private val up: DataSource) : DataSource {
    private var cur: DataSource? = null
    private var ff: FfWavDataSource? = null
    private val listeners = ArrayList<TransferListener>()
    override fun addTransferListener(transferListener: TransferListener) { listeners += transferListener; up.addTransferListener(transferListener) }
    private var dmx: app.prj007.player.ff.FfDemux.Source? = null
    private var nfs: app.prj007.sources.net.NfsDataSource? = null
    override fun open(dataSpec: DataSpec): Long {
        val d: DataSource = when (dataSpec.uri.scheme) {
            "ffwav" -> (ff ?: FfWavDataSource(ctx).also { s -> ff = s; listeners.forEach { s.addTransferListener(it) } })
            // Containers only FFmpeg reads (2026-12-10): FfDemux's extractor opens the source itself.
            app.prj007.player.ff.FfDemux.SCHEME -> (dmx ?: app.prj007.player.ff.FfDemux.Source().also { s -> dmx = s; listeners.forEach { s.addTransferListener(it) } })
            // NFS (2026-12-10): read through libnfs.
            "nfs" -> (nfs ?: app.prj007.sources.net.NfsDataSource().also { s -> nfs = s; listeners.forEach { s.addTransferListener(it) } })
            else -> up
        }
        cur = d
        return d.open(dataSpec)
    }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = cur?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
    override fun getUri(): Uri? = cur?.uri
    override fun getResponseHeaders(): Map<String, List<String>> = cur?.responseHeaders ?: emptyMap()
    override fun close() { try { cur?.close() } finally { cur = null } }
}
