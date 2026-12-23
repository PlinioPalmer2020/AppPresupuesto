package com.pliniopalmer.presupuesto.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pliniopalmer.presupuesto.ui.model.EstadisticasState
import com.pliniopalmer.presupuesto.ui.model.FinancialOverview
import com.pliniopalmer.presupuesto.ui.model.GastoPorCategoria
import com.pliniopalmer.presupuesto.ui.model.MomentoPeriodo
import com.pliniopalmer.presupuesto.ui.model.ResumenMes
import kotlin.math.abs
import kotlin.math.roundToInt

/** Cuánto dinero hay hoy y dónde está. No depende del período que se esté viendo. */
@Composable
fun DineroHoyCard(overview: FinancialOverview, teDeben: Double) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column {
                Text("Tu dinero hoy", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = formatCurrency(overview.dineroTotal),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            LineaMonto("Sin asignar", overview.dineroRealDisponible)
            LineaMonto("Apartado para gastos", overview.totalApartado - overview.totalAhorros)
            LineaMonto("Ahorros", overview.totalAhorros)
            if (teDeben > 0) {
                Text(
                    text = "Aparte, te deben ${formatCurrency(teDeben)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

/** Lo que queda del período y, si está en curso, cómo cerraría. */
@Composable
fun ResultadoPeriodoCard(estado: EstadisticasState) {
    val esAnual = estado.periodo.esAnual
    val cerrado = estado.momento == MomentoPeriodo.CERRADO
    val unidad = if (esAnual) "año" else "mes"

    OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column {
                Text(
                    text = when {
                        estado.balance < 0 -> "Salió más de lo que entró"
                        cerrado -> "Te quedó"
                        estado.momento == MomentoPeriodo.FUTURO -> "Te quedaría"
                        else -> "Te queda este $unidad"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatCurrency(estado.balance),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorDeBalance(estado.balance)
                )
            }
            LineaMonto("Entró", estado.ingresos)
            LineaMonto("Gastaste", estado.gastado)
            if (estado.prestado != 0.0) {
                LineaMonto("Prestaste", estado.prestado)
            }

            if (estado.ahorrado != 0.0) {
                Text(
                    text = if (estado.ahorrado > 0) {
                        "Pasaste ${formatCurrency(estado.ahorrado)} a tus ahorros; siguen siendo tuyos."
                    } else {
                        "Sacaste ${formatCurrency(-estado.ahorrado)} de tus ahorros."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            estado.proyeccion?.let { proyeccion ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LineaMonto(
                    etiqueta = "A este ritmo cerrarías con",
                    monto = proyeccion,
                    color = colorDeBalance(proyeccion),
                    destacada = true
                )
                Text(
                    text = if (esAnual) {
                        "Estimado con los meses que ya cerraron y cómo va este."
                    } else {
                        "Estimado con tus gastos hasta hoy y los presupuestos que aún no has usado."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            estado.dineroAlCierre?.let { dinero ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LineaMonto("Tu dinero al cierre del $unidad", dinero, destacada = true)
            }
        }
    }
}

/**
 * Una categoría en la lista de gastos. La barra se mide contra la de mayor gasto ([montoMayor]);
 * al tocarla se ven sus subcategorías.
 */
@Composable
fun GastoCategoriaItem(gasto: GastoPorCategoria, montoMayor: Double, comparadoCon: String) {
    var expandida by rememberSaveable { mutableStateOf(false) }

    OutlinedCard(
        onClick = { expandida = !expandida },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = gasto.nombre,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatCurrency(gasto.monto),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = if (expandida) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expandida) "Ocultar subcategorías" else "Ver subcategorías",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((gasto.monto / montoMayor).toFloat().coerceIn(0.01f, 1f))
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            Text(
                text = "${formatPorcentaje(gasto.proporcion)} de lo que gastaste",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            gasto.diferencia?.let { diferencia ->
                Text(
                    text = when {
                        diferencia > 0 -> "${formatCurrency(diferencia)} más que $comparadoCon"
                        diferencia < 0 -> "${formatCurrency(abs(diferencia))} menos que $comparadoCon"
                        else -> "Igual que $comparadoCon"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (gasto.excedido > 0) {
                TextoExcedido(gasto.excedido)
            }

            AnimatedVisibility(visible = expandida) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    gasto.subcategorias.forEach { sub ->
                        Column {
                            LineaMonto(sub.nombre, sub.monto)
                            if (sub.excedido > 0) {
                                TextoExcedido(sub.excedido)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Cómo cerró un mes, dentro de la vista anual. */
@Composable
fun ResumenMesItem(resumen: ResumenMes, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Ver el mes", onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatMonthString(resumen.mes.toString()),
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "Entró ${formatCurrency(resumen.ingresos)} · Salió ${formatCurrency(resumen.gastado + resumen.prestado)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = formatCurrency(resumen.balance),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colorDeBalance(resumen.balance)
        )
    }
}

@Composable
private fun TextoExcedido(monto: Double) {
    Text(
        text = "Te pasaste ${formatCurrency(monto)} del presupuesto",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error
    )
}

@Composable
private fun LineaMonto(
    etiqueta: String,
    monto: Double,
    color: Color = Color.Unspecified,
    destacada: Boolean = false
) {
    val peso = if (destacada) FontWeight.Bold else FontWeight.Normal
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = etiqueta,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = peso,
            modifier = Modifier.weight(1f)
        )
        Text(formatCurrency(monto), style = MaterialTheme.typography.bodyMedium, fontWeight = peso, color = color)
    }
}

@Composable
private fun colorDeBalance(monto: Double): Color =
    if (monto < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

private fun formatPorcentaje(proporcion: Float): String {
    val porcentaje = (proporcion * 100).roundToInt()
    return if (porcentaje == 0) "Menos del 1%" else "$porcentaje%"
}
