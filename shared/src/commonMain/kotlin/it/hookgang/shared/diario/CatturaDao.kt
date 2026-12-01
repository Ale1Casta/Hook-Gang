package it.hookgang.shared.diario

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CatturaDao {
    @Query("SELECT * FROM catture ORDER BY dataOra DESC, id DESC")
    fun tutte(): Flow<List<Cattura>>

    @Query("SELECT * FROM catture")
    suspend fun elenco(): List<Cattura>

    @Query("SELECT * FROM catture WHERE id = :id")
    fun osserva(id: Long): Flow<Cattura?>

    @Query("SELECT * FROM catture WHERE id = :id")
    suspend fun leggi(id: Long): Cattura?

    @Query("SELECT * FROM catture WHERE specieId = :specieId ORDER BY dataOra DESC, id DESC")
    fun perSpecie(specieId: String): Flow<List<Cattura>>

    @Query(
        """
        SELECT specieId,
               CASE WHEN specieId IS NULL THEN specieLibera END AS specieLibera,
               COUNT(*) AS catture,
               SUM(numero) AS pesci,
               MAX(dataOra) AS ultima
        FROM catture
        WHERE numero > 0
        GROUP BY specieId, CASE WHEN specieId IS NULL THEN lower(trim(specieLibera)) END
        ORDER BY pesci DESC, ultima DESC
        """
    )
    fun riepilogoPerSpecie(): Flow<List<RiepilogoSpecie>>

    /** Nomi dei posti usati di recente, per proporli nel modulo. */
    @Query(
        """
        SELECT luogo FROM catture WHERE luogo IS NOT NULL
        GROUP BY luogo ORDER BY MAX(dataOra) DESC LIMIT :quanti
        """
    )
    fun luoghiRecenti(quanti: Int): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM catture")
    suspend fun conta(): Int

    /** Catture con una specie non ancora in catalogo (uscite senza catture escluse). */
    @Query("SELECT * FROM catture WHERE specieId IS NULL AND numero > 0")
    suspend fun daSchedare(): List<Cattura>

    /** Catture con posizione ma senza meteo allegato, dalla data indicata in poi. */
    @Query("SELECT * FROM catture WHERE meteoJson IS NULL AND lat IS NOT NULL AND lon IS NOT NULL AND dataOra >= :da")
    suspend fun senzaMeteo(da: Long): List<Cattura>

    // Il meteo nuovo va mandato anche al gruppo (se la posizione è condivisa).
    @Query("UPDATE catture SET meteoJson = :meteoJson, inviata = NULL WHERE id = :id")
    suspend fun allegaMeteo(id: Long, meteoJson: String?)

    /** Catture nuove o cambiate dall'ultimo invio al gruppo. */
    @Query("SELECT * FROM catture WHERE inviata IS NULL OR inviata != modificata")
    suspend fun daInviare(): List<Cattura>

    @Query("UPDATE catture SET inviata = :modificata WHERE id = :id AND modificata = :modificata")
    suspend fun segnaInviata(id: Long, modificata: Long)

    /** Tutte da rimandare, per esempio entrando in un gruppo nuovo. */
    @Query("UPDATE catture SET inviata = NULL")
    suspend fun reimpostaInvii()

    @Insert
    suspend fun inserisci(cattura: Cattura): Long

    @Insert
    suspend fun inserisciTutte(catture: List<Cattura>)

    @Update
    suspend fun aggiorna(cattura: Cattura)

    @Delete
    suspend fun elimina(cattura: Cattura)
}
