package app.prj007.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.icy.IcyHeaders
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * engine007 — prj007's own engine (named 2026-12-08 17:43). Step 1: music (2026-12-06 22:52); step 2: radio (2026-12-07). Android's Media3 player decodes (the phone's decoders: FLAC,
 * MP3, AAC / M4A, Opus, Vorbis, WAV …); the app's sound processing — the same as in the app's native engine (prj007audio.c):
 * level and balance (Preamp, ReplayGain, per-output Preamp), the 10 Loudness bands, the Treble band (shelf / peak) and
 * a limiter on overs — runs on every buffer in [AppDsp]. NAS songs come through the app's own SMB / SFTP bridges
 * (local HTTP), phone songs by their content address. Step 3 (2026-12-10, libVLC removed): videos too, and FFmpeg
 * inside it for what Android can't do — containers (FfDemux), sound and picture codecs (FfAudio / FfVideo renderers,
 * after Android's own), songs in formats only FFmpeg reads (ffwav). Subtitles: text tracks inside the video (Media3)
 * and subtitle files (Subs007), drawn by the app's own view.
 */
@UnstableApi
class Engine007(private val ctx: Context, private val cb: Callbacks) {
    /** The same way to the files as playback (phone, network, the app's bridges), for reading a whole video's subtitles (request 332). */
    val readFactory: androidx.media3.datasource.DataSource.Factory by lazy {
        val http = DefaultHttpDataSource.Factory().setUserAgent("prj007").setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(10_000).setReadTimeoutMs(25_000)
        val b = DefaultDataSource.Factory(ctx, http)
        androidx.media3.datasource.DataSource.Factory { FfRouteDataSource(ctx, b.createDataSource()) }
    }
    interface Callbacks {
        fun m3Playing()
        fun m3Paused()
        fun m3Ended()
        /** [io]: a network / connection error (the stream may come back), else the format or decoder failed. */
        fun m3Error(msg: String, io: Boolean)
        /** Radio: the song the stream announces now (ICY StreamTitle / HLS ID3) and the station's own name ("" = none). */
        fun m3Meta(nowPlaying: String, station: String)
        fun m3Time(ms: Long)
        fun m3Length(ms: Long)
        fun m3Buffering(pct: Float)
        /** A line for the Sound engine log (ok = information, else shown as an error). */
        fun m3Note(msg: String, ok: Boolean)
        /** Gapless (2026-12-08 22:29): the song queued with [setNext] took over, sample to sample, without an end. */
        fun m3Advanced() {}
        /** Video (2026-12-10): the picture's size and pixel shape. */
        fun m3Video(w: Int, h: Int, pixelRatio: Float) {}
        /** Video: the first picture is on the screen. */
        fun m3FirstFrame() {}
        /** The tracks (sound, subtitles) known or chosen changed. */
        fun m3Tracks() {}
        /** Subtitles inside the video: the text to show now ("" = none). */
        fun m3Cues(text: String) {}
    }

    val dsp = AppDsp()
    private val main = Handler(Looper.getMainLooper())
    private var exo: ExoPlayer? = null
    @Volatile var duck = 1f
        set(v) { field = v; applyVol() }
    @Volatile var appVol = 1f
        set(v) { field = v; applyVol() }
    /** Crossfade (2026-12-08 22:29): this player's share in a fade between two songs (1 = full, 0 = silent). */
    @Volatile var fade = 1f
        set(v) { field = v; applyVol() }
    private var lastLen = -1L

