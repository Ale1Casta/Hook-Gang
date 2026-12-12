import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'preact/hooks'
import { livello, MALUS, momentiMigliori, TESTO_MOTIVO, type Finestra, type VoceIndice } from '../dati/indice'
import { haMare, type OraMeteo, type PrevisioneMeteo } from '../dati/meteo'
import { episodioForte, precedenti } from '../dati/condizioni'
import { emojiTempo, tempoDelGiorno } from '../dati/tempo'
import { coloreIndice, GraficoIndice, GraficoOrario, testoIndice, type Segno } from '../grafici'
import { SoleELuna } from '../orologio'
import { Icona, formato } from '../ui'
import { Avviso, AvvisoForte, GiorniPrima, Riepilogo, n0, n1, segno, sezione } from './RiepilogoMeteo'

// ------------------------------------------------------------------ pianificazione

interface Giorno { chiave: string; data: Date; ore: OraMeteo[]; indice: VoceIndice[]; massimo: number; migliori: Finestra[] }

const giornoLocale = (ms: number) => { const d = new Date(ms); return `${d.getFullYear()}-${d.getMonth()}-${d.getDate()}` }
const nomeGiornoBreve = new Intl.DateTimeFormat('it-IT', { weekday: 'short', day: 'numeric' })

export function Pianificazione({ p, indice, offline }: { p: PrevisioneMeteo; indice: VoceIndice[]; offline: boolean }) {
  const adessoSec = Date.now() / 1000
  const oggi = new Date(); oggi.setHours(0, 0, 0, 0)
  const domani = new Date(oggi); domani.setDate(oggi.getDate() + 1)
  const ieri = new Date(oggi); ieri.setDate(oggi.getDate() - 1)
  // Si possono scegliere anche i 7 giorni passati.
  const primo = new Date(oggi); primo.setDate(oggi.getDate() - 7)

  const giorni = useMemo<Giorno[]>(() => {
    const perOra = new Map(indice.map((v) => [v.t, v]))
    const mappa = new Map<string, OraMeteo[]>()
    p.ore.forEach((o) => {
      if (o.t * 1000 < primo.getTime()) return
      const k = giornoLocale(o.t * 1000)
      mappa.set(k, [...(mappa.get(k) ?? []), o])
    })
    const lista = [...mappa.entries()].map(([chiave, ore]) => {
      const ind = ore.flatMap((o) => (perOra.has(o.t) ? [perOra.get(o.t)!] : []))
      const d = new Date(ore[0].t * 1000); d.setHours(0, 0, 0, 0)
      return { chiave, data: d, ore, indice: ind, massimo: Math.max(0, ...ind.map((v) => v.valore)), migliori: momentiMigliori(ind) }
    }).filter((g) => g.ore.length >= 12)
    return [...lista.filter((g) => g.data < oggi), ...lista.filter((g) => g.data >= oggi).slice(0, 7)]
  }, [p, indice])
  // Si parte da oggi: i giorni passati sono a sinistra, da scorrere.
  const indiceOggi = Math.max(0, giorni.findIndex((gg) => gg.data.getTime() === oggi.getTime()))

  const [giornoScelto, setGiornoScelto] = useState(indiceOggi)
  useEffect(() => setGiornoScelto(indiceOggi), [p.lat, p.lon])
  const fila = useRef<HTMLDivElement>(null)
  useLayoutEffect(() => {
    const f = fila.current
    const casella = f?.children[indiceOggi] as HTMLElement | undefined
    if (f && casella) f.scrollLeft = casella.offsetLeft - f.offsetLeft - 16
  }, [p.lat, p.lon, giorni.length > 0])
  const g = giorni[Math.min(giornoScelto, giorni.length - 1)]

  const oraIniziale = (gg: Giorno) => {
    if (!gg) return 0
    if (gg.data.getTime() === oggi.getTime()) return Math.max(0, gg.ore.map((o) => o.t <= adessoSec).lastIndexOf(true))
    const m = [...gg.migliori].sort((a, b) => b.picco - a.picco)[0]
    const i = m ? gg.ore.findIndex((o) => o.t === m.da) : -1
    return i >= 0 ? i : 6
  }
  const [oraScelta, setOraScelta] = useState(() => oraIniziale(g))
  useEffect(() => setOraScelta(oraIniziale(g)), [g?.chiave, p])

  if (!g || !giorni.some((gg) => gg.data >= oggi)) return <Avviso testo="La previsione salvata è scaduta. Collegati a internet per aggiornarla." />

  const sel = Math.min(Math.max(oraScelta, 0), g.ore.length - 1)
  const o = g.ore[sel]
  const v = g.indice[sel]
  const maree = p.maree.filter((m) => g.ore[0].t <= m.t && m.t < g.ore[g.ore.length - 1].t + 3600)
  const episodio = episodioForte(p, adessoSec)
  // Pioggia e mare dei giorni prima: oggi fino ad adesso, gli altri giorni fino alla mezzanotte.
  const eOggi = g.data.getTime() === oggi.getTime()
  const prima = precedenti(p, eOggi ? Math.floor(adessoSec / 3600) * 3600 : g.ore[0].t)
  const nome = (d: Date) => d.getTime() === oggi.getTime() ? 'Oggi' : d.getTime() === domani.getTime() ? 'Domani' : d.getTime() === ieri.getTime() ? 'Ieri' : sezione(nomeGiornoBreve.format(d))

  return (
    <>
      {offline && (
        <div class="riga piccolo tenue" style={{ gap: '6px' }}>
          <Icona nome="nuvola" dimensione={16} /> Offline · dati delle {formato.ora(p.scaricata)} del {new Date(p.scaricata).toLocaleDateString('it-IT')}
        </div>
      )}

      {/* Mare mosso o vento forte in arrivo (o in corso): dipende da adesso, non dal giorno scelto. */}
      {episodio && <AvvisoForte e={episodio} oggi={oggi} />}

      {/* Giorni con il loro indice massimo, tutte le caselle uguali. */}
      <div ref={fila} style={{ display: 'flex', gap: '8px', overflowX: 'auto', margin: '0 -16px', padding: '0 16px', scrollbarWidth: 'none' }}>
        {giorni.map((gg, i) => {
          const vento = Math.max(...gg.ore.map((x) => x.ventoKn ?? -1))
          return (
            <button key={gg.chiave} class="vetro" onClick={() => setGiornoScelto(i)} style={{
              width: '78px', flex: 'none', padding: '10px 0', borderRadius: '18px', textAlign: 'center',
              background: i === giornoScelto ? 'var(--verde-tenue)' : undefined, color: i === giornoScelto ? 'var(--su-verde-tenue)' : undefined,
            }}>
              <div style={{ fontWeight: 500, fontSize: '14px' }}>{nome(gg.data)}</div>
              <div style={{ width: '36px', height: '36px', borderRadius: '50%', margin: '6px auto 4px', display: 'grid', placeItems: 'center', fontWeight: 700, fontSize: '14px', background: coloreIndice(gg.massimo), color: testoIndice(gg.massimo) }}>{gg.massimo}</div>
              <div class="piccolo tenue" style={{ fontSize: '11px', whiteSpace: 'nowrap' }}>{[emojiTempo(tempoDelGiorno(gg.ore)), vento >= 0 ? `${n0(vento)} kn` : null].filter(Boolean).join(' ')}</div>
            </button>
          )
        })}
      </div>

      <MomentiMigliori g={g} onScegli={(f) => setOraScelta(Math.max(0, g.ore.findIndex((x) => x.t === f.da)))} />

      <div class="colonna" style={{ gap: '4px' }}>
        <div class="riga">
          <span class="cresce" style={{ fontWeight: 500, fontSize: '15px' }}>Indice di attività</span>
          <span style={{ fontWeight: 600, fontSize: '15px', color: 'var(--secondario)' }}>{v ? `${formato.ora(v.t * 1000)} · ${v.valore}/100` : ''}</span>
        </div>
        <GraficoIndice voci={g.indice} selezionata={sel} onSeleziona={setOraScelta} />
        {v && v.motivi.length > 0 && <span class="piccolo tenue">{sezione(v.motivi.map((m) => TESTO_MOTIVO[m]).join(' · '))}</span>}
      </div>

      {prima && <GiorniPrima c={prima} oggi={eOggi} />}

      <Riepilogo p={p} o={o} adesso={g.data.getTime() === oggi.getTime() && o.t <= adessoSec && adessoSec - o.t < 3600} />

      <SoleELuna inizio={g.ore[0].t * 1000} lat={p.lat} lon={p.lon} selezionata={o.t * 1000} />

      {maree.length > 0 && (
        <div class="colonna" style={{ gap: '6px' }}>
          <span style={{ fontWeight: 500, fontSize: '15px' }}>Maree</span>
          <div class="riga" style={{ gap: '8px', flexWrap: 'wrap' }}>
            {maree.map((m) => (
              <button key={m.t} class="chip" onClick={() => setOraScelta(Math.max(0, g.ore.map((x) => x.t <= m.t).lastIndexOf(true)))}>
                {m.tipo === 'ALTA' ? 'Alta' : 'Bassa'} {formato.ora(m.t * 1000)} ({segno(m.livello)} m)
              </button>
            ))}
          </div>
        </div>
      )}

      <Grafici ore={g.ore} maree={maree} mare={haMare(p)} sel={sel} onSel={setOraScelta} />

      <p class="piccolo tenue" style={{ margin: '0' }}>
        L'indice segue la teoria solunare: il valore del giorno dipende dalla fase lunare (alto vicino a luna nuova e piena, basso ai quarti), le ore migliori sono quelle con luna al transito o al sorgere e tramonto, alba, tramonto e cambio di marea; pressione in calo, onde e vento tolgono punti. Non è una legge scientifica: è un aiuto per scegliere giorno e ora. I pesi si regolano nel file config/indice.json del progetto.
      </p>
      <p class="piccolo tenue" style={{ margin: '0' }}>
        Dati meteo e mare Open-Meteo. Il livello del mare include marea e pressione su una griglia di circa 8 km: va bene per scegliere l'ora, non per la navigazione.
        {!haMare(p) && ' Qui non ci sono dati marini (punto sulla terraferma): scegli un punto in mare vicino alla costa.'}
      </p>
    </>
  )
}

