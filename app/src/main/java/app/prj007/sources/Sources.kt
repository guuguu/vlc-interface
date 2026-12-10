package app.prj007.sources

import android.net.Uri
import android.os.Handler
import android.os.Looper
import app.prj007.App
import app.prj007.data.ServerLog
import app.prj007.data.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.MediaBrowser
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import app.prj007.sources.net.HttpIndex
import app.prj007.sources.net.Sftp
import app.prj007.sources.net.SftpAccess
import app.prj007.sources.net.SmbErrors
import app.prj007.sources.net.SmbProbe
import app.prj007.sources.net.VpnLink
import app.prj007.sources.net.WebDav

data class Entry(
    val name: String,
    val uri: String,
    val isDir: Boolean,
    val size: Long = -1,
    val meta: String = "",
    /** Tags (music): empty / 0 when unknown. */
    val title: String = "",
    val artist: String = "",
    val albumArtist: String = "",
    val album: String = "",
    val year: Int = 0,
    val track: Int = 0,
    val disc: Int = 0,
    val durationMs: Long = 0,
    val artwork: String = "",
) {
    val isAudio: Boolean get() = !isDir && name.ext() in AUDIO_EXT
    val isVideo: Boolean get() = !isDir && name.ext() in VIDEO_EXT
    val display: String get() = title.ifEmpty { name }
}

// Every format VLC plays (2026-11-23 01:11: VLC showed more music on another phone — audiobooks .m4b, voice notes / recordings
// .amr .3ga .awb, MIDI, Dolby / DTS, tracker modules … were left out here).
val VIDEO_EXT = setOf("mkv", "mp4", "avi", "mov", "m4v", "wmv", "ts", "m2ts", "webm", "mpg", "mpeg", "flv", "3gp", "ogv", "vob", "iso",
    "mts", "m2t", "divx", "xvid", "asf", "rm", "rmvb", "f4v", "mxf", "ogm", "dv", "3g2", "m2v", "mp4v", "h264", "hevc", "264", "265", "wtv",
    "trp", "tp", "evo", "vro", "nut", "mpe", "mpv")
val AUDIO_EXT = setOf("mp3", "flac", "m4a", "aac", "ogg", "opus", "wav", "wma", "ape", "alac", "aiff", "aif", "dsf", "dff", "mka", "wv", "mpc",
    "m4b", "m4r", "amr", "awb", "3ga", "mid", "midi", "kar", "rmi", "oga", "ogx", "weba", "aifc", "caf", "ac3", "eac3", "ec3", "dts", "tta", "mp2",
    "mp1", "mpga", "spx", "ra", "tak", "xm", "it", "s3m", "mod", "au", "snd", "voc", "w64", "rf64", "dts", "mlp", "thd", "shn", "ofr", "xa")
val SUB_EXT = setOf("srt", "ass", "ssa", "sub", "vtt", "idx")

fun String.ext(): String = substringAfterLast('/').substringAfterLast('.', "").lowercase()
fun isPlayable(name: String) = name.ext().let { it in VIDEO_EXT || it in AUDIO_EXT }

/**
 * Separate thread pools (2026-11-28 08:51: the picture search spun for minutes, pictures stopped loading, the NAS looked
 * unreachable and ReplayGain waited — all at once). Everything used Android's one shared pool for slow work (64 threads);
 * with the NAS slow (busy copying), every list row's folder picture held a thread up to 15–25 s waiting on the share, the
 * threads ran out, and every other job — NAS checks, the picture search, scans — queued behind them. Now the folder
 * pictures of the lists use at most 4 threads, the NAS checks and the internet lookups each have their own, so one slow
 * NAS can't hold up the rest.
 */
object Pools {
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val listPictures = Dispatchers.IO.limitedParallelism(4)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val checks = Dispatchers.IO.limitedParallelism(8)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val web = Dispatchers.IO.limitedParallelism(16)
}

