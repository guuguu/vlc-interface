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
import app.prj007.player.PlayerController.JoinPlan

/*
 * Between songs: gapless or crossfade (one or the other), beat sync, end of a song.
 * Part of PlayerController (organisation 2026-12-10): functions on the player, its state stays in PlayerController.
 */

/** The song that will follow the one playing, if a gapless / crossfade hand-over can be prepared for it; else null. */
internal fun PlayerController.peekNext(s: PlayerState): PlayItem? {
    val cur = s.item ?: return null
    val set = store.current.settings
    if (!cur.isMusic || !m3Active || set.repeat == "one" || s.sleepEndOfTrack || s.sleepSongs == 1 || startPaused || BatteryGuard.blocked(silent = true)) return null
    val q = s.queue
    val k0 = when {
        s.index + 1 < q.size -> s.index + 1
        // Round to the first item (sequential only: a random order is drawn anew at the round, then it plays as usual).
        set.repeat != "stop" && !set.shuffle && q.size > 1 -> 0
        else -> return null
    }
    val n0 = q.getOrNull(otherThanCurrent(s, k0, 1)) ?: return null
    val n = app.prj007.ui.SongsCache.localTwin(n0) ?: n0
    if (!n.isMusic || !useM3(n) || nasOff(n) || n.uri == cur.uri) return null
    if (skippedPlaces.isNotEmpty() && placeOf(n) in skippedPlaces) return null
    if (NetGuard.blocked() && NetGuard.needsInternet(n.uri)) return null
    return n
}

/** The next song's level against the one playing (dB), as the sound chain will set it: its ReplayGain (or the
 *  "no ReplayGain" level), its own Preamp, the clip protection on its peak. */
internal fun PlayerController.levelDelta(n: PlayItem): Float {
    if (!appDsp()) return 0f
    val st = store.current; val set = st.settings
    var rg = 0f; var peak = 0f
    if (set.rgMode != "off") {
        val k = app.prj007.sources.replaygain.ReplayGain.known(n.uri)
        val album = rgModeFor(_state.value.copy(item = n)) == "album"
        val g = if (album) k?.albumGain ?: k?.trackGain else k?.trackGain ?: k?.albumGain
        val pk = if (album) k?.albumPeak ?: k?.trackPeak else k?.trackPeak ?: k?.albumPeak
        rg = if (g == null) noRgDb(n) else {
            var d = g + set.rgPreampDb
            if (set.rgClipProtect && pk != null && pk > 0f) { d = minOf(d, -20f * log10(pk)); peak = pk }
            d
        }
    }
    val pre = if (set.toneSliders) ToneStore.getPreOn(n.uri, try { app.prj007.App.instance.output.active?.name ?: "" } catch (_: Exception) { "" })
        ?: ToneStore.getPre(n.uri) ?: set.songPreLast else 0f
    var total = (set.preampDb + devPre() + rg + pre + deviceLoudComp()).coerceIn(-36f, 12f)
    if (set.rgClipProtect && peak > 0f) total = minOf(total, -20f * log10(peak))
    return total - lastTotalDb
}

/** Every tick of the song heard (engine007): queues the next song (gapless) or prepares / starts the crossfade. */
internal fun PlayerController.joinTick(ms: Long) {
    val s = _state.value
    val mode = store.current.settings.songJoin
    if (mode != "gapless" && gapItem != null) clearGap()
    if (mode != "crossfade" && plan != null) cancelPlan()
    if (!s.isPlaying || s.item?.isMusic != true || !m3Active || s.length <= 0) return
    val left = s.length - ms
    when (mode) {
        "gapless" -> if (left < 30_000) {
            val n = peekNext(s)
            if (n?.uri != gapItem?.uri) {
                gapItem = n
                gapUrl = n?.let { try { m3UrlFor(it) } catch (_: Exception) { null } }
                if (gapUrl == null) gapItem = null
                gapItem?.let { ServerLog.log("player", "gapless", "", "", true, "\"${it.title}\" queued to follow \"${s.item?.title}\" without a gap", it.uri) }
            }
            m3.setNext(gapUrl, gapItem?.let { levelDelta(it) } ?: Float.NaN)
        }
        "crossfade" -> crossTick(s, ms)
    }
}

