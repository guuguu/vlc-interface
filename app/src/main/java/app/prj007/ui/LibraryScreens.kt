@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.prj007.ui

import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.data.ServerLog
import app.prj007.data.Source
import app.prj007.data.Station
import app.prj007.data.Zone
import app.prj007.player.Origin
import app.prj007.player.PlayItem
import app.prj007.sources.Browse
import app.prj007.sources.Entry
import app.prj007.sources.library.InternalSource
import app.prj007.sources.library.LocalFolder
import app.prj007.sources.net.M3u
import app.prj007.sources.library.MusicLibrary
import app.prj007.sources.Net
import app.prj007.sources.net.RadioBrowser
import app.prj007.sources.net.RadioStation
import app.prj007.sources.net.SmbErrors
import app.prj007.sources.Urls
import app.prj007.sources.NetBrowse
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import app.prj007.util.fmtTime

@Composable
fun LibraryHeader(title: String, openOutput: () -> Unit, nav: Navigator? = null, actions: @Composable () -> Unit = {}) = Scaled {
    val canBack = nav != null && nav.stack.size > 1
    // Title on its own row (17:59, it was squeezed to one letter per line): the buttons on the first row — fitting the
    // width, shrunk evenly when they don't — and "Library" / "Playlists" under them.
    // 18:00: the title on the first row, the buttons on the row under it (the whole app does the same).
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 6.dp)) {
        PageTitle(title, Modifier.padding(start = 16.dp, bottom = 2.dp), maxLines = 1)
        // 2026-11-29 15:31: the Settings symbol first on the left (a little bigger), the power (Exit) always last on the right.
        FitRow(Modifier.fillMaxWidth(), minGap = 4.dp) {
            if (nav != null) SymButton({ nav.go(Screen.Settings) }, size = 52.dp) { SymIcon(Icons.Filled.Settings, "Settings", Modifier.size(30.dp), tint = C.muted) }
            if (canBack) BackButton(nav!!)
            OutputPill(openOutput)
            actions()
            ExitButton()
        }
    }
}

@Composable
fun HomeButton(nav: Navigator, tint: Color = C.text) {
    SymButton({ nav.home(); nav.replace(Screen.Library()) }) { SymIcon(Icons.Filled.Home, "Home", tint = tint) }
}

@Composable
fun BackHeader(title: String, nav: Navigator, sub: String = "", afterHome: @Composable () -> Unit = {}, gear: Boolean = title != "Settings",
               actions: @Composable () -> Unit = {}) = Scaled {
    // The page title on its own row (2026-11-21 17:57), the first one (18:00): the title (and its line under it) full
    // width on top, then the symbols (back, home … on the left; the page's own and the gear / red ✕ on the right).
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        // Only the title above the buttons (18:03); its small line goes under the button row.
        val inSettings = LocalSettingsClose.current
        // Settings pages: the app's version on top, at the title's right (2026-12-06).
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            PageTitle(title, Modifier.weight(1f))
            if (inSettings) Text("v${app.prj007.App.VERSION}", color = C.muted, fontSize = 12.sp, maxLines = 1,
                modifier = Modifier.padding(start = 8.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SymButton(onClick = { nav.back() }) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
            HomeButton(nav)
            // Every settings sub-page: the gear takes you straight back to the main Settings page (2026-12-06).
            if (inSettings && title != "Settings") SymButton({ SettingsNav.toMain(nav) }) { SymIcon(Icons.Filled.Settings, "Main Settings page", tint = C.text) }
            afterHome()
            Spacer(Modifier.weight(1f))
            actions()
            // Settings pages: a red ✕ straight back to the player (main page when no player is open) instead of the gear.
            if (LocalSettingsClose.current) CloseToPlayerButton(nav)
            // Settings symbol on every other page: opens the main Settings page.
            else if (gear) SymButton({ nav.go(Screen.Settings) }) { SymIcon(Icons.Filled.Settings, "Settings", tint = C.muted) }
        }
        // 299 / 2026-12-14 15:50 (mock-up B): "↑ Export settings" and "↓ Import settings" on their own row under the buttons.
        if (inSettings) PageIO.pageOf(nav.top)?.let { PageIOButtons(it, nav) }
        if (sub.isNotEmpty()) Text(sub, color = C.muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp))
    }
}

/** True on the Settings pages (main and sub-pages): their header shows the red ✕ instead of the gear. */
val LocalSettingsClose = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Red ✕ in a settings page's top-right corner: back to the player that was open, else the main page. */
@Composable
fun CloseToPlayerButton(nav: Navigator) {
    Box(Modifier.padding(horizontal = 6.dp).size(36.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFE24B4A))
        .clickable { SettingsNav.toPlayer(nav) }, contentAlignment = Alignment.Center) {
        Text("✕", color = Color.White, fontSize = 20.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    }
}

object SettingsNav {
    fun isSettingsPage(s: Screen) = s is Screen.Settings || s is Screen.SoundSettings || s is Screen.SettingsGroup ||
        s is Screen.MediaFolders || s is Screen.Backup || s is Screen.AlarmSettings || s is Screen.ClockAspect ||
        s is Screen.EqSettings || s is Screen.EqCalibrate

    /** The main Settings page: back to it when it's under this page, else opened in this page's place. */
    fun toMain(nav: Navigator) {
        val i = nav.stack.indexOfLast { it is Screen.Settings }
        if (i < 0) nav.replace(Screen.Settings)
        else while (nav.stack.lastIndex > i) nav.stack.removeAt(nav.stack.lastIndex)
    }

    /** Back to the most recent player in the stack (songs / radio or video); none → the app's main page. */
    fun toPlayer(nav: Navigator) {
        val i = nav.stack.indexOfLast { it is Screen.Music || it is Screen.Player }
        if (i < 0) { nav.home(); nav.replace(Screen.Library()) }
        else while (nav.stack.lastIndex > i) nav.stack.removeAt(nav.stack.lastIndex)
    }

    /**
     * A sub-page's parent: the settings page it was opened from; opened straight from a player (gear, Subs/Format,
     * Aa Style, long press on the visualisation) → back to that player (2026-11-21 21:08: no stop on the main Settings
     * page on the way back); else the main Settings page.
     */
    fun toParent(nav: Navigator) {
        val prev = nav.stack.getOrNull(nav.stack.lastIndex - 1)
        if (prev != null && (isSettingsPage(prev) || prev is Screen.Music || prev is Screen.Player)) nav.back() else nav.replace(Screen.Settings)
    }
}

/** Save, in a page's top bar: always filled with the accent colour. */
@Composable
fun SaveTopButton(enabled: Boolean = true, label: String = "Save", onClick: () -> Unit) {
    val a = accent()
    Box(Modifier.padding(end = 8.dp).btnLook(if (enabled) BtnState.MAIN else BtnState.INACTIVE, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = BTN_PAD_H, vertical = BTN_PAD_V), contentAlignment = Alignment.Center) {
        Text(label, color = if (enabled) Color(0xFF1A0E05) else BtnLook.offText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
fun LibraryScreen(nav: Navigator, s: Screen.Library, openOutput: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        LibraryHeader("Library", openOutput, nav) {
            when {
                s.tab != 0 || s.sub != 0 -> HomeButton(nav)
                else -> {}
            }
            when {
                s.tab == 1 -> SymButton({ nav.go(Screen.EditSource(Zone.LAN)) }) { SymIcon(Icons.Filled.Add, "Add LAN source", tint = C.text) }
                s.tab == 2 && s.sub == 0 -> SymButton({ nav.go(Screen.EditSource(Zone.INTERNET)) }) { SymIcon(Icons.Filled.Add, "Add internet storage", tint = C.text) }
                else -> {}
            }
            // Open the player that goes with what this tab shows: Radio → radio, Songs / Audio → audio, Video and
            // Streams & IPTV → video.
            val libKind = App.instance.store.state.collectAsState().value.settings.libraryKind
            val (pLabel, pScreen) = when {
                s.tab == 4 -> "Radio" to Screen.Music
                s.tab == 3 -> "Audio" to Screen.Music
                s.tab == 2 && s.sub == 2 -> "Video" to Screen.Player
                libKind == "video" -> "Video" to Screen.Player
                else -> "Audio" to Screen.Music
            }
            val pKind = pLabel.lowercase()
            val pctx = androidx.compose.ui.platform.LocalContext.current
            var swapAsk by remember { mutableStateOf("") }
            // Opens that player: with its own kind loaded now, straight away; otherwise its last queue comes back
            // (paused at its spot) — asked first when something of another kind is playing.
            fun openPlayer(confirmed: Boolean = false) {
                val qk = app.prj007.player.QueueKeeper
                val p = App.instance.player
                val cur = p.state.value.item
                when {
                    qk.kindOf(cur) == pKind -> nav.go(pScreen)
                    !qk.has(pKind) -> {
                        val t = android.widget.Toast.makeText(pctx, "Nothing played in the $pLabel player yet", android.widget.Toast.LENGTH_LONG)
                        t.show(); android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ t.cancel() }, 3000)
                    }
                    cur != null && p.state.value.isPlaying && !confirmed -> swapAsk = qk.kindOf(cur)
                    else -> {
                        qk.restore(p, pKind, force = true)
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ nav.go(pScreen) }, 300)
                    }
                }
            }
            if (swapAsk.isNotEmpty()) AlertDialog(onDismissRequest = { swapAsk = "" }, containerColor = C.panel,
                title = { Text("${swapAsk.replaceFirstChar { it.uppercase() }} is playing", color = C.text) },
                text = { Text("Stop it and bring back your last ${pKind} queue (paused where it was)?", color = C.text, fontSize = 14.sp) },
                confirmButton = { STextButton({ swapAsk = ""; openPlayer(true) }) { Text("Load $pLabel", color = accent(), fontWeight = FontWeight.Bold) } },
                dismissButton = { STextButton({ swapAsk = "" }) { Text("Cancel") } })
            Row(Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, accent().copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                .clickable { openPlayer() }.padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SymIcon(Icons.Filled.PlayArrow, "Open the $pLabel player", tint = accent())
                Text(pLabel, color = accent(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(4.dp))
            // Library menu (the power button is the header's last, 2026-11-29 15:31).
            var libMenu by remember { mutableStateOf(false) }
            var libRg by remember { mutableStateOf(false) }
            Box {
                SymButton({ libMenu = true }) { SymIcon(Icons.Filled.MoreVert, "Library menu", tint = C.text) }
                SDropdownMenu(libMenu, { libMenu = false }) {
                    SMenuItem({ Text("ReplayGain scan — entire library…") }, { libMenu = false; libRg = true })
                    SMenuItem({ Text("ReplayGain scan page") }, { libMenu = false; nav.go(Screen.RgScan) })
                }
            }
            if (libRg) LibraryRgDialog(nav) { libRg = false }
        }
        // Audio / Video switch: every Library tab then lists only that kind of file.
        val kind = App.instance.store.state.collectAsState().value.settings.libraryKind
        if (!(s.tab == 2 && s.sub != 0) && s.tab != 4) Scaled { Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card).padding(3.dp)) {
            listOf("audio" to "♫  Audio", "video" to "▶  Video").forEach { (k, t) ->
                Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(8.dp)).background(if (kind == k) accent() else Color.Transparent)
                    .clickable { App.instance.store.update { it.copy(settings = it.settings.copy(libraryKind = k)) } }, contentAlignment = Alignment.Center) {
                    Text(t, color = if (kind == k) Color(0xFF1A0E05) else C.muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        } // Audio / Video switch
        // Internal · Songs · Radio · LAN · Internet (2026-11-29 15:31), the same with the Video switch (Songs → Videos).
        // The tabs keep their numbers (links and Back go on working); only the order changed.
        AutoFitRow(Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp), spacing = 8.dp) {
            // With the Video switch, "Songs" becomes "Videos" (08:13): the phone's and the indexed network videos.
            listOf(0 to "Internal", 3 to (if (kind == "video") "Videos" else "Songs"), 4 to "Radio", 1 to "LAN", 2 to "Internet", 5 to "Plex").forEach { (i, t) ->
                Pill(t, filled = s.tab == i) { if (s.tab != i) nav.go(Screen.Library(i, if (i == 2 && s.sub == 1) 0 else s.sub)) }
            }
        }
        if (s.tab == 2) Scaled {
            Row(Modifier.padding(horizontal = 20.dp).padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card).padding(3.dp)) {
                // Radio moved to its own section: Internet keeps Storage and Streams & IPTV (sub 0 and 2).
                listOf(0 to "Storage", 2 to "Streams & IPTV").forEach { (i, t) ->
                    Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(8.dp)).background(if (s.sub == i) Color(0xFF2A2F38) else Color.Transparent)
                        .clickable { if (s.sub != i) nav.go(Screen.Library(2, i)) }, contentAlignment = Alignment.Center) {
                        Text(t, color = if (s.sub == i) C.text else C.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            when (s.tab) {
                0 -> InternalTab(nav)
                1 -> SourcesTab(nav, Zone.LAN)
                3 -> if (kind == "video") VideosTab(nav) else SongsTab(nav)
                4 -> RadioTab(nav)
                5 -> PlexTab(nav)                     // Plex (2026-12-10, request 243)
                else -> when (s.sub) {
                    0, 1 -> SourcesTab(nav, Zone.INTERNET)
                    else -> StreamsTab(nav)
                }
            }
        }
        BottomBar(nav, current = 0)
    }
}

