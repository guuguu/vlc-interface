package app.prj007.ui

import android.content.Context
import app.prj007.App
import app.prj007.alarm.AlarmGlobal
import app.prj007.alarm.Alarms
import app.prj007.alarm.ClockAspect
import app.prj007.data.Settings
import app.prj007.player.EqProfiles
import org.json.JSONObject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height

/**
 * Export / import of one settings page (request 299, 2026-12-14 15:18): the two buttons in a settings page's header.
 * The file names its page (and its pages' name, the phone and the time) and holds only that page's settings — found in
 * the page's code by tools/gen_page_keys.py (PageKeys.kt), so new settings join their page's file by themselves. A file
 * is taken in only on its own page: elsewhere it's refused, with the way to its page.
 *
 * Pages: the main settings pages (their main settings; Audio also the sound of the output in use), Helpers (and the
 * Helpers switch), Alarm clock (its settings, not the alarms), Clock aspect, Visualisation, the equaliser pages (the
 * profiles, as their own Export / Import). Passwords and keys are never in these files.
 */
object PageIO {
    const val FORMAT = "prj007-page-settings"

    /** Page ids with the buttons, and their names. */
    val NAMES = linkedMapOf(
        "main" to "Settings", "audio" to "Audio", "playback" to "Playback & gestures", "video" to "Video", "subs" to "Subtitles", "radio" to "Radio",
        "look" to "Look", "library" to "Library & files", "network" to "Network, NAS and VPN", "vis" to "Visualisation",
        "logs" to "Logs", "helpers" to "Helpers", "alarm" to "Alarm clock", "clock" to "Clock aspect", "eq" to "Equaliser profiles",
    )

    /** A settings page's id for the header buttons; null = no buttons on it. */
    fun pageOf(s: Screen): String? = when (s) {
        is Screen.Settings -> "main"
        is Screen.SoundSettings -> "audio"
        is Screen.SettingsGroup -> s.id.takeIf { it in NAMES }
        is Screen.AlarmSettings -> "alarm"
        is Screen.ClockAspect -> "clock"
        is Screen.EqSettings, is Screen.EqCalibrate -> "eq"
        else -> null
    }

    fun open(id: String, nav: Navigator) {
        when (id) {
            "main" -> SettingsNav.toMain(nav)
            "alarm" -> nav.go(Screen.AlarmSettings)
            "clock" -> nav.go(Screen.ClockAspect)
            "eq" -> nav.go(Screen.EqSettings())
            else -> nav.go(Screen.SettingsGroup(id))
        }
    }

    private fun device(): String = try { App.instance.output.active?.name ?: "" } catch (_: Exception) { "" }
    private val same: (String) -> String = { it }

    /** File name: prj007-settings_<page>_<phone>_<yyyyMMdd-HHmm>.json */
    fun fileName(ctx: Context, id: String) = "prj007-settings_" + id + "_" + phoneFileName(ctx) + "_" + app.prj007.util.Fmt.at("yyyyMMdd-HHmm", us = true) + ".json"

    /** This page's values now. */
    private fun values(id: String): JSONObject {
        val st = App.instance.store.current
        val o = JSONObject()
        PAGE_KEYS[id]?.let { keys -> val all = st.settings.toJson(same); keys.forEach { k -> if (all.has(k)) o.put(k, all.get(k)) } }
        PAGE_GLOBAL_KEYS[id]?.takeIf { it.isNotEmpty() }?.let { keys ->
            val g = Alarms.current.global.toJson(); val gv = JSONObject(); keys.forEach { k -> if (g.has(k)) gv.put(k, g.get(k)) }; o.put("_alarmGlobal", gv)
        }
        when (id) {
            "audio" -> device().takeIf { it.isNotEmpty() }?.let { d ->
                o.put("_device", JSONObject().put("name", d)
                    .put("preamp", (st.devicePreamp[d] ?: 0f).toDouble()).put("balance", st.deviceBalance[d] ?: 0)
                    .put("loudFrom", st.deviceLoudFrom[d] ?: 80).put("treble", (st.deviceTreble[d] ?: 0f).toDouble()).put("loud", (st.deviceLoud[d] ?: 0f).toDouble())
                    .put("spatial", st.deviceSpatial[d] ?: -40).put("spatialMode", if (d in st.deviceSpatialCompact) "compact" else "wide").put("spatialCorr", st.deviceSpatialCorr[d] ?: 0))
            }
            "clock" -> o.put("_aspect", Alarms.current.aspect.toJson())
            "vis" -> o.put("_vis", Alarms.exportVis())
            "eq" -> o.put("_eq", JSONObject(EqProfiles.exportJson()))
            "subs" -> o.put("_subStyle", st.subStyle.toJson())          // the subtitles' look (368)
        }
        return o
    }