    private fun player(): ExoPlayer {
        exo?.let { return it }
        val hi = bits >= 24 && !floatBad
        // 24-bit: the decoder hands over float samples (FLAC 24-bit etc. kept whole), the app's processing works on them
        // and a float track goes to Android's mixer. 16-bit: 16-bit samples, processed in float, dithered back to 16.
        // The processing sits in the output sink itself (DspSink), in front of Media3's own steps, in both modes.
        val soft = softwareVideo
        app.prj007.player.ff.FfDemux.init(ctx)
        val rf = object : DefaultRenderersFactory(ctx) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                // 2026-12-14 17:34 (request 314: "preamp setting on player front is reflecting very slow like 3 seconds or
                // more"): the app's sound changes (Preamp, Loudness, Treble, equaliser, balance) are made before Android's
                // output buffer, so they're heard once that buffer has played. With Android's own speed control on, Media3
                // makes it big enough for 8× speed — seconds of sound ahead. Now sized as for normal speed (about ¼ to ¾ s).
                DspSink(DefaultAudioSink.Builder(context).setEnableFloatOutput(hi).setEnableAudioTrackPlaybackParams(hi)
                    .setAudioTrackBufferSizeProvider(SmallTrackBuffer).build(), dsp,
                    { m, ok -> main.post { cb.m3Note(m, ok) } }, { main.post { floatFailed() } }).also { sink = it; it.syncUs = syncUs }
            // FFmpeg after Android's own decoders: used for what the phone can't decode (2026-12-10).
            override fun buildAudioRenderers(context: Context, extensionRendererMode: Int, mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                                             enableDecoderFallback: Boolean, audioSink: AudioSink, eventHandler: Handler,
                                             eventListener: androidx.media3.exoplayer.audio.AudioRendererEventListener, out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>) {
                super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)
                if (app.prj007.player.ff.FfNative.available()) out.add(app.prj007.player.ff.FfAudio.Renderer(eventHandler, eventListener, audioSink))
            }
            // Pictures: FFmpeg after the phone's decoders — or before them ("software" decoding for this video).
            override fun buildVideoRenderers(context: Context, extensionRendererMode: Int, mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                                             enableDecoderFallback: Boolean, eventHandler: Handler,
                                             eventListener: androidx.media3.exoplayer.video.VideoRendererEventListener, allowedVideoJoiningTimeMs: Long,
                                             out: java.util.ArrayList<androidx.media3.exoplayer.Renderer>) {
                super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, allowedVideoJoiningTimeMs, out)
                if (app.prj007.player.ff.FfNative.available()) {
                    val r = app.prj007.player.ff.FfVideo.Renderer(allowedVideoJoiningTimeMs, eventHandler, eventListener, 50)
                    if (soft) out.add(0, r) else out.add(r)
                }
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF).setEnableAudioFloatOutput(hi)
            .setEnableDecoderFallback(true)
        // Network: the app's name, http ↔ https redirects followed (many stations redirect), 10 s to connect, 15 s per read.
        val http = DefaultHttpDataSource.Factory().setUserAgent("prj007").setAllowCrossProtocolRedirects(true)
            // 25 s to read (2026-12-11): the app's SFTP bridge answers only once its SSH connection is up (VPN: up to 20 s).
            .setConnectTimeoutMs(10_000).setReadTimeoutMs(25_000)
        val base = DefaultDataSource.Factory(ctx, http)
        // ffwav:// songs are decoded by engine007's FFmpeg (FfAudio, engine step 3); the rest read as before.
        // A station's stream also feeds the recording for saving songs (one connection, RadioTap); HLS and songs don't.
        val tapped = androidx.media3.datasource.DataSource.Factory { FfRouteDataSource(ctx, TapDataSource(base.createDataSource(), radio && !lastHls)) }
        val p = ExoPlayer.Builder(ctx, rf).setLooper(Looper.getMainLooper())
            // Short network blips ride on the buffer: a read that fails is retried up to 6 times (growing waits) before
            // the stream counts as lost (radio: then the reconnect / next-station rules).
            .setMediaSourceFactory(DefaultMediaSourceFactory(tapped, app.prj007.player.ff.FfDemux.Factory()).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6)))
            // Starts after 1.5 s of sound in hand (Media3: 2.5 s), 3 s after running dry (5 s); up to 50 s kept ahead.
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(15_000, 50_000, 1_500, 3_000).build())
            .build()
        // Streaming with the screen off (NAS songs, stations): the engine keeps the CPU and Wi-Fi awake while it plays
        // (2026-12-07 01:26), on top of the playback service's own locks.
        try { p.setWakeMode(C.WAKE_MODE_NETWORK) } catch (_: Exception) {}
        // Audio focus, ducking, calls and notifications are handled by the app's own player (as with libVLC).
        p.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), false)
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_BUFFERING -> cb.m3Buffering(p.bufferedPercentage.toFloat().coerceIn(0f, 99f))
                    Player.STATE_READY -> { cb.m3Buffering(100f); noteLength(p) }
                    Player.STATE_ENDED -> { stopTicks(); cb.m3Ended() }
                    else -> {}
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) { cb.m3Playing(); startTicks() } else if (p.playbackState != Player.STATE_ENDED) { stopTicks(); if (!p.playWhenReady) cb.m3Paused() }
            }
            override fun onPlayerError(error: PlaybackException) {
                stopTicks()
                val code = error.errorCode
                val io = code in 2000..2999 || code == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW || code == PlaybackException.ERROR_CODE_TIMEOUT
                val msg = error.errorCodeName + (error.cause?.message?.let { ": $it" } ?: "")
                // A station whose address turned out to be a playlist (no telling from its name): read it once, play its stream.
                if (radio && !io && code in 3000..3999 && !radioResolved) { radioResolved = true; resolveThenOpen(lastUrl, byContent = true, msg = msg); return }
                cb.m3Error(msg, io)
            }
            override fun onMetadata(metadata: Metadata) { if (radio) radioMeta(metadata) }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) cb.m3Video(videoSize.width, videoSize.height, videoSize.pixelWidthHeightRatio)
            }
            override fun onRenderedFirstFrame() { cb.m3FirstFrame() }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { cb.m3Tracks() }
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                val t = cueGroup.cues.mapNotNull { it.text?.toString()?.trim()?.takeIf { x -> x.isNotEmpty() } }.joinToString("\n")
                cb.m3Cues(t)
            }
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Gapless: the queued song took over by itself (not a seek or a new open) — the one before leaves the list.
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO || radio) return
                val k = p.currentMediaItemIndex
                if (k > 0) p.removeMediaItems(0, k)
                lastLen = -1L; lastUrl = nextUrl ?: lastUrl; nextUrl = null
                cb.m3Advanced()
                noteLength(p)
            }
        })
        p.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onVideoDecoderInitialized(eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                videoDecoder = decoderName
            }
        })
        exo = p
        applyVol()
        preferred?.let { p.setPreferredAudioDevice(it) }
        applyVideoOut(p)
        return p
    }

    // ---------- video (engine step 3, 2026-12-10: libVLC removed) ----------

    /** Where the picture goes: a SurfaceView, a TextureView or nothing (songs, radio, the video screen closed). */
    private var videoOut: android.view.View? = null
    fun setVideoOut(v: android.view.View?) {
        if (videoOut === v) return
        videoOut = v
        exo?.let { applyVideoOut(it) }
    }
    private fun applyVideoOut(p: ExoPlayer) {
        when (val v = videoOut) {
            is android.view.SurfaceView -> p.setVideoSurfaceView(v)
            is android.view.TextureView -> p.setVideoTextureView(v)
            else -> p.clearVideoSurface()
        }
    }

    /** FFmpeg decodes the picture before the phone's decoders (Settings → Video → Decoding, or learnt per video). */
    @Volatile var softwareVideo = false
        private set
    /** Takes effect at the next [open]: the player is rebuilt with the decoders in the new order. */
    fun setSoftwareVideo(on: Boolean) {
        if (on == softwareVideo) return
        softwareVideo = on
        val p = exo ?: return
        stopTicks(); p.release(); exo = null
    }

    /** Sound sync for videos (Bluetooth): the sound later (+) or earlier (−) than the picture, in µs. */
    @Volatile private var syncUs = 0L
    private var sink: DspSink? = null
    fun setAudioDelayUs(us: Long) { syncUs = us; sink?.syncUs = us }

    /** A track for the player's menus: [id] is its place among the tracks of its kind. */
    class Track(val id: Int, val name: String, val language: String, val selected: Boolean, val format: Format)

    private fun tracksOf(type: Int): List<Pair<androidx.media3.common.Tracks.Group, Int>> {
        val p = exo ?: return emptyList()
        val out = ArrayList<Pair<androidx.media3.common.Tracks.Group, Int>>()
        for (g in p.currentTracks.groups) {
            if (g.type != type) continue
            for (i in 0 until g.length) { if (g.isTrackSupported(i, true)) out.add(Pair(g, i)) }
        }
        return out
    }
    private fun trackList(type: Int): List<Track> = tracksOf(type).mapIndexed { k, (g, i) ->
        val f = g.getTrackFormat(i)
        val lang = f.language?.takeIf { it != "und" }.orEmpty()
        val name = listOf(f.label.orEmpty(), langName(lang), codecLabel(f), if (f.channelCount > 2) "${f.channelCount} ch" else "")
            .filter { it.isNotBlank() }.distinct().joinToString(" · ").ifEmpty { "Track ${k + 1}" }
        Track(k, name, lang, g.isTrackSelected(i), f)
    }
    private fun langName(code: String): String = if (code.isEmpty()) "" else try { java.util.Locale(code).displayLanguage.ifEmpty { code } } catch (_: Exception) { code }
    private fun codecLabel(f: Format): String {
        val m = (f.codecs ?: f.sampleMimeType ?: "").lowercase()
        return when {
            "ac3" in m || "ac-3" in m -> "Dolby Digital"; "eac3" in m || "ec-3" in m -> "Dolby Digital+"; "dts" in m || "dca" in m -> "DTS"
            "true-hd" in m || "truehd" in m -> "TrueHD"; "mp4a" in m || "aac" in m -> "AAC"; "opus" in m -> "Opus"; "vorbis" in m -> "Vorbis"
            "flac" in m -> "FLAC"; "mpeg" in m || "mp3" in m -> "MP3"; "wma" in m -> "WMA"; "subrip" in m || "srt" in m -> "SRT"
            "ssa" in m || "ass" in m -> "SSA"; "vtt" in m -> "WebVTT"; "tx3g" in m -> "MP4 text"; else -> ""
        }
    }
    fun audioTracks(): List<Track> = trackList(C.TRACK_TYPE_AUDIO)
    fun textTracks(): List<Track> = trackList(C.TRACK_TYPE_TEXT).filter { MimeTypes.isText(it.format.sampleMimeType) || it.format.sampleMimeType == MimeTypes.APPLICATION_MEDIA3_CUES }
    /** The picture's format (codec, size, frame rate …) of the item playing; null for sound only. */
    fun videoFormat(): Format? = exo?.videoFormat
    fun audioFormat(): Format? = exo?.audioFormat
    /** Frames dropped (late) since the item started, for the video details. */
    fun droppedFrames(): Int = exo?.videoDecoderCounters?.droppedBufferCount ?: 0
    fun shownFrames(): Int = exo?.videoDecoderCounters?.renderedOutputBufferCount ?: 0
    fun videoDecoderName(): String = videoDecoder
    @Volatile private var videoDecoder = ""

    private fun select(type: Int, id: Int) {
        val p = exo ?: return
        val b = p.trackSelectionParameters.buildUpon()
        if (id < 0) { b.setTrackTypeDisabled(type, true) }
        else {
            val t = tracksOf(type).getOrNull(id) ?: return
            b.setTrackTypeDisabled(type, false).setOverrideForType(androidx.media3.common.TrackSelectionOverride(t.first.mediaTrackGroup, t.second))
        }
        p.trackSelectionParameters = b.build()
    }
    fun selectAudio(id: Int) = select(C.TRACK_TYPE_AUDIO, id)
    fun selectText(id: Int) = select(C.TRACK_TYPE_TEXT, id)
    /** A new item: no override of the item before, subtitles inside the video off until chosen (or marked to show). */
    private fun resetTracks(video: Boolean) {
        val p = exo ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().clearOverrides()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !video)
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !video).build()
    }

    private val tick = object : Runnable {
        override fun run() {
            val p = exo ?: return
            cb.m3Time(p.currentPosition.coerceAtLeast(0) + clipBase)
            noteLength(p)
            main.postDelayed(this, 250)
        }
    }
    private fun startTicks() { main.removeCallbacks(tick); main.post(tick) }
    private fun stopTicks() { main.removeCallbacks(tick) }
    private fun noteLength(p: ExoPlayer) {
        val d = p.duration
        if (d != C.TIME_UNSET && d > 0 && d != lastLen) { lastLen = d; cb.m3Length(d + clipBase) }
    }
    private fun applyVol() { exo?.volume = (duck * appVol * fade).coerceIn(0f, 1f) }

    /** Output bits: 16 or 24 (float). A change rebuilds the player and carries on at the same place. */
    var bits = 24
        private set
    private var lastUrl = ""
    @Volatile private var lastHls = false
    /** Opens the same item again after the player was rebuilt (a station live again, a song at [pos]). */
    private fun reopen(pos: Long, play: Boolean) { if (lastUrl.isNotEmpty()) openNow(lastUrl, if (radio) 0 else pos, play, lastHls) }
    fun setBits(b: Int) {
        val nb = if (b >= 24) 24 else 16
        if (nb == bits) return
        bits = nb
        val p = exo ?: return
        val was = active; val pos = p.currentPosition; val play = p.playWhenReady
        stopTicks(); p.release(); exo = null
        if (was) reopen(pos, play)
    }

    /** 24-bit output found not to work on this phone (timing check): 16-bit for the rest of this run. */
    @Volatile var floatBad = false
        private set
    private fun floatFailed() {
        if (floatBad || bits < 24) return
        floatBad = true
        val p = exo ?: return
        val was = active; val pos = p.currentPosition; val play = p.playWhenReady
        stopTicks(); p.release(); exo = null
        cb.m3Note("24-bit output didn't play right on this phone — engine007 plays 16-bit until the app restarts", false)
        if (was) reopen(pos, play)
    }

    /** What reaches the output now, for the Sound engine card and the log. */
    fun outInfo(): String = dsp.info() + if (floatBad && bits >= 24) " — 24-bit didn't work on this phone, 16-bit used" else ""

    /** Stereo peaks (0…1) of the sound being heard now — matched by playing time, not by what was just decoded. */
    fun peaks(out: FloatArray) {
        val p = exo
        if (p == null || !p.isPlaying) { out[0] = 0f; out[1] = 0f; return }
        // The output's own position, in the buffers' time (Media3 adds a large offset to it, so the song's position
        // can't be used — 0.2.0 / 0.3.0 meters stayed at zero), moved on by the time since the player last asked for it.
        val at = dsp.posUs; val t0 = dsp.posAtNs
        if (at == Long.MIN_VALUE || t0 == 0L) { out[0] = 0f; out[1] = 0f; return }
        val now = at + ((System.nanoTime() - t0) / 1000L).coerceIn(0L, 200_000L)
        dsp.peaksAt(now, out)
    }

    /** Opens [url] (http(s)://, content://, file path, ffwav:// / ffdemux://) at [startMs] and plays (or stays paused). */
    fun open(url: String, startMs: Long, play: Boolean, video: Boolean = false, clipFromMs: Long = -1, clipToMs: Long = -1) {
        radio = false; openGen++; RadioTap.leave()
        isVideo = video
        player(); resetTracks(video); normalSpeed()
        // A track inside a whole-album file (.cue, 2026-12-10 — was libVLC's start / stop times): only that part is
        // played; its times stay counted from the file's start, as the app keeps them.
        clipBase = if (clipFromMs > 0) clipFromMs else 0L
        clipEnd = clipToMs
        openNow(url, (startMs - clipBase).coerceAtLeast(0), play, hls = false)
    }
    /** The part of the file played (cue tracks): where it starts and ends in the file (ms, ≤ 0 = whole file). */
    @Volatile private var clipBase = 0L
    @Volatile private var clipEnd = -1L
    /** Artist and album the file's own tags give ("" when unknown). */
    fun tagsNow(): Pair<String, String> {
        val m = exo?.mediaMetadata ?: return "" to ""
        return (m.artist ?: m.albumArtist)?.toString().orEmpty().trim() to m.albumTitle?.toString().orEmpty().trim()
    }
    /** The item open is a video. */
    @Volatile var isVideo = false
        private set

    private fun openNow(url: String, startMs: Long, play: Boolean, hls: Boolean) {
        val p = player()
        lastLen = -1L; lastUrl = url; lastHls = hls; nextUrl = null; dsp.nextDb = Float.NaN
        if (hls) RadioTap.leave()
        val uri = if (url.startsWith("/")) Uri.fromFile(java.io.File(url)) else Uri.parse(url)
        val mi = MediaItem.Builder().setUri(uri).apply {
            if (hls) setMimeType(MimeTypes.APPLICATION_M3U8) else if (url.startsWith("ffwav:")) setMimeType(MimeTypes.AUDIO_WAV)
            if (!hls && (clipBase > 0 || clipEnd > 0)) setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clipBase).setEndPositionMs(if (clipEnd > clipBase) clipEnd else C.TIME_END_OF_SOURCE).build())
        }.build()
        videoDecoder = ""
        p.setMediaItem(mi, startMs.coerceAtLeast(0))
        p.prepare()
        p.playWhenReady = play
    }

    // ---------- radio (engine step 2, 2026-12-07 00:50) ----------

    /** The item open is a radio station (live: no length, "now playing" from the stream). */
    @Volatile var radio = false
        private set
    /** The stream format the engine got for the item playing ("AAC · 48 kHz · 2 ch · 128 kbps"), "" before it's known. */
    fun streamInfo(): String {
        val f = exo?.audioFormat ?: return ""
        val codec = (f.codecs ?: f.sampleMimeType ?: "").substringAfter("audio/").uppercase().replace("MP4A.40.2", "AAC").replace("MP4A.40.5", "HE-AAC").replace("MPEG", "MP3")
        return listOf(codec, if (f.sampleRate > 0) "${f.sampleRate / 1000.0} kHz".replace(".0 ", " ") else "", if (f.channelCount > 0) "${f.channelCount} ch" else "",
            (if (f.bitrate > 0) f.bitrate else f.averageBitrate).takeIf { it > 0 }?.let { "${it / 1000} kbps" } ?: "")
            .filter { it.isNotEmpty() }.joinToString(" · ")
    }
    private var radioResolved = false
    private var openGen = 0
    private var lastNp = ""; private var lastStation = ""

    /**
     * Opens a station: plain Icecast / Shoutcast streams (MP3, AAC / AAC+, Ogg Vorbis / Opus, FLAC) straight away; .pls /
     * .m3u / .xspf playlists read first (their first stream); HLS (.m3u8, or a playlist that turns out to be one) as HLS.
     * A station whose address gives a playlist without saying so in its name is read when the plain open fails.
     */
    fun openRadio(url: String, play: Boolean) {
        radio = true; radioResolved = false; lastNp = ""; lastStation = ""; isVideo = false; clipBase = 0L; clipEnd = -1L
        player(); resetTracks(false); normalSpeed()
        val gen = ++openGen
        RadioTap.leave(); RadioTap.overflowed = false; RadioTap.station = url
        // On mobile data an HLS station plays its lowest-bitrate version (data saved); on Wi-Fi the best one.
        try {
            player().trackSelectionParameters = player().trackSelectionParameters.buildUpon()
                .setForceLowestBitrate(app.prj007.player.NetGuard.cellular.value).build()
        } catch (_: Exception) {}
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        when {
            path.endsWith(".m3u8") -> openNow(url, 0, play, hls = true)
            path.endsWith(".pls") || path.endsWith(".m3u") || path.endsWith(".xspf") || path.endsWith(".asx") -> {
                // The item before is stopped at once (nothing of it plays while the playlist is read).
                try { exo?.stop() } catch (_: Exception) {}
                radioResolved = true; resolveThenOpen(url, byContent = false, msg = "", play = play, gen = gen)
            }
            else -> openNow(url, 0, play, hls = false)
        }
    }

    private val resolver by lazy {
        app.prj007.sources.Net.client(10)
    }

    /** Reads [url] as a playlist (off the main thread), then plays the stream found; nothing found → [Callbacks.m3Error]. */
    private fun resolveThenOpen(url: String, byContent: Boolean, msg: String, play: Boolean = exo?.playWhenReady ?: true, gen: Int = openGen) {
        Thread {
            var found: String? = null; var hls = false; var why = ""
            try {
                var target = url
                for (hop in 0 until 3) {                      // a playlist pointing at another playlist: followed twice
                    val req = okhttp3.Request.Builder().url(target).header("User-Agent", "prj007").header("Icy-MetaData", "0").build()
                    resolver.newCall(req).execute().use { r ->
                        val ct = (r.header("Content-Type") ?: "").lowercase()
                        if (ct.startsWith("audio/") && !ct.contains("mpegurl") && !ct.contains("scpls") || ct.startsWith("video/")) {
                            why = "it sends $ct, not a playlist"; return@use
                        }
                        val body = r.body ?: return@use
                        val bytes = body.source().let { src -> src.request(65_536); src.buffer.readByteArray(minOf(src.buffer.size, 65_536L)) }
                        val text = String(bytes, Charsets.UTF_8)
                        if (text.contains("#EXT-X-")) { found = target; hls = true; return@use }
                        val st = app.prj007.sources.net.StreamLinks.parse(text)
                        if (st == null) why = "no stream address inside" else { found = st.url; target = st.url }
                        Unit
                    }
                    if (hls || found == null) break
                    val fp = found!!.substringBefore('?').lowercase()
                    if (fp.endsWith(".m3u8")) { hls = true; break }
                    if (!(fp.endsWith(".pls") || fp.endsWith(".m3u") || fp.endsWith(".xspf"))) break
                }
            } catch (e: Exception) { why = e.message ?: e.javaClass.simpleName }
            main.post {
                if (gen != openGen) return@post                 // another item was opened meanwhile
                val f = found
                if (f != null && (f != url || hls)) {
                    cb.m3Note("Station address read as a playlist: playing " + (if (hls) "HLS " else "") + f, true)
                    openNow(f, 0, play, hls)
                } else cb.m3Error((if (byContent) "$msg — " else "") + "couldn't read the station's playlist" + (if (why.isNotEmpty()) " ($why)" else ""), false)
            }
        }.start()
    }

    /** ICY StreamTitle / icy-name, or the HLS stream's ID3 title and artist. */
    private fun radioMeta(m: Metadata) {
        var np: String? = null; var name: String? = null; var t2 = ""; var t1 = ""
        for (i in 0 until m.length()) {
            when (val e = m.get(i)) {
                is IcyInfo -> np = e.title?.trim().orEmpty()
                is IcyHeaders -> name = e.name?.trim().orEmpty()
                is TextInformationFrame -> when (e.id) { "TIT2" -> t2 = e.values.firstOrNull().orEmpty().trim(); "TPE1" -> t1 = e.values.firstOrNull().orEmpty().trim() }
                else -> {}
            }
        }
        if (np == null && t2.isNotEmpty()) np = if (t1.isNotEmpty()) "$t1 - $t2" else t2
        val n = np ?: lastNp; val st = name ?: lastStation
        if (n == lastNp && st == lastStation) return
        lastNp = n; lastStation = st
        cb.m3Meta(n, st)
    }

    /** Opened and ready to sound at once (crossfade: the next song waits paused like this). */
    val ready: Boolean get() = exo?.playbackState == Player.STATE_READY
    val active: Boolean get() = exo?.let { it.playbackState != Player.STATE_IDLE } ?: false
    val isPlaying: Boolean get() = exo?.let { it.playWhenReady && (it.playbackState == Player.STATE_READY || it.playbackState == Player.STATE_BUFFERING) } ?: false
    val paused: Boolean get() = exo?.let { !it.playWhenReady && it.playbackState != Player.STATE_IDLE && it.playbackState != Player.STATE_ENDED } ?: false
    val time: Long get() = (exo?.currentPosition?.coerceAtLeast(0) ?: 0L) + clipBase
    val length: Long get() = exo?.duration?.takeIf { it != C.TIME_UNSET && it > 0 }?.let { it + clipBase } ?: -1L

    fun play() { exo?.let { if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.playWhenReady = true } }
    fun pause() { exo?.playWhenReady = false }
    fun stop() { stopTicks(); exo?.let { it.playWhenReady = false; it.stop() } }
    fun seek(ms: Long) {
        // A seek's first buffers come with a "discontinuity" too: the next song's level must not be put on by them.
        dsp.nextDb = Float.NaN; nextLevelBlockUntil = System.currentTimeMillis() + 1_500
        exo?.let { it.seekTo(it.currentMediaItemIndex, (ms - clipBase).coerceAtLeast(0)) }
    }

    // ---------- gapless (2026-12-08 22:29) ----------

    private var nextUrl: String? = null
    private var nextLevelBlockUntil = 0L
    /**
     * Queues [url] to follow the song playing without a gap (Android's player hands over sample to sample, the files'
     * own encoder gaps removed); null takes the queued one away. [levelDb]: the next song's level against this one's
     * (its ReplayGain) — put on exactly where it starts, not a moment later.
     */
    fun setNext(url: String?, levelDb: Float) {
        val p = exo ?: return
        if (radio) return
        if (url != nextUrl) {
            val k = p.currentMediaItemIndex
            if (p.mediaItemCount > k + 1) p.removeMediaItems(k + 1, p.mediaItemCount)
            nextUrl = url
            if (url != null) p.addMediaItem(MediaItem.Builder().setUri(if (url.startsWith("/")) Uri.fromFile(java.io.File(url)) else Uri.parse(url))
                .apply { if (url.startsWith("ffwav:")) setMimeType(MimeTypes.AUDIO_WAV) }.build())
        }
        dsp.nextDb = if (url == null || System.currentTimeMillis() < nextLevelBlockUntil) Float.NaN else levelDb
    }

    // ---------- crossfade on a beat (2026-12-08 22:29) ----------

    /** The phone clock (ms, elapsedRealtime-like nanoTime base) at which the song is heard at [posMs]; null before known. */
    fun wallAt(posMs: Long): Long? {
        val p = exo ?: return null
        if (!p.isPlaying) return null
        return System.nanoTime() / 1_000_000L + (posMs - p.currentPosition)
    }

    /**
     * The next beat heard at or after [fromWallMs] (phone clock, ms) and the beat length in ms, from the last 6 s of the
     * song's bass; null when no steady beat was found.
     */
    fun nextBeat(fromWallMs: Long): Pair<Long, Long>? {
        val b = dsp.lastBeat() ?: return null
        val pu = dsp.posUs; val pn = dsp.posAtNs
        if (pu == Long.MIN_VALUE || pn == 0L) return null
        val beatWall = pn / 1_000_000L + (b.first - pu) / 1000L
        val per = b.second / 1000L
        if (per <= 0) return null
        val k = if (fromWallMs <= beatWall) 0L else (fromWallMs - beatWall + per - 1) / per
        return (beatWall + k * per) to per
    }
    fun setRate(r: Float) { exo?.setPlaybackSpeed(r.coerceIn(0.25f, 4f)) }
    /**
     * Every item starts at normal speed (2026-12-12, request 267 — "pitch accelerated on some songs, the entire song"):
     * the player keeps its speed from item to item, so a video's 1.25× / 1.5× or a crossfade's 4 % beat-sync nudge left on
     * this player (the two crossfade players take turns) carried into the next songs. Logged when it happens.
     */
    private fun normalSpeed() {
        val e = exo ?: return
        val sp = e.playbackParameters.speed
        if (kotlin.math.abs(sp - 1f) > 0.0005f) {
            e.setPlaybackSpeed(1f)
            try { onSpeedFixed?.invoke(sp) } catch (_: Exception) {}
        }
    }
    /** Told when a speed left from before was set back to 1× (Sound engine log). */
    var onSpeedFixed: ((Float) -> Unit)? = null
    val rate: Float get() = exo?.playbackParameters?.speed ?: 1f
    fun release() { stopTicks(); RadioTap.leave(); exo?.release(); exo = null }

    /** The output picked in the app (a Bluetooth device, the speaker …); 0 = Android's own choice. */
    private var preferred: AudioDeviceInfo? = null
    fun preferDevice(id: Int) {
        preferred = if (id <= 0) null else try {
            ctx.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == id }
        } catch (_: Exception) { null }
        exo?.setPreferredAudioDevice(preferred)
    }
}