/** Library · Playlists · Settings, with the playing bar above it. */
@Composable
fun BottomBar(nav: Navigator, current: Int) {
    val p by App.instance.player.state.collectAsState()
    Column {
        if (p.item != null) MiniPlayer(nav)
        Scaled {
        // Three equal tiles across the width, as big as the screen allows, each with a thin frame (2026-11-29 15:20).
        // As tall as their text plus a small padding, like every button (2026-11-29 16:19).
        TileRow(Modifier.fillMaxWidth().background(C.bg).padding(horizontal = 8.dp, vertical = 6.dp)) {
            listOf("Library", "Playlists", "Settings").forEachIndexed { i, label ->
                Tile(label, Modifier.weight(1f), selected = current == i, color = C.muted) {
                    when (i) {
                        0 -> { nav.home(); nav.replace(Screen.Library()) }
                        1 -> { nav.home(); nav.go(Screen.Playlists) }
                        else -> nav.go(Screen.Settings)
                    }
                }
            }
        }
        }
    }
}

/** Playing bar: tap opens the folder of the playing file; the arrow opens the full player. */
@Composable
fun MiniPlayer(nav: Navigator) {
    val p by App.instance.player.state.collectAsState()
    val item = p.item ?: return
    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card2)) {
    Row(
        Modifier.fillMaxWidth()
            .clickable { openOrigin(nav) }.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(item.title + if (item.isRadio) " · Live" else "", color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = when {
                p.error.isNotEmpty() -> p.error
                p.nowPlaying.isNotEmpty() -> "Now: ${p.nowPlaying}"
                p.buffering < 100f && !p.isPlaying -> "Buffering…"
                item.isRadio -> "Radio"
                else -> listOfNotNull(p.metaArtist.ifEmpty { null }, "${fmtTime(p.time)} / ${fmtTime(p.length)}").joinToString(" · ")
            }
            Text(sub, color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SymButton({ nav.go(if (item.isMusic || item.isRadio) Screen.Music else Screen.Player) }) {
            SymIcon(Icons.Filled.KeyboardArrowUp, "Open player", tint = C.text)
        }
        SymButton({ App.instance.player.togglePause() }) {
            Text(if (p.isPlaying) "❚❚" else "▶", color = accent(), fontSize = 18.sp)
        }
        SymButton({ App.instance.player.stop() }) { Text("✕", color = C.muted, fontSize = 32.sp) }
    }
    // Progress along the bottom edge of the bar (not for live radio/streams).
    val len = if (item.endMs > 0) item.endMs - item.startMs else p.length
    if (len > 0) {
        val pos = (p.time - (if (item.startMs > 0) item.startMs else 0)).coerceAtLeast(0)
        Box(Modifier.fillMaxWidth().height(3.dp).background(C.line)) {
            Box(Modifier.fillMaxWidth((pos.toFloat() / len).coerceIn(0f, 1f)).fillMaxHeight().background(accent()))
        }
    }
    }
}

// ---------------- Internal ----------------

@Composable
fun InternalTab(nav: Navigator) {
    val ctx = LocalContext.current
    val st by App.instance.store.state.collectAsState()
    var folders by remember { mutableStateOf(InternalCache.folders) }      // last list at once, then refreshed
    var busy by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var menuFor by remember { mutableStateOf<LocalFolder?>(null) }
    var addFolder by remember { mutableStateOf<LocalFolder?>(null) }
    var rgFolder by remember { mutableStateOf<LocalFolder?>(null) }
    var deleteFolder by remember { mutableStateOf<Pair<LocalFolder, List<Entry>>?>(null) }
    var blackFolder by remember { mutableStateOf<LocalFolder?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(reload) { folders = InternalSource.folders(ctx).also { InternalCache.folders = it } }
    // Same place in the list after going into a folder and back.
    val scroll = rememberKeptScroll("lib:internal:" + App.instance.store.current.settings.libraryKind, folders != null)
    Column(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp)) {
        // "Continue watching" card removed (user request); videos still resume where they were left.
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("On this phone", Modifier.weight(1f))
            // Reindex all (276): Android's media scan of every folder again, and the phone's song / video lists read anew.
            Pill(if (busy == "*") "Reindexing…" else "⟳ Reindex all") {
                scope.launch {
                    busy = "*"
                    SongsCache.phone = null; SongsCache.phoneVideos = null
                    folders?.forEach { f -> withTimeoutOrNull(20_000) { InternalSource.rescan(ctx, f.relativePath) } }
                    val now = System.currentTimeMillis()
                    App.instance.store.update { s -> s.copy(scanned = s.scanned + (folders ?: emptyList()).associate { it.id to now }) }
                    reload++; busy = ""
                }
            }
        }
        when {
            folders == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent()) }
            folders!!.isEmpty() -> Text("No videos or music found. Allow access to videos and music when Android asks, then tap Reindex all.", color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
            else -> folders!!.filter { if (st.settings.libraryKind == "video") it.videos > 0 else it.songs > 0 }.also { shown ->
                if (shown.isEmpty()) Text(if (st.settings.libraryKind == "video") "No videos on the phone." else "No music on the phone.", color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
            }.forEach { f ->
                Row(Modifier.fillMaxWidth().heightIn(min = lrDp(64)).combinedClickable(onClick = { nav.go(Screen.Folder(f)) }, onLongClick = { menuFor = f }),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(C.card2), contentAlignment = Alignment.Center) { Text("▤", color = accent(), fontSize = 28.sp) }
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(f.name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        val n = if (st.settings.libraryKind == "video") f.videos else f.songs
                        Text("$n ${if (st.settings.libraryKind == "video") (if (n == 1) "video" else "videos") else (if (n == 1) "song" else "songs")} · ${ago(st.scanned[f.id] ?: 0)}", color = C.muted, fontSize = 13.sp)
                    }
                    Box {
                        if (menuFor == f) EntryMenu(Entry(f.name, f.relativePath, true), true, null, onDismiss = { menuFor = null },
                            onPlayNext = { scope.launch { App.instance.player.playNext(ofKind(MusicLibrary.collectLocal(ctx, f, true))) } },
                            onQueue = { scope.launch { App.instance.player.addToQueue(ofKind(MusicLibrary.collectLocal(ctx, f, true))) } },
                            onAddPlaylist = { addFolder = f },
                            onRgScan = if (st.settings.libraryKind == "audio") ({ rgFolder = f }) else null,
                            onDelete = null,   // deleting files: only from Settings → Delete a file
                            onRemove = { blackFolder = f },
                            onPlay = { scope.launch { ofKind(MusicLibrary.collectLocal(ctx, f, true)).takeIf { it.isNotEmpty() }?.let { l ->
                                App.instance.player.playQueue(l, 0, app.prj007.player.Origin("local", title = f.name, localFolderId = f.id))
                                nav.go(if (l.first().isMusic) Screen.Music else Screen.Player) } } },
                            folderInfo = FolderInfo(f.name, f.relativePath, "Phone"), collect = { ofKind(MusicLibrary.collectLocal(ctx, f, true)) })
                    }
                    SymButton({
                        scope.launch {
                            busy = f.id
                            withTimeoutOrNull(20_000) { InternalSource.rescan(ctx, f.relativePath) }
                            SongsCache.phone = null; SongsCache.phoneVideos = null      // read anew (276)
                            App.instance.store.update { s -> s.copy(scanned = s.scanned + (f.id to System.currentTimeMillis())) }
                            reload++; busy = ""
                        }
                    }, plain = true) {
                        if (busy == f.id) CircularProgressIndicator(Modifier.size(18.dp), color = accent(), strokeWidth = 2.dp)
                        else SymIcon(Icons.Filled.Refresh, "Reindex ${f.name}", tint = C.muted)
                    }
                }
                Divider()
            }
        }
        Box(Modifier.height(16.dp))
    }
    addFolder?.let { f -> AddToPlaylistDialog({ ofKind(MusicLibrary.collectLocal(ctx, f, true)) }) { addFolder = null } }
    rgFolder?.let { f -> RgScanDialog(nav, { MusicLibrary.collectLocal(ctx, f, true) }) { rgFolder = null } }
    blackFolder?.let { f ->
        FolderContentConfirm("Remove folder from lists?", f.relativePath + "\nNever re-added (rescans, adds). Nothing is deleted.", false, "Remove from lists",
            { phoneFolderFiles(ctx, f).map { it.second } },
            onConfirm = { HiddenFiles.hide("local:${f.id}"); blackFolder = null; reload++ }, onCancel = { blackFolder = null })
    }
    deleteFolder?.let { (f, files) ->
        if (files.isEmpty()) deleteFolder = null
        else DeleteDialog(files.map { it.uri }, f.name, files.sumOf { it.size.coerceAtLeast(0) }, files.size) { deleteFolder = null; reload++ }
    }
}

