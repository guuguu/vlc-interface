@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.prj007.ui

import kotlinx.coroutines.flow.first
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.relocation.bringIntoViewRequester
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.data.PlEntry
import app.prj007.data.Playlist
import app.prj007.data.ServerLog
import app.prj007.data.Source
import app.prj007.player.Origin
import app.prj007.player.PlayItem
import app.prj007.player.PlayerState
import app.prj007.sources.Browse
import app.prj007.sources.library.Cue
import app.prj007.sources.library.CueResult
import app.prj007.sources.Entry
import app.prj007.sources.library.MusicLibrary
import app.prj007.sources.library.NasWriter
import app.prj007.sources.net.PlaylistFiles
import app.prj007.sources.net.SmbProbe
import app.prj007.sources.Urls
import app.prj007.sources.ext
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy
import kotlinx.coroutines.withContext
import java.util.Locale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import app.prj007.player.NativeAudio
import kotlin.math.log10
import app.prj007.util.fmtTime

@Composable
fun LogsScreen(nav: Navigator) {
    val v by ServerLog.version.collectAsState()
    val saved by App.instance.store.state.collectAsState()
    // Servers only: the app's own logs (deleted files, ReplayGain, sound engine, player) have their own pages in Settings.
    val servers = remember(v, saved.sources) { ServerLog.servers(saved.sources.filter { it.proto != "upnp" }.map { it.host to it.proto })
        .filter { it.key !in setOf(ServerLog.DELETED, ServerLog.REPLAYGAIN, "sound-engine", "player", app.prj007.player.NetGuard.MOBILE_LOG, app.prj007.player.PlayerController.SYNC_LOG) } }
    val fmt = remember { app.prj007.util.Fmt.of("dd MMM HH:mm") }
    Column(Modifier.fillMaxSize()) {
        BackHeader("Network logs", nav, "One page per server")
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f).scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (servers.isEmpty()) Text("No network activity logged yet.", color = C.muted)
            servers.forEach { s ->
                CardBox(Modifier.clickable { nav.go(Screen.LogPage(s.key)) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Badge(when (s.last?.ok) { true -> "✓"; false -> "✕"; null -> "–" }, s.last?.ok == true)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(s.host, color = C.text, fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(s.protocols.joinToString("/").ifEmpty { null }, "${s.count} entries",
                                s.last?.let { fmt(it.at) }).joinToString(" · "), color = C.muted, fontSize = 12.sp)
                            Text(s.last?.message ?: "Saved server — nothing logged yet", color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LogPageScreen(nav: Navigator, key: String) {
    val ctx = LocalContext.current
    val v by ServerLog.version.collectAsState()
    val entries = remember(v, key) { ServerLog.entries(key) }
    var errorsOnly by remember { mutableStateOf(false) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var saveNas by remember { mutableStateOf(false) }
    var shareAsk by remember { mutableStateOf(false) }
    val fmt = remember { app.prj007.util.Fmt.of("yyyy-MM-dd HH:mm:ss") }
    val shown = if (errorsOnly) entries.filter { !it.ok } else entries
    Column(Modifier.fillMaxSize()) {
        BackHeader(key, nav, "${entries.size} entries")
        Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Errors only", selected = errorsOnly) { errorsOnly = !errorsOnly }
            Pill("Empty log") { confirmEmpty = true }
            // Share (23:38): a selection (all / errors only), then Android's app picker; sent as a .txt file.
            Pill("Share") { shareAsk = true }
            Pill("Save to NAS") { saveNas = true }
        }
        val state = rememberLazyListState()
        LazyColumn(Modifier.weight(1f).scrollbar(state).padding(horizontal = 20.dp), state = state) {
            itemsIndexed(shown) { _, e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Badge(if (e.ok) "✓" else "✕", e.ok)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text("${fmt(e.at)} · ${e.action} · ${e.protocol}" + (if (e.user.isNotEmpty()) " · ${e.user}" else " · guest") + if (e.ms > 0) " · ${e.ms} ms" else "",
                            color = C.muted, fontSize = 12.sp)
                        Text(e.message, color = C.text, fontSize = 14.sp)
                        if (e.detail.isNotEmpty()) Text(e.detail, color = C.muted, fontSize = 12.sp)
                    }
                }
                Divider()
            }
        }
    }
    if (shareAsk) LogShareDialog("Share log · $key", entries.size, entries.count { !it.ok }, errorsOnly, onPick = { err ->
        shareAsk = false
        val (name, text) = ServerLog.exportText(key, App.VERSION, err)
        shareTextFile(ctx, name, text, "Share log with…")
    }) { shareAsk = false }
    if (confirmEmpty) AlertDialog(onDismissRequest = { confirmEmpty = false }, title = { Text("Empty the log for $key?") },
        text = { Text("Only this log is cleared.") },
        confirmButton = { STextButton({ ServerLog.clear(key); confirmEmpty = false }, danger = true) { Text("Empty", color = C.bad) } },
        dismissButton = { STextButton({ confirmEmpty = false }) { Text("Cancel") } })
    if (saveNas) {
        // What the page shows (Errors only followed).
        val (name, text) = remember { ServerLog.exportText(key, App.VERSION, errorsOnly) }
        SaveToNasDialog("Save log to NAS", name, "log", { text.toByteArray() }) { saveNas = false }
    }
}


// ---------------- Pick files / folders for a playlist ----------------

/** What's ticked while browsing (kept across folder pages). Folders are added with all their subfolders. */
object PickBasket {
    data class Pick(val key: String, val label: String, val isDir: Boolean, val sourceId: String, val uri: String,
                    val local: app.prj007.sources.library.LocalFolder? = null, val entry: Entry? = null)
    var playlistId = ""
    val picks = androidx.compose.runtime.mutableStateListOf<Pick>()
    fun reset(id: String) { playlistId = id; picks.clear() }
    fun toggle(p: Pick) { val i = picks.indexOfFirst { it.key == p.key }; if (i >= 0) picks.removeAt(i) else picks.add(p) }
    fun has(key: String) = picks.any { it.key == key }
}

@Composable
fun PickMediaScreen(nav: Navigator, p: Screen.PickMedia) {
    val ctx = LocalContext.current
    val st by App.instance.store.state.collectAsState()
    val pl = st.playlists.firstOrNull { it.id == p.playlistId }
    val scope = rememberCoroutineScope()
    var localFolders by remember { mutableStateOf<List<app.prj007.sources.library.LocalFolder>?>(null) }
    var entries by remember(p.uri) { mutableStateOf<List<Entry>?>(null) }
    var error by remember(p.uri) { mutableStateOf("") }
    var adding by remember { mutableStateOf("") }
    var done by remember { mutableStateOf("") }
    val src = st.sources.firstOrNull { it.id == p.sourceId }
    LaunchedEffect(p.sourceId, p.uri) {
        when {
            p.sourceId == "phone" && p.uri.isEmpty() -> localFolders = app.prj007.sources.library.InternalSource.folders(ctx)
            p.sourceId == "phone" -> {
                val f = localFolders?.firstOrNull { it.id == p.uri } ?: app.prj007.sources.library.InternalSource.folders(ctx).firstOrNull { it.id == p.uri }
                entries = if (f != null) MusicLibrary.playOrder(app.prj007.sources.library.InternalSource.files(ctx, f), f.name) else emptyList()
            }
            src != null -> Browse.list(src, p.uri).onSuccess { l ->
                val tagged = MusicLibrary.withCachedTags(l)
                entries = tagged.filter { it.isDir } + MusicLibrary.playOrder(tagged, Urls.nameOf(p.uri))
            }.onFailure { error = app.prj007.sources.net.SmbErrors.explain(it, src.user.isEmpty()) }
        }
    }
    fun addAll() {
        val target = pl ?: return
        scope.launch {
            adding = "Collecting files…"
            val items = ArrayList<PlayItem>()
            for (k in PickBasket.picks.toList()) {
                val s = st.sources.firstOrNull { it.id == k.sourceId }
                when {
                    k.local != null -> items += MusicLibrary.collectLocal(ctx, k.local, true)
                    k.isDir && s != null -> items += MusicLibrary.collectRecursive(s, k.uri) { n -> adding = "Collecting files… ${items.size + n}" }
                    k.entry != null -> items += MusicLibrary.toPlayItem(k.entry, s, Urls.parent(k.uri))
                }
            }
            var added = 0
            App.instance.store.update { s ->
                s.copy(playlists = s.playlists.map { pp ->
                    if (pp.id != target.id) pp else {
                        val have = pp.items.map { it.key }.toHashSet()
                        val add = items.map { MusicLibrary.toPlEntry(it) }.filter { have.add(it.key) }
                        added = add.size
                        pp.copy(items = pp.items + add)
                    }
                })
            }
            adding = ""
            done = "Added $added of ${items.size} files to ${target.name}" + if (items.size > added) " (${items.size - added} were already in it)" else ""
            PickBasket.picks.clear()
        }
    }
    Column(Modifier.fillMaxSize()) {
        BackHeader(if (p.sourceId.isEmpty()) "Add to ${pl?.name ?: "playlist"}" else p.title.ifEmpty { "Choose" }, nav,
            "Tick files and folders · folders include their subfolders")
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f).scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp)) {
            if (error.isNotEmpty()) Text(error, color = C.bad)
            when {
                p.sourceId.isEmpty() -> {
                    SectionTitle("Where from")
                    PickRow("▤", "On this phone", null, false) { nav.go(Screen.PickMedia(p.playlistId, "phone", "", "On this phone")) }
                    st.sources.filter { it.proto != "m3u" }.forEach { s ->
                        PickRow("▤", s.name.ifEmpty { s.host }, null, false) { nav.go(Screen.PickMedia(p.playlistId, s.id, Urls.forSource(s), s.name)) }
                    }
                }
                p.sourceId == "phone" && p.uri.isEmpty() -> localFolders?.forEach { f ->
                    val key = "phone:${f.id}"
                    PickRow("▤", f.name, PickBasket.has(key), true,
                        onCheck = { PickBasket.toggle(PickBasket.Pick(key, f.name, true, "phone", f.relativePath, local = f)) }) {
                        nav.go(Screen.PickMedia(p.playlistId, "phone", f.id, f.name))
                    }
                } ?: CircularProgressIndicator(color = accent())
                else -> entries?.forEach { e ->
                    val key = "${p.sourceId}:${e.uri}"
                    if (e.isDir) PickRow("▤", e.name, PickBasket.has(key), true,
                        onCheck = { PickBasket.toggle(PickBasket.Pick(key, e.name, true, p.sourceId, e.uri)) }) {
                        nav.go(Screen.PickMedia(p.playlistId, p.sourceId, e.uri, e.name))
                    } else PickRow(if (e.isAudio) "♪" else "▶", (if (e.track > 0) "${e.track}. " else "") + e.display +
                        (if (e.durationMs > 0) "  ·  ${fmtTime(e.durationMs)}" else ""), PickBasket.has(key), true,
                        onCheck = { PickBasket.toggle(PickBasket.Pick(key, e.display, false, p.sourceId, e.uri, entry = e)) }) {
                        PickBasket.toggle(PickBasket.Pick(key, e.display, false, p.sourceId, e.uri, entry = e))
                    }
                } ?: if (error.isEmpty()) CircularProgressIndicator(color = accent()) else Unit
            }
            Box(Modifier.height(16.dp))
        }
        Row(Modifier.fillMaxWidth().background(C.panel).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (adding.isNotEmpty()) adding else if (done.isNotEmpty()) done else "${PickBasket.picks.size} selected",
                color = C.text, modifier = Modifier.weight(1f), fontSize = 14.sp)
            if (done.isNotEmpty()) Pill("Back to playlist", filled = true) {
                while (nav.top is Screen.PickMedia) nav.back()
            } else Pill("Add selected", filled = true, enabled = PickBasket.picks.isNotEmpty() && adding.isEmpty()) { if (PickBasket.picks.isNotEmpty() && adding.isEmpty()) addAll() }
        }
    }
}

