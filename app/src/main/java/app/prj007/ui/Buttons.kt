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

/** Scale for every symbol button and its tap area (0.75 = 25 % smaller than standard). */
val LocalBtnScale = androidx.compose.runtime.staticCompositionLocalOf { 0.75f }

@Composable
fun btnScale(): Float = LocalBtnScale.current

private val LocalScaled = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * Draws its content at the Button size setting: size, tap area, padding and the writing on it, all together,
 * so every button and menu item in the app looks the same. Nested buttons are scaled once only.
 */
@Composable
fun Scaled(content: @Composable () -> Unit) {
    if (LocalScaled.current) { content(); return }
    val k = btnScale()
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * k, d.fontScale),
        LocalScaled provides true,
    ) { content() }
}

/** Symbol button (replaces IconButton). */
@Composable
fun SymButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, size: androidx.compose.ui.unit.Dp = 48.dp,
              state: BtnState = BtnState.NORMAL, plain: Boolean = false, onLongClick: (() -> Unit)? = null, content: @Composable () -> Unit) = Scaled {
    // A round body behind the symbol (2026-11-30 17:25), smaller than the touch area and with the screen; the touch
    // area stays as large as set.
    val st = if (!enabled) BtnState.INACTIVE else state
    val ring = (size * 0.74f * btnK()).coerceAtMost(size)
    // A long press, where given (2026-12-14: the helper of a settings page's ↑ / ↓).
    val click = if (onLongClick != null) Modifier.combinedClickable(enabled = enabled, onLongClick = onLongClick, onClick = onClick)
        else Modifier.clickable(enabled = enabled, onClick = onClick)
    Box(modifier.size(size).clip(CircleShape).then(click), contentAlignment = Alignment.Center) {
        // plain: just the symbol, where asked (2026-11-30 20:02: the ⋮ of a playlist's items).
        if (!plain) Box(Modifier.size(ring).btnLook(st, CircleShape))
        content()
    }
}

/** Material symbol at the Button size setting. */
@Composable
fun SymIcon(imageVector: androidx.compose.ui.graphics.vector.ImageVector, contentDescription: String?, modifier: Modifier = Modifier,
            tint: Color = androidx.compose.material3.LocalContentColor.current) = Scaled {
    androidx.compose.material3.Icon(imageVector, contentDescription, modifier.size(24.dp), tint = tint)
}

// Material buttons, menu items and ticks at the Button size setting (same look everywhere).
@Composable
fun STextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                colors: androidx.compose.material3.ButtonColors = androidx.compose.material3.ButtonDefaults.textButtonColors(),
                danger: Boolean = false,
                content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Scaled {
    TextHugButton(onClick, modifier, enabled, colors, null, content, if (danger) BtnState.DANGER else BtnState.NORMAL)
}

/**
 * Content that always fits the room it's given, never scrolled (2026-11-30 16:54, alarm screen): laid out as it wants;
 * when taller than the room it's drawn smaller — all of it, every button, and touches go where they're seen — and
 * centred. Re-laid out at the matching width, so it still uses the full width when made smaller.
 */
