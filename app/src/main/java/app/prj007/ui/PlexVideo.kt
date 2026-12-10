package app.prj007.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.player.Origin
import app.prj007.sources.plex.Plex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Library → Plex with the Video switch (2026-12-10 11:45, mock-up shown): Continue watching · Films · TV shows ·
 * Recently added as posters (where you stopped as a bar under each), a series page with its seasons and episodes
 * (watched marked). A film or episode plays in the video player from where you stopped; an episode brings the rest of
 * its series after it. Long press: Play from start, Play next, Add to queue, Mark watched / not watched, Rescan on Plex.
 * Plex videos play on today's video player (libVLC) and move to engine007 with the rest of the videos (video phase 1).
 */
@Composable
internal fun PlexVideo(nav: Navigator, st: Plex.Status) {
    var stack by remember { mutableStateOf(PlexUi.videoStack.ifEmpty { listOf(PlexView("Continue watching", "continue")) }) }
    fun go(v: PlexView) { stack = stack + v; PlexUi.videoStack = stack }
    fun mode(m: String, t: String) { stack = listOf(PlexView(t, m)); PlexUi.videoStack = stack }
    BackHandler(enabled = stack.size > 1) { stack = stack.dropLast(1); PlexUi.videoStack = stack }
    LaunchedEffect(st.serverId) { Plex.connect() }
    var ready by remember { mutableStateOf(PlexUi.films.isNotEmpty() || PlexUi.shows.isNotEmpty()) }
    LaunchedEffect(st.online, st.serverId) {
        if (st.online) {
            val s = Plex.sections()
            PlexUi.section = s.firstOrNull { it.type == "artist" }?.key ?: ""
            PlexUi.films = s.filter { it.type == "movie" }.map { it.key }
            PlexUi.shows = s.filter { it.type == "show" }.map { it.key }
            ready = true
        }
    }
    val view = stack.last()
    var rows by remember(view, st.online, ready) { mutableStateOf<List<Plex.Node>?>(null) }
    LaunchedEffect(view, st.online, ready) {
        if (!st.online || !ready) { rows = null; return@LaunchedEffect }
        rows = when (view.mode) {
            "continue" -> Plex.continueWatching()
            "films" -> Plex.films(PlexUi.films)
            "shows" -> Plex.shows(PlexUi.shows)
            "recent" -> Plex.recentVideos(PlexUi.films, PlexUi.shows)
            else -> emptyList()
        }
    }
    var menuFor by remember { mutableStateOf<Plex.Node?>(null) }
    val show = view.node?.takeIf { view.mode == "show" }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        item { PlexServerCard(st, video = true) }
        item {
            AutoFitRow(Modifier.padding(vertical = 8.dp), spacing = 6.dp) {
                listOf("continue" to "Continue watching", "films" to "Films", "shows" to "TV shows", "recent" to "Recently added")
                    .forEach { (m, t) -> Pill(t, filled = stack.first().mode == m) { mode(m, t) } }
            }
        }
        if (stack.size > 1) item {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("‹ " + stack[stack.size - 2].title) { stack = stack.dropLast(1); PlexUi.videoStack = stack }
                Text(view.title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp).weight(1f))
            }
        }
        when {
            !st.online -> item {
                Text(if (st.checking) "Looking for the Plex server…" else st.note.ifEmpty { "Plex server not found" },
                    color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
            ready && PlexUi.films.isEmpty() && PlexUi.shows.isEmpty() -> item {
                Text("No film or TV library on this Plex server.", color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
            show != null -> item { PlexShowPage(show, nav) { menuFor = it } }
            else -> {
                val r = rows
                if (r == null) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent()) } }
                else if (r.isEmpty()) item {
                    Text(if (view.mode == "continue") "Nothing started — pick a film or a series." else "Nothing here.",
                        color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                }
                else items(r.chunked(2)) { pair ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { n ->
                            PlexPoster(n, Modifier.weight(1f), onClick = {
                                if (n.kind == "show") go(PlexView(n.title, "show", n)) else plexWork.launch { playPlexVideo(n, nav, fromStart = false) }
                            }, onLong = { menuFor = n })
                        }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
        item { Box(Modifier.padding(bottom = 24.dp)) }
    }
    menuFor?.let { n -> PlexMenu(n, null, nav) { menuFor = null } }
}

/** A Plex picture as a poster (2:3), where you stopped as a bar along its bottom. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlexPoster(n: Plex.Node, modifier: Modifier, onClick: () -> Unit, onLong: () -> Unit) {
    Column(modifier.combinedClickable(onClick = onClick, onLongClick = onLong)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(C.card2)) {
            PlexPicture(n.thumb, 400, 600, Modifier.fillMaxSize())
            val frac = if (n.durationMs > 0 && n.offset > 0) (n.offset.toFloat() / n.durationMs).coerceIn(0f, 1f) else 0f
            if (frac > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(C.line)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(accent()))
            }
            if (n.watched && frac == 0f) Text("✓", color = C.ok, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Text(if (n.kind == "episode") n.artist else n.title, color = C.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp))
        val sub = if (n.kind == "episode") n.sub.removePrefix(n.artist).removePrefix(" · ") else n.sub
        if (sub.isNotEmpty()) Text(sub, color = C.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A Plex picture of the chosen server, made [w] × [h] by the server and kept on the phone. */
@Composable
private fun PlexPicture(thumb: String, w: Int, h: Int, modifier: Modifier) {
    val sv = Plex.state.value.server ?: return
    if (thumb.isEmpty()) return
    val art = "plex://${sv.id}/thumb?p=" + Uri.encode(thumb)
    val bmp by produceState<ImageBitmap?>(null, art) {
        value = withContext(Dispatchers.IO) {
            try { Plex.thumbFile(art, w, h)?.let { BitmapFactory.decodeFile(it.path)?.asImageBitmap() } } catch (_: Throwable) { null }
        }
    }
    bmp?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
}

/** A series: its seasons as chips, the chosen season's episodes under them. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlexShowPage(show: Plex.Node, nav: Navigator, onLong: (Plex.Node) -> Unit) {
    var seasons by remember(show.key) { mutableStateOf<List<Plex.Node>?>(null) }
    var pick by remember(show.key) { mutableStateOf<Plex.Node?>(null) }
    var eps by remember(show.key) { mutableStateOf<List<Plex.Node>?>(null) }
    LaunchedEffect(show.key) {
        val s = Plex.children(show.key).filter { it.kind == "season" }.sortedBy { it.seasonNo }
        seasons = s
        // The first season not fully watched (else the last one).
        pick = s.firstOrNull { it.viewed < it.count } ?: s.lastOrNull()
    }
    LaunchedEffect(pick?.key) { eps = null; pick?.let { p -> eps = Plex.children(p.key).filter { it.kind == "episode" } } }
    Column {
        val ss = seasons
        if (ss == null) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent()) }
        else {
            AutoFitRow(Modifier.padding(vertical = 4.dp), spacing = 6.dp) {
                ss.forEach { s -> Pill(s.title + if (s.count > 0) " · ${s.count}" else "", filled = s.key == pick?.key) { pick = s } }
            }
            val e = eps
            if (e == null) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent()) }
            else e.forEach { ep ->
                Row(Modifier.fillMaxWidth().heightIn(min = lrDp(56)).combinedClickable(
                    onClick = { plexWork.launch { playPlexVideo(ep, nav, fromStart = false) } }, onLongClick = { onLong(ep) }).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(80.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(6.dp)).background(C.card2)) {
                        PlexPicture(ep.thumb, 320, 180, Modifier.fillMaxSize())
                        val frac = if (ep.durationMs > 0 && ep.offset > 0) (ep.offset.toFloat() / ep.durationMs).coerceIn(0f, 1f) else 0f
                        if (frac > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(C.line)) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(accent()))
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text("${ep.index} · ${ep.title}", color = C.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val left = if (ep.offset > 0 && ep.durationMs > ep.offset) "${((ep.durationMs - ep.offset) / 60_000).coerceAtLeast(1)} min left"
                            else if (ep.durationMs > 0) "${ep.durationMs / 60_000} min" else ""
                        if (left.isNotEmpty()) Text(left, color = if (ep.offset > 0) accent() else C.muted, fontSize = 12.sp)
                    }
                    if (ep.watched && ep.offset == 0L) Text("✓", color = C.ok, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
                }
            }
        }
    }
}

/**
 * Plays a Plex film or episode in the video player: from where you stopped (or [fromStart]); an episode (or a series:
 * its first episode not finished) brings the rest of the series after it, in order.
 */
internal suspend fun playPlexVideo(n: Plex.Node, nav: Navigator?, fromStart: Boolean) {
    val p = App.instance.player
    val (list, at) = when (n.kind) {
        "movie" -> listOf(n) to 0
        "episode" -> {
            val all = if (n.showKey.isNotEmpty()) Plex.episodesOfShow(n.showKey) else listOf(n)
            all to all.indexOfFirst { it.key == n.key }.coerceAtLeast(0)
        }
        "season", "show" -> {
            val all = if (n.kind == "show") Plex.episodesOfShow(n.key) else Plex.episodesOfShow(n.showKey).ifEmpty { Plex.children(n.key) }
            val from = all.indexOfFirst { (n.kind == "show" || it.seasonNo == n.seasonNo) && (!it.watched || it.offset > 0) }
                .takeIf { it >= 0 } ?: all.indexOfFirst { it.seasonNo == n.seasonNo }.coerceAtLeast(0)
            all to from
        }
        else -> return
    }
    val playable = list.filter { it.partKey.isNotEmpty() }
    val items = playable.mapNotNull { Plex.toItem(it) }
    val start = list.getOrNull(at)
    val idx = playable.indexOf(start).coerceAtLeast(0)
    Plex.dlog("tapv", items.size == list.size, "Video tapped: ${n.kind} \"${n.title}\" — ${items.size} of ${list.size} in the queue, from ${start?.title ?: "?"}" +
        (if (!fromStart && (start?.offset ?: 0) > 0) " at ${(start?.offset ?: 0) / 1000} s" else ""), everyMs = 0)
    if (items.isEmpty()) { noSongs(n); return }
    val offset = if (fromStart) 0L else start?.offset ?: 0L
    p.playQueue(items, idx.coerceAtMost(items.size - 1), Origin("plex", title = start?.artist?.ifEmpty { null } ?: n.title),
        startAt = if (offset > 0) offset else if (fromStart) 0L else -1L, keepOrder = true)
    nav?.go(Screen.Player)
}

/** Long press on a Plex film / series / season / episode. */
@Composable
internal fun PlexVideoMenu(n: Plex.Node, nav: Navigator?, onClose: () -> Unit) {
    val p = App.instance.player
    fun run(block: suspend () -> Unit) { onClose(); plexWork.launch { block() } }
    suspend fun items() = Plex.songsOf(n).mapNotNull { Plex.toItem(it) }
    AlertDialog(onDismissRequest = onClose, containerColor = C.panel,
        title = { Text(if (n.kind == "episode") "${n.artist} · ${n.title}" else n.title, color = C.text, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                if (n.offset > 0) SMenuItem({ Text("Resume") }, { run { playPlexVideo(n, nav, fromStart = false) } })
                SMenuItem({ Text(if (n.kind == "show" || n.kind == "season") "Play" else "Play from start") }, { run { playPlexVideo(n, nav, fromStart = n.kind == "movie" || n.kind == "episode") } })
                SMenuItem({ Text("Play next") }, { run { val l = items(); if (l.isNotEmpty()) { val k = p.addSongsMakeActive(l, next = true); ShortNote.show("$k to play next") } else noSongs(n) } })
                SMenuItem({ Text("Add to queue") }, { run { val l = items(); if (l.isNotEmpty()) { val k = p.addSongsMakeActive(l, next = false); ShortNote.show("$k added to the queue") } else noSongs(n) } })
                val done = n.watched || (n.count > 0 && n.viewed >= n.count)
                SMenuItem({ Text(if (done) "Mark as not watched" else "Mark as watched") }, { run {
                    ShortNote.show(if (Plex.setWatched(n, !done)) (if (done) "Marked as not watched" else "Marked as watched") else "Plex didn't take the mark")
                } })
                SMenuItem({ Text("Rescan this ${if (n.kind == "movie") "film" else "series"} on Plex") }, { run {
                    val folder = Plex.folderOf(n)
                    val sec = n.section.ifEmpty { (if (n.kind == "movie") PlexUi.films else PlexUi.shows).firstOrNull() ?: "" }
                    if (folder.isEmpty() || sec.isEmpty()) ShortNote.hint("Its folder on the server isn't known")
                    else ShortNote.show(Plex.rescan(sec, if (n.kind == "movie") folder else seriesFolder(folder)))
                } })
            }
        },
        confirmButton = { STextButton(onClose) { Text("Close") } })
}

/** A series' own folder: one up from a "Season …" folder (an episode's or a one-season series' common folder). */
private fun seriesFolder(f: String): String {
    val sep = if (f.contains('\\') && !f.contains('/')) '\\' else '/'
    val last = f.substringAfterLast(sep).lowercase()
    return if (last.startsWith("season") || last.startsWith("saison") || Regex("^s\\d+$").matches(last) || last == "specials")
        f.substringBeforeLast(sep).ifEmpty { f } else f
}
