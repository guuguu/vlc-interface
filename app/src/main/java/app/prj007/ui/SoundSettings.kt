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
import androidx.compose.ui.graphics.graphicsLayer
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

/**
 * Between songs (2026-12-08 22:29 / 22:34): gapless or crossfade — one or the other (22:32) — on engine007 songs.
 * Crossfade: its length (slider) and Beat sync.
 */
@Composable
fun SongJoinBox(s: Settings, set: (Settings) -> Unit) {
    var help by remember { mutableStateOf("") }
    if (help.isNotEmpty()) HelperDialog(help, SettingHelp.text(help, "")) { help = "" }
    // Request 317: the header's switch replaces "As they are"; off keeps the choice (songJoinLast) for when it's back on.
    val joinOn = s.songJoin != "off"
    val joinPick = if (joinOn) s.songJoin else s.songJoinLast
    SectionTitle("Between songs", joinOn, { on -> set(if (on) s.copy(songJoin = s.songJoinLast) else s.copy(songJoin = "off", songJoinLast = s.songJoin))
        if (AutoHelp.ok("audio", "Between songs on / off")) help = "Between songs on / off" }, Modifier.explain("Between songs on / off"))
    CardBox(off = !joinOn) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            Text("Between songs", color = C.text, fontSize = 15.sp, modifier = Modifier.explain("Between songs"))
            Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                listOf("gapless" to "Gapless", "crossfade" to "Crossfade").forEach { (k, l) ->
                    Pill(l, selected = joinPick == k) {
                        set(if (joinOn) s.copy(songJoin = k, songJoinLast = k) else s.copy(songJoinLast = k))
                        if (AutoHelp.ok("audio", "Between songs")) help = "Between songs"
                    }
                }
            }
            Text(if (!joinOn) "Off: each song plays to its end, then the next starts" else when (s.songJoin) {
                "gapless" -> "The next song follows sample to sample, no silence between — for albums played in order, live records, mixes"
                "crossfade" -> "The next song comes in while the one ending fades out"
                else -> "Each song plays to its end, then the next starts"
            }, color = C.muted, fontSize = 12.sp)
            if (joinPick == "crossfade") {
                Divider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Crossfade length", color = C.text, fontSize = 15.sp, modifier = Modifier.explain("Crossfade length"))
                        Text("At most a third of the shorter song", color = C.muted, fontSize = 12.sp)
                    }
                    Text("${s.crossfadeSec} s", color = accent(), fontWeight = FontWeight.SemiBold)
                }
                ThinSlider(s.crossfadeSec.toFloat(), { set(s.copy(crossfadeSec = Math.round(it).coerceIn(1, 12))) }, valueRange = 1f..12f, steps = 10,
                    onHoldStill = { if (AutoHelp.ok("audio", "Crossfade length")) help = "Crossfade length" })
            }
        }
        if (joinPick == "crossfade") {
            Divider()
            ToggleRow("Beat sync", "The next song's first sound lands on a beat of the song ending", s.beatSync) { v ->
                set(s.copy(beatSync = v)); if (AutoHelp.ok("audio", "Beat sync")) help = "Beat sync" }
        }
    }
}

/** Per-output preamp and balance, for every device seen so far. */
@Composable
fun DeviceSoundList() {
    val store = App.instance.store
    val st by store.state.collectAsState()
    val devices by App.instance.output.devices.collectAsState()
    val names = (devices.filter { it.connected }.map { it.name } + st.devicePreamp.keys + st.deviceBalance.keys + st.deviceTreble.keys + st.deviceLoud.keys +
        st.deviceSpatial.keys).distinct()
    SectionTitle("Sound engine")
    CardBox { Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
        // Since 2026-12-10 engine007 plays everything (songs, radio, videos), with FFmpeg inside it for what Android
        // can't decode; libVLC is gone, so the old Music / Radio engine and App / libVLC output choices are too.
        // Helpers (2026-12-07 01:04): long press on a name; once per session by themselves on a change (Helpers on for Audio).
        var engHelp by remember { mutableStateOf("") }
        if (engHelp.isNotEmpty()) HelperDialog(engHelp, SettingHelp.text(engHelp, "")) { engHelp = "" }
        Text("engine007 output", color = C.text, fontSize = 15.sp, modifier = Modifier.explain("engine007 output"))
        Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
            listOf(24 to "24-bit", 16 to "16-bit").forEach { (k, l) ->
                Pill(l, selected = st.settings.m3Bits == k) {
                    store.update { it.copy(settings = it.settings.copy(m3Bits = k)) }
                    if (AutoHelp.ok("audio", "engine007 output")) engHelp = "engine007 output"
                    App.instance.player.m3Bits(k)
                }
            }
        }
        var outNow by remember { mutableStateOf("") }
        LaunchedEffect(Unit) { while (true) { UiAlive.await(); outNow = App.instance.player.m3OutInfo(); kotlinx.coroutines.delay(1000) } }
        Text(if (outNow.isNotEmpty()) "To the output now: $outNow" else if (st.settings.m3Bits == 24)
            "24-bit: the song's full resolution (float) through the sound processing to Android's mixer"
            else "16-bit: processed in float, dithered to 16-bit", color = C.muted, fontSize = 12.sp)
        Divider()
        Text("In use: engine007 (Media3 + FFmpeg) — every sound setting (Preamp, ReplayGain, Loudness, Treble, balance, per device) and the stereo meters active, for songs, radio and videos",
            color = C.muted, fontSize = 12.sp)
    } }
    SectionTitle("Per output device", st.settings.devCorrOn, { on ->
        store.update { it.copy(settings = it.settings.copy(devCorrOn = on)) }; App.instance.player.applySoundChain() }, Modifier.explain("Per output device on / off"))
    CardBox(off = !st.settings.devCorrOn) { Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
        Text("Added on top of the general preamp (total max +12 dB). Applied automatically when the output changes.", color = C.muted, fontSize = 13.sp)
        // Auto loudness: Loudness follows the phone's volume; each device below has its own start %.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Auto loudness", color = C.text, modifier = Modifier.anchor("Auto loudness"), fontSize = 15.sp)
                Text("Full Loudness up to each device's start %, flattening step by step above it, none at full volume", color = C.muted, fontSize = 13.sp)
            }
            AppSwitch(st.settings.autoLoud, { on ->
                store.update { it.copy(settings = it.settings.copy(autoLoud = on)) }; App.instance.player.applySoundChain()
            })
        }
        names.forEach { n -> Divider(); DeviceSoundControls(n) }
    } }
    ForgetDevicesCard()
}

