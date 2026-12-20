package com.example.pjmobile.ui.scan

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.pjmobile.domain.model.Category
import com.example.pjmobile.domain.model.Wallet
import com.example.pjmobile.ui.components.FinMateCard
import java.io.File

@Composable
fun ScanScreen(
    state: ScanUiState,
    wallets: List<Wallet>,
    onCreateCaptureFile: () -> File,
    onCameraPhotoCaptured: (File) -> Unit,
    onGalleryImagePicked: (Uri) -> Unit,
    onRunSampleDemo: () -> Unit,
    onConfirmSave: (amount: Long, category: Category, walletId: String?, note: String, timestampMs: Long) -> Unit,
    onConfirmSaveSplit: (items: List<SplitReceiptItemDraft>, merchantNote: String, walletId: String?, timestampMs: Long) -> Unit,
    onDismissResult: () -> Unit,
    onAddManual: () -> Unit,
    onShowMessage: (String) -> Unit,
    onClearError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var flashEnabled by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            onShowMessage("Bạn vẫn có thể bấm \"Chọn ảnh\" từ thư viện để quét hóa đơn offline.")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onGalleryImagePicked(uri)
    }

    LaunchedEffect(state.errorMessage) {
        val err = state.errorMessage
        if (!err.isNullOrBlank()) {
            onShowMessage(err)
            onClearError()
        }
    }

    fun captureFromCamera() {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            return
        }
        val cap = imageCapture
        if (cap == null) {
            onShowMessage("Camera chưa sẵn sàng — thử bấm \"Chọn ảnh\" từ thư viện.")
            return
        }
        val outFile = onCreateCaptureFile()
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
        cap.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onCameraPhotoCaptured(outFile)
                }

                override fun onError(exception: ImageCaptureException) {
                    runCatching { outFile.delete() }
                    onShowMessage("Lỗi chụp ảnh: ${exception.message ?: "Vui lòng thử lại"}")
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quét hóa đơn OCR",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "CameraX + Google ML Kit v2 · 100% Offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Offline OCR",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // CameraX Live Viewfinder OR Permission Prompt Frame
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF0F172A)),
                contentAlignment = Alignment.Center,
            ) {
                if (hasCameraPermission && cameraError == null) {
                    CameraPreviewBox(
                        lifecycleOwner = lifecycleOwner,
                        onBound = { cam, cap ->
                            boundCamera = cam
                            imageCapture = cap
                        },
                        onError = { msg -> cameraError = msg },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DocumentScanner,
                                contentDescription = null,
                                tint = Color(0xFF2DD4BF),
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = cameraError ?: "Cấp quyền Camera để quét hóa đơn trực tiếp",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Hoặc chọn ảnh hóa đơn có sẵn từ thư viện (không cần quyền Camera).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                        )
                        if (!hasCameraPermission) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Bật Camera")
                            }
                        }
                    }
                }

                // Viewfinder corner brackets overlay
                val bracketColor = Color(0xFF2DD4BF)
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                ) {
                    val len = 30.dp.toPx()
                    val stroke = 3.5.dp.toPx()
                    drawLine(bracketColor, Offset(0f, 0f), Offset(len, 0f), stroke, StrokeCap.Round)
                    drawLine(bracketColor, Offset(0f, 0f), Offset(0f, len), stroke, StrokeCap.Round)
                    drawLine(bracketColor, Offset(size.width, 0f), Offset(size.width - len, 0f), stroke, StrokeCap.Round)
                    drawLine(bracketColor, Offset(size.width, 0f), Offset(size.width, len), stroke, StrokeCap.Round)
                    drawLine(bracketColor, Offset(0f, size.height), Offset(len, size.height), stroke, StrokeCap.Round)
                    drawLine(bracketColor, Offset(0f, size.height), Offset(0f, size.height - len), stroke, StrokeCap.Round)
                    drawLine(bracketColor, Offset(size.width, size.height), Offset(size.width - len, size.height), stroke, StrokeCap.Round)
                    drawLine(bracketColor, Offset(size.width, size.height), Offset(size.width, size.height - len), stroke, StrokeCap.Round)
                }

                // Flash toggle (top-right) when camera is active
                if (hasCameraPermission && boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                    FilledTonalIconButton(
                        onClick = {
                            val next = !flashEnabled
                            flashEnabled = next
                            boundCamera?.cameraControl?.enableTorch(next)
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color.Black.copy(alpha = 0.45f),
                            contentColor = Color.White,
                        ),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                    ) {
                        Icon(
                            imageVector = if (flashEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = "Bật/tắt đèn Flash",
                        )
                    }
                }

                // Scanning progress overlay
                if (state.isScanning) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.62f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = bracketColor)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Đang đọc chữ ML Kit & phân loại AI...",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        // Primary action buttons: Capture + Gallery Photo Picker
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { captureFromCamera() },
                    enabled = !state.isScanning,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chụp hóa đơn")
                }
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    enabled = !state.isScanning,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Chọn ảnh")
                }
            }
        }

        // Quick sample receipt test button (handy for emulator testing / defense backup)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Chưa có hóa đơn giấy bên cạnh?",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Chạy thử mẫu hóa đơn Bách Hóa Xanh (lọc tiền thừa)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(
                        onClick = onRunSampleDemo,
                        enabled = !state.isScanning,
                    ) {
                        Text("Thử ngay", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Pipeline explanation card
        item {
            FinMateCard {
                Text(
                    text = "Quy trình xử lý Offline OCR (3 tầng)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(12.dp))
                PipelineStep(
                    step = "1",
                    title = "Chụp CameraX hoặc Chọn ảnh",
                    description = "Nén JPEG tối đa ~300 KB lưu cục bộ, đồng bộ nền lên private bucket Supabase khi có mạng.",
                )
                Spacer(modifier = Modifier.height(10.dp))
                PipelineStep(
                    step = "2",
                    title = "ML Kit v2 Bundled + ReceiptParser",
                    description = "Đọc chữ offline, ghép dòng 2 cột, lọc bỏ tiền khách đưa/tiền thừa/MST để bóc chuẩn TỔNG CỘNG.",
                )
                Spacer(modifier = Modifier.height(10.dp))
                PipelineStep(
                    step = "3",
                    title = "Module 2 Edge NLP tự gán Danh mục",
                    description = "Đẩy tên cửa hàng & món hàng sang TextCNN / Fallback rồi mở BottomSheet duyệt nhanh.",
                )
            }
        }

        item {
            OutlinedButton(
                onClick = onAddManual,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Nhập giao dịch thủ công ngay")
            }
        }
    }

    state.pendingResult?.let { scanResult ->
        ReceiptConfirmSheet(
            result = scanResult,
            wallets = wallets,
            isSaving = state.isSaving,
            onDismiss = onDismissResult,
            onConfirmSave = onConfirmSave,
            onConfirmSaveSplit = onConfirmSaveSplit,
        )
    }
}

@Composable
private fun CameraPreviewBox(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onBound: (Camera, ImageCapture) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var cameraProvider: ProcessCameraProvider? = null

        val listener = Runnable {
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                val selector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        onError("Thiết bị không có camera khả dụng — hãy dùng nút Chọn ảnh.")
                        return@Runnable
                    }
                }
                provider.unbindAll()
                val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                onBound(camera, capture)
            } catch (e: Exception) {
                onError("Không mở được CameraX (${e.message ?: "dùng Chọn ảnh thay thế"}). ")
            }
        }
        providerFuture.addListener(listener, executor)

        onDispose {
            runCatching { cameraProvider?.unbindAll() }
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}

@Composable
private fun PipelineStep(
    step: String,
    title: String,
    description: String,
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
