package com.hohuuthe.giamsat

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateScheduler.schedule(this)
        setContent {
            MaterialTheme {
                var mode by remember { mutableStateOf("home") }
                var updateStatus by remember { mutableStateOf("Chưa kiểm tra phiên bản") }
                val context = LocalContext.current
                var cameraGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
                val requestCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { cameraGranted = it }
                val requestNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                var frontCamera by remember { mutableStateOf(false) }
                var autoDownload by remember { mutableStateOf(UpdateScheduler.isAutoDownloadEnabled(context)) }
                Column(Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("HomeGuard AI", style = MaterialTheme.typography.headlineMedium)
                    Text("Bản thử nghiệm 0.1.0 • Chưa hỗ trợ xem camera qua Internet", color = MaterialTheme.colorScheme.error)
                    when (mode) {
                        "home" -> {
                            Button(onClick = { mode = "camera" }, modifier = Modifier.fillMaxWidth()) { Text("Điện thoại cũ: Camera Station") }
                            OutlinedButton(onClick = { mode = "controller" }, modifier = Modifier.fillMaxWidth()) { Text("Điện thoại chính: Controller") }
                            Text("Ứng dụng chỉ sử dụng camera khi bạn mở chế độ Camera Station và cấp quyền. Không thu hình bí mật.")
                        }
                        "camera" -> {
                            Text("Camera Station: Xem trước camera trên chính điện thoại này")
                            if (!cameraGranted) {
                                Button(onClick = { requestCamera.launch(Manifest.permission.CAMERA) }) { Text("Cấp quyền camera") }
                            } else {
                                key(frontCamera) { CameraPreview(frontCamera) }
                                OutlinedButton(onClick = { frontCamera = !frontCamera }) { Text("Đổi camera trước / sau") }
                            }
                            Text("Chưa bật truyền trực tuyến, microphone hoặc chạy nền.")
                        }
                        "controller" -> {
                            Text("Controller")
                            Text("Ghép nối thiết bị và xem trực tiếp WebRTC sẽ được bổ sung ở giai đoạn tiếp theo. Chưa có kết nối giám sát.")
                        }
                    }
                    if (mode != "home") TextButton(onClick = { mode = "home" }) { Text("Quay lại") }
                    HorizontalDivider()
                    Text("Cập nhật ứng dụng", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Tự tải bản APK mới khi phát hiện", modifier = Modifier.weight(1f))
                        Switch(checked = autoDownload, onCheckedChange = {
                            autoDownload = it
                            UpdateScheduler.setAutoDownloadEnabled(context, it)
                            if (it && Build.VERSION.SDK_INT >= 33) requestNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
                        })
                    }
                    Button(onClick = {
                        updateStatus = "Đang kiểm tra..."
                        UpdateChecker.check(context) { result ->
                            runOnUiThread {
                                updateStatus = result.message
                                if (result.apkUrl != null) UpdateChecker.openRelease(context, result.apkUrl)
                            }
                        }
                    }) { Text("Kiểm tra bản cập nhật") }
                    Text(updateStatus)
                    Text("Cài đặt APK mới luôn yêu cầu xác nhận của Android. Không cập nhật âm thầm.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun CameraPreview(front: Boolean) {
    val context = LocalContext.current
    val owner = context as ComponentActivity
    AndroidView(modifier = Modifier.fillMaxWidth().height(330.dp), factory = { ctx ->
        val view = PreviewView(ctx)
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(owner, if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, preview)
            } catch (_: Exception) { /* camera may not be present or accessible */ }
        }, ContextCompat.getMainExecutor(ctx))
        view
    })
    DisposableEffect(front) {
        onDispose {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            if (providerFuture.isDone) runCatching { providerFuture.get().unbindAll() }
        }
    }
}
