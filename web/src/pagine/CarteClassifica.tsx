import { useEffect, useRef, useState } from 'preact/hooks'
import { MESI, inCorso, posizioneIn, sposta, titolo, type Numeri, type Selezione } from '../dati/statistiche'
import { riassuntoReazioni } from '../dati/social'
import { nomeSpecie } from '../dati/catalogo'
import { posizione, type CatturaGruppo, type Posto } from '../dati/gruppo'
import { pesoScritto, testoPeso, type Record as RecordPeso } from '../dati/peso'
import { Avatar, FotoCattura, Icona, formato } from '../ui'

// I pezzi della Classifica: podio, righe e carte, frecce del periodo, avvisi delle novità, riepilogo e numeri (come CarteClassifica.kt).

const MEDAGLIE = ['var(--oro)', 'var(--argento)', 'var(--bronzo)']
const medaglia = (pos: number, totale: number) => (totale > 0 && pos <= 3 ? MEDAGLIE[pos - 1] : undefined)

type Colore = 'rosso' | 'blu' | null
const Pallino = ({ colore }: { colore: Colore }) =>
  colore ? <i class={`pallino ${colore === 'blu' ? 'blu' : ''}`} aria-label={colore === 'blu' ? 'catture nuove' : 'novità'} /> : null

/**
 * "‹ Novembre 2026 ›": si va indietro fino a quando si vuole, avanti fino al periodo in corso.
 * Il pallino su una freccia dice che da quella parte c'è una cattura con commenti o reazioni nuovi
 * (rosso) o una cattura nuova di un amico (blu).
 */
export function Navigatore({ sel, onCambia, prima, dopo }: { sel: Selezione; onCambia: (s: Selezione) => void; prima: Colore; dopo: Colore }) {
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
export function AvvisoNovita({ c, altre, onVai, blu = false }: { c: CatturaGruppo; altre: number; onVai: () => void; blu?: boolean }) {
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
export function CartaRiepilogo({ sel, posti, io, specie, onApri }: { sel: Selezione; posti: Posto[]; io: string; specie: number; onApri: () => void }) {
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

export function SezioneNumeri({ n }: { n: Numeri }) {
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

export function Podio({ primi, io, periodo }: { primi: Posto[]; io: string; periodo: string }) {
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

export function RigaClassifica({ pos, p, io, mossa }: { pos: number; p: Posto; io: boolean; mossa: number }) {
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
export function CartaRecord({ r }: { r: RecordPeso }) {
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

export function CartaCattura({ c, reazioni, commenti, nuovi, nuova, evidenziata }: {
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
