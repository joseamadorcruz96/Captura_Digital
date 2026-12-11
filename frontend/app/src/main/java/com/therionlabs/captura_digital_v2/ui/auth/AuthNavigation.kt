package com.therionlabs.captura_digital_v2.ui.auth

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.therionlabs.captura_digital_v2.CapturaDigitalApp
import com.therionlabs.captura_digital_v2.data.local.DemoSeedGenerator
import com.therionlabs.captura_digital_v2.data.local.PersistedSession
import com.therionlabs.captura_digital_v2.data.model.User
import com.therionlabs.captura_digital_v2.data.model.UserRole
import com.therionlabs.captura_digital_v2.data.repository.AuthRepository
import com.therionlabs.captura_digital_v2.data.repository.EventoRepository
import com.therionlabs.captura_digital_v2.ui.capturas.CapturasRoute
import com.therionlabs.captura_digital_v2.ui.components.OfflineStatusBanner
import com.therionlabs.captura_digital_v2.ui.components.rememberIsOnline
import com.therionlabs.captura_digital_v2.ui.dashboard.DashboardRoute
import com.therionlabs.captura_digital_v2.ui.eventos.EventosRoute
import com.therionlabs.captura_digital_v2.ui.formularioModal.StepFormRoute
import com.therionlabs.captura_digital_v2.ui.help.HelpScreen
import com.therionlabs.captura_digital_v2.ui.inicio.InicioRoute
import com.therionlabs.captura_digital_v2.ui.kiosco.KioscoRoute
import com.therionlabs.captura_digital_v2.ui.usuarios.UsuariosRoute

private fun destinationForSession(session: PersistedSession): String {
    val user = session.user ?: return "login"
    return if (user.role == UserRole.PROSPECTO || session.isKioscoLocked) {
        "kiosco"
    } else {
        "menu"
    }
}

private fun destinationForRole(role: UserRole, isKioscoLocked: Boolean = false): String {
    return if (role == UserRole.PROSPECTO || isKioscoLocked) "kiosco" else "menu"
}

@Composable
fun AuthNavigation(
    onLoginSuccess: () -> Unit,
    authRepository: AuthRepository? = remember { CapturaDigitalApp.containerOrNull()?.authRepository },
    eventoRepository: EventoRepository? = remember { CapturaDigitalApp.containerOrNull()?.eventoRepository }
) {
    val isOnline = rememberIsOnline()

    if (authRepository != null) {
        val isSessionLoaded by authRepository.isSessionLoaded.collectAsStateWithLifecycle()
        val sessionState by authRepository.sessionState.collectAsStateWithLifecycle()
        val activeEvent by if (eventoRepository != null) {
            eventoRepository.observeEventoActivo().collectAsStateWithLifecycle(initialValue = null)
        } else {
            remember { androidx.compose.runtime.mutableStateOf(null) }
        }

        if (!isSessionLoaded) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DuocAzul)
            }
            return
        }

        val initialDestination = remember(isSessionLoaded) {
            destinationForSession(sessionState)
        }

        AuthNavHost(
            startDestination = initialDestination,
            isOnline = isOnline,
            onLoginSuccess = onLoginSuccess,
            sessionUser = sessionState.user,
            isKioscoLocked = sessionState.isKioscoLocked,
            activeEventId = activeEvent?.id ?: sessionState.activeEventId ?: DemoSeedGenerator.DEFAULT_EVENT_ID
        )
    } else {
        AuthNavHost(
            startDestination = "login",
            isOnline = isOnline,
            onLoginSuccess = onLoginSuccess,
            sessionUser = null,
            isKioscoLocked = false,
            activeEventId = DemoSeedGenerator.DEFAULT_EVENT_ID
        )
    }
}

@Composable
private fun KioscoRouteGuard(
    isKioscoRestricted: Boolean,
    navController: NavHostController,
    content: @Composable () -> Unit
) {
    if (isKioscoRestricted) {
        LaunchedEffect(Unit) {
            navController.navigate("kiosco") {
                popUpTo(0) { inclusive = true }
            }
        }
    } else {
        content()
    }
}

