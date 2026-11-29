package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.entity.AppSettingsEntity
import com.example.domain.BarcodeLookupState
import com.example.domain.OpenFoodFactsMatch
import com.example.ui.components.ProductThumbnail
import com.example.ui.theme.BorderSilver
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.InkBlack
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.StatusSafe
import com.example.ui.theme.StatusWarning
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode

@Composable
fun ScannerScreen(
    settings: AppSettingsEntity,
    lookupState: BarcodeLookupState,
    onLookupBarcode: (String) -> Unit,
    onResetLookup: () -> Unit,
    onToggleContinuousScan: (Boolean) -> Unit,
    onOpenLocalProduct: (String) -> Unit,
    onConfirmOnlineMatch: (OpenFoodFactsMatch) -> Unit,
    onAddManualProduct: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDeniedExplicitly by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) permissionDeniedExplicitly = true
    }

    var torchEnabled by remember { mutableStateOf(false) }
    var manualBarcode by remember { mutableStateOf("") }
    var lastDetectedCode by remember { mutableStateOf<String?>(null) }
    var lastDetectedTime by remember { mutableLongStateOf(0L) }
    var duplicateNotice by remember { mutableStateOf<String?>(null) }

    val cameraController = remember {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        }
    }

    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_ITF,
                Barcode.FORMAT_QR_CODE
            )
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(hasCameraPermission, lifecycleOwner, settings.continuousScanEnabled) {
        if (hasCameraPermission) {
            val mainExecutor = ContextCompat.getMainExecutor(context)
            cameraController.setImageAnalysisAnalyzer(
                mainExecutor,
                MlKitAnalyzer(
                    listOf(barcodeScanner),
                    CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                    mainExecutor
                ) { result ->
                    val detected = result?.getValue(barcodeScanner)?.firstOrNull()?.rawValue?.trim()
                    if (!detected.isNullOrEmpty()) {
                        val now = System.currentTimeMillis()
                        val isDuplicateCooldown = detected == lastDetectedCode && (now - lastDetectedTime) < 2800L
                        if (!isDuplicateCooldown) {
                            if (detected == lastDetectedCode) {
                                duplicateNotice = "Duplicate scan detected: $detected"
                            } else {
                                duplicateNotice = null
                            }
                            if (settings.continuousScanEnabled || lookupState is BarcodeLookupState.Idle) {
                                lastDetectedCode = detected
                                lastDetectedTime = now
                                manualBarcode = detected
                                triggerFeedback(context, settings.scannerBeepEnabled, settings.scannerVibrationEnabled)
                                onLookupBarcode(detected)
                            }
                        }
                    }
                }
            )
            runCatching { cameraController.bindToLifecycle(lifecycleOwner) }
        }
        onDispose {
            cameraController.clearImageAnalysisAnalyzer()
            cameraController.unbind()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Barcode Scanner", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "EAN-13, EAN-8, UPC-A/E, Code 128/39, ITF",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (hasCameraPermission) {
                FilledTonalIconButton(
                    onClick = {
                        torchEnabled = !torchEnabled
                        cameraController.enableTorch(torchEnabled)
                    },
                    modifier = Modifier.testTag("scanner_torch_button")
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                        contentDescription = "Toggle flashlight"
                    )
                }
            }
        }

        // Camera Viewport or Permission Card
        if (hasCameraPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(InkBlack)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            controller = cameraController
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
                // Scanning reticle
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = 230.dp, height = 120.dp)
                        .border(2.dp, StatusSafe.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
                )
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = if (settings.continuousScanEnabled) "Continuous Scan Active" else "Align barcode inside frame",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        } else {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, BorderSilver)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = if (permissionDeniedExplicitly) {
                            "Camera permission was denied"
                        } else {
                            "Camera access for live barcode scanning"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Allow camera access to scan product barcodes with the rear camera, or type any barcode manually below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.testTag("scanner_grant_permission_button")
                    ) {
                        Text("Enable Rear Camera")
                    }
                }
            }
        }

        // Continuous Scan Toggle
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, BorderSilver)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Continuous Scanning Mode", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Automatically search each newly scanned barcode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.continuousScanEnabled,
                    onCheckedChange = onToggleContinuousScan
                )
            }
        }

        if (duplicateNotice != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StatusWarning.copy(alpha = 0.14f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = StatusWarning)
                    Text(duplicateNotice!!, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Manual Barcode Entry
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = manualBarcode,
                onValueChange = { manualBarcode = it },
                label = { Text("Enter barcode manually") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("scanner_manual_barcode_input")
            )
            Button(
                onClick = { onLookupBarcode(manualBarcode) },
                enabled = manualBarcode.isNotBlank(),
                modifier = Modifier
                    .height(56.dp)
                    .testTag("scanner_manual_search_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("Search")
            }
        }

        // Lookup Result / Confirmation Screen
        when (lookupState) {
            BarcodeLookupState.Idle -> Unit
            is BarcodeLookupState.Loading -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSilver)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text("Searching local catalog & Open Food Facts for ${lookupState.barcode}...")
                    }
                }
            }

            is BarcodeLookupState.FoundLocal -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, EmeraldPrimary)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldPrimary)
                            Text("Already in Inventory", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(lookupState.productName, style = MaterialTheme.typography.titleLarge)
                        Text("Barcode: ${lookupState.barcode}", style = MonoCodeStyle)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onOpenLocalProduct(lookupState.productId) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Open & Add Batch")
                            }
                            TextButton(onClick = onResetLookup) {
                                Text("Scan Another")
                            }
                        }
                    }
                }
            }

            is BarcodeLookupState.FoundOnline -> {
                val match = lookupState.match
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, EmeraldPrimary)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Confirm Open Food Facts Product",
                            style = MaterialTheme.typography.labelLarge,
                            color = EmeraldPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ProductThumbnail(
                                imageData = match.downloadedImageBytes,
                                productName = match.name,
                                modifier = Modifier.size(72.dp)
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(match.name, style = MaterialTheme.typography.titleMedium)
                                if (match.brand.isNotBlank()) {
                                    Text("Brand: ${match.brand}", style = MaterialTheme.typography.bodySmall)
                                }
                                Text("Category: ${match.category}", style = MaterialTheme.typography.bodySmall)
                                if (match.quantityText.isNotBlank()) {
                                    Text("Package: ${match.quantityText}", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(match.barcode, style = MonoCodeStyle)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onConfirmOnlineMatch(match) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scanner_confirm_online_button")
                            ) {
                                Text("Confirm & Add Details")
                            }
                            OutlinedButton(onClick = onResetLookup) {
                                Text("Discard")
                            }
                        }
                    }
                }
            }

            is BarcodeLookupState.NotFound -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, BorderSilver)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Product not found. Add product manually.",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.testTag("scanner_not_found_message")
                        )
                        Text(
                            text = if (lookupState.offline) {
                                "You appear to be offline and barcode ${lookupState.barcode} is not in your local catalog yet."
                            } else {
                                "No verified Open Food Facts record was found for barcode ${lookupState.barcode}."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onAddManualProduct(lookupState.barcode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scanner_add_manual_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Manually")
                            }
                            TextButton(onClick = onResetLookup) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun triggerFeedback(context: Context, beep: Boolean, vibrate: Boolean) {
    if (beep) {
        runCatching {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75).startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        }
    }
    if (vibrate) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(80L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(80L, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(80L)
                }
            }
        }
    }
}
