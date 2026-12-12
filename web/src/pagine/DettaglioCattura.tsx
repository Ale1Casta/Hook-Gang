import { useEffect, useState } from 'preact/hooks'
import { nomeSpecie, specieDa } from '../dati/catalogo'
import { eliminaCattura, mieCatture, privatiDi } from '../dati/catture'
import { type CatturaGruppo, type StatoGruppo } from '../dati/gruppo'
import { catturaInMemoria, segnaCattureViste, sincronizzaGruppo } from '../dati/copiaGruppo'
import { messaggio } from '../dati/supabase'
import { AnteprimaPunto } from '../mappa'
import { Etichetta } from './Catalogo'
import { Avviso, FotoCattura, Giro, Icona, formato } from '../ui'
import { pesoScritto, stimaTesto } from '../dati/peso'
import { Commenti } from './Commenti'
import { VisoreFoto } from './VisoreFoto'

/** Una cattura del gruppo, con tutto quello che l'autore ha scelto di condividere. */
/** [diario]: aperta dal proprio diario, con il layout di DettaglioCatturaScreen; altrimenti come DettaglioCatturaGruppoScreen. */
export function DettaglioCattura({ stato, id, diario = false }: { stato: StatoGruppo; id?: string; diario?: boolean }) {
  const [c, setC] = useState<CatturaGruppo | undefined>(catturaInMemoria(id))
  const [errore, setErrore] = useState<string | null>(null)

  useEffect(() => {
    // Aperta da un link o dopo aver ricaricato la pagina: la cerca nella copia delle catture del gruppo
    // (che scarica solo le novità), oppure tra le proprie con luogo e note.
    if (c || !id || stato.tipo !== 'nelGruppo') return
    ;(diario ? mieCatture(stato.gruppo.id) : sincronizzaGruppo(stato.io, stato.gruppo.id))
      .then((l) => setC(l.find((x) => x.id === id)))
      .catch((e) => setErrore(messaggio(e)))
  }, [id, stato.tipo])
  // Aperta: se era una cattura nuova di un amico, il pallino blu si spegne.
  useEffect(() => { if (c) segnaCattureViste([c.id]) }, [c?.id])

  const [conferma, setConferma] = useState(false)
  const [fotoIntera, setFotoIntera] = useState(false)
  const mia = !!c && stato.tipo === 'nelGruppo' && c.profiloId === stato.io
  const privati = c && mia ? privatiDi(c.id) : {}
  const elimina = async () => {
    if (!c || stato.tipo !== 'nelGruppo') return
    try {
      await eliminaCattura(c.id, stato.gruppo.id)
      history.back()
    } catch (e) {
      setErrore(messaggio(e))
      setConferma(false)
    }
  }
  const specie = specieDa(c?.specieId)
  const nome = c ? nomeSpecie(c.specieId, c.specieLibera, c.numero) : 'Cattura'
  const vuota = c?.numero === 0

  return (
    <main class="pagina">
      <header class="testata">
        <button class="tondo" aria-label="Indietro" onClick={() => history.length > 1 ? history.back() : (location.hash = diario ? '#/diario' : '#/classifica')}>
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
            {c.fotoPath && (
              <button class="apri-foto" aria-label="Ingrandisci la foto" onClick={() => setFotoIntera(true)}>
                <FotoCattura c={c} class="foto-cattura" alt="Foto della cattura" />
              </button>
            )}
            <div class="scheda colonna" style={{ gap: '6px' }}>
              <div class="riga">
                <div class="cresce">
                  <div style={{ fontSize: '28px', fontWeight: 650 }}>{nome}</div>
                  {specie?.scientifico && <div class="tenue" style={{ fontStyle: 'italic', fontSize: '17px' }}>{specie.scientifico}</div>}
                </div>
                {!vuota && <div style={{ fontSize: '28px', fontWeight: 650, color: 'var(--verde)' }}>× {c.numero}</div>}
              </div>
              {((!specie && !vuota) || c.rilasciati > 0) && (
                <div class="riga" style={{ gap: '6px' }}>
                  {diario && !specie && !vuota && <Etichetta testo="Da schedare" />}
                  {c.rilasciati > 0 && <Etichetta testo={!diario && c.rilasciati < c.numero ? `${c.rilasciati} rilasciati` : 'Rilasciati'} stagione />}
                </div>
              )}
            </div>
          </div>

          {specie?.misuraMinimaCm && c.lunghezzaCm && c.lunghezzaCm < specie.misuraMinimaCm && (
            <Avviso testo={`Sotto misura: per ${specie.nome.toLowerCase()} la minima è ${specie.misuraMinimaCm} cm. Va liberato subito.`} />
          )}

          <div class="vetro scheda">
            {(diario ? [
              ['Data', `${formato.giornoLungo(c.dataOra)}, ${formato.ora(c.dataOra)}`],
              privati.luogo ? ['Luogo', privati.luogo] : null,
              c.lat != null && c.lon != null ? ['Posizione', `${c.lat.toFixed(5)}, ${c.lon.toFixed(5)}`] : null,
              c.lunghezzaCm != null ? ['Lunghezza', `${formato.numero(c.lunghezzaCm)} cm`] : null,
              c.numero > 0 && (c.pesoKg != null || stimaTesto(specie, c.lunghezzaCm, c.numero)) ? [c.numero > 1 ? 'Peso totale' : 'Peso', c.pesoKg != null ? pesoScritto(c.pesoKg) : stimaTesto(specie, c.lunghezzaCm, c.numero)!] : null,
              c.tecnica ? ['Tecnica', c.tecnica] : null,
              c.esca ? ['Esca', c.esca] : null,
              privati.note ? ['Note', privati.note] : null,
              ['Condivisione', `${c.fotoCondivisa ? 'foto condivisa' : 'foto privata'}, ${c.posizioneCondivisa ? 'posizione condivisa' : 'posizione privata'}`],
            ] : [
              ['Pescatore', c.nome],
              ['Data', `${formato.giornoLungo(c.dataOra)}, ${formato.ora(c.dataOra)}`],
              c.lunghezzaCm != null ? ['Lunghezza', `${formato.numero(c.lunghezzaCm)} cm`] : null,
              c.numero > 0 && (c.pesoKg != null || stimaTesto(specie, c.lunghezzaCm, c.numero)) ? [c.numero > 1 ? 'Peso totale' : 'Peso', c.pesoKg != null ? pesoScritto(c.pesoKg) : stimaTesto(specie, c.lunghezzaCm, c.numero)!] : null,
              c.tecnica ? ['Tecnica', c.tecnica] : null,
              c.esca ? ['Esca', c.esca] : null,
            ]).filter((x): x is string[] => !!x).map(([e, v], i) => (
              <div key={e}>
                {i > 0 && <hr class="divisore" />}
                <Voce etichetta={e} valore={v} />
              </div>
            ))}
          </div>

          {c.lat != null && c.lon != null ? (
            <>
              <AnteprimaPunto lat={c.lat} lon={c.lon} titolo={diario ? privati.luogo ?? nome : `${nome} · ${c.nome}`} />
              {c.meteo ? <Condizioni m={c.meteo} /> : diario && <p class="piccolo tenue">Il meteo verrà allegato appena c'è connessione.</p>}
            </>
          ) : diario ? (
            <p class="piccolo tenue">Senza posizione il meteo non viene allegato.</p>
          ) : (
            <p class="piccolo tenue riga"><Icona nome="posto" dimensione={18} /> {c.nome} non ha condiviso la posizione di questa cattura.</p>
          )}
          {specie && <a class="chip" style={{ alignSelf: 'flex-start', textDecoration: 'none', color: 'inherit' }} href={`#/${diario ? 'diario' : 'classifica'}/specie/${specie.id}`}>Scheda specie</a>}
          {!vuota && stato.tipo === 'nelGruppo' && <Commenti catturaId={c.id} io={stato.io} autore={c.profiloId} />}
        </div>
      )}
      {fotoIntera && c?.fotoPath && <VisoreFoto c={c} onChiudi={() => setFotoIntera(false)} />}
      {conferma && c && (
        <div class="dialogo-fondo" onClick={() => setConferma(false)}>
          <div class="dialogo colonna" onClick={(e) => e.stopPropagation()}>
            <b style={{ fontSize: '18px' }}>{vuota ? "Eliminare l'uscita?" : 'Eliminare la cattura?'}</b>
            <span class="tenue">{vuota
              ? `Uscita senza catture del ${new Date(c.dataOra).toLocaleDateString('it-IT')}. Non si può annullare.`
              : `${nome} × ${c.numero} del ${new Date(c.dataOra).toLocaleDateString('it-IT')}. Anche la foto verrà cancellata. Non si può annullare.`}</span>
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
      <div style={{ fontSize: '17px' }}>{valore}</div>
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
