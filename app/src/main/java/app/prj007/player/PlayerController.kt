package app.prj007.player

import app.prj007.data.CrashLog

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import app.prj007.data.RecentItem
import app.prj007.data.ServerLog
import app.prj007.data.Store
import app.prj007.data.SubStyle
import app.prj007.sources.AUDIO_EXT
import app.prj007.sources.net.SmbBridge
import app.prj007.sources.ext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.log10
import kotlin.math.pow

data class Track(val id: Int, val name: String)

/** Where playback was started from: used by "open folder" taps and the music screen's shortcut. */
data class Origin(
    val kind: String = "single", // folder, local, playlist, radio, link, single
    val sourceId: String = "",
    val uri: String = "",
    val title: String = "",
    val playlistId: String = "",
    val localFolderId: String = "",
)

/**
 * Gain for songs that carry no ReplayGain at all (when ReplayGain is on): the "Songs without ReplayGain" setting under the current level (default 7 dB) (preamps and the
 * player's Preamp slider as set), from the start of the song until its ReplayGain is measured (2026-11-22 18:58).
 */
/** Loudness and treble act 30 % deeper than their slider values (same logic, stronger effect). */
const val TONE_DEPTH = 1.3f

data class PlayItem(
    val uri: String,
    val title: String,
    val isRadio: Boolean = false,
    /** Key used for "whole folder" subtitle offsets, e.g. the parent directory uri. */
    val folderKey: String = "",
    val sourceId: String = "",
    val user: String = "",
    val password: String = "",
    val artist: String = "",
    val album: String = "",
    val trackNo: Int = 0,
    val durationMs: Long = 0,
    /** Cut from a single file by a .cue sheet. */
    val startMs: Long = -1,
    val endMs: Long = -1,
    val artwork: String = "",
    /** SMB version detected for the source ("SMB1" plays through the in-app bridge). */
    val smbVersion: String = "",
    val domain: String = "",
    /** Real file name with its extension (phone addresses have none, so it is stored separately). */
    val fileName: String = "",
) {
    /** The file extension decides: audio extension → music screen, anything else → video player. */
    val ext: String get() = fileName.ifEmpty { Uri.decode(uri).substringBefore('?').substringAfterLast('/') }.ext()
    val isMusic: Boolean get() = !isRadio && ext in AUDIO_EXT
}

data class PlayerState(
    val item: PlayItem? = null,
    val queue: List<PlayItem> = emptyList(),
    val index: Int = -1,
    val origin: Origin = Origin(),
    val isPlaying: Boolean = false,
    /** Paused on purpose (pause button, another app took the sound). Between songs / loading is NOT a pause. */
    val userPaused: Boolean = false,
    val time: Long = 0,
    val length: Long = 0,
    val videoW: Int = 0,
    val videoH: Int = 0,
    val audioTracks: List<Track> = emptyList(),
    val spuTracks: List<Track> = emptyList(),
    val audioTrack: Int = -1,
    val spuTrack: Int = -1,
    val audioDelayMs: Long = 0,
    val spuDelayMs: Long = 0,
    val rate: Float = 1f,
    val nowPlaying: String = "",
    val metaArtist: String = "",
    val metaAlbum: String = "",
    val artworkUrl: String = "",
    /** Loudness (0…15 dB of ISO 226 compensation at 60 Hz) and treble (−12…+12 dB) in use; 0 / 0 = no processing. */
    val loudDb: Float = 0f,
    /** Loudness actually applied (Auto loudness may use less of the setting at higher phone volume). */
    val loudEffDb: Float = 0f,
    val trebleDb: Float = 0f,
    /** Pre-amp of this song / station (−12…+12 dB), on top of ReplayGain for songs; kept per song / station. */
    val radioPreDb: Float = 0f,
    /**
     * The "Songs without ReplayGain" correction in use on this song (0 when it has ReplayGain, for radio and videos).
     * The front Preamp slider shows it added to the song's own Preamp, so the slider shows the real level (2026-11-28 10:58).
     */
    val noRgShownDb: Float = 0f,
    /** This song (station) has its own saved loudness / treble (Recall brings them back). */
    val toneSaved: Boolean = false,
    /** Radio: the name the station announces about itself (ICY name), if any. */
    val stationName: String = "",
    val buffering: Float = 100f,
    val error: String = "",
    val ended: Boolean = false,
    /** The song just ended: its picture is cleared at once (until the next song shows its own). */
    val songOver: Boolean = false,
    val rgInfo: String = "",
    val sleepUntil: Long = 0,
    val sleepEndOfTrack: Boolean = false,
    /** Sleep after this many songs (the playing one counts as 1); 0 = off. */
    val sleepSongs: Int = 0,
) {
    val hasNext: Boolean get() = index >= 0 && index + 1 < queue.size
    val hasPrev: Boolean get() = index > 0
    val upNext: List<PlayItem> get() = if (index >= 0) queue.drop(index + 1).take(2) else emptyList()
}

/**
 * The app's player for songs, radio and videos, with a play queue — all on engine007 (Media3 with the app's sound
 * processing and FFmpeg for what Android can't do; libVLC removed 2026-12-10).
 */
class PlayerController(internal val context: Context, internal val store: Store) {
    internal val main = Handler(Looper.getMainLooper())
    internal val am = context.getSystemService(AudioManager::class.java)
    private var attachedLayout: VideoView007? = null
    private var pendingSeek: Long = -1
    private var offsetsApplied = false
    /** Network hiccup retries of the item playing (request 35): reopened at its place, silently, before any skip. */
    private var netRetries = 0
    private var netRetryUri: String? = null
    /** The queue in its original order while it is shown/played in random order (null = queue is in order). */
    internal var orderedQueue: List<PlayItem>? = null
    /** The list as loaded (NAS songs included), in its order: brought back when the NAS is usable again. */
    @Volatile internal var fullList: List<PlayItem> = emptyList()

    internal val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state

    /** Name of the current audio output, used for per-device offsets, preamp and balance. */
    var currentOutputName: String = ""
        set(v) { field = v; if (m3Made) applySoundChain() }

    // ---------- ReplayGain (app output) ----------

