package com.pliniopalmer.presupuesto.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pliniopalmer.presupuesto.data.local.entity.TipoSubcategoria
import com.pliniopalmer.presupuesto.ui.model.SubcategoriaSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSubcategoryBottomSheet(
    dineroRealDisponible: Double,
    subcategoriaToEdit: SubcategoriaSummary? = null,
    onDismissRequest: () -> Unit,
    onConfirm: (nombre: String, presupuesto: Double, tipo: TipoSubcategoria) -> Unit
) {
    // En un fondo se edita lo guardado este mes; en una mensual, su presupuesto (propio o heredado)
    fun montoInicial(tipo: TipoSubcategoria): Double = when {
        subcategoriaToEdit == null -> 0.0
        tipo == TipoSubcategoria.FONDO || subcategoriaToEdit.esFondo -> subcategoriaToEdit.asignadoMes
        else -> subcategoriaToEdit.restante + subcategoriaToEdit.gastadoTotal
    }

    val tipoOriginal = subcategoriaToEdit?.subcategoria?.tipo ?: TipoSubcategoria.MENSUAL
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(subcategoriaToEdit?.subcategoria?.nombre ?: "") }
    var tipo by remember { mutableStateOf(tipoOriginal) }
    var budgetText by remember { mutableStateOf(if (subcategoriaToEdit != null) montoATexto(montoInicial(tipoOriginal)) else "") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var budgetError by remember { mutableStateOf<String?>(null) }

    val isEditing = subcategoriaToEdit != null
    // Real cash available considering any budget already assigned to this subcategory if editing
    val effectiveAvailableCash = dineroRealDisponible + montoInicial(tipoOriginal)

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
                text = if (isEditing) "Editar Subcategoría" else "Nueva Subcategoría",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                    .padding(12.dp)
            ) {
                Text(
                    text = "Disponible para asignar: ${formatCurrency(effectiveAvailableCash)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = null
                },
                label = { Text("Nombre de Subcategoría") },
                placeholder = { Text("Ej. UNAPEC, ITLA") },
                isError = nameError != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth()
            )
            nameError?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TipoSubcategoria.entries.forEach { opcion ->
                    FilterChip(
                        selected = tipo == opcion,
                        onClick = {
                            if (tipo != opcion) {
                                tipo = opcion
                                // Al editar, cada tipo parte de su propio monto para no guardar dos veces lo heredado
                                if (isEditing) budgetText = montoATexto(montoInicial(opcion))
                                budgetError = null
                            }
                        },
                        label = { Text(if (opcion == TipoSubcategoria.FONDO) "Fondo" else "Mensual") }
                    )
                }
            }
            Text(
                text = if (tipo == TipoSubcategoria.FONDO) {
                    "Lo que guardes se acumula de un mes a otro hasta que lo gastes. No se repite solo."
                } else {
                    "El presupuesto se repite cada mes y lo que sobre vuelve a Sin asignar."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = budgetText,
                onValueChange = { nuevo ->
                    filtrarMonto(nuevo)?.let {
                        budgetText = it
                        budgetError = null
                    }
                },
                label = { Text(if (tipo == TipoSubcategoria.FONDO) "Guardar este Mes ($)" else "Presupuesto Asignado ($)") },
                placeholder = { Text("0.00") },
                isError = budgetError != null,
                singleLine = true,
                visualTransformation = CurrencyVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            budgetError?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (tipo == TipoSubcategoria.FONDO && subcategoriaToEdit != null) {
                val saldo = subcategoriaToEdit.saldoAnterior + (budgetText.toDoubleOrNull() ?: 0.0) +
                    subcategoriaToEdit.traspasosMes - subcategoriaToEdit.gastadoTotal
                Text(
                    text = "Saldo anterior: ${formatCurrency(subcategoriaToEdit.saldoAnterior)}. El fondo quedará en ${formatCurrency(saldo)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    val budget = budgetText.toDoubleOrNull()
                    var valid = true

                    if (name.isBlank()) {
                        nameError = "El nombre es obligatorio"
                        valid = false
                    }
                    if (budget == null || budget < 0) {
                        budgetError = "Ingresa un monto válido (>= 0)"
                        valid = false
                    }

                    if (valid && budget != null) {
                        onConfirm(name.trim(), budget, tipo)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isEditing) "Guardar Cambios" else "Crear Subcategoría")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
