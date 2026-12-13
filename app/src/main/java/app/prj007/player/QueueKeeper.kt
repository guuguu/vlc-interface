package app.prj007.player

import app.prj007.data.CrashLog

import android.content.Context
import app.prj007.App
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlinx.coroutines.launch

/**
 * The queue and the song in it (with its position) kept over a restart of the app or the phone: written while it
 * changes (and every few seconds of playback), brought back paused at the same spot when the app opens. Passwords
 * aren't written: they come from the source (Libraries) when the queue is brought back.
 */
object QueueKeeper {
    private lateinit var dir: File
    /** Kept per kind — "audio", "video", "radio" — so each player has its own last queue to come back to. */
    private fun file(kind: String) = File(dir, "queue-$kind.json")
    private val lastKindFile get() = File(dir, "queue-last.txt")
    /** The songs list as loaded, NAS songs included (kept apart from the queue, see [save]). */
    private val fullFile get() = File(dir, "queue-audio-full.json")
    @Volatile private var lastFull: List<PlayItem>? = null

    fun kindOf(it: PlayItem?): String = when { it == null -> ""; it.isRadio -> "radio"; it.isMusic -> "audio"; else -> "video" }
    fun has(kind: String) = ::dir.isInitialized && file(kind).isFile
    @Volatile private var lastKey = ""
    @Volatile private var lastSave = 0L

