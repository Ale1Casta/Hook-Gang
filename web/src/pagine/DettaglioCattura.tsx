import { useEffect, useState } from 'preact/hooks'
import { nomeSpecie, specieDa } from '../dati/catalogo'
import { eliminaCattura, privatiDi } from '../dati/catture'
import { bacheca, type CatturaGruppo, type StatoGruppo } from '../dati/gruppo'
import { messaggio } from '../dati/supabase'
import { AnteprimaPunto } from '../mappa'
import { Avviso, Giro, Icona, formato } from '../ui'
import { memoriaCatture } from './Classifica'

/** Una cattura del gruppo, con tutto quello che l'autore ha scelto di condividere. */
export function DettaglioCattura({ stato, id }: { stato: StatoGruppo; id?: string }) {
  const [c, setC] = useState<CatturaGruppo | undefined>(id ? memoriaCatture.get(id) : undefined)
  const [errore, setErrore] = useState<string | null>(null)

  useEffect(() => {
    // Aperta da un link o dopo aver ricaricato la pagina: rilegge le ultime catture.
    if (c || !id || stato.tipo !== 'nelGruppo') return
    bacheca(stato.gruppo.id, 100)
      .then((l) => { l.forEach((x) => memoriaCatture.set(x.id, x)); setC(memoriaCatture.get(id)) })
      .catch((e) => setErrore(messaggio(e)))
  }, [id, stato.tipo])

  const [conferma, setConferma] = useState(false)
  const mia = !!c && stato.tipo === 'nelGruppo' && c.profiloId === stato.io
  const privati = c && mia ? privatiDi(c.id) : {}
  const elimina = async () => {
    if (!c || stato.tipo !== 'nelGruppo') return
    try {
      await eliminaCattura(c.id, stato.gruppo.id)
      memoriaCatture.delete(c.id)
      history.back()
    } catch (e) {
      setErrore(messaggio(e))
      setConferma(false)
    }
  }
  const specie = specieDa(c?.specieId)
  const nome = c ? nomeSpecie(c.specieId, c.specieLibera) : 'Cattura'

  return (
    <main class="pagina">
      <header class="testata">
        <button class="tondo" aria-label="Indietro" onClick={() => history.length > 1 ? history.back() : (location.hash = '#/classifica')}>
          <Icona nome="indietro" />
        </button>
        <h1 style={{ fontSize: '22px' }} class="taglia">{nome}</h1>
        {mia && (
          <>
            <a class="tondo" aria-label="Modifica" href={`#/diario/modifica/${c!.id}`}><Icona nome="matita" /></a>
            <button class="tondo" aria-label="Elimina" onClick={() => setConferma(true)}><Icona nome="cestino" /></button>
          </>
        )}
      </header>
      {errore && <Avviso testo={errore} />}
      {!c && !errore && <Giro />}
      {c && (
        <div class="colonna">
          <div class="vetro" style={{ overflow: 'hidden' }}>
            {c.urlFoto && <img class="foto-cattura" src={c.urlFoto} alt={nome} />}
            <div class="scheda colonna" style={{ gap: '6px' }}>
              <div class="riga">
                <div class="cresce">
                  <div style={{ fontSize: '26px', fontWeight: 650 }}>{nome}</div>
                  {specie?.scientifico && <div class="tenue" style={{ fontStyle: 'italic' }}>{specie.scientifico}</div>}
                </div>
                <div style={{ fontSize: '26px', fontWeight: 650, color: 'var(--verde)' }}>× {c.numero}</div>
              </div>
              {c.rilasciati > 0 && (
                <div class="piccolo" style={{ color: 'var(--verde)' }}>
                  {c.rilasciati >= c.numero ? 'Rilasciati' : `${c.rilasciati} rilasciati`}
                </div>
              )}
            </div>
          </div>

          <div class="vetro scheda colonna" style={{ gap: '10px' }}>
            <Voce etichetta="Pescatore" valore={c.nome} />
            <Voce etichetta="Data" valore={`${formato.giornoLungo(c.dataOra)}, ${formato.ora(c.dataOra)}`} />
            {c.lunghezzaCm != null && <Voce etichetta="Lunghezza" valore={`${formato.numero(c.lunghezzaCm)} cm`} />}
            {c.tecnica && <Voce etichetta="Tecnica" valore={c.tecnica} />}
            {c.esca && <Voce etichetta="Esca" valore={c.esca} />}
            {privati.luogo && <Voce etichetta="Luogo (solo tuo)" valore={privati.luogo} />}
            {privati.note && <Voce etichetta="Note (solo tue)" valore={privati.note} />}
          </div>

          {c.lat != null && c.lon != null ? (
            <>
              <AnteprimaPunto lat={c.lat} lon={c.lon} titolo={`${nome} · ${c.nome}`} />
              {c.meteo && <Condizioni m={c.meteo} />}
            </>
          ) : (
            <p class="piccolo tenue riga"><Icona nome="posto" dimensione={18} /> {c.nome} non ha condiviso la posizione di questa cattura.</p>
          )}
        </div>
      )}
      {conferma && c && (
        <div class="dialogo-fondo" onClick={() => setConferma(false)}>
          <div class="dialogo colonna" onClick={(e) => e.stopPropagation()}>
            <b style={{ fontSize: '18px' }}>Eliminare la cattura?</b>
            <span class="tenue">{nome} × {c.numero} del {formato.giorno(c.dataOra)}. Sparisce anche dal gruppo, con la foto. Non si può annullare.</span>
            <button class="bottone" style={{ background: 'var(--errore)', color: 'var(--fondo)' }} onClick={elimina}><Icona nome="cestino" /> Elimina</button>
            <button class="bottone testo" onClick={() => setConferma(false)}>Annulla</button>
          </div>
        </div>
      )}
    </main>
  )
}

