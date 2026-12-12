import { useEffect, useRef, useState } from 'preact/hooks'
import {
  MESI, attuale, classificaDi, concluso, dentro, inCorso, intervallo, movimenti, numeri, posizioneIn, specieDi, sposta, titolo,
  type Numeri, type Selezione,
} from '../dati/statistiche'
import { aggiornaInterazioni, riassuntoReazioni, useInterazioni } from '../dati/social'
import { Riepilogo } from './Riepilogo'
import { nomeSpecie, specieDa } from '../dati/catalogo'
import {
  classifica, creaGruppo, entraNelGruppo, esci, inviaCodice, posizione, salvaNome, verificaCodice,
  type CatturaGruppo, type Gruppo, type Periodo, type Posto, type StatoGruppo,
} from '../dati/gruppo'
import { segnaCattureViste, useCattureGruppo } from '../dati/copiaGruppo'
import { messaggio } from '../dati/supabase'
import { piuGrande, pesoScritto, testoPeso, type Record as RecordPeso } from '../dati/peso'
import { Avatar, Avviso, FotoCattura, Giro, Icona, Selettore, Testata, formato } from '../ui'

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

/** Esegue un'operazione con rotellina ed errore in italiano. */
function useAzione() {
  const [occupato, setOccupato] = useState(false)
  const [errore, setErrore] = useState<string | null>(null)
  const esegui = async (azione: () => Promise<unknown>) => {
    if (occupato) return
    setOccupato(true)
    setErrore(null)
    try {
      await azione()
    } catch (e) {
      setErrore(messaggio(e))
    } finally {
      setOccupato(false)
    }
  }
  return { occupato, errore, esegui }
}

function Pagina({ icona, titolo, testo, errore, children }: { icona: string; titolo: string; testo: string; errore: string | null; children: preact.ComponentChildren }) {
  return (
    <main class="pagina colonna">
      <div class="icona-grande"><Icona nome={icona} /></div>
      <h2 class="centro" style={{ margin: '0px', fontSize: '24px', fontWeight: 650 }}>{titolo}</h2>
      <p class="centro tenue" style={{ margin: '0 8px 8px' }}>{testo}</p>
      {errore && <Avviso testo={errore} />}
      {children}
    </main>
  )
}

const emailValida = (e: string) => /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(e.trim())

function Accesso() {
  const [email, setEmail] = useState('')
  const [codice, setCodice] = useState('')
  const [inviato, setInviato] = useState(false)
  const { occupato, errore, esegui } = useAzione()
  const manda = () => esegui(async () => { await inviaCodice(email); setInviato(true); setCodice('') })

  if (!inviato) {
    return (
      <Pagina icona="coppa" titolo="La classifica del gruppo" errore={errore}
        testo="Entra con la tua email: ti mandiamo un codice, niente password da ricordare. Al gruppo arrivano solo le catture, e di ognuna solo quello che scegli di condividere.">
        <form class="colonna" onSubmit={(e) => { e.preventDefault(); if (emailValida(email)) manda() }}>
          <input class="campo" type="email" inputMode="email" autoComplete="email" placeholder="nome@esempio.it"
            value={email} onInput={(e) => setEmail(e.currentTarget.value)} />
          <button class="bottone" disabled={!emailValida(email) || occupato}>{occupato ? 'Invio…' : 'Mandami il codice'}</button>
        </form>
      </Pagina>
    )
  }
  return (
    <Pagina icona="posta" titolo="Controlla l'email" errore={errore}
      testo={`Ti abbiamo mandato un codice a ${email}. Scrivilo qui sotto. Se non lo trovi, guarda nello spam.`}>
      <form class="colonna" onSubmit={(e) => { e.preventDefault(); if (codice.length >= 6) esegui(() => verificaCodice(email, codice)) }}>
        <input class="campo codice" inputMode="numeric" autoComplete="one-time-code" maxLength={10}
          value={codice} onInput={(e) => setCodice(e.currentTarget.value.replace(/\D/g, ''))} />
        <button class="bottone" disabled={codice.length < 6 || occupato}>{occupato ? 'Verifica…' : 'Entra'}</button>
      </form>
      <div class="riga" style={{ justifyContent: 'space-between' }}>
        <button class="bottone testo" style={{ width: 'auto' }} onClick={() => setInviato(false)}>Cambia email</button>
        <button class="bottone testo" style={{ width: 'auto' }} onClick={manda} disabled={occupato}>Rimanda il codice</button>
      </div>
    </Pagina>
  )
}

