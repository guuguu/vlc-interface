package app.prj007.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.prj007.data.Settings
import app.prj007.player.VoskModels

/**
 * Settings → Subtitles → Auto sync: word recognition (request 367). The switch, the language spoken (its speech model:
 * size, on the phone or not, download / delete) — the model is fetched only when you press Download.
 * [help] shows a helper by its name.
 */
@Composable
fun WordsSyncCard(s: Settings, set: (Settings) -> Unit, help: (String) -> Unit) {
    val ctx = LocalContext.current
    val states by VoskModels.state.collectAsState()
    states                                   // recomposed as a download goes on
    val m = VoskModels.of(s.autoWordsLang) ?: VoskModels.list.first()
    val st = VoskModels.stateOf(ctx, m.code)
    var pick by remember { mutableStateOf(false) }
    var askDel by remember { mutableStateOf(false) }
    ToggleRow("Recognise words for auto sync", "The words heard matched to the subtitle's words — also finds a subtitle timed for another frame rate. Offline, on the phone",
        s.autoWords) { on -> set(s.copy(autoWords = on)); if (on && st != "ready") help("Speech language") }
    Divider()
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = (8 * sg()).dp), verticalArrangement = Arrangement.spacedBy((6 * sg()).dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Speech language", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Speech language").explain("Speech language"))
                Text("The language spoken in your videos — its speech model is used", color = C.muted, fontSize = 13.sp)
            }
            Pill(m.label, selected = true) { pick = true }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val line = when {
                st == "ready" -> "Speech model on the phone (${m.mb} MB)"
                st.startsWith("downloading") -> "Downloading the speech model: ${st.removePrefix("downloading ")}"
                st == "unpacking" -> "Unpacking the speech model…"
                st.startsWith("failed") -> "Download failed: " + st.removePrefix("failed: ")
                else -> "Speech model not on the phone yet (${m.mb} MB, downloaded once)"
            }
            Text(line, color = if (st.startsWith("failed")) C.bad else if (st == "ready") accent() else C.muted, fontSize = 13.sp,
                fontWeight = if (st == "ready") FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f).explain("Speech model"))
            when {
                st == "ready" -> Pill("Delete", danger = true) { askDel = true }
                st.startsWith("downloading") || st == "unpacking" -> {}
                else -> Pill("Download", filled = true) { VoskModels.download(ctx, m.code) }
            }
        }
        if (s.autoWords && st != "ready") Text("Until the model is on the phone, auto sync uses the speech timing alone.", color = C.muted, fontSize = 12.sp)
    }
    if (pick) AlertDialog(onDismissRequest = { pick = false }, scrollText = true,
        title = { Text("Speech language", color = C.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                VoskModels.list.forEach { o ->
                    val on = VoskModels.ready(ctx, o.code)
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pill(o.label, selected = o.code == m.code, filled = o.code == m.code, modifier = Modifier.weight(1f)) {
                            set(s.copy(autoWordsLang = o.code)); pick = false
                        }
                        Text(if (on) "  on the phone" else "  ${o.mb} MB", color = if (on) accent() else C.muted, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = { STextButton({ pick = false }) { Text("Close", color = accent()) } })
    if (askDel) AlertDialog(onDismissRequest = { askDel = false },
        title = { Text("Delete the ${m.label} speech model?", color = C.text) },
        text = { Text("Frees ${m.mb} MB. Word recognition then waits until it's downloaded again.", color = C.muted) },
        confirmButton = { STextButton({ VoskModels.delete(ctx, m.code); askDel = false }) { Text("Delete", color = C.bad) } },
        dismissButton = { STextButton({ askDel = false }) { Text("Cancel", color = accent()) } })
}
