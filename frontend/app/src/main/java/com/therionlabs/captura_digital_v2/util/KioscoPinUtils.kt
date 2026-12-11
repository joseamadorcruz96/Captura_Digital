package com.therionlabs.captura_digital_v2.util

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Utilidades puras para validación y hashing SHA-256 del PIN de desbloqueo del Modo Kiosco.
 * No depende de APIs de Android para ser 100% testeable en JVM.
 */
object KioscoPinUtils {

    const val PIN_LENGTH = 4
    const val DEFAULT_DEMO_PIN = "1234"

    const val DEFAULT_COUNTDOWN_SECONDS = 10
    val COUNTDOWN_OPTIONS: List<Int> = listOf(5, 10, 15)

    const val DEFAULT_INACTIVITY_SECONDS = 60
    val INACTIVITY_OPTIONS: List<Int> = listOf(45, 60, 90)

    private const val HASH_DOMAIN_PREFIX = "duoc-kiosco-pin-v1:"

    /**
     * Valida que el PIN tenga exactamente 4 dígitos numéricos.
     */
    fun isValidPinFormat(pin: String): Boolean {
        return pin.length == PIN_LENGTH && pin.all { it.isDigit() }
    }

    /**
     * Calcula el hash SHA-256 determinista en hexadecimal minúscula para un PIN válido de 4 dígitos.
     */
    fun hashPin(pin: String): String {
        require(isValidPinFormat(pin)) {
            "El PIN de Kiosco debe contener exactamente $PIN_LENGTH dígitos numéricos."
        }
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$HASH_DOMAIN_PREFIX$pin".toByteArray(StandardCharsets.UTF_8))
        return bytes.joinToString(separator = "") { byte ->
            "%02x".format(byte.toInt() and 0xFF)
        }
    }

    /**
     * Verifica en tiempo constante si [rawPin] corresponde al [storedHash] almacenado.
     */
    fun verifyPin(rawPin: String, storedHash: String?): Boolean {
        if (storedHash.isNullOrBlank() || !isValidPinFormat(rawPin)) return false
        val candidateHash = hashPin(rawPin)
        return MessageDigest.isEqual(
            candidateHash.toByteArray(StandardCharsets.UTF_8),
            storedHash.trim().lowercase().toByteArray(StandardCharsets.UTF_8)
        )
    }

    /**
     * Resuelve el hash efectivo contra el cual validar un PIN:
     * - Si existe [storedHash] persistido, lo utiliza.
     * - Si no existe y [allowFallbackForProspecto] es true, usa el hash de [DEFAULT_DEMO_PIN] ("1234").
     */
    fun resolveEffectivePinHash(
        storedHash: String?,
        allowFallbackForProspecto: Boolean
    ): String? {
        if (!storedHash.isNullOrBlank()) return storedHash
        return if (allowFallbackForProspecto) hashPin(DEFAULT_DEMO_PIN) else null
    }

    fun normalizeCountdownSeconds(value: Int): Int {
        return if (value in COUNTDOWN_OPTIONS) value else DEFAULT_COUNTDOWN_SECONDS
    }

    fun normalizeInactivitySeconds(value: Int): Int {
        return if (value in INACTIVITY_OPTIONS) value else DEFAULT_INACTIVITY_SECONDS
    }
}
