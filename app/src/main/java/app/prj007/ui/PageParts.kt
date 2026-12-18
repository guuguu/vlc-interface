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

/** Back to the previous page (shown on every page that has one). */
@Composable
fun BackButton(nav: Navigator, tint: Color = C.text) {
    SymButton({ nav.back() }) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back to the previous page", tint = tint) }
}


/** Exit: stops playback and any scan, removes the notifications and closes the app completely ([restart]: then starts it again fresh). */
fun exitApp(restart: Boolean = false, keepNotice: Boolean = false, keepSaver: Boolean = false) {
    // Songs being saved from the radio: finished first (a pop-up shows them), then the app closes.
    val rc = app.prj007.sources.radio.RadioCapture
    if (rc.hasWork() && !rc.exiting.value) { rc.finishThen { exitApp(restart, keepNotice, keepSaver) }; return }
    // The sleep timer (2026-12-06): the app's clock screen saver stays — it isn't switched off, and while it shows, the
    // app's process lives on (everything else closed) until the screen saver ends; Android's own one doesn't take over.
    val a = app.prj007.App.instance
    // 307: notifications active again (Do Not Disturb as it was) — at Exit and at a restart of the app.
    try { app.prj007.player.NotifQuiet.activate(a, if (restart) "restart" else "Exit") } catch (_: Exception) {}
    // 2026-12-12 09:26 ("sleep timer didn't keep the screensaver active when phone was on charge"): the screen saver didn't
    // show yet (the player was on screen, kept on) — the app closed and the phone was left on its home screen. Now, on
    // charge with the app's clock chosen as screen saver and the app on screen, the screen saver is started at once.
    val startSaver = keepSaver && !app.prj007.alarm.ClockDream.on && app.prj007.alarm.ClockDream.shouldShowNow(a)
    val saverStays = keepSaver && (app.prj007.alarm.ClockDream.on || startSaver)
    // Exit / Restart the app: the next start is a fresh one — the Start volume is set right before the first sound
    // (2026-12-08 21:08: after Exit too, whatever was set meanwhile).
    a.exiting = true
    try { a.getSharedPreferences("volkeep", android.content.Context.MODE_PRIVATE).edit().putLong("alive", if (restart) 0L else System.currentTimeMillis())
        .putInt("pct", a.output.volumePercent()).putBoolean("cleanExit", !restart).putBoolean("songsNext", !restart).commit() } catch (_: Exception) {}
    try { a.store.flush() } catch (_: Exception) {}
    try { app.prj007.BgStartNote.off(a) } catch (_: Exception) {}
    try { app.prj007.sources.replaygain.RgScanner.cancel() } catch (_: Exception) {}
    // The radio buffer and any working copy: deleted.
    try { app.prj007.sources.radio.RadioCapture.wipe() } catch (_: Exception) {}
    try { app.prj007.sources.net.Prefetch.clear() } catch (_: Exception) {}
    try { app.prj007.sources.net.ParallelFetch.report() } catch (_: Exception) {}
    // The queue and the position: kept for the next start.
    try { app.prj007.player.QueueKeeper.save(a.player.state.value, a.player.originalOrder()) } catch (_: Exception) {}
    // The process is ended by a plain thread in 1.5 s whatever happens next — even if stop() hangs on a network read
    // stuck in libVLC (the screen's thread then can't run the usual end below).
    if (!saverStays) Thread({ try { Thread.sleep(1500) } catch (_: InterruptedException) {}; android.os.Process.killProcess(android.os.Process.myPid()) }, "exit-guard").start()
    try { a.player.stop() } catch (_: Exception) {}
    // Sleep closing the app keeps its "Player closed by sleep timer" notification; everything else is removed.
    // 2026-11-28 01:10: Exit closes everything — no notification left but the alarms' (next alarm, ringing, snoozed,
    // missed). The player's media session is released too (its card on Android 13+ went on showing), the services are
    // stopped first, and the clean-up is done again just before the process ends (a service could post once more).
    try { a.media.cancelAll(); a.media.session.release() } catch (_: Exception) {}
    try { a.stopService(android.content.Intent(a, app.prj007.player.PlaybackService::class.java)) } catch (_: Exception) {}
    try { a.stopService(android.content.Intent(a, app.prj007.sources.replaygain.RgScanService::class.java)) } catch (_: Exception) {}
    // The alarm service is kept only while an alarm rings / is snoozed or watched (Android would restart it, "sticky").
    // 18:20: the alarm side ends too (wake check, guard timer, service) — nothing of the app keeps running or comes back by
    // itself; only an alarm or a snooze due later starts it again at its time.
    if (!restart) try { app.prj007.alarm.AlarmEngine.onExit(a) } catch (_: Exception) {}
    // Android 12 woke the app again a few seconds after Exit (2026-11-29 11:07, error log: a new process started 5 s after
    // Exit, ended by the 1.117 guard 2 s later). A start of the playback service that hadn't finished when the process
    // ended makes Android 10–14 start the service again — and so the app. The playback and ReplayGain services are now
    // switched off for Android before the process ends: Android drops every start or restart of them pending, and nothing
    // can start them until the app itself starts again (App.onCreate switches them back on).
    if (!restart) for (c in listOf(app.prj007.player.PlaybackService::class.java, app.prj007.sources.replaygain.RgScanService::class.java)) try {
        a.packageManager.setComponentEnabledSetting(android.content.ComponentName(a, c),
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP)
    } catch (_: Exception) {}
    try { a.getSharedPreferences("volkeep", android.content.Context.MODE_PRIVATE).edit().putLong("exitAt", System.currentTimeMillis()).commit() } catch (_: Exception) {}
    // The phone's time / zone set by the network on a connection change woke the app after Exit (2026-11-29 19:28).
    if (!restart) app.prj007.alarm.TimeChangeReceiver.onExit(a)
    // The app's clock as the phone's screen saver (2026-11-28 10:12): Android starts the app whenever the screen saver
    // starts (charging, docked) — the process seen again after Exit. On Exit it is switched off for Android until the
    // app is opened again (then it's back as before; meanwhile the phone shows its own screen saver or none).
    if (!restart && !keepSaver) try { a.packageManager.setComponentEnabledSetting(android.content.ComponentName(a, app.prj007.alarm.ClockDream::class.java),
        android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED, android.content.pm.PackageManager.DONT_KILL_APP) } catch (_: Exception) {}
    fun clearNotes() = try {
        val nm = a.getSystemService(android.app.NotificationManager::class.java)
        val keep = setOf("alarm_next_quiet", "alarm_ring_quiet", "alarm_ring_led_quiet", "alarm_watch_quiet") + if (keepNotice) setOf("sleep_quiet", "sleep_low") else emptySet()
        nm.activeNotifications.filter { it.notification.channelId !in keep && !it.notification.channelId.orEmpty().startsWith("alarm") }.forEach { nm.cancel(it.tag, it.id) }
    } catch (_: Exception) {}
    clearNotes()
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ clearNotes() }, 250)
    val act = app.prj007.MainActivity.instance
    if (restart && act != null) {
        // A helper in its own process ends this one and opens the app again: everything is loaded fresh.
        act.startActivity(android.content.Intent(act, app.prj007.RestartActivity::class.java)
            .putExtra(app.prj007.RestartActivity.EXTRA_PID, android.os.Process.myPid())
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        return
    }
    if (startSaver) {
        app.prj007.alarm.ClockDream.endAfter = true
        // Started from the app's own screen while it's still in front (Android lets only the app in front open it).
        val ok = app.prj007.alarm.ClockDream.startNow(act ?: a)
        app.prj007.data.ServerLog.log("player", "sleep", "", "", ok,
            if (ok) "Sleep timer on charge: the clock screen saver started" else "Sleep timer on charge: the screen saver couldn't be started — the phone starts it when the screen times out")
        // The app's screen goes once the screen saver covers it (or after 1.5 s). If the phone didn't open it (21:47), it
        // starts when the home screen times out: Android starts the app again for it, and the app now stays for it.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!app.prj007.alarm.ClockDream.on) app.prj007.data.ServerLog.log("player", "sleep", "", "", false,
                "Sleep timer on charge: the phone didn't show the clock screen saver after the request — it will when the screen times out")
            try { act?.finishAndRemoveTask() } catch (_: Exception) {}
        }, 1500)
        // Not showing within 2 min (not started, screen turned off by hand …): the process ends as after any Exit.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!app.prj007.alarm.ClockDream.on && app.prj007.MainActivity.instance == null) app.prj007.BgStartNote.killSelf() }, 120_000)
        return
    }
    act?.finishAndRemoveTask()
    if (saverStays) { app.prj007.alarm.ClockDream.endAfter = true; return }
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()); kotlin.system.exitProcess(0) }, 300)
    // 2026-11-28 03:09 (process still there after Exit): the end no longer depends on the screen's thread being free
    // (a player or network call stuck on it kept the delayed end from ever running) — a plain thread ends the process
    // after 1.2 s whatever happens.
    Thread({ try { Thread.sleep(1200) } catch (_: InterruptedException) {}; android.os.Process.killProcess(android.os.Process.myPid()) }, "exit").apply { isDaemon = false }.start()
}