function MomentiMigliori({ g, onScegli }: { g: Giorno; onScegli: (f: Finestra) => void }) {
  return (
    <div class="vetro scheda colonna" style={{ gap: '10px', background: 'var(--secondario-tenue)', color: 'var(--su-secondario-tenue)' }}>
      <div>
        <div style={{ fontWeight: 500, fontSize: '15px' }}>Momenti migliori · {formato.giornoLungo(g.ore[0].t * 1000)}</div>
        <div>Attività del giorno: {livello(g.massimo)} ({g.massimo}/100)</div>
      </div>
      {g.migliori.length === 0 && <span>Giornata debole: nessuna fascia sopra la media.</span>}
      {g.migliori.map((f) => {
        const positivi = f.motivi.filter((m) => !MALUS.includes(m))
        const negativi = f.motivi.filter((m) => MALUS.includes(m))
        return (
          <button key={f.da} class="riga" onClick={() => onScegli(f)} style={{ display: 'flex', border: '0', background: 'transparent', color: 'inherit', textAlign: 'left', padding: '4px 0', cursor: 'pointer' }}>
            <span style={{ width: '40px', height: '40px', borderRadius: '50%', flex: 'none', display: 'grid', placeItems: 'center', fontWeight: 700, background: coloreIndice(f.picco), color: testoIndice(f.picco) }}>{f.picco}</span>
            <span class="colonna" style={{ gap: '0' }}>
              <span style={{ fontSize: '17px', fontWeight: 600 }}>{formato.ora(f.da * 1000)} – {formato.ora(f.a * 1000)}</span>
              {positivi.length > 0 && <span class="piccolo">{sezione(positivi.map((m) => TESTO_MOTIVO[m]).join(', '))}</span>}
              {negativi.length > 0 && <span class="piccolo" style={{ color: 'var(--errore)' }}>Attenzione: {negativi.map((m) => TESTO_MOTIVO[m]).join(', ')}</span>}
            </span>
          </button>
        )
      })}
    </div>
  )
}

