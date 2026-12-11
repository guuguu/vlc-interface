package app.prj007.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.data.DeviceEq
import app.prj007.player.EqBands
import app.prj007.player.EqNoise
import app.prj007.player.UserEqTarget
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/*
 * Equaliser calibration (request 262, 2026-12-11 22:40): one equaliser per output device, set by ear with a test noise.
 * Settings page (Settings → Audio → Equaliser) and the calibration page (band by band). Layout rules kept on both pages:
 * every row spans the same width inside its card (16 dp in), buttons of a row share it equally and have one height,
 * values are right-aligned in the same column, the graphs' scales line up with their grid.
 */

/** Right side of the curve (left = the accent colour). */
private val EQ_RIGHT = Color(0xFF7FB7FF)
private val BTN_H = 44.dp

/** Calibration values not saved yet, per device: kept while moving between pages until saved or discarded. */
object EqDraft {
    val drafts = mutableStateMapOf<String, DeviceEq>()
}

/** Output devices known: connected ones first, then every device with sound settings or an equaliser. */
@Composable
private fun eqDeviceNames(): Pair<List<String>, String> {
    val st by App.instance.store.state.collectAsState()
    val devices by App.instance.output.devices.collectAsState()
    val active = devices.firstOrNull { it.active }?.name ?: ""
    val names = (listOfNotNull(active.ifBlank { null }) + devices.filter { it.connected }.map { it.name } + st.deviceEq.keys +
        st.devicePreamp.keys + st.deviceBalance.keys + st.deviceTreble.keys + st.deviceLoud.keys).filter { it.isNotBlank() }.distinct()
    return names to active
}

private fun dbText(v: Float): String = when {
    abs(v) < 0.05f -> "0.0 dB"
    else -> String.format(java.util.Locale.US, "%+.1f dB", v).replace("-", "−")
}
private fun balText(v: Float): String = when {
    abs(v) < 0.05f -> "Centre"
    v < 0f -> String.format(java.util.Locale.US, "L %.1f dB", -v)
    else -> String.format(java.util.Locale.US, "R %.1f dB", v)
}

/** The equaliser with [n] bands, values carried over (in steps) from the old count. */
private fun DeviceEq.withBands(n: Int): DeviceEq =
    if (n == bands) this else copy(bands = n, gains = EqBands.resample(List(bands) { gain(it) }, n), bal = EqBands.resample(List(bands) { balance(it) }, n))

private fun saveEq(device: String, eq: DeviceEq) {
    App.instance.store.update { it.copy(deviceEq = it.deviceEq + (device to eq)) }
    App.instance.player.applySoundChain()
}

/** One button: fixed height, the text on one line (shrunk if needed), centred; in a row they share the width. */
@Composable
private fun EqBtn(text: String, modifier: Modifier = Modifier, state: BtnState = BtnState.NORMAL, enabled: Boolean = true, onClick: () -> Unit) {
    val st = if (!enabled) BtnState.INACTIVE else state
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.height(BTN_H).btnLook(st, shape).clip(shape).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) {
        FitText(text, color = btnText(st), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, textAlign = TextAlign.Center, minSize = 11.sp)
    }
}

/**
 * The curve: −20 … +20 dB over 20 Hz – 20 kHz (musical scale). Left side in the accent colour, right side in blue (one line
 * when centred), each band's area shaded in turn, [selected] band highlighted, a dot at each band's level.
 */