function Voce({ etichetta, valore }: { etichetta: string; valore: string }) {
  return (
    <div>
      <div class="piccolo tenue">{etichetta}</div>
      <div>{valore}</div>
    </div>
  )
}

const PUNTI = ['N', 'NE', 'E', 'SE', 'S', 'SO', 'O', 'NO']
const nomeFase = (f: number) =>
  f < 0.03 || f >= 0.97 ? 'Luna nuova' : f < 0.22 ? 'Luna crescente' : f < 0.28 ? 'Primo quarto' : f < 0.47 ? 'Gibbosa crescente'
    : f < 0.53 ? 'Luna piena' : f < 0.72 ? 'Gibbosa calante' : f < 0.78 ? 'Ultimo quarto' : 'Luna calante'
const n = (v: unknown, cifre = 0) => (typeof v === 'number' ? v.toLocaleString('it-IT', { maximumFractionDigits: cifre, minimumFractionDigits: cifre }) : null)

/** Condizioni meteo al momento della cattura (stesso formato dell'app Android). */
function Condizioni({ m }: { m: Record<string, any> }) {
  const righe: [string, string][] = []
  if (m.ventoKn != null) righe.push(['Vento', `${n(m.ventoKn)} nodi${m.direzioneVento != null ? ' da ' + PUNTI[Math.round(m.direzioneVento / 45) % 8] : ''}${m.raffiche != null ? `, raffiche ${n(m.raffiche)}` : ''}`])
  if (m.onde != null) righe.push(['Onde', `${n(m.onde, 1)} m${m.periodoOnde != null ? `, periodo ${n(m.periodoOnde)} s` : ''}`])
  if (m.pressione != null) righe.push(['Pressione', `${n(m.pressione)} hPa${m.tendenzaPressione != null ? ` (${m.tendenzaPressione >= 0 ? '+' : ''}${n(m.tendenzaPressione, 1)} in 3 h)` : ''}`])
  if (m.tempAcqua != null) righe.push(['Acqua', `${n(m.tempAcqua, 1)} °C`])
  if (m.tempAria != null) righe.push(['Aria', `${n(m.tempAria)} °C`])
  if (m.faseLunare != null) righe.push(['Luna', nomeFase(m.faseLunare)])
  if (m.indiceAttivita != null) righe.push(['Indice', `${m.indiceAttivita}/100`])
  if (m.mareaCrescente != null) righe.push(['Marea', m.mareaCrescente ? 'crescente' : 'calante'])
  if (righe.length === 0) return null
  return (
    <div class="vetro scheda colonna" style={{ gap: '6px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>
      <b>Condizioni al momento</b>
      {righe.map(([e, v]) => (
        <div key={e} class="riga" style={{ gap: '8px' }}><span style={{ width: '90px' }}>{e}</span><span>{v}</span></div>
      ))}
      <span class="piccolo">Fonte: {m.fonte ?? 'Open-Meteo'}</span>
    </div>
  )
}
