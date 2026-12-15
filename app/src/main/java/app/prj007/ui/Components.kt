package app.prj007.ui

import androidx.compose.material3.SliderDefaults
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.drawOutline

import androidx.compose.ui.graphics.drawscope.translate

import androidx.compose.ui.draw.drawBehind

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.composed
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.player.OutputKind
import androidx.compose.material.icons.automirrored.filled.ArrowBack

object C {
    val bg = Color(0xFF0F1115)
    val card = Color(0xFF181B21)
    val card2 = Color(0xFF1F232A)
    val panel = Color(0xFF14171C)
    val line = Color(0xFF2C3038)
    val text = Color(0xFFECEDEF)
    val muted = Color(0xFFA3A8B1)
    val ok: Color get() = if (UiPrefs.lowBattery) LOW_BATTERY_RED else Color(0xFF7BD88F)
    val bad = Color(0xFFFF8F8F)
    /** Pop-up windows, search lists and menus: opacity from Settings, never a solid block. */
    val popup: Color get() = Color(0xFF14171C).copy(alpha = UiPrefs.popupAlpha)
    /** Long-press / ⋮ menus: their own opacity from Settings. */
    val menu: Color get() = Color(0xFF14171C).copy(alpha = UiPrefs.menuAlpha)
    /** Rows / tiles inside pop-ups: a light wash, so the pop-up's own transparency is kept. */
    val tile = Color.White.copy(alpha = 0.06f)
}

/** Look settings read while drawing (kept in step with Settings by the app's root). */
object UiPrefs {
    /** Players: shadow on buttons / knobs (Settings → look). */
    var controlShadow by androidx.compose.runtime.mutableStateOf(true)
    var popupAlpha by androidx.compose.runtime.mutableFloatStateOf(0.9f)
    var menuAlpha by androidx.compose.runtime.mutableFloatStateOf(0.9f)
    /** Space above and below each menu row (dp), from Settings. */
    var menuGapDp by androidx.compose.runtime.mutableIntStateOf(6)
    /** Look → "List row spacing" (%): the height of every list / queue row. */
    var listRowPct by androidx.compose.runtime.mutableIntStateOf(70)
    /** Battery 15 % or less (not charging): coloured items turn bright red. */
    var lowBattery by androidx.compose.runtime.mutableStateOf(false)
    var menuFont by androidx.compose.runtime.mutableStateOf("medium")
    /** 4 menu text sizes; the biggest still fits a menu (max 340 dp wide, long entries wrap). */
    val menuSizes = listOf("small" to "S", "medium" to "M", "large" to "L", "xlarge" to "XL")
    fun spOf(k: String) = when (k) { "small" -> 13; "large" -> 18; "xlarge" -> 21; else -> 15 }
    /** Menu text size (sp), font and row height (dp, 0 = as the text needs) — Look → Long-press menus (14:59). */
    var menuSp by androidx.compose.runtime.mutableIntStateOf(15)
    var menuFace by androidx.compose.runtime.mutableStateOf("default")
    var menuRowDp by androidx.compose.runtime.mutableIntStateOf(0)
    val menuFontSp get() = menuSp
    fun faceOf(k: String): androidx.compose.ui.text.font.FontFamily = when (k) {
        "serif" -> androidx.compose.ui.text.font.FontFamily.Serif; "mono" -> androidx.compose.ui.text.font.FontFamily.Monospace
        "condensed" -> androidx.compose.ui.text.font.FontFamily(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL))
        "light" -> androidx.compose.ui.text.font.FontFamily(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL))
        else -> androidx.compose.ui.text.font.FontFamily.Default }
    val faces = listOf("default" to "Standard", "condensed" to "Condensed", "light" to "Light", "serif" to "Serif", "mono" to "Mono")
    /** Long-press on any menu entry: the size choice shows at the top of that menu. */
    var sizePick by androidx.compose.runtime.mutableStateOf(false)
}

val LOW_BATTERY_RED = Color(0xFFFF1A1A)

val LocalAccent = staticCompositionLocalOf { Color(0xFFFF8A3D) }