object Net {
    /**
     * The one web client of the app: every other client is made from it with [OkHttpClient.newBuilder], so they all
     * share its connections and threads (organisation 2026-12-10). It has no rules of its own; [http] adds the
     * "no internet while nothing plays" rule.
     */
    val base: OkHttpClient = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).followRedirects(true).build()

    /** A client from [base] with its own read time limit (seconds). */
    fun client(readSec: Long, connectSec: Long = 10): OkHttpClient = base.newBuilder()
        .connectTimeout(connectSec, TimeUnit.SECONDS).readTimeout(readSec, TimeUnit.SECONDS).build()

    val http: OkHttpClient = base.newBuilder()
        // No internet while no player plays (2026-12-06), see NetGuard.quietNow — searching internet radio stations
        // (radio-browser.info) excepted.
        .addInterceptor { chain ->
            val host = chain.request().url.host
            if (host.endsWith("radio-browser.info")) return@addInterceptor chain.proceed(chain.request())
            val local = host == "127.0.0.1" || host == "localhost" || host.startsWith("192.168.") || host.startsWith("10.") ||
                Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(host)
            if (!local && app.prj007.player.NetGuard.quietNow())
                throw java.io.IOException("Nothing playing: no internet traffic")
            chain.proceed(chain.request())
        }
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)   // 2026-11-28 request 35: a slow server gets longer
        .followRedirects(true)
        .build()

    const val UA = "prj007/0.1"

    suspend fun reachable(host: String, port: Int, timeoutMs: Int = 1500): Boolean {
        // Never longer than the time given (2026-11-22 19:37: searches hung on an unreachable NAS): the name lookup
        // before the connection has no time limit of its own, so the check runs apart and is given up when time's up.
        val d = kotlinx.coroutines.CoroutineScope(Pools.checks).async {
            try {
                // LAN servers: their VPN address when that's the one in use.
                Socket().use { it.connect(InetSocketAddress(VpnLink.routeHost(host), port), timeoutMs) }
                true
            } catch (e: Exception) {
                false
            }
        }
        return kotlinx.coroutines.withTimeoutOrNull(timeoutMs + 300L) { d.await() } ?: false
    }
}

/** Builds the URL libVLC plays / browses for a saved source and a path inside it. */
object Urls {
    fun hostOnly(h: String) = h.removePrefix("https://").removePrefix("http://").trim('/').substringBefore('/')

    fun forSource(s: Source, subPath: String = ""): String {
        val path = joinPath(s.path, subPath)
        val portPart = if (s.port > 0 && s.port != s.defaultPort) ":${s.port}" else ""
        return when (s.proto) {
            "upnp" -> if (subPath.startsWith("upnp://")) subPath else s.host
            "webdav", "http", "m3u" -> {
                val base = if (s.host.startsWith("http")) s.host.trimEnd('/') else "https://${s.host.trimEnd('/')}"
                base + portPart + encodePath(path)
            }
            else -> "${s.proto}://${hostOnly(s.host)}$portPart${encodePath(path)}"
        }
    }

    fun joinPath(a: String, b: String): String {
        val parts = (a.split('/') + b.split('/')).filter { it.isNotEmpty() }
        return "/" + parts.joinToString("/")
    }

    fun encodePath(p: String): String = p.split('/').joinToString("/") { if (it.isEmpty()) it else Uri.encode(it) }

    fun nameOf(uri: String): String = Uri.decode(uri.trimEnd('/').substringAfterLast('/')).ifEmpty { uri }

    fun parent(uri: String): String = uri.trimEnd('/').substringBeforeLast('/', uri) + "/"
}

