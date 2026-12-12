import { useEffect, useState } from 'preact/hooks'
import {
  attuale, classificaDi, concluso, dentro, inCorso, intervallo, movimenti, numeri, specieDi, sposta, titolo, type Selezione,
} from '../dati/statistiche'
import { aggiornaInterazioni, useInterazioni } from '../dati/social'
import { Riepilogo } from './Riepilogo'
import { specieDa } from '../dati/catalogo'
import {
  classifica, esci, posizione, type CatturaGruppo, type Periodo, type Posto, type StatoGruppo,
} from '../dati/gruppo'
import { segnaCattureViste, useCattureGruppo } from '../dati/copiaGruppo'
import { messaggio } from '../dati/supabase'
import { piuGrande } from '../dati/peso'
import { Avatar, Avviso, Giro, Icona, Selettore, Testata } from '../ui'
import { Accesso, Invito, SceltaGruppo, SceltaNome } from './AccessoGruppo'
import {
  AvvisoNovita, CartaCattura, CartaRecord, CartaRiepilogo, Navigatore, Podio, RigaClassifica, SezioneNumeri,
} from './CarteClassifica'

type Props = { stato: StatoGruppo; aggiorna: () => Promise<void> }

/** Scheda Classifica: accesso, nome, gruppo e poi classifica con le ultime catture. */
export function Classifica({ stato, aggiorna }: Props) {
  switch (stato.tipo) {
    case 'caricamento':
      return <main class="pagina"><Giro /></main>
    case 'ospite':
      return <Accesso />
    case 'senzaNome':
      return <SceltaNome aggiorna={aggiorna} />
    case 'senzaGruppo':
      return <SceltaGruppo nome={stato.nome} aggiorna={aggiorna} />
    case 'errore':
      return (
        <main class="pagina colonna">
          <div class="icona-grande"><Icona nome="nuvola" /></div>
          <p class="centro">{stato.messaggio}</p>
          <button class="bottone tonale" onClick={aggiorna}>Riprova</button>
        </main>
      )
    case 'nelGruppo':
      return <Vista stato={stato} />
  }
}

const PERIODI: [Periodo, string][] = [['mese', 'Mese'], ['anno', 'Anno'], ['sempre', 'Sempre']]

type Sezione = 'classifica' | 'catture' | 'numeri'

/** Il periodo scelto resta tornando alla scheda (es. dopo aver aperto una cattura). */
const ricordo = {
  sezione: (sessionStorage.getItem('classifica-sezione') as Sezione) ?? 'classifica',
  sel: (() => { try { return JSON.parse(sessionStorage.getItem('classifica-periodo') ?? '') as Selezione } catch { return attuale('mese') } })(),
}