function SceltaNome({ aggiorna }: { aggiorna: () => Promise<void> }) {
  const [nome, setNome] = useState('')
  const { occupato, errore, esegui } = useAzione()
  return (
    <Pagina icona="pesce" titolo="Come ti chiamano?" testo="È il nome che gli amici vedono in classifica." errore={errore}>
      <form class="colonna" onSubmit={(e) => { e.preventDefault(); if (nome.trim()) esegui(async () => { await salvaNome(nome); await aggiorna() }) }}>
        <input class="campo" autoCapitalize="words" placeholder="Nome o soprannome" maxLength={40}
          value={nome} onInput={(e) => setNome(e.currentTarget.value)} />
        <button class="bottone" disabled={!nome.trim() || occupato}>Continua</button>
      </form>
      <button class="bottone testo" onClick={() => esci()}>Non sei tu? Esci dall'account</button>
    </Pagina>
  )
}

function SceltaGruppo({ nome, aggiorna }: { nome: string; aggiorna: () => Promise<void> }) {
  const [codice, setCodice] = useState('')
  const [nomeGruppo, setNomeGruppo] = useState('Hook Gang')
  const { occupato, errore, esegui } = useAzione()
  return (
    <Pagina icona="gruppo" titolo={`Ciao ${nome}`} errore={errore}
      testo="Entra nel gruppo con il codice che ti ha mandato un amico, oppure crea un gruppo nuovo e invita gli altri.">
      <form class="vetro scheda colonna" onSubmit={(e) => { e.preventDefault(); if (codice.length === 6) esegui(async () => { await entraNelGruppo(codice); await aggiorna() }) }}>
        <div class="riga" style={{ fontWeight: 600 }}><Icona nome="invita" /> Ho un codice di invito</div>
        <input class="campo codice" autoCapitalize="characters" maxLength={6} placeholder="ABC123"
          value={codice} onInput={(e) => setCodice(e.currentTarget.value.toUpperCase().replace(/[^A-Z0-9]/g, ''))} />
        <button class="bottone" disabled={codice.length !== 6 || occupato}>Entra nel gruppo</button>
      </form>
      <form class="vetro scheda colonna" onSubmit={(e) => { e.preventDefault(); if (nomeGruppo.trim()) esegui(async () => { await creaGruppo(nomeGruppo); await aggiorna() }) }}>
        <div class="riga" style={{ fontWeight: 600 }}><Icona nome="gruppo" /> Crea un gruppo nuovo</div>
        <input class="campo" maxLength={60} value={nomeGruppo} onInput={(e) => setNomeGruppo(e.currentTarget.value)} />
        <button class="bottone tonale" disabled={!nomeGruppo.trim() || occupato}>Crea</button>
      </form>
      <button class="bottone testo" onClick={() => esci()}>Esci dall'account</button>
    </Pagina>
  )
}

const PERIODI: [Periodo, string][] = [['mese', 'Mese'], ['anno', 'Anno'], ['sempre', 'Sempre']]
const MEDAGLIE = ['var(--oro)', 'var(--argento)', 'var(--bronzo)']
const medaglia = (pos: number, totale: number) => (totale > 0 && pos <= 3 ? MEDAGLIE[pos - 1] : undefined)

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
  // Le catture con novità fuori dal periodo scelto: pallino sulla freccia verso di loro e riga "Vai".
  // Rosso: commenti o reazioni nuovi. Blu: catture nuove degli altri.
  const conNovita = catture.filter((c) => c.numero > 0 && nuovi.has(c.id))
  const fuori = conNovita.filter((c) => !dentro(c, sel))
  const fuoriBlu = catture.filter((c) => gruppo.nuove.has(c.id) && !dentro(c, sel))
  const verso = (l: CatturaGruppo[]) => ({ prima: l.some((c) => c.dataOra < da), dopo: l.some((c) => c.dataOra >= a) })
  const rossi = verso(fuori)
  const blu = verso(fuoriBlu)
  const freccia = (lato: 'prima' | 'dopo') => (rossi[lato] ? 'rosso' : blu[lato] ? 'blu' : null)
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

