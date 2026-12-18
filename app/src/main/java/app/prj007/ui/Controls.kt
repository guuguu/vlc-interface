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
import androidx.compose.ui.semantics.contentDescription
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

@Composable
fun ToggleRow(label: String, hint: String = "", checked: Boolean, onChange: (Boolean) -> Unit) {
    val ex = LocalExplain.current
    Row(
        Modifier.anchor(label).fillMaxWidth().heightIn(min = (48 * sg()).dp).combinedClickable(onClick = { onChange(!checked) }, onLongClick = { ex(label, hint) })
            .padding(horizontal = 16.dp, vertical = (5 * sg()).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = C.text, fontSize = 15.sp)
            if (hint.isNotEmpty()) Text(hint, color = C.muted, fontSize = 13.sp)
        }
        AppSwitch(checked, onChange)
    }
}

/**
 * A setting that is a value (2026-11-28 10:04: "all settings as values to be sliders"): its name, line and current value
 * on top, a slider under it across the row. Long press on the name: its explanation. [shown] writes the value
 * ("10 s", "Off", "No limit"); [onChange] gets whole steps; [onFirst] runs on the first change of each visit (helpers).
 */
@Composable
fun ValueSlider(label: String, hint: String = "", shown: String, value: Int, range: IntRange, step: Int = 1,
                onFirst: () -> Unit = {}, onChange: (Int) -> Unit) {
    val ex = LocalExplain.current
    var first by remember { mutableStateOf(true) }
    Column(Modifier.anchor(label).fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { ex(label, hint) })
        .padding(horizontal = 16.dp, vertical = (6 * sg()).dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, color = C.text, fontSize = 15.sp)
                if (hint.isNotEmpty()) Text(hint, color = C.muted, fontSize = 13.sp)
            }
            Text(shown, color = accent(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
        }
        val n = ((range.last - range.first) / step).coerceAtLeast(1)
        ThinSlider(value.coerceIn(range.first, range.last).toFloat(), { v ->
            val k = (Math.round((v - range.first) / step) * step + range.first).coerceIn(range.first, range.last)
            if (k != value) { onChange(k); if (first) { first = false; onFirst() } }
        }, Modifier.fillMaxWidth(), valueRange = range.first.toFloat()..range.last.toFloat(), steps = (n - 1).coerceAtLeast(0))
    }
}

@Composable
fun ValueRow(label: String, hint: String = "", value: String, onClick: () -> Unit) {
    val ex = LocalExplain.current
    Row(
        Modifier.anchor(label).fillMaxWidth().heightIn(min = (48 * sg()).dp).combinedClickable(onClick = onClick, onLongClick = { ex(label, hint) })
            .padding(horizontal = 16.dp, vertical = (5 * sg()).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = C.text, fontSize = 15.sp)
            if (hint.isNotEmpty()) Text(hint, color = C.muted, fontSize = 13.sp)
            if (LocalShowNow.current && value.isNotBlank()) NowLine(value)
        }
        if (LocalShowNow.current && value.endsWith("▶")) Text(value, color = WIZ_GREEN, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        else Text(value, color = accent(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- text that fits (players)

/** Text that shrinks by itself to fit its lines (down to [minSize]) and uses its full size when there's room. */
@Composable
fun FitText(text: String, color: Color, fontSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier,
            fontWeight: FontWeight? = null, textAlign: androidx.compose.ui.text.style.TextAlign? = null, maxLines: Int = 2,
            lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
            overflow: androidx.compose.ui.text.style.TextOverflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
            minSize: androidx.compose.ui.unit.TextUnit = 12.sp) {
    var k by remember(text, fontSize, maxLines) { mutableStateOf(1f) }
    var ready by remember(text, fontSize, maxLines) { mutableStateOf(false) }
    val minK = (minSize.value / fontSize.value).coerceIn(0.3f, 1f)
    Text(text, color = color, fontSize = fontSize * k, lineHeight = if (lineHeight != androidx.compose.ui.unit.TextUnit.Unspecified) lineHeight * k else lineHeight,
        fontWeight = fontWeight, textAlign = textAlign, maxLines = maxLines, overflow = overflow, letterSpacing = letterSpacing,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { r -> if (r.hasVisualOverflow && k > minK) k = (k * 0.9f).coerceAtLeast(minK) else ready = true })
}

// ---------------------------------------------------------------- settings text size

/** Settings, wizard, help and helper pop-ups: all their text scaled together (main Settings page → "Text size"). */
@Composable
fun SettingsText(content: @Composable () -> Unit) {
    val pct = app.prj007.App.instance.store.state.collectAsState().value.settings.settingsTextPct.coerceIn(70, 160)
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale * pct / 100f)) { content() }
}

// ---------------------------------------------------------------- symbols on the settings pages

/** Settings pages' vertical spacing (main Settings page → "Vertical spacing"), 1 = 100 %. */
fun sg(): Float = app.prj007.App.instance.store.current.settings.settingsGapPct.coerceIn(40, 160) / 100f

/** One size for every symbol / arrow on the settings pages; usable = bright, not usable = dimmer but still clear. */
val SYM = 18.sp
val SYM_OFF = Color(0xFF8A8F98)

// ---------------------------------------------------------------- switches

/** Switch of the app: its own colours for on and off (Look); greyed only when it can't be used. */
@Composable
fun AppSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val s = app.prj007.App.instance.store.state.collectAsState().value.settings
    val on = if (s.switchOn != 0L) Color(s.switchOn) else accent(); val off = Color(s.switchOff)
    // Sized with the text next to it: follows the settings Text size (and the phone's font size), so a switch is never
    // tiny beside big text or huge beside small text. Its room on the row grows / shrinks with it.
    val k = switchK()
    Box(modifier.size((52 * k).dp, (32 * k).dp), contentAlignment = Alignment.Center) {
    androidx.compose.material3.Switch(checked, onChange, Modifier.wrapContentSize(unbounded = true).graphicsLayer { scaleX = k; scaleY = k }, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = on, uncheckedTrackColor = off, checkedBorderColor = on, uncheckedBorderColor = off,
            checkedThumbColor = Color(0xFF1A0E05), uncheckedThumbColor = Color(0xFFE8E8E8),
            disabledCheckedTrackColor = C.line, disabledUncheckedTrackColor = C.line, disabledCheckedBorderColor = C.line,
            disabledUncheckedBorderColor = C.line, disabledCheckedThumbColor = C.muted.copy(alpha = 0.6f), disabledUncheckedThumbColor = C.muted.copy(alpha = 0.6f)))
}
}

