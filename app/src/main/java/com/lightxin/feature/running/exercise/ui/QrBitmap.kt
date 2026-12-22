package com.lightxin.feature.running.exercise.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.lightxin.feature.running.exercise.domain.QrCodeMatrixGenerator

/** 把二维码内容编码为 Compose ImageBitmap。UI 层薄封装，核心矩阵由 QrCodeMatrixGenerator 生成。 */
fun qrImageBitmap(content: String, size: Int = 512): ImageBitmap {
    val matrix = QrCodeMatrixGenerator.encode(content, size)
    val pixels = IntArray(size * size)
    var offset = 0
    for (y in 0 until size) {
        val row = matrix[y]
        for (x in 0 until size) {
            pixels[offset++] = if (row[x]) Color.BLACK else Color.WHITE
        }
    }
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    return bitmap.asImageBitmap()
}
