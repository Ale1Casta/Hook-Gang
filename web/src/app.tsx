import { useEffect, useState } from 'preact/hooks'
import { AvvisoAggiornamento } from './AvvisoAggiornamento'
import { caricaCatalogo } from './dati/catalogo'
import { leggiStato, type StatoGruppo } from './dati/gruppo'
import { messaggio, supabase } from './dati/supabase'
import { Classifica } from './pagine/Classifica'
import { DettaglioCattura } from './pagine/DettaglioCattura'
import { InArrivo } from './pagine/InArrivo'
import { Profilo } from './pagine/Profilo'
import { Diario } from './pagine/Diario'
import { FormCattura } from './pagine/FormCattura'
import { svuotaCoda } from './dati/catture'
import { sincronizzaSpot } from './dati/spot'
import { Catalogo } from './pagine/Catalogo'
import { DaSchedare } from './pagine/DaSchedare'
import { SchedaSpecie } from './pagine/SchedaSpecie'
import { Meteo } from './pagine/Meteo'
import { Icona } from './ui'
import { dimenticaInterazioni, useInterazioni } from './dati/social'
import { catturaInMemoria, dimenticaGruppo, useCopiaGruppo } from './dati/copiaGruppo'
import { controllaNovita } from './dati/novita'

const SCHEDE = [
  { percorso: 'meteo', titolo: 'Meteo', icona: 'sole' },
  { percorso: 'diario', titolo: 'Diario', icona: 'diario' },
  { percorso: 'catalogo', titolo: 'Catalogo', icona: 'amo' },
  { percorso: 'classifica', titolo: 'Classifica', icona: 'coppa' },
] as const

/** Percorso dopo il #: "classifica/cattura/123" → ["classifica", "cattura", "123"]. */
function usePercorso(): string[] {
  const leggi = () => (location.hash.replace(/^#\/?/, '') || 'classifica').split('/')
  const [p, setP] = useState(leggi)
  useEffect(() => {
    const su = () => { setP(leggi()); window.scrollTo(0, 0) }
    addEventListener('hashchange', su)
    return () => removeEventListener('hashchange', su)
  }, [])
  return p
}

export function App() {
  const percorso = usePercorso()
  const [stato, setStato] = useState<StatoGruppo>({ tipo: 'caricamento' })
  const [, setCatalogo] = useState(0)

  const aggiorna = async () => {
    // Solo in sviluppo, con ?prova: un utente finto per guardare le schermate senza accesso.
    if (import.meta.env.DEV && location.search.includes('prova')) {
      setStato({ tipo: 'nelGruppo', io: 'prova', nome: 'Prova', gruppo: { id: 'prova', nome: 'Gruppo di prova', codice_invito: 'ABC123' } })
      return
    }
    try {
      const s = await leggiStato()
      setStato(s)
      if (s.tipo === 'nelGruppo') sincronizzaSpot().catch(() => {})
    } catch (e) {
      setStato({ tipo: 'errore', messaggio: messaggio(e) })
    }
  }

  useEffect(() => {
    aggiorna()
    svuotaCoda().catch(() => {})
    addEventListener('online', () => svuotaCoda().catch(() => {}))
    caricaCatalogo().then(() => setCatalogo((n) => n + 1))
    const { data } = supabase.auth.onAuthStateChange((evento) => {
      if (evento === 'SIGNED_OUT') { dimenticaInterazioni(); dimenticaGruppo() }
      if (evento === 'SIGNED_IN' || evento === 'SIGNED_OUT') aggiorna()
    })
    return () => data.subscription.unsubscribe()
  }, [])

  // Pallini delle novità: rosso per commenti e reazioni alle proprie catture (sulla Classifica se ce n'è
  // uno qualsiasi, sul Diario se è su una propria cattura), blu sulla Classifica per le catture nuove
  // degli altri. Si ricontrolla ogni 30 secondi ad app aperta, scaricando solo le novità.
  const nel = stato.tipo === 'nelGruppo' ? stato : null
  useEffect(() => (nel ? controllaNovita(nel.io, nel.gruppo.id) : undefined), [nel?.io, nel?.gruppo.id])
  const { social, novita } = useInterazioni(nel?.io ?? null)
  const { nuove } = useCopiaGruppo(nel)
  const commentiNuovi = novita.size > 0
  const novitaMie = [...novita].some((id) => social?.mie.has(id))
  const pallino = (percorso: string) =>
    percorso === 'classifica' ? (commentiNuovi ? 'rosso' : nuove.size > 0 ? 'blu' : null)
      : percorso === 'diario' && novitaMie ? 'rosso' : null

  const [scheda, ...resto] = percorso
  let pagina
  // La scheda specie si apre da ogni scheda (diario/specie/…, classifica/specie/…, catalogo/specie/…).
  if (resto[0] === 'specie') pagina = <SchedaSpecie key={resto[1]} id={resto[1]} stato={stato} />
  else if (scheda === 'classifica' && resto[0] === 'cattura') pagina = <DettaglioCattura stato={stato} id={resto[1]} />
  else if (scheda === 'classifica' && resto[0] === 'profilo') pagina = <Profilo stato={stato} id={resto[1]} aggiorna={aggiorna} />
  else if (scheda === 'classifica') pagina = <Classifica stato={stato} aggiorna={aggiorna} />
  else if (scheda === 'diario' && resto[0] === 'cattura') pagina = <DettaglioCattura stato={stato} id={resto[1]} diario />
  else if (scheda === 'diario' && resto[0] === 'nuova') pagina = <FormCattura key="nuova" stato={stato} />
  else if (scheda === 'diario' && resto[0] === 'modifica') pagina = <FormCattura key={resto[1]} stato={stato} id={resto[1]} />
  else if (scheda === 'diario') pagina = <Diario stato={stato} />
  else if (scheda === 'catalogo' && resto[0] === 'cattura') {
    pagina = <DettaglioCattura stato={stato} id={resto[1]} diario={stato.tipo === 'nelGruppo' && catturaInMemoria(resto[1])?.profiloId === stato.io} />
  } else if (scheda === 'catalogo' && resto[0] === 'da-schedare') pagina = <DaSchedare stato={stato} />
  else if (scheda === 'catalogo') pagina = <Catalogo stato={stato} />
  else if (scheda === 'meteo') pagina = <Meteo />
  else pagina = <InArrivo titolo={SCHEDE.find((s) => s.percorso === scheda)?.titolo ?? 'Hook Gang'} />

  return (
    <>
      {pagina}
      <AvvisoAggiornamento />
      {!(scheda === 'diario' && (resto[0] === 'nuova' || resto[0] === 'modifica')) && <nav class="barra" aria-label="Schede">
        {SCHEDE.map((s) => (
          <a key={s.percorso} href={`#/${s.percorso}`} class={s.percorso === scheda ? 'attiva' : ''} aria-current={s.percorso === scheda ? 'page' : undefined} aria-label={s.titolo}>
            <Icona nome={s.icona} />
            <span>{s.titolo}</span>
            {pallino(s.percorso) && <i class={`pallino ${pallino(s.percorso) === 'blu' ? 'blu' : ''}`} aria-label={pallino(s.percorso) === 'blu' ? 'catture nuove' : 'novità'} />}
          </a>
        ))}
      </nav>}
    </>
  )
}