/** How big the switches are drawn: the text's size factor (settings Text size × phone font size), within limits. */
@Composable
fun switchK(): Float = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(0.7f, 1.8f) * SWITCH_BASE

/** Switches are drawn at 2/3 of Android's standard size (one third smaller), before the text-size factor. */
const val SWITCH_BASE = 2f / 3f

/** Wide, horizontally elongated switch (alarm rows): easier to hit; same colours as the other switches. */
@Composable
fun WideSwitch(checked: Boolean, height0: androidx.compose.ui.unit.Dp = 26.dp, holdMs: Long = 0L, tapNote: String = "", onChange: (Boolean) -> Unit) {
    // Follows the text size too (see AppSwitch).
    val height = height0 * switchK()
    val s = app.prj007.App.instance.store.state.collectAsState().value.settings
    val on = if (s.switchOn != 0L) Color(s.switchOn) else accent(); val off = Color(s.switchOff)
    val knob = height - 6.dp
    // With [holdMs]: switches only after the finger stays that long (it fills up meanwhile); a short tap shows [tapNote].
    val fill = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val cur by androidx.compose.runtime.rememberUpdatedState(checked)
    val change by androidx.compose.runtime.rememberUpdatedState(onChange)
    val gesture = if (holdMs <= 0L) Modifier.clickable { onChange(!checked) } else Modifier.pointerInput(holdMs) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val job = scope.launch {
                fill.snapTo(0f)
                fill.animateTo(1f, androidx.compose.animation.core.tween(holdMs.toInt(), easing = androidx.compose.animation.core.LinearEasing))
                change(!cur)
            }
            val up = waitForUpOrCancellation()
            if (job.isActive) {
                job.cancel()
                if (up != null && tapNote.isNotEmpty()) ShortNote.show(tapNote)
            }
            scope.launch { fill.snapTo(0f) }
        }
    }
    Box(Modifier.width(height * 2.8f).height(height).clip(androidx.compose.foundation.shape.RoundedCornerShape(height / 2))
        .background(if (checked) on else off).then(gesture)) {
        if (fill.value > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(fill.value).background((if (checked) off else on).copy(alpha = 0.75f)))
        Box(Modifier.fillMaxSize().padding(3.dp), contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.size(knob).clip(androidx.compose.foundation.shape.CircleShape).background(if (checked) Color(0xFF1A0E05) else Color(0xFFE8E8E8)))
        }
    }
}

