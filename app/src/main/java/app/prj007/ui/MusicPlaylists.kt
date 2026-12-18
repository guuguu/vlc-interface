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

// ---------------- Music player ----------------

/** Music now-playing screen (the video player keeps its own interface). Never shows lyrics. */
@Composable
fun MusicScreen(nav: Navigator, openOutput: () -> Unit) {
    val player = App.instance.player
    // The play position changes several times a second. The page itself only follows it every 15 s (enough for the
    // sleep badge); the progress bar and the time left read the exact position in their own small parts, so the
    // whole page isn't rebuilt on every tick (less work for the phone while music plays).
    val full = player.state.collectAsState()
    val p by remember { derivedStateOf { full.value.copy(time = full.value.time / 15_000 * 15_000) } }
    val st by App.instance.store.state.collectAsState()
    // 2026-12-18 11:55 ("keep songs player on screen and display a short live pop-up on both players"): with nothing
    // loaded the player stays (it used to go back by itself) — showing the queue's item that couldn't be loaded (its NAS
    // off), else an empty "Nothing loaded" place; a short note says so each time it's shown that way.
    val nothing = p.item == null
    val item = p.item ?: p.queue.getOrNull(p.index)?.takeIf { it.isMusic || it.isRadio }
        ?: remember { app.prj007.player.PlayItem("", "Nothing loaded", fileName = "nothing.mp3") }
    NothingLoadedNote(p, video = false)
    if (!nothing) LaunchedEffect(item.uri) { if (!item.isMusic && !item.isRadio) nav.replace(Screen.Player) }
    // Double tap on the Treble slider: Settings → Audio scrolled to the Treble band; Back returns here (21:50).
    LaunchedEffect(TrebleBandNav.want) { if (TrebleBandNav.want) { TrebleBandNav.want = false; SettingsAnchor.go("audio", null, "Treble band"); nav.go(Screen.SettingsGroup("audio")) } }
    var sleepMenu by remember { mutableStateOf(false) }
    var jump by remember { mutableStateOf(false) }
    var playNextPick by remember { mutableStateOf(false) }
    var upMenu by remember { mutableStateOf(-1) }
    val scroll = rememberScrollState()
    val meters = App.instance.player.metersOn
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val landscape = conf.screenWidthDp > conf.screenHeightDp
    // VU meters sideways: narrower in proportion to the shorter screen height.
    // Sideways: song name and artist · album smaller in the same proportion as the picture (190 / 280).
    val tk = if (landscape) 190f / 280f else 1f
    // Sideways the halves are measured so the page fits the screen without scrolling where possible:
    // the picture takes what the left half has left over (never below 110 dp), and "Up next" shows as many songs
    // as fit under the controls (at least one; the full queue is one tap away). Scrolling stays as the fallback.
    var leftHpx by remember { mutableIntStateOf(0) }
    var rightHpx by remember { mutableIntStateOf(0) }
    // Upright: the title block sticks under the header once the cover has scrolled away (portrait only).
    var titleTopPx by remember { mutableIntStateOf(0) }
    var titleHpx by remember { mutableIntStateOf(0) }
    // Floating play / pause: shown when the player's buttons are scrolled out of view.
    var ctlBottom by remember { mutableFloatStateOf(Float.MAX_VALUE) }
    var viewTop by remember { mutableFloatStateOf(0f) }
    // Where the scrolling page and the tone sliders are on screen (for the sine button: scroll to the sliders).
    // Live layout handles (read at the moment of the tap, never an old position).
    val viewBox = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val toneBox = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    var upNextYpx by remember { mutableIntStateOf(-1) }
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val vuK = if (landscape) (conf.screenHeightDp.toFloat() / conf.screenWidthDp).coerceIn(0.35f, 1f) else 1f
    androidx.compose.runtime.CompositionLocalProvider(LocalInPlayer provides true) {
    // Upright: the clock (or the album picture) at the top of the page scrolls away normally with it; once it's fully
    // out of view it's taken away (the page doesn't move) and stays away while you act — any scroll or touch restarts
    // Look → "Clock hidden for" / "Cover hidden for" — and never comes back while a menu, pop-up or settings window is open.
    val setsP = App.instance.store.state.collectAsState().value.settings
    val clockTop = app.prj007.alarm.Alarms.state.collectAsState().value.showClock
    val topSec = if (clockTop) setsP.clockHideSec else setsP.coverHideSec
    // Look switches "Hide the clock / album picture while scrolling": off = the clock stays pinned above the page,
    // the picture simply scrolls with the page; neither is ever taken away.
    // (The album picture only when it's the first row of the page.)
    val topAuto = if (clockTop) setsP.clockAutoHide else setsP.coverAutoHide && playerRowOrder(setsP, item.isRadio).firstOrNull() == "picture"
    var lastAct by remember { mutableLongStateOf(0L) }
    var topHidden by remember { mutableStateOf(false) }
    var topHpx by remember { mutableIntStateOf(0) }
    var ignoreScrollUntil by remember { mutableLongStateOf(0L) }
    // Look → "Player rows spacing": the gap between the player's rows (and around the title block's bottom).
    val gapPx = with(androidx.compose.ui.platform.LocalDensity.current) { SECTION_GAP.toPx() }.toInt()
    val winFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(clockTop, landscape, topAuto) { topHidden = false }
    LaunchedEffect(scroll, landscape, topAuto) {
        androidx.compose.runtime.snapshotFlow { scroll.value }.collect { v ->
            if (landscape || !topAuto || System.currentTimeMillis() < ignoreScrollUntil) return@collect
            if (topHidden) {
                // Only your own scrolling counts (2026-11-28 01:20: on the radio player the clock never came back — the page
                // moved by itself as the station's lines changed every second, and each move restarted the wait).
                if (scroll.isScrollInProgress) lastAct = System.currentTimeMillis()
                return@collect
            }
            if (topHpx > 0 && v > topHpx + gapPx) {
                // Fully scrolled out: take it away and move the page by the same amount, so nothing on screen moves.
                ignoreScrollUntil = Long.MAX_VALUE
                topHidden = true
                scroll.scrollTo(v - topHpx)            // it stays in the page with no height (its gap stays too)
                ignoreScrollUntil = System.currentTimeMillis() + 300
                lastAct = System.currentTimeMillis()
            }
        }
    }
    LaunchedEffect(lastAct, winFocused, topSec, topHidden) {
        if (!topHidden || !winFocused) return@LaunchedEffect   // a window is open: stays away; counts again once it's closed
        kotlinx.coroutines.delay((lastAct + topSec * 1000L - System.currentTimeMillis()).coerceAtLeast(0L))
        // Back into view: put back at the top of the page and the whole page glides back up to show it.
        ignoreScrollUntil = Long.MAX_VALUE
        topHidden = false
        kotlinx.coroutines.yield()
        try { scroll.animateScrollTo(0) } finally { ignoreScrollUntil = System.currentTimeMillis() + 300 }
    }
    LaunchedEffect(winFocused) { if (winFocused && topHidden) lastAct = System.currentTimeMillis() }
    // Landscape: a vertical swipe along the left edge sets the phone's volume (274).
    var volText by remember { mutableStateOf<String?>(null) }
    // The swipe strip reaches the album picture's left edge (00:21 "until the edge of the album cover area"); 48 dp at least.
    var coverLeftPx by remember { mutableStateOf(0f) }
    var leftX by remember { mutableStateOf(0f) }
    var volShown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(volText) { if (volText != null) volShown = volText else { kotlinx.coroutines.delay(800); volShown = null } }
    Box(Modifier.fillMaxSize().background(PLAYER_BG).pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (topHidden && e.type == androidx.compose.ui.input.pointer.PointerEventType.Press) lastAct = System.currentTimeMillis()
            }
        }
    }) {   // players: 90 % black
    Column(Modifier.fillMaxSize().padding(end = if (meters) (21 * vuK).dp else 0.dp)) {
        // No page title: the song name is already shown in the middle of the player.
        // Header spread evenly over the bar, nothing touching: upright on two rows (symbols, then the player switches
        // and the output), sideways on one row.
        val headSyms: @Composable () -> Unit = {
            SymButton(onClick = { nav.back() }) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
            HomeButton(nav)
            // Audio player → Audio settings; radio player → Radio settings.
            SymButton({ nav.go(Screen.SettingsGroup(if (item.isRadio) "radio" else "audio")) }) { SymIcon(Icons.Filled.Settings, "Settings", tint = C.text) }
            // Jump to a song: search the queue and the Library; plays it (added after the current song if new).
            SymButton({ jump = true }) { SymIcon(Icons.Filled.Search, "Jump to song", tint = C.text) }
            ShazamButton(); BackgroundWorkButton(); ScreenOnSign(C.text); ExitButton()
        }
        Scaled {
            // Every header row fits the width (15:56): shrunk evenly when its items don't fit, never past the edge.
            if (landscape) FitRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp)) {
                headSyms(); Row(verticalAlignment = Alignment.CenterVertically) { PlayerSwitchButtons(nav, if (item.isRadio) "radio" else "songs") }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { SpatialButton(nav); OutputPill(openOutput) }
            } else Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FitRow(Modifier.fillMaxWidth()) { headSyms() }
                // The other two players as tiles across the width (each resumes what it last played), the output on the right
                // in a wider place (2026-11-29 15:20, mock-up approved).
                TileRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                    val cur = if (item.isRadio) "radio" else "songs"
                    listOf("songs" to "Songs", "radio" to "Radio", "video" to "Video").filter { it.first != cur }.forEach { (k, l) ->
                        Tile(l, Modifier.weight(1f)) { PlayerSwitch.go(nav, k) }
                    }
                    // The spatializer's button left of the output (349).
                    Row(Modifier.weight(1.6f), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                        SpatialButton(nav); OutputPill(openOutput) }
                }
            }
        }
        SaveSongBar()
        if (jump) JumpDialog(nav = nav) { jump = false }
        if (playNextPick) JumpDialog(playNext = true, nav = nav) { playNextPick = false }
        // Upright: one scrolling page. Sideways: the same page split in two under the track / ReplayGain line —
        // picture and titles on the left, controls and the rest on the right, each scrolling on its own.
        // Clock shown: pinned at the top (upright, the page scrolls under it) or alone on the left half (sideways).
        val clockShown = app.prj007.alarm.Alarms.state.collectAsState().value.showClock
        val pinnedClock: @Composable (Modifier) -> Unit = { mod ->
            val asp = app.prj007.alarm.Alarms.state.collectAsState().value.aspect
            androidx.compose.foundation.layout.BoxWithConstraints(mod, contentAlignment = Alignment.Center) {
                ClockWithGear(nav) { ClockFace(asp, Modifier.size(minOf(maxWidth, maxHeight)).onGloballyPositioned { if (landscape) coverLeftPx = it.boundsInRoot().left }.combinedClickable(onClick = {}, onDoubleClick = { nav.go(Screen.ClockFull) }, onLongClick = { nav.go(Screen.ClockAspect) })) }
            }
        }
        // The page's rows, in the order chosen in Look → "Order of the player rows" (songs and radio apart).
        val rowsOf: @Composable ColumnScope.(List<String>) -> Unit = { ids ->
            var coverNote by remember(item.uri) { mutableStateOf("") }
            // Long-press the picture: look for it online again (also when it wasn't found before).
            var coverRetry by remember(item.uri) { mutableIntStateOf(0) }
            var coverRefresh by remember(item.uri) { mutableIntStateOf(0) }
            // Long-press: all fitting album pictures online; several → choose one from the list.
            var coverPick by remember(item.uri) { mutableStateOf(false) }
            val coverItem = item.copy(artist = p.metaArtist.ifEmpty { item.artist }, album = p.metaAlbum.ifEmpty { item.album })
            val coverSize = if (!landscape) 280 else if (leftHpx <= 0) 190 else (with(dens) { leftHpx.toDp().value }.toInt() - 128).coerceIn(110, 240)
            // Radio: the announced song's album picture (temporary radio pictures), else the station's logo.
            // Clock button pressed: the clock and the alarms in the picture's place, whatever the player does.
            val alarmData = app.prj007.alarm.Alarms.state.collectAsState().value
            val clockOn = alarmData.showClock
            // Settings → Visualisation: always the visualisation in the picture's place (songs / radio / both).
            val visAlways = VisCover.on || setsP.visInsteadCover.let { it == "both" || (it == "radio" && item.isRadio) || (it == "songs" && !item.isRadio) }
            val pic: @Composable (Int) -> Unit = { sz ->
                if (clockOn) Box(Modifier.padding(top = 8.dp)) { ClockWithGear(nav) { ClockFace(alarmData.aspect, Modifier.size(sz.dp).combinedClickable(onClick = {}, onDoubleClick = { nav.go(Screen.ClockFull) }, onLongClick = { nav.go(Screen.ClockAspect) })) } } else
                if (visAlways) Box(Modifier.padding(top = 8.dp).size(sz.dp).background(Color.Black)) {
                    VisArea(Modifier.fillMaxSize().combinedClickable(onClick = {}, onDoubleClick = { nav.go(Screen.Visualisation) }, onLongClick = { nav.go(Screen.SettingsGroup("vis")) }))
                } else
                // No picture found (song or station): the visualisation with its current settings fills that place;
                // a long press on it opens the Visualisation settings.
                if (item.isRadio) Cover(p.artworkUrl.ifEmpty { item.artwork }, sz, Modifier.padding(top = 8.dp).combinedClickable(onClick = {}, onDoubleClick = { nav.go(Screen.Visualisation) }, onLongClick = {}), noCover = { NoCoverVis(nav) }) else
                // The picture goes as soon as the song ends (the next song brings its own).
                Cover(if (p.songOver) "" else item.artwork, sz, Modifier.padding(top = 8.dp).combinedClickable(onClick = {}, onDoubleClick = { nav.go(Screen.Visualisation) }, onLongClick = { coverNote = ""; coverPick = true }), retry = coverRetry,
                    item = if (p.songOver || nothing) null else coverItem, download = !p.songOver && !nothing, refresh = coverRefresh,
                    onNote = { coverNote = it }, onFound = { player.useDownloadedArtwork(item, "mem:" + item.uri) },
                    noCover = if (p.songOver) null else ({ NoCoverVis(nav) }))
            }
            val rowPicture: @Composable () -> Unit = {
            // Sideways: the picture / clock takes the height left by the rest of the left half (no scrolling).
            // Upright: the clock takes the whole width; the album picture keeps its size.
            if (clockOn) Unit   // the clock is pinned outside the scrolling page
            else if (landscape) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // Its left edge: the end of the volume swipe strip along the left side (274).
                val side = (minOf(maxWidth, maxHeight).value.toInt() - 8).coerceAtLeast(48)
                Box(Modifier.onGloballyPositioned { coverLeftPx = it.boundsInRoot().left }) { pic(side) }
            } else Box(Modifier.keepWhenHidden(topHidden).onSizeChanged { topHpx = it.height }) { pic(coverSize) }
            // Alarm system off (Settings): the clock stays, its alarms are hidden.
            if (clockOn && alarmData.global.systemOn) AlarmMiniList(nav, compact = false)
            if (coverPick) CoverPicker(coverItem,
                onNone = { coverPick = false; coverNote = "Looking for the picture online…"; coverRetry++ },
                onDone = { note, changed ->
                    coverPick = false
                    if (note.isNotEmpty()) coverNote = note
                    if (changed) { coverRefresh++; player.useDownloadedArtwork(item, "mem:" + item.uri + "#v" + System.currentTimeMillis()) }
                }, artPath = p.artworkUrl.ifEmpty { item.artwork },
                onBan = { clear ->
                    coverPick = false
                    coverNote = if (clear) "Allowing the pictures again…" else "Looking for another picture…"
                    player.replacePicture(coverItem, clear) { note -> coverNote = note; coverRefresh++ }
                })
            if (coverNote.isNotEmpty() && !clockOn) Text(coverNote, color = C.muted, fontSize = 11.sp, textAlign = TextAlign.Center)
            }
            val rowTitle: @Composable () -> Unit = {
            // Upright: stays at the top (under the header) once scrolled up to it; the rest scrolls underneath.
            val stickMod = if (landscape) Modifier else Modifier.fillMaxWidth()
                .onGloballyPositioned { titleTopPx = it.positionInParent().y.toInt(); titleHpx = it.size.height }
                .zIndex(2f).graphicsLayer { translationY = (scroll.value - titleTopPx).coerceAtLeast(0).toFloat() }
                .background(PLAYER_BG).padding(bottom = SECTION_GAP / 2)
            Box(stickMod, contentAlignment = Alignment.TopCenter) {
            if (item.isRadio) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                RadioHeader(item, p, tk)
                // Upright: "Live · listening …" stays with the station in the frozen block.
                if (!landscape) RadioListening()
            } else
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Tap the song name: its folder in Libraries.
                // Long-press: the song's menu (ReplayGain scan, YouTube / Spotify links, file path).
                var songMenu by remember { mutableStateOf(false) }
                Box {
                    // One line; a title too long glides continuously one way (Look → Player titles autoscroll).
                    MarqueeText(item.title, C.text, Modifier.fillMaxWidth().combinedClickable(onClick = { if (nothing) openOrigin(nav) else openItemFolder(nav, item) },
                        onLongClick = { if (!nothing) songMenu = true }),
                        fontSize = (22 * tk).sp, fontWeight = FontWeight.Bold, center = true, list = "player")
                    SongTitleMenu(item.copy(album = p.metaAlbum.ifEmpty { item.album }), p.metaArtist.ifEmpty { item.artist }, p.length, songMenu) { songMenu = false }
                }
                // Long-press the album: ReplayGain scan of the whole album (its songs in the current folder / queue).
                var rgAlbum by remember { mutableStateOf(false) }
                val albumName = p.metaAlbum.ifEmpty { item.album }
                FitText(listOfNotNull(p.metaArtist.ifEmpty { null }, p.metaAlbum.ifEmpty { null }).joinToString(" · "), color = C.muted, fontSize = (15 * tk).sp, textAlign = TextAlign.Center, minSize = 12.sp,
                    modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { if (albumName.isNotBlank()) rgAlbum = true }))
                // Why a song didn't play (shown here too, not only on the video player); the queue goes on by itself.
                if (p.error.isNotEmpty()) Text(p.error, color = C.bad, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                UseNasButton()
                MobileDataLine()
                if (rgAlbum) {
                    val songs = p.queue.filter { it.isMusic && it.album.equals(albumName, true) && (it.folderKey == item.folderKey || item.folderKey.isEmpty()) }
                        .ifEmpty { p.queue.filter { it.isMusic && it.album.equals(albumName, true) } }.ifEmpty { listOf(item) }
                    RgScanDialog(nav, { songs }, RgModeSingle, "ReplayGain: $albumName") { rgAlbum = false }
                }
                // A Plex song (2026-12-10, request 243): where it comes from and how it's read.
                if (item.uri.startsWith("plex://")) {
                    val px = app.prj007.sources.plex.Plex.state.collectAsState().value
                    Text(listOf("Plex · " + (px.server?.name ?: "server") + (if (px.via.isNotEmpty()) " (${px.via})" else ""),
                        "original file · " + item.ext.uppercase()).joinToString(" · "), color = accent(), fontSize = 12.sp, maxLines = 1)
                }
                val badges = listOfNotNull(if (item.trackNo > 0) "Track ${item.trackNo}" else null, p.rgInfo.ifEmpty { null },
                    if (p.sleepUntil > 0) "Sleep ${((p.sleepUntil - System.currentTimeMillis()) / 60000).coerceAtLeast(0)} min"
                    else if (p.sleepSongs == 1) "Sleep after this song" else if (p.sleepSongs > 1) "Sleep after ${p.sleepSongs} songs" else null)
                // Tap the badges (or the title area) for the song's tags and ReplayGain values.
                var showInfo by remember { mutableStateOf(false) }
                FitText(if (badges.isNotEmpty()) badges.joinToString(" · ") + "  ℹ️" else "Tags & ReplayGain ℹ️", color = accent(), fontSize = 12.sp, maxLines = 1, minSize = 10.sp,
                    modifier = Modifier.clickable { showInfo = true }.padding(4.dp))
                if (showInfo) TagInfoDialog(item) { showInfo = false }
            }
            }
            }
            val radio = item.isRadio
            // Skip buttons say where they skip in: the playlist or the folder playback started from.
            val within = if (radio) "station" else when (p.origin.kind) { "playlist" -> "playlist"; "folder", "local" -> "folder"; else -> "queue" }
            var sleepAsk by remember { mutableStateOf("") }
            var sleepNote by remember { mutableStateOf("") }
            val sleepScope = rememberCoroutineScope()
            val rowPosition: @Composable () -> Unit = {
            // Radio: no position to move to — only how long this station has been on.
            if (radio) { if (landscape) RadioListening() } else SeekBlock(item)
            }
            val rowButtons: @Composable () -> Unit = {
            // Sideways radio: how long the station has been on, above its buttons.
            if (radio && landscape) RadioListening()
            // Never overlapping: shrinks the controls if they don't fit the width (large Button size, narrow phone).
            // Clock button on the left in its own column, an equal empty column on the right: the player buttons stay
            // centred, and they get only the width in between (shrunk if needed), so nothing overlaps on any screen.
            Row(Modifier.fillMaxWidth().onGloballyPositioned { ctlBottom = it.boundsInRoot().bottom }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) { ClockToggleButton(30); VisButton(nav, 30) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AutoFitRow(spacing = 12.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(maxOf(62 * btnScale(), 46f).dp)) {
                    CtlBtn("⏮", 52, enabled = radio || p.queue.size > 1) { NextBtn.tapPrev() }
                    Text(if (radio) "Prev\nstation" else "Prev in\n$within", color = C.muted, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
                if (!radio) Box(Modifier.padding(top = 4.dp)) { CtlBtn("−${st.settings.doubleTapSeekSec}", 44) { player.seekBy(-st.settings.doubleTapSeekSec * 1000L) } }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size((76 * btnScale()).dp).liteShadow(CircleShape).btnLook(BtnState.MAIN, CircleShape).clip(CircleShape).guardClick("play") { player.togglePause() }, contentAlignment = Alignment.Center) {
                    Text(if (p.isPlaying) "❚❚" else "▶", color = Color(0xFF1A0E05), fontSize = (26 * btnScale()).sp, fontWeight = FontWeight.Bold)
                }
                }
                if (!radio) Box(Modifier.padding(top = 4.dp)) { CtlBtn("+${st.settings.doubleTapSeekSec}", 44) { player.seekBy(st.settings.doubleTapSeekSec * 1000L) } }
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(maxOf(62 * btnScale(), 46f).dp)) {
                    val noNext = !radio && p.queue.size <= 1
                    CtlBtn("⏭", 52, enabled = !noNext) { NextBtn.tap() }
                    Text(if (radio) "Next\nstation" else "Next in\n$within", color = C.muted, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
                // Under the player buttons, centred under play (2026-11-28 10:08: Identify removed — Sleep alone, centred),
                // in its own row outside the buttons' auto-fitting row (never shrinks them), a fixed width.
                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        val on = p.sleepUntil > 0 || p.sleepSongs > 0
                        val ac = accent()
                        val left = if (p.sleepUntil > 0) "${((p.sleepUntil - System.currentTimeMillis()) / 60000).coerceAtLeast(0)} min"
                            else if (p.sleepSongs > 0) "${p.sleepSongs} song" + (if (p.sleepSongs == 1) "" else "s") else ""
                        // Set: solid accent (02:53, a strong sign it's acting); the time left stays in its fixed width.
                        Box(Modifier.width(92.dp).noTaller().btnLook(if (on) BtnState.MAIN else BtnState.NORMAL, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp))
                            .guardClick("sleep") { sleepMenu = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                            Text(if (left.isEmpty()) "Sleep" else "Sleep · $left", color = if (on) Color(0xFF101010) else C.text, fontSize = 11.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SDropdownMenu(sleepMenu, { sleepMenu = false }) {
                            // Radio: time only (a station has no songs to count).
                            if (!radio) {
                            SMenuItem({ Text("After 1 song (this one)") }, { player.setSleepSongs(1); sleepMenu = false })
                            SMenuItem({ Text("After this album") }, { sleepMenu = false; sleepScope.launch { val n = player.sleepAfterAlbum(); if (n <= 1) sleepNote = "No more songs of this album after this one: stops after this song" } })
                            SMenuItem({ Text("After … songs") }, { sleepMenu = false; sleepAsk = "songs" })
                            }
                            SMenuItem({ Text("30 minutes") }, { player.setSleep(30); sleepMenu = false })
                            SMenuItem({ Text("Custom minutes…") }, { sleepMenu = false; sleepAsk = "minutes" })
                            if (p.sleepUntil > 0 || p.sleepSongs > 0) SMenuItem({ Text("Off") }, { player.setSleep(0); sleepMenu = false })
                        }
                    }
                }
            }
            }
            // Right of the player buttons (mirroring the clock / visualisation buttons): the sine button, and under it the
            // reset-sound button (Sleep is under the play button since the 2026-11-28 mock-up). The sine button: scrolls the page to the tone sliders (centred in the free space; as far as
            // the page goes when they're near its end). Shown only when the tone sliders are on.
            Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (st.settings.toneSliders && "tone" in playerRowOrder(setsP, radio)) Box(Modifier.size(30.dp).liteShadow(CircleShape).btnLook(BtnState.NORMAL, CircleShape).clip(CircleShape)
                    .guardClick("sine") {
                        val vc = viewBox[0]?.takeIf { it.isAttached }; val tc = toneBox[0]?.takeIf { it.isAttached }
                        if (vc == null || tc == null) ShortNote.show("The tone sliders aren't on this page (Look → player rows)")
                        else {
                            // Positions measured now, inside the page's visible area.
                            val tTop = vc.localPositionOf(tc, androidx.compose.ui.geometry.Offset.Zero).y
                            val tMid = tTop + tc.size.height / 2f
                            // Free space: the visible area below the frozen title block (upright).
                            val top = if (landscape) 0f else titleHpx.toFloat()
                            val delta = tMid - (top + vc.size.height) / 2f
                            val target = (scroll.value + delta).toInt().coerceIn(0, scroll.maxValue)
                            if (kotlin.math.abs(target - scroll.value) < 4) ShortNote.show("Tone sliders are in view")
                            // The cover / clock hiding must not take part in this scroll (it used to stop it half-way
                            // and later scroll the page back up).
                            else sleepScope.launch {
                                ignoreScrollUntil = Long.MAX_VALUE
                                try { scroll.animateScrollTo(target) } finally { ignoreScrollUntil = System.currentTimeMillis() + 300 }
                            }
                        }
                    }, contentAlignment = Alignment.Center) {
                    val wave = accent()
                    androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
                        val path = androidx.compose.ui.graphics.Path()
                        val w = size.width; val h = size.height
                        for (i in 0..40) {
                            val x = w * i / 40f
                            val y = h / 2f - kotlin.math.sin(i / 40f * 2f * Math.PI.toFloat()) * h * 0.32f
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, wave, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    }
                }
                // Acting: solid red for a moment after the reset (02:53).
                var resetFlash by remember { mutableStateOf(false) }
                if (resetFlash) LaunchedEffect(Unit) { kotlinx.coroutines.delay(1200); resetFlash = false }
                // Reset sound (2026-11-28 mock-up v3): the sine button crossed by a red line. A slightly long press puts
                // Loudness, Treble and Preamp back to 0 and removes the item's own sound profile; a tap only says so.
                if (st.settings.toneSliders && "tone" in playerRowOrder(setsP, radio)) Box(Modifier.size(30.dp).liteShadow(CircleShape).btnLook(if (resetFlash) BtnState.DANGER else BtnState.NORMAL, CircleShape).clip(CircleShape)
                    .then(if (resetFlash) Modifier.background(Color(0xFFD64541)) else Modifier).combinedClickable(
                        onClick = { ShortNote.hint("Hold to reset Loudness, Treble and Preamp to 0 (and forget this " + (if (radio) "station" else "song") + "'s sound profile)") },
                        onLongClick = { player.resetTone(); resetFlash = true; ShortNote.show("Sound reset: Loudness, Treble and Preamp at 0") }),
                    contentAlignment = Alignment.Center) {
                    val wave = accent()
                    androidx.compose.foundation.Canvas(Modifier.size(20.dp)) {
                        val path = androidx.compose.ui.graphics.Path()
                        val w = size.width; val h = size.height
                        for (i in 0..40) {
                            val x = w * i / 40f
                            val y = h / 2f - kotlin.math.sin(i / 40f * 2f * Math.PI.toFloat()) * h * 0.32f
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        drawPath(path, wave, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        drawLine(if (resetFlash) Color.White else Color(0xFFE24B4A), androidx.compose.ui.geometry.Offset(w * 0.05f, h * 0.95f), androidx.compose.ui.geometry.Offset(w * 0.95f, h * 0.05f),
                            strokeWidth = 2.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
            }
            }
            }
            val rowTone: @Composable () -> Unit = {
            // Loudness, treble and preamp, right under the player buttons (unless switched off in Settings).
            if (st.settings.toneSliders) Box(Modifier.fillMaxWidth().onGloballyPositioned { toneBox[0] = it }) { ToneSliders() }
            }
            val rowFrom: @Composable () -> Unit = {
            // Prominent shortcut: where the music is playing from (playlist or Library folder).
            val fromLabel = when {
                radio && p.origin.kind == "radio" -> "Favourites: ${p.queue.size} station" + if (p.queue.size == 1) "" else "s"
                else -> when (p.origin.kind) {
                "playlist" -> "Playlist: " + (st.playlists.firstOrNull { it.id == p.origin.playlistId }?.name ?: "")
                "folder", "local" -> "Folder: " + p.origin.title
                else -> "Open song folder"
            } }
            // Tap: open where it plays from, or load another saved playlist instead.
            var originPick by remember { mutableStateOf(false) }
            Pill("☰  $fromLabel", filled = true, modifier = Modifier.fillMaxWidth()) { originPick = true }
            if (originPick) OriginPickDialog(fromLabel, onOpen = { originPick = false; openOrigin(nav) }, onDismiss = { originPick = false })
            }
            val rowEq: @Composable () -> Unit = { EqPlayerButton(nav) }
            val rowNotif: @Composable () -> Unit = { NotifButton() }
            val rowPlayNext: @Composable () -> Unit = {
            // Search all songs; the one picked plays next (inserted after the current song), window closes by itself.
            if (!radio) Pill("♪  Play next…", modifier = Modifier.fillMaxWidth()) { playNextPick = true }
            }
            val rowExtra: @Composable () -> Unit = {
            // Sleep: number input (up to 3 digits) for "After … songs" and "Custom minutes…".
            if (sleepAsk.isNotEmpty()) {
                var num by remember(sleepAsk) { mutableStateOf("") }
                AlertDialog(onDismissRequest = { sleepAsk = "" }, containerColor = C.panel,
                    title = { Text(if (sleepAsk == "songs") "Sleep after how many songs?" else "Sleep after how many minutes?", color = C.text) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DigitField(num, if (sleepAsk == "songs") "Songs (1–999)" else "Minutes (1–999)", 3, Modifier.fillMaxWidth(), openAtStart = true) { num = it }
                            if (sleepAsk == "songs") Text("The playing song counts as 1. If the queue or playlist has fewer songs left, it goes on from its beginning.", color = C.muted, fontSize = 12.sp)
                        }
                    },
                    confirmButton = {
                        STextButton({
                            val n = num.toIntOrNull() ?: 0
                            if (n > 0) { if (sleepAsk == "songs") player.setSleepSongs(n) else player.setSleep(n) }
                            sleepAsk = ""
                        }, enabled = (num.toIntOrNull() ?: 0) > 0) { Text("Set", color = accent()) }
                    },
                    dismissButton = { STextButton({ sleepAsk = "" }) { Text("Cancel") } },
                )
            }
            if (sleepNote.isNotEmpty()) { Text(sleepNote, color = C.muted, fontSize = 12.sp); LaunchedEffect(sleepNote) { kotlinx.coroutines.delay(shortPopupMs()); sleepNote = "" } }
            // RG button state and its question live outside the auto-fitting row (that row is laid out more than once).
            var rgAsk by remember { mutableStateOf<app.prj007.sources.replaygain.Rg?>(null) }
            val rgScope = rememberCoroutineScope()
            rgAsk?.let { rg ->
                AlertDialog(onDismissRequest = { rgAsk = null }, containerColor = C.panel,
                    title = { Text("Which ReplayGain?", color = C.text) },
                    text = {
                        Text("This song has both values. Album gain keeps the album's own loud and quiet songs as they are; " +
                            "track gain makes every song equally loud. Your choice is kept for all songs of \"${item.album.ifEmpty { "this album" }}\" until you change it.",
                            color = C.muted, fontSize = 13.sp)
                    },
                    confirmButton = {
                        STextButton({ player.setAlbumRgChoice(item, "album"); rgAsk = null; player.toggleReplayGain() }) {
                            Text("Album  %+.1f dB".format(java.util.Locale.US, rg.albumGain), color = accent()) }
                    },
                    dismissButton = {
                        STextButton({ player.setAlbumRgChoice(item, "track"); rgAsk = null; player.toggleReplayGain() }) {
                            Text("Track  %+.1f dB".format(java.util.Locale.US, rg.trackGain), color = accent()) }
                    },
                )
            }
            // Touch guard only here (2026-11-28 08:27): the player's own Random / Repeat / RGain pills — not every pill
            // of the player's pop-ups (the picture search's buttons needed a hold and seemed not to work).
            androidx.compose.runtime.CompositionLocalProvider(LocalGuard provides true) {
            if (!radio) TileRow(Modifier.fillMaxWidth()) {
                // 2026-11-28 01:16: an active Random / Repeat / RGain is in the app's main (accent) colour.
                // 2026-11-29 15:20: three equal tiles across the width, thin frames (mock-up approved).
                Tile(if (st.settings.shuffle) "Random" else "Sequential", Modifier.weight(1f), selected = st.settings.shuffle, guard = "mode-shuffle", alt = listOf("Random", "Sequential")) { player.setShuffle(!st.settings.shuffle) }
                // Three states in turn (2026-11-30 17:14): All (the whole queue, round) → One (this item again) → Off (stops
                // after the last item) → All. Saved as "all" / "one" / "stop" (older "off" = All).
                val repNow = when (st.settings.repeat) { "one" -> "One"; "stop" -> "Off"; else -> "All" }
                Tile("Repeat: $repNow", Modifier.weight(1f), selected = repNow != "Off", guard = "mode-repeat",
                    alt = listOf("Repeat: All", "Repeat: One", "Repeat: Off")) {
                    val next = when (repNow) { "All" -> "one"; "One" -> "stop"; else -> "all" }
                    App.instance.store.update { it.copy(settings = it.settings.copy(repeat = next)) }
                }
                // ReplayGain on / off, applied at once (the song continues from where it is).
                // Mixed list (songs from several albums): track gain, never asked. One album / folder: asked
                // (when the song has both values) or album gain.
                val mixed = remember(p.queue) { player.listIsMixed(p) }
                // Radio: no ReplayGain (stations use the Preamp slider instead) — no RGain button.
                // Three states in turn (2026-11-30 15:33): Track → Album → Off; Album without an album value → a note, then Off.
                val rgNow = when (st.settings.rgMode) { "off" -> "Off"; "album" -> "Album"; else -> "Track" }
                Tile("RGain: $rgNow", Modifier.weight(1f), selected = st.settings.rgMode != "off", guard = "mode-rg",
                    alt = listOf("RGain: Track", "RGain: Album", "RGain: Off")) {
                    rgScope.launch {
                        val goingAlbum = rgNow == "Track"
                        val rg = if (goingAlbum && !item.isRadio) try { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { player.rgOf(item) } } catch (_: Exception) { null } else null
                        player.cycleReplayGain { goingAlbum && rg?.albumGain == null && rg?.trackGain != null }
                    }
                }
            }
            }
            }
            val rowUpNext: @Composable () -> Unit = {
            // Radio: favourite stations and the station search instead of "Up next".
            if (radio) RadioPanel(nav)
            // The queue as it is (19:13): the item playing first, lit in the accent colour, then the ones after it —
            // round past the end to the first ones (the queue circles), as many as Look → "Up next" count.
            val next = if (radio) emptyList() else queueWindow(p.queue, p.index, st.settings.upNextCount)
            if (next.size > 1) Column(Modifier.fillMaxWidth().onGloballyPositioned { upNextYpx = it.positionInParent().y.toInt() }) {
                SectionTitle("Up next")
                // Save and the queue's length as two tiles (2026-11-29 15:20, mock-up approved).
                TileRow(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    SaveQueueButton(Modifier.weight(1f), tile = true); QueueTimeLeft(item, Modifier.weight(1f), tile = true) { nav.go(Screen.Queue) }
                }
                val upDrag = remember { QueueDrag() }
                next.forEachIndexed { i, (qi, n) -> androidx.compose.runtime.key(n.uri) {
                    val now = qi == p.index
                    Row(Modifier.then(upDrag.row(n.uri)).fillMaxWidth().playingBand(now).combinedClickable(onClick = { if (!now) player.jumpTo(qi) }, onLongClick = { upMenu = i })
                        .padding(horizontal = 4.dp, vertical = if (landscape) lrDp(5) else lrDp(8)), verticalAlignment = Alignment.CenterVertically) {
                        // Order number in the queue: fixed, outside the gliding text (which is clipped a little after it).
                        Text("${qi + 1}.", color = if (now) accent() else C.muted, maxLines = 1, softWrap = false, modifier = Modifier.width(30.dp))
                        Box(Modifier.width(6.dp))
                        // Artist - Album - Year - Song from the file's tags, gliding continuously in one direction
                        // (speed from the Songs list autoscroll setting).
                        val ctxN = LocalContext.current
                        var line by remember(n.uri) { mutableStateOf(listOf(n.artist, n.album, n.title).filter { it.isNotBlank() }.joinToString(" - ")) }
                        LaunchedEffect(n.uri) { app.prj007.sources.replaygain.MediaInfo.upNextLine(ctxN.applicationContext, n)?.let { line = it } }
                        MarqueeText(line, if (now) accent() else C.text, Modifier.weight(1f).padding(end = 4.dp), fontSize = 15.sp, lineHeight = lrLine(15f))
                        // ≡ on the right, before the length, away from the screen edge (21:04): hold it a moment, then drag.
                        Text("≡", color = C.muted, fontSize = 18.sp, modifier = Modifier.then(upDrag.handle(n.uri,
                            { player.state.value.queue.indexOfFirst { it.uri == n.uri } }, { player.state.value.queue.size }) { a, d ->
                                player.moveInQueue(a, d) }).padding(horizontal = 10.dp, vertical = lrDp(4)))
                        if (n.durationMs > 0) Text(fmtTime(n.durationMs), color = if (now) accent() else C.muted, fontSize = 13.sp)
                        Box { if (upMenu == i) FileMenu(nav, n, true, { upMenu = -1 }, FileMenuExtras(
                            onMoveUp = if (qi > 0) ({ player.moveInQueue(qi, -1) }) else null,
                            onMoveDown = if (qi < p.queue.size - 1) ({ player.moveInQueue(qi, 1) }) else null,
                            inQueue = true, allItems = { player.state.value.queue }, removeLabel = "Remove from queue", onRemove = if (now) null else ({ player.removeFromQueue(qi) }))) }
                    }
                } }
            }
            }
            // Sections never touch (2026-11-30 20:12 / 20:14), whatever their order: the page puts the same small gap
            // (SECTION_GAP) between every two things it shows, and a section that shows nothing adds nothing. (20:42: the
            // sections are no longer wrapped — the wrapping broke the title staying on top and the clock / picture hiding
            // while scrolling.)
            for (id in ids) when (id) {
                "picture" -> rowPicture()
                "title" -> rowTitle()
                "position" -> rowPosition()
                "buttons" -> rowButtons()
                "tone" -> rowTone()
                "from" -> rowFrom()
                "eq" -> rowEq()
                "notif" -> rowNotif()
                "playnext" -> rowPlayNext()
                "extra" -> rowExtra()
                "upnext" -> rowUpNext()
            }
            if (ids.any { it !in PLAYER_LEFT_ROWS }) Box(Modifier.height(if (landscape) 0.dp else 16.dp))
        }
        val rowOrder = playerRowOrder(setsP, item.isRadio)
        val partA: @Composable ColumnScope.() -> Unit = { rowsOf(rowOrder.filter { it in PLAYER_LEFT_ROWS }) }
        val partB: @Composable ColumnScope.() -> Unit = { rowsOf(rowOrder.filter { it !in PLAYER_LEFT_ROWS }) }
        val allRows: @Composable ColumnScope.() -> Unit = { rowsOf(rowOrder) }
        if (landscape) Row(Modifier.weight(1f).fillMaxWidth()) {
            if (clockShown) {
                // Clock alone on the left, as big as possible; titles, alarms and buttons on the right.
                Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { leftX = it.boundsInRoot().left }) {
                    pinnedClock(Modifier.fillMaxSize().padding(8.dp))
                    if (st.settings.volumeSwipe) VolumeStrip(Modifier.align(Alignment.CenterStart), coverLeftPx - leftX) { volText = it }
                }
                Column(Modifier.weight(1f).fillMaxHeight().onSizeChanged { rightHpx = it.height }.onGloballyPositioned { viewTop = it.boundsInRoot().top; viewBox[0] = it }
                    .verticalScroll(scroll).padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SECTION_GAP)) { allRows() }
            } else {
                // Left half: everything fits without scrolling — the picture shrinks to the room left.
                Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { leftX = it.boundsInRoot().left }) {
                    Column(Modifier.fillMaxSize().onSizeChanged { leftHpx = it.height }.padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SECTION_GAP)) { partA() }
                    // Between the screen's edge and the picture / visualisation: a vertical swipe sets the volume (274).
                    if (st.settings.volumeSwipe) VolumeStrip(Modifier.align(Alignment.CenterStart), coverLeftPx - leftX) { volText = it }
                }
                Column(Modifier.weight(1f).fillMaxHeight().onSizeChanged { rightHpx = it.height }.onGloballyPositioned { viewTop = it.boundsInRoot().top; viewBox[0] = it }
                    .verticalScroll(scroll).padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(SECTION_GAP)) { partB() }
            }
        } else {
            // Upright, clock pinned (Look switch off): it stays above the page; only the page scrolls.
            if (clockShown && !setsP.clockAutoHide) pinnedClock(Modifier.fillMaxWidth().heightIn(max = (conf.screenHeightDp * 0.46f).dp).padding(horizontal = 16.dp, vertical = 4.dp))
            // Otherwise the clock is the top of the page and scrolls away with it (taken away once out of view).
            Column(Modifier.weight(1f).onGloballyPositioned { viewTop = it.boundsInRoot().top; viewBox[0] = it }.verticalScroll(scroll).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SECTION_GAP)) {
                if (clockShown && setsP.clockAutoHide) Box(Modifier.fillMaxWidth().keepWhenHidden(topHidden).onSizeChanged { topHpx = it.height }) {
                    pinnedClock(Modifier.fillMaxWidth().heightIn(max = (conf.screenHeightDp * 0.46f).dp).padding(vertical = 4.dp))
                }
                allRows()
            }
        }
    }
    // Stereo level meters: right edge, full height of the player.
    if (meters) StereoVu(Modifier.align(Alignment.CenterEnd).padding(end = (4 * vuK).dp).fillMaxHeight().width((15 * vuK).dp))
    // Floating play / pause: only while the player's buttons are scrolled out of view (under the title block / off the top).
    val ctlHidden = scroll.value > 0 && ctlBottom < viewTop + (if (landscape) 0 else titleHpx) + 2f
    // Look → "Floating play / pause button": always (default), only when the buttons scroll away, or off.
    val fMode = setsP.floatBtnMode
    if (fMode == "always" || (fMode == "scroll" && ctlHidden)) FloatingPlayButton(p.isPlaying) { player.togglePause() }
    volShown?.let { t ->
        Box(Modifier.align(Alignment.Center).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(t, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    }
    }
}