@Composable
fun FolderScreen(nav: Navigator, folder: LocalFolder, highlight: String, video: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // Shown at once from the last listing (so coming back keeps your place), then refreshed.
    val ck = "local:" + folder.id + if (video) "#v" else ""
    var files by remember { mutableStateOf(ListCache.get(ck)) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(folder.id, reload) {
        // Subfolders holding songs or videos (from the phone's media list), then this folder's files; from the video
        // player also its subtitle files (read from the folder itself, when Android lets the app see them).
        val rel = folder.relativePath
        val subs = try {
            InternalSource.folders(ctx, all = true).filter { it.volume == folder.volume && it.relativePath.startsWith(rel) && it.relativePath != rel }
                .groupBy { it.relativePath.removePrefix(rel).substringBefore('/') }
                .filterKeys { it.isNotEmpty() }
                .map { (name, fs) -> Entry(name, "localdir:${folder.volume}:$rel$name/", true, meta = "${fs.sumOf { it.count }} files") }
                .sortedBy { it.name.lowercase() }
        } catch (_: Exception) { emptyList() }
        val own = if (rel.isEmpty()) emptyList() else InternalSource.files(ctx, folder)
        val subFiles = if (!video) emptyList() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                (java.io.File(app.prj007.sources.library.MusicFolderAccess.pathFor(folder.volume, rel)).listFiles() ?: emptyArray())
                    .filter { it.isFile && (app.prj007.sources.media.SubtitleFiles.isSub(it.name) || app.prj007.sources.media.SubtitleFiles.isSeasonArchive(it.name)) && !it.name.startsWith(".") }
                    .map { Entry(it.name, it.path, false, it.length()) }
            } catch (_: Exception) { emptyList() }
        }
        files = (subs + own + subFiles).also { ListCache.put(ck, it) }
    }
    val title = if (folder.relativePath.isEmpty()) (if (folder.volume == android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY) "Phone" else "SD card") else folder.name
    Column(Modifier.fillMaxSize()) {
        // From the video player (request 318): ▶ back to the video in the header.
        BackHeader(title, nav, folder.relativePath.ifEmpty { "Top of the storage" }) { if (video) SymButton({ nav.backToPlayer() }) { Text("▶", color = accent(), fontSize = 22.sp) } }
        // The place and the path (request 318): the storage's top, then every folder down to this one, each a tap away.
        val rel = folder.relativePath.trimEnd('/')
        val root = if (folder.volume == android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY) "Phone" else "SD card"
        val segs = if (rel.isEmpty()) emptyList() else rel.split('/')
        val crumbs = listOf<Pair<String, (() -> Unit)?>>(root to { nav.replace(Screen.Folder(LocalFolder("${folder.volume}:", root, "", 0, folder.volume), "", video)) }) +
            segs.mapIndexed { i, n -> n to {
                val pr = segs.take(i + 1).joinToString("/") + "/"
                nav.replace(Screen.Folder(LocalFolder("${folder.volume}:$pr", n, pr, 0, folder.volume), "", video))
            } }
        PathBar(nav, video, "vol:" + folder.volume, crumbs)
        if (video) SubZipPickDialog(nav)
        Box(Modifier.weight(1f)) {
            MediaList(nav, files, "", folder.name.removeSuffix(" (SD card)"), null, "local:${folder.volume}:${folder.relativePath}",
                Origin("local", folder.volume, folder.relativePath, folder.name, localFolderId = folder.id), highlight,
                onOpenDir = { e ->
                    if (e.uri.startsWith("localdir:")) {
                        val id = e.uri.removePrefix("localdir:"); val r = id.substringAfter(':')
                        nav.go(Screen.Folder(LocalFolder(id, e.name, r, 0, folder.volume), "", video))
                    }
                }, onRefresh = { reload++ },
                kindOverride = if (video) "video" else null,
                onSubtitle = if (!video) null else ({ e -> useSubtitle(nav, ctx, scope, null, e) }))
        }
        // From the video player: no bottom bar (▶ in the header goes back to the video, request 318).
        if (!video) BottomBar(nav, current = 0)
    }
}

/** A subtitle file picked while browsing from the video player: put on the video playing, back to the player. */
fun useSubtitle(nav: Navigator, ctx: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, src: Source?, e: Entry) {
    val player = App.instance.player
    val item = player.state.value.item?.takeIf { !it.isMusic && !it.isRadio } ?: run { ShortNote.show("No video is playing"); return }
    ShortNote.show(if (app.prj007.sources.media.SubtitleFiles.isZip(e.name)) "Opening ${e.name}…" else "Loading subtitles…")
    scope.launch {
        // A season archive: its subtitles listed to pick from (this episode's first).
        if (app.prj007.sources.media.SubtitleFiles.isZip(e.name)) {
            val inside = app.prj007.sources.media.SubtitleFiles.unzip(ctx, item, src, app.prj007.sources.media.SubtitleFiles.BEntry(e.name, e.uri, 'z'))
            if (inside.isEmpty()) { ShortNote.show("No subtitles inside ${e.name}"); return@launch }
            SubZipPick.files.value = e.name to inside.sortedWith(compareBy({ !app.prj007.sources.media.SubtitleFiles.belongs(item, it.name) }, { it.name.lowercase() }))
            return@launch
        }
        val f = app.prj007.sources.media.SubtitleFiles.fetch(ctx, item, src, app.prj007.sources.media.SubtitleFiles.BEntry(e.name, e.uri, 's'))
        if (f == null) { ShortNote.show("Could not read ${e.name}"); return@launch }
        player.addSubtitleFile(android.net.Uri.fromFile(f), keep = true)
        ShortNote.show("Subtitles on: ${e.name}")
        nav.backToPlayer()
    }
}

/** A season archive opened while browsing from the video player: (its name, the subtitles in it). */
object SubZipPick { val files = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, List<java.io.File>>?>(null) }

/** Pick a subtitle from the season archive: it goes on the video playing, back to the player. */
@Composable
fun SubZipPickDialog(nav: Navigator) {
    val z by SubZipPick.files.collectAsState()
    val (name, files) = z ?: return
    val item = App.instance.player.state.collectAsState().value.item
    AlertDialog(scrollText = false, onDismissRequest = { SubZipPick.files.value = null }, containerColor = C.panel,
        title = { Text(name, color = C.text, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).vScroll()) {
                files.forEach { f ->
                    val mine = item != null && app.prj007.sources.media.SubtitleFiles.belongs(item, f.name)
                    Text(f.name, color = if (mine) accent() else C.text, fontSize = 14.sp, fontWeight = if (mine) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().clickable {
                            SubZipPick.files.value = null
                            App.instance.player.addSubtitleFile(android.net.Uri.fromFile(f), keep = true)
                            ShortNote.show("Subtitles on: ${f.name}")
                            nav.backToPlayer()
                        }.padding(vertical = 9.dp))
                }
            }
        },
        confirmButton = { STextButton({ SubZipPick.files.value = null }) { Text("Cancel") } })
}

/**
 * Top of a folder page (2026-11-22 08:02): "⬆ Up one level" (when there is one) and the places to jump to — the
 * phone, its SD card, and every LAN / Internet location that answers now (checked when the page opens).
 */
@Composable
fun PlacesBar(nav: Navigator, onUp: (() -> Unit)?, upName: String, video: Boolean, current: String = "") {
    val st by App.instance.store.state.collectAsState()
    val ctx = LocalContext.current
    val srcs = remember(st.sources) { st.sources.filter { it.proto != "m3u" && it.proto != "upnp" } }
    val up = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(srcs) {
        srcs.forEach { s -> launch {
            up[s.id] = PlacesReach.check(s)
        } }
    }
    var sd by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        sd = try { InternalSource.folders(ctx, all = true).map { it.volume }.firstOrNull { it != android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY } } catch (_: Exception) { null }
    }
    fun local(vol: String, name: String) = Screen.Folder(LocalFolder("$vol:", name, "", 0, vol), "", video)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (onUp != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onUp() }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("⬆", color = accent(), fontSize = 32.sp, modifier = Modifier.padding(end = 8.dp))
            Text("Up one level" + if (upName.isNotEmpty()) " · $upName" else "", color = accent(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            // The place being browsed is always lit in the accent colour (2026-11-29 19:03): the phone / SD card, or the
            // network location actually in use.
            val a = accent()
            @Composable fun chip(label: String, on: Boolean, here: Boolean = false, go: () -> Unit) =
                Box(Modifier.clip(RoundedCornerShape(14.dp)).background(if (here) a.copy(alpha = 0.22f) else C.card2)
                    .border(1.dp, if (here) a else Color.Transparent, RoundedCornerShape(14.dp))
                    .clickable(enabled = on) { go() }.padding(horizontal = 10.dp, vertical = 5.dp)) {
                    Text(label, color = if (here) a else if (on) C.text else C.muted.copy(alpha = 0.5f), fontSize = 12.sp, maxLines = 1,
                        fontWeight = if (here) FontWeight.SemiBold else FontWeight.Normal)
                }
            val primary = android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
            chip("📱 Phone", true, here = current == "vol:$primary") { nav.replace(local(primary, "Phone")) }
            sd?.let { v -> chip("💾 SD card", true, here = current.startsWith("vol:") && current != "vol:$primary") { nav.replace(local(v, "SD card")) } }
            srcs.forEach { s ->
                val ok = up[s.id]
                val here = current == "src:" + s.id
                // Only places that answer can be opened; still checking: shown dim. The one being browsed is always shown.
                if (ok != false || here) chip((if (s.zone == app.prj007.data.Zone.LAN) "🏠 " else "🌐 ") + s.name.ifBlank { s.host }, ok == true || here, here) {
                    nav.replace(Screen.Browse(s.id, Urls.forSource(s), s.name.ifBlank { s.host }, "", video))
                }
            }
        }
    }
}

