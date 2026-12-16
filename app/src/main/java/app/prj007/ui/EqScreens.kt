package app.prj007.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.data.DeviceEq
import app.prj007.data.DeviceEqSet
import app.prj007.data.EqProfile
import app.prj007.player.EqBands
import app.prj007.player.EqNoise
import app.prj007.player.EqProfiles
import app.prj007.player.UserEqTarget
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/*
 * Equaliser per output device (requests 262, 263): up to 20 named profiles per device, made by ear with a test noise.
 * Pages: Settings → Audio → Equaliser (profiles of each device), the profile page (calibration), and the players' front
 * button. Layout rules kept on every page: rows span the same width inside their card (16 dp in), buttons of a row share
 * it equally and have one height, values are right-aligned in one column, the graphs' scales line up with their grid.
 */

/** Right side of the curve (left = the accent colour). */
private val EQ_RIGHT = Color(0xFF7FB7FF)
private val BTN_H = 44.dp

/** A profile being made or changed on a device, not saved yet: kept while moving between pages until saved or discarded. */
data class EqWork(val eq: DeviceEq, val user: String, val kind: String, val baseId: String)

object EqDraft {
    val drafts = mutableStateMapOf<String, EqWork>()
}

/** Output devices known: the one playing first, then connected ones, then every device with sound settings or profiles. */
@Composable
private fun eqDeviceNames(): Pair<List<String>, String> {
    val st by App.instance.store.state.collectAsState()
    val devices by App.instance.output.devices.collectAsState()
    val active = devices.firstOrNull { it.active }?.name ?: ""
    val names = (listOfNotNull(active.ifBlank { null }) + devices.filter { it.connected }.map { it.name } + st.eqSets.keys +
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

/** The equaliser with [n] bands: spread again, or bands placed by hand kept and combined / spread around (request 286). */
private fun DeviceEq.withBands(n: Int): DeviceEq = EqBands.reband(this, n)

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
 * The curve: −10 … +10 dB over 20 Hz – 20 kHz (musical scale), the profile's preamp included. Left side in the accent
 * colour, right side in blue (one line when centred), each band's area shaded in turn, [selected] band highlighted, a dot
 * at each band's level. The preamp's line (where 0 dB of the bands now sits) glides up / down when it changes.
 */
@Composable
fun EqCurve(eq: DeviceEq, modifier: Modifier = Modifier, selected: Int = -1, height: Int = 180) {
    val a = accent()
    val tm = rememberTextMeasurer()
    val labelStyle = TextStyle(color = C.muted, fontSize = 10.sp)
    val preStyle = TextStyle(color = a, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    val n = eq.bands
    // Keyed on the strength too (it scales what's drawn; until 2026-12-13 the curve kept its old shape when only the strength moved).
    val left = remember(eq.bands, eq.gains, eq.bal, eq.strength) { FloatArray(n) { eq.leftDb(it) } }
    val right = remember(eq.bands, eq.gains, eq.bal, eq.strength) { FloatArray(n) { eq.rightDb(it) } }
    val fs = remember(eq.bands, eq.freqs, eq.qs) { EqBands.centres(eq) }
    val qs = remember(eq.bands, eq.freqs, eq.qs) { EqBands.qs(eq) }
    val points = 160
    val curveL = remember(left, fs, qs) { FloatArray(points + 1) { EqBands.response(EqBands.LO * 1000f.pow(it / points.toFloat()), left, fs, qs) } }
    val curveR = remember(right, fs, qs) { FloatArray(points + 1) { EqBands.response(EqBands.LO * 1000f.pow(it / points.toFloat()), right, fs, qs) } }
    val centred = (0 until n).all { eq.balance(it) == 0f }
    val pre by animateFloatAsState(eq.preampDb, tween(260), label = "eq-preamp")
    Canvas(modifier.fillMaxWidth().height(height.dp)) {
        val padL = 40.dp.toPx(); val padR = 10.dp.toPx(); val padT = 8.dp.toPx(); val padB = 20.dp.toPx()
        val w = size.width - padL - padR; val h = size.height - padT - padB
        fun x(hz: Float) = padL + w * (ln(hz / EqBands.LO) / ln(EqBands.HI / EqBands.LO))
        fun y(db: Float) = padT + h * (1f - (db.coerceIn(-DeviceEq.MAX_DB, DeviceEq.MAX_DB) + DeviceEq.MAX_DB) / (2 * DeviceEq.MAX_DB))
        // Band areas: shaded in turn, the selected one in the accent colour.
        for (i in 0 until n) {
            val x0 = x(EqBands.lowEdge(eq, i).coerceAtLeast(EqBands.LO)); val x1 = x(EqBands.highEdge(eq, i).coerceAtMost(EqBands.HI))
            val c = if (i == selected) a.copy(alpha = 0.22f) else if (i % 2 == 0) Color.White.copy(alpha = 0.035f) else Color.Transparent
            if (c != Color.Transparent) drawRect(c, Offset(x0, padT), Size(x1 - x0, h))
        }
        // Grid and scales.
        val hair = maxOf(1f, 0.5.dp.toPx())
        listOf(-10f, -5f, 0f, 5f, 10f).forEach { v ->
            val yy = y(v)
            drawLine(if (v == 0f) C.muted.copy(alpha = 0.6f) else C.line, Offset(padL, yy), Offset(padL + w, yy), strokeWidth = if (v == 0f) hair * 1.5f else hair)
            val t = tm.measure(if (v > 0) "+${v.toInt()}" else if (v < 0) "−${(-v).toInt()}" else "0", labelStyle)
            drawText(t, topLeft = Offset(padL - 6.dp.toPx() - t.size.width, yy - t.size.height / 2f))
        }
        val ticks = listOf(20f to "20", 50f to "50", 100f to "100", 200f to "200", 500f to "500", 1000f to "1k", 2000f to "2k", 5000f to "5k", 10000f to "10k", 20000f to "20k")
        ticks.forEachIndexed { k, (hz, l) ->
            val xx = x(hz)
            drawLine(C.line, Offset(xx, padT), Offset(xx, padT + h), strokeWidth = hair)
            val t = tm.measure(l, labelStyle)
            val tx = when (k) { 0 -> xx; ticks.lastIndex -> xx - t.size.width; else -> xx - t.size.width / 2f }
            drawText(t, topLeft = Offset(tx, padT + h + 4.dp.toPx()))
        }
        // The preamp's line: the bands' 0 dB moved by the preamp (dashed, accent), with its value at the right end.
        if (abs(pre) > 0.04f || abs(eq.preampDb) > 0.04f) {
            val yp = y(pre)
            drawLine(a, Offset(padL, yp), Offset(padL + w, yp), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            val t = tm.measure("0 dB " + dbText(pre).removeSuffix(" dB"), preStyle)
            val ty = if (pre >= 0f) yp + 2.dp.toPx() else yp - 2.dp.toPx() - t.size.height
            drawText(t, topLeft = Offset(padL + w - t.size.width - 2.dp.toPx(), ty))
        }
        // Curves (with the preamp).
        fun path(c: FloatArray): Path = Path().apply {
            for (k in 0..points) { val px = padL + w * k / points; val py = y(c[k] + pre); if (k == 0) moveTo(px, py) else lineTo(px, py) }
        }
        val stroke = 2.dp.toPx()
        if (!centred) drawPath(path(curveR), EQ_RIGHT, style = Stroke(width = stroke))
        drawPath(path(curveL), a, style = Stroke(width = stroke))
        // Band levels.
        val r = 3.dp.toPx()
        for (i in 0 until n) {
            val cx = x(fs[i])
            if (centred) drawCircle(if (i == selected) Color.White else a, r, Offset(cx, y(eq.heardDb(i) + pre)))
            else {
                drawCircle(a, r, Offset(cx, y(left[i] + pre)))
                drawCircle(EQ_RIGHT, r, Offset(cx, y(right[i] + pre)))
            }
        }
    }
}

/** Legend under the curve: left and right colours, and the preamp line when set. */
@Composable
private fun EqLegend(eq: DeviceEq) {
    val centred = (0 until eq.bands).all { eq.balance(it) == 0f }
    FlowRowSimple {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp, 3.dp).background(accent()))
            Text(if (centred) "  Left and right (centred)" else "  Left", color = C.muted, fontSize = 12.sp)
        }
        if (!centred) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp, 3.dp).background(EQ_RIGHT))
            Text("  Right", color = C.muted, fontSize = 12.sp)
        }
        if (eq.preampDb != 0f) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("- - -", color = accent(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("  Preamp ${dbText(eq.preampDb)}", color = C.muted, fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowSimple(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
}

/** One value of the band table, right-aligned in its column; tapped to type it when [onTap] is given. */
@Composable
private fun RowScope.EqCell(w: Float, text: String, head: Boolean, color: Color = C.text, bold: Boolean = false, extra: String = "", onTap: (() -> Unit)? = null) {
    val cell = RoundedCornerShape(6.dp)
    Box(Modifier.weight(w), contentAlignment = Alignment.CenterEnd) {
        Row(verticalAlignment = Alignment.CenterVertically,
            modifier = if (onTap != null) Modifier.clip(cell).border(1.dp, C.line, cell).clickable { onTap() }.padding(horizontal = 5.dp, vertical = 2.dp)
                else Modifier.padding(horizontal = 6.dp)) {
            Text(text, color = if (head) C.muted else color, fontSize = if (head) 12.sp else 13.sp, fontWeight = if (bold && !head) FontWeight.SemiBold else null, maxLines = 1)
            if (extra.isNotEmpty()) Text(extra, color = C.muted, fontSize = 10.sp, maxLines = 1)
        }
    }
}

/**
 * Every band in one table: number, centre, level, Q, balance (requests 278, 285, 286) — each in its own right-aligned column.
 * With [onEdit] the values are tapped to type them (band index; 0 = level, 1 = balance, 2 = Q, 3 = centre — moved or deleted);
 * with [onAdd] a band can be added (60 at most).
 */
@Composable
private fun EqTable(eq: DeviceEq, onEdit: ((Int, Int) -> Unit)? = null, onAdd: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Band", color = C.muted, fontSize = 12.sp, modifier = Modifier.width(30.dp), textAlign = TextAlign.End)
            EqCell(1.15f, "Centre", true); EqCell(1f, "Level", true); EqCell(1f, "Q", true); EqCell(1.1f, "Balance", true)
        }
        Divider()
        for (i in 0 until eq.bands) {
            fun tap(k: Int): (() -> Unit)? = onEdit?.let { f -> { f(i, k) } }
            val typed = eq.qSet(i) > 0f
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", color = C.text, fontSize = 13.sp, modifier = Modifier.width(30.dp), textAlign = TextAlign.End)
                EqCell(1.15f, EqBands.name(eq, i), false, onTap = tap(3))
                // As heard: the curve strength applied (the same as set when it's 100 %).
                EqCell(1f, dbText(eq.heardDb(i)), false, accent(), bold = true, onTap = tap(0))
                EqCell(1f, qText(EqBands.q(eq, i)), false, if (typed) C.text else C.muted, extra = if (typed) "" else " calc", onTap = tap(2))
                EqCell(1.1f, balText((eq.balance(i) * eq.strength / 100f).coerceIn(-DeviceEq.MAX_BAL, DeviceEq.MAX_BAL)), false, onTap = tap(1))
            }
        }
        if (onEdit != null) Text("Tap a value to type it: a centre to move or delete its band, a level, a Q (band width) or a balance. " +
            "\"calc\" = the Q worked out from the neighbouring bands.", color = C.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp).explain("Band width (Q)"))
        if (onAdd != null) EqBtn("+  Add a band  (${eq.bands} of ${DeviceEq.MAX_BANDS})", Modifier.fillMaxWidth().padding(top = 6.dp).explain("Add a band"),
            enabled = eq.bands < DeviceEq.MAX_BANDS) { onAdd() }
    }
}

