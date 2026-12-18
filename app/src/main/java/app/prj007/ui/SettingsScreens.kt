package app.prj007.ui

import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.data.ServerLog
import app.prj007.data.Zone
import app.prj007.data.Settings
import app.prj007.data.Store
import app.prj007.data.ExportCat
import java.util.Locale

/** Settings groups: id → name (the main page's links; their order is chosen in Look). */
val SETTINGS_GROUPS: List<Pair<String, String>> = listOf("audio" to "Audio", "playback" to "Playback & gestures", "video" to "Video",
    "subs" to "Subtitles", "radio" to "Radio", "look" to "Look", "library" to "Library & files", "network" to "Network, NAS and VPN", "caps" to "Phone capabilities",
    "alarm" to "Alarm clock", "vis" to "Visualisation", "backup" to "Export / import", "logs" to "Logs", "folders" to "Find media folders", "assoc" to "File associations",
    "helpers" to "Helpers", "perms" to "Android permissions")

private val GROUP_HINTS = mapOf("audio" to "Start volume, preamp, equaliser per device, ReplayGain", "playback" to "Gestures, resume, background playback",
    "video" to "Buttons, audio sync, clock, decoding, picture",
    "subs" to "Look, languages, download, sync by hand, auto sync and word recognition", "radio" to "Saving songs, radio buffer, free space", "look" to "Colours, sizes, menus, order of these links",
    "library" to "Scanning, album pictures, deleting files", "network" to "Your shares, VPN to the home NAS, SMB1, song links",
    "alarm" to "Alarms, ringing, wake check, clock aspect", "vis" to "Patterns, colours, frequencies", "backup" to "Your whole setup in one file",
    "logs" to "Errors, servers, indexing, crashes, caches", "folders" to "Search the phone, SD card and Downloads for music and videos",
    "assoc" to "Which media files and radio links open with this app",
    "helpers" to "Short explanations when you change a setting, page by page",
    "perms" to "Every permission the app uses, with what Android allows now",
    "caps" to "What this phone can do, what each use costs, battery, NAS speed, advice")

/** The main Settings page's links, in the chosen order (new groups added at the end). */
fun orderedGroups(order: List<String>): List<Pair<String, String>> {
    val byId = SETTINGS_GROUPS.toMap()
    return (order.filter { it in byId } + SETTINGS_GROUPS.map { it.first }.filter { it !in order }).map { it to byId.getValue(it) }
}

/** A link to a settings page: name, what's in it, and a coloured triangle. */
@Composable
fun SettingsLink(name: String, hint: String, onClick: () -> Unit) {
    val ex = LocalExplain.current
    Row(Modifier.anchor(name).fillMaxWidth().heightIn(min = 58.dp).combinedClickable(onClick = onClick, onLongClick = { ex(name, hint) })
        .padding(horizontal = 16.dp, vertical = (8 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (hint.isNotEmpty()) Text(hint, color = C.muted, fontSize = 13.sp)
        }
        Text("▶", color = accent(), fontSize = SYM)
    }
}

fun openSettingsGroup(nav: Navigator, id: String) = when (id) {
    "alarm" -> nav.go(Screen.AlarmSettings)
    "backup" -> nav.go(Screen.Backup)
    "folders" -> nav.go(Screen.MediaFolders)
    // VPN merged into Network, NAS and VPN (2026-11-29 settings review): old links land there.
    "vpn" -> nav.go(Screen.SettingsGroup("network"))
    else -> nav.go(Screen.SettingsGroup(id))
}

@Composable
fun SettingsScreen(nav: Navigator) {
    val store = App.instance.store
    val st by store.state.collectAsState()
    val s = st.settings
    fun set(n: Settings) = store.update { it.copy(settings = n) }
    val scroll = rememberScrollState()
    val ctxV = LocalContext.current
    val explainNow = LocalExplain.current
    Column(Modifier.fillMaxSize()) {
        // The version is on top of every settings page now (2026-12-06), at the title's right.
        BackHeader("Settings", nav)
        // Search every settings page (2026-11-22 07:19): each result opens its page at that setting.
        val q = SettingsSearch.query
        SmallSearchBar(q, { SettingsSearch.query = it }, "Search settings", count = if (q.isBlank()) 0 else SettingsSearch.results(q).size,
            modifier = Modifier.padding(horizontal = 20.dp), onClose = { SettingsSearch.query = "" })
        // The last 6 searches (07:26): a tap searches it again, ✕ removes it from the history.
        val past = SettingsSearch.history
        if (past.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            past.forEach { w ->
                Row(Modifier.height(26.dp).clip(RoundedCornerShape(13.dp)).background(if (w == q.trim()) accent().copy(alpha = 0.25f) else C.card2),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(w, color = C.text, fontSize = 12.sp, maxLines = 1,
                        modifier = Modifier.clickable { SettingsSearch.query = w }.padding(start = 10.dp, end = 4.dp))
                    Text("✕", color = C.muted, fontSize = 22.sp, modifier = Modifier.clickable { SettingsSearch.forget(w) }.padding(start = 2.dp, end = 9.dp))
                }
            }
        }
        Column(Modifier.weight(1f).anchorViewport(scroll, "main").scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            if (q.isNotBlank()) { SettingsSearchResults(nav, q); return@Column }
            // Touch guard (2026-11-28 11:21): one reaction delay for the players' buttons and every settings page and
            // sub-page — on top of the main Settings page, in its own box.
            CardBox {
                ValueSlider("Touch guard", if (s.touchGuardMs == 0) "Off: buttons act on a plain tap"
                    else "Player buttons and every settings page act after a ${s.touchGuardMs} ms touch without sliding",
                    if (s.touchGuardMs == 0) "Off" else "${s.touchGuardMs} ms", s.touchGuardMs, 0..300, 10,
                    onFirst = { if (AutoHelp.ok("playback", "Touch guard")) explainNow("Touch guard", "") }) { set(s.copy(touchGuardMs = it)) }
            }
            CardBox {
                orderedGroups(s.settingsOrder).forEachIndexed { i, (id, name) ->
                    if (i > 0) Divider()
                    SettingsLink(name, if (id == "alarm" && !app.prj007.alarm.Alarms.state.collectAsState().value.global.systemOn) "Off — the alarm system is switched off"
                        else GROUP_HINTS[id] ?: "") { openSettingsGroup(nav, id) }
                }
            }
            // The whole alarm system on / off (big button).
            AlarmSystemButton()
            CardBox {
                SettingsLink("Launch the setup wizard", "Permissions and the important settings, page by page") { nav.go(Screen.Wizard()) }
            }
            CardBox {
                SettingsLink("Text size and spacing", "Text size, page titles size and vertical spacing: in Look → Sizes and spacing") { SettingsAnchor.go("look", "Text size", "Sizes and spacing"); nav.go(Screen.SettingsGroup("look")) }
            }
            Text("Long-press any setting for an explanation", color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            // About and licences (2026-11-29 settings review): the version and the bundled libraries.
            SectionTitle("About and licences")
            CardBox {
                ValueRow("prj007", "Version ${App.VERSION}", "") {}
                Divider()
                ValueRow("Playback", "Media3 — Apache 2.0 · FFmpeg — LGPL", "") {}
                Divider()
                ValueRow("MP3 encoder", "LAME ${app.prj007.sources.radio.Mp3Encoder.version} — LGPL, bundled unchanged as libmp3lame.so (lame.sourceforge.io); saves radio songs as MP3", "") {}
            }
            Box(Modifier.height((16 * sg()).dp))
        }
    }
}

/** One settings page (opened from the main Settings page, or by a player's settings symbol). */
@Composable
fun SettingsGroupScreen(nav: Navigator, id: String) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BackHeader(SETTINGS_GROUPS.toMap()[id] ?: "Settings", nav)
        // Android permissions: a double tap on the page scrolls back to the top (2026-11-29 16:01).
        if (id == "perms") {
            val up = PermsPage.toTop
            LaunchedEffect(up) { if (up > 0) scroll.animateScrollTo(0) }
            DisposableEffect(Unit) { PermsPage.nextFrom = 0; onDispose { } }
        }
        Column(Modifier.weight(1f).anchorViewport(scroll, id).scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            SettingsGroupBody(nav, id)
            Box(Modifier.height(24.dp))
        }
    }
}

