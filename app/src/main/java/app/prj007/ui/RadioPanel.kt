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

/**
 * Radio header: RADIO STATION, the station (your name for it, and the name it announces when different), its link,
 * then the announced song shown like a song's tags (title big, artist under it), the station's details and,
 * on mobile data, the data this station has used so far.
 */
@Composable
internal fun RadioHeader(item: PlayItem, p: PlayerState, tk: Float) {
    val st by App.instance.store.state.collectAsState()
    val fav = st.stations.firstOrNull { it.url == item.uri }
    val name = fav?.name ?: item.title
    val (artist, title) = app.prj007.player.splitNowPlaying(p.nowPlaying)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // Station rows (label, name, address, details): the station's menu. Song rows (title, artist): the song's menu.
        var stMenu by remember { mutableStateOf(false) }
        var songMenu by remember { mutableStateOf(false) }
        val station = Modifier.combinedClickable(onClick = { stMenu = true }, onLongClick = { stMenu = true })
        val song = Modifier.combinedClickable(onClick = { songMenu = true }, onLongClick = { songMenu = true })
        Text("RADIO STATION", color = accent(), fontSize = 12.sp, lineHeight = 14.sp, letterSpacing = 1.sp, modifier = station)
        Box {
            MarqueeText(name + if (p.stationName.isNotBlank() && !p.stationName.equals(name, true)) " · ${p.stationName}" else "",
                C.text, Modifier.fillMaxWidth().then(station), fontSize = (16 * tk).sp, lineHeight = (19 * tk).sp, fontWeight = FontWeight.SemiBold,
                center = true, list = "player")
            StationMenu(item, stMenu, "station") { stMenu = false }
        }
        Text(item.uri.substringAfter("://").take(60), color = C.muted, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = station)
        Box {
            MarqueeText(title.ifEmpty { "Live" }, C.text, Modifier.fillMaxWidth().padding(top = 6.dp).then(song), fontSize = (22 * tk).sp,
                lineHeight = (25 * tk).sp, fontWeight = FontWeight.Bold, center = true, list = "player")
            StationMenu(item, songMenu, "song") { songMenu = false }
        }
        if (artist.isNotEmpty()) FitText(artist, color = C.muted, fontSize = (15 * tk).sp, minSize = 12.sp, lineHeight = (18 * tk).sp, textAlign = TextAlign.Center, modifier = song)
        val details = listOfNotNull(stationMetaShort(fav?.meta ?: LastStationMeta.of(item.uri)).ifEmpty { null }, p.rgInfo.ifEmpty { null },
            if (p.sleepUntil > 0) "Sleep ${((p.sleepUntil - System.currentTimeMillis()) / 60000).coerceAtLeast(0)} min" else null)
        if (details.isNotEmpty()) FitText(details.joinToString(" · "), color = accent(), fontSize = 12.sp, minSize = 10.sp, lineHeight = 14.sp, textAlign = TextAlign.Center, modifier = station.padding(horizontal = 4.dp, vertical = 3.dp))
        if (p.error.isNotEmpty()) Text(p.error, color = C.bad, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
        // No VPN-NAS button on the radio player: radio doesn't use the NAS.
        // Mobile data only: what this station has used so far, live — the same line as on the songs and video players.
        MobileDataLine(modifier = Modifier.fillMaxWidth(), extra = if (fav?.meta?.contains("flac", true) == true) " · FLAC uses a lot of data" else "")
    }
}

/** Radio: how long this station has been playing (no progress bar, nothing to seek). */
@Composable
internal fun RadioListening() {
    val p by App.instance.player.state.collectAsState()
    // Counted by the app from when this station started (the stream's own clock can count from the station's
    // start, days ago — Ogg streams do); paused time is not counted.
    var shown by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { UiAlive.await(); shown = RadioClock.listened(App.instance.player.state.value); kotlinx.coroutines.delay(1000) } }
    Text("Live · listening ${fmtTime(shown)}", color = C.muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
}

/** How long the current station has been listened to (playing time only), per station start. */
object RadioClock {
    private var uri = ""; private var acc = 0L; private var since = 0L
    @Synchronized fun listened(s: app.prj007.player.PlayerState): Long {
        val now = System.currentTimeMillis()
        val u = s.item?.takeIf { it.isRadio }?.uri ?: ""
        if (u != uri) { uri = u; acc = 0; since = 0 }
        val playing = s.isPlaying && u.isNotEmpty()
        if (playing && since == 0L) since = now
        if (!playing && since != 0L) { acc += now - since; since = 0 }
        return acc + if (since != 0L) now - since else 0
    }
}

