package com.pliniopalmer.presupuesto.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Versión 2: el presupuesto deja de ser una columna de `subcategorias` y pasa a la tabla
 * `presupuestos_mensuales`. El presupuesto existente se asigna al mes en que se migra.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `presupuestos_mensuales` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`subcategoria_id` INTEGER NOT NULL, " +
                "`mes` TEXT NOT NULL, " +
                "`monto` REAL NOT NULL, " +
                "FOREIGN KEY(`subcategoria_id`) REFERENCES `subcategorias`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "INSERT INTO `presupuestos_mensuales` (`subcategoria_id`, `mes`, `monto`) " +
                "SELECT `id`, strftime('%Y-%m', 'now', 'localtime'), `presupuesto` FROM `subcategorias`"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_presupuestos_mensuales_subcategoria_id` ON `presupuestos_mensuales` (`subcategoria_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_presupuestos_mensuales_mes` ON `presupuestos_mensuales` (`mes`)")

        // SQLite antiguo no soporta DROP COLUMN: se recrea la tabla sin `presupuesto`.
        // Room activa las claves foráneas después de migrar, así que el DROP no borra los gastos.
        db.execSQL(
            "CREATE TABLE `subcategorias_nueva` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`categoria_id` INTEGER NOT NULL, " +
                "`nombre` TEXT NOT NULL, " +
                "FOREIGN KEY(`categoria_id`) REFERENCES `categorias_principales`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("INSERT INTO `subcategorias_nueva` (`id`, `categoria_id`, `nombre`) SELECT `id`, `categoria_id`, `nombre` FROM `subcategorias`")
        db.execSQL("DROP TABLE `subcategorias`")
        db.execSQL("ALTER TABLE `subcategorias_nueva` RENAME TO `subcategorias`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_subcategorias_categoria_id` ON `subcategorias` (`categoria_id`)")
    }
}