/** Power button: quits the app completely. */
@Composable
fun ExitButton(tint: Color = C.text) {
    // The question is shown by the app's root (ExitDialogHost), not by this button: on the video player the
    // controls hide after a few seconds and took the question away with them.
    SymButton({ ExitPrompt.visible = true }) {
        androidx.compose.foundation.Canvas(Modifier.size(22.dp)) {
            val w = 2.2.dp.toPx()
            val st = androidx.compose.ui.graphics.drawscope.Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val inset = w
            drawArc(tint, startAngle = -60f, sweepAngle = 300f, useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(inset, inset + size.height * 0.06f),
                size = androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset - size.height * 0.06f), style = st)
            drawLine(tint, androidx.compose.ui.geometry.Offset(size.width / 2, inset * 0.5f), androidx.compose.ui.geometry.Offset(size.width / 2, size.height * 0.5f),
                strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/** Exit / Restart question, kept open even when the page underneath changes (e.g. video controls hiding). */
object ExitPrompt { var visible by androidx.compose.runtime.mutableStateOf(false) }

@Composable
fun ExitDialogHost() {
    if (ExitPrompt.visible) AlertDialog(onDismissRequest = { ExitPrompt.visible = false }, containerColor = C.panel,
        title = { Text("Exit or restart?", color = C.text) },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                // Work still going on: what it is and about how long it needs (refreshed every second).
                var work by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(BackgroundWorkInfo.lines()) }
                androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { UiAlive.await(); kotlinx.coroutines.delay(1000); work = BackgroundWorkInfo.lines() } }
                if (work.isNotEmpty()) {
                    Text("Still in progress", color = accent(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    work.forEach { Text("• $it", color = C.text, fontSize = 13.sp) }
                    Text("Exit or restart now stops it: an unfinished song save is lost, a ReplayGain scan keeps what it already wrote.",
                        color = C.bad, fontSize = 12.sp)
                }
                Text("Exit closes the app completely (playback stops, notifications go away).\n" +
                    "Restart closes it and opens it again fresh: the player, sound engine, connections and all settings are loaded anew.",
                    color = C.muted, fontSize = 13.sp)
            }
        },
        confirmButton = {
            androidx.compose.foundation.layout.Row {
                STextButton({ ExitPrompt.visible = false; exitApp(restart = true) }) { Text("Restart", color = accent()) }
                STextButton({ ExitPrompt.visible = false; exitApp() }, danger = true) { Text("Exit", color = C.bad) }
            }
        },
        dismissButton = { STextButton({ ExitPrompt.visible = false }) { Text("Cancel") } },
    )
}


/** What runs in the background, with the estimated time left — for the Exit question. */
object BackgroundWorkInfo {
    private fun eta(ms: Long): String = when {
        ms < 60_000 -> "less than a minute left"
        ms < 3_600_000 -> "about ${(ms + 30_000) / 60_000} min left"
        else -> "about ${ms / 3_600_000} h ${(ms % 3_600_000) / 60_000} min left"
    }
    private fun left(startedAt: Long, done: Float): Long? =
        if (startedAt <= 0 || done < 0.02f) null else ((System.currentTimeMillis() - startedAt) * (1 - done) / done).toLong()

    fun lines(): List<String> = buildList {
        val paused = app.prj007.player.BackgroundWork.paused.value
        val rg = app.prj007.sources.replaygain.RgScanner.state.value
        if (rg.running) add("ReplayGain scan: ${rg.done}/${rg.total} files · " + (left(rg.startedAt, rg.progress)?.let { eta(it) } ?: "estimating time left…"))
        val rgQ = app.prj007.sources.replaygain.RgScanner.queued.value
        if (rgQ.isNotEmpty()) add("${rgQ.size} more ReplayGain scan${if (rgQ.size == 1) "" else "s"} queued: " + rgQ.joinToString(", "))
        val rc = app.prj007.sources.radio.RadioCapture
        val q = rc.saveQueue.value
        if (q.isNotEmpty()) {
            val pr = rc.saveProgress.value
            val cur = left(rc.saveStartedAt, pr)
            add("Saving “${q.first()}”: ${(pr * 100).toInt()} % · " + (cur?.let { eta(it) } ?: "estimating time left…"))
            if (q.size > 1) {
                // Each song takes about as long as the one being saved now.
                val per = if (pr >= 0.02f) ((System.currentTimeMillis() - rc.saveStartedAt) / pr).toLong() else null
                add("${q.size - 1} more song${if (q.size == 2) "" else "s"} to save" + (if (per != null && cur != null) " · all done in " + eta(cur + per * (q.size - 1)).removeSuffix(" left") else ""))
            }
        }
        rc.status.value.pending?.let { add("“${it.title}”: saved after it ends (still playing)") }
        app.prj007.sources.library.NetIndex.busy.value.takeIf { it.isNotEmpty() }?.let { add("$it · time not known") }
        if (paused && isNotEmpty()) add(0, "Background work is paused (red button)")
    }
}

/** Scroll positions of the Library lists, kept while the app runs (going into a folder and back keeps the place). */
object ScrollMemory { val pos = java.util.concurrent.ConcurrentHashMap<String, Int>() }

/**
 * A scroll state that remembers its place under [key]: restored as soon as the list's content is there ([ready]),
 * saved while scrolling and when leaving.
 */
@Composable
fun rememberKeptScroll(key: String, ready: Boolean = true): androidx.compose.foundation.ScrollState {
    val sc = androidx.compose.foundation.rememberScrollState()
    var restored by androidx.compose.runtime.remember(key) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(key, ready, sc.maxValue) {
        if (ready && !restored) {
            val want = ScrollMemory.pos[key] ?: 0
            if (want <= 0) { restored = true; return@LaunchedEffect }
            if (sc.maxValue >= want) { sc.scrollTo(want); restored = true }
        }
    }
    // The list got shorter meanwhile: go as far as it reaches.
    androidx.compose.runtime.LaunchedEffect(key, ready) {
        if (ready) { kotlinx.coroutines.delay(700); if (!restored) { sc.scrollTo(minOf(ScrollMemory.pos[key] ?: 0, sc.maxValue)); restored = true } }
    }
    androidx.compose.runtime.LaunchedEffect(key) {
        androidx.compose.runtime.snapshotFlow { sc.value }.collect { v -> if (restored) ScrollMemory.pos[key] = v }
    }
    return sc
}


/**
 * A pop-up that only informs (no choice to make): it closes by itself after 3 s; touched, it stays until its OK
 * button is pressed or the screen is touched outside it. Same arguments as AlertDialog.
 */
@Composable
fun AutoInfoDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = C.panel,
) {
    var pinned by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val sec = app.prj007.App.instance.store.state.collectAsState().value.settings.shortPopupSec
    androidx.compose.runtime.LaunchedEffect(pinned) { if (!pinned) { kotlinx.coroutines.delay(sec * 1000L); if (!pinned) onDismissRequest() } }
    // A touch outside it always closes it (kept open or not). Title and buttons in a top bar; the text scrolls under it.
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismissRequest) { SettingsText {
        SeeThroughWindow()   // every pop-up alike (2026-12-16 19:30, request 327): the app pop-up colour, nothing darkened
        Shaded {
        androidx.compose.foundation.layout.Column(modifier.fillMaxWidth().heightIn(max = 560.dp)
            .background(seeBg(), androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); pinned = true } }) {
            Row(Modifier.fillMaxWidth().background(C.card, androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides C.text,
                        androidx.compose.material3.LocalTextStyle provides androidx.compose.ui.text.TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold)) { title?.invoke() }
                }
                dismissButton?.invoke(); confirmButton()
            }
            val sc = androidx.compose.foundation.rememberScrollState()
            androidx.compose.foundation.layout.Column(Modifier.weight(1f, fill = false).scrollbar(sc).verticalScroll(sc).padding(18.dp)) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides C.muted) { text?.invoke() }
                if (!pinned) Text("Closes in $sec s · touch it to keep it open", color = C.muted, fontSize = 11.sp,
                    modifier = Modifier.padding(top = 8.dp))
            }
        }
    }} }
}

