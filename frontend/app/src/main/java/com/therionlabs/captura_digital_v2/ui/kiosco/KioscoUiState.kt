package com.therionlabs.captura_digital_v2.ui.kiosco

import com.therionlabs.captura_digital_v2.data.local.DemoSeedGenerator
import com.therionlabs.captura_digital_v2.data.model.AppMode
import com.therionlabs.captura_digital_v2.data.model.Evento
import com.therionlabs.captura_digital_v2.data.model.User
import com.therionlabs.captura_digital_v2.data.model.UserRole
import com.therionlabs.captura_digital_v2.util.KioscoPinUtils

/**
 * Fases del flujo autónomo en bucle del Modo Kiosco.
 */
enum class KioscoPhase {
    BIENVENIDA,
    EXPLORAR_CARRERAS,
    FORMULARIO,
    CONFIRMACION
}

/**
 * Resumen no sensible mostrado en la pantalla de confirmación del postulante
 * antes de limpiar toda la memoria para el siguiente estudiante.
 */
data class KioscoRegistroResumen(
    val nombrePostulante: String,
    val sedeInteres: String,
    val carreras: List<String>
)

/**
 * Estado inmutable del Modo Kiosco / Auto-registro.
 */
data class KioscoUiState(
    val phase: KioscoPhase = KioscoPhase.BIENVENIDA,
    val user: User? = null,
    val appMode: AppMode = AppMode.LOCAL_DEMO,
    val activeEvent: Evento? = null,
    val activeEventId: String = DemoSeedGenerator.DEFAULT_EVENT_ID,
    val activeEventName: String = DemoSeedGenerator.DEFAULT_EVENT_NAME,
    val availableEvents: List<Evento> = emptyList(),
    val isKioscoLocked: Boolean = false,
    val countdownSecondsConfig: Int = KioscoPinUtils.DEFAULT_COUNTDOWN_SECONDS,
    val inactivitySecondsConfig: Int = KioscoPinUtils.DEFAULT_INACTIVITY_SECONDS,
    val confirmationSecondsRemaining: Int = KioscoPinUtils.DEFAULT_COUNTDOWN_SECONDS,
    val showInactivityPrompt: Boolean = false,
    val inactivityPromptSecondsRemaining: Int = 10,
    val selectedCarreraParaFormulario: String? = null,
    val ultimoRegistro: KioscoRegistroResumen? = null,
    val registrosEnSesionKiosco: Int = 0,
    val formSessionKey: Int = 0,
    val showPinDialog: Boolean = false,
    val pinInput: String = "",
    val pinError: String? = null,
    val pinFailedAttempts: Int = 0,
    val isPinVerifiedMenuOpen: Boolean = false,
    val showEventSelectorDialog: Boolean = false,
    val showCancelFormDialog: Boolean = false,
    val isDemoFallbackPinActive: Boolean = false
) {
    val isProspectoRole: Boolean
        get() = user?.role == UserRole.PROSPECTO

    val canExitToInicio: Boolean
        get() = user != null && user.role != UserRole.PROSPECTO

    val confirmationProgress: Float
        get() {
            val total = countdownSecondsConfig.coerceAtLeast(1)
            return (confirmationSecondsRemaining.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}