function Vista({ stato }: { stato: Extract<StatoGruppo, { tipo: 'nelGruppo' }> }) {
  const [sezione, setSezione] = useState<Sezione>(ricordo.sezione)
  const [sel, setSel] = useState<Selezione>(ricordo.sel)
  const [membri, setMembri] = useState<Posto[] | null>(null)
  // Le catture vengono dalla copia sul telefono: si vedono subito e dal server arrivano solo le novità.
  const gruppo = useCattureGruppo(stato)
  const catture = gruppo.catture ?? []
  const { social, novita: nuovi } = useInterazioni(stato.io)
  /** Catture nuove già mostrate in questa visita: il pallino blu resta finché non si cambia scheda. */
  const [nuoveQui, setNuoveQui] = useState<Set<string>>(new Set())
  const [evidenzia, setEvidenzia] = useState<{ id: string; colore: 'rosso' | 'blu' } | null>(null)
  const [erroreMembri, setErroreMembri] = useState<string | null>(null)
  const errore = erroreMembri ?? (gruppo.catture ? null : gruppo.errore)
  const [invito, setInvito] = useState(false)
  const [menu, setMenu] = useState(false)
  const [riepilogo, setRiepilogo] = useState<Selezione | null>(null)

  const scegliSezione = (v: Sezione) => { setSezione(v); ricordo.sezione = v; sessionStorage.setItem('classifica-sezione', v) }
  const scegli = (v: Selezione) => { setSel(v); ricordo.sel = v; sessionStorage.setItem('classifica-periodo', JSON.stringify(v)) }

  const caricaMembri = async () => {
    setErroreMembri(null)
    try {
      setMembri(await classifica(stato.gruppo.id, 'sempre'))
    } catch (e) {
      setErroreMembri(messaggio(e))
    }
  }
  const carica = () => {
    caricaMembri()
    gruppo.ricarica()
    // Senza commenti.sql eseguito sul server le reazioni semplicemente non compaiono.
    aggiornaInterazioni()
  }
  useEffect(() => { caricaMembri(); aggiornaInterazioni() }, [stato.gruppo.id])
  // "Vai" alla cattura con novità: cambiato il periodo, si scorre fino a lei e la si evidenzia un attimo.
  useEffect(() => {
    if (!evidenzia) return
    requestAnimationFrame(() => document.getElementById(`cattura-${evidenzia.id}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' }))
    const via = setTimeout(() => setEvidenzia(null), 2500)
    return () => clearTimeout(via)
  }, [evidenzia, sel])

  const lista = membri ? classificaDi(membri, catture, sel) : []
  const mosse = membri ? movimenti(membri, catture, sel) : new Map<string, number>()
  const [da, a] = intervallo(sel)
  const record = piuGrande(catture.filter((c) => c.dataOra >= da && c.dataOra < a), specieDa, null)
  const nelPeriodo = catture.filter((c) => c.numero > 0 && dentro(c, sel))
  // Le catture con novità fuori dal periodo scelto: in Catture pallino sulla freccia verso di loro e
  // riga "Vai" (in Classifica e Numeri le frecce restano senza). Rosso: commenti o reazioni nuovi.
  // Blu: catture nuove degli altri.
  const conNovita = catture.filter((c) => c.numero > 0 && nuovi.has(c.id))
  const fuori = conNovita.filter((c) => !dentro(c, sel))
  const fuoriBlu = catture.filter((c) => gruppo.nuove.has(c.id) && !dentro(c, sel))
  const verso = (l: CatturaGruppo[]) => ({ prima: l.some((c) => c.dataOra < da), dopo: l.some((c) => c.dataOra >= a) })
  const rossi = verso(fuori)
  const blu = verso(fuoriBlu)
  const freccia = (lato: 'prima' | 'dopo') => (sezione !== 'catture' ? null : rossi[lato] ? 'rosso' : blu[lato] ? 'blu' : null)
  const pallinoCatture = nuovi.size > 0 ? 'rosso' : gruppo.nuove.size > 0 ? 'blu' : null
  const vaiA = (c: CatturaGruppo, colore: 'rosso' | 'blu') => {
    if (sel.periodo !== 'sempre') {
      const d = new Date(c.dataOra)
      scegli(sel.periodo === 'mese' ? { periodo: 'mese', anno: d.getFullYear(), mese: d.getMonth() } : { periodo: 'anno', anno: d.getFullYear() })
    }
    scegliSezione('catture')
    setEvidenzia({ id: c.id, colore })
  }
  // Le catture nuove che si vedono in Catture contano come viste (il pallino resta fino all'uscita).
  const nuoveMostrate = sezione === 'catture' ? nelPeriodo.filter((c) => gruppo.nuove.has(c.id)).map((c) => c.id) : []
  useEffect(() => {
    if (nuoveMostrate.length === 0) return
    setNuoveQui((s) => new Set([...s, ...nuoveMostrate]))
    segnaCattureViste(nuoveMostrate)
  }, [nuoveMostrate.join()])
  // Riepilogo: del periodo scelto se è finito; nei primi 7 giorni del mese anche quello del mese appena chiuso.
  const oggi = new Date()
  const daRiepilogare: Selezione | null = concluso(sel) ? sel
    : sel.periodo === 'mese' && inCorso(sel) && oggi.getDate() <= 7 ? sposta(sel, -1) : null
  const conRiepilogo = daRiepilogare && membri && catture.some((c) => c.numero > 0 && dentro(c, daRiepilogare)) ? daRiepilogare : null

  return (
    <main class="pagina">
      <Testata titolo={stato.gruppo.nome} sotto={stato.nome}>
        <button class="tondo" aria-label="Invita amici" onClick={() => setInvito(true)}><Icona nome="invita" /></button>
        <button class="tondo" aria-label="Altro" onClick={() => setMenu(true)}><Icona nome="altro" /></button>
        <a href={`#/classifica/profilo/${stato.io}`} aria-label="Il tuo profilo"><Avatar url={stato.urlAvatar} nome={stato.nome} lato={42} /></a>
      </Testata>

      <div class="colonna">
        <Selettore<Sezione> voci={[['classifica', 'Classifica'], ['catture', <>Catture{pallinoCatture && <span class={`pallino ${pallinoCatture === 'blu' ? 'blu' : ''}`} aria-label={pallinoCatture === 'blu' ? 'catture nuove' : 'commenti nuovi'} />}</>], ['numeri', 'Numeri']]}
          scelta={sezione} onScegli={scegliSezione} />
        <Selettore<Periodo> voci={PERIODI} scelta={sel.periodo} onScegli={(p) => scegli(attuale(p))} />
        {sel.periodo !== 'sempre' && <Navigatore sel={sel} onCambia={scegli} prima={freccia('prima')} dopo={freccia('dopo')} />}
        {errore && <Avviso testo={`${errore} · tocca per riprovare`} onTocco={carica} />}
        {(!membri || !gruppo.catture) && !errore && <Giro />}
        {membri && gruppo.catture && sezione === 'classifica' && (
          <>
            {conRiepilogo && <CartaRiepilogo sel={conRiepilogo} posti={classificaDi(membri, catture, conRiepilogo)} io={stato.io}
              specie={specieDi(catture, stato.io, conRiepilogo)} onApri={() => setRiepilogo(conRiepilogo)} />}
            {/* Nei periodi finiti in cima c'è il riepilogo: il pesce più grande scende sotto il podio. */}
            {record && !concluso(sel) && <CartaRecord r={record} />}
            {lista.length > 1 && lista[0].totale > 0 && <Podio primi={lista.slice(0, 3)} io={stato.io} periodo={titolo(sel)} />}
            {record && concluso(sel) && <CartaRecord r={record} />}
            {lista.map((p) => <RigaClassifica key={p.profilo_id} pos={posizione(lista, p)} p={p} io={p.profilo_id === stato.io} mossa={mosse.get(p.profilo_id) ?? 0} />)}
            {lista.length <= 1 && (
              <div class="vetro scheda colonna" style={{ background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>
                <b>Sei solo in classifica</b>
                <span>Manda agli amici il codice {stato.gruppo.codice_invito}: lo scrivono nell'app e sono dentro.</span>
                <button class="bottone" onClick={() => setInvito(true)}><Icona nome="condividi" /> Invita</button>
              </div>
            )}
          </>
        )}
        {membri && gruppo.catture && sezione === 'catture' && (
          <>
            {fuori.length > 0 && <AvvisoNovita c={recente(fuori)} altre={fuori.length - 1} onVai={() => vaiA(recente(fuori), 'rosso')} />}
            {fuoriBlu.length > 0 && <AvvisoNovita blu c={recente(fuoriBlu)} altre={fuoriBlu.length - 1} onVai={() => vaiA(recente(fuoriBlu), 'blu')} />}
            {nelPeriodo.length === 0 && <p class="tenue centro">Nessuna cattura in questo periodo. Le nuove arrivano qui da sole.</p>}
            {nelPeriodo.map((c) => <CartaCattura key={c.id} c={c} reazioni={social?.reazioni.get(c.id)}
              commenti={social?.commenti.get(c.id)?.length ?? 0} nuovi={nuovi.has(c.id)}
              nuova={nuoveQui.has(c.id) || gruppo.nuove.has(c.id)} evidenziata={evidenzia?.id === c.id ? evidenzia.colore : undefined} />)}
          </>
        )}
        {membri && gruppo.catture && sezione === 'numeri' && <SezioneNumeri n={numeri(membri, catture, sel)} />}
      </div>

      {riepilogo && membri && (
        <Riepilogo sel={riepilogo} gruppo={stato.gruppo.nome} io={stato.io} membri={membri} catture={catture} onChiudi={() => setRiepilogo(null)} />
      )}
      {invito && <Invito gruppo={stato.gruppo} onChiudi={() => setInvito(false)} />}
      {menu && (
        <div class="dialogo-fondo" onClick={() => setMenu(false)}>
          <div class="dialogo colonna" onClick={(e) => e.stopPropagation()}>
            <b style={{ fontSize: '18px' }}>Uscire dall'account?</b>
            <span class="tenue">Per rientrare ti servirà un nuovo codice via email.</span>
            <button class="bottone" onClick={() => { setMenu(false); esci() }}><Icona nome="esci" /> Esci</button>
            <button class="bottone testo" onClick={() => setMenu(false)}>Annulla</button>
          </div>
        </div>
      )}
    </main>
  )
}

/** La cattura più recente (per data della cattura) di un elenco non vuoto. */
const recente = (l: CatturaGruppo[]) => l.reduce((x, y) => (y.dataOra > x.dataOra ? y : x))
