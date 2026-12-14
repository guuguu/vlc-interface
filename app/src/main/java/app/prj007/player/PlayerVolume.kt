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
import kotlin.math.log10
import kotlin.math.pow

/*
 * Volume: start volume after inactivity, after a video, the app's own volume.
 * Part of PlayerController (organisation 2026-12-10): functions on the player, its state stays in PlayerController.
 */

/**
 * Settings → Audio → "Reset volume after": nothing played for that many minutes → right before the next sound the
 * volume goes back to the Start volume on the output in use (and the app's own volume on a device it picked to 100 %);
 * the Preamp (everything) is a setting and stays as set. Never while an alarm rings (it sets its own volume).
 * Done at the next sound, not while idle, so other apps' sound on the phone isn't changed meanwhile.
 */
internal fun PlayerController.volumeAfterIdle() {
    if (startPaused) return                                    // loaded paused: nothing heard yet — at the first play
    // The app's first sound since the process started (2026-12-08 17:27): the volume decided at the start — the start
    // volume (fresh start, after an update, after Exit beyond "Reset volume after") or the one kept over a short
    // hiccup — is set now, right before the sound, not when the process started (Android also starts it in the
    // background, e.g. after an update to set the alarms again, and a volume set by hand after that was what played).
    val a = app.prj007.App.instance
    val pend = a.pendingVolPct
    if (pend >= 0 && app.prj007.alarm.AlarmEngine.ui.value.phase == "idle") {
        a.pendingVolPct = -1
        idleSince = System.currentTimeMillis()
        if (a.pendingIsStart) {
            val out = a.output
            val name = try { out.active?.name ?: "" } catch (_: Exception) { "" }
            if (out.overriding) {
                val streamPct = try { out.volumePercent() } catch (_: Exception) { 100 }
                setAppVolume(if (streamPct <= 0) 1f else pend / streamPct.toFloat())
            } else {
                try { a.applyStartVolume() } catch (_: Exception) {}
                setAppVolume(1f)
            }
            ServerLog.log("player", "volume", "", "", true, "First sound since the app started (${a.pendingWhy}): ${name.ifEmpty { "the output" }} set to the start volume ($pend %)")
            lowStartNote(pend, when (a.pendingWhy) { "app updated" -> "after the app's update"; "after Exit" -> "after Exit"; else -> "at the app's start" })
        } else {
            try {
                val am2 = context.getSystemService(android.media.AudioManager::class.java)
                val max = am2.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
                am2.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, Math.round(pend * max / 100f), 0)
            } catch (_: Exception) {}
            ServerLog.log("player", "volume", "", "", true, "First sound since the app started (${a.pendingWhy}): volume kept as before ($pend %)")
        }
        return
    }
    val min = store.current.settings.idleResetMin
    val since = idleSince
    if (min <= 0 || since == 0L || System.currentTimeMillis() - since < min * 60_000L) return
    if (app.prj007.alarm.AlarmEngine.ui.value.phase != "idle") return
    idleSince = System.currentTimeMillis()
    val start = store.current.settings.startVolume.coerceIn(0, 100)
    val out = app.prj007.App.instance.output
    val name = try { out.active?.name ?: "" } catch (_: Exception) { "" }
    // 2026-11-23 00:55 (it worked once, then never): on an output the app picked itself (not the one Android routes
    // media to) the phone's volume belongs to Android's output, so setting it changed nothing heard — and the app's own
    // volume was even put up to 100 %. There the app's own volume now takes the level instead.
    if (out.overriding) {
        val streamPct = try { out.volumePercent() } catch (_: Exception) { 100 }
        setAppVolume(if (streamPct <= 0) 1f else start / streamPct.toFloat())
        ServerLog.log("player", "volume", "", "", true, "Nothing played for $min min or more: $name (picked in the app) set back to the start volume ($start %) with the app's own volume")
    } else {
        try { app.prj007.App.instance.applyStartVolume() } catch (_: Exception) {}
        setAppVolume(1f)
        ServerLog.log("player", "volume", "", "", true, "Nothing played for $min min or more: ${name.ifEmpty { "the output" }} set back to the start volume ($start %)")
    }
    lowStartNote(start, "after $min min with nothing playing")
}

/** A start volume this low may not be heard (request 302). */
internal const val LOW_START_PCT = 20

/**
 * 2026-12-14 15:32 (request 302: "add a pop-up to say, you need to increase global volume after restart, whenever is the
 * case"): the start volume was just put on and it's low ([LOW_START_PCT] % or less) — after an update it played at 3 %
 * and seemed silent. A pop-up says so, and how to raise it.
 */
internal fun PlayerController.lowStartNote(pct: Int, why: String) {
    if (pct > LOW_START_PCT) return
    startVolNote.value = "The phone's volume was set to the Start volume, $pct %, $why.\n\n" +
        "If you hear little or nothing, raise it with the phone's volume buttons — or choose a higher Start volume in Settings → Audio."
}

internal fun PlayerController.volumeAfterVideo(item: PlayItem) {
    val kind = if (item.isRadio) "radio" else if (item.isMusic) "songs" else "video"
    val was = lastKindStarted; lastKindStarted = kind
    if (was != "video" || kind == "video") return
    if (app.prj007.alarm.AlarmEngine.ui.value.phase != "idle") return
    val start = store.current.settings.startVolume.coerceIn(0, 100)
    val out = app.prj007.App.instance.output
    if (out.overriding) {
        val streamPct = try { out.volumePercent() } catch (_: Exception) { 100 }
        setAppVolume(if (streamPct <= 0) 1f else start / streamPct.toFloat())
    } else {
        try { app.prj007.App.instance.applyStartVolume() } catch (_: Exception) {}
        setAppVolume(1f)
    }
    ServerLog.log("player", "volume", "", "", true, "Back from a video to ${if (kind == "radio") "the radio" else "songs"}: start volume ($start %) set")
}

/** Silence the app's sound for [ms] (an output change while its volume is set), then the volume as it is then. */
fun PlayerController.muteFor(ms: Long) {
    appVolOut(0f)
    main.postDelayed({ appVolOut(if (sleepClosing) 0f else appVolume * fadeK) }, ms)
}

fun PlayerController.setAppVolume(v: Float) {
    // Bluetooth quality mode: the app's own (digital) volume stays at 100 %; the device volume does the rest.
    appVolume = if (BtQuality.on()) 1f else v.coerceIn(0f, 2f)
    appVolOut(if (sleepClosing) 0f else appVolume * fadeK)
    if (store.current.settings.trebleFlatPct > 0) applySoundChain()      // treble flattening follows the app's volume too
}

/** Volume buttons / swipe step while the app plays on its own picked device. Returns the new percent (100 = as set). */
fun PlayerController.stepAppVolume(up: Boolean): Int { setAppVolume(appVolume + if (up) 0.0667f else -0.0667f); return (appVolume * 100).toInt() }