/** Browsing through libVLC itself: SMB, NFS, FTP(S), SFTP and UPnP/DLNA. */
object VlcBrowse {
    private val main = Handler(Looper.getMainLooper())
    /**
     * Browsers given up on (no answer in time), held here until libVLC says it has finished with them (2026-12-06
     * 16:29, Android 17: the 1.148 fix left them referenced only by themselves — Java's garbage collector freed them
     * while libVLC still worked on them, and libVLC's next event crashed the app). Released at their end, or after
     * 10 minutes at the latest.
     */
    private val abandonedBrowsers: MutableSet<MediaBrowser> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    suspend fun browse(uri: String, user: String = "", pass: String = "", timeoutMs: Long = 25_000): Result<List<Entry>> {
        App.instance.player.setCredentials(user, pass)
        val result = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<List<Entry>> { cont ->
                val out = ArrayList<Entry>()
                main.post {
                    val holder = arrayOfNulls<MediaBrowser>(1)
                    // 2026-12-06 16:00 (Android 17, native crash 15:43:57 in libVLC's event thread, 1 s after a listing ran
                    // out of time on an unanswering NAS): the browser was released while libVLC was still busy with it, and
                    // its next event called into the freed object. Given up on, it's now only marked; it is released when
                    // libVLC itself says it has finished (its events meanwhile are ignored).
                    val abandoned = java.util.concurrent.atomic.AtomicBoolean(false)
                    val browser = MediaBrowser(App.instance.player.libVlc, object : MediaBrowser.EventListener {
                        override fun onMediaAdded(index: Int, media: IMedia) {
                            if (abandoned.get()) return
                            val u = VpnLink.unroute(media.uri?.toString() ?: return)
                            val title = media.getMeta(IMedia.Meta.Title)?.takeIf { it.isNotBlank() } ?: Urls.nameOf(u)
                            out += Entry(title, u, media.type == IMedia.Type.Directory)
                        }
                        override fun onMediaRemoved(index: Int, media: IMedia) {}
                        override fun onBrowseEnd() {
                            val b = holder[0]
                            holder[0] = null
                            main.post { if (b != null) { abandonedBrowsers.remove(b); try { b.release() } catch (_: Throwable) {} } }
                            if (cont.isActive) cont.resume(out.toList())
                        }
                    }, main)
                    holder[0] = browser
                    // libVLC hides srt/sub/idx/ssa/cue/txt/images by default ("ignore-filetypes"), so a NAS folder's subtitles never
                    // showed (14:11, "No folders or subtitle files here" next to Episode 15.en.srt). The app filters its own lists.
                    browser.setIgnoreFileTypes("db,ini,sfv,lnk,url")
                    browser.browse(Uri.parse(VpnLink.route(uri)), MediaBrowser.Flag.Interact or MediaBrowser.Flag.NoSlavesAutodetect)
                    cont.invokeOnCancellation {
                        abandoned.set(true)
                        holder[0]?.let { b ->
                            abandonedBrowsers.add(b)
                            main.postDelayed({ if (abandonedBrowsers.remove(b)) { holder[0] = null; try { b.release() } catch (_: Throwable) {} } }, 600_000L)
                        }
                    }
                }
            }
        }
        return if (result == null) Result.failure(Exception("No answer from the server")) else Result.success(
            result.sortedWith(compareBy<Entry>({ !it.isDir }, { it.name.lowercase() }))
        )
    }

    /** Servers announced on the LAN (SMB, UPnP/DLNA, ...). Collects for a few seconds. */
    /** Servers already logged as found during this app run (logged once, not on every LAN tab visit). */
    private val announced = java.util.Collections.synchronizedSet(HashSet<String>())

    suspend fun discover(seconds: Long = 6): List<Entry> {
        val out = ArrayList<Entry>()
        // 2026-12-10 (0.8.0 error log, 09:33:13 / 09:36:38 / 09:36:45): starting and releasing libVLC's network discovery
        // stopped the screen 0.7–1.2 s each time the LAN tab looked for servers. Now on a thread of its own (its events
        // too), started for the search and ended after it; the screen's thread isn't touched.
        val ht = android.os.HandlerThread("prj007-discover").apply { start() }
        val h = android.os.Handler(ht.looper)
        val browser = withContext(Dispatchers.IO) {
            MediaBrowser(App.instance.player.libVlc, object : MediaBrowser.EventListener {
                override fun onMediaAdded(index: Int, media: IMedia) {
                    val u = media.uri?.toString() ?: return
                    val title = media.getMeta(IMedia.Meta.Title)?.takeIf { it.isNotBlank() } ?: Urls.nameOf(u)
                    synchronized(out) { out += Entry(title, u, true, meta = u.substringBefore("://").uppercase()) }
                    // Servers that only announce themselves still get a log page.
                    if (announced.add(u)) ServerLog.log(u, "discover", u.substringBefore("://").uppercase(), "", true, "Announced itself on the LAN as '$title' ($u)")
                }
                override fun onMediaRemoved(index: Int, media: IMedia) {}
                override fun onBrowseEnd() {}
            }, h).also { it.discoverNetworkShares() }
        }
        try { kotlinx.coroutines.delay(seconds * 1000) } finally {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { try { browser.release() } catch (_: Throwable) {} }
            ht.quitSafely()
        }
        return synchronized(out) { out.distinctBy { it.uri } }
    }
}