@Composable
private fun AuthNavHost(
    startDestination: String,
    isOnline: Boolean,
    onLoginSuccess: () -> Unit,
    sessionUser: User?,
    isKioscoLocked: Boolean,
    activeEventId: String
) {
    val navController = rememberNavController()
    val isKioscoRestricted = sessionUser?.role == UserRole.PROSPECTO || isKioscoLocked

    Column(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.weight(1f)
        ) {
            composable("login") {
                LoginRoute(
                    onLoginSuccess = { user ->
                        onLoginSuccess()
                        navController.navigate(destinationForRole(user.role, isKioscoLocked)) {
                            popUpTo("login") { inclusive = true }
                        }
                    },
                    onForgotPassword = { navController.navigate("recover") }
                )
            }

            composable("recover") {
                RecoverRoute(onBack = { navController.popBackStack() })
            }

            // Pantalla de Inicio oficial (CAPTADOR / ADMINISTRATIVO) - inaccesible bajo bloqueo Kiosco o rol PROSPECTO
            composable("menu") {
                KioscoRouteGuard(isKioscoRestricted = isKioscoRestricted, navController = navController) {
                    InicioRoute(
                        onNewCapture = { navController.navigate("formulario") },
                        onViewCapturas = { navController.navigate("capturas") },
                        onDashboard = { navController.navigate("dashboard") },
                        onManageEventos = {
                            if (sessionUser?.role == UserRole.ADMINISTRATIVO) {
                                navController.navigate("eventos")
                            }
                        },
                        onActivateKiosco = {
                            navController.navigate("kiosco") {
                                popUpTo("menu") { inclusive = true }
                            }
                        },
                        onHelp = { navController.navigate("help") },
                        onLogout = {
                            navController.navigate("login") {
                                popUpTo("menu") { inclusive = true }
                            }
                        }
                    )
                }
            }

            // Modo Kiosco / Auto-registro completo (PROSPECTO o CAPTADOR/ADMIN bloqueado con PIN)
            composable("kiosco") {
                KioscoRoute(
                    onExitToInicio = {
                        navController.navigate("menu") {
                            popUpTo("kiosco") { inclusive = true }
                        }
                    },
                    onLogout = {
                        navController.navigate("login") {
                            popUpTo("kiosco") { inclusive = true }
                        }
                    }
                )
            }

            // Vista consolidada de Mis Capturas y Borradores
            composable("capturas") {
                KioscoRouteGuard(isKioscoRestricted = isKioscoRestricted, navController = navController) {
                    CapturasRoute(
                        onNewCapture = { navController.navigate("formulario") },
                        onResumeBorrador = { borradorId ->
                            navController.navigate("formulario?borradorId=$borradorId")
                        },
                        onEditProspecto = { prospectoId ->
                            navController.navigate("formulario?prospectoId=$prospectoId")
                        },
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            // Pantalla de Captura Modal Stepper del Cupón Duoc UC
            composable(
                route = "formulario?borradorId={borradorId}&prospectoId={prospectoId}",
                arguments = listOf(
                    navArgument("borradorId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("prospectoId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { backStackEntry ->
                KioscoRouteGuard(isKioscoRestricted = isKioscoRestricted, navController = navController) {
                    val borradorId = backStackEntry.arguments?.getString("borradorId")
                    val prospectoId = backStackEntry.arguments?.getString("prospectoId")
                    StepFormRoute(
                        eventoId = activeEventId,
                        borradorId = borradorId,
                        prospectoId = prospectoId,
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable("help") {
                KioscoRouteGuard(isKioscoRestricted = isKioscoRestricted, navController = navController) {
                    HelpScreen(onBack = { navController.popBackStack() })
                }
            }

            composable("dashboard") {
                KioscoRouteGuard(isKioscoRestricted = isKioscoRestricted, navController = navController) {
                    DashboardRoute(
                        onBack = { navController.popBackStack() },
                        onUsuarios = { navController.navigate("usuarios") },
                        onEventos = {
                            if (sessionUser?.role == UserRole.ADMINISTRATIVO) {
                                navController.navigate("eventos")
                            }
                        }
                    )
                }
            }

            composable("usuarios") {
                KioscoRouteGuard(isKioscoRestricted = isKioscoRestricted, navController = navController) {
                    UsuariosRoute(onBack = { navController.popBackStack() })
                }
            }

            composable("eventos") {
                KioscoRouteGuard(isKioscoRestricted = isKioscoRestricted, navController = navController) {
                    if (sessionUser?.role == UserRole.ADMINISTRATIVO) {
                        EventosRoute(onBack = { navController.popBackStack() })
                    } else {
                        LaunchedEffect(Unit) {
                            navController.popBackStack()
                        }
                    }
                }
            }
        }
        if (!isKioscoRestricted) {
            OfflineStatusBanner(isOnline = isOnline)
        }
    }
}
