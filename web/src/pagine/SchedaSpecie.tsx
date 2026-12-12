import { useEffect, useState } from 'preact/hooks'
import { mieCatture, privatiDi } from '../dati/catture'
import { altriNomi, misuraMinimaTesto, specieDa, tagliaComuneTesto, tutteLeSpecie, type Specie } from '../dati/catalogo'
import { type CatturaGruppo, type StatoGruppo } from '../dati/gruppo'
import { sincronizzaGruppo } from '../dati/copiaGruppo'
import { FotoCattura, Giro, Icona } from '../ui'
import { pesoScritto, pesoTipicoTesto } from '../dati/peso'
import { FotoSpecie, specieCitata } from './Catalogo'

// La scheda di una specie (SchedaSpecieScreen.kt) con i suoi pezzi: stagione, tecniche, specie simili e catture.

function Pillole({ voci }: { voci: string[] }) {
  return (
    <div class="riga" style={{ gap: '8px', flexWrap: 'wrap' }}>
      {voci.map((v) => <span key={v} style={{ padding: '6px 12px', borderRadius: '999px', background: 'var(--verde-tenue)', color: 'var(--su-verde-tenue)', fontSize: '14px', fontWeight: 500 }}>{v}</span>)}
    </div>
  )
}

const INIZIALI_MESI = ['G', 'F', 'M', 'A', 'M', 'G', 'L', 'A', 'S', 'O', 'N', 'D']

/** Striscia dei 12 mesi: pieni quelli migliori, bordato il mese in corso. */
function StrisciaMesi({ migliori }: { migliori: number[] }) {
  const corrente = new Date().getMonth() + 1
  return (
    <div style={{ display: 'grid', gridTemplateColumns: 'repeat(12, 1fr)', gap: '4px' }}>
      {INIZIALI_MESI.map((m, i) => {
        const buono = migliori.includes(i + 1)
        const ora = corrente === i + 1
        return (
          <div key={i} style={{
            aspectRatio: '1', borderRadius: '6px', display: 'grid', placeItems: 'center', fontSize: '12px',
            background: buono ? 'var(--secondario)' : 'var(--vetro-pieno)', color: buono ? 'var(--su-secondario)' : 'var(--testo-2)',
            boxShadow: ora ? 'inset 0 0 0 2px var(--arancio)' : undefined, fontWeight: ora ? 700 : 400,
          }}>{m}</div>
        )
      })}
    </div>
  )
}

function ElencoPuntato({ voci }: { voci: string[] }) {
  return (
    <div class="colonna" style={{ gap: '6px' }}>
      {voci.map((v) => <div key={v} class="riga" style={{ alignItems: 'flex-start', gap: '8px' }}><span style={{ color: 'var(--verde)' }}>•</span><span>{v}</span></div>)}
    </div>
  )
}

// ------------------------------------------------------------------ scheda (SchedaSpecieScreen.kt)

export function SchedaSpecie({ id, stato }: { id?: string; stato: StatoGruppo }) {
  const s = specieDa(id)
  return (
    <main class="pagina" style={{ paddingTop: '0' }}>
      <header class="testata" style={{ paddingTop: 'calc(env(safe-area-inset-top) + 12px)' }}>
        <button class="tondo" aria-label="Indietro" onClick={() => (history.length > 1 ? history.back() : (location.hash = '#/catalogo'))}><Icona nome="indietro" /></button>
        <h1 style={{ fontSize: '22px' }} class="taglia">{s?.nome ?? 'Specie'}</h1>
      </header>
      {!s ? <p class="tenue centro" style={{ padding: '32px' }}>Questa specie non è nel catalogo.</p> : (
        <div class="colonna" style={{ gap: '16px' }}>
          <FotoSpecie s={s} stile={{ width: '100%', aspectRatio: '16 / 10', borderRadius: '24px', objectFit: 'contain' }} />
          <div>
            <div style={{ fontSize: '28px', fontWeight: 650, letterSpacing: '-0.5px' }}>{s.nome}</div>
            {s.scientifico && <div class="tenue" style={{ fontSize: '17px', fontStyle: 'italic' }}>{s.scientifico}</div>}
            {altriNomi(s).length > 0 && <div class="tenue" style={{ fontSize: '15px', marginTop: '2px' }}>Detta anche: {altriNomi(s).join(', ')}</div>}
            {s.descrizione && <p style={{ margin: '8px 0 0', fontSize: '17px' }}>{s.descrizione}</p>}
          </div>

          {(s.protetta || s.regole) && <div class="avviso-scheda regole">
            <strong>{s.protetta ? 'Specie protetta' : 'Regole'}</strong>
            <span>{s.regole ?? 'Non si può tenere: va liberata subito.'}</span>
          </div>}
          {s.attenzione && <div class="avviso-scheda attenzione">
            <strong>Attenzione</strong>
            <span>{s.attenzione}</span>
          </div>}

          <div class="vetro scheda">
            <div class="riga" style={{ alignItems: 'flex-start' }}>
              <Dato etichetta="Misura minima" valore={misuraMinimaTesto(s)} evidenza={s.misuraMinimaCm != null || !!s.protetta} />
              <Dato etichetta="Taglia comune" valore={tagliaComuneTesto(s) ?? '—'} />
            </div>
            {pesoTipicoTesto(s) && <><hr class="divisore" /><Dato etichetta="Peso tipico" valore={pesoTipicoTesto(s)!} /></>}
            {s.habitat && <><hr class="divisore" /><Dato etichetta="Habitat" valore={s.habitat} /></>}
            {s.riproduzione && <><hr class="divisore" /><Dato etichetta="Riproduzione" valore={s.riproduzione} /></>}
          </div>

          {(s.mesiMigliori?.length || s.periodo) && (
            <Sezione titolo="Periodo migliore">
              {!!s.mesiMigliori?.length && <StrisciaMesi migliori={s.mesiMigliori} />}
              {s.periodo && <span>{s.periodo}</span>}
            </Sezione>
          )}
          {!!s.riconoscimento?.length && <Sezione titolo="Come riconoscerla"><ElencoPuntato voci={s.riconoscimento} /></Sezione>}
          {!!s.confusione?.length && <Sezione titolo="Da non confondere con"><Confusione voci={s.confusione} s={s} /></Sezione>}
          {(!!s.tecniche?.length || !!s.consigli?.length) && (
            <Sezione titolo="Tecniche di pesca">
              {!!s.tecniche?.length && <Pillole voci={s.tecniche} />}
              {!!s.consigli?.length && <ElencoPuntato voci={s.consigli} />}
            </Sezione>
          )}
          {!!s.esche?.length && <Sezione titolo="Esche"><Pillole voci={s.esche} /></Sezione>}
          {s.cucina && <Sezione titolo="In cucina"><span>{s.cucina}</span></Sezione>}
          <CattureSpecie specieId={s.id} stato={stato} />
          <CattureGruppoSpecie specieId={s.id} stato={stato} />
          <FotoGruppoSpecie specieId={s.id} stato={stato} />
        </div>
      )}
    </main>
  )
}