@Composable
fun DeviceSoundControls(name: String) {
    val store = App.instance.store
    val st by store.state.collectAsState()
    val pre = st.devicePreamp[name] ?: 0f
    val bal = st.deviceBalance[name] ?: 0
    // Each setting in its own area: name and value on top, the slider across the whole width under them (2026-11-29 18:50).
    // Request 317: the device's own switch on its name row — off keeps its values, not applied.
    val devOn = name !in st.settings.devCorrOff
    // "Output: <name>": the players' spatializer button (long press) opens the page right here (349).
    Row(Modifier.fillMaxWidth().anchor("Output: $name").padding(top = (4 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, color = C.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f).explain("Output device on / off"))
        AppSwitch(devOn, { on ->
            store.update { it.copy(settings = it.settings.copy(devCorrOff = if (on) it.settings.devCorrOff - name else (it.settings.devCorrOff + name).distinct())) }
            App.instance.player.applySoundChain()
        })
    }
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = if (devOn) 1f else OFF_ALPHA }.padding(bottom = (4 * sg()).dp), verticalArrangement = Arrangement.spacedBy((3 * sg()).dp)) {
        SliderArea("Preamp – this device", "%+.1f dB".format(pre)) {
            ThinSlider(pre, { v ->
                store.update { it.copy(devicePreamp = it.devicePreamp + (name to Math.round(v * 2) / 2f)) }; App.instance.player.applySoundChain()
            }, valueRange = -12f..12f)
        }
        // Loudness for this device (11:43): only here, added hidden to the song's / station's Loudness, follows the volume rule.
        val ld = st.deviceLoud[name] ?: 0f
        SliderArea("Loudness", "%+.1f".format(java.util.Locale.US, ld).replace("-", "−"), labelMod = Modifier.explain("Loudness per device")) {
            ThinSlider(ld, { v ->
                store.update { it.copy(deviceLoud = it.deviceLoud + (name to (Math.round(v * 2) / 2f).coerceIn(-15f, 15f))) }; App.instance.player.applySoundChain()
            }, valueRange = -15f..15f)
        }
        // Treble for this device (11:38): only here, added to the sound; the players' Treble slider isn't moved by it.
        val tr = st.deviceTreble[name] ?: 0f
        SliderArea("Treble", "%+.1f".format(java.util.Locale.US, tr).replace("-", "−"), labelMod = Modifier.explain("Treble per device")) {
            ThinSlider(tr, { v ->
                store.update { it.copy(deviceTreble = it.deviceTreble + (name to (Math.round(v * 2) / 2f).coerceIn(-5f, 5f))) }; App.instance.player.applySoundChain()
            }, valueRange = -5f..5f)
        }
        if (st.settings.autoLoud) {
            val from = st.deviceLoudFrom[name] ?: 50
            SliderArea("Loudness flat from", "$from % volume") {
                ThinSlider(from.toFloat(), { v ->
                    store.update { it.copy(deviceLoudFrom = it.deviceLoudFrom + (name to (Math.round(v / 5f) * 5).coerceIn(0, 95))) }
                    App.instance.player.applySoundChain()
                }, valueRange = 0f..95f)
            }
        }
        // The device playing now: what its settings give the sound right now (273).
        val outs by App.instance.output.devices.collectAsState()
        if (outs.firstOrNull { it.active }?.name == name) {
            var now by remember { mutableStateOf("") }
            LaunchedEffect(st) { while (true) { UiAlive.await(); now = App.instance.player.deviceSoundNow(); kotlinx.coroutines.delay(1000) } }
            if (now.isNotEmpty()) Text("Playing now on this device:\n$now", color = accent(), fontSize = 12.sp, lineHeight = 16.sp)
        }
        SliderArea("Balance", when { bal == 0 -> "Centre"; bal < 0 -> "L ${-bal}"; else -> "R $bal" }, onValue = {
            store.update { it.copy(deviceBalance = it.deviceBalance + (name to 0)) }; App.instance.player.applySoundChain()
        }, under = {
            Row(Modifier.fillMaxWidth()) {
                Text("L", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("R", color = C.muted, fontSize = 12.sp)
            }
        }) {
            ThinSlider(bal.toFloat(), { v ->
                val snapped = if (kotlin.math.abs(v) < 6f) 0 else v.toInt()
                store.update { it.copy(deviceBalance = it.deviceBalance + (name to snapped)) }; App.instance.player.applySoundChain()
            }, valueRange = -100f..100f)
        }
    }
    // Spatializer (request 349): its own switch (this device's last setting kept) and strength — not dimmed by the device
    // switch above (they're separate). Faded while off.
    val spOn = (st.deviceSpatial[name] ?: 0) > 0
    val spPct = kotlin.math.abs(st.deviceSpatial[name] ?: -app.prj007.player.SpatialSettings.DEFAULT).coerceIn(5, 200)
    var spHelp by remember { mutableStateOf("") }
    if (spHelp.isNotEmpty()) HelperDialog(spHelp, SettingHelp.text(spHelp, "")) { spHelp = "" }
    Row(Modifier.fillMaxWidth().padding(top = (2 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Spatializer", color = C.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, modifier = Modifier.weight(1f).explain("Spatializer"))
        AppSwitch(spOn, { on -> app.prj007.player.SpatialSettings.setOn(name, on) })
    }
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = if (spOn) 1f else OFF_ALPHA }.padding(bottom = (4 * sg()).dp)) {
        // Mode (request 359): Wide for speakers set apart, Compact speaker for one box or a phone.
        val compact = name in st.deviceSpatialCompact
        Row(Modifier.fillMaxWidth().padding(bottom = (4 * sg()).dp).explain("Spatializer mode"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Wide (speakers apart)", selected = !compact, modifier = Modifier.weight(1f)) { app.prj007.player.SpatialSettings.setCompact(name, false) }
            Pill("Compact speaker", selected = compact, modifier = Modifier.weight(1f)) { app.prj007.player.SpatialSettings.setCompact(name, true) }
        }
        SliderArea("Strength", "$spPct %", labelMod = Modifier.explain("Spatializer strength")) {
            ThinSlider(spPct.toFloat(), { v -> app.prj007.player.SpatialSettings.setStrength(name, (Math.round(v / 5f) * 5)) },
                valueRange = 5f..200f, onHoldStill = { spHelp = "Spatializer strength" })
        }
        // Tone correction (370): 0 = off (default) up to the widened sound's tone fully brought back; off with the spatializer.
        val cPct = app.prj007.player.SpatialSettings.corr(name)
        SliderArea("Tone correction", if (cPct == 0) "Off" else "$cPct %", labelMod = Modifier.explain("Spatializer tone correction")) {
            ThinSlider(cPct.toFloat(), { v -> app.prj007.player.SpatialSettings.setCorr(name, Math.round(v / 5f) * 5) },
                valueRange = 0f..100f, onHoldStill = { spHelp = "Spatializer tone correction" })
        }
    }
}

/**
 * Forget devices (request 349): every output device the app keeps something for, but the one playing now; Forget asks
 * first, then removes everything kept for it (DeviceForget).
 */
@Composable
fun ForgetDevicesCard() {
    val st by App.instance.store.state.collectAsState()
    val outs by App.instance.output.devices.collectAsState()
    val active = outs.firstOrNull { it.active }?.name
    val list = remember(st, outs) { DeviceForget.known().filter { it != active }.sortedBy { it.lowercase() } }
    var ask by remember { mutableStateOf<String?>(null) }
    SectionTitle("Forget devices", modifier = Modifier.explain("Forget devices"))
    CardBox { Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
        Text("An output used once (a car, a hotel TV, a friend's speaker): forget it with everything kept for it.", color = C.muted, fontSize = 13.sp)
        if (list.isEmpty()) Text("No other output device is remembered.", color = C.muted, fontSize = 13.sp)
        list.forEach { n ->
            Divider()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val connected = outs.any { it.name == n && it.connected }
                Column(Modifier.weight(1f)) {
                    Text(n, color = C.text, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(if (connected) "connected" else "not connected", color = C.muted, fontSize = 12.sp)
                }
                Pill("Forget", danger = true) { ask = n }
            }
        }
    } }
    ask?.let { n ->
        AlertDialog(onDismissRequest = { ask = null }, containerColor = C.panel,
            title = { Text("Forget $n?", color = C.text) },
            text = { Text("Everything kept for $n is removed: its Preamp, Loudness, Treble, Loudness flat from, Balance, its equaliser profiles, " +
                "its spatializer, its audio sync for videos and its visualisation timing. This can't be undone.", color = C.text, fontSize = 14.sp) },
            confirmButton = { STextButton({ DeviceForget.forget(n); ask = null; ShortNote.show("$n forgotten") }) { Text("Forget", color = C.bad, fontWeight = FontWeight.Bold) } },
            dismissButton = { STextButton({ ask = null }) { Text("Cancel") } })
    }
}

