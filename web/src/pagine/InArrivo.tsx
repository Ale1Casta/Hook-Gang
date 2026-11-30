import { Icona, Testata } from '../ui'

/** Schede non ancora pronte nella versione per iPhone. */
export function InArrivo({ titolo }: { titolo: string }) {
  return (
    <main class="pagina">
      <Testata titolo={titolo} />
      <div class="vetro scheda centro colonna">
        <div class="icona-grande"><Icona nome="pesce" /></div>
        <div style={{ fontWeight: 600 }}>In arrivo</div>
        <div class="tenue">Questa scheda arriva nei prossimi aggiornamenti della versione per iPhone.</div>
      </div>
    </main>
  )
}
