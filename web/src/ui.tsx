import type { ComponentChildren } from 'preact'
import { useEffect, useRef, useState } from 'preact/hooks'
import { linkFotoCattura, linkInMemoria, type FotoDi } from './dati/gruppo'

/** Icone a tratto, disegnate qui per non scaricare librerie. */
const PERCORSI: Record<string, string> = {
  sole: 'M12 7a5 5 0 1 0 0 10a5 5 0 0 0 0-10zM12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4',
  diario: 'M4 5.5C4 4.7 4.7 4 5.5 4H11v16H5.5C4.7 20 4 19.3 4 18.5zM13 4h5.5c.8 0 1.5.7 1.5 1.5v13c0 .8-.7 1.5-1.5 1.5H13zM15.5 8h2M15.5 11h2M6.5 8h2M6.5 11h2',
  amo: 'M15 3.5a2 2 0 1 1 0 4a2 2 0 0 1 0-4zM15 7.5V15a5 5 0 0 1-10 0v-2M5 13l-2 3M5 13l2.6 1.5',
  coppa: 'M8 4h8v5a4 4 0 0 1-8 0zM8 6H5v1.5A3 3 0 0 0 8 10.5M16 6h3v1.5a3 3 0 0 1-3 3M12 13v4M8.5 20h7M10 17h4v3h-4z',
  cerca: 'M10.5 4a6.5 6.5 0 1 1 0 13a6.5 6.5 0 0 1 0-13zM15.5 15.5L20 20',
  invita: 'M9 4a3.5 3.5 0 1 1 0 7a3.5 3.5 0 0 1 0-7zM3 20c0-3.3 2.7-6 6-6s6 2.7 6 6M19 8v6M16 11h6',
  condividi: 'M12 3v12M8 7l4-4l4 4M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7',
  copia: 'M8 8h11v13H8zM5 16V3h11',
  esci: 'M14 4h4a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-4M10 16l-4-4l4-4M6 12h10',
  avanti: 'M9 5l7 7l-7 7',
  indietro: 'M15 5l-7 7l7 7',
  posta: 'M3.5 6h17v12h-17zM3.5 6.5l8.5 6.5l8.5-6.5',
  gruppo: 'M8 5a3 3 0 1 1 0 6a3 3 0 0 1 0-6zM16.5 6.5a2.5 2.5 0 1 1 0 5a2.5 2.5 0 0 1 0-5zM2.5 19c0-3 2.5-5.5 5.5-5.5s5.5 2.5 5.5 5.5M15 13.6c3 0 6 1.9 6 5.4',
  posto: 'M12 21s7-6.3 7-12a7 7 0 0 0-14 0c0 5.7 7 12 7 12zM12 6.5a2.5 2.5 0 1 1 0 5a2.5 2.5 0 0 1 0-5z',
  vuoto: 'M12 3a9 9 0 1 1 0 18a9 9 0 0 1 0-18zM8 12h8',
  filtri: 'M4 7h10M18 7h2M4 17h4M12 17h8M16 5v4M10 15v4',
  domanda: 'M12 3a9 9 0 1 1 0 18a9 9 0 0 1 0-18zM9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.6v.6M12 17v.01',
  pesce: 'M3 12c3-5 9-6.5 13-3.5l4-2.5v12l-4-2.5C12 18.5 6 17 3 12zM14 10.5v.01',
  nuvola: 'M7 18h10a4 4 0 0 0 .6-8A6 6 0 0 0 6 9.5A4.3 4.3 0 0 0 7 18zM4 4l16 16',
  altro: 'M12 5v.01M12 12v.01M12 19v.01',
  fotocamera: 'M4 8h3l1.5-2h7L17 8h3v11H4zM12 10.5a3 3 0 1 1 0 6a3 3 0 0 1 0-6z',
  matita: 'M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4',
  piu: 'M12 5v14M5 12h14',
  cestino: 'M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v6M14 11v6',
  mirino: 'M12 8a4 4 0 1 1 0 8a4 4 0 0 1 0-8zM12 2v3M12 19v3M2 12h3M19 12h3',
  mappa: 'M3 6l6-2l6 2l6-2v14l-6 2l-6-2l-6 2zM9 4v14M15 6v14',
  chiudi: 'M6 6l12 12M18 6L6 18',
  segnalibro: 'M7 3.5h10a1 1 0 0 1 1 1V21l-6-4l-6 4V4.5a1 1 0 0 1 1-1z',
  giu: 'M7 10l5 5l5-5',
  scarica: 'M12 4v11M7 10l5 5l5-5M5 20h14',
  esterno: 'M14 4h6v6M20 4l-9 9M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5',
  vento: 'M3 8h10a3 3 0 1 0-3-3M3 12h15a3 3 0 1 1-3 3M3 16h7',
  aggiorna: 'M20 12a8 8 0 1 1-2.3-5.7M20 4v5h-5',
  nuvolaOk: 'M7 18h10a4 4 0 0 0 .6-8A6 6 0 0 0 6 9.5A4.3 4.3 0 0 0 7 18zM9.5 13.5l2 2l3.5-3.5',
  calendario: 'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4',
  orologio: 'M12 3a9 9 0 1 1 0 18a9 9 0 0 1 0-18zM12 7v5l3 2',
  galleria: 'M4 5h16v14H4zM4 16l5-5l4 4l3-3l4 4M15.5 8.5v.01',
}

