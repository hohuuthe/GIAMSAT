package com.hohuuthe.giamsat

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat

/**
 * Only a user action from a visible Activity starts this foreground service.
 * The persistent Android notification exposes camera/microphone use and a STOP action.
 */
class MonitoringService : Service() {
    companion object {
        const val ACTION_START = "com.hohuuthe.giamsat.START_SHARING"
        const val ACTION_STOP = "com.hohuuthe.giamsat.STOP_SHARING"
        const val EXTRA_SERVER = "server"
        const val EXTRA_TOKEN = "token"
        const val EXTRA_MICROPHONE = "microphone"
        const val EXTRA_SCREEN_DATA = "screen-consent"
        private const val CHANNEL = "active_camera_monitoring"
        private const val NOTIFICATION_ID = 1208
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL, "Đang chia sẻ camera", NotificationManager.IMPORTANCE_LOW
        ))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START || StationRuntime.session?.active == true) {
            return START_NOT_STICKY
        }
        val server = intent.getStringExtra(EXTRA_SERVER).orEmpty()
        val token = intent.getStringExtra(EXTRA_TOKEN).orEmpty()
        val microphone = intent.getBooleanExtra(EXTRA_MICROPHONE, false)
        @Suppress("DEPRECATION")
        val screenConsent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_SCREEN_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra<Intent>(EXTRA_SCREEN_DATA)
        }
        val sharingScreen = screenConsent != null
        if (!RoomCode.valid(token) ||
            !server.startsWith("https://") ||
            (!sharingScreen && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) ||
            (microphone && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)) {
            StationRuntime.failed("Thiếu quyền giám sát hoặc mã phiên không hợp lệ")
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val foregroundType = when {
                sharingScreen -> ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && microphone ->
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                else -> ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            when {
                sharingScreen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                    startForeground(NOTIFICATION_ID, buildNotification(false, true), foregroundType)
                !sharingScreen && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                    startForeground(NOTIFICATION_ID, buildNotification(microphone, false), foregroundType)
                else -> startForeground(NOTIFICATION_ID, buildNotification(microphone, sharingScreen))
            }
            StationRuntime.started(this, server, token, microphone, screenConsent)
            if (StationRuntime.session?.active != true) stopSelf()
        } catch (e: Exception) {
            StationRuntime.failed("Android không cho phép bật phiên giám sát: " +
                (e.message ?: e.javaClass.simpleName))
            stopSelf()
        }
        return START_NOT_STICKY // never restart camera automatically after process death
    }

    private fun buildNotification(microphone: Boolean, screen: Boolean): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            ), flags)
        val stop = PendingIntent.getService(this, 1,
            Intent(this, MonitoringService::class.java).setAction(ACTION_STOP), flags)
        val body = if (screen) "Màn hình đang được chia sẻ với thiết bị đã ghép nối"
            else if (microphone) "Camera + micro đang truyền trực tiếp"
            else "Camera đang truyền trực tiếp"
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("HomeGuard AI - ĐANG GIÁM SÁT")
            .setContentText(body + " • Chạm Dừng để ngắt")
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel, "DỪNG GIÁM SÁT", stop).build())
            .build()
    }

    override fun onDestroy() {
        StationRuntime.ended()
        super.onDestroy()
    }
}