/** The settings of one group (also shown on the setup wizard's pages). */
@Composable
fun ColumnScope.SettingsGroupBody(nav: Navigator, id: String) {
    val store = App.instance.store
    val st by store.state.collectAsState()
    val s = st.settings
    fun set(n: Settings) = store.update { it.copy(settings = n) }
    val ctxV = LocalContext.current
    val explainNow = LocalExplain.current
    var deleteFile by remember { mutableStateOf(false) }
    if (deleteFile) DeleteFileDialog { deleteFile = false }
            when (id) {
                "playback" -> {
            SectionTitle("Gestures")
            CardBox {
                ToggleRow("Volume swipe", "Video: right half, vertical · songs / radio sideways: left side up to the picture", s.volumeSwipe) { set(s.copy(volumeSwipe = it)) }; Divider()
                ToggleRow("Brightness swipe", "Left half, vertical", s.brightnessSwipe) { set(s.copy(brightnessSwipe = it)) }; Divider()
                ValueSlider("Double-tap seek", "Left / right edge", "${s.doubleTapSeekSec} s", s.doubleTapSeekSec, 5..60, 5) { set(s.copy(doubleTapSeekSec = it)) }
                // (Long press on the video now shows its details; the speed is chosen with the speed button.)
            }
            SectionTitle("Playback")
            CardBox {
                ToggleRow("Resume where I left off", "Videos only, per file — songs always start from the beginning", s.resume) { set(s.copy(resume = it)) }; Divider()
                ToggleRow("Keep playing when the app is in the background", "Music, radio and a video's sound go on, with the notification controls", s.backgroundAudio) { set(s.copy(backgroundAudio = it)) }; Divider()
                // 292: what the sleep timer does at its end.
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("When the sleep timer ends", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("When the sleep timer ends").explain("When the sleep timer ends"))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                        listOf("stop" to "Stop playing", "exit" to "Exit the app").forEach { (m, l) ->
                            Pill(l, selected = s.sleepAction == m, filled = s.sleepAction == m) { set(s.copy(sleepAction = m)) }
                        }
                    }
                    Text(if (s.sleepAction == "exit") "The sound fades out, then the app closes as Exit does (on charge, the app's clock screen saver shows)."
                        else "The sound fades out, then the player pauses — songs, radio or video; the app stays open, ready to go on. On charge the full-screen clock stays on.", color = C.muted, fontSize = 12.sp)
                }
                Divider()
                // Re-checked each time the page is shown (the answer is given in Android's own window).
                val bctx = androidx.compose.ui.platform.LocalContext.current
                @Suppress("UNUSED_VARIABLE") val back = resumeTick()
                val free = Battery.unrestricted(bctx)
                ToggleRow("Android lets the app run in the background (battery)", if (free) "Battery: Unrestricted — playlists go on while you use other apps"
                    else "Battery saver may stop playback between songs in the background", free) { Battery.ask(bctx) }
            }
                }
                "audio" -> {
            SoundSettings(s, nav, ::set)
            // Sound check lives in Logs; linked here too (2026-11-29 settings review).
            CardBox {
                ValueRow("Sound check", "Measures what really happens to the song playing on this phone — in Logs", "Open") { SettingsAnchor.go("logs", "Sound check", null); nav.go(Screen.SettingsGroup("logs")) }
            }
                }
                "video" -> {
            CardBox {
                ValueRow("Scrolling names", "Autoscroll speed of long names: now in Look → Scrolling names", "Open") { SettingsAnchor.go("look", null, "Scrolling names"); nav.go(Screen.SettingsGroup("look")) }
            }
            // On-screen buttons size (2026-11-21 17:13): the video player's buttons (side columns sideways, under the
            // picture upright) — bigger or smaller together, always against the edges and touching each other.
            // Audio sync per Bluetooth device (2026-11-29 20:47): the same values the player's Sound tile sets (request 318), here too.
            run {
                val pl = App.instance.player
                val devs = (st.audioOffsets.keys.filter { it.startsWith("vbt:") }.map { it.removePrefix("vbt:") } +
                    listOfNotNull(pl.currentOutputName.takeIf { it.isNotEmpty() && pl.onBluetoothNow() })).distinct()
                SectionTitle("Audio sync (Bluetooth)")
                CardBox { Column(Modifier.padding(horizontal = 8.dp, vertical = (6 * sg()).dp), verticalArrangement = Arrangement.spacedBy((3 * sg()).dp)) {
                    Text("Sound forward for videos on each Bluetooth device — the same value as the video player's Sound tile; every video on that device starts with it.",
                        color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 8.dp).explain("Audio sync (Bluetooth)"))
                    if (devs.isEmpty()) Text("No Bluetooth device yet: play a video on one and set it with the Sound tile, or connect one.", color = C.muted, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    devs.forEach { d ->
                        val ms = st.audioOffsets["vbt:$d"] ?: 0L
                        val secs = (-ms / 1000f).coerceIn(0f, 3f)
                        SliderArea(d + if (d == pl.currentOutputName) " · in use" else "", String.format(java.util.Locale.US, "%.2f s", secs),
                            onValue = { pl.setDeviceSync(d, 0L) }) {
                            ThinSlider(secs, { x -> pl.setDeviceSync(d, -(Math.round(x * 100f) * 10L)) }, valueRange = 0f..3f)
                        }
                    }
                } }
            }
            SectionTitle("On-screen buttons")
            var vidHelp by remember { mutableStateOf("") }
            val helpersV = app.prj007.alarm.Alarms.state.collectAsState().value.global.helpers
            CardBox {
                Column(Modifier.explain("On screen buttons size").padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("On screen buttons size", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("On screen buttons size").weight(1f))
                        Text("${s.videoBtnPct} %", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(videoBtnPct = 100)) }) { Text("Reset") }
                    }
                    ThinSlider(s.videoBtnPct.toFloat(), { v -> set(s.copy(videoBtnPct = (Math.round(v / 5f) * 5).coerceIn(60, 160))) }, valueRange = 60f..160f)
                    Text("The video player's tiles held sideways (Subtitles, Sound, Picture · Speed, Browse, Sleep); never larger than the screen allows.",
                        color = C.muted, fontSize = 12.sp)
                }
                Divider()
                // Clock on the video picture (2026-11-22 13:23): time only, top-left, always while a video plays.
                // 19:32: the video player's pop-ups and panels have their own opacity, apart from Look's (songs / radio).
                ValueSlider("Pop-up opacity on the video", "The video player's windows and panels (subtitles, sound, picture, sync…); the picture behind is never darkened",
                    "${s.syncPanelOpacity} %", s.syncPanelOpacity / 5, 4..20, 1) { v -> set(s.copy(syncPanelOpacity = v * 5)) }
                ToggleRow("Clock on the video", "The time in a corner of the picture · also in the player: Picture → Clock on the picture", s.videoClock) { v ->
                    set(s.copy(videoClock = v)); if (helpersV && AutoHelp.ok("video", "Clock on the video")) vidHelp = "Clock on the video" }
                if (s.videoClock) Column(Modifier.padding(horizontal = 16.dp, vertical = (6 * sg()).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Clock size", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Clock size").weight(1f).explain("Clock on the video"))
                        Text("${s.videoClockPct} %", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(videoClockPct = 100)) }) { Text("Reset") }
                    }
                    ThinSlider(s.videoClockPct.toFloat(), { v -> set(s.copy(videoClockPct = (Math.round(v / 10f) * 10).coerceIn(50, 250))) }, valueRange = 50f..250f,
                        onHoldStill = { if (helpersV && AutoHelp.ok("video", "Clock on the video")) vidHelp = "Clock on the video" })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Clock opacity", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Clock opacity").weight(1f).explain("Clock on the video"))
                        Text("${s.videoClockAlpha} %", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(videoClockAlpha = 80)) }) { Text("Reset") }
                    }
                    ThinSlider(s.videoClockAlpha.toFloat(), { v -> set(s.copy(videoClockAlpha = (Math.round(v / 5f) * 5).coerceIn(20, 100))) }, valueRange = 20f..100f,
                        onHoldStill = { if (helpersV && AutoHelp.ok("video", "Clock on the video")) vidHelp = "Clock on the video" })
                    // 13:25: any corner, the digits' colour (full colour editor), a grey shadow.
                    Text("Clock corner", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Clock corner").padding(top = 6.dp).explain("Clock on the video"))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("tl" to "↖ Top left", "tr" to "↗ Top right", "bl" to "↙ Bottom left", "br" to "↘ Bottom right").forEach { (k, l) ->
                            Pill(l, selected = s.videoClockCorner == k, filled = s.videoClockCorner == k) { set(s.copy(videoClockCorner = k)); if (helpersV && AutoHelp.ok("video", "Clock on the video")) vidHelp = "Clock on the video" }
                        }
                    }
                    var clockColour by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Digits colour", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Digits colour").weight(1f).explain("Clock on the video"))
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(s.videoClockColor)).border(1.dp, C.muted, CircleShape))
                        Text("+ Create", color = WIZ_GREEN, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, WIZ_GREEN, RoundedCornerShape(10.dp))
                                .clickable { clockColour = true }.padding(horizontal = 10.dp, vertical = (4 * sg()).dp))
                        STextButton({ set(s.copy(videoClockColor = 0xFFFFFFFFL)) }) { Text("White") }
                    }
                    if (clockColour) ColorPickDialog(s.videoClockColor, onDismiss = { clockColour = false }, title = "Colour of the clock on the video") { c ->
                        set(s.copy(videoClockColor = c)); clockColour = false; if (helpersV && AutoHelp.ok("video", "Clock on the video")) vidHelp = "Clock on the video" }
                }
                if (s.videoClock) ToggleRow("Clock shadow", "A grey shadow under the digits", s.videoClockShadow) { v ->
                    set(s.copy(videoClockShadow = v)); if (helpersV && AutoHelp.ok("video", "Clock on the video")) vidHelp = "Clock on the video" }
                if (s.videoClock && s.videoClockShadow) Column(Modifier.padding(horizontal = 16.dp, vertical = (6 * sg()).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Shadow intensity", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Shadow intensity").weight(1f).explain("Clock on the video"))
                        Text("${s.videoClockShadowPct} %", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(videoClockShadowPct = 70)) }) { Text("Reset") }
                    }
                    ThinSlider(s.videoClockShadowPct.toFloat(), { v -> set(s.copy(videoClockShadowPct = (Math.round(v / 5f) * 5).coerceIn(10, 100))) }, valueRange = 10f..100f,
                        onHoldStill = { if (helpersV && AutoHelp.ok("video", "Clock on the video")) vidHelp = "Clock on the video" })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Shadow width", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Shadow width").weight(1f).explain("Clock on the video"))
                        Text("${s.videoClockShadowW} dp", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(videoClockShadowW = 3)) }) { Text("Reset") }
                    }
                    ThinSlider(s.videoClockShadowW.toFloat(), { v -> set(s.copy(videoClockShadowW = Math.round(v).coerceIn(1, 12))) }, valueRange = 1f..12f, steps = 10,
                        onHoldStill = { if (helpersV && AutoHelp.ok("video", "Clock on the video")) vidHelp = "Clock on the video" })
                }
            }
            if (vidHelp.isNotEmpty()) HelperDialog(vidHelp, SettingHelp.text(vidHelp, "")) { vidHelp = "" }
            SectionTitle("Picture")
            run {
                var vHelp by remember { mutableStateOf("") }
                if (vHelp.isNotEmpty()) HelperDialog(vHelp, SettingHelp.text(vHelp, "")) { vHelp = "" }
                // What the playing video uses right now (Automatic chooses it per video).
                App.instance.player.state.collectAsState().value
                val now = App.instance.player.videoNow()
                val enc = now?.let { n -> listOf(n.codec.uppercase(), if (n.w > 0) "${n.w}×${n.h}" else "").filter { it.isNotEmpty() }.joinToString(" ") }.orEmpty()
                @Composable fun NowLine(text: String) = Text(text, color = accent(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                // A video is playing: the choice is for that video file only (kept with it); otherwise it's the default for all.
                val vItem = App.instance.player.state.value.item?.takeIf { !it.isMusic && !it.isRadio }
                val fileDec = vItem?.let { app.prj007.player.VideoAuto.manualDecoder(it.uri) }.orEmpty()
                val decSel = fileDec.ifEmpty { s.videoDecoder }
                var refresh by remember { mutableStateOf(0) }; refresh
                fun named(v: String) = when (v) { "hw" -> "Phone's decoder"; "sw" -> "FFmpeg"; else -> "Automatic" }
                fun pick(k: String, v: String, helpKey: String) {
                    if (vItem != null) {
                        app.prj007.player.VideoAuto.setStr(vItem.uri, k, v)
                        // Hardware / Software chosen by hand on more than 5 videos: it becomes the default for new videos.
                        if (k == "dec" && (v == "hw" || v == "sw") && s.videoDecoder != v) {
                            val n = app.prj007.player.VideoAuto.files().count { app.prj007.player.VideoAuto.manualDecoder(it) == v }
                            if (n > 5) { set(s.copy(videoDecoder = v)); ShortNote.show("${named(v)} chosen for $n videos: now the default for new videos") }
                        }
                    } else set(s.copy(videoDecoder = v))
                    refresh++
                    App.instance.player.reloadVideo()       // the playing video (if any) reopens at the same spot with it
                    if (AutoHelp.ok("video", helpKey)) vHelp = helpKey
                }
                val forWhat = if (vItem != null) "For this video (kept with the file)" else "Default for all videos"
                CardBox {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                        Text("Video decoding", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Video decoding").explain("Video decoding"))
                        Text("$forWhat · Automatic: the phone's decoder, FFmpeg when the phone can't (and for this video from then on)", color = C.muted, fontSize = 13.sp)
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy((6 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                            listOf("auto" to "Automatic", "hw" to "Phone's decoder", "sw" to "FFmpeg").forEach { (m, l) ->
                                Pill(l, selected = decSel == m, filled = decSel == m) { if (decSel != m || (vItem != null && fileDec.isEmpty())) pick("dec", m, "Video decoding") }
                            }
                        }
                        NowLine(if (now == null) "Now: no video playing" else "Now: " + (if (now.software) "FFmpeg" else "the phone's decoder") +
                            (if (decSel == "auto") " (chosen automatically)" else "") + (if (enc.isNotEmpty()) " · $enc" else ""))
                        if (vItem != null) Text("Default for other videos: " + named(s.videoDecoder), color = C.muted, fontSize = 12.sp)
                    }
                }
            }
            // Every subtitle setting has its own page since 2026-12-18 (request 368).
            SectionTitle("Subtitles")
            CardBox {
                ValueRow("Subtitles", "Look, languages, download, sync by hand, auto sync and word recognition — their own page", "Open") { nav.go(Screen.SettingsGroup("subs")) }
            }
            SectionTitle("Rotation")
            // Auto-rotate is set once, in Look → Sizes and spacing (2026-11-29 settings review).
            CardBox {
                ValueRow("Auto-rotate", if (s.autoRotate) "On: the app turns with the phone — set in Look" else "Off: stays upright (videos still turn with the rotate button) — set in Look",
                    "Open") { SettingsAnchor.go("look", null, "Scrolling names"); nav.go(Screen.SettingsGroup("look")) }
            }
                }
                "subs" -> {
            // Subtitles (2026-12-18 19:22, request 368: "a subtitles settings page providing over there everything regarding
            // subtitles and grouped by cards"): what was on the Video page, grouped, plus word recognition (367).
            var subHelp by remember { mutableStateOf("") }
            if (subHelp.isNotEmpty()) HelperDialog(subHelp, SettingHelp.text(subHelp, "")) { subHelp = "" }
            // Look (2026-11-21 16:21): with a preview shaped like the video.
            SectionTitle("Subtitle format")
            CardBox { SubtitleFormatSettings() }
            SectionTitle("Languages")
            CardBox {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                    Text("Preferred languages", color = C.muted, fontSize = 13.sp, modifier = Modifier.anchor("Preferred languages").explain("Preferred languages"))
                    Field("Preferred languages (e.g. en, es)", s.subLangs.joinToString(", ")) { v ->
                        set(s.copy(subLangs = v.split(',', ' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }))
                    }
                }
            }
            SectionTitle("Download (OpenSubtitles)")
            CardBox {
                ToggleRow("Auto-download missing subtitles", "When a movie has none in your languages", s.autoDownloadSubs) { set(s.copy(autoDownloadSubs = it)) }
                Divider()
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                    // Helper: how to get the account, the API key and what username / password are for.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("OpenSubtitles.com account (free). Create an API key under your profile → API consumers.", color = C.muted, fontSize = 13.sp,
                            modifier = Modifier.weight(1f).explain("OpenSubtitles account"))
                        Text("How?", color = accent(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { subHelp = "OpenSubtitles account" }.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                    Field("API key", s.osApiKey, password = true) { set(s.copy(osApiKey = it.trim())) }
                    Field("Username", s.osUser) { set(s.copy(osUser = it.trim())) }
                    Field("Password", s.osPassword, password = true) { set(s.copy(osPassword = it)) }
                    Text("Every exchange with OpenSubtitles (and its reasons when it refuses) is in Logs → Network → opensubtitles.", color = C.muted, fontSize = 12.sp)
                }
            }
            SectionTitle("Sync by hand")
            CardBox {
                // "Which line did you hear?" (request 318): the time taken off the moment Heard the line was pressed.
                ValueSlider("Reaction time for quick sync", "Taken off the moment you press Heard the line: the line had already started",
                    "%.1f s".format(java.util.Locale.US, s.quickSyncReactMs / 1000f), s.quickSyncReactMs / 100, 0..30, 1) { v -> set(s.copy(quickSyncReactMs = v * 100)) }
            }
            SectionTitle("Auto sync")
            CardBox {
                // Automatic subtitle sync (request 338): how often the sound is matched to the lines.
                ValueSlider("Auto sync check every", "Matches the speech (and the words, below) to the subtitle's lines and re-syncs when they drift",
                    if (s.autoSubSyncMin == 0) "Off" else "${s.autoSubSyncMin} min", s.autoSubSyncMin, 0..30, 1) { v -> set(s.copy(autoSubSyncMin = v)) }
                Divider()
                WordsSyncCard(s, ::set) { subHelp = it }
                Divider()
                ValueRow("Subtitle sync log", "Each check step by step: what was heard, matched and applied", "Open") { nav.go(Screen.LogPage(app.prj007.player.PlayerController.SYNC_LOG)) }
            }
                }
                "radio" -> {
            CardBox {
                ValueRow("Scrolling names", "Autoscroll speed of long names: now in Look → Scrolling names", "Open") { SettingsAnchor.go("look", null, "Scrolling names"); nav.go(Screen.SettingsGroup("look")) }
            }
            // Radio songs saved from the player (station menu → Save this song).
            SectionTitle("Saved songs")
            CardBox {
                val sctx = LocalContext.current
                val pickSave = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
                    if (uri != null) try {
                        sctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        set(s.copy(saveFolder = uri.toString()))
                    } catch (_: Exception) {}
                }
                // Saving root: raw/ and mp3/ are made inside it. Default: the root of the phone music library.
                var root by remember { mutableStateOf("") }
                LaunchedEffect(Unit) { root = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.prj007.sources.radio.RadioCapture.libraryRoot(sctx).second } }
                val chosen = s.saveFolder.isNotEmpty()
                val rootShown = (if (chosen) android.net.Uri.decode(s.saveFolder).substringAfterLast(':').ifEmpty { "Chosen folder" } else root.ifEmpty { "…" }).trimEnd('/') + "/"
                ValueRow("Saving root: $rootShown",
                    "Saved radio songs go into two folders here: ${rootShown}raw (as the station sends them) and ${rootShown}mp3 (re-encoded, LAME V0). " +
                        if (chosen) "Chosen by you." else "Now the root of your phone music library, found from where its songs are.",
                    "Change") { pickSave.launch(null) }
                if (chosen) { Divider(); ValueRow("Use the library root again", "Forget the chosen folder: saved radio songs go to ${root.ifEmpty { "the library root" }.trimEnd('/')}/ again", "Reset") { set(s.copy(saveFolder = "")) } }
                Divider()
                ValueRow("Format", if (s.saveFormat == "original") "As the station sends it (MP3 as is, AAC as .m4a)" else "Re-encoded, best VBR quality",
                    if (s.saveFormat == "original") "Original" else "MP3 V0") { set(s.copy(saveFormat = if (s.saveFormat == "original") "mp3" else "original")) }
                Divider()
                ValueRow("Keep radio ready to save", "Records the playing station (a second connection: double data). " + when (s.radioCapture) {
                    "always" -> "Any network, mobile data included: never interrupted, dropped or deleted when the network changes"
                    "off" -> "Off: songs can't be saved"
                    else -> "Wi-Fi only: when Wi-Fi goes, kept if it's back within the radio buffer (${s.radioBufferMin} min), else deleted"
                },
                    when (s.radioCapture) { "always" -> "Always"; "off" -> "Off"; else -> "Wi-Fi only" }) {
                    set(s.copy(radioCapture = when (s.radioCapture) { "wifi" -> "always"; "always" -> "off"; else -> "wifi" }))
                }
                Divider()
                // Radio buffer: the last N minutes kept for saving, and how long a lost connection may take to come back.
                Column(Modifier.explain("Radio buffer").padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    Text("Radio buffer: ${s.radioBufferMin} min", color = C.text, fontSize = 15.sp)
                    Text("The last ${s.radioBufferMin} min are kept for saving (longer while a song is being saved); a lost connection back within ${s.radioBufferMin} min keeps the recording",
                        color = C.muted, fontSize = 13.sp)
                    var v by remember { mutableStateOf(s.radioBufferMin.toFloat()) }
                    ThinSlider(v, { v = it }, valueRange = 1f..20f, steps = 18,
                        onValueChangeFinished = { set(s.copy(radioBufferMin = Math.round(v).coerceIn(1, 20))) })
                }
                Divider()
                // 2026-12-06: a stalled station (buffer used up) waits and reconnects this long before the next station.
                ValueSlider("Wait before the next station", "When a station's sound stops (its buffer used up), it reconnects every 5 s for this long before the next station of the list plays",
                    "${s.radioRetrySec} s", s.radioRetrySec, 5..30, 1) { set(s.copy(radioRetrySec = it)) }
                Divider()
                // Free space: under X GB free, recordings may use Y % of it (every decision is said and logged).
                ValueSlider("Free space limit", (if (s.spaceUnderGb == 0) "Off: recordings use any free space"
                    else "When under ${s.spaceUnderGb} GB free, recordings use at most ${s.spacePercent} % of it") + " · never any recording under 2 GB free",
                    if (s.spaceUnderGb == 0) "Off" else "< ${s.spaceUnderGb} GB", s.spaceUnderGb, 0..200, 5) { set(s.copy(spaceUnderGb = it)) }
                if (s.spaceUnderGb > 0) {
                    Divider()
                    ValueSlider("Share of free space", "Recordings (kept minutes and saves) may use", "${s.spacePercent} %", s.spacePercent, 10..90, 5) { set(s.copy(spacePercent = it)) }
                }
                Divider()
                var savedList by remember { mutableStateOf(false) }
                if (savedList) SavedSongsDialog { savedList = false }
                ValueRow("Saved songs", "Play or delete the songs saved from the radio", "Open") { savedList = true }
                Divider()
                ValueRow("Saved songs log", "Each song saved, or why not", "Open") { nav.go(Screen.LogPage("saved-songs")) }
                // MP3 encoder: now under About and licences on the main Settings page (2026-11-29 settings review).
            }
                }
                "look" -> {
            // Look in subsections (2026-11-29 15:40 settings review): sizes, players, floating button, pop-ups and menus,
            // colours, alarm rows, scrolling names, order of the Settings links.
            val helpersOn = app.prj007.alarm.Alarms.state.collectAsState().value.global.helpers
            var lookHelp by remember { mutableStateOf("") }
            var swEdit by remember { mutableStateOf("") }
            val accArgb = accent().toArgb().toLong() and 0xFFFFFFFFL
            SectionTitle("Sizes and spacing")
            CardBox {
                ToggleRow("Auto-rotate", "On: the app turns with the phone · Off: stays upright (videos still turn with the rotate button)", s.autoRotate) { set(s.copy(autoRotate = it)) }
                Divider()
                // All long lists: the bar on the right; drag it (or touch the right edge) to jump anywhere fast.
                ValueSlider("Scroll bar width", "All lists: drag the bar on the right edge to scroll fast", "${s.scrollbarPx} px", s.scrollbarPx, 4..9) { set(s.copy(scrollbarPx = it)) }
            }
            CardBox {
                Column(Modifier.explain("Button size").padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Button size", color = C.text, modifier = Modifier.anchor("Button size"), fontSize = 15.sp)
                            Text("Every symbol button and its tap area, everywhere in the app", color = C.muted, fontSize = 13.sp)
                        }
                        Text("${s.buttonScale}%", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(buttonScale = 75)) }) { Text("Reset") }
                    }
                    ThinSlider(s.buttonScale.toFloat(), { v -> set(s.copy(buttonScale = (Math.round(v / 5f) * 5).coerceIn(50, 125))) }, valueRange = 50f..125f)
                    Text("75 % = 25 % smaller than standard (default) · 100 % = standard Android size", color = C.muted, fontSize = 13.sp)
                }
            }
            // Text size of the settings pages, the wizard, the help guide and the helper pop-ups (only a slider).
            var sizeHelp by remember { mutableStateOf(false) }
            CardBox {
                Column(Modifier.explain("Text size").padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Text size", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Text size").weight(1f))
                        Text("${s.settingsTextPct} %", color = accent(), fontWeight = FontWeight.SemiBold)
                    }
                    ThinSlider(s.settingsTextPct.toFloat(), { v -> set(s.copy(settingsTextPct = (Math.round(v / 5f) * 5).coerceIn(70, 160))) }, valueRange = 70f..160f,
                        onHoldStill = { if (helpersOn && AutoHelp.ok("look", "sizeHelp")) sizeHelp = true })
                }
            }
            // Page titles size (18:05): one size for every page title in the app.
            CardBox {
                Column(Modifier.explain("Page titles size").padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Page titles size", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Page titles size").weight(1f))
                        Text("${s.pageTitlePct} %", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(pageTitlePct = 100)) }) { Text("Reset") }
                    }
                    ThinSlider(s.pageTitlePct.toFloat(), { v -> set(s.copy(pageTitlePct = (Math.round(v / 5f) * 5).coerceIn(60, 180))) }, valueRange = 60f..180f)
                }
            }
            var gapHelp by remember { mutableStateOf(false) }
            CardBox {
                Column(Modifier.explain("Vertical spacing").padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Vertical spacing", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Vertical spacing").weight(1f))
                        Text("${s.settingsGapPct} %", color = accent(), fontWeight = FontWeight.SemiBold)
                    }
                    ThinSlider(s.settingsGapPct.toFloat(), { v -> set(s.copy(settingsGapPct = (Math.round(v / 5f) * 5).coerceIn(40, 160))) }, valueRange = 40f..160f,
                        onHoldStill = { if (helpersOn && AutoHelp.ok("look", "gapHelp")) gapHelp = true })
                }
            }
            if (gapHelp) HelperDialog("Vertical spacing", SettingHelp.text("Vertical spacing", ""), extra = {
                Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card)) {
                    listOf("Sample setting" to "The line under it", "Another setting" to "Its explanation").forEachIndexed { i, (t, h) ->
                        if (i > 0) Divider()
                        Column(Modifier.fillMaxWidth().heightIn(min = (48 * s.settingsGapPct / 100f).dp).padding(horizontal = 14.dp, vertical = (5 * s.settingsGapPct / 100f).dp)) {
                            Text(t, color = C.text, fontSize = 15.sp); Text(h, color = C.muted, fontSize = 13.sp)
                        }
                    }
                }
            }) { gapHelp = false }
            if (sizeHelp) HelperDialog("Text size", SettingHelp.text("Text size", ""), extra = {
                Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(C.card).padding(12.dp)) {
                    Text("Sample setting", color = C.text, modifier = Modifier.anchor("Sample setting"), fontSize = 15.sp)
                    Text("The line under a setting looks like this, at ${s.settingsTextPct} %.", color = C.muted, fontSize = 13.sp)
                }
            }) { sizeHelp = false }
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    // One spacing for every list and queue (2026-11-22 09:12).
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("List row spacing", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("List row spacing").weight(1f).explain("List row spacing"))
                        Text("${s.listRowPct} %", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(listRowPct = 70)) }) { Text("Reset") }
                    }
                    ThinSlider(s.listRowPct.toFloat(), { v -> set(s.copy(listRowPct = (Math.round(v / 5f) * 5).coerceIn(5, 160))) }, valueRange = 5f..160f,
                        onHoldStill = { if (helpersOn && AutoHelp.ok("look", "List row spacing")) lookHelp = "List row spacing" })
                    Text("Every list and queue: queue, Up next (songs and videos), playlists, folders, Songs, Videos, radio stations", color = C.muted, fontSize = 12.sp)
                }
            }
            SectionTitle("Players")
            CardBox {
                ValueSlider("Up next songs on the player", "", "${s.upNextCount}", s.upNextCount, 0..20) { set(s.copy(upNextCount = it)) }
            }
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    // Order of the player rows, songs and radio apart.
                    // Songs / Radio / Both ("Both": one order for the rows the two players share).
                    var rowsMode by rememberKept("look.rowsMode", "song")
                    Text("Order of the player rows", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Order of the player rows").padding(top = 10.dp).explain("Order of the player rows"))
                    Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                        listOf("song" to "Songs", "radio" to "Radio", "video" to "Video", "both" to "All").forEach { (m, l) -> Pill(l, selected = rowsMode == m, filled = rowsMode == m) { rowsMode = m } }
                    }
                    if (rowsMode == "video") Text("Video player upright: the rows under the picture", color = C.muted, fontSize = 13.sp)
                    if (rowsMode == "both") Text("Songs, Radio and Video: the video player's Title, Play buttons and Up next follow the same order", color = C.muted, fontSize = 13.sp)
                    val rowRadio = rowsMode == "radio"
                    val rowAll = if (rowsMode == "video") videoRowOrder(s) else playerRowOrderAll(s, rowRadio)
                    fun saveRows(l: List<String>) {
                        set(when (rowsMode) {
                            "video" -> s.copy(rowOrderVideo = l)
                            "radio" -> s.copy(rowOrderRadio = l)
                            // All (07:46 / 07:47): songs, radio and the video player — the video rows that match (title, play
                            // buttons, Up next) take the same order among themselves; its other rows keep their places.
                            "both" -> s.copy(rowOrderSong = l, rowOrderRadio = l.filter { it in PLAYER_RADIO_ROWS },
                                rowOrderVideo = if (l.isEmpty()) emptyList() else videoRowsLike(l, videoRowOrder(s)))
                            else -> s.copy(rowOrderSong = l)
                        })
                        if (helpersOn && AutoHelp.ok("look", "Order of the player rows")) lookHelp = "Order of the player rows"
                    }
                    // Drag (≡ or long press) to reorder (11:28). A list only for ordering has no ✕ (11:32).
                    DragOrderList(rowAll, { (if (rowsMode == "video") VIDEO_ROW_NAMES[it] else PLAYER_ROW_NAMES[it]) ?: it }, onOrder = { l -> saveRows(l) })
                    STextButton({ saveRows(emptyList()) }) { Text("Reset order", color = accent()) }
                    // Gap between the player's rows.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Player rows spacing", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Player rows spacing").weight(1f).explain("Player rows spacing"))
                        Text("${s.playerGap} dp", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(playerGap = 4)) }) { Text("Reset") }
                    }
                    ThinSlider(s.playerGap.toFloat(), { v -> set(s.copy(playerGap = Math.round(v).coerceIn(0, 16))) }, valueRange = 0f..16f, steps = 15,
                        onHoldStill = { if (helpersOn && AutoHelp.ok("look", "Player rows spacing")) lookHelp = "Player rows spacing" })
                    // Upright player: the clock / album picture hide while scrolling (on) or not (off: clock pinned), and for how long.
                    // Clock / Picture / Both ("Both": one switch and one time for the two).
                    var hideMode by rememberKept("look.hideMode", "clock")
                    Text("Hiding while scrolling", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Hiding while scrolling").padding(top = 10.dp).explain("Hide the clock while scrolling"))
                    Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                        listOf("clock" to "Clock", "cover" to "Picture", "both" to "All").forEach { (m, l) -> Pill(l, selected = hideMode == m, filled = hideMode == m) { hideMode = m } }
                    }
                    val hideOn = when (hideMode) { "clock" -> s.clockAutoHide; "cover" -> s.coverAutoHide; else -> s.clockAutoHide && s.coverAutoHide }
                    val hideSecV = when (hideMode) { "cover" -> s.coverHideSec; else -> s.clockHideSec }
                    val hideLabel = when (hideMode) { "clock" -> "Hide the clock while scrolling"; "cover" -> "Hide the album picture while scrolling"; else -> "Hide the clock and picture while scrolling" }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(hideLabel, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f).explain(if (hideMode == "cover") "Hide the album picture while scrolling" else "Hide the clock while scrolling"))
                        AppSwitch(hideOn, { v ->
                            set(when (hideMode) { "clock" -> s.copy(clockAutoHide = v); "cover" -> s.copy(coverAutoHide = v); else -> s.copy(clockAutoHide = v, coverAutoHide = v) })
                            if (helpersOn && AutoHelp.ok("look", "hide-" + hideMode)) lookHelp = if (hideMode == "cover") "Hide the album picture while scrolling" else "Hide the clock while scrolling" })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val tl = when (hideMode) { "clock" -> "Clock hidden for"; "cover" -> "Cover hidden for"; else -> "Clock and picture hidden for" }
                        Text(tl, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f).explain(if (hideMode == "cover") "Cover hidden for" else "Clock hidden for"))
                        Text("$hideSecV s", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(when (hideMode) { "clock" -> s.copy(clockHideSec = 10); "cover" -> s.copy(coverHideSec = 10); else -> s.copy(clockHideSec = 10, coverHideSec = 10) }) }) { Text("Reset") }
                    }
                    ThinSlider(hideSecV.toFloat(), { v -> val n = Math.round(v).coerceIn(3, 60)
                        set(when (hideMode) { "clock" -> s.copy(clockHideSec = n); "cover" -> s.copy(coverHideSec = n); else -> s.copy(clockHideSec = n, coverHideSec = n) }) },
                        valueRange = 3f..60f, onHoldStill = { if (helpersOn && AutoHelp.ok("look", "hide-" + hideMode)) lookHelp = if (hideMode == "cover") "Cover hidden for" else "Clock hidden for" })
                    // Players: faint shadow on buttons and slider knobs (knobs ringed in grey).
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { set(s.copy(controlShadow = !s.controlShadow)) },
                        onLongClick = { explainNow("Shadow on player buttons", "") })) {
                        Column(Modifier.weight(1f)) {
                            Text("Shadow on player buttons", color = C.text, modifier = Modifier.anchor("Shadow on player buttons"), fontSize = 15.sp)
                            Text("Audio and radio players: faint grey shadow on buttons and slider knobs, knobs ringed in grey", color = C.muted, fontSize = 13.sp)
                        }
                        AppSwitch(s.controlShadow, { set(s.copy(controlShadow = it)) })
                    }
                }
            }
            SectionTitle("Floating button")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    // Floating play / pause on the players (shown when their buttons are scrolled away).
                    var floatHelp by remember { mutableStateOf(false) }
                    if (floatHelp) HelperDialog("Floating play / pause button", SettingHelp.text("Floating play / pause button", "")) { floatHelp = false }
                    Text("Floating play / pause button", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Floating play / pause button").padding(top = 8.dp).explain("Floating play / pause button"))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy((6 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                        listOf("always" to "Always", "scroll" to "When the buttons scroll away", "off" to "Off").forEach { (m, l) ->
                            Pill(l, selected = s.floatBtnMode == m) {
                                set(s.copy(floatBtnMode = m))
                                if (AutoHelp.ok("look", "floatHelp")) floatHelp = true
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Floating button size", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Floating button size").weight(1f).explain("Floating button size"))
                        Text("${s.floatBtnSize} dp", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(floatBtnSize = 64)) }) { Text("Reset") }
                    }
                    ThinSlider(s.floatBtnSize.toFloat(), { v -> set(s.copy(floatBtnSize = (Math.round(v / 4f) * 4).coerceIn(40, 112))) }, valueRange = 40f..112f)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Floating button transparency", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Floating button transparency").weight(1f).explain("Floating button transparency"))
                        Text("${100 - s.floatBtnAlpha}%", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(floatBtnAlpha = 85)) }) { Text("Reset") }
                    }
                    ThinSlider((100 - s.floatBtnAlpha).toFloat(), { v -> set(s.copy(floatBtnAlpha = 100 - (Math.round(v / 5f) * 5).coerceIn(0, 70))) }, valueRange = 0f..70f)
                    // Floating play / pause: its own colour.
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text("Floating button colour", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Floating button colour").weight(1f).explain("Floating button colour"))
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(if (s.floatBtnColor != 0L) s.floatBtnColor else accArgb)))
                        Text("+ Create", color = WIZ_GREEN, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, WIZ_GREEN, RoundedCornerShape(10.dp))
                                .clickable { swEdit = "float" }.padding(horizontal = 10.dp, vertical = (4 * sg()).dp))
                    }
                }
            }
            SectionTitle("Pop-ups and menus")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Pop-up opacity", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Pop-up opacity").weight(1f).explain("Pop-up opacity"))
                        Text("${s.popupOpacity}%", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(popupOpacity = 90)) }) { Text("Reset") }
                    }
                    OpacityPreview(s.popupOpacity / 100f, "Pop-up window", 15)
                    ThinSlider(s.popupOpacity.toFloat(), { v -> set(s.copy(popupOpacity = (Math.round(v / 5f) * 5).coerceIn(50, 100))) }, valueRange = 50f..100f)
                    // Short, self-closing pop-ups: how long they stay.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Short pop-ups stay for", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Short pop-ups stay for").weight(1f).explain("Short pop-ups stay for"))
                        Text("${s.shortPopupSec} s", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(shortPopupSec = 3)) }) { Text("Reset") }
                    }
                    ThinSlider(s.shortPopupSec.toFloat(), { v -> set(s.copy(shortPopupSec = Math.round(v).coerceIn(1, 20))) }, valueRange = 1f..20f, steps = 18,
                        onHoldStill = { if (helpersOn && AutoHelp.ok("look", "Short pop-ups stay for")) lookHelp = "Short pop-ups stay for" })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Menu opacity (menus and search results, own setting)", color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f).explain("Menu opacity"))
                        Text("${s.menuOpacity}%", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(menuOpacity = 90)) }) { Text("Reset") }
                    }
                    OpacityPreview(s.menuOpacity / 100f, "Menu entry", s.menuTextSp)
                    ThinSlider(s.menuOpacity.toFloat(), { v -> set(s.copy(menuOpacity = (Math.round(v / 5f) * 5).coerceIn(30, 100))) }, valueRange = 30f..100f)
                    // Long-press menus (2026-11-28 14:59): text size, font, row height and vertical spacing, with a preview of
                    // three rows as they'll look in every long-press menu (and the search results).
                    Text("Long-press menus", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.anchor("Long-press menus").padding(top = 6.dp).explain("Long-press menus"))
                    Column(Modifier.padding(vertical = (4 * sg()).dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF14171C).copy(alpha = s.menuOpacity / 100f))) {
                        listOf("▶  Play now", "Add to queue", "Open song folder").forEach { t ->
                            Box(Modifier.fillMaxWidth().heightIn(min = s.menuRowDp.dp).padding(horizontal = 16.dp, vertical = s.menuGap.dp), contentAlignment = Alignment.CenterStart) {
                                Text(t, color = C.text, fontSize = s.menuTextSp.sp, lineHeight = (s.menuTextSp + 4).sp, fontFamily = UiPrefs.faceOf(s.menuFace))
                            }
                        }
                    }
                    // Choice buttons, no sliders (15:00).
                    @Composable fun choices(label: String, opts: List<Pair<String, String>>, cur: String, pick: (String) -> Unit) {
                        Text(label, color = C.text, fontSize = 15.sp, modifier = Modifier.anchor(label).padding(top = 4.dp).explain(label))
                        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 6.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            opts.forEach { (k, l) -> Pill(l, selected = cur == k, filled = cur == k) { pick(k) } }
                        }
                    }
                    choices("Menu text size", listOf("13" to "Small", "15" to "Medium", "18" to "Large", "21" to "Extra large", "24" to "Huge"), s.menuTextSp.toString()) {
                        set(s.copy(menuTextSp = it.toInt())) }
                    choices("Menu font", UiPrefs.faces, s.menuFace) { set(s.copy(menuFace = it)) }
                    choices("Menu row height", listOf("0" to "Auto", "36" to "Compact", "48" to "Normal", "60" to "Tall", "72" to "Extra tall"), s.menuRowDp.toString()) {
                        set(s.copy(menuRowDp = it.toInt())) }
                    choices("Menu vertical spacing", listOf("0" to "None", "3" to "Small", "6" to "Medium", "10" to "Large", "16" to "Extra large"), s.menuGap.toString()) {
                        set(s.copy(menuGap = it.toInt())) }
                    STextButton({ set(s.copy(menuTextSp = 15, menuFace = "default", menuRowDp = 0, menuGap = 6)) }) { Text("Reset menus") }
                }
            }
            SectionTitle("Colours")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    // On / Off / Both ("Both": the same colour for the two positions).
                    var swMode by rememberKept("look.swMode", "on")
                    Text("Switch colour", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Switch colour").padding(top = 10.dp).explain("Switch colour"))
                    Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf("on" to "On", "off" to "Off", "both" to "All").forEach { (m, l) -> Pill(l, selected = swMode == m, filled = swMode == m) { swMode = m } }
                        Box(Modifier.weight(1f))
                        val cur = if (swMode == "off") s.switchOff else (if (s.switchOn != 0L) s.switchOn else accArgb)
                        Box(Modifier.size(22.dp).clip(CircleShape).background(Color(cur)))
                        Text("+ Create", color = WIZ_GREEN, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 10.dp).clip(RoundedCornerShape(10.dp)).border(1.dp, WIZ_GREEN, RoundedCornerShape(10.dp))
                                .clickable { swEdit = swMode }.padding(horizontal = 10.dp, vertical = (4 * sg()).dp))
                    }
                }
            }
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
            // Separate colours for local / LAN files and for radio: choose which one the circles below set.
            // Files / Radio / Both ("Both": the same colour for files and radio).
            var accMode by rememberKept("look.accMode", "files")
            val forRadio = accMode == "radio"
            val cur = if (forRadio) (s.radioAccent.takeIf { it != 0L } ?: s.accent) else s.accent
            fun pick(c: Long) = set(when (accMode) { "radio" -> s.copy(radioAccent = c); "both" -> s.copy(accent = c, radioAccent = c); else -> s.copy(accent = c) })
            Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Colour for", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Colour for").explain("Colour for"))
                listOf("files" to "Files", "radio" to "Radio", "both" to "All").forEach { (m, l) -> Pill(l, selected = accMode == m, filled = accMode == m) { accMode = m } }
            }
            // Custom colours: up to 5 slots; tap uses one, long-press edits it. "+" adds while a slot is free.
            var editSlot by remember { mutableStateOf(-1) }      // -1 closed, 0..2 edit that slot, 3 new
            Row(Modifier.padding(vertical = (6 * sg()).dp), horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(0xFFFF8A3D).forEach { c ->
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                        .border(if (cur == c) 3.dp else 0.dp, Color.White, CircleShape).clickable { pick(c) })
                }
                s.customAccents.forEachIndexed { i, c ->
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                        .border(if (cur == c) 3.dp else 0.dp, Color.White, CircleShape)
                        .combinedClickable(onClick = { pick(c) }, onLongClick = { editSlot = i }))
                }
                Box(Modifier.size(34.dp).clip(CircleShape).border(2.dp, C.muted, CircleShape).clickable { editSlot = 3 }, contentAlignment = Alignment.Center) {
                        Text("+", color = C.text, fontSize = 22.sp)
                    }
            }
            var replacing by remember { mutableStateOf<Long?>(null) }   // new colour waiting for a slot (all 5 used)
            if (editSlot >= 0) {
                val slot = editSlot
                val existing = slot < s.customAccents.size
                ColorPickDialog(s.customAccents.getOrNull(slot) ?: cur, onDismiss = { editSlot = -1 },
                    title = when (accMode) { "radio" -> "Accent colour – radio"; "both" -> "Accent colour – files and radio"; else -> "Accent colour – files" },
                    onRemove = if (existing) ({
                        editSlot = -1
                        val gone = s.customAccents[slot]
                        set(s.copy(customAccents = s.customAccents.filterIndexed { i, _ -> i != slot },
                            accent = if (s.accent == gone) 0xFFFF8A3D else s.accent, radioAccent = if (s.radioAccent == gone) 0L else s.radioAccent))
                    }) else null) { c ->
                    editSlot = -1
                    val list = s.customAccents.toMutableList()
                    when {
                        existing -> { list[slot] = c; set(s.copy(customAccents = list, accent = if (forRadio) s.accent else c, radioAccent = if (forRadio || accMode == "both") c else s.radioAccent)) }
                        list.size < 5 -> { list += c; set(s.copy(customAccents = list, accent = if (forRadio) s.accent else c, radioAccent = if (forRadio || accMode == "both") c else s.radioAccent)) }
                        else -> replacing = c
                    }
                }
            }
            // All 5 slots used: tap the one to overwrite, or drop one first.
            replacing?.let { c ->
                AlertDialog(onDismissRequest = { replacing = null }, containerColor = C.panel,
                    title = { Text("Overwrite which?", color = C.text) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy((12 * sg()).dp)) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Color(c)))
                        Row(horizontalArrangement = Arrangement.spacedBy((10 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
                            s.customAccents.forEachIndexed { i, old ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy((4 * sg()).dp)) {
                                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(old)).border(2.dp, Color.White, CircleShape).clickable {
                                        replacing = null
                                        set(s.copy(customAccents = s.customAccents.toMutableList().also { it[i] = c }, accent = if (forRadio) s.accent else c, radioAccent = if (forRadio || accMode == "both") c else s.radioAccent))
                                    })
                                    Text("Drop", color = C.bad, fontSize = 12.sp, modifier = Modifier.btnLook(BtnState.DANGER).clickable {
                                        set(s.copy(customAccents = s.customAccents.filterIndexed { k, _ -> k != i } + c, accent = if (forRadio) s.accent else c, radioAccent = if (forRadio || accMode == "both") c else s.radioAccent)); replacing = null
                                    })
                                }
                            }
                        }
                        }
                    },
                    confirmButton = { STextButton({ replacing = null }) { Text("Cancel") } },
                )
            }
                }
            }
            // Alarm rows under the clock: height (50 % = half the old rows). Hidden while the alarm system is off.
            val alarmSysOn = app.prj007.alarm.Alarms.state.collectAsState().value.global.systemOn
            if (alarmSysOn) SectionTitle("Alarm rows")
            if (alarmSysOn) CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
                    if (alarmSysOn) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Alarm rows under the clock", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Alarm rows under the clock").weight(1f).explain("Alarm rows under the clock"))
                        Text("${s.alarmRowPct}%", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(alarmRowPct = 50)) }) { Text("Reset") }
                    }
                    if (alarmSysOn) ThinSlider(s.alarmRowPct.toFloat(), { v -> set(s.copy(alarmRowPct = (Math.round(v / 5f) * 5).coerceIn(50, 100))) }, valueRange = 50f..100f,
                        onHoldStill = { if (helpersOn && AutoHelp.ok("look", "Alarm rows under the clock")) lookHelp = "Alarm rows under the clock" })
                    // How many alarm rows the box under the clock shows (2026-11-28 request 37); more scroll inside it.
                    if (alarmSysOn) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Alarms shown under the clock", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Alarms shown under the clock").weight(1f).explain("Alarms shown under the clock"))
                        Text("${s.alarmRowsShown}", color = accent(), fontWeight = FontWeight.SemiBold)
                        STextButton({ set(s.copy(alarmRowsShown = 5)) }) { Text("Reset") }
                    }
                    if (alarmSysOn) ThinSlider(s.alarmRowsShown.toFloat(), { v ->
                        val n = Math.round(v).coerceIn(1, 10)
                        if (n != s.alarmRowsShown) { set(s.copy(alarmRowsShown = n)); if (helpersOn && AutoHelp.ok("look", "Alarms shown under the clock")) lookHelp = "Alarms shown under the clock" }
                    }, valueRange = 1f..10f, steps = 8)
                }
            }
            SectionTitle("Scrolling names")
            ScrollSpeedCard("Up next autoscroll", "Long names in the players' Up next lists and the queue", "upnext")
            ScrollSpeedCard("Player titles autoscroll", "Long song, station and video titles on the players (one line)", "player")
            ScrollSpeedCard("Songs list autoscroll", "Long rows in Library → Songs, playlists and saved radio songs", "songs")
            ScrollSpeedCard("Folder lists autoscroll", "Long folder and song names in the phone and network folder lists", "folders")
            ScrollSpeedCard("Video lists autoscroll", "Long video names in the phone and network folder lists", "videos")
            ScrollSpeedCard("Favourite stations autoscroll", "Long station names in the favourites (radio player and Library → Radio)", "radioFav")
            ScrollSpeedCard("Find stations autoscroll", "Long station names in the search results and station lists", "radioFind")
            SectionTitle("Order of the Settings links")
            CardBox {
                val order = orderedGroups(s.settingsOrder).map { it.first }
                // Drag (≡ or long press) to reorder (11:28). A list only for ordering has no ✕ (11:32).
                DragOrderList(order, { SETTINGS_GROUPS.toMap()[it] ?: it },
                    onOrder = { l -> set(s.copy(settingsOrder = l)) }, modifier = Modifier.explain("Order of the Settings links"))
                Divider()
                ValueRow("Reset order", "Back to the original order", "Reset") { set(s.copy(settingsOrder = emptyList(), settingsHidden = emptyList())) }
            }
                    if (swEdit.isNotEmpty()) ColorPickDialog(when (swEdit) { "on" -> if (s.switchOn != 0L) s.switchOn else accArgb
                        "float" -> if (s.floatBtnColor != 0L) s.floatBtnColor else accArgb; else -> s.switchOff },
                        onDismiss = { swEdit = "" }, title = when (swEdit) { "on" -> "Switch colour – on"; "off" -> "Switch colour – off"; "float" -> "Floating button colour"; else -> "Switch colour – on and off" }) { c ->
                        set(when (swEdit) { "on" -> s.copy(switchOn = c); "float" -> s.copy(floatBtnColor = c); "both" -> s.copy(switchOn = c, switchOff = c); else -> s.copy(switchOff = c) })
                        val l = when (swEdit) { "float" -> "Floating button colour"; else -> "Switch colour" }
                        swEdit = ""; if (helpersOn && AutoHelp.ok("look", l)) lookHelp = l
                    }
                    if (lookHelp.isNotEmpty()) HelperDialog(lookHelp, SettingHelp.text(lookHelp, ""), extra = {
                        when {
                            lookHelp.startsWith("Alarm rows") -> Column(Modifier.padding(top = 12.dp)) {
                                Text("Preview · ${s.alarmRowPct} %", color = C.muted, fontSize = 13.sp)
                                val k = s.alarmRowPct / 100f
                                listOf(Triple("07:30", "Work · Mon–Fri", true), Triple("09:00", "Sat", false)).forEach { (t, w, on) ->
                                    Row(Modifier.padding(top = 4.dp).fillMaxWidth().height((56 * k).dp).clip(RoundedCornerShape(8.dp)).background(Color(0x14FFFFFF))
                                        .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(t, color = if (on) C.text else C.muted, fontSize = (12 + 8 * (k - 0.5f) * 2).sp, fontWeight = FontWeight.SemiBold)
                                        Text(w, color = C.muted, fontSize = 11.sp, modifier = Modifier.weight(1f).padding(start = 10.dp), maxLines = 1)
                                        WideSwitch(on, height0 = (14 + 12 * (k - 0.5f) * 2).dp) {}
                                    }
                                }
                            }
                            lookHelp.startsWith("Player rows spacing") -> Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF16181C)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(s.playerGap.dp)) {
                                Text("Song title", color = C.text, modifier = Modifier.anchor("Song title"), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(accent()).padding(horizontal = 10.dp, vertical = (2 * sg()).dp)) {
                                    Text("NAS active", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                Text("Track 7 · RG track −10.79 dB", color = accent(), fontSize = 11.sp)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(0.5f).height(3.dp).background(accent())); Box(Modifier.size(10.dp).clip(CircleShape).background(Color.White))
                                    Box(Modifier.weight(0.5f).height(3.dp).background(C.line)) }
                                Row(Modifier.fillMaxWidth()) { Text("1:50", color = C.muted, fontSize = 10.sp); Box(Modifier.weight(1f)); Text("-1:29", color = C.muted, fontSize = 10.sp) }
                                Text("⏮   ▶   ⏭", color = C.text, fontSize = 16.sp)
                            }
                            lookHelp.startsWith("Order of the player rows") -> Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy((12 * sg()).dp)) {
                                listOf(false to "Songs", true to "Radio").forEach { (r, t) ->
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF16181C)).padding(6.dp),
                                        verticalArrangement = Arrangement.spacedBy((3 * sg()).dp)) {
                                        Text(t, color = C.muted, fontSize = 11.sp)
                                        playerRowOrder(s, r).forEach { id ->
                                            val h = when (id) { "picture" -> 34; "upnext" -> 22; "title" -> 16; else -> 10 }
                                            Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(4.dp))
                                                .background(if (id == "picture") accent().copy(alpha = 0.5f) else Color(0xFF2A2E35)), contentAlignment = Alignment.CenterStart) {
                                                Text((PLAYER_ROW_NAMES[id] ?: id).substringBefore(" ("), color = C.text, fontSize = 8.sp, maxLines = 1, modifier = Modifier.padding(start = 3.dp))
                                            }
                                        }
                                    }
                                }
                                // Video player upright: picture on top, then its rows in their order.
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF16181C)).padding(6.dp),
                                    verticalArrangement = Arrangement.spacedBy((3 * sg()).dp)) {
                                    Text("Video", color = C.muted, fontSize = 11.sp)
                                    Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(4.dp)).background(accent().copy(alpha = 0.5f)))
                                    videoRowOrder(s).forEach { id ->
                                        Box(Modifier.fillMaxWidth().height((if (id == "upnext") 22 else if (id == "playing") 14 else 10).dp).clip(RoundedCornerShape(4.dp))
                                            .background(Color(0xFF2A2E35)), contentAlignment = Alignment.CenterStart) {
                                            Text((VIDEO_ROW_NAMES[id] ?: id).substringBefore(" ("), color = C.text, fontSize = 8.sp, maxLines = 1, modifier = Modifier.padding(start = 3.dp))
                                        }
                                    }
                                }
                            }
                            lookHelp.startsWith("Floating button colour") -> Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy((18 * sg()).dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                FloatingButtonSample(s.floatBtnColor, playing = true); FloatingButtonSample(s.floatBtnColor, playing = false)
                            }
                            lookHelp.startsWith("Switch colour") -> Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy((18 * sg()).dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                AppSwitch(true, {}); AppSwitch(false, {})
                                WideSwitch(true) {}; WideSwitch(false) {}
                            }
                            else -> Unit
                        }
                    }) { lookHelp = "" }
                }
                "library" -> {
            CardBox {
                ValueRow("Scrolling names", "Autoscroll speed of long names: now in Look → Scrolling names", "Open") { SettingsAnchor.go("look", null, "Scrolling names"); nav.go(Screen.SettingsGroup("look")) }
            }
            // All files access (2026-11-23 01:14): read the storage itself, like VLC, for what Android's media list leaves out.
            SectionTitle("Phone storage")
            CardBox {
                var afTick by remember { mutableIntStateOf(0) }
                val afOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                androidx.compose.runtime.DisposableEffect(afOwner) {
                    val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) afTick++ }
                    afOwner.lifecycle.addObserver(obs); onDispose { afOwner.lifecycle.removeObserver(obs) }
                }
                val granted = remember(afTick) { app.prj007.sources.library.AllFiles.granted() }
                var was by remember { mutableStateOf(granted) }
                LaunchedEffect(granted) { if (granted != was) { was = granted; app.prj007.sources.library.AllFiles.forget(); SongsCache.phone = null; SongsCache.phoneVideos = null } }
                // Helpers on: the helper first, Android's page when it's closed.
                val helpersAF = app.prj007.alarm.Alarms.state.collectAsState().value.global.helpers
                var afHelp by remember { mutableStateOf(false) }
                ToggleRow("All files access (like VLC)", if (granted) "On: the whole storage is read — also folders Android leaves out of its media list"
                    else "Off: the app sees what Android lists as media", granted) { _ -> if (helpersAF && AutoHelp.ok("library", "allfiles")) afHelp = true else app.prj007.sources.library.AllFiles.open(ctxV) }
                if (afHelp) HelperDialog("All files access (like VLC)", SettingHelp.text("All files access (like VLC)", "")) {
                    afHelp = false; app.prj007.sources.library.AllFiles.open(ctxV) }
            }
            // Indexing again (2026-11-22 08:19): how pinned network folders are kept up to date.
            SectionTitle("Indexing")
            CardBox {
                Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("Index again", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Index again").explain("Index again"))
                    Text("Pinned network folders are indexed once; this says when they're read again", color = C.muted, fontSize = 13.sp)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy((6 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                        listOf("never" to "Never", "days" to "Every ${s.indexDays} days", "new" to "When a new file appears").forEach { (m, l) ->
                            Pill(l, selected = s.indexMode == m, filled = s.indexMode == m) { set(s.copy(indexMode = m)) }
                        }
                    }
                    if (s.indexMode == "days") Column {
                        // Same fix: the field across the full width so its digit pad opens whole.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Days", color = C.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            STextButton({ set(s.copy(indexDays = 4)) }) { Text("Reset") }
                        }
                        DigitField(s.indexDays.toString(), "days", 3, Modifier.fillMaxWidth()) { v -> v.toIntOrNull()?.takeIf { it in 1..365 }?.let { set(s.copy(indexDays = it)) } }
                    }
                    Text(when (s.indexMode) {
                        "never" -> "Only the first time, and when you tap 🔍 Index or ↻ Rescan."
                        "new" -> "A folder is read again when a file not in the index is found there (opening the folder, or playing from it)."
                        else -> "Each pinned home-network folder is read again ${s.indexDays} days after its last indexing (tags already read come from the cache)."
                    } + " Indexing runs in the background at low priority, several folders at once, and waits for ReplayGain scans.", color = C.muted, fontSize = 12.sp)
                }
            }
            SectionTitle("Library scanning")
            CardBox {
                // "Automatic scanning" / "Watch folders for changes" removed (2026-11-29 15:40): nothing used them.
                ToggleRow("Album pictures from the internet", "For albums with no picture (MusicBrainz / Cover Art Archive); artist or band photo when the album has none (Wikimedia). Resized for the phone and saved in the album folder (cover.jpg / artist.jpg) when that folder holds one album; songs in folders mixing albums use the pictures folder below", s.coverDownload) { set(s.copy(coverDownload = it)) }
                Divider()
                ValueRow("Pictures folder", "For songs not in a one-album folder: each picture saved as <unique id>.jpg, tied to the song it was downloaded for (and its album / artist) in " +
                    app.prj007.sources.media.CoverArt.store.path, "") {}
                Divider()
                val ctx = LocalContext.current
                var granted by remember { mutableStateOf(app.prj007.sources.media.CoverArt.phoneAccessGranted(ctx)) }
                val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
                    if (uri != null) try {
                        ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                        granted = true
                    } catch (_: Exception) {}
                }
                ToggleRow("Phone music folders", if (granted) "Album pictures can be saved in phone album folders" else "Allow once (e.g. pick Music) so pictures can be saved next to the songs",
                    granted) { pick.launch(null) }
            }
            // Deleting a file for good: only here (not in the lists' menus), with a search like the Songs list / player.
            CardBox {
                Row(Modifier.fillMaxWidth().clickable { deleteFile = true }.padding(horizontal = 16.dp, vertical = (14 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Delete a file or folder…", color = C.bad, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("Search for a song or a folder and delete it from the phone or the NAS for good (folders: full content shown first)", color = C.bad.copy(alpha = 0.8f), fontSize = 13.sp)
                    }
                }
            }
            // Files taken out of lists with "Remove from this list" (never deleted): put them back.
            if (s.hiddenUris.isNotEmpty()) CardBox {
                ValueRow("Removed from lists", "${s.hiddenUris.size} file${if (s.hiddenUris.size == 1) "" else "s"} taken out of the lists and never re-added — files and folders (not deleted)",
                    "Show again") { HiddenFiles.showAll() }
            }
                }
                "network" -> {
            // Your shares (2026-11-29 settings review): each opens its own card (address, login, Access SMB / SFTP / Auto).
            SectionTitle("Shares")
            CardBox {
                val lan = st.sources.filter { it.zone == Zone.LAN }
                lan.forEachIndexed { n, src ->
                    if (n > 0) Divider()
                    ValueRow(src.name.ifBlank { src.host }, src.host + (if (src.vpnHost.isNotBlank()) " · VPN ${src.vpnHost}" else "") +
                        " · access " + when (src.access) { "sftp" -> "SFTP"; "auto" -> "Auto"; else -> "SMB" }, "Open") { nav.go(Screen.EditSource(Zone.LAN, src.id)) }
                }
                if (lan.isNotEmpty()) Divider()
                ValueRow("Add a share", "A home NAS or computer on the LAN", "Add") { nav.go(Screen.EditSource(Zone.LAN)) }
                Divider()
                // 2026-12-06 16:07: how long a NAS whose files don't come (a song silent for 20 s) counts as off line.
                ValueSlider("NAS off line for", "When a NAS song gives no sound for 20 s, its NAS counts as off line this long: its songs leave the queue and the phone's songs play; then it's checked again and everything comes back when it answers",
                    "${s.nasOffSec} s", s.nasOffSec, 30..300, 10) { set(s.copy(nasOffSec = it)) }
            }
            // VPN: home NAS through ZeroTier / Tailscale … (their own app keeps the login: nothing to enter here).
            SectionTitle("VPN")
            CardBox {
                val vl = app.prj007.sources.net.VpnLink
                val up by vl.vpnUp.collectAsState()
                val busy by vl.searching.collectAsState()
                ToggleRow("VPN on", if (up) "A VPN is on (switched in the VPN app)" else "No VPN on (switched in the VPN app)", up) {}
                if (up) vl.phoneVpnInfo().takeIf { it.isNotEmpty() }?.let { Text(it, color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp)) }
                Divider()
                ToggleRow("Home NAS through the VPN", "Away from home with the VPN on, your LAN servers are reached through it — only playing (and album pictures on Wi-Fi); no indexing or ReplayGain scans. At home, directly", s.vpnNas) { set(s.copy(vpnNas = it)) }
                Divider()
                ToggleRow("Ask to start the VPN", "Away from home with the VPN off, when the phone isn't on the subnet of any address stored for a home server", s.vpnAskStart) { set(s.copy(vpnAskStart = it)) }
                if (s.vpnAskStart) {
                    Column(Modifier.explain("Ask to start the VPN").padding(horizontal = 16.dp, vertical = (6 * sg()).dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("“Retry in” delay (time to start the VPN)", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("“Retry in” delay (time to start the VPN)").weight(1f))
                            Text("${s.vpnRetrySec} s", color = accent(), fontWeight = FontWeight.SemiBold)
                            STextButton({ set(s.copy(vpnRetrySec = 40)) }) { Text("Reset") }
                        }
                        ThinSlider(s.vpnRetrySec.toFloat(), { v -> set(s.copy(vpnRetrySec = (Math.round(v / 5f) * 5).coerceIn(10, 120))) }, valueRange = 10f..120f)
                    }
                }
                Divider()
                ValueRow("VPN app", "Opened by “Start the VPN” (its saved login is used)",
                    when (s.vpnApp) { "zerotier" -> "ZeroTier"; "tailscale" -> "Tailscale"; "settings" -> "Android settings"; else -> "Auto" }) {
                    val o = listOf("auto", "zerotier", "tailscale", "settings"); set(s.copy(vpnApp = o[(o.indexOf(s.vpnApp) + 1).mod(o.size)]))
                }
                Divider()
                Column(Modifier.explain("Home servers on the VPN").padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("Home servers on the VPN", color = C.text, modifier = Modifier.anchor("Home servers on the VPN"), fontSize = 15.sp)
                    if (busy.isNotEmpty()) Text(busy, color = accent(), fontSize = 12.sp)
                    else {
                        // Always here (special cases: a new NAS, an address changed on the VPN …).
                        val sctx = androidx.compose.ui.platform.LocalContext.current
                        Pill("Search for NAS now") {
                            if (up) vl.rescan() else ShortNote.show("Start the VPN first, then search")
                        }
                        if (!up) Text("VPN off — start it to search", color = C.muted, fontSize = 13.sp)
                    }
                    val kept = st.sources.filter { it.vpnHost.isNotBlank() }
                    if (kept.isEmpty()) Text("None yet — found by themselves when the VPN starts", color = C.muted, fontSize = 13.sp)
                    var editing by remember { mutableStateOf<app.prj007.data.Source?>(null) }
                    kept.forEach { src ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${src.name.ifBlank { src.host }}: LAN ${src.host} · VPN ${src.vpnHost}", color = C.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            STextButton({ editing = src }) { Text("Modify") }
                            STextButton({ vl.forget(src) }) { Text("Forget") }
                        }
                    }
                    editing?.let { src ->
                        var ip by remember(src.id) { mutableStateOf(src.vpnHost) }
                        AlertDialog(onDismissRequest = { editing = null }, containerColor = C.panel,
                            title = { Text("${src.name.ifBlank { src.host }}: VPN address", color = C.text) },
                            text = { androidx.compose.material3.OutlinedTextField(ip, { ip = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("VPN address") }) },
                            confirmButton = { STextButton({ vl.setVpnHost(src, ip); editing = null }, enabled = ip.isNotBlank()) { Text("Save", color = accent()) } },
                            dismissButton = { STextButton({ editing = null }) { Text("Cancel") } })
                    }
                }
                Divider()
                ValueRow("VPN log", "VPN on / off, servers found, LAN ↔ VPN switches", "Open") { nav.go(Screen.LogPage("vpn")) }
            }
            SectionTitle("Network")
            CardBox {
                ToggleRow("Allow SMB1", "Old, unencrypted — fine on your home LAN, avoid over the internet", s.allowSmb1) { set(s.copy(allowSmb1 = it)) }
            }
            // Song links (Spotify) — the links shown in the song menus.
            SectionTitle("Song links")
            CardBox {
                // Song links: Spotify's own search with a free developer app (no Spotify login). Without it the
                // links are found through MusicBrainz and a web search.
                Column(Modifier.explain("Spotify links").padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                    Text("Spotify links", color = C.text, modifier = Modifier.anchor("Spotify links"), fontSize = 15.sp)
                    val on = s.spotifyId.isNotBlank() && s.spotifySecret.isNotBlank()
                    Text(if (on) "On: song links include Spotify" else "Off: no Spotify anywhere until both keys are set", color = if (on) accent() else C.muted, fontSize = 12.sp)
                    var help by remember { mutableStateOf(false) }
                    var helped by remember { mutableStateOf(false) }
                    Text("How to get them?", color = accent(), fontSize = 13.sp, modifier = Modifier.btnLook(BtnState.NORMAL).clickable { help = true })
                    var id by remember { mutableStateOf(s.spotifyId) }
                    var sec by remember { mutableStateOf(s.spotifySecret) }
                    // The first tap on a box: the help.
                    val firstTap = Modifier.onFocusChanged { if (it.isFocused && !helped && !on) { helped = true; help = true } }
                    androidx.compose.material3.OutlinedTextField(id, { id = it.trim(); set(s.copy(spotifyId = id)) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().then(firstTap), label = { Text("Client ID") })
                    androidx.compose.material3.OutlinedTextField(sec, { sec = it.trim(); set(s.copy(spotifySecret = sec)) }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().then(firstTap), label = { Text("Client Secret") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
                    if (help) AlertDialog(scrollText = false, onDismissRequest = { help = false }, containerColor = C.panel,
                        title = { Text("Spotify keys", color = C.text, modifier = Modifier.anchor("Spotify keys")) },
                        text = {
                            Column(Modifier.heightIn(max = 460.dp).vScroll(), verticalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                                Text("Free, a few minutes, any Spotify account (free accounts too). Best done on a computer.", color = C.text, fontSize = 14.sp)
                                listOf(
                                    "Open developer.spotify.com and log in with your Spotify account.",
                                    "Accept the developer terms if asked.",
                                    "Dashboard → Create app.",
                                    "App name and description: anything (e.g. \"prj007\").",
                                    "Redirect URI: https://localhost (it's not used), then Add.",
                                    "Which API: tick Web API. Accept the terms → Save.",
                                    "Open the app → Settings: copy the Client ID.",
                                    "Click View client secret: copy the Client Secret.",
                                    "Paste both here. Spotify links work at once.",
                                ).forEachIndexed { i, t -> Text("${i + 1}. $t", color = C.text, fontSize = 13.sp) }
                                Text("The keys stay on this phone and are only used to search Spotify's catalogue for song links — no access to your account.",
                                    color = C.muted, fontSize = 13.sp)
                            }
                        },
                        confirmButton = { STextButton({ help = false }) { Text("OK", color = accent()) } },
                        dismissButton = { STextButton({
                            help = false
                            try { ctxV.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://developer.spotify.com/dashboard"))) } catch (_: Exception) {}
                        }) { Text("Open the site") } })
                }
            }
                }
                "assoc" -> {
            AssociationSettings()
                }
                "perms" -> {
            AndroidPermissionsBody()
                }
                "caps" -> {
            // Phone capabilities (2026-12-08 23:39 – 2026-12-09 00:06).
            PhoneCapsBody(nav, s) { set(it) }
                }
                "helpers" -> {
            // Helpers (2026-11-28 02:50): moved here from the alarm settings page — one switch for all, then one per page.
            SectionTitle("Helpers")
            val alarmsSt by app.prj007.alarm.Alarms.state.collectAsState()
            val g = alarmsSt.global
            CardBox {
                ToggleRow("Helpers", "Short pop-ups explaining a setting when you change it — each once per session", g.helpers) { on ->
                    app.prj007.alarm.Alarms.setGlobal(g.copy(helpers = on))
                }
                if (g.helpers) {
                    Divider()
                    Text("Per settings page", color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp))
                    AutoHelp.PAGES.forEach { (k, name) ->
                        ToggleRow(name, "", k !in s.helpersOffPages) { on ->
                            set(s.copy(helpersOffPages = if (on) s.helpersOffPages - k else (s.helpersOffPages + k).distinct()))
                        }
                    }
                }
            }
            Text("A long press on any setting always shows its explanation, whatever is chosen here.", color = C.muted, fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
                }
                "vis" -> {
            SectionTitle("Visualisation")
            VisualisationSettings()
                }
                "logs" -> {
            // Logs, by kind. Each page has Errors only / Empty log / Share / Save to NAS.
            SectionTitle("Logs")
            // Two main switches (2026-12-08 22:58): everyday logs and debugging logs; both off — nothing is logged at all.
            run {
                var logHelp by remember { mutableStateOf("") }
                if (logHelp.isNotEmpty()) HelperDialog(logHelp, SettingHelp.text(logHelp, "")) { logHelp = "" }
                CardBox {
                    ToggleRow("Common logs", "Player, deleted files, ReplayGain, mobile data", s.logsCommon) { on ->
                        set(s.copy(logsCommon = on)); if (AutoHelp.ok("logs", "Common logs")) logHelp = "Common logs" }
                    Divider()
                    ToggleRow("Debugging logs", "Crashes, network servers and indexing, sound engine, radio pictures, screen freezes", s.logsDebug) { on ->
                        set(s.copy(logsDebug = on)); if (AutoHelp.ok("logs", "Debugging logs")) logHelp = "Debugging logs" }
                }
                if (!s.logsCommon && !s.logsDebug) Text("Nothing is logged now — not even errors or crashes.", color = C.bad, fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            }
            // One zip with every log, the app's system log, why it ended the last times and the phone / app details
            // (no passwords), saved where you choose — to send for a problem report.
            run {
                val ctxL = androidx.compose.ui.platform.LocalContext.current
                val scopeL = androidx.compose.runtime.rememberCoroutineScope()
                CardBox {
                    // Straight into the phone's Download folder (Download/prj007), no file picker.
                    ValueRow("Collect error logs", "One zip with only the errors (every log's failures, system errors, crashes) and phone details, no passwords — saved straight to Download/prj007", "Save") {
                        scopeL.launch {
                            val where = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.prj007.data.LogPack.saveToDownloads(ctxL) }
                            ShortNote.show(if (where != null) "Saved: $where" else "Could not save the logs")
                        }
                    }
                }
                // Sound check (2026-11-21 22:28): measures what happens to the playing song on this phone.
                run {
                    var scStep by remember { mutableStateOf("") }
                    var scReport by remember { mutableStateOf<app.prj007.player.SoundCheck.Report?>(null) }
                    CardBox {
                        Column(Modifier.explain("Sound check")) {
                            ValueRow("Sound check", if (scStep.isNotEmpty()) scStep else
                                "While a song, video or radio station plays: 10 s of what the decoder gives the app's sound processing (engine007's " +
                                "output) and what goes to Android are compared with the same passage decoded by Android's own decoder — decoding, processing, rate conversion, output, Bluetooth",
                                if (scStep.isNotEmpty()) "…" else "Start") {
                                if (scStep.isEmpty()) scopeL.launch {
                                    scStep = "Starting…"
                                    scReport = try { app.prj007.player.SoundCheck.run(ctxL) { scStep = it } }
                                        catch (e: Exception) { app.prj007.player.SoundCheck.Report("Sound check", listOf("Sound check" to listOf("Result" to "failed: ${e.message ?: e.javaClass.simpleName}")), "") }
                                    scStep = ""
                                }
                            }
                        }
                    }
                    scReport?.let { r -> DetailsDialog(r.title, r.sections, note = r.note) { scReport = null } }
                }
                // Video format analysis: turns the mode on; the rest happens on the video player.
                val anal by app.prj007.ui.FormatCheck.mode.collectAsState()
                CardBox {
                    ValueRow("Video format analysis", "Keeps every video control on screen and adds \"Analyse ${app.prj007.ui.FormatCheck.VIDEOS} videos\" on the player. " +
                        "Open the folder, start the first video, press it: each of ${app.prj007.ui.FormatCheck.VIDEOS} videos is shown in every format, upright and " +
                        "sideways, photographed and measured — one zip in Download/prj007 to upload", if (anal) "On" else "Start") {
                        app.prj007.ui.FormatCheck.mode.value = !anal
                        ShortNote.show(if (!anal) "Analysis mode on: open the video folder, start the first video, then press \"Analyse ${app.prj007.ui.FormatCheck.VIDEOS} videos\"" else "Analysis mode off")
                    }
                }
            }
            CardBox {
                ValueRow("All errors", "Every failure from every log, newest first", "Open") { nav.go(Screen.LogView("errors")) }; Divider()
                ValueRow("Deleted files", "Every file deleted from Settings, with its full path", "Open") { nav.go(Screen.LogPage(ServerLog.DELETED)) }; Divider()
                ValueRow("Network", "One page per LAN / Internet server", "Open") { nav.go(Screen.Logs) }; Divider()
                ValueRow("Indexing", "LAN folders indexed for search (songs found, or why not)", "Open") { nav.go(Screen.LogView("indexing")) }; Divider()
                ValueRow("ReplayGain", "Every scan, and each file that had a problem", "Open") { nav.go(Screen.LogPage(ServerLog.REPLAYGAIN)) }; Divider()
                ValueRow("Crashes", "App crashes, and why the app ended last time (from Android)", "Open") { nav.go(Screen.LogPage(app.prj007.data.CrashLog.KEY)) }; Divider()
                ValueRow("Sound engine", "The app's sound output: switches and problems", "Open") { nav.go(Screen.LogPage("sound-engine")) }; Divider()
                ValueRow("Subtitle sync", "Auto sync step by step: each check's numbers, breaks, offsets applied (debugging)", "Open") { nav.go(Screen.LogPage(app.prj007.player.PlayerController.SYNC_LOG)) }; Divider()
                // Mobile data report (2026-12-07 01:04): every song / station / video played on mobile data, with its data.
                run {
                    var mob by remember { mutableStateOf("") }
                    LaunchedEffect(Unit) { while (true) { UiAlive.await(); mob = app.prj007.player.NetGuard.mobileSummary(); kotlinx.coroutines.delay(2000) } }
                    ValueRow("Mobile data", "Each song, station or video played on mobile data: data used, from where (NAS, VPN, station), time and rate. This run: $mob",
                        "Open") { nav.go(Screen.LogPage(app.prj007.player.NetGuard.MOBILE_LOG)) }; Divider()
                }
                ValueRow("Radio pictures", "Each song a station announced: picture found, or what was searched", "Open") { nav.go(Screen.LogPage("radio-pictures")) }; Divider()
                ValueRow("Player", "Playback events: skips, output changes, volume resets, restarts", "Open") { nav.go(Screen.LogPage("player")) }
                Divider()
                // By hand: everything in the app's cache folder (radio buffer, songs being saved, radio pictures,
                // temporary files). Settings, playlists, logs and ReplayGain values are not touched.
                var askClear by remember { mutableStateOf(false) }
                var cacheSize by remember { mutableStateOf(-1L) }
                val cctx = LocalContext.current
                LaunchedEffect(askClear) { cacheSize = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { cctx.cacheDir.walkBottomUp().filter { it.isFile }.sumOf { it.length() } } }
                ValueRow("Clear all caches", "Radio buffer, songs being saved, radio pictures, temporary files" +
                    if (cacheSize >= 0) " · ${"%.1f".format(java.util.Locale.US, cacheSize / 1048576.0)} MB" else "", "Clear") { askClear = true }
                if (askClear) {
                    val busy = app.prj007.sources.radio.RadioCapture.hasWork()
                    AlertDialog(onDismissRequest = { askClear = false }, containerColor = C.panel,
                        title = { Text("Clear all caches?", color = C.text) },
                        text = { Text((if (busy) "Songs being saved from the radio are stopped and lost. " else "") +
                            "The radio buffer, radio pictures and temporary files are deleted. Settings, playlists, logs and saved songs stay.",
                            color = if (busy) C.bad else C.muted, fontSize = 13.sp) },
                        confirmButton = { STextButton({
                            askClear = false
                            val freed = app.prj007.sources.radio.RadioCapture.clearAllCaches(cctx)
                            ShortNote.show("Caches cleared: ${"%.1f".format(java.util.Locale.US, freed / 1048576.0)} MB freed")
                        }, danger = true) { Text("Clear", color = C.bad, fontWeight = FontWeight.Bold) } },
                        dismissButton = { STextButton({ askClear = false }) { Text("Cancel") } })
                }
            }
                }
            }
}

/** One tick box of the setup file's categories (greyed while "Everything" is ticked). */
@Composable
internal fun CatRow(label: String, count: String, checked: Boolean, enabled: Boolean, bold: Boolean = false, onChange: (Boolean) -> Unit) {
    val a = accent()
    val ex = LocalExplain.current
    val col = if (enabled) C.text else C.muted.copy(alpha = 0.55f)
    Row(Modifier.fillMaxWidth().combinedClickable(enabled = enabled, onClick = { onChange(!checked) }, onLongClick = { ex(label, "") })
        .padding(start = if (bold) 12.dp else 26.dp, end = 12.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (checked) "☑" else "☐", color = if (!enabled) SYM_OFF else if (checked) a else C.text, fontSize = SYM)
        Text(label, color = col, fontSize = 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f).padding(start = 10.dp))
        if (count.isNotEmpty()) Text(count, color = C.muted, fontSize = 13.sp)
    }
}
