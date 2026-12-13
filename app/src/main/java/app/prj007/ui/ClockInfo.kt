package app.prj007.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.alarm.Alarm
import app.prj007.alarm.AlarmScheduler
import app.prj007.alarm.Alarms

/**
 * The full-screen clock's free area (request 297, 2026-12-13 23:17 / mock-up 23:22): up to 3 alarms in thin rows like
 * the player's — the active one first (ringing or snoozed, else the next due), its time in the clock's colour, with how
 * long until it rings. Nothing to touch here. (The phone's notifications were taken out on 2026-12-14 00:06, request 298:
 * reading them made Play Protect block the app's installation.)
 */
@Composable
fun ClockInfoPanel(modifier: Modifier, mainColour: Color) {
    val ctx = LocalContext.current
    val d by Alarms.state.collectAsState()
    val minute by produceState(System.currentTimeMillis() / 60_000) { while (true) { UiAlive.await(); kotlinx.coroutines.delay(15_000); value = System.currentTimeMillis() / 60_000 } }
    val alarms = remember(d, minute) {
        val now = System.currentTimeMillis()
        fun ringsAt(a: Alarm): Long = try {
            val sn = AlarmScheduler.snoozedUntil(ctx, a.id)
            if (sn > now) sn else Alarms.planned(a.id).takeIf { it > now } ?: AlarmScheduler.nextTime(a).takeIf { it > 0 } ?: Long.MAX_VALUE
        } catch (_: Exception) { Long.MAX_VALUE }
        val ringing = Alarms.active
        d.alarms.filter { it.on && it.id != app.prj007.alarm.AlarmEngine.TEST_ID && !Alarms.isPast(it) }
            .map { it to ringsAt(it) }.sortedWith(compareBy({ it.first.id != ringing }, { it.second })).take(3)
    }
    if (alarms.isEmpty()) return
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x14FFFFFF))) {
        alarms.forEachIndexed { i, (al, at) ->
            val first = i == 0
            Row(Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(al.timeText, color = if (first) mainColour else C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(52.dp))
                Text(listOf(al.name, Alarm.whenText(al)).filter { it.isNotEmpty() }.joinToString(" · "), color = C.muted, fontSize = 12.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (first && at != Long.MAX_VALUE) Text(untilText(at - System.currentTimeMillis(), al.id == Alarms.active),
                    color = mainColour, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
            }
            if (i < alarms.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x12FFFFFF)))
        }
    }
}

private fun untilText(ms: Long, ringing: Boolean): String {
    if (ringing) return "ringing"
    val m = (ms / 60_000).coerceAtLeast(0)
    return if (m < 60) "in $m min" else "in ${m / 60} h ${m % 60}"
}