    fun init(ctx: Context) {
        dir = ctx.filesDir
        File(dir, "queue.json").let { old -> if (old.isFile) { val k = "audio"; if (!file(k).exists()) old.renameTo(file(k)) else old.delete() } }
        val p = App.instance.player
        // Saved when the queue, the song or the order changes; the position every 5 s while playing.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO + CrashLog.guard).launch {
            p.state.collect { s ->
                if (s.queue.isEmpty()) return@collect                      // a stop doesn't wipe what was kept
                val key = "${s.index}|${s.queue.size}|${s.queue.firstOrNull()?.uri}|${s.queue.getOrNull(s.index)?.uri}|${s.origin}|${s.isPlaying}"
                val now = System.currentTimeMillis()
                if (key != lastKey || now - lastSave > 5_000) {
                    lastKey = key; lastSave = now
                    save(s, p.originalOrder())
                }
            }
        }
    }

    /** The kept queues' items moved by [fn] ((uri, sourceId, folderKey) → new ones, or null to leave) — e.g. a merged share. */
    fun remap(fn: (String, String, String) -> Triple<String, String, String>?) {
        if (!::dir.isInitialized) return
        for (kind in listOf("audio", "video", "radio")) try {
            val f = file(kind); if (!f.isFile) continue
            val o = JSONObject(f.readText())
            var changed = false
            for (key in listOf("queue", "ordered")) {
                val a = o.optJSONArray(key) ?: continue
                for (i in 0 until a.length()) {
                    val e = a.getJSONObject(i)
                    fn(e.optString("uri"), e.optString("sourceId"), e.optString("folderKey"))?.let { (u, id, fk) ->
                        e.put("uri", u).put("sourceId", id).put("folderKey", fk).put("user", ""); changed = true }
                }
            }
            if (changed) f.writeText(o.toString())
        } catch (_: Exception) {}
        // The kept whole songs list too.
        try {
            if (fullFile.isFile) {
                val a = JSONArray(fullFile.readText()); var changed = false
                for (i in 0 until a.length()) {
                    val e = a.getJSONObject(i)
                    fn(e.optString("uri"), e.optString("sourceId"), e.optString("folderKey"))?.let { (u, id, fk) ->
                        e.put("uri", u).put("sourceId", id).put("folderKey", fk).put("user", ""); changed = true }
                }
                if (changed) fullFile.writeText(a.toString())
            }
        } catch (_: Exception) {}
    }

    private fun itemJson(it: PlayItem) = JSONObject().put("uri", it.uri).put("title", it.title).put("radio", it.isRadio)
        .put("folderKey", it.folderKey).put("sourceId", it.sourceId).put("user", it.user).put("artist", it.artist)
        .put("album", it.album).put("trackNo", it.trackNo).put("durationMs", it.durationMs).put("startMs", it.startMs)
        .put("endMs", it.endMs).put("artwork", it.artwork).put("smbVersion", it.smbVersion).put("domain", it.domain)
        .put("fileName", it.fileName)

    private fun itemOf(o: JSONObject): PlayItem {
        val src = App.instance.store.current.sources.firstOrNull { it.id == o.optString("sourceId") }
        return PlayItem(o.getString("uri"), o.optString("title"), o.optBoolean("radio"), o.optString("folderKey"),
            o.optString("sourceId"), src?.user ?: o.optString("user"), src?.password ?: "", o.optString("artist"),
            o.optString("album"), o.optInt("trackNo"), o.optLong("durationMs"), o.optLong("startMs", -1), o.optLong("endMs", -1),
            o.optString("artwork"), o.optString("smbVersion"), src?.domain ?: o.optString("domain"), o.optString("fileName"))
    }

    /** Written now (also from exit, before the player stops). */
    // 2026-12-08 22:51 (UI and VU meters freezing ~0.5 s now and then while a song plays): the queue was turned into
    // text and written on the screen's thread every 20 s while playing — with the NAS songs back in it (0.5.1, ~7000
    // songs) that took about half a second each time. Now written in the background, and a list's text is made once
    // and reused while that list stays the same (only the position changes every 20 s).
    private var qRef: List<PlayItem>? = null; private var qText = ""
    private var oRef: List<PlayItem>? = null; private var oText = ""
    private fun listText(l: List<PlayItem>): String = JSONArray().apply { l.forEach { put(itemJson(it)) } }.toString()

    @Synchronized
    fun save(s: PlayerState, ordered: List<PlayItem>?) {
        if (!::dir.isInitialized || s.queue.isEmpty()) return
        val kind = kindOf(s.queue.getOrNull(s.index)).ifEmpty { return }
        val file = file(kind)
        try {
            if (s.queue !== qRef) { qText = listText(s.queue); qRef = s.queue }
            if (ordered != null && ordered !== oRef) { oText = listText(ordered); oRef = ordered }
            val origin = JSONObject().put("kind", s.origin.kind).put("sourceId", s.origin.sourceId).put("uri", s.origin.uri)
                .put("title", s.origin.title).put("playlistId", s.origin.playlistId).put("localFolderId", s.origin.localFolderId)
            val text = StringBuilder(qText.length + (if (ordered != null) oText.length else 0) + 512)
                .append("{\"queue\":").append(qText).append(",\"index\":").append(s.index).append(",\"time\":").append(s.time)
                .append(",\"origin\":").append(origin.toString())
                .apply { if (ordered != null) append(",\"ordered\":").append(oText) }
                .append('}').toString()
            // The whole list as loaded, NAS songs included (2026-12-08 17:57): while the NAS can't be used its songs leave
            // the queue, and only the queue was kept — after a restart they never came back when the NAS was usable again.
            // Its own file, written only when the list changes (not every 5 s with the position).
            if (kind == "audio") {
                val full = try { App.instance.player.fullListNow() } catch (_: Exception) { emptyList() }
                if (full !== lastFull) {
                    lastFull = full
                    val ff = fullFile
                    if (full.size > s.queue.size) {
                        val t = File(ff.path + ".tmp"); t.writeText(JSONArray().apply { full.forEach { put(itemJson(it)) } }.toString()); t.renameTo(ff)
                    } else ff.delete()
                }
            }
            val tmp = File(file.path + ".tmp")
            tmp.writeText(text); tmp.renameTo(file)
            lastKindFile.writeText(kind)
        } catch (_: Exception) {}
    }

    /** The kept queue of [kind] (items, index, origin), without loading it; null when none is kept. */
    fun peek(kind: String): Triple<List<PlayItem>, Int, Origin>? {
        if (!::dir.isInitialized) return null
        val f = file(kind); if (!f.isFile) return null
        return try {
            val o = JSONObject(f.readText())
            val qa = o.getJSONArray("queue")
            val q = (0 until qa.length()).map { itemOf(qa.getJSONObject(it)) }
            val og = o.optJSONObject("origin")
            val origin = if (og == null) Origin() else Origin(og.optString("kind", "single"), og.optString("sourceId"), og.optString("uri"),
                og.optString("title"), og.optString("playlistId"), og.optString("localFolderId"))
            Triple(q, o.optInt("index").coerceIn(0, (q.size - 1).coerceAtLeast(0)), origin)
        } catch (_: Exception) { null }
    }

    /**
     * Items for another player's queue (2026-12-06: songs added while the radio plays go to the songs player's queue,
     * never into the stations): put into that kind's kept queue — after its current item ([next]) or at its end;
     * duplicates left out. Returns how many went in. The player playing now isn't touched.
     */
    fun addToKept(kind: String, items: List<PlayItem>, next: Boolean): Int {
        if (!::dir.isInitialized || items.isEmpty()) return 0
        val (q0, idx, origin) = peek(kind) ?: Triple(emptyList(), 0, Origin("single"))
        val q = q0.toMutableList()
        val have = q.map { it.uri + "|" + it.startMs }.toHashSet()
        val add = items.filter { have.add(it.uri + "|" + it.startMs) }
        if (add.isEmpty()) return 0
        if (next && q.isNotEmpty()) q.addAll((idx + 1).coerceAtMost(q.size), add) else q.addAll(add)
        try {
            val keepLast = try { lastKindFile.readText() } catch (_: Exception) { null }
            save(PlayerState(queue = q, index = idx.coerceIn(0, q.size - 1), origin = origin), null)
            keepLast?.let { lastKindFile.writeText(it) }      // the player in use stays the one to come back to
        } catch (_: Exception) {}
        return add.size
    }

    /**
     * The kept queue of [kind] back (at app start: the kind used last), its song ready and paused at the kept
     * position. [force]: replaces what's loaded now (the player button of another kind).
     */
    /**
     * An alarm rings with a radio station (2026-12-12 18:19): the radio player is the one in use — the pending "songs player
     * next" (after Exit, or the first start after a phone restart) is dropped, and the radio is the player used last.
     */
    fun radioByAlarm(ctx: android.content.Context) {
        try {
            val vk = ctx.getSharedPreferences("volkeep", android.content.Context.MODE_PRIVATE)
            val boots = try { android.provider.Settings.Global.getInt(ctx.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1) } catch (_: Exception) { -1 }
            vk.edit().putBoolean("songsNext", false).apply { if (boots >= 0) putInt("bootCount", boots) }.apply()
        } catch (_: Exception) {}
        if (::dir.isInitialized) try { lastKindFile.writeText("radio") } catch (_: Exception) {}
    }

    fun restore(p: PlayerController, kind: String? = null, force: Boolean = false): Boolean {
        if (!::dir.isInitialized) return false
        // 2026-12-12 18:16: "the main player is the songs player, always — after an Exit the songs player starts, not radio
        // or video; the last player used only on restarting prj007". After Exit → songs (the sleep timer no longer exits, 291); after
        // Restart, an update or Android ending the process → the player used last.
        // 18:18: the first start after the phone restarted (Android's boot count changed) → the songs player too.
        val vk = try { p.context.getSharedPreferences("volkeep", android.content.Context.MODE_PRIVATE) } catch (_: Exception) { null }
        val boots = try { android.provider.Settings.Global.getInt(p.context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1) } catch (_: Exception) { -1 }
        val keptBoots = vk?.getInt("bootCount", -1) ?: -1
        val afterBoot = kind == null && boots >= 0 && keptBoots >= 0 && boots != keptBoots
        if (kind == null && boots >= 0) try { vk?.edit()?.putInt("bootCount", boots)?.apply() } catch (_: Exception) {}
        val afterExit = kind == null && ((vk?.getBoolean("songsNext", false) ?: false) || afterBoot)
        if (afterExit) try { vk?.edit()?.putBoolean("songsNext", false)?.apply() } catch (_: Exception) {}
        val k = kind ?: if (afterExit) "audio" else try { lastKindFile.readText().trim() } catch (_: Exception) { "audio" }
        if (afterExit) try { lastKindFile.writeText("audio") } catch (_: Exception) {}
        val file = file(k)
        if (!file.isFile) return false
        try {
            val o = JSONObject(file.readText())
            val qa = o.getJSONArray("queue")
            val q = (0 until qa.length()).map { itemOf(qa.getJSONObject(it)) }
            if (q.isEmpty()) return false
            val ordered = o.optJSONArray("ordered")?.let { a -> (0 until a.length()).map { itemOf(a.getJSONObject(it)) } }
            val full = if (k == "audio") try { if (fullFile.isFile) JSONArray(fullFile.readText()).let { a -> (0 until a.length()).map { itemOf(a.getJSONObject(it)) } } else null } catch (_: Exception) { null } else null
            val og = o.optJSONObject("origin")
            val origin = if (og == null) Origin() else Origin(og.optString("kind", "single"), og.optString("sourceId"), og.optString("uri"),
                og.optString("title"), og.optString("playlistId"), og.optString("localFolderId"))
            p.restoreQueue(q, o.optInt("index").coerceIn(0, q.size - 1), o.optLong("time"), origin, ordered, force, full)
            return true
        } catch (_: Exception) { return false }
    }
}
