package app.prj007.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.NotifListen
import app.prj007.alarm.Alarm
import app.prj007.alarm.AlarmScheduler
import app.prj007.alarm.Alarms

/**
 * The full-screen clock's free area (request 297, 2026-12-13 23:17 / mock-up 23:22): up to 3 alarms in thin rows like
 * the player's (the active one first — ringing or snoozed, else the next due — its time in the clock's colour, with
 * how long until it rings), and under them the phone's notifications (every app but prj007), each in full; when they
 * don't fit they glide up slowly and endlessly, so all can be read just by looking. Nothing to touch here.
 */
@Composable
fun ClockInfoPanel(modifier: Modifier, mainColour: Color) {
    val ctx = LocalContext.current
    // The notification reader is connected only while this shows (battery).
    DisposableEffect(Unit) { NotifListen.want(ctx, true); onDispose { NotifListen.want(ctx, false) } }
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
    Column(modifier) {
        if (alarms.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x14FFFFFF))) {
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
        Spacer(Modifier.height(8.dp))
        if (!NotifListen.granted(ctx)) {
            Text("Notifications: allow prj007 in Android's Notification access — tap here", color = C.muted, fontSize = 12.sp,
                modifier = Modifier.clickable { NotifListen.openSettings(ctx) }.padding(vertical = 4.dp))
            return@Column
        }
        val items by NotifListen.items.collectAsState()
        if (items.isEmpty()) { Text("No notifications", color = C.muted, fontSize = 12.sp); return@Column }
        GlidingNotes(items, Modifier.weight(1f).fillMaxWidth())
    }
}

private fun untilText(ms: Long, ringing: Boolean): String {
    if (ringing) return "ringing"
    val m = (ms / 60_000).coerceAtLeast(0)
    return if (m < 60) "in $m min" else "in ${m / 60} h ${m % 60}"
}

/** The notifications, each in full; taller than the room → shown twice in a row, gliding up endlessly (about 18 dp a second). */
@Composable
private fun GlidingNotes(items: List<NotifListen.Item>, modifier: Modifier) {
    var boxH by remember { mutableIntStateOf(0) }
    var oneH by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val glide = oneH > boxH && boxH > 0
    val speed = with(LocalDensity.current) { 18.dp.toPx() }
    LaunchedEffect(glide, oneH, items) {
        if (!glide) { scroll.scrollTo(0); return@LaunchedEffect }
        var last = 0L
        var pos = scroll.value.toFloat()
        while (true) {
            UiAlive.await()
            androidx.compose.runtime.withFrameNanos { t ->
                if (last != 0L) {
                    pos += speed * ((t - last) / 1e9f).coerceAtMost(0.1f)
                    if (pos >= oneH) pos -= oneH
                }
                last = t
            }
            scroll.scrollTo(pos.toInt())
        }
    }
    Box(modifier.onSizeChanged { boxH = it.height }) {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll, enabled = false)) {
            Column(Modifier.fillMaxWidth().onSizeChanged { oneH = it.height }) { items.forEach { NoteRow(it) } }
            if (glide) Column(Modifier.fillMaxWidth()) { items.forEach { NoteRow(it) } }
        }
    }
}

@Composable
private fun NoteRow(n: NotifListen.Item) {
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))
        Text((if (n.title.isNotEmpty()) "${n.app} · ${n.title}" else n.app), color = C.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 4.dp))
        if (n.text.isNotEmpty()) Text(n.text, color = C.muted, fontSize = 13.sp, lineHeight = 17.sp)
    }
}
