package com.pliniopalmer.presupuesto.ui.model

import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.entity.TipoSubcategoria
import com.pliniopalmer.presupuesto.data.local.entity.TraspasoEntity
import com.pliniopalmer.presupuesto.data.local.entity.UsuarioEntity
import java.time.YearMonth

enum class BudgetStatus {
    DISPONIBLE,
    AGOTANDOSE,
    AGOTADO_O_EXCEDIDO
}

/**
 * [totalIngresos] + [ahorroInicial] =
 * [gastadoHistorico] + [totalPrestado] + [totalApartado] + [dineroRealDisponible] ("Sin asignar").
 * Esos seis y [totalAhorros] son de hoy; [totalPresupuestado] y [totalGastado] son del mes que se está viendo, sin
 * contar los ahorros.
 */
data class FinancialOverview(
    val dineroRealDisponible: Double = 0.0,
    val totalIngresos: Double = 0.0,
    /** Lo que los ahorros ya tenían antes de registrarlos en la app. */
    val ahorroInicial: Double = 0.0,
    val gastadoHistorico: Double = 0.0,
    /** Préstamos nuevos, sin descontar los pagos: esos ya cuentan como ingresos. */
    val totalPrestado: Double = 0.0,
    val totalApartado: Double = 0.0,
    /** La parte de [totalApartado] que está en los ahorros. */
    val totalAhorros: Double = 0.0,
    val totalPresupuestado: Double = 0.0,
    val totalGastado: Double = 0.0
) {
    val totalPresupuestoDisponible: Double
        get() = totalPresupuestado - totalGastado

    /** Todo el dinero que se tiene hoy, sin contar lo que deben otras personas. */
    val dineroTotal: Double
        get() = dineroRealDisponible + totalApartado
}

/** Traspaso visto desde uno de sus fondos: [monto] es negativo si el dinero salió de él. */
data class TraspasoItem(
    val traspaso: TraspasoEntity,
    val descripcion: String,
    val monto: Double
)

/**
 * En un fondo, [restante] es el saldo acumulado al cierre del mes visto:
 * [saldoAnterior] (incluye el saldo inicial) + [asignadoMes] + [traspasosMes] − [gastadoTotal].
 */
data class SubcategoriaSummary(
    val subcategoria: SubcategoriaEntity,
    val gastos: List<GastoEntity>,
    val gastadoTotal: Double,
    val restante: Double,
    val porcentajeRestante: Float,
    val status: BudgetStatus,
    /** Monto escrito para este mes exacto, sin contar el heredado. */
    val asignadoMes: Double,
    /** Saldo como fondo al empezar el mes. Se calcula también en las mensuales, por si se convierten. */
    val saldoAnterior: Double,
    val traspasos: List<TraspasoItem>,
    /** Saldo como fondo contando todos los meses, también los futuros. */
    val saldoTotal: Double
) {
    val esFondo: Boolean
        get() = subcategoria.tipo == TipoSubcategoria.FONDO

    val traspasosMes: Double
        get() = traspasos.sumOf { it.monto }

    /** Lo que se puede sacar del fondo sin dejar en negativo este mes ni los siguientes. */
    val movible: Double
        get() = minOf(restante, saldoTotal).coerceAtLeast(0.0)
}

data class CategoriaSummary(
    val categoria: CategoriaPrincipalEntity,
    val subcategorias: List<SubcategoriaSummary>,
    val presupuestoTotal: Double,
    val gastadoTotal: Double,
    val restante: Double,
    val porcentajeRestante: Float,
    val status: BudgetStatus
)

data class MainUiState(
    val isLoading: Boolean = true,
    val usuarios: List<UsuarioEntity> = emptyList(),
    val activeUsuario: UsuarioEntity? = null,
    val mesSeleccionado: YearMonth = YearMonth.now(),
    val mesReal: YearMonth = YearMonth.now(),
    val overview: FinancialOverview = FinancialOverview(),
    val categorias: List<CategoriaSummary> = emptyList()
)