/**
 * Top of a folder page (2026-12-15 19:20, request 318, browse option 1): the place being browsed on a button that
 * lists every other place (phone, SD card, the LAN / Internet locations that answer now), and under it the path —
 * every level a tap away, the folder shown lit. Replaces the big "⬆ Up one level" and the sideways row of places.
 */
@Composable
fun PathBar(nav: Navigator, video: Boolean, current: String, crumbs: List<Pair<String, (() -> Unit)?>>) {
    val st by App.instance.store.state.collectAsState()
    val ctx = LocalContext.current
    val srcs = remember(st.sources) { st.sources.filter { it.proto != "m3u" && it.proto != "upnp" } }
    val up = remember { mutableStateMapOf<String, Boolean>() }
    LaunchedEffect(srcs) { srcs.forEach { s -> launch { up[s.id] = PlacesReach.check(s) } } }
    var sd by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        sd = try { InternalSource.folders(ctx, all = true).map { it.volume }.firstOrNull { it != android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY } } catch (_: Exception) { null }
    }
    fun local(vol: String, name: String) = Screen.Folder(LocalFolder("$vol:", name, "", 0, vol), "", video)
    val primary = android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
    val here = when {
        current == "vol:$primary" -> "📱 Phone"
        current.startsWith("vol:") -> "💾 SD card"
        else -> srcs.firstOrNull { "src:" + it.id == current }?.let { (if (it.zone == app.prj007.data.Zone.LAN) "🏠 " else "🌐 ") + it.name.ifBlank { it.host } } ?: "Places"
    }
    var menu by remember { mutableStateOf(false) }
    val a = accent()
    // One row (19:48): the place button, then the path scrolling beside it — the list gets the room.
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(Modifier.widthIn(max = 150.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, a, RoundedCornerShape(10.dp)).clickable { menu = true }
                .padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(here, color = a, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("  ▾", color = a, fontSize = 14.sp)
            }
            SDropdownMenu(menu, { menu = false }) {
                SMenuItem({ Text("📱 Phone") }, { menu = false; nav.replace(local(primary, "Phone")) })
                sd?.let { v -> SMenuItem({ Text("💾 SD card") }, { menu = false; nav.replace(local(v, "SD card")) }) }
                srcs.forEach { s ->
                    val ok = up[s.id]
                    // Only places that answer can be opened; still checking: shown, dim.
                    if (ok != false) SMenuItem({ Text((if (s.zone == app.prj007.data.Zone.LAN) "🏠 " else "🌐 ") + s.name.ifBlank { s.host }, color = if (ok == true) C.text else C.muted) },
                        { menu = false; nav.replace(Screen.Browse(s.id, Urls.forSource(s), s.name.ifBlank { s.host }, "", video)) }, enabled = ok == true)
                }
            }
        }
        if (crumbs.isNotEmpty()) {
            val hs = rememberScrollState()
            // The folder shown at the right end, in view.
            LaunchedEffect(crumbs.size) { hs.scrollTo(hs.maxValue) }
            Row(Modifier.weight(1f).padding(start = 8.dp).horizontalScroll(hs), verticalAlignment = Alignment.CenterVertically) {
                crumbs.forEachIndexed { i, (name, go) ->
                    val last = i == crumbs.lastIndex
                    if (i > 0) Text("›", color = C.muted, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 4.dp))
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).btnLook(if (last) BtnState.ACTIVE else BtnState.NORMAL, RoundedCornerShape(10.dp))
                        .then(if (go != null && !last) Modifier.clickable { go() } else Modifier).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(name, color = if (last) onAccent(a) else C.text, fontSize = 13.sp, maxLines = 1, fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

/** Which locations answer (each checked at most every 20 s), for the places bar. */
object PlacesReach {
    private val at = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Boolean>>()
    suspend fun check(s: Source): Boolean {
        at[s.id]?.let { (t, v) -> if (System.currentTimeMillis() - t < 20_000) return v }
        val ok = try { Net.reachable(app.prj007.sources.net.VpnLink.routeHost(Urls.hostOnly(s.host)), if (s.port > 0) s.port else s.defaultPort) } catch (_: Exception) { false }
        at[s.id] = System.currentTimeMillis() to ok
        return ok
    }
}

// ---------------- LAN + Internet storage ----------------

@Composable
fun SourcesTab(nav: Navigator, zone: Zone) {
    val st by App.instance.store.state.collectAsState()
    val list = st.sources.filter { it.zone == zone && it.proto != "m3u" }
    // 2026-11-28 02:08 (request 32): every LAN location that also has a VPN address shows again under Internet, as a
    // linked twin — the same location (folders, index, login), reached at its VPN address; edited / deleted with it.
    val twins = if (zone == Zone.INTERNET) st.sources.filter { it.zone == Zone.LAN && it.proto != "upnp" && it.vpnHost.isNotBlank() } else emptyList()
    val online = remember { mutableStateMapOf<String, Boolean>() }
    var found by remember { mutableStateOf<List<Entry>?>(null) }
    // Re-check reachability every 20 s while the tab is visible.
    LaunchedEffect(list.map { it.id } + twins.map { "twin:" + it.id + it.vpnHost }) {
        while (true) { UiAlive.await();
            list.forEach { s ->
                launch {
                    val host = Urls.hostOnly(s.host)
                    online[s.id] = if (s.proto == "upnp") true else Net.reachable(host, if (s.port > 0) s.port else s.defaultPort)
                }
            }
            twins.forEach { s -> launch { online["twin:" + s.id] = Net.reachable(Urls.hostOnly(s.vpnHost), if (s.port > 0) s.port else s.defaultPort) } }
            kotlinx.coroutines.delay(20_000)
        }
    }
    // 2026-11-28 01:13: the servers found on the LAN are remembered (name, address); one not found now still shows,
    // marked, and can be used — a connection that fails says the address may not be valid any more.
    var seenGone by remember { mutableStateOf<List<Entry>>(emptyList()) }
    if (zone == Zone.LAN) LaunchedEffect(Unit) {
        val f = NetBrowse.discover()
        found = f
        seenGone = try { LanSeen.remember(f) } catch (_: Exception) { emptyList() }
    }
    val scroll = rememberKeptScroll("lib:sources:$zone")
    Column(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (zone == Zone.LAN) CardBox(Modifier.clickable { nav.go(Screen.ServerCheck("")) }) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Check a server", color = C.text, fontWeight = FontWeight.SemiBold)
                    Text("Type a host name or IP — see what it offers and what you still need to connect", color = C.muted, fontSize = 13.sp)
                }
                Text("›", color = C.muted, fontSize = 20.sp)
            }
        }
        SectionTitle(if (zone == Zone.LAN) "Saved on your LAN" else "Remote storage")
        if (list.isEmpty() && twins.isEmpty()) Text(
            if (zone == Zone.LAN) "No LAN sources yet. Tap + to add your NAS, or save one found below."
            else "No remote storage yet. Tap + or a preset below to add a seedbox, Nextcloud or FTP server.",
            color = C.muted, fontSize = 14.sp
        )
        list.forEach { s -> SourceCard(nav, s, online[s.id]) }
        twins.forEach { s -> SourceCard(nav, s, online["twin:" + s.id], twin = true) }
        if (zone == Zone.LAN) {
            SectionTitle("Found on your LAN")
            CardBox {
                when {
                    found == null -> Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = accent(), strokeWidth = 2.dp)
                        Text("  Looking for servers…", color = C.muted, fontSize = 14.sp)
                    }
                    found!!.isEmpty() && seenGone.isEmpty() -> Text("Nothing announced itself. You can still add a server by its address.", color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                    else -> (found!! + seenGone).forEach { e ->
                        val gone = e in seenGone
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 14.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name + if (gone) "  · not found now" else "", color = if (gone) C.muted else C.text, fontSize = 14.sp)
                                Text(e.meta + " · " + e.uri, color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            val proto = e.uri.substringBefore("://").lowercase()
                            val draft = remember(e.uri) { if (proto == "upnp") Source(zone = Zone.LAN, proto = "upnp", name = e.name, host = e.uri)
                                else Source(zone = Zone.LAN, proto = proto, name = e.name, host = Urls.hostOnly(e.uri.substringAfter("://"))) }
                            // A location found on the LAN (16:59): "+ Folder" too — adding a folder saves the location with it.
                            var pickFound by remember { mutableStateOf(false) }
                            val lanScope = rememberCoroutineScope()
                            // A remembered address not found now: checked first; not answering → said so, nothing opened.
                            fun tryGone(then: () -> Unit) {
                                if (!gone || proto == "upnp") { then(); return }
                                lanScope.launch {
                                    val ok = try { app.prj007.sources.Net.reachable(draft.host, draft.defaultPort, 3_000) } catch (_: Exception) { false }
                                    if (ok) then() else ShortNote.show("${e.name} doesn't answer at ${draft.host} — this address may not be valid any more")
                                }
                            }
                            if (proto != "upnp") Pill("+ Folder") { tryGone { pickFound = true } }
                            if (pickFound) AddFolderDialog(draft) { pickFound = false }
                            Box(Modifier.width(6.dp))
                            Pill("Save as preset") { tryGone { nav.go(Screen.EditSource(Zone.LAN, draft = draft)) } }
                        }
                        Divider()
                    }
                }
            }
        } else {
            SectionTitle("Add remote storage")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("sftp" to "SFTP", "webdav" to "WebDAV", "ftps" to "FTP/FTPS", "http" to "HTTP").forEach { (p, l) ->
                    Pill(l) { nav.go(Screen.EditSource(Zone.INTERNET, draft = Source(zone = Zone.INTERNET, proto = p))) }
                }
            }
        }
        Box(Modifier.height(16.dp))
    }
}

