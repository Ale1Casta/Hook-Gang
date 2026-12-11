import { condizioni } from '../dati/diario'
import type { CatturaGruppo } from '../dati/gruppo'

const virgola = (v: number) => v.toLocaleString('it-IT', { maximumFractionDigits: 1, minimumFractionDigits: 1 })

/** Con quali condizioni si pesca meglio: pesci per uscita (giorno di pesca), uscite a vuoto comprese. */
export function CondizioniDiario({ catture }: { catture: CatturaGruppo[] }) {
  const c = condizioni(catture)
  if (c.conMeteo === 0) {
    return (
      <div class="vetro scheda colonna" style={{ gap: '6px', marginTop: '8px' }}>
        <b>Ancora nessun meteo</b>
        <span class="tenue">Il meteo si salva da solo con le catture che hanno la posizione. Dopo qualche uscita qui vedi con quale mare, vento e luna prendi di più.</span>
      </div>
    )
  }
  return (
    <div class="colonna" style={{ gap: '10px', paddingTop: '8px' }}>
      <p class="tenue" style={{ margin: '0 2px' }}>
        {c.uscite === 1 ? '1 uscita' : `${c.uscite} uscite`}{c.aVuoto ? ` (${c.aVuoto} a vuoto)` : ''}, {c.conMeteo} con il meteo · pesci per uscita
      </p>
      {c.conMeteo < 5 && (
        <div class="avviso-scheda" style={{ background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)', padding: '10px 14px', borderRadius: '14px' }}>
          <span class="piccolo">Con poche uscite i numeri dicono ancora poco: diventano affidabili man mano che registri, anche le uscite a vuoto.</span>
        </div>
      )}
      {c.sezioni.map((s) => {
        const max = Math.max(...s.voci.map((v) => v.valore))
        // La migliore si evidenzia solo se ha almeno due uscite dietro.
        const migliore = s.voci.find((v) => v.valore === max && (s.misura === 'quota' || v.uscite >= 2))
        return (
          <div key={s.titolo} class="vetro scheda colonna" style={{ gap: '8px' }}>
            <div class="riga">
              <b class="cresce">{s.titolo}</b>
              {s.misura === 'quota' && <span class="piccolo tenue">quota dei pesci</span>}
            </div>
            {s.voci.map((v) => (
              <div key={v.etichetta} class="riga condizione" style={{ gap: '10px' }}>
                <span class="piccolo" style={{ width: '112px', flex: 'none', fontWeight: v === migliore ? 700 : 400 }}>{v.etichetta}</span>
                <div class="cresce barra-fondo">
                  <div class="barra-piena" style={{ width: `${max ? Math.max(4, (v.valore / max) * 100) : 0}%`, opacity: v === migliore ? 1 : 0.45 }} />
                </div>
                <span class="piccolo" style={{ width: '44px', textAlign: 'right', fontWeight: v === migliore ? 700 : 400 }}>
                  {s.misura === 'quota' ? `${Math.round(v.valore * 100)}%` : virgola(v.valore)}
                </span>
              </div>
            ))}
            {s.misura === 'media' && (
              <span class="piccolo tenue">{s.voci.map((v) => `${v.etichetta.toLowerCase()} ${v.uscite === 1 ? '1 uscita' : `${v.uscite} uscite`}`).join(' · ')}</span>
            )}
          </div>
        )
      })}
    </div>
  )
}
