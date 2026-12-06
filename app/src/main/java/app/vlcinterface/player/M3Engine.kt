package app.vlcinterface.player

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
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * prj007's own engine, step 1: music (2026-12-06 22:52). Android's Media3 player decodes (the phone's decoders: FLAC,
 * MP3, AAC / M4A, Opus, Vorbis, WAV …); the app's sound processing — the same as in vlc interface's native engine:
 * level and balance (Preamp, ReplayGain, per-output Preamp), the 10 Loudness bands, the Treble band (shelf / peak) and
 * a limiter on overs — runs on every buffer in [AppDsp]. NAS songs come through the app's own SMB / SFTP bridges
 * (local HTTP), phone songs by their content address. Radio and videos stay on libVLC until steps 2 and 3.
 */
@UnstableApi
class M3Engine(private val ctx: Context, private val cb: Callbacks) {
    interface Callbacks {
        fun m3Playing()
        fun m3Paused()
        fun m3Ended()
        fun m3Error(msg: String)
        fun m3Time(ms: Long)
        fun m3Length(ms: Long)
        fun m3Buffering(pct: Float)
    }

    val dsp = AppDsp()
    private val main = Handler(Looper.getMainLooper())
    private var exo: ExoPlayer? = null
    @Volatile var duck = 1f
        set(v) { field = v; applyVol() }
    @Volatile var appVol = 1f
        set(v) { field = v; applyVol() }
    private var lastLen = -1L

    private fun player(): ExoPlayer {
        exo?.let { return it }
        val rf = object : DefaultRenderersFactory(ctx) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf<AudioProcessor>(dsp)).build()
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        val p = ExoPlayer.Builder(ctx, rf).setLooper(Looper.getMainLooper()).build()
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
                cb.m3Error(error.errorCodeName + (error.cause?.message?.let { ": $it" } ?: ""))
            }
        })
        exo = p
        applyVol()
        preferred?.let { p.setPreferredAudioDevice(it) }
        return p
    }

    private val tick = object : Runnable {
        override fun run() {
            val p = exo ?: return
            cb.m3Time(p.currentPosition.coerceAtLeast(0))
            noteLength(p)
            main.postDelayed(this, 250)
        }
    }
    private fun startTicks() { main.removeCallbacks(tick); main.post(tick) }
    private fun stopTicks() { main.removeCallbacks(tick) }
    private fun noteLength(p: ExoPlayer) {
        val d = p.duration
        if (d != C.TIME_UNSET && d > 0 && d != lastLen) { lastLen = d; cb.m3Length(d) }
    }
    private fun applyVol() { exo?.volume = (duck * appVol).coerceIn(0f, 1f) }

    /** Opens [url] (http(s)://, content://, file path) at [startMs] and plays (or stays paused). */
    fun open(url: String, startMs: Long, play: Boolean) {
        val p = player()
        lastLen = -1L
        val uri = if (url.startsWith("/")) Uri.fromFile(java.io.File(url)) else Uri.parse(url)
        p.setMediaItem(MediaItem.fromUri(uri), startMs.coerceAtLeast(0))
        p.prepare()
        p.playWhenReady = play
    }

    val active: Boolean get() = exo?.let { it.playbackState != Player.STATE_IDLE } ?: false
    val isPlaying: Boolean get() = exo?.let { it.playWhenReady && (it.playbackState == Player.STATE_READY || it.playbackState == Player.STATE_BUFFERING) } ?: false
    val paused: Boolean get() = exo?.let { !it.playWhenReady && it.playbackState != Player.STATE_IDLE && it.playbackState != Player.STATE_ENDED } ?: false
    val time: Long get() = exo?.currentPosition?.coerceAtLeast(0) ?: 0L
    val length: Long get() = exo?.duration?.takeIf { it != C.TIME_UNSET && it > 0 } ?: -1L

    fun play() { exo?.let { if (it.playbackState == Player.STATE_IDLE) it.prepare(); it.playWhenReady = true } }
    fun pause() { exo?.playWhenReady = false }
    fun stop() { stopTicks(); exo?.let { it.playWhenReady = false; it.stop() } }
    fun seek(ms: Long) { exo?.seekTo(ms.coerceAtLeast(0)) }
    fun setRate(r: Float) { exo?.setPlaybackSpeed(r.coerceIn(0.25f, 4f)) }
    val rate: Float get() = exo?.playbackParameters?.speed ?: 1f
    fun release() { stopTicks(); exo?.release(); exo = null }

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
 * The app's sound processing for the new engine, on 16-bit PCM (as decoded): float inside, TPDF dither on the way out.
 * Same filters as the native engine (vlciaudio.c): 10 peaking bands at 60 … 16 000 Hz for Loudness, one high shelf or
 * peak for Treble, gains gliding buffer by buffer and the level ramping inside each buffer (no clicks), a soft limiter
 * on overs.
 */
