package com.ex.reup

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ex.reup.ui.ReupScreen
import com.ex.reup.ui.ReupViewModel
import com.ex.reup.ui.theme.ReupTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }

        setContent {
            ReupTheme {
                val viewModel: ReupViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsState()

                val pickVideoLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.PickVisualMedia()
                ) { uri ->
                    if (uri != null) {
                        viewModel.onVideoSelected(uri)
                    }
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions()
                ) { _ ->
                    viewModel.refreshConvertedVideos()
                }

                val launchVideoPicker = {
                    val neededPermissions = buildList {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (!hasPermission(Manifest.permission.READ_MEDIA_VIDEO)) {
                                add(Manifest.permission.READ_MEDIA_VIDEO)
                            }
                        } else {
                            if (!hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)) {
                                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                            }
                            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                                !hasPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            ) {
                                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }
                        }
                    }
                    if (neededPermissions.isNotEmpty()) {
                        permissionLauncher.launch(neededPermissions.toTypedArray())
                    }
                    pickVideoLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                }

                ReupScreen(
                    uiState = uiState,
                    onPickVideoClick = launchVideoPicker,
                    onSelectOutputFormat = viewModel::setOutputFormat,
                    onSelectCodec = viewModel::setCodec,
                    onSetHardwareAcceleration = viewModel::setHardwareAcceleration,
                    onSelectMetadataMode = viewModel::setMetadataMode,
                    onUpdateCustomMetadata = viewModel::updateCustomMetadata,
                    onFillMetadataFromSource = viewModel::fillMetadataFromSource,
                    onClearCustomMetadata = viewModel::clearCustomMetadata,
                    onToggleFrame = viewModel::setFrameEnabled,
                    onChangeFrameThickness = viewModel::setFrameThickness,
                    onChangeFrameColor = viewModel::setFrameColor,
                    onChangeFrameStyle = viewModel::setFrameStyle,
                    onSetSpeedHundredths = viewModel::setSpeedHundredths,
                    onStepSpeed = viewModel::stepSpeed,
                    onOutputNameChange = viewModel::setOutputName,
                    onStartConversion = {
                        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                            !hasPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        ) {
                            permissionLauncher.launch(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE))
                        } else {
                            viewModel.startConversion()
                        }
                    },
                    onCancelConversion = viewModel::cancelConversion,
                    onResetConversionState = viewModel::resetConversionState,
                    onRefreshHistory = viewModel::refreshConvertedVideos,
                    onRenameHistoryItem = viewModel::renameVideo,
                    onLoadHistoryItemMetadata = viewModel::loadHistoryItemMetadata,
                    onSaveHistoryItemMetadata = viewModel::updateHistoryItemMetadata,
                    onDeleteHistoryItem = viewModel::deleteVideo,
                    onClearMessageBanner = viewModel::clearMessageBanner
                )
            }
        }
    }

    private fun hasPermission(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }
}