/** Rename a favourite station (the name shown everywhere in the app). */
@Composable
fun StationRenameDialog(station: app.prj007.data.Station, onDone: () -> Unit) {
    var name by remember { mutableStateOf(station.name) }
    AlertDialog(onDismissRequest = onDone, containerColor = C.panel,
        title = { Text("Rename station", color = C.text) },
        text = { androidx.compose.material3.OutlinedTextField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = {
            STextButton({
                val n = name.trim()
                if (n.isNotEmpty()) App.instance.store.update { x -> x.copy(stations = x.stations.map { if (it.id == station.id) it.copy(name = n) else it }) }
                onDone()
            }) { Text("Save", color = accent()) }
        },
        dismissButton = { STextButton(onDone) { Text("Cancel") } },
    )
}

/** Radio, lower part of the player: all favourite stations (scrollable) and the station search with filters. */
@Composable
internal fun RadioPanel(nav: Navigator) {
    val st by App.instance.store.state.collectAsState()
    val player = App.instance.player
    val cur = player.state.collectAsState().value.item?.uri
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf<String?>(null) }
    var rename by remember { mutableStateOf<app.prj007.data.Station?>(null) }
    rename?.let { s -> StationRenameDialog(s) { rename = null } }
    var details by remember { mutableStateOf<app.prj007.data.Station?>(null) }
    details?.let { s -> StationDetailsDialog(s) { details = null } }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle("Favourite stations")
        if (st.stations.isEmpty()) Text("No favourites yet: find stations below and tap ☆.", color = C.muted, fontSize = 13.sp)
        else {
            // Compact one-line rows, no frame: name, then bitrate and codec; tap plays, ⋮ or long-press for the menu.
            val ls = androidx.compose.foundation.lazy.rememberLazyListState()
            // The playing station stays in view (19:18, songs and radio): at opening and whenever the station changes (⏭ / ⏮
            // going round the favourites), the list glides to it when its row isn't on screen — unless it's being scrolled.
            LaunchedEffect(cur, st.stations.size) {
                val i = st.stations.indexOfFirst { it.url == cur }
                if (i < 0) return@LaunchedEffect
                val inView = ls.layoutInfo.visibleItemsInfo.any { it.index == i && it.offset >= 0 && it.offset + it.size <= ls.layoutInfo.viewportEndOffset }
                if (!inView && !ls.isScrollInProgress) ls.animateScrollToItem((i - 2).coerceAtLeast(0))
            }
            // Reorder the favourites (2026-11-28 01:17): hold ≡ a moment, then drag up / down, like the queue.
            val favDrag = remember { QueueDrag() }
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp).scrollbar(ls), state = ls) {
                items(st.stations.size, key = { st.stations[it].id }) { i ->
                    val s = st.stations[i]
                    val on = s.url == cur
                    // Same tight rows as the search results (2026-11-21 02:58): flag (or globe) in front, no extra gap.
                    // The playing station lit like the queue's playing item (accent band and edge).
                    Row(Modifier.then(favDrag.row(s.id)).fillMaxWidth().playingBand(on)
                        .combinedClickable(onClick = { player.playStation(s.name, s.url) }, onLongClick = { menu = s.id })
                        .padding(start = 6.dp, top = lrDp(4), bottom = lrDp(4)), verticalAlignment = Alignment.CenterVertically) {
                        val rs = remember(s.url, s.meta) { app.prj007.sources.net.RadioStation("", s.name, s.url, "", 0, stationCountry(s.meta), "", s.favicon) }
                        StationFlag(rs)
                        MarqueeText((if (on) "▶ " else "") + s.name, if (on) accent() else C.text, Modifier.weight(1f), fontSize = 15.sp,
                            lineHeight = 17.sp, list = "radioFav")
                        Text("  " + stationQuality(s.meta), color = C.muted, fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, softWrap = false)
                        Text("≡", color = C.muted, fontSize = 18.sp, modifier = Modifier.then(favDrag.handle(s.id,
                            { App.instance.store.current.stations.indexOfFirst { it.id == s.id } }, { App.instance.store.current.stations.size }) { a0, d ->
                                App.instance.store.update { x ->
                                    val l = x.stations.toMutableList(); val to = (a0 + d).coerceIn(0, l.size - 1)
                                    if (a0 in l.indices && to != a0) { val it0 = l.removeAt(a0); l.add(to, it0) }
                                    x.copy(stations = l)
                                } }).padding(horizontal = 8.dp, vertical = lrDp(4)))
                        Box {
                            Text("⋮", color = C.text, fontSize = 20.sp, lineHeight = 20.sp, modifier = Modifier.clickable { menu = s.id }.padding(horizontal = 10.dp))
                            SDropdownMenu(menu == s.id, { menu = null }) {
                                SMenuItem({ Text("▶  Play") }, { menu = null; player.playStation(s.name, s.url) })
                                SMenuItem({ Text("Rename…") }, { menu = null; rename = s })
                                SMenuItem({ Text("Copy link") }, {
                                    menu = null
                                    ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("station", s.url))
                                    ShortNote.show("Link copied")
                                })
                                SMenuItem({ Text("Share link…") }, {
                                    menu = null
                                    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                                        .setType("text/plain").putExtra(android.content.Intent.EXTRA_SUBJECT, s.name).putExtra(android.content.Intent.EXTRA_TEXT, "${s.name}\n${s.url}"), "Share station"))
                                })
                                SMenuItem({ Text("Add to playlist…") }, { menu = null; FileDialogs.addTo = listOf(PlayItem(s.url, s.name, isRadio = true)) })
                                SMenuItem({ Text("Details…") }, { menu = null; details = s })
                                SMenuItem({ Text("Remove from favourites", color = C.bad) }, { menu = null; App.instance.store.update { x -> x.copy(stations = x.stations.filterNot { it.id == s.id }) } })
                            }
                        }
                    }
                }
            }
        }
        StationSearch()
    }
}

