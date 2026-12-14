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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.player.OutputKind
import androidx.compose.material.icons.automirrored.filled.ArrowBack

/**
 * Full-width tile buttons (2026-11-29 15:20 / 15:24): equal tiles across the row, each with a thin frame; the one that's on
 * is tinted and framed in the accent colour.
 */
/**
 * Buttons everywhere (2026-11-29 16:19): as tall as their text plus a small padding — [BTN_PAD_V] above and under,
 * [BTN_PAD_H] at the sides — the same in every section, on the players and on every page.
 */
val BTN_PAD_V = 6.dp
val BTN_PAD_H = 12.dp

/**
 * What a button shows (2026-11-30 17:25, mock-up approved): every button has a body, so it's never mistaken for text.
 * NORMAL can be pressed (off) · ACTIVE on / chosen now · MAIN the one main action · DANGER deletes or removes ·
 * INACTIVE can't be pressed now.
 */
/** ACTIVE = the selected one (filled in the accent colour since 305); TINT = marked but not chosen (a status, a changed band …). */
enum class BtnState { NORMAL, ACTIVE, MAIN, DANGER, INACTIVE, TINT }

object BtnLook {
    val fill = Color(0xFF22262E)
    val edge = Color(0xFF5A606B)
    val shine = Color(0x1AFFFFFF)
    val dangerEdge = Color(0xFFE5534B)
    val offEdge = Color(0xFF3E434C)
    val offText = Color(0x73A3A8B1)
}

/**
 * Buttons follow the screen (2026-11-30 17:26): on a narrow screen (or a low resolution) the space inside and between
 * buttons gets smaller, never bigger than set; the text shrinks to fit one line on its own.
 */
@Composable
fun btnK(): Float = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp / 400f).coerceIn(0.72f, 1f)

/**
 * A button's body: its fill, a very thin edge (half a dp, never under one pixel, so it never vanishes) and a faint
 * shine along the top. Drawn behind the content, not clipped. Dashed edge when inactive.
 */
fun Modifier.btnLook(state: BtnState = BtnState.NORMAL, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp)): Modifier = composed {
    val a = accent()
    val (bg, edge) = when (state) {
        BtnState.NORMAL -> BtnLook.fill to BtnLook.edge
        // The selected one (2026-12-14 16:08, request 305, mock-up A): filled in the accent colour — seen at a glance.
        BtnState.ACTIVE -> a to a
        BtnState.TINT -> a.copy(alpha = 0.12f) to a
        BtnState.MAIN -> a to a
        BtnState.DANGER -> BtnLook.fill to BtnLook.dangerEdge
        BtnState.INACTIVE -> Color.Transparent to BtnLook.offEdge
    }
    val press = if (state == BtnState.INACTIVE) null else rememberPress()
    (if (press != null) this.pressInput(press) else this).drawWithContent {
        val hair = maxOf(1f, 0.5.dp.toPx())
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, bg)
        if (state == BtnState.NORMAL || state == BtnState.DANGER) {
            val r = minOf(size.height / 2, 14.dp.toPx())
            drawLine(BtnLook.shine, Offset(r, hair), Offset(size.width - r, hair), strokeWidth = hair)
        }
        // The edge just inside the body, so a clip on the button never halves it.
        val inner = shape.createOutline(androidx.compose.ui.geometry.Size(size.width - hair, size.height - hair), layoutDirection, this)
        translate(hair / 2, hair / 2) { drawOutline(inner, edge, style = androidx.compose.ui.graphics.drawscope.Stroke(width = hair,
            pathEffect = if (state == BtnState.INACTIVE) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())) else null)) }
        drawContent()
        if (press != null) drawPressFlash(outline, press.k.value)
    }
}

// ---------------------------------------------------------------- press flash (request 306)

/**
 * 2026-12-14 16:11 (request 306: "animation with inversion of the colours on any button when pressed as to see it's
 * actioning"): while a button is held its colours turn inverted (body, edge, letters, symbol — everything in it), and
 * fade back once let go. A quick tap still shows the whole flash (in 70 ms, back in 260 ms); a finger that moves away
 * to scroll cancels it at once. Watched without taking the touch, so every button works as before.
 */
