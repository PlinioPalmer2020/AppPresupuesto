package com.pliniopalmer.presupuesto.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.ui.components.AhorroBottomSheet
import com.pliniopalmer.presupuesto.ui.components.ConfirmarBorradoDialog
import com.pliniopalmer.presupuesto.ui.components.FilaMovimiento
import com.pliniopalmer.presupuesto.ui.components.ListaVaciaCard
import com.pliniopalmer.presupuesto.ui.components.MovimientoBottomSheet
import com.pliniopalmer.presupuesto.ui.components.TotalModuloCard
import com.pliniopalmer.presupuesto.ui.components.formatCurrency
import com.pliniopalmer.presupuesto.ui.components.formatDate
import com.pliniopalmer.presupuesto.ui.components.formatMonthString
import com.pliniopalmer.presupuesto.ui.model.AhorroSummary
import com.pliniopalmer.presupuesto.ui.model.MovimientoAhorro
import com.pliniopalmer.presupuesto.ui.viewmodel.MainViewModel

private enum class AccionAhorro { AHORRAR, RETIRAR, GASTAR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AhorrosScreen(
    viewModel: MainViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.ahorrosState.collectAsState()

    var showAhorroSheet by remember { mutableStateOf(false) }
    var ahorroToEdit by remember { mutableStateOf<SubcategoriaEntity?>(null) }
    var ahorroToDelete by remember { mutableStateOf<SubcategoriaEntity?>(null) }
    var accion by remember { mutableStateOf<Pair<AhorroSummary, AccionAhorro>?>(null) }
    var movimientoToDelete by remember { mutableStateOf<MovimientoAhorro?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Ahorros", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    ahorroToEdit = null
                    showAhorroSheet = true
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Nuevo Ahorro") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                TotalModuloCard("Total Ahorrado", state.total)
            }
            if (state.ahorros.isEmpty()) {
                item {
                    ListaVaciaCard("Crea tu primer ahorro con lo que ya tienes guardado. No afectará tu dinero sin asignar, y lo verás también en la categoría Ahorros.")
                }
            }
            items(state.ahorros, key = { it.subcategoria.id }) { ahorro ->
                AhorroCard(
                    ahorro = ahorro,
                    onAccion = { accion = ahorro to it },
                    onEditClick = {
                        ahorroToEdit = ahorro.subcategoria
                        showAhorroSheet = true
                    },
                    onDeleteClick = { ahorroToDelete = ahorro.subcategoria },
                    onDeleteMovimientoClick = { movimientoToDelete = it }
                )
            }
        }
    }

    if (showAhorroSheet) {
        AhorroBottomSheet(
            ahorroToEdit = ahorroToEdit,
            onDismissRequest = { showAhorroSheet = false },
            onConfirm = { nombre, saldoInicial ->
                val editing = ahorroToEdit
                if (editing != null) {
                    viewModel.updateAhorro(editing.copy(nombre = nombre, saldoInicial = saldoInicial))
                } else {
                    viewModel.addAhorro(nombre, saldoInicial)
                }
                showAhorroSheet = false
            }
        )
    }

    accion?.let { (ahorro, tipo) ->
        val id = ahorro.subcategoria.id
        val nombre = ahorro.subcategoria.nombre
        MovimientoBottomSheet(
            titulo = when (tipo) {
                AccionAhorro.AHORRAR -> "Ahorrar en $nombre"
                AccionAhorro.RETIRAR -> "Retirar de $nombre"
                AccionAhorro.GASTAR -> "Registrar Gasto en $nombre"
            },
            textoBoton = when (tipo) {
                AccionAhorro.AHORRAR -> "Ahorrar"
                AccionAhorro.RETIRAR -> "Retirar"
                AccionAhorro.GASTAR -> "Guardar Gasto"
            },
            efecto = {
                when (tipo) {
                    AccionAhorro.AHORRAR -> "Se aparta de tu dinero sin asignar."
                    AccionAhorro.RETIRAR -> "Vuelve a tu dinero sin asignar."
                    AccionAhorro.GASTAR -> "Sale del ahorro y cuenta como gasto."
                }
            },
            motivoObligatorio = tipo == AccionAhorro.GASTAR,
            montoMaximo = ahorro.saldo.takeIf { tipo == AccionAhorro.RETIRAR },
            errorMaximo = "El ahorro solo tiene ${formatCurrency(ahorro.saldo)}",
            onDismissRequest = { accion = null },
            onConfirm = { nuevo ->
                when (tipo) {
                    AccionAhorro.AHORRAR -> viewModel.ahorrar(id, nuevo.monto, nuevo.descripcion, nuevo.fecha)
                    AccionAhorro.RETIRAR -> viewModel.retirarAhorro(id, nuevo.monto, nuevo.descripcion, nuevo.fecha)
                    AccionAhorro.GASTAR -> viewModel.addGasto(id, nuevo.monto, nuevo.descripcion, nuevo.fecha)
                }
                accion = null
            }
        )
    }

    ahorroToDelete?.let { ahorro ->
        ConfirmarBorradoDialog(
            titulo = "Eliminar Ahorro",
            texto = "¿Deseas eliminar '${ahorro.nombre}'? Será como si nunca lo hubieras creado: se borran sus gastos, lo que ahorraste vuelve a Sin asignar, lo que retiraste se descuenta de ahí y el saldo inicial desaparece.",
            onDismissRequest = { ahorroToDelete = null },
            onConfirm = {
                viewModel.deleteSubcategoria(ahorro.id)
                ahorroToDelete = null
            }
        )
    }

    movimientoToDelete?.let { movimiento ->
        ConfirmarBorradoDialog(
            titulo = "Eliminar Movimiento",
            texto = "¿Deseas eliminar '${movimiento.titulo}' (${formatCurrency(movimiento.monto)})? El dinero volverá a donde estaba.",
            onDismissRequest = { movimientoToDelete = null },
            onConfirm = {
                movimiento.traspaso?.let { viewModel.deleteTraspaso(it.id) }
                movimiento.gasto?.let { viewModel.deleteGasto(it.id) }
                movimientoToDelete = null
            }
        )
    }
}

@Composable
private fun AhorroCard(
    ahorro: AhorroSummary,
    onAccion: (AccionAhorro) -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onDeleteMovimientoClick: (MovimientoAhorro) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ahorro.subcategoria.nombre,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatCurrency(ahorro.saldo),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (ahorro.saldo < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onEditClick) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar Ahorro", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDeleteClick) {
                    Icon(Icons.Default.Delete, contentDescription = "Eliminar Ahorro", tint = MaterialTheme.colorScheme.error)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAccion(AccionAhorro.AHORRAR) }, modifier = Modifier.weight(1f)) {
                    Text("Ahorrar")
                }
                OutlinedButton(
                    onClick = { onAccion(AccionAhorro.RETIRAR) },
                    enabled = ahorro.saldo > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Retirar")
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onAccion(AccionAhorro.GASTAR) }) {
                    Text("Registrar Gasto")
                }
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Ocultar Historial" else "Ver Historial (${ahorro.movimientos.size})")
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    HorizontalDivider()
                    ahorro.movimientos.forEach { movimiento ->
                        FilaMovimiento(
                            descripcion = movimiento.titulo,
                            fecha = movimiento.fecha?.let { formatDate(it) } ?: formatMonthString(movimiento.mes),
                            monto = movimiento.monto,
                            accion = "Eliminar movimiento",
                            onDeleteClick = { onDeleteMovimientoClick(movimiento) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Saldo inicial", style = MaterialTheme.typography.bodyMedium)
                        Text(formatCurrency(ahorro.subcategoria.saldoInicial), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
