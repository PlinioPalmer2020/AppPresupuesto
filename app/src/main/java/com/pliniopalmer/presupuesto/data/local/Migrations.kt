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

/**
 * Versión 3: las subcategorías tienen tipo (las existentes quedan como MENSUAL), solo puede haber
 * un presupuesto por subcategoría y mes, y se agrega la tabla `traspasos`.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `subcategorias` ADD COLUMN `tipo` TEXT NOT NULL DEFAULT 'MENSUAL'")

        // De haber duplicados se conserva el más antiguo, que es el que la app mostraba
        db.execSQL(
            "DELETE FROM `presupuestos_mensuales` WHERE `id` NOT IN " +
                "(SELECT MIN(`id`) FROM `presupuestos_mensuales` GROUP BY `subcategoria_id`, `mes`)"
        )
        db.execSQL("DROP INDEX IF EXISTS `index_presupuestos_mensuales_subcategoria_id`")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_presupuestos_mensuales_subcategoria_id_mes` ON `presupuestos_mensuales` (`subcategoria_id`, `mes`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `traspasos` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`origen_id` INTEGER, " +
                "`destino_id` INTEGER, " +
                "`monto` REAL NOT NULL, " +
                "`mes` TEXT NOT NULL, " +
                "FOREIGN KEY(`origen_id`) REFERENCES `subcategorias`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , " +
                "FOREIGN KEY(`destino_id`) REFERENCES `subcategorias`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_traspasos_origen_id` ON `traspasos` (`origen_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_traspasos_destino_id` ON `traspasos` (`destino_id`)")
    }
}

/**
 * Versión 4: ahorros (categoría marcada, saldo inicial, y motivo y fecha en los traspasos) y
 * préstamos a personas.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `categorias_principales` ADD COLUMN `es_ahorros` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `subcategorias` ADD COLUMN `saldo_inicial` REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `traspasos` ADD COLUMN `descripcion` TEXT")
        db.execSQL("ALTER TABLE `traspasos` ADD COLUMN `fecha` INTEGER")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `personas` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`usuario_id` INTEGER NOT NULL, " +
                "`nombre` TEXT NOT NULL, " +
                "FOREIGN KEY(`usuario_id`) REFERENCES `usuarios`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_personas_usuario_id` ON `personas` (`usuario_id`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `movimientos_prestamo` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`persona_id` INTEGER NOT NULL, " +
                "`tipo` TEXT NOT NULL, " +
                "`monto` REAL NOT NULL, " +
                "`descripcion` TEXT NOT NULL, " +
                "`fecha` INTEGER NOT NULL, " +
                "`es_antiguo` INTEGER NOT NULL, " +
                "`ingreso_id` INTEGER, " +
                "FOREIGN KEY(`persona_id`) REFERENCES `personas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`ingreso_id`) REFERENCES `ingresos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_movimientos_prestamo_persona_id` ON `movimientos_prestamo` (`persona_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_movimientos_prestamo_ingreso_id` ON `movimientos_prestamo` (`ingreso_id`)")
    }
}
