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
 * NAS queue: songs on a NAS that is off, back, restored or pruned; the kept queue restored at start.
 * Part of PlayerController (organisation 2026-12-10): functions on the player, its state stays in PlayerController.
 */

internal fun PlayerController.nasOff(it: PlayItem): Boolean {
    val u = it.uri
    if (it.isRadio || !u.contains("://") || u.startsWith("content://") || u.startsWith("file://")) return false
    if (u.startsWith("plex://")) return app.prj007.sources.plex.Plex.offline(u)       // a Plex server that doesn't answer: like a NAS that's off
    val key = u.substringBefore("://") + "://" + u.substringAfter("://").split('/').take(2).joinToString("/") + "|" + it.user
    synchronized(nasOffMemo) {
        val now = System.currentTimeMillis()
        if (now - nasOffMemoAt > 1_000) { nasOffMemo.clear(); nasOffMemoAt = now }
        nasOffMemo[key]?.let { v -> return v }
    }
    val v = app.prj007.sources.net.VpnLink.waitsForUse(u) || app.prj007.sources.net.VpnLink.ignored(u) ||
        try { app.prj007.sources.library.NetIndex.blockedNow(it) } catch (_: Exception) { false }
    synchronized(nasOffMemo) { nasOffMemo[key] = v }
    return v
}

/** "NAS offline", 3 s, nothing logged (a song picked by hand). */
/**
 * The "NAS offline / inaccessible" messages (2026-11-28 01:09: no spam): once per session at most, and only with songs
 * or videos — never while the radio plays.
 */
@Volatile private var nasNoted = false
internal fun PlayerController.nasNoteOk(): Boolean {
    if (_state.value.item?.isRadio == true || nasNoted) return false
    nasNoted = true; return true
}

internal fun PlayerController.nasOfflineToast() = main.post {
    if (!nasNoteOk()) return@post
    val t = android.widget.Toast.makeText(context, "NAS offline", android.widget.Toast.LENGTH_LONG); t.show()
    main.postDelayed({ t.cancel() }, 3_000)
}

/** A NAS back on line: a NAS item that had stopped on an error is opened again at its place (no app restart needed). */
// A short wait first: the share's connection settles before the song is opened again (no race with the monitor).
fun PlayerController.nasBack() = main.postDelayed({ nasBackNow() }, 1500)

internal fun PlayerController.nasBackNow() = main.post {
    nasDownNoted = false
    val s = _state.value
    val item = s.item ?: return@post
    if (item.isRadio || item.uri.startsWith("content://") || item.uri.startsWith("file://")) return@post
    if (s.error.isNotEmpty() && !s.userPaused && !nasOff(item)) {
        ServerLog.log("player", "nas", "", "", true, "NAS back on line: \"${item.title}\" opened again")
        startItem(s.index, s.time.coerceAtLeast(0))
    }
}

fun PlayerController.restoreNas() = main.post {
    nasDownNoted = false
    val s = _state.value
    val full = fullList.filterNot { nasOff(it) }
    if (full.isEmpty() || s.item?.isRadio == true) return@post
    val have = s.queue.map { qKey(it) }.toHashSet()
    if (full.all { qKey(it) in have }) return@post
    val cur = s.queue.getOrNull(s.index)
    // Songs added to the queue later (not in the list) are kept at the end.
    val fullKeys = full.map { qKey(it) }.toHashSet()
    val extra = s.queue.filter { qKey(it) !in fullKeys }
    // One look-up table, not a search of the whole queue for each of its songs (≈ 7000² before: 3.7 s, 23:12).
    val inQueue = HashMap<Any, PlayItem>(); s.queue.forEach { q -> inQueue.putIfAbsent(qKey(q), q) }
    val ordered = (full.map { f -> inQueue[qKey(f)] ?: f }) + extra
    if (store.current.settings.shuffle && orderedQueue != null && cur != null && !isVideo(cur)) {
        orderedQueue = ordered
        val played = s.queue.take(s.index + 1)
        val playedKeys = played.map { qKey(it) }.toHashSet()
        val q = played + ordered.filter { qKey(it) !in playedKeys }.shuffled()
        _state.value = s.copy(queue = q, index = s.index)
    } else {
        val idx = cur?.let { c -> ordered.indexOfFirst { it === c } }?.takeIf { it >= 0 } ?: 0
        _state.value = s.copy(queue = ordered, index = idx)
    }
    app.prj007.data.ServerLog.log("player", "nas-back", "", "", true, "NAS usable: list reloaded with its NAS songs (${ordered.size})")
}

/** App start: the queue kept over the restart, its song ready and paused at [time]. */
/** Phone capabilities' NAS speed test (2026-12-08 23:41): a NAS song of the list usable now (a FLAC first) and where
 *  the player reads it — never the copy cached on the phone. */
fun PlayerController.nasTestTarget(): Pair<PlayItem, String>? {
    val all = (_state.value.queue + fullList).filter { p -> p.isMusic && (p.uri.startsWith("smb://") || p.uri.startsWith("sftp://")) }
    val it = all.firstOrNull { p -> p.ext.equals("flac", true) && !nasOff(p) } ?: all.firstOrNull { p -> !nasOff(p) } ?: return null
    val url = try { m3SourceFor(it, noCache = true) } catch (_: Exception) { return null }
    return it to url
}