/**
 * The output sink with the app's processing in front: each decoded buffer is processed once (into its own copy) before
 * Media3's sink gets it. Buffers arrive with their playing time, which the meters use.
 *
 * Checks (2026-12-06 23:36 — log of prj007 0.2.0, Samsung A56 / Android 17: every buffer reached the output lasting
 * half its playing time — "Unexpected audio track timestamp discontinuity", expected +209 ms, got +418 ms):
 * - samples the decoder calls 24-bit (float) are looked at before anything is played: 16-bit samples handed over as
 *   float (out-of-range / NaN / denormal values) → the output is set up again as 16-bit and they're read as 16-bit;
 * - each buffer's length is compared with the time to the next one: if they keep disagreeing (6 in a row), [onMismatch]
 *   is told once (the engine then goes on in 16-bit).
 */
@UnstableApi
class DspSink(sink: AudioSink, private val dsp: AppDsp, private val onNote: (String, Boolean) -> Unit, private val onMismatch: () -> Unit) : ForwardingAudioSink(sink) {
    private var pcm = false
    private var lastIn: ByteBuffer? = null
    private var lastPts = Long.MIN_VALUE
    private var copy: ByteBuffer = ByteBuffer.allocateDirect(0)
    private var fmt: Format? = null
    private var bufSize = 0
    private var outCh: IntArray? = null
    private var floatChecks = 0
    private var prevPts = -1L; private var prevUs = 0L; private var off = 0; private var told = false; private var good = 0

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        pcm = inputFormat.sampleMimeType == MimeTypes.AUDIO_RAW && inputFormat.pcmEncoding in
            intArrayOf(C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT)
        fmt = inputFormat; bufSize = specifiedBufferSize; outCh = outputChannels
        if (pcm) dsp.configure(inputFormat.sampleRate, inputFormat.channelCount, inputFormat.pcmEncoding)
        else dsp.info = "not PCM (" + (inputFormat.sampleMimeType ?: "?") + ") — no processing"
        floatChecks = if (pcm && inputFormat.pcmEncoding == C.ENCODING_PCM_FLOAT) 6 else 0
        lastIn = null; prevPts = -1L; off = 0; good = 0; told = false
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    /** 1 = not float audio (16-bit samples called float), 0 = real float audio, -1 = too quiet to tell. */
    private fun floatVerdict(b: ByteBuffer): Int {
        val d = b.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        var n = 0; var bad = 0; var k = 0
        while (d.remaining() >= 4 && k < 4096) {
            val x = d.float; k++
            if (x == 0f) continue
            n++
            val a = abs(x)
            if (x.isNaN() || x.isInfinite() || a > 8f || a < 1e-12f) bad++
        }
        if (n < 64) return -1
        return if (bad * 5 > n) 1 else 0
    }

