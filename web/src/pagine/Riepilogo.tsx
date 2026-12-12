import { useEffect, useState } from 'preact/hooks'
import { nomeSpecie, specieDa } from '../dati/catalogo'
import { linkFotoCattura, type CatturaGruppo, type Posto } from '../dati/gruppo'
import { piuGrande, pesoScritto, testoPeso } from '../dati/peso'
import { MESI, classificaDi, dentro, numeri, posizioneIn, specieDi, titolo, type Selezione } from '../dati/statistiche'
import { Giro, Icona, formato } from '../ui'

interface Props {
  sel: Selezione
  gruppo: string
  io: string
  membri: Posto[]
  catture: CatturaGruppo[]
  onChiudi: () => void
}

/**
 * Il riepilogo personale del mese (o dell'anno): si disegna come immagine, così quello che si vede
 * è proprio quello che si condivide o si salva. Chiaro o scuro come il tema del telefono, con l'onda in fondo.
 */
export function Riepilogo({ sel, gruppo, io, membri, catture, onChiudi }: Props) {
  const [immagine, setImmagine] = useState<{ blob: Blob; url: string } | null>(null)
  const [errore, setErrore] = useState(false)
  const nomeFile = `hook-gang-${titolo(sel).toLowerCase().replace(/\s+/g, '-')}.png`

  useEffect(() => {
    let url = ''
    disegna({ sel, gruppo, io, membri, catture })
      .then((blob) => { url = URL.createObjectURL(blob); setImmagine({ blob, url }) })
      .catch(() => setErrore(true))
    return () => { if (url) URL.revokeObjectURL(url) }
  }, [])

  useEffect(() => {
    const esc = (e: KeyboardEvent) => e.key === 'Escape' && onChiudi()
    addEventListener('keydown', esc)
    return () => removeEventListener('keydown', esc)
  }, [])

  const file = immagine ? new File([immagine.blob], nomeFile, { type: 'image/png' }) : null
  const puoCondividere = !!file && !!navigator.canShare?.({ files: [file] })
  const condividi = async () => {
    if (!file) return
    try { await navigator.share({ files: [file], title: `Hook Gang · ${titolo(sel)}` }) } catch { /* annullato */ }
  }

  return (
    <div class="riepilogo-fondo" onClick={onChiudi}>
      <div class="contenuto" onClick={(e) => e.stopPropagation()}>
        <div class="cornice">
          {!immagine && !errore && <Giro />}
          {errore && <p class="centro" style={{ color: 'white' }}>Non sono riuscito a preparare il riepilogo.</p>}
          {immagine && <img class="immagine" src={immagine.url} alt={`Riepilogo di ${titolo(sel)}`} />}
          <button class="tondo chiudi" aria-label="Chiudi" onClick={onChiudi}><Icona nome="chiudi" /></button>
        </div>
        {immagine && (
          <div class="riga" style={{ gap: '10px' }}>
            {puoCondividere && <button class="bottone cresce" onClick={condividi}><Icona nome="condividi" /> Condividi</button>}
            <a class={`bottone cresce ${puoCondividere ? 'tonale' : ''}`} href={immagine.url} download={nomeFile} style={{ textDecoration: 'none' }}>
              <Icona nome="scarica" /> Salva
            </a>
          </div>
        )}
      </div>
    </div>
  )
}

// ------------------------------------------------------------------ disegno

const K = 3 // l'immagine è larga 1080 px: tutte le misure sotto sono in "punti" da 360
const L = 360
const A = 640 // 9:16, il formato delle storie

type Colori = Record<'testo' | 'tenue' | 'cella' | 'evidenza' | 'verde' | 'ondaDietro' | 'oro' | 'argento' | 'bronzo', string> & { fondo: [string, string, string] }

function colori(): Colori {
  const v = (n: string) => getComputedStyle(document.documentElement).getPropertyValue(n).trim()
  const scuro = matchMedia('(prefers-color-scheme: dark)').matches
  const medaglie = { oro: v('--oro') || '#e2b33c', argento: v('--argento') || '#a9b4c2', bronzo: v('--bronzo') || '#c98a55' }
  return scuro
    ? {
      ...medaglie, fondo: ['#1f6f66', '#0d3b37', '#072623'], testo: '#eaf6f3', tenue: 'rgba(234,246,243,0.7)',
      cella: 'rgba(255,255,255,0.09)', evidenza: 'rgba(255,255,255,0.14)', verde: '#2E7D74', ondaDietro: '#1d5a53',
    }
    : {
      ...medaglie, fondo: [mescola(medaglie.oro, v('--fondo') || '#f3f7f5', 0.22), v('--fondo') || '#f3f7f5', v('--fondo') || '#f3f7f5'],
      testo: v('--testo') || '#14201d', tenue: v('--testo-2') || '#4a5a56', cella: v('--vetro-pieno') || '#e6efec',
      evidenza: v('--verde-tenue') || '#cdede7', verde: '#2E7D74', ondaDietro: '#8cc7bd',
    }
}

