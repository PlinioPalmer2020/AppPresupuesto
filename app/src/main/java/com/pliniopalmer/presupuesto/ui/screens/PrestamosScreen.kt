package com.pliniopalmer.presupuesto.ui.screens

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import com.pliniopalmer.presupuesto.data.local.entity.MovimientoPrestamoEntity
import com.pliniopalmer.presupuesto.data.local.entity.TipoMovimientoPrestamo
import com.pliniopalmer.presupuesto.ui.components.ConfirmarBorradoDialog
import com.pliniopalmer.presupuesto.ui.components.FilaMovimiento
import com.pliniopalmer.presupuesto.ui.components.ListaVaciaCard
import com.pliniopalmer.presupuesto.ui.components.MovimientoBottomSheet
import com.pliniopalmer.presupuesto.ui.components.TotalModuloCard
import com.pliniopalmer.presupuesto.ui.components.formatCurrency
import com.pliniopalmer.presupuesto.ui.components.formatDate
import com.pliniopalmer.presupuesto.ui.model.PersonaSummary
import com.pliniopalmer.presupuesto.ui.viewmodel.MainViewModel

private fun efectoPrestamo(esAntiguo: Boolean) =
    if (esAntiguo) "Ya había pasado: solo suma a la deuda y no toca tu dinero."
    else "Se descuenta de tu dinero sin asignar."

private fun efectoPago(esAntiguo: Boolean) =
    if (esAntiguo) "Ya había pasado: solo baja la deuda y no toca tu dinero."
    else "Baja la deuda y entra a tu dinero como un ingreso nuevo."

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrestamosScreen(
    viewModel: MainViewModel,
    onPersonaClick: (Long) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.prestamosState.collectAsState()
    val (saldados, pendientes) = state.personas.partition { it.deuda <= 0 }
    var showPersonaSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("Préstamos", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showPersonaSheet = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Nueva Persona") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                TotalModuloCard("Total que Me Deben", state.total)
            }
            if (state.personas.isEmpty()) {
                item {
                    ListaVaciaCard("Registra a quién le has prestado dinero. Si es un préstamo de antes, márcalo como registro antiguo y no afectará tu dinero.")
                }
            }
            items(pendientes, key = { it.persona.id }) { persona ->
                PersonaCard(persona, onClick = { onPersonaClick(persona.persona.id) })
            }
            if (saldados.isNotEmpty()) {
                item {
                    Text(
                        text = "Saldados",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                items(saldados, key = { it.persona.id }) { persona ->
                    PersonaCard(persona, onClick = { onPersonaClick(persona.persona.id) })
                }
            }
        }
    }

    if (showPersonaSheet) {
        MovimientoBottomSheet(
            titulo = "Nueva Persona",
            textoBoton = "Guardar Préstamo",
            efecto = ::efectoPrestamo,
            pedirNombre = true,
            motivoObligatorio = true,
            // Al empezar a usar el módulo, lo normal es anotar lo que ya se debía
            antiguoInicial = true,
            onDismissRequest = { showPersonaSheet = false },
            onConfirm = {
                viewModel.addPersona(it.nombre, it.monto, it.descripcion, it.fecha, it.esAntiguo)
                showPersonaSheet = false
            }
        )
    }
}

