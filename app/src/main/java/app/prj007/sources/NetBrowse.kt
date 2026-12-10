package app.prj007.sources

import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import app.prj007.App
import app.prj007.data.ServerLog
import app.prj007.data.Source
import app.prj007.sources.net.SmbProbe
import app.prj007.sources.net.VpnLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.SocketTimeoutException

/**
 * Browsing and finding servers with the app's own clients (2026-12-10, replaces libVLC's browser): SMB through
 * jcifs-ng, FTP / FTPS through Apache Commons Net, NFS through libnfs (inside engine007), UPnP / DLNA media servers
 * through their ContentDirectory service; servers on the LAN found by SSDP (DLNA) and mDNS (_smb._tcp, _nfs._tcp).
 */
object NetBrowse {
    suspend fun browse(s: Source, uri: String, timeoutMs: Long = 25_000): Result<List<Entry>> {
        val r = withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.IO) {
                try {
                    when (uri.substringBefore("://").lowercase()) {
                        "smb" -> {
                            val u = Uri.parse(uri)
                            val host = u.host ?: return@withContext Result.failure<List<Entry>>(Exception("no server in the address"))
                            val folder = Uri.decode(u.path ?: "").trim('/')
                            SmbProbe.list(host, folder, s.smbVersion, s.user, s.password, s.domain)
                        }
                        "ftp", "ftps" -> Result.success(ftpList(uri, s.user, s.password))
                        "upnp" -> Result.success(upnpList(uri))
                        "nfs" -> app.prj007.sources.net.Nfs.list(uri)           // libnfs inside engine007 (2026-12-10)
                        else -> Result.failure(Exception("This kind of address can't be listed: ${uri.substringBefore("://")}"))
                    }
                } catch (e: Exception) { Result.failure(e) }
            }
        } ?: Result.failure(Exception("No answer from the server"))
        return r.map { l -> l.sortedWith(compareBy<Entry>({ !it.isDir }, { it.name.lowercase() })) }
    }

    // ---------------------------------------------------------------- FTP / FTPS

    private fun ftpList(uri: String, user: String, pass: String): List<Entry> {
        val u = Uri.parse(VpnLink.route(uri))
        val secure = uri.startsWith("ftps", true)
        val c = if (secure) org.apache.commons.net.ftp.FTPSClient(false) else org.apache.commons.net.ftp.FTPClient()
        c.connectTimeout = 10_000
        c.setDataTimeout(java.time.Duration.ofSeconds(20))
        c.controlEncoding = "UTF-8"
        try {
            c.connect(u.host, if (u.port > 0) u.port else 21)
            if (!org.apache.commons.net.ftp.FTPReply.isPositiveCompletion(c.replyCode)) throw Exception("the server refused the connection (${c.replyCode})")
            if (!c.login(user.ifEmpty { "anonymous" }, if (user.isEmpty()) "prj007@" else pass)) throw Exception("user or password not accepted")
            if (c is org.apache.commons.net.ftp.FTPSClient) { c.execPBSZ(0); c.execPROT("P") }
            c.enterLocalPassiveMode()
            c.setFileType(org.apache.commons.net.ftp.FTP.BINARY_FILE_TYPE)
            val path = Uri.decode(u.path ?: "/").ifEmpty { "/" }
            val files = c.listFiles(path) ?: emptyArray()
            val base = uri.trimEnd('/') + "/"
            return files.filter { it != null && it.name != "." && it.name != ".." }.map { f ->
                Entry(f.name, base + Uri.encode(f.name) + if (f.isDirectory) "/" else "", f.isDirectory, if (f.isDirectory) -1 else f.size)
            }
        } finally { try { if (c.isConnected) { c.logout(); c.disconnect() } } catch (_: Exception) {} }
    }

    // ---------------------------------------------------------------- UPnP / DLNA

    // A server's address: upnp://host:port/<description path>, a folder in it: …#<object id>.
    private val controlUrls = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun http(): okhttp3.OkHttpClient = Net.client(10)

    private fun fetch(url: String, body: String? = null, action: String? = null): String {
        val b = okhttp3.Request.Builder().url(url).header("User-Agent", "prj007 UPnP/1.0")
        if (body != null) {
            b.post(body.toRequestBody("text/xml; charset=\"utf-8\"".toMediaType()))
            if (action != null) b.header("SOAPACTION", "\"$action\"")
        }
        http().newCall(b.build()).execute().use { r ->
            if (!r.isSuccessful) throw Exception("the media server answered ${r.code}")
            return r.body?.string() ?: ""
        }
    }

