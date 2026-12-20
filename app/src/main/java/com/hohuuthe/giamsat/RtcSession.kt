package com.hohuuthe.giamsat

import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.PixelCopy
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.thread
import android.os.BatteryManager
import androidx.compose.runtime.mutableStateListOf
import java.nio.ByteBuffer
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

/** Consent-based video session. A visible Android foreground service owns the Station session. */
class RtcSession(private val context: Context) {
    var status by mutableStateOf("Chưa kết nối")
        private set
    var active by mutableStateOf(false)
        private set
    var role by mutableStateOf("")
        private set
    var audioEnabled by mutableStateOf(false)
        private set
    var sharingScreen by mutableStateOf(false)
        private set
    var speakerEnabled by mutableStateOf(true)
        private set
    var remoteSwitchAllowed by mutableStateOf(false)
        private set
    var frontFacing by mutableStateOf(false)
        private set
    var remoteBattery by mutableStateOf(-1)
        private set
    val chatHistory = mutableStateListOf<String>()

    val egl: EglBase = EglBase.create()
    private val main = Handler(Looper.getMainLooper())
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var socket: SignalingClient? = null
    private var capturer: CameraVideoCapturer? = null
    private var screenCapturer: ScreenCapturerAndroid? = null
    private var helper: SurfaceTextureHelper? = null
    private var source: VideoSource? = null
    private var local: VideoTrack? = null
    private var remote: VideoTrack? = null
    private var micSource: AudioSource? = null
    private var micTrack: AudioTrack? = null
    private var incomingAudio: AudioTrack? = null
    private var dataChannel: DataChannel? = null
    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null
    private val waitingIce = mutableListOf<IceCandidate>()
    private var hasRemoteSdp = false
    private var disposed = false
    private var generation = 0

