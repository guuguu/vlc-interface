package app.prj007.sources.net

import android.net.Uri
import app.prj007.App
import app.prj007.data.Source
import app.prj007.player.PlayItem
import app.prj007.sources.Urls
import app.prj007.sources.library.MusicLibrary

/**
 * How the app works with a Samba share: through Samba, through SFTP, or Auto — Samba at home on the LAN, SFTP over
 * the VPN (requested 2026-11-29 13:29). The share stays one location: lists, queue, playlists, index and ReplayGain keep
 * its smb:// addresses; only reading goes through SFTP, at the SSH folder that matches the share (e.g. Samba
 * "Transcend" = SFTP "/mnt/Transcend").
 */
object SftpAccess {
    const val SMB = "smb"; const val SFTP = "sftp"; const val AUTO = "auto"

    /** SFTP set up for this share (a folder for the share is needed to map its files). */
    fun ready(s: Source): Boolean = s.proto == "smb" && s.sftpRoot.isNotBlank()

    /** What is used for [s] right now: "smb" or "sftp". */
    fun now(s: Source): String = when {
        !ready(s) -> SMB
        s.access == SFTP -> SFTP
        s.access == AUTO -> if (VpnLink.atHome(s)) SMB else SFTP
        else -> SMB
    }

    /** The share's entry, when it's read through SFTP now. */
    fun viaSftp(item: PlayItem): Source? {
        if (!item.uri.startsWith("smb://")) return null
        val s = try { MusicLibrary.sourceOf(item) } catch (_: Exception) { null } ?: serverOf(item.uri) ?: return null
        return s.takeIf { now(it) == SFTP }
    }
    fun viaSftp(uri: String): Source? = if (!uri.startsWith("smb://")) null else serverOf(uri)?.takeIf { now(it) == SFTP }

    private fun serverOf(uri: String): Source? {
        val h = (try { Uri.parse(uri).host } catch (_: Exception) { null } ?: return null).lowercase()
        val all = try { App.instance.store.current.sources } catch (_: Exception) { return null }
        return all.firstOrNull { it.proto == "smb" && (listOf(it.host, it.vpnHost) + it.altHosts).any { a -> Urls.hostOnly(a).equals(h, true) } }
    }

    fun user(s: Source) = s.sftpUser.ifBlank { s.user }
    fun pass(s: Source) = if (s.sftpUser.isBlank()) s.password else s.sftpPassword
    private fun portPart(s: Source) = if (s.sftpPort > 0 && s.sftpPort != 22) ":${s.sftpPort}" else ""
    private fun encRoot(s: Source) = "/" + s.sftpRoot.trim('/').split('/').filter { it.isNotEmpty() }.joinToString("/") { Uri.encode(it) }

    /** smb://host/Share/rest → sftp://address-now/<root>/rest. */
    fun toSftp(s: Source, smbUri: String): String {
        val m = Regex("^smb://(?:[^/@]*@)?[^/]+(?:/([^/]+))?(/.*)?$").find(smbUri) ?: return smbUri
        val rest = m.groupValues[2]
        val host = Urls.hostOnly(VpnLink.hostNow(s)).substringBefore(':')
        return "sftp://$host${portPart(s)}${encRoot(s).trimEnd('/')}$rest"
    }

    /** Back: a listed sftp:// address under [sftpBase] → the same place under [smbBase]. */
    fun toSmb(sftpBase: String, smbBase: String, sftpUri: String): String =
        if (sftpUri.startsWith(sftpBase)) smbBase.trimEnd('/') + "/" + sftpUri.removePrefix(sftpBase).trimStart('/') else sftpUri

    /** A copy of [item] pointing at its SFTP address with the SFTP login (for the bridge and copies). */
    fun asSftpItem(s: Source, item: PlayItem): PlayItem = item.copy(uri = toSftp(s, item.uri), user = user(s), password = pass(s))

