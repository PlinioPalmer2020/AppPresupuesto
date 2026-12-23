package com.pliniopalmer.presupuesto.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TipoMovimientoPrestamo {
    /** Aumenta la deuda de la persona. */
    PRESTAMO,

    /** Reduce la deuda de la persona. */
    PAGO
}

/**
 * Dinero prestado a una persona o devuelto por ella. Si [esAntiguo], solo cambia la deuda. Si no,
 * un préstamo sale de "Sin asignar" y un pago crea el ingreso [ingresoId]; al borrar ese ingreso
 * se borra también el pago, y la deuda vuelve a subir.
 */
@Entity(
    tableName = "movimientos_prestamo",
    foreignKeys = [
        ForeignKey(
            entity = PersonaEntity::class,
            parentColumns = ["id"],
            childColumns = ["persona_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = IngresoEntity::class,
            parentColumns = ["id"],
            childColumns = ["ingreso_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("persona_id"), Index("ingreso_id")]
)
data class MovimientoPrestamoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "persona_id")
    val personaId: Long,
    val tipo: TipoMovimientoPrestamo,
    val monto: Double,
    val descripcion: String,
    val fecha: Long,
    @ColumnInfo(name = "es_antiguo")
    val esAntiguo: Boolean,
    @ColumnInfo(name = "ingreso_id")
    val ingresoId: Long? = null
)