/** Short, self-closing note at the bottom of the screen (how long: Look → Short pop-ups stay for). */
object ShortNote {
    var text by androidx.compose.runtime.mutableStateOf("")
    var stamp by androidx.compose.runtime.mutableLongStateOf(0L)
    /** A hint instead of a done-note: "ℹ" and the accent-free light text instead of the green ✓. */
    var hint by androidx.compose.runtime.mutableStateOf(false)
    /** A light note (subtitle sync confirmations, 2026-12-18 15:56): more see-through and 30 % of the usual time. */
    var light by androidx.compose.runtime.mutableStateOf(false)
    fun show(t: String) { text = t; hint = false; light = false; stamp = System.currentTimeMillis() }
    fun hint(t: String) { text = t; hint = true; light = false; stamp = System.currentTimeMillis() }
    /** Subtitle sync confirmations: over the picture, see-through, gone in 30 % of Look → Short pop-ups stay for (1.5 s at least). */
    fun sync(t: String) { text = t; hint = false; light = true; stamp = System.currentTimeMillis() }
}

/**
 * ⏭ on the players (2026-11-22 19:06): with a single item in the queue there is no next one — the button is greyed and a
 * tap shows "Add more items to the queue". Radio keeps its next station.
 */
object NextBtn {
    fun none(): Boolean { val s = app.prj007.App.instance.player.state.value; return s.item?.isRadio != true && s.queue.size <= 1 }
    fun tap(): Boolean { if (none()) { ShortNote.hint("Add more items to the queue"); return false }; app.prj007.App.instance.player.next(); return true }
    /** ⏮ the same way (19:09: both buttons). */
    fun tapPrev(): Boolean { if (none()) { ShortNote.hint("Add more items to the queue"); return false }; app.prj007.App.instance.player.prev(); return true }
}

@Composable
fun ShortNoteHost(modifier: Modifier) {
    val sec = app.prj007.App.instance.store.state.collectAsState().value.settings.shortPopupSec
    val t = ShortNote.text; val st = ShortNote.stamp
    val light = ShortNote.light
    androidx.compose.runtime.LaunchedEffect(st) {
        if (t.isNotEmpty()) { kotlinx.coroutines.delay(if (light) maxOf(1500L, sec * 300L) else sec * 1000L); if (ShortNote.stamp == st) ShortNote.text = "" }
    }
    if (t.isNotEmpty()) Box(modifier.padding(bottom = 90.dp, start = 24.dp, end = 24.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
        .background(if (light) Color(0x592A2E35) else Color(0xF02A2E35))
        .border(1.dp, (if (ShortNote.hint) Color(0xFF8A8F98) else WIZ_GREEN).copy(alpha = if (light) 0.5f else 1f), androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
        .clickable { ShortNote.text = "" }.padding(horizontal = 16.dp, vertical = 9.dp)) {
        // See-through: a soft dark shadow under the letters keeps them readable over the picture (request 328).
        val shade = if (light) androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(1f, 1.5f), 4f))
            else androidx.compose.ui.text.TextStyle.Default
        Text(if (ShortNote.hint) "ℹ $t" else "✓ $t", color = if (ShortNote.hint) Color(0xFFE8EAED) else WIZ_GREEN, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, style = shade)
    }
}

// ---------------------------------------------------------------- current value (setup wizard)

/** True on the setup wizard's pages: every setting shows its current value on a row underneath. */
val LocalShowNow = androidx.compose.runtime.staticCompositionLocalOf { false }

/** "Now: …" row under a setting (red when something isn't granted / set). */
@Composable
fun NowLine(text: String, bad: Boolean = false) {
    Text("Now: $text", color = if (bad) C.bad else if (text.endsWith("✓")) WIZ_GREEN else Color(0xFF8FC3E8), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
}

/** Light green of the setup wizard's ticks and forward arrows. */
val WIZ_GREEN = Color(0xFF7CFC9A)

// ---------------------------------------------------------------- explanations (long-press any setting)

/** Long-press on a setting: (title, its own short description) → an explanation pop-up (see [ExplainHost]). */
val LocalExplain = androidx.compose.runtime.staticCompositionLocalOf<(String, String) -> Unit> { { _, _ -> } }

/** Long-press on this item: its explanation. For rows that aren't ToggleRow / ValueRow (sliders, choices…). */
@Composable
fun Modifier.explain(title: String, hint: String = ""): Modifier {
    val ex = LocalExplain.current
    return this.anchor(title).combinedClickable(interactionSource = null, indication = null, onClick = {}, onLongClick = { ex(title, hint) })
}

/** Around the whole app: shows the explanation of a long-pressed setting. */
@Composable
fun ExplainHost(content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf<Pair<String, String>?>(null) }
    androidx.compose.runtime.CompositionLocalProvider(LocalExplain provides { t, h -> shown = t to h }) { content() }
    shown?.let { (t, h) ->
        HelperDialog(t, SettingHelp.text(t, h)) { shown = null }
    }
}

