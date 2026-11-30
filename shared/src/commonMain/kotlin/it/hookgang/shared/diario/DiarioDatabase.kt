package it.hookgang.shared.diario

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor

@Database(entities = [Cattura::class], version = 1, exportSchema = true)
@ConstructedBy(DiarioDatabaseConstructor::class)
abstract class DiarioDatabase : RoomDatabase() {
    abstract fun catture(): CatturaDao

    companion object {
        const val NOME_FILE = "diario.db"
    }
}

// Generato da Room per ogni piattaforma.
@Suppress("NO_ACTUAL_FOR_EXPECT", "KotlinNoActualForExpect")
expect object DiarioDatabaseConstructor : RoomDatabaseConstructor<DiarioDatabase> {
    override fun initialize(): DiarioDatabase
}
