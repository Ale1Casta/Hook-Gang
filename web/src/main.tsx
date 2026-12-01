import { render } from 'preact'
import { registerSW } from 'virtual:pwa-register'
import { App } from './app'
import './stile.css'

render(<App />, document.getElementById('app')!)

// Zoom della pagina bloccato come in un'app: Safari ignora "user-scalable=no", quindi il pizzico
// si ferma qui. Sulle mappe (Leaflet) resta, perché lo gestiscono loro.
const suMappa = (e: Event) => !!(e.target as Element | null)?.closest?.('.leaflet-container')
document.addEventListener('gesturestart', (e) => { if (!suMappa(e)) e.preventDefault() })
document.addEventListener('touchmove', (e) => { if (e.touches.length > 1 && !suMappa(e)) e.preventDefault() }, { passive: false })

// Quando esce una versione nuova la pagina si ricarica da sola, senza restare sulla copia vecchia.
registerSW({ immediate: true })
