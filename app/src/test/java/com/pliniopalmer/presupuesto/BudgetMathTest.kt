package com.pliniopalmer.presupuesto

import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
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

    private fun fondo(id: Long, guardado: Map<YearMonth, Double>, vararg gastos: Pair<Long, Double>) =
        sub(id, guardado, *gastos).let {
            it.copy(subcategoria = it.subcategoria.copy(tipo = TipoSubcategoria.FONDO))
        }

    private fun sinAsignar(ingresos: Double, mesReal: YearMonth, vararg subs: SubcategoriaConGastos) =
        MainViewModel.calculateDineroRealDisponible(ingresos, categorias(*subs), mesReal, zona)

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
    fun loGuardadoEnUnMesSeGastaEnElSiguienteYElFondoQuedaEnCero() {
        val abril = marzo.plusMonths(1)
        val mayo = marzo.plusMonths(2)
        val antes = fondo(1, mapOf(marzo to 50000.0))
        val despues = fondo(1, mapOf(marzo to 50000.0), fecha(abril) to 50000.0)

        assertEquals(50000.0, resumen(antes, abril).restante, 0.0)
        assertEquals(30000.0, sinAsignar(80000.0, abril, antes), 0.0)

        // Queda en cero sin alerta, y el mes siguiente no se vuelve a apartar nada
        for (mes in listOf(abril, mayo)) {
            assertEquals(0.0, resumen(despues, mes).restante, 0.0)
            assertEquals(BudgetStatus.DISPONIBLE, resumen(despues, mes).status)
            assertEquals(30000.0, sinAsignar(80000.0, mes, despues), 0.0)
        }
        // El mes en que se guardó sigue mostrando su saldo de entonces
        assertEquals(50000.0, resumen(despues, marzo).restante, 0.0)
    }

    @Test
    fun elFondoAcumulaVariosMeses() {
        val sub = fondo(
            1,
            mapOf(marzo.minusMonths(2) to 100.0, marzo.minusMonths(1) to 100.0, marzo to 50.0),
            fecha(marzo.minusMonths(1)) to 30.0,
            fecha(marzo) to 20.0
        )
        val summary = resumen(sub, marzo)

        assertEquals(170.0, summary.saldoAnterior, 0.0)
        assertEquals(50.0, summary.asignadoMes, 0.0)
        assertEquals(200.0, summary.restante, 0.0)
    }

    @Test
    fun elSobregiroDeUnFondoSaleDeSinAsignar() {
        val sub = fondo(1, mapOf(marzo to 100.0), fecha(marzo) to 130.0)

        assertEquals(-30.0, resumen(sub, marzo).restante, 0.0)
        assertEquals(BudgetStatus.AGOTADO_O_EXCEDIDO, resumen(sub, marzo).status)
        assertEquals(870.0, sinAsignar(1000.0, marzo, sub), 0.0)
        // Y se arrastra: lo próximo que se guarde cubre primero el faltante
        assertEquals(-30.0, resumen(sub, marzo.plusMonths(1)).saldoAnterior, 0.0)
    }

    @Test
    fun gastoFuturoDelFondoNoSeDescuentaDosVeces() {
        val sub = fondo(1, mapOf(marzo to 100.0), fecha(marzo.plusMonths(1)) to 60.0)

        assertEquals(900.0, sinAsignar(1000.0, marzo, sub), 0.0)
        assertEquals(40.0, resumen(sub, marzo).movible, 0.0)
    }

    @Test
    fun losTraspasosSacanDeUnFondoYEntranEnOtro() {
        val aFondo = TraspasoEntity(id = 1, origenId = 1, destinoId = 2, monto = 30.0, mes = marzo.toString())
        val aSinAsignar = TraspasoEntity(id = 2, origenId = 1, destinoId = null, monto = 20.0, mes = marzo.toString())
        val origen = fondo(1, mapOf(marzo to 100.0)).copy(traspasosSalientes = listOf(aFondo, aSinAsignar))
        val destino = fondo(2, emptyMap()).copy(traspasosEntrantes = listOf(aFondo))
        val (resumenOrigen, resumenDestino) =
            MainViewModel.calculateCategoriaSummaries(categorias(origen, destino), marzo, zona).single().subcategorias

        assertEquals(50.0, resumenOrigen.restante, 0.0)
        assertEquals(listOf("Hacia Sub 2", "Hacia Sin asignar"), resumenOrigen.traspasos.map { it.descripcion })
        assertEquals(30.0, resumenDestino.restante, 0.0)
        assertEquals("Desde Sub 1", resumenDestino.traspasos.single().descripcion)
        // Solo lo devuelto aumenta "Sin asignar"
        assertEquals(920.0, sinAsignar(1000.0, marzo, origen, destino), 0.0)
    }

    private fun ahorro(inicial: Double, vararg gastos: Pair<Long, Double>) =
        fondo(1, emptyMap(), *gastos).let { it.copy(subcategoria = it.subcategoria.copy(saldoInicial = inicial)) }

    private fun deposito(monto: Double, mes: YearMonth = marzo) =
        TraspasoEntity(origenId = null, destinoId = 1, monto = monto, mes = mes.toString())

    private fun retiro(monto: Double, mes: YearMonth = marzo) =
        TraspasoEntity(origenId = 1, destinoId = null, monto = monto, mes = mes.toString())

    @Test
    fun elSaldoInicialDeUnAhorroNoAfectaSinAsignar() {
        val sub = ahorro(50000.0)

        for (mes in listOf(marzo.minusMonths(1), marzo, marzo.plusMonths(1))) {
            assertEquals(1000.0, sinAsignar(1000.0, mes, sub), 0.0)
            assertEquals(50000.0, resumen(sub, mes).restante, 0.0)
        }
        assertEquals(50000.0, resumen(sub, marzo).movible, 0.0)
    }

    @Test
    fun ahorrarBajaSinAsignarYRetirarLoSube() {
        val conDeposito = ahorro(5000.0).copy(traspasosEntrantes = listOf(deposito(300.0)))
        assertEquals(700.0, sinAsignar(1000.0, marzo, conDeposito), 0.0)
        assertEquals(5300.0, resumen(conDeposito, marzo).saldoTotal, 0.0)

        // Retira lo depositado y además 200 del saldo viejo
        val conRetiro = conDeposito.copy(traspasosSalientes = listOf(retiro(500.0)))
        assertEquals(1200.0, sinAsignar(1000.0, marzo, conRetiro), 0.0)
        assertEquals(4800.0, resumen(conRetiro, marzo).saldoTotal, 0.0)
    }

    @Test
    fun gastarDesdeUnAhorroNoTocaSinAsignar() {
        val sub = ahorro(5000.0, fecha(marzo) to 2000.0)

        assertEquals(1000.0, sinAsignar(1000.0, marzo, sub), 0.0)
        assertEquals(3000.0, resumen(sub, marzo).restante, 0.0)
    }

    @Test
    fun elModuloDeAhorrosMuestraTodosLosMeses() {
        val sub = ahorro(100.0, fecha(marzo) to 10.0).copy(
            traspasosEntrantes = listOf(deposito(50.0, marzo.minusMonths(1)).copy(descripcion = "Bono")),
            traspasosSalientes = listOf(retiro(20.0, marzo.plusMonths(1)))
        )
        val normales = categorias(sub)
        val ahorros = normales.map { it.copy(categoria = it.categoria.copy(esAhorros = true)) }
        val summary = MainViewModel.calculateAhorros(ahorros, zona).single()

        assertEquals(120.0, summary.saldo, 0.0)
        assertEquals(listOf("Retirado", "Gasto", "Bono"), summary.movimientos.map { it.titulo })
        assertEquals(listOf(-20.0, -10.0, 50.0), summary.movimientos.map { it.monto })
        assertEquals(0, MainViewModel.calculateAhorros(normales, zona).size)
    }

    private fun movimiento(tipo: TipoMovimientoPrestamo, monto: Double, antiguo: Boolean = false) =
        MovimientoPrestamoEntity(
            personaId = 1, tipo = tipo, monto = monto, descripcion = "", fecha = fecha(marzo), esAntiguo = antiguo
        )

    /** Deuda y "Sin asignar" con 1000 de otros ingresos; cada pago nuevo es también un ingreso. */
    private fun prestamos(vararg movimientos: MovimientoPrestamoEntity): Pair<Double, Double> {
        val personas = listOf(PersonaConMovimientos(PersonaEntity(id = 1, usuarioId = 1, nombre = "Juan"), movimientos.toList()))
        val pagos = movimientos.filter { it.tipo == TipoMovimientoPrestamo.PAGO && !it.esAntiguo }.sumOf { it.monto }
        return MainViewModel.calculatePersonas(personas).single().deuda to MainViewModel.calculateDineroRealDisponible(
            1000.0 + pagos, emptyList(), marzo, zona, MainViewModel.calculatePrestado(personas)
        )
    }

    @Test
    fun soloLosPrestamosNuevosSalenDeSinAsignar() {
        val viejo = movimiento(TipoMovimientoPrestamo.PRESTAMO, 5000.0, antiguo = true)
        val nuevo = movimiento(TipoMovimientoPrestamo.PRESTAMO, 300.0)

        assertEquals(5000.0 to 1000.0, prestamos(viejo))
        assertEquals(5300.0 to 700.0, prestamos(viejo, nuevo))
    }

    @Test
    fun losPagosBajanLaDeudaYEntranComoIngreso() {
        val nuevo = movimiento(TipoMovimientoPrestamo.PRESTAMO, 300.0)
        val viejo = movimiento(TipoMovimientoPrestamo.PRESTAMO, 300.0, antiguo = true)
        val pago = movimiento(TipoMovimientoPrestamo.PAGO, 300.0)

        // Prestar y cobrar deja todo como estaba; cobrar algo antiguo es dinero que entra
        assertEquals(0.0 to 1000.0, prestamos(nuevo, pago))
        assertEquals(0.0 to 1300.0, prestamos(viejo, pago))
        assertEquals(0.0 to 1000.0, prestamos(viejo, pago.copy(esAntiguo = true)))
    }

    @Test
    fun laIdentidadContableCuadra() {
        val ahorro = ahorro(5000.0, fecha(marzo) to 100.0).copy(traspasosSalientes = listOf(retiro(4000.0)))
        val mensual = sub(2, mapOf(marzo to 200.0), fecha(marzo) to 250.0)
        val categorias = categorias(ahorro, mensual)
        val prestado = 400.0
        val sinAsignar = MainViewModel.calculateDineroRealDisponible(1000.0, categorias, marzo, zona, prestado)

        assertEquals(4350.0, sinAsignar, 0.0)
        assertEquals(
            1000.0 + MainViewModel.calculateAhorroInicial(categorias),
            MainViewModel.calculateGastadoHistorico(categorias) + prestado +
                MainViewModel.calculateApartado(categorias, marzo, zona) + sinAsignar,
            0.0
        )
    }

    @Test
    fun losCentavosNoDejanResiduos() {
        val sub = fondo(1, mapOf(marzo to 0.1, marzo.plusMonths(1) to 0.2), fecha(marzo.plusMonths(1)) to 0.3)

        assertEquals(0.0, resumen(sub, marzo.plusMonths(1)).restante, 0.0)
        assertEquals(BudgetStatus.DISPONIBLE, resumen(sub, marzo.plusMonths(1)).status)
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