private fun qText(q: Float): String = String.format(java.util.Locale.US, "%.2f", q)

/** Step buttons under a typed value (−big … +big), as under the profile page's level slider: three on each row. */
@Composable
private fun EqSteps(steps: List<Float>, fmt: (Float) -> String, onStep: (Float) -> Unit) {
    listOf(steps.filter { it < 0f }, steps.filter { it > 0f }).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { d -> EqBtn(fmt(d), Modifier.weight(1f)) { onStep(d) } }
        }
    }
}

/**
 * A band's level or balance typed in (request 278): the range shown, the app's digit pad with ± and . keys,
 * 0.1 dB steps; Set only when the value is a number within the range. The dialog names the output device and the profile.
 */
@Composable
private fun EqValueDialog(device: String, profile: String, eq: DeviceEq, band: Int, level: Boolean, onSet: (Float) -> Unit, onNo: () -> Unit) {
    val lim = if (level) DeviceEq.MAX_DB else DeviceEq.MAX_BAL
    val now = if (level) eq.gain(band) else eq.balance(band)
    var text by remember(band, level) { mutableStateOf(String.format(java.util.Locale.US, "%.1f", now)) }
    val v = text.trim().replace(',', '.').replace('−', '-').toFloatOrNull()
    val ok = v != null && !v.isNaN() && v >= -lim - 1e-4f && v <= lim + 1e-4f
    val range = String.format(java.util.Locale.US, "−%.1f … +%.1f dB", lim, lim)
    EqDialog("Band ${band + 1} · ${EqBands.name(eq, band)} — ${if (level) "level" else "balance"}", device, "Set", false, enabled = ok,
        onYes = { if (v != null && ok) onSet((Math.round(v * 10f) / 10f).coerceIn(-lim, lim)) }, onNo = onNo) {
        Text("Profile $profile", color = C.muted, fontSize = 13.sp)
        Text(if (level) "Range $range, in 0.1 dB steps." else "Range $range, in 0.1 dB steps: minus = towards L (the right side lowered), plus = towards R (the left side lowered), 0 = centre.",
            color = C.text, fontSize = 14.sp)
        // The app's own number field and digit pad, as everywhere (± and . keys for this signed, decimal value).
        DigitField(text, if (level) "Level, dB" else "Balance, dB", 6, Modifier.fillMaxWidth(), openAtStart = true, signed = true, decimal = true) { text = it }
        if (v != null && ok) Text("Now ${if (level) dbText(now) else balText(now)} → ${if (level) dbText(Math.round(v * 10f) / 10f) else balText(Math.round(v * 10f) / 10f)}",
            color = C.muted, fontSize = 13.sp)
        else Text("Type a number between ${range.removeSuffix(" dB")}.", color = C.bad, fontSize = 13.sp)
        if (eq.strength != 100) Text("This is the value as set; the curve strength (${eq.strength} %) scales what's heard.", color = C.muted, fontSize = 12.sp)
    }
}

/**
 * A band's width as Q typed in (request 285): 0.10 … 10 in 0.01 steps, the calculated value shown as the default with what
 * it is, step buttons (±0.01 / 0.1 / 1); "Calculated" goes back to the worked-out width.
 */
