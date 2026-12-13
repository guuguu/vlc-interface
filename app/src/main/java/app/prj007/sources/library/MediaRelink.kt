package app.prj007.sources.library

import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.provider.MediaStore
import app.prj007.player.PlayItem
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.coroutines.resume

/**
 * A phone song / video whose Android address (content://media/…/<number>) no longer exists — Android gave the file a
 * new number when it read the folder again (a media rescan, a phone update, the card put back): the same file found
 * again by its folder and name (2026-12-13, error log of 0.14.0: "No item at content://media/external/audio/media/…").
 */
object MediaRelink {
    /** The file's address now, or null when the file itself is gone. */
    suspend fun find(ctx: Context, item: PlayItem): String? {
        if (!item.uri.startsWith("content://media/")) return null
        val fk = item.folderKey
        if (!fk.startsWith("local:")) return null
        val vol = fk.removePrefix("local:").substringBefore(':')
        val rel = fk.removePrefix("local:").substringAfter(':').trimEnd('/') + "/"
        val name = item.fileName.ifEmpty { return null }
        val base = if (item.isMusic) MediaStore.Audio.Media.getContentUri(vol) else MediaStore.Video.Media.getContentUri(vol)
        fun look(): String? = try {
            ctx.contentResolver.query(base, arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} = ?", arrayOf(rel, name), null)?.use { c ->
                if (c.moveToFirst()) ContentUris.withAppendedId(base, c.getLong(0)).toString() else null
            }
        } catch (_: Exception) { null }
        look()?.let { return it }
        // Not in Android's list (yet): the file itself read in again — its new address comes back with it.
        if (vol != MediaStore.VOLUME_EXTERNAL_PRIMARY && vol != MediaStore.VOLUME_EXTERNAL) return null
        @Suppress("DEPRECATION") val f = File(File(Environment.getExternalStorageDirectory(), rel), name)
        if (!f.isFile) return null
        val got = withTimeoutOrNull(8_000) {
            suspendCancellableCoroutine<String?> { cont ->
                MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath), null) { _, uri -> if (cont.isActive) cont.resume(uri?.toString()) }
            }
        }
        return look() ?: got?.takeIf { it.startsWith("content://media/") }
    }
}
