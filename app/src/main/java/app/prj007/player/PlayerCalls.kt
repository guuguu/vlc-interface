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
 * Calls and notifications: pause for a call or a notification sound, and back afterwards.
 * Part of PlayerController (organisation 2026-12-10): functions on the player, its state stays in PlayerController.
 */

/**
 * Calls of any app pause the players (2026-11-30 19:28: a WhatsApp call didn't). Not every call app takes the sound
 * from the players, so the phone's call state is watched too (ringing, in a call, in a voice / video call), once a
 * second while something plays or a call paused it — Android 10 has no notice for it. Paused by a call: plays on
 * when the call is over (not if paused by hand in between).
 */
/** Paused for a notification: the phone volume and the output device then, put back after it. */
@Volatile internal var noteVol = -1
internal fun PlayerController.notePause() {
    if (!eIsPlaying) return
    noteVol = try { app.prj007.App.instance.output.volumePercent() } catch (_: Throwable) { -1 }
    resumeOnGain = true; ePause()
}

/**
 * 2026-12-06 22:09 ("accelerate the output recovery and minimise these cases"): after the sound was taken away for a
 * while (a notification, another app's video, a call, a pause over 2 s), the app's own sound stream is opened anew
 * right before playing on — a stream another app's sound left stuck no longer has to be found out by the "no sound"
 * check (and played through libVLC meanwhile, without your Preamp / Loudness). Then checked quickly.
 */
@Volatile internal var pausedSince = 0L
internal fun PlayerController.freshOutputBeforePlay() {
    val since = pausedSince
    pausedSince = 0L
    // engine007: its corrections put on again before the sound (this used to return before them).
    if (m3Active) { applySoundChain(); return }
    if (!NativeAudio.active) { if (store.current.settings.soundEngine != "libvlc") main.postDelayed({ if (!NativeAudio.active) applySoundEngine() }, 300); return }
    if (since > 0L && System.currentTimeMillis() - since > 2_000) NativeAudio.outputChanged()
    applySoundChain()
    main.postDelayed({ watchSound() }, 300)
}

internal fun PlayerController.restoreAfterNote() {
    val out = app.prj007.App.instance.outputOrNull() ?: return
    try { out.refresh(); out.reapply() } catch (_: Throwable) {}
    if (noteVol >= 0) { try { if (out.volumePercent() != noteVol) out.setVolumePercent(noteVol) } catch (_: Throwable) {}; noteVol = -1 }
}

@Volatile internal var callPaused = false
/** Played by hand during a call: that call doesn't pause it again. */
@Volatile internal var callOverride = false
internal fun PlayerController.inCallMode(): Boolean = try {
    am.mode == AudioManager.MODE_RINGTONE || am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION
        || (android.os.Build.VERSION.SDK_INT >= 30 && am.mode == AudioManager.MODE_CALL_SCREENING)
} catch (_: Exception) { false }

internal fun PlayerController.callPause() {
    if (!eIsPlaying || callOverride) return
    val mode = try { when (am.mode) { AudioManager.MODE_RINGTONE -> "ringing"; AudioManager.MODE_IN_CALL -> "phone call"
        AudioManager.MODE_IN_COMMUNICATION -> "app call (WhatsApp, Meet …)"; else -> "call screening" } } catch (_: Exception) { "?" }
    callPaused = true; resumeOnGain = false; ePause()
    try { ServerLog.log(CrashLog.KEY, "info", "player", "", false, "Paused for a call ($mode)") } catch (_: Exception) {}
}