/** Mescola due colori #rrggbb: quota del primo. */
function mescola(a: string, b: string, quota: number) {
  const n = (h: string) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16))
  const [x, y] = [n(a), n(b)]
  if (x.some(isNaN) || y.some(isNaN)) return b
  return `rgb(${x.map((c, i) => Math.round(c * quota + y[i] * (1 - quota))).join(',')})`
}

async function caricaImmagine(url?: string): Promise<ImageBitmap | null> {
  if (!url) return null
  try {
    const r = await fetch(url)
    if (!r.ok) return null
    return await createImageBitmap(await r.blob())
  } catch {
    return null
  }
}

function disegnaCoperta(ctx: CanvasRenderingContext2D, img: ImageBitmap, x: number, y: number, w: number, h: number) {
  const s = Math.max(w / img.width, h / img.height)
  const sw = w / s, sh = h / s
  ctx.drawImage(img, (img.width - sw) / 2, (img.height - sh) / 2, sw, sh, x, y, w, h)
}

function rettangolo(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  ctx.beginPath()
  ctx.roundRect(x, y, w, h, r)
}

function tagliato(ctx: CanvasRenderingContext2D, testo: string, max: number) {
  if (ctx.measureText(testo).width <= max) return testo
  let t = testo
  while (t.length > 1 && ctx.measureText(t + '…').width > max) t = t.slice(0, -1)
  return t + '…'
}

