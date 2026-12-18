package app.prj007.ui

import kotlinx.coroutines.launch
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.App
import app.prj007.data.ServerLog
import app.prj007.data.Zone
import app.prj007.data.Settings
import app.prj007.data.Store
import app.prj007.data.ExportCat
import java.util.Locale

@Composable
fun BackupScreen(nav: Navigator) {
    val ctx = LocalContext.current
    val store = App.instance.store
    val st by store.state.collectAsState()
    val alarmsN = app.prj007.alarm.Alarms.state.collectAsState().value.alarms.size
    // Export categories: kept as they were left.
    var catsK by rememberKept("backup.cats", ExportCat.ALL)
    val cats: Set<String> = catsK.split(',').filter { it.isNotEmpty() }.toSet()
    fun setCats(v: Set<String>) { catsK = v.joinToString(",") }
    var passphrase by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<Store.ImportPreview?>(null) }
    // Parts read when the app starts were imported (per-video choices, ReplayGain values, saved songs…): restart offered.
    var askRestart by remember { mutableStateOf(false) }
    if (askRestart) AlertDialog(onDismissRequest = { askRestart = false }, containerColor = C.panel,
        title = { Text("Restart to finish the import?", color = C.text) },
        text = { Text("Some imported parts (per-video choices, ReplayGain values, saved radio songs, the players' last queues, page choices…) are read when the app starts. Restart now to use them; otherwise they apply the next time the app opens.", color = C.text, fontSize = 14.sp) },
        confirmButton = { STextButton({ askRestart = false; exitApp(restart = true) }) { Text("Restart now", color = accent()) } },
        dismissButton = { STextButton({ askRestart = false }) { Text("Later") } })
    var importCats by remember { mutableStateOf(emptySet<String>()) }
    var importPass by remember { mutableStateOf("") }
    val all = ExportCat.ALL in cats
    val pwChosen = all || ExportCat.PASSWORDS in cats

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        status = try {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.exportJson(cats, passphrase).toByteArray()) }
            "Exported." + if (pwChosen && passphrase.isEmpty()) " Passwords left out (no passphrase)." else ""
        } catch (e: Exception) { "Export failed: ${e.message}" }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: "" } catch (e: Exception) { "" }
        val p = store.previewImport(text)
        if (p.ok) { preview = p; importCats = p.cats; importPass = "" } else status = p.error
    }
    val counts = mapOf(
        ExportCat.SETTINGS to "all",
        ExportCat.NAS to "${st.sources.count { it.zone == app.prj007.data.Zone.LAN }} servers",
        ExportCat.INTERNET to "${st.sources.count { it.zone == app.prj007.data.Zone.INTERNET }} sources",
        ExportCat.PASSWORDS to "with a passphrase",
        ExportCat.RADIO to "${st.stations.size} stations",
        ExportCat.PLAYLISTS to "${st.playlists.size} playlists",
        ExportCat.ALARMS to "$alarmsN alarms",
        ExportCat.VIS to "patterns",
        ExportCat.SUBS to "${st.subOffsets.size + st.audioOffsets.size} offsets",
        ExportCat.RESUME to "${st.recent.size} files",
        ExportCat.DEVICES to "${(st.devicePreamp.keys + st.deviceBalance.keys + st.deviceLoudFrom.keys + st.deviceTreble.keys + st.deviceLoud.keys + st.eqSets.keys + st.deviceSpatial.keys).size} devices",
        ExportCat.PLEX to app.prj007.sources.plex.Plex.state.value.let { if (it.signedIn) it.server?.name ?: "signed in" else "not signed in" },
    )
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        BackHeader("Export & import", nav)
        Column(Modifier.weight(1f).anchorViewport(scroll, "backup").scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy((12 * sg()).dp)) {
            SButton({
                // The phone's name in it too (2026-12-14 15:23, request 301): prj007-setup_Galaxy-A56_20261214-1523.json.
                val name = "prj007-setup_" + phoneFileName(ctx) + "_" + app.prj007.util.Fmt.at("yyyyMMdd-HHmm", us = true) + ".json"
                exporter.launch(name)
            }, Modifier.fillMaxWidth().height(64.dp), enabled = all || cats.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = accent())) { Text(if (all) "Export entire setup" else "Export chosen", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            Text("One file you can save to Downloads, your NAS or a cloud drive. A single settings page: ↑ / ↓ in that page's header export or import just its settings.", color = C.muted, fontSize = 13.sp)
            SectionTitle("What's in the file")
            CardBox {
                CatRow("Everything", "", all, true, bold = true) { on -> setCats(if (on) setOf(ExportCat.ALL) else ExportCat.ALL_IDS.toSet()) }
                Divider()
                ExportCat.LIST.forEach { (id, label) ->
                    CatRow(label, counts[id] ?: "", all || id in cats, !all) { on -> setCats(if (on) cats + id else cats - id) }
                }
                if (pwChosen) Column(Modifier.padding(12.dp)) {
                    Field("Passphrase for the passwords (min. 4 characters)", passphrase, password = true) { passphrase = it }
                    Text(if (passphrase.isEmpty()) "Without a passphrase the passwords are left out." else if (passphrase.length < 4) "At least 4 characters."
                        else "Passwords saved encrypted with this passphrase.", color = C.muted, fontSize = 13.sp)
                }
            }
            SOutlinedButton({ importer.launch(arrayOf("application/json", "*/*")) }, Modifier.fillMaxWidth().height(56.dp)) { Text("Import setup…", fontSize = 16.sp) }
            SectionTitle("On import")
            Row(horizontalArrangement = Arrangement.spacedBy((8 * sg()).dp)) {
                Pill("Merge · add new, keep mine", selected = !replace) { replace = false }
                Pill("Replace chosen parts", selected = replace) { replace = true }
            }
            Text("You'll choose which parts of the file to apply; the rest of your setup stays as it is. Your current setup is backed up automatically first.",
                color = C.muted, fontSize = 13.sp)
            if (status.isNotEmpty()) Text(status, color = C.text, fontSize = 14.sp)
            Box(Modifier.height(16.dp))
        }
    }

    val pv = preview
    if (pv != null) AlertDialog(scrollText = false, 
        onDismissRequest = { preview = null },
        title = { Text("Import setup?") },
        text = {
            val sc = rememberScrollState()
            Column(Modifier.scrollbar(sc).verticalScroll(sc), verticalArrangement = Arrangement.spacedBy((2 * sg()).dp)) {
                Text("Mode: ${if (replace) "replace the chosen parts" else "merge (keep mine, add new)"}. In the file:", fontSize = 13.sp)
                ExportCat.LIST.filter { it.first in pv.cats }.forEach { (id, label) ->
                    CatRow(label, "", id in importCats, true) { on -> importCats = if (on) importCats + id else importCats - id }
                }
                if (pv.needsPassphrase && ExportCat.PASSWORDS in importCats) Field("Passphrase for passwords", importPass, password = true) { importPass = it }
            }
        },
        confirmButton = {
            STextButton({
                val err = store.applyImport(pv, replace, importPass, importCats)
                status = err ?: "Imported. Previous setup backed up."
                if (err == null) preview = null
                if (err == null && store.lastImportNeedsRestart) askRestart = true
            }, enabled = importCats.isNotEmpty()) { Text("Import") }
        },
        dismissButton = { STextButton({ preview = null }) { Text("Cancel") } },
    )
}

/**
 * The phone's name for file names (request 301): the name given to it in Android's settings ("About phone"), else the
 * maker's model name; only letters, digits, "-" and "_" (spaces → "-"), 40 characters at most.
 */
fun phoneFileName(ctx: android.content.Context): String {
    val n = try { android.provider.Settings.Global.getString(ctx.contentResolver, "device_name") } catch (_: Exception) { null }
        ?.takeIf { it.isNotBlank() }
        ?: (android.os.Build.MODEL ?: "phone")
    return n.trim().replace(Regex("\\s+"), "-").replace(Regex("[^A-Za-z0-9_-]"), "").trim('-').take(40).ifEmpty { "phone" }
}
