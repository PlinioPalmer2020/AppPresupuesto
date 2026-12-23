package com.pliniopalmer.presupuesto.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.pliniopalmer.presupuesto.data.local.entity.MovimientoPrestamoEntity
import com.pliniopalmer.presupuesto.data.local.entity.PersonaEntity
import com.pliniopalmer.presupuesto.data.local.model.PersonaConMovimientos
import kotlinx.coroutines.flow.Flow

@Dao
interface PrestamoDao {
    @Insert
    suspend fun insertPersona(persona: PersonaEntity): Long

    @Update
    suspend fun updatePersona(persona: PersonaEntity)

    @Query("DELETE FROM personas WHERE id = :id")
    suspend fun deletePersonaById(id: Long)

    @Insert
    suspend fun insertMovimiento(movimiento: MovimientoPrestamoEntity): Long

    @Query("DELETE FROM movimientos_prestamo WHERE id = :id")
    suspend fun deleteMovimientoById(id: Long)

    /** Ingresos creados por los pagos de una persona; sus pagos se borran en cascada. */
    @Query(
        "DELETE FROM ingresos WHERE id IN " +
            "(SELECT ingreso_id FROM movimientos_prestamo WHERE persona_id = :personaId AND ingreso_id IS NOT NULL)"
    )
    suspend fun deleteIngresosDePagos(personaId: Long)

    @Transaction
    @Query("SELECT * FROM personas WHERE usuario_id = :usuarioId ORDER BY nombre COLLATE NOCASE")
    fun getPersonasConMovimientosFlow(usuarioId: Long): Flow<List<PersonaConMovimientos>>
}
