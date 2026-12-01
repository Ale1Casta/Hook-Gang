package it.hookgang.shared.diario

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
private fun nuovoUuid() = Uuid.random().toString()

/**
 * Un posto di pesca con un nome, per esempio "Diga Barcola".
 * Ha una copia di sicurezza sul server, visibile solo a chi l'ha salvato.
 */
@Entity(tableName = "spot")
data class Spot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val lat: Double,
    val lon: Double,
    val creato: Long,
    /** Identificativo sul server (lo stesso su tutti i dispositivi). */
    @ColumnInfo(defaultValue = "") val uuid: String = nuovoUuid(),
    @ColumnInfo(defaultValue = "0") val modificato: Long = creato,
    /** Valore di [modificato] dell'ultima versione mandata al server; null se è ancora da mandare. */
    val inviato: Long? = null,
)

@Dao
interface SpotDao {
    @Query("SELECT * FROM spot ORDER BY nome COLLATE NOCASE")
    fun tutti(): Flow<List<Spot>>

    @Query("SELECT * FROM spot")
    suspend fun elenco(): List<Spot>

    @Query("SELECT * FROM spot WHERE id = :id")
    suspend fun leggi(id: Long): Spot?

    @Insert
    suspend fun inserisci(spot: Spot): Long

    @Update
    suspend fun aggiorna(spot: Spot)

    @Delete
    suspend fun elimina(spot: Spot)

    /** Spot nuovi o cambiati dall'ultimo invio. */
    @Query("SELECT * FROM spot WHERE inviato IS NULL OR inviato != modificato")
    suspend fun daInviare(): List<Spot>

    @Query("UPDATE spot SET inviato = :modificato WHERE id = :id AND modificato = :modificato")
    suspend fun segnaInviato(id: Long, modificato: Long)

    /** Ricorda di cancellare lo spot anche dal server al prossimo invio. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun ricordaEliminazione(e: Eliminazione)
}

/** Cancella lo spot e, se era già sul server, lo segna da cancellare anche lì. */
suspend fun SpotDao.eliminaOvunque(spot: Spot) {
    elimina(spot)
    if (spot.inviato != null) ricordaEliminazione(Eliminazione(spot.uuid))
}
