package com.example.ui.scanner

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.NormalizedCrop
import com.example.core.ScanFilter
import com.example.data.PdfDocumentItem
import com.example.ui.viewmodel.CameraScanUiState
import java.io.File
import java.util.UUID

/**
 * Built-in CameraX fallback scanner for devices where Google Play Services ML Kit
 * Document Scanner is unavailable. Supports multi-page capture, torch, rotate,
 * crop trim, visual enhancement filters, reordering, and temp-file-backed PDF export.
 */
@Composable
fun CameraXScanScreen(
    uiState: CameraScanUiState,
    singleCaptureOnly: Boolean = false,
    getSessionDir: () -> File,
    onPageCaptured: (File) -> Unit,
    onOpenReview: () -> Unit,
    onBackToCamera: () -> Unit,
    onSelectPage: (String) -> Unit,
    onRotateSelected: () -> Unit,
    onFilterSelected: (ScanFilter) -> Unit,
    onCropChanged: (NormalizedCrop) -> Unit,
    onMoveSelected: (Int) -> Unit,
    onRemovePage: (String) -> Unit,
    onOutputNameChanged: (String) -> Unit,
    onSavePdf: () -> Unit,
    onSingleCapturedUri: ((Uri) -> Unit)? = null,
    onPickedGalleryUris: ((List<Uri>) -> Unit)? = null,
    onOpenSaved: (PdfDocumentItem) -> Unit,
    onShareSaved: (PdfDocumentItem) -> Unit,
    onDoneAfterSave: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionDenied = !granted
    }

    val multiGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            onPickedGalleryUris?.invoke(uris)
        }
    }

    val singleGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onSingleCapturedUri?.invoke(uri)
        }
    }

    val openGallery: () -> Unit = {
        val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        if (singleCaptureOnly) {
            singleGalleryLauncher.launch(request)
        } else {
            multiGalleryLauncher.launch(request)
        }
    }

    BackHandler {
        if (uiState.isReviewMode && !singleCaptureOnly) {
            onBackToCamera()
        } else {
            onClose()
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            wasDenied = permissionDenied,
            onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                runCatching { context.startActivity(intent) }
            },
            onPickFromGallery = openGallery,
            onClose = onClose
        )
        return
    }

    if (uiState.isReviewMode && !singleCaptureOnly) {
        CameraScanReviewContent(
            uiState = uiState,
            onBackToCamera = onBackToCamera,
            onSelectPage = onSelectPage,
            onRotateSelected = onRotateSelected,
            onFilterSelected = onFilterSelected,
            onCropChanged = onCropChanged,
            onMoveSelected = onMoveSelected,
            onRemovePage = onRemovePage,
            onOutputNameChanged = onOutputNameChanged,
            onSavePdf = onSavePdf,
            onClose = onClose
        )
    } else {
        CameraLiveCaptureContent(
            capturedCount = uiState.pages.size,
            singleCaptureOnly = singleCaptureOnly,
            getSessionDir = getSessionDir,
            onCaptured = { file ->
                if (singleCaptureOnly && onSingleCapturedUri != null) {
                    onSingleCapturedUri(Uri.fromFile(file))
                } else {
                    onPageCaptured(file)
                }
            },
            onPickFromGallery = openGallery,
            onOpenReview = onOpenReview,
            onClose = onClose
        )
    }

    uiState.savedDocument?.let { saved ->
        SavedPdfDialog(
            document = saved,
            onOpen = onOpenSaved,
            onShare = onShareSaved,
            onDone = onDoneAfterSave
        )
    }
}