/**
 * Never shown, played, indexed or added: names starting with a dot (hidden files and folders, e.g. macOS "._song.flac")
 * and anything the user took out with "Remove from lists" (blacklist kept in the settings; the files themselves stay).
 */
object Ignore {
    /**
     * Unreadable files are never shown (2026-11-23 01:08): the offline downloads of streaming apps — encrypted, only their
     * own app can play them (Spotify, Deezer, Tidal, Apple Music, YouTube Music, Amazon Music, SoundCloud, Qobuz) — names
     * or titles that aren't text (scrambled bytes, "�"), and phone files the player found it can't open at all.
     */
    private val DRM_DIRS = listOf("com.spotify.", "com.deezer.", "com.aspiro.tidal", "com.apple.android.music", "com.google.android.apps.youtube.music",
        "com.amazon.mp3", "com.soundcloud.", "com.qobuz.")
    fun encryptedPath(uri: String): Boolean {
        // 2026-12-09 01:12 (freeze watch: up to 0.8 s at the app's start, the kept ~7000-song queue checked on the screen's
        // thread): a path without "Android" in it (every NAS song) is answered at once, without decoding it.
        if (!uri.contains("ndroid")) return false
        val d = android.net.Uri.decode(uri)
        return d.contains("/Android/data/") && DRM_DIRS.any { d.contains("/Android/data/$it") } ||
            DRM_DIRS.any { d.contains("/Android/media/$it") }
    }
    /** Text that isn't really text: the replacement sign, control characters, or mostly unusual symbols. */
    fun garbled(t: String): Boolean {
        if (t.isEmpty()) return false
        if (t.contains('\uFFFD')) return true
        // By code point, so emoji and every script (Chinese, Arabic, Cyrillic …) count as text; only control characters,
        // private-use, unassigned and broken surrogate halves count as scrambled.
        var odd = 0; var n = 0
        var i = 0
        while (i < t.length) {
            val cp = t.codePointAt(i)
            val type = Character.getType(cp)
            if ((Character.isISOControl(cp) && cp != 9) || type == Character.PRIVATE_USE.toInt() || type == Character.UNASSIGNED.toInt() ||
                type == Character.SURROGATE.toInt()) odd++
            n++
            i += Character.charCount(cp)
        }
        return odd >= 3 || (odd > 0 && odd * 5 >= n)
    }
    /** The phone files the player couldn't open by any way (kept, so they stay hidden). */
    private val prefs get() = app.prj007.App.instance.getSharedPreferences("unreadable", android.content.Context.MODE_PRIVATE)
    @Volatile private var bad: Set<String>? = null
    fun markUnreadable(uri: String) {
        val now = (bad ?: prefs.getStringSet("uris", emptySet())!!.toSet()) + uri
        bad = now; prefs.edit().putStringSet("uris", now).apply()
    }
    fun markedUnreadable(uri: String) = uri in (bad ?: prefs.getStringSet("uris", emptySet())!!.toSet().also { bad = it })
    // The name / title checks never change for a file: worked out once per file and remembered (same freeze, 01:12).
    private val looked = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    fun unreadable(uri: String, name: String, title: String = ""): Boolean {
        val k = uri + "\u0000" + title
        val fixed = looked[k] ?: (encryptedPath(uri) || garbled(android.net.Uri.decode(name)) || garbled(title)).also { if (looked.size < 50_000) looked[k] = it }
        return fixed || markedUnreadable(uri)
    }
    fun dotName(name: String) = name.trimStart().startsWith(".")
    /** A path with any hidden part ("Music/.thumbnails/x.mp3"). */
    fun dotPath(path: String) = android.net.Uri.decode(path).split('/').any { it.startsWith(".") }
    fun blacklisted(uri: String) = uri in app.prj007.App.instance.store.current.settings.hiddenUris
    fun entry(e: Entry) = dotName(e.name) || blacklisted(e.uri) || unreadable(e.uri, e.name, e.display)
}