class PressAnim(val k: androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>) {
    var down by mutableStateOf(false)
    var cancel by mutableStateOf(false)
    var gen by androidx.compose.runtime.mutableIntStateOf(0)
}

@androidx.compose.runtime.Composable
fun rememberPress(): PressAnim {
    val p = remember { PressAnim(androidx.compose.animation.core.Animatable(0f)) }
    LaunchedEffect(p.gen) {
        if (p.gen == 0) return@LaunchedEffect
        when {
            p.cancel -> p.k.animateTo(0f, androidx.compose.animation.core.tween(120))
            p.down -> p.k.animateTo(1f, androidx.compose.animation.core.tween(70))
            else -> {   // let go: the flash is shown whole even after a very quick tap, then fades back
                if (p.k.value < 1f) p.k.animateTo(1f, androidx.compose.animation.core.tween(70))
                p.k.animateTo(0f, androidx.compose.animation.core.tween(260))
            }
        }
    }
    return p
}

/** Watches the touches on this element without taking them (the button's own click works as before). */
fun Modifier.pressInput(p: PressAnim): Modifier = this.pointerInput(p) {
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
        p.cancel = false; p.down = true; p.gen++
        val slop = viewConfiguration.touchSlop
        var moved = false
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val c = e.changes.firstOrNull { it.id == first.id } ?: break
            if (!moved && (c.position - first.position).getDistance() > slop) { moved = true; p.cancel = true; p.down = false; p.gen++ }
            if (!c.pressed) break
        }
        if (!moved) { p.down = false; p.gen++ }
    }
}

/** The press flash for a button drawn its own way (not with [btnLook]): put it after its fill and edge. */
fun Modifier.pressFlash(shape: androidx.compose.ui.graphics.Shape): Modifier = composed {
    val press = rememberPress()
    this.pressInput(press).drawWithContent { drawContent(); drawPressFlash(shape.createOutline(size, layoutDirection, this), press.k.value) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPressFlash(outline: androidx.compose.ui.graphics.Outline, k: Float) {
    if (k <= 0.001f) return
    drawOutline(outline, Color.White, alpha = k, blendMode = androidx.compose.ui.graphics.BlendMode.Difference)
}

/** A very thin edge (half a dp, never under one pixel) for buttons that keep their own fill (players, over the video); they flash when pressed too (306). */
fun Modifier.hairEdge(color: Color, shape: androidx.compose.ui.graphics.Shape): Modifier = composed {
    val press = rememberPress()
    this.pressInput(press).drawWithContent {
        val hair = maxOf(1f, 0.5.dp.toPx())
        // Drawn just inside the edge, so a clip on the button never halves it.
        val inner = shape.createOutline(androidx.compose.ui.geometry.Size(size.width - hair, size.height - hair), layoutDirection, this)
        translate(hair / 2, hair / 2) { drawOutline(inner, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = hair)) }
        drawContent()
        drawPressFlash(shape.createOutline(size, layoutDirection, this), press.k.value)
    }
}

/**
 * A button is never made taller than its text and small padding (2026-11-30 20:19), whatever the row or column around it
 * asks (a tall neighbour, a stretched row): it keeps its height and sits centred in the room.
 */
fun Modifier.noTaller(): Modifier = this.then(Modifier.wrapContentHeight(Alignment.CenterVertically))

/** The text colour that goes with a button state (the content's own colour wins when it sets one). */
@Composable
fun btnText(state: BtnState): Color = when (state) {
    BtnState.MAIN, BtnState.ACTIVE -> onAccent(accent()); BtnState.TINT -> accent(); BtnState.DANGER -> C.bad
    BtnState.INACTIVE -> BtnLook.offText; else -> C.text
}
/**
 * Letters on the accent colour (305): dark on a light accent, white on a dark one — readable whichever accent is chosen.
 */
fun onAccent(a: Color): Color = if (a.luminance() > 0.40f) Color(0xFF0B1A1A) else Color.White

/** One text size for every tile in the app; a row of tiles shrinks it together when a label doesn't fit. */
val TILE_SP = 15f

/** Tiles in one row share one text size (the largest that fits every label), so the row stays uniform. */
class TileGroup { val sizes = androidx.compose.runtime.mutableStateMapOf<Any, Float>() }
val LocalTileGroup = androidx.compose.runtime.staticCompositionLocalOf<TileGroup?> { null }

/** A row of tiles: equal spacing, one shared text size, every tile as tall as that text plus the small padding. */
@Composable
fun TileRow(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val g = remember { TileGroup() }
    androidx.compose.runtime.CompositionLocalProvider(LocalTileGroup provides g) {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, content = content)
    }
}

