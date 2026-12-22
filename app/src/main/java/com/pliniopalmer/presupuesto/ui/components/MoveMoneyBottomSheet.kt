package com.pliniopalmer.presupuesto.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pliniopalmer.presupuesto.ui.model.SubcategoriaSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveMoneyBottomSheet(
    origen: SubcategoriaSummary,
    otrosFondos: List<SubcategoriaSummary>,
    otroMes: String?, // Nombre del mes si no es el mes en curso
    onDismissRequest: () -> Unit,
    onConfirm: (destinoId: Long?, monto: Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var destinoId by remember { mutableStateOf<Long?>(null) }
    var amountText by remember { mutableStateOf("") }
    var amountError by remember { mutableStateOf<String?>(null) }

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
                text = "Mover Dinero de ${origen.subcategoria.nombre}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Puedes mover hasta ${formatCurrency(origen.movible)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            otroMes?.let {
                Text(
                    text = "Se registrará en $it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(text = "Destino", style = MaterialTheme.typography.titleSmall)
            Column(modifier = Modifier.selectableGroup()) {
                OpcionDestino("Sin asignar", destinoId == null) { destinoId = null }
                otrosFondos.forEach { fondo ->
                    OpcionDestino(
                        texto = "${fondo.subcategoria.nombre} (${formatCurrency(fondo.restante)})",
                        seleccionado = destinoId == fondo.subcategoria.id
                    ) { destinoId = fondo.subcategoria.id }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { nuevo ->
                    filtrarMonto(nuevo)?.let {
                        amountText = it
                        amountError = null
                    }
                },
                label = { Text("Monto a Mover ($)") },
                placeholder = { Text("0.00") },
                isError = amountError != null,
                supportingText = amountError?.let { { Text(it) } },
                singleLine = true,
                visualTransformation = CurrencyVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    val amount = amountText.toDoubleOrNull()
                    when {
                        amount == null || amount <= 0 -> amountError = "Ingresa un monto válido mayor a $0"
                        amount > origen.movible -> amountError = "El fondo solo tiene ${formatCurrency(origen.movible)} para mover"
                        else -> onConfirm(destinoId, amount)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Mover Dinero")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OpcionDestino(texto: String, seleccionado: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = seleccionado, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = seleccionado, onClick = null)
        Text(text = texto, modifier = Modifier.padding(start = 12.dp))
    }
}