/** Sound section: used in Settings and on its own page (gear button in the music player). */
@Composable
fun SoundSettings(s: Settings, nav: Navigator? = null, set: (Settings) -> Unit) {
    // Helpers (2026-11-23 01:16): with Helpers on, a change or a still hold on the slider shows the setting's helper.
    var sndHelp by remember { mutableStateOf("") }
    if (sndHelp.isNotEmpty()) HelperDialog(sndHelp, SettingHelp.text(sndHelp, "")) { sndHelp = "" }
    SectionTitle("Sound")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((4 * sg()).dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Start volume", color = C.text, modifier = Modifier.anchor("Start volume").explain("Start volume"), fontSize = 15.sp)
                    Text("Set when the app starts and after the quiet time below, before any sound", color = C.muted, fontSize = 13.sp)
                }
                Text("${s.startVolume}%", color = accent(), fontWeight = FontWeight.SemiBold)
            }
            ThinSlider(s.startVolume.toFloat(), { set(s.copy(startVolume = it.toInt())) }, valueRange = 0f..100f,
                onHoldStill = { if (AutoHelp.ok("audio", "Start volume")) sndHelp = "Start volume" })
            Divider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Preamp – all sound", color = C.text, modifier = Modifier.anchor("Preamp – all sound"), fontSize = 15.sp)
                    Text((if (s.preampDb > 0f) "Above 0 dB loud tracks may distort · " else "Music, video and radio · ") +
                        "adds to Preamp – this device (Per output device) and Preamp – this song / station (player menus)", color = C.muted, fontSize = 13.sp)
                }
                Text("%+.1f dB".format(s.preampDb), color = accent(), fontWeight = FontWeight.SemiBold)
                STextButton({ set(s.copy(preampDb = 0f)); App.instance.player.applySoundChain() }) { Text("Reset") }
            }
            ThinSlider(s.preampDb, { v -> set(s.copy(preampDb = Math.round(v * 2) / 2f)); App.instance.player.applySoundChain() }, valueRange = -12f..12f)
            Divider()
            ToggleRow("Start volume on a new output", "When the sound moves to another device, it starts at the Start volume", s.startVolOnOutput) { v ->
                set(s.copy(startVolOnOutput = v)); if (AutoHelp.ok("audio", "Start volume on a new output")) sndHelp = "Start volume on a new output" }
            Divider()
            // 2026-11-22 18:37: minutes with nothing playing → the next sound starts at the Start volume (0 = never).
            Text("Reset volume after", color = C.text, modifier = Modifier.anchor("Reset volume after").explain("Reset volume after"), fontSize = 15.sp)
            var idleHelpShown by remember { mutableStateOf(false) }      // once per visit, not on every digit typed
            // The field across the full width (20:38: beside other things the digit pad opened squeezed into one column).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Minutes with nothing playing", color = C.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                STextButton({ set(s.copy(idleResetMin = 30)) }) { Text("Reset") }
            }
            DigitField(s.idleResetMin.toString(), "minutes", 3, Modifier.fillMaxWidth()) { v -> v.toIntOrNull()?.takeIf { it in 0..999 }?.let {
                val first = it != s.idleResetMin
                set(s.copy(idleResetMin = it)); if (first && sndHelp.isEmpty() && !idleHelpShown && AutoHelp.ok("audio", "Reset volume after")) { idleHelpShown = true; sndHelp = "Reset volume after" } } }
            Text(if (s.idleResetMin == 0) "Never: the volume stays as you left it (the start volume is set only when the app starts)."
                else "After ${s.idleResetMin} min with nothing playing, the next song, station or video starts at ${s.startVolume} % (Preamp as set: " + "%+.1f".format(s.preampDb) + " dB).",
                color = C.muted, fontSize = 13.sp)
        }
    }
    // All three player sliders on / off: off takes them off the players and stops their processing. Its own section with
    // the switch on its header (request 317; was a row at the end of Sound).
    SectionTitle("Player sliders", s.toneSliders, { on -> set(s.copy(toneSliders = on)); App.instance.player.applySoundChain() },
        Modifier.explain("Loudness, Treble and Preamp sliders"))
    CardBox(off = !s.toneSliders) {
        Text("Loudness, Treble and Preamp on the audio and radio players" + (if (s.toneSliders) "" else " — off: not shown there, not applied"),
            color = C.muted, fontSize = 13.sp, modifier = Modifier.explain("Loudness, Treble and Preamp sliders").padding(horizontal = 16.dp, vertical = (10 * sg()).dp))
    }
    TrebleBandBox(s, set)
    // Own categories (they were headings inside the Sound box): sound engine, per output device, ReplayGain.
    DeviceSoundList()
    // Equaliser per output device (request 262): its own pages, linked here.
    if (nav != null) EqLinkCard(nav)
    SongJoinBox(s, set)
    // Request 317: the header's switch replaces the "Off" pill; off keeps the mode (rgLastMode, as the players' RGain does).
    val rgOn = s.rgMode != "off"
    SectionTitle("ReplayGain", rgOn, { on ->
        set(if (on) s.copy(rgMode = s.rgLastMode) else s.copy(rgMode = "off", rgLastMode = s.rgMode)); App.instance.player.noRgChanged() },
        Modifier.explain("ReplayGain on / off"))
    CardBox(off = !rgOn) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            Text("ReplayGain (tagged music only)", color = C.text, modifier = Modifier.anchor("ReplayGain (tagged music only)"), fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                listOf("track" to "Track", "album" to "Album", "auto" to "Auto").forEach { (k, l) ->
                    Pill(l, selected = (if (rgOn) s.rgMode else s.rgLastMode) == k) { set(if (rgOn) s.copy(rgMode = k, rgLastMode = k) else s.copy(rgLastMode = k)) }
                }
            }
            Text("Auto: album gain when playing an album in order, track gain for shuffle and playlists. Videos are never adjusted.", color = C.muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ReplayGain pre-amp", color = C.muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text("%+.1f dB".format(s.rgPreampDb), color = accent(), fontSize = 13.sp)
            }
            ThinSlider(s.rgPreampDb, { v -> set(s.copy(rgPreampDb = Math.round(v * 2) / 2f)) }, valueRange = -6f..6f)
        }
        Divider()
        // 2026-11-28 10:54: the level of songs that have no ReplayGain (was a fixed −3 dB), half-dB steps.
        val exNoRg = LocalExplain.current
        val half = Math.round(s.noRgDb * 2)
        ValueSlider("Songs without ReplayGain",
            if (half == 0) "Every song with no ReplayGain tag: played at the current level until measured"
            else "Every song with no ReplayGain tag: played this much lower until measured",
            if (half == 0) "0 dB" else "−%.1f dB".format(java.util.Locale.US, -half / 2f), half, -24..0, 1,
            onFirst = { if (AutoHelp.ok("audio", "Songs without ReplayGain")) exNoRg("Songs without ReplayGain", "") }) { v ->
            set(s.copy(noRgDb = v / 2f)); App.instance.player.noRgChanged()
        }
        Divider()
        ToggleRow("Prevent clipping", "Uses the peak values in the tags", s.rgClipProtect) { set(s.copy(rgClipProtect = it)) }
        Divider()
        // 2026-11-21 12:01: a song without ReplayGain → its whole folder scanned silently, 5 s summary at the end.
        ToggleRow("Automatic ReplayGain for folders", "Phone and home-network songs: a song without it → its whole folder is scanned silently (track gain per song, written into the files' tags); with the VPN on, nothing is scanned (done at home)",
            s.rgAutoFolder) { set(s.copy(rgAutoFolder = it)) }
        Divider()
        // Music folders the app may write ReplayGain into (22:57): Android's folder permission, given per folder.
        run {
            val ctxA = androidx.compose.ui.platform.LocalContext.current
            var grants by remember { mutableStateOf(app.prj007.sources.library.MusicFolderAccess.grants(ctxA)) }
            val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
                r.data?.data?.let { t -> if (r.resultCode == android.app.Activity.RESULT_OK) app.prj007.sources.library.MusicFolderAccess.keep(ctxA, t) }
                grants = app.prj007.sources.library.MusicFolderAccess.grants(ctxA)
            }
            Column(Modifier.explain("Music folders with write access").padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((4 * sg()).dp)) {
                Text("Music folders with write access", color = C.text, modifier = Modifier.anchor("Music folders with write access"), fontSize = 15.sp)
                Text("ReplayGain tags are written into phone songs in these folders (and their subfolders) without any question. " +
                    "Only these folders — nothing else on the phone.", color = C.muted, fontSize = 13.sp)
                if (grants.isEmpty()) Text("None yet — you're asked the first time a phone folder gets ReplayGain.", color = C.muted, fontSize = 13.sp)
                grants.forEach { g ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("▤  " + g.path.removePrefix("/storage/emulated/0").ifEmpty { "/" }, color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 2)
                        STextButton({ app.prj007.sources.library.MusicFolderAccess.remove(ctxA, g); grants = app.prj007.sources.library.MusicFolderAccess.grants(ctxA) }, danger = true) { Text("Remove", color = C.bad) }
                    }
                }
                STextButton({ try { pick.launch(app.prj007.sources.library.MusicFolderAccess.pickerIntent("/storage/emulated/0/Music")) } catch (_: Exception) {} }) {
                    Text("+ Add a music folder…", color = accent())
                }
            }
        }
    }
}

