package com.therionlabs.captura_digital_v2.ui.kiosco.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.therionlabs.captura_digital_v2.data.model.Evento
import com.therionlabs.captura_digital_v2.ui.components.DuocTextField
import com.therionlabs.captura_digital_v2.ui.theme.DuocAmarillo
import com.therionlabs.captura_digital_v2.ui.theme.DuocAzul
import com.therionlabs.captura_digital_v2.util.KioscoPinUtils

/**
 * Diálogo de configuración rápida para activar el Modo Kiosco desde InicioScreen
 * (roles CAPTADOR y ADMINISTRATIVO).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun KioscoSetupDialog(
    activeEventId: String,
    activeEventName: String,
    availableEvents: List<Evento>,
    initialCountdownSeconds: Int = KioscoPinUtils.DEFAULT_COUNTDOWN_SECONDS,
    initialInactivitySeconds: Int = KioscoPinUtils.DEFAULT_INACTIVITY_SECONDS,
    onDismiss: () -> Unit,
    onConfirmActivate: (
        eventoId: String,
        pin: String,
        countdownSeconds: Int,
        inactivitySeconds: Int,
        enableScreenPinning: Boolean
    ) -> Unit
) {
    var selectedEventId by remember(activeEventId) { mutableStateOf(activeEventId) }
    var expandedEvent by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var countdownSeconds by remember(initialCountdownSeconds) {
        mutableIntStateOf(KioscoPinUtils.normalizeCountdownSeconds(initialCountdownSeconds))
    }
    var inactivitySeconds by remember(initialInactivitySeconds) {
        mutableIntStateOf(KioscoPinUtils.normalizeInactivitySeconds(initialInactivitySeconds))
    }
    var enableScreenPinning by remember { mutableStateOf(false) }

    val selectedEventName = availableEvents.firstOrNull { it.id == selectedEventId }?.nombre ?: activeEventName
    val pinValid = KioscoPinUtils.isValidPinFormat(pin)
    val pinsMatch = pinValid && pin == confirmPin

    val pinError = when {
        pin.isEmpty() -> null
        !pinValid -> "El PIN debe tener exactamente 4 dígitos"
        else -> null
    }
    val confirmError = when {
        confirmPin.isEmpty() -> null
        confirmPin != pin -> "Los PINs no coinciden"
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Activar Modo Kiosco",
                fontWeight = FontWeight.Bold,
                color = DuocAzul
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Bloquea la app para auto-registro de estudiantes en ferias. Solo podrás salir ingresando el PIN de 4 dígitos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.DarkGray
                )

                // Evento activo del tótem
                if (availableEvents.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = expandedEvent,
                        onExpandedChange = { expandedEvent = it }
                    ) {
                        OutlinedTextField(
                            value = selectedEventName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Evento activo del tótem") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedEvent) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                        )
                        ExposedDropdownMenu(
                            expanded = expandedEvent,
                            onDismissRequest = { expandedEvent = false }
                        ) {
                            availableEvents.forEach { evento ->
                                DropdownMenuItem(
                                    text = { Text("${evento.nombre} (${evento.sedeAsociada})") },
                                    onClick = {
                                        selectedEventId = evento.id
                                        expandedEvent = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DuocAzul.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "EVENTO ACTIVO",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = activeEventName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = DuocAzul
                            )
                        }
                    }
                }

                // PIN de salida y confirmación
                DuocTextField(
                    value = pin,
                    onValueChange = { value ->
                        pin = value.filter { it.isDigit() }.take(KioscoPinUtils.PIN_LENGTH)
                    },
                    label = "PIN de salida (4 dígitos)",
                    placeholder = "Ej: 2580",
                    isPassword = true,
                    keyboardType = KeyboardType.NumberPassword,
                    isError = pinError != null,
                    errorMessage = pinError
                )

                DuocTextField(
                    value = confirmPin,
                    onValueChange = { value ->
                        confirmPin = value.filter { it.isDigit() }.take(KioscoPinUtils.PIN_LENGTH)
                    },
                    label = "Confirmar PIN de salida",
                    placeholder = "Repite los 4 dígitos",
                    isPassword = true,
                    keyboardType = KeyboardType.NumberPassword,
                    isError = confirmError != null,
                    errorMessage = confirmError
                )

                // Countdown post-registro
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Reinicio automático tras confirmar",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = DuocAzul
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KioscoPinUtils.COUNTDOWN_OPTIONS.forEach { seconds ->
                            FilterChip(
                                selected = countdownSeconds == seconds,
                                onClick = { countdownSeconds = seconds },
                                label = { Text("${seconds} s") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DuocAzul,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }
                }

                // Timeout por inactividad
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Limpieza automática por inactividad",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = DuocAzul
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KioscoPinUtils.INACTIVITY_OPTIONS.forEach { seconds ->
                            FilterChip(
                                selected = inactivitySeconds == seconds,
                                onClick = { inactivitySeconds = seconds },
                                label = { Text("${seconds} s") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DuocAmarillo,
                                    selectedLabelColor = DuocAzul
                                )
                            )
                        }
                    }
                }

                // Switch opcional de Screen Pinning
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Fijar pantalla (Screen Pinning)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = DuocAzul
                            )
                            Text(
                                text = "Opcional: solicita fijar la app en Android",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.DarkGray
                            )
                        }
                        Switch(
                            checked = enableScreenPinning,
                            onCheckedChange = { enableScreenPinning = it }
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmActivate(
                        selectedEventId,
                        pin,
                        countdownSeconds,
                        inactivitySeconds,
                        enableScreenPinning
                    )
                },
                enabled = pinsMatch,
                colors = ButtonDefaults.buttonColors(containerColor = DuocAzul)
            ) {
                Text("Activar Kiosco")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = DuocAzul)
            }
        },
        shape = RoundedCornerShape(18.dp)
    )
}