@UnstableApi
class AppDsp : BaseAudioProcessor() {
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
    /** Peaks of the last buffer (0…1), for the meters. */
    @Volatile var peakL = 0f; @Volatile var peakR = 0f

    private var sr = 48000; private var ch = 2
    private val eqCur = FloatArray(nb); private val eqUsed = FloatArray(nb) { 99f }
    private val bq = Array(nb) { FloatArray(5) }
    private val z = Array(nb) { Array(2) { FloatArray(2) } }
    private var trCur = 0f; private var trUsed = 99f; private var trGenUsed = 0
    private val ts = FloatArray(5); private val tz = Array(2) { FloatArray(2) }
    private var prevL = -1f; private var prevR = -1f
    private var rnd = 22222

    /** Level (linear, per side), limiter on/off, 10 band gains in dB + the 11th value: treble in dB. */
    fun set(l: Float, r: Float, lim: Boolean, eq: FloatArray) {
        for (b in 0 until nb) eqTarget[b] = if (b < eq.size) eq[b] else 0f
        trebleTarget = if (eq.size > nb) eq[nb] else 0f
        tGainL = l; tGainR = r; limit = lim
    }
    fun treble(peak: Boolean, hz: Float, w: Float) {
        val t = if (peak) 1 else 0
        if (t != trebleType || hz != trebleHz || w != trebleW) { trebleType = t; trebleHz = hz; trebleW = w; trebleGen++ }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        sr = inputAudioFormat.sampleRate; ch = inputAudioFormat.channelCount
        return inputAudioFormat
    }

    override fun onFlush() {
        for (b in 0 until nb) { eqUsed[b] = 99f; z[b][0].fill(0f); z[b][1].fill(0f) }
        trUsed = 99f; tz[0].fill(0f); tz[1].fill(0f); prevL = -1f
    }

    private fun peaking(out: FloatArray, f0: Float, q: Float, db: Float) {
        var f = f0; if (f > sr * 0.45f) f = sr * 0.45f
        val a = 10f.pow(db / 40f); val w0 = 2f * PI.toFloat() * f / sr; val cw = cos(w0); val al = sin(w0) / (2f * q)
        val a0 = 1f + al / a
        out[0] = (1f + al * a) / a0; out[1] = -2f * cw / a0; out[2] = (1f - al * a) / a0; out[3] = -2f * cw / a0; out[4] = (1f - al / a) / a0
    }

    private fun updateFilters() {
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
        var x = x0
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

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytes = inputBuffer.remaining()
        if (bytes == 0) return
        val out = replaceOutputBuffer(bytes)
        val inp = inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val frames = bytes / (2 * ch)
        updateFilters()
        val gl = tGainL; val gr = tGainR
        if (prevL < 0f) { prevL = gl; prevR = gr }
        val dl = if (frames > 0) (gl - prevL) / frames else 0f; val dr = if (frames > 0) (gr - prevR) / frames else 0f
        var l = prevL; var r = prevR
        var pl = 0f; var pr = 0f
        val lim = limit
        for (i in 0 until frames) {
            l += dl; r += dr
            for (c in 0 until ch) {
                val s = inp.short / 32768f
                var y = run(s, if (c == 0) 0 else 1) * (if (c == 0) l else r)
                if (lim || abs(y) > 0.9f) y = soft(y)
                if (c == 0) { if (abs(y) > pl) pl = abs(y) } else if (abs(y) > pr) pr = abs(y)
                val v = ((y + dither()) * 32767f).toInt().coerceIn(-32768, 32767)
                out.putShort(v.toShort())
            }
        }
        prevL = gl; prevR = gr
        peakL = pl.coerceAtMost(1f); peakR = pr.coerceAtMost(1f)
        out.flip()
    }
}
