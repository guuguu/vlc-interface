package app.vlcinterface.sources

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import app.vlcinterface.player.PlayItem

/**
 * A file opened from another app ("Open with", 2026-11-29 19:06): the other app hands over its own link, which has no
 * folder. The same file is looked up in Android's media list (by its name and size, or its path), so it plays as the
 * phone file it is — its folder can be browsed, it has its per-file choices (Rotate …), its folder's songs / videos.
 */
object ExternalOpen {
    fun resolve(ctx: Context, data: Uri, fallbackName: String): PlayItem? = try {
        val cr = ctx.contentResolver
        var name = fallbackName; var size = -1L; var path: String? = null
        if (data.scheme == "file") { path = data.path; name = java.io.File(path ?: "").name; size = java.io.File(path ?: "").length() }
        else cr.query(data, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { i -> c.getString(i)?.let { name = it } }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { i -> if (!c.isNull(i)) size = c.getLong(i) }
                c.getColumnIndex(MediaStore.MediaColumns.DATA).takeIf { it >= 0 }?.let { i -> path = c.getString(i) }
            }
        }
        val colls = listOf(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL))
        val proj = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.VOLUME_NAME)
        var found: PlayItem? = null
        for (coll in colls) {
            if (found != null) break
            val (sel, args) = when {
                data.authority == "media" -> "${MediaStore.MediaColumns._ID}=?" to arrayOf(data.lastPathSegment ?: "")
                path != null -> "${MediaStore.MediaColumns.DATA}=?" to arrayOf(path!!)
                size > 0 -> "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.SIZE}=?" to arrayOf(name, size.toString())
                else -> "${MediaStore.MediaColumns.DISPLAY_NAME}=?" to arrayOf(name)
            }
            cr.query(coll, proj, sel, args, null)?.use { c ->
                if (c.moveToFirst()) {
                    val u = ContentUris.withAppendedId(coll, c.getLong(0)).toString()
                    val fn = c.getString(1) ?: name
                    val rel = c.getString(3) ?: ""
                    val vol = c.getString(4) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY
                    found = PlayItem(u, fn.substringBeforeLast('.'), fileName = fn, folderKey = "local:$vol:$rel")
                }
            }
        }
        found
    } catch (_: Exception) { null }
}
