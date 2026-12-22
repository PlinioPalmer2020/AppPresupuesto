package com.pliniopalmer.presupuesto.data.repository

import androidx.room.withTransaction
import com.pliniopalmer.presupuesto.data.local.AppDatabase
import com.pliniopalmer.presupuesto.data.local.UserPreferences
import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.IngresoEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.entity.TipoSubcategoria
import com.pliniopalmer.presupuesto.data.local.entity.TraspasoEntity
import com.pliniopalmer.presupuesto.data.local.entity.UsuarioEntity
import com.pliniopalmer.presupuesto.data.local.model.CategoriaConSubcategorias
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
    suspend fun addTraspaso(origenId: Long?, destinoId: Long?, monto: Double, mes: String): Long {
        return traspasoDao.insertTraspaso(
            TraspasoEntity(origenId = origenId, destinoId = destinoId, monto = monto, mes = mes)
        )
    }

    suspend fun deleteTraspaso(traspasoId: Long) {
        traspasoDao.deleteTraspasoById(traspasoId)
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