async function disegna({ sel, gruppo, io, membri, catture }: Omit<Props, 'onChiudi'>): Promise<Blob> {
  const c = colori()
  const font = getComputedStyle(document.body).fontFamily || 'system-ui, sans-serif'
  const posti = classificaDi(membri, catture, sel)
  const me = posti.find((p) => p.profilo_id === io)
  const pos = posizioneIn(posti, io)
  const n = numeri(membri, catture, sel)
  const mie = catture.filter((x) => x.profiloId === io && dentro(x, sel))
  const record = piuGrande(mie, specieDa, null)
  // Il più grande di tutto il gruppo, con chi l'ha preso; se è il proprio basta una riga sola.
  const recordGruppo = piuGrande(catture.filter((x) => dentro(x, sel)), specieDa, null)
  const tuoAncheDelGruppo = !!record && recordGruppo?.cattura.id === record.cattura.id
  const righeRecord = [
    record ? { r: record, etichetta: tuoAncheDelGruppo ? 'Il pesce più grande del gruppo è tuo 🏆' : 'Il tuo pesce più grande', chi: null as string | null } : null,
    recordGruppo && !tuoAncheDelGruppo ? { r: recordGruppo, etichetta: 'Il pesce più grande del gruppo', chi: recordGruppo.cattura.nome } : null,
  ].filter((x) => x !== null)
  const medaglia = (p: number, tot: number) => (tot > 0 && p <= 3 ? [c.oro, c.argento, c.bronzo][p - 1] : undefined)
  const coloreMio = medaglia(pos, me?.totale ?? 0) ?? c.verde

  const fotoRecord = await Promise.all(righeRecord.map(async (x) => caricaImmagine(await linkFotoCattura(x.r.cattura))))
  const avatar = await Promise.all(posti.map((p) => caricaImmagine(p.urlAvatar)))

  // Formato storia: 1080 × 1920
  const altezza = A
  const canvas = document.createElement('canvas')
  canvas.width = L * K
  canvas.height = altezza * K
  const ctx = canvas.getContext('2d')!
  ctx.scale(K, K)
  const testo = (t: string, x: number, y: number, dim: number, peso = 400, colore = c.testo, allinea: CanvasTextAlign = 'left', spazio = 0) => {
    ctx.font = `${peso} ${dim}px ${font}`
    ctx.fillStyle = colore
    ctx.textAlign = allinea
    ctx.textBaseline = 'alphabetic'
    if ('letterSpacing' in ctx) (ctx as any).letterSpacing = `${spazio}px`
    ctx.fillText(t, x, y)
    if ('letterSpacing' in ctx) (ctx as any).letterSpacing = '0px'
  }

  // Fondo
  const g = ctx.createLinearGradient(0, 0, 0, altezza)
  g.addColorStop(0, c.fondo[0]); g.addColorStop(0.5, c.fondo[1]); g.addColorStop(1, c.fondo[2])
  ctx.fillStyle = g
  ctx.fillRect(0, 0, L, altezza)

  // Il contenuto è fatto a blocchi: lo spazio che avanza si divide tra i blocchi, così la storia è
  // piena anche con pochi membri; se invece non ci sta (gruppo grande) si rimpicciolisce tutto un po'.
  const blocchi: { h: number; disegna: (y: number) => void }[] = []

  // In alto a sinistra: a destra, sullo schermo, c'è il bottone per chiudere.
  blocchi.push({ h: 30, disegna: (y) => {
    testo('HOOK GANG', 20, y + 12, 12, 800, c.testo, 'left', 1.5)
    ctx.font = `400 12px ${font}`
    testo(tagliato(ctx, gruppo, 250), 20, y + 28, 12, 400, c.tenue)
  } })

  blocchi.push({ h: 54, disegna: (y) => {
    testo(sel.periodo === 'anno' ? 'IL TUO ANNO' : 'IL TUO MESE', L / 2, y + 13, 13, 500, c.tenue, 'center', 1.3)
    testo(titolo(sel), L / 2, y + 48, 32, 800, c.testo, 'center')
  } })

  // Foto profilo con l'alone della medaglia e la posizione
  blocchi.push({ h: 92, disegna: (y) => {
    const cx = L / 2 - 52, cy = y + 46, r = 40
    ctx.save()
    ctx.shadowColor = coloreMio
    ctx.shadowBlur = 20
    ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI * 2); ctx.fillStyle = mescola(coloreMio.startsWith('#') ? coloreMio : '#c98a55', '#ffffff', 0.35); ctx.fill()
    ctx.restore()
    const mioAvatar = avatar[posti.findIndex((p) => p.profilo_id === io)]
    ctx.save(); ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI * 2); ctx.clip()
    if (mioAvatar) disegnaCoperta(ctx, mioAvatar, cx - r, cy - r, r * 2, r * 2)
    else testo((me?.nome.trim()[0] ?? '?').toUpperCase(), cx, cy + 12, 32, 600, '#14201d', 'center')
    ctx.restore()
    ctx.beginPath(); ctx.arc(cx, cy, r + 1, 0, Math.PI * 2); ctx.lineWidth = 2.5; ctx.strokeStyle = coloreMio; ctx.stroke()
    if (me && me.totale > 0) {
      testo(`${pos}°`, cx + 58, cy + 10, 50, 800, coloreMio)
      testo(`posto su ${posti.length}`, cx + 60, cy + 33, 14, 400, c.tenue)
    } else {
      testo('Nessun pesce', cx + 58, cy + 2, 18, 700, c.testo)
      testo('questa volta', cx + 58, cy + 22, 14, 400, c.tenue)
    }
  } })

  // Tre numeri
  const mieiPesci = me?.totale ?? 0, mieCatture = me?.uscite ?? 0, mieSpecie = specieDi(catture, io, sel)
  blocchi.push({ h: 62, disegna: (y) => {
    const larg = (L - 40 - 16) / 3
    ;([[mieiPesci, mieiPesci === 1 ? 'pesce' : 'pesci'], [mieCatture, mieCatture === 1 ? 'cattura' : 'catture'], [mieSpecie, 'specie']] as const)
      .forEach(([v, t], i) => {
        const x = 20 + i * (larg + 8)
        rettangolo(ctx, x, y, larg, 62, 14); ctx.fillStyle = c.cella; ctx.fill()
        testo(`${v}`, x + larg / 2, y + 31, 24, 800, c.testo, 'center')
        testo(t, x + larg / 2, y + 50, 12, 400, c.tenue, 'center')
      })
  } })

  // Il pesce più grande: il proprio e quello del gruppo con chi l'ha preso
  righeRecord.forEach(({ r: rec, etichetta, chi }, i) => blocchi.push({ h: 66, disegna: (y) => {
    rettangolo(ctx, 20, y, L - 40, 66, 14); ctx.fillStyle = c.cella; ctx.fill()
    let tx = 32
    const foto = fotoRecord[i]
    if (foto) {
      ctx.save(); rettangolo(ctx, 28, y + 8, 76, 50, 10); ctx.clip(); disegnaCoperta(ctx, foto, 28, y + 8, 76, 50); ctx.restore()
      tx = 116
    }
    const r = rec.cattura
    ctx.font = `400 12px ${font}`
    testo(tagliato(ctx, etichetta, L - 30 - tx), tx, y + 22, 12, 400, c.tenue)
    ctx.font = `700 15px ${font}`
    testo(tagliato(ctx, `${nomeSpecie(r.specieId, r.specieLibera)} · ${rec.stimato ? 'circa ' + testoPeso(rec.kg) : pesoScritto(rec.kg)}`, L - 30 - tx), tx, y + 41, 15, 700)
    const dettagli = [chi, r.lunghezzaCm ? `${formato.numero(r.lunghezzaCm)} cm` : null, new Date(r.dataOra).toLocaleDateString('it-IT', { day: 'numeric', month: 'long' })]
    ctx.font = `${chi ? 600 : 400} 12px ${font}`
    testo(tagliato(ctx, dettagli.filter(Boolean).join(' · '), L - 30 - tx), tx, y + 57, 12, chi ? 600 : 400, c.tenue)
  } }))

  // Classifica completa
  blocchi.push({ h: 22 + posti.length * 30, disegna: (y) => {
    testo(`Classifica di ${sel.periodo === 'mese' ? MESI[sel.mese] : titolo(sel)}`, 20, y + 15, 16, 700)
    let ry = y + 22
    posti.forEach((p, i) => {
      const pp = posizioneIn(posti, p.profilo_id)
      const m = medaglia(pp, p.totale)
      const mio = p.profilo_id === io
      if (mio) { rettangolo(ctx, 16, ry + 1, L - 32, 28, 10); ctx.fillStyle = c.evidenza; ctx.fill() }
      const my = ry + 20
      testo(`${pp}`, 32, my, 14, 700, m ?? c.testo, 'center')
      const ax = 56, ay = ry + 15
      ctx.beginPath(); ctx.arc(ax, ay, 11, 0, Math.PI * 2); ctx.fillStyle = m ?? c.cella; ctx.fill()
      if (avatar[i]) { ctx.save(); ctx.beginPath(); ctx.arc(ax, ay, 11, 0, Math.PI * 2); ctx.clip(); disegnaCoperta(ctx, avatar[i]!, ax - 11, ay - 11, 22, 22); ctx.restore() }
      else testo((p.nome.trim()[0] ?? '?').toUpperCase(), ax, ay + 4, 10, 700, m ? '#14201d' : c.testo, 'center')
      ctx.font = `${mio ? 700 : 500} 14px ${font}`
      const nome = tagliato(ctx, p.nome + (pp === 1 && p.totale > 0 ? ' 👑' : ''), L - 140)
      testo(nome, 76, my, 14, mio ? 700 : 500)
      testo(`${p.totale}`, L - 30, my, 14, 700, c.testo, 'right')
      ry += 30
    })
  } })

  // I numeri del gruppo
  blocchi.push({ h: 14, disegna: (y) => {
    testo(`Il gruppo: ${n.pesci} ${n.pesci === 1 ? 'pesce' : 'pesci'} · ${n.specie} specie · ${n.catture} ${n.catture === 1 ? 'cattura' : 'catture'}`, L / 2, y + 12, 12, 400, c.tenue, 'center')
  } })

  const sopra = 26, sotto = 50, minimo = 12
  const spazio = altezza - sopra - sotto
  const somma = blocchi.reduce((t, b) => t + b.h, 0)
  const naturale = somma + minimo * (blocchi.length - 1)
  const scala = Math.min(1, spazio / naturale)
  const tra = scala < 1 ? minimo : (spazio - somma) / (blocchi.length - 1)
  ctx.save()
  ctx.translate((L * (1 - scala)) / 2, sopra)
  ctx.scale(scala, scala)
  let y = 0
  blocchi.forEach((b) => { b.disegna(y); y += b.h + tra })
  ctx.restore()

  // Onde in fondo, come sotto il podio
  const onda = (base: number, ampiezza: number, fase: number, colore: string) => {
    ctx.beginPath()
    ctx.moveTo(0, altezza)
    for (let x = 0; x <= L; x += 4) ctx.lineTo(x, base + Math.sin((x / L) * Math.PI * 4 + fase) * ampiezza)
    ctx.lineTo(L, altezza)
    ctx.closePath()
    ctx.fillStyle = colore
    ctx.fill()
  }
  onda(altezza - 24, 5, 0.8, c.ondaDietro)
  onda(altezza - 15, 5, 0, c.verde)

  return await new Promise<Blob>((ok, ko) => canvas.toBlob((b) => (b ? ok(b) : ko(new Error('immagine'))), 'image/png'))
}
