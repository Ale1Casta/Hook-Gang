import { avvisoProtetta, type Specie } from '../dati/catalogo'
import type { Bozza } from '../dati/catture'
import { testoPeso } from '../dati/peso'
import { Avviso } from '../ui'
import { Titolo, type Cambia } from './CampiCattura'

// Il fondo del modulo della cattura: dettagli e condivisione col gruppo (come DettagliCattura.kt).

const TECNICHE_COMUNI = ['Bolentino', 'Bolognese', 'Surfcasting', 'Spinning', 'Light rockfishing']
const ESCHE_COMUNI = ['Coreano', 'Gamberetto', 'Calamaro', 'Sarda', 'Artificiale']

/** Misura, peso, tecnica, esca, rilascio e note, con gli avvisi di misura minima, limite e specie protette. */
export function Dettagli({ b, cambia, senza, specie, pesoTesto, setPesoTesto, stima, limite }: {
  b: Bozza; cambia: Cambia; senza: boolean; specie: Specie | undefined
  pesoTesto: string; setPesoTesto: (t: string) => void; stima: number | null; limite: string | null
}) {
  return (
    <section class="colonna" style={{ gap: '12px' }}>
      <Titolo testo="Dettagli (facoltativi)" />
      {!senza && <label>
        <span class="etichetta">Lunghezza del pesce più piccolo (cm)</span>
        <input class="campo" type="number" inputMode="decimal" min="0" step="0.5" value={b.lunghezzaCm ?? ''}
          onInput={(e) => { const v = parseFloat(e.currentTarget.value.replace(',', '.')); cambia({ lunghezzaCm: isNaN(v) || v <= 0 ? null : v }) }} />
        {specie?.misuraMinimaCm && <span class="piccolo tenue" style={{ margin: '4px 4px 0', display: 'block' }}>Misura minima: {specie.misuraMinimaCm} cm</span>}
      </label>}
      {specie?.misuraMinimaCm && b.lunghezzaCm && b.lunghezzaCm < specie.misuraMinimaCm && (
        <Avviso testo={`Sotto misura: per ${specie.nome.toLowerCase()} la minima è ${specie.misuraMinimaCm} cm. Va liberato subito.`} />
      )}
      {!senza && <label>
        <span class="etichetta">{b.numero > 1 ? 'Peso totale (kg)' : 'Peso (kg)'}</span>
        <input class="campo" type="text" inputMode="decimal" value={pesoTesto}
          onInput={(e) => {
            const t = e.currentTarget.value.replace(/[^0-9.,]/g, '').slice(0, 6)
            setPesoTesto(t)
            const v = parseFloat(t.replace(',', '.'))
            cambia({ pesoKg: isNaN(v) || v <= 0 ? null : v })
          }} />
        {stima != null && <span class="piccolo tenue" style={{ margin: '4px 4px 0', display: 'block' }}>
          {b.numero > 1 ? `Stima dalla misura: almeno ${testoPeso(stima * b.numero)} in tutto` : `Stima dalla misura: circa ${testoPeso(stima)}`}
        </span>}
      </label>}
      {limite && <Avviso testo={limite} />}
      <CampoConProposte etichetta="Tecnica" valore={b.tecnica} proposte={specie?.tecniche ?? TECNICHE_COMUNI} onCambia={(t) => cambia({ tecnica: t })} />
      <CampoConProposte etichetta="Esca" valore={b.esca} proposte={specie?.esche ?? ESCHE_COMUNI} onCambia={(t) => cambia({ esca: t })} />
      {!senza && <label class="interruttore" style={{ justifyContent: 'space-between' }}>
        <div>
          <div>Rilasciati</div>
          <div class="piccolo tenue">Contano comunque in classifica</div>
        </div>
        <input type="checkbox" checked={b.rilasciati} onChange={(e) => cambia({ rilasciati: e.currentTarget.checked })} />
      </label>}
      {!senza && avvisoProtetta(specie, b.rilasciati) && <Avviso testo={avvisoProtetta(specie, b.rilasciati)!} />}
      <label>
        <span class="etichetta">Note</span>
        <textarea class="campo" value={b.note} onInput={(e) => cambia({ note: e.currentTarget.value })} />
      </label>
    </section>
  )
}

/** Cosa vede il gruppo: foto e posizione. */
export function Condivisione({ b, cambia, senza, sconosciuta, anteprima }: { b: Bozza; cambia: Cambia; senza: boolean; sconosciuta: boolean; anteprima: string | undefined }) {
  return (
    <section class="colonna" style={{ gap: '4px' }}>
      <Titolo testo="Condivisione con il gruppo" />
      <span class="piccolo tenue">{senza
        ? "Al gruppo arrivano data, tecnica ed esca: conta nei tuoi giorni di pesca, non in classifica né in bacheca. Con la posizione condivisa anche il punto e il meteo. Luogo e note restano privati."
        : "Al gruppo arrivano specie, numero, misura, peso, data, tecnica ed esca. Con la posizione condivisa anche il punto e il meteo. Luogo e note restano sempre privati. Tutto il resto ha comunque una copia privata sul server."}</span>
      {!senza && <label class="interruttore" style={{ justifyContent: 'space-between' }}>
        <div><div>Condividi foto</div>{sconosciuta ? <div class="piccolo tenue">Sempre condivisa per una specie sconosciuta</div> : !anteprima && <div class="piccolo tenue">Nessuna foto</div>}</div>
        <input type="checkbox" disabled={!anteprima || sconosciuta} checked={(b.fotoCondivisa || sconosciuta) && !!anteprima} onChange={(e) => cambia({ fotoCondivisa: e.currentTarget.checked })} />
      </label>}
      <label class="interruttore" style={{ justifyContent: 'space-between' }}>
        <div><div>Condividi posizione</div>{b.lat == null && <div class="piccolo tenue">Nessuna posizione</div>}</div>
        <input type="checkbox" disabled={b.lat == null} checked={b.posizioneCondivisa && b.lat != null} onChange={(e) => cambia({ posizioneCondivisa: e.currentTarget.checked })} />
      </label>
    </section>
  )
}

function CampoConProposte({ etichetta, valore, proposte, onCambia }: { etichetta: string; valore: string; proposte: string[]; onCambia: (v: string) => void }) {
  return (
    <div class="colonna" style={{ gap: '6px' }}>
      <label>
        <span class="etichetta">{etichetta}</span>
        <input class="campo" value={valore} onInput={(e) => onCambia(e.currentTarget.value)} />
      </label>
      <div class="riga" style={{ gap: '8px', flexWrap: 'wrap' }}>
        {proposte.map((p) => {
          const scelta = valore.toLowerCase() === p.toLowerCase()
          return <button key={p} class={`chip ${scelta ? 'scelto' : ''}`} onClick={() => onCambia(scelta ? '' : p)}>{p}</button>
        })}
      </div>
    </div>
  )
}
