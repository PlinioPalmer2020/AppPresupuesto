package com.pliniopalmer.presupuesto.data.local.model

import androidx.room.Embedded
import androidx.room.Relation
import com.pliniopalmer.presupuesto.data.local.entity.CategoriaPrincipalEntity
import com.pliniopalmer.presupuesto.data.local.entity.GastoEntity
import com.pliniopalmer.presupuesto.data.local.entity.MovimientoPrestamoEntity
import com.pliniopalmer.presupuesto.data.local.entity.PersonaEntity
import com.pliniopalmer.presupuesto.data.local.entity.SubcategoriaEntity
import com.pliniopalmer.presupuesto.data.local.entity.TraspasoEntity

data class SubcategoriaConGastos(
    @Embedded val subcategoria: SubcategoriaEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "subcategoria_id"
    )
    val gastos: List<GastoEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "subcategoria_id"
    )
    val presupuestos: List<com.pliniopalmer.presupuesto.data.local.entity.PresupuestoMensualEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "destino_id"
    )
    val traspasosEntrantes: List<TraspasoEntity> = emptyList(),
    @Relation(
        parentColumn = "id",
        entityColumn = "origen_id"
    )
    val traspasosSalientes: List<TraspasoEntity> = emptyList()
)

data class CategoriaConSubcategorias(
    @Embedded val categoria: CategoriaPrincipalEntity,
    @Relation(
        entity = SubcategoriaEntity::class,
        parentColumn = "id",
        entityColumn = "categoria_id"
    )
    val subcategoriasConGastos: List<SubcategoriaConGastos>
)

data class PersonaConMovimientos(
    @Embedded val persona: PersonaEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "persona_id"
    )
    val movimientos: List<MovimientoPrestamoEntity>
)
