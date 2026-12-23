package com.pliniopalmer.presupuesto.data.repository

import androidx.room.withTransaction
import com.pliniopalmer.presupuesto.data.local.AppDatabase
import com.pliniopalmer.presupuesto.data.local.UserPreferences
import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.IngresoEntity
import com.pliniopalmer.presupuesto.data.local.entity.MovimientoPrestamoEntity
import com.pliniopalmer.presupuesto.data.local.entity.PersonaEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.entity.TipoMovimientoPrestamo
import com.pliniopalmer.presupuesto.data.local.entity.TipoSubcategoria
import com.pliniopalmer.presupuesto.data.local.entity.TraspasoEntity
import com.pliniopalmer.presupuesto.data.local.entity.UsuarioEntity
import com.pliniopalmer.presupuesto.data.local.model.CategoriaConSubcategorias
import com.pliniopalmer.presupuesto.data.local.model.PersonaConMovimientos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class PresupuestoRepository(
    private val database: AppDatabase,
    private val userPreferences: UserPreferences
) {
    private val usuarioDao = database.usuarioDao()
    private val ingresoDao = database.ingresoDao()
    private val categoriaDao = database.categoriaDao()
    private val gastoDao = database.gastoDao()
    private val traspasoDao = database.traspasoDao()
    private val prestamoDao = database.prestamoDao()

    // Preferences & Users
    val activeUserIdFlow: Flow<Long?> = userPreferences.activeUserIdFlow
    val usuariosFlow: Flow<List<UsuarioEntity>> = usuarioDao.getUsuariosFlow()

    suspend fun setActiveUserId(userId: Long) {
        userPreferences.setActiveUserId(userId)
    }

    suspend fun createUsuario(nombre: String): Long {
        val usuario = UsuarioEntity(nombre = nombre)
        val id = usuarioDao.insertUsuario(usuario)
        userPreferences.setActiveUserId(id)
        return id
    }

    suspend fun updateUsuario(usuario: UsuarioEntity) {
        usuarioDao.updateUsuario(usuario)
    }

    suspend fun deleteUsuario(usuario: UsuarioEntity) {
        usuarioDao.deleteUsuario(usuario)
    }

    /** Borra todos los datos de todos los perfiles y deja la app como recién instalada. */
    suspend fun borrarTodosLosDatos() {
        withContext(Dispatchers.IO) {
            database.clearAllTables()
        }
        userPreferences.clearActiveUserId()
    }

    // Ingresos
    fun getIngresosFlow(usuarioId: Long): Flow<List<IngresoEntity>> {
        return ingresoDao.getIngresosByUsuarioFlow(usuarioId)
    }

    suspend fun addIngreso(usuarioId: Long, monto: Double, descripcion: String, fecha: Long = System.currentTimeMillis()): Long {
        val ingreso = IngresoEntity(
            usuarioId = usuarioId,
            monto = monto,
            descripcion = descripcion,
            fecha = fecha
        )
        return ingresoDao.insertIngreso(ingreso)
    }

    suspend fun updateIngreso(ingreso: IngresoEntity) {
        ingresoDao.updateIngreso(ingreso)
    }

    suspend fun deleteIngreso(ingreso: IngresoEntity) {
        ingresoDao.deleteIngreso(ingreso)
    }

    // Categorias & Subcategorias
    fun getCategoriasConSubcategoriasFlow(usuarioId: Long): Flow<List<CategoriaConSubcategorias>> {
        return categoriaDao.getCategoriasConSubcategoriasFlow(usuarioId)
    }

    fun getCategoriaConSubcategoriasFlow(categoriaId: Long): Flow<CategoriaConSubcategorias?> {
        return categoriaDao.getCategoriaConSubcategoriasFlow(categoriaId)
    }

    suspend fun addCategoria(usuarioId: Long, nombre: String, icono: String? = null): Long {
        val categoria = CategoriaPrincipalEntity(
            usuarioId = usuarioId,
            nombre = nombre,
            icono = icono
        )
        return categoriaDao.insertCategoria(categoria)
    }

    suspend fun updateCategoria(categoria: CategoriaPrincipalEntity) {
        categoriaDao.updateCategoria(categoria)
    }

    suspend fun deleteCategoria(categoriaId: Long) {
        categoriaDao.deleteCategoriaById(categoriaId)
        traspasoDao.deleteTraspasosHuerfanos()
    }

    suspend fun addSubcategoria(categoriaId: Long, nombre: String, presupuesto: Double, mes: String, tipo: TipoSubcategoria): Long {
        val subcategoria = SubcategoriaEntity(
            categoriaId = categoriaId,
            nombre = nombre,
            tipo = tipo
        )
        val subId = categoriaDao.insertSubcategoria(subcategoria)
        
        // Asignar de inmediato el presupuesto al mes indicado
        val presupuestoEntity = com.pliniopalmer.presupuesto.data.local.entity.PresupuestoMensualEntity(
            subcategoriaId = subId,
            mes = mes,
            monto = presupuesto
        )
        categoriaDao.insertPresupuestoMensual(presupuestoEntity)
        
        return subId
    }

    /** Guarda los datos de la subcategoría y su presupuesto del mes en un solo paso. */
    suspend fun updateSubcategoria(subcategoria: SubcategoriaEntity, mes: String, presupuesto: Double) {
        database.withTransaction {
            categoriaDao.updateSubcategoria(subcategoria)
            updateSubcategoriaPresupuesto(subcategoria.id, mes, presupuesto)
            convertirGuardadoDeAhorros()
        }
    }
    
    private suspend fun updateSubcategoriaPresupuesto(subcategoriaId: Long, mes: String, monto: Double) {
        val existente = categoriaDao.getPresupuestoMensual(subcategoriaId, mes)
        if (existente != null) {
            categoriaDao.updatePresupuestoMensual(existente.copy(monto = monto))
        } else {
            val nuevo = com.pliniopalmer.presupuesto.data.local.entity.PresupuestoMensualEntity(
                subcategoriaId = subcategoriaId,
                mes = mes,
                monto = monto
            )
            categoriaDao.insertPresupuestoMensual(nuevo)
        }
    }

    suspend fun deleteSubcategoria(subcategoriaId: Long) {
        categoriaDao.deleteSubcategoriaById(subcategoriaId)
        traspasoDao.deleteTraspasosHuerfanos()
    }

    // Traspasos (un extremo nulo es "Sin asignar")
    suspend fun addTraspaso(
        origenId: Long?,
        destinoId: Long?,
        monto: Double,
        mes: String,
        descripcion: String? = null,
        fecha: Long? = null
    ): Long {
        return traspasoDao.insertTraspaso(
            TraspasoEntity(
                origenId = origenId,
                destinoId = destinoId,
                monto = monto,
                mes = mes,
                descripcion = descripcion,
                fecha = fecha
            )
        )
    }

    suspend fun deleteTraspaso(traspasoId: Long) {
        traspasoDao.deleteTraspasoById(traspasoId)
    }

    // Ahorros: fondos de la categoría de ahorros
    suspend fun addAhorro(usuarioId: Long, nombre: String, saldoInicial: Double) {
        database.withTransaction {
            val existente = categoriaDao.getCategoriaAhorros(usuarioId)
            val categoriaId = existente?.id ?: categoriaDao.insertCategoria(
                CategoriaPrincipalEntity(usuarioId = usuarioId, nombre = "Ahorros", esAhorros = true)
            )
            if (existente != null && !existente.esAhorros) {
                categoriaDao.updateCategoria(existente.copy(esAhorros = true))
                convertirGuardadoDeAhorros()
            }
            categoriaDao.insertSubcategoria(
                SubcategoriaEntity(
                    categoriaId = categoriaId,
                    nombre = nombre,
                    tipo = TipoSubcategoria.FONDO,
                    saldoInicial = saldoInicial
                )
            )
        }
    }

    suspend fun updateAhorro(ahorro: SubcategoriaEntity) {
        categoriaDao.updateSubcategoria(ahorro)
    }

    private suspend fun convertirGuardadoDeAhorros() {
        traspasoDao.copiarGuardadoDeAhorros()
        traspasoDao.deleteGuardadoDeAhorros()
    }

    // Préstamos
    fun getPersonasConMovimientosFlow(usuarioId: Long): Flow<List<PersonaConMovimientos>> {
        return prestamoDao.getPersonasConMovimientosFlow(usuarioId)
    }

    /** Registra a una persona junto con su primer préstamo. */
    suspend fun addPersona(usuarioId: Long, nombre: String, monto: Double, descripcion: String, fecha: Long, esAntiguo: Boolean) {
        database.withTransaction {
            val personaId = prestamoDao.insertPersona(PersonaEntity(usuarioId = usuarioId, nombre = nombre))
            addPrestamo(personaId, monto, descripcion, fecha, esAntiguo)
        }
    }

    suspend fun updatePersona(persona: PersonaEntity) {
        prestamoDao.updatePersona(persona)
    }

    suspend fun addPrestamo(personaId: Long, monto: Double, descripcion: String, fecha: Long, esAntiguo: Boolean) {
        prestamoDao.insertMovimiento(
            MovimientoPrestamoEntity(
                personaId = personaId,
                tipo = TipoMovimientoPrestamo.PRESTAMO,
                monto = monto,
                descripcion = descripcion,
                fecha = fecha,
                esAntiguo = esAntiguo
            )
        )
    }

    /** Un pago nuevo entra también como ingreso; uno antiguo solo baja la deuda. */
    suspend fun addPago(persona: PersonaEntity, monto: Double, descripcion: String, fecha: Long, esAntiguo: Boolean) {
        database.withTransaction {
            val ingresoId = if (esAntiguo) null else addIngreso(
                usuarioId = persona.usuarioId,
                monto = monto,
                descripcion = "Pago de ${persona.nombre}" + if (descripcion.isBlank()) "" else ": $descripcion",
                fecha = fecha
            )
            prestamoDao.insertMovimiento(
                MovimientoPrestamoEntity(
                    personaId = persona.id,
                    tipo = TipoMovimientoPrestamo.PAGO,
                    monto = monto,
                    descripcion = descripcion,
                    fecha = fecha,
                    esAntiguo = esAntiguo,
                    ingresoId = ingresoId
                )
            )
        }
    }

    suspend fun deleteMovimientoPrestamo(movimiento: MovimientoPrestamoEntity) {
        database.withTransaction {
            movimiento.ingresoId?.let { ingresoDao.deleteIngresoById(it) }
            prestamoDao.deleteMovimientoById(movimiento.id)
        }
    }

    /** Borra a la persona con sus movimientos y los ingresos que crearon sus pagos. */
    suspend fun deletePersona(personaId: Long) {
        database.withTransaction {
            prestamoDao.deleteIngresosDePagos(personaId)
            prestamoDao.deletePersonaById(personaId)
        }
    }

    // Gastos
    fun getGastosBySubcategoriaFlow(subcategoriaId: Long): Flow<List<GastoEntity>> {
        return gastoDao.getGastosBySubcategoriaFlow(subcategoriaId)
    }

    suspend fun addGasto(subcategoriaId: Long, monto: Double, descripcion: String, fecha: Long = System.currentTimeMillis()): Long {
        val gasto = GastoEntity(
            subcategoriaId = subcategoriaId,
            monto = monto,
            descripcion = descripcion,
            fecha = fecha
        )
        return gastoDao.insertGasto(gasto)
    }

    suspend fun updateGasto(gasto: GastoEntity) {
        gastoDao.updateGasto(gasto)
    }

    suspend fun deleteGasto(gastoId: Long) {
        gastoDao.deleteGastoById(gastoId)
    }
}
