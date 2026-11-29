package com.universe.music.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.universe.music.source.Track
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Lagu .mp3/.m4a milik pengguna di Music/UNIVERSE MUSIC. */
object LocalMusic {
    private const val PREFIX = "local:"
    private const val FOLDER = "UNIVERSE MUSIC"
    private val EXTENSIONS = setOf("mp3", "m4a")

    val permission: String
        get() = if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    @Suppress("DEPRECATION")
    val folder: File
        get() = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC), FOLDER)

    fun isLocal(id: String) = id.startsWith(PREFIX)

    fun uri(id: String): Uri = ContentUris.withAppendedId(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        id.removePrefix(PREFIX).toLong(),
    )

    suspend fun load(context: Context): List<Track> = withContext(Dispatchers.IO) {
        // Di sebagian versi Android folder tidak bisa dibuat aplikasi; pengguna bisa membuatnya sendiri.
        runCatching { folder.mkdirs() }
        scan(context)
        query(context)
    }

    /** File yang baru disalin kadang belum terdaftar di MediaStore. */
    private suspend fun scan(context: Context) {
        val files = folder.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in EXTENSIONS }
            .map { it.absolutePath }
            .toList()
        if (files.isEmpty()) return
        withTimeoutOrNull(8_000) {
            suspendCancellableCoroutine { continuation ->
                val left = AtomicInteger(files.size)
                MediaScannerConnection.scanFile(context.applicationContext, files.toTypedArray(), null) { _, _ ->
                    if (left.decrementAndGet() == 0 && continuation.isActive) continuation.resume(Unit)
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun query(context: Context): List<Track> {
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ID,
        )
        val tracks = mutableListOf<Track>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            columns,
            "${MediaStore.Audio.Media.DATA} LIKE ?",
            arrayOf("${folder.absolutePath}/%"),
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val file = File(cursor.getString(1) ?: continue)
                if (file.extension.lowercase() !in EXTENSIONS) continue
                val artist = cursor.getString(3)?.takeUnless { it == MediaStore.UNKNOWN_STRING }
                val art = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    cursor.getLong(4),
                )
                tracks += Track(
                    id = PREFIX + cursor.getLong(0),
                    title = cursor.getString(2)?.ifBlank { null } ?: file.nameWithoutExtension,
                    artist = artist ?: "Unknown artist",
                    thumbnailUrl = art.toString(),
                )
            }
        }
        return tracks
    }
}
