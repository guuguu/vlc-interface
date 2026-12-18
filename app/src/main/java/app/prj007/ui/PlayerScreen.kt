@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.prj007.ui

import androidx.compose.foundation.relocation.bringIntoViewRequester
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.composed
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import app.prj007.App
import app.prj007.MainActivity
import app.prj007.data.SubStyle
import app.prj007.player.PlayItem
import app.prj007.player.PlayerState
import app.prj007.player.Track
import app.prj007.sources.media.OpenSubtitles
import app.prj007.sources.media.OsHash
import app.prj007.sources.media.SubResult
import app.prj007.sources.media.SubtitleFiles
import app.prj007.sources.Urls
import app.prj007.sources.media.guessTitle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.prj007.player.ScaleType
import app.prj007.player.VideoView007
import androidx.compose.ui.layout.onSizeChanged
import app.prj007.util.fmtTime
import app.prj007.player.setAppVolume

// SUBS / SOUND / PICT (request 318): the sheets of the Subtitles, Sound and Picture tiles.
// Duplicates taken out (19:33): the old "Audio & subtitles" panel, the hue / saturation bar and the Audio/Sync bar — their
// roles are in the Subtitles, Sound and Picture sheets.
private enum class Panel { NONE, DOWNLOAD, SYNC_SUB, SYNC_AUDIO, SUBS, SOUND, PICT }

/** The "Audio sync" bar is open (from its button on the video player). */


/** The video player's queue panel is open ("Queue" button). */
private object VideoQueueUi {
    var open by androidx.compose.runtime.mutableStateOf(false)
}

/** Label of the Audio sync button: the value when one is set ("Audio sync 0.25 s"). */
private fun syncLabel(ms: Long): String {
    // Just the name, never the value (2026-11-21 15:48); the value is in the bar it opens.
    return "Audio/Sync"
}

fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

private val scales = listOf(
    ScaleType.SURFACE_BEST_FIT to "Fit", ScaleType.SURFACE_FILL to "Fill",
    ScaleType.SURFACE_FIT_SCREEN to "Crop", ScaleType.SURFACE_16_9 to "16:9",
    ScaleType.SURFACE_4_3 to "4:3", ScaleType.SURFACE_ORIGINAL to "1:1",
)

@Composable
fun PlayerScreen(nav: Navigator, openOutput: () -> Unit) {
    // Requests 326–327 / 19:32: its pop-ups and panels are the app's pop-ups, the picture never darkened, at the video's own
    // opacity (Settings → Video → Pop-up opacity on the video), separate from the songs' / radio's.
    val op = App.instance.store.state.collectAsState().value.settings.syncPanelOpacity
    androidx.compose.runtime.CompositionLocalProvider(LocalSeeThrough provides op / 100f) { PlayerScreenBody(nav, openOutput) }
}

@Composable
private fun PlayerScreenBody(nav: Navigator, openOutput: () -> Unit) {
    val player = App.instance.player
    val p by player.state.collectAsState()
    NothingLoadedNote(p, video = true)
    val st by App.instance.store.state.collectAsState()
    val ctx = LocalContext.current
    val activity = ctx.findActivity()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val videoPortrait = p.videoH > p.videoW && p.videoW > 0
    val inPip by MainActivity.inPip

    var panel by remember { mutableStateOf(Panel.NONE) }
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var scaleIdx by remember { mutableIntStateOf(scales.indexOfFirst { it.first == player.scale }.coerceAtLeast(0)) }
    // A format picked in the Picture sheet (request 318).
    val scaleTo: (Int) -> Unit = { i -> scaleIdx = i; player.setScale(scales[i].first) }
    // Each video opens with the picture format kept for it.
    LaunchedEffect(p.item?.uri) { kotlinx.coroutines.delay(100); scaleIdx = scales.indexOfFirst { it.first == player.scale }.coerceAtLeast(0) }
    // One video view for the whole player screen: it moves between the portrait and landscape layouts
    // instead of being recreated, and the picture is re-fitted every time its area changes size.
    val videoView = remember {
        // Its orientation follows its own shape (wider → landscape), so the player sizes the picture right upright too (21:39).
        val octx = app.prj007.player.AreaOrientationContext(ctx)
        VideoView007(octx).also { v ->
            v.keepScreenOn = true
            v.addOnLayoutChangeListener { view, l, t, r, b, ol, ot, orr, ob ->
                val wide = (r - l) > (b - t)
                if (r - l > 0 && b - t > 0 && wide != octx.wide) { octx.wide = wide; view.post { player.refreshSurface() } }
            }
            // If Android ever takes the view off screen and puts it back (PiP, multi-window), give the player a fresh surface.
            var wasDetached = false
            v.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
                override fun onViewDetachedFromWindow(view: android.view.View) { wasDetached = true }
                override fun onViewAttachedToWindow(view: android.view.View) { if (wasDetached) { wasDetached = false; player.reattach(v) } }
            })
        }
    }
    // The Rotate button turns this frame with the video view inside it (2026-11-29 19:07).
    val videoFrame = remember { RotatingFrame(ctx).also { it.addView(videoView) } }
    val rotNow by player.rotNow.collectAsState()
    LaunchedEffect(rotNow) { videoFrame.rot = rotNow }
    DisposableEffect(Unit) { player.syncPicture(); onDispose { player.detach(videoView); player.syncPicture() } }
    // The phone's brightness wins (2026-11-29 19:39): changed on the phone while the video plays → the app's level is
    // dropped; leaving the video player → the phone's own brightness again.
    DisposableEffect(Unit) {
        val cr = ctx.contentResolver
        val obs = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (android.os.SystemClock.uptimeMillis() - PhoneBrightness.lastWrite > 1500) PhoneBrightness.release(activity)
            }
        }
        try { cr.registerContentObserver(android.provider.Settings.System.getUriFor(android.provider.Settings.System.SCREEN_BRIGHTNESS), false, obs) } catch (_: Exception) {}
        onDispose { try { cr.unregisterContentObserver(obs) } catch (_: Exception) {}; PhoneBrightness.release(activity) }
    }
    // Battery at 10 % or less (not charging): the video no longer keeps the screen on either.
    val lowBat by app.prj007.player.BatteryGuard.low.collectAsState()
    LaunchedEffect(lowBat) { videoView.keepScreenOn = !lowBat }
    LaunchedEffect(landscape, p.videoW, p.videoH) { kotlinx.coroutines.delay(150); player.refreshSurface() }
    // Entering/leaving picture-in-picture: Android swaps the window surface, so hand the player a fresh one
    // (the picture stayed black on the first minimise until going back and forth).
    LaunchedEffect(inPip) { kotlinx.coroutines.delay(250); player.reattach(videoView) }
    var toast by remember { mutableStateOf("") }
    var showDetails by remember { mutableStateOf(false) }
    if (VideoDetailsUi.open) { VideoDetailsUi.open = false; showDetails = true }
    val volDrag = remember { VolumeDrag(ctx) }
    var touchTick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    // Immersive while the player is open.
    DisposableEffect(Unit) {
        val w = activity?.window
        val ctl = w?.let { WindowCompat.getInsetsController(it, it.decorView) }
        ctl?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctl?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            ctl?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = defaultOrientation()
        }
    }
    // Format analysis mode: every control stays on screen (also in the photos).
    val analysing by FormatCheck.mode.collectAsState()
    LaunchedEffect(analysing) { if (analysing) controls = true }
    LaunchedEffect(controls, touchTick, panel, analysing) {
        if (controls && panel == Panel.NONE && !analysing) { delay(4000); if (p.isPlaying) controls = false }
    }
    LaunchedEffect(toast) { if (toast.isNotEmpty()) { delay(900); toast = "" } }
    // Music never uses the video player: hand over to the music screen (also when a queue moves on to a song).
    LaunchedEffect(p.item?.uri, p.item?.startMs) { if (p.item?.isMusic == true || p.item?.isRadio == true) nav.replace(Screen.Music) }

    // Subtitle format changed in Settings (16:21): the playing video takes it on when the player is back on screen.
    // Showing the controls (a tap on the picture) also brings the sideways top bar down.
    LaunchedEffect(controls) { if (controls) TopBarUi.show() }
    LaunchedEffect(st.subStyle) { if (p.item != null && !p.item!!.isMusic && !p.item!!.isRadio && player.styleChanged()) player.applyStyle() }

    // A video with subtitle tracks inside it (2026-11-21 16:14): a pop-up to choose which one to use, once per video
    // opened (not again when the same video reopens at the same spot); a tap on a choice sets it and closes the pop-up.
    LaunchedEffect(p.item?.uri) {
        val item = p.item ?: return@LaunchedEffect
        if (item.isRadio || item.isMusic || item.uri in SubAskOnce.asked) return@LaunchedEffect
        // A choice already saved for this video (16:17): used silently, no pop-up.
        if (app.prj007.player.VideoAuto.int(item.uri, "sId") != null) return@LaunchedEffect
        // The tracks arrive while the file opens: wait for them a few seconds (12 s: subtitles found in subfolders of
        // a network folder take a moment to list and copy, 21:11). Tracks arriving later appear in the open pop-up.
        repeat(24) {
            if (player.state.value.item?.uri != item.uri) return@LaunchedEffect
            if (player.state.value.spuTracks.any { it.id >= 0 }) { delay(600); SubAskOnce.asked += item.uri; SubChoiceUi.open = true; return@LaunchedEffect }
            delay(500)
        }
    }
    // Picked: back to the video (panels closed); Cancel keeps where it was (21:17).
    // 2026-12-16 19:55 (request 331): a window opened from another one replaces it; its ← goes back to that one, ✕ /
    // a tap outside / a finished choice closes everything — nothing stays over the player.
    if (SubBrowseUi.open) SubtitleBrowseDialog(onPicked = { panel = Panel.NONE },
        onBack = SubBrowseUi.backTo?.let { b -> { SubBrowseUi.open = false; SubBrowseUi.backTo = null; b() } }) { SubBrowseUi.open = false; SubBrowseUi.backTo = null }
    // Find a video (08:13): the queue, the phone's videos and the indexed network videos.
    if (VideoFindUi.open) JumpDialog(nav = nav, videos = true) { VideoFindUi.open = false }
    if (LinePickUi.heardAt >= 0) LinePickDialog(onBack = LinePickUi.backTo?.let { b -> { LinePickUi.heardAt = -1L; LinePickUi.backTo = null; LinePickUi.closed(); b() } }) {
        LinePickUi.heardAt = -1L; LinePickUi.backTo = null; LinePickUi.closed() }
    // Back from Subtitle format (opened from the Subtitles window): the Subtitles window again.
    LaunchedEffect(Unit) { if (VidReturn.subs) { VidReturn.subs = false; panel = Panel.SUBS } }
    if (SubChoiceUi.open) SubtitleChoiceDialog(p, onPick = { id -> player.selectSpu(id); SubChoiceUi.open = false }) { SubChoiceUi.open = false }

    // Auto-download subtitles when nothing in the preferred languages is present.
    LaunchedEffect(p.item?.uri) {
        val item = p.item ?: return@LaunchedEffect
        if (item.isRadio || !st.settings.autoDownloadSubs || st.settings.osApiKey.isBlank()) return@LaunchedEffect
        delay(4000)
        val tracks = player.state.value.spuTracks.filter { it.id >= 0 }
        val langs = st.settings.subLangs.map { it.lowercase() }
        if (tracks.any { t -> langs.any { t.name.lowercase().contains(it) } }) return@LaunchedEffect
        if (tracks.isNotEmpty() && langs.isEmpty()) return@LaunchedEffect
        val os = OpenSubtitles(st.settings)
        val src = st.sources.firstOrNull { it.id == item.sourceId }
        val hash = OsHash.compute(ctx, item.uri, src)
        val (title, year) = guessTitle(item.title)
        os.search(hash?.first, if (hash == null) title else "", if (hash == null) year else "", langs).onSuccess { list ->
            val best = list.firstOrNull { it.hashMatch } ?: list.firstOrNull()
            if (best != null && (best.hashMatch || hash == null)) {
                os.download(best).onSuccess { (bytes, ext) ->
                    val name = SubtitleFiles.nameFor(item, ext)
                    // Never overwrite an existing subtitle without asking: skip the automatic download then.
                    if (!SubtitleFiles.existsNextToVideo(item, name)) {
                        val (ref, _) = SubtitleFiles.saveDownloaded(ctx, item, bytes, ext)
                        player.addSubtitleFile(Uri.fromFile(ref.local)); toast = "Subtitles added (${best.language})"
                    }
                }
            }
        }
    }

    val video: @Composable (Modifier) -> Unit = { m ->
        Box(m.background(Color.Black)) {
            // The picture is made as large as the chosen format allows: it grows (small videos too) until it reaches
            // the edges of the area — Fit / 1:1: the video's own shape; 16:9, 4:3: that shape; Fill: the whole area
            // (stretched); Crop: the whole area, zoomed in by the player.
            // The video view always covers the whole area; the player fits the picture in it by the chosen format
            // with the picture's real proportions (see PlayerController.vlcScale).
            val viewMod = Modifier.fillMaxSize()
            AndroidView(factory = { _ ->
                    (videoFrame.parent as? android.view.ViewGroup)?.removeView(videoFrame)
                    player.attach(videoView)
                    videoFrame
                },
                modifier = viewMod.align(Alignment.Center).onSizeChanged { player.refreshSurface() },
                onRelease = { /* the same view is reused by the next layout; detached when the screen closes */ })
            if (!inPip) GestureLayer(
                onTap = { if (!analysing) controls = !controls; touchTick++ },
                onSeek = { fwd -> val s = st.settings.doubleTapSeekSec * 1000L; player.seekBy(if (fwd) s else -s); toast = if (fwd) "+${st.settings.doubleTapSeekSec} s" else "−${st.settings.doubleTapSeekSec} s" },
                // Long press on the picture: the video's details (replaces the old "hold for 2× speed").
                onHold = { on -> if (on) showDetails = true },
                onVolumeStart = { volDrag.start() },
                onVolume = { total -> if (st.settings.volumeSwipe) toast = "Volume ${volDrag.update(total)}%" },
                onBrightness = { d -> if (st.settings.brightnessSwipe) toast = "Brightness ${changeBrightness(activity, d)}%" },
                locked = locked,
                // Double tap in the middle third of the picture: picture-in-picture (2026-11-21 15:50, replaces the PiP button);
                // left / right thirds still seek back / forward.
                onCenterDouble = { MainActivity.instance?.enterPip() },
            )
            // The time on the picture (13:23): while a video plays; full screen (sideways) it steps aside while the player buttons show (13:29).
            if (!inPip && st.settings.videoClock && (locked || !(landscape && controls))) VideoClock(st.settings, Modifier.align(when (st.settings.videoClockCorner) {
                "tr" -> Alignment.TopEnd; "bl" -> Alignment.BottomStart; "br" -> Alignment.BottomEnd; else -> Alignment.TopStart }))
            if (p.buffering < 100f && !p.isPlaying && p.error.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center), color = accent())
            if (p.error.isNotEmpty()) Text(p.error, color = C.bad, modifier = Modifier.align(Alignment.Center).background(Color(0xAA000000)).padding(12.dp))
            if (toast.isNotEmpty()) Text(toast, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color(0x99000000)).padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }

    val syncPanelOpen = panel == Panel.SYNC_SUB || panel == Panel.SYNC_AUDIO
    // Upright (15:32): always the picture on top with everything else below it (a tall video's "Bigger" gives it more room).
    val fullscreen = inPip || landscape
    val syncBelowVideo = !fullscreen
    val ratio = (if (p.videoW > 0 && p.videoH > 0) p.videoW.toFloat() / p.videoH else 16f / 9f).coerceIn(1f, 3f)

    // The video is always drawn from this one place, so its view is never moved or recreated when the
    // phone rotates or PiP starts (moving it made the picture disappear): only its size and position change.
    // Video format check (from the details pop-up): every format, upright and sideways, photographed and measured.
    val checkNote by FormatCheck.running.collectAsState()
    val checkScope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    fun startCheck() {
        val a = activity ?: return
        if (checking) return
        checking = true; controls = true; panel = Panel.NONE
        checkScope.launch {
            val where = try {
                FormatCheck.run(a, scales, { i -> scaleIdx = i; player.setScale(scales[i].first) }, scaleIdx)
            } catch (_: Throwable) { null }
            checking = false
            ShortNote.show(if (where != null) "Format analysis saved: $where — upload that zip" else "Format analysis could not be saved")
        }
    }
    if (showDetails) VideoDetailsDialog { showDetails = false }
    // Upright (2026-11-21 15:30): a header bar above the picture like the song player's — symbols on the first row,
    // the other two players and the output on the second — and those buttons are no longer drawn on the picture.
    val headerOn = !landscape && !inPip
    val dens = androidx.compose.ui.platform.LocalDensity.current
    var headerHpx by remember { mutableIntStateOf(0) }
    val headerDp = if (headerOn) with(dens) { headerHpx.toDp() } else 0.dp
    // Upright: the picture's place under the header, measured from the layout below, so the video fills exactly it.
    // Worked out directly (18:24: the picture stayed small when it was measured — the view started at 0 height and
    // the player kept that first size): as tall as the video's Fit shape across the width, at most 2/3 of the screen.
    val confP = LocalConfiguration.current
    val realAspect0 = if (p.videoW > 0 && p.videoH > 0) p.videoW.toFloat() / p.videoH else 16f / 9f
    val videoDp = minOf(confP.screenHeightDp * 2f / 3f, confP.screenWidthDp / realAspect0).dp
    // Each time that size changes (video shape known, phone turned), the player is told again.
    LaunchedEffect(videoDp, landscape) { delay(120); player.refreshSurface(); delay(500); player.refreshSurface() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        video(if (fullscreen && !headerOn) Modifier.fillMaxSize()
            else if (fullscreen) Modifier.safeDrawingPadding().padding(top = headerDp).fillMaxSize()
            else Modifier.safeDrawingPadding().padding(top = headerDp).fillMaxWidth().height(videoDp))
        if (headerOn) VideoHeader(nav, locked, openOutput, onLock = { locked = !locked },
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().onSizeChanged { headerHpx = it.height })
        // Analysis mode, not running yet: the button that starts it (and ✕ to leave the mode). Kept off the photos.
        if (analysing && !checking && !inPip) Row(Modifier.align(Alignment.Center).clip(RoundedCornerShape(14.dp)).background(Color(0xD0000000)),
            verticalAlignment = Alignment.CenterVertically) {
            // 22:14 (request 336): the app's buttons (were a bare text and a big ✕ chip).
            Box(Modifier.padding(10.dp)) { Pill("Analyse ${FormatCheck.VIDEOS} videos", filled = true) { startCheck() } }
            SymButton({ FormatCheck.mode.value = false }) { Text("✕", color = Color.White, fontSize = 20.sp) }
        }
        if (checkNote.isNotEmpty()) Text(checkNote, color = Color.White, fontSize = 13.sp, modifier = Modifier.align(Alignment.TopCenter)
            .padding(top = 40.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xB0000000)).padding(horizontal = 10.dp, vertical = 5.dp))
        if (inPip) {
            // Minimised (picture-in-picture): thin progress bar along the bottom (not for live radio/streams).
            if (p.length > 0) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color(0x55FFFFFF))) {
                Box(Modifier.fillMaxWidth((p.time.toFloat() / p.length).coerceIn(0f, 1f)).fillMaxHeight().background(accent()))
            }
            return@Box
        }
        if (fullscreen) {
            // Picture fills the screen; controls and panels sit on top of it.
            if (controls && panel == Panel.NONE) Box(if (headerOn) Modifier.fillMaxSize().safeDrawingPadding().padding(top = headerDp) else Modifier.fillMaxSize()) {
                ControlsOverlay(p, nav, openOutput, locked, scales[scaleIdx].second + "\u0000" + scales[(scaleIdx + 1) % scales.size].second,
                onLock = { locked = !locked }, onPanel = { panel = Panel.SUBS }, onPicture = { panel = Panel.PICT },
                onScale = { scaleIdx = (scaleIdx + 1) % scales.size; player.setScale(scales[scaleIdx].first); toast = scales[scaleIdx].second },
                onRotate = { rotate(activity, landscape) }, onPip = { MainActivity.instance?.enterPip() }, onTouch = { touchTick++ }, openPanel = { panel = it }) }
            
            when (panel) {
                // Hue & saturation over the full-screen picture: a slim bar at the bottom, nothing darkened,
                // so most of the picture stays visible and shows the real effect.
                Panel.DOWNLOAD, Panel.SUBS -> SidePanel(landscape, onClose = { panel = Panel.NONE },
                    // Back: one step (Download → Subtitles → video), for going back and forth (21:09).
                    onBack = { panel = if (panel == Panel.DOWNLOAD) Panel.SUBS else Panel.NONE }, title = panelTitle(panel)) {
                    PanelContent(panel, p, nav, onPanel = { panel = it }, scaleIdx = scaleIdx, scaleTo = scaleTo)
                }
                // Sound and Picture (request 318): the picture not darkened — the lips and the colours stay in view.
                Panel.SOUND, Panel.PICT -> SidePanel(landscape, onClose = { panel = Panel.NONE }, dim = false, title = panelTitle(panel)) {
                    PanelContent(panel, p, nav, onPanel = { panel = it }, scaleIdx = scaleIdx, scaleTo = scaleTo)
                }
                Panel.SYNC_SUB, Panel.SYNC_AUDIO -> OverlaySync(panel == Panel.SYNC_SUB, p, st.settings.syncPanelOpacity,
                    onBack = { panel = if (panel == Panel.SYNC_SUB) Panel.SUBS else Panel.SOUND }) { panel = Panel.NONE }   // done: back to the video
                else -> {}
            }
            // Sideways: the system buttons in a bar that slides down over the picture (17:06).
            if (landscape && !inPip && panel == Panel.NONE) VideoTopBar(p, nav, locked, onLock = { locked = !locked }, openOutput = openOutput)
        } else {
            // Phone upright with a widescreen video: video on top, everything else below it.
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Box(Modifier.fillMaxWidth().height(headerDp))
                // Upright (16:26): the picture is never more than 2/3 of the screen height — as tall as its Fit shape needs
                // across the full width, at most 2/3 — and never scrolls; everything else scrolls in the room left under it.
                Box(Modifier.fillMaxWidth().height(videoDp)) {
                    // On the picture upright: only the position bar (comes and goes with a tap); everything else is below.
                    if (controls && panel == Panel.NONE && !locked) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().keepSubsAbove().background(Color(0x77000000))) {
                        SeekRow(p, Modifier.padding(horizontal = 12.dp, vertical = 2.dp))
                    }
                    
                }
                Box(Modifier.weight(1f).fillMaxWidth().background(C.bg)) {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            when {
                                syncPanelOpen && syncBelowVideo -> PortraitSync(if (panel == Panel.SYNC_SUB) 0 else 1, p, onSwitch = { panel = if (it == 0) Panel.SYNC_SUB else Panel.SOUND },
                                    onBack = { panel = Panel.SUBS }) { panel = Panel.NONE }   // done: back to the video
                                panel != Panel.NONE -> Column(Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(18.dp)).background(seeBg())) { Shaded {
                                    Row(Modifier.fillMaxWidth().padding(start = 0.dp), verticalAlignment = Alignment.CenterVertically) {
                                        SymButton({ panel = if (panel == Panel.DOWNLOAD) Panel.SUBS else Panel.NONE }) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
                                        Text(panelTitle(panel),
                                            color = C.text, fontSize = (17 * btnScale()).sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                                        SymButton({ panel = Panel.NONE }) { Text("✕", color = C.text, fontSize = 28.sp) }
                                    }
                                    PanelContent(panel, p, nav, onPanel = { panel = it }, scaleIdx = scaleIdx, scaleTo = scaleTo)
                                }}
                                else -> PortraitIdle(p, nav, showList = !videoPortrait, onPanel = { panel = Panel.SUBS }, onOutput = openOutput, onPicture = { panel = Panel.PICT }, openPanel = { panel = it },
                                    scaleLabel = scales[scaleIdx].second + "\u0000" + scales[(scaleIdx + 1) % scales.size].second,
                                    onScale = { scaleIdx = (scaleIdx + 1) % scales.size; player.setScale(scales[scaleIdx].first); toast = scales[scaleIdx].second },
                                    onRotate = { rotate(activity, landscape) }, onPip = { MainActivity.instance?.enterPip() })
                            }
                        }
                    }
                }
            }
        }
        // Queue / browse (2026-11-21 14:47): over everything, the video keeps playing.
        if (VideoQueueUi.open) SidePanel(landscape, onClose = { VideoQueueUi.open = false }) {
            VideoQueuePanel(p, nav) { VideoQueueUi.open = false }
        }
    }
}

