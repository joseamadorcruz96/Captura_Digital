package com.therionlabs.captura_digital_v2.ui.kiosco

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.therionlabs.captura_digital_v2.CapturaDigitalApp
import com.therionlabs.captura_digital_v2.data.model.Carrera
import com.therionlabs.captura_digital_v2.data.model.CatalogoDuoc
import com.therionlabs.captura_digital_v2.data.model.NivelAcademico
import com.therionlabs.captura_digital_v2.data.repository.AuthRepository
import com.therionlabs.captura_digital_v2.di.rememberAppViewModel
import com.therionlabs.captura_digital_v2.ui.components.DuocButton
import com.therionlabs.captura_digital_v2.ui.components.DuocCard
import com.therionlabs.captura_digital_v2.ui.components.DuocHeader
import com.therionlabs.captura_digital_v2.ui.components.DuocOutlinedButton
import com.therionlabs.captura_digital_v2.ui.formularioModal.StepFormScreen
import com.therionlabs.captura_digital_v2.ui.formularioModal.StepFormUiState
import com.therionlabs.captura_digital_v2.ui.formularioModal.StepFormViewModel
import com.therionlabs.captura_digital_v2.ui.formularioModal.components.CedulaScannerSheet
import com.therionlabs.captura_digital_v2.ui.kiosco.components.KioscoPinDialog
import com.therionlabs.captura_digital_v2.ui.theme.DuocAmarillo
import com.therionlabs.captura_digital_v2.ui.theme.DuocAzul
import com.therionlabs.captura_digital_v2.ui.theme.DuocAzulMedio
import com.therionlabs.captura_digital_v2.ui.theme.ExitoVerde
import com.therionlabs.captura_digital_v2.ui.theme.FondoClaro
import com.therionlabs.captura_digital_v2.util.KioscoLockTaskHelper
import com.therionlabs.captura_digital_v2.util.KioscoQrGenerator