/** Browses any saved source with the right backend. */
object Browse {
    /** Raw listing (all files); used for subtitles, covers, .cue lookups. */
    /** Every listing of every saved server is written to that server's log page ([action] says why it was listed). */
    suspend fun listAll(s: Source, uri: String, action: String = "browse"): Result<List<Entry>> {
        val started = System.currentTimeMillis()
        val proto = s.proto.uppercase() + if (s.proto == "smb" && s.smbVersion.isNotEmpty()) " ${s.smbVersion}" else ""
        val what = android.net.Uri.decode(uri.substringAfter("://").substringAfter('/', "")).ifEmpty { "/" }
        val share = what.substringBefore('/')
        // A Samba share read through SFTP now: listed over SSH, its entries given back with the share's smb:// addresses.
        if (s.proto == "smb" && SftpAccess.now(s) == SftpAccess.SFTP && uri.startsWith("smb://")) {
            val base = SftpAccess.toSftp(s, uri)
            val r = Sftp.list(base, SftpAccess.user(s), SftpAccess.pass(s)).map { l -> l.map { e -> e.copy(uri = SftpAccess.toSmb(base, uri, e.uri)) } }
            r.onSuccess { l -> ServerLog.log(s.host, action, "SFTP (share)", SftpAccess.user(s), true, "Listed $what over SFTP: ${l.size} entries", startedAt = started) }
             .onFailure { e -> ServerLog.log(s.host, action, "SFTP (share)", SftpAccess.user(s), false, e.message ?: "Could not list $what over SFTP", (e.cause ?: e).toString(), started) }
            return r
        }
        val first = when (s.proto) {
            "webdav" -> WebDav.list(uri, s.user, s.password)
            "http" -> HttpIndex.list(uri, s.user, s.password)
            "sftp" -> Sftp.list(uri, s.user, s.password)      // the app's own SFTP client (modern SSH)
            else -> VlcBrowse.browse(uri, s.user, s.password)
        }
        val r = if (first.isSuccess || s.proto != "smb") first else {
            // libVLC couldn't open it (e.g. SMB1-only): list through jcifs-ng instead.
            val e = first.exceptionOrNull()!!
            ServerLog.log(s.host, action, "$proto (libVLC)", s.user, false,
                "libVLC could not list $what (${e.message ?: "no reason given"}) — trying the app's SMB client", SmbErrors.ntStatus(e), started)
            SmbProbe.list(Urls.hostOnly(s.host), what.takeIf { it != "/" } ?: "", s.smbVersion, s.user, s.password, s.domain)
        }
        r.onSuccess { l ->
            ServerLog.log(s.host, action, proto, s.user, true, "Listed $what: ${l.size} entries", startedAt = started)
        }.onFailure { e ->
            if (s.proto == "sftp") ServerLog.log(s.host, action, "SFTP (app client)", s.user, false, e.message ?: "Could not list $what",
                (e.cause ?: e).toString(), started)
            else ServerLog.log(s.host, action, proto, s.user, false, SmbErrors.explain(e, s.user.isEmpty(), share), SmbErrors.ntStatus(e), started)
        }
        return r
    }

    /** Library listing: folders plus audio and video files only. */
    suspend fun list(s: Source, uri: String, action: String = "browse"): Result<List<Entry>> =
        listAll(s, uri, action).map { l -> l.filter { (it.isDir || isPlayable(it.name)) && !Ignore.entry(it) } }
}