    private fun as16() {
        val f = fmt ?: return
        val f16 = f.buildUpon().setPcmEncoding(C.ENCODING_PCM_16BIT).build()
        fmt = f16; floatChecks = 0
        dsp.configure(f16.sampleRate, f16.channelCount, C.ENCODING_PCM_16BIT)
        dsp.info = dsp.info + " (the decoder said 24-bit, gave 16-bit)"
        super.configure(f16, bufSize, outCh)
        onNote("The phone's decoder said 24-bit (float) but gave 16-bit samples — read as 16-bit (" + f16.sampleRate + " Hz)", false)
    }

    private fun frameBytes(): Int = when (fmt?.pcmEncoding) { C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4; C.ENCODING_PCM_24BIT -> 3; else -> 2 } * (fmt?.channelCount ?: 2).coerceAtLeast(1)

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (!pcm) return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        // The same buffer offered again (the sink was full): hand over the same processed copy, not a second pass.
        if (buffer !== lastIn || presentationTimeUs != lastPts) {
            if (floatChecks > 0) when (floatVerdict(buffer)) { 1 -> as16(); 0 -> floatChecks-- }
            val n = buffer.remaining()
            // Length check: this buffer's length (as the format says) against the time to the next buffer.
            val rate = (fmt?.sampleRate ?: 0).coerceAtLeast(1)
            if (prevPts >= 0 && presentationTimeUs > prevPts && prevUs > 0) {
                val real = presentationTimeUs - prevPts
                if (real > prevUs * 13 / 10 || real < prevUs * 10 / 13) {
                    off++
                    if (off == 6 && !told) {
                        told = true
                        onNote("Output timing wrong: buffers last " + prevUs / 1000 + " ms by their format but come every " + real / 1000 +
                            " ms (" + dsp.info + ")", false)
                        onMismatch()
                    }
                } else { off = 0; if (++good == 20) onNote("Output check OK: " + dsp.info, true) }
            }
            prevPts = presentationTimeUs; prevUs = n.toLong() / frameBytes() * 1_000_000L / rate
            if (copy.capacity() < n) copy = ByteBuffer.allocateDirect(n + n / 2).order(ByteOrder.nativeOrder())
            copy.clear()
            dsp.process(buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN), copy, presentationTimeUs)
            copy.flip()
            lastIn = buffer; lastPts = presentationTimeUs
        }
        val done = super.handleBuffer(copy, presentationTimeUs, encodedAccessUnitCount)
        if (done) { buffer.position(buffer.limit()); lastIn = null }
        return done
    }

    /** Videos (Bluetooth sync, 2026-12-10): the sound later (+) or earlier (−) than the picture, µs. */
    @Volatile var syncUs = 0L

    /**
     * The playing position (in the buffers' time) each time the player asks — the meters read peaks at it. The
     * picture follows this clock: told [syncUs] later, it shows its frames that much earlier against the sound.
     */
    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val p = super.getCurrentPositionUs(sourceEnded)
        if (p != AudioSink.CURRENT_POSITION_NOT_SET) { dsp.posUs = p; dsp.posAtNs = System.nanoTime(); return p + syncUs }
        return p
    }

    override fun flush() { lastIn = null; prevPts = -1L; off = 0; dsp.flush(); super.flush() }
    /** Gapless (2026-12-08 22:29): called after the last buffer of a song, before the next one's first — its level goes on here. */
    override fun handleDiscontinuity() { prevPts = -1L; dsp.nextStarts(); super.handleDiscontinuity() }
    override fun reset() { lastIn = null; prevPts = -1L; off = 0; dsp.flush(); super.reset() }
}

