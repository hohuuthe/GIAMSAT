package com.hohuuthe.giamsat

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.webrtc.SurfaceViewRenderer

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateScheduler.schedule(this)
        setContent { MaterialTheme { HomeGuardScreen() } }
    }
}

@Composable
private fun HomeGuardScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val rtc = remember { RtcSession(context.applicationContext) }
    var mode by remember { mutableStateOf("home") }
    var server by remember {
        mutableStateOf(context.getSharedPreferences("signaling", 0)
            .getString("server", "https://congviec.huuthe87.workers.dev")?.takeUnless { it.contains("YOUR-WORKER") } ?: "https://congviec.huuthe87.workers.dev")
    }
    val stationCode = remember { RoomCode.generate() }
    var viewerCode by remember { mutableStateOf("") }
    var updateStatus by remember { mutableStateOf("Chưa kiểm tra bản cập nhật") }
    var autoDownload by remember { mutableStateOf(UpdateScheduler.isAutoDownloadEnabled(context)) }
    var cameraGranted by remember {
        mutableStateOf(androidx.core.content.ContextCompat.checkSelfPermission(
            context, Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        cameraGranted = it
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val scan = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { viewerCode = it.trim() }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            // Explicitly stop sharing when the application becomes non-visible.
            if (event == Lifecycle.Event.ON_STOP) rtc.stop()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer); rtc.dispose() }
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("HomeGuard AI", style = MaterialTheme.typography.headlineMedium)
        Text("Thử nghiệm 0.2.1 • WebRTC chỉ chạy khi mở ứng dụng", style = MaterialTheme.typography.bodySmall)
        if (mode == "home") {
            Text("Chọn vai trò cho điện thoại này")
            Button(onClick = { mode = "station" }, modifier = Modifier.fillMaxWidth()) {
                Text("Điện thoại cũ • Camera Station")
            }
            OutlinedButton(onClick = { mode = "viewer" }, modifier = Modifier.fillMaxWidth()) {
                Text("Điện thoại chính • Controller")
            }
        } else {
            OutlinedTextField(
                value = server,
                onValueChange = { server = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Máy chủ signaling HTTPS") },
                singleLine = true
            )
            Text("Nhập địa chỉ Cloudflare Worker đã triển khai trên cả hai máy.",
                style = MaterialTheme.typography.bodySmall)
            if (mode == "station") {
                Text("Mã ghép nối phiên này (bí mật, chỉ chia sẻ cho thiết bị của bạn)")
                Text(stationCode, style = MaterialTheme.typography.titleMedium)
                val qrBitmap = remember(stationCode) { RoomCode.qrBitmap(stationCode) }
                Image(qrBitmap.asImageBitmap(), contentDescription = "QR ghép nối camera",
                    modifier = Modifier.size(180.dp))
                if (!cameraGranted) {
                    Button(onClick = { cameraPermission.launch(Manifest.permission.CAMERA) }) {
                        Text("Cho phép camera")
                    }
                }
                Text("Camera chỉ ghi hình khi bạn bấm Bắt đầu. Dừng khi đóng ứng dụng.")
            } else {
                OutlinedTextField(value = viewerCode, onValueChange = { viewerCode = it.trim() },
                    label = { Text("Mã ghép nối 22 ký tự") }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true)
                OutlinedButton(onClick = {
                    scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt("Quét mã QR trên Camera Station").setBeepEnabled(false))
                }) { Text("Quét mã QR ghép nối") }
                Text("Chỉ một điện thoại xem được trong mỗi phiên. Không lưu mật khẩu phiên.")
            }
            if (!rtc.active) {
                Button(
                    enabled = if (mode == "station") cameraGranted else RoomCode.valid(viewerCode),
                    onClick = {
                        context.getSharedPreferences("signaling", 0).edit()
                            .putString("server", server).apply()
                        rtc.start(server, if (mode == "station") stationCode else viewerCode,
                            if (mode == "station") "station" else "viewer")
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (mode == "station") "Bắt đầu chia sẻ camera" else "Xem camera trực tiếp") }
            } else {
                Button(onClick = { rtc.stop() }, modifier = Modifier.fillMaxWidth()) {
                    Text("DỪNG phiên giám sát")
                }
                WebRtcPreview(rtc, mode == "station")
            }
            Text("Trạng thái: " + rtc.status)
            TextButton(onClick = { rtc.stop(); mode = "home" }) { Text("Quay về chọn chế độ") }
        }
        HorizontalDivider()
        Text("Cập nhật ứng dụng", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tự tải APK mới", modifier = Modifier.weight(1f))
            Switch(checked = autoDownload, onCheckedChange = {
                autoDownload = it
                UpdateScheduler.setAutoDownloadEnabled(context, it)
                if (it && Build.VERSION.SDK_INT >= 33)
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
        }
        OutlinedButton(onClick = {
            updateStatus = "Đang kiểm tra..."
            UpdateChecker.check(context) { result ->
                (context as ComponentActivity).runOnUiThread {
                    updateStatus = result.message
                    if (result.apkUrl != null) UpdateChecker.openRelease(context, result.apkUrl)
                }
            }
        }) { Text("Kiểm tra cập nhật từ GitHub Releases") }
        Text(updateStatus, style = MaterialTheme.typography.bodySmall)
        Text("Android luôn yêu cầu xác nhận trước khi cài APK. Không cập nhật bí mật.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun WebRtcPreview(session: RtcSession, local: Boolean) {
    AndroidView(
        factory = { context ->
            SurfaceViewRenderer(context).also {
                it.init(session.egl.eglBaseContext, null)
                it.setEnableHardwareScaler(true)
                it.setMirror(local)
                session.attachRenderer(it, local)
            }
        },
        modifier = Modifier.fillMaxWidth().height(280.dp),
        onRelease = { renderer ->
            session.detachRenderer(renderer, local)
            renderer.release()
        }
    )
}
