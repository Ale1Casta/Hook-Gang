package it.hookgang.shared.diario

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

/**
 * Database locale. Ogni cambio di struttura aumenta [version] e aggiunge una migrazione,
 * così le catture già salvate sui telefoni non si perdono.
 *
 * - v1: catture
 * - v2: spot
 */
@Database(
    entities = [Cattura::class, Spot::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ConstructedBy(DiarioDatabaseConstructor::class)
abstract class DiarioDatabase : RoomDatabase() {
    abstract fun catture(): CatturaDao
    abstract fun spot(): SpotDao

    companion object {
        const val NOME_FILE = "diario.db"
    }
}

// Generato da Room per ogni piattaforma.
@Suppress("NO_ACTUAL_FOR_EXPECT", "KotlinNoActualForExpect")
expect object DiarioDatabaseConstructor : RoomDatabaseConstructor<DiarioDatabase> {
    override fun initialize(): DiarioDatabase
}
