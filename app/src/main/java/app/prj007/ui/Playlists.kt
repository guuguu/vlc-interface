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
fun PlaylistsScreen(nav: Navigator, openOutput: () -> Unit) {
    val ctx = LocalContext.current
    val store = App.instance.store
    val st by store.state.collectAsState()
    val p by App.instance.player.state.collectAsState()
    var newName by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var plMenu by remember { mutableStateOf<String?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try { ctx.contentResolver.openInputStream(uri)?.use { Cue.decode(it.readBytes()) } ?: "" } catch (_: Exception) { "" }
        val entries = PlaylistFiles.parse(text).map { (t, u) -> PlEntry(u, t) }
        if (entries.isEmpty()) status = "No playable links in that file (relative paths need the file to be on a saved server)"
        else {
            store.update { s -> s.copy(playlists = s.playlists + Playlist(name = Urls.nameOf(uri.toString()).substringBeforeLast('.'), items = entries)) }
            status = "Imported ${entries.size} items"
        }
    }
    Column(Modifier.fillMaxSize()) {
        LibraryHeader("Playlists", openOutput, nav) { HomeButton(nav) }
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f).scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("New playlist", filled = true) { newName = "" }
                Pill("Import M3U/PLS") { importer.launch(arrayOf("*/*")) }
            }
            if (status.isNotEmpty()) Text(status, color = C.muted, fontSize = 13.sp)
            if (p.queue.isNotEmpty()) {
                SectionTitle("Now playing")
                CardBox(Modifier.clickable { nav.go(Screen.Queue) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Queue", color = C.text, fontWeight = FontWeight.SemiBold)
                            Text("${p.queue.size} items · playing ${p.index + 1}", color = C.muted, fontSize = 13.sp)
                        }
                        Text("›", color = C.muted, fontSize = 20.sp)
                    }
                }
            }
            SectionTitle("Saved playlists")
            if (st.playlists.isEmpty()) Text("No playlists yet. Long-press a song or folder in the Library → Add to playlist, or create one here.", color = C.muted, fontSize = 14.sp)
            st.playlists.forEach { pl ->
                // Tap opens it; long-press: Play, Random, Load (ready in the queue, not started), Add to queue, Open.
                CardBox(Modifier.combinedClickable(onClick = { nav.go(Screen.PlaylistDetail(pl.id)) }, onLongClick = { plMenu = pl.id })) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(pl.name, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            val total = pl.items.sumOf { it.durationMs }
                            Text("${pl.items.size} items" + if (total > 0) " · ${fmtTime(total)}" else "", color = C.muted, fontSize = 13.sp)
                        }
                        Pill("Play", filled = true) { playPlaylist(nav, pl, 0, random = false) }
                        Pill("Random", modifier = Modifier.padding(start = 6.dp)) { playPlaylist(nav, pl, pl.items.indices.random(), random = true) }
                        Box {
                            SDropdownMenu(plMenu == pl.id, { plMenu = null }) {
                                SMenuItem({ Text("▶  Play") }, { plMenu = null; playPlaylist(nav, pl, 0, random = false) })
                                SMenuItem({ Text("Play in random order") }, { plMenu = null; if (pl.items.isNotEmpty()) playPlaylist(nav, pl, pl.items.indices.random(), random = true) })
                                SMenuItem({ Text("Load playlist (ready, not playing)") }, {
                                    plMenu = null
                                    if (pl.items.isNotEmpty()) {
                                        App.instance.player.loadQueue(pl.items.map { MusicLibrary.fromPlEntry(it) }, Origin("playlist", playlistId = pl.id, title = pl.name))
                                        nav.go(Screen.Music)
                                    }
                                })
                                SMenuItem({ Text("Add to queue") }, {
                                    plMenu = null
                                    val n = App.instance.player.addToQueue(pl.items.map { MusicLibrary.fromPlEntry(it) })
                                    addedNote(n, pl.items.size, "the queue")
                                })
                                SMenuItem({ Text("Open") }, { plMenu = null; nav.go(Screen.PlaylistDetail(pl.id)) })
                                SMenuItem({ Text("Delete playlist…", color = C.bad) }, { plMenu = null; FileDialogs.deletePl = pl })
                            }
                        }
                    }
                }
            }
            Box(Modifier.height(16.dp))
        }
        BottomBar(nav, current = 1)
    }
    newName?.let { name ->
        AlertDialog(onDismissRequest = { newName = null }, title = { Text("New playlist") },
            text = { OutlinedTextField(name, { newName = it }, singleLine = true, placeholder = { Text("Name") }) },
            confirmButton = { STextButton({ store.update { s -> s.copy(playlists = s.playlists + Playlist(name = name.ifBlank { "Playlist" })) }; newName = null }) { Text("Create") } },
            dismissButton = { STextButton({ newName = null }) { Text("Cancel") } })
    }
}