/**
 * Two vertical meters (left, right): 6 dp wide, 3 dp apart. Fast rise, slow fall;
 * each has a square peak marker that holds ~1 s, then falls slowly.
 */
/** Progress bar + elapsed / remaining time: follows the exact play position on its own. */
@Composable
private fun SeekBlock(item: PlayItem) {
    val player = App.instance.player
    val p by player.state.collectAsState()
    Column(Modifier.fillMaxWidth()) {
        var drag by remember { mutableStateOf<Float?>(null) }
        val len = if (item.endMs > 0) item.endMs - item.startMs else p.length
        val base = if (item.startMs > 0) item.startMs else 0
        val pos = (p.time - base).coerceAtLeast(0)
        // Touch / slide: a bubble over the thumb shows the time it points at, following the finger; the song keeps
        // playing and only jumps there when the finger is lifted.
        // A tap or a slide jumps there; a long press without sliding opens the "Jump to m:ss" window instead.
        var moved by remember { mutableStateOf(false) }
        var held by remember { mutableStateOf(false) }
        var tapped by remember { mutableStateOf(false) }
        var askTime by remember { mutableStateOf(false) }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                moved = false; held = false; tapped = false
                val t0 = down.uptimeMillis
                while (true) {
                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                    if (c.uptimeMillis - t0 > 450) held = true
                    if (!c.pressed) { tapped = !moved && c.uptimeMillis - t0 < 300; break }
                }
            }
        }) {
            val bw = maxWidth
            // Slim: thin track and small knob (like the settings sliders); still dragged anywhere on its row.
            val sCols = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent(), inactiveTrackColor = C.line)
            Slider(drag ?: if (len > 0) (pos.toFloat() / len).coerceIn(0f, 1f) else 0f, { drag = it },
                modifier = Modifier.height(26.dp),
                onValueChangeFinished = {
                    // 09:02: a tap or a slide goes to that place; only a long press without sliding opens "Jump to".
                    if (held && !moved) { if (len > 0) askTime = true } else drag?.let { player.seekFraction(it) }
                    drag = null
                }, enabled = len > 0 || p.item != null,
                colors = sCols,
                thumb = { KnobThumb(Color.White) },
                track = { st -> SliderDefaults.Track(sliderState = st, modifier = Modifier.height(4.dp), colors = sCols, enabled = len > 0 || p.item != null,
                    drawStopIndicator = null, thumbTrackGapSize = 0.dp, trackInsideCornerSize = 0.dp) })
            // The bubble shows once the finger slides or stays down (not for a short tap).
            drag?.takeIf { moved }?.let { f ->
                val target = (f * len).toLong()
                val bubbleW = 190.dp
                val thumbX = 10.dp + (bw - 20.dp) * f
                androidx.compose.ui.window.Popup(alignment = Alignment.TopStart,
                    offset = with(androidx.compose.ui.platform.LocalDensity.current) {
                        androidx.compose.ui.unit.IntOffset((thumbX - bubbleW / 2).coerceIn(0.dp, (bw - bubbleW).coerceAtLeast(0.dp)).roundToPx(), (-96).dp.roundToPx())
                    }) {
                    Column(Modifier.width(bubbleW).clip(RoundedCornerShape(14.dp)).background(C.popup).border(2.dp, accent(), RoundedCornerShape(14.dp))
                        .padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        // Always the time from the start of the song; big, well above the finger.
                        Text(fmtTime(target), color = C.text, fontSize = 40.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Row(Modifier.offset(y = (-3).dp)) { Text(fmtTime(pos), color = C.muted, fontSize = 12.sp, lineHeight = 13.sp); Grow(); Text("-" + fmtTime((len - pos).coerceAtLeast(0)), color = C.muted, fontSize = 12.sp, lineHeight = 13.sp) }
        if (askTime) JumpToTimeDialog(len, onDismiss = { askTime = false }) { ms -> askTime = false; player.seekFraction(ms.toFloat() / len) }
    }
}

/**
 * "Jump to" within the song: two small boxes, minutes and seconds. Digits only, no leading 0 on the minutes;
 * a space / . / , / - / : or the keyboard's Next moves to the seconds box. The 2nd seconds digit jumps at once;
 * a time outside the song just closes the window (no error shown).
 */
private object LastJump { var min = ""; var sec = "" }

@Composable
private fun JumpToTimeDialog(len: Long, onDismiss: () -> Unit, onJump0: (Long) -> Unit) {
    // Opens with the last time jumped to (▶ jumps there again); typing anything clears it first.
    var min by remember { mutableStateOf(LastJump.min) }
    var sec by remember { mutableStateOf(LastJump.sec) }
    var fresh by remember { mutableStateOf(LastJump.min.isNotEmpty() || LastJump.sec.isNotEmpty()) }
    fun go() {
        val m = min.toIntOrNull() ?: 0; val sc = sec.toIntOrNull() ?: 0
        val target = (m * 60L + sc) * 1000
        if ((min.isEmpty() && sec.isEmpty()) || sc > 59 || target > len) { onDismiss(); return }
        LastJump.min = min; LastJump.sec = sec
        onJump0(target)
    }
    /** First keystroke on a prefilled window: the old time goes, only the new character stays. */
    fun typed(old: String, t: String): String {
        if (!fresh) return t
        fresh = false; min = ""; sec = ""
        return if (t.length > old.length) t.last().toString() else ""
    }
    // Typed with the app's own digit pad (17:27): min (up to 3 digits) : sec (2); Android's keyboard stays hidden.
    var atSec by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = C.panel,
        title = { Text("Jump to", color = C.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    @Composable
                    fun cell(v: String, ph: String, on: Boolean, pick: () -> Unit) =
                        Box(Modifier.width(76.dp).clip(RoundedCornerShape(8.dp)).background(if (on) accent() else Color.Transparent).border(if (on) 2.dp else 1.dp, if (on) accent() else C.line, RoundedCornerShape(8.dp))
                            .pressFlash(RoundedCornerShape(8.dp)).clickable(onClick = pick).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            if (v.isEmpty()) Text(ph, color = if (on) onAccent(accent()) else C.muted, fontSize = 20.sp) else Text(v, color = if (on) onAccent(accent()) else C.text, fontSize = 26.sp)
                        }
                    cell(min, "min", !atSec) { atSec = false }
                    Text(":", color = C.text, fontSize = 26.sp)
                    cell(sec, "sec", atSec) { atSec = true }
                    // Jump to the time shown (e.g. the same place again).
                    val acc = accent()
                    val goMod = Modifier.padding(start = 6.dp).size(44.dp).hairEdge(BtnLook.edge, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)).clickable { go() }
                    androidx.compose.foundation.Canvas(goMod) {
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(size.width * 0.23f, size.height * 0.14f)
                            lineTo(size.width * 0.86f, size.height * 0.5f)
                            lineTo(size.width * 0.23f, size.height * 0.86f)
                            close()
                        }
                        drawPath(path, acc)
                    }
                }
                DigitPad({ k ->
                    when (k) {
                        "⌫" -> { fresh = false; if (atSec) sec = sec.dropLast(1) else min = min.dropLast(1) }
                        "→" -> atSec = !atSec
                        else -> if (!atSec) {
                            val t = typed(min, min + k)
                            min = t.filter { it.isDigit() }.trimStart('0').take(3)
                            if (min.length == 3) atSec = true
                        } else {
                            val t = typed(sec, sec + k)
                            sec = t.filter { it.isDigit() }.take(2)
                            if (sec.length == 2) go()
                        }
                    }
                }, lastKey = "→", modifier = Modifier.padding(top = 4.dp))
                Text("0:00 – ${fmtTime(len)}", color = C.muted, fontSize = 12.sp)
            }
        },
        confirmButton = { STextButton(onDismiss) { Text("Cancel") } },
    )
}