// ---------------------------------------------------------------- choices kept between visits

/**
 * A page's own choice buttons (Songs / Radio / Both and the like) remembered where they were left: coming back to
 * the page — later, or after restarting the app — shows the same choice again.
 */
object KeptChoice {
    private val prefs get() = app.prj007.App.instance.getSharedPreferences("uiChoices", android.content.Context.MODE_PRIVATE)
    fun get(key: String, def: String): String = prefs.getString(key, def) ?: def
    fun put(key: String, v: String) = prefs.edit().putString(key, v).apply()
}

/** A remembered choice for a page: reads the last value, saves every change. */
@Composable
fun rememberKept(key: String, def: String): androidx.compose.runtime.MutableState<String> {
    val st = androidx.compose.runtime.remember(key) { androidx.compose.runtime.mutableStateOf(KeptChoice.get(key, def)) }
    androidx.compose.runtime.LaunchedEffect(key) {
        androidx.compose.runtime.snapshotFlow { st.value }.collect { KeptChoice.put(key, it) }
    }
    return st
}

/**
 * A list put in order by dragging (requested 2026-11-21 11:28): hold the ≡ handle (or long-press the row) and drag the
 * row up or down — the others make room as it passes; let go to keep the new order. ✕ removes an item (when
 * [onRemove] is given and [canRemove] allows it); removed items are listed under it with "+" to bring them back.
 */
