package app.prj007.player

import android.content.Context
import android.net.Uri
import app.prj007.player.ff.FfNative
import org.json.JSONObject

/**
 * A file's length, format and tags read by engine007's FFmpeg without playing it (2026-12-10, libVLC removed): the
 * queue lengths, the Library's tag reading of NAS files, format checks. Phone files by their file descriptor,
 * network files through the app's own SMB / SFTP bridges (the same addresses the player uses).
 */
object FfProbe {
    class Info(val durationMs: Long, val codec: String, val container: String, val rate: Int, val channels: Int, val bits: Int,
               val bitrate: Long, val video: Boolean, val width: Int, val height: Int, val hasCover: Boolean, val tags: Map<String, String>) {
        fun tag(vararg keys: String): String = keys.firstNotNullOfOrNull { k -> tags[k]?.trim()?.takeIf { it.isNotEmpty() } }.orEmpty()
    }

    /** Where FFmpeg reads [item] (null: content:// — opened by descriptor). */
    fun urlFor(item: PlayItem): String? {
        val u = item.uri
        return when {
            u.startsWith("content://") -> null
            u.startsWith("file://") -> Uri.parse(u).path
            u.startsWith("/") -> u
            u.startsWith("smb://") && app.prj007.sources.net.SftpAccess.viaSftp(item) != null -> {
                val sa = app.prj007.sources.net.SftpAccess; val s = sa.viaSftp(item)!!
                app.prj007.sources.net.Sftp.urlFor(sa.toSftp(s, u), sa.user(s), sa.pass(s))
            }
            u.startsWith("smb://") -> app.prj007.sources.net.SmbBridge.urlFor(app.prj007.sources.net.VpnLink.route(u), item.smbVersion.ifEmpty { "SMB2" }, item.user, item.password, item.domain)
            u.startsWith("sftp://") -> app.prj007.sources.net.Sftp.urlFor(item, fill = false)
            u.startsWith("plex://") -> app.prj007.sources.plex.Plex.streamUrl(u)
            u.startsWith("ftp://") -> ftpUrl(item)
            else -> app.prj007.sources.net.VpnLink.route(u)
        }
    }

    /** An ftp:// address with the item's log-in in it (FFmpeg reads FTP itself). */
    fun ftpUrl(item: PlayItem): String {
        val r = app.prj007.sources.net.VpnLink.route(item.uri)
        if (item.user.isEmpty() || r.substringAfter("://").substringBefore('/').contains('@')) return r
        return "ftp://" + Uri.encode(item.user) + ":" + Uri.encode(item.password) + "@" + r.substringAfter("://")
    }

    /** Reads [item]'s format and tags; null when it can't be opened. Blocks: call it off the screen's thread. */
    fun read(ctx: Context, item: PlayItem, coverTo: java.io.File? = null): Info? =
        if (item.uri.startsWith("content://")) readContent(ctx, item.uri, coverTo) else urlFor(item)?.let { readUrl(it, coverTo) }

    /** [coverTo]: the file's own cover picture written there (Info.hasCover). */
    fun readUrl(url: String, coverTo: java.io.File? = null): Info? = if (!FfNative.available()) null else
        try { parse(FfNative.probe(url, -1, coverTo?.absolutePath)) } catch (_: Throwable) { null }

    fun readContent(ctx: Context, uri: String, coverTo: java.io.File? = null): Info? {
        if (!FfNative.available()) return null
        return try {
            ctx.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { pfd -> parse(FfNative.probe(null, pfd.fd, coverTo?.absolutePath)) }
        } catch (_: Throwable) { null }
    }

    /** The embedded cover picture (JPEG / PNG bytes) of a file, or null. */
    fun cover(ctx: Context, item: PlayItem): ByteArray? = if (!FfNative.available()) null else try {
        if (item.uri.startsWith("content://")) ctx.contentResolver.openFileDescriptor(Uri.parse(item.uri), "r")?.use { FfNative.cover(null, it.fd) }
        else urlFor(item)?.let { FfNative.cover(it, -1) }
    } catch (_: Throwable) { null }

    private fun parse(json: String?): Info? {
        if (json == null) return null
        val o = JSONObject(json)
        val t = o.optJSONObject("tags")
        val tags = HashMap<String, String>()
        if (t != null) for (k in t.keys()) tags[k] = t.optString(k)
        return Info(o.optLong("durationMs", -1), o.optString("codec"), o.optString("container"), o.optInt("rate"), o.optInt("channels"),
            o.optInt("bits"), o.optLong("bitrate"), o.optInt("video") == 1, o.optInt("width"), o.optInt("height"), o.optInt("cover") == 1, tags)
    }
}
