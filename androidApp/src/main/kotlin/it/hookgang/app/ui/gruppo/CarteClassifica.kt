package it.hookgang.app.ui.gruppo

import it.hookgang.app.ui.tema.PALLINO_BLU
import it.hookgang.app.ui.tema.PALLINO_ROSSO
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Phishing
import it.hookgang.app.ui.tema.Card
import it.hookgang.shared.diario.Peso
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.profilo.Avatar
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.PostoClassifica
import it.hookgang.shared.gruppo.REAZIONI
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.SetMeal

// I pezzi della Classifica: righe e carte, frecce del periodo, avvisi delle novità, riepilogo e numeri.

/** Posizione in classifica, con gli ex aequo allo stesso posto. */
internal fun posizione(posti: List<PostoClassifica>, p: PostoClassifica) =
    1 + posti.count { it.totale > p.totale }

private val ORO = Color(0xFFE2B33C)
private val ARGENTO = Color(0xFFA9B4C2)
private val BRONZO = Color(0xFFC98A55)

internal fun coloreMedaglia(pos: Int, totale: Int) = when {
    totale == 0 -> null
    pos == 1 -> ORO
    pos == 2 -> ARGENTO
    pos == 3 -> BRONZO
    else -> null
}

@Composable
internal fun RigaClassifica(pos: Int, p: PostoClassifica, io: Boolean, mossa: Int, onApri: () -> Unit) {
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(
            containerColor = if (io) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            // Sotto la posizione: ▲ salito, ▼ sceso con l'ultima cattura registrata, – fermo.
            Column(Modifier.width(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$pos", style = MaterialTheme.typography.titleMedium)
                when {
                    mossa > 0 -> Text("▲", color = Color(0xFF2FA36B), fontSize = 11.sp, lineHeight = 11.sp)
                    mossa < 0 -> Text("▼", color = Color(0xFFD0583A), fontSize = 11.sp, lineHeight = 11.sp)
                    else -> Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 12.sp)
                }
            }
            val medaglia = coloreMedaglia(pos, p.totale)
            Avatar(
                p.urlAvatar, p.nome, medaglia ?: MaterialTheme.colorScheme.surfaceContainerHighest, 38.dp,
                bordo = medaglia, chiave = p.avatarPath,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (io) "${p.nome} (tu)" else p.nome, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    when (p.catture) { 0 -> "Nessuna cattura"; 1 -> "1 cattura"; else -> "${p.catture} catture" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text("${p.totale}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Outlined.Phishing, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Il pesce più grande del periodo: peso vero, o stimato dalla misura con la scheda della specie. */
@Composable
internal fun CartaRecord(r: Peso.Record, vm: GruppoViewModel, onApri: () -> Unit) {
    val c = r.cattura
    val nomeSpecie = vm.specie(c.specieId)?.nome ?: c.specieLibera ?: "Specie da schedare"
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Pesce più grande", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text("${c.nome} · $nomeSpecie", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    listOfNotNull(
                        if (r.stimato) "circa ${Peso.testo(r.kg)} (stima da ${Formati.numero(c.lunghezzaCm ?: 0.0)} cm)"
                        else "${Formati.peso(r.kg)} kg",
                        Formati.giornoBreve(c.dataOra),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
internal fun CartaCattura(
    c: CatturaGruppo,
    vm: GruppoViewModel,
    reazioni: Map<String, String> = emptyMap(),
    commenti: Int = 0,
    nuovi: Boolean = false,
    /** Cattura nuova di un altro: pallino blu dopo il titolo. */
    nuova: Boolean = false,
    /** Il colore del bordo quando ci si arriva con "Vai". */
    evidenziata: Color? = null,
    onApri: () -> Unit,
) {
    val specie = vm.specie(c.specieId)
    val nomeSpecie = specie?.nome ?: c.specieLibera ?: "Specie da schedare"
    val bordo by androidx.compose.animation.animateColorAsState(
        evidenziata ?: Color.Transparent, androidx.compose.animation.core.tween(600), label = "evidenzia",
    )
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.border(3.dp, bordo, MaterialTheme.shapes.large),
    ) {
        Column {
            FotoCatturaGruppo(
                c, nomeSpecie,
                Modifier.fillMaxWidth().aspectRatio(4f / 3f).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(c.urlAvatar, c.nome, MaterialTheme.colorScheme.secondaryContainer, 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${c.nome} · ${if (c.numero > 1) "${c.numero} × " else ""}$nomeSpecie",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (nuova) PallinoNovita(PALLINO_BLU, Modifier.padding(start = 6.dp).semantics { contentDescription = "cattura nuova" })
                    }
                    val dettagli = listOfNotNull(
                        Formati.giornoBreve(c.dataOra) + " " + Formati.ora(c.dataOra),
                        c.lunghezzaCm?.let { Formati.numero(it) + " cm" },
                        c.pesoKg?.let { Formati.peso(it) + " kg" },
                        when {
                            c.rilasciati <= 0 -> null
                            c.rilasciati >= c.numero -> "rilasciat${if (c.numero > 1) "i" else "o"}"
                            else -> "${c.rilasciati} rilasciati"
                        },
                    )
                    Text(dettagli.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (c.lat != null) {
                    Icon(Icons.Outlined.Place, "Posizione condivisa", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                }
                Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val riassunto = riassuntoReazioni(reazioni)
            if (riassunto.isNotEmpty() || commenti > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    riassunto.forEach { (e, n) ->
                        Text(
                            "$e $n",
                            Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (commenti > 0) {
                        Text("💬 $commenti", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (nuovi) PallinoNovita(PALLINO_ROSSO, Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

/** Le reazioni di una cattura raggruppate: emoji e quante, dalla più usata. */
internal fun riassuntoReazioni(r: Map<String, String>): List<Pair<String, Int>> =
    r.values.groupingBy { it }.eachCount().toList()
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { REAZIONI.indexOf(it.first) })

/** "‹ Novembre 2026 ›": indietro fin quando si vuole, avanti fino al periodo in corso. */
@Composable
internal fun Navigatore(sel: Selezione, onSposta: (Int) -> Unit, prima: Color? = null, dopo: Color? = null) {
    val ultimo = sel.inCorso()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onSposta(-1) }) {
            Box {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, if (sel is Selezione.Mese) "Mese prima" else "Anno prima")
                prima?.let { PallinoNovita(it, Modifier.align(Alignment.TopEnd)) }
            }
        }
        Text(sel.titolo, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        IconButton(onClick = { onSposta(1) }, enabled = !ultimo) {
            Box {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, if (sel is Selezione.Mese) "Mese dopo" else "Anno dopo")
                if (!ultimo) dopo?.let { PallinoNovita(it, Modifier.align(Alignment.TopEnd)) }
            }
        }
    }
}

@Composable
private fun PallinoNovita(colore: Color, modifier: Modifier = Modifier) =
    Box(modifier.size(8.dp).clip(CircleShape).background(colore))

/** "Novità su una cattura di novembre 2026 · Vai" (o in blu "Cattura nuova di…"): porta al periodo giusto e alla cattura. */
@Composable
internal fun AvvisoNovita(c: CatturaGruppo, altre: Int, vm: GruppoViewModel, blu: Boolean, onVai: () -> Unit) {
    val d = java.time.Instant.ofEpochMilli(c.dataOra).atZone(Formati.zona()).toLocalDate()
    val specie = vm.specie(c.specieId)?.nome ?: c.specieLibera ?: "Specie da schedare"
    Card(onClick = onVai, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            PallinoNovita(if (blu) PALLINO_BLU else PALLINO_ROSSO)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    (if (blu) "Cattura nuova di " else "Novità su una cattura di ") + "${MESI[d.monthValue - 1].lowercase()} ${d.year}",
                    style = MaterialTheme.typography.titleSmall,
                )
                val resto = when { altre == 1 -> " · e un'altra"; altre > 1 -> " · e altre $altre"; else -> "" }
                Text(
                    "${c.nome} · $specie$resto",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text("Vai", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** La carta in classifica che apre il riepilogo del mese (o dell'anno). */
@Composable
internal fun CartaRiepilogo(sel: Selezione, posti: List<PostoClassifica>, io: String?, specie: Int, onApri: () -> Unit) {
    val me = posti.firstOrNull { it.profiloId == io }
    val pos = posizioneIn(posti, io)
    val nome = if (sel is Selezione.Mese) MESI[sel.mese - 1] else sel.titolo
    val oro = Color(0xFFE2B33C)
    Card(
        onClick = onApri,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
    ) {
        Row(
            Modifier.fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(oro.copy(alpha = 0.35f), MaterialTheme.colorScheme.surfaceContainerLow)))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("🏆", fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Il tuo $nome è pronto", style = MaterialTheme.typography.labelLarge)
                Text(
                    if (me != null && me.totale > 0) "$pos° posto · ${me.totale} ${if (me.totale == 1) "pesce" else "pesci"} · $specie specie"
                    else "Guarda com'è andata al gruppo",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text("Tocca per vederlo e condividerlo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Outlined.ChevronRight, null)
        }
    }
}

@Composable
internal fun SezioneNumeri(n: Numeri) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val tessere = listOf(
            Triple("${n.pesci}", if (n.pesci == 1) "pesce" else "pesci", Icons.Outlined.Phishing),
            Triple("${n.catture}", if (n.catture == 1) "cattura" else "catture", Icons.Outlined.CalendarMonth),
            Triple("${n.specie}", "specie", Icons.Outlined.SetMeal),
            Triple("${n.attivi} su ${n.membri}", "pescatori attivi", Icons.Outlined.Groups),
        )
        tessere.chunked(2).forEach { riga ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                riga.forEach { (v, t, ic) ->
                    Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(ic, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(v, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        if (n.pesci > 0 && n.rilasciati > 0) {
            Text(
                if (n.rilasciati == 1) "1 pesce rilasciato" else "${n.rilasciati} pesci rilasciati",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(n.titoloBarre, style = MaterialTheme.typography.titleSmall)
                val max = maxOf(1, n.barre.maxOfOrNull { it.valore } ?: 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                    n.barre.forEach { b ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (b.valore > 0) "${b.valore}" else "", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Box(
                                Modifier.fillMaxWidth()
                                    .height(maxOf(if (b.valore > 0) 4f else 2f, b.valore * 100f / max).dp)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = if (b.valore > 0) 1f else 0.25f)),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(b.etichetta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Specie più prese", style = MaterialTheme.typography.titleSmall)
                if (n.specieTop.isEmpty()) Text("Ancora nessun pesce in questo periodo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                val max = maxOf(1, n.specieTop.maxOfOrNull { it.valore } ?: 0)
                n.specieTop.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(b.etichetta, Modifier.width(110.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                            Box(Modifier.fillMaxWidth(b.valore.toFloat() / max).height(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                        }
                        Text("${b.valore}", Modifier.width(32.dp), textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