@Composable
fun KioscoRoute(
    kioscoViewModel: KioscoViewModel = rememberAppViewModel { container ->
        if (container != null) {
            KioscoViewModel(
                authRepository = container.authRepository,
                eventoRepository = container.eventoRepository,
                sessionStorage = container.sessionStorage
            )
        } else {
            KioscoViewModel()
        }
    },
    stepFormViewModel: StepFormViewModel = rememberAppViewModel { container ->
        if (container != null) {
            StepFormViewModel(
                repository = container.prospectoRepository,
                eventoRepository = container.eventoRepository,
                borradorRepository = container.borradorRepository,
                localidadesDataSource = container.catalogoLocalidadesDataSource,
                isKioscoMode = true
            )
        } else {
            StepFormViewModel(
                repository = com.therionlabs.captura_digital_v2.data.repository.ProspectoRepository(),
                isKioscoMode = true
            )
        }
    },
    onExitToInicio: () -> Unit,
    onLogout: () -> Unit
) {
    val uiState by kioscoViewModel.uiState.collectAsStateWithLifecycle()
    val formUiState by stepFormViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showScannerSheet by remember { mutableStateOf(false) }
    var permissionDeniedBanner by remember { mutableStateOf<String?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedBanner = null
            showScannerSheet = true
        } else {
            permissionDeniedBanner = "Permiso de cámara denegado. Puedes ingresar tu RUT manualmente."
        }
    }

    val activeCaptadorId = uiState.user?.id
        ?: CapturaDigitalApp.containerOrNull()?.authRepository?.getCurrentUser()?.id
        ?: AuthRepository().getCurrentUser().id

    // Cada vez que inicia una nueva sesión de formulario (o se limpia por reset/timeout), resetea PII en memoria
    LaunchedEffect(uiState.formSessionKey, uiState.phase, uiState.activeEventId) {
        if (uiState.phase == KioscoPhase.FORMULARIO) {
            permissionDeniedBanner = null
            stepFormViewModel.resetFormulario()
            stepFormViewModel.inicializarCaptura(
                captadorId = activeCaptadorId,
                eventoId = uiState.activeEventId,
                isKioscoMode = true,
                carreraPreseleccionada = uiState.selectedCarreraParaFormulario
            )
        } else {
            // Al volver a Bienvenida o Confirmación aseguramos cero PII en memoria del formulario
            stepFormViewModel.resetFormulario()
        }
    }

    // Cuando StepForm guarda exitosamente en Room (PENDING_SYNC), pasar a Estado 3 Confirmación + QR
    LaunchedEffect(formUiState.saveSuccess) {
        if (formUiState.saveSuccess && uiState.phase == KioscoPhase.FORMULARIO) {
            val carreras = listOfNotNull(
                formUiState.savedCarreraPrioridad1.takeIf { it.isNotBlank() },
                formUiState.savedCarreraPrioridad2?.takeIf { it.isNotBlank() },
                formUiState.savedCarreraPrioridad3?.takeIf { it.isNotBlank() }
            )
            val resumen = KioscoRegistroResumen(
                nombrePostulante = formUiState.savedProspectoNombre.ifBlank { "Postulante" },
                sedeInteres = formUiState.savedSedeInteres,
                carreras = carreras
            )
            stepFormViewModel.resetFormulario()
            kioscoViewModel.onRegistroCompletado(resumen)
        }
    }

    // Bloqueo estricto del botón Atrás del sistema según la fase activa
    BackHandler(enabled = true) {
        when (uiState.phase) {
            KioscoPhase.BIENVENIDA,
            KioscoPhase.CONFIRMACION -> {
                // Bloqueado sin PIN de captador
            }
            KioscoPhase.EXPLORAR_CARRERAS -> kioscoViewModel.volverABienvenida()
            KioscoPhase.FORMULARIO -> kioscoViewModel.solicitarCancelarFormulario()
        }
    }

    if (showScannerSheet && uiState.phase == KioscoPhase.FORMULARIO) {
        CedulaScannerSheet(
            onCedulaDetected = { result ->
                showScannerSheet = false
                kioscoViewModel.registrarInteraccionUsuario()
                stepFormViewModel.onCedulaScanned(result)
            },
            onDismiss = { showScannerSheet = false }
        )
    }

    KioscoScreen(
        uiState = uiState,
        formUiState = formUiState,
        permissionBannerMessage = permissionDeniedBanner,
        onStartRegistration = { kioscoViewModel.iniciarAutoRegistro(null) },
        onExploreCarreras = kioscoViewModel::abrirExploradorCarreras,
        onSelectCarreraParaRegistro = { carrera -> kioscoViewModel.iniciarAutoRegistro(carrera.nombre) },
        onBackToBienvenida = kioscoViewModel::volverABienvenida,
        onUserInteraction = kioscoViewModel::registrarInteraccionUsuario,
        onConfirmStillHere = kioscoViewModel::confirmarSigoAqui,
        onRequestCancelForm = kioscoViewModel::solicitarCancelarFormulario,
        onDismissCancelForm = kioscoViewModel::descartarCancelarFormulario,
        onConfirmCancelForm = {
            stepFormViewModel.resetFormulario()
            kioscoViewModel.confirmarCancelarFormulario()
        },
        onFinishConfirmationNow = {
            stepFormViewModel.resetFormulario()
            kioscoViewModel.finalizarConfirmacionYReiniciar()
        },
        onOpenPinDialog = kioscoViewModel::abrirDialogoPin,
        onDismissPinDialog = kioscoViewModel::cerrarDialogoPin,
        onPinDigitClick = kioscoViewModel::onPinDigitInput,
        onPinBackspaceClick = kioscoViewModel::onPinBackspace,
        onPinClearClick = kioscoViewModel::onPinClear,
        onOpenEventSelector = kioscoViewModel::abrirSelectorEventoTotem,
        onCloseEventSelector = kioscoViewModel::cerrarSelectorEventoTotem,
        onSelectTotemEvent = kioscoViewModel::seleccionarEventoTotem,
        onExitToInicio = {
            KioscoLockTaskHelper.stopLockTaskSafely(context)
            kioscoViewModel.desbloquearYSalirAInicio(onUnlocked = onExitToInicio)
        },
        onLogout = {
            KioscoLockTaskHelper.stopLockTaskSafely(context)
            kioscoViewModel.cerrarSesionDesdeKiosco(onLoggedOut = onLogout)
        },
        onScanCedulaClick = {
            kioscoViewModel.registrarInteraccionUsuario()
            val hasCamera = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCamera) {
                permissionDeniedBanner = null
                showScannerSheet = true
            } else {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        },
        onStepSelected = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.goToStep(it)
        },
        onNextStep = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.nextStep()
        },
        onPreviousStep = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.previousStep()
        },
        onConsentimientoChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onConsentimientoChange(it)
        },
        onFirmaChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onFirmaChange(it)
        },
        onRutChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onRutChange(it)
        },
        onNombresChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onNombresChange(it)
        },
        onApellidosChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onApellidosChange(it)
        },
        onGeneroChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onGeneroChange(it)
        },
        onFechaNacimientoChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onFechaNacimientoChange(it)
        },
        onComunaResidenciaChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onComunaResidenciaChange(it)
        },
        onSelectComunaResidencia = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onSelectComunaResidencia(it)
        },
        onCelularChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onCelularChange(it)
        },
        onEmailChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onEmailChange(it)
        },
        onSituacionAcademicaChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onSituacionAcademicaChange(it)
        },
        onSituacionAcademicaOtroChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onSituacionAcademicaOtroChange(it)
        },
        onEstablecimientoChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onEstablecimientoChange(it)
        },
        onSelectEstablecimiento = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onSelectEstablecimiento(it)
        },
        onComunaEstablecimientoChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onComunaEstablecimientoChange(it)
        },
        onSelectComunaEstablecimiento = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onSelectComunaEstablecimiento(it)
        },
        onJornadaChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onJornadaChange(it)
        },
        onSedeChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onSedeChange(it)
        },
        onNivelInteresChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onNivelInteresChange(it)
        },
        onPerfilMotivacionalChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onPerfilMotivacionalChange(it)
        },
        onEscuelaSeleccionadaChange = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onEscuelaSeleccionadaChange(it)
        },
        onCarrera1Change = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onCarrera1Change(it)
        },
        onCarrera2Change = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onCarrera2Change(it)
        },
        onCarrera3Change = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.onCarrera3Change(it)
        },
        onGuardarFormulario = {
            kioscoViewModel.registrarInteraccionUsuario()
            stepFormViewModel.guardar(
                captadorId = activeCaptadorId,
                eventoId = uiState.activeEventId
            )
        }
    )
}