/**
 * Response in dB of the treble band at [hz] for a gain of [db] — the same filter the sound engine uses, at the rate it
 * works at ([fs]: the song's rate; 48 kHz when nothing plays), so the curve is what is heard, up to 20 kHz.
 */
internal fun trebleDb(f: Double, peak: Boolean, f0: Double, w: Double, db: Double, fs: Double = 48000.0): Double {
    if (f >= fs / 2) return Double.NaN
    val a = Math.pow(10.0, db / 40.0); val w0 = 2 * Math.PI * minOf(f0, fs * 0.45) / fs; val cw = Math.cos(w0); val sw = Math.sin(w0)
    val b: DoubleArray; val d: DoubleArray
    if (peak) {
        val al = sw / (2 * w)
        b = doubleArrayOf(1 + al * a, -2 * cw, 1 - al * a); d = doubleArrayOf(1 + al / a, -2 * cw, 1 - al / a)
    } else {
        val al = sw / 2 * Math.sqrt((a + 1 / a) * (1 / w - 1) + 2); val sa = 2 * Math.sqrt(a) * al
        b = doubleArrayOf(a * ((a + 1) + (a - 1) * cw + sa), -2 * a * ((a - 1) + (a + 1) * cw), a * ((a + 1) + (a - 1) * cw - sa))
        d = doubleArrayOf((a + 1) - (a - 1) * cw + sa, 2 * ((a - 1) - (a + 1) * cw), (a + 1) - (a - 1) * cw - sa)
    }
    val om = 2 * Math.PI * f / fs
    fun mag(c: DoubleArray): Double {
        val re = c[0] + c[1] * Math.cos(om) + c[2] * Math.cos(2 * om); val im = -(c[1] * Math.sin(om) + c[2] * Math.sin(2 * om))
        return Math.sqrt(re * re + im * im)
    }
    return 20 * Math.log10(mag(b) / mag(d))
}