internal fun PlayerController.clearGap() { gapItem = null; gapUrl = null; m3Cur?.setNext(null, Float.NaN) }

/** Crossfade length for the song playing ([len]) into [next]: the setting, at most a third of either song. */
internal fun PlayerController.fadeLen(len: Long, next: PlayItem?): Long {
    var f = store.current.settings.crossfadeSec.coerceIn(1, 12) * 1000L
    f = minOf(f, len / 3)
    next?.durationMs?.takeIf { it > 0 }?.let { f = minOf(f, it / 3) }
    return f
}

internal fun PlayerController.crossTick(s: PlayerState, ms: Long) {
    if (fadeOut != null) return
    val cur = s.item ?: return
    val len = s.length; val left = len - ms
    val p = plan
    if (p != null && (p.from !== cur || left > p.fadeMs + 10_000 || peekNext(s)?.uri != p.item.uri)) { cancelPlan(); return }
    if (p == null) {
        val n = peekNext(s) ?: return
        val f = fadeLen(len, n)
        // Prepared 8 s ahead (the next song's start is looked at, then it's opened paused); too late → ends as usual.
        if (f < 1000 || left > f + 8_000 || left < f + 2_000) return
        val url = try { m3UrlFor(n) } catch (_: Exception) { return }
        val np = JoinPlan(cur, n, url, f); plan = np
        val beat = store.current.settings.beatSync
        bg.launch(kotlinx.coroutines.Dispatchers.IO) {
            // Beat sync: where the next song's first sound is (its silence before it is skipped, so that sound can land on a beat).
            // More than 3 s of silence (a hidden intro, a spoken start): left as it is.
            val lead = (if (beat) try { BeatSync.leadInMs(context, url) } catch (_: Exception) { 0L } else 0L).let { if (it > 3_000) 0L else it }
            main.post { if (plan === np) { np.lead = lead; openSpare(np) } }
        }
        return
    }
    if (!p.opened || p.scheduled || left > p.fadeMs + 1_500) return
    val a = m3
    val target = a.wallAt(len - p.fadeMs) ?: return
    val endWall = a.wallAt(len) ?: return
    var start = target
    if (store.current.settings.beatSync && kotlin.math.abs(s.rate - 1f) < 0.01f) {
        // The beat nearest the planned start (before or after it), from the bass of the last 6 s of the song.
        a.nextBeat(target)?.let { (_, per) ->
            a.nextBeat(target - per / 2)?.let { (b, _) -> if (b < endWall - 1_000) { start = b; p.beat = true } }
        }
    }
    val pre = (p.lead - p.startPos).coerceAtLeast(0L)
    val now = nowMs()
    val fire = start - pre
    p.scheduled = true; p.beatWall = start
    main.postDelayed({ startFade(p) }, (fire - now).coerceAtLeast(0L))
}

/** The next song opened paused on the spare player, silent, its level set as the sound chain will set it. */
internal fun PlayerController.openSpare(p: JoinPlan) {
    val cur = m3Cur ?: return
    val b = m3Spare ?: makeM3().also { m3Spare = it }
    b.duck = cur.duck; b.appVol = cur.appVol; b.fade = 0f
    b.setBits(store.current.settings.m3Bits)
    b.dsp.visOn = false
    val dl = levelDelta(p.item)
    cur.dsp.copyTo(b.dsp, dl)
    try { app.prj007.data.ServerLog.log("sound-engine", "level", "", "", true,
        "Crossfade ready: \"${p.item.title}\" set ${"%+.1f".format(java.util.Locale.US, dl)} dB against \"${p.from.title}\" (ReplayGain ${if (app.prj007.sources.replaygain.ReplayGain.known(p.item.uri) != null) "known" else "not known yet — the no-ReplayGain level"}), song headroom now ${"%.1f".format(java.util.Locale.US, UserEqTarget.headroomDb)} dB") } catch (_: Exception) {}
    p.startPos = (p.lead - 60L).coerceAtLeast(0L)
    b.open(p.url, p.startPos, play = false)
    p.opened = true
}