/**
 * The app's sound processing for engine007, in float whatever comes in (16-bit, 24-bit, 32-bit or float samples);
 * written back in the same format — TPDF dither when that's 16-bit. Same filters as the native engine (prj007audio.c):
 * 10 peaking bands at 60 … 16 000 Hz for Loudness, one high shelf or peak for Treble, gains gliding buffer by buffer
 * and the level ramping inside each buffer (no clicks), a soft limiter on overs. Peaks are kept every 10 ms with their
 * playing time, for the stereo meters.
 */
/** Android's output buffer sized as for normal speed (request 314), whatever speed it's made ready for. */
@UnstableApi
object SmallTrackBuffer : DefaultAudioSink.AudioTrackBufferSizeProvider {
    private val d = androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider.Builder().build()
    override fun getBufferSizeInBytes(minBufferSizeInBytes: Int, encoding: Int, outputMode: Int, pcmFrameSize: Int, sampleRate: Int, bitrate: Int,
                                      maxAudioTrackPlaybackSpeed: Double): Int =
        d.getBufferSizeInBytes(minBufferSizeInBytes, encoding, outputMode, pcmFrameSize, sampleRate, bitrate, minOf(maxAudioTrackPlaybackSpeed, 1.0))
}

class AppDsp {
    private val nb = 10
    private val eqF = floatArrayOf(60f, 170f, 310f, 600f, 1000f, 3000f, 6000f, 12000f, 14000f, 16000f)
    private val eqQ = floatArrayOf(0.9f, 0.9f, 0.9f, 0.9f, 0.9f, 0.9f, 0.9f, 1.8f, 2.4f, 2.4f)
    @Volatile private var tGainL = 1f
    @Volatile private var tGainR = 1f
    @Volatile private var limit = false
    private val eqTarget = FloatArray(nb)
    @Volatile private var trebleTarget = 0f
    @Volatile private var trebleType = 0
    @Volatile private var trebleHz = 4000f
    @Volatile private var trebleW = 0.6f
    @Volatile private var trebleGen = 1
    @Volatile var info = ""
    /** Clipping (2026-12-08 17:37): frames that went over full scale before the limiter, and the highest level then. */
    @Volatile var overFrames = 0L
    @Volatile var overPeak = 0f
    val rate: Int get() = sr
    /** Output position (buffers' time, µs) last read by the player, and when (System.nanoTime). */
    @Volatile var posUs = Long.MIN_VALUE
    @Volatile var posAtNs = 0L
    /** Gapless: the queued next song's level against this one's, dB (NaN = none / unknown) — put on where it starts. */
    @Volatile var nextDb = Float.NaN
    fun nextStarts() {
        val d = nextDb
        if (d.isNaN()) return
        nextDb = Float.NaN
        val k = 10f.pow(d / 20f)
        tGainL *= k; tGainR *= k
    }

