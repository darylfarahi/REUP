package com.ex.reup.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ex.reup.data.MediaStorageHelper
import com.ex.reup.model.ConversionSettings
import com.ex.reup.model.ConversionState
import com.ex.reup.model.ConvertedVideoItem
import com.ex.reup.model.DefaultFrameColors
import com.ex.reup.model.FrameStyle
import com.ex.reup.model.MetadataMode
import com.ex.reup.model.OutputFormat
import com.ex.reup.model.SelectedVideo
import com.ex.reup.model.VideoCodec
import com.ex.reup.model.VideoMetadataFields
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReupScreen(
    uiState: ReupUiState,
    onPickVideoClick: () -> Unit,
    onSelectOutputFormat: (OutputFormat) -> Unit,
    onSelectCodec: (VideoCodec) -> Unit,
    onSetHardwareAcceleration: (Boolean) -> Unit,
    onSelectMetadataMode: (MetadataMode) -> Unit,
    onUpdateCustomMetadata: (VideoMetadataFields) -> Unit,
    onFillMetadataFromSource: () -> Unit,
    onClearCustomMetadata: () -> Unit,
    onToggleFrame: (Boolean) -> Unit,
    onChangeFrameThickness: (Int) -> Unit,
    onChangeFrameColor: (String) -> Unit,
    onChangeFrameStyle: (FrameStyle) -> Unit,
    onSetSpeedHundredths: (Int) -> Unit,
    onStepSpeed: (Int) -> Unit,
    onOutputNameChange: (String) -> Unit,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    onResetConversionState: () -> Unit,
    onRefreshHistory: () -> Unit,
    onRenameHistoryItem: (ConvertedVideoItem, String) -> Unit,
    onLoadHistoryItemMetadata: suspend (ConvertedVideoItem) -> VideoMetadataFields,
    onSaveHistoryItemMetadata: (ConvertedVideoItem, VideoMetadataFields, Boolean) -> Unit,
    onDeleteHistoryItem: (ConvertedVideoItem) -> Unit,
    onClearMessageBanner: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    var renameTarget by remember { mutableStateOf<ConvertedVideoItem?>(null) }
    var editMetadataTarget by remember { mutableStateOf<ConvertedVideoItem?>(null) }
    var deleteTarget by remember { mutableStateOf<ConvertedVideoItem?>(null) }

    LaunchedEffect(uiState.messageBanner) {
        val msg = uiState.messageBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            onClearMessageBanner()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "REUP",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Video Converter • MP4, MOV, MKV, AVI, WMV",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                actions = {
                    if (selectedTab == 1) {
                        IconButton(onClick = onRefreshHistory) {
                            Icon(Icons.Default.Refresh, contentDescription = "Muat ulang")
                        }
                    }
                }
            )
        },

        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Konversi", maxLines = 1) },
                    icon = { Icon(Icons.Default.Movie, contentDescription = null) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        onRefreshHistory()
                    },
                    text = {
                        Text(
                            "Hasil (${uiState.convertedVideos.size})",
                            maxLines = 1
                        )
                    },
                    icon = { Icon(Icons.Default.Folder, contentDescription = null) }
                )
            }

            if (selectedTab == 0) {
                ConverterTabContent(
                    uiState = uiState,
                    onPickVideoClick = onPickVideoClick,
                    onSelectOutputFormat = onSelectOutputFormat,
                    onSelectCodec = onSelectCodec,
                    onSetHardwareAcceleration = onSetHardwareAcceleration,
                    onSelectMetadataMode = onSelectMetadataMode,
                    onUpdateCustomMetadata = onUpdateCustomMetadata,
                    onFillMetadataFromSource = onFillMetadataFromSource,
                    onClearCustomMetadata = onClearCustomMetadata,
                    onToggleFrame = onToggleFrame,
                    onChangeFrameThickness = onChangeFrameThickness,
                    onChangeFrameColor = onChangeFrameColor,
                    onChangeFrameStyle = onChangeFrameStyle,
                    onSetSpeedHundredths = onSetSpeedHundredths,
                    onStepSpeed = onStepSpeed,
                    onOutputNameChange = onOutputNameChange,
                    onStartConversion = onStartConversion,
                    onCancelConversion = onCancelConversion,
                    onResetConversionState = onResetConversionState,
                    onOpenOutputTab = {
                        selectedTab = 1
                        onRefreshHistory()
                    },
                    onPlayUri = { uri, mime -> launchPlayIntent(context, uri, mime) },
                )
            } else {
                HistoryTabContent(
                    items = uiState.convertedVideos,
                    isLoading = uiState.isLoadingHistory,
                    isUpdatingMetadata = uiState.isUpdatingHistoryMetadata,
                    onPlay = { item -> launchPlayIntent(context, item.uri, item.mimeType) },
                    onShare = { item -> launchShareIntent(context, item.uri, item.displayName, item.mimeType) },
                    onRequestRename = { item -> renameTarget = item },
                    onRequestEditMetadata = { item -> editMetadataTarget = item },
                    onRequestDelete = { item -> deleteTarget = item },
                )
            }
        }
    }

    renameTarget?.let { item ->
        RenameVideoDialog(
            currentDisplayName = item.displayName,
            extension = item.extension,
            onDismiss = { renameTarget = null },
            onConfirm = { newBase ->
                onRenameHistoryItem(item, newBase)
                renameTarget = null
            }
        )
    }

    editMetadataTarget?.let { item ->
        EditHistoryMetadataDialog(
            item = item,
            onLoadMetadata = { onLoadHistoryItemMetadata(item) },
            onDismiss = { editMetadataTarget = null },
            onSave = { fields, stripAll ->
                onSaveHistoryItemMetadata(item, fields, stripAll)
                editMetadataTarget = null
            }
        )
    }

    deleteTarget?.let { item ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Hapus Video?") },
            text = { Text("Hapus \"${item.displayName}\" dari Movies/REUP?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteHistoryItem(item)
                        deleteTarget = null
                    }
                ) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun ConverterTabContent(
    uiState: ReupUiState,
    onPickVideoClick: () -> Unit,
    onSelectOutputFormat: (OutputFormat) -> Unit,
    onSelectCodec: (VideoCodec) -> Unit,
    onSetHardwareAcceleration: (Boolean) -> Unit,
    onSelectMetadataMode: (MetadataMode) -> Unit,
    onUpdateCustomMetadata: (VideoMetadataFields) -> Unit,
    onFillMetadataFromSource: () -> Unit,
    onClearCustomMetadata: () -> Unit,
    onToggleFrame: (Boolean) -> Unit,
    onChangeFrameThickness: (Int) -> Unit,
    onChangeFrameColor: (String) -> Unit,
    onChangeFrameStyle: (FrameStyle) -> Unit,
    onSetSpeedHundredths: (Int) -> Unit,
    onStepSpeed: (Int) -> Unit,
    onOutputNameChange: (String) -> Unit,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    onResetConversionState: () -> Unit,
    onOpenOutputTab: () -> Unit,
    onPlayUri: (Uri, String) -> Unit
) {
    val context = LocalContext.current
    val isBusy = uiState.conversionState is ConversionState.Preparing ||
        uiState.conversionState is ConversionState.Converting

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SourceVideoCard(
                selectedVideo = uiState.selectedVideo,
                isInspecting = uiState.isInspectingVideo,
                enabled = !isBusy,
                settings = uiState.settings,
                onPickVideoClick = onPickVideoClick
            )
        }

        item {
            OutputNameCard(
                outputName = uiState.settings.outputName,
                outputFormat = uiState.settings.outputFormat,
                enabled = !isBusy && uiState.selectedVideo != null,
                onOutputNameChange = onOutputNameChange
            )
        }

        item {
            OutputFormatSelectionCard(
                selectedFormat = uiState.settings.outputFormat,
                enabled = !isBusy,
                onSelectFormat = onSelectOutputFormat
            )
        }

        item {
            CodecSelectionCard(
                selectedFormat = uiState.settings.outputFormat,
                selectedCodec = uiState.settings.codec,
                enabled = !isBusy,
                onSelectCodec = onSelectCodec
            )
        }

        item {
            HardwareAccelerationCard(
                checked = uiState.settings.hardwareAcceleration,
                enabled = !isBusy && uiState.settings.codec in setOf(VideoCodec.H264, VideoCodec.H265),
                onCheckedChange = onSetHardwareAcceleration
            )
        }

        item {
            SpeedControlCard(
                speedHundredths = uiState.settings.speedHundredths,
                enabled = !isBusy,
                onSetSpeedHundredths = onSetSpeedHundredths,
                onStepSpeed = onStepSpeed
            )
        }

        item {
            FrameControlCard(
                settings = uiState.settings,
                enabled = !isBusy,
                onToggleFrame = onToggleFrame,
                onChangeThickness = onChangeFrameThickness,
                onChangeColor = onChangeFrameColor,
                onChangeStyle = onChangeFrameStyle
            )
        }

        item {
            MetadataEditorCard(
                metadataMode = uiState.settings.metadataMode,
                customMetadata = uiState.settings.customMetadata,
                hasSourceVideo = uiState.selectedVideo != null,
                enabled = !isBusy,
                onSelectMode = onSelectMetadataMode,
                onUpdateMetadata = onUpdateCustomMetadata,
                onFillFromSource = onFillMetadataFromSource,
                onClearAll = onClearCustomMetadata
            )
        }

        item {
            ConversionActionSection(
                context = context,
                selectedVideo = uiState.selectedVideo,
                settings = uiState.settings,
                conversionState = uiState.conversionState,
                onStartConversion = onStartConversion,
                onCancelConversion = onCancelConversion,
                onResetConversionState = onResetConversionState,
                onOpenOutputTab = onOpenOutputTab,
                onPlayUri = onPlayUri
            )
        }
    }
}