function Grafici({ ore, maree, mare, sel, onSel }: { ore: OraMeteo[]; maree: PrevisioneMeteo['maree']; mare: boolean; sel: number; onSel: (i: number) => void }) {
  const segni: Segno[] = maree.map((m) => ({ indice: Math.max(0, ore.map((o) => o.t <= m.t).lastIndexOf(true)), etichetta: m.tipo === 'ALTA' ? 'A' : 'B' }))
  return (
    <>
      <GraficoOrario titolo="Vento (nodi)" ore={ore} valore={(o) => o.ventoKn} formato={(v) => `${n0(v)} kn`} coloreVar="--verde" selezionata={sel} onSeleziona={onSel}
        secondario={(o) => o.raffiche} etichettaSecondario="raffiche" daZero />
      <GraficoOrario titolo="Probabilità di pioggia" ore={ore} valore={(o) => o.probPioggia ?? null} formato={(v) => `${n0(v)}%`} coloreVar="--verde" selezionata={sel} onSeleziona={onSel} daZero />
      {mare && <GraficoOrario titolo="Onde (m)" ore={ore} valore={(o) => o.onde} formato={(v) => `${n1(v)} m`} coloreVar="--secondario" selezionata={sel} onSeleziona={onSel} daZero />}
      {mare && <GraficoOrario titolo="Marea (livello del mare)" ore={ore} valore={(o) => o.livelloMare} formato={(v) => `${segno(v)} m`} coloreVar="--arancio" selezionata={sel} onSeleziona={onSel}
        segni={segni} formatoAsse={(v) => (v === 0 ? '0 m' : `${v > 0 ? '+' : ''}${n1(v)} m`)} />}
      <GraficoOrario titolo="Pressione (hPa)" ore={ore} valore={(o) => o.pressione} formato={(v) => `${n0(v)} hPa`} coloreVar="--testo-2" selezionata={sel} onSeleziona={onSel} />
      {mare && <GraficoOrario titolo="Temperatura dell'acqua" ore={ore} valore={(o) => o.tempAcqua} formato={(v) => `${n1(v)} °C`} coloreVar="--secondario" selezionata={sel} onSeleziona={onSel} />}
      <GraficoOrario titolo="Temperatura dell'aria" ore={ore} valore={(o) => o.tempAria} formato={(v) => `${n0(v)} °C`} coloreVar="--arancio" selezionata={sel} onSeleziona={onSel} />
    </>
  )
}
