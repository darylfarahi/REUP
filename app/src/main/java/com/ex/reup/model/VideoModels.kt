package com.ex.reup.model

import android.net.Uri

enum class OutputFormat(
    val extension: String,
    val label: String,
    val mimeType: String,
    val ffmpegFormat: String,
    val supportsFastStart: Boolean
) {
    MP4(
        extension = "mp4",
        label = "MP4",
        mimeType = "video/mp4",
        ffmpegFormat = "mp4",
        supportsFastStart = true
    ),
    MOV(
        extension = "mov",
        label = "MOV",
        mimeType = "video/quicktime",
        ffmpegFormat = "mov",
        supportsFastStart = true
    ),
    MKV(
        extension = "mkv",
        label = "MKV",
        mimeType = "video/x-matroska",
        ffmpegFormat = "matroska",
        supportsFastStart = false
    ),
    AVI(
        extension = "avi",
        label = "AVI",
        mimeType = "video/x-msvideo",
        ffmpegFormat = "avi",
        supportsFastStart = false
    ),
    WMV(
        extension = "wmv",
        label = "WMV",
        mimeType = "video/x-ms-wmv",
        ffmpegFormat = "asf",
        supportsFastStart = false
    );

    fun supportedCodecs(): List<VideoCodec> = when (this) {
        MP4, MKV -> listOf(VideoCodec.H264, VideoCodec.H265, VideoCodec.MPEG4, VideoCodec.AV1)
        MOV -> listOf(VideoCodec.H264, VideoCodec.H265)
        AVI -> listOf(VideoCodec.MPEG4_XVID, VideoCodec.H265)
        WMV -> listOf(VideoCodec.WMV2)
    }

    fun defaultCodec(): VideoCodec = supportedCodecs().first()

    companion object {
        fun fromExtension(ext: String?): OutputFormat {
            return entries.firstOrNull { it.extension.equals(ext, ignoreCase = true) } ?: MP4
        }
    }
}

enum class VideoCodec(
    val shortName: String,
    val displayLabel: String,
    val subtitle: String
) {
    H264(
        shortName = "H.264",
        displayLabel = "H.264 (AVC)",
        subtitle = "AVC • libx264"
    ),
    H265(
        shortName = "H.265",
        displayLabel = "H.265 (HEVC)",
        subtitle = "HEVC • libx265"
    ),
    MPEG4(
        shortName = "MPEG-4",
        displayLabel = "MPEG-4",
        subtitle = "MPEG-4 Part 2 • native encoder"
    ),
    AV1(
        shortName = "AV1",
        displayLabel = "AV1",
        subtitle = "AV1 • libaom"
    ),
    MPEG4_XVID(
        shortName = "MPEG-4",
        displayLabel = "MPEG-4 (Xvid)",
        subtitle = "Standar AVI"
    ),
    WMV2(
        shortName = "WMV8",
        displayLabel = "WMV8 (wmv2)",
        subtitle = "Standar WMV"
    )
}

enum class MetadataMode(
    val label: String,
    val description: String
) {
    STRIP(
        label = "Hapus Semua",
        description = "Hapus semua metadata (EXIF, GPS, perangkat, encoder)"
    ),
    EDIT(
        label = "Edit Metadata",
        description = "Hapus metadata sensitif lama lalu tulis tag kustom"
    ),
    KEEP(
        label = "Pertahankan",
        description = "Simpan metadata bawaan dari video sumber"
    )
}

data class VideoMetadataFields(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val date: String = "",
    val genre: String = "",
    val comment: String = "",
    val copyright: String = ""
) {
    fun isAllBlank(): Boolean =
        title.isBlank() &&
            artist.isBlank() &&
            album.isBlank() &&
            date.isBlank() &&
            genre.isBlank() &&
            comment.isBlank() &&
            copyright.isBlank()

    fun toFfmpegMetadataPairs(): List<Pair<String, String>> = buildList {
        if (title.isNotBlank()) add("title" to title.trim())
        if (artist.isNotBlank()) add("artist" to artist.trim())
        if (album.isNotBlank()) add("album" to album.trim())
        if (date.isNotBlank()) add("date" to date.trim())
        if (genre.isNotBlank()) add("genre" to genre.trim())
        if (comment.isNotBlank()) add("comment" to comment.trim())
        if (copyright.isNotBlank()) add("copyright" to copyright.trim())
    }
}

enum class FrameStyle(val label: String) {
    OUTER("Bingkai Luar"),
    INNER("Bingkai Dalam")
}

data class FrameColorOption(
    val name: String,
    val hex: String,
    val argb: Long
)

val DefaultFrameColors = listOf(
    FrameColorOption("Putih", "FFFFFF", 0xFFFFFFFF),
    FrameColorOption("Hitam", "000000", 0xFF000000),
    FrameColorOption("Emas", "F59E0B", 0xFFF59E0B),
    FrameColorOption("Biru", "3B82F6", 0xFF3B82F6),
    FrameColorOption("Merah", "EF4444", 0xFFEF4444),
    FrameColorOption("Ungu", "8B5CF6", 0xFF8B5CF6),
    FrameColorOption("Hijau", "10B981", 0xFF10B981),
    FrameColorOption("Abu-abu", "64748B", 0xFF64748B)
)

data class SelectedVideo(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val codecName: String?,
    val hasAudio: Boolean,
    val metadata: VideoMetadataFields = VideoMetadataFields()
)

data class ConversionSettings(
    val outputFormat: OutputFormat = OutputFormat.MP4,
    val codec: VideoCodec = VideoCodec.H265,
    val hardwareAcceleration: Boolean = false,
    val metadataMode: MetadataMode = MetadataMode.STRIP,
    val customMetadata: VideoMetadataFields = VideoMetadataFields(),
    val frameEnabled: Boolean = false,
    val frameThicknessPx: Int = 24,
    val frameColorHex: String = "FFFFFF",
    val frameStyle: FrameStyle = FrameStyle.OUTER,
    /** Speed stored in hundredths (90..110 -> 0.90x..1.10x, step 1 = 0.01x) */
    val speedHundredths: Int = 100,
    val outputName: String = ""
) {
    val speedFactor: Double get() = speedHundredths / 100.0
}

data class ConvertedVideoItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val dateAddedSec: Long,
    val relativePath: String,
    val filePath: String?
)

sealed interface ConversionState {
    data object Idle : ConversionState
    data object Preparing : ConversionState
    data class Converting(
        val progress: Float,
        val processedMs: Long,
        val totalMs: Long,
        val stageLabel: String
    ) : ConversionState

    data class Success(
        val outputUri: Uri,
        val outputFileName: String,
        val mimeType: String
    ) : ConversionState

    data class Error(val message: String) : ConversionState
}