/**
 * Treble band (2026-11-21 21:50): the one filter the Treble slider drives — Shelf (lifts everything above the
 * frequency) or Peak (one bell band), its frequency, width (shelf slope / peak Q) and how much the slider's ends mean.
 * The curve is drawn from the values set (solid: Treble +5, dashed: −5); dragging on it sets the frequency.
 * Opened from the players with a double tap on the Treble slider.
 */
@Composable
private fun TrebleBandBox(s: Settings, set: (Settings) -> Unit) {
    fun put(n: Settings) { set(n); App.instance.player.applySoundChain() }
    val peak = s.trebleType == "peak"
    val width = if (peak) s.trebleQ else s.trebleSlope
    // The volume now (refreshed every second) and how much of the correction is left at it (flattening, 22:03).
    var volNow by remember { mutableStateOf(App.instance.player.volumeNowPct()) }
    LaunchedEffect(Unit) { while (true) { UiAlive.await(); volNow = App.instance.player.volumeNowPct(); kotlinx.coroutines.delay(1000) } }
    val flatK = if (s.trebleFlatPct <= 0) 1f else (1f - volNow / s.trebleFlatPct).coerceIn(0f, 1f)
    // 2026-12-06: the curve of the correction as set now (players' Treble slider + this output's own), and the rate the
    // sound engine filters at (the song's), refreshed every second, so the drawing matches what is heard.
    var nowDb by remember { mutableStateOf(App.instance.player.trebleNowDb()) }
    var fsNow by remember { mutableStateOf(48000.0) }
    LaunchedEffect(Unit) { while (true) { UiAlive.await();
        nowDb = App.instance.player.trebleNowDb()
        fsNow = (App.instance.player.m3Dsp()?.rate ?: 0).takeIf { it >= 8000 }?.toDouble() ?: 48000.0
        kotlinx.coroutines.delay(1000) } }
    SectionTitle("Treble band", s.trebleOn, { on -> put(s.copy(trebleOn = on)) }, Modifier.explain("Treble band on / off"))
    CardBox(off = !s.trebleOn) {
        Column(Modifier.explain("Treble band").padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            // The response curve, from the values set.
            val a = accent(); val grid = C.line; val muted = C.muted
            // 2026-12-06 03:46: a linear frequency axis 0–20 kHz (was logarithmic from 50 Hz), so the treble region gets most of
            // the width and every 2 kHz mark shows.
            val fMin = 20.0; val fMax = 20000.0
            fun xOf(f: Double, w: Float) = (f / fMax * w).toFloat()
            fun fOf(x: Float, w: Float) = (x / w).toDouble().coerceIn(0.0, 1.0) * fMax
            val range = maxOf(6f, s.trebleMaxDb + 2f)
            val textMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
            // 2026-12-06 03:43: sized by the screen — as wide as the card, height in proportion (kept between 130 and 260 dp).
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().heightIn(min = 130.dp, max = 260.dp).aspectRatio(2.3f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0D0F13))
                .pointerInput(s.trebleType) {
                    fun setX(x: Float) {
                        val hz = (Math.round(fOf(x, size.width.toFloat()) / 100.0) * 100).toInt().coerceIn(1000, 20000)
                        if (hz != App.instance.store.current.settings.trebleHz) put(App.instance.store.current.settings.copy(trebleHz = hz))
                    }
                    detectDragGestures(onDragStart = { o -> setX(o.x) }) { ch, _ -> ch.consume(); setX(ch.position.x) }
                }) {
                val w = size.width; val h = size.height; val pad = 8.dp.toPx()
                // The curves keep above the frequency labels at the bottom.
                val bottom = h - 26.dp.toPx(); val mid = (pad + bottom) / 2; val half = (bottom - pad) / 2
                fun yOf(db: Double) = (mid - (db / range * half)).toFloat()
                drawLine(grid, androidx.compose.ui.geometry.Offset(0f, mid), androidx.compose.ui.geometry.Offset(w, mid), 1.dp.toPx())
                val gap = 4.dp.toPx()
                val marks = (0..10).map { it * 2000.0 }
                marks.forEach { f ->
                    val x = xOf(f, w)
                    drawLine(grid.copy(alpha = 0.5f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, h), 1.dp.toPx())
                }
                // Labels measured, so they sit fully inside the box (23:31: they were cut off at the bottom); the edge one (20k)
                // on the left of its line; a label that would touch one already placed is left out (03:43: 12k and 20k overlapped
                // on a narrow screen). Placed in order of importance.
                val placed = ArrayList<Pair<Float, Float>>()
                marks.forEach { f ->
                    val x = xOf(f, w)
                    val lay = textMeasurer.measure(if (f >= 1000) "${(f / 1000).toInt()}k" else "${f.toInt()}", androidx.compose.ui.text.TextStyle(color = muted, fontSize = 10.sp))
                    if (f >= fMax) {
                        // 20k at the top of its line, on its left (03:46: down by 18k they overlapped).
                        drawText(lay, topLeft = androidx.compose.ui.geometry.Offset(x - gap - lay.size.width, gap))
                        return@forEach
                    }
                    val lx = x + gap
                    val r = lx + lay.size.width
                    if (r <= w - gap && placed.none { (l0, r0) -> lx < r0 + gap && r > l0 - gap }) {
                        placed += lx to r
                        drawText(lay, topLeft = androidx.compose.ui.geometry.Offset(lx, h - lay.size.height - gap))
                    }
                }
                for ((sign, dashed) in listOf(1.0 to false, -1.0 to true)) {
                    val path = androidx.compose.ui.graphics.Path()
                    for (i in 0..120) {
                        val f = fMin + (fMax - fMin) * i / 120.0
                        val y = yOf(trebleDb(f, peak, s.trebleHz.toDouble(), width.toDouble(), sign * s.trebleMaxDb, fsNow))
                        if (y.isNaN()) break
                        if (i == 0) path.moveTo(0f, y) else path.lineTo(xOf(f, w), y)
                    }
                    drawPath(path, if (dashed) a.copy(alpha = 0.5f) else a, style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = if (dashed) 1.dp.toPx() else 2.5.dp.toPx(), pathEffect = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())) else null))
                }
                // Flattening on: the +5 curve as it is at the volume now (thin, full colour).
                if (s.trebleFlatPct > 0) {
                    val path = androidx.compose.ui.graphics.Path()
                    for (i in 0..120) {
                        val f = fMin + (fMax - fMin) * i / 120.0
                        val y = yOf(trebleDb(f, peak, s.trebleHz.toDouble(), width.toDouble(), s.trebleMaxDb.toDouble() * flatK, fsNow))
                        if (y.isNaN()) break
                        if (i == 0) path.moveTo(0f, y) else path.lineTo(xOf(f, w), y)
                    }
                    drawPath(path, Color.White.copy(alpha = 0.8f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx()))
                }
                // The correction as set now (players' Treble + this output's own, at the volume now): thick white —
                // always drawn, also flat at 0 dB (03:19).
                run {
                    val path = androidx.compose.ui.graphics.Path()
                    for (i in 0..120) {
                        val f = fMin + (fMax - fMin) * i / 120.0
                        val y = yOf(trebleDb(f, peak, s.trebleHz.toDouble(), width.toDouble(), nowDb.toDouble(), fsNow))
                        if (y.isNaN()) break
                        if (i == 0) path.moveTo(0f, y) else path.lineTo(xOf(f, w), y)
                    }
                    drawPath(path, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                }
                // The dot: the frequency, on the +5 curve.
                val fx = xOf(s.trebleHz.toDouble(), w)
                drawCircle(a, 5.dp.toPx(), androidx.compose.ui.geometry.Offset(fx, yOf(trebleDb(s.trebleHz.toDouble(), peak, s.trebleHz.toDouble(), width.toDouble(), s.trebleMaxDb.toDouble(), fsNow))))
            }
            Text("Solid: Treble +5 · dashed: −5 · thick white: as set now (%+.1f dB)".format(java.util.Locale.US, nowDb) +
                (if (s.trebleFlatPct > 0) " · thin white: +5 at the volume now" else "") + " · drag on the curve to set the frequency",
                color = C.muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy((6 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("Shelf", selected = !peak) { put(s.copy(trebleType = "shelf")) }
                Pill("Peak", selected = peak) { put(s.copy(trebleType = "peak")) }
                Box(Modifier.weight(1f))
                STextButton({ put(s.copy(trebleType = "shelf", trebleHz = 4000, trebleSlope = 0.6f, trebleQ = 1.0f, trebleMaxDb = 10f, trebleFlatPct = 0)) }) { Text("Reset") }
            }
            Text(if (peak) "Peak: one band around the frequency is raised or lowered." else "Shelf: everything above the frequency is raised or lowered.",
                color = C.muted, fontSize = 12.sp)
            // Frequency: typed with the app's digit pad, or slid (log scale 1–20 kHz).
            // Frequency: label, then the field across the full width so its digit pad has room (23:31: the pad was cut off in a
            // narrow box). What is typed is kept as typed and applied as soon as it is a frequency of 1000–20000 Hz (2026-12-06: up to 20 kHz).
            Text("Frequency", color = C.text, modifier = Modifier.anchor("Frequency"), fontSize = 15.sp)
            var hzText by remember(s.trebleHz) { mutableStateOf(s.trebleHz.toString()) }
            DigitField(hzText, "Hz (1000–20000)", 5, Modifier.fillMaxWidth()) { v ->
                hzText = v
                v.toIntOrNull()?.let { if (it in 1000..20000 && it != s.trebleHz) put(s.copy(trebleHz = it)) }
            }
            ThinSlider((Math.log(s.trebleHz / 1000.0) / Math.log(20.0)).toFloat(), { v ->
                val hz = (Math.round(1000.0 * Math.pow(20.0, v.toDouble()) / 100.0) * 100).toInt().coerceIn(1000, 20000); put(s.copy(trebleHz = hz))
            }, valueRange = 0f..1f)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (peak) "Width (Q)" else "Width (slope)", color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text("%.1f".format(java.util.Locale.US, width), color = accent(), fontWeight = FontWeight.SemiBold)
            }
            if (peak) ThinSlider(s.trebleQ, { v -> put(s.copy(trebleQ = Math.round(v * 10) / 10f)) }, valueRange = 0.3f..4f)
            else ThinSlider(s.trebleSlope, { v -> put(s.copy(trebleSlope = Math.round(v * 20) / 20f)) }, valueRange = 0.3f..1f)
            Text(if (peak) "Smaller = wider band, larger = narrower band." else "Smaller = gentler rise, 1.0 = steepest.", color = C.muted, fontSize = 12.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("At slider end (±5)", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("At slider end (±5)").weight(1f))
                Text("±%.0f dB".format(java.util.Locale.US, s.trebleMaxDb), color = accent(), fontWeight = FontWeight.SemiBold)
            }
            ThinSlider(s.trebleMaxDb, { v -> put(s.copy(trebleMaxDb = Math.round(v).toFloat())) }, valueRange = 4f..25f)
            // Fourth value (22:03): the correction flattens in proportion to the volume, to none at this volume.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Flatten at volume", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Flatten at volume").weight(1f))
                Text(if (s.trebleFlatPct <= 0) "Off" else "${s.trebleFlatPct} %", color = accent(), fontWeight = FontWeight.SemiBold)
            }
            ThinSlider(s.trebleFlatPct.toFloat(), { v -> put(s.copy(trebleFlatPct = (Math.round(v / 10f) * 10).coerceIn(0, 200))) }, valueRange = 0f..200f)
            Text(if (s.trebleFlatPct <= 0) "Off: the whole correction at every volume. Set a volume to flatten it gradually: all of it at volume 0, none at that volume."
                else "All of the correction at volume 0, none at ${s.trebleFlatPct} %. Now at ${volNow.toInt()} %: ${(flatK * 100).toInt()} % of the correction." +
                    (if (s.trebleFlatPct > 100) " Above 100 % only the app's own volume reaches (outputs Android isn't routing to)." else ""),
                color = C.muted, fontSize = 12.sp)
            Text("In engine007's sound processing.", color = C.muted, fontSize = 12.sp)
        }
    }
}

/** Sound settings on their own page, opened from the music player's gear button. */
@Composable
fun SoundSettingsScreen(nav: Navigator) {
    val store = App.instance.store
    val st by store.state.collectAsState()
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BackHeader("Sound settings", nav)
        Column(Modifier.weight(1f).anchorViewport(scroll, "sound").scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            SoundSettings(st.settings, nav) { n -> store.update { it.copy(settings = n) } }
            Box(Modifier.height(16.dp))
        }
    }
}
