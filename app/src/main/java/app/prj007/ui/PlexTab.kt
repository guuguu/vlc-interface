package app.prj007.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.player.Origin
import app.prj007.player.PlayItem
import app.prj007.sources.plex.Plex
import app.prj007.util.fmtTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Library → Plex (2026-12-10, request 243; mock-up approved 00:52). The server card (where it answers, "Write progress
 * to Plex", Rescan library), then the music: Artists · Albums · Genres · Plex playlists · Recently added. A song tapped
 * plays in the songs player with the rest of its album / playlist after it; long press for Play next, Add to queue, Add
 * to playlist and — albums and artists — a rescan of that folder only. Plex videos come with the video work.
 */
internal data class PlexView(val title: String, val mode: String, val node: Plex.Node? = null)

/** Work started from Plex menus: lives on after the menu (or the tab) closes; on the screen's thread between reads. */
internal val plexWork = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main)

internal object PlexUi {
    /** The music library's key on the server (its first music library). */
    var section = ""
    /** Film and TV libraries (2026-12-10 11:45). */
    var films: List<String> = emptyList()
    var shows: List<String> = emptyList()
    var videoStack: List<PlexView> = emptyList()
    var stack: List<PlexView> = emptyList()
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlexTab(nav: Navigator) {
    val st by Plex.state.collectAsState()
    val kind = App.instance.store.state.collectAsState().value.settings.libraryKind
    if (!st.signedIn) { PlexSignIn(); return }
    if (kind == "video") { PlexVideo(nav, st); return }          // Plex videos (2026-12-10 11:45)
    var stack by remember { mutableStateOf(PlexUi.stack.ifEmpty { listOf(PlexView("Albums", "albums")) }) }
    fun go(v: PlexView) { stack = stack + v; PlexUi.stack = stack }
    fun mode(m: String, t: String) { stack = listOf(PlexView(t, m)); PlexUi.stack = stack }
    BackHandler(enabled = stack.size > 1) { stack = stack.dropLast(1); PlexUi.stack = stack }
    LaunchedEffect(st.serverId) { Plex.connect() }
    var sections by remember { mutableStateOf<List<Plex.Section>?>(null) }
    LaunchedEffect(st.online, st.serverId) {
        if (st.online) {
            val s = Plex.sections()
            sections = s
            PlexUi.section = s.firstOrNull { it.type == "artist" }?.key ?: ""
            PlexUi.films = s.filter { it.type == "movie" }.map { it.key }
            PlexUi.shows = s.filter { it.type == "show" }.map { it.key }
        }
    }
    val view = stack.last()
    var rows by remember(view, st.online, sections) { mutableStateOf<List<Plex.Node>?>(null) }
    LaunchedEffect(view, st.online, sections) {
        val sec = PlexUi.section
        if (!st.online || (sec.isEmpty() && view.node == null && view.mode != "playlists")) { rows = null; return@LaunchedEffect }
        rows = when (view.mode) {
            "artists" -> Plex.artists(sec)
            "albums" -> Plex.albums(sec)
            "recent" -> Plex.recent(sec)
            "genres" -> Plex.genres(sec)
            "playlists" -> Plex.playlists()
            "children" -> view.node?.let { n ->
                when (n.kind) { "playlist", "genre" -> Plex.items(n.path); else -> Plex.children(n.key) } } ?: emptyList()
            else -> emptyList()
        }
    }
    var menuFor by remember { mutableStateOf<Plex.Node?>(null) }
    val list = rememberLazyListState()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), state = list) {
        item { PlexServerCard(st) }
        item {
            AutoFitRow(Modifier.padding(vertical = 8.dp), spacing = 6.dp) {
                listOf("artists" to "Artists", "albums" to "Albums", "genres" to "Genres", "playlists" to "Plex playlists", "recent" to "Recently added")
                    .forEach { (m, t) -> Pill(t, filled = stack.first().mode == m) { mode(m, t) } }
            }
        }
        if (stack.size > 1) item {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("‹ " + stack[stack.size - 2].title) { stack = stack.dropLast(1); PlexUi.stack = stack }
                Text(view.title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp).weight(1f))
            }
        }
        val r = rows
        when {
            !st.online -> item {
                Text(if (st.checking) "Looking for the Plex server…" else st.note.ifEmpty { "Plex server not found" },
                    color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
            }
            r == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = accent()) } }
            r.isEmpty() -> item { Text(if (sections?.none { it.type == "artist" } == true) "No music library on this Plex server." else "Nothing here.",
                color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp)) }
            else -> itemsIndexed(r, key = { i, n -> n.kind + n.key + "#" + i }) { i, n ->
                PlexRow(n, onClick = {
                    if (n.kind == "track") {
                        val songs = r.filter { it.kind == "track" }
                        val items = songs.mapNotNull { Plex.toItem(it) }
                        val at = songs.indexOf(n).coerceAtLeast(0)
                        Plex.dlog("tap", items.size == songs.size, "Song tapped in \"${view.title}\": ${items.size} of ${songs.size} songs " +
                            "sent to the queue" + (if (items.size < songs.size) " (the others have no file part or no server chosen)" else ""), everyMs = 0)
                        if (items.isNotEmpty()) {
                            App.instance.player.playQueue(items, at.coerceAtMost(items.size - 1), Origin("plex", title = view.title))
                            nav.go(Screen.Music)
                        }
                    } else go(PlexView(n.title, "children", n))
                }, onLong = { menuFor = n })
            }
        }
        item { Box(Modifier.padding(bottom = 24.dp)) }
    }
    menuFor?.let { n -> PlexMenu(n, view, nav) { menuFor = null } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlexRow(n: Plex.Node, onClick: () -> Unit, onLong: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = lrDp(56)).combinedClickable(onClick = onClick, onLongClick = onLong).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val sv = Plex.state.value.server
        if (n.kind != "track" && n.kind != "genre" && sv != null && n.thumb.isNotEmpty())
            Cover("plex://${sv.id}/thumb?p=" + Uri.encode(n.thumb), 44)
        else Box(Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)).background(C.card2), contentAlignment = Alignment.Center) {
            Text(when (n.kind) { "track" -> if (n.index > 0) n.index.toString() else "♪"; "genre" -> "#"; "playlist" -> "≡"; else -> "♫" },
                color = accent(), fontSize = 16.sp)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(n.title, color = C.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = when (n.kind) {
                "track" -> listOf(n.sub, if (n.durationMs > 0) fmtTime(n.durationMs) else "").filter { it.isNotEmpty() }.joinToString(" · ")
                "artist" -> if (n.count > 0) "${n.count} albums" else ""
                else -> n.sub
            }
            if (sub.isNotEmpty()) Text(sub, color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SymButton(onLong) { SymIcon(Icons.Filled.MoreVert, "Menu", tint = C.muted) }
    }
}

/** Long press on a Plex row: play, queue, playlist, and (albums / artists) a rescan of that folder only. */
@Composable
internal fun PlexMenu(n: Plex.Node, view: PlexView?, nav: Navigator? = null, onClose: () -> Unit) {
    // 2026-12-10 10:41 ("add to queue, add to playlist from plex side is not working"): the work was started in the menu's
    // own scope and the menu closed first — closing it cancelled the work before the songs were read. Now on a scope
    // that outlives the menu (and the tab).
    val scope = plexWork
    val p = App.instance.player
    suspend fun items(): List<PlayItem> = Plex.songsOf(n).mapNotNull { Plex.toItem(it) }
    fun run(block: suspend () -> Unit) { onClose(); scope.launch { block() } }
    if (n.kind in setOf("movie", "show", "season", "episode")) { PlexVideoMenu(n, nav, onClose); return }
    AlertDialog(onDismissRequest = onClose, containerColor = C.panel,
        title = { Text(n.title, color = C.text, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column {
                SMenuItem({ Text("Play") }, { run {
                    val l = items(); if (l.isNotEmpty()) p.playQueue(l, 0, Origin("plex", title = n.title)) else ShortNote.hint("No songs found")
                } })
                // 2026-12-10 11:12: adding makes the songs player the active one (radio / video stop, the added songs play).
                SMenuItem({ Text("Play next") }, { run { val l = items(); if (l.isNotEmpty()) { val k = p.addSongsMakeActive(l, next = true); ShortNote.show("$k to play next") } else noSongs(n) } })
                SMenuItem({ Text("Add to queue") }, { run { val l = items(); if (l.isNotEmpty()) { val k = p.addSongsMakeActive(l, next = false); ShortNote.show("$k added to the queue") } else noSongs(n) } })
                SMenuItem({ Text("Add to playlist…") }, { run { val l = items(); if (l.isNotEmpty()) {
                    FileDialogs.addToThen = { added -> p.addSongsMakeActive(added, next = false) }
                    FileDialogs.addTo = l
                } else noSongs(n) } })
                if (n.kind == "album" || n.kind == "artist") SMenuItem({ Text("Rescan this ${n.kind} on Plex") }, { run {
                    val folder = Plex.folderOf(n)
                    if (folder.isEmpty()) ShortNote.hint("Its folder on the server isn't known")
                    else ShortNote.show(Plex.rescan(PlexUi.section, folder))
                } })
            }
        },
        confirmButton = { STextButton(onClose) { Text("Close") } })
}

internal fun noSongs(n: Plex.Node) {
    ShortNote.hint("No playable songs found in \"${n.title}\"")
    Plex.dlog("menu:nosongs", false, "Menu action found no playable songs in ${n.kind} ${n.title} (rk ${n.key})", everyMs = 0)
}

/** The server card: where it answers, the switch, Rescan library, other servers, address, sign-out. */
@Composable
internal fun PlexServerCard(st: Plex.Status, video: Boolean = false) {
    val scope = rememberCoroutineScope()
    var addrAsk by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    var outAsk by remember { mutableStateOf(false) }
    CardBox(Modifier.padding(top = 12.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(st.server?.name ?: "Plex server", color = C.text, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val (t, ok) = when {
                    st.checking -> "Looking…" to null
                    st.online -> ("On line · " + st.via) to true
                    else -> "Not answering" to false
                }
                Text(t, color = when (ok) { true -> C.ok; false -> C.bad; null -> C.muted }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Text(listOfNotNull(
                st.user.ifEmpty { null }?.let { "Signed in as $it" + if (st.server?.owned == true) " (owner)" else "" },
                if (st.customAddress.isNotEmpty()) "address ${st.customAddress}" else "address Auto",
                st.base.takeIf { st.online && it.isNotEmpty() }?.substringAfter("://"),
            ).joinToString(" · "), color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
            ToggleRow("Write progress to Plex",
                "Where you are in a Plex song is sent to your Plex server while it plays, and a song heard to 90 % is marked as played there " +
                    "(Plex's own list, the same as its own apps do). Nothing is ever written to the files on your NAS. Off: prj007 only reads from Plex.",
                st.writeProgress) { Plex.setWriteProgress(it) }
            AutoFitRow(Modifier.padding(top = 4.dp), spacing = 6.dp) {
                // Video mode (2026-12-10 11:45): every film and TV library; music: the music library.
                val secs = if (video) PlexUi.films + PlexUi.shows else listOfNotNull(PlexUi.section.ifEmpty { null })
                Pill("↻ Rescan library", enabled = st.online && secs.isNotEmpty()) {
                    scope.launch { ShortNote.show(secs.map { Plex.rescan(it) }.last()) }
                }
                Pill("Address") { addrAsk = true }
                if (st.servers.size > 1) Pill("Server") { pick = true }
                Pill("Refresh") { scope.launch { Plex.refreshServers() } }
                Pill("Sign out") { outAsk = true }
            }
            if (st.lastRescan.isNotEmpty()) Text("Last rescan asked: ${st.lastRescan}", color = C.muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
    if (addrAsk) {
        var a by remember { mutableStateOf(st.customAddress) }
        AlertDialog(onDismissRequest = { addrAsk = false }, containerColor = C.panel,
            title = { Text("Plex server address", color = C.text) },
            text = {
                Column {
                    Text("Empty = Auto: the server's home address at home, the VPN address of the same machine when away (from your NAS entries), " +
                        "then its other addresses. Type one only if Auto doesn't find it, e.g. the server's VPN address.", color = C.muted, fontSize = 13.sp)
                    androidx.compose.material3.OutlinedTextField(a, { a = it.trim() }, singleLine = true,
                        placeholder = { Text("192.168.192.40:32400") }, modifier = Modifier.padding(top = 8.dp).fillMaxWidth())
                }
            },
            confirmButton = { STextButton({ addrAsk = false; Plex.setCustomAddress(a) }) { Text("Save", color = accent(), fontWeight = FontWeight.Bold) } },
            dismissButton = { STextButton({ addrAsk = false }) { Text("Cancel") } })
    }
    if (pick) AlertDialog(onDismissRequest = { pick = false }, containerColor = C.panel,
        title = { Text("Plex server", color = C.text) },
        text = {
            Column { st.servers.forEach { s ->
                SMenuItem({ Text(s.name + (if (s.owned) " (yours)" else "") + if (s.id == st.server?.id) "  ✓" else "") }, { pick = false; Plex.chooseServer(s.id) })
            } }
        },
        confirmButton = { STextButton({ pick = false }) { Text("Close") } })
    if (outAsk) AlertDialog(onDismissRequest = { outAsk = false }, containerColor = C.panel,
        title = { Text("Sign out of Plex?", color = C.text) },
        text = { Text("Plex songs in the queue and in playlists stay, and play again after you sign in.", color = C.text, fontSize = 14.sp) },
        confirmButton = { STextButton({ outAsk = false; Plex.signOut() }) { Text("Sign out", color = C.bad, fontWeight = FontWeight.Bold) } },
        dismissButton = { STextButton({ outAsk = false }) { Text("Cancel") } })
}

/** Signing in: a code typed at plex.tv/link (no password in the app). */
@Composable
private fun PlexSignIn() {
    val ctx = LocalContext.current
    val st by Plex.state.collectAsState()
    var pin by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var web by remember { mutableStateOf<String?>(null) }      // Plex's sign-in page shown inside prj007
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // The code is checked every 2 s while this page shows, for at most 10 min (a Plex code's life).
    LaunchedEffect(pin) {
        val p = pin ?: return@LaunchedEffect
        val until = System.currentTimeMillis() + 10 * 60_000L
        while (System.currentTimeMillis() < until) {
            delay(2_000)
            if (Plex.checkPin(p.first)) { pin = null; web = null; return@LaunchedEffect }
        }
        app.prj007.data.ServerLog.log("plex", "sign-in", "https", "", false, "Sign-in code not entered within 10 min (code given up)")
        pin = null; web = null
    }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Plex")
        Text("Sign in with your Plex account to play your Plex server's music here, in the songs player with every sound setting. " +
            "No password is typed in prj007: you get a code to enter at plex.tv/link.", color = C.text, fontSize = 14.sp)
        val p = pin
        val w = web
        if (p != null && w != null) {
            // 2026-12-10 10:26: the Plex app took plex.tv links even when a browser was asked for — Plex's own sign-in
            // page shown here instead. Sign in with your Plex account and allow prj007; this closes by itself.
            Text("Sign in with your Plex account and allow prj007. (An account that signs in with Google or Apple may not work " +
                "inside an app — then use \"Code\".)", color = C.muted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Code instead") { web = null; pin = null; scope.launch { busy = true; pin = Plex.newPin(); busy = false } }
                Pill("Cancel") { web = null; pin = null }
            }
            PlexWeb(w, Modifier.fillMaxWidth().weight(1f))
        } else if (p == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(if (busy) "Asking plex.tv…" else "Sign in here", filled = true) {
                    if (!busy) scope.launch {
                        busy = true; val np = Plex.newPin(strong = true); busy = false
                        if (np == null) ShortNote.hint("plex.tv not reached") else { pin = np; web = Plex.authUrl(np.second) }
                    }
                }
                Pill("Code (plex.tv/link)") {
                    if (!busy) scope.launch { busy = true; pin = Plex.newPin(); busy = false; if (pin == null) ShortNote.hint("plex.tv not reached") }
                }
            }
            Text("Sign in here: Plex's own sign-in page opens inside prj007 (your password goes to Plex only, never kept by prj007). " +
                "Code: a short code to enter at plex.tv/link in a browser or on a computer.", color = C.muted, fontSize = 12.sp)
        } else {
            Text("Enter this code at plex.tv/link:", color = C.muted, fontSize = 14.sp)
            Text(p.second, color = accent(), fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Open plex.tv/link") {
                    // 2026-12-10 10:04: a plain link opened the Plex app (it claims plex.tv links), not the page. Now the
                    // phone's web browser is asked for explicitly; only without one the plain link.
                    val link = Uri.parse("https://plex.tv/link")
                    val inBrowser = Intent(Intent.ACTION_VIEW, link).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .apply { selector = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER) }
                    try { ctx.startActivity(inBrowser) } catch (_: Exception) {
                        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
                    }
                }
                Pill("Cancel") { pin = null }
            }
            Text("Waiting for the code to be entered… It can also be typed at plex.tv/link on any computer or in any browser; " +
                "sign in there with your Plex account if the page asks.", color = C.muted, fontSize = 12.sp)
        }
        if (st.note.isNotEmpty()) Text(st.note, color = C.bad, fontSize = 13.sp)
    }
}

/**
 * Plex's sign-in page inside prj007 (2026-12-10 10:26). Stays inside the app (a Plex app on the phone can't take it), no
 * other app is opened from it; what it kept (Plex's cookies, page data) is wiped when it closes.
 */
@Composable
private fun PlexWeb(url: String, modifier: Modifier) {
    androidx.compose.runtime.DisposableEffect(url) {
        onDispose {
            try {
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.WebStorage.getInstance().deleteAllData()
            } catch (_: Throwable) {}
        }
    }
    androidx.compose.ui.viewinterop.AndroidView(factory = { c ->
        android.webkit.WebView(c).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                    val s = request?.url?.scheme ?: return true
                    return s != "https" && s != "http"          // web pages stay here; no other app is opened
                }
            }
            loadUrl(url)
        }
    }, modifier = modifier)
}