/** Thin divider and a small muted label: the card's sections (2026-11-28 request 31, mock-up v2). */
@Composable
private fun CardSection(label: String) {
    Box(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp).height(1.dp).background(C.line))
    if (label.isNotEmpty()) Text(label, color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 14.dp, top = 6.dp, bottom = 4.dp))
}

/** One button of the card: same corner, padding and text size everywhere. */
@Composable
private fun CardBtn(text: String, color: Color, border: Color, modifier: Modifier = Modifier, fill: Color = Color.Transparent,
                    center: Boolean = true, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(fill).border(1.dp, border, RoundedCornerShape(8.dp)).pressFlash(RoundedCornerShape(8.dp))
        .combinedClickable(onClick = onClick, onLongClick = onLong ?: { showFullText(text) }).padding(horizontal = BTN_PAD_H, vertical = BTN_PAD_V),
        contentAlignment = if (center) Alignment.Center else Alignment.CenterStart) {
        Text(text, color = color, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A saved LAN / Internet location (2026-11-28 02:02–02:05, request 31, mock-up v2): header (share name on one line, the
 * address under it), Address (left column Auto and + under it; right column one address per row, kind on the left and
 * the IP on the right, each address once), Folders (one row per folder with its own 🔍 Index), the actions (+ Folder,
 * ↻ Rescan, 🗑 Delete, equal buttons), Write access (state left, Check right).
 * [twin]: the LAN location shown again under Internet at its VPN address (request 32) — same folders and index; its
 * address and deleting stay on the LAN card.
 */
@Composable
fun SourceCard(nav: Navigator, s: Source, online: Boolean?, twin: Boolean = false) {
    val a = accent()
    var help by remember { mutableStateOf("") }
    if (help.isNotEmpty()) HelperDialog(help, SettingHelp.text(help, "")) { help = "" }
    CardBox {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp).clickable {
            nav.go(Screen.Browse(s.id, Urls.forSource(s), s.name))
        }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(C.card2), contentAlignment = Alignment.Center) {
                Text(if (twin) "VPN" else if (s.smbVersion == "SMB1") "SMB1" else s.proto.uppercase().take(6), color = a, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                // The share's name alone on one line ("192.168.5.1 · Transcend" → "Transcend"); the address is under it.
                val title = s.name.ifEmpty { s.host }.let { n -> if (n.startsWith(s.host + " · ")) n.removePrefix(s.host + " · ") else n }.ifEmpty { s.host }
                Text(title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val addr = if (twin) Urls.forSource(s).replaceFirst(s.host, s.vpnHost) else Urls.forSource(s)
                Text(addr, color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val (label, col) = when (online) { null -> "…" to C.muted; true -> "Online" to C.ok; false -> "Offline" to C.muted }
            Text(label, color = col, fontSize = 12.sp)
            if (s.zone == Zone.INTERNET) Text(if (s.wifiOnly) " Wi-Fi only" else " Any network", color = C.muted, fontSize = 11.sp)
            SymButton({ nav.go(Screen.LogPage(ServerLog.keyOf(s.host))) }, plain = true) { SymIcon(Icons.Filled.Info, "Log for ${s.name}", tint = C.muted) }
            SymButton({ nav.go(Screen.EditSource(s.zone, s.id)) }, plain = true) { SymIcon(Icons.Filled.MoreVert, "Edit ${s.name}", tint = C.muted) }
        }
        if (twin) Text("🔗 Linked to the LAN location — same folders, index and login, reached through the VPN. Its addresses and Delete are on the LAN card.",
            color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 6.dp))
        // Samba shares: read through SMB, SFTP or Auto (2026-11-29 13:29, mock-up approved: SMB / SFTP / Auto).
        if (s.proto == "smb" && !twin) AccessSection(s) { help = it }
        // LAN servers: which address to use. Long-press an added address to remove it.
        if (s.zone == Zone.LAN && s.proto != "upnp" && !twin) {
            val vl = app.prj007.sources.net.VpnLink
            val vpnOn by vl.vpnUp.collectAsState()
            val inUse = remember(s, vpnOn, online) { vl.hostNow(s) }
            var adding by remember { mutableStateOf(false) }
            var removing by remember { mutableStateOf<String?>(null) }
            CardSection("Address")
            // Each address once: the LAN one, then the others (the VPN one marked), the LAN one never repeated.
            val others = s.altHosts.filter { !it.equals(s.host, true) }.distinctBy { it.lowercase() }
            val rows: List<Pair<String, String>> = listOf("LAN" to s.host) + others.map { h -> (if (h == s.vpnHost) "VPN" else "Other") to h }
            val auto = s.addrMode == "auto" || s.addrMode.isBlank()
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.width(64.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (s.vpnHost.isNotBlank() || others.isNotEmpty())
                        CardBtn("Auto", if (auto) onAccent(a) else C.text, if (auto) a else C.line, Modifier.fillMaxWidth(), fill = if (auto) a else Color.Transparent,
                            onLong = { help = "Address: Auto" }) { vl.setMode(s, "auto"); if (AutoHelp.ok("library", "Address: Auto")) help = "Address: Auto" }
                    CardBtn("+", C.text, C.line, Modifier.fillMaxWidth(), onLong = { help = "Address: +" }) {
                        if (AutoHelp.ok("library", "Address: +")) help = "Address: +"
                        adding = true
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rows.forEach { (kind, h) ->
                        val sel = when (kind) {
                            "LAN" -> s.addrMode == "lan" || (s.vpnHost.isBlank() && others.isEmpty() && auto)
                            else -> s.addrMode == h || (s.addrMode == "vpn" && h == s.vpnHost)
                        }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (sel) a else Color.Transparent)
                            .border(1.dp, if (sel) a else C.line, RoundedCornerShape(8.dp))
                            .combinedClickable(onClick = { vl.setMode(s, if (kind == "LAN") "lan" else h) }, onLongClick = { if (kind != "LAN") removing = h })
                            .padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(kind, color = if (sel) onAccent(a) else C.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(h, color = if (sel) onAccent(a) else C.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (sel) FontWeight.SemiBold else null)
                        }
                    }
                }
            }
            val kindNow = when { inUse.equals(s.host, true) -> "LAN"; inUse == s.vpnHost -> "VPN"; else -> "other" }
            Text("In use: $inUse ($kindNow)", color = a, fontSize = 12.sp, modifier = Modifier.padding(start = 14.dp, top = 6.dp))
            if (adding) {
                var ip by remember { mutableStateOf("") }
                AlertDialog(onDismissRequest = { adding = false }, containerColor = C.panel,
                    title = { Text("Another address for ${s.name.ifBlank { s.host }}", color = C.text) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Same server on another network (ZeroTier, Tailscale …). Its folders and files stay the same.", color = C.muted, fontSize = 12.sp)
                            OutlinedTextField(ip, { ip = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("Address") },
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri))
                        }
                    },
                    confirmButton = { STextButton({ vl.addAddress(s, ip); adding = false }, enabled = ip.isNotBlank()) { Text("Save", color = a) } },
                    dismissButton = { STextButton({ adding = false }) { Text("Cancel") } })
            }
            removing?.let { h ->
                AlertDialog(onDismissRequest = { removing = null }, containerColor = C.panel,
                    title = { Text("Remove $h?", color = C.text) },
                    text = { Text("${s.name.ifBlank { s.host }} keeps its other addresses.", color = C.muted, fontSize = 13.sp) },
                    confirmButton = { STextButton({ vl.removeAddress(s, h); removing = null }, danger = true) { Text("Remove", color = C.bad) } },
                    dismissButton = { STextButton({ removing = null }) { Text("Cancel") } })
            }
        }
        // Folders to reindex from the start, waiting for the answer (276).
        var reindexAsk by remember { mutableStateOf<List<String>?>(null) }
        // Folders: one row each, its own 🔍 Index on the right (long press: Reindex).
        if (s.pins.isNotEmpty()) CardSection("Folders")
        val idxBusy by app.prj007.sources.library.NetIndex.busy.collectAsState()
        val idxVer by app.prj007.sources.library.NetIndex.version.collectAsState()
        s.pins.forEachIndexed { i, pin ->
            val name = pin.trim('/').substringAfterLast('/')
            if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(C.line.copy(alpha = 0.5f)))
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                // A pin holds the folder's full path on the server (share included): built from the server alone.
                Text("▤ $name", color = C.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { nav.go(Screen.Browse(s.id, Urls.forSource(s.copy(path = ""), pin), name)) }.padding(vertical = 6.dp))
                val indexed = remember(idxVer) { app.prj007.sources.library.NetIndex.has(s, pin) }
                val stopped = remember(idxVer, idxBusy) { app.prj007.sources.library.NetIndex.hasStopped(s, pin) }
                // Long press: reindex this folder from the start (276).
                Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, if (indexed || stopped) a else C.line, RoundedCornerShape(8.dp)).combinedClickable(onClick = {
                    app.prj007.sources.library.NetIndex.buildManual(s, pin)
                    ShortNote.show("Indexing $name for search…")
                }, onLongClick = { reindexAsk = listOf(pin) }).padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                    if (idxBusy.contains(name)) CircularProgressIndicator(color = a, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    // Always "Index" (08:11); accent = indexed (or interrupted, kept), grey = not yet.
                    else Text("🔍 Index", color = if (indexed || stopped) a else C.muted, fontSize = 13.sp)
                }
            }
        }
        // Actions: equal buttons in one row.
        var pickFolder by remember { mutableStateOf(false) }
        var askDel by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (s.proto != "upnp") CardBtn("+ Folder", a, a, Modifier.weight(1f)) { pickFolder = true }
            if (s.pins.isNotEmpty()) CardBtn("⟳ Reindex", a, C.line, Modifier.weight(1f)) { reindexAsk = s.pins }
            CardBtn("↻ Rescan", a, C.line, Modifier.weight(1f)) {
                App.instance.store.update { st -> st.copy(sources = st.sources.map { if (it.id == s.id) it.copy(lastScan = System.currentTimeMillis()) else it }) }
                app.prj007.sources.library.NetIndex.rebuild(s)          // its pinned folders' index too
                nav.go(Screen.Browse(s.id, Urls.forSource(s), s.name, highlight = "\u0000rescan"))
            }
            // Delete the location from the app (01:14), after a question; the twin is deleted with its LAN card.
            if (!twin) CardBtn("🗑 Delete", C.bad, C.bad, Modifier.weight(1f)) { askDel = true }
        }
        if (pickFolder) AddFolderDialog(s) { pickFolder = false }
        reindexAsk?.let { pins ->
            AlertDialog(onDismissRequest = { reindexAsk = null }, containerColor = C.panel,
                title = { Text(if (pins.size == 1) "Reindex ${pins[0].trim('/').substringAfterLast('/')}?" else "Reindex \"${s.name}\"?") },
                text = { Text("Every folder of " + (if (pins.size == 1) "it" else "its ${pins.size} folders") + " is read again from the start, and every file's tags anew " +
                    "(nothing taken from what's kept). Search keeps the old index until the new one is complete. It can take a while on a big NAS.") },
                confirmButton = { STextButton({
                    reindexAsk = null
                    val n = app.prj007.sources.library.NetIndex.reindex(s, pins)
                    ShortNote.show(if (n == 0) "Already indexing — it goes on" else "Reindexing ${if (n == 1) pins[0].trim('/').substringAfterLast('/') else "$n folders"}…")
                }) { Text("Reindex") } },
                dismissButton = { STextButton({ reindexAsk = null }) { Text("Cancel") } })
        }
        if (askDel) AlertDialog(onDismissRequest = { askDel = false }, containerColor = C.panel,
            title = { Text("Delete \"${s.name}\"?") },
            text = { Text("The location is removed from the app with its folders, its index for search and its settings" +
                (if (s.vpnHost.isNotBlank()) " (and its linked card under Internet)" else "") +
                ". The files on it aren't touched. Songs from it stay in playlists but can't be played until it's added again.") },
            confirmButton = { STextButton({
                askDel = false
                App.instance.store.update { st -> st.copy(sources = st.sources.filterNot { it.id == s.id }) }
                try { app.prj007.sources.library.NetIndex.forgetSource(s.id) } catch (_: Exception) {}
            }, danger = true) { Text("Delete", color = C.bad) } },
            dismissButton = { STextButton({ askDel = false }) { Text("Cancel") } })
        if (s.proto == "smb" && !twin) { CardSection(""); WriteAccessRow(s) }
        Box(Modifier.height(12.dp))
    }
}

