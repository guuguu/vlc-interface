package app.prj007.sources.net

import android.net.Uri
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.JSchException
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpException
import com.jcraft.jsch.UIKeyboardInteractive
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import app.prj007.sources.Entry
import app.prj007.sources.Urls
import app.prj007.sources.library.MusicLibrary

/**
 * The app's own SFTP client (modern SSH algorithms: works with current OpenSSH / Dropbear servers that libVLC's
 * older SSH library can't talk to). Lists folders and streams songs to libVLC through a local HTTP bridge
 * (127.0.0.1 only, byte ranges for seeking). One SSH session per server, reused; one channel per operation.
 */
object Sftp {
    private class Target(val uri: String, val user: String, val pass: String, val alts: List<Pair<String, String>> = emptyList(), val fill: Boolean = false)

    private val sessions = ConcurrentHashMap<String, Session>()
    private val locks = ConcurrentHashMap<String, Any>()
    private val homes = ConcurrentHashMap<String, String>()

    /** sftp://user@host:port/path → host, port, decoded path. */
    private fun parts(uri: String): Triple<String, Int, String> {
        val u = Uri.parse(VpnLink.route(uri))
        val path = Uri.decode(u.encodedPath ?: "/").ifEmpty { "/" }
        return Triple(u.host ?: "", if (u.port > 0) u.port else 22, path)
    }

    private fun session(host: String, port: Int, user: String, pass: String): Session {
        val key = "$user@$host:$port"
        sessions[key]?.let { if (it.isConnected) return it else sessions.remove(key) }
        // One lock per server (2026-11-29 01:18, not responding): connecting held the lock of the whole SFTP client —
        // the same one the screen's thread takes to hand a song to the player — for up to 20 s.
        synchronized(locks.getOrPut(key) { Any() }) {
            sessions[key]?.let { if (it.isConnected) return it }
            val s = JSch().getSession(user, host, port)
            s.setPassword(pass)
            s.userInfo = object : UserInfo, UIKeyboardInteractive {
                override fun getPassphrase(): String? = null
                override fun getPassword(): String = pass
                override fun promptPassword(message: String?) = true
                override fun promptPassphrase(message: String?) = false
                override fun promptYesNo(message: String?) = true        // unknown host key: accepted (like the other SFTP apps on first use)
                override fun showMessage(message: String?) {}
                override fun promptKeyboardInteractive(dest: String?, name: String?, instruction: String?, prompt: Array<out String>?, echo: BooleanArray?): Array<String> =
                    Array(prompt?.size ?: 0) { pass }
            }
            s.setConfig("StrictHostKeyChecking", "no")
            s.setConfig("PreferredAuthentications", "password,keyboard-interactive,publickey")
            s.setServerAliveInterval(20_000)
            s.connect(20_000)                                // over ZeroTier on mobile data the first packets can take seconds
            sessions[key] = s
            return s
        }
    }

    private fun <T> withChannel(uri: String, user: String, pass: String, block: (ChannelSftp, String) -> T): T {
        val (host, port, path) = parts(uri)
        var lastErr: Exception? = null
        repeat(2) { attempt ->
            // A session that can't be made is tried once more (a VPN / Wi-Fi change just before often breaks the first try).
            val s = try { session(host, port, user, pass) } catch (e: Exception) { if (attempt == 1) throw e; lastErr = e; null }
            if (s == null) { Thread.sleep(1_000); return@repeat }
            val ch = try { (s.openChannel("sftp") as ChannelSftp).also { it.connect(10_000) } }
                catch (e: Exception) { sessions.remove("$user@$host:$port"); try { s.disconnect() } catch (_: Exception) {}; lastErr = e; null }
            if (ch != null) {
                try {
                    homes.putIfAbsent("$user@$host:$port", try { ch.home ?: "/" } catch (_: Exception) { "/" })
                    return block(ch, path)
                } finally { try { ch.disconnect() } catch (_: Exception) {} }
            }
            if (attempt == 1) throw lastErr ?: Exception("SFTP channel refused")
        }
        throw lastErr ?: Exception("SFTP channel refused")
    }

