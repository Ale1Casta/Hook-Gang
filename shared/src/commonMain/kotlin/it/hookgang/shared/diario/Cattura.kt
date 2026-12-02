package it.hookgang.shared.diario

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Una cattura del diario. Al gruppo arrivano solo specie, numero, misura e data;
 * foto e posizione solo se scelto. Luogo e note restano sempre sul telefono.
 */
@Entity(
    tableName = "catture",
    indices = [Index("specieId"), Index("dataOra"), Index(value = ["uuid"], unique = true)],
)
data class Cattura(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Identificativo stabile per la futura sincronizzazione con Supabase. */
    val uuid: String,
    /** id della specie in catalogo/specie.json; null se è una "specie da schedare". */
    val specieId: String?,
    /** Nome scritto a mano quando la specie non è ancora nel catalogo. */
    val specieLibera: String?,
    /** Pesci presi; 0 per un'uscita senza catture (senza specie). */
    val numero: Int,
    /** Millisecondi dal 1/1/1970 (UTC). */
    val dataOra: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    @ColumnInfo(name = "precisione_m") val precisioneM: Float? = null,
    /** Nome del posto, per esempio "Diga Barcola". */
    val luogo: String? = null,
    val tecnica: String? = null,
    val esca: String? = null,
    val note: String? = null,
    val lunghezzaCm: Double? = null,
    /** Peso in kg: del pesce, o di tutti i pesci della cattura se più di uno. */
    val pesoKg: Double? = null,
    val rilasciati: Boolean = false,
    /** Percorso del file JPEG compresso nella memoria interna dell'app. */
    val fotoPath: String? = null,
    val fotoCondivisa: Boolean = false,
    val posizioneCondivisa: Boolean = false,
    /** Condizioni meteo-marine al momento della cattura (fase 4). */
    val meteoJson: String? = null,
    val creata: Long,
    val modificata: Long,
    /** Valore di [modificata] dell'ultima versione mandata al gruppo; null se è ancora da mandare. */
    val inviata: Long? = null,
) {
    val haPosizione: Boolean get() = lat != null && lon != null

    /** Uscita registrata senza aver preso niente: serve all'indice per sapere anche quando non abboccano. */
    val senzaCatture: Boolean get() = numero == 0
}

/** Totali per specie, per la vista "Per specie" del diario. */
data class RiepilogoSpecie(
    val specieId: String?,
    val specieLibera: String?,
    val catture: Int,
    val pesci: Int,
    val ultima: Long,
)

/** Cattura cancellata sul telefono che va cancellata anche sul server del gruppo. */
@Entity(tableName = "eliminazioni")
data class Eliminazione(
    @PrimaryKey val uuid: String,
)

@Dao
interface EliminazioneDao {
    @Query("SELECT * FROM eliminazioni")
    suspend fun tutte(): List<Eliminazione>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun aggiungi(e: Eliminazione)

    @Query("DELETE FROM eliminazioni WHERE uuid IN (:uuid)")
    suspend fun togli(uuid: List<String>)
}