@Composable
fun EqCurve(eq: DeviceEq, modifier: Modifier = Modifier, selected: Int = -1, height: Int = 180) {
    val a = accent()
    val tm = rememberTextMeasurer()
    val d = LocalDensity.current
    val labelStyle = TextStyle(color = C.muted, fontSize = 10.sp)
    val n = eq.bands
    val left = remember(eq) { FloatArray(n) { eq.leftDb(it) } }
    val right = remember(eq) { FloatArray(n) { eq.rightDb(it) } }
    val points = 160
    val curveL = remember(eq) { FloatArray(points + 1) { EqBands.response(EqBands.LO * 1000f.pow(it / points.toFloat()), left) } }
    val curveR = remember(eq) { FloatArray(points + 1) { EqBands.response(EqBands.LO * 1000f.pow(it / points.toFloat()), right) } }
    val centred = (0 until n).all { eq.balance(it) == 0f }
    Canvas(modifier.fillMaxWidth().height(height.dp)) {
        val padL = with(d) { 40.dp.toPx() }; val padR = with(d) { 10.dp.toPx() }
        val padT = with(d) { 8.dp.toPx() }; val padB = with(d) { 20.dp.toPx() }
        val w = size.width - padL - padR; val h = size.height - padT - padB
        fun x(hz: Float) = padL + w * (ln(hz / EqBands.LO) / ln(EqBands.HI / EqBands.LO))
        fun y(db: Float) = padT + h * (1f - (db.coerceIn(-DeviceEq.MAX_DB, DeviceEq.MAX_DB) + DeviceEq.MAX_DB) / (2 * DeviceEq.MAX_DB))
        // Band areas: shaded in turn, the selected one in the accent colour.
        for (i in 0 until n) {
            val x0 = x(EqBands.lowEdge(i, n)); val x1 = x(EqBands.highEdge(i, n))
            val c = if (i == selected) a.copy(alpha = 0.22f) else if (i % 2 == 0) Color.White.copy(alpha = 0.035f) else Color.Transparent
            if (c != Color.Transparent) drawRect(c, Offset(x0, padT), Size(x1 - x0, h))
        }
        // Grid and scales.
        val hair = maxOf(1f, with(d) { 0.5.dp.toPx() })
        listOf(-20f, -10f, 0f, 10f, 20f).forEach { v ->
            val yy = y(v)
            drawLine(if (v == 0f) C.muted.copy(alpha = 0.6f) else C.line, Offset(padL, yy), Offset(padL + w, yy), strokeWidth = if (v == 0f) hair * 1.5f else hair)
            val t = tm.measure(if (v > 0) "+${v.toInt()}" else if (v < 0) "−${(-v).toInt()}" else "0", labelStyle)
            drawText(t, topLeft = Offset(padL - with(d) { 6.dp.toPx() } - t.size.width, yy - t.size.height / 2f))
        }
        val ticks = listOf(20f to "20", 50f to "50", 100f to "100", 200f to "200", 500f to "500", 1000f to "1k", 2000f to "2k", 5000f to "5k", 10000f to "10k", 20000f to "20k")
        ticks.forEachIndexed { k, (hz, l) ->
            val xx = x(hz)
            drawLine(C.line, Offset(xx, padT), Offset(xx, padT + h), strokeWidth = hair)
            val t = tm.measure(l, labelStyle)
            val tx = when (k) { 0 -> xx; ticks.lastIndex -> xx - t.size.width; else -> xx - t.size.width / 2f }
            drawText(t, topLeft = Offset(tx, padT + h + with(d) { 4.dp.toPx() }))
        }
        // Curves.
        fun path(c: FloatArray): Path = Path().apply {
            for (k in 0..points) { val px = padL + w * k / points; val py = y(c[k]); if (k == 0) moveTo(px, py) else lineTo(px, py) }
        }
        val stroke = with(d) { 2.dp.toPx() }
        if (!centred) drawPath(path(curveR), EQ_RIGHT, style = Stroke(width = stroke))
        drawPath(path(curveL), a, style = Stroke(width = stroke))
        // Band levels.
        val r = with(d) { 3.dp.toPx() }
        for (i in 0 until n) {
            val cx = x(EqBands.centre(i, n))
            if (centred) drawCircle(if (i == selected) Color.White else a, r, Offset(cx, y(eq.gain(i))))
            else {
                drawCircle(a, r, Offset(cx, y(left[i])))
                drawCircle(EQ_RIGHT, r, Offset(cx, y(right[i])))
            }
        }
    }
}