@Composable
private fun PickRow(icon: String, label: String, checked: Boolean?, checkable: Boolean, onCheck: () -> Unit = {}, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = lrDp(52)).clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
        if (checkable && checked != null) androidx.compose.material3.Checkbox(checked, { onCheck() },
            colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = accent()))
        Text(icon, color = accent(), modifier = Modifier.padding(start = 4.dp, end = 12.dp))
        Text(label, color = C.text, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (icon == "▤") Text("›", color = C.muted, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 8.dp))
    }
    Divider()
}


/**
 * Entries gathered from every log, newest first: "errors" = everything that failed (any log), "indexing" = LAN
 * indexing runs. Each line says which log it comes from; tap it to open that log.
 */
@Composable
fun LogViewScreen(nav: Navigator, kind: String) {
    val v by ServerLog.version.collectAsState()
    val fmt = remember { app.prj007.util.Fmt.of("yyyy-MM-dd HH:mm:ss") }
    val rows = remember(v, kind) {
        ServerLog.allKeys().flatMap { k -> ServerLog.entries(k).map { k to it } }
            .filter { (_, e) -> when (kind) { "errors" -> !e.ok; "indexing" -> e.action == "index"; else -> true } }
            .sortedByDescending { it.second.at }.take(1000)
    }
    val ctxV = LocalContext.current
    var shareAskV by remember { mutableStateOf(false) }
    var saveNasV by remember { mutableStateOf(false) }
    val titleV = when (kind) { "errors" -> "All errors"; "indexing" -> "Indexing"; else -> "Logs" }
    Column(Modifier.fillMaxSize()) {
        BackHeader(titleV, nav, "${rows.size} entries")
        // Share and Save to NAS here too (23:38).
        Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Share") { if (kind == "errors") { val (n, t) = ServerLog.exportRows(titleV, rows, App.VERSION); shareTextFile(ctxV, n, t, "Share log with…") } else shareAskV = true }
            Pill("Save to NAS") { saveNasV = true }
        }
        val state = rememberLazyListState()
        LazyColumn(Modifier.weight(1f).scrollbar(state).padding(horizontal = 20.dp), state = state) {
            if (rows.isEmpty()) item { Text("Nothing logged.", color = C.muted, modifier = Modifier.padding(vertical = 12.dp)) }
            itemsIndexed(rows) { _, (k, e) ->
                Row(Modifier.fillMaxWidth().clickable { nav.go(Screen.LogPage(k)) }.padding(vertical = 8.dp)) {
                    Badge(if (e.ok) "✓" else "✕", e.ok)
                    Column(Modifier.weight(1f).padding(start = 10.dp)) {
                        Text("${fmt(e.at)} · $k · ${e.action}", color = C.muted, fontSize = 12.sp)
                        Text(e.message, color = C.text, fontSize = 14.sp)
                        if (e.detail.isNotEmpty()) Text(e.detail, color = C.muted, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                Divider()
            }
        }
    }
    if (shareAskV) LogShareDialog("Share · $titleV", rows.size, rows.count { !it.second.ok }, false, onPick = { err ->
        shareAskV = false
        val (n, t) = ServerLog.exportRows(titleV + if (err) " (errors only)" else "", if (err) rows.filter { !it.second.ok } else rows, App.VERSION)
        shareTextFile(ctxV, n, t, "Share log with…")
    }) { shareAskV = false }
    if (saveNasV) {
        val (n, t) = remember { ServerLog.exportRows(titleV, rows, App.VERSION) }
        SaveToNasDialog("Save log to NAS", n, "log", { t.toByteArray() }) { saveNasV = false }
    }
}

/**
 * From the player's "Playlist / Folder" button: open the current source, or load another saved playlist
 * (play it now, in random order, or have it ready without starting).
 */
@Composable
fun OriginPickDialog(fromLabel: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val st by App.instance.store.state.collectAsState()
    val player = App.instance.player
    val ps by player.state.collectAsState()
    val curId = ps.origin.let { if (it.kind == "playlist") it.playlistId else null }
    AlertDialog(scrollText = false, onDismissRequest = onDismiss, containerColor = C.panel,
        title = { Text("Playing from", color = C.text) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).vScroll(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("☰  Open $fromLabel", filled = true, modifier = Modifier.fillMaxWidth()) { onOpen() }
                Text("Load another playlist", color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                val lists = st.playlists.filter { it.items.isNotEmpty() }
                if (lists.isEmpty()) Text("No saved playlists yet.", color = C.muted, fontSize = 13.sp)
                lists.forEach { pl ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.tile).padding(10.dp)) {
                        val total = pl.items.sumOf { it.durationMs }
                        Text(pl.name + if (pl.id == curId) "  (playing)" else "", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${pl.items.size} items" + if (total > 0) " · ${fmtTime(total)}" else "", color = C.muted, fontSize = 12.sp)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val items = { pl.items.map { MusicLibrary.fromPlEntry(it) } }
                            val origin = Origin("playlist", playlistId = pl.id, title = pl.name)
                            Pill("▶ Play", filled = true) { onDismiss(); val l = items(); playListFast(l, 0, false, origin, pl.name) }
                            Pill("Random") { onDismiss(); val l = items(); playListFast(l, l.indices.random(), true, origin, pl.name) }
                            Pill("Load") { onDismiss(); player.loadQueue(items(), origin) }
                            Pill("Delete…") { FileDialogs.deletePl = pl }
                        }
                    }
                }
            }
        },
        confirmButton = { STextButton(onDismiss) { Text("Close") } },
    )
}

// ---------------- Radio mode of the audio player ----------------
