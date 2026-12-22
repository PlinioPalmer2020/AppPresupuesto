package com.pliniopalmer.presupuesto.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.IngresoEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.entity.TipoSubcategoria
import com.pliniopalmer.presupuesto.data.local.entity.UsuarioEntity
import com.pliniopalmer.presupuesto.data.local.model.CategoriaConSubcategorias
import com.pliniopalmer.presupuesto.data.local.model.SubcategoriaConGastos
import com.pliniopalmer.presupuesto.data.repository.PresupuestoRepository
import com.pliniopalmer.presupuesto.ui.model.BudgetStatus
import com.pliniopalmer.presupuesto.ui.model.CategoriaSummary
import com.pliniopalmer.presupuesto.ui.model.FinancialOverview
import com.pliniopalmer.presupuesto.ui.model.MainUiState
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
        
    /** Mes del calendario. Se refresca al volver a la app por si cambió mientras estaba abierta. */
    private val mesReal = MutableStateFlow(YearMonth.now())

    private val _currentMes = MutableStateFlow(mesReal.value)

    /** Mes que se está viendo y editando. */
    val currentMes: StateFlow<YearMonth> = _currentMes.asStateFlow()

    val uiState: StateFlow<MainUiState> = combine(
        usuarios,
        activeUsuario,
        ingresos,
        rawCategorias,
        combine(currentMes, mesReal) { seleccionado, real -> seleccionado to real }
    ) { userList, currentUser, incomeList, categoryRelations, (mes, real) ->
        val categorySummaries = calculateCategoriaSummaries(categoryRelations, mes)

        val totalIngresosAllTime = incomeList.sumOf { it.monto }
        val totalPresupuestadoActual = categorySummaries.sumOf { it.presupuestoTotal }
        val totalGastadoActual = categorySummaries.sumOf { it.gastadoTotal }

        // El dinero real es el de hoy: no depende del mes que se esté viendo
        val dineroRealDisponible = calculateDineroRealDisponible(totalIngresosAllTime, categoryRelations, real)

        val overview = FinancialOverview(
            dineroRealDisponible = dineroRealDisponible,
            totalIngresos = totalIngresosAllTime,
            gastadoHistorico = calculateGastadoHistorico(categoryRelations),
            totalApartado = calculateApartado(categoryRelations, real),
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
    
    val annualReportState: StateFlow<com.pliniopalmer.presupuesto.ui.model.AnnualReportState> = combine(
        ingresos,
        rawCategorias
    ) { incomeList, categoryRelations ->
        val mesesConMovimientos = mutableSetOf<String>()
        val gastosPorMes = mutableMapOf<String, Double>()
        val ingresosPorMes = mutableMapOf<String, Double>()
        
        incomeList.forEach { ingreso ->
            val mes = java.time.Instant.ofEpochMilli(ingreso.fecha)
                .atZone(java.time.ZoneId.systemDefault())
                .let { java.time.YearMonth.from(it).toString() }
            mesesConMovimientos.add(mes)
            ingresosPorMes[mes] = (ingresosPorMes[mes] ?: 0.0) + ingreso.monto
        }
        
        categoryRelations.forEach { cat ->
            cat.subcategoriasConGastos.forEach { sub ->
                sub.gastos.forEach { gasto ->
                    val mes = java.time.Instant.ofEpochMilli(gasto.fecha)
                        .atZone(java.time.ZoneId.systemDefault())
                        .let { java.time.YearMonth.from(it).toString() }
                    mesesConMovimientos.add(mes)
                    gastosPorMes[mes] = (gastosPorMes[mes] ?: 0.0) + gasto.monto
                }
            }
        }
        
        val reportes = mesesConMovimientos.sortedDescending().map { mes ->
            val ingresos = ingresosPorMes[mes] ?: 0.0
            val gastos = gastosPorMes[mes] ?: 0.0
            com.pliniopalmer.presupuesto.ui.model.MonthlyReport(
                mes = mes,
                totalIngresos = ingresos,
                totalGastado = gastos,
                balance = ingresos - gastos
            )
        }
        
        val totalIngresos = reportes.sumOf { it.totalIngresos }
        val totalGastado = reportes.sumOf { it.totalGastado }
        
        com.pliniopalmer.presupuesto.ui.model.AnnualReportState(
            isLoading = false,
            reportesMensuales = reportes,
            totalIngresosAnual = totalIngresos,
            totalGastadoAnual = totalGastado,
            balanceAnual = totalIngresos - totalGastado
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.pliniopalmer.presupuesto.ui.model.AnnualReportState(isLoading = true))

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
        val anterior = mesReal.value
        val ahora = YearMonth.now()
        if (ahora == anterior) return
        mesReal.value = ahora
        _currentMes.compareAndSet(anterior, ahora)
    }

    /** Borra todos los perfiles y sus datos; la app vuelve a la pantalla de bienvenida. */
    fun borrarTodosLosDatos() {
        viewModelScope.launch {
            repository.borrarTodosLosDatos()
            irAlMesReal()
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

        fun calculateCategoriaSummaries(
            categorias: List<CategoriaConSubcategorias>,
            mes: YearMonth,
            zona: ZoneId = ZoneId.systemDefault()
        ): List<CategoriaSummary> {
            val inicio = mes.atDay(1).atStartOfDay(zona).toInstant().toEpochMilli()
            val fin = mes.plusMonths(1).atDay(1).atStartOfDay(zona).toInstant().toEpochMilli()
            val nombres = categorias.flatMap { it.subcategoriasConGastos }
                .associate { it.subcategoria.id to it.subcategoria.nombre }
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

        /** "Sin asignar": lo que queda de los ingresos tras restar todo lo gastado y lo apartado. */
        fun calculateDineroRealDisponible(
            totalIngresos: Double,
            categorias: List<CategoriaConSubcategorias>,
            mesReal: YearMonth,
            zona: ZoneId = ZoneId.systemDefault()
        ): Double = redondear(
            totalIngresos - calculateGastadoHistorico(categorias) - calculateApartado(categorias, mesReal, zona)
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
            fun nombreDe(id: Long?) = id?.let { nombres[it] } ?: "Sin asignar"
            val traspasos = subWithGastos.traspasosEntrantes.map {
                TraspasoItem(it, "Desde ${nombreDe(it.origenId)}", it.monto)
            } + subWithGastos.traspasosSalientes.map {
                TraspasoItem(it, "Hacia ${nombreDe(it.destinoId)}", -it.monto)
            }
            val traspasosDelMes = traspasos.filter { it.traspaso.mes == mesActual }
            val asignadoMes = subWithGastos.presupuestos.find { it.mes == mesActual }?.monto ?: 0.0
            val saldoAnterior = redondear(
                subWithGastos.presupuestos.filter { it.mes < mesActual }.sumOf { it.monto } +
                    traspasos.filter { it.traspaso.mes < mesActual }.sumOf { it.monto } -
                    subWithGastos.gastos.filter { it.fecha < currentMonthStart }.sumOf { it.monto }
            )
            val saldoTotal = redondear(
                subWithGastos.presupuestos.sumOf { it.monto } +
                    traspasos.sumOf { it.monto } -
                    subWithGastos.gastos.sumOf { it.monto }
            )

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
