package app.vlcinterface.ui

import android.app.Activity
import android.content.Context
import android.provider.Settings
import android.view.WindowManager

/**
 * The video player's brightness swipe and the phone's own brightness, in step (2026-11-29 19:39: the app's 100 % was
 * ~70 % of the phone's, and the phone's slider was locked "controlled by the app").
 * - The level is shown and set on the phone slider's own scale (Android's brightness curve), starting from the phone's
 *   level now, so 100 % here is the phone's 100 %.
 * - With "Modify system settings" allowed, the swipe sets the phone's own brightness: nothing is locked, the phone's
 *   slider moves with it and stays where the swipe left it.
 * - Without it, the swipe can only brighten the app's window for a moment: that's dropped as soon as the phone's
 *   brightness is changed (the phone's setting wins) and when the video player closes.
 */
object PhoneBrightness {
    private fun sysInt(name: String, def: Int): Int = try {
        val r = android.content.res.Resources.getSystem()
        val id = r.getIdentifier(name, "integer", "android")
        if (id != 0) r.getInteger(id) else def
    } catch (_: Exception) { def }
    private val min by lazy { sysInt("config_screenBrightnessSettingMinimum", 1).coerceAtLeast(0) }
    private val max by lazy { sysInt("config_screenBrightnessSettingMaximum", 255).coerceAtLeast(min + 1) }

    // Android's own curve between the slider and the brightness (BrightnessUtils, HLG gamma).
    private const val R = 0.5; private const val A = 0.17883277; private const val B = 0.28466892; private const val C = 0.55991073
    private fun linToSlider(v: Int): Float {
        val n = ((v - min).toDouble() / (max - min)).coerceIn(0.0, 1.0) * 12.0
        val g = if (n <= 1.0) kotlin.math.sqrt(n) * R else A * kotlin.math.ln(n - B) + C
        return g.toFloat().coerceIn(0f, 1f)
    }
    private fun sliderToLin(s: Float): Int {
        val g = s.toDouble().coerceIn(0.0, 1.0)
        val n = if (g <= R) (g / R) * (g / R) else kotlin.math.exp((g - C) / A) + B
        return (min + (n / 12.0).coerceIn(0.0, 1.0) * (max - min)).toInt().coerceIn(min, max)
    }

    fun canWrite(ctx: Context) = try { Settings.System.canWrite(ctx) } catch (_: Exception) { false }
    private fun phone(ctx: Context) = try { Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS) } catch (_: Exception) { max / 2 }

    /** The level on the phone slider's scale now (0…1): the app's window level while it holds one, else the phone's. */
    private var held = -1f
    @Volatile var lastWrite = 0L
    private var asked = false

    /** One swipe step ([delta] of the slider's range); returns the level in % (the phone slider's %). */
    fun change(a: Activity?, delta: Float): Int {
        val act = a ?: return 0
        val cur = if (held >= 0f) held else linToSlider(phone(act))
        val next = (cur + delta).coerceIn(0.01f, 1f)
        if (canWrite(act)) {
            try {
                val cr = act.contentResolver
                if (Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
                    Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                lastWrite = android.os.SystemClock.uptimeMillis()
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, sliderToLin(next))
            } catch (_: Exception) {}
            release(act)
        } else {
            held = next
            val lp = act.window.attributes
            lp.screenBrightness = ((sliderToLin(next) - min).toFloat() / (max - min)).coerceIn(0.01f, 1f)
            act.window.attributes = lp
            if (!asked) { asked = true; ShortNote.hint("Allow \"Modify system settings\" (Settings → Android permissions) so this sets the phone's own brightness") }
        }
        return (next * 100).toInt()
    }

    /** The phone's own brightness back in charge: the window's level dropped. */
    fun release(a: Activity?) {
        held = -1f
        val w = a?.window ?: return
        val lp = w.attributes
        if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; w.attributes = lp
        }
    }
}