    private fun xml(text: String): org.w3c.dom.Document {
        val f = javax.xml.parsers.DocumentBuilderFactory.newInstance().apply { isNamespaceAware = false }
        return f.newDocumentBuilder().parse(org.xml.sax.InputSource(java.io.StringReader(text)))
    }
    private fun Element.child(name: String): String? {
        val l = getElementsByTagName(name)
        return if (l.length > 0) l.item(0).textContent?.trim() else null
    }

    /** The ContentDirectory control address of the server described at [desc] (http URL). */
    private fun controlUrl(desc: String): String = controlUrls.getOrPut(desc) {
        val d = xml(fetch(desc))
        val base = d.documentElement.child("URLBase")?.takeIf { it.isNotEmpty() } ?: desc
        val svcs = d.getElementsByTagName("service")
        for (i in 0 until svcs.length) {
            val e = svcs.item(i) as Element
            if (e.child("serviceType")?.contains("ContentDirectory") == true) {
                val c = e.child("controlURL") ?: continue
                return@getOrPut java.net.URL(java.net.URL(base), c).toString()
            }
        }
        throw Exception("this server has no media library (ContentDirectory)")
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun upnpList(uri: String): List<Entry> {
        val serverPart = uri.substringBefore('#')
        val objectId = uri.substringAfter('#', "0").ifEmpty { "0" }
        val desc = "http://" + serverPart.substringAfter("://")
        val ctl = controlUrl(desc)
        val out = ArrayList<Entry>()
        var start = 0
        while (true) {
            val soap = "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
                "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\"><s:Body><u:Browse xmlns:u=\"urn:schemas-upnp-org:service:ContentDirectory:1\">" +
                "<ObjectID>${esc(objectId)}</ObjectID><BrowseFlag>BrowseDirectChildren</BrowseFlag><Filter>*</Filter>" +
                "<StartingIndex>$start</StartingIndex><RequestedCount>500</RequestedCount><SortCriteria></SortCriteria></u:Browse></s:Body></s:Envelope>"
            val resp = xml(fetch(ctl, soap, "urn:schemas-upnp-org:service:ContentDirectory:1#Browse"))
            val result = (resp.documentElement.getElementsByTagName("Result").item(0)?.textContent).orEmpty()
            val returned = resp.documentElement.getElementsByTagName("NumberReturned").item(0)?.textContent?.trim()?.toIntOrNull() ?: 0
            val total = resp.documentElement.getElementsByTagName("TotalMatches").item(0)?.textContent?.trim()?.toIntOrNull() ?: 0
            if (result.isNotBlank()) {
                val didl = xml(result).documentElement
                val conts = didl.getElementsByTagName("container")
                for (i in 0 until conts.length) {
                    val e = conts.item(i) as Element
                    val id = e.getAttribute("id"); val title = e.child("dc:title") ?: id
                    out += Entry(title, "$serverPart#$id", true)
                }
                val items = didl.getElementsByTagName("item")
                for (i in 0 until items.length) {
                    val e = items.item(i) as Element
                    val title = e.child("dc:title") ?: continue
                    val resList = e.getElementsByTagName("res")
                    if (resList.length == 0) continue
                    val res = resList.item(0) as Element
                    val url = res.textContent?.trim() ?: continue
                    val proto = res.getAttribute("protocolInfo")
                    val mime = proto.split(':').getOrNull(2).orEmpty().lowercase()
                    val size = res.getAttribute("size").toLongOrNull() ?: -1
                    val dur = res.getAttribute("duration").let { d -> d.split(':').takeIf { it.size == 3 }?.let { p ->
                        ((p[0].toLongOrNull() ?: 0) * 3600 + (p[1].toLongOrNull() ?: 0) * 60) * 1000 + ((p[2].toDoubleOrNull() ?: 0.0) * 1000).toLong() } } ?: 0L
                    // The Library shows playable files by their extension: a title without one gets the file's (from its address or kind).
                    val ext = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase().takeIf { it.length in 2..5 }
                        ?: extOf(mime)
                    val name = if (title.substringAfterLast('.', "").lowercase() == ext || ext.isEmpty()) title else "$title.$ext"
                    out += Entry(name, url, false, size, meta = "DLNA", title = title, artist = e.child("upnp:artist") ?: e.child("dc:creator") ?: "",
                        album = e.child("upnp:album") ?: "", durationMs = dur)
                }
            }
            start += returned
            if (returned <= 0 || start >= total) break
        }
        return out
    }

    private fun extOf(mime: String): String = when (mime) {
        "audio/mpeg", "audio/mp3" -> "mp3"; "audio/flac", "audio/x-flac" -> "flac"; "audio/mp4", "audio/x-m4a", "audio/aac" -> "m4a"
        "audio/wav", "audio/x-wav", "audio/l16" -> "wav"; "audio/ogg", "audio/x-ogg" -> "ogg"; "audio/x-ms-wma" -> "wma"
        "video/mp4" -> "mp4"; "video/x-matroska", "video/x-mkv" -> "mkv"; "video/x-msvideo", "video/avi" -> "avi"
        "video/mpeg" -> "mpg"; "video/x-ms-wmv" -> "wmv"; "video/quicktime" -> "mov"; "video/webm" -> "webm"; "video/mp2t" -> "ts"
        else -> ""
    }

    // ---------------------------------------------------------------- discovery

    /** Servers already logged as found during this app run (logged once, not on every LAN tab visit). */
    private val announced = java.util.Collections.synchronizedSet(HashSet<String>())

    /** Servers announced on the LAN: DLNA media servers (SSDP) and SMB servers (mDNS). Collects for a few seconds. */
    suspend fun discover(seconds: Long = 6): List<Entry> {
        val out = java.util.Collections.synchronizedList(ArrayList<Entry>())
        fun found(e: Entry) {
            if (out.none { it.uri == e.uri }) out += e
            if (announced.add(e.uri)) ServerLog.log(e.uri, "discover", e.meta, "", true, "Announced itself on the LAN as '${e.name}' (${e.uri})")
        }
        val ctx = App.instance
        val nsd = ctx.getSystemService(Context.NSD_SERVICE) as NsdManager
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                try {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(i: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(i: NsdServiceInfo) {
                            @Suppress("DEPRECATION") val h = i.host?.hostAddress ?: return
                            found(Entry(i.serviceName, "smb://$h/", true, meta = "SMB"))
                        }
                    })
                } catch (_: Exception) {}
            }
        }
        try { nsd.discoverServices("_smb._tcp", NsdManager.PROTOCOL_DNS_SD, listener) } catch (_: Exception) {}
        val nfsListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                try {
                    nsd.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(i: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(i: NsdServiceInfo) {
                            @Suppress("DEPRECATION") val h = i.host?.hostAddress ?: return
                            found(Entry(i.serviceName, "nfs://$h/", true, meta = "NFS"))
                        }
                    })
                } catch (_: Exception) {}
            }
        }
        try { nsd.discoverServices("_nfs._tcp", NsdManager.PROTOCOL_DNS_SD, nfsListener) } catch (_: Exception) {}
        try {
            withContext(Dispatchers.IO) { ssdp(seconds) { e -> found(e) } }
        } finally {
            try { nsd.stopServiceDiscovery(listener) } catch (_: Exception) {}
            try { nsd.stopServiceDiscovery(nfsListener) } catch (_: Exception) {}
        }
        return synchronized(out) { out.distinctBy { it.uri }.toList() }
    }

    /** SSDP: media servers answering an M-SEARCH (several sends, answers collected for [seconds]). */
    private fun ssdp(seconds: Long, found: (Entry) -> Unit) {
        val wifi = App.instance.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager
        val lock = try { wifi.createMulticastLock("prj007-ssdp").apply { setReferenceCounted(false); acquire() } } catch (_: Exception) { null }
        val seen = HashSet<String>()
        try {
            MulticastSocket(null as java.net.SocketAddress?).use { sock ->
                sock.reuseAddress = true
                sock.bind(java.net.InetSocketAddress(0))
                sock.soTimeout = 500
                val group = InetAddress.getByName("239.255.255.250")
                val msg = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\n" +
                    "ST: urn:schemas-upnp-org:device:MediaServer:1\r\n\r\n").toByteArray()
                val end = System.currentTimeMillis() + seconds * 1000
                var nextSend = 0L
                val buf = ByteArray(4096)
                while (System.currentTimeMillis() < end) {
                    if (System.currentTimeMillis() >= nextSend) {
                        try { sock.send(DatagramPacket(msg, msg.size, group, 1900)) } catch (_: Exception) {}
                        nextSend = System.currentTimeMillis() + 2_000
                    }
                    val p = DatagramPacket(buf, buf.size)
                    try { sock.receive(p) } catch (_: SocketTimeoutException) { continue }
                    val text = String(p.data, 0, p.length)
                    val loc = text.lineSequence().firstOrNull { it.startsWith("LOCATION:", true) }?.substringAfter(':')?.trim() ?: continue
                    if (!seen.add(loc)) continue
                    val name = try { xml(fetch(loc)).documentElement.child("friendlyName") } catch (_: Exception) { null } ?: (Uri.parse(loc).host ?: loc)
                    found(Entry(name, "upnp://" + loc.substringAfter("://"), true, meta = "DLNA"))
                }
            }
        } catch (_: Exception) {
        } finally { try { lock?.release() } catch (_: Exception) {} }
    }
}
