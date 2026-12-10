import { useEffect, useState } from 'preact/hooks'

// Ogni pubblicazione della web app fa comparire questo avviso a chi ha la versione precedente.
/** Legge versione.json dal sito, senza cache: se non coincide con questa build ne è uscita una nuova. */
async function versionePubblicata(): Promise<string | null> {
  try {
    const r = await fetch(`${import.meta.env.BASE_URL}versione.json?t=${Date.now()}`, { cache: 'no-store' })
    if (!r.ok) return null
    return ((await r.json()) as { versione?: string }).versione ?? null
  } catch {
    return null
  }
}

/**
 * Avviso "nuova versione": controlla all'apertura e ogni volta che la web app torna in primo piano
 * (su iPhone resta aperta in background anche per giorni). "Aggiorna ora" scarica la versione nuova
 * e ricarica; in alternativa basta chiudere e riaprire la web app.
 */
export function AvvisoAggiornamento() {
  const [nuova, setNuova] = useState(false)
  const [rimandato, setRimandato] = useState(false)
  const [inCorso, setInCorso] = useState(false)

  useEffect(() => {
    if (import.meta.env.DEV) return
    let attesa = 0
    const controlla = async () => {
      if (document.visibilityState !== 'visible' || attesa) return
      const v = await versionePubblicata()
      if (!v || v === __VERSIONE__) return
      // Di solito la versione nuova si installa e ricarica la pagina da sola in pochi secondi:
      // la si fa partire subito e il popup compare solo se dopo 8 secondi la pagina è ancora la vecchia.
      navigator.serviceWorker?.getRegistration().then((r) => r?.update()).catch(() => {})
      attesa = window.setTimeout(() => { attesa = 0; setNuova(true) }, 8000)
    }
    controlla()
    document.addEventListener('visibilitychange', controlla)
    return () => { clearTimeout(attesa); document.removeEventListener('visibilitychange', controlla) }
  }, [])

  const aggiornaOra = async () => {
    setInCorso(true)
    try {
      // La copia offline (service worker) va aggiornata prima di ricaricare, se no torna la versione vecchia.
      const sw = navigator.serviceWorker
      const reg = await sw?.getRegistration()
      await reg?.update()
      const nuovo = reg?.installing ?? reg?.waiting
      if (sw && nuovo) {
        // Si aspetta che la versione nuova prenda il controllo della pagina; se resta in attesa
        // le si dice di partire subito (SKIP_WAITING).
        await new Promise<void>((fatto) => {
          const fine = setTimeout(fatto, 20000)
          sw.addEventListener('controllerchange', () => { clearTimeout(fine); fatto() }, { once: true })
          const spingi = () => { if (nuovo.state === 'installed') nuovo.postMessage({ type: 'SKIP_WAITING' }) }
          nuovo.addEventListener('statechange', spingi)
          spingi()
        })
      }
    } catch { /* si ricarica comunque */ }
    location.reload()
  }

  if (!nuova || rimandato) return null
  return (
    <div class="dialogo-fondo">
      <div class="dialogo colonna" role="alertdialog" aria-labelledby="titolo-aggiornamento">
        <b id="titolo-aggiornamento" style={{ fontSize: '18px' }}>Aggiornamento disponibile</b>
        <span>È uscita una nuova versione di Hook Gang. Tocca «Aggiorna ora», oppure chiudi la web app e riaprila.</span>
        <button class="bottone" disabled={inCorso} onClick={aggiornaOra}>{inCorso ? 'Aggiornamento…' : 'Aggiorna ora'}</button>
        <button class="bottone testo" onClick={() => setRimandato(true)}>Più tardi</button>
      </div>
    </div>
  )
}
