import preact from '@preact/preset-vite'
import { defineConfig, type Plugin } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'

// Identificativo di questa build: finisce nel codice e in versione.json, che la web app aperta
// rilegge per accorgersi che ne è uscita una più nuova (vedi AvvisoAggiornamento).
const VERSIONE = new Date().toISOString()
const fileVersione = (): Plugin => ({
  name: 'versione-json',
  apply: 'build',
  generateBundle() {
    this.emitFile({ type: 'asset', fileName: 'versione.json', source: JSON.stringify({ versione: VERSIONE }) })
  },
})

// Pubblicata su GitHub Pages: https://ale1casta.github.io/Hook-Gang/
export default defineConfig({
  base: '/Hook-Gang/',
  define: { __VERSIONE__: JSON.stringify(VERSIONE) },
  plugins: [
    preact(),
    fileVersione(),
    VitePWA({
      registerType: 'autoUpdate',
      injectRegister: false,
      includeAssets: ['icona.svg', 'apple-touch-icon.png'],
      manifest: {
        name: 'Hook Gang',
        short_name: 'Hook Gang',
        description: 'Diario di pesca, meteo marino e classifica del gruppo',
        lang: 'it',
        start_url: '/Hook-Gang/',
        scope: '/Hook-Gang/',
        display: 'standalone',
        background_color: '#0b1311',
        theme_color: '#2E7D74',
        icons: [
          { src: 'icona-192.png', sizes: '192x192', type: 'image/png' },
          { src: 'icona-512.png', sizes: '512x512', type: 'image/png' },
          { src: 'icona-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
        ],
      },
      workbox: {
        // La versione nuova prende il posto della vecchia appena scaricata, senza aspettare che tutte
        // le finestre della web app vengano chiuse (se no "Aggiorna ora" ricaricava quella vecchia).
        skipWaiting: true,
        clientsClaim: true,
        navigateFallback: 'index.html',
        runtimeCaching: [
          {
            // Catalogo e foto delle specie da GitHub: si vedono anche senza rete.
            urlPattern: /^https:\/\/raw\.githubusercontent\.com\/.*/,
            handler: 'StaleWhileRevalidate',
            options: { cacheName: 'catalogo', expiration: { maxEntries: 200 } },
          },
        ],
      },
    }),
  ],
})