type Colore = 'rosso' | 'blu' | null
const Pallino = ({ colore }: { colore: Colore }) =>
  colore ? <i class={`pallino ${colore === 'blu' ? 'blu' : ''}`} aria-label={colore === 'blu' ? 'catture nuove' : 'novità'} /> : null

/**
 * "‹ Novembre 2026 ›": si va indietro fino a quando si vuole, avanti fino al periodo in corso.
 * Il pallino su una freccia dice che da quella parte c'è una cattura con commenti o reazioni nuovi
 * (rosso) o una cattura nuova di un amico (blu).
 */
function Navigatore({ sel, onCambia, prima, dopo }: { sel: Selezione; onCambia: (s: Selezione) => void; prima: Colore; dopo: Colore }) {
  const ultimo = inCorso(sel)
  return (
    <div class="riga" style={{ justifyContent: 'space-between', padding: '0 4px' }}>
      <button class="tondo con-pallino" aria-label={sel.periodo === 'mese' ? 'Mese prima' : 'Anno prima'} onClick={() => onCambia(sposta(sel, -1))}>
        <Icona nome="indietro" /><Pallino colore={prima} />
      </button>
      <b style={{ fontSize: '17px' }}>{titolo(sel)}</b>
      <button class="tondo con-pallino" aria-label={sel.periodo === 'mese' ? 'Mese dopo' : 'Anno dopo'} disabled={ultimo}
        style={{ opacity: ultimo ? 0.35 : 1 }} onClick={() => !ultimo && onCambia(sposta(sel, 1))}>
        <Icona nome="avanti" />{!ultimo && <Pallino colore={dopo} />}
      </button>
    </div>
  )
}

/**
 * "Novità su una cattura di Novembre 2026 · Vai" (rosso: commenti e reazioni) o "Cattura nuova di
 * novembre 2026 · Vai" (blu: un amico ha registrato una cattura): porta al periodo giusto e alla cattura.
 */
function AvvisoNovita({ c, altre, onVai, blu = false }: { c: CatturaGruppo; altre: number; onVai: () => void; blu?: boolean }) {
  const d = new Date(c.dataOra)
  const quando = `${MESI[d.getMonth()].toLowerCase()} ${d.getFullYear()}`
  return (
    <button class="vetro riga avviso-novita" onClick={onVai}>
      <i class={`pallino ${blu ? 'blu' : ''}`} aria-hidden="true" style={{ margin: 0 }} />
      <div class="cresce" style={{ textAlign: 'left' }}>
        <div style={{ fontWeight: 600 }}>{blu ? `Cattura nuova di ${quando}` : `Novità su una cattura di ${quando}`}</div>
        <div class="piccolo tenue">{c.nome} · {nomeSpecie(c.specieId, c.specieLibera)}{altre === 1 ? " · e un'altra" : altre > 1 ? ` · e altre ${altre}` : ''}</div>
      </div>
      <b style={{ color: 'var(--verde)' }}>Vai</b>
    </button>
  )
}

