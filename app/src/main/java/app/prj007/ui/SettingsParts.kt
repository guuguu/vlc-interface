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

/** Colour picker: hue, saturation and brightness sliders with a preview. */
@Composable
fun ColorPickDialog(start: Long, onDismiss: () -> Unit, onRemove: (() -> Unit)? = null, title: String = "Custom colour", onPick: (Long) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(start.toInt(), it) } }
    var h by remember { mutableStateOf(hsv[0]) }
    var sat by remember { mutableStateOf(hsv[1]) }
    var v by remember { mutableStateOf(hsv[2]) }
    val argb = android.graphics.Color.HSVToColor(floatArrayOf(h, sat, v)).toLong() and 0xFFFFFFFFL
    AlertDialog(onDismissRequest = onDismiss, containerColor = C.panel,
        title = { Text(title, color = C.text, modifier = Modifier.anchor("Custom colour")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy((4 * sg()).dp)) {
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(argb)))
                Text("Hue", color = C.muted, fontSize = 13.sp)
                ThinSlider(h, { h = it }, valueRange = 0f..360f)
                Text("Saturation", color = C.muted, fontSize = 13.sp)
                ThinSlider(sat, { sat = it }, valueRange = 0f..1f)
                Text("Brightness", color = C.muted, fontSize = 13.sp)
                ThinSlider(v, { v = it }, valueRange = 0.2f..1f)
            }
        },
        confirmButton = { STextButton({ onPick(argb) }) { Text("Save", color = Color(argb)) } },
        dismissButton = {
            Row {
                onRemove?.let { STextButton(it, danger = true) { Text("Remove", color = C.bad) } }
                STextButton(onDismiss) { Text("Cancel") }
            }
        },
    )
}


/**
 * Live sample, big enough to judge: a pop-up window or a menu at the chosen opacity over a busy background
 * (stripes and text, like a page behind it), so both what shows through and how readable it stays can be checked.
 */
@Composable
fun OpacityPreview(alpha: Float, label: String, fontSp: Int) {
    val a = accent()
    val menu = label.startsWith("Menu")
    Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp))
        .drawBehind {
            val w = 22.dp.toPx()
            var x = -size.height
            var k = 0
            while (x < size.width) {
                drawLine(when (k % 3) { 0 -> a; 1 -> Color.White; else -> Color(0xFF2A6FDB) },
                    androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), strokeWidth = w)
                x += w; k++
            }
        }) {
        // Page text behind the window.
        Column(Modifier.padding(10.dp)) {
            repeat(6) { Text("Artist – Album – Song title ${it + 1}", color = Color.Black, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        }
        Column(Modifier.align(Alignment.Center).fillMaxWidth(0.8f).clip(RoundedCornerShape(if (menu) 8.dp else 20.dp))
            .background(Color(0xFF14171C).copy(alpha = alpha)).padding(if (menu) 6.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (menu) 2.dp else 6.dp)) {
            if (menu) listOf("▶  Play", "Play next", "Add to playlist…").forEach {
                Text(it, color = C.text, fontSize = fontSp.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = (8 * sg()).dp))
            } else {
                Text(label, color = C.text, fontSize = 20.sp)
                Text("Text inside a window", color = C.muted, fontSize = 14.sp)
                Text("Cancel     OK", color = a, fontSize = 15.sp, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}

/**
 * Speed of one list's horizontal autoscroll (requested 2026-11-21 11:34): names too long for their row glide
 * continuously one way; 0 = still, 100 % = normal, up to 300 %. Text helper on a long press or a still hold.
 */
@Composable
fun ScrollSpeedCard(title: String, what: String, key: String) {
    val st by App.instance.store.state.collectAsState()
    val s = st.settings
    val v = app.prj007.data.scrollSpeedOf(s, key)
    val ex = LocalExplain.current
    fun put(x: Int) = App.instance.store.update { a ->
        if (key == "upnext") a.copy(settings = a.settings.copy(songsScrollSpeed = x))
        else a.copy(settings = a.settings.copy(listScroll = a.settings.listScroll + (key to x)))
    }
    CardBox {
        Column(Modifier.explain(title).padding(horizontal = 16.dp, vertical = (10 * sg()).dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = C.text, fontSize = 15.sp)
                    Text(what, color = C.muted, fontSize = 13.sp)
                }
                Text(if (v == 0) "Off" else "$v%", color = accent(), fontWeight = FontWeight.SemiBold)
                STextButton({ put(100) }) { Text("Reset") }
            }
            ThinSlider(v.toFloat(), { x -> put((Math.round(x / 10f) * 10).coerceIn(0, 300)) }, valueRange = 0f..300f,
                onHoldStill = { ex(title, "") })
            Text("0 = names stay still · 100 % = normal · 300 % = three times faster", color = C.muted, fontSize = 13.sp)
        }
    }
}



/** A section to scroll to when a settings page opens (set by the button that opens it). */