fun scheme(accent: Color): ColorScheme = darkColorScheme(
    primary = accent, onPrimary = Color(0xFF1A0E05), background = C.bg, surface = C.panel,
    onBackground = C.text, onSurface = C.text, surfaceVariant = C.card, onSurfaceVariant = C.muted,
    outline = C.line,
)

@Composable
fun accent() = LocalAccent.current

/** Always-visible thin scrollbar for a verticalScroll Column while content overflows. */
fun Modifier.scrollbar(state: ScrollState, color: Color = Color(0xFF6B717C)): Modifier = composed {
    val scope = rememberCoroutineScope()
    fastScroll(color, { state.maxValue > 0 && state.maxValue != Int.MAX_VALUE }, { h ->
        val total = h + state.maxValue
        (h * h / total) to (state.value.toFloat() / state.maxValue)
    }) { f -> scope.launch { state.scrollTo((f * state.maxValue).toInt()) } }
}

/**
 * Scrolls up and down with the scroll bar of the lists (2026-11-30 17:08): the thin line on the right while there's more
 * to see; dragged along the edge it jumps anywhere. Used by every window, menu and page that scrolls.
 */
fun Modifier.vScroll(): Modifier = composed {
    val sc = androidx.compose.foundation.rememberScrollState()
    this.scrollbar(sc).verticalScroll(sc)
}

/** Same for lazy lists (approximation based on item positions). */
fun Modifier.scrollbar(state: LazyListState, color: Color = Color(0xFF6B717C)): Modifier = composed {
    val scope = rememberCoroutineScope()
    fastScroll(color, {
        val info = state.layoutInfo
        info.totalItemsCount > 0 && info.visibleItemsInfo.isNotEmpty() &&
            (info.visibleItemsInfo.size < info.totalItemsCount || state.canScrollForward || state.canScrollBackward)
    }, { h ->
        val info = state.layoutInfo
        val total = info.totalItemsCount; val vis = info.visibleItemsInfo.size
        (h * vis / total) to (state.firstVisibleItemIndex.toFloat() / (total - vis).coerceAtLeast(1)).coerceIn(0f, 1f)
    }) { f ->
        val info = state.layoutInfo
        val target = (f * (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(0)).toInt()
        scope.launch { state.scrollToItem(target.coerceIn(0, (info.totalItemsCount - 1).coerceAtLeast(0))) }
    }
}

/**
 * The lists' scroll bar: its width set in Settings (4–9 px); drag it (or touch the right edge) to jump straight to
 * any place — 8000 items in one move. [thumb] gives (thumb height, position 0…1) for a list height.
 */
private fun Modifier.fastScroll(color: Color, shown: () -> Boolean, thumb: (Float) -> Pair<Float, Float>, jump: (Float) -> Unit): Modifier = composed {
    var dragging by remember { mutableStateOf(false) }
    val widthPx = app.prj007.App.instance.store.state.collectAsState().value.settings.scrollbarPx.toFloat()
    val accentCol = accent()
    this.pointerInput(Unit) {
        val grab = 24.dp.toPx()
        awaitEachGesture {
            // Only touches on the right edge, and only when there is something to scroll; the list keeps the rest.
            val down = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.firstOrNull() ?: return@awaitEachGesture
            if (!down.pressed || down.position.x < size.width - grab || !shown()) return@awaitEachGesture
            fun to(y: Float) {
                val (th, _) = thumb(size.height.toFloat()); val tH = th.coerceAtLeast(24.dp.toPx())
                jump(((y - tH / 2) / (size.height - tH).coerceAtLeast(1f)).coerceIn(0f, 1f))
            }
            // A tap on the edge (a ⋮ button there) goes through; only a drag along the edge becomes fast scroll.
            val slop = viewConfiguration.touchSlop
            while (true) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = ev.changes.firstOrNull() ?: return@awaitEachGesture
                if (!c.pressed) return@awaitEachGesture
                if (kotlin.math.abs(c.position.y - down.position.y) > slop) { c.consume(); dragging = true; to(c.position.y); break }
            }
            while (true) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = ev.changes.firstOrNull() ?: break
                if (!c.pressed) { c.consume(); break }
                c.consume(); to(c.position.y)
            }
            dragging = false
        }
    }.drawWithContent {
        drawContent()
        if (!shown()) return@drawWithContent
        val (th, pos) = thumb(size.height)
        val thumbH = th.coerceAtLeast(24.dp.toPx())
        val y = (size.height - thumbH) * pos
        // Dragging: a bit wider and in the accent colour, so you see what you hold.
        val w = if (dragging) widthPx * 1.6f else widthPx
        drawRoundRect(if (dragging) accentCol else color, Offset(size.width - w - 1.dp.toPx(), y), Size(w, thumbH), CornerRadius(w / 2))
    }
}

