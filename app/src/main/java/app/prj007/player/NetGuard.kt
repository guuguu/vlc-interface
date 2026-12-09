package app.prj007.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import app.prj007.App
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Radio and the phone's connection:
 *  - Wi-Fi drops while a station plays (and the phone falls back to mobile data): playback stops and a pop-up
 *    asks to exit or go on over mobile data (with lower-bitrate favourites suggested, and a warning about FLAC);
 *  - on mobile data, the data used by the current station is counted live.
 */
object NetGuard {
    /** The phone's internet goes over mobile data right now. */
    val cellular = MutableStateFlow(false)

    /**
     * 2026-12-06 02:10 / 02:14: with no player playing (paused, stopped), the app uses no internet at all, on any
     * connection — no album pictures, no next song read ahead, no station data, no weather, no subtitles looked up by
     * themselves. The one exception: searching internet radio stations (see Net.http). Playing again (or starting to)
     * lifts it at once. [mobileOnly]: only on mobile data (background work reading the home NAS over the VPN).
     */
    fun quietNow(mobileOnly: Boolean = false): Boolean {
        if (mobileOnly && !cellular.value) return false
        val p = try { app.prj007.App.instance.player } catch (_: Throwable) { return false }
        return !(p.state.value.isPlaying || p.startingNow())
    }
    /** The phone's real connection now: "wifi" (or Ethernet), "mobile", or "" (none). */
    val link = MutableStateFlow("")
    /** Show the "Wi-Fi lost" question. */
    val ask = MutableStateFlow(false)
    /**
     * Mobile data allowed for this session ("Use NAS" on the player, or "Continue" / "Accept"): everything goes on
     * over it, no more precautions. Ends only after the player is unused for an hour (then asked again).
     */
    val mobileAllowed = MutableStateFlow(false)
    var mobileOk: Boolean get() = mobileAllowed.value; set(v) { mobileAllowed.value = v }
    /** Show the "use mobile data again?" question (player unused for an hour). */
    val idleAsk = MutableStateFlow(false)
    private const val IDLE_MS = 60 * 60_000L
    @Volatile private var lastUsed = System.currentTimeMillis()
    @Volatile private var reported = false
    private var wifi = false
    private var online = false
    private var startBytes = -1L
    private var startKey = ""
    private var startTitle = ""; private var startVia = ""; private var startAt = 0L

    /** The mobile-data report's log page (Settings → Logs → Mobile data): one line per item played on mobile data. */
    const val MOBILE_LOG = "mobile-data"
    /** This app run, on mobile data: bytes per server / station ("192.168.5.1 · NAS", "Radio Paradise" …). */
    private val viaTotals = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Where an item's data comes from, for the report: the NAS / server it's read from, or the station. */
    private fun viaOf(item: PlayItem): String = when {
        item.isRadio -> item.title
        item.uri.startsWith("smb://") || item.uri.startsWith("sftp://") ->
            item.uri.substringAfter("://").substringBefore('/').substringAfter('@') + " · " + item.uri.substringBefore("://").uppercase() +
                (if (app.prj007.sources.VpnLink.route(item.uri) != item.uri) " over the VPN" else "")
        item.uri.startsWith("http") -> item.uri.substringAfter("://").substringBefore('/')
        else -> "phone"
    }

    /** Where the item playing gets its data from (for the players' line), "" when not counted now. */
    fun currentVia(): String = startVia
    /** The item playing: its average rate on mobile data so far (kbps), 0 before 3 s. */
    fun itemKbps(): Long {
        val b = itemBytes(); val sec = (System.currentTimeMillis() - startAt) / 1000
        return if (b <= 0 || sec < 3) 0 else b * 8 / 1000 / sec
    }

