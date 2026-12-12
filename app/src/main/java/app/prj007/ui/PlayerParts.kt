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

/** Slider knob of the players: with the shadow setting, a 1 dp grey ring and a faint shadow 2 dp down-right. */
@Composable
fun KnobThumb(color: Color) {
    val shadow = UiPrefs.controlShadow
    Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(16.dp).then(if (shadow) Modifier.liteShadow(CircleShape, 2f) else Modifier).clip(CircleShape).background(color)
            .then(if (shadow) Modifier.border(1.dp, Color(0xFF8A8A8F), CircleShape) else Modifier))
    }
}


/** The player's clock (2026-11-22 17:39: the small ⚙ is gone — a long press on the clock opens Clock aspect, a double tap full screen). */
@Composable
fun ClockWithGear(@Suppress("UNUSED_PARAMETER") nav: Navigator, clock: @Composable () -> Unit) {
    Box { clock() }
}


/** Round play / pause button floating over the player; drag it anywhere (its place is kept). Size and transparency in Look. */
@Composable
fun BoxScope.FloatingPlayButton(playing: Boolean, onToggle: () -> Unit) {
    val store = App.instance.store
    val s = store.state.collectAsState().value.settings
    val dens = LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.matchParentSize()) {
        val sizePx = with(dens) { s.floatBtnSize.dp.toPx() }
        // 2026-11-23 02:26: a ⏭ button stitched to the play button's lower right — 2/3 of its size, same colour and look.
        // The two move together (drag either one), and the pair always stays whole on the screen.
        val skipPx = sizePx * 2f / 3f
        val skipAt = sizePx * 0.74f                                  // its top-left, from the play button's top-left
        val spanPx = skipAt + skipPx                                 // the pair's width and height
        val wPx = constraints.maxWidth.toFloat(); val hPx = constraints.maxHeight.toFloat()
        var x by remember { mutableFloatStateOf(if (s.floatBtnX >= 0f) s.floatBtnX * wPx else wPx - spanPx - with(dens) { 20.dp.toPx() }) }
        var y by remember { mutableFloatStateOf(if (s.floatBtnY >= 0f) s.floatBtnY * hPx else hPx - spanPx - with(dens) { 88.dp.toPx() }) }
        x = x.coerceIn(0f, (wPx - spanPx).coerceAtLeast(0f)); y = y.coerceIn(0f, (hPx - spanPx).coerceAtLeast(0f))
        val bg = if (s.floatBtnColor != 0L) Color(s.floatBtnColor) else accent()
        val drag = Modifier.pointerInput(wPx, hPx) {
            detectDragGestures(onDragStart = { FloatBtnTap.at = System.currentTimeMillis() }, onDragEnd = {
                store.update { it.copy(settings = it.settings.copy(floatBtnX = x / wPx, floatBtnY = y / hPx)) }
            }) { ch, d -> ch.consume(); x = (x + d.x).coerceIn(0f, (wPx - spanPx).coerceAtLeast(0f)); y = (y + d.y).coerceIn(0f, (hPx - spanPx).coerceAtLeast(0f)) }
        }
        // A tap on either button never counts toward a double tap on the screen behind (leaving a full screen).
        val noteTap = Modifier.pointerInput(Unit) {
            awaitPointerEventScope { while (true) { val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (e.changes.any { it.pressed }) FloatBtnTap.at = System.currentTimeMillis() } }
        }
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((x + skipAt).toInt(), (y + skipAt).toInt()) }.size(with(dens) { skipPx.toDp() })
            .graphicsLayer { alpha = s.floatBtnAlpha / 100f }
            .liteShadow(CircleShape).clip(CircleShape).background(bg)
            .then(noteTap).then(drag)
            .guardClick("floatNext") { FloatBtnTap.at = System.currentTimeMillis(); NextBtn.tap() }, contentAlignment = Alignment.Center) {
            Text("⏭", color = floatSymbolColor(s.floatBtnColor), fontSize = (s.floatBtnSize * 0.36f * 2f / 3f).sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x.toInt(), y.toInt()) }.size(s.floatBtnSize.dp)
            .graphicsLayer { alpha = s.floatBtnAlpha / 100f }
            .liteShadow(CircleShape).clip(CircleShape).background(bg)
            .then(noteTap).then(drag)
            .guardClick("floatPlay") { FloatBtnTap.at = System.currentTimeMillis(); onToggle() }, contentAlignment = Alignment.Center) {
            Text(if (playing) "❚❚" else "▶", color = floatSymbolColor(s.floatBtnColor), fontSize = (s.floatBtnSize * 0.36f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** When the floating buttons were last touched: a double tap there isn't a double tap on the screen behind. */
object FloatBtnTap {
    @Volatile var at = 0L
    fun recent() = System.currentTimeMillis() - at < 700
}

/** Symbol colour readable on the floating button's colour: dark on light colours, white on dark ones. */
fun floatSymbolColor(c: Long): Color = if (c == 0L || Color(c).luminance() > 0.4f) Color(0xFF1A0E05) else Color.White

/** The floating button as drawn on the player (for previews). */
@Composable
fun FloatingButtonSample(color: Long, playing: Boolean, size: Int = 56) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(if (color != 0L) Color(color) else accent()), contentAlignment = Alignment.Center) {
        Text(if (playing) "❚❚" else "▶", color = floatSymbolColor(color), fontSize = (size * 0.36f).sp, fontWeight = FontWeight.Bold)
    }
}


/** Hidden but kept: no height and not drawn, while its picture / state stays loaded (no empty cover when it comes back). */
fun Modifier.keepWhenHidden(hidden: Boolean): Modifier = this.layout { m, c ->
    val pl = m.measure(c)
    layout(pl.width, if (hidden) 0 else pl.height) { if (!hidden) pl.place(0, 0) }
}


/** Player rows (Look → "Order of the player rows"); sideways the picture and title stay on the left side. */
val PLAYER_SONG_ROWS = listOf("picture", "title", "position", "buttons", "tone", "from", "eq", "playnext", "extra", "upnext")
val PLAYER_RADIO_ROWS = listOf("picture", "title", "buttons", "tone", "from", "eq", "extra", "upnext")
val PLAYER_LEFT_ROWS = setOf("picture", "title")
val PLAYER_ROW_NAMES = mapOf("picture" to "Picture / clock", "title" to "Title", "position" to "Position bar",
    "buttons" to "Buttons", "tone" to "Tone sliders", "from" to "Playing from", "eq" to "Equaliser profile", "playnext" to "Play next…",
    "extra" to "Extra buttons", "upnext" to "Up next / stations")

/** The rows shown on the player, in their order. */
fun playerRowOrder(s: app.prj007.data.Settings, radio: Boolean): List<String> = playerRowOrderAll(s, radio)

/** Every row of that player in its order, removed ones included (for Look). */
fun playerRowOrderAll(s: app.prj007.data.Settings, radio: Boolean): List<String> {
    val def = if (radio) PLAYER_RADIO_ROWS else PLAYER_SONG_ROWS
    val saved = (if (radio) s.rowOrderRadio else s.rowOrderSong).filter { it in def }
    return saved + def.filter { it !in saved }
}

/** Video player upright: the rows under the picture (2026-11-21 15:42), in Look → "Order of the player rows" → Video. */
val PLAYER_VIDEO_ROWS = listOf("title", "playing", "subs", "picture", "files", "format", "upnext")
val VIDEO_ROW_NAMES = mapOf("title" to "Title", "playing" to "Play buttons (⏮ −10 ▶ +10 ⏭)", "subs" to "Subs/Change, Subs/Sync, Audio/Sync", "picture" to "Hue/Sat, Subs/Format, speed",
    "files" to "Browse", "format" to "Format, Rotate", "upnext" to "Queue box (Up next)")

/** Song rows → the video rows that match them. */
private val SONG_TO_VIDEO_ROW = mapOf("title" to "title", "buttons" to "playing", "upnext" to "upnext")

/** The video order with its rows matching [songOrder] put in that order, in the slots they had; the others stay. */
fun videoRowsLike(songOrder: List<String>, video: List<String>): List<String> {
    val wanted = songOrder.mapNotNull { SONG_TO_VIDEO_ROW[it] }.filter { it in video }
    val next = wanted.iterator()
    return video.map { v -> if (v in wanted && next.hasNext()) next.next() else v }
}

fun videoRowOrder(s: app.prj007.data.Settings): List<String> {
    // The old single "sound" row (before 16:46) is now two lines, kept in its place.
    val saved = s.rowOrderVideo.flatMap { if (it == "sound") listOf("subs", "picture") else listOf(it) }.filter { it in PLAYER_VIDEO_ROWS }
    return saved + PLAYER_VIDEO_ROWS.filter { it !in saved }
}



/** Flag emoji of a two-letter country code ("FR" → 🇫🇷); 🌐 when unknown. */
fun flagOf(code: String): String {
    val c = code.trim().uppercase()
    if (c.length != 2 || !c.all { it in 'A'..'Z' }) return ""   // unknown: the caller shows a globe instead
    return String(Character.toChars(0x1F1E6 + (c[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (c[1] - 'A')))
}


/**
 * "Save" next to Up next (2026-11-21 16:48): the whole queue as a new playlist, with a name proposed — the series for
 * episodes ("The Office"), else where it was played from — that can be changed.
 */
/**
 * "Empty" next to Up next and on the Queue page (2026-11-28 15:56): every item but the one playing leaves the queue —
 * asked first; the one playing goes on.
 */
@Composable
fun ClearQueueButton(big: Boolean = false) {
    val p by App.instance.player.state.collectAsState()
    var ask by remember { mutableStateOf(false) }
    if (p.queue.size < 2) return
    if (big) STextButton({ ask = true }, danger = true) { Text("Empty", color = C.bad) }
    else Text("Empty", color = C.bad, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.btnLook(BtnState.DANGER, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).clickable { ask = true }.padding(horizontal = BTN_PAD_H, vertical = BTN_PAD_V))
    if (ask) AlertDialog(onDismissRequest = { ask = false }, containerColor = C.panel,
        title = { Text("Empty the queue?", color = C.text) },
        text = { Text(if (p.item != null) "All ${p.queue.size - 1} other items leave the queue. \"${p.item?.title}\" plays on."
            else "All ${p.queue.size} items leave the queue.", color = C.muted) },
        confirmButton = { STextButton({ App.instance.player.clearQueue(); ask = false; ShortNote.show("Queue emptied") }, danger = true) { Text("Empty", color = C.bad) } },
        dismissButton = { STextButton({ ask = false }) { Text("Cancel") } })
}

@Composable
fun SaveQueueButton(modifier: Modifier = Modifier, tile: Boolean = false) {
    val p by App.instance.player.state.collectAsState()
    var name by remember { mutableStateOf<String?>(null) }
    if (p.queue.size < 2) return
    val pick = {
        val cur = p.item
        val ser = cur?.let { app.prj007.player.Episodes.parse(it.fileName.ifEmpty { android.net.Uri.decode(it.uri.substringAfterLast('/')) }) }?.series
        name = ser?.split(' ')?.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }?.takeIf { it.isNotBlank() }
            ?: p.origin.title.ifEmpty { "Queue" }
    }
    if (tile) Tile("Save queue", modifier, color = accent()) { pick() }
    else Text("Save", color = accent(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.btnLook(BtnState.NORMAL, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).clickable {
            val cur = p.item
            val ser = cur?.let { app.prj007.player.Episodes.parse(it.fileName.ifEmpty { android.net.Uri.decode(it.uri.substringAfterLast('/')) }) }?.series
            name = ser?.split(' ')?.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }?.takeIf { it.isNotBlank() }
                ?: p.origin.title.ifEmpty { "Queue" }
        }.padding(horizontal = 8.dp, vertical = 4.dp))
    name?.let { n ->
        AlertDialog(onDismissRequest = { name = null }, containerColor = C.panel,
            title = { Text("Save the queue as a playlist", color = C.text) },
            text = { OutlinedTextField(n, { name = it }, singleLine = true, placeholder = { Text("Playlist name") }) },
            confirmButton = { STextButton({
                val items = p.queue.map { MusicLibrary.toPlEntry(it) }
                App.instance.store.update { s -> s.copy(playlists = s.playlists + Playlist(name = n.ifBlank { "Queue" }, items = items)) }
                ShortNote.show("Playlist \"${n.ifBlank { "Queue" }}\" saved · ${items.size} items")
                name = null
            }) { Text("Save", color = accent()) } },
            dismissButton = { STextButton({ name = null }) { Text("Cancel") } })
    }
}

/**
 * On mobile data, on every player (songs, radio, video — 2026-12-07 01:21, one line for all three): what the item playing
 * has used so far, its rate, where it comes from (the NAS and how, or the station) and its player's total in this app
 * run, live. A phone file uses no data: the line shows only once something of that player went over mobile data.
 * Tap: the mobile-data report (totals, by source, the last items).
 */
@Composable
fun MobileDataLine(compact: Boolean = false, modifier: Modifier = Modifier, extra: String = "") {
    val ng = app.prj007.player.NetGuard
    val cell by ng.cellular.collectAsState()
    val p by App.instance.player.state.collectAsState()
    val item = p.item ?: return
    if (!cell) return
    var used by remember { mutableStateOf(0L) }
    var total by remember { mutableStateOf(0L) }
    var kbps by remember { mutableStateOf(0L) }
    var via by remember { mutableStateOf("") }
    var report by remember { mutableStateOf(false) }
    val kind = ng.kindOf(item)
    LaunchedEffect(item.uri) { while (true) { UiAlive.await();
        used = ng.itemBytes().coerceAtLeast(0); total = ng.mobileTotal(kind); kbps = ng.itemKbps(); via = ng.currentVia()
        kotlinx.coroutines.delay(1000) } }
    val local = item.uri.startsWith("content://") || item.uri.startsWith("file://") || item.uri.startsWith("/")
    if (local && total < 64 * 1024) return
    val what = when (kind) { "songs" -> "this song"; "video" -> "this video"; else -> "this station" }
    val all = when (kind) { "songs" -> "songs total"; "video" -> "videos total"; else -> "radio total" }
    val first = "On mobile data · " + (if (local) "$what: phone file" else "$what ${ng.fmt(used)}" + if (kbps > 0) " · $kbps kbps" else "") +
        " · $all ${ng.fmt(total)}" + extra
    Column(modifier.clickable { report = true }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(first, color = C.bad, fontSize = if (compact) 11.sp else 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
        if (!compact && !local && via.isNotEmpty() && !item.isRadio)
            Text("from $via", color = C.muted, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (report) HelperDialog("Mobile data", ng.mobileReport()) { report = false }
}

/** The space between two sections of the player (2026-11-30 20:14: constant, under 8 dp). */
internal val SECTION_GAP = 6.dp