internal fun PlayerController.startFade(p: JoinPlan) {
    if (plan !== p) return
    plan = null
    val a = m3Cur ?: return; val b = m3Spare ?: return
    val s = _state.value
    if (s.item !== p.from || !a.isPlaying || !b.ready) { if (b !== fadeOut) b.stop(); return }   // ends as usual
    val left = (s.length - a.time).coerceAtLeast(300L)
    b.fade = 0f; b.play()
    a.dsp.visOn = false; b.dsp.visOn = true
    m3Cur = b; m3Spare = a
    fadeOut = a; fadeMs = minOf(p.fadeMs, left); fadeT0 = nowMs()
    main.post(fadeStep)
    ServerLog.log("player", "crossfade", "", "", true, "\"${p.from.title}\" → \"${p.item.title}\": ${fadeMs / 100 / 10.0} s crossfade" +
        (if (p.beat) " on a beat" else "") + (if (p.lead > 100) ", ${p.lead} ms of silence at its start skipped" else ""), p.item.uri)
    // The song that finishes counts as heard whole; the next one is already sounding.
    handoff = p.item; joinHold = true
    if (s.length > 0) _state.value = s.copy(time = s.length)
    endHandled = false
    handleEnd(_state.value)
    if (p.beat) main.postDelayed({ beatNudge(b, p.lead, p.beatWall) }, 700)
}

/** Ends a crossfade at once (done, or a pause / seek / another song): the song leaving stops, the new one at full. */
internal fun PlayerController.finishFade() {
    val a = fadeOut ?: return
    fadeOut = null; main.removeCallbacks(fadeStep)
    try { a.stop() } catch (_: Exception) {}
    a.fade = 1f; a.dsp.visOn = true
    m3Cur?.fade = 1f
}

internal fun PlayerController.cancelPlan() {
    val p = plan ?: return
    plan = null
    m3Spare?.let { if (it !== fadeOut && p.opened) try { it.stop() } catch (_: Exception) {} }
}

internal fun PlayerController.cancelJoin() { finishFade(); cancelPlan(); gapItem = null; gapUrl = null; handoff = null; joinHold = false }

/** Beat sync, after the start: a song landed a little early or late (the output's start-up time) catches up with a
 *  short 4 % speed change while it is still quiet — no time-stretching maths, Android's own speed setting. */
internal fun PlayerController.beatNudge(b: Engine007, lead: Long, beatWall: Long) {
    if (m3Cur !== b || !b.isPlaying || kotlin.math.abs(b.rate - 1f) > 0.001f) return
    val want = lead + (nowMs() - beatWall)
    val err = b.time - want
    if (kotlin.math.abs(err) < 25 || kotlin.math.abs(err) > 80) return     // 4 % for at most 2 s (was up to 10 s)
    b.setRate(if (err > 0) 0.96f else 1.04f)
    // Back to 1× after the catch-up (at most 2 s), whatever happened meanwhile (267: never left on for the song).
    main.postDelayed({ if (kotlin.math.abs(b.rate - 1f) in 0.001f..0.05f) b.setRate(1f) }, (kotlin.math.abs(err) * 25).coerceAtMost(2_000))
}

/**
 * The song ended: play the next item of the folder / playlist / queue, or stop when nothing follows.
 * (Playback stopped at the end of a song in a folder instead of going on with the next one.)
 */
