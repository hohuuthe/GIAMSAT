package com.hohuuthe.giamsat

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

data class UpdateResult(val message: String, val apkUrl: String? = null, val tag: String? = null)

object UpdateChecker {
    private const val API = "https://api.github.com/repos/hohuuthe/GIAMSAT/releases/latest"
    fun check(context: Context, callback: (UpdateResult) -> Unit) {
        thread(name = "HomeGuard-update-check") { callback(fetch(context)) }
    }
    fun fetch(context: Context): UpdateResult {
        return try {
            val connection = (URL(API).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GIAMSAT-Android")
            }
            try {
                if (connection.responseCode != 200) return UpdateResult("Chưa có GitHub Release hoặc lỗi HTTP ${connection.responseCode}")
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val tag = json.optString("tag_name")
                val installed = context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.0.0"
                if (compareVersions(tag, installed) <= 0) return UpdateResult("Đã là bản mới nhất ($installed)")
                val assets = json.optJSONArray("assets")
                var apk: String? = null
                if (assets != null) for (i in 0 until assets.length()) {
                    val item = assets.getJSONObject(i)
                    if (item.optString("name").endsWith(".apk", ignoreCase = true)) {
                        apk = item.optString("browser_download_url").takeIf { it.startsWith("https://github.com/hohuuthe/GIAMSAT/releases/download/") }
                        if (apk != null) break
                    }
                }
                if (apk == null) UpdateResult("Có phiên bản $tag nhưng chưa có APK phát hành")
                else UpdateResult("Có bản mới $tag (đang cài $installed)", apk, tag)
            } finally { connection.disconnect() }
        } catch (e: Exception) { UpdateResult("Không thể kiểm tra: ${e.javaClass.simpleName}") }
    }
    private fun compareVersions(newTag: String, oldVersion: String): Int {
        fun parts(s: String): List<Int> = s.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(newTag); val b = parts(oldVersion)
        for(i in 0 until maxOf(a.size,b.size)) {
            val d=(a.getOrNull(i) ?: 0).compareTo(b.getOrNull(i) ?: 0)
            if (d != 0) return d
        }
        return 0
    }
    fun openRelease(context: Context, url: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
    fun autoDownload(context: Context, result: UpdateResult): Boolean {
        val url = result.apkUrl ?: return false
        val tag = result.tag ?: return false
        val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
        if (prefs.getString("downloadedTag", "") == tag) return false
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle("HomeGuard AI $tag")
            .setDescription("APK mới đã tải xuống; mở tệp để xác nhận cài đặt")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "HomeGuardAI-$tag.apk")
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
        prefs.edit().putString("downloadedTag", tag).apply()
        return true
    }
}