@Composable
private fun EqQDialog(device: String, profile: String, eq: DeviceEq, band: Int, onSet: (Float) -> Unit, onNo: () -> Unit) {
    val calc = EqBands.qCalc(eq, band)
    val typedNow = eq.qSet(band)
    var text by remember(band) { mutableStateOf(qText(EqBands.q(eq, band))) }
    val v = text.trim().replace(',', '.').toFloatOrNull()
    val ok = v != null && !v.isNaN() && v >= DeviceEq.MIN_Q - 1e-4f && v <= DeviceEq.MAX_Q + 1e-4f
    val r = (v ?: 0f).let { Math.round(it * 100f) / 100f }
    EqDialog("Band ${band + 1} · ${EqBands.name(eq, band)} — width (Q)", device, "Set", false, enabled = ok,
        // The calculated value set = calculated (it then follows the neighbours when bands move).
        onYes = { if (ok) onSet(if (abs(r - calc) < 0.005f) 0f else r.coerceIn(DeviceEq.MIN_Q, DeviceEq.MAX_Q)) }, onNo = onNo) {
        Text("Profile $profile", color = C.muted, fontSize = 13.sp)
        Text("Range ${qText(DeviceEq.MIN_Q)} … ${qText(DeviceEq.MAX_Q)}, in 0.01 steps. Lower = a wider band, higher = a narrower one.", color = C.text, fontSize = 14.sp)
        Text("Calculated: Q ${qText(calc)} — the width at which this band meets its neighbours evenly" +
            (if (eq.freqs.size == eq.bands) "." else " (${eq.bands} bands evenly spread).") + " Keep it unless this band should act wider or narrower.",
            color = C.muted, fontSize = 12.sp)
        DigitField(text, "Width, Q", 5, Modifier.fillMaxWidth(), openAtStart = true, decimal = true) { text = it }
        EqSteps(listOf(-1f, -0.1f, -0.01f, 0.01f, 0.1f, 1f), { d -> (if (d > 0) "+" else "−") + (if (abs(d) >= 1f) "1" else String.format(java.util.Locale.US, "%.2f", abs(d)).trimEnd('0')) }) { d ->
            text = qText(((v ?: calc) + d).coerceIn(DeviceEq.MIN_Q, DeviceEq.MAX_Q)) }
        EqBtn("Calculated (${qText(calc)})", Modifier.fillMaxWidth(), if (ok && abs(r - calc) < 0.005f) BtnState.ACTIVE else BtnState.NORMAL) { text = qText(calc) }
        if (ok) Text("Now ${qText(EqBands.q(eq, band))}${if (typedNow == 0f) " (calculated)" else ""} → ${qText(r)}${if (abs(r - calc) < 0.005f) " (calculated)" else ""}",
            color = C.muted, fontSize = 13.sp)
        else Text("Type a number between ${qText(DeviceEq.MIN_Q)} and ${qText(DeviceEq.MAX_Q)}.", color = C.bad, fontSize = 13.sp)
    }
}

/**
 * A band's centre typed in (request 286), or a new band's ([band] −1): 20 Hz – 20 kHz to the hertz, step buttons
 * (±1 / 10 / 100 Hz); refused on a frequency another band has. A band can be deleted here (3 bands at least stay).
 */
@Composable
private fun EqFreqDialog(device: String, profile: String, eq: DeviceEq, band: Int, onSet: (Float) -> Unit, onDelete: () -> Unit, onNo: () -> Unit) {
    val add = band < 0
    val start = if (add) 1000f else EqBands.centre(eq, band)
    var text by remember(band) { mutableStateOf("${Math.round(start)}") }
    val v = text.trim().toIntOrNull()
    val inRange = v != null && v in 20..20000
    val taken = inRange && EqBands.taken(eq, v!!.toFloat(), band)
    val ok = inRange && !taken
    EqDialog(if (add) "Add a band" else "Band ${band + 1} · ${EqBands.name(eq, band)} — centre", device, if (add) "Add" else "Set", false, enabled = ok,
        onYes = { if (ok) onSet(v!!.toFloat()) }, onNo = onNo) {
        Text("Profile $profile", color = C.muted, fontSize = 13.sp)
        Text("Range 20 Hz … 20 000 Hz, in 1 Hz steps." + if (add) " The new band starts at 0 dB, centred, with its calculated Q (${eq.bands + 1} of ${DeviceEq.MAX_BANDS})."
            else " Its level, Q and balance go with it.", color = C.text, fontSize = 14.sp)
        DigitField(text, "Centre, Hz", 5, Modifier.fillMaxWidth(), openAtStart = true) { text = it }
        EqSteps(listOf(-100f, -10f, -1f, 1f, 10f, 100f), { d -> (if (d > 0) "+" else "−") + "${abs(d).toInt()} Hz" }) { d ->
            text = "${((v ?: Math.round(start)) + d.toInt()).coerceIn(20, 20000)}" }
        when {
            !inRange -> Text("Type a frequency between 20 and 20 000 Hz.", color = C.bad, fontSize = 13.sp)
            taken -> Text("Another band is on ${EqBands.exact(v!!.toFloat())}: choose another frequency.", color = C.bad, fontSize = 13.sp)
            !add -> Text("Now ${EqBands.name(eq, band)} → ${EqBands.exact(v!!.toFloat())}", color = C.muted, fontSize = 13.sp)
        }
        if (!add) {
            Divider()
            EqBtn("Delete this band", Modifier.fillMaxWidth(), BtnState.DANGER, enabled = eq.bands > DeviceEq.MIN_BANDS) { onDelete() }
            Text(if (eq.bands > DeviceEq.MIN_BANDS) "Its neighbours stay as they are; ${eq.bands - 1} bands remain." else "${DeviceEq.MIN_BANDS} bands is the least.",
                color = C.muted, fontSize = 12.sp)
        }
    }
}

