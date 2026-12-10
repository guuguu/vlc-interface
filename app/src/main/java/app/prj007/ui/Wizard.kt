@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package app.prj007.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.data.Zone

/** The setup wizard's pages. */
object WizardPages {
    class Page(val id: String, val title: String, val intro: String, val skip: String, val help: String)

    val pages = listOf(
        Page("perm", "Permissions", "What the app may do on the phone, and why. Tap a link to grant or set each one; the state underneath updates when you come back.",
            "Permissions not granted can be granted later in Android's settings for the app (or here again from Settings → Launch the setup wizard). " +
                "Until then the features that need them don't work.", "perms"),
        Page("import", "Import a saved setup", "Already used prj007 (or vlc interface) on another phone, or saved your setup before reinstalling? " +
            "Import it here and skip the rest: settings, NAS, passwords, radio, playlists, alarms, Plex, each player's last queue, subtitles kept in the app …",
            "Nothing imported: the app starts with its own defaults. Export / import stays in Settings.", "backup"),
        Page("library", "Library and files", "Where your songs and videos come from, and how the library is scanned.",
            "Defaults: automatic scanning, folders watched, album pictures from the internet. Sources can be added later in Library → LAN / Internet.", "library"),
        // 2026-12-10 20:22: VPN is on the Network page now (its own page showed nothing) — one page for both.
        Page("network", "Network, NAS and VPN", "Your shares, how the home NAS is reached at home and away through your VPN (ZeroTier, Tailscale…), " +
            "how long a NAS that doesn't answer counts as off line.",
            "Defaults are used; the NAS is used at home only until the VPN is set (Settings → Network, NAS and VPN).", "nas"),
        Page("caps", "Phone capabilities", "What this phone can do and how prj007 adapts to it: the Automatic profile (background work sized to the " +
            "phone, battery and heat), the screen type, and whether anything may be written to the NAS. The phone is measured once, shortly after " +
            "the app first opens.", "Automatic profile on, nothing written to the NAS (Settings → Phone capabilities).", "caps"),
        Page("plex", "Plex", "Your Plex server's music and videos in prj007's own players, with every sound and picture setting.",
            "Plex can be set later in Library → Plex.", "plex"),
        Page("audio", "Audio", "Start volume, preamp, ReplayGain, loudness, the sound engine (engine007) and what happens between songs (gapless or crossfade).",
            "The app's sound defaults are used (Settings → Audio).", "audio"),
        Page("playback", "Playback and gestures", "Gestures on the players, resuming and background playback.",
            "Defaults: all gestures on, resume on (Settings → Playback & gestures).", "playback"),
        Page("video", "Video", "Subtitle languages, decoding, picture and rotation.",
            "The system's language and rotation are used (Settings → Video).", "video"),
        Page("radio", "Radio", "Radio buffer and saving songs heard on the radio.",
            "Defaults: radio kept ready to save on Wi-Fi, songs saved to Music/Saved songs (Settings → Radio).", "radio"),
        Page("look", "Look", "Colours, sizes and menus.",
            "The app's default look is kept (Settings → Look).", "look"),
        Page("alarm", "Alarm clock", "Alarm sources, ringing, weather city and the clock.",
            "Alarms work with the default sound and settings (Settings → Alarm clock).", "alarm"),
        Page("vis", "Visualisation", "Patterns and colours shown with the music.",
            "The default pattern is used (Settings → Visualisation).", "vis"),
        Page("assoc", "Open with", "The file types prj007 offers to open when you tap a song, video or playlist in another app.",
            "prj007 offers itself for every type it plays (Settings → File associations).", "library"),
        Page("summary", "All set", "What's set and what was skipped. Tap an item to open it.", "", "start"),
    )

    /** Pages skipped / done this session (shown on the summary). */
    val skipped = androidx.compose.runtime.mutableStateListOf<String>()
    val done = androidx.compose.runtime.mutableStateListOf<String>()
    var guided by mutableStateOf(false)
}

/** One permission on the first page. */
private class Perm(val name: String, val role: String, val without: String, val runtime: Array<String> = emptyArray(),
                   val optional: Boolean = false, val granted: (Context) -> Boolean?, val open: (Context) -> Unit)

