package com.hohuuthe.giamsat

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Temporary, end-to-end media session signaling (SDP/ICE only). */
class SignalingClient(
    private val onMessage: (JSONObject) -> Unit,
    private val onState: (String) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS).build()
    private var socket: WebSocket? = null

    fun connect(serverUrl: String, token: String, role: String) {
        val normalized = serverUrl.trim().trimEnd('/')
            .replaceFirst(Regex("^https://", RegexOption.IGNORE_CASE), "wss://")
            .replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "ws://")
        require(normalized.startsWith("wss://")) { "Máy chủ phải sử dụng HTTPS/WSS" }
        require(Regex("^[A-Za-z0-9_-]{22}$").matches(token)) { "Mã ghép nối phải đủ 22 ký tự" }
        require(role == "station" || role == "viewer")
        val request = Request.Builder().url(normalized + "/ws/" + token + "/" + role).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onState("Đã kết nối máy chủ. Chờ thiết bị thứ hai...")
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                try { onMessage(JSONObject(text)) } catch (_: Exception) { }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onState("Kết nối tín hiệu đã đóng")
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val detail = if (response != null) "HTTP " + response.code else (t.message ?: "mất kết nối")
                onState("Lỗi tín hiệu: " + detail)
            }
        })
    }

    fun send(json: JSONObject) {
        socket?.send(json.toString())
    }

    fun close() {
        socket?.send(JSONObject().put("type", "leave").toString())
        socket?.close(1000, "Stopped by device owner")
        socket = null
        client.dispatcher.executorService.shutdown()
        client.connectionPool.evictAll()
    }
}