/** The three marks under a slider (left end, middle, right end), in equal columns so they sit under the track's ends and middle. */
@Composable
private fun EqScale(l: String, m: String, r: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(l, color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(m, color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
        Text(r, color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
    }
}

/** Dialog frame of the equaliser pages: title, the output device named in its own box, the content, two equal buttons. */
@Composable
private fun EqDialog(title: String, device: String, confirm: String, danger: Boolean, enabled: Boolean = true, onYes: () -> Unit, onNo: () -> Unit,
                     content: @Composable () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onNo) { SettingsText {
        SeeThroughWindow()   // every pop-up alike (2026-12-16 19:30, request 327): the app pop-up colour, nothing darkened
        Shaded {
        val sc = rememberScrollState()
        Column(Modifier.fillMaxWidth().heightIn(max = 600.dp).clip(RoundedCornerShape(20.dp)).background(seeBg())
            .border(1.dp, if (danger) C.bad else accent(), RoundedCornerShape(20.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = if (danger) C.bad else C.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card2).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text("Output device", color = C.muted, fontSize = 12.sp)
                Text(device, color = accent(), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(Modifier.weight(1f, fill = false).scrollbar(sc).verticalScroll(sc), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EqBtn("Cancel", Modifier.weight(1f)) { onNo() }
                EqBtn(confirm, Modifier.weight(1f), if (danger) BtnState.DANGER else BtnState.MAIN, enabled = enabled) { onYes() }
            }
        }
    }} }
}

/**
 * The name's parts: user name (typed), linear / bassy / highs (a tap — only a name) and the fifth part typed freely
 * (request 289: e.g. the speakers on this output, "jbl"; may stay empty), with the whole name shown.
 */
@Composable
private fun EqNameFields(num: Int, user: String, kind: String, vol: Int, onUser: (String) -> Unit, onKind: (String) -> Unit,
                         spk: String, onSpk: (String) -> Unit) {
    Field("User name", user) { v -> onUser(v.replace("/", "").take(24)) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EqProfile.KINDS.forEach { k -> EqBtn(k, Modifier.weight(1f), if (k == kind) BtnState.ACTIVE else BtnState.NORMAL) { onKind(k) } }
    }
    Field("Speakers (optional, e.g. jbl)", spk) { v -> onSpk(EqProfile.cleanWord(v)) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card2).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text("Name", color = C.muted, fontSize = 12.sp)
        Text(EqProfile.nameOf(num, user.ifBlank { "…" }, vol, kind, spk),
            color = if (user.isBlank()) C.muted else C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (user.isBlank()) Text("Write a user name to complete it.", color = C.bad, fontSize = 12.sp)
    }
}

/** Pick one of the device's profiles (one row each, the chosen one marked). */
@Composable
private fun EqProfilePickList(profiles: List<EqProfile>, picked: String, onPick: (String) -> Unit) {
    profiles.sortedBy { it.num }.forEach { p ->
        val on = p.id == picked
        val shape = RoundedCornerShape(10.dp)
        Row(Modifier.fillMaxWidth().height(BTN_H).btnLook(if (on) BtnState.ACTIVE else BtnState.NORMAL, shape).clip(shape).clickable { onPick(p.id) }
            .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (on) "●" else "○", color = if (on) onAccent(accent()) else C.muted, fontSize = 14.sp, modifier = Modifier.width(22.dp))
            Text(p.name, color = if (on) onAccent(accent()) else C.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
}

// ======================================================================= the players' front button

/**
 * Songs and radio players (request 263): a full-width button like the playlist one, showing the profile in use on the
 * output playing now; tap → a menu: Equaliser off, every profile of this device, Equaliser settings…
 */
@Composable
fun EqPlayerButton(nav: Navigator) {
    val st by App.instance.store.state.collectAsState()
    val devices by App.instance.output.devices.collectAsState()
    val dev = devices.firstOrNull { it.active }?.name ?: ""
    val set = st.eqSets[dev] ?: DeviceEqSet()
    val cur = set.activeProfile
    var menuOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        val label = "≋  EQ: " + (if (cur == null) "off" else cur.name)
        Pill(label, filled = true, modifier = Modifier.fillMaxWidth()) { menuOpen = true }
        SDropdownMenu(menuOpen, { menuOpen = false }) {
            SMenuItem({ Text((if (cur == null) "✓  " else "     ") + "Equaliser off") }, { menuOpen = false; if (dev.isNotBlank()) EqProfiles.off(dev) })
            set.profiles.sortedBy { it.num }.forEach { p ->
                SMenuItem({ Text((if (p.id == set.active) "✓  " else "     ") + p.name) }, { menuOpen = false; EqProfiles.use(dev, p.id) })
            }
            if (set.profiles.isEmpty()) SMenuItem({ Text("No profile for ${dev.ifBlank { "this output" }} yet", color = C.muted) }, { menuOpen = false })
            SMenuItem({ Text("Equaliser settings…") }, { menuOpen = false; nav.go(Screen.EqSettings(dev)) })
        }
    }
}

// ======================================================================= settings page

/** Settings → Audio → Equaliser: the link. */
@Composable
fun EqLinkCard(nav: Navigator) {
    val st by App.instance.store.state.collectAsState()
    val (names, active) = eqDeviceNames()
    val inUse = st.eqSets[active]?.activeProfile
    // Request 317: every device's equaliser on / off at once (each device's own switch is on its equaliser page).
    SectionTitle("Equaliser", st.settings.eqOn, { on ->
        App.instance.store.update { it.copy(settings = it.settings.copy(eqOn = on)) }; App.instance.player.applySoundChain() },
        Modifier.explain("Equaliser on / off"))
    CardBox(off = !st.settings.eqOn) {
        ValueRow("Equaliser per output device", "Up to 20 profiles per device, made by ear: 3 to 60 bands, each with its own level, width (Q) and left / right balance" +
            (if (active.isNotBlank()) " · output now: $active" else ""),
            inUse?.name ?: "Open") { nav.go(Screen.EqSettings(active.ifBlank { names.firstOrNull() ?: "" })) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqSettingsScreen(nav: Navigator, start: String) {
    val st by App.instance.store.state.collectAsState()
    val (names, active) = eqDeviceNames()
    var pick by remember { mutableStateOf(start.ifBlank { active }) }
    val device = pick.ifBlank { names.firstOrNull() ?: "" }
    val set = st.eqSets[device] ?: DeviceEqSet()
    val inUse = set.activeProfile
    val draft = EqDraft.drafts[device]
    var help by remember { mutableStateOf("") }
    if (help.isNotEmpty()) HelperDialog(help, SettingHelp.text(help, "")) { help = "" }
    var menu by remember { mutableStateOf("") }            // profile id whose ⋮ menu is open
    var rename by remember { mutableStateOf<EqProfile?>(null) }
    var delete by remember { mutableStateOf<EqProfile?>(null) }
    var toDevice by remember { mutableStateOf<Pair<EqProfile, Boolean>?>(null) }      // profile copied (false) / moved (true) to another device (288)
    var importing by remember { mutableStateOf<List<Pair<String, EqProfile>>?>(null) }  // a file's profiles, each to be given its device (288)
    var importUser by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var editCell by remember { mutableStateOf<Pair<Int, Int>?>(null) }     // band, 0 level / 1 balance / 2 Q / 3 centre (−1 = a band added), typed in (278, 285, 286)
    val ctx = LocalContext.current
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        note = try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(EqProfiles.exportJson().toByteArray()) }; "Profiles exported." }
            catch (e: Exception) { "Export failed: ${e.message}" }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // The file's profiles are listed first, each with the device it goes to (288).
        note = try {
            val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: ""
            val l = EqProfiles.readFile(text)
            importUser = try { org.json.JSONObject(text).optString("user") } catch (_: Exception) { "" }
            if (l.isEmpty()) "No profiles in that file." else { importing = l; "" }
        } catch (e: Exception) { "Import failed: ${e.message}" }
    }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BackHeader("Equaliser", nav, sub = device)
        Column(Modifier.weight(1f).anchorViewport(scroll, "eq").scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            SectionTitle("Output device")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("Each device has its own profiles; the one chosen stays in use on it until another is chosen.", color = C.muted, fontSize = 13.sp)
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                        names.forEach { nm -> Pill(if (nm == active) "$nm · now" else nm, selected = nm == device) { pick = nm } }
                    }
                    if (names.isEmpty()) Text("No output device known yet.", color = C.muted, fontSize = 13.sp)
                }
            }
            if (device.isNotBlank()) {
                // Request 317: this device's equaliser on / off on the header (replaces the "Equaliser off" row); off keeps the
                // profile it had and switches back on with it. Tapping a profile while off switches on with that profile.
                SectionTitle("Profiles · ${set.profiles.size} of ${DeviceEqSet.MAX}", inUse != null, { on ->
                    if (on) EqProfiles.on(device) else EqProfiles.off(device) }, Modifier.explain("Device equaliser on / off"))
                CardBox(off = inUse == null) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                        Text("Tap a profile to use it on $device; ⋮ to rename it, copy or move it to another device, share it or delete it.", color = C.muted, fontSize = 13.sp, modifier = Modifier.explain("Equaliser profiles"))
                        @Composable fun row(id: String, label: String, on: Boolean, p: EqProfile?) {
                            val shape = RoundedCornerShape(10.dp)
                            Row(Modifier.fillMaxWidth().height(BTN_H).btnLook(if (on) BtnState.ACTIVE else BtnState.NORMAL, shape).clip(shape)
                                .clickable { if (p == null) EqProfiles.off(device) else EqProfiles.use(device, id) }
                                .padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (on) "●" else "○", color = if (on) onAccent(accent()) else C.muted, fontSize = 14.sp, modifier = Modifier.width(22.dp))
                                Text(label, color = if (on) onAccent(accent()) else C.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (p != null) Box {
                                    Box(Modifier.size(BTN_H).clickable { menu = id }, contentAlignment = Alignment.Center) { Text("⋮", color = if (on) onAccent(accent()) else C.text, fontSize = SYM) }
                                    SDropdownMenu(menu == id, { menu = "" }) {
                                        SMenuItem({ Text("Rename…") }, { menu = ""; rename = p })
                                        SMenuItem({ Text("Copy to another device…") }, { menu = ""; toDevice = p to false })
                                        SMenuItem({ Text("Move to another device…") }, { menu = ""; toDevice = p to true })
                                        SMenuItem({ Text("Share / export…") }, { menu = ""
                                            EqProfiles.exportOne(device, p.id)?.let { t ->
                                                shareTextFile(ctx, "prj007-eq_" + p.name.replace(Regex("[^A-Za-z0-9+%-]+"), "_").trim('_') + ".json", t, "Share equaliser profile") } })
                                        SMenuItem({ Text("Delete…", color = C.bad) }, { menu = ""; delete = p })
                                    }
                                } else Box(Modifier.size(BTN_H))
                            }
                        }
                        set.profiles.sortedBy { it.num }.forEach { p -> row(p.id, p.name, p.id == set.active, p) }
                        if (set.profiles.isEmpty()) Text("No profile yet: create one below (the device must be the one playing).", color = C.muted, fontSize = 12.sp)
                    }
                }
                if (inUse != null) {
                    SectionTitle("In use: ${inUse.name}")
                    CardBox {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                            Text("dB  ·  Hz", color = C.muted, fontSize = 11.sp)
                            EqCurve(inUse.eq)
                            EqLegend(inUse.eq)
                            // The sliders right under the curve (277).
                            SliderArea("Curve strength", "${inUse.eq.strength} %", labelMod = Modifier.explain("Curve strength"),
                                onValue = { EqProfiles.edit(device, inUse.id) { it.copy(strength = 100) } }, under = { EqScale("flat", "as set", "×2") }) {
                                ThinSlider(inUse.eq.strength.toFloat(), { v -> EqProfiles.edit(device, inUse.id) { it.copy(strength = (Math.round(v / 5f) * 5).coerceIn(0, 200)) } },
                                    valueRange = 0f..200f, onHoldStill = { if (AutoHelp.ok("audio", "Curve strength")) help = "Curve strength" })
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Headroom for boosts", color = C.text, fontSize = 15.sp, modifier = Modifier.explain("Headroom for boosts"))
                                    Text("Lowers the whole sound by what would still go over 0 dB", color = C.muted, fontSize = 13.sp)
                                }
                                AppSwitch(inUse.eq.noClip, { v -> EqProfiles.edit(device, inUse.id) { it.copy(noClip = v) }; if (AutoHelp.ok("audio", "Headroom for boosts")) help = "Headroom for boosts" })
                            }
                            Divider()
                            val head = if (device == active) UserEqTarget.headroomDb else 0f
                            Text("${inUse.eq.bands} bands · preamp ${dbText(inUse.eq.preampDb)} · strength ${inUse.eq.strength} %" +
                                (if (inUse.eq.noClip && head < -0.05f) " · whole sound lowered ${dbText(head)} for the boosts" else ""), color = C.muted, fontSize = 12.sp)
                            Divider()
                            EqTable(inUse.eq, onEdit = { b, k -> editCell = b to k }, onAdd = { editCell = -1 to 3 })
                        }
                    }

                }
                SectionTitle("Make a profile")
                CardBox {
                    val can = device == active
                    ValueRow("Create or change a profile", if (can) "Test noise band by band on $device, set by ear" + (if (inUse != null) ", starting from ${inUse.name}" else "")
                        else "Play through $device to calibrate it (output now: ${active.ifBlank { "none" }})",
                        if (can) (if (draft != null) "Continue" else "Open") else "—") { if (can) nav.go(Screen.EqCalibrate(device)) }
                }
                SectionTitle("Export / import")
                CardBox {
                    ValueRow("Export profiles", "Every device's equaliser profiles in one file (⋮ on a profile shares just that one)", "Export") {
                        exporter.launch("prj007-eq-profiles_" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".json") }
                    Divider()
                    ValueRow("Import profiles", "Lists the file's profiles: choose the device each one goes to (nothing here is replaced; 20 per device at most)", "Import") {
                        importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                    if (note.isNotEmpty()) Text(note, color = accent(), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
                Text("Also in Settings → Export / import, with \"Per output device sound and equaliser\".", color = C.muted, fontSize = 12.sp)
                Box(Modifier.height(16.dp))
            }
        }
    }
    val ec = editCell
    if (ec != null && inUse != null && ec.first < inUse.eq.bands) {
        val (b, k) = ec
        val id = inUse.id
        when {
            k == 3 -> EqFreqDialog(device, inUse.name, inUse.eq, b, onSet = { hz ->
                EqProfiles.edit(device, id) { e -> (if (b < 0) EqBands.addBand(e, hz) else EqBands.moveBand(e, b, hz)) ?: e }; editCell = null },
                onDelete = { EqProfiles.edit(device, id) { e -> EqBands.deleteBand(e, b) ?: e }; editCell = null }, onNo = { editCell = null })
            b < 0 -> {}
            k == 2 -> EqQDialog(device, inUse.name, inUse.eq, b, onSet = { q -> EqProfiles.edit(device, id) { e -> EqBands.setQ(e, b, q) }; editCell = null },
                onNo = { editCell = null })
            else -> EqValueDialog(device, inUse.name, inUse.eq, b, k == 0, onSet = { x ->
                EqProfiles.edit(device, id) { e ->
                    if (k == 0) e.copy(gains = List(e.bands) { if (it == b) x else e.gain(it) }) else e.copy(bal = List(e.bands) { if (it == b) x else e.balance(it) }) }
                editCell = null
            }, onNo = { editCell = null })
        }
    }
    rename?.let { p ->
        var user by remember(p.id) { mutableStateOf("") }
        var kind by remember(p.id) { mutableStateOf(p.kind) }
        var spk by remember(p.id) { mutableStateOf(p.speakers) }
        EqDialog("Rename profile", device, "Rename", false, enabled = user.isNotBlank(), onYes = { EqProfiles.rename(device, p.id, user, kind, spk); rename = null }, onNo = { rename = null }) {
            Text("Now: ${p.name}", color = C.muted, fontSize = 13.sp)
            EqNameFields(p.num, user, kind, p.volPct, { user = it }, { kind = it }, spk, { spk = it })
            Text("The order number and the volume stay (they say when it was made).", color = C.muted, fontSize = 12.sp)
        }
    }
    toDevice?.let { (p, move) ->
        var target by remember(p.id, move) { mutableStateOf("") }
        var typed by remember(p.id, move) { mutableStateOf("") }
        val dest = typed.trim().ifEmpty { target }
        val tSet = st.eqSets[dest] ?: DeviceEqSet()
        val why = when {
            dest.isEmpty() -> "Choose a device."
            tSet.profiles.any { it.name == p.name && it.eq == p.eq } -> "$dest already has this profile."
            tSet.profiles.size >= DeviceEqSet.MAX -> "$dest has its ${DeviceEqSet.MAX} profiles: delete one there first."
            else -> ""
        }
        EqDialog(if (move) "Move profile to…" else "Copy profile to…", device, if (move) "Move" else "Copy", false, enabled = why.isEmpty(), onYes = {
            note = EqProfiles.copyTo(device, p.id, dest, move) ?: "${p.name} ${if (move) "moved" else "copied"} to $dest."; toDevice = null
        }, onNo = { toDevice = null }) {
            Text(p.name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("To the device:", color = C.muted, fontSize = 13.sp)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                names.filter { it != device }.forEach { nm ->
                    Pill("$nm · ${(st.eqSets[nm] ?: DeviceEqSet()).profiles.size}/${DeviceEqSet.MAX}", selected = typed.isBlank() && nm == target) { target = nm; typed = "" } }
            }
            if (names.none { it != device }) Text("No other output device known yet: type its name below.", color = C.muted, fontSize = 12.sp)
            Field("Or a device not seen yet (its name exactly as the phone shows it)", typed) { typed = it.take(60) }
            Text(if (move) "It leaves $device" + (if (p.id == set.active) " (its equaliser goes off there)" else "") + "; on the other device it's ready to choose."
                else "$device keeps it; the copy is ready to choose on the other device.", color = C.muted, fontSize = 12.sp)
            Text("Its number stays if free there, else the lowest free one; its curve and the rest of its name stay.", color = C.muted, fontSize = 12.sp)
            if (why.isNotEmpty() && dest.isNotEmpty()) Text(why, color = C.bad, fontSize = 13.sp)
        }
    }
    importing?.let { list ->
        // Each profile goes to the device of the same name when known here, else to this page's device (288).
        val targets = remember(list) { androidx.compose.runtime.mutableStateListOf(*list.map { (dev, _) -> if (dev in names) dev else device }.toTypedArray()) }
        var openAt by remember(list) { mutableStateOf(-1) }
        EqDialog("Import profiles", device, "Import", false, enabled = targets.any { it.isNotBlank() }, onYes = {
            note = EqProfiles.importTo(list.mapIndexed { i, (_, p) -> p to targets[i] }, importUser); importing = null
        }, onNo = { importing = null }) {
            Text("${list.size} profile${if (list.size == 1) "" else "s"} in the file. Tap a device to change where one goes.", color = C.muted, fontSize = 13.sp)
            list.forEachIndexed { i, (dev, p) ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card2).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(p.name, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Made for $dev · ${p.eq.bands} bands", color = C.muted, fontSize = 12.sp)
                    Box {
                        Text("→  " + targets[i].ifBlank { "not imported" } + "  ▾", color = if (targets[i].isBlank()) C.muted else accent(), fontSize = 14.sp,
                            modifier = Modifier.fillMaxWidth().clickable { openAt = i }.padding(vertical = 6.dp))
                        SDropdownMenu(openAt == i, { openAt = -1 }) {
                            (names + listOf(dev, device)).filter { it.isNotBlank() }.distinct().forEach { nm ->
                                SMenuItem({ Text((if (nm == targets[i]) "✓  " else "     ") + nm) }, { targets[i] = nm; openAt = -1 }) }
                            SMenuItem({ Text((if (targets[i].isBlank()) "✓  " else "     ") + "Don't import this one") }, { targets[i] = ""; openAt = -1 })
                        }
                    }
                }
            }
            Text("A profile already on its device (same name and curve) is skipped; a number taken there gets the lowest free one.", color = C.muted, fontSize = 12.sp)
        }
    }
    delete?.let { p ->
        EqDialog("Delete profile?", device, "Delete", true, onYes = { EqProfiles.delete(device, p.id); delete = null }, onNo = { delete = null }) {
            Text(p.name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(if (p.id == set.active) "It's in use: the equaliser of this device goes off." else "Its number becomes free for a new profile.", color = C.muted, fontSize = 13.sp)
        }
    }
}