    fun export(ctx: Context, id: String): String = JSONObject().put("format", FORMAT).put("version", 1).put("page", id).put("pageName", NAMES[id] ?: id)
        .put("app", App.VERSION).put("phone", phoneFileName(ctx)).put("savedAt", System.currentTimeMillis()).put("values", values(id)).toString(2)

    class Preview(val ok: Boolean, val error: String = "", val page: String = "", val pageName: String = "", val changes: Int = 0, val total: Int = 0,
                  val savedAt: Long = 0, val app: String = "", val phone: String = "", val device: String = "", val values: JSONObject? = null)

    /** A file read for page [id]: whose it is and how many of this page's settings it changes. */
    fun preview(id: String, text: String): Preview = try {
        val r = JSONObject(text)
        val fmt = r.optString("format")
        when {
            fmt == "prj007-setup" || fmt == "vlc-interface-setup" -> Preview(false, "This is a whole setup file: import it on Settings → Export & import.")
            fmt != FORMAT -> Preview(false, "Not a prj007 settings page file.")
            else -> {
                val page = r.optString("page"); val v = r.optJSONObject("values") ?: JSONObject()
                val now = values(id)
                var changes = 0; var total = 0
                fun cmp(a: JSONObject?, b: JSONObject?) { if (a == null) return; a.keys().forEach { k -> total++; if (b == null || !b.has(k) || b.get(k).toString() != a.get(k).toString()) changes++ } }
                if (page == id) {
                    val plain = JSONObject(); v.keys().forEach { k -> if (!k.startsWith("_") && PAGE_KEYS[id]?.contains(k) == true) plain.put(k, v.get(k)) }
                    cmp(plain, now)
                    cmp(v.optJSONObject("_alarmGlobal"), now.optJSONObject("_alarmGlobal"))
                    v.optJSONObject("_device")?.let { d -> val c = JSONObject(d.toString()); c.remove("name"); val n = now.optJSONObject("_device")?.let { JSONObject(it.toString()) }; n?.remove("name"); cmp(c, n) }
                    if (v.has("_aspect")) cmp(v.optJSONObject("_aspect"), now.optJSONObject("_aspect"))
                    if (v.has("_subStyle")) cmp(v.optJSONObject("_subStyle"), now.optJSONObject("_subStyle"))
                    if (v.has("_vis")) { total++; if (v.optJSONObject("_vis")?.optJSONObject("vis")?.toString() != now.optJSONObject("_vis")?.optJSONObject("vis")?.toString()) changes++ }
                    if (v.has("_eq")) { val n = try { EqProfiles.readFile(v.getJSONObject("_eq").toString()).size } catch (_: Exception) { 0 }; total = n; changes = n }
                }
                Preview(true, page = page, pageName = r.optString("pageName", NAMES[page] ?: page), changes = changes, total = total,
                    savedAt = r.optLong("savedAt"), app = r.optString("app"), phone = r.optString("phone"),
                    device = v.optJSONObject("_device")?.optString("name") ?: "", values = v)
            }
        }
    } catch (e: Exception) { Preview(false, "Couldn't read the file: ${e.message}") }