/** Station search (radio-browser.info): name, plus Style, Bitrate, Country, Language, Codec and Sort filters. */
@Composable
fun StationSearch() {
    val st by App.instance.store.state.collectAsState()
    val player = App.instance.player
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("") }
    var bitrate by remember { mutableStateOf(0) }       // 0 any, -1 = up to 128 (mobile data), else minimum
    var country by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("") }
    var codec by remember { mutableStateOf("") }
    var order by remember { mutableStateOf("clickcount") }
    var results by remember { mutableStateOf<List<app.prj007.sources.net.RadioStation>?>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var open by remember { mutableStateOf("") }
    val ctxS = LocalContext.current
    fun run() {
        scope.launch {
            results = null; error = ""
            app.prj007.sources.net.RadioBrowser.search(q, style, country, 40,
                bitrateMin = if (bitrate > 0) bitrate else 0, bitrateMax = if (bitrate < 0) 128 else 0,
                language = language, codec = codec, order = order)
                .onSuccess { results = it }.onFailure { results = emptyList(); error = it.message ?: "Search failed" }
        }
    }
    @Composable
    fun Filter(key: String, label: String, value: String, options: List<Pair<String, () -> Unit>>) {
        Box {
            Pill("$label: ${value.ifEmpty { "any" }} ▾", selected = value.isNotEmpty()) { open = key }
            SDropdownMenu(open == key, { open = "" }) {
                options.forEach { (l, f) -> SMenuItem({ Text(l) }, { open = ""; f(); run() }) }
            }
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, C.line, RoundedCornerShape(12.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Find stations", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        val reqs = remember(results) { List(results?.size ?: 0) { androidx.compose.foundation.relocation.BringIntoViewRequester() } }
        val at = -1
        val focusM = androidx.compose.ui.platform.LocalFocusManager.current
        // ✕ closes the search: name and results cleared, the box shrinks back, the keyboard goes away.
        SmallSearchBar(q, { q = it }, "Station name", results?.size ?: 0, onSearch = { run() },
            onClose = { q = ""; results = emptyList(); error = ""; focusM.clearFocus() })
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Filter("style", "Style", style, (listOf("any" to "") + listOf("Rock", "Pop", "Jazz", "Classical", "Blues", "Metal", "Electronic", "Chill", "Ambient",
                "Hip hop", "Country", "Folk", "Reggae", "Soul", "Oldies", "80s", "90s", "News", "Talk").map { it to it.lowercase() })
                .map { (l, v) -> l to { style = v } })
            Filter("bitrate", "Bitrate", when { bitrate < 0 -> "≤ 128"; bitrate > 0 -> "≥ $bitrate"; else -> "" },
                listOf("any" to 0, "≤ 128 kbps (mobile data)" to -1, "≥ 128 kbps" to 128, "≥ 192 kbps" to 192, "≥ 320 kbps / lossless" to 320).map { (l, v) -> l to { bitrate = v } })
            Filter("country", "Country", country, (listOf("any" to "", "Near me (${java.util.Locale.getDefault().country})" to java.util.Locale.getDefault().country) +
                listOf("US", "GB", "DE", "FR", "ES", "IT", "NL", "RO", "CH", "AT", "BE", "CA", "AU", "BR", "JP").map { it to it }).map { (l, v) -> l to { country = v } })
            Filter("language", "Language", language, (listOf("any" to "") + listOf("English", "Spanish", "German", "French", "Italian", "Romanian", "Portuguese", "Dutch")
                .map { it to it.lowercase() }).map { (l, v) -> l to { language = v } })
            Filter("codec", "Codec", codec, listOf("any" to "", "MP3" to "MP3", "AAC" to "AAC", "AAC+" to "AAC+", "OGG" to "OGG", "FLAC" to "FLAC").map { (l, v) -> l to { codec = v } })
            Filter("sort", "Sort", when (order) { "votes" -> "votes"; "bitrate" -> "bitrate"; "name" -> "name"; else -> "popular" },
                listOf("popular" to "clickcount", "votes" to "votes", "bitrate" to "bitrate", "name" to "name").map { (l, v) -> l to { order = v } })
        }
        when {
            results == null -> Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent()) }
            error.isNotEmpty() -> Text(error, color = C.bad, fontSize = 13.sp)
            // Results in their own column: no extra gaps between rows, only the thin grey line.
            else -> Column(Modifier.fillMaxWidth()) { results!!.forEachIndexed { ri, r ->
                if (ri > 0) Divider()
              Box(Modifier.then(if (ri < reqs.size) Modifier.bringIntoViewRequester(reqs[ri]) else Modifier)
                  .background(if (ri == at) accent().copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(8.dp))) {
                val fav = st.stations.any { it.url == r.url }
                LastStationMeta.put(r.url, r.meta)
                var rMenu by remember(r.url) { mutableStateOf(false) }
                var rDetails by remember(r.url) { mutableStateOf(false) }
                if (rDetails) StationDetailsDialog(app.prj007.data.Station(name = r.name, url = r.url, meta = r.meta, favicon = r.favicon)) { rDetails = false }
                Row(Modifier.fillMaxWidth().combinedClickable(onClick = { player.playStation(r.name, r.url) }, onLongClick = { rMenu = true })
                    .padding(vertical = lrDp(4)), verticalAlignment = Alignment.CenterVertically) {
                    // The station's country flag; when the country isn't known, a globe turned to where the station is
                    // (Europe while looking it up and when nothing is found).
                    StationFlag(r)
                    Column(Modifier.weight(1f)) {
                        MarqueeText(r.name, C.text, Modifier.fillMaxWidth(), fontSize = 14.sp, lineHeight = 16.sp, list = "radioFind")
                        if (r.meta.isNotEmpty()) Text(stationMetaShort(r.meta), color = if (r.isFlac) C.bad.copy(alpha = 0.8f) else C.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(if (fav) "★" else "☆", color = accent(), fontSize = 20.sp, lineHeight = 20.sp, modifier = Modifier.clickable {
                        toggleFavourite(r.name, r.url, r.meta, r.favicon)
                    }.padding(horizontal = 8.dp))
                    Box {
                        Text("⋮", color = C.text, fontSize = 20.sp, lineHeight = 20.sp, modifier = Modifier.clickable { rMenu = true }.padding(horizontal = 10.dp))
                        SDropdownMenu(rMenu, { rMenu = false }) {
                            SMenuItem({ Text("▶  Play") }, { rMenu = false; player.playStation(r.name, r.url) })
                            SMenuItem({ Text(if (fav) "Remove from favourites" else "Add to favourites") }, { rMenu = false; toggleFavourite(r.name, r.url, r.meta, r.favicon) })
                            SMenuItem({ Text("Add to playlist…") }, { rMenu = false; FileDialogs.addTo = listOf(PlayItem(r.url, r.name, isRadio = true)) })
                            SMenuItem({ Text("Details…") }, { rMenu = false; rDetails = true })
                            SMenuItem({ Text("Copy link") }, { rMenu = false; copyStationLink(ctxS, r.url) })
                            SMenuItem({ Text("Share link…") }, { rMenu = false; shareStation(ctxS, r.name, r.url) })
                        }
                    }
                }
              }
            } }
        }
    }
}


/**
 * Loudness and treble: reset to 0 (no processing) on the left, recall (this song's own saved values) on the right.
 * Values changed during a song are kept with it; songs without their own values use the last ones.
 */
/** A double tap on the Treble slider asks the player screen to open Settings → Audio at the Treble band. */
object TrebleBandNav {
    var want by mutableStateOf(false)
}

/** +0.5 / +0.25 / −1.75: two decimals only for the quarter steps (request 316). */
internal fun quarterText(v: Float): String =
    (if (Math.round(v * 4) % 2 != 0) "%+.2f" else "%+.1f").format(java.util.Locale.US, v)

@Composable
internal fun ToneSliders() {
    val player = App.instance.player
    val p by player.state.collectAsState()
    // One lock for all the sliders: unlocking one unlocks them all. Locked against accidental touches; long-press
    // to unlock; locks again 10 s after the last change, or at once when the screen is locked / the app goes away.
    var open by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(0L) }
    LaunchedEffect(open, touched) { if (open) { kotlinx.coroutines.delay(10_000); open = false } }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) open = false }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    @Composable
    fun row(label: String, v: Float, range: ClosedFloatingPointRange<Float>, recall: Boolean = true, onDoubleTap: (() -> Unit)? = null,
            recallOn: Boolean = p.toneSaved, onRecall: () -> Unit = { player.recallTone() }, onSet: (Float, Boolean) -> Unit) {
        fun set(x: Float, done: Boolean) { touched = System.nanoTime(); onSet(x, done) }
        // Short tap on anything locked in this row: "Long press to unlock" for 3 s.
        val hintNow = remember { mutableStateOf(0L) }
        // Label above; the buttons sit on the slider's own line, centred on it.
        Column(Modifier.fillMaxWidth()) {
            Text((if (open) "" else "🔒 ") + "$label " + (if (v == 0f) "off" else quarterText(v)),
                color = C.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 40.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Reset: 0 = no processing (only while unlocked).
                // 0: reset (unlocked); long-press also unlocks all the sliders.
                Text("0", color = if (v == 0f || !open) C.muted else C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, modifier = Modifier.size(28.dp).clip(CircleShape).border(1.dp, C.line, CircleShape)
                        .combinedClickable(onClick = { if (open) set(0f, true) else hintNow.value = System.nanoTime() },
                            onLongClick = { open = true; touched = System.nanoTime() }).wrapContentHeight())
                // The slider only draws; touches are handled here so that one gesture can unlock and move:
                // hold until it unlocks (long-press), then slide without lifting the finger. Unlocked: tap or slide.
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val inset = with(dens) { 14.dp.toPx() }       // padding 6 dp + half the thumb (8 dp)
                val vNow by rememberUpdatedState(v)
                val openNow by rememberUpdatedState(open)
                if (hintNow.value != 0L) {
                    LaunchedEffect(hintNow.value) { kotlinx.coroutines.delay(shortPopupMs()); hintNow.value = 0L }
                    androidx.compose.ui.window.Popup(alignment = Alignment.TopCenter,
                        // Well above the slider, so the finger that tapped doesn't cover it.
                        offset = androidx.compose.ui.unit.IntOffset(0, with(dens) { (-110).dp.roundToPx() })) {
                        Text("Long press to unlock", color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(C.popup).border(1.dp, accent(), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
                val setNow by rememberUpdatedState<(Float, Boolean) -> Unit> { x, d -> set(x, d) }
                // Double tap (21:50, Treble: its band settings): the time of the last short tap and the value before it.
                val lastTap = remember { longArrayOf(0L) }
                val beforeTap = remember { floatArrayOf(0f) }
                val dbl by rememberUpdatedState(onDoubleTap)
                fun valueAt(x: Float, w: Int): Float {
                    val f = ((x - inset) / (w - 2 * inset)).coerceIn(0f, 1f)
                    // Quarter steps (2026-12-15 18:48, request 316: half the old 0.5).
                    return Math.round((range.start + f * (range.endInclusive - range.start)) * 4) / 4f
                }
                Box(Modifier.weight(1f).height(28.dp).pointerInput(range) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!openNow) {
                            // Locked: wait for the long-press (moving or lifting first cancels).
                            // Returns true for a short tap (lifted without moving), false when the finger moved away.
                            val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                var tap = false
                                while (true) {
                                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                    if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                                    if (!c.pressed) { tap = true; break }
                                }
                                tap
                            }
                            if (ended != null) {
                                if (ended) {
                                    val now = System.currentTimeMillis()
                                    if (dbl != null && now - lastTap[0] < 350) { lastTap[0] = 0L; hintNow.value = 0L; dbl?.invoke() }
                                    else { lastTap[0] = now; hintNow.value = System.nanoTime() }
                                }
                                return@awaitEachGesture
                            }
                            open = true
                        }
                        touched = System.nanoTime()
                        val before = vNow
                        val t0 = System.currentTimeMillis()
                        var moved = false
                        var last = valueAt(down.position.x, size.width)
                        setNow(last, false)
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                            val nv = valueAt(c.position.x, size.width)
                            if (nv != last) { last = nv; setNow(nv, false) }
                        }
                        val now = System.currentTimeMillis()
                        val tap = !moved && now - t0 < 300
                        if (tap && dbl != null && now - lastTap[0] < 350) {
                            // Second tap: the value goes back to what it was before the first tap, then the band settings.
                            lastTap[0] = 0L
                            setNow(beforeTap[0], true)
                            dbl?.invoke()
                        } else {
                            if (tap) { lastTap[0] = now; beforeTap[0] = before } else lastTap[0] = 0L
                            setNow(last, true)
                        }
                    }
                }) {
                    // Thin slider drawn here: 4 dp track, 16 dp round knob (the standard slider is much thicker).
                    val active = if (open) accent() else accent().copy(alpha = 0.45f)
                    val knob = if (open) Color.White else C.muted
                    val line = C.line
                    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                        val y = size.height / 2
                        val x0 = inset; val x1 = size.width - inset
                        val f = ((vNow - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                        val xv = x0 + (x1 - x0) * f
                        // For ranges around 0 (Treble, Preamp) the coloured part runs from 0 to the value.
                        val zero = if (range.start < 0f) x0 + (x1 - x0) * ((0f - range.start) / (range.endInclusive - range.start)) else x0
                        val th = 4.dp.toPx()
                        drawLine(line, androidx.compose.ui.geometry.Offset(x0, y), androidx.compose.ui.geometry.Offset(x1, y), th, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        if (xv != zero) drawLine(active, androidx.compose.ui.geometry.Offset(minOf(zero, xv), y), androidx.compose.ui.geometry.Offset(maxOf(zero, xv), y), th, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        if (range.start < 0f) drawCircle(line, 2.5.dp.toPx(), androidx.compose.ui.geometry.Offset(zero, y))
                        if (UiPrefs.controlShadow) {
                            // Faint light-grey shadow 2 dp down-right, and a 1 dp grey ring round the knob.
                            val o = 2.dp.toPx()
                            drawCircle(Color(0x29CDCDD2), 8.dp.toPx() + 0.5f, androidx.compose.ui.geometry.Offset(xv + o + 0.5f, y + o + 0.5f))
                            drawCircle(Color(0x3DCDCDD2), 8.dp.toPx(), androidx.compose.ui.geometry.Offset(xv + o, y + o))
                        }
                        drawCircle(knob, 8.dp.toPx(), androidx.compose.ui.geometry.Offset(xv, y))
                        if (UiPrefs.controlShadow) drawCircle(Color(0xFF8A8A8F), 8.dp.toPx(), androidx.compose.ui.geometry.Offset(xv, y), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                    }
                }
                // Recall: this song's own values (dimmed when it has none).
                if (!recall) Box(Modifier.size(28.dp)) else
                // 16 sp: it fits its 28 dp circle (doubled to 32 sp by the 17:31 change, it was cut — 2026-11-30 20:29).
                Text("↺", color = if (recallOn) accent() else C.muted.copy(alpha = 0.5f), fontSize = 16.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.size(28.dp).clip(CircleShape).border(1.dp, C.line, CircleShape)
                        .combinedClickable(onClick = { if (recallOn) onRecall() },
                            onLongClick = { open = true; touched = System.nanoTime() }).wrapContentHeight())
            }
        }
    }
    // One slider per row, centred, almost the full width (longer sliders, finer control).
    Column(Modifier.fillMaxWidth(0.94f)) {
        // Auto loudness on: the label also shows how much is used at the phone's current volume (kept, 2026-11-28 11:41).
        // The slider itself shows only the song's / station's own value; the device's Treble, Preamp and Balance aren't shown.
        row(if (p.loudEffDb != p.loudDb && p.loudDb > 0f) "Loudness (auto %.1f)".format(java.util.Locale.US, p.loudEffDb) else "Loudness",
            p.loudDb, 0f..15f) { x, done -> player.setTone(x, p.trebleDb, done) }
        // Double tap: Settings → Audio → Treble band (the filter this slider drives), 21:50.
        row("Treble", p.trebleDb, -5f..5f, onDoubleTap = { TrebleBandNav.want = true }) { x, done -> player.setTone(p.loudDb, x, done) }
        // Pre-amp per song / station (−12…+12 dB): for ones too loud or too quiet (on top of ReplayGain for songs).
        // A song without ReplayGain (2026-11-28 10:58): the slider shows its Preamp together with the "Songs without
        // ReplayGain" correction (the real level); moving it changes only the song's own Preamp, the correction stays.
        val nr = if (p.item?.isMusic == true || p.item?.isRadio == true) p.noRgShownDb else 0f
        row((if (p.item?.isRadio == true) "Preamp – this station" else "Preamp – this song") +
            (if (nr != 0f) " (no RG %s)".format("%+.1f".format(java.util.Locale.US, nr).replace("-", "−")) else ""),
            // Its ↺ too (2026-11-30 20:37): this song's / station's own preamp back (dimmed when it has none saved).
            (p.radioPreDb + nr).coerceIn(-12f, 12f), -12f..12f,
            recallOn = p.item?.let { app.prj007.player.ToneStore.getPre(it.uri) } != null, onRecall = { player.recallPre() }) { x, done -> player.setRadioPre(x - nr, done) }
    }
}


/** "128 kbps MP3" out of a station's details (bitrate and codec only), or "" if unknown. */
/**
 * The station's country flag; when the country isn't known, a globe turned to where the station is (Europe while
 * looking it up and when nothing is found). Used by the search results and the favourites.
 */
@Composable
fun StationFlag(r: app.prj007.sources.net.RadioStation) {
    val flag = flagOf(r.country)
    if (flag.isNotEmpty()) Text(flag, fontSize = 18.sp, lineHeight = 20.sp, modifier = Modifier.padding(end = 8.dp))
    else {
        val globe by produceState(app.prj007.sources.radio.Globe.known(r) ?: app.prj007.sources.radio.Globe.EUROPE, r.url) {
            if (app.prj007.sources.radio.Globe.known(r) == null) value = app.prj007.sources.radio.Globe.lookup(r)
        }
        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(globe), "Station location",
            Modifier.padding(end = 8.dp).size(20.dp))
    }
}

/** Country code kept in a favourite's details ("Blues · 1500 kbps OGG · ES" → "ES"); "" when it has none. */
fun stationCountry(meta: String): String =
    meta.split(" · ").map { it.trim() }.lastOrNull { Regex("^[A-Z]{2}$").matches(it) } ?: ""

fun stationQuality(meta: String): String =
    // Only the bitrate value followed by k ("1500k"), no codec name (2026-11-21 11:50).
    Regex("""(\d{2,4})\s*kbps""", RegexOption.IGNORE_CASE).find(meta)?.let { it.groupValues[1] + "k" } ?: ""

/**
 * A station's details as shown in the radio lists and the radio player: "1500 kbps OGG" → "1500k" (no codec names,
 * 11:50); other parts (style, country) stay.
 */
fun stationMetaShort(meta: String): String =
    meta.split(" · ").map { part ->
        Regex("""(\d{2,4})\s*kbps(\s+[A-Za-z0-9+]+)?""", RegexOption.IGNORE_CASE).replace(part) { it.groupValues[1] + "k" }.trim()
    }.filter { it.isNotEmpty() && !Regex("""^(MP3|AAC\+?|AACP|HE-AAC|OGG|OPUS|FLAC|VORBIS|WMA)$""", RegexOption.IGNORE_CASE).matches(it) }
        .joinToString(" · ")


/**
 * Everything known about a station, in three parts — saved in the app, reported live by the stream (while it
 * plays), and listed in the radio directory. Tap a line to copy its value; text can also be selected; Copy all
 * copies the whole report.
 */
@Composable
fun StationDetailsDialog(station: app.prj007.data.Station, onDone: () -> Unit) {
    val p by App.instance.player.state.collectAsState()
    val ctx = LocalContext.current
    val playing = p.item?.uri == station.url
    val saved = buildList {
        add("Name" to station.name)
        add("Link" to station.url)
        station.meta.takeIf { it.isNotBlank() }?.let { add("Saved details" to it) }
        stationQuality(station.meta).takeIf { it.isNotEmpty() }?.let { add("Bitrate / codec" to it) }
        station.favicon.takeIf { it.isNotBlank() }?.let { add("Logo" to it) }
        add("Preamp – this station" to ((app.prj007.player.ToneStore.getPre(station.url) ?: 0f).let { if (it == 0f) "0 dB (none)" else "%.1f dB".format(java.util.Locale.US, it) }))
        app.prj007.player.ToneStore.get(app.prj007.player.PlayItem(station.url, station.name, isRadio = true))?.let { (l, t) ->
            add("Loudness / treble" to "%+.1f / %+.1f dB".format(java.util.Locale.US, l, t)) }
        if (playing) add("Listening for" to fmtTime(p.time))
    }
    // Live: refreshed every 2 s while open.
    var live by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    LaunchedEffect(playing) { while (playing) { live = App.instance.player.streamInfo(); kotlinx.coroutines.delay(2000) } }
    var dir by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    LaunchedEffect(station.url) { dir = app.prj007.sources.net.RadioBrowser.details(station.url) }
    // Same style as every details pop-up (DetailsDialog).
    val secs = buildList {
        add("In the app" to saved)
        if (playing) add("Live stream" to live.ifEmpty { listOf("Stream" to "waiting for the stream to report…") })
        add("Radio directory" to (dir?.ifEmpty { listOf("Directory" to "not listed in radio-browser.info") } ?: listOf("Directory" to "looking up…")))
    }
    DetailsDialog("Station details · ${station.name}", secs, onDone = onDone)
}


/** Copy / share a station's link. */
fun copyStationLink(ctx: android.content.Context, url: String) {
    ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText("station", url))
    ShortNote.show("Link copied")
}
fun shareStation(ctx: android.content.Context, name: String, url: String) {
    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
        .setType("text/plain").putExtra(android.content.Intent.EXTRA_SUBJECT, name).putExtra(android.content.Intent.EXTRA_TEXT, "$name\n$url"), "Share station")
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}
fun toggleFavourite(name: String, url: String, meta: String, favicon: String) {
    App.instance.store.update { x ->
        if (x.stations.any { it.url == url }) x.copy(stations = x.stations.filterNot { it.url == url })
        else x.copy(stations = x.stations + app.prj007.data.Station(name = name, url = url, meta = meta, favicon = favicon))
    }
}