// ======================================================================= profile page (calibration)

@Composable
fun EqCalibrateScreen(nav: Navigator, device: String) {
    val st by App.instance.store.state.collectAsState()
    val (_, active) = eqDeviceNames()
    val set = st.eqSets[device] ?: DeviceEqSet()
    val startP = set.activeProfile
    val work = EqDraft.drafts[device] ?: EqWork(startP?.eq ?: DeviceEq(), startP?.user ?: st.eqUser, startP?.kind ?: "linear", startP?.id ?: "")
    val base = set.profiles.firstOrNull { it.id == work.baseId }
    val draft = work.eq
    fun edit(e: DeviceEq) { EqDraft.drafts[device] = work.copy(eq = e) }
    val n = draft.bands
    var stepS by remember { mutableStateOf(0) }            // 0 = test volume, 1 … n = bands
    val step = stepS.coerceIn(0, n)
    val band = step - 1
    val playing by EqNoise.playing.collectAsState()
    val outputOk = active == device
    var whole by remember { mutableStateOf(false) }       // whole range through the curve (any page)
    val pl = App.instance.player
    val pst by pl.state.collectAsState()
    val song = pst.item?.takeIf { it.isMusic && !it.isRadio }
    var help by remember { mutableStateOf("") }
    if (help.isNotEmpty()) HelperDialog(help, SettingHelp.text(help, "")) { help = "" }
    var ask by remember { mutableStateOf("") }            // "new" / "over" / "band" / "discard"
    var target by remember { mutableStateOf("") }         // profile chosen to overwrite
    var vol by remember { mutableStateOf(EqProfiles.volumeNow()) }
    LaunchedEffect(Unit) { while (true) { UiAlive.await(); vol = EqProfiles.volumeNow(); kotlinx.coroutines.delay(1000) } }

    // The player pauses for the calibration (it isn't started again by itself); the noise starts at the test volume.
    LaunchedEffect(Unit) {
        try { App.instance.player.pause() } catch (_: Exception) {}
        if (active == device) EqNoise.play()
    }
    // Leaving the page: the noise stops, and the sound goes back to the profile saved in use (a song previewed plays on).
    DisposableEffect(Unit) { onDispose { EqNoise.setCurve(null, null, 0f); EqNoise.stop(); UserEqTarget.endPreview() } }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) EqNoise.pause() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    LaunchedEffect(outputOk) { if (!outputOk) EqNoise.pause() }
    // What the noise plays follows the page (the profile's preamp included).
    SideEffect {
        if (band < 0) EqNoise.set(draft.testDb, false, EqBands.LO, EqBands.HI, 0f, 0f)
        else EqNoise.set(draft.testDb, true, EqBands.lowEdge(draft, band), EqBands.highEdge(draft, band), draft.leftDb(band) + draft.preampDb, draft.rightDb(band) + draft.preampDb)
        // A song previewed follows every change on the page at once.
        if (UserEqTarget.preview != null && UserEqTarget.preview != draft) UserEqTarget.startPreview(draft)
        if (whole) EqNoise.setCurve(FloatArray(n) { draft.leftDb(it) }, FloatArray(n) { draft.rightDb(it) }, draft.preampDb, EqBands.centres(draft), EqBands.qs(draft))
        else EqNoise.setCurve(null, null, 0f)
    }

    val baseEq = base?.eq ?: DeviceEq()
    val changed = draft != baseEq
    // The name is written when saving (request 264): user name and option typed in the save / overwrite window.
    var newUser by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf("linear") }
    var newSpk by remember { mutableStateOf("") }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BackHeader("Equaliser profile", nav, sub = device)
        Column(Modifier.weight(1f).anchorViewport(scroll, "eqcal").scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            if (!outputOk) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.bad.copy(alpha = 0.12f)).border(1.dp, C.bad, RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text("The sound goes to ${active.ifBlank { "no device" }} now", color = C.bad, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("The test noise is stopped: switch the output back to $device to go on. Nothing is lost.", color = C.muted, fontSize = 13.sp)
            }
            Text(if (base != null) "Starting from ${base.name}" else "A new profile, starting flat", color = C.muted, fontSize = 13.sp)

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
                            val dirty = k > 0 && (draft.gain(k - 1) != baseEq.gain(k - 1) || draft.balance(k - 1) != baseEq.balance(k - 1) || draft.bands != baseEq.bands ||
                                draft.freqs != baseEq.freqs || draft.qSet(k - 1) != baseEq.qSet(k - 1))
                            val set0 = k > 0 && (draft.gain(k - 1) != 0f || draft.balance(k - 1) != 0f)
                            val shape = RoundedCornerShape(10.dp)
                            Column(Modifier.size(chipW, 48.dp).btnLook(if (sel) BtnState.MAIN else if (dirty) BtnState.TINT else BtnState.NORMAL, shape).clip(shape)
                                .clickable { stepS = k }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                val fg = if (sel) onAccent(accent()) else C.text
                                Text(if (k == 0) "Vol" else "$k", color = fg, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp)
                                Text(if (k == 0) "test" else EqBands.short(EqBands.centre(draft, k - 1)), color = if (sel) fg else if (set0) accent() else C.muted,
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

            // ---- this page: the curve, then every slider under it (2026-12-13 01:34, request 277) ----
            SectionTitle(if (band < 0) "Test volume and bands" else "Band ${band + 1} of $n")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                    if (band < 0) {
                        Text("White noise over the whole 20 Hz – 20 kHz. Set a comfortable, clearly heard level first: every band's noise starts at this same loudness.",
                            color = C.muted, fontSize = 13.sp)
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(EqBands.name(draft, band), color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Text("${EqBands.label(EqBands.lowEdge(draft, band))} – ${EqBands.label(EqBands.highEdge(draft, band))} · Q ${qText(EqBands.q(draft, band))}" +
                                    (if (draft.qSet(band) > 0f) "" else " calculated"), color = C.muted, fontSize = 13.sp)
                            }
                            Text(dbText(draft.gain(band)), color = accent(), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("Raise the level until this band sounds as loud as you like it, then go to the next.", color = C.muted, fontSize = 12.sp)
                    }
                    EqCurve(draft, selected = band, height = 150)
                    EqLegend(draft)
                    Divider()
                    if (band < 0) {
                        SliderArea("Test volume", String.format(java.util.Locale.US, "%.0f dB", draft.testDb).replace("-", "−"), labelMod = Modifier.explain("Test volume")) {
                            ThinSlider(draft.testDb, { v -> edit(draft.copy(testDb = Math.round(v).toFloat().coerceIn(-60f, -10f))) }, valueRange = -60f..-10f,
                                onHoldStill = { if (AutoHelp.ok("audio", "Test volume")) help = "Test volume" })
                        }
                        SliderArea("Bands", if (draft.freqs.size == n) "$n bands · custom" else "$n bands", labelMod = Modifier.explain("Bands")) {
                            ThinSlider(n.toFloat(), { v -> val k = Math.round(v).coerceIn(DeviceEq.MIN_BANDS, DeviceEq.MAX_BANDS); if (k != n) edit(draft.withBands(k)) },
                                valueRange = DeviceEq.MIN_BANDS.toFloat()..DeviceEq.MAX_BANDS.toFloat(), steps = DeviceEq.MAX_BANDS - DeviceEq.MIN_BANDS - 1)
                        }
                        Text("Phone volume now: $vol % (it goes into the profile's name). Keep it where you usually listen during the calibration.", color = C.muted, fontSize = 12.sp)
                        Divider()
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Headroom for boosts", color = C.text, fontSize = 15.sp, modifier = Modifier.explain("Headroom for boosts"))
                                Text("Lowers the whole sound by what would still go over 0 dB", color = C.muted, fontSize = 13.sp)
                            }
                            AppSwitch(draft.noClip, { v -> edit(draft.copy(noClip = v)) })
                        }
                    } else {
                        fun setGain(v: Float) {
                            val g = (Math.round(v * 10f) / 10f).coerceIn(-DeviceEq.MAX_DB, DeviceEq.MAX_DB)
                            edit(draft.copy(gains = List(n) { if (it == band) g else draft.gain(it) }))
                        }
                        fun setBal(v: Float) {
                            val b = (Math.round(v * 10f) / 10f).coerceIn(-DeviceEq.MAX_BAL, DeviceEq.MAX_BAL)
                            edit(draft.copy(bal = List(n) { if (it == band) b else draft.balance(it) }))
                        }
                        SliderArea("Level", dbText(draft.gain(band)), labelMod = Modifier.explain("Band level"), onValue = { setGain(0f) }, under = { EqScale("−10", "0", "+10") }) {
                            ThinSlider(draft.gain(band), { setGain(it) }, valueRange = -DeviceEq.MAX_DB..DeviceEq.MAX_DB,
                                onHoldStill = { if (AutoHelp.ok("audio", "Band level")) help = "Band level" })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EqBtn("−0.5", Modifier.weight(1f)) { setGain(draft.gain(band) - 0.5f) }
                            EqBtn("−0.1", Modifier.weight(1f)) { setGain(draft.gain(band) - 0.1f) }
                            EqBtn("+0.1", Modifier.weight(1f)) { setGain(draft.gain(band) + 0.1f) }
                            EqBtn("+0.5", Modifier.weight(1f)) { setGain(draft.gain(band) + 0.5f) }
                        }
                        SliderArea("Balance", balText(draft.balance(band)), labelMod = Modifier.explain("Band balance"), onValue = { setBal(0f) }, under = { EqScale("L", "Centre", "R") }) {
                            ThinSlider(draft.balance(band), { setBal(if (abs(it) < 0.15f) 0f else it) }, valueRange = -DeviceEq.MAX_BAL..DeviceEq.MAX_BAL,
                                onHoldStill = { if (AutoHelp.ok("audio", "Band balance")) help = "Band balance" })
                        }
                        EqBtn("Reset this band to 0 dB, centred", Modifier.fillMaxWidth(),
                            enabled = draft.gain(band) != 0f || draft.balance(band) != 0f) { setGain(0f); setBal(0f) }
                    }
                    Divider()
                    SliderArea("Preamp", dbText(draft.preampDb), labelMod = Modifier.explain("Profile preamp"), onValue = { edit(draft.copy(preampDb = 0f)) }, under = { EqScale("−10", "0", "+10") }) {
                        ThinSlider(draft.preampDb, { v -> edit(draft.copy(preampDb = (Math.round(v * 10f) / 10f).coerceIn(-DeviceEq.MAX_DB, DeviceEq.MAX_DB))) },
                            valueRange = -DeviceEq.MAX_DB..DeviceEq.MAX_DB, onHoldStill = { if (AutoHelp.ok("audio", "Profile preamp")) help = "Profile preamp" })
                    }
                    SliderArea("Curve strength", "${draft.strength} %", labelMod = Modifier.explain("Curve strength"), onValue = { edit(draft.copy(strength = 100)) }, under = { EqScale("flat", "as set", "×2") }) {
                        ThinSlider(draft.strength.toFloat(), { v -> edit(draft.copy(strength = (Math.round(v / 5f) * 5).coerceIn(0, 200))) },
                            valueRange = 0f..200f, onHoldStill = { if (AutoHelp.ok("audio", "Curve strength")) help = "Curve strength" })
                    }
                }
            }

            // ---- sound: moving between bands, whole-range check ----
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EqBtn("◀  Previous", Modifier.weight(1f), enabled = step > 0) { stepS = step - 1 }
                        EqBtn(if (playing) "❚❚  Pause" else "▶  Play", Modifier.weight(1f), if (playing) BtnState.ACTIVE else BtnState.MAIN, enabled = outputOk) {
                            if (playing) EqNoise.pause() else { pl.pause(); EqNoise.play() } }
                        EqBtn("Next  ▶", Modifier.weight(1f), enabled = step < n) { stepS = step + 1 }
                    }
                    EqBtn(if (whole) "Whole range with this curve: on" else "Hear the whole range with this curve", Modifier.fillMaxWidth().explain("Whole range check"),
                        if (whole) BtnState.ACTIVE else BtnState.NORMAL, enabled = outputOk) {
                        whole = !whole; if (!playing && whole) { pl.pause(); EqNoise.play() }
                        if (AutoHelp.ok("audio", "Whole range check")) help = "Whole range check" }
                    Text(if (whole) "White noise over 20 Hz – 20 kHz through every band, the balances and the preamp as set on this page. Tap again for the band's own noise."
                        else "The band's own noise; the whole range through the curve can be heard from any band.", color = C.muted, fontSize = 12.sp)
                    Divider()
                    // The song loaded in the songs player, heard through the curve on this page before saving (request 271).
                    val songOn = song != null && pst.isPlaying
                    EqBtn(if (songOn) "❚❚  Pause the song" else "▶  Play the song with this curve", Modifier.fillMaxWidth().explain("Song with this curve"),
                        if (songOn) BtnState.ACTIVE else BtnState.MAIN, enabled = outputOk && song != null) {
                        if (songOn) pl.pause()
                        else { EqNoise.pause(); UserEqTarget.startPreview(draft); pl.resume() }
                        if (AutoHelp.ok("audio", "Song with this curve")) help = "Song with this curve" }
                    Text(when {
                        song == null -> "No song loaded in the songs player: load one there to hear it through this curve."
                        else -> "\u266A ${song.title} — through the curve on this page (not saved yet). The test noise pauses while it plays."
                    }, color = C.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            // ---- saving: a new profile, apart from overwriting one ----
            SectionTitle("Save for $device")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("New profile", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.explain("Save as a new profile"))
                    val full = set.freeNum() == 0
                    Text(if (full) "This device has its 20 profiles: overwrite one, or delete one in the equaliser settings."
                        else "You write its name when saving: number ${String.format(java.util.Locale.US, "%02d", set.freeNum())} / user name / +$vol% / linear · bassy · highs. Nothing existing is changed.",
                        color = if (full) C.bad else C.muted, fontSize = 13.sp, modifier = Modifier.explain("Profile name"))
                    EqBtn("Save as a new profile…", Modifier.fillMaxWidth(), BtnState.MAIN, enabled = !full) { newUser = ""; newKind = "linear"; newSpk = ""; ask = "new" }
                }
            }
            Box(Modifier.height(10.dp))
            CardBox(Modifier.border(1.dp, C.bad.copy(alpha = 0.5f), RoundedCornerShape(16.dp))) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("Overwrite a profile", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.explain("Overwrite a profile"))
                    Text("You choose which profile, every time.", color = C.muted, fontSize = 13.sp)
                    if (band >= 0) EqBtn("Band ${band + 1} only, into a profile…", Modifier.fillMaxWidth(), BtnState.DANGER, enabled = set.profiles.isNotEmpty()) {
                        target = base?.id ?: ""; ask = "band" }
                    EqBtn("Every band, into a profile…", Modifier.fillMaxWidth(), BtnState.DANGER, enabled = set.profiles.isNotEmpty()) {
                        target = base?.id ?: ""; newUser = ""; newKind = base?.kind ?: "linear"; newSpk = base?.speakers ?: ""; ask = "over" }
                    Divider()
                    EqBtn("Discard changes", Modifier.fillMaxWidth(), enabled = changed || EqDraft.drafts[device] != null) { ask = "discard" }
                }
            }
            Text(if (changed) "Not saved yet: kept while the app runs, also if you leave this page." else "Nothing changed from the profile it started from.",
                color = if (changed) accent() else C.muted, fontSize = 12.sp)
            Box(Modifier.height(16.dp))
        }
    }
    when (ask) {
        "new" -> {
            EqDialog("Save a new profile", device, "Save", false, enabled = newUser.isNotBlank(), onYes = {
                ask = ""; if (EqProfiles.addNew(device, newUser, newKind, draft, newSpk) != null) EqDraft.drafts.remove(device)
            }, onNo = { ask = "" }) {
                EqNameFields(set.freeNum().coerceAtLeast(1), newUser, newKind, vol, { newUser = it }, { newKind = it }, newSpk, { newSpk = it })
                Text("$n bands · preamp ${dbText(draft.preampDb)}. Used on this device from now on.", color = C.muted, fontSize = 13.sp)
            }
        }
        "over", "band" -> {
            val t = set.profiles.firstOrNull { it.id == target }
            EqDialog(if (ask == "band") "Save band ${band + 1} into which profile?" else "Overwrite which profile?", device, "Overwrite", true,
                enabled = t != null && (ask == "band" || newUser.isNotBlank()), onYes = {
                if (t != null) {
                    if (ask == "band") {
                        EqProfiles.overwriteBand(device, t.id, band, draft)
                        // The other bands' unsaved values stay on the page.
                        EqDraft.drafts[device] = work.copy(baseId = t.id)
                    } else { EqProfiles.overwrite(device, t.id, newUser, newKind, draft, newSpk); EqDraft.drafts.remove(device) }
                }
                ask = ""
            }, onNo = { ask = "" }) {
                EqProfilePickList(set.profiles, target) { target = it }
                if (t == null) Text("Choose the profile to overwrite.", color = C.bad, fontSize = 13.sp)
                else if (ask == "band") Text("Band ${band + 1} (${EqBands.name(draft, band)}) of ${t.name} becomes ${dbText(draft.gain(band))}, ${balText(draft.balance(band)).lowercase()}, Q ${qText(EqBands.q(draft, band))}; its other bands and its name stay.", color = C.muted, fontSize = 13.sp)
                else {
                    Divider()
                    Text("Its new name (the number ${String.format(java.util.Locale.US, "%02d", t.num)} stays):", color = C.muted, fontSize = 13.sp)
                    EqNameFields(t.num, newUser, newKind, vol, { newUser = it }, { newKind = it }, newSpk, { newSpk = it })
                    Text("Every band on this page replaces ${t.name}.", color = C.muted, fontSize = 13.sp)
                }
            }
        }
        "discard" -> EqDialog("Discard changes?", device, "Discard", true, onYes = { ask = ""; EqDraft.drafts.remove(device) }, onNo = { ask = "" }) {
            Text(if (base != null) "The page goes back to ${base.name}." else "The page goes back to a flat curve.", color = C.muted, fontSize = 13.sp)
        }
    }
}
