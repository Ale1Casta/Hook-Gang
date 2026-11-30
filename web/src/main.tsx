import { render } from 'preact'
import { registerSW } from 'virtual:pwa-register'
import { App } from './app'
import './stile.css'

render(<App />, document.getElementById('app')!)

// Quando esce una versione nuova la pagina si ricarica da sola, senza restare sulla copia vecchia.
registerSW({ immediate: true })
