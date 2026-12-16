package app.prj007.ui

import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * The app's dialog window, used everywhere in place of Material's AlertDialog (same parameters).
 * It always sits in the space above the keyboard: when the keyboard opens, the window moves up and its content
 * shrinks (lists scroll) so nothing is ever under the keyboard.
 */
@Composable
/**
 * Every pop-up of the app alike (2026-12-16 19:29 / 19:30, requests 326–327: "all should be uniform around entire prj007,
 * use songs and radio and do video accordingly"): the songs' and radio's pop-up colour at Look's pop-up opacity, and the
 * screen behind never darkened — over a video its picture goes on being seen. Called first in each pop-up's content.
 */
@Composable
fun SeeThroughWindow() {
    val v = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect { (v.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setDimAmount(0f) }
}

/**
 * Set by the video player (19:32: "leave transparency settings separate for video windows"): its pop-ups and panels use
 * Video → "Pop-up opacity on the video" instead of Look's pop-up opacity — same colour, same look.
 */
val LocalSeeThrough = androidx.compose.runtime.compositionLocalOf<Float?> { null }

/** The background of every pop-up and panel: the app's pop-up colour, at the video's own opacity over the video player. */
@Composable
fun seeBg(): Color = LocalSeeThrough.current?.let { Color(0xFF14171C).copy(alpha = it.coerceIn(0.2f, 1f)) } ?: C.popup

/** How see-through pop-ups are where this is drawn (the video's own over the video player, else Look's). */
@Composable
fun seeAlpha(): Float = LocalSeeThrough.current ?: UiPrefs.popupAlpha

/**
 * Letters shaded on see-through pop-ups and panels (2026-12-16 19:32 / 19:33, request 328): a soft dark shadow under
 * every text, so it stays readable over a bright picture. None when the window is fully opaque.
 */
@Composable
fun Shaded(content: @Composable () -> Unit) {
    if (seeAlpha() >= 0.99f) { content(); return }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides androidx.compose.material3.LocalTextStyle.current.merge(
        androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.9f), androidx.compose.ui.geometry.Offset(0f, 2f), 6f))), content = content)
}

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = C.panel,
    /** false when the content scrolls by itself (a list, its own scroll) — two scrolls one in another would crash. */
    scrollText: Boolean = true,
) {
    Dialog(onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        SeeThroughWindow()
        // Tapping outside closes it, like a normal dialog.
        Box(Modifier.fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismissRequest)
            .dialogBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center) { PressPlaced {
            Column(modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(seeBg())
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CompositionLocalProvider(LocalContentColor provides C.text) { Shaded {
                    icon?.let { Box(Modifier.align(Alignment.CenterHorizontally)) { it() } }
                    title?.let { ProvideTextStyle(MaterialTheme.typography.headlineSmall.copy(color = C.text)) { it() } }
                    // The content takes what is left and shrinks first when space gets short.
                    text?.let {
                        // Scrolls when longer than the room (2026-11-30 16:49), so every part of it can be reached.
                        Box(Modifier.weight(1f, fill = false).then(if (scrollText)
                            Modifier.vScroll() else Modifier)) {
                            CompositionLocalProvider(LocalContentColor provides C.muted) {
                                ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(color = C.muted)) { it() }
                            }
                        }
                    }
                    Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                } }
            }
        } }
    }
}

/** Where the last touch started on the screen, and when (MainActivity notes every touch). */
object LastPress {
    @Volatile var x = 0f
    @Volatile var y = Float.NaN
    @Volatile var at = 0L
    fun note(rx: Float, ry: Float) { x = rx; y = ry; at = android.os.SystemClock.uptimeMillis() }
    /** A pop-up opened within 2 s of a touch belongs to it; later ones (opened by themselves) are centred. */
    fun fresh(): Boolean = !y.isNaN() && android.os.SystemClock.uptimeMillis() - at < 2000
}

/**
 * Places a pop-up over the item pressed (2026-11-29 16:23): its bottom a little above the touch; when there's no room
 * above, under the touch; when there's room neither way (or nothing was just pressed), in the middle. Fills the space
 * it's given (a dialog's window less the bars) and lays its one child out in it.
 */
@Composable
fun PressPlaced(content: @Composable () -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    val press = remember { if (LastPress.fresh()) LastPress.y else Float.NaN }
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 28.dp.toPx() }
    var originY by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(Float.NaN) }
    androidx.compose.ui.layout.Layout(content, Modifier.fillMaxSize().onGloballyPositioned { c ->
        val loc = IntArray(2); view.getLocationOnScreen(loc)
        val o = loc[1] + c.positionInWindow().y
        if (o != originY) originY = o
    }) { ms, cs ->
        val w = cs.maxWidth; val h = cs.maxHeight
        // 2026-11-29 19:14: never under the hand — the pop-up is given at most the room of the larger side of the touch
        // (it shrinks and scrolls when it's taller), above whenever it fits there, else under.
        val known = !press.isNaN() && !originY.isNaN()
        val at = if (known) (press - originY) else 0f
        val above = (at - gap).toInt().coerceAtLeast(0); val below = (h - at - gap).toInt().coerceAtLeast(0)
        val room = if (known) maxOf(above, below).coerceAtLeast(minOf(h, 160)) else h
        val ps = ms.map { it.measure(cs.copy(minWidth = 0, minHeight = 0, maxHeight = room.coerceAtMost(h))) }
        layout(w, h) {
            ps.forEach { p ->
                val x = (w - p.width) / 2
                val y = if (!known) (h - p.height) / 2 else if (p.height <= above) (at - gap - p.height).toInt() else (at + gap).toInt()
                p.place(x, y.coerceIn(0, maxOf(0, h - p.height)))
            }
        }
    }
}


/**
 * Keeps a dialog window's content clear of the status bar, the navigation / gesture bar and the keyboard. A dialog
 * window doesn't always receive the screen's bars, so the app's own window is asked too and the larger value used —
 * otherwise the buttons at the bottom could end up under the navigation bar, out of reach.
 */
@Composable
fun Modifier.dialogBarsPadding(): Modifier {
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val act = androidx.compose.ui.platform.LocalContext.current.let { c ->
        var x = c; while (x is android.content.ContextWrapper && x !is android.app.Activity) x = x.baseContext; x as? android.app.Activity }
    // Android 10: the older inset fields (getInsets(type) is Android 11+).
    val ri = act?.window?.decorView?.rootWindowInsets
    val barTop: Int; val barBottom: Int
    if (android.os.Build.VERSION.SDK_INT >= 30) {
        val bars = ri?.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout())
        barTop = bars?.top ?: 0; barBottom = bars?.bottom ?: 0
    } else {
        @Suppress("DEPRECATION") run { barTop = maxOf(ri?.systemWindowInsetTop ?: 0, ri?.displayCutout?.safeInsetTop ?: 0); barBottom = ri?.systemWindowInsetBottom ?: 0 }
    }
    val own = WindowInsets.safeDrawing.union(WindowInsets.ime)
    val top = with(dens) { maxOf(own.getTop(dens), barTop).toDp() }
    val bottom = with(dens) { maxOf(own.getBottom(dens), barBottom).toDp() }
    return this.padding(top = top, bottom = bottom)
        .windowInsetsPadding(WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal))
}