    /** The file's values put on page [id] only. Returns what was done. */
    fun apply(id: String, p: Preview): String {
        val v = p.values ?: return "Nothing to import"
        if (p.page != id) return "Not this page's file"
        PAGE_KEYS[id]?.let { keys ->
            val st = App.instance.store
            val merged = st.current.settings.toJson(same)
            keys.forEach { k -> if (v.has(k)) merged.put(k, v.get(k)) }
            val ns = Settings.fromJson(merged, same)
            st.update { it.copy(settings = ns) }
        }
        v.optJSONObject("_alarmGlobal")?.let { gv ->
            val g = Alarms.current.global; val merged = g.toJson()
            (PAGE_GLOBAL_KEYS[id] ?: emptyList()).forEach { k -> if (gv.has(k)) merged.put(k, gv.get(k)) }
            Alarms.setGlobal(AlarmGlobal.fromJson(merged).copy(calSync = g.calSync, calId = g.calId, calName = g.calName, systemOn = g.systemOn))
        }
        var onDev = ""
        if (id == "audio") v.optJSONObject("_device")?.let { d ->
            val dev = device()
            if (dev.isNotEmpty()) {
                App.instance.store.update { s -> s.copy(
                    devicePreamp = s.devicePreamp + (dev to d.optDouble("preamp", 0.0).toFloat()),
                    deviceBalance = s.deviceBalance + (dev to d.optInt("balance", 0)),
                    deviceLoudFrom = s.deviceLoudFrom + (dev to d.optInt("loudFrom", 80)),
                    deviceTreble = s.deviceTreble + (dev to d.optDouble("treble", 0.0).toFloat()),
                    deviceLoud = s.deviceLoud + (dev to d.optDouble("loud", 0.0).toFloat()),
                    deviceSpatial = if (d.has("spatial")) s.deviceSpatial + (dev to d.optInt("spatial", -40).coerceIn(-200, 200).let { if (it == 0) -40 else it }) else s.deviceSpatial,
                    deviceSpatialCompact = when (d.optString("spatialMode")) { "compact" -> s.deviceSpatialCompact + dev; "wide" -> s.deviceSpatialCompact - dev; else -> s.deviceSpatialCompact },
                    deviceSpatialCorr = if (d.has("spatialCorr")) d.optInt("spatialCorr", 0).coerceIn(0, 100).let { v -> if (v > 0) s.deviceSpatialCorr + (dev to v) else s.deviceSpatialCorr - dev } else s.deviceSpatialCorr) }
                onDev = " (the output's sound put on $dev" + (if (d.optString("name") != dev) ", saved from ${d.optString("name")}" else "") + ")"
            }
        }
        v.optJSONObject("_aspect")?.let { Alarms.setAspect(ClockAspect.fromJson(it)) }
        v.optJSONObject("_subStyle")?.let { j -> App.instance.store.update { s -> s.copy(subStyle = app.prj007.data.SubStyle.fromJson(j)) } }
        v.optJSONObject("_vis")?.let { Alarms.importVis(it) }
        v.optJSONObject("_eq")?.let { e ->
            val list = EqProfiles.readFile(e.toString())
            val known = App.instance.store.current.eqSets.keys
            val dev = device()
            return EqProfiles.importTo(list.map { (d, pr) -> pr to (if (d in known || dev.isEmpty()) d else dev) }, e.optString("user"))
        }
        try { App.instance.player.applySoundChain() } catch (_: Exception) {}
        return "${p.pageName}: ${p.changes} setting" + (if (p.changes == 1) "" else "s") + " changed$onDev"
    }
}

/**
 * The two buttons in a settings page's header (299): ↑ Export this page's settings (saved in Download/prj007 and shared),
 * ↓ Import a file into this page — confirmed with how many settings change; another page's file is refused with the
 * way to its own page.
 */
