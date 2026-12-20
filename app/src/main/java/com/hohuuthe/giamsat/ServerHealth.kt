package com.hohuuthe.giamsat

import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import org.json.JSONObject

/** Network diagnostic only; no secret/token is sent to /health. */
object ServerHealth {
    fun check(url: String, callback: (String) -> Unit) {
        thread(name = "GIAMSAT-check-Cloudflare") {
            val message = try {
                val server = url.trim().trimEnd('/')
                require(server.startsWith("https://")) { "Cần địa chỉ HTTPS" }
                val connection = URL(server + "/health").openConnection() as HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.setRequestProperty("Accept", "application/json")
                try {
                    if (connection.responseCode != 200) {
                        "Lỗi HTTP " + connection.responseCode + " - máy chủ chưa sẵn sàng"
                    } else {
                        val body = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                        if (body.optString("service") != "giamsat-signaling") {
                            "Địa chỉ này không phải GIAMSAT signaling Worker"
                        } else if (body.optString("protocol") != "0.3.0") {
                            "Máy chủ cũ: cần triển khai lại Worker 0.3.0 để ngắt phiên an toàn"
                        } else {
                            "Máy chủ GIAMSAT 0.3.0 đang hoạt động"
                        }
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                "Không kết nối được máy chủ: " + (e.message ?: e.javaClass.simpleName)
            }
            callback(message)
        }
    }
}
