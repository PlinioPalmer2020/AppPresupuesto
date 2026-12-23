package com.pliniopalmer.presupuesto.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import java.time.YearMonth

@Composable
fun MonthSelector(
    mes: YearMonth,
    esMesReal: Boolean,
    onMesAnterior: () -> Unit,
    onMesSiguiente: () -> Unit,
    onIrAlMesReal: () -> Unit,
    modifier: Modifier = Modifier
) {
    PeriodSelector(
        texto = formatMonthString(mes.toString()),
        unidad = "mes",
        esActual = esMesReal,
        onAnterior = onMesAnterior,
        onSiguiente = onMesSiguiente,
        onIrAlActual = onIrAlMesReal,
        modifier = modifier
    )
}

/** Flechas para cambiar de período; [unidad] ("mes" o "año") completa los textos. */
@Composable
fun PeriodSelector(
    texto: String,
    unidad: String,
    esActual: Boolean,
    onAnterior: () -> Unit,
    onSiguiente: () -> Unit,
    onIrAlActual: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onAnterior) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "${unidad.replaceFirstChar { it.uppercase() }} anterior")
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = texto,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (!esActual) {
                TextButton(onClick = onIrAlActual) {
                    Text("Volver al $unidad actual")
                }
            }
        }
        IconButton(onClick = onSiguiente) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "${unidad.replaceFirstChar { it.uppercase() }} siguiente")
        }
    }
}