    private var sr = 48000; private var ch = 2; private var enc = C.ENCODING_PCM_16BIT
    private val eqCur = FloatArray(nb); private val eqUsed = FloatArray(nb) { 99f }
    private val bq = Array(nb) { FloatArray(5) }
    private val z = Array(nb) { Array(2) { FloatArray(2) } }
    private var trCur = 0f; private var trUsed = 99f; private var trGenUsed = 0
    private val ts = FloatArray(5); private val tz = Array(2) { FloatArray(2) }
    /** The output device's calibrated equaliser (request 262): before the loudness bands, songs / radio / videos alike. */
    private val ueq = UserEqFilter()
    /** The spatializer (request 349): after the tone and level, before the limiter; front pair only. */
    private val spatial = SpatialStage()
    private var frameIn = FloatArray(8); private var frameOut = FloatArray(8)
    private val lr = FloatArray(2)
    private var prevL = -1f; private var prevR = -1f
    private var rnd = 22222
    // Visualisations (2026-12-07 01:26): the samples as they come in, in ~23 ms blocks, each stamped with when it's heard.
    private val visBuf = FloatArray(2048); private var visN = 0; private var visStart = 0
    private var overThis = false

    // ---------- Sound check capture (2026-12-08 17:40): what the decoder gave and what the processing made ----------
    @Volatile var capArmed = false
        private set
    var capIn: FloatArray? = null
        private set
    var capOut: FloatArray? = null
        private set
    @Volatile var capN = 0
        private set
    private var capMax = 0
    /** Frames the limiter shaped (over 0.9 after the corrections), during the capture. */
    @Volatile var capLim = 0L
        private set
    /** At the capture's start: rate, sample format, levels, loudness bands / treble on. */
    var capRate = 0
        private set
    var capEnc = 0
        private set
    var capGainL = 1f
        private set
    var capGainR = 1f
        private set
    var capEq = false
        private set
    var capTreble = false
        private set

    /** Captures the next [seconds] of sound (stereo, before and after the processing); false: not enough memory. */
    fun captureStart(seconds: Int): Boolean = try {
        val n = sr * seconds
        capIn = FloatArray(n * 2); capOut = FloatArray(n * 2); capMax = n; capN = 0; capLim = 0
        capRate = sr; capEnc = enc; capGainL = tGainL; capGainR = tGainR
        capEq = eqTarget.any { kotlin.math.abs(it) > 0.001f }; capTreble = kotlin.math.abs(trebleTarget) > 0.001f
        capArmed = true; true
    } catch (_: OutOfMemoryError) { capIn = null; capOut = null; false }
    fun captureStop() { capArmed = false }
    fun captureFree() { capArmed = false; capIn = null; capOut = null }

    /** Level (linear, per side), limiter on/off, 10 band gains in dB + the 11th value: treble in dB. */
    fun set(l: Float, r: Float, lim: Boolean, eq: FloatArray) {
        for (b in 0 until nb) eqTarget[b] = if (b < eq.size) eq[b] else 0f
        trebleTarget = if (eq.size > nb) eq[nb] else 0f
        tGainL = l; tGainR = r; limit = lim
    }
    /** Crossfade: the next song's player starts with this one's settings, its level moved by [db] (its ReplayGain). */
    fun copyTo(o: AppDsp, db: Float) {
        val k = if (db.isNaN()) 1f else 10f.pow(db / 20f)
        val eq = FloatArray(nb + 1); for (b in 0 until nb) eq[b] = eqTarget[b]; eq[nb] = trebleTarget
        o.set(tGainL * k, tGainR * k, limit, eq)
        o.treble(trebleType == 1, trebleHz, trebleW)
    }
    /** Feeds the visualisations (off for the song fading out, so two songs don't mix in them). */
    @Volatile var visOn = true
    fun treble(peak: Boolean, hz: Float, w: Float) {
        val t = if (peak) 1 else 0
        if (t != trebleType || hz != trebleHz || w != trebleW) { trebleType = t; trebleHz = hz; trebleW = w; trebleGen++ }
    }

