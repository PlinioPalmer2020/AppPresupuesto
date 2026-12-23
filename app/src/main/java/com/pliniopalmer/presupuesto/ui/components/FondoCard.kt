package com.pliniopalmer.presupuesto.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.TraspasoEntity
import com.pliniopalmer.presupuesto.ui.model.SubcategoriaSummary

/** Tarjeta de una subcategoría de tipo fondo: muestra de dónde sale su saldo acumulado. */
@Composable
fun FondoCard(
    summary: SubcategoriaSummary,
    onAddExpenseClick: () -> Unit,
    onMoverClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onDeleteExpenseClick: (GastoEntity) -> Unit,
    onDeleteTraspasoClick: (TraspasoEntity) -> Unit,
    modifier: Modifier = Modifier,
    onAhorrarClick: (() -> Unit)? = null // Solo en los ahorros
) {
    var expanded by remember { mutableStateOf(false) }

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.subcategoria.nombre,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (onAhorrarClick != null) "Ahorro" else "Fondo",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onMoverClick, enabled = summary.movible > 0) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = "Mover Dinero")
                }
                IconButton(onClick = onEditClick) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar Fondo", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(Icons.Default.Delete, contentDescription = "Eliminar Subcategoría", tint = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LineaFondo("Saldo anterior", summary.saldoAnterior)
            if (onAhorrarClick != null) {
                LineaFondo("Ahorrado y retirado", summary.asignadoMes + summary.traspasosMes)
            } else {
                LineaFondo("Guardado", summary.asignadoMes)
                if (summary.traspasos.isNotEmpty()) {
                    LineaFondo("Movido", summary.traspasosMes)
                }
            }
            LineaFondo("Gastado", -summary.gastadoTotal)
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
            LineaFondo("Saldo", summary.restante, color = getStatusColor(summary.status), destacada = true)

            Spacer(modifier = Modifier.height(12.dp))

            if (onAhorrarClick != null) {
                Button(onClick = onAhorrarClick, modifier = Modifier.fillMaxWidth()) {
                    Text("Ahorrar")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onAddExpenseClick,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Registrar Gasto")
                }

                Row(
                    modifier = Modifier.clickable { expanded = !expanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${summary.gastos.size + summary.traspasos.size} mov.",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "Ver movimientos",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider()
                    if (summary.gastos.isEmpty() && summary.traspasos.isEmpty()) {
                        Text(
                            text = "No hay movimientos este mes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    summary.traspasos.forEach { item ->
                        val detalle = listOfNotNull(item.traspaso.descripcion, item.traspaso.fecha?.let { formatDate(it) })
                            .joinToString(" · ").ifEmpty { null }
                        FilaMovimiento(item.descripcion, detalle, item.monto, "Deshacer movimiento") {
                            onDeleteTraspasoClick(item.traspaso)
                        }
                    }
                    summary.gastos.forEach { gasto ->
                        FilaMovimiento(gasto.descripcion, formatDate(gasto.fecha), -gasto.monto, "Eliminar gasto") {
                            onDeleteExpenseClick(gasto)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LineaFondo(
    etiqueta: String,
    monto: Double,
    color: Color = Color.Unspecified,
    destacada: Boolean = false
) {
    val estilo = if (destacada) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium
    val peso = if (destacada) FontWeight.Bold else FontWeight.Normal
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = etiqueta, style = estilo, fontWeight = peso)
        // "+ 0.0" evita mostrar "-$0.00"
        Text(text = formatCurrency(monto + 0.0), style = estilo, fontWeight = peso, color = color)
    }
}

@Composable
fun FilaMovimiento(
    descripcion: String,
    fecha: String?,
    monto: Double,
    accion: String,
    onDeleteClick: () -> Unit
) {
    Row(
        modifier = Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = descripcion, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            fecha?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(text = formatCurrency(monto), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        IconButton(onClick = onDeleteClick) {
            Icon(Icons.Default.Delete, contentDescription = accion, tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f))
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
}