@Composable
fun FitScale(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { ms, cs ->
        val w = cs.maxWidth; val h = cs.maxHeight
        val free = cs.copy(minWidth = 0, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
        var ps = ms.map { it.measure(free) }
        var k = 1f
        val tall = ps.maxOfOrNull { it.height } ?: 0
        if (h != androidx.compose.ui.unit.Constraints.Infinity && tall > h && tall > 0) {
            k = h.toFloat() / tall
            if (w != androidx.compose.ui.unit.Constraints.Infinity) {
                val wide = (w / k).toInt()
                ps = ms.map { it.measure(free.copy(maxWidth = wide)) }
                val t2 = ps.maxOfOrNull { it.height } ?: 0
                if (t2 > 0) k = minOf(1f, h.toFloat() / t2)
            }
        }
        val lw = if (w != androidx.compose.ui.unit.Constraints.Infinity) w else ((ps.maxOfOrNull { it.width } ?: 0) * k).toInt()
        val lh = if (h != androidx.compose.ui.unit.Constraints.Infinity) h else ((ps.maxOfOrNull { it.height } ?: 0) * k).toInt()
        layout(lw, lh) {
            ps.forEach { p ->
                // Scaled around its centre, then centred in the room.
                p.placeWithLayer((lw - p.width) / 2, (lh - p.height) / 2) { scaleX = k; scaleY = k }
            }
        }
    }
}

/**
 * A list inside a pop-up window (2026-11-30 16:43): never taller than part of the screen, and it scrolls when longer
 * (playlists to add to, devices, results …) — every entry can be reached. Not for windows that already scroll their text.
 */
fun Modifier.dialogList(part: Float = 0.5f): Modifier = composed {
    val h = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    this.heightIn(max = (h * part).dp).vScroll()
}

/**
 * One line for a button's content (2026-11-29 16:25): the content is measured as wide as it wants (so its text never
 * wraps) and, when that's wider than the room, drawn scaled down to fit — the whole text stays readable on one row.
 */
fun Modifier.oneLine(): Modifier = this.layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
    val w = if (c.hasBoundedWidth) minOf(p.width, c.maxWidth) else p.width
    val k = if (p.width > w && p.width > 0) w.toFloat() / p.width else 1f
    val h = (p.height * k).toInt().coerceAtLeast(c.minHeight)
    layout(maxOf(w, c.minWidth), h) {
        if (k < 1f) p.placeWithLayer(0, ((h - p.height) / 2)) { scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
        else p.place((maxOf(w, c.minWidth) - p.width) / 2, (h - p.height) / 2)
    }
}

/**
 * The app's text buttons (2026-11-29 16:19): as tall as their text plus [BTN_PAD_V] — Android's own buttons are at least
 * 40 dp with more padding, which made them taller than the text next to them. Same colours as Android's.
 */
@Composable
private fun TextHugButton(onClick: () -> Unit, modifier: Modifier, enabled: Boolean, colors: androidx.compose.material3.ButtonColors,
                          border: androidx.compose.foundation.BorderStroke?, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
                          state: BtnState = BtnState.NORMAL) {
    val shape = RoundedCornerShape(16.dp)
    // Every text button has the app's button body (2026-11-30 17:25); inactive when it can't be pressed.
    val st = if (!enabled) BtnState.INACTIVE else state
    // A label without its own colour is in the app's main colour (2026-11-30 17:34), like OK / Create everywhere.
    val fg = if (st == BtnState.MAIN || st == BtnState.INACTIVE || st == BtnState.DANGER) btnText(st) else accent()
    val k = btnK()
    Row(modifier.noTaller().btnLook(st, shape).clip(shape)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = BTN_PAD_H * k, vertical = BTN_PAD_V * k)
        .oneLine(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides fg,
            androidx.compose.material3.LocalTextStyle provides androidx.compose.material3.MaterialTheme.typography.labelLarge) { content() }
    }
}

@Composable
fun SButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
            colors: androidx.compose.material3.ButtonColors = androidx.compose.material3.ButtonDefaults.buttonColors(),
            content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Scaled {
    TextHugButton(onClick, modifier, enabled, colors, null, content, BtnState.MAIN)
}

@Composable
fun SOutlinedButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                    colors: androidx.compose.material3.ButtonColors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(),
                    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) = Scaled {
    TextHugButton(onClick, modifier, enabled, colors, androidx.compose.foundation.BorderStroke(1.dp, C.line), content)
}