/** La carta in classifica che apre il riepilogo del mese (o dell'anno). */
function CartaRiepilogo({ sel, posti, io, specie, onApri }: { sel: Selezione; posti: Posto[]; io: string; specie: number; onApri: () => void }) {
  const me = posti.find((p) => p.profilo_id === io)
  const pos = posizioneIn(posti, io)
  const nome = sel.periodo === 'mese' ? MESI[sel.mese] : `${titolo(sel)}`
  return (
    <button class="vetro riga carta-riepilogo" onClick={onApri}>
      <span style={{ fontSize: '28px' }} aria-hidden="true">🏆</span>
      <div class="cresce" style={{ textAlign: 'left' }}>
        <div class="piccolo" style={{ fontWeight: 600 }}>Il tuo {nome} è pronto</div>
        <div style={{ fontWeight: 600, fontSize: '16px' }}>
          {me && me.totale > 0 ? `${pos}° posto · ${me.totale} ${me.totale === 1 ? 'pesce' : 'pesci'} · ${specie} ${specie === 1 ? 'specie' : 'specie'}` : 'Guarda com\'è andata al gruppo'}
        </div>
        <div class="piccolo tenue">Tocca per vederlo e condividerlo</div>
      </div>
      <Icona nome="avanti" dimensione={20} />
    </button>
  )
}

function SezioneNumeri({ n }: { n: Numeri }) {
  const max = Math.max(1, ...n.barre.map((b) => b.valore))
  const maxSpecie = Math.max(1, ...n.specieTop.map((b) => b.valore))
  return (
    <>
      <div class="griglia-numeri">
        {([[n.pesci, n.pesci === 1 ? 'pesce' : 'pesci', 'pesce'], [n.catture, n.catture === 1 ? 'cattura' : 'catture', 'calendario'],
          [n.specie, 'specie', 'amo'], [`${n.attivi} su ${n.membri}`, 'pescatori attivi', 'gruppo']] as const).map(([v, t, ic]) => (
          <div key={t} class="vetro riga" style={{ padding: '12px' }}>
            <span style={{ color: 'var(--verde)' }}><Icona nome={ic} /></span>
            <div><div style={{ fontWeight: 700, fontSize: '18px' }}>{v}</div><div class="piccolo tenue">{t}</div></div>
          </div>
        ))}
      </div>
      {n.pesci > 0 && n.rilasciati > 0 && <p class="piccolo tenue" style={{ margin: '0 4px' }}>{n.rilasciati === 1 ? '1 pesce rilasciato' : `${n.rilasciati} pesci rilasciati`}</p>}
      <div class="vetro scheda colonna">
        <b>{n.titoloBarre}</b>
        <div class="barre">
          {n.barre.map((b) => (
            <div key={b.etichetta} class="barra-colonna">
              <div class="piccolo" style={{ fontWeight: 600, minHeight: '18px' }}>{b.valore > 0 ? b.valore : ''}</div>
              <div class="barra-valore" style={{ height: `${Math.max(b.valore > 0 ? 4 : 2, (b.valore / max) * 100)}px`, opacity: b.valore > 0 ? 1 : 0.25 }} />
              <div class="piccolo tenue">{b.etichetta}</div>
            </div>
          ))}
        </div>
      </div>
      <div class="vetro scheda colonna">
        <b>Specie più prese</b>
        {n.specieTop.length === 0 && <span class="tenue">Ancora nessun pesce in questo periodo.</span>}
        {n.specieTop.map((s) => (
          <div key={s.etichetta} class="riga">
            <span class="taglia" style={{ width: '110px' }}>{s.etichetta}</span>
            <div class="cresce barra-fondo"><div class="barra-piena" style={{ width: `${(s.valore / maxSpecie) * 100}%` }} /></div>
            <b style={{ width: '28px', textAlign: 'right' }}>{s.valore}</b>
          </div>
        ))}
      </div>
    </>
  )
}

