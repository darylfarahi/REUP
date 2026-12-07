package com.ex.reup.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFprobeKit
import com.ex.reup.model.ConvertedVideoItem
import com.ex.reup.model.OutputFormat
import com.ex.reup.model.SelectedVideo
import com.ex.reup.model.VideoMetadataFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object MediaStorageHelper {

    const val REUP_RELATIVE_FOLDER = "Movies/REUP"
    private val SUPPORTED_EXTENSIONS = setOf("mp4", "mov", "mkv", "avi", "wmv")

    fun sanitizeFileName(rawName: String, fallback: String = "video_reup"): String {
        val withoutExt = rawName.trim()
            .replace(Regex("\\.(mp4|mov|mkv|avi|wmv|webm)$", RegexOption.IGNORE_CASE), "")
        val cleaned = withoutExt
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
        return cleaned.ifEmpty { fallback }
    }

    suspend fun inspectVideo(context: Context, uri: Uri): SelectedVideo = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var displayName = "video.mp4"
        var sizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx) ?: displayName
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

        var durationMs = 0L
        var width = 0
        var height = 0
        var hasAudio = false
        var codecName: String? = null
        var title = ""
        var artist = ""
        var album = ""
        var date = ""
        var genre = ""
        var comment = ""
        var copyright = ""

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                width = rawH
                height = rawW
            } else {
                width = rawW
                height = rawH
            }
            hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            date = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE).orEmpty()
            genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty()
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        var tempProbeFile: File? = null
        try {
            val safPath = FFmpegKitConfig.getSafParameterForRead(context, uri)
            val probePath = if (!safPath.isNullOrBlank()) {
                safPath
            } else {
                tempProbeFile = copyUriToTempFile(context, uri, "probe_")
                tempProbeFile!!.absolutePath
            }
            val probe = FFprobeKit.getMediaInformation(probePath)
            val info = probe.mediaInformation
            if (info != null) {
                if (durationMs <= 0L) {
                    durationMs = ((info.duration?.toDoubleOrNull() ?: 0.0) * 1000.0).toLong()
                }
                if (sizeBytes <= 0L) {
                    sizeBytes = info.size?.toLongOrNull() ?: 0L
                }
                val streams = info.streams ?: emptyList()
                for (stream in streams) {
                    if (stream.type == "video") {
                        codecName = stream.codec
                        if (width <= 0) width = stream.width?.toInt() ?: 0
                        if (height <= 0) height = stream.height?.toInt() ?: 0
                    } else if (stream.type == "audio") {
                        hasAudio = true
                    }
                }
                val tags = extractTagsMap(info.tags)
                if (title.isBlank()) title = tags["title"].orEmpty()
                if (artist.isBlank()) artist = tags["artist"].orEmpty()
                if (album.isBlank()) album = tags["album"].orEmpty()
                if (date.isBlank()) date = tags["date"].orEmpty()
                if (genre.isBlank()) genre = tags["genre"].orEmpty()
                comment = tags["comment"].orEmpty()
                copyright = tags["copyright"].orEmpty()
            }
        } catch (_: Exception) {
        } finally {
            tempProbeFile?.delete()
        }

        SelectedVideo(
            uri = uri,
            displayName = displayName,
            sizeBytes = sizeBytes,
            durationMs = durationMs,
            width = width,
            height = height,
            codecName = codecName,
            hasAudio = hasAudio,
            metadata = VideoMetadataFields(
                title = title,
                artist = artist,
                album = album,
                date = date,
                genre = genre,
                comment = comment,
                copyright = copyright
            )
        )
    }

    suspend fun readVideoMetadata(context: Context, uri: Uri): VideoMetadataFields = withContext(Dispatchers.IO) {
        var title = ""
        var artist = ""
        var album = ""
        var date = ""
        var genre = ""
        var comment = ""
        var copyright = ""

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            date = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE).orEmpty()
            genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE).orEmpty()
        } catch (_: Exception) {
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }

        try {
            val safPath = FFmpegKitConfig.getSafParameterForRead(context, uri)
            if (!safPath.isNullOrBlank()) {
                val info = FFprobeKit.getMediaInformation(safPath).mediaInformation
                if (info != null) {
                    val tags = extractTagsMap(info.tags)
                    if (title.isBlank()) title = tags["title"].orEmpty()
                    if (artist.isBlank()) artist = tags["artist"].orEmpty()
                    if (album.isBlank()) album = tags["album"].orEmpty()
                    if (date.isBlank()) date = tags["date"].orEmpty()
                    if (genre.isBlank()) genre = tags["genre"].orEmpty()
                    comment = tags["comment"].orEmpty()
                    copyright = tags["copyright"].orEmpty()
                }
            }
        } catch (_: Exception) {
        }

        VideoMetadataFields(
            title = title,
            artist = artist,
            album = album,
            date = date,
            genre = genre,
            comment = comment,
            copyright = copyright
        )
    }

    private fun extractTagsMap(tagsJson: org.json.JSONObject?): Map<String, String> {
        if (tagsJson == null) return emptyMap()
        val result = mutableMapOf<String, String>()
        val keys = tagsJson.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = tagsJson.optString(key, "")
            if (value.isNotBlank()) {
                result[key.lowercase()] = value
            }
        }
        return result
    }

    suspend fun copyUriToTempFile(context: Context, uri: Uri, prefix: String = "input_", ext: String = "mp4"): File =
        withContext(Dispatchers.IO) {
            val tempDir = File(context.cacheDir, "reup_work").apply { mkdirs() }
            val tempFile = File.createTempFile(prefix, ".$ext", tempDir)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Gagal membaca file video sumber.")
            tempFile
        }

    suspend fun saveToMoviesReup(
        context: Context,
        sourceFile: File,
        desiredBaseName: String,
        outputFormat: OutputFormat
    ): Pair<Uri, String> = withContext(Dispatchers.IO) {
        val safeBase = sanitizeFileName(desiredBaseName)
        val ext = outputFormat.extension
        val fileName = resolveUniqueDisplayName(context, safeBase, ext)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val mimeMap = MimeTypeMap.getSingleton()
            val resolvedMime = mimeMap.getExtensionFromMimeType(outputFormat.mimeType)
                ?.let { outputFormat.mimeType }
                ?: mimeMap.getMimeTypeFromExtension(ext)

            val videoCollection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val filesCollection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                if (resolvedMime != null && resolvedMime.startsWith("video/")) {
                    put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
                }
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/REUP")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val itemUri = try {
                resolver.insert(videoCollection, values)
            } catch (_: IllegalArgumentException) {
                // Fallback ke MediaStore.Files jika perangkat/ROM menolak MIME container tertentu di koleksi Video
                val fallbackValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime ?: outputFormat.mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/REUP")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                resolver.insert(filesCollection, fallbackValues)
            } ?: throw IllegalStateException("Gagal membuat file output di Movies/REUP")

            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Gagal menulis file output di Movies/REUP")

                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(itemUri, doneValues, null, null)
                itemUri to fileName
            } catch (e: Exception) {
                try {
                    resolver.delete(itemUri, null, null)
                } catch (_: Exception) {
                }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            val reupDir = File(moviesDir, "REUP").apply { mkdirs() }
            var targetFile = File(reupDir, fileName)
            var counter = 1
            while (targetFile.exists()) {
                targetFile = File(reupDir, "${safeBase}_$counter.$ext")
                counter++
            }
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(outputFormat.mimeType),
                null
            )
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
            uri to targetFile.name
        }
    }

    suspend fun overwriteConvertedVideo(
        context: Context,
        item: ConvertedVideoItem,
        updatedFile: File
    ) = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            try {
                resolver.openOutputStream(item.uri, "wt")?.use { out ->
                    FileInputStream(updatedFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Gagal menulis pembaruan metadata ke file")
            } catch (_: SecurityException) {
                val baseName = sanitizeFileName(item.displayName) + "_meta"
                saveToMoviesReup(
                    context = context,
                    sourceFile = updatedFile,
                    desiredBaseName = baseName,
                    outputFormat = OutputFormat.fromExtension(item.extension)
                )
            }
        } else {
            val targetPath = item.filePath ?: throw IllegalStateException("Path file tidak ditemukan")
            val targetFile = File(targetPath)
            FileInputStream(updatedFile).use { input ->
                FileOutputStream(targetFile, false).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(item.mimeType),
                null
            )
        }
    }

    private fun resolveUniqueDisplayName(context: Context, baseName: String, ext: String): String {
        val candidate = "$baseName.$ext"
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return candidate
        val existingNames = mutableSetOf<String>()
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val selectionArgs = arrayOf("%Movies/REUP%")
        context.contentResolver.query(collection, projection, selection, selectionArgs, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            while (cursor.moveToNext()) {
                if (idx >= 0) {
                    cursor.getString(idx)?.let { existingNames.add(it.lowercase()) }
                }
            }
        }
        if (!existingNames.contains(candidate.lowercase())) return candidate
        var index = 1
        while (existingNames.contains("${baseName}_$index.$ext".lowercase())) {
            index++
        }
        return "${baseName}_$index.$ext"
    }

    suspend fun listConvertedVideos(context: Context): List<ConvertedVideoItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<ConvertedVideoItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val filesCollection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val videoCollection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.MediaColumns.DATE_ADDED,
                MediaStore.MediaColumns.RELATIVE_PATH,
                MediaStore.Files.FileColumns.MEDIA_TYPE
            )
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
            val selectionArgs = arrayOf("%Movies/REUP%")
            val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

            context.contentResolver.query(filesCollection, projection, selection, selectionArgs, sortOrder)
                ?.use { cursor ->
                    val idCol = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                    val nameCol = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                    val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                    val relCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    val mediaTypeCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.MEDIA_TYPE)

                    while (cursor.moveToNext()) {
                        val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                        val ext = name.substringAfterLast('.', "").lowercase()
                        if (ext !in SUPPORTED_EXTENSIONS) continue

                        val id = if (idCol >= 0) cursor.getLong(idCol) else 0L
                        val mime = if (mimeCol >= 0) {
                            cursor.getString(mimeCol) ?: OutputFormat.fromExtension(ext).mimeType
                        } else {
                            OutputFormat.fromExtension(ext).mimeType
                        }
                        val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                        val dur = if (durCol >= 0) cursor.getLong(durCol) else 0L
                        val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L
                        val rel = if (relCol >= 0) cursor.getString(relCol) ?: REUP_RELATIVE_FOLDER else REUP_RELATIVE_FOLDER
                        val mediaType = if (mediaTypeCol >= 0) cursor.getInt(mediaTypeCol) else 0
                        val itemBaseUri = if (mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO) {
                            videoCollection
                        } else {
                            filesCollection
                        }
                        val contentUri = ContentUris.withAppendedId(itemBaseUri, id)
                        items.add(
                            ConvertedVideoItem(
                                id = id,
                                uri = contentUri,
                                displayName = name,
                                extension = ext,
                                mimeType = mime,
                                sizeBytes = size,
                                durationMs = dur,
                                dateAddedSec = dateAdded,
                                relativePath = rel,
                                filePath = null
                            )
                        )
                    }
                }
        } else {
            @Suppress("DEPRECATION")
            val reupDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "REUP")
            if (reupDir.exists() && reupDir.isDirectory) {
                val files = reupDir.listFiles { f ->
                    f.isFile && f.extension.lowercase() in SUPPORTED_EXTENSIONS
                }?.sortedByDescending { it.lastModified() } ?: emptyList()

                files.forEachIndexed { idx, file ->
                    val ext = file.extension.lowercase()
                    val fmt = OutputFormat.fromExtension(ext)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    items.add(
                        ConvertedVideoItem(
                            id = idx.toLong(),
                            uri = uri,
                            displayName = file.name,
                            extension = ext,
                            mimeType = fmt.mimeType,
                            sizeBytes = file.length(),
                            durationMs = 0L,
                            dateAddedSec = file.lastModified() / 1000L,
                            relativePath = REUP_RELATIVE_FOLDER,
                            filePath = file.absolutePath
                        )
                    )
                }
            }
        }
        items
    }

    suspend fun renameConvertedVideo(
        context: Context,
        item: ConvertedVideoItem,
        newBaseName: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = sanitizeFileName(newBaseName)
            val ext = item.extension.ifBlank { "mp4" }
            val newDisplayName = "$cleanBase.$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
                }
                val updated = context.contentResolver.update(item.uri, values, null, null)
                if (updated <= 0) {
                    throw IllegalStateException("Tidak dapat mengganti nama file (pastikan nama tidak bentrok).")
                }
                newDisplayName
            } else {
                val oldPath = item.filePath ?: throw IllegalStateException("Path file tidak ditemukan")
                val oldFile = File(oldPath)
                val targetFile = File(oldFile.parentFile, newDisplayName)
                if (targetFile.exists()) {
                    throw IllegalStateException("File dengan nama $newDisplayName sudah ada")
                }
                if (!oldFile.renameTo(targetFile)) {
                    throw IllegalStateException("Gagal mengganti nama file")
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(oldFile.absolutePath, targetFile.absolutePath),
                    arrayOf(item.mimeType, item.mimeType),
                    null
                )
                newDisplayName
            }
        }
    }

    suspend fun deleteConvertedVideo(context: Context, item: ConvertedVideoItem): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val rows = context.contentResolver.delete(item.uri, null, null)
                    if (rows <= 0) throw IllegalStateException("Gagal menghapus video")
                } else {
                    val file = item.filePath?.let { File(it) }
                    if (file == null || !file.delete()) {
                        throw IllegalStateException("Gagal menghapus video")
                    }
                    MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
                }
            }
        }

    fun buildPlayIntent(uri: Uri, mimeType: String = "video/*"): Intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "video/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    fun buildShareIntent(uri: Uri, title: String, mimeType: String = "video/*"): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "video/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Bagikan $title")
    }
}
