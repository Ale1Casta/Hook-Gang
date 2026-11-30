// Genera le icone PNG dell'app da public/icona.svg: node scripts/icone.mjs
import { Resvg } from '@resvg/resvg-js'
import { readFileSync, writeFileSync } from 'node:fs'

const svg = readFileSync(new URL('../public/icona.svg', import.meta.url), 'utf8')
for (const [nome, lato] of [['icona-192.png', 192], ['icona-512.png', 512], ['apple-touch-icon.png', 180]]) {
  const png = new Resvg(svg, { fitTo: { mode: 'width', value: lato } }).render().asPng()
  writeFileSync(new URL(`../public/${nome}`, import.meta.url), png)
  console.log(nome, png.length, 'byte')
}