@Composable
fun BrowseScreen(nav: Navigator, b: Screen.Browse) {
    val st by App.instance.store.state.collectAsState()
    val src = st.sources.firstOrNull { it.id == b.sourceId }
    var entries by remember(b.uri) { mutableStateOf(ListCache.get(b.uri)) }
    var error by remember(b.uri) { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(if (b.highlight == "\u0000rescan") 1 else 0) }
    var scanning by remember { mutableStateOf(false) }
    LaunchedEffect(b.uri, reload) {
        if (reload > 0 || entries == null) entries = null
        error = ""
        if (src == null) { error = "Source not found"; return@LaunchedEffect }
        val started = System.currentTimeMillis()
        // From the video player: subtitle files listed too (with the folders, videos and songs).
        val r = if (b.video) Browse.listAll(src, b.uri, "browse").map { l -> l.filter { (it.isDir || app.prj007.sources.isPlayable(it.name) ||
                app.prj007.sources.media.SubtitleFiles.isSub(it.name) || app.prj007.sources.media.SubtitleFiles.isSeasonArchive(it.name)) &&
                !app.prj007.sources.Ignore.entry(it) } }
            else Browse.list(src, b.uri, if (reload > 0) "rescan" else "browse")
        r.onSuccess { l ->
            entries = MusicLibrary.withCachedTags(l).also { ListCache.put(b.uri, it) }
            // "Index again: when a new file appears" (08:19): a file here not in the index → this folder is indexed again.
            app.prj007.sources.library.NetIndex.noticeListing(src, b.uri, l)
            // Videos of this folder that are gone: what was kept for them (settings, position, delays…) is forgotten.
            app.prj007.player.VideoFileCleanup.folderListed(b.uri, l.map { it.uri })
            // Tags are read only on a manual Rescan (no automatic scanning).
            if (reload > 0 && l.any { it.isAudio }) {
                scanning = true
                entries = MusicLibrary.scanTags(src, l, force = true)
                scanning = false
                App.instance.store.update { s -> s.copy(sources = s.sources.map { if (it.id == src.id) it.copy(lastScan = System.currentTimeMillis()) else it }) }
            }
        }.onFailure { e ->
            val why = SmbErrors.explain(e, src.user.isEmpty(), b.uri.substringAfter("://").split('/').getOrElse(1) { "" })
            error = "Could not open: $why"
        }
    }
    Column(Modifier.fillMaxSize()) {
        BackHeader(b.title, nav, if (scanning) "Reading tags…" else b.uri) {
            // From the video player (request 318): ▶ back to the video.
            if (b.video) SymButton({ nav.backToPlayer() }) { Text("▶", color = accent(), fontSize = 22.sp) }
            if (src != null) {
                val path = android.net.Uri.decode(b.uri.substringAfter("://").substringAfter('/', "")).let { "/" + it.trimEnd('/') }
                val pinned = src.pins.contains(path)
                SymButton({
                    App.instance.store.update { s -> s.copy(sources = s.sources.map { if (it.id == src.id) it.copy(pins = if (pinned) it.pins - path else it.pins + path) else it }) }
                    // Pinned folders are indexed (songs searchable from the Songs list / player); unpinned → index dropped.
                    if (pinned) app.prj007.sources.library.NetIndex.remove(src, path) else {
                        app.prj007.sources.library.NetIndex.buildManual(src, path)
                        ShortNote.show("Pinned — indexing its songs for search in the background")
                    }
                }) { SymIcon(Icons.Filled.Star, if (pinned) "Unpin folder" else "Pin folder", tint = if (pinned) accent() else C.muted) }
                // Index this folder now (songs + tags, subfolders) for search; pins it too if it isn't yet.
                val indexing by app.prj007.sources.library.NetIndex.busy.collectAsState()
                SymButton({
                    if (!pinned) App.instance.store.update { s -> s.copy(sources = s.sources.map { if (it.id == src.id) it.copy(pins = it.pins + path) else it }) }
                    app.prj007.sources.library.NetIndex.buildManual(src, path)
                    ShortNote.show("Indexing this folder for search…")
                }) {
                    if (indexing.isNotEmpty()) CircularProgressIndicator(color = accent(), strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    else SymIcon(Icons.Filled.Search, "Index this folder for search", tint = if (app.prj007.sources.library.NetIndex.has(src, path)) accent() else C.muted)
                }
            }
            SymButton({ reload++ }) {
                if (scanning) CircularProgressIndicator(Modifier.size(18.dp), color = accent(), strokeWidth = 2.dp)
                else SymIcon(Icons.Filled.Refresh, "Rescan", tint = C.text)
            }
        }
        // Up one level, as far as the server itself (its shares) or the site's top; and every other place.
        val hostEnd = b.uri.indexOf('/', b.uri.indexOf("://") + 3)
        val parent = if (hostEnd < 0 || b.uri.substring(hostEnd).trim('/').isEmpty()) null else Urls.parent(b.uri)
        val ctxS = LocalContext.current; val scopeS = rememberCoroutineScope()
        // The place and the path (request 318): the server itself (its shares), then every folder down to this one.
        val crumbs = if (hostEnd < 0) emptyList() else {
            val base = b.uri.substring(0, hostEnd)
            val segs = b.uri.substring(hostEnd).trim('/').split('/').filter { it.isNotEmpty() }
            listOf<Pair<String, (() -> Unit)?>>((src?.name ?: Urls.hostOnly(b.uri)) to { nav.replace(Screen.Browse(b.sourceId, "$base/", src?.name ?: Urls.hostOnly(b.uri), "", b.video)) }) +
                segs.mapIndexed { i, sg -> android.net.Uri.decode(sg) to {
                    val u = base + "/" + segs.take(i + 1).joinToString("/") + "/"
                    nav.replace(Screen.Browse(b.sourceId, u, android.net.Uri.decode(sg), "", b.video))
                } }
        }
        PathBar(nav, b.video, "src:" + b.sourceId, crumbs)
        if (b.video) SubZipPickDialog(nav)
        Box(Modifier.weight(1f)) {
            MediaList(nav, entries, error, Urls.nameOf(b.uri), src, b.uri, Origin("folder", b.sourceId, b.uri, b.title),
                if (b.highlight.startsWith("\u0000")) "" else b.highlight,
                onOpenDir = { e -> nav.go(Screen.Browse(b.sourceId, e.uri, e.name, "", b.video)) }, onRefresh = { reload++ },
                kindOverride = if (b.video) "video" else null,
                onSubtitle = if (!b.video) null else ({ e -> useSubtitle(nav, ctxS, scopeS, src, e) }))
        }
        if (!b.video) BottomBar(nav, current = 0)
    }
}

// ---------------- Radio ----------------

@Composable
fun RadioTab(nav: Navigator) {
    val st by App.instance.store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<RadioStation>?>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var addUrl by remember { mutableStateOf("") }
    fun run(name: String = "", tag: String = "", country: String = "") {
        scope.launch {
            results = null; error = ""
            RadioBrowser.search(name, tag, country).onSuccess { results = it }.onFailure { results = emptyList(); error = it.message ?: "Search failed" }
        }
    }
    // Stations play in the audio player (radio mode); the favourites are its station list. The page stays here
    // (2026-12-06): the station playing is marked in the lists, so you can go on through them and pick another.
    fun play(name: String, url: String) {
        App.instance.player.playStation(name, url)
    }
    val pNow by App.instance.player.state.collectAsState()
    fun playingUrl(url: String) = pNow.item?.let { it.isRadio && it.uri == url } == true
    val scroll = rememberKeptScroll("lib:radio")
    // Favourites export / import: a standard M3U playlist (name, link, logo, details), readable by other players too.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val exporter = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val list = App.instance.store.current.stations
        val text = buildString {
            append("#EXTM3U\n")
            list.forEach { s ->
                append("#EXTINF:-1")
                if (s.favicon.isNotBlank()) append(" tvg-logo=\"${s.favicon.replace("\"", "")}\"")
                if (s.meta.isNotBlank()) append(" group-title=\"${s.meta.replace("\"", "")}\"")
                append(",${s.name}\n${s.url}\n")
            }
        }
        val ok = try { ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null } catch (_: Exception) { false }
        ShortNote.show(if (ok) "${list.size} stations exported" else "Could not write the file")
    }
    val importer = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } } catch (_: Exception) { null } ?: ""
        // M3U / M3U8 (#EXTINF names, logos, details) or a plain list of links; stations already there are skipped.
        val found = ArrayList<app.prj007.data.Station>()
        var name = ""; var logo = ""; var meta = ""
        text.lineSequence().map { it.trim().removePrefix("\uFEFF") }.forEach { line ->
            when {
                line.startsWith("#EXTINF", true) -> {
                    name = line.substringAfterLast(',').trim()
                    logo = Regex("""tvg-logo="([^"]*)"""").find(line)?.groupValues?.get(1) ?: ""
                    meta = Regex("""group-title="([^"]*)"""").find(line)?.groupValues?.get(1) ?: ""
                }
                line.isEmpty() || line.startsWith("#") -> {}
                line.contains("://") -> {
                    found += app.prj007.data.Station(name = name.ifEmpty { line.substringAfter("://").substringBefore('/') }, url = line, meta = meta, favicon = logo)
                    name = ""; logo = ""; meta = ""
                }
            }
        }
        var added = 0
        App.instance.store.update { x ->
            val have = x.stations.map { it.url }.toMutableSet()
            val fresh = found.filter { have.add(it.url) }
            added = fresh.size
            x.copy(stations = x.stations + fresh)
        }
        ShortNote.show(when {
            found.isEmpty() -> "No stations found in that file"
            added == 0 -> "All ${found.size} stations were already in your favourites"
            else -> "$added stations added" + if (added < found.size) " (${found.size - added} already there)" else ""
        })
    }
    Column(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("⬆  Export favourites", modifier = Modifier.weight(1f)) {
                if (App.instance.store.current.stations.isEmpty())
                    ShortNote.show("No favourite stations to export yet")
                else exporter.launch("radio-favourites-" + app.prj007.util.Fmt.at("yyyyMMdd", us = true) + ".m3u")
            }
            Pill("⬇  Import favourites", modifier = Modifier.weight(1f)) { importer.launch(arrayOf("*/*")) }
        }
        // ▲ ▼ step through the results (highlighted, scrolled into view).
        val reqs = remember(results) { List(results?.size ?: 0) { androidx.compose.foundation.relocation.BringIntoViewRequester() } }
        var at by remember(results) { mutableStateOf(-1) }
        val sscope = androidx.compose.runtime.rememberCoroutineScope()
        fun step(k: Int) { if (reqs.isEmpty()) return; at = (k + reqs.size) % reqs.size; sscope.launch { reqs[at].bringIntoView() } }
        SmallSearchBar(q, { q = it }, "Search stations by name", reqs.size, at.coerceAtLeast(0), { step(at - 1) }, { step(at + 1) }, onSearch = { run(name = q) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Jazz", "News", "Rock", "Classical", "Pop", "Chill").forEach { g -> Pill(g) { run(tag = g) } }
            Pill("Near me") { run(country = java.util.Locale.getDefault().country) }
        }
        if (st.stations.isNotEmpty()) {
            SectionTitle("Favourite stations")
            var renameS by remember { mutableStateOf<Station?>(null) }
            renameS?.let { s -> StationRenameDialog(s) { renameS = null } }
            CardBox {
                st.stations.forEach { s ->
                    // Long-press: rename the station.
                    StationRow(s.name, s.meta, fav = true, playing = playingUrl(s.url), onFav = {
                        App.instance.store.update { x -> x.copy(stations = x.stations.filterNot { it.id == s.id }) }
                    }, onLong = { renameS = s }) { play(s.name, s.url) }
                    Divider()
                }
            }
        }
        when {
            results == null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent()) }
            error.isNotEmpty() -> Text(error, color = C.bad, fontSize = 14.sp)
            results!!.isNotEmpty() -> {
                SectionTitle("Results")
                CardBox {
                    results!!.forEachIndexed { ri, r ->
                        val fav = st.stations.any { it.url == r.url }
                        Box(Modifier.then(if (ri < reqs.size) Modifier.bringIntoViewRequester(reqs[ri]) else Modifier)
                            .background(if (ri == at) accent().copy(alpha = 0.18f) else Color.Transparent)) {
                        StationRow(r.name, r.meta, fav, playing = playingUrl(r.url), onFav = {
                            App.instance.store.update { x ->
                                if (fav) x.copy(stations = x.stations.filterNot { it.url == r.url })
                                else x.copy(stations = x.stations + Station(name = r.name, url = r.url, meta = r.meta, favicon = r.favicon))
                            }
                        }) { play(r.name, r.url) }
                        }
                        Divider()
                    }
                }
            }
        }
        SectionTitle("Add a station by URL")
        // 2026-11-28 02:11 (request 33): a second field, the name shown for the station; empty = the name found as before.
        var addName by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(addUrl, { addUrl = it }, Modifier.fillMaxWidth(), placeholder = { Text("https://…/stream or .pls / .m3u") }, singleLine = true)
                OutlinedTextField(addName, { addName = it }, Modifier.fillMaxWidth(), placeholder = { Text("Displayed name (optional)") }, singleLine = true)
            }
            SymButton({
                if (addUrl.isNotBlank()) {
                    val u = addUrl.trim()
                    val n = addName.trim().ifEmpty { Urls.nameOf(u) }
                    App.instance.store.update { x -> x.copy(stations = x.stations + Station(name = n, url = u, meta = "added by URL")) }
                    addUrl = ""; addName = ""
                }
            }) { SymIcon(Icons.Filled.Add, "Add station", tint = C.text) }
        }
        Box(Modifier.height(16.dp))
    }
}