/** Helper pop-up: title and OK in a top bar that never scrolls; the explanation scrolls under it when long. */
@Composable
fun HelperDialog(title: String, text: String, extra: (@Composable () -> Unit)? = null, onClose: () -> Unit) {
    // Over the item pressed (2026-11-29 16:23), under it only when there's no room above.
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { SettingsText {
      SeeThroughWindow()   // every pop-up alike (2026-12-16 19:30, request 327): the app pop-up colour, nothing darkened
        Shaded {
      Box(Modifier.fillMaxSize().clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onClose)
        .dialogBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) { PressPlaced {
        androidx.compose.foundation.layout.Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 560.dp)
            .background(seeBg(), androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}) {
            Row(Modifier.fillMaxWidth().background(C.card, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                androidx.compose.foundation.layout.Box(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).background(accent())
                    .clickable(onClick = onClose).padding(horizontal = 16.dp, vertical = 7.dp)) {
                    Text("OK", color = Color(0xFF1A0E05), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
            val sc = androidx.compose.foundation.rememberScrollState()
            androidx.compose.foundation.layout.Column(Modifier.weight(1f, fill = false).scrollbar(sc).verticalScroll(sc).padding(18.dp)) {
                Text(text, color = C.muted, fontSize = 14.sp, lineHeight = 20.sp)
                extra?.invoke()
            }
        }
      } }
    }} }
}

// ---------------------------------------------------------------- thin sliders (like the players')

/** Slider of the settings pages: thin track and the players' small knob. */
/** A slider's height (30 dp; 24 dp inside a [SliderArea], 2026-11-29 18:52: slimmer rows). */
val LocalSliderH = androidx.compose.runtime.compositionLocalOf { 30f }

/**
 * One setting with a slider, in its own framed area (2026-11-29 18:50): the name (as many rows as it needs) and the value
 * on top, the slider under them across the whole width, [under] (e.g. the L / R ends) beneath it. A tap on the value
 * runs [onValue] (a reset) when given.
 */
@Composable
fun SliderArea(label: String, value: String, modifier: Modifier = Modifier, labelMod: Modifier = Modifier, onValue: (() -> Unit)? = null,
               under: (@Composable () -> Unit)? = null, slider: @Composable () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.anchor(label).fillMaxWidth().clip(shape).background(C.card2).border(0.5.dp, C.line, shape)
        .padding(start = 12.dp, end = 12.dp, top = (4 * sg()).dp, bottom = (1 * sg()).dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = C.text, fontSize = 14.sp, lineHeight = 17.sp, modifier = labelMod.weight(1f))
            Text(value, color = accent(), fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.padding(start = 8.dp).then(if (onValue != null) Modifier.clickable(onClick = onValue) else Modifier))
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalSliderH provides 24f) { slider() }
        under?.invoke()
    }
}

@Composable
fun ThinSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
               steps: Int = 0, onValueChangeFinished: (() -> Unit)? = null, enabled: Boolean = true, onHoldStill: (() -> Unit)? = null) {
    val a = accent()
    val colors = SliderDefaults.colors(thumbColor = a, activeTrackColor = a, inactiveTrackColor = C.line, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)
    // Helper pop-up only when the finger stays down without moving (never while the slider is being moved), and only
    // once per slider until the app is restarted (2026-11-21 11:39): after that, holding it still just holds it.
    val helpKey = androidx.compose.runtime.currentCompositeKeyHash
    val hold by androidx.compose.runtime.rememberUpdatedState(onHoldStill?.let { h -> { if (SliderHelpOnce.shown.add(helpKey)) h() } })
    val holdMod = if (onHoldStill == null) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val still = withTimeoutOrNull(650L) {
                while (true) {
                    val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (!c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                }
                @Suppress("UNREACHABLE_CODE") false
            }
            if (still == null) hold?.invoke()   // held 650 ms, no movement
        }
    }
    // Less empty space around it (the touch row follows "Vertical spacing").
    androidx.compose.material3.Slider(value, onValueChange, modifier.height((LocalSliderH.current * sg()).dp).then(holdMod), enabled = enabled, onValueChangeFinished = onValueChangeFinished, colors = colors, steps = steps,
        thumb = { KnobThumb(a) },
        track = { st -> SliderDefaults.Track(sliderState = st, modifier = Modifier.height(3.dp), colors = colors, enabled = enabled,
            drawStopIndicator = null, thumbTrackGapSize = 0.dp, trackInsideCornerSize = 0.dp) },
        valueRange = valueRange)
}