private fun rotate(a: Activity?, landscape: Boolean) {
    a?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
}

/**
 * Volume swipe: remembers the volume when the finger lands and follows the total distance moved,
 * so slow drags count (each tiny move used to round down to nothing, then jump) and the level
 * tracks the finger. A swipe over ~80 % of the video height goes from silent to full.
 */
internal class VolumeDrag(ctx: Context) {
    private val am = ctx.getSystemService(AudioManager::class.java)
    private var base = 0f
    private var own = false
    private var warned = false
    private var ownBase = 1f
    fun start() {
        // Speaker picked in the app while Android routes media to Bluetooth: Android's volume would change the
        // Bluetooth device, so the swipe changes the app's volume on the device that is playing.
        warned = false
        own = app.prj007.App.instance.output.overriding && !app.prj007.player.BtQuality.on()
        if (own) ownBase = app.prj007.App.instance.player.appVolume
        half = app.prj007.player.HalfVol.usable()
        base = if (half) app.prj007.player.HalfVol.pos(ctx0).toFloat() else am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
    }
    /** Half steps (request 316): the swipe moves over 2 × Android's steps. */
    private var half = false
    private val ctx0 = ctx
    fun update(total: Float): Int {
        if (own) {
            val p = app.prj007.App.instance.player
            p.setAppVolume(ownBase + total * 1.25f)
            return (p.appVolume * 100).toInt()
        }
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        if (half) {
            val h = app.prj007.player.HalfVol
            val np = kotlin.math.round(base + total * 2 * max * 1.25f).toInt().coerceIn(0, 2 * max)
            val cp = h.pos(ctx0)
            if (np != cp && !h.go(ctx0, np, false) && !warned) {
                warned = true
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            }
            return np * 100 / (2 * max)
        }
        val nv = kotlin.math.round(base + total * max * 1.25f).toInt().coerceIn(0, max)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (nv != cur) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, nv, 0)
            // Android's hearing protection ("safe media volume", headphones / Bluetooth) silently refuses raising
            // the volume until you confirm its warning: then ask through Android, which shows that warning.
            if (nv > cur && am.getStreamVolume(AudioManager.STREAM_MUSIC) == cur && !warned) {
                warned = true
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            }
        }
        return am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
    }
}

private fun changeBrightness(a: Activity?, delta: Float): Int = PhoneBrightness.change(a, delta)

/**
 * Songs and radio players in landscape (2026-12-13 00:20 / 00:33, request 274): the strip between the screen's left edge
 * and the album picture / visualisation / clock, the whole height of the left half — a vertical swipe there sets the
 * phone's media volume, as the video player's right-half swipe does. [widthPx]: up to the picture's edge (48 dp at least).
 * [onText] gets "Volume N %" while swiping, null when the finger lifts. (0.13.1 listened on the whole page's box before
 * the page took the touch — it never got the swipe; now the strip is its own layer, over the empty margin.)
 */
@Composable
internal fun VolumeStrip(modifier: Modifier, widthPx: Float, onText: (String?) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val drag = remember { VolumeDrag(ctx) }
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val w = with(dens) { widthPx.coerceAtLeast(48.dp.toPx()).toDp() }
    Box(modifier.fillMaxHeight().width(w).pointerInput(Unit) {
        var total = 0f
        detectVerticalDragGestures(
            onDragStart = { total = 0f; drag.start() },
            onDragEnd = { onText(null) },
            onDragCancel = { onText(null) },
            onVerticalDrag = { change, dy ->
                change.consume()
                total += -dy / size.height
                onText("Volume ${drag.update(total)} %")
            },
        )
    })
}

@Composable
private fun GestureLayer(
    onTap: () -> Unit, onSeek: (Boolean) -> Unit, onHold: (Boolean) -> Unit,
    onVolumeStart: () -> Unit, onVolume: (Float) -> Unit, onBrightness: (Float) -> Unit, locked: Boolean,
    onCenterDouble: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    // A slow volume/brightness swipe must not also count as "hold for 2× speed".
    val dragging = remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()
        .pointerInput(locked) {
            detectTapGestures(
                onTap = { onTap() },
                onDoubleTap = { o ->
                    if (locked) return@detectTapGestures
                    // Middle of a tall video: switch full screen / two thirds; near the edges: seek as before.
                    if (onCenterDouble != null && o.x > size.width / 3f && o.x < size.width * 2f / 3f) onCenterDouble() else onSeek(o.x > size.width / 2)
                },
                onPress = {
                    if (locked) return@detectTapGestures
                    var held = false
                    val job: Job = scope.launch { delay(600); if (!dragging.value) { held = true; onHold(true) } }
                    tryAwaitRelease()
                    job.cancel()
                    if (held) onHold(false)
                },
            )
        }
        .pointerInput(locked) {
            if (locked) return@pointerInput
            var right = false
            var total = 0f
            detectVerticalDragGestures(
                onDragStart = { o -> dragging.value = true; right = o.x > size.width / 2; total = 0f; if (right) onVolumeStart() },
                onDragEnd = { dragging.value = false },
                onDragCancel = { dragging.value = false },
                onVerticalDrag = { change, dy ->
                    change.consume()
                    val d = -dy / size.height
                    total += d
                    if (right) onVolume(total) else onBrightness(d)
                },
            )
        })
}

@Composable
private fun BoxScope.ControlsOverlay(
    p: PlayerState, nav: Navigator, openOutput: () -> Unit, locked: Boolean, scaleLabel: String,
    onLock: () -> Unit, onPanel: () -> Unit, onPicture: () -> Unit, onScale: () -> Unit, onRotate: () -> Unit, onPip: () -> Unit,
    onTouch: () -> Unit, compact: Boolean = false, openPanel: (Panel) -> Unit = {},
) {
    // Never overlapping: on a short video area (wide films with the phone upright) the controls get smaller
    // so the top bar, the centre buttons and the bottom row always have room.
    BoxWithConstraints(Modifier.matchParentSize()) {
        val k = btnScale()
        val fit = if (compact) (maxHeight.value - 40f) / 164f else (maxHeight.value - 110f) / 200f
        CompositionLocalProvider(LocalBtnScale provides minOf(k, fit).coerceAtLeast(0.4f)) {
            ControlsOverlayBody(p, nav, openOutput, locked, scaleLabel, onLock, onPanel, onPicture, onScale, onRotate, onPip, onTouch, compact, openPanel)
        }
    }
}

