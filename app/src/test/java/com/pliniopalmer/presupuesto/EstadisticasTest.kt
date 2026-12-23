package com.pliniopalmer.presupuesto

import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.IngresoEntity
import com.pliniopalmer.presupuesto.data.local.entity.MovimientoPrestamoEntity
import com.pliniopalmer.presupuesto.data.local.entity.PersonaEntity
import com.pliniopalmer.presupuesto.data.local.entity.PresupuestoMensualEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.entity.TipoMovimientoPrestamo
import com.pliniopalmer.presupuesto.data.local.entity.TipoSubcategoria
import com.pliniopalmer.presupuesto.data.local.entity.TraspasoEntity
import com.pliniopalmer.presupuesto.data.local.model.CategoriaConSubcategorias
import com.pliniopalmer.presupuesto.data.local.model.PersonaConMovimientos
import com.pliniopalmer.presupuesto.data.local.model.SubcategoriaConGastos
import com.pliniopalmer.presupuesto.ui.model.FinancialOverview
import com.pliniopalmer.presupuesto.ui.model.MomentoPeriodo
import com.pliniopalmer.presupuesto.ui.model.PeriodoEstadisticas
import com.pliniopalmer.presupuesto.ui.viewmodel.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class EstadisticasTest {

    private val zona = ZoneId.of("America/Santo_Domingo")
    private val abril = YearMonth.of(2026, 4) // 30 días
    private val hoy = LocalDate.of(2026, 4, 10)

    private fun dia(mes: Int, dia: Int, anio: Int = 2026): LocalDate = LocalDate.of(anio, mes, dia)

    private fun millis(fecha: LocalDate) = fecha.atTime(12, 0).atZone(zona).toInstant().toEpochMilli()

    private fun ingreso(fecha: LocalDate, monto: Double) =
        IngresoEntity(usuarioId = 1, monto = monto, descripcion = "", fecha = millis(fecha))

    private fun sub(
        id: Long,
        vararg gastos: Pair<LocalDate, Double>,
        presupuesto: Double? = null,
        tipo: TipoSubcategoria = TipoSubcategoria.MENSUAL
    ) = SubcategoriaConGastos(
        subcategoria = SubcategoriaEntity(id = id, categoriaId = 1, nombre = "Sub $id", tipo = tipo),
        gastos = gastos.map { (fecha, monto) ->
            GastoEntity(subcategoriaId = id, monto = monto, descripcion = "", fecha = millis(fecha))
        },
        presupuestos = listOfNotNull(
            presupuesto?.let { PresupuestoMensualEntity(subcategoriaId = id, mes = abril.toString(), monto = it) }
        )
    )

    private fun categoria(id: Long, vararg subs: SubcategoriaConGastos, esAhorros: Boolean = false) =
        CategoriaConSubcategorias(
            CategoriaPrincipalEntity(id = id, usuarioId = 1, nombre = "Categoría $id", esAhorros = esAhorros),
            subs.toList()
        )

    private fun prestamo(fecha: LocalDate, monto: Double, antiguo: Boolean = false) = PersonaConMovimientos(
        PersonaEntity(id = 1, usuarioId = 1, nombre = "Juan"),
        listOf(
            MovimientoPrestamoEntity(
                personaId = 1, tipo = TipoMovimientoPrestamo.PRESTAMO, monto = monto,
                descripcion = "", fecha = millis(fecha), esAntiguo = antiguo
            )
        )
    )

    private fun estadisticas(
        periodo: PeriodoEstadisticas = PeriodoEstadisticas(abril),
        ingresos: List<IngresoEntity> = emptyList(),
        categorias: List<CategoriaConSubcategorias> = emptyList(),
        personas: List<PersonaConMovimientos> = emptyList(),
        hoy: LocalDate = this.hoy
    ) = MainViewModel.calculateEstadisticas(ingresos, categorias, personas, periodo, hoy, zona)

    private fun proyeccionMes(vararg subs: SubcategoriaConGastos, hoy: LocalDate = this.hoy) =
        MainViewModel.calculateProyeccionMes(
            listOf(ingreso(dia(4, 1), 1000.0)), listOf(categoria(1, *subs)), emptyList(), hoy, zona
        )

    @Test
    fun loQueQuedaDelMesYDelAnio() {
        val ingresos = listOf(ingreso(dia(12, 31, 2025), 50.0), ingreso(dia(3, 5), 500.0), ingreso(dia(4, 30), 1000.0))
        val categorias = listOf(categoria(1, sub(1, dia(3, 6) to 100.0, dia(4, 1) to 300.0)))
        val personas = listOf(prestamo(dia(4, 2), 200.0), prestamo(dia(4, 2), 999.0, antiguo = true))

        val mes = estadisticas(PeriodoEstadisticas(abril), ingresos, categorias, personas)
        assertEquals(500.0, mes.balance, 0.0)
        assertEquals(200.0, mes.prestado, 0.0)

        val anio = estadisticas(PeriodoEstadisticas(abril, esAnual = true), ingresos, categorias, personas)
        assertEquals(900.0, anio.balance, 0.0)
        assertEquals(listOf(abril, abril.minusMonths(1)), anio.meses.map { it.mes })
    }

    @Test
    fun soloUnPeriodoCerradoTieneDineroAlCierre() {
        val ingresos = listOf(ingreso(dia(2, 5), 100.0), ingreso(dia(3, 5), 500.0), ingreso(dia(4, 5), 1000.0))

        val marzo = estadisticas(PeriodoEstadisticas(abril.minusMonths(1)), ingresos)
        assertEquals(MomentoPeriodo.CERRADO, marzo.momento)
        assertEquals(600.0, marzo.dineroAlCierre!!, 0.0)
        assertNull(marzo.proyeccion)

        assertNull(estadisticas(ingresos = ingresos).dineroAlCierre)
        assertEquals(MomentoPeriodo.FUTURO, estadisticas(PeriodoEstadisticas(abril.plusMonths(1))).momento)
    }

    @Test
    fun ahorrarNoReduceLoQueQuedaYMoverEntreAhorrosNoCuenta() {
        val deposito = TraspasoEntity(id = 1, origenId = null, destinoId = 1, monto = 400.0, mes = abril.toString())
        val entreAhorros = TraspasoEntity(id = 2, origenId = 1, destinoId = 2, monto = 150.0, mes = abril.toString())
        val ahorros = categoria(
            1,
            sub(1, tipo = TipoSubcategoria.FONDO)
                .copy(traspasosEntrantes = listOf(deposito), traspasosSalientes = listOf(entreAhorros)),
            sub(2, tipo = TipoSubcategoria.FONDO).copy(traspasosEntrantes = listOf(entreAhorros)),
            esAhorros = true
        )

        val estado = estadisticas(ingresos = listOf(ingreso(dia(4, 1), 1000.0)), categorias = listOf(ahorros))

        assertEquals(1000.0, estado.balance, 0.0)
        assertEquals(400.0, estado.ahorrado, 0.0)
    }

    @Test
    fun tuDineroHoyEsLoQueEntroMenosLoQueSalio() {
        val deposito = TraspasoEntity(id = 1, origenId = null, destinoId = 2, monto = 400.0, mes = abril.toString())
        val categorias = listOf(
            categoria(1, sub(1, dia(4, 2) to 100.0, presupuesto = 300.0)),
            categoria(2, sub(2, tipo = TipoSubcategoria.FONDO).copy(traspasosEntrantes = listOf(deposito)), esAhorros = true)
        )
        val overview = FinancialOverview(
            dineroRealDisponible = MainViewModel.calculateDineroRealDisponible(1000.0, categorias, abril, zona),
            totalApartado = MainViewModel.calculateApartado(categorias, abril, zona),
            totalAhorros = MainViewModel.calculateTotalAhorros(categorias)
        )

        assertEquals(900.0, overview.dineroTotal, 0.0)
        assertEquals(400.0, overview.totalAhorros, 0.0)
        assertEquals(200.0, overview.totalApartado - overview.totalAhorros, 0.0)
    }

    @Test
    fun categoriasDeMayorAMenorGasto() {
        val gastos = estadisticas(
            categorias = listOf(
                categoria(1, sub(1, dia(4, 1) to 100.0)),
                categoria(2, sub(2, dia(4, 1) to 50.0, presupuesto = 20.0), sub(3, dia(4, 2) to 250.0, presupuesto = 300.0)),
                categoria(3, sub(4, dia(3, 1) to 80.0))
            )
        ).categorias

        assertEquals(listOf(2L, 1L), gastos.map { it.id })
        assertEquals(0.75f, gastos.first().proporcion, 0.001f)
        assertEquals(listOf(3L, 2L), gastos.first().subcategorias.map { it.id })
        assertEquals(30.0, gastos.first().excedido, 0.0)
    }

    @Test
    fun elMesEnCursoSeComparaHastaLaMismaFecha() {
        fun diferencia(sub: SubcategoriaConGastos, hoy: LocalDate) = estadisticas(
            PeriodoEstadisticas(YearMonth.from(hoy)), categorias = listOf(categoria(1, sub)), hoy = hoy
        ).categorias.single().diferencia

        val gastos = sub(1, dia(3, 10) to 60.0, dia(3, 11) to 500.0, dia(4, 10) to 100.0, dia(4, 20) to 700.0)
        assertEquals(40.0, diferencia(gastos, hoy)!!, 0.0)

        // El 31 de mayo se compara con todo abril
        assertEquals(10.0, diferencia(sub(1, dia(4, 30) to 20.0, dia(5, 31) to 30.0), dia(5, 31))!!, 0.0)

        assertNull(diferencia(sub(1, dia(3, 11) to 500.0, dia(4, 10) to 100.0), hoy))
    }

    @Test
    fun unMesCerradoSeComparaCompleto() {
        val estado = estadisticas(
            PeriodoEstadisticas(abril.minusMonths(1)),
            categorias = listOf(categoria(1, sub(1, dia(2, 28) to 30.0, dia(3, 31) to 50.0)))
        )

        assertEquals(20.0, estado.categorias.single().diferencia!!, 0.0)
    }

    @Test
    fun proyeccionDelMesSegunElTipoDeGasto() {
        // Varios gastos: 100 en 10 días son 300 en 30
        assertEquals(700.0, proyeccionMes(sub(1, dia(4, 2) to 40.0, dia(4, 9) to 60.0))!!, 0.0)
        // Un gasto único no se repite
        assertEquals(600.0, proyeccionMes(sub(1, dia(4, 1) to 400.0, presupuesto = 500.0))!!, 0.0)
        // Sin gastos cuenta el presupuesto
        assertEquals(750.0, proyeccionMes(sub(1, presupuesto = 250.0))!!, 0.0)
        // De un fondo, solo lo gastado
        assertEquals(
            900.0,
            proyeccionMes(sub(1, dia(4, 2) to 40.0, dia(4, 9) to 60.0, presupuesto = 500.0, tipo = TipoSubcategoria.FONDO))!!,
            0.0
        )
        // Nunca menos de lo ya registrado, aunque sea con fecha futura
        assertEquals(
            100.0,
            proyeccionMes(sub(1, dia(4, 2) to 40.0, dia(4, 9) to 60.0, dia(4, 25) to 800.0))!!,
            0.0
        )
    }

    @Test
    fun sinProyeccionDelMesAntesDelDiaSiete() {
        assertNull(proyeccionMes(hoy = dia(4, 6)))
        assertEquals(1000.0, proyeccionMes(hoy = dia(4, 7))!!, 0.0)
    }

    @Test
    fun proyeccionDelAnio() {
        fun proyeccion(hoy: LocalDate, vararg ingresos: IngresoEntity) =
            MainViewModel.calculateProyeccionAnio(ingresos.toList(), emptyList(), emptyList(), hoy, zona)

        // Empezó en febrero: 600 en dos meses, 100 en abril y 8 meses a 300
        assertEquals(
            3100.0,
            proyeccion(hoy, ingreso(dia(2, 1), 200.0), ingreso(dia(3, 1), 400.0), ingreso(dia(4, 1), 100.0))!!,
            0.0
        )
        assertNull(proyeccion(hoy, ingreso(dia(4, 1), 100.0)))
        // En diciembre no faltan meses que estimar
        assertEquals(100.0, proyeccion(dia(12, 10), ingreso(dia(12, 1), 100.0))!!, 0.0)
    }
}
