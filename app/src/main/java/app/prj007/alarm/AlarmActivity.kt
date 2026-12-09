package app.prj007.alarm

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The alarm screen keeps its own yellow (2026-11-30 17:40: Stop and the rest stay yellow, not the Settings colour).
private val GOLD = Color(0xFFE0B52E)
private val DARK = Color(0xFF1A1A1A)

/** The ringing screen: minimal (time, name, 3 snooze buttons, Stop → random pattern). Shown over the lock screen. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (AlarmEngine.ui.value.phase == "idle" && Alarms.active.isNotEmpty()) AlarmEngine.guardCheck(this)
        setContent { MaterialTheme(colorScheme = app.prj007.ui.scheme(GOLD)) { androidx.compose.runtime.CompositionLocalProvider(app.prj007.ui.LocalAccent provides GOLD) { AlarmScreen { finish() } } } }
    }

    /**
     * No Android button bar over the alarm screen (2026-11-30 20:05): the bottom bar is hidden while it shows (the
     * status bar stays); a swipe up from the bottom brings it for a moment.
     */
    private fun fullScreen() {
        try {
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            }
        } catch (_: Exception) {}
    }

    override fun onResume() { super.onResume(); fullScreen() }
    override fun onStart() { super.onStart(); app.prj007.ui.UiAlive.show("alarm") }
    override fun onStop() { super.onStop(); app.prj007.ui.UiAlive.hide("alarm") }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) fullScreen() }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) && AlarmEngine.ui.value.phase == "ringing") {
            when (Alarms.current.global.volumeKeys) {
                "snooze" -> { AlarmEngine.snooze(this, 0); return true }
                "nothing" -> return true
                else -> AlarmEngine.userVolume = true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun AlarmScreen(close: () -> Unit) {
    val ctx = LocalContext.current
    val u by AlarmEngine.ui.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    LaunchedEffect(u.phase) { if (u.phase == "idle") { delay(400); close() } }
    // Snoozed (2026-11-30 15:44): back to what was on screen before; the alarm screen comes back when it rings again.
    // Only when Snooze was pressed on this screen (2026-11-30 20:04): opened again while snoozed (banner, notification)
    // it stays, so the alarm can be stopped.
    var seenPhase by remember { mutableStateOf(u.phase) }
    LaunchedEffect(u.phase) {
        val was = seenPhase; seenPhase = u.phase
        if (u.phase == "snoozed" && was != "snoozed") { delay(600); close() }
    }
    var pattern by remember(u.phase) { mutableStateOf(false) }
    val g = Alarms.current.global
    fun hm(t: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).apply { timeZone = Alarms.zone() }.format(Date(t))
    val aspect = Alarms.state.collectAsState().value.aspect
    val flash by AlarmEngine.screenFlash.collectAsState()
    val body: @Composable (Modifier) -> Unit = { mod ->
    androidx.compose.foundation.layout.BoxWithConstraints(mod.background(Color.Black).padding(20.dp), contentAlignment = Alignment.Center) {
        // Sideways: clock and name on the left, the buttons / the pattern on the right; everything sized to fit, never cut.
        val land = maxWidth > maxHeight
        val fullH = maxHeight; val fullW = maxWidth
        val actions: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { availH ->
            when {
                pattern -> PatternPad(dot = ((availH - 44.dp) / 3 - 14.dp).coerceIn(34.dp, 68.dp)) { pattern = false; AlarmEngine.stop(ctx) }
                u.phase == "ringing" -> {
                    if (u.snoozesLeft > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        g.snoozes.forEachIndexed { i, m -> Btn("$m min", Modifier.weight(1f)) { AlarmEngine.snooze(ctx, i) } }
                    }
                    Btn("Stop", Modifier.fillMaxWidth(), filled = true) { if (g.pattern) pattern = true else AlarmEngine.stop(ctx) }
                }
                u.phase == "snoozed" -> {
                    Text("Snoozed until " + hm(u.until), color = GOLD, fontSize = 18.sp)
                    Btn("Dismiss alarm", Modifier.fillMaxWidth(), filled = true) { if (g.pattern) pattern = true else AlarmEngine.stop(ctx) }
                }
                u.phase == "watching" -> {
                    // 2026-11-30 15:44: no Close; "I'm awake" leaves the screen while the check goes on in the background —
                    // moving the phone (or unlocking it, the charger, headphones) ends it; no sign of that by the time
                    // shown → "Are you awake?", then it rings again on this same screen.
                    Text("Wake check until " + hm(u.until), color = GOLD, fontSize = 18.sp)
                    Text("Move the phone now and then — if it stays still, the alarm rings again.", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
                    Btn("I'm awake", Modifier.fillMaxWidth(), filled = true) { close() }
                }
                u.phase == "confirming" -> {
                    Text("Are you awake?", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    Text("Rings again in ${((u.until - now) / 1000).coerceAtLeast(0)} s", color = GOLD, fontSize = 16.sp)
                    Btn("I'm awake", Modifier.fillMaxWidth(), filled = true) { AlarmEngine.awake(ctx, "button") }
                }
            }
        }
        if (land) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
                // The clock as set in Settings → Alarm clock → Clock aspect, as big as the left half allows.
                app.prj007.ui.ClockFace(aspect, Modifier.size(minOf(fullH - (if (u.name.isNotEmpty()) 40.dp else 0.dp), fullW / 2 - 20.dp).coerceAtLeast(60.dp)))
                if (u.name.isNotEmpty()) Text(u.name, color = Color(0xFFB0B0B0), fontSize = 16.sp, textAlign = TextAlign.Center, maxLines = 1)
            }
            // Made smaller when the buttons don't fit (short screen, half screen while flashing) — never cut, never scrolled.
            app.prj007.ui.FitScale(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    actions(fullH)
                }
            }
        } else app.prj007.ui.FitScale(Modifier.fillMaxSize()) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // The clock as set in Settings → Alarm clock → Clock aspect (also for the test alarm), as big as fits.
            val side = minOf(fullW * 0.85f, fullH * (if (pattern) 0.3f else 0.42f))
            app.prj007.ui.ClockFace(aspect, Modifier.size(side))
            if (u.name.isNotEmpty()) Text(u.name, color = Color(0xFFB0B0B0), fontSize = 18.sp, textAlign = TextAlign.Center)
            actions(fullH - side - 60.dp)
        } }
    }
    }
    // Screen flash (alarm's light choice): half of the screen flashes in the chosen colour — the top half upright, the
    // left half sideways — and the other half keeps the clock, the alarm's name and Snooze / Stop / the pattern.
    // Moving the phone stops it (the engine clears [flash]).
    if (flash == 0) body(Modifier.fillMaxSize())
    else androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val land = maxWidth > maxHeight
        var lit by remember { mutableStateOf(true) }
        LaunchedEffect(flash) { while (true) { lit = !lit; delay(500) } }
        // Full brightness while flashing; the phone's own brightness again afterwards.
        val act = ctx as? android.app.Activity
        androidx.compose.runtime.DisposableEffect(Unit) {
            act?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = 1f } }
            onDispose { act?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } } }
        }
        val pane = Modifier.background(if (lit) Color(flash) else Color.Black)
        if (land) Row(Modifier.fillMaxSize()) {
            Box(pane.weight(1f).fillMaxHeight())
            body(Modifier.weight(1f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize()) {
            Box(pane.weight(1f).fillMaxWidth())
            body(Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun Btn(text: String, modifier: Modifier, filled: Boolean = false, onClick: () -> Unit) {
    Box(modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(28.dp)).background(if (filled) GOLD else DARK)
        .border(1.dp, if (filled) GOLD else Color(0xFF444444), RoundedCornerShape(28.dp)).clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center) {
        Text(text, color = if (filled) Color(0xFF1A0E05) else Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Random pattern: tap the numbered dots in order (a wrong dot gives a new pattern). */
@Composable
private fun PatternPad(dot: androidx.compose.ui.unit.Dp = 68.dp, onDone: () -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    val seq = remember(attempt) { (0..8).shuffled().take(4) }
    var step by remember(attempt) { mutableIntStateOf(0) }
    Text("Tap the dots in order: 1 → 4", color = Color(0xFFB0B0B0), fontSize = 15.sp)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        for (r in 0 until 3) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (col in 0 until 3) {
                val i = r * 3 + col
                val n = seq.indexOf(i)
                val done = n in 0 until step
                Box(Modifier.size(dot).clip(CircleShape).background(if (done) GOLD else DARK).border(2.dp, if (n >= 0) GOLD else Color(0xFF444444), CircleShape)
                    .clickable {
                        if (n == step) { step++; if (step == seq.size) onDone() } else if (!done) attempt++
                    }, contentAlignment = Alignment.Center) {
                    if (n >= 0) Text("${n + 1}", color = if (done) Color(0xFF1A0E05) else Color.White, fontSize = (dot.value * 0.32f).sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}


/** Shown over every page of the app while an alarm rings, is snoozed or checked: tap → the alarm screen. */
@Composable
fun AlarmBanner(modifier: Modifier) {
    val u by AlarmEngine.ui.collectAsState()
    // No bar while snoozed (2026-12-06 03:00): the alarm's notification ("Snoozed until …", tap → Dismiss alarm) stays for that.
    if (u.phase == "idle" || u.phase == "snoozed") return
    val ctx = LocalContext.current
    fun hm(t: Long) = SimpleDateFormat("HH:mm", Locale.getDefault()).apply { timeZone = Alarms.zone() }.format(Date(t))
    val text = when (u.phase) {
        "ringing" -> "⏰  Alarm ringing — tap to stop or snooze"
        "snoozed" -> "⏰  Snoozed until " + hm(u.until) + " — tap to dismiss"
        "confirming" -> "⏰  Are you awake? — tap"
        else -> "⏰  Wake check until " + hm(u.until) + " — tap"
    }
    Box(modifier.padding(top = 36.dp, start = 12.dp, end = 12.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(GOLD)
        .clickable { ctx.startActivity(android.content.Intent(ctx, AlarmActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .padding(horizontal = 16.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Color(0xFF1A0E05), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The timer's "Time's up" screen (2026-12-06 02:24): over the lock screen; Stop, +1 min, +5 min. */
class TimerActivity : ComponentActivity() {
    companion object {
        @Volatile private var shown: java.lang.ref.WeakReference<TimerActivity>? = null
        fun close() { shown?.get()?.let { a -> a.runOnUiThread { a.finish() } } }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!ClockTimer.run.value.ringing) { finish(); return }
        shown = java.lang.ref.WeakReference(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { MaterialTheme(colorScheme = app.prj007.ui.scheme(GOLD)) { TimerUpScreen { finish() } } }
    }
    override fun onStart() { super.onStart(); app.prj007.ui.UiAlive.show("timer") }
    override fun onStop() { super.onStop(); app.prj007.ui.UiAlive.hide("timer") }
    override fun onResume() {
        super.onResume()
        try {
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            }
        } catch (_: Exception) {}
    }
    override fun onDestroy() { if (shown?.get() === this) shown = null; super.onDestroy() }
}

@Composable
private fun TimerUpScreen(close: () -> Unit) {
    val ctx = LocalContext.current
    val r by ClockTimer.run.collectAsState()
    LaunchedEffect(r.ringing) { if (!r.ringing) { delay(300); close() } }
    var since by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { val t0 = System.currentTimeMillis(); while (true) { since = System.currentTimeMillis() - t0; delay(1000) } }
    val aspect = Alarms.state.collectAsState().value.aspect
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).padding(20.dp), contentAlignment = Alignment.Center) {
        val land = maxWidth > maxHeight
        val fullW = maxWidth; val fullH = maxHeight
        val buttons: @Composable () -> Unit = {
            Text("Time's up", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
            Text("Timer · ${r.total} min  ·  −" + ClockTimer.fmt(since), color = GOLD, fontSize = 16.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("+1 min", Modifier.weight(1f)) { ClockTimer.add(ctx, 1) }
                Btn("+5 min", Modifier.weight(1f)) { ClockTimer.add(ctx, 5) }
            }
            Btn("Stop", Modifier.fillMaxWidth(), filled = true) { ClockTimer.stopRing(ctx, resumeOk = true) }
        }
        if (land) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                app.prj007.ui.ClockFace(aspect, Modifier.size(minOf(fullH, fullW / 2 - 20.dp).coerceAtLeast(60.dp)), timerTap = false)
            }
            app.prj007.ui.FitScale(Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { buttons() }
            }
        } else app.prj007.ui.FitScale(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                app.prj007.ui.ClockFace(aspect, Modifier.size(minOf(fullW * 0.85f, fullH * 0.42f)), timerTap = false)
                buttons()
            }
        }
    }
}
