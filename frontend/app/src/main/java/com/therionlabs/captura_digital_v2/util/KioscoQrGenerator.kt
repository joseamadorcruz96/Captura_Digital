package com.therionlabs.captura_digital_v2.util

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Representación pura en memoria de una matriz QR, independiente del framework Android
 * para permitir verificación unitaria en JVM.
 */
data class QrMatrix(
    val width: Int,
    val height: Int,
    val modules: BooleanArray
) {
    operator fun get(x: Int, y: Int): Boolean {
        require(x in 0 until width && y in 0 until height) {
            "Coordenada ($x, $y) fuera de rango ($width x $height)."
        }
        return modules[y * width + x]
    }

    fun darkModulesCount(): Int = modules.count { it }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is QrMatrix) return false
        return width == other.width && height == other.height && modules.contentEquals(other.modules)
    }

    override fun hashCode(): Int {
        var result = width
        result = 31 * result + height
        result = 31 * result + modules.contentHashCode()
        return result
    }
}

/**
 * Generador local (100% offline) de códigos QR para la pantalla de confirmación del Modo Kiosco.
 */
object KioscoQrGenerator {

    const val DUOC_ADMISION_URL = "https://www.duoc.cl/admision/"

    /**
     * Genera la matriz booleana QR usando ZXing Core (testeable directamente en JVM).
     */
    fun generateMatrix(content: String, sizePx: Int = 256): QrMatrix {
        val trimmed = content.trim()
        require(trimmed.isNotEmpty()) { "El contenido del código QR no puede estar vacío." }
        require(sizePx > 0) { "El tamaño del código QR debe ser mayor a 0." }

        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1
        )
        val bitMatrix = QRCodeWriter().encode(
            trimmed,
            BarcodeFormat.QR_CODE,
            sizePx,
            sizePx,
            hints
        )
        val width = bitMatrix.width
        val height = bitMatrix.height
        val modules = BooleanArray(width * height)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                modules[rowOffset + x] = bitMatrix.get(x, y)
            }
        }
        return QrMatrix(width = width, height = height, modules = modules)
    }

    /**
     * Rasteriza el contenido en un [ImageBitmap] de Jetpack Compose listo para mostrarse en pantalla.
     */
    fun generateImageBitmap(
        content: String = DUOC_ADMISION_URL,
        sizePx: Int = 384,
        darkColor: Int = 0xFF00205B.toInt(),
        lightColor: Int = 0xFFFFFFFF.toInt()
    ): ImageBitmap {
        val matrix = generateMatrix(content = content, sizePx = sizePx)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            if (matrix.modules[index]) darkColor else lightColor
        }
        val bitmap = Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        return bitmap.asImageBitmap()
    }
}
