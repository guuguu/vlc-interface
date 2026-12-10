package app.prj007.sources.plex

import android.content.Context
import android.os.Build
import app.prj007.App
import app.prj007.data.ServerLog
import app.prj007.player.PlayItem
import app.prj007.player.nasBack
import app.prj007.player.restoreNas
import app.prj007.sources.Net
import app.prj007.util.Crypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Plex (2026-12-10, request 243): sign-in with a code at plex.tv/link, the server found through the account, and its
 * music library read for the Library → Plex tab. Songs play in the songs player like any other song: a Plex song is a
 * [PlayItem] with the address plex://<server>/library/parts/<id>/<time>/file.<ext>?rk=<song key>, turned into the
 * server's real address (home address at home, the VPN address away) only when it is opened — see [streamUrl].
 *
 * Nothing runs by itself: the server is looked for when the Plex tab opens or a Plex song starts; the account and its
 * servers are read only at sign-in and on "Refresh". The sign-in key (token) is sealed with the phone's keystore, like
 * the NAS passwords. Kept in plex.json (this phone only, not exported).
 */
object Plex {
    data class Conn(val uri: String, val address: String, val port: Int, val protocol: String, val local: Boolean, val relay: Boolean)
    data class Server(val id: String, val name: String, val owned: Boolean, val token: String, val conns: List<Conn>)
    data class Section(val key: String, val title: String, val type: String)

    /** One row of a Plex list: an artist, album, song, playlist or genre. */
    data class Node(
        val kind: String, val key: String, val title: String, val sub: String = "", val thumb: String = "",
        val count: Int = 0, val year: Int = 0,
        // songs only
        val partKey: String = "", val file: String = "", val durationMs: Long = 0, val index: Int = 0,
        val artist: String = "", val album: String = "", val container: String = "",
        /** genre / playlist / list address on the server (for its contents). */
        val path: String = "",
        // videos (2026-12-10 11:45)
        /** Where you stopped (ms), 0 = not started. */
        val offset: Long = 0,
        /** Seen to the end at least once (Plex's watched mark). */
        val watched: Boolean = false,
        /** An episode's series / a season's series (its key), for the series queue. */
        val showKey: String = "",
        val seasonNo: Int = 0,
        /** Series / season: how many episodes are watched. */
        val viewed: Int = 0,
        /** The server library it is in (for a rescan). */
        val section: String = "",
    )

    data class Status(
        val signedIn: Boolean = false,
        val user: String = "",
        val servers: List<Server> = emptyList(),
        val serverId: String = "",
        /** The address that answered last ("" = not found yet). */
        val base: String = "",
        val via: String = "",
        val online: Boolean = false,
        val checking: Boolean = false,
        val note: String = "",
        val writeProgress: Boolean = true,
        val customAddress: String = "",
        val lastRescan: String = "",
    ) {
        val server: Server? get() = servers.firstOrNull { it.id == serverId } ?: servers.firstOrNull()
    }

    val state = MutableStateFlow(Status())
    private lateinit var ctx: Context
    private var clientId = ""
    private var token = ""
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectLock = Mutex()
    @Volatile private var lastConnectAt = 0L
    /** A Plex song / video failed: the next look that finds nothing counts as the connection lost. */
    @Volatile private var lostPending = false
    /** "Connection lost" shown and not yet back (shown once per loss, again after the next loss). */
    @Volatile private var lostShown = false

