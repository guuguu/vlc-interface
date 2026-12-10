package app.prj007.sources.net

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import app.prj007.sources.Entry
import org.json.JSONArray
import java.io.IOException

/**
 * NFS inside engine007 (2026-12-10, "create nfs capabilities inside engine007"): libnfs (native, nfs007.c in libff007)
 * lists a server's exports and folders, and reads nfs:// files for Media3 ([NfsDataSource]) and FFmpeg (its own I/O).
 * Addresses: nfs://server/export/folder/file — NFS v3 by default; options as libnfs takes them (?version=4, ?uid=, ?gid=).
 */
object Nfs {
    val available: Boolean get() = app.prj007.player.ff.FfNative.available() && try { nError(); true } catch (_: Throwable) { false }

    @JvmStatic external fun nError(): String
    @JvmStatic external fun nOpen(url: String): Long
    @JvmStatic external fun nSize(h: Long): Long
    @JvmStatic external fun nRead(h: Long, pos: Long, buf: ByteArray, off: Int, len: Int): Int
    @JvmStatic external fun nClose(h: Long)
    @JvmStatic external fun nList(url: String): String?

    /** The entries of an NFS folder (the server's exports at nfs://server/). Blocks: call it off the screen's thread. */
    fun list(uri: String): Result<List<Entry>> {
        if (!available) return Result.failure(Exception("NFS isn't in this build"))
        val routed = VpnLink.route(uri)
        val json = try { nList(routed) } catch (t: Throwable) { return Result.failure(Exception("NFS: ${t.message}")) }
            ?: return Result.failure(Exception(nError().ifEmpty { "The NFS server didn't answer" }))
        val a = JSONArray(json)
        val base = uri.trimEnd('/')
        val root = Uri.parse(uri).path.isNullOrEmpty() || Uri.parse(uri).path == "/"
        val out = ArrayList<Entry>(a.length())
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val dir = o.optInt("dir") == 1
            val name = o.optString("name")
            // Exports come as full paths (/volume1/music): the address keeps them whole, the name shows their last part.
            val path = if (root) name.trim('/').split('/').joinToString("/") { Uri.encode(it) } else Uri.encode(name)
            val shown = if (root) name.trimEnd('/').substringAfterLast('/').ifEmpty { name } else name
            out += Entry(shown, "$base/$path" + if (dir) "/" else "", dir, if (dir) -1 else o.optLong("size", -1), meta = if (root) "NFS export $name" else "")
        }
        return Result.success(out)
    }
}

/** Media3 reads nfs:// files through libnfs (engine007, 2026-12-10). */
@UnstableApi
class NfsDataSource : BaseDataSource(true) {
    private var h = 0L
    private var uri: Uri? = null
    private var pos = 0L
    private var end = -1L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        uri = dataSpec.uri
        h = Nfs.nOpen(VpnLink.route(dataSpec.uri.toString()))
        if (h == 0L) throw IOException(Nfs.nError().ifEmpty { "NFS: couldn't open the file" })
        val size = Nfs.nSize(h)
        pos = dataSpec.position
        end = if (dataSpec.length != C.LENGTH_UNSET.toLong()) pos + dataSpec.length else if (size > 0) size else -1L
        if (size in 1 until pos) throw IOException("NFS: position past the end of the file")
        opened = true
        transferStarted(dataSpec)
        return if (end >= 0) end - pos else C.LENGTH_UNSET.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val want = if (end >= 0) minOf(length.toLong(), end - pos).toInt() else length
        if (want <= 0) return C.RESULT_END_OF_INPUT
        val n = Nfs.nRead(h, pos, buffer, offset, minOf(want, 1 shl 20))
        if (n < 0) throw IOException(Nfs.nError().ifEmpty { "NFS read failed ($n)" })
        if (n == 0) return C.RESULT_END_OF_INPUT
        pos += n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        if (h != 0L) { Nfs.nClose(h); h = 0L }
        uri = null
        if (opened) { opened = false; transferEnded() }
    }
}
