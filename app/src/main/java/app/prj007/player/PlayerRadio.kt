package app.prj007.player
import app.prj007.data.CrashLog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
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
import org.videolan.libvlc.Dialog
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import kotlin.math.log10
import kotlin.math.pow

/*
 * Radio: a station with no sound for 20 s moves to the next one; stations parked while not playing.
 * Part of PlayerController (organisation 2026-12-10): functions on the player, its state stays in PlayerController.
 */

/**
 * A station paused for more than a minute (by you, a call, a notification) lets go of its stream (2026-12-06: mobile
 * data was used while nothing played): a paused live stream still downloads. Play starts it again, live.
 */
@Volatile internal var radioPausedAt = 0L
/** A song / video from the internet paused (02:14): closed like a station, and started again at this place on play. */
@Volatile internal var parkedAt = -1L
internal fun PlayerController.internetItem(it: PlayItem): Boolean {
    val u = it.uri.lowercase()
    if (!(u.startsWith("http://") || u.startsWith("https://"))) return false
    val host = try { android.net.Uri.parse(it.uri).host ?: "" } catch (_: Exception) { "" }
    return !(host == "127.0.0.1" || host == "localhost" || host.startsWith("192.168.") || host.startsWith("10.") ||
        Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(host))
}

/** Play on a parked internet song / video: it starts again where it was. True when that was done. */
internal fun PlayerController.unpark(): Boolean {
    val at = parkedAt
    if (at < 0) return false
    parkedAt = -1L
    val s = _state.value
    if (s.item == null || s.index < 0) return false
    startItem(s.index, at)
    return true
}

/** When the station playing was paused (0 = playing / not a station). */
@Volatile internal var radioPauseBegan = 0L
/**
 * 2026-12-06 11:40: a station played again after more than 15 s of pause (by you, a call, a notification, another app)
 * starts afresh and live: the output's queued sound and libVLC's buffer are thrown away and the stream opened anew.
 * True when that was done.
 */
internal fun PlayerController.radioFresh(): Boolean {
    val s = _state.value
    val item = s.item ?: return false
    val began = radioPauseBegan
    if (!item.isRadio || began <= 0L || System.currentTimeMillis() - began < 15_000L || s.index < 0) return false
    radioPauseBegan = 0L
    NativeAudio.clear()
    ServerLog.log("player", "radio", "", "", true, "\"${item.title}\" played again after ${(System.currentTimeMillis() - began) / 1000} s of pause: buffer cleared, started live")
    startItem(s.index, 0L)
    return true
}

internal fun PlayerController.parkRadio() {
    val s = _state.value
    // How long the sound has been away (for a fresh output stream at the next play, see freshOutputBeforePlay).
    if (s.item != null && !s.isPlaying) { if (pausedSince == 0L) pausedSince = System.currentTimeMillis() } else if (s.isPlaying) pausedSince = 0L
    // The station's pause start (for a fresh, live start after a long pause).
    if (s.item?.isRadio == true && !s.isPlaying) { if (radioPauseBegan == 0L) radioPauseBegan = System.currentTimeMillis() } else radioPauseBegan = 0L
    val item = s.item
    if (item != null && !item.isRadio && internetItem(item) && !s.isPlaying && parkedAt < 0 && s.time > 0) {
        if (try { eState == IMedia.State.Paused } catch (_: Throwable) { false }) {
            if (radioPausedAt == 0L) { radioPausedAt = System.currentTimeMillis(); return }
            if (System.currentTimeMillis() - radioPausedAt > 1_000L) {
                parkedAt = s.time; radioPausedAt = -1L
                endHandled = true; stopping = true
                try { eStop() } catch (_: Throwable) {}
                main.postDelayed({ stopping = false }, 500)
                ServerLog.log("player", "net", "", "", true, "\"${item.title}\" paused: its stream is closed (no internet while paused); play goes on at the same place")
            }
            return
        }
    }
    if (item == null || !item.isRadio || s.isPlaying) { if (parkedAt < 0) radioPausedAt = 0L; return }
    val now = System.currentTimeMillis()
    if (radioPausedAt == 0L) { radioPausedAt = now; return }
    // On mobile data the stream is let go at once (2026-12-06: no traffic while nothing plays); on Wi-Fi after a minute.
    if (radioPausedAt > 0 && now - radioPausedAt > 1_000L) {     // 02:14: at once, on any connection
        radioPausedAt = -1L                                       // once per pause
        try { if (eState == IMedia.State.Paused) { stopping = true; eStop(); main.postDelayed({ stopping = false }, 500) } } catch (_: Throwable) {}
        ServerLog.log("player", "radio", "", "", true, "\"${item.title}\" paused: its stream is closed (no internet while paused); play starts it again")
    }
}

