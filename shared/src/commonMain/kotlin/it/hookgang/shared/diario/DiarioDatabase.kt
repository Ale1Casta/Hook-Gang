package it.hookgang.shared.diario

import androidx.room.AutoMigration
import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Database locale. Ogni cambio di struttura aumenta [version] e aggiunge una migrazione,
 * così le catture già salvate sui telefoni non si perdono.
 *
 * - v1: catture
 * - v2: spot
 * - v3: invio al gruppo (catture.inviata, eliminazioni)
 * - v4: copia di sicurezza sul server (spot.uuid, spot.modificato, spot.inviato)
 * - v5: peso delle catture (catture.pesoKg)
 */
@Database(
    entities = [Cattura::class, Spot::class, Eliminazione::class],
    version = 5,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4, spec = Migrazione3a4::class),
        AutoMigration(from = 4, to = 5),
    ],
)
@ConstructedBy(DiarioDatabaseConstructor::class)
abstract class DiarioDatabase : RoomDatabase() {
    abstract fun catture(): CatturaDao
    abstract fun spot(): SpotDao
    abstract fun eliminazioni(): EliminazioneDao

    companion object {
        const val NOME_FILE = "diario.db"
    }
}

/**
 * Passaggio alla copia di sicurezza completa: gli spot già salvati ricevono un identificativo
 * e tutte le catture vanno rimandate, perché ora sul server finiscono anche luogo, note,
 * coordinate e foto non condivise.
 */
class Migrazione3a4 : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        connection.execSQL(
            "UPDATE spot SET modificato = creato, uuid = " +
                "lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' || " +
                "substr(lower(hex(randomblob(2))), 2) || '-a' || substr(lower(hex(randomblob(2))), 2) || '-' || " +
                "lower(hex(randomblob(6))) WHERE uuid = ''"
        )
        connection.execSQL("UPDATE catture SET inviata = NULL")
    }
}

// Generato da Room per ogni piattaforma.
@Suppress("NO_ACTUAL_FOR_EXPECT", "KotlinNoActualForExpect")
expect object DiarioDatabaseConstructor : RoomDatabaseConstructor<DiarioDatabase> {
    override fun initialize(): DiarioDatabase
}