@Composable
fun StationRow(name: String, meta: String, fav: Boolean, onFav: () -> Unit, onLong: (() -> Unit)? = null, list: String = if (fav) "radioFav" else "radioFind",
               playing: Boolean = false, onPlay: () -> Unit) {
    val a = accent()
    Row(Modifier.fillMaxWidth().heightIn(min = lrDp(60)).combinedClickable(onClick = onPlay, onLongClick = onLong)
        // The station playing now (2026-12-06): a thin accent bar on its left, its name in the accent colour, "▶ playing" under it.
        .then(if (playing) Modifier.background(a.copy(alpha = 0.10f)).drawBehind { drawRect(a, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) } else Modifier)
        .padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            MarqueeText(name, if (playing) a else C.text, Modifier.fillMaxWidth(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, list = list)
            if (playing) Text("▶ playing", color = a, fontSize = 12.sp, maxLines = 1)
            if (meta.isNotEmpty()) Text(stationMetaShort(meta), color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SymButton(onFav, plain = true) { SymIcon(Icons.Filled.Star, if (fav) "Remove from favourites" else "Add to favourites", tint = if (fav) accent() else C.muted) }
        SymButton(onPlay, plain = true) { SymIcon(Icons.Filled.PlayArrow, "Play $name", tint = accent()) }
    }
}

// ---------------- Streams & IPTV ----------------

@Composable
fun StreamsTab(nav: Navigator) {
    val st by App.instance.store.state.collectAsState()
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var openList by remember { mutableStateOf<Source?>(null) }
    var channels by remember { mutableStateOf<List<Entry>?>(null) }
    var error by remember { mutableStateOf("") }
    val lists = st.sources.filter { it.proto == "m3u" }
    val scroll = rememberKeptScroll("lib:streams")
    Column(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Open a link")
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(link, { link = it }, Modifier.weight(1f), placeholder = { Text("http(s), m3u8, rtsp, sftp, ftp…") }, singleLine = true)
            SButton({
                val u = link.trim()
                if (u.isNotEmpty()) {
                    if (u.substringBefore('?').endsWith(".m3u") || u.substringBefore('?').endsWith(".m3u8") && u.contains("playlist")) {
                        App.instance.store.update { x -> x.copy(sources = x.sources + Source(zone = Zone.INTERNET, proto = "m3u", name = Urls.nameOf(u), host = u)) }
                    } else {
                        App.instance.player.play(PlayItem(u, Urls.nameOf(u), isRadio = false))
                        nav.go(Screen.Player)
                    }
                }
            }, Modifier.padding(start = 8.dp), colors = ButtonDefaults.buttonColors(containerColor = accent())) { Text("Play") }
        }
        Text("A playlist link (.m3u) is saved below as an IPTV list.", color = C.muted, fontSize = 12.sp)
        SectionTitle("IPTV & playlists")
        if (lists.isEmpty()) Text("No playlists yet.", color = C.muted, fontSize = 14.sp)
        lists.forEach { s ->
            CardBox(Modifier.clickable {
                openList = s; channels = null; error = ""
                scope.launch { M3u.load(s.host).onSuccess { channels = it }.onFailure { error = it.message ?: "Could not load"; channels = emptyList() } }
            }) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(s.host, color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("Reload list", color = accent(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    SymButton({ App.instance.store.update { x -> x.copy(sources = x.sources.filterNot { it.id == s.id }) } }, plain = true) { Text("✕", color = C.muted, fontSize = 28.sp) }
                }
            }
        }
        if (openList != null) {
            SectionTitle(openList!!.name)
            if (error.isNotEmpty()) Text(error, color = C.bad)
            when (val ch = channels) {
                null -> CircularProgressIndicator(color = accent())
                else -> CardBox {
                    ch.take(500).forEach { c ->
                        StationRow(c.name, c.meta, fav = false, onFav = {}) {
                            App.instance.player.play(PlayItem(c.uri, c.name))
                            nav.go(Screen.Player)
                        }
                        Divider()
                    }
                }
            }
        }
        Box(Modifier.height(16.dp))
    }
}



/** Last listing of each folder seen (in memory only): a folder you return to shows at once, at the same place. */
object ListCache {
    private val map = object : LinkedHashMap<String, List<Entry>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Entry>>?) = size > 60
    }
    @Synchronized fun get(k: String): List<Entry>? = map[k]
    @Synchronized fun put(k: String, v: List<Entry>) { map[k] = v }
}


