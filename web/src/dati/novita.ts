// Il controllo delle novità finché l'app è aperta: catture del gruppo (pallino blu) e reazioni e
// commenti (pallino rosso). Subito, poi ogni 30 secondi con l'app in primo piano e a ogni ritorno.
// Ogni giro chiede al server solo quello che è cambiato (supabase/novita.sql).

import { serverHaNovita, sincronizzaGruppo } from './copiaGruppo'
import { CONTROLLO_MS, aggiornaInterazioni, seguiInterazioni } from './social'

export function controllaNovita(utente: string, gruppo: string): () => void {
  seguiInterazioni(utente, gruppo)
  const giro = () => {
    aggiornaInterazioni()
    // Senza novita.sql sul server ogni controllo riscaricherebbe tutte le catture: allora si aggiornano
    // solo aprendo le schermate, come prima.
    if (serverHaNovita()) sincronizzaGruppo(utente, gruppo).catch(() => { /* niente rete: si riprova al prossimo giro */ })
  }
  giro()
  const visibile = () => { if (document.visibilityState === 'visible') giro() }
  const ogni = setInterval(visibile, CONTROLLO_MS)
  document.addEventListener('visibilitychange', visibile)
  return () => { clearInterval(ogni); document.removeEventListener('visibilitychange', visibile) }
}