    /** Gain in dB for the playing music item (ReplayGain + its pre-amp, clip-limited); 0 if untagged. */
    private var rgDb = 0f
    /** The playing song's peak (ReplayGain tag, linear) for clip protection over the whole gain; 0 = unknown. */
    @Volatile private var rgPeak = 0f
    internal val bg = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main + CrashLog.guard)
    private var rgJob: kotlinx.coroutines.Job? = null

    /**
     * A scan just measured the playing song: its value is used at once, for this song only (until its file is
     * written back). The next song loads its own value as usual.
     */
    @Volatile private var scannedRg: Pair<String, app.prj007.sources.replaygain.Rg>? = null
    fun applyScannedRg(uri: String, values: Map<String, String>) {
        fun f(k: String) = values[k]?.replace("dB", "")?.trim()?.toFloatOrNull()
        val rg = app.prj007.sources.replaygain.Rg(f("REPLAYGAIN_TRACK_GAIN"), f("REPLAYGAIN_TRACK_PEAK"), f("REPLAYGAIN_ALBUM_GAIN"), f("REPLAYGAIN_ALBUM_PEAK"))
        main.post {
            val s = _state.value; val item = s.item ?: return@post
            if (!app.prj007.sources.replaygain.sameSong(item.uri, uri)) return@post
            // One change only (18:58): the first measured value is used for the rest of this song; the scan's later
            // reports for it (the same track value again, or the album value at the end of an album scan) are not —
            // the next play of the song uses whatever was written.
            if (scannedRg?.first == item.uri) return@post
            scannedRg = item.uri to rg
            ServerLog.log("player", "rg", "", "", true, "\"${item.title}\": ReplayGain just measured, used now — track ${rg.trackGain?.let { "%.2f dB".format(java.util.Locale.US, it) } ?: "?"}")
            loadReplayGain(item, s)
        }
    }
    /** The song's ReplayGain as the player uses it (tags, scan values kept in the app). */
    suspend fun rgOf(item: PlayItem) = rgFor(item)

    private suspend fun rgFor(item: PlayItem) = scannedRg?.takeIf { it.first == item.uri }?.second
        ?: app.prj007.sources.replaygain.ReplayGain.read(context, item.uri, item.user, item.password, item.domain, item.smbVersion)

    /** The song the level in [rgDb] belongs to. */
    @Volatile private var rgUri = ""
    private fun overVpnNoRg(item: PlayItem) = app.prj007.sources.net.VpnLink.overVpn(item.uri)
    /** A song without ReplayGain: one global setting (default −7 dB), at home and over the VPN alike (2026-11-28 10:56). */
    @Suppress("UNUSED_PARAMETER")
    internal fun noRgDb(item: PlayItem): Float = store.current.settings.noRgDb
    private fun dbText(v: Float) = (if (v > 0f) "+" else if (v < 0f) "−" else "") + "%.1f".format(java.util.Locale.US, kotlin.math.abs(v)) + " dB"

    /** "Songs without ReplayGain" moved: a playing song without ReplayGain takes the new level at once (app output). */
    fun noRgChanged() {
        val s = _state.value
        val item = s.item ?: return
        if (item.isRadio) {
            _state.value = s.copy(noRgShownDb = if (store.current.settings.rgMode != "off") store.current.settings.noRgDb else 0f)
            applySoundChain(); return
        }
        if (!s.rgInfo.startsWith("No RG")) return
        // libVLC's own output: it applies the new value from the next item; the Preamp slider shows it at once.
        // 2026-12-08 17:37: "the app does the sound" = its own output OR engine007 (was: its own output only, so on the
        // engine007 ReplayGain was taken as libVLC's job — and nobody applied it).
        if (!appDsp()) { _state.value = s.copy(noRgShownDb = store.current.settings.noRgDb); return }
        rgUri = ""
        loadReplayGain(item, s)
    }

    private fun loadReplayGain(item: PlayItem, s: PlayerState) {
        if (scannedRg?.first != item.uri) scannedRg = null      // next song: back to its own value
        rgJob?.cancel()
        val set = store.current.settings
        // The level the song starts at is set right away, so it doesn't start at one level and move once its tags are read
        // (18:58: one change at most — none for a song whose ReplayGain is known, one when a missing one gets measured):
        // known ReplayGain (read before, or kept by a scan) → its value; otherwise the "no ReplayGain" level (the setting, default 7 dB lower).
        // The same song again (ReplayGain just measured, RGain switched): the level stays until the new one is worked out.
        if (rgUri != item.uri || !item.isMusic || set.rgMode == "off") {
            rgUri = item.uri
            rgPeak = 0f
            // Radio (2026-11-28 11:01): a stream never has ReplayGain, so it always takes the "Songs without ReplayGain"
            // correction while ReplayGain is on — nothing is read, scanned or written for it.
            _state.value = _state.value.copy(noRgShownDb = if (item.isRadio && set.rgMode != "off") set.noRgDb else 0f)
            rgDb = if (!item.isMusic || set.rgMode == "off" || !appDsp()) 0f else {
                val k = app.prj007.sources.replaygain.ReplayGain.known(item.uri)
                val album = rgModeFor(s) == "album"
                val g = if (album) k?.albumGain ?: k?.trackGain else k?.trackGain ?: k?.albumGain
                val pk = if (album) k?.albumPeak ?: k?.trackPeak else k?.trackPeak ?: k?.albumPeak
                if (g == null) noRgDb(item).also { nr -> _state.value = _state.value.copy(noRgShownDb = nr) } else {
                    var d = g + set.rgPreampDb
                    if (set.rgClipProtect && pk != null && pk > 0f) { d = minOf(d, -20f * log10(pk)); rgPeak = pk }
                    d
                }
            }
            // Put on now, before the song is heard (the previous song's level used to stay until the tags were read).
            applySoundChain()
        }
        if (!item.isMusic || set.rgMode == "off") return
        askRgWriteAccess(item)
        rgLookAhead()
        val mode = rgModeFor(s)
        rgJob = bg.launch {
            val rg = rgFor(item)
            if (_state.value.item !== item) return@launch
            val album = mode == "album"
            val gain = if (album) rg?.albumGain ?: rg?.trackGain else rg?.trackGain ?: rg?.albumGain
            val peak = if (album) rg?.albumPeak ?: rg?.trackPeak else rg?.trackPeak ?: rg?.albumPeak
            val used = if (gain == null) "" else if (album && rg?.albumGain != null || !album && rg?.trackGain == null) "album" else "track"
            // No ReplayGain in the song: played as it is — no preamp at all (the scan question takes care of it), and the
            // player line says so.
            // Over the VPN (home NAS away from home) a missing ReplayGain isn't scanned (too slow there): the song
            // plays 6 dB lower instead, so untagged loud songs don't jump out; songs with ReplayGain play as usual.
            val overVpn = gain == null && overVpnNoRg(item)
            var db = if (gain == null) noRgDb(item) else gain + set.rgPreampDb
            var limited = false
            if (gain != null && set.rgClipProtect && peak != null && peak > 0f) { val cap = -20f * log10(peak); if (cap < db) { db = cap; limited = true } }
            if (fadeOut != null && kotlin.math.abs(db - rgDb) > 0.5f) try { app.prj007.data.ServerLog.log("sound-engine", "level", "", "", true,
                "Crossfade: \"${item.title}\" ReplayGain read from its tags ${"%+.1f".format(java.util.Locale.US, db)} dB (was ${"%+.1f".format(java.util.Locale.US, rgDb)} dB when the fade was prepared)") } catch (_: Exception) {}
            rgDb = db
            _state.value = _state.value.copy(noRgShownDb = if (gain == null) db else 0f)
            rgPeak = if (gain != null && peak != null && peak > 0f) peak else 0f
            if (rg?.trackGain == null && !overVpnNoRg(item)) askRgScan(item)      // only a missing track value (2026-11-30)
            fun f(v: Float) = (if (v >= 0) "+" else "−") + "%.2f".format(java.util.Locale.US, kotlin.math.abs(v)) + " dB"
            // Shows the song's own value (exactly as in its tags / the scan: track or album). When what is played
            // differs — preamp added, or lowered so the loudest peak can't clip — that is said separately.
            val info = when {
                (rg == null || gain == null) && overVpn -> "No RG · ${dbText(db)} (over VPN, no scan)"
                rg == null || gain == null -> "No RG · ${dbText(db)} until measured"
                kotlin.math.abs(db - gain) < 0.005f -> "RG $used ${f(gain)}"
                else -> "RG $used ${f(gain)} · plays ${f(db)}" + when {
                    limited && set.rgPreampDb != 0f -> " (preamp, peak limit)"
                    limited -> " (peak limit)"
                    else -> " (preamp)"
                }
            }
            _state.value = _state.value.copy(rgInfo = info)
            applySoundChain()
        }
    }

    // ---------- engine007: songs (step 1, 2026-12-06), radio (step 2), videos (step 3, 2026-12-10 — libVLC removed) ----------
    // Two players since 2026-12-08 22:29 (crossfade): the one heard now ([m3]) and a spare that starts the next song while
    // the first fades out; they swap at each crossfade. Only the player heard now reports to the app.
    internal var m3Cur: Engine007? = null
    internal var m3Spare: Engine007? = null
    internal val m3: Engine007 get() = m3Cur ?: makeM3().also { m3Cur = it }
    internal fun makeM3(): Engine007 {
        m3Made = true
        val gate = M3Gate()
        return Engine007(context, gate).also { e ->
            gate.e = e; if (m3DevId > 0) e.preferDevice(m3DevId)
            e.onSpeedFixed = { sp -> ServerLog.log("sound-engine", "engine007", "speed", "", false,
                "Speed ${"%.2f".format(java.util.Locale.US, sp)}× left on the player from before — set back to 1× for \"${_state.value.item?.title ?: "?"}\"") }
        }
    }
    /** Both players (the spare only once made). */
    private fun m3Each(f: (Engine007) -> Unit) { m3Cur?.let(f); m3Spare?.let(f) }
    /** Passes a player's news on only while it is the one heard (the one fading out, or getting ready, stays quiet). */
    private inner class M3Gate : Engine007.Callbacks {
        var e: Engine007? = null
        private fun on() = e != null && e === m3Cur
        override fun m3Playing() { if (on()) m3cb.m3Playing() }
        override fun m3Paused() { if (on()) m3cb.m3Paused() }
        override fun m3Ended() { if (on()) m3cb.m3Ended() }
        override fun m3Error(msg: String, io: Boolean) { if (on()) m3cb.m3Error(msg, io) }
        override fun m3Meta(nowPlaying: String, station: String) { if (on()) m3cb.m3Meta(nowPlaying, station) }
        // Between a hand-over and the next song taking its place in the app: the new song's time and length aren't
        // put on the song that just finished (its time stays at its full length — counted as heard whole).
        override fun m3Time(ms: Long) { if (on() && !joinHold) { m3cb.m3Time(ms); try { joinTick(ms) } catch (_: Exception) {} } }
        override fun m3Length(ms: Long) { if (on() && !joinHold) m3cb.m3Length(ms) }
        override fun m3Buffering(pct: Float) { if (on()) m3cb.m3Buffering(pct) }
        override fun m3Note(msg: String, ok: Boolean) { m3cb.m3Note(msg, ok) }
        override fun m3Advanced() { if (on()) m3cb.m3Advanced() }
        override fun m3Video(w: Int, h: Int, pixelRatio: Float) { if (on()) m3cb.m3Video(w, h, pixelRatio) }
        override fun m3FirstFrame() { if (on()) m3cb.m3FirstFrame() }
        override fun m3Tracks() { if (on()) m3cb.m3Tracks() }
        override fun m3Cues(text: String) { if (on()) m3cb.m3Cues(text) }
    }
    /** The output picked in the app (device id), kept for engine007 even before it exists (2026-12-08 17:37). */
    @Volatile private var m3DevId = 0
    private var m3Made = false
    /** The item playing now is on engine007. */
    @Volatile var m3Active = false
        private set
    /** The app's own processing acts on the sound (engine007 plays everything since 2026-12-10). */
    internal fun appDsp(): Boolean = m3Active

    /** Everything plays on engine007 (libVLC removed 2026-12-10); kept for the callers that ask. */
    @Suppress("UNUSED_PARAMETER")
    internal fun useM3(item: PlayItem): Boolean = true

    /** Videos whose container only FFmpeg reads (or Media3 couldn't): opened through FfDemux. */
    private val ffDemuxed = java.util.Collections.synchronizedSet(HashSet<String>())
    private val DEMUX_EXT = setOf("wmv", "asf", "wma", "rm", "rmvb", "ra", "ogv", "ogm", "nut", "wtv", "dv", "dvr-ms", "divx", "xvid", "mxf", "nsv", "vivo", "amv", "smk", "bik", "roq", "vqf")
    private fun useDemux(item: PlayItem): Boolean = !item.isMusic && !item.isRadio && app.prj007.player.ff.FfNative.available() &&
        (item.ext in DEMUX_EXT || item.uri in ffDemuxed || item.uri.startsWith("ftp://"))

    /** Songs Media3 failed on that FFmpeg (inside engine007) tries next (engine step 3, 2026-12-10). */
    private val ffTried = java.util.Collections.synchronizedSet(HashSet<String>())
    /** engine007 decodes it with FFmpeg: a format the phone / Media3 can't, or one Media3 failed on this run. */
    internal fun useFf(item: PlayItem): Boolean = item.isMusic && FfAudio.available && (FfAudio.wants(item) || item.uri in ffTried || item.uri.startsWith("ftp://"))

    /** What engine007 plays: the item's address, through FFmpeg when [useFf] (songs) or [useDemux] (videos). */
    internal fun m3UrlFor(item: PlayItem, noCache: Boolean = false): String {
        val src = m3SourceFor(item, noCache)
        return when {
            useFf(item) -> FfAudio.urlFor(src)
            useDemux(item) -> app.prj007.player.ff.FfDemux.urlFor(src)
            else -> src
        }
    }

    /** Where engine007 reads the song: phone files directly, NAS songs through the app's SMB / SFTP bridges. */
    internal fun m3SourceFor(item: PlayItem, noCache: Boolean = false): String {
        if (item.isRadio) return item.uri                       // the engine reads playlists / HLS itself
        val cached = if (noCache) null else app.prj007.sources.net.Prefetch.localFor(item.uri)
        return when {
            item.uri.startsWith("content://") -> { if (cardMissing(item)) throw java.io.IOException("SD card not available"); item.uri }
            item.uri.startsWith("smb://") && app.prj007.sources.net.SftpAccess.viaSftp(item) != null -> {
                val src = app.prj007.sources.net.SftpAccess.viaSftp(item)!!; val sa = app.prj007.sources.net.SftpAccess
                app.prj007.sources.net.Sftp.urlFor(sa.toSftp(src, item.uri), sa.user(src), sa.pass(src), fill = true)
            }
            // Plex (2026-12-10): the server's address that answered last, with the sign-in key.
            item.uri.startsWith("plex://") -> app.prj007.sources.plex.Plex.streamUrl(item.uri) ?: throw java.io.IOException("Plex server not found yet")
            cached != null -> cached.absolutePath
            item.uri.startsWith("smb://") -> SmbBridge.urlFor(app.prj007.sources.net.VpnLink.route(item.uri), item.smbVersion.ifEmpty { "SMB2" }, item.user, item.password, item.domain)
            item.uri.startsWith("sftp://") -> app.prj007.sources.net.Sftp.urlFor(item)
            // FTP (2026-12-10): read by engine007's FFmpeg, with the log-in in the address.
            item.uri.startsWith("ftp://") -> FfProbe.ftpUrl(item)
            item.uri.startsWith("/") || item.uri.startsWith("file://") -> item.uri.removePrefix("file://")
            else -> app.prj007.sources.net.VpnLink.route(item.uri)
        }
    }

    internal val eIsPlaying: Boolean get() = m3Active && m3.isPlaying
    internal val eTime: Long get() = if (m3Active) m3.time else 0L
    private val eLength: Long get() = if (m3Active) m3.length else -1L
    private val eRate: Float get() = if (m3Made) m3.rate else 1f
    /** Playing / paused / ended-or-stopped (end watch). */
    internal val eState: Int get() = if (!m3Active) STATE_STOPPED else when { m3.isPlaying -> STATE_PLAYING; m3.paused -> STATE_PAUSED; else -> STATE_STOPPED }
    private fun ePlay() { m3.play() }
    internal fun ePause() { finishFade(); if (m3Made) m3.pause() }
    internal fun eStop() { cancelJoin(); if (m3Made) m3.stop() }
    private fun eSetTime(t: Long) { finishFade(); cancelPlan(); m3.seek(t) }
    internal fun eSetVolume(v: Int) { m3Each { it.duck = (v / 100f).coerceIn(0f, 1f) } }
    private fun eSetRate(r: Float) { m3.setRate(r) }
    private fun eSetPosition(frac: Float) { val l = m3.length; if (l > 0) m3.seek((l * frac).toLong()) }
    internal fun appVolOut(v: Float) { val h = if (BtQuality.on()) 1f else HalfVol.k; m3Each { it.appVol = v * h } }   // × the half volume step (316)
    /** The output picked in the app (OutputRouter): engine007 plays there too. */
    fun m3Device(id: Int) { m3DevId = id; m3Each { it.preferDevice(id) } }
    /** Stereo meters on: engine007 plays. */
    val metersOn: Boolean get() = m3Active
    /** Stereo peaks for the meters, matched to what is heard. */
    fun meterPeaks(out: FloatArray) { if (m3Active) m3.peaks(out) else { out[0] = 0f; out[1] = 0f } }
    /** engine007 output bits (16 / 24): applied at once, the song carries on at the same place. */
    fun m3Bits(b: Int) { m3Each { it.setBits(b) } }
    /** What engine007 sends to the output now ("24-bit (float) · 44100 Hz · 2 ch"), empty when it isn't playing. */
    fun m3OutInfo(): String = if (m3Active) m3.outInfo() else ""
    /** engine007's processing while it plays (the Sound check captures through it), else null. */
    fun m3Dsp(): AppDsp? = if (m3Active) m3.dsp else null
    /** engine007's stream format now (codec, rate, channels, bitrate). */
    fun m3StreamInfo(): String = if (m3Active) m3.streamInfo() else ""

    private val m3cb = object : Engine007.Callbacks {
        override fun m3Playing() {
            if (!m3Active) return
            val s = _state.value
            app.prj007.App.everPlayed = true
            _state.value = s.copy(isPlaying = true, error = "", ended = false, buffering = 100f, userPaused = false)
            failsInRow = 0
            // 2026-12-08 17:03 (no sound on engine007): the volume put back here as on libVLC's "playing" — a queue
            // brought back on opening (loaded paused at volume 0) or a sleep that faded out left engine007 at 0.
            if (startPaused) { startPaused = false; appVolOut(appVolume * fadeK); pause() }
            if (!ducked) eSetVolume((100 * fadeK).toInt())
            appVolOut(if (sleepClosing) 0f else appVolume * fadeK)
            applySoundChain()
            if (!offsetsApplied) {
                offsetsApplied = true
                applyStoredOffsets()
                readMeta()
                s.item?.takeIf { !it.isRadio && it.uri.contains("://") && !it.uri.startsWith("content://") && !it.uri.startsWith("file://") }?.let { item ->
                    ServerLog.log(item.uri, "play", item.uri.substringBefore("://").uppercase(), item.user, true, "Playing ${item.title} (engine007)")
                }
                // A video: what engine007 decodes it with (the phone's decoder or FFmpeg), in the Sound engine log.
                s.item?.takeIf { !it.isMusic && !it.isRadio }?.let { v ->
                    main.postDelayed({
                        if (_state.value.item !== v) return@postDelayed
                        val f = m3.videoFormat()
                        ServerLog.log("sound-engine", "engine007", "video", "", true, "Video \"${v.title}\" on engine007: " +
                            listOfNotNull(f?.sampleMimeType?.substringAfter('/'), f?.codecs, f?.let { "${it.width}×${it.height}" }).joinToString(" · ") +
                            " · decoder " + m3.videoDecoderName().ifEmpty { "?" } + (if (useDemux(v)) " · read by FFmpeg" else "") + " · sound " + m3.streamInfo(), v.uri)
                    }, 1_500)
                }
                // The station's stream as the engine got it (codec, rate, channels, bitrate — the station's icy-br when the
                // stream doesn't say) and what goes to the output; and whether the recording shares the connection.
                s.item?.takeIf { it.isRadio }?.let {
                    val info = m3.streamInfo().let { i -> if ("kbps" in i) i else listOf(i, RadioTap.headers["icy-br"]?.substringBefore(',')?.trim()?.takeIf { b -> b.isNotEmpty() }?.let { b -> "$b kbps" } ?: "").filter { x -> x.isNotEmpty() }.joinToString(" · ") }
                    ServerLog.log("sound-engine", "engine007", "Media3", "", true, "Station \"${it.title}\" on engine007: ${info.ifEmpty { "stream" }} → ${m3.outInfo()}" +
                        if (RadioTap.station == it.uri) " · recording shares the connection" else "", it.uri)
                }
            }
        }
        override fun m3Paused() { if (!m3Active) return; _state.value = _state.value.copy(isPlaying = false); saveProgress() }
        override fun m3Ended() { if (!m3Active) return; handleEnd(_state.value) }
        override fun m3Advanced() {
            if (!m3Active) return
            // Gapless: the queued song is already sounding. The one before counts as heard to its end (its time is put
            // at its length, not the new song's first moments), then the queue moves on as at a song's end.
            val n = gapItem; gapItem = null; gapUrl = null
            val s = _state.value
            handoff = n; joinHold = n != null
            if (s.length > 0) _state.value = s.copy(time = s.length)
            endHandled = false
            handleEnd(_state.value)
        }
        override fun m3Time(ms: Long) {
            if (!m3Active) return
            val s = _state.value
            lastTick = System.currentTimeMillis(); _state.value = s.copy(time = ms)
            if (s.isPlaying) { toneTick(lastTick); clipTick(lastTick) }
            val it0 = s.item
            if (it0 != null && it0.uri.startsWith("smb://") && lastTick - nasSeenAt > 10_000) {
                nasSeenAt = lastTick; try { app.prj007.sources.library.NetIndex.sawWorking(it0) } catch (_: Exception) {}
            }
        }
        override fun m3Length(ms: Long) {
            if (!m3Active) return
            _state.value = _state.value.copy(length = ms)
            _state.value.item?.let { if (it.endMs <= 0) QueueLength.noteLength(it.uri, ms) }
        }
        override fun m3Buffering(pct: Float) { if (m3Active) _state.value = _state.value.copy(buffering = pct) }
        override fun m3Note(msg: String, ok: Boolean) {
            ServerLog.log("sound-engine", "engine007", "Media3", "", ok, msg, _state.value.item?.uri ?: "")
        }
        override fun m3Meta(nowPlaying: String, station: String) {
            if (!m3Active) return
            val s = _state.value; val item = s.item ?: return
            if (!item.isRadio) return
            // As with libVLC's tags: some streams put the song into the station name ("Artist - Song" there counts as the song).
            val np = nowPlaying.ifEmpty { if (splitNowPlaying(station).first.isNotEmpty()) station else "" }
            val sn = station.takeIf { it != np && !it.contains("://") } ?: ""
            if (np != s.nowPlaying || sn != s.stationName) {
                _state.value = s.copy(nowPlaying = np, stationName = sn)
                if (np != s.nowPlaying) radioSongChanged(item, np)
            }
        }
        override fun m3Error(msg: String, io: Boolean) {
            if (!m3Active) return
            val s = _state.value; val item = s.item ?: return
            // A station's connection lost / refused: shown as the station's error; the radio watch reconnects every 5 s
            // for the time set in Settings → Radio, then goes to the next station — the same rules as with libVLC.
            if (item.isRadio && io) {
                ServerLog.log("player", "radio", "", "", false, "\"${item.title}\": stream lost on engine007 ($msg)")
                _state.value = s.copy(isPlaying = false, error = "Stream lost: $msg")
                return
            }
            // Not played by Media3's decoders (a format the phone can't decode): engine007's FFmpeg tries it first
            // (engine step 3, 2026-12-10), then libVLC plays it, at the same place.
            val at0 = s.time.coerceAtLeast(0)
            if (item.isMusic && FfAudio.available && item.uri !in ffTried && !FfAudio.wants(item) && !io) {
                ffTried += item.uri
                ServerLog.log("sound-engine", "engine007", "Media3", "", false, "Media3 couldn't decode ${item.title} ($msg) — engine007 tries FFmpeg", item.uri)
                main.post { if (_state.value.item?.uri == item.uri) startItem(_state.value.index, at0) }
                return
            }
            // Videos (2026-12-10): a container Media3 can't read → FFmpeg's demuxer; the phone's decoder failing on it →
            // FFmpeg decodes the picture (kept for this video); both at the same place.
            if (!item.isMusic && !item.isRadio && !io && app.prj007.player.ff.FfNative.available()) {
                val container = "UNRECOGNIZED" in msg.uppercase() || "PARSING_CONTAINER" in msg.uppercase() || "CONTAINER_UNSUPPORTED" in msg.uppercase()
                if (container && item.uri !in ffDemuxed) {
                    ffDemuxed += item.uri
                    ServerLog.log("sound-engine", "engine007", "Media3", "", false, "Media3 couldn't read ${item.title} ($msg) — engine007 opens it with FFmpeg", item.uri)
                    main.post { if (_state.value.item?.uri == item.uri) startItem(_state.value.index, at0) }
                    return
                }
                if (!container && !VideoAuto.software(item.uri) && VideoAuto.mayReopen(item.uri)) {
                    VideoAuto.markSoftware(item.uri)
                    ServerLog.log("sound-engine", "engine007", "Media3", "", false, "The phone's decoder failed on ${item.title} ($msg) — FFmpeg decodes it (kept for this video)", item.uri)
                    main.post { if (_state.value.item?.uri == item.uri) startItem(_state.value.index, at0) }
                    return
                }
            }
            // A network hiccup (NAS busy, Wi-Fi blip, 2026-11-28 request 35): the item is reopened silently at its place
            // after 2 s, then 5 s, before it counts as failed and the queue moves on.
            if (io && !item.isRadio && (item.uri.contains("://") && !item.uri.startsWith("content://") && !item.uri.startsWith("file://")) && netRetries < 2 && !stopping) {
                netRetries++; netRetryUri = item.uri
                stopping = true                     // the engine standing still meanwhile isn't the end of the item
                ServerLog.log(item.uri, "play", item.uri.substringBefore("://").uppercase(), item.user, false,
                    "${item.title}: read failed ($msg) — trying again at ${at0 / 1000} s ($netRetries of 2, nothing shown)")
                main.postDelayed({ if (_state.value.item?.uri == item.uri && !endHandled) startItem(_state.value.index, at0) else stopping = false }, if (netRetries == 1) 2_000L else 5_000L)
                return
            }
            // A phone file Android renumbered (rescan, update): found again by its folder and name, played at the same place,
            // and its new address put in the queue and the playlists (2026-12-13, request 281).
            if (item.uri.startsWith("content://media/") && ("FILE_NOT_FOUND" in msg || "No item at" in msg) && item.uri !in relinkTried) {
                relinkTried += item.uri
                stopping = true
                bg.launch {
                    val nu = try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.prj007.sources.library.MediaRelink.find(context, item) } } catch (_: Exception) { null }
                    main.post {
                        stopping = false
                        if (nu != null && nu != item.uri) {
                            ServerLog.log("phone", "play", "FILE", "", true, "${item.title}: Android gave it a new address — found again by its folder and name, queue and playlists updated", nu)
                            replaceUri(item.uri, nu)
                        }
                        if (_state.value.item?.uri == (nu ?: item.uri) || _state.value.item?.uri == item.uri) startItem(_state.value.index, at0)
                    }
                }
                return
            }
            ServerLog.log("sound-engine", "engine007", if (useFf(item) || useDemux(item)) "FFmpeg" else "Media3", "", false, "engine007 couldn't play ${item.title} ($msg)", item.uri)
            if (item.uri.startsWith("content://")) {
                ServerLog.log("phone", "play", "FILE", "", false, "Could not play ${item.title}" + if (cardMissing(item)) ": SD card not available" else ": $msg",
                    app.prj007.sources.library.PhysicalPath.of(context, item))
                // A phone file that can't be played (card present): unreadable — hidden from now on (01:08).
                if (!cardMissing(item) && !io) { app.prj007.sources.Ignore.markUnreadable(item.uri); encryptedNote() }
            } else ServerLog.log(item.uri, "play", item.uri.substringBefore("://").uppercase(), item.user, false, "Could not play ${item.title}: $msg")
            _state.value = _state.value.copy(isPlaying = false, error = "Could not play this item")
            // A failing item doesn't halt the queue; several failures in a row stop instead of racing through the list.
            if (!endHandled && !stopping) {
                failsInRow++
                if (failsInRow < 5) main.postDelayed({ if (_state.value.item === item && !endHandled) handleEnd(_state.value) }, 1_000)
                else askAfterFails(item)
            }
        }
        // ---- videos (engine step 3, 2026-12-10) ----
        override fun m3Video(w: Int, h: Int, pixelRatio: Float) {
            if (!m3Active) return
            videoPar = pixelRatio
            rawVideoW = w; rawVideoH = h
            attachedLayout?.setVideoSize(w, h, pixelRatio)
            refreshTracks()
        }
        override fun m3FirstFrame() { if (m3Active) refreshSurface() }
        override fun m3Tracks() { if (m3Active) refreshTracks() }
        override fun m3Cues(text: String) {
            if (!m3Active) return
            embeddedCue = text
            // Lines seen so far of a subtitle inside the video, for "Which line did you hear?" (request 318).
            val t = eTime
            synchronized(embeddedSeen) {
                // The line before ends now (request 332: kept with its end, so a delay of any length shows it whole).
                embeddedSeen.lastOrNull()?.let { l -> if (l.end == Long.MAX_VALUE) embeddedSeen[embeddedSeen.lastIndex] = Subs007.Cue(l.start, t, l.text) }
                if (text.isNotEmpty()) { embeddedSeen += Subs007.Cue(t, Long.MAX_VALUE, text); if (embeddedSeen.size > 3000) embeddedSeen.removeAt(0) }
            }
            // A subtitle inside the video, shown later by the subtitle delay from the lines kept (the 100 ms tick); it can't
            // come earlier — for that its lines are read from the file (readEmbeddedSubs).
            showSubs()
        }
    }

    /** Phone files already looked for again under a new address (once each per app run). */
    private val relinkTried = HashSet<String>()

    /** A file's new address everywhere the app keeps it: the queue (and its kept order) and every saved playlist. */
    internal fun replaceUri(old: String, nu: String) {
        val s = _state.value
        fun fix(p: PlayItem) = if (p.uri == old) p.copy(uri = nu) else p
        _state.value = s.copy(item = s.item?.let(::fix), queue = s.queue.map(::fix))
        orderedQueue = orderedQueue?.map(::fix)
        if (fullList.any { it.uri == old }) fullList = fullList.map(::fix)
        store.update { st -> st.copy(playlists = st.playlists.map { pl ->
            if (pl.items.none { it.uri == old }) pl else pl.copy(items = pl.items.map { e -> if (e.uri == old) e.copy(uri = nu) else e }) }) }
    }

    fun applySoundChain() {
        app.prj007.ui.VisSync.apply(currentOutputName)
        val st = store.current
        val dev = currentOutputName
        val rg = (if (appDsp() && _state.value.item?.isMusic == true) rgDb else 0f) +
            // Radio: the no-ReplayGain correction (libVLC's own output applies it itself, as its ReplayGain default).
            (if (appDsp() && _state.value.item?.isRadio == true) _state.value.noRgShownDb else 0f) +
            (if (st.settings.toneSliders && _state.value.item?.let { it.isRadio || it.isMusic } == true) _state.value.radioPreDb else 0f)
        val devLoudUp = if (appDsp() && _state.value.item != null) deviceLoudComp() else 0f
        var total = (st.settings.preampDb + devPre(dev) + rg + devLoudUp).coerceIn(-36f, 12f)
        // Clip protection over the whole gain (ReplayGain + pre-amps), not ReplayGain alone: the song's loudest peak
        // never goes over full scale, so the limiter has nothing to do and the sound stays untouched.
        if (appDsp() && st.settings.rgClipProtect && rgPeak > 0f && _state.value.item?.isMusic == true)
            total = minOf(total, -20f * log10(rgPeak))
        lastTotalDb = total
        songHeadroom(total)
        // The output device's calibrated equaliser (request 262): every engine007 player follows it at once.
        UserEqTarget.set(if (st.settings.eqOn) st.eqSets[dev]?.activeProfile?.eq else null)      // Equaliser switch (317)
        // Spatializer (349): its own switch and strength per output device, whatever the other device corrections do.
        SpatialTarget.target = (st.deviceSpatial[dev] ?: 0).let { if (it > 0) it / 100f else 0f }
        SpatialTarget.compact = dev in st.deviceSpatialCompact
        SpatialTarget.corr = (st.deviceSpatialCorr[dev] ?: 0).coerceIn(0, 100) / 100f
        val bal = (if (devOn(dev)) st.deviceBalance[dev] ?: 0 else 0).coerceIn(-100, 100)
        fun att(f: Float): Float = if (f <= 0.001f) -60f else (20f * log10(f)).coerceAtLeast(-60f)
        val left = total + if (bal > 0) att(1f - bal / 100f) else 0f
        val right = total + if (bal < 0) att(1f + bal / 100f) else 0f
        if (m3Made) {
            fun lin(db: Float) = if (db <= -60f) 0f else 10f.pow(db / 20f)
            // engine007's own processing: level, balance, loudness bands and treble in one update.
            m3.dsp.set(lin(left), lin(right), total > 0f, currentToneGains())
        }
    }

    /**
     * The app's own output: 10 band gains for loudness, plus an 11th value — the treble shelf in dB (2026-11-21 21:45:
     * a high shelf from ~2 kHz rising to 12 kHz and above, ±10 dB at the ends of the slider; the old treble on the top
     * bands only acted above 8–12 kHz and was hardly heard).
     */
    private fun currentToneGains(): FloatArray {
        val s = _state.value
        val on = store.current.settings.toneSliders
        // The output device's own Loudness (11:43): added hidden to the song's / station's Loudness, and the sum follows the
        // volume rule (Auto loudness). The player's label shows only what its own slider gives at this volume.
        val shown = if (on) autoLoudness(s.loudDb) else 0f
        if (shown != s.loudEffDb) _state.value = _state.value.copy(loudEffDb = shown)
        // Independent of the slider (11:45): the device's part is added in full — the sum may go past the slider's 15.
        val l = autoLoudness(((if (on) s.loudDb else 0f) + deviceLoudNow()).coerceIn(0f, 30f)); val t = if (on) s.trebleDb else 0f
        val bands = if (l == 0f) FloatArray(10) else toneGains(l, 0f)
        val set = store.current.settings
        m3Each { e -> e.dsp.treble(set.trebleType == "peak", set.trebleHz.toFloat(), if (set.trebleType == "peak") set.trebleQ else set.trebleSlope) }
        // The output device's own Treble (Settings → Audio → Per output device, 11:38): added to the song's / station's
        // Treble in the sound only — the players' Treble slider keeps showing the item's own value. Applied to every
        // item played on that device (songs, radio, videos); the sum stays within the slider's ±5.
        val dev = devTreble()
        // Independent of the slider (11:45): the device's part is added in full — the sum may go past the slider's ±5.
        // Treble band switched off (request 317): no treble at all.
        val total = if (set.trebleOn) (t + dev).coerceIn(-10f, 10f) else 0f
        return bands + floatArrayOf(total * set.trebleMaxDb / 5f * trebleFlatten())
    }

    /**
     * What the output device's own settings give the sound now (request 273, 2026-12-12 23:22 — "check preamp sliders and
     * treble / loudness for devices section"): shown under the device playing, so a slider that can't act now says why.
     */
    fun deviceSoundNow(): String {
        val s = _state.value; val st = store.current; val set = st.settings
        if (s.item == null) return "Nothing playing: the values act from the next song, station or video."
        val own = if (set.toneSliders && (s.item.isMusic || s.item.isRadio)) s.loudDb else 0f
        val d = deviceLoudNow()
        val sum = (own + d).coerceIn(0f, 30f)
        val heard = autoLoudness(sum)
        fun f(v: Float) = String.format(java.util.Locale.US, "%+.1f", v).replace("-", "−")
        val loud = when {
            d == 0f -> "Loudness: this device adds none"
            d < 0f && own == 0f -> "Loudness ${f(d)}: no effect now — a minus value only lowers a song's own Loudness (this item has none)"
            heard != sum -> "Loudness heard ${f(heard)} (item ${f(own)} + device ${f(d)}, lowered by Auto loudness at this volume)"
            else -> "Loudness heard ${f(heard)} (item ${f(own)} + device ${f(d)})"
        }
        val trDev = devTreble()
        val flat = trebleFlatten()
        val tr = when {
            trDev == 0f -> "Treble: this device adds none"
            flat < 0.999f -> "Treble ${f(trDev)}: ${Math.round(flat * 100)} % of it heard at this volume (Treble band → Flatten at)"
            else -> "Treble ${f(trDev)} added in full"
        }
        val pre = devPre()
        val capped = lastTotalDb >= 11.99f || (set.rgClipProtect && rgPeak > 0f && s.item.isMusic && kotlin.math.abs(lastTotalDb + 20f * log10(rgPeak)) < 0.05f)
        val p = "Preamp ${f(pre)} dB — whole level now ${f(lastTotalDb)} dB" + (if (capped) " (at its ceiling: " +
            (if (lastTotalDb >= 11.99f) "+12 dB at most" else "ReplayGain clipping protection keeps this song's peak under full scale") + " — raising it more changes nothing)" else "")
        return (if (!devOn()) "This device's corrections are switched off\n" else "") + (if (!set.trebleOn) "Treble band switched off\n" else "") + "$p\n$loud\n$tr"
    }

    /** The Treble correction in dB the sound gets now (slider + output device, at the volume now): for the settings graph. */
    fun trebleNowDb(): Float {
        val s = _state.value; val set = store.current.settings
        val t = if (set.toneSliders) s.trebleDb else 0f
        if (!set.trebleOn) return 0f
        val dev = devTreble()
        return (t + dev).coerceIn(-10f, 10f) * set.trebleMaxDb / 5f * trebleFlatten()
    }

    // ---------- clipping log (2026-11-28 11:48) ----------
    /** The item the clipping counts belong to, the engine's over count when it started, and what was found. */
    private var clipItem: PlayItem? = null
    private var clipBase = -1L
    private var clipFrames = 0L
    private var clipPeak = 0f
    private var clipLogged = false
    private var clipCheckAt = 0L

    /** Songs / stations already logged for clipping while the app runs: one message each (11:49). */
    private val clipDone = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Every second while playing: did the sound go over full scale before the limiter? One message per song / station. */
    private fun clipTick(now: Long) {
        if (now - clipCheckAt < 1_000L) return
        clipCheckAt = now
        val item = _state.value.item ?: return
        // The over count of whichever does the sound: engine007's own processing, or the app's native output.
        if (!m3Active) return
        val (overF, overP) = m3.dsp.overFrames to m3.dsp.overPeak
        if (clipItem !== item) { clipItem = item; clipBase = overF; clipFrames = 0L; clipPeak = 0f; clipLogged = false; return }
        if (clipBase < 0L || overF < clipBase) { clipBase = overF; return }        // the engine's counts restarted
        val n = overF - clipBase
        if (overP > clipPeak) clipPeak = overP
        if (n > clipFrames) {
            clipFrames = n
            // Logged a moment after the first over (2 s more of counting, so the line says how much), once per song / station.
            if (!clipLogged && clipDone.add(item.uri.substringBefore('?') + "#" + item.startMs)) {
                clipLogged = true
                main.postDelayed({ if (clipItem === item) logClip(item, "Clipping: the sound went over full scale (the limiter caught it)") }, 2_000)
            }
        }
    }

    private fun logClip(item: PlayItem, what: String) {
        val s = _state.value
        val st = store.current
        val set = st.settings
        val dev = currentOutputName
        fun db(v: Float) = (if (v > 0f) "+" else if (v < 0f) "−" else "") + "%.1f".format(java.util.Locale.US, kotlin.math.abs(v)) + " dB"
        val rate = (if (m3Made) m3.dsp.rate.toLong() else 0L).coerceAtLeast(1L)
        val peakDb = if (clipPeak > 0f) 20f * log10(clipPeak) else 0f
        val kind = when { item.isRadio -> "station"; item.isMusic -> "song"; else -> "video" }
        val msg = "$what — $kind \"${item.title}\"" + (if (item.artist.isNotEmpty()) " · ${item.artist}" else "") +
            " at ${s.time / 60_000}:${"%02d".format((s.time / 1000) % 60)}: over full scale ${"%.3f".format(java.util.Locale.US, clipFrames.toFloat() / rate)} s, highest ${db(peakDb)} over (once per ${if (item.isRadio) "station" else "song"} while the app runs)"
        val ownPre = s.radioPreDb; val nr = s.noRgShownDb
        val detail = buildString {
            append("Item: ${item.uri.substringBefore('?')}\n")
            append("Player (front): Loudness ${"%.1f".format(java.util.Locale.US, s.loudDb)}")
            if (s.loudEffDb != s.loudDb) append(" (auto ${"%.1f".format(java.util.Locale.US, s.loudEffDb)})")
            append(", Treble ${"%.1f".format(java.util.Locale.US, s.trebleDb)}, Preamp ${db(ownPre)}")
            if (nr != 0f) append(" (shown with no-RG ${db(nr)})")
            append(", RGain ${if (set.rgMode == "off") "off" else set.rgMode}${if (s.rgInfo.isNotEmpty()) " — ${s.rgInfo}" else ""}\n")
            append("Settings (global): Preamp ${db(set.preampDb)}, ReplayGain pre-amp ${db(set.rgPreampDb)}, Prevent clipping ${if (set.rgClipProtect) "on" else "off"}, ")
            append("Songs without ReplayGain ${db(set.noRgDb)}, Auto loudness ${if (set.autoLoud) "on" else "off"}, Tone sliders ${if (set.toneSliders) "on" else "off"}, ")
            append("Treble band ${set.trebleType} ${set.trebleHz} Hz ±${"%.0f".format(java.util.Locale.US, set.trebleMaxDb)} dB, flatten ${set.trebleFlatPct} %\n")
            append("Output \"$dev\": Preamp ${db(st.devicePreamp[dev] ?: 0f)}, Loudness ${"%+.1f".format(java.util.Locale.US, st.deviceLoud[dev] ?: 0f)}, ")
            append("Treble ${"%+.1f".format(java.util.Locale.US, st.deviceTreble[dev] ?: 0f)}, Loudness flat from ${st.deviceLoudFrom[dev] ?: 50} %, Balance ${st.deviceBalance[dev] ?: 0}\n")
            append("Spatializer \"$dev\": ${(st.deviceSpatial[dev] ?: 0).let { if (it > 0) "on, $it %, " + (if (dev in st.deviceSpatialCompact) "Compact speaker" else "Wide") else "off" }}\n")
            append("Equaliser \"$dev\": ${st.eqSets[dev]?.activeProfile?.let { p -> "${p.name}, ${p.eq.bands} bands, preamp ${db(p.eq.preampDb)}, headroom ${db(UserEqTarget.headroomDb)}" } ?: "off"}\n")
            append("Total gain now ${db(lastTotalDb)}, phone volume ${try { am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) * 100 / am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1) } catch (_: Exception) { -1 }} %")
        }
        ServerLog.log("sound-engine", "clip", "engine007", "", false, msg, detail)
    }
    @Volatile internal var lastTotalDb = 0f

    /** The song the equaliser's headroom was decided for, and whether its peak was known then (request 315). */
    private var headFor = ""
    private var headKnown = false
    /**
     * Headroom for boosts after the song's own peak (2026-12-14 17:39, request 315): decided when the song starts (its
     * ReplayGain peak + the level it starts at) and kept for the whole song — the level doesn't move while it plays.
     * The only late decision: the tags read a moment after the start. A peak measured by a scan while it plays is
     * written into the file and used from its next play. Radio and songs without a known peak: the full headroom.
     */
    private fun songHeadroom(total: Float) {
        val item = _state.value.item
        if (item == null || !item.isMusic || !appDsp()) { headFor = ""; headPeak(null); return }
        val pk = rgPeak
        val fromScan = scannedRg?.first == item.uri
        if (headFor == item.uri && (headKnown || pk <= 0f || fromScan)) return
        headFor = item.uri
        headKnown = pk > 0f
        headPeak(if (pk > 0f) 20f * log10(pk) + total else null)
    }

    /**
     * The equaliser's song headroom (315) is one for every engine007 player: during a crossfade the new song's took over
     * the song still fading out too — a hot song after a quiet master made the one leaving jump up by the difference
     * (2026-12-18 18:07, request 360: "the general volume jumped few dB"). The song fading out now keeps its own level:
     * its gain is moved back by the change.
     */
    private fun headPeak(db: Float?) {
        val before = UserEqTarget.headroomDb
        UserEqTarget.songPeak(db)
        val diff = UserEqTarget.headroomDb - before
        val a = fadeOut
        if (a != null && kotlin.math.abs(diff) > 0.01f) {
            a.dsp.copyTo(a.dsp, -diff)
            try { app.prj007.data.ServerLog.log("sound-engine", "level", "", "", true,
                "Crossfade: song headroom ${"%.1f".format(java.util.Locale.US, before)} → ${"%.1f".format(java.util.Locale.US, UserEqTarget.headroomDb)} dB with the new song — the song fading out kept at its level (${"%+.1f".format(java.util.Locale.US, -diff)} dB)") } catch (_: Exception) {}
        }
    }

    private fun deviceLoudNow(): Float = if (devOn()) store.current.deviceLoud[currentOutputName] ?: 0f else 0f
    /** The output device's own corrections are on (request 317: the "Per output device" switch and the device's own). */
    internal fun devOn(dev: String = currentOutputName): Boolean = store.current.settings.let { it.devCorrOn && dev !in it.devCorrOff }
    internal fun devPre(dev: String = currentOutputName): Float = if (devOn(dev)) store.current.devicePreamp[dev] ?: 0f else 0f
    private fun devTreble(): Float = if (devOn()) store.current.deviceTreble[currentOutputName] ?: 0f else 0f
    /**
     * Level lost to the device's hidden Loudness (dB ≥ 0 when it adds, < 0 when it takes away), made up hidden like the
     * players' Preamp follows their own Loudness — so a device's Loudness changes the tone, not the overall level.
     */
    internal fun deviceLoudComp(): Float {
        val d = deviceLoudNow(); if (d == 0f) return 0f
        val own = if (store.current.settings.toneSliders) _state.value.loudDb else 0f
        return toneLevelDrop((own + d).coerceIn(0f, 30f), 0f) - toneLevelDrop(own, 0f)
    }

    /** Band gains (10 bands, all ≤ 0 dB) for loudness [l] and treble [t]. */
    private fun toneGains(l: Float, t: Float): FloatArray {
            // ISO 226:2003 equal-loudness compensation, as cuts — 30 % deeper than the plain curve (same shape).
            val loud = Iso226.cuts(l).let { c -> FloatArray(c.size) { c[it] * TONE_DEPTH } }
            // Treble acts from 8 kHz up: an S-curve on a log-frequency scale from 0 at 8 kHz to full at 16 kHz
            // (bands below 8 kHz take the 8 kHz value). The curve's shape follows the setting, not just its depth:
            // small settings give a gentle, nearly straight slope; larger ones a deeper, steeper S that keeps the
            // correction near the top. S(x) = xᵃ / (xᵃ + (1−x)ᵃ), a from 1.2 (near 0) to 3 (±5 dB, the maximum).
            val steep = 1.2 + 1.8 * (kotlin.math.abs(t) / 5.0).coerceIn(0.0, 1.0)
            val highShape = FloatArray(10) { b ->
                val x = (kotlin.math.ln(Iso226.bands[b] / 8000.0) / kotlin.math.ln(2.0)).coerceIn(0.0, 1.0)
                val xa = x.pow(steep); val ya = (1 - x).pow(steep)
                (if (xa + ya == 0.0) 0.0 else xa / (xa + ya)).toFloat()
            }
            return FloatArray(10) { b ->
                val trebleCut = (if (t >= 0f) -t * (1f - highShape[b]) else t * highShape[b]) * TONE_DEPTH
                (loud[b] + trebleCut).coerceIn(-26f, 0f)
            }
    }

    /**
     * How much the overall level drops with these loudness / treble settings (dB, ≥ 0): the band gains weighted by
     * a typical music spectrum (about equal energy per octave, less at the very top).
     */
    private fun toneLevelDrop(l: Float, t0: Float): Float {
        // App output: treble is a shelf on the highs (mids untouched), so only loudness lowers the level.
        val t = if (appDsp()) 0f else t0
        if (l == 0f && t == 0f) return 0f
        val w = floatArrayOf(1f, 1f, 1f, 1f, 1f, 1f, 0.7f, 0.4f, 0.2f, 0.1f)
        val g = toneGains(l, t)
        var p = 0.0; var sw = 0.0
        for (b in 0 until 10) { p += w[b] * 10.0.pow(g[b] / 10.0); sw += w[b] }
        return (-10 * log10(p / sw)).toFloat().coerceAtLeast(0f)
    }

    /**
     * Auto loudness: the phone's media volume decides how much of the Loudness setting is used — all of it up to the
     * output device's start % (Sound settings), then less with every volume step above, down to none at full volume.
     */
    private fun autoLoudness(l: Float): Float {
        val st = store.current
        if (!st.settings.autoLoud || l == 0f) return l
        val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val vol = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        val pct = vol * 100f / max
        val from = (st.deviceLoudFrom[currentOutputName] ?: 50).coerceIn(0, 99).toFloat()
        if (pct <= from) return l
        // Smooth fade (cosine): the curve flattens gently as the volume goes up, none left at full volume.
        val x = ((pct - from) / (100f - from)).coerceIn(0f, 1f)
        val k = (0.5f + 0.5f * kotlin.math.cos(Math.PI.toFloat() * x)).coerceIn(0f, 1f)
        return Math.round(l * k * 2) / 2f
    }

    /** The volume now, in %: the phone's media volume, times the app's own volume on an output Android isn't routing to. */
    fun volumeNowPct(): Float {
        val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val pct = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) * 100f / max
        // The output router is made after the player at start: not there yet → not overriding (1.70–1.73 start-up crash).
        return if (app.prj007.App.instance.outputOrNull()?.overriding == true) pct * appVolume else pct
    }

    /**
     * Treble flattening (2026-11-21 22:03): the treble correction shrinks in proportion to the volume — all of it at
     * volume 0, none at Settings → Audio → Treble band → "Flatten at" (e.g. 150 %: two thirds left at 50 %, a third at
     * 100 %). 1 = whole correction (flattening off).
     */
    fun trebleFlatten(): Float = try {
        val target = store.current.settings.trebleFlatPct
        if (target <= 0) 1f else (1f - volumeNowPct() / target).coerceIn(0f, 1f)
    } catch (_: Throwable) { 1f }     // never takes the app down: the whole correction then

    /**
     * Sound check (2026-11-28 13:34): every setting of the app's own that changes the sound of the item playing now,
     * with its value and what it does — the level built step by step, the tone, the volumes.
     */
    fun chainReport(): List<Pair<String, String>> {
        val s = _state.value; val st = store.current; val set = st.settings; val dev = currentOutputName
        val item = s.item
        fun db(v: Float) = (if (v > 0f) "+" else if (v < 0f) "−" else "±") + "%.1f".format(java.util.Locale.US, kotlin.math.abs(v)) + " dB"
        fun n(v: Float) = "%.1f".format(java.util.Locale.US, v)
        val r = ArrayList<Pair<String, String>>()
        val music = item?.isMusic == true; val radio = item?.isRadio == true
        val tone = set.toneSliders && (music || radio)
        // Level, step by step (what applySoundChain adds up).
        r += "Preamp – all sound (Settings → Audio)" to db(set.preampDb)
        r += "Preamp – this device (\"$dev\")" to db(st.devicePreamp[dev] ?: 0f)
        if (music) {
            r += "ReplayGain mode" to set.rgMode + " · in use: " + (rgModeFor(s)) + (if (s.rgInfo.isNotEmpty()) " — ${s.rgInfo}" else "")
            r += "ReplayGain level used" to db(rgDb) + (if (s.noRgShownDb != 0f) " (no ReplayGain: \"Songs without ReplayGain\" ${db(set.noRgDb)})" else
                " (track / album value + ReplayGain pre-amp ${db(set.rgPreampDb)})")
            r += "Prevent clipping" to if (!set.rgClipProtect) "off" else if (rgPeak > 0f) "on — the song's peak ${"%.3f".format(java.util.Locale.US, rgPeak)} caps the total at ${db(-20f * log10(rgPeak))}" else "on (no peak value known for this song)"
        }
        if (radio) r += "No-ReplayGain correction (radio)" to (if (set.rgMode == "off") "none (ReplayGain off)" else db(s.noRgShownDb))
        if (tone) r += "Player Preamp (this ${if (radio) "station" else "song"})" to db(s.radioPreDb) + " (follows Loudness / Treble so the level stays)"
        val loudComp = try { deviceLoudComp() } catch (_: Throwable) { 0f }
        if (loudComp != 0f) r += "Level made up for the output's Loudness" to db(loudComp)
        // The equaliser profile's own preamp and headroom come on top (2026-12-13, request 281).
        val eqPre = UserEqTarget.snap.preDb
        val whole = lastTotalDb + eqPre
        r += "Total digital level now" to db(lastTotalDb) + (if (eqPre != 0f) ", then the equaliser profile ${db(eqPre)} before its bands" else "") +
            (if (whole > 0f) " — above 0 dB: the limiter catches the peaks" else "")
        r += "Balance of this output" to (st.deviceBalance[dev] ?: 0).let { if (it == 0) "centre" else if (it < 0) "left $it" else "right $it" }
        r += "Equaliser of this output" to (st.eqSets[dev]?.activeProfile?.let { p ->
            "${p.name} · ${p.eq.bands} bands · preamp ${db(p.eq.preampDb)}" + (if (UserEqTarget.headroomDb < 0f) ", lowered ${db(UserEqTarget.headroomDb)} to prevent clipping" else "") } ?: "off")
        // Tone.
        r += "Tone sliders" to if (set.toneSliders) "on" else "off (the player's Loudness / Treble / Preamp do nothing)"
        val devLoud = st.deviceLoud[dev] ?: 0f; val devTr = st.deviceTreble[dev] ?: 0f
        r += "Loudness" to "player ${n(if (tone) s.loudDb else 0f)} + output ${n(devLoud)}" +
            (if (set.autoLoud) " · Auto loudness on: used now ${n(autoLoudness(((if (tone) s.loudDb else 0f) + devLoud).coerceIn(0f, 30f)))} at ${volumeNowPct().toInt()} % volume (flat from ${st.deviceLoudFrom[dev] ?: 50} %)" else " · Auto loudness off") +
            " — ISO 226 curve as cuts (−26 dB at most per band), ${"%.0f".format((TONE_DEPTH - 1) * 100)} % deeper than the plain curve"
        val trTotal = ((if (tone) s.trebleDb else 0f) + devTr).coerceIn(-10f, 10f)
        val fl = trebleFlatten()
        r += "Treble" to "player ${n(if (tone) s.trebleDb else 0f)} + output ${n(devTr)} = ${n(trTotal)} → ${db(trTotal * set.trebleMaxDb / 5f * fl)} now" +
            (if (set.trebleFlatPct > 0) " (flatten at ${set.trebleFlatPct} %: ${"%.0f".format(fl * 100)} % of it left at this volume)" else "")
        r += "Treble band" to "${set.trebleType} at ${set.trebleHz} Hz, " + (if (set.trebleType == "peak") "Q ${set.trebleQ}" else "slope ${set.trebleSlope}") +
            ", ±${"%.0f".format(set.trebleMaxDb)} dB at ±5" + (if (set.trebleHz < 3000 && set.trebleType == "shelf") " — a shelf this low also moves the upper mids (sound can turn dull / bright)" else "")
        // Volumes and format chosen by the app.
        r += "Phone volume / app volume" to "${volumeNowPct().toInt()} % / ${"%.0f".format(appVolume * 100)} %"
        r += "Sound engine" to if (m3Active) "engine007 (Media3) — " + m3.outInfo() else "engine007 (nothing playing)"
        r += "Network buffer" to "1.5 s to start, up to 50 s ahead (engine007)"
        return r
    }

    /** Phone volume changed (buttons, speaker): Auto loudness follows at once. */
    private val volumeRx = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: android.content.Intent) {
            if (i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) == android.media.AudioManager.STREAM_MUSIC)
                HalfVol.androidChanged(i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1))
            if ((store.current.settings.autoLoud || store.current.settings.trebleFlatPct > 0) && m3Made) main.post { applySoundChain() }
        }
    }

    // ---------- loudness / treble per song ----------
    private var toneDirty = false
    /**
     * Manual Loudness / Treble / Preamp changes become the song's (station's) own profile only after it has played 30 s
     * with them (2026-11-28 11:03): counted in play time since the last change; less than that, nothing is kept for it.
     */
    private var toneHeardMs = 0L
    private var toneTickAt = 0L
    private fun toneChanged() { toneDirty = true; toneHeardMs = 0L; toneTickAt = 0L }
    private fun toneTick(now: Long) {
        if (!toneDirty) return
        if (toneTickAt > 0L) toneHeardMs += (now - toneTickAt).coerceIn(0L, 1_000L)
        toneTickAt = now
        if (toneHeardMs >= 30_000L) saveToneProfile()
    }
    private fun saveToneProfile() {
        val s = _state.value
        val item = s.item ?: return
        toneDirty = false
        if (!(item.isMusic || item.isRadio)) return
        ToneStore.put(item, s.loudDb, s.trebleDb); ToneStore.putPre(item.uri, s.radioPreDb)
        // 310 / 312: a station's or song's preamp is kept for the output device it played on too.
        val dev = outName()
        if (dev.isNotEmpty()) ToneStore.putPreOn(item.uri, dev, s.radioPreDb)
        _state.value = _state.value.copy(toneSaved = true)
        ServerLog.log("player", "tone", "", "", true, "\"${item.title}\": sound profile kept after 30 s of play — Loudness %.1f, Treble %.1f, Preamp %+.1f dB"
            .format(java.util.Locale.US, s.loudDb, s.trebleDb, s.radioPreDb) + (if (dev.isNotEmpty()) " (Preamp also for $dev)" else ""))
    }

    /** Slider moved (live); [done] = finger lifted. Kept as the "last values" too. */
    fun setTone(loud: Float, treble: Float, done: Boolean) {
        val l = loud.coerceIn(0f, 15f); val t = treble.coerceIn(-5f, 5f)
        // The Preamp follows so the overall level (VU meters) stays where it was: up by the drop Loudness / Treble
        // cause, back down when they're reduced or switched off.
        val s0 = _state.value
        val delta = toneLevelDrop(l, t) - toneLevelDrop(s0.loudDb, s0.trebleDb)
        val pre = (s0.radioPreDb + delta).coerceIn(-PRE_MAX, PRE_MAX)
        _state.value = s0.copy(loudDb = l, trebleDb = t, radioPreDb = pre)
        applySoundChain()
        // Kept with the song / station once it has played 30 s with them (songs and radio alike).
        if (done) { toneChanged(); store.update { it.copy(settings = it.settings.copy(toneLoud = l, toneTreble = t)) } }
    }

    /** The song's / station's own preamp: room for the slider's whole ±12 dB on top of any no-ReplayGain correction. */
    private val PRE_MAX = 24f

    /** Preamp slider of the song / station; kept with it when the finger is lifted. */
    fun setRadioPre(db: Float, done: Boolean) {
        val item = _state.value.item ?: return
        // ±24 (2026-12-12, request 268 — "preamp not active on some slider"): the player's Preamp slider shows this
        // value plus the "Songs without ReplayGain" correction (e.g. −7 dB) within −12 … +12; this value alone was held
        // to ±12, so with −7 dB the slider's top 7 dB did nothing (12 − 7 = +5 was the most it could reach).
        val v = db.coerceIn(-PRE_MAX, PRE_MAX)
        _state.value = _state.value.copy(radioPreDb = v)
        applySoundChain()
        if (done) {
            toneChanged()
            store.update { it.copy(settings = if (item.isRadio) it.settings.copy(radioPreLast = v) else it.settings.copy(songPreLast = v)) }
        }
    }

    /** Reset button (long press): Loudness, Treble and Preamp back to 0; the item's own sound profile removed. */
    fun resetTone() {
        val item = _state.value.item ?: return
        toneDirty = false
        _state.value = _state.value.copy(loudDb = 0f, trebleDb = 0f, radioPreDb = 0f, toneSaved = false)
        applySoundChain()
        ToneStore.remove(item)
        store.update { it.copy(settings = it.settings.copy(toneLoud = 0f, toneTreble = 0f).let { st ->
            if (item.isRadio) st.copy(radioPreLast = 0f) else st.copy(songPreLast = 0f) }) }
        ServerLog.log("player", "tone", "", "", true, "\"${item.title}\": Loudness, Treble and Preamp reset to 0 — its sound profile removed")
    }

    /** Back to this song's own saved values (if it has some). */
    fun recallTone() {
        val item = _state.value.item ?: return
        val v = ToneStore.get(item)?.let { it.first to it.second.coerceIn(-5f, 5f) } ?: return
        toneDirty = false
        // The song's own preamp comes back with its loudness / treble (it was set together with them).
        _state.value = _state.value.copy(loudDb = v.first, trebleDb = v.second, radioPreDb = ToneStore.getPre(item.uri) ?: _state.value.radioPreDb)
        applySoundChain()
        store.update { it.copy(settings = it.settings.copy(toneLoud = v.first, toneTreble = v.second)) }
    }

    private fun outName(): String = try { app.prj007.App.instance.output.active?.name ?: "" } catch (_: Exception) { "" }

    /**
     * The output device changed while a station plays (310): its preamp kept for that device comes in; none kept → 0 dB
     * (2026-12-14 17:10, request 311). A change by hand still waiting for its 30 s belonged to the old output: dropped.
     */
    fun preForOutput(device: String) {
        val s = _state.value
        val item = s.item ?: return
        if (!(item.isRadio || item.isMusic) || device.isBlank()) return   // songs too (312)
        toneDirty = false
        val kept = ToneStore.getPreOn(item.uri, device)
        val v = kept ?: 0f
        if (kotlin.math.abs(v - s.radioPreDb) < 0.05f) return
        _state.value = s.copy(radioPreDb = v)
        applySoundChain()
        ServerLog.log("player", "tone", "", "", true, "\"${item.title}\" on $device: " +
            (if (kept != null) "its Preamp for that output (%+.1f dB)".format(java.util.Locale.US, v) else "no Preamp kept for that output — 0 dB"))
    }

    /** The preamp's ↺ (2026-11-30 20:37): this song's / station's own preamp back, loudness and treble left as they are. */
    fun recallPre() {
        val item = _state.value.item ?: return
        val pre = ToneStore.getPreOn(item.uri, outName()) ?: ToneStore.getPre(item.uri) ?: return
        _state.value = _state.value.copy(radioPreDb = pre)
        applySoundChain()
    }

    /** Leaving a song: values changed during it are saved with it. */
    private fun toneLeaving() {
        val s = _state.value
        val item = s.item ?: return
        // Radio: every station played keeps its settings (loudness, treble, pre-amp), changed or not.
        // (A station reset to 0 with the reset button keeps no profile: nothing is written back for it.)
        // Songs and radio alike (2026-11-28 11:03): changes made by hand are kept only if the item played 30 s with them
        // (saved then, see [toneTick]); left sooner, nothing is written. A reset item keeps no profile until then.
        // 2026-12-14 17:11 (request 313): a song shorter than 30 s can never play 30 s with a change — what it has when it's
        // left (its end, or a skip) is kept.
        val len = (if (item.endMs > 0) item.endMs - maxOf(item.startMs, 0L) else s.length.takeIf { it > 0 } ?: item.durationMs)
        if (toneDirty && item.isMusic && len in 1 until 30_000L) { saveToneProfile(); return }
        if (toneDirty) ServerLog.log("player", "tone", "", "", true, "\"${item.title}\": sound changes not kept (played under 30 s with them)")
        toneDirty = false
    }

    /** A song starts: its own saved values at once, else the last values used. */
    private fun toneFor(item: PlayItem): Triple<Float, Float, Boolean> {
        val v = ToneStore.get(item)?.let { it.first to it.second.coerceIn(-5f, 5f) }
        val set = store.current.settings
        return if (v != null) Triple(v.first, v.second, true) else Triple(set.toneLoud, set.toneTreble, false)
    }

    /** A pop-up reason when the sound output had to change (kept for the pop-up; engine007 has no other output). */
    val fallbackNotice = kotlinx.coroutines.flow.MutableStateFlow("")

    // ---------- picture colour ----------

    /** True when the playing item was opened with the colour filter (live changes possible). */
    private var pictureFilterOn = false

    private fun pictureNeutral(h: Float, s: Float) = kotlin.math.abs(h) < 0.05f && kotlin.math.abs(s - 1f) < 0.01f

    /**
     * "Bright areas" (0…1) → contrast, brightness, gamma for libVLC's adjust filter: whites are pulled down
     * (lower contrast and brightness) so burnt-out areas glare less and show what detail they still have,
     * while gamma lifts the darker parts back so the rest of the picture keeps its look.
     */
    private fun highlightTone(k: Float): Triple<Float, Float, Float> {
        val x = k.coerceIn(0f, 1f)
        return Triple(1f - 0.30f * x, 1f - 0.12f * x, 1f + 0.30f * x)
    }

    /** Bright-areas setting from the player (live while dragging when possible; saved on release). */
    fun setHighlights(k: Float, commit: Boolean) {
        if (commit) { store.update { it.copy(settings = it.settings.copy(pictureHighlights = k.coerceIn(0f, 1f))) }; savePictureForFile() }
        val st = store.current.settings
        applyPicture(st.pictureHue, st.pictureSat, k, commit)
    }

    private fun applyPicture(hue: Float, sat: Float, hl: Float, commit: Boolean) {
        val s = _state.value
        val item = s.item ?: return
        if (item.isMusic || item.isRadio) return
        val (c, b, g) = highlightTone(hl)
        // While dragging: live preview when possible.
        // engine007: the colour is a matrix on the video view, applied live while dragging and on release.
        val on = !pictureNeutral(hue, sat) || hl > 0.01f
        pictureFilterOn = on
        attachedLayout?.let { v ->
            if (on && !v.textureMode) { v.useTexture(true); m3.setVideoOut(v.active) }
            v.setColour(on, hue, sat, c, b, g)
        }
    }

    /**
     * Hue/saturation from the player. While dragging ([commit] false) changes are applied live when possible;
     * on release they are saved. The first change on a video reopens it at the same spot (a second at most),
     * because hardware decoding must switch to a mode the colour filter can work on.
     */
    fun setPicture(hue: Float, sat: Float, commit: Boolean) {
        if (commit) { store.update { it.copy(settings = it.settings.copy(pictureHue = hue, pictureSat = sat)) }; savePictureForFile() }
        applyPicture(hue, sat, store.current.settings.pictureHighlights, commit)
    }

    /** A picture (from the song's file) marked wrong for its album. */
    private fun artBanned(item: PlayItem, path: String) = path.isNotEmpty() && try { app.prj007.sources.media.CoverArt.bannedFile(item, path) } catch (_: Exception) { false }

    /**
     * "Wrong picture" on the playing song: that picture is never used for its album again; another is looked for
     * (album, else the artist's photo). [clear]: pictures marked wrong for the album allowed again.
     */
    fun replacePicture(item: PlayItem, clear: Boolean = false, onDone: (String) -> Unit) {
        val ca = app.prj007.sources.media.CoverArt
        bg.launch {
            val note = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (clear) ca.clearBans(context, item, item.artist, item.album)
                else if (!ca.banShown(context, item, item.artist, item.album, _state.value.artworkUrl)) return@withContext "No picture to mark"
                val r = try { ca.forPlayer(context, item, item.artist, item.album, true, force = true) } catch (_: Exception) { null }
                val s = _state.value
                if (s.item === item) _state.value = s.copy(artworkUrl = if (r?.bitmap != null) "mem:" + item.uri + "#v" + System.currentTimeMillis() else "")
                when {
                    r?.bitmap != null -> if (clear) "Pictures allowed again" else "Another picture found"
                    clear -> "Pictures allowed again — none found now"
                    else -> r?.note?.ifEmpty { null } ?: "No other picture found for this album or artist"
                }
            }
            onDone(note)
        }
    }

    /** Album picture found online for a song with none in its files: also shown in the notification and on the lock screen. */
    fun useDownloadedArtwork(item: PlayItem, path: String) {
        val s = _state.value
        if (s.item === item && s.artworkUrl != path) _state.value = s.copy(artworkUrl = path)
    }

    /**
     * The phone's sound output changed (Android's output switcher, Bluetooth connected, headphones…).
     * Switching back from the speaker to Bluetooth didn't move the sound: the open stream stayed where it was.
     */
    fun outputChanged() {
        // engine007's output follows the device Android uses (or the one picked in the app) by itself.
        applySoundChain()
    }

    /**
     * Player's RG button: ReplayGain on (the mode chosen in Settings) / off. Applied at once: the song is reloaded
     * and goes on from where it is now (paused stays paused).
     */
    /**
     * The RGain button (2026-11-30 15:33): three states in turn — Track → Album → Off → Track. On Album, a song without an
     * album value (only a track value) says so in a short pop-up and the button goes straight on to Off.
     */
    fun cycleReplayGain(albumMissing: (PlayItem) -> Boolean) {
        val cur = when (store.current.settings.rgMode) { "off" -> "off"; "album" -> "album"; else -> "track" }
        var next = when (cur) { "track" -> "album"; "album" -> "off"; else -> "track" }
        val item = _state.value.item
        if (next == "album" && item != null && item.isMusic && albumMissing(item)) {
            app.prj007.ui.ShortNote.hint("No album ReplayGain value for this song — only its track value exists. RGain: Off")
            next = "off"
        }
        store.update { it.copy(settings = it.settings.copy(rgMode = next, rgLastMode = if (next == "off") cur else it.settings.rgLastMode,
            rgChoices = emptyMap())) }
        val s = _state.value
        if (s.item == null) return
        if (s.item.isRadio) { noRgChanged(); return }
        if (m3Active) {
            loadReplayGain(s.item, s)
            if (next == "off") { _state.value = _state.value.copy(rgInfo = ""); applySoundChain() }
            return
        }
        val pos = eTime
        val playing = eIsPlaying
        startItem(s.index, pos.coerceAtLeast(0))
        if (!playing) main.postDelayed({ pause() }, 400)
    }

    fun toggleReplayGain() {
        val st = store.current.settings
        val on = st.rgMode != "off"
        store.update { it.copy(settings = if (on) it.settings.copy(rgMode = "off", rgLastMode = st.rgMode) else it.settings.copy(rgMode = st.rgLastMode)) }
        val s = _state.value
        if (s.item == null) return
        if (s.item.isRadio) { noRgChanged(); return }
        // engine007: on / off applied at once on the playing song, no reload.
        if (m3Active) {
            loadReplayGain(s.item, s)
            if (store.current.settings.rgMode == "off") { _state.value = _state.value.copy(rgInfo = ""); applySoundChain() }
            return
        }
        val pos = eTime
        val playing = eIsPlaying
        startItem(s.index, pos.coerceAtLeast(0))
        if (!playing) main.postDelayed({ pause() }, 400)
    }

    // ---------- the queue kept on disk as it changes (2026-11-28 01:23) ----------
    // It was written only on Exit, so after the phone restarted (no Exit) the last lists weren't there to load. Now every
    // change of the queue, the item playing or the list played from is written (2 s after it settles), and the position
    // every 20 s while playing — the app opens with the last songs, video and radio lists after a reboot too.
    private val queueSaver = bg.launch {
        var lastSig = ""
        var lastAt = 0L
        _state.collect { st ->
            if (st.queue.isEmpty()) return@collect
            val sig = "${st.queue.size}|${st.index}|${st.item?.uri}|${st.origin.kind}|${st.origin.title}|${st.queue.firstOrNull()?.uri}|${st.queue.lastOrNull()?.uri}"
            val now = System.currentTimeMillis()
            if (sig != lastSig || (st.isPlaying && now - lastAt > 20_000)) {
                lastSig = sig; lastAt = now
                kotlinx.coroutines.delay(2_000)
                // Off the screen's thread (22:51): a long queue took ~0.5 s to write, freezing the player every 20 s.
                val snap = _state.value; val ord = orderedQueue
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { try { QueueKeeper.save(snap, ord) } catch (_: Exception) {} }
            }
        }
    }

    // ---------- radio: no sound for 20 s → next station (2026-11-22 19:22; 20 s and no level check since 2026-11-28) ----------

    /** When the station playing last had sound (or the end of its 10 s to connect). */
    @Volatile internal var radioSoundAt = 0L
    internal var radioHeard = -1L
    internal var radioTime = -1L
    internal var radioStream = -1L

    /** Last reconnect of a stalled station. */
    @Volatile internal var radioRetryAt = 0L
    /** Stations skipped one after another for having no sound (all of them silent → stop). */
    internal var radioSkips = 0
    private val radioWatch: Runnable = object : Runnable {
        override fun run() {
            try { checkRadioSound() } catch (_: Exception) {}
            try { parkRadio() } catch (_: Exception) {}
            main.postDelayed(this, Idle.period(main, this, 1000))
        }
    }
    private val radioWatchStart = main.postDelayed(radioWatch, 1000)

    // ---------- start volume after inactivity (2026-11-22 18:37) ----------

    /**
     * Since when nothing plays (0 = something is playing). Starts at the app's start (the start volume, or the volume kept
     * after Exit / a Bluetooth hiccup, has just been set then).
     */
    @Volatile internal var idleSince = System.currentTimeMillis()
    private val idleWatch = bg.launch {
        _state.collect { st -> val p = st.isPlaying; if ((idleSince == 0L) == p) return@collect; idleSince = if (p) 0L else System.currentTimeMillis() }
    }

    /**
     * Back from the video player to songs or radio (2026-11-29 19:40): the volume goes back to the app's start volume
     * (Settings → Audio → Start volume) on the output in use — a film is often watched louder. Not while an alarm rings.
     */
    internal var lastKindStarted = ""

    // ---------- volume on a device the app picked itself ----------

    /** App volume 0…2 (1 = as the device is set), used only while [OutputRouter.overriding]. */
    var appVolume = 1f
        internal set

    // ---------- sleep fade ----------

    /** Sleep: before playback stops the volume goes down by itself in 40 steps — over the last 7 minutes when the
     *  sleep time is 30 minutes or more, otherwise over the last 2 minutes (one step every 10.5 s / 3 s). */
    internal var fadeK = 1f
    private var fadeLocked = false
    /** Length of the sleep fade: 7 minutes for a sleep time of 30 minutes or more, otherwise 2 minutes (40 steps either way). */
    private var fadeWindowMs = 120_000L
    @Volatile internal var sleepClosing = false

    private val fadeTicker = object : Runnable {
        override fun run() {
            val s = _state.value
            val left = if (s.item != null && s.isPlaying) msToSleep(s) else -1
            // 40 steps over the last 120 s (one every 3 s). Once the fade has begun it only goes down — the song
            // ending, the pause before closing or the close itself can never bring the volume back up (that
            // was the loud burst at the end). It's released only when sleep is turned off or the app starts again.
            val sleepSet = s.sleepUntil > 0 || s.sleepSongs > 0 || s.sleepEndOfTrack
            if (!sleepSet && !sleepClosing) fadeLocked = false
            val k = when {
                sleepClosing -> 0f
                left in 0..fadeWindowMs -> { val step = fadeWindowMs / 40; ((left + step - 1) / step).toInt().coerceIn(0, 40) / 40f }
                fadeLocked -> fadeK
                else -> 1f
            }
            if (k < 1f) fadeLocked = true
            applyFade(if (fadeLocked) minOf(k, fadeK) else k)
            main.postDelayed(this, Idle.period(main, this, 500))
        }
    }

    init { main.postDelayed(fadeTicker, 1_000) }

    /**
     * Reloads the playing video with the current video settings and goes on from the same spot (paused stays paused).
     * Used whenever a video setting is changed in the player.
     */
    private var reloadGen = 0
    private var nasSeenAt = 0L

    /**
     * The video reopened at the same spot (decoder chosen in the player). engine007 stops without waiting on a network
     * read (its loading runs on its own thread), so this all happens on the screen's thread. A newer reopen or another
     * item chosen meanwhile → this one is dropped.
     */
    fun reloadVideo() {
        val s = _state.value
        val item = s.item ?: return
        if (item.isMusic || item.isRadio) return
        val pos = eTime; val playing = eIsPlaying
        val gen = ++reloadGen
        stopping = true; endHandled = true              // this stop isn't the end of the video
        try { eStop() } catch (_: Throwable) {}
        main.post {
            if (gen != reloadGen || _state.value.item?.uri != item.uri) { stopping = false; return@post }
            startItem(s.index, pos.coerceAtLeast(0))
            if (!playing) main.postDelayed({ pause() }, 400)
        }
    }

    /**
     * Video picture settings (hue, saturation, bright areas) are kept per file: saved when changed in the player,
     * loaded again when that file is played. Back to default values (all three) = the file's entry is removed.
     */
    private fun savePictureForFile() {
        val item = _state.value.item ?: return
        if (item.isMusic || item.isRadio) return
        val ps = store.current.settings
        val neutral = pictureNeutral(ps.pictureHue, ps.pictureSat) && ps.pictureHighlights <= 0.01f
        store.update { st ->
            val m = st.settings.pictureByFile.toMutableMap()
            if (neutral) m.remove(item.uri) else m[item.uri] = "${ps.pictureHue},${ps.pictureSat},${ps.pictureHighlights}"
            st.copy(settings = st.settings.copy(pictureByFile = m))
        }
    }

    /** The file's own saved picture settings become the current ones (defaults when it has none). */
    private fun loadPictureForFile(item: PlayItem) {
        if (item.isMusic || item.isRadio) return
        val v = store.current.settings.pictureByFile[item.uri]?.split(",")?.mapNotNull { it.toFloatOrNull() }
        val hue = v?.getOrNull(0)?.coerceIn(-20f, 20f) ?: 0f
        val sat = v?.getOrNull(1)?.coerceIn(0f, 3f) ?: 1f
        val hl = v?.getOrNull(2)?.coerceIn(0f, 1f) ?: 0f
        val ps = store.current.settings
        if (ps.pictureHue != hue || ps.pictureSat != sat || ps.pictureHighlights != hl)
            store.update { it.copy(settings = it.settings.copy(pictureHue = hue, pictureSat = sat, pictureHighlights = hl)) }
    }

    /**
     * The sliders always show the playing video's own saved values. Closing the player used to set them back to
     * default while the video went on, so reopening it showed defaults, and the next touch saved defaults over the
     * file's values. Now closing / reopening just reloads that video's saved values.
     */
    fun syncPicture() { _state.value.item?.let { loadPictureForFile(it) } }

    /** Settings → Sound engine (old choice app / libVLC): engine007 is the only engine now; the sound settings again. */

    // ---------- audio focus + "headphones unplugged" ----------

    /** An alarm plays the radio: no network buffer. */
    @Volatile var alarmLive = false
    internal var resumeOnGain = false
    @Volatile internal var ducked = false
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        // Android lowers the sound by itself for notifications unless the app says it handles ducking: it does
        // (and ignores it), so pop-ups and notifications of any app never lower the volume.
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener({ change ->
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> { resumeOnGain = false; pause() }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { if (eIsPlaying) { resumeOnGain = true; ePause() } }
                // Pop-ups and notifications never lower the sound — but a call (WhatsApp and other call apps can ask
                // only this) pauses, like a phone call (2026-11-30 19:28).
                // Another app's notification sound (2026-12-06): playback pauses while it sounds, and comes back after it on
                // the same output device at the same volume (the sound had jumped to Bluetooth and back).
                // "Notifications silenced" on the player (307): a notification changes nothing in what plays; a call still pauses.
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { if (inCallMode()) callPause() else if (!NotifQuiet.silenced.value) notePause() }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    ducked = false; eSetVolume((100 * fadeK).toInt())
                    if (resumeOnGain) {
                        resumeOnGain = false
                        restoreAfterNote()
                        if (!BatteryGuard.blocked(silent = true)) { if (!unpark() && !radioFresh()) { freshOutputBeforePlay(); ePlay() } }
                    }
                }
            }
        }, main)
        .build()

    private val callWatch = object : Runnable {
        override fun run() {
            try {
                if (eIsPlaying && inCallMode()) callPause()
                else if (!inCallMode() && (callPaused || callOverride)) {
                    callOverride = false
                    if (!callPaused) { main.postDelayed(this, Idle.period(main, this, 1000)); return }
                    callPaused = false
                    // Back after the call, unless paused by hand meanwhile or something else holds the sound.
                    if (!_state.value.userPaused && _state.value.item != null && !BatteryGuard.blocked(silent = true)) {
                        am.requestAudioFocus(focusRequest); if (!unpark() && !radioFresh()) { freshOutputBeforePlay(); ePlay() }
                    }
                }
            } catch (_: Exception) {}
            main.postDelayed(this, Idle.period(main, this, 1000))
        }
    }

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { if (store.current.settings.pauseOnDisconnect) pause() }
    }

    init {
        context.registerReceiver(noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), Context.RECEIVER_NOT_EXPORTED)
        main.postDelayed(callWatch, 1500)
    }

    /** Kept for its callers: engine007 logs in through the app's own SMB / SFTP clients (no engine log-in pop-ups). */
    @Suppress("UNUSED_PARAMETER")

    // ---------- queue ----------

    /**
     * Plays [items] from [index]. [random]: true = random order, false = in order, null = keep the current mode.
     * In random mode the chosen item plays first and the rest of the queue is shuffled after it;
     * the original order is kept so switching back to "in order" restores it.
     */
    /** Same file (and same .cue track) = the same queue entry. */
    internal fun qKey(it: PlayItem) = "${it.uri}#${it.startMs}"

    /** Set by [loadQueue]: the first song is paused as soon as it's ready. */
    internal var startPaused = false

    /**
     * Playlists page → Load: the playlist becomes the queue, first song ready and paused (press ▶ to start).
     * Silent while it gets ready.
     */
    fun loadQueue(items0: List<PlayItem>, origin: Origin) {
        // NAS items never go into the queue while the NAS can't be used (19:35); unreadable files never (01:08).
        val items = items0.filterNot { nasOff(it) || !readable(it) }
        if (items.isEmpty()) { if (items0.isNotEmpty()) nasOfflineToast(); return }
        // A song is playing — or paused (2026-11-28 01:19: queue operations never interrupt the song in the player): it
        // stays, and plays to its end; the new list comes right after it (nothing cut off).
        val s = _state.value
        val cur = s.queue.getOrNull(s.index)
        if (cur != null && !cur.isRadio && isVideo(cur) == isVideo(items.first())) {
            main.post {
                val list = items.filterNot { nasOff(it) || qKey(it) == qKey(cur) }.distinctBy { qKey(it) }
                if (list.isEmpty()) return@post
                fullList = list.filter { !it.isRadio }
                val shuffled = store.current.settings.shuffle && !isVideo(cur)
                orderedQueue = if (shuffled) listOf(cur) + list else null
                val q = listOf(cur) + if (shuffled) list.shuffled() else list
                _state.value = _state.value.copy(queue = q, index = 0, origin = origin)
            }
            return
        }
        startPaused = true
        appVolOut(0f)
        playQueue(items, 0, origin, random = false)
    }

    /** A NAS song that can't be used now (away without "Use NAS", VPN off, or skipped this session). */
    // 2026-12-08 23:12 (freeze watch, 0.6.0): asked for every song of a ~7000-song queue at each NAS check, on the screen's
    // thread — ~0.5 s each time, every 3 s. Phone songs answer at once; NAS songs once per share, remembered for 1 s.
    internal val nasOffMemo = HashMap<String, Boolean>()
    internal var nasOffMemoAt = 0L

    /**
     * VPN-NAS on (NAS usable again): the loaded list comes back whole — its NAS songs return to their places; the
     * playing song goes on, the list continues from it (shuffle: the rest shuffled again).
     */
    /** "NAS is inaccessible" already shown for this drop (video queues). */
    @Volatile internal var nasDownNoted = false

    /** The list in its original order while shuffled (null when not shuffled). */
    fun originalOrder(): List<PlayItem>? = orderedQueue

    /** The whole list as loaded (NAS songs included even while they're out of the queue), for keeping over a restart. */
    fun fullListNow(): List<PlayItem> = fullList

    /**
     * [wholeList] (2026-11-22 19:33): the list itself was asked for (a playlist's Play / Random, a list's "Play in order /
     * random") — not one item picked by hand. Every item that can be played now is played; when the NAS can't be used,
     * its items are left out and the list starts on a playable one (Random: a random one), never "NAS offline" while the
     * list has playable (phone) items.
     */
    /** Not an unreadable file (01:08): encrypted downloads of streaming apps, scrambled names / titles, files found unplayable. */
    internal fun readable(i: PlayItem) = i.isRadio || !app.prj007.sources.Ignore.unreadable(i.uri, i.fileName.ifEmpty { i.uri.substringAfterLast('/') }, i.title)

    fun playQueue(items0x: List<PlayItem>, index0x: Int, origin: Origin, startAt: Long = -1, random: Boolean? = null, keepOrder: Boolean = false,
                  wholeList: Boolean = false) {
        // Unreadable files never go into the queue; the item asked for keeps its place among the others.
        val tappedX = items0x.getOrNull(index0x)
        val items00 = items0x.filter { readable(it) }
        if (items00.isEmpty()) { encryptedNote(); return }
        val index00 = tappedX?.let { t -> items00.indexOf(t).takeIf { it >= 0 } } ?: items0x.take(index0x).count { readable(it) }.coerceAtMost(items00.size - 1)
        if (items00.isEmpty()) return
        // An episode played from a folder (16:48): the queue is the whole succession of its series, in episode order
        // (never shuffled), starting at the one tapped.
        val tapped0 = items00.getOrNull(index00.coerceIn(0, items00.size - 1))
        val series = if (tapped0 != null && origin.kind in setOf("folder", "local") && !tapped0.isMusic && !tapped0.isRadio) Episodes.series(items00, tapped0) else null
        val items0 = series ?: items00
        val index0 = if (series != null) series.indexOfFirst { qKey(it) == qKey(tapped0!!) }.coerceAtLeast(0) else index00
        val keepOrderAll = keepOrder || series != null
        // Duplicates are left out (first one kept); the item that was tapped stays the one that starts.
        val tapped = items0.getOrNull(index0.coerceIn(0, items0.size - 1))
        // NAS not usable: a NAS song picked by hand doesn't start ("NAS offline"); lists keep only local songs.
        if (!wholeList && tapped != null && nasOff(tapped) && (index0 > 0 || items0.size == 1 || items0.all { nasOff(it) })) { nasOfflineToast(); return }
        fullList = items0.filter { !it.isRadio }.distinctBy { qKey(it) }
        val items = items0.filterNot { nasOff(it) }.distinctBy { qKey(it) }
        if (items.isEmpty()) { nasOfflineToast(); return }
        val index = tapped?.let { t -> items.indexOfFirst { qKey(it) == qKey(t) } }?.takeIf { it >= 0 }
            // The start item can't be played now (NAS): a whole list starts on a playable one — Random: any of them;
            // in order: the first playable one after it (else the first one).
            ?: if (wholeList && random == true) items.indices.random()
            else items0.drop(index0 + 1).firstOrNull { !nasOff(it) }?.let { n -> items.indexOfFirst { qKey(it) == qKey(n) } }?.takeIf { it >= 0 } ?: 0
        if (random != null && random != store.current.settings.shuffle) store.update { it.copy(settings = it.settings.copy(shuffle = random)) }
        var i = index.coerceIn(0, items.size - 1)
        var q = items
        if (!keepOrderAll && store.current.settings.shuffle && items.size > 1 && !isVideo(items[i])) {
            orderedQueue = items
            q = listOf(items[i]) + items.filterIndexed { j, _ -> j != i }.shuffled()
            i = 0
        } else orderedQueue = null
        // 2026-11-28 10:31: a song playing is never cut off by loading — a playlist, a folder, a queue or a single song
        // picked while a song plays goes into the queue right after it (the picked one first), and the song playing
        // plays on to its end; ⏭ starts the new one at once. Not for alarms, a player switched back to its place, a
        // station or a video (those start as before).
        val cur = _state.value.item
        if (cur != null && cur.isMusic && _state.value.isPlaying && startAt < 0 && q.getOrNull(i)?.isMusic == true &&
            !origin.title.startsWith("Alarm")) {
            val newOrder = (q.drop(i) + q.take(i)).filter { qKey(it) != qKey(cur) }
            if (newOrder.isEmpty()) return
            if (orderedQueue != null) orderedQueue = listOf(cur) + items.filter { qKey(it) != qKey(cur) }
            fullList = (listOf(cur) + fullList).distinctBy { qKey(it) }
            _state.value = _state.value.copy(queue = listOf(cur) + newOrder, index = 0, origin = origin)
            main.post { try { app.prj007.ui.ShortNote.hint("Added after the song playing — ⏭ starts \"${newOrder.first().title}\" now") } catch (_: Exception) {} }
            return
        }
        skippedPlaces.clear()                                       // a new list: every place is tried again
        // Today's list: the song playing until now was heard whole or cut off; a specific song picked to start
        // with (not the first of the list, or a single file) is a choice made by hand.
        _state.value.let { pv -> if (pv.item != null) sessionLeaving(pv.item, pv.time, pv.length) }
        if (index0 > 0 || items0.size == 1) sessionManualChoice()
        _state.value = PlayerState(queue = q, index = i, origin = origin)
        // A playlist / folder / queue: ask about the battery setting again if it would stop playback in the background.
        if (items.size > 1) app.prj007.ui.Battery.request()
        startItem(i, startAt)
    }

    /** Switches the current queue between random and original order without interrupting the playing item. */
    /** Not a song: videos (19:20) and radio stations (19:21) are never played in random order — Random is for songs only. */
    internal fun isVideo(i: PlayItem?) = i != null && !i.isMusic

    fun setShuffle(on: Boolean) {
        queueTouched()
        if (on != store.current.settings.shuffle) store.update { it.copy(settings = it.settings.copy(shuffle = on)) }
        val s = _state.value
        val cur = s.queue.getOrNull(s.index)
        // Videos and stations stay in order: the choice is kept for songs, their queue isn't touched.
        if (isVideo(cur) && orderedQueue == null) return
        if (on) {
            if (orderedQueue != null || s.queue.size < 2 || cur == null) return
            orderedQueue = s.queue
            _state.value = s.copy(queue = listOf(cur) + s.queue.filterIndexed { j, _ -> j != s.index }.shuffled(), index = 0)
        } else {
            val o = orderedQueue ?: return
            orderedQueue = null
            var idx = o.indexOfFirst { it === cur }
            if (idx < 0 && cur != null) idx = o.indexOfFirst { it.uri == cur.uri && it.startMs == cur.startMs }
            _state.value = s.copy(queue = o, index = idx.coerceAtLeast(0))
        }
    }

    /**
     * A radio station: played in the audio player with all favourite stations as the list, in their order
     * (⏮ / ⏭ go to the previous / next favourite). A station that isn't a favourite plays on its own.
     */
    fun playStation(name: String, url: String) {
        val favs = store.current.stations
        val i = favs.indexOfFirst { it.url == url }
        if (i < 0) { playQueue(listOf(PlayItem(url, name, isRadio = true)), 0, Origin("radio", "", url, name), keepOrder = true); return }
        // The station logo (favicon) is its picture until a song with a known album picture is announced.
        playQueue(favs.map { PlayItem(it.url, it.name, isRadio = true, artwork = it.favicon) }, i, Origin("radio", "", url, "Favourite stations"), keepOrder = true)
    }

    /**
     * What the stream itself reports right now (radio): its tags (name, genre, description, publisher, link,
     * language, playing now) and the audio as decoded (codec, sample rate, channels, bitrate, data read).
     */
    fun streamInfo(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        if (!m3Active) return out
        val s = _state.value
        val h = RadioTap.headers
        fun hd(k: String, label: String) { h[k]?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }?.let { out += label to it } }
        if (s.stationName.isNotEmpty()) out += "Stream name" to s.stationName else hd("icy-name", "Stream name")
        if (s.nowPlaying.isNotEmpty()) out += "Playing now" to s.nowPlaying
        hd("icy-genre", "Stream genre"); hd("icy-description", "Stream description"); hd("icy-url", "Stream link")
        val f = m3.audioFormat()
        if (f != null) {
            (f.codecs ?: f.sampleMimeType)?.takeIf { it.isNotBlank() }?.let { out += "Decoded codec" to it }
            if (f.sampleRate > 0) out += "Sample rate" to "${f.sampleRate} Hz"
            if (f.channelCount > 0) out += "Channels" to when (f.channelCount) { 1 -> "1 (mono)"; 2 -> "2 (stereo)"; else -> "${f.channelCount}" }
            val br = if (f.bitrate > 0) f.bitrate else f.averageBitrate
            if (br > 0) out += "Stream bitrate" to "${br / 1000} kbps" else hd("icy-br", "Stream bitrate")
        }
        out += "Output" to m3.outInfo()
        return out
    }

    /**
     * Everything known about the playing video, in fixed sections and order (long press on the video):
     * File, Source, Video, Audio tracks, Subtitles, Tags, Playback. Empty values are left out.
     */
    fun videoDetails(): List<Pair<String, List<Pair<String, String>>>> {
        val s = _state.value
        val item = s.item ?: return emptyList()
        val out = ArrayList<Pair<String, List<Pair<String, String>>>>()
        fun sec(title: String, b: MutableList<Pair<String, String>>.() -> Unit) {
            val l = ArrayList<Pair<String, String>>().apply(b).filter { it.second.isNotBlank() }
            if (l.isNotEmpty()) out += title to l
        }
        fun hms(v: Long): String { val t = v.coerceAtLeast(0) / 1000; return if (t >= 3600) "%d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60) else "%d:%02d".format(t / 60, t % 60) }
        fun ms(v: Long) = if (v <= 0) "" else hms(v)
        fun size(b: Long) = if (b <= 0) "" else app.prj007.player.NetGuard.fmt(b) + " (" + "%,d".format(java.util.Locale.US, b) + " bytes)"
        val uri = item.uri
        val shown = app.prj007.sources.net.VpnLink.route(uri).replace(Regex("//[^/@]*@"), "//")
        // File name and size.
        var name = item.fileName; var bytes = 0L
        try {
            when {
                uri.startsWith("content://") -> context.contentResolver.query(Uri.parse(uri), arrayOf(android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) { if (name.isEmpty()) name = c.getString(0) ?: ""; bytes = c.getLong(1) } }
                uri.startsWith("file://") || uri.startsWith("/") -> java.io.File(Uri.parse(uri).path ?: uri).let { if (name.isEmpty()) name = it.name; bytes = it.length() }
            }
        } catch (_: Exception) {}
        if (name.isEmpty()) name = Uri.decode(uri.substringBefore('?').substringAfterLast('/'))
        val ext = name.substringAfterLast('.', "").lowercase()
        try {
            sec("File") {
                add("Name" to name)
                add("Title" to item.title.takeIf { it != name }.orEmpty())
                add("Type" to when (ext) { "mkv" -> "Matroska (.mkv)"; "mp4", "m4v" -> "MPEG-4 (.$ext)"; "avi" -> "AVI (.avi)"; "mov" -> "QuickTime (.mov)"
                    "webm" -> "WebM (.webm)"; "ts", "m2ts", "mts" -> "MPEG transport stream (.$ext)"; "mpg", "mpeg", "vob" -> "MPEG program stream (.$ext)"
                    "wmv" -> "Windows Media (.wmv)"; "flv" -> "Flash video (.flv)"; "3gp" -> "3GPP (.3gp)"; "" -> ""; else -> ".$ext" })
                add("Size" to size(bytes))
                add("Duration" to ms(if (s.length > 0) s.length else item.durationMs))
                add("Folder" to Uri.decode(shown.substringBeforeLast('/')))
                if (uri.startsWith("content://")) add("Place on the phone" to (try { app.prj007.sources.library.PhysicalPath.of(context, item) } catch (_: Exception) { "" }))
                if (useDemux(item)) add("Read by" to "FFmpeg (a container Android can't read)")
            }
            sec("Source") {
                val src = store.current.sources.firstOrNull { it.id == item.sourceId }
                add("Source" to (src?.name?.ifBlank { src.host } ?: ""))
                add("Kind" to when {
                    uri.startsWith("content://") || uri.startsWith("file://") || uri.startsWith("/") -> "On the phone"
                    uri.startsWith("smb://") -> "Network share (SMB" + (item.smbVersion.takeIf { it.isNotEmpty() }?.let { ", $it" } ?: "") + ")"
                    uri.startsWith("sftp://") -> "SFTP server"
                    uri.startsWith("plex://") -> "Plex server"
                    uri.startsWith("http") -> "Web (HTTP)"
                    else -> uri.substringBefore(':').uppercase()
                })
                add("Address" to Uri.decode(shown))
                if (shown != uri.replace(Regex("//[^/@]*@"), "//")) add("Reached through" to "VPN")
                add("User" to item.user)
            }
            val vf = if (m3Active) m3.videoFormat() else null
            sec("Video") {
                if (vf != null) {
                    val w = vf.width; val h = vf.height
                    val c = (vf.codecs ?: vf.sampleMimeType?.substringAfter('/')).orEmpty()
                    add("Codec" to listOf(codecName(c.substringBefore('.')), c).filter { it.isNotEmpty() }.distinct().joinToString(" · "))
                    add("Resolution" to if (w > 0) "$w × $h" + resName(w, h).let { if (it.isEmpty()) "" else "  ($it)" } else "")
                    if (vf.pixelWidthHeightRatio > 0f && kotlin.math.abs(vf.pixelWidthHeightRatio - 1f) > 0.01f) add("Pixel aspect" to "%.3f".format(java.util.Locale.US, vf.pixelWidthHeightRatio) + " → shown ${s.videoW} × ${s.videoH}")
                    if (w > 0 && h > 0) add("Picture format" to ratioName(s.videoW.takeIf { it > 0 } ?: w, s.videoH.takeIf { it > 0 } ?: h))
                    if (vf.frameRate > 0f) add("Frame rate" to "%.3f".format(java.util.Locale.US, vf.frameRate).trimEnd('0').trimEnd('.') + " fps")
                    val br = if (vf.bitrate > 0) vf.bitrate else vf.averageBitrate
                    if (br > 0) add("Bitrate" to "${br / 1000} kbps")
                    if (vf.rotationDegrees != 0) add("Original orientation" to "stored turned ${vf.rotationDegrees}°")
                    if (videoRot != 0) add("Turned with Rotate" to "$videoRot° (kept for this video)")
                    add("Language" to vf.language.orEmpty().takeIf { it != "und" }.orEmpty())
                }
                val n = videoNow()
                if (n != null) {
                    val decM = VideoAuto.manualDecoder(item.uri)
                    fun how(m: String, def: String) = if (m.ifEmpty { def } == "auto") " (automatic)" else if (m.isNotEmpty()) " (chosen for this video)" else " (default)"
                    add("Decoder" to (if (n.software) "FFmpeg (software)" else "The phone's decoder") + how(decM, store.current.settings.videoDecoder) +
                        m3.videoDecoderName().takeIf { it.isNotEmpty() }?.let { " — $it" }.orEmpty())
                }
                if (pictureFilterOn) add("Colour filter" to "Hue / saturation / bright areas on")
            }
            val auds = if (m3Active) m3.audioTracks() else emptyList()
            auds.forEachIndexed { i, t ->
                val f = t.format
                sec(if (auds.size > 1) "Audio track ${i + 1}" + (if (t.selected) " (playing)" else "") else "Audio") {
                    val c = (f.codecs ?: f.sampleMimeType?.substringAfter('/')).orEmpty()
                    add("Codec" to listOf(codecName(c.substringBefore('.')), c).filter { it.isNotEmpty() }.distinct().joinToString(" · "))
                    add("Language" to t.language)
                    add("Name" to f.label.orEmpty())
                    if (f.channelCount > 0) add("Channels" to when (f.channelCount) { 1 -> "1 (mono)"; 2 -> "2 (stereo)"; 6 -> "6 (5.1)"; 8 -> "8 (7.1)"; else -> "${f.channelCount}" })
                    if (f.sampleRate > 0) add("Sample rate" to "${f.sampleRate} Hz")
                    val br = if (f.bitrate > 0) f.bitrate else f.averageBitrate
                    if (br > 0) add("Bitrate" to "${br / 1000} kbps")
                }
            }
            val subs = if (m3Active) m3.textTracks() else emptyList()
            sec("Subtitles") {
                if (subs.isEmpty() && s.spuTracks.none { it.id >= 0 }) add("Subtitles" to "None")
                subs.forEachIndexed { i, t ->
                    add("Track ${i + 1}" + (if (t.id == s.spuTrack) " (shown)" else "") to t.name.ifEmpty { "—" })
                }
                s.spuTracks.filter { it.id >= SUB_FILE_ID }.forEach { add("Added" + (if (it.id == s.spuTrack) " (shown)" else "") to it.name) }
                if (s.spuDelayMs != 0L) add("Subtitle delay" to "${s.spuDelayMs} ms")
            }
            sec("Playback") {
                add("Position" to hms(s.time) + (if (s.length > 0) " of " + hms(s.length) else ""))
                if (kotlin.math.abs(s.rate - 1f) > 0.01f) add("Speed" to "%.2f×".format(java.util.Locale.US, s.rate))
                add("Sound output" to currentOutputName)
                if (s.audioDelayMs != 0L) add("Audio delay" to "${s.audioDelayMs} ms")
                if (m3Active) {
                    val shownF = m3.shownFrames(); val lost = m3.droppedFrames()
                    if (shownF > 0) add("Frames shown" to "$shownF")
                    add("Frames lost" to "$lost")
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun codecName(c: String): String = when (c.lowercase()) {
        "h264", "avc1", "x264" -> "H.264 / AVC"; "hevc", "h265", "hvc1", "hev1" -> "H.265 / HEVC"; "av01", "av1" -> "AV1"
        "vp90", "vp9" -> "VP9"; "vp80", "vp8" -> "VP8"; "mp4v", "xvid", "divx", "dx50", "fmp4" -> "MPEG-4 Part 2 (Xvid / DivX)"
        "mpgv", "mp2v", "mpg2" -> "MPEG-2"; "mp1v" -> "MPEG-1"; "wmv3", "wmv2", "wmv1" -> "Windows Media Video"; "vc-1", "wvc1" -> "VC-1"
        "theo" -> "Theora"; "dvsd" -> "DV"; "mjpg" -> "Motion JPEG"; "h263" -> "H.263"
        "mp4a" -> "AAC"; "a52 ", "a52" -> "Dolby Digital (AC-3)"; "eac3" -> "Dolby Digital Plus (E-AC-3)"; "dts " , "dts" -> "DTS"
        "mpga", "mp3 ", "mp3" -> "MPEG audio (MP3)"; "opus" -> "Opus"; "vorb" -> "Vorbis"; "flac" -> "FLAC"; "truehd", "mlp " -> "Dolby TrueHD"
        "araw", "s16l", "s24l", "lpcm" -> "PCM (uncompressed)"; "alac" -> "ALAC"; "wma2", "wmap" -> "Windows Media Audio"
        "subt" -> "Text (SRT)"; "ssa " , "ssa" -> "SSA / ASS"; "spu " , "spu" -> "DVD"; "pgs " -> "Blu-ray (PGS)"; "tx3g" -> "MP4 text"
        // Media3 / FFmpeg names (engine007, 2026-12-10)
        "avc", "hevc" -> codecName(if (c.lowercase() == "avc") "h264" else "hevc"); "mp4v-es", "mpeg4" -> "MPEG-4 Part 2 (Xvid / DivX)"
        "mpeg2", "mpeg2video" -> "MPEG-2"; "mpeg1video" -> "MPEG-1"; "x-vnd.on2.vp9" -> "VP9"; "x-vnd.on2.vp8" -> "VP8"; "vc1" -> "VC-1"
        "wmv1", "wmv2" -> "Windows Media Video"; "theora" -> "Theora"; "rv10", "rv20", "rv30", "rv40" -> "RealVideo"; "mjpeg" -> "Motion JPEG"
        "ac3" -> "Dolby Digital (AC-3)"; "dca", "vnd.dts" -> "DTS"; "true-hd" -> "Dolby TrueHD"; "mpeg", "mp3float" -> "MPEG audio (MP3)"
        "wmav1", "wmav2", "wmapro", "wmalossless" -> "Windows Media Audio"; "cook", "ralf", "sipr" -> "RealAudio"; "vorbis" -> "Vorbis"
        else -> ""
    }

    private fun resName(w: Int, h: Int): String {
        val big = maxOf(w, h); val small = minOf(w, h)
        return when {
            big >= 7600 -> "8K"; big >= 3800 || small >= 2100 -> "4K UHD"; big >= 2500 || small >= 1400 -> "QHD 1440p"
            big >= 1900 || small >= 1000 -> "Full HD 1080p"; big >= 1260 || small >= 700 -> "HD 720p"
            small >= 560 -> "SD 576"; small >= 470 -> "SD 480"; small >= 350 -> "360p"; small > 0 -> "Low ${small}p"; else -> ""
        }
    }

    private fun ratioName(w: Int, h: Int): String {
        val r = w.toDouble() / h
        val known = listOf(1.0 to "1:1", 4.0 / 3 to "4:3", 3.0 / 2 to "3:2", 16.0 / 9 to "16:9", 1.85 to "1.85:1 (cinema)", 2.0 to "2:1",
            2.39 to "2.39:1 (cinemascope)", 9.0 / 16 to "9:16 (upright)", 3.0 / 4 to "3:4 (upright)")
        val best = known.minByOrNull { kotlin.math.abs(it.first - r) }!!
        return if (kotlin.math.abs(best.first - r) < 0.03) best.second else "%.2f:1".format(java.util.Locale.US, r)
    }

    /** Starts the current item again (a radio stream after the connection changed). */
    fun replayCurrent() { val s = _state.value; if (s.item != null) startItem(s.index, -1) }

    fun play(item: PlayItem, startAt: Long = -1, origin: Origin = Origin(if (item.isRadio) "radio" else "single", item.sourceId, item.uri, item.title)) =
        playQueue(listOf(item), 0, origin, startAt)

    /**
     * The rest of a list being loaded (2026-11-22 19:37), added at the end of the queue once its NAS items were checked —
     * not an addition by hand (today's session list isn't touched). Only while that list is still what's playing.
     */
    fun appendLoaded(items0: List<PlayItem>, origin: Origin) = main.post {
        val s = _state.value
        if (s.origin != origin || s.item == null) return@post
        val have = s.queue.map { qKey(it) }.toHashSet()
        val items = items0.filter { !nasOff(it) && readable(it) && have.add(qKey(it)) }
        if (items.isEmpty()) return@post
        orderedQueue = orderedQueue?.plus(items)
        fullList = (fullList + items.filter { !it.isRadio }).distinctBy { qKey(it) }
        _state.value = s.copy(queue = s.queue + items)
    }

    /**
     * "Add album to queue" (2026-11-28 01:18): every song of the folder [item] is in goes into the queue right after
     * [item], in the folder's order, without touching the song playing; songs already in the queue aren't doubled. The
     * album of the song playing: the order switches to Sequential, so the album plays on in order after it.
     */
    /**
     * Series queue whatever the episode was opened from (2026-11-28 15:52, "Ted.Lasso.S04E07" played alone: ⏮ ⏭ grey).
     * When an episode starts and the queue doesn't hold other episodes of its series, its folder (subfolders included)
     * is read in the background and the series goes into the queue in season / episode order around it — the episode
     * playing goes on, untouched. Once per episode start; a playlist the user made is left as it is.
     */
    private var seriesTried = ""
    private fun fillSeries(item: PlayItem, origin: Origin) {
        if (item.isMusic || item.isRadio || origin.kind == "playlist") return
        if (seriesTried == item.uri) return
        val me = Episodes.parse(item.fileName.ifEmpty { android.net.Uri.decode(item.uri.substringAfterLast('/')) }) ?: return
        val inQueue = _state.value.queue.count { q -> !q.isMusic && !q.isRadio &&
            Episodes.parse(q.fileName.ifEmpty { android.net.Uri.decode(q.uri.substringAfterLast('/')) })?.series == me.series }
        if (inQueue >= 2) return
        seriesTried = item.uri
        bg.launch {
            val found = try { app.prj007.sources.library.MusicLibrary.folderDeepOf(context, item) } catch (_: Exception) { emptyList() }
                .filter { !it.isMusic && !it.isRadio && readable(it) }
            val series = Episodes.series(found, item) ?: return@launch
            main.post {
                val s = _state.value
                val cur = s.item ?: return@post
                if (qKey(cur) != qKey(item)) return@post                     // another video started meanwhile
                val at = series.indexOfFirst { qKey(it) == qKey(cur) }
                if (at < 0) return@post
                val q = series.toMutableList().also { it[at] = cur }          // the one playing keeps its own item
                fullList = q
                orderedQueue = null
                _state.value = s.copy(queue = q, index = at)
                try { app.prj007.ui.ShortNote.show("${q.size} episodes of the series in the queue") } catch (_: Exception) {}
            }
        }
    }

    fun addAlbumToQueue(item: PlayItem) {
        queueTouched()
        bg.launch {
            val album = try { app.prj007.sources.library.MusicLibrary.folderOf(context, item) } catch (_: Exception) { emptyList() }
                .filter { it.isMusic && readable(it) && !nasOff(it) }
            main.post {
                val s = _state.value
                val have = s.queue.map { qKey(it) }.toHashSet()
                val add = album.filter { have.add(qKey(it)) }
                if (add.isEmpty()) { try { app.prj007.ui.addedNote(0, album.size, "the queue") } catch (_: Exception) {}; return@post }
                val at = (s.queue.indexOfFirst { qKey(it) == qKey(item) }.takeIf { it >= 0 } ?: s.index).coerceAtLeast(-1) + 1
                val q = s.queue.toMutableList().apply { addAll(at.coerceAtMost(size), add) }
                val playingAlbum = s.item?.let { qKey(it) == qKey(item) } == true
                if (playingAlbum && store.current.settings.shuffle) {
                    store.update { it.copy(settings = it.settings.copy(shuffle = false)) }
                    orderedQueue = null
                } else orderedQueue = orderedQueue?.plus(add)
                fullList = (fullList + add).distinctBy { qKey(it) }
                val idx = s.item?.let { c -> q.indexOfFirst { qKey(it) == qKey(c) } } ?: s.index
                _state.value = s.copy(queue = q, index = idx)
                try { app.prj007.ui.addedNote(add.size, album.size, "the queue", "songs of the album") } catch (_: Exception) {}
            }
        }
    }

    fun playNext(items0: List<PlayItem>) {
        queueTouched()
        // Unreadable files never go into the queue (01:08).
        if (items0.any { !readable(it) }) {
            if (items0.all { !readable(it) }) encryptedNote() else playNext(items0.filter { readable(it) })
            return
        }
        val s = _state.value
        if (s.item == null) { playQueue(items0, 0, Origin("single")); return }
        // Songs already in the queue aren't added twice.
        val have = s.queue.map { qKey(it) }.toHashSet()
        if (items0.isNotEmpty() && items0.all { nasOff(it) }) { nasOfflineToast(); return }
        val items = items0.filter { !nasOff(it) && have.add(qKey(it)) }
        if (items.isEmpty()) return
        session(null, items)
        val q = s.queue.toMutableList(); q.addAll(s.index + 1, items)
        orderedQueue?.let { o ->
            val at = o.indexOfFirst { it === s.queue.getOrNull(s.index) }
            orderedQueue = o.toMutableList().also { it.addAll(if (at >= 0) at + 1 else it.size, items) }
        }
        _state.value = s.copy(queue = q)
    }

    // ---------- songs without ReplayGain ----------

    /** A playing song without ReplayGain: the pop-up asking to scan it (or its folder). */
    val rgAsk = kotlinx.coroutines.flow.MutableStateFlow<PlayItem?>(null)
    /** Folders already asked about while the app runs (answered or not): not asked again until the next start. */
    private val rgAsked = java.util.Collections.synchronizedSet(HashSet<String>())

    /**
     * Playing a phone song (2026-11-22 07:40): when its music folder has no write access yet, the question for it comes
     * now, once per folder while the app runs, so the ReplayGain of this listening session can be written into the
     * files' tags. Not waited for (the song plays on); "Not now" isn't asked again until the app restarts.
     */
    private val rgWriteAsked = java.util.Collections.synchronizedSet(HashSet<String>())
    private fun askRgWriteAccess(item: PlayItem) {
        if (!item.uri.startsWith("content://") || !store.current.settings.rgAutoFolder) return
        bg.launch {
            val fa = app.prj007.sources.library.MusicFolderAccess
            val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (fa.covered(context, item)) null else fa.folderToAsk(context, item)
            } ?: return@launch
            if (fa.declinedFor(f) || !rgWriteAsked.add(f)) return@launch
            if (fa.ask.value == null) fa.ask.value = app.prj007.sources.library.MusicFolderAccess.Ask(f, null) else rgWriteAsked.remove(f)   // another question open: next song
        }
    }

    /**
     * ReplayGain ahead (2026-11-29 19:01): while a queue plays, the next song is checked in advance; when it has no
     * ReplayGain, the automatic scan of its folder (the album, disc folders included) starts in the background now, before
     * it's reached. After the queue was changed by hand it waits until 20 s after the last change. Only with "Automatic
     * ReplayGain for folders" on; over the VPN nothing (only playing).
     */
    @Volatile private var queueTouchedAt = 0L
    private var rgAheadJob: kotlinx.coroutines.Job? = null
    private fun queueTouched() { queueTouchedAt = android.os.SystemClock.uptimeMillis(); rgLookAhead() }
    private fun rgLookAhead() {
        if (!store.current.settings.rgAutoFolder || store.current.settings.rgMode == "off") return
        rgAheadJob?.cancel()
        rgAheadJob = bg.launch {
            val wait = maxOf(3_000L, queueTouchedAt + 20_000L - android.os.SystemClock.uptimeMillis())
            kotlinx.coroutines.delay(wait)
            val s = _state.value
            if (s.queue.size < 2 || s.index !in s.queue.indices) return@launch
            val next = s.queue[(s.index + 1) % s.queue.size]
            if (!next.isMusic || next.uri == s.item?.uri) return@launch
            if (app.prj007.sources.net.VpnLink.overVpn(next.uri)) return@launch
            val rg = try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { rgFor(next) } } catch (_: Exception) { null }
            if (rg?.trackGain == null) {
                app.prj007.data.ServerLog.log(app.prj007.data.ServerLog.REPLAYGAIN, "replaygain", "", "", true,
                    "Next in the queue has no ReplayGain — its folder is scanned ahead: ${next.title}", next.uri)
                askRgScan(next)
            }
        }
    }

    private fun askRgScan(item: PlayItem) {
        // Plex songs: their tags are read (ReplayGain in the file), never scanned — nothing is written to a Plex server.
        if (!item.isMusic || item.uri.startsWith("plex://")) return
        // Keyed by the file's own folder (not where it was played from: a pinned folder would have stood for every album in it).
        val key = if (item.uri.contains("://") && !item.uri.startsWith("content://")) app.prj007.sources.Urls.parent(item.uri)
            else item.uri.substringBeforeLast('/') + "|" + item.folderKey
        if (!rgAsked.add(key)) return
        // Automatic ReplayGain (2026-11-21 12:01–12:03): phone songs and home-network songs — the whole folder is
        // scanned silently (only songs without any ReplayGain, track gain kept in the app; no notification, no
        // question), and a 5-second summary shows when it's done. Network songs reached through the VPN (away from
        // home) keep the old behaviour: the question, since scanning over the VPN is slow.
        val net = item.uri.contains("://") && !item.uri.startsWith("content://") && !item.uri.startsWith("file://")
        // Over the VPN nothing but playing (2026-11-29 00:42): no scan and no question.
        if (net && app.prj007.sources.net.VpnLink.overVpn(item.uri)) return
        if (store.current.settings.rgAutoFolder) {
            bg.launch {
                // The whole album, disc folders included (11:40: an album split in CD1 / CD2 was only scanned for one disc).
                val found = try { app.prj007.sources.library.MusicLibrary.albumOf(context, item) } catch (_: Exception) { emptyList() }
                // Its folder couldn't be read now (server busy, network): tried again the next time a song of it plays.
                if (found.size <= 1) rgAsked.remove(key)
                val folder = found.ifEmpty { listOf(item) }
                val name = item.folderKey.ifEmpty { android.net.Uri.decode(item.uri).substringBeforeLast('/') }.trimEnd('/').substringAfterLast('/')
                    .ifEmpty { item.album.ifEmpty { "this folder" } }
                // ReplayGain per song — track gain, and album gain for the songs of the same album (2026-11-30 15:33).
                app.prj007.sources.replaygain.RgScanner.start(context, folder.filter { it.isMusic }, app.prj007.sources.replaygain.RgMode.ALBUMS_BY_TAGS,
                    // Written into the files' tags (2026-11-21 22:51 / 22:53), NAS and phone alike. The playing song is written when it
                    // ends; phone files: Android asks once per folder (declined → kept in the app); a read-only share keeps them in the app.
                    app.prj007.sources.replaygain.RgTarget.FILES,
                    rescanTagged = false, onlyWithoutRg = true, confirmTitle = name, silent = true)
            }
            return
        }
        if (app.prj007.sources.replaygain.RgScanner.state.value.running) return
        rgAsk.value = item
    }

    // ---------- today's listening session ----------

    /**
     * Every song (and radio station) played during the day goes into that day's session playlist, made
     * automatically: named YY_MM_dd_<first hour>_<last hour>_session (hours only, the last one kept up to date),
     * songs in the order first played (no repeats), radio stations always at the end. Videos aren't counted.
     */
    /** Songs (no repeats) in first-played order, radio stations always last. */
    private fun sessionMerge(old: List<app.prj007.data.PlEntry>, add: List<app.prj007.data.PlEntry>): List<app.prj007.data.PlEntry> {
        val mark = app.prj007.sources.library.MusicLibrary.RADIO_MARK
        val songs = old.filter { it.sourceId != mark }.toMutableList()
        val radios = old.filter { it.sourceId == mark }.toMutableList()
        add.forEach { e ->
            if (e.sourceId == mark) { if (radios.none { it.uri == e.uri }) radios += e }
            else if (songs.none { it.uri == e.uri && it.startMs == e.startMs }) songs += e
        }
        return songs + radios
    }

    /**
     * Today's session playlist: made when the first song of the day plays and filled with every song played
     * through to its end (a song skipped before its end is taken out again, unless it was heard whole earlier
     * today), plus everything added. It's kept only if something was chosen by hand during the day — songs added,
     * a specific song picked, a song skipped; a day of plain listening leaves no list (removed the next day).
     * One per day, never two; a normal playlist you can play, but it never starts by itself.
     */
    /** Songs saved from the radio go into today's session playlist (a choice made by hand: the list is kept). */
    fun addToSession(items: List<PlayItem>) = session(null, items, manual = true)

    private fun session(played: PlayItem?, added: List<PlayItem>, manual: Boolean = added.isNotEmpty()) {
        val add = added.filter { it.isMusic || it.isRadio }
        val c = java.util.Calendar.getInstance()
        val day = "%04d-%02d-%02d".format(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
        val hour = c.get(java.util.Calendar.HOUR_OF_DAY)
        val playedE = played?.takeIf { it.isMusic || it.isRadio }?.let { listOf(app.prj007.sources.library.MusicLibrary.toPlEntry(it)) } ?: emptyList()
        val addE = add.map { app.prj007.sources.library.MusicLibrary.toPlEntry(it) }
        if (playedE.isEmpty() && addE.isEmpty() && !manual) return
        store.update { st0 ->
            var st = st0
            var set = st.settings
            val newDay = set.sessionDay != day
            if (newDay) {
                // Yesterday's list without anything chosen by hand: not kept.
                if (!set.sessionManual && set.sessionPlaylistId.isNotEmpty())
                    st = st.copy(playlists = st.playlists.filterNot { it.id == set.sessionPlaylistId })
                set = set.copy(sessionDay = day, sessionPlaylistId = "", sessionStartHour = hour, sessionLog = emptyList(), sessionManual = false)
                completedToday.clear()
            }
            val log = sessionMerge(set.sessionLog, playedE)
            set = set.copy(sessionLog = log, sessionManual = set.sessionManual || manual)
            val name = "%02d_%02d_%02d_%02d_%02d_session".format(c.get(java.util.Calendar.YEAR) % 100, c.get(java.util.Calendar.MONTH) + 1,
                c.get(java.util.Calendar.DAY_OF_MONTH), set.sessionStartHour, hour)
            val cur = st.playlists.firstOrNull { it.id == set.sessionPlaylistId }
            when {
                cur != null -> {
                    val items = sessionMerge(cur.items, playedE + addE)
                    st.copy(settings = set, playlists = if (cur.name == name && cur.items == items) st.playlists
                        else st.playlists.map { if (it.id == cur.id) it.copy(name = name, items = items) else it })
                }
                playedE.isEmpty() && addE.isEmpty() -> st.copy(settings = set)
                else -> {
                    val pl = app.prj007.data.Playlist(name = name, items = sessionMerge(log, addE))
                    st.copy(playlists = st.playlists + pl, settings = set.copy(sessionPlaylistId = pl.id))
                }
            }
        }
    }

    /** Songs heard to (almost) their end today: never taken out of today's list by a later skip. */
    private val completedToday = java.util.Collections.synchronizedSet(HashSet<String>())

    /**
     * Leaving a song: heard to its end (90 % or more) → stays in today's list; skipped before → taken out of it
     * (and the skip counts as a choice made by hand).
     */
    private fun sessionLeaving(prev: PlayItem?, time: Long, length: Long) {
        if (prev == null || (!prev.isMusic && !prev.isRadio) || prev.isRadio) return
        val len = if (prev.endMs > 0) prev.endMs - prev.startMs else length
        val pos = time - maxOf(prev.startMs, 0L)
        if (len > 0 && pos >= len * 9 / 10) { completedToday += prev.uri; return }
        if (prev.uri in completedToday) return
        store.update { st ->
            val id = st.settings.sessionPlaylistId
            st.copy(settings = st.settings.copy(sessionLog = st.settings.sessionLog.filterNot { it.uri == prev.uri }, sessionManual = true),
                playlists = st.playlists.map { if (it.id == id) it.copy(items = it.items.filterNot { e -> e.uri == prev.uri }) else it })
        }
    }

    /** A song picked by hand (jump to, tap in the queue / Up next, skip): today's list is kept. */
    private fun sessionManualChoice() = session(null, emptyList(), manual = true)

    /** Adds to the end of the queue; returns how many were new (songs already in the queue aren't added twice). */
    fun addToQueue(items0: List<PlayItem>): Int {
        queueTouched()
        // Unreadable files never go into the queue (01:08).
        if (items0.any { !readable(it) }) {
            if (items0.all { !readable(it) }) { encryptedNote(); return 0 }
            return addToQueue(items0.filter { readable(it) })
        }
        val s = _state.value
        if (s.item == null) { playQueue(items0, 0, Origin("single")); return items0.distinctBy { qKey(it) }.size }
        // Items of another player's kind go to that player's kept queue, not into this one (2026-12-06).
        val other = items0.filter { otherKind(it) }
        if (other.isNotEmpty()) {
            val n = other.groupBy { QueueKeeper.kindOf(it) }.entries.sumOf { (k, l) -> QueueKeeper.addToKept(k, l, next = false) }
            val same = items0 - other.toSet()
            return n + if (same.isEmpty()) 0 else addToQueue(same)
        }
        val have = s.queue.map { qKey(it) }.toHashSet()
        if (items0.isNotEmpty() && items0.all { nasOff(it) }) { nasOfflineToast(); return 0 }
        val items = items0.filter { !nasOff(it) && have.add(qKey(it)) }
        if (items.isEmpty()) return 0
        session(null, items)                                     // an addition: today's session list gets it
        orderedQueue = orderedQueue?.plus(items)
        _state.value = s.copy(queue = s.queue + items)
        items.firstOrNull { !it.isMusic && !it.isRadio }?.let { addSeriesAround(it) }
        return items.size
    }

    /**
     * Empty the queue (2026-11-28 15:56): every item but the one playing goes; that one plays on, uninterrupted (alone in
     * the queue). With nothing playing, the queue is emptied completely.
     */
    fun clearQueue() {
        val s = _state.value
        val cur = s.item
        orderedQueue = null
        fullList = listOfNotNull(cur)
        if (cur == null) { _state.value = s.copy(queue = emptyList(), index = -1); return }
        seriesTried = cur.uri                    // an episode playing doesn't bring its series back by itself
        _state.value = s.copy(queue = listOf(cur), index = 0)
    }

    fun removeFromQueue(i: Int) {
        queueTouched()
        val s = _state.value
        if (i == s.index || i !in s.queue.indices) return
        val q = s.queue.toMutableList(); val gone = q.removeAt(i)
        orderedQueue = orderedQueue?.filterNot { it === gone }
        _state.value = s.copy(queue = q, index = if (i < s.index) s.index - 1 else s.index)
    }

    private fun encryptedNote() = main.post { try { app.prj007.ui.ShortNote.hint("Encrypted or unreadable file — can't be played") } catch (_: Exception) {} }

    /** The pop-up when an item can't be reached: the same "NAS offline" note for songs and videos (2026-12-18 11:50). */
    @Suppress("UNUSED_PARAMETER")
    internal fun nasBlockedNote(item: PlayItem) = nasOfflineToast()

    /**
     * From [i] on in direction [dir], the first item that can be played now (not on an unreachable NAS), without going
     * round; null when there's none. Songs and videos alike (2026-12-18).
     */
    internal fun usableFrom(s: PlayerState, i: Int, dir: Int): Int? {
        var j = i
        while (j in s.queue.indices) { if (j != s.index && !nasOff(s.queue[j])) return j; j += dir }
        return null
    }

    fun jumpTo(i: Int) {
        val q0 = _state.value.queue
        if (i in q0.indices && nasOff(q0[i])) {
            nasBlockedNote(q0[i])
            // On to the next item that can be played (a phone file), if there is one — songs and videos alike.
            usableFrom(_state.value, i + 1, 1)?.let { sessionManualChoice(); startItem(it, -1) }
            return
        }
        if (i in _state.value.queue.indices) { sessionManualChoice(); startItem(i, -1) } }

    /** Moves a queue entry one place up (-1) or down (+1); the playing song keeps playing. */
    fun moveInQueue(i: Int, dir: Int) {
        queueTouched()
        val s = _state.value
        val j = i + dir
        if (i !in s.queue.indices || j !in s.queue.indices) return
        val q = s.queue.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
        val idx = when (s.index) { i -> j; j -> i; else -> s.index }
        _state.value = s.copy(queue = q, index = idx)
    }

    private var probeJob: kotlinx.coroutines.Job? = null

    /** Is the file there (and its network place reachable)? Quick check, done in the background. */
    private fun reachable(item: PlayItem): Boolean = try {
        val u = item.uri
        when {
            u.startsWith("content://") -> context.contentResolver.openFileDescriptor(Uri.parse(u), "r")?.use { true } ?: false
            u.startsWith("file://") -> java.io.File(Uri.parse(u).path ?: "").exists()
            u.startsWith("/") -> java.io.File(u).exists()
            u.startsWith("smb://") && app.prj007.sources.net.SftpAccess.viaSftp(item) != null -> true
            u.startsWith("smb://") -> jcifs.smb.SmbFile(app.prj007.sources.net.VpnLink.route(Uri.decode(u)), app.prj007.sources.net.SmbProbe.fileContext(item.smbVersion, item.user, item.password, item.domain)).use { it.exists() }
            u.startsWith("http") -> {
                val rq = okhttp3.Request.Builder().url(u).head().apply {
                    if (item.user.isNotEmpty()) header("Authorization", okhttp3.Credentials.basic(item.user, item.password))
                }.build()
                app.prj007.sources.Net.http.newBuilder().connectTimeout(2, java.util.concurrent.TimeUnit.SECONDS)
                    .readTimeout(2, java.util.concurrent.TimeUnit.SECONDS).build().newCall(rq).execute().use { it.code < 400 || it.code == 405 }
            }
            else -> true
        }
    } catch (_: Exception) { false }

    /**
     * Player's "Play next" search: the song goes right after the playing one in the current queue (already in the
     * queue → moved there). The playlist itself isn't changed; nothing else moves.
     */
    /** [item] belongs to another player than the one playing now (songs vs radio vs video). */
    private fun otherKind(item: PlayItem): Boolean {
        val cur = _state.value.item ?: return false
        return QueueKeeper.kindOf(cur) != QueueKeeper.kindOf(item)
    }

    /**
     * Songs added from the Plex library (2026-12-10 11:12, your choices): the songs player becomes the active one.
     * Radio or a video active → it stops; the songs player's kept queue comes back with the songs put after its place
     * ([next]) or at its end, and plays from the first song added. Songs player active → added as usual (playing: plays
     * on). Nothing loaded → they play. Returns how many went in.
     */
    fun addSongsMakeActive(items0: List<PlayItem>, next: Boolean): Int {
        val items = items0.filter { readable(it) && !nasOff(it) }
        if (items.isEmpty()) { if (items0.isNotEmpty()) nasOfflineToast(); return 0 }
        val cur = _state.value.item
        if (cur == null || !otherKind(items.first())) {
            if (next) { val before = _state.value.queue.size; playNext(items); return (_state.value.queue.size - before).coerceAtLeast(if (cur == null) items.size else 0) }
            return addToQueue(items)
        }
        val kept = QueueKeeper.peek(QueueKeeper.kindOf(items.first()))
        val keys = items.map { qKey(it) }.toHashSet()
        val q0 = kept?.first ?: emptyList()
        val q = q0.filter { qKey(it) !in keys }.toMutableList()
        val at = if (next && q.isNotEmpty()) (q0.take((kept?.second ?: 0) + 1).count { qKey(it) !in keys }).coerceIn(0, q.size) else q.size
        q.addAll(at, items)
        ServerLog.log("player", "switch", "", "", true, "Songs added from Plex while ${QueueKeeper.kindOf(cur)} played: songs player active, " +
            "${items.size} song(s) put ${if (next) "next" else "at the end"} of its queue (${q.size}), playing from the first added")
        playQueue(q, at, kept?.third ?: Origin("plex"), keepOrder = true)
        return items.size
    }

    /** [item] played in its own player's kept queue (after that queue's place), that queue loaded instead of this one. */
    private fun playInOwnQueue(item: PlayItem) {
        val k = QueueKeeper.kindOf(item)
        val kept = QueueKeeper.peek(k)
        if (kept == null || kept.first.isEmpty()) { playQueue(listOf(item), 0, Origin("single")); return }
        val (q0, idx, origin) = kept
        val q = q0.filter { qKey(it) != qKey(item) }.toMutableList()
        val at = (q0.take(idx + 1).count { qKey(it) != qKey(item) }).coerceIn(0, q.size)
        q.add(at, item)
        playQueue(q, at, origin, keepOrder = true)
    }

    fun queueNext(item: PlayItem) {
        if (!readable(item)) { encryptedNote(); return }
        if (nasOff(item)) { nasOfflineToast(); return }                // never a NAS item while the NAS can't be used (19:35)
        val s = _state.value
        if (otherKind(item)) { QueueKeeper.addToKept(QueueKeeper.kindOf(item), listOf(item), next = true); return }
        session(null, listOf(item))
        if (s.item == null) { playQueue(listOf(item), 0, Origin("single")); return }
        val q = s.queue.toMutableList()
        var idx = s.index
        val at = q.indexOfFirst { qKey(it) == qKey(item) }
        if (at == s.index) return                                    // it's the one playing now
        val song = if (at >= 0) q.removeAt(at).also { if (at < idx) idx-- } else item
        q.add((idx + 1).coerceIn(0, q.size), song)
        if (at < 0) orderedQueue = orderedQueue?.plus(song)
        _state.value = s.copy(queue = q, index = idx)
        if (!song.isMusic && !song.isRadio) addSeriesAround(song)
    }

    /**
     * An episode added to the queue (Add to queue / Play next, 2026-11-28 15:54): the item playing goes on untouched, and
     * the whole series follows in succession — its folder and subfolders are read in the background and every episode
     * of the series is put, in season / episode order, where the added one went (episodes already in the queue are
     * moved there, so each is in it once; the one playing stays where it is).
     */
    private fun addSeriesAround(added: PlayItem) {
        val me = Episodes.parse(added.fileName.ifEmpty { android.net.Uri.decode(added.uri.substringAfterLast('/')) }) ?: return
        bg.launch {
            val found = try { app.prj007.sources.library.MusicLibrary.folderDeepOf(context, added) } catch (_: Exception) { emptyList() }
                .filter { !it.isMusic && !it.isRadio && readable(it) && !nasOff(it) }
            val series = Episodes.series(found + added, added) ?: return@launch
            main.post {
                val s = _state.value
                val cur = s.item
                val pos = s.queue.indexOfFirst { qKey(it) == qKey(added) }
                if (pos < 0) return@post                                    // taken out meanwhile
                // The one playing is of the same series: only the episodes after it follow (no going back in the story).
                val curAt = cur?.let { c -> series.indexOfFirst { qKey(it) == qKey(c) } } ?: -1
                val group = if (curAt >= 0) series.drop(curAt + 1) else series
                val keys = group.map { qKey(it) }.toHashSet()
                // The episodes of that group leave their places (the one playing never); the group goes, in order,
                // where the added one was.
                val q = ArrayList<PlayItem>(); var insertAt = -1
                s.queue.forEachIndexed { i, it ->
                    val playing = cur != null && i == s.index
                    if (i == pos) insertAt = q.size
                    if (qKey(it) !in keys || playing) q.add(it)
                }
                q.addAll(insertAt.coerceIn(0, q.size), group)
                val idx = cur?.let { c -> q.indexOfFirst { qKey(it) == qKey(c) } }?.takeIf { it >= 0 } ?: s.index
                fullList = (fullList + group).distinctBy { qKey(it) }
                orderedQueue = null
                _state.value = s.copy(queue = q, index = idx)
                try { app.prj007.ui.ShortNote.show("${group.size} episodes of the series in the queue") } catch (_: Exception) {}
            }
        }
    }

    /**
     * Player's "Jump to": the song is already in the queue → it plays from there. Otherwise it goes right after the
     * playing song (nothing removed) and plays; when a playlist is playing it's also put into that playlist
     * after the current song (unless already in it).
     */
    fun jumpToSong(item: PlayItem) {
        if (!readable(item)) { encryptedNote(); return }
        if (nasOff(item)) { nasOfflineToast(); return }                // never a NAS item while the NAS can't be used (19:35)
        val s = _state.value
        // Another player's kind (2026-12-06: a song played from search while the radio played took all the stations into
        // the songs queue): that player's own kept queue, with this song after its place, and the song starts.
        if (otherKind(item)) { playInOwnQueue(item); return }
        sessionManualChoice()
        if (s.queue.none { qKey(it) == qKey(item) }) session(null, listOf(item))
        val at = s.queue.indexOfFirst { qKey(it) == qKey(item) }
        if (at >= 0) { startItem(at, -1); return }
        if (s.item == null) { playQueue(listOf(item), 0, Origin("single")); return }
        val pos = (s.index + 1).coerceIn(0, s.queue.size)
        val q = s.queue.toMutableList().also { it.add(pos, item) }
        orderedQueue?.let { o ->
            val cur = s.queue.getOrNull(s.index)
            val oi = o.indexOfFirst { it === cur }
            orderedQueue = o.toMutableList().also { it.add(if (oi >= 0) oi + 1 else it.size, item) }
        }
        _state.value = s.copy(queue = q)
        if (s.origin.kind == "playlist" && s.origin.playlistId.isNotEmpty()) {
            val cur = s.item
            store.update { st -> st.copy(playlists = st.playlists.map { pl ->
                if (pl.id != s.origin.playlistId) pl else {
                    val e = app.prj007.sources.library.MusicLibrary.toPlEntry(item)
                    if (pl.items.any { it.key == e.key }) pl else {
                        val ci = pl.items.indexOfFirst { it.uri == cur.uri && it.startMs == cur.startMs }
                        pl.copy(items = pl.items.toMutableList().also { it.add(if (ci >= 0) ci + 1 else it.size, e) })
                    }
                }
            }) }
        }
        startItem(pos, -1)
    }

    /**
     * With two or more items, ⏭ / ⏮ and the queue going round never land on the item playing (19:15) — also when the same
     * file is in the queue more than once: from [i] on, in direction [dir], the first item that is another file.
     * Only the same file everywhere: [i] as it is.
     */
    internal fun otherThanCurrent(s: PlayerState, i: Int, dir: Int): Int {
        val q = s.queue; val cur = s.item ?: return i
        if (q.size < 2 || i !in q.indices) return i
        var j = i
        repeat(q.size) {
            val c = q[j]
            if (j != s.index && (c.uri != cur.uri || c.startMs != cur.startMs)) return j
            j = ((j + dir) % q.size + q.size) % q.size
        }
        return i
    }

    fun next(): Boolean {
        sessionManualChoice()
        val s = _state.value
        val n = (nextIndex(s, manual = true) ?: return false).let { if (s.item?.isRadio == true) it else otherThanCurrent(_state.value, it, 1) }
        // A video kept in the queue whose NAS can't be reached now (19:41 / 19:42): the pop-up, and on to the next item that
        // can be played (a phone video); none: the video playing stays.
        _state.value.queue.getOrNull(n)?.let { t -> if (!t.isRadio && nasOff(t)) {
            nasBlockedNote(t)
            val u = usableFrom(_state.value, n + 1, 1) ?: return false
            startItem(u, -1); return true
        } }
        startItem(n, -1); return true
    }

    fun prev() {
        sessionManualChoice()
        val s = _state.value
        val item = s.item ?: return
        // Radio: previous station (round), never "back to the start".
        if (item.isRadio) { if (s.queue.size > 1) startItem(if (s.index <= 0) s.queue.size - 1 else s.index - 1, -1); return }
        // Videos (19:18: the circling is for songs and radio): as before — back to the start after 4 s, or on the first one.
        if (!item.isMusic) {
            if (eTime > 4000 || s.index <= 0) { seekTo(if (item.startMs >= 0) item.startMs else 0); return }
            s.queue.getOrNull(s.index - 1)?.let { t -> if (nasOff(t)) {
                nasBlockedNote(t)
                usableFrom(s, s.index - 2, -1)?.let { startItem(it, -1) }            // the previous one that can be played
                return
            } }
            startItem(s.index - 1, -1); return
        }
        // The queue circles (2026-11-22 19:13): ⏮ always goes to the item before, from the first to the last.
        if (s.queue.size <= 1) { seekTo(if (item.startMs >= 0) item.startMs else 0); return }
        startItem(otherThanCurrent(s, if (s.index <= 0) s.queue.size - 1 else s.index - 1, -1), -1)
    }

    internal fun nextIndex(s: PlayerState, manual: Boolean): Int? {
        // The queue is never used up (19:13): after the last item comes the first — by ⏭ and at the end of the last item —
        // so a listening session circles round the queue; Repeat one still repeats the item.
        // Songs only (19:18): videos don't go round (a series doesn't start over by itself); Repeat one still repeats.
        // Three states (2026-11-30 17:14): One · All · Off ("stop": the list ends after its last item; ⏭ on the last
        // item still goes round). Older saved "off" / "all" = All, as before.
        val set = store.current.settings.repeat
        val repeat = if (set == "one") "one" else if (set == "stop" && !manual) "off" else if (s.item?.isMusic == true) "all" else "off"
        if (!manual && repeat == "one") return s.index
        // Radio stations: next one in the list, round.
        if (manual && s.item?.isRadio == true && s.queue.size > 1) return (s.index + 1) % s.queue.size
        return when {
            s.index + 1 < s.queue.size -> s.index + 1
            // Random (19:15: random stays random): past the last item a fresh random order for the next round, not the
            // queue's first item again (and not starting with the item that just ended).
            repeat == "all" && store.current.settings.shuffle && s.queue.size > 1 && !isVideo(s.item) -> {
                val last = s.queue.getOrNull(s.index)
                var q = (orderedQueue ?: s.queue).shuffled()
                // Never the item just heard again (19:15), also when it's in the queue twice: the new round starts with
                // the first item that is another file.
                val k = q.indexOfFirst { it.uri != last?.uri || it.startMs != last.startMs }
                if (k > 0) q = q.drop(k) + q.take(k)
                _state.value = _state.value.copy(queue = q)
                0
            }
            // Sequential: round to the first item. A single song isn't looped (it ends; Repeat one loops it).
            repeat == "all" && s.queue.size > 1 -> 0
            else -> null
        }
    }

    // ---------- playback ----------

    /** When playing was last asked for (a start, play, resume): the internet stays allowed meanwhile (NetGuard.quietNow). */
    @Volatile private var playAskedAt = 0L
    /** Something needs the player's watches looking closely (2026-12-09, [Idle]): playing or about to, paused by a call,
     *  a sleep timer or its fade, a station reconnecting or just paused (its stream to close), a parked stream. */
    fun watchNeeded(): Boolean {
        val s = _state.value
        return s.isPlaying || startingNow() || callPaused || callOverride || sleepClosing || stopping ||
            s.sleepUntil > 0 || s.sleepSongs > 0 || s.sleepEndOfTrack || radioPausedAt > 0 || parkedAt >= 0 ||
            (s.item?.isRadio == true && !s.userPaused && s.error.isNotEmpty()) || crossOrJoinBusy()
    }
    private fun crossOrJoinBusy(): Boolean = fadeOut != null || plan != null
    /** Playback starting / wanted again (also from a headset or the notification with the screen off): the watches look now. */
    private val idleKicker = bg.launch {
        _state.map { it.isPlaying || (it.item != null && !it.userPaused) || it.error.isNotEmpty() }.distinctUntilChanged()
            .collect { if (it) Idle.kick() }
    }

    fun startingNow(): Boolean {
        val s = _state.value
        return s.item != null && !s.userPaused && System.currentTimeMillis() - playAskedAt < 20_000
    }

    internal fun startItem(i0: Int, startAt: Long) {
        playAskedAt = System.currentTimeMillis(); parkedAt = -1L
        // Gapless / crossfade: the next song may already be sounding (checked below against the item really started).
        val ho = handoff; handoff = null; joinHold = false
        if (ho == null) { finishFade(); cancelPlan() }
        gapItem = null; gapUrl = null
        if (BatteryGuard.blocked()) return              // battery 10 % or less: nothing is played
        // An unreadable file still in a queue (from before 1.89): taken out, and the next one plays instead (01:08).
        run {
            val st = _state.value
            val q = st.queue
            if (q.isNotEmpty() && q.any { !readable(it) }) {
                val target = q.getOrNull(i0)
                val clean = q.filter { readable(it) }
                orderedQueue = orderedQueue?.filter { readable(it) }
                fullList = fullList.filter { readable(it) }
                if (clean.isEmpty()) { _state.value = st.copy(queue = emptyList(), index = -1); stop(); encryptedNote(); return }
                val ni = target?.let { t -> clean.indexOf(t).takeIf { it >= 0 } } ?: q.take(i0 + 1).count { readable(it) }.coerceAtMost(clean.size - 1)
                val curIdx = st.item?.let { c -> clean.indexOf(c) } ?: -1
                _state.value = st.copy(queue = clean, index = curIdx)
                if (target != null && !readable(target)) encryptedNote()
                return startItem(ni, if (target != null && readable(target)) startAt else -1)
            }
        }
        toneLeaving()                                   // loudness / treble changed during the last song: kept with it
        saveProgress()
        // ReplayGain values waiting for a file the player had open: written now that it moves on.
        app.prj007.sources.replaygain.RgScanner.flushPendingSoon(context)
        // A network file that isn't indexed yet: its folder is indexed now (08:19), in the background.
        _state.value.queue.getOrNull(i0)?.let { try { app.prj007.sources.library.NetIndex.onPlayed(it) } catch (_: Exception) {} }
        var i = i0
        // Today's list: the song being left was heard whole, or skipped (then it's taken out).
        _state.value.let { pv -> if (pv.item != null && pv.queue.getOrNull(i0) !== pv.item) sessionLeaving(pv.item, pv.time, pv.length) }
        // Songs from a place the user chose to skip: passed over without trying.
        if (skippedPlaces.isNotEmpty()) {
            val q = _state.value.queue
            if (q.getOrNull(i)?.let { placeOf(it) in skippedPlaces } == true) {
                val n = (i + 1 until q.size).firstOrNull { placeOf(q[it]) !in skippedPlaces }
                if (n == null) { stop(); return }
                i = n
            }
        }
        // The same song is on the phone too (same artist, album, title): the phone file is played instead.
        // (The phone's song list is read once in the background the first time a network song plays.)
        if (app.prj007.ui.SongsCache.phone == null && _state.value.queue.getOrNull(i)?.let { !app.prj007.sources.library.NetIndex.isLocal(it) } == true)
            bg.launch(kotlinx.coroutines.Dispatchers.IO) { try { app.prj007.ui.SongsCache.loadPhone(context) } catch (_: Exception) {} }
        _state.value.queue.getOrNull(i)?.let { q ->
            app.prj007.ui.SongsCache.localTwin(q)?.let { local ->
                _state.value = _state.value.copy(queue = _state.value.queue.toMutableList().also { it[i] = local })
            }
        }
        val s0 = _state.value
        val item = s0.queue.getOrNull(i) ?: return
        session(item, emptyList())
        loadPictureForFile(item)
        try { fillSeries(item, s0.origin) } catch (_: Throwable) {}            // an episode alone: its series around it (15:52)
        if (netRetryUri != item.uri) netRetries = 0
        // No Wi-Fi and mobile data not allowed yet: what needs internet waits for "Use NAS" on the player.
        if (item.isRadio) NetGuard.radioStarted(item)
        // Radio isn't NAS: it never waits for "Use NAS" (mobile data for radio follows its own Wi-Fi / mobile rules).
        if (!item.isRadio && !app.prj007.sources.net.VpnLink.ignored(item.uri) &&
            (app.prj007.sources.net.VpnLink.waitsForUse(item.uri) || NetGuard.blocked() && NetGuard.needsInternet(item.uri))) {
            stopping = true; eStop(); main.postDelayed({ stopping = false }, 300)
            _state.value = s0.copy(item = item, index = i, isPlaying = false, time = 0, length = item.durationMs, ended = false,
                metaArtist = item.artist, metaAlbum = item.album, artworkUrl = item.artwork, rgInfo = "",
                error = "${NetGuard.BLOCKED} away from home or on mobile data, network songs play after you press it")
            endHandled = true
            return
        }
        // "Not this session" (no VPN away from home): network songs are skipped at once.
        if (app.prj007.sources.net.VpnLink.ignored(item.uri)) {
            stopping = true; eStop(); main.postDelayed({ stopping = false }, 300)
            _state.value = s0.copy(item = item, index = i, isPlaying = false, time = 0, length = item.durationMs, ended = false,
                metaArtist = item.artist, metaAlbum = item.album, artworkUrl = item.artwork, rgInfo = "",
                error = "Skipped ${item.title}: network songs off for this session")
            endHandled = false
            if (s0.queue.all { app.prj007.sources.net.VpnLink.ignored(it.uri) }) return       // nothing else to play
            main.postDelayed({ if (_state.value.item === item && !endHandled) handleEnd(_state.value) }, 200)
            return
        }
        // Everything on engine007 (2026-12-10): the item's address (phone file, the app's SMB / SFTP bridges, Plex …).
        val m3Url: String = try { m3UrlFor(item) } catch (e: Exception) {
            // The file can't be opened at all (gone, moved, phone permission lost…): say so and go on with the next one,
            // instead of the queue silently stopping on the song before.
            stopping = true; eStop(); main.postDelayed({ stopping = false }, 500)
            _state.value = s0.copy(item = item, index = i, isPlaying = false, time = 0, length = item.durationMs, ended = false,
                metaArtist = item.artist, metaAlbum = item.album, artworkUrl = item.artwork, rgInfo = "",
                error = "Can't open ${item.title}: ${e.message ?: e.javaClass.simpleName}")
            endHandled = false
            failsInRow++
            if (failsInRow < 5) main.postDelayed({ if (_state.value.item === item && !endHandled) handleEnd(_state.value) }, 1_000)
                        else askAfterFails(item)
            return
        }
        // In a list: a file that isn't there (moved, deleted) or whose network place can't be reached within 2 s
        // is skipped, instead of the player waiting on it.
        probeJob?.cancel()
        if (s0.queue.size > 1 && !item.isRadio) probeJob = bg.launch {
            val ok = kotlinx.coroutines.withTimeoutOrNull(6_000) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { reachable(item) }
            }
            if (ok == true) return@launch
            // 2026-11-28 08:35 (request 35): a slow answer is no reason to skip — a busy NAS answers late, and with the
            // 8 s network buffer a song doesn't start within 2 s anyway. Only a file that is surely not there is skipped;
            // a slow one is left to play (a real read failure is retried silently, then skipped, by the error handling).
            if (ok == null) { ServerLog.log("player", "skip", item.uri.substringBefore("://"), "", true, "${item.title}: the server answers slowly — not skipped", item.uri); return@launch }
            if (_state.value.item !== item || endHandled || stopping) return@launch
            if (lastTick > 0 && _state.value.isPlaying) return@launch          // it started meanwhile: keep it
            ServerLog.log("player", "skip", item.uri.substringBefore("://"), "", false,
                "Skipped ${item.title}: ${if (ok == null) "not reached within 2 s" else "not found"}", item.uri)
            _state.value = _state.value.copy(error = "Skipped ${item.title}: ${if (ok == null) "not reachable" else "not found"}")
            failsInRow++
            if (failsInRow < 5) handleEnd(_state.value)
            else askAfterFails(item)
        }
        // Already sounding on engine007 (gapless hand-over, crossfade under way): not opened again.
        val joined = ho != null && !item.isRadio && ho.uri == item.uri && startAt < 0 && m3Active
        if (ho != null && !joined) { finishFade(); cancelPlan() }
        stopping = true                      // the "stopped" of the old media isn't the end of a song
        // (2026-11-28 09:39: closing the old network item on another thread first — 1.96–1.98 — is taken back: the error
        // log showed the app's own sound output losing the sound after song changes since then ("libVLC delivered no
        // sound to the app" → switched to libVLC's output). The old item is closed by setMedia here again, as before.)
        m3Active = true
        offsetsApplied = false
        // Resume where you left off: videos only. Songs always start from the beginning (user rule),
        // also when they come round again in the queue.
        val resume = if (startAt >= 0) startAt else if (!item.isRadio && !item.isMusic && store.current.settings.resume && item.startMs < 0)
            store.current.recent.firstOrNull { it.uri == item.uri }?.position ?: -1 else -1
        pendingSeek = resume
        // Every item starts at normal speed (a video watched at 1.5× must not make the next song play fast).
        try { if (kotlin.math.abs(eRate - 1f) > 0.001f) eSetRate(1f) } catch (_: Throwable) {}
        _state.value = s0.copy(item = item, index = i, isPlaying = false, time = 0, length = item.durationMs, videoW = 0, videoH = 0,
            audioTracks = emptyList(), spuTracks = emptyList(), audioDelayMs = 0, spuDelayMs = 0, rate = 1f, nowPlaying = "",
            metaArtist = item.artist, metaAlbum = item.album, artworkUrl = if (artBanned(item, item.artwork)) "" else item.artwork, buffering = 0f, error = "", ended = false,
            rgInfo = "", userPaused = false, songOver = false)
        // Loudness / treble: the song's (station's) own values at once, else the last ones; videos: none.
        val tone = if (item.isMusic || item.isRadio) toneFor(item) else Triple(0f, 0f, false)
        _state.value = _state.value.copy(loudDb = tone.first, trebleDb = tone.second, toneSaved = tone.third,
            radioPreDb = when {
                item.isRadio -> ToneStore.getPreOn(item.uri, outName()) ?: ToneStore.getPre(item.uri) ?: store.current.settings.radioPreLast
                item.isMusic -> ToneStore.getPreOn(item.uri, outName()) ?: ToneStore.getPre(item.uri) ?: store.current.settings.songPreLast
                else -> 0f
            })
        loadReplayGain(item, _state.value)
        // No picture in the file: looked up here too (folder, pictures store, online), so the notification and lock
        // screen get it even while the app is in the background.
        // Plex: the album picture from the server (kept on the phone), for the player, notification and lock screen.
        if (item.uri.startsWith("plex://")) bg.launch {
            val f = app.prj007.sources.plex.Plex.thumbFile(item.artwork)
            if (f != null && _state.value.item === item) _state.value = _state.value.copy(artworkUrl = f.absolutePath)
        } else if (item.isMusic && (artBanned(item, item.artwork) || !item.artwork.startsWith("/") && !item.artwork.startsWith("file://") && !item.artwork.startsWith("content://"))) bg.launch {
            val r = try { app.prj007.sources.media.CoverArt.forPlayer(context, item, item.artist, item.album, store.current.settings.coverDownload) } catch (_: Exception) { null }
            if (r?.bitmap != null) useDownloadedArtwork(item, "mem:" + item.uri)
        }
        // The sound is taken first (another app playing is paused by Android), then the volume reset — so the other app's
        // last moment isn't played at the start volume (2026-11-23 01:04).
        // A queue brought back paused ("Load", the app opened): no sound now — so no audio focus taken from other apps and
        // no volume reset yet (both at the first play, 2026-12-08 17:27).
        if (!startPaused) am.requestAudioFocus(focusRequest)
        volumeAfterIdle()
        volumeAfterVideo(item)
        radioSoundAt = System.currentTimeMillis() + 15_000           // a station gets 15 s to connect before the 20 s rule
        endHandled = false; lastTick = 0L; netOpenAt = System.currentTimeMillis(); netNoSoundSince = 0L
        if (joined) {
            // The new song's own length and place at once (22:31), and "playing" (the volume rules) as at a start.
            if (m3.length > 0) m3cb.m3Length(m3.length)
            m3cb.m3Time(m3.time)
            if (m3.isPlaying) m3cb.m3Playing()
            pendingSeek = -1
        } else {
            m3.setBits(store.current.settings.m3Bits)
            val video = !item.isMusic && !item.isRadio
            if (video) prepareVideo(item) else { videoOutTo(null); subTrack = null; embeddedCue = ""; showSubs() }
            // Loaded paused: engine007 opens it without playing — not a moment of sound.
            val play = !startPaused
            if (item.isRadio) m3.openRadio(m3Url, play)
            else m3.open(m3Url, pendingSeek.coerceAtLeast(0), play, video, item.startMs, item.endMs)
            pendingSeek = -1
            if (!play) { startPaused = false; appVolOut(if (sleepClosing) 0f else appVolume * fadeK) }
        }
        main.postDelayed({ stopping = false }, 500)
        applySoundChain()
        startService()
    }

    /** The album a song belongs to, for the per-album ReplayGain choice: album title + its folder. */
    fun albumKey(item: PlayItem): String = item.album.trim().lowercase() + "|" + item.folderKey.ifEmpty { item.uri.substringBeforeLast('/') }

    /** Album or song (track) gain for this song's whole album, as picked with the RG button. */
    fun setAlbumRgChoice(item: PlayItem, choice: String) {
        val k = albumKey(item)
        store.update { it.copy(settings = it.settings.copy(rgChoices = it.settings.rgChoices + (k to choice))) }
    }

    fun albumRgChoice(item: PlayItem): String? = store.current.settings.rgChoices[albumKey(item)]

    /**
     * A mixed list: the songs playing come from more than one album (a mixed playlist, a Songs-list selection, a
     * queue built from several places). Then track gain is always used — no question. A complete album / a folder
     * of one album is not mixed: there the album gain (or your choice for that album) applies.
     */
    fun listIsMixed(s: PlayerState = _state.value): Boolean =
        // Same album = same album tag (a 2-CD album in CD1 / CD2 folders stays one album); no tag → its folder.
        s.queue.filter { it.isMusic }.map { it.album.trim().lowercase().ifEmpty { "folder:" + it.folderKey } }.distinct().size > 1

    /** Track gain has priority: mixed lists always track; one album → the choice made for it, else album. */
    internal fun rgModeFor(s: PlayerState): String = when {
        // The RGain button's Track / Album is used as chosen (2026-11-30 15:33).
        store.current.settings.rgMode == "track" -> "track"
        store.current.settings.rgMode == "album" -> "album"
        listIsMixed(s) -> "track"
        else -> s.item?.let { albumRgChoice(it) } ?: when (store.current.settings.rgMode) {
            "track" -> "track"; "album" -> "album"
            else -> if (store.current.settings.shuffle) "track" else "album"
        }
    }

    /** A phone file's real path, when Android gives one and it can be read; null otherwise. */
    /** The phone path of a video, for the in-app subtitle browser (null for network items or without a real path). */
    fun phonePathOf(item: PlayItem): String? = phonePath(item)
    private fun phonePath(item: PlayItem): String? = try {
        app.prj007.sources.library.PhysicalPath.of(context, item).takeIf { it.startsWith("/") && java.io.File(it).canRead() }
    } catch (_: Exception) { null }

    /** "SD card not available" when the file is on a removable card that isn't mounted. */
    private fun cardMissing(item: PlayItem): Boolean {
        val p = try { app.prj007.sources.library.PhysicalPath.of(context, item) } catch (_: Exception) { return false }
        val m = Regex("^/storage/([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})/").find(p) ?: return false
        val sm = context.getSystemService(android.os.storage.StorageManager::class.java)
        val mounted = try { sm.storageVolumes.any { it.uuid.equals(m.groupValues[1], true) && it.state == android.os.Environment.MEDIA_MOUNTED } } catch (_: Exception) { true }
        return !mounted
    }

    /**
     * A video about to open on engine007 (2026-12-10, replaces libVLC's media options): its decoder (FFmpeg first when
     * chosen or learnt for it), its rotation and colour (the video view), its picture format, and the subtitle files
     * next to it / in subfolders (added as choices, the preferred language switched on).
     */
    private fun prepareVideo(item: PlayItem) {
        val ps = store.current.settings
        // Settings → Video → Decoding: automatic (the phone's decoder, FFmpeg when it can't), hardware only, software only.
        val decSet = VideoAuto.manualDecoder(item.uri).ifEmpty { ps.videoDecoder }
        val sw = decSet == "sw" || (decSet == "auto" && VideoAuto.software(item.uri))
        decoderNow = if (sw) "sw" else "hw"
        m3.setSoftwareVideo(sw)
        readFileRotation(item)
        // Every video starts in Fit (2026-11-21 16:25) unless a format was kept for it; a reopen keeps the one chosen.
        if (item.uri != scaleFor) {
            scale = VideoAuto.str(item.uri, "scale").takeIf { it.isNotEmpty() }?.let { n -> ScaleType.entries.firstOrNull { it.name == n } } ?: ScaleType.SURFACE_BEST_FIT
        }
        scaleFor = item.uri
        tracksRestored = false; audioRestored = false; spuRestored = false
        rawVideoW = 0; rawVideoH = 0; videoPar = 1f
        subFiles.clear(); subTrack = null; embeddedCue = ""; synchronized(embeddedSeen) { embeddedSeen.clear() }
        // Hue / saturation / bright areas and the Rotate button: the TextureView (turnable, colourable) when needed.
        pictureFilterOn = !pictureNeutral(ps.pictureHue, ps.pictureSat) || ps.pictureHighlights > 0.01f
        videoRot = (VideoAuto.int(item.uri, "rot") ?: 0).let { ((it % 360) + 360) % 360 }
        rotNow.value = videoRot
        attachedLayout?.let { v ->
            v.scale = scale
            v.useTexture(videoRot != 0 || pictureFilterOn)
            val (c, b, g) = highlightTone(ps.pictureHighlights)
            v.setColour(pictureFilterOn, ps.pictureHue, ps.pictureSat, c, b, g)
            v.subs.style = store.current.subStyle
        }
        videoOutTo(attachedLayout?.active)
        showSubs()
        // Subtitle files named after the video (network videos: copied by the app; Plex: from the server), the preferred
        // language switched on, the rest as choices.
        val netVideo = item.uri.startsWith("smb://") || item.uri.startsWith("http") || item.uri.startsWith("plex://") || item.uri.startsWith("sftp://")
        bg.launch {
            val refs = try { app.prj007.sources.media.SubtitleFiles.findSidecars(context, item) } catch (_: Exception) { emptyList() }
            refs.forEachIndexed { i, r -> if (_state.value.item?.uri == item.uri) addSubtitleFile(Uri.fromFile(r.local), select = i == 0) }
            // Phone videos: the same-name subtitle next to the file.
            if (!netVideo && refs.isEmpty()) {
                val pp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { phonePath(item) }
                if (pp != null) {
                    val base = pp.substringBeforeLast('.')
                    val same = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        listOf("srt", "vtt", "ass", "ssa", "sub").map { java.io.File("$base.$it") }.filter { it.isFile && it.canRead() }
                    }
                    same.forEachIndexed { i, f -> if (_state.value.item?.uri == item.uri) addSubtitleFile(Uri.fromFile(f), select = i == 0) }
                }
            }
        }
        // The next episode's subtitle from where the last one was picked by hand in this app run (369), put on, then
        // auto synced by itself — a whole season played without a tap.
        if (app.prj007.sources.media.SubtitleFiles.sessionPick != null) bg.launch {
            val f = try { app.prj007.sources.media.SubtitleFiles.fromSessionPick(context, item) } catch (_: Exception) { null }
            if (_state.value.item?.uri != item.uri) return@launch
            val p = app.prj007.sources.media.SubtitleFiles.sessionPick
            if (f == null) { sLog("session", "no subtitle for this episode where the last one was picked (${p?.zip?.name ?: Uri.decode(p?.folder ?: "").trimEnd('/').substringAfterLast('/')})"); return@launch }
            addSubtitleFile(Uri.fromFile(f), keep = true)
            autoAfterLoad = item.uri + "|" + f.name
            sLog("session", "\"${f.name}\" put on by itself, from where the last one was picked" + (p?.zip?.let { " (${it.name})" } ?: ""))
            try { app.prj007.ui.ShortNote.show("Subtitles on: ${f.name} — from where you picked the last one") } catch (_: Exception) {}
        }
        // Subtitles one subfolder level down (2026-11-21 21:11, e.g. "Movie/Subs/2_English.srt"): choices, not switched on.
        bg.launch {
            val pp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { if (netVideo) null else phonePath(item) }
            val found = try { app.prj007.sources.media.SubtitleFiles.findInSubfolders(context, item, pp) } catch (_: Exception) { emptyList() }
            for (r in found) { if (_state.value.item?.uri != item.uri) break; addSubtitleFile(Uri.fromFile(r.local), select = false) }
        }
    }

    /** Where engine007 draws the picture (null: nowhere — songs, radio, the video screen closed). */
    private fun videoOutTo(v: android.view.View?) { if (m3Made) m3.setVideoOut(v) }

    /** The subtitle look in Settings changed: the video view shows it at once (engine007 draws subtitles itself). */
    fun styleChanged(): Boolean = attachedLayout?.subs?.style?.let { it != store.current.subStyle } ?: false

    fun applyStyle() {
        attachedLayout?.subs?.style = store.current.subStyle
    }

    fun togglePause() {
        // Play asked for (headset, Bluetooth button) with nothing loaded yet: the kept queue first (see App.onCreate).
        if (_state.value.item == null) { try { QueueKeeper.restore(this) } catch (_: Exception) {}; if (_state.value.item == null) return }
        if (eIsPlaying) { _state.value = _state.value.copy(userPaused = true); ePause() }
        else { if (BatteryGuard.blocked()) return; playAskedAt = System.currentTimeMillis(); if (parkedAt >= 0) { _state.value = _state.value.copy(userPaused = false); unpark(); return }; if (radioFresh()) { _state.value = _state.value.copy(userPaused = false); return }; callPaused = false; callOverride = inCallMode(); am.requestAudioFocus(focusRequest); volumeAfterIdle(); _state.value = _state.value.copy(userPaused = false); freshOutputBeforePlay(); ePlay() }
    }
    fun resume() {
        // 2026-12-18: nothing loaded but a queue kept (its item was on a NAS that couldn't be used): the item is opened
        // now when it can be, else "NAS offline" — songs and videos alike (Play did nothing).
        _state.value.let { s -> if (s.item == null && s.index in s.queue.indices && !s.queue[s.index].isRadio) {
            if (nasOff(s.queue[s.index])) { nasOfflineToast(); pruneNas() } else startItem(s.index, -1)
            return
        } }
        resumeLoaded()
    }
    private fun resumeLoaded() { playAskedAt = System.currentTimeMillis(); callPaused = false; callOverride = inCallMode(); if (!BatteryGuard.blocked(silent = true) && parkedAt >= 0) { _state.value = _state.value.copy(userPaused = false); unpark(); return }; if (!BatteryGuard.blocked(silent = true) && radioFresh()) { _state.value = _state.value.copy(userPaused = false); return }; if (!eIsPlaying && _state.value.item != null && !BatteryGuard.blocked()) { am.requestAudioFocus(focusRequest); volumeAfterIdle(); _state.value = _state.value.copy(userPaused = false); freshOutputBeforePlay(); ePlay() } }
    fun pause() { callPaused = false; if (eIsPlaying) { _state.value = _state.value.copy(userPaused = true); ePause() } }
    /**
     * Set when the sleep timer closed the player. Kept across the app being closed, so the pop-up shows when the app
     * is opened next; cleared when seen.
     */
    private val sleepPrefs get() = context.getSharedPreferences("sleep", Context.MODE_PRIVATE)
    /** The low start volume pop-up's text (302); "" = none. */
    val startVolNote = kotlinx.coroutines.flow.MutableStateFlow("")
    val sleptAt = kotlinx.coroutines.flow.MutableStateFlow(try { sleepPrefs.getLong("at", 0L) } catch (_: Exception) { 0L })
    fun sleepSeen() { sleptAt.value = 0L; try { sleepPrefs.edit().remove("at").apply() } catch (_: Exception) {} }

    /**
     * Sleep time is up (request 291, 2026-12-13 21:44: "on sleep timer don't execute exit anymore, just stop playing on any
     * of the players"): silence first (nothing still in the sound buffers is heard at full volume), then playback pauses —
     * songs, radio or video; the app stays open. A timed sleep pauses where it is; a sleep at the end of a song / after N
     * songs ([atEnd]) loads the next item paused, ready to go on. The sleep setting is cleared; the volume comes back once
     * paused (the fade ticker), so Play later sounds as usual. On charge with the app's clock as screen saver, the screen
     * saver starts (as with 265), the app left open behind it. A notification and the pop-up say so.
     */
    internal fun sleepStop(atEnd: Boolean = false) {
        val now = System.currentTimeMillis()
        // The setting "When the sleep timer ends" (292): Exit the app, as before 291.
        val exit = store.current.settings.sleepAction == "exit"
        sleptAt.value = now
        try { sleepPrefs.edit().putLong("at", now).putBoolean("exit", exit).commit() } catch (_: Exception) {}
        sleepClosing = true; fadeLocked = true
        fadeK = 0f; appVolOut(0f); try { eSetVolume(0) } catch (_: Exception) {}
        if (!atEnd || exit) try { ePause() } catch (_: Exception) {}
        if (exit) {
            sleepNotice(now, "Player closed by sleep timer at ")
            main.postDelayed({ app.prj007.ui.exitApp(keepNotice = true, keepSaver = true) }, 250)
            return
        }
        _state.value = _state.value.copy(userPaused = true, sleepUntil = 0, sleepEndOfTrack = false, sleepSongs = 0)
        if (atEnd) {
            val n = nextIndex(_state.value, manual = false) ?: _state.value.queue.indices.firstOrNull()
            if (n != null) { startPaused = true; main.post { startItem(n, -1) } }
        }
        val t = sleepNotice(now, "Playback stopped by sleep timer at ")
        ServerLog.log("player", "sleep", "", "", true, "Sleep timer: playback stopped at $t (the app stays open)")
        // Released once paused: the ticker then brings the volume back (nothing plays meanwhile).
        main.postDelayed({ sleepClosing = false; fadeLocked = false }, 1500)
        // 296 (2026-12-13 23:13 / 23:14): "Stop playing" on charge — the player's full-screen clock (the song / station
        // name gliding beside it) opens and keeps the screen on; on battery the screen times out as usual. ("Exit the
        // app" uses the clock screen saver instead.)
        main.postDelayed({
            try {
                val a = app.prj007.App.instance
                val act = app.prj007.MainActivity.instance
                val front = act?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) == true
                if (charging(a) && front) {
                    clockFullAsk.value = now
                    ServerLog.log("player", "sleep", "", "", true, "Sleep timer on charge: the full-screen clock is shown, the screen kept on")
                }
            } catch (_: Exception) {}
        }, 300)
    }

    /** Asks the screen to open the full-screen clock (296): the time asked, 0 = nothing asked. */
    val clockFullAsk = MutableStateFlow(0L)
    private fun charging(ctx: Context): Boolean = try {
        (ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    } catch (_: Exception) { false }

    /** The sleep timer's notification: [text] + the time; the time back. */
    private fun sleepNotice(now: Long, text: String): String {
        val t = app.prj007.util.Fmt.at("HH:mm", now)
        try {
            val nm = context.getSystemService(android.app.NotificationManager::class.java)
            // Low importance (2026-12-12): no screen wake for it, so the screen saver isn't ended by its own notice.
            nm.createNotificationChannel(android.app.NotificationChannel("sleep_low", "Sleep timer", android.app.NotificationManager.IMPORTANCE_LOW).apply { setSound(null, null); enableVibration(false) })
            try { nm.deleteNotificationChannel("sleep_quiet") } catch (_: Exception) {}
            nm.notify(7301, android.app.Notification.Builder(context, "sleep_low").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Sleep").setContentText(text + t).setAutoCancel(true).build())
        } catch (_: Exception) {}
        return t
    }
    /** The last sleep closed the app (292's "Exit the app") rather than only stopping playback. */
    fun sleepExited(): Boolean = try { sleepPrefs.getBoolean("exit", false) } catch (_: Exception) { false }

    fun stop() {
        toneLeaving()
        stopping = true; endHandled = true
        app.prj007.sources.replaygain.RgScanner.flushPendingSoon(context)
        saveProgress()
        syncPicture()
        eStop()
        videoOutTo(null)
        am.abandonAudioFocusRequest(focusRequest)
        _state.value = PlayerState()
        context.stopService(Intent(context, PlaybackService::class.java))
    }

    fun seekTo(ms: Long) {
        val t = ms.coerceAtLeast(0)
        eSetTime(t)
        _state.value = _state.value.copy(time = t)   // the bar shows the new place at once
    }

    /**
     * Seek bar: [f] = 0…1 of the playing item (a .cue track counts from its own start).
     * Worked out from the player right now, not from values remembered when the screen was drawn:
     * those could still be 0 when the song's length wasn't known yet, so every jump went nowhere.
     */
    fun seekFraction(f: Float) {
        val s = _state.value
        val item = s.item ?: return
        val base = if (item.startMs > 0) item.startMs else 0
        val len = if (item.endMs > 0) item.endMs - item.startMs else if (eLength > 0) eLength else s.length
        val frac = f.coerceIn(0f, 1f)
        if (len > 0) seekTo(base + (frac * len).toLong().coerceAtMost(len - 500).coerceAtLeast(0))
        else eSetPosition(frac)
    }
    fun seekBy(ms: Long) { eSetTime((eTime + ms).coerceIn(0, if (eLength > 0) eLength else Long.MAX_VALUE)) }
    fun setRate(r: Float) { eSetRate(r); _state.value = _state.value.copy(rate = r) }

    // ---------- sound and subtitle tracks (engine007, 2026-12-10) ----------
    // Sound: the tracks engine007 lists (id = place among them), -1 = no sound. Subtitles: -1 = off, the text tracks
    // inside the video (id = place among them), then the subtitle files added (id = SUB_FILE_ID + their place).

    fun selectAudio(id: Int) {
        _state.value = _state.value.copy(audioTrack = id)
        keepTrack("a", id, _state.value.audioTracks)
        if (m3Active) m3.selectAudio(id)
        main.postDelayed({ refreshTracks() }, 300)
    }
    fun selectSpu(id: Int) {
        _state.value = _state.value.copy(spuTrack = id)
        keepTrack("s", id, _state.value.spuTracks)
        applySpu(id)
        main.postDelayed({ refreshTracks() }, 300)
    }
    private fun applySpu(id: Int) {
        subTrack = if (id >= SUB_FILE_ID) subFiles.getOrNull(id - SUB_FILE_ID) else null
        if (m3Active) m3.selectText(if (id in 0 until SUB_FILE_ID) id else -1)
        if (id !in 0 until SUB_FILE_ID) embeddedCue = ""
        showSubs()
    }

    /** The audio / subtitle track chosen by hand is kept for this video file. */
    private fun keepTrack(k: String, id: Int, list: List<Track>) {
        val item = _state.value.item ?: return
        if (item.isMusic || item.isRadio) return
        VideoAuto.setInt(item.uri, "${k}Id", id)
        VideoAuto.setStr(item.uri, "${k}Name", list.firstOrNull { it.id == id }?.name ?: "")
    }

    /** Tracks kept for this file put back once its tracks are known (by name first, then by number). */
    private var tracksRestored = true
    private var audioRestored = true
    private var spuRestored = true
    private fun restoreTracks() {
        if (tracksRestored) { audioRestored = true; spuRestored = true; return }
        val s = _state.value; val item = s.item ?: return
        fun pick(k: String, list: List<Track>): Int? {
            val id = VideoAuto.int(item.uri, "${k}Id") ?: return null
            val name = VideoAuto.str(item.uri, "${k}Name")
            return list.firstOrNull { name.isNotEmpty() && it.name == name }?.id ?: list.firstOrNull { it.id == id }?.id ?: if (id < 0) id else null
        }
        // Each kind once its tracks are listed (subtitle files arrive a moment after the video opens).
        if (!audioRestored && s.audioTracks.any { it.id >= 0 }) { audioRestored = true; pick("a", s.audioTracks)?.let { if (it != s.audioTrack) { _state.value = _state.value.copy(audioTrack = it); m3.selectAudio(it) } } }
        if (!spuRestored && s.spuTracks.any { it.id >= 0 }) {
            val p = pick("s", s.spuTracks)
            if (p != null) { spuRestored = true; if (p != s.spuTrack) { _state.value = _state.value.copy(spuTrack = p); applySpu(p) } }
            else if (VideoAuto.int(item.uri, "sId") == null) spuRestored = true
        }
        if (audioRestored && spuRestored) tracksRestored = true
    }

    /** Subtitle files added to the playing video, and the one shown (null: none, or a track inside the video). */
    private val subFiles = ArrayList<Subs007.Track>()
    private var subTrack: Subs007.Track? = null
    /** The text of the subtitle track inside the video showing now. */
    private var embeddedCue = ""
    /** Lines of the subtitle inside the video already shown, with the time each came (request 318). */
    private val embeddedSeen = ArrayList<Subs007.Cue>()
    /** The subtitle lines to pick from ("Which line did you hear?", request 318): a subtitle file's every line, or the
     *  lines of the one inside the video shown so far. Second: true when they're a file's (all of them). */
    fun subLines(): Pair<List<Subs007.Cue>, Boolean> = subTrack?.let { it.cues to true } ?: (synchronized(embeddedSeen) { embeddedSeen.toList() } to false)
    /** The video's playing time now (ms). */
    fun videoTimeMs(): Long = eTime

    // ---------- automatic subtitle sync (requests 338–342) ----------
    /** What the automatic sync last did, for the Subtitles window ("" = nothing yet). */
    val autoSyncStatus = kotlinx.coroutines.flow.MutableStateFlow("")

    /**
     * The subtitle sync log (2026-12-18, request 362 — "a logging chain for video sync to provide information to you"):
     * Settings → Logs → Subtitle sync, and whole in Collect error logs (subtitle-sync.txt). Every status the Subtitles
     * window shows, plus the numbers behind each step: the video and subtitle opened, the read-ahead's sound, each full
     * check (range, window, offset, score, how far it stood out, speech found), the 10 s fit watch, breaks found / held /
     * searched / released, offsets applied and the map kept for the video. A debugging log.
     */
    internal fun sLog(action: String, msg: String, ok: Boolean = true) {
        try { app.prj007.data.ServerLog.log(SYNC_LOG, action, "", "", ok, msg, _state.value.item?.title ?: "") } catch (_: Exception) {}
    }
    private val syncStatusLog = bg.launch { autoSyncStatus.collect { if (it.isNotEmpty()) sLog("status", it) } }
    private fun mapText(): String = if (autoMap.isEmpty()) "none (${fmtDelay(autoBaseDelay)} throughout)" else
        "from start ${fmtDelay(autoBaseDelay)}; " + autoMap.joinToString("; ") { "${hhmm(it.first)} " + (if (it.second == HIDE) "no subtitles" else fmtDelay(it.second)) }
    private fun f2(x: Double) = "%.2f".format(java.util.Locale.US, x)
    /**
     * A check started by hand (request 353, the full-screen "Auto sync" tile): true from the tap until it gives a result —
     * also when "Auto sync check every" is Off (then that one check, and nothing after it).
     */
    val autoManual = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** The "Auto sync" tile: a full check now (on the sound read ahead, else the last minutes heard; as soon as it plays). */
    fun autoSyncNow(): Boolean {
        if (subTrack == null && !canReadEmbedded()) return false
        autoManual.value = true
        autoNextWall = 0L; autoWatchWall = 0L
        // A tap starts afresh (361): a break being searched (perhaps a song scene taken for one) is dropped with the
        // "no subtitles" it put ahead, then a full check runs — done at the next tick when nothing else is running.
        autoFresh = true
        return true
    }

    /** Short words for the tile: checking… / in sync / +1.20 s / no clear match / check now. */
    fun autoSyncShort(): String {
        if (autoManual.value) return "checking…"
        val st = autoSyncStatus.value
        return when {
            st.isEmpty() -> "check now"
            "in sync" in st -> "in sync"
            "no clear match" in st -> "no match"
            "not enough speech" in st -> "listening…"
            "Break" in st || "break" in st -> "break"
            else -> Regex("[+−-]\\d+[.,]\\d+ s").find(st)?.value ?: "check now"
        }
    }
    private var autoUri = ""
    private var autoNextWall = 0L
    private var autoWatchWall = 0L
    private var autoBusy = false
    /** The Auto sync tile was tapped: drop a held break and the breaks ahead, then a full check (361). */
    @Volatile private var autoFresh = false
    /** A subtitle put on by itself from the session's pick (369): auto sync starts once it's on, for this video. */
    @Volatile private var autoAfterLoad = ""
    /**
     * Each full check's best offset with how far it stood out (2026-12-18, the 18:38 log): one check alone was trusted —
     * a wrong first "sure" (−3.38 s on 47 s of speech, 10.8 s off) then sent the sync chasing breaks. An offset is
     * taken only when it stands out very clearly (6 or more) or two checks agree on it within 0.5 s.
     */
    private val autoVotes = ArrayList<Pair<Long, Double>>()
    /** Strong results (z ≥ 3.2): where in the video (window's middle, ms) which offset — to see a drift (366). */
    private val autoDrift = ArrayList<Pair<Long, Long>>()
    private var scaleChecked: Subs007.Track? = null
    /** Frame-rate stretches a subtitle may have been timed with (video time = subtitle time × k), named. */
    private val SCALES = listOf(23.976 / 25.0 to "23.976 → 25 fps", 24.0 / 25.0 to "24 → 25 fps", 25.0 / 23.976 to "25 → 23.976 fps", 25.0 / 24.0 to "25 → 24 fps")
    private fun scaleName(k: Double) = SCALES.firstOrNull { kotlin.math.abs(it.first - k) < 1e-6 }?.second ?: "×%.5f".format(java.util.Locale.US, k)
    /** The stretch kept for this video and subtitle ("name|k"), 1 when none. */
    private fun keptScale(uri: String, name: String): Double = VideoAuto.str(uri, "subScale").let { v ->
        if (v.substringBeforeLast('|') == name) v.substringAfterLast('|').toDoubleOrNull() ?: 1.0 else 1.0 }
    /** Puts the subtitle in use on with its times stretched by [k] (the track list keeps the same place). */
    private fun useScale(k: Double) {
        val f = subTrack ?: return
        val g = f.scaled(k)
        if (g === f) return
        val i = subFiles.indexOf(f); if (i >= 0) subFiles[i] = g
        subTrack = g
        showSubs()
    }
    /** Breaks taken from the 40 s fit watch: off since the 18:38 log (364). */
    private val autoBreaksFromFit = false
    /** An offset taken for this video by the votes (until then a first one replaces the whole map). */
    private var autoConfirmed = false
    /** The video's first line still to write in the sync log (once its subtitle is known). */
    private var sLogOpen = false
    private var sLogAhead: Boolean? = null
    private var sLogWatch = 0
    private var autoPending: Long? = null
    private var autoEmbedTried = false
    /** The last value set by hand for this video (null: none since it opened). */
    @Volatile private var manualSyncMs: Long? = null
    /** The delay before the first change in [autoMap] (the one the video opened with, or set by hand). */
    private var autoBaseDelay = 0L
    /** The offsets for this video: from which time in it (ms) which delay ([HIDE]: a break, no subtitles) — found ahead
     *  of the picture (request 342) and followed as it gets there; kept for the next viewing. */
    private var autoMap: List<Pair<Long, Long>> = emptyList()
    /** Subtitles not shown now: the picture is inside a break of the map. */
    @Volatile private var autoHeld = false
    /** The analysis is inside a break (at the time it looks at, ahead of the picture when reading ahead). */
    private var vHeld = false
    private var vHeldAt = 0L
    private var vBreakAt = 0L
    private var vPrev = 0L
    private var autoLost = 0
    /** How well the lines fit the speech when in sync, for this video (−1: not known yet). */
    private var autoBaseFit = -1.0
    private var autoTl: AutoSubSync.Timeline? = null
    private var autoTlFor: Subs007.Track? = null
    private var aheadTried = ""
    private val HIDE = Long.MIN_VALUE
    companion object SyncLogKey { const val SYNC_LOG = "subtitle-sync" }

    private fun hhmm(t: Long) = "%d:%02d".format(t / 60000, (t / 1000) % 60)

    private fun saveMap(uri: String) {
        VideoAuto.setStr(uri, "syncMap", autoMap.joinToString(";") { "${it.first}:" + (if (it.second == HIDE) "h" else "${it.second}") })
        // The delay before the map's first change: the one kept for the file is the last applied, not that one.
        VideoAuto.setStr(uri, "syncBase", if (autoMap.isEmpty()) "" else autoBaseDelay.toString())
    }

    /** The delay (or [HIDE]) the map gives at [ms] of the video. */
    private fun offsetAt(ms: Long): Long = autoMap.lastOrNull { it.first <= ms }?.second ?: autoBaseDelay

    /** Replaces the map from [fromMs] on with [entries] and keeps it. */
    private fun mapFrom(uri: String, fromMs: Long, entries: List<Pair<Long, Long>>) {
        autoMap = (autoMap.filter { it.first < fromMs } + entries).sortedBy { it.first }
        saveMap(uri)
    }

    /** Every 100 ms while a video plays (the subtitle tick): reading ahead, the checks, the map followed on screen. */
    private fun autoSyncTick() {
        val item = _state.value.item ?: return
        val mins = store.current.settings.autoSubSyncMin
        val f = subTrack
        val on = (mins > 0 || autoManual.value) && f != null && !item.isMusic && !item.isRadio
        if (item.uri != autoUri) {
            autoUri = item.uri; autoPending = null; manualSyncMs = null; autoBusy = false; autoEmbedTried = false; autoManual.value = false
            autoNextWall = 0L; autoWatchWall = 0L
            autoBaseFit = -1.0; autoHeld = false; vHeld = false; autoLost = 0; autoVotes.clear(); autoConfirmed = false; autoDrift.clear()
            autoBaseDelay = _state.value.spuDelayMs
            SpeechVad.reset(); autoSyncStatus.value = ""
            if (AheadSpeech.uri.isNotEmpty() && AheadSpeech.uri != item.uri) AheadSpeech.stop()
            autoMap = VideoAuto.str(item.uri, "syncMap").split(';').mapNotNull { e ->
                val p = e.split(':')
                val t = p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
                val d = p.getOrNull(1)?.let { if (it == "h") HIDE else it.toLongOrNull() } ?: return@mapNotNull null
                t to d
            }.sortedBy { it.first }
            if (autoMap.isNotEmpty()) VideoAuto.str(item.uri, "syncBase").toLongOrNull()?.let { autoBaseDelay = it }
            sLogOpen = true
        }
        // A subtitle inside the video: read whole first (in the background, request 332), then matched like a file.
        if ((mins > 0 || autoManual.value) && f == null && !item.isMusic && !item.isRadio && !autoEmbedTried && canReadEmbedded()) { autoEmbedTried = true; readEmbeddedSubs() }
        if (f != null && autoAfterLoad == item.uri + "|" + f.name) { autoAfterLoad = ""; autoSyncNow() }
        if (!on || f == null) {
            SpeechVad.on = false
            if (AheadSpeech.uri.isNotEmpty()) AheadSpeech.stop()
            if (autoHeld) { autoHeld = false; showSubs() }
            return
        }
        // The sound read ahead of the picture (request 342); listened to while it plays only when that can't be done.
        val len = _state.value.length
        if (aheadTried != item.uri && len > 60_000L) {
            aheadTried = item.uri
            try { AheadSpeech.start(context, item.uri, m3UrlFor(item), len, m3.audioFormat()?.language ?: "", m3.readFactory) } catch (_: Exception) {}
        }
        // A stretch found earlier for this video and subtitle (366): put on again.
        if (scaleChecked !== f) { scaleChecked = f; keptScale(item.uri, f.name).let { k -> if (kotlin.math.abs(k - f.scale) > 1e-9) { useScale(k); return } } }
        val ahead = AheadSpeech.usable(item.uri)
        SpeechVad.on = !ahead
        if (sLogOpen) {
            sLogOpen = false; sLogAhead = null; sLogWatch = 0
            sLog("open", "\"${item.title}\" (${hhmm(len)}) · subtitle: ${f.cues.size} lines, ${if (subIsEmbedded()) "inside the video" else "file"} · " +
                "delay now ${fmtDelay(_state.value.spuDelayMs)} · checks every ${if (mins > 0) "$mins min" else "Off"} · map kept: ${mapText()}")
        }
        if (sLogAhead != ahead) { sLogAhead = ahead; sLog("source", if (ahead) "speech read ahead of the picture (${AheadSpeech.formatNote()})" else "speech heard while it plays (read-ahead not usable)") }
        if (autoTlFor !== f) { autoTlFor = f; autoTl = null; bg.launch { val tl = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { AutoSubSync.Timeline(f.cues) }; if (autoTlFor === f) autoTl = tl } }
        val t = eTime
        // On screen: what the map says for the picture's time — nothing inside a break, else its delay (changed in a
        // gap between lines, or at once coming out of a break).
        val want = offsetAt(t)
        val hide = want == HIDE
        if (hide != autoHeld) { sLog("screen", if (hide) "subtitles hidden at ${hhmm(t)} (a break in the map)" else "subtitles back at ${hhmm(t)} at ${fmtDelay(want)}"); val was = autoHeld; autoHeld = hide; showSubs(); if (was && !hide && want != _state.value.spuDelayMs) { autoPending = null; applyAutoSync(want) } }
        if (!hide && want != _state.value.spuDelayMs && autoPending != want) autoPending = want
        autoPending?.let { d ->
            if (d == want && f.at(t - _state.value.spuDelayMs).isEmpty() && f.at(t - d).isEmpty()) { autoPending = null; applyAutoSync(d) }
            else if (d != want) autoPending = null
        }
        val tl = autoTl ?: return
        if (!eIsPlaying || autoBusy) return
        val now = System.currentTimeMillis()
        if (autoFresh) {
            autoFresh = false
            sLog("manual", "Auto sync tapped at ${hhmm(t)}: held break ${if (vHeld) "dropped" else "none"}, map before: ${mapText()}")
            vHeld = false; autoLost = 0
            // Every "no subtitles" taken out; the offsets found stay (18:38 log: taking them out went back to a wrong one).
            if (autoMap.any { it.second == HIDE }) {
                autoMap = autoMap.filter { it.second != HIDE }; saveMap(item.uri)
                if (autoHeld) { autoHeld = false; showSubs() }
            }
            autoNextWall = 0L; autoWatchWall = 0L
        }
        if (now < autoWatchWall) return
        autoWatchWall = now + 10_000L
        if (ahead) AheadSpeech.follow(t)
        // Words switched on, or their model just downloaded, after this video's reading began: read again with words (367).
        if (ahead && !AheadSpeech.withWords && store.current.settings.let { it.autoWords && VoskModels.ready(context, it.autoWordsLang) }) {
            sLog("words", "word recognition ready: the sound is read again with it"); AheadSpeech.stop(); aheadTried = ""; return
        }
        // Where the speech is known: read ahead → up to 5 min past the picture; heard → up to now, by the output's
        // clock (it carries Media3's large offset, 0.18.6).
        val src: (Long, Int) -> ByteArray
        val tv: Long
        if (ahead) {
            src = { a, n -> AheadSpeech.window(a, n) }
            tv = minOf(AheadSpeech.frontier(t) - 1000L, t + 300_000L).coerceAtLeast(t)
        } else {
            val pu = m3.dsp.posUs; val pn = m3.dsp.posAtNs
            if (pu == Long.MIN_VALUE || pn == 0L) return
            val outMs = (pu + ((System.nanoTime() - pn) / 1000L).coerceIn(0L, 200_000L)) / 1000L
            val shift = Math.round((outMs - t).toDouble() / SpeechVad.BIN_MS)
            src = { a, n -> SpeechVad.window(a + shift, n) }
            tv = t
        }
        val uri = item.uri
        val endBin = tv / SpeechVad.BIN_MS
        val curV = offsetAt(tv)
        val full = !vHeld && curV != HIDE && now >= autoNextWall
        autoBusy = true
        var waitSpeech = false          // a check by hand keeps going until there's enough speech for a result
        bg.launch {
            val dflt = kotlinx.coroutines.Dispatchers.Default
            try {
                if (_state.value.item?.uri != uri) return@launch
                val where = if (tv > t + 5_000L) "ahead at ${hhmm(tv)}" else "at ${hhmm(tv)}"
                if (vHeld) {
                    // Inside a break: back at the old offset? Else searched from the last good offset forward (up to 30
                    // min of break, request 341) on the time since the break began.
                    val back = kotlinx.coroutines.withContext(dflt) { AutoSubSync.fit(tl, endBin, 400, vPrev, src) }
                    sLog("held", "searching at ${hhmm(tv)} (${(tv - vHeldAt) / 1000} s since the break at ${hhmm(vBreakAt)}): fit at old ${fmtDelay(vPrev)} = ${back?.let { f2(it) } ?: "?"} (usual ${f2(autoBaseFit)})")
                    if (back != null && autoBaseFit > 0 && back >= autoBaseFit * 0.6) {
                        vHeld = false
                        mapFrom(uri, vBreakAt, autoMap.filter { it.first > vBreakAt && it.second != HIDE })
                        autoNextWall = now + 30_000L
                        autoSyncStatus.value = "Checked $where: the lines fit again (${fmtDelay(vPrev)})"
                        return@launch
                    }
                    // No new offset after 3 minutes of film: not a break (a song, a scene without talk) — the subtitles go
                    // on at the old offset and the "no subtitles" is taken back (361).
                    if (tv - vHeldAt > 180_000L) {
                        vHeld = false
                        mapFrom(uri, vBreakAt, autoMap.filter { it.first > vBreakAt && it.second != HIDE })
                        autoNextWall = 0L
                        autoSyncStatus.value = "Checked $where: no break after all — subtitles kept at ${fmtDelay(vPrev)}"
                        return@launch
                    }
                    val win = ((tv - vHeldAt) / SpeechVad.BIN_MS).toInt().coerceIn(400, 1800)
                    val r = kotlinx.coroutines.withContext(dflt) { AutoSubSync.find(f.cues, endBin, win, vPrev, vPrev + 1_800_000L, src) }
                    if (r != null) sLog("held", "search ${fmtDelay(vPrev)} … ${fmtDelay(vPrev + 1_800_000L)} on ${win / 10} s: best ${fmtDelay(r.delayMs)}, score ${f2(r.score)}, stood out ${f2(r.z)} (next ${f2(r.zs)}), ${if (r.sure) "sure" else "not sure"}")
                    if (r == null || !r.sure || r.delayMs - vPrev <= 300L) return@launch
                    val nd = r.delayMs
                    val spotWin = ((tv - vBreakAt) / SpeechVad.BIN_MS + 600).toInt().coerceIn(1800, 20000)
                    val (s0, s1) = kotlinx.coroutines.withContext(dflt) { AutoSubSync.spot(tl, endBin, spotWin, vPrev, nd, src) }
                    val from = minOf(s0, vBreakAt)
                    mapFrom(uri, from, autoMap.filter { it.first in from until s0 && it.second != HIDE } +
                        (if (s1 > s0 + 2000) listOf(s0 to HIDE, s1 to nd) else listOf(s0 to nd)))
                    vHeld = false
                    autoBaseFit = kotlinx.coroutines.withContext(dflt) { AutoSubSync.fit(tl, endBin, 400, nd, src) } ?: autoBaseFit
                    autoNextWall = now + 30_000L   // checked again soon at the new offset (request 341)
                    autoSyncStatus.value = "Break ${hhmm(s0)}–${hhmm(s1)}: no subtitles there, then ${fmtDelay(nd)}"
                    return@launch
                }
                if (curV == HIDE) return@launch
                // Every 10 s: do the 40 s up to the time looked at still fit at its offset? A break shows within ~20 s.
                val fitNow = kotlinx.coroutines.withContext(dflt) { AutoSubSync.fit(tl, endBin, 400, curV, src) }
                run {
                    val low = false
                    // Each low one, else one in six (once a minute) — the log stays readable.
                    if (low || sLogWatch++ % 6 == 0) sLog("watch", "fit at ${hhmm(tv)} (picture ${hhmm(t)}), 40 s at ${fmtDelay(curV)}: " +
                        (fitNow?.let { f2(it) } ?: "too little to judge") + " · usual ${if (autoBaseFit < 0) "not known yet" else f2(autoBaseFit)}" + (if (low) " · LOW (${autoLost + 1} of 2)" else ""))
                }
                // Breaks are no longer taken from this 40 s fit (the 18:38 log: it swung from −0.24 to +0.30 at the right
                // offset, and every false break sent the search astray); a break shows as a new offset that two full
                // checks agree on — placed then where it begins (spot).
                if (fitNow != null && autoBreaksFromFit) {
                    val base = autoBaseFit
                    if (base < 0 || fitNow >= maxOf(0.06, base * 0.45)) {
                        autoLost = 0
                        if (base >= 0) autoBaseFit = base * 0.8 + fitNow * 0.2
                    } else if (++autoLost >= 2) {
                        autoLost = 0
                        // A break: from where the lines stopped fitting, no subtitles (put on screen when it gets there).
                        val s0 = kotlinx.coroutines.withContext(dflt) { AutoSubSync.fitEnd(tl, endBin, 1200, curV, src) }
                        vHeld = true; vHeldAt = tv; vBreakAt = s0; vPrev = curV
                        mapFrom(uri, s0, listOf(s0 to HIDE))
                        sLog("break", "fit lost twice at ${fmtDelay(curV)} (last ${fitNow?.let { f2(it) }}, usual ${f2(base)}): break taken from ${hhmm(s0)}; map now: ${mapText()}", false)
                        autoSyncStatus.value = (if (s0 > t) "Break found ahead at ${hhmm(s0)}" else "Break at ${hhmm(s0)}") + ": subtitles paused there — searching"
                        return@launch
                    }
                }
                if (!full) return@launch
                // Words first (367): the words heard read ahead against the subtitle's words — offset and stretch at once.
                if (ahead && store.current.settings.autoWords) {
                    val heardW = AheadSpeech.heard()
                    val fit = kotlinx.coroutines.withContext(dflt) { WordSync.match(f.base, heardW) }
                    if (fit == null) sLog("words", "${heardW.size} words heard so far — too few to match (15 needed, and 20 words in the subtitle)")
                    else {
                        sLog("words", "${fit.heard} words heard, ${fit.anchors} word pairs found in the subtitle, ${fit.inliers} on one line → " +
                            (if (kotlin.math.abs(fit.k - 1.0) > 1e-6) "stretch ${scaleName(fit.k)}, " else "") + "${fmtDelay(fit.d)} · " + (if (fit.sure) "sure" else "not sure yet"), ok = fit.sure)
                        if (fit.sure) {
                            val k = fit.k; val d = fit.d
                            autoConfirmed = true; autoVotes.clear(); autoDrift.clear()
                            autoNextWall = now + mins.coerceAtLeast(1) * 60_000L
                            val sameK = kotlin.math.abs(k - f.scale) < 1e-6
                            if (sameK && kotlin.math.abs(d - curV) <= 200L && autoMap.isEmpty()) {
                                autoSyncStatus.value = "Checked $where: in sync by the words (${fit.inliers} matched, ${fmtDelay(curV)})"
                                return@launch
                            }
                            if (!sameK) useScale(k)
                            VideoAuto.setStr(uri, "subScale", if (kotlin.math.abs(k - 1.0) < 1e-6) "" else f.name + "|" + k)
                            autoMap = emptyList(); autoBaseDelay = d; saveMap(uri)
                            sLog("map", "by the words: " + (if (kotlin.math.abs(k - 1.0) > 1e-6) "subtitle stretched ${scaleName(k)}, then " else "") + "${fmtDelay(d)} for the whole video")
                            autoSyncStatus.value = "Synced by the words (${fit.inliers} matched): " + (if (kotlin.math.abs(k - 1.0) > 1e-6) "subtitle timed for ${scaleName(k)}, stretched; " else "") + "${fmtDelay(d)} for the whole video"
                            return@launch
                        }
                    }
                }
                val r = kotlinx.coroutines.withContext(dflt) { AutoSubSync.findWide(f.cues, endBin, curV - 300_000L, curV + 300_000L, src) }
                if (r == null) { sLog("check", "full check at ${hhmm(tv)}: no result (no speech known there)", false); return@launch }
                sLog("check", "full check at ${hhmm(tv)} (picture ${hhmm(t)}), range ${fmtDelay(curV - 300_000L)} … ${fmtDelay(curV + 300_000L)} around ${fmtDelay(curV)}, " +
                    "window ${r.winBins / 10} s: speech known ${r.known / 10} s, talk ${r.speech / 10} s · best ${fmtDelay(r.delayMs)}, score ${f2(r.score)}, " +
                    "stood out ${f2(r.z)} (needs 4), ahead of the next ${f2(r.zs)} (needs 0.8) → " +
                    (if (!r.enough) "not enough speech" else if (r.sure) "sure" else "not sure"), ok = r.enough && r.sure)
                val heard = " (speech in ${r.speech * 100 / maxOf(1, r.known)} % of ${r.known / 10} s)"
                if (!r.enough) { autoNextWall = now + 10_000L; waitSpeech = true; autoSyncStatus.value = "Checked $where: not enough speech yet$heard"; return@launch }
                autoNextWall = now + mins * 60_000L
                if (r.z >= 3.0) { autoVotes.add(r.delayMs to r.z); if (autoVotes.size > 12) autoVotes.removeAt(0) }
                val agree = autoVotes.count { kotlin.math.abs(it.first - r.delayMs) <= 500L && it.second >= 3.5 }
                val taken = r.z >= 3.5 && (r.z >= 6.0 || agree >= 2) && (r.sure || agree >= 2)
                sLog("vote", "best ${fmtDelay(r.delayMs)} (stood out ${f2(r.z)}): ${agree} check(s) agree within 0.5 s → " + (if (taken) "taken" else "waiting for another check to agree") +
                    " · votes ${autoVotes.joinToString { fmtDelay(it.first) + "/" + f2(it.second) }}")
                // A drift (366): strong results at different places of the video whose offsets move together at a frame-rate
                // stretch's pace (S04E14: −14.2 s at 5 min, −39.8 s at 15 min, −48.6 s at 18 min — 23.976 fps lines on
                // a 25 fps video). Then the stretched subtitle is checked, and kept when its offset stands out.
                if (r.z >= 3.2 && kotlin.math.abs(f.scale - 1.0) < 1e-9) {
                    val mid = (endBin - r.winBins / 2) * SpeechVad.BIN_MS
                    autoDrift.removeAll { kotlin.math.abs(it.first - mid) < 30_000L }
                    autoDrift.add(mid to r.delayMs)
                    val a = autoDrift.minByOrNull { it.first }; val b = autoDrift.maxByOrNull { it.first }
                    if (a != null && b != null && b.first - a.first >= 120_000L && kotlin.math.abs(b.second - a.second) >= 3000L) {
                        val slope = (b.second - a.second).toDouble() / (b.first - a.first)
                        val cand = SCALES.filter { kotlin.math.abs((1 - 1 / it.first) - slope) < 0.015 }
                        sLog("drift", "offsets ${fmtDelay(a.second)} at ${hhmm(a.first)} and ${fmtDelay(b.second)} at ${hhmm(b.first)}: ${"%.2f".format(java.util.Locale.US, slope * 60)} s a minute" +
                            if (cand.isEmpty()) " — no frame-rate stretch fits" else " — trying " + cand.joinToString { it.second })
                        var best: Pair<Double, AutoSubSync.Result>? = null
                        for ((k, _) in cand) {
                            val cues = f.scaled(k).cues
                            // The offset that stretch leaves: the one at a point, less its drift there.
                            val dPred = Math.round(k * (a.second - a.first * (1 - 1 / k)))
                            val rk = kotlinx.coroutines.withContext(dflt) { AutoSubSync.findWide(cues, endBin, dPred - 60_000L, dPred + 60_000L, src) } ?: continue
                            sLog("drift", "stretched ${scaleName(k)}: best ${fmtDelay(rk.delayMs)}, stood out ${f2(rk.z)} (next ${f2(rk.zs)}) on ${rk.winBins / 10} s")
                            if (rk.enough && rk.z >= 4.0 && (best == null || rk.z > best.second.z)) best = k to rk
                        }
                        best?.let { (k, rk) ->
                            useScale(k)
                            VideoAuto.setStr(uri, "subScale", f.name + "|" + k)
                            autoDrift.clear(); autoVotes.clear(); autoConfirmed = true
                            autoMap = emptyList(); autoBaseDelay = rk.delayMs; saveMap(uri)
                            autoNextWall = now + 30_000L
                            sLog("map", "subtitle stretched ${scaleName(k)}, then ${fmtDelay(rk.delayMs)} for the whole video")
                            autoSyncStatus.value = "Subtitle timed for another frame rate (${scaleName(k)}): stretched, then ${fmtDelay(rk.delayMs)}"
                            return@launch
                        }
                    }
                }
                if (!taken && r.sure) { autoNextWall = now + 20_000L; waitSpeech = true; autoSyncStatus.value = "Checked $where: ${fmtDelay(r.delayMs)} found — checking once more to be sure$heard"; return@launch }
                if (!taken) { autoSyncStatus.value = "Checked $where: no clear match — left as it is$heard; best ${fmtDelay(r.delayMs)} on ${r.winBins / 600} min, match ${"%.1f".format(java.util.Locale.US, r.z)} of 4"; return@launch }
                // The offset taken: the mean of the checks that agree.
                val nd = autoVotes.filter { kotlin.math.abs(it.first - r.delayMs) <= 500L }.map { it.first }.average().let { if (it.isNaN()) r.delayMs else Math.round(it) }
                val limit = if (manualSyncMs != null) 1000L else 300L
                // The first offset taken for this video: it holds for the whole video (a wrong early one had been kept up
                // to where a "break" was guessed).
                if (!autoConfirmed) {
                    autoConfirmed = true
                    if (kotlin.math.abs(nd - curV) > limit || autoMap.isNotEmpty()) {
                        autoMap = emptyList(); autoBaseDelay = nd; saveMap(uri)
                        autoNextWall = now + 30_000L
                        sLog("map", "first offset taken for the whole video: ${fmtDelay(nd)}")
                        autoSyncStatus.value = "Checked $where: ${fmtDelay(nd)} for the whole video$heard"
                        return@launch
                    }
                }
                if (kotlin.math.abs(nd - curV) <= limit) {
                    if (autoBaseFit < 0) autoBaseFit = kotlinx.coroutines.withContext(dflt) { AutoSubSync.fit(tl, endBin, 1800, curV, src) } ?: -1.0
                    autoSyncStatus.value = "Checked $where: in sync (${fmtDelay(curV)})$heard"
                    return@launch
                }
                val (s0, s1) = kotlinx.coroutines.withContext(dflt) { AutoSubSync.spot(tl, endBin, r.winBins, curV, nd, src) }
                mapFrom(uri, s0, if (s1 > s0 + 2000) listOf(s0 to HIDE, s1 to nd) else listOf(s0 to nd))
                autoBaseFit = kotlinx.coroutines.withContext(dflt) { AutoSubSync.fit(tl, endBin, 400, nd, src) } ?: autoBaseFit
                autoNextWall = now + 30_000L
                sLog("map", "changed ${fmtDelay(curV)} → ${fmtDelay(nd)}; map now: ${mapText()}")
                autoSyncStatus.value = "Checked $where: ${fmtDelay(nd)} from ${hhmm(if (s1 > s0 + 2000) s1 else s0)}" +
                    (if (s1 > s0 + 2000) " (break ${hhmm(s0)}–${hhmm(s1)} without subtitles)" else "")
            } finally {
                autoBusy = false
                // A check by hand ends with its result (Off: nothing after it); "not enough speech" keeps it going.
                if (full && !waitSpeech) autoManual.value = false
            }
        }
    }

    private fun fmtDelay(ms: Long) = (if (ms >= 0) "+" else "−") + "%.2f".format(java.util.Locale.US, kotlin.math.abs(ms) / 1000f) + " s"

    private fun applyAutoSync(d: Long) {
        val item = _state.value.item ?: return
        sLog("apply", "on screen at ${hhmm(eTime)}: ${fmtDelay(_state.value.spuDelayMs)} → ${fmtDelay(d)}")
        _state.value = _state.value.copy(spuDelayMs = d)
        showSubs()
        // Next time the video opens it starts with it (the map then follows each part).
        store.update { st -> st.copy(subOffsets = st.subOffsets + ("file:${item.uri}" to d)) }
        try { app.prj007.ui.ShortNote.sync("Subtitles re-synced automatically: ${fmtDelay(d)}") } catch (_: Exception) {}
    }

    /** Reading the subtitle inside the video: −1 not reading, 0–100 % read (request 332). */
    val embedReadPct = kotlinx.coroutines.flow.MutableStateFlow(-1)
    private var embedReading: kotlinx.coroutines.Job? = null
    /** The subtitle in use is one inside the video (not a file). */
    fun subIsEmbedded(): Boolean = _state.value.spuTrack in 0 until SUB_FILE_ID
    /** Its lines can be read from the file (Matroska). */
    fun canReadEmbedded(): Boolean = subIsEmbedded() && _state.value.item?.let { EmbeddedSubs.canRead(it.uri) } == true

    /**
     * Reads every line of the subtitle inside the video in use (request 332) and puts it on as a subtitle file kept in the
     * app (the same lines and times, "<video>.<language>.srt"), saved as this video's subtitles: the whole list can be
     * scrolled and the sync works both ways. The video goes on playing; the sync set stays.
     */
    fun readEmbeddedSubs() {
        if (embedReading?.isActive == true || !canReadEmbedded()) return
        val item = _state.value.item ?: return
        val idx = _state.value.spuTracks.filter { it.id in 0 until SUB_FILE_ID }.indexOfFirst { it.id == _state.value.spuTrack }.coerceAtLeast(0)
        val url = try { m3UrlFor(item) } catch (_: Exception) { return }
        val factory = m3.readFactory
        embedReadPct.value = 0
        embedReading = bg.launch {
            val tracks = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                EmbeddedSubs.read(factory, url, { f -> embedReadPct.value = (f * 100).toInt() }, { _state.value.item?.uri != item.uri })
            }
            val pick = tracks?.getOrNull(idx) ?: tracks?.firstOrNull()
            if (pick == null || pick.second.isEmpty() || _state.value.item?.uri != item.uri) {
                embedReadPct.value = -1
                app.prj007.ui.ShortNote.show(if (tracks == null) "The subtitle inside the video couldn't be read" else "No text subtitle found inside the video")
                return@launch
            }
            val base = Uri.decode(item.uri).substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
            val dir = java.io.File(context.filesDir, "subs-from-video/" + Integer.toHexString(item.uri.hashCode()))
            val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                EmbeddedSubs.writeSrt(dir, base + "." + pick.first.ifBlank { "embedded" } + ".srt", pick.second)
            }
            embedReadPct.value = -1
            addSubtitleFile(Uri.fromFile(f), keep = true)
            app.prj007.ui.ShortNote.show("All ${pick.second.size} lines of the subtitle read from the video")
        }
    }

    /** [select] false: only added as a choice (subtitles found in subfolders), not switched on. */
    fun addSubtitleFile(uri: Uri, keep: Boolean = false, select: Boolean = true) {
        // Colour codes taken out (a cleaned copy; the original file is never changed); the original if it can't be read.
        val st = store.current.subStyle
        val item = _state.value.item ?: return
        val fps = (if (m3Active) m3.videoFormat()?.frameRate else null)?.takeIf { it > 0f } ?: 25f
        bg.launch {
            val track = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val use = app.prj007.sources.media.SubColors.cleanedCopy(context, uri, st.color, st.outlineColor) ?: uri
                Subs007.read(context, use, fps)?.let { t -> Subs007.Track(Uri.decode(uri.lastPathSegment ?: t.name).substringAfterLast('/'), uri.toString(), t.cues) }
            }
            if (track == null || _state.value.item?.uri != item.uri) return@launch
            // The same file again (synced, undone): its new timing replaces the old, in the same place.
            val at = subFiles.indexOfFirst { it.uri == track.uri }
            val id = if (at >= 0) { subFiles[at] = track; SUB_FILE_ID + at } else { subFiles += track; SUB_FILE_ID + subFiles.size - 1 }
            refreshTracks()
            if (keep) selectSpu(id)
            else if (at >= 0 && _state.value.spuTrack == id) applySpu(id)
            else if (select && (_state.value.spuTrack < 0 || at >= 0)) { _state.value = _state.value.copy(spuTrack = id); applySpu(id) }
        }
    }

    /** The subtitle line for the playing time (+ delay), drawn by the video view; checked every 100 ms while a video plays. */
    private fun showSubs() {
        val v = attachedLayout?.subs ?: return
        val f = subTrack
        val d = _state.value.spuDelayMs
        val text = if (f != null) f.at(eTime - d) else if (d > 0) {
            val at = eTime - d
            synchronized(embeddedSeen) { embeddedSeen.lastOrNull { it.start <= at }?.takeIf { at < it.end }?.text ?: "" }
        } else embeddedCue
        // Held back while the sound doesn't match them (a break in the film, request 340).
        v.show(if (autoHeld) "" else text)
    }
    private val subTick = object : Runnable {
        override fun run() {
            val it0 = _state.value.item
            if (attachedLayout != null && it0 != null && !it0.isMusic && !it0.isRadio) {
                if (subTrack != null || _state.value.spuDelayMs > 0) showSubs()
                autoSyncTick()
                main.postDelayed(this, 100)
            }
        }
    }

    /** The video [scale] belongs to (a new video starts in Fit). */
    private var scaleFor = ""

    /** Picture format chosen in the player (kept per video). */
    var scale: ScaleType = ScaleType.SURFACE_BEST_FIT
        private set

    fun setScale(s: ScaleType) {
        scale = s
        attachedLayout?.scale = s
        // Kept for this video file (Fit, the default, isn't stored).
        _state.value.item?.takeIf { !it.isMusic && !it.isRadio }?.let { VideoAuto.setStr(it.uri, "scale", if (s == ScaleType.SURFACE_BEST_FIT) "" else s.name) }
    }

    /** Re-fits the picture to the current size of the video area (rotation, split screen, PiP, new video size). */
    fun refreshSurface() {
        val v = attachedLayout ?: return
        main.post { v.scale = scale; v.setVideoSize(rawVideoW, rawVideoH, videoPar); v.requestLayout() }
    }

    /** The video surface in the video view (format check): the SurfaceView, when it is the one in use. */
    fun videoSurfaceView(): android.view.SurfaceView? = attachedLayout?.takeIf { !it.textureMode }?.surface

    /** Size the video surface should have in a W × H video view for the chosen format; null when unknown. */
    fun expectedSurface(w: Int, h: Int): Pair<Int, Int>? = attachedLayout?.wanted(w, h)

    // ---------- sync offsets ----------

    fun setSpuDelay(ms: Long) {
        _state.value = _state.value.copy(spuDelayMs = ms)
        // Earlier than a subtitle inside the video can come: its lines are read from the file (request 332).
        if (ms < 0 && canReadEmbedded()) readEmbeddedSubs()
        showSubs()
    }

    fun setAudioDelay(ms: Long) {
        _state.value = _state.value.copy(audioDelayMs = ms)
        // Videos only: the picture moved against the sound (engine007's sound clock, DspSink).
        val it0 = _state.value.item
        if (m3Made) m3.setAudioDelayUs(if (it0 != null && !it0.isMusic && !it0.isRadio) ms * 1000 else 0L)
    }

    /** scope: "file" or "folder" */
    fun saveSpuDelay(scope: String) {
        val item = _state.value.item ?: return
        // Set by hand: it leads — the automatic sync's map for this video is dropped, and it changes it again only for
        // a jump of over 1 s (a spot put into the film), request 338.
        manualSyncMs = _state.value.spuDelayMs
        if (autoMap.isNotEmpty()) { autoMap = emptyList(); VideoAuto.setStr(item.uri, "syncMap", ""); VideoAuto.setStr(item.uri, "syncBase", "") }
        autoHeld = false; vHeld = false; autoLost = 0; autoBaseFit = -1.0; autoPending = null
        autoBaseDelay = _state.value.spuDelayMs
        val key = if (scope == "folder" && item.folderKey.isNotEmpty()) "folder:${item.folderKey}" else "file:${item.uri}"
        val v = _state.value.spuDelayMs
        store.update { st -> st.copy(subOffsets = if (v == 0L) st.subOffsets - key else st.subOffsets + (key to v)) }
    }

    /** scope: "file" or "device" */
    fun saveAudioDelay(scope: String) {
        val item = _state.value.item ?: return
        val key = if (scope == "device" && currentOutputName.isNotEmpty()) "device:$currentOutputName" else "file:${item.uri}"
        val v = _state.value.audioDelayMs
        store.update { st -> st.copy(audioOffsets = st.audioOffsets + (key to v)) }
    }

    private fun applyStoredOffsets() {
        val item = _state.value.item ?: return
        val st = store.current
        val spu = st.subOffsets["file:${item.uri}"] ?: st.subOffsets["folder:${item.folderKey}"] ?: 0L
        if (spu != 0L) setSpuDelay(spu)
        if (!item.isMusic && !item.isRadio) { applyAudioSync(); return }
        // Songs and radio (2026-11-28 16:18): sound sync is for videos only — a device's value never moves their sound.
        val aud = st.audioOffsets["file:${item.uri}"] ?: 0L
        setAudioDelay(aud)
    }

    // ---------- video audio sync (Bluetooth), 2026-11-21 12:17 ----------
    // Kept for the sound device AND the video file together ("dev:<device>|file:<uri>"), found again when that video
    // plays on that device. Other videos played on the same device during this run of the app start from the last
    // value set (the device's delay is usually the same), until one of them gets its own.
    private val sessionSync = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private fun syncKey(uri: String) = "dev:$currentOutputName|file:$uri"
    /**
     * Each Bluetooth device's own video sync (2026-11-28 16:18): the last value set by hand for a video on that device is
     * kept as its profile, across app restarts, and every video on that device without a value of its own starts with it.
     * Videos only; other outputs (speaker, wired, USB) have no delay to make up and get no profile.
     */
    private fun profileKey(dev: String) = "vbt:$dev"
    /** The current output is a Bluetooth device (Settings → Video's Audio sync sliders, 2026-11-29 20:47). */
    fun onBluetoothNow(): Boolean = onBluetooth()
    /** Settings → Video: a Bluetooth device's sync set there (ms, ≤ 0 = sound earlier); applied at once when it's the one in use. */
    fun setDeviceSync(dev: String, ms: Long) {
        store.update { st -> st.copy(audioOffsets = st.audioOffsets + (profileKey(dev) to ms)) }
        val it = _state.value.item
        if (dev == currentOutputName && onBluetooth() && it != null && !it.isMusic && !it.isRadio) { setAudioDelay(ms); audioSyncFrom = "this Bluetooth device (kept until changed)" }
    }
    private fun onBluetooth(): Boolean = try { app.prj007.App.instance.output.active?.kind == OutputKind.BLUETOOTH } catch (_: Throwable) { false }

    /** Where the video's sync value comes from: "this video on <device>", "this session", "saved earlier", "". */
    var audioSyncFrom: String = ""
        private set

    /**
     * Puts the right sync value on the playing video (start, or the sound device changed). 2026-11-29 19:08: on a
     * Bluetooth device its own value is used for every video, kept across restarts until changed by hand again on that
     * device (no per-video values over it). Other outputs: the old per-file / per-device value, else 0.
     */
    fun applyAudioSync() {
        val item = _state.value.item ?: return
        if (item.isMusic || item.isRadio) return
        val st = store.current
        val bt = onBluetooth() && currentOutputName.isNotEmpty()
        val prof = if (bt) st.audioOffsets[profileKey(currentOutputName)] else null
        val old = if (bt) null else st.audioOffsets[syncKey(item.uri)] ?: st.audioOffsets["file:${item.uri}"] ?: st.audioOffsets["device:$currentOutputName"]
        val v = prof ?: old ?: 0L
        audioSyncFrom = when { prof != null -> "this Bluetooth device (kept until changed)"; old != null -> "saved earlier"; else -> "" }
        setAudioDelay(v)
        adoptSync = null
    }

    /** Not used since 19:08 (the device's value is kept for every video); kept so older calls still compile. */
    @Volatile private var adoptSync: Triple<String, String, Long>? = null

    /** Sets the sync of the playing video; saved for the Bluetooth device in use (every video on it), else for this file. */
    fun setAudioSync(ms: Long, save: Boolean) {
        val item = _state.value.item ?: return
        setAudioDelay(ms)
        if (!save) return
        sessionSync[currentOutputName] = ms
        val bt = !item.isMusic && !item.isRadio && onBluetooth() && currentOutputName.isNotEmpty()
        audioSyncFrom = if (bt) "this Bluetooth device (kept until changed)" else "saved for this file"
        val key = if (bt) profileKey(currentOutputName) else syncKey(item.uri)
        store.update { st -> st.copy(audioOffsets = st.audioOffsets + (key to ms)) }
    }

    // ---------- views ----------

    /** How far the video view is turned now (Rotate button): the player screen turns its frame by it. */
    val rotNow = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun attach(layout: VideoView007) {
        if (attachedLayout === layout) return
        attachedLayout = layout
        val ps = store.current.settings
        layout.scale = scale
        layout.useTexture(videoRot != 0 || pictureFilterOn)
        val (c, b, g) = highlightTone(ps.pictureHighlights)
        layout.setColour(pictureFilterOn, ps.pictureHue, ps.pictureSat, c, b, g)
        layout.subs.style = store.current.subStyle
        layout.setVideoSize(rawVideoW, rawVideoH, videoPar)
        val it0 = _state.value.item
        if (it0 != null && !it0.isMusic && !it0.isRadio) videoOutTo(layout.active)
        main.removeCallbacks(subTick); main.post(subTick)
        refreshSurface()
    }

    /** The same view back on screen (PiP, multi-window): its surface given to engine007 again. */
    fun reattach(layout: VideoView007) {
        if (attachedLayout !== layout) return
        main.post {
            val it0 = _state.value.item
            if (it0 != null && !it0.isMusic && !it0.isRadio) { videoOutTo(null); videoOutTo(layout.active) }
            refreshSurface()
        }
    }

    fun detach(layout: VideoView007) {
        if (attachedLayout === layout) {
            videoOutTo(null)
            attachedLayout = null
            main.removeCallbacks(subTick)
            AheadSpeech.stop(); aheadTried = ""
        }
    }

    // ---------- end of a song → the next one ----------

    /** Set once per item, so the end is never handled twice (end reached + stopped + watchdog). */
    internal var endHandled = false
    /** Set while the app itself stops / changes the media (that "stopped" is not the end of a song). */
    internal var stopping = false
    /** Songs in a row that failed to play (reset when one plays). */
    private var failsInRow = 0

    /** 5 songs in a row couldn't be played: the place they come from, waiting for an answer (pop-up). */
    val failAsk = kotlinx.coroutines.flow.MutableStateFlow("")

    private fun askAfterFails(item: PlayItem) {
        // Nothing plays (or keeps trying to load) while asking; the phone may sleep.
        endHandled = true
        stopping = true; try { eStop() } catch (_: Exception) {}; main.postDelayed({ stopping = false }, 500)
        _state.value = _state.value.copy(userPaused = true, isPlaying = false)
        failAsk.value = placeOf(item)
    }

    /** Where a song comes from, as shown in the pop-up: server/share/folder, or the phone folder. */
    internal fun placeOf(item: PlayItem): String {
        val u = item.uri
        return if (u.contains("://") && !u.startsWith("content://") && !u.startsWith("file://"))
            Uri.decode(u.substringAfter("://").substringAfter('@').substringBeforeLast('/'))
        else "this phone · " + item.folderKey.removePrefix("local:").substringAfter(':').ifEmpty { "/" }
    }

    /** Places the user chose to skip for this playback: their songs are passed over without trying. */
    internal val skippedPlaces = HashSet<String>()

    /**
     * Answer to the pop-up: "keep" = try the next songs (counted from zero again); "skip" = pass over every song
     * from that place (now and later in this list) and go on with the rest; "stop" = stop playback.
     */
    fun failAnswer(answer: String) {
        val place = failAsk.value
        failAsk.value = ""
        when (answer) {
            "keep" -> { failsInRow = 0; endHandled = false; handleEnd(_state.value) }
            "skip" -> {
                skippedPlaces += place
                failsInRow = 0
                val s = _state.value
                val n = (s.index + 1 until s.queue.size).firstOrNull { placeOf(s.queue[it]) !in skippedPlaces }
                if (n != null) startItem(n, -1) else stop()
            }
            else -> stop()
        }
    }
    internal var lastTick = 0L

    // ---------- between songs: gapless or crossfade (2026-12-08 22:29; one or the other, 22:32) ----------
    // Settings → Audio → Between songs. Songs on engine7 only (phone and NAS); never for radio, videos, a track inside a
    // whole-album file, Repeat one, a sleep timer that stops at the song's end, or a song that can't be reached now.
    // Durations (22:31): the song that finishes counts as heard whole (its time is set to its length at the hand-over),
    // the next song's own length is shown as soon as it takes over, and a crossfade never takes more than a third of either song.

    /** Gapless: the song queued in engine007 to follow without a gap, and its address. */
    internal var gapItem: PlayItem? = null
    internal var gapUrl: String? = null
    /** The next song is already sounding (gapless hand-over, or crossfade started): startItem doesn't open it again. */
    internal var handoff: PlayItem? = null
    /** Between a hand-over and startItem: the new song's time / length are held back (see [M3Gate]). */
    @Volatile internal var joinHold = false

    internal class JoinPlan(val from: PlayItem, val item: PlayItem, val url: String, val fadeMs: Long) {
        var lead = 0L; var startPos = 0L; var opened = false; var scheduled = false; var beatWall = 0L; var beat = false
    }
    /** Crossfade being prepared: the next song opened paused on the spare player, waiting for its moment. */
    internal var plan: JoinPlan? = null
    /** Crossfade under way: the player fading out, when it started, how long it lasts. */
    internal var fadeOut: Engine007? = null
    internal var fadeT0 = 0L
    internal var fadeMs = 0L
    internal fun nowMs() = System.nanoTime() / 1_000_000L

    /** Equal-power fade: the song leaving at cos, the one coming in at sin of the same step (the sum keeps its loudness). */
    internal val fadeStep = object : Runnable {
        override fun run() {
            val a = fadeOut ?: return
            val x = ((nowMs() - fadeT0).toFloat() / fadeMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
            a.fade = kotlin.math.cos(x * Math.PI.toFloat() / 2f)
            m3Cur?.fade = kotlin.math.sin(x * Math.PI.toFloat() / 2f)
            if (x >= 1f) finishFade() else main.postDelayed(this, 40)
        }
    }

    /** Watchdog: the time stopped moving right at the end of the song and no end came → treat it as the end. */
    private val endWatch = object : Runnable {
        override fun run() {
            val s = _state.value
            val stuck = if (lastTick > 0) System.currentTimeMillis() - lastTick else 0L
            // The engine says the song is over (ended / stopped by itself) but no end event reached us: go on.
            // A pause is "paused", and a stop you asked for sets "stopping", so neither counts.
            if (!endHandled && !stopping && s.item != null && !s.item.isRadio && lastTick > 0) {
                val ps = try { eState } catch (_: Throwable) { -1 }
                if (ps == STATE_STOPPED && !_state.value.isPlaying) { handleEnd(_state.value); main.postDelayed(this, 1_000); return }
            }
            try { netStallCheck(s) } catch (_: Exception) {}
            if (!endHandled && !stopping && s.isPlaying && s.item != null && !s.item.isRadio) {
                // Right at the end and the time stopped: the end that never came.
                if (s.length > 0 && s.time >= s.length - 1_500 && stuck > 2_500) handleEnd(s)
                // A song whose header claims more length than it has (VBR / damaged end) can freeze short of it with
                // no event at all: time not moving while "playing" and not buffering → it's over, go on.
                else if (s.item.isMusic && s.time > 0 && s.buffering >= 100f &&
                    stuck > (if (s.item.uri.startsWith("content://") || s.item.uri.startsWith("file://")) 5_000L else 10_000L)) handleEnd(s)
            }
            main.postDelayed(this, Idle.period(main, this, 1_000))
        }
    }

    init { main.postDelayed(endWatch, 1_000) }

    /** Artist / album the file's own tags give (when the list didn't have them). */
    private fun readMeta() {
        try {
            val (artist, album) = m3.tagsNow()
            val s = _state.value
            _state.value = s.copy(metaArtist = s.metaArtist.ifEmpty { artist }, metaAlbum = s.metaAlbum.ifEmpty { album })
        } catch (_: Exception) {
        }
    }

    /** Rotate button: how far the playing video's picture is turned (0, 90, 180, 270), kept per file. */
    var videoRot = 0
        private set

    /** Rotate button: turns the picture 90° clockwise (a video filmed the wrong way); reopens at the same spot. */
    fun rotateVideo() {
        val item = _state.value.item ?: return
        if (item.isMusic || item.isRadio) return
        val next = (videoRot + 90) % 360
        if (next == 0) VideoAuto.edit0(item.uri, "rot") else VideoAuto.setInt(item.uri, "rot", next)
        // engine007: the view itself is turned (TextureView), live — no reopen.
        videoRot = next
        rotNow.value = next
        attachedLayout?.let { v -> v.useTexture(videoRot != 0 || pictureFilterOn); videoOutTo(v.active) }
        refreshTracks()
    }

    /** Rotation stored in the playing phone video (0 / 90 / 180 / 270), read with Android's own reader; null = unknown. */
    @Volatile private var fileRot: Int? = null

    /** Phone videos: the recorded rotation and size, read once when the video starts (off the main thread). */
    private fun readFileRotation(item: PlayItem) {
        fileRot = null
        if (item.isMusic || item.isRadio) return
        val u = item.uri
        if (!(u.startsWith("content://") || u.startsWith("file://") || u.startsWith("/"))) return
        Thread {
            val r = try {
                android.media.MediaMetadataRetriever().use { mmr ->
                    if (u.startsWith("/")) mmr.setDataSource(u) else mmr.setDataSource(context, Uri.parse(u))
                    mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
                }
            } catch (_: Exception) { null }
            if (r != null && _state.value.item?.uri == u) { fileRot = r; main.post { refreshTracks() } }
        }.start()
    }

    /** Decoder used for the playing video: "hw" (the phone's decoder; FFmpeg when it can't) or "sw" (FFmpeg first). */
    private var decoderNow = "hw"
    /** The picture as engine007 reports it: size in pixels and pixel shape. */
    private var rawVideoW = 0
    private var rawVideoH = 0
    private var videoPar = 1f

    /** Video format check: the video view in use (null when no video player is open). */
    val videoLayout: VideoView007? get() = attachedLayout

    /** The position bar's top on screen (window px), or null when it's hidden: the subtitles kept above it (request 329). */
    fun subsAbove(barTop: Float?) {
        val v = attachedLayout?.subs ?: return
        if (barTop == null) { v.liftPx = 0; return }
        val loc = IntArray(2); v.getLocationInWindow(loc)
        val gap = (6 * v.resources.displayMetrics.density).toInt()
        v.liftPx = (loc[1] + v.height - barTop.toInt() + gap).coerceIn(0, v.height / 2)
    }

    /** Video format check: everything that decides the picture's size and shape, as label → value. */
    fun formatDiag(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val s = _state.value
        out += "File" to (s.item?.title ?: "-")
        val vf = if (m3Active) m3.videoFormat() else null
        if (vf != null) {
            out += "Stored size" to "${vf.width} × ${vf.height}"
            out += "Pixel aspect" to "%.4f".format(java.util.Locale.US, vf.pixelWidthHeightRatio)
            out += "Stored rotation" to "${vf.rotationDegrees}°"
        } else out += "Video track" to "none"
        out += "engine007 picture size" to "$rawVideoW × $rawVideoH (pixel aspect %.4f)".format(java.util.Locale.US, videoPar)
        out += "File rotation (Android reader)" to (fileRot?.toString() ?: "unknown")
        out += "Rotate button" to "$videoRot°"
        out += "App picture size (videoW × videoH)" to "${s.videoW} × ${s.videoH}" +
            if (s.videoW > 0 && s.videoH > 0) " (aspect %.4f)".format(java.util.Locale.US, s.videoW.toDouble() / s.videoH) else ""
        out += "Format chosen" to scale.name
        out += "Drawn on" to if (attachedLayout?.textureMode == true) "TextureView" else "SurfaceView"
        out += "Decoder" to decoderNow + (if (m3Active) " · " + m3.videoDecoderName() else "")
        return out
    }

    data class VideoNow(val software: Boolean, val codec: String, val w: Int, val h: Int)
    fun videoNow(): VideoNow? {
        val it0 = _state.value.item ?: return null
        if (it0.isMusic || it0.isRadio) return null
        val vf = if (m3Active) m3.videoFormat() else null
        val soft = m3Active && m3.videoDecoderName().startsWith("ffmpeg")
        return VideoNow(soft || decoderNow == "sw", (vf?.codecs ?: vf?.sampleMimeType?.substringAfter('/')).orEmpty(), vf?.width ?: 0, vf?.height ?: 0)
    }

    private fun refreshTracks() {
        val it0 = _state.value.item
        val video = it0 != null && !it0.isMusic && !it0.isRadio
        val at = if (m3Active && video) m3.audioTracks() else emptyList()
        val tt = if (m3Active && video) m3.textTracks() else emptyList()
        val a = if (at.isEmpty()) emptyList() else listOf(Track(-1, "Off")) + at.map { Track(it.id, it.name) }
        val sp = if (!video) emptyList() else listOf(Track(-1, "Off")) + tt.map { Track(it.id, it.name) } +
            subFiles.mapIndexed { i, f -> Track(SUB_FILE_ID + i, f.name) }
        val selA = at.firstOrNull { it.selected }?.id ?: if (at.isEmpty()) -1 else _state.value.audioTrack
        val selT = tt.firstOrNull { it.selected }?.id
        val spu = when {
            subTrack != null -> SUB_FILE_ID + (subTrack?.let { subFiles.indexOf(it) } ?: 0).coerceAtLeast(0)
            selT != null -> selT
            else -> -1
        }
        // Displayed size: pixel aspect (anamorphic DVDs / TV) and the Rotate button included (engine007 turns
        // phone-shot videos by their stored rotation itself).
        var dw = _state.value.videoW; var dh = _state.value.videoH
        if (rawVideoW > 0 && rawVideoH > 0) {
            dw = (rawVideoW * videoPar).toInt(); dh = rawVideoH
            if (videoRot == 90 || videoRot == 270) { val t = dw; dw = dh; dh = t }
        }
        val sizeChanged = dw != _state.value.videoW || dh != _state.value.videoH
        _state.value = _state.value.copy(
            audioTracks = a, spuTracks = sp, audioTrack = selA, spuTrack = spu,
            videoW = dw, videoH = dh,
            length = if (eLength > 0) eLength else _state.value.length,
        )
        if (sizeChanged) refreshSurface()
        restoreTracks()
    }

    /** Every few seconds: the sleep timer's end (radio "now playing" comes from engine007's own callback). */
    private val metaPoller: Runnable = object : Runnable {
        override fun run() {
            try {
                val s = _state.value
                if (s.sleepUntil > 0 && System.currentTimeMillis() >= s.sleepUntil) sleepStop()
            } catch (_: Exception) {
            }
            main.postDelayed(this, Idle.period(main, this, 3000))
        }
    }

    /** Announced song on a station: its album picture (temporary radio pictures folder), else back to the station's own. */
    private fun radioSongChanged(item: PlayItem, np: String) {
        // Whatever form the station announces it in (with or without "Artist - Title"), it is looked up.
        if (np.isBlank()) { _state.value = _state.value.copy(artworkUrl = item.artwork); return }
        bg.launch {
            // Network work off the main thread (it used to run on it, which Android refuses: no picture ever came).
            val f = try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.prj007.sources.media.CoverArt.radioSong(context, np) } } catch (e: Exception) {
                ServerLog.log("radio-pictures", "picture", "web", "", false, "Picture lookup failed for \"$np\": ${e.message}"); null }
            val s = _state.value
            if (s.item === item && s.nowPlaying == np) _state.value = s.copy(artworkUrl = f?.absolutePath ?: item.artwork)
        }
    }

    init {
        main.post(metaPoller)
        try {
            val f = android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            if (android.os.Build.VERSION.SDK_INT >= 33) context.registerReceiver(volumeRx, f, Context.RECEIVER_EXPORTED) else context.registerReceiver(volumeRx, f)
        } catch (_: Exception) {}
    }

    fun saveProgress() {
        val s = _state.value
        val item = s.item ?: return
        if (item.isRadio || item.isMusic || item.startMs >= 0) return   // songs: no resume point kept
        val pos = eTime
        val len = if (eLength > 0) eLength else s.length
        if (pos < 5_000) return
        store.update { st ->
            val list = listOf(RecentItem(item.uri, item.title, pos, len, item.sourceId)) +
                st.recent.filterNot { it.uri == item.uri }
            st.copy(recent = list.take(50))
        }
    }

    private fun startService() {
        // Never while the app is exiting (2026-11-28 19:31, Android 12: the service started again 3 s after Exit — a start
        // asked for while Exit was stopping the player was still waiting when the process ended, and Android carried it out).
        if (app.prj007.App.instance.exiting) return
        try {
            app.prj007.App.instance.servicesOn()
            context.startForegroundService(Intent(context, PlaybackService::class.java))
        } catch (_: Exception) {
        }
    }

    /** minutes > 0: stop after that time; minutes == -1: stop at the end of the current item; 0: off. */
    fun setSleep(minutes: Int) {
        fadeWindowMs = if (minutes >= 30) 420_000L else 120_000L
        if (minutes == -1) main.post { songFadeWindow() }
        val s = _state.value
        _state.value = when {
            minutes > 0 -> s.copy(sleepUntil = System.currentTimeMillis() + minutes * 60_000L, sleepEndOfTrack = false, sleepSongs = 0)
            minutes == -1 -> s.copy(sleepUntil = 0, sleepEndOfTrack = false, sleepSongs = 1)
            else -> s.copy(sleepUntil = 0, sleepEndOfTrack = false, sleepSongs = 0)
        }
    }

    /** Sleep after [n] songs, the playing one included (fewer left in the queue / playlist → it goes on from its beginning). */
    /** Fade length for a sleep after songs: like a timed sleep, from the total time still to play. */
    private fun songFadeWindow() { val t = msToSleep(_state.value); fadeWindowMs = if (t >= 30 * 60_000L) 420_000L else 120_000L }

    fun setSleepSongs(n: Int) {
        _state.value = _state.value.copy(sleepUntil = 0, sleepEndOfTrack = false, sleepSongs = n.coerceIn(1, 999))
        songFadeWindow()
    }

    /**
     * Sleep at the end of this album: its songs are taken from the Library (the album's folder, album order),
     * played from the current song to the album's last one, then playback stops. Returns how many songs that is.
     */
    suspend fun sleepAfterAlbum(): Int {
        fadeWindowMs = 120_000L
        val s = _state.value
        val item = s.item ?: return 0
        val fk = item.folderKey
        val src = store.current.sources.firstOrNull { it.id == item.sourceId }
        val songs: List<PlayItem> = app.prj007.sources.library.MusicLibrary.folderOf(context, item)   // same folder reading as everywhere
        val album = songs.filter { it.isMusic && (item.album.isBlank() || it.album.equals(item.album, true)) }
        val at = album.indexOfFirst { it.uri == item.uri }
        val cur = _state.value
        if (at < 0) {
            // Album not found in the Library: stop after the album's songs that follow in the queue.
            val rest = cur.queue.drop(cur.index + 1).takeWhile { it.album.equals(item.album, true) && it.album.isNotBlank() }
            _state.value = cur.copy(sleepUntil = 0, sleepEndOfTrack = false, sleepSongs = 1 + rest.size)
            songFadeWindow()
            return 1 + rest.size
        }
        // The album folder takes over (user rule): the queue / playlist is set aside and the album plays in its own
        // order from the current song to its last one, then stops. The playing song isn't interrupted.
        val origin = if (fk.startsWith("local:")) Origin("local", title = item.album.ifEmpty { "Album" }, localFolderId = fk.removePrefix("local:"))
            else Origin("folder", sourceId = src?.id ?: "", uri = fk, title = item.album.ifEmpty { "Album" })
        orderedQueue = null
        val q = album.toMutableList().also { it[at] = cur.item ?: it[at] }   // keep the playing item object
        _state.value = cur.copy(queue = q, index = at, origin = origin, sleepUntil = 0, sleepEndOfTrack = false, sleepSongs = album.size - at)
        songFadeWindow()
        return album.size - at
    }

    val isPlaying: Boolean get() = eIsPlaying
    val position: Long get() = eTime
}


/** engine007's play states (the end watch, the players' callers). */
internal const val STATE_PLAYING = 3
internal const val STATE_PAUSED = 4
internal const val STATE_STOPPED = 5
/** Subtitle files added to a video get track ids from here on (below: the tracks inside the video). */
internal const val SUB_FILE_ID = 1000

/** "Artist - Title" as stations announce it → (artist, title); anything else → ("", whole text). */
fun splitNowPlaying(np: String): Pair<String, String> {
    val t = np.trim()
    val i = listOf(" - ", " – ", " — ").map { t.indexOf(it) }.filter { it > 0 }.minOrNull() ?: return "" to t
    return t.substring(0, i).trim() to t.substring(i + 3).trim()
}