/** "Da non confondere con": le specie che sono nel catalogo si aprono toccandole. */
function Confusione({ voci, s }: { voci: string[]; s: Specie }) {
  const tutte = tutteLeSpecie()
  return (
    <div class="vetro" style={{ padding: '0', overflow: 'hidden' }}>
      {voci.map((v, i) => {
        const altra = specieCitata(v, tutte, s.id)
        const due = v.indexOf(':')
        const testo = due > 0 ? <span class="cresce"><b>{v.slice(0, due)}</b>{v.slice(due)}</span> : <span class="cresce">{v}</span>
        const stile = { padding: '10px 12px', gap: '12px', borderTop: i > 0 ? '1px solid var(--contorno)' : undefined }
        return altra ? (
          <a key={v} class="riga" href={`#/catalogo/specie/${altra.id}`} style={{ ...stile, color: 'inherit', textDecoration: 'none' }}>
            <FotoSpecie s={altra} stile={{ width: '56px', height: '40px', borderRadius: '8px', flex: 'none' }} />
            {testo}
            <span class="tenue" style={{ flex: 'none' }}><Icona nome="avanti" dimensione={18} /></span>
          </a>
        ) : (
          <div key={v} class="riga" style={{ ...stile, alignItems: 'flex-start' }}>
            <span style={{ color: 'var(--verde)', width: '56px', textAlign: 'center', flex: 'none' }}>•</span>
            {testo}
          </div>
        )
      })}
    </div>
  )
}

/** In fondo alla scheda: le foto delle catture del gruppo di questa specie (le proprie e quelle condivise). */
function FotoGruppoSpecie({ specieId, stato }: { specieId: string; stato: StatoGruppo }) {
  const [catture, setCatture] = useState<CatturaGruppo[]>([])
  useEffect(() => {
    if (stato.tipo !== 'nelGruppo') return
    sincronizzaGruppo(stato.io, stato.gruppo.id)
      .then((l) => setCatture(l.filter((c) => c.specieId === specieId && c.fotoPath && (c.fotoCondivisa || c.profiloId === stato.io)).slice(0, 60)))
      .catch(() => setCatture([]))
  }, [specieId, stato.tipo])
  if (stato.tipo !== 'nelGruppo' || catture.length === 0) return null
  return (
    <Sezione titolo="Foto del gruppo">
      <div class="galleria">
        {catture.map((c) => {
          const mia = c.profiloId === stato.io
          return (
            <a key={c.id} class="foto-galleria" href={mia ? `#/diario/cattura/${c.id}` : `#/catalogo/cattura/${c.id}`}>
              <FotoCattura c={c} alt="" loading="lazy" />
              <span>{mia ? 'Tu' : c.nome} · {new Date(c.dataOra).toLocaleDateString('it-IT', { day: 'numeric', month: 'short' })}</span>
            </a>
          )
        })}
      </div>
    </Sezione>
  )
}

function Sezione({ titolo, children }: { titolo: string; children: preact.ComponentChildren }) {
  return (
    <section class="colonna" style={{ gap: '10px' }}>
      <div style={{ fontSize: '17px', fontWeight: 600, color: 'var(--verde)' }}>{titolo}</div>
      {children}
    </section>
  )
}

