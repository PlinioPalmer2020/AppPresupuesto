package com.pliniopalmer.presupuesto.ui.model

import java.time.YearMonth

/** Mes que se ve en las estadísticas, o el año de ese mes si [esAnual]. */
data class PeriodoEstadisticas(
    val mes: YearMonth = YearMonth.now(),
    val esAnual: Boolean = false
) {
    val desde: YearMonth
        get() = if (esAnual) mes.withMonth(1) else mes

    val hasta: YearMonth
        get() = if (esAnual) mes.withMonth(12) else mes

    fun mover(pasos: Long): PeriodoEstadisticas =
        copy(mes = if (esAnual) mes.plusYears(pasos) else mes.plusMonths(pasos))
}

enum class MomentoPeriodo { CERRADO, EN_CURSO, FUTURO }

data class ResumenMes(
    val mes: YearMonth,
    val ingresos: Double,
    val gastado: Double,
    /** Préstamos nuevos; los pagos recibidos ya cuentan como ingresos. */
    val prestado: Double
) {
    val balance: Double
        get() = ingresos - gastado - prestado
}

data class GastoPorSubcategoria(
    val id: Long,
    val nombre: String,
    val monto: Double,
    /** Cuánto se pasó del presupuesto del mes; siempre cero en la vista anual. */
    val excedido: Double
)

data class GastoPorCategoria(
    val id: Long,
    val nombre: String,
    val monto: Double,
    /** Parte del gasto total del período, de 0 a 1. */
    val proporcion: Float,
    /** Gasto de más (o de menos, si es negativo) que en el período anterior; nulo si no hay con qué comparar. */
    val diferencia: Double?,
    /** De mayor a menor gasto. */
    val subcategorias: List<GastoPorSubcategoria>
) {
    val excedido: Double
        get() = subcategorias.sumOf { it.excedido }
}

data class EstadisticasState(
    val isLoading: Boolean = false,
    val periodo: PeriodoEstadisticas = PeriodoEstadisticas(),
    val momento: MomentoPeriodo = MomentoPeriodo.EN_CURSO,
    val ingresos: Double = 0.0,
    val gastado: Double = 0.0,
    val prestado: Double = 0.0,
    /** Lo que queda del período. Lo ahorrado no se resta: sigue siendo del usuario. */
    val balance: Double = 0.0,
    /** Pasado a los ahorros menos lo retirado de ellos. */
    val ahorrado: Double = 0.0,
    /** Con cuánto cerraría el período en curso; nulo si no hay datos para estimarlo. */
    val proyeccion: Double? = null,
    /** Todo el dinero acumulado al terminar un período cerrado. */
    val dineroAlCierre: Double? = null,
    /** Solo las que tienen gastos, de mayor a menor. */
    val categorias: List<GastoPorCategoria> = emptyList(),
    /** En la vista anual, los meses con movimientos, del más reciente al más antiguo. */
    val meses: List<ResumenMes> = emptyList()
) {
    val sinMovimientos: Boolean
        get() = ingresos == 0.0 && gastado == 0.0 && prestado == 0.0 && ahorrado == 0.0
}
