package com.therionlabs.captura_digital_v2.ui.kiosco.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.therionlabs.captura_digital_v2.data.model.Evento
import com.therionlabs.captura_digital_v2.ui.theme.DuocAmarillo
import com.therionlabs.captura_digital_v2.ui.theme.DuocAzul
import com.therionlabs.captura_digital_v2.util.EventoDateUtils
import com.therionlabs.captura_digital_v2.util.KioscoPinUtils

/**
 * Diálogo modal con teclado numérico de 4 dígitos para administración discreta del tótem.
 * Una vez validado el PIN, habilita opciones según rol:
 * - CAPTADOR / ADMINISTRATIVO: Salir a Inicio (manteniendo sesión y capturas), Cambiar evento o Cerrar sesión.
 * - PROSPECTO: Cambiar evento del tótem o Cerrar sesión.
 */
@Composable
fun KioscoPinDialog(
    pinInput: String,
    pinError: String?,
    isPinVerifiedMenuOpen: Boolean,
    showEventSelectorDialog: Boolean,
    canExitToInicio: Boolean,
    isDemoFallbackPinActive: Boolean,
    activeEventId: String,
    activeEventName: String,
    availableEvents: List<Evento>,
    onDigitClick: (String) -> Unit,
    onBackspaceClick: () -> Unit,
    onClearClick: () -> Unit,
    onDismiss: () -> Unit,
    onExitToInicio: () -> Unit,
    onOpenEventSelector: () -> Unit,
    onCloseEventSelector: () -> Unit,
    onSelectEvent: (String) -> Unit,
    onLogout: () -> Unit
) {
    if (showEventSelectorDialog && isPinVerifiedMenuOpen) {
        AlertDialog(
            onDismissRequest = onCloseEventSelector,
            title = {
                Text(
                    text = "Cambiar Evento del Tótem",
                    fontWeight = FontWeight.Bold,
                    color = DuocAzul
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Todos los registros del kiosco se asociarán al evento que selecciones:",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.DarkGray
                    )
                    if (availableEvents.isEmpty()) {
                        Text(
                            text = "No hay eventos activos disponibles.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Gray
                        )
                    } else {
                        availableEvents.forEach { evento ->
                            val selected = evento.id == activeEventId
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectEvent(evento.id) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) DuocAzul.copy(alpha = 0.08f) else Color(0xFFF8FAFC),
                                border = if (selected) BorderStroke(1.5.dp, DuocAzul) else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = evento.nombre,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = DuocAzul
                                        )
                                        Text(
                                            text = "${evento.sedeAsociada} • ${evento.ubicacion}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.DarkGray
                                        )
                                        Text(
                                            text = EventoDateUtils.formatDateRange(evento.fechaInicio, evento.fechaFin),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.Gray
                                        )
                                    }
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Seleccionado",
                                            tint = DuocAzul
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onCloseEventSelector) {
                    Text("Volver", color = DuocAzul, fontWeight = FontWeight.Bold)
                }
            },
            shape = RoundedCornerShape(16.dp)
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Surface(
                shape = CircleShape,
                color = DuocAzul.copy(alpha = 0.1f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = DuocAzul
                    )
                }
            }
        },
        title = {
            Text(
                text = if (isPinVerifiedMenuOpen) "Control del Tótem" else "Acceso de Captador",
                fontWeight = FontWeight.Bold,
                color = DuocAzul,
                textAlign = TextAlign.Center
            )
        },
        text = {
            if (isPinVerifiedMenuOpen) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Evento activo: $activeEventName",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = DuocAzul
                    )

                    if (canExitToInicio) {
                        Button(
                            onClick = onExitToInicio,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = DuocAzul)
                        ) {
                            Text("Salir a Inicio (Desbloquear)")
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenEventSelector,
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, DuocAzul)
                    ) {
                        Text("Cambiar evento del tótem", color = DuocAzul, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = onLogout,
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                    ) {
                        Text(
                            text = "Cerrar sesión",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Ingresa el PIN de 4 dígitos para administrar o salir del Modo Kiosco.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.DarkGray,
                        textAlign = TextAlign.Center
                    )

                    if (isDemoFallbackPinActive) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = DuocAmarillo.copy(alpha = 0.25f)
                        ) {
                            Text(
                                text = "Cuenta Prospecto Demo: PIN por defecto ${KioscoPinUtils.DEFAULT_DEMO_PIN}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DuocAzul,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 4 indicadores circulares de PIN
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(KioscoPinUtils.PIN_LENGTH) { index ->
                            val filled = index < pinInput.length
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(if (filled) DuocAzul else Color.Transparent)
                                    .border(
                                        width = 2.dp,
                                        color = if (pinError != null) MaterialTheme.colorScheme.error else DuocAzul,
                                        shape = CircleShape
                                    )
                            )
                        }
                    }

                    if (!pinError.isNullOrBlank()) {
                        Text(
                            text = pinError,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(Modifier.height(2.dp))

                    // Teclado numérico 3x4
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("C", "0", "⌫")
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { key ->
                                    val isAction = key == "C" || key == "⌫"
                                    OutlinedButton(
                                        onClick = {
                                            when (key) {
                                                "C" -> onClearClick()
                                                "⌫" -> onBackspaceClick()
                                                else -> onDigitClick(key)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(0.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isAction) Color.LightGray else DuocAzul.copy(alpha = 0.35f)
                                        )
                                    ) {
                                        Text(
                                            text = key,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isAction) Color.DarkGray else DuocAzul
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = DuocAzul, fontWeight = FontWeight.SemiBold)
            }
        },
        shape = RoundedCornerShape(18.dp)
    )
}