function Dato({ etichetta, valore, evidenza }: { etichetta: string; valore: string; evidenza?: boolean }) {
  return (
    <div class="cresce">
      <div class="piccolo tenue">{etichetta}</div>
      <div style={{ marginTop: '2px', fontSize: '17px', color: evidenza ? 'var(--arancio)' : undefined }}>{valore}</div>
    </div>
  )
}

/**
 * Tabella "Catture del gruppo" della scheda specie (CattureGruppoSpecie.kt): chi, quando, quanti, misura.
 * Una riga apre la cattura con i soli dati che il suo autore ha condiviso.
 */
function CattureGruppoSpecie({ specieId, stato }: { specieId: string; stato: StatoGruppo }) {
  const [catture, setCatture] = useState<CatturaGruppo[] | null>(null)
  useEffect(() => {
    if (stato.tipo !== 'nelGruppo') return
    sincronizzaGruppo(stato.io, stato.gruppo.id)
      .then((l) => setCatture(l.filter((c) => c.specieId === specieId && c.profiloId !== stato.io && c.numero > 0)))
      .catch(() => setCatture([]))
  }, [specieId, stato.tipo])
  if (stato.tipo !== 'nelGruppo') return null
  const colonne = { gridTemplateColumns: '1.1fr 1.1fr 0.45fr 0.8fr', display: 'grid', gap: '6px', padding: '10px 12px' }
  return (
    <Sezione titolo="Catture del gruppo">
      {catture === null ? <Giro /> : catture.length === 0 ? (
        <span class="tenue">Nessun compagno di gruppo ha ancora preso questa specie.</span>
      ) : (
        <div class="vetro" style={{ padding: '0', overflow: 'hidden' }}>
          <div style={{ ...colonne, fontWeight: 600, fontSize: '14px' }}><span>Data</span><span>Chi</span><span>N.</span><span>Misura</span></div>
          {catture.map((c) => (
            <a key={c.id} href={`#/catalogo/cattura/${c.id}`} style={{ ...colonne, borderTop: '1px solid var(--contorno)', color: 'inherit', textDecoration: 'none', fontSize: '14px' }}>
              <span>{new Date(c.dataOra).toLocaleDateString('it-IT')}</span><span class="taglia">{c.nome}</span><span>{c.numero}</span>
              <span>{[c.lunghezzaCm != null ? `${String(c.lunghezzaCm).replace('.', ',')} cm` : null, c.pesoKg != null ? pesoScritto(c.pesoKg) : null].filter(Boolean).join(' · ') || '—'}</span>
            </a>
          ))}
          <div style={{ ...colonne, borderTop: '1px solid var(--contorno)', fontWeight: 600, fontSize: '14px' }}>
            <span>Totale</span><span /><span>{catture.reduce((t, c) => t + c.numero, 0)}</span><span />
          </div>
        </div>
      )}
    </Sezione>
  )
}

/** Tabella "Le tue catture" della scheda specie: data, numero, luogo, note (CattureSpecie.kt). */
function CattureSpecie({ specieId, stato }: { specieId: string; stato: StatoGruppo }) {
  const [catture, setCatture] = useState<CatturaGruppo[] | null>(null)
  useEffect(() => {
    if (stato.tipo !== 'nelGruppo') { setCatture([]); return }
    mieCatture(stato.gruppo.id)
      .then((l) => setCatture(l.filter((c) => c.specieId === specieId)))
      .catch(() => setCatture([]))
  }, [specieId, stato.tipo])
  const colonne = { gridTemplateColumns: '1.1fr 0.45fr 1.1fr 1fr', display: 'grid', gap: '6px', padding: '10px 12px' }
  return (
    <Sezione titolo="Le tue catture">
      {catture === null ? <Giro /> : catture.length === 0 ? (
        <span class="tenue">Nessuna cattura nel diario per questa specie.</span>
      ) : (
        <div class="vetro" style={{ padding: '0', overflow: 'hidden' }}>
          <div style={{ ...colonne, fontWeight: 600, fontSize: '14px' }}><span>Data</span><span>N.</span><span>Luogo</span><span>Note</span></div>
          {catture.map((c) => {
            const p = privatiDi(c.id)
            return (
              <a key={c.id} href={`#/diario/cattura/${c.id}`} style={{ ...colonne, borderTop: '1px solid var(--contorno)', color: 'inherit', textDecoration: 'none', fontSize: '14px' }}>
                <span>{new Date(c.dataOra).toLocaleDateString('it-IT')}</span><span>{c.numero}</span>
                <span class="taglia">{p.luogo ?? '—'}</span><span class="taglia">{p.note ?? ''}</span>
              </a>
            )
          })}
          <div style={{ ...colonne, borderTop: '1px solid var(--contorno)', fontWeight: 600, fontSize: '14px' }}>
            <span>Totale</span><span>{catture.reduce((t, c) => t + c.numero, 0)}</span><span /><span />
          </div>
        </div>
      )}
    </Sezione>
  )
}
