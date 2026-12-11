package com.therionlabs.captura_digital_v2.ui.kiosco

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.therionlabs.captura_digital_v2.data.local.InMemorySessionStorage
import com.therionlabs.captura_digital_v2.data.local.SessionStorage
import com.therionlabs.captura_digital_v2.data.model.UserRole
import com.therionlabs.captura_digital_v2.data.repository.AuthRepository
import com.therionlabs.captura_digital_v2.data.repository.EventoRepository
import com.therionlabs.captura_digital_v2.data.repository.IEventoRepository
import com.therionlabs.captura_digital_v2.util.KioscoPinUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel autónomo para el Modo Kiosco / Auto-registro (Épica 3).
 * Orquesta el bucle Bienvenida -> (Explorador liviano) -> Formulario -> Confirmación + Auto-reset,
 * el timeout por inactividad con aviso de 10 s y el desbloqueo seguro por PIN (hash SHA-256).
 */
class KioscoViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val eventoRepository: IEventoRepository = EventoRepository(),
    private val sessionStorage: SessionStorage = InMemorySessionStorage(),
    private val inactivityPromptDurationSeconds: Int = 10,
    private val tickMillis: Long = 1_000L
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        KioscoUiState(
            user = sessionStorage.currentUserOrNull ?: authRepository.getCurrentUserOrNull(),
            appMode = sessionStorage.currentAppMode,
            isKioscoLocked = sessionStorage.isKioscoLocked,
            countdownSecondsConfig = sessionStorage.currentKioscoCountdownSeconds,
            inactivitySecondsConfig = sessionStorage.currentKioscoInactivitySeconds,
            confirmationSecondsRemaining = sessionStorage.currentKioscoCountdownSeconds,
            inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds,
            isDemoFallbackPinActive = sessionStorage.currentKioscoPinHash.isNullOrBlank() &&
                sessionStorage.currentUserOrNull?.role == UserRole.PROSPECTO
        )
    )
    val uiState: StateFlow<KioscoUiState> = _uiState.asStateFlow()

    private var inactivityJob: Job? = null
    private var confirmationCountdownJob: Job? = null

    init {
        viewModelScope.launch {
            sessionStorage.sessionState.collect { session ->
                _uiState.update { state ->
                    state.copy(
                        user = session.user,
                        appMode = session.appMode,
                        isKioscoLocked = session.isKioscoLocked,
                        countdownSecondsConfig = session.kioscoCountdownSeconds,
                        inactivitySecondsConfig = session.kioscoInactivitySeconds,
                        isDemoFallbackPinActive = session.kioscoPinHash.isNullOrBlank() &&
                            session.user?.role == UserRole.PROSPECTO
                    )
                }
            }
        }

        viewModelScope.launch {
            eventoRepository.observeEventosDisponibles().collect { disponibles ->
                _uiState.update { it.copy(availableEvents = disponibles) }
            }
        }

        viewModelScope.launch {
            eventoRepository.observeEventoActivo().collect { evento ->
                if (evento != null) {
                    _uiState.update {
                        it.copy(
                            activeEvent = evento,
                            activeEventId = evento.id,
                            activeEventName = evento.nombre
                        )
                    }
                }
            }
        }
    }

    // --- Activación persistente del Modo Kiosco ---

    fun activarModoKiosco(
        pin: String,
        countdownSeconds: Int = KioscoPinUtils.DEFAULT_COUNTDOWN_SECONDS,
        inactivitySeconds: Int = KioscoPinUtils.DEFAULT_INACTIVITY_SECONDS,
        eventoId: String? = null
    ): Boolean {
        if (!KioscoPinUtils.isValidPinFormat(pin)) return false
        val pinHash = KioscoPinUtils.hashPin(pin)
        viewModelScope.launch {
            if (!eventoId.isNullOrBlank()) {
                eventoRepository.seleccionarEventoActivo(eventoId)
            }
            sessionStorage.enableKioscoLock(
                pinHash = pinHash,
                countdownSeconds = countdownSeconds,
                inactivitySeconds = inactivitySeconds
            )
        }
        return true
    }

    // --- Flujo autónomo en bucle ---

    fun abrirExploradorCarreras() {
        confirmationCountdownJob?.cancel()
        _uiState.update {
            it.copy(
                phase = KioscoPhase.EXPLORAR_CARRERAS,
                showInactivityPrompt = false,
                inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds
            )
        }
        iniciarTimerInactividad()
    }

    fun volverABienvenida() {
        inactivityJob?.cancel()
        confirmationCountdownJob?.cancel()
        _uiState.update {
            it.copy(
                phase = KioscoPhase.BIENVENIDA,
                selectedCarreraParaFormulario = null,
                showInactivityPrompt = false,
                showCancelFormDialog = false,
                inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds
            )
        }
    }

    fun iniciarAutoRegistro(carreraPreseleccionada: String? = null) {
        confirmationCountdownJob?.cancel()
        _uiState.update { state ->
            state.copy(
                phase = KioscoPhase.FORMULARIO,
                selectedCarreraParaFormulario = carreraPreseleccionada?.takeIf { it.isNotBlank() },
                ultimoRegistro = null,
                showInactivityPrompt = false,
                showCancelFormDialog = false,
                inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds,
                formSessionKey = state.formSessionKey + 1
            )
        }
        iniciarTimerInactividad()
    }

    fun solicitarCancelarFormulario() {
        if (_uiState.value.phase == KioscoPhase.FORMULARIO) {
            _uiState.update { it.copy(showCancelFormDialog = true) }
        }
    }

    fun descartarCancelarFormulario() {
        _uiState.update { it.copy(showCancelFormDialog = false) }
        registrarInteraccionUsuario()
    }

    fun confirmarCancelarFormulario() {
        inactivityJob?.cancel()
        _uiState.update { state ->
            state.copy(
                phase = KioscoPhase.BIENVENIDA,
                selectedCarreraParaFormulario = null,
                ultimoRegistro = null,
                showCancelFormDialog = false,
                showInactivityPrompt = false,
                inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds,
                formSessionKey = state.formSessionKey + 1
            )
        }
    }

    fun onRegistroCompletado(resumen: KioscoRegistroResumen) {
        inactivityJob?.cancel()
        confirmationCountdownJob?.cancel()

        val countdownTotal = _uiState.value.countdownSecondsConfig
        _uiState.update { state ->
            state.copy(
                phase = KioscoPhase.CONFIRMACION,
                ultimoRegistro = resumen,
                registrosEnSesionKiosco = state.registrosEnSesionKiosco + 1,
                selectedCarreraParaFormulario = null,
                showInactivityPrompt = false,
                showCancelFormDialog = false,
                confirmationSecondsRemaining = countdownTotal
            )
        }

        confirmationCountdownJob = viewModelScope.launch {
            var remaining = countdownTotal
            while (remaining > 0) {
                delay(tickMillis)
                remaining -= 1
                _uiState.update { it.copy(confirmationSecondsRemaining = remaining) }
            }
            finalizarConfirmacionYReiniciar()
        }
    }

    fun finalizarConfirmacionYReiniciar() {
        confirmationCountdownJob?.cancel()
        inactivityJob?.cancel()
        _uiState.update { state ->
            state.copy(
                phase = KioscoPhase.BIENVENIDA,
                ultimoRegistro = null,
                selectedCarreraParaFormulario = null,
                showInactivityPrompt = false,
                showCancelFormDialog = false,
                confirmationSecondsRemaining = state.countdownSecondsConfig,
                inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds,
                formSessionKey = state.formSessionKey + 1
            )
        }
    }

    // --- Control de inactividad ---

    fun registrarInteraccionUsuario() {
        val currentPhase = _uiState.value.phase
        if (currentPhase != KioscoPhase.FORMULARIO && currentPhase != KioscoPhase.EXPLORAR_CARRERAS) {
            return
        }
        if (_uiState.value.showInactivityPrompt) {
            _uiState.update {
                it.copy(
                    showInactivityPrompt = false,
                    inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds
                )
            }
        }
        iniciarTimerInactividad()
    }

    fun confirmarSigoAqui() {
        _uiState.update {
            it.copy(
                showInactivityPrompt = false,
                inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds
            )
        }
        iniciarTimerInactividad()
    }

    private fun iniciarTimerInactividad() {
        inactivityJob?.cancel()
        val inactivitySeconds = _uiState.value.inactivitySecondsConfig
        inactivityJob = viewModelScope.launch {
            delay(inactivitySeconds * tickMillis)

            val activePhase = _uiState.value.phase
            if (activePhase != KioscoPhase.FORMULARIO && activePhase != KioscoPhase.EXPLORAR_CARRERAS) {
                return@launch
            }

            var promptRemaining = inactivityPromptDurationSeconds
            _uiState.update {
                it.copy(
                    showInactivityPrompt = true,
                    inactivityPromptSecondsRemaining = promptRemaining
                )
            }

            while (promptRemaining > 0) {
                delay(tickMillis)
                promptRemaining -= 1
                _uiState.update { it.copy(inactivityPromptSecondsRemaining = promptRemaining) }
            }

            // Sin respuesta del postulante: limpiar memoria y volver a Bienvenida
            _uiState.update { state ->
                state.copy(
                    phase = KioscoPhase.BIENVENIDA,
                    selectedCarreraParaFormulario = null,
                    ultimoRegistro = null,
                    showInactivityPrompt = false,
                    showCancelFormDialog = false,
                    inactivityPromptSecondsRemaining = inactivityPromptDurationSeconds,
                    formSessionKey = state.formSessionKey + 1
                )
            }
        }
    }

    // --- Desbloqueo con PIN y administración discreta del tótem ---

    fun abrirDialogoPin() {
        _uiState.update {
            it.copy(
                showPinDialog = true,
                pinInput = "",
                pinError = null,
                isPinVerifiedMenuOpen = false,
                showEventSelectorDialog = false
            )
        }
    }

    fun cerrarDialogoPin() {
        _uiState.update {
            it.copy(
                showPinDialog = false,
                pinInput = "",
                pinError = null,
                isPinVerifiedMenuOpen = false,
                showEventSelectorDialog = false
            )
        }
    }

    fun onPinDigitInput(digit: String) {
        val clean = digit.filter { it.isDigit() }
        if (clean.isEmpty()) return
        val current = _uiState.value.pinInput
        if (current.length >= KioscoPinUtils.PIN_LENGTH) return

        val next = (current + clean).take(KioscoPinUtils.PIN_LENGTH)
        _uiState.update { it.copy(pinInput = next, pinError = null) }

        if (next.length == KioscoPinUtils.PIN_LENGTH) {
            verificarPinActual()
        }
    }

    fun onPinBackspace() {
        _uiState.update { state ->
            state.copy(
                pinInput = state.pinInput.dropLast(1),
                pinError = null
            )
        }
    }

    fun onPinClear() {
        _uiState.update { it.copy(pinInput = "", pinError = null) }
    }

    fun verificarPinActual(): Boolean {
        val rawPin = _uiState.value.pinInput
        val currentUser = sessionStorage.currentUserOrNull ?: _uiState.value.user
        val effectiveHash = KioscoPinUtils.resolveEffectivePinHash(
            storedHash = sessionStorage.currentKioscoPinHash,
            allowFallbackForProspecto = currentUser?.role == UserRole.PROSPECTO
        )

        return if (KioscoPinUtils.verifyPin(rawPin, effectiveHash)) {
            _uiState.update {
                it.copy(
                    pinInput = "",
                    pinError = null,
                    pinFailedAttempts = 0,
                    isPinVerifiedMenuOpen = true
                )
            }
            true
        } else {
            _uiState.update { state ->
                val attempts = state.pinFailedAttempts + 1
                state.copy(
                    pinInput = "",
                    pinFailedAttempts = attempts,
                    pinError = "PIN incorrecto (intento $attempts). Verifica e intenta nuevamente."
                )
            }
            false
        }
    }

    fun abrirSelectorEventoTotem() {
        if (!_uiState.value.isPinVerifiedMenuOpen) return
        _uiState.update { it.copy(showEventSelectorDialog = true) }
    }

    fun cerrarSelectorEventoTotem() {
        _uiState.update { it.copy(showEventSelectorDialog = false) }
    }

    fun seleccionarEventoTotem(eventoId: String) {
        if (!_uiState.value.isPinVerifiedMenuOpen) return
        viewModelScope.launch {
            val selected = eventoRepository.seleccionarEventoActivo(eventoId)
            if (selected != null) {
                _uiState.update {
                    it.copy(
                        activeEvent = selected,
                        activeEventId = selected.id,
                        activeEventName = selected.nombre,
                        showEventSelectorDialog = false,
                        showPinDialog = false,
                        isPinVerifiedMenuOpen = false
                    )
                }
            }
        }
    }

    fun desbloquearYSalirAInicio(onUnlocked: () -> Unit = {}) {
        val state = _uiState.value
        if (!state.isPinVerifiedMenuOpen || !state.canExitToInicio) return
        inactivityJob?.cancel()
        confirmationCountdownJob?.cancel()
        _uiState.update {
            it.copy(
                showPinDialog = false,
                isPinVerifiedMenuOpen = false,
                showEventSelectorDialog = false,
                pinInput = "",
                pinError = null
            )
        }
        viewModelScope.launch {
            sessionStorage.disableKioscoLock()
            onUnlocked()
        }
    }

    fun cerrarSesionDesdeKiosco(onLoggedOut: () -> Unit = {}) {
        if (!_uiState.value.isPinVerifiedMenuOpen) return
        inactivityJob?.cancel()
        confirmationCountdownJob?.cancel()
        _uiState.update {
            it.copy(
                showPinDialog = false,
                isPinVerifiedMenuOpen = false,
                showEventSelectorDialog = false,
                pinInput = "",
                pinError = null
            )
        }
        authRepository.logout()
        onLoggedOut()
    }

    override fun onCleared() {
        inactivityJob?.cancel()
        confirmationCountdownJob?.cancel()
        super.onCleared()
    }
}
