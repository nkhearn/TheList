package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.util.Formatters
import com.example.ocr.ExtractionEngine
import com.example.ocr.NanoAvailability
import com.example.ui.theme.RawReceiptTextStyle
import com.example.ui.theme.TabularPriceStyle
import com.example.ui.viewmodel.DraftReceiptItem
import com.example.ui.viewmodel.ReceiptDraft
import com.example.ui.viewmodel.ScanUiState
import java.io.File

@Composable
fun ScanReceiptScreen(
    uiState: ScanUiState,
    nanoAvailability: NanoAvailability,
    nanoDownloadBytes: Long?,
    onDownloadNano: () -> Unit,
    onImageSelected: (Uri) -> Unit,
    onStartManualEntry: () -> Unit,
    onReturnToCapture: () -> Unit,
    onUpdateStoreName: (String) -> Unit,
    onUpdatePurchaseDate: (Long) -> Unit,
    onUpdateTotalInput: (String) -> Unit,
    onSyncTotalWithItems: () -> Unit,
    onUpdateItemFriendlyName: (Long, String) -> Unit,
    onUpdateItemRawText: (Long, String) -> Unit,
    onUpdateItemPrice: (Long, String) -> Unit,
    onAddEmptyItem: () -> Unit,
    onRemoveItem: (Long) -> Unit,
    onSaveReceipt: () -> Unit,
    onBack: () -> Unit
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                onImageSelected(uri)
            }
        }
    )

    val launchPhotoPicker = {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    when (uiState) {
        is ScanUiState.Capture -> {
            CaptureReceiptView(
                nanoAvailability = nanoAvailability,
                nanoDownloadBytes = nanoDownloadBytes,
                onDownloadNano = onDownloadNano,
                onPhotoCaptured = onImageSelected,
                onChoosePhoto = launchPhotoPicker,
                onManualEntry = onStartManualEntry,
                onBack = onBack
            )
        }

        is ScanUiState.Processing -> {
            ProcessingReceiptView(onCancel = onReturnToCapture)
        }

        is ScanUiState.Review -> {
            ReviewReceiptView(
                draft = uiState.draft,
                onBack = onReturnToCapture,
                onUpdateStoreName = onUpdateStoreName,
                onUpdatePurchaseDate = onUpdatePurchaseDate,
                onUpdateTotalInput = onUpdateTotalInput,
                onSyncTotalWithItems = onSyncTotalWithItems,
                onUpdateItemFriendlyName = onUpdateItemFriendlyName,
                onUpdateItemRawText = onUpdateItemRawText,
                onUpdateItemPrice = onUpdateItemPrice,
                onAddEmptyItem = onAddEmptyItem,
                onRemoveItem = onRemoveItem,
                onSave = onSaveReceipt
            )
        }

        is ScanUiState.Error -> {
            ScanErrorView(
                message = uiState.message,
                onRetry = onReturnToCapture,
                onChoosePhoto = launchPhotoPicker,
                onManualEntry = onStartManualEntry,
                onBack = onBack
            )
        }
    }
}