@Composable
fun DragOrderList(
    items: List<String>,
    name: (String) -> String,
    onOrder: (List<String>) -> Unit,
    removed: List<String> = emptyList(),
    onRemove: ((String) -> Unit)? = null,
    onRestore: ((String) -> Unit)? = null,
    canRemove: (String) -> Boolean = { true },
    modifier: Modifier = Modifier,
) {
    // Local copy while dragging, so the rows move live; taken from [items] again when not dragging.
    val ord = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var dragging by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var offset by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val heights = androidx.compose.runtime.remember { HashMap<String, Int>() }
    if (dragging == null && ord.toList() != items) { ord.clear(); ord.addAll(items) }
    val currentItems by androidx.compose.runtime.rememberUpdatedState(items)
    val currentOnOrder by androidx.compose.runtime.rememberUpdatedState(onOrder)

    fun dragBy(dy: Float) {
        val id = dragging ?: return
        offset += dy
        val i = ord.indexOf(id); if (i < 0) return
        // Passed half of the neighbour's height: swap with it and carry the rest of the offset over.
        if (offset > 0 && i < ord.lastIndex) {
            val h = heights[ord[i + 1]] ?: return
            if (offset > h / 2f) { ord.removeAt(i); ord.add(i + 1, id); offset -= h }
        } else if (offset < 0 && i > 0) {
            val h = heights[ord[i - 1]] ?: return
            if (-offset > h / 2f) { ord.removeAt(i); ord.add(i - 1, id); offset += h }
        }
    }
    fun start(id: String) { dragging = id; offset = 0f }
    fun end() {
        val changed = ord.toList() != currentItems
        val newOrder = ord.toList()
        dragging = null; offset = 0f
        if (changed) currentOnOrder(newOrder)
    }

    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x14FFFFFF))) {
        ord.forEach { id ->
            androidx.compose.runtime.key(id) {
                val isDrag = dragging == id
                Row(
                    Modifier.fillMaxWidth()
                        .zIndex(if (isDrag) 1f else 0f)
                        .graphicsLayer { translationY = if (isDrag) offset else 0f; shadowElevation = if (isDrag) 8f else 0f }
                        .background(if (isDrag) Color(0xFF2A3038) else Color.Transparent)
                        .onGloballyPositioned { heights[id] = it.size.height }
                        .pointerInput(id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { start(id) }, onDragEnd = { end() }, onDragCancel = { end() },
                                onDrag = { ch, d -> ch.consume(); dragBy(d.y) })
                        }
                        .padding(vertical = (2 * sg()).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // ≡ handle: drags at once (no long press needed).
                    Text("≡", color = if (isDrag) accent() else C.muted, fontSize = 22.sp, lineHeight = 22.sp,
                        modifier = Modifier.pointerInput(id) {
                            detectDragGestures(
                                onDragStart = { start(id) }, onDragEnd = { end() }, onDragCancel = { end() },
                                onDrag = { ch, d -> ch.consume(); dragBy(d.y) })
                        }.padding(horizontal = 14.dp, vertical = 8.dp))
                    Text(name(id), color = C.text, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f))
                    if (onRemove != null && canRemove(id))
                        Text("✕", color = C.bad, fontSize = SYM, modifier = Modifier.btnLook(BtnState.DANGER).clickable { onRemove(id) }.padding(horizontal = 14.dp, vertical = 8.dp))
                    else if (onRemove != null) Spacer(Modifier.width(44.dp))
                }
            }
        }
        if (removed.isNotEmpty() && onRestore != null) {
            Text("Removed — tap to bring back", color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 2.dp))
            removed.forEach { id ->
                Row(Modifier.fillMaxWidth().clickable { onRestore(id) }.padding(vertical = (2 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("+", color = WIZ_GREEN, fontSize = 20.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                    Text(name(id), color = C.muted, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * The one style of every details pop-up (2026-11-21 11:51) — songs, videos and stations in every player and list:
 * title, "Tap a line to copy it.", sections in the accent colour, each line label on the left and value on the right
 * with thin dividers, tap a line to copy its value, "Share" (Android's share sheet), "Copy all" for everything, "Close". [sections]: title → lines;
 * [note]: a short line at the end (or the state while loading).
 */
@Composable
fun DetailsDialog(title: String, sections: List<Pair<String, List<Pair<String, String>>>>, note: String = "",
                  emptyText: String = "Nothing to show.", youtube: app.prj007.player.PlayItem? = null, onDone: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun copy(text: String, what: String) {
        ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText(title, text))
        ShortNote.show("$what copied")
    }
    fun report() = detailsText(title, sections, note)
    AlertDialog(scrollText = false, onDismissRequest = onDone, containerColor = C.panel,
        title = { Text(title, color = C.text) },
        text = {
            Column(Modifier.heightIn(max = 560.dp).vScroll(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Tap a line to copy it.", color = C.muted, fontSize = 12.sp)
                if (sections.all { it.second.isEmpty() }) Text(emptyText, color = C.text, modifier = Modifier.padding(top = 8.dp))
                sections.filter { it.second.isNotEmpty() }.forEach { (t, rows) ->
                    Text(t, color = accent(), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                    rows.forEachIndexed { i, (k, v) ->
                        if (i > 0) Divider()
                        Row(Modifier.fillMaxWidth().clickable { copy(v, k) }.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                            Text(k, color = C.muted, fontSize = 13.sp, modifier = Modifier.width(118.dp).padding(end = 8.dp))
                            Text(v, color = if (v == "—" || v.endsWith("…")) C.muted else C.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (note.isNotEmpty()) Text(note, color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { STextButton(onDone) { Text("Close", color = accent()) } },
        dismissButton = {
            Row {
                // Share (2026-11-21 11:53): Android's share sheet with everything as text (message, mail, notes…).
                // Videos: search the same name on YouTube (2026-11-21 21:04).
                youtube?.let { v -> STextButton({ YouTube.open(ctx, v) }) { Text("YouTube") } }
                STextButton({ shareDetails(ctx, title, report()) }) { Text("Share") }
                STextButton({ copy(report(), "Details") }) { Text("Copy all") }
            }
        },
    )
}

/** Details as plain text (title, sections with "  label: value" lines, note): Copy all and Share. */
fun detailsText(title: String, sections: List<Pair<String, List<Pair<String, String>>>>, note: String = ""): String = buildString {
    append(title).append("\n\n")
    sections.forEach { (t, rows) -> if (rows.isNotEmpty()) { append(t).append('\n'); rows.forEach { (k, v) -> append("  ").append(k).append(": ").append(v).append('\n') }; append('\n') } }
    if (note.isNotEmpty()) append(note).append('\n')
}

/** Android's share sheet with [text] (subject [title]); copied instead if nothing can share. */
/**
 * Shares a text as a .txt file (2026-11-21 23:38: a long log put inside the share message went over Android's size limit
 * and nothing happened). Android's app picker opens; the text itself also goes in the message when it's short.
 */
fun shareTextFile(ctx: android.content.Context, fileName: String, text: String, chooserTitle: String) {
    // Saved in Download/prj007 (the app's own file there, like "Collect error logs") and shared from it — no file
    // provider in the app (1.73). Android's app picker opens; short texts also go in the message.
    try {
        val cv = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/prj007")
        }
        val uri = ctx.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv) ?: throw Exception("Download folder not available")
        ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } ?: throw Exception("can't write the file")
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_SUBJECT, fileName)
            .putExtra(android.content.Intent.EXTRA_STREAM, uri)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (text.length <= 60_000) send.putExtra(android.content.Intent.EXTRA_TEXT, text)
        send.clipData = android.content.ClipData.newRawUri(fileName, uri)
        ctx.startActivity(android.content.Intent.createChooser(send, chooserTitle).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
    } catch (e: Exception) {
        ShortNote.show("Couldn't share: ${e.message ?: e.javaClass.simpleName}")
    }
}

/**
 * What to share from a log (2026-11-21 23:38): all entries or errors only (the current filter chosen at first), then
 * Android's app picker. [counts]: all, errors.
 */
@Composable
fun LogShareDialog(title: String, all: Int, errors: Int, errorsFirst: Boolean, onPick: (Boolean) -> Unit, onDismiss: () -> Unit) {
    var errOnly by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(errorsFirst && errors > 0) }
    AlertDialog(onDismissRequest = onDismiss, containerColor = C.panel,
        title = { Text(title, color = C.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("What to share:", color = C.muted, fontSize = 13.sp)
                listOf(false to "All entries ($all)", true to "Errors only ($errors)").forEach { (k, label) ->
                    val on = errOnly == k
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .then(if (on) Modifier.background(accent().copy(alpha = 0.18f)) else Modifier)
                        .clickable(enabled = !(k && errors == 0)) { errOnly = k }.padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(if (on) "●" else "○", color = if (on) accent() else C.muted, modifier = Modifier.width(26.dp))
                        Text(label, color = if (k && errors == 0) C.muted else C.text, fontSize = 15.sp)
                    }
                }
                Text("Sent as a .txt file — then pick the app (mail, messages, Drive…).", color = C.muted, fontSize = 12.sp)
            }
        },
        confirmButton = { STextButton({ onPick(errOnly) }) { Text("Share…", color = accent()) } },
        dismissButton = { STextButton(onDismiss) { Text("Cancel") } })
}

fun shareDetails(ctx: android.content.Context, title: String, text: String) {
    try {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_SUBJECT, title).putExtra(android.content.Intent.EXTRA_TEXT, text)
        ctx.startActivity(android.content.Intent.createChooser(send, "Share $title").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText(title, text))
        ShortNote.show("Details copied")
    }
}



/**
 * Drag to move a queue entry one place at a time (2026-11-21 16:51): hold the ≡ handle and drag; each half row
 * passed moves it one position up or down in the queue, the row following the finger.
 */
class QueueDrag {
    var key by androidx.compose.runtime.mutableStateOf<String?>(null)
    var dy by androidx.compose.runtime.mutableFloatStateOf(0f)
    var rowH by androidx.compose.runtime.mutableIntStateOf(1)

    /** The row: lifted and following the finger while it's the one dragged. */
    fun row(k: String): Modifier = Modifier.zIndex(if (key == k) 1f else 0f)
        .graphicsLayer { if (key == k) { translationY = dy; shadowElevation = 12f } }
        .onGloballyPositioned { if (key == k) rowH = it.size.height }
        .background(if (key == k) C.card else Color.Transparent)

    /**
     * The ≡ handle of the row with queue key [k]; [indexOf] finds its place now, [move] moves it (+1 / -1).
     * Hold first (2026-11-21 21:04): the drag starts only after the finger rests on ≡ for [HOLD_MS]; a finger that moves
     * before that is a scroll and is left to the list (scrolling that began on ≡ used to move the row).
     */
    fun handle(k: String, indexOf: () -> Int, size: () -> Int, move: (Int, Int) -> Unit): Modifier = Modifier.pointerInput(k) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            // The hold: ends early (no drag) when the finger lifts, moves past the touch slop, or the list took it.
            val held = withTimeoutOrNull(HOLD_MS) {
                var still = true
                while (still) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed || c.isConsumed || (c.position - down.position).getDistance() > slop) still = false
                }
                false                                          // the hold was broken before the time
            } ?: true                                          // time up with the finger still: drag
            if (!held) return@awaitEachGesture
            key = k; dy = 0f
            try {
                drag(down.id) { ch ->
                    val d = ch.positionChange().y
                    ch.consume()
                    dy += d
                    val h = rowH.coerceAtLeast(1).toFloat()
                    var i = indexOf()
                    while (dy > h / 2 && i in 0 until size() - 1) { move(i, 1); i++; dy -= h }
                    while (dy < -h / 2 && i > 0) { move(i, -1); i--; dy += h }
                }
            } finally { key = null; dy = 0f }
        }
    }

    companion object { const val HOLD_MS = 200L }
}


/**
 * The app's own small digit pad (2026-11-21 17:26 / 17:27): every number input in the app is typed with it, and
 * Android's keyboard stays hidden. Keys 1–9, ⌫, 0 and [lastKey] (→ next box, or ✓ done).
 */
@Composable
fun DigitPad(onKey: (String) -> Unit, lastKey: String = "✓", modifier: Modifier = Modifier, extraRow: List<String>? = null) {
    // Keys shrink when the phone is sideways (short screen), so the pad and its pop-up stay on screen (17:53).
    // Sizes worked out from the screen (17:55): its pop-up keeps ~220 dp for the title, the field and the buttons; the
    // rest of the height (and the pop-up's width) is shared by the 3 × 4 keys, their text scaling with them.
    val conf = androidx.compose.ui.platform.LocalConfiguration.current
    val keyH = ((conf.screenHeightDp - 64f - 220f - 18f) / 4f).coerceIn(26f, 56f)
    val keyW = ((minOf(conf.screenWidthDp.toFloat(), 420f) - 96f - 12f) / 3f).coerceIn(44f, 88f)
    val keyFont = (minOf(keyW, keyH) * 0.42f).coerceIn(12f, 24f)
    Column(modifier, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
        // [extraRow] (2026-12-13, request 278): a fourth row for signed / decimal values, e.g. ± . C.
        (listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9")) + listOfNotNull(extraRow) + listOf(listOf("⌫", "0", lastKey))).forEach { row ->
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    Box(Modifier.size(width = keyW.dp, height = keyH.dp).clip(RoundedCornerShape(10.dp)).background(C.card).clickable { onKey(k) },
                        contentAlignment = Alignment.Center) {
                        Text(k, color = if (k == lastKey) accent() else C.text, fontSize = keyFont.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** Which number field has its digit pad open (one at a time). */
object DigitFieldUi {
    var open by androidx.compose.runtime.mutableStateOf<String?>(null)
}

/**
 * A number field typed with [DigitPad] (no Android keyboard): looks like the other input fields; a tap opens the pad
 * under it, the first digit replaces what was there, ✓ closes it. [maxLen] digits at most.
 */
@Composable
fun DigitField(value: String, label: String, maxLen: Int, modifier: Modifier = Modifier, openAtStart: Boolean = false, signed: Boolean = false, decimal: Boolean = false,
               onChange: (String) -> Unit) {
    val key = androidx.compose.runtime.remember { java.util.UUID.randomUUID().toString() }
    var fresh by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (openAtStart) DigitFieldUi.open = key }
    val isOpen = DigitFieldUi.open == key
    Column(modifier) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).border(if (isOpen) 2.dp else 1.dp, if (isOpen) accent() else C.line, RoundedCornerShape(6.dp))
            .clickable { DigitFieldUi.open = if (isOpen) null else key; fresh = true }.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(label, color = if (isOpen) accent() else C.muted, fontSize = 12.sp)
            Text(value.ifEmpty { " " }, color = C.text, fontSize = 18.sp)
        }
        if (isOpen) DigitPad({ k ->
            when (k) {
                "⌫" -> { onChange(value.dropLast(1)); fresh = false }
                "✓" -> DigitFieldUi.open = null
                // Signed values: ± turns the sign of the value shown (also before typing).
                "±" -> { onChange(if (value.startsWith("-")) value.drop(1) else "-$value"); fresh = false }
                // Decimal values: one point, a 0 put before it when it comes first.
                "." -> { val b = if (fresh) "" else value; if ('.' !in b) onChange((if (b.isEmpty() || b == "-") "${b}0." else "$b.").take(maxLen)); fresh = false }
                "C" -> { onChange(""); fresh = false }
                " " -> {}
                else -> { onChange(((if (fresh) "" else value) + k).take(maxLen)); fresh = false }
            }
        }, modifier = Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally),
            extraRow = if (signed || decimal) listOf(if (signed) "±" else "C", if (decimal) "." else "C", "C").distinct().let { r -> if (r.size < 3) r + List(3 - r.size) { " " } else r } else null)
    }
}


/**
 * Page title (2026-11-21 18:04): one size everywhere — the same on every page and header, whatever the Button size,
 * the settings Text size or a page's own scaling (22 dp letters, bold × Settings → "Page titles size").
 */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier, maxLines: Int = 2) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    val real = androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics.density
    // Same size on every page; set with Settings → "Page titles size" (18:05).
    val pct = app.prj007.App.instance.store.state.collectAsState().value.settings.pageTitlePct / 100f
    val sp = 22f * pct * real / (d.density * d.fontScale)
    Text(text, color = C.text, fontSize = sp.sp, lineHeight = (sp * 1.2f).sp, fontWeight = FontWeight.Bold, maxLines = maxLines,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = modifier)
}

// ---------------------------------------------------------------- Settings search: open a page at a setting

/**
 * Where a settings page should scroll when it opens (Settings search, the players' shortcuts): a setting's name
 * ([want]) and its section ([section]). The rows that carry that name report their place; the page scrolls there and
 * lights the row for 2 s ([flash]). No row found: its section; neither: the page stays at its top.
 */
object SettingsAnchor {
    var page by mutableStateOf<String?>(null)
    var want by mutableStateOf<String?>(null)
    var section by mutableStateOf<String?>(null)
    var flash by mutableStateOf<String?>(null)
    internal var wantY = Float.NaN
    internal var sectionY = Float.NaN
    fun go(page: String, setting: String?, section: String?) {
        wantY = Float.NaN; sectionY = Float.NaN; this.page = page
        want = setting?.takeIf { it.isNotEmpty() }; this.section = section?.takeIf { it.isNotEmpty() }
    }
}

/** This row is the setting / section named [key]: it reports its place when a page is asked to open there, and lights up. */
@Composable
fun Modifier.anchor(key: String): Modifier {
    val a = SettingsAnchor
    var m = this
    if (a.want == key || a.section == key) m = m.onGloballyPositioned { c ->
        val y = c.positionInRoot().y
        if (a.want == key) a.wantY = y
        if (a.section == key && a.sectionY.isNaN()) a.sectionY = y     // the first one: the section's own title
    }
    if (a.flash == key) m = m.background(accent().copy(alpha = 0.25f), RoundedCornerShape(8.dp))
    return m
}

/** On a settings page's scrolling column (before verticalScroll): scrolls to the asked setting once it's laid out. */
@Composable
fun Modifier.anchorViewport(scroll: androidx.compose.foundation.ScrollState, page: String): Modifier {
    val a = SettingsAnchor
    val top = remember { floatArrayOf(Float.NaN) }
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toPx() }
    LaunchedEffect(a.page, a.want, a.section) {
        val key = a.want; val sec = a.section
        if (a.page != page || (key == null && sec == null)) return@LaunchedEffect
        // Rows report while the page is laid out; give it a moment (the page may still be opening).
        var waited = 0
        while (waited < 1200 && (top[0].isNaN() || (key != null && a.wantY.isNaN()) || (key == null && a.sectionY.isNaN()))) {
            kotlinx.coroutines.delay(40); waited += 40
        }
        kotlinx.coroutines.delay(60)
        val ownY = a.wantY; val secY = a.sectionY
        val (y, lit) = when {
            key != null && !ownY.isNaN() -> ownY to key
            sec != null && !secY.isNaN() -> secY to sec
            else -> Float.NaN to null
        }
        a.want = null; a.section = null; a.page = null
        if (lit == null || top[0].isNaN()) { if (key != null) SettingsSearch.notFound(key); return@LaunchedEffect }
        scroll.animateScrollTo((scroll.value + y - top[0] - margin).toInt().coerceIn(0, scroll.maxValue))
        a.flash = lit
        kotlinx.coroutines.delay(2000)
        if (a.flash == lit) a.flash = null
    }
    return this.onGloballyPositioned { top[0] = it.positionInRoot().y }
}


/** A list row's height / spacing scaled by Look → "List row spacing" (one value for every list and queue). */
fun lrDp(base: Int): androidx.compose.ui.unit.Dp = (base * UiPrefs.listRowPct / 100f).dp

/** A row's small buttons (✕, ⋮) follow List row spacing too (12:01), never smaller than 22 dp (still tappable). */
fun lrBtn(): androidx.compose.ui.unit.Dp = lrDp(48).coerceIn(22.dp, 48.dp)

/** Text line height in list rows: the usual at 100 % and more, tighter below it (down to the letters' own height). */
fun lrLine(fontSp: Float): androidx.compose.ui.unit.TextUnit =
    androidx.compose.ui.unit.TextUnit(fontSp * (1.02f + 0.23f * (UiPrefs.listRowPct / 100f).coerceIn(0f, 1f)), androidx.compose.ui.unit.TextUnitType.Sp)


/**
 * Library searches (2026-11-22 11:40): the text typed is searched 2 s after the last letter — each new letter starts
 * the wait again, so the list isn't filtered (and the phone doesn't work) on every key. Emptying the box applies at once.
 */
@Composable
fun rememberDebounced(value: String, ms: Long = 2000): String {
    var out by remember { mutableStateOf(value) }
    LaunchedEffect(value) { if (value.isBlank()) out = value else { kotlinx.coroutines.delay(ms); out = value } }
    return out
}


/**
 * Helpers popping up by themselves (2026-11-28 01:15): only with Helpers on (Alarm clock settings), only on the pages
 * whose switch is on (Helpers per settings page), and each helper once per session — a long press still shows it any time.
 */
object AutoHelp {
    val PAGES = listOf("alarm" to "Alarm page", "audio" to "Audio", "playback" to "Playback & gestures", "radio" to "Radio", "video" to "Video", "subs" to "Subtitles", "look" to "Look", "library" to "Library & files",
        "vis" to "Visualisation", "clock" to "Clock aspect", "assoc" to "File associations", "logs" to "Logs", "caps" to "Phone capabilities")
    private val shown = java.util.Collections.synchronizedSet(HashSet<String>())
    fun pageOn(page: String) = app.prj007.alarm.Alarms.current.global.helpers &&
        page !in app.prj007.App.instance.store.current.settings.helpersOffPages
    fun ok(page: String, key: String): Boolean = pageOn(page) && shown.add("$page|$key")
}
