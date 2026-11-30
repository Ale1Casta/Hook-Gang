import preact from '@preact/preset-vite'
import { defineConfig } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'

// Pubblicata su GitHub Pages: https://ale1casta.github.io/Hook-Gang/
export default defineConfig({
  base: '/Hook-Gang/',
  plugins: [
    preact(),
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
