package com.therionlabs.captura_digital_v2

import com.therionlabs.captura_digital_v2.util.KioscoQrGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KioscoQrGeneratorTest {

    @Test
    fun generateMatrix_paraUrlDuocAdmisionGeneraMatrizQrValida() {
        val matrix = KioscoQrGenerator.generateMatrix(
            content = KioscoQrGenerator.DUOC_ADMISION_URL,
            sizePx = 128
        )

        assertTrue(matrix.width >= 128)
        assertEquals(matrix.width, matrix.height)
        assertEquals(matrix.width * matrix.height, matrix.modules.size)

        val darkCount = matrix.darkModulesCount()
        assertTrue("Debe contener módulos oscuros", darkCount > 0)
        assertTrue("Debe contener módulos claros", darkCount < matrix.modules.size)

        // Determinismo: misma entrada produce exactamente la misma matriz
        val second = KioscoQrGenerator.generateMatrix(
            content = KioscoQrGenerator.DUOC_ADMISION_URL,
            sizePx = 128
        )
        assertEquals(matrix, second)
    }

    @Test(expected = IllegalArgumentException::class)
    fun generateMatrix_rechazaEntradaVacia() {
        KioscoQrGenerator.generateMatrix("   ", sizePx = 128)
    }

    @Test(expected = IllegalArgumentException::class)
    fun generateMatrix_rechazaTamanoInvalido() {
        KioscoQrGenerator.generateMatrix(KioscoQrGenerator.DUOC_ADMISION_URL, sizePx = 0)
    }
}
