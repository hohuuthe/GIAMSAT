package com.hohuuthe.giamsat

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import java.security.SecureRandom

object RoomCode {
    fun generate(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun valid(value: String) = Regex("^[A-Za-z0-9_-]{22}$").matches(value)

    fun qrBitmap(value: String): Bitmap {
        val grid: BitMatrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, 360, 360)
        val bitmap = Bitmap.createBitmap(grid.width, grid.height, Bitmap.Config.ARGB_8888)
        for (y in 0 until grid.height) for (x in 0 until grid.width) {
            bitmap.setPixel(x, y, if (grid.get(x, y)) Color.BLACK else Color.WHITE)
        }
        return bitmap
    }
}
