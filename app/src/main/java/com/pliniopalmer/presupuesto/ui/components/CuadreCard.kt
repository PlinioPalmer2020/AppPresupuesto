package com.pliniopalmer.presupuesto.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pliniopalmer.presupuesto.ui.model.FinancialOverview

/** Dónde está cada peso que ha entrado: gastado, apartado o sin asignar. */
@Composable
fun CuadreCard(
    overview: FinancialOverview,
    modifier: Modifier = Modifier
) {
    val sinAsignar = overview.dineroRealDisponible

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Cuadre a Hoy",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            LineaCuadre("Gastado", overview.gastadoHistorico)
            if (overview.totalPrestado != 0.0) {
                LineaCuadre("Prestado", overview.totalPrestado)
            }
            LineaCuadre("Apartado", overview.totalApartado)
            LineaCuadre(
                "Sin asignar",
                sinAsignar,
                color = if (sinAsignar < 0) MaterialTheme.colorScheme.error else Color.Unspecified
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LineaCuadre("Total de ingresos", overview.totalIngresos, destacada = overview.ahorroInicial == 0.0)
            if (overview.ahorroInicial != 0.0) {
                LineaCuadre("Ahorros que ya tenías", overview.ahorroInicial)
                LineaCuadre("Total", overview.totalIngresos + overview.ahorroInicial, destacada = true)
            }

            if (sinAsignar < 0) {
                Text(
                    text = "Has gastado, prestado o apartado ${formatCurrency(-sinAsignar)} más de lo que ha entrado. Reduce un presupuesto, saca dinero de un fondo o registra el ingreso que falta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun LineaCuadre(
    etiqueta: String,
    monto: Double,
    destacada: Boolean = false,
    color: Color = Color.Unspecified
) {
    val peso = if (destacada) FontWeight.Bold else FontWeight.Normal
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = etiqueta, style = MaterialTheme.typography.bodyMedium, fontWeight = peso)
        Text(text = formatCurrency(monto), style = MaterialTheme.typography.bodyMedium, fontWeight = peso, color = color)
    }
}
