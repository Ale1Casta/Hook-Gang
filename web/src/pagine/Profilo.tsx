import { useEffect, useMemo, useRef, useState } from 'preact/hooks'
import { nomeSpecie } from '../dati/catalogo'
import { comprimiAvatar } from '../dati/catture'
import { cambiaAvatar, condivisa, salvaNome, type CatturaGruppo, type StatoGruppo } from '../dati/gruppo'
import { sincronizzaGruppo } from '../dati/copiaGruppo'
import { messaggio, supabase } from '../dati/supabase'
import { Avatar, Avviso, FotoCattura, Giro, Icona, formato } from '../ui'
import { pesoScritto } from '../dati/peso'

/** Giorno locale "2026-11-30" di un istante. */
const chiaveGiorno = (ms: number) => {
  const d = new Date(ms)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

/**
 * Profilo di un pescatore: foto, nome, riassunto e calendario delle catture.
 * Le statistiche contano tutte le catture arrivate al gruppo; nel calendario di un compagno
 * compaiono solo quelle con foto o posizione condivise.
 */
export function Profilo({ stato, id, aggiorna }: { stato: StatoGruppo; id?: string; aggiorna: () => Promise<void> }) {
  const nel = stato.tipo === 'nelGruppo' ? stato : null
  const mio = !!nel && id === nel.io
  const [catture, setCatture] = useState<CatturaGruppo[] | null>(null)
  const [testa, setTesta] = useState<{ nome: string; url?: string }>({ nome: '' })
  const [errore, setErrore] = useState<string | null>(null)
  const [occupato, setOccupato] = useState(false)
  const [mese, setMese] = useState<Date | null>(null)
  const [giorno, setGiorno] = useState<string | null>(null)
  const [modificaNome, setModificaNome] = useState(false)
  const file = useRef<HTMLInputElement>(null)

  useEffect(() => {
    if (!nel || !id) return
    sincronizzaGruppo(nel.io, nel.gruppo.id)
      .then((tutte) => {
        const l = tutte.filter((c) => c.profiloId === id)
        setCatture(l)
        const ultima = l.find((c) => mio || condivisa(c))
        setMese(new Date(ultima?.dataOra ?? Date.now()))
        setGiorno(ultima ? chiaveGiorno(ultima.dataOra) : null)
      })
      .catch((e) => setErrore(messaggio(e)))
  }, [nel?.gruppo.id, id])

  useEffect(() => {
    if (mio && nel) { setTesta({ nome: nel.nome, url: nel.urlAvatar }); return }
    if (!id) return
    supabase.from('profili').select('nome,avatar_path').eq('id', id).maybeSingle().then(async ({ data }) => {
      if (!data) return
      let url: string | undefined
      if (data.avatar_path) url = (await supabase.storage.from('avatar').createSignedUrl(data.avatar_path, 3600)).data?.signedUrl
      setTesta({ nome: data.nome, url })
    })
  }, [id, mio, nel?.nome, nel?.urlAvatar])

  const visibili = useMemo(() => (catture ?? []).filter((c) => mio || condivisa(c)), [catture, mio])
  const perGiorno = useMemo(() => {
    const m = new Map<string, number>()
    visibili.forEach((c) => m.set(chiaveGiorno(c.dataOra), (m.get(chiaveGiorno(c.dataOra)) ?? 0) + c.numero))
    return m
  }, [visibili])

  const cambiaFoto = async (f?: File) => {
    if (!f || !nel) return
    setOccupato(true)
    setErrore(null)
    try {
      await cambiaAvatar(await comprimiAvatar(f), nel.avatarPath)
      await aggiorna()
    } catch (e) {
      setErrore(messaggio(e))
    } finally {
      setOccupato(false)
    }
  }

  return (
    <main class="pagina">
      <header class="testata">
        <button class="tondo" aria-label="Indietro" onClick={() => (history.length > 1 ? history.back() : (location.hash = '#/classifica'))}>
          <Icona nome="indietro" />
        </button>
        <h1 style={{ fontSize: '22px' }}>{mio ? 'Il tuo profilo' : 'Profilo'}</h1>
      </header>

      <div class="colonna">
        <div class="colonna" style={{ alignItems: 'center', gap: '6px' }}>
          <div style={{ position: 'relative' }}>
            <Avatar url={testa.url} nome={testa.nome || '?'} lato={104} />
            {occupato && <div class="avatar" style={{ position: 'absolute', inset: '0', background: 'rgba(0,0,0,.4)' }}><div class="giro" style={{ margin: '0' }} /></div>}
            {mio && (
              <button class="tondo" aria-label="Cambia foto" onClick={() => file.current?.click()}
                style={{ position: 'absolute', right: '-2px', bottom: '-2px', width: '36px', height: '36px', background: 'var(--verde)', color: 'var(--su-verde)', border: '0' }}>
                <Icona nome="fotocamera" dimensione={18} />
              </button>
            )}
            <input ref={file} type="file" accept="image/*" hidden onChange={(e) => cambiaFoto(e.currentTarget.files?.[0])} />
          </div>
          <div class="riga" style={{ gap: '4px' }}>
            <span style={{ fontSize: '24px', fontWeight: 650 }}>{testa.nome}</span>
            {mio && <button class="tondo" style={{ width: '34px', height: '34px', background: 'transparent', border: '0' }} aria-label="Cambia nome" onClick={() => setModificaNome(true)}><Icona nome="matita" dimensione={18} /></button>}
          </div>
          {nel && <span class="tenue">{nel.gruppo.nome}</span>}
        </div>

        {errore && <Avviso testo={errore} />}
        {!catture && !errore && <Giro />}
        {catture && (
          <>
            <Riassunto catture={catture} />
            <Calendario mese={mese ?? new Date()} perGiorno={perGiorno} scelto={giorno}
              onMese={(d) => setMese(d)} onGiorno={(g) => setGiorno(g === giorno ? null : g)} />
            {!mio && <p class="piccolo tenue" style={{ margin: '0 4px' }}>Nel calendario ci sono solo le catture con foto o posizione condivise; i numeri qui sopra le contano tutte.</p>}
            {giorno && (
              <>
                <div class="titoletto">{formato.giornoLungo(Date.parse(giorno + 'T12:00'))}</div>
                {visibili.filter((c) => chiaveGiorno(c.dataOra) === giorno).map((c) => <RigaCattura key={c.id} c={c} />)}
              </>
            )}
          </>
        )}
      </div>

      {modificaNome && <DialogoNome nome={testa.nome} onChiudi={() => setModificaNome(false)}
        onSalva={async (n) => { await salvaNome(n); await aggiorna(); setModificaNome(false) }} />}
    </main>
  )
}

function Riassunto({ catture: tutte }: { catture: CatturaGruppo[] }) {
  // Le uscite senza catture contano solo nei giorni di pesca.
  const giorni = new Set(tutte.map((c) => chiaveGiorno(c.dataOra))).size
  const catture = tutte.filter((c) => c.numero > 0)
  const pesci = catture.reduce((s, c) => s + c.numero, 0)
  const rilasciati = catture.reduce((s, c) => s + c.rilasciati, 0)
  const perSpecie = new Map<string, { c: CatturaGruppo; n: number }>()
  catture.forEach((c) => {
    const k = c.specieId ?? (c.specieLibera ?? '?').trim().toLowerCase()
    const v = perSpecie.get(k)
    perSpecie.set(k, { c: v?.c ?? c, n: (v?.n ?? 0) + c.numero })
  })
  const record = catture.filter((c) => (c.lunghezzaCm ?? 0) > 0).sort((a, b) => b.lunghezzaCm! - a.lunghezzaCm!)[0]
  const preferita = [...perSpecie.values()].sort((a, b) => b.n - a.n)[0]
  const numeri: [number, string][] = [
    [pesci, 'pesci'], [catture.length, 'catture'], [giorni, giorni === 1 ? 'giorno' : 'giorni'],
    [rilasciati, 'rilasciati'], [perSpecie.size, 'specie'], [pesci ? Math.round((rilasciati * 100) / pesci) : 0, '% rilasci'],
  ]
  return (
    <div class="vetro scheda colonna">
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', rowGap: '14px' }}>
        {numeri.map(([v, e]) => (
          <div key={e} class="centro">
            <div style={{ fontSize: '26px', fontWeight: 700, color: 'var(--verde)' }}>{v}</div>
            <div class="piccolo tenue">{e}</div>
          </div>
        ))}
      </div>
      {record && <div class="riga piccolo"><span class="tenue" style={{ width: '130px' }}>Il più lungo</span><span>{nomeSpecie(record.specieId, record.specieLibera)} · {formato.numero(record.lunghezzaCm!)} cm</span></div>}
      {preferita && <div class="riga piccolo"><span class="tenue" style={{ width: '130px' }}>Specie più presa</span><span>{nomeSpecie(preferita.c.specieId, preferita.c.specieLibera)} · {formato.pesci(preferita.n)}</span></div>}
    </div>
  )
}

const GIORNI = ['L', 'M', 'M', 'G', 'V', 'S', 'D']
const nomeMese = new Intl.DateTimeFormat('it-IT', { month: 'long', year: 'numeric' })

/**
 * Calendario del mese: i giorni con catture hanno un cerchio, più pieno se i pesci sono di più;
 * quelli usciti senza catture solo il bordo.
 */
function Calendario({ mese, perGiorno, scelto, onMese, onGiorno }: {
  mese: Date; perGiorno: Map<string, number>; scelto: string | null; onMese: (d: Date) => void; onGiorno: (g: string) => void
}) {
  const anno = mese.getFullYear()
  const m = mese.getMonth()
  const primo = new Date(anno, m, 1)
  const vuoti = (primo.getDay() + 6) % 7
  const lunghezza = new Date(anno, m + 1, 0).getDate()
  const giorniMese = Array.from({ length: lunghezza }, (_, i) => chiaveGiorno(new Date(anno, m, i + 1).getTime()))
  const massimo = Math.max(1, ...giorniMese.map((g) => perGiorno.get(g) ?? 0))
  const conCatture = giorniMese.filter((g) => perGiorno.has(g)).length
  const oggi = chiaveGiorno(Date.now())
  const titolo = nomeMese.format(primo)
  return (
    <div class="vetro scheda">
      <div class="riga">
        <button class="tondo" aria-label="Mese prima" onClick={() => onMese(new Date(anno, m - 1, 1))}><Icona nome="indietro" /></button>
        <div class="cresce centro">
          <div style={{ fontWeight: 600 }}>{titolo[0].toUpperCase() + titolo.slice(1)}</div>
          <div class="piccolo tenue">{conCatture === 0 ? 'Nessuna uscita' : conCatture === 1 ? '1 giorno di pesca' : `${conCatture} giorni di pesca`}</div>
        </div>
        <button class="tondo" aria-label="Mese dopo" onClick={() => onMese(new Date(anno, m + 1, 1))}><Icona nome="avanti" /></button>
      </div>
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(7, 1fr)', gap: '4px', marginTop: '10px', textAlign: 'center' }}>
        {GIORNI.map((g, i) => <div key={i} class="piccolo tenue">{g}</div>)}
        {Array.from({ length: vuoti }, (_, i) => <div key={'v' + i} />)}
        {giorniMese.map((g, i) => {
          const n = perGiorno.get(g) ?? 0
          const uscita = perGiorno.has(g)
          const forza = n > 0 ? 0.35 + (0.65 * n) / massimo : 0
          return (
            <button key={g} disabled={!uscita} onClick={() => onGiorno(g)}
              style={{
                aspectRatio: '1', borderRadius: '50%', padding: '0',
                border: g === scelto ? '2px solid var(--arancio)' : uscita && n === 0 ? '1.5px solid color-mix(in srgb, var(--verde) 60%, transparent)' : '0',
                background: n > 0 ? `color-mix(in srgb, var(--verde) ${Math.round(forza * 100)}%, transparent)` : 'transparent',
                color: n > 0 && forza > 0.6 ? 'var(--su-verde)' : g === oggi ? 'var(--verde)' : uscita ? 'var(--testo)' : 'var(--testo-2)',
                fontWeight: uscita || g === oggi ? 700 : 400, cursor: uscita ? 'pointer' : 'default',
              }}>
              {i + 1}
            </button>
          )
        })}
      </div>
    </div>
  )
}

function RigaCattura({ c }: { c: CatturaGruppo }) {
  const nome = nomeSpecie(c.specieId, c.specieLibera, c.numero)
  return (
    <a class="vetro riga" href={`#/classifica/cattura/${c.id}`} style={{ padding: '10px' }}>
      <div style={{ width: '56px', height: '56px', borderRadius: '14px', overflow: 'hidden', background: 'var(--vetro-pieno)', display: 'grid', placeItems: 'center', flex: 'none', color: 'var(--testo-2)' }}>
        {c.fotoPath ? <FotoCattura c={c} alt={nome} style={{ width: '100%', height: '100%', objectFit: 'cover' }} /> : <Icona nome={c.numero === 0 ? 'vuoto' : 'pesce'} />}
      </div>
      <div class="cresce">
        <div style={{ fontWeight: 600 }}>{c.numero > 1 ? `${c.numero} × ` : ''}{nome}</div>
        <div class="piccolo tenue">{[formato.ora(c.dataOra), c.lunghezzaCm ? `${formato.numero(c.lunghezzaCm)} cm` : null, c.pesoKg != null ? pesoScritto(c.pesoKg) : null, c.rilasciati > 0 ? 'rilasciati' : null].filter(Boolean).join(' · ')}</div>
      </div>
      <span class="tenue"><Icona nome="avanti" dimensione={20} /></span>
    </a>
  )
}

function DialogoNome({ nome, onChiudi, onSalva }: { nome: string; onChiudi: () => void; onSalva: (n: string) => Promise<void> }) {
  const [testo, setTesto] = useState(nome)
  const [errore, setErrore] = useState<string | null>(null)
  return (
    <div class="dialogo-fondo" onClick={onChiudi}>
      <form class="dialogo colonna" onClick={(e) => e.stopPropagation()}
        onSubmit={async (e) => { e.preventDefault(); try { await onSalva(testo) } catch (x) { setErrore(messaggio(x)) } }}>
        <b style={{ fontSize: '18px' }}>Il tuo nome</b>
        {errore && <Avviso testo={errore} />}
        <input class="campo" maxLength={40} value={testo} onInput={(e) => setTesto(e.currentTarget.value)} />
        <button class="bottone" disabled={!testo.trim()}>Salva</button>
        <button type="button" class="bottone testo" onClick={onChiudi}>Annulla</button>
      </form>
    </div>
  )
}