// 2026-12-09 01:12 (freeze watch: 0.5–0.8 s at the app's start): the kept lists (~7000 songs) are checked for unreadable
// files in the background first (the answers are remembered), so the screen's thread only reads the answers.
fun PlayerController.restoreQueue(q0: List<PlayItem>, index0: Int, time0: Long, origin: Origin, ordered0: List<PlayItem>?, force: Boolean = false,
                 full0: List<PlayItem>? = null) {
    // 2026-12-10 (0.8.0 error log, 09:30:52): the screen still stopped 0.4 s here — every kept song was checked again on
    // the screen's thread. Now all the checking and filtering is done on this background thread; the screen's thread
    // only puts the ready lists in place.
    Thread({
        try {
            // Unreadable files kept from last time are dropped (01:08); the playing one gone → the next one, from its start.
            val q = q0.filter { readable(it) }
            if (q.isEmpty()) return@Thread
            val cur0 = q0.getOrNull(index0)
            val index = cur0?.let { c -> q.indexOf(c).takeIf { it >= 0 } } ?: q0.take(index0).count { readable(it) }.coerceAtMost(q.size - 1)
            val time = if (cur0 != null && q.getOrNull(index) === cur0) time0 else 0L
            val ordered = ordered0?.filter { readable(it) }
            // No whole list kept (a queue kept before 2026-12-08 18:07) but it came from a saved playlist: the playlist itself.
            val fromPlaylist = if (full0 == null && origin.kind == "playlist" && origin.playlistId.isNotEmpty()) try {
                store.current.playlists.firstOrNull { it.id == origin.playlistId }?.items?.map { app.prj007.sources.library.MusicLibrary.fromPlEntry(it) }
                    ?.filter { !it.isRadio && readable(it) }?.takeIf { it.size > q.size }
            } catch (_: Exception) { null } else null
            val full = (full0?.filter { readable(it) }?.takeIf { it.isNotEmpty() } ?: fromPlaylist ?: ordered ?: q).filter { !it.isRadio }
            restoreQueueNow(q, index, time, origin, ordered, force, full)
        } catch (_: Throwable) {}
    }, "prj007-restore").apply { isDaemon = true }.start()
}

/** The checked lists put in place (screen's thread; nothing is read or checked here). */
internal fun PlayerController.restoreQueueNow(q: List<PlayItem>, index: Int, time: Long, origin: Origin, ordered: List<PlayItem>?, force: Boolean,
                 full: List<PlayItem>) = main.post {
    if (_state.value.item != null && !force) return@post        // something was started meanwhile: kept
    _state.value.let { pv -> if (pv.item != null) { QueueKeeper.save(pv, orderedQueue); ePause() } }
    orderedQueue = ordered
    // The whole list kept with the queue (its NAS songs too, 17:57), else the queue as it was.
    fullList = full
    _state.value = PlayerState(queue = q, index = index, origin = origin)
    if (nasOff(q[index])) { pruneNas(); return@post }           // NAS not usable now: the next local song
    startPaused = true
    appVolOut(0f)
    startItem(index, if (q[index].isRadio) -1 else time.coerceAtLeast(0))
    // The other NAS items of the queue kept from last time don't come back while the NAS can't be used (19:35);
    // NAS usable now: the list's NAS songs left out before the restart come back to their places (17:57).
    if (q.any { nasOff(it) }) pruneNas() else if (fullList.size > q.size) restoreNas()
}

/** NAS not usable (VPN-NAS off, VPN down …): the queue is refreshed to local songs only. */
fun PlayerController.pruneNas() = main.post {
    val s = _state.value
    if (s.queue.none { nasOff(it) }) return@post
    // A video queue (2026-11-22 19:40) is never cleared: it stays as it is, and a short pop-up says the NAS can't be
    // reached (once per drop; again after it was back).
    if (isVideo(s.item) || (s.item == null && s.queue.any { isVideo(it) })) {
        if (!nasDownNoted) { nasDownNoted = true
            if (nasNoteOk()) try { app.prj007.ui.ShortNote.hint("NAS is inaccessible") } catch (_: Exception) {} }
        return@post
    }
    val cur = s.queue.getOrNull(s.index)
    // A NAS song that is really playing (its clock moving) is never cut (2026-11-28 01:24): it plays on, only the rest
    // of the list follows the NAS state.
    val flowing = s.isPlaying && lastTick > 0 && System.currentTimeMillis() - lastTick < 3_000
    // VPN-NAS off: the list keeps only local songs; a NAS song playing now stops and the next local one starts.
    if (cur != null && nasOff(cur) && !flowing) {
        val next = s.queue.drop(s.index + 1).firstOrNull { !nasOff(it) } ?: s.queue.take(s.index).firstOrNull { !nasOff(it) }
        val q = s.queue.filter { !nasOff(it) }
        orderedQueue = orderedQueue?.filter { !nasOff(it) }
        if (q.isEmpty() || next == null) {
            stopping = true; eStop(); main.postDelayed({ stopping = false }, 300)
            _state.value = s.copy(queue = listOf(cur), index = 0, isPlaying = false, error = "NAS offline: no local songs in this list")
            return@post
        }
        _state.value = s.copy(queue = q, index = q.indexOfFirst { it === next }.coerceAtLeast(0))
        if (!s.isPlaying) startPaused = true                     // paused: the local song waits ready
        startItem(_state.value.index, -1)
        return@post
    }
    val q = s.queue.filter { it === cur || !nasOff(it) }
    orderedQueue = orderedQueue?.filter { it === cur || !nasOff(it) }
    _state.value = s.copy(queue = q, index = q.indexOfFirst { it === cur }.coerceAtLeast(0))
}