    /**
     * Once: a NAS saved twice — the Samba share and a separate SFTP entry with one of its addresses — becomes one
     * location (answer 2026-11-29 13:29: merge). The SFTP login and the SSH folder of the share go into the Samba
     * entry, set to Auto; songs of the SFTP entry in playlists are moved to the share; the SFTP entry is removed.
     */
    fun mergeTwins() {
        val store = App.instance.store
        val st = store.current
        val sftps = st.sources.filter { it.proto == "sftp" }
        if (sftps.isEmpty()) return
        fun hosts(x: Source) = (listOf(x.host, x.vpnHost) + x.altHosts).map { Urls.hostOnly(it).substringAfter('@').substringBefore(':').lowercase() }.filter { it.isNotBlank() }.toSet()
        var sources = st.sources
        val moves = ArrayList<Triple<Source, Source, String>>()     // (sftp entry, smb share, sftp root)
        for (f in sftps) {
            val share = sources.firstOrNull { it.proto == "smb" && it.sftpRoot.isBlank() && hosts(it).any { a -> a in hosts(f) } } ?: continue
            val shareName = shareOf(share) ?: continue
            // The SSH folder of the share: the part of the SFTP entry's paths up to the share's name (/mnt/Transcend).
            val paths = (f.pins + f.path).map { Uri.decode(it.substringAfter("://").substringAfter('/', "")) }.map { "/" + it.trim('/') }
            val root = paths.firstNotNullOfOrNull { p ->
                val segs = p.split('/'); val i = segs.indexOfFirst { it.equals(shareName, true) }
                if (i > 0) segs.take(i + 1).joinToString("/") else null
            } ?: continue
            val merged = share.copy(access = AUTO, sftpRoot = root, sftpPort = if (f.port > 0) f.port else 22, sftpUser = f.user, sftpPassword = f.password,
                altHosts = (share.altHosts + (hosts(f) - hosts(share))).distinct())
            sources = sources.map { if (it.id == share.id) merged else it }.filter { it.id != f.id }
            moves += Triple(f, merged, root)
        }
        if (moves.isEmpty()) return
        /** (uri, sourceId, folderKey) of an SFTP-entry song → the same song on the share, or null. */
        fun move(uri: String, sourceId: String, folderKey: String): Triple<String, String, String>? {
            for ((f, sh, root) in moves) {
                if (!uri.startsWith("sftp://") || !(sourceId == f.id || hosts(f).contains((Uri.parse(uri).host ?: "").lowercase()))) continue
                val path = Uri.decode(Uri.parse(uri).encodedPath ?: continue)
                if (!path.startsWith(root, true)) continue
                val rest = path.substring(root.length).trim('/').split('/').filter { it.isNotEmpty() }.joinToString("/") { Uri.encode(it) }
                val smb = "smb://" + Urls.hostOnly(sh.host) + "/" + Uri.encode(shareOf(sh)!!) + (if (rest.isEmpty()) "" else "/$rest")
                return Triple(smb, sh.id, if (folderKey.isEmpty()) "" else smb.substringBeforeLast('/'))
            }
            return null
        }
        store.update { s -> s.copy(sources = sources, playlists = s.playlists.map { p -> p.copy(items = p.items.map { e ->
            move(e.uri, e.sourceId, e.folderKey)?.let { (u, id, fk) -> e.copy(uri = u, sourceId = id, folderKey = fk) } ?: e }) }) }
        try { app.prj007.player.QueueKeeper.remap { u, id, fk -> move(u, id, fk) } } catch (_: Exception) {}
        for ((f, sh, root) in moves) app.prj007.data.ServerLog.log(Urls.hostOnly(sh.host), "merge", "SFTP", f.user, true,
            "SFTP entry ${f.name.ifBlank { f.host }} merged into ${sh.name.ifBlank { sh.host }}: Access Auto, SSH folder $root")
    }

    /** The Samba share's name (first part of its path / pins). */
    fun shareOf(s: Source): String? =
        (listOf(s.path) + s.pins).map { Uri.decode(it.substringAfter("://", it).let { p -> if (it.contains("://")) p.substringAfter('/', "") else p }).trim('/') }
            .firstOrNull { it.isNotBlank() }?.substringBefore('/')
}