    /** Folder listing: folders first, then files; hidden (dot) entries left out. Relative paths tried from the home folder. */
    suspend fun list(uri: String, user: String, pass: String): Result<List<Entry>> = withContext(Dispatchers.IO) {
        try {
            val base = uri.trimEnd('/')
            val out = withChannel(uri, user, pass) { ch, path ->
                @Suppress("UNCHECKED_CAST")
                val v = try { ch.ls(path) as java.util.Vector<ChannelSftp.LsEntry> }
                catch (e: SftpException) {
                    // The path may be meant from the user's home folder (as many SFTP apps show it).
                    if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE && path.startsWith("/")) ch.ls(path.removePrefix("/")) as java.util.Vector<ChannelSftp.LsEntry> else throw e
                }
                v.filter { it.filename != "." && it.filename != ".." }.map { e ->
                    val a = e.attrs
                    val isDir = a.isDir || (a.isLink && try { ch.stat(path.trimEnd('/') + "/" + e.filename).isDir } catch (_: Exception) { false })
                    Entry(e.filename, base + "/" + Uri.encode(e.filename), isDir, if (isDir) -1 else a.size)
                }
            }
            Result.success(out.sortedWith(compareBy<Entry>({ !it.isDir }, { it.name.lowercase() })))
        } catch (e: Exception) { Result.failure(Exception(explain(e), e)) }
    }

    /** Plain words for what went wrong. */
    fun explain(e: Throwable): String {
        val m = e.message ?: ""
        return when {
            e is SftpException && e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE -> "Folder not found on the server (check the path: as SSH shows it with pwd)"
            e is SftpException && e.id == ChannelSftp.SSH_FX_PERMISSION_DENIED -> "Logged in, but this user may not read that folder"
            m.contains("Auth fail", true) || m.contains("Auth cancel", true) -> "User or password not accepted by the SSH server"
            m.contains("timeout", true) -> "The server didn't answer (is it on, same Wi-Fi / VPN?)"
            m.contains("refused", true) -> "Port closed: no SSH server answering on that port"
            m.contains("subsystem", true) || m.contains("channel is not opened", true) -> "SSH works but the server has no SFTP (OpenWrt: install openssh-sftp-server)"
            m.contains("Algorithm negotiation fail", true) -> "The server and the app found no common encryption method"
            e is JSchException -> "SSH: $m"
            else -> m.ifEmpty { e.javaClass.simpleName }
        }
    }

    /**
     * User and password for an SFTP song (2026-11-29 01:06: the share could be browsed but its songs didn't play). A
     * song can carry the id of the NAS's Samba entry (the same server saved twice: Samba and SFTP), and its Samba login
     * was then sent to the SSH server — refused, without a word. The SFTP entry of that server is used: the song's own
     * when it is SFTP, else the SFTP entry with one of the song's addresses (in use, LAN or VPN).
     */
    fun credsFor(item: app.prj007.player.PlayItem): Pair<String, String> = credsAll(item).firstOrNull() ?: ("" to "")

    /**
     * Every login that may belong to this song, best first: its server's SFTP entry, the song's own, the entry it
     * carries, any other SFTP entry of the same server. The bridge goes down the list when the SSH server refuses one.
     */
    fun credsAll(item: app.prj007.player.PlayItem): List<Pair<String, String>> {
        val all = try { app.prj007.App.instance.store.current.sources } catch (_: Exception) { emptyList() }
        val src = try { MusicLibrary.sourceOf(item) } catch (_: Exception) { null }
        val own = all.firstOrNull { it.id == item.sourceId }
        fun hosts(x: app.prj007.data.Source) = (listOf(x.host, x.vpnHost) + x.altHosts).map { Urls.hostOnly(it).substringAfter('@').substringBefore(':').lowercase() }.filter { it.isNotBlank() }.toSet()
        val mine = (src?.let { hosts(it) } ?: emptySet()) + (own?.let { hosts(it) } ?: emptySet()) + setOfNotNull(Uri.parse(item.uri).host?.lowercase())
        val out = ArrayList<Pair<String, String>>()
        if (src != null && src.proto == "sftp") out += src.user to src.password
        if (item.user.isNotEmpty()) out += item.user to item.password
        if (own != null) out += own.user to own.password
        all.filter { it.proto == "sftp" && hosts(it).any { a -> a in mine } }.forEach { out += it.user to it.password }
        if (src != null) out += src.user to src.password
        return out.filter { it.first.isNotEmpty() }.distinct()
    }

    /**
     * The song's address on its SFTP entry (2026-11-29 01:20, error log): songs saved while the same NAS's Samba entry
     * rewrote their address carry its LAN address (sftp://192.168.5.1/…), and over the VPN that was connected to —
     * "socket is not established" for every song while browsing (at 192.168.192.40) worked. The SFTP entry's own address
     * is put in its place.
     */
    fun addressFor(item: app.prj007.player.PlayItem): String {
        val src = try { MusicLibrary.sourceOf(item) } catch (_: Exception) { null } ?: return item.uri
        if (src.proto != "sftp") return item.uri
        val m = Regex("^(sftp://(?:[^/@]*@)?)([^/:]+)(.*)$").find(item.uri) ?: return item.uri
        val own = (listOf(src.host, src.vpnHost) + src.altHosts).map { Urls.hostOnly(it).substringAfter('@').substringBefore(':') }.filter { it.isNotBlank() }
        if (own.any { it.equals(m.groupValues[2], true) }) return item.uri
        val h = Urls.hostOnly(src.host).substringAfter('@').substringBefore(':').ifBlank { return item.uri }
        return m.groupValues[1] + h + m.groupValues[3]
    }

    /** Local address libVLC plays the SFTP song from, with every login that may be its own. */
    fun urlFor(item: app.prj007.player.PlayItem, fill: Boolean = true): String {
        val c = credsAll(item)
        val first = c.firstOrNull() ?: (item.user to item.password)
        // 2026-11-29 13:15: only the player reads ahead — a ReplayGain scan through the bridge made a read-ahead per file
        // and pushed out (deleted) the one of the song playing: stutters and "open failed: ENOENT".
        return urlFor(addressFor(item), first.first, first.second, c.drop(1), fill = fill)
    }

    // ---------------------------------------------------------------- streaming bridge

    private val targets = ConcurrentHashMap<String, Target>()
    @Volatile private var server: ServerSocket? = null
    @Volatile private var port = 0

    private val startLock = Any()
    private fun ensureStarted() {
        synchronized(startLock) {
            if (server != null) return
            val ss = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
            server = ss
            port = ss.localPort
            thread(name = "sftp-bridge", isDaemon = true) {
                while (!ss.isClosed) {
                    val s = try { ss.accept() } catch (_: Exception) { break }
                    thread(isDaemon = true) { handle(s) }
                }
            }
        }
    }

    /** Local address libVLC plays the SFTP file from. */
    fun urlFor(uri: String, user: String, pass: String, alts: List<Pair<String, String>> = emptyList(), fill: Boolean = false): String {
        ensureStarted()
        val token = targets.entries.firstOrNull { it.value.uri == uri && it.value.user == user }?.key ?: UUID.randomUUID().toString().take(12)
        targets[token] = Target(uri, user, pass, alts.filter { it.first != user || it.second != pass }, fill)
        if (fill) try { fillFor(uri, user, pass) } catch (_: Exception) {}
        return "http://127.0.0.1:$port/$token/" + Uri.encode(Uri.decode(uri.substringAfterLast('/')))
    }

    /** The sftp:// address behind a bridge URL (http://127.0.0.1:port/token/…), or null. */
    fun originOf(url: String): String? {
        if (!url.startsWith("http://127.0.0.1:$port/") || port == 0) return null
        return targets[url.removePrefix("http://127.0.0.1:$port/").substringBefore('/')]?.uri
    }

    /** Why a song couldn't be streamed, in the server's log — once per song every 30 s (libVLC asks several times). */
    private val lastFail = ConcurrentHashMap<String, Long>()
    private fun logFail(t: Target, e: Exception) {
        val now = System.currentTimeMillis()
        if (now - (lastFail[t.uri] ?: 0L) < 30_000) return
        lastFail[t.uri] = now
        try {
            val host = Uri.parse(t.uri).host ?: "sftp"
            app.prj007.data.ServerLog.log(host, "play", "SFTP (app client)", t.user, false,
                "Couldn't stream " + Uri.decode(t.uri.substringAfterLast('/')) + ": " + explain(e), Uri.decode(t.uri) + "\n" + e.javaClass.simpleName + ": " + (e.message ?: ""))
        } catch (_: Exception) {}
    }

    /** A small file (a folder picture) read whole, or null when it isn't there / is over [max] bytes. */
    fun readSmall(uri: String, user: String, pass: String, max: Long = 10L * 1024 * 1024): ByteArray? = try {
        withChannel(uri, user, pass) { ch, path0 ->
            val path = try { ch.lstat(path0); path0 } catch (_: SftpException) { path0.removePrefix("/") }
            val size = ch.stat(path).size
            if (size in 1..max) ch.get(path).use { it.readBytes() } else null
        }
    } catch (_: Exception) { null }

    /** One SFTP copy for ReplayGain at a time (the NAS is a small router: its SSH encryption is the limit). */
    private val copyLock = java.util.concurrent.Semaphore(1)

    /**
     * Copies an SFTP song to [dest] in one SSH read (2026-11-29 13:27: measured through the bridge, the phone's decoder
     * opened many connections at once and the NAS answered few of them — "read incomplete: 0 s of 124 s decoded").
     * Checked against the size on the NAS; throws on any shortfall.
     */
    fun download(item: app.prj007.player.PlayItem, dest: java.io.File, onProgress: (Float) -> Unit = {}) {
        val (u, pw) = credsFor(item)
        copyLock.acquire()
        try {
            withChannel(addressFor(item), u, pw) { ch, path0 ->
                val path = try { ch.lstat(path0); path0 } catch (_: SftpException) { path0.removePrefix("/") }
                try { ch.bulkRequests = 64 } catch (_: Exception) {}
                val size = ch.stat(path).size
                var got = 0L
                dest.outputStream().buffered(256 * 1024).use { out ->
                    ch.get(path).use { ins ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = ins.read(buf); if (n <= 0) break
                            out.write(buf, 0, n); got += n
                            if (size > 0) onProgress((got.toFloat() / size).coerceIn(0f, 1f))
                        }
                    }
                }
                if (size > 0 && got != size) throw java.io.IOException("copy incomplete: $got of $size bytes")
            }
        } finally { copyLock.release() }
    }

    // ---------------------------------------------------------------- read-ahead of the song playing
    /**
     * 2026-11-29 01:33 (constant buffering over the VPN): libVLC read the song only as fast as it played it, and each
     * piece was asked of the NAS when needed — over ZeroTier on mobile data every hiccup became a pause. Now the song
     * playing is downloaded whole, as fast as the link allows (many SFTP requests in flight), into a file on the phone,
     * and libVLC is served from it; it waits only while the download is behind it. A jump past what's there is read
     * straight from the NAS. At most the song playing and the one before are kept; nothing else is downloaded ahead.
     */
    private class Fill(val uri: String, val file: java.io.File) {
        @Volatile var size = -1L
        @Volatile var have = 0L
        @Volatile var done = false
        @Volatile var failed: Exception? = null
        @Volatile var stop = false
        val lock = Object()
        fun poke() = synchronized(lock) { lock.notifyAll() }
    }
    private val fills = LinkedHashMap<String, Fill>()
    @Volatile private var fillDirClean = false

    private fun fillDir(): java.io.File {
        val d = java.io.File(app.prj007.App.instance.cacheDir, "sftp-fill")
        if (!fillDirClean) { fillDirClean = true; try { d.deleteRecursively() } catch (_: Exception) {} }
        d.mkdirs(); return d
    }

    private fun fillFor(uri: String, user: String, pass: String): Fill? {
        synchronized(fills) {
            fills[uri]?.let { if (it.failed == null) return it else fills.remove(uri) }
            val dir = fillDir()
            if (dir.usableSpace < 600L * 1024 * 1024) return null
            val f = Fill(uri, java.io.File(dir, "f" + System.nanoTime()))
            try { f.file.createNewFile() } catch (_: Exception) { return null }      // there before any reader opens it
            fills[uri] = f
            // Only the song playing is downloaded (2026-11-29 check): a song skipped before its download ended stops at
            // once — no data spent in the background on songs no longer playing (mobile data over the VPN).
            while (fills.size > 1) {
                val old = fills.entries.first(); fills.remove(old.key)
                old.value.stop = true; old.value.poke()
                thread(isDaemon = true) { Thread.sleep(3_000); old.value.file.delete() }
            }
            thread(name = "sftp-fill", isDaemon = true) {
                try {
                    withChannel(uri, user, pass) { ch, path0 ->
                        val path = try { ch.lstat(path0); path0 } catch (_: SftpException) { path0.removePrefix("/") }
                        try { ch.bulkRequests = 64 } catch (_: Exception) {}
                        f.size = ch.stat(path).size; f.poke()
                        if (f.stop) return@withChannel
                        java.io.RandomAccessFile(f.file, "rw").use { raf ->
                            ch.get(path).use { ins ->
                                val buf = ByteArray(256 * 1024)
                                while (!f.stop) {
                                    val n = ins.read(buf)
                                    if (n <= 0) break
                                    raf.write(buf, 0, n)
                                    f.have += n; f.poke()
                                }
                            }
                        }
                        if (!f.stop) f.done = true
                    }
                } catch (e: Exception) { f.failed = e }
                f.poke()
            }
            return f
        }
    }

    private fun handle(sock: Socket) {
        sock.use { s ->
            try {
                val input = s.getInputStream().bufferedReader()
                val request = input.readLine() ?: return
                val headers = HashMap<String, String>()
                while (true) {
                    val l = input.readLine() ?: break
                    if (l.isEmpty()) break
                    val i = l.indexOf(':')
                    if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
                }
                val parts = request.split(' ')
                val method = parts.getOrElse(0) { "GET" }
                val token = parts.getOrElse(1) { "/" }.trimStart('/').substringBefore('/')
                val t = targets[token]
                val out = s.getOutputStream()
                if (t == null) { out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()); return }
                // The login refused (a song carrying another entry's user): the next possible login is tried, and the
                // one that works is kept for this song.
                var login = t.user to t.pass
                for (c in listOf(t.user to t.pass) + t.alts) {
                    val ok = try { val (h, p, _) = parts(t.uri); session(h, p, c.first, c.second); true }
                        catch (e: Exception) {
                            // Not a refused login (the server doesn't answer): said once, no second 20 s wait here.
                            if (!(e.message ?: "").contains("Auth", true)) { logFail(t, e); return@use }
                            false
                        }
                    if (ok) { login = c; if (c != (t.user to t.pass)) targets[token] = Target(t.uri, c.first, c.second, t.alts); break }
                }
                try { withChannel(t.uri, login.first, login.second) { ch, path0 ->
                    val path = try { ch.lstat(path0); path0 } catch (_: SftpException) { path0.removePrefix("/") }
                    val size = ch.stat(path).size
                    var start = 0L
                    var end = size - 1
                    val range = headers["range"]
                    val partial = range != null && range.startsWith("bytes=")
                    if (partial) {
                        val r = range!!.removePrefix("bytes=").split('-')
                        start = r.getOrNull(0)?.toLongOrNull() ?: 0L
                        end = r.getOrNull(1)?.toLongOrNull()?.coerceAtMost(size - 1) ?: (size - 1)
                    }
                    if (start >= size) {
                        out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$size\r\nConnection: close\r\n\r\n".toByteArray()); return@withChannel
                    }
                    val len = end - start + 1
                    val head = StringBuilder()
                    head.append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                    head.append("Content-Type: application/octet-stream\r\nAccept-Ranges: bytes\r\nContent-Length: $len\r\n")
                    if (partial) head.append("Content-Range: bytes $start-$end/$size\r\n")
                    head.append("Connection: close\r\n\r\n")
                    out.write(head.toString().toByteArray())
                    if (method == "HEAD") return@withChannel
                    try { ch.bulkRequests = 64 } catch (_: Exception) {}
                    // The song playing: served from its download on the phone while it keeps ahead (see Fill).
                    val fl = if (t.fill) synchronized(fills) { fills[t.uri] } else null
                    var pos = start
                    if (fl != null && fl.failed == null && !fl.stop && fl.file.exists() && start <= fl.have + 8L * 1024 * 1024) try {
                        java.io.RandomAccessFile(fl.file, "r").use { raf ->
                            val buf = ByteArray(128 * 1024)
                            while (pos <= end) {
                                val avail = fl.have
                                if (avail > pos) {
                                    val n = minOf(buf.size.toLong(), avail - pos, end - pos + 1).toInt()
                                    raf.seek(pos); raf.readFully(buf, 0, n)
                                    out.write(buf, 0, n); pos += n
                                } else if (fl.failed != null || fl.stop || fl.done) break
                                else synchronized(fl.lock) { if (fl.have <= pos && fl.failed == null && !fl.stop && !fl.done) fl.lock.wait(500) }
                            }
                        }
                        if (pos > end) { out.flush(); return@withChannel }
                    } catch (e: java.io.FileNotFoundException) { /* the read-ahead was dropped: straight from the NAS */ }
                    // Not downloaded (a jump far ahead, the download failed): read straight from the NAS.
                    start = pos
                    ch.get(path, null, start).use { ins ->
                        val buf = ByteArray(128 * 1024)
                        var left = end - start + 1
                        while (left > 0) {
                            val n = ins.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            left -= n
                        }
                    }
                    out.flush()
                } } catch (e: java.net.SocketException) {
                    // libVLC closed the connection (seek, stop, next song): not a failure.
                } catch (e: Exception) {
                    logFail(t, e)
                }
            } catch (_: Exception) {
            }
        }
    }
}
