package app.prj007.sources.media

import android.content.Context
import android.net.Uri
import app.prj007.data.Settings
import app.prj007.data.Source
import jcifs.smb.SmbFile
import jcifs.smb.SmbRandomAccessFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import app.prj007.sources.Net
import app.prj007.sources.ext
import app.prj007.sources.net.SmbProbe
import app.prj007.sources.net.VpnLink

data class SubResult(
    val fileId: Long,
    val release: String,
    val language: String,
    val format: String,
    val downloads: Int,
    val rating: Double,
    val hashMatch: Boolean,
    val hearingImpaired: Boolean,
) {
    val match: String get() = if (hashMatch) "Exact file" else "Title match"
}

/** OpenSubtitles "moviehash": file size + sum of the first and last 64 KiB as little-endian 64-bit words. */
object OsHash {
    private const val CHUNK = 65536

    private fun sum(bytes: ByteArray): Long {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var s = 0L
        while (bb.remaining() >= 8) s += bb.long
        return s
    }

    private fun fmt(size: Long, head: ByteArray, tail: ByteArray) =
        String.format("%016x", size + sum(head) + sum(tail))

    /** Works for content://, smb:// and http(s):// items; reads only 128 KiB, so it is quick over the network. */
    suspend fun compute(ctx: Context, uri0: String, source: Source?): Pair<String, Long>? = withContext(Dispatchers.IO) {
        // A Plex video (2026-12-10): read through the server's address, like a web file.
        val uri = if (uri0.startsWith("plex://")) app.prj007.sources.plex.Plex.streamUrl(uri0) ?: return@withContext null else uri0
        try {
            when {
                uri.startsWith("content://") || uri.startsWith("file://") -> {
                    ctx.contentResolver.openFileDescriptor(Uri.parse(uri), "r")?.use { pfd ->
                        val ch = FileInputStream(pfd.fileDescriptor).channel
                        val size = ch.size()
                        if (size < CHUNK * 2) return@withContext null
                        val head = ByteBuffer.allocate(CHUNK); ch.read(head, 0)
                        val tail = ByteBuffer.allocate(CHUNK); ch.read(tail, size - CHUNK)
                        fmt(size, head.array(), tail.array()) to size
                    }
                }
                uri.startsWith("smb://") -> {
                    val s = source ?: return@withContext null
                    val f = SmbFile(VpnLink.route(Uri.decode(uri)), SmbProbe.fileContext(s.smbVersion, s.user, s.password, s.domain))
                    SmbRandomAccessFile(f, "r").use { raf ->
                        val size = raf.length()
                        if (size < CHUNK * 2) return@withContext null
                        val head = ByteArray(CHUNK); raf.seek(0); raf.readFully(head)
                        val tail = ByteArray(CHUNK); raf.seek(size - CHUNK); raf.readFully(tail)
                        fmt(size, head, tail) to size
                    }
                }
                uri.startsWith("http://") || uri.startsWith("https://") -> {
                    fun range(from: Long, to: Long): Pair<ByteArray, Long>? {
                        val b = Request.Builder().url(uri).header("Range", "bytes=$from-$to").header("User-Agent", Net.UA)
                        if (source != null && source.user.isNotEmpty()) b.header("Authorization", okhttp3.Credentials.basic(source.user, source.password))
                        Net.http.newCall(b.build()).execute().use { r ->
                            if (r.code != 206) return null
                            val total = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: return null
                            return (r.body?.bytes() ?: return null) to total
                        }
                    }
                    val (head, size) = range(0, CHUNK - 1L) ?: return@withContext null
                    val (tail, _) = range(size - CHUNK, size - 1) ?: return@withContext null
                    fmt(size, head, tail) to size
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }
}

/** Guesses "Title" and year from a release-style file name. */
fun guessTitle(fileName: String): Pair<String, String> {
    val base = fileName.substringAfterLast('/').substringBeforeLast('.')
    val clean = base.replace(Regex("[._]+"), " ").trim()
    val year = Regex("""\b(19\d\d|20\d\d)\b""").find(clean)
    val stop = Regex("""\b(2160p|1080p|720p|480p|bluray|blu ray|web ?dl|webrip|hdtv|x264|x265|h264|h265|hevc|dvdrip|remux|s\d\de\d\d)\b""", RegexOption.IGNORE_CASE).find(clean)
    val cut = listOfNotNull(year?.range?.first, stop?.range?.first).minOrNull() ?: clean.length
    return clean.substring(0, cut).trim().trimEnd('(', '[', '-').trim() to (year?.value ?: "")
}

/**
 * OpenSubtitles.com REST API. Needs the user's own API key; downloads need their (free) account.
 * 2026-12-18 (request 363, "download is returning now 403"): every exchange written to the "opensubtitles" debugging
 * log (endpoint, answer code, the server's own message — never the key, password or token), so failures land in
 * Collect error logs; the sign-in is shared by every window and kept until refused; requests go to the address the
 * sign-in names (base_url — VIP accounts are sent elsewhere); a download refused (401 / 403) signs in again once and
 * retries; the file itself is fetched with the app's name (a plain library name is refused by their CDN) and checked.
 */
class OpenSubtitles(private val settings: Settings) {
    private companion object Shared {
        const val API = "https://api.opensubtitles.com/api/v1"
        /** One sign-in for the whole app: token and the address it gave, for this user and key. */
        @Volatile var token = ""; @Volatile var tokenFor = ""; @Volatile var base = API
        const val LOG = "opensubtitles"
    }
    private fun ua() = "prj007 v" + try { app.prj007.App.VERSION } catch (_: Throwable) { "0.19" }
    private fun req(url: String) = Request.Builder().url(url)
        .header("Api-Key", settings.osApiKey).header("User-Agent", ua())
        .header("Accept", "application/json")
    private fun log(action: String, ok: Boolean, msg: String) {
        try { app.prj007.data.ServerLog.log(LOG, action, "HTTPS", settings.osUser, ok, msg) } catch (_: Exception) {}
    }
    /** The server's own words for a refusal ("message" / "errors"), short. */
    private fun why(code: Int, txt: String): String {
        val o = try { JSONObject(txt) } catch (_: Exception) { null }
        val m = o?.optString("message").orEmpty().ifEmpty { o?.optJSONArray("errors")?.optString(0).orEmpty() }
            .ifEmpty { txt.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(160) }
        val hint = when (code) {
            401 -> " — sign-in refused: check the username / password (opensubtitles.com account, not .org)"
            403 -> " — refused: check the API key (opensubtitles.com → API consumers) and the account; too many requests can also do it"
            406 -> " — the account's daily download limit is reached"
            429 -> " — too many requests: wait a little"
            else -> ""
        }
        return "OpenSubtitles answered $code" + (if (m.isNotEmpty()) ": $m" else "") + hint
    }

    val configured: Boolean get() = settings.osApiKey.isNotBlank()

    suspend fun search(hash: String?, query: String, year: String, languages: List<String>): Result<List<SubResult>> =
        withContext(Dispatchers.IO) {
            if (!configured) return@withContext Result.failure(Exception("Add your OpenSubtitles API key in Settings"))
            try {
                val q = Uri.parse("$API/subtitles").buildUpon()
                if (!hash.isNullOrEmpty()) q.appendQueryParameter("moviehash", hash)
                if (query.isNotBlank()) q.appendQueryParameter("query", query.lowercase())
                if (year.isNotBlank()) q.appendQueryParameter("year", year)
                q.appendQueryParameter("languages", languages.joinToString(",") { it.lowercase() }.ifEmpty { "en" })
                Net.http.newCall(req(q.build().toString()).get().build()).execute().use { r ->
                    val txt = r.body?.string() ?: ""
                    if (!r.isSuccessful) { val w = why(r.code, txt); log("search", false, "\"$query\" ${if (hash.isNullOrEmpty()) "" else "(by fingerprint) "}: $w"); return@withContext Result.failure(Exception(w)) }
                    val data = JSONObject(txt.ifEmpty { "{}" }).optJSONArray("data") ?: return@withContext Result.success(emptyList())
                    val list = (0 until data.length()).mapNotNull { i ->
                        val a = data.getJSONObject(i).optJSONObject("attributes") ?: return@mapNotNull null
                        val f = a.optJSONArray("files")?.optJSONObject(0) ?: return@mapNotNull null
                        SubResult(
                            fileId = f.optLong("file_id"),
                            release = a.optString("release").ifEmpty { f.optString("file_name") },
                            language = a.optString("language"),
                            format = f.optString("file_name").ext().ifEmpty { "srt" }.uppercase(),
                            downloads = a.optInt("download_count"),
                            rating = a.optDouble("ratings", 0.0),
                            hashMatch = a.optBoolean("moviehash_match"),
                            hearingImpaired = a.optBoolean("hearing_impaired"),
                        )
                    }
                    log("search", true, "\"$query\" ${if (hash.isNullOrEmpty()) "" else "(by fingerprint) "}${languages.joinToString(",")}: ${list.size} found")
                    Result.success(list.sortedWith(compareByDescending<SubResult> { it.hashMatch }.thenByDescending { it.downloads }))
                }
            } catch (e: Exception) {
                log("search", false, "\"$query\": ${e.message ?: e.javaClass.simpleName}")
                Result.failure(e)
            }
        }

    /** Signs in (or reuses the sign-in kept for this user and key); null with [err] set when refused. */
    private fun login(fresh: Boolean, err: StringBuilder): String? {
        val who = settings.osUser + "|" + settings.osApiKey.hashCode()
        if (!fresh && token.isNotEmpty() && tokenFor == who) return token
        token = ""; base = API
        if (settings.osUser.isBlank()) { err.append("Add your OpenSubtitles username and password in Settings"); return null }
        val body = JSONObject().put("username", settings.osUser).put("password", settings.osPassword).toString()
        Net.http.newCall(req("$API/login").post(body.toRequestBody("application/json".toMediaType())).build()).execute().use { r ->
            val txt = r.body?.string() ?: ""
            if (!r.isSuccessful) { val w = why(r.code, txt); log("login", false, w); err.append(w); return null }
            val o = JSONObject(txt.ifEmpty { "{}" })
            token = o.optString("token"); tokenFor = who
            // The address to use from now on (VIP accounts: vip-api…).
            o.optString("base_url").trim().trimEnd('/').takeIf { it.isNotEmpty() }?.let { b ->
                base = (if (b.startsWith("http")) b else "https://$b").let { if (it.endsWith("/api/v1")) it else "$it/api/v1" }
            }
            val u = o.optJSONObject("user")
            log("login", true, "signed in" + (u?.let { " · downloads left today ${it.optInt("remaining_downloads", -1)} of ${it.optInt("allowed_downloads", -1)}" + (if (it.optBoolean("vip")) " · VIP" else "") } ?: "") +
                (if (base != API) " · server $base" else ""))
            if (token.isEmpty()) err.append("OpenSubtitles gave no sign-in")
            return token.ifEmpty { null }
        }
    }

    /** Downloads one subtitle; returns its bytes and its own file extension (srt, ass, …). */
    suspend fun download(res: SubResult): Result<Pair<ByteArray, String>> = withContext(Dispatchers.IO) {
        try {
            val body = JSONObject().put("file_id", res.fileId).toString()
            var fileName = ""
            var link = ""
            for (attempt in 0..1) {
                val err = StringBuilder()
                val t = login(fresh = attempt > 0, err = err) ?: return@withContext Result.failure(Exception(err.toString()))
                val again = Net.http.newCall(
                    req("$base/download").header("Authorization", "Bearer $t")
                        .post(body.toRequestBody("application/json".toMediaType())).build()
                ).execute().use { r ->
                    val txt = r.body?.string() ?: ""
                    if (!r.isSuccessful) {
                        val w = why(r.code, txt)
                        log("download", false, "\"${res.release}\" (file ${res.fileId})${if (attempt > 0) " after signing in again" else ""}: $w")
                        // A kept sign-in that expired or was dropped: once more with a new one.
                        if ((r.code == 401 || r.code == 403) && attempt == 0) return@use true
                        return@withContext Result.failure(Exception(w))
                    }
                    val o = JSONObject(txt)
                    fileName = o.optString("file_name")
                    link = o.optString("link")
                    log("download", true, "\"${res.release}\" (file ${res.fileId}) · downloads left today ${o.optInt("remaining", -1)}")
                    false
                }
                if (!again) break
            }
            if (link.isEmpty()) return@withContext Result.failure(Exception("OpenSubtitles gave no download link"))
            val bytes = Net.http.newCall(Request.Builder().url(link).header("User-Agent", ua()).build()).execute().use { r ->
                if (!r.isSuccessful) {
                    val w = "The subtitle file was refused (${r.code}) by OpenSubtitles' download server"
                    log("file", false, "\"${res.release}\": $w")
                    return@withContext Result.failure(Exception(w))
                }
                r.body?.bytes() ?: ByteArray(0)
            }
            if (bytes.isEmpty()) return@withContext Result.failure(Exception("The subtitle file came empty"))
            val ext = fileName.ext().ifEmpty { res.format.lowercase() }.ifEmpty { "srt" }
            Result.success(bytes to ext)
        } catch (e: Exception) {
            log("download", false, "\"${res.release}\": ${e.message ?: e.javaClass.simpleName}")
            Result.failure(e)
        }
    }
}
