package com.example.core

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/**
 * Local-only Wi-Fi QR encoder. Passwords are kept strictly in memory and never logged or uploaded.
 */
object QrCodeGenerator {

    fun buildWifiPayload(
        ssid: String,
        security: String,
        password: String?,
        hidden: Boolean
    ): String {
        val type = when (security.lowercase()) {
            "open", "owe", "nopass" -> "nopass"
            "wpa3", "sae" -> "SAE"
            else -> "WPA"
        }
        val escapedSsid = escapeWifiQr(ssid)
        val escapedPass = if (type == "nopass") "" else escapeWifiQr(password.orEmpty())
        val hiddenFlag = if (hidden) "true" else "false"
        return "WIFI:T:$type;S:$escapedSsid;P:$escapedPass;H:$hiddenFlag;;"
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        return try {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                val offset = y * sizePx
                for (x in 0 until sizePx) {
                    pixels[offset + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun escapeWifiQr(input: String): String {
        return input
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace(":", "\\:")
            .replace("\"", "\\\"")
    }
}
