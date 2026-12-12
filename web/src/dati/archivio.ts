// Il database del browser (IndexedDB) della web app:
// - "coda": le catture salvate senza rete, con la foto (non stanno nel localStorage);
// - "copie": le copie delle catture del gruppo e di reazioni e commenti, per scaricare solo le novità.

let aperto: Promise<IDBDatabase> | null = null

export function apriArchivio(): Promise<IDBDatabase> {
  aperto ??= new Promise<IDBDatabase>((ok, ko) => {
    const r = indexedDB.open('hookgang', 2)
    r.onupgradeneeded = () => {
      const d = r.result
      if (!d.objectStoreNames.contains('coda')) d.createObjectStore('coda', { keyPath: 'bozza.id' })
      if (!d.objectStoreNames.contains('copie')) d.createObjectStore('copie')
    }
    r.onsuccess = () => {
      // Una scheda con una versione nuova della web app chiede di aggiornare il database: si lascia fare.
      r.result.onversionchange = () => { r.result.close(); aperto = null }
      ok(r.result)
    }
    r.onerror = () => { aperto = null; ko(r.error) }
  })
  return aperto
}

/** Una copia salvata, o undefined se non c'è (o il browser non ha IndexedDB). */
export async function leggiCopia<T>(chiave: string): Promise<T | undefined> {
  try {
    const d = await apriArchivio()
    return await new Promise<T | undefined>((ok, ko) => {
      const r = d.transaction('copie').objectStore('copie').get(chiave)
      r.onsuccess = () => ok(r.result as T | undefined)
      r.onerror = () => ko(r.error)
    })
  } catch {
    return undefined
  }
}

/** Salva una copia; se non ci riesce pazienza: la prossima volta si riscarica tutto. */
export async function scriviCopia(chiave: string, valore: unknown): Promise<void> {
  try {
    const d = await apriArchivio()
    await new Promise<void>((ok, ko) => {
      const t = d.transaction('copie', 'readwrite')
      t.objectStore('copie').put(valore, chiave)
      t.oncomplete = () => ok()
      t.onerror = () => ko(t.error)
    })
  } catch { /* niente copia: si lavora come prima */ }
}

/** Uscendo dall'account le copie dei dati del gruppo non restano sul telefono. */
export async function svuotaCopie(): Promise<void> {
  try {
    const d = await apriArchivio()
    await new Promise<void>((ok, ko) => {
      const t = d.transaction('copie', 'readwrite')
      t.objectStore('copie').clear()
      t.oncomplete = () => ok()
      t.onerror = () => ko(t.error)
    })
  } catch { /* niente da svuotare */ }
}
