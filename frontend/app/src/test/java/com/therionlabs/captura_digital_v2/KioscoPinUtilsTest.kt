package com.therionlabs.captura_digital_v2

import com.therionlabs.captura_digital_v2.util.KioscoPinUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KioscoPinUtilsTest {

    @Test
    fun isValidPinFormat_aceptaCuatroDigitosYRechazaFormatosInvalidos() {
        assertTrue(KioscoPinUtils.isValidPinFormat("0000"))
        assertTrue(KioscoPinUtils.isValidPinFormat("1234"))
        assertTrue(KioscoPinUtils.isValidPinFormat("9876"))

        assertFalse(KioscoPinUtils.isValidPinFormat(""))
        assertFalse(KioscoPinUtils.isValidPinFormat("123"))
        assertFalse(KioscoPinUtils.isValidPinFormat("12345"))
        assertFalse(KioscoPinUtils.isValidPinFormat("12a4"))
        assertFalse(KioscoPinUtils.isValidPinFormat("12 4"))
    }

    @Test
    fun hashPin_esDeterministaDistintoYDe64CaracteresHex() {
        val hashA1 = KioscoPinUtils.hashPin("2580")
        val hashA2 = KioscoPinUtils.hashPin("2580")
        val hashB = KioscoPinUtils.hashPin("0852")

        assertEquals(64, hashA1.length)
        assertTrue(hashA1.all { it in '0'..'9' || it in 'a'..'f' })
        assertEquals(hashA1, hashA2)
        assertNotEquals(hashA1, hashB)
        assertFalse(hashA1.contains("2580"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun hashPin_lanzaExcepcionSiFormatoEsInvalido() {
        KioscoPinUtils.hashPin("12ab")
    }

    @Test
    fun verifyPin_validaPinCorrectoYRechazaIncorrectoONulo() {
        val stored = KioscoPinUtils.hashPin("4321")

        assertTrue(KioscoPinUtils.verifyPin("4321", stored))
        assertFalse(KioscoPinUtils.verifyPin("1234", stored))
        assertFalse(KioscoPinUtils.verifyPin("432", stored))
        assertFalse(KioscoPinUtils.verifyPin("4321", null))
        assertFalse(KioscoPinUtils.verifyPin("4321", ""))
    }

    @Test
    fun resolveEffectivePinHash_usaFallbackDemoSoloCuandoCorresponde() {
        val customHash = KioscoPinUtils.hashPin("7788")

        assertEquals(customHash, KioscoPinUtils.resolveEffectivePinHash(customHash, allowFallbackForProspecto = true))
        assertEquals(customHash, KioscoPinUtils.resolveEffectivePinHash(customHash, allowFallbackForProspecto = false))
        assertNull(KioscoPinUtils.resolveEffectivePinHash(null, allowFallbackForProspecto = false))

        val fallback = KioscoPinUtils.resolveEffectivePinHash(null, allowFallbackForProspecto = true)
        assertNotNull(fallback)
        assertTrue(KioscoPinUtils.verifyPin(KioscoPinUtils.DEFAULT_DEMO_PIN, fallback))
    }
}
