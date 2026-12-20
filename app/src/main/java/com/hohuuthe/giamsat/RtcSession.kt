package com.hohuuthe.giamsat

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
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

/** Owner-started and owner-stopped session. No microphone, screen capture or background service. */
class RtcSession(private val context: Context) {
    var status by mutableStateOf("Chưa kết nối")
        private set
    var active by mutableStateOf(false)
        private set
    var role by mutableStateOf("")
        private set

    val egl: EglBase = EglBase.create()
    private val main = Handler(Looper.getMainLooper())
    private var factory: PeerConnectionFactory? = null
    private var peer: PeerConnection? = null
    private var socket: SignalingClient? = null
    private var capturer: CameraVideoCapturer? = null
    private var helper: SurfaceTextureHelper? = null
    private var source: VideoSource? = null
    private var local: VideoTrack? = null
    private var remote: VideoTrack? = null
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

    fun start(serverUrl: String, token: String, asRole: String) {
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
                override fun onDataChannel(channel: org.webrtc.DataChannel?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val track = receiver?.track()
                    if (track is VideoTrack) attachRemote(track)
                }
                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) attachRemote(track)
                }
            })
            if (peer == null) error("Không thể khởi tạo PeerConnection")
            if (asRole == "station") startCamera()
            active = true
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
        helper?.dispose(); helper = null
        peer?.close(); peer?.dispose(); peer = null
        local?.dispose(); local = null
        remote = null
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