@Composable
private fun BoxScope.ControlsOverlayBody(
    p: PlayerState, nav: Navigator, openOutput: () -> Unit, locked: Boolean, scaleLabel: String,
    onLock: () -> Unit, onPanel: () -> Unit, onPicture: () -> Unit, onScale: () -> Unit, onRotate: () -> Unit, onPip: () -> Unit,
    onTouch: () -> Unit, compact: Boolean, openPanel: (Panel) -> Unit = {},
) {
    val player = App.instance.player
    val ks = btnScale()
    Box(Modifier.matchParentSize().background(Color(0x66000000)))
    if (locked) {
        SymButton(onLock, Modifier.align(Alignment.TopEnd).padding(12.dp)) { SymIcon(Icons.Filled.Lock, "Unlock controls", tint = Color.White) }
        return
    }
    // Top bar, centre buttons and bottom row stacked in one column: they can never overlap each other.
    Column(Modifier.matchParentSize()) {
    // Upright: top bar on two rows, never squeezed: symbols and text keep a readable size (the user's button size, at least 75 %).
    // Row 1: back, home, title, lock, settings and the status symbols. Row 2 (wraps if needed): output, panels, speed,
    // and the other two players.
    val topK = (App.instance.store.current.settings.buttonScale / 100f).coerceAtLeast(0.75f)
    val landTop = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    // Sideways: everything on one clean row (same readable sizes; it scrolls sideways only if a narrow screen needs it).
    // Sideways (17:06): the system buttons are in the top bar that slides down over the picture (VideoTopBar); the player
    // buttons are in two slim columns at the side edges (drawn below); only room for the bar is kept here.
    if (landTop) Box(Modifier.fillMaxWidth().height(40.dp))
    else CompositionLocalProvider(LocalBtnScale provides topK) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Upright: back, home, lock, settings, Shazam, signs, exit, the other players and the output are in the header
        // bar above the picture (VideoHeader), not on it.
        // Short video area upright (compact): these chips are under the video instead, so nothing overlaps.
        // Request 318: the same two tile rows as under the picture (Subtitles / Sound / Picture, Speed / Browse / Find).
        if (!compact) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoTilesRow(p, scaleLabel.substringBefore('\u0000')) { onTouch(); openPanel(it) }
            VideoToolsRow(p, nav)
        }
    }
    }
    // The format shown now, written on the picture (comes and goes with the other controls).
    if (!landTop) Text(scaleLabel.substringBefore('\u0000'), color = Color.White, fontSize = maxOf(13f * ks, 13f).sp, fontWeight = FontWeight.SemiBold,
        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(1f, 1f), 4f)),
        modifier = Modifier.align(Alignment.End).padding(horizontal = 12.dp))
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
    AutoFitRow(Modifier.padding(horizontal = if (landTop) 116.dp else 8.dp), spacing = if (compact) 28.dp else if (landTop) 36.dp else 56.dp) {
        // Previous / next file of the folder (the list it was opened from).
        // 2026-12-16 19:27 ("all the buttons on video player" like the rest of prj007): the song player's buttons — the
        // same round buttons, sizes, shadow, touch guard, faded when there's no other video, seek step from Settings.
        val seekSec = App.instance.store.state.collectAsState().value.settings.doubleTapSeekSec
        val k = btnScale()
        CtlBtn("⏮", 52, enabled = p.queue.size > 1) { NextBtn.tapPrev(); onTouch() }
        CtlBtn("−$seekSec", 44) { player.seekBy(-seekSec * 1000L); onTouch() }
        Box(Modifier.size(((if (compact) 60 else 76) * k).dp).liteShadow(CircleShape).btnLook(BtnState.MAIN, CircleShape).clip(CircleShape).guardClick("vplay") { player.togglePause(); onTouch() }, contentAlignment = Alignment.Center) {
            Text(if (p.isPlaying) "❚❚" else "▶", color = Color(0xFF1A0E05), fontSize = (26 * k).sp, fontWeight = FontWeight.Bold)
        }
        CtlBtn("+$seekSec", 44) { player.seekBy(seekSec * 1000L); onTouch() }
        CtlBtn("⏭", 52, enabled = p.queue.size > 1) { NextBtn.tap(); onTouch() }
    }
    }
    // Bottom controls: never shrunk (symbols at least 22 sp, text at least 13 sp). Sideways one row; upright it wraps if needed.
    val tallVid = p.videoH > p.videoW && p.videoW > 0
    val landB = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    val symSize = maxOf(20 * ks, 22f).sp
    // Format and Rotate are in the Picture sheet (request 318).
    val bottomItems: @Composable () -> Unit = {
        if (tallVid && !landB) OverlayChip(if (App.instance.store.current.settings.videoTallFull) "Smaller" else "Full screen") {
            App.instance.store.update { it.copy(settings = it.settings.copy(videoTallFull = !it.settings.videoTallFull)) }; onTouch() }
    }
    // Sideways (17:18): the position bar runs under the side columns from edge to edge, 20 dp from each edge.
    if (!compact) Column(Modifier.fillMaxWidth().keepSubsAbove().padding(horizontal = 20.dp, vertical = if (landB) 10.dp else 6.dp)) {
        SeekRow(p, Modifier)
        // Sideways: only the position bar here; format and Rotate are in the right column (17:06).
        if (!landB) androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) { bottomItems() }
    } else androidx.compose.foundation.layout.FlowRow(Modifier.align(Alignment.End).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // Format and Rotate: in the Picture sheet (request 318).
        if (tallVid && !landB) OverlayChip(if (App.instance.store.current.settings.videoTallFull) "Smaller" else "Full screen") {
            App.instance.store.update { it.copy(settings = it.settings.copy(videoTallFull = !it.settings.videoTallFull)) }; onTouch() }
    }
    }
    // Sideways (17:06 / 17:07): the player buttons in two slim columns against the side edges, spread from under the top
    // bar to above the position bar, all one size, shrunk together when the height is short. No Songs / Radio here.
    val landS = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    // Request 318 (option A, 19:20): three tiles on each side — Subtitles, Sound, Picture on the left; Speed, Browse (with
    // Find), Sleep on the right — each with its value, the players' button look; the output is in the top bar.
    if (landS && !compact) VideoSideTiles(p, nav, scaleLabel.substringBefore('\u0000'), openPanel, onTouch)
}


/**
 * On the position bar's area over the picture (2026-12-16 19:49, request 329 — "how can subtitles be displayed under the
 * progress bar?"): while it's shown the subtitle lines are kept above it; when it hides they go back to their place.
 */
@Composable
private fun Modifier.keepSubsAbove(): Modifier {
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { App.instance.player.subsAbove(null) } }
    return this.onGloballyPositioned { c -> App.instance.player.subsAbove(c.boundsInWindow().top) }
}

@Composable
private fun SeekRow(p: PlayerState, modifier: Modifier) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    var jumpAsk by remember { mutableStateOf(false) }
    // 09:03 (as on the song player): a tap or a slide goes there; a long press without sliding opens "Jump to time".
    var moved by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    val frac = if (p.length > 0) (p.time.toFloat() / p.length).coerceIn(0f, 1f) else 0f
    if (jumpAsk) JumpToTimeDialog(p.length) { jumpAsk = false }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(fmtTime(if (dragging != null && moved) (dragging!! * p.length).toLong() else p.time), color = Color.White, fontSize = 13.sp)
        // Thin track and small knob, like the song player's position bar.
        val sc = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = accent(), inactiveTrackColor = Color(0x55FFFFFF))
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Slider(
                value = dragging ?: frac, onValueChange = { dragging = it },
                onValueChangeFinished = {
                    if (held && !moved) { if (p.length > 0) jumpAsk = true } else dragging?.let { App.instance.player.seekFraction(it) }
                    dragging = null
                },
                enabled = p.length > 0 || p.item != null,
                modifier = Modifier.fillMaxWidth().height(26.dp).pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        moved = false; held = false
                        val t0 = down.uptimeMillis
                        while (true) {
                            val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                            if (c.uptimeMillis - t0 > 450) held = true
                            if (!c.pressed) break
                        }
                    }
                },
                colors = sc, thumb = { KnobThumb(Color.White) },
                track = { stt -> SliderDefaults.Track(sliderState = stt, modifier = Modifier.height(4.dp), colors = sc, enabled = p.length > 0 || p.item != null,
                    drawStopIndicator = null, thumbTrackGapSize = 0.dp, trackInsideCornerSize = 0.dp) },
            )
            // While sliding (17:22): the time under the finger, in a bubble above the knob.
            dragging?.takeIf { moved }?.let { f ->
                val x = (maxWidth * f - 34.dp).coerceIn(0.dp, (maxWidth - 68.dp).coerceAtLeast(0.dp))
                Text(fmtTime((f * p.length).toLong()), color = Color(0xFF1A0E05), fontSize = 13.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.offset(x = x, y = (-30).dp).width(68.dp).clip(RoundedCornerShape(8.dp)).background(accent()).padding(vertical = 3.dp))
            }
        }
        Text(if (p.length > 0) "-" + fmtTime(p.length - p.time) else "Live", color = Color.White, fontSize = 13.sp)
    }
}

/**
 * "Jump to time" (2026-11-21 17:22, a double tap on the position bar): a small box with hours : minutes : seconds;
 * a box left empty counts as 0. The last time entered is shown again next time.
 */
@Composable
private fun JumpToTimeDialog(lengthMs: Long, onDone: () -> Unit) {
    val last = remember { KeptChoice.get("video.jumpTo", "00:00:00").split(':').let { l -> List(3) { l.getOrElse(it) { "00" } } } }
    var hh by remember { mutableStateOf(last[0]) }
    var mm by remember { mutableStateOf(last[1]) }
    var ss by remember { mutableStateOf(last[2]) }
    fun go() {
        val h = hh.toIntOrNull() ?: 0; val m = mm.toIntOrNull() ?: 0; val sec = ss.toIntOrNull() ?: 0
        KeptChoice.put("video.jumpTo", "%02d:%02d:%02d".format(h, m, sec))
        val ms = (h * 3600L + m * 60L + sec) * 1000L
        App.instance.player.seekTo(if (lengthMs > 0) ms.coerceIn(0L, (lengthMs - 1000L).coerceAtLeast(0L)) else ms)
        onDone()
    }
    // Laid out to fit the screen (17:53): sideways the time and the buttons on the left, the digit pad on the right;
    // upright one under the other. Keys shrink with the room, so the whole box is always on screen.
    var at by remember { mutableIntStateOf(0) }
    var fresh by remember { mutableStateOf(true) }       // the first digit typed in a box replaces what was there
    val vals = listOf(hh, mm, ss)
    fun setVal(i: Int, v: String) { when (i) { 0 -> hh = v; 1 -> mm = v; else -> ss = v } }
    fun key(k: String) {
        when (k) {
            "⌫" -> { setVal(at, vals[at].dropLast(1)); fresh = false }
            "→" -> { at = (at + 1) % 3; fresh = true }
            else -> {
                val nv = (if (fresh) "" else vals[at]) + k
                setVal(at, nv.takeLast(2)); fresh = false
                if (nv.length >= 2 && at < 2) { at++; fresh = true }
            }
        }
    }
    // Sizes worked out from the screen (17:55): the room left for the pad is split into 3 × 4 keys, the time's digits and
    // the pad's text scale with them — on any resolution, upright or sideways, the whole box is on screen.
    val conf = LocalConfiguration.current
    val land = conf.screenWidthDp > conf.screenHeightDp
    val sw = conf.screenWidthDp.toFloat(); val sh = conf.screenHeightDp.toFloat()
    val gap = 6f
    // Sideways: left part (title, time, buttons) takes ~45 % of the width; the pad the rest, the full height.
    // Upright: the pad gets the height left under the title, the time, the length line and the buttons (~200 dp).
    val padW = if (land) (sw - 64f) * 0.55f else sw - 64f
    val padH = if (land) sh - 72f else sh - 64f - 200f
    val keyW = ((padW - 2 * gap) / 3f).coerceIn(44f, 96f)
    val keyH = ((padH - 3 * gap) / 4f).coerceIn(28f, 64f)
    val keyFont = (minOf(keyW, keyH) * 0.42f).coerceIn(13f, 26f)
    val digitFont = (minOf(if (land) (sw - 64f) * 0.45f else sw - 64f, 320f) / 11f).coerceIn(18f, 34f)
    val leftW = if (land) ((sw - 64f) * 0.45f - 20f).coerceAtLeast(180f) else 0f
    androidx.compose.ui.window.Dialog(onDismissRequest = onDone, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        SeeThroughWindow()   // every pop-up alike (2026-12-16 19:30, request 327): the app pop-up colour, nothing darkened
        val cassette: @Composable () -> Unit = {
            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF111316)).border(1.dp, accent(), RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("hh", "mm", "ss").forEachIndexed { i, ph ->
                    if (i > 0) Text(":", color = C.text, fontSize = digitFont.sp, fontWeight = FontWeight.Bold)
                    Box(Modifier.width((digitFont * 2f).dp).clip(RoundedCornerShape(8.dp)).background(if (i == at) accent().copy(alpha = 0.25f) else Color.Transparent)
                        .clickable { at = i; fresh = true }.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                        if (vals[i].isEmpty()) Text(ph, color = C.muted, fontSize = (digitFont * 0.85f).sp)
                        else Text(vals[i], color = C.text, fontSize = digitFont.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        val info: @Composable () -> Unit = {
            Text(if (lengthMs > 0) "Video length ${fmtTime(lengthMs)} · empty boxes count as 0" else "Empty boxes count as 0",
                color = C.muted, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        val buttons: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                STextButton(onDone) { Text("Cancel") }
                STextButton({ go() }) { Text("Jump", color = accent(), fontWeight = FontWeight.SemiBold) }
            }
        }
        val pad: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "→")).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { k ->
                            Box(Modifier.size(width = keyW.dp, height = keyH.dp).btnLook(BtnState.NORMAL, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).clickable { key(k) },
                                contentAlignment = Alignment.Center) {
                                Text(k, color = if (k == "→") accent() else C.text, fontSize = keyFont.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(seeBg()).padding(16.dp)) { Shaded {
            if (land) Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.width(leftW.dp)) {
                    Text("Jump to time", color = C.text, modifier = Modifier.anchor("Jump to time"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    cassette(); info(); buttons()
                }
                pad()
            } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Jump to time", color = C.text, modifier = Modifier.anchor("Jump to time"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                cassette(); pad(); info(); buttons()
            }
        }}
    }
}

@Composable
private fun OverlayChip(text: String, lit: Boolean = false, onClick: () -> Unit) {
    // 19:27: the app's button look (was see-through white), touch guard, text the buttons' colour.
    val k = btnScale()
    val st = if (lit) BtnState.ACTIVE else BtnState.NORMAL
    Box(Modifier.heightIn(min = maxOf(40 * k, 34f).dp).btnLook(st, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).guardClick("v-chip-$text") { onClick() }
        .padding(horizontal = maxOf(14 * k, 12f).dp), contentAlignment = Alignment.Center) {
        Text(text, color = btnText(st), fontSize = maxOf(14 * k, 13f).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}


@Composable
private fun PortraitIdle(p: PlayerState, nav: Navigator, showList: Boolean, onPanel: () -> Unit, onOutput: () -> Unit, onPicture: () -> Unit = {},
                         scaleLabel: String = "", onScale: () -> Unit = {}, onRotate: () -> Unit = {}, onPip: () -> Unit = {}, openPanel: (Panel) -> Unit = {}) {
    val player = App.instance.player
    val tallVid = p.videoH > p.videoW && p.videoW > 0
    val st by App.instance.store.state.collectAsState()
    // Upright (15:32): every control of the video under the picture, in groups — title, playing, sound & picture,
    // files, picture format; the picture itself only carries the position bar.
    Column(Modifier.fillMaxSize().vScroll().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val rowTitle: @Composable () -> Unit = {
        // Long press on the title: the video's details, with "YouTube" to search the same name (2026-11-21 21:04).
        MarqueeText(p.item?.title ?: "", C.text, Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { VideoDetailsUi.open = true }),
            fontSize = 17.sp, fontWeight = FontWeight.SemiBold, list = "player")
        MobileDataLine(modifier = Modifier.fillMaxWidth())
        }
        // Playing: previous / −10 / play-pause / +10 / next, centred.
        val rowPlaying: @Composable () -> Unit = {
        // 19:27: the song player's row — ⏮ / ⏭ with their line under them, −N / +N lower, the big play, all its sizes.
        val seekSec = st.settings.doubleTapSeekSec
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AutoFitRow(spacing = 12.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(maxOf(62 * btnScale(), 46f).dp)) {
                CtlBtn("⏮", 52, enabled = p.queue.size > 1) { NextBtn.tapPrev() }
                Text("Prev\nvideo", color = C.muted, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Box(Modifier.padding(top = 4.dp)) { CtlBtn("−$seekSec", 44) { player.seekBy(-seekSec * 1000L) } }
            Box(Modifier.size((76 * btnScale()).dp).liteShadow(CircleShape).btnLook(BtnState.MAIN, CircleShape).clip(CircleShape).guardClick("vplay2") { player.togglePause() }, contentAlignment = Alignment.Center) {
                Text(if (p.isPlaying) "❚❚" else "▶", color = Color(0xFF1A0E05), fontSize = (26 * btnScale()).sp, fontWeight = FontWeight.Bold)
            }
            Box(Modifier.padding(top = 4.dp)) { CtlBtn("+$seekSec", 44) { player.seekBy(seekSec * 1000L) } }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(maxOf(62 * btnScale(), 46f).dp)) {
                CtlBtn("⏭", 52, enabled = p.queue.size > 1) { NextBtn.tap() }
                Text("Next\nvideo", color = C.muted, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        }
        // Sleep under play, as on the song / radio players (request 318).
        Box(Modifier.fillMaxWidth().padding(top = 2.dp), contentAlignment = Alignment.Center) { VideoSleepButton() }
        }
        // Request 318 (option A): two rows of tiles with their values, like the song player's — each opens its sheet.
        val rowTiles: @Composable () -> Unit = { VideoTilesRow(p, scaleLabel.substringBefore('\u0000'), openPanel) }
        val rowTools: @Composable () -> Unit = { VideoToolsRow(p, nav) }
        val rowUpNext: @Composable () -> Unit = {
        // Up next (15:36): exactly like the song player's — "Up next" with "Queue › time left" (opens the whole queue),
        // then the next files (as many as Look → "Up next" count), numbered, gliding names, length; long press: menu.
        // The playing video first, lit in the accent colour, then the next ones (19:18: videos don't go round — the list
        // ends with the last one).
        val next = queueWindow(p.queue, p.index, st.settings.upNextCount, round = false)
        val cur = p.item
        if (next.size > 1 && cur != null) Column(Modifier.fillMaxWidth()) {
            var upMenu by remember { mutableIntStateOf(-1) }
            // 2026-12-16 22:12 (request 335): as on the song player — "Up next" above, then the buttons as one row of tiles,
            // the same height, apart from each other and inside the screen (were three different chips squeezed together).
            SectionTitle("Up next")
            TileRow(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                SaveQueueButton(Modifier.weight(1f), tile = true)
                ClearQueueButton(modifier = Modifier.weight(1f), tile = true)
                QueueTimeLeft(cur, Modifier.weight(1f), tile = true) { nav.go(Screen.Queue) }
            }
            val upDrag = remember { QueueDrag() }
            next.forEachIndexed { i, (qi, n) -> androidx.compose.runtime.key(n.uri) {
                val now = qi == p.index
                Row(Modifier.then(upDrag.row(n.uri)).fillMaxWidth().playingBand(now).combinedClickable(onClick = { if (!now) player.jumpTo(qi) }, onLongClick = { upMenu = i })
                    .padding(horizontal = 4.dp, vertical = lrDp(8)), verticalAlignment = Alignment.CenterVertically) {
                    Text("${qi + 1}.", color = if (now) accent() else C.muted, maxLines = 1, softWrap = false, modifier = Modifier.width(30.dp))
                    Box(Modifier.width(6.dp))
                    MarqueeText(n.title, if (now) accent() else C.text, Modifier.weight(1f).padding(end = 4.dp), fontSize = 15.sp, list = "upnext", lineHeight = lrLine(15f))
                    // ≡ on the right, before the length, away from the screen edge (21:04): hold it a moment, then drag.
                    Text("≡", color = C.muted, fontSize = 18.sp, modifier = Modifier.then(upDrag.handle(n.uri,
                        { player.state.value.queue.indexOfFirst { it.uri == n.uri } }, { player.state.value.queue.size }) { a, d ->
                            player.moveInQueue(a, d) }).padding(horizontal = 10.dp, vertical = lrDp(4)))
                    if (n.durationMs > 0) Text(fmtTime(n.durationMs), color = if (now) accent() else C.muted, fontSize = 13.sp)
                    Box { if (upMenu == i) FileMenu(nav, n, true, { upMenu = -1 }, FileMenuExtras(
                        onMoveUp = if (qi > 0) ({ player.moveInQueue(qi, -1) }) else null,
                        onMoveDown = if (qi < p.queue.size - 1) ({ player.moveInQueue(qi, 1) }) else null,
                        inQueue = true, allItems = { player.state.value.queue }, removeLabel = "Remove from queue", onRemove = if (now) null else ({ player.removeFromQueue(qi) }))) }
                }
            } }
        }
        }
        // In the order set in Look → "Order of the player rows" → Video.
        for (id in videoRowOrder(st.settings)) when (id) {
            "title" -> rowTitle(); "playing" -> rowPlaying(); "tiles" -> rowTiles(); "tools" -> rowTools(); "eq" -> EqPlayerButton(nav)
            "notif" -> NotifButton(); "upnext" -> rowUpNext()       // as on the song player (no extra margins)
        }
    }
}

@Composable
private fun SidePanel(landscape: Boolean, onClose: () -> Unit, onBack: (() -> Unit)? = null, dim: Boolean = false, title: String = "", content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // [dim] false (Sound, Picture, request 318): the picture isn't darkened; a tap on it still closes.
        Box(Modifier.fillMaxSize().then(if (dim) Modifier.background(Color(0x80000000)) else Modifier).clickable(onClick = onClose))
        // Not darkened and upright (a tall video full screen): the lower half only, the picture above stays in view.
        val shape = if (!landscape && !dim) RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp) else RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
        Column((if (!landscape && !dim) Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f)
            else Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(if (landscape) (if (dim) 0.6f else 0.52f) else 1f))
            .clip(shape).background(seeBg()).then(if (!dim) Modifier.border(1.dp, accent().copy(alpha = 0.5f), shape) else Modifier).safeDrawingPadding().padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Back: one step up (sub-panel → Subtitles → video); ✕ closes.
                SymButton(onBack ?: onClose) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
                Text(title, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp))
                SymButton(onClose) { Text("✕", color = C.text, fontSize = 18.sp) }
            }
            Shaded { content() }
        }
    }
}

