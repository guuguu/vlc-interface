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

/** Settings search: the words typed (kept while the app runs, so Back from a result shows the same results). */
object SettingsSearch {
    var query by mutableStateOf("")
    /** Settings that couldn't be found on their page this session (shown only at times): no longer offered. */
    private val missing = androidx.compose.runtime.mutableStateListOf<String>()
    fun notFound(key: String) { if (key !in missing) missing += key; ShortNote.show("\"$key\" isn't shown on this page right now") }

    class Hit(val e: SettingsEntry, val inHelp: Boolean)

    private val NORM_MARKS = Regex("\\p{Mn}+")
    private fun norm(t: String) = java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD).replace(NORM_MARKS, "")

    fun results(q: String): List<Hit> {
        val words = norm(q).split(' ', ',', '/').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val alarmOn = app.prj007.alarm.Alarms.current.global.systemOn
        return SETTINGS_INDEX.asSequence()
            .filter { it.title.isEmpty() || it.title !in missing }
            // Alarm system switched off: its page shows only the clock's own settings.
            .filter { alarmOn || it.page != "alarm" || it.section.isEmpty() || it.section == "Display" || it.section.startsWith("Location") }
            .mapNotNull { e ->
                val name = norm(if (e.title.isEmpty()) e.pageName else e.title)
                val where = norm(e.pageName + " " + e.section + " " + e.hint)
                val help = norm(if (e.title.isEmpty()) "" else (SettingHelp.own(e.title) ?: HELP[e.title] ?: ""))
                // Every word must be found: in the name, where it is, or its explanation.
                if (!words.all { w -> w in name || w in where || w in help }) return@mapNotNull null
                val score = when {
                    name.startsWith(words[0]) -> 0
                    words.all { it in name } -> 1
                    words.all { it in name || it in where } -> 2
                    else -> 3
                } * 10 + (if (e.title.isEmpty()) 0 else if (e.title == e.section) 1 else 2)
                Triple(e, score, words.all { it in name || it in where }.not())
            }
            .sortedBy { it.second }
            .map { Hit(it.first, it.third) }
            .distinctBy { it.e.page + "|" + it.e.title }
            .take(60).toList()
    }

    /** The last 6 searches that led to a result being opened, newest first (kept across app restarts). */
    private val prefs get() = App.instance.getSharedPreferences("settings_search", android.content.Context.MODE_PRIVATE)
    val history = androidx.compose.runtime.mutableStateListOf<String>().apply {
        try { addAll(App.instance.getSharedPreferences("settings_search", android.content.Context.MODE_PRIVATE)
            .getString("history", "").orEmpty().split('\n').filter { it.isNotBlank() }.take(6)) } catch (_: Throwable) {}
    }
    private fun saveHistory() = try { prefs.edit().putString("history", history.joinToString("\n")).apply() } catch (_: Throwable) {}
    fun keep(q: String) {
        val w = q.trim().replace(Regex("\\s+"), " ")
        if (w.isEmpty()) return
        history.removeAll { it.equals(w, ignoreCase = true) }
        history.add(0, w)
        while (history.size > 6) history.removeAt(history.size - 1)
        saveHistory()
    }
    fun forget(w: String) { history.remove(w); saveHistory() }

    /** Opens the result's page at its setting (or its section). */
    fun open(nav: Navigator, e: SettingsEntry) {
        keep(query)
        SettingsAnchor.go(e.page, if (e.own) e.title else null, e.section)
        when (e.page) {
            "main" -> query = ""
            "clock" -> nav.go(Screen.ClockAspect)
            else -> openSettingsGroup(nav, e.page)
        }
    }
}

/** The results: the setting's name (words found in the accent colour), its page › section, its grey line. */
@Composable
internal fun SettingsSearchResults(nav: Navigator, q: String) {
    val hits = SettingsSearch.results(q)
    if (hits.isEmpty()) {
        Text("No setting matches \"$q\"", color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
        return
    }
    Text("${hits.size} result${if (hits.size == 1) "" else "s"} · tap one to open it", color = C.muted, fontSize = 12.sp)
    val words = q.lowercase().split(' ', ',', '/').filter { it.isNotBlank() }
    @Composable fun lit(text: String, base: Color) = Text(androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        val low = text.lowercase()
        words.forEach { w -> var i = low.indexOf(w); while (i >= 0) {
            addStyle(androidx.compose.ui.text.SpanStyle(color = accent(), fontWeight = FontWeight.SemiBold), i, i + w.length); i = low.indexOf(w, i + w.length) } }
    }, color = base, fontSize = if (base == C.text) 15.sp else 12.sp)
    CardBox {
        hits.forEachIndexed { i, h ->
            if (i > 0) Divider()
            val e = h.e
            Column(Modifier.fillMaxWidth().clickable { SettingsSearch.open(nav, e) }.padding(horizontal = 16.dp, vertical = (8 * sg()).dp)) {
                lit(if (e.title.isEmpty()) e.pageName + " (page)" else e.title, C.text)
                val where = if (e.title.isEmpty()) "Settings" else listOf(if (e.page == "main") "Settings" else e.pageName, e.section).filter { it.isNotEmpty() && it != e.title }.distinct().joinToString(" › ")
                if (where.isNotEmpty()) lit(where, C.muted)
                if (e.hint.isNotEmpty()) lit(e.hint, C.muted)
                if (h.inHelp) Text("Found in its explanation", color = C.muted, fontSize = 12.sp)
            }
        }
    }
}