/**
 * The rows the Up next boxes show (2026-11-22 19:13): the item playing, then the next [count] items, round past the
 * end of the queue to its start (the queue circles); each with its place in the queue. Never the same item twice.
 */
internal fun queueWindow(q: List<PlayItem>, index: Int, count: Int, round: Boolean = true): List<Pair<Int, PlayItem>> {
    if (index !in q.indices) return emptyList()
    val n = minOf(count, if (round) q.size - 1 else q.size - 1 - index).coerceAtLeast(0)
    return (0..n).map { k -> ((index + k) % q.size).let { it to q[it] } }
}

/** The playing item's row in the queue lists: lit in the accent colour (the player's and the buttons' main colour). */
@Composable
internal fun Modifier.playingBand(on: Boolean): Modifier = if (!on) this else
    this.clip(RoundedCornerShape(8.dp)).background(accent().copy(alpha = 0.22f)).border(1.dp, accent(), RoundedCornerShape(8.dp))

/**
 * "Queue › 3h 12m 05s": the length of the whole queue, every item (2026-11-29 15:17: always the whole queue's length,
 * song and video players). Lengths not known yet are looked up in the background ([QueueLength]); meanwhile "≥" is
 * shown before the sum of those known.
 */
@Composable
internal fun QueueTimeLeft(item: PlayItem, modifier: Modifier = Modifier, tile: Boolean = false, onClick: () -> Unit) {
    val full = App.instance.player.state.collectAsState()
    val queue by remember { derivedStateOf { full.value.queue } }
    val bump by app.prj007.player.QueueLength.changed.collectAsState()
    val (sum, missing) = remember(queue, bump) {
        var t = 0L; var miss = 0
        for (q in queue) { val l = app.prj007.player.QueueLength.of(q); if (l < 0) miss++ else t += l }
        t to miss
    }
    val tl = sum / 1000
    // e.g. 1h 23m 45s · 23m 05s · 45s
    val leftTxt = when {
        tl >= 3600 -> "%dh %02dm %02ds".format(tl / 3600, tl / 60 % 60, tl % 60)
        tl >= 60 -> "%dm %02ds".format(tl / 60, tl % 60)
        else -> "${tl}s"
    }
    if (tile) Tile("Queue · " + (if (missing > 0) "≥ " else "") + leftTxt, modifier, color = accent(), alt = listOf("Queue · ≥ 88h 88m 88s"), onClick = onClick)
    else Text("Queue ›  " + (if (missing > 0) "≥ " else "") + leftTxt, color = accent(), fontSize = 13.sp, modifier = Modifier.btnLook(BtnState.NORMAL).clickable(onClick = onClick).padding(8.dp))
}