@Composable
private fun panelTitle(panel: Panel) = when (panel) {
    Panel.DOWNLOAD -> "Download subtitles"; Panel.SUBS -> "Subtitles"; Panel.SOUND -> "Sound"; Panel.PICT -> "Picture"; else -> "Subtitles"
}

@Composable
private fun PanelContent(panel: Panel, p: PlayerState, nav: Navigator, onPanel: (Panel) -> Unit, scaleIdx: Int = 0, scaleTo: (Int) -> Unit = {}) {
    when (panel) {
        // Done: straight to the video; back: one step, to Subtitles (21:09).
        Panel.DOWNLOAD -> DownloadPanel(p, onDone = { onPanel(Panel.NONE) }) { onPanel(Panel.SUBS) }
        Panel.SUBS -> SubsSheet(p, nav, onPanel)
        Panel.SOUND -> SoundSheet(p)
        Panel.PICT -> PictSheet(scaleIdx, scaleTo) { onPanel(Panel.NONE) }
        else -> SubsSheet(p, nav, onPanel)
    }
}

/** Hue and saturation sliders, applied to the picture while you drag. */
@Composable
private fun PicturePanel(onBack: () -> Unit, top: @Composable () -> Unit = {}) {
    val player = App.instance.player
    val st by App.instance.store.state.collectAsState()
    var hue by remember(st.settings.pictureHue) { mutableStateOf(st.settings.pictureHue) }
    var sat by remember(st.settings.pictureSat) { mutableStateOf(st.settings.pictureSat) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        top()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Hue", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Hue").weight(1f))
            Text("%+.1f°".format(java.util.Locale.US, hue), color = accent(), fontWeight = FontWeight.SemiBold)
        }
        // Fine range: −20° … +20° over the whole slider, steps of 0.1°.
        ThinSlider(hue.coerceIn(-20f, 20f), { hue = (if (kotlin.math.abs(it) < 0.3f) 0f else Math.round(it * 10f) / 10f); player.setPicture(hue, sat, false) },
            onValueChangeFinished = { player.setPicture(hue, sat, true) }, valueRange = -20f..20f,)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Saturation", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Saturation").weight(1f))
            Text("${(sat * 100).toInt()} %", color = accent(), fontWeight = FontWeight.SemiBold)
        }
        ThinSlider(sat, { sat = (if (kotlin.math.abs(it - 1f) < 0.03f) 1f else it); player.setPicture(hue, sat, false) },
            onValueChangeFinished = { player.setPicture(hue, sat, true) }, valueRange = 0f..3f,)
        var hl by remember(st.settings.pictureHighlights) { mutableStateOf(st.settings.pictureHighlights) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bright areas", color = C.text, fontSize = 15.sp, modifier = Modifier.anchor("Bright areas").weight(1f))
            Text(if (hl < 0.01f) "Off" else "toned down ${(hl * 100).toInt()} %", color = accent(), fontWeight = FontWeight.SemiBold)
        }
        ThinSlider(hl, { hl = (Math.round(it * 20f) / 20f); player.setHighlights(hl, false) },
            onValueChangeFinished = { player.setHighlights(hl, true) }, valueRange = 0f..1f,)
        Text("Burnt-out white areas glare less and show what detail is left (it can't bring back detail that isn't in the video). Kept for all videos.",
            color = C.muted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Reset") { hue = 0f; sat = 1f; hl = 0f; player.setPicture(0f, 1f, true); player.setHighlights(0f, true) }
        }
        Text("0° and 100 % = original colours; back to them when the video player closes.", color = C.muted, fontSize = 12.sp)
        Box(Modifier.height(12.dp))
    }
}




@Composable
private fun TrackRow(name: String, selected: Boolean, onClick: () -> Unit) {
    val a = accent()
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).clip(RoundedCornerShape(10.dp)).background(if (selected) Color(0x14FFFFFF) else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).clip(CircleShape).border(2.dp, if (selected) a else Color(0xFF5A606B), CircleShape), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(a))
        }
        Text(name, color = C.text, fontSize = 14.sp, modifier = Modifier.padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------- Subtitle download ----------------

@Composable
private fun DownloadPanel(p: PlayerState, onDone: () -> Unit = {}, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val st by App.instance.store.state.collectAsState()
    val item = p.item ?: run { Text(noVideoText(p), color = C.muted, fontSize = 14.sp, modifier = Modifier.padding(12.dp)); return }
    val scope = rememberCoroutineScope()
    val (title0, year0) = remember(item.uri) { guessTitle(item.title) }
    var query by remember { mutableStateOf(title0) }
    var langs by remember { mutableStateOf(st.settings.subLangs.toSet()) }
    var results by remember { mutableStateOf<List<SubResult>?>(null) }
    var status by remember { mutableStateOf("") }
    var hash by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Triple<ByteArray, String, String>?>(null) }
    val os = remember(st.settings) { OpenSubtitles(st.settings) }

    fun search() {
        scope.launch {
            results = null; status = "Searching…"
            if (hash == null) hash = OsHash.compute(ctx, item.uri, st.sources.firstOrNull { it.id == item.sourceId })?.first
            val r = os.search(hash, query, if (query == title0) year0 else "", langs.toList())
            r.onSuccess { results = it; status = if (it.isEmpty()) "No subtitles found" else "" }.onFailure { results = emptyList(); status = it.message ?: "Search failed" }
        }
    }
    LaunchedEffect(Unit) { if (os.configured) search() else status = "Add your OpenSubtitles API key, username and password in Settings to download subtitles." }

    // Choosing a subtitle (2026-11-21 16:33) does everything else by itself: downloads it, saves it next to the video
    // under a free name (never overwriting one there; in the app when the video's folder can't be written), loads it
    // into the player with the app's subtitle format, shows it, saves it as this video's subtitles and closes the panel.
    fun use(r: SubResult) {
        scope.launch {
            status = "Downloading…"
            os.download(r).onSuccess { (bytes, ext) ->
                val name = SubtitleFiles.freeName(item, ext, r.language)
                val (ref, where) = SubtitleFiles.saveDownloaded(ctx, item, bytes, ext, name)
                val pl = App.instance.player
                if (pl.styleChanged()) pl.applyStyle()
                pl.addSubtitleFile(Uri.fromFile(ref.local), keep = true)
                ShortNote.show("Subtitles on (${r.language.uppercase()}) · $where")
                onDone()
            }.onFailure { status = it.message ?: "Download failed" }
        }
    }

    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Detected: $title0 ${if (year0.isNotEmpty()) "($year0)" else ""}" + if (hash != null) " · file hash" else "", color = C.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // ▲ ▼ step through the results (highlighted, scrolled into view).
        val reqs = remember(results) { List(results?.size ?: 0) { androidx.compose.foundation.relocation.BringIntoViewRequester() } }
        var at by remember(results) { mutableStateOf(-1) }
        fun step(k: Int) { if (reqs.isEmpty()) return; at = (k + reqs.size) % reqs.size; scope.launch { reqs[at].bringIntoView() } }
        SmallSearchBar(query, { query = it }, "Search subtitles", reqs.size, at.coerceAtLeast(0), { step(at - 1) }, { step(at + 1) }, onSearch = { search() })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (st.settings.subLangs + listOf("en", "es", "fr", "de", "it", "pt", "ro")).distinct().forEach { l ->
                Pill(l.uppercase(), selected = l in langs) { langs = if (l in langs) langs - l else langs + l }
            }
        }
        if (status.isNotEmpty()) Text(status, color = C.muted, fontSize = 13.sp)
        results?.forEachIndexed { ri, r ->
            Row(Modifier.fillMaxWidth().then(if (ri < reqs.size) Modifier.bringIntoViewRequester(reqs[ri]) else Modifier)
                .btnLook(if (ri == at) BtnState.TINT else BtnState.NORMAL, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).clickable { use(r) }
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(r.match, color = if (r.hashMatch) C.ok else C.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (r.hashMatch) Color(0xFF1E3A27) else Color(0xFF2A2F38)).padding(horizontal = 6.dp, vertical = 3.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(r.release, color = C.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${r.language.uppercase()} · ${r.format} · ${r.downloads} downloads" + (if (r.rating > 0) " · rated ${"%.1f".format(r.rating)}" else "") +
                        (if (!r.hashMatch) " · may need sync" else "") + (if (r.hearingImpaired) " · HI" else ""), color = C.muted, fontSize = 12.sp)
                }
                Pill("Use", filled = true) { use(r) }
            }
        }
        Text("Tap a subtitle: it's saved next to the video (never over another one), put on and kept for this video. Fine-tune timing with Sync.", color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
    }
    pending?.let { (bytes, ext, name) ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Replace the existing subtitle?") },
            text = { Text("$name already exists next to the video and will be overwritten.") },
            confirmButton = { STextButton({
                pending = null
                scope.launch {
                    val (ref, where) = SubtitleFiles.saveDownloaded(ctx, item, bytes, ext)
                    App.instance.player.addSubtitleFile(Uri.fromFile(ref.local)); status = where; onBack()
                }
            }) { Text("Replace") } },
            dismissButton = { STextButton({ pending = null; status = "Kept the existing subtitle" }) { Text("Cancel") } },
        )
    }
}

// ---------------- Subtitle style ----------------

private val fonts = listOf("sans-serif" to "Roboto", "sans-serif-condensed" to "Condensed", "sans-serif-medium" to "Medium", "serif" to "Noto Serif", "monospace" to "Mono")
private val colors = listOf(0xFFFFFF to "White", 0xFFE14D to "Yellow", 0xC9CCD2 to "Light grey", 0x5CE1E6 to "Cyan", 0x7BD88F to "Green")
/** Colours for the subtitles' border and shadow. */
private val EDGE_COLOURS = listOf(0x000000, 0x404040, 0x808080, 0xFFFFFF, 0x1E3A8A, 0x7F1D1D)

/** A row of round colour swatches, the chosen one ringed. */
@Composable
private fun SubColours(list: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        list.forEach { c ->
            Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0xFF000000 or c.toLong()))
                .border(if (selected == c) 3.dp else 1.dp, if (selected == c) accent() else C.line, CircleShape).clickable { onPick(c) })
        }
    }
}

/**
 * Subtitle format (2026-11-21 16:21): Settings → Video → "Subtitle format", also opened by the video player's
 * "Subs format" button. Saved at once; the playing video takes it on when you go back to it.
 */