/** [random]: true = random order, false = in order, null = keep the current mode (tap on a song). */
fun playPlaylist(nav: Navigator, pl: Playlist, index: Int, random: Boolean? = null) {
    if (pl.items.isEmpty()) return
    val all = pl.items.map { MusicLibrary.fromPlEntry(it) }
    playListFast(all, index, random, Origin("playlist", playlistId = pl.id, title = pl.name), pl.name) { started ->
        nav.go(if (started.isMusic || started.isRadio) Screen.Music else Screen.Player)
    }
}

/**
 * A whole list played (2026-11-22 19:34 / 19:37): it starts at once with the first items that can surely be played — phone
 * items and NAS items whose NAS answered just now — enough to fill the visible queue (Up next count + the one playing);
 * the rest is checked in the background (NAS answering, at home or over the VPN) and added after them, so the NAS check
 * never holds the start back and NAS items that can't be played never get in. Random: the list is shuffled first.
 */
fun playListFast(all0: List<PlayItem>, index: Int, random: Boolean?, origin: Origin, name: String, onStarted: (PlayItem) -> Unit = {}) {
    if (all0.isEmpty()) return
    val player = App.instance.player
    val shuffleIt = random ?: App.instance.store.current.settings.shuffle
    val songs = all0.all { it.isMusic }
    // The order to play in: from the item asked for; Random (songs only): a random order, the one asked for first if any.
    val first = all0.getOrNull(index)
    val order = if (shuffleIt && songs) (listOfNotNull(first) + all0.filterIndexed { i, _ -> i != index }.shuffled())
        else all0.drop(index.coerceIn(0, all0.size - 1)) + all0.take(index.coerceIn(0, all0.size - 1))
    // NAS on line (19:38): no splitting, no waiting — the whole list at once, exactly as before.
    if (!app.prj007.sources.library.NetIndex.nasDoubt(order)) {
        if (random != null && random != App.instance.store.current.settings.shuffle)
            App.instance.store.update { it.copy(settings = it.settings.copy(shuffle = random)) }
        player.playQueue(order, 0, origin, keepOrder = true, wholeList = true)
        onStarted(player.state.value.item ?: order[0])
        return
    }
    val visible = App.instance.store.current.settings.upNextCount + 1
    val now = order.filter { app.prj007.sources.library.NetIndex.knownUsable(it) }.take(visible)
    val later = order.filter { o -> now.none { it.uri == o.uri } }
    kotlinx.coroutines.MainScope().launch {
        var head = now
        if (head.isEmpty()) {
            // Nothing known to be playable at once (a NAS list): wait for the check this time.
            head = withoutUnusableNas(order).take(visible)
            if (head.isEmpty()) { ShortNote.hint("Nothing in \"$name\" can be played now (NAS not reachable)"); return@launch }
        }
        // In the order built above (Random already applied): no second shuffle; the Random / Sequential choice is kept as asked.
        if (random != null && random != App.instance.store.current.settings.shuffle)
            App.instance.store.update { it.copy(settings = it.settings.copy(shuffle = random)) }
        player.playQueue(head, 0, origin, keepOrder = true, wholeList = true)
        onStarted(player.state.value.item ?: head[0])
        val rest = later.filter { r -> head.none { it.uri == r.uri } }
        if (rest.isNotEmpty()) {
            val ok = withoutUnusableNas(rest)
            player.appendLoaded(ok, origin)
        }
    }
}

/** The list without the network items whose location can't be used right now (phone items always stay). */
suspend fun withoutUnusableNas(items: List<PlayItem>): List<PlayItem> {
    val net = items.filter { it.uri.contains("://") && !it.uri.startsWith("content://") && !it.uri.startsWith("file://") && !it.isRadio }
    if (net.isEmpty()) return items
    val srcOf = net.associate { it.uri to (MusicLibrary.sourceOf(it)?.id ?: "") }
    val ok = app.prj007.sources.library.NetIndex.usableSources(srcOf.values.filter { it.isNotEmpty() }.toSet())
    return items.filter { i -> srcOf[i.uri]?.let { id -> id.isEmpty() || id in ok } ?: true }
}