    fun configure(rate: Int, channels: Int, encoding: Int) {
        sr = rate; ch = channels.coerceAtLeast(1); enc = encoding
        spatial.rate(rate)
        if (frameIn.size < ch) { frameIn = FloatArray(ch); frameOut = FloatArray(ch) }
        lpK = (1f - kotlin.math.exp(-2f * PI.toFloat() * 150f / rate.coerceAtLeast(1))).coerceIn(0.001f, 1f)
        info = (when (encoding) { C.ENCODING_PCM_FLOAT -> "24-bit (float)"; C.ENCODING_PCM_24BIT -> "24-bit"; C.ENCODING_PCM_32BIT -> "32-bit"; else -> "16-bit" }) +
            " · " + rate + " Hz · " + channels + " ch"
        flush()
    }
    fun info(): String = info

    fun flush() {
        for (b in 0 until nb) { eqUsed[b] = 99f; z[b][0].fill(0f); z[b][1].fill(0f) }
        trUsed = 99f; tz[0].fill(0f); tz[1].fill(0f); prevL = -1f; ueq.reset()
        synchronized(ring) { count = 0; lastReadUs = Long.MIN_VALUE }
        synchronized(bRing) { bCount = 0 }; lp = 0f; bAcc = 0f
        posUs = Long.MIN_VALUE; posAtNs = 0L
        spatial.reset()
    }

    // ---- beat (crossfade on a beat, 2026-12-08 22:29): the bass energy every 10 ms with its playing time ----
    // Light maths only: one low-pass (~150 Hz) on the mono sum, its energy per 10 ms, rises of that energy as the "hits";
    // the beat length is the lag (0.3…1 s) at which the hits repeat best, the phase where they line up best.
    private val bRing = FloatArray(1024); private val bPts = LongArray(1024)
    private var bHead = 0; private var bCount = 0
    private var lp = 0f; private var lpK = 0.02f; private var bAcc = 0f
    private fun noteBass(us: Long, e: Float) = synchronized(bRing) {
        bRing[bHead] = e; bPts[bHead] = us; bHead = (bHead + 1) and 1023; if (bCount < 1024) bCount++
    }
    /** The last strong beat already decoded (playing time, µs) and the beat length (µs); null if no steady beat. */
    fun lastBeat(): Pair<Long, Long>? {
        val n = 600
        val e = FloatArray(n); val t = LongArray(n)
        synchronized(bRing) {
            if (bCount < n) return null
            for (i in 0 until n) { val k = (bHead - n + i) and 1023; e[i] = bRing[k]; t[i] = bPts[k] }
        }
        // Block length from the times themselves (≈ 10 ms); a jump (seek, new song) means not enough steady sound yet.
        val blk = (t[n - 1] - t[0]) / (n - 1)
        if (blk <= 0 || blk > 20_000) return null
        val o = FloatArray(n)
        for (i in 1 until n) { val d = kotlin.math.sqrt(e[i]) - kotlin.math.sqrt(e[i - 1]); o[i] = if (d > 0f) d else 0f }
        var r0 = 0f; for (i in 0 until n) r0 += o[i] * o[i]
        if (r0 <= 1e-9f) return null
        val lo = (300_000L / blk).toInt().coerceAtLeast(2); val hi = (1_000_000L / blk).toInt().coerceAtMost(n / 3)
        var best = -1; var bestR = 0f
        for (lag in lo..hi) {
            var r = 0f; for (i in lag until n) r += o[i] * o[i - lag]
            r /= (n - lag).toFloat() / n
            if (r > bestR) { bestR = r; best = lag }
        }
        if (best < 0 || bestR < 0.25f * r0) return null          // no steady beat
        // Phase: the offset whose hits (one per beat, back from the end) add up the most.
        var ph = 0; var phS = -1f
        for (j in 0 until best) {
            var sum = 0f; var i = n - 1 - j
            while (i >= 0) { sum += o[i]; i -= best }
            if (sum > phS) { phS = sum; ph = j }
        }
        return t[n - 1 - ph] to best * blk
    }

    // ---- meters: peaks every 10 ms with their playing time ----
    private val ring = LongArray(1024); private val ringL = FloatArray(1024); private val ringR = FloatArray(1024)
    private var head = 0; private var count = 0; private var lastReadUs = Long.MIN_VALUE
    private fun note(us: Long, l: Float, r: Float) = synchronized(ring) {
        ring[head] = us; ringL[head] = l; ringR[head] = r; head = (head + 1) and 1023; if (count < 1024) count++
    }
    /** Highest peaks of the sound played since the last look (at most the last 60 ms), at playing time [us]. */
    fun peaksAt(us: Long, out: FloatArray) = synchronized(ring) {
        var from = lastReadUs
        if (from == Long.MIN_VALUE || from > us || us - from > 200_000L) from = us - 60_000L
        lastReadUs = us
        var l = 0f; var r = 0f; var i = 0
        while (i < count) {
            val k = (head - 1 - i) and 1023; val t = ring[k]
            if (t <= from) break
            if (t <= us) { if (ringL[k] > l) l = ringL[k]; if (ringR[k] > r) r = ringR[k] }
            i++
        }
        out[0] = l; out[1] = r
    }

    private fun peaking(out: FloatArray, f0: Float, q: Float, db: Float) {
        var f = f0; if (f > sr * 0.45f) f = sr * 0.45f
        val a = 10f.pow(db / 40f); val w0 = 2f * PI.toFloat() * f / sr; val cw = cos(w0); val al = sin(w0) / (2f * q)
        val a0 = 1f + al / a
        out[0] = (1f + al * a) / a0; out[1] = -2f * cw / a0; out[2] = (1f - al * a) / a0; out[3] = -2f * cw / a0; out[4] = (1f - al / a) / a0
    }

    private fun updateFilters() {
        ueq.update(sr)
        for (b in 0 until nb) {
            val t = eqTarget[b]; var c = eqCur[b] + (t - eqCur[b]) * 0.5f
            if (abs(t - c) < 0.02f) c = t
            eqCur[b] = c
            if (abs(c - eqUsed[b]) > 0.001f) { peaking(bq[b], eqF[b], eqQ[b], c); eqUsed[b] = c }
        }
        val t = trebleTarget; var c = trCur + (t - trCur) * 0.5f
        if (abs(t - c) < 0.02f) c = t
        trCur = c
        val gen = trebleGen
        if (gen != trGenUsed || abs(c - trUsed) > 0.001f) {
            var f0 = trebleHz; if (f0 > sr * 0.45f) f0 = sr * 0.45f
            val a = 10f.pow(c / 40f); val w0 = 2f * PI.toFloat() * f0 / sr; val cw = cos(w0); val w = trebleW
            if (trebleType == 1) {
                val al = sin(w0) / (2f * w); val a0 = 1f + al / a
                ts[0] = (1f + al * a) / a0; ts[1] = -2f * cw / a0; ts[2] = (1f - al * a) / a0; ts[3] = -2f * cw / a0; ts[4] = (1f - al / a) / a0
            } else {
                val al = sin(w0) / 2f * sqrt((a + 1f / a) * (1f / w - 1f) + 2f); val sA = 2f * sqrt(a) * al
                val a0 = (a + 1f) - (a - 1f) * cw + sA
                ts[0] = a * ((a + 1f) + (a - 1f) * cw + sA) / a0
                ts[1] = -2f * a * ((a - 1f) + (a + 1f) * cw) / a0
                ts[2] = a * ((a + 1f) + (a - 1f) * cw - sA) / a0
                ts[3] = 2f * ((a - 1f) - (a + 1f) * cw) / a0
                ts[4] = ((a + 1f) - (a - 1f) * cw - sA) / a0
            }
            trUsed = c; trGenUsed = gen
        }
    }

