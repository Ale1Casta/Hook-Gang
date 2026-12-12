package it.hookgang.app.ui.diario

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.hookgang.app.HookGangApplication
import it.hookgang.app.ui.Formati
import it.hookgang.app.ui.tema.Card
import it.hookgang.shared.catalogo.CatalogoRepository
import it.hookgang.shared.catalogo.Specie
import it.hookgang.shared.gruppo.CatturaGruppo
import it.hookgang.shared.gruppo.ErroreServer
import it.hookgang.shared.gruppo.GruppoRepository
import it.hookgang.shared.gruppo.StatoGruppo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Le catture di una specie fatte dai compagni di gruppo, con quello che hanno condiviso. */
class CattureGruppoSpecieViewModel(
    private val specieId: String,
    private val gruppo: GruppoRepository,
    private val catalogo: CatalogoRepository,
    private val copia: it.hookgang.shared.gruppo.CopiaGruppo,
) : ViewModel() {
    /** null mentre carica. */
    private val _catture = MutableStateFlow<List<CatturaGruppo>?>(null)
    val catture = _catture.asStateFlow()
    val nelGruppo: Boolean get() = gruppo.stato.value is StatoGruppo.NelGruppo

    init {
        carica()
        viewModelScope.launch { gruppo.invii.collect { carica() } }
    }

    private fun carica() {
        viewModelScope.launch {
            _catture.value = try {
                val io = gruppo.server.sessione.value?.utenteId
                copia.catture().filter { it.specieId == specieId && it.profiloId != io && it.numero > 0 }
            } catch (e: ErroreServer) {
                emptyList()
            }
        }
    }

    fun cattura(id: String): CatturaGruppo? = _catture.value?.firstOrNull { it.id == id }

    fun specie(id: String?): Specie? = id?.let(catalogo::specie)

    companion object {
        fun chiave(specieId: String) = "gruppo-specie-$specieId"

        fun factory(specieId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as HookGangApplication
                CattureGruppoSpecieViewModel(specieId, app.gruppo, app.catalogo, app.copiaGruppo)
            }
        }
    }
}

/**
 * Tabella "Catture del gruppo" della scheda specie: chi, quando, quanti e la misura.
 * Toccando una riga si apre la cattura con i soli dati che il suo autore ha condiviso.
 */
@Composable
fun CattureGruppoSpecie(
    specieId: String,
    onApriCattura: (String) -> Unit,
    vm: CattureGruppoSpecieViewModel = viewModel(
        key = CattureGruppoSpecieViewModel.chiave(specieId),
        factory = CattureGruppoSpecieViewModel.factory(specieId),
    ),
) {
    val catture by vm.catture.collectAsStateWithLifecycle()
    if (!vm.nelGruppo) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Catture del gruppo", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        val l = catture
        when {
            l == null -> Text("Carico…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            l.isEmpty() -> Text(
                "Nessun compagno di gruppo ha ancora preso questa specie.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RigaGruppo("Data", "Chi", "N.", "Misura", intestazione = true)
                l.forEach { c ->
                    HorizontalDivider()
                    RigaGruppo(
                        Formati.giornoNumerico(c.dataOra),
                        c.nome,
                        c.numero.toString(),
                        listOfNotNull(c.lunghezzaCm?.let { Formati.numero(it) + " cm" }, c.pesoKg?.let { Formati.peso(it) + " kg" })
                            .joinToString(" · ").ifEmpty { "—" },
                        modifier = Modifier.clickable { onApriCattura(c.id) },
                    )
                }
                HorizontalDivider()
                RigaGruppo("Totale", "", l.sumOf { it.numero }.toString(), "", intestazione = true)
            }
        }
    }
}

@Composable
private fun RigaGruppo(data: String, chi: String, numero: String, misura: String, intestazione: Boolean = false, modifier: Modifier = Modifier) {
    val stile = if (intestazione) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium
    val peso = if (intestazione) FontWeight.SemiBold else FontWeight.Normal
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(data, style = stile, fontWeight = peso, modifier = Modifier.weight(1.1f))
        Text(chi, style = stile, fontWeight = peso, modifier = Modifier.weight(1.1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(numero, style = stile, fontWeight = peso, modifier = Modifier.weight(0.45f))
        Text(misura, style = stile, fontWeight = peso, modifier = Modifier.weight(0.9f))
    }
}
