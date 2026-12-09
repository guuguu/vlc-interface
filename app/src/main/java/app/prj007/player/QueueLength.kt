package app.prj007.player

import android.net.Uri
import app.prj007.App
import app.prj007.data.TagCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Length of every item of the queue, for "Queue › total" on the song and video players (2026-11-29 15:17: the
 * whole queue's length always shown — it showed "9 s" because most items had no length noted).
 *
 * A length comes, first found first: the item's own (from its folder listing / playlist), the tag cache, the player
 * (an item that played), else it is looked up in the background — phone songs from Android's media library, network
 * items by libVLC reading their header (at home only: over the VPN nothing but playing). Found lengths go into the
 * tag cache, so they're known next time.
 */
object QueueLength {
    private val known = ConcurrentHashMap<String, Long>()
    private val asked: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** Bumped when a length is found, so the total is drawn again. */
    val changed = MutableStateFlow(0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var running = false
    private val waiting = java.util.concurrent.ConcurrentLinkedDeque<PlayItem>()
    @Volatile private var netFails = 0
    @Volatile private var netRestUntil = 0L

    /** The item's length in ms, or -1 when not known yet (a lookup is started for it). */
    fun of(item: PlayItem): Long {
        if (item.endMs > 0) return (item.endMs - item.startMs).coerceAtLeast(0)
        if (item.durationMs > 0) return item.durationMs
        known[item.uri]?.let { return it }
        TagCache.get(item.uri)?.durationMs?.takeIf { it > 0 }?.let { known[item.uri] = it; return it }
        if (item.isRadio) return 0
        if (asked.add(item.uri)) { waiting.add(item); kick() }
        return -1
    }

    /** The player measured an item's length (it played). */
    fun noteLength(uri: String, ms: Long) {
        if (ms <= 0 || known[uri] == ms) return
        known[uri] = ms; changed.value++
    }

    private fun kick() {
        if (running) return
        running = true
        scope.launch {
            try {
                // Phone capabilities (2026-12-09): in batches of 20, each when the phone allows background work (not hot,
                // battery not low, no Battery Saver) and it is this kind's turn among the background jobs; the screen's
                // total is refreshed once per batch, not after every song.
                while (waiting.isNotEmpty()) {
                    app.prj007.phone.Governor.waitOk()
                    var found = false
                    app.prj007.phone.Governor.jobs.acquire()
                    try {
                        for (n in 0 until 20) {
                            val it = waiting.pollFirst() ?: break
                            val ms = try { lookUp(it) } catch (_: Exception) { 0L }
                            if (ms > 0) {
                                known[it.uri] = ms; found = true
                                // Only added to tags already cached (an empty entry would hide the song's real tags from listings).
                                try { TagCache.get(it.uri)?.let { t -> TagCache.put(it.uri, t.copy(durationMs = ms)) } } catch (_: Exception) {}
                            }
                        }
                    } finally { app.prj007.phone.Governor.jobs.release() }
                    if (found) changed.value++
                    kotlinx.coroutines.delay(500)
                }
            } finally { running = false; if (waiting.isNotEmpty()) kick() }
        }
    }

    private fun lookUp(item: PlayItem): Long {
        val u = item.uri
        val ctx = App.instance
        if (u.startsWith("content://")) {
            ctx.contentResolver.query(Uri.parse(u), arrayOf(android.provider.MediaStore.MediaColumns.DURATION), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0).takeIf { it > 0 }?.let { return it }
            }
            val r = android.media.MediaMetadataRetriever()
            return try { r.setDataSource(ctx, Uri.parse(u)); r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0 }
                finally { try { r.release() } catch (_: Exception) {} }
        }
        if (u.startsWith("file://") || u.startsWith("/")) {
            val r = android.media.MediaMetadataRetriever()
            return try { r.setDataSource(if (u.startsWith("/")) u else Uri.parse(u).path); r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0 }
                finally { try { r.release() } catch (_: Exception) {} }
        }
        // Network: only at home (over the VPN nothing but playing), and only while its NAS can be used now.
        if (app.prj007.sources.VpnLink.overVpn(u)) return 0
        // Phone capabilities (2026-12-09): network look-ups only on Wi-Fi or while charging; asked again later.
        if (!app.prj007.phone.Governor.charging && app.prj007.player.NetGuard.cellular.value) { asked.remove(item.uri); return 0 }
        if (app.prj007.sources.NetIndex.blockedNow(item)) return 0
        // 2026-12-06 16:29: two network reads in a row that didn't finish (the NAS not sending files) → network lookups
        // rest 3 minutes; those items are asked again later.
        if (System.currentTimeMillis() < netRestUntil) { asked.remove(item.uri); return 0 }
        val lib = App.instance.player.libVlc
        val url = when {
            u.startsWith("smb://") && app.prj007.sources.SftpAccess.viaSftp(item) != null -> {
                val sa = app.prj007.sources.SftpAccess; val s = sa.viaSftp(item)!!
                app.prj007.sources.Sftp.urlFor(sa.toSftp(s, u), sa.user(s), sa.pass(s))
            }
            u.startsWith("sftp://") -> app.prj007.sources.Sftp.urlFor(item, fill = false)
            item.smbVersion == "SMB1" && u.startsWith("smb://") -> app.prj007.sources.SmbBridge.urlFor(u, "SMB1", item.user, item.password, item.domain)
            else -> app.prj007.sources.VpnLink.route(u)
        }
        val m = org.videolan.libvlc.Media(lib, Uri.parse(url))
        if (u.startsWith("smb://") && item.user.isNotEmpty()) { m.addOption(":smb-user=${item.user}"); m.addOption(":smb-pwd=${item.password}") }
        // A read that doesn't finish (NAS not answering): the Media is released later, not under libVLC's feet.
        var done = false
        return try {
            done = VlcRelease.parse(m)
            if (done) netFails = 0 else if (++netFails >= 2) { netFails = 0; netRestUntil = System.currentTimeMillis() + 180_000L; asked.remove(item.uri) }
            if (done) m.duration.coerceAtLeast(0) else 0
        } finally { VlcRelease.release(m, done) }
    }
}