@Composable
fun Tile(label: String, modifier: Modifier = Modifier, selected: Boolean = false,
         color: Color = C.text, guard: String? = null, alt: List<String> = emptyList(), enabled: Boolean = true, onClick: () -> Unit) {
    val a = accent()
    val shape = RoundedCornerShape(12.dp)
    val act = { if (enabled) onClick() }
    val click = if (guard != null) Modifier.guardClick(guard, onLong = { showFullText(label) }, onClick = act)
        else Modifier.combinedClickable(onLongClick = { showFullText(label) }, onClick = act)
    val st = when { !enabled -> BtnState.INACTIVE; selected -> BtnState.ACTIVE; else -> BtnState.NORMAL }
    val group = LocalTileGroup.current
    val me = remember { Any() }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.noTaller().btnLook(st, shape).clip(shape).then(click), contentAlignment = Alignment.Center) {
        // The largest size up to TILE_SP that fits the tile's width (measured bold, so selecting never changes it).
        val avail = constraints.maxWidth - with(density) { (2 * 8).dp.roundToPx() }
        // Sized for the longest label the tile can show ([alt], 2026-11-30 15:33): switching state (RGain: Off …) never
        // changes the size of the row's tiles.
        val fit = remember(label, alt, avail, density) {
            var sp = TILE_SP
            val all = (alt + label).distinct()
            while (sp > 9f && all.any { l -> measurer.measure(l, androidx.compose.ui.text.TextStyle(fontSize = sp.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1).size.width > avail }) sp -= 0.5f
            sp
        }
        if (group != null) {
            androidx.compose.runtime.SideEffect { if (group.sizes[me] != fit) group.sizes[me] = fit }
            androidx.compose.runtime.DisposableEffect(group) { onDispose { group.sizes.remove(me) } }
        }
        val sp = group?.sizes?.values?.minOrNull()?.coerceAtMost(fit) ?: fit
        Text(label, color = if (!enabled) BtnLook.offText else if (selected) onAccent(a) else color, fontSize = sp.sp, lineHeight = (sp * 1.2f).sp, maxLines = 1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = BTN_PAD_V))
    }
}

/** How long a short pop-up stays: Look → "Short pop-ups stay for" — every short pop-up of the app follows it (2026-11-30). */
fun shortPopupMs(): Long = try { app.prj007.App.instance.store.current.settings.shortPopupSec.coerceIn(1, 20) * 1000L } catch (_: Throwable) { 3000L }

/**
 * The note after adding to a list (2026-11-30 17:48): what was added, and only "duplicates weren't added" about the rest.
 * [added] of [asked] went in; [where] e.g. "the queue".
 */
fun addedNote(added: Int, asked: Int, where: String, what: String = "") {
    val head = listOf("$added", what, "added to $where").filter { it.isNotEmpty() }.joinToString(" ")
    // With the number of duplicates left out (2026-11-30 17:49).
    val d = (asked - added).coerceAtLeast(0)
    val dups = "$d duplicate${if (d == 1) "" else "s"} not added"
    ShortNote.show(when {
        added <= 0 -> dups.replaceFirstChar { it.uppercase() }
        d > 0 -> "$head · $dups"
        else -> head
    })
}
