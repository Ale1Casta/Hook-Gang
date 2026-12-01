import { useEffect, useState } from 'preact/hooks'
import { nomeSpecie, specieDa, urlFoto } from '../dati/catalogo'
import { inCoda, mieCatture, privatiDi, svuotaCoda } from '../dati/catture'
import { salvaCsv } from '../dati/esporta'
import type { CatturaGruppo, StatoGruppo } from '../dati/gruppo'
import { messaggio } from '../dati/supabase'
import { Avviso, Giro, Icona, Selettore, Testata, formato } from '../ui'
import { memoriaCatture } from './Classifica'

const giornoBreve = new Intl.DateTimeFormat('it-IT', { day: 'numeric', month: 'short', year: 'numeric' })

/** Il diario, come nell'app Android: catture per giorno e totali per specie. */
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

  return (
    <main class="pagina">
      <Testata titolo="Diario">
        {catture && catture.length > 0 && (
          <button class="tondo" aria-label="Esporta in CSV" onClick={() => salvaCsv(catture)}><Icona nome="scarica" /></button>
        )}
      </Testata>
      <div class="colonna" style={{ gap: '8px' }}>
        <Selettore voci={[['catture', 'Catture'], ['specie', 'Per specie']]} scelta={vista} onScegli={setVista} />
        {inAttesa > 0 && <Avviso testo={`${inAttesa === 1 ? '1 cattura aspetta' : `${inAttesa} catture aspettano`} la connessione: partono appena c'è rete. Tocca per riprovare.`} onTocco={carica} />}
        {errore && <Avviso testo={`${errore} · tocca per riprovare`} onTocco={carica} />}
        {!catture && !errore && <Giro />}
        {catture?.length === 0 && (
          <div class="centro colonna" style={{ padding: '32px' }}>
            <div class="icona-grande"><Icona nome="diario" /></div>
            <b>Il diario è vuoto</b>
            <span class="tenue">Registra la prima cattura con il bottone qui sotto.</span>
          </div>
        )}
        {catture && catture.length > 0 && vista === 'catture' && <PerGiorno catture={catture} />}
        {catture && catture.length > 0 && vista === 'specie' && <PerSpecie catture={catture} />}
      </div>
      <a class="fab" href="#/diario/nuova"><Icona nome="piu" /> Nuova cattura</a>
    </main>
  )
}

function PerGiorno({ catture }: { catture: CatturaGruppo[] }) {
  const giorni: { chiave: string; voci: CatturaGruppo[] }[] = []
  catture.forEach((c) => {
    const k = new Date(c.dataOra).toDateString()
    const g = giorni[giorni.length - 1]
    if (g?.chiave === k) g.voci.push(c)
    else giorni.push({ chiave: k, voci: [c] })
  })
  return (
    <>
      {giorni.map((g) => (
        <div key={g.chiave} class="colonna" style={{ gap: '8px' }}>
          <div class="riga" style={{ padding: '12px 2px 2px' }}>
            <span class="cresce" style={{ color: 'var(--verde)', fontWeight: 600, fontSize: '15px' }}>{formato.giornoLungo(g.voci[0].dataOra)}</span>
            <span class="piccolo tenue">{formato.pesci(g.voci.reduce((s, c) => s + c.numero, 0))}</span>
          </div>
          {g.voci.map((c) => <Riga key={c.id} c={c} />)}
        </div>
      ))}
    </>
  )
}

const Etichetta = ({ testo }: { testo: string }) => (
  <span class="piccolo" style={{ padding: '2px 8px', borderRadius: '999px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)' }}>{testo}</span>
)

function Riga({ c }: { c: CatturaGruppo }) {
  const specie = specieDa(c.specieId)
  const nome = nomeSpecie(c.specieId, c.specieLibera, c.numero)
  const vuota = c.numero === 0
  const luogo = privatiDi(c.id).luogo
  const miniatura = c.urlFoto ?? urlFoto(specie)
  return (
    <a class="vetro riga" href={`#/diario/cattura/${c.id}`} style={{ padding: '10px' }}>
      <div style={{ width: '72px', height: '56px', borderRadius: '8px', overflow: 'hidden', background: 'var(--vetro-pieno)', display: 'grid', placeItems: 'center', flex: 'none', color: 'var(--testo-2)' }}>
        {miniatura ? <img src={miniatura} alt="" loading="lazy" style={{ width: '100%', height: '100%', objectFit: 'cover' }} /> : <Icona nome={vuota ? 'vuoto' : 'pesce'} />}
      </div>
      <div class="cresce">
        <div class="taglia" style={{ fontWeight: 600, fontSize: '17px' }}>{nome}</div>
        <div class="piccolo tenue taglia">{[formato.ora(c.dataOra), luogo, c.esca].filter(Boolean).join(' · ')}</div>
        {((!specie && !vuota) || c.rilasciati > 0) && (
          <div class="riga" style={{ gap: '6px', marginTop: '4px' }}>
            {!specie && !vuota && <Etichetta testo="Da schedare" />}
            {c.rilasciati > 0 && <Etichetta testo="Rilasciati" />}
          </div>
        )}
      </div>
      {!vuota && <span style={{ fontSize: '20px', fontWeight: 600, color: 'var(--verde)', paddingLeft: '8px' }}>× {c.numero}</span>}
    </a>
  )
}

function PerSpecie({ catture: tutte }: { catture: CatturaGruppo[] }) {
  // Le uscite senza catture non hanno specie.
  const catture = tutte.filter((c) => c.numero > 0)
  const gruppi = new Map<string, { c: CatturaGruppo; catture: number; pesci: number; ultima: number }>()
  catture.forEach((c) => {
    const k = c.specieId ?? (c.specieLibera ?? '?').trim().toLowerCase()
    const v = gruppi.get(k)
    gruppi.set(k, { c: v?.c ?? c, catture: (v?.catture ?? 0) + 1, pesci: (v?.pesci ?? 0) + c.numero, ultima: Math.max(v?.ultima ?? 0, c.dataOra) })
  })
  const totale = catture.reduce((s, c) => s + c.numero, 0)
  return (
    <div style={{ paddingTop: '8px' }}>
      <p class="tenue" style={{ margin: '0 2px 8px' }}>{formato.pesci(totale)} in {catture.length} catture, {gruppi.size} specie</p>
      {[...gruppi.values()].sort((a, b) => b.pesci - a.pesci || b.ultima - a.ultima).map((g) => {
        const specie = specieDa(g.c.specieId)
        return (
          <a key={g.c.id} class="riga" href={specie ? `#/diario/specie/${specie.id}` : undefined}
            style={{ padding: '12px 2px', borderBottom: '1px solid var(--contorno)', color: 'inherit', textDecoration: 'none' }}>
            <div class="cresce">
              <div class="riga" style={{ gap: '8px' }}>
                <span style={{ fontWeight: 600, fontSize: '17px' }}>{nomeSpecie(g.c.specieId, g.c.specieLibera)}</span>
                {!specie && <Etichetta testo="Da schedare" />}
              </div>
              <div class="piccolo tenue">{g.catture} uscite · ultima {giornoBreve.format(g.ultima)}</div>
            </div>
            <span style={{ fontSize: '24px', fontWeight: 600, color: 'var(--verde)' }}>{g.pesci}</span>
            <span style={{ color: specie ? 'var(--testo-2)' : 'transparent' }}><Icona nome="avanti" dimensione={20} /></span>
          </a>
        )
      })}
    </div>
  )
}
