package app.prj007.player

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Speech read ahead (request 342, "a parallel in-advance sound decoding in background applying the sync … now there
 * is a delay of approximately 1 minute"): a second, silent reader decodes the video's sound track as fast as the
 * phone can (many times faster than it plays), up to 10 minutes ahead of the picture, and finds the speech in it.
 * The automatic sync then sees what's coming: a break or a new offset is found before it reaches the screen and
 * switched exactly where it starts.
 *  - Nothing is played or encoded: the sound is decoded and looked at, then dropped. MP3 or any other file would only
 *    have to be decoded again to look for speech.
 *  - What it finds (speech / none every 0.1 s, ~70 KB for 2 h) is kept per video: the next viewing has it whole.
 *  - Runs only while a video with subtitles plays and auto sync is on; stops 10 min ahead, goes on as the film does.
 */
object AheadSpeech {
    private const val AHEAD_MS = 600_000L       // read up to 10 min ahead of the picture
    private const val RESUME_MS = 480_000L      // and on again when it's 8 min ahead

    /** Speech by 100 ms step of the video (−1 unknown). Guarded by this object. */
    private var bins = ByteArray(0)
    @Volatile var uri = ""
        private set
    private var lengthMs = 0L
    @Volatile private var failed = false
    private var thread: HandlerThread? = null
    private var h: Handler? = null
    private var exo: ExoPlayer? = null
    private var dirty = 0
    private var ctx: Context? = null

    /** How the sound read ahead is looked at, for the subtitle sync log (362). */
    @Volatile var fmt = "format not known yet"
    fun formatNote(): String = fmt

    /** Reading ahead works for this video (false: not started, failed — the sync listens while it plays instead). */
    fun usable(u: String) = u == uri && !failed

    /** Words recognised too (367): the speech and the words are kept apart from a reading without words (".v5w"). */
    @Volatile var withWords = false
        private set
    private var words = ArrayList<HeardWord>()
    @Volatile var wordCount = 0
        private set
    private fun file(c: Context, u: String) = java.io.File(c.filesDir, "speech-ahead/" + Integer.toHexString(u.hashCode()) + (if (withWords) ".v5w.bin" else ".v5.bin"))
    private fun wordsFile(c: Context, u: String) = java.io.File(c.filesDir, "speech-ahead/" + Integer.toHexString(u.hashCode()) + ".v5w.words")
    /** The words heard so far in this video (time order). */
    fun heard(): List<HeardWord> = synchronized(this) { ArrayList(words) }   // v3: voiced speech (344); v4: refined parser, centre channel (357); v5: stereo centre, syllable rhythm (358)

    /** Starts reading [url] (the video [u], [lengthMs] long), the sound track in [lang] ("" any). Main thread. */
    fun start(c: Context, u: String, url: String, lengthMs: Long, lang: String, factory: androidx.media3.datasource.DataSource.Factory) {
        if (u == uri && exo != null) return
        stop()
        ctx = c.applicationContext
        uri = u; failed = false; this.lengthMs = lengthMs
        // Words wanted and the language's model on the phone (367).
        val st = app.prj007.App.instance.store.current.settings
        val wm = if (st.autoWords && VoskModels.ready(ctx!!, st.autoWordsLang)) VoskModels.of(st.autoWordsLang)?.let { VoskModels.dir(ctx!!, it) } else null
        withWords = wm != null
        synchronized(this) {
            words = ArrayList(); wordCount = 0
            bins = ByteArray(((lengthMs / SpeechVad.BIN_MS) + 20).toInt().coerceIn(20, 360_000)) { -1 }
            // Kept from an earlier viewing: the whole film may be known already.
            try {
                // Files of the earlier detectors (v1 yes / no, v2 levels) no longer match: removed.
                // (Kept: the current ones — the old check kept only v3 and so threw away every file since 0.19.3.)
                java.io.File(ctx!!.filesDir, "speech-ahead").listFiles()?.forEach { if (!(it.name.endsWith(".v5.bin") || it.name.endsWith(".v5w.bin") || it.name.endsWith(".v5w.words"))) it.delete() }
                val f = file(ctx!!, u)
                if (f.exists()) { val b = f.readBytes(); System.arraycopy(b, 0, bins, 0, minOf(b.size, bins.size)) }
                if (withWords) wordsFile(ctx!!, u).takeIf { it.exists() }?.readLines()?.forEach { l ->
                    val p = l.split('\t'); if (p.size >= 3) p[0].toLongOrNull()?.let { t -> words.add(HeardWord(t, p[1], p[2].toFloatOrNull() ?: 1f)) }
                }
                wordCount = words.size
            } catch (_: Exception) {}
        }
        val t = HandlerThread("prj007-ahead", android.os.Process.THREAD_PRIORITY_BACKGROUND).also { it.start() }
        thread = t
        val hh = Handler(t.looper); h = hh
        hh.post {
            try {
                app.prj007.player.ff.FfDemux.init(ctx!!)
                val core = VadCore { bin, v -> put(bin, v) }
                val wr = wm?.let { d -> WordReader(d) { w -> addWord(w) }.takeIf { it.ok } }
                if (wm != null) VoskModels.log(wr != null, if (wr != null) "word recognition on (${st.autoWordsLang}), ${words.size} words kept from before" else "word recognition off: the model didn't load")
                reader = wr
                val rf = object : DefaultRenderersFactory(ctx!!) {
                    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                        LookSink(DefaultAudioSink.Builder(context).build(), core, wr)
                    override fun buildAudioRenderers(context: Context, extensionRendererMode: Int, mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                                                     enableDecoderFallback: Boolean, audioSink: AudioSink, eventHandler: Handler,
                                                     eventListener: androidx.media3.exoplayer.audio.AudioRendererEventListener, out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>) {
                        super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)
                        if (app.prj007.player.ff.FfNative.available()) out.add(app.prj007.player.ff.FfAudio.Renderer(eventHandler, eventListener, audioSink))
                    }
                    // Sound only: no picture, subtitles or anything else decoded.
                    override fun buildVideoRenderers(context: Context, extensionRendererMode: Int, mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                                                     enableDecoderFallback: Boolean, eventHandler: Handler,
                                                     eventListener: androidx.media3.exoplayer.video.VideoRendererEventListener, allowedVideoJoiningTimeMs: Long,
                                                     out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>) {}
                    override fun buildTextRenderers(context: Context, output: androidx.media3.exoplayer.text.TextOutput, outputLooper: android.os.Looper,
                                                    extensionRendererMode: Int, out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>) {}
                    override fun buildMetadataRenderers(context: Context, output: androidx.media3.exoplayer.metadata.MetadataOutput, outputLooper: android.os.Looper,
                                                        extensionRendererMode: Int, out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>) {}
                }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF).setEnableDecoderFallback(true)
                val p = ExoPlayer.Builder(ctx!!, rf).setLooper(t.looper)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(factory, app.prj007.player.ff.FfDemux.Factory()))
                    .build()
                p.volume = 0f
                if (lang.isNotEmpty()) p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setPreferredAudioLanguage(lang).build()
                p.addListener(object : Player.Listener {
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) { failed = true; release() }
                    override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) save() }
                })
                val mu = if (url.startsWith("/")) android.net.Uri.fromFile(java.io.File(url)) else android.net.Uri.parse(url)
                p.setMediaItem(MediaItem.fromUri(mu), frontier(0L))
                p.prepare()
                p.playWhenReady = false
                exo = p
            } catch (_: Throwable) { failed = true; release() }
        }
    }

    /** Where the read speech stops after [fromMs] (the first unknown step), up to [AHEAD_MS] past it. */
    fun frontier(fromMs: Long): Long = synchronized(this) {
        var b = (fromMs / SpeechVad.BIN_MS).toInt().coerceAtLeast(0)
        val end = minOf(bins.size, b + (AHEAD_MS / SpeechVad.BIN_MS).toInt() + 1)
        while (b < end && bins[b] >= 0) b++
        b * SpeechVad.BIN_MS
    }

    /** Main thread, every 10 s or so: the picture is at [nowMs] — the reader goes on, waits, or jumps to the gap. */
    fun follow(nowMs: Long) {
        val hh = h ?: return
        if (failed) return
        val fr = frontier(nowMs)
        hh.post {
            val p = exo ?: return@post
            val at = p.currentPosition
            if (fr >= lengthMs - 1000 && lengthMs > 0) { if (p.playWhenReady) { p.playWhenReady = false; save() }; return@post }
            // Reading somewhere else than where the next unknown part starts (a jump in the film): go there.
            if (kotlin.math.abs(at - fr) > 15_000L && fr < nowMs + AHEAD_MS) { p.seekTo(fr) }
            val ahead = fr - nowMs
            if (ahead >= AHEAD_MS && p.playWhenReady) { p.playWhenReady = false; save() }
            else if (ahead < RESUME_MS && !p.playWhenReady) p.playWhenReady = true
        }
    }

    /** Speech (1), none (0) or unknown (−1) for each 100 ms step of the video from [fromBin]. */
    fun window(fromBin: Long, count: Int): ByteArray = synchronized(this) {
        ByteArray(count) { k -> val b = fromBin + k; if (b in 0 until bins.size) bins[b.toInt()] else -1 }
    }

    private var reader: WordReader? = null
    private fun addWord(w: HeardWord) {
        synchronized(this) {
            // Kept in time order; a part read again (after a jump) replaces what was there.
            var i = words.size
            while (i > 0 && words[i - 1].t > w.t) i--
            if (i > 0 && words[i - 1].t == w.t && words[i - 1].w == w.w) return
            words.add(i, w); wordCount = words.size
        }
    }

    private fun put(bin: Long, v: Int) {
        synchronized(this) { if (bin in 0 until bins.size) bins[bin.toInt()] = v.toByte() }
        if (++dirty >= 3000) save()      // every 5 min of film read
    }

    private fun save() {
        dirty = 0
        val c = ctx ?: return; val u = uri
        val copy = synchronized(this) { bins.copyOf() }
        try { file(c, u).also { it.parentFile?.mkdirs() }.writeBytes(copy) } catch (_: Exception) {}
        if (withWords) try {
            val ws = synchronized(this) { ArrayList(words) }
            wordsFile(c, u).writeText(ws.joinToString("\n") { "${it.t}\t${it.w}\t${it.conf}" })
        } catch (_: Exception) {}
    }

    private fun release() {
        try { exo?.release() } catch (_: Throwable) {}
        exo = null
    }

    /** Stops reading (another video, auto sync off, the player closed). Main thread. */
    fun stop() {
        val hh = h; val t = thread
        h = null; thread = null
        if (hh != null) hh.post { save(); release(); try { reader?.close() } catch (_: Throwable) {}; reader = null; t?.quitSafely() }
        uri = ""
    }

    /**
     * The reader's output: takes every decoded block at once (so the reader runs as fast as decoding goes), finds the
     * speech in it by the video's time, plays nothing.
     */
    private class LookSink(sink: AudioSink, private val core: VadCore, private val wr: WordReader? = null) : ForwardingAudioSink(sink) {
        private var enc = C.ENCODING_PCM_16BIT; private var ch = 2; private var sr = 48000
        private var endUs = AudioSink.CURRENT_POSITION_NOT_SET
        private var ended = false
        /** Stereo: the dialogue taken out of the middle before the speech finder (358). */
        private val centre = CentreExtract { x, t -> core.feed(x, sr, t); wr?.feed(x, sr, t) }

        override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
            enc = if (inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW) inputFormat.pcmEncoding else C.ENCODING_INVALID
            ch = inputFormat.channelCount.coerceAtLeast(1); sr = inputFormat.sampleRate.coerceAtLeast(8000)
            fmt = "$ch ch, $sr Hz → " + when { ch >= 3 -> "centre channel only"; ch == 2 -> "voices taken out of the middle (stereo centre)"; else -> "mono" }
        }

        override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
            ended = false
            val bb = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val bps = when (enc) { C.ENCODING_PCM_16BIT -> 2; C.ENCODING_PCM_24BIT -> 3; C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4; else -> 0 }
            // Media3 adds a fixed offset (10¹² µs) to the times of the first item: taken off, the video's own time.
            val base = if (presentationTimeUs >= 500_000_000_000L) presentationTimeUs - 1_000_000_000_000L else presentationTimeUs
            var frames = 0
            if (bps > 0) {
                val frameBytes = bps * ch
                frames = bb.remaining() / frameBytes
                var p = bb.position()
                for (i in 0 until frames) {
                    var m = 0f; var mc = 0f; var ml = 0f; var mr = 0f
                    for (c in 0 until ch) {
                        val v = when (enc) {
                            C.ENCODING_PCM_16BIT -> bb.getShort(p) / 32768f
                            C.ENCODING_PCM_FLOAT -> bb.getFloat(p)
                            C.ENCODING_PCM_32BIT -> bb.getInt(p) / 2147483648f
                            else -> ((bb.get(p).toInt() and 0xff) or ((bb.get(p + 1).toInt() and 0xff) shl 8) or (bb.get(p + 2).toInt() shl 16)) / 8388608f
                        }
                        if (c == 2) mc = v
                        if (c == 0) ml = v else if (c == 1) mr = v
                        m += v
                        p += bps
                    }
                    // 3 channels or more: the centre one (FL FR FC …), where films put the dialogue — music, effects
                    // and the laugh track sit mostly in the others (2026-12-18, refined parser). Else all of them.
                    // Stereo (358): what both sides share in step — the voices — taken out per frequency first.
                    val tUs = base + i * 1_000_000L / sr
                    if (ch == 2) centre.feed(ml, mr, tUs) else { val x = if (ch >= 3) mc else m / ch; core.feed(x, sr, tUs); wr?.feed(x, sr, tUs) }
                }
            }
            endUs = presentationTimeUs + frames * 1_000_000L / sr
            buffer.position(buffer.limit())
            return true
        }

        override fun getCurrentPositionUs(sourceEnded: Boolean): Long = endUs
        override fun hasPendingData(): Boolean = false
        override fun isEnded(): Boolean = ended
        override fun playToEndOfStream() { ended = true }
        override fun play() {}
        override fun pause() {}
        override fun handleDiscontinuity() {}
        override fun flush() { endUs = AudioSink.CURRENT_POSITION_NOT_SET; ended = false; core.restart(); centre.reset(); wr?.reset() }
        override fun reset() { flush() }
        override fun release() {}
    }
}