function Podio({ primi, io, periodo }: { primi: Posto[]; io: string; periodo: string }) {
  // Le animazioni ripartono quando cambia il periodo e ogni volta che il podio torna visibile scorrendo.
  const contenitore = useRef<HTMLDivElement>(null)
  const [giro, setGiro] = useState(0)
  useEffect(() => {
    const el = contenitore.current
    if (!el) return
    let uscito = false
    const osserva = new IntersectionObserver(([v]) => {
      if (!v.isIntersecting) uscito = true
      else if (uscito) { uscito = false; setGiro((g) => g + 1) }
    })
    osserva.observe(el)
    return () => osserva.disconnect()
  }, [])
  const ordine = [primi[1], primi[0], primi[2]].filter(Boolean)
  return (
    <div class="podio" ref={contenitore}>
      <div class="podio-colonne" key={`${periodo}-${giro}`}>
        {ordine.map((p) => {
          const pos = posizione(primi, p)
          // Sul podio ognuno ha il colore del suo posto, anche con zero pesci.
          const colore = MEDAGLIE[pos - 1]
          const lato = pos === 1 ? 62 : 50
          return (
            <div key={p.profilo_id} class={`podio-posto posto-${pos}`} style={{ '--c': colore } as any}
              onClick={() => (location.hash = `#/classifica/profilo/${p.profilo_id}`)}>
              {pos === 1 && <Corona />}
              <div class="podio-avatar" style={{ width: `${lato}px`, height: `${lato}px` }}>
                {pos === 1 && <Alloro lato={lato} />}
                <div class="podio-anello"><Avatar url={p.urlAvatar} nome={p.nome} lato={lato - 6} colore="color-mix(in srgb, var(--c) 30%, white)" /></div>
                <span class="podio-medaglia">{pos}</span>
              </div>
              <div class="taglia podio-nome" style={{ fontWeight: p.profilo_id === io ? 700 : 500 }}>
                {p.profilo_id === io ? `${p.nome} (tu)` : p.nome}
              </div>
              <div class="gradino">
                <span class="gradino-numero">{p.totale}</span>
                <span class="gradino-pesci">{p.totale === 1 ? 'pesce' : 'pesci'}</span>
              </div>
            </div>
          )
        })}
      </div>
      <Onde />
    </div>
  )
}

/** Corona dorata sopra il primo. */
function Corona() {
  return (
    <svg class="podio-corona" viewBox="0 0 40 28" width="34" height="24" aria-hidden="true">
      <defs>
        <linearGradient id="oro-corona" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stop-color="#fbe7a1" /><stop offset="0.5" stop-color="#e2b33c" /><stop offset="1" stop-color="#a87b14" />
        </linearGradient>
      </defs>
      <path d="M3 24 L1 7 L11 15 L20 2 L29 15 L39 7 L37 24 Z" fill="url(#oro-corona)" stroke="#8a6410" stroke-width="1.2" stroke-linejoin="round" />
      <rect x="3" y="22" width="34" height="5" rx="1.5" fill="url(#oro-corona)" stroke="#8a6410" stroke-width="1.2" />
      <circle cx="1.5" cy="6.5" r="2" fill="#fbe7a1" /><circle cx="20" cy="2" r="2" fill="#fbe7a1" /><circle cx="38.5" cy="6.5" r="2" fill="#fbe7a1" />
      <circle cx="20" cy="17" r="2.4" fill="#d9483b" />
    </svg>
  )
}

/** Corona d'alloro intorno alla foto del primo: due rami di foglie che salgono dai lati. */
function Alloro({ lato }: { lato: number }) {
  const m = 14
  const dim = lato + 2 * m
  const c = dim / 2
  const r = lato / 2 + 5
  const foglie: preact.JSX.Element[] = []
  for (const lato_ of [-1, 1]) {
    for (let i = 0; i < 8; i++) {
      // Angolo sul cerchio (0° a destra, 90° in basso): dal basso sale fin quasi in cima.
      const gradi = 90 - lato_ * (12 + i * 17)
      const a = (gradi * Math.PI) / 180
      const fuori = i % 2 === 0 ? 3 : -1
      const x = c + (r + fuori) * Math.cos(a)
      const y = c + (r + fuori) * Math.sin(a)
      const dir = gradi - lato_ * 90 + (i % 2 === 0 ? -lato_ * 28 : lato_ * 28)
      const grande = 1 - i * 0.04
      foglie.push(
        <ellipse key={`${lato_}${i}`} cx={x} cy={y} rx={7 * grande} ry={3.1 * grande} transform={`rotate(${dir} ${x} ${y})`}
          fill="url(#oro-alloro)" stroke="#8a6410" stroke-width="0.7" />,
      )
    }
  }
  const ramo = (l: number) => {
    const a0 = ((90 - l * 8) * Math.PI) / 180
    const a1 = ((90 - l * 135) * Math.PI) / 180
    return `M${c + r * Math.cos(a0)} ${c + r * Math.sin(a0)} A${r} ${r} 0 0 ${l === 1 ? 0 : 1} ${c + r * Math.cos(a1)} ${c + r * Math.sin(a1)}`
  }
  return (
    <svg class="podio-alloro" width={dim} height={dim} viewBox={`0 0 ${dim} ${dim}`} style={{ left: `${-m}px`, top: `${-m}px` }} aria-hidden="true">
      <defs>
        <linearGradient id="oro-alloro" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stop-color="#fbe7a1" /><stop offset="0.55" stop-color="#e2b33c" /><stop offset="1" stop-color="#a87b14" />
        </linearGradient>
      </defs>
      <path d={ramo(-1)} fill="none" stroke="#a87b14" stroke-width="1.4" />
      <path d={ramo(1)} fill="none" stroke="#a87b14" stroke-width="1.4" />
      {foglie}
    </svg>
  )
}

