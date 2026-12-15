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
                HalfVol.clear()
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
// Half the old step (request 316): 1/30 instead of 1/15.
fun PlayerController.stepAppVolume(up: Boolean): Int { setAppVolume(appVolume + if (up) 0.0333f else -0.0333f); return Math.round(appVolume * 100) }


/**
 * Android's media volume in half steps (2026-12-15 18:47, request 316: "all the volume scroll steps … doubled as number,
 * dividing the current steps in two"). Android has a fixed number of steps; a half step is the step above with the app's
 * own sound lowered by half that step's dB (Android's own volume table for the device that plays). Positions run 0 … 2 × max.
 * Not in Bluetooth quality mode (the app's own level stays at 100 % there): whole Android steps as before.
 * Anything else that sets Android's volume (its own panel, the start volume) puts it back on a whole step.
 */
object HalfVol {
    /** The app's factor for the half step (1 = on a whole step). */
    @Volatile var k = 1f
        private set
    /** The Android step the half step belongs to (−1 = none). */
    @Volatile private var at = -1
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var raise: Runnable? = null
    /** The position asked while Android's raise waits (quick presses carry on from it). */
    @Volatile private var pending = -1

    fun usable() = !BtQuality.on()
    private fun am(ctx: android.content.Context) = ctx.getSystemService(android.media.AudioManager::class.java)
    fun max(ctx: android.content.Context) = am(ctx).getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    /** Where the volume is now, in half steps (0 … 2 × max). */
    fun pos(ctx: android.content.Context): Int {
        if (raise != null && pending >= 0) return pending
        val i = am(ctx).getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        return i * 2 - if (k < 1f && at == i && i > 0) 1 else 0
    }
    fun percent(ctx: android.content.Context) = pos(ctx) * 100 / (2 * max(ctx))

    /** Android's volume changed (its broadcast): moved by something else → back on a whole step. */
    fun androidChanged(index: Int) { if (index != at && k < 1f) clear() }
    fun clear() { raise?.let { main.removeCallbacks(it) }; raise = null; at = -1; setK(1f) }

    private fun setK(v: Float) {
        if (v == k) return
        k = v
        try { app.prj007.App.instance.player.halfVolChanged() } catch (_: Exception) {}
    }

    /** Half of step [i]'s height in dB on the device that plays (3 dB when Android's table gives nothing usable). */
    private fun halfDb(ctx: android.content.Context, i: Int): Float {
        val a = am(ctx)
        val type = try {
            val id = app.prj007.App.instance.output.active?.id ?: 0
            a.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == id }?.type
        } catch (_: Exception) { null } ?: android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        val gap = try {
            val hi = a.getStreamVolumeDb(android.media.AudioManager.STREAM_MUSIC, i, type)
            val lo = a.getStreamVolumeDb(android.media.AudioManager.STREAM_MUSIC, i - 1, type)
            hi - lo
        } catch (_: Exception) { Float.NaN }
        return (if (gap.isFinite() && gap > 0.2f && gap < 20f) gap else 3f) / 2f
    }

    /**
     * Goes to half-step position [p]. The app's level is heard after its short output buffer, Android's at once: when
     * the step goes up into a half step, the app lowers first and Android follows 0.4 s later, so it never jumps over.
     * Returns false when Android refused to raise the volume (its hearing-protection warning).
     */
    fun go(ctx: android.content.Context, p: Int, showUi: Boolean): Boolean {
        val a = am(ctx); val m = max(ctx)
        val q = p.coerceIn(0, 2 * m)
        val idx = (q + 1) / 2
        val half = q % 2 == 1
        val cur = a.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        raise?.let { main.removeCallbacks(it) }; raise = null; pending = -1
        val flags = if (showUi) android.media.AudioManager.FLAG_SHOW_UI else 0
        at = if (half) idx else -1
        val newK = if (half) Math.pow(10.0, -halfDb(ctx, idx) / 20.0).toFloat() else 1f
        if (idx > cur && half) {
            setK(newK)
            val r = Runnable {
                raise = null; pending = -1
                a.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, idx, flags)
                if (a.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) < idx) {
                    clear()
                    a.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_RAISE, android.media.AudioManager.FLAG_SHOW_UI)
                }
            }
            raise = r; pending = q; main.postDelayed(r, 400)
            return true
        }
        if (idx != cur) a.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, idx, flags)
        else if (showUi) a.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_SAME, flags)
        setK(newK)
        if (idx > cur && a.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) < idx) { clear(); return false }
        return true
    }
}

/** The half-step factor changed: the app's level follows (request 316). */
fun PlayerController.halfVolChanged() = main.post { appVolOut(if (sleepClosing) 0f else appVolume * fadeK) }
