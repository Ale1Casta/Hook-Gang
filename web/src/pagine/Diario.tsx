import { useEffect, useState } from 'preact/hooks'
import { nomeSpecie } from '../dati/catalogo'
import { inCoda, mieCatture, privatiDi, svuotaCoda } from '../dati/catture'
import type { CatturaGruppo, StatoGruppo } from '../dati/gruppo'
import { messaggio } from '../dati/supabase'
import { Avviso, Giro, Icona, Selettore, Testata, formato } from '../ui'
import { memoriaCatture } from './Classifica'

/** Le proprie catture: quelle registrate qui e quelle arrivate dall'app Android. */
export function Diario({ stato }: { stato: StatoGruppo }) {
  const [catture, setCatture] = useState<CatturaGruppo[] | null>(null)
  const [inAttesa, setInAttesa] = useState(0)
  const [errore, setErrore] = useState<string | null>(null)
  const [vista, setVista] = useState<'catture' | 'specie'>('catture')
  const gruppo = stato.tipo === 'nelGruppo' ? stato.gruppo.id : null

  const carica = async () => {
    if (!gruppo) return
    setErrore(null)
    try {
      await svuotaCoda()
      setInAttesa((await inCoda()).length)
      const l = await mieCatture(gruppo)
      l.forEach((c) => memoriaCatture.set(c.id, c))
      setCatture(l)
    } catch (e) {
      setInAttesa((await inCoda().catch(() => [])).length)
      setErrore(messaggio(e))
    }
  }
  useEffect(() => { carica() }, [gruppo])

  if (stato.tipo === 'caricamento') return <main class="pagina"><Giro /></main>
  if (!gruppo) {
    return (
      <main class="pagina">
        <Testata titolo="Diario" />
        <div class="vetro scheda colonna centro">
          <div class="icona-grande"><Icona nome="diario" /></div>
          <span>Per registrare le catture entra prima nel gruppo.</span>
          <a class="bottone" href="#/classifica" style={{ textDecoration: 'none' }}>Vai alla Classifica</a>
        </div>
      </main>
    )
  }

  const pesci = (catture ?? []).reduce((s, c) => s + c.numero, 0)
  const giorni = new Set((catture ?? []).map((c) => new Date(c.dataOra).toDateString())).size

  return (
    <main class="pagina">
      <Testata titolo="Diario" />
      <div class="colonna">
        {catture && catture.length > 0 && (
          <div class="vetro scheda" style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', textAlign: 'center' }}>
            {([[pesci, 'pesci'], [catture.length, 'catture'], [giorni, giorni === 1 ? 'giorno' : 'giorni']] as const).map(([v, e]) => (
              <div key={e}><div style={{ fontSize: '24px', fontWeight: 700, color: 'var(--verde)' }}>{v}</div><div class="piccolo tenue">{e}</div></div>
            ))}
          </div>
        )}
        <Selettore voci={[['catture', 'Catture'], ['specie', 'Per specie']]} scelta={vista} onScegli={setVista} />
        {inAttesa > 0 && <Avviso testo={`${inAttesa === 1 ? '1 cattura aspetta' : `${inAttesa} catture aspettano`} la connessione: partono appena c'è rete. Tocca per riprovare.`} onTocco={carica} />}
        {errore && <Avviso testo={`${errore} · tocca per riprovare`} onTocco={carica} />}
        {!catture && !errore && <Giro />}
        {catture?.length === 0 && (
          <div class="vetro scheda centro colonna">
            <div class="icona-grande"><Icona nome="pesce" /></div>
            <b>Nessuna cattura</b>
            <span class="tenue">Registra la prima con il bottone qui sotto.</span>
          </div>
        )}
        {catture && vista === 'catture' && catture.map((c) => <Riga key={c.id} c={c} />)}
        {catture && vista === 'specie' && <PerSpecie catture={catture} />}
      </div>
      <a class="fab" href="#/diario/nuova"><Icona nome="piu" /> Nuova cattura</a>
    </main>
  )
}

function Riga({ c }: { c: CatturaGruppo }) {
  const nome = nomeSpecie(c.specieId, c.specieLibera)
  const luogo = privatiDi(c.id).luogo
  return (
    <a class="vetro riga" href={`#/diario/cattura/${c.id}`} style={{ padding: '10px' }}>
      <div style={{ width: '56px', height: '56px', borderRadius: '14px', overflow: 'hidden', background: 'var(--vetro-pieno)', display: 'grid', placeItems: 'center', flex: 'none', color: 'var(--testo-2)' }}>
        {c.urlFoto ? <img src={c.urlFoto} alt={nome} loading="lazy" style={{ width: '100%', height: '100%', objectFit: 'cover' }} /> : <Icona nome="pesce" />}
      </div>
      <div class="cresce">
        <div style={{ fontWeight: 600 }}>{nome}</div>
        <div class="piccolo tenue taglia">{[`${formato.giorno(c.dataOra)} ${formato.ora(c.dataOra)}`, luogo, c.lunghezzaCm ? `${formato.numero(c.lunghezzaCm)} cm` : null].filter(Boolean).join(' · ')}</div>
      </div>
      <span style={{ fontSize: '18px', fontWeight: 700, color: 'var(--verde)' }}>× {c.numero}</span>
    </a>
  )
}

function PerSpecie({ catture }: { catture: CatturaGruppo[] }) {
  const gruppi = new Map<string, { c: CatturaGruppo; catture: number; pesci: number; ultima: number }>()
  catture.forEach((c) => {
    const k = c.specieId ?? (c.specieLibera ?? '?').trim().toLowerCase()
    const v = gruppi.get(k)
    gruppi.set(k, { c: v?.c ?? c, catture: (v?.catture ?? 0) + 1, pesci: (v?.pesci ?? 0) + c.numero, ultima: Math.max(v?.ultima ?? 0, c.dataOra) })
  })
  return (
    <div class="vetro" style={{ padding: '4px 0' }}>
      {[...gruppi.values()].sort((a, b) => b.pesci - a.pesci).map((g) => (
        <div key={g.c.id} class="riga" style={{ padding: '12px 16px' }}>
          <div class="cresce">
            <div style={{ fontWeight: 600 }}>{nomeSpecie(g.c.specieId, g.c.specieLibera)}</div>
            <div class="piccolo tenue">{g.catture === 1 ? '1 cattura' : `${g.catture} catture`} · ultima {formato.giorno(g.ultima)}</div>
          </div>
          <span style={{ fontSize: '22px', fontWeight: 700, color: 'var(--verde)' }}>{g.pesci}</span>
        </div>
      ))}
    </div>
  )
}