@Composable
private fun PersonaCard(persona: PersonaSummary, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = persona.persona.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                persona.movimientos.firstOrNull()?.let {
                    Text(
                        text = "Último movimiento: ${formatDate(it.fecha)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = formatCurrency(persona.deuda),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonaDetailScreen(
    personaId: Long,
    viewModel: MainViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.prestamosState.collectAsState()
    val summary = state.personas.find { it.persona.id == personaId }

    var tipoNuevo by remember { mutableStateOf<TipoMovimientoPrestamo?>(null) }
    var movimientoToDelete by remember { mutableStateOf<MovimientoPrestamoEntity?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(summary?.persona?.nombre ?: "", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (summary != null) {
                        IconButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Editar nombre", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar persona", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (summary == null) return@Scaffold

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                TotalModuloCard(
                    titulo = if (summary.deuda < 0) "Te Pagó de Más" else "Te Debe",
                    monto = kotlin.math.abs(summary.deuda)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { tipoNuevo = TipoMovimientoPrestamo.PAGO },
                        enabled = summary.deuda > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Me Pagó")
                    }
                    OutlinedButton(
                        onClick = { tipoNuevo = TipoMovimientoPrestamo.PRESTAMO },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Prestar Más")
                    }
                }
                Text(
                    text = "Historial",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)
                )
            }
            if (summary.movimientos.isEmpty()) {
                item { ListaVaciaCard("No hay movimientos registrados") }
            }
            items(summary.movimientos, key = { it.id }) { movimiento ->
                val esPago = movimiento.tipo == TipoMovimientoPrestamo.PAGO
                val tipo = (if (esPago) "Pago" else "Préstamo") + if (movimiento.esAntiguo) " antiguo" else ""
                FilaMovimiento(
                    descripcion = movimiento.descripcion.ifBlank { "Pago" },
                    fecha = "$tipo · ${formatDate(movimiento.fecha)}",
                    monto = if (esPago) -movimiento.monto else movimiento.monto,
                    accion = "Eliminar movimiento",
                    onDeleteClick = { movimientoToDelete = movimiento }
                )
            }
        }
    }

    if (summary == null) return

    tipoNuevo?.let { tipo ->
        val esPago = tipo == TipoMovimientoPrestamo.PAGO
        val persona = summary.persona
        MovimientoBottomSheet(
            titulo = if (esPago) "Pago de ${persona.nombre}" else "Prestar a ${persona.nombre}",
            textoBoton = if (esPago) "Guardar Pago" else "Guardar Préstamo",
            efecto = if (esPago) ::efectoPago else ::efectoPrestamo,
            motivoObligatorio = !esPago,
            montoMaximo = summary.deuda.takeIf { esPago },
            errorMaximo = "Solo te debe ${formatCurrency(summary.deuda)}",
            antiguoInicial = false,
            onDismissRequest = { tipoNuevo = null },
            onConfirm = {
                if (esPago) {
                    viewModel.addPago(persona, it.monto, it.descripcion, it.fecha, it.esAntiguo)
                } else {
                    viewModel.addPrestamo(persona.id, it.monto, it.descripcion, it.fecha, it.esAntiguo)
                }
                tipoNuevo = null
            }
        )
    }

    movimientoToDelete?.let { movimiento ->
        val esPago = movimiento.tipo == TipoMovimientoPrestamo.PAGO
        ConfirmarBorradoDialog(
            titulo = if (esPago) "Eliminar Pago" else "Eliminar Préstamo",
            texto = "¿Deseas eliminar este registro de ${formatCurrency(movimiento.monto)}? " + when {
                movimiento.esAntiguo -> "Solo cambia la deuda; tu dinero queda igual."
                esPago -> "La deuda vuelve a subir y se borra el ingreso que creó."
                else -> "La deuda baja y el dinero vuelve a Sin asignar."
            },
            onDismissRequest = { movimientoToDelete = null },
            onConfirm = {
                viewModel.deleteMovimientoPrestamo(movimiento)
                movimientoToDelete = null
            }
        )
    }

    if (showDeleteDialog) {
        ConfirmarBorradoDialog(
            titulo = "Eliminar Persona",
            texto = "¿Deseas eliminar a '${summary.persona.nombre}' con todo su historial? Será como si nunca hubiera existido: lo que le prestaste vuelve a Sin asignar y se borran los ingresos de sus pagos. Si ya te pagó, puedes dejarla en Saldados.",
            onDismissRequest = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                viewModel.deletePersona(personaId)
                onBackClick()
            }
        )
    }

    if (showEditDialog) {
        var nombre by remember { mutableStateOf(summary.persona.nombre) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Editar Nombre") },
            text = {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre de la Persona") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updatePersona(summary.persona.copy(nombre = nombre.trim()))
                        showEditDialog = false
                    },
                    enabled = nombre.isNotBlank()
                ) {
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
