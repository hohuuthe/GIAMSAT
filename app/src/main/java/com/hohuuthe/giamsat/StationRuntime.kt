package com.hohuuthe.giamsat

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/** Holds an explicitly started Station session while the visible notification is active. */
object StationRuntime {
    var session by mutableStateOf<RtcSession?>(null)
        private set
    var token by mutableStateOf("")
        private set
    var error by mutableStateOf("")
        private set
    var starting by mutableStateOf(false)
        private set

    fun requestStart(context: Context, url: String, pairingToken: String, microphone: Boolean, screenConsent: Intent? = null) {
        if (session?.active == true || starting) return
        error = ""
        if (!RoomCode.valid(pairingToken) || !url.trim().startsWith("https://")) {
            error = "Mã ghép nối hoặc địa chỉ máy chủ không hợp lệ"
            return
        }
        starting = true
        try {
            val intent = Intent(context, MonitoringService::class.java)
                .setAction(MonitoringService.ACTION_START)
                .putExtra(MonitoringService.EXTRA_SERVER, url)
                .putExtra(MonitoringService.EXTRA_TOKEN, pairingToken)
                .putExtra(MonitoringService.EXTRA_MICROPHONE, if (screenConsent != null) false else microphone)
                .putExtra(MonitoringService.EXTRA_SCREEN_DATA, screenConsent)
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            error = "Không khởi động được giám sát: " + (e.message ?: "hệ thống từ chối")
            starting = false
        }
    }

    internal fun started(context: Context, url: String, pairingToken: String, microphone: Boolean, screenConsent: Intent? = null) {
        if (session?.active == true) {
            starting = false
            return
        }
        val newSession = RtcSession(context.applicationContext)
        newSession.start(url, pairingToken, "station", microphone, screenConsent)
        if (!newSession.active) {
            error = newSession.status
            newSession.dispose()
            starting = false
            return
        }
        token = pairingToken
        session = newSession
        starting = false
    }

    internal fun failed(message: String) {
        error = message
        starting = false
    }

    fun requestStop(context: Context) {
        context.startService(Intent(context, MonitoringService::class.java)
            .setAction(MonitoringService.ACTION_STOP))
    }

    internal fun ended() {
        session?.dispose()
        session = null
        token = ""
        starting = false
    }
}
