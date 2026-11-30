package it.hookgang.shared.diario

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Una cattura del diario. Tutto resta sul telefono; nella fase 6 al server arriveranno
 * solo specie, numero, data e, se scelto, foto e posizione.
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
    val rilasciati: Boolean = false,
    /** Percorso del file JPEG compresso nella memoria interna dell'app. */
    val fotoPath: String? = null,
    val fotoCondivisa: Boolean = false,
    val posizioneCondivisa: Boolean = false,
    /** Condizioni meteo-marine al momento della cattura (fase 4). */
    val meteoJson: String? = null,
    val creata: Long,
    val modificata: Long,
) {
    val haPosizione: Boolean get() = lat != null && lon != null
}

/** Totali per specie, per la vista "Per specie" del diario. */
data class RiepilogoSpecie(
    val specieId: String?,
    val specieLibera: String?,
    val catture: Int,
    val pesci: Int,
    val ultima: Long,
)
