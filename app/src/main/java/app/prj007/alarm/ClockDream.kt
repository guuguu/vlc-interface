package app.prj007.alarm

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.dreams.DreamService
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Android screen saver (while charging): the clock chosen in Clock aspect, dimmed, walking around the
 * screen in small steps (no burn-in). Turned on in Android: Settings → Display → Screen saver.
 */
class ClockDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val reg = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = reg
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        // 2026-12-13 21:47 ("the app screensaver didn't stay on if exit was executed"): when Android starts the app for the
        // screen saver (screen timing out on charge after Exit), the start guard closes any process that nothing of yours
        // asked for 1 s after it began. The screen saver said who it was only once its window was attached — often later
        // than that on a cold start, so the guard closed the app and the screen saver with it. It says so here, at once.
        app.prj007.App.entered("the clock screen saver")
        created++
        if (app.prj007.App.startedAfterExit) app.prj007.data.ServerLog.log("player", "saver", "", "", true, "Clock screen saver started by Android after Exit — the app stays for it")
        saved.performRestore(null)
        reg.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        app.prj007.App.entered("the clock screen saver")
        on = true
        isInteractive = false
        isFullscreen = true
        isScreenBright = false
        val v = ComposeView(this)
        v.setViewTreeLifecycleOwner(this)
        v.setViewTreeSavedStateRegistryOwner(this)
        v.setContent {
            val aspect = Alarms.state.collectAsState().value.aspect
            BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
                // A little smaller than the screen, walking around the free room (Clock aspect → "Walk" settings, burn-in).
                val side = minOf(maxWidth, maxHeight) * 0.86f
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val off = with(dens) { app.prj007.ui.rememberDrift((maxWidth - side).toPx(), (maxHeight - side).toPx(), aspect) }
                // Dimming: only here, on the charging screen saver.
                app.prj007.ui.ClockFace(aspect, Modifier.offset { androidx.compose.ui.unit.IntOffset(off.x.toInt(), off.y.toInt()) }
                    .size(side).alpha(1f - aspect.dim.coerceIn(0, 90) / 100f), timerTap = false)
            }
        }
        setContentView(v)
        reg.currentState = Lifecycle.State.STARTED
    }

    override fun onDreamingStarted() { super.onDreamingStarted(); reg.currentState = Lifecycle.State.RESUMED; app.prj007.ui.UiAlive.show("dream") }
    override fun onDreamingStopped() { super.onDreamingStopped(); reg.currentState = Lifecycle.State.STARTED; app.prj007.ui.UiAlive.hide("dream") }
    override fun onDetachedFromWindow() {
        on = false; reg.currentState = Lifecycle.State.DESTROYED; super.onDetachedFromWindow()
        // The app was closed (sleep timer) while this showed: its process ends once the screen saver is really over.
        // 21:47: ended 0.5 s after any detach, it also killed the screen saver Android starts again right away (a restart of
        // the same screen saver, the charge state changing …). Now 10 s, and only if no screen saver came back meanwhile.
        if (endAfter) {
            val n = created
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                if (!on && created == n && app.prj007.MainActivity.instance == null) {
                    app.prj007.data.ServerLog.log("player", "saver", "", "", true, "Clock screen saver ended after the sleep timer's Exit — the app closes now")
                    app.prj007.BgStartNote.killSelf()
                }
            }, 10_000)
        }
    }

    companion object {
        /** The screen saver is showing now (the app's process must stay). */
        @Volatile var on = false
        /** Closed by the sleep timer while the screen saver showed: the process ends with the screen saver. */
        @Volatile var endAfter = false
        /** Screen savers started in this process (a new one within 10 s of the last one ending keeps the process). */
        @Volatile var created = 0
        /** null = Android doesn't tell; true / false otherwise. */
        data class Status(val available: Boolean, val chosen: Boolean?, val enabled: Boolean?, val whileCharging: Boolean?)

        fun status(ctx: Context): Status {
            val available = ctx.packageManager.resolveActivity(Intent(Settings.ACTION_DREAM_SETTINGS), 0) != null
            val me = ComponentName(ctx, ClockDream::class.java)
            fun sec(k: String): String? = try { Settings.Secure.getString(ctx.contentResolver, k) } catch (_: Throwable) { null }
            val comps = sec("screensaver_components")
            val chosen = comps?.let { c -> c.split(',').any { ComponentName.unflattenFromString(it) == me } }
            val enabled = sec("screensaver_enabled")?.let { it == "1" }
            val charging = sec("screensaver_activate_on_sleep")?.let { it == "1" }
            return Status(available, chosen, enabled, charging)
        }

        /** On charge (plugged), this clock chosen as the screen saver, and the app's screen in front now. */
        fun shouldShowNow(ctx: Context): Boolean {
            val plugged = try {
                ctx.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            } catch (_: Exception) { 0 }
            if (plugged == 0) return false
            val st = status(ctx)
            if (st.chosen == false || st.enabled == false) return false
            val act = app.prj007.MainActivity.instance ?: return false
            return act.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }

        /** Starts the phone's screen saver now (Android's "Start now"); false when the phone has no way to. */
        fun startNow(ctx: Context): Boolean {
            val tries = listOf(
                Intent(Intent.ACTION_MAIN).setClassName("com.android.systemui", "com.android.systemui.Somnambulator"),
                Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.DESK_DOCK").setPackage("com.android.systemui"),
            )
            for (i in tries) try {
                if (ctx.packageManager.resolveActivity(i, 0) == null) continue
                ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true
            } catch (_: Exception) {}
            return false
        }

        fun open(ctx: Context) {
            try { ctx.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }
}
