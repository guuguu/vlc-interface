package app.prj007.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.data.Settings
import app.prj007.phone.Governor
import app.prj007.phone.PhoneCaps
import app.prj007.phone.PowerProfile
import org.json.JSONObject

/**
 * Settings → Phone capabilities (2026-12-08 23:39 – 2026-12-09 00:06, mock-up approved): what this phone can do, what
 * each use of prj007 costs on it (measured), the battery's history and prj007's part in it, the visualisation styles,
 * the NAS over the VPN (speed test, write switch), what the app does by itself to spare the phone, and advice with a
 * link to the setting concerned (in prj007 or in Android).
 */

/** One piece of advice: [level] "warn" / "info" / "ok"; [link] either "app:<page>#<setting>" or an Android settings action. */
class Advice(val level: String, val title: String, val text: String, val linkLabel: String = "", val link: String = "")

private val WARN = Color(0xFFFFC46B)

@Composable
fun ColumnScope.PhoneCapsBody(nav: Navigator, s: Settings, set: (Settings) -> Unit) {
    val ctx = LocalContext.current
    val caps by PhoneCaps.state.collectAsState()
    val running by PhoneCaps.running.collectAsState()
    val nasRunning by PhoneCaps.nasRunning.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { UiAlive.await(); kotlinx.coroutines.delay(5_000); tick++ } }
    var help by remember { mutableStateOf("") }
    if (help.isNotEmpty()) HelperDialog(help, SettingHelp.text(help, "")) { help = "" }
    val o = caps
    val fmt = remember { java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()) }

    SectionTitle("Phone capabilities")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((4 * sg()).dp)) {
            Text(when {
                running.isNotEmpty() -> "Evaluating: $running"
                o == null -> if (s.autoProfile) "Not evaluated yet — it runs by itself 20 s after the app opens after an install or an update"
                    else "Not evaluated yet — the automatic profile is off: press Evaluate again"
                else -> "Evaluated ${fmt.format(java.util.Date(o.optLong("at")))} (${o.optString("why")}) · prj007 ${o.optString("version")}"
            }, color = C.muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                Pill("Evaluate again", enabled = running.isEmpty()) { PhoneCaps.evaluateNow(ctx) }
            }
        }
        Divider()
        // 2026-12-09 00:22: the automatic profile by hand.
        ToggleRow("Automatic profile", if (s.autoProfile) "prj007 adapts its background work to this phone, its heat, battery and Battery Saver"
            else "Off: the usual limits, no waiting, no evaluation by itself — measurements and advice stay", s.autoProfile) { on ->
            set(s.copy(autoProfile = on)); if (AutoHelp.ok("caps", "Automatic profile")) help = "Automatic profile" }
    }
    if (o == null) return

    // ---------- the phone ----------
    SectionTitle("Your phone")
    val ramGb = o.optLong("ramMb") / 1024.0
    val oledSet = when (s.displayType) { "oled" -> true; "lcd" -> false; else -> when (o.optString("oledGuess")) { "oled" -> true; "lcd" -> false; else -> null } }
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CapTile("CPU · ${o.optInt("cores")} cores", when (o.optString("cls")) { "HIGH" -> "High"; "LOW" -> "Low"; else -> "Medium" },
                    "Sound chain %.1f %% of a core".format(java.util.Locale.US, o.optDouble("dspPct")), Modifier.weight(1f))
                CapTile("RAM · %.0f GB".format(java.util.Locale.US, ramGb), if (o.optBoolean("lowRam") || ramGb < 3.3) "Low" else if (ramGb >= 6) "Good" else "Enough",
                    "%.1f GB free at the check".format(java.util.Locale.US, o.optLong("ramFreeMb") / 1024.0), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CapTile("Display", (when (oledSet) { true -> "OLED"; false -> "LCD"; null -> "Type unknown" }) + " · ${o.optInt("hzMax")} Hz",
                    if (oledSet == true) "Black saves power" else if (oledSet == false) "Backlight always on" else "Tell the app below", Modifier.weight(1f))
                CapTile("Battery" + (if (o.has("mAh")) " · ${o.optInt("mAh")} mAh" else ""), "Health " + o.optString("health"),
                    (if (o.has("cycles")) "${o.optInt("cycles")} cycles · " else "") + "%.0f °C".format(java.util.Locale.US, Governor.tempC), Modifier.weight(1f))
            }
            Text(listOf(o.optString("model"), "Android " + o.optString("android"), o.optString("soc").takeIf { it.isNotBlank() } ?: "",
                o.optJSONArray("freqs")?.let { a -> (0 until a.length()).joinToString(" + ") { a.getString(it) } } ?: "",
                if (o.optInt("perfClass") > 0) "media performance class ${o.optInt("perfClass")}" else "",
                if (o.has("decodeX")) "decoding ×%.0f real time (%s)".format(java.util.Locale.US, o.optDouble("decodeX"), o.optString("decodeOf")) else "",
                "processor loop ${o.optLong("cpuMs")} ms", o.optString("px"), if (o.optBoolean("hdr")) "HDR" else "")
                .filter { it.isNotBlank() }.joinToString(" · "), color = C.muted, fontSize = 12.sp)
            Text("The screen", color = C.text, fontSize = 15.sp, modifier = Modifier.explain("The screen"))
            Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                listOf("auto" to "As found (" + when (o.optString("oledGuess")) { "oled" -> "OLED"; "lcd" -> "LCD"; else -> "unknown" } + ")",
                    "oled" to "OLED", "lcd" to "LCD").forEach { (k, l) ->
                    Pill(l, selected = s.displayType == k) { set(s.copy(displayType = k)); if (AutoHelp.ok("caps", "The screen")) help = "The screen" }
                }
            }
        }
    }

    // ---------- measured uses ----------
    val prof = remember(tick) { PowerProfile.snapshot() }
    val capUAh = o.optLong("mAh", 4000) * 1000.0
    SectionTitle("prj007 on this phone")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((3 * sg()).dp)) {
            Text("Measured while you use the app (every 30 s, not while charging): the battery the phone used per hour and the app's share of one processor core.",
                color = C.muted, fontSize = 12.sp, modifier = Modifier.explain("prj007 on this phone"))
            val rows = prof.filter { it.value.ms >= 180_000 }.toList().sortedByDescending { (_, b) -> b.uAh / (b.ms / 3.6e6) }
            if (rows.isEmpty()) Text("Nothing measured long enough yet (3 min of a use at least).", color = C.muted, fontSize = 13.sp)
            rows.forEach { (k, b) ->
                val ph = b.uAh / capUAh * 100 / (b.ms / 3.6e6)
                val cpu = b.cpuMs * 100.0 / b.ms
                val fps = if (b.frames > 0) " · %.0f fps".format(java.util.Locale.US, b.frames * 1000.0 / b.ms) else ""
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(k, color = C.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("≈ %.1f %%/h · CPU %.0f %%%s".format(java.util.Locale.US, ph, cpu, fps), color = if (ph > 10) WARN else C.muted, fontSize = 12.sp)
                }
            }
            if (rows.isNotEmpty()) Row { Pill("Measure afresh") { PowerProfile.reset(); tick++ } }
        }
    }

    // ---------- battery history ----------
    SectionTitle("Battery history")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((3 * sg()).dp)) {
            Text("Android doesn't let apps read its own battery history: this one is kept by prj007 since it was installed, while it runs.",
                color = C.muted, fontSize = 12.sp, modifier = Modifier.explain("Battery history"))
            val days = remember(tick) { PowerProfile.daysSnapshot().takeLast(7) }
            var drain = 0L; var play = 0L; var onBat = 0L; var playMs = 0L
            days.forEach { (_, a) -> onBat += a[0]; drain += a[1]; playMs += a[2]; play += a[3] }
            days.reversed().forEach { (d, a) ->
                if (a[0] < 60_000) return@forEach
                Row {
                    Text(d, color = C.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("%.1f h on battery · %.0f %% used · %.0f %% while playing".format(java.util.Locale.US, a[0] / 3.6e6, a[1] / capUAh * 100, if (a[1] > 0) a[3] * 100.0 / a[1] else 0.0),
                        color = C.muted, fontSize = 12.sp)
                }
            }
            if (drain > 0) {
                val share = play * 100.0 / drain
                Text("Last 7 days: while the app ran on battery the phone used %.0f %% of its battery; %.0f %% of that went while prj007 played (%.1f h). "
                    .format(java.util.Locale.US, drain / capUAh * 100, share, playMs / 3.6e6) + when {
                        share > 60 -> "prj007 is the main user — the advice below matters most."
                        share > 30 -> "prj007 is a large part of it."
                        else -> "prj007 is a small part of it."
                    }, color = C.text, fontSize = 13.sp)
            } else Text("No history yet.", color = C.muted, fontSize = 13.sp)
            val hot = remember(tick) { PowerProfile.hoursSnapshot().maxOfOrNull { it[2] } ?: 0L }
            if (hot > 0) Text("Highest temperature seen: %.0f °C".format(java.util.Locale.US, hot / 10.0), color = if (hot >= 400) WARN else C.muted, fontSize = 12.sp)
        }
    }

    // ---------- visualisation styles ----------
    SectionTitle("Visualisation styles")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((3 * sg()).dp)) {
            val newIds = o.optJSONArray("visNew")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet()
            VIS_STYLES.forEach { (id, name) ->
                val b = prof.entries.filter { it.key.endsWith("visualisation: $name") }.map { it.value }
                val ms = b.sumOf { it.ms }
                val line = if (ms >= 60_000) {
                    val uAh = b.sumOf { it.uAh }; val cpu = b.sumOf { it.cpuMs }; val fr = b.sumOf { it.frames }
                    "≈ %.1f %%/h · CPU %.0f %% · %.0f fps".format(java.util.Locale.US, uAh / capUAh * 100 / (ms / 3.6e6), cpu * 100.0 / ms, fr * 1000.0 / ms)
                } else (if (id in app.prj007.ui.PM_FX) "GPU (MilkDrop): heavy — " else if (id.startsWith("lava")) "medium — " else "light — ") + "measured the first time it shows"
                Row {
                    Text(name + if (id in newIds) " · new" else "", color = if (id in newIds) accent() else C.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text(line, color = C.muted, fontSize = 12.sp)
                }
            }
        }
    }

    // ---------- NAS ----------
    SectionTitle("NAS")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((4 * sg()).dp)) {
            val n = o.optJSONObject("nas")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("NAS speed", color = C.text, fontSize = 15.sp, modifier = Modifier.explain("NAS speed"))
                    Text(when {
                        nasRunning -> "Testing…"
                        n == null -> "Not tested yet — reads up to 20 MB of a NAS song of your list, as the player does (through the VPN when it is up)"
                        n.has("error") -> "Test ${fmt.format(java.util.Date(n.optLong("at")))}: ${n.optString("error")}"
                        else -> "%s · %s%s · %.1f Mbit/s · first byte %d ms · %s".format(java.util.Locale.US, n.optString("host"), n.optString("proto"),
                            if (n.optBoolean("vpn")) " over the VPN" else "", n.optDouble("mbps"), n.optLong("startMs"), fmt.format(java.util.Date(n.optLong("at"))))
                    }, color = C.muted, fontSize = 12.sp)
                    if (n != null && n.has("mbps")) Text(nasVerdict(n.optDouble("mbps")), color = C.text, fontSize = 12.sp)
                }
                Pill("Test speed", enabled = !nasRunning) { PhoneCaps.nasSpeedTest(ctx); if (AutoHelp.ok("caps", "NAS speed")) help = "NAS speed" }
            }
        }
        Divider()
        ToggleRow("Write to the NAS", "ReplayGain tags, covers, deletions, saved files — off: nothing is ever written to a network share", s.nasWrite) { on ->
            set(s.copy(nasWrite = on)); if (AutoHelp.ok("caps", "Write to the NAS")) help = "Write to the NAS" }
    }

    // ---------- what the app does by itself ----------
    SectionTitle("What prj007 does by itself")
    CardBox {
        Column(Modifier.padding(horizontal = 16.dp, vertical = (10 * sg()).dp), verticalArrangement = Arrangement.spacedBy((3 * sg()).dp)) {
            val why = remember(tick, s.autoProfile) { Governor.holdReason() }
            if (!s.autoProfile) Text("Automatic profile off: the limits below are the usual ones (as for a strong phone); nothing waits for heat, battery or Battery Saver.",
                color = WARN, fontSize = 12.sp)
            // 2026-12-09 01:01 (crash opening the page): .format applied to the second text only (it binds before "+"),
            // so its first %d got the class name — the whole text is formatted now.
            Text(((if (s.autoProfile) "Now, for this %s phone in its present state: " else "Now (%s phone, profile not applied): ") + "%d background job%s at once (indexing, length look-ups), %d song%s decoded together in a ReplayGain scan, %d folders read together when indexing, %d covers looked up together, covers kept up to %d px.")
                .format(java.util.Locale.US, Governor.cls.name.lowercase(), Governor.jobs.limit(),
                    if (Governor.jobs.limit() == 1) "" else "s", Governor.rgDecoders(), if (Governor.rgDecoders() == 1) "" else "s",
                    Governor.indexDirs(), Governor.coverParallel(), Governor.coverMaxPx()),
                color = C.text, fontSize = 13.sp, modifier = Modifier.explain("What prj007 does by itself"))
            Text(if (why.isEmpty()) "Background work may run now." else "Background work waits now: $why.", color = if (why.isEmpty()) C.muted else WARN, fontSize = 12.sp)
            Text(if (s.autoProfile) "Battery Saver: visualisations at 30 frames a second, no songs cached ahead. Screen off: nothing drawn or fed to the visualisations. Song lengths from the NAS: only on Wi-Fi or while charging."
                else "Screen off: nothing drawn or fed to the visualisations.", color = C.muted, fontSize = 12.sp)
            val f = app.prj007.player.MainStall.last
            Text(if (f == null) "Screen freezes in this run: none." else "Screen freezes in this run: ${app.prj007.player.MainStall.count} — last ${f.second} ms in ${f.third}.",
                color = if (f == null) C.muted else WARN, fontSize = 12.sp)
        }
    }

    // ---------- advice ----------
    SectionTitle("Advice")
    val adv = remember(tick, s, o) { advice(ctx, o, s, prof, capUAh, oledSet) }
    adv.forEach { a ->
        val col = when (a.level) { "warn" -> WARN; "ok" -> C.ok; else -> C.text }
        Column(Modifier.fillMaxWidth().border(1.dp, col.copy(alpha = 0.45f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(a.title, color = col, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(a.text, color = C.text, fontSize = 13.sp)
            if (a.link.isNotEmpty()) Text(a.linkLabel + " ›", color = accent(), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp).clickable { openLink(ctx, nav, a.link) })
        }
    }
}

@Composable
private fun CapTile(label: String, value: String, sub: String, modifier: Modifier) {
    Column(modifier.background(C.card2, RoundedCornerShape(8.dp)).padding(8.dp)) {
        Text(label, color = C.muted, fontSize = 11.sp)
        Text(value, color = C.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(sub, color = C.muted, fontSize = 11.sp)
    }
}

private fun nasVerdict(mbps: Double): String = when {
    mbps >= 12 -> "Plays everything smoothly, up to FLAC 24-bit / 192 kHz; caching ahead can stay on."
    mbps >= 6 -> "Plays FLAC up to 24-bit / 96 kHz smoothly; 192 kHz files may stall — let them cache ahead."
    mbps >= 2.5 -> "Plays CD-quality FLAC (16-bit / 44.1 kHz); high-resolution files will stall."
    mbps >= 0.5 -> "Only compressed songs (MP3 / AAC) play smoothly; FLAC will stall — prefer phone copies."
    else -> "Too slow for music over this link."
}

private fun openLink(ctx: Context, nav: Navigator, link: String) {
    if (link.startsWith("app:")) {
        val page = link.removePrefix("app:").substringBefore('#'); val set = link.substringAfter('#', "")
        SettingsAnchor.go(page, set, null); nav.go(Screen.SettingsGroup(page)); return
    }
    val i = if (link == "appdetails") Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)) else Intent(link)
    try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (_: Exception) { try { ctx.startActivity(Intent(AndroidSettings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
}

/** The advice for this phone now, most important first. */
private fun advice(ctx: Context, o: JSONObject, s: Settings, prof: Map<String, PowerProfile.Bucket>, capUAh: Double, oled: Boolean?): List<Advice> {
    val out = ArrayList<Advice>()
    fun rate(pred: (String) -> Boolean): Double? {
        val b = prof.filter { pred(it.key) }.values; val ms = b.sumOf { it.ms }
        return if (ms < 180_000) null else b.sumOf { it.uAh } / capUAh * 100 / (ms / 3.6e6)
    }
    val cls = o.optString("cls")
    val songOff = rate { it.startsWith("Song") && it.endsWith("screen off") }
    val songOn = rate { it.startsWith("Song") && it.endsWith("player on screen") }
    val pm = rate { it.contains("visualisation: MilkDrop") }
    val visOther = rate { it.contains("visualisation:") && !it.contains("MilkDrop") }
    // Visualisations
    if (pm != null && (songOn ?: 0.0) > 0) out += Advice("warn", "MilkDrop costs %.0f× the player on screen".format(java.util.Locale.US, pm / songOn!!),
        "≈ %.1f %%/h of battery here.".format(java.util.Locale.US, pm) + (if (oled == true) " On this OLED screen the analyser styles on black cost far less." else " The analyser styles cost far less."),
        "Visualisation settings", "app:vis")
    else if (cls == "LOW") out += Advice("warn", "MilkDrop is heavy for this phone", "The analyser styles draw on the processor lightly; MilkDrop works the graphics chip hard and warms the phone.", "Visualisation settings", "app:vis")
    if (visOther != null && songOn != null && visOther > songOn * 1.5) out += Advice("info", "Visualisations ≈ %.1f %%/h".format(java.util.Locale.US, visOther),
        "Against ≈ %.1f %%/h for the player alone. Turn them off when you don't watch.".format(java.util.Locale.US, songOn), "Visualisation settings", "app:vis")
    // Display
    if (oled == true) out += Advice("info", "OLED screen: dark is cheaper", "Black pixels are off on OLED: the app's dark pages, the clock and the analyser styles on black cost the least; lower brightness saves the most.",
        "Android display settings", AndroidSettings.ACTION_DISPLAY_SETTINGS)
    else if (oled == false) out += Advice("info", "LCD screen: brightness is what counts", "The backlight is on whatever is shown: brightness and how long the screen stays on are what cost battery.",
        "Android display settings", AndroidSettings.ACTION_DISPLAY_SETTINGS)
    if (o.optInt("hzMax") > 60) out += Advice("info", "${o.optInt("hzMax")} Hz screen", "60 Hz is enough for prj007's pages and visualisations; a higher rate costs battery whenever the screen is on.",
        "Android display settings", AndroidSettings.ACTION_DISPLAY_SETTINGS)
    if (!app.prj007.ui.ScreenOn.userOff.value) out += Advice(if (songOn != null && songOff != null && songOn > songOff * 2) "warn" else "info", "The players keep the screen on (sun button)",
        (if (songOn != null && songOff != null) "Here: ≈ %.1f %%/h with the player on screen, ≈ %.1f %%/h with the screen off. ".format(java.util.Locale.US, songOn, songOff) else "") +
            "The sun button on the players lets the screen turn off by itself.", "", "")
    // Battery
    val health = o.optString("health")
    if (health != "good" && health != "not given") out += Advice("warn", "Battery health: $health", "Android reports the battery as $health: the times above will shorten.", "Battery usage", Intent.ACTION_POWER_USAGE_SUMMARY)
    if (o.optInt("cycles") > 800) out += Advice("info", "${o.optInt("cycles")} charge cycles", "The battery has aged: it holds less than when new.", "Battery usage", Intent.ACTION_POWER_USAGE_SUMMARY)
    if (Governor.tempC >= 40f) out += Advice("warn", "The phone is hot (%.0f °C)".format(java.util.Locale.US, Governor.tempC), "Background work waits until it cools; visualisations and charging while playing add heat.", "", "")
    val pmgr = ctx.getSystemService(android.os.PowerManager::class.java)
    if (pmgr != null && !pmgr.isIgnoringBatteryOptimizations(ctx.packageName)) out += Advice("warn", "Android may stop playback in the background",
        "Battery optimisation is on for prj007: Android can stop it with the screen off. Set it to Unrestricted.", "App battery settings", "appdetails")
    if (Governor.saver) out += Advice("info", "Battery Saver is on", "prj007 draws visualisations at 30 fps, caches no songs ahead and holds its background work.", "Battery Saver", AndroidSettings.ACTION_BATTERY_SAVER_SETTINGS)
    // CPU / RAM
    if (cls == "LOW") out += Advice("warn", "A modest phone for prj007", "Run ReplayGain scans and indexing while charging; prefer the analyser styles; keep Loudness and Treble only where you need them.",
        "ReplayGain settings", "app:audio#ReplayGain (tagged music only)")
    val ramGb = o.optLong("ramMb") / 1024.0
    if (ramGb < 4.2) out += Advice("info", "%.0f GB of RAM".format(java.util.Locale.US, ramGb), "Covers are kept smaller in memory. With many apps open Android may close prj007 in the background.", "App details", "appdetails")
    // NAS
    o.optJSONObject("nas")?.takeIf { it.has("mbps") }?.let { n ->
        val m = n.optDouble("mbps")
        out += Advice(if (m < 2.5) "warn" else "ok", "NAS %.1f Mbit/s%s".format(java.util.Locale.US, m, if (n.optBoolean("vpn")) " over the VPN" else ""), nasVerdict(m), "Network, NAS and VPN", "app:network")
    }
    if (s.nasWrite) out += Advice("warn", "Writing to the NAS is on", "ReplayGain updates, covers and deletions go to the NAS: slow over the VPN, risky for files on a busy NAS. The values are kept in the app anyway.",
        "Write to the NAS", "app:caps#Write to the NAS")
    // Sound
    out += Advice("ok", "Crossfade, gapless and 24-bit output", "On this phone the sound chain takes %.1f %% of one core: these cost nothing noticeable.".format(java.util.Locale.US, o.optDouble("dspPct")),
        "Audio settings", "app:audio#Between songs")
    if (app.prj007.player.MainStall.count > 0) out += Advice("warn", "The screen froze ${app.prj007.player.MainStall.count}× in this run",
        "Each one is in the Player log with what the app was doing — collect the error logs to send it.", "Logs", "app:logs")
    return out.sortedBy { when (it.level) { "warn" -> 0; "info" -> 1; else -> 2 } }
}
