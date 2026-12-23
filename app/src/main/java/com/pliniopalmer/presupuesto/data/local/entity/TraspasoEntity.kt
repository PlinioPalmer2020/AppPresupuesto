package com.pliniopalmer.presupuesto.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Dinero que pasa de un fondo a otro. Un extremo nulo es "Sin asignar"; por eso, al borrar una
 * subcategoría su extremo queda en nulo y el otro fondo conserva su saldo.
 */
@Entity(
    tableName = "traspasos",
    foreignKeys = [
        ForeignKey(
            entity = SubcategoriaEntity::class,
            parentColumns = ["id"],
            childColumns = ["origen_id"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = SubcategoriaEntity::class,
            parentColumns = ["id"],
            childColumns = ["destino_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("origen_id"), Index("destino_id")]
)
data class TraspasoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "origen_id")
    val origenId: Long?,
    @ColumnInfo(name = "destino_id")
    val destinoId: Long?,
    val monto: Double,
    val mes: String, // Formato "YYYY-MM"
    val descripcion: String? = null,
    /** Día exacto, si se eligió; siempre dentro de [mes]. */
    val fecha: Long? = null
)