@Composable
private fun CaptureReceiptView(
    nanoAvailability: NanoAvailability,
    nanoDownloadBytes: Long?,
    onDownloadNano: () -> Unit,
    onPhotoCaptured: (Uri) -> Unit,
    onChoosePhoto: () -> Unit,
    onManualEntry: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }
    var captureError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (hasCameraPermission) {
            CameraXPreviewSection(
                nanoAvailability = nanoAvailability,
                nanoDownloadBytes = nanoDownloadBytes,
                onDownloadNano = onDownloadNano,
                onPhotoCaptured = onPhotoCaptured,
                onCaptureError = { captureError = it },
                onChoosePhoto = onChoosePhoto,
                onManualEntry = onManualEntry,
                onBack = onBack,
                errorBanner = captureError
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("scan_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = stringResource(R.string.action_scan_receipt),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 500.dp),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.camera_permission_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.camera_permission_rationale),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("grant_camera_button")
                        ) {
                            Icon(imageVector = Icons.Filled.CameraAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.action_grant_camera))
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        FilledTonalButton(
                            onClick = onChoosePhoto,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("choose_photo_button")
                        ) {
                            Icon(imageVector = Icons.Filled.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.action_import_photo))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = onManualEntry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("manual_entry_button")
                        ) {
                            Icon(imageVector = Icons.Filled.EditNote, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enter Receipt Manually")
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CameraXPreviewSection(
    nanoAvailability: NanoAvailability,
    nanoDownloadBytes: Long?,
    onDownloadNano: () -> Unit,
    onPhotoCaptured: (Uri) -> Unit,
    onCaptureError: (String) -> Unit,
    onChoosePhoto: () -> Unit,
    onManualEntry: () -> Unit,
    onBack: () -> Unit,
    errorBanner: String?
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var torchEnabled by remember { mutableStateOf(false) }
    var isTakingPhoto by remember { mutableStateOf(false) }

    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        }
    }

    DisposableEffect(lifecycleOwner, cameraController) {
        cameraController.bindToLifecycle(lifecycleOwner)
        onDispose {
            cameraController.unbind()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    controller = cameraController
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle scanner framing reticle overlay
        val guideColor = MaterialTheme.colorScheme.primary
        Canvas(modifier = Modifier.fillMaxSize()) {
            val frameWidth = size.width * 0.82f
            val frameHeight = size.height * 0.56f
            val left = (size.width - frameWidth) / 2f
            val top = (size.height - frameHeight) / 2.2f
            val right = left + frameWidth
            val bottom = top + frameHeight
            val cornerLen = 36.dp.toPx()
            val stroke = 3.dp.toPx()

            // Top-left
            drawLine(guideColor, Offset(left, top), Offset(left + cornerLen, top), stroke)
            drawLine(guideColor, Offset(left, top), Offset(left, top + cornerLen), stroke)
            // Top-right
            drawLine(guideColor, Offset(right - cornerLen, top), Offset(right, top), stroke)
            drawLine(guideColor, Offset(right, top), Offset(right, top + cornerLen), stroke)
            // Bottom-left
            drawLine(guideColor, Offset(left, bottom - cornerLen), Offset(left, bottom), stroke)
            drawLine(guideColor, Offset(left, bottom), Offset(left + cornerLen, bottom), stroke)
            // Bottom-right
            drawLine(guideColor, Offset(right - cornerLen, bottom), Offset(right, bottom), stroke)
            drawLine(guideColor, Offset(right, bottom - cornerLen), Offset(right, bottom), stroke)
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("camera_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            val statusLabel = when (nanoAvailability) {
                NanoAvailability.AVAILABLE -> "Gemini Nano Ready"
                NanoAvailability.DOWNLOADABLE -> "Tap to Enable Gemini Nano"
                NanoAvailability.DOWNLOADING -> {
                    val mb = (nanoDownloadBytes ?: 0L) / (1024 * 1024)
                    "Downloading Nano (${mb}MB)"
                }
                NanoAvailability.UNAVAILABLE -> "On-Device OCR Fallback"
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.82f),
                border = BorderStroke(
                    1.dp,
                    if (nanoAvailability == NanoAvailability.AVAILABLE) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    }
                ),
                modifier = if (nanoAvailability == NanoAvailability.DOWNLOADABLE) {
                    Modifier.clickable(onClick = onDownloadNano)
                } else {
                    Modifier
                }
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (nanoAvailability == NanoAvailability.AVAILABLE) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f)
            ) {
                IconButton(
                    onClick = {
                        torchEnabled = !torchEnabled
                        cameraController.enableTorch(torchEnabled)
                    }
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                        contentDescription = "Toggle flash",
                        tint = if (torchEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        // Bottom Capture Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.88f))
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (errorBanner != null) {
                Text(
                    text = errorBanner,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Text(
                text = "Align receipt items and total inside the frame",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onChoosePhoto,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("camera_choose_photo_button"),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Photo")
                }

                // Shutter button
                Surface(
                    onClick = {
                        if (!isTakingPhoto) {
                            isTakingPhoto = true
                            val file = File(context.cacheDir, "receipt_${System.currentTimeMillis()}.jpg")
                            val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()
                            cameraController.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        isTakingPhoto = false
                                        onPhotoCaptured(outputFileResults.savedUri ?: Uri.fromFile(file))
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isTakingPhoto = false
                                        onCaptureError(exception.localizedMessage ?: "Capture failed. Try Choose Photo.")
                                    }
                                }
                            )
                        }
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    border = BorderStroke(3.dp, Color.White),
                    modifier = Modifier
                        .size(72.dp)
                        .testTag("camera_shutter_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isTakingPhoto) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = "Take Receipt Photo",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }

                TextButton(
                    onClick = onManualEntry,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("camera_manual_button")
                ) {
                    Text("Manual")
                }
            }
        }
    }
}

@Composable
private fun ProcessingReceiptView(onCancel: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
            strokeWidth = 4.dp
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "Reading Receipt On-Device",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Extracting store details, items, friendly names, prices, and total privately on your device...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.height(48.dp)
        ) {
            Text("Cancel")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewReceiptView(
    draft: ReceiptDraft,
    onBack: () -> Unit,
    onUpdateStoreName: (String) -> Unit,
    onUpdatePurchaseDate: (Long) -> Unit,
    onUpdateTotalInput: (String) -> Unit,
    onSyncTotalWithItems: () -> Unit,
    onUpdateItemFriendlyName: (Long, String) -> Unit,
    onUpdateItemRawText: (Long, String) -> Unit,
    onUpdateItemPrice: (Long, String) -> Unit,
    onAddEmptyItem: () -> Unit,
    onRemoveItem: (Long) -> Unit,
    onSave: () -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showRawOcr by remember { mutableStateOf(false) }
    val currencySymbol = remember { Formatters.currencySymbol() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Review Extracted Receipt",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("review_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Discard and return"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    if (draft.validationError != null) {
                        Text(
                            text = draft.validationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Button(
                        onClick = onSave,
                        enabled = !draft.isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_receipt_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (draft.isSaving) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(imageVector = Icons.Filled.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.action_save_receipt))
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 14.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Receipt Details",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedTextField(
                                value = draft.storeName,
                                onValueChange = onUpdateStoreName,
                                label = { Text(stringResource(R.string.label_store_name)) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("review_store_input"),
                                shape = RoundedCornerShape(12.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = Formatters.formatDate(draft.purchaseDateMillis),
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.label_purchase_date)) },
                                    trailingIcon = {
                                        IconButton(onClick = { showDatePicker = true }) {
                                            Icon(
                                                imageVector = Icons.Filled.CalendarToday,
                                                contentDescription = "Choose date"
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { showDatePicker = true }
                                        .testTag("review_date_field"),
                                    shape = RoundedCornerShape(12.dp)
                                )

                                OutlinedTextField(
                                    value = draft.totalAmountInput,
                                    onValueChange = onUpdateTotalInput,
                                    label = { Text(stringResource(R.string.label_receipt_total)) },
                                    prefix = { Text(currencySymbol) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("review_total_input"),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }

                            val itemsSum = draft.computedItemsSumCents
                            val enteredTotal = Formatters.parsePriceToCents(draft.totalAmountInput)
                            if (itemsSum > 0L && enteredTotal != itemsSum) {
                                AssistChip(
                                    onClick = onSyncTotalWithItems,
                                    label = {
                                        Text("Use items sum (${Formatters.formatCents(itemsSum)})")
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Extracted Items (${draft.items.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Friendly names pre-filled and remembered per store",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val engineText = when (draft.engineUsed) {
                            ExtractionEngine.GEMINI_NANO -> "Gemini Nano"
                            ExtractionEngine.ON_DEVICE_OCR -> "On-Device OCR"
                            ExtractionEngine.MANUAL -> "Manual"
                        }
                        Surface(
                            color = if (draft.engineUsed == ExtractionEngine.GEMINI_NANO) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text(
                                text = engineText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draft.engineUsed == ExtractionEngine.GEMINI_NANO) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                items(draft.items, key = { it.localId }) { item ->
                    DraftReceiptItemCard(
                        item = item,
                        currencySymbol = currencySymbol,
                        onFriendlyNameChange = { onUpdateItemFriendlyName(item.localId, it) },
                        onRawTextChange = { onUpdateItemRawText(item.localId, it) },
                        onPriceChange = { onUpdateItemPrice(item.localId, it) },
                        onRemove = { onRemoveItem(item.localId) }
                    )
                }

                item {
                    OutlinedButton(
                        onClick = onAddEmptyItem,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("review_add_item_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Missing Item")
                    }
                }

                if (draft.rawOcrText.isNotBlank()) {
                    item {
                        TextButton(
                            onClick = { showRawOcr = !showRawOcr },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (showRawOcr) "Hide Raw Extraction Output" else "View Raw Extraction Output")
                        }
                        AnimatedVisibility(visible = showRawOcr) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Text(
                                    text = draft.rawOcrText,
                                    style = RawReceiptTextStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = draft.purchaseDateMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let(onUpdatePurchaseDate)
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun DraftReceiptItemCard(
    item: DraftReceiptItem,
    currencySymbol: String,
    onFriendlyNameChange: (String) -> Unit,
    onRawTextChange: (String) -> Unit,
    onPriceChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("draft_item_card_${item.localId}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                item.isAutoMatched -> MaterialTheme.colorScheme.secondary
                item.isAiSuggested -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                else -> MaterialTheme.colorScheme.outline
            }
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.rawText.isNotBlank()) {
                    Text(
                        text = "Receipt: ${item.rawText}",
                        style = RawReceiptTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        text = "Manual Item",
                        style = RawReceiptTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (item.isAutoMatched || item.isAiSuggested) {
                    Surface(
                        color = if (item.isAutoMatched) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.padding(horizontal = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = if (item.isAutoMatched) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(
                                    if (item.isAutoMatched) R.string.badge_auto_matched
                                    else R.string.badge_nano_inferred
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.isAutoMatched) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.testTag("draft_remove_${item.localId}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Remove line item",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = item.friendlyName,
                    onValueChange = onFriendlyNameChange,
                    label = { Text(stringResource(R.string.label_friendly_name)) },
                    placeholder = { Text("e.g. Organic Bananas") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1.7f)
                        .testTag("draft_friendly_${item.localId}"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = item.priceInput,
                    onValueChange = onPriceChange,
                    label = { Text(stringResource(R.string.label_price)) },
                    prefix = { Text(currencySymbol) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = TabularPriceStyle.copy(fontSize = 15.sp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("draft_price_${item.localId}"),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            if (item.rawText.isBlank()) {
                OutlinedTextField(
                    value = item.rawText,
                    onValueChange = onRawTextChange,
                    label = { Text(stringResource(R.string.label_raw_receipt_text)) },
                    placeholder = { Text("Optional store code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
    }
}

@Composable
private fun ScanErrorView(
    message: String,
    onRetry: () -> Unit,
    onChoosePhoto: () -> Unit,
    onManualEntry: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Could Not Read Receipt",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onRetry,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Try Camera Again")
        }
        Spacer(modifier = Modifier.height(10.dp))
        FilledTonalButton(
            onClick = onChoosePhoto,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Choose Another Photo")
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onManualEntry,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Enter Manually")
        }
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onBack) {
            Text("Cancel")
        }
    }
}