/** Lower case, accents taken off (é → e). */
fun normText(x: String): String = java.text.Normalizer.normalize(x.lowercase(), java.text.Normalizer.Form.NFD).replace(MARKS, "")

// Made once (2026-12-13 21:06 log: building the pattern for every playlist row froze the screen 0.4 s).
private val MARKS = Regex("\\p{M}+")
private val NOT_LETTER = Regex("[^\\p{L}\\p{N}]+")

/**
 * Search rule for the lists: the typed characters exactly, in their order — spaces typed before / after included
 * (" rock " = the word rock only). Capitals and accents don't matter; punctuation next to a word counts as a space.
 * [hay] must already be [normText]-ed; [q] is the text as typed (not trimmed).
 */
fun textMatch(hay: String, q: String): Boolean {
    val n = normText(q); if (n.isBlank()) return false
    val padded = " $hay "
    return padded.contains(n) || padded.replace(NOT_LETTER, " ").contains(n)
}

/**
 * "Jump to…" box pinned at the top of long lists: each letter typed moves the list to the first item that starts
 * with the text (then: a word in it starting with it, then: containing it). [offset] = list rows before the items.
 */
@Composable
fun JumpToBox(state: LazyListState, labels: List<String>, offset: Int = 0) {
    var q by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val keys = remember(labels) { labels.map { normText(it) } }
    // Every item holding exactly what's typed (spaces typed included, see textMatch); ‹ › step through them.
    // Searched 2 s after the last letter typed (11:40), like every library search.
    val dq = rememberDebounced(q)
    val found = remember(dq, keys) { if (dq.isBlank()) emptyList() else keys.indices.filter { textMatch(keys[it], dq) } }
    var at by remember(dq) { mutableStateOf(0) }
    fun go(k: Int) { if (found.isEmpty()) return; at = (k + found.size) % found.size; scope.launch { state.scrollToItem(found[at] + offset) } }
    fun jump(t: String) { q = t; at = 0 }
    androidx.compose.runtime.LaunchedEffect(found) { if (found.isNotEmpty()) state.scrollToItem(found[0] + offset) }
    SmallSearchBar(q, { jump(it) }, "Jump to…", found.size, at, { go(at - 1) }, { go(at + 1) }, modifier = Modifier.background(C.bg))
}

/**
 * The app's search bar: small and simple — the text, then "n/total ▲ ▼ ✕" once something is typed. [onSearch]: a
 * search sent somewhere (Enter / the 🔍), for online searches. [count] / [at]: results and the one shown.
 */
@Composable
fun SmallSearchBar(value: String, onChange: (String) -> Unit, placeholder: String, count: Int = 0, at: Int = 0,
                   prev: () -> Unit = {}, next: () -> Unit = {}, onSearch: (() -> Unit)? = null, modifier: Modifier = Modifier,
                   onClose: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(17.dp)).background(C.card2).padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(placeholder, color = C.muted, fontSize = 13.sp, maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(value, onChange, singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = C.text, fontSize = 14.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(accent()), modifier = Modifier.fillMaxWidth(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = if (onSearch != null) androidx.compose.ui.text.input.ImeAction.Search else androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSearch?.invoke() }))
        }
        if (onSearch != null) Text("🔍", fontSize = 32.sp, modifier = Modifier.btnLook(BtnState.NORMAL).clickable { onSearch() }.padding(horizontal = 8.dp))
        // With onClose: the result count and ✕ (no arrows); ✕ which closes the search (clears it and shrinks the box back).
        if (onClose != null) { if (value.isNotEmpty() || count > 0) {
            Text(if (count == 0) "0" else "$count", color = if (count == 0) C.bad else C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            Text("✕", color = C.text, fontSize = SYM, modifier = Modifier.btnLook(BtnState.NORMAL).clickable { onClose() }.padding(horizontal = 10.dp)) } }
        else if (value.isNotEmpty() || count > 0) SearchSteps(count, at, prev, next) { onChange("") }
    }
}

