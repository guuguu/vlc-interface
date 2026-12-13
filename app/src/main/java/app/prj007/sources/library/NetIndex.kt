package app.prj007.sources.library

import app.prj007.data.CrashLog

import android.content.Context
import app.prj007.App
import app.prj007.data.PlEntry
import app.prj007.data.Source
import app.prj007.player.PlayItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import app.prj007.sources.Browse
import app.prj007.sources.Entry
import app.prj007.sources.Net
import app.prj007.sources.Urls
import app.prj007.sources.net.ParallelFetch
import app.prj007.sources.net.SftpAccess
import app.prj007.sources.net.VpnLink
import app.prj007.sources.replaygain.ReplayGain
import app.prj007.sources.replaygain.RgScanner
import app.prj007.player.nasBack
import app.prj007.player.pruneNas
import app.prj007.player.restoreNas

/**
 * Local index of the songs in pinned (★) LAN folders, subfolders included, with their tags — so searches
 * (Songs list, Jump to, Play next) find them without the NAS being read each time. Built when a folder is pinned,
 * refreshed by the source's ↻ Rescan, dropped when the pin is removed. Kept in the app's own storage.
 */
object NetIndex {
    /**
     * Indexing runs transparently (08:19): on its own pool of background threads at low priority (below the player
     * and the screen), several folders and files at once.
     */
    private val lowPrio = java.util.concurrent.Executors.newFixedThreadPool(6) { r ->
        Thread({ try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND + android.os.Process.THREAD_PRIORITY_LESS_FAVORABLE) } catch (_: Throwable) {}; r.run() }, "index")
            .apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + lowPrio + CrashLog.guard)
    private val lock = Mutex()
    private lateinit var file: File

    /** pin key ("sourceId|/full/path") → its songs. */
    private var byPin: Map<String, List<PlEntry>> = emptyMap()

    /** What's being indexed right now ("" = idle), for the Libraries page. */
    val busy = MutableStateFlow("")

    /** Bumped whenever the index changes (lists showing it reload). */
    val version = MutableStateFlow(0)

    fun key(src: Source, pin: String) = src.id + "|/" + pin.trim('/')

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "netindex.json")
        partFile = File(ctx.filesDir, "netindex-partial.json")
        loadPartials()
        // ReplayGain has priority (2026-11-22 08:09): while a scan runs or waits, indexing pauses (what it gathered is
        // kept); 5 s after the last scan is done, it goes on by itself.
        scope.launch {
            kotlinx.coroutines.flow.combine(RgScanner.state, RgScanner.queued) { s, q -> s.running || q.isNotEmpty() }
                .distinctUntilChanged()
                .collectLatest { rg -> if (rg) yieldToRg() else { kotlinx.coroutines.delay(5_000); if (!rgBusy()) afterRg() } }
        }
        startWatch()
        nasMonitor()
        try {
            if (file.exists()) {
                val o = JSONObject(file.readText())
                byPin = o.keys().asSequence().associateWith { k ->
                    val a = o.getJSONArray(k)
                    (0 until a.length()).map { i -> PlEntry.fromJson(a.getJSONObject(i)) }
                }
            }
        } catch (_: Exception) { byPin = emptyMap() }
    }

    /** Every indexed song (pins of sources that still exist). */
    fun songs(): List<PlayItem> {
        val ids = App.instance.store.current.sources.map { it.id }.toHashSet()
        return withPartial().filterKeys { it.substringBefore('|') in ids }.values.flatten().map { MusicLibrary.fromPlEntry(it) }.filter { it.isMusic }
    }

    /** Every indexed video (pins of sources that still exist). */
    fun videos(): List<PlayItem> {
        val ids = App.instance.store.current.sources.map { it.id }.toHashSet()
        return withPartial().filterKeys { it.substringBefore('|') in ids }.values.flatten().map { MusicLibrary.fromPlEntry(it) }.filter { !it.isMusic && !it.isRadio }
    }

    /**
     * The finished indexes, plus what an interrupted run has gathered so far for a folder with no finished index yet
     * (searches find those songs already; a folder indexed before keeps its whole old index until the new one ends).
     */
    private fun withPartial(): Map<String, List<PlEntry>> {
        val extra = synchronized(parts) { parts.filterKeys { it !in byPin }.mapValues { (_, p) -> p.songs() } }
        return if (extra.isEmpty()) byPin else byPin + extra
    }

    private val upAt = HashMap<String, Pair<Long, Boolean>>()   // source id → (checked at, reachable)
    private val failCount = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** The network changed (Wi-Fi ↔ VPN): servers are checked again at once — the index itself stays as it is. */
    fun recheckReachable() = synchronized(upAt) { upAt.clear() }

    /**
     * Indexed songs only from servers that answer right now (checked in parallel, ~1.5 s at most, remembered 20 s):
     * a NAS that's off or out of reach gives no search results.
     */
    suspend fun songsReachable(): List<PlayItem> {
        val up = reachableIds()
        return withPartial().filterKeys { it.substringBefore('|') in up }.values.flatten().map { MusicLibrary.fromPlEntry(it) }.filter { it.isMusic }
    }

    /**
     * Servers with an index that answer right now — the same check as the NAS monitor (2026-11-28 08:27, "NAS appears
     * unreachable often"): this one used to make its own single 1.5 s check and wrote the result over the monitor's, so
     * one slow answer (NAS busy with a ReplayGain copy) put the NAS off line for 20 s for everything — songs left the
     * queue, pictures and scans waited. Now one shared, forgiving check (3 failures in a row) for all.
     */
    private suspend fun reachableIds(): Set<String> {
        val keys = withPartial().keys
        val ids = App.instance.store.current.sources.filter { s -> keys.any { it.startsWith(s.id + "|") } }.map { it.id }.toSet()
        return if (ids.isEmpty()) emptySet() else usableSources(ids)
    }

    /**
     * A NAS item that must not go into the queue now (2026-11-22 19:35: "never load a NAS item if the NAS is
     * inaccessible"), decided at once without waiting on the network: its location can't be used from here (away from
     * home without the VPN, the VPN ignored for this session), or its server was found not answering in the last minute.
     * A location not checked lately is checked in the background, so the next additions follow it.
     */
    fun blockedNow(item: PlayItem): Boolean {
        if (item.isRadio || !item.uri.contains("://") || item.uri.startsWith("content://") || item.uri.startsWith("file://")) return false
        val s = MusicLibrary.sourceOf(item) ?: return false
        // Request 77: only Samba shares wait for "VPN-NAS" away from home; SFTP / FTP / WebDAV … go by their own check.
        val gated = s.zone == app.prj007.data.Zone.LAN && !VpnLink.direct(s)
        if (gated && !(VpnLink.atHome(s) || (s.id in VpnLink.useNas.value && VpnLink.vpnUp.value))) return true
        if (VpnLink.ignoreSession && gated) return true
        val c = synchronized(upAt) { upAt[s.id] }
        val now = System.currentTimeMillis()
        // One background check at a time per location (2026-11-28 08:54, error log: thousands of checks a minute — every
        // queue item asked for its own while the last answer was older than 20 s — "6631 failures in a row").
        if ((c == null || now - c.first > 20_000) && checking.add(s.id)) scope.launch { try { usableSources(setOf(s.id)) } catch (_: Exception) {} finally { checking.remove(s.id) } }
        if ((holdOff[s.id] ?: 0L) > now) return true
        return c != null && !c.second && now - c.first < 60_000
    }

    /**
     * Can go into the queue at once: a phone item, or a NAS item not known to be unusable (2026-11-22 19:38: while the NAS
     * is on line nothing is held back — only a NAS known to be off is left out).
     */
    fun knownUsable(item: PlayItem): Boolean = !blockedNow(item)

    /** True when the NAS state is in doubt for some of [items]' locations (not checked lately, or found off / out of reach). */
    fun nasDoubt(items: List<PlayItem>): Boolean {
        val now = System.currentTimeMillis()
        return items.asSequence().filter { !it.isRadio && it.uri.contains("://") && !it.uri.startsWith("content://") && !it.uri.startsWith("file://") }
            .mapNotNull { MusicLibrary.sourceOf(it) }.distinctBy { it.id }
            .any { s -> blockedNow(PlayItem(s.host.let { "smb://$it/" }, "", sourceId = s.id)) ||
                synchronized(upAt) { upAt[s.id] }.let { c -> c == null || !c.second || now - c.first > 25_000 } }
    }
    /** Is any saved NAS / server in doubt right now (searches: the phone's songs first only then). */
    fun anyNasDoubt(): Boolean {
        val now = System.currentTimeMillis()
        return App.instance.store.current.sources.any { s -> synchronized(upAt) { upAt[s.id] }.let { c -> c == null || !c.second || now - c.first > 25_000 } }
    }

    /**
     * Keeps every saved location's state fresh (2026-11-22 19:38), so that while the NAS is on line nothing waits on a
     * check and nothing is left out: every 20 s the usable locations are checked (a quick connection, ~1.5 s at most).
     * A NAS that goes off: its items leave the queue (the next phone item plays if one of them was playing); when it's
     * back: the list gets them back.
     */
    private var lastUp: Set<String>? = null
    private fun nasMonitor() {
        scope.launch {
            while (true) {
                try {
                    val ids = App.instance.store.current.sources.map { it.id }.toSet()
                    val up = if (ids.isEmpty()) emptySet() else usableSources(ids)
                    val before = lastUp
                    lastUp = up
                    if (before != null) {
                        if ((before - up).isNotEmpty()) try { App.instance.player.pruneNas() } catch (_: Exception) {}
                        if ((up - before).isNotEmpty()) cameBack(up - before)
                    }
                } catch (_: Exception) {}
                kotlinx.coroutines.delay(20_000)
            }
        }
    }

    /**
     * Of [ids], the saved locations that can be used right now (2026-11-22 19:34): a home-network one only at home or over
     * the VPN when it's on (not while it's ignored for this session), and its server answering (checked at most every 20 s).
     */
    private val checking: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    /** Checks running now, per location: a second caller waits for the same answer instead of starting another. */
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<Boolean>>()

    /**
     * A NAS song playing whose clock moves proves its location answers (08:54): counted as a good check, no network
     * check needed meanwhile.
     */
    /**
     * A NAS answering again (2026-12-06 16:06: "everything should be brought back — the queue, the operations …"): the
     * queue gets its NAS songs back at their places (the song playing goes on), a NAS song that stopped on an error
     * starts again where it was, a ReplayGain scan waiting for it goes on at once, and indexing that was cut (or held)
     * resumes.
     */
    private fun cameBack(ids: Set<String>) {
        ids.forEach { failCount.remove(it); holdOff.remove(it) }
        val names = App.instance.store.current.sources.filter { it.id in ids }.joinToString(", ") { it.name }
        app.prj007.data.ServerLog.log("player", "nas-back", "", "", true, "$names answers again: queue, ReplayGain scan and indexing brought back")
        try { App.instance.player.restoreNas() } catch (_: Exception) {}
        try { App.instance.player.nasBack() } catch (_: Exception) {}
        try { RgScanner.serverBack() } catch (_: Exception) {}
        try { resumeStopped(); autoLan(); runHeldPaths() } catch (_: Exception) {}
    }

    /** A NAS held off now (its files don't come) — by its host, for work that only knows a file's address. */
    fun heldOffHost(host: String): Boolean {
        val now = System.currentTimeMillis()
        return App.instance.store.current.sources.any { s -> (holdOff[s.id] ?: 0L) > now && Urls.hostOnly(s.host).equals(host, true) }
    }

    /** NAS whose port answers but whose files don't come (a song gave no sound for 20 s): off until then (2026-12-06 16:03). */
    private val holdOff = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun notAnswering(item: PlayItem, ms: Long = 120_000L) {
        val s = MusicLibrary.sourceOf(item) ?: return
        holdOff[s.id] = System.currentTimeMillis() + ms
        synchronized(upAt) { upAt[s.id] = System.currentTimeMillis() to false }
        lastUp = lastUp?.minus(s.id)
        app.prj007.data.ServerLog.log("index", "check", s.name, "", false, "${s.name}: its songs give no sound — counted as off line for ${ms / 1000} s")
    }

    fun sawWorking(item: PlayItem) {
        val s = MusicLibrary.sourceOf(item) ?: return
        failCount.remove(s.id)
        synchronized(upAt) { upAt[s.id] = System.currentTimeMillis() to true }
    }

    suspend fun usableSources(ids: Set<String>): Set<String> = kotlinx.coroutines.coroutineScope {
        val now = System.currentTimeMillis()
        App.instance.store.current.sources.filter { it.id in ids }
            .filter { s -> s.zone != app.prj007.data.Zone.LAN || VpnLink.direct(s) || VpnLink.atHome(s) || (s.id in VpnLink.useNas.value && VpnLink.vpnUp.value) }
            .filter { s -> !(VpnLink.ignoreSession && s.zone == app.prj007.data.Zone.LAN && !VpnLink.direct(s)) }
            .map { s ->
                async(Dispatchers.IO) {
                    val c = synchronized(upAt) { upAt[s.id] }
                    if ((holdOff[s.id] ?: 0L) > now) s.id to false
                    else if (c != null && now - c.first < 20_000) s.id to c.second
                    else inFlight[s.id]?.takeIf { it.isActive }?.let { s.id to it.await() } ?: run {
                    val job = async(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                        // 2026-11-28 01:24 (false reachable / unreachable flapping while a ReplayGain scan ran): one failed
                        // check no longer makes a NAS "unreachable". A failure is tried again at once with more time; only
                        // 3 failed checks in a row turn it off, and failures don't count while this app's own ReplayGain
                        // scan or indexing loads the network (the NAS keeps its state then). One answer turns it back on.
                        // 2026-12-11 ("on SFTP the NAS is announced as off-line"): checked at the address in use now — away
                        // from home the VPN address, as the player and the SFTP reads use — not at the LAN address.
                        val host = Urls.hostOnly(VpnLink.hostNow(s)).substringBefore(':')
                        val port = if (SftpAccess.now(s) == SftpAccess.SFTP) s.sftpPort.takeIf { it > 0 } ?: 22 else if (s.port > 0) s.port else s.defaultPort
                        var ok = try { Net.reachable(host, port, 3_000) } catch (_: Exception) { false }
                        if (!ok) ok = try { Net.reachable(host, port, 5_000) } catch (_: Exception) { false }
                        val was = c?.second
                        val busy = try { RgScanner.state.value.running || building.isNotEmpty() } catch (_: Exception) { false }
                        val fails = if (ok) 0 else if (busy && was == true) (failCount[s.id] ?: 0) else (failCount[s.id] ?: 0) + 1
                        failCount[s.id] = fails
                        val state = ok || (was != false && fails < 3)
                        // Logged when it changes and then once every 30 failures (not on every check).
                        if (!ok && (fails <= 3 || fails % 30 == 0)) app.prj007.data.ServerLog.log("index", "check", s.name, "", false, "${s.name} didn't answer (${fails} in a row" + (if (busy) ", network busy with a scan" else "") + ")" + if (state) " — still counted as on line" else " — off line")
                        if (ok && (was == false)) app.prj007.data.ServerLog.log("index", "check", s.name, "", true, "${s.name} answers again — on line")
                        synchronized(upAt) { upAt[s.id] = System.currentTimeMillis() to state }
                        if (VpnLink.direct(s)) VpnLink.noteDirect(s.id, state)
                        state
                    }
                    val mine = inFlight.putIfAbsent(s.id, job)
                    if (mine != null && mine.isActive) { job.cancel(); s.id to mine.await() }
                    else { if (mine != null) inFlight[s.id] = job; job.start(); try { s.id to job.await() } finally { inFlight.remove(s.id, job) } }
                    }
                }
            }.map { it.await() }.filter { it.second }.map { it.first }.toHashSet()
    }

    /** Indexed videos from servers that answer right now (the same check as the songs). */
    suspend fun videosReachable(): List<PlayItem> {
        val ids = reachableIds()
        return withPartial().filterKeys { it.substringBefore('|') in ids }.values.flatten().map { MusicLibrary.fromPlEntry(it) }.filter { !it.isMusic && !it.isRadio }
    }

    fun has(src: Source, pin: String) = byPin.containsKey(key(src, pin))

    /** A location deleted from the app (2026-11-28 01:14): its index and kept state go with it. */
    fun forgetSource(id: String) {
        scope.launch {
            lock.withLock { byPin = byPin.filterKeys { !it.startsWith("$id|") }; save() }
            synchronized(parts) { parts.keys.filter { it.startsWith("$id|") }.forEach { parts.remove(it) } }
            synchronized(upAt) { upAt.remove(id) }
            version.value++
        }
    }
    /** Its last indexing was interrupted; what it gathered is kept (resumed by itself, or asked when started by hand). */
    fun hasStopped(src: Source, pin: String) = synchronized(parts) { parts.containsKey(key(src, pin)) }

    /** (Re)builds the index of one pinned folder, in the background. */
    private val building = java.util.Collections.synchronizedSet(HashSet<String>())

    private val jobs = java.util.Collections.synchronizedSet(HashSet<kotlinx.coroutines.Job>())
    /** Folders being indexed (to resume them after "Pause background work"), and those waiting while paused. */
    private val inWork = java.util.concurrent.ConcurrentHashMap<String, Pair<Source, String>>()
    private val held = java.util.concurrent.ConcurrentHashMap<String, Pair<Source, String>>()

    /** Player's pause button: indexing stops now; the folders it was doing are done again on resume. */
    fun pause() {
        held.putAll(inWork)
        synchronized(jobs) { jobs.toList() }.forEach { it.cancel() }
        busy.value = ""
    }
    /** Indexing a folder on a server outside the home network right now. */
    fun internetBusy(): Boolean = inWork.values.any { (s, p) -> try { app.prj007.player.NetGuard.needsInternet(Urls.forSource(s.copy(path = ""), p)) } catch (_: Exception) { false } }
    fun resume() { val l = held.values.toList(); held.clear(); l.forEach { (s, p) -> build(s, p) }; resumeStopped(); autoLan(); runHeldPaths() }

    /** Folders waiting because the VPN is on. */
    private val vpnHeld = java.util.concurrent.ConcurrentHashMap<String, Pair<Source, String>>()

    /** VPN up: no indexing of the NAS (2026-11-29 00:57) — at home too; without the VPN, everything as usual. */
    fun overVpn(src: Source): Boolean = VpnLink.overVpn("${src.proto}://${Urls.hostOnly(src.host)}/")

    /** VPN up (or the network under it changed): indexing of locations now reached through the VPN stops and waits. */
    fun vpnOn() {
        val running = synchronized(jobs) { jobs.toList() }
        if (running.isEmpty()) return
        val work = inWork.toMap()
        if (work.values.none { overVpn(it.first) }) return
        work.forEach { (k, v) -> if (overVpn(v.first)) vpnHeld[k] = v }
        val again = work.filterValues { !overVpn(it.first) }.values.toList()
        running.forEach { it.cancel() }
        busy.value = ""
        app.prj007.data.ServerLog.log("vpn", "index", "", "", true, "Indexing stopped: VPN on (goes on when it's off)")
        if (again.isNotEmpty()) scope.launch { kotlinx.coroutines.delay(1500); again.forEach { (s, p) -> build(s, p) } }   // LAN ones go on
    }

    /** VPN off: the waiting folders are indexed. */
    fun vpnOff() {
        val l = vpnHeld.values.toList(); vpnHeld.clear()
        l.forEach { (s, p) -> build(s, p) }
        resumeStopped()
        autoLan()
        runHeldPaths()
    }

    // ---------- ReplayGain first ----------
    private val rgHeld = java.util.concurrent.ConcurrentHashMap<String, Pair<Source, String>>()
    private fun rgBusy() = RgScanner.state.value.running || RgScanner.queued.value.isNotEmpty()

    /** A ReplayGain scan starts or waits: indexing running now pauses (kept), and resumes after it. */
    private fun yieldToRg() {
        val running = synchronized(jobs) { jobs.toList() }
        if (running.isEmpty()) return
        rgHeld.putAll(inWork)
        running.forEach { it.cancel() }
        busy.value = ""
        app.prj007.data.ServerLog.log("index", "pause", "", "", true, "Indexing paused: ReplayGain scan running (it resumes when the scan is done)")
    }

    /** No ReplayGain scan any more: the paused folders go on, then anything else waiting. */
    private fun afterRg() {
        val l = rgHeld.values.toList(); rgHeld.clear()
        if (l.isNotEmpty()) app.prj007.data.ServerLog.log("index", "resume", "", "", true, "Indexing resumed: ReplayGain scan done")
        l.forEach { (s, p) -> build(s, p) }
        resumeStopped()
        autoLan()
        runHeldPaths()
    }

    /**
     * Automatic indexing (08:09): every pinned folder of a home-network (LAN) location that isn't indexed yet, or whose
     * indexing was interrupted, is indexed by itself once everything allows it — the server answers, background work
     * isn't paused, the VPN is off, the battery is above 15 %, no ReplayGain scan is running. Checked at app start,
     * after each of those changes, and every 5 minutes. Internet locations are indexed when asked (pin, 🔍, Rescan).
     * Phone songs need no indexing: Android keeps their list.
     */
    fun autoLan() {
        if (!app.prj007.App.uiStarted) return       // only once the app's screen was opened (13:20)
        val srcs = App.instance.store.current.sources.filter { it.zone == app.prj007.data.Zone.LAN && it.proto != "upnp" && it.proto != "m3u" }
        scope.launch {
            srcs.forEach { s ->
                val todo = s.pins.filter { (!has(s, it) || hasStopped(s, it) || due(key(s, it))) && key(s, it) !in building }
                if (todo.isEmpty()) return@forEach
                if (overVpn(s)) {
                    val why = "the VPN is on — indexing only without it"
                    if (lastWait != why) { lastWait = why; app.prj007.data.ServerLog.log(Urls.hostOnly(s.host), "index", s.proto, s.user, true,
                        "Automatic indexing waits: ${s.name.ifBlank { s.host }} $why (${todo.size} folders to do)") }
                    return@forEach
                }
                if (!Net.reachable(Urls.hostOnly(s.host), if (s.port > 0) s.port else s.defaultPort)) {
                    app.prj007.data.ServerLog.log(Urls.hostOnly(s.host), "index", s.proto, s.user, true,
                        "Automatic indexing waits: ${s.name.ifBlank { s.host }} doesn't answer now (${todo.size} folders to do)")
                    return@forEach
                }
                // Why it can't start now, said once per reason (it starts by itself when that changes).
                waitReason()?.let { why ->
                    if (lastWait != why) { lastWait = why; app.prj007.data.ServerLog.log(Urls.hostOnly(s.host), "index", s.proto, s.user, true,
                        "Automatic indexing waits: $why (${todo.size} folders to do)") }
                    return@forEach
                }
                lastWait = null
                app.prj007.data.ServerLog.log(Urls.hostOnly(s.host), "index", s.proto, s.user, true,
                    "Automatic indexing: " + todo.joinToString(", ") { p -> p.trim('/').substringAfterLast('/') + when {
                        !has(s, p) -> " (new)"; hasStopped(s, p) -> " (resumed)"; outdated(key(s, p)) -> " (videos added)"; else -> " (every ${App.instance.store.current.settings.indexDays} days)" } })
                todo.forEach { build(s, it) }
            }
        }
    }

    // ---------- indexing again (08:19): Never / every N days / when a new file appears ----------

    private val atPrefs by lazy { App.instance.getSharedPreferences("netindex_at", Context.MODE_PRIVATE) }
    /**
     * What an index holds: 1 = songs only (before 1.78), 2 = songs and videos. An index made by an older version is
     * indexed again once by itself after the update (08:50: 1.78 kept the old song-only indexes, so no videos were
     * found and nothing started), whatever "Index again" is set to.
     */
    private const val SCHEMA = 2
    private fun markIndexed(k: String) = try { atPrefs.edit().putLong(k, System.currentTimeMillis()).putInt("schema:$k", SCHEMA).apply() } catch (_: Exception) {}
    private fun outdated(k: String) = k in byPin && try { atPrefs.getInt("schema:$k", 1) < SCHEMA } catch (_: Exception) { false }
    /** "Every N days": an indexed folder whose last indexing is that old (indexes from before this setting count from now). */
    private fun due(k: String): Boolean {
        if (outdated(k)) return true
        val set = App.instance.store.current.settings
        if (set.indexMode != "days" || k !in byPin) return false
        val at = atPrefs.getLong(k, 0L)
        if (at == 0L) { markIndexed(k); return false }
        return System.currentTimeMillis() - at > set.indexDays * 86_400_000L
    }

    /** Every indexed file address (looked up when a folder is listed or a file is played). */
    @Volatile private var known: Pair<Int, Set<String>>? = null
    private fun knownUris(): Set<String> {
        val v = version.value
        known?.let { if (it.first == v) return it.second }
        val all = withPartial().values.flatten().map { VpnLink.unroute(it.uri) }.toHashSet()
        known = v to all
        return all
    }

    /** The index entry a network folder belongs to: a pinned folder above it, or the folder indexed on its own. */
    private fun keyFor(src: Source, folderUri: String): String? {
        val path = "/" + android.net.Uri.decode(VpnLink.unroute(folderUri).substringAfter("://").substringAfter('/', "")).trim('/')
        return src.pins.map { "/" + it.trim('/') }.filter { path == it || path.startsWith("$it/") }.maxByOrNull { it.length }?.let { key(src, it) }
            ?: key(src, path).takeIf { byPin.containsKey(it) }
    }

    /**
     * A network folder was listed (Library, browsing). "When a new file appears": a song or video there that isn't in
     * the index has that folder read again.
     */
    fun noticeListing(src: Source, folderUri: String, entries: List<Entry>) {
        if (App.instance.store.current.settings.indexMode != "new") return
        if (keyFor(src, folderUri) == null) return
        val have = knownUris()
        if (entries.any { (it.isAudio || it.isVideo) && VpnLink.unroute(it.uri) !in have }) indexPath(src, folderUri, "new files found")
    }

    /** A network file starts playing and isn't indexed yet (08:19): its folder is indexed now, whatever the setting. */
    private val playedFolders = java.util.Collections.synchronizedSet(HashSet<String>())
    fun onPlayed(item: PlayItem) {
        if (item.isRadio || isLocal(item) || item.sourceId.isEmpty() || !item.uri.contains("://")) return
        val src = App.instance.store.current.sources.firstOrNull { it.id == item.sourceId } ?: return
        if (src.proto == "upnp" || src.proto == "m3u") return
        val folder = VpnLink.unroute(item.folderKey.ifEmpty { Urls.parent(item.uri) })
        if (!folder.contains("://") || !playedFolders.add(folder)) return
        scope.launch { if (VpnLink.unroute(item.uri) !in knownUris()) indexPath(src, folder, "played") }
    }

    private val pathHeld = java.util.concurrent.ConcurrentHashMap<String, Triple<Source, String, String>>()
    private val pathBusy = java.util.Collections.synchronizedSet(HashSet<String>())

    /**
     * One folder (with its subfolders) indexed on its own, merged into the pinned folder above it — or kept on its own
     * when it isn't under a pin. Waits like any indexing (paused, VPN, battery, ReplayGain first).
     */
    fun indexPath(src: Source, folderUri: String, why: String) {
        val f = VpnLink.unroute(folderUri).trimEnd('/') + "/"
        if (app.prj007.player.BatteryGuard.busyBlocked(silent = true)) return
        if (app.prj007.player.BackgroundWork.paused.value || overVpn(src) || rgBusy()) { pathHeld[f] = Triple(src, f, why); return }
        if (!pathBusy.add(f)) return
        scope.launch {
            app.prj007.phone.Governor.jobs.acquire()          // its turn among background jobs (2026-12-09)
            try {
                val name = Urls.nameOf(f)
                busy.value = "Indexing $name…"
                val url = VpnLink.route(f)
                val done = java.util.concurrent.atomic.AtomicLong(0)
                val gate = ParallelFetch.Gate(Urls.hostOnly(src.host), done).also { it.start(this) }
                val found = try {
                    crawl(src, url, 0, gate.sem, kotlinx.coroutines.sync.Semaphore(app.prj007.phone.Governor.indexDirs()), Partial(System.currentTimeMillis())) { n -> done.addAndGet(n.toLong()) }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null } finally { gate.stop() }
                if (found != null) lock.withLock {
                    val path = "/" + android.net.Uri.decode(f.substringAfter("://").substringAfter('/', "")).trim('/')
                    val k = keyFor(src, f) ?: key(src, path)
                    val fresh = found.map { MusicLibrary.toPlEntry(it) }
                    val old = byPin[k].orEmpty().filterNot { VpnLink.unroute(it.folderKey).trimEnd('/').let { fk -> fk + "/" == f || fk.startsWith(f) } }
                    byPin = byPin + (k to (old + fresh)); save(); version.value++
                    if (k == key(src, path)) markIndexed(k)
                    app.prj007.data.ServerLog.log(Urls.hostOnly(src.host), "index", src.proto, src.user, true,
                        "Indexed $name ($why): ${found.count { it.isMusic }} songs, ${found.count { !it.isMusic }} videos", f)
                }
            } finally { app.prj007.phone.Governor.jobs.release(); pathBusy.remove(f); if (building.isEmpty()) busy.value = "" }
        }
    }
    private fun runHeldPaths() { val l = pathHeld.values.toList(); pathHeld.clear(); l.forEach { (s, f, w) -> indexPath(s, f, w) } }

    @Volatile private var lastWait: String? = null
    private fun waitReason(): String? = when {
        app.prj007.player.BatteryGuard.busyBlocked(silent = true) -> "battery 15 % or less"
        app.prj007.player.BackgroundWork.paused.value -> "background work is paused"
        rgBusy() -> "a ReplayGain scan is running"
        else -> null
    }

    /** App start: interrupted folders resumed, home-network pins not indexed yet started. */
    fun autoStart() { resumeStopped(); autoLan() }

    /** Low battery: every indexing run stops (what was already indexed is kept). */
    fun stopAll() {
        val running = synchronized(jobs) { jobs.toList() }
        if (running.isEmpty()) return
        running.forEach { it.cancel() }
        busy.value = ""
        app.prj007.data.ServerLog.log("battery", "index", "", "", false, "Indexing stopped: battery 15% or less")
    }

    /**
     * Started by hand (pin, + Folder, ↻ Rescan): a folder whose last indexing was interrupted asks first — resume where
     * it stopped, or start over. Started automatically, it always resumes without asking.
     */
    fun buildManual(src: Source, pins: List<String>) {
        // (A folder being indexed right now isn't asked about: it simply goes on.)
        val (stopped, fresh) = pins.partition { key(src, it) !in building && synchronized(parts) { parts.containsKey(key(src, it)) } }
        fresh.forEach { build(src, it) }
        if (stopped.isNotEmpty()) ask.value = Ask(src, stopped)
    }
    fun buildManual(src: Source, pin: String) = buildManual(src, listOf(pin))

    /** The question for folders whose indexing was interrupted (answered in the app's pop-up). */
    class Ask(val src: Source, val pins: List<String>) {
        val songs: Int get() = pins.sumOf { p -> synchronized(parts) { parts[key(src, p)]?.count() ?: 0 } }
        val at: Long get() = pins.maxOf { p -> synchronized(parts) { parts[key(src, p)]?.at ?: 0L } }
    }
    val ask = MutableStateFlow<Ask?>(null)
    fun answer(resume: Boolean) {
        val a = ask.value ?: return
        ask.value = null
        if (!resume) { synchronized(parts) { a.pins.forEach { parts.remove(key(a.src, it)) } }; scope.launch { savePartials() } }
        a.pins.forEach { build(a.src, it) }
    }

    fun build(src: Source, pin: String) {
        if (app.prj007.player.BatteryGuard.busyBlocked(silent = true)) return   // battery 15 % or less: no indexing
        val k = key(src, pin)
        if (app.prj007.player.BackgroundWork.paused.value) { held[k] = src to pin; return }   // paused: later
        // VPN on: no indexing of the NAS — it waits until the VPN is off (2026-11-29 00:57).
        if (overVpn(src)) { vpnHeld[k] = src to pin; return }
        // ReplayGain scanning: it goes first; this folder waits (and resumes) until it's done.
        if (rgBusy()) { rgHeld[k] = src to pin; return }
        if (!building.add(k)) return                     // already queued / running
        inWork[k] = src to pin
        lateinit var job: kotlinx.coroutines.Job
        job = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            // Background jobs at once by the phone's class (Phone capabilities, 2026-12-09): waits for its turn.
            app.prj007.phone.Governor.jobs.acquire()
            try { lock.withLock {
                val name = pin.trim('/').substringAfterLast('/')
                val fresh = synchronized(freshKeys) { k in freshKeys }
                busy.value = (if (fresh) "Reindexing" else "Indexing") + " $name…"
                val url = Urls.forSource(src.copy(path = ""), pin)
                // 8 at once: up to 8 files' tags read in parallel, and subfolders listed side by side.
                // Files and folders read in parallel; how many at once is tuned to the server and the bandwidth.
                val done = java.util.concurrent.atomic.AtomicLong(0)
                val gate = ParallelFetch.Gate(Urls.hostOnly(src.host), done).also { it.start(this) }
                val files = gate.sem
                val dirs = kotlinx.coroutines.sync.Semaphore(app.prj007.phone.Governor.indexDirs())   // by the phone's class (2026-12-09)
                val count = java.util.concurrent.atomic.AtomicInteger(0)
                // What an interrupted run already gathered is kept and used: its folders aren't read again.
                val part = synchronized(parts) { parts.getOrPut(k) { Partial(System.currentTimeMillis()) } }
                if (part.count() > 0) app.prj007.data.ServerLog.log(Urls.hostOnly(src.host), "index", src.proto, src.user, true,
                    "Indexing $name resumed at ${part.count()} files (${part.folders.size} folders already done)", url)
                val saver = launch { while (true) { kotlinx.coroutines.delay(10_000); if (part.dirty) savePartials() } }
                val songs = try {
                    crawl(src, url, 0, files, dirs, part, fresh) { k -> done.addAndGet(k.toLong()); busy.value = (if (fresh) "Reindexing" else "Indexing") + " $name… ${count.addAndGet(k)} files" }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    app.prj007.data.ServerLog.log(Urls.hostOnly(src.host), "index", src.proto, src.user, false,
                        "Index of $name not finished: ${e.message ?: e.javaClass.simpleName}" +
                            (if (part.count() > 0) " — ${part.count()} files kept, it resumes from there" else ""), url)
                    null
                } finally {
                    gate.stop(); saver.cancel()
                    if (part.folders.isEmpty()) synchronized(parts) { parts.remove(k) }     // nothing gathered: nothing to resume
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { if (part.dirty || part.folders.isEmpty()) savePartials() }
                }
                if (songs != null) {
                    synchronized(freshKeys) { freshKeys.remove(k) }
                    synchronized(parts) { parts.remove(k) }
                    savePartials()
                    markIndexed(k)
                    byPin = byPin + (k to songs.map { MusicLibrary.toPlEntry(it) })
                    save(); version.value++
                    app.prj007.data.ServerLog.log(Urls.hostOnly(src.host), "index", src.proto, src.user, true,
                        (if (fresh) "Reindexed" else "Indexed") + " $name: ${songs.count { it.isMusic }} songs, ${songs.count { !it.isMusic }} videos", url)
                }
                busy.value = ""
            } } finally {
                app.prj007.phone.Governor.jobs.release()
                building.remove(k); inWork.remove(k); jobs.remove(job)
                if (job.isCancelled) {
                    busy.value = ""
                    val n = synchronized(parts) { parts[k]?.count() ?: 0 }
                    if (n > 0) app.prj007.data.ServerLog.log(Urls.hostOnly(src.host), "index", src.proto, src.user, true,
                        "Indexing ${pin.trim('/').substringAfterLast('/')} stopped at $n files — kept, it resumes from there")
                }
            }
        }
        jobs.add(job); job.start()
    }

    /** Pinned folders not indexed yet (pinned before indexing existed, or never reachable so far), and interrupted ones. */
    fun buildMissing() {
        App.instance.store.current.sources.forEach { s -> s.pins.filterNot { has(s, it) }.forEach { build(s, it) } }
        resumeStopped()
    }

    /** Every pin of a source again (its ↻ Rescan; interrupted ones ask first). */
    fun rebuild(src: Source) = buildManual(src, src.pins)

    /**
     * Reindex (2026-12-13 01:31, request 276 — "a reindex button for each and any media location"): the folders read
     * again from the start — every folder listed and every file's tags read anew (none taken from what's kept, no
     * interrupted run resumed). The old index stays usable for search until the new one is complete. Folders being
     * indexed right now are left to finish. Returns how many folders were started.
     */
    fun reindex(src: Source, pins: List<String> = src.pins): Int {
        var n = 0
        pins.forEach { pin ->
            val k = key(src, pin)
            if (k in building) return@forEach
            synchronized(parts) { parts.remove(k) }
            synchronized(freshKeys) { freshKeys.add(k) }
            build(src, pin); n++
        }
        scope.launch { savePartials() }
        return n
    }
    /** Folders whose next indexing reads everything anew (kept until it completes, also when it waits its turn). */
    private val freshKeys = HashSet<String>()

    fun remove(src: Source, pin: String) {
        synchronized(parts) { parts.remove(key(src, pin)) }
        scope.launch { lock.withLock { byPin = byPin - key(src, pin); save(); savePartials(); version.value++ } }
    }

    // ---------- interrupted indexing: kept and resumed ----------

    /** One folder read during an interrupted run: its songs and its subfolders. */
    class Done(val songs: List<PlEntry>, val subs: List<String>)
    /** What a run gathered so far (folder → its songs and subfolders), kept across stops and app restarts. */
    class Partial(val at: Long) {
        val folders = java.util.concurrent.ConcurrentHashMap<String, Done>()
        @Volatile var dirty = false
        fun count() = folders.values.sumOf { it.songs.size }
        fun songs() = folders.values.flatMap { it.songs }
    }
    private val parts = HashMap<String, Partial>()
    private lateinit var partFile: File

    private fun loadPartials() {
        try {
            if (!partFile.exists()) return
            val o = JSONObject(partFile.readText())
            synchronized(parts) {
                o.keys().forEach { k ->
                    val p = o.getJSONObject(k); val part = Partial(p.optLong("at"))
                    val f = p.getJSONObject("folders")
                    f.keys().forEach { u ->
                        val d = f.getJSONObject(u); val sa = d.getJSONArray("s"); val da = d.getJSONArray("d")
                        part.folders[u] = Done((0 until sa.length()).map { PlEntry.fromJson(sa.getJSONObject(it)) }, (0 until da.length()).map { da.getString(it) })
                    }
                    parts[k] = part
                }
            }
        } catch (_: Exception) {}
    }

    private val partLock = Mutex()
    private suspend fun savePartials() = withContext(Dispatchers.IO) {
        partLock.withLock {
            try {
                val o = JSONObject()
                synchronized(parts) {
                    parts.forEach { (k, p) ->
                        p.dirty = false
                        val f = JSONObject()
                        p.folders.forEach { (u, d) -> f.put(u, JSONObject().put("s", JSONArray().also { a -> d.songs.forEach { a.put(it.toJson()) } })
                            .put("d", JSONArray().also { a -> d.subs.forEach { a.put(it) } })) }
                        o.put(k, JSONObject().put("at", p.at).put("folders", f))
                    }
                }
                val tmp = File(partFile.parentFile, partFile.name + ".tmp")
                tmp.writeText(o.toString()); tmp.renameTo(partFile)
            } catch (_: Exception) {}
        }
    }

    /**
     * Interrupted folders go on by themselves once conditions allow (no question): at app start, after background
     * work is resumed, the VPN goes off, the battery is back above 15 %, or the server answers again. Checked every
     * 5 minutes while some are waiting; a server that doesn't answer is skipped quietly until the next check.
     */
    fun resumeStopped() {
        if (!app.prj007.App.uiStarted) return       // only once the app's screen was opened (13:20)
        val waiting = synchronized(parts) { parts.keys.toList() }
        if (waiting.isEmpty()) return
        val srcs = App.instance.store.current.sources
        scope.launch {
            waiting.forEach { k ->
                val s = srcs.firstOrNull { it.id == k.substringBefore('|') }
                val pin = s?.pins?.firstOrNull { key(s, it) == k }
                if (s == null || pin == null) { synchronized(parts) { parts.remove(k) }; savePartials(); return@forEach }   // pin gone
                if (k in building) return@forEach
                if (!Net.reachable(Urls.hostOnly(s.host), if (s.port > 0) s.port else s.defaultPort)) return@forEach
                build(s, pin)
            }
        }
        startWatch()
    }
    private var watch: kotlinx.coroutines.Job? = null
    private fun startWatch() {
        if (watch?.isActive == true) return
        watch = scope.launch {
            while (true) {
                kotlinx.coroutines.delay(5 * 60_000L)
                if (building.isEmpty() && !rgBusy()) { resumeStopped(); autoLan() }
            }
        }
    }

    private suspend fun crawl(src: Source, uri: String, depth: Int, files: kotlinx.coroutines.sync.Semaphore,
                              dirs: kotlinx.coroutines.sync.Semaphore, part: Partial, fresh: Boolean = false, progress: (Int) -> Unit): List<PlayItem> {
        if (depth > 12) return emptyList()
        val fk = VpnLink.unroute(uri)
        val (here, subs) = part.folders[fk]?.let { d -> d.songs.map { MusicLibrary.fromPlEntry(it) } to d.subs } ?: run {
            // The pinned folder itself can't be read (NAS off, no network): keep the old index, don't store an empty one.
            // A subfolder that can't be read while the server no longer answers: the run stops (kept, resumed later);
            // the server answers but that folder can't be read: it's left out, as before.
            val list = dirs.withPermit { Browse.list(src, uri) }.getOrElse { e ->
                if (depth == 0 || !Net.reachable(Urls.hostOnly(src.host), if (src.port > 0) src.port else src.defaultPort)) throw e
                else return emptyList()
            }
            // Tags: read once and kept (the same cache the Libraries pages use), so a rescan is quick.
            // Reindex (276): every file's tags read again, the kept ones not trusted.
            val tagged = MusicLibrary.scanTags(src, list, force = fresh, sem = files)
            // Songs in album order, then the videos (08:13: indexed the same way), by name.
            val h = MusicLibrary.playOrder(tagged.filter { it.isAudio }, Urls.nameOf(uri)).map { MusicLibrary.toPlayItem(it, src, uri) } +
                tagged.filter { it.isVideo }.sortedBy { it.name.lowercase() }.map { MusicLibrary.toPlayItem(it, src, uri) }
            val sd = tagged.filter { it.isDir }.map { it.uri }
            part.folders[fk] = Done(h.map { MusicLibrary.toPlEntry(it) }, sd.map { VpnLink.unroute(it) }); part.dirty = true
            h to sd
        }
        progress(here.size)
        val sub = kotlinx.coroutines.coroutineScope {
            subs.map { d -> async { crawl(src, VpnLink.route(d), depth + 1, files, dirs, part, fresh, progress) } }.map { it.await() }
        }
        return here + sub.flatten()
    }

    private suspend fun save() = withContext(Dispatchers.IO) {
        try {
            val o = JSONObject()
            byPin.forEach { (k, l) -> o.put(k, JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }) }
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(o.toString()); tmp.renameTo(file)
        } catch (_: Exception) {}
    }

    // ---------- local copy first ----------

    // Compiled once (2026-12-13, error log of 0.13.2: a new pattern per song — 2.5–3.4 s screen stops in the Songs list).
    private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")
    private fun norm(t: String) = t.lowercase().replace(NOT_WORD, " ").trim()

    /** Same song = same artist, album and title (case and punctuation ignored); no title → no match. */
    fun songKey(p: PlayItem): String? = if (p.title.isBlank()) null else norm(p.artist) + "|" + norm(p.album) + "|" + norm(p.title)

    fun isLocal(p: PlayItem) = p.uri.startsWith("content://") || p.uri.startsWith("file://") || p.uri.startsWith("/")

    /** Merges lists: a song both on the phone and on the network appears once — the phone file. */
    fun preferLocal(all: List<PlayItem>): List<PlayItem> {
        val localKeys = all.filter(::isLocal).mapNotNull(::songKey).toHashSet()
        return all.filter { isLocal(it) || songKey(it)?.let { k -> k !in localKeys } ?: true }.distinctBy { it.uri }
    }
}