export function Icona({ nome, dimensione = 24 }: { nome: keyof typeof PERCORSI | string; dimensione?: number }) {
  return (
    <svg viewBox="0 0 24 24" width={dimensione} height={dimensione} fill="none" stroke="currentColor"
      stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <path d={PERCORSI[nome] ?? ''} />
    </svg>
  )
}

/**
 * La foto di una cattura dal server: il link si chiede solo quando la foto si mostra. Finché non
 * arriva resta lo spazio vuoto (con lo sfondo dato dalla classe o dallo stile).
 */
export function FotoCattura({ c, alt, class: classe, style, loading }: {
  c: FotoDi; alt: string; class?: string; style?: Record<string, string | number>; loading?: 'lazy' | 'eager'
}) {
  const [url, setUrl] = useState(() => linkInMemoria(c))
  useEffect(() => {
    const pronto = linkInMemoria(c)
    setUrl(pronto)
    if (pronto) return
    let vivo = true
    linkFotoCattura(c).then((u) => { if (vivo) setUrl(u) })
    return () => { vivo = false }
  }, [c.fotoPath, c.aggiornata])
  return <img class={classe} style={style} loading={loading} src={url} alt={url ? alt : ''} />
}

export function Avatar({ url, nome, lato, colore, bordo }: { url?: string; nome: string; lato: number; colore?: string; bordo?: string }) {
  return (
    <div class="avatar" style={{ width: `${lato}px`, height: `${lato}px`, fontSize: `${Math.round(lato * 0.42)}px`, background: colore, boxShadow: bordo ? `0 0 0 2px ${bordo}` : undefined }}>
      {url ? <img src={url} alt={nome} loading="lazy" /> : (nome.trim()[0] ?? '?').toUpperCase()}
    </div>
  )
}

export function Selettore<T extends string>({ voci, scelta, onScegli }: { voci: [T, ComponentChildren][]; scelta: T; onScegli: (v: T) => void }) {
  return (
    <div class="selettore" role="tablist">
      {voci.map(([v, testo]) => (
        <button key={v} role="tab" aria-selected={v === scelta} class={v === scelta ? 'scelto' : ''} onClick={() => onScegli(v)}>
          {testo}
        </button>
      ))}
    </div>
  )
}

export function Testata({ titolo, sotto, children }: { titolo: string; sotto?: string; children?: ComponentChildren }) {
  return (
    <header class="testata">
      <h1>
        {titolo}
        {sotto && <div class="sotto">{sotto}</div>}
      </h1>
      {children}
    </header>
  )
}

export const Giro = () => <div class="giro" role="status" aria-label="Caricamento" />

export function Avviso({ testo, onTocco }: { testo: string; onTocco?: () => void }) {
  return <div class="avviso" onClick={onTocco} role="alert">{testo}</div>
}

const giorno = new Intl.DateTimeFormat('it-IT', { day: 'numeric', month: 'short' })
const ora = new Intl.DateTimeFormat('it-IT', { hour: '2-digit', minute: '2-digit' })
const giornoLungo = new Intl.DateTimeFormat('it-IT', { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })
export const formato = {
  giorno: (ms: number) => giorno.format(ms),
  ora: (ms: number) => ora.format(ms),
  giornoLungo: (ms: number) => { const t = giornoLungo.format(ms); return t[0].toUpperCase() + t.slice(1) },
  numero: (v: number) => (Number.isInteger(v) ? String(v) : v.toLocaleString('it-IT', { maximumFractionDigits: 1 })),
  pesci: (n: number) => (n === 1 ? '1 pesce' : `${n} pesci`),
}

/**
 * Per le schermate sopra la pagina (mappe a tutto schermo): aprendole si aggiunge un passo alla
 * cronologia, così "Indietro" del telefono chiude solo loro e non la pagina sotto.
 * Restituisce la funzione da usare per chiudere con la freccia della schermata.
 */
export function useIndietro(onIndietro: () => void): () => void {
  const ultimo = useRef(onIndietro)
  ultimo.current = onIndietro
  const id = useRef(`sopra-${Math.random().toString(36).slice(2)}`)
  const aperto = useRef(true)
  useEffect(() => {
    history.pushState({ sopra: id.current }, '')
    const su = () => {
      if (!aperto.current) return
      aperto.current = false
      ultimo.current()
    }
    addEventListener('popstate', su)
    return () => {
      removeEventListener('popstate', su)
      // Chiusa in altro modo (punto scelto, salvataggio): si toglie il passo aggiunto.
      if (aperto.current && history.state?.sopra === id.current) {
        aperto.current = false
        history.back()
      }
    }
  }, [])
  return () => history.back()
}