/** The playing station's menu (from its name or the song title): everything for it, favourite or not. */
@Composable
private fun StationMenu(item: PlayItem, open: Boolean, part: String = "all", onClose: () -> Unit) {
    val st by App.instance.store.state.collectAsState()
    val ctx = LocalContext.current
    val fav = st.stations.firstOrNull { it.url == item.uri }
    val name = fav?.name ?: item.title
    var details by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    if (details) StationDetailsDialog(fav ?: app.prj007.data.Station(name = item.title, url = item.uri, meta = LastStationMeta.of(item.uri), favicon = item.artwork)) { details = false }
    if (rename && fav != null) StationRenameDialog(fav) { rename = false }
    // The song now playing: save it, its links, Shazam.
    val p by App.instance.player.state.collectAsState()
    val (npArtist, npTitle) = app.prj007.player.splitNowPlaying(p.nowPlaying)
    var saveSong by remember { mutableStateOf(false) }
    var links by remember { mutableStateOf(false) }
    if (saveSong) SaveSongDialog { saveSong = false }
    var savedList by remember { mutableStateOf(false) }
    if (savedList) SavedSongsDialog { savedList = false }
    if (links) SongLinksDialog(npArtist, npTitle, 0, "", null) { links = false }
    val cap by app.prj007.sources.radio.RadioCapture.status.collectAsState()
    SDropdownMenu(open, onClose) {
      // "song": the song now playing · "station": the station · "all": both.
      if (part != "station") {
        SMenuItem({ Text(if (cap.pending != null) "Saving… (stop / extend)" else "Save this song…") }, { onClose(); saveSong = true })
        if (npTitle.isNotBlank()) SMenuItem({ Text(if (st.settings.spotifyId.isNotBlank()) "YouTube / Spotify links…" else "YouTube link…") }, { onClose(); links = true })
        SMenuItem({ Text("Saved songs…") }, { onClose(); savedList = true })
        SMenuItem({ Text("Open Shazam") }, { onClose(); openShazam(ctx) })
      }
      if (part != "song") {
        SMenuItem({ Text(if (fav != null) "Remove from favourites" else "Add to favourites") }, {
            onClose(); toggleFavourite(item.title, item.uri, LastStationMeta.of(item.uri), item.artwork) })
        if (fav != null) SMenuItem({ Text("Rename…") }, { onClose(); rename = true })
        SMenuItem({ Text("Add to playlist…") }, { onClose(); FileDialogs.addTo = listOf(PlayItem(item.uri, name, isRadio = true)) })
        SMenuItem({ Text("Details…") }, { onClose(); details = true })
        SMenuItem({ Text("Copy link") }, { onClose(); copyStationLink(ctx, item.uri) })
        SMenuItem({ Text("Share link…") }, { onClose(); shareStation(ctx, name, item.uri) })
      }
    }
}

/** Details the search listed for stations (bitrate, codec, style, country), so a played search result keeps them. */
object LastStationMeta {
    private val m = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun put(url: String, meta: String) { if (meta.isNotBlank()) m[url] = meta }
    fun of(url: String) = m[url] ?: ""
}