@Composable
fun SubtitleFormatSettings() {
    val store = App.instance.store
    val st by store.state.collectAsState()
    val s = st.subStyle
    fun set(n: SubStyle) = store.update { it.copy(subStyle = n) }
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Text subtitles (SRT, VTT…; styled ASS ones keep their own look)", color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Pill("Reset") { set(SubStyle()) }
        }
        // Preview (2026-11-21 16:21): a picture shaped like the video playing (16:9 when none), with the subtitle drawn
        // in proportion to it as the player draws it — font size, border, shadow and height all scaled with the picture.
        val ps = App.instance.player.state.collectAsState().value
        val aspect = (if (ps.videoW > 0 && ps.videoH > 0) ps.videoW.toFloat() / ps.videoH else 16f / 9f).coerceIn(0.4f, 3f)
        val conf = androidx.compose.ui.platform.LocalConfiguration.current
        val scrMin = minOf(conf.screenWidthDp, conf.screenHeightDp).toFloat(); val scrMax = maxOf(conf.screenWidthDp, conf.screenHeightDp).toFloat()
        // Height of the picture when it plays sideways (full screen): the subtitle margin is counted in screen pixels.
        val playH = minOf(scrMin, scrMax / aspect)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val pw = if (aspect >= 1f) maxWidth else maxWidth * 0.6f
            val ph = pw / aspect
            Box(Modifier.align(Alignment.Center).width(pw).height(ph).clip(RoundedCornerShape(6.dp))
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF3A5068), Color(0xFF1E2A36), Color(0xFF2E3B2A))))) {
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val rel = (16f * 100f / s.sizePct.coerceIn(50, 200)).toInt().coerceIn(4, 40)
                val fontDp = ph / rel
                val fs = with(dens) { fontDp.toSp() }
                val fam = when (s.font) { "serif" -> FontFamily.Serif; "monospace" -> FontFamily.Monospace; else -> FontFamily.SansSerif }
                val wt = if (s.bold) FontWeight.Bold else FontWeight.Medium
                val line = "Subtitle preview line\non two rows"
                val up = ph * ((0.02f + 0.09f * (s.posStep - 1)) * scrMin / playH).coerceAtMost(0.85f)
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = up).then(if (s.box) Modifier.background(Color(0xA0000000)).padding(horizontal = fontDp * 0.3f) else Modifier)) {
                    if (s.shadowWidth > 0) {
                        val d = fontDp * (s.shadowWidth * 0.02f)
                        val rad = Math.toRadians(s.shadowAngle.toDouble())
                        Text(line, color = Color(0xFF000000 or s.shadowColor.toLong()).copy(alpha = (100 - s.shadowTransp) / 100f), fontSize = fs, fontWeight = wt, fontFamily = fam,
                            textAlign = TextAlign.Center, lineHeight = fs * 1.15f,
                            modifier = Modifier.offset(x = d * kotlin.math.cos(rad).toFloat(), y = -d * kotlin.math.sin(rad).toFloat()))
                    }
                    if (s.outlineWidth > 0) Text(line, color = Color(0xFF000000 or s.outlineColor.toLong()), fontSize = fs, fontWeight = wt, fontFamily = fam,
                        textAlign = TextAlign.Center, lineHeight = fs * 1.15f,
                        style = androidx.compose.ui.text.TextStyle(drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = with(dens) { (fontDp * s.outlineWidth * 0.05f).toPx() }, join = androidx.compose.ui.graphics.StrokeJoin.Round)))
                    Text(line, color = Color(0xFF000000 or s.color.toLong()), fontSize = fs, fontWeight = wt, fontFamily = fam, textAlign = TextAlign.Center, lineHeight = fs * 1.15f)
                }
            }
        }
        Text(if (ps.videoW > 0) "Preview shaped like the video playing (${ps.videoW}×${ps.videoH})" else "Preview of a 16:9 video", color = C.muted, fontSize = 12.sp)
        Text("Font", color = C.muted, fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            fonts.forEach { (f, l) -> Pill(l, selected = s.font == f) { set(s.copy(font = f)) } }
        }
        // Font size.
        SliderArea("Font size", "${s.sizePct} %") {
            ThinSlider(s.sizePct.toFloat(), { set(s.copy(sizePct = it.toInt())) }, valueRange = 50f..200f, steps = 14, modifier = Modifier.fillMaxWidth(),
                )
        }
        // On / off as a switch (2026-11-28 10:04), on its own row (18:50).
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Bold", color = C.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
            AppSwitch(s.bold, { set(s.copy(bold = it)) })
        }
        // Font colour.
        Text("Font colour", color = C.muted, fontSize = 13.sp)
        SubColours(colors.map { it.first }, s.color) { set(s.copy(color = it)) }
        // Font border: colour and width.
        Text("Font border · width ${if (s.outlineWidth == 0) "none" else s.outlineWidth.toString()}", color = C.muted, fontSize = 13.sp)
        SubColours(EDGE_COLOURS, s.outlineColor) { set(s.copy(outlineColor = it)) }
        ThinSlider(s.outlineWidth.toFloat(), { set(s.copy(outlineWidth = Math.round(it))) }, valueRange = 0f..10f, steps = 9,
            )
        // Font shadow: colour, width, direction, transparency.
        Text("Font shadow · width ${if (s.shadowWidth == 0) "none" else s.shadowWidth.toString()}", color = C.muted, fontSize = 13.sp)
        SubColours(EDGE_COLOURS, s.shadowColor) { set(s.copy(shadowColor = it)) }
        ThinSlider(s.shadowWidth.toFloat(), { set(s.copy(shadowWidth = Math.round(it))) }, valueRange = 0f..10f, steps = 9,
            )
        if (s.shadowWidth > 0) {
            Text("Shadow direction", color = C.muted, fontSize = 13.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(315 to "↘", 270 to "↓", 225 to "↙", 180 to "←", 135 to "↖", 90 to "↑", 45 to "↗", 0 to "→").forEach { (deg, l) ->
                    Pill(l, selected = s.shadowAngle == deg) { set(s.copy(shadowAngle = deg)) }
                }
            }
            Text("Shadow transparency · ${s.shadowTransp}%", color = C.muted, fontSize = 13.sp)
            ThinSlider(s.shadowTransp.toFloat(), { set(s.copy(shadowTransp = (Math.round(it / 5f) * 5).coerceIn(0, 100))) }, valueRange = 0f..100f, steps = 19,
                )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Dark box behind the text", color = C.text, fontSize = 14.sp, modifier = Modifier.anchor("Dark box behind the text").weight(1f))
            AppSwitch(s.box, { set(s.copy(box = it)) })
        }
        // Position on the picture: 10 steps from the bottom up.
        Text("Position on the picture · ${s.posStep} of 10 (1 = bottom, 10 = top)", color = C.muted, fontSize = 13.sp)
        ThinSlider(s.posStep.toFloat(), { set(s.copy(posStep = Math.round(it).coerceIn(1, 10))) }, valueRange = 1f..10f, steps = 8,
            )
        Text("Long lines are split by the player to the picture's width; every line stays on the picture.", color = C.muted, fontSize = 12.sp)
        Text("Applies to all videos; a playing video takes it on when you go back to the player (it reopens at the same spot for a moment).",
            color = C.muted, fontSize = 12.sp)
    }
}

// ---------------- Sync ----------------

private class QuickSync { var t1 = 0L }

@Composable
private fun SyncControls(subs: Boolean, p: PlayerState, compact: Boolean, onDone: () -> Unit) {
    val player = App.instance.player
    val value = if (subs) p.spuDelayMs else p.audioDelayMs
    fun set(v: Long) = if (subs) player.setSpuDelay(v) else player.setAudioDelay(v)
    var scope by remember(subs) { mutableStateOf(if (subs) "file" else "device") }
    val q = remember(subs) { QuickSync() }
    var step1 by remember(subs) { mutableStateOf(false) }
    var info by remember { mutableStateOf("") }
    val co = rememberCoroutineScope()
    val ctx = LocalContext.current
    val steps = listOf(-1000L to "−1 s", -100L to "−0.1 s", -50L to "−0.05 s", 50L to "+0.05 s", 100L to "+0.1 s", 1000L to "+1 s")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (value >= 0) "+$value ms" else "$value ms", color = accent(), fontSize = if (compact) 22.sp else 32.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Text(if (subs) "Text comes after the voice? Move it earlier (−)" else "Voice comes after the lips move? Move sound earlier (−)",
            color = Color(0xFFE2E4E8), fontSize = 12.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            steps.forEach { (d, l) -> SyncBtn(l) { set(value + d) } }
            SyncBtn("Reset") { set(0) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Subtitles: "Heard the line" is in the Subtitles sheet only (one place, 19:33); here the steps.
            if (!subs) {
                SyncBtn("1 · Saw it", highlight = step1) { q.t1 = System.currentTimeMillis(); step1 = true }
                SyncBtn("2 · Heard it") {
                    if (step1) { set(value - (System.currentTimeMillis() - q.t1)); step1 = false }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Apply to", color = Color(0xFFE2E4E8), fontSize = 12.sp)
            if (subs) {
                Pill("This file", selected = scope == "file") { scope = "file" }
                Pill("Whole folder", selected = scope == "folder") { scope = "folder" }
            } else {
                Pill("This file", selected = scope == "file") { scope = "file" }
                Pill(player.currentOutputName.ifEmpty { "This output" }, selected = scope == "device") { scope = "device" }
            }
            Pill("Done", filled = true) {
                val item = p.item
                if (subs && scope == "file" && item != null && value != 0L) {
                    // Write the correction into the subtitle file itself when it is a separate file.
                    co.launch {
                        // Plex (2026-12-10 11:52): the subtitle in use (a downloaded one too), else its first file.
                        val ref = (if (item.uri.startsWith("plex://")) SubtitleFiles.current(item) else null) ?: SubtitleFiles.findSidecar(ctx, item)
                        if (ref != null) {
                            SubtitleFiles.applyShift(ctx, ref, value).onSuccess { msg ->
                                player.setSpuDelay(0); player.saveSpuDelay("file")
                                player.addSubtitleFile(Uri.fromFile(ref.local)); info = msg
                            }.onFailure { player.saveSpuDelay("file"); info = "Saved for this file in the app" }
                        } else { player.saveSpuDelay("file"); info = "Subtitle is inside the video: offset saved for this file" }
                        onDone()
                    }
                } else {
                    if (subs) player.saveSpuDelay(scope) else player.saveAudioDelay(scope)
                    onDone()
                }
            }
        }
        val item = p.item
        if (subs && item != null) {
            val ref = SubtitleFiles.current(item)
            if (ref != null && SubtitleFiles.canUndo(ctx, ref)) SyncBtn("Undo timing change") {
                co.launch { SubtitleFiles.undo(ctx, ref).onSuccess { info = it; player.addSubtitleFile(Uri.fromFile(ref.local)) } }
            }
        }
        if (info.isNotEmpty()) Text(info, color = Color(0xFFE2E4E8), fontSize = 12.sp)
    }
}

@Composable
private fun SyncBtn(text: String, highlight: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.btnLook(if (highlight) BtnState.ACTIVE else BtnState.NORMAL, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp))
        .guardClick("v-sync-$text") { onClick() }.padding(horizontal = BTN_PAD_H, vertical = BTN_PAD_V), contentAlignment = Alignment.Center) {
        Text(text, color = if (highlight) onAccent(accent()) else C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** See-through panel over the picture (landscape, or portrait-format video). Never scrolls; items wrap instead. */
@Composable
private fun BoxScope.OverlaySync(subs: Boolean, p: PlayerState, opacity: Int, onBack: () -> Unit, onDone: () -> Unit) {
    val store = App.instance.store
    var top by remember(subs) { mutableStateOf(subs) }
    Column(Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter).safeDrawingPadding().padding(12.dp).widthIn(max = 720.dp).fillMaxWidth()
        .clip(RoundedCornerShape(16.dp)).background(seeBg()).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(16.dp))
        .padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Shaded {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SymButton(onBack) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
            Text(if (subs) "Subtitle sync" else "Sound sync", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            SymButton(onDone) { Text("✕", color = Color.White, fontSize = 20.sp) }
            // The video's own pop-up opacity (19:32: separate from the songs' / radio's), changed here too.
            Text("Pop-up $opacity%", color = C.text, fontSize = 12.sp)
            ThinSlider(opacity.toFloat(), { v -> store.update { it.copy(settings = it.settings.copy(syncPanelOpacity = (Math.round(v / 5f) * 5).coerceIn(20, 100))) } }, valueRange = 20f..100f,
                modifier = Modifier.widthIn(min = 120.dp, max = 160.dp))
            SyncBtn(if (top) "Move ↓" else "Move ↑") { top = !top }
        }
        SyncControls(subs, p, compact = true, onDone = onDone)
    }}
}

/** Phone upright with a widescreen video: the sync card sits below the picture, so it is opaque. */
@Composable
private fun PortraitSync(which: Int, p: PlayerState, onSwitch: (Int) -> Unit, onBack: () -> Unit = {}, onDone: () -> Unit) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(18.dp)).background(seeBg()).scrollbar(scroll).verticalScroll(scroll).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) { Shaded {
        Row(verticalAlignment = Alignment.CenterVertically) {
        SymButton(onBack) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
        Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(C.bg).padding(3.dp)) {
            listOf("Subtitle sync", "Sound sync").forEachIndexed { i, l ->
                Box(Modifier.weight(1f).btnLook(if (which == i) BtnState.ACTIVE else BtnState.NORMAL, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)).clickable { onSwitch(i) },
                    contentAlignment = Alignment.Center) { Text(l, color = if (which == i) onAccent(accent()) else C.muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(vertical = BTN_PAD_V)) }
            }
        }
        SymButton(onDone) { Text("✕", color = C.text, fontSize = 20.sp) }
        }
        SyncControls(which == 0, p, compact = false, onDone = onDone)
    }}
}


/** Asks the video player to open its details (long press on the title, 2026-11-21 21:04). */
object VideoDetailsUi {
    var open by mutableStateOf(false)
}

/**
 * Long press on a playing video: all its details in fixed sections and order (File, Source, Video, Audio, Subtitles,
 * Tags, Playback), label on the left, value on the right; refreshed every 2 s; tap a line to copy it.
 */
@Composable
private fun VideoDetailsDialog(onDone: () -> Unit) {
    var secs by remember { mutableStateOf(App.instance.player.videoDetails()) }
    LaunchedEffect(Unit) { while (true) { UiAlive.await(); delay(2000); secs = App.instance.player.videoDetails() } }
    val v = App.instance.player.state.collectAsState().value.item?.takeIf { !it.isMusic && !it.isRadio }
    DetailsDialog("Video details", secs, emptyText = "No video playing.", youtube = v, onDone = onDone)
}




/**
 * Video queue (2026-11-21 14:47): what's playing, everything after it (tap: play it; long press: Play next, move,
 * details …; ✕: take it out of the queue), "Clear the rest", and Browse — the folder in the Library to pick or queue
 * other files (Back comes back to the video).
 */
@Composable
private fun VideoQueuePanel(p: PlayerState, nav: Navigator, onClose: () -> Unit) {
    val player = App.instance.player
    val next = if (p.index >= 0) p.queue.drop(p.index + 1) else emptyList()
    var menu by remember { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Queue", color = C.text, modifier = Modifier.anchor("Queue"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        val from = p.origin.title.takeIf { it.isNotEmpty() && p.origin.kind != "single" }
        if (from != null) Text((if (p.origin.kind == "playlist") "Playlist: " else "Folder: ") + from, color = C.muted, fontSize = 13.sp, maxLines = 1)
        Text("Now playing", color = accent(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        MarqueeText(p.item?.title ?: "", C.text, Modifier.fillMaxWidth(), fontSize = 15.sp, list = "upnext")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Up next · ${next.size}", color = accent(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (next.isNotEmpty()) ClearQueueButton(modifier = Modifier.width(150.dp), tile = true)
        }
        Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).vScroll()) {
            if (next.isEmpty()) Text("Nothing after this video. Use Browse to add files.", color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
            next.forEachIndexed { i, n ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().combinedClickable(onClick = { player.jumpTo(p.index + 1 + i) }, onLongClick = { menu = i })
                    .padding(start = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", color = C.muted, maxLines = 1, modifier = Modifier.width(30.dp))
                    MarqueeText(n.title, C.text, Modifier.weight(1f).padding(end = 8.dp), fontSize = 15.sp, list = "upnext")
                    if (n.durationMs > 0) Text(fmtTime(n.durationMs), color = C.muted, fontSize = 13.sp)
                    SymButton({ player.removeFromQueue(p.index + 1 + i) }) { Text("✕", color = C.bad, fontSize = 20.sp) }
                    Box { if (menu == i) FileMenu(nav, n, true, { menu = -1 }, FileMenuExtras(
                        onMoveUp = if (i > 0) ({ player.moveInQueue(p.index + 1 + i, -1) }) else null,
                        onMoveDown = if (p.index + 2 + i < p.queue.size) ({ player.moveInQueue(p.index + 1 + i, 1) }) else null,
                        inQueue = true, allItems = { player.state.value.queue }, removeLabel = "Remove from queue", onRemove = { player.removeFromQueue(p.index + 1 + i) })) }
                }
            }
        }
        Pill("📂 Browse files to add", filled = true, modifier = Modifier.fillMaxWidth()) { onClose(); openOrigin(nav, keepStack = true, video = true) }
    }
}


