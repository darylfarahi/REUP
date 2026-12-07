package com.ex.reup.engine

import android.content.Context
import android.media.MediaCodecList
import android.net.Uri
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import com.ex.reup.data.MediaStorageHelper
import com.ex.reup.model.ConversionSettings
import com.ex.reup.model.ConvertedVideoItem
import com.ex.reup.model.FrameStyle
import com.ex.reup.model.MetadataMode
import com.ex.reup.model.OutputFormat
import com.ex.reup.model.SelectedVideo
import com.ex.reup.model.VideoCodec
import com.ex.reup.model.VideoMetadataFields
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class VideoConverterEngine(private val context: Context) {

    private data class HardwareEncoder(val name: String, val mimeType: String)

    @Volatile
    private var activeSessionId: Long? = null
    private val cancelled = AtomicBoolean(false)

    fun cancelCurrent() {
        cancelled.set(true)
        activeSessionId?.let { id ->
            FFmpegKit.cancel(id)
        }
    }

    suspend fun convert(
        video: SelectedVideo,
        settings: ConversionSettings,
        onProgress: (progress: Float, processedMs: Long, totalMs: Long, stageLabel: String) -> Unit
    ): Triple<Uri, String, String> = withContext(Dispatchers.IO) {
        cancelled.set(false)
        val outputFormat = settings.outputFormat
        val effectiveCodec = if (settings.codec in outputFormat.supportedCodecs()) {
            settings.codec
        } else {
            outputFormat.defaultCodec()
        }

        val workDir = File(context.cacheDir, "reup_work").apply { mkdirs() }
        var tempInputCopy: File? = null
        val tempOutputFile = File.createTempFile("reup_out_", ".${outputFormat.extension}", workDir)

        try {
            val safPath = FFmpegKitConfig.getSafParameterForRead(context, video.uri)
            val inputPath = if (!safPath.isNullOrBlank()) {
                safPath
            } else {
                tempInputCopy = MediaStorageHelper.copyUriToTempFile(context, video.uri, "in_")
                tempInputCopy.absolutePath
            }

            val expectedDurationMs = if (video.durationMs > 0L) {
                (video.durationMs * 100.0 / settings.speedHundredths).toLong().coerceAtLeast(1L)
            } else {
                1L
            }

            val speedStr = String.format(Locale.US, "%.2f", settings.speedFactor)
            val videoFilters = buildVideoFilterChain(settings, speedStr)
            val audioFilters = if (video.hasAudio && settings.speedHundredths != 100) {
                "atempo=$speedStr"
            } else {
                null
            }

            val softwareVideoCodecArgs = when (effectiveCodec) {
                VideoCodec.H264 -> listOf(
                    "-c:v", "libx264",
                    "-preset", "veryfast",
                    "-crf", "23",
                    "-pix_fmt", "yuv420p"
                )

                VideoCodec.H265 -> {
                    val base = mutableListOf(
                        "-c:v", "libx265",
                        "-preset", "fast",
                        "-crf", "23",
                        "-pix_fmt", "yuv420p"
                    )
                    if (outputFormat == OutputFormat.MP4 || outputFormat == OutputFormat.MOV) {
                        base.addAll(listOf("-tag:v", "hvc1"))
                    }
                    base
                }

                VideoCodec.MPEG4 -> listOf(
                    "-c:v", "mpeg4",
                    "-q:v", "4",
                    "-pix_fmt", "yuv420p"
                )

                VideoCodec.MPEG4_XVID -> listOf(
                    "-c:v", "mpeg4",
                    "-vtag", "XVID",
                    "-q:v", "4",
                    "-pix_fmt", "yuv420p"
                )

                VideoCodec.AV1 -> listOf(
                    "-c:v", "libaom-av1",
                    "-crf", "32",
                    "-b:v", "0",
                    "-cpu-used", "8",
                    "-row-mt", "1",
                    "-usage", "realtime",
                    "-pix_fmt", "yuv420p"
                )

                VideoCodec.WMV2 -> listOf(
                    "-c:v", "wmv2",
                    "-q:v", "4",
                    "-pix_fmt", "yuv420p"
                )
            }

            val audioCodecArgs = when (outputFormat) {
                OutputFormat.MP4, OutputFormat.MOV, OutputFormat.MKV -> listOf(
                    "-c:a", "aac", "-b:a", "192k"
                )

                OutputFormat.AVI -> listOf(
                    "-c:a", "libmp3lame", "-b:a", "192k", "-ac", "2"
                )

                OutputFormat.WMV -> listOf(
                    "-c:a", "wmav2", "-b:a", "192k", "-ar", "44100", "-ac", "2"
                )
            }

            val hardwareEncoder = if (settings.hardwareAcceleration) {
                findHardwareEncoder(effectiveCodec, video.width, video.height)
            } else {
                null
            }
            val hardwareArgs = hardwareEncoder?.let {
                hardwareVideoCodecArgs(it, effectiveCodec, video.width, video.height, outputFormat)
            }
            val stageLabel = "Mengonversi ke ${outputFormat.label} (${effectiveCodec.shortName})..."

            fun createArgs(codecArgs: List<String>) = buildFfmpegArgs(
                inputPath = inputPath,
                outputPath = tempOutputFile.absolutePath,
                outputFormat = outputFormat,
                videoFilters = videoFilters,
                audioFilters = audioFilters,
                hasAudio = video.hasAudio,
                metadataMode = settings.metadataMode,
                customMetadata = settings.customMetadata,
                videoCodecArgs = codecArgs,
                audioCodecArgs = audioCodecArgs
            )

            if (hardwareArgs != null) {
                try {
                    runFfmpeg(createArgs(hardwareArgs), expectedDurationMs) { prog, timeMs ->
                        onProgress(prog * 0.95f, timeMs, expectedDurationMs, stageLabel)
                    }
                } catch (error: Exception) {
                    if (cancelled.get()) throw error
                    tempOutputFile.delete()
                    onProgress(0f, 0L, expectedDurationMs, "Encoder hardware tidak kompatibel, beralih ke CPU...")
                    runFfmpeg(createArgs(softwareVideoCodecArgs), expectedDurationMs) { prog, timeMs ->
                        onProgress(prog * 0.95f, timeMs, expectedDurationMs, "Mengonversi dengan CPU...")
                    }
                }
            } else {
                if (settings.hardwareAcceleration) {
                    onProgress(0f, 0L, expectedDurationMs, "Encoder hardware tidak tersedia, memakai CPU...")
                }
                runFfmpeg(createArgs(softwareVideoCodecArgs), expectedDurationMs) { prog, timeMs ->
                    onProgress(prog * 0.95f, timeMs, expectedDurationMs, stageLabel)
                }
            }

            if (cancelled.get()) {
                throw InterruptedException("Konversi dibatalkan")
            }

            onProgress(0.97f, expectedDurationMs, expectedDurationMs, "Menyimpan ke Movies/REUP...")
            val desiredName = settings.outputName.ifBlank {
                "${MediaStorageHelper.sanitizeFileName(video.displayName)}_reup"
            }
            val (savedUri, savedName) = MediaStorageHelper.saveToMoviesReup(
                context = context,
                sourceFile = tempOutputFile,
                desiredBaseName = desiredName,
                outputFormat = outputFormat
            )
            onProgress(1.0f, expectedDurationMs, expectedDurationMs, "Selesai")
            Triple(savedUri, savedName, outputFormat.mimeType)
        } finally {
            activeSessionId = null
            tempInputCopy?.delete()
            tempOutputFile.delete()
        }
    }

    suspend fun updateMetadataOnly(
        item: ConvertedVideoItem,
        metadata: VideoMetadataFields,
        stripAll: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val format = OutputFormat.fromExtension(item.extension)
            val workDir = File(context.cacheDir, "reup_work").apply { mkdirs() }
            var tempInputCopy: File? = null
            val tempOutputFile = File.createTempFile("reup_meta_", ".${format.extension}", workDir)

            try {
                val safPath = FFmpegKitConfig.getSafParameterForRead(context, item.uri)
                val inputPath = if (!safPath.isNullOrBlank()) {
                    safPath
                } else {
                    tempInputCopy = MediaStorageHelper.copyUriToTempFile(
                        context = context,
                        uri = item.uri,
                        prefix = "meta_in_",
                        ext = format.extension
                    )
                    tempInputCopy.absolutePath
                }

                val args = mutableListOf(
                    "-y",
                    "-i", inputPath,
                    "-map", "0",
                    "-c", "copy",
                    "-map_metadata", "-1",
                    "-map_chapters", "-1"
                )

                if (stripAll) {
                    args.addAll(
                        listOf(
                            "-fflags", "+bitexact",
                            "-flags:v", "+bitexact",
                            "-flags:a", "+bitexact"
                        )
                    )
                } else {
                    metadata.toFfmpegMetadataPairs().forEach { (key, value) ->
                        args.addAll(listOf("-metadata", "$key=$value"))
                    }
                }

                if (format.supportsFastStart) {
                    args.addAll(listOf("-movflags", "+faststart"))
                }
                args.addAll(listOf("-f", format.ffmpegFormat, tempOutputFile.absolutePath))

                val session = FFmpegKit.executeWithArguments(args.toTypedArray())
                if (!ReturnCode.isSuccess(session.returnCode)) {
                    val err = session.failStackTrace ?: session.logsAsString?.takeLast(400) ?: "Gagal memperbarui metadata"
                    throw IllegalStateException(err)
                }

                MediaStorageHelper.overwriteConvertedVideo(context, item, tempOutputFile)
                Unit
            } finally {
                tempInputCopy?.delete()
                tempOutputFile.delete()
            }
        }
    }

    private fun findHardwareEncoder(
        codec: VideoCodec,
        width: Int,
        height: Int
    ): HardwareEncoder? {
        val mimeType = when (codec) {
            VideoCodec.H264 -> "video/avc"
            VideoCodec.H265 -> "video/hevc"
            else -> return null
        }
        val codecInfos = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        }.getOrElse { return null }

        return codecInfos
            .asSequence()
            .filter { it.isEncoder }
            .filter { info ->
                runCatching { info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) } }
                    .getOrDefault(false)
            }
            .filter { info ->
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated && !info.isSoftwareOnly
                } else {
                    val name = info.name.lowercase(Locale.US)
                    !name.startsWith("omx.google.") && !name.startsWith("c2.android.")
                }
            }
            .firstOrNull { info ->
                width <= 0 || height <= 0 || runCatching {
                    info.getCapabilitiesForType(mimeType).videoCapabilities
                        ?.isSizeSupported(width, height) ?: false
                }.getOrDefault(false)
            }
            ?.let { HardwareEncoder(name = it.name, mimeType = mimeType) }
    }

    private fun hardwareVideoCodecArgs(
        encoder: HardwareEncoder,
        codec: VideoCodec,
        width: Int,
        height: Int,
        outputFormat: OutputFormat
    ): List<String> {
        val estimatedBitrate = (width.coerceAtLeast(1280) * height.coerceAtLeast(720) * 0.08)
            .toLong()
            .coerceIn(1_500_000L, 12_000_000L)
        val args = mutableListOf(
            "-c:v",
            if (encoder.mimeType == "video/avc") "h264_mediacodec" else "hevc_mediacodec",
            "-b:v", estimatedBitrate.toString()
        )
        if (codec == VideoCodec.H265 &&
            (outputFormat == OutputFormat.MP4 || outputFormat == OutputFormat.MOV)
        ) {
            args.addAll(listOf("-tag:v", "hvc1"))
        }
        return args
    }

    private fun buildVideoFilterChain(settings: ConversionSettings, speedStr: String): String {
        val filters = mutableListOf<String>()
        if (settings.frameEnabled) {
            val b = settings.frameThicknessPx.coerceIn(2, 120)
            val hex = settings.frameColorHex.removePrefix("#").uppercase(Locale.US)
            when (settings.frameStyle) {
                FrameStyle.OUTER -> {
                    filters.add("pad=ceil((iw+${b * 2})/2)*2:ceil((ih+${b * 2})/2)*2:$b:$b:color=0x$hex")
                }

                FrameStyle.INNER -> {
                    filters.add("scale=trunc(iw/2)*2:trunc(ih/2)*2")
                    filters.add("drawbox=x=0:y=0:w=iw:h=ih:color=0x$hex:t=$b")
                }
            }
        } else {
            filters.add("scale=trunc(iw/2)*2:trunc(ih/2)*2")
        }

        if (settings.speedHundredths != 100) {
            filters.add("setpts=PTS/$speedStr")
        }
        return filters.joinToString(",")
    }

    private fun buildFfmpegArgs(
        inputPath: String,
        outputPath: String,
        outputFormat: OutputFormat,
        videoFilters: String,
        audioFilters: String?,
        hasAudio: Boolean,
        metadataMode: MetadataMode,
        customMetadata: VideoMetadataFields,
        videoCodecArgs: List<String>,
        audioCodecArgs: List<String>
    ): Array<String> {
        val args = mutableListOf(
            "-y",
            "-i", inputPath,
            "-vf", videoFilters
        )
        args.addAll(videoCodecArgs)

        if (hasAudio) {
            if (!audioFilters.isNullOrBlank()) {
                args.addAll(listOf("-af", audioFilters))
            }
            args.addAll(audioCodecArgs)
        } else {
            args.add("-an")
        }

        when (metadataMode) {
            MetadataMode.STRIP -> {
                args.addAll(
                    listOf(
                        "-map_metadata", "-1",
                        "-map_chapters", "-1",
                        "-fflags", "+bitexact",
                        "-flags:v", "+bitexact",
                        "-flags:a", "+bitexact"
                    )
                )
            }

            MetadataMode.EDIT -> {
                args.addAll(
                    listOf(
                        "-map_metadata", "-1",
                        "-map_chapters", "-1"
                    )
                )
                customMetadata.toFfmpegMetadataPairs().forEach { (key, value) ->
                    args.addAll(listOf("-metadata", "$key=$value"))
                }
            }

            MetadataMode.KEEP -> {
                args.addAll(listOf("-map_metadata", "0"))
            }
        }

        if (outputFormat.supportsFastStart) {
            args.addAll(listOf("-movflags", "+faststart"))
        }
        args.addAll(listOf("-f", outputFormat.ffmpegFormat, outputPath))
        return args.toTypedArray()
    }

    private suspend fun runFfmpeg(
        args: Array<String>,
        expectedDurationMs: Long,
        onProgress: (Float, Long) -> Unit
    ) = suspendCancellableCoroutine<Unit> { cont ->
        val sessionRef: FFmpegSession = FFmpegKit.executeWithArgumentsAsync(
            args,
            { session ->
                activeSessionId = null
                val returnCode = session.returnCode
                when {
                    ReturnCode.isSuccess(returnCode) -> {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    ReturnCode.isCancel(returnCode) || cancelled.get() -> {
                        if (cont.isActive) cont.resumeWithException(InterruptedException("Konversi dibatalkan"))
                    }

                    else -> {
                        val failLogs = session.failStackTrace ?: session.logsAsString?.takeLast(600) ?: "Error tidak diketahui"
                        if (cont.isActive) {
                            cont.resumeWithException(IllegalStateException("Konversi gagal: $failLogs"))
                        }
                    }
                }
            },
            { _ -> },
            { stats ->
                val timeMs = stats.time.toLong().coerceAtLeast(0L)
                val prog = (timeMs.toFloat() / expectedDurationMs.toFloat()).coerceIn(0f, 0.99f)
                onProgress(prog, timeMs)
            }
        )
        activeSessionId = sessionRef.sessionId

        cont.invokeOnCancellation {
            cancelled.set(true)
            FFmpegKit.cancel(sessionRef.sessionId)
        }
    }
}