/**
 * A station whose sound is gone for more than 5 s, for any reason — the stream stalled or buffering, the server
 * dropped it, an error, the stream sending only silence (below −66 dBFS), or nothing reaching the output — goes to the
 * next station of the list (the favourites); a station played on its own is stopped. 10 s are allowed to connect at
 * first. Not while paused by you, during an alarm, or while the sleep timer fades out. Every case goes to the Player log.
 */
internal fun PlayerController.checkRadioSound() {
    val s = _state.value
    val item = s.item
    val now = System.currentTimeMillis()
    // 2026-12-06 17:34 (error log: "Paused for a call" 384 times, a reconnect every 4 s during the call): not while the
    // station is paused by anyone — a call, a notification, another app, the timer — nor while its stream is parked.
    if (item == null || !item.isRadio || s.userPaused || sleepClosing || app.prj007.alarm.AlarmEngine.ui.value.phase != "idle" ||
        callPaused || noteVol >= 0 || resumeOnGain || parkedAt >= 0 || inCallMode() || app.prj007.alarm.ClockTimer.run.value.ringing) {
        radioSoundAt = now; return
    }
    // 2026-11-23 08:39 (every station skipped after 15 s): the engine's figures were read even when the sound didn't go
    // through the app's engine (libVLC's own output, e.g. after a fallback) — they stood still, read as "no sound".
    // Now: sound = the stream moving (libVLC's clock) or the engine's output moving; silence only when the engine is
    // the output and has measured the level, and it stayed under −66 dBFS for more than 5 s.
    val st = if (NativeAudio.active) NativeAudio.stats() else null
    val heardMoving = st != null && st.stream == radioStream && st.heard > radioHeard
    if (st != null) { radioHeard = st.heard; radioStream = st.stream }
    // The play clock: libVLC's time events, or its time read directly (some streams send few events).
    val tNow = try { eTime } catch (_: Exception) { -1L }
    val polled = tNow > 0 && tNow != radioTime
    radioTime = tNow
    val clockMoving = (lastTick > 0 && now - lastTick < 2_500) || polled
    // 2026-11-28 01:11: the level-based "silence" gave false skips while there was sound (another Wi-Fi network) — it's
    // gone. A station is skipped only when its stream really stands still: neither libVLC's clock nor the output moves,
    // or an error, for 20 s (after its 15 s to connect).
    val sound = s.isPlaying && s.error.isEmpty() && (clockMoving || heardMoving)
    if (sound) { radioSoundAt = now; radioSkips = 0; radioRetryAt = 0L; return }
    // 2026-12-06: the station's buffer used up (stream stalled): it waits and reconnects for the time set in
    // Settings → Radio (5…30 s, 15 by default) — a reconnect every 5 s — before going to the next station.
    val limit = store.current.settings.radioRetrySec.coerceIn(5, 30) * 1000L
    val stalled = now - radioSoundAt
    if (stalled > 3_000 && stalled <= limit && now - radioRetryAt >= 5_000 && s.index >= 0) {
        radioRetryAt = now
        ServerLog.log("player", "radio", "", "", false, "\"${item.title}\": no sound for ${stalled / 1000} s — reconnecting (next station after ${limit / 1000} s)")
        val keep = radioSoundAt
        startItem(s.index, -1)
        radioSoundAt = keep                                       // the wait counts from the stall, not the reconnect
        return
    }
    if (stalled <= limit) return
    val why = when {
        s.error.isNotEmpty() -> "error: ${s.error}"
        !s.isPlaying -> "the stream stopped"
        !clockMoving && !heardMoving -> if (s.buffering < 100f) "buffering ${s.buffering.toInt()} %" else "the stream doesn't move"
        else -> "silence"
    }
    radioSoundAt = now + 15_000                                   // the next station gets its time to connect
    radioRetryAt = 0L
    val more = s.queue.count { it.isRadio } > 1
    if (more && radioSkips < s.queue.size - 1) {
        radioSkips++
        ServerLog.log("player", "radio", "", "", false, "\"${item.title}\": no sound for ${limit / 1000} s ($why) — next station")
        next()
    } else {
        radioSkips = 0
        ServerLog.log("player", "radio", "", "", false, "\"${item.title}\": no sound for ${limit / 1000} s ($why) — stopped" +
            if (more) " (no station of the list has sound)" else "")
        stop()
        try { app.prj007.ui.ShortNote.hint(if (more) "No station has sound — stopped" else "\"${item.title}\" has no sound — stopped") } catch (_: Exception) {}
    }
}