@androidx.compose.runtime.Composable
fun PageIOButtons(id: String, nav: Navigator) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val name = PageIO.NAMES[id] ?: id
    var prev by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<PageIO.Preview?>(null) }
    var note by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    val opener = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: "" } catch (e: Exception) { note = "Couldn't read the file: ${e.message}"; return@rememberLauncherForActivityResult }
        prev = PageIO.preview(id, text)
    }
    // Helpers (2026-12-14 15:42): a long press on either explains it (a tap does its job at once — the share list or the file picker opens).
    val ex = LocalExplain.current
    androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        PageIOBtn("↑", "Export settings", androidx.compose.ui.Modifier.weight(1f), onLong = { ex("Export this page", "") }) {
            try { shareTextFile(ctx, PageIO.fileName(ctx, id), PageIO.export(ctx, id), "Export $name settings") }
            catch (e: Exception) { note = "Export failed: ${e.message}" }
        }
        PageIOBtn("↓", "Import settings", androidx.compose.ui.Modifier.weight(1f), onLong = { ex("Import into this page", "") }) {
            opener.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*"))
        }
    }
    val p = prev
    if (p != null) {
        val mine = p.ok && p.page == id
        val savedAt = if (p.savedAt > 0) app.prj007.util.Fmt.at("d MMM HH:mm", p.savedAt) else ""
        androidx.compose.material3.AlertDialog(onDismissRequest = { prev = null }, containerColor = C.panel,
            title = { androidx.compose.material3.Text(when { !p.ok -> "Can't import"; mine -> "Import into $name?"; else -> "Not this page's file" }, color = C.text) },
            text = {
                androidx.compose.material3.Text(when {
                    !p.ok -> p.error
                    mine -> "Saved " + savedAt + (if (p.phone.isNotEmpty()) " on ${p.phone}" else "") + (if (p.app.isNotEmpty()) " (prj007 ${p.app})" else "") + ".\n\n" +
                        (if (id == "eq") "${p.total} equaliser profile" + (if (p.total == 1) "" else "s") + " in it; the ones already here are skipped."
                         else "${p.changes} of this page's ${p.total} settings change; nothing outside $name is touched.") +
                        (if (p.device.isNotEmpty()) "\n\nThe output's sound in it (from ${p.device}) goes onto the output in use now." else "")
                    else -> "This file holds the ${p.pageName} page's settings. Import it there, so they land in the right place."
                }, color = C.text)
            },
            confirmButton = {
                when {
                    !p.ok -> STextButton({ prev = null }) { androidx.compose.material3.Text("OK") }
                    mine -> STextButton({ note = PageIO.apply(id, p); prev = null }) { androidx.compose.material3.Text("Import", color = accent()) }
                    p.page in PageIO.NAMES -> STextButton({ prev = null; PageIO.open(p.page, nav) }) { androidx.compose.material3.Text("Open ${p.pageName}", color = accent()) }
                    else -> STextButton({ prev = null }) { androidx.compose.material3.Text("OK") }
                }
            },
            dismissButton = { if (p.ok) STextButton({ prev = null }) { androidx.compose.material3.Text(if (mine) "Cancel" else "Close") } })
    }
    if (note.isNotEmpty()) AutoInfoDialog(onDismissRequest = { note = "" }, containerColor = C.panel,
        title = { androidx.compose.material3.Text(name, color = C.text) }, text = { androidx.compose.material3.Text(note, color = C.text) },
        confirmButton = { STextButton({ note = "" }) { androidx.compose.material3.Text("OK") } })
}

/** One of the two header buttons (mock-up B): the arrow and its words, in the app's button look; a long press explains it. */
@androidx.compose.runtime.Composable
private fun PageIOBtn(sym: String, label: String, modifier: androidx.compose.ui.Modifier, onLong: () -> Unit, onClick: () -> Unit) = Scaled {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
    androidx.compose.foundation.layout.Box(modifier.height((36 * btnK()).dp).clip(shape).btnLook(BtnState.NORMAL, shape)
        .combinedClickable(onLongClick = onLong, onClick = onClick), contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            androidx.compose.material3.Text(sym, color = accent(), fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            androidx.compose.material3.Text("  " + label, color = accent(), fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1)
        }
    }
}