    /**
     * 2026-12-10 11:46 ("for plex usage i want always a pop-up regarding plex server connection lost"): a short pop-up
     * each time the Plex server stops answering (every loss, not once per session), and one when it answers again.
     */
    private fun popup(msg: String, bad: Boolean) {
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            try { if (bad) app.prj007.ui.ShortNote.hint(msg) else app.prj007.ui.ShortNote.show(msg) } catch (_: Throwable) {}
        }
    }
    private const val PRODUCT = "prj007"
    private const val LOG = "plex"

    private val http by lazy { Net.client(15, connectSec = 5) }

    // ---------------- debugging log (2026-12-10 01:00) ----------------
    /** The sign-in key never reaches a log. */
    fun mask(s: String): String = s.replace(Regex("(X-Plex-Token=)[^&\\s]+"), "$1…")
    private val logAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** A debugging line in the "plex" log; the same [key] at most once per [everyMs] (no flood from repeated calls). */
    internal fun dlog(key: String, ok: Boolean, msg: String, detail: String = "", everyMs: Long = 60_000) {
        val now = System.currentTimeMillis()
        val last = logAt[key] ?: 0L
        if (now - last < everyMs) return
        logAt[key] = now
        ServerLog.log(LOG, key.substringBefore(':'), "http", state.value.user, ok, mask(msg), mask(detail))
    }
    private val quick by lazy { Net.client(4, connectSec = 3) }

    private fun file() = File(ctx.filesDir, "plex.json")

    fun init(c: Context) {
        ctx = c.applicationContext
        try {
            val f = file()
            val o = if (f.exists()) JSONObject(f.readText()) else JSONObject()
            clientId = o.optString("clientId").ifEmpty { UUID.randomUUID().toString() }
            token = o.optString("token").let { if (it.isEmpty()) "" else try { Crypto.open(it) } catch (_: Exception) { "" } }
            val servers = o.optJSONArray("servers")?.let { a -> (0 until a.length()).map { serverFrom(a.getJSONObject(it), stored = true) } } ?: emptyList()
            state.value = Status(signedIn = token.isNotEmpty(), user = o.optString("user"), servers = servers,
                serverId = o.optString("serverId"), base = o.optString("base"), via = o.optString("via"),
                writeProgress = o.optBoolean("writeProgress", true), customAddress = o.optString("customAddress"),
                lastRescan = o.optString("lastRescan"))
            if (!o.has("clientId")) save()
        } catch (_: Exception) { clientId = UUID.randomUUID().toString() }
    }

    @Synchronized private fun save() {
        val s = state.value
        val o = JSONObject().put("clientId", clientId).put("token", if (token.isEmpty()) "" else Crypto.seal(token))
            .put("user", s.user).put("serverId", s.serverId).put("base", s.base).put("via", s.via)
            .put("writeProgress", s.writeProgress).put("customAddress", s.customAddress).put("lastRescan", s.lastRescan)
            .put("servers", JSONArray(s.servers.map { sv ->
                JSONObject().put("id", sv.id).put("name", sv.name).put("owned", sv.owned)
                    .put("token", if (sv.token.isEmpty() || sv.token == token) "" else Crypto.seal(sv.token))
                    .put("conns", JSONArray(sv.conns.map { c ->
                        JSONObject().put("uri", c.uri).put("address", c.address).put("port", c.port).put("protocol", c.protocol)
                            .put("local", c.local).put("relay", c.relay)
                    }))
            }))
        try { file().writeText(o.toString()) } catch (_: Exception) {}
    }

    private fun serverFrom(o: JSONObject, stored: Boolean): Server {
        val conns = o.optJSONArray("connections") ?: o.optJSONArray("conns") ?: JSONArray()
        val t = o.optString(if (stored) "token" else "accessToken")
        return Server(
            id = o.optString(if (stored) "id" else "clientIdentifier"), name = o.optString("name"), owned = o.optBoolean("owned"),
            token = if (stored) (if (t.isEmpty()) "" else try { Crypto.open(t) } catch (_: Exception) { "" }) else t,
            conns = (0 until conns.length()).map { conns.getJSONObject(it) }.map { c ->
                Conn(c.optString("uri"), c.optString("address"), c.optInt("port", 32400), c.optString("protocol", "http"),
                    c.optBoolean("local"), c.optBoolean("relay"))
            })
    }

    // 2026-12-10 (0.8.0 error log, 09:35:35–09:36:54): sign-in failed every time — the web library refuses any character
    // outside plain ASCII in a request header, and the device name had "·". Every header value is now plain ASCII.
    private fun ascii(v: String) = v.map { if (it.code in 0x20..0x7e) it else '-' }.joinToString("").trim().ifEmpty { "Android" }
    private fun Request.Builder.plex(tok: String = token): Request.Builder = header("Accept", "application/json")
        .header("X-Plex-Product", PRODUCT).header("X-Plex-Version", ascii(App.VERSION)).header("X-Plex-Client-Identifier", clientId)
        .header("X-Plex-Platform", "Android").header("X-Plex-Device", ascii(Build.MODEL)).header("X-Plex-Device-Name", ascii("prj007 - " + Build.MODEL))
        .apply { if (tok.isNotEmpty()) header("X-Plex-Token", tok) }

    private fun serverToken(): String = state.value.server?.token?.ifEmpty { token } ?: token

    // ---------------- sign-in ----------------

    /** A new sign-in code: (pin id, the 4-character code to type at plex.tv/link). */
    suspend fun newPin(strong: Boolean = false): Pair<Long, String>? = withContext(Dispatchers.IO) {
        try {
            http.newCall(Request.Builder().url("https://plex.tv/api/v2/pins").plex("")
                .post(FormBody.Builder().add("strong", strong.toString()).build()).build()).execute().use { r ->
                if (!r.isSuccessful) { ServerLog.log(LOG, "sign-in", "https", "", false, "Code not given by plex.tv (HTTP ${r.code})"); return@withContext null }
                val o = JSONObject(r.body?.string() ?: return@withContext null)
                o.optLong("id") to o.optString("code")
            }
        } catch (e: Exception) { ServerLog.log(LOG, "sign-in", "https", "", false, "plex.tv not reached: ${e.message}"); null }
    }

    /**
     * Plex's own sign-in page for a [strong] code (2026-12-10 10:26): opened inside prj007, so the Plex app installed on
     * the phone can't take it over; you sign in and allow prj007, nothing to type.
     */
    fun authUrl(code: String): String = "https://app.plex.tv/auth#?clientID=" + android.net.Uri.encode(clientId) +
        "&code=" + android.net.Uri.encode(code) + "&context%5Bdevice%5D%5Bproduct%5D=" + PRODUCT

    /** True once the code was entered at plex.tv/link (the token is then kept). */
    suspend fun checkPin(id: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val t = http.newCall(Request.Builder().url("https://plex.tv/api/v2/pins/$id").plex("").build()).execute().use { r ->
                if (!r.isSuccessful) return@withContext false
                JSONObject(r.body?.string() ?: return@withContext false).optString("authToken")
            }
            if (t.isNullOrEmpty() || t == "null") return@withContext false
            token = t
            val user = try {
                http.newCall(Request.Builder().url("https://plex.tv/api/v2/user").plex().build()).execute().use { r ->
                    JSONObject(r.body?.string() ?: "{}").let { it.optString("username").ifEmpty { it.optString("title") } }
                }
            } catch (_: Exception) { "" }
            state.value = state.value.copy(signedIn = true, user = user, note = "")
            save()
            ServerLog.log(LOG, "sign-in", "https", user, true, "Signed in to Plex")
            refreshServers()
            true
        } catch (_: Exception) { false }
    }

    fun signOut() {
        token = ""
        state.value = Status(writeProgress = state.value.writeProgress)
        save()
        ServerLog.log(LOG, "sign-in", "", "", true, "Signed out of Plex")
    }

    /** The account's Plex servers (plex.tv), then the chosen one looked for. */
    suspend fun refreshServers(): Boolean = withContext(Dispatchers.IO) {
        if (token.isEmpty()) return@withContext false
        try {
            val list = http.newCall(Request.Builder().url("https://clients.plex.tv/api/v2/resources?includeHttps=1&includeRelay=0").plex().build())
                .execute().use { r ->
                    if (!r.isSuccessful) {
                        state.value = state.value.copy(note = if (r.code == 401) "Plex refused the sign-in: sign in again" else "plex.tv answered ${r.code}")
                        return@withContext false
                    }
                    val a = JSONArray(r.body?.string() ?: "[]")
                    (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("provides").split(',').contains("server") }
                        .map { serverFrom(it, stored = false) }
                }
            val cur = state.value
            val chosen = list.firstOrNull { it.id == cur.serverId } ?: list.firstOrNull { it.owned } ?: list.firstOrNull()
            state.value = cur.copy(servers = list, serverId = chosen?.id ?: "", note = if (list.isEmpty()) "No Plex server on this account" else "")
            save()
            ServerLog.log(LOG, "servers", "https", cur.user, true, "Plex servers: " + list.joinToString { it.name + (if (it.owned) " (yours)" else "") })
            connect(force = true)
            true
        } catch (e: Exception) {
            state.value = state.value.copy(note = "plex.tv not reached: ${e.message ?: "no connection"}")
            false
        }
    }

    fun chooseServer(id: String) {
        state.value = state.value.copy(serverId = id, base = "", online = false)
        save()
        scope.launch { connect(force = true) }
    }

    // ---------------- export / import (2026-12-10 20:16) ----------------

    /**
     * For the setup file: server chosen, its addresses, the address typed by hand, "Write progress to Plex", the account
     * name — and the sign-in key only through [seal] (sealed with the export's passphrase when the saved passwords go
     * too, else empty: then you sign in again after the import, everything else is kept).
     */
    fun exportJson(seal: (String) -> String): JSONObject {
        val s = state.value
        return JSONObject().put("user", s.user).put("serverId", s.serverId).put("customAddress", s.customAddress)
            .put("writeProgress", s.writeProgress).put("base", s.base).put("via", s.via)
            .put("token", if (token.isEmpty()) "" else seal(token))
            .put("servers", JSONArray(s.servers.map { sv ->
                JSONObject().put("id", sv.id).put("name", sv.name).put("owned", sv.owned)
                    .put("token", if (sv.token.isEmpty() || sv.token == token) "" else seal(sv.token))
                    .put("conns", JSONArray(sv.conns.map { c ->
                        JSONObject().put("uri", c.uri).put("address", c.address).put("port", c.port).put("protocol", c.protocol)
                            .put("local", c.local).put("relay", c.relay)
                    }))
            }))
    }

    /** From a setup file ([open] opens what [exportJson] sealed). Merge: only when this phone isn't signed in to Plex. */
    fun importJson(o: JSONObject, open: (String) -> String, replace: Boolean) {
        if (!replace && token.isNotEmpty()) return
        val t = o.optString("token").let { if (it.isEmpty()) "" else open(it) }
        val servers = o.optJSONArray("servers")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { j ->
            val conns = j.optJSONArray("conns") ?: JSONArray()
            Server(j.optString("id"), j.optString("name"), j.optBoolean("owned"),
                j.optString("token").let { if (it.isEmpty()) "" else open(it) },
                (0 until conns.length()).map { conns.getJSONObject(it) }.map { c ->
                    Conn(c.optString("uri"), c.optString("address"), c.optInt("port", 32400), c.optString("protocol", "http"), c.optBoolean("local"), c.optBoolean("relay"))
                })
        } } ?: emptyList()
        if (t.isNotEmpty()) token = t
        state.value = state.value.copy(signedIn = token.isNotEmpty(), user = o.optString("user"), servers = servers,
            serverId = o.optString("serverId"), customAddress = o.optString("customAddress"), writeProgress = o.optBoolean("writeProgress", true),
            base = o.optString("base"), via = o.optString("via"), online = false,
            note = if (token.isEmpty()) "Imported without the sign-in: sign in to Plex again" else "")
        save()
        ServerLog.log(LOG, "import", "", state.value.user, true, "Plex set-up imported (" + (if (token.isNotEmpty()) "signed in" else "sign in again") +
            ", ${servers.size} server(s))")
    }

    fun setWriteProgress(on: Boolean) { state.value = state.value.copy(writeProgress = on); save() }
    fun setCustomAddress(a: String) {
        val v = a.trim().let { if (it.isEmpty() || it.contains("://")) it else "http://$it" }.trimEnd('/')
        state.value = state.value.copy(customAddress = v.let { if (it.isNotEmpty() && !Regex(":\\d+$").containsMatchIn(it.substringAfter("://"))) "$it:32400" else it })
        save(); scope.launch { connect(force = true) }
    }

    // ---------------- finding the server ----------------

    /**
     * The addresses to try, best first: one typed by hand, the server's home addresses, the same addresses through the
     * VPN (a NAS saved in the app with the same home address and a VPN address), its other addresses (not relays).
     */
    private fun candidates(sv: Server): List<Pair<String, String>> {
        val out = LinkedHashMap<String, String>()
        state.value.customAddress.takeIf { it.isNotEmpty() }?.let { out[it] = "your address" }
        val sources = try { App.instance.store.current.sources } catch (_: Throwable) { emptyList() }
        sv.conns.filter { !it.relay && it.local }.forEach { c ->
            out.putIfAbsent("http://${c.address}:${c.port}", "home")
            sources.filter { it.host.equals(c.address, true) }.forEach { s ->
                (listOf(s.vpnHost) + s.altHosts).filter { it.isNotBlank() && !it.equals(c.address, true) }
                    .forEach { h -> out.putIfAbsent("http://$h:${c.port}", "VPN") }
            }
        }
        sv.conns.filter { !it.relay && !it.local }.forEach { c -> if (c.uri.isNotEmpty()) out.putIfAbsent(c.uri.trimEnd('/'), "internet") }
        return out.entries.map { it.key to it.value }
    }

    private fun answers(base: String, tok: String): Boolean = try {
        quick.newCall(Request.Builder().url("$base/identity").plex(tok).build()).execute().use { it.isSuccessful }
    } catch (_: Exception) { false }

    /** Looks for the chosen server (all its addresses at once, the first that answers wins). */
    suspend fun connect(force: Boolean = false): Boolean = connectLock.withLock {
        val now = System.currentTimeMillis()
        val cur = state.value
        if (!force && cur.online && now - lastConnectAt < 60_000) return@withLock true
        val sv = cur.server ?: return@withLock false
        state.value = cur.copy(checking = true)
        val tok = sv.token.ifEmpty { token }
        val list = candidates(sv)
        val found = withContext(Dispatchers.IO) {
            // The last address that worked first, alone (most of the time it still does).
            if (cur.base.isNotEmpty() && answers(cur.base, tok)) return@withContext cur.base to cur.via
            val tries = list.map { (u, via) -> async {
                val t0 = System.currentTimeMillis()
                val ok = answers(u, tok)
                Triple(u, via, if (ok) System.currentTimeMillis() - t0 else -1L)
            } }
            val res = tries.awaitAll()
            ServerLog.log(LOG, "connect", "http", cur.user, res.any { it.third >= 0 }, "Addresses tried for ${sv.name}",
                res.joinToString("\n") { (u, via, ms) -> "$u ($via): " + if (ms >= 0) "answered in $ms ms" else "no answer" })
            res.firstOrNull { it.third >= 0 }?.let { it.first to it.second }
        }
        lastConnectAt = System.currentTimeMillis()
        val wasOff = !cur.online && cur.base.isNotEmpty()
        state.value = state.value.copy(checking = false, online = found != null, base = found?.first ?: cur.base,
            via = found?.second ?: cur.via, note = if (found == null) "${sv.name} not answering (tried ${list.size} addresses)" else "")
        save()
        ServerLog.log(LOG, "connect", "http", cur.user, found != null,
            if (found != null) "${sv.name} at ${found.first} (${found.second})" else "${sv.name} not answering: " + list.joinToString { it.first })
        if (found != null && wasOff) try { App.instance.player.let { p -> p.restoreNas(); p.nasBack() } } catch (_: Throwable) {}
        if (found == null && (cur.online || lostPending) && !lostShown) {
            lostShown = true
            popup("Plex server connection lost (${sv.name}) — Plex songs and videos wait until it answers again", bad = true)
            ServerLog.log(LOG, "lost", "http", cur.user, false, "Connection to ${sv.name} lost (pop-up shown)")
        }
        if (found != null && lostShown) {
            lostShown = false
            popup("Plex server answers again (${sv.name}, ${found.second})", bad = false)
            ServerLog.log(LOG, "back", "http", cur.user, true, "Connection to ${sv.name} back at ${found.first}")
        }
        lostPending = false
        found != null
    }

    /** In the background (a Plex song starting, the tab opening). */
    fun connectSoon() { scope.launch { connect() } }

    /** A Plex song couldn't be read: the server is looked for again (another address may answer now). */
    fun failed() { lostPending = true; state.value = state.value.copy(online = false); scope.launch { connect(force = true) } }

    /** The server of a plex:// address is known not to answer now (its songs leave the queue like a NAS that's off). */
    fun offline(uri: String): Boolean {
        val s = state.value
        val id = uri.removePrefix("plex://").substringBefore('/')
        return s.serverId == id && !s.online && !s.checking && lastConnectAt > 0
    }

    // ---------------- reading the server ----------------

    private suspend fun get(path: String): JSONObject? = withContext(Dispatchers.IO) {
        val s = state.value
        if (s.base.isEmpty() || !s.online) connect()
        val base = state.value.base.ifEmpty { return@withContext null }
        try {
            http.newCall(Request.Builder().url(base + path).plex(serverToken()).build()).execute().use { r ->
                if (!r.isSuccessful) {
                    ServerLog.log(LOG, "read", "http", s.user, false, "HTTP ${r.code}${if (r.code == 401) " (sign-in key refused by the server)" else ""}: $path")
                    return@withContext null
                }
                JSONObject(r.body?.string() ?: return@withContext null).optJSONObject("MediaContainer")
            }
        } catch (e: Exception) {
            ServerLog.log(LOG, "read", "http", s.user, false, "${e.message}: $path")
            failed(); null
        }
    }

    private fun arr(mc: JSONObject?, name: String): List<JSONObject> =
        mc?.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()

    /** The server's libraries (music: type "artist"). */
    suspend fun sections(): List<Section> = arr(get("/library/sections"), "Directory").map {
        Section(it.optString("key"), it.optString("title"), it.optString("type"))
    }

    private fun node(o: JSONObject): Node {
        val type = o.optString("type")
        val media = o.optJSONArray("Media")?.optJSONObject(0)
        val part = media?.optJSONArray("Part")?.optJSONObject(0)
        return when (type) {
            "artist" -> Node("artist", o.optString("ratingKey"), o.optString("title"), thumb = o.optString("thumb"),
                count = o.optInt("childCount"))
            "album" -> Node("album", o.optString("ratingKey"), o.optString("title"),
                sub = listOf(o.optString("parentTitle"), o.optInt("year").takeIf { it > 0 }?.toString() ?: "",
                    o.optInt("leafCount").takeIf { it > 0 }?.let { "$it songs" } ?: "").filter { it.isNotEmpty() }.joinToString(" · "),
                thumb = o.optString("thumb"), count = o.optInt("leafCount"), year = o.optInt("year"), artist = o.optString("parentTitle"))
            "track" -> Node("track", o.optString("ratingKey"), o.optString("title"),
                sub = listOf(o.optString("originalTitle").ifEmpty { o.optString("grandparentTitle") }, o.optString("parentTitle")).filter { it.isNotEmpty() }.joinToString(" · "),
                thumb = o.optString("parentThumb").ifEmpty { o.optString("thumb") }, partKey = part?.optString("key") ?: "",
                file = part?.optString("file") ?: "", durationMs = o.optLong("duration"), index = o.optInt("index"),
                artist = o.optString("originalTitle").ifEmpty { o.optString("grandparentTitle") }, album = o.optString("parentTitle"),
                container = part?.optString("container") ?: media?.optString("container") ?: "")
            "playlist" -> Node("playlist", o.optString("ratingKey"), o.optString("title"),
                sub = o.optInt("leafCount").takeIf { it > 0 }?.let { "$it songs" } ?: "", thumb = o.optString("composite"),
                count = o.optInt("leafCount"), path = "/playlists/${o.optString("ratingKey")}/items")
            "movie" -> Node("movie", o.optString("ratingKey"), o.optString("title"),
                sub = listOf(o.optInt("year").takeIf { it > 0 }?.toString() ?: "", left(o)).filter { it.isNotEmpty() }.joinToString(" · "),
                thumb = o.optString("thumb"), year = o.optInt("year"), partKey = part?.optString("key") ?: "", file = part?.optString("file") ?: "",
                durationMs = o.optLong("duration"), container = part?.optString("container") ?: media?.optString("container") ?: "",
                offset = o.optLong("viewOffset"), watched = o.optInt("viewCount") > 0)
            "show" -> Node("show", o.optString("ratingKey"), o.optString("title"),
                sub = listOf(o.optInt("year").takeIf { it > 0 }?.toString() ?: "", o.optInt("childCount").takeIf { it > 0 }?.let { "$it seasons" } ?: "",
                    o.optInt("leafCount").takeIf { it > 0 }?.let { "${o.optInt("viewedLeafCount")} of $it watched" } ?: "").filter { it.isNotEmpty() }.joinToString(" · "),
                thumb = o.optString("thumb"), count = o.optInt("leafCount"), viewed = o.optInt("viewedLeafCount"), year = o.optInt("year"),
                showKey = o.optString("ratingKey"))
            "season" -> Node("season", o.optString("ratingKey"), o.optString("title"),
                sub = o.optInt("leafCount").takeIf { it > 0 }?.let { "${o.optInt("viewedLeafCount")} of $it watched" } ?: "",
                thumb = o.optString("thumb"), count = o.optInt("leafCount"), viewed = o.optInt("viewedLeafCount"), index = o.optInt("index"),
                seasonNo = o.optInt("index"), showKey = o.optString("parentRatingKey"), artist = o.optString("parentTitle"))
            "episode" -> Node("episode", o.optString("ratingKey"), o.optString("title"),
                sub = listOf(o.optString("grandparentTitle"), "S${o.optInt("parentIndex")} · E${o.optInt("index")}", left(o)).filter { it.isNotEmpty() }.joinToString(" · "),
                thumb = o.optString("thumb").ifEmpty { o.optString("parentThumb") }, partKey = part?.optString("key") ?: "",
                file = part?.optString("file") ?: "", durationMs = o.optLong("duration"), index = o.optInt("index"),
                artist = o.optString("grandparentTitle"), album = o.optString("parentTitle"),
                container = part?.optString("container") ?: media?.optString("container") ?: "",
                offset = o.optLong("viewOffset"), watched = o.optInt("viewCount") > 0,
                showKey = o.optString("grandparentRatingKey"), seasonNo = o.optInt("parentIndex"))
            else -> Node(type, o.optString("ratingKey"), o.optString("title"), thumb = o.optString("thumb"))
        }
    }

    /** "35 min left" for a film / episode started and not finished. */
    private fun left(o: JSONObject): String {
        val off = o.optLong("viewOffset"); val d = o.optLong("duration")
        return if (off > 0 && d > off) "${((d - off) / 60_000).coerceAtLeast(1)} min left" else if (o.optInt("viewCount") > 0) "watched" else ""
    }

    private suspend fun list(path: String): List<Node> {
        val t0 = System.currentTimeMillis()
        val mc = get(path)
        val secOf = mc?.optString("librarySectionID") ?: ""
        val l = arr(mc, "Metadata").map { o -> node(o).copy(section = o.optString("librarySectionID").ifEmpty { secOf }) }
        val noPart = l.count { it.kind == "track" && it.partKey.isEmpty() }
        dlog("list:$path", mc != null && noPart == 0, (if (mc == null) "List not read: " else "List read: ${l.size} rows in ${System.currentTimeMillis() - t0} ms: ") + path +
            (if (noPart > 0) " — $noPart songs without a file part (can't play)" else ""), everyMs = 0)
        return l
    }

    suspend fun artists(section: String) = list("/library/sections/$section/all?type=8&sort=titleSort")
    suspend fun albums(section: String) = list("/library/sections/$section/all?type=9&sort=artist.titleSort,year")
    suspend fun recent(section: String) = list("/library/sections/$section/all?type=9&sort=addedAt:desc&X-Plex-Container-Start=0&X-Plex-Container-Size=60")
    suspend fun children(key: String) = list("/library/metadata/$key/children")
    suspend fun playlists() = list("/playlists?playlistType=audio")
    suspend fun items(path: String) = list(path)
    suspend fun genres(section: String): List<Node> = arr(get("/library/sections/$section/genre"), "Directory").map {
        Node("genre", it.optString("key"), it.optString("title"),
            path = "/library/sections/$section/all?type=9&genre=${it.optString("key")}")
    }

    /** Every song under an artist, an album, a playlist or a genre, in order. */
    suspend fun songsOf(n: Node): List<Node> = when (n.kind) {
        "track" -> listOf(n)
        "album" -> children(n.key).filter { it.kind == "track" }
        "artist" -> children(n.key).filter { it.kind == "album" }.flatMap { children(it.key).filter { t -> t.kind == "track" } }
        "playlist" -> items(n.path).filter { it.kind == "track" }
        "genre" -> items(n.path).filter { it.kind == "album" }.flatMap { children(it.key).filter { t -> t.kind == "track" } }
        // videos (2026-12-10 11:45)
        "movie", "episode" -> listOf(n)
        "season" -> children(n.key).filter { it.kind == "episode" }
        "show" -> episodesOfShow(n.key)
        else -> emptyList()
    }

    // ---------------- videos (2026-12-10 11:45) ----------------

    /** Films in every film library, TV shows in every TV library. */
    suspend fun films(secs: List<String>) = secs.flatMap { list("/library/sections/$it/all?type=1&sort=titleSort") }
    suspend fun shows(secs: List<String>) = secs.flatMap { list("/library/sections/$it/all?type=2&sort=titleSort") }
    /** Started and not finished (Plex's "On deck": films and the next episode of series in progress). */
    suspend fun continueWatching(): List<Node> {
        val deck = list("/library/onDeck").filter { it.kind == "movie" || it.kind == "episode" }
        if (deck.isNotEmpty()) return deck
        // Newer servers: the home "Continue watching" hub instead.
        val hub = arr(get("/hubs/home/continueWatching"), "Hub").firstOrNull()
        return hub?.optJSONArray("Metadata")?.let { a -> (0 until a.length()).map { node(a.getJSONObject(it)) } }
            ?.filter { it.kind == "movie" || it.kind == "episode" } ?: emptyList()
    }
    /** Films and episodes added lately, newest first. */
    suspend fun recentVideos(films: List<String>, shows: List<String>): List<Node> =
        (films.flatMap { list("/library/sections/$it/all?type=1&sort=addedAt:desc&X-Plex-Container-Start=0&X-Plex-Container-Size=40") } +
            shows.flatMap { list("/library/sections/$it/all?type=4&sort=addedAt:desc&X-Plex-Container-Start=0&X-Plex-Container-Size=40") })
    /** Every episode of a series, season by season. */
    suspend fun episodesOfShow(showKey: String): List<Node> =
        children(showKey).filter { it.kind == "season" }.sortedBy { it.seasonNo }.flatMap { s -> children(s.key).filter { it.kind == "episode" } }

    /** A separate subtitle file Plex has for a video (2026-12-10 11:52). */
    data class SubStream(val key: String, val lang: String, val ext: String, val title: String, val forced: Boolean)

    /** The separate subtitle files of a film / episode (text formats the player reads: SRT, ASS / SSA, VTT). */
    suspend fun externalSubtitles(rk: String): List<SubStream> {
        if (rk.isEmpty()) return emptyList()
        val meta = arr(get("/library/metadata/$rk"), "Metadata").firstOrNull() ?: return emptyList()
        val out = ArrayList<SubStream>()
        val media = meta.optJSONArray("Media") ?: return emptyList()
        for (i in 0 until media.length()) {
            val parts = media.getJSONObject(i).optJSONArray("Part") ?: continue
            for (j in 0 until parts.length()) {
                val streams = parts.getJSONObject(j).optJSONArray("Stream") ?: continue
                for (k in 0 until streams.length()) {
                    val s = streams.getJSONObject(k)
                    if (s.optInt("streamType") != 3 || s.optString("key").isEmpty()) continue
                    val ext = when (s.optString("codec").lowercase()) { "srt", "subrip" -> "srt"; "ass" -> "ass"; "ssa" -> "ssa"; "vtt", "webvtt" -> "vtt"; else -> "" }
                    if (ext.isEmpty()) continue
                    out += SubStream(s.optString("key"), s.optString("languageCode").ifEmpty { s.optString("language") }, ext,
                        s.optString("displayTitle"), s.optBoolean("forced"))
                }
            }
        }
        return out
    }

    /** A file of the server by its key (a subtitle), or null. */
    suspend fun download(key: String): ByteArray? = withContext(Dispatchers.IO) {
        val base = state.value.base.ifEmpty { return@withContext null }
        try {
            http.newCall(Request.Builder().url(base + key).plex(serverToken()).header("Accept", "*/*").build()).execute().use { r ->
                if (!r.isSuccessful) { dlog("dl:${r.code}", false, "Plex file not given (HTTP ${r.code}): $key", everyMs = 60_000); null } else r.body?.bytes()
            }
        } catch (e: Exception) { dlog("dl:err", false, "Plex file not read: ${e.message}", everyMs = 60_000); null }
    }

    /** Marks a film / episode / season / series as watched or not on Plex (asked by hand). */
    suspend fun setWatched(n: Node, watched: Boolean): Boolean = withContext(Dispatchers.IO) {
        val base = state.value.base.ifEmpty { return@withContext false }
        try {
            http.newCall(Request.Builder().url("$base/:/${if (watched) "scrobble" else "unscrobble"}?key=${n.key}&identifier=com.plexapp.plugins.library")
                .plex(serverToken()).build()).execute().use { r ->
                ServerLog.log(LOG, "watched", "http", state.value.user, r.isSuccessful,
                    (if (r.isSuccessful) "" else "Refused (HTTP ${r.code}): ") + "${n.title} marked ${if (watched) "watched" else "not watched"}")
                r.isSuccessful
            }
        } catch (e: Exception) { dlog("watched:err", false, "Watched mark not sent: ${e.message}", everyMs = 0); false }
    }

    // ---------------- songs for the player ----------------

    /** A Plex song as an item of the songs player. */
    fun toItem(n: Node): PlayItem? {
        val sv = state.value.server ?: return null
        if (n.partKey.isEmpty()) return null
        val name = n.file.substringAfterLast('/').substringAfterLast('\\').ifEmpty {
            (if (n.kind == "movie" || n.kind == "episode") "video." + n.container.ifEmpty { "mkv" } else "song." + n.container.ifEmpty { "mp3" }) }
        val title = when (n.kind) {
            "episode" -> "${n.artist} – S%02dE%02d – ${n.title}".format(n.seasonNo, n.index)
            "movie" -> n.title + if (n.year > 0) " (${n.year})" else ""
            else -> n.title
        }
        return PlayItem(uri = "plex://${sv.id}${n.partKey}?rk=${n.key}", title = title, sourceId = "plex:${sv.id}",
            artist = n.artist, album = n.album, trackNo = n.index, durationMs = n.durationMs,
            artwork = if (n.thumb.isNotEmpty()) "plex://${sv.id}/thumb?p=" + android.net.Uri.encode(n.thumb) else "",
            fileName = name, folderKey = when (n.kind) {
                // Videos (2026-12-10 11:53): a season's episodes share one folder (e.g. subtitle timing for the "whole
                // folder"), a film is its own; album names could repeat across series ("Season 1").
                "episode" -> "plex://${sv.id}/show/${n.showKey}/season/${n.seasonNo}"
                "movie" -> "plex://${sv.id}/movie/${n.key}"
                else -> "plex://${sv.id}/album/" + n.album
            })
    }

    fun isPlex(uri: String) = uri.startsWith("plex://")
    fun ratingKey(uri: String) = uri.substringAfter("?rk=", "").substringBefore('&')

    /**
     * The address engine007 (or libVLC) reads a plex:// song from: the server's address that answered last, with the
     * sign-in key. No network here (called when a song starts); a server never found yet → null.
     */
    fun streamUrl(uri: String): String? {
        val s = state.value
        val base = s.base.ifEmpty {
            dlog("play:nobase", false, "Plex song asked before the server was ever found (rk ${ratingKey(uri)}): looking for it now", everyMs = 30_000)
            connectSoon(); return null
        }
        if (!s.online) { connectSoon(); dlog("play:offline", false, "Plex song opened at the last address while the server isn't confirmed on line: $base", everyMs = 30_000) }
        if (uri.removePrefix("plex://").substringBefore('/') != s.server?.id)
            dlog("play:server", false, "Plex song from another server than the chosen one (${uri.removePrefix("plex://").substringBefore('/')}): tried at $base", everyMs = 30_000)
        val part = uri.removePrefix("plex://").substringAfter('/').substringBefore('?')
        dlog("play:open", true, "Plex address given (play or tags): $base/$part (${s.via}, rk ${ratingKey(uri)})", everyMs = 0)
        return "$base/$part?X-Plex-Token=${serverToken()}"
    }

    /** A Plex picture (album / artist) kept on the phone, 600 px (the server makes it smaller). */
    fun thumbFile(art: String, w: Int = 600, h: Int = 600): File? {
        if (!art.startsWith("plex://")) return null
        val p = android.net.Uri.decode(art.substringAfter("/thumb?p=", "")).ifEmpty { return null }
        val dir = File(ctx.cacheDir, "plex-thumbs").apply { mkdirs() }
        val f = File(dir, p.hashCode().toUInt().toString(16) + (if (w != 600 || h != 600) "_${w}x$h" else "") + ".jpg")
        if (f.length() > 0) return f
        val s = state.value
        val base = s.base.ifEmpty { return null }
        return try {
            val url = "$base/photo/:/transcode?width=$w&height=$h&minSize=1&upscale=0&url=" + android.net.Uri.encode(p)
            http.newCall(Request.Builder().url(url).plex(serverToken()).header("Accept", "image/jpeg").build()).execute().use { r ->
                if (!r.isSuccessful) { dlog("thumb:${r.code}", false, "Plex picture not given (HTTP ${r.code}): $p", everyMs = 120_000); return null }
                val b = r.body?.bytes() ?: return null
                f.writeBytes(b); f
            }
        } catch (e: Exception) { dlog("thumb:err", false, "Plex picture not read: ${e.javaClass.simpleName} ${e.message ?: ""}", everyMs = 120_000); null }
    }

    // ---------------- progress and rescans ----------------

    /** Where a Plex song is (state: playing / paused / stopped) — only with "Write progress to Plex". */
    fun timeline(item: PlayItem, st: String, timeMs: Long, durMs: Long) {
        if (!state.value.writeProgress || !isPlex(item.uri)) return
        val rk = ratingKey(item.uri).ifEmpty { return }
        scope.launch {
            val base = state.value.base.ifEmpty { return@launch }
            try {
                http.newCall(Request.Builder().url("$base/:/timeline?ratingKey=$rk&key=%2Flibrary%2Fmetadata%2F$rk&state=$st&time=$timeMs&duration=$durMs")
                    .plex(serverToken()).build()).execute().use { r ->
                        if (!r.isSuccessful) dlog("progress:${r.code}", false, "Progress not taken by Plex (HTTP ${r.code}, $st, rk $rk)", everyMs = 120_000)
                        else dlog("progress:$rk:$st", true, "Progress sent to Plex: $st at ${timeMs / 1000} s of ${durMs / 1000} s (rk $rk)", everyMs = 300_000)
                    }
            } catch (e: Exception) { dlog("progress:err", false, "Progress not sent to Plex: ${e.javaClass.simpleName} ${e.message ?: ""}", everyMs = 120_000) }
        }
    }

    /** Marks a Plex song as played (heard to its end or 90 %) — only with "Write progress to Plex". */
    fun played(item: PlayItem) {
        if (!state.value.writeProgress || !isPlex(item.uri)) return
        val rk = ratingKey(item.uri).ifEmpty { return }
        scope.launch {
            val base = state.value.base.ifEmpty { return@launch }
            try {
                http.newCall(Request.Builder().url("$base/:/scrobble?key=$rk&identifier=com.plexapp.plugins.library").plex(serverToken()).build()).execute().use { r ->
                    ServerLog.log(LOG, "played", "http", state.value.user, r.isSuccessful,
                        if (r.isSuccessful) "Marked as played on Plex: ${item.title}" else "Plex refused \"played\" (HTTP ${r.code}): ${item.title}")
                }
            } catch (e: Exception) { dlog("played:err", false, "\"Played\" not sent to Plex: ${e.javaClass.simpleName} ${e.message ?: ""}", everyMs = 120_000) }
        }
    }

    /**
     * Rescan by hand (2026-12-10 00:50, the only kind): a whole library, or only the folder of an album / artist (Plex's
     * partial scan of one path). The server owner's account only — Plex refuses others. Returns the text to show.
     */
    suspend fun rescan(section: String, folder: String = ""): String = withContext(Dispatchers.IO) {
        val s = state.value
        if (s.server?.owned == false) return@withContext "Only the server's owner can ask for a rescan"
        val base = s.base.ifEmpty { return@withContext "Plex server not found" }
        val q = if (folder.isEmpty()) "" else "?path=" + android.net.Uri.encode(folder)
        try {
            http.newCall(Request.Builder().url("$base/library/sections/$section/refresh$q").plex(serverToken()).build()).execute().use { r ->
                val ok = r.isSuccessful
                val what = if (folder.isEmpty()) "whole library" else folder
                ServerLog.log(LOG, "rescan", "http", s.user, ok, (if (ok) "Rescan asked: " else "Rescan refused (HTTP ${r.code}): ") + what)
                if (ok) {
                    state.value = state.value.copy(lastRescan = app.prj007.util.Fmt.at("HH:mm") + " · " + (if (folder.isEmpty()) "library" else folder.substringAfterLast('/')))
                    save()
                    "Plex is rescanning " + (if (folder.isEmpty()) "the library" else "\"${folder.substringAfterLast('/')}\"")
                } else if (r.code == 401 || r.code == 403) "Plex refused the rescan (not the server's owner)" else "Plex refused the rescan (${r.code})"
            }
        } catch (e: Exception) { "Plex server not reached: ${e.message ?: ""}" }
    }

    /** The server folder of an album / artist (for a rescan of that folder only): the common folder of its songs. */
    suspend fun folderOf(n: Node): String {
        val files = songsOf(n).map { it.file }.filter { it.isNotEmpty() }
        if (files.isEmpty()) return ""
        val sep = if (files.first().contains('\\')) '\\' else '/'
        var common = files.first().substringBeforeLast(sep)
        for (f in files) while (common.isNotEmpty() && !f.startsWith(common + sep)) common = common.substringBeforeLast(sep, "")
        return common
    }
}
