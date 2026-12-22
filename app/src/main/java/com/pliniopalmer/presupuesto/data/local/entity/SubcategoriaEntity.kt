package com.pliniopalmer.presupuesto.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class TipoSubcategoria {
    /** El presupuesto se repite cada mes y lo que sobra vuelve a "Sin asignar". */
    MENSUAL,

    /** Lo guardado se acumula de un mes a otro hasta que se gasta; no se repite solo. */
    FONDO
}

@Entity(
    tableName = "subcategorias",
    foreignKeys = [
        ForeignKey(
            entity = CategoriaPrincipalEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoria_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("categoria_id")]
)
data class SubcategoriaEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "categoria_id")
    val categoriaId: Long,
    val nombre: String,
    @ColumnInfo(defaultValue = "MENSUAL")
    val tipo: TipoSubcategoria = TipoSubcategoria.MENSUAL
)