/** Legend under the curve: left and right colours, one line. */
@Composable
private fun EqLegend(eq: DeviceEq) {
    val centred = (0 until eq.bands).all { eq.balance(it) == 0f }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp, 3.dp).background(accent()))
            Text(if (centred) "  Left and right (centred)" else "  Left", color = C.muted, fontSize = 12.sp)
        }
        if (!centred) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp, 3.dp).background(EQ_RIGHT))
            Text("  Right", color = C.muted, fontSize = 12.sp)
        }
    }
}

/** Every band in one table: number, centre, level, balance — each in its own right-aligned column. */
@Composable
private fun EqTable(eq: DeviceEq) {
    Column(Modifier.fillMaxWidth()) {
        @Composable fun row(a: String, b: String, c: String, d: String, head: Boolean) {
            val col = if (head) C.muted else C.text; val fs = if (head) 12.sp else 13.sp
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(a, color = col, fontSize = fs, modifier = Modifier.width(32.dp), textAlign = TextAlign.End)
                Text(b, color = col, fontSize = fs, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                Text(c, color = if (head) col else accent(), fontSize = fs, modifier = Modifier.weight(1f), textAlign = TextAlign.End,
                    fontWeight = if (head) null else FontWeight.SemiBold)
                Text(d, color = col, fontSize = fs, modifier = Modifier.weight(1.1f), textAlign = TextAlign.End)
            }
        }
        row("Band", "Centre", "Level", "Balance", true)
        Divider()
        for (i in 0 until eq.bands) row("${i + 1}", EqBands.label(EqBands.centre(i, eq.bands)), dbText(eq.gain(i)), balText(eq.balance(i)), false)
    }
}

/** Confirmation before a save: always names the output device. */
@Composable
private fun EqConfirm(title: String, device: String, text: String, confirm: String, danger: Boolean, onYes: () -> Unit, onNo: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onNo) { SettingsText {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.panel).border(1.dp, if (danger) C.bad else accent(), RoundedCornerShape(20.dp))
            .padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = if (danger) C.bad else C.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card2).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("Output device", color = C.muted, fontSize = 12.sp)
                Text(device, color = accent(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(text, color = C.muted, fontSize = 14.sp, lineHeight = 19.sp)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EqBtn("Cancel", Modifier.weight(1f)) { onNo() }
                EqBtn(confirm, Modifier.weight(1f), if (danger) BtnState.DANGER else BtnState.MAIN) { onYes() }
            }
        }
    } }
}

// ======================================================================= settings page

