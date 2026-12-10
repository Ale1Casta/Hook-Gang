import type { OraMeteo } from './meteo'

/** Tipo di tempo dai codici WMO di Open-Meteo (come Tempo.kt dell'app Android). */
export function descrizioneTempo(codice: number | null | undefined): string | null {
  switch (codice) {
    case 0: return 'Sereno'
    case 1: return 'Poco nuvoloso'
    case 2: return 'Parzialmente nuvoloso'
    case 3: return 'Coperto'
    case 45: case 48: return 'Nebbia'
    case 51: case 53: return 'Pioviggine'
    case 55: return 'Pioviggine fitta'
    case 56: case 57: return 'Pioviggine gelata'
    case 61: return 'Pioggia debole'
    case 63: return 'Pioggia'
    case 65: return 'Pioggia forte'
    case 66: case 67: return 'Pioggia gelata'
    case 71: return 'Neve debole'
    case 73: return 'Neve'
    case 75: return 'Neve forte'
    case 77: return 'Nevischio'
    case 80: return 'Rovesci deboli'
    case 81: return 'Rovesci'
    case 82: return 'Rovesci violenti'
    case 85: case 86: return 'Rovesci di neve'
    case 95: return 'Temporale'
    case 96: case 99: return 'Temporale con grandine'
    default: return null
  }
}

export function emojiTempo(codice: number | null | undefined, diGiorno = true): string | null {
  if (codice == null) return null
  if (codice === 0) return diGiorno ? '☀️' : '🌙'
  if (codice === 1) return diGiorno ? '🌤️' : '🌙'
  if (codice === 2) return diGiorno ? '⛅' : '☁️'
  if (codice === 3) return '☁️'
  if (codice === 45 || codice === 48) return '🌫️'
  if ([51, 53, 55, 56, 57, 80, 81].includes(codice)) return diGiorno ? '🌦️' : '🌧️'
  if ([61, 63, 65, 66, 67, 82].includes(codice)) return '🌧️'
  if ([71, 73, 75, 77, 85, 86].includes(codice)) return '🌨️'
  if ([95, 96, 99].includes(codice)) return '⛈️'
  return null
}

function gravita(c: number): number {
  if (c >= 95) return 90
  if (c >= 80 && c <= 82) return 60 + c - 80
  if (c >= 71) return 70
  if (c >= 61) return 50 + c - 61
  if (c >= 51) return 40
  if (c === 45 || c === 48) return 30
  return c
}

/** Codice che riassume le ore di luce della giornata (dalle 7 alle 20): il tempo peggiore. */
export function tempoDelGiorno(ore: OraMeteo[]): number | null {
  const luce = ore.filter((o) => { const h = new Date(o.t * 1000).getHours(); return h >= 7 && h <= 20 })
  const codici = (luce.length ? luce : ore).map((o) => o.codiceTempo).filter((c): c is number => c != null)
  return codici.length ? codici.reduce((a, b) => (gravita(b) > gravita(a) ? b : a)) : null
}

/** "Pioggia 40% · 0,5 mm", o null se non c'è il dato. */
export function pioggiaTesto(o: OraMeteo): string | null {
  if (o.probPioggia == null && o.pioggiaMm == null) return null
  const parti = [o.probPioggia != null ? `${o.probPioggia}%` : null,
    o.pioggiaMm != null && o.pioggiaMm > 0 ? `${o.pioggiaMm.toLocaleString('it-IT', { maximumFractionDigits: 1, minimumFractionDigits: 1 })} mm` : null]
  return 'Pioggia ' + parti.filter(Boolean).join(' · ')
}