    private fun run(x0: Float, c: Int): Float {
        var x = ueq.run(x0, c)
        for (b in 0 until nb) {
            if (abs(eqCur[b]) < 0.001f) continue
            val q = bq[b]; val zz = z[b][c]
            val y = q[0] * x + zz[0]
            zz[0] = q[1] * x - q[3] * y + zz[1]
            zz[1] = q[2] * x - q[4] * y
            x = y
        }
        if (abs(trCur) > 0.001f) {
            val zz = tz[c]
            val y = ts[0] * x + zz[0]
            zz[0] = ts[1] * x - ts[3] * y + zz[1]
            zz[1] = ts[2] * x - ts[4] * y
            x = y
        }
        return x
    }

    /** Overs only: a soft knee from 0.9 to full scale (nothing below is touched). */
    private fun soft(x: Float): Float {
        val a = abs(x); if (a <= 0.9f) return x
        val y = 0.9f + 0.1f * kotlin.math.tanh(((a - 0.9f) / 0.1f).toDouble()).toFloat()
        return if (x < 0) -y else y
    }

    private fun dither(): Float {
        rnd = rnd * 1103515245 + 12345; val a = (rnd ushr 16 and 0x7fff) / 32768f
        rnd = rnd * 1103515245 + 12345; val b = (rnd ushr 16 and 0x7fff) / 32768f
        return (a - b) / 32768f
    }

    private fun read(b: ByteBuffer): Float = when (enc) {
        C.ENCODING_PCM_FLOAT -> b.float
        C.ENCODING_PCM_24BIT -> { val lo = b.get().toInt() and 0xff; val mid = b.get().toInt() and 0xff; val hi = b.get().toInt(); ((hi shl 16) or (mid shl 8) or lo) / 8388608f }
        C.ENCODING_PCM_32BIT -> (b.int / 2147483648.0).toFloat()
        else -> b.short / 32768f
    }
    private fun write(o: ByteBuffer, y: Float) {
        when (enc) {
            C.ENCODING_PCM_FLOAT -> o.putFloat(y)
            C.ENCODING_PCM_24BIT -> { val v = (y * 8388607f).toInt().coerceIn(-8388608, 8388607); o.put(v.toByte()); o.put((v shr 8).toByte()); o.put((v shr 16).toByte()) }
            C.ENCODING_PCM_32BIT -> o.putInt((y.toDouble() * 2147483647.0).toLong().coerceIn(-2147483648L, 2147483647L).toInt())
            else -> o.putShort(((y + dither()) * 32767f).toInt().coerceIn(-32768, 32767).toShort())
        }
    }
    private fun bytesPer(): Int = when (enc) { C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_32BIT -> 4; C.ENCODING_PCM_24BIT -> 3; else -> 2 }

    /** A block of samples to the visualisations, to be heard at [atPts] (the buffers' time): mapped to the phone's clock
     *  through the output's last known position (before it's known: about 0.3 s from now). */
    private fun visOut(atPts: Long) {
        if (!visOn || !app.prj007.phone.Governor.screenOn) return
        val pu = posUs; val pn = posAtNs
        val whenUs = if (pu != Long.MIN_VALUE && pn > 0) pn / 1000 + (atPts - pu) else System.nanoTime() / 1000 + 300_000
        NativeAudio.feed(visBuf, visN, sr, whenUs)
    }

    /** Processes [inp] (little-endian, in the configured format) into [out], same format; [ptsUs] = playing time of its first frame. */
    fun process(inp: ByteBuffer, out: ByteBuffer, ptsUs: Long) {
        out.order(ByteOrder.LITTLE_ENDIAN)
        val frames = inp.remaining() / (bytesPer() * ch)
        if (frames == 0) return
        updateFilters()
        val gl = tGainL; val gr = tGainR
        if (prevL < 0f) { prevL = gl; prevR = gr }
        val dl = (gl - prevL) / frames; val dr = (gr - prevR) / frames
        var l = prevL; var r = prevR
        val lim = limit
        val chunk = (sr / 100).coerceAtLeast(1)
        var pl = 0f; var pr = 0f; var chunkStart = 0
        visN = 0
        // Spatializer (349): only with a stereo pair, and only while on or gliding back to 0 — otherwise untouched.
        val spOn = ch >= 2 && spatial.active()
        var kk = if (spOn) spatial.begin(frames) else 0f
        val kStep = if (spOn) spatial.step else 0f
        val fin = frameIn; val fout = frameOut
        // Request 350 (2026-12-18): the soft knee from 0.9 touched a song's own peaks between −0.9 and 0 dBFS even when
        // nothing in the chain could raise them (gain ≤ 0 dB, no filter acting, no spatializer) — now it stands by only
        // when something can: then the sound passes untouched (the Sound check can say "bit-identical" on loud masters).
        val canRaise = lim || gl > 1f || gr > 1f || prevL > 1f || prevR > 1f || spOn || ueq.active() || abs(trCur) >= 0.001f ||
            (0 until nb).any { abs(eqCur[it]) >= 0.001f } || (ch > 2)
        for (i in 0 until frames) {
            l += dl; r += dr
            if (visN == 0) visStart = i
            // The whole frame first (the spatializer needs left and right together), then each channel's processing.
            for (c in 0 until ch) {
                val s = read(inp); fin[c] = s
                if (c == 0) { visBuf[visN * 2] = s; if (ch == 1) visBuf[visN * 2 + 1] = s } else if (c == 1) visBuf[visN * 2 + 1] = s
                // Channels past the front pair (5.1 / 7.1 videos): level only — the filters keep one state per side
                // (left, right), and sharing the right side's state between four or six channels garbled them (270).
                fout[c] = if (c < 2) run(s, c) * (if (c == 0) l else r) else s * (l + r) * 0.5f
            }
            if (spOn) { lr[0] = fout[0]; lr[1] = fout[1]; spatial.frame(lr, kk); fout[0] = lr[0]; fout[1] = lr[1]; kk += kStep }
            for (c in 0 until ch) {
                val s = fin[c]
                var y = fout[c]
                val ay = abs(y)
                if (ay > 0.999f) { overThis = true; if (ay > overPeak) overPeak = ay }
                if (canRaise && ay > 0.9f) { y = soft(y); if (capArmed && c == 0) capLim++ }
                if (capArmed && c < 2) {
                    val ci = capIn!!; val co = capOut!!; val k = capN * 2 + c
                    ci[k] = s; co[k] = y
                    if (ch == 1) { ci[k + 1] = s; co[k + 1] = y }
                }
                if (c == 0) { if (abs(y) > pl) pl = abs(y) } else if (abs(y) > pr) pr = abs(y)
                write(out, y)
            }
            if (ch == 1) pr = pl
            run { val m = if (ch == 1) visBuf[visN * 2] else (visBuf[visN * 2] + visBuf[visN * 2 + 1]) * 0.5f; lp += lpK * (m - lp); bAcc += lp * lp
                // Speech found for the automatic subtitle sync (request 338) — only while it's wanted.
                if (SpeechVad.on) SpeechVad.feed(m, sr, ptsUs + i * 1_000_000L / sr) }
            if (overThis) { overFrames++; overThis = false }
            if (capArmed && ++capN >= capMax) capArmed = false
            if (++visN == 1024 || i == frames - 1) { visOut(ptsUs + visStart * 1_000_000L / sr); visN = 0 }
            if (i - chunkStart + 1 >= chunk || i == frames - 1) {
                note(ptsUs + chunkStart * 1_000_000L / sr, pl.coerceAtMost(1f), pr.coerceAtMost(1f))
                noteBass(ptsUs + chunkStart * 1_000_000L / sr, bAcc / (i - chunkStart + 1)); bAcc = 0f
                pl = 0f; pr = 0f; chunkStart = i + 1
            }
        }
        prevL = gl; prevR = gr
    }
}
