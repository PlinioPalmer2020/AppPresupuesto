package com.pliniopalmer.presupuesto.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.IngresoEntity
import com.pliniopalmer.presupuesto.data.local.entity.MovimientoPrestamoEntity
import com.pliniopalmer.presupuesto.data.local.entity.PersonaEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.entity.TipoMovimientoPrestamo
import com.pliniopalmer.presupuesto.data.local.entity.TipoSubcategoria
import com.pliniopalmer.presupuesto.data.local.entity.UsuarioEntity
import com.pliniopalmer.presupuesto.data.local.model.CategoriaConSubcategorias
import com.pliniopalmer.presupuesto.data.local.model.PersonaConMovimientos
import com.pliniopalmer.presupuesto.data.local.model.SubcategoriaConGastos
import com.pliniopalmer.presupuesto.data.repository.PresupuestoRepository
import com.pliniopalmer.presupuesto.ui.model.AhorroSummary
import com.pliniopalmer.presupuesto.ui.model.AhorrosState
import com.pliniopalmer.presupuesto.ui.model.BudgetStatus
import com.pliniopalmer.presupuesto.ui.model.CategoriaSummary
import com.pliniopalmer.presupuesto.ui.model.EstadisticasState
import com.pliniopalmer.presupuesto.ui.model.FinancialOverview
import com.pliniopalmer.presupuesto.ui.model.GastoPorCategoria
import com.pliniopalmer.presupuesto.ui.model.GastoPorSubcategoria
import com.pliniopalmer.presupuesto.ui.model.MainUiState
import com.pliniopalmer.presupuesto.ui.model.MomentoPeriodo
import com.pliniopalmer.presupuesto.ui.model.MovimientoAhorro
import com.pliniopalmer.presupuesto.ui.model.PeriodoEstadisticas
import com.pliniopalmer.presupuesto.ui.model.PersonaSummary
import com.pliniopalmer.presupuesto.ui.model.PrestamosState
import com.pliniopalmer.presupuesto.ui.model.ResumenMes
import com.pliniopalmer.presupuesto.ui.model.SubcategoriaSummary
import com.pliniopalmer.presupuesto.ui.model.TraspasoItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: PresupuestoRepository
) : ViewModel() {

    val usuarios: StateFlow<List<UsuarioEntity>> = repository.usuariosFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeUserId: StateFlow<Long?> = repository.activeUserIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeUsuario: StateFlow<UsuarioEntity?> = combine(
        usuarios,
        activeUserId
    ) { users, activeId ->
        if (users.isEmpty()) null
        else users.find { it.id == activeId } ?: users.first()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val ingresos: StateFlow<List<IngresoEntity>> = activeUsuario
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList())
            else repository.getIngresosFlow(user.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val rawCategorias: StateFlow<List<CategoriaConSubcategorias>> = activeUsuario
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList())
            else repository.getCategoriasConSubcategoriasFlow(user.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        
    private val rawPersonas: StateFlow<List<PersonaConMovimientos>> = activeUsuario
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList())
            else repository.getPersonasConMovimientosFlow(user.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ahorrosState: StateFlow<AhorrosState> = rawCategorias
        .map { AhorrosState(calculateAhorros(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AhorrosState())

    val prestamosState: StateFlow<PrestamosState> = rawPersonas
        .map { PrestamosState(calculatePersonas(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PrestamosState())

    /** Día y mes del calendario. Se refrescan al volver a la app por si cambiaron mientras estaba abierta. */
    private val hoy = MutableStateFlow(LocalDate.now())
    private val mesReal = MutableStateFlow(YearMonth.from(hoy.value))

    private val _currentMes = MutableStateFlow(mesReal.value)

    /** Mes que se está viendo y editando. */
    val currentMes: StateFlow<YearMonth> = _currentMes.asStateFlow()

    val uiState: StateFlow<MainUiState> = combine(
        usuarios,
        activeUsuario,
        ingresos,
        rawCategorias,
        combine(currentMes, mesReal, rawPersonas) { seleccionado, real, personas -> Triple(seleccionado, real, personas) }
    ) { userList, currentUser, incomeList, categoryRelations, (mes, real, personas) ->
        val categorySummaries = calculateCategoriaSummaries(categoryRelations, mes)

        val totalIngresosAllTime = incomeList.sumOf { it.monto }
        // Los ahorros no son presupuesto del mes: uno grande lo inflaría sin significar nada
        val categoriasDelMes = categorySummaries.filterNot { it.categoria.esAhorros }
        val totalPresupuestadoActual = categoriasDelMes.sumOf { it.presupuestoTotal }
        val totalGastadoActual = categoriasDelMes.sumOf { it.gastadoTotal }
        val totalPrestado = calculatePrestado(personas)

        // El dinero real es el de hoy: no depende del mes que se esté viendo
        val dineroRealDisponible = calculateDineroRealDisponible(
            totalIngresosAllTime, categoryRelations, real, totalPrestado = totalPrestado
        )

        val overview = FinancialOverview(
            dineroRealDisponible = dineroRealDisponible,
            totalIngresos = totalIngresosAllTime,
            ahorroInicial = calculateAhorroInicial(categoryRelations),
            totalPrestado = totalPrestado,
            gastadoHistorico = calculateGastadoHistorico(categoryRelations),
            totalApartado = calculateApartado(categoryRelations, real),
            totalAhorros = calculateTotalAhorros(categoryRelations),
            totalPresupuestado = totalPresupuestadoActual,
            totalGastado = totalGastadoActual
        )

        MainUiState(
            isLoading = false,
            usuarios = userList,
            activeUsuario = currentUser,
            mesSeleccionado = mes,
            mesReal = real,
            overview = overview,
            categorias = categorySummaries
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MainUiState(isLoading = true))
    
    private val _periodoEstadisticas = MutableStateFlow(PeriodoEstadisticas(mesReal.value))

    val estadisticasState: StateFlow<EstadisticasState> = combine(
        ingresos,
        rawCategorias,
        rawPersonas,
        _periodoEstadisticas,
        hoy
    ) { incomeList, categoryRelations, personas, periodo, dia ->
        calculateEstadisticas(incomeList, categoryRelations, personas, periodo, dia)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EstadisticasState(isLoading = true))

    fun verEstadisticasPorAnio(esAnual: Boolean) {
        _periodoEstadisticas.update { it.copy(esAnual = esAnual) }
    }

    fun moverPeriodoEstadisticas(pasos: Long) {
        _periodoEstadisticas.update { it.mover(pasos) }
    }

    fun irAlPeriodoActual() {
        actualizarMesReal()
        _periodoEstadisticas.update { it.copy(mes = mesReal.value) }
    }

    fun verEstadisticasDelMes(mes: YearMonth) {
        _periodoEstadisticas.value = PeriodoEstadisticas(mes)
    }

    fun mesAnterior() {
        _currentMes.update { it.minusMonths(1) }
    }

    fun mesSiguiente() {
        _currentMes.update { it.plusMonths(1) }
    }

    fun irAlMesReal() {
        actualizarMesReal()
        _currentMes.value = mesReal.value
    }

    /** Si el calendario cambió de mes y se estaba viendo el mes en curso, avanza también la vista. */
    fun actualizarMesReal() {
        hoy.value = LocalDate.now()
        val anterior = mesReal.value
        val ahora = YearMonth.from(hoy.value)
        if (ahora == anterior) return
        mesReal.value = ahora
        _currentMes.compareAndSet(anterior, ahora)
        _periodoEstadisticas.update { if (it.mes == anterior) it.copy(mes = ahora) else it }
    }

    /** Borra todos los perfiles y sus datos; la app vuelve a la pantalla de bienvenida. */
    fun borrarTodosLosDatos() {
        viewModelScope.launch {
            repository.borrarTodosLosDatos()
            irAlMesReal()
            _periodoEstadisticas.value = PeriodoEstadisticas(mesReal.value)
        }
    }

    fun createUsuario(nombre: String) {
        viewModelScope.launch {
            repository.createUsuario(nombre.trim())
        }
    }

    fun selectUsuario(userId: Long) {
        viewModelScope.launch {
            repository.setActiveUserId(userId)
        }
    }

    fun addIngreso(monto: Double, descripcion: String, fecha: Long = fechaParaMes(currentMes.value)) {
        val user = activeUsuario.value ?: return
        viewModelScope.launch {
            repository.addIngreso(
                usuarioId = user.id,
                monto = monto,
                descripcion = descripcion.trim(),
                fecha = fecha
            )
        }
    }

    fun updateIngreso(ingreso: IngresoEntity) {
        viewModelScope.launch {
            repository.updateIngreso(ingreso)
        }
    }

    fun deleteIngreso(ingreso: IngresoEntity) {
        viewModelScope.launch {
            repository.deleteIngreso(ingreso)
        }
    }

    fun addCategoria(nombre: String, icono: String? = null) {
        val user = activeUsuario.value ?: return
        viewModelScope.launch {
            repository.addCategoria(
                usuarioId = user.id,
                nombre = nombre.trim(),
                icono = icono
            )
        }
    }

    fun updateCategoria(categoria: CategoriaPrincipalEntity) {
        viewModelScope.launch {
            repository.updateCategoria(categoria)
        }
    }

    fun deleteCategoria(categoriaId: Long) {
        viewModelScope.launch {
            repository.deleteCategoria(categoriaId)
        }
    }

    fun addSubcategoria(categoriaId: Long, nombre: String, presupuesto: Double, tipo: TipoSubcategoria) {
        val mes = currentMes.value.toString()
        viewModelScope.launch {
            repository.addSubcategoria(
                categoriaId = categoriaId,
                nombre = nombre.trim(),
                presupuesto = presupuesto,
                mes = mes,
                tipo = tipo
            )
        }
    }

    fun updateSubcategoria(subcategoria: SubcategoriaEntity, presupuesto: Double) {
        val mes = currentMes.value.toString()
        viewModelScope.launch {
            repository.updateSubcategoria(subcategoria, mes, presupuesto)
        }
    }

    /** Mueve dinero de un fondo a otro, o a "Sin asignar" si [destinoId] es nulo. */
    fun moverDinero(origenId: Long, destinoId: Long?, monto: Double) {
        val mes = currentMes.value.toString()
        viewModelScope.launch {
            repository.addTraspaso(origenId, destinoId, monto, mes)
        }
    }

    fun addAhorro(nombre: String, saldoInicial: Double) {
        val user = activeUsuario.value ?: return
        viewModelScope.launch {
            repository.addAhorro(user.id, nombre.trim(), saldoInicial)
        }
    }

    fun updateAhorro(ahorro: SubcategoriaEntity) {
        viewModelScope.launch {
            repository.updateAhorro(ahorro)
        }
    }

    /** Pasa dinero de "Sin asignar" a un ahorro. */
    fun ahorrar(ahorroId: Long, monto: Double, descripcion: String, fecha: Long) {
        viewModelScope.launch {
            repository.addTraspaso(null, ahorroId, monto, mesDe(fecha).toString(), descripcion.trim().ifEmpty { null }, fecha)
        }
    }

    /** Devuelve dinero de un ahorro a "Sin asignar". */
    fun retirarAhorro(ahorroId: Long, monto: Double, descripcion: String, fecha: Long) {
        viewModelScope.launch {
            repository.addTraspaso(ahorroId, null, monto, mesDe(fecha).toString(), descripcion.trim().ifEmpty { null }, fecha)
        }
    }

    fun addPersona(nombre: String, monto: Double, descripcion: String, fecha: Long, esAntiguo: Boolean) {
        val user = activeUsuario.value ?: return
        viewModelScope.launch {
            repository.addPersona(user.id, nombre.trim(), monto, descripcion.trim(), fecha, esAntiguo)
        }
    }

    fun updatePersona(persona: PersonaEntity) {
        viewModelScope.launch {
            repository.updatePersona(persona)
        }
    }

    fun deletePersona(personaId: Long) {
        viewModelScope.launch {
            repository.deletePersona(personaId)
        }
    }

    fun addPrestamo(personaId: Long, monto: Double, descripcion: String, fecha: Long, esAntiguo: Boolean) {
        viewModelScope.launch {
            repository.addPrestamo(personaId, monto, descripcion.trim(), fecha, esAntiguo)
        }
    }

    fun addPago(persona: PersonaEntity, monto: Double, descripcion: String, fecha: Long, esAntiguo: Boolean) {
        viewModelScope.launch {
            repository.addPago(persona, monto, descripcion.trim(), fecha, esAntiguo)
        }
    }

    fun deleteMovimientoPrestamo(movimiento: MovimientoPrestamoEntity) {
        viewModelScope.launch {
            repository.deleteMovimientoPrestamo(movimiento)
        }
    }

    fun deleteTraspaso(traspasoId: Long) {
        viewModelScope.launch {
            repository.deleteTraspaso(traspasoId)
        }
    }

    fun deleteSubcategoria(subcategoriaId: Long) {
        viewModelScope.launch {
            repository.deleteSubcategoria(subcategoriaId)
        }
    }

    fun addGasto(subcategoriaId: Long, monto: Double, descripcion: String, fecha: Long = fechaParaMes(currentMes.value)) {
        viewModelScope.launch {
            repository.addGasto(
                subcategoriaId = subcategoriaId,
                monto = monto,
                descripcion = descripcion.trim(),
                fecha = fecha
            )
        }
    }

    fun updateGasto(gasto: GastoEntity) {
        viewModelScope.launch {
            repository.updateGasto(gasto)
        }
    }

    fun deleteGasto(gastoId: Long) {
        viewModelScope.launch {
            repository.deleteGasto(gastoId)
        }
    }

    companion object {
        /**
         * Fecha para un movimiento nuevo en [mes]: ahora mismo si es el mes en curso; si no, el
         * mismo día del mes (o el último, si no existe) a mediodía.
         */
        fun fechaParaMes(
            mes: YearMonth,
            hoy: LocalDate = LocalDate.now(),
            zona: ZoneId = ZoneId.systemDefault()
        ): Long {
            if (mes == YearMonth.from(hoy)) return System.currentTimeMillis()
            val dia = minOf(hoy.dayOfMonth, mes.lengthOfMonth())
            return mes.atDay(dia).atTime(12, 0).atZone(zona).toInstant().toEpochMilli()
        }

        fun mesDe(fecha: Long, zona: ZoneId = ZoneId.systemDefault()): YearMonth =
            YearMonth.from(Instant.ofEpochMilli(fecha).atZone(zona))

        fun calculateCategoriaSummaries(
            categorias: List<CategoriaConSubcategorias>,
            mes: YearMonth,
            zona: ZoneId = ZoneId.systemDefault()
        ): List<CategoriaSummary> {
            val inicio = mes.atDay(1).atStartOfDay(zona).toInstant().toEpochMilli()
            val fin = mes.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant().toEpochMilli()
            val nombres = nombresDe(categorias)
            return categorias.map { calculateCategoriaSummary(it, inicio, fin, mes.toString(), nombres) }
        }

        /**
         * Dinero reservado a hoy: lo que queda por gastar de las mensuales en [mesReal] más el saldo
         * de los fondos. Un saldo negativo no reserva nada; ese exceso ya salió de "Sin asignar".
         */
        fun calculateApartado(
            categorias: List<CategoriaConSubcategorias>,
            mesReal: YearMonth,
            zona: ZoneId = ZoneId.systemDefault()
        ): Double = calculateCategoriaSummaries(categorias, mesReal, zona)
            .flatMap { it.subcategorias }
            .sumOf { (if (it.esFondo) it.saldoTotal else it.restante).coerceAtLeast(0.0) }

        fun calculateGastadoHistorico(categorias: List<CategoriaConSubcategorias>): Double =
            categorias.sumOf { cat ->
                cat.subcategoriasConGastos.sumOf { sub -> sub.gastos.sumOf { it.monto } }
            }

        /** Lo que los fondos ya tenían al registrarlos: está en lo apartado, pero no en los ingresos. */
        fun calculateAhorroInicial(categorias: List<CategoriaConSubcategorias>): Double =
            categorias.sumOf { cat ->
                cat.subcategoriasConGastos.map { it.subcategoria }
                    .filter { it.tipo == TipoSubcategoria.FONDO }
                    .sumOf { it.saldoInicial }
            }

        /** Préstamos que salieron de "Sin asignar"; los antiguos solo cuentan para la deuda. */
        private fun prestamosNuevos(personas: List<PersonaConMovimientos>) =
            personas.flatMap { it.movimientos }
                .filter { it.tipo == TipoMovimientoPrestamo.PRESTAMO && !it.esAntiguo }

        fun calculatePrestado(personas: List<PersonaConMovimientos>): Double =
            prestamosNuevos(personas).sumOf { it.monto }

        fun calculatePersonas(personas: List<PersonaConMovimientos>): List<PersonaSummary> =
            personas.map { rel ->
                PersonaSummary(
                    persona = rel.persona,
                    deuda = redondear(
                        rel.movimientos.sumOf { if (it.tipo == TipoMovimientoPrestamo.PRESTAMO) it.monto else -it.monto }
                    ),
                    movimientos = rel.movimientos.sortedWith(
                        compareByDescending<MovimientoPrestamoEntity> { it.fecha }.thenByDescending { it.id }
                    )
                )
            }

        /** Los fondos de la categoría de ahorros, con su saldo total y todos sus movimientos. */
        fun calculateAhorros(
            categorias: List<CategoriaConSubcategorias>,
            zona: ZoneId = ZoneId.systemDefault()
        ): List<AhorroSummary> {
            val nombres = nombresDe(categorias)
            return categorias.filter { it.categoria.esAhorros }
                .flatMap { it.subcategoriasConGastos }
                .filter { it.subcategoria.tipo == TipoSubcategoria.FONDO }
                .map { sub ->
                    val traspasos = traspasosDe(sub, nombres)
                    val movimientos = traspasos.map { item ->
                        val traspaso = item.traspaso
                        MovimientoAhorro(
                            titulo = traspaso.descripcion ?: when {
                                traspaso.origenId == null -> "Ahorrado"
                                traspaso.destinoId == null -> "Retirado"
                                else -> item.descripcion
                            },
                            mes = traspaso.mes,
                            fecha = traspaso.fecha,
                            monto = item.monto,
                            traspaso = traspaso
                        )
                    } + sub.gastos.map {
                        MovimientoAhorro(it.descripcion, mesDe(it.fecha, zona).toString(), it.fecha, -it.monto, gasto = it)
                    }
                    AhorroSummary(
                        subcategoria = sub.subcategoria,
                        saldo = saldoTotalDe(sub, traspasos),
                        movimientos = movimientos.sortedWith(
                            compareByDescending<MovimientoAhorro> { it.mes }.thenByDescending { it.fecha ?: 0L }
                        )
                    )
                }
        }

        /** La parte de [calculateApartado] que está en los ahorros. */
        fun calculateTotalAhorros(categorias: List<CategoriaConSubcategorias>): Double =
            calculateAhorros(categorias).sumOf { it.saldo.coerceAtLeast(0.0) }

        /** Antes de este día del mes hay muy pocos gastos para estimar cómo cerrará. */
        private const val PRIMER_DIA_CON_PROYECCION = 7

        fun calculateEstadisticas(
            ingresos: List<IngresoEntity>,
            categorias: List<CategoriaConSubcategorias>,
            personas: List<PersonaConMovimientos>,
            periodo: PeriodoEstadisticas,
            hoy: LocalDate,
            zona: ZoneId = ZoneId.systemDefault()
        ): EstadisticasState {
            val mesReal = YearMonth.from(hoy)
            val meses = resumenesPorMes(ingresos, categorias, personas, zona)
            val delPeriodo = meses.filter { it.mes in periodo.desde..periodo.hasta }
            val momento = when {
                periodo.hasta < mesReal -> MomentoPeriodo.CERRADO
                periodo.desde > mesReal -> MomentoPeriodo.FUTURO
                else -> MomentoPeriodo.EN_CURSO
            }

            return EstadisticasState(
                periodo = periodo,
                momento = momento,
                ingresos = delPeriodo.sumOf { it.ingresos },
                gastado = delPeriodo.sumOf { it.gastado },
                prestado = delPeriodo.sumOf { it.prestado },
                balance = redondear(delPeriodo.sumOf { it.balance }),
                ahorrado = calculateAhorradoEn(categorias, periodo),
                proyeccion = when {
                    momento != MomentoPeriodo.EN_CURSO -> null
                    periodo.esAnual -> calculateProyeccionAnio(ingresos, categorias, personas, hoy, zona)
                    else -> calculateProyeccionMes(ingresos, categorias, personas, hoy, zona)
                },
                dineroAlCierre = if (momento == MomentoPeriodo.CERRADO) {
                    redondear(
                        calculateAhorroInicial(categorias) +
                            meses.filter { it.mes <= periodo.hasta }.sumOf { it.balance }
                    )
                } else null,
                categorias = calculateGastoPorCategoria(categorias, periodo, hoy, zona),
                meses = if (periodo.esAnual) delPeriodo.sortedByDescending { it.mes } else emptyList()
            )
        }

        /** Los meses con ingresos, gastos o préstamos nuevos. */
        private fun resumenesPorMes(
            ingresos: List<IngresoEntity>,
            categorias: List<CategoriaConSubcategorias>,
            personas: List<PersonaConMovimientos>,
            zona: ZoneId
        ): List<ResumenMes> {
            fun sumar(movimientos: List<Pair<Long, Double>>): Map<YearMonth, Double> =
                movimientos.groupBy({ mesDe(it.first, zona) }, { it.second }).mapValues { it.value.sum() }

            val ingresado = sumar(ingresos.map { it.fecha to it.monto })
            val gastado = sumar(
                categorias.flatMap { it.subcategoriasConGastos }.flatMap { it.gastos }.map { it.fecha to it.monto }
            )
            val prestado = sumar(prestamosNuevos(personas).map { it.fecha to it.monto })
            return (ingresado.keys + gastado.keys + prestado.keys).map { mes ->
                ResumenMes(mes, ingresado[mes] ?: 0.0, gastado[mes] ?: 0.0, prestado[mes] ?: 0.0)
            }
        }

        /** Mover dinero de un ahorro a otro suma y resta lo mismo, así que no cuenta. */
        private fun calculateAhorradoEn(
            categorias: List<CategoriaConSubcategorias>,
            periodo: PeriodoEstadisticas
        ): Double {
            val meses = periodo.desde.toString()..periodo.hasta.toString()
            return redondear(
                categorias.filter { it.categoria.esAhorros }
                    .flatMap { it.subcategoriasConGastos }
                    .sumOf { sub ->
                        sub.traspasosEntrantes.filter { it.mes in meses }.sumOf { it.monto } -
                            sub.traspasosSalientes.filter { it.mes in meses }.sumOf { it.monto }
                    }
            )
        }

        private fun calculateGastoPorCategoria(
            categorias: List<CategoriaConSubcategorias>,
            periodo: PeriodoEstadisticas,
            hoy: LocalDate,
            zona: ZoneId
        ): List<GastoPorCategoria> {
            fun gastadoEntre(gastos: List<GastoEntity>, desde: LocalDate, hasta: LocalDate) = gastos.filter {
                Instant.ofEpochMilli(it.fecha).atZone(zona).toLocalDate() in desde..hasta
            }.sumOf { it.monto }

            val inicio = periodo.desde.atDay(1)
            val fin = periodo.hasta.atEndOfMonth()
            val anterior = periodo.mover(-1)
            // Un período a medias se compara con el anterior hasta la misma fecha, no completo
            val enCurso = hoy in inicio..fin
            val corte = if (enCurso) hoy else fin
            val corteAnterior = when {
                !enCurso -> anterior.hasta.atEndOfMonth()
                periodo.esAnual -> hoy.minusYears(1)
                else -> hoy.minusMonths(1)
            }
            fun gastadoAntes(gastos: List<GastoEntity>) = gastadoEntre(gastos, anterior.desde.atDay(1), corteAnterior)

            val todos = categorias.flatMap { it.subcategoriasConGastos }.flatMap { it.gastos }
            val total = gastadoEntre(todos, inicio, fin)
            val hayAnterior = gastadoAntes(todos) > 0

            val excedidos = if (periodo.esAnual) emptyMap() else {
                calculateCategoriaSummaries(categorias, periodo.mes, zona)
                    .flatMap { it.subcategorias }
                    .associate { it.subcategoria.id to (-it.restante).coerceAtLeast(0.0) }
            }

            return categorias.mapNotNull { cat ->
                val gastos = cat.subcategoriasConGastos.flatMap { it.gastos }
                val monto = gastadoEntre(gastos, inicio, fin)
                if (monto <= 0) return@mapNotNull null
                GastoPorCategoria(
                    id = cat.categoria.id,
                    nombre = cat.categoria.nombre,
                    monto = monto,
                    proporcion = (monto / total).toFloat(),
                    diferencia = if (hayAnterior) {
                        redondear(gastadoEntre(gastos, inicio, corte) - gastadoAntes(gastos))
                    } else null,
                    subcategorias = cat.subcategoriasConGastos.map { sub ->
                        GastoPorSubcategoria(
                            id = sub.subcategoria.id,
                            nombre = sub.subcategoria.nombre,
                            monto = gastadoEntre(sub.gastos, inicio, fin),
                            excedido = excedidos[sub.subcategoria.id] ?: 0.0
                        )
                    }.filter { it.monto > 0 }.sortedByDescending { it.monto }
                )
            }.sortedByDescending { it.monto }
        }

        /**
         * Con cuánto cerraría el mes de [hoy]. Solo se proyectan al ritmo actual las mensuales con
         * varios gastos: un gasto único (la renta) no se repite, y a una mensual sin gastos
         * probablemente le falta pagarse, así que cuenta su presupuesto. De los fondos, los
         * ingresos y los préstamos se toma solo lo registrado.
         */
        fun calculateProyeccionMes(
            ingresos: List<IngresoEntity>,
            categorias: List<CategoriaConSubcategorias>,
            personas: List<PersonaConMovimientos>,
            hoy: LocalDate,
            zona: ZoneId = ZoneId.systemDefault()
        ): Double? {
            if (hoy.dayOfMonth < PRIMER_DIA_CON_PROYECCION) return null
            val mes = YearMonth.from(hoy)
            val finDeHoy = hoy.plusDays(1).atStartOfDay(zona).toInstant().toEpochMilli()

            val gastoEstimado = calculateCategoriaSummaries(categorias, mes, zona)
                .flatMap { it.subcategorias }
                .sumOf { sub ->
                    val hastaHoy = sub.gastos.filter { it.fecha < finDeHoy }
                    val estimado = when {
                        sub.esFondo || hastaHoy.size == 1 -> 0.0
                        hastaHoy.isEmpty() -> sub.restante + sub.gastadoTotal
                        else -> hastaHoy.sumOf { it.monto } / hoy.dayOfMonth * mes.lengthOfMonth()
                    }
                    maxOf(estimado, sub.gastadoTotal)
                }
            val registrado = resumenesPorMes(ingresos, categorias, personas, zona).find { it.mes == mes }
            return redondear((registrado?.ingresos ?: 0.0) - (registrado?.prestado ?: 0.0) - gastoEstimado)
        }

        /**
         * Con cuánto cerraría el año de [hoy]: los meses cerrados, el mes en curso y, por cada mes
         * que falta, el promedio de los cerrados. Nulo si aún no hay ninguno con qué estimar.
         */
        fun calculateProyeccionAnio(
            ingresos: List<IngresoEntity>,
            categorias: List<CategoriaConSubcategorias>,
            personas: List<PersonaConMovimientos>,
            hoy: LocalDate,
            zona: ZoneId = ZoneId.systemDefault()
        ): Double? {
            val mes = YearMonth.from(hoy)
            val meses = resumenesPorMes(ingresos, categorias, personas, zona)
            val cerrados = meses.filter { it.mes.year == mes.year && it.mes < mes }
            val faltan = 12 - mes.monthValue
            if (cerrados.isEmpty() && faltan > 0) return null

            val balanceCerrados = cerrados.sumOf { it.balance }
            val balanceDelMes = calculateProyeccionMes(ingresos, categorias, personas, hoy, zona)
                ?: meses.find { it.mes == mes }?.balance
                ?: 0.0
            // Los meses anteriores a empezar a usar la app no cuentan para el promedio
            val primero = maxOf(mes.withMonth(1), meses.minOfOrNull { it.mes } ?: mes)
            val promedio = if (faltan > 0) balanceCerrados / (mes.monthValue - primero.monthValue) else 0.0
            return redondear(balanceCerrados + balanceDelMes + promedio * faltan)
        }

        private fun nombresDe(categorias: List<CategoriaConSubcategorias>): Map<Long, String> =
            categorias.flatMap { it.subcategoriasConGastos }
                .associate { it.subcategoria.id to it.subcategoria.nombre }

        private fun traspasosDe(sub: SubcategoriaConGastos, nombres: Map<Long, String>): List<TraspasoItem> {
            fun nombreDe(id: Long?) = id?.let { nombres[it] } ?: "Sin asignar"
            return sub.traspasosEntrantes.map {
                TraspasoItem(it, "Desde ${nombreDe(it.origenId)}", it.monto)
            } + sub.traspasosSalientes.map {
                TraspasoItem(it, "Hacia ${nombreDe(it.destinoId)}", -it.monto)
            }
        }

        private fun saldoTotalDe(sub: SubcategoriaConGastos, traspasos: List<TraspasoItem>): Double = redondear(
            sub.subcategoria.saldoInicial +
                sub.presupuestos.sumOf { it.monto } +
                traspasos.sumOf { it.monto } -
                sub.gastos.sumOf { it.monto }
        )

        /**
         * "Sin asignar": lo que queda de los ingresos y del ahorro inicial tras restar todo lo
         * gastado, lo prestado y lo apartado.
         */
        fun calculateDineroRealDisponible(
            totalIngresos: Double,
            categorias: List<CategoriaConSubcategorias>,
            mesReal: YearMonth,
            zona: ZoneId = ZoneId.systemDefault(),
            totalPrestado: Double = 0.0
        ): Double = redondear(
            totalIngresos + calculateAhorroInicial(categorias) - calculateGastadoHistorico(categorias) -
                totalPrestado - calculateApartado(categorias, mesReal, zona)
        )

        /** Redondea a centavos para que un saldo en cero sea exactamente cero. */
        private fun redondear(monto: Double): Double = Math.round(monto * 100) / 100.0

        /** Un fondo en cero ya cumplió su propósito: solo alerta si quedó en negativo. */
        private fun calcularEstado(restante: Double, porcentajeRestante: Float, esFondo: Boolean) = when {
            esFondo -> if (restante < 0) BudgetStatus.AGOTADO_O_EXCEDIDO else BudgetStatus.DISPONIBLE
            restante <= 0 -> BudgetStatus.AGOTADO_O_EXCEDIDO
            porcentajeRestante <= 0.25f -> BudgetStatus.AGOTANDOSE
            else -> BudgetStatus.DISPONIBLE
        }

        fun calculateSubcategoriaSummary(
            subWithGastos: SubcategoriaConGastos,
            currentMonthStart: Long,
            nextMonthStart: Long,
            mesActual: String,
            nombres: Map<Long, String>
        ): SubcategoriaSummary {
            val sub = subWithGastos.subcategoria
            val esFondo = sub.tipo == TipoSubcategoria.FONDO
            // Filtrar gastos por fecha (mes actual)
            val gastos = subWithGastos.gastos.filter { it.fecha in currentMonthStart until nextMonthStart }
            
            // Buscar el presupuesto para el mes actual. Si no existe, buscamos el más reciente de los meses anteriores.
            val presupuestoMensual = subWithGastos.presupuestos.find { it.mes == mesActual }?.monto 
                ?: subWithGastos.presupuestos.filter { it.mes < mesActual }.maxByOrNull { it.mes }?.monto 
                ?: 0.0

            // Como fondo solo cuenta lo guardado de forma explícita: nada se hereda
            val traspasos = traspasosDe(subWithGastos, nombres)
            val traspasosDelMes = traspasos.filter { it.traspaso.mes == mesActual }
            val asignadoMes = subWithGastos.presupuestos.find { it.mes == mesActual }?.monto ?: 0.0
            val saldoAnterior = redondear(
                sub.saldoInicial +
                    subWithGastos.presupuestos.filter { it.mes < mesActual }.sumOf { it.monto } +
                    traspasos.filter { it.traspaso.mes < mesActual }.sumOf { it.monto } -
                    subWithGastos.gastos.filter { it.fecha < currentMonthStart }.sumOf { it.monto }
            )
            val saldoTotal = saldoTotalDe(subWithGastos, traspasos)

            val presupuesto = if (esFondo) {
                saldoAnterior + asignadoMes + traspasosDelMes.sumOf { it.monto }
            } else {
                presupuestoMensual
            }

            val gastadoTotal = gastos.sumOf { it.monto }
            val restante = redondear(presupuesto - gastadoTotal)

            val porcentajeRestante = if (presupuesto > 0) {
                (restante / presupuesto).toFloat().coerceIn(0f, 1f)
            } else if (restante <= 0 && gastadoTotal > 0) {
                0f
            } else {
                1f
            }

            val status = calcularEstado(restante, porcentajeRestante, esFondo)

            return SubcategoriaSummary(
                subcategoria = sub,
                gastos = gastos,
                gastadoTotal = gastadoTotal,
                restante = restante,
                porcentajeRestante = porcentajeRestante,
                status = status,
                asignadoMes = asignadoMes,
                saldoAnterior = saldoAnterior,
                traspasos = traspasosDelMes,
                saldoTotal = saldoTotal
            )
        }

        fun calculateCategoriaSummary(
            rel: CategoriaConSubcategorias,
            currentMonthStart: Long,
            nextMonthStart: Long,
            mesActual: String,
            nombres: Map<Long, String>
        ): CategoriaSummary {
            val subSummaries = rel.subcategoriasConGastos.map { 
                calculateSubcategoriaSummary(it, currentMonthStart, nextMonthStart, mesActual, nombres) 
            }
            // En vez de sacar presupuesto de la entidad base, lo sumamos del summary de cada subcategoria
            val presupuestoTotal = subSummaries.sumOf { summary -> 
                summary.restante + summary.gastadoTotal
            }
            val gastadoTotal = subSummaries.sumOf { it.gastadoTotal }
            val restante = redondear(presupuestoTotal - gastadoTotal)

            val porcentajeRestante = if (presupuestoTotal > 0) {
                (restante / presupuestoTotal).toFloat().coerceIn(0f, 1f)
            } else if (restante <= 0 && gastadoTotal > 0) {
                0f
            } else {
                1f
            }

            val status = calcularEstado(
                restante,
                porcentajeRestante,
                esFondo = subSummaries.isNotEmpty() && subSummaries.all { it.esFondo }
            )

            return CategoriaSummary(
                categoria = rel.categoria,
                subcategorias = subSummaries,
                presupuestoTotal = presupuestoTotal,
                gastadoTotal = gastadoTotal,
                restante = restante,
                porcentajeRestante = porcentajeRestante,
                status = status
            )
        }
    }
}

class MainViewModelFactory(
    private val repository: PresupuestoRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(MainViewModel::class.java)) {
            return MainViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
