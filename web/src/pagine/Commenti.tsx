import { useEffect, useState } from 'preact/hooks'
import { linkAvatar } from '../dati/gruppo'
import {
  CONTROLLO_MS, REAZIONI, aggiornaInterazioni, commentiDi, eliminaCommento, reagisci, reazioniDi, scriviCommento, segnaVisti, vistoIl, type Commento,
} from '../dati/social'
import { messaggio } from '../dati/supabase'
import { Avatar, Avviso, Icona, formato } from '../ui'

/**
 * Sotto una cattura del gruppo: reazione veloce (una a testa) e commenti. Aprirla toglie il pallino
 * dei commenti nuovi. Senza le tabelle sul server (commenti.sql non eseguito) non compare niente.
 */
export function Commenti({ catturaId, io, autore }: { catturaId: string; io: string; autore: string }) {
  const [reazioni, setReazioni] = useState<Map<string, string> | null>(null)
  const [commenti, setCommenti] = useState<Commento[] | null>(null)
  const [avatar, setAvatar] = useState<Record<string, string>>({})
  const [visto] = useState(() => vistoIl(catturaId))
  const [testo, setTesto] = useState('')
  const [occupato, setOccupato] = useState(false)
  const [errore, setErrore] = useState<string | null>(null)
  const [assente, setAssente] = useState(false)

  const carica = async () => {
    try {
      const [r, c] = await Promise.all([reazioniDi(catturaId), commentiDi(catturaId)])
      setReazioni(r)
      setCommenti(c)
      segnaVisti(catturaId, c)
      linkAvatar([...new Set(c.map((x) => x.avatarPath).filter(Boolean) as string[])]).then(setAvatar).catch(() => {})
    } catch {
      setAssente(true)
    }
  }
  useEffect(() => {
    carica()
    // Con la cattura aperta i commenti e le reazioni degli altri arrivano da soli.
    const giro = setInterval(() => { if (document.visibilityState === 'visible') carica() }, CONTROLLO_MS)
    return () => clearInterval(giro)
  }, [catturaId])
  if (assente) return null

  const mia = reazioni?.get(io) ?? null
  const conti = new Map<string, number>()
  reazioni?.forEach((e) => conti.set(e, (conti.get(e) ?? 0) + 1))

  const tocca = async (e: string) => {
    if (!reazioni) return
    const nuova = mia === e ? null : e
    const prima = reazioni
    const dopo = new Map(reazioni)
    if (nuova) dopo.set(io, nuova); else dopo.delete(io)
    setReazioni(dopo)
    try { await reagisci(catturaId, io, nuova); aggiornaInterazioni() } catch (x) { setReazioni(prima); setErrore(messaggio(x)) }
  }

  const invia = async () => {
    if (!testo.trim() || occupato) return
    setOccupato(true)
    setErrore(null)
    try {
      await scriviCommento(catturaId, testo)
      setTesto('')
      const c = await commentiDi(catturaId)
      setCommenti(c)
      segnaVisti(catturaId, c)
      aggiornaInterazioni()
    } catch (x) {
      setErrore(messaggio(x))
    }
    setOccupato(false)
  }

  const elimina = async (c: Commento) => {
    if (!confirm('Eliminare il commento?')) return
    try {
      await eliminaCommento(c.id)
      setCommenti((l) => l?.filter((x) => x.id !== c.id) ?? null)
      aggiornaInterazioni()
    } catch (x) {
      setErrore(messaggio(x))
    }
  }

  return (
    <div class="colonna">
      <div class="vetro reazioni-barra" role="group" aria-label="Reazioni">
        {REAZIONI.map((e) => (
          <button key={e} class={mia === e ? 'mia' : ''} aria-pressed={mia === e} onClick={() => tocca(e)}>
            {e}<span>{conti.get(e) ?? ''}</span>
          </button>
        ))}
      </div>
      <div class="titoletto" style={{ marginTop: '6px' }}>Commenti{commenti && commenti.length > 0 ? ` (${commenti.length})` : ''}</div>
      {errore && <Avviso testo={errore} />}
      {commenti?.length === 0 && <p class="tenue" style={{ margin: '0 4px' }}>Ancora nessun commento: scrivi il primo.</p>}
      {commenti?.map((c) => (
        <div key={c.id} class={`commento ${c.profiloId !== io && c.creato > visto ? 'nuovo' : ''}`}>
          <Avatar url={c.avatarPath ? avatar[c.avatarPath] : undefined} nome={c.nome} lato={34} />
          <div class="fumetto">
            <div class="riga" style={{ gap: '6px' }}>
              <b class="cresce taglia piccolo">{c.profiloId === io ? 'Tu' : c.nome}</b>
              <span class="piccolo tenue">{formato.giorno(c.creato)} {formato.ora(c.creato)}</span>
              {(c.profiloId === io || autore === io) && (
                <button class="tenue" aria-label="Elimina commento" onClick={() => elimina(c)}
                  style={{ border: 0, background: 'none', padding: 0, cursor: 'pointer', display: 'flex', color: 'inherit' }}>
                  <Icona nome="cestino" dimensione={16} />
                </button>
              )}
            </div>
            <div>{c.testo}</div>
          </div>
        </div>
      ))}
      <div class="scrivi-commento">
        <textarea class="campo" rows={1} maxLength={500} placeholder="Scrivi un commento…" value={testo}
          onInput={(e) => { setTesto(e.currentTarget.value); e.currentTarget.style.height = 'auto'; e.currentTarget.style.height = `${e.currentTarget.scrollHeight}px` }} />
        <button class="tondo" aria-label="Invia" disabled={!testo.trim() || occupato} onClick={invia}
          style={{ background: 'var(--verde)', color: 'var(--su-verde)', width: '46px', height: '46px', opacity: !testo.trim() || occupato ? 0.5 : 1 }}>
          <Icona nome="avanti" />
        </button>
      </div>
    </div>
  )
}
