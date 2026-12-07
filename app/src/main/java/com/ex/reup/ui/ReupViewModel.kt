package com.ex.reup.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ex.reup.data.MediaStorageHelper
import com.ex.reup.engine.VideoConverterEngine
import com.ex.reup.model.ConversionSettings
import com.ex.reup.model.ConversionState
import com.ex.reup.model.ConvertedVideoItem
import com.ex.reup.model.FrameStyle
import com.ex.reup.model.MetadataMode
import com.ex.reup.model.OutputFormat
import com.ex.reup.model.SelectedVideo
import com.ex.reup.model.VideoCodec
import com.ex.reup.model.VideoMetadataFields
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ReupUiState(
    val selectedVideo: SelectedVideo? = null,
    val isInspectingVideo: Boolean = false,
    val settings: ConversionSettings = ConversionSettings(),
    val conversionState: ConversionState = ConversionState.Idle,
    val convertedVideos: List<ConvertedVideoItem> = emptyList(),
    val isLoadingHistory: Boolean = false,
    val isUpdatingHistoryMetadata: Boolean = false,
    val messageBanner: String? = null
)

class ReupViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val engine = VideoConverterEngine(appContext)

    private val _uiState = MutableStateFlow(ReupUiState())
    val uiState: StateFlow<ReupUiState> = _uiState.asStateFlow()

    private var conversionJob: Job? = null

    init {
        refreshConvertedVideos()
    }

    fun onVideoSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingVideo = true,
                    conversionState = ConversionState.Idle,
                    messageBanner = null
                )
            }
            try {
                val info = MediaStorageHelper.inspectVideo(appContext, uri)
                val defaultOutName = "${MediaStorageHelper.sanitizeFileName(info.displayName)}_reup"
                _uiState.update {
                    it.copy(
                        selectedVideo = info,
                        isInspectingVideo = false,
                        settings = it.settings.copy(
                            outputName = defaultOutName,
                            customMetadata = info.metadata
                        )
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isInspectingVideo = false,
                        messageBanner = "Gagal membaca info video: ${e.localizedMessage ?: "Error"}"
                    )
                }
            }
        }
    }

    fun setOutputFormat(format: OutputFormat) {
        _uiState.update { state ->
            val currentCodec = state.settings.codec
            val supported = format.supportedCodecs()
            val nextCodec = if (currentCodec in supported) currentCodec else format.defaultCodec()
            state.copy(
                settings = state.settings.copy(
                    outputFormat = format,
                    codec = nextCodec
                )
            )
        }
    }

    fun setCodec(codec: VideoCodec) {
        _uiState.update { state ->
            val supported = state.settings.outputFormat.supportedCodecs()
            if (codec in supported) {
                state.copy(settings = state.settings.copy(codec = codec))
            } else {
                state
            }
        }
    }

    fun setHardwareAcceleration(enabled: Boolean) {
        _uiState.update {
            it.copy(settings = it.settings.copy(hardwareAcceleration = enabled))
        }
    }

    fun setMetadataMode(mode: MetadataMode) {
        _uiState.update { it.copy(settings = it.settings.copy(metadataMode = mode)) }
    }

    fun updateCustomMetadata(metadata: VideoMetadataFields) {
        _uiState.update { it.copy(settings = it.settings.copy(customMetadata = metadata)) }
    }

    fun fillMetadataFromSource() {
        val sourceMeta = _uiState.value.selectedVideo?.metadata ?: return
        _uiState.update { it.copy(settings = it.settings.copy(customMetadata = sourceMeta)) }
    }

    fun clearCustomMetadata() {
        _uiState.update { it.copy(settings = it.settings.copy(customMetadata = VideoMetadataFields())) }
    }

    fun setFrameEnabled(enabled: Boolean) {
        _uiState.update { it.copy(settings = it.settings.copy(frameEnabled = enabled)) }
    }

    fun setFrameThickness(px: Int) {
        _uiState.update {
            it.copy(settings = it.settings.copy(frameThicknessPx = px.coerceIn(4, 60)))
        }
    }

    fun setFrameColor(hex: String) {
        _uiState.update { it.copy(settings = it.settings.copy(frameColorHex = hex)) }
    }

    fun setFrameStyle(style: FrameStyle) {
        _uiState.update { it.copy(settings = it.settings.copy(frameStyle = style)) }
    }

    fun setSpeedHundredths(hundredths: Int) {
        val clamped = hundredths.coerceIn(90, 110)
        _uiState.update { it.copy(settings = it.settings.copy(speedHundredths = clamped)) }
    }

    fun stepSpeed(delta: Int) {
        setSpeedHundredths(_uiState.value.settings.speedHundredths + delta)
    }

    fun setOutputName(name: String) {
        _uiState.update { it.copy(settings = it.settings.copy(outputName = name)) }
    }

    fun clearMessageBanner() {
        _uiState.update { it.copy(messageBanner = null) }
    }

    fun resetConversionState() {
        _uiState.update { it.copy(conversionState = ConversionState.Idle) }
    }

    fun startConversion() {
        val state = _uiState.value
        val video = state.selectedVideo ?: return
        if (state.conversionState is ConversionState.Converting ||
            state.conversionState is ConversionState.Preparing
        ) return

        conversionJob = viewModelScope.launch {
            _uiState.update { it.copy(conversionState = ConversionState.Preparing, messageBanner = null) }
            try {
                val (uri, fileName, mimeType) = engine.convert(
                    video = video,
                    settings = state.settings
                ) { progress, processedMs, totalMs, stage ->
                    _uiState.update {
                        it.copy(
                            conversionState = ConversionState.Converting(
                                progress = progress,
                                processedMs = processedMs,
                                totalMs = totalMs,
                                stageLabel = stage
                            )
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        conversionState = ConversionState.Success(
                            outputUri = uri,
                            outputFileName = fileName,
                            mimeType = mimeType
                        )
                    )
                }
                refreshConvertedVideos()
            } catch (_: InterruptedException) {
                _uiState.update {
                    it.copy(
                        conversionState = ConversionState.Idle,
                        messageBanner = "Konversi dibatalkan."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        conversionState = ConversionState.Error(
                            e.localizedMessage ?: "Terjadi kesalahan saat konversi."
                        )
                    )
                }
            }
        }
    }

    fun cancelConversion() {
        engine.cancelCurrent()
        conversionJob?.cancel()
        _uiState.update {
            it.copy(
                conversionState = ConversionState.Idle,
                messageBanner = "Konversi dibatalkan."
            )
        }
    }

    fun refreshConvertedVideos() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingHistory = true) }
            val list = try {
                MediaStorageHelper.listConvertedVideos(appContext)
            } catch (_: Exception) {
                emptyList()
            }
            _uiState.update { it.copy(convertedVideos = list, isLoadingHistory = false) }
        }
    }

    suspend fun loadHistoryItemMetadata(item: ConvertedVideoItem): VideoMetadataFields {
        return MediaStorageHelper.readVideoMetadata(appContext, item.uri)
    }

    fun updateHistoryItemMetadata(
        item: ConvertedVideoItem,
        metadata: VideoMetadataFields,
        stripAll: Boolean
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingHistoryMetadata = true) }
            val result = engine.updateMetadataOnly(item, metadata, stripAll)
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isUpdatingHistoryMetadata = false,
                        messageBanner = if (stripAll) {
                            "Metadata ${item.displayName} berhasil dihapus."
                        } else {
                            "Metadata ${item.displayName} berhasil diperbarui."
                        }
                    )
                }
                refreshConvertedVideos()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUpdatingHistoryMetadata = false,
                        messageBanner = "Gagal edit metadata: ${err.localizedMessage ?: "Error"}"
                    )
                }
            }
        }
    }

    fun renameVideo(item: ConvertedVideoItem, newBaseName: String) {
        viewModelScope.launch {
            val result = MediaStorageHelper.renameConvertedVideo(appContext, item, newBaseName)
            result.onSuccess { newName ->
                _uiState.update { it.copy(messageBanner = "Berhasil diubah nama menjadi $newName") }
                refreshConvertedVideos()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(messageBanner = "Gagal rename: ${err.localizedMessage ?: "Error"}")
                }
            }
        }
    }

    fun deleteVideo(item: ConvertedVideoItem) {
        viewModelScope.launch {
            val result = MediaStorageHelper.deleteConvertedVideo(appContext, item)
            result.onSuccess {
                _uiState.update { it.copy(messageBanner = "${item.displayName} dihapus.") }
                refreshConvertedVideos()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(messageBanner = "Gagal menghapus: ${err.localizedMessage ?: "Error"}")
                }
            }
        }
    }
}
