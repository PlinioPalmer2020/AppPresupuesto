package com.pliniopalmer.presupuesto.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity

/** Crea un ahorro o edita su nombre y su saldo inicial. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AhorroBottomSheet(
    ahorroToEdit: SubcategoriaEntity?,
    onDismissRequest: () -> Unit,
    onConfirm: (nombre: String, saldoInicial: Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var nombre by remember { mutableStateOf(ahorroToEdit?.nombre ?: "") }
    var saldoTexto by remember { mutableStateOf(ahorroToEdit?.let { montoATexto(it.saldoInicial) } ?: "") }
    var nombreError by remember { mutableStateOf<String?>(null) }
    var saldoError by remember { mutableStateOf<String?>(null) }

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
                text = if (ahorroToEdit == null) "Nuevo Ahorro" else "Editar Ahorro",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = nombre,
                onValueChange = {
                    nombre = it
                    nombreError = null
                },
                label = { Text("Nombre del Ahorro") },
                placeholder = { Text("Ej. Casa, Emergencias") },
                isError = nombreError != null,
                supportingText = nombreError?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            CampoMonto(
                texto = saldoTexto,
                etiqueta = "Lo que Ya Tenías ($)",
                error = saldoError,
                onTextoChange = {
                    saldoTexto = it
                    saldoError = null
                }
            )
            Text(
                text = "No afecta tu dinero sin asignar. Déjalo vacío si empiezas de cero; lo nuevo se registra después con Ahorrar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    val saldo = if (saldoTexto.isBlank()) 0.0 else saldoTexto.toDoubleOrNull()
                    if (nombre.isBlank()) nombreError = "El nombre es obligatorio"
                    if (saldo == null) saldoError = "Ingresa un monto válido"
                    if (saldo != null && nombreError == null) onConfirm(nombre.trim(), saldo)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (ahorroToEdit == null) "Crear Ahorro" else "Guardar Cambios")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