/** Header bar of the video player upright, like the song player's: symbols, then the other two players and the output. */
@Composable
private fun VideoHeader(nav: Navigator, locked: Boolean, openOutput: () -> Unit, onLock: () -> Unit, modifier: Modifier) {
    Scaled {
        Column(modifier.fillMaxWidth().background(Color.Black).padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FitRow(Modifier.fillMaxWidth()) {
                if (locked) {
                    // Locked: only the lock, to unlock.
                    Grow()
                    SymButton(onLock) { SymIcon(Icons.Filled.Lock, "Unlock controls", tint = accent()) }
                } else {
                    SymButton({ nav.back() }) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                    HomeButton(nav, Color.White)
                    SymButton(onLock) { SymIcon(Icons.Filled.Lock, "Lock controls", tint = Color.White) }
                    // Video player → Video settings.
                    SymButton({ nav.go(Screen.SettingsGroup("video")) }) { SymIcon(Icons.Filled.Settings, "Video settings", tint = Color.White) }
                    ShazamButton(Color.White)
                    BackgroundWorkButton()
                    ScreenOnSign(Color.White)
                    ExitButton(Color.White)
                }
            }
            if (!locked) FitRow(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                // The other two players (each resumes what it last played), then the output on the right.
                Row(verticalAlignment = Alignment.CenterVertically) { PlayerSwitchButtons(nav, "video", Color.White) }
                // The spatializer's button left of the output, as on the songs / radio players (349; any new development in both).
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { SpatialButton(nav, Color.White); OutputPill(openOutput) }
            }
        }
    }
}




/** The subtitle choice pop-up is open (on opening a video, or the "Subs/Change" button, 2026-11-21 16:36). */
private object SubChoiceUi {
    var open by androidx.compose.runtime.mutableStateOf(false)
}

/** Videos already asked about their subtitles in this session. */
private object SubAskOnce {
    val asked = HashSet<String>()
}

/** Choose the subtitles of the video just opened: "Off" and every track; the choice closes the pop-up. */
@Composable
private fun SubtitleChoiceDialog(p: PlayerState, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val tracks = p.spuTracks.filter { it.id >= 0 }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        // Never taller than the screen (sideways it was cut, 19:46): the list takes the room left and scrolls.
        val maxH = (LocalConfiguration.current.screenHeightDp * 0.92f).dp
        SeeThroughWindow()
        Column(Modifier.fillMaxWidth().heightIn(max = maxH).clip(RoundedCornerShape(20.dp)).background(seeBg()).padding(vertical = 8.dp)) { Shaded {
            Text("Subtitles", color = C.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.anchor("Subtitles").padding(horizontal = 20.dp, vertical = 6.dp))
            // The video's file name (19:12, request 318), to compare with the subtitle files' names.
            Box(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) { VideoFileBand(p) }
            Text(if (tracks.isEmpty()) "No subtitles in this video yet (download or add one with the Subtitles button)." else "This video has subtitles. Choose one:",
                color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
            Column(Modifier.weight(1f, fill = false).vScroll().padding(top = 6.dp)) {
                (listOf(Track(-1, "Off")) + tracks).forEach { t ->
                    val on = if (t.id < 0) p.spuTrack < 0 else t.id == p.spuTrack
                    // The one in use highlighted (16:37): accent-tinted band with an accent edge.
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp).clip(RoundedCornerShape(12.dp))
                        .then(if (on) Modifier.background(accent().copy(alpha = 0.22f)).border(1.dp, accent(), RoundedCornerShape(12.dp)) else Modifier)
                        .clickable { onPick(t.id) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (on) "●" else "○", color = if (on) accent() else C.muted, fontSize = 16.sp, modifier = Modifier.width(28.dp))
                        Text(t.name, color = if (on) accent() else C.text, fontSize = 16.sp, maxLines = 2, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f))
                        if (on) Text("in use", color = accent(), fontSize = 12.sp)
                    }
                }
            }
            // Browse the movie's folder for a subtitle file, inside the app (21:17).
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                Pill("📂 Browse the video's folder…", modifier = Modifier.fillMaxWidth()) { onDismiss(); SubBrowseUi.backTo = { SubChoiceUi.open = true }; SubBrowseUi.open = true }
            }
        }}
    }
}

/** The in-app subtitle browser is open. */
object SubBrowseUi {
    var open by mutableStateOf(false)
    /** Where its ← goes (the window it was opened from); null: opened on its own, no ←. */
    var backTo: (() -> Unit)? = null
}

/** The Subtitles window was left for Subtitle format: it opens again when the player comes back (request 331). */
object VidReturn {
    var subs = false
}

/**
 * Subtitle file from the video's folder, browsed inside the app (2026-11-21 21:17: no Android file picker). Starts in
 * the movie's folder; folders go in, ‹ goes up (to the top of that network location / phone storage); .zip archives
 * open to their subtitles; files matching the video (its name or episode code) come first, in the accent colour.
 * A tap loads that file, puts it on, saves it as this video's subtitles and goes back to the video.
 */
@Composable
fun SubtitleBrowseDialog(onPicked: () -> Unit = {}, onBack: (() -> Unit)? = null, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val player = App.instance.player
    // 2026-12-18 11:43 ("From folder without NAS connection simply returns to the player"): with no video loaded the
    // window closed itself at once — now it says why, with ← back and ✕.
    val item = player.state.collectAsState().value.item ?: run { NoVideoDialog("Subtitles from a folder", onBack, onDone); return }
    var startS by remember(item.uri) { mutableStateOf(app.prj007.sources.media.SubtitleFiles.browseStart(item, player.phonePathOf(item))) }
    val start = startS
    val scope = rememberCoroutineScope()
    var where by remember(item.uri) { mutableStateOf(start?.second ?: "") }
    /** The video's network folder can't be read (NAS off): the phone's own folders instead. */
    fun toPhone() {
        val top = android.os.Environment.getExternalStorageDirectory().path
        startS = Triple(null, top, top); where = top
    }
    var zipFiles by remember { mutableStateOf<Pair<String, List<java.io.File>>?>(null) }
    var zipEntry by remember { mutableStateOf<app.prj007.sources.media.SubtitleFiles.BEntry?>(null) }
    var list by remember { mutableStateOf<List<app.prj007.sources.media.SubtitleFiles.BEntry>?>(null) }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(where, start) {
        if (start == null) return@LaunchedEffect
        list = null; err = ""
        app.prj007.sources.media.SubtitleFiles.browse(start.first, where).onSuccess { l ->
            // Files belonging to the video first (after the folders).
            list = l.sortedWith(compareBy({ it.kind != 'd' }, { !(it.kind != 'd' && app.prj007.sources.media.SubtitleFiles.belongs(item, it.name)) }))
        }.onFailure { e -> list = emptyList(); err = "Could not open this folder: ${e.message ?: e.javaClass.simpleName}" }
    }
    fun use(f: java.io.File?) {
        busy = false
        if (f == null) { err = "Could not read that file"; return }
        player.addSubtitleFile(android.net.Uri.fromFile(f), keep = true)
        // Remembered for the next episodes of this app run (369): their subtitles are taken from here by themselves.
        start?.let { s0 -> app.prj007.sources.media.SubtitleFiles.sessionPick = app.prj007.sources.media.SubtitleFiles.Pick(s0.first, where, if (zipFiles != null) zipEntry else null, f.name) }
        ShortNote.show("Subtitles on: " + f.name)
        onPicked(); onDone()
    }
    val canUp = start != null && zipFiles == null && where.trimEnd('/') != start.third.trimEnd('/') && where.trimEnd('/').length > start.third.trimEnd('/').length
    AlertDialog(scrollText = false, onDismissRequest = onDone, containerColor = C.panel,
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) SymButton(onBack) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
            Text("Subtitles from a folder", color = C.text, modifier = Modifier.weight(1f).anchor("Subtitles from a folder"))
            SymButton(onDone) { Text("✕", color = C.text, fontSize = 20.sp) }
        } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (start == null) {
                    Text("This video's folder can't be read from the app (no file path).", color = C.muted, fontSize = 13.sp)
                    Pill("📱 The phone's folders", modifier = Modifier.fillMaxWidth()) { toPhone() }
                    return@Column
                }
                // The video's folder is on a server that doesn't answer (NAS off, away without the VPN): the phone instead.
                if (err.isNotEmpty() && start.first != null) Pill("📱 The phone's folders", modifier = Modifier.fillMaxWidth()) { toPhone() }
                val shown = zipFiles?.first ?: android.net.Uri.decode(where.substringAfter("://").substringAfter('/', where)).trimEnd('/').ifEmpty { "/" }
                Text(shown, color = C.muted, fontSize = 12.sp, maxLines = 2)
                // Up one level from the movie's folder (and further), clearly shown (21:20); out of an archive: back to its folder.
                if (zipFiles != null || canUp) {
                    val parentName = if (zipFiles != null) android.net.Uri.decode(where.trimEnd('/').substringAfterLast('/'))
                        else android.net.Uri.decode(where.trimEnd('/').substringBeforeLast('/').trimEnd('/').substringAfterLast('/')).ifEmpty { "/" }
                    Row(Modifier.fillMaxWidth().btnLook(BtnState.NORMAL, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).clickable {
                        if (zipFiles != null) zipFiles = null else where = where.trimEnd('/').substringBeforeLast('/') + if (start.first != null) "/" else ""
                    }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("⬆", color = accent(), fontSize = 32.sp, modifier = Modifier.padding(end = 10.dp))
                        Text(if (zipFiles != null) "Back to $parentName" else "Up one level · $parentName", color = accent(), fontSize = 14.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(Modifier.heightIn(max = 380.dp).vScroll()) {
                    val zf = zipFiles
                    when {
                        busy -> CircularProgressIndicator(color = accent(), strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        zf != null -> if (zf.second.isEmpty()) Text("No subtitle files in this archive.", color = C.muted, fontSize = 13.sp)
                            else zf.second.sortedBy { !app.prj007.sources.media.SubtitleFiles.belongs(item, it.name) }.forEach { f ->
                                val mine = app.prj007.sources.media.SubtitleFiles.belongs(item, f.name)
                                Text("≣  " + f.name, color = if (mine) accent() else C.text, fontSize = 15.sp, maxLines = 2, fontWeight = if (mine) FontWeight.SemiBold else FontWeight.Normal,
                                    modifier = Modifier.fillMaxWidth().clickable { use(f) }.padding(vertical = 10.dp))
                            }
                        list == null -> CircularProgressIndicator(color = accent(), strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        err.isNotEmpty() && list!!.isEmpty() -> Text(err, color = C.bad, fontSize = 13.sp)
                        list!!.isEmpty() -> Text("No folders or subtitle files here.", color = C.muted, fontSize = 13.sp)
                        else -> list!!.forEach { e ->
                            val mine = e.kind != 'd' && app.prj007.sources.media.SubtitleFiles.belongs(item, e.name)
                            val icon = when (e.kind) { 'd' -> "▤"; 'z' -> "🗜"; else -> "≣" }
                            Text("$icon  " + e.name, color = if (mine) accent() else C.text, fontSize = 15.sp, maxLines = 2,
                                fontWeight = if (mine) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    when (e.kind) {
                                        'd' -> where = e.uri.trimEnd('/') + if (start.first != null) "/" else ""
                                        'z' -> { busy = true; zipEntry = e; scope.launch { val fs = app.prj007.sources.media.SubtitleFiles.unzip(ctx, item, start.first, e); busy = false; zipFiles = e.name to fs } }
                                        else -> { busy = true; scope.launch { use(app.prj007.sources.media.SubtitleFiles.fetch(ctx, item, start.first, e)) } }
                                    }
                                }.padding(vertical = 10.dp))
                        }
                    }
                }
                if (err.isNotEmpty() && list?.isNotEmpty() == true) Text(err, color = C.bad, fontSize = 12.sp)
            }
        },
        confirmButton = { STextButton(onDone) { Text("Close", color = accent()) } })
}


/** Opens Settings → Subtitles at its "Subtitle format" section (the video player's buttons; own page since 368). */
fun openSubtitleFormat(nav: Navigator) {
    SettingsAnchor.go("subs", null, "Subtitle format")
    nav.go(Screen.SettingsGroup("subs"))
}


/** One button under the upright video: its label, highlighted or not, what it does. */
private class UBtn(val label: String, val lit: Boolean = false, val onClick: () -> Unit)

/** The shared size of the buttons under the video: width, height and text size. */
private class UCell(val w: androidx.compose.ui.unit.Dp, val h: androidx.compose.ui.unit.Dp, val font: androidx.compose.ui.unit.TextUnit)

/**
 * One size for every button under the video: wide enough for the longest label (+ padding); when that is wider than
 * the room across, every button shrinks to the room and their text with it.
 */
@Composable
private fun underCell(labels: List<String>): UCell {
    val tm = androidx.compose.ui.text.rememberTextMeasurer()
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val conf = LocalConfiguration.current
    val k = btnScale() * App.instance.store.state.collectAsState().value.settings.videoBtnPct / 100f   // + On screen buttons size
    val room = (conf.screenWidthDp - 32).toFloat()          // the page's width less its side padding
    val font = (14f * k).coerceIn(9f, 22f)
    val widest = labels.maxOfOrNull { l ->
        with(dens) { tm.measure(l, androidx.compose.ui.text.TextStyle(fontSize = font.sp, fontWeight = FontWeight.SemiBold)).size.width.toDp().value }
    } ?: 60f
    // Up to 3 buttons on one line (16:46): the width never passes a third of the room.
    val w = widest + 28f
    val most = (room - 16f) / 3f
    // Height: the text's line plus the small padding above and under (2026-11-29 16:19), the same for every button.
    fun h(fs: Float) = (fs * 1.25f * dens.fontScale + 2 * BTN_PAD_V.value).dp
    return if (w <= most) UCell(w.dp, h(font), font.sp)
    else if (most >= 60f) { val f = most / w; val fs = (font * f).coerceAtLeast(9f); UCell(most.dp, h(fs), fs.sp) }
    else { val f = room / w; val fs = (font * f).coerceAtLeast(9f); UCell(room.dp, h(fs), fs.sp) }
}

/** One line of same-size buttons, centred across the page. */
@Composable
private fun UnderButtons(btns: List<UBtn>, cell: UCell) {
    val a = accent()
    // One fixed line of buttons, centred (each line is an item to reorder in Look).
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        btns.forEach { b ->
            Box(Modifier.width(cell.w).height(cell.h).clip(RoundedCornerShape(cell.h / 2))
                .background(if (b.lit) a.copy(alpha = 0.18f) else Color.Transparent)
                .border(1.dp, if (b.lit) a else C.line, RoundedCornerShape(cell.h / 2))
                .combinedClickable(onClick = b.onClick, onLongClick = { showFullText(b.label) }), contentAlignment = Alignment.Center) {
                Text(b.label, color = if (b.lit) a else C.text, fontSize = cell.font, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}


/** The sideways top bar's state: shown until [until]. */
private object TopBarUi {
    var until by androidx.compose.runtime.mutableLongStateOf(0L)
    fun show() { until = System.currentTimeMillis() + 3000 }
}

/**
 * Sideways top bar (2026-11-21 17:06): back, home, the title, lock, video settings, Shazam, background work, screen-on
 * and exit, on a dark band that slides down over the picture when the top edge is touched or swiped down (or the
 * controls are shown) and hides itself 3 s after the last touch — then only a thin handle shows at the top edge.
 */
@Composable
private fun BoxScope.VideoTopBar(p: PlayerState, nav: Navigator, locked: Boolean, onLock: () -> Unit, openOutput: () -> Unit = {}) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val until = TopBarUi.until
    LaunchedEffect(until) { now = System.currentTimeMillis(); if (until > now) { delay(until - now); now = System.currentTimeMillis() } }
    val shown = until > now && !locked
    // The top edge: a touch or a swipe down there brings the bar.
    if (!shown && !locked) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(28.dp)
        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false); TopBarUi.show() } }) {
        Box(Modifier.align(Alignment.TopCenter).padding(top = 4.dp).width(44.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x88FFFFFF)))
    }
    androidx.compose.animation.AnimatedVisibility(shown, Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        enter = androidx.compose.animation.slideInVertically { -it }, exit = androidx.compose.animation.slideOutVertically { -it }) {
        Box(Modifier.fillMaxWidth().background(Color(0xC0000000))
            // Any touch on the bar keeps it a little longer.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial); TopBarUi.show() } }
            .padding(horizontal = 8.dp, vertical = 2.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            FitRow(Modifier.fillMaxWidth(), minGap = 6.dp) {
                SymButton({ nav.back() }) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                HomeButton(nav, Color.White)
                // The video's file name, gliding on while the bar is shown (19:22, request 318).
                MarqueeText(videoFileName(p), Color.White, Modifier.widthIn(max = 300.dp).combinedClickable(onClick = {}, onLongClick = { VideoDetailsUi.open = true }), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, list = "player")
                SymButton(onLock) { SymIcon(Icons.Filled.Lock, "Lock controls", tint = Color.White) }
                // The output (it was the first button of the left column, request 318), the spatializer's button before it (349).
                SpatialButton(nav, Color.White)
                OutputPill(openOutput)
                SymButton({ nav.go(Screen.SettingsGroup("video")) }) { SymIcon(Icons.Filled.Settings, "Video settings", tint = Color.White) }
                ShazamButton(Color.White)
                BackgroundWorkButton()
                ScreenOnSign(Color.White)
                ExitButton(Color.White)
            }
            MobileDataLine(compact = true)
            }
        }
    }
}