@Composable
fun SMenuItem(text: @Composable () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
              leadingIcon: (@Composable () -> Unit)? = null, trailingIcon: (@Composable () -> Unit)? = null) = Scaled {
    // Menu text size from Settings; long entries wrap onto more lines instead of being cut.
    val sp = UiPrefs.menuFontSp
    // Own row (Android's menu rows are at least 48 dp high): rows as close as set in Settings (menu row spacing).
    val fit = LocalMenuFit.current
    val gap = fit?.second ?: UiPrefs.menuGapDp
    val rowMin = fit?.first ?: UiPrefs.menuRowDp
    Row(modifier.fillMaxWidth().widthIn(min = 112.dp).clickable(enabled = enabled, onClick = onClick).pointerInput(Unit) {
        // Long-press (no click afterwards): show the menu text size choice in this menu.
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var done = false
                while (!done) {
                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    done = c == null || !c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop
                }
                true
            }
            val long = ended == null
            if (long) {
                UiPrefs.sizePick = true
                // Swallow the rest of the touch so the entry is not also chosen.
                while (true) {
                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    ev.changes.forEach { it.consume() }
                    if (ev.changes.none { it.pressed }) break
                }
            }
        }
    }.heightIn(min = rowMin.dp).padding(horizontal = 16.dp, vertical = gap.dp), verticalAlignment = Alignment.CenterVertically) {
        leadingIcon?.let { it(); androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp)) }
        Box(Modifier.weight(1f)) {
            androidx.compose.material3.ProvideTextStyle(androidx.compose.material3.LocalTextStyle.current.copy(fontSize = sp.sp, lineHeight = (sp + 4).sp,
                fontFamily = UiPrefs.faceOf(UiPrefs.menuFace),
                color = if (enabled) C.text else C.muted)) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides (if (enabled) C.text else C.muted)) { text() }
            }
        }
        trailingIcon?.let { androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp)); it() }
    }
}

@Composable
fun SCheckbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) = Scaled {
    androidx.compose.material3.Checkbox(checked, onCheckedChange, modifier, enabled)
}

@Composable
fun SRadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) = Scaled {
    androidx.compose.material3.RadioButton(selected, onClick, modifier, enabled)
}

/**
 * A row of buttons that never overlaps or runs off screen: measured at the chosen Button size first;
 * if it doesn't fit the space it gets, the buttons inside are drawn smaller until it does.
 */
@Composable
fun AutoFitRow(modifier: Modifier = Modifier, spacing: androidx.compose.ui.unit.Dp = 6.dp, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val k = btnScale()
    androidx.compose.ui.layout.SubcomposeLayout(modifier) { c ->
        fun row(f: Float, slot: Any, measureOnly: Boolean = true) = subcompose(slot) {
            androidx.compose.runtime.CompositionLocalProvider(LocalBtnScale provides f, LocalMeasureOnly provides measureOnly) {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing),
                    verticalAlignment = Alignment.CenterVertically, content = content)
            }
        }
        var f = k
        var placeables = row(f, 0).map { it.measure(androidx.compose.ui.unit.Constraints()) }
        var shrunk = false
        if (c.hasBoundedWidth) {
            // Shrink in up to 4 steps (text that doesn't scale makes it not exactly proportional).
            for (step in 1..4) {
                val w = placeables.maxOf { it.width }
                if (w <= c.maxWidth) break
                f = (f * c.maxWidth / w * 0.97f).coerceAtLeast(0.3f)
                placeables = row(f, step).map { it.measure(androidx.compose.ui.unit.Constraints()) }
                shrunk = true
            }
        }
        // The row that is shown: menus and pop-ups inside it open only from this one (not from the trial layouts).
        placeables = row(f, "shown", measureOnly = false).map { it.measure(androidx.compose.ui.unit.Constraints()) }
        val w = placeables.maxOf { it.width }.coerceAtMost(if (c.hasBoundedWidth) c.maxWidth else Int.MAX_VALUE)
        val h = placeables.maxOf { it.height }
        layout(w, h) { placeables.forEach { it.placeRelative(0, (h - it.height) / 2) } }
    }
}


/** True inside the trial layouts of [AutoFitRow]: nothing pops up from there. */
val LocalMeasureOnly = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * A horizontal row that always fits the screen width (2026-11-21 15:56): laid out with [arrangement] when its items fit;
 * when they don't, the whole row is shrunk evenly (items, text and tap areas together) to exactly the width, so items
 * never overlap and never go past the edge of the display.
 */