@Composable
private fun SourceVideoCard(
    selectedVideo: SelectedVideo?,
    isInspecting: Boolean,
    enabled: Boolean,
    settings: ConversionSettings,
    onPickVideoClick: () -> Unit
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.VideoFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Video Sumber",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                FilledTonalButton(
                    onClick = onPickVideoClick,
                    enabled = enabled && !isInspecting
                ) {
                    Text(if (selectedVideo == null) "Pilih Video" else "Ganti Video")
                }
            }

            if (isInspecting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Membaca metadata video...", style = MaterialTheme.typography.bodyMedium)
                }
            } else if (selectedVideo == null) {
                Text(
                    "Belum ada video dipilih. Ketuk \"Pilih Video\" untuk memilih video dari galeri atau file.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FrameMiniPreview(settings = settings)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = selectedVideo.displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val res = if (selectedVideo.width > 0 && selectedVideo.height > 0) {
                            "${selectedVideo.width}×${selectedVideo.height}"
                        } else {
                            "Resolusi -"
                        }
                        val codec = selectedVideo.codecName?.uppercase(Locale.US) ?: "?"
                        val dur = formatDurationMs(selectedVideo.durationMs)
                        val size = if (selectedVideo.sizeBytes > 0) {
                            Formatter.formatShortFileSize(context, selectedVideo.sizeBytes)
                        } else {
                            "-"
                        }
                        Text(
                            text = "$res • $codec • $dur • $size",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (selectedVideo.hasAudio) "Audio: Ada" else "Audio: Tidak ada",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameMiniPreview(settings: ConversionSettings) {
    val borderColor = Color(("FF" + settings.frameColorHex).toLong(16))
    val previewStroke = if (settings.frameEnabled) {
        ((settings.frameThicknessPx / 60f) * 8f).coerceIn(2f, 8f).dp
    } else {
        0.dp
    }
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (settings.frameEnabled) borderColor else MaterialTheme.colorScheme.surfaceVariant)
            .padding(previewStroke),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(if (settings.frameEnabled) 4.dp else 8.dp))
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun OutputNameCard(
    outputName: String,
    outputFormat: OutputFormat,
    enabled: Boolean,
    onOutputNameChange: (String) -> Unit
) {
    val ext = outputFormat.extension
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.DriveFileRenameOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Nama File Output (Rename)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedTextField(
                value = outputName,
                onValueChange = onOutputNameChange,
                enabled = enabled,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Nama video hasil") },
                placeholder = { Text("contoh: video_reup") },
                suffix = { Text(".$ext") }
            )
            Text(
                text = "Disimpan ke: Movies/REUP/${MediaStorageHelper.sanitizeFileName(outputName)}.$ext",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutputFormatSelectionCard(
    selectedFormat: OutputFormat,
    enabled: Boolean,
    onSelectFormat: (OutputFormat) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Format Kontainer Output",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutputFormat.entries.forEach { format ->
                    FilterChip(
                        selected = selectedFormat == format,
                        onClick = { onSelectFormat(format) },
                        enabled = enabled,
                        label = {
                            Text(
                                "${format.label} (.${format.extension})",
                                fontWeight = if (selectedFormat == format) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CodecSelectionCard(
    selectedFormat: OutputFormat,
    selectedCodec: VideoCodec,
    enabled: Boolean,
    onSelectCodec: (VideoCodec) -> Unit
) {
    val supportedCodecs = selectedFormat.supportedCodecs()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Codec Video (${selectedFormat.label})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                supportedCodecs.forEach { codec ->
                    val isSelected = selectedCodec == codec
                    val border = if (isSelected) {
                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = enabled) { onSelectCodec(codec) },
                        shape = RoundedCornerShape(12.dp),
                        border = border,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    codec.shortName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = codec.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val codecHint = when (selectedFormat) {
                OutputFormat.MP4 -> "MP4 mendukung H.264, H.265, MPEG-4, dan AV1 dengan audio AAC."
                OutputFormat.MOV -> "MOV mendukung H.264 atau H.265 dengan audio AAC."
                OutputFormat.MKV -> "MKV mendukung H.264, H.265, MPEG-4, dan AV1 dengan audio AAC."
                OutputFormat.AVI -> "AVI mendukung MPEG-4 (Xvid) atau H.265 dengan audio MP3."
                OutputFormat.WMV -> "WMV menggunakan codec standar WMV8 (wmv2) + audio WMA2."
            }
            Text(
                text = codecHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun HardwareAccelerationCard(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.Speed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "Akselerasi Hardware",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Gunakan encoder GPU Android untuk H.264/H.265 bila tersedia. Jika gagal, otomatis memakai CPU.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }
}

@Composable
private fun SpeedControlCard(
    speedHundredths: Int,
    enabled: Boolean,
    onSetSpeedHundredths: (Int) -> Unit,
    onStepSpeed: (Int) -> Unit
) {
    val formattedSpeed = String.format(Locale.US, "%.2fx", speedHundredths / 100.0)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            "Kecepatan Video",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Rentang 0.90x – 1.10x (skala 0.01)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = formattedSpeed,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalIconButton(
                    onClick = { onStepSpeed(-1) },
                    enabled = enabled && speedHundredths > 90
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Kurangi 0.01")
                }

                Slider(
                    value = speedHundredths.toFloat(),
                    onValueChange = { raw ->
                        onSetSpeedHundredths(raw.roundToInt())
                    },
                    valueRange = 90f..110f,
                    steps = 19,
                    enabled = enabled,
                    modifier = Modifier.weight(1f)
                )

                FilledTonalIconButton(
                    onClick = { onStepSpeed(1) },
                    enabled = enabled && speedHundredths < 110
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah 0.01")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("0.90x", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilterChip(
                    selected = speedHundredths == 100,
                    onClick = { onSetSpeedHundredths(100) },
                    enabled = enabled,
                    label = { Text("Normal (1.00x)") }
                )
                Text("1.10x", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FrameControlCard(
    settings: ConversionSettings,
    enabled: Boolean,
    onToggleFrame: (Boolean) -> Unit,
    onChangeThickness: (Int) -> Unit,
    onChangeColor: (String) -> Unit,
    onChangeStyle: (FrameStyle) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Wallpaper, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(
                            "Tambah Bingkai Video",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Tambahkan garis bingkai di sekeliling video",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = settings.frameEnabled,
                    onCheckedChange = onToggleFrame,
                    enabled = enabled
                )
            }

            AnimatedVisibility(visible = settings.frameEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FrameStyle.entries.forEach { style ->
                            FilterChip(
                                selected = settings.frameStyle == style,
                                onClick = { onChangeStyle(style) },
                                enabled = enabled,
                                label = { Text(style.label) }
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Ketebalan Bingkai", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${settings.frameThicknessPx} px",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = settings.frameThicknessPx.toFloat(),
                            onValueChange = { onChangeThickness(it.roundToInt()) },
                            valueRange = 4f..60f,
                            enabled = enabled
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Warna Bingkai", style = MaterialTheme.typography.bodyMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DefaultFrameColors.forEach { colorOpt ->
                                val isSelected = settings.frameColorHex.equals(colorOpt.hex, ignoreCase = true)
                                val swatchColor = Color(colorOpt.argb)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outline
                                            },
                                            shape = CircleShape
                                        )
                                        .clickable(enabled = enabled) { onChangeColor(colorOpt.hex) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = colorOpt.name,
                                            tint = if (colorOpt.hex == "FFFFFF" || colorOpt.hex == "F59E0B") {
                                                Color.Black
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetadataEditorCard(
    metadataMode: MetadataMode,
    customMetadata: VideoMetadataFields,
    hasSourceVideo: Boolean,
    enabled: Boolean,
    onSelectMode: (MetadataMode) -> Unit,
    onUpdateMetadata: (VideoMetadataFields) -> Unit,
    onFillFromSource: () -> Unit,
    onClearAll: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        "Metadata Video (Hapus / Edit)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        metadataMode.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MetadataMode.entries.forEach { mode ->
                    FilterChip(
                        selected = metadataMode == mode,
                        onClick = { onSelectMode(mode) },
                        enabled = enabled,
                        label = { Text(mode.label) }
                    )
                }
            }

            AnimatedVisibility(visible = metadataMode == MetadataMode.EDIT) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = onFillFromSource,
                            enabled = enabled && hasSourceVideo
                        ) {
                            Text("Ambil dari Asli")
                        }
                        TextButton(
                            onClick = onClearAll,
                            enabled = enabled
                        ) {
                            Text("Kosongkan Semua")
                        }
                    }

                    MetadataFieldsForm(
                        fields = customMetadata,
                        enabled = enabled,
                        onValueChange = onUpdateMetadata
                    )
                }
            }
        }
    }
}

@Composable
private fun MetadataFieldsForm(
    fields: VideoMetadataFields,
    enabled: Boolean,
    onValueChange: (VideoMetadataFields) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = fields.title,
            onValueChange = { onValueChange(fields.copy(title = it)) },
            enabled = enabled,
            singleLine = true,
            label = { Text("Judul (Title)") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = fields.artist,
            onValueChange = { onValueChange(fields.copy(artist = it)) },
            enabled = enabled,
            singleLine = true,
            label = { Text("Artis / Pembuat (Artist)") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = fields.album,
                onValueChange = { onValueChange(fields.copy(album = it)) },
                enabled = enabled,
                singleLine = true,
                label = { Text("Album") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = fields.date,
                onValueChange = { onValueChange(fields.copy(date = it)) },
                enabled = enabled,
                singleLine = true,
                label = { Text("Tahun / Tanggal") },
                placeholder = { Text("2026") },
                modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = fields.genre,
            onValueChange = { onValueChange(fields.copy(genre = it)) },
            enabled = enabled,
            singleLine = true,
            label = { Text("Genre") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = fields.copyright,
            onValueChange = { onValueChange(fields.copy(copyright = it)) },
            enabled = enabled,
            singleLine = true,
            label = { Text("Hak Cipta (Copyright)") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = fields.comment,
            onValueChange = { onValueChange(fields.copy(comment = it)) },
            enabled = enabled,
            maxLines = 2,
            label = { Text("Komentar / Catatan (Comment)") },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ConversionActionSection(
    context: Context,
    selectedVideo: SelectedVideo?,
    settings: ConversionSettings,
    conversionState: ConversionState,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    onResetConversionState: () -> Unit,
    onOpenOutputTab: () -> Unit,
    onPlayUri: (Uri, String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (conversionState) {
            is ConversionState.Preparing -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Menyiapkan konversi...", fontWeight = FontWeight.SemiBold)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            is ConversionState.Converting -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                conversionState.stageLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "${(conversionState.progress * 100).roundToInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { conversionState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${formatDurationMs(conversionState.processedMs)} / ${formatDurationMs(conversionState.totalMs)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            TextButton(onClick = onCancelConversion) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Batalkan")
                            }
                        }
                    }
                }
            }

            is ConversionState.Success -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Column {
                                Text("Konversi Berhasil!", fontWeight = FontWeight.Bold)
                                Text(
                                    "Tersimpan di Movies/REUP/${conversionState.outputFileName}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onPlayUri(conversionState.outputUri, conversionState.mimeType) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Putar")
                            }
                            OutlinedButton(
                                onClick = {
                                    launchShareIntent(
                                        context,
                                        conversionState.outputUri,
                                        conversionState.outputFileName,
                                        conversionState.mimeType
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Bagikan")
                            }
                        }
                        TextButton(
                            onClick = {
                                onResetConversionState()
                                onOpenOutputTab()
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("Kelola / Rename / Edit Metadata di Tab Hasil →")
                        }
                    }
                }
            }

            is ConversionState.Error -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                "Konversi Gagal",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            conversionState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            ConversionState.Idle -> Unit
        }

        val canStart = selectedVideo != null &&
            conversionState !is ConversionState.Preparing &&
            conversionState !is ConversionState.Converting

        // ---- Gate Shopee: setiap 2x klik konversi, wajib klik banner Shopee ----
        var convertClickCount by rememberSaveable { mutableIntStateOf(0) }
        var shopeeUnlocked by rememberSaveable { mutableStateOf(false) }
        val shopeeGateActive = convertClickCount >= 2 && !shopeeUnlocked

        val gatedStartConversion = {
            if (shopeeGateActive) {
                Toast.makeText(
                    context,
                    "Klik banner Shopee di bawah untuk melanjutkan konversi",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                if (convertClickCount >= 2) {
                    // Siklus baru setelah unlock
                    convertClickCount = 0
                    shopeeUnlocked = false
                }
                convertClickCount++
                onStartConversion()
            }
        }

        Button(
            onClick = gatedStartConversion,
            enabled = canStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors()
        ) {
            Text(
                text = "Konversi ke ${settings.outputFormat.label} (${settings.codec.shortName}) • Movies/REUP",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        ShopeeAffiliateBanner(
            isGateActive = shopeeGateActive,
            onBannerClicked = {
                if (shopeeGateActive) {
                    shopeeUnlocked = true
                    convertClickCount = 0
                }
            }
        )
    }
}

@Composable
private fun ShopeeAffiliateBanner(
    isGateActive: Boolean,
    onBannerClicked: () -> Unit
) {
    val context = LocalContext.current
    var fetchedUrls by remember { mutableStateOf<List<String>>(emptyList()) }

    LaunchedEffect(Unit) {
        fetchedUrls = fetchAffiliateLinks()
    }

    if (fetchedUrls.isNotEmpty()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val url = fetchedUrls.random()
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                    }
                    onBannerClicked()
                },
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isGateActive) Color(0xFFE64A19) else Color(0xFFFF5722)
            ),
            border = if (isGateActive) BorderStroke(2.dp, Color.White) else null
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ShoppingBag,
                    contentDescription = null,
                    tint = Color.White
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Shopee",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            if (isGateActive) {
                Text(
                    text = "Klik di sini untuk melanjutkan konversi",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private const val PASTEBIN_AFFILIATE_URL = "https://pastebin.com/raw/r4jsngMq"

private suspend fun fetchAffiliateLinks(): List<String> {
    return withContext(Dispatchers.IO) {
        try {
            val url = URL(PASTEBIN_AFFILIATE_URL)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 5000
            connection.readTimeout = 5000
            connection.requestMethod = "GET"
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            body.lineSequence()
                .map { it.trim() }
                .filter { it.startsWith("http") }
                .toList()
        } catch (_: Exception) {
            emptyList()
        }
    }
}

@Composable
private fun HistoryTabContent(
    items: List<ConvertedVideoItem>,
    isLoading: Boolean,
    isUpdatingMetadata: Boolean,
    onPlay: (ConvertedVideoItem) -> Unit,
    onShare: (ConvertedVideoItem) -> Unit,
    onRequestRename: (ConvertedVideoItem) -> Unit,
    onRequestEditMetadata: (ConvertedVideoItem) -> Unit,
    onRequestDelete: (ConvertedVideoItem) -> Unit
) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (isLoading && items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Folder,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Belum ada video di Movies/REUP",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Video hasil konversi akan otomatis muncul di sini dan bisa di-rename, edit metadata, diputar, atau dibagikan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
        if (isUpdatingMetadata) {
            item {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        item {
            Text(
                "Lokasi: Movies/REUP (${items.size} video)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(items, key = { "${it.id}_${it.displayName}" }) { item ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = item.extension.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val sizeStr = if (item.sizeBytes > 0) {
                        Formatter.formatShortFileSize(context, item.sizeBytes)
                    } else {
                        "-"
                    }
                    val durStr = if (item.durationMs > 0) formatDurationMs(item.durationMs) else ""
                    val meta = listOfNotNull(sizeStr, durStr.takeIf { it.isNotBlank() }, item.relativePath.trimEnd('/'))
                        .joinToString(" • ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { onPlay(item) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Putar")
                        }
                        TextButton(onClick = { onRequestRename(item) }) {
                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rename")
                        }
                        TextButton(onClick = { onRequestEditMetadata(item) }) {
                            Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Metadata")
                        }
                        TextButton(onClick = { onShare(item) }) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Bagikan")
                        }
                        TextButton(
                            onClick = { onRequestDelete(item) },
                            colors = ButtonDefaults.textButtonColors().copy(
                                contentColor = MaterialTheme.colorScheme.error,
                                disabledContentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Hapus")
                        }
                    }
                }
            }
        }
                }
            }
        }
    }
}

@Composable
private fun RenameVideoDialog(
    currentDisplayName: String,
    extension: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(currentDisplayName) {
        mutableStateOf(MediaStorageHelper.sanitizeFileName(currentDisplayName))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Video") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Nama baru") },
                    suffix = { Text(".${extension.ifBlank { "mp4" }}") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank()
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun EditHistoryMetadataDialog(
    item: ConvertedVideoItem,
    onLoadMetadata: suspend () -> VideoMetadataFields,
    onDismiss: () -> Unit,
    onSave: (VideoMetadataFields, Boolean) -> Unit
) {
    var loading by remember(item.uri) { mutableStateOf(true) }
    var fields by remember(item.uri) { mutableStateOf(VideoMetadataFields()) }

    LaunchedEffect(item.uri) {
        loading = true
        fields = onLoadMetadata()
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Edit Metadata Video")
                Text(
                    item.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            if (loading) {
                Row(
                    modifier = Modifier.padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Text("Membaca metadata...")
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MetadataFieldsForm(
                        fields = fields,
                        enabled = true,
                        onValueChange = { fields = it }
                    )
                    OutlinedButton(
                        onClick = { onSave(VideoMetadataFields(), true) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Hapus Semua Metadata")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(fields, fields.isAllBlank()) },
                enabled = !loading
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

private fun formatDurationMs(durationMs: Long): String {
    if (durationMs <= 0L) return "00:00"
    val totalSec = durationMs / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val hrs = mins / 60L
    return if (hrs > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hrs, mins % 60L, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

private fun launchPlayIntent(context: Context, uri: Uri, mimeType: String) {
    val intent = MediaStorageHelper.buildPlayIntent(uri, mimeType)
    try {
        context.startActivity(Intent.createChooser(intent, "Putar video"))
    } catch (_: Exception) {
    }
}

private fun launchShareIntent(context: Context, uri: Uri, title: String, mimeType: String) {
    val intent = MediaStorageHelper.buildShareIntent(uri, title, mimeType)
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}
