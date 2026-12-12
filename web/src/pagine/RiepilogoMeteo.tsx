import { statoMarea, tendenzaPressione, type OraMeteo, type PrevisioneMeteo } from '../dati/meteo'
import {
  mareAgitato, sullaCosta, TESTO_COSTA, tipoCosta, titoloEpisodio, type Episodio, type Precedenti,
} from '../dati/condizioni'
import { emojiTempo, descrizioneTempo, pioggiaTesto } from '../dati/tempo'
import { Icona, formato } from '../ui'

// Il riepilogo dell'ora scelta, gli avvisi del Meteo e i formati dei numeri (come RiepilogoMeteo.kt).

export const sezione = (s: string) => s[0].toUpperCase() + s.slice(1)
export const n0 = (v: number) => v.toLocaleString('it-IT', { maximumFractionDigits: 0 })
export const n1 = (v: number) => v.toLocaleString('it-IT', { minimumFractionDigits: 1, maximumFractionDigits: 1 })
export const segno = (v: number) => `${v > 0 ? '+' : ''}${v.toLocaleString('it-IT', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`

/** Direzione di provenienza del vento in otto settori, con il nome tradizionale. */
export function nomeVento(gradi: number): string {
  const nomi = ['N · Tramontana', 'NE · Grecale', 'E · Levante', 'SE · Scirocco', 'S · Ostro', 'SO · Libeccio', 'O · Ponente', 'NO · Maestrale']
  return nomi[Math.floor((((gradi % 360) + 360 + 22) % 360) / 45)]
}

const nomeGiornoLungo = new Intl.DateTimeFormat('it-IT', { weekday: 'long', day: 'numeric' })

/** "oggi alle 15", "domani alle 9", "sabato 12 alle 9". */
export function quando(tSec: number, oggi: Date): string {
  const d = new Date(tSec * 1000)
  const g0 = new Date(d); g0.setHours(0, 0, 0, 0)
  const giorni = Math.round((g0.getTime() - oggi.getTime()) / 86400000)
  const giorno = giorni === 0 ? 'oggi' : giorni === 1 ? 'domani' : nomeGiornoLungo.format(d)
  return `${giorno} alle ${d.getHours()}`
}

export function AvvisoForte({ e, oggi }: { e: Episodio; oggi: Date }) {
  const forteForte = mareAgitato(e) || (e.ventoMax ?? 0) >= 28
  const fine = quando(e.a + 3600, oggi)
  const inizio = quando(e.da, oggi)
  const [giornoDa, oraDa] = inizio.split(' alle ')
  const [giornoA, oraA] = fine.split(' alle ')
  const periodo = e.inCorso && e.oltre ? 'In corso, per tutti i giorni della previsione'
    : e.inCorso ? `In corso, fino a ${fine}`
      : e.oltre ? `Da ${inizio} in poi`
        : giornoDa === giornoA ? `${sezione(giornoDa)} dalle ${oraDa} alle ${oraA}`
          : `Da ${inizio} a ${fine}`
  const valori = [e.ondeMax != null ? `onde fino a ${n1(e.ondeMax)} m` : null,
    e.ventoMax != null ? `vento fino a ${n0(e.ventoMax)} kn${e.raffiche != null ? ` (raffiche ${n0(e.raffiche)})` : ''}` : null].filter(Boolean).join(' · ')
  return (
    <div class={`avviso-scheda ${forteForte ? 'regole' : 'attenzione'}`}>
      <strong>{titoloEpisodio(e)}</strong>
      <span>{periodo}</span>
      {valori && <span style={{ fontSize: '13px' }}>{sezione(valori)}</span>}
    </div>
  )
}

export function GiorniPrima({ c, oggi }: { c: Precedenti; oggi: boolean }) {
  const parti = [c.pioggiaMm != null ? (c.pioggiaMm < 0.5 ? 'niente pioggia' : `pioggia ${n0(c.pioggiaMm)} mm`) : null,
    c.ondeMax != null ? `onde fino a ${n1(c.ondeMax)} m` : null, c.ventoMax != null ? `vento fino a ${n0(c.ventoMax)} kn` : null]
  return (
    <div class="vetro scheda colonna" style={{ gap: '4px' }}>
      <span style={{ fontWeight: 500, fontSize: '15px' }}>{oggi ? 'Ultimi 3 giorni' : 'Nei 3 giorni prima'}</span>
      <span>{sezione(parti.filter(Boolean).join(' · '))}</span>
      <span class="piccolo" style={{ color: c.torbida ? 'var(--arancio)' : 'var(--testo-2)' }}>
        {c.torbida ? 'Acqua probabilmente torbida sottocosta: meglio esche visibili o odorose' : 'Acqua probabilmente limpida'}
      </span>
    </div>
  )
}