@Composable
fun FitRow(modifier: Modifier = Modifier, arrangement: androidx.compose.foundation.layout.Arrangement.Horizontal = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
           minGap: androidx.compose.ui.unit.Dp = 4.dp, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    androidx.compose.ui.layout.SubcomposeLayout(modifier) { c ->
        val natural = subcompose("measure") {
            androidx.compose.runtime.CompositionLocalProvider(LocalMeasureOnly provides true) {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(minGap),
                    verticalAlignment = Alignment.CenterVertically, content = content)
            }
        }.map { it.measure(androidx.compose.ui.unit.Constraints()) }
        val natW = natural.maxOfOrNull { it.width } ?: 0
        if (!c.hasBoundedWidth || natW <= c.maxWidth) {
            val shown = subcompose("shown") {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = arrangement,
                    verticalAlignment = Alignment.CenterVertically, content = content)
            }.map { it.measure(c.copy(minWidth = if (c.hasBoundedWidth) c.maxWidth else 0, minHeight = 0)) }
            val w = shown.maxOfOrNull { it.width } ?: 0; val h = shown.maxOfOrNull { it.height } ?: 0
            layout(w, h) { shown.forEach { it.place(0, 0) } }
        } else {
            val sc = c.maxWidth.toFloat() / natW
            val shown = subcompose("shown") {
                androidx.compose.foundation.layout.Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(minGap),
                    verticalAlignment = Alignment.CenterVertically, content = content)
            }.map { it.measure(androidx.compose.ui.unit.Constraints()) }
            val h = ((shown.maxOfOrNull { it.height } ?: 0) * sc).toInt()
            layout(c.maxWidth, h) {
                shown.forEach { it.placeWithLayer(0, 0) { scaleX = sc; scaleY = sc; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f) } }
            }
        }
    }
}

/**
 * Sideways fit (2026-11-28 15:05): row height and spacing the menu's entries use instead of the settings (null = as set).
 * With the phone sideways the screen is short: when fewer than 6 entries would fit at the chosen row height and spacing,
 * the rows shrink toward Auto height and smaller spacing until 6 fit (or Auto / none is reached). Text size and font stay.
 */
val LocalMenuFit = androidx.compose.runtime.compositionLocalOf<Pair<Int, Int>?> { null }

