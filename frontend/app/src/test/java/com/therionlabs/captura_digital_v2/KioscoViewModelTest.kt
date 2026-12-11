package com.therionlabs.captura_digital_v2

import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.PreferencesSerializer
import com.therionlabs.captura_digital_v2.data.local.DataStoreSessionStorage
import com.therionlabs.captura_digital_v2.data.local.InMemorySessionStorage
import com.therionlabs.captura_digital_v2.data.local.LocalUserDataSource
import com.therionlabs.captura_digital_v2.data.model.AppMode
import com.therionlabs.captura_digital_v2.data.model.UserRole
import com.therionlabs.captura_digital_v2.data.repository.AuthRepository
import com.therionlabs.captura_digital_v2.data.repository.EventoRepository
import com.therionlabs.captura_digital_v2.ui.kiosco.KioscoPhase
import com.therionlabs.captura_digital_v2.ui.kiosco.KioscoRegistroResumen
import com.therionlabs.captura_digital_v2.ui.kiosco.KioscoViewModel
import com.therionlabs.captura_digital_v2.util.KioscoPinUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.FileSystem
import okio.Path.Companion.toPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class KioscoViewModelTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun dataStore_persisteBloqueoPinYTiemposKioscoEntreReinicios() {
        runBlocking {
            val prefsFile = File(tempFolder.newFolder(), "kiosco_session_test.preferences_pb")

            // Arranque 1: Captador inicia sesión y activa Modo Kiosco con PIN 2580, 5s y 45s
            val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val ds1 = PreferenceDataStoreFactory.create(
                storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) { prefsFile.absolutePath.toPath() },
                scope = scope1
            )
            val storage1 = DataStoreSessionStorage(ds1, defaultAppMode = AppMode.LOCAL_DEMO, scope = scope1)
            storage1.awaitInitialLoad()

            storage1.saveUserSession(LocalUserDataSource.DEMO_CAPTADOR, "local-demo-token-2")
            storage1.setActiveEventId("EVT-COL-RUBEN-2026")
            storage1.enableKioscoLock(
                pinHash = KioscoPinUtils.hashPin("2580"),
                countdownSeconds = 5,
                inactivitySeconds = 45
            )
            assertTrue(storage1.isKioscoLocked)
            scope1.coroutineContext[Job]?.cancelAndJoin()

            // Arranque 2 simulado: lee del mismo DataStore y verifica persistencia del bloqueo
            val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val ds2 = PreferenceDataStoreFactory.create(
                storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) { prefsFile.absolutePath.toPath() },
                scope = scope2
            )
            val storage2 = DataStoreSessionStorage(ds2, defaultAppMode = AppMode.LOCAL_DEMO, scope = scope2)
            val restored = storage2.awaitInitialLoad()

            assertEquals(UserRole.CAPTADOR, restored.user?.role)
            assertTrue(restored.isKioscoLocked)
            assertEquals("EVT-COL-RUBEN-2026", restored.activeEventId)
            assertEquals(5, restored.kioscoCountdownSeconds)
            assertEquals(45, restored.kioscoInactivitySeconds)
            assertTrue(KioscoPinUtils.verifyPin("2580", restored.kioscoPinHash))

            // Desbloquear conserva usuario y evento activo
            storage2.disableKioscoLock()
            assertFalse(storage2.isKioscoLocked)
            assertNull(storage2.currentKioscoPinHash)
            assertEquals(LocalUserDataSource.DEMO_CAPTADOR.id, storage2.currentUserOrNull?.id)
            assertEquals("EVT-COL-RUBEN-2026", storage2.currentActiveEventId)

            scope2.coroutineContext[Job]?.cancelAndJoin()
        }
    }

    @Test
    fun pinDialog_rechazaPinIncorrectoIncrementaIntentosYDesbloqueaConPinCorrecto() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val storage = InMemorySessionStorage(
                defaultAppMode = AppMode.LOCAL_DEMO,
                initialUser = LocalUserDataSource.DEMO_CAPTADOR,
                initialToken = "local-demo-token-2"
            )
            val authRepo = AuthRepository(
                api = FakeAuthApi(),
                localDataSource = LocalUserDataSource(),
                sessionStorage = storage,
                scope = CoroutineScope(dispatcher)
            )
            val eventoRepo = EventoRepository(
                eventoDao = null,
                turnoDao = null,
                api = null,
                sessionStorage = storage,
                coroutineScope = CoroutineScope(dispatcher)
            )
            val vm = KioscoViewModel(
                authRepository = authRepo,
                eventoRepository = eventoRepo,
                sessionStorage = storage
            )

            assertTrue(vm.activarModoKiosco(pin = "4826", countdownSeconds = 5, inactivitySeconds = 45))
            runCurrent()
            assertTrue(storage.isKioscoLocked)
            assertTrue(vm.uiState.value.isKioscoLocked)

            vm.abrirDialogoPin()
            // PIN erróneo
            "1111".forEach { vm.onPinDigitInput(it.toString()) }
            runCurrent()

            assertFalse(vm.uiState.value.isPinVerifiedMenuOpen)
            assertEquals(1, vm.uiState.value.pinFailedAttempts)
            assertNotNull(vm.uiState.value.pinError)
            assertTrue(storage.isKioscoLocked)

            // PIN correcto
            "4826".forEach { vm.onPinDigitInput(it.toString()) }
            runCurrent()

            assertTrue(vm.uiState.value.isPinVerifiedMenuOpen)
            assertEquals(0, vm.uiState.value.pinFailedAttempts)
            assertNull(vm.uiState.value.pinError)

            var exited = false
            vm.desbloquearYSalirAInicio(onUnlocked = { exited = true })
            runCurrent()

            assertTrue(exited)
            assertFalse(storage.isKioscoLocked)
            assertEquals(LocalUserDataSource.DEMO_CAPTADOR.id, storage.currentUserOrNull?.id)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun prospectoRol_usaPinFallback1234ParaCambiarEventoYCerrarSesionSinAccesoAInicio() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val storage = InMemorySessionStorage(
                defaultAppMode = AppMode.LOCAL_DEMO,
                initialUser = LocalUserDataSource.DEMO_PROSPECTO,
                initialToken = "local-demo-token-3"
            )
            val authRepo = AuthRepository(
                api = FakeAuthApi(),
                localDataSource = LocalUserDataSource(),
                sessionStorage = storage,
                scope = CoroutineScope(dispatcher)
            )
            val eventoRepo = EventoRepository(
                eventoDao = null,
                turnoDao = null,
                api = null,
                sessionStorage = storage,
                coroutineScope = CoroutineScope(dispatcher)
            )
            val vm = KioscoViewModel(
                authRepository = authRepo,
                eventoRepository = eventoRepo,
                sessionStorage = storage
            )
            runCurrent()

            assertTrue(vm.uiState.value.isProspectoRole)
            assertFalse(vm.uiState.value.canExitToInicio)
            assertTrue(vm.uiState.value.isDemoFallbackPinActive)

            vm.abrirDialogoPin()
            KioscoPinUtils.DEFAULT_DEMO_PIN.forEach { vm.onPinDigitInput(it.toString()) }
            runCurrent()
            assertTrue(vm.uiState.value.isPinVerifiedMenuOpen)

            // Cambiar evento del tótem
            vm.abrirSelectorEventoTotem()
            vm.seleccionarEventoTotem("EVT-COL-RUBEN-2026")
            runCurrent()
            assertEquals("EVT-COL-RUBEN-2026", vm.uiState.value.activeEventId)

            // Cerrar sesión desde PROSPECTO
            vm.abrirDialogoPin()
            KioscoPinUtils.DEFAULT_DEMO_PIN.forEach { vm.onPinDigitInput(it.toString()) }
            runCurrent()
            var loggedOut = false
            vm.cerrarSesionDesdeKiosco(onLoggedOut = { loggedOut = true })
            runCurrent()

            assertTrue(loggedOut)
            assertNull(storage.currentUserOrNull)
            assertFalse(storage.isKioscoLocked)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun flujoAutonomo_bienvenidaFormularioConfirmacionYAutoResetPorCountdown() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val storage = InMemorySessionStorage(
                defaultAppMode = AppMode.LOCAL_DEMO,
                initialUser = LocalUserDataSource.DEMO_PROSPECTO,
                initialKioscoCountdownSeconds = 5,
                initialKioscoInactivitySeconds = 45
            )
            val vm = KioscoViewModel(
                authRepository = AuthRepository(FakeAuthApi(), LocalUserDataSource(), storage, CoroutineScope(dispatcher)),
                eventoRepository = EventoRepository(null, null, null, storage, CoroutineScope(dispatcher)),
                sessionStorage = storage,
                tickMillis = 1_000L
            )
            runCurrent()

            assertEquals(KioscoPhase.BIENVENIDA, vm.uiState.value.phase)

            vm.abrirExploradorCarreras()
            assertEquals(KioscoPhase.EXPLORAR_CARRERAS, vm.uiState.value.phase)

            vm.iniciarAutoRegistro("Ingeniería en Informática")
            assertEquals(KioscoPhase.FORMULARIO, vm.uiState.value.phase)
            assertEquals("Ingeniería en Informática", vm.uiState.value.selectedCarreraParaFormulario)

            val sessionKeyBeforeSave = vm.uiState.value.formSessionKey
            vm.onRegistroCompletado(
                KioscoRegistroResumen(
                    nombrePostulante = "Camila Valenzuela",
                    sedeInteres = "Viña del Mar",
                    carreras = listOf("Ingeniería en Informática")
                )
            )
            assertEquals(KioscoPhase.CONFIRMACION, vm.uiState.value.phase)
            assertEquals(5, vm.uiState.value.confirmationSecondsRemaining)
            assertEquals(1, vm.uiState.value.registrosEnSesionKiosco)

            // Avanza 3 segundos: sigue en confirmación con 2 s restantes
            advanceTimeBy(3_000L)
            runCurrent()
            assertEquals(KioscoPhase.CONFIRMACION, vm.uiState.value.phase)
            assertEquals(2, vm.uiState.value.confirmationSecondsRemaining)

            // Avanza 2 segundos más: llega a 0 y auto-resetea limpio a BIENVENIDA
            advanceTimeBy(2_000L)
            runCurrent()
            assertEquals(KioscoPhase.BIENVENIDA, vm.uiState.value.phase)
            assertNull(vm.uiState.value.ultimoRegistro)
            assertNull(vm.uiState.value.selectedCarreraParaFormulario)
            assertTrue(vm.uiState.value.formSessionKey > sessionKeyBeforeSave)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun inactividad_muestraAvisoYReiniciaSiNoRespondeOCancelaSiConfirmaSigoAqui() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val storage = InMemorySessionStorage(
                defaultAppMode = AppMode.LOCAL_DEMO,
                initialUser = LocalUserDataSource.DEMO_PROSPECTO,
                initialKioscoCountdownSeconds = 10,
                initialKioscoInactivitySeconds = 45
            )
            val vm = KioscoViewModel(
                authRepository = AuthRepository(FakeAuthApi(), LocalUserDataSource(), storage, CoroutineScope(dispatcher)),
                eventoRepository = EventoRepository(null, null, null, storage, CoroutineScope(dispatcher)),
                sessionStorage = storage,
                inactivityPromptDurationSeconds = 10,
                tickMillis = 1_000L
            )
            runCurrent()

            // Caso A: el postulante confirma "Sí, sigo aquí" al ver el aviso
            vm.iniciarAutoRegistro(null)
            assertEquals(KioscoPhase.FORMULARIO, vm.uiState.value.phase)

            advanceTimeBy(45_000L)
            runCurrent()
            assertTrue(vm.uiState.value.showInactivityPrompt)
            assertEquals(10, vm.uiState.value.inactivityPromptSecondsRemaining)

            advanceTimeBy(4_000L)
            runCurrent()
            assertEquals(6, vm.uiState.value.inactivityPromptSecondsRemaining)

            vm.confirmarSigoAqui()
            runCurrent()
            assertFalse(vm.uiState.value.showInactivityPrompt)
            assertEquals(KioscoPhase.FORMULARIO, vm.uiState.value.phase)

            // Caso B: el postulante se retira y no responde durante 45 s + 10 s de aviso -> auto-reset
            advanceTimeBy(45_000L)
            runCurrent()
            assertTrue(vm.uiState.value.showInactivityPrompt)

            advanceTimeBy(10_000L)
            runCurrent()
            assertFalse(vm.uiState.value.showInactivityPrompt)
            assertEquals(KioscoPhase.BIENVENIDA, vm.uiState.value.phase)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