/** Settings → Audio → Equaliser: the link (one row per device would crowd the Audio page). */
@Composable
fun EqLinkCard(nav: Navigator) {
    val st by App.instance.store.state.collectAsState()
    val (names, active) = eqDeviceNames()
    val on = st.deviceEq.count { it.value.on && !it.value.flat }
    SectionTitle("Equaliser")
    CardBox {
        ValueRow("Equaliser per output device", "Calibrated by ear for each device: 3 to 24 bands, each with its own level and left / right balance" +
            (if (active.isNotBlank()) " · output now: $active" else ""),
            if (on == 0) "Open" else "$on in use") { nav.go(Screen.EqSettings(active.ifBlank { names.firstOrNull() ?: "" })) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqSettingsScreen(nav: Navigator, start: String) {
    val store = App.instance.store
    val st by store.state.collectAsState()
    val (names, active) = eqDeviceNames()
    var pick by remember { mutableStateOf(start.ifBlank { active }) }
    val device = pick.ifBlank { names.firstOrNull() ?: "" }
    val saved = st.deviceEq[device] ?: DeviceEq()
    val draft = EqDraft.drafts[device]
    var help by remember { mutableStateOf("") }
    if (help.isNotEmpty()) HelperDialog(help, SettingHelp.text(help, "")) { help = "" }
    var askReset by remember { mutableStateOf(false) }
    fun put(e: DeviceEq) { saveEq(device, e) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BackHeader("Equaliser", nav, sub = device)
        Column(Modifier.weight(1f).anchorViewport(scroll, "eq").scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            SectionTitle("Output device")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("Each device keeps its own equaliser; it's used whenever that device plays.", color = C.muted, fontSize = 13.sp)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                        names.forEach { nm -> Pill(if (nm == active) "$nm · now" else nm, selected = nm == device) { pick = nm } }
                    }
                    if (names.isEmpty()) Text("No output device known yet.", color = C.muted, fontSize = 13.sp)
                }
            }
            if (device.isNotBlank()) {
                SectionTitle("Equaliser of this device")
                CardBox {
                    ToggleRow("Equaliser on this device", "Songs, radio and videos on $device", saved.on) { v ->
                        put(saved.copy(on = v)); if (AutoHelp.ok("audio", "Equaliser on this device")) help = "Equaliser on this device" }
                    Divider()
                    ValueSlider("Bands", "20 Hz – 20 kHz in equal musical steps · levels carried over when changed", "${saved.bands} bands",
                        saved.bands, DeviceEq.MIN_BANDS..DeviceEq.MAX_BANDS, onFirst = { if (AutoHelp.ok("audio", "Bands")) help = "Bands" }) { k ->
                        put(saved.withBands(k))
                        EqDraft.drafts[device]?.let { EqDraft.drafts[device] = it.withBands(k) }
                    }
                    Divider()
                    ToggleRow("Headroom for boosts", "Lowers the whole sound by the curve's highest boost, so boosts never distort", saved.noClip) { v ->
                        put(saved.copy(noClip = v)); if (AutoHelp.ok("audio", "Headroom for boosts")) help = "Headroom for boosts" }
                }
                SectionTitle("Curve")
                CardBox {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                        Text("dB  ·  Hz", color = C.muted, fontSize = 11.sp)
                        EqCurve(saved)
                        EqLegend(saved)
                        val head = if (device == active) UserEqTarget.headroomDb else 0f
                        Text(when {
                            !saved.on -> "Off on this device: the sound isn't changed."
                            saved.flat -> "All bands at 0 dB: the sound isn't changed."
                            saved.noClip && head < -0.05f -> "Whole sound lowered ${dbText(head)} for the boosts (Headroom for boosts)."
                            else -> "In use whenever $device plays."
                        }, color = C.muted, fontSize = 12.sp)
                        if (draft != null) Text("Calibration not saved yet for this device: open the calibration to save or discard it.", color = accent(), fontSize = 12.sp)
                        Divider()
                        EqTable(saved)
                    }
                }
                SectionTitle("Calibration")
                CardBox {
                    val can = device == active
                    ValueRow("Start calibration", if (can) "Test noise band by band on $device, set by ear" else "Play through $device to calibrate it (output now: ${active.ifBlank { "none" }})",
                        if (can) (if (draft != null) "Continue" else "Open") else "—") { if (can) nav.go(Screen.EqCalibrate(device)) }
                    Divider()
                    ValueRow("Reset all bands", "Every band of $device to 0 dB and centred (asks first)", "Reset") { askReset = true }
                }
                Box(Modifier.height(16.dp))
            }
        }
    }
    if (askReset) EqConfirm("Reset all bands?", device, "Every band goes back to 0 dB and centred; the band count stays ${saved.bands}.", "Reset", true,
        onYes = { askReset = false; put(saved.copy(gains = List(saved.bands) { 0f }, bal = List(saved.bands) { 0f })); EqDraft.drafts.remove(device) },
        onNo = { askReset = false })
}

// ======================================================================= calibration page

