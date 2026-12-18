package app.prj007.sources.media

import android.content.Context
import android.net.Uri
import app.prj007.App
import app.prj007.data.Source
import app.prj007.player.PlayItem
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import app.prj007.sources.Browse
import app.prj007.sources.Net
import app.prj007.sources.net.SmbProbe
import app.prj007.sources.net.VpnLink
import app.prj007.sources.SUB_EXT
import app.prj007.sources.Urls
import app.prj007.sources.VIDEO_EXT
import app.prj007.sources.ext
import app.prj007.sources.library.NasWriter

/** A subtitle file in use: a local working copy, plus where it lives next to the video (if the app can write there). */
data class SubRef(val local: File, val source: Source?, val remoteFolder: String, val remoteName: String) {
    val isRemote: Boolean get() = source != null && remoteFolder.isNotEmpty()
}

/**
 * Subtitle files next to videos: naming (video name + the subtitle's own extension), overwrite checks,
 * and writing sync corrections into the file itself (with an in-app undo copy).
 */
object SubtitleFiles {
    private val refs = HashMap<String, SubRef>()

    private fun dir(ctx: Context, name: String) = File(ctx.filesDir, name).apply { mkdirs() }
    private fun hash(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    /** "Movie.2010.1080p.mkv" + "srt" → "Movie.2010.1080p.srt" (no language code). */
    fun nameFor(item: PlayItem, ext: String): String {
        // A Plex video (2026-12-10): its own file name (its address ends in "file.mkv?rk=…").
        val last = if (item.uri.startsWith("plex://")) item.fileName else Uri.decode(item.uri.trimEnd('/').substringAfterLast('/'))
        val base = last.substringBeforeLast('.').ifEmpty { item.title.substringBeforeLast('.') }
        return "$base.${ext.lowercase()}"
    }

    fun remember(item: PlayItem, ref: SubRef) { refs[item.uri] = ref }

    /**
     * The video is gone: the app's own copies of its downloaded subtitles go too (working and undo copies).
     * Subtitle files on the NAS are left alone; [written] only helps find the undo copies.
     */
    suspend fun forgetVideo(ctx: Context, uri: String, written: List<Triple<String, String, String>>, downloaded: List<String>) = withContext(Dispatchers.IO) {
        refs.remove(uri)
        // Only on the phone, and only the subtitles the app downloaded (OpenSubtitles): their copies in the app and
        // their undo copies. Copies of subtitles found next to a video are left alone.
        val d = File(ctx.filesDir, "subtitles/" + hash(uri))
        val undo = File(ctx.filesDir, "subtitles-undo")
        downloaded.forEach { name ->
            val f = File(d, name)
            (written.map { it.second } + "").forEach { fo -> File(undo, hash(fo + f.name + f.path) + ".orig").delete() }
            f.delete()
        }
        if (d.list()?.isEmpty() == true) d.delete()
        // Subtitle files on the NAS are never deleted (user rule): only the app's own copies go.
    }
    fun current(item: PlayItem): SubRef? = refs[item.uri]

    private fun sourceOf(item: PlayItem): Source? = App.instance.store.current.sources.firstOrNull { it.id == item.sourceId }

    /** Where a subtitle for this video would be written, if the app can write there. */
    fun target(item: PlayItem): Pair<Source, String>? {
        val src = sourceOf(item) ?: return null
        if (!NasWriter.canWrite(src)) return null
        if (!(item.uri.startsWith("smb://") || item.uri.startsWith("http"))) return null
        return src to Urls.parent(item.uri)
    }

    /**
     * A name for a downloaded subtitle that's free next to the video (2026-11-21 16:33): the video's name, else with the
     * language ("Movie.es.srt"), else numbered ("Movie.es.2.srt" …) — an existing subtitle is never overwritten.
     */
    suspend fun freeName(item: PlayItem, ext: String, lang: String): String {
        val first = nameFor(item, ext)
        if (!existsNextToVideo(item, first)) return first
        val base = first.substringBeforeLast('.'); val e = ext.lowercase(); val l = lang.lowercase().ifEmpty { "sub" }
        if (!existsNextToVideo(item, "$base.$l.$e")) return "$base.$l.$e"
        for (n in 2..20) if (!existsNextToVideo(item, "$base.$l.$n.$e")) return "$base.$l.$n.$e"
        return "$base.$l.${System.currentTimeMillis() / 1000}.$e"
    }

    suspend fun existsNextToVideo(item: PlayItem, name: String): Boolean {
        val (src, folder) = target(item) ?: return false
        return NasWriter.exists(src, folder, name)
    }

    /** Saves a downloaded subtitle under the video's name, next to the video when possible, always with a local working copy. */
    suspend fun saveDownloaded(ctx: Context, item: PlayItem, bytes: ByteArray, ext: String, name0: String? = null): Pair<SubRef, String> = withContext(Dispatchers.IO) {
        val name = name0 ?: nameFor(item, ext)
        val local = File(dir(ctx, "subtitles/" + hash(item.uri)), name)
        local.writeBytes(bytes)
        // Remembered as downloaded by the app (OpenSubtitles): only these are deleted when the video is gone.
        app.prj007.player.VideoAuto.addDownloaded(item.uri, name)
        val t = target(item)
        val where = if (t != null) {
            val r = NasWriter.write(t.first, t.second, name, bytes, "subtitle")
            // Remembered with the video, so it's deleted together with the video's data when the video is gone.
            if (r.isSuccess) app.prj007.player.VideoAuto.addSub(item.uri, t.first.id, t.second, name)
            r.fold({ "Saved next to the video as $name" }, { "Kept in the app as $name (${it.message})" })
        } else "Kept in the app as $name"
        val ref = SubRef(local, t?.first, t?.second ?: "", name)
        refs[item.uri] = ref
        ref to where
    }

    /** Looks for a same-name subtitle next to a network video and makes a local working copy of it (the one to switch on). */
    suspend fun findSidecar(ctx: Context, item: PlayItem): SubRef? = findSidecars(ctx, item).firstOrNull()

    /**
     * Every subtitle next to a network video named after it (14:10: "Episode 15.en.srt" and "Episode 15.en.2.srt" weren't
     * found — only the exact "Episode 15.srt" was): the video's name, then optionally a language code and a number or a
     * tag ("Movie.srt", "Movie.en.srt", "Movie.en.2.srt", "Movie.es.forced.srt", "Movie.English.srt"). First the one in
     * the first preferred language (Settings → Video → Subtitles), then the other preferred ones, then the rest; the
     * first is switched on, the others are offered in Subs/Change.
     */
    private val sideRefs = HashMap<String, List<SubRef>>()
    suspend fun findSidecars(ctx: Context, item: PlayItem): List<SubRef> = withContext(Dispatchers.IO) {
        sideRefs[item.uri]?.let { return@withContext it }
        if (item.uri.startsWith("plex://")) return@withContext plexSidecars(ctx, item)
        val src = sourceOf(item) ?: return@withContext emptyList()
        if (!(item.uri.startsWith("smb://") || item.uri.startsWith("http"))) return@withContext emptyList()
        val folder = Urls.parent(item.uri)
        val base = Uri.decode(item.uri.substringAfterLast('/')).substringBeforeLast('.')
        val list = Browse.listAll(src, folder).getOrNull() ?: return@withContext emptyList()
        val langs = app.prj007.App.instance.store.current.settings.subLangs.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        fun middle(n: String) = Uri.decode(n).substringBeforeLast('.').let { s -> if (s.equals(base, true)) "" else s.substring(base.length).trimStart('.', '_', '-', ' ').lowercase() }
        fun rank(n: String): Int {
            val tag = middle(n).split('.', '_', '-', ' ').firstOrNull().orEmpty()
            val i = langs.indexOfFirst { l -> tag == l || tag.startsWith(l) || (l.length == 2 && langName(l)?.let { tag.startsWith(it) } == true) }
            return if (i >= 0) i else if (tag.isEmpty()) langs.size else langs.size + 1
        }
        val subs = list.filter { e ->
            !e.isDir && e.name.ext() in setOf("srt", "ass", "ssa", "vtt") && Uri.decode(e.name).let { n ->
                n.substringBeforeLast('.').equals(base, true) || (n.startsWith(base, true) && n.length > base.length && n[base.length] in ".-_ ")
            }
        }.sortedWith(compareBy({ rank(it.name) }, { Uri.decode(it.name).length }, { Uri.decode(it.name) })).take(6)
        val out = subs.mapNotNull { sub ->
            val bytes = read(src, sub.uri) ?: return@mapNotNull null
            val name = Uri.decode(sub.name)
            val local = File(dir(ctx, "subtitles/" + hash(item.uri)), name).apply { writeBytes(bytes) }
            SubRef(local, src, folder, name)
        }
        out.firstOrNull()?.let { refs[item.uri] = it }
        sideRefs[item.uri] = out
        out
    }

    /**
     * A Plex video's own subtitle files (2026-12-10 11:52, "use the subtitles engine side on plex too"): the separate
     * subtitle files Plex has for it (next to the video on the server, or added in Plex), read through the server and
     * used like the files next to a NAS video — preferred language first and switched on, the others as choices; a
     * working copy in the app, so the timing correction (sync) is written into it. Subtitles inside the video file
     * itself show as the video's own tracks, as for any video.
     */
    private suspend fun plexSidecars(ctx: Context, item: PlayItem): List<SubRef> {
        val subs = app.prj007.sources.plex.Plex.externalSubtitles(app.prj007.sources.plex.Plex.ratingKey(item.uri))
        val langs = app.prj007.App.instance.store.current.settings.subLangs.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        fun two(code: String): String = code.lowercase().let { c ->
            if (c.length != 3) c.take(2) else java.util.Locale.getISOLanguages().firstOrNull { l -> try { java.util.Locale(l).isO3Language == c } catch (_: Exception) { false } } ?: c
        }
        fun rank(s: app.prj007.sources.plex.Plex.SubStream): Int {
            val i = langs.indexOfFirst { l -> two(s.lang) == l.take(2) }
            return (if (i >= 0) i else langs.size) * 2 + (if (s.forced) 1 else 0)
        }
        val base = nameFor(item, "x").substringBeforeLast('.')
        val used = HashSet<String>()
        val out = subs.sortedBy { rank(it) }.take(6).mapNotNull { s ->
            val bytes = app.prj007.sources.plex.Plex.download(s.key) ?: return@mapNotNull null
            var name = "$base.${two(s.lang).ifEmpty { "sub" }}${if (s.forced) ".forced" else ""}.${s.ext}"
            var n = 2
            while (!used.add(name)) name = "$base.${two(s.lang).ifEmpty { "sub" }}.${n++}.${s.ext}"
            val local = File(dir(ctx, "subtitles/" + hash(item.uri)), name).apply { writeBytes(bytes) }
            SubRef(local, null, "", name)
        }
        app.prj007.sources.plex.Plex.dlog("subs", true, "Plex subtitle files for ${item.title}: ${subs.size} found, ${out.size} read" +
            (if (out.isNotEmpty()) " (" + out.joinToString { it.remoteName } + ")" else ""), everyMs = 0)
        out.firstOrNull()?.let { refs[item.uri] = it }
        sideRefs[item.uri] = out
        return out
    }

    /** "en" → "english", "es" → "spanish" … for files tagged with the language's name. */
    private fun langName(code: String): String? = try {
        java.util.Locale(code).getDisplayLanguage(java.util.Locale.ENGLISH).lowercase().takeIf { it.isNotEmpty() && it != code }
    } catch (_: Exception) { null }

    /**
     * Subtitles one folder level down and in season archives (2026-11-21 21:11 / 21:16), e.g. "Movie/Subs/2_English.srt"
     * or "Show/Subs/Show.S02E05.srt" or "Show/Show.S02.subs.zip". Only files that can really be told to belong to the
     * playing video are offered:
     *  - a file named like the video (its name starts with the video's name), or carrying the same episode code
     *    (S02E05, 2x05, same series or no series name);
     *  - any subtitle file in a subfolder named after the video, or in a subtitle folder (Subs, Subtitles …) when the
     *    video's folder holds only this one video (a film folder); with several videos there (a season), bulk subtitles
     *    aren't offered unless named as above;
     *  - .zip archives whose name has this video's season (S02, Season 2), in the video's folder or one level down:
     *    the entries for this episode (episode code) — a whole season's subtitles in one archive.
     * At most 12 subfolders, 24 files (500 KB each), archives up to 20 MB. Copied into the app.
     * Network videos (SMB / web) and phone videos with a real file path.
     */
    private val subRefs = HashMap<String, List<SubRef>>()
    private val SUB_EXT = setOf("srt", "ass", "ssa", "vtt", "sub")
    private val VIDEO_EXT = setOf("mkv", "mp4", "avi", "mov", "m4v", "wmv", "ts", "m2ts", "mts", "mpg", "mpeg", "webm", "flv", "vob", "3gp", "divx", "ogv")
    private val SUB_DIR = Regex("""(?i)^(subs?|subtitles?|subtitulos?|sottotitoli|untertitel|legendas?|sous[- ]?titres?|subtitrari)$""")

    private val NORM_SEP = Regex("""[\s._\-]+""")
    private fun norm(x: String) = x.lowercase().replace(NORM_SEP, " ").trim()

    /** The season in an archive's name: S02 / s2 / Season 2 / Temporada 2 / Staffel 2 / Saison 2 / Stagione 2. */
    fun seasonOf(name: String): Int? {
        val n = Uri.decode(name).substringBeforeLast('.')
        Regex("""(?i)(?:^|[^a-z0-9])s(\d{1,2})(?:[^0-9e]|$)""").find(n)?.let { return it.groupValues[1].toInt() }
        Regex("""(?i)(?:season|temporada|staffel|saison|stagione|sezon)[\s._-]*(\d{1,2})""").find(n)?.let { return it.groupValues[1].toInt() }
        return null
    }

    suspend fun findInSubfolders(ctx: Context, item: PlayItem, phonePath: String?): List<SubRef> = withContext(Dispatchers.IO) {
        subRefs[item.uri]?.let { return@withContext it }
        val vName = Uri.decode(item.uri.substringAfterLast('/'))
        val base = vName.substringBeforeLast('.')
        val nb = norm(base)
        val ep = app.prj007.player.Episodes.parse(vName)
        /** The file belongs to this video by its name: same name start, or the same episode (series matching or absent). */
        fun named(file: String): Boolean {
            val f = Uri.decode(file)
            if (norm(f.substringBeforeLast('.')).startsWith(nb)) return true
            if (ep == null) return false
            val e = app.prj007.player.Episodes.parse(f) ?: return false
            return e.season == ep.season && e.episode == ep.episode && (e.series.isEmpty() || e.series == ep.series || ep.series.contains(e.series) || e.series.contains(ep.series))
        }
        val out = ArrayList<SubRef>()
        val store = dir(ctx, "subtitles/" + hash(item.uri) + "/sub")
        fun keep(fileName: String, bytes: ByteArray, from: String, src: Source?, remoteFolder: String, remoteName: String) {
            if (out.size >= 24 || bytes.size > 500_000) return
            val local = File(store, ("$from - $fileName").replace('/', '_')).apply { writeBytes(bytes) }
            out += SubRef(local, src, remoteFolder, remoteName)
        }
        /** This episode's subtitles out of a season archive. */
        fun fromZip(zipName: String, bytes: ByteArray) {
            if (ep == null) return
            try {
                java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { z ->
                    var e = z.nextEntry
                    while (e != null && out.size < 24) {
                        val en = e.name.substringAfterLast('/')
                        if (!e.isDirectory && en.ext() in SUB_EXT && named(en)) keep(en, z.readBytes(), Uri.decode(zipName).substringBeforeLast('.'), null, "", en)
                        e = z.nextEntry
                    }
                }
            } catch (_: Exception) {}
        }
        fun seasonZip(name: String) = ep != null && name.ext() == "zip" && (seasonOf(name) == ep.season || named(name))
        try {
            val src = sourceOf(item)
            if (src != null && (item.uri.startsWith("smb://") || item.uri.startsWith("http"))) {
                val list = Browse.listAll(src, Urls.parent(item.uri), "subtitles").getOrNull() ?: emptyList()
                val oneVideo = list.count { !it.isDir && it.name.ext() in VIDEO_EXT } <= 1
                // Next to the video: this episode's file under another name (the exact same name is the sidecar), season archives.
                for (f in list.filter { !it.isDir }) {
                    val fn = Uri.decode(f.name)
                    if (fn.ext() in SUB_EXT && fn.substringBeforeLast('.') != base && ep != null && named(fn)) read(src, f.uri)?.let { keep(fn, it, "here", src, Urls.parent(item.uri), fn) }
                    else if (seasonZip(fn) && (f.size <= 0 || f.size <= 20_000_000)) read(src, f.uri)?.let { fromZip(fn, it) }
                }
                for (d in list.filter { it.isDir }.take(12)) {
                    if (out.size >= 24) break
                    val dn = Uri.decode(d.name).trimEnd('/')
                    val all = norm(dn) == nb || (SUB_DIR.matches(dn) && oneVideo)
                    val files = Browse.listAll(src, d.uri, "subtitles").getOrNull() ?: continue
                    for (f in files.filter { !it.isDir }) {
                        if (out.size >= 24) break
                        val fn = Uri.decode(f.name)
                        if (fn.ext() in SUB_EXT && (all || named(fn)) && (f.size <= 0 || f.size <= 500_000)) read(src, f.uri)?.let { keep(fn, it, dn, src, d.uri, fn) }
                        else if (seasonZip(fn) && (f.size <= 0 || f.size <= 20_000_000)) read(src, f.uri)?.let { fromZip(fn, it) }
                    }
                }
            } else if (phonePath != null) {
                val folder = File(phonePath).parentFile
                val list = folder?.listFiles()?.toList() ?: emptyList()
                val oneVideo = list.count { it.isFile && it.name.ext() in VIDEO_EXT } <= 1
                for (f in list.filter { it.isFile }) {
                    // Same-folder files with this video's name are found by libVLC itself; other names with this episode's code are added.
                    if (f.name.ext() in SUB_EXT && ep != null && !norm(f.name.substringBeforeLast('.')).contains(nb) && named(f.name) && f.length() <= 500_000) out += SubRef(f, null, "", f.name)
                    else if (seasonZip(f.name) && f.length() <= 20_000_000) fromZip(f.name, f.readBytes())
                }
                for (d in list.filter { it.isDirectory }.take(12)) {
                    val all = norm(d.name) == nb || (SUB_DIR.matches(d.name) && oneVideo)
                    d.listFiles()?.filter { it.isFile }?.forEach { f ->
                        if (out.size >= 24) return@forEach
                        // libVLC already loads files in Subs / Subtitles whose name contains the video's: not added twice.
                        if (f.name.ext() in SUB_EXT && (all || named(f.name)) && f.length() <= 500_000 &&
                            !(SUB_DIR.matches(d.name) && norm(f.name.substringBeforeLast('.')).contains(nb))) out += SubRef(f, null, "", f.name)
                        else if (seasonZip(f.name) && f.length() <= 20_000_000) fromZip(f.name, f.readBytes())
                    }
                }
            }
        } catch (_: Exception) {}
        out.also { subRefs[item.uri] = it }
    }

    // ---------- in-app subtitle browser (2026-11-21 21:17): the movie's folder, without Android's file picker ----------

    /** The file name belongs to this video: same name start, or the same episode code (series matching or absent). */
    fun belongs(item: PlayItem, file: String): Boolean {
        val vName = Uri.decode(item.uri.substringAfterLast('/'))
        val nb = norm(vName.substringBeforeLast('.'))
        val f = Uri.decode(file)
        if (norm(f.substringBeforeLast('.')).startsWith(nb)) return true
        val ep = app.prj007.player.Episodes.parse(vName) ?: return false
        val e = app.prj007.player.Episodes.parse(f) ?: return false
        return e.season == ep.season && e.episode == ep.episode && (e.series.isEmpty() || e.series == ep.series || ep.series.contains(e.series) || e.series.contains(ep.series))
    }

    fun isSub(name: String) = name.ext() in SUB_EXT

    /**
     * Where a subtitle was picked by hand in this app run (request 369, 2026-12-18 20:05: "when I load the first subtitle in
     * the current viewing session I want prj007 on the next item to identify the subtitle associated in the same path,
     * load it and run auto sync"): its folder, the archive it came out of (a season pack) and the file's own name.
     */
    class Pick(val src: Source?, val folder: String, val zip: BEntry?, val name: String)
    @Volatile var sessionPick: Pick? = null

    /** How alike two subtitle names are beyond the episode (language, release): shared words. */
    private fun alike(a: String, b: String): Int {
        val wa = norm(Uri.decode(a).substringBeforeLast('.')).split(' ').toSet()
        return norm(Uri.decode(b).substringBeforeLast('.')).split(' ').count { it.isNotEmpty() && it in wa }
    }

    /**
     * This episode's subtitle from where the last one was picked by hand (369): the same archive first, then that
     * folder's files, then its other season archives — the one named most like the file picked (same language,
     * same release). Only for episodes (a name with S01E02 / 1x02); null when nothing there belongs to it.
     */
    suspend fun fromSessionPick(ctx: Context, item: PlayItem): File? {
        val p = sessionPick ?: return null
        val vName = Uri.decode(item.uri.substringAfterLast('/'))
        val vep = app.prj007.player.Episodes.parse(vName)
        // The season (2026-12-18 20:52: "Episode 22 - Near Dick Experience.mkv" in "Season 4" — no season in the name):
        // from the name when it says it (S04E22 / 4x22), else the video's folders, else the subtitle picked / its archive.
        val named = Regex("""(?i)s\d{1,2}[\s._-]*e\d|\d{1,2}x\d""").containsMatchIn(vName)
        val season = if (named) vep?.season else
            Uri.decode(item.uri).split('/').dropLast(1).takeLast(3).reversed().firstNotNullOfOrNull { seasonOf(it) }
                ?: app.prj007.player.Episodes.parse(p.name)?.takeIf { Regex("""(?i)s\d{1,2}[\s._-]*e\d""").containsMatchIn(p.name) }?.season
                ?: p.zip?.let { seasonOf(it.name) } ?: seasonOf(p.folder.trimEnd('/').substringAfterLast('/'))
        val epNo = vep?.episode
        // The episode's own title words ("near dick experience"), to match "S04E22 Near Dick Experience.srt" too.
        val stop = setOf("episode", "ep", "the", "and", "season", "part", "pt")
        fun words(n: String) = norm(Uri.decode(n).substringBeforeLast('.')).split(' ').filter { it.length >= 3 && it !in stop && it.any { c -> c.isLetter() } }.toSet()
        val tw = words(vName)
        fun score(n: String): Int {
            if (belongs(item, n)) return 1000 + alike(p.name, n)
            var sc = 0
            val e = app.prj007.player.Episodes.parse(n)
            if (e != null && epNo != null && e.episode == epNo && (season == null || e.season == season)) sc += 100
            val shared = words(n).count { it in tw }
            if (shared >= 2 || (shared >= 1 && tw.size == 1)) sc += 50 + 10 * shared
            return if (sc == 0) 0 else sc + alike(p.name, n)
        }
        if (vep == null && tw.size < 2) return null
        fun best(names: List<String>): String? = names.map { it to score(it) }.filter { it.second >= 100 || (epNo == null && it.second >= 70) }.maxByOrNull { it.second }?.first
        p.zip?.let { z -> val fs = unzip(ctx, item, p.src, z); best(fs.map { it.name })?.let { n -> return fs.first { it.name == n } } }
        val list = browse(p.src, p.folder).getOrNull() ?: return null
        best(list.filter { it.kind == 's' }.map { it.name })?.let { n -> return fetch(ctx, item, p.src, list.first { it.name == n }) }
        for (z in list.filter { it.kind == 'z' && it.uri != p.zip?.uri && (season == null || seasonOf(it.name) == season || belongs(item, it.name)) }) {
            val fs = unzip(ctx, item, p.src, z)
            best(fs.map { it.name })?.let { n -> return fs.first { it.name == n } }
        }
        return null
    }
    fun isZip(name: String) = name.ext() == "zip"
    /** A zip named for a season (Show.S02.Subs.zip, Season 2.zip …): a season's subtitles. */
    fun isSeasonArchive(name: String) = isZip(name) && seasonOf(name) != null

    /** One entry of the browser: a folder, a subtitle file, or a zip archive (its subtitles listed when opened). */
    data class BEntry(val name: String, val uri: String, val kind: Char)   // 'd' folder, 's' subtitle, 'z' zip

    /** Where the browser starts and how far up it may go: (source or null for the phone, start folder, top folder). */
    fun browseStart(item: PlayItem, phonePath: String?): Triple<Source?, String, String>? {
        val src = sourceOf(item)
        if (src != null && (item.uri.startsWith("smb://") || item.uri.startsWith("http"))) {
            // Up as far as the share itself (smb://host/share/), not only the location's saved path (21:20); web: the site.
            val u = item.uri; val hostEnd = u.indexOf('/', u.indexOf("://") + 3).let { if (it < 0) u.length else it }
            val top = if (u.startsWith("smb://")) u.substring(0, hostEnd) + "/" + u.substring(hostEnd).trim('/').substringBefore('/') + "/" else u.substring(0, hostEnd) + "/"
            return Triple(src, Urls.parent(item.uri), top)
        }
        val folder = phonePath?.let { File(it).parentFile } ?: return null
        val top = listOf("/storage/emulated/0", "/sdcard").firstOrNull { folder.path.startsWith(it) }
            ?: folder.path.split('/').take(3).joinToString("/")          // a card: /storage/XXXX-XXXX
        return Triple(null, folder.path, top)
    }

    /** Folders, subtitle files and zip archives in [where] (sorted: folders, then files). */
    suspend fun browse(src: Source?, where: String): Result<List<BEntry>> = withContext(Dispatchers.IO) {
        try {
            val all = if (src != null) Browse.listAll(src, where, "subtitles").getOrThrow().map { BEntry(Uri.decode(it.name).trimEnd('/'), it.uri, if (it.isDir) 'd' else 'f') }
                else (File(where).listFiles() ?: throw IllegalStateException("can't read this folder")).map { BEntry(it.name, it.path, if (it.isDirectory) 'd' else 'f') }
            Result.success(all.mapNotNull { e -> when { e.kind == 'd' -> e; isSub(e.name) -> e.copy(kind = 's'); isZip(e.name) -> e.copy(kind = 'z'); else -> null } }
                .filter { !it.name.startsWith(".") }.sortedWith(compareBy({ it.kind != 'd' }, { it.name.lowercase() })))
        } catch (e: Exception) { Result.failure(e) }
    }

    /** A subtitle file picked in the browser, copied into the app (phone files used where they are). */
    suspend fun fetch(ctx: Context, item: PlayItem, src: Source?, e: BEntry): File? = withContext(Dispatchers.IO) {
        if (src == null) return@withContext File(e.uri).takeIf { it.canRead() }
        val bytes = read(src, e.uri) ?: return@withContext null
        File(dir(ctx, "subtitles/" + hash(item.uri) + "/picked"), e.name.replace('/', '_')).apply { writeBytes(bytes) }
    }

    /** The subtitles inside a zip archive, unpacked into the app (up to 20 MB archives, 60 entries). */
    suspend fun unzip(ctx: Context, item: PlayItem, src: Source?, e: BEntry): List<File> = withContext(Dispatchers.IO) {
        val bytes = (if (src == null) File(e.uri).takeIf { it.length() <= 20_000_000 }?.readBytes() else read(src, e.uri)) ?: return@withContext emptyList()
        val out = ArrayList<File>()
        val d = dir(ctx, "subtitles/" + hash(item.uri) + "/zip-" + hash(e.uri))
        try {
            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { z ->
                var en = z.nextEntry
                while (en != null && out.size < 60) {
                    val n = en.name.substringAfterLast('/')
                    if (!en.isDirectory && isSub(n)) { val b = z.readBytes(); if (b.size <= 2_000_000) out += File(d, n).apply { writeBytes(b) } }
                    en = z.nextEntry
                }
            }
        } catch (_: Exception) {}
        out
    }

    private fun read(src: Source, uri: String): ByteArray? = try {
        when {
            uri.startsWith("smb://") -> SmbFile(VpnLink.route(Uri.decode(uri)), SmbProbe.fileContext(src.smbVersion, src.user, src.password, src.domain)).openInputStream().use { it.readBytes() }
            uri.startsWith("http") -> {
                val req = Request.Builder().url(uri).apply { if (src.user.isNotEmpty()) header("Authorization", Credentials.basic(src.user, src.password)) }.build()
                Net.http.newCall(req).execute().use { it.body?.bytes() }
            }
            else -> null
        }
    } catch (_: Exception) { null }

    fun undoFile(ctx: Context, ref: SubRef) = File(dir(ctx, "subtitles-undo"), hash(ref.remoteFolder + ref.remoteName + ref.local.path) + ".orig")
    fun canUndo(ctx: Context, ref: SubRef) = undoFile(ctx, ref).exists()

    /** Shifts all timings by [ms] inside the file and saves it in place (remote copy too). Keeps the first original for undo. */
    suspend fun applyShift(ctx: Context, ref: SubRef, ms: Long): Result<String> = withContext(Dispatchers.IO) {
        try {
            val undo = undoFile(ctx, ref)
            if (!undo.exists()) ref.local.copyTo(undo)
            val raw = ref.local.readBytes()
            val (text, charset) = decode(raw)
            val shifted = shift(text, ms, ref.local.name.ext())
            val out = shifted.toByteArray(charset)
            ref.local.writeBytes(out)
            if (ref.isRemote) {
                NasWriter.write(ref.source!!, ref.remoteFolder, ref.remoteName, out, "subtitle timing")
                    .fold({ Result.success("Timing saved into ${ref.remoteName}") }, { Result.success("Timing saved in the app copy (${it.message})") })
            } else Result.success("Timing saved into ${ref.local.name}")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun undo(ctx: Context, ref: SubRef): Result<String> = withContext(Dispatchers.IO) {
        try {
            val undo = undoFile(ctx, ref)
            if (!undo.exists()) return@withContext Result.failure(Exception("Nothing to undo"))
            val bytes = undo.readBytes()
            ref.local.writeBytes(bytes)
            if (ref.isRemote) NasWriter.write(ref.source!!, ref.remoteFolder, ref.remoteName, bytes, "subtitle timing undo")
            undo.delete()
            Result.success("Original timing restored")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun decode(b: ByteArray): Pair<String, java.nio.charset.Charset> {
        val utf8 = Charsets.UTF_8
        val s = String(b, utf8)
        return if (s.contains('�')) String(b, charset("windows-1252")) to charset("windows-1252") else s to utf8
    }

    private fun fmtSrt(t: Long, sep: Char): String {
        val v = t.coerceAtLeast(0)
        return "%02d:%02d:%02d%c%03d".format(v / 3600000, v / 60000 % 60, v / 1000 % 60, sep, v % 1000)
    }

    private fun fmtAss(t: Long): String {
        val v = t.coerceAtLeast(0)
        return "%d:%02d:%02d.%02d".format(v / 3600000, v / 60000 % 60, v / 1000 % 60, v % 1000 / 10)
    }

    fun shift(text: String, ms: Long, ext: String): String = when (ext) {
        "ass", "ssa" -> {
            val re = Regex("""^(Dialogue:\s*[^,]*,)(\d+):(\d{2}):(\d{2})\.(\d{2}),(\d+):(\d{2}):(\d{2})\.(\d{2}),""", RegexOption.MULTILINE)
            re.replace(text) { m ->
                val g = m.groupValues
                fun t(h: String, mi: String, se: String, cs: String) = h.toLong() * 3600000 + mi.toLong() * 60000 + se.toLong() * 1000 + cs.toLong() * 10
                g[1] + fmtAss(t(g[2], g[3], g[4], g[5]) + ms) + "," + fmtAss(t(g[6], g[7], g[8], g[9]) + ms) + ","
            }
        }
        else -> {
            val re = Regex("""(\d{1,2}):(\d{2}):(\d{2})([,.])(\d{3})""")
            re.replace(text) { m ->
                val g = m.groupValues
                val t = g[1].toLong() * 3600000 + g[2].toLong() * 60000 + g[3].toLong() * 1000 + g[5].toLong()
                fmtSrt(t + ms, g[4][0])
            }
        }
    }
}