    /** The mobile-data report as text: this run's totals, by source, and the last items (newest first). */
    fun mobileReport(lastN: Int = 12): String {
        val sb = StringBuilder("This app run: ").append(mobileSummary())
        val by = mobileBySource()
        if (by.isNotEmpty()) { sb.append("\n\nBy source:"); by.forEach { (v, b) -> sb.append("\n• ").append(v.ifEmpty { "?" }).append(": ").append(fmt(b)) } }
        val lines = try { app.prj007.data.ServerLog.entries(MOBILE_LOG).take(lastN) } catch (_: Exception) { emptyList() }
        if (lines.isNotEmpty()) {
            val t = java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault())
            sb.append("\n\nLast items:"); lines.forEach { e -> sb.append("\n• ").append(t.format(java.util.Date(e.at))).append("  ").append(e.message) }
        }
        sb.append("\n\nEverything: Settings → Logs → Mobile data.")
        return sb.toString()
    }

    /** "Songs 120.3 MB · radio 40.1 MB · video 0 KB" for this app run (the item playing included). */
    fun mobileSummary(): String = listOf("songs" to "Songs", "radio" to "radio", "video" to "video")
        .joinToString(" · ") { (k, n) -> "$n ${fmt(mobileTotal(k))}" }

    /** The servers / stations that used mobile data in this app run, most first. */
    fun mobileBySource(): List<Pair<String, Long>> {
        val cur = itemBytes().coerceAtLeast(0)
        val m = HashMap(viaTotals); if (startVia.isNotEmpty() && cur > 0) m.merge(startVia, cur) { a, b -> a + b }
        return m.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    fun init(ctx: Context) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
        fun read(@Suppress("UNUSED_PARAMETER") ignored: NetworkCapabilities?) {
            // The phone's real connections, under any VPN (ZeroTier, Tailscale … become the default network and hide
            // whether Wi-Fi or mobile data carries them).
            @Suppress("DEPRECATION")
            val real = try { cm.allNetworks.mapNotNull { cm.getNetworkCapabilities(it) }
                .filter { !it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } } catch (_: Exception) { emptyList() }
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            val w = real.any { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) }
            val c = !w && real.any { it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) }
            val wasWifi = wifi
            val on = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true || real.isNotEmpty()
            val wasOn = online
            // Wi-Fi → mobile data, or the connection dropped: the radio recording is held — kept if the connection is
            // back within the radio buffer and nothing is missing, else deleted. Wi-Fi back: decided / started again.
            if ((wasWifi && !w) || (wasOn && !on)) try { app.prj007.sources.RadioCapture.netLost() } catch (_: Exception) {}
            if (w && on && (!wasWifi || !wasOn)) try { app.prj007.sources.RadioCapture.netBack() } catch (_: Exception) {}
            online = on
            wifi = w; cellular.value = c
            link.value = if (w) "wifi" else if (real.any { it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) }) "mobile" else ""
            if (wasWifi && !w) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ wifiLost() }, 800)
            if (!wasWifi && w) android.os.Handler(android.os.Looper.getMainLooper()).post { wifiBack() }
            // 2026-11-30 20:07: the connection gone (no network, or Wi-Fi gone for home-network work) — a ReplayGain scan
            // or indexing of network folders pauses, its state kept; back, it goes on.
            if ((wasOn && !on) || (wasWifi && !w)) android.os.Handler(android.os.Looper.getMainLooper()).post { netDropped() }
            if (on && w && (!wasOn || !wasWifi)) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ netBack() }, 3000)
        }
        read(cm.getNetworkCapabilities(cm.activeNetwork))
        watch()
        try {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = read(caps)
                override fun onLost(network: Network) = read(cm.getNetworkCapabilities(cm.activeNetwork))
            })
            // Wi-Fi / mobile data changing under a VPN doesn't change the default network: watched on their own too.
            cm.registerNetworkCallback(android.net.NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = read(null)
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = read(null)
                override fun onLost(network: Network) = read(null)
            })
        } catch (_: Exception) {}
    }

    /** What was stopped when Wi-Fi went (shown in the pop-up). */
    val stopped = MutableStateFlow<List<String>>(emptyList())
    /** The player was stopped by the Wi-Fi-lost pop-up (not by you). */
    @Volatile var stoppedPlayback = false; private set
    private var pausedWork = false

    /** On mobile data and not allowed there: anything that needs internet waits. */
    fun blocked(): Boolean = cellular.value && !mobileOk

    /**
     * Needs internet: radio and web addresses (http, https, WebDAV, FTP), and network shares on hosts outside the
     * home network. Phone files and LAN shares (private addresses, .local, plain names) don't.
     */
    fun needsInternet(uri: String): Boolean {
        val u = uri.lowercase()
        if (u.startsWith("content://") || u.startsWith("file://") || u.startsWith("/")) return false
        // No Wi-Fi: anything not on the phone goes over mobile data (home servers only through the VPN).
        if (cellular.value) return true
        if (Regex("^(https?|ftps?|dav|davs|mms|rtsp|rtmp)://").containsMatchIn(u)) return true
        val host = android.net.Uri.parse(uri).host ?: return false
        // A home server reached through the VPN counts as internet only on mobile data (on any Wi-Fi it doesn't).
        if (cellular.value && app.prj007.sources.VpnLink.routeHost(host) != host) return true
        return !(Regex("^(10\\.|192\\.168\\.|172\\.(1[6-9]|2\\d|3[01])\\.|127\\.|169\\.254\\.)").containsMatchIn(host) ||
            host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home") || !host.contains('.'))
    }

    /**
     * Wi-Fi gone, mobile data in use: what needs internet stops (playback of a station / web file, ReplayGain scans
     * and indexing of internet files, radio recording, picture and link look-ups); a pop-up says what stopped.
     * Phone and LAN work goes on.
     */
    private fun wifiLost() {
        if (mobileOk || !cellular.value) return
        val p = App.instance.player
        val s = p.state.value
        val list = ArrayList<String>()
        val item = s.item
        // Wi-Fi → mobile data while playing (radio too): paused and asked, as before. A station started on mobile
        // data plays without waiting; the player shows it's on mobile data and counts it.
        if (item != null && s.isPlaying && (item.isRadio || needsInternet(item.uri))) {
            stoppedPlayback = true; p.pause()
            list += (if (item.isRadio) "Radio: " else "Playing: ") + item.title
        }
        val rg = app.prj007.sources.RgScanner
        if (rg.state.value.running && rg.currentNeedsInternet()) { list += "ReplayGain scan (queue kept)" }
        if (app.prj007.sources.NetIndex.internetBusy()) list += "Indexing of internet folders"
        if (rg.state.value.running && rg.currentNeedsInternet() || app.prj007.sources.NetIndex.internetBusy()) {
            if (!BackgroundWork.paused.value) { BackgroundWork.pause(); pausedWork = true }
        }
        // Radio recording (for saving songs) stops by itself on mobile data.
        // ("Always" in Settings: the recording goes on over mobile data — your choice.)
        if (item?.isRadio == true && App.instance.store.current.settings.radioCapture == "wifi") list += "Radio recording for saving songs"
        if (list.isEmpty()) return
        list += "Picture and song-link downloads"
        app.prj007.data.ServerLog.log("network", "wifi-lost", "", "", false, "Wi-Fi lost: stopped what needs internet", list.joinToString(" · "))
        stopped.value = list
        ask.value = true
    }

    /**
     * Mobile data and nothing playing (2026-12-06): background work that reads over the network (a ReplayGain scan,
     * indexing — the home NAS over the VPN too) pauses, kept; it goes on when something plays or Wi-Fi is back.
     */
    @Volatile private var quietPaused = false
    private fun quietWork() {
        val q = quietNow(mobileOnly = true)
        val rg = app.prj007.sources.RgScanner
        val busy = (rg.state.value.running && rg.currentUsesNetwork()) || app.prj007.sources.NetIndex.busy.value.isNotEmpty()
        if (q && busy && !BackgroundWork.paused.value) {
            BackgroundWork.pause(); quietPaused = true
            app.prj007.data.ServerLog.log("network", "quiet", "", "", true, "Mobile data and nothing playing: network background work paused (kept)")
        } else if (!q && quietPaused) {
            quietPaused = false
            if (BackgroundWork.paused.value) BackgroundWork.resume()
        }
    }

    /** The connection went: network background work pauses (kept) instead of failing file after file. */
    private fun netDropped() {
        val rg = app.prj007.sources.RgScanner
        val scan = rg.state.value.running && rg.currentUsesNetwork()
        val idx = app.prj007.sources.NetIndex.busy.value.isNotEmpty()
        if ((scan || idx) && !BackgroundWork.paused.value) {
            BackgroundWork.pause(); pausedWork = true
            app.prj007.data.ServerLog.log("network", "lost", "", "", false, "Connection lost: " +
                listOfNotNull(if (scan) "ReplayGain scan" else null, if (idx) "indexing" else null).joinToString(" and ") + " paused — kept, goes on when it's back")
        }
    }

    /** The connection back (Wi-Fi): paused work goes on, interrupted indexing resumes now (not in 5 minutes). */
    private fun netBack() {
        if (pausedWork) { pausedWork = false; BackgroundWork.resume() }
        try { app.prj007.sources.NetIndex.recheckReachable(); app.prj007.sources.NetIndex.resumeStopped() } catch (_: Exception) {}
    }

    /** Wi-Fi back: work paused because of it goes on (playback stays stopped until you press play). */
    private fun wifiBack() {
        if (pausedWork) { pausedWork = false; BackgroundWork.resume() }
        stoppedPlayback = false
        if (ask.value) ask.value = false
    }

    /** "Continue on mobile data": everything goes on over mobile data until Wi-Fi is back. */
    fun goOnMobile() {
        mobileOk = true; ask.value = false; lastUsed = System.currentTimeMillis()
        if (stoppedPlayback) { stoppedPlayback = false; App.instance.player.replayCurrent() }
        if (pausedWork) { pausedWork = false; BackgroundWork.resume() }
    }

    /**
     * "Use NAS" on the player: you know mobile data is used and you're fine with it — for this session everything
     * goes on (network songs, NAS through the VPN, radio, background work, pictures and links), no more questions.
     */
    fun useNas(ctx: Context) {
        lastUsed = System.currentTimeMillis()
        val p = App.instance.player
        val wasBlocked = p.state.value.error.startsWith(BLOCKED)
        goOnMobile(); idleAsk.value = false
        val v = app.prj007.sources.VpnLink
        v.clearSkip()
        if (v.useNas.value.isEmpty()) v.setUse(v.lastUsed.ifEmpty { v.lanServers().map { it.id }.toSet() })
        // Home servers are reached through the VPN: open it if it's off (the subnet check asks again if still needed).
        if (!v.vpnUp.value && App.instance.store.current.sources.any { it.zone == app.prj007.data.Zone.LAN && it.proto == "smb" }) {
            android.widget.Toast.makeText(ctx, v.startVpn(ctx), android.widget.Toast.LENGTH_LONG).show(); v.retryLater()
        }
        if (wasBlocked) p.replayCurrent()
        app.prj007.data.ServerLog.log("network", "use-nas", "", "", true, "Mobile data allowed for this session (Use NAS)")
    }

    /** "Use NAS" with the chosen servers (from the button's list); empty = stop using the NAS. */
    fun useNas(ctx: Context, ids: Set<String>) {
        val v = app.prj007.sources.VpnLink
        if (ids.isEmpty()) { v.setUse(emptySet()); mobileOk = false; return }
        v.setUse(ids); useNas(ctx)
        // No "Wi-Fi or mobile data?" question any more (2026-11-29 00:42): over the VPN only playback, whatever the network.
    }

    /** Error shown on a song that waits for "Use NAS". */
    const val BLOCKED = "Waiting for “Use NAS”:"

    /** Answer to the hour-idle question. Accept: as "Use NAS". Deny: only phone files; what needs internet stops. */
    fun idleAnswer(ctx: Context, accept: Boolean) {
        idleAsk.value = false
        if (accept) { useNas(ctx); return }
        mobileOk = false; lastUsed = System.currentTimeMillis(); app.prj007.sources.VpnLink.setUse(emptySet())
        stopInternet()
    }

    /** Without Wi-Fi and not allowed: playback that needs internet pauses, network background work waits. */
    private fun stopInternet() {
        val p = App.instance.player
        val s = p.state.value
        val item = s.item
        if (item != null && s.isPlaying && !item.isRadio && needsInternet(item.uri)) { stoppedPlayback = true; p.pause() }
        val rg = app.prj007.sources.RgScanner
        if ((rg.state.value.running && rg.currentNeedsInternet() || app.prj007.sources.NetIndex.internetBusy()) && !BackgroundWork.paused.value) {
            BackgroundWork.pause(); pausedWork = true
        }
    }

    /**
     * Every 30 s: the player in use keeps the session; unused (not playing) for an hour, mobile data has to be
     * allowed again (asked only when on mobile data). Without Wi-Fi and not allowed, network background work waits.
     */
    private fun watch() {
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        // Counted every 2 s also with no player on screen (the screen off, another page): each item gets its own bytes.
        h.postDelayed(object : Runnable {
            override fun run() { try { if (cellular.value || startBytes >= 0) itemBytes() } catch (_: Exception) {}; h.postDelayed(this, Idle.period(h, this, 2_000)) }
        }, 2_000)
        h.postDelayed(object : Runnable {
            override fun run() {
                try {
                    val now = System.currentTimeMillis()
                    if (App.instance.player.state.value.isPlaying) lastUsed = now
                    // Playing session over (an hour without playing): the network transfer report, once.
                    if (now - lastUsed >= IDLE_MS && !reported) { reported = true; app.prj007.sources.ParallelFetch.report() }
                    if (now - lastUsed < IDLE_MS) reported = false
                    if (now - lastUsed >= IDLE_MS) radioNoticed = false          // a new play session: told again
                    if (!cellular.value) radioNoticed = false                  // back on Wi-Fi: told again next time on mobile
                    if (mobileOk && now - lastUsed >= IDLE_MS) {
                        mobileOk = false; app.prj007.sources.VpnLink.useNas.value = emptySet()
                        app.prj007.data.ServerLog.log("network", "idle", "", "", true, "Player unused for an hour: mobile data has to be allowed again")
                        if (cellular.value) idleAsk.value = true
                    }
                    if (blocked()) stopInternet()
                    quietWork()
                } catch (_: Exception) {}
                h.postDelayed(this, 30_000)
            }
        }, 5_000)
    }

    /** "Stay stopped": the pop-up closes, nothing over mobile data. */
    fun stayStopped() { ask.value = false }

    /**
     * Data used on mobile data since the item playing started (bytes), any player (2026-11-29 01:51: songs and videos
     * show it like the radio), or -1 when not on mobile data. What each item used is added to its player's total.
     */
    @Volatile private var startKind = ""
    private val kindTotals = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun kindOf(item: PlayItem) = if (item.isRadio) "radio" else if (item.isMusic) "songs" else "video"

    @Synchronized fun itemBytes(): Long {
        val item = App.instance.player.state.value.item
        val now = TrafficStats.getUidRxBytes(android.os.Process.myUid()).takeIf { it >= 0 } ?: return -1
        fun close() {
            if (startBytes >= 0 && startKind.isNotEmpty()) {
                val used = (now - startBytes).coerceAtLeast(0)
                kindTotals.merge(startKind, used) { a, b -> a + b }
                // The mobile-data report (2026-12-07 01:04): what this item used, from where, how long, at what rate.
                if (used >= 64 * 1024) {
                    viaTotals.merge(startVia, used) { a, b -> a + b }
                    val sec = ((System.currentTimeMillis() - startAt) / 1000).coerceAtLeast(1)
                    try {
                        app.prj007.data.ServerLog.log(MOBILE_LOG, startKind, startVia, "", true,
                            "$startTitle: ${fmt(used)} in ${sec / 60}:${"%02d".format(sec % 60)} (≈ ${used * 8 / 1000 / sec} kbps) — $startVia", startKey)
                    } catch (_: Exception) {}
                }
            }
            startBytes = -1; startKey = ""; startKind = ""; startVia = ""; startTitle = ""
        }
        if (!cellular.value || item == null) { close(); return -1 }
        if (item.uri != startKey || startBytes < 0) {
            close(); startKey = item.uri; startKind = kindOf(item); startBytes = now
            startTitle = item.title; startVia = viaOf(item); startAt = System.currentTimeMillis()
        }
        return now - startBytes
    }

    /** All that [kind] ("radio", "songs", "video") used on mobile data in this app run, the item playing included. */
    fun mobileTotal(kind: String): Long {
        val cur = itemBytes().coerceAtLeast(0)
        return (kindTotals[kind] ?: 0L) + if (startKind == kind) cur else 0L
    }

    /** Data used by the playing station since it started on mobile data (bytes), or -1 when not a station / not on mobile data. */
    fun stationBytes(): Long { val b = itemBytes(); return if (App.instance.player.state.value.item?.isRadio == true) b else -1 }

    /** Radio started on mobile data: told once at the beginning of the play session (3 s note). */
    val radioMobileNotice = MutableStateFlow("")
    @Volatile private var radioNoticed = false

    /** A station starts: on mobile data, the first one of the play session is announced (with the data it uses). */
    fun radioStarted(item: PlayItem) {
        if (!cellular.value || radioNoticed) return
        radioNoticed = true
        val st = App.instance.store.current.stations.firstOrNull { it.url == item.uri }
        val kbps = st?.let { bitrateOf(it.meta) } ?: 0
        val perHour = if (kbps > 0) " — about ${kbps * 3600L / 8 / 1024} MB per hour at $kbps kbps" else ""
        radioMobileNotice.value = "Radio is playing over mobile data$perHour. The data used is shown under the station."
    }

    /** Radio over mobile data since the app started (all stations, the playing one included). */
    fun radioMobileTotal(): Long = mobileTotal("radio")

    /** "1.2 MB" style. */
    fun fmt(b: Long): String = when {
        b >= 1L shl 30 -> "%.2f GB".format(java.util.Locale.US, b / 1073741824.0)
        b >= 1L shl 20 -> "%.1f MB".format(java.util.Locale.US, b / 1048576.0)
        else -> "${b / 1024} KB"
    }

    /** Bitrate written in a station's details ("128 kbps MP3 …"), 0 if unknown. */
    fun bitrateOf(meta: String): Int = Regex("""(\d{2,4})\s*kbps""", RegexOption.IGNORE_CASE).find(meta)?.groupValues?.get(1)?.toIntOrNull() ?: 0
}
