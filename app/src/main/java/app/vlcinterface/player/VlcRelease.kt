package app.vlcinterface.player

import android.os.Handler
import android.os.Looper
import org.videolan.libvlc.interfaces.IMedia

/**
 * 2026-12-06 16:17 (Android 17, native crashes 15:43:57 and 16:16:02 in libVLC's event thread): a libVLC object released
 * while libVLC was still working on it — a song's length or tags read from a NAS that didn't answer: the read gave up
 * after its 5 s, the app released the Media at once, libVLC's reader went on and its next event called into the freed
 * object. A Media whose read didn't finish is now released only 2 minutes later, when libVLC is long done with it.
 */
object VlcRelease {
    private val main = Handler(Looper.getMainLooper())

    /** Reads [m] (network allowed); true when the read finished. */
    fun parse(m: IMedia): Boolean = try { m.parse(IMedia.Parse.ParseNetwork) } catch (_: Throwable) { false }

    /** Releases [m] now when its read finished ([done]), else later. */
    fun release(m: IMedia, done: Boolean) {
        if (done) { try { m.release() } catch (_: Throwable) {}; return }
        main.postDelayed({ try { m.release() } catch (_: Throwable) {} }, 120_000L)
    }
}
