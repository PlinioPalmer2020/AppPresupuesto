package com.pliniopalmer.presupuesto.ui.model

import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.MovimientoPrestamoEntity
import com.pliniopalmer.presupuesto.data.local.entity.PersonaEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.entity.TraspasoEntity

/** Entrada (monto positivo) o salida de un ahorro. Viene de [traspaso] o de [gasto]. */
data class MovimientoAhorro(
    val titulo: String,
    val mes: String, // "YYYY-MM"
    val fecha: Long?,
    val monto: Double,
    val traspaso: TraspasoEntity? = null,
    val gasto: GastoEntity? = null
)

data class AhorroSummary(
    val subcategoria: SubcategoriaEntity,
    val saldo: Double,
    /** De todos los meses, del más reciente al más antiguo. */
    val movimientos: List<MovimientoAhorro>
)

data class AhorrosState(
    val ahorros: List<AhorroSummary> = emptyList()
) {
    val total: Double
        get() = ahorros.sumOf { it.saldo }
}

data class PersonaSummary(
    val persona: PersonaEntity,
    /** Negativa si pagó más de lo que consta como prestado. */
    val deuda: Double,
    val movimientos: List<MovimientoPrestamoEntity>
)

data class PrestamosState(
    val personas: List<PersonaSummary> = emptyList()
) {
    val total: Double
        get() = personas.sumOf { it.deuda.coerceAtLeast(0.0) }
}
