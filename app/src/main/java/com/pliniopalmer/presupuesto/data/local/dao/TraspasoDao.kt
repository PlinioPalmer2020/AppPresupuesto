package com.pliniopalmer.presupuesto.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.pliniopalmer.presupuesto.data.local.entity.TraspasoEntity

@Dao
interface TraspasoDao {
    @Insert
    suspend fun insertTraspaso(traspaso: TraspasoEntity): Long

    @Query("DELETE FROM traspasos WHERE id = :id")
    suspend fun deleteTraspasoById(id: Long)

    /** Traspasos cuyos dos extremos se borraron: ya no afectan a ningún fondo. */
    @Query("DELETE FROM traspasos WHERE origen_id IS NULL AND destino_id IS NULL")
    suspend fun deleteTraspasosHuerfanos()
}