@Composable
fun StereoVu(modifier: Modifier) {
    var lvL by remember { mutableFloatStateOf(0f) }
    var lvR by remember { mutableFloatStateOf(0f) }
    var pkL by remember { mutableFloatStateOf(0f) }
    var pkR by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val buf = FloatArray(2)
        var last = 0L; var holdL = 0L; var holdR = 0L
        fun meter(p: Float): Float = if (p <= 0.00001f) 0f else ((20f * log10(p) + 48f) / 48f).coerceIn(0f, 1f) // −48…0 dBFS
        while (true) { UiAlive.await();
            // Paused / silent and the bars have fallen: check 4 times a second instead of every screen frame.
            if (!App.instance.player.state.value.isPlaying && lvL == 0f && lvR == 0f && pkL == 0f && pkR == 0f) { kotlinx.coroutines.delay(250); last = 0L; continue }
            withFrameNanos { t ->
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(0.1f); last = t
            App.instance.player.meterPeaks(buf)
            val nl = meter(buf[0]); val nr = meter(buf[1])
            lvL = if (nl > lvL) nl else maxOf(nl, lvL - dt * 1.2f)
            lvR = if (nr > lvR) nr else maxOf(nr, lvR - dt * 1.2f)
            if (lvL >= pkL) { pkL = lvL; holdL = t } else if (t - holdL > 1_000_000_000L) pkL = maxOf(lvL, pkL - dt * 0.35f)
            if (lvR >= pkR) { pkR = lvR; holdR = t } else if (t - holdR > 1_000_000_000L) pkR = maxOf(lvR, pkR - dt * 0.35f)
            }
        }
    }
    Canvas(modifier) {
        // Bars and gap follow the meter's width (15 dp upright; narrower sideways), so they shrink in proportion.
        val w = size.width * 6f / 15f; val gap = size.width * 3f / 15f; val h = size.height
        // Own fixed colours (not changed by the low-battery red).
        val zones = listOf(0f to 0.7f to Color(0xFF4CC26A), 0.7f to 0.9f to Color(0xFFE8B23A), 0.9f to 1f to Color(0xFFE5534B))
        listOf(lvL to pkL, lvR to pkR).forEachIndexed { i, (lv, pk) ->
            val x = size.width - (2 - i) * w - (1 - i) * gap
            drawRect(Color(0xFF1A1D23), Offset(x, 0f), Size(w, h))
            zones.forEach { (range, col) ->
                val top = minOf(lv, range.second)
                if (top > range.first) drawRect(col, Offset(x, h * (1f - top)), Size(w, h * (top - range.first)))
            }
            if (pk > 0.01f) drawRect(if (pk >= 0.9f) Color(0xFFE5534B) else Color.White, Offset(x, (h * (1f - pk)).coerceAtMost(h - w)), Size(w, w))
        }
    }
}