private fun has(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
private fun start(ctx: Context, i: Intent) = try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }
private fun appDetails(ctx: Context) { start(ctx, Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }

private fun perms(): List<Perm> = listOf(
    Perm("Notifications", "Player controls in the notification shade; the alarm notice and its buttons.",
        "No player controls outside the app; alarms may ring without their notice.",
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray(),
        granted = { androidx.core.app.NotificationManagerCompat.from(it).areNotificationsEnabled() },
        open = { c -> if (!start(c, Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, c.packageName))) appDetails(c) }),
    Perm("Music and videos", "Reading the songs and videos stored on the phone.",
        "The phone's own songs and videos don't appear in the Library (NAS and Internet sources still work).",
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
        granted = { c -> if (Build.VERSION.SDK_INT >= 33) has(c, Manifest.permission.READ_MEDIA_AUDIO) && has(c, Manifest.permission.READ_MEDIA_VIDEO) else has(c, Manifest.permission.READ_EXTERNAL_STORAGE) },
        open = ::appDetails),
    Perm("Nearby devices (Bluetooth)", "Names of Bluetooth outputs, their codec and the Bluetooth quality mode.",
        "Bluetooth outputs show without names; codec info and Bluetooth quality mode are unavailable.",
        arrayOf(Manifest.permission.BLUETOOTH_CONNECT), granted = { Build.VERSION.SDK_INT < 31 || has(it, Manifest.permission.BLUETOOTH_CONNECT) }, open = ::appDetails),
    Perm("Alarms and reminders", "Alarms ring exactly on the minute.",
        "Alarms may ring late or not at all.",
        granted = { app.prj007.alarm.AlarmScheduler.canExact(it) },
        open = { c -> if (!start(c, Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}")))) appDetails(c) }),
    Perm("Full-screen notifications", "The ringing alarm screen shows above the lock screen.",
        "A ringing alarm shows only as a notification; you have to unlock the phone to stop it.",
        granted = { c -> if (Build.VERSION.SDK_INT >= 34) (c.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).canUseFullScreenIntent() else true },
        open = { c -> if (Build.VERSION.SDK_INT < 34 || !start(c, Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:${c.packageName}")))) appDetails(c) }),
    Perm("Battery unrestricted", "Playback, radio saving and alarms keep running with the screen off.",
        "Android may pause playback, radio saving and alarm preparation when the screen is off.",
        granted = { Battery.unrestricted(it) }, open = { Battery.ask(it) }),
    Perm("Calendar", "Your alarms shown in the phone's calendar.",
        "Alarms aren't shown in the calendar.",
        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR), optional = true,
        granted = { has(it, Manifest.permission.READ_CALENDAR) && has(it, Manifest.permission.WRITE_CALENDAR) }, open = ::appDetails),
    Perm("Location (optional)", "Weather for where you are, on the clock.",
        "Weather uses the city you choose on the Alarm clock page.",
        arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), optional = true,
        granted = { has(it, Manifest.permission.ACCESS_COARSE_LOCATION) }, open = ::appDetails),
    Perm("Screen saver", "The clock while the phone charges: choose \"prj007 clock\" in Android's screen saver settings.",
        "", optional = true, granted = { null },
        open = { c -> if (!start(c, Intent(AndroidSettings.ACTION_DREAM_SETTINGS))) start(c, Intent(AndroidSettings.ACTION_DISPLAY_SETTINGS)) }),
    // 2026-12-10 20:22: two optional ones the app uses that weren't offered at installation.
    Perm("All files access (optional)", "Finds media in folders Android leaves out of its list (\".nomedia\", messaging apps), like VLC.",
        "Only the songs and videos Android lists are found.", optional = true,
        granted = { app.prj007.sources.library.AllFiles.granted() }, open = { app.prj007.sources.library.AllFiles.open(it) }),
    Perm("Modify system settings (optional)", "The video player's brightness swipe sets the phone's own brightness.",
        "The swipe only brightens the app's window for a moment.", optional = true,
        granted = { PhoneBrightness.canWrite(it) },
        open = { c -> if (!start(c, Intent(AndroidSettings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${c.packageName}")))) appDetails(c) }),
)

/** The setup wizard: Next / Skip / Help in a fixed header; the page scrolls under it. */
@Composable
fun WizardScreen(nav: Navigator, page: Int) {
    val W = WizardPages
    val pg = W.pages[page.coerceIn(0, W.pages.lastIndex)]
    val ctx = LocalContext.current
    val store = App.instance.store
    // Permission states, read again whenever the app comes back to the front.
    var tick by remember { mutableIntStateOf(0) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // Alarm system off (Settings): the alarm-only permissions aren't asked for.
    val alarmOn = app.prj007.alarm.Alarms.state.collectAsState().value.global.systemOn
    val list = remember(alarmOn) { perms().filter { alarmOn || it.name !in setOf("Alarms and reminders", "Full-screen notifications", "Calendar") } }
    var askFor by remember { mutableStateOf<Perm?>(null) }
    val req = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        tick++
        // Refused for good (Android no longer asks): open the app's settings page instead.
        val p = askFor; askFor = null
        if (p != null && r.values.any { !it }) appDetails(ctx)
    }
    var missing by remember { mutableStateOf<List<String>>(emptyList()) }
    var skipNote by remember { mutableStateOf(false) }

    fun goTo(i: Int) { nav.replace(Screen.Wizard(i.coerceIn(0, W.pages.lastIndex))) }
    fun finish() { store.update { it.copy(settings = it.settings.copy(wizardDone = true)) }; W.skipped.clear(); W.done.clear(); nav.back() }
    fun next() { W.skipped.remove(pg.id); if (pg.id !in W.done) W.done.add(pg.id); if (page >= W.pages.lastIndex) finish() else goTo(page + 1) }
    fun check(): List<String> {
        @Suppress("UNUSED_VARIABLE") val t = tick
        return when (pg.id) {
            "perm" -> list.filter { !it.optional && it.granted(ctx) == false }.map { "${it.name}: ${it.without}" }
            "library" -> if (list.firstOrNull { it.name == "Music and videos" }?.granted(ctx) != true && store.current.sources.isEmpty() &&
                !app.prj007.sources.plex.Plex.state.value.signedIn) listOf("No phone music access, no NAS, Internet or Plex source: the Library stays empty.") else emptyList()
            // By name (2026-12-10 20:22): the list is shorter when the alarm system is off, so positions moved.
            "alarm" -> list.filter { it.name in setOf("Alarms and reminders", "Full-screen notifications", "Battery unrestricted") && it.granted(ctx) == false }
                .map { "${it.name}: ${it.without}" }
            else -> emptyList()
        }
    }

    CompositionLocalProvider(LocalShowNow provides true) {
    Column(Modifier.fillMaxSize()) {
        // Fixed header: never scrolls with the page.
        Scaled {
            Column(Modifier.fillMaxWidth().background(C.card)) {
                PageTitle(pg.title, Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = (6 * sg()).dp))
                // Title on its own row, the first one (18:00): "Setup · N of M" and the page title, then the buttons.
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = (6 * sg()).dp), verticalAlignment = Alignment.CenterVertically) {
                    HeaderPill("‹", false) { if (page > 0) goTo(page - 1) else nav.back() }
                    Box(Modifier.weight(1f))
                    HeaderPill("Help", false) { HelpGuide.history.clear(); HelpGuide.pos = -1; nav.go(Screen.Help(pg.help)) }
                    if (pg.id != "summary") HeaderPill("Skip", false) { skipNote = true }
                    HeaderPill(if (pg.id == "summary") "Finish" else "Next", true) {
                        val m = check(); if (m.isEmpty()) next() else missing = m
                    }
                }
                // "Setup · N of M" under the buttons (18:03: only the title above them).
                Text("Setup · ${page + 1} of ${W.pages.size}", color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(accent()))
            }
        }
        val scroll = rememberScrollState()
        LaunchedEffect(page) { scroll.scrollTo(0) }
        Column(Modifier.weight(1f).scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
            Box(Modifier.height(6.dp))
            LinkRow("Close the wizard, use the default setup, I'll set it up later") { finish() }
            LinkRow("Guide me through the setup step by step" + if (W.guided) "  ✓" else "") {
                W.guided = true; if (pg.id == "perm" || pg.id == "summary") goTo(if (pg.id == "summary") 0 else page) }
            Text(pg.intro, color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = (4 * sg()).dp))
            if (W.guided) HelpGuide.chapter(pg.help)?.pages?.firstOrNull()?.let { (t, txt) ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.dp, accent().copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(12.dp)) {
                    Text(t, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(txt, color = C.muted, fontSize = 13.sp)
                }
            }
            when (pg.id) {
                "perm" -> {
                    @Suppress("UNUSED_VARIABLE") val t = tick
                    CardBox {
                        list.forEachIndexed { i, p ->
                            if (i > 0) Divider()
                            val g = p.granted(ctx)
                            Column(Modifier.fillMaxWidth().explain(p.name, p.role).padding(horizontal = 14.dp, vertical = (10 * sg()).dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                    Text(if (g == true) "Open settings ▶" else if (p.runtime.isNotEmpty()) "Grant ▶" else "Open settings ▶", color = WIZ_GREEN, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable {
                                            if (g != true && p.runtime.isNotEmpty()) { askFor = p; req.launch(p.runtime) } else p.open(ctx)
                                        }.padding(6.dp))
                                }
                                Text(p.role, color = C.muted, fontSize = 13.sp)
                                when (g) {
                                    true -> NowLine("granted ✓")
                                    false -> NowLine("not granted" + if (p.without.isNotEmpty()) " — ${p.without}" else "", bad = !p.optional)
                                    null -> NowLine("set in Android's settings")
                                }
                            }
                        }
                    }
                    SectionTitle("Granted at install")
                    CardBox {
                        Column(Modifier.padding(14.dp)) {
                            Text("Internet, network state, finding the NAS on the home network, keeping the phone awake while playing, starting again after a reboot.",
                                color = C.muted, fontSize = 13.sp)
                            NowLine("granted ✓")
                        }
                    }
                }
                "import" -> CardBox {
                    ValueRow("Import a setup file", "Opens Export / import: choose the file and the parts to apply", "Open ▶") { nav.go(Screen.Backup) }
                }
                "library" -> {
                    val st by store.state.collectAsState()
                    SectionTitle("Sources")
                    CardBox {
                        val lan = st.sources.filter { it.zone == Zone.LAN }; val net = st.sources.filter { it.zone == Zone.INTERNET }
                        ValueRow("NAS and shares", "Add a home server", "Add ▶") { nav.go(Screen.EditSource(Zone.LAN)) }
                        Column(Modifier.padding(start = 16.dp, bottom = 8.dp)) { NowLine(if (lan.isEmpty()) "none" else lan.joinToString { it.name.ifBlank { it.host } }) }
                        Divider()
                        ValueRow("Internet sources", "Add a server on the internet", "Add ▶") { nav.go(Screen.EditSource(Zone.INTERNET)) }
                        Column(Modifier.padding(start = 16.dp, bottom = 8.dp)) { NowLine(if (net.isEmpty()) "none" else net.joinToString { it.name.ifBlank { it.host } }) }
                    }
                    SectionTitle("Media folders on the phone")
                    MediaFoldersCard()
                    SettingsGroupBody(nav, "library")
                }
                "radio" -> {
                    val st by store.state.collectAsState()
                    CardBox { Column(Modifier.padding(14.dp)) { Text("Radio favourites", color = C.text, fontSize = 15.sp); NowLine("${st.stations.size} stations") } }
                    SettingsGroupBody(nav, "radio")
                }
                "alarm" -> HelpHost { Column { AlarmSettingsBody(nav) } }
                // Plex (2026-12-10 20:22): signed in → the server card (address, progress switch, rescan); else signing in
                // opens the Plex tab (its sign-in page needs the whole screen).
                "plex" -> {
                    val px by app.prj007.sources.plex.Plex.state.collectAsState()
                    if (px.signedIn) PlexServerCard(px)
                    else CardBox {
                        ValueRow("Sign in to Plex", "In Library → Plex: Plex's own page inside prj007, or a code for plex.tv/link", "Open ▶") {
                            nav.go(Screen.Library(5, 0))
                        }
                        Column(Modifier.padding(start = 16.dp, bottom = 8.dp)) { NowLine("not signed in") }
                    }
                }
                "summary" -> {
                    CardBox {
                        W.pages.dropLast(1).forEachIndexed { i, p ->
                            if (i > 0) Divider()
                            val state = when (p.id) { in W.done -> "set ✓"; in W.skipped -> "skipped — defaults used"; else -> "not visited" }
                            Column(Modifier.fillMaxWidth().clickable { goTo(i) }.padding(horizontal = 14.dp, vertical = (10 * sg()).dp)) {
                                Row { Text(p.title, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f)); Text("▶", color = WIZ_GREEN, fontSize = SYM) }
                                NowLine(state, bad = p.id in W.skipped)
                            }
                        }
                    }
                    Text("Everything stays in Settings; the wizard can be launched again from the last item of the main Settings page.", color = C.muted, fontSize = 12.sp)
                }
                else -> SettingsGroupBody(nav, pg.id)
            }
            Box(Modifier.height(24.dp))
        }
    }
    }

    if (missing.isNotEmpty()) AlertDialog(scrollText = false, onDismissRequest = { missing = emptyList() }, containerColor = C.panel,
        title = { Text("Not everything is set", color = C.text) },
        text = {
            Column(Modifier.vScroll(), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
                Text("Without these, this is what won't work or won't appear:", color = C.muted, fontSize = 13.sp)
                missing.forEach { Text("• $it", color = C.text, fontSize = 14.sp) }
            }
        },
        confirmButton = { STextButton({ missing = emptyList() }) { Text("Set it now", color = accent(), fontWeight = FontWeight.Bold) } },
        dismissButton = { STextButton({ missing = emptyList(); next() }) { Text("Go on without it") } })
    if (skipNote) AlertDialog(onDismissRequest = { skipNote = false }, containerColor = C.panel,
        title = { Text("Skip ${pg.title}?", color = C.text) },
        text = { Text(pg.skip + "\n\nYou can set all of this later in the Settings menu.", color = C.text, fontSize = 14.sp) },
        confirmButton = { STextButton({
            skipNote = false; if (pg.id !in W.skipped) W.skipped.add(pg.id); W.done.remove(pg.id); goTo(page + 1)
        }) { Text("Skip", color = accent(), fontWeight = FontWeight.Bold) } },
        dismissButton = { STextButton({ skipNote = false }) { Text("Stay") } })
}

@Composable
private fun HeaderPill(t: String, filled: Boolean, onClick: () -> Unit) {
    val a = accent()
    Box(Modifier.padding(start = 4.dp).btnLook(if (filled) BtnState.MAIN else BtnState.NORMAL, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = BTN_PAD_H, vertical = BTN_PAD_V),
        contentAlignment = Alignment.Center) {
        Text(t, color = if (filled) Color(0xFF1A0E05) else C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun LinkRow(t: String, onClick: () -> Unit) {
    Text("› $t", color = accent(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = (6 * sg()).dp))
}

/** One Android permission on Settings → Android permissions: its Android name(s), what it's for, what's lost without it. */
private class APerm(val name: String, val android: String, val role: String, val without: String, val runtime: Array<String> = emptyArray(),
                    val optional: Boolean = false, val na: String = "", val granted: (Context) -> Boolean?, val open: (Context) -> Unit)

private const val P = "android.permission."
private fun allPerms(): List<APerm> {
    val v = Build.VERSION.SDK_INT
    fun inst(c: Context, p: String) = has(c, P + p)
    fun only(min: Int, max: Int = 99) = v in min..max
    val ver = "Not used on this Android version"
    return listOf(
        APerm("Notifications", "POST_NOTIFICATIONS", "Player controls in the notification shade, the alarm notice and its buttons.",
            "no player controls outside the app; alarms may ring without their notice.",
            if (only(33)) arrayOf(P + "POST_NOTIFICATIONS") else emptyArray(),
            granted = { androidx.core.app.NotificationManagerCompat.from(it).areNotificationsEnabled() },
            open = { c -> if (!start(c, Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, c.packageName))) appDetails(c) }),
        APerm("Music (audio files)", "READ_MEDIA_AUDIO", "Reading the songs stored on the phone.",
            "the phone's own songs don't appear in the Library (NAS, Internet and radio still work).",
            if (only(33)) arrayOf(P + "READ_MEDIA_AUDIO") else emptyArray(), na = ver,
            granted = { c -> if (only(33)) inst(c, "READ_MEDIA_AUDIO") else null }, open = ::appDetails),
        APerm("Videos", "READ_MEDIA_VIDEO", "Reading the videos stored on the phone.",
            "the phone's own videos don't appear in the Library.",
            if (only(33)) arrayOf(P + "READ_MEDIA_VIDEO") else emptyArray(), na = ver,
            granted = { c -> if (only(33)) inst(c, "READ_MEDIA_VIDEO") else null }, open = ::appDetails),
        APerm("Storage (Android 12 and older)", "READ_EXTERNAL_STORAGE", "Reading songs and videos on the phone (older Android versions).",
            "the phone's own songs and videos don't appear in the Library.",
            if (only(0, 32)) arrayOf(P + "READ_EXTERNAL_STORAGE") else emptyArray(), na = ver,
            granted = { c -> if (only(0, 32)) inst(c, "READ_EXTERNAL_STORAGE") else null }, open = ::appDetails),
        APerm("All files access", "MANAGE_EXTERNAL_STORAGE", "Reads the whole storage like VLC: media in folders Android leaves out of its list (\".nomedia\", messaging apps).",
            "only the songs and videos Android lists are found.", optional = true,
            granted = { app.prj007.sources.library.AllFiles.granted() }, open = { app.prj007.sources.library.AllFiles.open(it) }),
        APerm("Phone music folders", "folder access (Android's folder picker)", "Folders the app may write in: album pictures next to the songs, ReplayGain tags in the files.",
            "pictures and ReplayGain stay in the app; phone files aren't changed.", optional = true,
            granted = { app.prj007.sources.media.CoverArt.phoneAccessGranted(it) }, open = { }),
        APerm("Nearby devices (Bluetooth)", "BLUETOOTH_CONNECT", "Names of Bluetooth outputs, their codec and the Bluetooth quality mode.",
            "Bluetooth outputs show without names; codec info and the quality mode are unavailable.",
            if (only(31)) arrayOf(P + "BLUETOOTH_CONNECT") else emptyArray(), na = ver,
            granted = { c -> if (only(31)) inst(c, "BLUETOOTH_CONNECT") else null }, open = ::appDetails),
        APerm("Bluetooth (Android 11 and older)", "BLUETOOTH", "Bluetooth output names on older Android versions.",
            "Bluetooth outputs show without names.", na = ver,
            granted = { c -> if (only(0, 30)) inst(c, "BLUETOOTH") else null }, open = ::appDetails),
        APerm("Exact alarms (Android 12)", "SCHEDULE_EXACT_ALARM", "Alarms ring exactly on the minute.",
            "alarms may ring late or not at all.", na = ver,
            granted = { c -> if (only(31, 32)) app.prj007.alarm.AlarmScheduler.canExact(c) else null },
            open = { c -> if (!start(c, Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}")))) appDetails(c) }),
        APerm("Alarms and reminders", "USE_EXACT_ALARM", "Alarms ring exactly on the minute (Android 13 and newer, given with the app).",
            "alarms may ring late or not at all.", na = ver,
            granted = { c -> if (only(33)) app.prj007.alarm.AlarmScheduler.canExact(c) else null },
            open = { c -> if (!start(c, Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}")))) appDetails(c) }),
        APerm("Full-screen notifications", "USE_FULL_SCREEN_INTENT", "The ringing alarm screen shows above the lock screen.",
            "a ringing alarm shows only as a notification; you unlock the phone to stop it.",
            granted = { c -> if (v >= 34) (c.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).canUseFullScreenIntent() else inst(c, "USE_FULL_SCREEN_INTENT") },
            open = { c -> if (v < 34 || !start(c, Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:${c.packageName}")))) appDetails(c) }),
        APerm("Battery unrestricted", "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "Playback, radio saving and alarms keep running with the screen off.",
            "Android may pause playback between songs, radio saving and alarm preparation when the screen is off.",
            granted = { Battery.unrestricted(it) }, open = { Battery.ask(it) }),
        APerm("Read calendar", "READ_CALENDAR", "Finding the calendar where the alarms are shown.",
            "alarms aren't shown in the phone's calendar.", arrayOf(P + "READ_CALENDAR"), optional = true,
            granted = { inst(it, "READ_CALENDAR") }, open = ::appDetails),
        APerm("Write calendar", "WRITE_CALENDAR", "Putting the alarms into the chosen calendar.",
            "alarms aren't written into the phone's calendar.", arrayOf(P + "WRITE_CALENDAR"), optional = true,
            granted = { inst(it, "WRITE_CALENDAR") }, open = ::appDetails),
        APerm("Approximate location", "ACCESS_COARSE_LOCATION", "Weather on the clock for where you are; \"moving 150 m counts as awake\".",
            "weather uses the city chosen on the Alarm clock page; the wake check doesn't use moving.", arrayOf(P + "ACCESS_COARSE_LOCATION"), optional = true,
            granted = { inst(it, "ACCESS_COARSE_LOCATION") }, open = ::appDetails),
        APerm("Precise location", "ACCESS_FINE_LOCATION", "A more exact place for the wake check's 150 m.",
            "the wake check uses the approximate place (less exact).", arrayOf(P + "ACCESS_FINE_LOCATION"), optional = true,
            granted = { inst(it, "ACCESS_FINE_LOCATION") }, open = ::appDetails),
        APerm("Screen saver", "Android's screen saver setting", "The clock while the phone charges (\"prj007 clock\").",
            "no clock while charging.", optional = true, na = "This phone has no screen saver setting",
            granted = { c -> app.prj007.alarm.ClockDream.status(c).let { st -> if (!st.available) null else st.chosen == true && st.enabled != false && st.whileCharging != false } },
            open = { app.prj007.alarm.ClockDream.open(it) }),
        APerm("Modify system settings", "WRITE_SETTINGS", "The video player's brightness swipe sets the phone's own brightness (in step with it, nothing locked).",
            "the swipe only brightens the app's window for a moment, dropped when the phone's brightness is changed.", optional = true,
            granted = { PhoneBrightness.canWrite(it) },
            open = { c -> if (!start(c, Intent(AndroidSettings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${c.packageName}")))) appDetails(c) }),
        APerm("Internet", "INTERNET", "Radio, NAS and Internet sources, album pictures, weather, subtitles.",
            "only the phone's own files play; no radio, NAS, pictures or weather.", granted = { inst(it, "INTERNET") }, open = ::appDetails),
        APerm("Network state", "ACCESS_NETWORK_STATE", "Knowing Wi-Fi / mobile data / VPN: the VPN rules, data saving, NAS checks.",
            "the app can't tell home from away or mobile data; NAS and VPN rules don't work.", granted = { inst(it, "ACCESS_NETWORK_STATE") }, open = ::appDetails),
        APerm("Wi-Fi state", "ACCESS_WIFI_STATE", "Recognising the home Wi-Fi and its subnet.",
            "home isn't recognised by its Wi-Fi; the NAS is looked for on every network.", granted = { inst(it, "ACCESS_WIFI_STATE") }, open = ::appDetails),
        APerm("Wi-Fi multicast", "CHANGE_WIFI_MULTICAST_STATE", "Finding NAS and media servers on the home network.",
            "\"Found on your LAN\" stays empty; shares are added by address.", granted = { inst(it, "CHANGE_WIFI_MULTICAST_STATE") }, open = ::appDetails),
        APerm("Background service", "FOREGROUND_SERVICE", "Playing while the app is in the background, with its notification.",
            "playback stops when you leave the app.", granted = { inst(it, "FOREGROUND_SERVICE") }, open = ::appDetails),
        APerm("Media playback service", "FOREGROUND_SERVICE_MEDIA_PLAYBACK", "The kind of background work Android needs for playing (Android 14+).",
            "playback stops when you leave the app.", na = ver,
            granted = { c -> if (only(34)) inst(c, "FOREGROUND_SERVICE_MEDIA_PLAYBACK") else null }, open = ::appDetails),
        APerm("Data sync service", "FOREGROUND_SERVICE_DATA_SYNC", "ReplayGain scans and radio saving in the background (Android 14+).",
            "scans and radio saving stop when you leave the app.", na = ver,
            granted = { c -> if (only(34)) inst(c, "FOREGROUND_SERVICE_DATA_SYNC") else null }, open = ::appDetails),
        APerm("Keep awake", "WAKE_LOCK", "Keeps the phone working while it plays with the screen off.",
            "music, radio and scans may stop when the screen goes off.", granted = { inst(it, "WAKE_LOCK") }, open = ::appDetails),
        APerm("Start after a reboot", "RECEIVE_BOOT_COMPLETED", "Sets the alarms again after the phone restarts.",
            "after a restart, alarms don't ring until the app is opened.", granted = { inst(it, "RECEIVE_BOOT_COMPLETED") }, open = ::appDetails),
        APerm("Vibration", "VIBRATE", "Alarm and short-alarm vibration.",
            "alarms don't vibrate.", granted = { inst(it, "VIBRATE") }, open = ::appDetails),
    )
}

/**
 * Settings → Android permissions (2026-11-29 15:40 / 15:52): every permission the app uses, one row each, with a switch that
 * shows what Android allows now (read again when you come back) and acts like its row elsewhere — a permission Android can
 * ask for is asked; otherwise (or once given) Android's own page opens. Under each: what is lost without it. The rows also
 * stay where they were.
 */
@Composable
fun AndroidPermissionsBody() {
    val ctx = LocalContext.current
    val tick = resumeTick()
    var bump by remember { mutableIntStateOf(0) }
    var askFor by remember { mutableStateOf<APerm?>(null) }
    val req = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        bump++
        val p = askFor; askFor = null
        if (p != null && r.values.any { !it }) appDetails(ctx)   // refused for good: Android's app page instead
    }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        } catch (_: Exception) {}
        bump++
    }
    val list = remember { allPerms() }
    @Suppress("UNUSED_VARIABLE") val t = tick + bump
    // Double tap anywhere on the page (16:01): back to the top, where "not granted" goes on to the next one.
    Column(Modifier.fillMaxWidth().pointerInput(Unit) { detectTapGestures(onDoubleTap = { PermsPage.toTop++ }) },
        verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
    // Count on top (2026-11-29 15:59): "N granted / M not granted"; rows not used on this Android version aren't counted.
    val states = list.map { it.granted(ctx) }
    val yes = states.count { it == true }; val no = states.count { it == false }; val na = states.count { it == null }
    CardBox {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = (12 * sg()).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$yes granted", color = WIZ_GREEN, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("  /  ", color = C.muted, fontSize = 20.sp)
                // A tap on "not granted" (16:00): the page scrolls to the next permission not granted (the first one the
                // first time, 16:01: then the one after the last shown, round) and lights it; a double tap goes back up.
                val noIdx = states.indices.filter { states[it] == false }
                Text("$no not granted", color = if (no > 0) C.bad else C.muted, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).combinedClickable(enabled = noIdx.isNotEmpty(),
                        onDoubleClick = { PermsPage.toTop++ }, onClick = {
                            val k = noIdx.firstOrNull { it >= PermsPage.nextFrom } ?: noIdx.first()
                            PermsPage.nextFrom = k + 1
                            SettingsAnchor.go("perms", list[k].name, null)
                        }).padding(horizontal = 4.dp, vertical = 2.dp))
            }
            if (na > 0) Text("$na not used on this Android version", color = C.muted, fontSize = 12.sp)
        }
    }
    CardBox {
        list.forEachIndexed { i, p ->
            if (i > 0) Divider()
            val g = p.granted(ctx)
            fun act() {
                when {
                    p.name == "Phone music folders" -> tree.launch(null)
                    g != true && p.runtime.isNotEmpty() -> { askFor = p; req.launch(p.runtime) }
                    else -> p.open(ctx)
                }
            }
            PermRow(p.name, p.role, g == true) { act() }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = (8 * sg()).dp)) {
                Text(p.android, color = C.muted.copy(alpha = 0.7f), fontSize = 11.sp)
                Text("If not granted: " + p.without, color = if (g == false && !p.optional) C.bad else C.muted, fontSize = 12.sp)
                when (g) {
                    true -> NowLine("granted ✓")
                    false -> NowLine("not granted", bad = !p.optional)
                    null -> NowLine(p.na.ifEmpty { "set in Android's settings" })
                }
            }
        }
    }
    Text("Every permission the app uses, one row each. The same switches stay on their own pages too (Playback & gestures, " +
        "Library & files, Alarm clock). A tap asks, or opens Android's page; the switch follows when you come back.",
        color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Android permissions page: double tap → back to the top; where "not granted" goes next. */
object PermsPage {
    var toTop by mutableIntStateOf(0)
    var nextFrom = 0
}

/** One permission: name, what it's for, and a switch with Android's state (a tap anywhere on the row acts). */
@Composable
private fun PermRow(name: String, role: String, on: Boolean, act: () -> Unit) {
    val ex = LocalExplain.current
    Row(Modifier.anchor(name).fillMaxWidth().combinedClickable(onClick = act, onLongClick = { ex(name, role) }, onDoubleClick = { PermsPage.toTop++ })
        .padding(start = 16.dp, end = 16.dp, top = (10 * sg()).dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(role, color = C.muted, fontSize = 13.sp)
        }
        AppSwitch(on, { act() })
    }
}
