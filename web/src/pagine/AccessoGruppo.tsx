import { useState } from 'preact/hooks'
import { creaGruppo, entraNelGruppo, esci, inviaCodice, salvaNome, verificaCodice, type Gruppo } from '../dati/gruppo'
import { messaggio } from '../dati/supabase'
import { Avviso, Icona } from '../ui'

// Accesso con il codice via email, nome, gruppo e invito (come AccessoGruppo.kt).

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

export function Accesso() {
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

export function SceltaNome({ aggiorna }: { aggiorna: () => Promise<void> }) {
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

export function SceltaGruppo({ nome, aggiorna }: { nome: string; aggiorna: () => Promise<void> }) {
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

export function Invito({ gruppo, onChiudi }: { gruppo: Gruppo; onChiudi: () => void }) {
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