@Composable
fun EqCalibrateScreen(nav: Navigator, device: String) {
    val st by App.instance.store.state.collectAsState()
    val (_, active) = eqDeviceNames()
    val saved = st.deviceEq[device] ?: DeviceEq()
    val draft = (EqDraft.drafts[device] ?: saved).let { if (it.bands != saved.bands) it.withBands(saved.bands) else it }
    fun edit(e: DeviceEq) { EqDraft.drafts[device] = e }
    val n = draft.bands
    var stepS by remember { mutableStateOf(0) }            // 0 = test volume, 1 … n = bands
    val step = stepS.coerceIn(0, n)
    val band = step - 1
    val playing by EqNoise.playing.collectAsState()
    val outputOk = active == device
    var help by remember { mutableStateOf("") }
    if (help.isNotEmpty()) HelperDialog(help, SettingHelp.text(help, "")) { help = "" }
    var ask by remember { mutableStateOf("") }            // "band" / "all" / "discard"

    // The player pauses for the calibration (it isn't started again by itself); the noise starts at the test volume.
    LaunchedEffect(Unit) {
        try { App.instance.player.pause() } catch (_: Exception) {}
        if (active == device) EqNoise.play()
    }
    DisposableEffect(Unit) { onDispose { EqNoise.stop() } }
    // Out of sight (another app, screen off): the noise pauses.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) EqNoise.pause() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    // Another output now: the noise stops (it would calibrate the wrong device).
    LaunchedEffect(outputOk) { if (!outputOk) EqNoise.pause() }
    // What the noise plays follows the page.
    SideEffect {
        if (band < 0) EqNoise.set(draft.testDb, false, EqBands.LO, EqBands.HI, 0f, 0f)
        else EqNoise.set(draft.testDb, true, EqBands.lowEdge(band, n), EqBands.highEdge(band, n), draft.leftDb(band), draft.rightDb(band))
    }

    val changed = draft != saved
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BackHeader("Equaliser calibration", nav, sub = device)
        Column(Modifier.weight(1f).anchorViewport(scroll, "eqcal").scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            if (!outputOk) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.bad.copy(alpha = 0.12f)).border(1.dp, C.bad, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text("The sound goes to ${active.ifBlank { "no device" }} now", color = C.bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("The test noise is stopped: switch the output back to $device to go on. Nothing is lost.", color = C.muted, fontSize = 13.sp)
            }

            // ---- quick navigation: the test volume and every band ----
            SectionTitle("Bands")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    val strip = rememberScrollState()
                    val chipW = 50.dp; val gap = 6.dp
                    val d = LocalDensity.current
                    LaunchedEffect(step) {
                        val px = with(d) { ((chipW + gap) * step).toPx() }.toInt()
                        strip.animateScrollTo((px - with(d) { (chipW * 2).toPx() }.toInt()).coerceAtLeast(0))
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(strip), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (k in 0..n) {
                            val sel = k == step
                            val dirty = k > 0 && (draft.gain(k - 1) != saved.gain(k - 1) || draft.balance(k - 1) != saved.balance(k - 1))
                            val set = k > 0 && (draft.gain(k - 1) != 0f || draft.balance(k - 1) != 0f)
                            val shape = RoundedCornerShape(10.dp)
                            Column(Modifier.size(chipW, 48.dp).btnLook(if (sel) BtnState.MAIN else if (dirty) BtnState.ACTIVE else BtnState.NORMAL, shape).clip(shape)
                                .clickable { stepS = k }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                val fg = if (sel) Color(0xFF1A0E05) else C.text
                                Text(if (k == 0) "Vol" else "$k", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp)
                                Text(if (k == 0) "test" else EqBands.short(EqBands.centre(k - 1, n)), color = if (sel) fg else if (set) accent() else C.muted,
                                    fontSize = 11.sp, lineHeight = 13.sp)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).border(1.dp, accent(), CircleShape))
                            Text("  changed, not saved", color = C.muted, fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Hz", color = accent(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("  band not at 0", color = C.muted, fontSize = 12.sp)
                        }
                    }
                }
            }

            // ---- this step ----
            SectionTitle(if (band < 0) "Test volume" else "Band ${band + 1} of $n")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                    if (band < 0) {
                        Text("White noise over the whole 20 Hz – 20 kHz. Set a comfortable, clearly heard level first: every band's noise starts at this same loudness.",
                            color = C.muted, fontSize = 13.sp)
                        SliderArea("Test volume", String.format(java.util.Locale.US, "%.0f dB", draft.testDb).replace("-", "−"), labelMod = Modifier.explain("Test volume")) {
                            ThinSlider(draft.testDb, { v -> edit(draft.copy(testDb = Math.round(v).toFloat().coerceIn(-60f, -10f))) }, valueRange = -60f..-10f,
                                onHoldStill = { if (AutoHelp.ok("audio", "Test volume")) help = "Test volume" })
                        }
                        Text("The phone's volume also counts: keep it where you usually listen, and don't change it during the calibration.", color = C.muted, fontSize = 12.sp)
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(EqBands.label(EqBands.centre(band, n)), color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Text("${EqBands.label(EqBands.lowEdge(band, n))} – ${EqBands.label(EqBands.highEdge(band, n))}", color = C.muted, fontSize = 13.sp)
                            }
                            Text(dbText(draft.gain(band)), color = accent(), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        EqCurve(draft, selected = band, height = 130)
                        Text("Raise the level until this band sounds as loud as you like it, then go to the next.", color = C.muted, fontSize = 12.sp)
                        fun setGain(v: Float) {
                            val g = (Math.round(v * 2f) / 2f).coerceIn(-DeviceEq.MAX_DB, DeviceEq.MAX_DB)
                            edit(draft.copy(gains = List(n) { if (it == band) g else draft.gain(it) }))
                        }
                        fun setBal(v: Float) {
                            val b = (Math.round(v * 2f) / 2f).coerceIn(-DeviceEq.MAX_BAL, DeviceEq.MAX_BAL)
                            edit(draft.copy(bal = List(n) { if (it == band) b else draft.balance(it) }))
                        }
                        SliderArea("Level", dbText(draft.gain(band)), labelMod = Modifier.explain("Band level"), onValue = { setGain(0f) }, under = {
                            Row(Modifier.fillMaxWidth()) {
                                Text("−20", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text("0", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                                Text("+20", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            }
                        }) {
                            ThinSlider(draft.gain(band), { setGain(it) }, valueRange = -DeviceEq.MAX_DB..DeviceEq.MAX_DB,
                                onHoldStill = { if (AutoHelp.ok("audio", "Band level")) help = "Band level" })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EqBtn("−1 dB", Modifier.weight(1f)) { setGain(draft.gain(band) - 1f) }
                            EqBtn("−0.5", Modifier.weight(1f)) { setGain(draft.gain(band) - 0.5f) }
                            EqBtn("+0.5", Modifier.weight(1f)) { setGain(draft.gain(band) + 0.5f) }
                            EqBtn("+1 dB", Modifier.weight(1f)) { setGain(draft.gain(band) + 1f) }
                        }
                        SliderArea("Balance", balText(draft.balance(band)), labelMod = Modifier.explain("Band balance"), onValue = { setBal(0f) }, under = {
                            Row(Modifier.fillMaxWidth()) {
                                Text("L", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                Text("Centre", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                                Text("R", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
                            }
                        }) {
                            ThinSlider(draft.balance(band), { setBal(if (abs(it) < 0.6f) 0f else it) }, valueRange = -DeviceEq.MAX_BAL..DeviceEq.MAX_BAL,
                                onHoldStill = { if (AutoHelp.ok("audio", "Band balance")) help = "Band balance" })
                        }
                        EqBtn("Reset this band to 0 dB, centred", Modifier.fillMaxWidth(),
                            enabled = draft.gain(band) != 0f || draft.balance(band) != 0f) { setGain(0f); setBal(0f) }
                    }
                }
            }

            // ---- sound and moving between bands ----
            CardBox {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = (10 * sg()).dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EqBtn("◀  Previous", Modifier.weight(1f), enabled = step > 0) { stepS = step - 1 }
                    EqBtn(if (playing) "❚❚  Pause" else "▶  Play", Modifier.weight(1f), if (playing) BtnState.ACTIVE else BtnState.MAIN, enabled = outputOk) {
                        if (playing) EqNoise.pause() else EqNoise.play() }
                    EqBtn("Next  ▶", Modifier.weight(1f), enabled = step < n) { stepS = step + 1 }
                }
            }

            // ---- saving: this band only, apart from saving every band ----
            SectionTitle("Save for $device")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    if (band >= 0) {
                        val bandDirty = draft.gain(band) != saved.gain(band) || draft.balance(band) != saved.balance(band)
                        Text("This band only", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.explain("Save this band only"))
                        Text("Saves band ${band + 1} (${EqBands.label(EqBands.centre(band, n))}); every other band keeps what's saved.", color = C.muted, fontSize = 13.sp)
                        EqBtn("Save band ${band + 1} only", Modifier.fillMaxWidth(), BtnState.MAIN, enabled = bandDirty || draft.testDb != saved.testDb) { ask = "band" }
                    } else {
                        Text("This band only", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.explain("Save this band only"))
                        Text("Choose a band above to save it alone.", color = C.muted, fontSize = 13.sp)
                    }
                }
            }
            Box(Modifier.height(10.dp))
            CardBox(Modifier.border(1.dp, C.bad.copy(alpha = 0.5f), RoundedCornerShape(16.dp))) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("Every band", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.explain("Save all bands"))
                    Text("Replaces all $n bands saved for $device with the values on this page.", color = C.muted, fontSize = 13.sp)
                    EqBtn("Save all $n bands", Modifier.fillMaxWidth(), BtnState.DANGER, enabled = changed) { ask = "all" }
                    Divider()
                    EqBtn("Discard changes", Modifier.fillMaxWidth(), enabled = changed) { ask = "discard" }
                }
            }
            Text(if (changed) "Not saved yet: kept while the app runs, also if you leave this page." else "Everything on this page is saved.",
                color = if (changed) accent() else C.muted, fontSize = 12.sp)
            Box(Modifier.height(16.dp))
        }
    }
    when (ask) {
        "band" -> EqConfirm("Save band ${band + 1}?", device,
            "Band ${band + 1} (${EqBands.label(EqBands.centre(band, n))}): ${dbText(draft.gain(band))}, ${balText(draft.balance(band)).lowercase()}. The other ${n - 1} bands stay as saved.",
            "Save band", false, onYes = {
                ask = ""
                val s = saved
                val e = s.copy(testDb = draft.testDb,
                    gains = List(n) { if (it == band) draft.gain(band) else s.gain(it) }, bal = List(n) { if (it == band) draft.balance(band) else s.balance(it) })
                saveEq(device, e)
                // The other bands' unsaved values stay in the draft.
                val rest = draft.copy(gains = List(n) { if (it == band) e.gain(it) else draft.gain(it) }, bal = List(n) { if (it == band) e.balance(it) else draft.balance(it) })
                if (rest == e) EqDraft.drafts.remove(device) else EqDraft.drafts[device] = rest
            }, onNo = { ask = "" })
        "all" -> EqConfirm("Save all $n bands?", device,
            "Every band saved for this device is replaced by the values on this page.", "Save all", true, onYes = {
                ask = ""; saveEq(device, draft.copy(on = saved.on, noClip = saved.noClip)); EqDraft.drafts.remove(device)
            }, onNo = { ask = "" })
        "discard" -> EqConfirm("Discard changes?", device, "The values on this page go back to what's saved.", "Discard", true, onYes = {
                ask = ""; EqDraft.drafts.remove(device)
            }, onNo = { ask = "" })
    }
}