internal fun PlayerController.handleEnd(s: PlayerState) {
    if (endHandled) return
    endHandled = true
    // The ended song's picture goes at once — in the app and in the notification / lock screen, also in the background.
    _state.value = _state.value.copy(songOver = true, artworkUrl = "")
    if (s.sleepEndOfTrack) { sleepStop(atEnd = true); return }
    s.item?.let { item -> store.update { st -> st.copy(recent = st.recent.filterNot { it.uri == item.uri }) } }
    // Sleep after a number of songs: count down; when the queue / playlist runs out first, go on from its beginning.
    var wrap = false
    if (s.sleepSongs > 0) {
        val left = s.sleepSongs - 1
        if (left <= 0) { sleepStop(atEnd = true); return }
        _state.value = _state.value.copy(sleepSongs = left)
        wrap = true
    }
    val n0 = nextIndex(_state.value, manual = false) ?: if (wrap && _state.value.queue.isNotEmpty()) 0 else null
    // Repeat one plays the same item on purpose; otherwise never the same file again with 2+ items (19:15).
    var n = if (n0 == null || store.current.settings.repeat == "one" || _state.value.item?.isRadio == true) n0 else otherThanCurrent(_state.value, n0, 1)
    // The next item's NAS can't be reached: the pop-up, and on to the next item that can be played (songs and videos alike).
    n?.let { k -> _state.value.queue.getOrNull(k)?.let { t -> if (!t.isRadio && nasOff(t)) { nasBlockedNote(t); n = usableFrom(_state.value, k + 1, 1) } } }
    val nn = n
    if (nn != null) main.post { startItem(nn, -1) }
    else {
        _state.value = _state.value.copy(isPlaying = false, ended = true)
        // Nothing follows: stop and remove the notification.
        main.postDelayed({ if (_state.value.ended) stop() }, 300)
    }
}

/**
 * 2026-12-06 16:03 ("the song from the NAS was unreachable, why didn't the player skip to the first local song?"):
 * the NAS's port still answered (so it counted as on line) but it no longer opened or sent files — the player waited
 * on the song forever. A NAS song that doesn't start within 20 s, or gives no sound for 20 s while it should play,
 * now marks its NAS "not answering" for 2 minutes: its songs leave the queue and the next phone song plays (they
 * come back when the NAS answers again).
 */
@Volatile internal var netOpenAt = 0L
@Volatile internal var netNoSoundSince = 0L
internal fun PlayerController.netStallCheck(s: PlayerState) {
    val item = s.item ?: return
    val u = item.uri
    val net = !item.isRadio && u.contains("://") && !u.startsWith("content://") && !u.startsWith("file://") && !u.startsWith("http")
    // Only while it should be sounding: not paused by anyone (you, a call, a notification, another app, an alarm).
    val paused = try { eState == STATE_PAUSED } catch (_: Throwable) { true }
    val wants = !paused && !s.userPaused && !callPaused && !stopping && !startPaused && s.error.isEmpty()
    if (!net || !wants || BatteryGuard.blocked(silent = true)) { netNoSoundSince = 0L; return }
    val now = System.currentTimeMillis()
    val moving = lastTick > 0 && now - lastTick < 2_500
    if (moving) { netNoSoundSince = 0L; return }
    if (netNoSoundSince == 0L) netNoSoundSince = if (lastTick == 0L) netOpenAt.takeIf { it > 0 } ?: now else now
    val quiet = now - netNoSoundSince
    // SFTP (2026-12-11): an SSH connection over the VPN can take up to 20 s on its own — 45 s before it counts.
    val limit = if (u.startsWith("sftp://") || app.prj007.sources.net.SftpAccess.viaSftp(item) != null) 45_000 else 20_000
    if (quiet < limit) return
    netNoSoundSince = 0L
    val local = s.queue.any { q -> q.uri.startsWith("content://") || q.uri.startsWith("file://") }
    ServerLog.log("player", "nas", "", "", false, "\"${item.title}\": no sound from the NAS for ${quiet / 1000} s " +
        (if (lastTick == 0L) "(it never started)" else "(it stopped)") + " — NAS counted as off line for ${store.current.settings.nasOffSec} s" +
        if (local) ", on to the next phone song" else "")
    try { app.prj007.sources.library.NetIndex.notAnswering(item, store.current.settings.nasOffSec.coerceIn(30, 300) * 1000L) } catch (_: Exception) {}
    pruneNas()
}
