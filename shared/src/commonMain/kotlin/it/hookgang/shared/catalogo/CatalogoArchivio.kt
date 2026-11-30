package it.hookgang.shared.catalogo

/**
 * Dove il telefono tiene il catalogo. L'implementazione Android usa
 * la memoria interna dell'app per la cache e gli asset per la copia inclusa nell'APK.
 */
interface CatalogoArchivio {
    /** Ultimo specie.json scaricato, o null se non c'è. */
    suspend fun leggiCache(): String?

    suspend fun scriviCache(json: String)

    /** Copia di specie.json inclusa nell'app, usata al primo avvio senza rete. */
    suspend fun leggiIncluso(): String?
}
