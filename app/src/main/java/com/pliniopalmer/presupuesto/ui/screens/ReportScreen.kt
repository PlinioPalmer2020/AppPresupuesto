package com.pliniopalmer.presupuesto.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pliniopalmer.presupuesto.ui.components.DineroHoyCard
import com.pliniopalmer.presupuesto.ui.components.GastoCategoriaItem
import com.pliniopalmer.presupuesto.ui.components.ListaVaciaCard
import com.pliniopalmer.presupuesto.ui.components.PeriodSelector
import com.pliniopalmer.presupuesto.ui.components.ResultadoPeriodoCard
import com.pliniopalmer.presupuesto.ui.components.ResumenMesItem
import com.pliniopalmer.presupuesto.ui.components.formatMonthString
import com.pliniopalmer.presupuesto.ui.model.EstadisticasState
import com.pliniopalmer.presupuesto.ui.model.MomentoPeriodo
import com.pliniopalmer.presupuesto.ui.viewmodel.MainViewModel

/** Cómo está el dinero: cuánto hay, cuánto queda del mes o del año y en qué se gasta más. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val estado by viewModel.estadisticasState.collectAsState()
    val prestamos by viewModel.prestamosState.collectAsState()
    val periodo = estado.periodo
    val unidad = if (periodo.esAnual) "año" else "mes"

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Estadísticas") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { innerPadding ->
        if (estado.isLoading) return@Scaffold

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                DineroHoyCard(overview = uiState.overview, teDeben = prestamos.total)
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        listOf("Mes" to false, "Año" to true).forEachIndexed { indice, (texto, esAnual) ->
                            SegmentedButton(
                                selected = periodo.esAnual == esAnual,
                                onClick = { viewModel.verEstadisticasPorAnio(esAnual) },
                                shape = SegmentedButtonDefaults.itemShape(index = indice, count = 2)
                            ) {
                                Text(texto)
                            }
                        }
                    }
                    PeriodSelector(
                        texto = if (periodo.esAnual) periodo.mes.year.toString() else formatMonthString(periodo.mes.toString()),
                        unidad = unidad,
                        esActual = estado.momento == MomentoPeriodo.EN_CURSO,
                        onAnterior = { viewModel.moverPeriodoEstadisticas(-1) },
                        onSiguiente = { viewModel.moverPeriodoEstadisticas(1) },
                        onIrAlActual = viewModel::irAlPeriodoActual
                    )
                }
            }

            if (estado.sinMovimientos) {
                item {
                    ListaVaciaCard("No hay movimientos en este $unidad. Registra tus ingresos y gastos para ver cuánto te queda y en qué se va tu dinero.")
                }
                return@LazyColumn
            }

            item {
                ResultadoPeriodoCard(estado)
            }

            item { TituloSeccion("En qué gastas más") }

            if (estado.categorias.isEmpty()) {
                item { ListaVaciaCard("No hay gastos en este $unidad.") }
            } else {
                items(estado.categorias, key = { "categoria-${it.id}" }) { gasto ->
                    GastoCategoriaItem(
                        gasto = gasto,
                        montoMayor = estado.categorias.first().monto,
                        comparadoCon = comparadoCon(estado)
                    )
                }
            }

            if (estado.meses.isNotEmpty()) {
                item { TituloSeccion("Cuánto quedó cada mes") }
                item {
                    Column {
                        estado.meses.forEachIndexed { indice, resumen ->
                            if (indice > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ResumenMesItem(resumen, onClick = { viewModel.verEstadisticasDelMes(resumen.mes) })
                        }
                    }
                }
            }
        }
    }
}

private fun comparadoCon(estado: EstadisticasState): String {
    val anterior = if (estado.periodo.esAnual) "el año anterior" else "el mes anterior"
    return if (estado.momento == MomentoPeriodo.EN_CURSO) "$anterior a esta fecha" else anterior
}

@Composable
private fun TituloSeccion(texto: String) {
    Text(
        text = texto,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp)
    )
}