@Composable
internal fun CtlBtn(t: String, size: Int, enabled: Boolean = true, onClick: () -> Unit) {
    val k = btnScale()
    // The app's button look (2026-11-30 20:10); inactive (dashed, faded) when there's nothing to go to.
    Box(Modifier.size((size * k).dp).liteShadow(CircleShape).btnLook(if (enabled) BtnState.NORMAL else BtnState.INACTIVE, CircleShape).clip(CircleShape).guardClick("ctl:$t", onClick = onClick), contentAlignment = Alignment.Center) {
        Text(t, color = if (enabled) C.text else BtnLook.offText, fontSize = (16 * k).sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------- Queue ----------------

@Composable
fun QueueScreen(nav: Navigator) {
    val player = App.instance.player
    val p by player.state.collectAsState()
    var saveName by remember { mutableStateOf<String?>(null) }
    var qMenu by remember { mutableStateOf(-1) }
    Column(Modifier.fillMaxSize()) {
        BackHeader("Queue", nav, "${p.queue.size} items") {
            if (p.queue.isNotEmpty()) STextButton({ saveName = "" }) { Text("Save as playlist", color = accent()) }
            if (p.item?.let { !it.isMusic && !it.isRadio } == true) ClearQueueButton(big = true)     // videos only (16:17)
        }
        val st by App.instance.store.state.collectAsState()
        // Videos and stations are always in order (19:20 / 19:21): the Random / Sequential switch only while songs play.
        if (p.item?.isMusic != false) OrderSwitch(st.settings.shuffle, Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) { player.setShuffle(it) }
        val state = rememberLazyListState(initialFirstVisibleItemIndex = (p.index - 2).coerceAtLeast(0))
        val qDrag = remember { QueueDrag() }
        // The playing item stays in view (2026-11-22 19:17): when the queue moves on (or goes round to the start) and the
        // playing row isn't on screen, the list glides to it (two rows above it shown). A row being dragged isn't disturbed.
        LaunchedEffect(p.index, p.queue.size) {
            val off = if (p.queue.size > 20) 1 else 0          // the sticky "Jump to" box is the list's first entry
            val row = p.index + off
            val vis = state.layoutInfo.visibleItemsInfo
            val inView = vis.any { it.index == row && it.offset >= 0 && it.offset + it.size <= state.layoutInfo.viewportEndOffset }
            if (p.index >= 0 && !inView && !state.isScrollInProgress) state.animateScrollToItem((row - 2).coerceAtLeast(0))
        }
        LazyColumn(Modifier.weight(1f).scrollbar(state).padding(horizontal = 16.dp), state = state) {
            if (p.queue.size > 20) stickyHeader { JumpToBox(state, p.queue.map { listOf(it.title, it.artist).joinToString(" ") }, offset = 1) }
            itemsIndexed(p.queue, key = { _, q -> q.uri }) { i, q ->
                Row(Modifier.then(qDrag.row(q.uri)).fillMaxWidth().heightIn(min = lrDp(52)).clip(RoundedCornerShape(8.dp)).background(C.bg)
                    .playingBand(i == p.index)
                    .combinedClickable(onClick = { player.jumpTo(i) }, onLongClick = { qMenu = i }).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = if (i == p.index) accent() else C.muted, modifier = Modifier.width(36.dp), fontSize = 13.sp)
                    Column(Modifier.weight(1f)) {
                        MarqueeText(q.title, if (i == p.index) accent() else C.text, Modifier.fillMaxWidth(), fontSize = 16.sp, list = "upnext", lineHeight = lrLine(16f),
                            fontWeight = if (i == p.index) FontWeight.SemiBold else null)
                        if (q.artist.isNotEmpty()) Text(q.artist, color = C.muted, fontSize = 12.sp, maxLines = 1, lineHeight = lrLine(12f))
                    }
                    // ≡ on the right, before the length, away from the screen edge (21:04): hold it a moment, then drag,
                    // one place per half row.
                    Text("≡", color = C.muted, fontSize = 20.sp, modifier = Modifier.then(qDrag.handle(q.uri,
                        { player.state.value.queue.indexOfFirst { it.uri == q.uri } }, { player.state.value.queue.size }) { a, d -> player.moveInQueue(a, d) })
                        .padding(horizontal = 10.dp, vertical = lrDp(10)))
                    if (q.durationMs > 0) Text(fmtTime(q.durationMs), color = C.muted, fontSize = 13.sp)
                    if (i != p.index) SymButton({ player.removeFromQueue(i) }, size = lrBtn(), plain = true) { Text("✕", color = C.muted, fontSize = 28.sp) }
                    androidx.compose.foundation.layout.Box {
                        FileMenu(nav, q, qMenu == i, { qMenu = -1 }, FileMenuExtras(
                            onMoveUp = if (i > 0) ({ player.moveInQueue(i, -1) }) else null,
                            onMoveDown = if (i < p.queue.size - 1) ({ player.moveInQueue(i, 1) }) else null,
                            inQueue = true, allItems = { player.state.value.queue }, removeLabel = "Remove from queue",
                            onRemove = if (i != p.index) ({ player.removeFromQueue(i) }) else null))
                    }
                }
            }
        }
        BottomBar(nav, current = 1)
    }
    saveName?.let { name ->
        AlertDialog(onDismissRequest = { saveName = null }, title = { Text("Save queue as playlist") },
            text = { OutlinedTextField(name, { saveName = it }, singleLine = true, placeholder = { Text("Playlist name") }) },
            confirmButton = { STextButton({
                val items = p.queue.map { MusicLibrary.toPlEntry(it) }
                App.instance.store.update { s -> s.copy(playlists = s.playlists + Playlist(name = name.ifBlank { "Queue" }, items = items)) }
                saveName = null
            }) { Text("Save") } },
            dismissButton = { STextButton({ saveName = null }) { Text("Cancel") } })
    }
}