/** Every menu and submenu starts with "‹ Back", which closes it and returns to the page. */
@Composable
fun SDropdownMenu(expanded: Boolean, onDismissRequest: () -> Unit, modifier: Modifier = Modifier,
                  content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    if (LocalMeasureOnly.current) return
    // A menu never sits over the keyboard: the keyboard is put away when it opens.
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    if (expanded) androidx.compose.runtime.LaunchedEffect(Unit) { kb?.hide() }
    // Never over the status bar or the navigation / gesture bar: at most the space between them (the menu scrolls),
    // and Android's menu keeps 48 dp from the screen's top and bottom edges, beyond those bars.
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val bars = androidx.compose.foundation.layout.WindowInsets.Companion.systemBars
    val freeH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp -
        with(dens) { (bars.getTop(dens) + bars.getBottom(dens)).toDp() } - 104.dp
    // The menu grows with its entries (15:00): as wide as the longest entry needs at the chosen text size and font, up to
    // the screen's width less a margin (entries wrap only beyond that); as tall as they need up to the free height (then it scrolls).
    val maxW = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp - 32).coerceAtLeast(200).dp
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val fit: Pair<Int, Int>? = if (!landscape) null else {
        val avail = freeH.value.coerceAtLeast(160f)
        val textH = (UiPrefs.menuSp + 4) * androidx.compose.ui.platform.LocalDensity.current.fontScale
        fun entryH(row: Int, g: Int) = maxOf(row.toFloat(), textH + 2 * g)
        var row = UiPrefs.menuRowDp; var g = UiPrefs.menuGapDp
        if (avail / entryH(row, g) >= 6f) null else {
            row = 0                                                       // first: Auto height
            while (g > 0 && avail / entryH(row, g) < 6f) g--              // then: less spacing, down to none
            row to g
        }
    }
    // Over the item pressed (2026-11-29 16:23): the menu opens above it; under it only when there's no room above.
    if (!expanded) { UiPrefs.sizePick = false; return }
    val gapPx = with(dens) { 4.dp.roundToPx() }
    val edgePx = with(dens) { (bars.getTop(dens) + 8.dp.roundToPx()) } to with(dens) { (bars.getBottom(dens) + 8.dp.roundToPx()) }
    val press = remember { if (LastPress.fresh()) LastPress.x to LastPress.y else null }
    val view = androidx.compose.ui.platform.LocalView.current
    val provider = remember(press, edgePx) { AboveItemPosition(gapPx, edgePx.first, edgePx.second, press, view) }
    androidx.compose.ui.window.Popup(popupPositionProvider = provider, onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)) {
      val shape = RoundedCornerShape(4.dp)
      androidx.compose.foundation.layout.Column(modifier.widthIn(min = 112.dp, max = maxW).heightIn(max = freeH.coerceAtLeast(160.dp))
        .clip(shape).background(C.menu).border(0.5.dp, C.line, shape).padding(vertical = 8.dp)
        .width(androidx.compose.foundation.layout.IntrinsicSize.Max).vScroll()) {
        if (!expanded) UiPrefs.sizePick = false
        if (UiPrefs.sizePick) {
            // Quick menu text size check (same setting as in Settings); the menu stays open to see the result.
            androidx.compose.foundation.layout.Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                UiPrefs.menuSizes.forEach { (k, l) ->
                    val sz = UiPrefs.spOf(k)
                    Pill(l, selected = UiPrefs.menuSp == sz, filled = UiPrefs.menuSp == sz) {
                        App.instance.store.update { it.copy(settings = it.settings.copy(menuTextSp = sz)) }
                    }
                }
                Text("✓", color = C.text, fontSize = 20.sp, modifier = Modifier.btnLook(BtnState.NORMAL).clickable { UiPrefs.sizePick = false }.padding(horizontal = 8.dp))
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalMenuFit provides fit) {
            SMenuItem(text = { Text("‹  Back", color = C.muted) }, onClick = onDismissRequest)
            content()
        }
      }
    }
}

/**
 * A menu's place (2026-11-29 16:23): above the item it belongs to, its left edge at the item's (kept on screen); under
 * it only when there's no room above; neither: as far up as fits. When the menu belongs to a whole page or list (its
 * anchor taller than a third of the screen), the touch that opened it stands for the item.
 */
private class AboveItemPosition(val gap: Int, val top: Int, val bottom: Int, val press: Pair<Float, Float>?, val view: android.view.View) :
    androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(anchorBounds: androidx.compose.ui.unit.IntRect, windowSize: androidx.compose.ui.unit.IntSize,
                                   layoutDirection: androidx.compose.ui.unit.LayoutDirection, popupContentSize: androidx.compose.ui.unit.IntSize): androidx.compose.ui.unit.IntOffset {
        var a = anchorBounds
        if (press != null && a.height > windowSize.height / 3) {
            val loc = IntArray(2); view.getLocationOnScreen(loc)
            val px = (press.first - loc[0]).toInt(); val py = (press.second - loc[1]).toInt()
            a = androidx.compose.ui.unit.IntRect(px, py - 24, px, py + 24)
        }
        val w = popupContentSize.width; val h = popupContentSize.height
        val x = a.left.coerceIn(8, maxOf(8, windowSize.width - w - 8))
        val above = a.top - gap - h
        val below = a.bottom + gap
        val y = when {
            above >= top -> above
            below + h <= windowSize.height - bottom -> below
            else -> top.coerceAtMost(maxOf(0, windowSize.height - bottom - h))
        }
        return androidx.compose.ui.unit.IntOffset(x, y)
    }
}