/** "In order" / "Random" switch for the queue. */
@Composable
fun OrderSwitch(random: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill("In order", selected = !random) { onChange(false) }
        Pill("Random", selected = random) { onChange(true) }
    }
}

/** "Play in order" / "Play random" buttons for a list (playlist or Library folder). */
@Composable
fun PlayListButtons(modifier: Modifier = Modifier, onPlay: (random: Boolean) -> Unit) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill("▶  Play in order", filled = true) { onPlay(false) }
        Pill("🔀  Play random") { onPlay(true) }
    }
}

@Composable
fun PlaylistDetailScreen(nav: Navigator, d: Screen.PlaylistDetail) {
    val ctx = LocalContext.current
    val store = App.instance.store
    val st by store.state.collectAsState()
    val pl = st.playlists.firstOrNull { it.id == d.id }
    val playing by App.instance.player.state.collectAsState()
    val scope = rememberCoroutineScope()
    if (pl == null) { LaunchedEffect(Unit) { nav.back() }; return }
    var menu by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf<String?>(null) }
    var sendNas by remember { mutableStateOf(false) }
    var cueChoice by remember { mutableStateOf(false) }
    var cueResult by remember { mutableStateOf<CueResult?>(null) }
    // Multi-select (by position): long-press → Select…, then taps tick/untick.
    var selected by remember(d.id) { mutableStateOf(setOf<Int>()) }
    var rgItems by remember { mutableStateOf<List<PlayItem>?>(null) }
    var infoPl by remember { mutableStateOf<PlayItem?>(null) }
    var itemMenu by remember { mutableIntStateOf(-1) }
    fun update(f: (Playlist) -> Playlist) = store.update { s -> s.copy(playlists = s.playlists.map { if (it.id == pl.id) f(it) else it }) }
    val phoneCue = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { cueResult = Cue.fromPhone(ctx, uri) }
    }
    Column(Modifier.fillMaxSize()) {
        BackHeader(pl.name, nav, "${pl.items.size} items") {
            Pill("+ Add") { PickBasket.reset(pl.id); nav.go(Screen.PickMedia(pl.id)) }
            Box {
                SymButton({ menu = true }) { SymIcon(Icons.Filled.MoreVert, "Playlist options", tint = C.text) }
                SDropdownMenu(menu, { menu = false }) {
                    SMenuItem({ Text("Add files or folders…") }, { PickBasket.reset(pl.id); nav.go(Screen.PickMedia(pl.id)); menu = false })
                    SMenuItem({ Text("Add from .cue file…") }, { cueChoice = true; menu = false })
                    // No questions: per-song gain, written into the files, only for songs with no ReplayGain record at all.
                    // Runs in the background; a pop-up confirms what was done when it ends.
                    SMenuItem({ Text("ReplayGain scan — songs without RG") }, {
                        menu = false
                        val its = pl.items.map { MusicLibrary.fromPlEntry(it) }.filter { it.isMusic }.distinctBy { it.uri }
                        if (its.isEmpty())
                            ShortNote.show("No songs in this playlist")
                        else {
                            val busy = app.prj007.sources.replaygain.RgScanner.state.value.running
                            app.prj007.sources.replaygain.RgScanner.start(ctx.applicationContext, its, app.prj007.sources.replaygain.RgMode.TRACK,
                                app.prj007.sources.replaygain.RgTarget.FILES, rescanTagged = false, onlyWithoutRg = true, confirmTitle = pl.name)
                            ShortNote.show(if (busy) "Queued: ReplayGain scan of ${its.size} songs" else "ReplayGain scan started: ${its.size} songs, those without RG get track gain")
                        }
                    })
                    SMenuItem({ Text("Send to NAS…") }, { sendNas = true; menu = false })
                    SMenuItem({ Text("Share") }, {
                        val text = PlaylistFiles.toM3u8(pl.items, "")
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("audio/x-mpegurl")
                            .putExtra(Intent.EXTRA_SUBJECT, "${pl.name}.m3u8").putExtra(Intent.EXTRA_TEXT, text), "Share playlist"))
                        menu = false
                    })
                    SMenuItem({ Text("Rename") }, { rename = pl.name; menu = false })
                    SMenuItem({ Text("Delete playlist…", color = C.bad) }, { FileDialogs.deletePl = pl; menu = false })
                }
            }
        }
        if (selected.isNotEmpty()) Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.card2)
            .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${selected.size} selected", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Pill("All") { selected = pl.items.indices.toSet() }
            Pill("RG scan", filled = true) { rgItems = selected.sorted().mapNotNull { pl.items.getOrNull(it) }.map { MusicLibrary.fromPlEntry(it) } }
            Pill("Remove") { val drop = selected; update { p -> p.copy(items = p.items.filterIndexed { j, _ -> j !in drop }) }; selected = emptySet() }
            Text("✕", color = C.muted, fontSize = 18.sp, modifier = Modifier.btnLook(BtnState.NORMAL).clickable { selected = emptySet() }.padding(6.dp))
        } else if (pl.items.isNotEmpty()) PlayListButtons(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) { random ->
            playPlaylist(nav, pl, if (random) pl.items.indices.random() else 0, random = random)
        }
        val state = rememberLazyListState()
        LaunchedEffect(d.highlight) {
            val i = pl.items.indexOfFirst { it.uri == d.highlight }
            if (i >= 0) state.scrollToItem((i - 2).coerceAtLeast(0))
        }
        if (pl.items.isEmpty()) Text("Empty. Long-press songs or folders in the Library → Add to playlist, or add a .cue sheet from the menu.",
            color = C.muted, modifier = Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f).scrollbar(state).padding(horizontal = 16.dp), state = state) {
            if (pl.items.size > 20) stickyHeader { JumpToBox(state, pl.items.map { listOf(it.title, it.artist).joinToString(" ") }, offset = 1) }
            itemsIndexed(pl.items) { i, e ->
                val cur = playing.origin.playlistId == pl.id && playing.index == i
                Row(Modifier.fillMaxWidth().heightIn(min = lrDp(52)).clip(RoundedCornerShape(8.dp))
                    .background(if (i in selected) accent().copy(alpha = 0.18f) else if (cur || e.uri == d.highlight) accent().copy(alpha = 0.12f) else Color.Transparent)
                    .combinedClickable(onClick = { if (selected.isNotEmpty()) selected = if (i in selected) selected - i else selected + i else playPlaylist(nav, pl, i) },
                        onLongClick = { if (selected.isNotEmpty()) selected = if (i in selected) selected - i else selected + i else itemMenu = i }).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (i in selected) "✓" else "${i + 1}", color = if (cur || i in selected) accent() else C.muted, modifier = Modifier.width(36.dp), fontSize = 13.sp)
                    Column(Modifier.weight(1f)) {
                        MarqueeText(e.title, if (cur) accent() else C.text, Modifier.fillMaxWidth(), fontSize = 16.sp, list = "songs", lineHeight = lrLine(16f))
                        val sub = listOfNotNull(e.artist.ifEmpty { null }, e.album.ifEmpty { null }).joinToString(" · ")
                        if (sub.isNotEmpty()) Text(sub, color = C.muted, fontSize = 12.sp, maxLines = 1, lineHeight = lrLine(12f))
                    }
                    Text(if (e.durationMs > 0) fmtTime(e.durationMs) else "–:––", color = C.muted, fontSize = 13.sp)
                    Box {
                        SymButton({ itemMenu = i }, size = lrBtn(), plain = true) { SymIcon(Icons.Filled.MoreVert, "Item options", tint = C.muted) }
                        // Same file menu as everywhere; here also Select, Move up / down and Remove from playlist.
                        FileMenu(nav, MusicLibrary.fromPlEntry(e), itemMenu == i, { itemMenu = -1 }, FileMenuExtras(
                            onSelect = { selected = setOf(i) },
                            allItems = { pl.items.map { MusicLibrary.fromPlEntry(it) } },
                            onMoveUp = if (i > 0) ({ update { p -> p.copy(items = p.items.toMutableList().also { l -> l.add(i - 1, l.removeAt(i)) }) } }) else null,
                            onMoveDown = if (i < pl.items.size - 1) ({ update { p -> p.copy(items = p.items.toMutableList().also { l -> l.add(i + 1, l.removeAt(i)) }) } }) else null,
                            removeLabel = "Remove from playlist",
                            onRemove = { update { p -> p.copy(items = p.items.filterIndexed { j, _ -> j != i }) } }))
                    }
                }
            }
        }
        BottomBar(nav, current = 1)
    }

    rgItems?.let { its -> RgScanDialog(nav, { its }) { rgItems = null; selected = emptySet() } }
    infoPl?.let { it0 -> TagInfoDialog(it0) { infoPl = null } }
    rename?.let { n ->
        AlertDialog(onDismissRequest = { rename = null }, title = { Text("Rename playlist") },
            text = { OutlinedTextField(n, { rename = it }, singleLine = true) },
            confirmButton = { STextButton({ update { it.copy(name = n.ifBlank { it.name }) }; rename = null }) { Text("Save") } },
            dismissButton = { STextButton({ rename = null }) { Text("Cancel") } })
    }
    if (cueChoice) AlertDialog(onDismissRequest = { cueChoice = false }, title = { Text("Add from .cue file") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Where is the .cue file?", color = C.muted)
                Text("On this phone", color = C.text, modifier = Modifier.fillMaxWidth().clickable { cueChoice = false; phoneCue.launch(arrayOf("*/*")) }.padding(10.dp))
                st.sources.filter { it.proto in setOf("smb", "webdav", "http", "sftp", "ftp", "ftps", "nfs") }.forEach { s ->
                    Text(s.name.ifEmpty { s.host }, color = C.text, modifier = Modifier.fillMaxWidth().clickable {
                        cueChoice = false; nav.go(Screen.PickCue(pl.id, s.id, Urls.forSource(s)))
                    }.padding(10.dp))
                }
            }
        },
        confirmButton = {}, dismissButton = { STextButton({ cueChoice = false }) { Text("Cancel") } })
    cueResult?.let { r -> CueSummaryDialog(r, pl) { cueResult = null } }
    if (sendNas) SaveToNasDialog("Send playlist to NAS", "${pl.name}.m3u8", "playlist", { folder -> PlaylistFiles.toM3u8(pl.items, folder).toByteArray() }) { sendNas = false }
}

