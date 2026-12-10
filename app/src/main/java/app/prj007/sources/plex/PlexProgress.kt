package app.prj007.sources.plex

import app.prj007.player.PlayItem
import app.prj007.player.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Plex songs in the songs player (2026-12-10, request 243): where you are is sent to Plex every 10 s while a Plex song
 * plays, "paused" / "stopped" when it stops, and the song is marked as played once heard to 90 %. Only with "Write
 * progress to Plex" (Plex's own database — never a file on the NAS). It only follows the player: nothing runs while no
 * Plex song plays (no timer, no wake-up). A Plex song that fails makes the app look for the server again.
 */
object PlexProgress {
    private data class Key(val item: PlayItem?, val playing: Boolean, val failed: Boolean)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var last: PlayItem? = null
    private var lastTime = 0L
    private var lastLen = 0L
    private var marked = false

    fun start(player: PlayerController) {
        scope.launch {
            player.state.map { Key(it.item, it.isPlaying, it.error.isNotEmpty()) }.distinctUntilChanged().collectLatest { k ->
                val prev = last
                if (prev != null && prev !== k.item) {
                    finish(prev)
                }
                val item = k.item
                if (item == null || !Plex.isPlex(item.uri)) { last = null; return@collectLatest }
                if (prev !== item) { last = item; marked = false; lastTime = 0; lastLen = item.durationMs }
                if (k.failed) {
                    Plex.dlog("play:failed", false, "Plex song failed in the player: ${player.state.value.error} (${item.title}) — looking for the server again", everyMs = 0)
                    Plex.failed(); return@collectLatest
                }
                if (!k.playing) { if (lastTime > 0) Plex.timeline(item, "paused", lastTime, lastLen); return@collectLatest }
                while (true) {
                    val s = player.state.value
                    if (s.item !== item) break
                    lastTime = s.time.coerceAtLeast(0); if (s.length > 0) lastLen = s.length
                    Plex.timeline(item, "playing", lastTime, lastLen)
                    if (!marked && lastLen > 0 && lastTime >= lastLen * 9 / 10) { marked = true; Plex.played(item) }
                    delay(10_000)
                }
            }
        }
    }

    private fun finish(item: PlayItem) {
        if (!Plex.isPlex(item.uri)) return
        Plex.timeline(item, "stopped", lastTime, lastLen)
        // Heard to its end (the next song took over within the last seconds): played.
        if (!marked && lastLen > 0 && lastTime >= lastLen * 9 / 10 - 10_000) { marked = true; Plex.played(item) }
    }
}
