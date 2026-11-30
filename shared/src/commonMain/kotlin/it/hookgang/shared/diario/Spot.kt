package it.hookgang.shared.diario

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Un posto di pesca con un nome, per esempio "Diga Barcola". Resta sul telefono. */
@Entity(tableName = "spot")
data class Spot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val lat: Double,
    val lon: Double,
    val creato: Long,
)

@Dao
interface SpotDao {
    @Query("SELECT * FROM spot ORDER BY nome COLLATE NOCASE")
    fun tutti(): Flow<List<Spot>>

    @Query("SELECT * FROM spot WHERE id = :id")
    suspend fun leggi(id: Long): Spot?

    @Insert
    suspend fun inserisci(spot: Spot): Long

    @Delete
    suspend fun elimina(spot: Spot)
}