@Composable
fun CueSummaryDialog(r: CueResult, pl: Playlist, onDone: () -> Unit) {
    val store = App.instance.store
    AlertDialog(onDismissRequest = onDone, title = { Text("Add from .cue") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (r.album.isNotEmpty()) Text(r.album, color = C.text, fontWeight = FontWeight.SemiBold)
                Text("${r.items.size} track${if (r.items.size == 1) "" else "s"} with a valid file", color = C.ok)
                if (r.ignored.isNotEmpty()) Text("${r.ignored.size} ignored — file not found: " + r.ignored.joinToString(", ") { "'$it'" }, color = C.bad, fontSize = 13.sp)
            }
        },
        confirmButton = {
            STextButton({
                store.update { s -> s.copy(playlists = s.playlists.map { p ->
                    if (p.id != pl.id) p else {
                        val have = p.items.map { it.key }.toHashSet()
                        p.copy(items = p.items + r.items.map { MusicLibrary.toPlEntry(it) }.filter { have.add(it.key) })
                    }
                }) }
                onDone()
            }, enabled = r.items.isNotEmpty()) { Text("Add ${r.items.size}") }
        },
        dismissButton = { STextButton(onDone) { Text("Cancel") } })
}

/** Browse a saved source to pick a .cue file (the Library itself never shows .cue files). */
@Composable
fun PickCueScreen(nav: Navigator, p: Screen.PickCue) {
    val st by App.instance.store.state.collectAsState()
    val src = st.sources.firstOrNull { it.id == p.sourceId }
    val pl = st.playlists.firstOrNull { it.id == p.playlistId }
    var entries by remember(p.uri) { mutableStateOf<List<Entry>?>(null) }
    var error by remember(p.uri) { mutableStateOf("") }
    var result by remember { mutableStateOf<CueResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(p.uri) {
        if (src == null) { error = "Source not found"; return@LaunchedEffect }
        Browse.listAll(src, p.uri).onSuccess { l -> entries = l.filter { it.isDir || it.name.ext() == "cue" } }.onFailure { error = it.message ?: "Could not open" }
    }
    Column(Modifier.fillMaxSize()) {
        BackHeader("Pick a .cue file", nav, p.uri)
        val scroll = rememberScrollState()
        Column(Modifier.weight(1f).scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp)) {
            if (error.isNotEmpty()) Text(error, color = C.bad)
            if (busy) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), color = accent(), strokeWidth = 2.dp); Text("  Checking the files in the .cue…", color = C.muted) }
            entries?.forEach { e ->
                Row(Modifier.fillMaxWidth().heightIn(min = lrDp(52)).clickable {
                    if (e.isDir) nav.go(Screen.PickCue(p.playlistId, p.sourceId, e.uri))
                    else if (src != null) scope.launch {
                        busy = true
                        val bytes = readBytes(src, e.uri)
                        result = if (bytes != null) Cue.fromSource(src, e.uri, bytes) else CueResult(emptyList(), listOf(e.name), "")
                        ServerLog.log(src.host, "cue", src.proto.uppercase(), src.user, result!!.items.isNotEmpty(),
                            "${e.name}: ${result!!.items.size} tracks ok, ${result!!.ignored.size} ignored", result!!.ignored.joinToString(", "))
                        busy = false
                    }
                }, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (e.isDir) "▤" else "≡", color = accent(), modifier = Modifier.padding(end = 14.dp))
                    Text(e.name, color = C.text)
                }
                Divider()
            }
        }
    }
    val r = result
    if (r != null && pl != null) CueSummaryDialog(r, pl) { result = null; nav.back() }
}

