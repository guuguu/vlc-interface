package app.prj007.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.alarm.ClockTimer
import kotlinx.coroutines.delay

/**
 * The hourglass tapped (2026-12-06 02:24): no timer → set one (1…999 min: slider, −/+ 1, quick choices) and Start;
 * a timer running → its time left with +1 / +5 min, Pause / Go on, and Cancel timer.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun TimerDialog(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val r by ClockTimer.run.collectAsState()
    val s by ClockTimer.set.collectAsState()
    if (r.ringing) { LaunchedEffect(Unit) { onDone() }; return }
    if (!r.active) {
        var min by remember { mutableIntStateOf(s.lastMin.coerceIn(1, 999)) }
        AlertDialog(onDismissRequest = onDone, containerColor = C.panel,
            title = { Text("Timer", color = C.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Pill("−1") { min = (min - 1).coerceAtLeast(1) }
                        Text("$min min", color = accent(), fontSize = 30.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Pill("+1") { min = (min + 1).coerceAtMost(999) }
                    }
                    // Fine steps where they matter: the first half of the slider covers 1–60 min, the rest up to 999.
                    fun toPos(m: Int): Float = if (m <= 60) (m - 1) / 59f * 0.5f else 0.5f + (m - 60) / 939f * 0.5f
                    fun fromPos(p: Float): Int = if (p <= 0.5f) (1 + Math.round(p / 0.5f * 59)) else (60 + Math.round((p - 0.5f) / 0.5f * 939))
                    ThinSlider(toPos(min), { min = fromPos(it).coerceIn(1, 999) }, Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("1", color = C.muted, fontSize = 12.sp); Text("60", color = C.muted, fontSize = 12.sp); Text("999 min", color = C.muted, fontSize = 12.sp)
                    }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 25, 30, 45, 60, 90).forEach { m -> Pill("$m", selected = min == m) { min = m } }
                    }
                    Text("At the end every player pauses and the timer rings (Settings → Alarm clock → Timer).", color = C.muted, fontSize = 13.sp)
                }
            },
            confirmButton = { STextButton({ ClockTimer.start(ctx, min); onDone() }) { Text("Start", color = accent()) } },
            dismissButton = { STextButton(onDone) { Text("Cancel") } })
    } else {
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) { while (true) { UiAlive.await(); now = System.currentTimeMillis(); delay(500) } }
        AlertDialog(onDismissRequest = onDone, containerColor = C.panel,
            title = { Text(if (r.paused) "Timer paused" else "Timer · ${r.total} min", color = C.text) },
            text = {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(ClockTimer.fmt(r.leftMs(now)), color = accent(), fontSize = 40.sp, fontWeight = FontWeight.SemiBold)
                    Text("left", color = C.muted, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("+1 min") { ClockTimer.add(ctx, 1) }
                        Pill("+5 min") { ClockTimer.add(ctx, 5) }
                        Pill(if (r.paused) "Go on" else "Pause", selected = r.paused) { if (r.paused) ClockTimer.resume(ctx) else ClockTimer.pause(ctx) }
                    }
                }
            },
            confirmButton = { STextButton(onDone) { Text("Close", color = accent()) } },
            dismissButton = { STextButton({ ClockTimer.cancel(ctx); onDone() }, danger = true) { Text("Cancel timer", color = C.bad) } })
    }
}