/** The video player's "🔎 Find" search (2026-11-22 08:13). */
object VideoFindUi {
    var open by androidx.compose.runtime.mutableStateOf(false)
}


/** The time over the video — digital only — in the corner, colour, size and opacity set, with a grey shadow (13:25). */
@Composable
private fun VideoClock(set: app.prj007.data.Settings, modifier: Modifier) {
    val sizePct = set.videoClockPct; val alphaPct = set.videoClockAlpha
    val h24 = app.prj007.alarm.Alarms.state.collectAsState().value.aspect.h24
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) { UiAlive.await(); value = System.currentTimeMillis(); kotlinx.coroutines.delay(1000L - value % 1000L + 5) }
    }
    val text = remember(now / 60_000, h24) { app.prj007.util.Fmt.at(if (h24) "HH:mm" else "h:mm a", now) }
    val bottom = set.videoClockCorner.startsWith("b")
    Text(text, color = Color(set.videoClockColor).copy(alpha = alphaPct / 100f), fontSize = (18f * sizePct / 100f).sp, fontWeight = FontWeight.SemiBold,
        style = androidx.compose.ui.text.TextStyle(shadow = if (!set.videoClockShadow) null else
            // Grey, its intensity and width set (13:27): the width is how far the shadow falls and spreads.
            with(androidx.compose.ui.platform.LocalDensity.current) {
                val w = set.videoClockShadowW.dp.toPx()
                androidx.compose.ui.graphics.Shadow(Color(0xFF808080).copy(alpha = (set.videoClockShadowPct / 100f) * alphaPct / 100f),
                    androidx.compose.ui.geometry.Offset(w * 0.6f, w * 0.6f), w * 1.4f)
            }),
        // Bottom corners: above the position bar.
        modifier = modifier.padding(horizontal = 12.dp, vertical = if (bottom) 36.dp else 8.dp))
}

/**
 * Holds the video view turned by the Rotate button (2026-11-29 19:07): turned 90° / 270°, the view is laid out with
 * width and height swapped (the player fits the picture to it as recorded), then turned about its centre to fill this frame.
 */
class RotatingFrame(ctx: android.content.Context) : android.widget.FrameLayout(ctx) {
    var rot = 0
        set(v) { if (field != v) { field = v; requestLayout(); invalidate() } }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec); val h = MeasureSpec.getSize(heightMeasureSpec)
        val swap = rot % 180 != 0
        getChildAt(0)?.measure(MeasureSpec.makeMeasureSpec(if (swap) h else w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(if (swap) w else h, MeasureSpec.EXACTLY))
        setMeasuredDimension(w, h)
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val c = getChildAt(0) ?: return
        val cw = c.measuredWidth; val ch = c.measuredHeight
        val left = (r - l - cw) / 2; val top = (b - t - ch) / 2
        c.layout(left, top, left + cw, top + ch)
        c.pivotX = cw / 2f; c.pivotY = ch / 2f
        c.rotation = rot.toFloat()
    }
}

// ======================================================================= video player, option A (request 318)
// 2026-12-15 19:20 / 19:25: the player's buttons as tiles with their values, like the song player's (Random, Repeat,
// RGain), each opening one sheet with everything of its subject; sideways the same tiles, three on each side.

/** Short name of a subtitle / audio track: the language code of a file ("Movie.es.srt" → ES), else its first word. */
private fun shortTrack(name: String): String {
    Regex("""[._-]([A-Za-z]{2,3})(?:[._-](?:forced|sdh|hi|cc))?\.(?:srt|ass|ssa|vtt|sub)$""", RegexOption.IGNORE_CASE).find(name)?.let { return it.groupValues[1].uppercase() }
    val w = name.trim().split(' ', '·', '(', '[', ',').firstOrNull { it.isNotBlank() } ?: name
    return if (w.length <= 3) w.uppercase() else w.take(10)
}

private fun msText(ms: Long) = (if (ms >= 0) "+" else "−") + "%.2f".format(java.util.Locale.US, kotlin.math.abs(ms) / 1000f) + " s"

internal fun subsValue(p: PlayerState): String {
    val t = p.spuTracks.firstOrNull { it.id == p.spuTrack && it.id >= 0 } ?: return "Off"
    return shortTrack(t.name) + if (p.spuDelayMs != 0L) " " + msText(p.spuDelayMs).removeSuffix(" s") else ""
}
internal fun soundValue(p: PlayerState): String = if (p.audioDelayMs != 0L) "%+d ms".format(p.audioDelayMs) else
    (p.audioTracks.firstOrNull { it.id == p.audioTrack && it.id >= 0 }?.name?.let { shortTrack(it) } ?: "in sync")
private fun pictureValue(scaleName: String): String = scaleName + App.instance.player.videoRot.let { if (it == 0) "" else " · $it°" }
private fun rateText(r: Float) = "%.2f".format(java.util.Locale.US, r).trimEnd('0').trimEnd('.') + "×"
private fun nextRate(r: Float): Float {
    val rates = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
    val i = rates.indexOfFirst { kotlin.math.abs(it - r) < 0.01f }
    return rates[(i + 1) % rates.size]
}
/** The playing video's file name (decoded), as on its folder. */
internal fun videoFileName(p: PlayerState): String = p.item?.uri?.let { Uri.decode(it).substringBefore('?').trimEnd('/').substringAfterLast('/') }?.ifEmpty { null } ?: (p.item?.title ?: "")

/**
 * Upright under the picture: Subtitles · Auto sync · Sound · Picture (row "tiles"; Auto sync 2026-12-18 15:57, request 356
 * — as the full-screen tile, 353). The four share the width; their text shrinks together when it wouldn't fit.
 */
@Composable
private fun VideoTilesRow(p: PlayerState, scaleName: String, goPanel: (Panel) -> Unit) {
    val player = App.instance.player
    val autoRunning by player.autoManual.collectAsState()
    val autoStatus by player.autoSyncStatus.collectAsState()
    val autoVal = remember(autoStatus, autoRunning) { player.autoSyncShort() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val k = btnScale().coerceIn(0.8f, 1.4f)
        // The widest name ("Subtitles", "Auto sync": ~9 letters at ~0.6 em) must fit a quarter of the row, padding counted.
        val tileW = (maxWidth.value - 18f) / 4f - 12f
        val fit = (tileW / (9f * 0.6f * TILE_SP * k)).coerceIn(0.6f, 1f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VTile("Subtitles", subsValue(p), p.spuTrack >= 0, Modifier.weight(1f), "v-subs", fit) { LinePickUi.mark(); goPanel(Panel.SUBS) }
            VTile("Auto sync", autoVal, autoRunning, Modifier.weight(1f), "v-autosync", fit) {
                if (!player.autoSyncNow()) ShortNote.hint("No subtitle on — pick one in Subtitles first")
                else ShortNote.sync("Auto sync: checking" + if (!p.isPlaying) " as soon as the video plays" else "")
            }
            VTile("Sound", soundValue(p), p.audioDelayMs != 0L, Modifier.weight(1f), "v-sound", fit) { goPanel(Panel.SOUND) }
            VTile("Picture", pictureValue(scaleName), scaleName != "Fit" || App.instance.player.videoRot != 0, Modifier.weight(1f), "v-pict", fit) { goPanel(Panel.PICT) }
        }
    }
}

/**
 * A video player tile upright (19:48): its name over its value, both centred and kept inside, the players' button look
 * (accent when lit); the row's tiles all the same height.
 */
@Composable
private fun VTile(name: String, value: String, lit: Boolean, modifier: Modifier, guard: String, fit: Float = 1f, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val k0 = btnScale().coerceIn(0.8f, 1.4f)
    val k = k0 * fit                   // text shrunk with its row when four share it (356); the tile's height kept
    val hk = k0
    Column(modifier.heightIn(min = (46 * hk).dp).btnLook(if (lit) BtnState.ACTIVE else BtnState.NORMAL, shape).clip(shape).guardClick(guard) { onClick() }
        .padding(horizontal = if (fit < 1f) 3.dp else 6.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        val fg = if (lit) onAccent(accent()) else C.text
        val tight = androidx.compose.ui.text.TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))
        Text(name, color = fg, fontSize = (TILE_SP * k).sp, lineHeight = (TILE_SP * 1.15f * k).sp, style = tight, fontWeight = if (lit) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (value.isNotEmpty()) Text(value, color = fg.copy(alpha = 0.8f), fontSize = (12 * k).sp, lineHeight = (14 * k).sp, style = tight, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** Upright: Speed · Browse · Find (row "tools"). */
@Composable
private fun VideoToolsRow(p: PlayerState, nav: Navigator) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        VTile("Speed", rateText(p.rate), kotlin.math.abs(p.rate - 1f) > 0.01f, Modifier.weight(1f), "v-speed") { App.instance.player.setRate(nextRate(p.rate)) }
        VTile("Browse", p.origin.title.takeIf { it.isNotBlank() } ?: "folder", false, Modifier.weight(1f), "v-browse") { openOrigin(nav, keepStack = true, video = true) }
        VTile("Find", "a video", false, Modifier.weight(1f), "v-find") { VideoFindUi.open = true }
    }
}

/**
 * Sleep for videos, as on the song / radio players (request 318): after this video, after 30 minutes, after a number of
 * minutes, Off. [body] draws the button (its label, whether it's set, and what opens the menu).
 */
@Composable
private fun VideoSleep(body: @Composable (label: String, on: Boolean, showMenu: () -> Unit) -> Unit) {
    val player = App.instance.player
    val p by player.state.collectAsState()
    var menu by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    val on = p.sleepUntil > 0 || p.sleepSongs > 0
    val left = if (p.sleepUntil > 0) "${((p.sleepUntil - System.currentTimeMillis()) / 60000).coerceAtLeast(0)} min" else if (p.sleepSongs > 0) "this video" else ""
    Box {
        body(if (left.isEmpty()) "off" else left, on) { menu = true }
        SDropdownMenu(menu, { menu = false }) {
            SMenuItem({ Text("After this video") }, { player.setSleepSongs(1); menu = false })
            SMenuItem({ Text("30 minutes") }, { player.setSleep(30); menu = false })
            SMenuItem({ Text("Custom minutes…") }, { menu = false; ask = true })
            if (on) SMenuItem({ Text("Off") }, { player.setSleep(0); menu = false })
        }
    }
    if (ask) {
        var num by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { ask = false }, containerColor = C.panel,
            title = { Text("Sleep after how many minutes?", color = C.text) },
            text = { DigitField(num, "Minutes (1–999)", 3, Modifier.fillMaxWidth(), openAtStart = true) { num = it } },
            confirmButton = { STextButton({ (num.toIntOrNull() ?: 0).takeIf { it > 0 }?.let { player.setSleep(it) }; ask = false }, enabled = (num.toIntOrNull() ?: 0) > 0) { Text("Set", color = accent()) } },
            dismissButton = { STextButton({ ask = false }) { Text("Cancel") } })
    }
}