private suspend fun readBytes(src: Source, uri: String): ByteArray? = withContext(Dispatchers.IO) {
    try {
        when {
            uri.startsWith("smb://") -> SmbFile(app.prj007.sources.net.VpnLink.route(android.net.Uri.decode(uri)), SmbProbe.fileContext(src.smbVersion, src.user, src.password, src.domain)).openInputStream().use { it.readBytes() }
            uri.startsWith("http") -> {
                val req = okhttp3.Request.Builder().url(uri).apply { if (src.user.isNotEmpty()) header("Authorization", okhttp3.Credentials.basic(src.user, src.password)) }.build()
                app.prj007.sources.Net.http.newCall(req).execute().use { it.body?.bytes() }
            }
            else -> null
        }
    } catch (_: Exception) { null }
}

/** Pick a writable saved source + folder, then write a small file there (asks before overwriting). */
@Composable
fun SaveToNasDialog(title: String, defaultName: String, what: String, content: (String) -> ByteArray, onDone: () -> Unit) {
    val st by App.instance.store.state.collectAsState()
    val writable = st.sources.filter { NasWriter.canWrite(it) }
    var src by remember { mutableStateOf(writable.firstOrNull()) }
    var folder by remember(src) { mutableStateOf(src?.path ?: "") }
    var name by remember { mutableStateOf(defaultName) }
    var status by remember { mutableStateOf("") }
    var askReplace by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun doWrite(finalName: String) {
        val s = src ?: return
        scope.launch {
            status = "Saving…"
            val folderUrl = Urls.forSource(s.copy(path = ""), folder)
            NasWriter.write(s, folderUrl, finalName, content(folderUrl), what)
                .onSuccess { ShortNote.show("Saved to NAS: $finalName"); onDone() }.onFailure { status = it.message ?: "Could not save" }
        }
    }
    AlertDialog(onDismissRequest = onDone, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (writable.isEmpty()) Text("No saved SMB or WebDAV source to write to. Add your NAS in Library → LAN first.", color = C.muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    writable.forEach { s -> Pill(s.name.ifEmpty { s.host }, selected = src?.id == s.id) { src = s } }
                }
                Field("Folder on the server", folder) { folder = it }
                Field("File name", name) { name = it }
                if (status.isNotEmpty()) Text(status, color = C.muted, fontSize = 13.sp)
            }
        },
        confirmButton = {
            STextButton({
                val s = src ?: return@STextButton
                scope.launch {
                    if (NasWriter.exists(s, Urls.forSource(s.copy(path = ""), folder), name)) askReplace = true else doWrite(name)
                }
            }, enabled = src != null && name.isNotBlank()) { Text("Save") }
        },
        dismissButton = { STextButton(onDone) { Text("Cancel") } })
    if (askReplace) AlertDialog(onDismissRequest = { askReplace = false }, title = { Text("$name already exists") },
        text = { Text("Replace it, or keep both?") },
        confirmButton = { STextButton({ askReplace = false; doWrite(name) }) { Text("Replace") } },
        dismissButton = { STextButton({
            askReplace = false
            val base = name.substringBeforeLast('.'); val ext = name.substringAfterLast('.', "")
            doWrite("$base (2)" + if (ext.isNotEmpty()) ".$ext" else "")
        }) { Text("Keep both") } })
}

// ---------------- Network logs ----------------
