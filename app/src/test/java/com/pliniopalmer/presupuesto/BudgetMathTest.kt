package com.pliniopalmer.presupuesto

import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.PresupuestoMensualEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.model.CategoriaConSubcategorias
import com.pliniopalmer.presupuesto.data.local.model.SubcategoriaConGastos
import com.pliniopalmer.presupuesto.ui.model.BudgetStatus
import com.pliniopalmer.presupuesto.ui.model.SubcategoriaSummary
import com.pliniopalmer.presupuesto.ui.viewmodel.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class BudgetMathTest {

    private val zona = ZoneId.of("America/Santo_Domingo")
    private val marzo = YearMonth.of(2026, 3)

    private fun fecha(mes: YearMonth, dia: Int = 15) =
        mes.atDay(dia).atStartOfDay(zona).toInstant().toEpochMilli()

    private fun sub(
        id: Long,
        presupuestos: Map<YearMonth, Double>,
        vararg gastos: Pair<Long, Double>
    ) = SubcategoriaConGastos(
        subcategoria = SubcategoriaEntity(id = id, categoriaId = 10, nombre = "Sub $id"),
        gastos = gastos.map { (fecha, monto) ->
            GastoEntity(subcategoriaId = id, monto = monto, descripcion = "Gasto", fecha = fecha)
        },
        presupuestos = presupuestos.map { (mes, monto) ->
            PresupuestoMensualEntity(subcategoriaId = id, mes = mes.toString(), monto = monto)
        }
    )

    private fun categorias(vararg subs: SubcategoriaConGastos) = listOf(
        CategoriaConSubcategorias(
            categoria = CategoriaPrincipalEntity(id = 10, usuarioId = 1, nombre = "Universidad"),
            subcategoriasConGastos = subs.toList()
        )
    )

    private fun resumen(sub: SubcategoriaConGastos, mes: YearMonth): SubcategoriaSummary =
        MainViewModel.calculateCategoriaSummaries(categorias(sub), mes, zona).single().subcategorias.single()

    @Test
    fun resumenDeSubcategoria() {
        val summary = resumen(sub(1, mapOf(marzo to 5000.0), fecha(marzo) to 2000.0), marzo)

        assertEquals(2000.0, summary.gastadoTotal, 0.01)
        assertEquals(3000.0, summary.restante, 0.01)
        assertEquals(0.60f, summary.porcentajeRestante, 0.01f)
        assertEquals(BudgetStatus.DISPONIBLE, summary.status)
    }

    @Test
    fun resumenDeCategoriaSumaSubcategorias() {
        val summary = MainViewModel.calculateCategoriaSummaries(
            categorias(
                sub(1, mapOf(marzo to 5000.0), fecha(marzo) to 2000.0),
                sub(2, mapOf(marzo to 3000.0))
            ),
            marzo,
            zona
        ).single()

        assertEquals(8000.0, summary.presupuestoTotal, 0.01)
        assertEquals(2000.0, summary.gastadoTotal, 0.01)
        assertEquals(6000.0, summary.restante, 0.01)
    }

    @Test
    fun estadosSegunLoRestante() {
        fun estado(gastado: Double) =
            resumen(sub(1, mapOf(marzo to 100.0), fecha(marzo) to gastado), marzo).status

        assertEquals(BudgetStatus.DISPONIBLE, estado(74.0))
        assertEquals(BudgetStatus.AGOTANDOSE, estado(75.0))
        assertEquals(BudgetStatus.AGOTADO_O_EXCEDIDO, estado(100.0))
        assertEquals(BudgetStatus.AGOTADO_O_EXCEDIDO, estado(150.0))
    }

    @Test
    fun mesSinPresupuestoHeredaElAnteriorMasReciente() {
        val sub = sub(1, mapOf(marzo.minusMonths(3) to 100.0, marzo.minusMonths(1) to 200.0, marzo.plusMonths(1) to 900.0))

        assertEquals(200.0, resumen(sub, marzo).restante, 0.01)
        assertEquals(900.0, resumen(sub, marzo.plusMonths(2)).restante, 0.01)
        assertEquals(0.0, resumen(sub, marzo.minusMonths(4)).restante, 0.01)
    }

    @Test
    fun soloCuentaLosGastosDelMesVisto() {
        val sub = sub(
            1,
            mapOf(marzo to 100.0),
            fecha(marzo, 1) - 1 to 10.0,
            fecha(marzo, 1) to 20.0,
            fecha(marzo.plusMonths(1), 1) to 40.0
        )

        assertEquals(20.0, resumen(sub, marzo).gastadoTotal, 0.01)
    }

    @Test
    fun dineroRealDescuentaOtrosMesesYLoComprometido() {
        val categorias = categorias(
            // Dentro del presupuesto: compromete 300
            sub(1, mapOf(marzo to 300.0), fecha(marzo) to 100.0, fecha(marzo.minusMonths(1)) to 50.0),
            // Excedida: compromete los 250 gastados
            sub(2, mapOf(marzo to 200.0), fecha(marzo) to 250.0)
        )

        assertEquals(400.0, MainViewModel.calculateDineroRealDisponible(1000.0, categorias, marzo, zona), 0.01)
    }

    @Test
    fun movimientoEnOtroMesUsaElMismoDiaOElUltimo() {
        val hoy = LocalDate.of(2026, 3, 31)
        fun fechaEn(mes: YearMonth) =
            Instant.ofEpochMilli(MainViewModel.fechaParaMes(mes, hoy, zona)).atZone(zona).toLocalDate()

        assertEquals(LocalDate.of(2026, 2, 28), fechaEn(YearMonth.of(2026, 2)))
        assertEquals(LocalDate.of(2026, 5, 31), fechaEn(YearMonth.of(2026, 5)))
    }
}
