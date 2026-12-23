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

    /**
     * En los ahorros todo lo guardado son movimientos: convierte en traspasos lo que sus fondos
     * tengan como "guardado del mes". El saldo no cambia. Va seguido de [deleteGuardadoDeAhorros].
     */
    @Query(
        "INSERT INTO traspasos (origen_id, destino_id, monto, mes) " +
            "SELECT NULL, p.subcategoria_id, p.monto, p.mes FROM presupuestos_mensuales p " +
            "JOIN subcategorias s ON s.id = p.subcategoria_id " +
            "JOIN categorias_principales c ON c.id = s.categoria_id " +
            "WHERE c.es_ahorros = 1 AND s.tipo = 'FONDO' AND p.monto <> 0"
    )
    suspend fun copiarGuardadoDeAhorros()

    @Query(
        "DELETE FROM presupuestos_mensuales WHERE subcategoria_id IN " +
            "(SELECT s.id FROM subcategorias s JOIN categorias_principales c ON c.id = s.categoria_id " +
            "WHERE c.es_ahorros = 1 AND s.tipo = 'FONDO')"
    )
    suspend fun deleteGuardadoDeAhorros()

    /** Traspasos cuyos dos extremos se borraron: ya no afectan a ningún fondo. */
    @Query("DELETE FROM traspasos WHERE origen_id IS NULL AND destino_id IS NULL")
    suspend fun deleteTraspasosHuerfanos()
}