/** Il mare da cui escono i gradini: due onde che scorrono piano, qualche bolla. */
function Onde() {
  const onda = 'M0 10 Q 25 0 50 10 T 100 10 T 150 10 T 200 10 V 30 H 0 Z'
  return (
    <div class="podio-mare" aria-hidden="true">
      <svg class="onda dietro" viewBox="0 0 200 30" preserveAspectRatio="none"><path d={onda} /></svg>
      <svg class="onda davanti" viewBox="0 0 200 30" preserveAspectRatio="none"><path d={onda} /></svg>
      <span class="bolla" style={{ left: '18%', animationDelay: '0s' }} />
      <span class="bolla" style={{ left: '52%', animationDelay: '1.4s' }} />
      <span class="bolla" style={{ left: '81%', animationDelay: '2.6s' }} />
    </div>
  )
}

function RigaClassifica({ pos, p, io, mossa }: { pos: number; p: Posto; io: boolean; mossa: number }) {
  const m = medaglia(pos, p.totale)
  return (
    <a href={`#/classifica/profilo/${p.profilo_id}`} class={`vetro riga ${io ? 'io' : ''}`} style={{ padding: '10px 14px' }}>
      <span class="posizione-mossa">
        <span class="posizione">{pos}</span>
        {mossa > 0 ? <span class="mossa su" aria-label="salito">▲</span> : mossa < 0 ? <span class="mossa giu" aria-label="sceso">▼</span> : <span class="mossa" aria-hidden="true">–</span>}
      </span>
      <Avatar url={p.urlAvatar} nome={p.nome} lato={38} colore={m ?? 'var(--vetro-pieno)'} bordo={m} />
      <div class="cresce">
        <div class="taglia" style={{ fontWeight: 600 }}>{io ? `${p.nome} (tu)` : p.nome}</div>
        <div class="piccolo tenue">{p.uscite === 0 ? 'Nessuna cattura' : p.uscite === 1 ? '1 cattura' : `${p.uscite} catture`}</div>
      </div>
      <span class="numero-grande">{p.totale}</span>
    </a>
  )
}

