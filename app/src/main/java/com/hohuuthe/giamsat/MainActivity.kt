package com.hohuuthe.giamsat

import android.Manifest
import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import org.webrtc.SurfaceViewRenderer

private const val DEFAULT_SIGNALING = "https://congviec.huuthe87.workers.dev"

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
    val owner = LocalLifecycleOwner.current
    val viewerRtc = remember { RtcSession(context.applicationContext) }
    val stationRtc = StationRuntime.session
    val stationActive = stationRtc?.active == true
    val stationStarting = StationRuntime.starting
    var mode by remember { mutableStateOf("home") }
    var pendingCode by remember { mutableStateOf(RoomCode.generate()) }
    var viewerCode by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }
    var server by remember {
        mutableStateOf(context.getSharedPreferences("signaling", Context.MODE_PRIVATE)
            .getString("server", DEFAULT_SIGNALING)
            ?.takeUnless { it.contains("YOUR-WORKER") } ?: DEFAULT_SIGNALING)
    }
    var cameraGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.CAMERA)) }
    var micGranted by remember { mutableStateOf(hasPermission(context, Manifest.permission.RECORD_AUDIO)) }
    var notificationsGranted by remember {
        mutableStateOf(Build.VERSION.SDK_INT < 33 || hasPermission(context, Manifest.permission.POST_NOTIFICATIONS))
    }
    var useMicrophone by remember { mutableStateOf(false) }
    var autoDownload by remember { mutableStateOf(UpdateScheduler.isAutoDownloadEnabled(context)) }
    var updateStatus by remember { mutableStateOf("Chưa kiểm tra bản cập nhật") }
    var screenStatus by remember { mutableStateOf("") }
    var serverStatus by remember { mutableStateOf("Chưa kiểm tra máy chủ") }
    val currentToken = if (stationActive) StationRuntime.token else pendingCode

    val requestCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        cameraGranted = it
    }
    val requestMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        micGranted = it
        useMicrophone = it
    }
    val requestNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsGranted = it
    }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let { viewerCode = it.trim() }
    }
    val screenConsentRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            context.getSharedPreferences("signaling", Context.MODE_PRIVATE).edit()
                .putString("server", server.trim()).apply()
            screenStatus = "Quyền chia sẻ màn hình đã được chấp thuận cho phiên này"
            StationRuntime.requestStart(
                context, server.trim(), currentToken, false, result.data
            )
        } else {
            screenStatus = "Đã hủy chia sẻ màn hình"
        }
    }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            // The viewer stops when it leaves the foreground; only an explicitly
            // started camera Foreground Service may keep the Station streaming.
            if (event == Lifecycle.Event.ON_STOP) viewerRtc.stop()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); viewerRtc.dispose() }
    }

    val activeRtc: RtcSession? = if (mode == "station") stationRtc else viewerRtc
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("HomeGuard AI", style = MaterialTheme.typography.headlineMedium)
        Text("GIAMSAT 0.3.1 • Theo dõi minh bạch, có thông báo đang giám sát",
            style = MaterialTheme.typography.bodySmall)
        if (stationActive) {
            Text("ĐANG CHIA SẺ CAMERA/MÀN HÌNH - thông báo Android luôn có nút DỪNG",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.titleMedium)
        }

        if (mode == "home") {
            Text("Chọn vai trò cho điện thoại")
            Button(onClick = { mode = "station" }, Modifier.fillMaxWidth()) {
                Text(if (stationActive) "Quản lý Camera Station đang hoạt động" else "Điện thoại cũ • Camera Station")
            }
            OutlinedButton(onClick = { mode = "viewer" }, Modifier.fillMaxWidth()) {
                Text("Điện thoại điều khiển • Controller")
            }
            Text("Điện thoại cũ chỉ phát camera khi bạn tự cho phép. Có thể để ứng dụng ở nền sau khi bắt đầu, nhưng phiên giám sát luôn có thông báo và nút dừng.",
                style = MaterialTheme.typography.bodyMedium)
        } else {
            OutlinedTextField(
                value = server, onValueChange = { server = it },
                label = { Text("Cloudflare signaling HTTPS") }, singleLine = true,
                enabled = !stationActive && !viewerRtc.active,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Máy chủ: " + server.trim(), style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                serverStatus = "Đang kiểm tra máy chủ..."
                ServerHealth.check(server.trim()) { message ->
                    (context as ComponentActivity).runOnUiThread { serverStatus = message }
                }
            }) { Text("Kiểm tra máy chủ Cloudflare") }
            Text(serverStatus, style = MaterialTheme.typography.bodySmall)

            if (mode == "station") {
                Text("Camera Station / Chia sẻ màn hình", style = MaterialTheme.typography.titleLarge)
                Text("Mã ghép nối chỉ dùng cho phiên giám sát này. Bật camera trước khi điện thoại điều khiển quét QR.")
                Text(currentToken, style = MaterialTheme.typography.titleMedium)
                val qr = remember(currentToken) { RoomCode.qrBitmap(currentToken) }
                Image(qr.asImageBitmap(), contentDescription = "QR ghép nối riêng tư",
                    modifier = Modifier.size(190.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(ClipData.newPlainText("Mã GIAMSAT", currentToken))
                    }) { Text("Sao chép mã") }
                    OutlinedButton(onClick = { pendingCode = RoomCode.generate() },
                        enabled = !stationActive && !stationStarting) { Text("Tạo mã mới") }
                }

                if (!cameraGranted) {
                    Button(onClick = { requestCamera.launch(Manifest.permission.CAMERA) }) {
                        Text("Cấp quyền camera")
                    }
                }
                if (Build.VERSION.SDK_INT >= 33 && !notificationsGranted) {
                    Button(onClick = {
                        requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }) { Text("Cho phép thông báo đang giám sát") }
                }

                if (!stationActive) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Sử dụng micro trong phiên", modifier = Modifier.weight(1f))
                        Switch(checked = useMicrophone, enabled = !stationStarting,
                            onCheckedChange = {
                                if (!it) useMicrophone = false
                                else if (micGranted) useMicrophone = true
                                else requestMic.launch(Manifest.permission.RECORD_AUDIO)
                            })
                    }
                    Text("Micro mặc định TẮT. Chỉ bắt đầu sau khi chủ máy cũ cho phép và khởi động phiên.",
                        style = MaterialTheme.typography.bodySmall)
                    Button(
                        enabled = cameraGranted && notificationsGranted && !stationStarting &&
                            server.trim().startsWith("https://"),
                        onClick = {
                            context.getSharedPreferences("signaling", Context.MODE_PRIVATE).edit()
                                .putString("server", server.trim()).apply()
                            StationRuntime.requestStart(context, server.trim(), currentToken, useMicrophone)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (stationStarting) "Đang bật phiên..." else "BẮT ĐẦU CHIA SẺ CAMERA") }
                    OutlinedButton(
                        enabled = notificationsGranted && !stationStarting &&
                            server.trim().startsWith("https://"),
                        onClick = {
                            val mediaProjection = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE)
                                as MediaProjectionManager
                            screenConsentRequest.launch(mediaProjection.createScreenCaptureIntent())
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("CHIA SẺ MÀN HÌNH (cần xác nhận mỗi lần)") }
                    Text("Android sẽ hiện hộp thoại để bạn chọn và cho phép chia sẻ màn hình. Không thể chia sẻ bí mật.",
                        style = MaterialTheme.typography.bodySmall)
                    if (screenStatus.isNotBlank()) Text(screenStatus,
                        style = MaterialTheme.typography.bodySmall)
                } else {
                    Text("Chế độ: " + if (stationRtc?.sharingScreen == true) "CHIA SẺ MÀN HÌNH" else "CAMERA")
                    Text("Micro: " + if (stationRtc?.audioEnabled == true) "ĐANG BẬT" else "TẮT")
                    if (stationRtc?.sharingScreen != true) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Cho phép người xem chuyển camera", modifier = Modifier.weight(1f))
                            Switch(
                                checked = stationRtc?.remoteSwitchAllowed ?: false,
                                onCheckedChange = { stationRtc?.setRemoteCameraSwitchAllowed(it) }
                            )
                        }
                        OutlinedButton(onClick = { stationRtc?.switchCamera() }) {
                            Text("Đổi camera trước / sau trên máy cũ")
                        }
                    } else {
                        Text("Đang chia sẻ màn hình theo quyền MediaProjection của Android.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Button(
                        onClick = {
                            StationRuntime.requestStop(context)
                            pendingCode = RoomCode.generate()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("DỪNG CHIA SẺ NGAY") }
                }
                if (StationRuntime.error.isNotBlank()) {
                    Text(StationRuntime.error, color = MaterialTheme.colorScheme.error)
                }
            } else {
                Text("Controller - xem trực tiếp", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = viewerCode, onValueChange = { viewerCode = it.trim() },
                    label = { Text("Mã ghép nối 22 ký tự") }, singleLine = true,
                    enabled = !viewerRtc.active, modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(onClick = {
                    scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt("Quét mã QR từ điện thoại cũ").setBeepEnabled(false))
                }, enabled = !viewerRtc.active) { Text("Quét mã QR") }
                if (!viewerRtc.active) {
                    Button(enabled = RoomCode.valid(viewerCode) && server.startsWith("https://"),
                        onClick = {
                            context.getSharedPreferences("signaling", Context.MODE_PRIVATE).edit()
                                .putString("server", server.trim()).apply()
                            viewerRtc.start(server.trim(), viewerCode, "viewer")
                        }, modifier = Modifier.fillMaxWidth()
                    ) { Text("XEM CAMERA TRỰC TIẾP") }
                } else {
                    Button(onClick = { viewerRtc.stop() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Ngắt kết nối xem camera")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Phát âm thanh", modifier = Modifier.weight(1f))
                        Switch(checked = viewerRtc.speakerEnabled,
                            onCheckedChange = { viewerRtc.changeSpeakerOutput(it) })
                    }
                    Text("Pin camera: " + if (viewerRtc.remoteBattery < 0) "Đang chờ..." else (viewerRtc.remoteBattery.toString() + "%"))
                    Text("Kiểu hình ảnh: " + if (viewerRtc.sharingScreen) "Màn hình" else "Camera")
                    Text("Micro thiết bị cũ: " + if (viewerRtc.audioEnabled) "đang chia sẻ" else "tắt")
                    Button(
                        enabled = viewerRtc.remoteSwitchAllowed && !viewerRtc.sharingScreen,
                        onClick = { viewerRtc.requestCameraSwitch() }
                    ) { Text("Yêu cầu đổi camera từ xa") }
                    Text("Chủ điện thoại cũ phải bật 'Cho phép người xem chuyển camera' trong phiên này.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }

            if (activeRtc?.active == true) {
                WebRtcPreview(activeRtc, mode == "station")
                OutlinedButton(onClick = { activeRtc.saveSnapshot() }) {
                    Text("Chụp ảnh khung hình đang xem")
                }
                HorizontalDivider()
                Text("Tin nhắn giữa hai điện thoại", style = MaterialTheme.typography.titleMedium)
                for (line in activeRtc.chatHistory.takeLast(8)) {
                    Text(line, style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(value = messageInput, onValueChange = { messageInput = it.take(500) },
                    label = { Text("Nhập tin nhắn tối đa 500 ký tự") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    if (activeRtc.sendMessage(messageInput)) messageInput = ""
                }, enabled = messageInput.isNotBlank()) { Text("Gửi tin nhắn") }
            }
            Text("Trạng thái: " + (activeRtc?.status ?: "Chưa bắt đầu"),
                style = MaterialTheme.typography.bodyMedium)
            if (mode == "station" && stationActive) {
                Text("Có thể chuyển ứng dụng sang nền sau khi bật phiên. Foreground Service giữ phiên đã cho phép; thông báo hệ thống luôn có nút DỪNG.",
                    style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { if (mode == "viewer") viewerRtc.stop(); mode = "home" }) {
                Text("Quay lại màn hình chính")
            }
        }
        HorizontalDivider()
        Text("Cập nhật ứng dụng", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Tự tải APK mới từ GitHub Releases", modifier = Modifier.weight(1f))
            Switch(checked = autoDownload, onCheckedChange = {
                autoDownload = it
                UpdateScheduler.setAutoDownloadEnabled(context, it)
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
        }) { Text("Kiểm tra phiên bản mới") }
        Text(updateStatus, style = MaterialTheme.typography.bodySmall)
        Text("Android yêu cầu xác nhận khi cài APK. Chỉ sử dụng bản phát hành đã ký và tin cậy.",
            style = MaterialTheme.typography.bodySmall)
    }
}

private fun hasPermission(context: Context, permission: String): Boolean {
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}

@Composable
private fun WebRtcPreview(session: RtcSession, local: Boolean) {
    AndroidView(
        factory = { context ->
            SurfaceViewRenderer(context).also {
                it.init(session.egl.eglBaseContext, null)
                it.setEnableHardwareScaler(true)
                it.setMirror(local && session.frontFacing)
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
