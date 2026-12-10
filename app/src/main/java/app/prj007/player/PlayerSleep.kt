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
 * Sleep timer: the fade before sleep and the time left.
 * Part of PlayerController (organisation 2026-12-10): functions on the player, its state stays in PlayerController.
 */

internal fun PlayerController.applyFade(k: Float) {
    if (k == fadeK) return
    fadeK = k
    appVolOut(appVolume * k)
    if (!ducked) eSetVolume((100 * k).toInt())
}

/** Milliseconds until sleep stops playback, or -1 when no sleep is set (or the end isn't known yet). */
internal fun PlayerController.msToSleep(s: PlayerState): Long = when {
    s.sleepUntil > 0 -> s.sleepUntil - System.currentTimeMillis()
    // Songs (after 1 song / this album / N songs): rest of this song + the songs still to come before it stops,
    // so the fade runs across them exactly as for a timed sleep.
    s.sleepEndOfTrack || s.sleepSongs >= 1 -> {
        val item = s.item
        val len = if (item != null && item.endMs > 0) item.endMs - item.startMs else s.length
        if (item == null || len <= 0) -1 else {
            var total = (len - (s.time - maxOf(item.startMs, 0L))).coerceAtLeast(0)
            var n = if (s.sleepEndOfTrack) 0 else s.sleepSongs - 1
            var i = s.index + 1
            while (n > 0 && s.queue.isNotEmpty()) {
                if (i >= s.queue.size) i = 0                      // fewer left: it goes on from the beginning
                val q = s.queue[i]
                total += (if (q.endMs > 0) q.endMs - q.startMs else q.durationMs).coerceAtLeast(0)
                i++; n--
            }
            total
        }
    }
    else -> -1
}