/** Il pesce più grande del periodo: peso vero, o stimato dalla misura con la scheda della specie. */
function CartaRecord({ r }: { r: RecordPeso }) {
  const c = r.cattura
  return (
    <a class="vetro riga" href={`#/classifica/cattura/${c.id}`}
      style={{ padding: '14px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>
      <Icona nome="coppa" dimensione={28} />
      <div class="cresce">
        <div class="piccolo" style={{ fontWeight: 600 }}>Pesce più grande</div>
        <div style={{ fontWeight: 600, fontSize: '17px' }}>{c.nome} · {nomeSpecie(c.specieId, c.specieLibera)}</div>
        <div class="piccolo">
          {r.stimato ? `circa ${testoPeso(r.kg)} (stima da ${formato.numero(c.lunghezzaCm ?? 0)} cm)` : pesoScritto(r.kg)} · {formato.giorno(c.dataOra)}
        </div>
      </div>
      <Icona nome="avanti" dimensione={20} />
    </a>
  )
}

function CartaCattura({ c, reazioni, commenti, nuovi, nuova, evidenziata }: {
  c: CatturaGruppo; reazioni?: Map<string, string>; commenti: number; nuovi: boolean; nuova: boolean; evidenziata?: 'rosso' | 'blu'
}) {
  const r = riassuntoReazioni(reazioni)
  const specie = nomeSpecie(c.specieId, c.specieLibera)
  const dettagli = [
    `${formato.giorno(c.dataOra)} ${formato.ora(c.dataOra)}`,
    c.lunghezzaCm ? `${formato.numero(c.lunghezzaCm)} cm` : null,
    c.pesoKg != null ? pesoScritto(c.pesoKg) : null,
    c.rilasciati <= 0 ? null : c.rilasciati >= c.numero ? (c.numero > 1 ? 'rilasciati' : 'rilasciato') : `${c.rilasciati} rilasciati`,
  ].filter(Boolean).join(' · ')
  return (
    <a class={`vetro ${evidenziata ? `evidenziata ${evidenziata === 'blu' ? 'blu' : ''}` : ''}`} id={`cattura-${c.id}`} href={`#/classifica/cattura/${c.id}`}>
      {c.fotoPath && <FotoCattura c={c} class="foto-cattura" alt={specie} loading="lazy" />}
      <div class="riga" style={{ padding: '14px' }}>
        <Avatar url={c.urlAvatar} nome={c.nome} lato={36} />
        <div class="cresce">
          <div style={{ fontWeight: 600 }}>{c.nome} · {c.numero > 1 ? `${c.numero} × ` : ''}{specie}{nuova && <span class="pallino blu" aria-label="cattura nuova" />}</div>
          <div class="piccolo tenue">{dettagli}</div>
        </div>
        {c.lat != null && <span style={{ color: 'var(--verde)' }}><Icona nome="posto" dimensione={18} /></span>}
        <span class="tenue"><Icona nome="avanti" dimensione={20} /></span>
      </div>
      {(r.length > 0 || commenti > 0) && (
        <div class="riga social-riga">
          {r.map(([e, n]) => <span key={e} class="reazione-chip">{e} {n}</span>)}
          <span class="cresce" />
          {commenti > 0 && <span class="riga commenti-conto" style={{ gap: '4px' }}>💬 {commenti}</span>}
          {nuovi && <span class="pallino" aria-label="novità" />}
        </div>
      )}
    </a>
  )
}

function Invito({ gruppo, onChiudi }: { gruppo: Gruppo; onChiudi: () => void }) {
  const [copiato, setCopiato] = useState(false)
  const testo = `Entra nel gruppo "${gruppo.nome}" su Hook Gang: apri la scheda Classifica e scrivi il codice ${gruppo.codice_invito}`
  const condividi = async () => {
    if (navigator.share) {
      try { await navigator.share({ text: `${testo}\n${location.origin}${location.pathname}` }) } catch { /* annullato */ }
    } else {
      await navigator.clipboard?.writeText(testo)
      setCopiato(true)
    }
  }
  return (
    <div class="dialogo-fondo" onClick={onChiudi}>
      <div class="dialogo colonna" onClick={(e) => e.stopPropagation()}>
        <b style={{ fontSize: '20px' }}>Invita amici</b>
        <span class="tenue centro">Codice del gruppo</span>
        <div class="codice-invito" onClick={() => { navigator.clipboard?.writeText(gruppo.codice_invito); setCopiato(true) }}>{gruppo.codice_invito}</div>
        <span class="piccolo tenue centro">{copiato ? 'Copiato' : "Chi ha il codice entra nel gruppo e vede classifica, catture e foto condivise. Tocca il codice per copiarlo."}</span>
        <button class="bottone" onClick={condividi}><Icona nome="condividi" /> Condividi</button>
        <button class="bottone testo" onClick={onChiudi}>Chiudi</button>
      </div>
    </div>
  )
}
