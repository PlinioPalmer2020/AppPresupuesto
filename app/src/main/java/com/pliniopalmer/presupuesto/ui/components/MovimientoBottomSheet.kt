package com.pliniopalmer.presupuesto.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Lo escrito en un [MovimientoBottomSheet]. [nombre] solo se pide al registrar a una persona. */
data class NuevoMovimiento(
    val nombre: String,
    val monto: Double,
    val descripcion: String,
    val fecha: Long,
    val esAntiguo: Boolean
)

/**
 * Formulario común de ahorros y préstamos: monto, motivo y fecha.
 *
 * @param montoMaximo si no es nulo, no se acepta un monto mayor y se muestra [errorMaximo].
 * @param antiguoInicial valor inicial de la casilla "Registro antiguo"; nulo la oculta.
 * @param efecto explica qué le pasa al dinero según si el registro es antiguo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovimientoBottomSheet(
    titulo: String,
    textoBoton: String,
    efecto: (esAntiguo: Boolean) -> String,
    onDismissRequest: () -> Unit,
    onConfirm: (NuevoMovimiento) -> Unit,
    pedirNombre: Boolean = false,
    motivoObligatorio: Boolean = false,
    montoMaximo: Double? = null,
    errorMaximo: String = "",
    antiguoInicial: Boolean? = null,
    fechaInicial: LocalDate = LocalDate.now()
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nombre by remember { mutableStateOf("") }
    var montoTexto by remember { mutableStateOf("") }
    var motivo by remember { mutableStateOf("") }
    var fecha by remember { mutableStateOf(fechaInicial) }
    var esAntiguo by remember { mutableStateOf(antiguoInicial ?: false) }
    var nombreError by remember { mutableStateOf<String?>(null) }
    var montoError by remember { mutableStateOf<String?>(null) }
    var motivoError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Text(
                text = titulo,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (pedirNombre) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = {
                        nombre = it
                        nombreError = null
                    },
                    label = { Text("Nombre de la Persona") },
                    isError = nombreError != null,
                    supportingText = nombreError?.let { { Text(it) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            CampoMonto(
                texto = montoTexto,
                etiqueta = "Monto ($)",
                error = montoError,
                onTextoChange = {
                    montoTexto = it
                    montoError = null
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = motivo,
                onValueChange = {
                    motivo = it
                    motivoError = null
                },
                label = { Text(if (motivoObligatorio) "Motivo" else "Motivo (opcional)") },
                isError = motivoError != null,
                supportingText = motivoError?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            CampoFecha(fecha = fecha, onFechaChange = { fecha = it })

            if (antiguoInicial != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(value = esAntiguo, role = Role.Checkbox, onValueChange = { esAntiguo = it })
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = esAntiguo, onCheckedChange = null)
                    Text(text = "Registro antiguo", modifier = Modifier.padding(start = 12.dp))
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
            }

            Text(
                text = efecto(esAntiguo),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    val monto = montoTexto.toDoubleOrNull()
                    if (pedirNombre && nombre.isBlank()) nombreError = "El nombre es obligatorio"
                    if (monto == null || monto <= 0) {
                        montoError = "Ingresa un monto válido mayor a $0"
                    } else if (montoMaximo != null && monto > montoMaximo) {
                        montoError = errorMaximo
                    }
                    if (motivoObligatorio && motivo.isBlank()) motivoError = "El motivo es obligatorio"

                    if (monto != null && nombreError == null && montoError == null && motivoError == null) {
                        onConfirm(NuevoMovimiento(nombre.trim(), monto, motivo.trim(), fechaEnMillis(fecha), esAntiguo))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(textoBoton)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
fun CampoMonto(
    texto: String,
    etiqueta: String,
    error: String?,
    onTextoChange: (String) -> Unit
) {
    OutlinedTextField(
        value = texto,
        onValueChange = { nuevo -> filtrarMonto(nuevo)?.let(onTextoChange) },
        label = { Text(etiqueta) },
        placeholder = { Text("0.00") },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        visualTransformation = CurrencyVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Botón que muestra la fecha y abre un calendario; no permite fechas futuras. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CampoFecha(fecha: LocalDate, onFechaChange: (LocalDate) -> Unit) {
    var mostrarCalendario by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = { mostrarCalendario = true },
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Default.CalendarMonth, contentDescription = null)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Fecha: ${formatDate(fechaEnMillis(fecha))}")
    }

    if (mostrarCalendario) {
        // El calendario de Material trabaja con la medianoche UTC de cada día
        val state = rememberDatePickerState(
            initialSelectedDateMillis = fecha.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = !fechaDeUtc(utcTimeMillis).isAfter(LocalDate.now())
                override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
            }
        )
        DatePickerDialog(
            onDismissRequest = { mostrarCalendario = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onFechaChange(fechaDeUtc(it)) }
                        mostrarCalendario = false
                    }
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                TextButton(onClick = { mostrarCalendario = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

private fun fechaDeUtc(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
