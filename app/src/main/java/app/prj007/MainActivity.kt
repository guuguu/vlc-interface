package app.prj007

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.lifecycleScope
import app.prj007.data.CrashLog
import kotlinx.coroutines.launch
import app.prj007.player.PlayItem
import app.prj007.ui.AppRoot
import app.prj007.ui.Navigator
import app.prj007.ui.Screen
import app.prj007.player.stepAppVolume

class MainActivity : ComponentActivity() {
    val nav = Navigator()

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        App.instance.output.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 2026-12-13 22:08 ("i started prj007 and i dont have sound in speaker"): after the sleep timer's Exit the process
        // stays for the clock screen saver (293) — muted, marked as exiting, its playback service switched off. Opened again
        // in that process, the app played silently. Such a process is now replaced by a fresh start, as Restart does.
        if (App.instance.exiting) {
            try { App.instance.getSharedPreferences("volkeep", MODE_PRIVATE).edit().remove("exitAt").commit() } catch (_: Exception) {}
            try {
                startActivity(android.content.Intent(this, RestartActivity::class.java).putExtra(RestartActivity.EXTRA_PID, android.os.Process.myPid())
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) { BgStartNote.killSelf() }
            finish(); return
        }
        // Opened again after Exit: the clock screen saver is available to Android again (switched off on Exit).
        try { packageManager.setComponentEnabledSetting(android.content.ComponentName(this, app.prj007.alarm.ClockDream::class.java),
            android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, android.content.pm.PackageManager.DONT_KILL_APP) } catch (_: Exception) {}
        try { App.instance.servicesOn() } catch (_: Exception) {}
        // prj007 (2026-12-06 22:42): vlc interface is closed completely when prj007 opens — asked to quit (it closes like
        // Exit), and its process ended if it was in the background. The two never play at once.
        if (packageName != "app.vlcinterface") try {
            sendBroadcast(android.content.Intent("app.vlcinterface.QUIT").setPackage("app.vlcinterface").putExtra("from", "prj007"),
                "app.vlcinterface.permission.QUIT")
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                try { getSystemService(android.app.ActivityManager::class.java).killBackgroundProcesses("app.vlcinterface") } catch (_: Exception) {}
            }, 2_000)
        } catch (_: Exception) {}
        BgStartNote.update(this, "Running")
        // The kept queue is loaded when the screen opens (not at the process start, see App.onCreate).
        try { if (App.instance.player.state.value.item == null) app.prj007.player.QueueKeeper.restore(App.instance.player) } catch (_: Exception) {}
        enableEdgeToEdge()
        App.entered("the screen (opened)")
        // 2026-12-06 19:25 ("no notification, the app just started" after installing another app): who opened the screen,
        // when it wasn't your tap on the app's icon — the asking app (Android's referrer) and what it asked for, in the
        // Player log (as an error after Exit, so it shows in the error log).
        try {
            val i = intent
            val byIcon = i?.action == android.content.Intent.ACTION_MAIN && i.hasCategory(android.content.Intent.CATEGORY_LAUNCHER)
            if (savedInstanceState == null && !byIcon) {
                val who = try { referrer?.host ?: referrer?.toString() } catch (_: Exception) { null } ?: "unknown"
                app.prj007.data.ServerLog.log("player", "start", "", "", !App.startedAfterExit,
                    "Screen opened by $who — ${i?.action ?: "no action"}" + (i?.data?.let { " · ${it.scheme}:" } ?: "") +
                    (if (App.startedAfterExit) " (after Exit)" else ""))
            }
        } catch (_: Exception) {}
        App.uiOpened()                                   // background work held back for the screen starts now (13:20)
        instance = this
        // Volume buttons always control media volume in this app (not the ringer while playback is paused / resuming).
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        // Android 13+: media + notification permissions; Android 12: the storage permission (notifications need none).
        permissions.launch(if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.BLUETOOTH_CONNECT,
        ) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.BLUETOOTH_CONNECT))
        handleIntent(intent)
        // First start (or never finished): the setup wizard opens over the Library.
        if (savedInstanceState == null && !app.prj007.App.instance.store.current.settings.wizardDone) nav.go(app.prj007.ui.Screen.Wizard())
        // First install: only the usual media folders join the Library by themselves; others wait for approval (wizard → Library).
        if (savedInstanceState == null) try {
            val pi = packageManager.getPackageInfo(packageName, 0)
            val st = app.prj007.App.instance.store
            if (pi.firstInstallTime == pi.lastUpdateTime && !st.current.settings.phoneFoldersSet && !st.current.settings.wizardDone)
                st.update { it.copy(settings = it.settings.copy(phoneFoldersSet = true)) }
        } catch (_: Exception) {}
        setContent {
          // The main colour set in Settings for everything, also what sits outside the pages (help, the alarm banner) — 2026-11-30 17:35.
          val acc = App.instance.store.state.collectAsState().value.settings.accent
          androidx.compose.runtime.CompositionLocalProvider(app.prj007.ui.LocalAccent provides androidx.compose.ui.graphics.Color(acc)) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                app.prj007.ui.ExplainHost { AppRoot(nav) { finish() } }
                // An alarm ringing (or snoozed / being checked): always a way back to its screen, whatever page is open.
                app.prj007.alarm.AlarmBanner(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.TopCenter))
                // An alarm just set: its time, next day and sound, shortly at the top of the page.
                app.prj007.ui.AlarmSetNoteHost(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.TopCenter))
                app.prj007.ui.ShortNoteHost(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
            }
          }
        }
    }

    /** Where each touch starts (2026-11-29 16:23): pop-ups and helpers open over the item pressed. */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) app.prj007.ui.LastPress.note(ev.rawX, ev.rawY)
        return super.dispatchTouchEvent(ev)
    }

    override fun onStart() { super.onStart(); app.prj007.ui.UiAlive.show("main") }

    override fun onResume() {
        super.onResume()
        app.prj007.phone.PowerProfile.shown = true; app.prj007.phone.PowerProfile.poke()
        app.prj007.player.MainStall.wake()                     // the freeze watch runs only while the app is on screen
        // 2026-12-18: the phone's networks read again when the app comes on screen (home Wi-Fi taken for "away").
        try { app.prj007.sources.net.VpnLink.refreshNow() } catch (_: Exception) {}
        app.prj007.phone.PhoneCaps.runIfDue(this)              // after install / update: the phone evaluated (20 s later)
        // Opening the app while an alarm rings: its screen comes straight up (to stop or snooze it).
        val ph = app.prj007.alarm.AlarmEngine.ui.value.phase
        if (ph == "ringing" || ph == "confirming") try {
            startActivity(android.content.Intent(this, app.prj007.alarm.AlarmActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    /**
     * Volume buttons. Normally Android handles them. While the app plays on a device it picked itself and Android
     * routes media elsewhere (speaker picked while Bluetooth is connected), Android's buttons would change the other
     * device and nothing seemed to happen: then they change the app's volume on the device that is playing.
     */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        val k = event.keyCode
        // Bluetooth quality mode: always the device's (Android's) volume, the app's own volume stays at 100 %.
        val btq = app.prj007.player.BtQuality.on()
        if ((k == android.view.KeyEvent.KEYCODE_VOLUME_UP || k == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) && (!App.instance.output.overriding || btq)) {
            // Media volume, every time: right after resuming, Android could think nothing plays and change another volume.
            if (event.action == android.view.KeyEvent.ACTION_DOWN && app.prj007.player.HalfVol.usable()) {
                // Half steps (request 316): twice as many presses from silent to full.
                val h = app.prj007.player.HalfVol
                h.go(this, h.pos(this) + if (k == android.view.KeyEvent.KEYCODE_VOLUME_UP) 1 else -1, true)
            } else if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                val am = getSystemService(android.media.AudioManager::class.java)
                am.adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC,
                    if (k == android.view.KeyEvent.KEYCODE_VOLUME_UP) android.media.AudioManager.ADJUST_RAISE else android.media.AudioManager.ADJUST_LOWER,
                    android.media.AudioManager.FLAG_SHOW_UI)
            }
            return true
        }
        if ((k == android.view.KeyEvent.KEYCODE_VOLUME_UP || k == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) && App.instance.output.overriding) {
            if (event.action == android.view.KeyEvent.ACTION_DOWN) {
                val pct = App.instance.player.stepAppVolume(k == android.view.KeyEvent.KEYCODE_VOLUME_UP)
                volToast?.cancel()
                volToast = android.widget.Toast.makeText(this, "Volume on ${App.instance.player.currentOutputName.ifEmpty { "this device" }}: $pct %", android.widget.Toast.LENGTH_SHORT).also { it.show() }
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
    private var volToast: android.widget.Toast? = null

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.getBooleanExtra(app.prj007.sources.replaygain.RgScanService.EXTRA_OPEN_RGSCAN, false) == true) {
            i.removeExtra(app.prj007.sources.replaygain.RgScanService.EXTRA_OPEN_RGSCAN)
            if (nav.top !is Screen.RgScan) nav.go(Screen.RgScan)
            return
        }
        if (i?.getBooleanExtra(CrashLog.EXTRA_OPEN_LOGS, false) == true) {
            i.removeExtra(CrashLog.EXTRA_OPEN_LOGS)
            if (nav.top != Screen.SettingsGroup("logs")) nav.go(Screen.SettingsGroup("logs"))
            return
        }
        if (i?.getBooleanExtra(EXTRA_OPEN_ORIGIN, false) == true) {
            i.removeExtra(EXTRA_OPEN_ORIGIN)
            app.prj007.ui.openOrigin(nav)
            return
        }
        // "Make it the main app" test (Settings → File associations): only confirmed, nothing played.
        i?.getStringExtra(app.prj007.ui.Associations.EXTRA_TEST)?.let { k ->
            i.removeExtra(app.prj007.ui.Associations.EXTRA_TEST); i.data = null
            val t = app.prj007.ui.Associations.TYPES.firstOrNull { it.key == k }
            app.prj007.ui.ShortNote.show("prj007 opens ${t?.label ?: "these files"} now" +
                if (app.prj007.ui.Associations.opener(this, t ?: return@let) is app.prj007.ui.Associations.Opener.Me) " (main app ✓)" else "")
            if (nav.top != Screen.SettingsGroup("assoc")) nav.go(Screen.SettingsGroup("assoc"))
            return
        }
        if (i?.action == Intent.ACTION_VIEW) {
            val data = i.data ?: return
            // SHOUTcast / Icecast links (.pls, .m3u, .xspf or a bare stream URL): play as a radio station.
            if (app.prj007.sources.net.StreamLinks.isRadioLink(data, i.type)) {
                val mime = i.type
                i.data = null
                lifecycleScope.launch(CrashLog.guard) {
                    val st = app.prj007.sources.net.StreamLinks.resolve(this@MainActivity, data, mime)
                    App.instance.player.playStation(st.name, st.url)
                    if (nav.top !is Screen.Music) nav.go(Screen.Music)
                }
                return
            }
            val name = app.prj007.sources.library.fileNameOf(this, data.toString())
            val given = PlayItem(data.toString(), name.ifEmpty { data.lastPathSegment ?: "Video" }, fileName = name)
            // What the players had before stays theirs (2026-11-29 19:06): the song queue is kept for the Songs button.
            app.prj007.ui.PlayerSwitch.keepNow()
            lifecycleScope.launch(CrashLog.guard) {
                // The same file as Android's media list knows it: browsable folder, per-file choices (19:06 / 19:07).
                val item = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.prj007.sources.library.ExternalOpen.resolve(this@MainActivity, data, given.fileName) } ?: given
                App.instance.player.play(item)
                nav.go(if (item.isMusic) Screen.Music else Screen.Player)
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val st = App.instance.player.state.value
        if (nav.top is Screen.Player && st.isPlaying && st.videoW > 0) enterPip()
    }

    fun enterPip() {
        val st = App.instance.player.state.value
        val w = st.videoW.coerceAtLeast(1); val h = st.videoH.coerceAtLeast(1)
        val ratio = Rational(w, h).let { r ->
            when {
                r.toFloat() > 2.39f -> Rational(239, 100)
                r.toFloat() < 0.42f -> Rational(42, 100)
                else -> r
            }
        }
        try { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build()) } catch (_: Exception) {}
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
    }

    override fun onStop() {
        app.prj007.phone.PowerProfile.shown = false
        app.prj007.player.MainStall.sleep()
        app.prj007.ui.UiAlive.hide("main")
        super.onStop()
        val p = App.instance.player
        p.saveProgress()
        val st = p.state.value
        // Video without background audio pauses when the app leaves the screen (except in PiP).
        if (!isInPictureInPictureMode && st.item != null && st.item.isRadio.not() && !App.instance.store.current.settings.backgroundAudio) p.pause()
        // Leaving the screen: write any change still waiting, in the background.
        kotlin.concurrent.thread { App.instance.store.flush() }
    }

    companion object {
        const val EXTRA_OPEN_ORIGIN = "open_origin"
        var instance: MainActivity? = null
        val inPip = mutableStateOf(false)
    }
}