/** Upright, under play: the Sleep button as on the song player (fixed width, solid accent when set). */
@Composable
private fun VideoSleepButton() {
    VideoSleep { label, on, showMenu ->
        Box(Modifier.width(92.dp).noTaller().btnLook(if (on) BtnState.MAIN else BtnState.NORMAL, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp))
            .guardClick("v-sleep") { showMenu() }.padding(horizontal = 6.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
            Text(if (!on) "Sleep" else "Sleep · $label", color = if (on) Color(0xFF101010) else C.text, fontSize = 11.sp,
                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Sideways: one tile of a side column — name over its value, the buttons' look (accent when lit), all one size. */
@Composable
private fun SideTile(name: String, value: String, lit: Boolean, h: androidx.compose.ui.unit.Dp, w: androidx.compose.ui.unit.Dp, k: Float, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    // 20:07 (screenshot: the value touched the tile's bottom edge with a big phone font): the text is sized from the tile's
    // own height whatever the phone's font size, without the font's extra top / bottom padding, and the tile grows rather
    // than cut it.
    val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(0.5f)
    // 2026-12-18 15:54: tiles 30 % lower — the text keeps its size (a larger share of the tile), the padding shrinks.
    val nameSp = (h.value * 0.38f / fs).coerceIn(9f, 16f)
    val valSp = (h.value * 0.32f / fs).coerceIn(8f, 14f)
    val tight = androidx.compose.ui.text.TextStyle(platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false))
    Column(Modifier.width(w).heightIn(min = h).btnLook(if (lit) BtnState.ACTIVE else BtnState.NORMAL, shape).clip(shape).guardClick("v-side-$name") { onClick() }
        .padding(horizontal = 4.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        val fg = if (lit) onAccent(accent()) else C.text
        Text(name, color = fg, fontSize = nameSp.sp, lineHeight = (nameSp * 1.15f).sp, style = tight, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (value.isNotEmpty()) Text(value, color = fg.copy(alpha = 0.8f), fontSize = valSp.sp, lineHeight = (valSp * 1.15f).sp, style = tight, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Sideways (request 318): Subtitles, Auto sync (353), Sound, Picture on the left; Speed, Browse (with Find), Sleep on the
 * right. 2026-12-18 15:54: 30 % lower than before (their width kept, so the middle play row keeps its room).
 */
@Composable
private fun BoxScope.VideoSideTiles(p: PlayerState, nav: Navigator, scaleName: String, goPanel: (Panel) -> Unit, onTouch: () -> Unit) {
    val pct = App.instance.store.state.collectAsState().value.settings.videoBtnPct / 100f
    val player = App.instance.player
    val autoRunning by player.autoManual.collectAsState()
    val autoStatus by player.autoSyncStatus.collectAsState()
    BoxWithConstraints(Modifier.matchParentSize().padding(top = 40.dp, bottom = 62.dp, start = 4.dp, end = 4.dp)) {
        val gap = 8f
        val h = minOf(48f * pct * 0.7f, (maxHeight.value - gap * 3) / 4).dp
        val k = h.value / (48f * 0.7f)
        val kW = minOf(pct, (maxHeight.value - gap * 2) / 3 / 48f)
        val w = (100f * maxOf(kW, 0.65f)).dp
        Column(Modifier.align(Alignment.CenterStart), verticalArrangement = Arrangement.spacedBy(gap.dp)) {
            SideTile("Subtitles", subsValue(p), p.spuTrack >= 0, h, w, k) { onTouch(); LinePickUi.mark(); goPanel(Panel.SUBS) }
            // Request 353: an automatic sync check by hand — at once (as soon as the video plays), also with the timed
            // checks Off; lit while it runs, then its result.
            val autoVal = remember(autoStatus, autoRunning) { player.autoSyncShort() }
            SideTile("Auto sync", autoVal, autoRunning, h, w, k) {
                onTouch()
                if (!player.autoSyncNow()) ShortNote.hint("No subtitle on — pick one in Subtitles first")
                else ShortNote.sync("Auto sync: checking" + if (!p.isPlaying) " as soon as the video plays" else "")
            }
            SideTile("Sound", soundValue(p), p.audioDelayMs != 0L, h, w, k) { onTouch(); goPanel(Panel.SOUND) }
            SideTile("Picture", pictureValue(scaleName), scaleName != "Fit" || App.instance.player.videoRot != 0, h, w, k) { onTouch(); goPanel(Panel.PICT) }
        }
        Column(Modifier.align(Alignment.CenterEnd), verticalArrangement = Arrangement.spacedBy(gap.dp)) {
            SideTile("Speed", rateText(p.rate), kotlin.math.abs(p.rate - 1f) > 0.01f, h, w, k) { onTouch(); App.instance.player.setRate(nextRate(p.rate)) }
            var browseMenu by remember { mutableStateOf(false) }
            Box {
                SideTile("Browse", p.origin.title.takeIf { it.isNotBlank() } ?: "files", false, h, w, k) { onTouch(); browseMenu = true }
                SDropdownMenu(browseMenu, { browseMenu = false }) {
                    SMenuItem({ Text("Browse the video's folder") }, { browseMenu = false; openOrigin(nav, keepStack = true, video = true) })
                    SMenuItem({ Text("Find a video") }, { browseMenu = false; VideoFindUi.open = true })
                }
            }
            VideoSleep { label, on, openMenu -> SideTile("Sleep", label, on, h, w, k) { onTouch(); openMenu() } }
        }
    }
}

/** The video's file name, small, on a band (subtitle chooser and sheet, request 318): all of it, on up to 3 lines. */
@Composable
private fun VideoFileBand(p: PlayerState) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(C.card2).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("🎬", fontSize = 12.sp, modifier = Modifier.padding(end = 6.dp))
        Text(if (p.item == null) noVideoText(p) else videoFileName(p), color = if (p.item == null) C.bad else C.muted, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 3,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

/**
 * Why no video is loaded (2026-12-18): the queue's video waits for its NAS (kept while it can't be reached), or the queue is
 * empty.
 */
internal fun noVideoText(p: PlayerState): String {
    val q = p.queue.getOrNull(p.index)
    return if (q != null) "No video loaded — \"" + (q.title.ifBlank { Uri.decode(q.uri.substringAfterLast('/')) }) +
        "\" waits for its NAS, which can't be reached now. Browse or Find opens a phone video."
    else "No video loaded — Browse or Find opens a video."
}

/**
 * Both players (2026-12-18 11:55): a short note each time the player shows with nothing loaded — "No song / video
 * loaded" (the queue's item waits for its NAS: said so) or "No song / video / playlist loaded" (no queue at all).
 */
@Composable
internal fun NothingLoadedNote(p: PlayerState, video: Boolean) {
    val none = p.item == null
    LaunchedEffect(none) {
        if (!none) return@LaunchedEffect
        val what = if (video) "video" else "song"
        val q = p.queue.getOrNull(p.index)
        ShortNote.hint(if (q != null && !q.isRadio) "No $what loaded — its NAS can't be reached now" else "No $what / playlist loaded")
    }
}

/** A window opened with no video loaded: says why, ← back (when it came from another window) and ✕ / Close. */
@Composable
private fun NoVideoDialog(title: String, onBack: (() -> Unit)?, onDone: () -> Unit) {
    val p by App.instance.player.state.collectAsState()
    AlertDialog(onDismissRequest = onDone, containerColor = C.panel,
        title = { Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) SymButton(onBack) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
            Text(title, color = C.text, modifier = Modifier.weight(1f))
            SymButton(onDone) { Text("✕", color = C.text, fontSize = 20.sp) }
        } },
        text = { Text(noVideoText(p), color = C.text, fontSize = 14.sp) },
        confirmButton = { STextButton(onDone) { Text("Close", color = accent()) } })
}

/** Subtitles sheet (request 318): the file's name, the subtitles to choose, the sync, and every subtitle action. */
@Composable
private fun SubsSheet(p: PlayerState, nav: Navigator, onPanel: (Panel) -> Unit) {
    val player = App.instance.player
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        VideoFileBand(p)
        (listOf(Track(-1, "Off")) + p.spuTracks.filter { it.id >= 0 }).forEach { t ->
            TrackRow(t.name, if (t.id < 0) p.spuTrack < 0 else t.id == p.spuTrack) { player.selectSpu(t.id) }
        }
        // Sync: small steps here (saved for this file at once); everything else in the sync panel.
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(C.card2).padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Pill("−0.1") { player.setSpuDelay(p.spuDelayMs - 100); player.saveSpuDelay("file") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Sync", color = C.muted, fontSize = 11.sp)
                Text(msText(p.spuDelayMs), color = accent(), fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Pill("+0.1") { player.setSpuDelay(p.spuDelayMs + 100); player.saveSpuDelay("file") }
        }
        // Automatic sync (request 338): what its last check did, or that it's off.
        val autoMin = App.instance.store.state.collectAsState().value.settings.autoSubSyncMin
        val autoNote by player.autoSyncStatus.collectAsState()
        Text("Auto sync: " + (if (autoMin == 0) "off (Settings → Video)" else autoNote.ifEmpty { "reading the sound ahead — first check in a few seconds" }),
            color = C.muted, fontSize = 12.sp, maxLines = 2, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp))
        // 22:14 (request 336): two rows of tiles, all the same size, like the players' (were chips of every width).
        // 2026-12-18: with no video loaded these stay here and say why (they closed the window or opened an empty one).
        val none = p.item == null
        fun needVideo(go: () -> Unit) { if (none) ShortNote.hint(noVideoText(p)) else go() }
        TileRow(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Tile("Heard the line", Modifier.weight(1f), selected = !none, guard = "v-heard") { needVideo { onPanel(Panel.NONE); LinePickUi.start { onPanel(Panel.SUBS) } } }
            Tile("Download", Modifier.weight(1f)) { needVideo { onPanel(Panel.DOWNLOAD) } }
            Tile("From folder", Modifier.weight(1f)) { needVideo { onPanel(Panel.NONE); SubBrowseUi.backTo = { onPanel(Panel.SUBS) }; SubBrowseUi.open = true } }
        }
        TileRow(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Tile("Style", Modifier.weight(1f)) { onPanel(Panel.NONE); VidReturn.subs = true; openSubtitleFormat(nav) }
            Tile("More sync…", Modifier.weight(1f)) { needVideo { onPanel(Panel.SYNC_SUB) } }
        }
        Box(Modifier.height(10.dp))
    }
}

/**
 * Sound sheet (request 318, 19:23): the audio tracks and the sound against the picture on two sliders — coarse ±2 s in
 * 50 ms steps and fine ±200 ms in 5 ms steps — heard at once while the video plays, so the lips can be matched.
 */
@Composable
private fun SoundSheet(p: PlayerState) {
    val player = App.instance.player
    var coarse by remember(p.item?.uri, player.currentOutputName) { mutableStateOf(0) }
    var fine by remember(p.item?.uri, player.currentOutputName) { mutableStateOf(0) }
    LaunchedEffect(p.item?.uri, player.currentOutputName) {
        val v = p.audioDelayMs.toInt()
        coarse = (Math.round(v / 50f) * 50).coerceIn(-2000, 2000); fine = (v - coarse).coerceIn(-200, 200)
    }
    fun put(save: Boolean) = player.setAudioSync((coarse + fine).toLong(), save)
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().scrollbar(scroll).verticalScroll(scroll).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (p.audioTracks.count { it.id >= 0 } > 1) {
            SectionTitle("Audio track")
            p.audioTracks.filter { it.id >= 0 }.forEach { t -> TrackRow(t.name, t.id == p.audioTrack) { player.selectAudio(t.id) } }
        }
        SectionTitle("Sound against the picture")
        Text((if (coarse + fine >= 0) "+" else "−") + "${kotlin.math.abs(coarse + fine)} ms", color = accent(), fontSize = 26.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth()) {
            Text("sound earlier", color = C.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("±2 s · 50 ms", color = C.muted, fontSize = 11.sp)
            Text("later", color = C.muted, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        }
        ThinSlider(coarse.toFloat(), { v -> coarse = (Math.round(v / 50f) * 50).coerceIn(-2000, 2000); put(false) }, Modifier.fillMaxWidth(),
            valueRange = -2000f..2000f, onValueChangeFinished = { put(true) })
        Row(Modifier.fillMaxWidth()) {
            Text("−200", color = C.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("fine · 5 ms", color = C.muted, fontSize = 11.sp)
            Text("+200", color = C.muted, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        }
        ThinSlider(fine.toFloat(), { v -> fine = (Math.round(v / 5f) * 5).coerceIn(-200, 200); put(false) }, Modifier.fillMaxWidth(),
            valueRange = -200f..200f, onValueChangeFinished = { put(true) })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pill("Reset") { coarse = 0; fine = 0; put(true) }
            Text("Kept for " + (player.audioSyncFrom.ifEmpty { "this video" }), color = C.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        }
        Text("Watch the lips while you slide: the sound moves at once. On a Bluetooth device the value is kept for every video on it.",
            color = C.muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
    }
}

/** Picture sheet (request 318): format, Rotate, the clock on the picture (19:26), then hue, saturation and bright areas. */
@Composable
private fun PictSheet(scaleIdx: Int, scaleTo: (Int) -> Unit, onBack: () -> Unit) {
    val st by App.instance.store.state.collectAsState()
    // One scrolling page (19:48: sideways the sliders were squeezed under a fixed top part).
    PicturePanel(onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Format", color = C.text, fontSize = 15.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                scales.forEachIndexed { i, (_, name) -> Pill(name, selected = i == scaleIdx) { scaleTo(i) } }
                Pill(App.instance.player.videoRot.let { if (it == 0) "Rotate" else "Rotate · $it°" }, selected = App.instance.player.videoRot != 0) { App.instance.player.rotateVideo() }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Clock on the picture", color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f).explain("Clock on the video"))
                AppSwitch(st.settings.videoClock, { v -> App.instance.store.update { it.copy(settings = it.settings.copy(videoClock = v)) } })
            }
            Divider()
        }
    }
}

/** "Which line did you hear?" (request 318, 19:14 / 19:16 / 19:23): open with the moment the button was pressed. */
object LinePickUi {
    var heardAt by androidx.compose.runtime.mutableLongStateOf(-1L)
    /** Where its ← goes (the Subtitles window it was opened from, request 331). */
    var backTo: (() -> Unit)? = null
    /**
     * The video's time when the Subtitles window was opened (2026-12-16 21:46, request 334: "not working in sync at all").
     * The line was heard before tapping Subtitles, then Heard the line came seconds later — taking that later press as the
     * moment put every sync off by those seconds. The moment the window opened is the one used (when within a minute and
     * the video wasn't moved since).
     */
    // 2026-12-18 15:53 ("on heard the line sync the video is pushed back too much and sync is not ok"): taking the moment
    // the Subtitles window opened (334) was wrong whenever the window was opened first and the line heard afterwards —
    // the sync came out early by those seconds and the replay jumped far back. The press of "Heard the line" is the
    // moment again (minus the reaction time), and the video pauses while the line is picked, so nothing runs away.
    @Suppress("UNUSED_PARAMETER") fun mark() {}
    /** The video was paused for picking (played on when the window closes without a pick). */
    private var pausedForPick = false
    fun start(back: (() -> Unit)? = null) {
        backTo = back
        val player = App.instance.player
        heardAt = player.videoTimeMs()
        pausedForPick = player.state.value.isPlaying
        if (pausedForPick) player.pause()
    }
    /** The window closed: play on where it was paused, unless a line was picked (that replays by itself). */
    fun closed(picked: Boolean = false) {
        if (pausedForPick && !picked) App.instance.player.resume()
        pausedForPick = false
    }
}

/**
 * The subtitle lines around the moment heard (taken back by the reaction time), the expected one lit; a tap on the line
 * heard sets the sync so that line comes at that moment, saved for this file — no other step. Its own ▶ / ❚❚ button.
 */
@Composable
fun LinePickDialog(onBack: (() -> Unit)? = null, onClose: () -> Unit) {
    val player = App.instance.player
    val p by player.state.collectAsState()
    val st by App.instance.store.state.collectAsState()
    val react = st.settings.quickSyncReactMs
    val heard = LinePickUi.heardAt - react
    // Request 332: a subtitle inside the video is read whole from the file as the window opens (then put on as a file —
    // the list is redone with all its lines).
    val readPct by player.embedReadPct.collectAsState()
    LaunchedEffect(LinePickUi.heardAt) { if (player.canReadEmbedded()) player.readEmbeddedSubs() }
    val (all, fromFile) = remember(LinePickUi.heardAt, p.spuTrack, p.spuTracks.size) { player.subLines() }
    // The line on screen at that moment with the sync now: the last one started by then.
    val expect = all.indexOfLast { it.start <= heard - p.spuDelayMs }.coerceAtLeast(0)
    // 2026-12-16 19:53 (request 330): the whole subtitle in the list, from its first line to its last — it opens on the
    // expected line and scrolls anywhere (it was cut to 40 lines before and 15 after).
    val from = 0
    val shown = all
    var reactOpen by remember { mutableStateOf(false) }
    fun t(ms: Long) = "%d:%02d.%d".format(ms / 60000, (ms / 1000) % 60, (ms / 100) % 10)
    // 2026-12-15 19:46 ("sizes are really and completely stupid, maximise the useful surface"): its own window as big as
    // the screen allows (sideways too), one slim header row, and the list of lines taking all the rest.
    val land = LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        SeeThroughWindow()
        Column(Modifier.fillMaxWidth(if (land) 0.92f else 0.95f).fillMaxHeight(if (land) 0.94f else 0.85f).clip(RoundedCornerShape(18.dp)).background(seeBg())
            .border(1.dp, accent().copy(alpha = 0.4f), RoundedCornerShape(18.dp)).padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Shaded {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) SymButton(onBack) { SymIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = C.text) }
                Box(Modifier.size((44 * btnScale()).dp).liteShadow(CircleShape).btnLook(BtnState.MAIN, CircleShape).clip(CircleShape).guardClick("v-linepick") { player.togglePause() }, contentAlignment = Alignment.Center) {
                    Text(if (p.isPlaying) "❚❚" else "▶", color = Color(0xFF1A0E05), fontSize = (16 * btnScale()).sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    Text("Which line did you hear?", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Heard at ${t(LinePickUi.heardAt.coerceAtLeast(0))} − ${"%.1f".format(java.util.Locale.US, react / 1000f)} s reaction ›   lit: on screen then (sync ${msText(p.spuDelayMs)})",
                        color = accent(), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { reactOpen = !reactOpen }.explain("Reaction time for quick sync"))
                }
                SymButton(onClose) { Text("✕", color = C.text, fontSize = 20.sp) }
            }
            if (reactOpen) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Reaction ${"%.1f".format(java.util.Locale.US, react / 1000f)} s", color = C.text, fontSize = 13.sp, modifier = Modifier.width(110.dp))
                ThinSlider(react.toFloat(), { v -> App.instance.store.update { it.copy(settings = it.settings.copy(quickSyncReactMs = (Math.round(v / 100f) * 100).coerceIn(0, 3000))) } },
                    Modifier.weight(1f), valueRange = 0f..3000f)
            }
            if (readPct >= 0) Text("Reading all the subtitle's lines from the video… $readPct %  — the list fills in when done; a line tapped now is kept.",
                color = accent(), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp))
            if (shown.isEmpty()) Text(if (fromFile) "This subtitle has no lines." else if (readPct >= 0) "No line shown yet — wait for the reading to finish."
                else "No line of the subtitle inside the video has been shown yet. Let it play a moment, or use the sync steps.",
                color = C.muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
            else {
                val ls = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (expect - from - 3).coerceAtLeast(0))
                // 22:16 (request 337, "much more condensed … dynamic alignment as for all other items"): plain rows as in
                // the app's other lists — no box per line, a hairline between lines, the one expected lit by the players'
                // playing band; the time column as wide as the longest time of this subtitle, the text beside it.
                val tm = androidx.compose.ui.text.rememberTextMeasurer()
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val timeW = remember(all.size) {
                    val longest = t(all.maxOfOrNull { it.start } ?: 0L)
                    with(dens) { tm.measure(longest, androidx.compose.ui.text.TextStyle(fontSize = 12.sp)).size.width.toDp() } + 10.dp
                }
                androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth().scrollbar(ls), state = ls) {
                    items(shown.size) { i ->
                        val c = shown[i]
                        val lit = from + i == expect
                        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(C.line.copy(alpha = 0.5f)))
                        Row(Modifier.fillMaxWidth().playingBand(lit)
                            .clickable {
                                val d = heard - c.start
                                player.setSpuDelay(d); player.saveSpuDelay("file")
                                // The chosen line replayed with its sound, in sync (333) — now only 1 s before the moment heard
                                // (the video stood still while picking, 2026-12-18), so it doesn't jump far back.
                                LinePickUi.closed(picked = true)
                                player.seekTo((heard - 1000).coerceAtLeast(0)); player.resume()
                                ShortNote.sync("Subtitle sync ${msText(d)} · saved for this file · replaying the line" + if (!fromFile && d < 0) (if (readPct >= 0) " (earlier as soon as its lines are read)" else " (a subtitle inside the video can only come later)") else "")
                                onClose()
                            }.padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.Top) {
                            Text(t(c.start), color = if (lit) accent() else C.muted, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(timeW))
                            Text(c.text.replace('\n', ' '), color = if (lit) accent() else C.text, fontSize = 14.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }}
    }
}