export function Riepilogo({ p, o, adesso }: { p: PrevisioneMeteo; o: OraMeteo; adesso: boolean }) {
  const ms = o.t * 1000
  const tendenza = tendenzaPressione(p, o.t)
  const marea = statoMarea(p, o.t)
  return (
    <div class="vetro scheda colonna" style={{ gap: '12px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>
      <span style={{ fontWeight: 500 }}>{adesso ? 'Adesso' : `${formato.giornoLungo(ms)}, ${formato.ora(ms)}`}</span>
      {/* Tipo di tempo: riga sempre presente, così la scheda non cambia altezza. */}
      <div class="riga">
        <span style={{ fontSize: '30px', width: '36px', textAlign: 'center', lineHeight: 1 }} aria-hidden="true">{emojiTempo(o.codiceTempo, o.diGiorno ?? true) ?? '—'}</span>
        <div>
          <div style={{ fontSize: '17px', fontWeight: 600 }}>{descrizioneTempo(o.codiceTempo) ?? '—'}</div>
          <div>{pioggiaTesto(o) ?? 'Pioggia: —'}</div>
        </div>
      </div>
      <div class="riga">
        {/* La freccia indica dove va il vento: direzione di provenienza + 180°. */}
        <svg viewBox="0 0 24 24" width="36" height="36" style={{ transform: `rotate(${((o.direzioneVento ?? 0) + 180) % 360}deg)` }} aria-hidden="true">
          <path d="M12 2L4.5 20.3l.7.7L12 18l6.8 3l.7-.7z" fill="currentColor" />
        </svg>
        <div>
          <div style={{ fontSize: '28px', fontWeight: 650 }}>{o.ventoKn != null ? `${n0(o.ventoKn)} nodi` : '—'}</div>
          <div>{[o.direzioneVento != null ? nomeVento(o.direzioneVento) : null, o.raffiche != null ? `raffiche ${n0(o.raffiche)}` : null].filter(Boolean).join(' · ')}</div>
          {/* Vicino alla costa: il vento arriva da terra o dal mare? Riga sempre presente. */}
          {sullaCosta(p.mare) && <div>{(() => { const t = tipoCosta(p.mare, o.direzioneVento); return t ? TESTO_COSTA[t] : '—' })()}</div>}
        </div>
      </div>
      <div class="riga" style={{ alignItems: 'flex-start' }}>
        <Valore etichetta="Onde" valore={o.onde != null ? `${n1(o.onde)} m${o.periodoOnde != null ? ` · ${n0(o.periodoOnde)} s` : ''}` : null} />
        <Valore etichetta="Acqua" valore={o.tempAcqua != null ? `${n1(o.tempAcqua)} °C` : null} />
      </div>
      <div class="riga" style={{ alignItems: 'flex-start' }}>
        <Valore etichetta="Pressione" valore={o.pressione != null ? `${n0(o.pressione)} hPa${tendenza != null ? ` (${tendenza >= 0 ? '+' : ''}${n1(tendenza)} in 3 h)` : ''}` : null} />
        <Valore etichetta="Aria" valore={o.tempAria != null ? `${n0(o.tempAria)} °C` : null} />
      </div>
      {marea && <Valore etichetta="Marea" valore={`${marea.crescente ? 'Crescente' : 'Calante'}: ${marea.prossima.tipo === 'ALTA' ? 'alta' : 'bassa'} alle ${formato.ora(marea.prossima.t * 1000)}`} />}
    </div>
  )
}

function Valore({ etichetta, valore }: { etichetta: string; valore: string | null }) {
  return (
    <div class="cresce">
      <div style={{ fontSize: '13px', fontWeight: 500 }}>{etichetta}</div>
      <div style={{ fontSize: '17px', fontWeight: 600 }}>{valore ?? '—'}</div>
    </div>
  )
}

export function Avviso({ testo, pulsante, onClick }: { testo: string; pulsante?: string; onClick?: () => void }) {
  return (
    <div class="vetro scheda colonna centro" style={{ alignItems: 'center', padding: '20px' }}>
      <span style={{ color: 'var(--verde)' }}><Icona nome="vento" dimensione={40} /></span>
      <span>{testo}</span>
      {pulsante && <button class="bottone" style={{ width: 'auto', padding: '0 24px' }} onClick={onClick}>{pulsante}</button>}
    </div>
  )
}