@Composable
private fun CameraPermissionGate(
    wasDenied: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickFromGallery: () -> Unit,
    onClose: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .windowInsetsPadding(WindowInsets.statusBars)
                .navigationBarsPadding()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (wasDenied) {
                    stringResource(R.string.camera_permission_denied_body)
                } else {
                    stringResource(R.string.camera_permission_rationale_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = if (wasDenied) onOpenSettings else onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("camera_permission_action")
            ) {
                Text(
                    if (wasDenied) {
                        stringResource(R.string.action_open_settings)
                    } else {
                        stringResource(R.string.action_allow_camera)
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onPickFromGallery,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("camera_permission_gallery_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_gallery))
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onClose,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    }
}

@Composable
private fun CameraLiveCaptureContent(
    capturedCount: Int,
    singleCaptureOnly: Boolean,
    getSessionDir: () -> File,
    onCaptured: (File) -> Unit,
    onPickFromGallery: () -> Unit,
    onOpenReview: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isCapturing by remember { mutableStateOf(false) }
    var flashEnabled by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var captureError by remember { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }

    val previewView = remember { PreviewView(context) }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var providerRef: ProcessCameraProvider? = null
        future.addListener({
            runCatching {
                val provider = future.get()
                providerRef = provider
                val selector = when {
                    runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false) ->
                        CameraSelector.DEFAULT_BACK_CAMERA
                    runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false) ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> null
                }
                if (selector == null) {
                    cameraUnavailable = true
                    imageCapture = null
                    cameraRef = null
                    hasFlash = false
                    return@addListener
                }
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                provider.unbindAll()
                val bound = provider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    capture
                )
                imageCapture = capture
                cameraRef = bound
                hasFlash = bound.cameraInfo.hasFlashUnit()
                flashEnabled = false
                cameraUnavailable = false
                captureError = false
            }.onFailure {
                cameraUnavailable = true
                imageCapture = null
                cameraRef = null
                hasFlash = false
            }
        }, executor)

        onDispose {
            runCatching { providerRef?.unbindAll() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!cameraUnavailable) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Subtle scanner corner guide overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = size.width * 0.1f
                val padY = size.height * 0.18f
                val left = padX
                val right = size.width - padX
                val top = padY
                val bottom = size.height - padY
                val corner = size.minDimension * 0.08f
                val stroke = 4.dp.toPx()
                val c = Color.White.copy(alpha = 0.85f)

                drawLine(c, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
                drawLine(c, Offset(left, top), Offset(left, top + corner), stroke, StrokeCap.Round)
                drawLine(c, Offset(right - corner, top), Offset(right, top), stroke, StrokeCap.Round)
                drawLine(c, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
                drawLine(c, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
                drawLine(c, Offset(left, bottom - corner), Offset(left, bottom), stroke, StrokeCap.Round)
                drawLine(c, Offset(right - corner, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
                drawLine(c, Offset(right, bottom - corner), Offset(right, bottom), stroke, StrokeCap.Round)
            }
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White
                )
            }
            Text(
                text = stringResource(R.string.camerax_fallback_badge),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
            if (hasFlash && !cameraUnavailable) {
                IconButton(
                    onClick = {
                        val next = !flashEnabled
                        val toggled = runCatching {
                            cameraRef?.cameraControl?.enableTorch(next)
                        }.isSuccess
                        if (toggled) {
                            flashEnabled = next
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (flashEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                        contentDescription = stringResource(R.string.cd_toggle_flash),
                        tint = Color.White
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }

        if (cameraUnavailable) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = stringResource(R.string.camera_unavailable_error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onPickFromGallery,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("camera_unavailable_gallery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_gallery))
                    }
                }
            }
        } else if (captureError) {
            Text(
                text = stringResource(R.string.camera_capture_error),
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(16.dp)
            )
        }

        // Bottom shutter bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (!singleCaptureOnly && capturedCount > 0) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable(onClick = onOpenReview),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = capturedCount.toString(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                }
            } else {
                IconButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier.testTag("camera_live_gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = stringResource(R.string.cd_pick_gallery),
                        tint = Color.White
                    )
                }
            }

            // Shutter button
            val shutterEnabled = !isCapturing && !cameraUnavailable && imageCapture != null
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .border(4.dp, if (shutterEnabled) Color.White else Color.Gray, CircleShape)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            !shutterEnabled -> Color.DarkGray
                            isCapturing -> Color.Gray
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
                    .clickable(enabled = shutterEnabled) {
                        val cap = imageCapture ?: return@clickable
                        isCapturing = true
                        captureError = false
                        val outFile = File(getSessionDir(), "page_${UUID.randomUUID()}.jpg")
                        val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                        try {
                            cap.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        isCapturing = false
                                        onCaptured(outFile)
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isCapturing = false
                                        captureError = true
                                    }
                                }
                            )
                        } catch (_: Throwable) {
                            isCapturing = false
                            captureError = true
                        }
                    }
                    .testTag("camera_shutter_button"),
                contentAlignment = Alignment.Center
            ) {
                if (isCapturing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (!singleCaptureOnly && capturedCount > 0) {
                Button(
                    onClick = onOpenReview,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.testTag("camera_review_button")
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_next))
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }
    }
}

@Composable
private fun CameraScanReviewContent(
    uiState: CameraScanUiState,
    onBackToCamera: () -> Unit,
    onSelectPage: (String) -> Unit,
    onRotateSelected: () -> Unit,
    onFilterSelected: (ScanFilter) -> Unit,
    onCropChanged: (NormalizedCrop) -> Unit,
    onMoveSelected: (Int) -> Unit,
    onRemovePage: (String) -> Unit,
    onOutputNameChanged: (String) -> Unit,
    onSavePdf: () -> Unit,
    onClose: () -> Unit
) {
    val selected = uiState.pages.firstOrNull { it.id == uiState.selectedPageId } ?: uiState.pages.firstOrNull()
    var showCropControls by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    Text(
                        text = stringResource(R.string.scan_review_title, uiState.pages.size),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onBackToCamera) {
                        Icon(
                            imageVector = Icons.Filled.AddAPhoto,
                            contentDescription = stringResource(R.string.action_add_page),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = uiState.outputName,
                        onValueChange = onOutputNameChanged,
                        label = { Text(stringResource(R.string.scan_output_name_label)) },
                        suffix = { Text(".pdf") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = onSavePdf,
                        enabled = !uiState.isSaving && uiState.pages.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("camera_save_pdf_button")
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.scan_saving_progress, uiState.saveCurrent, uiState.saveTotal))
                        } else {
                            Text(stringResource(R.string.action_save_pdf))
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selected != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                ) {
                    AsyncUriImage(
                        uriString = selected.uriString,
                        contentDescription = stringResource(R.string.cd_scan_preview),
                        maxSidePx = 900,
                        rotationDegrees = selected.rotationDegrees,
                        filter = selected.filter,
                        crop = selected.crop,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Edit actions row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(onClick = onRotateSelected) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = stringResource(R.string.action_rotate))
                    }
                    IconButton(onClick = { showCropControls = !showCropControls }) {
                        Icon(
                            Icons.Filled.Crop,
                            contentDescription = stringResource(R.string.action_crop),
                            tint = if (showCropControls) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = { onMoveSelected(-1) }) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = stringResource(R.string.action_move_up))
                    }
                    IconButton(onClick = { onMoveSelected(1) }) {
                        Icon(Icons.Filled.ChevronRight, contentDescription = stringResource(R.string.action_move_down))
                    }
                    IconButton(onClick = { onRemovePage(selected.id) }) {
                        Icon(
                            Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Filter chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val filters = listOf(
                        ScanFilter.ORIGINAL to R.string.filter_original,
                        ScanFilter.ENHANCED to R.string.filter_enhanced,
                        ScanFilter.GRAYSCALE to R.string.filter_grayscale,
                        ScanFilter.BLACK_AND_WHITE to R.string.filter_bw
                    )
                    itemsIndexed(filters) { _, (filter, labelRes) ->
                        FilterChip(
                            selected = selected.filter == filter,
                            onClick = { onFilterSelected(filter) },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }

                // Optional trim/crop sliders
                if (showCropControls) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.crop_edges_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(stringResource(R.string.crop_top), style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = selected.crop.top,
                                onValueChange = { onCropChanged(selected.crop.copy(top = it)) },
                                valueRange = 0f..0.4f
                            )
                            Text(stringResource(R.string.crop_bottom), style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = 1f - selected.crop.bottom,
                                onValueChange = { onCropChanged(selected.crop.copy(bottom = 1f - it)) },
                                valueRange = 0f..0.4f
                            )
                            Text(stringResource(R.string.crop_left), style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = selected.crop.left,
                                onValueChange = { onCropChanged(selected.crop.copy(left = it)) },
                                valueRange = 0f..0.4f
                            )
                            Text(stringResource(R.string.crop_right), style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = 1f - selected.crop.right,
                                onValueChange = { onCropChanged(selected.crop.copy(right = 1f - it)) },
                                valueRange = 0f..0.4f
                            )
                        }
                    }
                }
            }

            // Page thumbnails strip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                itemsIndexed(uiState.pages, key = { _, p -> p.id }) { index, page ->
                    val isSelected = page.id == selected?.id
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 82.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectPage(page.id) }
                    ) {
                        AsyncUriImage(
                            uriString = page.uriString,
                            contentDescription = null,
                            maxSidePx = 220,
                            rotationDegrees = page.rotationDegrees,
                            filter = page.filter,
                            crop = page.crop,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}