/** Small "n/total ▲ ▼ ✕" controls of the lists' search bars. */
@Composable
fun SearchSteps(count: Int, at: Int, prev: () -> Unit, next: () -> Unit, clear: () -> Unit) {
    Text(if (count == 0) "0" else "${at + 1}/$count", color = if (count == 0) C.bad else C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
    // ▲ previous match (up the list), ▼ next match (down the list).
    Text("▲", color = if (count > 1) C.text else C.muted, fontSize = 30.sp, modifier = Modifier.btnLook(if (count > 1) BtnState.NORMAL else BtnState.INACTIVE).clickable(enabled = count > 1) { prev() }.padding(horizontal = 8.dp))
    Text("▼", color = if (count > 1) C.text else C.muted, fontSize = 30.sp, modifier = Modifier.btnLook(if (count > 1) BtnState.NORMAL else BtnState.INACTIVE).clickable(enabled = count > 1) { next() }.padding(horizontal = 8.dp))
    Text("✕", color = C.muted, fontSize = 32.sp, modifier = Modifier.btnLook(BtnState.NORMAL).clickable { clear() }.padding(horizontal = 8.dp))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), modifier = modifier.anchor(text).padding(top = (6 * sg()).dp, bottom = (4 * sg()).dp), color = C.muted,
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
}

/**
 * A section header with its on / off switch at the right (2026-12-15 19:03, request 317: the audio sections — Treble band,
 * Per output device, Equaliser, Between songs, ReplayGain, Player sliders). The app's own switch, as everywhere.
 */
@Composable
fun SectionTitle(text: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().anchor(text).padding(top = (6 * sg()).dp, bottom = (4 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), color = C.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
        AppSwitch(on, onChange)
    }
}

/** A section switched off: its box drawn faded (its settings kept, not applied). */
const val OFF_ALPHA = 0.45f

@Composable
fun CardBox(modifier: Modifier = Modifier, off: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    // One box per category: rounded, a lighter shade of the page, a faint accent-tinted border.
    Column(modifier.fillMaxWidth().graphicsLayer { alpha = if (off) OFF_ALPHA else 1f }.clip(RoundedCornerShape(16.dp)).background(C.card)
        .border(1.dp, accent().copy(alpha = 0.3f), RoundedCornerShape(16.dp)), content = content)
}

/** Players' background: 90 % black. */
val PLAYER_BG = Color(0xFF1A1A1A)
/** Inside a player: buttons and pills get the faint shadow. */
val LocalInPlayer = androidx.compose.runtime.staticCompositionLocalOf { false }
/** Pills inside it use the touch guard (the player's own Random / Repeat / RGain). */
val LocalGuard = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Touch guard on the players' main buttons (2026-11-28 request 39): the action happens only when the finger stayed on
 * the button at least Playback & gestures → "Touch guard" (default 120 ms) and didn't slide; a brush, a palm or a touch
 * that turns into a scroll does nothing. The same button pressed again within 0.4 s is ignored (no double actions).
 * Off (0 ms): a plain tap, as before.
 */
object TouchGuard {
    private val last = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun ms(): Int = try { App.instance.store.current.settings.touchGuardMs } catch (_: Exception) { 60 }
    fun allow(key: String): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        val prev = last[key] ?: 0L
        if (now - prev < 400) return false
        last[key] = now; return true
    }
}

/**
 * Touch guard for a whole page (settings pages and sub-pages, 2026-11-28 11:21): a touch released before the Touch guard
 * time (without a long press) is dropped before any button, switch, pill or link on the page sees it, so every control
 * there reacts after the same delay as the players' buttons. Long presses, scrolling and slider drags are unchanged.
 */
fun Modifier.pageTouchGuard(): Modifier = composed {
    val ms = TouchGuard.ms()
    if (ms <= 0) this else this.pointerInput(ms) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            while (true) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) { if (c.uptimeMillis - down.uptimeMillis < ms) c.consume(); break }
            }
        }
    }
}