/** Sliders whose helper has already popped up in this run of the app (cleared only by restarting the app). */
object SliderHelpOnce { val shown: MutableSet<Int> = java.util.Collections.synchronizedSet(HashSet()) }

/** Two-handle version (frequency range…). */
@Composable
fun ThinRangeSlider(value: ClosedFloatingPointRange<Float>, onValueChange: (ClosedFloatingPointRange<Float>) -> Unit, modifier: Modifier = Modifier,
                    valueRange: ClosedFloatingPointRange<Float> = 0f..1f) {
    val a = accent()
    val colors = SliderDefaults.colors(thumbColor = a, activeTrackColor = a, inactiveTrackColor = C.line)
    androidx.compose.material3.RangeSlider(value, onValueChange, modifier, valueRange = valueRange, colors = colors,
        startThumb = { KnobThumb(a) }, endThumb = { KnobThumb(a) },
        track = { st -> SliderDefaults.Track(rangeSliderState = st, modifier = Modifier.height(3.dp), colors = colors,
            drawStopIndicator = null, thumbTrackGapSize = 0.dp, trackInsideCornerSize = 0.dp) })
}

@Composable
fun Divider() = Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF22262D)))

/** Header pill showing the current sound output; tap opens the output sheet. */
@Composable
fun OutputPill(onClick: () -> Unit) = Scaled { OutputPillBody(onClick) }

@Composable
private fun OutputPillBody(onClick: () -> Unit) {
    val devices by App.instance.output.devices.collectAsState()
    val active = devices.firstOrNull { it.active }
    val name = active?.name ?: "Sound output"
    Row(
        Modifier.widthIn(max = 180.dp).btnLook(BtnState.NORMAL, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(start = BTN_PAD_H, end = 6.dp, top = BTN_PAD_V, bottom = BTN_PAD_V),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            when (active?.kind) { OutputKind.BLUETOOTH -> "BT"; OutputKind.SPEAKER -> "🔈"; else -> "🎧" },
            color = accent(), fontSize = 14.sp
        )
        Text(name, color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false))
        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = C.muted)
    }
}

/**
 * The spatializer's button in the players' header, left of the output (request 349, mock-up 2026-12-18 12:10): ↔ filled
 * in the accent colour when on for the output in use, plain when off; tap = on / off for that output (kept for it, as its
 * card's switch); long press = Settings → Audio opened at that output's card. Touch guard as the players' buttons.
 */
@Composable
fun SpatialButton(nav: Navigator, tint: Color = C.text) = Scaled {
    val devices by App.instance.output.devices.collectAsState()
    val st by App.instance.store.state.collectAsState()
    val name = devices.firstOrNull { it.active }?.name ?: ""
    val on = name.isNotEmpty() && (st.deviceSpatial[name] ?: 0) > 0
    val shape = CircleShape
    Box(Modifier.size(36.dp).btnLook(if (on) BtnState.ACTIVE else BtnState.NORMAL, shape).clip(shape)
        .guardClick("spatial", onLong = {
            if (name.isEmpty()) return@guardClick
            SettingsAnchor.go("audio", "Output: $name", null); nav.go(Screen.SettingsGroup("audio"))
        }) {
            if (name.isEmpty()) { ShortNote.hint("No sound output known yet"); return@guardClick }
            app.prj007.player.SpatialSettings.setOn(name, !on)
            ShortNote.hint("Spatializer " + (if (!on) "on" else "off") + " · $name")
        }.semantics { contentDescription = "Spatializer" }, contentAlignment = Alignment.Center) {
        Text("↔", color = if (on) onAccent(accent()) else tint, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Badge(text: String, good: Boolean) {
    Box(Modifier.size(22.dp).clip(CircleShape).background(if (good) Color(0xFF1E3A27) else Color(0xFF3A2222)), contentAlignment = Alignment.Center) {
        Text(text, color = if (good) C.ok else C.bad, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun RowScope.Grow() = Spacer(Modifier.weight(1f))

fun ago(t: Long): String {
    if (t <= 0) return "never scanned"
    val d = (System.currentTimeMillis() - t) / 1000
    return when {
        d < 3600 -> "scanned just now"
        d < 86400 -> "scanned today"
        d < 86400 * 7 -> "scanned ${d / 86400} d ago"
        else -> "scanned ${d / (86400 * 7)} wk ago"
    }
}



// ---------- button size (Settings → Look → Button size) ----------