    companion object {
        @Volatile private var initialized = false
        private fun initFactory(context: Context) {
            synchronized(RtcSession::class.java) {
                if (!initialized) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(context)
                            .createInitializationOptions()
                    )
                    initialized = true
                }
            }
        }
    }

    private fun postStatus(message: String) { main.post { if (!disposed) status = message } }

    fun start(serverUrl: String, token: String, asRole: String, withMicrophone: Boolean = false, screenConsent: Intent? = null) {
        if (active || disposed) return
        if (!RoomCode.valid(token)) { status = "Mã ghép nối không hợp lệ"; return }
        if (!serverUrl.trim().startsWith("https://") && !serverUrl.trim().startsWith("wss://")) {
            status = "Nhập URL máy chủ HTTPS/WSS hợp lệ"; return
        }
        try {
            initFactory(context)
            factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
                .createPeerConnectionFactory()
            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
            )
            val config = PeerConnection.RTCConfiguration(iceServers).apply {
                sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            }
            peer = factory?.createPeerConnection(config, object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                    postStatus("WebRTC: " + (state?.name ?: "UNKNOWN"))
                }
                override fun onIceConnectionReceivingChange(receiving: Boolean) {}
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate != null) {
                        val data = JSONObject()
                            .put("sdpMid", candidate.sdpMid)
                            .put("sdpMLineIndex", candidate.sdpMLineIndex)
                            .put("sdp", candidate.sdp)
                        socket?.send(JSONObject().put("type", "candidate").put("candidate", data))
                    }
                }
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
                override fun onAddStream(stream: MediaStream?) {}
                override fun onRemoveStream(stream: MediaStream?) {}
                override fun onDataChannel(channel: org.webrtc.DataChannel?) {
                    if (channel != null) registerDataChannel(channel)
                }
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) attachRemote(track)
                    if (track is AudioTrack) attachRemoteAudio(track)
                }
                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) attachRemote(track)
                    if (track is AudioTrack) attachRemoteAudio(track)
                }
            })
            if (peer == null) error("Không thể khởi tạo PeerConnection")
            if (asRole == "station") {
                if (screenConsent != null) startScreenCapture(screenConsent) else startCamera()
                if (withMicrophone) startAudio()
                dataChannel = peer?.createDataChannel("giamsat-chat", DataChannel.Init())
                dataChannel?.let { registerDataChannel(it) }
            }
            active = true
            audioEnabled = asRole == "station" && withMicrophone
            role = asRole
            val thisGeneration = ++generation
            socket = SignalingClient({ message ->
                if (active && generation == thisGeneration) handleSignal(message)
            }, { message -> if (active && generation == thisGeneration) postStatus(message) })
            socket?.connect(serverUrl, token, asRole)
            status = "Đang kết nối đến máy chủ..."
        } catch (e: Exception) {
            status = "Không khởi động được: " + (e.message ?: e.javaClass.simpleName)
            stop()
        }
    }

    private fun startCamera() {
        val enumerator = Camera2Enumerator(context)
        val names = enumerator.deviceNames.toList()
        val name = names.firstOrNull { enumerator.isBackFacing(it) } ?: names.firstOrNull()
            ?: error("Không tìm thấy camera")
        val capture = enumerator.createCapturer(name, null)
            ?: error("Không mở được camera")
        capturer = capture
        val cameraSource = factory?.createVideoSource(false) ?: error("Không tạo được video source")
        source = cameraSource
        val surfaceHelper = SurfaceTextureHelper.create("GIAMSAT-Capture", egl.eglBaseContext)
        helper = surfaceHelper
        capture.initialize(surfaceHelper, context, cameraSource.capturerObserver)
        val track = factory?.createVideoTrack("camera-video", cameraSource)
            ?: error("Không tạo được video track")
        local = track
        peer?.addTrack(track, listOf("giamsat-video"))
        localRenderer?.let { track.addSink(it) }
        capture.startCapture(640, 480, 15)
    }

    private fun startScreenCapture(screenConsent: Intent) {
        // The MediaProjection intent must be freshly approved for this exact session.
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                main.post {
                    if (active && role == "station" && sharingScreen) {
                        context.stopService(Intent(context, MonitoringService::class.java))
                    }
                }
            }
        }
        val capture = ScreenCapturerAndroid(screenConsent, callback)
        screenCapturer = capture
        val screenSource = factory?.createVideoSource(true) ?: error("Không tạo được video source cho màn hình")
        source = screenSource
        val surfaceHelper = SurfaceTextureHelper.create("GIAMSAT-Screen", egl.eglBaseContext)
        helper = surfaceHelper
        capture.initialize(surfaceHelper, context, screenSource.capturerObserver)
        val track = factory?.createVideoTrack("screen-video", screenSource)
            ?: error("Không tạo được video track cho màn hình")
        local = track
        peer?.addTrack(track, listOf("giamsat-screen"))
        localRenderer?.let { track.addSink(it) }
        val metrics = context.resources.displayMetrics
        val w = metrics.widthPixels.coerceAtLeast(320)
        val h = metrics.heightPixels.coerceAtLeast(320)
        val scale = (1280f / maxOf(w, h)).coerceAtMost(1f)
        sharingScreen = true
        capture.startCapture((w * scale).toInt().coerceAtLeast(320), (h * scale).toInt().coerceAtLeast(320), 12)
    }

    private fun startAudio() {
        val newSource = factory?.createAudioSource(MediaConstraints())
            ?: error("Không khởi tạo được micro")
        micSource = newSource
        val audio = factory?.createAudioTrack("station-mic", newSource)
            ?: error("Không khởi tạo được luồng micro")
        micTrack = audio
        peer?.addTrack(audio, listOf("giamsat-audio"))
    }

    private fun attachRemoteAudio(track: AudioTrack) {
        main.post {
            if (disposed || !active) return@post
            incomingAudio = track
            track.setEnabled(speakerEnabled)
        }
    }

    fun changeSpeakerOutput(enabled: Boolean) {
        if (role != "viewer") return
        speakerEnabled = enabled
        incomingAudio?.setEnabled(enabled)
    }

    private fun registerDataChannel(channel: DataChannel) {
        dataChannel = channel
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() {
                if (channel.state() == DataChannel.State.OPEN && role == "station") {
                    sendStationStatus()
                }
            }
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (buffer.binary) return
                val data = ByteArray(buffer.data.remaining())
                buffer.data.get(data)
                val json = try { JSONObject(String(data, Charsets.UTF_8)) } catch (_: Exception) { return }
                main.post { if (active && !disposed) handleDataMessage(json) }
            }
        })
    }

    private fun handleDataMessage(json: JSONObject) {
        when (json.optString("type")) {
            "chat" -> {
                val text = json.optString("text").take(500)
                if (text.isNotBlank()) {
                    chatHistory.add("Thiết bị kia: " + text)
                    if (chatHistory.size > 50) chatHistory.removeAt(0)
                }
            }
            "station-status" -> if (role == "viewer") {
                sharingScreen = json.optBoolean("screenSharing", false)
                remoteBattery = json.optInt("battery", -1)
                remoteSwitchAllowed = json.optBoolean("remoteSwitchAllowed", false)
                frontFacing = json.optBoolean("frontFacing", false)
                audioEnabled = json.optBoolean("microphone", false)
            }
            "switch-camera" -> if (role == "station" && remoteSwitchAllowed) switchCamera()
        }
    }

    private fun sendData(json: JSONObject): Boolean {
        val open = dataChannel?.takeIf { it.state() == DataChannel.State.OPEN } ?: return false
        return open.send(DataChannel.Buffer(ByteBuffer.wrap(json.toString().toByteArray(Charsets.UTF_8)), false))
    }

    fun sendMessage(value: String): Boolean {
        val text = value.trim().take(500)
        if (text.isEmpty()) return false
        if (!sendData(JSONObject().put("type", "chat").put("text", text))) {
            status = "Tin nhắn chưa gửi: WebRTC chưa kết nối"
            return false
        }
        chatHistory.add("Tôi: " + text)
        if (chatHistory.size > 50) chatHistory.removeAt(0)
        return true
    }

    fun requestCameraSwitch(): Boolean {
        if (role != "viewer" || !remoteSwitchAllowed) return false
        return sendData(JSONObject().put("type", "switch-camera"))
    }

    /** A local button captures only the currently displayed frame. Never remote-triggered. */
    fun saveSnapshot() {
        val renderer = if (role == "station") localRenderer else remoteRenderer
        if (renderer == null || renderer.width < 2 || renderer.height < 2) {
            status = "Chưa có khung hình để chụp"
            return
        }
        val bitmap = Bitmap.createBitmap(renderer.width, renderer.height, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(renderer, bitmap, { result ->
                if (result != PixelCopy.SUCCESS) {
                    bitmap.recycle()
                    status = "Không lấy được khung hình: " + result
                } else {
                    thread(name = "GIAMSAT-save-snapshot") {
                        val resultText = try {
                            val fileName = "HomeGuardAI-" + System.currentTimeMillis() + ".jpg"
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                val values = ContentValues().apply {
                                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/HomeGuardAI")
                                    put(MediaStore.Images.Media.IS_PENDING, 1)
                                }
                                val resolver = context.contentResolver
                                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                                    ?: error("Không tạo được ảnh")
                                try {
                                    resolver.openOutputStream(uri)?.use { stream ->
                                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream))
                                            error("Không ghi được ảnh")
                                    } ?: error("Không mở được tệp ảnh")
                                    values.clear()
                                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                                    resolver.update(uri, values, null, null)
                                } catch (e: Exception) {
                                    resolver.delete(uri, null, null)
                                    throw e
                                }
                                "Đã lưu ảnh trong Pictures/HomeGuardAI"
                            } else {
                                val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                                    ?: context.filesDir, "HomeGuardAI")
                                if (!dir.exists() && !dir.mkdirs()) error("Không tạo được thư mục ảnh")
                                val file = File(dir, fileName)
                                FileOutputStream(file).use { stream ->
                                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream))
                                        error("Không ghi được ảnh")
                                }
                                "Đã lưu ảnh: " + file.absolutePath
                            }
                        } catch (e: Exception) {
                            "Lỗi lưu ảnh: " + (e.message ?: e.javaClass.simpleName)
                        } finally {
                            bitmap.recycle()
                        }
                        postStatus(resultText)
                    }
                }
            }, main)
        } catch (e: Exception) {
            bitmap.recycle()
            status = "Không chụp được: " + (e.message ?: "không hỗ trợ")
        }
    }

    fun setRemoteCameraSwitchAllowed(allowed: Boolean) {
        if (role != "station") return
        remoteSwitchAllowed = allowed
        sendStationStatus()
    }

    fun switchCamera() {
        if (role != "station" || sharingScreen) return
        capturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                main.post {
                    frontFacing = isFrontCamera
                    sendStationStatus()
                }
            }
            override fun onCameraSwitchError(errorDescription: String?) {
                postStatus("Không đổi được camera: " + (errorDescription ?: "không hỗ trợ"))
            }
        })
    }

    private fun sendStationStatus() {
        if (role != "station") return
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val capacity = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        sendData(JSONObject().put("type", "station-status")
            .put("battery", if (capacity in 0..100) capacity else -1)
            .put("screenSharing", sharingScreen)
            .put("frontFacing", frontFacing)
            .put("remoteSwitchAllowed", remoteSwitchAllowed)
            .put("microphone", audioEnabled))
    }

    private fun attachRemote(track: VideoTrack) {
        main.post {
            if (!active || disposed) return@post
            if (remote === track) return@post
            remoteRenderer?.let { remote?.removeSink(it) }
            remote = track
            remoteRenderer?.let { track.addSink(it) }
            status = "Đã nhận luồng hình ảnh"
        }
    }

    fun attachRenderer(renderer: SurfaceViewRenderer, showLocal: Boolean) {
        if (showLocal) {
            localRenderer?.let { local?.removeSink(it) }
            localRenderer = renderer
            local?.addSink(renderer)
        } else {
            remoteRenderer?.let { remote?.removeSink(it) }
            remoteRenderer = renderer
            remote?.addSink(renderer)
        }
    }

    fun detachRenderer(renderer: SurfaceViewRenderer, showLocal: Boolean) {
        if (showLocal) {
            local?.removeSink(renderer)
            if (localRenderer === renderer) localRenderer = null
        } else {
            remote?.removeSink(renderer)
            if (remoteRenderer === renderer) remoteRenderer = null
        }
    }

    private fun handleSignal(message: JSONObject) {
        when (message.optString("type")) {
            "ready" -> postStatus("Sẵn sàng, đang chờ thiết bị thứ hai...")
            "peer-joined" -> if (role == "station") makeOffer()
            "peer-left" -> postStatus("Thiết bị xem đã ngắt kết nối")
            "session-ended" -> if (role == "viewer") {
                main.post {
                    if (active && !disposed) {
                        stop()
                        status = "Camera Station đã kết thúc phiên chia sẻ"
                    }
                }
            }
            "offer" -> if (role == "viewer") receiveSdp(message, SessionDescription.Type.OFFER)
            "answer" -> if (role == "station") receiveSdp(message, SessionDescription.Type.ANSWER)
            "candidate" -> {
                val c = message.optJSONObject("candidate") ?: return
                val sdp = c.optString("sdp")
                if (sdp.isBlank()) return
                val ice = IceCandidate(c.optString("sdpMid"), c.optInt("sdpMLineIndex"), sdp)
                synchronized(waitingIce) {
                    if (hasRemoteSdp) peer?.addIceCandidate(ice) else waitingIce.add(ice)
                }
            }
        }
    }

    private fun makeOffer() {
        peer?.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp != null) sendLocalSdp(sdp, "offer")
            }
            override fun onCreateFailure(error: String?) { postStatus("Lỗi tạo offer: " + error) }
        }, MediaConstraints())
    }

    private fun receiveSdp(message: JSONObject, type: SessionDescription.Type) {
        val value = message.optString("sdp")
        if (value.isBlank()) return
        peer?.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                synchronized(waitingIce) {
                    hasRemoteSdp = true
                    for (ice in waitingIce) peer?.addIceCandidate(ice)
                    waitingIce.clear()
                }
                if (type == SessionDescription.Type.OFFER) {
                    peer?.createAnswer(object : SimpleSdpObserver() {
                        override fun onCreateSuccess(sdp: SessionDescription?) {
                            if (sdp != null) sendLocalSdp(sdp, "answer")
                        }
                        override fun onCreateFailure(error: String?) {
                            postStatus("Lỗi tạo answer: " + error)
                        }
                    }, MediaConstraints())
                }
            }
            override fun onSetFailure(error: String?) { postStatus("SDP không hợp lệ: " + error) }
        }, SessionDescription(type, value))
    }

    private fun sendLocalSdp(sdp: SessionDescription, type: String) {
        peer?.setLocalDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                socket?.send(JSONObject().put("type", type).put("sdp", sdp.description))
            }
            override fun onSetFailure(error: String?) { postStatus("Lỗi local SDP: " + error) }
        }, sdp)
    }

    fun stop() {
        ++generation
        active = false
        role = ""
        socket?.close()
        socket = null
        localRenderer?.let { local?.removeSink(it) }
        remoteRenderer?.let { remote?.removeSink(it) }
        localRenderer = null
        remoteRenderer = null
        try { capturer?.stopCapture() } catch (_: Exception) {}
        try { capturer?.dispose() } catch (_: Exception) {}
        capturer = null
        try { screenCapturer?.stopCapture() } catch (_: Exception) {}
        try { screenCapturer?.dispose() } catch (_: Exception) {}
        screenCapturer = null
        sharingScreen = false
        helper?.dispose(); helper = null
        peer?.close(); peer?.dispose(); peer = null
        local?.dispose(); local = null
        remote = null
        dataChannel?.unregisterObserver(); dataChannel?.dispose(); dataChannel = null
        micTrack?.dispose(); micTrack = null
        micSource?.dispose(); micSource = null
        incomingAudio = null
        audioEnabled = false
        remoteSwitchAllowed = false
        remoteBattery = -1
        frontFacing = false
        chatHistory.clear()
        source?.dispose(); source = null
        factory?.dispose(); factory = null
        synchronized(waitingIce) { waitingIce.clear(); hasRemoteSdp = false }
        status = "Đã dừng giám sát và đóng kết nối"
    }

    fun dispose() {
        if (disposed) return
        stop()
        disposed = true
        egl.release()
    }
}

open class SimpleSdpObserver : SdpObserver {
    override fun onCreateSuccess(sdp: SessionDescription?) {}
    override fun onSetSuccess() {}
    override fun onCreateFailure(error: String?) {}
    override fun onSetFailure(error: String?) {}
}