@Composable
fun KioscoScreen(
    uiState: KioscoUiState,
    formUiState: StepFormUiState,
    permissionBannerMessage: String?,
    onStartRegistration: () -> Unit,
    onExploreCarreras: () -> Unit,
    onSelectCarreraParaRegistro: (Carrera) -> Unit,
    onBackToBienvenida: () -> Unit,
    onUserInteraction: () -> Unit,
    onConfirmStillHere: () -> Unit,
    onRequestCancelForm: () -> Unit,
    onDismissCancelForm: () -> Unit,
    onConfirmCancelForm: () -> Unit,
    onFinishConfirmationNow: () -> Unit,
    onOpenPinDialog: () -> Unit,
    onDismissPinDialog: () -> Unit,
    onPinDigitClick: (String) -> Unit,
    onPinBackspaceClick: () -> Unit,
    onPinClearClick: () -> Unit,
    onOpenEventSelector: () -> Unit,
    onCloseEventSelector: () -> Unit,
    onSelectTotemEvent: (String) -> Unit,
    onExitToInicio: () -> Unit,
    onLogout: () -> Unit,
    onScanCedulaClick: () -> Unit,
    onStepSelected: (com.therionlabs.captura_digital_v2.ui.formularioModal.FormStep) -> Unit,
    onNextStep: () -> Unit,
    onPreviousStep: () -> Unit,
    onConsentimientoChange: (Boolean) -> Unit,
    onFirmaChange: (String?) -> Unit,
    onRutChange: (String) -> Unit,
    onNombresChange: (String) -> Unit,
    onApellidosChange: (String) -> Unit,
    onGeneroChange: (com.therionlabs.captura_digital_v2.data.model.Genero) -> Unit,
    onFechaNacimientoChange: (String) -> Unit,
    onComunaResidenciaChange: (String) -> Unit,
    onSelectComunaResidencia: (String) -> Unit,
    onCelularChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onSituacionAcademicaChange: (com.therionlabs.captura_digital_v2.data.model.SituacionAcademica) -> Unit,
    onSituacionAcademicaOtroChange: (String) -> Unit,
    onEstablecimientoChange: (String) -> Unit,
    onSelectEstablecimiento: (com.therionlabs.captura_digital_v2.data.local.EstablecimientoItem) -> Unit,
    onComunaEstablecimientoChange: (String) -> Unit,
    onSelectComunaEstablecimiento: (String) -> Unit,
    onJornadaChange: (com.therionlabs.captura_digital_v2.data.model.Jornada) -> Unit,
    onSedeChange: (String) -> Unit,
    onNivelInteresChange: (com.therionlabs.captura_digital_v2.data.model.NivelInteres) -> Unit,
    onPerfilMotivacionalChange: (com.therionlabs.captura_digital_v2.data.model.PerfilMotivacional) -> Unit,
    onEscuelaSeleccionadaChange: (String) -> Unit,
    onCarrera1Change: (String) -> Unit,
    onCarrera2Change: (String) -> Unit,
    onCarrera3Change: (String) -> Unit,
    onGuardarFormulario: () -> Unit
) {
    when (uiState.phase) {
        KioscoPhase.BIENVENIDA -> KioscoBienvenidaContent(
            uiState = uiState,
            onStartRegistration = onStartRegistration,
            onExploreCarreras = onExploreCarreras,
            onRequestAdminPin = onOpenPinDialog
        )

        KioscoPhase.EXPLORAR_CARRERAS -> KioscoCarrerasExplorerContent(
            onBack = onBackToBienvenida,
            onSelectCarrera = onSelectCarreraParaRegistro,
            onUserInteraction = onUserInteraction
        )

        KioscoPhase.FORMULARIO -> StepFormScreen(
            uiState = formUiState,
            permissionBannerMessage = permissionBannerMessage,
            onStepSelected = onStepSelected,
            onNextStep = onNextStep,
            onPreviousStep = onPreviousStep,
            onConsentimientoChange = onConsentimientoChange,
            onFirmaChange = onFirmaChange,
            onScanCedulaClick = onScanCedulaClick,
            onRutChange = onRutChange,
            onNombresChange = onNombresChange,
            onApellidosChange = onApellidosChange,
            onGeneroChange = onGeneroChange,
            onFechaNacimientoChange = onFechaNacimientoChange,
            onComunaResidenciaChange = onComunaResidenciaChange,
            onSelectComunaResidencia = onSelectComunaResidencia,
            onCelularChange = onCelularChange,
            onEmailChange = onEmailChange,
            onSituacionAcademicaChange = onSituacionAcademicaChange,
            onSituacionAcademicaOtroChange = onSituacionAcademicaOtroChange,
            onEstablecimientoChange = onEstablecimientoChange,
            onSelectEstablecimiento = onSelectEstablecimiento,
            onComunaEstablecimientoChange = onComunaEstablecimientoChange,
            onSelectComunaEstablecimiento = onSelectComunaEstablecimiento,
            onJornadaChange = onJornadaChange,
            onSedeChange = onSedeChange,
            onNivelInteresChange = onNivelInteresChange,
            onPerfilMotivacionalChange = onPerfilMotivacionalChange,
            onEscuelaSeleccionadaChange = onEscuelaSeleccionadaChange,
            onCarrera1Change = onCarrera1Change,
            onCarrera2Change = onCarrera2Change,
            onCarrera3Change = onCarrera3Change,
            onGuardar = onGuardarFormulario,
            onReset = {},
            onBack = onRequestCancelForm,
            onUserInteraction = onUserInteraction
        )

        KioscoPhase.CONFIRMACION -> KioscoConfirmacionContent(
            resumen = uiState.ultimoRegistro,
            secondsRemaining = uiState.confirmationSecondsRemaining,
            progress = uiState.confirmationProgress,
            onFinishNow = onFinishConfirmationNow
        )
    }

    // Diálogo: Confirmación al cancelar formulario en Modo Kiosco
    if (uiState.showCancelFormDialog) {
        AlertDialog(
            onDismissRequest = onDismissCancelForm,
            title = {
                Text("¿Cancelar tu registro?", fontWeight = FontWeight.Bold, color = DuocAzul)
            },
            text = {
                Text(
                    "Si cancelas ahora, los datos que ingresaste se borrarán de la pantalla para proteger tu privacidad."
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmCancelForm,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Sí, cancelar y borrar")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCancelForm) {
                    Text("Seguir completando", color = DuocAzul, fontWeight = FontWeight.SemiBold)
                }
            },
            shape = RoundedCornerShape(16.dp)
        )
    }

    // Diálogo: Timeout por inactividad ("¿Sigues ahí?" con countdown 10 s)
    if (uiState.showInactivityPrompt) {
        AlertDialog(
            onDismissRequest = onConfirmStillHere,
            title = {
                Text("¿Sigues ahí?", fontWeight = FontWeight.Bold, color = DuocAzul)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Para cuidar tus datos personales, esta pantalla se reiniciará automáticamente en ${uiState.inactivityPromptSecondsRemaining} s."
                    )
                    LinearProgressIndicator(
                        progress = { (uiState.inactivityPromptSecondsRemaining / 10f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = DuocAmarillo,
                        trackColor = Color(0xFFE2E8F0)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmStillHere,
                    colors = ButtonDefaults.buttonColors(containerColor = DuocAzul)
                ) {
                    Text("Sí, sigo aquí")
                }
            },
            dismissButton = {
                TextButton(onClick = onConfirmCancelForm) {
                    Text("Salir y limpiar", color = Color.DarkGray)
                }
            },
            shape = RoundedCornerShape(16.dp)
        )
    }

    // Diálogo de PIN del captador (acceso discreto desde Bienvenida)
    if (uiState.showPinDialog) {
        KioscoPinDialog(
            pinInput = uiState.pinInput,
            pinError = uiState.pinError,
            isPinVerifiedMenuOpen = uiState.isPinVerifiedMenuOpen,
            showEventSelectorDialog = uiState.showEventSelectorDialog,
            canExitToInicio = uiState.canExitToInicio,
            isDemoFallbackPinActive = uiState.isDemoFallbackPinActive,
            activeEventId = uiState.activeEventId,
            activeEventName = uiState.activeEventName,
            availableEvents = uiState.availableEvents,
            onDigitClick = onPinDigitClick,
            onBackspaceClick = onPinBackspaceClick,
            onClearClick = onPinClearClick,
            onDismiss = onDismissPinDialog,
            onExitToInicio = onExitToInicio,
            onOpenEventSelector = onOpenEventSelector,
            onCloseEventSelector = onCloseEventSelector,
            onSelectEvent = onSelectTotemEvent,
            onLogout = onLogout
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KioscoBienvenidaContent(
    uiState: KioscoUiState,
    onStartRegistration: () -> Unit,
    onExploreCarreras: () -> Unit,
    onRequestAdminPin: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
    ) {
        // Header institucional Duoc UC con acceso discreto al diálogo PIN (long-press o candado sutil)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(DuocAzul, DuocAzulMedio)))
                .combinedClickable(
                    onClick = {},
                    onLongClick = onRequestAdminPin
                )
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 22.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = DuocAmarillo
                    ) {
                        Text(
                            text = "ADMISIÓN DUOC UC",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = DuocAzul,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    // Acceso discreto para el captador (baja prominencia visual)
                    IconButton(onClick = onRequestAdminPin) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Acceso de captador",
                            tint = Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "¡Construye tu futuro en Duoc UC!",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tótem de Auto-registro de Postulantes",
                    style = MaterialTheme.typography.bodyLarge,
                    color = DuocAmarillo,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Tarjeta del evento activo del tótem
                DuocCard(elevation = 2.dp, contentPadding = 18.dp) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "EVENTO ACTIVO",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray,
                            fontWeight = FontWeight.Bold
                        )
                        uiState.activeEvent?.let { evt ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = DuocAmarillo.copy(alpha = 0.35f)
                            ) {
                                Text(
                                    text = evt.tipo.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DuocAzul,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = uiState.activeEventName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = DuocAzul
                    )
                    uiState.activeEvent?.let { evt ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${evt.sedeAsociada} • ${evt.ubicacion}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.DarkGray
                        )
                    }
                }

                // Tarjeta principal de invitación
                DuocCard(elevation = 4.dp, contentPadding = 24.dp) {
                    Text(
                        text = "Recibe información de carreras, sedes y beneficios",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = DuocAzul
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Completa tus datos en menos de 2 minutos. Al finalizar podrás escanear un código QR para visitar Admisión Duoc UC en tu celular.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.DarkGray
                    )
                    Spacer(Modifier.height(22.dp))

                    Button(
                        onClick = onStartRegistration,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DuocAmarillo,
                            contentColor = DuocAzul
                        )
                    ) {
                        Text(
                            text = "Registrarme ahora",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    DuocOutlinedButton(
                        text = "Ver carreras disponibles",
                        onClick = onExploreCarreras,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    )
                }

                Text(
                    text = "Tus datos son protegidos conforme a la Ley N° 19.628 / 21.719 y la pantalla se limpia automáticamente al terminar.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun KioscoCarrerasExplorerContent(
    onBack: () -> Unit,
    onSelectCarrera: (Carrera) -> Unit,
    onUserInteraction: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedEscuelaId by remember { mutableStateOf<String?>(null) }
    var selectedNivel by remember { mutableStateOf<NivelAcademico?>(null) }

    val escuelasById = remember { CatalogoDuoc.escuelas.associateBy { it.id } }

    val filteredCarreras = remember(searchQuery, selectedEscuelaId, selectedNivel) {
        val q = searchQuery.trim().lowercase()
        CatalogoDuoc.carreras.filter { carrera ->
            val matchEscuela = selectedEscuelaId == null || carrera.escuelaId == selectedEscuelaId
            val matchNivel = selectedNivel == null || carrera.nivel == selectedNivel
            val matchQuery = q.isEmpty() ||
                carrera.nombre.lowercase().contains(q) ||
                (escuelasById[carrera.escuelaId]?.nombre?.lowercase()?.contains(q) == true)
            matchEscuela && matchNivel && matchQuery
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onUserInteraction()
                    }
                }
            }
    ) {
        DuocHeader(
            title = "Carreras Duoc UC",
            subtitle = "Explora nuestras 10 escuelas y elige la tuya",
            onBack = onBack,
            backText = "← Volver",
            showConnectivityStatus = false
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    onUserInteraction()
                    searchQuery = it
                },
                placeholder = { Text("Buscar carrera o escuela...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Filtros por nivel académico
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedNivel == null,
                    onClick = {
                        onUserInteraction()
                        selectedNivel = null
                    },
                    label = { Text("Todas (${CatalogoDuoc.carreras.size})") }
                )
                NivelAcademico.entries.forEach { nivel ->
                    FilterChip(
                        selected = selectedNivel == nivel,
                        onClick = {
                            onUserInteraction()
                            selectedNivel = if (selectedNivel == nivel) null else nivel
                        },
                        label = {
                            Text(if (nivel == NivelAcademico.PROFESIONAL) "Profesional" else "Técnico")
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DuocAzul,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            // Filtros por escuela
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedEscuelaId == null,
                        onClick = {
                            onUserInteraction()
                            selectedEscuelaId = null
                        },
                        label = { Text("Todas las escuelas") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DuocAmarillo,
                            selectedLabelColor = DuocAzul
                        )
                    )
                }
                items(CatalogoDuoc.escuelas, key = { it.id }) { escuela ->
                    FilterChip(
                        selected = selectedEscuelaId == escuela.id,
                        onClick = {
                            onUserInteraction()
                            selectedEscuelaId = if (selectedEscuelaId == escuela.id) null else escuela.id
                        },
                        label = { Text(escuela.nombre.removePrefix("Escuela de ")) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DuocAmarillo,
                            selectedLabelColor = DuocAzul
                        )
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (filteredCarreras.isEmpty()) {
                item {
                    DuocCard(elevation = 1.dp, contentPadding = 16.dp) {
                        Text(
                            text = "No encontramos carreras con ese filtro. Prueba limpiando la búsqueda.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Gray
                        )
                    }
                }
            } else {
                items(filteredCarreras, key = { it.id }) { carrera ->
                    val escuelaNombre = escuelasById[carrera.escuelaId]?.nombre ?: "Duoc UC"
                    DuocCard(elevation = 2.dp, contentPadding = 14.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (carrera.nivel == NivelAcademico.PROFESIONAL) {
                                        DuocAzul.copy(alpha = 0.1f)
                                    } else {
                                        DuocAmarillo.copy(alpha = 0.3f)
                                    }
                                ) {
                                    Text(
                                        text = carrera.nivel.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = DuocAzul,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = carrera.nombre,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = DuocAzul
                                )
                                Text(
                                    text = escuelaNombre,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.DarkGray
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { onSelectCarrera(carrera) },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, DuocAzul),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "Registrarme con esta carrera",
                                color = DuocAzul,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KioscoConfirmacionContent(
    resumen: KioscoRegistroResumen?,
    secondsRemaining: Int,
    progress: Float,
    onFinishNow: () -> Unit
) {
    val qrBitmap = remember {
        runCatching {
            KioscoQrGenerator.generateImageBitmap(
                content = KioscoQrGenerator.DUOC_ADMISION_URL,
                sizePx = 360
            )
        }.getOrNull()
    }
    val primerNombre = resumen?.nombrePostulante
        ?.trim()
        ?.split(" ")
        ?.firstOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: "Postulante"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FondoClaro)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(
            modifier = Modifier.widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            Surface(
                shape = CircleShape,
                color = ExitoVerde.copy(alpha = 0.15f),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Registro exitoso",
                        tint = ExitoVerde,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Text(
                text = "¡Gracias, $primerNombre!",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = DuocAzul,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Tu registro fue guardado correctamente. Pronto recibirás información de Admisión Duoc UC.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.DarkGray,
                textAlign = TextAlign.Center
            )

            // Resumen de sede y carreras seleccionadas
            if (resumen != null) {
                DuocCard(elevation = 2.dp, contentPadding = 16.dp) {
                    Text(
                        text = "RESUMEN DE TUS PREFERENCIAS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.Gray
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Sede de interés: ${resumen.sedeInteres}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = DuocAzul
                    )
                    if (resumen.carreras.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        resumen.carreras.forEachIndexed { idx, carrera ->
                            Text(
                                text = "${idx + 1}° prioridad: $carrera",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.DarkGray,
                                fontWeight = if (idx == 0) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // Código QR local apuntando a Admisión Duoc UC
            DuocCard(elevation = 3.dp, contentPadding = 18.dp) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Escanea con tu celular",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = DuocAzul
                    )
                    Text(
                        text = "Conoce mallas, becas y fechas de postulación en Admisión Duoc UC:",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.DarkGray,
                        textAlign = TextAlign.Center
                    )
                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, DuocAzul.copy(alpha = 0.2f))
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = "Código QR Admisión Duoc UC",
                                modifier = Modifier
                                    .padding(12.dp)
                                    .size(188.dp)
                            )
                        }
                    }
                    Text(
                        text = KioscoQrGenerator.DUOC_ADMISION_URL,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = DuocAzul
                    )
                }
            }

            // Cuenta regresiva visual + Finalizar ahora
            DuocCard(elevation = 1.dp, contentPadding = 16.dp) {
                Text(
                    text = "Reiniciando pantalla en ${secondsRemaining} s para el siguiente postulante...",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.DarkGray,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = DuocAzul,
                    trackColor = Color(0xFFE2E8F0)
                )
                Spacer(Modifier.height(14.dp))
                DuocButton(
                    text = "Finalizar ahora",
                    onClick = onFinishNow
                )
            }
        }
    }
}