/** The phone's folder list as last read: shown at once when coming back (no empty flash, place kept). */
object InternalCache { @Volatile var folders: List<LocalFolder>? = null }


/** Read-only marks of a server's shares, and "Check write access" to test them again (and use them r/w if writable). */
@Composable
private fun WriteAccessRow(s: Source) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Write access", color = C.muted, fontSize = 12.sp)
                Text(if (s.readOnly.isEmpty()) "Read / write" else "Read-only: " + s.readOnly.joinToString(", ") { if (it == "*") "whole server" else it },
                    color = if (s.readOnly.isEmpty()) C.text else C.bad, fontSize = 14.sp)
            }
            Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, C.line, RoundedCornerShape(8.dp)).clickable(enabled = !busy) {
                busy = true; result = ""
                scope.launch { result = app.prj007.sources.net.WriteGuard.check(s).joinToString("\n"); busy = false }
            }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                if (busy) CircularProgressIndicator(color = accent(), strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                else Text("Check", color = accent(), fontSize = 13.sp)
            }
        }
        if (result.isNotEmpty()) Text(result, color = C.text, fontSize = 12.sp)
        if (s.readOnly.isNotEmpty()) Text("ReplayGain values and pictures for these shares are kept in the app.", color = C.muted, fontSize = 11.sp)
    }
}


/**
 * "+ Folder" on a LAN / Internet location (2026-11-21 16:57): its folders, from the top; tap one to go in, ‹ to go
 * up, "Add this folder" to add the folder shown — it becomes one of the location's folders (★, indexed for search).
 */
@Composable
private fun AddFolderDialog(src: app.prj007.data.Source, onDone: () -> Unit) {
    val root = Urls.forSource(src)
    var uri by remember { mutableStateOf(root) }
    var dirs by remember { mutableStateOf<List<app.prj007.sources.Entry>?>(null) }
    var err by remember { mutableStateOf("") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(uri) {
        dirs = null; err = ""
        Browse.list(src, uri).onSuccess { l -> dirs = l.filter { it.isDir }.sortedBy { it.name.lowercase() } }
            .onFailure { e -> dirs = emptyList(); err = "Could not open: " + SmbErrors.explain(e, src.user.isEmpty()) +
                (if (src.user.isEmpty()) " — if it needs a user name, use Save as preset first." else "") }
    }
    val path = android.net.Uri.decode(uri.substringAfter("://").substringAfter('/', "")).let { "/" + it.trimEnd('/') }
    val already = path in src.pins
    AlertDialog(scrollText = false, onDismissRequest = onDone, containerColor = C.panel,
        title = { Text("Add a folder · ${src.name.ifBlank { src.host }}", color = C.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (uri.trimEnd('/') != root.trimEnd('/')) Text("‹", color = accent(), fontSize = 22.sp, modifier = Modifier.btnLook(BtnState.NORMAL).clickable {
                        uri = uri.trimEnd('/').substringBeforeLast('/') + "/"
                    }.padding(end = 10.dp))
                    Text(path, color = C.muted, fontSize = 12.sp, maxLines = 2)
                }
                Column(Modifier.heightIn(max = 340.dp).vScroll()) {
                    when {
                        dirs == null -> CircularProgressIndicator(color = accent(), strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        err.isNotEmpty() -> Text(err, color = C.bad, fontSize = 13.sp)
                        dirs!!.isEmpty() -> Text("No folders inside.", color = C.muted, fontSize = 13.sp)
                        else -> dirs!!.forEach { d ->
                            Text("▤  " + d.name, color = C.text, fontSize = 15.sp, maxLines = 1,
                                modifier = Modifier.fillMaxWidth().clickable { uri = d.uri.trimEnd('/') + "/" }.padding(vertical = 10.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { STextButton({
            if (!already) {
                // A location found on the LAN and not saved yet is saved now, with this folder.
                App.instance.store.update { st -> if (st.sources.any { it.id == src.id }) st.copy(sources = st.sources.map { if (it.id == src.id) it.copy(pins = it.pins + path) else it })
                    else st.copy(sources = st.sources + src.copy(pins = listOf(path))) }
                app.prj007.sources.library.NetIndex.buildManual(App.instance.store.current.sources.firstOrNull { it.id == src.id } ?: src, path)
                ShortNote.show("Added: " + path.trim('/').substringAfterLast('/').ifEmpty { path } + " — indexing for search")
            }
            onDone()
        }, enabled = !already && path != "/") { Text(if (already) "Already added" else "Add this folder", color = accent()) } },
        dismissButton = { STextButton(onDone) { Text("Cancel") } })
}


/** The servers once found on the LAN (2026-11-28 01:13), kept with their address. */
object LanSeen {
    private val prefs get() = App.instance.getSharedPreferences("lan_seen", android.content.Context.MODE_PRIVATE)
    /** Notes the servers found now and returns the ones remembered but not found this time. */
    fun remember(found: List<Entry>): List<Entry> {
        val arr = try { org.json.JSONArray(prefs.getString("list", "[]")) } catch (_: Exception) { org.json.JSONArray() }
        val old = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { o -> Entry(o.optString("name"), o.optString("uri"), false, meta = o.optString("meta")) } }
        val all = (found + old).distinctBy { it.uri }
        prefs.edit().putString("list", org.json.JSONArray().apply { all.forEach { put(org.json.JSONObject().put("name", it.name).put("uri", it.uri).put("meta", it.meta)) } }.toString()).apply()
        return old.filter { o -> found.none { it.uri == o.uri } }
    }
}

/**
 * Access of a Samba share (2026-11-29 13:29): SMB / SFTP / Auto (Samba on the LAN, SFTP over the VPN), the SFTP side
 * (port, login, the SSH folder of the share) and a check that lists the share over SSH.
 */
@Composable
private fun AccessSection(s: Source, onHelp: (String) -> Unit) {
    val a = accent()
    val sa = app.prj007.sources.net.SftpAccess
    var edit by remember { mutableStateOf(false) }
    var check by remember(s.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val vpnOn by app.prj007.sources.net.VpnLink.vpnUp.collectAsState()
    fun save(x: Source) = App.instance.store.update { st -> st.copy(sources = st.sources.map { if (it.id == x.id) x else it }) }
    CardSection("Access")
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(sa.SMB to "SMB", sa.SFTP to "SFTP", sa.AUTO to "Auto").forEach { (k, label) ->
            val sel = s.access == k
            CardBtn(label, if (sel) onAccent(a) else C.text, if (sel) a else C.line, Modifier.weight(1f), fill = if (sel) a else Color.Transparent,
                onLong = { onHelp("Access") }) {
                if (k != sa.SMB && s.sftpRoot.isBlank()) edit = true
                save(s.copy(access = k))
                if (AutoHelp.ok("library", "Access")) onHelp("Access")
            }
        }
    }
    val nowUsed = remember(s, vpnOn) { sa.now(s) }
    Text((if (s.access == sa.AUTO) "Auto: Samba on the LAN, SFTP over the VPN · " else "") + "now: " + nowUsed.uppercase() +
        if (s.access != sa.SMB && s.sftpRoot.isBlank()) " — set the SFTP folder first" else "",
        color = if (s.access != sa.SMB && s.sftpRoot.isBlank()) C.bad else C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp))
    if (s.access != sa.SMB || s.sftpRoot.isNotBlank()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SFTP  port ${s.sftpPort} · user ${sa.user(s).ifBlank { "—" }}", color = C.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("folder ${s.sftpRoot.ifBlank { "not set" }}", color = if (s.sftpRoot.isBlank()) C.bad else C.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            CardBtn("✎", C.text, C.line, onLong = { onHelp("Access") }) { edit = true }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CardBtn("Check SFTP", C.text, C.line) {
                check = "checking…"
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val root = "smb://" + Urls.hostOnly(s.host) + "/" + android.net.Uri.encode(sa.shareOf(s) ?: "")
                    val r = app.prj007.sources.net.Sftp.list(sa.toSftp(s, root), sa.user(s), sa.pass(s))
                    check = r.fold({ "✓ answers · ${it.size} entries" }, { e -> "✗ " + (e.message ?: "no answer") })
                }
            }
            if (check.isNotEmpty()) Text(check, color = if (check.startsWith("✓")) C.ok else if (check.startsWith("✗")) C.bad else C.muted, fontSize = 12.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp).weight(1f))
        }
    }
    if (edit) {
        var port by remember { mutableStateOf(s.sftpPort.toString()) }
        var user by remember { mutableStateOf(s.sftpUser) }
        var pass by remember { mutableStateOf(s.sftpPassword) }
        var root by remember { mutableStateOf(s.sftpRoot.ifBlank { "/mnt/" + (sa.shareOf(s) ?: "") }) }
        AlertDialog(onDismissRequest = { edit = false }, containerColor = C.panel,
            title = { Text("SFTP for ${sa.shareOf(s) ?: s.name}", color = C.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(root, { root = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("SSH folder of the share (e.g. /mnt/Transcend)") })
                    OutlinedTextField(user, { user = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("SSH user (empty = the Samba login)") })
                    OutlinedTextField(pass, { pass = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("SSH password") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    DigitField(port, "Port", 5, Modifier.fillMaxWidth()) { port = it }
                }
            },
            confirmButton = { STextButton({
                save(s.copy(sftpRoot = root.trimEnd('/').let { if (it.startsWith("/")) it else "/$it" }, sftpUser = user, sftpPassword = pass,
                    sftpPort = port.toIntOrNull()?.takeIf { it in 1..65535 } ?: 22))
                edit = false }, enabled = root.isNotBlank()) { Text("Save", color = a) } },
            dismissButton = { STextButton({ edit = false }) { Text("Cancel", color = C.muted) } })
    }
}