fun Modifier.guardClick(key: String, enabled: Boolean = true, onLong: (() -> Unit)? = null, onClick: () -> Unit): Modifier = composed {
    val ms = TouchGuard.ms()
    val cb = androidx.compose.runtime.rememberUpdatedState(onClick)
    val lp = androidx.compose.runtime.rememberUpdatedState(onLong)
    if (!enabled) this
    else if (ms <= 0) (if (onLong != null) this.combinedClickable(onLongClick = { lp.value?.invoke() }) { if (TouchGuard.allow(key)) cb.value() }
        else this.clickable { if (TouchGuard.allow(key)) cb.value() })
    else this.semantics { this.onClick(label = null) { cb.value(); true } }.pointerInput(key, ms) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var moved = false
            var upAt = -1L
            var longDone = false
            var last = down.uptimeMillis
            while (true) {
                // A long press (0.5 s held still) acts while the finger is still down: the button's full text (16:25).
                val ev = if (lp.value != null && !longDone && !moved)
                    withTimeoutOrNull((500L - (last - down.uptimeMillis)).coerceAtLeast(1L)) { awaitPointerEvent() }
                    else awaitPointerEvent()
                if (ev == null) { longDone = true; lp.value?.invoke(); continue }
                val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                last = c.uptimeMillis
                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                if (!c.pressed) { upAt = c.uptimeMillis; if (!moved && c.position.x in 0f..size.width.toFloat() && c.position.y in 0f..size.height.toFloat()) c.consume(); break }
            }
            if (!longDone && upAt >= 0 && !moved && upAt - down.uptimeMillis >= ms && TouchGuard.allow(key)) cb.value()
        }
    }
}

/**
 * Buttons keep their text on one line (2026-11-29 16:25): it shrinks to fit, then ends with "…"; a long press on a
 * button without a helper of its own shows the whole text in a short note.
 */
fun showFullText(t: String) { ShortNote.hint(t) }

/**
 * Faint light-grey shadow 45° down-right ([offset] dp) drawn behind a control of [shape] — put it before clip().
 * Only in the players, and only when switched on in Settings.
 */
@Composable
fun Modifier.liteShadow(shape: androidx.compose.ui.graphics.Shape, offset: Float = 1f): Modifier {
    if (!UiPrefs.controlShadow || !LocalInPlayer.current) return this
    return this.drawBehind {
        val o = offset.dp.toPx()
        val outline = shape.createOutline(size, layoutDirection, this)
        // Two passes: a soft edge (1 px blur look) around the offset shape.
        translate(o + 0.5f, o + 0.5f) { drawOutline(outline, Color(0x29CDCDD2)) }
        translate(o, o) { drawOutline(outline, Color(0x3DCDCDD2)) }
    }
}

@Composable
fun Pill(
    text: String,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    /** false: shown inactive (2026-11-30 17:25) — a tap does nothing; long press still shows the whole text. */
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Scaled { PillBody(text, selected, modifier, filled, enabled, danger, onClick) }
}

@Composable
private fun PillBody(text: String, selected: Boolean, modifier: Modifier, filled: Boolean, enabled: Boolean, danger: Boolean, onClick: () -> Unit) {
    val state = when { !enabled -> BtnState.INACTIVE; filled -> BtnState.MAIN; selected -> BtnState.ACTIVE; danger -> BtnState.DANGER; else -> BtnState.NORMAL }
    val fg = btnText(state)   // selected: letters on the accent fill (305)
    val shape = RoundedCornerShape(18.dp)
    val k = btnK()
    val act = { if (enabled) onClick() }
    Box(
        modifier
            .noTaller()
            .liteShadow(shape)
            .btnLook(state, shape)
            .clip(shape)
            .then(if (LocalGuard.current) Modifier.guardClick("pill:$text", onLong = { showFullText(text) }, onClick = act)
                else Modifier.combinedClickable(onLongClick = { showFullText(text) }, onClick = act))
            .padding(horizontal = BTN_PAD_H * k, vertical = BTN_PAD_V * k),
        contentAlignment = Alignment.Center
    ) { FitText(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, minSize = 10.sp) }   // one weight in every state (2026-11-30)
}
